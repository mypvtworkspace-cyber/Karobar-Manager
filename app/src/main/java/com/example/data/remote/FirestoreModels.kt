package com.example.data.remote

import androidx.annotation.Keep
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
import com.example.domain.model.CustomerItem
import com.example.domain.model.EnquiryItem
import com.example.domain.model.EnquiryStatus
import com.example.domain.model.ExpenseRecord
import com.example.domain.model.FeatureEntitlementItem
import com.example.domain.model.InventoryMovementRecord
import com.example.domain.model.LedgerEntryRecord
import com.example.domain.model.LedgerEntryType
import com.example.domain.model.MessageReadStatus
import com.example.domain.model.MovementReason
import com.example.domain.model.NotificationEventItem
import com.example.domain.model.OwnerAuditEntry
import com.example.domain.model.OwnerMessageItem
import com.example.domain.model.PartyType
import com.example.domain.model.PaymentMethod
import com.example.domain.model.PlatformSettings
import com.example.domain.model.ProductItem
import com.example.domain.model.PromoStatus
import com.example.domain.model.PromoType
import com.example.domain.model.PromotionItem
import com.example.domain.model.PurchaseRecord
import com.example.domain.model.PurchaseStatus
import com.example.domain.model.RegistrationState
import com.example.domain.model.SaleRecord
import com.example.domain.model.SaleStatus
import com.example.domain.model.SponsorApplicationItem
import com.example.domain.model.SponsorLifecycleState
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.SupplierItem
import com.example.domain.model.SupportTicketItem
import com.example.domain.model.SyncStatus
import com.example.domain.model.TicketStatus
import com.example.domain.model.TicketType
import com.example.domain.model.UserProfileItem
import com.example.domain.model.VerificationApplicationItem
import com.example.domain.model.VerificationStatus
import com.example.domain.model.WholesalerApprovalRecord
import com.example.domain.model.WholesalerListing
import com.example.domain.model.WholesalerPaymentRecord
import com.example.domain.model.WholesalerReview
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class FsUserProfile(
    @DocumentId val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val activeBusinessId: String = "",
    val preferredLanguage: String = "en",
    val registrationState: String = RegistrationState.USER_PROFILE_PENDING.name,
    val primaryProfileId: String = "",
    val phone: String = "",
    val createdAtEpochMs: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(isOwnerAdminCached: Boolean = false): UserProfileItem = UserProfileItem(
        uid = uid,
        email = email,
        displayName = displayName,
        activeBusinessId = activeBusinessId,
        preferredLanguage = preferredLanguage,
        registrationState = RegistrationState.fromRaw(registrationState),
        isOwnerAdminCached = isOwnerAdminCached,
        updatedAtEpochMs = updatedAt?.toDate()?.time ?: 0L,
        primaryProfileId = primaryProfileId,
        phone = phone,
        createdAtEpochMs = createdAtEpochMs
    )
}

@Keep
@IgnoreExtraProperties
data class FsBusiness(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val businessType: String = "RETAILER",
    val status: String = "ACTIVE",
    val city: String = "",
    val phone: String = "",
    val category: String = "",
    val taxRateBps: Long = 0L,
    val allowNegativeStock: Boolean = false,
    val subscriptionStatus: String = "NONE",
    val subscriptionExpiresAtEpochMs: Long = 0L,
    val statusReason: String? = null,
    val profileId: String = "",
    val ownerName: String = "",
    val ownerEmail: String = "",
    val verificationStatus: String = "PENDING",
    val verificationUpdatedAtEpochMs: Long = 0L,
    val verificationNote: String? = null,
    val ownerFeaturesUnlocked: Boolean = false,
    val createdAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): BusinessProfile = BusinessProfile(
        id = id,
        ownerUid = ownerUid,
        name = name,
        businessType = BusinessType.fromRaw(businessType),
        status = BusinessStatus.fromRaw(status),
        city = city,
        phone = phone,
        category = category,
        taxRateBps = taxRateBps.toInt(),
        allowNegativeStock = allowNegativeStock,
        subscriptionStatus = SubscriptionStatus.fromRaw(subscriptionStatus),
        subscriptionExpiresAtEpochMs = subscriptionExpiresAtEpochMs,
        statusReason = statusReason.orEmpty(),
        createdAtEpochMs = createdAt?.toDate()?.time ?: createdAtEpochMs,
        profileId = profileId,
        ownerName = ownerName,
        ownerEmail = ownerEmail,
        verificationStatus = VerificationStatus.fromRaw(verificationStatus),
        verificationUpdatedAtEpochMs = verificationUpdatedAtEpochMs,
        verificationNote = verificationNote.orEmpty(),
        ownerFeaturesUnlocked = ownerFeaturesUnlocked
    )
}

