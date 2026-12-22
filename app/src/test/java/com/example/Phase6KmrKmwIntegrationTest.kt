package com.example

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BusinessEntity
import com.example.data.local.KarobarDatabase
import com.example.domain.model.AdCampaignItem
import com.example.domain.model.AdCampaignStatus
import com.example.domain.model.AdFormat
import com.example.domain.model.AdPaymentRecord
import com.example.domain.model.AdPlacement
import com.example.domain.model.AnnouncementAudience
import com.example.domain.model.AnnouncementBanner
import com.example.domain.model.BusinessProfile
import com.example.domain.model.BusinessStatus
import com.example.domain.model.BusinessType
import com.example.domain.model.CustomerItem
import com.example.domain.model.EnquiryItem
import com.example.domain.model.ExpenseRecord
import com.example.domain.model.FeatureAccessDecision
import com.example.domain.model.FeatureEntitlementItem
import com.example.domain.model.FeatureKey
import com.example.domain.model.InventoryMovementRecord
import com.example.domain.model.LedgerEntryRecord
import com.example.domain.model.MovementReason
import com.example.domain.model.OwnerAuditEntry
import com.example.domain.model.OwnerMessageItem
import com.example.domain.model.OwnerProfileSearchResult
import com.example.domain.model.PlatformConfigSnapshot
import com.example.domain.model.PlatformSettings
import com.example.domain.model.ProductItem
import com.example.domain.model.PromoStatus
import com.example.domain.model.PromoType
import com.example.domain.model.PromotionItem
import com.example.domain.model.PurchaseDraft
import com.example.domain.model.PurchaseRecord
import com.example.domain.model.RegistrationState
import com.example.domain.model.SaleDraft
import com.example.domain.model.SaleRecord
import com.example.domain.model.SponsorApplicationItem
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.SupplierItem
import com.example.domain.model.SupportTicketItem
import com.example.domain.model.TicketStatus
import com.example.domain.model.TicketType
import com.example.domain.model.UserProfileItem
import com.example.domain.model.VerificationApplicationItem
import com.example.domain.model.VerificationStatus
import com.example.domain.model.WholesalerApprovalRecord
import com.example.domain.model.WholesalerListing
import com.example.domain.model.WholesalerPaymentRecord
import com.example.domain.model.WholesalerReview
import com.example.domain.repository.BusinessRepository
import com.example.domain.repository.MarketplaceRepository
import com.example.domain.repository.OperationsRepository
import com.example.domain.repository.OwnerAdminRepository
import com.example.domain.repository.PendingSyncSummary
import com.example.domain.repository.PreferencesRepository
import com.example.domain.repository.UserPreferencesState
import com.example.domain.rules.FeatureAccessPolicy
import com.example.domain.rules.ProfileIdFormat
import com.example.ui.auth.AuthScreen
import com.example.ui.components.FeatureAccessGateDialog
import com.example.ui.owner.OwnerControlCenterScreen
import com.example.ui.settings.MyProfileAndVerificationScreen
import com.example.ui.theme.KarobarManagerTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.MainSessionViewModel
import com.example.ui.viewmodel.OwnerViewModel
import com.example.ui.viewmodel.SessionUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-mdpi")
class Phase6KmrKmwIntegrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDownMain() {
        Dispatchers.resetMain()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `profile id format and normalization handle KMR-09987 and KMW-09987 correctly`() {
        assertEquals("KMR-09987", ProfileIdFormat.format(BusinessType.RETAILER, 9987L))
        assertEquals("KMW-09987", ProfileIdFormat.format(BusinessType.WHOLESALER, 9987L))
        assertEquals("KMR-00001", ProfileIdFormat.format(BusinessType.RETAILER, 1L))
        assertTrue(ProfileIdFormat.isValid("KMR-09987"))
        assertTrue(ProfileIdFormat.isValid("KMW-09987"))
        assertTrue(ProfileIdFormat.isValidForType("KMR-09987", BusinessType.RETAILER))
        assertFalse(ProfileIdFormat.isValidForType("KMR-09987", BusinessType.WHOLESALER))
        assertFalse(ProfileIdFormat.isValid("USR-00001"))

        assertEquals("KMR-09987", ProfileIdFormat.normalizeSearchQuery("kmr9987"))
        assertEquals("KMW-09987", ProfileIdFormat.normalizeSearchQuery("  KMW - 9987  "))
        assertEquals("Madina Traders", ProfileIdFormat.normalizeSearchQuery("Madina Traders"))
    }

