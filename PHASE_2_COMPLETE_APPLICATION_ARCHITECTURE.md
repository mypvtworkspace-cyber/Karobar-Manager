# PHASE 2 — COMPLETE APPLICATION ARCHITECTURE (ARC)

**Application:** Karobar Manager (`com.aistudio.karobarmanager.km749x`)
**Platform:** Native Android (Kotlin, Jetpack Compose, Material Design 3, Room SQLite, DataStore, Firebase Auth, Cloud Firestore, Firebase App Check, Firebase AI Logic)

---

## 1. Architectural Style & Strict Layering

Karobar Manager follows **Clean Architecture + MVVM** organized around unidirectional data flow (`StateFlow` down, UI intent methods up) and strict package isolation:

```text
Presentation (ui/**)
      |
      v
ViewModel / UI State (ui/viewmodel/**)
      |
      v
Domain Rules & Models (domain/**)  <-- Pure Kotlin (no Android UI / Firebase SDK deps)
      |
      v
Repository Interfaces (domain/repository/Repositories.kt)
      ^
      |
Data Implementations (data/**)
      +------> Local Storage (Room KarobarDatabase + PreferencesDataStore)
      +------> Remote Backend (FirebaseFirestore + FirebaseAuth + FirebaseAI + AppCheck)
```

### Layer Rules Enforced in Code
1. **UI Layer (`ui/**`):**
   - Renders Compose screens, collects lifecycle-aware `StateFlow` (`collectAsStateWithLifecycle()`), and emits user intents to ViewModels.
   - Contains **zero** direct Firestore or Room DAO calls (`FirebaseFirestore.getInstance()` / `Firebase.firestore` grep returns 0 matches outside `AppContainer.kt`).
   - Performs no authoritative balance math or privilege decisions (owner UI checks mirror `session.isOwnerAdmin`, while Firestore security rules enforce authorization server-side).
2. **Navigation Layer (`ui/navigation/**`):**
   - Single `NavHost` in `AppShell.kt` using sealed `AppRoute` destinations (`home`, `sales_pos`, `products`, `customers_khata`, `more_hub`, `purchases_reports`, `discover_wholesalers`, `best_wholesalers`, `customer_insights`, `ai_advisor`, `advertise_with_us`, `contact_owner`, `google_backup`, `owner_control_center`, `welcome_onboarding`).
   - Auth & Onboarding gates execute **before** `NavHost`: unauthenticated users see `AuthScreen`; authenticated users with zero businesses see `WelcomeOnboardingScreen`.
   - Adaptive chrome switches via `BoxWithConstraints`: `NavigationRail` at `maxWidth >= 600.dp` (tablets/foldables/landscape), `NavigationBar` at `maxWidth < 600.dp` (phones).
3. **State Management Layer (`ui/viewmodel/**`):**
   - 5 dedicated ViewModels: `MainSessionViewModel`, `OperationsViewModel`, `MarketplaceViewModel`, `AiAdvisorViewModel`, `OwnerViewModel`.
   - Each exposes immutable UI state (`StateFlow`), transient operation flags (`isBusy`), and surfaced errors (`actionError` / `message` / `statusMessage`) displayed via `SnackbarHost` — failed operations never report false success.
4. **Domain Layer (`domain/**`):**
   - Pure Kotlin business engine (`FinancialEngine`, `StockUnitConverter`, `MarketplaceRankingPolicy`, `RoleAndEntitlementPolicy`, `MoneyUtils`).
   - All monetary calculations operate in integer **Paisa** (`Long`, 1 PKR = 100 Paisa) eliminating floating-point rounding drift.
5. **Data Layer (`data/**`):**
   - **Offline-first operational core (`OperationsSyncRepository`):** Products, Customers, Suppliers, Sales, Purchases, Ledger Entries, Inventory Movements, Expenses, and `pending_sync_ops` persist locally in SQLite (`KarobarDatabase`) inside atomic Room `@Transaction` blocks, then synchronize idempotently to Firestore.
   - **Cloud-authoritative governance & marketplace (`BusinessFirestoreRepository`, `MarketplaceAndOwnerRepository`):** Business profiles, wholesaler approvals, star ratings, sponsorships, 3-day announcements, feature entitlements, support tickets, platform pricing, and owner audit logs read/write directly against Firestore under `firestore.rules`.
   - **Cloud Generative AI (`FirebaseAiAdvisorRepository`):** Uses `Firebase.ai(backend = GenerativeBackend.googleAI())` with `gemini-2.5-flash` (no hardcoded API keys; protected via Firebase App Check).

---

## 2. Role & Identity Architecture

Karobar Manager strictly separates authentication identity from platform governance and business membership:

1. **Authentication Identity (`FirebaseAuth` + Google Credential Manager):**
   - Real Google Sign-In (`GetSignInWithGoogleOption`) + `attemptAutoSignIn()` on app start. Anonymous auth and fake email/password auth are prohibited and absent.
