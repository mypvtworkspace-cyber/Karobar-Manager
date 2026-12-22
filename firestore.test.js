const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_retailer_1";
const BOB_UID = "bob_wholesaler_2";
const OWNER_UID = "owner_admin_0";
const OWNER_EMAIL = "mypvtworkspace@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users are denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("businesses").where("ownerUid", "==", ALICE_UID).get());
  await assertFails(unauth.collection("publicWholesalers").where("approvalStatus", "==", "APPROVED").get());
  await assertFails(unauth.collection("announcements").where("status", "==", "ACTIVE").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("products").get());
  await assertFails(unauth.collection("ownerMessages").where("recipientUid", "==", ALICE_UID).get());
  await assertFails(unauth.collection("adCampaigns").where("status", "==", "ACTIVE").get());
  await assertFails(unauth.collection("sponsorApplications").where("applicantUid", "==", ALICE_UID).get());
});

test("User profile lifecycle state, registrationState updates & cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice Store",
      activeBusinessId: "",
      preferredLanguage: "en",
      registrationState: "USER_PROFILE_PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid state progression to DASHBOARD_OPERATIONAL
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(
      {
        uid: ALICE_UID,
        email: "alice@example.com",
        displayName: "Alice Store",
        activeBusinessId: "biz_alice_1",
        registrationState: "DASHBOARD_OPERATIONAL",
        updatedAt: pastDate(1000),
      },
      { merge: true }
    )
  );

  // Reject ghost role field on profile
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      uid: BOB_UID,
      email: "bob@example.com",
      displayName: "Bob",
      activeBusinessId: "biz_bob_1",
      isAdmin: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: pastDate(1000) }));
});

