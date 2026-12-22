package com.example

import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.domain.model.AnnouncementAudience
import com.example.domain.model.AnnouncementBanner
import com.example.domain.model.BusinessProfile
import com.example.domain.model.BusinessStatus
import com.example.domain.model.BusinessType
import com.example.domain.model.EnquiryItem
import com.example.domain.model.FeatureKey
import com.example.domain.model.OwnerAuditEntry
import com.example.domain.model.OwnerProfileSearchResult
import com.example.domain.model.PlatformSettings
import com.example.domain.model.PromoStatus
import com.example.domain.model.PromoType
import com.example.domain.model.PromotionItem
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.SupportTicketItem
import com.example.domain.model.VerificationStatus
import com.example.domain.model.WholesalerListing
import com.example.domain.model.WholesalerReview
import com.example.domain.repository.MarketplaceRepository
import com.example.domain.repository.OwnerAdminRepository
import com.example.domain.rules.FeatureAccessPolicy
import com.example.domain.rules.ProfileIdFormat
import com.example.ui.owner.OwnerProfileInspectorPane
import com.example.ui.theme.KarobarManagerTheme
import com.example.ui.viewmodel.OwnerControlUiState
import com.example.ui.viewmodel.OwnerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-mdpi")
class Phase8GovernanceAndIntegrityTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `owner suspend and verification actions require explicit confirmation dialog before mutating backend`() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val targetBiz = BusinessProfile(
            id = "biz_p8_w1",
            ownerUid = "uid_p8_w1",
            name = "Multan Grain Traders",
            businessType = BusinessType.WHOLESALER,
            status = BusinessStatus.APPROVED,
            city = "Multan",
            phone = "03005554433",
            category = "Grains",
            taxRateBps = 0,
            allowNegativeStock = false,
            subscriptionStatus = SubscriptionStatus.ACTIVE,
            subscriptionExpiresAtEpochMs = System.currentTimeMillis() + 86_400_000L,
            profileId = "KMW-00210",
            ownerName = "Kashif",
            ownerEmail = "kashif@grain.pk",
            verificationStatus = VerificationStatus.UNDER_REVIEW
        )
        val repo = Phase8RecordingOwnerRepo(targetBiz)
        val ownerVm = OwnerViewModel("owner_0", "mypvtworkspace@gmail.com", repo, repo)
        val bundle = OwnerProfileSearchResult(targetBiz)

        composeRule.setContent {
            KarobarManagerTheme {
                OwnerProfileInspectorPane(
                    bundle = bundle,
                    state = OwnerControlUiState(businesses = listOf(targetBiz)),
                    isBusy = false,
                    viewModel = ownerVm
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Clicking Verify opens confirmation dialog without firing mutation yet
        composeRule.onNodeWithTag("owner_verify_approve_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner_verify_confirm_button").assertIsDisplayed()
        assertEquals(0, repo.verifyCalls)
        composeRule.onNodeWithTag("owner_verify_confirm_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, repo.verifyCalls)

        // 2. Clicking Suspend Account opens confirmation dialog; Cancel prevents mutation
        composeRule.onNodeWithTag("owner_account_status_reason_input").performScrollTo().performTextInput("Duplicate mandi registration")
        composeRule.onNodeWithTag("owner_suspend_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner_sensitive_confirm_button").assertIsDisplayed()
        assertEquals(0, repo.statusCalls)
        composeRule.onNodeWithTag("owner_sensitive_cancel_button").performClick()
        composeRule.waitForIdle()
        assertEquals(0, repo.statusCalls)

        // 3. Re-clicking Suspend Account and confirming executes SUSPENDED status update
        composeRule.onNodeWithTag("owner_suspend_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner_sensitive_confirm_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, repo.statusCalls)
        assertEquals(BusinessStatus.SUSPENDED, repo.lastUpdatedStatus)
        assertEquals("Duplicate mandi registration", repo.lastStatusReason)
    }

    @Test
    fun `verified retailer incurs zero recurring fee while wholesaler requires active fee receipt`() {
        val nowMs = 2_200_000_000_000L
        val settings = PlatformSettings(
            retailerRequireVerification = true,
            wholesalerRequireVerification = true,
            customerInsightsGateEnabled = true
        )
        val verifiedRetailer = BusinessProfile(
            id = "biz_ret_free",
            ownerUid = "uid_ret_free",
            name = "Lahore Karyana",
            businessType = BusinessType.RETAILER,
            status = BusinessStatus.ACTIVE,
            city = "Lahore",
            phone = "03001112233",
            category = "Grocery",
            taxRateBps = 0,
            allowNegativeStock = false,
            subscriptionStatus = SubscriptionStatus.NONE,
            subscriptionExpiresAtEpochMs = 0L,
            profileId = ProfileIdFormat.format(BusinessType.RETAILER, 55L),
            verificationStatus = VerificationStatus.VERIFIED
        )
        val retailerPos = FeatureAccessPolicy.evaluate(
            business = verifiedRetailer,
            entitlement = null,
            settings = settings,
            featureKey = FeatureKey.POS_BILLING.key,
            nowMs = nowMs
        )
        assertTrue(retailerPos.allowed)

        val verifiedUnpaidWholesaler = verifiedRetailer.copy(
            id = "biz_who_unpaid",
            businessType = BusinessType.WHOLESALER,
            status = BusinessStatus.APPROVED,
            profileId = ProfileIdFormat.format(BusinessType.WHOLESALER, 55L),
            subscriptionStatus = SubscriptionStatus.NONE
        )
        val wholesalerQuotes = FeatureAccessPolicy.evaluate(
            business = verifiedUnpaidWholesaler,
            entitlement = null,
            settings = settings,
            featureKey = FeatureKey.WHOLESALER_QUOTES.key,
            nowMs = nowMs
        )
        assertFalse(wholesalerQuotes.allowed)
        assertEquals("WHOLESALER_FEE_REQUIRED", wholesalerQuotes.reasonCode)
    }
}

private class Phase8RecordingOwnerRepo(
    private val biz: BusinessProfile
) : MarketplaceRepository, OwnerAdminRepository {
    var statusCalls = 0
    var verifyCalls = 0
    var lastUpdatedStatus: BusinessStatus? = null
    var lastStatusReason: String = ""

    override fun observeApprovedWholesalers() = flowOf(emptyList<WholesalerListing>())
    override fun observeWholesalerReviews(wholesalerId: String) = flowOf(emptyList<WholesalerReview>())
    override fun observeMyEnquiries(uid: String, isWholesaler: Boolean) = flowOf(emptyList<EnquiryItem>())
    override fun observeMyPromotions(uid: String) = flowOf(emptyList<PromotionItem>())
    override fun observeActivePromotions() = flowOf(emptyList<PromotionItem>())
    override fun observePlatformSettings() = flowOf(PlatformSettings())
    override suspend fun submitWholesalerReview(wholesaler: WholesalerListing, reviewerUid: String, reviewerName: String, stars: Int, comment: String) = Result.success(Unit)
    override suspend fun submitEnquiry(retailerUid: String, retailerBusinessId: String, retailerName: String, wholesaler: WholesalerListing, requestedItems: String, message: String) = Result.success(Unit)
    override suspend fun respondToEnquiry(enquiryId: String, quoteSummary: String, quoteAmountPaisa: Long) = Result.success(Unit)
    override suspend fun submitPromotionRequest(promoType: PromoType, business: BusinessProfile, headline: String, description: String, targetCity: String, audience: String, amountPaisa: Long, paymentRef: String) = Result.success(Unit)

    override fun observeAllBusinesses() = flowOf(listOf(biz))
    override fun observeAllWholesalers() = flowOf(emptyList<WholesalerListing>())
    override fun observeAllPromotions() = flowOf(emptyList<PromotionItem>())
    override fun observeAllAnnouncements() = flowOf(emptyList<AnnouncementBanner>())
    override fun observeAllTickets() = flowOf(emptyList<SupportTicketItem>())
    override fun observeAuditLogs() = flowOf(emptyList<OwnerAuditEntry>())

    override suspend fun updateBusinessApprovalOrStatus(
        actorUid: String,
        actorEmail: String,
        business: BusinessProfile,
        newStatus: BusinessStatus,
        reason: String
    ): Result<Unit> {
        statusCalls++
        lastUpdatedStatus = newStatus
        lastStatusReason = reason
        return Result.success(Unit)
    }

    override suspend fun reviewVerificationStatus(
        actorUid: String,
        actorEmail: String,
        business: BusinessProfile,
        decision: VerificationStatus,
        reason: String,
        unlockAllFeatures: Boolean,
        applicationId: String
    ): Result<Unit> {
        verifyCalls++
        return Result.success(Unit)
    }

    override suspend fun setFeatureEntitlement(actorUid: String, actorEmail: String, business: BusinessProfile, featureKey: String, enabled: Boolean, note: String) = Result.success(Unit)
    override suspend fun verifyPromotionRequest(actorUid: String, actorEmail: String, promotion: PromotionItem, newStatus: PromoStatus, durationDays: Int, reason: String) = Result.success(Unit)
    override suspend fun updateWholesalerSubscription(actorUid: String, actorEmail: String, business: BusinessProfile, status: SubscriptionStatus, durationDays: Int, reason: String) = Result.success(Unit)
    override suspend fun publishAnnouncement(actorUid: String, actorEmail: String, title: String, message: String, audience: AnnouncementAudience, durationDays: Int) = Result.success(Unit)
    override suspend fun withdrawAnnouncement(actorUid: String, actorEmail: String, announcementId: String, reason: String) = Result.success(Unit)
    override suspend fun replyToTicket(actorUid: String, actorEmail: String, ticketId: String, reply: String) = Result.success(Unit)
    override suspend fun updatePlatformSettings(actorUid: String, actorEmail: String, settings: PlatformSettings) = Result.success(Unit)
}
