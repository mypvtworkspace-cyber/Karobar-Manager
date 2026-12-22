# PHASE 2 — SECURITY AND AUTHORIZATION AUDIT

**Project:** Karobar Manager (`com.aistudio.karobarmanager.km749x`)
**Database Target:** `ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b` (Firestore Project `gen-lang-client-0970634676`)
**Audit Date:** 2026-12-12

---

## 1. Security Architecture & Trust Boundary Summary

Karobar Manager enforces a **zero-trust client** model: UI visibility checks (`isOwnerAdmin`, `hasCustomerInsightsAccess`, `BusinessType.WHOLESALER` tabs) exist strictly for UX and are independently re-enforced server-side inside `firestore.rules` (616 lines, deployed live via `DeployRules` RPC).

| Trust Domain | Client Guard (UX) | Server / Database Guard (`firestore.rules` & Room) | Verification Status |
|---|---|---|---|
| **Unauthenticated Traffic** | `MainActivity` gates `KarobarAppRoot` behind `Firebase.auth.currentUser != null` via Credential Manager (`GetSignInWithGoogleOption`). | Global catch-all `match /{document=**} { allow read, write: if false; }`; every collection helper requires `request.auth != null`. | **PASS** (`firestore.test.js` #1) |
| **User & Operational Data Isolation** | `OperationsSyncRepository.requireUserId()` asserts `auth.currentUser.uid == userId`; Room queries scope by `businessId`. | `users/{userId}` and all 8 subcollections (`products`, `customers`, `suppliers`, `sales`, `purchases`, `ledgerEntries`, `inventoryMovements`, `expenses`) check `isOwner(userId)` or `isAdmin()`, immutable `userId`/`businessId`/`createdAt`. | **PASS** (`firestore.test.js` #2, #5) |
| **Owner Control Center & Admin Bootstrap** | `MoreHubSettingsScreen` only shows Owner link when `isOwnerAdmin`; `OwnerControlCenterScreen` fail-closes if `!isOwnerAdmin`. | `isAdmin()` checks `(request.auth.token.email_verified == true && request.auth.token.email == 'mypvtworkspace@gmail.com') || exists(.../admins/$(request.auth.uid))`. Arbitrary users cannot self-create `/admins/{uid}`. | **PASS** (`firestore.test.js` #3) |
| **Email Spoofing Prevention** | Never uses email alone as proof without `isEmailVerified`. | `isBootstrappedAdmin()` explicitly requires BOTH `request.auth.token.email_verified == true` AND exact email match. Verified unverified-token rejection test. | **PASS** (`firestore.test.js` #3) |
| **Feature Entitlements (`customer_insights`)** | `CustomerInsightsScreen` shows locked notice + Contact Owner button when `!hasCustomerInsightsAccess`. | `businesses/{businessId}/entitlements/{featureKey}` allows `create`, `update`, `delete` ONLY for `isAdmin()`. Merchants have read-only access to their own business entitlement docs. | **PASS** (`firestore.test.js` #3) |
| **Wholesaler Onboarding & Approval** | `WelcomeOnboardingScreen` starts wholesalers in `PENDING_APPROVAL` and renders Urdu pending-approval banner. | `businesses` & `publicWholesalers` `create` rules force `RETAILER -> ACTIVE` and `WHOLESALER -> PENDING_APPROVAL` with `ratingAvg == 0`, `ratingCount == 0`, `sponsoredUntilEpochMs == 0`, `subscriptionStatus == 'NONE'`. | **PASS** (`firestore.test.js` #4) |
| **Anti-Self-Rating & Sponsorship Fraud** | `RoleAndEntitlementPolicy.canRateWholesaler` rejects `wholesaler.ownerUid == reviewerUid`; `MarketplaceViewModel` blocks submission. | `publicWholesalers/{id}/ratings/{reviewerUid}` checks `ownerUid != reviewerUid` and `approvalStatus == 'APPROVED'`; aggregate updates on parent doc require atomic `existsAfter(...)` of the caller's rating doc and restrict diff keys to `['ratingAvg', 'ratingCount', 'updatedAt']`. | **PASS** (`firestore.test.js` #4) |
| **Financial Immutability & Duplicate Sale Defense** | `PosCartState.clientRequestId` (UUID); `KarobarDatabase` enforces `@Index(["clientRequestId"], unique = true)`. | `ledgerEntries`, `inventoryMovements`, `expenses`: `allow update, delete: if false`. `sales` & `purchases`: `allow delete: if false`; `update` restricted solely to `COMPLETED -> RETURNED/CANCELLED` with immutable `totalPaisa`/`userId`/`businessId`. | **PASS** (`firestore.test.js` #5, `RoomAndUiIntegrationRobolectricTest`) |
| **Promotions & 3-Day Announcement Cap** | `AnnouncementPolicy.THREE_DAYS_MS = 259_200_000L` clamps UI/domain duration to `1..3` days. | `promotions` force `PENDING_PAYMENT_VERIFICATION` on create; only `isAdmin()` can activate. `announcements` `isValidAnnouncement()` validates `(expiresAtEpochMs - publishedAtEpochMs) <= 259200000`. | **PASS** (`firestore.test.js` #6) |
| **AI Business Advisor Isolation & Grounding** | `FirebaseAiAdvisorRepository` builds prompt strictly from active business's `DashboardSummary` and top 8 low-stock products; system instruction prohibits fabricating metrics or exposing customer names/phones. | Uses `Firebase.ai.generativeModel(...)` authenticated with App Check (`PlayIntegrityAppCheckProviderFactory` release / `DebugAppCheckProviderFactory` debug) instead of hardcoded API keys. | **PASS** (Static + code audit; live Gemini response **NOT RUN** in offline container) |
| **Media & Storage Least Privilege** | Uses Android Photo Picker (`PickVisualMedia`). | Zero storage read permissions (`READ_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`) declared in `AndroidManifest.xml` (only `INTERNET`). | **PASS** |

---

## 2. Cryptographic & Key Management Verification

- **`google-services.json`:** Provisioned via Firebase Management RPC (`ProvisionFirebase`).
- **Gemini AI Access:** Uses Firebase AI Logic (`Firebase.ai`), NOT `.env` / hardcoded `BuildConfig.GEMINI_API_KEY`.
- **Android Keystore:** `debug.keystore.base64` and `app/build.gradle.kts` `signingConfigs` untouched; `my-upload-key.jks` is not bundled in the repository and must be supplied by the release owner before Play upload (`BLOCKED` for signed release binary).
- **Firebase App Check (`AppCheckInit.kt`):**
  - Debug builds install `DebugAppCheckProviderFactory` (owner should register emulator/device debug token in Firebase Console if App Check enforcement is toggled on).
  - Release builds install `PlayIntegrityAppCheckProviderFactory` (owner must register release SHA-1 and SHA-256 fingerprints in Firebase Console).

---

## 3. Emulator Security Test Matrix (`firestore.test.js`)

Executed against live Firestore Emulator (`127.0.0.1:8085`) with loaded `firestore.rules`:

| Test # | Scenario Tested | Expected Result | Actual Result |
|---|---|---|---|
| 1 | Unauthenticated read/write across `businesses`, `publicWholesalers`, `users`, `announcements` | Denied (`PERMISSION_DENIED`) | **PASS** (962ms) |
| 2 | User profile creation, cross-user read/write isolation, immutable `uid` | Cross-user denied; owner valid write succeeds | **PASS** (324ms) |
| 3 | Unverified email spoofing `mypvtworkspace@gmail.com`, privilege escalation on `/admins` & `/entitlements` | Denied; verified bootstrap admin succeeds | **PASS** (303ms) |
| 4 | Wholesaler forced to `PENDING_APPROVAL`, client cannot self-approve/set sponsorship or self-rate | Denied; legitimate retailer rating + batch aggregate allowed | **PASS** (370ms) |
| 5 | Financial immutability: sale total edit/delete denied, ledger edit/delete denied, `COMPLETED -> RETURNED` allowed | Verified | **PASS** (220ms) |
| 6 | Non-admin cannot create `ACTIVE` promo or publish announcement > 3 days; admin > 3 days also rejected | Verified | **PASS** (252ms) |

**Result:** `6 / 6 PASS` (Total suite duration: `3309 ms`).

---

## 4. Residual Security Risks & Required Owner Actions

1. **Physical Device App Check & Google Sign-In SHA Fingerprints (`OWNER ACTION REQUIRED`):**
   - Before distributing debug/release APKs to physical devices, register the keystore SHA-1/SHA-256 in Firebase Console and register the debug App Check secret token if App Check enforcement is enabled for Firestore / Firebase AI Logic.
2. **Release Keystore (`OWNER ACTION REQUIRED`):**
   - Provide `my-upload-key.jks` and `KEYSTORE_PATH`/`STORE_PASSWORD`/`KEY_PASSWORD` environment variables in CI/release builds.
3. **Production Firestore Composite Indexes:**
   - Monitor Firebase Console logs on first live multi-collection queries (`whereEqualTo("businessId", ...)`, `whereEqualTo("status", "ACTIVE")`) for any auto-suggested composite index links if future `orderBy` clauses are added server-side.
4. **Manual Payment Proof Verification:**
   - No automated jazzCash/EasyPaisa/Stripe gateway is integrated; subscription and sponsorship upgrades accurately remain `PENDING_PAYMENT_VERIFICATION` until verified manually in Owner Control Center with a mandatory audit reason.