test("Email spoofing & privilege escalation to Admin / Entitlements are blocked", async () => {
  const spoofedDb = testEnv.authenticatedContext("spoof_uid", { email: OWNER_EMAIL, email_verified: false }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const now = pastDate();

  await assertFails(
    spoofedDb.collection("admins").doc("spoof_uid").set({
      uid: "spoof_uid",
      email: OWNER_EMAIL,
      grantedAt: now,
    })
  );

  await assertSucceeds(
    ownerDb.collection("admins").doc(OWNER_UID).set({
      uid: OWNER_UID,
      email: OWNER_EMAIL,
      grantedAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("businesses").doc("biz_alice_1").collection("entitlements").doc("customer_insights").set({
      businessId: "biz_alice_1",
      ownerUid: ALICE_UID,
      featureKey: "customer_insights",
      enabled: true,
      grantedByUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_alice_1").collection("entitlements").doc("customer_insights").set({
      businessId: "biz_alice_1",
      ownerUid: ALICE_UID,
      featureKey: "customer_insights",
      enabled: true,
      grantedByUid: OWNER_UID,
      note: "Verified retailer",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("businesses").doc("biz_alice_1").collection("entitlements").doc("customer_insights").get()
  );
});

test("Business creation, Wholesaler pending approval & O(1) incremental ratingSum isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const now = pastDate();

  await assertFails(
    bobDb.collection("businesses").doc("biz_bob_1").set({
      ownerUid: BOB_UID,
      name: "Bob Wholesale",
      businessType: "WHOLESALER",
      status: "APPROVED",
      city: "Lahore",
      phone: "03001234567",
      category: "Grocery",
      taxRateBps: 0,
      allowNegativeStock: false,
      subscriptionStatus: "NONE",
      subscriptionExpiresAtEpochMs: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("businesses").doc("biz_bob_1").set({
      ownerUid: BOB_UID,
      name: "Bob Wholesale",
      businessType: "WHOLESALER",
      status: "PENDING_APPROVAL",
      city: "Lahore",
      phone: "03001234567",
      category: "Grocery",
      taxRateBps: 0,
      allowNegativeStock: false,
      subscriptionStatus: "NONE",
      subscriptionExpiresAtEpochMs: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("publicWholesalers").doc("biz_bob_1").set({
      businessId: "biz_bob_1",
      ownerUid: BOB_UID,
      name: "Bob Wholesale",
      city: "Lahore",
      category: "Grocery",
      approvalStatus: "PENDING_APPROVAL",
      catalogSummary: "Flour, Rice, Sugar",
      moqText: "10 Bags",
      ratingAvg: 0,
      ratingCount: 0,
      ratingSum: 0,
      sponsoredUntilEpochMs: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    ownerDb.collection("publicWholesalers").doc("biz_bob_1").update({
      approvalStatus: "APPROVED",
      updatedAt: pastDate(1000),
    })
  );

  const batch = aliceDb.batch();
  batch.set(aliceDb.collection("publicWholesalers").doc("biz_bob_1").collection("ratings").doc(ALICE_UID), {
    wholesalerId: "biz_bob_1",
    reviewerUid: ALICE_UID,
    reviewerName: "Alice Store",
    stars: 5,
    comment: "Fast Lahore delivery",
    reported: false,
    ratingMutationId: "mut_alice_1",
    createdAt: pastDate(500),
    updatedAt: pastDate(500),
  });
  batch.update(aliceDb.collection("publicWholesalers").doc("biz_bob_1"), {
    ratingAvg: 5,
    ratingCount: 1,
    ratingSum: 5,
    lastRatingMutationId: "mut_alice_1",
    updatedAt: pastDate(500),
  });
  await assertSucceeds(batch.commit());
});

test("POS sales, soft-delete product tombstones & financial immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_1").set({
      userId: ALICE_UID,
      businessId: "biz_alice_1",
      name: "Basmati Rice",
      category: "Grains",
      sku: "RICE-50",
      baseUnit: "KG",
      packUnit: "Bori",
      packToBaseMultiplier: 50,
      costPricePaisa: 28000,
      sellingPricePaisa: 34000,
      stockBaseUnits: 200,
      lowStockThreshold: 25,
      photoUri: "",
      isDeleted: false,
      deletedAtEpochMs: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Soft delete tombstone update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("products").doc("prod_1").update({
      isDeleted: true,
      deletedAtEpochMs: Date.now() - 500,
      updatedAt: pastDate(500),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sales").doc("sale_1").set({
      userId: ALICE_UID,
      businessId: "biz_alice_1",
      clientRequestId: "req_101",
      customerName: "Walk-in Customer",
      subtotalPaisa: 68000,
      discountPaisa: 0,
      taxPaisa: 0,
      totalPaisa: 68000,
      cogsPaisa: 56000,
      cashPaidPaisa: 68000,
      digitalPaidPaisa: 0,
      creditPaisa: 0,
      paymentMethod: "CASH",
      status: "COMPLETED",
      itemsSummary: "Basmati Rice x2 KG",
      createdAtEpochMs: Date.now() - 2000,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("sales").doc("sale_1").update({
      totalPaisa: 1000,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("sales").doc("sale_1").delete());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("sales").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("sales").get());
});

test("Owner Inbox messages enforce STRICT UNREAD retention (cannot be deleted even by admin)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const createdMs = Date.now() - 10 * 60 * 60 * 1000; // 10 hours ago

  // Non-admin cannot forge an owner message
  await assertFails(
    aliceDb.collection("ownerMessages").doc("msg_forged").set({
      senderId: ALICE_UID,
      recipientUid: BOB_UID,
      recipientScope: "DIRECT",
      title: "Fake Owner",
      messageText: "Pay me cash",
      createdAtEpochMs: createdMs,
      expiresAtEpochMs: 0,
      readStatus: "UNREAD",
      readAtEpochMs: 0,
      deliveryStatus: "SENT",
      deletedAtEpochMs: 0,
    })
  );

  // Admin creates UNREAD direct message
  await assertSucceeds(
    ownerDb.collection("ownerMessages").doc("msg_1").set({
      senderId: OWNER_UID,
      recipientUid: ALICE_UID,
      recipientScope: "DIRECT",
      title: "Verify your store",
      messageText: "Please review your wholesale settlement.",
      createdAtEpochMs: createdMs,
      expiresAtEpochMs: createdMs + 3600_000, // already past expiry!
      readStatus: "UNREAD",
      readAtEpochMs: 0,
      deliveryStatus: "SENT",
      deletedAtEpochMs: 0,
    })
  );

  // NON-NEGOTIABLE: Neither recipient nor admin can delete or soft-delete an UNREAD message
  await assertFails(aliceDb.collection("ownerMessages").doc("msg_1").delete());
  await assertFails(ownerDb.collection("ownerMessages").doc("msg_1").delete());
  await assertFails(
    ownerDb.collection("ownerMessages").doc("msg_1").update({
      deletedAtEpochMs: Date.now(),
    })
  );
  // Another unrelated user (Bob) cannot read Alice's direct message
  await assertFails(bobDb.collection("ownerMessages").doc("msg_1").get());

  // Recipient can explicitly Mark as Read
  await assertSucceeds(
    aliceDb.collection("ownerMessages").doc("msg_1").set(
      {
        readStatus: "READ",
        readAtEpochMs: Date.now(),
      },
      { merge: true }
    )
  );

  // Once explicitly READ, admin cleanup is allowed
  await assertSucceeds(ownerDb.collection("ownerMessages").doc("msg_1").delete());

  // Broadcast message per-user receipt isolation
  await assertSucceeds(
    ownerDb.collection("ownerMessages").doc("msg_broadcast").set({
      senderId: OWNER_UID,
      recipientUid: "",
      recipientScope: "ALL",
      title: "Ramzan Schedule Update",
      messageText: "Platform maintenance window tonight.",
      createdAtEpochMs: createdMs,
      expiresAtEpochMs: createdMs + 3600_000,
      readStatus: "UNREAD",
      readAtEpochMs: 0,
      deliveryStatus: "SENT",
      deletedAtEpochMs: 0,
    })
  );
  // Individual recipient CANNOT mutate shared broadcast document
  await assertFails(
    aliceDb.collection("ownerMessages").doc("msg_broadcast").update({
      readStatus: "READ",
      readAtEpochMs: Date.now(),
    })
  );
  // Recipient records per-user receipt cleanly
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("messageReceipts").doc("msg_broadcast").set({
      messageId: "msg_broadcast",
      userId: ALICE_UID,
      readStatus: "READ",
      readAtEpochMs: Date.now(),
      updatedAt: pastDate(500),
    })
  );
  // Other user cannot read or tamper Alice's receipt
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("messageReceipts").doc("msg_broadcast").get()
  );
});

test("Notification events isolate recipients, allow verified enquiry notifications, and block tampering", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();

  await assertSucceeds(
    ownerDb.collection("notificationEvents").doc("notif_1").set({
      recipientUid: ALICE_UID,
      category: "SPONSORSHIP",
      title: "Sponsorship Reviewed",
      body: "Awaiting manual cash confirmation.",
      targetRoute: "advertise_with_us",
      dedupKey: "spon_notif_1",
      readAtEpochMs: 0,
      deliveryStatus: "DELIVERED",
      createdAtEpochMs: Date.now() - 1000,
    })
  );

  await assertSucceeds(aliceDb.collection("notificationEvents").doc("notif_1").get());
  await assertFails(bobDb.collection("notificationEvents").doc("notif_1").get());
  await assertSucceeds(
    aliceDb.collection("notificationEvents").doc("notif_1").set({ readAtEpochMs: Date.now() }, { merge: true })
  );
  await assertFails(aliceDb.collection("notificationEvents").doc("notif_1").delete());

  // Spoofed cross-user notification without backing enquiry is denied
  await assertFails(
    aliceDb.collection("notificationEvents").doc("notif_forged_enq").set({
      recipientUid: BOB_UID,
      senderUid: ALICE_UID,
      sourceId: "missing_enq",
      category: "ENQUIRY",
      title: "Forged",
      body: "No enquiry doc",
      targetRoute: "discover_wholesalers",
      dedupKey: "forged_enq",
      readAtEpochMs: 0,
      deliveryStatus: "DELIVERED",
      createdAtEpochMs: Date.now() - 1000,
    })
  );

  // Real enquiry enables retailer -> wholesaler notification and wholesaler -> retailer quote notification
  const now = pastDate();
  await assertSucceeds(
    aliceDb.collection("enquiries").doc("enq_1").set({
      retailerUid: ALICE_UID,
      retailerBusinessId: "biz_alice_1",
      retailerName: "Alice Store",
      wholesalerBusinessId: "biz_bob_1",
      wholesalerOwnerUid: BOB_UID,
      wholesalerName: "Bob Wholesale",
      requestedItems: "Sugar x5 bags",
      message: "Need price",
      status: "OPEN",
      quoteSummary: "",
      quoteAmountPaisa: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("notificationEvents").doc("notif_enq_1").set({
      recipientUid: BOB_UID,
      senderUid: ALICE_UID,
      sourceId: "enq_1",
      category: "ENQUIRY",
      title: "New Wholesale Enquiry",
      body: "Sugar x5 bags",
      targetRoute: "discover_wholesalers",
      dedupKey: "ENQUIRY_enq_1",
      readAtEpochMs: 0,
      deliveryStatus: "DELIVERED",
      createdAtEpochMs: Date.now() - 500,
    })
  );
  await assertSucceeds(
    bobDb.collection("notificationEvents").doc("notif_quote_1").set({
      recipientUid: ALICE_UID,
      senderUid: BOB_UID,
      sourceId: "enq_1",
      category: "ENQUIRY_QUOTE",
      title: "Quote Received",
      body: "Rs 32,000 for 5 bags",
      targetRoute: "discover_wholesalers",
      dedupKey: "ENQUIRY_QUOTE_enq_1",
      readAtEpochMs: 0,
      deliveryStatus: "DELIVERED",
      createdAtEpochMs: Date.now() - 200,
    })
  );
});

test("Sponsor Applications block self-approval and allow Owner lifecycle transitions", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const nowMs = Date.now() - 1000;

  // Applicant cannot submit with pre-approved state
  await assertFails(
    bobDb.collection("sponsorApplications").doc("spon_bad").set({
      applicantUid: BOB_UID,
      businessId: "biz_bob_1",
      businessName: "Bob Wholesale",
      contactName: "Bob",
      contactPhone: "0300",
      city: "Lahore",
      category: "Grocery",
      packageTier: "GOLD",
      headline: "Self Approved",
      message: "Attempt bypass",
      targetPlacement: "DISCOVER_WHOLESALERS",
      budgetPaisa: 500000,
      state: "ACTIVE",
      createdAtEpochMs: nowMs,
      updatedAtEpochMs: nowMs,
    })
  );

  await assertSucceeds(
    bobDb.collection("sponsorApplications").doc("spon_1").set({
      applicantUid: BOB_UID,
      businessId: "biz_bob_1",
      businessName: "Bob Wholesale",
      contactName: "Bob",
      contactPhone: "0300",
      city: "Lahore",
      category: "Grocery",
      packageTier: "GOLD",
      headline: "Wholesale Sugar Sponsor",
      message: "Top of mandi discovery",
      targetPlacement: "DISCOVER_WHOLESALERS",
      budgetPaisa: 500000,
      state: "SPONSOR_APPLICATION_SUBMITTED",
      createdAtEpochMs: nowMs,
      updatedAtEpochMs: nowMs,
    })
  );

  // Applicant cannot promote own application
  await assertFails(
    bobDb.collection("sponsorApplications").doc("spon_1").update({
      state: "ACTIVE",
      updatedAtEpochMs: Date.now(),
    })
  );

  // Owner updates lifecycle cleanly with domain SponsorLifecycleState values
  await assertSucceeds(
    ownerDb.collection("sponsorApplications").doc("spon_1").set(
      {
        state: "CHANGES_REQUESTED",
        ownerNote: "Clarify city target",
        updatedAtEpochMs: Date.now(),
      },
      { merge: true }
    )
  );
  await assertSucceeds(
    ownerDb.collection("sponsorApplications").doc("spon_1").set(
      {
        state: "APPROVED",
        ownerNote: "Approved, collect cash receipt",
        updatedAtEpochMs: Date.now(),
      },
      { merge: true }
    )
  );
});

test("Ad Campaigns enforce Cash-Before-Activation guard, URL validation & immutable cash ledger", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const nowMs = Date.now() - 1000;

  // Reject unsafe HTTP / javascript destination URLs
  await assertFails(
    bobDb.collection("adCampaigns").doc("ad_bad_url").set({
      businessId: "biz_bob_1",
      ownerUid: BOB_UID,
      businessName: "Bob Wholesale",
      sponsorApplicationId: "",
      format: "BANNER",
      placement: "RETAILER_DASHBOARD_BANNER",
      headline: "Bad URL Ad",
      description: "Unsafe",
      mediaUrl: "https://cdn.example.com/banner.png",
      thumbnailUrl: "",
      mediaDurationSec: 0,
      ctaAction: "LEARN_MORE",
      destinationUrl: "http://insecure.example.com",
      targetCity: "Lahore",
      audience: "RETAILERS",
      amountPaisa: 350000,
      paymentRef: "CASH-1",
      approvalStatus: "PENDING_REVIEW",
      paymentConfirmed: false,
      paymentReceiptId: "",
      status: "PENDING_OWNER_REVIEW",
      startAtEpochMs: nowMs,
      expiresAtEpochMs: nowMs + 86400000,
      dailyStartMinute: 540,
      dailyEndMinute: 1320,
      timezoneId: "Asia/Karachi",
      priority: 5,
      maxDailyFrequency: 10,
      impressionsCount: 0,
      clicksCount: 0,
      createdAtEpochMs: nowMs,
      updatedAtEpochMs: nowMs,
    })
  );

  // Valid submission succeeds
  await assertSucceeds(
    bobDb.collection("adCampaigns").doc("ad_1").set({
      businessId: "biz_bob_1",
      ownerUid: BOB_UID,
      businessName: "Bob Wholesale",
      sponsorApplicationId: "",
      format: "BANNER",
      placement: "RETAILER_DASHBOARD_BANNER",
      headline: "Wholesale Atta Discount",
      description: "Special 20kg bag pricing",
      mediaUrl: "https://cdn.example.com/atta.jpg",
      thumbnailUrl: "",
      mediaDurationSec: 0,
      ctaAction: "OPEN_WHOLESALER",
      destinationUrl: "karobar://discover_wholesalers",
      targetCity: "Lahore",
      audience: "RETAILERS",
      amountPaisa: 350000,
      paymentRef: "CASH-PENDING",
      approvalStatus: "PENDING_REVIEW",
      paymentConfirmed: false,
      paymentReceiptId: "",
      status: "PENDING_OWNER_REVIEW",
      startAtEpochMs: nowMs,
      expiresAtEpochMs: nowMs + 86400000 * 14,
      dailyStartMinute: 540,
      dailyEndMinute: 1320,
      timezoneId: "Asia/Karachi",
      priority: 8,
      maxDailyFrequency: 10,
      impressionsCount: 0,
      clicksCount: 0,
      createdAtEpochMs: nowMs,
      updatedAtEpochMs: nowMs,
    })
  );

  // MANDATORY CASH GUARD: Even Owner CANNOT set ACTIVE without approval + paymentConfirmed + receiptId
  await assertFails(
    ownerDb.collection("adCampaigns").doc("ad_1").set(
      {
        approvalStatus: "APPROVED",
        paymentConfirmed: false,
        paymentReceiptId: "",
        status: "ACTIVE",
        updatedAtEpochMs: Date.now(),
      },
      { merge: true }
    )
  );

  // Non-admin cannot forge an adPayment cash receipt
  await assertFails(
    bobDb.collection("adPayments").doc("cash_forged").set({
      campaignId: "ad_1",
      applicationId: "",
      businessId: "biz_bob_1",
      payerUid: BOB_UID,
      businessName: "Bob Wholesale",
      amountPaisa: 350000,
      paymentMethod: "CASH",
      paymentRef: "FORGED",
      receivedByUid: BOB_UID,
      confirmedAtEpochMs: Date.now(),
      note: "Forged",
    })
  );

  // Owner records immutable manual cash receipt & activates ad
  await assertSucceeds(
    ownerDb.collection("adPayments").doc("cash_1").set({
      campaignId: "ad_1",
      applicationId: "",
      businessId: "biz_bob_1",
      payerUid: BOB_UID,
      businessName: "Bob Wholesale",
      amountPaisa: 350000,
      paymentMethod: "CASH",
      paymentRef: "RCPT-2026-001",
      receivedByUid: OWNER_UID,
      confirmedAtEpochMs: Date.now(),
      note: "Cash received at Lahore office",
    })
  );

  // Receipt ledger is strictly immutable
  await assertFails(ownerDb.collection("adPayments").doc("cash_1").update({ amountPaisa: 100 }));
  await assertFails(ownerDb.collection("adPayments").doc("cash_1").delete());

  // Now activation succeeds
  await assertSucceeds(
    ownerDb.collection("adCampaigns").doc("ad_1").set(
      {
        approvalStatus: "APPROVED",
        paymentConfirmed: true,
        paymentReceiptId: "cash_1",
        status: "ACTIVE",
        updatedAtEpochMs: Date.now(),
      },
      { merge: true }
    )
  );

  // Raw increment without deduplicated event document MUST FAIL
  await assertFails(
    aliceDb.collection("adCampaigns").doc("ad_1").update({
      impressionsCount: 1,
      updatedAtEpochMs: Date.now(),
    })
  );

  // Deduplicated atomic batch: events/{uid}_IMPRESSION_{dayKey} + +1 increment SUCCEEDS once
  const dayKey = new Date().toISOString().slice(0, 10);
  const impEventId = `${ALICE_UID}_IMPRESSION_${dayKey}`;
  const impBatch = aliceDb.batch();
  impBatch.set(aliceDb.collection("adCampaigns").doc("ad_1").collection("events").doc(impEventId), {
    uid: ALICE_UID,
    campaignId: "ad_1",
    eventType: "IMPRESSION",
    dayKey,
    createdAtEpochMs: Date.now(),
  });
  impBatch.update(aliceDb.collection("adCampaigns").doc("ad_1"), {
    impressionsCount: 1,
    lastEventId: impEventId,
    updatedAtEpochMs: Date.now(),
  });
  await assertSucceeds(impBatch.commit());

  // Same-day replay of IMPRESSION event MUST FAIL
  const replayBatch = aliceDb.batch();
  replayBatch.set(aliceDb.collection("adCampaigns").doc("ad_1").collection("events").doc(impEventId), {
    uid: ALICE_UID,
    campaignId: "ad_1",
    eventType: "IMPRESSION",
    dayKey,
    createdAtEpochMs: Date.now(),
  });
  replayBatch.update(aliceDb.collection("adCampaigns").doc("ad_1"), {
    impressionsCount: 2,
    lastEventId: impEventId,
    updatedAtEpochMs: Date.now(),
  });
  await assertFails(replayBatch.commit());

  // Separate CLICK event for same day SUCCEEDS once
  const clickEventId = `${ALICE_UID}_CLICK_${dayKey}`;
  const clickBatch = aliceDb.batch();
  clickBatch.set(aliceDb.collection("adCampaigns").doc("ad_1").collection("events").doc(clickEventId), {
    uid: ALICE_UID,
    campaignId: "ad_1",
    eventType: "CLICK",
    dayKey,
    createdAtEpochMs: Date.now(),
  });
  clickBatch.update(aliceDb.collection("adCampaigns").doc("ad_1"), {
    clicksCount: 1,
    lastEventId: clickEventId,
    updatedAtEpochMs: Date.now(),
  });
  await assertSucceeds(clickBatch.commit());

  // Cannot inflate impressions by +100 even with an event doc
  await assertFails(
    aliceDb.collection("adCampaigns").doc("ad_1").update({
      impressionsCount: 101,
      lastEventId: clickEventId,
      updatedAtEpochMs: Date.now(),
    })
  );
});

test("PlatformConfig allows versioned admin updates & blocks non-admin writes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const now = pastDate();

  await assertFails(
    aliceDb.collection("platformConfig").doc("settings").set({
      monthlySubscriptionFeePaisa: 0,
      sponsorshipFeePaisa: 0,
      advertisementFeePaisa: 0,
      announcementDefaultDays: 3,
      configurationVersion: 2,
      updatedByUid: ALICE_UID,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    ownerDb.collection("platformConfig").doc("settings").set(
      {
        monthlySubscriptionFeePaisa: 250000,
        sponsorshipFeePaisa: 500000,
        advertisementFeePaisa: 350000,
        announcementDefaultDays: 3,
        configurationVersion: 2,
        registrationEnabled: true,
        retailerEnabled: true,
        wholesalerSignupEnabled: true,
        sponsorshipEnabled: true,
        adsEnabled: true,
        retailerBannerPlacementEnabled: true,
        discoverPlacementEnabled: true,
        bestWholesalersPlacementEnabled: true,
        allowedAdFormats: ["BANNER", "VIDEO", "PROMO_CARD"],
        defaultTimezoneId: "Asia/Karachi",
        maxAdDurationDays: 90,
        offlineSyncIntervalMinutes: 15,
        syncBatchLimit: 50,
        aiAdvisorEnabled: true,
        customerInsightsGateEnabled: true,
        updatedByUid: OWNER_UID,
        updatedAtEpochMs: Date.now() - 500,
        updatedAt: now,
      },
      { merge: true }
    )
  );

  await assertSucceeds(aliceDb.collection("platformConfig").doc("settings").get());
});

test("Dual-admin bootstrap, custom claim, explicit revocation & config history immutability", async () => {
  const secondOwnerUid = "owner_admin_2";
  const claimAdminUid = "claim_admin_3";
  const owner2Db = testEnv
    .authenticatedContext(secondOwnerUid, { email: "zk0967518@gmail.com", email_verified: true })
    .firestore();
  const claimAdminDb = testEnv
    .authenticatedContext(claimAdminUid, { email: "ops@launchly.pk", email_verified: true, admin: true })
    .firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const now = pastDate();

  // Second admin email zk0967518@gmail.com can bootstrap its own ACTIVE admin record
  await assertSucceeds(
    owner2Db.collection("admins").doc(secondOwnerUid).set({
      uid: secondOwnerUid,
      email: "zk0967518@gmail.com",
      status: "ACTIVE",
      role: "OWNER_ADMIN",
      grantedAt: now,
    })
  );

  // Custom-claim admin can read audit logs and write immutable platformConfigHistory snapshot
  await assertSucceeds(
    claimAdminDb.collection("platformConfigHistory").doc("v2").set({
      configurationVersion: 2,
      savedByUid: claimAdminUid,
      savedAtEpochMs: Date.now(),
      configJson: JSON.stringify({ configurationVersion: 2, monthlySubscriptionFeePaisa: 250000 }),
    })
  );
  await assertSucceeds(claimAdminDb.collection("platformConfigHistory").doc("v2").get());
  await assertFails(claimAdminDb.collection("platformConfigHistory").doc("v2").update({ configurationVersion: 3 }));
  await assertFails(claimAdminDb.collection("platformConfigHistory").doc("v2").delete());
  await assertFails(aliceDb.collection("platformConfigHistory").doc("v2").get());

  // Revoking secondOwnerUid blocks admin access immediately even though its email is in bootstrap list
  await assertSucceeds(
    claimAdminDb.collection("admins").doc(secondOwnerUid).update({
      status: "REVOKED",
      grantedAt: now,
    })
  );
  await assertFails(owner2Db.collection("ownerAuditLogs").get());
  await assertFails(
    owner2Db.collection("platformConfigHistory").doc("v3").set({
      configurationVersion: 3,
      savedByUid: secondOwnerUid,
      savedAtEpochMs: Date.now(),
      configJson: "{}",
    })
  );
});

test("Advertiser creative edit in CHANGES_REQUESTED & Pause/Resume/Stop after cash approval", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const nowMs = Date.now() - 2000;

  await assertSucceeds(
    bobDb.collection("adCampaigns").doc("ad_edit_1").set({
      businessId: "biz_bob_1",
      ownerUid: BOB_UID,
      businessName: "Bob Wholesale",
      sponsorApplicationId: "",
      format: "PROMO_CARD",
      placement: "DISCOVER_WHOLESALERS",
      headline: "Initial Headline",
      description: "Initial desc",
      mediaUrl: "",
      thumbnailUrl: "",
      mediaDurationSec: 0,
      ctaAction: "OPEN_WHOLESALER",
      destinationUrl: "karobar://discover_wholesalers",
      targetCity: "Karachi",
      audience: "RETAILERS",
      amountPaisa: 350000,
      paymentRef: "CASH-1",
      approvalStatus: "PENDING_REVIEW",
      paymentConfirmed: false,
      paymentReceiptId: "",
      status: "PENDING_OWNER_REVIEW",
      startAtEpochMs: nowMs,
      expiresAtEpochMs: nowMs + 86400000 * 7,
      dailyStartMinute: 480,
      dailyEndMinute: 1320,
      timezoneId: "Asia/Karachi",
      priority: 5,
      maxDailyFrequency: 5,
      impressionsCount: 0,
      clicksCount: 0,
      createdAtEpochMs: nowMs,
      updatedAtEpochMs: nowMs,
    })
  );

  // Advertiser cannot self-pause before approval/cash confirmation
  await assertFails(
    bobDb.collection("adCampaigns").doc("ad_edit_1").update({
      status: "PAUSED",
      updatedAtEpochMs: Date.now(),
    })
  );

  // Owner requests changes
  await assertSucceeds(
    ownerDb.collection("adCampaigns").doc("ad_edit_1").update({
      approvalStatus: "CHANGES_REQUESTED",
      status: "CHANGES_REQUESTED",
      reviewReason: "Clarify city",
      updatedAtEpochMs: Date.now(),
    })
  );

  // Advertiser edits headline & resets back to PENDING_REVIEW / PENDING_OWNER_REVIEW
  await assertSucceeds(
    bobDb.collection("adCampaigns").doc("ad_edit_1").update({
      headline: "Updated Mandi Promo",
      targetCity: "Lahore",
      approvalStatus: "PENDING_REVIEW",
      status: "PENDING_OWNER_REVIEW",
      updatedAtEpochMs: Date.now(),
    })
  );

  // Owner records cash receipt and activates campaign
  await assertSucceeds(
    ownerDb.collection("adPayments").doc("rcpt_edit_1").set({
      campaignId: "ad_edit_1",
      applicationId: "",
      businessId: "biz_bob_1",
      payerUid: BOB_UID,
      businessName: "Bob Wholesale",
      amountPaisa: 350000,
      paymentMethod: "CASH",
      paymentRef: "CASH-RCPT-EDIT",
      receivedByUid: OWNER_UID,
      confirmedAtEpochMs: Date.now(),
      note: "Cash received",
    })
  );
  await assertSucceeds(
    ownerDb.collection("adCampaigns").doc("ad_edit_1").update({
      approvalStatus: "APPROVED",
      paymentConfirmed: true,
      paymentReceiptId: "rcpt_edit_1",
      status: "ACTIVE",
      updatedAtEpochMs: Date.now(),
    })
  );

  // Now advertiser can PAUSE -> RESUME (ACTIVE) -> STOP own approved paid ad
  await assertSucceeds(
    bobDb.collection("adCampaigns").doc("ad_edit_1").update({
      status: "PAUSED",
      updatedAtEpochMs: Date.now(),
    })
  );
  await assertSucceeds(
    bobDb.collection("adCampaigns").doc("ad_edit_1").update({
      status: "ACTIVE",
      updatedAtEpochMs: Date.now(),
    })
  );
  await assertSucceeds(
    bobDb.collection("adCampaigns").doc("ad_edit_1").update({
      status: "STOPPED",
      updatedAtEpochMs: Date.now(),
    })
  );
});

test("Phase 6 KMR/KMW atomic allocation, immutable profileId, zero client self-verification, and immutable wholesaler ledgers", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const now = pastDate();

  // Atomic transaction creates counter + profileIdIndex + provisioning lock + business (PENDING verification)
  const batch = aliceDb.batch();
  batch.set(aliceDb.collection("profileIdCounters").doc("retailer"), {
    prefix: "KMR",
    nextSeq: 2,
    updatedAt: now,
  });
  batch.set(aliceDb.collection("profileIdIndex").doc("KMR-00001"), {
    profileId: "KMR-00001",
    businessId: "biz_alice_kmr",
    ownerUid: ALICE_UID,
    businessType: "RETAILER",
    createdAtEpochMs: Date.now(),
  });
  batch.set(aliceDb.collection("profileProvisioningLocks").doc(`${ALICE_UID}_RETAILER`), {
    uid: ALICE_UID,
    businessType: "RETAILER",
    businessId: "biz_alice_kmr",
    profileId: "KMR-00001",
    createdAtEpochMs: Date.now(),
  });
  batch.set(aliceDb.collection("businesses").doc("biz_alice_kmr"), {
    ownerUid: ALICE_UID,
    profileId: "KMR-00001",
    name: "Alice KMR Store",
    businessType: "RETAILER",
    status: "ACTIVE",
    verificationStatus: "PENDING",
    ownerFeaturesUnlocked: false,
    city: "Lahore",
    phone: "03001234567",
    category: "Grocery",
    taxRateBps: 0,
    allowNegativeStock: false,
    subscriptionStatus: "NONE",
    subscriptionExpiresAtEpochMs: 0,
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(batch.commit());

  // Permanent profileId CANNOT be mutated or deleted by owner or anyone else
  await assertFails(
    aliceDb.collection("businesses").doc("biz_alice_kmr").update({
      profileId: "KMR-99999",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("profileIdIndex").doc("KMR-00001").update({
      ownerUid: BOB_UID,
    })
  );
  await assertFails(aliceDb.collection("profileIdIndex").doc("KMR-00001").delete());

  // Non-admin CANNOT self-verify or self-unlock features
  await assertFails(
    aliceDb.collection("businesses").doc("biz_alice_kmr").update({
      verificationStatus: "VERIFIED",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("verificationApplications").doc("ver_biz_alice_kmr").set({
      applicationId: "ver_biz_alice_kmr",
      businessId: "biz_alice_kmr",
      profileId: "KMR-00001",
      applicantUid: ALICE_UID,
      businessName: "Alice KMR Store",
      businessType: "RETAILER",
      status: "VERIFIED",
      submittedAtEpochMs: Date.now(),
    })
  );

  // Applicant submits PENDING verification application; Owner approves cleanly
  await assertSucceeds(
    aliceDb.collection("verificationApplications").doc("ver_biz_alice_kmr").set({
      applicationId: "ver_biz_alice_kmr",
      businessId: "biz_alice_kmr",
      profileId: "KMR-00001",
      applicantUid: ALICE_UID,
      businessName: "Alice KMR Store",
      businessType: "RETAILER",
      evidenceNote: "Shop board photo attached",
      status: "PENDING",
      submittedAtEpochMs: Date.now(),
    })
  );
  await assertFails(bobDb.collection("verificationApplications").doc("ver_biz_alice_kmr").get());

  await assertSucceeds(
    ownerDb.collection("businesses").doc("biz_alice_kmr").update({
      verificationStatus: "VERIFIED",
      ownerFeaturesUnlocked: true,
      updatedAt: pastDate(500),
    })
  );

  // Non-admin cannot create wholesaler approval or payment ledgers; Owner writes immutable records
  await assertFails(
    bobDb.collection("wholesalerPayments").doc("wpay_forged").set({
      paymentId: "wpay_forged",
      businessId: "biz_bob_1",
      profileId: "KMW-00001",
      ownerUid: BOB_UID,
      businessName: "Bob Wholesale",
      amountPaisa: 250000,
      paymentMethod: "CASH",
      paymentRef: "FAKE",
      periodDays: 30,
      effectiveFromEpochMs: Date.now(),
      expiresAtEpochMs: Date.now() + 86400000 * 30,
      receivedByUid: BOB_UID,
      confirmedAtEpochMs: Date.now(),
    })
  );
  await assertSucceeds(
    ownerDb.collection("wholesalerPayments").doc("wpay_1").set({
      paymentId: "wpay_1",
      businessId: "biz_bob_1",
      profileId: "KMW-00001",
      ownerUid: BOB_UID,
      businessName: "Bob Wholesale",
      amountPaisa: 250000,
      paymentMethod: "CASH",
      paymentRef: "RCPT-W-001",
      periodDays: 30,
      effectiveFromEpochMs: Date.now(),
      expiresAtEpochMs: Date.now() + 86400000 * 30,
      receivedByUid: OWNER_UID,
      confirmedAtEpochMs: Date.now(),
    })
  );
  await assertFails(ownerDb.collection("wholesalerPayments").doc("wpay_1").update({ amountPaisa: 100 }));
  await assertFails(ownerDb.collection("wholesalerPayments").doc("wpay_1").delete());
});

test("Phase 7 Kotlin client parity: users create/update, KMW sequential allocation, locks, verificationApplications & entitlements", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const now = pastDate();
  const nowMs = Date.now() - 1000;

  // 1. User profile create rejects disallowed createdAtEpochMs, accepts exact Kotlin create payload
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      uid: BOB_UID,
      email: "bob@example.com",
      displayName: "Bob Mandi",
      activeBusinessId: "",
      preferredLanguage: "en",
      registrationState: "IDENTITY_CREATED",
      createdAtEpochMs: nowMs,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).set({
      uid: BOB_UID,
      email: "bob@example.com",
      displayName: "Bob Mandi",
      activeBusinessId: "",
      preferredLanguage: "en",
      registrationState: "IDENTITY_CREATED",
      isOwnerAdminCached: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 2. Atomic Wholesaler KMW-00001 transaction + verificationApplication creation + user profile link
  const batch1 = bobDb.batch();
  batch1.set(bobDb.collection("profileIdCounters").doc("wholesaler"), {
    prefix: "KMW",
    nextSeq: 2,
    updatedAt: now,
  });
  batch1.set(bobDb.collection("profileIdIndex").doc("KMW-00001"), {
    profileId: "KMW-00001",
    businessId: "biz_bob_kmw1",
    ownerUid: BOB_UID,
    businessType: "WHOLESALER",
    createdAtEpochMs: nowMs,
  });
  batch1.set(bobDb.collection("profileProvisioningLocks").doc(`${BOB_UID}_WHOLESALER`), {
    uid: BOB_UID,
    businessType: "WHOLESALER",
    businessId: "biz_bob_kmw1",
    profileId: "KMW-00001",
    createdAtEpochMs: nowMs,
  });
  batch1.set(bobDb.collection("businesses").doc("biz_bob_kmw1"), {
    ownerUid: BOB_UID,
    profileId: "KMW-00001",
    name: "Bob Grain Mandi",
    nameLower: "bob grain mandi",
    ownerName: "Bob Khan",
    ownerEmail: "bob@example.com",
    businessType: "WHOLESALER",
    status: "PENDING_APPROVAL",
    verificationStatus: "PENDING",
    verificationUpdatedAtEpochMs: nowMs,
    verificationNote: "",
    ownerFeaturesUnlocked: false,
    city: "Multan",
    phone: "03005556677",
    category: "Grains",
    taxRateBps: 0,
    allowNegativeStock: false,
    subscriptionStatus: "NONE",
    subscriptionExpiresAtEpochMs: 0,
    createdAtEpochMs: nowMs,
    createdAt: now,
    updatedAt: now,
  });
  batch1.set(bobDb.collection("verificationApplications").doc("ver_biz_bob_kmw1"), {
    applicationId: "ver_biz_bob_kmw1",
    businessId: "biz_bob_kmw1",
    profileId: "KMW-00001",
    applicantUid: BOB_UID,
    businessType: "WHOLESALER",
    businessName: "Bob Grain Mandi",
    ownerName: "Bob Khan",
    ownerEmail: "bob@example.com",
    phone: "03005556677",
    city: "Multan",
    evidenceNote: "Initial registration",
    evidenceUri: "",
    status: "PENDING",
    submittedAtEpochMs: nowMs,
    updatedAtEpochMs: nowMs,
  });
  batch1.update(bobDb.collection("users").doc(BOB_UID), {
    activeBusinessId: "biz_bob_kmw1",
    primaryProfileId: "KMW-00001",
    registrationState: "OWNER_REVIEW_REQUIRED",
    updatedAt: pastDate(500),
  });
  await assertSucceeds(batch1.commit());

  // User cannot mutate primaryProfileId once assigned, nor hijack counter sequence
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).update({
      primaryProfileId: "KMW-99999",
      updatedAt: pastDate(100),
    })
  );
  await assertFails(
    aliceDb.collection("profileIdCounters").doc("wholesaler").update({
      nextSeq: 99,
      updatedAt: pastDate(100),
    })
  );
  await assertSucceeds(
    aliceDb.collection("profileIdCounters").doc("wholesaler").update({
      nextSeq: 3,
      updatedAt: pastDate(100),
    })
  );

  // Prefix mismatch rejected (KMR ID for WHOLESALER type)
  await assertFails(
    aliceDb.collection("profileIdIndex").doc("KMR-00099").set({
      profileId: "KMR-00099",
      businessId: "biz_forged",
      ownerUid: ALICE_UID,
      businessType: "WHOLESALER",
      createdAtEpochMs: nowMs,
    })
  );

  // 3. Verification Application Owner Review (CHANGES_REQUESTED) -> Applicant Resubmit (strict hasOnly) -> Owner Verify + Wholesaler Approval
  await assertSucceeds(
    ownerDb.collection("verificationApplications").doc("ver_biz_bob_kmw1").update({
      profileId: "KMW-00001",
      businessType: "WHOLESALER",
      businessName: "Bob Grain Mandi",
      status: "CHANGES_REQUESTED",
      reviewNote: "Attach shop board photo",
      reviewerUid: OWNER_UID,
      reviewedAtEpochMs: Date.now(),
      updatedAtEpochMs: Date.now(),
    })
  );

  // Applicant cannot write reviewNote on resubmit, only allowed resubmission keys
  await assertFails(
    bobDb.collection("verificationApplications").doc("ver_biz_bob_kmw1").update({
      evidenceUri: "content://picker/1",
      evidenceNote: "Uploaded board photo",
      reviewNote: "Self cleared",
      status: "PENDING",
      submittedAtEpochMs: Date.now(),
      updatedAtEpochMs: Date.now(),
    })
  );
  await assertSucceeds(
    bobDb.collection("verificationApplications").doc("ver_biz_bob_kmw1").update({
      evidenceUri: "content://picker/1",
      evidenceNote: "Uploaded board photo",
      status: "PENDING",
      submittedAtEpochMs: Date.now(),
      updatedAtEpochMs: Date.now(),
    })
  );

  // Owner verifies wholesaler, logs wholesalerApprovals & ownerAuditLogs atomically
  const verifyBatch = ownerDb.batch();
  verifyBatch.update(ownerDb.collection("businesses").doc("biz_bob_kmw1"), {
    status: "APPROVED",
    verificationStatus: "VERIFIED",
    verificationUpdatedAtEpochMs: Date.now(),
    verificationNote: "Verified wholesaler docs",
    ownerFeaturesUnlocked: false,
    updatedAt: pastDate(200),
  });
  verifyBatch.update(ownerDb.collection("verificationApplications").doc("ver_biz_bob_kmw1"), {
    status: "VERIFIED",
    reviewNote: "Verified wholesaler docs",
    reviewerUid: OWNER_UID,
    reviewedAtEpochMs: Date.now(),
    updatedAtEpochMs: Date.now(),
  });
  verifyBatch.set(ownerDb.collection("wholesalerApprovals").doc("wapp_1"), {
    recordId: "wapp_1",
    businessId: "biz_bob_kmw1",
    profileId: "KMW-00001",
    ownerUid: BOB_UID,
    businessName: "Bob Grain Mandi",
    previousStatus: "PENDING_APPROVAL",
    newStatus: "APPROVED",
    reason: "Verified wholesaler docs",
    actorUid: OWNER_UID,
    actorEmail: OWNER_EMAIL,
    createdAtEpochMs: Date.now(),
  });
  verifyBatch.set(ownerDb.collection("ownerAuditLogs").doc("audit_p7_1"), {
    actorUid: OWNER_UID,
    actorEmail: OWNER_EMAIL,
    action: "VERIFICATION_VERIFIED",
    targetType: "WHOLESALER",
    targetId: "biz_bob_kmw1",
    profileId: "KMW-00001",
    reason: "Verified wholesaler docs",
    createdAtEpochMs: Date.now(),
    createdAt: pastDate(200),
  });
  await assertSucceeds(verifyBatch.commit());

  // Wholesaler approval ledger & ownerAuditLogs are immutable; blank actorEmail rejected
  await assertFails(ownerDb.collection("wholesalerApprovals").doc("wapp_1").update({ reason: "Tamper" }));
  await assertFails(ownerDb.collection("wholesalerApprovals").doc("wapp_1").delete());
  await assertFails(
    ownerDb.collection("ownerAuditLogs").doc("audit_bad_email").set({
      actorUid: OWNER_UID,
      actorEmail: "",
      action: "TEST",
      targetType: "WHOLESALER",
      targetId: "biz_bob_kmw1",
      reason: "Blank email must fail",
      createdAtEpochMs: Date.now(),
      createdAt: pastDate(100),
    })
  );

  // 4. Feature Entitlement create & update preserving createdAt
  const entRef = ownerDb.collection("businesses").doc("biz_bob_kmw1").collection("entitlements").doc("wholesaler_quotes");
  await assertSucceeds(
    entRef.set({
      businessId: "biz_bob_kmw1",
      ownerUid: BOB_UID,
      featureKey: "wholesaler_quotes",
      enabled: true,
      grantedByUid: OWNER_UID,
      expiresAtEpochMs: Date.now() + 7 * 86400000,
      note: "7 day trial",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    entRef.update({
      enabled: false,
      grantedByUid: OWNER_UID,
      expiresAtEpochMs: 0,
      note: "Revoked after test",
      updatedAt: pastDate(50),
    })
  );
  await assertSucceeds(
    bobDb.collection("businesses").doc("biz_bob_kmw1").collection("entitlements").doc("wholesaler_quotes").get()
  );
});


