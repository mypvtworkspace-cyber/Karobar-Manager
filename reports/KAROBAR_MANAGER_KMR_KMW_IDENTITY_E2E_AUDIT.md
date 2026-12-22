# KAROBAR MANAGER — KMR / KMW PERMANENT IDENTITY E2E AUDIT

**Product:** Karobar Manager (Powered by Launchly)  
**Identity Contract:** `KMR-XXXXX` (Retailer) | `KMW-XXXXX` (Wholesaler) | Firebase Auth UID (`uid`) = Security Principal Only  
**Audit Date:** 2026-12-18  

---

## 1. Identity Separation & Format Invariants

1. **Firebase Auth UID vs. Permanent Profile ID:**
   - Firebase Authentication UID (`request.auth.uid`) identifies the authenticated Google/Admin user session for Firestore rules, subcollection ownership (`users/{uid}/...`), and audit logs.
   - `profileId` (`KMR-00001+` for Retailers, `KMW-00001+` for Wholesalers) is the permanent, immutable business identity stored on `businesses/{businessId}.profileId`, mirrored in `profileIdIndex/{profileId}`, and linked on `users/{uid}.primaryProfileId`.
2. **Regex & Scaling (`BusinessRules.kt` `ProfileIdFormat` lines 219–250 & `firestore.rules` lines 100–102):**
   - `^KMR-[0-9]{5,}$` and `^KMW-[0-9]{5,}$` zero-pad 5 digits (`KMR-00001` .. `KMR-99999`) and scale seamlessly to 6+ digits (`KMR-100000+`) without truncation or schema migration.
   - `ProfileIdFormat.normalizeSearchQuery(...)` normalizes flexible Owner searches (e.g., `"kmr 1"`, `"kmw00042"`) to `"KMR-00001"` / `"KMW-00042"`.

---

## 2. Atomic Allocation, Uniqueness & Idempotency

| Layer | Implementation | Verification Evidence |
|---|---|---|
| Android Client Transaction | `BusinessFirestoreRepository.createBusiness` (lines 878+) runs a Firestore transaction reading `profileProvisioningLocks/{uid}_{TYPE}`, `users/{uid}`, and `profileIdCounters/{retailer|wholesaler}`, checks `profileIdIndex/{allocatedId}` non-existence, increments `nextSeq` (`seqToAllocate -> seqToAllocate + 1`), and atomically writes lock, index, business (`profileId`, `verificationStatus=PENDING`, `ownerFeaturesUnlocked=false`), `publicWholesalers` (if Wholesaler), and `verificationApplications`. | Covered in `firestore.test.js` test #14 (`Phase 7 Kotlin client parity...`) — **PASS** |
| Server Cloud Function | `allocateProfileIdAndProvisionProfile` in `functions/index.js` (lines 471–693) provides callable `provisionBusinessProfile` and `onDocumentCreated("businesses/{businessId}")` backup trigger `onBusinessCreatedEnsureProfileId` + backfill helper `migrateLegacyProfileIds` (lines 698–720). | Covered in `functions/index.test.js` tests #6 and #8 (concurrent creation `KMR-00001`, `KMR-00002`, `KMW-00001`, idempotent lock recovery, and legacy backfill) — **PASS** |
| Firestore Rule Enforcement | `firestore.rules` (`profileIdCounters` lines 767–787, `profileIdIndex` lines 789–801, `profileProvisioningLocks` lines 803–813, `businesses` lines 815–852) enforces prefix-to-type match (`KMR` vs `KMW`), monotonic `nextSeq == existing().nextSeq + 1`, immutable `profileIdIndex`, and immutable `businesses.profileId` and `users.primaryProfileId` after assignment. | Covered in `firestore.test.js` tests #13 and #14 — **PASS** |
| Room v4 Local Cache Guard | `KarobarDao.getBusinessByProfileId(profileId)` (`KarobarDao.kt` line 79) and `BusinessFirestoreRepository.observeMyBusinesses` (lines 109–127) preserve non-blank local `profileId` and guard against duplicate `profileId` collisions across distinct business IDs in SQLite. Offline-created drafts store `profileId = ""` ("Pending Server Allocation") and sync in strict dependency order (`USER_PROFILE` -> `BUSINESS` -> `VERIFICATION_APP`). | Covered in `Phase7IdentityAndGovernanceVerificationTest` test #2 (`room v4 getBusinessByProfileId enforces case-insensitive lookup...`) — **PASS** |

---

## 3. End-to-End Verification & 6-Gate Wholesaler Lifecycle Audit

1. **Initial State on Registration:**
   - Retailer: `status = ACTIVE`, `verificationStatus = PENDING`, `ownerFeaturesUnlocked = false`. Core POS/Inventory/Khata work offline immediately; owner-gated features remain locked until Owner verification/entitlement.
   - Wholesaler: `status = PENDING_APPROVAL`, `verificationStatus = PENDING`, `subscriptionStatus = NONE`, `ownerFeaturesUnlocked = false`.
2. **All 6 Independent Wholesaler Lifecycle Gates (`FeatureAccessPolicy.evaluate`, `BusinessRules.kt` lines 268–412):**
   1. **Registration Status** (`PENDING_APPROVAL`, `APPROVED`, `SUSPENDED`, `BLOCKED`)
   2. **Identity Verification** (`PENDING`, `UNDER_REVIEW`, `CHANGES_REQUESTED`, `VERIFIED`, `REJECTED`)
   3. **Monthly Fee Assessment** (`PlatformSettings.monthlySubscriptionFeePaisa`)
   4. **Monthly Fee Payment** (`subscriptionStatus` `NONE`/`ACTIVE`/`EXPIRED` + exact boundary `nowMs >= subscriptionExpiresAtEpochMs`)
   5. **Payment Verification** (immutable receipt record in `wholesalerPayments`)
   6. **Feature Eligibility** (`WHOLESALER_QUOTES`, `WHOLESALER_MARKETPLACE`, `SPONSORSHIP_ADS`, explicit `businesses/{id}/entitlements/{featureKey}` override/revocation)
3. **UI Parity Across Portals & Form Factors:**
   - **Self-Service View:** `MyProfileAndVerificationScreen.kt` (lines 223–277, `testTag = "wholesaler_six_status_card"`) displays all 6 states clearly.
   - **Owner Inspector View:** `OwnerProfileDirectoryTab.kt` (lines 661–721, `testTag = "owner_wholesaler_six_status_summary"`) displays all 6 states alongside latest verified cash receipt (`paymentRef`).
   - Verified on both Smartphone (`w412dp-h915dp-mdpi`) and Lenovo TB330FU Tablet (`w1200dp-h750dp-mdpi`) in `Phase7IdentityAndGovernanceVerificationTest.kt` — **PASS**.

---

## 4. Residual Unverified Scope

- **Live Multi-Account Concurrent Provisioning:** Executed in local in-memory transaction mock (`functions/index.test.js`) and local Firestore Emulator (`firestore.test.js`), **NOT RUN** on live production project `gen-lang-client-0970634676`.
- **Google Play / Physical Device Sign-In Session Binding:** **NOT RUN / BLOCKED** without physical device / ADB.
