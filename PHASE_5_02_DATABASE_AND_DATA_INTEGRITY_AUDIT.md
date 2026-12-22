# PHASE 5 — 02: DATABASE AND DATA INTEGRITY AUDIT

**Project:** Karobar Manager (`com.aistudio.karobarmanager.km749x`)  
**Scope:** Full structural and transactional audit of Room (`KarobarDatabase`), DataStore (`PreferencesDataStore`), Firestore collections (`firebase-blueprint.json` & `firestore.rules`), outbox synchronization, and 260,000,000-user scalability design.

---

## 1. Current State Inspection Findings

### 1.1 Room Local Database (`KarobarDatabase.kt`, Version 1)
Currently contains **12 tables**:
`products`, `customers`, `suppliers`, `sales`, `sale_items`, `purchases`, `purchase_items`, `ledger_entries`, `inventory_movements`, `expenses`, `support_tickets`, `pending_sync_ops`.

**Critical Structural Gaps Identified:**
1. **Missing Session/Governance Local Caches:** No Room tables exist for `user_profiles`, `businesses`, `platform_config`, `announcements`, `owner_messages`, `notification_events`, `sponsor_applications`, or `ad_campaigns`. Offline restart loses business profile visibility and throws signed-in users back to onboarding.
2. **Incomplete Durable Outbox (`pending_sync_ops`):** Missing `payloadJson`, `idempotencyKey`, and `lastAttemptAtEpochMs`; status enum only stores `PENDING_SYNC`, `FAILED`, `SYNCED` instead of the required 6-state lifecycle (`PENDING`, `PROCESSING`, `SYNCED`, `RETRY_REQUIRED`, `CONFLICT`, `PERMANENT_FAILURE`).
3. **Missing Soft-Delete Tombstones:** Entities (`products`, `customers`, `suppliers`) lack `isDeleted` and `deletedAtEpochMs`, risking phantom resurrection during cloud pulls.
4. **Destructive Migration Risk Guard:** `KarobarDatabase.getInstance` has no explicit `MIGRATION_1_2` yet; bumping version without an explicit migration would crash or wipe offline user data.

### 1.2 Firestore Backend (`firebase-blueprint.json` & `firestore.rules`)
Currently defines:
- Top-level: `/users/{userId}`, `/admins/{adminUid}`, `/businesses/{businessId}`, `/publicWholesalers/{businessId}`, `/announcements/{announcementId}`, `/promotions/{promotionId}`, `/enquiries/{enquiryId}`, `/supportTickets/{ticketId}`, `/ownerAuditLogs/{logId}`, `/platformConfig/{configId}`.
- Subcollections: `/users/{userId}/{products, customers, suppliers, sales, purchases, ledgerEntries, inventoryMovements, expenses}`, `/businesses/{businessId}/entitlements/{featureKey}`, `/publicWholesalers/{businessId}/ratings/{reviewerUid}`.

**Critical Backend & Integrity Gaps Identified:**
1. **`users/{userId}` Race Condition:** `BusinessFirestoreRepository.createBusiness` uses `batch.update(users/{uid})`, failing with `NOT_FOUND` if `users/{uid}` bootstrap has not completed.
2. **Centralized Config Deficits:** `/platformConfig/settings` lacks `configurationVersion`, feature flags, registration/role/ad/sponsorship/offline toggles, placement flags, and `defaultTimezoneId`, and `updatePlatformSettings` fails to emit `ownerAuditLogs`.
3. **Missing Inbox & Retention Collections:** No `/ownerMessages/{messageId}` + `/users/{userId}/messageReceipts/{messageId}` model enforcing unread immunity from cleanup/expiration.
4. **Missing Notification Delivery System:** No `/notificationEvents/{eventId}` collection for durable deduplicated notifications across approvals, cash receipts, quotes, tickets, and ads.
5. **Advertising & Payment Integrity Deficits:** `/promotions/{promotionId}` combines payment verification and activation; lacks separate immutable `/adPayments/{paymentId}`, structured `/sponsorApplications/{applicationId}`, `/adCampaigns/{campaignId}` scheduling (`startDate`, `endDate`, `dailyStartMinute`, `dailyEndMinute`, `timezoneId`, `format`, `placement`, `mediaUrl`, `thumbnailUrl`, `ctaLabel`, `destinationUrl`, `priority`, `maxDailyFrequency`, `status`), and atomic `/adMetrics` counters.
6. **Scalability & Composite Index Deficits:** `submitWholesalerReview` scans all documents in `/ratings` (`O(N)` read amplification); multiple queries lack `.limit(...)` and dedicated composite indexes in `firestore.indexes.json`.

