# KAROBAR MANAGER — PHASE 8 RELEASE SIGNING & BUILD VERIFICATION REPORT

**Application:** Karobar Manager  
**Package (`applicationId`):** `com.aistudio.karobarmanager.km749x`  
**Namespace:** `com.example`  
**Version:** `versionCode = 1`, `versionName = "1.0"`  
**SDK Matrix:** `minSdk = 24`, `compileSdk = 36`, `targetSdk = 36`  
**Audit Date:** 2026-12-18  

---

## 1. Signing & Keystore Verification

| Artifact / Secret | Expected Path / Env | Observed Status | Release Impact |
|---|---|---|---|
| Upload Keystore (`alias = "upload"`) | `KEYSTORE_PATH` or `my-upload-key.jks` | **MISSING** (`No such file or directory`) | Signed `assembleRelease` / `bundleRelease` **BLOCKED** (**D003**) |
| Keystore Passwords | `STORE_PASSWORD`, `KEY_PASSWORD` | **NOT SET** in container | Must be supplied securely outside repo at release time |
| Debug Keystore (`alias = "androiddebugkey"`) | `debug.keystore` (2,650 bytes) | **PRESENT** (SHA-1 `89:BF:8B:40:7C:D8:D0:B1:DB:98:BD:89:72:B6:82:CC:FB:6C:00:AE`, SHA-256 `5E:88:53:9A:0D:56:D6:E7:EC:6C:DA:22:7B:9F:8A:3D:52:BB:06:4D:1A:51:10:69:5A:E5:D3:A3:C3:54:97:F6`) | Used for debug APK only; **NOT valid for Uptodown / Play Store production launch** |
| Firebase `google-services.json` Certs | `app/google-services.json` | Contains only debug SHA-1 `89bf8b407cd8d0b1db98bd8972b682ccfb6c00ae` | Operator must add release upload SHA-1 & SHA-256 in Firebase Project Settings before release Auth/App Check testing |

---

## 2. Build, R8 Minification & Vital Lint Verification

All un-signed compilation, R8 shrinking/obfuscation, and release Vital Lint checks passed cleanly after all Phase 8 code edits:

| Task / Tool | Outcome | Verified Artifacts / Notes |
|---|---|---|
| `./gradlew :app:assembleDebug` | **BUILD SUCCESSFUL** | `app/build/outputs/apk/debug/app-debug.apk` (**31,366,611 bytes / ~29.9 MB**, `output-metadata.json`) |
| `./gradlew :app:compileReleaseKotlin` | **BUILD SUCCESSFUL** | Release Kotlin compilation clean with `BuildConfig.DEBUG = false` |
| `./gradlew :app:minifyReleaseWithR8` | **BUILD SUCCESSFUL** | `isMinifyEnabled = true`, `isShrinkResources = true`; R8 outputs generated in `app/build/outputs/mapping/release/` (`mapping.prt` 9.0 MB, `seeds.txt` 2.5 MB, `usage.txt` 7.0 MB, `resources.txt` 117 KB, `configuration.txt` 57 KB) |
| `./gradlew :app:lintVitalRelease` | **BUILD SUCCESSFUL** (4s) | Zero Fatal/Vital release lint errors |
| `compile_applet` | **BUILD SUCCEEDED** | Platform incremental build verification clean |

*Dependency Note:* `app/build.gradle.kts` currently declares `implementation(libs.firebase.appcheck.debug)` because `AppCheckInit.kt` in `src/main` references `DebugAppCheckProviderFactory` inside `if (BuildConfig.DEBUG)`. Future cleanup can split `AppCheckInit` across `src/debug` and `src/release` to allow `debugImplementation(libs.firebase.appcheck.debug)`.

---

## 3. 16 KB ELF Page Size & ZIP Alignment Verification

Direct binary inspection of `app/build/outputs/apk/debug/app-debug.apk` (`zipfile` + ELF header `PT_LOAD` parser) confirmed all **8** native `.so` libraries across all 4 ABIs (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) are 16 KB aligned:

| Native Library (all 4 ABIs) | Compression | ZIP `data_offset % 16384` | ELF `PT_LOAD` `p_align` | Status |
|---|---|---|---|---|
| `libandroidx.graphics.path.so` (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) | `0` (STORED) | `0` (Exact 16 KB aligned) | `0x4000` (16,384 bytes) | PASS |
| `libdatastore_shared_counter.so` (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) | `0` (STORED) | `0` (Exact 16 KB aligned) | `0x4000` (`arm64-v8a`/`x86_64`/`armeabi-v7a`/`x86`) | PASS |

---

## 4. Operator Signed Release Commands (Once Keystore Is Provided)

```bash
export KEYSTORE_PATH=/secure/path/my-upload-key.jks
export STORE_PASSWORD="<upload-store-password>"
export KEY_PASSWORD="<upload-key-password>"
./gradlew :app:assembleRelease :app:bundleRelease --no-daemon
$ANDROID_SDK_ROOT/build-tools/*/apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
```
