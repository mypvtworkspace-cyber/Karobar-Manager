package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AdCampaignItem
import com.example.domain.model.AdCampaignStatus
import com.example.domain.model.AdFormat
import com.example.domain.model.AdPaymentRecord
import com.example.domain.model.AdPlacement
import com.example.domain.model.AnnouncementAudience
import com.example.domain.model.AnnouncementBanner
import com.example.domain.model.BusinessProfile
import com.example.domain.model.BusinessStatus
import com.example.domain.model.OwnerAuditEntry
import com.example.domain.model.OwnerMessageItem
import com.example.domain.model.OwnerProfileSearchResult
import com.example.domain.model.PlatformConfigSnapshot
import com.example.domain.model.PlatformSettings
import com.example.domain.model.PromoStatus
import com.example.domain.model.PromotionItem
import com.example.domain.model.SponsorApplicationItem
import com.example.domain.model.SponsorLifecycleState
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.SupportTicketItem
import com.example.domain.model.TicketStatus
import com.example.domain.model.VerificationApplicationItem
import com.example.domain.model.VerificationStatus
import com.example.domain.model.WholesalerApprovalRecord
import com.example.domain.model.WholesalerListing
import com.example.domain.model.WholesalerPaymentRecord
import com.example.domain.repository.MarketplaceRepository
import com.example.domain.repository.OwnerAdminRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class OwnerControlUiState(
    val businesses: List<BusinessProfile> = emptyList(),
    val wholesalers: List<WholesalerListing> = emptyList(),
    val promotions: List<PromotionItem> = emptyList(),
    val announcements: List<AnnouncementBanner> = emptyList(),
    val tickets: List<SupportTicketItem> = emptyList(),
    val auditLogs: List<OwnerAuditEntry> = emptyList(),
    val platformSettings: PlatformSettings = PlatformSettings(),
    val configHistory: List<PlatformConfigSnapshot> = emptyList(),
    val sponsorApplications: List<SponsorApplicationItem> = emptyList(),
    val adCampaigns: List<AdCampaignItem> = emptyList(),
    val adPayments: List<AdPaymentRecord> = emptyList(),
    val ownerMessages: List<OwnerMessageItem> = emptyList(),
    val verificationApplications: List<VerificationApplicationItem> = emptyList(),
    val wholesalerApprovals: List<WholesalerApprovalRecord> = emptyList(),
    val wholesalerPayments: List<WholesalerPaymentRecord> = emptyList(),
    val profileSearchResults: List<OwnerProfileSearchResult> = emptyList(),
    val inspectedProfileBundle: OwnerProfileSearchResult? = null,
    val profileSearchQuery: String = "",
    val profileTypeFilter: String = "ALL",
    val profileStatusFilter: String = "ALL",
    val isSearchingProfiles: Boolean = false,
    val errorState: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class OwnerViewModel(
    private val actorUid: String,
    private val actorEmail: String,
    private val ownerAdminRepository: OwnerAdminRepository,
    private val marketplaceRepository: MarketplaceRepository
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _streamError = MutableStateFlow<String?>(null)
    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val reloadTrigger = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            ownerAdminRepository.observeOwnerStreamErrors().collect { err ->
                if (err.isNotBlank()) {
                    _streamError.value = err
                }
            }
        }
    }

    // Room-cached Overview metrics load immediately; heavy audit/ticket/history streams stay lazy-loaded
    private val loadWholesalersTrigger = MutableStateFlow(false)
    private val loadTicketsTrigger = MutableStateFlow(false)
    private val loadAuditTrigger = MutableStateFlow(false)
    private val loadSponsorsTrigger = MutableStateFlow(true)
    private val loadAdsTrigger = MutableStateFlow(true)
    private val loadMessagesTrigger = MutableStateFlow(false)
    private val loadConfigHistoryTrigger = MutableStateFlow(false)
    private val loadVerificationAppsTrigger = MutableStateFlow(true)
    private val loadWholesalerGovernanceTrigger = MutableStateFlow(false)

    private val profileSearchQueryState = MutableStateFlow("")
    private val profileTypeFilterState = MutableStateFlow("ALL")
    private val profileStatusFilterState = MutableStateFlow("ALL")
    private val isSearchingProfilesState = MutableStateFlow(false)
    private val explicitSearchResultsState = MutableStateFlow<List<OwnerProfileSearchResult>?>(null)
    private val inspectedBundleState = MutableStateFlow<OwnerProfileSearchResult?>(null)

    private val deferredWholesalersFlow = combine(loadWholesalersTrigger, reloadTrigger) { en, r -> en to r }
        .flatMapLatest { (enabled, _) ->
            if (!enabled) flowOf(emptyList())
            else ownerAdminRepository.observeAllWholesalers().onStart { emit(emptyList()) }
        }

    private val deferredTicketsFlow = combine(loadTicketsTrigger, reloadTrigger) { en, r -> en to r }
        .flatMapLatest { (enabled, _) ->
            if (!enabled) flowOf(emptyList())
            else ownerAdminRepository.observeAllTickets().onStart { emit(emptyList()) }
        }

    private val deferredAuditFlow = combine(loadAuditTrigger, reloadTrigger) { en, r -> en to r }
        .flatMapLatest { (enabled, _) ->
            if (!enabled) flowOf(emptyList())
            else ownerAdminRepository.observeAuditLogs().onStart { emit(emptyList()) }
        }

    private val deferredSponsorsFlow = combine(loadSponsorsTrigger, reloadTrigger) { en, r -> en to r }
        .flatMapLatest { (enabled, _) ->
            if (!enabled) flowOf(emptyList())
            else ownerAdminRepository.observeAllSponsorApplications().onStart { emit(emptyList()) }
        }

    private val deferredAdsFlow = combine(loadAdsTrigger, reloadTrigger) { en, r -> en to r }
        .flatMapLatest { (enabled, _) ->
            if (!enabled) flowOf(emptyList<AdCampaignItem>() to emptyList<AdPaymentRecord>())
            else combine(
                ownerAdminRepository.observeAllAdCampaigns().onStart { emit(emptyList()) },
                ownerAdminRepository.observeAllAdPayments().onStart { emit(emptyList()) }
            ) { camps, pays -> camps to pays }
        }

    private val deferredMessagesFlow = combine(loadMessagesTrigger, reloadTrigger) { en, r -> en to r }
        .flatMapLatest { (enabled, _) ->
            if (!enabled) flowOf(emptyList())
            else ownerAdminRepository.observeAllOwnerMessages().onStart { emit(emptyList()) }
        }

    private val deferredConfigHistoryFlow = combine(loadConfigHistoryTrigger, reloadTrigger) { en, r -> en to r }
        .flatMapLatest { (enabled, _) ->
            if (!enabled) flowOf(emptyList())
            else ownerAdminRepository.observePlatformConfigHistory().onStart { emit(emptyList()) }
        }

    private val deferredVerificationAppsFlow = combine(loadVerificationAppsTrigger, reloadTrigger) { en, r -> en to r }
        .flatMapLatest { (enabled, _) ->
            if (!enabled) flowOf(emptyList())
            else ownerAdminRepository.observeAllVerificationApplications().onStart { emit(emptyList()) }
        }

    private val deferredWholesalerGovernanceFlow = combine(loadWholesalerGovernanceTrigger, reloadTrigger) { en, r -> en to r }
        .flatMapLatest { (enabled, _) ->
            if (!enabled) flowOf(emptyList<WholesalerApprovalRecord>() to emptyList<WholesalerPaymentRecord>())
            else combine(
                ownerAdminRepository.observeAllWholesalerApprovals().onStart { emit(emptyList()) },
                ownerAdminRepository.observeAllWholesalerPayments().onStart { emit(emptyList()) }
            ) { approvals, payments -> approvals to payments }
        }

    fun ensureTabLoaded(tabIndex: Int) {
        when (tabIndex) {
            0 -> loadVerificationAppsTrigger.value = true
            1 -> {
                loadWholesalersTrigger.value = true
                loadWholesalerGovernanceTrigger.value = true
                loadVerificationAppsTrigger.value = true
            }
            2 -> {
                loadAdsTrigger.value = true
                loadSponsorsTrigger.value = true
            }
            4 -> loadMessagesTrigger.value = true
            5 -> loadTicketsTrigger.value = true
            6 -> loadAuditTrigger.value = true
            7 -> loadConfigHistoryTrigger.value = true
            8 -> loadSponsorsTrigger.value = true
            9 -> loadAdsTrigger.value = true
            10 -> {
                loadVerificationAppsTrigger.value = true
                loadWholesalerGovernanceTrigger.value = true
            }
        }
    }

    fun retryLoad() {
        _streamError.value = null
        reloadTrigger.value += 1
    }

    private val primaryTupleFlow = reloadTrigger.flatMapLatest {
        combine(
            ownerAdminRepository.observeAllBusinesses().onStart { emit(emptyList()) },
            deferredWholesalersFlow,
            ownerAdminRepository.observeAllPromotions().onStart { emit(emptyList()) },
            ownerAdminRepository.observeAllAnnouncements().onStart { emit(emptyList()) },
            deferredTicketsFlow
        ) { b, w, p, a, t ->
            PrimaryOwnerData(b, w, p, a, t)
        }
    }

    private val secondaryTupleFlow = combine(
        deferredAuditFlow,
        combine(
            marketplaceRepository.observePlatformSettings().onStart { emit(PlatformSettings()) },
            deferredConfigHistoryFlow
        ) { settings, history -> settings to history },
        deferredSponsorsFlow,
        deferredAdsFlow,
        deferredMessagesFlow
    ) { audit, settingsPair, sponsors, adsPair, messages ->
        SecondaryOwnerData(audit, settingsPair.first, settingsPair.second, sponsors, adsPair.first, adsPair.second, messages)
    }

    private val phase6GovernanceFlow = combine(
        deferredVerificationAppsFlow,
        deferredWholesalerGovernanceFlow,
        combine(
            profileSearchQueryState,
            profileTypeFilterState,
            profileStatusFilterState,
            isSearchingProfilesState
        ) { q, tf, sf, searching -> SearchFilterState(q, tf, sf, searching) },
        explicitSearchResultsState,
        inspectedBundleState
    ) { verApps, govPair, searchMeta, explicitResults, inspected ->
        Phase6GovernanceData(
            verificationApplications = verApps,
            wholesalerApprovals = govPair.first,
            wholesalerPayments = govPair.second,
            searchMeta = searchMeta,
            explicitResults = explicitResults,
            inspectedBundle = inspected
        )
    }

    val uiState: StateFlow<OwnerControlUiState> = combine(
        primaryTupleFlow,
        secondaryTupleFlow,
        phase6GovernanceFlow,
        _streamError
    ) { primary, secondary, phase6, err ->
        val effectiveResults = phase6.explicitResults ?: filterLocally(
            businesses = primary.businesses,
            verificationApps = phase6.verificationApplications,
            query = phase6.searchMeta.query,
            typeFilter = phase6.searchMeta.typeFilter,
            statusFilter = phase6.searchMeta.statusFilter
        )
        OwnerControlUiState(
            businesses = primary.businesses,
            wholesalers = primary.wholesalers,
            promotions = primary.promotions,
            announcements = primary.announcements,
            tickets = primary.tickets,
            auditLogs = secondary.auditLogs,
            platformSettings = secondary.platformSettings,
            configHistory = secondary.configHistory,
            sponsorApplications = secondary.sponsors,
            adCampaigns = secondary.adCampaigns,
            adPayments = secondary.adPayments,
            ownerMessages = secondary.messages,
            verificationApplications = phase6.verificationApplications,
            wholesalerApprovals = phase6.wholesalerApprovals,
            wholesalerPayments = phase6.wholesalerPayments,
            profileSearchResults = effectiveResults,
            inspectedProfileBundle = phase6.inspectedBundle,
            profileSearchQuery = phase6.searchMeta.query,
            profileTypeFilter = phase6.searchMeta.typeFilter,
            profileStatusFilter = phase6.searchMeta.statusFilter,
            isSearchingProfiles = phase6.searchMeta.isSearching,
            errorState = err
        )
    }.flowOn(Dispatchers.Default).catch { err ->
        if (err is CancellationException) throw err
        val msg = err.message ?: "Owner console failed to load"
        _streamError.value = msg
        _statusMessage.value = msg
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = OwnerControlUiState()
    )

    private fun launchGuarded(block: suspend () -> Unit) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                block()
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun updateBusinessStatus(business: BusinessProfile, status: BusinessStatus, reason: String) {
        launchGuarded {
            val res = ownerAdminRepository.updateBusinessApprovalOrStatus(actorUid, actorEmail, business, status, reason)
            res.onSuccess { _statusMessage.value = "${business.name} updated to ${status.name}." }
                .onFailure { _statusMessage.value = it.message ?: "Status update failed." }
        }
    }

    fun setCustomerInsightsEntitlement(business: BusinessProfile, enabled: Boolean, note: String) {
        launchGuarded {
            val res = ownerAdminRepository.setFeatureEntitlement(actorUid, actorEmail, business, "customer_insights", enabled, note)
            res.onSuccess {
                _statusMessage.value = if (enabled) "Granted Customer Insights to ${business.name}."
                else "Revoked Customer Insights from ${business.name}."
            }.onFailure { _statusMessage.value = it.message ?: "Entitlement change failed." }
        }
    }

    fun verifyPromotion(promotion: PromotionItem, status: PromoStatus, durationDays: Int, reason: String) {
        launchGuarded {
            val res = ownerAdminRepository.verifyPromotionRequest(actorUid, actorEmail, promotion, status, durationDays, reason)
            res.onSuccess { _statusMessage.value = "Promotion ${promotion.headline} marked ${status.name}." }
                .onFailure { _statusMessage.value = it.message ?: "Verification failed." }
        }
    }

    fun updateSubscription(business: BusinessProfile, status: SubscriptionStatus, durationDays: Int, reason: String) {
        launchGuarded {
            val res = ownerAdminRepository.updateWholesalerSubscription(actorUid, actorEmail, business, status, durationDays, reason)
            res.onSuccess { _statusMessage.value = "Access fee status updated for ${business.name}." }
                .onFailure { _statusMessage.value = it.message ?: "Access fee update failed." }
        }
    }

    fun publishAnnouncement(
        title: String,
        message: String,
        audience: AnnouncementAudience,
        durationDays: Int,
        onSuccess: () -> Unit = {}
    ) {
        launchGuarded {
            val res = ownerAdminRepository.publishAnnouncement(actorUid, actorEmail, title, message, audience, durationDays)
            res.onSuccess {
                _statusMessage.value = "Announcement published (auto-expires in ${durationDays.coerceIn(1, 3)}d)."
                onSuccess()
            }.onFailure { _statusMessage.value = it.message ?: "Failed to publish announcement." }
        }
    }

    fun withdrawAnnouncement(announcementId: String, reason: String) {
        launchGuarded {
            val res = ownerAdminRepository.withdrawAnnouncement(actorUid, actorEmail, announcementId, reason)
            res.onSuccess { _statusMessage.value = "Announcement withdrawn." }
                .onFailure { _statusMessage.value = it.message ?: "Withdraw failed." }
        }
    }

    fun sendOwnerMessage(
        recipientUid: String,
        recipientScope: String,
        title: String,
        messageText: String,
        expiresAfterDays: Int = 3,
        onSuccess: () -> Unit = {}
    ) {
        launchGuarded {
            val res = ownerAdminRepository.sendOwnerMessage(
                actorUid = actorUid,
                actorEmail = actorEmail,
                recipientUid = recipientUid,
                recipientScope = recipientScope,
                title = title,
                messageText = messageText,
                expiresAfterDays = expiresAfterDays
            )
            res.onSuccess {
                _statusMessage.value = "Owner inbox message sent (unread retained indefinitely)."
                onSuccess()
            }.onFailure { _statusMessage.value = it.message ?: "Failed to send message." }
        }
    }

    fun replyToTicket(ticketId: String, reply: String) {
        launchGuarded {
            val res = ownerAdminRepository.replyToTicket(actorUid, actorEmail, ticketId, reply)
            res.onSuccess { _statusMessage.value = "Reply sent." }
                .onFailure { _statusMessage.value = it.message ?: "Reply failed." }
        }
    }

    fun updatePlatformSettings(settings: PlatformSettings) {
        launchGuarded {
            val res = ownerAdminRepository.updatePlatformSettings(actorUid, actorEmail, settings)
            res.onSuccess { _statusMessage.value = "Platform configuration v${settings.configurationVersion + 1} saved & applied." }
                .onFailure { _statusMessage.value = it.message ?: "Configuration update failed." }
        }
    }

    fun rollbackPlatformSettings(targetVersion: Long) {
        launchGuarded {
            val res = ownerAdminRepository.rollbackPlatformSettings(actorUid, actorEmail, targetVersion)
            res.onSuccess { restored ->
                _statusMessage.value = "Rolled back to v$targetVersion profile (saved as v${restored.configurationVersion})."
            }.onFailure {
                _statusMessage.value = it.message ?: "Configuration rollback failed."
            }
        }
    }

    fun reviewSponsorApplication(
        application: SponsorApplicationItem,
        newState: SponsorLifecycleState,
        ownerNote: String
    ) {
        launchGuarded {
            val res = ownerAdminRepository.reviewSponsorApplication(actorUid, actorEmail, application, newState, ownerNote)
            res.onSuccess { _statusMessage.value = "Sponsor application updated to ${newState.name}." }
                .onFailure { _statusMessage.value = it.message ?: "Sponsor review failed." }
        }
    }

    fun reviewAdCampaign(campaign: AdCampaignItem, approvalStatus: String, reason: String) {
        launchGuarded {
            val res = ownerAdminRepository.reviewAdCampaign(actorUid, actorEmail, campaign, approvalStatus, reason)
            res.onSuccess { _statusMessage.value = "Ad campaign review saved: $approvalStatus." }
                .onFailure { _statusMessage.value = it.message ?: "Campaign review failed." }
        }
    }

    fun confirmAdManualCashPayment(
        campaign: AdCampaignItem,
        amountPaisa: Long,
        paymentRef: String,
        note: String
    ) {
        launchGuarded {
            val res = ownerAdminRepository.confirmAdManualCashPayment(
                actorUid = actorUid,
                actorEmail = actorEmail,
                campaign = campaign,
                amountPaisa = amountPaisa,
                paymentRef = paymentRef,
                note = note
            )
            res.onSuccess { rec -> _statusMessage.value = "Manual cash receipt ${rec.paymentId} confirmed." }
                .onFailure { _statusMessage.value = it.message ?: "Cash confirmation failed." }
        }
    }

    fun configureAndScheduleAdCampaign(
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
    ) {
        launchGuarded {
            val res = ownerAdminRepository.configureAndScheduleAdCampaign(
                actorUid = actorUid,
                actorEmail = actorEmail,
                campaignId = campaignId,
                placement = placement,
                format = format,
                startAtEpochMs = startAtEpochMs,
                expiresAtEpochMs = expiresAtEpochMs,
                dailyStartMinute = dailyStartMinute,
                dailyEndMinute = dailyEndMinute,
                timezoneId = timezoneId,
                audience = audience,
                priority = priority,
                maxDailyFrequency = maxDailyFrequency,
                targetCity = targetCity,
                newStatus = newStatus
            )
            res.onSuccess { _statusMessage.value = "Campaign schedule saved (${newStatus.name})." }
                .onFailure { _statusMessage.value = it.message ?: "Schedule update failed." }
        }
    }

    fun searchProfiles(
        query: String = profileSearchQueryState.value,
        typeFilter: String = profileTypeFilterState.value,
        statusFilter: String = profileStatusFilterState.value
    ) {
        profileSearchQueryState.value = query
        profileTypeFilterState.value = typeFilter
        profileStatusFilterState.value = statusFilter
        viewModelScope.launch {
            isSearchingProfilesState.value = true
            val res = ownerAdminRepository.searchOwnerProfiles(query, typeFilter, statusFilter)
            res.onSuccess { results ->
                explicitSearchResultsState.value = results
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Profile search failed."
            }
            isSearchingProfilesState.value = false
        }
    }

    fun inspectProfile(business: BusinessProfile) {
        viewModelScope.launch {
            isSearchingProfilesState.value = true
            val res = ownerAdminRepository.inspectBusinessProfileBundle(business)
            res.onSuccess { bundle ->
                inspectedBundleState.value = bundle
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Failed to load profile bundle."
            }
            isSearchingProfilesState.value = false
        }
    }

    fun clearInspectedProfile() {
        inspectedBundleState.value = null
    }

    fun reviewVerification(
        business: BusinessProfile,
        decision: VerificationStatus,
        reason: String,
        unlockAllFeatures: Boolean = (decision == VerificationStatus.VERIFIED),
        applicationId: String = ""
    ) {
        launchGuarded {
            val res = ownerAdminRepository.reviewVerificationStatus(
                actorUid = actorUid,
                actorEmail = actorEmail,
                business = business,
                decision = decision,
                reason = reason,
                unlockAllFeatures = unlockAllFeatures,
                applicationId = applicationId
            )
            res.onSuccess {
                _statusMessage.value = "${business.name} verification marked ${decision.name}."
                refreshInspectedAndSearch(business)
            }.onFailure {
                _statusMessage.value = it.message ?: "Verification update failed."
            }
        }
    }

    fun setFeatureEntitlementWithExpiry(
        business: BusinessProfile,
        featureKey: String,
        enabled: Boolean,
        expiresAtEpochMs: Long = 0L,
        note: String
    ) {
        launchGuarded {
            val res = ownerAdminRepository.setFeatureEntitlementWithExpiry(
                actorUid = actorUid,
                actorEmail = actorEmail,
                business = business,
                featureKey = featureKey,
                enabled = enabled,
                expiresAtEpochMs = expiresAtEpochMs,
                note = note
            )
            res.onSuccess {
                _statusMessage.value = if (enabled) {
                    "Unlocked $featureKey for ${business.name}."
                } else {
                    "Locked $featureKey for ${business.name}."
                }
                refreshInspectedAndSearch(business)
            }.onFailure {
                _statusMessage.value = it.message ?: "Entitlement update failed."
            }
        }
    }

    fun recordWholesalerFeePayment(
        business: BusinessProfile,
        amountPaisa: Long,
        paymentMethod: String,
        paymentRef: String,
        periodDays: Int,
        note: String
    ) {
        launchGuarded {
            val res = ownerAdminRepository.recordWholesalerFeePayment(
                actorUid = actorUid,
                actorEmail = actorEmail,
                business = business,
                amountPaisa = amountPaisa,
                paymentMethod = paymentMethod,
                paymentRef = paymentRef,
                periodDays = periodDays,
                note = note
            )
            res.onSuccess { rec ->
                _statusMessage.value = "Recorded fee ${rec.paymentId} for ${business.name} (${periodDays}d)."
                refreshInspectedAndSearch(business)
            }.onFailure {
                _statusMessage.value = it.message ?: "Fee payment recording failed."
            }
        }
    }

    fun resolveTicketStatus(
        ticketId: String,
        newStatus: TicketStatus,
        reply: String
    ) {
        launchGuarded {
            val res = ownerAdminRepository.resolveTicketStatus(
                actorUid = actorUid,
                actorEmail = actorEmail,
                ticketId = ticketId,
                newStatus = newStatus,
                reply = reply
            )
            res.onSuccess { _statusMessage.value = "Ticket updated to ${newStatus.name}." }
                .onFailure { _statusMessage.value = it.message ?: "Ticket update failed." }
        }
    }

    private suspend fun refreshInspectedAndSearch(targetBusiness: BusinessProfile) {
        val currentInspected = inspectedBundleState.value
        if (currentInspected?.business?.id == targetBusiness.id) {
            ownerAdminRepository.inspectBusinessProfileBundle(targetBusiness)
                .onSuccess { inspectedBundleState.value = it }
        }
        if (explicitSearchResultsState.value != null) {
            ownerAdminRepository.searchOwnerProfiles(
                query = profileSearchQueryState.value,
                typeFilter = profileTypeFilterState.value,
                statusFilter = profileStatusFilterState.value
            ).onSuccess { explicitSearchResultsState.value = it }
        }
    }

    private fun filterLocally(
        businesses: List<BusinessProfile>,
        verificationApps: List<VerificationApplicationItem>,
        query: String,
        typeFilter: String,
        statusFilter: String
    ): List<OwnerProfileSearchResult> {
        val q = com.example.domain.rules.ProfileIdFormat.normalizeSearchQuery(query)
        val qLower = query.trim().lowercase(java.util.Locale.ROOT)
        val normLower = q.lowercase(java.util.Locale.ROOT)
        val nowMs = System.currentTimeMillis()
        val latestAppByBiz = verificationApps.groupBy { it.businessId }.mapValues { (_, list) ->
            list.maxByOrNull { it.submittedAtEpochMs }
        }

        return businesses.filter { biz ->
            val typeOk = when (typeFilter.uppercase(java.util.Locale.ROOT)) {
                "RETAILER" -> biz.businessType == com.example.domain.model.BusinessType.RETAILER
                "WHOLESALER" -> biz.businessType == com.example.domain.model.BusinessType.WHOLESALER
                else -> true
            }
            val statusOk = when (statusFilter.uppercase(java.util.Locale.ROOT)) {
                "PENDING" -> biz.verificationStatus == VerificationStatus.PENDING ||
                    biz.verificationStatus == VerificationStatus.UNDER_REVIEW ||
                    biz.status == BusinessStatus.PENDING_APPROVAL
                "VERIFIED" -> biz.verificationStatus == VerificationStatus.VERIFIED
                "SUSPENDED" -> biz.status == BusinessStatus.SUSPENDED || biz.status == BusinessStatus.BLOCKED
                "EXPIRED_FEE" -> biz.businessType == com.example.domain.model.BusinessType.WHOLESALER &&
                    (biz.subscriptionStatus == SubscriptionStatus.EXPIRED ||
                        (biz.subscriptionStatus == SubscriptionStatus.ACTIVE &&
                            biz.subscriptionExpiresAtEpochMs in 1L..nowMs))
                else -> true
            }
            val queryOk = qLower.isBlank() ||
                biz.profileId.lowercase(java.util.Locale.ROOT).contains(normLower) ||
                biz.profileId.lowercase(java.util.Locale.ROOT).contains(qLower) ||
                biz.ownerUid.lowercase(java.util.Locale.ROOT).contains(qLower) ||
                biz.id.lowercase(java.util.Locale.ROOT).contains(qLower) ||
                biz.name.lowercase(java.util.Locale.ROOT).contains(qLower) ||
                biz.ownerName.lowercase(java.util.Locale.ROOT).contains(qLower) ||
                biz.ownerEmail.lowercase(java.util.Locale.ROOT).contains(qLower) ||
                biz.phone.lowercase(java.util.Locale.ROOT).contains(qLower)
            typeOk && statusOk && queryOk
        }.map { biz ->
            OwnerProfileSearchResult(
                business = biz,
                userProfile = null,
                entitlements = emptyMap(),
                latestVerification = latestAppByBiz[biz.id]
            )
        }
    }

    fun clearMessage() {
        _statusMessage.value = null
    }

    private data class PrimaryOwnerData(
        val businesses: List<BusinessProfile>,
        val wholesalers: List<WholesalerListing>,
        val promotions: List<PromotionItem>,
        val announcements: List<AnnouncementBanner>,
        val tickets: List<SupportTicketItem>
    )

    private data class SecondaryOwnerData(
        val auditLogs: List<OwnerAuditEntry>,
        val platformSettings: PlatformSettings,
        val configHistory: List<PlatformConfigSnapshot>,
        val sponsors: List<SponsorApplicationItem>,
        val adCampaigns: List<AdCampaignItem>,
        val adPayments: List<AdPaymentRecord>,
        val messages: List<OwnerMessageItem>
    )

    private data class SearchFilterState(
        val query: String,
        val typeFilter: String,
        val statusFilter: String,
        val isSearching: Boolean
    )

    private data class Phase6GovernanceData(
        val verificationApplications: List<VerificationApplicationItem>,
        val wholesalerApprovals: List<WholesalerApprovalRecord>,
        val wholesalerPayments: List<WholesalerPaymentRecord>,
        val searchMeta: SearchFilterState,
        val explicitResults: List<OwnerProfileSearchResult>?,
        val inspectedBundle: OwnerProfileSearchResult?
    )
}
