# PHASE 2 — DATABASE ARCHITECTURE AND DATA FLOW

**Local Engine:** Room SQLite (`KarobarDatabase` v1) + Jetpack DataStore (`karobar_preferences`)
**Cloud Engine:** Cloud Firestore Named Database (`ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b`)

---

## 1. Local Room Database Schema (`KarobarEntities.kt`)

| Table | Primary Key | Indexes | Purpose |
|---|---|---|---|
| `products` | `id` | `businessId`, `userId` | Item catalog, pack conversion (`packToBaseMultiplier`), integer `costPricePaisa`/`sellingPricePaisa`, `stockBaseUnits`, `lowStockThreshold`, Photo Picker URI |
| `customers` | `id` | `businessId`, `userId` | Retailer/wholesaler credit customers (`balancePaisa`, `totalSpendPaisa`, `visitCount`, `onTimePayments`) |
| `suppliers` | `id` | `businessId`, `userId` | Supplier records (`payablePaisa`) |
| `sales` | `id` | `(businessId, createdAtEpochMs)`, **UNIQUE** `clientRequestId` | POS sales (`subtotalPaisa`, `discountPaisa`, `taxPaisa`, `totalPaisa`, `cogsPaisa`, payment split, `status`) |
| `sale_items` | `id` | `saleId`, `productId` | Per-line quantities, selling price, cost snapshot for accurate P&L COGS |
| `purchases` | `id` | `(businessId, createdAtEpochMs)`, **UNIQUE** `clientRequestId` | Supplier purchases (`totalPaisa`, `paidPaisa`, `creditPayablePaisa`, `status`) |
| `purchase_items` | `id` | `purchaseId`, `productId` | Purchased base unit quantities & unit costs |
| `ledger_entries` | `id` | `(businessId, partyId, createdAtEpochMs)` | Immutable customer & supplier ledger (`CREDIT_GIVEN`, `PAYMENT_RECEIVED`, `REVERSAL`, `SUPPLIER_BILL`, `SUPPLIER_PAYMENT`) |
| `inventory_movements` | `id` | `(businessId, productId, createdAtEpochMs)` | Traceable stock delta log (`SALE`, `SALE_RETURN`, `PURCHASE`, `PURCHASE_RETURN`, `RESTOCK`, `DAMAGE`, `LOSS`, `COUNT_CORRECTION`) |
| `expenses` | `id` | `(businessId, createdAtEpochMs)` | Operating expenses subtracted in Net Profit |
| `support_tickets` | `id` | `(userId, createdAtEpochMs)` | Local mirror of support & access tickets |
| `pending_sync_ops` | `id` | `(businessId, status)` | Durable retry queue (`PENDING_SYNC`, `SYNCED`, `FAILED`) |

---

## 2. Cloud Firestore Collection Hierarchy (`firebase-blueprint.json`)

```text
/users/{uid}
/admins/{uid}
/platformSettings/global
/businesses/{businessId}
    /products/{productId}
    /customers/{customerId}
    /suppliers/{supplierId}
    /sales/{saleId}
    /purchases/{purchaseId}
    /ledgerEntries/{entryId}
    /inventoryMovements/{movementId}
    /expenses/{expenseId}
/wholesalers/{wholesalerId}
    /reviews/{reviewerUid}
/enquiries/{enquiryId}
/promotions/{promoId}
/entitlements/{businessId}_{featureKey}
/announcements/{announcementId}
/supportTickets/{ticketId}
/ownerAuditLogs/{logId}
```

---

## 3. End-to-End Business Transaction Data Flows & Rollback Handling

