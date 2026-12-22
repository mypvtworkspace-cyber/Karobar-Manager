# KAROBAR MANAGER — ROOM v4 & FIRESTORE CONSISTENCY AUDIT

**Database:** `KarobarDatabase` (`karobar_manager.db`, Room `version = 4`)  
**Firestore Named Database:** `ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`  
**Audit Date:** 2026-12-18  

---

## 1. Room v4 Schema & Migration Continuity

1. **Entities (26 Tables in `KarobarDatabase.kt` lines 10–38):**
   - Core Commerce: `products`, `customers`, `suppliers`, `sales`, `sale_items`, `purchases`, `purchase_items`, `ledger_entries`, `inventory_movements`, `expenses`
   - Support & Outbox: `support_tickets`, `pending_sync_ops`
   - Identity & Governance: `user_profiles`, `businesses`, `platform_config`, `announcements`, `owner_messages`, `message_receipts`, `notification_events`, `sponsor_applications`, `ad_campaigns`, `ad_payments`, `feature_entitlements`, `verification_applications`, `wholesaler_approvals`, `wholesaler_payments`
2. **Migration Chain (`MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`):**
   - `MIGRATION_3_4` (`KarobarDatabase.kt` lines 306–404) cleanly alters `support_tickets`, `user_profiles` (`primaryProfileId`, `phone`, `createdAtEpochMs`, `index_user_profiles_primaryProfileId`), and `businesses` (`profileId`, `ownerName`, `ownerEmail`, `verificationStatus`, `verificationUpdatedAtEpochMs`, `verificationNote`, `ownerFeaturesUnlocked`, `index_businesses_profileId`), and creates `feature_entitlements`, `verification_applications`, `wholesaler_approvals`, and `wholesaler_payments`.

---

## 2. Sync & Consistency Invariants Fixed & Verified in Phase 7

| Consistency Risk | Root Cause Found | Fix Applied & Verified |
|---|---|---|
| Remote snapshot overwriting or colliding `profileId` in Room | `observeMyBusinesses` could allow stale blank `profileId` or duplicate `profileId` across distinct business IDs if an inconsistent document existed | Added `KarobarDao.getBusinessByProfileId(profileId)` (`KarobarDao.kt` line 79: case-insensitive non-blank lookup) and guarded `BusinessFirestoreRepository.observeMyBusinesses` (lines 109–127) to preserve non-blank local `profileId` and block cross-business collisions. |
| Out-of-order offline outbox flush failing Firestore `exists()` / schema rules | Parallel outbox flush could attempt `VERIFICATION_APP` or `SALE` sync before `USER_PROFILE` and `BUSINESS` were committed remotely | Updated `OperationsSyncRepository.kt` (`executeSyncPendingAndPullFromCloud` lines 845–860 & `flushUserLevelOutbox` lines 1118–1128) to flush `USER_PROFILE` first, `BUSINESS` second, and all remaining operations afterward. Verified via Room v4 + outbox ordering test in `Phase7IdentityAndGovernanceVerificationTest.kt`. |
| Deserialization mismatch on canonical vs. legacy Firestore fields | `FsVerificationApplication` and `FsWholesalerApproval` needed compatibility with canonical Firestore rule keys (`reviewerUid`, `reviewNote`, `actorUid`, `actorEmail`, `newStatus`) and legacy aliases | Updated `FirestoreModels.kt` to deserialize canonical keys with legacy fallback mapping cleanly. |
| Conflict Resolution for Mutable vs. Append-Only Entities | Offline concurrent edits vs. remote updates | `SyncConflictResolver.resolveEditableEntityConflict` (`BusinessRules.kt` lines 783–797) preserves pending local mutations (`localUpdatedAtMs >= remoteUpdatedAtMs`) while POS sales/purchases/ledger/movements remain strictly append-only/idempotent by `clientRequestId`. |

---

## 3. Live Sync Verification Scope

- Room v4 DAO lookups, migration compatibility, offline POS persistence, and outbox priority ordering verified in JVM/Robolectric tests (`Phase7IdentityAndGovernanceVerificationTest`, `Phase6KmrKmwIntegrationTest`, `Phase5EndToEndWorkflowRobolectricTest`, `RoomAndUiIntegrationRobolectricTest` — **59/59 PASS**).
- Multi-device live network drop/reconnect sync against cloud project `gen-lang-client-0970634676` remains **NOT RUN / BLOCKED** without physical hardware and deployed rules.
