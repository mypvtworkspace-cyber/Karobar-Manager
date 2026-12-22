package com.example.domain.repository

import com.example.domain.model.AdCampaignItem
import com.example.domain.model.AdCampaignStatus
import com.example.domain.model.AdCtaAction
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
import com.example.domain.model.FeatureEntitlementItem
import com.example.domain.model.InventoryMovementRecord
import com.example.domain.model.LedgerEntryRecord
import com.example.domain.model.MovementReason
import com.example.domain.model.NotificationEventItem
import com.example.domain.model.OwnerAccessState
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
import com.example.domain.model.SaleDraft
import com.example.domain.model.SaleRecord
import com.example.domain.model.SponsorApplicationItem
import com.example.domain.model.SponsorLifecycleState
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.SupplierItem
import com.example.domain.model.SupportTicketItem
import com.example.domain.model.TicketType
import com.example.domain.model.UserProfileItem
import com.example.domain.model.VerificationApplicationItem
import com.example.domain.model.VerificationStatus
import com.example.domain.model.WholesalerApprovalRecord
import com.example.domain.model.WholesalerListing
import com.example.domain.model.WholesalerPaymentRecord
import com.example.domain.model.WholesalerReview
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf

data class UserPreferencesState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val languageCode: String = "en",
    val activeBusinessId: String = "",
    val lastCloudSyncEpochMs: Long = 0L,
    val dailyAdImpressions: Map<String, Int> = emptyMap()
)

data class PendingSyncSummary(
    val pendingCount: Int = 0,
    val failedCount: Int = 0,
    val conflictCount: Int = 0,
    val lastSyncEpochMs: Long = 0L
)

interface PreferencesRepository {
    val preferencesFlow: Flow<UserPreferencesState>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setLanguageCode(languageCode: String)
    suspend fun setActiveBusinessId(businessId: String)
    suspend fun setLastCloudSyncEpochMs(epochMs: Long)
    suspend fun recordAdImpressionForToday(campaignId: String, dateKey: String) {}
}

interface BusinessRepository {
    fun observeMyBusinesses(uid: String): Flow<List<BusinessProfile>>
    fun observeIsOwnerAdmin(uid: String, email: String?): Flow<Boolean>
    fun observeOwnerAccessState(uid: String, email: String?): Flow<OwnerAccessState> = flowOf(OwnerAccessState.Loading)
    fun observeUserProfile(uid: String): Flow<UserProfileItem?> = flowOf(null)
    fun observeFeatureEntitlement(businessId: String, featureKey: String): Flow<FeatureEntitlementItem?>
    fun observeAllEntitlementsForBusiness(businessId: String): Flow<Map<String, FeatureEntitlementItem>> = flowOf(emptyMap())
    fun observeMyVerificationApplications(businessId: String): Flow<List<VerificationApplicationItem>> = flowOf(emptyList())
    fun observeActiveAnnouncements(): Flow<List<AnnouncementBanner>>
    fun observeOwnerMessages(uid: String, businessType: BusinessType): Flow<List<OwnerMessageItem>> = flowOf(emptyList())
    fun observeNotifications(uid: String): Flow<List<NotificationEventItem>> = flowOf(emptyList())

    suspend fun ensureUserProfileAndAdminBootstrap(uid: String, email: String, displayName: String): Result<Unit>
    suspend fun createBusiness(
        uid: String,
        name: String,
        businessType: BusinessType,
        city: String,
        phone: String,
        category: String,
        catalogSummary: String = "",
        moqText: String = ""
    ): Result<BusinessProfile>
    suspend fun updateBusinessSettings(
        businessId: String,
        name: String,
        city: String,
        phone: String,
        category: String,
        taxRateBps: Int,
        allowNegativeStock: Boolean
    ): Result<Unit>
    suspend fun submitVerificationApplication(
        uid: String,
        business: BusinessProfile,
        ownerName: String,
        phone: String,
        city: String,
        notes: String,
        evidenceUri: String
    ): Result<VerificationApplicationItem> = Result.failure(UnsupportedOperationException())
    suspend fun markOwnerMessageAsRead(uid: String, messageId: String): Result<Unit> = Result.success(Unit)
    suspend fun markNotificationAsRead(uid: String, eventId: String): Result<Unit> = Result.success(Unit)
}

