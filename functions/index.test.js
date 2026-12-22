const { test } = require("node:test");
const assert = require("node:assert/strict");
const fn = require("./index.js");

function createInMemoryFirestore(seed = {}) {
  const collections = new Map();
  for (const [colPath, docs] of Object.entries(seed)) {
    const map = new Map();
    for (const [id, data] of Object.entries(docs)) {
      map.set(id, { ...data });
    }
    collections.set(colPath, map);
  }

  function getMap(colPath) {
    if (!collections.has(colPath)) collections.set(colPath, new Map());
    return collections.get(colPath);
  }

  function makeCollection(colPath) {
    return {
      doc(docId) {
        return makeDoc(colPath, docId);
      },
      limit(n) {
        return {
          async get() {
            const docs = [];
            for (const [id, data] of getMap(colPath).entries()) {
              docs.push({
                id,
                data: () => ({ ...data }),
                ref: makeDoc(colPath, id),
              });
              if (docs.length >= n) break;
            }
            return { docs };
          },
        };
      },
      where(field, op, val) {
        return {
          limit(n) {
            return {
              async get() {
                const docs = [];
                for (const [id, data] of getMap(colPath).entries()) {
                  if (op === "==" && data[field] === val) {
                    docs.push({
                      id,
                      data: () => ({ ...data }),
                      ref: makeDoc(colPath, id),
                    });
                    if (docs.length >= n) break;
                  }
                }
                return { docs };
              },
            };
          },
        };
      },
    };
  }

  function makeDoc(colPath, docId) {
    return {
      _colPath: colPath,
      _docId: docId,
      collection(subCol) {
        return makeCollection(`${colPath}/${docId}/${subCol}`);
      },
      async get() {
        const data = getMap(colPath).get(docId);
        return {
          exists: Boolean(data),
          id: docId,
          data: () => (data ? { ...data } : undefined),
        };
      },
      async set(payload, opts = {}) {
        const map = getMap(colPath);
        const prev = opts.merge ? map.get(docId) || {} : {};
        map.set(docId, { ...prev, ...payload });
      },
      async delete() {
        getMap(colPath).delete(docId);
      },
    };
  }

  let txQueue = Promise.resolve();

  return {
    collection: makeCollection,
    runTransaction(fnBody) {
      const next = txQueue.then(() =>
        fnBody({
          get: (ref) => ref.get(),
          set: (ref, payload, opts) => ref.set(payload, opts),
        })
      );
      txQueue = next.catch(() => {});
      return next;
    },
    _dump(colPath) {
      return Object.fromEntries(getMap(colPath).entries());
    },
  };
}

test("UNREAD owner messages survive cleanup even 10 hours past expiry; only expired READ messages are removed", async () => {
  const now = Date.now();
  const tenHoursAgo = now - 10 * 3600 * 1000;
  const db = createInMemoryFirestore({
    ownerMessages: {
      msg_unread_old: {
        recipientUid: "u1",
        readStatus: "UNREAD",
        readAtEpochMs: 0,
        expiresAtEpochMs: tenHoursAgo,
        deletedAtEpochMs: 0,
      },
      msg_read_expired: {
        recipientUid: "u1",
        readStatus: "READ",
        readAtEpochMs: tenHoursAgo,
        expiresAtEpochMs: now - 1000,
        deletedAtEpochMs: 0,
      },
      msg_read_future: {
        recipientUid: "u1",
        readStatus: "READ",
        readAtEpochMs: now - 5000,
        expiresAtEpochMs: now + 86400_000,
        deletedAtEpochMs: 0,
      },
    },
  });

  const res = await fn.handleCleanupExpiredReadOwnerMessages(db, now, 100);
  assert.equal(res.deletedCount, 1);

  const remaining = db._dump("ownerMessages");
  assert.ok(remaining.msg_unread_old, "UNREAD message MUST NEVER be deleted");
  assert.ok(remaining.msg_read_future, "Unexpired READ message stays");
  assert.equal(remaining.msg_read_expired, undefined, "Expired READ message cleaned up");
});

test("handleEnforceOwnerMessageUnreadRetention restores UNREAD message if marked deleted", async () => {
  const db = createInMemoryFirestore({
    ownerMessages: {
      msg_unread: {
        readStatus: "UNREAD",
        deletedAtEpochMs: Date.now(),
      },
    },
  });

  const res = await fn.handleEnforceOwnerMessageUnreadRetention(db, "msg_unread", {
    readStatus: "UNREAD",
    deletedAtEpochMs: Date.now(),
  });
  assert.equal(res.action, "RESTORED_UNREAD");
  const doc = (await db.collection("ownerMessages").doc("msg_unread").get()).data();
  assert.equal(doc.deletedAtEpochMs, 0);
});

