"use strict";

/**
 * Karobar Manager — Phase 5 Cloud Functions
 * Pure, deterministic business & governance handlers paired with Firebase Functions v2 triggers.
 * Designed for 260M-user scale via O(1) incremental rollups, sharded counters, and strict retention invariants.
 */

const ALLOWED_INTERNAL_ROUTES = new Set([
  "karobar://discover_wholesalers",
  "karobar://best_wholesalers",
  "karobar://advertise",
  "karobar://sponsor",
  "karobar://contact_owner",
]);

function isValidAdDestinationUrl(rawUrl) {
  if (typeof rawUrl !== "string") return false;
  const trimmed = rawUrl.trim();
  if (!trimmed || /\s/.test(trimmed)) return false;
  if (ALLOWED_INTERNAL_ROUTES.has(trimmed.toLowerCase())) return true;
  try {
    const u = new URL(trimmed);
    return u.protocol === "https:" && Boolean(u.hostname && u.hostname.includes("."));
  } catch {
    return false;
  }
}

/**
 * NON-NEGOTIABLE INVARIANT:
 * Unread Owner Messages must NEVER be deleted, purged, or marked deleted.
 */
function canDeleteOrArchiveOwnerMessage(message, nowMs) {
  if (!message) return false;
  if (message.readStatus === "UNREAD" || message.readStatus !== "READ") {
    return false;
  }
  if (!message.readAtEpochMs || message.readAtEpochMs <= 0) {
    return false;
  }
  if (!message.expiresAtEpochMs || message.expiresAtEpochMs <= 0) {
    return false;
  }
  return nowMs >= message.expiresAtEpochMs;
}

/**
 * Enforces Cash-Before-Activation and Destination URL invariants for Ad Campaigns.
 */
function validateAdActivationState(campaign) {
  if (!campaign) return { valid: false, reason: "MISSING_CAMPAIGN" };
  if (campaign.status === "ACTIVE" || campaign.status === "SCHEDULED") {
    if (campaign.approvalStatus !== "APPROVED") {
      return { valid: false, reason: "NOT_OWNER_APPROVED" };
    }
    if (campaign.paymentConfirmed !== true || !campaign.paymentReceiptId) {
      return { valid: false, reason: "CASH_PAYMENT_NOT_CONFIRMED" };
    }
    if (!isValidAdDestinationUrl(campaign.destinationUrl)) {
      return { valid: false, reason: "INVALID_DESTINATION_URL" };
    }
    if (!campaign.expiresAtEpochMs || campaign.expiresAtEpochMs <= (campaign.startAtEpochMs || 0)) {
      return { valid: false, reason: "INVALID_SCHEDULE_WINDOW" };
    }
  }
  return { valid: true, reason: "OK" };
}

/**
 * Computes O(1) distributed shard bucket id (0..shards-1) for 260M scale hot-document mitigation.
 */
