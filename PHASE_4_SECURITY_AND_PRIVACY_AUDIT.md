# PHASE 4 — SECURITY & PRIVACY AUDIT

**Application:** Karobar Manager (`com.aistudio.karobarmanager.km749x`)
**Firebase Project:** `gen-lang-client-0970634676`
**Firestore Named DB:** `ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`
**Audit Date:** 2026-12-12

---

## 1. Security Hardening Applied in Phase 4

| Security Area | Finding Before Phase 4 | Remediation Applied | Verification |
|---|---|---|---|
| **PII in Release Error Logs** | `FirestoreErrorHandler.kt` logged raw `userId`, `email`, `tenantId`, and `providerInfo` unconditionally to `Log.e` | Gated all PII fields behind `BuildConfig.DEBUG`; release logs emit only `{ signedIn, emailVerified }` | Code verified + re-compiled + 26/26 tests PASS |
| **Verbose/Debug Logs in Release** | `Log.d`/`Log.v` remained in compiled bytecode | Added `-assumenosideeffects` rule for `Log.v`, `Log.d`, `Log.isLoggable` in `app/proguard-rules.pro` with `isMinifyEnabled = true` | Verified via `:app:minifyReleaseWithR8` PASS |
| **Cleartext HTTP Traffic** | Default manifest omitted explicit `usesCleartextTraffic` flag | Added `android:usesCleartextTraffic="false"` in `AndroidManifest.xml` | Verified in `:app:processReleaseManifest` + `lintVitalRelease` |
| **Backup & Device Transfer Data Exposure** | `backup_rules.xml` & `data_extraction_rules.xml` were boilerplate comments | Configured explicit exclusions for Firebase Auth (`com.google.firebase.auth.api.Store.`) and App Check debug store (`com.google.firebase.appcheck.debug.store.`) | Verified via `:app:processReleaseResources` & `lintDebug` |
| **Release Binary Obfuscation & Shrinking** | `release.isMinifyEnabled` was `false` | Enabled `isMinifyEnabled = true` and `isShrinkResources = true` + Firestore/Room/CredentialManager keep rules | Verified via `:app:minifyReleaseWithR8` (`6.96 MB` dead code removed) + `:app:lintVitalRelease` PASS |

---

## 2. Backend, AI & Authorization Verification

- **Firestore Security Rules (`firestore.rules` + `firestore.test.js`):**
  - Re-executed `FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js` -> **6 / 6 PASS (`2779.86 ms`)**.
  - Verified server-side: unauthenticated deny-all, cross-user isolation, verified-email-only admin bootstrap (`mypvtworkspace@gmail.com` + `email_verified == true`), forced wholesaler `PENDING_APPROVAL`, anti-self-rating + atomic batch aggregate validation, immutable financial ledgers/expenses/purchases (`COMPLETED -> RETURNED` only on sales), and strict `<= 259,200,000 ms` (3-day) owner announcement cap.
  - Rules are deployed live to project `gen-lang-client-0970634676`.
- **Firebase AI Logic (`FirebaseAiAdvisorRepository.kt`):**
  - Uses `Firebase.ai` (zero client-bundled Gemini API keys).
  - Prompt context injects only aggregated shop metrics (`DashboardSummary` totals + top 8 low-stock item names/counts) and explicitly forbids revealing customer names or phone numbers.
- **Firebase App Check (`AppCheckInit.kt`):**
  - Release builds configure **`RecaptchaAppCheckProviderFactory`** (`R.string.recaptcha_site_key`), matching external APK / Uptodown distribution requirements (Play Integrity is intentionally not used).
- **Zero Hardcoded Secrets / Zero Dangerous Permissions:**
  - Confirmed zero secrets hardcoded in `.kt`/`.kts` files; zero `TODO`/`FIXME`/mock tokens; zero `READ_EXTERNAL_STORAGE`/`READ_MEDIA_IMAGES`/`CAMERA`/`LOCATION` permissions (uses `PickVisualMedia`).

---

## 3. Privacy Disclosures Required for Uptodown Publishing

Because Karobar Manager uses Google Sign-In, Cloud Firestore, and optional Firebase AI Advisor requests, the owner **must** publish a public **Privacy Policy URL** (on a personal site, GitHub Pages, or Google Sites) before public release, clearly disclosing:
1. **Account Information:** Google display name, email address, and Firebase UID collected strictly for authentication, multi-business sync, and support/admin authorization.
2. **Business & Financial Records:** Products, POS sales, purchases, expenses, customer/supplier Khata entries, wholesale enquiries, and reviews stored in Room locally and synchronized to Google Firebase Firestore.
3. **Optional Photo & AI Processing:** Product/shelf/receipt photos selected via Android Photo Picker are processed only when the user attaches them to inventory items or sends a prompt to the AI Business Advisor (via Google Firebase AI Logic).
4. **Data Deletion & Contact:** How merchants can request account/data deletion via an owner support contact email.