@Keep
@IgnoreExtraProperties
data class FsFeatureEntitlement(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerUid: String = "",
    val featureKey: String = "",
    val enabled: Boolean = false,
    val grantedByUid: String = "",
    val note: String? = null,
    val expiresAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): FeatureEntitlementItem = FeatureEntitlementItem(
        businessId = businessId,
        ownerUid = ownerUid,
        featureKey = featureKey,
        enabled = enabled,
        grantedByUid = grantedByUid,
        note = note.orEmpty(),
        expiresAtEpochMs = expiresAtEpochMs,
        updatedAtEpochMs = updatedAt?.toDate()?.time ?: 0L
    )
}

@Keep
@IgnoreExtraProperties
data class FsPublicWholesaler(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val city: String = "",
    val category: String = "",
    val approvalStatus: String = "PENDING_APPROVAL",
    val catalogSummary: String = "",
    val moqText: String = "",
    val ratingAvg: Double = 0.0,
    val ratingCount: Long = 0L,
    val ratingSum: Long = 0L,
    val sponsoredUntilEpochMs: Long = 0L,
    val profileId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): WholesalerListing = WholesalerListing(
        businessId = businessId.ifBlank { id },
        ownerUid = ownerUid,
        name = name,
        city = city,
        category = category,
        approvalStatus = BusinessStatus.fromRaw(approvalStatus),
        catalogSummary = catalogSummary,
        moqText = moqText,
        ratingAvg = ratingAvg,
        ratingCount = ratingCount.toInt(),
        sponsoredUntilEpochMs = sponsoredUntilEpochMs,
        profileId = profileId
    )
}

@Keep
@IgnoreExtraProperties
data class FsVerificationApplication(
    @DocumentId val applicationId: String = "",
    val businessId: String = "",
    val profileId: String = "",
    val applicantUid: String = "",
    val businessType: String = "",
    val accountType: String = "",
    val businessName: String = "",
    val ownerName: String = "",
    val ownerEmail: String = "",
    val phone: String = "",
    val city: String = "",
    val evidenceNote: String = "",
    val notes: String = "",
    val evidenceUri: String = "",
    val status: String = "PENDING",
    val reviewNote: String? = null,
    val reviewReason: String? = null,
    val reviewerUid: String? = null,
    val reviewedByUid: String? = null,
    val submittedAtEpochMs: Long = 0L,
    val reviewedAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L
) {
    fun toDomain(): VerificationApplicationItem {
        val resolvedType = businessType.ifBlank { accountType }.ifBlank { "RETAILER" }
        val resolvedNotes = evidenceNote.ifBlank { notes }
        val resolvedReviewNote = (reviewNote ?: reviewReason).orEmpty()
        val resolvedReviewerUid = (reviewerUid ?: reviewedByUid).orEmpty()
        val resolvedUpdatedMs = when {
            updatedAtEpochMs > 0L -> updatedAtEpochMs
            reviewedAtEpochMs > 0L -> reviewedAtEpochMs
            else -> submittedAtEpochMs
        }
        return VerificationApplicationItem(
            applicationId = applicationId,
            businessId = businessId,
            profileId = profileId,
            applicantUid = applicantUid,
            accountType = BusinessType.fromRaw(resolvedType),
            businessName = businessName,
            ownerName = ownerName,
            phone = phone,
            city = city,
            notes = resolvedNotes,
            evidenceUri = evidenceUri,
            status = VerificationStatus.fromRaw(status),
            reviewReason = resolvedReviewNote,
            reviewedByUid = resolvedReviewerUid,
            submittedAtEpochMs = submittedAtEpochMs,
            updatedAtEpochMs = resolvedUpdatedMs,
            syncStatus = SyncStatus.SYNCED
        )
    }
}

