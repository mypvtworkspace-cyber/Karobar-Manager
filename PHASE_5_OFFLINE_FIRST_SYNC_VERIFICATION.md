# PHASE 5 OFFLINE-FIRST SYNC VERIFICATION
**Components Audited:** `OperationsSyncRepository.kt`, `BusinessFirestoreRepository.kt`, `MarketplaceAndOwnerRepository.kt`, `KarobarDao.kt`, `KarobarDatabase.kt`, `KarobarSyncWorker.kt`.

---

## 1. Local-First Mutation Guarantees

All primary business workflows commit immediately to Room SQLite **before** attempting cloud synchronization:

1. **POS Sales & Returns (`OperationsSyncRepository.commitSale`, `returnSale`):**
   - Validated locally via `PosTransactionValidator` (positive quantities, payment split matching total, negative stock gate, customer required on Udhaar/Karz).
   - Committed atomically via `KarobarDao.commitSaleAtomically` using `clientRequestId` idempotency.
   - Sync ops queued for `SALE`, `PRODUCT`, `MOVEMENT`, optional `CUSTOMER`, and `LEDGER`.
2. **Inventory & Stock Adjustments (`saveProduct`, `deleteProduct`, `adjustStock`):**
   - Stock mutations generate `InventoryMovementEntity` audit records; deletes set soft tombstones (`isDeleted = 1`, `deletedAtEpochMs`) without breaking past invoice history.
3. **Udhaar Khata & Supplier Payables (`saveCustomer`, `recordCustomerPayment`, `saveSupplier`, `recordSupplierPayment`):**
   - Immediate balance update + append-only `LedgerEntryEntity` + queued `CUSTOMER`/`SUPPLIER`/`LEDGER` sync ops.
4. **Purchases, Expenses & Support Tickets (`commitPurchase`, `returnPurchase`, `recordExpense`, `submitSupportTicket`):**
   - Work offline cleanly and enqueue outbox operations for WorkManager / foreground flush.
5. **User Profile, Business Creation & Broadcast Read Receipts:**
   - Offline fallbacks enqueue `USER_PROFILE`, `BUSINESS` (preserving wholesaler `catalogSummary` and `moqText` in `payloadJson`), and `MESSAGE_RECEIPT` operations, executed by both `executeSyncPendingAndPullFromCloud` and `flushUserLevelOutbox`.

---

## 2. Bounded Sync Engine, Deduplication & Retry Recovery

- **In-Flight Deduplication (`syncPendingAndPullFromCloud`):**
  - Uses `Mutex` + `ConcurrentHashMap<String, Deferred<Result<Int>>>` keyed by `userId:businessId`.
  - Verified by `Phase3PerformanceBenchmarkTest` (`BENCHMARK_DEDUP: callers=5 executions=1 dedup_hits=4`) (**PASS**).
- **Configurable Batch Limits:**
  - Reads `syncBatchLimit` from `PlatformConfigEntity.configJson` (clamped `5..250`, default `50`) and periodic WorkManager interval `offlineSyncIntervalMinutes` (`>=15m` per WorkManager minimum constraint).
- **Bounded Concurrency & Exponential Backoff:**
  - Push uses `Semaphore(permits = 4)` with `syncSingleOpWithBackoff` (up to 3 attempts with `250ms * 2^attempt + jitter` backoff on transient failures).
  - Permanent Firestore errors (`PERMISSION_DENIED`, `INVALID_ARGUMENT`, `FAILED_PRECONDITION`, `UNAUTHENTICATED`) immediately classify the op as `PERMANENT_FAILURE` so retries don't loop endlessly.
- **Poison-Pill Non-Starvation (`getActionableSyncOpsForBusiness`):**
  - Excludes `SYNCED`, `PERMANENT_FAILURE`, and `CONFLICT` rows from automatic batch selection so healthy sales/purchases/expenses always drain cleanly.
  - Verified by `Phase5EndToEndWorkflowRobolectricTest` (**PASS**) and `Phase5ScalabilityBenchmarkTest` (`500` healthy ops drained across `12` batches of `50` with `62` simulated transient retries while `50` `PERMANENT_FAILURE` poison rows remained isolated) (**PASS**).

---

## 3. Parallel Cloud Pull & Conflict Detection

- **Parallel Collection Pull:** `executeSyncPendingAndPullFromCloud` fetches `products`, `customers`, `suppliers`, `sales`, `purchases`, `ledgerEntries`, `inventoryMovements`, and `expenses` concurrently under a 15s `withTimeout` (`BENCHMARK_PARALLEL: sequential=489ms bounded_parallel(4)=126ms` **PASS**).
- **Conflict Resolution (`SyncConflictResolver`):**
  - Editable entities (`PRODUCT`, `CUSTOMER`, `SUPPLIER`) compare `localUpdatedAtMs` vs `remoteUpdatedAtMs` when `local.syncStatus != SYNCED`, writing explicit `CONFLICT` review entries when remote is newer instead of silently overwriting unpushed edits.
  - Append-only financial collections (`sales`, `purchases`, `ledgerEntries`, `inventoryMovements`, `expenses`) merge deterministically without balance drift.

---

## 4. Verification Verdict

| Offline-First Sync Capability | Verification Source | Verdict |
|---|---|---|
| Atomic POS / Purchase / Khata Room persistence + idempotency | `DomainAndFinancialUnitTest` (`8/8 PASS`), `RoomAndUiIntegrationRobolectricTest` (`8/8 PASS`) | **PASS** |
| Concurrent deduplication & bounded parallel pull | `Phase3PerformanceBenchmarkTest` (`6/6 PASS`) | **PASS** |
| Poison-pill isolation, conflict resolution, soft-delete tombstones, 500-op drain w/ retries | `Phase5EndToEndWorkflowRobolectricTest` (`11/11 PASS`), `Phase5ScalabilityBenchmarkTest` (`4/4 PASS`) | **PASS** |
| Real device WorkManager execution across airplane-mode toggle | No physical/emulator runtime in build container | **NOT RUN (Requires Physical Device)** |
