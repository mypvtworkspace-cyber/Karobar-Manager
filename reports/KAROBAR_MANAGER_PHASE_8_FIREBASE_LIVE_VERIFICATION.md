# KAROBAR MANAGER — PHASE 8 FIREBASE LIVE VERIFICATION REPORT

**Firebase Project:** `gen-lang-client-0970634676`  
**Named Firestore Database:** `ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`  
**Package:** `com.aistudio.karobarmanager.km749x`  
**Audit Date:** 2026-12-18  

---

## 1. Live Firebase Verification Verdict

**LIVE CLOUD VERIFICATION STATUS: BLOCKED / NOT RUN**  
Because `firebase login:list` returns `No authorized accounts` and no authenticated Firebase Admin service account or live physical device session exists in the container, zero live read/write probes were executed against production `gen-lang-client-0970634676`.

---

## 2. Emulator & Code Verification Executed Locally

All local and emulator parity checks passed independently in Phase 8:

| Layer | Suite / File | Result | Notes |
|---|---|---|---|
| Security Rules (Firestore Emulator) | `firestore.test.js` via `firebase emulators:exec --only firestore` | **14/14 PASS** | Covered unauthenticated deny, dual-admin bootstrap (`mypvtworkspace@gmail.com`, `zk0967518@gmail.com`), email_verified guard, KMR/KMW allocation immutability, zero client self-verification, ad cash guard, and immutable audit/payment logs. |
| Cloud Functions v2 Business Logic | `functions/index.test.js` via `node --test` | **8/8 PASS** | Covered atomic `profileIdCounters` KMR/KMW sequencing, unread owner message retention, cash-before-activation ad guard, O(1) idempotent rating/ad rollups, expiry boundary `<`/`<=`, and suspension audit enforcement. |
| App Check Client Configuration | `app/src/main/java/com/example/security/AppCheckInit.kt` & `MainActivity.kt` | **VERIFIED** | Runs synchronously in `MainActivity.onCreate()` before `setContent` (`sharedPreferences.edit().commit()`). Uses `DebugAppCheckProviderFactory` when `BuildConfig.DEBUG` and `RecaptchaAppCheckProviderFactory` with `R.string.recaptcha_site_key` (`firebase_applet_config.xml`) in release. |
| Play Integrity / ReCAPTCHA Readiness | `app/build.gradle.kts`, `firebase_applet_config.xml` | **CONFIGURED** | ReCAPTCHA App Check provider active for release; operator must verify Firebase Console -> App Check enforcement only after registering release SHA-1/SHA-256 and verifying debug/release tokens. |

---

## 3. Live Verification Checks Required Post-Deploy (Operator Checklist)

| # | Live Check | Current Status |
|---|---|---|
| 1 | Deploy `firestore.rules` and verify 25 indexes in `ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b` reach `READY` state | **NOT RUN / BLOCKED** (Auth required) |
| 2 | Deploy all 16 Cloud Functions v2 triggers & callables (`us-central1` or configured region) and inspect startup logs | **NOT RUN / BLOCKED** (Auth required) |
| 3 | Add **release upload keystore SHA-1 and SHA-256** to Firebase Project Settings for `com.aistudio.karobarmanager.km749x` (currently only debug SHA-1 `89bf8b407cd8d0b1db98bd8972b682ccfb6c00ae` is in `app/google-services.json`) | **BLOCKED** (Upload keystore external) |
| 4 | Verify live Google Sign-In (`mypvtworkspace@gmail.com` & `zk0967518@gmail.com`), KMR/KMW allocation, and cross-user denial against live Firestore | **NOT RUN / BLOCKED** |
| 5 | Confirm Firebase App Check live token exchange with ReCAPTCHA / Play Integrity after release SHA registration | **NOT RUN / BLOCKED** |