test("Ad activation guard blocks unpaid/unapproved campaigns & cash payment transitions state cleanly", async () => {
  const db = createInMemoryFirestore({
    adCampaigns: {
      ad_1: {
        ownerUid: "u_biz",
        businessId: "b_1",
        headline: "Ramzan Atta Promo",
        approvalStatus: "APPROVED",
        paymentConfirmed: false,
        paymentReceiptId: "",
        destinationUrl: "https://karobar.pk/atta",
        status: "ACTIVE",
        startAtEpochMs: Date.now(),
        expiresAtEpochMs: Date.now() + 86400_000,
      },
    },
    sponsorApplications: {
      spon_1: {
        state: "APPROVED_AWAITING_CASH_PAYMENT",
      },
    },
  });

  const guardRes = await fn.handleEnforceAdCashGuardOnWrite(db, "ad_1", null, {
    approvalStatus: "APPROVED",
    paymentConfirmed: false,
    paymentReceiptId: "",
    destinationUrl: "https://karobar.pk/atta",
    status: "ACTIVE",
    startAtEpochMs: Date.now(),
    expiresAtEpochMs: Date.now() + 86400_000,
  });
  assert.equal(guardRes.action, "REVERTED");
  assert.equal(guardRes.reason, "CASH_PAYMENT_NOT_CONFIRMED");

  const payRes = await fn.handleAdPaymentCreatedValidateCampaign(db, "cash_101", {
    campaignId: "ad_1",
    applicationId: "spon_1",
    amountPaisa: 350000,
    paymentMethod: "CASH",
    paymentRef: "CASH-RCPT-101",
  });
  assert.equal(payRes.nextStatus, "CASH_CONFIRMED_READY");
  const camp = (await db.collection("adCampaigns").doc("ad_1").get()).data();
  assert.equal(camp.paymentConfirmed, true);
  assert.equal(camp.paymentReceiptId, "cash_101");
  const spon = (await db.collection("sponsorApplications").doc("spon_1").get()).data();
  assert.equal(spon.state, "CASH_RECEIVED_CONFIRMED");
});

test("O(1) wholesaler rating aggregation & sharded sale rollup + notification emission", async () => {
  const db = createInMemoryFirestore({
    publicWholesalers: {
      w_1: {
        ratingAvg: 4,
        ratingCount: 1,
        ratingSum: 4,
      },
    },
  });

  const ratingRes = await fn.handleWholesalerRatingWriteAggregate(db, "w_1", null, { stars: 5 });
  assert.equal(ratingRes.ratingCount, 2);
  assert.equal(ratingRes.ratingSum, 9);
  assert.equal(ratingRes.ratingAvg, 4.5);

  const saleTime = Date.now();
  const saleRes = await fn.handleSaleWriteAggregate(db, {
    saleId: "sale_1",
    before: null,
    after: {
      userId: "u_1",
      businessId: "b_1",
      clientRequestId: "req_1",
      totalPaisa: 120000,
      cogsPaisa: 90000,
      status: "COMPLETED",
      createdAtEpochMs: saleTime,
    },
  });
  assert.equal(saleRes.revenueDelta, 120000);
  assert.equal(saleRes.countDelta, 1);

  const notifRes = await fn.handleSponsorOrAdStatusNotify(
    db,
    "AD_CAMPAIGN",
    "ad_1",
    { status: "CASH_CONFIRMED_READY" },
    { ownerUid: "u_1", status: "ACTIVE", headline: "Summer Flour Sale" }
  );
  assert.equal(notifRes.nextState, "ACTIVE");

  const enqOpenRes = await fn.handleEnquiryWriteNotify(db, "enq_1", null, {
    retailerUid: "u_retailer",
    retailerName: "Madina Store",
    wholesalerOwnerUid: "u_wholesaler",
    wholesalerName: "Lahore Mandi",
    requestedItems: "10 Bags Flour",
    status: "OPEN",
  });
  assert.equal(enqOpenRes.recipientUid, "u_wholesaler");

  const enqQuoteRes = await fn.handleEnquiryWriteNotify(
    db,
    "enq_1",
    { status: "OPEN" },
    {
      retailerUid: "u_retailer",
      retailerName: "Madina Store",
      wholesalerOwnerUid: "u_wholesaler",
      wholesalerName: "Lahore Mandi",
      quoteSummary: "Rs 42,000 delivered",
      status: "QUOTED",
    }
  );
  assert.equal(enqQuoteRes.recipientUid, "u_retailer");

  const notifs = db._dump("notificationEvents");
  assert.ok(notifs[notifRes.notifId]);
  assert.ok(notifs[enqOpenRes.notifId]);
  assert.ok(notifs[enqQuoteRes.notifId]);
});