@Keep
@IgnoreExtraProperties
data class FsWholesalerApproval(
    @DocumentId val recordId: String = "",
    val businessId: String = "",
    val profileId: String = "",
    val ownerUid: String = "",
    val businessName: String = "",
    val previousStatus: String = "",
    val newStatus: String = "",
    val decision: String = "",
    val reason: String = "",
    val actorUid: String = "",
    val decidedByUid: String = "",
    val actorEmail: String = "",
    val decidedByEmail: String = "",
    val createdAtEpochMs: Long = 0L
) {
    fun toDomain(): WholesalerApprovalRecord = WholesalerApprovalRecord(
        recordId = recordId,
        businessId = businessId,
        profileId = profileId,
        decision = newStatus.ifBlank { decision },
        reason = reason,
        decidedByUid = actorUid.ifBlank { decidedByUid },
        decidedByEmail = actorEmail.ifBlank { decidedByEmail },
        createdAtEpochMs = createdAtEpochMs
    )
}

@Keep
@IgnoreExtraProperties
data class FsWholesalerPayment(
    @DocumentId val paymentId: String = "",
    val businessId: String = "",
    val profileId: String = "",
    val ownerUid: String = "",
    val amountPaisa: Long = 0L,
    val paymentMethod: String = "CASH",
    val paymentRef: String = "",
    val periodDays: Long = 30L,
    val expiresAtEpochMs: Long = 0L,
    val receivedByUid: String = "",
    val confirmedAtEpochMs: Long = 0L,
    val note: String? = null
) {
    fun toDomain(): WholesalerPaymentRecord = WholesalerPaymentRecord(
        paymentId = paymentId,
        businessId = businessId,
        profileId = profileId,
        ownerUid = ownerUid,
        amountPaisa = amountPaisa,
        paymentMethod = paymentMethod,
        paymentRef = paymentRef,
        periodDays = periodDays.toInt().coerceAtLeast(1),
        expiresAtEpochMs = expiresAtEpochMs,
        receivedByUid = receivedByUid,
        confirmedAtEpochMs = confirmedAtEpochMs,
        note = note.orEmpty()
    )
}

@Keep
@IgnoreExtraProperties
data class FsWholesalerRating(
    @DocumentId val id: String = "",
    val wholesalerId: String = "",
    val reviewerUid: String = "",
    val reviewerName: String = "",
    val stars: Long = 5L,
    val comment: String = "",
    val reported: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): WholesalerReview = WholesalerReview(
        id = id,
        wholesalerId = wholesalerId,
        reviewerUid = reviewerUid,
        reviewerName = reviewerName,
        stars = stars.toInt().coerceIn(1, 5),
        comment = comment,
        reported = reported,
        createdAtEpochMs = createdAt?.toDate()?.time ?: 0L
    )
}

@Keep
@IgnoreExtraProperties
data class FsAnnouncement(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val audience: String = "ALL",
    val status: String = "ACTIVE",
    val publishedAtEpochMs: Long = 0L,
    val expiresAtEpochMs: Long = 0L,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): AnnouncementBanner = AnnouncementBanner(
        id = id,
        title = title,
        message = message,
        audience = AnnouncementAudience.fromRaw(audience),
        status = AnnouncementStatus.fromRaw(status),
        publishedAtEpochMs = publishedAtEpochMs,
        expiresAtEpochMs = expiresAtEpochMs,
        createdByUid = createdByUid
    )
}

@Keep
@IgnoreExtraProperties
data class FsPromotion(
    @DocumentId val id: String = "",
    val promoType: String = "ADVERTISEMENT",
    val businessId: String = "",
    val ownerUid: String = "",
    val businessName: String = "",
    val headline: String = "",
    val description: String = "",
    val targetCity: String = "",
    val audience: String = "ALL",
    val amountPaisa: Long = 0L,
    val paymentRef: String = "",
    val status: String = "PENDING_PAYMENT_VERIFICATION",
    val startAtEpochMs: Long = 0L,
    val expiresAtEpochMs: Long = 0L,
    val reviewReason: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): PromotionItem = PromotionItem(
        id = id,
        promoType = PromoType.fromRaw(promoType),
        businessId = businessId,
        ownerUid = ownerUid,
        businessName = businessName,
        headline = headline,
        description = description,
        targetCity = targetCity,
        audience = audience,
        amountPaisa = amountPaisa,
        paymentRef = paymentRef,
        status = PromoStatus.fromRaw(status),
        startAtEpochMs = startAtEpochMs,
        expiresAtEpochMs = expiresAtEpochMs,
        reviewReason = reviewReason.orEmpty(),
        createdAtEpochMs = createdAt?.toDate()?.time ?: 0L
    )
}

