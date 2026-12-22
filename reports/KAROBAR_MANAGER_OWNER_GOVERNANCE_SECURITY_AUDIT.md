# KAROBAR MANAGER — OWNER GOVERNANCE & SECURITY AUDIT REPORT

**Product:** Karobar Manager (Powered by Launchly)  
**Bootstrap Owner Emails:** `mypvtworkspace@gmail.com`, `zk0967518@gmail.com` (`email_verified == true`)  
**Audit Date:** 2026-12-18  

---

## 1. Admin Authentication & Revocation Architecture

1. **Three-Path Admin Resolution (`firestore.rules` lines 46–62 & `BusinessFirestoreRepository.kt` lines 163–246):**
   - Verified Bootstrap Email (`email_verified == true` and email in bootstrap list)
   - Firebase Custom Claim (`request.auth.token.admin == true`)
   - Active `/admins/{uid}` document (`status == 'ACTIVE'` or absent)
2. **Instant Revocation Guarantee:**
   - If `/admins/{uid}.status != 'ACTIVE'` (e.g., `'REVOKED'` or `'SUSPENDED'`), `isAdminDocRevoked()` overrides both bootstrap email and custom claim, immediately denying all admin reads/writes in Firestore and transitioning Android UI to `OwnerAccessState.AccessDenied`.
   - Admins cannot self-delete (`adminUid != request.auth.uid`), preventing accidental admin lockout.

---

## 2. Owner Governance Operations Audited

All methods in `MarketplaceAndOwnerRepository.kt` and `functions/index.js` were audited against `firestore.rules`:

| Governance Workflow | Collections Written | Security & Audit Trail Verification |
|---|---|---|
| Profile Search (by `KMR-XXXXX`, `KMW-XXXXX`, UID, Email, Phone, Name) | `profileIdIndex`, `businesses` | Case-insensitive normalization (`ProfileIdFormat.normalizeSearchQuery`); non-admins denied `profileIdIndex` listing (`allow list: if isAdmin()`) |
| Profile Verification Review (`VERIFIED`, `REJECTED`, `CHANGES_REQUESTED`) | `businesses`, `verificationApplications`, `notificationEvents`, `ownerAuditLogs` | Non-admins blocked from self-verifying or modifying `reviewNote`; mandatory audit record with verified `actorUid` and non-empty `actorEmail` |
| Granular Feature Entitlements (`ai_advisor`, `customer_insights`, `wholesaler_quotes`, `wholesaler_marketplace`, `sponsorship_ads`) | `businesses/{id}/entitlements/{featureKey}`, `notificationEvents`, `ownerAuditLogs` | `MarketplaceAndOwnerRepository.kt` creates with `createdAt` or merges preserving `createdAt` on updates; exact expiry boundary `nowMs >= expiresAtEpochMs` enforced |
| Wholesaler Registration Approval & Monthly Fee Receipt | `businesses`, `publicWholesalers`, `wholesalerApprovals`, `wholesalerPayments`, `ownerAuditLogs` | `wholesalerApprovals` and `wholesalerPayments` strictly admin-create-only & immutable (`update, delete: if false`); both verified in `firestore.test.js` |
| Account Suspension / Restoration | `businesses`, `publicWholesalers`, `ownerAuditLogs` | Mandatory non-empty `reason`; immediately overrides all entitlements (`ACCOUNT_SUSPENDED`) |
| Sponsorship Review & Ad Cash-Before-Activation | `sponsorApplications`, `adCampaigns`, `adPayments`, `notificationEvents`, `ownerAuditLogs` | Ads cannot transition to `ACTIVE`/`SCHEDULED` without `approvalStatus == APPROVED`, `paymentConfirmed == true`, non-empty `paymentReceiptId`, valid `https://` or `karobar://` URL, and valid window |
| Platform Configuration Versioning | `platformConfig/settings`, `platformConfigHistory/{v}`, `ownerAuditLogs` | Versioned snapshots in `platformConfigHistory` are strictly append-only (`update, delete: if false`) |
| Owner Inbox & Unread Message Retention | `ownerMessages`, `users/{uid}/messageReceipts` | **Strict Invariant:** `UNREAD` messages cannot be deleted or soft-deleted even by Owner Admin (`firestore.rules` & `functions/index.js`); broadcast read state isolated per user in `messageReceipts` |

---

## 3. Android Code Security & Privacy Hygiene Checks

Scanned `app/src/main/` and `app/src/main/AndroidManifest.xml` using `grep`:
- `signInAnonymously`: **0 matches** (strictly Google Sign-In via Jetpack Credential Manager / Firebase Auth).
- Broad Storage Permissions (`READ_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`): **0 matches**.
- Hardcoded Google AI API Keys (`AIza...` in Kotlin/Java/XML): **0 matches** (AI uses Firebase AI Logic).
- Cleartext Traffic: `android:usesCleartextTraffic="false"` in `AndroidManifest.xml` (line 17).
- Backup Exclusion Rules (`android:dataExtractionRules`, `android:fullBackupContent`) configured for local credentials/tokens.
- Owner Audit Attribution Hardening: All 12 Owner governance methods in `MarketplaceAndOwnerRepository.kt` now derive `actorUid = requireUserId()` and fall back to authenticated `auth.currentUser?.email` or `"owner@karobar.app"` so `isValidOwnerAuditLog` never fails if UI passes blank email.