2. **Post-Signup Role Classification (`WelcomeOnboardingScreen`):**
   - Registration does NOT pre-select a role. After Google authentication, the user creates a business as `RETAILER` (immediately `ACTIVE`) or `WHOLESALER` (created as `PENDING_APPROVAL` with an explicit Urdu approval notice).
3. **Platform Owner Role (`admins/{uid}` + verified email claim):**
   - Owner identity is NOT selectable in the UI. It requires a verified Firebase token email (`mypvtworkspace@gmail.com` with `email_verified == true`) or an authorized `/admins/{uid}` document verified inside `firestore.rules`.
   - `MainSessionViewModel` observes `observeIsOwnerAdmin(uid, email)`, and `AppShell` only constructs `OwnerViewModel` when authorized; `OwnerControlCenterScreen` also fails closed with `"Owner Authorization Required"` if accessed unauthorized.
4. **Feature Entitlements (`entitlements/{businessId}_{featureKey}`):**
   - `customer_insights` is gated by an owner-controlled document. Unauthorized users see a lock card with a direct Request Access ticket action, hiding private customer analytics.

---

## 3. Financial & Transaction Integrity

1. **Idempotency Keys:** Every Sale and Purchase carries a client-generated `clientRequestId`. Room enforces a unique SQLite index (`Index(value = ["clientRequestId"], unique = true)`) and returns the existing record inside `@Transaction` if retried.
2. **Atomic Multi-Entity Commits:**
   - **POS Sale (`commitSaleAtomically`):** Inserts `SaleEntity` + `SaleItemEntity` list + negative `InventoryMovementEntity` entries + decrements `ProductEntity.stockBaseUnits` + updates `CustomerEntity` (`balancePaisa`, `totalSpendPaisa`, `visitCount`, `onTimePayments`) + inserts `LedgerEntryEntity` (for Karz/Split credit) + queues `PendingSyncOpEntity` entries in a single SQLite transaction.
   - **Sale Return (`returnSaleAtomically`):** Marks `COMPLETED` -> `RETURNED` (never deletes financial history), restores `stockBaseUnits`, appends `SALE_RETURN` inventory movements, and writes a negative `REVERSAL` ledger entry reversing customer udhaar balance.
   - **Purchase (`commitPurchaseAtomically`):** Inserts `PurchaseEntity` + `PurchaseItemEntity` + positive `PURCHASE` inventory movements + increments stock + updates `SupplierEntity.payablePaisa` + writes `SUPPLIER_BILL` ledger entry atomically.
3. **Rule Enforcement in Firestore:** `sales`, `purchases`, `ledgerEntries`, `inventoryMovements`, and `expenses` enforce immutability in `firestore.rules` (ledger/movement/expense documents forbid `update` and `delete`; sales/purchases only permit status transition `COMPLETED -> RETURNED` by the owning user).

---

## 4. Subscription, Sponsorship, Advertisement & Announcement Separation

| Concept | Collection / Model | Pricing Source | Payment Verification | Expiry Enforcement |
|---|---|---|---|---|
| **Wholesaler Subscription** | `businesses/{id}.subscriptionStatus` & `subscriptionEndsAtEpochMs` | `platformSettings/global.monthlySubscriptionFeePaisa` | Owner manual verification (`OwnerViewModel.updateSubscription`) | Timestamp comparison (`subscriptionEndsAtEpochMs > now`) |
| **Marketplace Sponsorship** | `promotions` (`PromoType.BEST_WHOLESALER_SPONSORSHIP`) + `wholesalers/{id}.isSponsored` | `platformSettings/global.sponsorshipFeePaisa` | Submitted with payment reference as `PENDING_PAYMENT_VERIFICATION`; only Owner can activate (`verifyPromotion`) | `sponsoredUntilEpochMs > now` checked in `MarketplaceRankingPolicy` |
| **Featured Advertisement** | `promotions` (`PromoType.FEATURED_AD`) | `platformSettings/global.advertisementFeePaisa` | Owner verifies reference before transitioning to `ACTIVE` | `endsAtEpochMs > now` |
| **Owner Top Banner** | `announcements/{id}` | Free (Owner-published) | Admin-only `firestore.rules` write check | Hard 3-day max (`durationDays.coerceIn(1, 3)`), filtered by `expiresAtEpochMs > now` and `firestore.rules` duration validation (`<= 259200000 ms`). Falls back to local-timezone Good Morning/Afternoon/Evening greeting when absent. |

---

## 5. Adaptive UI & Bilingual Support

- **Phone (`< 600dp`):** Bottom `NavigationBar` (5 primary tabs), 3-tab `SecondaryTabRow` POS (`Catalog`, `Cart`, `Receipts`), single-column stacked KPIs and forms.
- **Tablet / Wide (`>= 600dp` shell / `>= 720dp` POS):** Persistent `NavigationRail` on left, side-by-side 2-pane POS (`weight(1.35f)` Catalog + `weight(1f)` Cart/Checkout with simultaneous `ThermalReceiptDialog`), multi-column cards.
- **Languages & RTL:** Full runtime toggle between English (`en`, LTR) and Urdu (`ur`, RTL via `CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl)`) persisted in DataStore.
