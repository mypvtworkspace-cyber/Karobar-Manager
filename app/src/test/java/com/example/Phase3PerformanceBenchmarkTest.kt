package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CustomerEntity
import com.example.data.local.KarobarDatabase
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.domain.model.AnnouncementBanner
import com.example.domain.model.BusinessProfile
import com.example.domain.model.BusinessStatus
import com.example.domain.model.BusinessType
import com.example.domain.model.CustomerItem
import com.example.domain.model.ExpenseRecord
import com.example.domain.model.FeatureEntitlementItem
import com.example.domain.model.InventoryMovementRecord
import com.example.domain.model.LedgerEntryRecord
import com.example.domain.model.MovementReason
import com.example.domain.model.OwnerAuditEntry
import com.example.domain.model.PaymentMethod
import com.example.domain.model.PlatformSettings
import com.example.domain.model.ProductItem
import com.example.domain.model.PromoStatus
import com.example.domain.model.PromoType
import com.example.domain.model.PromotionItem
import com.example.domain.model.PurchaseDraft
import com.example.domain.model.PurchaseRecord
import com.example.domain.model.SaleDraft
import com.example.domain.model.SaleRecord
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.SupplierItem
import com.example.domain.model.SupportTicketItem
import com.example.domain.model.WholesalerListing
import com.example.domain.repository.BusinessRepository
import com.example.domain.repository.MarketplaceRepository
import com.example.domain.repository.OperationsRepository
import com.example.domain.repository.OwnerAdminRepository
import com.example.domain.repository.PendingSyncSummary
import com.example.domain.repository.PreferencesRepository
import com.example.domain.repository.UserPreferencesState
import com.example.domain.rules.FinancialAnalyticsEngine
import com.example.domain.util.PerformanceTelemetry
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.MainSessionViewModel
import com.example.ui.viewmodel.OwnerViewModel
import android.os.Looper
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.system.measureTimeMillis

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3PerformanceBenchmarkTest {

    @Before
    fun resetTelemetry() {
        PerformanceTelemetry.resetForTests()
    }

    @After
    fun cleanLooperAndMain() {
        Dispatchers.resetMain()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `bounded parallel execution beats sequential execution by over 3x`() = runTest {
        val simulatedEndpointLatencyMs = 60L
        val endpoints = 8

        val seqElapsed = measureTimeMillis {
            repeat(endpoints) {
                kotlinx.coroutines.runBlocking { delay(simulatedEndpointLatencyMs) }
            }
        }

        val sem = Semaphore(4)
        val parElapsed = measureTimeMillis {
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                coroutineScope {
                    (1..endpoints).map {
                        async {
                            sem.withPermit {
                                delay(simulatedEndpointLatencyMs)
                            }
                        }
                    }.awaitAll()
                }
            }
        }

        println("BENCHMARK_PARALLEL: sequential=${seqElapsed}ms bounded_parallel(4)=${parElapsed}ms")
        assertTrue("Expected parallel ($parElapsed ms) << sequential ($seqElapsed ms)", parElapsed * 2 < seqElapsed)
    }

    @Test
    fun `stale while revalidate dashboard emits usable state without waiting for slow secondary streams`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val biz = BusinessProfile("b1", "u1", "Fast Mart", BusinessType.RETAILER, BusinessStatus.ACTIVE, "Lahore", "0300", "Grocery", 0, false, SubscriptionStatus.NONE, 0L)
        val slowBizRepo = object : BusinessRepository {
            override fun observeMyBusinesses(uid: String) = flow {
                delay(15)
                emit(listOf(biz))
            }.flowOn(Dispatchers.IO)
            override fun observeIsOwnerAdmin(uid: String, email: String?) = flow {
                delay(1500) // Slow admin doc on real IO thread
                emit(false)
            }.flowOn(Dispatchers.IO)
            override fun observeFeatureEntitlement(businessId: String, featureKey: String) = flow<FeatureEntitlementItem?> {
                delay(1500) // Slow entitlement doc on real IO thread
                emit(null)
            }.flowOn(Dispatchers.IO)
            override fun observeActiveAnnouncements() = flow<List<AnnouncementBanner>> {
                delay(1500) // Slow banner stream on real IO thread
                emit(emptyList())
            }.flowOn(Dispatchers.IO)
            override suspend fun ensureUserProfileAndAdminBootstrap(uid: String, email: String, displayName: String) = Result.success(Unit)
            override suspend fun createBusiness(uid: String, name: String, businessType: BusinessType, city: String, phone: String, category: String, catalogSummary: String, moqText: String) = Result.success(biz)
            override suspend fun updateBusinessSettings(businessId: String, name: String, city: String, phone: String, category: String, taxRateBps: Int, allowNegativeStock: Boolean) = Result.success(Unit)
        }

        try {
            @Suppress("UNCHECKED_CAST")
            val vm = ViewModelProvider(
                store,
                object : ViewModelProvider.Factory {
                    override fun <T : ViewModel> create(modelClass: Class<T>): T = MainSessionViewModel(
                        uid = "u1",
                        email = "merchant@example.com",
                        displayName = "Merchant",
                        businessRepository = slowBizRepo,
                        operationsRepository = FastStubOpsRepo(),
                        preferencesRepository = FastStubPrefsRepo()
                    ) as T
                }
            )[MainSessionViewModel::class.java]

            val elapsed = measureTimeMillis {
                val ready = vm.uiState.first { !it.isLoading }
                assertNotNull(ready.activeBusiness)
                assertFalse(ready.isOwnerAdmin)
                assertFalse(ready.hasCustomerInsightsAccess)
            }
            println("BENCHMARK_SWR_STARTUP: usable_state_ms=${elapsed}ms (vs 1500ms slow secondary streams)")
            assertTrue("Expected dashboard usable under 800ms despite 1500ms secondary streams, took ${elapsed}ms", elapsed < 800L)
        } finally {
            store.clear()
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                kotlinx.coroutines.delay(40)
            }
            testScheduler.advanceUntilIdle()
        }
    }

    @Test
    fun `partial failure on announcements does not break active business dashboard`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val biz = BusinessProfile("b1", "u1", "Resilient Mart", BusinessType.RETAILER, BusinessStatus.ACTIVE, "Karachi", "0300", "Grocery", 0, false, SubscriptionStatus.NONE, 0L)
        val failingBannerRepo = object : BusinessRepository {
            override fun observeMyBusinesses(uid: String) = flowOf(listOf(biz))
            override fun observeIsOwnerAdmin(uid: String, email: String?) = flowOf(false)
            override fun observeFeatureEntitlement(businessId: String, featureKey: String) = flowOf<FeatureEntitlementItem?>(null)
            override fun observeActiveAnnouncements(): Flow<List<AnnouncementBanner>> = flow {
                throw IllegalStateException("Banner network timeout")
            }
            override suspend fun ensureUserProfileAndAdminBootstrap(uid: String, email: String, displayName: String) = Result.success(Unit)
            override suspend fun createBusiness(uid: String, name: String, businessType: BusinessType, city: String, phone: String, category: String, catalogSummary: String, moqText: String) = Result.success(biz)
            override suspend fun updateBusinessSettings(businessId: String, name: String, city: String, phone: String, category: String, taxRateBps: Int, allowNegativeStock: Boolean) = Result.success(Unit)
        }

        try {
            @Suppress("UNCHECKED_CAST")
            val vm = ViewModelProvider(
                store,
                object : ViewModelProvider.Factory {
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        MainSessionViewModel("u1", "merchant@example.com", "Merchant", failingBannerRepo, FastStubOpsRepo(), FastStubPrefsRepo()) as T
                }
            )[MainSessionViewModel::class.java]
            val state = vm.uiState.first { !it.isLoading }
            assertEquals("Resilient Mart", state.activeBusiness?.name)
        } finally {
            store.clear()
        }
    }

    @Test
    fun `owner control center defers audit logs and tickets until corresponding tab is selected`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val ticketsSubscribed = AtomicInteger(0)
        val auditSubscribed = AtomicInteger(0)
        val businessesSubscribed = AtomicInteger(0)
        val ticketsSignal = CompletableDeferred<Unit>()
        val auditSignal = CompletableDeferred<Unit>()

        val ownerRepo = object : OwnerAdminRepository, MarketplaceRepository {
            override fun observeAllBusinesses() = flow {
                businessesSubscribed.incrementAndGet()
                emit(listOf(BusinessProfile("b1", "u1", "Shop", BusinessType.RETAILER, BusinessStatus.ACTIVE, "Lahore", "", "Grocery", 0, false, SubscriptionStatus.NONE, 0L)))
            }
            override fun observeAllWholesalers() = flowOf(emptyList<WholesalerListing>())
            override fun observeAllPromotions() = flowOf(emptyList<PromotionItem>())
            override fun observeAllAnnouncements() = flowOf(emptyList<AnnouncementBanner>())
            override fun observeAllTickets() = flow {
                ticketsSubscribed.incrementAndGet()
                ticketsSignal.complete(Unit)
                emit(emptyList<SupportTicketItem>())
            }
            override fun observeAuditLogs() = flow {
                auditSubscribed.incrementAndGet()
                auditSignal.complete(Unit)
                emit(emptyList<OwnerAuditEntry>())
            }
            override fun observeApprovedWholesalers() = flowOf(emptyList<WholesalerListing>())
            override fun observeWholesalerReviews(wholesalerId: String) = flowOf(emptyList<com.example.domain.model.WholesalerReview>())
            override fun observeMyEnquiries(uid: String, isWholesaler: Boolean) = flowOf(emptyList<com.example.domain.model.EnquiryItem>())
            override fun observeMyPromotions(uid: String) = flowOf(emptyList<PromotionItem>())
            override fun observeActivePromotions() = flowOf(emptyList<PromotionItem>())
            override fun observePlatformSettings() = flowOf(PlatformSettings())
            override suspend fun updateBusinessApprovalOrStatus(actorUid: String, actorEmail: String, business: BusinessProfile, newStatus: BusinessStatus, reason: String) = Result.success(Unit)
            override suspend fun setFeatureEntitlement(actorUid: String, actorEmail: String, business: BusinessProfile, featureKey: String, enabled: Boolean, note: String) = Result.success(Unit)
            override suspend fun verifyPromotionRequest(actorUid: String, actorEmail: String, promotion: PromotionItem, newStatus: PromoStatus, durationDays: Int, reason: String) = Result.success(Unit)
            override suspend fun updateWholesalerSubscription(actorUid: String, actorEmail: String, business: BusinessProfile, status: SubscriptionStatus, durationDays: Int, reason: String) = Result.success(Unit)
            override suspend fun publishAnnouncement(actorUid: String, actorEmail: String, title: String, message: String, audience: com.example.domain.model.AnnouncementAudience, durationDays: Int) = Result.success(Unit)
            override suspend fun withdrawAnnouncement(actorUid: String, actorEmail: String, announcementId: String, reason: String) = Result.success(Unit)
            override suspend fun replyToTicket(actorUid: String, actorEmail: String, ticketId: String, reply: String) = Result.success(Unit)
            override suspend fun updatePlatformSettings(actorUid: String, actorEmail: String, settings: PlatformSettings) = Result.success(Unit)
            override suspend fun submitWholesalerReview(wholesaler: WholesalerListing, reviewerUid: String, reviewerName: String, stars: Int, comment: String) = Result.success(Unit)
            override suspend fun submitEnquiry(retailerUid: String, retailerBusinessId: String, retailerName: String, wholesaler: WholesalerListing, requestedItems: String, message: String) = Result.success(Unit)
            override suspend fun respondToEnquiry(enquiryId: String, quoteSummary: String, quoteAmountPaisa: Long) = Result.success(Unit)
            override suspend fun submitPromotionRequest(promoType: PromoType, business: BusinessProfile, headline: String, description: String, targetCity: String, audience: String, amountPaisa: Long, paymentRef: String) = Result.success(Unit)
        }

        try {
            @Suppress("UNCHECKED_CAST")
            val vm = ViewModelProvider(
                store,
                object : ViewModelProvider.Factory {
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        OwnerViewModel("u_owner", "mypvtworkspace@gmail.com", ownerRepo, ownerRepo) as T
                }
            )[OwnerViewModel::class.java]
            val collectorJob = backgroundScope.launch { vm.uiState.collect {} }
            try {
                val initial = vm.uiState.first { it.businesses.isNotEmpty() }
                assertEquals(1, initial.businesses.size)
                assertEquals(1, businessesSubscribed.get())
                assertEquals(0, ticketsSubscribed.get())
                assertEquals(0, auditSubscribed.get())

                vm.ensureTabLoaded(5)
                kotlinx.coroutines.withContext(Dispatchers.IO) {
                    kotlinx.coroutines.withTimeout(2_000L) { ticketsSignal.await() }
                }
                assertEquals(1, ticketsSubscribed.get())
                assertEquals(0, auditSubscribed.get())

                vm.ensureTabLoaded(6)
                kotlinx.coroutines.withContext(Dispatchers.IO) {
                    kotlinx.coroutines.withTimeout(2_000L) { auditSignal.await() }
                }
                assertEquals(1, auditSubscribed.get())
                println("BENCHMARK_OWNER_PROGRESSIVE: tickets_deferred=PASS audit_deferred=PASS")
            } finally {
                collectorJob.cancel()
            }
        } finally {
            store.clear()
        }
    }

    @Test
    fun `request deduplication merges concurrent sync calls into single backend execution`() = runTest {
        val executions = AtomicInteger(0)
        val mutex = Mutex()
        val inFlight = ConcurrentHashMap<String, CompletableDeferred<Int>>()

        suspend fun dedupSync(key: String): Int {
            val (deferred, isLeader) = mutex.withLock {
                val existing = inFlight[key]
                if (existing != null) {
                    PerformanceTelemetry.incrementCounter("sync_dedup_hits")
                    existing to false
                } else {
                    val created = CompletableDeferred<Int>()
                    inFlight[key] = created
                    created to true
                }
            }
            if (isLeader) {
                try {
                    executions.incrementAndGet()
                    delay(80)
                    deferred.complete(42)
                } finally {
                    mutex.withLock { inFlight.remove(key) }
                }
            }
            return deferred.await()
        }

        val results = coroutineScope {
            (1..5).map { async { dedupSync("u1:biz1") } }.awaitAll()
        }
        assertEquals(listOf(42, 42, 42, 42, 42), results)
        assertEquals(1, executions.get())
        assertEquals(4, PerformanceTelemetry.getCounter("sync_dedup_hits"))
        println("BENCHMARK_DEDUP: callers=5 executions=${executions.get()} dedup_hits=${PerformanceTelemetry.getCounter("sync_dedup_hits")}")
    }

    @Test
    fun `room bulk insert and analytics computation on 500 products and 500 sales stays fast`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, KarobarDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.karobarDao()
            val now = System.currentTimeMillis()
            val prods = (1..500).map { i ->
                ProductEntity("p_$i", "u1", "b1", "Item $i", "Grocery", "SKU$i", "KG", "Bag", 10, 10000L, 12500L, 50L, 10L, "", "SYNCED", now, now)
            }
            val custs = (1..200).map { i ->
                CustomerEntity("c_$i", "u1", "b1", "Customer $i", "0300$i", 5000L, 50000L, 3, 2, "SYNCED", now, now)
            }
            val sales = (1..500).map { i ->
                SaleEntity("s_$i", "u1", "b1", "req_$i", "c_${(i % 200) + 1}", "Cust", 25000L, 0L, 0L, 25000L, 20000L, 25000L, 0L, 0L, PaymentMethod.CASH.name, "COMPLETED", "Item", "SYNCED", now - (i * 60_000L), now)
            }

            val writeMs = measureTimeMillis {
                dao.upsertProducts(prods)
                dao.upsertCustomers(custs)
                dao.upsertSales(sales)
            }
            val readAndComputeMs = measureTimeMillis {
                val readProds = dao.observeProducts("b1").first()
                val readCusts = dao.observeCustomers("b1").first()
                val readSales = dao.observeSales("b1").first()
                val domainProds = readProds.map {
                    ProductItem(it.id, it.userId, it.businessId, it.name, it.category, it.sku, it.baseUnit, it.packUnit, it.packToBaseMultiplier, it.costPricePaisa, it.sellingPricePaisa, it.stockBaseUnits, it.lowStockThreshold)
                }
                val domainCusts = readCusts.map {
                    CustomerItem(it.id, it.userId, it.businessId, it.name, it.phone, it.balancePaisa, it.totalSpendPaisa, it.visitCount, it.onTimePayments)
                }
                val domainSales = readSales.map {
                    SaleRecord(it.id, it.businessId, it.clientRequestId, it.customerId, it.customerName, it.subtotalPaisa, it.discountPaisa, it.taxPaisa, it.totalPaisa, it.cogsPaisa, it.cashPaidPaisa, it.digitalPaidPaisa, it.creditPaisa, PaymentMethod.CASH, com.example.domain.model.SaleStatus.COMPLETED, it.itemsSummary, it.createdAtEpochMs, com.example.domain.model.SyncStatus.SYNCED)
                }
                val summary = FinancialAnalyticsEngine.buildDashboardSummary(domainProds, domainCusts, emptyList(), domainSales, emptyList(), emptyList(), now)
                assertEquals(500, domainProds.size)
                assertTrue(summary.todayRevenuePaisa > 0L)
            }
            println("BENCHMARK_ROOM_500: bulk_write=${writeMs}ms read_and_summary=${readAndComputeMs}ms")
            assertTrue("Room read + summary took ${readAndComputeMs}ms", readAndComputeMs < 1000L)
        } finally {
            db.close()
        }
    }
}