@Keep
@IgnoreExtraProperties
data class FsEnquiry(
    @DocumentId val id: String = "",
    val retailerUid: String = "",
    val retailerBusinessId: String = "",
    val retailerName: String = "",
    val wholesalerBusinessId: String = "",
    val wholesalerOwnerUid: String = "",
    val wholesalerName: String = "",
    val requestedItems: String = "",
    val message: String = "",
    val status: String = "OPEN",
    val quoteSummary: String? = null,
    val quoteAmountPaisa: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): EnquiryItem = EnquiryItem(
        id = id,
        retailerUid = retailerUid,
        retailerBusinessId = retailerBusinessId,
        retailerName = retailerName,
        wholesalerBusinessId = wholesalerBusinessId,
        wholesalerOwnerUid = wholesalerOwnerUid,
        wholesalerName = wholesalerName,
        requestedItems = requestedItems,
        message = message,
        status = EnquiryStatus.fromRaw(status),
        quoteSummary = quoteSummary.orEmpty(),
        quoteAmountPaisa = quoteAmountPaisa,
        createdAtEpochMs = createdAt?.toDate()?.time ?: 0L
    )
}

@Keep
@IgnoreExtraProperties
data class FsSupportTicket(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessId: String = "",
    val businessName: String = "",
    val profileId: String = "",
    val accountType: String = "",
    val ticketType: String = "SUPPORT",
    val featureKey: String? = null,
    val subject: String = "",
    val message: String = "",
    val status: String = "OPEN",
    val ownerReply: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): SupportTicketItem = SupportTicketItem(
        id = id,
        userId = userId,
        businessId = businessId,
        businessName = businessName,
        ticketType = TicketType.fromRaw(ticketType),
        featureKey = featureKey.orEmpty(),
        subject = subject,
        message = message,
        status = TicketStatus.fromRaw(status),
        ownerReply = ownerReply.orEmpty(),
        createdAtEpochMs = createdAt?.toDate()?.time ?: 0L,
        syncStatus = SyncStatus.SYNCED,
        profileId = profileId,
        accountType = accountType
    )
}

@Keep
@IgnoreExtraProperties
data class FsOwnerAuditLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val profileId: String = "",
    val reason: String = "",
    val createdAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toDomain(): OwnerAuditEntry = OwnerAuditEntry(
        id = id,
        actorUid = actorUid,
        actorEmail = actorEmail,
        action = action,
        targetType = targetType,
        targetId = targetId,
        reason = reason,
        createdAtEpochMs = createdAtEpochMs,
        profileId = profileId
    )
}

