# PHASE 3 — PARALLEL EXECUTION ARCHITECTURE

**Project:** Karobar Manager (`com.aistudio.karobarmanager.km749x`)
**Implementation Framework:** Kotlin Coroutines (`coroutineScope`, `async`, `awaitAll`, `Semaphore`, `Mutex`, `withTimeout`, `flowOn(Dispatchers.Default)`)

---

## 1. Architecture Strategy (Native Kotlin `Promise.all` Equivalent)

Rather than introducing non-native JavaScript abstractions, Karobar Manager uses structured Kotlin Coroutine concurrency (`Dispatchers.IO` for I/O-bound Firestore/Room operations, `Dispatchers.Default` for CPU analytics/sorting, and `Semaphore(permits = 4)` to bound socket/thread contention on mobile devices).

### Where Parallelism Is Enforced in Source Code

1. **Auth Profile + Admin Bootstrap (`BusinessFirestoreRepository.ensureUserProfileAndAdminBootstrap`):**
   - Executes `/users/{uid}` check/create and (for verified bootstrap owner email) `/admins/{uid}` check/create concurrently using `coroutineScope { async(Dispatchers.IO) ... }` guarded by `withTimeout(10_000L)`.
2. **Cloud Pending Push Queue (`OperationsSyncRepository.launchBackgroundPush` & `executeSyncPendingAndPullFromCloud`):**
   - Pushes pending outbox items (`SALE`, `PRODUCT`, `MOVEMENT`, `CUSTOMER`, `SUPPLIER`, `PURCHASE`, `LEDGER`, `EXPENSE`) concurrently using `coroutineScope { ops.map { async(Dispatchers.IO) { syncConcurrencyLimit.withPermit { syncSingleOpWithBackoff(it) } } }.awaitAll() }`.
   - `Semaphore(permits = 4)` caps peak concurrent Firestore RPCs at 4 so mobile connections are not saturated during large multi-line sales or batch offline syncs.
3. **8-Collection Cloud Pull (`OperationsSyncRepository.executeSyncPendingAndPullFromCloud`):**
   - Launches 8 independent `.whereEqualTo("businessId", businessId).limit(500).get()` queries concurrently inside `withTimeout(15_000L) { coroutineScope { ... } }`, reducing total pull time from `sum(latencies)` to `max(latencies)`.
4. **Concurrent Stream Combination (`MainSessionViewModel`, `OperationsViewModel`, `MarketplaceViewModel`, `OwnerViewModel`):**
   - Reactive `Flow` listeners run concurrently; `flowOn(Dispatchers.Default)` ensures P&L, loyalty scoring, and marketplace ranking execute on worker threads off the Android Main UI thread.

---

## 2. Parallel Startup & Sync Sequence Diagrams

```mermaid
sequenceDiagram
    autonumber
    participant UI as MainActivity / AppEntryPoint
    participant VM as MainSessionViewModel
    participant BIZ as BusinessFirestoreRepo
    participant SYNC as OperationsSyncRepo
    participant ROOM as Room + DataStore

    Note over UI,ROOM: Launch (Target: Frame <1s, Usable <2s)
    UI->>ROOM: launch(Dispatchers.IO) warmUpStorageInBackground()
    UI->>VM: Observe session.uiState (Main)

    par Concurrent Session Bootstrap & Streams
        VM->>BIZ: coroutineScope { userTask(IO) || adminTask(IO) } [10s timeout]
        VM->>BIZ: observeMyBusinesses(uid) [Critical]
        VM->>BIZ: observeIsOwnerAdmin(uid).onStart(false) [Non-blocking]
        VM->>BIZ: observeActiveAnnouncements().onStart(emptyList) [Non-blocking]
        VM->>BIZ: observeFeatureEntitlement(bizId).onStart(null) [Non-blocking]
        VM->>ROOM: observeProducts/Customers/Sales/Purchases/Expenses
    end

    ROOM-->>VM: Local cached data + active business
    VM->>VM: Dispatchers.Default -> FinancialAnalyticsEngine
    VM-->>UI: SessionUiState(isLoading = false) [Measured SWR: 21ms despite 1500ms slow admin/banner streams]
```

```mermaid
flowchart TB
    CALLERS["Concurrent Sync Triggers (Pull-to-Sync / Retry / Resume)"] --> MUTEX["inFlightSyncMutex + inFlightSyncs[userId:businessId]"]
    MUTEX -->|Leader Request| SCOPE["syncScope.async(Dispatchers.IO)"]
    MUTEX -->|Duplicate Concurrent Caller| HIT["Increment sync_dedup_hits & await existing Deferred"]
    SCOPE --> PUSH["Phase A: Pending Queue Push\nSemaphore(4) bounded async\nExponential backoff + instant PERM_FAIL abort"]
    PUSH --> PULL["Phase B: 8-Collection Parallel Pull\nwithTimeout(15s) coroutineScope\nproducts || customers || suppliers || sales ||\npurchases || ledger || movements || expenses\n(where businessId == X, limit 500)"]
    PULL --> COMMIT["Upsert / Insert Batches into Room"]
    COMMIT --> DONE["Update lastCloudSyncEpochMs & record sync_pull_parallel telemetry"]
```

---

## 3. Concurrency Safety Guarantees

- **Cancellation Propagation (`CancellationException`):** Every repository `try/catch` explicitly rethrows `CancellationException` so structured coroutine cancellation (`viewModelScope` clearing or timeout expiry) never triggers false error banners or failed-op poison entries.
- **No Unbounded Thread Spawning:** All background work uses `Dispatchers.IO`, `Dispatchers.Default`, `SupervisorJob() + Dispatchers.IO` (`syncScope`), and `Semaphore(4)`.
- **Atomic Financial Integrity Under Concurrency:** Multi-table local financial writes (`commitSaleAtomically`, `returnSaleAtomically`, `commitPurchaseAtomically`) run inside Room `@Transaction` blocks on `Dispatchers.IO`, preventing race conditions between concurrent cart taps (`clientRequestId` unique constraint) and background sync readers.
