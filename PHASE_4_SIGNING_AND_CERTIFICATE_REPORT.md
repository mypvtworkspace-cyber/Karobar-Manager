# PHASE 4 — SIGNING AND CERTIFICATE REPORT

**Application ID:** `com.aistudio.karobarmanager.km749x`
**Audit Date:** 2026-12-12

---

## 1. Debug Signing Configuration (Verified)

Inspected `debug.keystore` (`2,650` bytes) via `/usr/bin/keytool -list -v -keystore debug.keystore -storepass android -alias androiddebugkey` and verified compiled `app/build/outputs/apk/debug/app-debug.apk` via `/opt/android/sdk/build-tools/36.0.0/apksigner verify --print-certs --verbose`:

| Field | Verified Value |
|---|---|
| **Keystore File** | `/app/applet/debug.keystore` (`signingConfigs.debugConfig`, untouched) |
| **Alias** | `androiddebugkey` |
| **Certificate DN** | `CN=Android Debug, O=Android, C=US` |
| **Validity** | `Fri Dec 11 08:23:18 UTC 2026` until `Wed Apr 29 08:23:18 UTC 2054` |
| **Algorithm / Key Size** | `SHA256withRSA` (`RSA 2048-bit`) |
| **Debug SHA-1** | `89:BF:8B:40:7C:D8:D0:B1:DB:98:BD:89:72:B6:82:CC:FB:6C:00:AE` |
| **Debug SHA-256** | `5E:88:53:9A:0D:56:D6:E7:EC:6C:DA:22:7B:9F:8A:3D:52:BB:06:4D:1A:51:10:69:5A:E5:D3:A3:C3:54:97:F6` |
| **APK Signature Schemes (`app-debug.apk`)** | Verified using APK Signature Scheme **v2** (`v1=false`, `v2=true`) |
| **Public Distribution Policy** | **DO NOT DISTRIBUTE `app-debug.apk` TO UPTODOWN.** Debug certificates are insecure and rejected by app stores. |

---

## 2. Release Signing Configuration Audit (`BLOCKED`)

Inspected `app/build.gradle.kts` lines 27–34 (preserved untouched per build policy):
```kotlin
create("release") {
  val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
  storeFile = file(keystorePath)
  storePassword = System.getenv("STORE_PASSWORD")
  keyAlias = "upload"
  keyPassword = System.getenv("KEY_PASSWORD")
}
```
Verification result:
- `/app/applet/my-upload-key.jks`: **NOT PRESENT**
- `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` env vars: **NOT SET**
- `./gradlew :app:assembleRelease` failure at `:app:packageRelease`:
  > `Type 'com.android.build.gradle.tasks.PackageApplication' property 'signingConfigData$gradle_core.signingConfigData.storeFile' specifies file '/app/applet/my-upload-key.jks' which doesn't exist.`

---

## 3. Owner Instructions: Create Production Upload Keystore & Build Signed APK

Run these exact steps on your secure local machine (never commit `.jks` files or passwords into Git):

### Step 1: Generate Release Upload Keystore (Windows PowerShell / Linux / macOS)
```bash
keytool -genkeypair -v \
  -keystore my-upload-key.jks \
  -alias upload \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -storetype PKCS12
```
*Store `my-upload-key.jks` and both passwords safely in a password manager / offline backup. Losing this keystore permanently prevents updating your app under the same package name on Uptodown.*

### Step 2: Extract Release SHA-1 and SHA-256 Fingerprints
```bash
keytool -list -v -keystore my-upload-key.jks -alias upload
```
Copy both **SHA1** and **SHA256** fingerprints into:
**Firebase Console -> Project `gen-lang-client-0970634676` -> Project Settings -> Your Apps (`com.aistudio.karobarmanager.km749x`) -> Add fingerprint**, then download the updated `google-services.json` and place it at `app/google-services.json`.

### Step 3: Build & Verify Signed Release APK
**Windows PowerShell:**
```powershell
$env:KEYSTORE_PATH="C:\secure\keys\my-upload-key.jks"
$env:STORE_PASSWORD="<YOUR_STORE_PASSWORD>"
$env:KEY_PASSWORD="<YOUR_KEY_PASSWORD>"
.\gradlew.bat :app:assembleRelease
```
**macOS / Linux:**
```bash
export KEYSTORE_PATH="/secure/keys/my-upload-key.jks"
export STORE_PASSWORD="<YOUR_STORE_PASSWORD>"
export KEY_PASSWORD="<YOUR_KEY_PASSWORD>"
./gradlew :app:assembleRelease
```
Output artifact: `app/build/outputs/apk/release/app-release.apk`

### Step 4: Verify Signed Release APK Before Device/Uptodown Upload
```bash
apksigner verify --print-certs --verbose app/build/outputs/apk/release/app-release.apk
```
Confirm `Verified using v2 scheme: true` and the signer SHA-256 matches your release keystore (NOT `CN=Android Debug`).
