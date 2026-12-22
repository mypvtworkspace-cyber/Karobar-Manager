# PHASE 6A — REPOSITORY DISCOVERY & ROOT CAUSE AUDIT

**Application:** Karobar Manager (`com.aistudio.karobarmanager.km749x`)  
**Target Firebase Project:** `gen-lang-client-0970634676` (Project Number `252144630386`)  
**Named Firestore Database:** `ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`  
**Audit Date:** 2026-12-17  

---

## 1. Repository & Stack Inventory (Verified Pre-Edit)

| Component | Path / Configuration | Verified Status |
|---|---|---|
| Android Application Module | `/app/build.gradle.kts`, `namespace = "com.example"`, `applicationId = "com.aistudio.karobarmanager.km749x"`, `minSdk = 24`, `targetSdk = 36`, `compileSdk = 36`, `versionCode = 1`, `versionName = "1.0"` | `PASS` |
| Version Catalog | `/gradle/libs.versions.toml` (Kotlin 2.2.10, AGP 9.0.1, Room 2.8.4, Navigation 2.8.9, Credential Manager 1.5.0, Coil 2.7.0, Firebase BoM 34.4.0) | `PASS` |
| Firebase Client Config | `/app/google-services.json`, `R.string.firestore_database_id` -> `ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b` | `PASS` |
| Domain Layer | `DomainModels.kt` (844 lines), `Repositories.kt` (374 lines), `BusinessRules.kt` (596 lines) | `PASS` |
| Local Room Database | `KarobarDatabase.kt` (v3, `MIGRATION_1_2`, `MIGRATION_2_3`), `KarobarEntities.kt` (22 entities), `KarobarDao.kt` (543 lines) | `PASS` |
| Offline Sync & Prefs | `OperationsSyncRepository.kt` (1579 lines), `KarobarSyncWorker.kt` (89 lines), `PreferencesDataStore.kt` (96 lines) | `PASS` |
| Firestore & Governance Repos | `BusinessFirestoreRepository.kt` (964 lines), `MarketplaceAndOwnerRepository.kt` (2165 lines), `FirestoreModels.kt` (901 lines) | `PASS` |
| Cloud Security & Functions | `firestore.rules` (973 lines), `firestore.indexes.json` (151 lines), `functions/index.js` (463 lines) | `PASS` |
| Pre-Edit Automated Suites | `node --test functions/index.test.js` (4/4), `firestore.test.js` (10/10), `./gradlew :app:testDebugUnitTest` (pass) | `PASS` |
| Remote Firebase CLI Auth | `firebase projects:list --non-interactive` in headless container (no interactive Google OAuth token) | `BLOCKED` |

---

## 2. Exact Root-Cause Defects Identified (Pre-Fix)

### D-01 — Single-Admin Hardcoding & Missing Explicit Active Status Enforcement
- **Files:** `firestore.rules` (L31–42, L100–104, L492–500), `BusinessFirestoreRepository.kt` (L70, L84–88, L139–178, L559–615).
- **Root Cause:** Only `mypvtworkspace@gmail.com` is listed in `isBootstrappedAdmin()` and `BOOTSTRAP_OWNER_EMAIL`. `zk0967518@gmail.com` is omitted and receives `PERMISSION_DENIED` unless pre-provisioned in `/admins/{uid}`. Furthermore, `admins/{uid}` documents have no enforced `status` (`ACTIVE` vs `REVOKED`/`SUSPENDED`) check in `isAdmin()` or client observation, and `request.auth.token.admin == true` custom-claim support is absent.
- **Note on Supplied Admin Email Input:** User-supplied email-login text `"mypvtworkspace@gmail,com"` contains a comma typo (`,com` vs `.com`). Because production authentication strictly uses Google Sign-In via Jetpack `CredentialManager` (`GoogleSignInHelper.kt`) with no password-based login in `app/src/main/`, both `mypvtworkspace@gmail.com` and `zk0967518@gmail.com` authenticate via Google OAuth ID tokens with zero hardcoded passwords.

### D-02 — Double-Counted Wholesaler Ratings & Non-Transactional Race Condition
- **Files:** `MarketplaceAndOwnerRepository.kt` (L312–353), `functions/index.js` (L249–282, L404–413).
- **Root Cause:** Client `submitWholesalerReview` executes a non-transactional `.get()` followed by `batch.update(publicWholesalers/{id})` AND writes `ratings/{uid}`. When Cloud Function `onWholesalerRatingWriteAggregate` triggers on `ratings/{uid}`, it increments `ratingCount`/`ratingSum` a **second time** (2x rating corruption). Non-transactional `.get()` also allows concurrent lost updates.
- **Remediation:** Move client review aggregation into `db.runTransaction` with a deterministic `ratingMutationId` stored on both the rating document and `publicWholesalers` (`lastRatingMutationId`), and make `handleWholesalerRatingWriteAggregate` idempotent when `cur.lastRatingMutationId === afterRating.ratingMutationId`.