@Keep
@IgnoreExtraProperties
data class FsPlatformConfig(
    @DocumentId val id: String = "",
    val monthlySubscriptionFeePaisa: Long = 250000L,
    val sponsorshipFeePaisa: Long = 500000L,
    val advertisementFeePaisa: Long = 350000L,
    val announcementDefaultDays: Long = 3L,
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
    val maxAdDurationDays: Long = 90L,
    val offlineSyncIntervalMinutes: Long = 15L,
    val syncBatchLimit: Long = 50L,
    val aiAdvisorEnabled: Boolean = true,
    val customerInsightsGateEnabled: Boolean = true,
    val updatedByUid: String = "",
    val updatedAtEpochMs: Long = 0L,
    val retailerRequireVerification: Boolean = true,
    val wholesalerRequireVerification: Boolean = true,
    val ownerSupportPhone: String = "",
    val ownerSupportWhatsApp: String = "",
    val ownerSupportEmail: String = "mypvtworkspace@gmail.com",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): PlatformSettings = PlatformSettings(
        monthlySubscriptionFeePaisa = monthlySubscriptionFeePaisa,
        sponsorshipFeePaisa = sponsorshipFeePaisa,
        advertisementFeePaisa = advertisementFeePaisa,
        announcementDefaultDays = announcementDefaultDays.toInt().coerceIn(1, 3),
        configurationVersion = configurationVersion.coerceAtLeast(1L),
        registrationEnabled = registrationEnabled,
        retailerEnabled = retailerEnabled,
        wholesalerSignupEnabled = wholesalerSignupEnabled,
        sponsorshipEnabled = sponsorshipEnabled,
        adsEnabled = adsEnabled,
        retailerBannerPlacementEnabled = retailerBannerPlacementEnabled,
        discoverPlacementEnabled = discoverPlacementEnabled,
        bestWholesalersPlacementEnabled = bestWholesalersPlacementEnabled,
        allowedAdFormats = allowedAdFormats.ifEmpty { listOf("BANNER", "VIDEO", "PROMO_CARD") },
        defaultTimezoneId = defaultTimezoneId.ifBlank { "Asia/Karachi" },
        maxAdDurationDays = maxAdDurationDays.toInt().coerceIn(1, 365),
        offlineSyncIntervalMinutes = offlineSyncIntervalMinutes.toInt().coerceIn(5, 180),
        syncBatchLimit = syncBatchLimit.toInt().coerceIn(10, 200),
        aiAdvisorEnabled = aiAdvisorEnabled,
        customerInsightsGateEnabled = customerInsightsGateEnabled,
        updatedByUid = updatedByUid,
        updatedAtEpochMs = updatedAt?.toDate()?.time ?: updatedAtEpochMs,
        retailerRequireVerification = retailerRequireVerification,
        wholesalerRequireVerification = wholesalerRequireVerification,
        ownerSupportPhone = ownerSupportPhone,
        ownerSupportWhatsApp = ownerSupportWhatsApp,
        ownerSupportEmail = ownerSupportEmail.ifBlank { "mypvtworkspace@gmail.com" }
    )
}

@Keep
@IgnoreExtraProperties
data class FsOwnerMessage(
    @DocumentId val messageId: String = "",
    val senderId: String = "",
    val recipientUid: String = "",
    val recipientScope: String = "ALL",
    val title: String = "",
    val messageText: String = "",
    val createdAtEpochMs: Long = 0L,
    val expiresAtEpochMs: Long = 0L,
    val readStatus: String = "UNREAD",
    val readAtEpochMs: Long = 0L,
    val deliveryStatus: String = "SENT",
    val deletedAtEpochMs: Long = 0L,
    val deletionReason: String? = null
) {
    fun toDomain(): OwnerMessageItem = OwnerMessageItem(
        messageId = messageId,
        senderId = senderId,
        recipientUid = recipientUid,
        recipientScope = recipientScope,
        title = title,
        messageText = messageText,
        createdAtEpochMs = createdAtEpochMs,
        expiresAtEpochMs = expiresAtEpochMs,
        readStatus = MessageReadStatus.fromRaw(readStatus),
        readAtEpochMs = readAtEpochMs,
        deliveryStatus = deliveryStatus,
        deletedAtEpochMs = deletedAtEpochMs,
        deletionReason = deletionReason.orEmpty(),
        syncStatus = SyncStatus.SYNCED
    )
}