interface OperationsRepository {
    fun observeProducts(businessId: String): Flow<List<ProductItem>>
    fun observeCustomers(businessId: String): Flow<List<CustomerItem>>
    fun observeSuppliers(businessId: String): Flow<List<SupplierItem>>
    fun observeSales(businessId: String): Flow<List<SaleRecord>>
    fun observePurchases(businessId: String): Flow<List<PurchaseRecord>>
    fun observeLedgerEntries(businessId: String): Flow<List<LedgerEntryRecord>>
    fun observeInventoryMovements(businessId: String): Flow<List<InventoryMovementRecord>>
    fun observeExpenses(businessId: String): Flow<List<ExpenseRecord>>
    fun observePendingSyncSummary(businessId: String): Flow<PendingSyncSummary>

    suspend fun saveProduct(userId: String, product: ProductItem): Result<ProductItem>
    suspend fun deleteProduct(userId: String, businessId: String, productId: String): Result<Unit> = Result.success(Unit)
    suspend fun adjustStock(
        userId: String,
        businessId: String,
        productId: String,
        deltaBaseUnits: Long,
        reason: MovementReason,
        note: String
    ): Result<Unit>
    suspend fun commitSale(userId: String, draft: SaleDraft): Result<SaleRecord>
    suspend fun returnSale(userId: String, businessId: String, saleId: String): Result<Unit>
    suspend fun saveCustomer(userId: String, customer: CustomerItem): Result<CustomerItem>
    suspend fun deleteCustomer(userId: String, businessId: String, customerId: String): Result<Unit> = Result.success(Unit)
    suspend fun recordCustomerPayment(
        userId: String,
        businessId: String,
        customerId: String,
        amountPaisa: Long,
        note: String
    ): Result<Unit>
    suspend fun saveSupplier(userId: String, supplier: SupplierItem): Result<SupplierItem>
    suspend fun deleteSupplier(userId: String, businessId: String, supplierId: String): Result<Unit> = Result.success(Unit)
    suspend fun recordSupplierPayment(
        userId: String,
        businessId: String,
        supplierId: String,
        amountPaisa: Long,
        note: String
    ): Result<Unit>
    suspend fun commitPurchase(userId: String, draft: PurchaseDraft): Result<PurchaseRecord>
    suspend fun returnPurchase(userId: String, businessId: String, purchaseId: String): Result<Unit>
    suspend fun recordExpense(
        userId: String,
        businessId: String,
        category: String,
        amountPaisa: Long,
        note: String
    ): Result<Unit>
    suspend fun syncPendingAndPullFromCloud(userId: String, businessId: String): Result<Int>
    suspend fun flushUserLevelOutbox(userId: String): Result<Int> = Result.success(0)
}

interface MarketplaceRepository {
    fun observeApprovedWholesalers(): Flow<List<WholesalerListing>>
    fun observeWholesalerReviews(wholesalerId: String): Flow<List<WholesalerReview>>
    fun observeMyEnquiries(uid: String, isWholesaler: Boolean): Flow<List<EnquiryItem>>
    fun observeMyPromotions(uid: String): Flow<List<PromotionItem>>
    fun observeActivePromotions(): Flow<List<PromotionItem>>
    fun observePlatformSettings(): Flow<PlatformSettings>
    fun observeDeliverableAdCampaigns(): Flow<List<AdCampaignItem>> = flowOf(emptyList())
    fun observeMyAdCampaigns(uid: String): Flow<List<AdCampaignItem>> = flowOf(emptyList())
    fun observeMySponsorApplications(uid: String): Flow<List<SponsorApplicationItem>> = flowOf(emptyList())

    suspend fun submitWholesalerReview(
        wholesaler: WholesalerListing,
        reviewerUid: String,
        reviewerName: String,
        stars: Int,
        comment: String
    ): Result<Unit>
    suspend fun submitEnquiry(
        retailerUid: String,
        retailerBusinessId: String,
        retailerName: String,
        wholesaler: WholesalerListing,
        requestedItems: String,
        message: String
    ): Result<Unit>
    suspend fun respondToEnquiry(
        enquiryId: String,
        quoteSummary: String,
        quoteAmountPaisa: Long
    ): Result<Unit>
    suspend fun submitPromotionRequest(
        promoType: PromoType,
        business: BusinessProfile,
        headline: String,
        description: String,
        targetCity: String,
        audience: String,
        amountPaisa: Long,
        paymentRef: String
    ): Result<Unit>

