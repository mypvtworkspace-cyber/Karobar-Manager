# PHASE 4 — RELEASE BUILD & ARTIFACT REPORT

**Application:** Karobar Manager (`com.aistudio.karobarmanager.km749x`)
**Namespace:** `com.example`
**Audit Date:** 2026-12-12

---

## 1. Verified Build Configuration & Manifest Metadata

Extracted directly from `app/build.gradle.kts` and `/opt/android/sdk/build-tools/36.0.0/aapt2 dump badging app/build/outputs/apk/debug/app-debug.apk`:

| Property | Verified Value |
|---|---|
| **`applicationId`** | `com.aistudio.karobarmanager.km749x` |
| **`versionCode`** | `1` |
| **`versionName`** | `1.0` |
| **`minSdkVersion`** | `24` (Android 7.0) |
| **`targetSdkVersion`** | `36` (Android 16) |
| **`compileSdkVersion`** | `36` (`minorApiLevel = 1`) |
| **`application-label`** | `Karobar Manager` |
| **`release.isMinifyEnabled`** | **`true`** (Verified enabled in Phase 4) |
| **`release.isShrinkResources`** | **`true`** (Verified enabled in Phase 4) |
| **`release.proguardFiles`** | `proguard-android-optimize.txt`, `app/proguard-rules.pro` |

### Verified Merged Permissions (`aapt2 dump badging`)
- `android.permission.INTERNET`
- `android.permission.ACCESS_NETWORK_STATE`
- `android.permission.USE_BIOMETRIC` *(auto-merged by Jetpack Credential Manager AAR)*
- `android.permission.USE_FINGERPRINT` *(auto-merged by Jetpack Credential Manager AAR)*
- `com.google.android.providers.gsf.permission.READ_GSERVICES` *(auto-merged by Google Services)*
- `com.aistudio.karobarmanager.km749x.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`
- **Zero dangerous permissions** (`CAMERA`, `READ_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, `ACCESS_FINE_LOCATION`, `READ_CONTACTS`, `RECORD_AUDIO` are all absent).

---

## 2. Build & Verification Matrix

| Gradle / CLI Target | Result | Measured Output |
|---|---|---|
| `compile_applet` | **PASS** | `Build succeeded - the applet is compiled` |
| `./gradlew :app:testDebugUnitTest --rerun-tasks` | **PASS (26 / 26)** | 6 test suites, 0 failed, 0 skipped (post-Phase-4 edits) |
| `./gradlew assembleDebug` | **PASS** | `app/build/outputs/apk/debug/app-debug.apk` (**30,332,413 bytes** / ~28.9 MiB) |
| `apksigner verify --print-certs app-debug.apk` | **PASS** | `Verifies`, APK Signature Scheme `v2` (`CN=Android Debug`, SHA-1 `89bf8b407cd8d0b1db98bd8972b682ccfb6c00ae`) |
| `./gradlew :app:lintDebug` | **PASS** | **0 Errors**, **0 Fatal**, **59 non-fatal Warnings** (`app/build/reports/lint-results-debug.xml`) |
| `./gradlew :app:compileReleaseKotlin` | **PASS** | Clean release Kotlin compilation (5 unchecked-cast compiler warnings only) |
| `./gradlew :app:minifyReleaseWithR8` | **PASS** | R8 completed cleanly: `mapping.txt` (`67,433,536` bytes), `usage.txt` (`6,965,656` bytes eliminated), `seeds.txt` (`2,338,082` bytes) |
| `./gradlew :app:convertShrunkResourcesToBinaryRelease` + `:app:optimizeReleaseResources` | **PASS** | Resource shrinking succeeded (`resources.txt` = `118,703` bytes) |
| `./gradlew :app:lintVitalRelease` | **PASS** | **0 Vital/Fatal errors** in release build |
| `./gradlew :app:packageRelease` (`:app:assembleRelease`) | **BLOCKED** | Fails solely at `:app:packageRelease` because `/app/applet/my-upload-key.jks` does not exist (`KEYSTORE_PATH` / passwords unset) |

---

## 3. Exact ProGuard / R8 Coverage (`app/proguard-rules.pro`)

- Kept `@androidx.annotation.Keep`, `@com.google.firebase.firestore.IgnoreExtraProperties`, and `com.example.data.remote.**` members so Firestore reflection deserialization cannot break under R8 obfuscation.
- Kept `com.example.domain.model.**` and enum `values()`/`valueOf()`.
- Kept `RoomDatabase` subclasses, `@Entity`, and `@Dao` types in `com.example.data.local.**`.
- Kept `androidx.credentials.**` and `com.google.android.libraries.identity.googleid.**` for Credential Manager Google Sign-In.
- Stripped `android.util.Log.v(...)` and `android.util.Log.d(...)` from release DEX while preserving `SourceFile,LineNumberTable` for stack traces.

---

## 4. Exact Remaining Step to Produce Signed `app-release.apk`

Once the owner creates `my-upload-key.jks` and exports `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD`, running `./gradlew :app:assembleRelease` executes the already-verified R8 + resource-shrinking pipeline and packages `app/build/outputs/apk/release/app-release.apk`.
