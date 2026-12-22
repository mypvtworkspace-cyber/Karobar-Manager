# KAROBAR MANAGER — PHASE 6 ARCHITECTURE & DATABASE CONTRACT

**Application:** Karobar Manager (`com.aistudio.karobarmanager.km749x`)  
**Namespace:** `com.example`  
**Firestore Named Database:** `ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`  
**Firebase Project:** `gen-lang-client-09counter-managed` (via `google-services.json` -> `gen-lang-client-0970634676`)  
**Status Legend Used Across All Diagrams:**
- `[Implemented]` — Coded in repository/backend/UI and verifiable by local tests/compiler.
- `[Partially Implemented]` — Code and unit tests written locally, but live cloud deployment/external runtime activation depends on external environment prerequisites (e.g. Firebase CLI auth / FCM server key / physical device).
- `[Proposed]` — Architectural extension / future operational pipeline not yet wired to external infrastructure.

---

## 1. Integrated System Architecture Diagrams

### Diagram 1 — Application Architecture

```mermaid
flowchart TB
    subgraph AndroidClient["Karobar Manager Android App [Implemented]"]
        UI["Jetpack Compose Material 3 UI<br/>(Intro/Auth, Onboarding, My Profile, Portals, Owner Center)<br/>[Implemented]"]
        VM["ViewModels + StateFlow<br/>(MainSessionViewModel, OperationsViewModel, MarketplaceViewModel, OwnerViewModel, AiAdvisorViewModel)<br/>[Implemented]"]
        Domain["Domain Rules & Policies<br/>(FeatureAccessPolicy, ProfileIdFormat, RegistrationStateMachine, AdDeliveryEngine, WholesalerRankingPolicy)<br/>[Implemented]"]
        Repo["Offline-First Repositories<br/>(BusinessFirestoreRepository, OperationsSyncRepository, MarketplaceAndOwnerRepository, UserPreferencesRepository)<br/>[Implemented]"]
        Room["Room SQLite Database v4 + MIGRATION_3_4<br/>(Entities + PendingSyncOp Outbox)<br/>[Implemented]"]
        WM["WorkManager (KarobarSyncWorker)<br/>[Implemented]"]
    end

    subgraph FirebasePlatform["Firebase Backend & Services"]
        Auth["Firebase Authentication<br/>(Google Sign-In / CredentialManager ONLY)<br/>[Implemented]"]
        AppCheck["Firebase App Check<br/>[Implemented]"]
        Firestore["Cloud Firestore Named DB<br/>(Permanent Profiles, KMR/KMW Counters & Index, Entitlements, Ledgers, Audit)<br/>[Implemented]"]
        Rules["Firestore Security Rules<br/>(Immutable KMR/KMW, Zero-Trust Admin Checks, Entitlement Guards)<br/>[Implemented]"]
        CF["Cloud Functions (functions/index.js)<br/>(Atomic KMR/KMW Provisioning, Search, Review, Fee, Entitlements)<br/>[Partially Implemented - Local Code & Tests; Deployment Pending CLI Auth]"]
        FCM["Firebase Cloud Messaging Relay<br/>[Proposed / Partially Implemented via notificationEvents]"]
        Storage["Firebase Storage / Android Photo Picker URIs<br/>[Partially Implemented - Photo Picker URIs Stored; Cloud Storage Bucket Rules Proposed]"]
    end

    UI --> VM --> Domain
    VM --> Repo
    Repo <--> Room
    WM --> Repo
    Auth --> Repo
    AppCheck --> Firestore
    Repo <--> Firestore
    Firestore --> Rules
    CF <--> Firestore
    CF -.-> FCM
    UI -. Photo Picker .-> Storage
```

---

### Diagram 2 — Authentication and Account Provisioning

