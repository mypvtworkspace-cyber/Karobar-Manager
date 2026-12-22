# KAROBAR MANAGER — PHASE 7 RELEASE DECISION

**Application:** Karobar Manager (Powered by Launchly) | **Creator:** Mr Zaheer  
**Package:** `com.aistudio.karobarmanager.km749x` (`minSdk = 24`, `targetSdk = 36`, `versionCode = 1`, `versionName = "1.0"`)  
**Decision Date:** 2026-12-18  

---

## 1. Final Release Gate Verdict

### **DECISION: CONDITIONAL GO (ENGINEERING & LOCAL VERIFICATION COMPLETE — PENDING LIVE FIREBASE DEPLOYMENT & PHYSICAL LENOVO TB330FU SIGN-OFF)**

Every code-level parity defect, offline outbox dependency issue, Room v4 identity guard, Owner governance audit gap, and 6-status Wholesaler lifecycle UI requirement has been implemented, built, and verified in automated local test suites. **However, true live production activation and physical device sign-off (`NOT RUN / BLOCKED` in container)** must be executed by the operator before public distribution on Uptodown or Google Play.

---

## 2. Verified Engineering Scorecard

| Gate | Command / Scope | Result | Notes |
|---|---|---|---|
| **Cloud Functions v2 Unit Tests** | `node --test functions/index.test.js` | **PASS (8/8)** | `0` failed (173.6 ms) — covers KMR/KMW atomic allocation, idempotent recovery, legacy backfill, 6-gate policy, ad cash guard, UNREAD retention, O(1) ratings & sharded rollups |
| **Firestore Security Rules Emulator** | `firebase emulators:exec --only firestore "node --test firestore.test.js"` | **PASS (14/14)** | `0` failed (~11 s) — covers zero-trust isolation, admin bootstrap & revocation, KMR/KMW counters/locks/index parity, Kotlin client payload parity, immutable ledgers |
| **Android Unit & Robolectric Suites** | `./gradlew :app:testDebugUnitTest --no-daemon` | **PASS (59/59)** | `0` failed, `0` skipped (2m 18s) — includes `Phase7IdentityAndGovernanceVerificationTest` (4) & `Phase7LenovoTabletVerificationTest` (`w1200dp-h750dp-mdpi`) (1) |
| **Debug APK, R8 & Vital Lint** | `./gradlew :app:assembleDebug :app:minifyReleaseWithR8 :app:lintVitalRelease --no-daemon` & `compile_applet` | **PASS (`exit 0`)** | 13s cached build; produced `app/build/outputs/apk/debug/app-debug.apk`; 0 Vital Lint errors |
| **Security & Play Policy Hygiene** | Static manifest & source scan | **PASS** | `usesCleartextTraffic="false"`, 0 `signInAnonymously()`, 0 broad media/storage permissions, 0 hardcoded API keys |
| **Live Firebase Cloud Deploy & Smoke** | Project `gen-lang-client-0970634676` (`ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`) | **NOT RUN / BLOCKED** | Requires operator `firebase login` and `firebase deploy --only firestore,functions` |
| **Physical Lenovo TB330FU & Phone QA** | Real device ADB installation & touch/network QA | **NOT RUN / BLOCKED** | Requires physical devices + upload keystore SHA-1/SHA-256 registration for release builds |

---

## 3. Mandatory Pre-Launch Sign-Off Sequence

1. Run `firebase login && firebase use gen-lang-client-0970634676 && firebase deploy --only firestore,functions`.
2. Add release/upload keystore SHA-1 and SHA-256 to `com.aistudio.karobarmanager.km749x` in Firebase Console and export `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`.
3. Build signed release (`./gradlew :app:assembleRelease :app:bundleRelease --no-daemon`) and install on **Lenovo TB330FU** and an Android phone via `adb install -r`.
4. Complete the 6-step hardware smoke checklist in `/reports/KAROBAR_MANAGER_PHYSICAL_DEVICE_QA.md`.
