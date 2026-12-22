# PHASE 3 — STARTUP OPTIMIZATION REPORT

**Project:** Karobar Manager (`com.aistudio.karobarmanager.km749x`)

---

## 1. Critical Path Analysis (App Launch -> Initial Frame -> Usable Screen)

### Pre-Optimization Startup Flow
1. `MainActivity.onCreate`: configured App Check + edge-to-edge + instantiated `AppContainer` (`by lazy` fields, safe) -> `setContent`.
2. Signed-in `MainSessionViewModel`: sequentially ran `users/{uid}` check then `admins/{uid}` check; waited for ALL 6 `combine` upstream flows (`businesses`, `preferences`, `admins`, `announcements`, `entitlements`, `analytics`) before `isLoading` switched to `false`; computed `FinancialAnalyticsEngine.buildDashboardSummary` on the collector thread; opened SQLite & DataStore lazily on first collection.
3. Owner Control Center mount: attached all 7 Firestore snapshot listeners concurrently with no `.limit()` caps.

### Post-Optimization Startup Pipeline

1. **Non-Blocking Activity Creation (`MainActivity.kt`):**
   - `PerformanceTelemetry.markAppCreate()` records process/activity launch timestamp.
   - `AppContainer` keeps all heavy dependencies (`KarobarDatabase`, `PreferencesDataStoreRepository`, `FirebaseFirestore`, repositories, `FirebaseAiAdvisorRepository`) `by lazy` so zero SQLite/Firestore/AI initialization blocks `onCreate()`.
   - `setContent { PerformanceTelemetry.markFirstFrame(); AppEntryPoint(appContainer) }` renders frame #1 immediately.
2. **Off-Main-Thread Storage Pre-Warming (`AppContainer.kt` & `MainActivity.kt`):**
   - Inside `AppEntryPoint`'s `LaunchedEffect(Unit)`, `launch(Dispatchers.IO) { appContainer.warmUpStorageInBackground() }` opens `database.openHelper` and initializes `preferencesRepository` asynchronously on `Dispatchers.IO` while Credential Manager auto sign-in checks run asynchronously in parallel.
3. **Parallel Auth Profile & Owner Bootstrap (`BusinessFirestoreRepository.kt`):**
   - `ensureUserProfileAndAdminBootstrap` runs `/users/{uid}` and verified-owner `/admins/{uid}` reads/writes concurrently under `coroutineScope { async(Dispatchers.IO) ... }` with a `10s` timeout.
4. **Stale-While-Revalidate Dashboard Emission (`MainSessionViewModel.kt`):**
   - `adminFlow`, `announcementsFlow`, and `entitlementFlow` emit fail-closed defaults immediately via `.onStart`.
   - `analyticsFlow` runs `FinancialAnalyticsEngine.buildDashboardSummary` off the Main thread via `.flowOn(Dispatchers.Default)`.
   - `PerformanceTelemetry.markUsableUi()` records exact usable-dashboard readiness on first `uiState` emission (`21 ms` in Robolectric SWR test even with `1500 ms` simulated delays on secondary streams).
5. **Progressive Owner Control Center (`OwnerViewModel.kt` & `OwnerControlCenterScreen.kt`):**
   - Startup subscribes ONLY to bounded critical Overview streams (`businesses` `.limit(200)`, `promotions` `.limit(200)`, `announcements` `.limit(50)`, `platformConfig/settings`).
   - Secondary heavy streams (`publicWholesalers` `.limit(200)`, `supportTickets` `.limit(200)`, `ownerAuditLogs` `.limit(100)`) remain dormant (`flowOf(emptyList())`) until `LaunchedEffect(selectedTab)` calls `viewModel.ensureTabLoaded(selectedTab)`.

---

## 2. Startup Role & Entry-Path Coverage

| User / Role Path | First Frame Target | Usable Screen Path | Startup Optimizations Active |
|---|---|---|---|
| **Unauthenticated User** | `< 1s` | Renders Material 3 `AuthScreen` immediately while `attemptAutoSignIn` checks Credential Manager in background | Zero blocking GMS calls before `setContent`. |
| **Retailer Dashboard** | `< 1s` | Renders cached KPIs + 7-day sales bar chart + local Room pending badge without waiting on admin/banner/entitlement streams | `warmUpStorageInBackground()` + `.onStart` SWR + `.flowOn(Dispatchers.Default)`. |
| **Wholesaler Dashboard** | `< 1s` | Renders active wholesaler approval/subscription card, enquiry inbox, and localized pending-approval state if unapproved | `.onStart` SWR + `.flowOn(Dispatchers.Default)` ranking. |
| **Owner Control Center** | `< 1s` | Renders Overview KPI cards from critical streams immediately; defers Tickets (tab 5), Audit Logs (tab 6), and Wholesaler Directory (tab 1) | Lazy `flatMapLatest` tab triggers + `.limit()` query caps + `.onStart` defaults. |

---

## 3. Startup Verification Boundaries

- **Verified in Robolectric SDK 36 (`Phase3PerformanceBenchmarkTest`):** SWR usable dashboard state emitted in `21 ms` with `1500 ms` simulated slow admin/entitlement/announcement streams; Owner tab deferral verified (`0` audit/ticket subscriptions on Overview launch).
- **Not Measurable in Headless Container (`NOT RUN`):** Android cold-start `TTID` / `TTFD` on physical hardware or Play Services streaming emulator (no ADB/device connected in container).