```mermaid
sequenceDiagram
    autonumber
    participant User
    participant IntroAuth as Intro + AuthScreen (Compose) [Implemented]
    participant CM as Jetpack CredentialManager [Implemented]
    participant FAuth as Firebase Auth [Implemented]
    participant BRepo as BusinessFirestoreRepository [Implemented]
    participant CF as Cloud Function / Guarded Tx [Implemented/Partially Implemented]
    participant FS as Firestore (users, businesses, profileIdIndex) [Implemented]
    participant Room as Room DB v4 [Implemented]

    User->>IntroAuth: Views lightweight animated welcome<br/>Taps "Login with Google" or "Create Account with Google"
    IntroAuth->>CM: GetSignInWithGoogleOption / GetGoogleIdOption
    CM-->>IntroAuth: GoogleIdTokenCredential
    IntroAuth->>FAuth: signInWithCredential(GoogleAuthProvider)
    FAuth-->>IntroAuth: FirebaseUser (uid, email, displayName)
    Note over IntroAuth,Room: Same Firebase UID preserved across logins, reinstalls, recovery
    IntroAuth->>BRepo: Observe / Reconcile users/{uid} & businesses(ownerUid==uid)
    BRepo->>FS: Fetch existing UserProfile & Businesses
    alt Existing Business Found
        FS-->>BRepo: Existing BusinessProfile + permanent KMR-/KMW- ID
        BRepo->>Room: Upsert local cache & restore session
    else New Account / Create Business
        BRepo->>CF: Atomic provision request (RETAILER or WHOLESALER)
        CF->>FS: Run Transaction (Counter + profileIdIndex + business + notificationEvent)
        FS-->>BRepo: BusinessProfile with permanent KMR-XXXXX / KMW-XXXXX + PENDING verification
        BRepo->>Room: Persist profile & initial notification
    end
```

---

### Diagram 3 — KMR / KMW ID Allocation (Atomic & Idempotent)

```mermaid
flowchart TD
    Start(["User Submits Business Registration [Implemented]"]) --> CheckAuth{"Authenticated Firebase UID? [Implemented]"}
    CheckAuth -- No --> FailAuth(["Reject: Unauthenticated"])
    CheckAuth -- Yes --> CheckLock{"Existing lock in profileProvisioningLocks/{uid}_{TYPE}? [Implemented]"}
    CheckLock -- Yes --> Recover["Idempotent Recovery: Return existing businessId & permanent KMR-/KMW- ID [Implemented]"]
    CheckLock -- No --> TypeSwitch{"Account Type? [Implemented]"}
    TypeSwitch -- RETAILER --> CounterR["Transaction: Read/Increment profileIdCounters/retailer (prefix=KMR, nextSeq+1) [Implemented]"]
    TypeSwitch -- WHOLESALER --> CounterW["Transaction: Read/Increment profileIdCounters/wholesaler (prefix=KMW, nextSeq+1) [Implemented]"]
    CounterR --> FormatR["Format KMR-XXXXX (zero-padded 5+ digits) [Implemented]"]
    CounterW --> FormatW["Format KMW-XXXXX (zero-padded 5+ digits) [Implemented]"]
    FormatR --> WriteIdx["Write immutable profileIdIndex/{profileId} + businesses/{businessId} (verificationStatus=PENDING, ownerFeaturesUnlocked=false) + users/{uid} + notificationEvents + ownerAuditLogs [Implemented]"]
    FormatW --> WriteIdx
    WriteIdx --> Return["Return Permanent Profile ID to Android & Room [Implemented]"]
    Return --> OfflineNote{"Device Offline During Registration? [Implemented]"}
    OfflineNote -- Yes --> PendingLocal["Queue BUSINESS op in Room PendingSyncOp; UI displays 'Pending Server ID Allocation' until sync allocates permanent KMR-/KMW- [Implemented]"]
    OfflineNote -- No --> ProfileReady["My Profile Screen Immediately Displays KMR-/KMW- ID [Implemented]"]
```

---

### Diagram 4 — Verification and Feature Authorization