### D-03 — Ad Impression Recomposition Inflation & Missing Deduplicated Event Ledger
- **Files:** `AdDeliveryComponents.kt` (L103–105), `MarketplaceAndOwnerRepository.kt` (L712–746), `firestore.rules` (L873–882), `functions/index.js`.
- **Root Cause:** `LaunchedEffect(campaign.campaignId)` fires `onImpression` on every composition entry/re-entry across navigation tabs without session cooldown, and client `recordAdImpression`/`recordAdClick` directly call unconditional `FieldValue.increment(1L)`.
- **Remediation:** Enforce per-session cooldown + DataStore frequency guard in client UI/ViewModel, plus a per-user/per-day deduplicated `adCampaigns/{campaignId}/events/{uid}_{IMPRESSION|CLICK}_{dayKey}` ledger rule in `firestore.rules` and `handleAdEventAggregate` in Cloud Functions.

### D-04 — Owner Control Center Data Loss, Action Double-Tap Races & Missing Config Rollback
- **Files:** `OwnerControlCenterScreen.kt` (L371–410), `OwnerGovernancePanels.kt` (L59–189), `OwnerViewModel.kt` (L85–145, L203–393), `MarketplaceAndOwnerRepository.kt` (L1468–1545).
- **Root Cause:**
  1. Banner and Owner Inbox forms clear `title`/`msg` and `inboxTitle`/`inboxBody` synchronously on button click *before* Firestore write completes; any network/permission error discards unsaved text.
  2. Owner ViewModel mutations do not guard against concurrent duplicate taps (`isBusy` is emitted for UI but not enforced in mutation entrypoints).
  3. Overview KPIs show `0` for `activeAds`, `pendingPayments`, and `pendingSponsors` on startup because `loadSponsorsTrigger` and `loadAdsTrigger` are deferred until visiting secondary tabs (unlike Tickets tab 5 & Audit tab 6).
  4. `updatePlatformSettings` uses a non-transactional `.get()` + batch without storing rollback snapshots.
- **Remediation:** Clear inputs only inside `onSuccess` callbacks, enforce in-flight action guard in `OwnerViewModel`, keep Overview sponsor/ad counts live (while keeping Tab 5 Tickets and Tab 6 Audit deferred per `Phase3PerformanceBenchmarkTest`), and add transactional `platformConfigHistory/v{N}` snapshots + `rollbackPlatformSettings` UI/repository support.

### D-05 — Swallowed Stream Errors Wiping Already-Loaded Owner Lists
- **Files:** `MarketplaceAndOwnerRepository.kt` (L897–902, L911–916, L925–930, L939–944, L953–958, L1036–1041).
- **Root Cause:** `.catch { recordOwnerStreamError(...); emit(emptyList()) }` replaces live UI data with empty lists on transient network errors instead of retaining the last known emission.

### D-06 — Policy Terminology Mismatch ("NO SUBSCRIPTIONS") & Incomplete Urdu Pending Guidance
- **Files:** `WholesalerDashboardScreen.kt` (L172–177), `OwnerControlCenterScreen.kt` (L265, L279), `SupportAndBackupScreens.kt` (L111), `OwnerGovernancePanels.kt` (L112), `KarobarStrings.kt` (L47, L77).
- **Root Cause:** UI copy uses `"Subscription"` / `"30d Sub"` / `"Plans / Sub"` where policy mandates explicit manual monthly access fee verification under Owner Control Center governance (no auto-renewing subscriptions). `wholesalerPendingUrdu` should also explicitly guide pending wholesalers in clear Urdu about manual Owner review & optional Monthly Access Fee for Retailer Discovery / Best Wholesalers.

### D-07 — Advertiser Self-Service Gaps & Broken Remote Media Fallback
- **Files:** `SupportAndBackupScreens.kt` (L303–326), `AdDeliveryComponents.kt` (L137–145, L183–189), `firestore.rules` (L854–882).
- **Root Cause:** Advertisers cannot edit `PENDING_OWNER_REVIEW`/`CHANGES_REQUESTED` campaigns or `Pause`/`Resume`/`Stop` active campaigns from their dashboard, and `AsyncImage` banners have no error placeholder when remote CDN images fail to load offline/on bad URLs.

### D-08 — Release App Check String Resource Gap
- **File:** `AppCheckInit.kt` (L44–57), `app/src/main/res/values/strings.xml`.
- **Root Cause:** Release App Check resolves `R.string.recaptcha_site_key` dynamically; since no site key is configured in release resources, release builds log an error and skip provider installation unless `recaptcha_site_key` is injected at build time.