test("Wholesaler rating & ad event aggregators are strictly idempotent (zero double-counting)", async () => {
  const db = createInMemoryFirestore({
    publicWholesalers: {
      w_idem: {
        ratingAvg: 5,
        ratingCount: 1,
        ratingSum: 5,
        lastRatingMutationId: "mut_100",
      },
    },
    adCampaigns: {
      ad_idem: {
        ownerUid: "u_biz",
        businessId: "b_1",
        approvalStatus: "APPROVED",
        paymentConfirmed: true,
        paymentReceiptId: "rcpt_1",
        destinationUrl: "https://karobar.pk/deal",
        status: "ACTIVE",
        startAtEpochMs: Date.now() - 1000,
        expiresAtEpochMs: Date.now() + 86400_000,
        impressionsCount: 4,
        clicksCount: 1,
        lastEventId: "evt_0",
      },
    },
  });

  // Duplicate mutationId from client transaction must NOT double-count
  const dupRatingRes = await fn.handleWholesalerRatingWriteAggregate(db, "w_idem", null, {
    stars: 5,
    ratingMutationId: "mut_100",
  });
  assert.equal(dupRatingRes.action, "ALREADY_APPLIED");
  assert.equal(dupRatingRes.ratingCount, 1);
  assert.equal(dupRatingRes.ratingSum, 5);

  // New ad event aggregates cleanly; replay with same eventId is ALREADY_APPLIED
  const imp1 = await fn.handleAdEventAggregate(db, "ad_idem", "u1_IMPRESSION_2026-12-17", {
    eventType: "IMPRESSION",
  });
  assert.equal(imp1.action, "AGGREGATED");
  assert.equal(imp1.impressionsCount, 5);
  assert.equal(imp1.clicksCount, 1);

  const imp1Dup = await fn.handleAdEventAggregate(db, "ad_idem", "u1_IMPRESSION_2026-12-17", {
    eventType: "IMPRESSION",
  });
  assert.equal(imp1Dup.action, "ALREADY_APPLIED");
  assert.equal(imp1Dup.impressionsCount, 5);

  const click1 = await fn.handleAdEventAggregate(db, "ad_idem", "u1_CLICK_2026-12-17", {
    eventType: "CLICK",
  });
  assert.equal(click1.action, "AGGREGATED");
  assert.equal(click1.clicksCount, 2);

  // PAUSED & STOPPED pass ad cash guard cleanly
  const pausedGuard = await fn.handleEnforceAdCashGuardOnWrite(
    db,
    "ad_idem",
    { status: "ACTIVE", approvalStatus: "APPROVED", paymentConfirmed: true, paymentReceiptId: "rcpt_1", destinationUrl: "https://karobar.pk/deal", startAtEpochMs: 1, expiresAtEpochMs: 9999999999999 },
    { status: "PAUSED", approvalStatus: "APPROVED", paymentConfirmed: true, paymentReceiptId: "rcpt_1", destinationUrl: "https://karobar.pk/deal", startAtEpochMs: 1, expiresAtEpochMs: 9999999999999 }
  );
  assert.equal(pausedGuard.action, "PASSED");

  const stoppedGuard = await fn.handleEnforceAdCashGuardOnWrite(
    db,
    "ad_idem",
    { status: "PAUSED", approvalStatus: "APPROVED", paymentConfirmed: true, paymentReceiptId: "rcpt_1", destinationUrl: "https://karobar.pk/deal", startAtEpochMs: 1, expiresAtEpochMs: 9999999999999 },
    { status: "STOPPED", approvalStatus: "APPROVED", paymentConfirmed: true, paymentReceiptId: "rcpt_1", destinationUrl: "https://karobar.pk/deal", startAtEpochMs: 1, expiresAtEpochMs: 9999999999999 }
  );
  assert.equal(stoppedGuard.action, "PASSED");
});

