package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.domain.model.BusinessProfile
import com.example.domain.model.BusinessStatus
import com.example.domain.model.BusinessType
import com.example.domain.model.CustomerItem
import com.example.domain.model.ExpenseRecord
import com.example.domain.model.InventoryMovementRecord
import com.example.domain.model.LedgerEntryRecord
import com.example.domain.model.MovementReason
import com.example.domain.model.ProductItem
import com.example.domain.model.PurchaseDraft
import com.example.domain.model.PurchaseRecord
import com.example.domain.model.SaleDraft
import com.example.domain.model.SaleRecord
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.SupplierItem
import com.example.domain.repository.MarketplaceRepository
import com.example.domain.repository.OperationsRepository
import com.example.domain.repository.OwnerAdminRepository
import com.example.domain.repository.PendingSyncSummary
import com.example.ui.owner.OwnerControlCenterScreen
import com.example.ui.pos.PosTerminalScreen
import com.example.ui.theme.KarobarManagerTheme
import com.example.ui.viewmodel.OperationsUiState
import com.example.ui.viewmodel.OperationsViewModel
import com.example.ui.viewmodel.OwnerControlUiState
import com.example.ui.viewmodel.OwnerViewModel
import com.example.ui.viewmodel.PosCartState
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w900dp-h1000dp-mdpi")
class AdaptiveTabletRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `pos terminal renders simultaneous 2-pane catalog and checkout on tablet width`() {
        val biz = BusinessProfile(
            "b1", "u1", "Bismillah Wholesale", BusinessType.RETAILER,
            BusinessStatus.ACTIVE, "Lahore", "0300", "Grocery", 0, false, SubscriptionStatus.NONE, 0L
        )
        val opsVm = OperationsViewModel("u1", "b1", TabletFakeOpsRepo())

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
        composeRule.onNodeWithTag("pos_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("pos_checkout_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("pos_tab_0").assertDoesNotExist()
    }

    @Test
    fun `owner control center displays tabs and banner publisher on tablet width`() {
        val fakeRepo = TabletFakeOwnerRepo()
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
        composeRule.onNodeWithTag("owner_tab_0").assertIsDisplayed()
        composeRule.onNodeWithTag("owner_tab_4").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("publish_banner_button").assertIsDisplayed()
    }
}

private class TabletFakeOpsRepo : OperationsRepository {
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

private class TabletFakeOwnerRepo : MarketplaceRepository, OwnerAdminRepository {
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