```mermaid
flowchart LR
    Action(["User Taps Protected Feature<br/>(Insights, AI Advisor, Marketplace, Enquire, Promote/Ads) [Implemented]"]) --> Eval["FeatureAccessPolicy.evaluate() [Implemented]"]
    Eval --> CheckSusp{"Account SUSPENDED or BLOCKED? [Implemented]"}
    CheckSusp -- Yes --> DeniedSusp["Lock: Account Suspended (Show Reason + Contact Owner) [Implemented]"]
    CheckSusp -- No --> CheckExplicit{"Explicit Owner Entitlement in businesses/{id}/entitlements/{key}? [Implemented]"}
    CheckExplicit -- "enabled=true & not expired" --> Allowed(["Feature Unlocked & Accessible [Implemented]"])
    CheckExplicit -- "enabled=false explicitly" --> DeniedOwner["Lock: Restricted by Owner [Implemented]"]
    CheckExplicit -- "No override" --> CheckVer{"verificationStatus == VERIFIED<br/>& BusinessStatus ACTIVE/APPROVED? [Implemented]"}
    CheckVer -- No --> DeniedVer["Show FeatureAccessGateDialog (EN/UR)<br/>+ View My Profile + Contact Owner [Implemented]"]
    CheckVer -- Yes --> CheckWholesaler{"Wholesaler Marketplace/Promote Feature? [Implemented]"}
    CheckWholesaler -- No --> Allowed
    CheckWholesaler -- Yes --> CheckSub{"Manual Access Fee Active & Unexpired? [Implemented]"}
    CheckSub -- Yes --> Allowed
    CheckSub -- No --> DeniedFee["Lock: Manual Access Fee Required / Expired<br/>+ View My Profile + Contact Owner [Implemented]"]
    DeniedVer --> Ticket["Contact Owner launches WhatsApp/Email if configured,<br/>OR persists supportTickets/{id} with profileId, uid, businessId, timestamp [Implemented]"]
```

---

### Diagram 5 — Owner Control Center Administrative Workflows

```mermaid
flowchart TB
    Owner(["Platform Owner (mypvtworkspace@gmail.com / zk0967518@gmail.com / admins/{uid}) [Implemented]"]) --> Search["Unified Profile Search Panel [Implemented]<br/>Search by KMR-XXXXX, KMW-XXXXX, UID, Name, Email, Phone<br/>Filter: ALL | RETAILER | WHOLESALER | PENDING | VERIFIED | SUSPENDED | EXPIRED_FEE"]
    Search --> Detail["Unified Account Detail Drawer / Two-Pane View [Implemented]"]
    Detail --> Act1["Verification Decision<br/>Approve (VERIFIED) / Reject / Request Changes + Reason<br/>Writes verificationApplications + businesses + notificationEvents + ownerAuditLogs [Implemented]"]
    Detail --> Act2["Granular Feature Entitlements<br/>Toggle per featureKey + Optional Expiry + Note<br/>Writes businesses/{id}/entitlements/{key} + notificationEvents + ownerAuditLogs [Implemented]"]
    Detail --> Act3["Wholesaler Approval & Manual Fee<br/>Approve/Reject Wholesaler + Record PKR Fee Receipt + Expiry<br/>Writes wholesalerApprovals + wholesalerPayments + businesses + publicWholesalers [Implemented]"]
    Detail --> Act4["Account Governance & Messaging<br/>Suspend / Restore (Mandatory Reason) + Direct Owner Message<br/>Writes businesses + ownerMessages + ownerAuditLogs [Implemented]"]
    Owner --> OtherTabs["Other Owner Tabs [Implemented]<br/>Sponsor/Ads Approvals & Cash Receipts | Announcements | Support Tickets (Filter OPEN/REPLIED/RESOLVED) | Config Version Rollback | Immutable Audit Logs"]
```

---

### Diagram 6 — Wholesaler Fee and Entitlement Lifecycle

```mermaid
stateDiagram-v2
    [*] --> RegisteredPending: Business created -> KMW-XXXXX allocated [Implemented]
    RegisteredPending --> ProfileVerified: Owner verifies profile (verificationStatus=VERIFIED) [Implemented]
    RegisteredPending --> RejectedOrChanges: Owner rejects or requests evidence [Implemented]
    RejectedOrChanges --> RegisteredPending: Wholesaler resubmits evidence via My Profile [Implemented]
    ProfileVerified --> DirectoryApproved: Owner records approval in wholesalerApprovals & publicWholesalers [Implemented]
    DirectoryApproved --> ActivePaidAccess: Owner records manual cash/bank fee in wholesalerPayments (ACTIVE + expiresAtEpochMs) [Implemented]
    ActivePaidAccess --> FeeExpired: Clock passes expiresAtEpochMs [Implemented]
    FeeExpired --> ActivePaidAccess: Owner logs renewal manual payment receipt [Implemented]
    ActivePaidAccess --> Suspended: Owner suspends with audit reason [Implemented]
    Suspended --> DirectoryApproved: Owner restores account with audit reason [Implemented]
```

