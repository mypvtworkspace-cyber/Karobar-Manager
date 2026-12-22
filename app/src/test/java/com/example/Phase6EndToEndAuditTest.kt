package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.InventoryMovementEntity
import com.example.data.local.KarobarDatabase
import com.example.data.local.PendingSyncOpEntity
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SaleItemEntity
import com.example.domain.model.AdCampaignItem
import com.example.domain.model.AdCampaignStatus
import com.example.domain.model.AdCtaAction
import com.example.domain.model.AdFormat
import com.example.domain.model.AdPaymentRecord
import com.example.domain.model.AdPlacement
import com.example.domain.model.AnnouncementAudience
import com.example.domain.model.AnnouncementBanner
import com.example.domain.model.AnnouncementStatus
import com.example.domain.model.BusinessProfile
import com.example.domain.model.BusinessStatus
import com.example.domain.model.BusinessType
import com.example.domain.model.EnquiryItem
import com.example.domain.model.OwnerAuditEntry
import com.example.domain.model.OwnerMessageItem
import com.example.domain.model.PlatformConfigSnapshot
import com.example.domain.model.PlatformSettings
import com.example.domain.model.PromoStatus
import com.example.domain.model.PromoType
import com.example.domain.model.PromotionItem
import com.example.domain.model.SponsorApplicationItem
import com.example.domain.model.SponsorLifecycleState
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.SupportTicketItem
import com.example.domain.model.TicketType
import com.example.domain.model.WholesalerListing
import com.example.domain.model.WholesalerReview
import com.example.domain.repository.MarketplaceRepository
import com.example.domain.repository.OwnerAdminRepository
import com.example.domain.repository.PreferencesRepository
import com.example.domain.repository.SupportRepository
import com.example.domain.repository.UserPreferencesState
import com.example.domain.rules.AdSessionCooldownGuard
import com.example.ui.support.AdvertiseWithUsScreen
import com.example.ui.theme.EnglishStrings
import com.example.ui.theme.KarobarManagerTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.UrduStrings
import com.example.ui.viewmodel.MarketplaceUiState
import com.example.ui.viewmodel.MarketplaceViewModel
import com.example.ui.viewmodel.OwnerViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger
import kotlin.system.measureTimeMillis

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-mdpi")
class Phase6EndToEndAuditTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun resetGuard() {
        AdSessionCooldownGuard.clear()
    }

    @After
    fun tearDownMain() {
        Dispatchers.resetMain()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `owner viewmodel eagerly populates overview KPIs while deferring audit tickets and config history`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val auditSubscribed = AtomicInteger(0)
        val ticketsSubscribed = AtomicInteger(0)
        val historySubscribed = AtomicInteger(0)
        val historySignal = CompletableDeferred<Unit>()

        val repo = FakePhase6OwnerAndMktRepo(
            onTicketsSubscribed = { ticketsSubscribed.incrementAndGet() },
            onAuditSubscribed = { auditSubscribed.incrementAndGet() },
            onHistorySubscribed = {
                historySubscribed.incrementAndGet()
                historySignal.complete(Unit)
            }
        )

        try {
            @Suppress("UNCHECKED_CAST")
            val vm = ViewModelProvider(
                store,
                object : ViewModelProvider.Factory {
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        OwnerViewModel("u_zk", "zk0967518@gmail.com", repo, repo) as T
                }
            )[OwnerViewModel::class.java]

            val collectJob = backgroundScope.launch { vm.uiState.collect {} }
            try {
                val state = vm.uiState.first {
                    it.businesses.isNotEmpty() && it.adCampaigns.isNotEmpty() && it.sponsorApplications.isNotEmpty()
                }
                assertEquals(1, state.adCampaigns.size)
                assertEquals(1, state.sponsorApplications.size)
                assertEquals(1, state.adPayments.size)
                assertEquals(0, ticketsSubscribed.get())
                assertEquals(0, auditSubscribed.get())
                assertEquals(0, historySubscribed.get())

                vm.ensureTabLoaded(7)
                kotlinx.coroutines.withContext(Dispatchers.IO) {
                    kotlinx.coroutines.withTimeout(2_000L) { historySignal.await() }
                }
                assertEquals(1, historySubscribed.get())
            } finally {
                collectJob.cancel()
            }
        } finally {
            store.clear()
        }
    }

    @Test
    fun `owner viewmodel preserves inputs on failure, invokes callback only on success, locks double-tap and rolls back config`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val publishGate = CompletableDeferred<Unit>()
        val repo = FakePhase6OwnerAndMktRepo(publishGate = publishGate)

        try {
            @Suppress("UNCHECKED_CAST")
            val vm = ViewModelProvider(
                store,
                object : ViewModelProvider.Factory {
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        OwnerViewModel("u_owner", "mypvtworkspace@gmail.com", repo, repo) as T
                }
            )[OwnerViewModel::class.java]

            // 1. Failure preserves inputs (onSuccess must NOT be called)
            repo.shouldFailMutations = true
            var clearedOnFailure = false
            vm.publishAnnouncement(
                title = "Holiday Closure",
                message = "Closed Friday",
                audience = AnnouncementAudience.ALL,
                durationDays = 2,
                onSuccess = { clearedOnFailure = true }
            )
            publishGate.complete(Unit)
            assertFalse(clearedOnFailure)
            assertFalse(vm.isBusy.value)
            assertTrue(vm.statusMessage.value.orEmpty().contains("simulated", ignoreCase = true))

            // 2. Success invokes callback AND double-tap guard ignores concurrent duplicate click
            repo.shouldFailMutations = false
            val gate2 = CompletableDeferred<Unit>()
            repo.publishGate = gate2
            var successCalls = 0
            vm.publishAnnouncement("Promo Live", "Deals ready", AnnouncementAudience.RETAILERS, 1) {
                successCalls++
            }
            vm.publishAnnouncement("Promo Live Duplicate", "Deals ready", AnnouncementAudience.RETAILERS, 1) {
                successCalls++
            }
            assertEquals(2, repo.publishCalls.get())
            gate2.complete(Unit)
            assertEquals(1, successCalls)
            assertFalse(vm.isBusy.value)

            // 3. Config rollback invokes repository and updates message
            vm.rollbackPlatformSettings(targetVersion = 1L)
            assertEquals(1L, repo.lastRolledBackVersion)
            assertTrue(vm.statusMessage.value.orEmpty().contains("Rolled back", ignoreCase = true))
        } finally {
            store.clear()
        }
    }

    @Test
    fun `ad session cooldown deduplicates impressions and records UTC date key with edit and pause self-service`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        // Verify domain cooldown unit rule directly
        assertTrue(AdSessionCooldownGuard.shouldRecordImpression("ad_cool_1", nowMs = 1_000L))
        assertFalse(AdSessionCooldownGuard.shouldRecordImpression("ad_cool_1", nowMs = 30_000L))
        assertTrue(AdSessionCooldownGuard.shouldRecordImpression("ad_cool_1", nowMs = 65_000L))
        AdSessionCooldownGuard.clear()

        val recordedDateKeys = mutableListOf<Pair<String, String>>()
        val prefsRepo = object : PreferencesRepository {
            override val preferencesFlow = flowOf(UserPreferencesState(ThemeMode.SYSTEM, "en", "b1", 0L))
            override suspend fun setThemeMode(mode: ThemeMode) {}
            override suspend fun setLanguageCode(languageCode: String) {}
            override suspend fun setActiveBusinessId(businessId: String) {}
            override suspend fun setLastCloudSyncEpochMs(epochMs: Long) {}
            override suspend fun recordAdImpressionForToday(campaignId: String, dateKey: String) {
                recordedDateKeys += (campaignId to dateKey)
            }
        }
        val repo = FakePhase6OwnerAndMktRepo()
        val store = ViewModelStore()
        try {
            @Suppress("UNCHECKED_CAST")
            val mktVm = ViewModelProvider(
                store,
                object : ViewModelProvider.Factory {
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        MarketplaceViewModel("u1", true, repo, repo, prefsRepo) as T
                }
            )[MarketplaceViewModel::class.java]

            // Rapid duplicate calls from recomposition must record only once
            mktVm.recordAdImpression("ad_session_1")
            mktVm.recordAdImpression("ad_session_1")
            assertEquals(1, repo.impressionsRecorded.get())
            assertEquals(1, recordedDateKeys.size)
            assertTrue(recordedDateKeys.first().second.matches(Regex("\\d{4}-\\d{2}-\\d{2}")))

            // Edit + pause actions flow to repository
            val campaign = repo.sampleCampaign
            mktVm.editAdCampaign(
                existing = campaign,
                headline = "Updated Deal",
                description = "Revised copy",
                mediaUrl = campaign.mediaUrl,
                thumbnailUrl = "",
                ctaAction = AdCtaAction.LEARN_MORE,
                destinationUrl = "https://karobar.pk/updated",
                targetCity = "Lahore",
                audience = "ALL"
            )
            assertEquals("Updated Deal", repo.lastEditedHeadline)

            mktVm.updateOwnAdCampaignStatus(campaign, AdCampaignStatus.PAUSED)
            assertEquals(AdCampaignStatus.PAUSED, repo.lastUpdatedOwnStatus)
        } finally {
            store.clear()
        }
    }

    @Test
    fun `advertise screen uses Access Fee terminology and shows edit pause stop advertiser controls`() {
        val repo = FakePhase6OwnerAndMktRepo()
        val mktVm = MarketplaceViewModel("u1", true, repo, repo)
        val biz = BusinessProfile("b1", "u1", "Al-Noor Wholesale", BusinessType.WHOLESALER, BusinessStatus.APPROVED, "Lahore", "0300", "Flour", 0, false, SubscriptionStatus.NONE, 0L)

        val pendingEditCamp = repo.sampleCampaign.copy(
            campaignId = "ad_pending_1",
            status = AdCampaignStatus.CHANGES_REQUESTED,
            approvalStatus = "CHANGES_REQUESTED",
            paymentConfirmed = false,
            paymentReceiptId = ""
        )
        val activePaidCamp = repo.sampleCampaign.copy(
            campaignId = "ad_active_1",
            status = AdCampaignStatus.ACTIVE,
            approvalStatus = "APPROVED",
            paymentConfirmed = true,
            paymentReceiptId = "rcpt_100"
        )

        composeRule.setContent {
            KarobarManagerTheme {
                AdvertiseWithUsScreen(
                    business = biz,
                    marketplaceState = MarketplaceUiState(
                        isLoading = false,
                        myAdCampaigns = listOf(pendingEditCamp, activePaidCamp)
                    ),
                    viewModel = mktVm
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("adv_tab_plans").assertIsDisplayed()
        composeRule.onNodeWithTag("adv_campaigns_lazy_list").performScrollToNode(hasTestTag("edit_ad_ad_pending_1"))
        composeRule.onNodeWithTag("edit_ad_ad_pending_1").assertIsDisplayed()
        composeRule.onNodeWithTag("adv_campaigns_lazy_list").performScrollToNode(hasTestTag("pause_ad_ad_active_1"))
        composeRule.onNodeWithTag("pause_ad_ad_active_1").assertIsDisplayed()
        composeRule.onNodeWithTag("stop_ad_ad_active_1").assertIsDisplayed()
        composeRule.onNodeWithTag("adv_tab_plans").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("submit_promo_button").assertIsDisplayed()

        // Dual-language policy string sanity check
        assertTrue(EnglishStrings.wholesalerPendingUrdu.contains("دستی"))
        assertTrue(UrduStrings.wholesalerPendingUrdu.contains("خودکار بلنگ نہیں"))
    }

    @Test
    fun `staged room offline POS and outbox latency benchmark stages 1 to 3 complete accurately`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, KarobarDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.karobarDao()
            val now = System.currentTimeMillis()
            dao.upsertProduct(
                ProductEntity("p_bench", "u1", "b_bench", "Basmati Rice", "Grains", "RICE-1", "KG", "Bag", 1, 20000L, 25000L, 5000L, 10L, "", "SYNCED", now, now)
            )

            // Stage 1: 25 atomic sales
            val s1Ms = measureTimeMillis {
                for (i in 1..25) {
                    val sid = "s1_$i"
                    dao.commitSaleAtomically(
                        sale = SaleEntity(sid, "u1", "b_bench", "req_s1_$i", null, "Walk-in", 25000L, 0L, 0L, 25000L, 20000L, 25000L, 0L, 0L, "CASH", "COMPLETED", "Rice", "PENDING_SYNC", now + i, now + i),
                        items = listOf(SaleItemEntity("${sid}_i", sid, "b_bench", "p_bench", "Basmati Rice", 1L, 25000L, 20000L, 25000L)),
                        movements = listOf(InventoryMovementEntity("${sid}_m", "u1", "b_bench", "p_bench", "Basmati Rice", -1L, "SALE", sid, "S1", "PENDING_SYNC", now + i)),
                        ledgerEntry = null,
                        syncOps = listOf(PendingSyncOpEntity("op_s1_$i", "u1", "b_bench", "SALE", sid, "UPSERT", "PENDING", 0, "", now + i))
                    )
                }
            }

            // Stage 2: 100 atomic sales
            val s2Ms = measureTimeMillis {
                for (i in 1..100) {
                    val sid = "s2_$i"
                    dao.commitSaleAtomically(
                        sale = SaleEntity(sid, "u1", "b_bench", "req_s2_$i", null, "Walk-in", 25000L, 0L, 0L, 25000L, 20000L, 25000L, 0L, 0L, "CASH", "COMPLETED", "Rice", "PENDING_SYNC", now + 100 + i, now + 100 + i),
                        items = listOf(SaleItemEntity("${sid}_i", sid, "b_bench", "p_bench", "Basmati Rice", 1L, 25000L, 20000L, 25000L)),
                        movements = listOf(InventoryMovementEntity("${sid}_m", "u1", "b_bench", "p_bench", "Basmati Rice", -1L, "SALE", sid, "S2", "PENDING_SYNC", now + 100 + i)),
                        ledgerEntry = null,
                        syncOps = listOf(PendingSyncOpEntity("op_s2_$i", "u1", "b_bench", "SALE", sid, "UPSERT", "PENDING", 0, "", now + 100 + i))
                    )
                }
            }

            // Stage 3: 1,000 indexed Room ops (500 outbox writes + 500 indexed reads)
            val s3Ms = measureTimeMillis {
                for (i in 1..500) {
                    dao.upsertPendingSyncOp(PendingSyncOpEntity("op_s3_$i", "u1", "b_bench", "PRODUCT", "p_bench", "UPSERT", "PENDING", 0, "", now + 1000 + i))
                    dao.getProductById("p_bench")
                }
            }

            val stockRemaining = dao.getProductById("p_bench")!!.stockBaseUnits
            assertEquals(5000L - 125L, stockRemaining)
            println("BENCHMARK_STAGE_1_25: elapsed=${s1Ms}ms ops=25 stock=$stockRemaining")
            println("BENCHMARK_STAGE_2_100: elapsed=${s2Ms}ms ops=100 stock=$stockRemaining")
            println("BENCHMARK_STAGE_3_1000: elapsed=${s3Ms}ms ops=1000 batch50=${dao.getNextSyncBatch(50).size}")
        } finally {
            db.close()
        }
    }
}

