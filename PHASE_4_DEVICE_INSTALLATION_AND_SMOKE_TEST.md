# PHASE 4 — DEVICE INSTALLATION & SMOKE TEST REPORT

**Application:** Karobar Manager (`com.aistudio.karobarmanager.km749x`)
**Audit Date:** 2026-12-12
**ADB Binary Checked:** `/opt/android/sdk/platform-tools/adb`
**Connected Devices (`adb devices -l`):** Empty (`List of devices attached` — 0 devices)

---

## 1. Execution Status in Container Environment

| Check | Result | Reason |
|---|---|---|
| **Physical Device Detection (`adb devices -l`)** | **NO DEVICES FOUND** | Cloud headless container has no USB/wireless Android device and no Android emulator/ADB daemon connected |
| **Direct ADB Install (`adb install -r`)** | **BLOCKED** | No attached target device |
| **On-Device Smoke Test & Logcat Check** | **BLOCKED** | Pending physical phone installation by owner |

**Available Verified Debug APK for Local QA Only:**
`app/build/outputs/apk/debug/app-debug.apk` (`30,332,413` bytes, signed with `debug.keystore` matching SHA-1 already registered in `app/google-services.json`).
*For public Uptodown distribution, generate `my-upload-key.jks` first and install `app-release.apk` instead.*

---

## 2. Owner Physical Device Installation Instructions (Windows PowerShell)

1. On your Android phone (`Android 7.0+` / API 24+): enable **Developer Options** -> **USB Debugging**.
2. Connect phone via USB cable and accept the **Allow USB Debugging** RSA prompt on screen.
3. Verify connection:
   ```powershell
   adb devices -l
   ```
4. **Install Debug APK (for immediate local QA with existing `google-services.json` debug SHA-1):**
   ```powershell
   adb install -r app\build\outputs\apk\debug\app-debug.apk
   ```
   *(Or after generating `my-upload-key.jks` & updating `google-services.json`, install the release build:* `adb install -r app\build\outputs\apk\release\app-release.apk`*)*
5. Capture live startup logs & crash checks:
   ```powershell
   adb logcat -c
   adb shell am start -W -n com.aistudio.karobarmanager.km749x/com.example.MainActivity
   adb logcat *:E
   ```

---

## 3. Physical Device Smoke Test Checklist (24 End-to-End Scenarios)

Mark `[x]` once verified on hardware before submitting APK to Uptodown:

### Authentication & Onboarding
- [ ] **1. Cold launch speed:** App opens cleanly to `AuthScreen` within ~1–2 seconds; zero crash/ANR.
- [ ] **2. Google Sign-In:** Tap "Continue with Google" -> Credential Manager account picker opens -> Firebase Auth signs in.
- [ ] **3. Silent Re-Auth:** Force-close app, reopen -> automatically restores session without tapping Sign In again.
- [ ] **4. Business Onboarding (Retailer):** Create retailer store -> opens Retailer Home directly (`ACTIVE`), no Promote CTA on home.
- [ ] **5. Business Onboarding (Wholesaler):** Create wholesaler with catalog/MOQ -> opens Wholesaler Dashboard with Urdu pending-approval banner.

### Core Operations & Persistence
- [ ] **6. Product CRUD + Photo Picker:** Add product with pack multiplier (e.g., `1 Carton = 12 Pieces`) and attach product image via Android Photo Picker (verify zero storage permission prompt).
- [ ] **7. POS Sale + Thermal Receipt + Share:** Add base/pack items, apply tax/discount, test Split Cash+Karz checkout, tap Share Receipt.
- [ ] **8. Sale Return Reversal:** Open POS Receipts tab -> return sale -> stock increases and customer balance updates accurately.
- [ ] **9. Udhaar Khata & Payment:** Add customer + supplier, record payment -> immutable ledger row added + balance drops -> share statement.
- [ ] **10. Purchases & P&L:** Record supplier purchase & operating expense -> confirm Revenue/COGS/Gross/Net P&L updates.
- [ ] **11. Offline Survival & App Restart:** Enable Airplane Mode, complete a POS sale, kill app from Recents, reopen -> sale & updated stock remain visible; restore internet -> `SyncStatusChip` / Cloud Backup clears pending count.

### Marketplace, AI, Insights & Settings
- [ ] **12. Discover & Best Wholesalers:** Filter by city/category, compare 2+ wholesalers, submit enquiry -> wholesaler replies with quote.
- [ ] **13. Anti-Self-Rating & Star Review:** Rate approved wholesaler 1–5 stars; verify own listing cannot be self-rated.
- [ ] **14. Customer Insights Gate:** Verify unentitled business sees "Access Limited" and "Request Access from Owner" creates ticket.
- [ ] **15. AI Business Advisor:** Ask question + attach receipt photo -> live streaming Gemini response cites real observed KPIs (`App Check` token succeeds).
- [ ] **16. Theme & Urdu RTL Toggle:** Switch Dark Mode and `اردو (RTL)` -> layout mirrors cleanly without clipped text or overlapping buttons.
- [ ] **17. Tablet / Split-Screen Adaptive UI:** Rotate or test `>= 600dp` width -> `NavigationRail` and 2-pane POS appear cleanly.

### Owner Control Center (Sign in as `mypvtworkspace@gmail.com`)
- [ ] **18. Admin Visibility:** Confirm `Owner Control Center` appears only for verified `mypvtworkspace@gmail.com` / `/admins` accounts.
- [ ] **19. Business Governance:** Approve pending wholesaler -> verify listing appears in Discover Wholesalers.
- [ ] **20. Entitlement Toggle:** Grant `customer_insights` -> verify merchant immediately unlocks loyalty tiers.
- [ ] **21. Payment & Subscription Verification:** Verify pending promo/subscription with mandatory reason -> check `Audit` tab log entry.
- [ ] **22. 3-Day Announcement Cap:** Publish announcement -> confirm max 3 days enforced and banner appears on business dashboard.
- [ ] **23. Support Ticket Reply:** Reply to merchant ticket -> verify merchant sees reply in `Contact Owner`.
- [ ] **24. Sign Out & Switch Account:** Sign out -> clears Credential Manager state cleanly and returns to `AuthScreen`.