@Keep
@IgnoreExtraProperties
data class FsMessageReceipt(
    @DocumentId val docId: String = "",
    val messageId: String = "",
    val userId: String = "",
    val readStatus: String = "READ",
    val readAtEpochMs: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FsNotificationEvent(
    @DocumentId val eventId: String = "",
    val recipientUid: String = "",
    val category: String = "",
    val title: String = "",
    val body: String = "",
    val targetRoute: String = "",
    val dedupKey: String = "",
    val readAtEpochMs: Long = 0L,
    val deliveryStatus: String = "DELIVERED",
    val createdAtEpochMs: Long = 0L
) {
    fun toDomain(): NotificationEventItem = NotificationEventItem(
        eventId = eventId,
        recipientUid = recipientUid,
        category = category,
        title = title,
        body = body,
        targetRoute = targetRoute,
        dedupKey = dedupKey.ifBlank { eventId },
        readAtEpochMs = readAtEpochMs,
        deliveryStatus = deliveryStatus,
        createdAtEpochMs = createdAtEpochMs
    )
}

@Keep
@IgnoreExtraProperties
data class FsSponsorApplication(
    @DocumentId val applicationId: String = "",
    val applicantUid: String = "",
    val businessId: String = "",
    val businessName: String = "",
    val contactName: String = "",
    val contactPhone: String = "",
    val city: String = "",
    val category: String = "",
    val packageTier: String = "STANDARD",
    val headline: String = "",
    val message: String = "",
    val targetPlacement: String = AdPlacement.RETAILER_DASHBOARD_BANNER.name,
    val budgetPaisa: Long = 0L,
    val state: String = SponsorLifecycleState.SPONSOR_APPLICATION_SUBMITTED.name,
    val ownerNote: String? = null,
    val paymentReceiptId: String? = null,
    val campaignId: String? = null,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L
) {
    fun toDomain(): SponsorApplicationItem = SponsorApplicationItem(
        applicationId = applicationId,
        applicantUid = applicantUid,
        businessId = businessId,
        businessName = businessName,
        contactName = contactName,
        contactPhone = contactPhone,
        city = city,
        category = category,
        packageTier = packageTier,
        headline = headline,
        message = message,
        targetPlacement = AdPlacement.fromRaw(targetPlacement),
        budgetPaisa = budgetPaisa,
        state = SponsorLifecycleState.fromRaw(state),
        ownerNote = ownerNote.orEmpty(),
        paymentReceiptId = paymentReceiptId.orEmpty(),
        campaignId = campaignId.orEmpty(),
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        syncStatus = SyncStatus.SYNCED
    )
}

@Keep
@IgnoreExtraProperties
data class FsAdCampaign(
    @DocumentId val campaignId: String = "",
    val businessId: String = "",
    val ownerUid: String = "",
    val businessName: String = "",
    val sponsorApplicationId: String = "",
    val format: String = AdFormat.PROMO_CARD.name,
    val placement: String = AdPlacement.RETAILER_DASHBOARD_BANNER.name,
    val headline: String = "",
    val description: String = "",
    val mediaUrl: String = "",
    val thumbnailUrl: String = "",
    val mediaDurationSec: Long = 0L,
    val ctaAction: String = AdCtaAction.LEARN_MORE.name,
    val destinationUrl: String = "",
    val targetCity: String = "All",
    val audience: String = "ALL",
    val amountPaisa: Long = 0L,
    val paymentRef: String = "",
    val approvalStatus: String = "PENDING_REVIEW",
    val paymentConfirmed: Boolean = false,
    val paymentReceiptId: String = "",
    val status: String = AdCampaignStatus.PENDING_OWNER_REVIEW.name,
    val startAtEpochMs: Long = 0L,
    val expiresAtEpochMs: Long = 0L,
    val dailyStartMinute: Long = 0L,
    val dailyEndMinute: Long = 1439L,
    val timezoneId: String = "Asia/Karachi",
    val priority: Long = 5L,
    val maxDailyFrequency: Long = 10L,
    val impressionsCount: Long = 0L,
    val clicksCount: Long = 0L,
    val reviewReason: String? = null,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L
) {
    fun toDomain(): AdCampaignItem = AdCampaignItem(
        campaignId = campaignId,
        businessId = businessId,
        ownerUid = ownerUid,
        businessName = businessName,
        sponsorApplicationId = sponsorApplicationId,
        format = AdFormat.fromRaw(format),
        placement = AdPlacement.fromRaw(placement),
        headline = headline,
        description = description,
        mediaUrl = mediaUrl,
        thumbnailUrl = thumbnailUrl,
        mediaDurationSec = mediaDurationSec.toInt(),
        ctaAction = AdCtaAction.fromRaw(ctaAction),
        destinationUrl = destinationUrl,
        targetCity = targetCity,
        audience = audience,
        amountPaisa = amountPaisa,
        paymentRef = paymentRef,
        approvalStatus = approvalStatus,
        paymentConfirmed = paymentConfirmed,
        paymentReceiptId = paymentReceiptId,
        status = AdCampaignStatus.fromRaw(status),
        startAtEpochMs = startAtEpochMs,
        expiresAtEpochMs = expiresAtEpochMs,
        dailyStartMinute = dailyStartMinute.toInt().coerceIn(0, 1439),
        dailyEndMinute = dailyEndMinute.toInt().coerceIn(0, 1439),
        timezoneId = timezoneId.ifBlank { "Asia/Karachi" },
        priority = priority.toInt().coerceIn(1, 10),
        maxDailyFrequency = maxDailyFrequency.toInt().coerceAtLeast(1),
        impressionsCount = impressionsCount,
        clicksCount = clicksCount,
        reviewReason = reviewReason.orEmpty(),
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        syncStatus = SyncStatus.SYNCED
    )
}

@Keep
@IgnoreExtraProperties
data class FsAdPayment(
    @DocumentId val paymentId: String = "",
    val campaignId: String = "",
    val applicationId: String = "",
    val businessId: String = "",
    val payerUid: String = "",
    val businessName: String = "",
    val amountPaisa: Long = 0L,
    val paymentMethod: String = "CASH",
    val paymentRef: String = "",
    val receivedByUid: String = "",
    val confirmedAtEpochMs: Long = 0L,
    val note: String? = null
) {
    fun toDomain(): AdPaymentRecord = AdPaymentRecord(
        paymentId = paymentId,
        campaignId = campaignId,
        applicationId = applicationId,
        businessId = businessId,
        payerUid = payerUid,
        businessName = businessName,
        amountPaisa = amountPaisa,
        paymentMethod = paymentMethod,
        paymentRef = paymentRef,
        receivedByUid = receivedByUid,
        confirmedAtEpochMs = confirmedAtEpochMs,
        note = note.orEmpty()
    )
}

@Keep
@IgnoreExtraProperties
data class FsProduct(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessId: String = "",
    val name: String = "",
    val category: String = "",
    val sku: String? = null,
    val baseUnit: String = "Piece",
    val packUnit: String? = null,
    val packToBaseMultiplier: Long = 1L,
    val costPricePaisa: Long = 0L,
    val sellingPricePaisa: Long = 0L,
    val stockBaseUnits: Long = 0L,
    val lowStockThreshold: Long = 5L,
    val photoUri: String = "",
    val isDeleted: Boolean = false,
    val deletedAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): ProductItem = ProductItem(
        id = id,
        userId = userId,
        businessId = businessId,
        name = name,
        category = category,
        sku = sku.orEmpty(),
        baseUnit = baseUnit,
        packUnit = packUnit.orEmpty(),
        packToBaseMultiplier = packToBaseMultiplier.toInt().coerceAtLeast(1),
        costPricePaisa = costPricePaisa,
        sellingPricePaisa = sellingPricePaisa,
        stockBaseUnits = stockBaseUnits,
        lowStockThreshold = lowStockThreshold,
        photoUri = photoUri,
        syncStatus = SyncStatus.SYNCED
    )
}

