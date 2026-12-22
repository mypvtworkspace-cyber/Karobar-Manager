package com.example

import android.content.Context
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CustomerEntity
import com.example.data.local.InventoryMovementEntity
import com.example.data.local.KarobarDatabase
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.PendingSyncOpEntity
import com.example.data.local.ProductEntity
import com.example.data.local.PurchaseEntity
import com.example.data.local.PurchaseItemEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SaleItemEntity
import com.example.data.local.SupplierEntity
import com.example.domain.model.BusinessProfile
import com.example.domain.model.BusinessStatus
import com.example.domain.model.BusinessType
import com.example.domain.model.DashboardSummary
import com.example.domain.model.PaymentMethod
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.TimeGreetingPeriod
import com.example.domain.repository.MarketplaceRepository
import com.example.domain.repository.OwnerAdminRepository
import com.example.domain.repository.PendingSyncSummary
import com.example.domain.repository.SupportRepository
import com.example.domain.repository.UserPreferencesState
import com.example.ui.dashboard.BusinessDashboardScreen
import com.example.ui.dashboard.WholesalerDashboardScreen
import com.example.ui.insights.CustomerInsightsScreen
import com.example.ui.owner.OwnerControlCenterScreen
import com.example.ui.pos.PosTerminalScreen
import com.example.ui.theme.KarobarManagerTheme
import com.example.ui.viewmodel.MarketplaceViewModel
import com.example.ui.viewmodel.OperationsUiState
import com.example.ui.viewmodel.OperationsViewModel
import com.example.ui.viewmodel.OwnerControlUiState
import com.example.ui.viewmodel.OwnerViewModel
import com.example.ui.viewmodel.PosCartState
import com.example.ui.viewmodel.SessionUiState
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-mdpi")
class RoomAndUiIntegrationRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var db: KarobarDatabase

    @Before
    fun setupDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, KarobarDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun closeDb() {
        db.close()
    }

    @Test
    fun `room atomic sale updates stock, customer khata, prevents duplicate requestId, and reverses on return`() = runTest {
        val dao = db.karobarDao()
        val now = System.currentTimeMillis()
        dao.upsertProduct(
            ProductEntity("p1", "u1", "b1", "Sugar", "Grocery", "SUG", "KG", "Bori", 50, 12000L, 15000L, 100L, 10L, "", "SYNCED", now, now)
        )
        dao.upsertCustomer(
            CustomerEntity("c1", "u1", "b1", "Hamza Store", "0300", 0L, 0L, 0, 0, "SYNCED", now, now)
        )

        val sale = SaleEntity(
            id = "sale_1", userId = "u1", businessId = "b1", clientRequestId = "idem-123",
            customerId = "c1", customerName = "Hamza Store", subtotalPaisa = 300_000L,
            discountPaisa = 0L, taxPaisa = 0L, totalPaisa = 300_000L, cogsPaisa = 240_000L,
            cashPaidPaisa = 0L, digitalPaidPaisa = 0L, creditPaisa = 300_000L,
            paymentMethod = PaymentMethod.KARZ.name, status = "COMPLETED", itemsSummary = "Sugar x20",
            syncStatus = "PENDING_SYNC", createdAtEpochMs = now, updatedAtEpochMs = now
        )
        val items = listOf(SaleItemEntity("si_1", "sale_1", "b1", "p1", "Sugar", 20L, 15000L, 12000L, 300_000L))
        val movs = listOf(InventoryMovementEntity("m_1", "u1", "b1", "p1", "Sugar", -20L, "SALE", "sale_1", "POS", "PENDING_SYNC", now))
        val ledger = LedgerEntryEntity("l_1", "u1", "b1", "CUSTOMER", "c1", "Hamza Store", "CREDIT_GIVEN", 300_000L, "sale_1", "Credit", "PENDING_SYNC", now)
        val ops = listOf(PendingSyncOpEntity("op_1", "u1", "b1", "SALE", "sale_1", "UPSERT", "PENDING_SYNC", 0, "", now))

        dao.commitSaleAtomically(sale, items, movs, ledger, ops)
        dao.commitSaleAtomically(sale.copy(id = "sale_dup"), items, movs, ledger, ops)

        val updatedProd = dao.getProductById("p1")!!
        val updatedCust = dao.getCustomerById("c1")!!
        assertEquals(80L, updatedProd.stockBaseUnits)
        assertEquals(300_000L, updatedCust.balancePaisa)
        assertEquals(1, updatedCust.visitCount)

        val returnOps = mutableListOf<PendingSyncOpEntity>()
        val returned = dao.returnSaleAtomically("sale_1", "u1", "b1", now + 1000L, "l_rev", "m_rev", returnOps)
        assertTrue(returned)
        assertEquals(100L, dao.getProductById("p1")!!.stockBaseUnits)
        assertEquals(0L, dao.getCustomerById("c1")!!.balancePaisa)
    }

    @Test
    fun `retailer dashboard hides promote CTA while showing KPIs`() {
        val retailerBiz = BusinessProfile("b1", "u1", "Bismillah Kiryana", BusinessType.RETAILER, BusinessStatus.ACTIVE, "Lahore", "0300", "Grocery", 0, false, SubscriptionStatus.NONE, 0L)
        val summary = DashboardSummary(2, 150_000L, 100_000L, 50_000L, 0L, 0L, 40_000L, 35_000L, 25_000L, 10_000L, 1, 500_000L, 650_000L, listOf("Mon" to 150_000L), emptyList())
        val session = SessionUiState(
            isLoading = false,
            businesses = listOf(retailerBiz),
            activeBusiness = retailerBiz,
            isOwnerAdmin = false,
            hasCustomerInsightsAccess = false,
            activeBanner = null,
            greetingPeriod = TimeGreetingPeriod.MORNING,
            preferences = UserPreferencesState(),
            dashboardSummary = summary,
            pendingSyncSummary = PendingSyncSummary()
        )

        composeRule.setContent {
            KarobarManagerTheme {
                BusinessDashboardScreen(
                    session = session,
                    business = retailerBiz,
                    bestWholesalers = emptyList(),
                    activePromotions = emptyList(),
                    recentLedger = emptyList(),
                    onNavigate = {},
                    onSyncNow = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("retailer_dashboard_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("wholesaler_promote_button").assertDoesNotExist()
    }

    @Test
    fun `wholesaler dashboard displays promote CTA and pending approval notice`() {
        val wholesalerBiz = BusinessProfile("w1", "u2", "Al-Noor Mandi", BusinessType.WHOLESALER, BusinessStatus.PENDING_APPROVAL, "Faisalabad", "0321", "Grains", 0, false, SubscriptionStatus.NONE, 0L)
        val session = SessionUiState(isLoading = false, activeBusiness = wholesalerBiz)

        composeRule.setContent {
            KarobarManagerTheme {
                WholesalerDashboardScreen(
                    session = session,
                    business = wholesalerBiz,
                    myListing = null,
                    enquiries = emptyList(),
                    onRespondToEnquiry = { _, _, _ -> },
                    onNavigate = {},
                    onSyncNow = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("wholesaler_dashboard_screen")
            .performScrollToNode(hasTestTag("wholesaler_promote_button"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("wholesaler_promote_button").assertIsDisplayed()
    }

    @Test
    fun `customer insights gates unauthorized users cleanly`() {
        val biz = BusinessProfile("b1", "u1", "Shop", BusinessType.RETAILER, BusinessStatus.ACTIVE, "Lahore", "", "Grocery", 0, false, SubscriptionStatus.NONE, 0L)
        val fakeMkt = FakeMarketplaceSupportOwnerRepo()
        val mktVm = MarketplaceViewModel("u1", false, fakeMkt, fakeMkt)

        composeRule.setContent {
            KarobarManagerTheme {
                CustomerInsightsScreen(
                    session = SessionUiState(isLoading = false, activeBusiness = biz, hasCustomerInsightsAccess = false),
                    business = biz,
                    opsState = OperationsUiState(),
                    marketplaceViewModel = mktVm
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("customer_insights_locked").assertIsDisplayed()
        composeRule.onNodeWithTag("request_insights_access_button").assertIsDisplayed()
    }

    @Test
    fun `owner control center enforces admin authorization and theme switches to Urdu RTL`() {
        val fakeRepo = FakeMarketplaceSupportOwnerRepo()
        val ownerVm = OwnerViewModel("u_owner", "mypvtworkspace@gmail.com", fakeRepo, fakeRepo)
        var capturedDir: LayoutDirection? = null

        composeRule.setContent {
            KarobarManagerTheme(languageCode = "ur") {
                capturedDir = LocalLayoutDirection.current
                OwnerControlCenterScreen(
                    isOwnerAdmin = false,
                    state = OwnerControlUiState(),
                    viewModel = ownerVm
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(LayoutDirection.Rtl, capturedDir)
        composeRule.onNodeWithTag("owner_access_denied").assertIsDisplayed()
        composeRule.onNodeWithText("Owner Authorization Required").assertIsDisplayed()
    }

    @Test
    fun `room atomic purchase increments stock and supplier payable without duplicates`() = runTest {
        val dao = db.karobarDao()
        val now = System.currentTimeMillis()
        dao.upsertProduct(
            ProductEntity("p2", "u1", "b1", "Rice", "Grocery", "RICE", "KG", "Bag", 25, 20000L, 25000L, 10L, 5L, "", "SYNCED", now, now)
        )
        dao.upsertSupplier(
            SupplierEntity("s1", "u1", "b1", "Madina Rice Mills", "0301", 0L, "SYNCED", now, now)
        )
        val purchase = PurchaseEntity(
            id = "pur_1", userId = "u1", businessId = "b1", clientRequestId = "pur-idem-1",
            supplierId = "s1", supplierName = "Madina Rice Mills", totalPaisa = 500_000L,
            paidPaisa = 200_000L, creditPayablePaisa = 300_000L, status = "COMPLETED",
            itemsSummary = "Rice x25", syncStatus = "PENDING_SYNC",
            createdAtEpochMs = now, updatedAtEpochMs = now
        )
        val items = listOf(PurchaseItemEntity("pi_1", "pur_1", "b1", "p2", "Rice", 25L, 20000L, 500_000L))
        val movs = listOf(InventoryMovementEntity("m_p1", "u1", "b1", "p2", "Rice", 25L, "PURCHASE", "pur_1", "Restock", "PENDING_SYNC", now))
        val ledger = LedgerEntryEntity("l_p1", "u1", "b1", "SUPPLIER", "s1", "Madina Rice Mills", "SUPPLIER_BILL", 300_000L, "pur_1", "Payable", "PENDING_SYNC", now)
        val ops = listOf(PendingSyncOpEntity("op_p1", "u1", "b1", "PURCHASE", "pur_1", "UPSERT", "PENDING_SYNC", 0, "", now))

        dao.commitPurchaseAtomically(purchase, items, movs, ledger, ops)
        dao.commitPurchaseAtomically(purchase.copy(id = "pur_dup"), items, movs, ledger, ops)

        assertEquals(35L, dao.getProductById("p2")!!.stockBaseUnits)
        assertEquals(300_000L, dao.getSupplierById("s1")!!.payablePaisa)
    }

    @Test
    fun `owner control center renders governance tabs when isOwnerAdmin is true`() {
        val fakeRepo = FakeMarketplaceSupportOwnerRepo()
        val ownerVm = OwnerViewModel("u_owner", "mypvtworkspace@gmail.com", fakeRepo, fakeRepo)

        composeRule.setContent {
            KarobarManagerTheme {
                OwnerControlCenterScreen(
                    isOwnerAdmin = true,
                    state = OwnerControlUiState(),
                    viewModel = ownerVm
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner_control_center_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("owner_tab_4").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("publish_banner_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `pos terminal displays phone tabbed catalog and switches to checkout tab`() {
        val biz = BusinessProfile("b1", "u1", "Shop", BusinessType.RETAILER, BusinessStatus.ACTIVE, "Lahore", "", "Grocery", 0, false, SubscriptionStatus.NONE, 0L)
        val fakeOpsRepo = FakeOperationsRepo()
        val opsVm = OperationsViewModel("u1", "b1", fakeOpsRepo)

        composeRule.setContent {
            KarobarManagerTheme {
                PosTerminalScreen(
                    business = biz,
                    opsState = OperationsUiState(),
                    cart = PosCartState(),
                    lastCompletedSale = null,
                    isBusy = false,
                    viewModel = opsVm,
                    onNavigateToProducts = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pos_tab_0").assertIsDisplayed()
        composeRule.onNodeWithTag("pos_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("pos_tab_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pos_checkout_button").performScrollTo().assertIsDisplayed()
    }
}

private class FakeOperationsRepo : com.example.domain.repository.OperationsRepository {
    override fun observeProducts(businessId: String) = flowOf(emptyList<com.example.domain.model.ProductItem>())
    override fun observeCustomers(businessId: String) = flowOf(emptyList<com.example.domain.model.CustomerItem>())
    override fun observeSuppliers(businessId: String) = flowOf(emptyList<com.example.domain.model.SupplierItem>())
    override fun observeSales(businessId: String) = flowOf(emptyList<com.example.domain.model.SaleRecord>())
    override fun observePurchases(businessId: String) = flowOf(emptyList<com.example.domain.model.PurchaseRecord>())
    override fun observeLedgerEntries(businessId: String) = flowOf(emptyList<com.example.domain.model.LedgerEntryRecord>())
    override fun observeInventoryMovements(businessId: String) = flowOf(emptyList<com.example.domain.model.InventoryMovementRecord>())
    override fun observeExpenses(businessId: String) = flowOf(emptyList<com.example.domain.model.ExpenseRecord>())
    override fun observePendingSyncSummary(businessId: String) = flowOf(PendingSyncSummary())
    override suspend fun saveProduct(userId: String, product: com.example.domain.model.ProductItem) = Result.success(product)
    override suspend fun adjustStock(userId: String, businessId: String, productId: String, deltaBaseUnits: Long, reason: com.example.domain.model.MovementReason, note: String) = Result.success(Unit)
    override suspend fun commitSale(userId: String, draft: com.example.domain.model.SaleDraft) = Result.failure<com.example.domain.model.SaleRecord>(UnsupportedOperationException())
    override suspend fun returnSale(userId: String, businessId: String, saleId: String) = Result.success(Unit)
    override suspend fun saveCustomer(userId: String, customer: com.example.domain.model.CustomerItem) = Result.success(customer)
    override suspend fun recordCustomerPayment(userId: String, businessId: String, customerId: String, amountPaisa: Long, note: String) = Result.success(Unit)
    override suspend fun saveSupplier(userId: String, supplier: com.example.domain.model.SupplierItem) = Result.success(supplier)
    override suspend fun recordSupplierPayment(userId: String, businessId: String, supplierId: String, amountPaisa: Long, note: String) = Result.success(Unit)
    override suspend fun commitPurchase(userId: String, draft: com.example.domain.model.PurchaseDraft) = Result.failure<com.example.domain.model.PurchaseRecord>(UnsupportedOperationException())
    override suspend fun returnPurchase(userId: String, businessId: String, purchaseId: String) = Result.success(Unit)
    override suspend fun recordExpense(userId: String, businessId: String, category: String, amountPaisa: Long, note: String) = Result.success(Unit)
    override suspend fun syncPendingAndPullFromCloud(userId: String, businessId: String) = Result.success(0)
}

private class FakeMarketplaceSupportOwnerRepo : MarketplaceRepository, SupportRepository, OwnerAdminRepository {
    override fun observeApprovedWholesalers() = flowOf(emptyList<com.example.domain.model.WholesalerListing>())
    override fun observeWholesalerReviews(wholesalerId: String) = flowOf(emptyList<com.example.domain.model.WholesalerReview>())
    override fun observeMyEnquiries(uid: String, isWholesaler: Boolean) = flowOf(emptyList<com.example.domain.model.EnquiryItem>())
    override fun observeMyPromotions(uid: String) = flowOf(emptyList<com.example.domain.model.PromotionItem>())
    override fun observeActivePromotions() = flowOf(emptyList<com.example.domain.model.PromotionItem>())
    override fun observePlatformSettings() = flowOf(com.example.domain.model.PlatformSettings())
    override suspend fun submitWholesalerReview(wholesaler: com.example.domain.model.WholesalerListing, reviewerUid: String, reviewerName: String, stars: Int, comment: String) = Result.success(Unit)
    override suspend fun submitEnquiry(retailerUid: String, retailerBusinessId: String, retailerName: String, wholesaler: com.example.domain.model.WholesalerListing, requestedItems: String, message: String) = Result.success(Unit)
    override suspend fun respondToEnquiry(enquiryId: String, quoteSummary: String, quoteAmountPaisa: Long) = Result.success(Unit)
    override suspend fun submitPromotionRequest(promoType: com.example.domain.model.PromoType, business: BusinessProfile, headline: String, description: String, targetCity: String, audience: String, amountPaisa: Long, paymentRef: String) = Result.success(Unit)
    override fun observeMySupportTickets(userId: String) = flowOf(emptyList<com.example.domain.model.SupportTicketItem>())
    override suspend fun submitSupportTicket(userId: String, businessId: String, businessName: String, ticketType: com.example.domain.model.TicketType, featureKey: String, subject: String, message: String) = Result.success(Unit)
    override fun observeAllBusinesses() = flowOf(emptyList<BusinessProfile>())
    override fun observeAllWholesalers() = flowOf(emptyList<com.example.domain.model.WholesalerListing>())
    override fun observeAllPromotions() = flowOf(emptyList<com.example.domain.model.PromotionItem>())
    override fun observeAllAnnouncements() = flowOf(emptyList<com.example.domain.model.AnnouncementBanner>())
    override fun observeAllTickets() = flowOf(emptyList<com.example.domain.model.SupportTicketItem>())
    override fun observeAuditLogs() = flowOf(emptyList<com.example.domain.model.OwnerAuditEntry>())
    override suspend fun updateBusinessApprovalOrStatus(actorUid: String, actorEmail: String, business: BusinessProfile, newStatus: BusinessStatus, reason: String) = Result.success(Unit)
    override suspend fun setFeatureEntitlement(actorUid: String, actorEmail: String, business: BusinessProfile, featureKey: String, enabled: Boolean, note: String) = Result.success(Unit)
    override suspend fun verifyPromotionRequest(actorUid: String, actorEmail: String, promotion: com.example.domain.model.PromotionItem, newStatus: com.example.domain.model.PromoStatus, durationDays: Int, reason: String) = Result.success(Unit)
    override suspend fun updateWholesalerSubscription(actorUid: String, actorEmail: String, business: BusinessProfile, status: SubscriptionStatus, durationDays: Int, reason: String) = Result.success(Unit)
    override suspend fun publishAnnouncement(actorUid: String, actorEmail: String, title: String, message: String, audience: com.example.domain.model.AnnouncementAudience, durationDays: Int) = Result.success(Unit)
    override suspend fun withdrawAnnouncement(actorUid: String, actorEmail: String, announcementId: String, reason: String) = Result.success(Unit)
    override suspend fun replyToTicket(actorUid: String, actorEmail: String, ticketId: String, reply: String) = Result.success(Unit)
    override suspend fun updatePlatformSettings(actorUid: String, actorEmail: String, settings: com.example.domain.model.PlatformSettings) = Result.success(Unit)
}
