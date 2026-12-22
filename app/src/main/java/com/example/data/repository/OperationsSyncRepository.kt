package com.example.data.repository

import android.content.Context
import com.example.data.local.CustomerEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.InventoryMovementEntity
import com.example.data.local.KarobarDao
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.PendingSyncOpEntity
import com.example.data.local.ProductEntity
import com.example.data.local.PurchaseEntity
import com.example.data.local.PurchaseItemEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SaleItemEntity
import com.example.data.local.SupplierEntity
import com.example.data.remote.FsCustomer
import com.example.data.remote.FsExpense
import com.example.data.remote.FsInventoryMovement
import com.example.data.remote.FsLedgerEntry
import com.example.data.remote.FsProduct
import com.example.data.remote.FsPurchase
import com.example.data.remote.FsSale
import com.example.data.remote.FsSupplier
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.example.data.sync.KarobarSyncWorker
import com.example.domain.model.BusinessType
import com.example.domain.model.CustomerItem
import com.example.domain.model.ExpenseRecord
import com.example.domain.model.InventoryMovementRecord
import com.example.domain.model.LedgerEntryRecord
import com.example.domain.model.LedgerEntryType
import com.example.domain.model.MovementReason
import com.example.domain.model.PartyType
import com.example.domain.model.PaymentMethod
import com.example.domain.model.ProductItem
import com.example.domain.model.PurchaseDraft
import com.example.domain.model.PurchaseRecord
import com.example.domain.model.PurchaseStatus
import com.example.domain.model.SaleDraft
import com.example.domain.model.SaleRecord
import com.example.domain.model.SaleStatus
import com.example.domain.model.SupplierItem
import com.example.domain.model.SyncOutboxStatus
import com.example.domain.model.SyncStatus
import com.example.domain.model.VerificationStatus
import com.example.domain.repository.OperationsRepository
import com.example.domain.rules.ProfileIdFormat
import com.example.domain.repository.PendingSyncSummary
import com.example.domain.repository.PreferencesRepository
import com.example.domain.rules.ConflictResolutionOutcome
import com.example.domain.rules.PosTransactionValidator
import com.example.domain.rules.PurchaseTransactionValidator
import com.example.domain.rules.SyncConflictResolver
import com.example.domain.rules.ValidationResult
import com.example.domain.util.PerformanceTelemetry
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

