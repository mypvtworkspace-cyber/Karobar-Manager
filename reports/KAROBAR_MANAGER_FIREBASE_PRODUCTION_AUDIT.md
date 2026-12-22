# KAROBAR MANAGER — FIREBASE PRODUCTION AUDIT REPORT

**Project ID:** `gen-lang-client-0970634676` (Project Number `252144630386`)  
**Firestore Named Database:** `ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`  
**Android Package:** `com.aistudio.karobarmanager.km749x`  
**Audit Date:** 2026-12-18  

---

## 1. Firestore Security Rules Audit (`firestore.rules`)

- **Default-Deny Net:** Global `match /{document=**} { allow read, write: if false; }` at lines 6–8 guarantees unmapped paths fail closed.
- **Zero-Trust Auth & Admin Privilege Boundaries:**
  - Unauthenticated access denied across all collections (`businesses`, `publicWholesalers`, `announcements`, `users/*`, `ownerMessages`, `adCampaigns`, `sponsorApplications`, `verificationApplications`).
  - Bootstrap Owner emails (`mypvtworkspace@gmail.com`, `zk0967518@gmail.com`) require `request.auth.token.email_verified == true` AND `!isAdminDocRevoked()` (`firestore.rules` lines 46–62).
  - Unverified spoofed emails are rejected from `/admins/{uid}` and admin collections.
  - Revoking `admins/{uid}` (`status = 'REVOKED'`) immediately revokes `isAdmin()` privileges even for bootstrap emails.
- **Client-to-Rule Parity Fixed in Phase 7:**
  - `users/{uid}` create/update (`BusinessFirestoreRepository.kt`, `OperationsSyncRepository.kt`) matches `hasOnly([...])` and `affectedKeys().hasOnly([...])` with `createdAt` server timestamp preservation.
  - `profileIdCounters/{retailer|wholesaler}`, `profileProvisioningLocks/{uid}_{TYPE}`, `profileIdIndex/{profileId}`, and `verificationApplications/{appId}` client payloads match rules constraints verbatim.
  - `MarketplaceAndOwnerRepository.kt` aligns `wholesalerApprovals`, `wholesalerPayments`, `verificationApplications`, and `businesses/{id}/entitlements/{featureKey}` (setting `createdAt` only on initial create and preserving `createdAt` on updates), plus guaranteeing non-empty `actorUid` and `actorEmail` on all `ownerAuditLogs` writes.
- **Verified Emulator Execution:** `firebase emulators:exec --only firestore "node --test firestore.test.js"` executed **14/14 passing security rule tests** (`0` failures).

---

## 2. Composite Indexes & Query Audit (`firestore.indexes.json`)

- `firestore.indexes.json` defines **25 explicit composite & collection-group indexes** covering:
  - `businesses` (`ownerUid` + `createdAt`, `businessType` + `verificationStatus`)
  - `publicWholesalers` (`approvalStatus` + `sponsoredUntilEpochMs` + `ratingAvg`)
  - `ownerMessages` (direct UID, broadcast scope, unread/read expiry cleanup)
  - `notificationEvents` (`recipientUid` + `createdAtEpochMs`)
  - `sponsorApplications`, `adCampaigns`, `adPayments`, `promotions`, `enquiries`, `supportTickets`
  - Collection-group queries (`sales`, `purchases`, `ledgerEntries` by `businessId` + `createdAtEpochMs`)
  - Governance & verification ledgers (`platformConfigHistory`, `ownerAuditLogs`, `verificationApplications`, `wholesalerApprovals`, `wholesalerPayments`)

---

## 3. Cloud Functions v2 & 260M-Scale Safeguards (`functions/index.js`)

- **Database Binding:** `getFirestore("ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b")` (line 1088) matches `/firebase.json`.
- **Verified Pure/Deterministic Handlers (`functions/index.test.js` — 8/8 PASS):**
  - Strict `UNREAD` `ownerMessages` retention (never deleted by scheduler or out-of-band soft delete; only `READ` + expired messages purged).
  - Mandatory Ad Cash-Before-Activation guard (`handleEnforceAdCashGuardOnWrite`, `handleAdPaymentCreatedValidateCampaign`).
  - Idempotent O(1) wholesaler rating aggregation (`ratingMutationId`) and idempotent O(1) ad event aggregation (`lastEventId`).
  - Sharded O(1) daily sale rollups (`pickMetricShardIndex`, 8–16 shards) eliminating hot document contention.
  - Persistent deduplicated notifications for sponsorship, ads, enquiries, verification, and entitlements.
  - Atomic `allocateProfileIdAndProvisionProfile`, `migrateLegacyProfileIds`, and full Owner governance handlers.

---

## 4. Findings & Production Readiness Caveats

1. **Multi-Client Entries in `/app/google-services.json`:** Contains client registrations for 4 packages in project `gen-lang-client-0970634676`. The active package `com.aistudio.karobarmanager.km749x` (lines 46–80) has its valid `mobilesdk_app_id`, `api_key`, debug SHA-1 (`89bf8b407cd8d0b1db98bd8972b682ccfb6c00ae`), and Web OAuth Client (`type 3`). Keep the other entries untouched unless cleaning up unused GCP OAuth clients in Firebase Console, and **add the production/upload keystore SHA-1 & SHA-256** in Firebase Console before publishing APK/AAB builds to Uptodown or Google Play so Google Sign-In works with the upload signature.
2. **Firestore Emulator vs. Live Cloud:** All 14 rule assertions and 8 function unit tests ran locally against Emulator/in-memory stubs. Live deployment and live end-to-end execution remain **NOT RUN / BLOCKED** until an authenticated Firebase CLI deployment is run.
3. **App Check Production Token:** `app/build.gradle.kts` includes both `firebase-appcheck-recaptcha` (Play Integrity / reCAPTCHA Enterprise in release) and `firebase-appcheck-debug`; ensure Play Integrity / reCAPTCHA keys are enabled in Firebase Console when activating enforcement.
