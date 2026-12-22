# KAROBAR MANAGER — PHASE 6F: RELEASE CANDIDATE & PRODUCTION READINESS REPORT

**App Name:** `Karobar Manager` (`res/values/strings.xml` + `metadata.json`)  
**Application ID:** `com.aistudio.karobarmanager.km749x`  
**Version:** `versionCode = 1` | `versionName = "1.0"`  
**SDK Compatibility:** `minSdk = 24` | `targetSdk = 36` | `compileSdk = 36`  
**Brand & Attribution:** `Powered by Launchly` • Creator: `Mr Zaheer`

---

## 1. Debug Release-Candidate APK Artifact

- **Path:** `app/build/outputs/apk/debug/app-debug.apk`
- **Size:** `30M` (30 MB)
- **SHA-256 Checksum:**  
  `8806780804215811fa337a1d7edb8357cf0ef98aaf662c2addf513707bd20ab5`
- **Compile & Quality Gates:**
  - Debug APK build (`:app:assembleDebug`): **PASS**
  - Release code shrinker (`:app:minifyReleaseWithR8`): **PASS**
  - Release Lint (`:app:lintVitalRelease`): **PASS**
  - Full Test Suite: **46/46 Android tests + 5/5 Functions tests + 12/12 Firestore Emulator tests PASS**

---

## 2. Explicit External Release Blockers (Action Required Outside Container)

| Blocker | Current Status | Action Required by Operator |
|---|---|---|
| Upload Keystore (`my-upload-key.jks` / `KEYSTORE_PATH`) | **BLOCKED** (absent in container) | Supply release upload keystore and `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` environment variables, then run `./gradlew :app:assembleRelease :app:bundleRelease` |
| Firebase Remote Deployment | **BLOCKED** (CLI unauthenticated in container) | Run `firebase login` and deploy `firestore.rules`, `firestore.indexes.json`, and `functions/` to project `gen-lang-client-0970634676` |
| Physical Device / Tablet QA | **NOT RUN** (no ADB/emulator in container) | Install `app-debug.apk` (or signed release APK) on physical Android phone & tablet and complete checklist below |

---

## 3. ADB USB Installation Commands

```bash
# 1. Verify USB Debugging connection
adb devices

# 2. Verify SHA-256 matches build artifact before install
sha256sum app/build/outputs/apk/debug/app-debug.apk

# 3. Install Debug Release-Candidate APK
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## 4. Physical Smartphone & Tablet QA Checklist

- [ ] **Google Sign-In (Dual Admin):** Sign in with `mypvtworkspace@gmail.com` and verify Owner Control Center renders Overview KPIs immediately. Sign in with `zk0967518@gmail.com` and verify identical Owner governance privileges.
- [ ] **Admin Revocation Check:** Temporarily mark a test `/admins/{uid}` `status = "REVOKED"` and verify Owner Center immediately denies access.
- [ ] **Owner Config & Rollback:** Toggle platform settings in Owner Center -> Governance, verify v+1 saves cleanly, and test rollback to prior snapshot in **Configuration History & Rollback**.
- [ ] **Sponsor & Ads Full Lifecycle:** Submit sponsor & banner/video ad campaign -> Owner Review -> Manual Cash Receipt confirmation -> Schedule Window -> Verify impression deduplication and Pause/Resume/Stop controls in **Advertise With Us**.
- [ ] **No Subscription / Manual Access Fee Alignment:** Confirm UI displays `"Access Fee"` / `"Manual Owner Approval"` with zero recurring auto-billing options.
- [ ] **Offline POS & Cold Restart:** Enable Airplane Mode -> ring up 3 Khata & Cash sales -> force close app -> reopen offline -> verify exact balances -> reconnect and confirm Pending Sync drains cleanly.
- [ ] **Urdu RTL & Tablet Two-Pane:** Switch language to Urdu (`ur`) and verify RTL layout; test landscape & portrait on Android tablet (`NavigationRail` + multi-pane responsiveness).