---

### Diagram 7 — Sponsor and Advertising Lifecycle

```mermaid
flowchart LR
    SubmitSponsor["Wholesaler/Business Submits Sponsor Application<br/>(sponsorApplications/{id}) [Implemented]"] --> OwnerReviewSponsor["Owner Reviews Sponsor App -> APPROVED / CHANGES_REQUESTED / REJECTED [Implemented]"]
    CreateAd["Business Creates Ad Campaign<br/>(BANNER / VIDEO / PROMO_CARD, Placement, Daily Window, Tz, MaxFreq)<br/>Status: PENDING_OWNER_REVIEW [Implemented]"] --> OwnerAdReview{"Owner Confirms Manual Cash Receipt<br/>(adPayments/{receiptId}) AND Approves? [Implemented]"}
    OwnerAdReview -- No --> BlockedDelivery["AdDeliveryEngine Blocks Delivery<br/>(CASH_NOT_CONFIRMED) [Implemented]"]
    OwnerAdReview -- Yes --> ActiveAd["Campaign ACTIVE (paymentConfirmed=true, paymentReceiptId!=empty) [Implemented]"]
    ActiveAd --> DeliveryEngine["AdDeliveryEngine Evaluates Placement, City, Audience, Daily Window & Freq Cap [Implemented]"]
    DeliveryEngine --> ImpressionClick["Tracks Impressions & Clicks in adCampaigns/{id}/events [Implemented]"]
```

---

### Diagram 8 — Offline Synchronization (Room + Outbox + WorkManager + Firestore)

```mermaid
flowchart LR
    WriteAction(["User Action (POS Sale, Purchase, Ledger, Profile, Verification App, Support Ticket) [Implemented]"]) --> RoomTx["Atomic Room Transaction v4<br/>Updates Entity + PendingSyncOp Outbox (syncStatus=PENDING_SYNC) [Implemented]"]
    RoomTx --> InstantUI["UI Updates Immediately from Room Flow (<1s) [Implemented]"]
    RoomTx --> TriggerWM["KarobarSyncWorker (WorkManager Connected Network Constraint) [Implemented]"]
    TriggerWM --> Flush["OperationsSyncRepository.flushUserLevelOutbox()<br/>Ordered Retry with Exponential Backoff & Idempotency Keys [Implemented]"]
    Flush --> FirestoreWrite["Firestore Batch / Transaction Write (Rules-Validated) [Implemented]"]
    FirestoreWrite --> Reconcile["Mark Room Entity SYNCED & Delete PendingSyncOp [Implemented]"]
    FirestoreWrite -. Conflict Detected .-> ConflictRes["SyncConflictResolver marks CONFLICT in Outbox without losing local financial records [Implemented]"]
    Pull["Parallel Cloud Pull (async dispatchers)"] --> RoomReconcile["Reconcile Remote KMR/KMW ID, Verification, Entitlements, Messages & Operational Records [Implemented]"]
```

---

### Diagram 9 — Firebase / Firestore Data Relationships (ER)

```mermaid
erDiagram
    USERS ||--o{ BUSINESSES : "owns (uid == ownerUid)"
    BUSINESSES ||--|| PROFILE_ID_INDEX : "maps KMR/KMW permanently"
    PROFILE_ID_COUNTERS ||--o{ PROFILE_ID_INDEX : "sequentially allocates"
    USERS ||--o{ PROFILE_PROVISIONING_LOCKS : "idempotency lock per type"
    BUSINESSES ||--o{ ENTITLEMENTS : "subcollection feature gates"
    BUSINESSES ||--o{ VERIFICATION_APPLICATIONS : "submits evidence"
    BUSINESSES ||--o| PUBLIC_WHOLESALERS : "if WHOLESALER"
    PUBLIC_WHOLESALERS ||--o{ RATINGS : "retailer reviews"
    BUSINESSES ||--o{ WHOLESALER_APPROVALS : "immutable approval history"
    BUSINESSES ||--o{ WHOLESALER_PAYMENTS : "immutable fee ledger"
    BUSINESSES ||--o{ SPONSOR_APPLICATIONS : "requests sponsorship"
    BUSINESSES ||--o{ AD_CAMPAIGNS : "creates ads"
    AD_CAMPAIGNS ||--o{ AD_EVENTS : "impressions & clicks"
    AD_CAMPAIGNS ||--o{ AD_PAYMENTS : "manual cash receipts"
    BUSINESSES ||--o{ SUPPORT_TICKETS : "submits requests w/ KMR/KMW"
    USERS ||--o{ NOTIFICATION_EVENTS : "status & unlock alerts"
    USERS ||--o{ MESSAGE_RECEIPTS : "per-user read state"
    OWNER_MESSAGES ||--o{ MESSAGE_RECEIPTS : "tracks read receipts"
    ADMINS ||--o{ OWNER_AUDIT_LOGS : "records every governance action"
    PLATFORM_CONFIG ||--o{ PLATFORM_CONFIG_HISTORY : "versioned snapshots"
```

