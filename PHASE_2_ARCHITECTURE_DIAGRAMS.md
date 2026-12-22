# PHASE 2 — COMPLETE ARCHITECTURE DIAGRAMS (20 REQUIRED MERMAID DIAGRAMS)

Legend used across every diagram:
- `[EXISTING]` — Present in initial template and preserved
- `[NEWLY IMPLEMENTED]` — Implemented cleanly in native Kotlin / Compose / Firestore in this project
- `[PROPOSED]` — Recommended post-Phase-7 production hardening (e.g., server-side Cloud Functions / PSP webhook)
- `[NOT IMPLEMENTED]` — Deferred external capability (e.g., automated PSP gateway)
- `[BLOCKED]` — Requires owner action outside repository (e.g., release upload keystore, SHA-1 Console entry)

---

## 1. System Context Diagram

```mermaid
flowchart LR
    RETAILER[Retailer User - NEWLY IMPLEMENTED]
    WHOLESALER[Wholesaler User - NEWLY IMPLEMENTED]
    OWNER[Platform Owner Admin - NEWLY IMPLEMENTED]

    APP[Karobar Manager Android App - NEWLY IMPLEMENTED]
    GPLAY[Google Credential Manager & Auth - NEWLY IMPLEMENTED]
    FS[(Cloud Firestore Named DB - NEWLY IMPLEMENTED)]
    APPCHECK[Firebase App Check Play Integrity - NEWLY IMPLEMENTED]
    GEM[Firebase AI Logic Gemini 2.5 Flash - NEWLY IMPLEMENTED]
    PSP[Automated Payment Gateway - NOT IMPLEMENTED / Manual Ref Used]

    RETAILER --> APP
    WHOLESALER --> APP
    OWNER --> APP
    APP --> GPLAY
    APP --> FS
    APP --> APPCHECK
    APP --> GEM
    APP -. Manual Bank/JazzCash/Easypaisa Ref .-> PSP
```

## 2. Complete Application Architecture Diagram

```mermaid
flowchart TB
    subgraph UI["Presentation & Navigation [NEWLY IMPLEMENTED]"]
        AUTH[AuthScreen]
        ONB[WelcomeOnboardingScreen]
        SHELL[AppShell + Adaptive Nav]
        SCREENS[14 Operational, Marketplace, AI, Support & Owner Screens]
    end

    subgraph VM["ViewModels [NEWLY IMPLEMENTED]"]
        SVM[MainSessionViewModel]
        OVM[OperationsViewModel]
        MVM[MarketplaceViewModel]
        AVM[AiAdvisorViewModel]
        OWNVM[OwnerViewModel]
    end

    subgraph DOMAIN["Pure Kotlin Domain [NEWLY IMPLEMENTED]"]
        RULES[FinancialEngine, StockUnitConverter, MarketplaceRankingPolicy, RoleAndEntitlementPolicy]
        MONEY[MoneyUtils Long Paisa]
        REPO_IF[Repository Interfaces]
    end

    subgraph DATA["Data & Persistence [NEWLY IMPLEMENTED]"]
        ROOM[(Room KarobarDatabase - 11 Tables)]
        DS[(PreferencesDataStore)]
        OP_REPO[OperationsSyncRepository]
        BIZ_REPO[BusinessFirestoreRepository]
        MKT_REPO[MarketplaceAndOwnerRepository]
        AI_REPO[FirebaseAiAdvisorRepository]
    end

    subgraph CLOUD["Firebase Cloud [NEWLY IMPLEMENTED + DEPLOYED]"]
        FAUTH[Firebase Auth]
        FSTORE[(Cloud Firestore + firestore.rules)]
        FAI[Firebase.ai GenerativeModel]
    end

    AUTH --> FAUTH
    ONB --> SVM
    SHELL --> SCREENS
    SCREENS --> SVM & OVM & MVM & AVM & OWNVM
    SVM & OVM & MVM & AVM & OWNVM --> RULES --> MONEY
    SVM & OVM & MVM & AVM & OWNVM --> REPO_IF
    REPO_IF --> OP_REPO & BIZ_REPO & MKT_REPO
    AVM --> AI_REPO
    OP_REPO --> ROOM
    OP_REPO --> FSTORE
    BIZ_REPO --> FSTORE
    MKT_REPO --> FSTORE
    SVM --> DS
    AI_REPO --> FAI
```