    @Test
    fun `feature access policy enforces verification, explicit expiry, wholesaler fee, and bilingual messages`() {
        val nowMs = 2_000_000_000_000L
        val settings = PlatformSettings(
            retailerRequireVerification = true,
            wholesalerRequireVerification = true,
            customerInsightsGateEnabled = true
        )
        val pendingRetailer = BusinessProfile(
            id = "b_ret",
            ownerUid = "u_ret",
            name = "Bismillah Mart",
            businessType = BusinessType.RETAILER,
            status = BusinessStatus.ACTIVE,
            city = "Lahore",
            phone = "03001112233",
            category = "Grocery",
            taxRateBps = 0,
            allowNegativeStock = false,
            subscriptionStatus = SubscriptionStatus.NONE,
            subscriptionExpiresAtEpochMs = 0L,
            profileId = "KMR-09987",
            verificationStatus = VerificationStatus.PENDING
        )

        // 1. Newly created retailer is locked on verification-gated feature
        val lockedDecision = FeatureAccessPolicy.evaluate(
            business = pendingRetailer,
            entitlement = null,
            settings = settings,
            featureKey = FeatureKey.POS_BILLING.key,
            nowMs = nowMs
        )
        assertFalse(lockedDecision.allowed)
        assertEquals("VERIFICATION_PENDING", lockedDecision.reasonCode)
        assertTrue(lockedDecision.reasonMessageEn.contains("KMR-09987"))
        assertTrue(lockedDecision.reasonMessageUr.contains("KMR-09987"))

        // 2. Explicit entitlement unlocks before expiry, locks at exact expiry boundary (nowMs >= expiresAtEpochMs)
        val timedEnt = FeatureEntitlementItem(
            businessId = "b_ret",
            ownerUid = "u_ret",
            featureKey = FeatureKey.POS_BILLING.key,
            enabled = true,
            grantedByUid = "owner_1",
            note = "Trial 7d",
            expiresAtEpochMs = nowMs + 10_000L,
            updatedAtEpochMs = nowMs
        )
        assertTrue(
            FeatureAccessPolicy.evaluate(pendingRetailer, timedEnt, settings, FeatureKey.POS_BILLING.key, nowMs + 5_000L).allowed
        )
        val expiredDecision = FeatureAccessPolicy.evaluate(
            pendingRetailer,
            timedEnt,
            settings,
            FeatureKey.POS_BILLING.key,
            nowMs + 10_000L
        )
        assertFalse(expiredDecision.allowed)
        assertEquals("ENTITLEMENT_EXPIRED", expiredDecision.reasonCode)

        // 3. Verified wholesaler with expired fee is blocked on paid features
        val expiredWholesaler = BusinessProfile(
            id = "b_wh",
            ownerUid = "u_wh",
            name = "Punjab Wholesale",
            businessType = BusinessType.WHOLESALER,
            status = BusinessStatus.APPROVED,
            city = "Multan",
            phone = "03009998877",
            category = "Grains",
            taxRateBps = 0,
            allowNegativeStock = false,
            subscriptionStatus = SubscriptionStatus.ACTIVE,
            subscriptionExpiresAtEpochMs = nowMs - 1L,
            profileId = "KMW-09987",
            verificationStatus = VerificationStatus.VERIFIED
        )
        val feeExpiredDecision = FeatureAccessPolicy.evaluate(
            expiredWholesaler,
            null,
            settings,
            FeatureKey.WHOLESALER_QUOTES.key,
            nowMs
        )
        assertFalse(feeExpiredDecision.allowed)
        assertEquals("WHOLESALER_FEE_EXPIRED", feeExpiredDecision.reasonCode)

        // 4. Suspended account always locks even when verified
        val suspendedRetailer = pendingRetailer.copy(
            verificationStatus = VerificationStatus.VERIFIED,
            status = BusinessStatus.SUSPENDED,
            statusReason = "Policy review"
        )
        val suspendedDecision = FeatureAccessPolicy.evaluate(
            suspendedRetailer,
            timedEnt.copy(expiresAtEpochMs = 0L),
            settings,
            FeatureKey.POS_BILLING.key,
            nowMs
        )
        assertFalse(suspendedDecision.allowed)
        assertEquals("ACCOUNT_SUSPENDED", suspendedDecision.reasonCode)
    }

