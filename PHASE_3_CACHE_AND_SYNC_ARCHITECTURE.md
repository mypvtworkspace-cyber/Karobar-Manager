# PHASE 3 — CACHE, STALE-WHILE-REVALIDATE & OFFLINE SYNC ARCHITECTURE

**Project:** Karobar Manager (`com.aistudio.karobarmanager.km749x`)

---

## 1. Local Cache & Source-of-Truth Strategy

Karobar Manager separates **local operational truth with explicit sync state** from **remote platform governance data**:

| Data Domain | Primary Read Path | Cache TTL / Freshness Strategy | Sync Guarantees |
|---|---|---|---|
| **Products, Customers, Suppliers, Sales, Purchases, Ledger, Stock Movements, Expenses** | Room SQLite (`KarobarDao` reactive `Flow`s) | Always-warm local cache (`karobar_manager.db`); background push + on-demand/manual `syncPendingAndPullFromCloud` | ACID Room `@Transaction` + `PENDING_SYNC` / `SYNCED` / `FAILED` status chip (`SyncStatusChip`). |
| **Theme, Language, Active Business ID, Last Cloud Sync Time** | Jetpack DataStore (`PreferencesDataStoreRepository`) | Persistent local Proto/Preferences store; pre-warmed on `Dispatchers.IO` | Immediate reactive propagation (`ThemeMode`, RTL Urdu). |
| **Businesses, Entitlements, Announcements, Owner Admin Flag, Marketplace** | Firestore Snapshot Listeners (with SDK local persistence + ViewModel `.onStart` fail-closed/empty defaults) | Real-time push updates when online; fails safe (`.onStart` emits `false` / `null` / `emptyList()` so cached business flows stay usable) | Server-authoritative (`firestore.rules`); client never elevates roles from cache. |
| **Performance Telemetry** | `PerformanceTelemetry` (`CopyOnWriteArrayList`, 200-sample ring buffer) | In-memory session metrics (`appCreateEpochMs`, `firstFrameEpochMs`, `usableUiEpochMs`, counters) | Zero PII (only operation name, ms duration, cache/success flags). |

---

## 2. Stale-While-Revalidate & Partial-Failure Behavior

In `MainSessionViewModel` and `MarketplaceViewModel`:

1. **Primary Stream Controls Readiness:** Only `businessesFlow` + `preferencesRepository.preferencesFlow` (or `wholesalersFlow` in Marketplace) gate the initial `isLoading` spinner.
2. **Non-Blocking Secondary Streams:** `adminFlow`, `announcementsFlow`, `entitlementFlow`, `activePromotions`, `myPromotions`, `enquiries`, `supportTickets`, `platformSettings`, and `reviewsFlow` all declare `.onStart { ... }` fail-closed initial values.
3. **Real-Time Revalidation:** When Firestore subsequently delivers updated announcements, admin claims, or feature entitlements milliseconds or seconds later, `combine` silently recomputes on `Dispatchers.Default` and updates the active screen without resetting scroll position or interrupting POS checkout.
4. **Error Isolation:** Exceptions on secondary streams (`announcementsFlow`, `adminFlow`, `entitlementFlow`, `supportTickets`) are caught per-stream with fail-safe emissions (`emptyList()`, `false`, `null`) rather than crashing the entire `combine` operator (verified by `partial failure on announcements does not break active business dashboard`).

---

## 3. Non-Blocking Financial Write & Async Background Sync Pipeline

Financial mutations **never sacrifice ACID integrity for speed**, yet **never block the UI waiting on remote Firestore sockets**:

```text
User taps "Complete Sale" / "Save Product" / "Record Payment" / "Return Purchase"
   │
   ▼ [Dispatchers.IO — ~5-25ms local SQLite]
Validate Business Rules (PosTransactionValidator / PurchaseTransactionValidator / positive paisa check)
   │
   ▼
Room @Transaction commit (Sale + SaleItems + Stock Delta + InventoryMovement + Ledger + PendingSyncOpEntity)
   ├─ Record marked syncStatus = "PENDING_SYNC"
   └─ Duplicate clientRequestId safely ignored/returned idempotently (unique SQLite index)
   │
   ├──▶ Result.success(SaleRecord) returned IMMEDIATELY to UI (<100ms target) -> Receipt Modal Renders
   │
   └──▶ syncScope.launch { launchBackgroundPush(ops) } [Non-blocking async]
           ├─ Bounded by Semaphore(4)
           ├─ Up to 3 attempts with exponential backoff (500ms, 1000ms) + 50..180ms jitter
           ├─ Permanent failure (PERMISSION_DENIED, INVALID_ARGUMENT, FAILED_PRECONDITION, UNAUTHENTICATED)
           │     -> tagged "PERM_FAIL:" and stops retry loop immediately
           ├─ Success -> marks entity syncStatus = "SYNCED" & deletes PendingSyncOpEntity
           └─ Transient failure -> remains "FAILED" / pending for manual/next sync retry; UI badge updates honestly
```

### Idempotency & Retry Safety

- **Duplicate Prevention:** `SaleEntity` and `PurchaseEntity` enforce `@Index(value = ["clientRequestId"], unique = true)`. Ledger entries and stock movements derive deterministic/source-linked IDs (`${saleId}_item_$idx`, `${saleId}_mov_$idx`, `${saleId}_led`). Re-running `syncSingleOp` checks `snap.exists()` on Firestore and skips duplicate writes if already uploaded.
- **Honest Failure State:** If background sync fails offline or returns an error, the Room transaction remains durably committed locally while `PendingSyncSummary` (`ObservePendingSyncOps`) surfaces the exact `pendingCount` / `failedCount` on `SyncStatusChip` and `GoogleBackupRestoreScreen`—never falsifying `SYNCED` status.
- **Single-Flight Cloud Pull/Push Deduplication:** Concurrent calls to `OperationsSyncRepository.syncPendingAndPullFromCloud(uid, businessId)` share the active `Deferred<Result<Int>>` in `inFlightSyncs` protected by `inFlightSyncMutex`, returning the exact same `Result` and avoiding duplicate network traffic.
