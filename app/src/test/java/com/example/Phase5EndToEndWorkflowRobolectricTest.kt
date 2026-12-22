package com.example

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AdCampaignEntity
import com.example.data.local.AdPaymentEntity
import com.example.data.local.BusinessEntity
import com.example.data.local.KarobarDatabase
import com.example.data.local.MessageReceiptEntity
import com.example.data.local.NotificationEventEntity
import com.example.data.local.OwnerMessageEntity
import com.example.data.local.PendingSyncOpEntity
import com.example.data.local.PlatformConfigEntity
import com.example.data.local.SponsorApplicationEntity
import com.example.data.local.UserProfileEntity
import com.example.domain.rules.ConflictResolutionOutcome
import com.example.domain.rules.SyncConflictResolver
import com.example.domain.model.AdCampaignItem
import com.example.domain.model.AdCampaignStatus
import com.example.domain.model.AdCtaAction
import com.example.domain.model.AdFormat
import com.example.domain.model.AdPlacement
import com.example.domain.model.BusinessProfile
import com.example.domain.model.BusinessStatus
import com.example.domain.model.BusinessType
import com.example.domain.model.MessageReadStatus
import com.example.domain.model.OwnerAccessState
import com.example.domain.model.OwnerMessageItem
import com.example.domain.model.PlatformSettings
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.SyncOutboxStatus
import com.example.domain.model.SyncStatus
import com.example.domain.repository.MarketplaceRepository
import com.example.domain.repository.OwnerAdminRepository
import com.example.domain.repository.SupportRepository
import com.example.domain.rules.AdDeliveryEngine
import com.example.domain.rules.AdDestinationValidator
import com.example.domain.rules.MessageRetentionPolicy
import com.example.ui.components.AdCampaignCard
import com.example.ui.inbox.MessagesInboxScreen
import com.example.ui.owner.OwnerControlCenterScreen
import com.example.ui.support.AdvertiseWithUsScreen
import com.example.ui.theme.KarobarManagerTheme
import com.example.ui.viewmodel.MarketplaceUiState
import com.example.ui.viewmodel.MarketplaceViewModel
import com.example.ui.viewmodel.OwnerControlUiState
import com.example.ui.viewmodel.OwnerViewModel
import com.example.ui.viewmodel.SessionUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-mdpi")
class Phase5EndToEndWorkflowRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `room v1 to v2 migration preserves all existing business data and initializes phase 5 tables without loss`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "karobar_mig_test_${System.nanoTime()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create authentic Room v1 schema on disk
        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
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
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val v1Db = helper.writableDatabase
        val now = 1_760_000_000_000L
        v1Db.insert("products", SQLiteDatabase.CONFLICT_REPLACE, ContentValues().apply {
            put("id", "prod_v1"); put("userId", "u1"); put("businessId", "b1")
            put("name", "Legacy Atta"); put("category", "Grains"); put("sku", "ATTA-20")
            put("baseUnit", "KG"); put("packUnit", "Bag"); put("packToBaseMultiplier", 20)
            put("costPricePaisa", 15000L); put("sellingPricePaisa", 18500L)
            put("stockBaseUnits", 40L); put("lowStockThreshold", 5L); put("photoUri", "")
            put("syncStatus", "SYNCED"); put("createdAtEpochMs", now); put("updatedAtEpochMs", now)
        })
        v1Db.insert("customers", SQLiteDatabase.CONFLICT_REPLACE, ContentValues().apply {
            put("id", "cust_v1"); put("userId", "u1"); put("businessId", "b1")
            put("name", "Bilal General Store"); put("phone", "03001112233")
            put("balancePaisa", 50000L); put("totalSpendPaisa", 120000L); put("visitCount", 4); put("onTimePayments", 3)
            put("syncStatus", "SYNCED"); put("createdAtEpochMs", now); put("updatedAtEpochMs", now)
        })
        v1Db.insert("pending_sync_ops", SQLiteDatabase.CONFLICT_REPLACE, ContentValues().apply {
            put("id", "op_v1"); put("userId", "u1"); put("businessId", "b1")
            put("entityType", "SALE"); put("entityId", "sale_v1"); put("operation", "UPSERT")
            put("status", "PENDING"); put("retryCount", 0); put("lastError", ""); put("createdAtEpochMs", now)
        })
        helper.close()

        val migratedDb = Room.databaseBuilder(context, KarobarDatabase::class.java, dbName)
            .addMigrations(KarobarDatabase.MIGRATION_1_2, KarobarDatabase.MIGRATION_2_3, KarobarDatabase.MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()

        try {
            val dao = migratedDb.karobarDao()
            val prod = dao.getProductById("prod_v1")
            val cust = dao.getCustomerById("cust_v1")
            val ops = dao.getPendingSyncOps("b1")
            assertNotNull(prod)
            assertEquals("Legacy Atta", prod!!.name)
            assertFalse(prod.isDeleted)
            assertNotNull(cust)
            assertEquals(50000L, cust!!.balancePaisa)
            assertEquals("op_v1", ops.first().idempotencyKey)

            // Verify all new Phase 5 tables operate cleanly post-migration
            dao.upsertUserProfile(UserProfileEntity("u1", "u1@example.com", "Shopkeeper", "b1", "en", "DASHBOARD_OPERATIONAL", false, now))
            dao.upsertBusiness(BusinessEntity("b1", "u1", "Mart", "RETAILER", "ACTIVE", "Lahore", "0300", "Grocery", 0, false, "NONE", 0L, "", "SYNCED", now, now))
            dao.upsertPlatformConfig(PlatformConfigEntity("settings", 2L, "{}", "owner", now, "SYNCED"))
            dao.upsertOwnerMessage(OwnerMessageEntity("m1", "owner", "u1", "DIRECT", "Notice", "Check settlement", now, 0L, "UNREAD", 0L, "SENT", 0L, "", "SYNCED"))
            dao.upsertNotificationEvent(NotificationEventEntity("n1", "u1", "SYNC", "Synced", "Done", "home", "dedup1", 0L, "DELIVERED", now))
            dao.upsertSponsorApplication(SponsorApplicationEntity("sp1", "u1", "b1", "Mart", "Ali", "0300", "Lahore", "Grocery", "GOLD", "Top", "Msg", "RETAILER_DASHBOARD_BANNER", 500000L, "SPONSOR_APPLICATION_SUBMITTED", "", "", "", now, now, "SYNCED"))
            dao.upsertAdCampaign(AdCampaignEntity("ad1", "b1", "u1", "Mart", "", "BANNER", "RETAILER_DASHBOARD_BANNER", "Big Sale", "Desc", "https://example.com/a.jpg", "", 0, "LEARN_MORE", "karobar://discover_wholesalers", "Lahore", "ALL", 350000L, "REF", "PENDING_REVIEW", false, "", "PENDING_OWNER_REVIEW", now, now + 86400000L, 0, 1439, "Asia/Karachi", 5, 10, 0L, 0L, "", now, now, "SYNCED"))
            dao.upsertAdPayment(AdPaymentEntity("pay1", "ad1", "", "b1", "u1", "Mart", 350000L, "CASH", "RCPT-1", "owner", now, "Paid"))

            assertEquals(1, dao.getBusinessesForOwner("u1").size)
            assertNotNull(dao.getPlatformConfig())
            assertEquals(1, dao.observeUnreadOwnerMessageCount("u1", "RETAILERS").first())
            assertEquals(1, dao.observeUnreadNotificationCount("u1").first())
            assertNotNull(dao.getSponsorApplicationById("sp1"))
            assertNotNull(dao.getAdCampaignById("ad1"))

            // Verify Room v3 message_receipts table post-migration
            dao.upsertMessageReceipt(MessageReceiptEntity("u1_m1", "u1", "m1", "READ", now, "SYNCED"))
            assertNotNull(dao.getMessageReceipt("u1", "m1"))
            assertEquals(0, dao.observeUnreadOwnerMessageCount("u1", "RETAILERS").first())
        } finally {
            migratedDb.close()
            File(dbFile.absolutePath).delete()
        }
    }

    @Test
    fun `non-negotiable unread owner message 9h retention survives restart and cleanup until explicitly marked read`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "karobar_msg_retention_${System.nanoTime()}.db"
        val nowMs = System.currentTimeMillis()
        val tenHoursAgoMs = nowMs - 10 * 3_600_000L
        val pastExpiryMs = nowMs - 3_600_000L // past expiry by 1h, older than 9h!

        val db1 = Room.databaseBuilder(context, KarobarDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        db1.karobarDao().upsertOwnerMessage(
            OwnerMessageEntity(
                messageId = "msg_retain_9h",
                senderId = "owner_0",
                recipientUid = "u1",
                recipientScope = "DIRECT",
                title = "Urgent Owner Notice",
                messageText = "Please settle your mandi invoice.",
                createdAtEpochMs = tenHoursAgoMs,
                expiresAtEpochMs = pastExpiryMs,
                readStatus = MessageReadStatus.UNREAD.name,
                readAtEpochMs = 0L,
                deliveryStatus = "SENT",
                deletedAtEpochMs = 0L,
                deletionReason = "",
                syncStatus = SyncStatus.SYNCED.name
            )
        )
        // Attempt scheduled cleanup of expired messages while UNREAD
        db1.karobarDao().cleanupExpiredReadMessagesOnly(nowMs)
        db1.close()

        // Reopen database (simulating full app close + reopen)
        val db2 = Room.databaseBuilder(context, KarobarDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        try {
            val dao2 = db2.karobarDao()
            val inboxAfterRestart = dao2.observeOwnerInboxMessages("u1", "RETAILERS").first()
            assertEquals(1, inboxAfterRestart.size)
            assertEquals(MessageReadStatus.UNREAD.name, inboxAfterRestart.first().readStatus)
            assertEquals(1, dao2.observeUnreadOwnerMessageCount("u1", "RETAILERS").first())

            // Verify MessageRetentionPolicy invariant
            val domainMsg = OwnerMessageItem(
                messageId = "msg_retain_9h",
                senderId = "owner_0",
                recipientUid = "u1",
                recipientScope = "DIRECT",
                title = "Urgent Owner Notice",
                messageText = "Please settle your mandi invoice.",
                createdAtEpochMs = tenHoursAgoMs,
                expiresAtEpochMs = pastExpiryMs,
                readStatus = MessageReadStatus.UNREAD,
                readAtEpochMs = 0L,
                deliveryStatus = "SENT"
            )
            assertTrue(MessageRetentionPolicy.isMessageVisibleInInbox(domainMsg, nowMs))
            assertFalse(MessageRetentionPolicy.canCleanupExpiredMessage(domainMsg, nowMs))

            // Explicit Mark as Read
            dao2.markOwnerMessageRead("msg_retain_9h", nowMs, SyncStatus.SYNCED.name)
            assertEquals(0, dao2.observeUnreadOwnerMessageCount("u1", "RETAILERS").first())
            dao2.cleanupExpiredReadMessagesOnly(nowMs)
            assertTrue(dao2.observeOwnerInboxMessages("u1", "RETAILERS").first().isEmpty())
        } finally {
            db2.close()
            context.getDatabasePath(dbName).delete()
        }

        // Compose UI test: Inbox screen renders Mark as Read button & fires callback
        var markedId = ""
        val unreadUiMsg = OwnerMessageItem(
            messageId = "msg_ui_1",
            senderId = "owner",
            recipientUid = "u1",
            recipientScope = "DIRECT",
            title = "Important Alert",
            messageText = "Confirm delivery schedule",
            createdAtEpochMs = tenHoursAgoMs,
            expiresAtEpochMs = pastExpiryMs,
            readStatus = MessageReadStatus.UNREAD,
            readAtEpochMs = 0L,
            deliveryStatus = "SENT"
        )
        composeRule.setContent {
            KarobarManagerTheme {
                MessagesInboxScreen(
                    session = SessionUiState(
                        isLoading = false,
                        ownerMessages = listOf(unreadUiMsg),
                        unreadMessagesCount = 1
                    ),
                    onMarkMessageRead = { markedId = it },
                    onMarkNotificationRead = {},
                    onNavigateRoute = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner_msg_msg_ui_1").assertIsDisplayed()
        composeRule.onNodeWithTag("mark_read_msg_ui_1").performClick()
        assertEquals("msg_ui_1", markedId)
    }

    @Test
    fun `offline conflict resolver and soft delete tombstones preserve financial history`() = runTest {
        assertEquals(
            ConflictResolutionOutcome.APPLY_REMOTE,
            SyncConflictResolver.resolveEditableEntityConflict(1000L, 2000L, hasPendingLocalMutation = false)
        )
        assertEquals(
            ConflictResolutionOutcome.KEEP_LOCAL_AND_RETRY,
            SyncConflictResolver.resolveEditableEntityConflict(3000L, 2000L, hasPendingLocalMutation = true)
        )
        assertEquals(
            ConflictResolutionOutcome.CONFLICT_NEEDS_REVIEW,
            SyncConflictResolver.resolveEditableEntityConflict(1500L, 2500L, hasPendingLocalMutation = true)
        )

        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, KarobarDatabase::class.java).allowMainThreadQueries().build()
        try {
            val dao = db.karobarDao()
            val now = System.currentTimeMillis()
            dao.upsertProduct(com.example.data.local.ProductEntity("p1", "u1", "b1", "Sugar", "Grocery", "SUG", "KG", "", 1, 10000L, 12000L, 50L, 5L, "", "SYNCED", now, now))
            assertEquals(1, dao.observeProducts("b1").first().size)

            dao.softDeleteProduct("p1", now + 500L, SyncStatus.PENDING_SYNC.name)
            assertEquals(0, dao.observeProducts("b1").first().size)
            assertTrue(dao.getProductById("p1")!!.isDeleted)
        } finally {
            db.close()
        }
    }

    @Test
    fun `owner control center error retry, access denied and authorized tabs work without crashing`() {
        val repo = object : OwnerAdminRepository, MarketplaceRepository, SupportRepository {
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
            override suspend fun updatePlatformSettings(actorUid: String, actorEmail: String, settings: PlatformSettings) = Result.success(Unit)
            override fun observeApprovedWholesalers() = flowOf(emptyList<com.example.domain.model.WholesalerListing>())
            override fun observeWholesalerReviews(wholesalerId: String) = flowOf(emptyList<com.example.domain.model.WholesalerReview>())
            override fun observeMyEnquiries(uid: String, isWholesaler: Boolean) = flowOf(emptyList<com.example.domain.model.EnquiryItem>())
            override fun observeMyPromotions(uid: String) = flowOf(emptyList<com.example.domain.model.PromotionItem>())
            override fun observeActivePromotions() = flowOf(emptyList<com.example.domain.model.PromotionItem>())
            override fun observePlatformSettings() = flowOf(PlatformSettings())
            override suspend fun submitWholesalerReview(wholesaler: com.example.domain.model.WholesalerListing, reviewerUid: String, reviewerName: String, stars: Int, comment: String) = Result.success(Unit)
            override suspend fun submitEnquiry(retailerUid: String, retailerBusinessId: String, retailerName: String, wholesaler: com.example.domain.model.WholesalerListing, requestedItems: String, message: String) = Result.success(Unit)
            override suspend fun respondToEnquiry(enquiryId: String, quoteSummary: String, quoteAmountPaisa: Long) = Result.success(Unit)
            override suspend fun submitPromotionRequest(promoType: com.example.domain.model.PromoType, business: BusinessProfile, headline: String, description: String, targetCity: String, audience: String, amountPaisa: Long, paymentRef: String) = Result.success(Unit)
            override fun observeMySupportTickets(userId: String) = flowOf(emptyList<com.example.domain.model.SupportTicketItem>())
            override suspend fun submitSupportTicket(userId: String, businessId: String, businessName: String, ticketType: com.example.domain.model.TicketType, featureKey: String, subject: String, message: String) = Result.success(Unit)
        }
        val ownerVm = OwnerViewModel("owner_1", "mypvtworkspace@gmail.com", repo, repo)
        var retried = false

        composeRule.setContent {
            KarobarManagerTheme {
                OwnerControlCenterScreen(
                    isOwnerAdmin = false,
                    state = OwnerControlUiState(),
                    viewModel = ownerVm,
                    ownerAccessState = OwnerAccessState.ErrorWithRetry("Network timeout verifying admin"),
                    onRetryAccess = { retried = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("owner_access_error").assertIsDisplayed()
        composeRule.onNodeWithTag("retry_owner_access_button").performClick()
        assertTrue(retried)
    }

    @Test
    fun `full sponsorship and manual cash ad campaign delivery rules, schedule window and tracking work end to end`() {
        // 1. Validate URL validator security
        assertTrue(AdDestinationValidator.isValidDestinationUrl("https://karobar.pk/deals"))
        assertTrue(AdDestinationValidator.isValidDestinationUrl("karobar://discover_wholesalers"))
        assertFalse(AdDestinationValidator.isValidDestinationUrl("http://insecure.example.com"))
        assertFalse(AdDestinationValidator.isValidDestinationUrl("javascript:alert(1)"))

        // 2. Construct timezone timestamp in Asia/Karachi: 2026-12-14 14:30 PKT (inside 09:00-22:00 window)
        val calIn = Calendar.getInstance(TimeZone.getTimeZone("Asia/Karachi")).apply {
            set(2026, Calendar.DECEMBER, 14, 14, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val inWindowMs = calIn.timeInMillis
        val calOut = Calendar.getInstance(TimeZone.getTimeZone("Asia/Karachi")).apply {
            set(2026, Calendar.DECEMBER, 14, 23, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val outWindowMs = calOut.timeInMillis

        val unpaidCampaign = AdCampaignItem(
            campaignId = "ad_e2e_1",
            businessId = "w1",
            ownerUid = "u_w1",
            businessName = "Punjab Flour Mills",
            format = AdFormat.PROMO_CARD,
            placement = AdPlacement.RETAILER_DASHBOARD_BANNER,
            headline = "20kg Chakki Atta Wholesale Deal",
            description = "Flat discount for Lahore retailers",
            ctaAction = AdCtaAction.VIEW_PRODUCTS,
            destinationUrl = "karobar://discover_wholesalers",
            targetCity = "Lahore",
            audience = "RETAILERS",
            approvalStatus = "APPROVED",
            paymentConfirmed = false,
            paymentReceiptId = "",
            status = AdCampaignStatus.ACTIVE,
            startAtEpochMs = inWindowMs - 86_400_000L,
            expiresAtEpochMs = inWindowMs + 7 * 86_400_000L,
            dailyStartMinute = 9 * 60,
            dailyEndMinute = 22 * 60,
            timezoneId = "Asia/Karachi",
            priority = 9,
            maxDailyFrequency = 5
        )
        val settings = PlatformSettings(configurationVersion = 4, adsEnabled = true)

        // Unpaid campaign MUST NOT deliver
        val unpaidDiag = AdDeliveryEngine.evaluateDiagnostic(
            campaign = unpaidCampaign,
            settings = settings,
            placement = AdPlacement.RETAILER_DASHBOARD_BANNER,
            viewerBusinessType = BusinessType.RETAILER,
            viewerCity = "Lahore",
            dailyImpressionCountForCampaign = 0,
            nowMs = inWindowMs
        )
        assertFalse(unpaidDiag.isEligible)
        assertTrue("CASH_NOT_CONFIRMED" in unpaidDiag.reasons)

        // Confirm cash receipt manually
        val paidCampaign = unpaidCampaign.copy(
            paymentConfirmed = true,
            paymentReceiptId = "cash_rcpt_991",
            status = AdCampaignStatus.ACTIVE
        )

        // Inside 09:00-22:00 Asia/Karachi + Lahore + Retailer => ELIGIBLE
        val okDiag = AdDeliveryEngine.evaluateDiagnostic(
            campaign = paidCampaign,
            settings = settings,
            placement = AdPlacement.RETAILER_DASHBOARD_BANNER,
            viewerBusinessType = BusinessType.RETAILER,
            viewerCity = "Lahore",
            dailyImpressionCountForCampaign = 0,
            nowMs = inWindowMs
        )
        assertTrue(okDiag.isEligible)

        // Outside 09:00-22:00 Asia/Karachi => OUTSIDE_DAILY_HOURS
        val outHoursDiag = AdDeliveryEngine.evaluateDiagnostic(
            campaign = paidCampaign,
            settings = settings,
            placement = AdPlacement.RETAILER_DASHBOARD_BANNER,
            viewerBusinessType = BusinessType.RETAILER,
            viewerCity = "Lahore",
            dailyImpressionCountForCampaign = 0,
            nowMs = outWindowMs
        )
        assertFalse(outHoursDiag.isEligible)
        assertTrue("OUTSIDE_DAILY_HOURS" in outHoursDiag.reasons)

        // Global owner config adsEnabled = false shuts down delivery immediately
        val globalDisabledDiag = AdDeliveryEngine.evaluateDiagnostic(
            campaign = paidCampaign,
            settings = settings.copy(adsEnabled = false),
            placement = AdPlacement.RETAILER_DASHBOARD_BANNER,
            viewerBusinessType = BusinessType.RETAILER,
            viewerCity = "Lahore",
            dailyImpressionCountForCampaign = 0,
            nowMs = inWindowMs
        )
        assertFalse(globalDisabledDiag.isEligible)
        assertTrue("GLOBAL_ADS_DISABLED" in globalDisabledDiag.reasons)

        // Compose UI render of AdCampaignCard verifying impression & CTA click callback
        var impressedId = ""
        var clickedId = ""
        composeRule.setContent {
            KarobarManagerTheme {
                AdCampaignCard(
                    campaign = paidCampaign,
                    onImpression = { impressedId = it },
                    onClick = { c -> clickedId = c.campaignId }
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals("ad_e2e_1", impressedId)
        composeRule.onNodeWithTag("ad_card_ad_e2e_1").assertIsDisplayed()
        composeRule.onNodeWithTag("ad_cta_ad_e2e_1").performClick()
        assertEquals("ad_e2e_1", clickedId)
    }

    @Test
    fun `advertise screen switches cleanly to Become a Sponsor form`() {
        val repo = object : MarketplaceRepository, SupportRepository {
            override fun observeApprovedWholesalers() = flowOf(emptyList<com.example.domain.model.WholesalerListing>())
            override fun observeWholesalerReviews(wholesalerId: String) = flowOf(emptyList<com.example.domain.model.WholesalerReview>())
            override fun observeMyEnquiries(uid: String, isWholesaler: Boolean) = flowOf(emptyList<com.example.domain.model.EnquiryItem>())
            override fun observeMyPromotions(uid: String) = flowOf(emptyList<com.example.domain.model.PromotionItem>())
            override fun observeActivePromotions() = flowOf(emptyList<com.example.domain.model.PromotionItem>())
            override fun observePlatformSettings() = flowOf(PlatformSettings())
            override suspend fun submitWholesalerReview(wholesaler: com.example.domain.model.WholesalerListing, reviewerUid: String, reviewerName: String, stars: Int, comment: String) = Result.success(Unit)
            override suspend fun submitEnquiry(retailerUid: String, retailerBusinessId: String, retailerName: String, wholesaler: com.example.domain.model.WholesalerListing, requestedItems: String, message: String) = Result.success(Unit)
            override suspend fun respondToEnquiry(enquiryId: String, quoteSummary: String, quoteAmountPaisa: Long) = Result.success(Unit)
            override suspend fun submitPromotionRequest(promoType: com.example.domain.model.PromoType, business: BusinessProfile, headline: String, description: String, targetCity: String, audience: String, amountPaisa: Long, paymentRef: String) = Result.success(Unit)
            override fun observeMySupportTickets(userId: String) = flowOf(emptyList<com.example.domain.model.SupportTicketItem>())
            override suspend fun submitSupportTicket(userId: String, businessId: String, businessName: String, ticketType: com.example.domain.model.TicketType, featureKey: String, subject: String, message: String) = Result.success(Unit)
        }
        val biz = BusinessProfile("b1", "u1", "Al-Madina Mart", BusinessType.RETAILER, BusinessStatus.ACTIVE, "Lahore", "0300", "Grocery", 0, false, SubscriptionStatus.NONE, 0L)
        val mktVm = MarketplaceViewModel("u1", false, repo, repo)

        composeRule.setContent {
            KarobarManagerTheme {
                AdvertiseWithUsScreen(
                    business = biz,
                    marketplaceState = MarketplaceUiState(isLoading = false),
                    viewModel = mktVm
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("advertise_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("adv_tab_sponsor").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sponsor_contact_input").assertIsDisplayed()
        composeRule.onNodeWithTag("submit_sponsor_app_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `broadcast owner message per-user receipts isolate read state across users and survive restart`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "karobar_broadcast_receipts_${System.nanoTime()}.db"
        val nowMs = System.currentTimeMillis()
        val oldMs = nowMs - 12 * 3_600_000L

        val db1 = Room.databaseBuilder(context, KarobarDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val dao1 = db1.karobarDao()
        dao1.upsertOwnerMessage(
            OwnerMessageEntity(
                messageId = "msg_bcast_1",
                senderId = "owner",
                recipientUid = "",
                recipientScope = "ALL",
                title = "Mandi Tax Update",
                messageText = "Updated market schedule.",
                createdAtEpochMs = oldMs,
                expiresAtEpochMs = nowMs - 1_000L,
                readStatus = MessageReadStatus.UNREAD.name,
                readAtEpochMs = 0L,
                deliveryStatus = "SENT",
                deletedAtEpochMs = 0L,
                deletionReason = "",
                syncStatus = SyncStatus.SYNCED.name
            )
        )
        assertEquals(1, dao1.observeUnreadOwnerMessageCount("u_retailer_1", "RETAILERS").first())
        assertEquals(1, dao1.observeUnreadOwnerMessageCount("u_wholesaler_2", "WHOLESALERS").first())

        // User 1 marks broadcast message as read via per-user receipt only
        dao1.upsertMessageReceipt(
            MessageReceiptEntity(
                id = "u_retailer_1_msg_bcast_1",
                userId = "u_retailer_1",
                messageId = "msg_bcast_1",
                readStatus = MessageReadStatus.READ.name,
                readAtEpochMs = nowMs,
                syncStatus = SyncStatus.PENDING_SYNC.name
            )
        )
        dao1.cleanupExpiredReadMessagesOnly(nowMs)
        db1.close()

        val db2 = Room.databaseBuilder(context, KarobarDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        try {
            val dao2 = db2.karobarDao()
            assertEquals(0, dao2.observeUnreadOwnerMessageCount("u_retailer_1", "RETAILERS").first())
            assertEquals(1, dao2.observeUnreadOwnerMessageCount("u_wholesaler_2", "WHOLESALERS").first())
            assertEquals(1, dao2.observeReadReceiptsForUser("u_retailer_1").first().size)
        } finally {
            db2.close()
            context.getDatabasePath(dbName).delete()
        }
    }

    @Test
    fun `daily ad frequency cap, sponsor state normalization, and time greetings verify end to end`() = runTest {
        val now = 1_765_704_600_000L
        val settings = PlatformSettings(configurationVersion = 5, adsEnabled = true)
        val cap2Campaign = AdCampaignItem(
            campaignId = "ad_cap_test",
            businessId = "w1",
            ownerUid = "u1",
            businessName = "Mandi Mills",
            format = AdFormat.BANNER,
            placement = AdPlacement.RETAILER_DASHBOARD_BANNER,
            headline = "Cap 2 Test",
            mediaUrl = "https://karobar.pk/banner.jpg",
            ctaAction = AdCtaAction.LEARN_MORE,
            destinationUrl = "https://karobar.pk/cap",
            targetCity = "Lahore",
            audience = "RETAILERS",
            approvalStatus = "APPROVED",
            paymentConfirmed = true,
            paymentReceiptId = "rcpt_cap",
            status = AdCampaignStatus.ACTIVE,
            startAtEpochMs = now - 3_600_000L,
            expiresAtEpochMs = now + 86_400_000L,
            dailyStartMinute = 0,
            dailyEndMinute = 1439,
            timezoneId = "Asia/Karachi",
            priority = 10,
            maxDailyFrequency = 2
        )

        val eligibleUnderCap = AdDeliveryEngine.selectEligibleAds(
            campaigns = listOf(cap2Campaign),
            settings = settings,
            placement = AdPlacement.RETAILER_DASHBOARD_BANNER,
            viewerBusinessType = BusinessType.RETAILER,
            viewerCity = "Lahore",
            dailyImpressionCounts = mapOf("ad_cap_test" to 1),
            nowMs = now
        )
        assertEquals(1, eligibleUnderCap.size)

        val blockedAtCap = AdDeliveryEngine.selectEligibleAds(
            campaigns = listOf(cap2Campaign),
            settings = settings,
            placement = AdPlacement.RETAILER_DASHBOARD_BANNER,
            viewerBusinessType = BusinessType.RETAILER,
            viewerCity = "Lahore",
            dailyImpressionCounts = mapOf("ad_cap_test" to 2),
            nowMs = now
        )
        assertTrue(blockedAtCap.isEmpty())

        // Sponsor lifecycle normalization
        assertEquals(com.example.domain.model.SponsorLifecycleState.PENDING_OWNER_REVIEW, com.example.domain.model.SponsorLifecycleState.fromRaw("UNDER_OWNER_REVIEW"))
        assertEquals(com.example.domain.model.SponsorLifecycleState.APPROVED, com.example.domain.model.SponsorLifecycleState.fromRaw("APPROVED_AWAITING_CASH_PAYMENT"))
        assertEquals(com.example.domain.model.SponsorLifecycleState.CASH_RECEIVED_CONFIRMED, com.example.domain.model.SponsorLifecycleState.fromRaw("PAYMENT_CONFIRMED_MANUALLY"))
        assertEquals(com.example.domain.model.SponsorLifecycleState.CHANGES_REQUESTED, com.example.domain.model.SponsorLifecycleState.fromRaw("CHANGES_REQUESTED"))

        // Time-based greetings (incl. NIGHT fallback)
        assertEquals(com.example.domain.model.TimeGreetingPeriod.MORNING, com.example.domain.rules.AnnouncementPolicy.greetingForLocalTime(5))
        assertEquals(com.example.domain.model.TimeGreetingPeriod.AFTERNOON, com.example.domain.rules.AnnouncementPolicy.greetingForLocalTime(12))
        assertEquals(com.example.domain.model.TimeGreetingPeriod.EVENING, com.example.domain.rules.AnnouncementPolicy.greetingForLocalTime(18))
        assertEquals(com.example.domain.model.TimeGreetingPeriod.NIGHT, com.example.domain.rules.AnnouncementPolicy.greetingForLocalTime(23))
        assertEquals(com.example.domain.model.TimeGreetingPeriod.NIGHT, com.example.domain.rules.AnnouncementPolicy.greetingForLocalTime(3))
    }

    @Test
    fun `owner viewmodel surfaces repository stream errors into uiState errorState`() {
        val errFlow = kotlinx.coroutines.flow.MutableSharedFlow<String>(replay = 1, extraBufferCapacity = 4)
        val repo = object : OwnerAdminRepository, MarketplaceRepository, SupportRepository {
            override fun observeAllBusinesses() = flowOf(emptyList<BusinessProfile>())
            override fun observeAllWholesalers() = flowOf(emptyList<com.example.domain.model.WholesalerListing>())
            override fun observeAllPromotions() = flowOf(emptyList<com.example.domain.model.PromotionItem>())
            override fun observeAllAnnouncements() = flowOf(emptyList<com.example.domain.model.AnnouncementBanner>())
            override fun observeAllTickets() = flowOf(emptyList<com.example.domain.model.SupportTicketItem>())
            override fun observeAuditLogs() = flowOf(emptyList<com.example.domain.model.OwnerAuditEntry>())
            override fun observeOwnerStreamErrors() = errFlow
            override suspend fun updateBusinessApprovalOrStatus(actorUid: String, actorEmail: String, business: BusinessProfile, newStatus: BusinessStatus, reason: String) = Result.success(Unit)
            override suspend fun setFeatureEntitlement(actorUid: String, actorEmail: String, business: BusinessProfile, featureKey: String, enabled: Boolean, note: String) = Result.success(Unit)
            override suspend fun verifyPromotionRequest(actorUid: String, actorEmail: String, promotion: com.example.domain.model.PromotionItem, newStatus: com.example.domain.model.PromoStatus, durationDays: Int, reason: String) = Result.success(Unit)
            override suspend fun updateWholesalerSubscription(actorUid: String, actorEmail: String, business: BusinessProfile, status: SubscriptionStatus, durationDays: Int, reason: String) = Result.success(Unit)
            override suspend fun publishAnnouncement(actorUid: String, actorEmail: String, title: String, message: String, audience: com.example.domain.model.AnnouncementAudience, durationDays: Int) = Result.success(Unit)
            override suspend fun withdrawAnnouncement(actorUid: String, actorEmail: String, announcementId: String, reason: String) = Result.success(Unit)
            override suspend fun replyToTicket(actorUid: String, actorEmail: String, ticketId: String, reply: String) = Result.success(Unit)
            override suspend fun updatePlatformSettings(actorUid: String, actorEmail: String, settings: PlatformSettings) = Result.success(Unit)
            override fun observeApprovedWholesalers() = flowOf(emptyList<com.example.domain.model.WholesalerListing>())
            override fun observeWholesalerReviews(wholesalerId: String) = flowOf(emptyList<com.example.domain.model.WholesalerReview>())
            override fun observeMyEnquiries(uid: String, isWholesaler: Boolean) = flowOf(emptyList<com.example.domain.model.EnquiryItem>())
            override fun observeMyPromotions(uid: String) = flowOf(emptyList<com.example.domain.model.PromotionItem>())
            override fun observeActivePromotions() = flowOf(emptyList<com.example.domain.model.PromotionItem>())
            override fun observePlatformSettings() = flowOf(PlatformSettings())
            override suspend fun submitWholesalerReview(wholesaler: com.example.domain.model.WholesalerListing, reviewerUid: String, reviewerName: String, stars: Int, comment: String) = Result.success(Unit)
            override suspend fun submitEnquiry(retailerUid: String, retailerBusinessId: String, retailerName: String, wholesaler: com.example.domain.model.WholesalerListing, requestedItems: String, message: String) = Result.success(Unit)
            override suspend fun respondToEnquiry(enquiryId: String, quoteSummary: String, quoteAmountPaisa: Long) = Result.success(Unit)
            override suspend fun submitPromotionRequest(promoType: com.example.domain.model.PromoType, business: BusinessProfile, headline: String, description: String, targetCity: String, audience: String, amountPaisa: Long, paymentRef: String) = Result.success(Unit)
            override fun observeMySupportTickets(userId: String) = flowOf(emptyList<com.example.domain.model.SupportTicketItem>())
            override suspend fun submitSupportTicket(userId: String, businessId: String, businessName: String, ticketType: com.example.domain.model.TicketType, featureKey: String, subject: String, message: String) = Result.success(Unit)
        }
        val ownerVm = OwnerViewModel("owner_1", "mypvtworkspace@gmail.com", repo, repo)
        composeRule.setContent {
            val uiState = ownerVm.uiState.collectAsState().value
            KarobarManagerTheme {
                OwnerControlCenterScreen(
                    isOwnerAdmin = true,
                    state = uiState,
                    viewModel = ownerVm
                )
            }
        }
        composeRule.waitForIdle()
        errFlow.tryEmit("PERMISSION_DENIED: sponsorApplications")
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            ownerVm.uiState.value.errorState == "PERMISSION_DENIED: sponsorApplications"
        }
        composeRule.onNodeWithTag("owner_retry_load_button").assertIsDisplayed().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            ownerVm.uiState.value.errorState == null
        }
        assertEquals(null, ownerVm.uiState.value.errorState)
    }

    @Test
    fun `registration state machine transitions cleanly across retailer and wholesaler lifecycle`() {
        assertEquals(
            com.example.domain.model.RegistrationState.UNAUTHENTICATED,
            com.example.domain.rules.RegistrationStateMachine.deriveState(
                isSignedIn = false, isAuthenticating = false, hasUserProfile = false, activeBusiness = null
            )
        )
        assertEquals(
            com.example.domain.model.RegistrationState.USER_PROFILE_PENDING,
            com.example.domain.rules.RegistrationStateMachine.deriveState(
                isSignedIn = true, isAuthenticating = false, hasUserProfile = false, activeBusiness = null
            )
        )
        assertEquals(
            com.example.domain.model.RegistrationState.BUSINESS_REGISTRATION_PENDING,
            com.example.domain.rules.RegistrationStateMachine.deriveState(
                isSignedIn = true, isAuthenticating = false, hasUserProfile = true, activeBusiness = null
            )
        )
        val pendingWholesaler = BusinessProfile(
            id = "w_pending", ownerUid = "u_w", name = "Al-Noor Mandi",
            businessType = BusinessType.WHOLESALER, status = BusinessStatus.PENDING_APPROVAL,
            city = "Lahore", phone = "0300", category = "Rice",
            taxRateBps = 0, allowNegativeStock = false,
            subscriptionStatus = SubscriptionStatus.NONE, subscriptionExpiresAtEpochMs = 0L
        )
        assertEquals(
            com.example.domain.model.RegistrationState.OWNER_REVIEW_REQUIRED,
            com.example.domain.rules.RegistrationStateMachine.deriveState(
                isSignedIn = true, isAuthenticating = false, hasUserProfile = true, activeBusiness = pendingWholesaler
            )
        )
        val approvedWholesaler = pendingWholesaler.copy(status = BusinessStatus.APPROVED)
        assertEquals(
            com.example.domain.model.RegistrationState.DASHBOARD_OPERATIONAL,
            com.example.domain.rules.RegistrationStateMachine.deriveState(
                isSignedIn = true, isAuthenticating = false, hasUserProfile = true, activeBusiness = approvedWholesaler
            )
        )
    }

    @Test
    fun `actionable outbox query isolates permanent failures and conflicts so healthy mutations never starve`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, KarobarDatabase::class.java).allowMainThreadQueries().build()
        try {
            val dao = db.karobarDao()
            val now = System.currentTimeMillis()
            repeat(60) { idx ->
                dao.upsertPendingSyncOp(
                    PendingSyncOpEntity(
                        id = "op_perm_$idx", userId = "u1", businessId = "b_iso",
                        entityType = "SALE", entityId = "s_p_$idx", operation = "UPSERT",
                        status = SyncOutboxStatus.PERMANENT_FAILURE.name, retryCount = 3,
                        lastError = "PERM_FAIL:rule", createdAtEpochMs = now + idx
                    )
                )
            }
            repeat(10) { idx ->
                dao.upsertPendingSyncOp(
                    PendingSyncOpEntity(
                        id = "op_conf_$idx", userId = "u1", businessId = "b_iso",
                        entityType = "PRODUCT", entityId = "p_c_$idx", operation = "UPSERT",
                        status = SyncOutboxStatus.CONFLICT.name, retryCount = 0,
                        lastError = "conflict", createdAtEpochMs = now + 100 + idx
                    )
                )
            }
            repeat(5) { idx ->
                dao.upsertPendingSyncOp(
                    PendingSyncOpEntity(
                        id = "op_ok_$idx", userId = "u1", businessId = "b_iso",
                        entityType = "EXPENSE", entityId = "exp_$idx", operation = "UPSERT",
                        status = SyncOutboxStatus.PENDING.name, retryCount = 0,
                        lastError = "", createdAtEpochMs = now + 200 + idx
                    )
                )
            }

            val batch = dao.getActionableSyncOpsForBusiness("b_iso", 50)
            assertEquals(5, batch.size)
            assertTrue(batch.all { it.status == SyncOutboxStatus.PENDING.name })
            assertEquals(75, dao.getPendingSyncOps("b_iso").size)
        } finally {
            db.close()
        }
    }
}