## 3. Layered Architecture Diagram

```mermaid
flowchart TD
    P[Presentation Layer: Compose M3 Screens & Components - NEWLY IMPLEMENTED] --> S[State Layer: ViewModels + StateFlow - NEWLY IMPLEMENTED]
    S --> D[Domain Layer: Use Rules, MoneyUtils & Repository Contracts - NEWLY IMPLEMENTED]
    D --> DA[Data Layer: Room DAOs, DataStore, Firestore Repos, AI Repo - NEWLY IMPLEMENTED]
    DA --> L[Local Engine: SQLite + Jetpack DataStore - NEWLY IMPLEMENTED]
    DA --> R[Remote Engine: Named Firestore + Firebase Auth + App Check + Gemini - NEWLY IMPLEMENTED]
```

## 4. Module Dependency Diagram

```mermaid
flowchart LR
    APP[AppContainer + MainActivity - NEWLY IMPLEMENTED]
    UI_MOD[ui/* Compose Screens - NEWLY IMPLEMENTED]
    VM_MOD[ui/viewmodel/* - NEWLY IMPLEMENTED]
    THEME[ui/theme/* - EXISTING + ENHANCED]
    DOM[domain/* - NEWLY IMPLEMENTED]
    LOC[data/local/* - NEWLY IMPLEMENTED]
    REM[data/remote & repository/* - NEWLY IMPLEMENTED]
    AI[data/ai/* - NEWLY IMPLEMENTED]

    APP --> LOC & REM & AI
    UI_MOD --> VM_MOD & THEME & DOM
    VM_MOD --> DOM
    LOC --> DOM
    REM --> DOM & LOC
    AI --> DOM
```

## 5. Navigation Architecture Diagram

```mermaid
stateDiagram-v2
    [*] --> AuthGate: App Launch [NEWLY IMPLEMENTED]
    AuthGate --> AuthScreen: currentUser == null [NEWLY IMPLEMENTED]
    AuthScreen --> AuthGate: Google Sign-In Success
    AuthGate --> OnboardingGate: Authenticated
    OnboardingGate --> WelcomeOnboardingScreen: activeBusiness == null [NEWLY IMPLEMENTED]
    WelcomeOnboardingScreen --> AppShell: Business Created
    OnboardingGate --> AppShell: activeBusiness != null

    state AppShell {
        Home --> SalesPos
        Home --> Products
        Home --> CustomersKhata
        Home --> MoreHub
        Home --> PurchasesReports
        Home --> DiscoverWholesalers
        Home --> BestWholesalers
        Home --> AiAdvisor
        MoreHub --> PurchasesReports
        MoreHub --> DiscoverWholesalers
        MoreHub --> BestWholesalers
        MoreHub --> CustomerInsights
        MoreHub --> AiAdvisor
        MoreHub --> AdvertiseWithUs
        MoreHub --> ContactOwner
        MoreHub --> GoogleBackup
        MoreHub --> OwnerControlCenter: isOwnerAdmin == true
    }
```

## 6. User Authentication and Authorization Flow

```mermaid
sequenceDiagram
    actor U as User
    participant UI as MainActivity / GoogleSignInHelper [NEWLY IMPLEMENTED]
    participant CM as CredentialManager [NEWLY IMPLEMENTED]
    participant FA as FirebaseAuth [NEWLY IMPLEMENTED]
    participant FS as Firestore /users & /admins [DEPLOYED]

    U->>UI: Launch App / Tap Continue with Google
    UI->>CM: GetCredentialRequest(GetSignInWithGoogleOption)
    CM-->>UI: GoogleIdTokenCredential
    UI->>FA: signInWithCredential(idToken)
    FA-->>UI: FirebaseUser(uid, email, emailVerified)
    UI->>FS: ensureUserProfileAndAdminBootstrap(uid, email)
    FS-->>UI: Stream observeIsOwnerAdmin (true iff admins/uid OR verified owner email)
    FS-->>UI: Stream observeMyBusinesses(uid)
```

## 7. Retailer Onboarding Flow