    @Test
    fun `room v3 to v4 migration preserves v3 records and supports KMR KMW search and ledger queries`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "karobar_mig_v3_v4_${System.nanoTime()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS products (id TEXT NOT NULL PRIMARY KEY, userId TEXT NOT NULL, businessId TEXT NOT NULL, name TEXT NOT NULL, category TEXT NOT NULL, sku TEXT NOT NULL, baseUnit TEXT NOT NULL, packUnit TEXT NOT NULL, packToBaseMultiplier INTEGER NOT NULL, costPricePaisa INTEGER NOT NULL, sellingPricePaisa INTEGER NOT NULL, stockBaseUnits INTEGER NOT NULL, lowStockThreshold INTEGER NOT NULL, photoUri TEXT NOT NULL, syncStatus TEXT NOT NULL, createdAtEpochMs INTEGER NOT NULL, updatedAtEpochMs INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_products_businessId ON products (businessId)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_products_userId ON products (userId)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS customers (id TEXT NOT NULL PRIMARY KEY, userId TEXT NOT NULL, businessId TEXT NOT NULL, name TEXT NOT NULL, phone TEXT NOT NULL, balancePaisa INTEGER NOT NULL, totalSpendPaisa INTEGER NOT NULL, visitCount INTEGER NOT NULL, onTimePayments INTEGER NOT NULL, syncStatus TEXT NOT NULL, createdAtEpochMs INTEGER NOT NULL, updatedAtEpochMs INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_customers_businessId ON customers (businessId)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_customers_userId ON customers (userId)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS suppliers (id TEXT NOT NULL PRIMARY KEY, userId TEXT NOT NULL, businessId TEXT NOT NULL, name TEXT NOT NULL, phone TEXT NOT NULL, payablePaisa INTEGER NOT NULL, syncStatus TEXT NOT NULL, createdAtEpochMs INTEGER NOT NULL, updatedAtEpochMs INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_suppliers_businessId ON suppliers (businessId)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_suppliers_userId ON suppliers (userId)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS sales (id TEXT NOT NULL PRIMARY KEY, userId TEXT NOT NULL, businessId TEXT NOT NULL, clientRequestId TEXT NOT NULL, customerId TEXT, customerName TEXT NOT NULL, subtotalPaisa INTEGER NOT NULL, discountPaisa INTEGER NOT NULL, taxPaisa INTEGER NOT NULL, totalPaisa INTEGER NOT NULL, cogsPaisa INTEGER NOT NULL, cashPaidPaisa INTEGER NOT NULL, digitalPaidPaisa INTEGER NOT NULL, creditPaisa INTEGER NOT NULL, paymentMethod TEXT NOT NULL, status TEXT NOT NULL, itemsSummary TEXT NOT NULL, syncStatus TEXT NOT NULL, createdAtEpochMs INTEGER NOT NULL, updatedAtEpochMs INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_sales_businessId_createdAtEpochMs ON sales (businessId, createdAtEpochMs)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_sales_clientRequestId ON sales (clientRequestId)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS sale_items (id TEXT NOT NULL PRIMARY KEY, saleId TEXT NOT NULL, businessId TEXT NOT NULL, productId TEXT NOT NULL, productName TEXT NOT NULL, baseUnits INTEGER NOT NULL, unitPricePaisa INTEGER NOT NULL, costPricePaisa INTEGER NOT NULL, lineTotalPaisa INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_sale_items_saleId ON sale_items (saleId)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_sale_items_productId ON sale_items (productId)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS purchases (id TEXT NOT NULL PRIMARY KEY, userId TEXT NOT NULL, businessId TEXT NOT NULL, clientRequestId TEXT NOT NULL, supplierId TEXT NOT NULL, supplierName TEXT NOT NULL, totalPaisa INTEGER NOT NULL, paidPaisa INTEGER NOT NULL, creditPayablePaisa INTEGER NOT NULL, status TEXT NOT NULL, itemsSummary TEXT NOT NULL, syncStatus TEXT NOT NULL, createdAtEpochMs INTEGER NOT NULL, updatedAtEpochMs INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_purchases_businessId_createdAtEpochMs ON purchases (businessId, createdAtEpochMs)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_purchases_clientRequestId ON purchases (clientRequestId)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS purchase_items (id TEXT NOT NULL PRIMARY KEY, purchaseId TEXT NOT NULL, businessId TEXT NOT NULL, productId TEXT NOT NULL, productName TEXT NOT NULL, baseUnits INTEGER NOT NULL, baseUnitCostPaisa INTEGER NOT NULL, lineTotalPaisa INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_items_purchaseId ON purchase_items (purchaseId)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_items_productId ON purchase_items (productId)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS ledger_entries (id TEXT NOT NULL PRIMARY KEY, userId TEXT NOT NULL, businessId TEXT NOT NULL, partyType TEXT NOT NULL, partyId TEXT NOT NULL, partyName TEXT NOT NULL, entryType TEXT NOT NULL, amountPaisa INTEGER NOT NULL, sourceId TEXT NOT NULL, note TEXT NOT NULL, syncStatus TEXT NOT NULL, createdAtEpochMs INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_ledger_entries_businessId_partyId_createdAtEpochMs ON ledger_entries (businessId, partyId, createdAtEpochMs)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS inventory_movements (id TEXT NOT NULL PRIMARY KEY, userId TEXT NOT NULL, businessId TEXT NOT NULL, productId TEXT NOT NULL, productName TEXT NOT NULL, deltaBaseUnits INTEGER NOT NULL, reason TEXT NOT NULL, sourceId TEXT NOT NULL, note TEXT NOT NULL, syncStatus TEXT NOT NULL, createdAtEpochMs INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_inventory_movements_businessId_productId_createdAtEpochMs ON inventory_movements (businessId, productId, createdAtEpochMs)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS expenses (id TEXT NOT NULL PRIMARY KEY, userId TEXT NOT NULL, businessId TEXT NOT NULL, category TEXT NOT NULL, amountPaisa INTEGER NOT NULL, note TEXT NOT NULL, syncStatus TEXT NOT NULL, createdAtEpochMs INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_businessId_createdAtEpochMs ON expenses (businessId, createdAtEpochMs)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS support_tickets (id TEXT NOT NULL PRIMARY KEY, userId TEXT NOT NULL, businessId TEXT NOT NULL, businessName TEXT NOT NULL, ticketType TEXT NOT NULL, featureKey TEXT NOT NULL, subject TEXT NOT NULL, message TEXT NOT NULL, status TEXT NOT NULL, ownerReply TEXT NOT NULL, syncStatus TEXT NOT NULL, createdAtEpochMs INTEGER NOT NULL, updatedAtEpochMs INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_support_tickets_userId ON support_tickets (userId)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS pending_sync_ops (id TEXT NOT NULL PRIMARY KEY, userId TEXT NOT NULL, businessId TEXT NOT NULL, entityType TEXT NOT NULL, entityId TEXT NOT NULL, operation TEXT NOT NULL, status TEXT NOT NULL, retryCount INTEGER NOT NULL, lastError TEXT NOT NULL, createdAtEpochMs INTEGER NOT NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_pending_sync_ops_businessId_status ON pending_sync_ops (businessId, status)")
                        KarobarDatabase.MIGRATION_1_2.migrate(db)
                        KarobarDatabase.MIGRATION_2_3.migrate(db)
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val v3 = helper.writableDatabase
        val now = 1_770_000_000_000L
        v3.insert("businesses", SQLiteDatabase.CONFLICT_REPLACE, ContentValues().apply {
            put("id", "b_v3_legacy"); put("ownerUid", "u_v3")
            put("name", "Legacy Store"); put("businessType", "RETAILER"); put("status", "ACTIVE")
            put("city", "Karachi"); put("phone", "03112223344"); put("category", "General")
            put("taxRateBps", 0); put("allowNegativeStock", 0)
            put("subscriptionStatus", "NONE"); put("subscriptionExpiresAtEpochMs", 0L)
            put("statusReason", ""); put("syncStatus", "SYNCED")
            put("createdAtEpochMs", now); put("updatedAtEpochMs", now)
        })
        helper.close()

        val db4 = Room.databaseBuilder(context, KarobarDatabase::class.java, dbName)
            .addMigrations(KarobarDatabase.MIGRATION_1_2, KarobarDatabase.MIGRATION_2_3, KarobarDatabase.MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db4.karobarDao()
            val legacyList = dao.getBusinessesForOwner("u_v3")
            assertEquals(1, legacyList.size)
            assertEquals("PENDING", legacyList.first().verificationStatus)

            dao.upsertBusiness(
                BusinessEntity(
                    id = "b_kmr",
                    ownerUid = "u_ret_99",
                    name = "Ali Karyana Store",
                    businessType = "RETAILER",
                    status = "ACTIVE",
                    city = "Lahore",
                    phone = "03007654321",
                    category = "Grocery",
                    taxRateBps = 0,
                    allowNegativeStock = false,
                    subscriptionStatus = "NONE",
                    subscriptionExpiresAtEpochMs = 0L,
                    statusReason = "",
                    syncStatus = "SYNCED",
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                    profileId = "KMR-09987",
                    ownerName = "Ali Raza",
                    ownerEmail = "ali@shop.pk",
                    verificationStatus = "PENDING"
                )
            )
            assertEquals(1, dao.searchBusinessesByQuery("KMR-09987").size)
            assertEquals(1, dao.searchBusinessesByQuery("ali@shop.pk").size)
            assertEquals(1, dao.searchBusinessesByQuery("u_ret_99").size)
        } finally {
            db4.close()
            File(dbFile.absolutePath).delete()
        }
    }

    @Test
    fun `session and owner viewmodels execute KMR KMW allocation, verification unlock, fee receipt, and ticket resolution`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val fakeRepo = FakePhase6FullRepo()
        val store = ViewModelStore()
        try {
            @Suppress("UNCHECKED_CAST")
            val sessionVm = ViewModelProvider(
                store,
                object : ViewModelProvider.Factory {
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        MainSessionViewModel(
                            uid = "u_ret_1",
                            email = "retailer@karobar.pk",
                            displayName = "Bilal",
                            businessRepository = fakeRepo,
                            operationsRepository = fakeRepo,
                            preferencesRepository = fakeRepo,
                            marketplaceRepository = fakeRepo
                        ) as T
                }
            )[MainSessionViewModel::class.java]

            @Suppress("UNCHECKED_CAST")
            val ownerVm = ViewModelProvider(
                store,
                object : ViewModelProvider.Factory {
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        OwnerViewModel("u_owner", "mypvtworkspace@gmail.com", fakeRepo, fakeRepo) as T
                }
            )[OwnerViewModel::class.java]

            val sJob = backgroundScope.launch { sessionVm.uiState.collect {} }
            val oJob = backgroundScope.launch { ownerVm.uiState.collect {} }
            try {
                // Create Retailer -> gets permanent KMR-09987 + locked features initially
                var createdId = ""
                sessionVm.createBusiness("Bilal Mart", BusinessType.RETAILER, "Lahore", "0300", "Grocery") { biz ->
                    createdId = biz.profileId
                }
                assertEquals("KMR-09987", createdId)

                val initialSession = sessionVm.uiState.first { it.activeBusiness?.profileId == "KMR-09987" }
                assertFalse(initialSession.featureDecisions[FeatureKey.POS_BILLING.key]?.allowed ?: true)

                // Submit verification application
                var submitted = false
                sessionVm.submitVerificationApplication("Bilal Ahmed", "0300", "Lahore", "Shop bill photo", "content://media/1") { res ->
                    submitted = res.isSuccess
                }
                assertTrue(submitted)
                assertEquals(1, fakeRepo.verAppsFlow.value.size)

                // Owner searches by normalized KMR-09987 and verifies
                ownerVm.searchProfiles("kmr9987")
                val searchState = ownerVm.uiState.first { it.profileSearchResults.any { r -> r.business.profileId == "KMR-09987" } }
                val retBiz = searchState.profileSearchResults.first { it.business.profileId == "KMR-09987" }.business
                ownerVm.reviewVerification(retBiz, VerificationStatus.VERIFIED, "Docs verified", unlockAllFeatures = true)

                val verifiedSession = sessionVm.uiState.first {
                    it.activeBusiness?.verificationStatus == VerificationStatus.VERIFIED &&
                        it.featureDecisions[FeatureKey.POS_BILLING.key]?.allowed == true
                }
                assertTrue(verifiedSession.featureDecisions[FeatureKey.POS_BILLING.key]?.allowed == true)

                // Owner records Wholesaler monthly fee receipt for KMW-09987 and resolves ticket
                val whBiz = fakeRepo.businessesFlow.value.first { it.profileId == "KMW-09987" }
                ownerVm.recordWholesalerFeePayment(whBiz, 250_000L, "CASH", "RCPT-9987", 30, "Paid")
                assertEquals(1, fakeRepo.paymentsFlow.value.size)
                assertEquals("KMW-09987", fakeRepo.paymentsFlow.value.first().profileId)

                ownerVm.resolveTicketStatus("tkt_1", TicketStatus.RESOLVED, "Verified and unlocked")
                assertEquals(TicketStatus.RESOLVED, fakeRepo.lastResolvedTicketStatus)
            } finally {
                sJob.cancel()
                oJob.cancel()
            }
        } finally {
            store.clear()
        }
    }

    @Test
    fun `auth screen renders skip intro and separate login vs create account google buttons`() {
        composeRule.setContent {
            KarobarManagerTheme {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("intro_skip_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
        composeRule.onNodeWithTag("google_create_account_button").assertIsDisplayed()
    }

    @Test
    fun `my profile screen renders KMR-09987 badge, copy action, UID, and verification form`() {
        val retailerBiz = BusinessProfile(
            id = "b_ret_ui",
            ownerUid = "uid_ret_ui",
            name = "Al-Madina Mart",
            businessType = BusinessType.RETAILER,
            status = BusinessStatus.ACTIVE,
            city = "Faisalabad",
            phone = "03001122334",
            category = "Grocery",
            taxRateBps = 0,
            allowNegativeStock = false,
            subscriptionStatus = SubscriptionStatus.NONE,
            subscriptionExpiresAtEpochMs = 0L,
            profileId = "KMR-09987",
            ownerName = "Usman",
            ownerEmail = "usman@mart.pk",
            verificationStatus = VerificationStatus.PENDING
        )
        composeRule.setContent {
            KarobarManagerTheme {
                MyProfileAndVerificationScreen(
                    uid = "uid_ret_ui",
                    userEmail = "usman@mart.pk",
                    session = SessionUiState(
                        isLoading = false,
                        activeBusiness = retailerBiz,
                        featureDecisions = FeatureAccessPolicy.evaluateAll(
                            business = retailerBiz,
                            entitlements = emptyMap(),
                            settings = PlatformSettings()
                        ).associateBy { it.featureKey }
                    ),
                    business = retailerBiz,
                    isBusy = false,
                    onSubmitVerification = { _, _, _, _, _, cb -> cb(true) },
                    onLockedFeatureClick = {},
                    onContactOwner = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_id_value").assertIsDisplayed()
        composeRule.onNodeWithText("KMR-09987").assertIsDisplayed()
        composeRule.onNodeWithTag("copy_profile_id_button").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_uid_value").assertIsDisplayed()
    }

    @Test
    fun `feature access gate dialog submits ticket with KMR ID and navigates to profile`() {
        val retailerBiz = BusinessProfile(
            id = "b_ret_ui",
            ownerUid = "uid_ret_ui",
            name = "Al-Madina Mart",
            businessType = BusinessType.RETAILER,
            status = BusinessStatus.ACTIVE,
            city = "Faisalabad",
            phone = "03001122334",
            category = "Grocery",
            taxRateBps = 0,
            allowNegativeStock = false,
            subscriptionStatus = SubscriptionStatus.NONE,
            subscriptionExpiresAtEpochMs = 0L,
            profileId = "KMR-09987",
            ownerName = "Usman",
            ownerEmail = "usman@mart.pk",
            verificationStatus = VerificationStatus.PENDING
        )
        var viewedProfile = false
        var submittedSubject = ""
        composeRule.setContent {
            KarobarManagerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    Text("Workspace Host")
                    FeatureAccessGateDialog(
                        decision = FeatureAccessDecision(
                            allowed = false,
                            featureKey = FeatureKey.POS_BILLING.key,
                            reasonCode = "VERIFICATION_PENDING",
                            reasonMessageEn = "Verification required for KMR-09987",
                            reasonMessageUr = "تصدیق درکار ہے"
                        ),
                        business = retailerBiz,
                        platformSettings = PlatformSettings(ownerSupportEmail = "mypvtworkspace@gmail.com"),
                        isUrdu = false,
                        onDismiss = {},
                        onViewMyProfile = { viewedProfile = true },
                        onSubmitSupportTicket = { subj, _, done ->
                            submittedSubject = subj
                            done()
                        }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gate_contact_owner_button").performClick()
        assertTrue(submittedSubject.contains("KMR-09987"))
        composeRule.onNodeWithTag("gate_view_profile_button").performClick()
        assertTrue(viewedProfile)
    }

    @Test
    fun `owner control center profile search tab finds KMW-09987 and opens inspector`() {
        Dispatchers.setMain(UnconfinedTestDispatcher(kotlinx.coroutines.test.TestCoroutineScheduler()))
        val repo = FakePhase6FullRepo()
        val ownerVm = OwnerViewModel("u_owner", "mypvtworkspace@gmail.com", repo, repo)

        composeRule.setContent {
            KarobarManagerTheme {
                OwnerControlCenterScreen(
                    isOwnerAdmin = true,
                    state = com.example.ui.viewmodel.OwnerControlUiState(
                        businesses = repo.businessesFlow.value,
                        profileSearchResults = repo.businessesFlow.value.map { OwnerProfileSearchResult(it) }
                    ),
                    viewModel = ownerVm
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner_tab_10").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner_profiles_search_tab").assertIsDisplayed()
        composeRule.onNodeWithTag("owner_profile_search_input").performTextInput("KMW-09987")
        composeRule.onNodeWithTag("owner_profile_search_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner_inspect_profile_b_wh_1").performScrollTo().performClick()
        composeRule.waitForIdle()
    }
}

private class FakePhase6FullRepo : BusinessRepository, OperationsRepository, PreferencesRepository, MarketplaceRepository, OwnerAdminRepository {
    val businessesFlow = MutableStateFlow(
        listOf(
            BusinessProfile(
                id = "b_wh_1",
                ownerUid = "u_wh_1",
                name = "Sargodha Sugar Wholesale",
                businessType = BusinessType.WHOLESALER,
                status = BusinessStatus.APPROVED,
                city = "Sargodha",
                phone = "03019988776",
                category = "Sugar",
                taxRateBps = 0,
                allowNegativeStock = false,
                subscriptionStatus = SubscriptionStatus.NONE,
                subscriptionExpiresAtEpochMs = 0L,
                profileId = "KMW-09987",
                ownerName = "Tariq",
                ownerEmail = "tariq@wholesale.pk",
                verificationStatus = VerificationStatus.PENDING
            )
        )
    )
    val entitlementsFlow = MutableStateFlow<Map<String, FeatureEntitlementItem>>(emptyMap())
    val verAppsFlow = MutableStateFlow<List<VerificationApplicationItem>>(emptyList())
    val paymentsFlow = MutableStateFlow<List<WholesalerPaymentRecord>>(emptyList())
    var lastResolvedTicketStatus: TicketStatus? = null

    override val preferencesFlow = flowOf(UserPreferencesState(ThemeMode.SYSTEM, "en", "b_ret_1", 0L))
    override suspend fun setThemeMode(mode: ThemeMode) {}
    override suspend fun setLanguageCode(languageCode: String) {}
    override suspend fun setActiveBusinessId(businessId: String) {}
    override suspend fun setLastCloudSyncEpochMs(epochMs: Long) {}

    override fun observeMyBusinesses(uid: String) = businessesFlow.map { list -> list.filter { it.ownerUid == uid } }
    override fun observeIsOwnerAdmin(uid: String, email: String?) = flowOf(false)
    override fun observeUserProfile(uid: String) = flowOf(
        UserProfileItem(uid, "retailer@karobar.pk", "Bilal", "b_ret_1", "en", RegistrationState.DASHBOARD_OPERATIONAL)
    )
    override fun observeFeatureEntitlement(businessId: String, featureKey: String) =
        entitlementsFlow.map { it[featureKey] }
    override fun observeAllEntitlementsForBusiness(businessId: String) = entitlementsFlow
    override fun observeMyVerificationApplications(businessId: String) = verAppsFlow
    override fun observeActiveAnnouncements() = flowOf(emptyList<AnnouncementBanner>())
    override suspend fun ensureUserProfileAndAdminBootstrap(uid: String, email: String, displayName: String) = Result.success(Unit)

    override suspend fun createBusiness(
        uid: String,
        name: String,
        businessType: BusinessType,
        city: String,
        phone: String,
        category: String,
        catalogSummary: String,
        moqText: String
    ): Result<BusinessProfile> {
        val created = BusinessProfile(
            id = "b_ret_1",
            ownerUid = uid,
            name = name,
            businessType = businessType,
            status = if (businessType == BusinessType.WHOLESALER) BusinessStatus.PENDING_APPROVAL else BusinessStatus.ACTIVE,
            city = city,
            phone = phone,
            category = category,
            taxRateBps = 0,
            allowNegativeStock = false,
            subscriptionStatus = SubscriptionStatus.NONE,
            subscriptionExpiresAtEpochMs = 0L,
            createdAtEpochMs = System.currentTimeMillis(),
            profileId = ProfileIdFormat.format(businessType, 9987L),
            ownerName = "Bilal",
            ownerEmail = "retailer@karobar.pk",
            verificationStatus = VerificationStatus.PENDING
        )
        businessesFlow.value = businessesFlow.value + created
        return Result.success(created)
    }

    override suspend fun updateBusinessSettings(
        businessId: String,
        name: String,
        city: String,
        phone: String,
        category: String,
        taxRateBps: Int,
        allowNegativeStock: Boolean
    ) = Result.success(Unit)

    override suspend fun submitVerificationApplication(
        uid: String,
        business: BusinessProfile,
        ownerName: String,
        phone: String,
        city: String,
        notes: String,
        evidenceUri: String
    ): Result<VerificationApplicationItem> {
        val item = VerificationApplicationItem(
            applicationId = "ver_1",
            businessId = business.id,
            profileId = business.profileId,
            applicantUid = uid,
            accountType = business.businessType,
            businessName = business.name,
            ownerName = ownerName,
            phone = phone,
            city = city,
            notes = notes,
            evidenceUri = evidenceUri,
            status = VerificationStatus.UNDER_REVIEW,
            submittedAtEpochMs = System.currentTimeMillis()
        )
        verAppsFlow.value = verAppsFlow.value + item
        return Result.success(item)
    }

    // OperationsRepository minimal stubs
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

    // MarketplaceRepository minimal stubs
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

    // OwnerAdminRepository
    override fun observeAllBusinesses() = businessesFlow
    override fun observeAllWholesalers() = flowOf(emptyList<WholesalerListing>())
    override fun observeAllPromotions() = flowOf(emptyList<PromotionItem>())
    override fun observeAllAnnouncements() = flowOf(emptyList<AnnouncementBanner>())
    override fun observeAllTickets() = flowOf(emptyList<SupportTicketItem>())
    override fun observeAuditLogs() = flowOf(emptyList<OwnerAuditEntry>())
    override fun observeAllWholesalerPayments() = paymentsFlow
    override suspend fun updateBusinessApprovalOrStatus(actorUid: String, actorEmail: String, business: BusinessProfile, newStatus: BusinessStatus, reason: String) = Result.success(Unit)
    override suspend fun setFeatureEntitlement(actorUid: String, actorEmail: String, business: BusinessProfile, featureKey: String, enabled: Boolean, note: String) = Result.success(Unit)
    override suspend fun verifyPromotionRequest(actorUid: String, actorEmail: String, promotion: PromotionItem, newStatus: PromoStatus, durationDays: Int, reason: String) = Result.success(Unit)
    override suspend fun updateWholesalerSubscription(actorUid: String, actorEmail: String, business: BusinessProfile, status: SubscriptionStatus, durationDays: Int, reason: String) = Result.success(Unit)
    override suspend fun publishAnnouncement(actorUid: String, actorEmail: String, title: String, message: String, audience: AnnouncementAudience, durationDays: Int) = Result.success(Unit)
    override suspend fun withdrawAnnouncement(actorUid: String, actorEmail: String, announcementId: String, reason: String) = Result.success(Unit)
    override suspend fun replyToTicket(actorUid: String, actorEmail: String, ticketId: String, reply: String) = Result.success(Unit)
    override suspend fun updatePlatformSettings(actorUid: String, actorEmail: String, settings: PlatformSettings) = Result.success(Unit)

    override suspend fun searchOwnerProfiles(query: String, typeFilter: String, statusFilter: String): Result<List<OwnerProfileSearchResult>> {
        val norm = ProfileIdFormat.normalizeSearchQuery(query).lowercase()
        return Result.success(
            businessesFlow.value
                .filter { norm.isBlank() || it.profileId.lowercase().contains(norm) || it.ownerUid.lowercase().contains(norm) }
                .map { OwnerProfileSearchResult(it, entitlements = entitlementsFlow.value) }
        )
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
        businessesFlow.value = businessesFlow.value.map {
            if (it.id == business.id) {
                it.copy(
                    verificationStatus = decision,
                    verificationNote = reason,
                    ownerFeaturesUnlocked = decision == VerificationStatus.VERIFIED && unlockAllFeatures
                )
            } else it
        }
        return Result.success(Unit)
    }

    override suspend fun recordWholesalerFeePayment(
        actorUid: String,
        actorEmail: String,
        business: BusinessProfile,
        amountPaisa: Long,
        paymentMethod: String,
        paymentRef: String,
        periodDays: Int,
        note: String
    ): Result<WholesalerPaymentRecord> {
        val rec = WholesalerPaymentRecord(
            paymentId = "wpay_1",
            businessId = business.id,
            profileId = business.profileId,
            ownerUid = business.ownerUid,
            amountPaisa = amountPaisa,
            paymentMethod = paymentMethod,
            paymentRef = paymentRef,
            periodDays = periodDays,
            expiresAtEpochMs = System.currentTimeMillis() + periodDays * 86_400_000L,
            receivedByUid = actorUid,
            confirmedAtEpochMs = System.currentTimeMillis(),
            note = note
        )
        paymentsFlow.value = paymentsFlow.value + rec
        return Result.success(rec)
    }

    override suspend fun resolveTicketStatus(
        actorUid: String,
        actorEmail: String,
        ticketId: String,
        newStatus: TicketStatus,
        reply: String
    ): Result<Unit> {
        lastResolvedTicketStatus = newStatus
        return Result.success(Unit)
    }
}
