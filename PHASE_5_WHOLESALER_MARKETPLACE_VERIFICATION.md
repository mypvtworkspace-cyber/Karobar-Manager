# PHASE 5 WHOLESALER MARKETPLACE VERIFICATION
**Components Audited:** `WholesalerMarketplaceScreens.kt` (`DiscoverWholesalersScreen`, `BestWholesalersScreen`), `WholesalerDashboardScreen.kt`, `WholesalerRankingPolicy`, `RoleAndEntitlementPolicy`, `BusinessFirestoreRepository`, `MarketplaceAndOwnerRepository`, `firestore.rules`, `functions/index.js`.

---

## 1. Wholesaler Onboarding, Approval & Profile Sync

- **Wholesaler Registration (`BusinessFirestoreRepository.createBusiness`):**
  - Creates `businesses/{id}` with `status = PENDING_APPROVAL` and `publicWholesalers/{id}` with `approvalStatus = PENDING_APPROVAL`, `ratingAvg = 0`, `ratingCount = 0`, `ratingSum = 0`, `sponsoredUntilEpochMs = 0`.
  - Pending wholesalers do **not** appear in public Retailer queries (`filterApprovedDirectory` & `rankBestWholesalers` strictly require `approvalStatus == APPROVED`; `firestore.rules` L688–691 restricts pending profiles to the wholesaler owner and Owner Admin).
  - Offline wholesaler creation queues `BUSINESS` into `pending_sync_ops` with JSON `catalogSummary` and `moqText` preserved for cloud recovery.
- **Directory Profile Propagation (`BusinessFirestoreRepository.updateBusinessSettings`):**
  - Updated in recovery so when a Wholesaler changes `name`, `city`, or `category` in Settings online, `businesses/{id}` and `publicWholesalers/{id}` update atomically in one Firestore write batch (and offline fallback handles `publicWholesalers/{id}` via `OperationsSyncRepository`).

---

## 2. Best Wholesalers Ranking & Rating Integrity

- **Deterministic Ranking (`WholesalerRankingPolicy.rankBestWholesalers`):**
  - Sorts approved listings by:
    1. Active sponsorship status (`sponsoredUntilEpochMs > nowMs`)
    2. Highest `ratingAvg`
    3. Highest `ratingCount`
    4. Alphabetical `name` (`Locale.ROOT`)
- **O(1) Rating Aggregation & Anti-Tampering:**
  - Users cannot rate their own business (`RoleAndEntitlementPolicy.canRateWholesaler` + `firestore.rules` L736 `ownerUid != reviewerUid`).
  - Only `APPROVED` wholesalers can be rated (`firestore.rules` L737).
  - Rating updates require atomic `ratings/{reviewerUid}` presence and O(1) incremental `ratingSum` / `ratingCount` / `ratingAvg` updates (`Emulator Test 4` **PASS** and `functions/index.test.js` Test 4 **PASS**).

---

## 3. Enquiries, Quotes & Cross-User Notifications

- **Enquiry Creation & Quoting (`MarketplaceAndOwnerRepository.submitEnquiry`, `respondToEnquiry`):**
  - Retailers submit `OPEN` enquiries to `enquiries/{id}` and receive quotes from wholesalers (`status -> QUOTED`, `quoteSummary`, `quoteAmountPaisa`).
  - Cross-user `ENQUIRY` and `ENQUIRY_QUOTE` notifications write to `notificationEvents/{id}` with `senderUid == request.auth.uid` and `sourceId == enquiryId`, verified against the parent `enquiries/{sourceId}` participants in `firestore.rules` L798–814 (`Emulator Test 7` **PASS**).
- **Role-Targeted Marketplace Ad Delivery:**
  - `DiscoverWholesalersScreen` renders eligible `DISCOVER_WHOLESALERS` ads and `BestWholesalersScreen` renders eligible `BEST_WHOLESALERS` ads, enforcing daily frequency caps (`DataStore`) and `Locale.US` numeric formatting for ratings.
