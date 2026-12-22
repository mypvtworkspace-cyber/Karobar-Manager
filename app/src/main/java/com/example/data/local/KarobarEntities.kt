package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "products",
    indices = [Index(value = ["businessId"]), Index(value = ["userId"])]
)
data class ProductEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val businessId: String,
    val name: String,
    val category: String,
    val sku: String,
    val baseUnit: String,
    val packUnit: String,
    val packToBaseMultiplier: Int,
    val costPricePaisa: Long,
    val sellingPricePaisa: Long,
    val stockBaseUnits: Long,
    val lowStockThreshold: Long,
    val photoUri: String = "",
    val syncStatus: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val isDeleted: Boolean = false,
    val deletedAtEpochMs: Long = 0L
)

@Entity(
    tableName = "customers",
    indices = [Index(value = ["businessId"]), Index(value = ["userId"])]
)
data class CustomerEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val businessId: String,
    val name: String,
    val phone: String,
    val balancePaisa: Long,
    val totalSpendPaisa: Long,
    val visitCount: Int,
    val onTimePayments: Int,
    val syncStatus: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val isDeleted: Boolean = false,
    val deletedAtEpochMs: Long = 0L
)

@Entity(
    tableName = "suppliers",
    indices = [Index(value = ["businessId"]), Index(value = ["userId"])]
)
data class SupplierEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val businessId: String,
    val name: String,
    val phone: String,
    val payablePaisa: Long,
    val syncStatus: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val isDeleted: Boolean = false,
    val deletedAtEpochMs: Long = 0L
)

@Entity(
    tableName = "sales",
    indices = [
        Index(value = ["businessId", "createdAtEpochMs"]),
        Index(value = ["clientRequestId"], unique = true)
    ]
)
data class SaleEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val businessId: String,
    val clientRequestId: String,
    val customerId: String?,
    val customerName: String,
    val subtotalPaisa: Long,
    val discountPaisa: Long,
    val taxPaisa: Long,
    val totalPaisa: Long,
    val cogsPaisa: Long,
    val cashPaidPaisa: Long,
    val digitalPaidPaisa: Long,
    val creditPaisa: Long,
    val paymentMethod: String,
    val status: String,
    val itemsSummary: String,
    val syncStatus: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "sale_items",
    indices = [Index(value = ["saleId"]), Index(value = ["productId"])]
)
data class SaleItemEntity(
    @PrimaryKey val id: String,
    val saleId: String,
    val businessId: String,
    val productId: String,
    val productName: String,
    val baseUnits: Long,
    val unitPricePaisa: Long,
    val costPricePaisa: Long,
    val lineTotalPaisa: Long
)

@Entity(
    tableName = "purchases",
    indices = [
        Index(value = ["businessId", "createdAtEpochMs"]),
        Index(value = ["clientRequestId"], unique = true)
    ]
)
data class PurchaseEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val businessId: String,
    val clientRequestId: String,
    val supplierId: String,
    val supplierName: String,
    val totalPaisa: Long,
    val paidPaisa: Long,
    val creditPayablePaisa: Long,
    val status: String,
    val itemsSummary: String,
    val syncStatus: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "purchase_items",
    indices = [Index(value = ["purchaseId"]), Index(value = ["productId"])]
)
data class PurchaseItemEntity(
    @PrimaryKey val id: String,
    val purchaseId: String,
    val businessId: String,
    val productId: String,
    val productName: String,
    val baseUnits: Long,
    val baseUnitCostPaisa: Long,
    val lineTotalPaisa: Long
)

@Entity(
    tableName = "ledger_entries",
    indices = [Index(value = ["businessId", "partyId", "createdAtEpochMs"])]
)
data class LedgerEntryEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val businessId: String,
    val partyType: String,
    val partyId: String,
    val partyName: String,
    val entryType: String,
    val amountPaisa: Long,
    val sourceId: String,
    val note: String,
    val syncStatus: String,
    val createdAtEpochMs: Long
)

@Entity(
    tableName = "inventory_movements",
    indices = [Index(value = ["businessId", "productId", "createdAtEpochMs"])]
)
data class InventoryMovementEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val businessId: String,
    val productId: String,
    val productName: String,
    val deltaBaseUnits: Long,
    val reason: String,
    val sourceId: String,
    val note: String,
    val syncStatus: String,
    val createdAtEpochMs: Long
)

