# PHASE 5 AUTH AND OWNER PORTAL VERIFICATION
**Package:** `com.aistudio.karobarmanager.km749x`  
**Owner Bootstrap Account:** `mypvtworkspace@gmail.com` (`email_verified == true`)

---

## 1. Google Sign-In & Session Lifecycle Verification

- **Credential Manager Implementation (`GoogleSignInHelper.kt` & `MainActivity.kt`):**
  - Uses Jetpack `CredentialManager` with `GetSignInWithGoogleOption` paired with `FirebaseAuth` (`signInWithCredential`).
  - Zero usage of anonymous authentication (`signInAnonymously` verified `0` matches by security grep).
  - On sign-in, `MainSessionViewModel` runs `ensureUserProfileAndAdminBootstrap(uid, email, displayName)`:
    - Safely upserts `users/{uid}` via `SetOptions.merge()` (avoiding `NOT_FOUND` update exceptions) and caches profile locally in Room `user_profiles`.
    - For `mypvtworkspace@gmail.com`, provisions `/admins/{uid}` (`grantedAt: serverTimestamp()`) and caches `isOwnerAdminCached`.
    - On transient offline failure during startup, queues `USER_PROFILE` into `pending_sync_ops` so onboarding and offline dashboards never deadlock.
- **Registration State Machine (`RegistrationStateMachine.kt`):**
  - Deterministically maps `UNAUTHENTICATED -> USER_PROFILE_PENDING -> BUSINESS_REGISTRATION_PENDING -> OWNER_REVIEW_REQUIRED (pending Wholesaler) -> DASHBOARD_OPERATIONAL (active Retailer / approved Wholesaler)`.
  - Verified by `Phase5EndToEndWorkflowRobolectricTest.registration state machine transitions cleanly across retailer and wholesaler lifecycle` (**PASS**).
- **Physical Sign-In Caveat (`NOT RUN`):** Live Google Sign-In credential picker requires Google Play Services and registered OAuth/SHA-1/SHA-256 keys on a physical Android device; this interactive step is `NOT RUN` in the container.

---

## 2. Owner Portal Security & Authorization Verification

- **Firestore Security Rules (`firestore.rules`):**
  - `isBootstrappedAdmin()` strictly enforces `request.auth != null && request.auth.token.email_verified == true && request.auth.token.email == 'mypvtworkspace@gmail.com'`.
  - Unverified emails attempting to spoof `mypvtworkspace@gmail.com` are rejected (`PERMISSION_DENIED`).
  - Non-admin users attempting to write `/admins/{uid}`, `/businesses/{id}/entitlements`, `/platformConfig/settings`, `/announcements`, `/ownerMessages`, `/adPayments`, or `/ownerAuditLogs` are rejected.
  - Verified via Firebase Firestore Emulator (`127.0.0.1:8085`): **Tests 1, 2, 3, 6, 8, 9, 10 PASS** (`10/10` total suite PASS).
  - Rules are **already deployed** to project `gen-lang-client-0970634676`.

---

## 3. Owner Control Center Functional Integration

- **Tabs Verified (`OwnerControlCenterScreen.kt` & `OwnerGovernancePanels.kt`):**
  1. **Wholesalers / Approvals:** Approve/suspend/block wholesalers (`updateBusinessApprovalOrStatus`) atomically across `businesses/{id}`, `publicWholesalers/{id}`, `ownerAuditLogs`, and `notificationEvents`.
  2. **Businesses & Entitlements:** Grant/revoke `customer_insights` entitlement + manage wholesaler subscriptions (`updateWholesalerSubscription`).
  3. **Sponsors:** Review sponsor applications (`APPROVED`, `CHANGES_REQUESTED`, `REJECTED`) with owner note, audit log, and user notification.
  4. **Ads & Cash Ledger:** 3-step verified gate (`Approve` -> `Confirm Manual Cash` writing immutable `adPayments` receipt -> `Schedule & Activate` with placement, dates, daily hours in `Asia/Karachi`, priority `1..10`, and frequency cap `1..100`).
  5. **Promotions:** Verify legacy promotion requests with audit logging.
  6. **Notices & Inbox:** Publish 1–3 day Announcements (`ALL`/`RETAILERS`/`WHOLESALERS`), withdraw announcements, and send persistent Direct/Broadcast Owner Messages.
  7. **Support Tickets:** Reply to user tickets with audit trail.
  8. **Platform Config (`OwnerPlatformConfigTab`):** Versioned settings (`configurationVersion` auto-incrementing), feature flags (registration, retailer, wholesaler, sponsorship, global/placement/format ads, AI advisor, customer insights gate), pricing, sync interval (`5..180m`), and sync batch limit (`10..200`).
  9. **Audit Logs:** Immutable read-only audit trail (`allow update, delete: if false`).
- **Stream Error Surfacing & Retry:**
  - `MarketplaceAndOwnerRepository.observeOwnerStreamErrors()` feeds `OwnerViewModel.uiState.errorState` and renders an explicit Retry action (`owner_retry_load_button`).
  - Access denial / retry verified by `Phase5EndToEndWorkflowRobolectricTest` (**PASS**).

---

## 4. Non-Negotiable Unread Owner Message Retention Verification

- **Database / DAO:** `cleanupExpiredReadMessagesOnly(nowMs)` deletes **only** `readStatus = 'READ' AND expiresAtEpochMs > 0 AND expiresAtEpochMs <= :nowMs`.
- **Per-User Broadcast Isolation (`message_receipts`):** Reading a broadcast message inserts a receipt under `users/{uid}/messageReceipts/{msgId}` without mutating or expiring the message for other users.
- **Rules (`firestore.rules` L789):** `allow delete: if isAdmin() && existing().readStatus == 'READ' && existing().readAtEpochMs > 0;` — UNREAD messages cannot be deleted even by an admin.
- **Cloud Functions (`functions/index.js`):** `enforceOwnerMessageUnreadRetention` restores `deletedAtEpochMs: 0` if mutated; `cleanupExpiredReadOwnerMessages` skips any non-READ message (`functions/index.test.js` Tests 1 & 2 **PASS**).
- **Robolectric Restart Test (`Phase5EndToEndWorkflowRobolectricTest`):** 10-hour-old expired UNREAD message survived cleanup, database close, and reopen intact until explicitly marked READ (**PASS**).