```mermaid
flowchart TD
    A[Authenticated User with 0 Businesses - NEWLY IMPLEMENTED] --> B[WelcomeOnboardingScreen Step 1-2]
    B --> C[Select BusinessType = RETAILER - NEWLY IMPLEMENTED]
    C --> D[Enter Shop Name, City, Phone, Category]
    D --> E[BusinessFirestoreRepository.createBusiness - NEWLY IMPLEMENTED]
    E --> F[Write /businesses/id status=ACTIVE - DEPLOYED RULE]
    F --> G[Active Business Emitted to MainSessionViewModel]
    G --> H[Navigate to BusinessDashboardScreen - NEWLY IMPLEMENTED]
```

## 8. Wholesaler Onboarding and Approval Flow

```mermaid
flowchart TD
    A[Authenticated User - NEWLY IMPLEMENTED] --> B[WelcomeOnboardingScreen Select WHOLESALER]
    B --> C[Enter Catalog Summary & MOQ Details - NEWLY IMPLEMENTED]
    C --> D[Write /businesses/id status=PENDING_APPROVAL + /wholesalers/id - DEPLOYED RULE]
    D --> E[WholesalerDashboardScreen displays Urdu Pending Approval Card - NEWLY IMPLEMENTED]
    E --> F[Owner opens OwnerControlCenterScreen Tab 1 - NEWLY IMPLEMENTED]
    F --> G[Owner enters Mandatory Audit Reason & Approves - NEWLY IMPLEMENTED]
    G --> H[Firestore updates businesses + wholesalers status=APPROVED + writes ownerAuditLogs]
    H --> I[Wholesaler eligible for Discover & Best Wholesalers Marketplace]
```

## 9. POS Transaction Sequence Diagram

```mermaid
sequenceDiagram
    actor C as Cashier / Merchant
    participant POS as PosTerminalScreen [NEWLY IMPLEMENTED]
    participant VM as OperationsViewModel [NEWLY IMPLEMENTED]
    participant FE as FinancialEngine [NEWLY IMPLEMENTED]
    participant DAO as KarobarDao Room [NEWLY IMPLEMENTED]
    participant SYNC as OperationsSyncRepository [NEWLY IMPLEMENTED]
    participant FS as Cloud Firestore [DEPLOYED]

    C->>POS: Tap Checkout (Cash / Digital / Karz / Split)
    POS->>VM: checkout(taxRateBps, allowNegativeStock)
    VM->>FE: validateAndComputeSale(draft)
    FE-->>VM: Validated totals (Paisa) & COGS
    VM->>DAO: commitSaleAtomically(sale, items, movements, ledger, syncOps)
    Note over DAO: Unique clientRequestId prevents duplicates
    DAO-->>VM: Persisted SaleRecord
    VM-->>POS: Show ThermalReceiptDialog
    VM->>SYNC: syncPendingAndPullFromCloud()
    SYNC->>FS: Idempotent write batches (sales, products, customers, ledger, movements)
```

## 10. Purchase Transaction Sequence Diagram

```mermaid
sequenceDiagram
    actor M as Merchant
    participant PR as PurchasesReportsScreen [NEWLY IMPLEMENTED]
    participant VM as OperationsViewModel [NEWLY IMPLEMENTED]
    participant DAO as KarobarDao Room [NEWLY IMPLEMENTED]
    participant SYNC as OperationsSyncRepository [NEWLY IMPLEMENTED]
    participant FS as Cloud Firestore [DEPLOYED]

    M->>PR: Submit Supplier Purchase (Product, Qty, Cost, Paid Cash)
    PR->>VM: commitPurchase(...)
    VM->>DAO: commitPurchaseAtomically(purchase, items, +stock movement, supplier payable, SUPPLIER_BILL ledger)
    DAO-->>VM: Confirmed PurchaseRecord
    VM->>SYNC: syncPendingAndPullFromCloud()
    SYNC->>FS: Push purchase + supplier + product stock + ledger + movement
```

## 11. Customer Ledger Data Flow

```mermaid
flowchart LR
    SALE[POS Karz / Split Sale - NEWLY IMPLEMENTED] -->|CREDIT_GIVEN +balance| LED[ledger_entries Table & Subcollection]
    PAY[Record Customer Payment - NEWLY IMPLEMENTED] -->|PAYMENT_RECEIVED -balance| LED
    RET[POS Sale Return - NEWLY IMPLEMENTED] -->|REVERSAL -balance| LED
    LED --> CUST[customers.balancePaisa]
    CUST --> KHATA[UdhaarKhataScreen & DashboardSummary - NEWLY IMPLEMENTED]
    LED --> SHARE[Statement Share Intent - NEWLY IMPLEMENTED]
```