test("Phase 6 KMR/KMW atomic allocation guarantees uniqueness under concurrency and idempotent recovery", async () => {
  const db = createInMemoryFirestore();

  // Concurrent registrations for different users allocate distinct sequential IDs
  const [r1, r2, w1] = await Promise.all([
    fn.allocateProfileIdAndProvisionProfile(db, {
      uid: "u_ret_1",
      businessType: "RETAILER",
      name: "Al-Madina Mart",
      ownerEmail: "r1@example.com",
      city: "Lahore",
      phone: "03001111111",
    }),
    fn.allocateProfileIdAndProvisionProfile(db, {
      uid: "u_ret_2",
      businessType: "RETAILER",
      name: "Khyber Store",
      ownerEmail: "r2@example.com",
      city: "Peshawar",
      phone: "03002222222",
    }),
    fn.allocateProfileIdAndProvisionProfile(db, {
      uid: "u_who_1",
      businessType: "WHOLESALER",
      name: "Punjab Flour Mandi",
      ownerEmail: "w1@example.com",
      city: "Multan",
      phone: "03003333333",
    }),
  ]);

  assert.equal(r1.profileId, "KMR-00001");
  assert.equal(r2.profileId, "KMR-00002");
  assert.equal(w1.profileId, "KMW-00001");
  assert.equal(r1.business.verificationStatus, "PENDING");
  assert.equal(r1.business.ownerFeaturesUnlocked, false);
  assert.equal(w1.business.verificationStatus, "PENDING");

  // Re-provisioning same UID + type recovers existing ID idempotently without incrementing counter
  const r1Retry = await fn.allocateProfileIdAndProvisionProfile(db, {
    uid: "u_ret_1",
    businessType: "RETAILER",
    name: "Al-Madina Mart",
    city: "Lahore",
  });
  assert.equal(r1Retry.idempotentRecovered, true);
  assert.equal(r1Retry.profileId, "KMR-00001");
  assert.equal(r1Retry.businessId, r1.businessId);
  assert.equal(db._dump("profileIdCounters").retailer.nextSeq, 3);
  assert.equal(db._dump("profileIdCounters").wholesaler.nextSeq, 2);

  // Welcome notification & initial verification application exist
  assert.ok(db._dump("verificationApplications")[`ver_${r1.businessId}`]);
  assert.ok(db._dump("notificationEvents")[`notif_welcome_${r1.businessId}`]);
});

