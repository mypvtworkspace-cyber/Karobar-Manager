# KAROBAR MANAGER — PHYSICAL DEVICE & LENOVO TB330FU QA REPORT

**Application:** Karobar Manager (`com.aistudio.karobarmanager.km749x`, v1.0)  
**Target Reference Tablet:** Lenovo TB330FU (`w1200dp-h750dp-mdpi` landscape / tablet qualifiers)  
**Target Smartphone:** Standard Android Phone (`w412dp-h915dp-mdpi`)  
**Min SDK / Target SDK:** API 24 / API 36 (`minSdk = 24`, `targetSdk = 36`)  
**Audit Date:** 2026-12-18  

---

## 1. Execution Environment Reality (Honest Status)

> **Container Constraint:** There is **no physical Android device, Lenovo TB330FU hardware, streaming emulator access, or ADB daemon** inside the cloud build container. Physical USB/ADB installation and live hardware touch/network tests are reported strictly as **`NOT RUN / BLOCKED`**.

| Verification Layer | Device / Profile | Status | Verified Artifact / Evidence |
|---|---|---|---|
| Debug APK Compilation | Universal (`app-debug.apk`) | **PASSED** | `app/build/outputs/apk/debug/app-debug.apk` (`assembleDebug`, `exit 0`) |
| R8 Minification & Resource Shrinking | Release build config | **PASSED** | `:app:minifyReleaseWithR8` (`exit 0`), `:app:lintVitalRelease` (`exit 0`, 0 vital errors) |
| Smartphone Adaptive UI (Compose + Robolectric) | `w412dp-h915dp-mdpi` (API 36) | **PASSED (JVM)** | `Phase7IdentityAndGovernanceVerificationTest` (4/4 PASS) — verifies `MyProfileAndVerificationScreen` displaying all 6 Wholesaler lifecycle statuses |
| Lenovo TB330FU Tablet UI (Compose + Robolectric) | `w1200dp-h750dp-mdpi` (API 36) | **PASSED (JVM)** | `Phase7LenovoTabletVerificationTest` (1/1 PASS) & `AdaptiveTabletRobolectricTest` (2/2 PASS) — verifies simultaneous List-Detail (`owner_profile_results_list` + `owner_profile_inspector_pane`), all 6 Wholesaler gates, and `RCPT-TB330FU-108` |
| Physical Phone ADB Install & Smoke QA | Real Android Handset | **NOT RUN / BLOCKED** | No ADB / physical device attached in container |
| Lenovo TB330FU Physical ADB Install & Smoke QA | Real Lenovo TB330FU | **NOT RUN / BLOCKED** | No ADB / physical Lenovo TB330FU tablet attached in container |

---

## 2. Physical Device & Lenovo TB330FU Operator Verification Checklist

Run these commands once a **Lenovo TB330FU** (and an Android smartphone) are connected via USB Debugging (`adb devices`):

```bash
# 1. Verify connected hardware
adb devices -l

# 2. Install verified debug APK (or release APK once signed with upload keystore)
adb install -r app/build/outputs/apk/debug/app-debug.apk

# 3. Verify clean launch & cold startup latency
adb shell am start -W -n com.aistudio.karobarmanager.km749x/com.example.MainActivity
```

### Manual Hardware Smoke Test Cases (For Lenovo TB330FU & Smartphone)
1. **Cold Launch & Edge-to-Edge Insets:** Confirm intro/login renders cleanly in both portrait & landscape with zero bottom bar or cutout clipping.
2. **Google Sign-In & Owner Center (`mypvtworkspace@gmail.com` / `zk0967518@gmail.com`):** Confirm Credential Manager Google Sign-In completes and Owner Control Center unlocks with simultaneous two-pane Profile Inspector on Lenovo TB330FU landscape (`>= 840dp`).
3. **KMR/KMW Onboarding:** Create new Retailer (`KMR-XXXXX`) and Wholesaler (`KMW-XXXXX`) accounts; confirm permanent IDs appear and persist across force-stop + cold relaunch.
4. **6-Status Wholesaler Lifecycle:** Verify Registration, Identity Verification, Monthly Fee Assessment, Monthly Fee Payment, Payment Verification, and Feature Eligibility match across Owner Inspector and Wholesaler `My Profile`.
5. **Airplane Mode Offline POS -> Reconnect Sync:** Enable Airplane Mode, complete a POS sale and Udhaar payment, confirm local Room persistence across app restart, disable Airplane Mode, and confirm pending outbox syncs cleanly (`USER_PROFILE` -> `BUSINESS` -> commerce records).
6. **Multi-Window & Rotation on Lenovo TB330FU:** Rotate between portrait and landscape and test split-screen resize without crashes or lost form input.