## 12. Inventory Update Flow

```mermaid
flowchart TD
    SALE[POS Sale -baseUnits] --> INV[inventory_movements Audit Log - NEWLY IMPLEMENTED]
    SRET[Sale Return +baseUnits] --> INV
    PUR[Supplier Purchase +baseUnits] --> INV
    PRET[Purchase Return -baseUnits] --> INV
    ADJ[Manual Stock Adjust: RESTOCK/DAMAGE/LOSS/COUNT - NEWLY IMPLEMENTED] --> INV
    INV --> PROD[products.stockBaseUnits]
    PROD --> ALERTS[Low Stock Threshold Check -> Dashboard & AI Context]
```

## 13. Marketplace Ranking Flow

```mermaid
flowchart TD
    ALL[Firestore /wholesalers Collection - DEPLOYED] --> FILTER[MarketplaceRankingPolicy: status == APPROVED - NEWLY IMPLEMENTED]
    FILTER --> DISC[DiscoverWholesalersScreen: Search & Filter Sorted Alphabetically/Verified - NEWLY IMPLEMENTED]
    FILTER --> SPLIT{Has Active Sponsorship?}
    SPLIT -->|sponsoredUntil > now & active| TIER1[BestWholesalers Tier 1: Sponsored First - NEWLY IMPLEMENTED]
    SPLIT -->|false| TIER2[BestWholesalers Tier 2: Sorted by ratingAverage DESC, ratingCount DESC - NEWLY IMPLEMENTED]
    REV[Retailer 1-5 Star Review Transaction] -->|Firestore Transaction updates ratingSum/Count/Average| ALL
```

## 14. Sponsorship Lifecycle

```mermaid
stateDiagram-v2
    [*] --> Submitted: Wholesaler submits AdvertiseWithUs + Payment Ref [NEWLY IMPLEMENTED]
    Submitted --> PENDING_PAYMENT_VERIFICATION: Saved to /promotions [DEPLOYED RULE]
    PENDING_PAYMENT_VERIFICATION --> ACTIVE: Owner Verifies Ref + Sets Duration [OwnerControlCenter]
    PENDING_PAYMENT_VERIFICATION --> REJECTED: Owner Rejects Invalid Ref
    ACTIVE --> EXPIRED: endsAtEpochMs <= now [MarketplaceRankingPolicy]
```

## 15. Owner Announcement Lifecycle

```mermaid
stateDiagram-v2
    [*] --> CreateBanner: Owner Tabs -> Banners (1-3 Days Max) [NEWLY IMPLEMENTED]
    CreateBanner --> ACTIVE: Publish to /announcements (rule checks duration <= 259200000ms) [DEPLOYED]
    ACTIVE --> Displayed: Audience matches ALL/RETAILER/WHOLESALER & now < expiresAt [Business/Wholesaler Dashboard]
    ACTIVE --> EXPIRED: 3 Days Elapsed -> Automatically Hidden -> Local Greeting Shown [NEWLY IMPLEMENTED]
    ACTIVE --> WITHDRAWN: Owner taps Withdraw + Audit Log [OwnerControlCenter]
```

## 16. Customer Insights Entitlement Flow

```mermaid
flowchart TD
    OPEN[User opens CustomerInsightsScreen - NEWLY IMPLEMENTED] --> CHECK{Firestore /entitlements/bizId_customer_insights enabled == true? - DEPLOYED RULE}
    CHECK -->|false / missing| LOCKED[Show Owner-Limited Screen + Request Access Button - NEWLY IMPLEMENTED]
    LOCKED -->|Submit Ticket| TICKET[/supportTickets FEATURE_ACCESS_REQUEST/]
    TICKET --> OWNER[Owner Control Center Entitlements Tab -> Grant]
    OWNER --> FS_WRITE[Write /entitlements enabled=true + ownerAuditLogs]
    FS_WRITE --> CHECK
    CHECK -->|true| UNLOCK[Compute Repeat Rate, Top Spenders & Retention Metrics from Room - NEWLY IMPLEMENTED]
```

## 17. AI Business Advisor Data Flow

