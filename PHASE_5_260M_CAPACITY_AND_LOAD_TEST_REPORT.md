# PHASE 5 260M CAPACITY AND LOAD TEST REPORT
**Scope:** Empirical Single-Node Benchmarks + Distributed Architecture Audit for 260,000,000-User Scale Readiness.  
**Honesty Constraint:** All numeric latency/throughput measurements below come **directly** from real executed JVM/SQLite Robolectric benchmarks (`Phase3PerformanceBenchmarkTest` and `Phase5ScalabilityBenchmarkTest` in `./gradlew :app:testDebugUnitTest --rerun`). Multi-region Firebase 260M concurrent load was **NOT** executed against live cloud infrastructure inside this container and is separated clearly under Infrastructure Capacity Analysis & Bottlenecks.

---

## 1. Empirical Load Test Results (Single-Node JVM + Room/SQLite)

### Test A — 250 Concurrent Atomic POS Transactions (`Phase5ScalabilityBenchmarkTest`)
- **Concurrency:** `16` concurrent coroutines (`Semaphore(16)`) executing `KarobarDao.commitSaleAtomically` (`SaleEntity` + `SaleItemEntity` + product stock decrement + `InventoryMovementEntity` + `PendingSyncOpEntity`).
- **Observed Throughput (RPS):** **`457.9 tx/s`** (`250` transactions completed in **`546 ms`**).
- **Observed Per-Transaction Latency:**
  - **P50:** **`27.31 ms`**
  - **P95:** **`60.72 ms`**
  - **P99:** **`62.29 ms`**
- **Error Rate:** **`0%`** (`0` errors; exact stock integrity verified `1000 - 250 = 750`, outbox batch capped at `50`).
- **Heap Delta:** **`+7,791 KB`** (~7.6 MB transient allocation during 250 full `@Transaction` writes).

### Test B — 1,000 Mixed Read/Write Operations + Poison-Pill Outbox Drain (`Phase5ScalabilityBenchmarkTest`)
- **Concurrency:** `32` concurrent coroutines (`Semaphore(32)`) mixing Room outbox writes (`500`) and product lookups (`500`) with `50` pre-seeded `PERMANENT_FAILURE` poison-pill rows.
- **Observed Mixed Throughput (RPS):** **`831.3 ops/s`** (`1,000` operations completed in **`1,203 ms`**).
- **Observed Per-Op Latency:**
  - **P50:** **`26.99 ms`**
  - **P95:** **`97.75 ms`**
  - **P99:** **`192.47 ms`**
- **Error Rate:** **`0%`** (`0` errors).
- **Queue Backlog Drain & Recovery Behavior:**
  - `500` healthy queued ops drained in **`569 ms`** across **`12` bounded batches** (`limit = 50` via `getActionableSyncOpsForBusiness`) with **`62` injected transient retries** (`RETRY_REQUIRED`) recovering cleanly on subsequent pass, while all **`50` `PERMANENT_FAILURE` rows** remained strictly isolated (zero starvation).

### Test C — Indexed Room 10,000-Row Query & Startup Benchmarks
- **10,000-Row Indexed Room Read (`Phase5ScalabilityBenchmarkTest`):** `5,000` products + `5,000` customers + `1,000` sync ops inserted in **`1,098 ms`**; indexed `observeProducts` + `observeCustomers` + `getNextSyncBatch(50)` completed in **`117 ms`**.
- **5,000-Campaign Ad Delivery Engine (`Phase5ScalabilityBenchmarkTest`):** Evaluated and priority-sorted `5,000` multi-constraint campaigns in **`50 ms`** (`167` eligible).
- **SWR Startup & Dedup (`Phase3PerformanceBenchmarkTest`):**
  - Usable `SessionUiState` ready in **`23 ms`** while secondary streams delayed `1,500 ms`.
  - Bounded parallel cloud pull (`Semaphore(4)`): **`126 ms`** vs **`489 ms`** sequential (**3.88x speedup**).
  - Sync deduplication (`5` concurrent callers -> **`1` execution**, **`4` dedup hits**).

---

## 2. Distributed 260M-User Architecture Design (Verified in Codebase)

To sustain up to **260M total registered accounts** (~2.6M–13M peak concurrent DAU assuming 1–5% concurrency) without hot-document write contention or unbounded client queries:

1. **Tenant Sharding by `/users/{userId}`:** All operational collections (`products`, `customers`, `suppliers`, `sales`, `purchases`, `ledgerEntries`, `inventoryMovements`, `expenses`, `messageReceipts`) are isolated per `userId`, eliminating global hot-collection lock contention.
2. **Sharded O(1) Daily Rollups (`functions/index.js`):** `handleSaleWriteAggregate` hashes `saleId`/`clientRequestId` via 32-bit FNV-1a across **`8` shard buckets** (`dailyRollups/{bizId}_{date}_s0..s7`) so high-volume stores avoid Firestore's 1 write/sec single-document limit.
3. **O(1) Counter Aggregation for Wholesalers:** `handleWholesalerRatingWriteAggregate` maintains incremental `ratingSum`, `ratingCount`, and `ratingAvg` on `publicWholesalers/{id}` instead of scanning unbounded `ratings` subcollections.
4. **Bounded Client Pagination & Outbox Batching:**
   - Queries bounded (`limit(20)` announcements, `limit(50)` tickets/notifications, `limit(100)` messages/ads, `limit(200)` admin streams, `limit(500)` backup pull).
   - Sync push concurrency capped at `Semaphore(permits = 4)` and configurable `syncBatchLimit` (`10..200`), preventing synchronized retry storms ("thundering herd") across 260M clients via jittered exponential backoff (`250ms * 2^attempt + 50..180ms jitter`).

---

## 3. Infrastructure Bottlenecks & Production Provisioning Requirements

| Bottleneck / Component | Architectural Mitigation in Code | Required Live Cloud Action / Quota Plan |
|---|---|---|
| **Firestore Writes / Sec (`10k/s` default soft limit per DB)** | Tenant isolation (`/users/{uid}`), 8-shard daily rollups, client write batching | Contact Google Cloud / Firebase Support for horizontal multi-DB sharding (e.g., regional databases by province/shard) above 1M concurrent active writers |
| **Composite Index Fan-Out (`publicWholesalers`, `adCampaigns`, `ownerMessages`)** | `18` composite indexes defined in `firestore.indexes.json` | Run `firebase deploy --only firestore:indexes` before launch |
| **Cloud Functions Cold Starts & Trigger Concurrency** | Lightweight stateless Node.js handlers; zero full-collection scans | Deploy `functions/index.js` on Cloud Functions v2 with `minInstances` tuning for `onEnquiryWriteNotify` / `onSaleWriteAggregate` |
| **Client Ad Impression Write Amplification** | In-app `DataStore` daily cap + per-view increment | At >10M DAU, migrate `recordAdImpression` direct client `FieldValue.increment(1)` to sharded telemetry buffers (`adMetrics/{campId}_s{0..15}`) or Cloud Pub/Sub batching to prevent single-doc 1 write/sec contention on viral ads |
| **Network Traffic & CDN Delivery** | Coil disk/memory image cache; R8 shrinking (`isMinifyEnabled = true`) | Serve high-volume `BANNER` / `VIDEO` creative assets behind Firebase Hosting / Cloud CDN |
