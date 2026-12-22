# PHASE 5 DATABASE AND DATA INTEGRITY AUDIT
**Scope:** Local Room SQLite (`KarobarDatabase` v3), Offline Sync Outbox (`pending_sync_ops`), Conflict Resolution (`SyncConflictResolver`), Firestore Collections & Composite Indexes (`firestore.indexes.json`), and Server Security Rules (`firestore.rules`).

---

## 1. Room Database Schema & Migration Integrity (`KarobarDatabase.kt`)

- **Database Version:** `3` (`exportSchema = false`).
- **Migrations Registered in `AppContainer.kt`:** `MIGRATION_1_2` and `MIGRATION_2_3` (`fallbackToDestructiveMigration` is **NOT** enabled — user financial history cannot be wiped on upgrade).
- **v1 -> v2 (`MIGRATION_1_2`):**
  - Adds soft-delete tombstones (`isDeleted`, `deletedAtEpochMs`) to `products`, `customers`, and `suppliers`.
  - Adds `payloadJson` and `lastAttemptAtEpochMs` to `pending_sync_ops`.
  - Creates tables: `user_profiles`, `businesses`, `platform_config`, `announcements`, `owner_messages`, `notification_events`, `sponsor_applications`, `ad_campaigns`, `ad_payments`.
- **v2 -> v3 (`MIGRATION_2_3`):**
  - Creates `message_receipts` (`id`, `userId`, `messageId`, `readStatus`, `readAtEpochMs`, `syncStatus`) with unique composite index `(userId, messageId)` so broadcast messages retain isolated per-user read state across account switches and app restarts.
- **Verification (`Phase5EndToEndWorkflowRobolectricTest`):**
  - Authentic v1 SQLite database populated with legacy products, customers, and pending sync ops was migrated cleanly through `MIGRATION_1_2` + `MIGRATION_2_3` with **0 data loss** and verified operational reads/writes across all v3 tables (`PASS`).

---

## 2. Atomic Financial Transactions & Idempotency (`KarobarDao.kt`)

- **`commitSaleAtomically`:**
  - Checks `getSaleByClientRequestId(sale.clientRequestId)` first inside `@Transaction` to prevent duplicate deductions on retry/double-tap.
  - Atomically inserts `SaleEntity` + `SaleItemEntity` list + `InventoryMovementEntity` list + updates `products.stockBaseUnits` + updates `customers` balance/spend/visits + appends `LedgerEntryEntity` (for credit/Udhaar) + enqueues `PendingSyncOpEntity` rows.
- **`returnSaleAtomically`:**
  - Guards `sale.status == "COMPLETED"` before transitioning to `"RETURNED"`, restoring inventory via `SALE_RETURN` movements, and appending a `REVERSAL` ledger entry if `creditPaisa > 0`.
- **`commitPurchaseAtomically`:**
  - Idempotently checks `purchase.clientRequestId`, increments product stock, adds supplier payable if `creditPayablePaisa > 0`, records `PURCHASE` inventory movements & `PAYABLE_ADDED` ledger entry, and queues sync ops.
- **Firestore Financial Immutability (`firestore.rules`):**
  - `ledgerEntries`, `inventoryMovements`, `expenses`, and `adPayments` are strictly append-only (`allow update, delete: if false;`).
  - `sales` and `purchases` forbid editing financial totals; only `COMPLETED -> RETURNED/CANCELLED` status transitions are permitted (`diff(existing()).affectedKeys().hasOnly(['status', 'updatedAt'])`).

---

## 3. Outbox Queue Health, Soft Deletes & Conflict Resolution

- **Poison-Pill Non-Starvation (`KarobarDao.kt` & `OperationsSyncRepository.kt`):**
  - `getActionableSyncOpsForBusiness(businessId, limit)` filters `status NOT IN ('SYNCED', 'PERMANENT_FAILURE', 'CONFLICT')` ordered FIFO by `createdAtEpochMs ASC`.
  - Verified in `Phase5EndToEndWorkflowRobolectricTest` & `Phase5ScalabilityBenchmarkTest`: 50–60 `PERMANENT_FAILURE` / `CONFLICT` rows do **not** starve valid queued mutations behind them.
- **Soft-Delete Tombstone Preservation:**
  - `deleteProduct`, `deleteCustomer`, `deleteSupplier` mark `isDeleted = 1` + `deletedAtEpochMs` locally and sync `isDeleted = true` remotely; UI `observeProducts`/`observeCustomers`/`observeSuppliers` filter `AND isDeleted = 0`, preserving historical foreign-key/name integrity in past sales & ledgers.
- **Deterministic Conflict Resolution (`SyncConflictResolver`):**
  - During `executeSyncPendingAndPullFromCloud`, remote updates for `PRODUCT`, `CUSTOMER`, and `SUPPLIER` check `hasPendingLocalMutation = local.syncStatus != SYNCED`.
  - If remote is newer while local has unpushed changes, `CONFLICT_NEEDS_REVIEW` records an explicit `CONFLICT` outbox entry instead of silently overwriting local edits.

---

## 4. Firestore Indexes & Schema Alignment (`firestore.indexes.json`)

- `18` composite indexes declared covering:
  - `businesses (ownerUid, createdAt)`
  - `publicWholesalers (approvalStatus, sponsoredUntilEpochMs, ratingAvg)`
  - `ownerMessages (recipientUid, createdAtEpochMs)`, `(recipientScope, createdAtEpochMs)`, `(readStatus, expiresAtEpochMs)`
  - `notificationEvents (recipientUid, createdAtEpochMs)`
  - `sponsorApplications (applicantUid, createdAtEpochMs)`, `(state, createdAtEpochMs)`
  - `adCampaigns (status, priority)`, `(ownerUid, createdAtEpochMs)`
  - `adPayments (campaignId, confirmedAtEpochMs)`
  - `promotions (status, expiresAtEpochMs)`
  - `enquiries (wholesalerOwnerUid, createdAt)`, `(retailerUid, createdAt)`
  - `supportTickets (userId, createdAt)`
  - Collection-group indexes (`sales`, `purchases`, `ledgerEntries` on `(businessId, createdAtEpochMs)`)
- **Action Required:** Indexes are committed in `firestore.indexes.json`; Owner must run `firebase deploy --only firestore:indexes` on the live Firebase project so composite queries operate at production latency.