function pickMetricShardIndex(entityKey, shardCount = 16) {
  let hash = 2166136261;
  const str = String(entityKey || "");
  for (let i = 0; i < str.length; i++) {
    hash ^= str.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return Math.abs(hash) % Math.max(1, shardCount);
}

/**
 * O(1) incremental sale rollup into daily business summary document (avoids collection scans).
 */
async function handleSaleWriteAggregate(db, eventData) {
  const after = eventData.after;
  const before = eventData.before;
  if (!after) return null;

  const businessId = after.businessId;
  const userId = after.userId;
  if (!businessId || !userId) return null;

  const dateKey = new Date(after.createdAtEpochMs || Date.now()).toISOString().slice(0, 10);
  const shard = pickMetricShardIndex(eventData.saleId || after.clientRequestId || dateKey, 8);
  const rollupRef = db
    .collection("users")
    .doc(userId)
    .collection("dailyRollups")
    .doc(`${businessId}_${dateKey}_s${shard}`);

  let revenueDelta = 0;
  let cogsDelta = 0;
  let countDelta = 0;

  if (!before && after.status === "COMPLETED") {
    revenueDelta = Number(after.totalPaisa || 0);
    cogsDelta = Number(after.cogsPaisa || 0);
    countDelta = 1;
  } else if (before && before.status === "COMPLETED" && (after.status === "RETURNED" || after.status === "CANCELLED")) {
    revenueDelta = -Number(after.totalPaisa || 0);
    cogsDelta = -Number(after.cogsPaisa || 0);
    countDelta = -1;
  }

  if (countDelta === 0 && revenueDelta === 0) return null;

  const existing = (await rollupRef.get()).data() || {
    businessId,
    dateKey,
    totalRevenuePaisa: 0,
    totalCogsPaisa: 0,
    completedCount: 0,
  };

  await rollupRef.set(
    {
      businessId,
      dateKey,
      totalRevenuePaisa: Number(existing.totalRevenuePaisa || 0) + revenueDelta,
      totalCogsPaisa: Number(existing.totalCogsPaisa || 0) + cogsDelta,
      completedCount: Math.max(0, Number(existing.completedCount || 0) + countDelta),
      updatedAtEpochMs: Date.now(),
    },
    { merge: true }
  );
  return { businessId, dateKey, shard, revenueDelta, countDelta };
}

/**
 * Reconciles manual cash receipt creation with target ad campaign & optional sponsor application.
 */
async function handleAdPaymentCreatedValidateCampaign(db, paymentId, payment) {
  if (!payment || payment.paymentMethod !== "CASH" || Number(payment.amountPaisa || 0) <= 0) {
    throw new Error("Invalid manual cash payment receipt.");
  }
  const campaignId = payment.campaignId;
  if (!campaignId) throw new Error("campaignId required for ad payment.");

  const campRef = db.collection("adCampaigns").doc(campaignId);
  const campSnap = await campRef.get();
  if (!campSnap.exists) throw new Error(`Target adCampaign ${campaignId} not found.`);
  const camp = campSnap.data();

  const nextStatus = camp.approvalStatus === "APPROVED" ? "CASH_CONFIRMED_READY" : camp.status;
  await campRef.set(
    {
      paymentConfirmed: true,
      paymentReceiptId: paymentId,
      paymentRef: payment.paymentRef || paymentId,
      amountPaisa: Number(payment.amountPaisa),
      status: nextStatus,
      updatedAtEpochMs: Date.now(),
    },
    { merge: true }
  );

  if (payment.applicationId) {
    await db.collection("sponsorApplications").doc(payment.applicationId).set(
      {
        paymentReceiptId: paymentId,
        state: "CASH_RECEIVED_CONFIRMED",
        updatedAtEpochMs: Date.now(),
      },
      { merge: true }
    );
  }
  return { campaignId, paymentId, nextStatus };
}

/**
 * Reverts illegal direct writes attempting to activate unapproved or unpaid ad campaigns.
 */
async function handleEnforceAdCashGuardOnWrite(db, campaignId, beforeData, afterData) {
  if (!afterData) return { action: "NONE" };
  const check = validateAdActivationState(afterData);
  if (!check.valid) {
    const safeStatus =
      afterData.approvalStatus === "APPROVED"
        ? "APPROVED_PAYMENT_PENDING"
        : "PENDING_OWNER_REVIEW";
    await db.collection("adCampaigns").doc(campaignId).set(
      {
        status: beforeData && validateAdActivationState(beforeData).valid ? beforeData.status : safeStatus,
        reviewReason: `Blocked by Cash/Approval Guard: ${check.reason}`,
        updatedAtEpochMs: Date.now(),
      },
      { merge: true }
    );
    return { action: "REVERTED", reason: check.reason };
  }
  return { action: "PASSED" };
}

/**
 * Prevents soft-deletion of UNREAD ownerMessages if mutated out-of-band.
 */
async function handleEnforceOwnerMessageUnreadRetention(db, messageId, afterData) {
  if (!afterData) return { action: "NONE" };
  if (afterData.readStatus === "UNREAD" && Number(afterData.deletedAtEpochMs || 0) > 0) {
    await db.collection("ownerMessages").doc(messageId).set(
      {
        deletedAtEpochMs: 0,
        deletionReason: "RESTORED_UNREAD_RETENTION_POLICY",
      },
      { merge: true }
    );
    return { action: "RESTORED_UNREAD" };
  }
  return { action: "OK" };
}

/**
 * Scheduled cleanup that ONLY deletes explicitly READ & expired owner messages.
 * UNREAD messages are filtered and NEVER touched regardless of age (e.g. >9h, >30d).
 */
async function handleCleanupExpiredReadOwnerMessages(db, nowMs = Date.now(), batchLimit = 200) {
  const snap = await db
    .collection("ownerMessages")
    .where("readStatus", "==", "READ")
    .limit(batchLimit)
    .get();

  let deletedCount = 0;
  for (const doc of snap.docs) {
    const data = doc.data();
    if (canDeleteOrArchiveOwnerMessage(data, nowMs)) {
      await doc.ref.delete();
      deletedCount += 1;
    }
  }
  return { scanned: snap.docs.length, deletedCount };
}

/**
 * O(1) authoritative wholesaler rating summary recomputation when rating doc changes.
 * Idempotent with client-side ratingMutationId so client transaction + CF trigger never double-count.
 */
async function handleWholesalerRatingWriteAggregate(db, wholesalerId, beforeRating, afterRating) {
  const wholesalerRef = db.collection("publicWholesalers").doc(wholesalerId);

  const applyUpdate = async (getSnap, writeDoc) => {
    const snap = await getSnap();
    if (!snap.exists) return null;
    const cur = snap.data();

    const mutationId = afterRating && afterRating.ratingMutationId ? String(afterRating.ratingMutationId) : "";
    if (mutationId && cur.lastRatingMutationId === mutationId) {
      return {
        action: "ALREADY_APPLIED",
        ratingAvg: Number(cur.ratingAvg || 0),
        ratingCount: Number(cur.ratingCount || 0),
        ratingSum: cur.ratingSum !== undefined ? Number(cur.ratingSum) : 0,
      };
    }

    let count = Number(cur.ratingCount || 0);
    let sum = cur.ratingSum !== undefined ? Number(cur.ratingSum) : Math.round(Number(cur.ratingAvg || 0) * count);

    const oldStars = beforeRating ? Number(beforeRating.stars || 0) : null;
    const newStars = afterRating ? Number(afterRating.stars || 0) : null;

    if (oldStars === null && newStars !== null) {
      count += 1;
      sum += newStars;
    } else if (oldStars !== null && newStars !== null) {
      sum = Math.max(0, sum - oldStars + newStars);
    } else if (oldStars !== null && newStars === null) {
      count = Math.max(0, count - 1);
      sum = Math.max(0, sum - oldStars);
    }

    const avg = count > 0 ? Number((sum / count).toFixed(2)) : 0;
    await writeDoc({
      ratingAvg: avg,
      ratingCount: count,
      ratingSum: sum,
      lastRatingMutationId: mutationId || cur.lastRatingMutationId || "",
      updatedAtEpochMs: Date.now(),
    });
    return { action: "AGGREGATED", ratingAvg: avg, ratingCount: count, ratingSum: sum };
  };

  if (typeof db.runTransaction === "function") {
    return db.runTransaction(async (tx) =>
      applyUpdate(
        () => tx.get(wholesalerRef),
        (payload) => tx.set(wholesalerRef, payload, { merge: true })
      )
    );
  }
  return applyUpdate(
    () => wholesalerRef.get(),
    (payload) => wholesalerRef.set(payload, { merge: true })
  );
}

/**
 * Idempotent O(1) ad event aggregation (prevents duplicate impression/click counting).
 */
async function handleAdEventAggregate(db, campaignId, eventId, eventData) {
  if (!eventData || !campaignId || !eventId) return { action: "NONE" };
  if (eventData.eventType !== "IMPRESSION" && eventData.eventType !== "CLICK") {
    return { action: "IGNORED_EVENT_TYPE" };
  }
  const campRef = db.collection("adCampaigns").doc(campaignId);
  const applyEvent = async (getSnap, writeDoc) => {
    const snap = await getSnap();
    if (!snap.exists) return { action: "MISSING_CAMPAIGN" };
    const cur = snap.data();
    if (cur.lastEventId === eventId) {
      return {
        action: "ALREADY_APPLIED",
        impressionsCount: Number(cur.impressionsCount || 0),
        clicksCount: Number(cur.clicksCount || 0),
      };
    }
    const nextImpressions =
      Number(cur.impressionsCount || 0) + (eventData.eventType === "IMPRESSION" ? 1 : 0);
    const nextClicks =
      Number(cur.clicksCount || 0) + (eventData.eventType === "CLICK" ? 1 : 0);
    await writeDoc({
      impressionsCount: nextImpressions,
      clicksCount: nextClicks,
      lastEventId: eventId,
      updatedAtEpochMs: Date.now(),
    });
    return {
      action: "AGGREGATED",
      impressionsCount: nextImpressions,
      clicksCount: nextClicks,
    };
  };

  if (typeof db.runTransaction === "function") {
    return db.runTransaction(async (tx) =>
      applyEvent(
        () => tx.get(campRef),
        (payload) => tx.set(campRef, payload, { merge: true })
      )
    );
  }
  return applyEvent(
    () => campRef.get(),
    (payload) => campRef.set(payload, { merge: true })
  );
}

/**
 * Emits deduplicated persistent notificationEvent records when owner updates sponsor/ad state.
 */
async function handleSponsorOrAdStatusNotify(db, entityType, entityId, beforeData, afterData) {
  if (!afterData) return null;
  const prevState = beforeData ? (beforeData.state || beforeData.status) : null;
  const nextState = afterData.state || afterData.status;
  if (prevState === nextState) return null;

  const recipientUid = afterData.applicantUid || afterData.ownerUid;
  if (!recipientUid) return null;

  const dedupKey = `${entityType}_${entityId}_${nextState}`;
  const notifId = `notif_${dedupKey}`.replace(/[^a-zA-Z0-9_-]/g, "_").slice(0, 120);
  await db.collection("notificationEvents").doc(notifId).set(
    {
      recipientUid,
      category: entityType,
      title: `${entityType === "SPONSORSHIP" ? "Sponsorship" : "Ad Campaign"}: ${nextState}`,
      body: afterData.ownerNote || afterData.reviewReason || `${afterData.headline || entityId} updated to ${nextState}`,
      targetRoute: "advertise_with_us",
      dedupKey,
      readAtEpochMs: 0,
      deliveryStatus: "DELIVERED",
      createdAtEpochMs: Date.now(),
    },
    { merge: true }
  );
  return { notifId, recipientUid, nextState };
}

/**
 * Emits persistent notificationEvent records for wholesale enquiries and wholesaler quotes.
 */
async function handleEnquiryWriteNotify(db, enquiryId, beforeData, afterData) {
  if (!afterData) return null;
  const now = Date.now();
  if (!beforeData && afterData.status === "OPEN" && afterData.wholesalerOwnerUid) {
    const dedupKey = `ENQUIRY_OPEN_${enquiryId}`;
    const notifId = `notif_${dedupKey}`.replace(/[^a-zA-Z0-9_-]/g, "_").slice(0, 120);
    await db.collection("notificationEvents").doc(notifId).set(
      {
        recipientUid: afterData.wholesalerOwnerUid,
        senderUid: afterData.retailerUid || "",
        sourceId: enquiryId,
        category: "ENQUIRY",
        title: `New Enquiry from ${afterData.retailerName || "Retailer"}`,
        body: afterData.requestedItems || afterData.message || "Wholesale quotation requested",
        targetRoute: "discover_wholesalers",
        dedupKey,
        readAtEpochMs: 0,
        deliveryStatus: "DELIVERED",
        createdAtEpochMs: now,
      },
      { merge: true }
    );
    return { notifId, recipientUid: afterData.wholesalerOwnerUid, status: "OPEN" };
  }
  if (
    beforeData &&
    beforeData.status !== "QUOTED" &&
    afterData.status === "QUOTED" &&
    afterData.retailerUid
  ) {
    const dedupKey = `ENQUIRY_QUOTED_${enquiryId}`;
    const notifId = `notif_${dedupKey}`.replace(/[^a-zA-Z0-9_-]/g, "_").slice(0, 120);
    await db.collection("notificationEvents").doc(notifId).set(
      {
        recipientUid: afterData.retailerUid,
        senderUid: afterData.wholesalerOwnerUid || "",
        sourceId: enquiryId,
        category: "ENQUIRY_QUOTE",
        title: `Quote from ${afterData.wholesalerName || "Wholesaler"}`,
        body: afterData.quoteSummary || "Quotation updated — tap to view in marketplace",
        targetRoute: "discover_wholesalers",
        dedupKey,
        readAtEpochMs: 0,
        deliveryStatus: "DELIVERED",
        createdAtEpochMs: now,
      },
      { merge: true }
    );
    return { notifId, recipientUid: afterData.retailerUid, status: "QUOTED" };
  }
  return null;
}

// ==================== PHASE 6: KMR / KMW PERMANENT PROFILE IDENTITY & GOVERNANCE ====================

const PROFILE_PREFIX = {
  RETAILER: "KMR",
  WHOLESALER: "KMW",
};

function formatProfileId(businessType, seqNumber) {
  const prefix = PROFILE_PREFIX[businessType];
  if (!prefix) throw new Error(`Unsupported businessType for profileId: ${businessType}`);
  const n = Number(seqNumber);
  if (!Number.isInteger(n) || n < 1) throw new Error(`Invalid profile sequence: ${seqNumber}`);
  return `${prefix}-${String(n).padStart(5, "0")}`;
}

function normalizeProfileIdSearchKey(raw) {
  if (typeof raw !== "string") return "";
  return raw.trim().toUpperCase();
}

/**
 * Atomically & idempotently provisions a permanent KMR-XXXXX or KMW-XXXXX profile ID
 * via Firestore transaction + provisioning lock, leaving Auth UID strictly for security.
 */
async function allocateProfileIdAndProvisionProfile(db, input) {
  const uid = String(input?.uid || "").trim();
  const businessType = String(input?.businessType || "").trim().toUpperCase();
  const name = String(input?.name || "").trim();
  const ownerName = String(input?.ownerName || name).trim();
  const ownerEmail = String(input?.ownerEmail || "").trim();
  const city = String(input?.city || "").trim();
  const phone = String(input?.phone || "").trim();
  const category = String(input?.category || "General").trim();
  const catalogSummary = String(input?.catalogSummary || "").trim();
  const moqText = String(input?.moqText || "").trim();
  const requestedBusinessId = String(input?.businessId || "").trim();
  const nowMs = Number(input?.nowMs || Date.now());

  if (!uid) throw new Error("UNAUTHENTICATED: uid is required.");
  if (businessType !== "RETAILER" && businessType !== "WHOLESALER") {
    throw new Error("INVALID_ARGUMENT: businessType must be RETAILER or WHOLESALER.");
  }
  if (!name || !city) {
    throw new Error("INVALID_ARGUMENT: business name and city are required.");
  }

  const counterKey = businessType === "RETAILER" ? "retailer" : "wholesaler";
  const prefix = PROFILE_PREFIX[businessType];
  const lockId = `${uid}_${businessType}`;
  const lockRef = db.collection("profileProvisioningLocks").doc(lockId);
  const counterRef = db.collection("profileIdCounters").doc(counterKey);
  const userRef = db.collection("users").doc(uid);

  const runTx = async (tx) => {
    const lockSnap = await tx.get(lockRef);
    if (lockSnap.exists) {
      const locked = lockSnap.data();
      const existingBizSnap = await tx.get(db.collection("businesses").doc(locked.businessId));
      if (existingBizSnap.exists) {
        const biz = existingBizSnap.data();
        return {
          idempotentRecovered: true,
          businessId: locked.businessId,
          profileId: biz.profileId || locked.profileId,
          business: biz,
        };
      }
    }

    // If caller passed a requestedBusinessId that already exists for this owner with a profileId, recover it
    if (requestedBusinessId) {
      const reqBizRef = db.collection("businesses").doc(requestedBusinessId);
      const reqBizSnap = await tx.get(reqBizRef);
      if (reqBizSnap.exists && reqBizSnap.data().profileId) {
        const existingBiz = reqBizSnap.data();
        return {
          idempotentRecovered: true,
          businessId: requestedBusinessId,
          profileId: existingBiz.profileId,
          business: existingBiz,
        };
      }
    }

    const counterSnap = await tx.get(counterRef);
    const currentSeq = counterSnap.exists ? Number(counterSnap.data().nextSeq || 1) : 1;
    let candidateSeq = currentSeq;
    let profileId = formatProfileId(businessType, candidateSeq);
    let idxRef = db.collection("profileIdIndex").doc(profileId);
    let idxSnap = await tx.get(idxRef);
    while (idxSnap.exists) {
      candidateSeq += 1;
      profileId = formatProfileId(businessType, candidateSeq);
      idxRef = db.collection("profileIdIndex").doc(profileId);
      idxSnap = await tx.get(idxRef);
    }

    const businessId = requestedBusinessId || `biz_${businessType.toLowerCase()}_${candidateSeq}_${uid.slice(0, 8)}`;
    const bizRef = db.collection("businesses").doc(businessId);
    const businessDoc = {
      ownerUid: uid,
      profileId,
      name,
      nameLower: name.toLowerCase(),
      ownerName,
      ownerEmail,
      businessType,
      status: businessType === "RETAILER" ? "ACTIVE" : "PENDING_APPROVAL",
      verificationStatus: "PENDING",
      verificationUpdatedAtEpochMs: nowMs,
      ownerFeaturesUnlocked: false,
      city,
      phone,
      category,
      taxRateBps: Number(input?.taxRateBps || 0),
      allowNegativeStock: Boolean(input?.allowNegativeStock || false),
      subscriptionStatus: "NONE",
      subscriptionExpiresAtEpochMs: 0,
      statusReason: "",
      createdAtEpochMs: nowMs,
      updatedAtEpochMs: nowMs,
    };

    tx.set(
      counterRef,
      {
        prefix,
        nextSeq: candidateSeq + 1,
        updatedAtEpochMs: nowMs,
      },
      { merge: true }
    );

    tx.set(idxRef, {
      profileId,
      businessId,
      ownerUid: uid,
      businessType,
      createdAtEpochMs: nowMs,
    });

    tx.set(lockRef, {
      uid,
      businessType,
      businessId,
      profileId,
      createdAtEpochMs: nowMs,
    });

    tx.set(bizRef, businessDoc);

    if (businessType === "WHOLESALER") {
      tx.set(db.collection("publicWholesalers").doc(businessId), {
        businessId,
        profileId,
        ownerUid: uid,
        name,
        city,
        category,
        approvalStatus: "PENDING_APPROVAL",
        catalogSummary: catalogSummary || `${category} wholesale supply`,
        moqText: moqText || "10 Units MOQ",
        ratingAvg: 0,
        ratingCount: 0,
        ratingSum: 0,
        sponsoredUntilEpochMs: 0,
        createdAtEpochMs: nowMs,
        updatedAtEpochMs: nowMs,
      });
    }

    const verAppId = `ver_${businessId}`;
    tx.set(db.collection("verificationApplications").doc(verAppId), {
      applicationId: verAppId,
      businessId,
      profileId,
      applicantUid: uid,
      businessName: name,
      ownerName,
      ownerEmail,
      phone,
      city,
      businessType,
      evidenceUri: "",
      evidenceNote: "",
      status: "PENDING",
      reviewerUid: "",
      reviewNote: "",
      submittedAtEpochMs: nowMs,
      reviewedAtEpochMs: 0,
    });

    const userSnap = await tx.get(userRef);
    const existingUser = userSnap.exists ? userSnap.data() : {};
    const userPayload = {
      uid,
      email: existingUser.email || ownerEmail,
      displayName: existingUser.displayName || ownerName,
      activeBusinessId: existingUser.activeBusinessId || businessId,
      primaryProfileId: existingUser.primaryProfileId || profileId,
      registrationState: businessType === "RETAILER" ? "DASHBOARD_OPERATIONAL" : "OWNER_REVIEW_REQUIRED",
      updatedAtEpochMs: nowMs,
    };
    tx.set(userRef, userPayload, { merge: true });

    const notifId = `notif_welcome_${businessId}`;
    tx.set(db.collection("notificationEvents").doc(notifId), {
      recipientUid: uid,
      category: "PROFILE_CREATED",
      title: `Profile Created: ${profileId}`,
      body: `Your permanent ${businessType.toLowerCase()} ID ${profileId} is ready. Verification is pending — open My Profile to track status or contact Owner.`,
      targetRoute: "my_profile",
      dedupKey: `WELCOME_${businessId}`,
      readAtEpochMs: 0,
      deliveryStatus: "DELIVERED",
      createdAtEpochMs: nowMs,
    });

    const auditId = `audit_prov_${businessId}`;
    tx.set(db.collection("ownerAuditLogs").doc(auditId), {
      actorUid: uid,
      actorEmail: ownerEmail || uid,
      action: "PROFILE_ID_ALLOCATED",
      targetType: "BUSINESS",
      targetId: businessId,
      profileId,
      reason: `Allocated ${profileId} (${businessType}) with PENDING verification`,
      createdAtEpochMs: nowMs,
    });

    return {
      idempotentRecovered: false,
      businessId,
      profileId,
      business: businessDoc,
    };
  };

  if (typeof db.runTransaction === "function") {
    return db.runTransaction(runTx);
  }
  const fakeTx = {
    get: (ref) => ref.get(),
    set: (ref, data, opts) => ref.set(data, opts),
  };
  return runTx(fakeTx);
}

/**
 * Migration helper: assigns permanent KMR/KMW IDs to any legacy businesses created without one.
 */
async function migrateLegacyProfileIds(db, limit = 100) {
  const snap = await db.collection("businesses").limit(limit).get();
  let migrated = 0;
  for (const doc of snap.docs || []) {
    const data = doc.data();
    if (!data.profileId) {
      await allocateProfileIdAndProvisionProfile(db, {
        uid: data.ownerUid,
        businessId: doc.id,
        businessType: data.businessType || "RETAILER",
        name: data.name || "Karobar Shop",
        ownerName: data.ownerName || data.name || "",
        ownerEmail: data.ownerEmail || "",
        city: data.city || "Lahore",
        phone: data.phone || "",
        category: data.category || "General",
        nowMs: data.createdAtEpochMs || Date.now(),
      });
      migrated += 1;
    }
  }
  return { scanned: (snap.docs || []).length, migrated };
}

/**
 * Server-authoritative feature access evaluation with exact expiry boundary check.
 */
function evaluateFeatureAccess({ business, entitlement, settings, featureKey, nowMs = Date.now() }) {
  if (!business) return { allowed: false, reasonCode: "NO_BUSINESS" };
  if (business.status === "SUSPENDED" || business.status === "BLOCKED") {
    return { allowed: false, reasonCode: "ACCOUNT_SUSPENDED" };
  }
  if (featureKey === "ai_advisor" && settings && settings.aiAdvisorEnabled === false) {
    return { allowed: false, reasonCode: "DISABLED_BY_PLATFORM_CONFIG" };
  }

  if (entitlement) {
    if (entitlement.enabled === false) {
      return { allowed: false, reasonCode: "REVOKED_BY_OWNER" };
    }
    if (entitlement.enabled === true) {
      const exp = Number(entitlement.expiresAtEpochMs || 0);
      if (exp > 0 && nowMs >= exp) {
        return { allowed: false, reasonCode: "ENTITLEMENT_EXPIRED" };
      }
      return { allowed: true, reasonCode: "EXPLICIT_ENTITLEMENT" };
    }
  }

  if (featureKey === "customer_insights") {
    const gated = !settings || settings.customerInsightsGateEnabled !== false;
    if (gated && business.verificationStatus !== "VERIFIED") {
      return { allowed: false, reasonCode: "VERIFICATION_OR_ENTITLEMENT_REQUIRED" };
    }
    if (gated && !business.ownerFeaturesUnlocked) {
      return { allowed: false, reasonCode: "ENTITLEMENT_REQUIRED" };
    }
  }

  const protectedFeatures = new Set([
    "customer_insights",
    "ai_advisor",
    "wholesaler_marketplace",
    "wholesaler_enquiries",
    "promotion_requests",
    "sponsorship_requests",
    "ad_campaigns",
  ]);
  if (protectedFeatures.has(featureKey)) {
    if (business.verificationStatus !== "VERIFIED") {
      return { allowed: false, reasonCode: "VERIFICATION_REQUIRED" };
    }
  }

  if (business.businessType === "WHOLESALER") {
    if (featureKey === "ad_campaigns" || featureKey === "sponsorship_requests" || featureKey === "promotion_requests") {
      const subExp = Number(business.subscriptionExpiresAtEpochMs || 0);
      if (business.subscriptionStatus !== "ACTIVE" || (subExp > 0 && nowMs >= subExp)) {
        return { allowed: false, reasonCode: "WHOLESALER_FEE_REQUIRED_OR_EXPIRED" };
      }
    }
  }

  return { allowed: true, reasonCode: "ALLOWED" };
}

/**
 * Unified Owner Center profile search by KMR-XXXXX, KMW-XXXXX, UID, business name, email, or phone.
 */
async function ownerSearchProfiles(db, opts = {}) {
  const query = String(opts.query || "").trim();
  const normId = normalizeProfileIdSearchKey(query);
  const accountType = String(opts.accountType || "ALL").toUpperCase();
  const verificationFilter = String(opts.verificationFilter || "ALL").toUpperCase();
  const statusFilter = String(opts.statusFilter || "ALL").toUpperCase();
  const nowMs = Number(opts.nowMs || Date.now());
  const limit = Number(opts.limit || 100);

  let results = [];
  if (/^KM[RW]-[0-9]{5,}$/.test(normId)) {
    const idxSnap = await db.collection("profileIdIndex").doc(normId).get();
    if (idxSnap.exists) {
      const bizId = idxSnap.data().businessId;
      const bizSnap = await db.collection("businesses").doc(bizId).get();
      if (bizSnap.exists) {
        results = [{ businessId: bizSnap.id || bizId, ...bizSnap.data() }];
      }
    }
  }

  if (results.length === 0) {
    const snap = await db.collection("businesses").limit(limit).get();
    results = (snap.docs || []).map((d) => ({ businessId: d.id, ...d.data() }));
  }

  const qLower = query.toLowerCase();
  return results.filter((b) => {
    if (accountType !== "ALL" && b.businessType !== accountType) return false;
    if (verificationFilter !== "ALL" && (b.verificationStatus || "PENDING") !== verificationFilter) {
      return false;
    }
    if (statusFilter === "SUSPENDED" && b.status !== "SUSPENDED" && b.status !== "BLOCKED") return false;
    if (statusFilter === "EXPIRED_FEE") {
      const exp = Number(b.subscriptionExpiresAtEpochMs || 0);
      const isExpired = b.businessType === "WHOLESALER" && (b.subscriptionStatus === "EXPIRED" || (exp > 0 && nowMs >= exp));
      if (!isExpired) return false;
    }
    if (!qLower) return true;
    return (
      String(b.profileId || "").toLowerCase().includes(qLower) ||
      String(b.ownerUid || "").toLowerCase().includes(qLower) ||
      String(b.businessId || "").toLowerCase().includes(qLower) ||
      String(b.name || "").toLowerCase().includes(qLower) ||
      String(b.ownerName || "").toLowerCase().includes(qLower) ||
      String(b.ownerEmail || "").toLowerCase().includes(qLower) ||
      String(b.phone || "").toLowerCase().includes(qLower)
    );
  });
}

async function ownerReviewVerification(db, { actorUid, actorEmail, businessId, decision, reason, nowMs = Date.now() }) {
  if (!["VERIFIED", "REJECTED", "CHANGES_REQUESTED"].includes(decision)) {
    throw new Error(`Invalid verification decision: ${decision}`);
  }
  const bizRef = db.collection("businesses").doc(businessId);
  const bizSnap = await bizRef.get();
  if (!bizSnap.exists) throw new Error(`Business not found: ${businessId}`);
  const biz = bizSnap.data();

  await bizRef.set(
    {
      verificationStatus: decision,
      verificationUpdatedAtEpochMs: nowMs,
      ownerFeaturesUnlocked: decision === "VERIFIED",
      statusReason: reason || biz.statusReason || "",
      updatedAtEpochMs: nowMs,
    },
    { merge: true }
  );

  await db.collection("verificationApplications").doc(`ver_${businessId}`).set(
    {
      applicationId: `ver_${businessId}`,
      businessId,
      profileId: biz.profileId || "",
      applicantUid: biz.ownerUid,
      businessName: biz.name || "",
      businessType: biz.businessType || "RETAILER",
      status: decision,
      reviewerUid: actorUid,
      reviewNote: reason || "",
      reviewedAtEpochMs: nowMs,
    },
    { merge: true }
  );

  await db.collection("notificationEvents").doc(`notif_ver_${businessId}_${nowMs}`).set({
    recipientUid: biz.ownerUid,
    category: "VERIFICATION",
    title: `Profile Verification: ${decision}`,
    body: reason || `${biz.profileId || biz.name} status updated to ${decision}.`,
    targetRoute: "my_profile",
    dedupKey: `VER_${businessId}_${decision}_${nowMs}`,
    readAtEpochMs: 0,
    deliveryStatus: "DELIVERED",
    createdAtEpochMs: nowMs,
  });

  await db.collection("ownerAuditLogs").doc(`audit_ver_${businessId}_${nowMs}`).set({
    actorUid,
    actorEmail,
    action: `VERIFICATION_${decision}`,
    targetType: "BUSINESS",
    targetId: businessId,
    profileId: biz.profileId || "",
    reason: reason || decision,
    createdAtEpochMs: nowMs,
  });

  return { businessId, profileId: biz.profileId || "", verificationStatus: decision };
}

async function ownerSetFeatureEntitlement(
  db,
  { actorUid, actorEmail, businessId, featureKey, enabled, expiresAtEpochMs = 0, note = "", nowMs = Date.now() }
) {
  const bizSnap = await db.collection("businesses").doc(businessId).get();
  if (!bizSnap.exists) throw new Error(`Business not found: ${businessId}`);
  const biz = bizSnap.data();

  await db
    .collection("businesses")
    .doc(businessId)
    .collection("entitlements")
    .doc(featureKey)
    .set(
      {
        businessId,
        ownerUid: biz.ownerUid,
        featureKey,
        enabled: Boolean(enabled),
        expiresAtEpochMs: Number(expiresAtEpochMs || 0),
        grantedByUid: actorUid,
        note,
        updatedAtEpochMs: nowMs,
      },
      { merge: true }
    );

  await db.collection("notificationEvents").doc(`notif_ent_${businessId}_${featureKey}_${nowMs}`).set({
    recipientUid: biz.ownerUid,
    category: "ENTITLEMENT",
    title: `Feature ${enabled ? "Unlocked" : "Restricted"}: ${featureKey}`,
    body: note || `${featureKey} updated by Platform Owner for ${biz.profileId || biz.name}.`,
    targetRoute: "my_profile",
    dedupKey: `ENT_${businessId}_${featureKey}_${nowMs}`,
    readAtEpochMs: 0,
    deliveryStatus: "DELIVERED",
    createdAtEpochMs: nowMs,
  });

  await db.collection("ownerAuditLogs").doc(`audit_ent_${businessId}_${featureKey}_${nowMs}`).set({
    actorUid,
    actorEmail,
    action: enabled ? "ENTITLEMENT_UNLOCKED" : "ENTITLEMENT_LOCKED",
    targetType: "ENTITLEMENT",
    targetId: `${businessId}/${featureKey}`,
    profileId: biz.profileId || "",
    reason: note || `${featureKey}=${enabled}`,
    createdAtEpochMs: nowMs,
  });

  return { businessId, featureKey, enabled: Boolean(enabled), expiresAtEpochMs: Number(expiresAtEpochMs || 0) };
}

async function ownerApproveWholesaler(db, { actorUid, actorEmail, businessId, newStatus, reason, nowMs = Date.now() }) {
  const bizRef = db.collection("businesses").doc(businessId);
  const bizSnap = await bizRef.get();
  if (!bizSnap.exists) throw new Error(`Business not found: ${businessId}`);
  const biz = bizSnap.data();

  await bizRef.set({ status: newStatus, statusReason: reason || "", updatedAtEpochMs: nowMs }, { merge: true });
  await db
    .collection("publicWholesalers")
    .doc(businessId)
    .set({ approvalStatus: newStatus, updatedAtEpochMs: nowMs }, { merge: true });

  const recordId = `wapp_${nowMs}_${businessId}`;
  await db.collection("wholesalerApprovals").doc(recordId).set({
    recordId,
    businessId,
    profileId: biz.profileId || "",
    ownerUid: biz.ownerUid,
    businessName: biz.name || "",
    previousStatus: biz.status || "PENDING_APPROVAL",
    newStatus,
    reason: reason || newStatus,
    actorUid,
    actorEmail,
    createdAtEpochMs: nowMs,
  });

  await db.collection("ownerAuditLogs").doc(`audit_wapp_${nowMs}`).set({
    actorUid,
    actorEmail,
    action: `WHOLESALER_${newStatus}`,
    targetType: "WHOLESALER",
    targetId: businessId,
    profileId: biz.profileId || "",
    reason: reason || newStatus,
    createdAtEpochMs: nowMs,
  });

  return { recordId, businessId, newStatus };
}

async function ownerRecordWholesalerFee(
  db,
  { actorUid, actorEmail, businessId, amountPaisa, paymentMethod = "CASH", paymentRef, periodDays = 30, note = "", nowMs = Date.now() }
) {
  if (Number(amountPaisa) <= 0) throw new Error("amountPaisa must be positive");
  const bizRef = db.collection("businesses").doc(businessId);
  const bizSnap = await bizRef.get();
  if (!bizSnap.exists) throw new Error(`Business not found: ${businessId}`);
  const biz = bizSnap.data();

  const expiresAtEpochMs = nowMs + Number(periodDays || 30) * 86_400_000;
  const paymentId = `wpay_${nowMs}_${businessId}`;
  await db.collection("wholesalerPayments").doc(paymentId).set({
    paymentId,
    businessId,
    profileId: biz.profileId || "",
    ownerUid: biz.ownerUid,
    businessName: biz.name || "",
    amountPaisa: Number(amountPaisa),
    paymentMethod,
    paymentRef: paymentRef || paymentId,
    periodDays: Number(periodDays || 30),
    effectiveFromEpochMs: nowMs,
    expiresAtEpochMs,
    receivedByUid: actorUid,
    receivedByEmail: actorEmail,
    note,
    confirmedAtEpochMs: nowMs,
  });

  await bizRef.set(
    {
      subscriptionStatus: "ACTIVE",
      subscriptionExpiresAtEpochMs: expiresAtEpochMs,
      statusReason: note || `Manual access fee confirmed (${paymentRef || paymentId})`,
      updatedAtEpochMs: nowMs,
    },
    { merge: true }
  );

  await db.collection("ownerAuditLogs").doc(`audit_wpay_${nowMs}`).set({
    actorUid,
    actorEmail,
    action: "WHOLESALER_FEE_CONFIRMED",
    targetType: "WHOLESALER_PAYMENT",
    targetId: paymentId,
    profileId: biz.profileId || "",
    reason: note || `PKR ${(Number(amountPaisa) / 100).toFixed(0)} for ${periodDays}d`,
    createdAtEpochMs: nowMs,
  });

  return { paymentId, businessId, expiresAtEpochMs };
}

async function ownerSuspendOrRestoreAccount(db, { actorUid, actorEmail, businessId, suspend, reason, nowMs = Date.now() }) {
  if (!reason || !String(reason).trim()) throw new Error("Mandatory audit reason is required.");
  const bizRef = db.collection("businesses").doc(businessId);
  const bizSnap = await bizRef.get();
  if (!bizSnap.exists) throw new Error(`Business not found: ${businessId}`);
  const biz = bizSnap.data();

  const nextStatus = suspend ? "SUSPENDED" : biz.businessType === "WHOLESALER" ? "APPROVED" : "ACTIVE";
  await bizRef.set({ status: nextStatus, statusReason: reason, updatedAtEpochMs: nowMs }, { merge: true });
  if (biz.businessType === "WHOLESALER") {
    await db
      .collection("publicWholesalers")
      .doc(businessId)
      .set({ approvalStatus: nextStatus, updatedAtEpochMs: nowMs }, { merge: true });
  }

  await db.collection("ownerAuditLogs").doc(`audit_acct_${nowMs}`).set({
    actorUid,
    actorEmail,
    action: suspend ? "ACCOUNT_SUSPENDED" : "ACCOUNT_RESTORED",
    targetType: "BUSINESS",
    targetId: businessId,
    profileId: biz.profileId || "",
    reason,
    createdAtEpochMs: nowMs,
  });

  return { businessId, status: nextStatus, profileId: biz.profileId || "" };
}

// Register Cloud Functions v2 triggers when firebase-functions/firebase-admin runtime is present.
let triggers = {};
try {
  const { onDocumentWritten, onDocumentCreated } = require("firebase-functions/v2/firestore");
  const { onCall, HttpsError } = require("firebase-functions/v2/https");
  const { onSchedule } = require("firebase-functions/v2/scheduler");
  const { initializeApp, getApps } = require("firebase-admin/app");
  const { getFirestore } = require("firebase-admin/firestore");

  if (!getApps().length) initializeApp();
  const db = getFirestore("ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b");

  const assertAdminContext = async (auth) => {
    if (!auth) throw new HttpsError("unauthenticated", "Sign in required");
    const email = String(auth.token?.email || "").toLowerCase();
    const emailVerified = auth.token?.email_verified === true;
    const isBootstrap =
      emailVerified && (email === "mypvtworkspace@gmail.com" || email === "zk0967518@gmail.com");
    const adminSnap = await db.collection("admins").doc(auth.uid).get();
    const isActiveAdminDoc = adminSnap.exists && adminSnap.data().status !== "REVOKED";
    if (!isBootstrap && auth.token?.admin !== true && !isActiveAdminDoc) {
      throw new HttpsError("permission-denied", "Owner Admin privileges required");
    }
    return { actorUid: auth.uid, actorEmail: email || auth.uid };
  };

  triggers = {
    provisionBusinessProfile: onCall(async (request) => {
      if (!request.auth) throw new HttpsError("unauthenticated", "Sign in required");
      return allocateProfileIdAndProvisionProfile(db, {
        ...request.data,
        uid: request.auth.uid,
        ownerEmail: request.auth.token?.email || request.data?.ownerEmail || "",
      });
    }),
    ownerSearchProfilesCall: onCall(async (request) => {
      await assertAdminContext(request.auth);
      return ownerSearchProfiles(db, request.data || {});
    }),
    ownerReviewVerificationCall: onCall(async (request) => {
      const admin = await assertAdminContext(request.auth);
      return ownerReviewVerification(db, { ...admin, ...request.data });
    }),
    ownerSetFeatureEntitlementCall: onCall(async (request) => {
      const admin = await assertAdminContext(request.auth);
      return ownerSetFeatureEntitlement(db, { ...admin, ...request.data });
    }),
    ownerRecordWholesalerFeeCall: onCall(async (request) => {
      const admin = await assertAdminContext(request.auth);
      return ownerRecordWholesalerFee(db, { ...admin, ...request.data });
    }),
    onBusinessCreatedEnsureProfileId: onDocumentCreated("businesses/{businessId}", async (event) => {
      const data = event.data?.data();
      if (!data || data.profileId) return null;
      return allocateProfileIdAndProvisionProfile(db, {
        uid: data.ownerUid,
        businessId: event.params.businessId,
        businessType: data.businessType,
        name: data.name,
        ownerName: data.ownerName || data.name,
        ownerEmail: data.ownerEmail || "",
        city: data.city,
        phone: data.phone,
        category: data.category,
        nowMs: data.createdAtEpochMs || Date.now(),
      });
    }),
    onSaleWriteAggregate: onDocumentWritten("users/{userId}/sales/{saleId}", (event) =>
      handleSaleWriteAggregate(db, {
        saleId: event.params.saleId,
        before: event.data?.before?.data() || null,
        after: event.data?.after?.data() || null,
      })
    ),
    onAdPaymentCreatedValidateCampaign: onDocumentCreated("adPayments/{paymentId}", (event) =>
      handleAdPaymentCreatedValidateCampaign(db, event.params.paymentId, event.data?.data())
    ),
    onAdCampaignGuardWrite: onDocumentWritten("adCampaigns/{campaignId}", (event) =>
      handleEnforceAdCashGuardOnWrite(
        db,
        event.params.campaignId,
        event.data?.before?.data() || null,
        event.data?.after?.data() || null
      )
    ),
    enforceOwnerMessageUnreadRetention: onDocumentWritten("ownerMessages/{messageId}", (event) =>
      handleEnforceOwnerMessageUnreadRetention(db, event.params.messageId, event.data?.after?.data() || null)
    ),
    onWholesalerRatingWriteAggregate: onDocumentWritten(
      "publicWholesalers/{wholesalerId}/ratings/{reviewerUid}",
      (event) =>
        handleWholesalerRatingWriteAggregate(
          db,
          event.params.wholesalerId,
          event.data?.before?.data() || null,
          event.data?.after?.data() || null
        )
    ),
    onSponsorUpdateNotify: onDocumentWritten("sponsorApplications/{applicationId}", (event) =>
      handleSponsorOrAdStatusNotify(
        db,
        "SPONSORSHIP",
        event.params.applicationId,
        event.data?.before?.data() || null,
        event.data?.after?.data() || null
      )
    ),
    onAdUpdateNotify: onDocumentWritten("adCampaigns/{campaignId}", (event) =>
      handleSponsorOrAdStatusNotify(
        db,
        "AD_CAMPAIGN",
        event.params.campaignId,
        event.data?.before?.data() || null,
        event.data?.after?.data() || null
      )
    ),
    onEnquiryWriteNotify: onDocumentWritten("enquiries/{enquiryId}", (event) =>
      handleEnquiryWriteNotify(
        db,
        event.params.enquiryId,
        event.data?.before?.data() || null,
        event.data?.after?.data() || null
      )
    ),
    onAdEventCreated: onDocumentCreated("adCampaigns/{campaignId}/events/{eventId}", (event) =>
      handleAdEventAggregate(db, event.params.campaignId, event.params.eventId, event.data?.data())
    ),
    cleanupExpiredReadOwnerMessages: onSchedule("every 6 hours", () =>
      handleCleanupExpiredReadOwnerMessages(db, Date.now(), 200)
    ),
  };
} catch {
  // Running in isolated local test / static validation environment without Cloud Functions runtime dependencies
}

module.exports = {
  ...triggers,
  isValidAdDestinationUrl,
  canDeleteOrArchiveOwnerMessage,
  validateAdActivationState,
  pickMetricShardIndex,
  formatProfileId,
  normalizeProfileIdSearchKey,
  allocateProfileIdAndProvisionProfile,
  migrateLegacyProfileIds,
  evaluateFeatureAccess,
  ownerSearchProfiles,
  ownerReviewVerification,
  ownerSetFeatureEntitlement,
  ownerApproveWholesaler,
  ownerRecordWholesalerFee,
  ownerSuspendOrRestoreAccount,
  handleSaleWriteAggregate,
  handleAdPaymentCreatedValidateCampaign,
  handleEnforceAdCashGuardOnWrite,
  handleEnforceOwnerMessageUnreadRetention,
  handleCleanupExpiredReadOwnerMessages,
  handleWholesalerRatingWriteAggregate,
  handleAdEventAggregate,
  handleSponsorOrAdStatusNotify,
  handleEnquiryWriteNotify,
};
