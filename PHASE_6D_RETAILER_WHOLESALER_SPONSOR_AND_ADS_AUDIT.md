# KAROBAR MANAGER — PHASE 6D: RETAILER, WHOLESALER, SPONSOR & ADS PORTAL AUDIT

**Policy Alignment:** Manual Access Fee Verification Only — **NO SUBSCRIPTIONS / NO AUTO-RENEWAL BILLING**.

---

## 1. Wholesaler & Discovery Policy Copy Alignment

| File | Update Applied | Status |
|---|---|---|
| `OwnerControlCenterScreen.kt` | Replaced `"Sub:"` and `"30d Sub"` labels with `"Access Fee:"` and `"30d Access Fee"`; updated audit reason copy to manual access fee activation | **PASS** |
| `OwnerGovernancePanels.kt` | Updated configuration field label to `"Wholesaler Monthly Access Fee (PKR — Manual Owner Approval)"` | **PASS** |
| `WholesalerDashboardScreen.kt` | Updated `"Subscription & Visibility"` card to `"Visibility & Manual Access Fee"` with `"Access Fee Status: ... (Manual Owner Approval)"` and added `testTag("wholesaler_contact_owner_button")` | **PASS** |
| `SupportAndBackupScreens.kt` | Renamed Tab 2 from `"Plans / Sub"` to `"Access Fee"`, chip label to `ACCESS_FEE`, and fee card copy to `"30-Day Manual Access / Promo Fee (No Auto-Renewal)"` | **PASS** |
| `KarobarStrings.kt` | Updated `wholesalerPendingUrdu` in both `EnglishStrings` and `UrduStrings` to state in Urdu that optional visibility/promotion access fees are verified manually by Owner without auto-billing | **PASS** |

---

## 2. Advertiser Self-Service & Delivery Hardening

- **Advertiser Creative Editing (`MarketplaceAndOwnerRepository.kt`, `MarketplaceViewModel.kt`, `SupportAndBackupScreens.kt`):**
  - Added `editAdCampaign` allowing advertisers to revise creative copy, headline, destination URL, and media URL when `status` is `PENDING_OWNER_REVIEW` or `CHANGES_REQUESTED`, resetting approval status back for Owner review (`firestore.rules` Test 12 **PASS**).
- **Pause / Resume / Stop Self-Service:**
  - Added `updateOwnAdCampaignStatus` UI buttons (`edit_ad_*`, `pause_ad_*`, `resume_ad_*`, `stop_ad_*`) scoped to approved, cash-confirmed campaigns, verified in UI test (`Phase6EndToEndAuditTest`) and security rules (`firestore.test.js` Test 12).
- **Ad Impression Deduplication & Daily Frequency Cap (`BusinessRules.kt`, `MarketplaceViewModel.kt`, `MarketplaceAndOwnerRepository.kt`):**
  - Added thread-safe `AdSessionCooldownGuard` (`60_000 ms` per-campaign session cooldown) preventing Jetpack Compose recomposition spam.
  - Populated UTC `yyyy-MM-dd` date keys for local daily frequency caps via `PreferencesRepository.recordAdImpressionForToday`.
  - Transactional server-side deduplication via `/adCampaigns/{campaignId}/events/{uid}_{IMPRESSION|CLICK}_{dayKey}`.
- **Offline / Broken Media Fallback (`AdDeliveryComponents.kt`):**
  - Added `onError` error handlers on Coil `AsyncImage` in both `AdFormat.BANNER` and `AdFormat.VIDEO` so failed image loads fall back cleanly to the branded emerald/gold gradient creative rather than rendering blank boxes.
- **Transactional O(1) Wholesaler Reviews (`MarketplaceAndOwnerRepository.kt`):**
  - Replaced non-atomic rating writes with `db.runTransaction` writing deterministic `ratingMutationId` / `lastRatingMutationId` aligned with Cloud Functions idempotency.
- **ViewModel Concurrency (`MarketplaceViewModel.kt`):**
  - Added `launchBusy` (`try/finally`) across review, enquiry, promo, sponsor, campaign, edit, pause/resume/stop, and ticket mutations.
