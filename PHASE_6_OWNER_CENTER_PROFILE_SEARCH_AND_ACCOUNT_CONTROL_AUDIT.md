# PHASE 6 — OWNER CONTROL CENTER PROFILE SEARCH & ACCOUNT CONTROL AUDIT

**Application:** Karobar Manager  
**Scope:** Unified KMR/KMW profile search, multi-filter inspection, verification review, granular `FeatureKey` toggles with expiry, Wholesaler manual monthly fee ledger, suspension/restoration, ticket resolution, and platform verification/support configuration.

---

## 1. Architecture & Navigation Compatibility
- `OwnerControlCenterScreen.kt` preserves existing tab indices `0..9` (`owner_tab_0`..`owner_tab_9`) for backward compatibility with existing suites and appends **Tab 10 (`"Profiles & Search"`, `owner_tab_10`)** backed by `/app/src/main/java/com/example/ui/owner/OwnerProfileDirectoryTab.kt`.
- **Overview (`owner_tab_0`)** shows live `Pending Verifications` count and a direct `"Open KMR / KMW Profile Directory"` CTA (`overview_open_profile_directory`).
- **Businesses (`owner_tab_1`)** displays each business's `ProfileIdBadgeChip` and an `"Inspect"` action (`inspect_business_{id}`) that loads the full `OwnerProfileSearchResult` bundle and jumps directly to Tab 10.

## 2. Unified Search & Adaptive Two-Pane Inspector
- **Search Inputs & Normalization:** `OwnerViewModel.searchProfiles(query, typeFilter, statusFilter)` searches across `profileId` (`KMR-` / `KMW-`), Firebase Auth `ownerUid`, `businessId`, business name, owner name, owner email, and phone using `ProfileIdFormat.normalizeSearchQuery`.
- **Type Filters:** `ALL`, `RETAILER`, `WHOLESALER` (`owner_filter_type_*`).
- **Status Filters:** `ALL`, `PENDING`, `VERIFIED`, `SUSPENDED`, `EXPIRED_FEE` (`owner_filter_status_*`).
- **Responsive Phone & Tablet Layout:** `BoxWithConstraints` renders a side-by-side list + inspector split pane on `maxWidth >= 840.dp` tablets and a list + full-width dismissible `Dialog` inspector on phones.

## 3. Inspector Administrative Capabilities (`OwnerProfileInspectorPane`)
1. **Identity Header:** Copyable `KMR-`/`KMW-` badge, copyable Firebase Auth UID, email, phone, creation timestamp, and latest `VerificationApplicationItem` notes/evidence indicator.
2. **Verification Review:** Reason field, `"Unlock all standard features on VERIFIED approval"` toggle, and `Verify` (`VERIFIED`), `Changes` (`CHANGES_REQUESTED`), and `Reject` (`REJECTED`) actions calling `OwnerViewModel.reviewVerification(...)`.
3. **Granular Feature Gates:** Switches for all 8 `FeatureKey` entries (`pos_billing`, `inventory`, `ledger`, `customer_insights`, `wholesaler_marketplace`, `wholesaler_quotes`, `ai_business_advisor`, `sponsorship_ads`) with optional expiry duration (`No Expiry`, `7 Days`, `30 Days`) and audit note.
4. **Wholesaler Governance & Manual Monthly Fee Ledger:** Approve wholesaler status, record manual fee payment (`CASH`, `JAZZCASH`, `BANK`, `30d`/`90d`/`365d`) into immutable `wholesalerPayments` + `wholesalerApprovals`, and display recorded payment/approval history.
5. **Account Suspension/Restoration & Direct Messaging:** Mandatory audit reason enforced before suspending/restoring accounts; direct persistent `OwnerMessage` composer addressed to `biz.ownerUid`.

## 4. Support Tickets & Platform Config Enhancements
- **Tickets Tab (`owner_tab_5`):** Added status `FilterChip`s (`ALL`, `OPEN`, `REPLIED`, `RESOLVED`), ticket `profileId` + `accountType` + `featureKey` metadata chips, and `"Mark Resolved"` action (`resolve_ticket_{id}`).
- **Config Tab (`owner_tab_7` in `OwnerGovernancePanels.kt`):** Added toggles for `retailerRequireVerification` and `wholesalerRequireVerification` and editable fields for `ownerSupportPhone`, `ownerSupportWhatsApp`, and `ownerSupportEmail`.

## 5. Verification Evidence
- `Phase6KmrKmwIntegrationTest`:
  - Verified `OwnerViewModel.searchProfiles("kmr9987")` resolves `KMR-09987`, `reviewVerification` flips `VERIFIED` and unlocks `MainSessionViewModel` features, `recordWholesalerFeePayment` writes `KMW-09987` payment receipt, and `resolveTicketStatus` updates ticket state.
  - Verified `OwnerControlCenterScreen` Tab 10 UI test (`owner_tab_10` -> search `"KMW-09987"` -> `owner_inspect_profile_b_wh_1`) passes cleanly.
- `AdaptiveTabletRobolectricTest` (2/2 PASS) & `RoomAndUiIntegrationRobolectricTest` (8/8 PASS) & `Phase6EndToEndAuditTest` (5/5 PASS): confirmed existing owner tabs and overview KPIs remain intact.
