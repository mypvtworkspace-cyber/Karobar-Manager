# KAROBAR MANAGER — PHASE 8 PRODUCTION DEPLOYMENT AUDIT

**Application:** Karobar Manager  
**Package (`applicationId`):** `com.aistudio.karobarmanager.km749x`  
**Brand / Creator:** Powered by Launchly | Mr Zaheer  
**Authoritative Firebase Project:** `gen-lang-client-0970634676` (Project Number `252144630386`)  
**Named Firestore Database:** `ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`  
**Audit Date:** 2026-12-18  

---

## 1. Environment & CLI Verification

| Check | Command | Observed Result | Status |
|---|---|---|---|
| Firebase CLI binary | `firebase --version` | `/usr/local/bin/firebase` (`15.38.1`) | VERIFIED |
| Firebase CLI auth | `firebase login:list` | `No authorized accounts, run "firebase login"` | BLOCKED (External) |
| Firebase project binding | `/.firebaserc` | Missing at Phase 8 start (**D001**); created `{"projects":{"default":"gen-lang-client-0970634676"}}` | REPAIRED |
| Firebase config | `firebase.json` | Named DB `ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`, `firestore.rules`, `firestore.indexes.json`, emulator `127.0.0.1:8085`; added `functions` (`source: "functions"`) block for CLI deploy readiness | REPAIRED |
| Android config parity | `app/google-services.json`, `app/src/main/res/values/firebase_applet_config.xml` | Both match project `gen-lang-client-0970634676`, DB `ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`, package `com.aistudio.karobarmanager.km749x` | VERIFIED |

---

## 2. Backend Artifacts Inventory

1. **Firestore Security Rules (`/firestore.rules`):** Zero-trust authenticated rules with verified-email owner bootstrap (`mypvtworkspace@gmail.com`, `zk0967518@gmail.com`), custom-claim/active-`admins` checks, immutable `profileId` / ledger / audit / payment records, zero client self-verification, and cash-before-activation ad guard.
2. **Firestore Indexes (`/firestore.indexes.json`):** Contains **25** composite and collection-group indexes. *(Phase 8 audit corrected Phase 7's `KAROBAR_MANAGER_PHASE_7_LIVE_DEPLOYMENT.md` note which stated 23 indexes — **D001**).*
3. **Cloud Functions v2 (`/functions/index.js`, `/functions/package.json`):** **16** exported v2 handlers (Node 20 engine, `firebase-admin ^12.7.0`, `firebase-functions ^6.3.2`) bound to named DB `ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`:
   - Callables: `provisionBusinessProfile`, `ownerSearchProfilesCall`, `ownerReviewVerificationCall`, `ownerSetFeatureEntitlementCall`, `ownerRecordWholesalerFeeCall`.
   - Firestore triggers: `onBusinessCreatedEnsureProfileId`, `onSaleWriteAggregate`, `onAdPaymentCreatedValidateCampaign`, `onAdCampaignGuardWrite`, `enforceOwnerMessageUnreadRetention`, `onWholesalerRatingWriteAggregate`, `onSponsorUpdateNotify`, `onAdUpdateNotify`, `onEnquiryWriteNotify`, `onAdEventCreated`.
   - Scheduler: `cleanupExpiredReadOwnerMessages` (`every 6 hours`).

---

## 3. Pre-Deployment Verification (Local & Emulator)

- `node --test functions/index.test.js`: **8/8 PASS** (145ms).
- `NODE_PATH=/usr/local/lib/node_modules firebase emulators:exec --only firestore "node --test firestore.test.js"`: **14/14 PASS** (10.82s).

---

## 4. Production Deployment Status & Operator Runbook

Live Firebase deployment (`firestore.rules`, 25 indexes, and 16 Cloud Functions) is **BLOCKED — EXTERNAL PREREQUISITE** because no Firebase CLI account is authenticated in this container.

### Safe Read-Only Checks (Operator)
```bash
firebase login:list
firebase use
firebase firestore:indexes --database="ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b" --project gen-lang-client-0970634676
firebase functions:list --project gen-lang-client-0970634676
```

### State-Changing Deployment Commands (Operator with Project Owner Auth)
```bash
firebase login --no-localhost
firebase use gen-lang-client-0970634676
cd functions && npm ci && cd ..
firebase deploy --only firestore:rules,firestore:indexes --project gen-lang-client-0970634676
firebase deploy --only functions --project gen-lang-client-0970634676
```
