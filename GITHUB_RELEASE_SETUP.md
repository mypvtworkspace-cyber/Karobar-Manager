# Karobar Manager — GitHub Releases & Direct APK Download Guide

**Repository:** `https://github.com/mypvtworkspace-cyber/Karobar-Manager`  
**Package ID:** `com.aistudio.karobarmanager.km749x`  
**Current Version:** `versionName = "1.0"`, `versionCode = 1`  
**SDK Matrix:** `minSdk = 24` (Android 7.0+) / `compileSdk = 36` (36.1) / `targetSdk = 36`  

---

## 1. Repository Setup & Publishing From AI Studio

1. Push this project to `https://github.com/mypvtworkspace-cyber/Karobar-Manager` (`main` branch) using the **GitHub** button in AI Studio.
2. `.gitignore` already excludes sensitive and generated artifacts (`debug.keystore`, `debug.keystore.base64`, `*.jks`, `*.keystore`, `*.p12`, `*.pfx`, `*.pem`, `*.key`, `*service-account*.json`, `.env`, `local.properties`, `*.apk`, `*.aab`, `.build-outputs/`, `functions/node_modules/`, and `*-debug.log`).
3. Verify `app/google-services.json` is reviewed before keeping the repository public: it contains Android **client** Firebase configuration for project `gen-lang-client-0970634676` (no service-account private keys), including entries for sibling apps in that Firebase project.

---

## 2. Required GitHub Actions Secrets (for Signed Production Releases)

Go to **GitHub Repository → Settings → Secrets and variables → Actions → New repository secret**:

| Secret Name | Required For | Value |
|---|---|---|
| `RELEASE_KEYSTORE_BASE64` | Signed Release APK & AAB | Output of `base64 -w 0 my-upload-key.jks` (keystore must contain key alias `upload`, matching `app/build.gradle.kts`) |
| `RELEASE_STORE_PASSWORD` | Signed Release APK & AAB | Upload keystore store password |
| `RELEASE_KEY_PASSWORD` | Signed Release APK & AAB | Upload key password |
| `DEBUG_KEYSTORE_BASE64` | Optional (consistent CI debug signing) | Base64 of `debug.keystore` if you want CI debug APKs to match an existing debug installation |

**Signing continuity warning:** Android rejects in-place updates if a new APK is signed with a different certificate than the installed app. Always keep the same `my-upload-key.jks` backup safely offline and register its **SHA-1** and **SHA-256** fingerprints in **Firebase Console → Project Settings → Android app (`com.aistudio.karobarmanager.km749x`)** before releasing so Google Sign-In and App Check succeed on release builds.

---

## 3. Automated Workflows Included

1. **CI (`/.github/workflows/android-ci.yml`)** — runs automatically on every push/PR to `main` and manual dispatch:
   - Cloud Functions tests (`node --test functions/index.test.js`)
   - Android unit & Robolectric tests (`./gradlew :app:testDebugUnitTest --no-daemon`)
   - Debug APK build + Release Kotlin compile + Vital Lint
   - `aapt2`, `apksigner`, and 16 KB ELF page-alignment verification
   - Uploads APK, `.sha256`, verification logs, and test reports as CI artifacts (14-day retention)

2. **Release (`/.github/workflows/android-release.yml`)** — publishes permanent GitHub Release assets with verified direct `.apk` download links:
   - **Signed Production Release:** Push a semantic version tag (e.g., `git tag v1.0.0 && git push origin v1.0.0`) or manually dispatch with `build_variant = release` and `publish_release = true`. Fails closed if upload keystore secrets are missing (never substitutes a debug APK for a production release).
   - **Debug Pre-Release (for testing before upload key exists):** Manually run **Actions → Android Release & Direct APK Download → Run workflow** with:
     - `build_variant`: `debug`
     - `tag_name`: `v1.0.0-debug`
     - `publish_release`: `true`
     - `prerelease`: `true`
   - Verifies that the tag does not already exist (preserving all previous releases for rollback), attaches both the `.apk` and `.sha256` checksum, and verifies HTTP `200` on the direct download URL.

---

## 4. Direct Download URL Pattern (After First Release Runs)

Once the workflow publishes a release (for example tag `v1.0.0`), GitHub serves permanent direct downloads at:

- Release Page: `https://github.com/mypvtworkspace-cyber/Karobar-Manager/releases/tag/v1.0.0`
- Direct Signed APK: `https://github.com/mypvtworkspace-cyber/Karobar-Manager/releases/download/v1.0.0/KarobarManager-v1.0.0-release.apk`
- Direct Debug Pre-Release APK (`v1.0.0-debug`): `https://github.com/mypvtworkspace-cyber/Karobar-Manager/releases/download/v1.0.0-debug/KarobarManager-v1.0.0-debug.apk`

Because the repository is public, these release asset URLs allow direct downloads without authentication once published.

---

## 5. End-User Android Installation Instructions

1. Download the `.apk` from the published GitHub Release direct download link (and optionally verify its checksum against the attached `.sha256` file).
2. Open the downloaded `.apk` on an Android 7.0+ (`minSdk 24`) smartphone or tablet (e.g., Lenovo TB330FU).
3. If prompted, allow **Install unknown apps** for your browser or file manager.
4. Tap **Install** (if upgrading from a different signing certificate, uninstall the older build first).
5. Ensure live Firebase rules, 25 indexes, and 16 Cloud Functions are deployed to `gen-lang-client-0970634676` and that the APK's signing SHA-1/SHA-256 is registered in Firebase Console before testing live Google Sign-In.
