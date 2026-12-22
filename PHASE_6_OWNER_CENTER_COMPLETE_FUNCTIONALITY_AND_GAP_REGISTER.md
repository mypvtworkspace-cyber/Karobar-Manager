# PHASE 6 — OWNER CENTER COMPLETE FUNCTIONALITY & GAP REGISTER

**Application:** Karobar Manager  
**Scope:** End-to-end resolution register tracking all **28 identified Owner Control Center & Identity Governance gaps** through Phase 6 implementation and verification.

| # | Gap / Requirement | Implemented Resolution | Verification Status |
| :--- | :--- | :--- | :--- |
| 1 | No human-readable permanent ID (`KMR-` / `KMW-`) separate from Auth UID | Added `profileId` (`KMR-00001+` / `KMW-00001+`) across `DomainModels`, `ProfileIdFormat`, Room v4, Firestore, and Cloud Functions | **RESOLVED** (Functions 8/8, Emulator 13/13, Unit/UI 54/54) |
| 2 | Non-atomic counter race risking duplicate IDs | Implemented `db.runTransaction` on `counters/profileIds` + `profileIndex/{profileId}` uniqueness check in `functions/index.js` and `BusinessFirestoreRepository` | **RESOLVED** (Functions Test 6 & Emulator Test 13) |
| 3 | Re-creating or retrying business creation could overwrite/increment ID | Idempotent short-circuit in `allocatePermanentProfileId` returning existing valid `profileId` | **RESOLVED** (Functions Test 6) |
| 4 | Legacy profiles lack `KMR-`/`KMW-` IDs | Added `migrateLegacyProfileIds` backfill helper in `functions/index.js` | **RESOLVED** (Functions Test 8) |
| 5 | Client could spoof or alter `profileId` via Firestore write | Blocked `profileId` mutation and forced prefix validation in `firestore.rules` | **RESOLVED** (Emulator Test 13) |
| 6 | Profile creation immediately granted unrestricted features | Separated profile creation (`verificationStatus = PENDING`, `ownerFeaturesUnlocked = false`) from activation | **RESOLVED** (`FeatureAccessPolicy` + `MainSessionViewModel`) |
| 7 | Client could self-set `verificationStatus = VERIFIED` | Blocked in `firestore.rules` for non-Owner clients | **RESOLVED** (Emulator Test 13) |
| 8 | Users could not inspect their permanent `KMR-`/`KMW-` ID or copy it | Created `MyProfileAndVerificationScreen` + `ProfileIdBadgeChip` + More Hub `"My Profile & ID"` card | **RESOLVED** (UI Test `my profile screen renders KMR-09987...`) |
| 9 | No Play-compliant verification evidence submission UI | Wired `ActivityResultContracts.PickVisualMedia(ImageOnly)` into `MyProfileAndVerificationScreen` | **RESOLVED** (UI & ViewModel tested; zero storage permissions) |
| 10 | Generic error or crash when hitting locked features | Created unified bilingual `FeatureAccessGateDialog` across dashboards, insights, marketplace, AI advisor, and hub | **RESOLVED** (UI Test `feature access gate dialog submits ticket...`) |
| 11 | Contact Owner from locked features lacked user's `KMR-`/`KMW-` ID | Added `submitSupportTicketWithIdentity` attaching `profileId`, `ownerUid`, `businessId`, `accountType`, `featureKey` | **RESOLVED** (UI & `MarketplaceViewModel` wired) |
| 12 | No direct WhatsApp / Email / Phone Owner contact channels | Added `ownerSupportPhone`, `ownerSupportWhatsApp`, `ownerSupportEmail` in `PlatformSettings` + Config UI + Dialog intents | **RESOLVED** (Implemented & tested UI/Config) |
| 13 | Missing Urdu localization for feature locks & verification notices | Added `reasonMessageUr` on `FeatureAccessDecision` and Urdu labels on `FeatureKey` + `KarobarStrings.kt` | **RESOLVED** (`Phase6KmrKmwIntegrationTest`) |
| 14 | Owner Control Center lacked unified `KMR-`/`KMW-`/UID search | Added Tab 10 `"Profiles & Search"` (`OwnerProfilesSearchTab`) + `searchBusinessesByQuery` DAO + Firestore merge | **RESOLVED** (Tab 10 UI + DAO tests PASS) |
| 15 | Searching `"kmr9987"` or lowercase without dash failed | Added `ProfileIdFormat.normalizeSearchQuery` (`kmr9987` -> `KMR-09987`) | **RESOLVED** (`ProfileIdFormat` & `OwnerViewModel` tests PASS) |
| 16 | Owner Center had no type/status filters (`PENDING`, `EXPIRED_FEE`, etc.) | Added `ALL`/`RETAILER`/`WHOLESALER` and `ALL`/`PENDING`/`VERIFIED`/`SUSPENDED`/`EXPIRED_FEE` FilterChips | **RESOLVED** (`OwnerProfileDirectoryTab.kt`) |
| 17 | Phone vs Tablet Owner Inspector usability | Responsive `BoxWithConstraints` split pane (`>= 840.dp`) vs full-width modal dialog (`< 840.dp`) | **RESOLVED** (`OwnerProfileDirectoryTab.kt` + Tablet/Phone tests) |
| 18 | Owner could only toggle `customer_insights`, not all features | Added granular `Switch` matrix for all 8 `FeatureKey` items in `OwnerProfileInspectorPane` | **RESOLVED** (`OwnerProfileInspectorPane`) |
| 19 | Time-bound trial feature unlocks lacked expiration | Added `expiresAtEpochMs` to `FeatureEntitlementItem`, Room v4, `FeatureAccessPolicy`, and 7d/30d selector | **RESOLVED** (Exact boundary `nowMs >= expiresAtEpochMs` PASS) |
| 20 | Wholesaler monthly fee payments lacked immutable ledger receipts | Added `wholesaler_payments` Room table + `wholesalerPayments` Firestore collection + Receipt dialog | **RESOLVED** (Emulator Test 13 + ViewModel test PASS) |
| 21 | Wholesaler approvals lacked historical audit records | Added `wholesaler_approvals` table/collection + inline history list in Inspector | **RESOLVED** (`OwnerProfileInspectorPane`) |
| 22 | Wholesaler fee expiry didn't auto-gate marketplace/quotes | Enforced `WHOLESALER_FEE_EXPIRED` in `FeatureAccessPolicy` (`nowMs >= subscriptionExpiresAtEpochMs`) | **RESOLVED** (`FeatureAccessPolicy` test PASS) |
| 23 | Suspending accounts allowed without reason or left features unlocked | Mandatory reason check in UI/repo + `ACCOUNT_SUSPENDED` override in `FeatureAccessPolicy` | **RESOLVED** (`FeatureAccessPolicy` & Inspector) |
| 24 | Tickets tab lacked status filters, KMR/KMW metadata & resolution action | Added `ALL`/`OPEN`/`REPLIED`/`RESOLVED` FilterChips, metadata chips, and `"Mark Resolved"` button | **RESOLVED** (`OwnerControlCenterScreen.kt` & ViewModel test) |
| 25 | Owner Config lacked toggles to enable/disable verification requirement globally | Added `retailerRequireVerification` and `wholesalerRequireVerification` toggles in Config Tab | **RESOLVED** (`OwnerGovernancePanels.kt`) |
| 26 | Unclear Auth Login vs Account Creation UX and heavy intro | Redesigned `AuthScreen` with skippable reduced-motion hero + distinct Login / Create Account Google buttons | **RESOLVED** (`GoogleSignInHelper.kt` + UI test PASS) |
| 27 | Room v3 users risked crash on schema upgrade | Implemented `MIGRATION_3_4` preserving all v1–v3 rows and adding Phase 6 columns/tables | **RESOLVED** (`v1->v4` & `v3->v4` Robolectric tests PASS) |
| 28 | Live Cloud Functions deployment & physical device E2E test | Requires live Firebase project deploy (`firebase deploy`) & physical Android device (`adb` unavailable in sandbox) | **EXTERNAL BLOCKER** (Code ready & locally verified) |
