# PHASE 4 — RELEASE READINESS AUDIT

**Application:** Karobar Manager (`com.aistudio.karobarmanager.km749x`)
**Audit Date:** 2026-12-12
**Build Baseline:** `versionCode = 1`, `versionName = "1.0"`, `minSdk = 24`, `targetSdk = 36`, `compileSdk = 36`

---

## 1. Release Engineering & Codebase Hygiene Audit

| Check Area | Method & Evidence | Finding | Status |
|---|---|---|---|
| **Incomplete / Placeholder Code Scan** | `grep -rnE "TODO|FIXME|mock|fake|printStackTrace|println" app/src/main/java` | **0 matches** in production Kotlin source files | **PASS** |
| **Hardcoded Secrets / API Keys** | Code & `.env.example` audit | Zero hardcoded keys in `.kt`/Gradle files; `google-services.json` contains standard Firebase client config; Gemini runs through `Firebase.ai` (Firebase AI Logic) | **PASS** |
| **Release Optimization (`R8` + Resource Shrinking)** | Updated `app/build.gradle.kts` (`isMinifyEnabled = true`, `isShrinkResources = true`) + `app/proguard-rules.pro` | `:app:minifyReleaseWithR8` (`mapping.txt` = 67.4 MB, `usage.txt` = 6.96 MB dead code removed) + `:app:convertShrunkResourcesToBinaryRelease` + `:app:optimizeReleaseResources` + `:app:lintVitalRelease` **ALL PASS** | **PASS** |
| **Debug Log & PII Leak Prevention** | Updated `FirestoreErrorHandler.kt` & `app/proguard-rules.pro` | `userId`, `email`, `tenantId`, and `providerInfo` gated strictly behind `BuildConfig.DEBUG`; `Log.v` / `Log.d` stripped in release bytecode via `-assumenosideeffects` | **PASS** |
| **Cleartext Network Transport** | `AndroidManifest.xml` (`android:usesCleartextTraffic="false"`) | HTTPS enforced platform-wide for release builds | **PASS** |
| **Auto Backup & Device Transfer Rules** | `backup_rules.xml` & `data_extraction_rules.xml` | Excludes Firebase Auth (`com.google.firebase.auth.api.Store.`) and App Check debug store (`com.google.firebase.appcheck.debug.store.`) from OS cloud backup | **PASS** |
| **Permissions Minimization** | `aapt2 dump badging app-debug.apk` | Only `INTERNET`, `ACCESS_NETWORK_STATE`, biometric/Credential Manager helper permissions, and `READ_GSERVICES`; zero dangerous storage, location, camera, contacts, or SMS permissions | **PASS** |
| **Android Static Analysis (Lint)** | `./gradlew :app:lintDebug` | **0 Errors**, **0 Fatal**, **59 non-fatal Warnings** | **PASS** |
| **Automated Unit, UI & Performance Tests** | `./gradlew :app:testDebugUnitTest --rerun-tasks` | **26 / 26 PASS** across 6 test suites (`0` failed, `0` skipped) | **PASS** |
| **Firestore Security Rules** | `FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js` + `DeployRules` RPC | **6 / 6 PASS** in emulator; rules deployed to live project `gen-lang-client-0970634676` | **PASS** |
| **Debug APK Assembly & Verification** | `./gradlew assembleDebug` + `apksigner verify` | `app/build/outputs/apk/debug/app-debug.apk` (**30,332,413 bytes**), v2 signature verified | **PASS** |
| **Signed Release APK (`assembleRelease`)** | `./gradlew :app:assembleRelease` | Stops at `:app:packageRelease` because `/app/applet/my-upload-key.jks` + signing env vars (`STORE_PASSWORD`, `KEY_PASSWORD`) are absent | **BLOCKED (Owner Action)** |
| **Physical Android Device Connection (`ADB`)** | `/opt/android/sdk/platform-tools/adb devices -l` | Empty device list in cloud container | **BLOCKED (Owner Action)** |

---

## 2. Phase 4 Release Fixes Applied During This Audit

1. **`app/build.gradle.kts` (`buildTypes.release`):** Enabled `isMinifyEnabled = true` and `isShrinkResources = true` (previously `isMinifyEnabled = false`), preserving `signingConfigs` and `signingConfig = signingConfigs.getByName("release")` untouched.
2. **`app/proguard-rules.pro`:** Added explicit keep rules for Firestore `@Keep` / `@IgnoreExtraProperties` models (`com.example.data.remote.**`), Room `@Entity` / `@Dao` / `RoomDatabase` subclasses, domain model enums (`com.example.domain.model.**`), Jetpack Credential Manager / Google ID (`androidx.credentials.**`, `com.google.android.libraries.identity.googleid.**`), anonymized stack trace line numbers (`SourceFile,LineNumberTable`), and stripping of `Log.v` / `Log.d` in release.
3. **`app/src/main/java/com/example/data/remote/FirestoreErrorHandler.kt`:** Gated sensitive `userId`, `email`, `tenantId`, and `providerInfo` fields behind `BuildConfig.DEBUG`, emitting only anonymous `{ signedIn, emailVerified }` flags in release error JSON logs.
4. **`app/src/main/AndroidManifest.xml`:** Added `android:usesCleartextTraffic="false"`.
5. **`app/src/main/res/xml/backup_rules.xml` & `data_extraction_rules.xml`:** Replaced boilerplate comments with explicit exclusion of Firebase Auth and App Check stores from cloud backup and device transfer.

---

## 3. Go / No-Go Blocker Register

| Severity | Item | Impact | Owner Resolution |
|---|---|---|---|
| **BLOCKER 1** | Missing Release Keystore (`my-upload-key.jks`) & Passwords | Prevents packaging a release-signed APK for Uptodown (debug-signed APKs must NOT be publicly distributed) | Generate `my-upload-key.jks` on owner workstation, set `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`, and run `./gradlew :app:assembleRelease` |
| **BLOCKER 2** | Release Certificate SHA-1 / SHA-256 Not Registered in Firebase | Live Google Sign-In (`CredentialManager`) will fail on release APK until release SHA-1 is added to Firebase Console + refreshed `google-services.json` | Add release SHA-1 & SHA-256 in Firebase Console (`gen-lang-client-0970634676`) and replace `app/google-services.json` |
| **BLOCKER 3** | No Physical Phone Connected (`adb devices -l` empty) | Prevents automated installation, TTID cold-start profiling, live Google Sign-In, live Gemini test, and Uptodown screenshot capture | Connect Android phone via USB debugging and run `adb install -r` + full smoke checklist |
| **LISTING REQ** | External Privacy Policy URL | Required for public Uptodown app store distribution because app collects Google Sign-In account and business ledger data | Publish privacy policy page on owner domain/site and enter URL in Uptodown Console |
