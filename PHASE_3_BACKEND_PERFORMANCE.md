# PHASE 3 — BACKEND & DATABASE PERFORMANCE ENGINEERING

**Project:** Karobar Manager (`com.aistudio.karobarmanager.km749x`)
**Backend:** Cloud Firestore (`ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`) + Room SQLite (`karobar_manager.db`)

---

## 1. Firestore Query & Read Optimization Summary

| Collection / Query | Before Optimization | After Optimization | Security & Isolation Impact |
|---|---|---|---|
| `users/{uid}/{products,customers,suppliers,sales,purchases,ledgerEntries,inventoryMovements,expenses}` in cloud pull | 8 sequential `.get().await()` calls reading unbounded user subcollections without `businessId` predicate | 8 parallel `async(Dispatchers.IO)` `.whereEqualTo("businessId", businessId).limit(500)` queries under `withTimeout(15_000L)` | Prevents multi-business over-fetching, bounds per-sync read payload to 500 docs/collection, and preserves `isOwner(userId)` rule compliance. |
| `businesses` (Owner Control Center) | Unbounded full-collection listener `db.collection("businesses").snapshots()` | `.limit(200).snapshots()` | Prevents unbounded memory/bandwidth growth as platform merchant count scales; requires `isAdmin()`. |
| `publicWholesalers` (Owner Control Center) | Eager unbounded listener on Owner launch | Deferred to Tab 1 (`ensureTabLoaded(1)`) + `.limit(200).snapshots()` | Eliminates 200-doc listener overhead on Owner Overview startup. |
| `promotions` (Owner Control Center) | Unbounded listener | `.limit(200).snapshots()` | Caps admin promotion verification feed. |
| `announcements` (Owner Control Center) | Unbounded listener | `.limit(50).snapshots()` | Keeps announcement management lightweight (3-day active window). |
| `supportTickets` (Owner Control Center) | Eager unbounded listener on Owner launch | Deferred to Tab 5 (`ensureTabLoaded(5)`) + `.limit(200).snapshots()` | Eliminates up to 200 ticket reads unless owner opens Tickets tab. |
| `ownerAuditLogs` (Owner Control Center) | Eager unbounded listener on Owner launch | Deferred to Tab 6 (`ensureTabLoaded(6)`) + `.limit(100).snapshots()` | Eliminates unbounded append-only audit log download unless owner opens Audit tab. |

---

## 2. Batching, Atomicity & Write Throughput

- **Owner Governance Actions (`MarketplaceAndOwnerRepository.kt`):**
  Every owner write (`updateBusinessApprovalOrStatus`, `setFeatureEntitlement`, `verifyPromotionRequest`, `updateWholesalerSubscription`, `publishAnnouncement`, `withdrawAnnouncement`, `replyToTicket`) batches domain document updates + mandatory `ownerAuditLogs` creation in a single `db.batch().commit().await()` (`1x RTT` atomic write instead of sequential multi-RPCs).
- **Wholesaler Rating Writes (`submitWholesalerReview`):**
  Batches reviewer doc (`publicWholesalers/{id}/ratings/{uid}`) + aggregate `ratingAvg` / `ratingCount` update in a single `WriteBatch`, satisfying `firestore.rules` `existsAfter(...)` anti-tamper validation in one round-trip.
- **Retailer/Wholesaler Operational Writes (`OperationsSyncRepository.kt`):**
  Room SQLite `@Transaction` commits locally first, then dispatches bounded background Firestore writes (`Semaphore(permits = 4)`) with exponential backoff + jitter on transient network failures and immediate exit on `PERM_FAIL:` (`PERMISSION_DENIED`, `UNAUTHENTICATED`, `INVALID_ARGUMENT`, `FAILED_PRECONDITION`) so bad ops do not waste network battery or quota.

---

## 3. Room SQLite Indexing & Query Performance (`KarobarEntities.kt`)

| Table | Indexes Defined | Purpose |
|---|---|---|
| `products`, `customers`, `suppliers` | `businessId`, `userId` | Fast active-business scoping |
| `sales`, `purchases` | `(businessId, createdAtEpochMs)`, **UNIQUE** `clientRequestId` | Chronological report filtering + O(1) idempotency enforcement |
| `sale_items`, `purchase_items` | `saleId` / `purchaseId`, `productId` | Fast receipt/return line-item lookup |
| `ledger_entries` | `(businessId, partyId, createdAtEpochMs)` | Customer/Supplier Khata statement lookup |
| `inventory_movements` | `(businessId, productId, createdAtEpochMs)` | Product audit trail lookup |
| `expenses` | `(businessId, createdAtEpochMs)` | Date-bounded P&L expense aggregation |
| `support_tickets` | `(userId, createdAtEpochMs)` | User ticket history |
| `pending_sync_ops` | `(businessId, status)` | Fast `PENDING_SYNC` / `FAILED` outbox drain |

**Measured Benchmark (`Phase3PerformanceBenchmarkTest`):**
- Bulk SQLite insert of **500 products + 200 customers + 500 sales** = **`603 ms`**.
- Full reactive Room read across those **1,200 rows + `FinancialAnalyticsEngine.buildDashboardSummary`** = **`278 ms`** (under 300ms for an entire 500-sale history).

---

## 4. Firestore Rules & Cloud Function Note

- **Backend Rules (`firestore.rules`):** Already deployed live via `DeployRules` RPC; all rules evaluated cleanly in emulator (`6/6 PASS`). Single-field equality queries (`whereEqualTo("businessId", ...)`, `whereEqualTo("ownerUid", ...)`, `whereEqualTo("status", "ACTIVE")`, `whereEqualTo("approvalStatus", "APPROVED")`) utilize Firestore's automatic single-field indexes without requiring custom `firestore.indexes.json` composite indexes.
- **Cloud Functions:** Not present in this project (`NOT IMPLEMENTED` — client-side `WriteBatch` + zero-trust `firestore.rules` handle validation and audit logging). If future scale requires cursor-based infinite pagination or server-side scheduled expiry sweeps beyond `.limit(200..500)`, Firebase Cloud Functions can be added without changing client repository interfaces.
