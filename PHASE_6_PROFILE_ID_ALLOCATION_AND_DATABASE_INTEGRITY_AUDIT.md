# PHASE 6 — PROFILE ID ALLOCATION & DATABASE INTEGRITY AUDIT

**Application:** Karobar Manager (`com.aistudio.karobarmanager.km749x`)  
**Scope:** KMR-XXXXX / KMW-XXXXX permanent profile identifier allocation, Room v3 -> v4 schema migration, Firestore collections & security rules, Cloud Functions transactional allocation & migration backfill.

---

## 1. Dual-Identifier Identity Model

| Layer | Identifier | Purpose | Mutability | Format / Source |
| :--- | :--- | :--- | :--- | :--- |
| Security & Auth | Firebase Auth `uid` | Authentication, Firestore rules, ownership checks | Immutable per Firebase user | Firebase Auth / Google Identity |
| Business Operations | `profileId` | Owner search, support tickets, verification, badges, fee ledger | **Immutable once assigned** | `KMR-00001+` (Retailer), `KMW-00001+` (Wholesaler) |

## 2. Format & Normalization Rules (`ProfileIdFormat`)
- Implemented in `/app/src/main/java/com/example/domain/rules/BusinessRules.kt`:
  - `ProfileIdFormat.format(BusinessType.RETAILER, 9987L)` -> `"KMR-09987"`
  - `ProfileIdFormat.format(BusinessType.WHOLESALER, 9987L)` -> `"KMW-09987"`
  - Regex validation (`^KMR-\d{5,}$`, `^KMW-\d{5,}$`) enforced in Android domain layer, `firestore.rules`, and `functions/index.js`.
  - Search normalization (`normalizeSearchQuery`) maps `"kmr9987"` or `"  KMW - 9987 "` -> `"KMR-09987"` / `"KMW-09987"`.

## 3. Atomic & Idempotent Allocation Mechanics
1. **Primary Server Callable (`allocatePermanentProfileId` in `functions/index.js`):**
   - Runs inside `db.runTransaction(...)`.
   - Reads `businesses/{businessId}` and `users/{uid}` first; if `business.profileId` is already present and matches `^KMR-\d{5,}$` / `^KMW-\d{5,}$`, returns it **idempotently** without incrementing any counter.
   - Reads `counters/profileIds` (`nextRetailerSeq`, `nextWholesalerSeq`), atomically increments only the counter matching `businessType`, writes immutable `profileId` onto `businesses/{businessId}`, updates `users/{uid}.primaryProfileId` (if blank), and creates `profileIndex/{profileId}` and `auditLogs` entries.
2. **Client-Side Repository Integration (`BusinessFirestoreRepository.kt`):**
   - When creating a business online, calls `allocateBusinessProfileId(...)` via Firestore transaction (`counters/profileIds` + `profileIndex/{profileId}`) and stores `profileId` + `ownerName` + `ownerEmail` + `verificationStatus = PENDING` locally in Room and remotely in Firestore.
   - Offline creations retain `profileId = ""` (displayed as `"Pending Server Allocation"` in UI) until `syncPendingAndPullFromCloud` / reconnection reconciles the permanent server ID.
3. **Legacy Backfill (`migrateLegacyProfileIds` in `functions/index.js`):**
   - Owner-admin callable/helper scans businesses lacking `profileId` and assigns sequential `KMR-` / `KMW-` IDs idempotently without modifying already-assigned IDs.

## 4. Database Schema & Non-Destructive Migration Integrity
- **Room Database Version:** `version = 4` (`KarobarDatabase.kt`), with `MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`.
- **`MIGRATION_3_4` Additions:**
  - `user_profiles`: `primaryProfileId`, `phone`, `createdAtEpochMs`, index `index_user_profiles_primaryProfileId`.
  - `businesses`: `profileId`, `ownerName`, `ownerEmail`, `verificationStatus`, `verificationUpdatedAtEpochMs`, `verificationNote`, `ownerFeaturesUnlocked`, index `index_businesses_profileId`.
  - `support_tickets`: `profileId`, `accountType`.
  - New tables: `feature_entitlements`, `verification_applications`, `wholesaler_approvals`, `wholesaler_payments` with indexed keys (`businessId`, `applicantUid`, `createdAtEpochMs`, `confirmedAtEpochMs`).
- **Firestore Security Rules (`firestore.rules` & `firestore.indexes.json`):**
  - Named database path preserved.
  - `profileId` is **immutable** on client `businesses` updates; client writes cannot self-set `verificationStatus = "VERIFIED"` or `ownerFeaturesUnlocked = true`.
  - `counters/profileIds` and `profileIndex/{profileId}` block arbitrary overwrites.
  - `wholesalerApprovals` and `wholesalerPayments` are append-only (`update`/`delete` denied) and restricted to verified Owner Admins or target owners for read.

## 5. Verification Evidence (Executed in Repo)
- `node --test functions/index.test.js`: **8/8 PASS** (includes concurrent atomic `KMR`/`KMW` allocation & idempotency + `migrateLegacyProfileIds` backfill).
- `firebase emulators:exec --only firestore "node --test firestore.test.js"`: **13/13 PASS** (includes Test 13: immutable `profileId`, blocked self-verification, immutable wholesaler fee ledgers).
- `Phase5EndToEndWorkflowRobolectricTest` (11/11 PASS) & `Phase6KmrKmwIntegrationTest` (8/8 PASS): verified `v1 -> v4` and `v3 -> v4` Room migrations preserve pre-existing rows without data loss and support `searchBusinessesByQuery("KMR-09987")`.

## 6. Observed Blockers for Live Cloud Parity
- **Sandbox Limitation:** Live Cloud Functions deployment (`firebase deploy --only functions,firestore`) and live multi-device concurrency against production Firestore could not be executed in the offline/sandboxed environment. Emulator and unit suites verified the exact logic locally.