    suspend fun submitSponsorApplication(
        applicantUid: String,
        business: BusinessProfile?,
        contactName: String,
        contactPhone: String,
        city: String,
        category: String,
        packageTier: String,
        headline: String,
        message: String,
        targetPlacement: AdPlacement,
        budgetPaisa: Long
    ): Result<SponsorApplicationItem> = Result.failure(UnsupportedOperationException())

    suspend fun submitAdCampaignRequest(
        business: BusinessProfile,
        sponsorApplicationId: String,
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
        amountPaisa: Long,
        paymentRef: String
    ): Result<AdCampaignItem> = Result.failure(UnsupportedOperationException())

    suspend fun editAdCampaign(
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
    ): Result<Unit> = Result.success(Unit)

    suspend fun updateOwnAdCampaignStatus(
        campaign: AdCampaignItem,
        newStatus: AdCampaignStatus
    ): Result<Unit> = Result.success(Unit)

    suspend fun recordAdImpression(campaignId: String): Result<Unit> = Result.success(Unit)
    suspend fun recordAdClick(campaignId: String): Result<Unit> = Result.success(Unit)
}

interface SupportRepository {
    fun observeMySupportTickets(userId: String): Flow<List<SupportTicketItem>>
    suspend fun submitSupportTicket(
        userId: String,
        businessId: String,
        businessName: String,
        ticketType: TicketType,
        featureKey: String,
        subject: String,
        message: String
    ): Result<Unit>

    suspend fun submitSupportTicketWithIdentity(
        userId: String,
        businessId: String,
        businessName: String,
        profileId: String,
        accountType: String,
        ticketType: TicketType,
        featureKey: String,
        subject: String,
        message: String
    ): Result<Unit> = submitSupportTicket(userId, businessId, businessName, ticketType, featureKey, subject, message)
}

interface OwnerAdminRepository {
    fun observeAllBusinesses(): Flow<List<BusinessProfile>>
    fun observeAllWholesalers(): Flow<List<WholesalerListing>>
    fun observeAllPromotions(): Flow<List<PromotionItem>>
    fun observeAllAnnouncements(): Flow<List<AnnouncementBanner>>
    fun observeAllTickets(): Flow<List<SupportTicketItem>>
    fun observeAuditLogs(): Flow<List<OwnerAuditEntry>>
    fun observeAllSponsorApplications(): Flow<List<SponsorApplicationItem>> = flowOf(emptyList())
    fun observeAllAdCampaigns(): Flow<List<AdCampaignItem>> = flowOf(emptyList())
    fun observeAllAdPayments(): Flow<List<AdPaymentRecord>> = flowOf(emptyList())
    fun observeAllOwnerMessages(): Flow<List<OwnerMessageItem>> = flowOf(emptyList())
    fun observePlatformConfigHistory(): Flow<List<PlatformConfigSnapshot>> = flowOf(emptyList())
    fun observeAllVerificationApplications(): Flow<List<VerificationApplicationItem>> = flowOf(emptyList())
    fun observeAllWholesalerApprovals(): Flow<List<WholesalerApprovalRecord>> = flowOf(emptyList())
    fun observeAllWholesalerPayments(): Flow<List<WholesalerPaymentRecord>> = flowOf(emptyList())
    fun observeOwnerStreamErrors(): Flow<String> = emptyFlow()

    suspend fun updateBusinessApprovalOrStatus(
        actorUid: String,
        actorEmail: String,
        business: BusinessProfile,
        newStatus: BusinessStatus,
        reason: String
    ): Result<Unit>
    suspend fun setFeatureEntitlement(
        actorUid: String,
        actorEmail: String,
        business: BusinessProfile,
        featureKey: String,
        enabled: Boolean,
        note: String
    ): Result<Unit>
    suspend fun verifyPromotionRequest(
        actorUid: String,
        actorEmail: String,
        promotion: PromotionItem,
        newStatus: PromoStatus,
        durationDays: Int,
        reason: String
    ): Result<Unit>
    suspend fun updateWholesalerSubscription(
        actorUid: String,
        actorEmail: String,
        business: BusinessProfile,
        status: SubscriptionStatus,
        durationDays: Int,
        reason: String
    ): Result<Unit>
    suspend fun publishAnnouncement(
        actorUid: String,
        actorEmail: String,
        title: String,
        message: String,
        audience: AnnouncementAudience,
        durationDays: Int
    ): Result<Unit>
    suspend fun withdrawAnnouncement(
        actorUid: String,
        actorEmail: String,
        announcementId: String,
        reason: String
    ): Result<Unit>
    suspend fun replyToTicket(
        actorUid: String,
        actorEmail: String,
        ticketId: String,
        reply: String
    ): Result<Unit>
    suspend fun updatePlatformSettings(
        actorUid: String,
        actorEmail: String,
        settings: PlatformSettings
    ): Result<Unit>

