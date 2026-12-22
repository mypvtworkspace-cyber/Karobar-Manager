package com.example.domain.model

enum class BusinessType {
    RETAILER,
    WHOLESALER;

    companion object {
        fun fromRaw(raw: String?): BusinessType =
            entries.firstOrNull { it.name == raw } ?: RETAILER
    }
}

enum class BusinessStatus {
    ACTIVE,
    PENDING_APPROVAL,
    APPROVED,
    SUSPENDED,
    BLOCKED;

    companion object {
        fun fromRaw(raw: String?): BusinessStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class PaymentMethod {
    CASH,
    DIGITAL,
    KARZ,
    SPLIT;

    companion object {
        fun fromRaw(raw: String?): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: CASH
    }
}

enum class SaleStatus {
    COMPLETED,
    RETURNED,
    CANCELLED;

    companion object {
        fun fromRaw(raw: String?): SaleStatus =
            entries.firstOrNull { it.name == raw } ?: COMPLETED
    }
}

enum class PurchaseStatus {
    COMPLETED,
    RETURNED;

    companion object {
        fun fromRaw(raw: String?): PurchaseStatus =
            entries.firstOrNull { it.name == raw } ?: COMPLETED
    }
}

enum class PartyType {
    CUSTOMER,
    SUPPLIER;

    companion object {
        fun fromRaw(raw: String?): PartyType =
            entries.firstOrNull { it.name == raw } ?: CUSTOMER
    }
}

enum class LedgerEntryType {
    CREDIT_GIVEN,
    PAYMENT_RECEIVED,
    PAYABLE_ADDED,
    PAYMENT_MADE,
    ADJUSTMENT,
    REVERSAL;

    companion object {
        fun fromRaw(raw: String?): LedgerEntryType =
            entries.firstOrNull { it.name == raw } ?: ADJUSTMENT
    }
}

enum class MovementReason {
    SALE,
    SALE_RETURN,
    PURCHASE,
    PURCHASE_RETURN,
    RESTOCK,
    DAMAGE,
    AUDIT,
    OPENING;

    companion object {
        fun fromRaw(raw: String?): MovementReason =
            entries.firstOrNull { it.name == raw } ?: AUDIT
    }
}

enum class PromoType {
    SUBSCRIPTION,
    SPONSORSHIP,
    ADVERTISEMENT;

    companion object {
        fun fromRaw(raw: String?): PromoType =
            entries.firstOrNull { it.name == raw } ?: ADVERTISEMENT
    }
}

enum class PromoStatus {
    PENDING_PAYMENT_VERIFICATION,
    ACTIVE,
    REJECTED,
    EXPIRED;

    companion object {
        fun fromRaw(raw: String?): PromoStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_PAYMENT_VERIFICATION
    }
}

enum class SubscriptionStatus {
    NONE,
    PENDING_PAYMENT,
    ACTIVE,
    EXPIRED;

    companion object {
        fun fromRaw(raw: String?): SubscriptionStatus =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class AnnouncementAudience {
    ALL,
    RETAILERS,
    WHOLESALERS;

    companion object {
        fun fromRaw(raw: String?): AnnouncementAudience =
            entries.firstOrNull { it.name == raw } ?: ALL
    }
}

enum class AnnouncementStatus {
    ACTIVE,
    WITHDRAWN;

    companion object {
        fun fromRaw(raw: String?): AnnouncementStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class EnquiryStatus {
    OPEN,
    QUOTED,
    CLOSED;

    companion object {
        fun fromRaw(raw: String?): EnquiryStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

enum class TicketType {
    SUPPORT,
    FEATURE_ACCESS;

    companion object {
        fun fromRaw(raw: String?): TicketType =
            entries.firstOrNull { it.name == raw } ?: SUPPORT
    }
}

enum class TicketStatus {
    OPEN,
    REPLIED,
    RESOLVED;

    companion object {
        fun fromRaw(raw: String?): TicketStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

enum class SyncStatus {
    SYNCED,
    PENDING_SYNC,
    FAILED;

    companion object {
        fun fromRaw(raw: String?): SyncStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_SYNC
    }
}

enum class TimeGreetingPeriod {
    MORNING,
    AFTERNOON,
    EVENING,
    NIGHT
}

enum class LoyaltyTier {
    PLATINUM,
    GOLD,
    SILVER,
    BRONZE
}

enum class RegistrationState {
    UNAUTHENTICATED,
    GOOGLE_AUTHENTICATING,
    IDENTITY_CREATED,
    USER_PROFILE_PENDING,
    BUSINESS_REGISTRATION_PENDING,
    BUSINESS_SUBMITTED,
    OWNER_REVIEW_REQUIRED,
    ACTIVE,
    DASHBOARD_OPERATIONAL;

    companion object {
        fun fromRaw(raw: String?): RegistrationState =
            entries.firstOrNull { it.name == raw } ?: UNAUTHENTICATED
    }
}

enum class SyncOutboxStatus {
    PENDING,
    PROCESSING,
    SYNCED,
    RETRY_REQUIRED,
    CONFLICT,
    PERMANENT_FAILURE;

    companion object {
        fun fromRaw(raw: String?): SyncOutboxStatus =
            entries.firstOrNull { it.name == raw } ?: when (raw) {
                "PENDING_SYNC" -> PENDING
                "FAILED" -> RETRY_REQUIRED
                else -> PENDING
            }
    }
}

enum class MessageReadStatus {
    UNREAD,
    READ;

    companion object {
        fun fromRaw(raw: String?): MessageReadStatus =
            entries.firstOrNull { it.name == raw } ?: UNREAD
    }
}

enum class SponsorLifecycleState {
    SPONSOR_INTEREST,
    SPONSOR_APPLICATION_SUBMITTED,
    PENDING_OWNER_REVIEW,
    CHANGES_REQUESTED,
    APPROVED,
    REJECTED,
    PAYMENT_PENDING,
    CASH_RECEIVED_CONFIRMED,
    CAMPAIGN_CONFIGURATION,
    SCHEDULED,
    ACTIVE,
    PAUSED,
    COMPLETED,
    EXPIRED;

    companion object {
        fun fromRaw(raw: String?): SponsorLifecycleState =
            entries.firstOrNull { it.name == raw } ?: when (raw) {
                "UNDER_OWNER_REVIEW" -> PENDING_OWNER_REVIEW
                "APPROVED_AWAITING_CASH_PAYMENT" -> APPROVED
                "PAYMENT_CONFIRMED_MANUALLY" -> CASH_RECEIVED_CONFIRMED
                else -> SPONSOR_APPLICATION_SUBMITTED
            }
    }
}

enum class AdFormat {
    BANNER,
    VIDEO,
    PROMO_CARD;

    companion object {
        fun fromRaw(raw: String?): AdFormat =
            entries.firstOrNull { it.name == raw } ?: PROMO_CARD
    }
}

enum class AdPlacement(val displayName: String) {
    RETAILER_DASHBOARD_BANNER("Retailer Dashboard Banner"),
    DISCOVER_WHOLESALERS("Discover Wholesalers"),
    BEST_WHOLESALERS("Best Wholesalers");

    companion object {
        fun fromRaw(raw: String?): AdPlacement =
            entries.firstOrNull { it.name == raw } ?: RETAILER_DASHBOARD_BANNER
    }
}

enum class AdCtaAction(val label: String) {
    VISIT_WEBSITE("Visit Website"),
    CONTACT_BUSINESS("Contact Business"),
    VIEW_PRODUCTS("View Products"),
    LEARN_MORE("Learn More"),
    SHOP_NOW("Shop Now");

    companion object {
        fun fromRaw(raw: String?): AdCtaAction =
            entries.firstOrNull { it.name == raw || it.label == raw } ?: LEARN_MORE
    }
}

enum class AdCampaignStatus {
    PENDING_OWNER_REVIEW,
    CHANGES_REQUESTED,
    APPROVED_PAYMENT_PENDING,
    CASH_CONFIRMED_READY,
    SCHEDULED,
    ACTIVE,
    PAUSED,
    STOPPED,
    REJECTED,
    EXPIRED,
    COMPLETED;

    companion object {
        fun fromRaw(raw: String?): AdCampaignStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_OWNER_REVIEW
    }
}

enum class VerificationStatus {
    PENDING,
    UNDER_REVIEW,
    VERIFIED,
    REJECTED,
    CHANGES_REQUESTED;

    companion object {
        fun fromRaw(raw: String?): VerificationStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class FeatureKey(val key: String, val labelEn: String, val labelUr: String) {
    POS_BILLING("pos_billing", "POS & Billing", "پی او ایس اور بلنگ"),
    INVENTORY("inventory", "Inventory Management", "اسٹاک مینجمنٹ"),
    LEDGER("ledger", "Customer & Supplier Ledger", "ادھار اور کھاتہ"),
    CUSTOMER_INSIGHTS("customer_insights", "Customer Loyalty Insights", "گاہک وفاداری رپورٹ"),
    WHOLESALER_MARKETPLACE("wholesaler_marketplace", "Wholesaler Marketplace", "ہول سیل مارکیٹ"),
    WHOLESALER_QUOTES("wholesaler_quotes", "Wholesale Quotes & Listings", "ہول سیل کوٹیشنز"),
    AI_BUSINESS_ADVISOR("ai_business_advisor", "AI Business Advisor", "اے آئی کاروباری مشیر"),
    SPONSORSHIP_ADS("sponsorship_ads", "Sponsorship & Advertising", "اسپانسرشپ اور اشتہارات");

    companion object {
        fun fromKey(raw: String): FeatureKey? = entries.firstOrNull { it.key == raw }
    }
}

data class FeatureAccessDecision(
    val allowed: Boolean,
    val featureKey: String,
    val reasonCode: String,
    val reasonMessageEn: String,
    val reasonMessageUr: String
)

data class BusinessProfile(
    val id: String,
    val ownerUid: String,
    val name: String,
    val businessType: BusinessType,
    val status: BusinessStatus,
    val city: String,
    val phone: String,
    val category: String,
    val taxRateBps: Int,
    val allowNegativeStock: Boolean,
    val subscriptionStatus: SubscriptionStatus,
    val subscriptionExpiresAtEpochMs: Long,
    val statusReason: String = "",
    val createdAtEpochMs: Long = 0L,
    val profileId: String = "",
    val ownerName: String = "",
    val ownerEmail: String = "",
    val verificationStatus: VerificationStatus = VerificationStatus.PENDING,
    val verificationUpdatedAtEpochMs: Long = 0L,
    val verificationNote: String = "",
    val ownerFeaturesUnlocked: Boolean = false
)

data class ProductItem(
    val id: String,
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
    val syncStatus: SyncStatus = SyncStatus.SYNCED
)

data class CustomerItem(
    val id: String,
    val userId: String,
    val businessId: String,
    val name: String,
    val phone: String,
    val balancePaisa: Long,
    val totalSpendPaisa: Long,
    val visitCount: Int,
    val onTimePayments: Int,
    val syncStatus: SyncStatus = SyncStatus.SYNCED
)

data class SupplierItem(
    val id: String,
    val userId: String,
    val businessId: String,
    val name: String,
    val phone: String,
    val payablePaisa: Long,
    val syncStatus: SyncStatus = SyncStatus.SYNCED
)

data class CartLine(
    val product: ProductItem,
    val quantity: Long,
    val usePackUnit: Boolean,
    val unitPricePaisa: Long,
    val lineDiscountPaisa: Long = 0L
) {
    val baseUnitsRequested: Long
        get() = if (usePackUnit) quantity * product.packToBaseMultiplier.coerceAtLeast(1) else quantity

    val unitMultiplier: Int
        get() = if (usePackUnit) product.packToBaseMultiplier.coerceAtLeast(1) else 1

    val lineGrossPaisa: Long
        get() = quantity * unitPricePaisa * unitMultiplier

    val lineNetPaisa: Long
        get() = (lineGrossPaisa - lineDiscountPaisa).coerceAtLeast(0L)

    val lineCogsPaisa: Long
        get() = baseUnitsRequested * product.costPricePaisa
}

data class SaleDraft(
    val clientRequestId: String,
    val businessId: String,
    val customerId: String?,
    val customerName: String,
    val lines: List<CartLine>,
    val invoiceDiscountPaisa: Long,
    val taxRateBps: Int,
    val paymentMethod: PaymentMethod,
    val cashPaidPaisa: Long,
    val digitalPaidPaisa: Long,
    val creditPaisa: Long,
    val allowNegativeStock: Boolean
)

data class PurchaseLine(
    val product: ProductItem,
    val quantity: Long,
    val usePackUnit: Boolean,
    val baseUnitCostPaisa: Long
) {
    val baseUnitsAdded: Long
        get() = if (usePackUnit) quantity * product.packToBaseMultiplier.coerceAtLeast(1) else quantity

    val lineTotalPaisa: Long
        get() = baseUnitsAdded * baseUnitCostPaisa
}

data class PurchaseDraft(
    val clientRequestId: String,
    val businessId: String,
    val supplierId: String,
    val supplierName: String,
    val lines: List<PurchaseLine>,
    val paidPaisa: Long,
    val creditPayablePaisa: Long
)

data class SaleRecord(
    val id: String,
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
    val paymentMethod: PaymentMethod,
    val status: SaleStatus,
    val itemsSummary: String,
    val createdAtEpochMs: Long,
    val syncStatus: SyncStatus
)

data class PurchaseRecord(
    val id: String,
    val businessId: String,
    val clientRequestId: String,
    val supplierId: String,
    val supplierName: String,
    val totalPaisa: Long,
    val paidPaisa: Long,
    val creditPayablePaisa: Long,
    val status: PurchaseStatus,
    val itemsSummary: String,
    val createdAtEpochMs: Long,
    val syncStatus: SyncStatus
)

data class LedgerEntryRecord(
    val id: String,
    val businessId: String,
    val partyType: PartyType,
    val partyId: String,
    val partyName: String,
    val entryType: LedgerEntryType,
    val amountPaisa: Long,
    val sourceId: String,
    val note: String,
    val createdAtEpochMs: Long,
    val syncStatus: SyncStatus
)

data class InventoryMovementRecord(
    val id: String,
    val businessId: String,
    val productId: String,
    val productName: String,
    val deltaBaseUnits: Long,
    val reason: MovementReason,
    val sourceId: String,
    val note: String,
    val createdAtEpochMs: Long,
    val syncStatus: SyncStatus
)

data class ExpenseRecord(
    val id: String,
    val businessId: String,
    val category: String,
    val amountPaisa: Long,
    val note: String,
    val createdAtEpochMs: Long,
    val syncStatus: SyncStatus
)

data class WholesalerListing(
    val businessId: String,
    val ownerUid: String,
    val name: String,
    val city: String,
    val category: String,
    val approvalStatus: BusinessStatus,
    val catalogSummary: String,
    val moqText: String,
    val ratingAvg: Double,
    val ratingCount: Int,
    val sponsoredUntilEpochMs: Long,
    val profileId: String = ""
) {
    fun isActivelySponsored(nowMs: Long): Boolean =
        approvalStatus == BusinessStatus.APPROVED && sponsoredUntilEpochMs > nowMs
}

data class WholesalerReview(
    val id: String,
    val wholesalerId: String,
    val reviewerUid: String,
    val reviewerName: String,
    val stars: Int,
    val comment: String,
    val reported: Boolean,
    val createdAtEpochMs: Long
)

data class AnnouncementBanner(
    val id: String,
    val title: String,
    val message: String,
    val audience: AnnouncementAudience,
    val status: AnnouncementStatus,
    val publishedAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val createdByUid: String
)

data class PromotionItem(
    val id: String,
    val promoType: PromoType,
    val businessId: String,
    val ownerUid: String,
    val businessName: String,
    val headline: String,
    val description: String,
    val targetCity: String,
    val audience: String,
    val amountPaisa: Long,
    val paymentRef: String,
    val status: PromoStatus,
    val startAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val reviewReason: String,
    val createdAtEpochMs: Long
)

data class EnquiryItem(
    val id: String,
    val retailerUid: String,
    val retailerBusinessId: String,
    val retailerName: String,
    val wholesalerBusinessId: String,
    val wholesalerOwnerUid: String,
    val wholesalerName: String,
    val requestedItems: String,
    val message: String,
    val status: EnquiryStatus,
    val quoteSummary: String,
    val quoteAmountPaisa: Long,
    val createdAtEpochMs: Long
)

data class SupportTicketItem(
    val id: String,
    val userId: String,
    val businessId: String,
    val businessName: String,
    val ticketType: TicketType,
    val featureKey: String,
    val subject: String,
    val message: String,
    val status: TicketStatus,
    val ownerReply: String,
    val createdAtEpochMs: Long,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val profileId: String = "",
    val accountType: String = ""
)

data class FeatureEntitlementItem(
    val businessId: String,
    val ownerUid: String,
    val featureKey: String,
    val enabled: Boolean,
    val grantedByUid: String,
    val note: String,
    val expiresAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L
)

data class VerificationApplicationItem(
    val applicationId: String,
    val businessId: String,
    val profileId: String,
    val applicantUid: String,
    val accountType: BusinessType,
    val businessName: String,
    val ownerName: String,
    val phone: String,
    val city: String,
    val notes: String,
    val evidenceUri: String,
    val status: VerificationStatus,
    val reviewReason: String = "",
    val reviewedByUid: String = "",
    val submittedAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
    val syncStatus: SyncStatus = SyncStatus.SYNCED
)

data class WholesalerApprovalRecord(
    val recordId: String,
    val businessId: String,
    val profileId: String,
    val decision: String,
    val reason: String,
    val decidedByUid: String,
    val decidedByEmail: String,
    val createdAtEpochMs: Long
)

data class WholesalerPaymentRecord(
    val paymentId: String,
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

data class OwnerProfileSearchResult(
    val business: BusinessProfile,
    val userProfile: UserProfileItem? = null,
    val entitlements: Map<String, FeatureEntitlementItem> = emptyMap(),
    val latestVerification: VerificationApplicationItem? = null
)

data class OwnerAuditEntry(
    val id: String,
    val actorUid: String,
    val actorEmail: String,
    val action: String,
    val targetType: String,
    val targetId: String,
    val reason: String,
    val createdAtEpochMs: Long,
    val profileId: String = ""
)

data class PlatformSettings(
    val monthlySubscriptionFeePaisa: Long = 250000L,
    val sponsorshipFeePaisa: Long = 500000L,
    val advertisementFeePaisa: Long = 350000L,
    val announcementDefaultDays: Int = 3,
    val configurationVersion: Long = 1L,
    val registrationEnabled: Boolean = true,
    val retailerEnabled: Boolean = true,
    val wholesalerSignupEnabled: Boolean = true,
    val sponsorshipEnabled: Boolean = true,
    val adsEnabled: Boolean = true,
    val retailerBannerPlacementEnabled: Boolean = true,
    val discoverPlacementEnabled: Boolean = true,
    val bestWholesalersPlacementEnabled: Boolean = true,
    val allowedAdFormats: List<String> = listOf("BANNER", "VIDEO", "PROMO_CARD"),
    val defaultTimezoneId: String = "Asia/Karachi",
    val maxAdDurationDays: Int = 90,
    val offlineSyncIntervalMinutes: Int = 15,
    val syncBatchLimit: Int = 50,
    val aiAdvisorEnabled: Boolean = true,
    val customerInsightsGateEnabled: Boolean = true,
    val updatedByUid: String = "",
    val updatedAtEpochMs: Long = 0L,
    val retailerRequireVerification: Boolean = true,
    val wholesalerRequireVerification: Boolean = true,
    val ownerSupportPhone: String = "",
    val ownerSupportWhatsApp: String = "",
    val ownerSupportEmail: String = "mypvtworkspace@gmail.com"
) {
    fun isPlacementEnabled(placement: AdPlacement): Boolean = adsEnabled && when (placement) {
        AdPlacement.RETAILER_DASHBOARD_BANNER -> retailerBannerPlacementEnabled
        AdPlacement.DISCOVER_WHOLESALERS -> discoverPlacementEnabled
        AdPlacement.BEST_WHOLESALERS -> bestWholesalersPlacementEnabled
    }

    fun isFormatAllowed(format: AdFormat): Boolean = allowedAdFormats.any { it.equals(format.name, ignoreCase = true) }
}

data class PlatformConfigSnapshot(
    val versionId: String,
    val configurationVersion: Long,
    val savedByUid: String,
    val savedAtEpochMs: Long,
    val settings: PlatformSettings
)

data class UserProfileItem(
    val uid: String,
    val email: String,
    val displayName: String,
    val activeBusinessId: String,
    val preferredLanguage: String = "en",
    val registrationState: RegistrationState = RegistrationState.UNAUTHENTICATED,
    val isOwnerAdminCached: Boolean = false,
    val updatedAtEpochMs: Long = 0L,
    val primaryProfileId: String = "",
    val phone: String = "",
    val createdAtEpochMs: Long = 0L
)

data class OwnerMessageItem(
    val messageId: String,
    val senderId: String,
    val recipientUid: String,
    val recipientScope: String,
    val title: String,
    val messageText: String,
    val createdAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val readStatus: MessageReadStatus,
    val readAtEpochMs: Long,
    val deliveryStatus: String,
    val deletedAtEpochMs: Long = 0L,
    val deletionReason: String = "",
    val syncStatus: SyncStatus = SyncStatus.SYNCED
)

data class NotificationEventItem(
    val eventId: String,
    val recipientUid: String,
    val category: String,
    val title: String,
    val body: String,
    val targetRoute: String,
    val dedupKey: String,
    val readAtEpochMs: Long = 0L,
    val deliveryStatus: String = "DELIVERED",
    val createdAtEpochMs: Long = 0L
) {
    val isUnread: Boolean get() = readAtEpochMs <= 0L
}

data class SponsorApplicationItem(
    val applicationId: String,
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
    val targetPlacement: AdPlacement,
    val budgetPaisa: Long,
    val state: SponsorLifecycleState,
    val ownerNote: String = "",
    val paymentReceiptId: String = "",
    val campaignId: String = "",
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
    val syncStatus: SyncStatus = SyncStatus.SYNCED
)

data class AdCampaignItem(
    val campaignId: String,
    val businessId: String,
    val ownerUid: String,
    val businessName: String,
    val sponsorApplicationId: String = "",
    val format: AdFormat = AdFormat.PROMO_CARD,
    val placement: AdPlacement = AdPlacement.RETAILER_DASHBOARD_BANNER,
    val headline: String = "",
    val description: String = "",
    val mediaUrl: String = "",
    val thumbnailUrl: String = "",
    val mediaDurationSec: Int = 0,
    val ctaAction: AdCtaAction = AdCtaAction.LEARN_MORE,
    val destinationUrl: String = "",
    val targetCity: String = "All",
    val audience: String = "ALL",
    val amountPaisa: Long = 0L,
    val paymentRef: String = "",
    val approvalStatus: String = "PENDING_REVIEW",
    val paymentConfirmed: Boolean = false,
    val paymentReceiptId: String = "",
    val status: AdCampaignStatus = AdCampaignStatus.PENDING_OWNER_REVIEW,
    val startAtEpochMs: Long = 0L,
    val expiresAtEpochMs: Long = 0L,
    val dailyStartMinute: Int = 0,
    val dailyEndMinute: Int = 1439,
    val timezoneId: String = "Asia/Karachi",
    val priority: Int = 5,
    val maxDailyFrequency: Int = 10,
    val impressionsCount: Long = 0L,
    val clicksCount: Long = 0L,
    val reviewReason: String = "",
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
    val syncStatus: SyncStatus = SyncStatus.SYNCED
)

data class AdPaymentRecord(
    val paymentId: String,
    val campaignId: String,
    val applicationId: String = "",
    val businessId: String,
    val payerUid: String,
    val businessName: String,
    val amountPaisa: Long,
    val paymentMethod: String = "CASH",
    val paymentRef: String = "",
    val receivedByUid: String,
    val confirmedAtEpochMs: Long,
    val note: String = ""
)

data class AdDeliveryDiagnostic(
    val campaignId: String,
    val headline: String,
    val placement: AdPlacement,
    val isEligible: Boolean,
    val reasons: List<String>
)

sealed interface OwnerAccessState {
    data object Loading : OwnerAccessState
    data class Authorized(val email: String, val fromOfflineCache: Boolean = false) : OwnerAccessState
    data class AccessDenied(val reason: String) : OwnerAccessState
    data class ErrorWithRetry(val message: String) : OwnerAccessState
}

data class DashboardSummary(
    val todaySalesCount: Int,
    val todayRevenuePaisa: Long,
    val todayCashPaisa: Long,
    val todayDigitalPaisa: Long,
    val todayCreditPaisa: Long,
    val todayPurchasesPaisa: Long,
    val todayGrossProfitPaisa: Long,
    val todayNetProfitPaisa: Long,
    val totalReceivablePaisa: Long,
    val totalPayablePaisa: Long,
    val lowStockCount: Int,
    val inventoryCostValuePaisa: Long,
    val inventoryRetailValuePaisa: Long,
    val dailyTrendPaisa: List<Pair<String, Long>>,
    val topProducts: List<Pair<String, Long>>
)

data class ProfitAndLossReport(
    val grossRevenuePaisa: Long,
    val returnsPaisa: Long,
    val netRevenuePaisa: Long,
    val cogsPaisa: Long,
    val grossProfitPaisa: Long,
    val expensesPaisa: Long,
    val netProfitPaisa: Long,
    val cashCollectedPaisa: Long,
    val digitalCollectedPaisa: Long,
    val creditIssuedPaisa: Long,
    val totalPurchasesPaisa: Long
)

data class CustomerLoyaltyInsight(
    val customer: CustomerItem,
    val score: Int,
    val tier: LoyaltyTier,
    val averageTicketPaisa: Long
)