@Entity(
    tableName = "expenses",
    indices = [Index(value = ["businessId", "createdAtEpochMs"])]
)
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val businessId: String,
    val category: String,
    val amountPaisa: Long,
    val note: String,
    val syncStatus: String,
    val createdAtEpochMs: Long
)

@Entity(
    tableName = "support_tickets",
    indices = [Index(value = ["userId", "createdAtEpochMs"])]
)
data class SupportTicketEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val businessId: String,
    val businessName: String,
    val ticketType: String,
    val featureKey: String,
    val subject: String,
    val message: String,
    val status: String,
    val ownerReply: String,
    val syncStatus: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val profileId: String = "",
    val accountType: String = ""
)

@Entity(
    tableName = "pending_sync_ops",
    indices = [
        Index(value = ["businessId", "status"]),
        Index(value = ["userId", "status"])
    ]
)
data class PendingSyncOpEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val businessId: String,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val status: String,
    val retryCount: Int,
    val lastError: String,
    val createdAtEpochMs: Long,
    val payloadJson: String = "",
    val idempotencyKey: String = id,
    val lastAttemptAtEpochMs: Long = 0L
)

@Entity(
    tableName = "user_profiles",
    indices = [Index(value = ["activeBusinessId"]), Index(value = ["primaryProfileId"])]
)
data class UserProfileEntity(
    @PrimaryKey val uid: String,
    val email: String,
    val displayName: String,
    val activeBusinessId: String,
    val preferredLanguage: String,
    val registrationState: String,
    val isOwnerAdminCached: Boolean,
    val updatedAtEpochMs: Long,
    val primaryProfileId: String = "",
    val phone: String = "",
    val createdAtEpochMs: Long = 0L
)

@Entity(
    tableName = "businesses",
    indices = [Index(value = ["ownerUid"]), Index(value = ["profileId"])]
)
data class BusinessEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val name: String,
    val businessType: String,
    val status: String,
    val city: String,
    val phone: String,
    val category: String,
    val taxRateBps: Int,
    val allowNegativeStock: Boolean,
    val subscriptionStatus: String,
    val subscriptionExpiresAtEpochMs: Long,
    val statusReason: String,
    val syncStatus: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val profileId: String = "",
    val ownerName: String = "",
    val ownerEmail: String = "",
    val verificationStatus: String = "PENDING",
    val verificationUpdatedAtEpochMs: Long = 0L,
    val verificationNote: String = "",
    val ownerFeaturesUnlocked: Boolean = false
)

@Entity(
    tableName = "feature_entitlements",
    indices = [Index(value = ["businessId"])]
)
data class FeatureEntitlementEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val ownerUid: String,
    val featureKey: String,
    val enabled: Boolean,
    val grantedByUid: String,
    val note: String,
    val expiresAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L
)

@Entity(
    tableName = "verification_applications",
    indices = [Index(value = ["businessId"]), Index(value = ["applicantUid"])]
)
data class VerificationApplicationEntity(
    @PrimaryKey val applicationId: String,
    val businessId: String,
    val profileId: String,
    val applicantUid: String,
    val accountType: String,
    val businessName: String,
    val ownerName: String,
    val phone: String,
    val city: String,
    val notes: String,
    val evidenceUri: String,
    val status: String,
    val reviewReason: String = "",
    val reviewedByUid: String = "",
    val submittedAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
    val syncStatus: String = "SYNCED"
)

@Entity(
    tableName = "wholesaler_approvals",
    indices = [Index(value = ["businessId", "createdAtEpochMs"])]
)
data class WholesalerApprovalEntity(
    @PrimaryKey val recordId: String,
    val businessId: String,
    val profileId: String,
    val decision: String,
    val reason: String,
    val decidedByUid: String,
    val decidedByEmail: String,
    val createdAtEpochMs: Long
)

@Entity(
    tableName = "wholesaler_payments",
    indices = [Index(value = ["businessId", "confirmedAtEpochMs"])]
)
data class WholesalerPaymentEntity(
    @PrimaryKey val paymentId: String,
    val businessId: String,
    val profileId: String,
    val ownerUid: String,
    val amountPaisa: Long,
    val paymentMethod: String,
    val paymentRef: String,
    val periodDays: Int,
    val expiresAtEpochMs: Long,
    val receivedByUid: String,
    val confirmedAtEpochMs: Long,
    val note: String = ""
)