```mermaid
sequenceDiagram
    actor U as Merchant
    participant AI_UI as AiBusinessAdvisorScreen [NEWLY IMPLEMENTED]
    participant AVM as AiAdvisorViewModel [NEWLY IMPLEMENTED]
    participant AI_REPO as FirebaseAiAdvisorRepository [NEWLY IMPLEMENTED]
    participant GEM as Firebase.ai Gemini 2.5 Flash [NEWLY IMPLEMENTED]

    U->>AI_UI: Enter Question (+ optional PickVisualMedia Image)
    AI_UI->>AVM: askAdvisor(business, opsState, summary, question, bitmap)
    AVM->>AI_REPO: Build Grounded Snapshot (Real Room Revenue, Profit, Low Stock, Balances)
    AI_REPO->>GEM: generateContentStream(systemPrompt + Business Snapshot + User Prompt [+ Image])
    GEM-->>AI_REPO: Token Stream (or Honest Service Error if Offline/AppCheck Blocked)
    AI_REPO-->>AVM: Streaming Text Chunks
    AVM-->>AI_UI: Observed Data Badge + Live Markdown/Text Response
```

## 18. Offline Synchronization Flow

```mermaid
flowchart TD
    WRITE[User Action: Sale / Purchase / Product / Payment] --> ROOM[Atomic Room Transaction + pending_sync_ops status=PENDING_SYNC - NEWLY IMPLEMENTED]
    ROOM --> UI_OK[Immediate Local UI Update + Pending Sync Chip]
    UI_OK --> PUSH[OperationsSyncRepository.syncPendingAndPullFromCloud - NEWLY IMPLEMENTED]
    PUSH --> CHECK_OP{Dispatch by entityType}
    CHECK_OP -->|SALE / PURCHASE COMPLETED| SET_ONLY[Create doc if absent; never overwrite COMPLETED]
    CHECK_OP -->|LEDGER / MOVEMENT / EXPENSE| APPEND_ONLY[Set once; skip overwrite if already exists]
    CHECK_OP -->|PRODUCT / CUSTOMER / SUPPLIER / RETURNED| MERGE[Push latest snapshot]
    SET_ONLY & APPEND_ONLY & MERGE -->|Success| MARK_SYNCED[Delete pending_sync_op + mark SYNCED]
    SET_ONLY & APPEND_ONLY & MERGE -->|Network/Rule Error| MARK_FAILED[Increment retryCount + store lastError + Sync Chip Alert]
```

## 19. Database Entity Relationship Diagram

```mermaid
erDiagram
    USERS ||--o{ BUSINESSES : owns
    BUSINESSES ||--o| WHOLESALERS : "optional listing"
    BUSINESSES ||--o{ PRODUCTS : stocks
    BUSINESSES ||--o{ CUSTOMERS : tracks
    BUSINESSES ||--o{ SUPPLIERS : buys_from
    BUSINESSES ||--o{ SALES : records
    SALES ||--|{ SALE_ITEMS : contains
    BUSINESSES ||--o{ PURCHASES : logs
    PURCHASES ||--|{ PURCHASE_ITEMS : contains
    BUSINESSES ||--o{ LEDGER_ENTRIES : audits
    BUSINESSES ||--o{ INVENTORY_MOVEMENTS : logs
    BUSINESSES ||--o{ EXPENSES : incurs
    BUSINESSES ||--o{ ENTITLEMENTS : receives
    WHOLESALERS ||--o{ REVIEWS : earns
    RETAILERS ||--o{ ENQUIRIES : sends
    OWNER_ADMINS ||--o{ AUDIT_LOGS : writes
```

## 20. Security Boundary Diagram

```mermaid
flowchart TB
    CLIENT[Untrusted Android Client] -->|Bearer JWT + App Check Token| BOUNDARY{Firebase Security Rules Boundary - DEPLOYED}
    BOUNDARY -->|uid == ownerUid & email_verified| BIZ_DATA[Tenant-Isolated Business Data]
    BOUNDARY -->|isOwnerAdmin() == true| ADMIN_OPS[Approvals, Entitlements, Promo Verify, Pricing, Audit Logs]
    BOUNDARY -->|REJECTED: Client role spoof / self-rating / negative price / >3d banner / ledger mutation| DENY[PERMISSION_DENIED Verified by firestore.test.js]
    LOCAL_CACHE[(Room SQLite Cache)] -. Syncs via Auth Session .-> BOUNDARY
```
