package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProductEntity::class,
        CustomerEntity::class,
        SupplierEntity::class,
        SaleEntity::class,
        SaleItemEntity::class,
        PurchaseEntity::class,
        PurchaseItemEntity::class,
        LedgerEntryEntity::class,
        InventoryMovementEntity::class,
        ExpenseEntity::class,
        SupportTicketEntity::class,
        PendingSyncOpEntity::class,
        UserProfileEntity::class,
        BusinessEntity::class,
        PlatformConfigEntity::class,
        AnnouncementEntity::class,
        OwnerMessageEntity::class,
        MessageReceiptEntity::class,
        NotificationEventEntity::class,
        SponsorApplicationEntity::class,
        AdCampaignEntity::class,
        AdPaymentEntity::class,
        FeatureEntitlementEntity::class,
        VerificationApplicationEntity::class,
        WholesalerApprovalEntity::class,
        WholesalerPaymentEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class KarobarDatabase : RoomDatabase() {
    abstract fun karobarDao(): KarobarDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE products ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE products ADD COLUMN deletedAtEpochMs INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE customers ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE customers ADD COLUMN deletedAtEpochMs INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE suppliers ADD COLUMN isDeleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE suppliers ADD COLUMN deletedAtEpochMs INTEGER NOT NULL DEFAULT 0")

                db.execSQL("DROP INDEX IF EXISTS index_support_tickets_userId")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_support_tickets_userId_createdAtEpochMs ON support_tickets (userId, createdAtEpochMs)")

                db.execSQL("ALTER TABLE pending_sync_ops ADD COLUMN payloadJson TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE pending_sync_ops ADD COLUMN idempotencyKey TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE pending_sync_ops ADD COLUMN lastAttemptAtEpochMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE pending_sync_ops SET idempotencyKey = id WHERE idempotencyKey = ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_pending_sync_ops_userId_status ON pending_sync_ops (userId, status)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS user_profiles (
                        uid TEXT NOT NULL PRIMARY KEY,
                        email TEXT NOT NULL,
                        displayName TEXT NOT NULL,
                        activeBusinessId TEXT NOT NULL,
                        preferredLanguage TEXT NOT NULL,
                        registrationState TEXT NOT NULL,
                        isOwnerAdminCached INTEGER NOT NULL,
                        updatedAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_user_profiles_activeBusinessId ON user_profiles (activeBusinessId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS businesses (
                        id TEXT NOT NULL PRIMARY KEY,
                        ownerUid TEXT NOT NULL,
                        name TEXT NOT NULL,
                        businessType TEXT NOT NULL,
                        status TEXT NOT NULL,
                        city TEXT NOT NULL,
                        phone TEXT NOT NULL,
                        category TEXT NOT NULL,
                        taxRateBps INTEGER NOT NULL,
                        allowNegativeStock INTEGER NOT NULL,
                        subscriptionStatus TEXT NOT NULL,
                        subscriptionExpiresAtEpochMs INTEGER NOT NULL,
                        statusReason TEXT NOT NULL,
                        syncStatus TEXT NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL,
                        updatedAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_businesses_ownerUid ON businesses (ownerUid)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS platform_config (
                        id TEXT NOT NULL PRIMARY KEY,
                        configurationVersion INTEGER NOT NULL,
                        configJson TEXT NOT NULL,
                        updatedByUid TEXT NOT NULL,
                        updatedAtEpochMs INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS announcements (
                        id TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        message TEXT NOT NULL,
                        audience TEXT NOT NULL,
                        status TEXT NOT NULL,
                        publishedAtEpochMs INTEGER NOT NULL,
                        expiresAtEpochMs INTEGER NOT NULL,
                        createdByUid TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_announcements_expiresAtEpochMs ON announcements (expiresAtEpochMs)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS owner_messages (
                        messageId TEXT NOT NULL PRIMARY KEY,
                        senderId TEXT NOT NULL,
                        recipientUid TEXT NOT NULL,
                        recipientScope TEXT NOT NULL,
                        title TEXT NOT NULL,
                        messageText TEXT NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL,
                        expiresAtEpochMs INTEGER NOT NULL,
                        readStatus TEXT NOT NULL,
                        readAtEpochMs INTEGER NOT NULL,
                        deliveryStatus TEXT NOT NULL,
                        deletedAtEpochMs INTEGER NOT NULL,
                        deletionReason TEXT NOT NULL,
                        syncStatus TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_owner_messages_recipientUid_readStatus_createdAtEpochMs ON owner_messages (recipientUid, readStatus, createdAtEpochMs)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS notification_events (
                        eventId TEXT NOT NULL PRIMARY KEY,
                        recipientUid TEXT NOT NULL,
                        category TEXT NOT NULL,
                        title TEXT NOT NULL,
                        body TEXT NOT NULL,
                        targetRoute TEXT NOT NULL,
                        dedupKey TEXT NOT NULL,
                        readAtEpochMs INTEGER NOT NULL,
                        deliveryStatus TEXT NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_notification_events_recipientUid_createdAtEpochMs ON notification_events (recipientUid, createdAtEpochMs)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_notification_events_dedupKey ON notification_events (dedupKey)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sponsor_applications (
                        applicationId TEXT NOT NULL PRIMARY KEY,
                        applicantUid TEXT NOT NULL,
                        businessId TEXT NOT NULL,
                        businessName TEXT NOT NULL,
                        contactName TEXT NOT NULL,
                        contactPhone TEXT NOT NULL,
                        city TEXT NOT NULL,
                        category TEXT NOT NULL,
                        packageTier TEXT NOT NULL,
                        headline TEXT NOT NULL,
                        message TEXT NOT NULL,
                        targetPlacement TEXT NOT NULL,
                        budgetPaisa INTEGER NOT NULL,
                        state TEXT NOT NULL,
                        ownerNote TEXT NOT NULL,
                        paymentReceiptId TEXT NOT NULL,
                        campaignId TEXT NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL,
                        updatedAtEpochMs INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_sponsor_applications_applicantUid_state ON sponsor_applications (applicantUid, state)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS ad_campaigns (
                        campaignId TEXT NOT NULL PRIMARY KEY,
                        businessId TEXT NOT NULL,
                        ownerUid TEXT NOT NULL,
                        businessName TEXT NOT NULL,
                        sponsorApplicationId TEXT NOT NULL,
                        format TEXT NOT NULL,
                        placement TEXT NOT NULL,
                        headline TEXT NOT NULL,
                        description TEXT NOT NULL,
                        mediaUrl TEXT NOT NULL,
                        thumbnailUrl TEXT NOT NULL,
                        mediaDurationSec INTEGER NOT NULL,
                        ctaAction TEXT NOT NULL,
                        destinationUrl TEXT NOT NULL,
                        targetCity TEXT NOT NULL,
                        audience TEXT NOT NULL,
                        amountPaisa INTEGER NOT NULL,
                        paymentRef TEXT NOT NULL,
                        approvalStatus TEXT NOT NULL,
                        paymentConfirmed INTEGER NOT NULL,
                        paymentReceiptId TEXT NOT NULL,
                        status TEXT NOT NULL,
                        startAtEpochMs INTEGER NOT NULL,
                        expiresAtEpochMs INTEGER NOT NULL,
                        dailyStartMinute INTEGER NOT NULL,
                        dailyEndMinute INTEGER NOT NULL,
                        timezoneId TEXT NOT NULL,
                        priority INTEGER NOT NULL,
                        maxDailyFrequency INTEGER NOT NULL,
                        impressionsCount INTEGER NOT NULL,
                        clicksCount INTEGER NOT NULL,
                        reviewReason TEXT NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL,
                        updatedAtEpochMs INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_ad_campaigns_status_placement_priority ON ad_campaigns (status, placement, priority)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_ad_campaigns_ownerUid ON ad_campaigns (ownerUid)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS ad_payments (
                        paymentId TEXT NOT NULL PRIMARY KEY,
                        campaignId TEXT NOT NULL,
                        applicationId TEXT NOT NULL,
                        businessId TEXT NOT NULL,
                        payerUid TEXT NOT NULL,
                        businessName TEXT NOT NULL,
                        amountPaisa INTEGER NOT NULL,
                        paymentMethod TEXT NOT NULL,
                        paymentRef TEXT NOT NULL,
                        receivedByUid TEXT NOT NULL,
                        confirmedAtEpochMs INTEGER NOT NULL,
                        note TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ad_payments_campaignId ON ad_payments (campaignId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ad_payments_payerUid ON ad_payments (payerUid)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS message_receipts (
                        id TEXT NOT NULL PRIMARY KEY,
                        userId TEXT NOT NULL,
                        messageId TEXT NOT NULL,
                        readStatus TEXT NOT NULL,
                        readAtEpochMs INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_message_receipts_userId_messageId ON message_receipts (userId, messageId)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_message_receipts_userId_readStatus ON message_receipts (userId, readStatus)"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE support_tickets ADD COLUMN profileId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE support_tickets ADD COLUMN accountType TEXT NOT NULL DEFAULT ''")

                db.execSQL("ALTER TABLE user_profiles ADD COLUMN primaryProfileId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE user_profiles ADD COLUMN phone TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE user_profiles ADD COLUMN createdAtEpochMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_user_profiles_primaryProfileId ON user_profiles (primaryProfileId)")

                db.execSQL("ALTER TABLE businesses ADD COLUMN profileId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE businesses ADD COLUMN ownerName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE businesses ADD COLUMN ownerEmail TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE businesses ADD COLUMN verificationStatus TEXT NOT NULL DEFAULT 'PENDING'")
                db.execSQL("ALTER TABLE businesses ADD COLUMN verificationUpdatedAtEpochMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE businesses ADD COLUMN verificationNote TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE businesses ADD COLUMN ownerFeaturesUnlocked INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_businesses_profileId ON businesses (profileId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS feature_entitlements (
                        id TEXT NOT NULL PRIMARY KEY,
                        businessId TEXT NOT NULL,
                        ownerUid TEXT NOT NULL,
                        featureKey TEXT NOT NULL,
                        enabled INTEGER NOT NULL,
                        grantedByUid TEXT NOT NULL,
                        note TEXT NOT NULL,
                        expiresAtEpochMs INTEGER NOT NULL DEFAULT 0,
                        updatedAtEpochMs INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_feature_entitlements_businessId ON feature_entitlements (businessId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS verification_applications (
                        applicationId TEXT NOT NULL PRIMARY KEY,
                        businessId TEXT NOT NULL,
                        profileId TEXT NOT NULL,
                        applicantUid TEXT NOT NULL,
                        accountType TEXT NOT NULL,
                        businessName TEXT NOT NULL,
                        ownerName TEXT NOT NULL,
                        phone TEXT NOT NULL,
                        city TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        evidenceUri TEXT NOT NULL,
                        status TEXT NOT NULL,
                        reviewReason TEXT NOT NULL DEFAULT '',
                        reviewedByUid TEXT NOT NULL DEFAULT '',
                        submittedAtEpochMs INTEGER NOT NULL DEFAULT 0,
                        updatedAtEpochMs INTEGER NOT NULL DEFAULT 0,
                        syncStatus TEXT NOT NULL DEFAULT 'SYNCED'
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_verification_applications_businessId ON verification_applications (businessId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_verification_applications_applicantUid ON verification_applications (applicantUid)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS wholesaler_approvals (
                        recordId TEXT NOT NULL PRIMARY KEY,
                        businessId TEXT NOT NULL,
                        profileId TEXT NOT NULL,
                        decision TEXT NOT NULL,
                        reason TEXT NOT NULL,
                        decidedByUid TEXT NOT NULL,
                        decidedByEmail TEXT NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_wholesaler_approvals_businessId_createdAtEpochMs ON wholesaler_approvals (businessId, createdAtEpochMs)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS wholesaler_payments (
                        paymentId TEXT NOT NULL PRIMARY KEY,
                        businessId TEXT NOT NULL,
                        profileId TEXT NOT NULL,
                        ownerUid TEXT NOT NULL,
                        amountPaisa INTEGER NOT NULL,
                        paymentMethod TEXT NOT NULL,
                        paymentRef TEXT NOT NULL,
                        periodDays INTEGER NOT NULL,
                        expiresAtEpochMs INTEGER NOT NULL,
                        receivedByUid TEXT NOT NULL,
                        confirmedAtEpochMs INTEGER NOT NULL,
                        note TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_wholesaler_payments_businessId_confirmedAtEpochMs ON wholesaler_payments (businessId, confirmedAtEpochMs)")
            }
        }

        @Volatile
        private var INSTANCE: KarobarDatabase? = null

        fun getInstance(context: Context): KarobarDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KarobarDatabase::class.java,
                    "karobar_manager.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