@Entity(tableName = "platform_config")
data class PlatformConfigEntity(
    @PrimaryKey val id: String,
    val configurationVersion: Long,
    val configJson: String,
    val updatedByUid: String,
    val updatedAtEpochMs: Long,
    val syncStatus: String
)

@Entity(
    tableName = "announcements",
    indices = [Index(value = ["expiresAtEpochMs"])]
)
data class AnnouncementEntity(
    @PrimaryKey val id: String,
    val title: String,
    val message: String,
    val audience: String,
    val status: String,
    val publishedAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val createdByUid: String
)

@Entity(
    tableName = "owner_messages",
    indices = [
        Index(value = ["recipientUid", "readStatus", "createdAtEpochMs"])
    ]
)
data class OwnerMessageEntity(
    @PrimaryKey val messageId: String,
    val senderId: String,
    val recipientUid: String,
    val recipientScope: String,
    val title: String,
    val messageText: String,
    val createdAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val readStatus: String,
    val readAtEpochMs: Long,
    val deliveryStatus: String,
    val deletedAtEpochMs: Long,
    val deletionReason: String,
    val syncStatus: String
)

@Entity(
    tableName = "message_receipts",
    indices = [
        Index(value = ["userId", "messageId"], unique = true),
        Index(value = ["userId", "readStatus"])
    ]
)
data class MessageReceiptEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val messageId: String,
    val readStatus: String,
    val readAtEpochMs: Long,
    val syncStatus: String
)

@Entity(
    tableName = "notification_events",
    indices = [
        Index(value = ["recipientUid", "createdAtEpochMs"]),
        Index(value = ["dedupKey"], unique = true)
    ]
)
data class NotificationEventEntity(
    @PrimaryKey val eventId: String,
    val recipientUid: String,
    val category: String,
    val title: String,
    val body: String,
    val targetRoute: String,
    val dedupKey: String,
    val readAtEpochMs: Long,
    val deliveryStatus: String,
    val createdAtEpochMs: Long
)

@Entity(
    tableName = "sponsor_applications",
    indices = [Index(value = ["applicantUid", "state"])]
)
data class SponsorApplicationEntity(
    @PrimaryKey val applicationId: String,
    val applicantUid: String,
    val businessId: String,
    val businessName: String,
    val contactName: String,
    val contactPhone: String,
    val city: String,
    val category: String,
    val packageTier: String,
    val headline: String,
    val message: String,
    val targetPlacement: String,
    val budgetPaisa: Long,
    val state: String,
    val ownerNote: String,
    val paymentReceiptId: String,
    val campaignId: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val syncStatus: String
)

@Entity(
    tableName = "ad_campaigns",
    indices = [
        Index(value = ["status", "placement", "priority"]),
        Index(value = ["ownerUid"])
    ]
)
data class AdCampaignEntity(
    @PrimaryKey val campaignId: String,
    val businessId: String,
    val ownerUid: String,
    val businessName: String,
    val sponsorApplicationId: String,
    val format: String,
    val placement: String,
    val headline: String,
    val description: String,
    val mediaUrl: String,
    val thumbnailUrl: String,
    val mediaDurationSec: Int,
    val ctaAction: String,
    val destinationUrl: String,
    val targetCity: String,
    val audience: String,
    val amountPaisa: Long,
    val paymentRef: String,
    val approvalStatus: String,
    val paymentConfirmed: Boolean,
    val paymentReceiptId: String,
    val status: String,
    val startAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val dailyStartMinute: Int,
    val dailyEndMinute: Int,
    val timezoneId: String,
    val priority: Int,
    val maxDailyFrequency: Int,
    val impressionsCount: Long,
    val clicksCount: Long,
    val reviewReason: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val syncStatus: String
)

@Entity(
    tableName = "ad_payments",
    indices = [Index(value = ["campaignId"]), Index(value = ["payerUid"])]
)
data class AdPaymentEntity(
    @PrimaryKey val paymentId: String,
    val campaignId: String,
    val applicationId: String,
    val businessId: String,
    val payerUid: String,
    val businessName: String,
    val amountPaisa: Long,
    val paymentMethod: String,
    val paymentRef: String,
    val receivedByUid: String,
    val confirmedAtEpochMs: Long,
    val note: String
)