test("Phase 6 Owner Center KMR-09987 / KMW-09987 search, verification, exact entitlement expiry, wholesaler fee & suspension", async () => {
  const now = 1_765_800_000_000;
  const db = createInMemoryFirestore({
    profileIdIndex: {
      "KMR-09987": { profileId: "KMR-09987", businessId: "biz_ret_9987", ownerUid: "u_9987_r", businessType: "RETAILER" },
      "KMW-09987": { profileId: "KMW-09987", businessId: "biz_who_9987", ownerUid: "u_9987_w", businessType: "WHOLESALER" },
    },
    businesses: {
      biz_ret_9987: {
        ownerUid: "u_9987_r",
        profileId: "KMR-09987",
        name: "Karachi Super Store",
        ownerName: "Bilal",
        ownerEmail: "bilal@shop.pk",
        businessType: "RETAILER",
        status: "ACTIVE",
        verificationStatus: "PENDING",
        ownerFeaturesUnlocked: false,
        city: "Karachi",
        phone: "03219987000",
        subscriptionStatus: "NONE",
        subscriptionExpiresAtEpochMs: 0,
      },
      biz_who_9987: {
        ownerUid: "u_9987_w",
        profileId: "KMW-09987",
        name: "Faisalabad Traders",
        ownerName: "Usman",
        ownerEmail: "usman@mandi.pk",
        businessType: "WHOLESALER",
        status: "PENDING_APPROVAL",
        verificationStatus: "PENDING",
        ownerFeaturesUnlocked: false,
        city: "Faisalabad",
        phone: "03339987000",
        subscriptionStatus: "NONE",
        subscriptionExpiresAtEpochMs: 0,
      },
    },
  });

  // Search KMR-09987 & KMW-09987 (case-insensitive / spaced)
  const retMatches = await fn.ownerSearchProfiles(db, { query: "kmr-09987" });
  assert.equal(retMatches.length, 1);
  assert.equal(retMatches[0].businessId, "biz_ret_9987");
  assert.equal(retMatches[0].profileId, "KMR-09987");

  const whoMatches = await fn.ownerSearchProfiles(db, { query: "KMW-09987" });
  assert.equal(whoMatches.length, 1);
  assert.equal(whoMatches[0].businessId, "biz_who_9987");
  assert.equal(whoMatches[0].profileId, "KMW-09987");

  // Pending profile keeps restricted features locked
  const lockedDecision = fn.evaluateFeatureAccess({
    business: retMatches[0],
    entitlement: null,
    settings: { aiAdvisorEnabled: true, customerInsightsGateEnabled: true },
    featureKey: "ai_advisor",
    nowMs: now,
  });
  assert.equal(lockedDecision.allowed, false);

  // Granular entitlement with exact expiry boundary check (allowed at exp-1, denied at exp)
  const exactExpiry = now + 10_000;
  await fn.ownerSetFeatureEntitlement(db, {
    actorUid: "owner_1",
    actorEmail: "mypvtworkspace@gmail.com",
    businessId: "biz_ret_9987",
    featureKey: "customer_insights",
    enabled: true,
    expiresAtEpochMs: exactExpiry,
    note: "Trial unlock",
    nowMs: now,
  });
  const entDoc = (await db.collection("businesses").doc("biz_ret_9987").collection("entitlements").doc("customer_insights").get()).data();
  assert.equal(
    fn.evaluateFeatureAccess({ business: retMatches[0], entitlement: entDoc, settings: {}, featureKey: "customer_insights", nowMs: exactExpiry - 1 }).allowed,
    true
  );
  assert.equal(
    fn.evaluateFeatureAccess({ business: retMatches[0], entitlement: entDoc, settings: {}, featureKey: "customer_insights", nowMs: exactExpiry }).allowed,
    false
  );

  // Owner verifies retailer + approves & records wholesaler fee -> immutable approval & payment ledgers created
  await fn.ownerReviewVerification(db, {
    actorUid: "owner_1",
    actorEmail: "mypvtworkspace@gmail.com",
    businessId: "biz_ret_9987",
    decision: "VERIFIED",
    reason: "CNIC & shop verified",
    nowMs: now,
  });
  const updatedRet = (await db.collection("businesses").doc("biz_ret_9987").get()).data();
  assert.equal(updatedRet.verificationStatus, "VERIFIED");
  assert.equal(
    fn.evaluateFeatureAccess({ business: updatedRet, entitlement: null, settings: { aiAdvisorEnabled: true }, featureKey: "ai_advisor", nowMs: now }).allowed,
    true
  );

  await fn.ownerApproveWholesaler(db, {
    actorUid: "owner_1",
    actorEmail: "mypvtworkspace@gmail.com",
    businessId: "biz_who_9987",
    newStatus: "APPROVED",
    reason: "Mandi license verified",
    nowMs: now,
  });
  await fn.ownerRecordWholesalerFee(db, {
    actorUid: "owner_1",
    actorEmail: "mypvtworkspace@gmail.com",
    businessId: "biz_who_9987",
    amountPaisa: 250000,
    paymentMethod: "CASH",
    paymentRef: "FEE-2026-88",
    periodDays: 30,
    note: "Monthly fee received",
    nowMs: now,
  });
  assert.equal(Object.keys(db._dump("wholesalerApprovals")).length, 1);
  assert.equal(Object.keys(db._dump("wholesalerPayments")).length, 1);

  // Suspension requires reason and immediately denies feature access
  await assert.rejects(
    () => fn.ownerSuspendOrRestoreAccount(db, { actorUid: "owner_1", actorEmail: "mypvtworkspace@gmail.com", businessId: "biz_ret_9987", suspend: true, reason: "", nowMs: now }),
    /Mandatory audit reason/
  );
  await fn.ownerSuspendOrRestoreAccount(db, {
    actorUid: "owner_1",
    actorEmail: "mypvtworkspace@gmail.com",
    businessId: "biz_ret_9987",
    suspend: true,
    reason: "Policy audit hold",
    nowMs: now + 1,
  });
  const suspendedRet = (await db.collection("businesses").doc("biz_ret_9987").get()).data();
  assert.equal(
    fn.evaluateFeatureAccess({ business: suspendedRet, entitlement: null, settings: {}, featureKey: "ai_advisor", nowMs: now + 1 }).reasonCode,
    "ACCOUNT_SUSPENDED"
  );
});

test("Phase 6 migrateLegacyProfileIds backfills missing KMR/KMW IDs idempotently", async () => {
  const db = createInMemoryFirestore({
    businesses: {
      legacy_b1: {
        ownerUid: "u_leg_1",
        name: "Legacy General Store",
        businessType: "RETAILER",
        status: "ACTIVE",
        city: "Sialkot",
        phone: "0300",
        category: "Grocery",
        createdAtEpochMs: 1_700_000_000_000,
      },
    },
  });
  const firstRun = await fn.migrateLegacyProfileIds(db, 50);
  assert.equal(firstRun.migrated, 1);
  assert.equal((await db.collection("businesses").doc("legacy_b1").get()).data().profileId, "KMR-00001");

  const secondRun = await fn.migrateLegacyProfileIds(db, 50);
  assert.equal(secondRun.migrated, 0);
});