---

## 2. Target Phase 5 Room Schema (Version 2 + Safe `MIGRATION_1_2`)

| Table Name | Purpose | Key Indexes / Constraints | Integrity Rule |
|---|---|---|---|
| **Existing 12 Tables (Upgraded)** | POS, Khata, Inventory, Purchases, Expenses, Support Tickets, Pending Ops | `clientRequestId` UNIQUE on `sales`/`purchases`; `idempotencyKey` UNIQUE on `pending_sync_ops` | Add `isDeleted`, `deletedAtEpochMs`, `version` via `ALTER TABLE` inside `MIGRATION_1_2`; zero destructive drops. |
| **`user_profiles`** | Offline identity & registration state cache | PK `uid`; index `activeBusinessId` | Stores `registrationState`, `preferredLanguage`, `isOwnerAdminCached`, `updatedAtEpochMs`. |
| **`businesses`** | Offline-resilient business workspace cache | PK `id`; index `ownerUid` | Preserves `businessType`, `status`, `subscriptionStatus`, `syncStatus`. |
| **`platform_config`** | Versioned centralized governance cache | PK `id` (`"settings"`) | Stores `configurationVersion`, `configJson`, `updatedByUid`, `updatedAtEpochMs`, `syncStatus`. |
| **`announcements`** | Cached 1–3 day top banners | PK `id`; index `expiresAtEpochMs` | Enforces max 3-day window; never overrides unread inbox retention. |
| **`owner_messages`** | Persistent Owner Inbox messages | PK `messageId`; index `(recipientUid, readStatus, createdAtEpochMs)` | **CRITICAL:** Queries & cleanup strictly preserve rows where `readStatus = 'UNREAD'`. |
| **`notification_events`** | Persistent user/owner notifications | PK `eventId`; index `(recipientUid, readAtEpochMs, createdAtEpochMs)` | Deduplicated via `dedupKey` UNIQUE index. |
| **`sponsor_applications`** | Sponsor intake & lifecycle state cache | PK `applicationId`; index `(applicantUid, status)` | Optional user-initiated sponsor lifecycle synced via outbox. |
| **`ad_campaigns`** | Full ad campaign schedule, format, CTA & placement cache | PK `campaignId`; index `(status, placement, priority)` | Validated against `AdDeliveryEngine` offline/online; local frequency tracking. |

---

## 3. Target Phase 5 Firestore Collections & Multi-Tenant Partitioning

### 3.1 Strict Isolation & Access Boundaries
- **Private Tenant Operations:** `/users/{userId}/{products, customers, suppliers, sales, purchases, ledgerEntries, inventoryMovements, expenses}` — readable/writable **only** by `request.auth.uid == userId` (plus read-only audit oversight via `isAdmin()` where needed). A business's private POS stock/sales/Khata records are **never** exposed in `/publicWholesalers` or `/adCampaigns`.
- **Single-Collection Ownership:** `/businesses/{businessId}`, `/sponsorApplications/{applicationId}`, `/promotions/{promotionId}`, `/adCampaigns/{campaignId}`, `/adPayments/{paymentId}` — strict creator/owner checks (`ownerUid == request.auth.uid`), admin-only privilege escalation (`status`, `subscriptionStatus`, `cashConfirmed`, `sponsoredUntilEpochMs`).
- **Per-User Inbox & Receipts:**
  - `/ownerMessages/{messageId}`: `messageId`, `senderId`, `recipientUid`, `recipientScope`, `title`, `messageText`, `createdAt`, `createdAtEpochMs`, `expiresAtEpochMs`, `readStatus` (`UNREAD` | `READ`), `readAtEpochMs`, `deliveryStatus`, `deletedAtEpochMs`, `deletionReason`.
  - Rule invariant: `allow delete: if isAdmin() && existing().readStatus == 'READ'` (unread messages **cannot** be deleted by client or cleanup jobs).
  - Recipient may update ONLY `['readStatus', 'readAtEpochMs', 'deliveryStatus', 'updatedAt']` when transitioning `UNREAD -> READ`.