@Keep
@IgnoreExtraProperties
data class FsCustomer(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessId: String = "",
    val name: String = "",
    val phone: String = "",
    val balancePaisa: Long = 0L,
    val totalSpendPaisa: Long = 0L,
    val visitCount: Long = 0L,
    val onTimePayments: Long = 0L,
    val isDeleted: Boolean = false,
    val deletedAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): CustomerItem = CustomerItem(
        id = id,
        userId = userId,
        businessId = businessId,
        name = name,
        phone = phone,
        balancePaisa = balancePaisa,
        totalSpendPaisa = totalSpendPaisa,
        visitCount = visitCount.toInt(),
        onTimePayments = onTimePayments.toInt(),
        syncStatus = SyncStatus.SYNCED
    )
}

@Keep
@IgnoreExtraProperties
data class FsSupplier(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessId: String = "",
    val name: String = "",
    val phone: String = "",
    val payablePaisa: Long = 0L,
    val isDeleted: Boolean = false,
    val deletedAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): SupplierItem = SupplierItem(
        id = id,
        userId = userId,
        businessId = businessId,
        name = name,
        phone = phone,
        payablePaisa = payablePaisa,
        syncStatus = SyncStatus.SYNCED
    )
}

@Keep
@IgnoreExtraProperties
data class FsSale(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessId: String = "",
    val clientRequestId: String = "",
    val customerId: String? = null,
    val customerName: String = "",
    val subtotalPaisa: Long = 0L,
    val discountPaisa: Long = 0L,
    val taxPaisa: Long = 0L,
    val totalPaisa: Long = 0L,
    val cogsPaisa: Long = 0L,
    val cashPaidPaisa: Long = 0L,
    val digitalPaidPaisa: Long = 0L,
    val creditPaisa: Long = 0L,
    val paymentMethod: String = "CASH",
    val status: String = "COMPLETED",
    val itemsSummary: String = "",
    val createdAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): SaleRecord = SaleRecord(
        id = id,
        businessId = businessId,
        clientRequestId = clientRequestId,
        customerId = customerId,
        customerName = customerName,
        subtotalPaisa = subtotalPaisa,
        discountPaisa = discountPaisa,
        taxPaisa = taxPaisa,
        totalPaisa = totalPaisa,
        cogsPaisa = cogsPaisa,
        cashPaidPaisa = cashPaidPaisa,
        digitalPaidPaisa = digitalPaidPaisa,
        creditPaisa = creditPaisa,
        paymentMethod = PaymentMethod.fromRaw(paymentMethod),
        status = SaleStatus.fromRaw(status),
        itemsSummary = itemsSummary,
        createdAtEpochMs = createdAtEpochMs,
        syncStatus = SyncStatus.SYNCED
    )
}

