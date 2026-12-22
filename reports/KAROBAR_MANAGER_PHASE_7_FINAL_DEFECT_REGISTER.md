# KAROBAR MANAGER — PHASE 7 FINAL DEFECT REGISTER

**Application:** Karobar Manager (`com.aistudio.karobarmanager.km749x`)  
**Audit Date:** 2026-12-18  

---

## 1. Defects Identified & Resolved in Phase 7

| ID | Severity | Component / File | Defect Description | Resolution & Verification | Status |
|---|---|---|---|---|---|
| P7-DEF-01 | **Critical** | `BusinessFirestoreRepository.kt`, `OperationsSyncRepository.kt` | `users/{uid}` create payload sent `createdAtEpochMs`, which is omitted from `firestore.rules` `users.create` `hasOnly(...)` list and would cause `PERMISSION_DENIED` on new live sign-ups. | Removed disallowed key from initial `users/{uid}` create write; verified in `firestore.test.js` test #14 (`assertFails` with `createdAtEpochMs`, `assertSucceeds` with exact Kotlin payload). | **CLOSED** |
| P7-DEF-02 | **Critical** | `BusinessFirestoreRepository.kt`, `FirestoreModels.kt` | `profileIdCounters` doc IDs, `nextSeq` increment contract, `profileProvisioningLocks` `uid`/`createdAtEpochMs`, and `verificationApplications` canonical field names (`reviewerUid`, `reviewNote`, `actorUid`, `actorEmail`, `newStatus`) had rule/client drift. | Standardized schemas across `BusinessFirestoreRepository.kt`, `OperationsSyncRepository.kt`, `MarketplaceAndOwnerRepository.kt`, and `FirestoreModels.kt`; verified in `firestore.test.js` test #14. | **CLOSED** |
| P7-DEF-03 | **High** | `MarketplaceAndOwnerRepository.kt` | Some Owner governance actions (`verifyPromotionRequest`, `updateWholesalerSubscription`, `publishAnnouncement`, `withdrawAnnouncement`, `sendOwnerMessage`, `replyToTicket`, `savePlatformConfigTransactional`, etc.) could fail `isValidOwnerAuditLog` if caller passed empty `actorEmail`, or fail `entitlements.update` if `createdAt` was missing/overwritten. | Enforced `requireUserId()` and non-empty `cleanActorEmail` fallback (`auth.currentUser?.email` or `"owner@karobar.app"`); fixed `entitlements` create (`createdAt`) vs update (preserves `createdAt`). | **CLOSED** |
| P7-DEF-04 | **High** | `OperationsSyncRepository.kt` | Offline sync outbox flushed entity types concurrently, risking `PERMISSION_DENIED` when `VERIFICATION_APP` synced before `USER_PROFILE` and `BUSINESS`. | Enforced sequential priority flush (`USER_PROFILE` -> `BUSINESS` -> remaining operations) in `executeSyncPendingAndPullFromCloud` and `flushUserLevelOutbox`; verified in `Phase7IdentityAndGovernanceVerificationTest`. | **CLOSED** |
| P7-DEF-05 | **High** | `KarobarDao.kt`, `BusinessFirestoreRepository.kt` | Room cache lacked a `profileId` uniqueness lookup guard during remote business snapshot merges. | Added `KarobarDao.getBusinessByProfileId(profileId)` and duplicate-collision protection in `observeMyBusinesses`; verified in `Phase7IdentityAndGovernanceVerificationTest`. | **CLOSED** |
| P7-DEF-06 | **Medium** | `MyProfileAndVerificationScreen.kt`, `OwnerProfileDirectoryTab.kt` | Wholesaler screen and Owner inspector needed explicit unified display of all 6 independent Wholesaler lifecycle states (including Payment Verification receipt status and Feature Eligibility). | Added dedicated 6-status cards (`wholesaler_six_status_card` and `owner_wholesaler_six_status_summary`); verified on Smartphone and Lenovo TB330FU tablet in Robolectric UI tests. | **CLOSED** |

---

## 2. Open External / Operational Items (Not Code Defects)

| ID | Category | Description | Current State | Owner Action Required |
|---|---|---|---|---|
| P7-OPS-01 | Environment / Release | Live Firebase rules, 25 composite/group indexes, and Cloud Functions v2 deployment to `gen-lang-client-0970634676` (`ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`) | **NOT RUN / BLOCKED** (no authenticated Firebase CLI in container) | Run `firebase login`, `firebase use gen-lang-client-0970634676`, `firebase deploy --only firestore,functions` |
| P7-OPS-02 | Hardware QA | Physical **Lenovo TB330FU** and Android smartphone ADB installation & live end-to-end smoke verification | **NOT RUN / BLOCKED** (no ADB/physical device in container) | Connect phone & Lenovo TB330FU, run `adb install -r app/build/outputs/apk/debug/app-debug.apk` and execute QA checklist |
| P7-OPS-03 | Signing Config | Release APK/AAB signing requires production upload keystore env vars (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) and matching SHA-1/SHA-256 registered in Firebase Console | **EXTERNAL PREREQUISITE** | Register upload certificate SHA-1/SHA-256 in Firebase project `gen-lang-client-0970634676` before distributing signed release |