---

### Diagram 10 — Release and Deployment Workflow

```mermaid
flowchart LR
    CodeChange["Kotlin / Compose + Rules + Functions Code [Implemented]"] --> Tests["Automated Verification<br/>1. node --test functions/index.test.js [Implemented]<br/>2. ./gradlew :app:testDebugUnitTest [Implemented]<br/>3. Firestore Emulator Rules Tests [Partially Implemented - Needs Local Java/Firebase CLI]<br/>4. ./gradlew :app:assembleDebug :app:minifyReleaseWithR8 :app:lintVitalRelease [Implemented]"]
    Tests --> RulesDeploy["Deploy firestore.rules & firestore.indexes.json + Cloud Functions [Partially Implemented - Requires External Firebase CLI Auth]"]
    Tests --> Signing["Sign Release APK/AAB with External Upload Keystore (my-upload-key.jks) [Blocked Externally - Keystore & Release SHA Not Stored in Repo]"]
    Signing --> DeviceQA["Install & Verify on Physical Android Phone + Tablet + Uptodown Submission [Blocked Externally - No Physical ADB Device]"]
```

---

## 2. Mandatory Firestore Database Contract & Security Matrix

All Firestore collections reside under database `ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`.

| Collection Path | Doc ID Strategy | Core Fields & Types | Owning UID & Business Relationship | Read Permissions | Write Permissions | Server-Only / Admin-Only Fields | Index Requirements | Migration Strategy |
|---|---|---|---|---|---|---|---|---|
| `admins/{uid}` | Firebase Auth `uid` | `uid` (string), `email` (string), `role` (string), `active` (bool), `createdAt` (ts) | `uid` (`email` must match verified owner email) | `isAdmin()` or own `uid` | Admin SDK / Console only (`allow write: if false` in rules) | All fields | Single-field default | Existing collection; preserve `mypvtworkspace@gmail.com` & `zk0967518@gmail.com` bootstrap check |
| `users/{uid}` | Firebase Auth `uid` | `uid` (str), `email` (str), `displayName` (str), `phone` (str), `activeBusinessId` (str), `primaryProfileId` (str, immutable once set), `preferredLanguage` (str), `registrationState` (str), `fcmToken` (str), `createdAt`, `updatedAt` | Owner = `uid`; links to `activeBusinessId` & `primaryProfileId` (`KMR-`/`KMW-`) | Owner (`uid`) or `isAdmin()` | Owner create/update (cannot overwrite `primaryProfileId` once non-empty) or `isAdmin()` | `primaryProfileId` (immutable once assigned), `role` | `primaryProfileId` single-field & email lookup | Backfill `primaryProfileId` for legacy users missing it via `migrateLegacyProfileIds` |
| `profileIdCounters/{counterType}` | `"retailer"` or `"wholesaler"` | `prefix` (`"KMR"`\|`"KMW"`), `nextSeq` (int >= 1), `updatedAt` (ts) | System global singleton per role | `isSignedIn()` (for atomic counter reads) or `isAdmin()` | `isAdmin()` OR atomic sequential transaction (`nextSeq == prev + 1` paired with `profileIdIndex` create) | Counter decrement/arbitrary jump forbidden | None (doc ID lookup) | Initialize at `nextSeq = 1` on first allocation or seed above max existing sequence |
| `profileIdIndex/{profileId}` | `KMR-XXXXX` or `KMW-XXXXX` | `profileId` (str), `businessId` (str), `ownerUid` (str), `businessType` (`"RETAILER"`\|`"WHOLESALER"`), `createdAtEpochMs` (long), `createdAt` (ts) | `ownerUid`, `businessId` (1:1 immutable) | `ownerUid == auth.uid` or `isAdmin()` | `create` only with `!exists`, matching `businessId` created in same tx & `ownerUid == auth.uid`; `update, delete: if false` | Entire doc immutable after creation | Doc ID exact lookup + prefix range (`>=`, `<=`) for Owner search | Backfilled atomically for legacy businesses missing `profileId` |
| `profileProvisioningLocks/{lockId}` | `"{uid}_{RETAILER|WHOLESALER}"` | `uid` (str), `businessType` (str), `businessId` (str), `profileId` (str), `createdAt` (ts) | `uid`, `businessId` | `uid == auth.uid` or `isAdmin()` | `create` once alongside `businesses/{businessId}`; `update, delete: if false` | Immutable idempotency lock | Doc ID lookup | Created on first provisioning per `(uid, type)` |
| `businesses/{businessId}` | UUID / `biz_*` | `ownerUid` (str), `profileId` (str, `KMR-XXXXX`/`KMW-XXXXX`), `name` (str), `nameLower` (str), `ownerName` (str), `ownerEmail` (str), `businessType` (str), `status` (str), `verificationStatus` (`PENDING`\|`UNDER_REVIEW`\|`VERIFIED`\|`REJECTED`\|`CHANGES_REQUESTED`), `verificationUpdatedAtEpochMs` (long), `ownerFeaturesUnlocked` (bool), `city` (str), `phone` (str), `category` (str), `taxRateBps` (int), `allowNegativeStock` (bool), `subscriptionStatus` (str), `subscriptionExpiresAtEpochMs` (long), `statusReason` (str), `createdAt`, `updatedAt` | `ownerUid`; `businessId` is doc ID; 1:1 with `profileId` | `ownerUid == auth.uid` or `isAdmin()` | Owner `create` (must have `verificationStatus=='PENDING'`, `ownerFeaturesUnlocked==false`, valid `profileIdIndex`); Owner `update` restricted to shop profile fields (`name`, `city`, `phone`, `category`, `taxRateBps`, `allowNegativeStock`, `updatedAt`); `isAdmin()` full governance | `profileId` (immutable), `verificationStatus`, `verificationUpdatedAtEpochMs`, `ownerFeaturesUnlocked`, `status`, `subscriptionStatus`, `subscriptionExpiresAtEpochMs`, `statusReason` | Composite: `(businessType, verificationStatus)`, `(status, createdAtEpochMs)`, `profileId`, `nameLower` | Existing records keep operational data; missing `profileId` assigned by migration; missing `verificationStatus` defaults to `VERIFIED` only if pre-Phase-6 `ACTIVE`/`APPROVED` or `PENDING` per migration policy |
| `businesses/{businessId}/entitlements/{featureKey}` | Feature key (`customer_insights`, `ai_advisor`, `wholesaler_marketplace`, `wholesaler_enquiries`, `promotion_requests`, `sponsorship_requests`, `ad_campaigns`, `pos_billing`, `khata_ledger`, `inventory_management`, `purchases_reports`) | `businessId` (str), `ownerUid` (str), `featureKey` (str), `enabled` (bool), `expiresAtEpochMs` (long, `0` = no expiry), `updatedBy` (str), `note` (str), `updatedAt` (ts) | `ownerUid`, `businessId` | Business owner (`ownerUid`) or `isAdmin()` | **`isAdmin()` ONLY** | Entire document is admin/server-only | Subcollection doc ID lookup | Additive subcollection; absence falls back to `FeatureAccessPolicy` |
| `verificationApplications/{appId}` | `ver_{businessId}` or UUID | `applicationId` (str), `businessId` (str), `profileId` (str), `applicantUid` (str), `businessName` (str), `ownerName` (str), `ownerEmail` (str), `phone` (str), `city` (str), `businessType` (str), `evidenceUri` (str), `evidenceNote` (str), `status` (`PENDING`\|`UNDER_REVIEW`\|`VERIFIED`\|`REJECTED`\|`CHANGES_REQUESTED`), `reviewerUid` (str), `reviewNote` (str), `submittedAtEpochMs` (long), `reviewedAtEpochMs` (long), `updatedAt` (ts) | `applicantUid`, `businessId` | `applicantUid == auth.uid` or `isAdmin()` | Applicant `create` / resubmit (`status == 'PENDING'`, cannot self-verify); `isAdmin()` review & update | `status == 'VERIFIED'`, `reviewerUid`, `reviewNote`, `reviewedAtEpochMs` | `(status, submittedAtEpochMs)`, `(businessId, submittedAtEpochMs)` | Additive collection |
| `publicWholesalers/{businessId}` | Same as `businesses/{businessId}` | `businessId`, `profileId` (`KMW-XXXXX`), `ownerUid`, `name`, `city`, `category`, `approvalStatus`, `catalogSummary`, `moqText`, `ratingAvg`, `ratingCount`, `ratingSum`, `sponsoredUntilEpochMs`, `createdAt`, `updatedAt` | `ownerUid`, `businessId` | Signed-in users (`isSignedIn()`) | Owner create (`PENDING_APPROVAL`) / edit profile details; Owner Admin approval; Rating aggregate via ratings | `approvalStatus`, `sponsoredUntilEpochMs`, `profileId` | `(approvalStatus, sponsoredUntilEpochMs)` | Additive `profileId` field |
| `publicWholesalers/{id}/ratings/{uid}` | Reviewer `uid` | `reviewerUid`, `reviewerName`, `stars` (1..5), `comment`, `createdAt` | `reviewerUid`, `businessId` | `isSignedIn()` | Signed-in non-owner retailer create/update | None | Subcollection | Existing |
| `wholesalerApprovals/{recordId}` | `wapp_{timestamp}_{uuid}` | `recordId`, `businessId`, `profileId` (`KMW-XXXXX`), `ownerUid`, `businessName`, `previousStatus`, `newStatus`, `reason`, `actorUid`, `actorEmail`, `createdAtEpochMs`, `createdAt` | `ownerUid`, `businessId` | `ownerUid == auth.uid` or `isAdmin()` | **`isAdmin()` ONLY** (immutable: `update, delete: if false`) | Entire collection | `(businessId, createdAtEpochMs)` | Additive audit history collection |
| `wholesalerPayments/{paymentId}` | `wpay_{timestamp}_{uuid}` | `paymentId`, `businessId`, `profileId` (`KMW-XXXXX`), `ownerUid`, `businessName`, `amountPaisa` (long > 0), `paymentMethod`, `paymentRef`, `periodDays` (int), `effectiveFromEpochMs` (long), `expiresAtEpochMs` (long), `receivedByUid`, `receivedByEmail`, `note`, `confirmedAtEpochMs` (long), `createdAt` | `ownerUid`, `businessId` | `ownerUid == auth.uid` or `isAdmin()` | **`isAdmin()` ONLY** (immutable: `update, delete: if false`) | Entire collection | `(businessId, confirmedAtEpochMs)` | Additive immutable fee ledger |
| `sponsorApplications/{appId}` | `sp_*` | `applicationId`, `applicantUid`, `businessId`, `profileId`, `businessName`, `contactName`, `contactPhone`, `city`, `category`, `packageTier`, `headline`, `message`, `targetPlacement`, `budgetPaisa`, `state`, `ownerNote`, `reviewedBy`, `paymentReceiptId`, `createdAtEpochMs`, `updatedAtEpochMs` | `applicantUid`, `businessId` | `applicantUid` or `isAdmin()` | Applicant `create` (pending state only); Applicant safe resubmit; `isAdmin()` review | `state` approvals/active, `reviewedBy`, `paymentReceiptId` | `(state, updatedAtEpochMs)` | Existing; `profileId` additive |
| `adCampaigns/{campaignId}` & `events` & `adPayments/{payId}` | `ad_*` / `ev_*` / `pay_*` | Creative fields, `approvalStatus`, `paymentConfirmed`, `paymentReceiptId`, `status`, schedule (`startAtEpochMs`, `expiresAtEpochMs`, `dailyStartMinute`, `dailyEndMinute`, `timezoneId`, `priority`, `maxDailyFrequency`), counters | `ownerUid`, `businessId` | `isSignedIn()` (deliverable/own) or `isAdmin()` | Advertiser `create` (unpaid pending only) & pause/resume/stop on paid; `isAdmin()` cash confirm & approve; `adPayments` `isAdmin()` only | `approvalStatus`, `paymentConfirmed`, `paymentReceiptId` | `(status, paymentConfirmed, placement)` | Existing |
| `supportTickets/{ticketId}` | `tkt_*` | `userId`, `businessId`, `profileId`, `accountType`, `businessName`, `ticketType`, `featureKey`, `subject`, `message`, `status` (`OPEN`\|`REPLIED`\|`RESOLVED`), `ownerReply`, `createdAt`, `updatedAt` | `userId`, `businessId` | `userId` or `isAdmin()` | User `create` (`status == 'OPEN'`, empty reply); `isAdmin()` reply/resolve | `ownerReply`, `status` (`REPLIED`\|`RESOLVED`) | `(status, createdAtEpochMs)` | Existing; `profileId` & `accountType` additive |
| `notificationEvents/{eventId}` | `notif_*` | `eventId`, `userId`, `category`, `title`, `body`, `actionRoute`, `dedupKey`, `readAtEpochMs`, `deliveryStatus`, `createdAtEpochMs` | `userId` | `userId` or `isAdmin()` | User `create` for own system welcome/offline sync OR `isAdmin()` for governance events; User `update` limited to `readAtEpochMs` | Server-dispatched alerts by `isAdmin()` | `(userId, createdAtEpochMs)` | Existing |
| `ownerMessages/{msgId}` & `users/{uid}/messageReceipts/{msgId}` | `msg_*` | `senderId`, `recipientUid`, `recipientScope`, `title`, `messageText`, `createdAtEpochMs`, `expiresAtEpochMs`, `readStatus`, `readAtEpochMs`, `deliveryStatus` | `recipientUid` (or broadcast scope) | `recipientUid` / audience or `isAdmin()` | `isAdmin()` create; recipient `update` ONLY `readStatus`, `readAtEpochMs`, `deliveryStatus`; **UNREAD messages cannot be deleted** (`readStatus == 'READ'` or expired) | Sender fields, body | `(recipientUid, createdAtEpochMs)` | Existing (Room v3 `message_receipts`) |
| `announcements/{id}` | `ann_*` | `title`, `message`, `audience`, `status`, `startsAtEpochMs`, `expiresAtEpochMs` (<= 3 days), `createdBy` | System / Admin | `isSignedIn()` | `isAdmin()` only | All fields | `(status, expiresAtEpochMs)` | Existing |
| `ownerAuditLogs/{logId}` | `audit_*` | `actorUid`, `actorEmail`, `action`, `targetType`, `targetId`, `profileId`, `detail`, `createdAtEpochMs` | Actor = Admin | `isAdmin()` ONLY | `isAdmin()` create only; **immutable (`update, delete: if false`)** | All fields (admin-only) | `(createdAtEpochMs)` | Existing; `profileId` additive |
| `platformConfig/settings` & `platformConfigHistory/{verId}` | `"settings"` / `v{N}` | `configurationVersion`, `adsEnabled`, `sponsorshipEnabled`, `aiAdvisorEnabled`, `retailerRequireVerification`, `wholesalerRequireVerification`, `monthlySubscriptionFeePaisa`, `sponsorshipFeePaisa`, `advertisementFeePaisa`, `ownerSupportPhone`, `ownerSupportWhatsApp`, `ownerSupportEmail`, `updatedBy`, `updatedAtEpochMs` | Global singleton | `isSignedIn()` | `isAdmin()` only (`platformConfigHistory` append-only) | All fields | Version desc | Additive `ownerSupport*` & verification policy flags |
| `users/{uid}/{subcol}/{docId}` (`products`, `customers`, `suppliers`, `sales`, `purchases`, `ledgerEntries`, `inventoryMovements`, `expenses`, `dailyRollups`) | UUID / `sale_*` / `YYYY-MM-DD` | Business operational data scoped by `userId` & `businessId` | `userId == auth.uid` | `userId == auth.uid` or `isAdmin()` | `userId == auth.uid` (validates immutable sales/ledgers/movements) | None | `(businessId, createdAtEpochMs)` | Room v3 -> v4 adds new governance tables & indices cleanly via `MIGRATION_3_4` |