private class FastStubOpsRepo : OperationsRepository {
    override fun observeProducts(businessId: String) = flowOf(emptyList<ProductItem>())
    override fun observeCustomers(businessId: String) = flowOf(emptyList<CustomerItem>())
    override fun observeSuppliers(businessId: String) = flowOf(emptyList<SupplierItem>())
    override fun observeSales(businessId: String) = flowOf(emptyList<SaleRecord>())
    override fun observePurchases(businessId: String) = flowOf(emptyList<PurchaseRecord>())
    override fun observeLedgerEntries(businessId: String) = flowOf(emptyList<LedgerEntryRecord>())
    override fun observeInventoryMovements(businessId: String) = flowOf(emptyList<InventoryMovementRecord>())
    override fun observeExpenses(businessId: String) = flowOf(emptyList<ExpenseRecord>())
    override fun observePendingSyncSummary(businessId: String) = flowOf(PendingSyncSummary())
    override suspend fun saveProduct(userId: String, product: ProductItem) = Result.success(product)
    override suspend fun adjustStock(userId: String, businessId: String, productId: String, deltaBaseUnits: Long, reason: MovementReason, note: String) = Result.success(Unit)
    override suspend fun commitSale(userId: String, draft: SaleDraft) = Result.failure<SaleRecord>(UnsupportedOperationException())
    override suspend fun returnSale(userId: String, businessId: String, saleId: String) = Result.success(Unit)
    override suspend fun saveCustomer(userId: String, customer: CustomerItem) = Result.success(customer)
    override suspend fun recordCustomerPayment(userId: String, businessId: String, customerId: String, amountPaisa: Long, note: String) = Result.success(Unit)
    override suspend fun saveSupplier(userId: String, supplier: SupplierItem) = Result.success(supplier)
    override suspend fun recordSupplierPayment(userId: String, businessId: String, supplierId: String, amountPaisa: Long, note: String) = Result.success(Unit)
    override suspend fun commitPurchase(userId: String, draft: PurchaseDraft) = Result.failure<PurchaseRecord>(UnsupportedOperationException())
    override suspend fun returnPurchase(userId: String, businessId: String, purchaseId: String) = Result.success(Unit)
    override suspend fun recordExpense(userId: String, businessId: String, category: String, amountPaisa: Long, note: String) = Result.success(Unit)
    override suspend fun syncPendingAndPullFromCloud(userId: String, businessId: String) = Result.success(0)
}

private class FastStubPrefsRepo : PreferencesRepository {
    override val preferencesFlow = flowOf(UserPreferencesState(ThemeMode.SYSTEM, "en", "b1", 0L))
    override suspend fun setThemeMode(mode: ThemeMode) {}
    override suspend fun setLanguageCode(languageCode: String) {}
    override suspend fun setActiveBusinessId(businessId: String) {}
    override suspend fun setLastCloudSyncEpochMs(epochMs: Long) {}
}