1. **POS Sale (`commitSale`):**
   - **Validation:** Rejects empty cart, negative discount, discount > subtotal, negative stock (unless `allowNegativeStock == true`), unregistered customer for `KARZ`, or mismatched split total via `FinancialEngine.validateAndComputeSale`.
   - **Commit:** Room `@Transaction` (`commitSaleAtomically`) checks `clientRequestId` for duplicates, then atomically writes `Sale`, `SaleItems`, `InventoryMovements`, decrements `Product.stockBaseUnits`, increments `Customer.balancePaisa`/`totalSpendPaisa`/`visitCount`, writes `LedgerEntry`, and appends `PendingSyncOpEntity` entries.
   - **Cloud Sync:** `OperationsSyncRepository.syncSingleOp` pushes to Firestore. On network/rule failure, Room remains source-of-truth locally with `PENDING_SYNC`/`FAILED` badge (`SyncStatusChip`) and retries without creating duplicates (`SetOptions` only on first create for `COMPLETED` sales; skipped if doc exists).
2. **Sale Return (`returnSale`):**
   - Verifies `sale.status == "COMPLETED"`; atomically transitions `status = "RETURNED"`, increments product `stockBaseUnits`, appends `SALE_RETURN` `InventoryMovementEntity`, and writes a negative `REVERSAL` `LedgerEntryEntity` while decrementing customer credit balance.
   - Firestore rules allow `COMPLETED -> RETURNED` transition without permitting deletion.
3. **Supplier Purchase (`commitPurchase`) & Purchase Return (`returnPurchase`):**
   - Atomically writes `Purchase`, `PurchaseItems`, increments `stockBaseUnits`, logs `PURCHASE` movement, updates `Supplier.payablePaisa`, and inserts `SUPPLIER_BILL` ledger entry.
   - Return marks `RETURNED`, reverses stock (only if `status == "COMPLETED"`), and reverses unpaid payable balance.
4. **Customer & Supplier Payments (`recordCustomerPayment`, `recordSupplierPayment`):**
   - Validates `amountPaisa > 0`; writes immutable `PAYMENT_RECEIVED` / `SUPPLIER_PAYMENT` ledger entry and updates party balance atomically via Room `@Transaction`, queuing cloud sync.
5. **Stock Adjustments (`adjustStock`):**
   - Applies positive or negative delta, records mandatory `MovementReason` + note in `inventory_movements`, updates product stock, and queues sync.
6. **Wholesaler Rating (`submitWholesalerReview`):**
   - Deterministic review document ID `{reviewerUid}` enforces **1 review per retailer per wholesaler** (updates replace previous score rather than double-counting). Executed via `db.runTransaction` updating `ratingSum`, `ratingCount`, and `ratingAverage`. Security rules prevent self-rating (`request.auth.uid != wholesalerOwnerUid`).
7. **Sponsorship & Advertisement Verification (`verifyPromotionRequest`):**
   - Client creates request as `PENDING_PAYMENT_VERIFICATION` only. Owner verifies payment reference in `OwnerControlCenterScreen`, triggering a Firestore batch updating `/promotions/{id}`, `/wholesalers/{id}` (`isSponsored`, `sponsorshipStatus`, `sponsoredUntilEpochMs`), and appending `/ownerAuditLogs/{logId}`.
8. **Entitlement Grant/Revoke (`setFeatureEntitlement`):**
   - Owner batch writes `/entitlements/{bizId}_customer_insights` (`enabled`, `updatedByUid`, `note`) and `/ownerAuditLogs/{logId}`. Non-owners receive `PERMISSION_DENIED` at the Firestore rules boundary.

---

## 4. Failure & Sync Consistency Guarantees

- Operations never swallow exceptions silently: every repository method returns `Result<T>`, and ViewModels propagate errors to Snackbar banners.
- `OperationsSyncRepository.syncPendingAndPullFromCloud` pushes local pending mutations **before** pulling remote documents, preventing stale cloud pulls from overwriting unsynced local sales/stock/balances.
- Immutable cloud records (`ledgerEntries`, `inventoryMovements`, `expenses`) check `doc.exists()` on retry so retried sync ops clean out `pending_sync_ops` cleanly instead of triggering `PERMISSION_DENIED` on forbidden updates.
