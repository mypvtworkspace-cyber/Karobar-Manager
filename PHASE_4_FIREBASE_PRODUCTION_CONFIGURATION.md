# PHASE 4 — FIREBASE PRODUCTION CONFIGURATION

**Project ID:** `gen-lang-client-0970634676`
**Project Number:** `252144630386`
**Firestore Named Database:** `ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`
**Android Package Name:** `com.aistudio.karobarmanager.km749x`
**Audit Date:** 2026-12-12

---

## 1. Verified Configuration Files in Repository

1. **`app/google-services.json`:**
   - `mobilesdk_app_id`: `1:252144630386:android:36e5986f4ed0f7627e60eb`
   - `package_name`: `com.aistudio.karobarmanager.km749x`
   - Registered Android OAuth Client (`client_type: 1`): `252144630386-oh779jbmf0ub02s627dd4nbgn90h9k0p.apps.googleusercontent.com`
   - Registered Debug Certificate Hash (`certificate_hash`): `89bf8b407cd8d0b1db98bd8972b682ccfb6c00ae` (Verified exact match to `debug.keystore` SHA-1!)
   - Registered Web OAuth Client (`client_type: 3`, injected as `R.string.default_web_client_id`): `252144630386-ial1534ndb874epkdg189n3ajlcdu13h.apps.googleusercontent.com`
2. **`app/src/main/res/values/firebase_applet_config.xml`:**
   - `firestore_database_id`: `ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`
   - `recaptcha_site_key`: `6LeckkUuAAAAAOtUAmZBpTv0U5sJaSaVZmBSNv4n`
3. **`firestore.rules`:**
   - Verified `6 / 6` against Firestore Emulator (`127.0.0.1:8085`).
   - Deployed live to project `gen-lang-client-0970634676` via Firebase Management `DeployRules` RPC.
   - Bootstrapped Owner Admin identity: `mypvtworkspace@gmail.com` with mandatory `request.auth.token.email_verified == true`.

---

## 2. CRITICAL App Check Finding (Corrected From Earlier Docs)

Direct inspection of `app/src/main/java/com/example/data/remote/AppCheckInit.kt` and `app/build.gradle.kts` confirms:
- **Debug Builds (`BuildConfig.DEBUG == true`):** Install `DebugAppCheckProviderFactory.getInstance()`. Can accept `FIREBASE_APPCHECK_DEBUG_TOKEN` Intent extra or read auto-generated debug secret from Logcat.
- **Release Builds (`BuildConfig.DEBUG == false`):** Install **`RecaptchaAppCheckProviderFactory.getInstance(siteKey)`** using `libs.firebase.appcheck.recaptcha` and `R.string.recaptcha_site_key` (`6LeckkUuAAAAAOtUAmZBpTv0U5sJaSaVZmBSNv4n`).
- **Uptodown Distribution Implication:** Because Karobar Manager is distributed outside Google Play (via Uptodown APK), using **reCAPTCHA Enterprise App Check** instead of Play Integrity is architecturally correct—Play Integrity frequently rejects sideloaded/non-Play-installed APKs unless Play Store installer attribution exists. *Note: Live runtime App Check token verification with Firebase servers could not be run in the headless container and must be verified on physical hardware.*

---

## 3. Production Checklist Before Release Distribution

| Component | Current State | Owner Action Required |
|---|---|---|
| **Debug SHA-1 in `google-services.json`** | `89:BF:8B:40:7C:D8:D0:B1:DB:98:BD:89:72:B6:82:CC:FB:6C:00:AE` registered | None for debug testing on this project's `debug.keystore` |
| **Debug SHA-256 in Firebase Console** | `5E:88:53:9A:0D:56:D6:E7:EC:6C:DA:22:7B:9F:8A:3D:52:BB:06:4D:1A:51:10:69:5A:E5:D3:A3:C3:54:97:F6` | Confirm added under Project Settings -> Your apps (`com.aistudio.karobarmanager.km749x`) if using Firebase Phone/App Check/Dynamic Links |
| **Release Upload Key SHA-1 & SHA-256** | **NOT REGISTERED** (release keystore not yet created) | 1. Generate `my-upload-key.jks`<br>2. Run `keytool -list -v -keystore my-upload-key.jks -alias upload`<br>3. Add both Release SHA-1 and Release SHA-256 to Firebase Console -> Android app `com.aistudio.karobarmanager.km749x`<br>4. Download updated `google-services.json` into `app/google-services.json` before final `./gradlew :app:assembleRelease` |
| **Google Sign-In Consent Screen (GCP)** | Uses Web Client `252144630386-ial1534ndb874epkdg189n3ajlcdu13h.apps.googleusercontent.com` | Ensure OAuth Consent Screen in Google Cloud Console is set to **Published / In Production** (not "Testing" with 100-user cap) so public Uptodown users can sign in with Google |
| **Firebase Auth Sign-In Providers** | Google provider active for Credential Manager | Verify Google provider is Enabled in Firebase Authentication -> Sign-in method |
| **Firestore Security Rules** | Deployed (`DeployRules`) + 6/6 tested | Monitor live queries in Firebase Console for any needed composite indexes if new multi-field `orderBy` queries are introduced later |
| **App Check Enforcement** | `RecaptchaAppCheckProviderFactory` configured in APK | Verify in Firebase Console -> App Check -> Apps (`com.aistudio.karobarmanager.km749x`) that reCAPTCHA Enterprise provider is registered for site key `6LeckkUuAAAAAOtUAmZBpTv0U5sJaSaVZmBSNv4n` before toggling strict Enforcement on Firestore / AI Logic |
