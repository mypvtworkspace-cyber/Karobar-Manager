# PHASE 4 — UPTODOWN APP LISTING & SUBMISSION PACKAGE

**Target Platform:** Uptodown Developers Console (`support.uptodown.com` / `developers.uptodown.com`)
**Package Name:** `com.aistudio.karobarmanager.km749x`
**Version Name / Code:** `1.0` (`versionCode = 1`)
**Supported Android Versions:** Android `7.0` (API `24`) through Android `16` (API `36`)
**Distribution Status:** **NOT SUBMITTED** — Listing copy and assets ready; requires release-signed APK, live screenshots, and owner privacy URL.

---

## 1. Ready-to-Paste Uptodown Store Metadata

### App Name (2–30 chars, no emojis/buzzwords)
```text
Karobar Manager
```

### Suggested Primary Category & Subcategory
- **Primary Category:** `Business` (or `Productivity` -> `Finance / Retail POS`)
- **Age Rating:** `Everyone` / `3+`
- **Price Model:** Freemium (B2B SaaS / optional owner-verified plans via manual billing; zero hidden in-app adware)
- **Languages Supported:** English (`LTR`), Urdu (`اردو` / `RTL`)

### Short Description (Max ~80–160 characters)
```text
Offline-first POS billing, Udhaar Khata, stock control & B2B mandi for shops.
```

### Full Store Description (Copy-Paste Ready)
```text
Karobar Manager is an offline-first Point of Sale (POS), Udhaar Khata, inventory, and B2B wholesale management application built for retail stores, kiryana shops, and wholesale distributors.

Key Features:
• Fast POS Terminal & Receipts: Sell in base units or cartons/packs with automatic unit conversion, tax and discount support, split Cash/Digital/Credit (Udhaar) checkout, sale returns, and shareable receipts.
• Digital Udhaar Khata: Track customer receivables and supplier payables with immutable payment ledgers and instant WhatsApp/shareable account statements.
• Inventory & Stock Control: Real-time stock alerts, pack-to-base calculators, supplier purchases, operating expenses, and Profit & Loss (P&L) reports over 7-day, 30-day, and all-time windows.
• B2B Wholesale Marketplace: Retailers can discover approved wholesalers by city and category, compare listings side by side, request quotes, and submit verified 1–5 star ratings. Wholesalers can manage enquiries, quotes, and business visibility.
• Customer Insights & Loyalty: Segment top customers into Platinum, Gold, Silver, and Bronze tiers based on real purchase and repayment history.
• AI Business Advisor: Ask business, stock, and cash-flow questions or attach a shelf/receipt photo using Android's privacy-safe Photo Picker to get grounded insights in PKR.
• English & Urdu (RTL) Support: Switch cleanly between English and Urdu (Noto Nastaliq Urdu RTL layout) plus Light and Dark themes.
• Offline-First Sync & Backup: Record sales and ledger entries even without internet access; pending changes automatically synchronize to secure cloud storage when back online.

Technical Highlights:
• Built with integer paisa precision so billing and Khata totals stay exact.
• Zero broad storage permissions required—uses the system Android Photo Picker for optional product and receipt photos.
• Supports phones and tablets/foldables with adaptive navigation and split-pane POS layouts.
```

---

## 2. Visual Assets Prepared in Repository

| Asset | Purpose | Path in Repository | Readiness |
|---|---|---|---|
| **High-Res App Icon Mark** | Uptodown 512×512 / 256×256 PNG/JPG source | `app/src/main/res/drawable/karobar_icon_fg_1797071266552.jpg` (`393 KB`) & `app/src/main/res/mipmap-xxxhdpi/ic_launcher.png` | **READY** (Export clean PNG copy if console requests exact 512×512 PNG) |
| **Feature Graphic / Promo** | Optional console banner | — | Owner may crop/compose from app branding |
| **Live Device Screenshots** | Required 3–8 real screenshots in Uptodown Console | **NOT CAPTURED** (Headless container has no attached device/emulator) | **OWNER ACTION REQUIRED** (Capture on phone after APK install) |

### Recommended 8–11 Real Screenshots to Capture on Physical Device
1. `01_auth_screen.png` — Google Sign-In brand card.
2. `02_retailer_dashboard.png` — KPI cards + 7-day sales bar chart.
3. `03_pos_terminal_cart.png` — Catalog + cart with base/pack units & split checkout.
4. `04_thermal_receipt.png` — Completed thermal receipt preview modal.
5. `05_products_inventory.png` — Inventory list with stock converter / low-stock badges.
6. `06_udhaar_khata.png` — Customer & supplier balances + ledger history.
7. `07_purchases_pnl.png` — Revenue, COGS, Gross & Net Profit breakdown.
8. `08_discover_wholesalers.png` — Wholesale directory & comparison modal.
9. `09_ai_advisor.png` — Grounded AI Business Advisor response.
10. `10_urdu_rtl_mode.png` — Urdu RTL layout & dark mode showcase.
11. `11_wholesaler_dashboard.png` — Wholesaler enquiries & quote response view.

---

## 3. Uptodown Compliance & Owner Console Fields Required

Per Uptodown Developer guidelines (`support.uptodown.com`):
- **Artifact Upload:** Upload **only** `app/build/outputs/apk/release/app-release.apk` signed with your permanent private release upload key (`my-upload-key.jks`), **never** `app-debug.apk`.
- **Ownership & Security Review:** Uptodown runs VirusTotal + manual editorial review on uploaded APKs; `isMinifyEnabled = true`, `isShrinkResources = true`, `usesCleartextTraffic="false"`, zero `READ_EXTERNAL_STORAGE`/`READ_MEDIA_IMAGES`, and clean `lintVitalRelease` help ensure smooth approval.
- **Required Owner Fields in Uptodown Console (Not Auto-Generated):**
  - Legal Developer / Company Name
  - Public Support Email (e.g., `mypvtworkspace@gmail.com` or dedicated support mailbox)
  - Hosted **Privacy Policy URL** (disclosing Google Sign-In email/UID, Firebase Cloud Firestore business records, and Firebase AI prompt processing when AI Advisor is invoked)