private class FakePhase6OwnerAndMktRepo(
    private val onTicketsSubscribed: () -> Unit = {},
    private val onAuditSubscribed: () -> Unit = {},
    private val onHistorySubscribed: () -> Unit = {},
    var publishGate: CompletableDeferred<Unit>? = null
) : OwnerAdminRepository, MarketplaceRepository, SupportRepository {

    var shouldFailMutations = false
    val publishCalls = AtomicInteger(0)
    val impressionsRecorded = AtomicInteger(0)
    var lastRolledBackVersion: Long = -1L
    var lastEditedHeadline: String = ""
    var lastUpdatedOwnStatus: AdCampaignStatus? = null

    val sampleCampaign = AdCampaignItem(
        campaignId = "ad_sample_1",
        businessId = "b1",
        ownerUid = "u1",
        businessName = "Punjab Flour Mills",
        format = AdFormat.BANNER,
        placement = AdPlacement.RETAILER_DASHBOARD_BANNER,
        headline = "Best Atta Deal",
        mediaUrl = "https://karobar.pk/atta.jpg",
        ctaAction = AdCtaAction.LEARN_MORE,
        destinationUrl = "https://karobar.pk/deal",
        targetCity = "Lahore",
        audience = "ALL",
        amountPaisa = 350000L,
        paymentRef = "TID-1",
        approvalStatus = "APPROVED",
        paymentConfirmed = true,
        paymentReceiptId = "rcpt_1",
        status = AdCampaignStatus.ACTIVE
    )

    override fun observeAllBusinesses() = flowOf(
        listOf(BusinessProfile("b1", "u1", "Punjab Flour", BusinessType.WHOLESALER, BusinessStatus.APPROVED, "Lahore", "0300", "Flour", 0, false, SubscriptionStatus.NONE, 0L))
    )

    override fun observeAllWholesalers() = flowOf(emptyList<WholesalerListing>())
    override fun observeAllPromotions() = flowOf(emptyList<PromotionItem>())
    override fun observeAllAnnouncements() = flowOf(
        listOf(AnnouncementBanner("a1", "Live Notice", "Msg", AnnouncementAudience.ALL, AnnouncementStatus.ACTIVE, 1000L, 9999999999999L, "Owner"))
    )

    override fun observeAllTickets(): Flow<List<SupportTicketItem>> = flow {
        onTicketsSubscribed()
        emit(emptyList())
    }

    override fun observeAuditLogs(): Flow<List<OwnerAuditEntry>> = flow {
        onAuditSubscribed()
        emit(emptyList())
    }

    override fun observeAllSponsorApplications() = flowOf(
        listOf(
            SponsorApplicationItem(
                applicationId = "sp1",
                applicantUid = "u1",
                businessId = "b1",
                businessName = "Punjab Flour",
                contactName = "Ali",
                contactPhone = "0300",
                city = "Lahore",
                category = "Flour",
                packageTier = "Gold",
                headline = "Sponsor",
                message = "Partner",
                targetPlacement = AdPlacement.BEST_WHOLESALERS,
                budgetPaisa = 500000L,
                state = SponsorLifecycleState.PENDING_OWNER_REVIEW
            )
        )
    )

    override fun observeAllAdCampaigns() = flowOf(listOf(sampleCampaign))
    override fun observeAllAdPayments() = flowOf(
        listOf(AdPaymentRecord("pay_1", "ad_sample_1", "sp1", "b1", "u1", "Punjab Flour", 350000L, "CASH", "rcpt_1", "mypvtworkspace@gmail.com", 1000L, "Paid"))
    )

    override fun observePlatformConfigHistory(): Flow<List<PlatformConfigSnapshot>> = flow {
        onHistorySubscribed()
        emit(listOf(PlatformConfigSnapshot("v1", 1L, "owner", 1000L, PlatformSettings(configurationVersion = 1L))))
    }

    override suspend fun updateBusinessApprovalOrStatus(actorUid: String, actorEmail: String, business: BusinessProfile, newStatus: BusinessStatus, reason: String) = Result.success(Unit)
    override suspend fun setFeatureEntitlement(actorUid: String, actorEmail: String, business: BusinessProfile, featureKey: String, enabled: Boolean, note: String) = Result.success(Unit)
    override suspend fun verifyPromotionRequest(actorUid: String, actorEmail: String, promotion: PromotionItem, newStatus: PromoStatus, durationDays: Int, reason: String) = Result.success(Unit)
    override suspend fun updateWholesalerSubscription(actorUid: String, actorEmail: String, business: BusinessProfile, status: SubscriptionStatus, durationDays: Int, reason: String) = Result.success(Unit)

    override suspend fun publishAnnouncement(actorUid: String, actorEmail: String, title: String, message: String, audience: AnnouncementAudience, durationDays: Int): Result<Unit> {
        publishCalls.incrementAndGet()
        publishGate?.await()
        return if (shouldFailMutations) Result.failure(IllegalStateException("Simulated backend error"))
        else Result.success(Unit)
    }

    override suspend fun withdrawAnnouncement(actorUid: String, actorEmail: String, announcementId: String, reason: String) = Result.success(Unit)
    override suspend fun replyToTicket(actorUid: String, actorEmail: String, ticketId: String, reply: String) = Result.success(Unit)
    override suspend fun updatePlatformSettings(actorUid: String, actorEmail: String, settings: PlatformSettings) = Result.success(Unit)

    override suspend fun rollbackPlatformSettings(actorUid: String, actorEmail: String, targetVersion: Long): Result<PlatformSettings> {
        lastRolledBackVersion = targetVersion
        return Result.success(PlatformSettings(configurationVersion = 3L))
    }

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

    override suspend fun editAdCampaign(
        campaign: AdCampaignItem,
        format: AdFormat,
        placement: AdPlacement,
        headline: String,
        description: String,
        mediaUrl: String,
        thumbnailUrl: String,
        mediaDurationSec: Int,
        ctaAction: AdCtaAction,
        destinationUrl: String,
        targetCity: String,
        audience: String,
        paymentRef: String
    ): Result<Unit> {
        lastEditedHeadline = headline
        return Result.success(Unit)
    }

    override suspend fun updateOwnAdCampaignStatus(campaign: AdCampaignItem, newStatus: AdCampaignStatus): Result<Unit> {
        lastUpdatedOwnStatus = newStatus
        return Result.success(Unit)
    }

    override suspend fun recordAdImpression(campaignId: String): Result<Unit> {
        impressionsRecorded.incrementAndGet()
        return Result.success(Unit)
    }

    override fun observeMySupportTickets(userId: String) = flowOf(emptyList<SupportTicketItem>())
    override suspend fun submitSupportTicket(userId: String, businessId: String, businessName: String, ticketType: TicketType, featureKey: String, subject: String, message: String) = Result.success(Unit)
}
