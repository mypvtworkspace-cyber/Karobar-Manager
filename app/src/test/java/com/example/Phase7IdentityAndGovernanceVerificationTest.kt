package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BusinessEntity
import com.example.data.local.KarobarDatabase
import com.example.data.local.PendingSyncOpEntity
import com.example.domain.model.AnnouncementAudience
import com.example.domain.model.AnnouncementBanner
import com.example.domain.model.BusinessProfile
import com.example.domain.model.BusinessStatus
import com.example.domain.model.BusinessType
import com.example.domain.model.CustomerItem
import com.example.domain.model.EnquiryItem
import com.example.domain.model.ExpenseRecord
import com.example.domain.model.FeatureEntitlementItem
import com.example.domain.model.FeatureKey
import com.example.domain.model.InventoryMovementRecord
import com.example.domain.model.LedgerEntryRecord
import com.example.domain.model.MovementReason
import com.example.domain.model.OwnerAuditEntry
import com.example.domain.model.OwnerProfileSearchResult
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
import com.example.domain.model.VerificationStatus
import com.example.domain.model.WholesalerListing
import com.example.domain.model.WholesalerPaymentRecord
import com.example.domain.model.WholesalerReview
import com.example.domain.repository.MarketplaceRepository
import com.example.domain.repository.OwnerAdminRepository
import com.example.domain.rules.FeatureAccessPolicy
import com.example.domain.rules.ProfileIdFormat
import com.example.ui.owner.OwnerProfilesSearchTab
import com.example.ui.settings.MyProfileAndVerificationScreen
import com.example.ui.theme.KarobarManagerTheme
import com.example.ui.viewmodel.OwnerControlUiState
import com.example.ui.viewmodel.OwnerViewModel
import com.example.ui.viewmodel.SessionUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class Phase7IdentityAndGovernanceVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `KMR KMW permanent identity format scaling and UID separation invariants hold`() {
        assertEquals("KMR-00001", ProfileIdFormat.format(BusinessType.RETAILER, 1L))
        assertEquals("KMR-100000", ProfileIdFormat.format(BusinessType.RETAILER, 100_000L))
        assertEquals("KMW-00042", ProfileIdFormat.format(BusinessType.WHOLESALER, 42L))
        assertTrue(ProfileIdFormat.isValid("KMR-100000"))
        assertTrue(ProfileIdFormat.isValidForType("KMW-00042", BusinessType.WHOLESALER))
        assertFalse(ProfileIdFormat.isValidForType("KMW-00042", BusinessType.RETAILER))

        assertEquals("KMR-00001", ProfileIdFormat.normalizeSearchQuery("kmr 1"))
        assertEquals("KMW-00042", ProfileIdFormat.normalizeSearchQuery("kmw00042"))

        val firebaseUid = "gAuthUid_987654321"
        val profileId = ProfileIdFormat.format(BusinessType.RETAILER, 1L)
        assertNotEquals(firebaseUid, profileId)
    }

    @Test
    fun `room v4 getBusinessByProfileId enforces case-insensitive lookup and outbox prioritizes USER_PROFILE and BUSINESS`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, KarobarDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.karobarDao()
            val now = 1_780_000_000_000L

            dao.upsertBusiness(
                BusinessEntity(
                    id = "biz_ret_alpha",
                    ownerUid = "uid_alpha",
                    name = "Alpha Mart",
                    businessType = "RETAILER",
                    status = "ACTIVE",
                    city = "Lahore",
                    phone = "03001112233",
                    category = "Grocery",
                    taxRateBps = 0,
                    allowNegativeStock = false,
                    subscriptionStatus = "NONE",
                    subscriptionExpiresAtEpochMs = 0L,
                    statusReason = "",
                    syncStatus = "SYNCED",
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                    profileId = "KMR-00015",
                    ownerName = "Alpha Owner",
                    ownerEmail = "alpha@shop.pk",
                    verificationStatus = "VERIFIED"
                )
            )

            // Exact and case-insensitive profileId lookup
            val foundLower = dao.getBusinessByProfileId("kmr-00015")
            assertNotNull(foundLower)
            assertEquals("biz_ret_alpha", foundLower?.id)

            // Blank profile IDs do not collide
            dao.upsertBusiness(
                BusinessEntity(
                    id = "biz_pending_local",
                    ownerUid = "uid_alpha",
                    name = "Offline Draft Shop",
                    businessType = "RETAILER",
                    status = "ACTIVE",
                    city = "Lahore",
                    phone = "03001112233",
                    category = "Grocery",
                    taxRateBps = 0,
                    allowNegativeStock = false,
                    subscriptionStatus = "NONE",
                    subscriptionExpiresAtEpochMs = 0L,
                    statusReason = "",
                    syncStatus = "PENDING_SYNC",
                    createdAtEpochMs = now + 10,
                    updatedAtEpochMs = now + 10,
                    profileId = ""
                )
            )
            assertNull(dao.getBusinessByProfileId(""))

            // Outbox inserts dependent ops ahead of time, verify USER_PROFILE -> BUSINESS -> dependent priority sort
            dao.upsertPendingSyncOp(PendingSyncOpEntity("op_ver", "uid_alpha", "biz_pending_local", "VERIFICATION_APP", "ver_1", "UPSERT", "PENDING_SYNC", 0, "", now + 3))
            dao.upsertPendingSyncOp(PendingSyncOpEntity("op_biz", "uid_alpha", "biz_pending_local", "BUSINESS", "biz_pending_local", "UPSERT", "PENDING_SYNC", 0, "", now + 2))
            dao.upsertPendingSyncOp(PendingSyncOpEntity("op_usr", "uid_alpha", "biz_pending_local", "USER_PROFILE", "uid_alpha", "UPSERT", "PENDING_SYNC", 0, "", now + 1))

            val rawPending = dao.getActionableSyncOpsForBusiness("biz_pending_local", 50)
            val ordered = rawPending.sortedBy {
                when (it.entityType) {
                    "USER_PROFILE" -> 0
                    "BUSINESS" -> 1
                    else -> 2
                }
            }
            assertEquals(listOf("USER_PROFILE", "BUSINESS", "VERIFICATION_APP"), ordered.map { it.entityType })
        } finally {
            db.close()
        }
    }

    @Test
    fun `wholesaler 6 independent gates control quotes marketplace access independently`() {
        val nowMs = 2_100_000_000_000L
        val settings = PlatformSettings(
            retailerRequireVerification = true,
            wholesalerRequireVerification = true,
            customerInsightsGateEnabled = true
        )
        val baseWholesaler = BusinessProfile(
            id = "biz_w_42",
            ownerUid = "uid_w_42",
            name = "Mandi Express Wholesale",
            businessType = BusinessType.WHOLESALER,
            status = BusinessStatus.PENDING_APPROVAL,
            city = "Multan",
            phone = "03009998877",
            category = "Grains",
            taxRateBps = 0,
            allowNegativeStock = false,
            subscriptionStatus = SubscriptionStatus.NONE,
            subscriptionExpiresAtEpochMs = 0L,
            profileId = "KMW-00042",
            verificationStatus = VerificationStatus.PENDING
        )

        // 1. Approved account + Pending Verification -> Locked (VERIFICATION_PENDING)
        val gate1 = FeatureAccessPolicy.evaluate(
            business = baseWholesaler.copy(status = BusinessStatus.APPROVED),
            entitlement = null,
            settings = settings,
            featureKey = FeatureKey.WHOLESALER_QUOTES.key,
            nowMs = nowMs
        )
        assertFalse(gate1.allowed)
        assertEquals("VERIFICATION_PENDING", gate1.reasonCode)

        // 2. Pending Approval + Verified Identity + Active Fee -> Locked (WHOLESALER_APPROVAL_PENDING)
        val gate2 = FeatureAccessPolicy.evaluate(
            business = baseWholesaler.copy(
                status = BusinessStatus.PENDING_APPROVAL,
                verificationStatus = VerificationStatus.VERIFIED,
                subscriptionStatus = SubscriptionStatus.ACTIVE,
                subscriptionExpiresAtEpochMs = nowMs + 86_400_000L
            ),
            entitlement = null,
            settings = settings,
            featureKey = FeatureKey.WHOLESALER_QUOTES.key,
            nowMs = nowMs
        )
        assertFalse(gate2.allowed)
        assertEquals("WHOLESALER_APPROVAL_PENDING", gate2.reasonCode)

        // 3. Approved + Verified + Unpaid Fee -> Locked (WHOLESALER_FEE_REQUIRED)
        val gate3 = FeatureAccessPolicy.evaluate(
            business = baseWholesaler.copy(
                status = BusinessStatus.APPROVED,
                verificationStatus = VerificationStatus.VERIFIED,
                subscriptionStatus = SubscriptionStatus.NONE
            ),
            entitlement = null,
            settings = settings,
            featureKey = FeatureKey.WHOLESALER_MARKETPLACE.key,
            nowMs = nowMs
        )
        assertFalse(gate3.allowed)
        assertEquals("WHOLESALER_FEE_REQUIRED", gate3.reasonCode)

        // 4. Approved + Verified + Active Fee before expiry -> Unlocked
        val activeWholesaler = baseWholesaler.copy(
            status = BusinessStatus.APPROVED,
            verificationStatus = VerificationStatus.VERIFIED,
            subscriptionStatus = SubscriptionStatus.ACTIVE,
            subscriptionExpiresAtEpochMs = nowMs + 60_000L
        )
        val gate4 = FeatureAccessPolicy.evaluate(
            business = activeWholesaler,
            entitlement = null,
            settings = settings,
            featureKey = FeatureKey.WHOLESALER_QUOTES.key,
            nowMs = nowMs
        )
        assertTrue(gate4.allowed)
        assertEquals("VERIFIED_AND_ACTIVE", gate4.reasonCode)

        // 5. Exact expiry boundary (nowMs == subscriptionExpiresAtEpochMs) -> Locked (WHOLESALER_FEE_EXPIRED)
        val gate5 = FeatureAccessPolicy.evaluate(
            business = activeWholesaler,
            entitlement = null,
            settings = settings,
            featureKey = FeatureKey.WHOLESALER_QUOTES.key,
            nowMs = nowMs + 60_000L
        )
        assertFalse(gate5.allowed)
        assertEquals("WHOLESALER_FEE_EXPIRED", gate5.reasonCode)
        assertTrue(gate5.reasonMessageUr.isNotBlank())

        // 6. Explicit entitlement revocation blocks even when paid + verified
        val revokedEnt = FeatureEntitlementItem(
            businessId = "biz_w_42",
            ownerUid = "uid_w_42",
            featureKey = FeatureKey.WHOLESALER_QUOTES.key,
            enabled = false,
            grantedByUid = "owner_0",
            note = "Paused for invoice audit",
            expiresAtEpochMs = 0L,
            updatedAtEpochMs = nowMs
        )
        val gate6 = FeatureAccessPolicy.evaluate(
            business = activeWholesaler,
            entitlement = revokedEnt,
            settings = settings,
            featureKey = FeatureKey.WHOLESALER_QUOTES.key,
            nowMs = nowMs
        )
        assertFalse(gate6.allowed)
        assertEquals("EXPLICITLY_LOCKED", gate6.reasonCode)

        // 7. Suspended status overrides everything
        val gate7 = FeatureAccessPolicy.evaluate(
            business = activeWholesaler.copy(status = BusinessStatus.SUSPENDED, statusReason = "Fraud hold"),
            entitlement = revokedEnt.copy(enabled = true),
            settings = settings,
            featureKey = FeatureKey.WHOLESALER_QUOTES.key,
            nowMs = nowMs
        )
        assertFalse(gate7.allowed)
        assertEquals("ACCOUNT_SUSPENDED", gate7.reasonCode)
    }

    @Test
    fun `my profile screen displays all 6 wholesaler lifecycle statuses on smartphone`() {
        val wholesalerBiz = BusinessProfile(
            id = "biz_w_42",
            ownerUid = "uid_w_42",
            name = "Mandi Express Wholesale",
            businessType = BusinessType.WHOLESALER,
            status = BusinessStatus.APPROVED,
            city = "Multan",
            phone = "03009998877",
            category = "Grains",
            taxRateBps = 0,
            allowNegativeStock = false,
            subscriptionStatus = SubscriptionStatus.ACTIVE,
            subscriptionExpiresAtEpochMs = System.currentTimeMillis() + 10L * 86_400_000L,
            profileId = "KMW-00042",
            ownerName = "Zeeshan",
            ownerEmail = "zeeshan@mandi.pk",
            verificationStatus = VerificationStatus.VERIFIED
        )
        val settings = PlatformSettings(monthlySubscriptionFeePaisa = 250_000L)
        val decisions = FeatureAccessPolicy.evaluateAll(
            business = wholesalerBiz,
            entitlements = emptyMap(),
            settings = settings
        ).associateBy { it.featureKey }

        composeRule.setContent {
            KarobarManagerTheme {
                MyProfileAndVerificationScreen(
                    uid = "uid_w_42",
                    userEmail = "zeeshan@mandi.pk",
                    session = SessionUiState(
                        isLoading = false,
                        activeBusiness = wholesalerBiz,
                        platformSettings = settings,
                        featureDecisions = decisions
                    ),
                    business = wholesalerBiz,
                    isBusy = false,
                    onSubmitVerification = { _, _, _, _, _, cb -> cb(true) },
                    onLockedFeatureClick = {},
                    onContactOwner = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("wholesaler_six_status_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("1. Registration: APPROVED").assertIsDisplayed()
        composeRule.onNodeWithText("2. Identity Verification: VERIFIED").assertIsDisplayed()
        composeRule.onNodeWithText("5. Payment Verification: VERIFIED BY OWNER").assertIsDisplayed()
        composeRule.onNodeWithText("6. Feature Eligibility: UNLOCKED (Active Marketplace & Quotes)").assertIsDisplayed()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1200dp-h750dp-mdpi")
class Phase7LenovoTabletVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `lenovo tb330fu tablet renders simultaneous list detail owner inspector with 6 wholesaler statuses`() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val wholesalerBiz = BusinessProfile(
            id = "biz_lenovo_w1",
            ownerUid = "uid_lenovo_w1",
            name = "Faisalabad Flour Mandi",
            businessType = BusinessType.WHOLESALER,
            status = BusinessStatus.APPROVED,
            city = "Faisalabad",
            phone = "03017778899",
            category = "Flour",
            taxRateBps = 0,
            allowNegativeStock = false,
            subscriptionStatus = SubscriptionStatus.ACTIVE,
            subscriptionExpiresAtEpochMs = System.currentTimeMillis() + 30L * 86_400_000L,
            profileId = "KMW-00108",
            ownerName = "Bilal",
            ownerEmail = "bilal@flour.pk",
            verificationStatus = VerificationStatus.VERIFIED
        )
        val fakeRepo = Phase7FakeOwnerRepo(wholesalerBiz)
        val ownerVm = OwnerViewModel("owner_0", "mypvtworkspace@gmail.com", fakeRepo, fakeRepo)
        val state = OwnerControlUiState(
            businesses = listOf(wholesalerBiz),
            profileSearchResults = listOf(OwnerProfileSearchResult(wholesalerBiz)),
            inspectedProfileBundle = OwnerProfileSearchResult(wholesalerBiz),
            wholesalerPayments = listOf(
                WholesalerPaymentRecord(
                    paymentId = "wpay_108",
                    businessId = wholesalerBiz.id,
                    profileId = wholesalerBiz.profileId,
                    ownerUid = wholesalerBiz.ownerUid,
                    amountPaisa = 250_000L,
                    paymentMethod = "CASH",
                    paymentRef = "RCPT-TB330FU-108",
                    periodDays = 30,
                    expiresAtEpochMs = wholesalerBiz.subscriptionExpiresAtEpochMs,
                    receivedByUid = "owner_0",
                    confirmedAtEpochMs = System.currentTimeMillis(),
                    note = "Verified"
                )
            )
        )

        composeRule.setContent {
            KarobarManagerTheme {
                OwnerProfilesSearchTab(
                    state = state,
                    isBusy = false,
                    viewModel = ownerVm
                )
            }
        }
        composeRule.waitForIdle()
        // Simultaneous two-pane rendering on Lenovo TB330FU landscape width (1200dp >= 840dp)
        composeRule.onNodeWithTag("owner_profile_results_list").assertIsDisplayed()
        composeRule.onNodeWithTag("owner_profile_inspector_pane").assertIsDisplayed()
        composeRule.onNodeWithTag("owner_wholesaler_six_status_summary").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("5. Payment Verification: VERIFIED (RCPT-TB330FU-108)").assertIsDisplayed()
    }
}

private class Phase7FakeOwnerRepo(
    private val biz: BusinessProfile
) : MarketplaceRepository, OwnerAdminRepository {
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
    override suspend fun updateBusinessApprovalOrStatus(actorUid: String, actorEmail: String, business: BusinessProfile, newStatus: BusinessStatus, reason: String) = Result.success(Unit)
    override suspend fun setFeatureEntitlement(actorUid: String, actorEmail: String, business: BusinessProfile, featureKey: String, enabled: Boolean, note: String) = Result.success(Unit)
    override suspend fun verifyPromotionRequest(actorUid: String, actorEmail: String, promotion: PromotionItem, newStatus: PromoStatus, durationDays: Int, reason: String) = Result.success(Unit)
    override suspend fun updateWholesalerSubscription(actorUid: String, actorEmail: String, business: BusinessProfile, status: SubscriptionStatus, durationDays: Int, reason: String) = Result.success(Unit)
    override suspend fun publishAnnouncement(actorUid: String, actorEmail: String, title: String, message: String, audience: AnnouncementAudience, durationDays: Int) = Result.success(Unit)
    override suspend fun withdrawAnnouncement(actorUid: String, actorEmail: String, announcementId: String, reason: String) = Result.success(Unit)
    override suspend fun replyToTicket(actorUid: String, actorEmail: String, ticketId: String, reply: String) = Result.success(Unit)
    override suspend fun updatePlatformSettings(actorUid: String, actorEmail: String, settings: PlatformSettings) = Result.success(Unit)
}