@Keep
@IgnoreExtraProperties
data class FsPurchase(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessId: String = "",
    val clientRequestId: String = "",
    val supplierId: String = "",
    val supplierName: String = "",
    val totalPaisa: Long = 0L,
    val paidPaisa: Long = 0L,
    val creditPayablePaisa: Long = 0L,
    val status: String = "COMPLETED",
    val itemsSummary: String = "",
    val createdAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): PurchaseRecord = PurchaseRecord(
        id = id,
        businessId = businessId,
        clientRequestId = clientRequestId,
        supplierId = supplierId,
        supplierName = supplierName,
        totalPaisa = totalPaisa,
        paidPaisa = paidPaisa,
        creditPayablePaisa = creditPayablePaisa,
        status = PurchaseStatus.fromRaw(status),
        itemsSummary = itemsSummary,
        createdAtEpochMs = createdAtEpochMs,
        syncStatus = SyncStatus.SYNCED
    )
}

@Keep
@IgnoreExtraProperties
data class FsLedgerEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessId: String = "",
    val partyType: String = "CUSTOMER",
    val partyId: String = "",
    val partyName: String = "",
    val entryType: String = "CREDIT_GIVEN",
    val amountPaisa: Long = 0L,
    val sourceId: String? = null,
    val note: String = "",
    val createdAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toDomain(): LedgerEntryRecord = LedgerEntryRecord(
        id = id,
        businessId = businessId,
        partyType = PartyType.fromRaw(partyType),
        partyId = partyId,
        partyName = partyName,
        entryType = LedgerEntryType.fromRaw(entryType),
        amountPaisa = amountPaisa,
        sourceId = sourceId.orEmpty(),
        note = note,
        createdAtEpochMs = createdAtEpochMs,
        syncStatus = SyncStatus.SYNCED
    )
}

@Keep
@IgnoreExtraProperties
data class FsInventoryMovement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessId: String = "",
    val productId: String = "",
    val productName: String = "",
    val deltaBaseUnits: Long = 0L,
    val reason: String = "AUDIT",
    val sourceId: String? = null,
    val note: String = "",
    val createdAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toDomain(): InventoryMovementRecord = InventoryMovementRecord(
        id = id,
        businessId = businessId,
        productId = productId,
        productName = productName,
        deltaBaseUnits = deltaBaseUnits,
        reason = MovementReason.fromRaw(reason),
        sourceId = sourceId.orEmpty(),
        note = note,
        createdAtEpochMs = createdAtEpochMs,
        syncStatus = SyncStatus.SYNCED
    )
}

@Keep
@IgnoreExtraProperties
data class FsExpense(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessId: String = "",
    val category: String = "",
    val amountPaisa: Long = 0L,
    val note: String = "",
    val createdAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toDomain(): ExpenseRecord = ExpenseRecord(
        id = id,
        businessId = businessId,
        category = category,
        amountPaisa = amountPaisa,
        note = note,
        createdAtEpochMs = createdAtEpochMs,
        syncStatus = SyncStatus.SYNCED
    )
}
