# PHASE 5 ADVERTISING AND SPONSORSHIP VERIFICATION
**Components Audited:** `AdvertiseWithUsScreen`, `OwnerAdsAndCashTab`, `OwnerSponsorsTab`, `AdDeliveryEngine`, `AdDestinationValidator`, `AdDeliveryComponents`, `MarketplaceAndOwnerRepository`, `PreferencesDataStore`, `firestore.rules`, `functions/index.js`.

---

## 1. Optional Sponsorship Lifecycle & Normalization

- **Onboarding Opt-In (`WelcomeOnboardingScreen.kt` + `AppShell.kt`):**
  - Optional sponsorship switch runs strictly sequentially **after** `createBusiness` succeeds (`onSuccess = { createdBiz -> ... }`), attaching the real persisted `businessId`.
  - Users can continue business operations seamlessly even if they never apply for sponsorship or if sponsor review is pending.
- **Full 14-State Enum + Rule Alignment:**
  - `SponsorLifecycleState` (`SPONSOR_INTEREST`, `SPONSOR_APPLICATION_SUBMITTED`, `PENDING_OWNER_REVIEW`, `CHANGES_REQUESTED`, `APPROVED`, `REJECTED`, `PAYMENT_PENDING`, `CASH_RECEIVED_CONFIRMED`, `CAMPAIGN_CONFIGURATION`, `SCHEDULED`, `ACTIVE`, `PAUSED`, `COMPLETED`, `EXPIRED`) + 3 legacy aliases (`UNDER_OWNER_REVIEW`, `APPROVED_AWAITING_CASH_PAYMENT`, `PAYMENT_CONFIRMED_MANUALLY`) all validated in `firestore.rules` L325–343 and `Phase5EndToEndWorkflowRobolectricTest` (**PASS**).
  - Non-admin self-approval of sponsor applications is blocked by Firestore rules (`Emulator Test 8` **PASS**).

---

## 2. Paid Ad Campaigns & Mandatory Cash-Before-Activation Guard

- **Zero Payment-Bypass Guarantee (Multi-Layer Enforcement):**
  1. **Domain / UI (`OwnerGovernancePanels.kt` & `MarketplaceAndOwnerRepository.kt`):**
     - Step 1: Owner approves ad (`approvalStatus = "APPROVED"` -> `APPROVED_PAYMENT_PENDING`).
     - Step 2: Owner manually verifies cash & writes an immutable receipt document in `adPayments/{paymentId}` (`CASH_CONFIRMED_READY`).
     - Step 3: Owner configures placement, start/end dates, daily operating hours (`Asia/Karachi` default), priority (`1..10`), and daily frequency cap (`1..100`), then sets `SCHEDULED` or `ACTIVE`.
  2. **Firestore Security Rules (`firestore.rules` L858–892):**
     - Campaigns **cannot** transition to `ACTIVE` or `SCHEDULED` unless `approvalStatus == 'APPROVED'`, `paymentConfirmed == true`, `paymentReceiptId.size() > 0`, and `expiresAtEpochMs > startAtEpochMs` (`Emulator Test 9` **PASS**).
     - `adPayments` records are strictly append-only (`allow update, delete: if false;`).
  3. **Cloud Functions Server Guard (`functions/index.js`):**
     - `onAdPaymentCreatedValidateCampaign` links receipts to campaigns cleanly; `onAdCampaignGuardWrite` reverts unauthorized activations (`functions/index.test.js` Test 3 **PASS**).

---

## 3. Ad Delivery Engine, Formats, Scheduling & Safety

- **Supported Formats & Placements:**
  - Formats: `BANNER`, `VIDEO`, `PROMO_CARD` (controlled by `PlatformSettings.allowedAdFormats`).
  - Placements: `RETAILER_DASHBOARD_BANNER`, `DISCOVER_WHOLESALERS`, `BEST_WHOLESALERS` (controlled by `adsEnabled` + per-placement toggles).
- **Video Playback & Deep Link Safety (`AdDeliveryComponents.kt`):**
  - `VIDEO` creatives open an in-app `Dialog` hosting Android `VideoView` + `MediaController` + `OnErrorListener` fallback rather than relying on fragile external viewers.
  - External HTTPS URLs (`VIEW_WEBSITE` / `WHATSAPP` / `CALL`) and internal routes (`karobar://discover_wholesalers`, `karobar://best_wholesalers`, `karobar://advertise`, `karobar://sponsor`, `karobar://contact_owner`) validate strictly via `AdDestinationValidator` (`https://` or whitelisted `karobar://` only; `http://` and `javascript:` rejected) and launch wrapped in `runCatching` with user Toast fallback on `ActivityNotFoundException`.
- **Daily Frequency Cap & Timezone Scheduling:**
  - `PreferencesDataStore` tracks per-day impression counts keyed by `Asia/Karachi` calendar date (`dailyAdImpressions`) and passes them through `MarketplaceViewModel` into `AdDeliveryEngine.selectEligibleAds`.
  - Verified by `Phase5EndToEndWorkflowRobolectricTest` (Cash guard, PKT operating hours, frequency cap `2`, global toggle kill-switch, and Compose `AdCampaignCard` click/impression tracking — **PASS**) and `Phase5ScalabilityBenchmarkTest` (`5,000` campaign evaluation in `50ms` — **PASS**).