### 3.2 Separate Payment vs. Campaign Activation Model
1. **`/sponsorApplications/{id}`**: `SPONSOR_INTEREST -> SPONSOR_APPLICATION_SUBMITTED -> PENDING_OWNER_REVIEW -> APPROVED | REJECTED | CHANGES_REQUESTED -> PAYMENT_PENDING -> CASH_RECEIVED_CONFIRMED -> CAMPAIGN_CONFIGURATION -> SCHEDULED -> ACTIVE -> PAUSED | COMPLETED | EXPIRED`.
2. **`/adPayments/{paymentId}`**: Immutable receipt created strictly by `isAdmin()` confirming manual cash receipt (`campaignId`, `applicationId`, `businessId`, `payerUid`, `amountPaisa`, `paymentMethod`, `paymentRef`, `receivedByUid`, `confirmedAtEpochMs`, `note`, `createdAt`). Cannot be forged by non-admins and cannot be updated/deleted.
3. **`/adCampaigns/{campaignId}`**: Can only transition `status` to `SCHEDULED` or `ACTIVE` when `approvalStatus == 'APPROVED'` **AND** `paymentConfirmed == true` **AND** `paymentReceiptId` is non-empty **AND** valid creative/destination URL exists.

---

## 4. 260,000,000-User Scalability, Sharding, Indexing & SLO Architecture

### 4.1 Scale Envelope & Capacity Targets
- **Platform Scale Target:** `260,000,000` registered accounts (`~180M` Retailers, `~20M` Wholesalers/Sponsors, `~60M` dormant/occasional accounts).
- **Estimated Concurrency Envelope:** ~2% DAU/peak active ratio => ~`5.2M` concurrent active sessions during peak bazaar hours (10:00–21:00 PKT), ~`45,000–85,000` ops/sec peak global write rate across isolated tenant partitions.

### 4.2 Partitioning, Sharding & Anti-Hotspot Strategy
1. **Natural Tenant Sharding:** All high-frequency operational writes (POS sales, purchases, ledger, stock movements) live under `/users/{uid}/...` keyed by random high-entropy UUID/Firestore IDs—eliminating sequential monotonic document ID hotspots on Firestore storage tablets (respecting Firestore's 10,000 writes/sec/database soft guideline only per-project shard or regional multi-database Enterprise partitioning).
2. **Global Hot-Doc Counter Sharding:** Wholesaler ratings and ad campaign `impressions`/`clicks` avoid single-doc 1-write/sec contention using:
   - Rating summary updates guarded cleanly with bounded incremental math (`ratingSum` + `ratingCount`, avoiding `O(N)` subcollection reads).
   - High-traffic ad telemetry batched locally in `AdDeliveryEngine` / Room buffer + sharded counter partition pattern (`adMetrics/{campaignId}/shards/{shardIndex}`) aggregated asynchronously in Cloud Functions (`onAdMetricShardWrite`).
3. **Directory & Feed Partitioning:** Marketplace & active ad queries filter by `status` + `placement` / `city` + bounded `.limit(50)` with cursor pagination (`startAfter(lastDoc)`), preventing multi-million-document scans.
4. **TTL & Retention Separation:**
   - **Auto-TTL Eligible:** Read `notificationEvents` (`> 90d`), expired `announcements` (`> 3d` banner display; archive after `30d`), **READ** inbox messages past retention (`readStatus == 'READ'`).
   - **Strict Retention (Never Auto-Purged):** Immutable financial ledgers, audit logs, cash payment receipts (`adPayments`), and **ALL `UNREAD` `ownerMessages`**.

### 4.3 Service Level Objectives (SLOs) & Budgets
| Metric / Flow | Target SLO | Degradation / Fallback Behavior |
|---|---|---|
| Cold Start to Local Usable Dashboard (Cached) | `< 1,000 ms` (`p95`) | Immediate Room emission (`user_profiles`, `businesses`, KPIs) without waiting on Firestore |
| Owner Portal Open & Render | `< 1,500 ms` (`p95`) | Cached admin/config + paginated `.limit(100)` tabs with `ErrorWithRetry` |
| Offline POS Commit (Room Atomic) | `< 100 ms` (`p99`) | Single SQLite `@Transaction` + durable outbox enqueue |
| Background Sync Recovery Latency | `< 10 s` post-reconnect | `WorkManager` `CONNECTED` constraint + exponential backoff |
| Read Availability | `99.95%` (0.05% error budget) | Offline Room read/write continuity at 100% client uptime |
| Recovery Targets | `RPO = 0` committed local txns; `RTO < 15 min` backend failover | Room outbox replays unpushed mutations idempotently |

---

## 5. Honest Verification Scope Note
- Client SQLite/Room transaction throughput, multi-worker concurrency, outbox backpressure, pagination, and Ad Delivery evaluation will be benchmarked empirically on the local JVM (`Phase5ScalabilityBenchmarkTest.kt`).
- Firestore Emulator rules will be verified locally (`node --test firestore.test.js`).
- A live 260,000,000-user distributed production cluster cannot be instantiated inside a single container; all scale claims in Phase 5 reports will strictly distinguish **measured local benchmarks** from **architectural capacity modeling**.
