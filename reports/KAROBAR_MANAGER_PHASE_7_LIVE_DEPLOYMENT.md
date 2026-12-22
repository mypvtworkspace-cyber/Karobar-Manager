# KAROBAR MANAGER — PHASE 7 LIVE DEPLOYMENT & ENVIRONMENT ACTIVATION REPORT

**Product:** Karobar Manager (Powered by Launchly)  
**Creator:** Mr Zaheer  
**Android Package (`applicationId`):** `com.aistudio.karobarmanager.km749x` (`namespace = "com.example"`)  
**Firebase Project ID:** `gen-lang-client-0970634676` (Project Number `252144630386`)  
**Firestore Named Database:** `ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`  
**Audit Date:** 2026-12-18  

---

## 1. Executive Deployment Summary

| Deployment Component | Target | Status in Container | Evidence & Verification |
|---|---|---|---|
| Android Gradle Build & Debug APK | `app/build/outputs/apk/debug/app-debug.apk` | **PASSED (LOCAL BUILD)** | `./gradlew :app:assembleDebug :app:minifyReleaseWithR8 :app:lintVitalRelease --no-daemon` (`exit 0`, 13s cached); `compile_applet` succeeded |
| Release R8 Minification & Shrinker | `app/build.gradle.kts` (`isMinifyEnabled = true`, `isShrinkResources = true`) | **PASSED (LOCAL CHECK)** | `:app:minifyReleaseWithR8` & `:app:lintVitalRelease` completed cleanly with 0 errors |
| Firestore Rules & Index Configuration | `firestore.rules`, `firestore.indexes.json`, `firebase.json` | **VALIDATED IN EMULATOR** | **14/14 PASS** via `firebase emulators:exec --only firestore` (`firestore.test.js`) |
| Cloud Functions v2 Business Logic | `functions/index.js` | **VERIFIED VIA UNIT HARNESS** | **8/8 PASS** via `node --test functions/index.test.js` |
| Live Firebase Production Deploy (Rules, Indexes, Functions) | `gen-lang-client-0970634676` (`ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`) | **NOT RUN / BLOCKED** | Unauthenticated Firebase CLI session in build container; unauthorized live production mutation prohibited |
| Live Cloud Smoke Tests & Monitoring | Production Auth / Firestore / FCM | **NOT RUN / BLOCKED** | Depends on authenticated `firebase login` and operator-approved deployment |

---

## 2. Verified Configuration Files

1. **`/firebase.json`**:
   - Targets named Firestore database `ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`.
   - Links `rules: "firestore.rules"` and `indexes: "firestore.indexes.json"`.
   - Configures local Firestore emulator at `127.0.0.1:8085`.
2. **`/app/google-services.json`**:
   - Confirms `project_id: "gen-lang-client-0970634676"`, `project_number: "252144630386"`, `storage_bucket: "gen-lang-client-0970634676.firebasestorage.app"`.
   - Confirms client registration for `package_name: "com.aistudio.karobarmanager.km749x"` (`mobilesdk_app_id: "1:252144630386:android:36e5986f4ed0f7627e60eb"`) with debug OAuth client SHA-1 `89bf8b407cd8d0b1db98bd8972b682ccfb6c00ae` and Web Client ID `252144630386-ial1534ndb874epkdg189n3ajlcdu13h.apps.googleusercontent.com`.
   - Note: `google-services.json` also contains three legacy sibling client entries in the same GCP project (documented in `KAROBAR_MANAGER_FIREBASE_PRODUCTION_AUDIT.md`).
3. **`/functions/index.js`**:
   - Configures `getFirestore("ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b")` (line 1088) matching `/firebase.json`.
   - Exports 16 Cloud Functions v2 triggers/callables/schedules including `provisionBusinessProfile`, `onBusinessCreatedEnsureProfileId`, `ownerSearchProfilesCall`, `ownerReviewVerificationCall`, `ownerSetFeatureEntitlementCall`, `ownerRecordWholesalerFeeCall`, `onSaleWriteAggregate`, `onAdPaymentCreatedValidateCampaign`, `onAdCampaignGuardWrite`, `enforceOwnerMessageUnreadRetention`, `onWholesalerRatingWriteAggregate`, `onSponsorUpdateNotify`, `onAdUpdateNotify`, `onEnquiryWriteNotify`, `onAdEventCreated`, and `cleanupExpiredReadOwnerMessages`.
4. **`/app/build.gradle.kts` & `/app/src/main/AndroidManifest.xml`**:
   - `applicationId = "com.aistudio.karobarmanager.km749x"`, `namespace = "com.example"`, `minSdk = 24`, `targetSdk = 36`, `versionCode = 1`, `versionName = "1.0"`.
   - Network security hardened (`android:usesCleartextTraffic="false"`), least-privilege permissions (`INTERNET`, `ACCESS_NETWORK_STATE` only), zero `READ_EXTERNAL_STORAGE`/`READ_MEDIA_*`, zero `signInAnonymously()`, zero hardcoded Google AI API keys.

---

## 3. Code Parity & Hardening Completed Before Deployment

To ensure the Android client works seamlessly against strict `firestore.rules` once deployed live:
- Aligned `users/{uid}` create payload in `BusinessFirestoreRepository.kt` with `firestore.rules` `hasOnly(...)` (removed disallowed `createdAtEpochMs` key on document creation).
- Standardized `profileIdCounters/{retailer|wholesaler}`, `profileProvisioningLocks/{uid}_{TYPE}`, `verificationApplications`, and `businesses/{id}/entitlements/{featureKey}` schemas across `BusinessFirestoreRepository.kt`, `OperationsSyncRepository.kt`, `MarketplaceAndOwnerRepository.kt`, and `FirestoreModels.kt`.
- Added sequential dependency-ordered offline outbox flushing (`USER_PROFILE` -> `BUSINESS` -> dependent entities) so offline queues never fail Firestore security existence checks on reconnect.

---

## 4. Unblocking Operator Commands for Live Production Activation

Run the following commands from an authenticated maintainer workstation with IAM permissions for GCP project `gen-lang-client-0970634676`:

```bash
# 1. Authenticate Firebase CLI and select project
firebase login
firebase use gen-lang-client-0970634676

# 2. Deploy Firestore security rules and 23 composite/group indexes to named DB
firebase deploy --only firestore

# 3. Deploy Cloud Functions v2 (ensure functions/package.json dependencies installed)
cd functions && npm ci && cd ..
firebase deploy --only functions

# 4. Run legacy profile backfill migration if pre-Phase-6 businesses exist without profileId
#    via Owner Admin authenticated callable or one-time admin script calling migrateLegacyProfileIds(db)

# 5. For release APK/AAB signing (Play / Uptodown), export upload keystore env vars & build release
export KEYSTORE_PATH=/secure/path/my-upload-key.jks
export STORE_PASSWORD="***"
export KEY_PASSWORD="***"
./gradlew :app:assembleRelease :app:bundleRelease --no-daemon
```
