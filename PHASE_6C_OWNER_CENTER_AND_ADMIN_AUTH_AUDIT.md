# KAROBAR MANAGER — PHASE 6C: OWNER CONTROL CENTER & DUAL-ADMIN AUTHENTICATION AUDIT

**Authorized Owner Google Sign-In Accounts:**
1. `mypvtworkspace@gmail.com`
2. `zk0967518@gmail.com`

**Secret Hygiene Policy:** Zero passwords, secrets, or tokens stored in code, resources, `.env`, APK, logs, or documentation. Owner authentication uses Google Sign-In via Jetpack `CredentialManager` exclusively.

---

## 1. Dual-Admin Authorization & Revocation Architecture

- **Repository Layer (`BusinessFirestoreRepository.kt`):**
  - Expanded `BOOTSTRAP_OWNER_EMAILS` to both `mypvtworkspace@gmail.com` and `zk0967518@gmail.com`.
  - Requires `auth.currentUser?.isEmailVerified == true` for email bootstrap fallback AND checks Firebase custom claim `admin == true`.
  - Checks `/admins/{uid}` document `status`: explicit `"REVOKED"` or `"SUSPENDED"` denies Owner access even for bootstrap email addresses and clears cached local admin flags (`PERMISSION_DENIED` also clears cached `isOwnerAdminCached = false`).
  - Preserves existing admin document `status` during `ensureUserProfileAndAdminBootstrap` so revoked accounts cannot self-reinstate.

- **Security Rules (`firestore.rules`):**
  - Enforces server-side matching rules: `isAdmin()` validates `('admin' in request.auth.token && request.auth.token.admin == true)` or active verified bootstrap email while explicitly denying `/admins/{uid}` with `status == 'REVOKED'` or `'SUSPENDED'`.
  - **Verification:** **PASS** (Firestore Emulator Test 11 verifies both bootstrap admins, custom claims, and explicit revocation denial).

---

## 2. Owner Control Center Reliability & Performance Fixes

| Area | Fix Implemented | Verification |
|---|---|---|
| Overview KPIs (`OwnerViewModel.kt`) | Enabled `loadSponsorsTrigger = true` and `loadAdsTrigger = true` so Overview KPIs (`activeAds`, `pendingSponsors`, `adPayments`) render immediately alongside Room-cached core state, while keeping Tickets (Tab 5), Audit Logs (Tab 6), and Config History (Tab 7) lazy-loaded until selected | **PASS** (`Phase3PerformanceBenchmarkTest` + `Phase6EndToEndAuditTest`) |
| Stream Resilience (`MarketplaceAndOwnerRepository.kt`) | Added `onErrorEmitLastCached` on Owner streams so transient network errors surface via `observeOwnerStreamErrors()` without wiping cached Owner lists | **PASS** |
| Double-Tap Lock & Error Recovery (`OwnerViewModel.kt`) | Added `launchGuarded` (`_isBusy` lock with `try/finally`) across all Owner mutations and gated action buttons via `enabled = !isBusy` in `OwnerControlCenterScreen.kt` | **PASS** (`Phase6EndToEndAuditTest`) |
| Input Preservation (`OwnerControlCenterScreen.kt` + `OwnerViewModel.kt`) | Banner and Inbox forms clear fields strictly inside `onSuccess` callbacks (never on failure) so Owners never lose typed notices on network timeout | **PASS** (`Phase6EndToEndAuditTest`) |
| Versioned Config & Rollback (`MarketplaceAndOwnerRepository.kt`, `OwnerGovernancePanels.kt`) | `updatePlatformSettings` runs inside `db.runTransaction`, atomically persisting `platformConfig/settings`, immutable `platformConfigHistory/v{N}`, and `ownerAuditLogs`; added **Configuration History & Rollback** UI with confirmation dialog (`rollback_config_v{N}`, `confirm_rollback_button`) | **PASS** (`Phase6EndToEndAuditTest` + Firestore Emulator Test 11) |