class OperationsSyncRepository(
    private val dao: KarobarDao,
    private val db: FirebaseFirestore,
    private val prefsRepo: PreferencesRepository,
    private val auth: FirebaseAuth = Firebase.auth,
    private val syncScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val appContext: Context? = null
) : OperationsRepository {

    private val syncConcurrencyLimit = Semaphore(permits = 4)
    private val inFlightSyncMutex = Mutex()
    private val inFlightSyncs = ConcurrentHashMap<String, Deferred<Result<Int>>>()

    private fun launchBackgroundPush(ops: List<PendingSyncOpEntity>) {
        if (ops.isEmpty()) return
        appContext?.let { ctx ->
            val bizId = ops.firstOrNull()?.businessId.orEmpty()
            KarobarSyncWorker.enqueueImmediateSync(ctx, bizId)
        }
        syncScope.launch {
            coroutineScope {
                ops.map { op ->
                    async(Dispatchers.IO) {
                        syncConcurrencyLimit.withPermit {
                            syncSingleOpWithBackoff(op)
                        }
                    }
                }.awaitAll()
            }
        }
    }

    private fun isPermanentFailure(e: Throwable): Boolean {
        val fs = generateSequence(e) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        val code = fs?.code ?: return e is IllegalStateException || e is IllegalArgumentException
        return code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
            code == FirebaseFirestoreException.Code.INVALID_ARGUMENT ||
            code == FirebaseFirestoreException.Code.FAILED_PRECONDITION ||
            code == FirebaseFirestoreException.Code.UNAUTHENTICATED
    }

    private suspend fun syncSingleOpWithBackoff(op: PendingSyncOpEntity): Boolean {
        var attempt = 0
        while (attempt < 3) {
            val startMs = System.currentTimeMillis()
            val ok = syncSingleOp(op)
            if (ok) {
                PerformanceTelemetry.recordSample("sync_push_${op.entityType.lowercase()}", System.currentTimeMillis() - startMs, false, true)
                return true
            }
            val latest = dao.getPendingSyncOps(op.businessId).firstOrNull { it.id == op.id }
            if (latest == null) return true
            if (latest.lastError.startsWith("PERM_FAIL:") ||
                latest.lastError.contains("PERMISSION_DENIED", ignoreCase = true) ||
                latest.lastError.contains("signed in", ignoreCase = true)
            ) {
                return false
            }
            attempt++
            if (attempt < 3) {
                val baseMs = 250L * (1L shl attempt)
                delay(baseMs + Random.nextLong(50L, 180L))
            }
        }
        return false
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in with Google.")

    private fun newId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    override fun observeProducts(businessId: String): Flow<List<ProductItem>> =
        dao.observeProducts(businessId).map { list -> list.map { it.toDomain() } }

    override fun observeCustomers(businessId: String): Flow<List<CustomerItem>> =
        dao.observeCustomers(businessId).map { list -> list.map { it.toDomain() } }

    override fun observeSuppliers(businessId: String): Flow<List<SupplierItem>> =
        dao.observeSuppliers(businessId).map { list -> list.map { it.toDomain() } }

    override fun observeSales(businessId: String): Flow<List<SaleRecord>> =
        dao.observeSales(businessId).map { list -> list.map { it.toDomain() } }

    override fun observePurchases(businessId: String): Flow<List<PurchaseRecord>> =
        dao.observePurchases(businessId).map { list -> list.map { it.toDomain() } }

    override fun observeLedgerEntries(businessId: String): Flow<List<LedgerEntryRecord>> =
        dao.observeLedgerEntries(businessId).map { list -> list.map { it.toDomain() } }

    override fun observeInventoryMovements(businessId: String): Flow<List<InventoryMovementRecord>> =
        dao.observeInventoryMovements(businessId).map { list -> list.map { it.toDomain() } }

    override fun observeExpenses(businessId: String): Flow<List<ExpenseRecord>> =
        dao.observeExpenses(businessId).map { list -> list.map { it.toDomain() } }

    override fun observePendingSyncSummary(businessId: String): Flow<PendingSyncSummary> =
        combine(
            dao.observePendingSyncOps(businessId),
            prefsRepo.preferencesFlow
        ) { ops, prefs ->
            PendingSyncSummary(
                pendingCount = ops.count {
                    it.status == "PENDING_SYNC" ||
                        it.status == SyncOutboxStatus.PENDING.name ||
                        it.status == SyncOutboxStatus.PROCESSING.name ||
                        it.status == SyncOutboxStatus.RETRY_REQUIRED.name
                },
                failedCount = ops.count {
                    it.status == "FAILED" || it.status == SyncOutboxStatus.PERMANENT_FAILURE.name
                },
                conflictCount = ops.count { it.status == SyncOutboxStatus.CONFLICT.name },
                lastSyncEpochMs = prefs.lastCloudSyncEpochMs
            )
        }

    override suspend fun saveProduct(userId: String, product: ProductItem): Result<ProductItem> = try {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val nowMs = System.currentTimeMillis()
        val id = product.id.ifBlank { newId("prod") }
        val existing = dao.getProductById(id)
        val entity = ProductEntity(
            id = id,
            userId = uid,
            businessId = product.businessId,
            name = product.name.trim().take(140),
            category = product.category.trim().ifBlank { "General" }.take(80),
            sku = product.sku.trim().take(64),
            baseUnit = product.baseUnit.trim().ifBlank { "Piece" }.take(30),
            packUnit = product.packUnit.trim().take(30),
            packToBaseMultiplier = product.packToBaseMultiplier.coerceIn(1, 100000),
            costPricePaisa = product.costPricePaisa.coerceAtLeast(0L),
            sellingPricePaisa = product.sellingPricePaisa.coerceAtLeast(0L),
            stockBaseUnits = product.stockBaseUnits,
            lowStockThreshold = product.lowStockThreshold.coerceAtLeast(0L),
            photoUri = product.photoUri,
            syncStatus = SyncStatus.PENDING_SYNC.name,
            createdAtEpochMs = existing?.createdAtEpochMs ?: nowMs,
            updatedAtEpochMs = nowMs,
            isDeleted = false,
            deletedAtEpochMs = 0L
        )
        dao.upsertProduct(entity)
        val op = PendingSyncOpEntity(newId("op"), uid, product.businessId, "PRODUCT", id, "UPSERT", SyncOutboxStatus.PENDING.name, 0, "", nowMs)
        dao.upsertPendingSyncOp(op)
        launchBackgroundPush(listOf(op))
        Result.success((dao.getProductById(id) ?: entity).toDomain())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$userId/products")
        Result.failure(e)
    }

    override suspend fun deleteProduct(userId: String, businessId: String, productId: String): Result<Unit> = try {
        val uid = requireUserId()
        check(uid == userId)
        val nowMs = System.currentTimeMillis()
        dao.softDeleteProduct(productId, nowMs, SyncStatus.PENDING_SYNC.name)
        val op = PendingSyncOpEntity(newId("op"), uid, businessId, "PRODUCT", productId, "DELETE", SyncOutboxStatus.PENDING.name, 0, "", nowMs)
        dao.upsertPendingSyncOp(op)
        launchBackgroundPush(listOf(op))
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun adjustStock(
        userId: String,
        businessId: String,
        productId: String,
        deltaBaseUnits: Long,
        reason: MovementReason,
        note: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        check(uid == userId)
        val prod = dao.getProductById(productId) ?: error("Product not found")
        val nowMs = System.currentTimeMillis()
        dao.updateProductStock(productId, deltaBaseUnits, nowMs, SyncStatus.PENDING_SYNC.name)
        val movId = newId("mov")
        dao.insertInventoryMovement(
            InventoryMovementEntity(
                id = movId,
                userId = uid,
                businessId = businessId,
                productId = productId,
                productName = prod.name,
                deltaBaseUnits = deltaBaseUnits,
                reason = reason.name,
                sourceId = "",
                note = note.trim().ifBlank { reason.name }.take(300),
                syncStatus = SyncStatus.PENDING_SYNC.name,
                createdAtEpochMs = nowMs
            )
        )
        val opProd = PendingSyncOpEntity(newId("op"), uid, businessId, "PRODUCT", productId, "UPSERT", "PENDING_SYNC", 0, "", nowMs)
        val opMov = PendingSyncOpEntity(newId("op"), uid, businessId, "MOVEMENT", movId, "UPSERT", "PENDING_SYNC", 0, "", nowMs)
        dao.upsertPendingSyncOp(opProd)
        dao.upsertPendingSyncOp(opMov)
        launchBackgroundPush(listOf(opProd, opMov))
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$userId/inventoryMovements")
        Result.failure(e)
    }

    override suspend fun commitSale(userId: String, draft: SaleDraft): Result<SaleRecord> = try {
        val uid = requireUserId()
        check(uid == userId)
        val validation = PosTransactionValidator.validate(draft)
        if (validation is ValidationResult.Invalid) {
            return Result.failure(IllegalArgumentException(validation.message))
        }
        val totals = PosTransactionValidator.computeTotals(draft)
        val nowMs = System.currentTimeMillis()
        val saleId = newId("sale")
        val summary = draft.lines.joinToString(", ") { "${it.product.name} x${it.baseUnitsRequested}" }.take(1000)

        val saleEntity = SaleEntity(
            id = saleId,
            userId = uid,
            businessId = draft.businessId,
            clientRequestId = draft.clientRequestId,
            customerId = draft.customerId?.takeIf { it.isNotBlank() },
            customerName = draft.customerName.ifBlank { "Walk-in Customer" }.take(120),
            subtotalPaisa = totals.subtotalPaisa,
            discountPaisa = totals.discountPaisa,
            taxPaisa = totals.taxPaisa,
            totalPaisa = totals.totalPaisa,
            cogsPaisa = totals.cogsPaisa,
            cashPaidPaisa = draft.cashPaidPaisa,
            digitalPaidPaisa = draft.digitalPaidPaisa,
            creditPaisa = draft.creditPaisa,
            paymentMethod = draft.paymentMethod.name,
            status = SaleStatus.COMPLETED.name,
            itemsSummary = summary,
            syncStatus = SyncStatus.PENDING_SYNC.name,
            createdAtEpochMs = nowMs,
            updatedAtEpochMs = nowMs
        )
        val saleItems = draft.lines.mapIndexed { idx, line ->
            SaleItemEntity(
                id = "${saleId}_item_$idx",
                saleId = saleId,
                businessId = draft.businessId,
                productId = line.product.id,
                productName = line.product.name,
                baseUnits = line.baseUnitsRequested,
                unitPricePaisa = line.unitPricePaisa,
                costPricePaisa = line.product.costPricePaisa,
                lineTotalPaisa = line.lineNetPaisa
            )
        }
        val movements = draft.lines.mapIndexed { idx, line ->
            InventoryMovementEntity(
                id = "${saleId}_mov_$idx",
                userId = uid,
                businessId = draft.businessId,
                productId = line.product.id,
                productName = line.product.name,
                deltaBaseUnits = -line.baseUnitsRequested,
                reason = MovementReason.SALE.name,
                sourceId = saleId,
                note = "POS Sale $saleId",
                syncStatus = SyncStatus.PENDING_SYNC.name,
                createdAtEpochMs = nowMs
            )
        }
        val ledgerEntry = if (!draft.customerId.isNullOrBlank() && draft.creditPaisa > 0L) {
            LedgerEntryEntity(
                id = "${saleId}_led",
                userId = uid,
                businessId = draft.businessId,
                partyType = PartyType.CUSTOMER.name,
                partyId = draft.customerId,
                partyName = saleEntity.customerName,
                entryType = LedgerEntryType.CREDIT_GIVEN.name,
                amountPaisa = draft.creditPaisa,
                sourceId = saleId,
                note = "Credit sale: $summary".take(400),
                syncStatus = SyncStatus.PENDING_SYNC.name,
                createdAtEpochMs = nowMs
            )
        } else null

        val ops = buildList {
            add(PendingSyncOpEntity(newId("op"), uid, draft.businessId, "SALE", saleId, "UPSERT", "PENDING_SYNC", 0, "", nowMs))
            draft.lines.forEach { add(PendingSyncOpEntity(newId("op"), uid, draft.businessId, "PRODUCT", it.product.id, "UPSERT", "PENDING_SYNC", 0, "", nowMs)) }
            movements.forEach { add(PendingSyncOpEntity(newId("op"), uid, draft.businessId, "MOVEMENT", it.id, "UPSERT", "PENDING_SYNC", 0, "", nowMs)) }
            if (!draft.customerId.isNullOrBlank()) {
                add(PendingSyncOpEntity(newId("op"), uid, draft.businessId, "CUSTOMER", draft.customerId, "UPSERT", "PENDING_SYNC", 0, "", nowMs))
            }
            if (ledgerEntry != null) {
                add(PendingSyncOpEntity(newId("op"), uid, draft.businessId, "LEDGER", ledgerEntry.id, "UPSERT", "PENDING_SYNC", 0, "", nowMs))
            }
        }

        val committed = withContext(Dispatchers.IO) {
            dao.commitSaleAtomically(saleEntity, saleItems, movements, ledgerEntry, ops)
        }
        launchBackgroundPush(ops)
        Result.success((dao.getSaleById(committed.id) ?: committed).toDomain())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "users/$userId/sales")
        Result.failure(e)
    }

    override suspend fun returnSale(userId: String, businessId: String, saleId: String): Result<Unit> = try {
        val uid = requireUserId()
        check(uid == userId)
        val ops = mutableListOf<PendingSyncOpEntity>()
        val ok = dao.returnSaleAtomically(
            saleId = saleId,
            userId = uid,
            businessId = businessId,
            nowMs = System.currentTimeMillis(),
            reversalLedgerId = newId("led"),
            movementIdPrefix = newId("mov"),
            syncOpsOut = ops
        )
        if (!ok) return Result.failure(IllegalStateException("Sale cannot be returned (missing or already returned)."))
        launchBackgroundPush(ops)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/$userId/sales/$saleId")
        Result.failure(e)
    }

    override suspend fun saveCustomer(userId: String, customer: CustomerItem): Result<CustomerItem> = try {
        val uid = requireUserId()
        check(uid == userId)
        val nowMs = System.currentTimeMillis()
        val id = customer.id.ifBlank { newId("cust") }
        val existing = dao.getCustomerById(id)
        val entity = CustomerEntity(
            id = id,
            userId = uid,
            businessId = customer.businessId,
            name = customer.name.trim().take(120),
            phone = customer.phone.trim().take(40),
            balancePaisa = existing?.balancePaisa ?: customer.balancePaisa,
            totalSpendPaisa = existing?.totalSpendPaisa ?: customer.totalSpendPaisa,
            visitCount = existing?.visitCount ?: customer.visitCount,
            onTimePayments = existing?.onTimePayments ?: customer.onTimePayments,
            syncStatus = SyncStatus.PENDING_SYNC.name,
            createdAtEpochMs = existing?.createdAtEpochMs ?: nowMs,
            updatedAtEpochMs = nowMs,
            isDeleted = false,
            deletedAtEpochMs = 0L
        )
        dao.upsertCustomer(entity)
        val op = PendingSyncOpEntity(newId("op"), uid, customer.businessId, "CUSTOMER", id, "UPSERT", SyncOutboxStatus.PENDING.name, 0, "", nowMs)
        dao.upsertPendingSyncOp(op)
        launchBackgroundPush(listOf(op))
        Result.success((dao.getCustomerById(id) ?: entity).toDomain())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$userId/customers")
        Result.failure(e)
    }

    override suspend fun deleteCustomer(userId: String, businessId: String, customerId: String): Result<Unit> = try {
        val uid = requireUserId()
        check(uid == userId)
        val nowMs = System.currentTimeMillis()
        dao.softDeleteCustomer(customerId, nowMs, SyncStatus.PENDING_SYNC.name)
        val op = PendingSyncOpEntity(newId("op"), uid, businessId, "CUSTOMER", customerId, "DELETE", SyncOutboxStatus.PENDING.name, 0, "", nowMs)
        dao.upsertPendingSyncOp(op)
        launchBackgroundPush(listOf(op))
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun recordCustomerPayment(
        userId: String,
        businessId: String,
        customerId: String,
        amountPaisa: Long,
        note: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        check(uid == userId)
        require(amountPaisa > 0L) { "Payment amount must be greater than zero" }
        val cust = dao.getCustomerById(customerId) ?: error("Customer not found")
        val nowMs = System.currentTimeMillis()
        dao.updateCustomerMetrics(customerId, -amountPaisa, 0L, 0, 1, nowMs, SyncStatus.PENDING_SYNC.name)
        val ledId = newId("led")
        dao.insertLedgerEntry(
            LedgerEntryEntity(
                id = ledId,
                userId = uid,
                businessId = businessId,
                partyType = PartyType.CUSTOMER.name,
                partyId = customerId,
                partyName = cust.name,
                entryType = LedgerEntryType.PAYMENT_RECEIVED.name,
                amountPaisa = -amountPaisa,
                sourceId = "",
                note = note.trim().ifBlank { "Payment received" }.take(400),
                syncStatus = SyncStatus.PENDING_SYNC.name,
                createdAtEpochMs = nowMs
            )
        )
        val opCust = PendingSyncOpEntity(newId("op"), uid, businessId, "CUSTOMER", customerId, "UPSERT", "PENDING_SYNC", 0, "", nowMs)
        val opLed = PendingSyncOpEntity(newId("op"), uid, businessId, "LEDGER", ledId, "UPSERT", "PENDING_SYNC", 0, "", nowMs)
        dao.upsertPendingSyncOp(opCust)
        dao.upsertPendingSyncOp(opLed)
        launchBackgroundPush(listOf(opCust, opLed))
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$userId/ledgerEntries")
        Result.failure(e)
    }

    override suspend fun saveSupplier(userId: String, supplier: SupplierItem): Result<SupplierItem> = try {
        val uid = requireUserId()
        check(uid == userId)
        val nowMs = System.currentTimeMillis()
        val id = supplier.id.ifBlank { newId("sup") }
        val existing = dao.getSupplierById(id)
        val entity = SupplierEntity(
            id = id,
            userId = uid,
            businessId = supplier.businessId,
            name = supplier.name.trim().take(120),
            phone = supplier.phone.trim().take(40),
            payablePaisa = existing?.payablePaisa ?: supplier.payablePaisa,
            syncStatus = SyncStatus.PENDING_SYNC.name,
            createdAtEpochMs = existing?.createdAtEpochMs ?: nowMs,
            updatedAtEpochMs = nowMs,
            isDeleted = false,
            deletedAtEpochMs = 0L
        )
        dao.upsertSupplier(entity)
        val op = PendingSyncOpEntity(newId("op"), uid, supplier.businessId, "SUPPLIER", id, "UPSERT", SyncOutboxStatus.PENDING.name, 0, "", nowMs)
        dao.upsertPendingSyncOp(op)
        launchBackgroundPush(listOf(op))
        Result.success((dao.getSupplierById(id) ?: entity).toDomain())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$userId/suppliers")
        Result.failure(e)
    }

    override suspend fun deleteSupplier(userId: String, businessId: String, supplierId: String): Result<Unit> = try {
        val uid = requireUserId()
        check(uid == userId)
        val nowMs = System.currentTimeMillis()
        dao.softDeleteSupplier(supplierId, nowMs, SyncStatus.PENDING_SYNC.name)
        val op = PendingSyncOpEntity(newId("op"), uid, businessId, "SUPPLIER", supplierId, "DELETE", SyncOutboxStatus.PENDING.name, 0, "", nowMs)
        dao.upsertPendingSyncOp(op)
        launchBackgroundPush(listOf(op))
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun recordSupplierPayment(
        userId: String,
        businessId: String,
        supplierId: String,
        amountPaisa: Long,
        note: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        check(uid == userId)
        require(amountPaisa > 0L) { "Payment amount must be greater than zero" }
        val sup = dao.getSupplierById(supplierId) ?: error("Supplier not found")
        val nowMs = System.currentTimeMillis()
        dao.updateSupplierPayable(supplierId, -amountPaisa, nowMs, SyncStatus.PENDING_SYNC.name)
        val ledId = newId("led")
        dao.insertLedgerEntry(
            LedgerEntryEntity(
                id = ledId,
                userId = uid,
                businessId = businessId,
                partyType = PartyType.SUPPLIER.name,
                partyId = supplierId,
                partyName = sup.name,
                entryType = LedgerEntryType.PAYMENT_MADE.name,
                amountPaisa = -amountPaisa,
                sourceId = "",
                note = note.trim().ifBlank { "Payment sent to supplier" }.take(400),
                syncStatus = SyncStatus.PENDING_SYNC.name,
                createdAtEpochMs = nowMs
            )
        )
        val opSup = PendingSyncOpEntity(newId("op"), uid, businessId, "SUPPLIER", supplierId, "UPSERT", "PENDING_SYNC", 0, "", nowMs)
        val opLed = PendingSyncOpEntity(newId("op"), uid, businessId, "LEDGER", ledId, "UPSERT", "PENDING_SYNC", 0, "", nowMs)
        dao.upsertPendingSyncOp(opSup)
        dao.upsertPendingSyncOp(opLed)
        launchBackgroundPush(listOf(opSup, opLed))
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$userId/ledgerEntries")
        Result.failure(e)
    }

    override suspend fun commitPurchase(userId: String, draft: PurchaseDraft): Result<PurchaseRecord> = try {
        val uid = requireUserId()
        check(uid == userId)
        val validation = PurchaseTransactionValidator.validate(draft)
        if (validation is ValidationResult.Invalid) {
            return Result.failure(IllegalArgumentException(validation.message))
        }
        val totalPaisa = PurchaseTransactionValidator.computeTotalPaisa(draft)
        val nowMs = System.currentTimeMillis()
        val purId = newId("pur")
        val summary = draft.lines.joinToString(", ") { "${it.product.name} +${it.baseUnitsAdded}" }.take(1000)

        val entity = PurchaseEntity(
            id = purId,
            userId = uid,
            businessId = draft.businessId,
            clientRequestId = draft.clientRequestId,
            supplierId = draft.supplierId,
            supplierName = draft.supplierName.take(120),
            totalPaisa = totalPaisa,
            paidPaisa = draft.paidPaisa,
            creditPayablePaisa = draft.creditPayablePaisa,
            status = PurchaseStatus.COMPLETED.name,
            itemsSummary = summary,
            syncStatus = SyncStatus.PENDING_SYNC.name,
            createdAtEpochMs = nowMs,
            updatedAtEpochMs = nowMs
        )
        val items = draft.lines.mapIndexed { idx, line ->
            PurchaseItemEntity(
                id = "${purId}_item_$idx",
                purchaseId = purId,
                businessId = draft.businessId,
                productId = line.product.id,
                productName = line.product.name,
                baseUnits = line.baseUnitsAdded,
                baseUnitCostPaisa = line.baseUnitCostPaisa,
                lineTotalPaisa = line.lineTotalPaisa
            )
        }
        val movements = draft.lines.mapIndexed { idx, line ->
            InventoryMovementEntity(
                id = "${purId}_mov_$idx",
                userId = uid,
                businessId = draft.businessId,
                productId = line.product.id,
                productName = line.product.name,
                deltaBaseUnits = line.baseUnitsAdded,
                reason = MovementReason.PURCHASE.name,
                sourceId = purId,
                note = "Purchase from ${draft.supplierName}".take(300),
                syncStatus = SyncStatus.PENDING_SYNC.name,
                createdAtEpochMs = nowMs
            )
        }
        val ledgerEntry = if (draft.creditPayablePaisa > 0L) {
            LedgerEntryEntity(
                id = "${purId}_led",
                userId = uid,
                businessId = draft.businessId,
                partyType = PartyType.SUPPLIER.name,
                partyId = draft.supplierId,
                partyName = draft.supplierName.take(120),
                entryType = LedgerEntryType.PAYABLE_ADDED.name,
                amountPaisa = draft.creditPayablePaisa,
                sourceId = purId,
                note = "Credit purchase: $summary".take(400),
                syncStatus = SyncStatus.PENDING_SYNC.name,
                createdAtEpochMs = nowMs
            )
        } else null

        val ops = buildList {
            add(PendingSyncOpEntity(newId("op"), uid, draft.businessId, "PURCHASE", purId, "UPSERT", "PENDING_SYNC", 0, "", nowMs))
            draft.lines.forEach { add(PendingSyncOpEntity(newId("op"), uid, draft.businessId, "PRODUCT", it.product.id, "UPSERT", "PENDING_SYNC", 0, "", nowMs)) }
            movements.forEach { add(PendingSyncOpEntity(newId("op"), uid, draft.businessId, "MOVEMENT", it.id, "UPSERT", "PENDING_SYNC", 0, "", nowMs)) }
            if (draft.creditPayablePaisa > 0L) {
                add(PendingSyncOpEntity(newId("op"), uid, draft.businessId, "SUPPLIER", draft.supplierId, "UPSERT", "PENDING_SYNC", 0, "", nowMs))
            }
            if (ledgerEntry != null) {
                add(PendingSyncOpEntity(newId("op"), uid, draft.businessId, "LEDGER", ledgerEntry.id, "UPSERT", "PENDING_SYNC", 0, "", nowMs))
            }
        }
        val committed = withContext(Dispatchers.IO) {
            dao.commitPurchaseAtomically(entity, items, movements, ledgerEntry, ops)
        }
        launchBackgroundPush(ops)
        Result.success((dao.getPurchaseById(committed.id) ?: committed).toDomain())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "users/$userId/purchases")
        Result.failure(e)
    }

    override suspend fun returnPurchase(userId: String, businessId: String, purchaseId: String): Result<Unit> = try {
        val uid = requireUserId()
        check(uid == userId)
        val ops = withContext(Dispatchers.IO) {
            val purchase = dao.getPurchaseById(purchaseId) ?: throw IllegalStateException("Purchase not found")
            if (purchase.status != "COMPLETED") throw IllegalStateException("Already returned")
            val nowMs = System.currentTimeMillis()
            val queued = mutableListOf<PendingSyncOpEntity>()

            dao.updatePurchaseStatus(purchaseId, "RETURNED", nowMs, SyncStatus.PENDING_SYNC.name)
            val opPur = PendingSyncOpEntity(newId("op"), uid, businessId, "PURCHASE", purchaseId, "UPSERT", "PENDING_SYNC", 0, "", nowMs)
            dao.upsertPendingSyncOp(opPur)
            queued += opPur

            val items = dao.getPurchaseItemsByPurchaseId(purchaseId)
            items.forEachIndexed { idx, item ->
                dao.updateProductStock(item.productId, -item.baseUnits, nowMs, SyncStatus.PENDING_SYNC.name)
                val movId = newId("mov_pret_$idx")
                dao.insertInventoryMovement(
                    InventoryMovementEntity(
                        id = movId,
                        userId = uid,
                        businessId = businessId,
                        productId = item.productId,
                        productName = item.productName,
                        deltaBaseUnits = -item.baseUnits,
                        reason = MovementReason.PURCHASE_RETURN.name,
                        sourceId = purchaseId,
                        note = "Purchase return $purchaseId",
                        syncStatus = SyncStatus.PENDING_SYNC.name,
                        createdAtEpochMs = nowMs
                    )
                )
                val opP = PendingSyncOpEntity(newId("op"), uid, businessId, "PRODUCT", item.productId, "UPSERT", "PENDING_SYNC", 0, "", nowMs)
                val opM = PendingSyncOpEntity(newId("op"), uid, businessId, "MOVEMENT", movId, "UPSERT", "PENDING_SYNC", 0, "", nowMs)
                dao.upsertPendingSyncOp(opP); dao.upsertPendingSyncOp(opM)
                queued += opP; queued += opM
            }
            if (purchase.creditPayablePaisa > 0L) {
                dao.updateSupplierPayable(purchase.supplierId, -purchase.creditPayablePaisa, nowMs, SyncStatus.PENDING_SYNC.name)
                val ledId = newId("led")
                dao.insertLedgerEntry(
                    LedgerEntryEntity(
                        id = ledId,
                        userId = uid,
                        businessId = businessId,
                        partyType = PartyType.SUPPLIER.name,
                        partyId = purchase.supplierId,
                        partyName = purchase.supplierName,
                        entryType = LedgerEntryType.REVERSAL.name,
                        amountPaisa = -purchase.creditPayablePaisa,
                        sourceId = purchaseId,
                        note = "Payable reversed on purchase return",
                        syncStatus = SyncStatus.PENDING_SYNC.name,
                        createdAtEpochMs = nowMs
                    )
                )
                val opS = PendingSyncOpEntity(newId("op"), uid, businessId, "SUPPLIER", purchase.supplierId, "UPSERT", "PENDING_SYNC", 0, "", nowMs)
                val opL = PendingSyncOpEntity(newId("op"), uid, businessId, "LEDGER", ledId, "UPSERT", "PENDING_SYNC", 0, "", nowMs)
                dao.upsertPendingSyncOp(opS); dao.upsertPendingSyncOp(opL)
                queued += opS; queued += opL
            }
            queued
        }
        launchBackgroundPush(ops)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/$userId/purchases/$purchaseId")
        Result.failure(e)
    }

    override suspend fun recordExpense(
        userId: String,
        businessId: String,
        category: String,
        amountPaisa: Long,
        note: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        check(uid == userId)
        require(amountPaisa > 0L) { "Expense amount must be positive" }
        val nowMs = System.currentTimeMillis()
        val expId = newId("exp")
        dao.insertExpense(
            ExpenseEntity(
                id = expId,
                userId = uid,
                businessId = businessId,
                category = category.trim().ifBlank { "General" }.take(80),
                amountPaisa = amountPaisa,
                note = note.trim().ifBlank { "Business Expense" }.take(400),
                syncStatus = SyncStatus.PENDING_SYNC.name,
                createdAtEpochMs = nowMs
            )
        )
        val op = PendingSyncOpEntity(newId("op"), uid, businessId, "EXPENSE", expId, "UPSERT", "PENDING_SYNC", 0, "", nowMs)
        dao.upsertPendingSyncOp(op)
        launchBackgroundPush(listOf(op))
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "users/$userId/expenses")
        Result.failure(e)
    }

    override suspend fun syncPendingAndPullFromCloud(userId: String, businessId: String): Result<Int> {
        val dedupKey = "$userId:$businessId"
        val deferred = inFlightSyncMutex.withLock {
            inFlightSyncs[dedupKey]?.let { existing ->
                PerformanceTelemetry.incrementCounter("sync_dedup_hits")
                return@withLock existing
            }
            val created = syncScope.async(Dispatchers.IO) {
                executeSyncPendingAndPullFromCloud(userId, businessId)
            }
            inFlightSyncs[dedupKey] = created
            created
        }
        return try {
            deferred.await()
        } finally {
            inFlightSyncMutex.withLock {
                if (inFlightSyncs[dedupKey] === deferred) {
                    inFlightSyncs.remove(dedupKey)
                }
            }
        }
    }

    private suspend fun executeSyncPendingAndPullFromCloud(userId: String, businessId: String): Result<Int> = try {
        val startMs = System.currentTimeMillis()
        val uid = requireUserId()
        check(uid == userId)
        val batchLimit = (dao.getPlatformConfig()?.let { cfg ->
            runCatching<Int> { org.json.JSONObject(cfg.configJson).optInt("syncBatchLimit", 50) }.getOrDefault(50)
        } ?: 50).coerceIn(5, 250)
        val pending = dao.getActionableSyncOpsForBusiness(businessId, batchLimit)
        val (identityOps, dependentOps) = pending.partition {
            it.entityType == "USER_PROFILE" || it.entityType == "BUSINESS"
        }
        val orderedIdentityOps = identityOps.sortedBy { if (it.entityType == "USER_PROFILE") 0 else 1 }
        var identityOkCount = 0
        for (op in orderedIdentityOps) {
            if (syncSingleOpWithBackoff(op)) identityOkCount++
        }
        val dependentResults = coroutineScope {
            dependentOps.map { op ->
                async(Dispatchers.IO) {
                    syncConcurrencyLimit.withPermit { syncSingleOpWithBackoff(op) }
                }
            }.awaitAll()
        }
        val syncedCount = identityOkCount + dependentResults.count { it }

        val userDoc = db.collection("users").document(uid)
        val pullResult = withTimeout(15_000L) {
            coroutineScope {
                val prodDeferred = async(Dispatchers.IO) {
                    userDoc.collection("products")
                        .whereEqualTo("businessId", businessId)
                        .limit(500)
                        .get().await()
                        .toObjects(FsProduct::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map {
                            ProductEntity(
                                id = it.id, userId = it.userId, businessId = it.businessId, name = it.name,
                                category = it.category, sku = it.sku.orEmpty(), baseUnit = it.baseUnit,
                                packUnit = it.packUnit.orEmpty(), packToBaseMultiplier = it.packToBaseMultiplier.toInt().coerceAtLeast(1),
                                costPricePaisa = it.costPricePaisa, sellingPricePaisa = it.sellingPricePaisa,
                                stockBaseUnits = it.stockBaseUnits, lowStockThreshold = it.lowStockThreshold,
                                photoUri = it.photoUri,
                                syncStatus = SyncStatus.SYNCED.name,
                                createdAtEpochMs = it.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                                updatedAtEpochMs = it.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                                isDeleted = it.isDeleted,
                                deletedAtEpochMs = it.deletedAtEpochMs
                            )
                        }
                }
                val custDeferred = async(Dispatchers.IO) {
                    userDoc.collection("customers")
                        .whereEqualTo("businessId", businessId)
                        .limit(500)
                        .get().await()
                        .toObjects(FsCustomer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map {
                            CustomerEntity(
                                id = it.id, userId = it.userId, businessId = it.businessId, name = it.name,
                                phone = it.phone, balancePaisa = it.balancePaisa, totalSpendPaisa = it.totalSpendPaisa,
                                visitCount = it.visitCount.toInt(), onTimePayments = it.onTimePayments.toInt(),
                                syncStatus = SyncStatus.SYNCED.name,
                                createdAtEpochMs = it.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                                updatedAtEpochMs = it.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                                isDeleted = it.isDeleted,
                                deletedAtEpochMs = it.deletedAtEpochMs
                            )
                        }
                }
                val supDeferred = async(Dispatchers.IO) {
                    userDoc.collection("suppliers")
                        .whereEqualTo("businessId", businessId)
                        .limit(500)
                        .get().await()
                        .toObjects(FsSupplier::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map {
                            SupplierEntity(
                                id = it.id, userId = it.userId, businessId = it.businessId, name = it.name,
                                phone = it.phone, payablePaisa = it.payablePaisa, syncStatus = SyncStatus.SYNCED.name,
                                createdAtEpochMs = it.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                                updatedAtEpochMs = it.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                                isDeleted = it.isDeleted,
                                deletedAtEpochMs = it.deletedAtEpochMs
                            )
                        }
                }
                val salesDeferred = async(Dispatchers.IO) {
                    userDoc.collection("sales")
                        .whereEqualTo("businessId", businessId)
                        .limit(500)
                        .get().await()
                        .toObjects(FsSale::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map {
                            SaleEntity(
                                id = it.id, userId = it.userId, businessId = it.businessId, clientRequestId = it.clientRequestId,
                                customerId = it.customerId, customerName = it.customerName, subtotalPaisa = it.subtotalPaisa,
                                discountPaisa = it.discountPaisa, taxPaisa = it.taxPaisa, totalPaisa = it.totalPaisa,
                                cogsPaisa = it.cogsPaisa, cashPaidPaisa = it.cashPaidPaisa, digitalPaidPaisa = it.digitalPaidPaisa,
                                creditPaisa = it.creditPaisa, paymentMethod = it.paymentMethod, status = it.status,
                                itemsSummary = it.itemsSummary, syncStatus = SyncStatus.SYNCED.name,
                                createdAtEpochMs = it.createdAtEpochMs, updatedAtEpochMs = it.createdAtEpochMs
                            )
                        }
                }
                val purDeferred = async(Dispatchers.IO) {
                    userDoc.collection("purchases")
                        .whereEqualTo("businessId", businessId)
                        .limit(500)
                        .get().await()
                        .toObjects(FsPurchase::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map {
                            PurchaseEntity(
                                id = it.id, userId = it.userId, businessId = it.businessId, clientRequestId = it.clientRequestId,
                                supplierId = it.supplierId, supplierName = it.supplierName, totalPaisa = it.totalPaisa,
                                paidPaisa = it.paidPaisa, creditPayablePaisa = it.creditPayablePaisa, status = it.status,
                                itemsSummary = it.itemsSummary, syncStatus = SyncStatus.SYNCED.name,
                                createdAtEpochMs = it.createdAtEpochMs, updatedAtEpochMs = it.createdAtEpochMs
                            )
                        }
                }
                val ledDeferred = async(Dispatchers.IO) {
                    userDoc.collection("ledgerEntries")
                        .whereEqualTo("businessId", businessId)
                        .limit(500)
                        .get().await()
                        .toObjects(FsLedgerEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map {
                            LedgerEntryEntity(
                                id = it.id, userId = it.userId, businessId = it.businessId, partyType = it.partyType,
                                partyId = it.partyId, partyName = it.partyName, entryType = it.entryType,
                                amountPaisa = it.amountPaisa, sourceId = it.sourceId.orEmpty(), note = it.note,
                                syncStatus = SyncStatus.SYNCED.name, createdAtEpochMs = it.createdAtEpochMs
                            )
                        }
                }
                val movDeferred = async(Dispatchers.IO) {
                    userDoc.collection("inventoryMovements")
                        .whereEqualTo("businessId", businessId)
                        .limit(500)
                        .get().await()
                        .toObjects(FsInventoryMovement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map {
                            InventoryMovementEntity(
                                id = it.id, userId = it.userId, businessId = it.businessId, productId = it.productId,
                                productName = it.productName, deltaBaseUnits = it.deltaBaseUnits, reason = it.reason,
                                sourceId = it.sourceId.orEmpty(), note = it.note, syncStatus = SyncStatus.SYNCED.name,
                                createdAtEpochMs = it.createdAtEpochMs
                            )
                        }
                }
                val expDeferred = async(Dispatchers.IO) {
                    userDoc.collection("expenses")
                        .whereEqualTo("businessId", businessId)
                        .limit(500)
                        .get().await()
                        .toObjects(FsExpense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map {
                            ExpenseEntity(
                                id = it.id, userId = it.userId, businessId = it.businessId, category = it.category,
                                amountPaisa = it.amountPaisa, note = it.note, syncStatus = SyncStatus.SYNCED.name,
                                createdAtEpochMs = it.createdAtEpochMs
                            )
                        }
                }

                val products = prodDeferred.await()
                val customers = custDeferred.await()
                val suppliers = supDeferred.await()
                val sales = salesDeferred.await()
                val purchases = purDeferred.await()
                val ledgers = ledDeferred.await()
                val movements = movDeferred.await()
                val expenses = expDeferred.await()

                val safeProducts = products.mapNotNull { remote ->
                    val local = dao.getProductById(remote.id)
                    if (local == null) remote
                    else when (SyncConflictResolver.resolveEditableEntityConflict(
                        localUpdatedAtMs = local.updatedAtEpochMs,
                        remoteUpdatedAtMs = remote.updatedAtEpochMs,
                        hasPendingLocalMutation = local.syncStatus != SyncStatus.SYNCED.name
                    )) {
                        ConflictResolutionOutcome.APPLY_REMOTE -> remote
                        ConflictResolutionOutcome.KEEP_LOCAL_AND_RETRY -> null
                        ConflictResolutionOutcome.CONFLICT_NEEDS_REVIEW -> {
                            dao.upsertPendingSyncOp(
                                PendingSyncOpEntity(
                                    id = "conflict_prod_${local.id}",
                                    userId = uid,
                                    businessId = businessId,
                                    entityType = "PRODUCT",
                                    entityId = local.id,
                                    operation = "UPSERT",
                                    status = SyncOutboxStatus.CONFLICT.name,
                                    retryCount = 0,
                                    lastError = "Remote update conflicted with unpushed local edit",
                                    createdAtEpochMs = System.currentTimeMillis()
                                )
                            )
                            null
                        }
                    }
                }
                val safeCustomers = customers.mapNotNull { remote ->
                    val local = dao.getCustomerById(remote.id)
                    if (local == null) remote
                    else when (SyncConflictResolver.resolveEditableEntityConflict(
                        localUpdatedAtMs = local.updatedAtEpochMs,
                        remoteUpdatedAtMs = remote.updatedAtEpochMs,
                        hasPendingLocalMutation = local.syncStatus != SyncStatus.SYNCED.name
                    )) {
                        ConflictResolutionOutcome.APPLY_REMOTE -> remote
                        ConflictResolutionOutcome.KEEP_LOCAL_AND_RETRY -> null
                        ConflictResolutionOutcome.CONFLICT_NEEDS_REVIEW -> {
                            dao.upsertPendingSyncOp(
                                PendingSyncOpEntity(
                                    id = "conflict_cust_${local.id}",
                                    userId = uid,
                                    businessId = businessId,
                                    entityType = "CUSTOMER",
                                    entityId = local.id,
                                    operation = "UPSERT",
                                    status = SyncOutboxStatus.CONFLICT.name,
                                    retryCount = 0,
                                    lastError = "Remote customer update conflicted with unpushed local edit",
                                    createdAtEpochMs = System.currentTimeMillis()
                                )
                            )
                            null
                        }
                    }
                }
                val safeSuppliers = suppliers.mapNotNull { remote ->
                    val local = dao.getSupplierById(remote.id)
                    if (local == null) remote
                    else when (SyncConflictResolver.resolveEditableEntityConflict(
                        localUpdatedAtMs = local.updatedAtEpochMs,
                        remoteUpdatedAtMs = remote.updatedAtEpochMs,
                        hasPendingLocalMutation = local.syncStatus != SyncStatus.SYNCED.name
                    )) {
                        ConflictResolutionOutcome.APPLY_REMOTE -> remote
                        ConflictResolutionOutcome.KEEP_LOCAL_AND_RETRY -> null
                        ConflictResolutionOutcome.CONFLICT_NEEDS_REVIEW -> {
                            dao.upsertPendingSyncOp(
                                PendingSyncOpEntity(
                                    id = "conflict_sup_${local.id}",
                                    userId = uid,
                                    businessId = businessId,
                                    entityType = "SUPPLIER",
                                    entityId = local.id,
                                    operation = "UPSERT",
                                    status = SyncOutboxStatus.CONFLICT.name,
                                    retryCount = 0,
                                    lastError = "Remote supplier update conflicted with unpushed local edit",
                                    createdAtEpochMs = System.currentTimeMillis()
                                )
                            )
                            null
                        }
                    }
                }

                if (safeProducts.isNotEmpty()) dao.upsertProducts(safeProducts)
                if (safeCustomers.isNotEmpty()) dao.upsertCustomers(safeCustomers)
                if (safeSuppliers.isNotEmpty()) dao.upsertSuppliers(safeSuppliers)
                if (sales.isNotEmpty()) dao.upsertSales(sales)
                if (purchases.isNotEmpty()) dao.upsertPurchases(purchases)
                if (ledgers.isNotEmpty()) dao.insertLedgerEntries(ledgers)
                if (movements.isNotEmpty()) dao.insertInventoryMovements(movements)
                if (expenses.isNotEmpty()) dao.insertExpenses(expenses)

                syncedCount + safeProducts.size + safeCustomers.size + sales.size
            }
        }

        prefsRepo.setLastCloudSyncEpochMs(System.currentTimeMillis())
        PerformanceTelemetry.recordSample("sync_pull_parallel", System.currentTimeMillis() - startMs, false, true)
        Result.success(pullResult)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$userId/sync")
        Result.failure(e)
    }

    override suspend fun flushUserLevelOutbox(userId: String): Result<Int> = try {
        val uid = requireUserId()
        check(uid == userId)
        val batchLimit = (dao.getPlatformConfig()?.let { cfg ->
            runCatching<Int> { org.json.JSONObject(cfg.configJson).optInt("syncBatchLimit", 50) }.getOrDefault(50)
        } ?: 50).coerceIn(5, 250)
        val pending = dao.getActionableSyncOpsForUser(uid)
            .sortedBy { op ->
                when (op.entityType) {
                    "USER_PROFILE" -> 0
                    "BUSINESS" -> 1
                    else -> 2
                }
            }
            .take(batchLimit)
        var okCount = 0
        for (op in pending) {
            if (syncSingleOpWithBackoff(op)) okCount++
        }
        Result.success(okCount)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private suspend fun syncSingleOp(op: PendingSyncOpEntity): Boolean {
        return try {
            val nowMs = System.currentTimeMillis()
            dao.upsertPendingSyncOp(op.copy(status = SyncOutboxStatus.PROCESSING.name, lastAttemptAtEpochMs = nowMs))
            val userDoc = db.collection("users").document(op.userId)
            when (op.entityType) {
                "PRODUCT" -> {
                    val p = dao.getProductById(op.entityId) ?: return false
                    val ref = userDoc.collection("products").document(p.id)
                    val snap = ref.get().await()
                    val payload = mapOf(
                        "userId" to p.userId,
                        "businessId" to p.businessId,
                        "name" to p.name,
                        "category" to p.category,
                        "sku" to p.sku.takeIf { it.isNotBlank() },
                        "baseUnit" to p.baseUnit,
                        "packUnit" to p.packUnit.takeIf { it.isNotBlank() },
                        "packToBaseMultiplier" to p.packToBaseMultiplier,
                        "costPricePaisa" to p.costPricePaisa,
                        "sellingPricePaisa" to p.sellingPricePaisa,
                        "stockBaseUnits" to p.stockBaseUnits,
                        "lowStockThreshold" to p.lowStockThreshold,
                        "photoUri" to p.photoUri,
                        "isDeleted" to (p.isDeleted || op.operation == "DELETE"),
                        "deletedAtEpochMs" to p.deletedAtEpochMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null } as Map<String, Any>
                    if (snap.exists()) ref.update(payload).await()
                    else ref.set(payload + ("createdAt" to FieldValue.serverTimestamp())).await()
                    dao.markProductSyncStatus(p.id, SyncStatus.SYNCED.name)
                }
                "CUSTOMER" -> {
                    val c = dao.getCustomerById(op.entityId) ?: return false
                    val ref = userDoc.collection("customers").document(c.id)
                    val snap = ref.get().await()
                    val payload = mapOf(
                        "userId" to c.userId, "businessId" to c.businessId, "name" to c.name,
                        "phone" to c.phone, "balancePaisa" to c.balancePaisa, "totalSpendPaisa" to c.totalSpendPaisa,
                        "visitCount" to c.visitCount, "onTimePayments" to c.onTimePayments,
                        "isDeleted" to (c.isDeleted || op.operation == "DELETE"),
                        "deletedAtEpochMs" to c.deletedAtEpochMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (snap.exists()) ref.update(payload).await()
                    else ref.set(payload + ("createdAt" to FieldValue.serverTimestamp())).await()
                    dao.markCustomerSyncStatus(c.id, SyncStatus.SYNCED.name)
                }
                "SUPPLIER" -> {
                    val s = dao.getSupplierById(op.entityId) ?: return false
                    val ref = userDoc.collection("suppliers").document(s.id)
                    val snap = ref.get().await()
                    val payload = mapOf(
                        "userId" to s.userId, "businessId" to s.businessId, "name" to s.name,
                        "phone" to s.phone, "payablePaisa" to s.payablePaisa,
                        "isDeleted" to (s.isDeleted || op.operation == "DELETE"),
                        "deletedAtEpochMs" to s.deletedAtEpochMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (snap.exists()) ref.update(payload).await()
                    else ref.set(payload + ("createdAt" to FieldValue.serverTimestamp())).await()
                    dao.markSupplierSyncStatus(s.id, SyncStatus.SYNCED.name)
                }
                "SALE" -> {
                    val s = dao.getSaleById(op.entityId) ?: return false
                    val ref = userDoc.collection("sales").document(s.id)
                    val snap = ref.get().await()
                    if (snap.exists()) {
                        val remoteStatus = snap.getString("status")
                        if (remoteStatus == "COMPLETED" && (s.status == "RETURNED" || s.status == "CANCELLED")) {
                            ref.update(mapOf("status" to s.status, "updatedAt" to FieldValue.serverTimestamp())).await()
                        }
                    } else {
                        val payload = mapOf(
                            "userId" to s.userId, "businessId" to s.businessId, "clientRequestId" to s.clientRequestId,
                            "customerId" to s.customerId, "customerName" to s.customerName,
                            "subtotalPaisa" to s.subtotalPaisa, "discountPaisa" to s.discountPaisa, "taxPaisa" to s.taxPaisa,
                            "totalPaisa" to s.totalPaisa, "cogsPaisa" to s.cogsPaisa, "cashPaidPaisa" to s.cashPaidPaisa,
                            "digitalPaidPaisa" to s.digitalPaidPaisa, "creditPaisa" to s.creditPaisa,
                            "paymentMethod" to s.paymentMethod, "status" to s.status, "itemsSummary" to s.itemsSummary,
                            "createdAtEpochMs" to s.createdAtEpochMs,
                            "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null } as Map<String, Any>
                        ref.set(payload).await()
                    }
                    dao.markSaleSyncStatus(s.id, SyncStatus.SYNCED.name)
                }
                "PURCHASE" -> {
                    val p = dao.getPurchaseById(op.entityId) ?: return false
                    val ref = userDoc.collection("purchases").document(p.id)
                    val snap = ref.get().await()
                    if (snap.exists()) {
                        val remoteStatus = snap.getString("status")
                        if (remoteStatus == "COMPLETED" && p.status == "RETURNED") {
                            ref.update(mapOf("status" to p.status, "updatedAt" to FieldValue.serverTimestamp())).await()
                        }
                    } else {
                        ref.set(
                            mapOf(
                                "userId" to p.userId, "businessId" to p.businessId, "clientRequestId" to p.clientRequestId,
                                "supplierId" to p.supplierId, "supplierName" to p.supplierName,
                                "totalPaisa" to p.totalPaisa, "paidPaisa" to p.paidPaisa, "creditPayablePaisa" to p.creditPayablePaisa,
                                "status" to p.status, "itemsSummary" to p.itemsSummary,
                                "createdAtEpochMs" to p.createdAtEpochMs,
                                "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                    dao.markPurchaseSyncStatus(p.id, SyncStatus.SYNCED.name)
                }
                "LEDGER" -> {
                    val l = dao.getLedgerEntryById(op.entityId) ?: return false
                    val ref = userDoc.collection("ledgerEntries").document(l.id)
                    if (!ref.get().await().exists()) {
                        val payload = mapOf(
                            "userId" to l.userId, "businessId" to l.businessId, "partyType" to l.partyType,
                            "partyId" to l.partyId, "partyName" to l.partyName, "entryType" to l.entryType,
                            "amountPaisa" to l.amountPaisa, "sourceId" to l.sourceId.takeIf { it.isNotBlank() },
                            "note" to l.note, "createdAtEpochMs" to l.createdAtEpochMs,
                            "createdAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null } as Map<String, Any>
                        ref.set(payload).await()
                    }
                    dao.markLedgerSyncStatus(l.id, SyncStatus.SYNCED.name)
                }
                "MOVEMENT" -> {
                    val m = dao.getInventoryMovementById(op.entityId) ?: return false
                    val ref = userDoc.collection("inventoryMovements").document(m.id)
                    if (!ref.get().await().exists()) {
                        val payload = mapOf(
                            "userId" to m.userId, "businessId" to m.businessId, "productId" to m.productId,
                            "productName" to m.productName, "deltaBaseUnits" to m.deltaBaseUnits, "reason" to m.reason,
                            "sourceId" to m.sourceId.takeIf { it.isNotBlank() }, "note" to m.note,
                            "createdAtEpochMs" to m.createdAtEpochMs, "createdAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null } as Map<String, Any>
                        ref.set(payload).await()
                    }
                    dao.markMovementSyncStatus(m.id, SyncStatus.SYNCED.name)
                }
                "EXPENSE" -> {
                    val e = dao.getExpenseById(op.entityId) ?: return false
                    val ref = userDoc.collection("expenses").document(e.id)
                    if (!ref.get().await().exists()) {
                        ref.set(
                            mapOf(
                                "userId" to e.userId, "businessId" to e.businessId, "category" to e.category,
                                "amountPaisa" to e.amountPaisa, "note" to e.note,
                                "createdAtEpochMs" to e.createdAtEpochMs, "createdAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                    dao.markExpenseSyncStatus(e.id, SyncStatus.SYNCED.name)
                }
                "SUPPORT_TICKET" -> {
                    val t = dao.getSupportTicketById(op.entityId) ?: return false
                    db.collection("supportTickets").document(t.id).set(
                        mapOf(
                            "userId" to t.userId,
                            "businessId" to t.businessId,
                            "businessName" to t.businessName,
                            "profileId" to t.profileId.takeIf { it.isNotBlank() },
                            "accountType" to t.accountType.takeIf { it.isNotBlank() },
                            "ticketType" to t.ticketType,
                            "featureKey" to t.featureKey.takeIf { it.isNotBlank() },
                            "subject" to t.subject,
                            "message" to t.message,
                            "status" to t.status,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null },
                        SetOptions.merge()
                    ).await()
                    dao.markTicketSyncStatus(t.id, SyncStatus.SYNCED.name)
                }
                "VERIFICATION_APP" -> {
                    val v = dao.getVerificationApplicationById(op.entityId) ?: return false
                    val resolvedProfileId = v.profileId.ifBlank {
                        dao.getBusinessById(v.businessId)?.profileId.orEmpty()
                    }
                    val verRef = db.collection("verificationApplications").document(v.applicationId)
                    val verSnap = verRef.get().await()
                    if (verSnap.exists()) {
                        verRef.update(
                            mapOf(
                                "evidenceUri" to v.evidenceUri,
                                "evidenceNote" to v.notes,
                                "status" to VerificationStatus.PENDING.name,
                                "submittedAtEpochMs" to v.submittedAtEpochMs,
                                "updatedAtEpochMs" to v.updatedAtEpochMs
                            )
                        ).await()
                    } else {
                        val ownerEmail = dao.getBusinessById(v.businessId)?.ownerEmail.orEmpty()
                            .ifBlank { auth.currentUser?.email.orEmpty() }.take(200)
                        verRef.set(
                            mapOf(
                                "applicationId" to v.applicationId,
                                "businessId" to v.businessId,
                                "profileId" to resolvedProfileId,
                                "applicantUid" to v.applicantUid,
                                "businessType" to v.accountType,
                                "businessName" to v.businessName,
                                "ownerName" to v.ownerName,
                                "ownerEmail" to ownerEmail,
                                "phone" to v.phone,
                                "city" to v.city,
                                "evidenceNote" to v.notes,
                                "evidenceUri" to v.evidenceUri,
                                "status" to VerificationStatus.PENDING.name,
                                "submittedAtEpochMs" to v.submittedAtEpochMs,
                                "updatedAtEpochMs" to v.updatedAtEpochMs
                            )
                        ).await()
                    }
                    dao.upsertVerificationApplication(
                        v.copy(
                            profileId = resolvedProfileId,
                            syncStatus = SyncStatus.SYNCED.name
                        )
                    )
                }
                "OWNER_MESSAGE_READ" -> {
                    val msg = dao.getOwnerMessageById(op.entityId) ?: return false
                    if (msg.recipientUid == op.userId) {
                        db.collection("ownerMessages").document(msg.messageId).set(
                            mapOf(
                                "readStatus" to "READ",
                                "readAtEpochMs" to (msg.readAtEpochMs.takeIf { it > 0L } ?: nowMs),
                                "deliveryStatus" to "READ"
                            ),
                            SetOptions.merge()
                        ).await()
                        dao.markOwnerMessageSyncStatus(msg.messageId, SyncStatus.SYNCED.name)
                    }
                }
                "MESSAGE_RECEIPT" -> {
                    val receipt = dao.getMessageReceiptById(op.entityId)
                    val meta = runCatching { JSONObject(op.payloadJson) }.getOrNull()
                    val msgId = receipt?.messageId ?: meta?.optString("messageId").orEmpty()
                    if (msgId.isBlank()) return false
                    val readAt = receipt?.readAtEpochMs?.takeIf { it > 0L }
                        ?: meta?.optLong("readAtEpochMs", nowMs)?.takeIf { it > 0L }
                        ?: nowMs
                    userDoc.collection("messageReceipts").document(msgId).set(
                        mapOf(
                            "messageId" to msgId,
                            "userId" to op.userId,
                            "readStatus" to "READ",
                            "readAtEpochMs" to readAt,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).await()
                    dao.markMessageReceiptSyncStatus(op.entityId, SyncStatus.SYNCED.name)

                    val msg = dao.getOwnerMessageById(msgId)
                    if (msg != null && msg.recipientUid == op.userId) {
                        db.collection("ownerMessages").document(msgId).set(
                            mapOf(
                                "readStatus" to "READ",
                                "readAtEpochMs" to readAt,
                                "deliveryStatus" to "READ"
                            ),
                            SetOptions.merge()
                        ).await()
                        dao.markOwnerMessageSyncStatus(msgId, SyncStatus.SYNCED.name)
                    }
                }
                "USER_PROFILE" -> {
                    val profile = dao.getUserProfile(op.entityId) ?: return false
                    val snap = userDoc.get().await()
                    if (!snap.exists()) {
                        val createPayload = mutableMapOf<String, Any>(
                            "uid" to profile.uid,
                            "email" to profile.email,
                            "displayName" to profile.displayName.ifBlank { "Karobar User" },
                            "activeBusinessId" to profile.activeBusinessId,
                            "preferredLanguage" to profile.preferredLanguage.ifBlank { "en" },
                            "registrationState" to profile.registrationState.ifBlank { "USER_PROFILE_PENDING" },
                            "isOwnerAdminCached" to profile.isOwnerAdminCached,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (profile.primaryProfileId.isNotBlank()) {
                            createPayload["primaryProfileId"] = profile.primaryProfileId
                        }
                        if (profile.phone.isNotBlank()) {
                            createPayload["phone"] = profile.phone
                        }
                        userDoc.set(createPayload).await()
                    } else {
                        val updatePayload = mutableMapOf<String, Any>(
                            "displayName" to profile.displayName.ifBlank { "Karobar User" },
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (profile.activeBusinessId.isNotBlank()) {
                            updatePayload["activeBusinessId"] = profile.activeBusinessId
                        }
                        if (snap.getString("primaryProfileId").isNullOrBlank() && profile.primaryProfileId.isNotBlank()) {
                            updatePayload["primaryProfileId"] = profile.primaryProfileId
                        }
                        userDoc.update(updatePayload).await()
                    }
                }
                "SPONSOR_APP" -> {
                    val app = dao.getSponsorApplicationById(op.entityId) ?: return false
                    db.collection("sponsorApplications").document(app.applicationId).set(
                        mapOf(
                            "applicantUid" to app.applicantUid,
                            "businessId" to app.businessId,
                            "businessName" to app.businessName,
                            "contactName" to app.contactName,
                            "contactPhone" to app.contactPhone,
                            "city" to app.city,
                            "category" to app.category,
                            "packageTier" to app.packageTier,
                            "headline" to app.headline,
                            "message" to app.message,
                            "targetPlacement" to app.targetPlacement,
                            "budgetPaisa" to app.budgetPaisa,
                            "state" to app.state,
                            "createdAtEpochMs" to app.createdAtEpochMs,
                            "updatedAtEpochMs" to app.updatedAtEpochMs
                        ),
                        SetOptions.merge()
                    ).await()
                    dao.markSponsorAppSyncStatus(app.applicationId, SyncStatus.SYNCED.name)
                }
                "AD_CAMPAIGN" -> {
                    val ad = dao.getAdCampaignById(op.entityId) ?: return false
                    db.collection("adCampaigns").document(ad.campaignId).set(
                        mapOf(
                            "businessId" to ad.businessId,
                            "ownerUid" to ad.ownerUid,
                            "businessName" to ad.businessName,
                            "sponsorApplicationId" to ad.sponsorApplicationId,
                            "format" to ad.format,
                            "placement" to ad.placement,
                            "headline" to ad.headline,
                            "description" to ad.description,
                            "mediaUrl" to ad.mediaUrl,
                            "thumbnailUrl" to ad.thumbnailUrl,
                            "mediaDurationSec" to ad.mediaDurationSec,
                            "ctaAction" to ad.ctaAction,
                            "destinationUrl" to ad.destinationUrl,
                            "targetCity" to ad.targetCity,
                            "audience" to ad.audience,
                            "amountPaisa" to ad.amountPaisa,
                            "paymentRef" to ad.paymentRef,
                            "approvalStatus" to ad.approvalStatus,
                            "paymentConfirmed" to ad.paymentConfirmed,
                            "paymentReceiptId" to ad.paymentReceiptId,
                            "status" to ad.status,
                            "startAtEpochMs" to ad.startAtEpochMs,
                            "expiresAtEpochMs" to ad.expiresAtEpochMs,
                            "dailyStartMinute" to ad.dailyStartMinute,
                            "dailyEndMinute" to ad.dailyEndMinute,
                            "timezoneId" to ad.timezoneId,
                            "priority" to ad.priority,
                            "maxDailyFrequency" to ad.maxDailyFrequency,
                            "impressionsCount" to ad.impressionsCount,
                            "clicksCount" to ad.clicksCount,
                            "createdAtEpochMs" to ad.createdAtEpochMs,
                            "updatedAtEpochMs" to ad.updatedAtEpochMs
                        ),
                        SetOptions.merge()
                    ).await()
                    dao.markAdCampaignSyncStatus(ad.campaignId, SyncStatus.SYNCED.name)
                }
                "BUSINESS" -> {
                    val biz = dao.getBusinessById(op.entityId) ?: return false
                    val bType = BusinessType.fromRaw(biz.businessType)
                    val meta = runCatching { JSONObject(op.payloadJson) }.getOrNull()
                    val catalogSummary = meta?.optString("catalogSummary").orEmpty()
                        .ifBlank { "${biz.category} wholesale supply" }.take(500)
                    val moqText = meta?.optString("moqText").orEmpty()
                        .ifBlank { "10 Units MOQ" }.take(200)

                    if (biz.profileId.isBlank()) {
                        val counterKey = if (bType == BusinessType.WHOLESALER) "wholesaler" else "retailer"
                        val prefix = ProfileIdFormat.prefix(bType)
                        val lockId = "${biz.ownerUid}_${bType.name}"
                        val allocatedId = db.runTransaction { tx ->
                            val lockRef = db.collection("profileProvisioningLocks").document(lockId)
                            val counterRef = db.collection("profileIdCounters").document(counterKey)
                            val existingBizRef = db.collection("businesses").document(biz.id)
                            val userSnap = tx.get(userDoc)
                            val lockSnap = tx.get(lockRef)
                            val counterSnap = tx.get(counterRef)
                            val existingBizSnap = tx.get(existingBizRef)
                            if (existingBizSnap.exists()) {
                                val remoteId = existingBizSnap.getString("profileId").orEmpty()
                                if (remoteId.isNotBlank()) return@runTransaction remoteId
                            }
                            if (lockSnap.exists()) {
                                return@runTransaction lockSnap.getString("profileId").orEmpty()
                            }
                            val seqToAllocate = if (counterSnap.exists()) {
                                (counterSnap.getLong("nextSeq") ?: 1L).coerceAtLeast(1L)
                            } else 1L
                            val nextSeqAfter = seqToAllocate + 1L
                            val newId = ProfileIdFormat.format(bType, seqToAllocate)
                            val indexRef = db.collection("profileIdIndex").document(newId)
                            val indexSnap = tx.get(indexRef)
                            check(!indexSnap.exists()) { "Profile ID $newId already exists" }

                            if (counterSnap.exists()) {
                                tx.update(counterRef, mapOf("nextSeq" to nextSeqAfter, "updatedAt" to FieldValue.serverTimestamp()))
                            } else {
                                tx.set(counterRef, mapOf("prefix" to prefix, "nextSeq" to nextSeqAfter, "updatedAt" to FieldValue.serverTimestamp()))
                            }
                            tx.set(
                                lockRef,
                                mapOf(
                                    "uid" to biz.ownerUid,
                                    "businessId" to biz.id,
                                    "profileId" to newId,
                                    "businessType" to biz.businessType,
                                    "createdAtEpochMs" to nowMs,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                            tx.set(
                                indexRef,
                                mapOf(
                                    "profileId" to newId,
                                    "businessId" to biz.id,
                                    "ownerUid" to biz.ownerUid,
                                    "businessType" to biz.businessType,
                                    "createdAtEpochMs" to nowMs
                                )
                            )

                            tx.set(
                                existingBizRef,
                                mapOf(
                                    "ownerUid" to biz.ownerUid,
                                    "name" to biz.name,
                                    "nameLower" to biz.name.lowercase(java.util.Locale.ROOT),
                                    "ownerName" to biz.ownerName,
                                    "ownerEmail" to biz.ownerEmail,
                                    "businessType" to biz.businessType,
                                    "status" to biz.status,
                                    "city" to biz.city,
                                    "phone" to biz.phone,
                                    "category" to biz.category,
                                    "taxRateBps" to biz.taxRateBps,
                                    "allowNegativeStock" to biz.allowNegativeStock,
                                    "subscriptionStatus" to biz.subscriptionStatus,
                                    "subscriptionExpiresAtEpochMs" to biz.subscriptionExpiresAtEpochMs,
                                    "profileId" to newId,
                                    "verificationStatus" to VerificationStatus.PENDING.name,
                                    "verificationUpdatedAtEpochMs" to nowMs,
                                    "verificationNote" to "",
                                    "ownerFeaturesUnlocked" to false,
                                    "createdAtEpochMs" to biz.createdAtEpochMs,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                            if (bType == BusinessType.WHOLESALER) {
                                tx.set(
                                    db.collection("publicWholesalers").document(biz.id),
                                    mapOf(
                                        "businessId" to biz.id,
                                        "ownerUid" to biz.ownerUid,
                                        "name" to biz.name,
                                        "city" to biz.city,
                                        "category" to biz.category,
                                        "approvalStatus" to "PENDING_APPROVAL",
                                        "catalogSummary" to catalogSummary,
                                        "moqText" to moqText,
                                        "ratingAvg" to 0.0,
                                        "ratingCount" to 0,
                                        "ratingSum" to 0,
                                        "sponsoredUntilEpochMs" to 0L,
                                        "profileId" to newId,
                                        "createdAt" to FieldValue.serverTimestamp(),
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                            tx.set(
                                db.collection("verificationApplications").document("ver_${biz.id}"),
                                mapOf(
                                    "applicationId" to "ver_${biz.id}",
                                    "businessId" to biz.id,
                                    "profileId" to newId,
                                    "applicantUid" to biz.ownerUid,
                                    "businessType" to biz.businessType,
                                    "businessName" to biz.name,
                                    "ownerName" to biz.ownerName,
                                    "ownerEmail" to biz.ownerEmail,
                                    "phone" to biz.phone,
                                    "city" to biz.city,
                                    "evidenceNote" to "Offline registration synced.",
                                    "evidenceUri" to "",
                                    "status" to VerificationStatus.PENDING.name,
                                    "submittedAtEpochMs" to nowMs,
                                    "updatedAtEpochMs" to nowMs
                                )
                            )
                            if (!userSnap.exists()) {
                                tx.set(
                                    userDoc,
                                    mapOf(
                                        "uid" to biz.ownerUid,
                                        "email" to biz.ownerEmail,
                                        "displayName" to biz.ownerName.ifBlank { biz.name },
                                        "activeBusinessId" to biz.id,
                                        "primaryProfileId" to newId,
                                        "phone" to biz.phone,
                                        "preferredLanguage" to "en",
                                        "registrationState" to if (biz.businessType == "RETAILER") "DASHBOARD_OPERATIONAL" else "OWNER_REVIEW_REQUIRED",
                                        "createdAt" to FieldValue.serverTimestamp(),
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            } else {
                                val userUpdate = mutableMapOf<String, Any>(
                                    "activeBusinessId" to biz.id,
                                    "registrationState" to if (biz.businessType == "RETAILER") "DASHBOARD_OPERATIONAL" else "OWNER_REVIEW_REQUIRED",
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                                if (userSnap.getString("primaryProfileId").isNullOrBlank()) {
                                    userUpdate["primaryProfileId"] = newId
                                }
                                tx.update(userDoc, userUpdate)
                            }
                            newId
                        }.await()

                        if (allocatedId.isNotBlank()) {
                            dao.upsertBusiness(biz.copy(profileId = allocatedId, syncStatus = SyncStatus.SYNCED.name))
                            dao.getUserProfile(biz.ownerUid)?.let { up ->
                                dao.upsertUserProfile(
                                    up.copy(
                                        primaryProfileId = up.primaryProfileId.ifBlank { allocatedId },
                                        activeBusinessId = biz.id,
                                        updatedAtEpochMs = nowMs
                                    )
                                )
                            }
                        } else {
                            dao.markBusinessSyncStatus(biz.id, SyncStatus.SYNCED.name)
                        }
                    } else {
                        val bizRef = db.collection("businesses").document(biz.id)
                        bizRef.update(
                            mapOf(
                                "name" to biz.name,
                                "nameLower" to biz.name.lowercase(java.util.Locale.ROOT),
                                "city" to biz.city,
                                "phone" to biz.phone,
                                "category" to biz.category,
                                "taxRateBps" to biz.taxRateBps,
                                "allowNegativeStock" to biz.allowNegativeStock,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        if (biz.businessType == "WHOLESALER") {
                            val pubRef = db.collection("publicWholesalers").document(biz.id)
                            if (pubRef.get().await().exists()) {
                                pubRef.update(
                                    mapOf(
                                        "name" to biz.name,
                                        "city" to biz.city,
                                        "category" to biz.category,
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                ).await()
                            }
                        }
                        dao.markBusinessSyncStatus(biz.id, SyncStatus.SYNCED.name)
                    }
                }
            }
            dao.deletePendingSyncOp(op.id)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "sync/${op.entityType}/${op.entityId}")
            val permanent = isPermanentFailure(e)
            val prefix = if (permanent) "PERM_FAIL:" else "TRANSIENT:"
            dao.upsertPendingSyncOp(
                op.copy(
                    status = if (permanent) SyncOutboxStatus.PERMANENT_FAILURE.name else SyncOutboxStatus.RETRY_REQUIRED.name,
                    retryCount = op.retryCount + 1,
                    lastError = "$prefix${e.message.orEmpty()}".take(120),
                    lastAttemptAtEpochMs = System.currentTimeMillis()
                )
            )
            false
        }
    }
}

private fun ProductEntity.toDomain() = ProductItem(
    id = id, userId = userId, businessId = businessId, name = name, category = category, sku = sku,
    baseUnit = baseUnit, packUnit = packUnit, packToBaseMultiplier = packToBaseMultiplier,
    costPricePaisa = costPricePaisa, sellingPricePaisa = sellingPricePaisa,
    stockBaseUnits = stockBaseUnits, lowStockThreshold = lowStockThreshold,
    photoUri = photoUri, syncStatus = SyncStatus.fromRaw(syncStatus)
)

private fun CustomerEntity.toDomain() = CustomerItem(
    id = id, userId = userId, businessId = businessId, name = name, phone = phone,
    balancePaisa = balancePaisa, totalSpendPaisa = totalSpendPaisa, visitCount = visitCount,
    onTimePayments = onTimePayments, syncStatus = SyncStatus.fromRaw(syncStatus)
)

private fun SupplierEntity.toDomain() = SupplierItem(
    id = id, userId = userId, businessId = businessId, name = name, phone = phone,
    payablePaisa = payablePaisa, syncStatus = SyncStatus.fromRaw(syncStatus)
)

private fun SaleEntity.toDomain() = SaleRecord(
    id = id, businessId = businessId, clientRequestId = clientRequestId,
    customerId = customerId, customerName = customerName, subtotalPaisa = subtotalPaisa,
    discountPaisa = discountPaisa, taxPaisa = taxPaisa, totalPaisa = totalPaisa,
    cogsPaisa = cogsPaisa, cashPaidPaisa = cashPaidPaisa, digitalPaidPaisa = digitalPaidPaisa,
    creditPaisa = creditPaisa, paymentMethod = PaymentMethod.fromRaw(paymentMethod),
    status = SaleStatus.fromRaw(status), itemsSummary = itemsSummary,
    createdAtEpochMs = createdAtEpochMs, syncStatus = SyncStatus.fromRaw(syncStatus)
)

private fun PurchaseEntity.toDomain() = PurchaseRecord(
    id = id, businessId = businessId, clientRequestId = clientRequestId,
    supplierId = supplierId, supplierName = supplierName, totalPaisa = totalPaisa,
    paidPaisa = paidPaisa, creditPayablePaisa = creditPayablePaisa,
    status = PurchaseStatus.fromRaw(status), itemsSummary = itemsSummary,
    createdAtEpochMs = createdAtEpochMs, syncStatus = SyncStatus.fromRaw(syncStatus)
)

private fun LedgerEntryEntity.toDomain() = LedgerEntryRecord(
    id = id, businessId = businessId, partyType = PartyType.fromRaw(partyType),
    partyId = partyId, partyName = partyName, entryType = LedgerEntryType.fromRaw(entryType),
    amountPaisa = amountPaisa, sourceId = sourceId, note = note,
    createdAtEpochMs = createdAtEpochMs, syncStatus = SyncStatus.fromRaw(syncStatus)
)

private fun InventoryMovementEntity.toDomain() = InventoryMovementRecord(
    id = id, businessId = businessId, productId = productId, productName = productName,
    deltaBaseUnits = deltaBaseUnits, reason = MovementReason.fromRaw(reason),
    sourceId = sourceId, note = note, createdAtEpochMs = createdAtEpochMs,
    syncStatus = SyncStatus.fromRaw(syncStatus)
)

private fun ExpenseEntity.toDomain() = ExpenseRecord(
    id = id, businessId = businessId, category = category, amountPaisa = amountPaisa,
    note = note, createdAtEpochMs = createdAtEpochMs, syncStatus = SyncStatus.fromRaw(syncStatus)
)