    suspend fun sendOwnerMessage(
        actorUid: String,
        actorEmail: String,
        recipientUid: String,
        recipientScope: String,
        title: String,
        messageText: String,
        expiresAfterDays: Int = 3
    ): Result<Unit> = Result.success(Unit)

    suspend fun reviewSponsorApplication(
        actorUid: String,
        actorEmail: String,
        application: SponsorApplicationItem,
        newState: SponsorLifecycleState,
        ownerNote: String
    ): Result<Unit> = Result.success(Unit)

    suspend fun reviewAdCampaign(
        actorUid: String,
        actorEmail: String,
        campaign: AdCampaignItem,
        approvalStatus: String,
        reason: String
    ): Result<Unit> = Result.success(Unit)

    suspend fun confirmAdManualCashPayment(
        actorUid: String,
        actorEmail: String,
        campaign: AdCampaignItem,
        amountPaisa: Long,
        paymentRef: String,
        note: String
    ): Result<AdPaymentRecord> = Result.failure(UnsupportedOperationException())

    suspend fun configureAndScheduleAdCampaign(
        actorUid: String,
        actorEmail: String,
        campaignId: String,
        placement: AdPlacement,
        format: AdFormat,
        startAtEpochMs: Long,
        expiresAtEpochMs: Long,
        dailyStartMinute: Int,
        dailyEndMinute: Int,
        timezoneId: String,
        audience: String,
        priority: Int,
        maxDailyFrequency: Int,
        targetCity: String,
        newStatus: AdCampaignStatus
    ): Result<Unit> = Result.success(Unit)

    suspend fun rollbackPlatformSettings(
        actorUid: String,
        actorEmail: String,
        targetVersion: Long
    ): Result<PlatformSettings> = Result.failure(UnsupportedOperationException())

    suspend fun searchOwnerProfiles(
        query: String,
        typeFilter: String = "ALL",
        statusFilter: String = "ALL"
    ): Result<List<OwnerProfileSearchResult>> = Result.success(emptyList())

    suspend fun inspectBusinessProfileBundle(
        business: BusinessProfile
    ): Result<OwnerProfileSearchResult> = Result.success(OwnerProfileSearchResult(business = business))

    suspend fun reviewVerificationStatus(
        actorUid: String,
        actorEmail: String,
        business: BusinessProfile,
        decision: VerificationStatus,
        reason: String,
        unlockAllFeatures: Boolean = (decision == VerificationStatus.VERIFIED),
        applicationId: String = ""
    ): Result<Unit> = Result.success(Unit)

    suspend fun setFeatureEntitlementWithExpiry(
        actorUid: String,
        actorEmail: String,
        business: BusinessProfile,
        featureKey: String,
        enabled: Boolean,
        expiresAtEpochMs: Long,
        note: String
    ): Result<Unit> = setFeatureEntitlement(actorUid, actorEmail, business, featureKey, enabled, note)

    suspend fun recordWholesalerFeePayment(
        actorUid: String,
        actorEmail: String,
        business: BusinessProfile,
        amountPaisa: Long,
        paymentMethod: String,
        paymentRef: String,
        periodDays: Int,
        note: String
    ): Result<WholesalerPaymentRecord> = Result.failure(UnsupportedOperationException())

    suspend fun resolveTicketStatus(
        actorUid: String,
        actorEmail: String,
        ticketId: String,
        newStatus: com.example.domain.model.TicketStatus,
        reply: String
    ): Result<Unit> = replyToTicket(actorUid, actorEmail, ticketId, reply)
}
