package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AdCampaignItem
import com.example.domain.model.AdCtaAction
import com.example.domain.model.AdFormat
import com.example.domain.model.AdPlacement
import com.example.domain.model.BusinessProfile
import com.example.domain.model.EnquiryItem
import com.example.domain.model.PlatformSettings
import com.example.domain.model.PromoType
import com.example.domain.model.PromotionItem
import com.example.domain.model.SponsorApplicationItem
import com.example.domain.model.SupportTicketItem
import com.example.domain.model.TicketType
import com.example.domain.model.WholesalerListing
import com.example.domain.model.WholesalerReview
import com.example.domain.repository.MarketplaceRepository
import com.example.domain.repository.PreferencesRepository
import com.example.domain.repository.SupportRepository
import com.example.domain.model.AdCampaignStatus
import com.example.domain.rules.AdSessionCooldownGuard
import com.example.domain.rules.WholesalerRankingPolicy
import com.google.firebase.firestore.FirebaseFirestoreException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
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

data class MarketplaceUiState(
    val isLoading: Boolean = true,
    val discoverWholesalers: List<WholesalerListing> = emptyList(),
    val bestWholesalers: List<WholesalerListing> = emptyList(),
    val activePromotions: List<PromotionItem> = emptyList(),
    val myPromotions: List<PromotionItem> = emptyList(),
    val enquiries: List<EnquiryItem> = emptyList(),
    val supportTickets: List<SupportTicketItem> = emptyList(),
    val platformSettings: PlatformSettings = PlatformSettings(),
    val selectedWholesalerReviews: List<WholesalerReview> = emptyList(),
    val errorMessage: String? = null,
    val deliverableAds: List<AdCampaignItem> = emptyList(),
    val myAdCampaigns: List<AdCampaignItem> = emptyList(),
    val mySponsorApplications: List<SponsorApplicationItem> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class MarketplaceViewModel(
    private val uid: String,
    private val isWholesaler: Boolean,
    private val marketplaceRepository: MarketplaceRepository,
    private val supportRepository: SupportRepository,
    private val preferencesRepository: PreferencesRepository? = null
) : ViewModel() {

    private val _selectedWholesalerId = MutableStateFlow("")
    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val reviewsFlow = _selectedWholesalerId.flatMapLatest { id ->
        if (id.isBlank()) flowOf(emptyList())
        else marketplaceRepository.observeWholesalerReviews(id)
    }

    private val wholesalersFlow = marketplaceRepository.observeApprovedWholesalers()
        .catch { err ->
            val fsErr = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsErr == null && err is CancellationException) throw err
            _actionMessage.value = (fsErr ?: err).message ?: "Failed to load wholesalers"
            emit(emptyList())
        }

    private val adsTupleFlow = combine(
        marketplaceRepository.observeDeliverableAdCampaigns().onStart { emit(emptyList()) },
        marketplaceRepository.observeMyAdCampaigns(uid).onStart { emit(emptyList()) },
        marketplaceRepository.observeMySponsorApplications(uid).onStart { emit(emptyList()) }
    ) { deliverable, myAds, mySponsors ->
        Triple(deliverable, myAds, mySponsors)
    }

    private val primaryMarketplaceFlow = combine(
        wholesalersFlow,
        marketplaceRepository.observeActivePromotions().onStart { emit(emptyList()) },
        marketplaceRepository.observeMyPromotions(uid).onStart { emit(emptyList()) },
        marketplaceRepository.observeMyEnquiries(uid, isWholesaler).onStart { emit(emptyList()) }
    ) { allApproved, activePromos, myPromos, enquiries ->
        PrimaryMktData(allApproved, activePromos, myPromos, enquiries)
    }

    val uiState: StateFlow<MarketplaceUiState> = combine(
        primaryMarketplaceFlow,
        supportRepository.observeMySupportTickets(uid).onStart { emit(emptyList()) },
        marketplaceRepository.observePlatformSettings().onStart { emit(PlatformSettings()) },
        reviewsFlow.onStart { emit(emptyList()) },
        adsTupleFlow
    ) { primary, tickets, settings, reviews, adsTriple ->
        val nowMs = System.currentTimeMillis()
        MarketplaceUiState(
            isLoading = false,
            discoverWholesalers = WholesalerRankingPolicy.filterApprovedDirectory(primary.allApproved, "", "All", "All"),
            bestWholesalers = WholesalerRankingPolicy.rankBestWholesalers(primary.allApproved, nowMs),
            activePromotions = primary.activePromos,
            myPromotions = primary.myPromos,
            enquiries = primary.enquiries,
            supportTickets = tickets,
            platformSettings = settings,
            selectedWholesalerReviews = reviews,
            deliverableAds = adsTriple.first,
            myAdCampaigns = adsTriple.second,
            mySponsorApplications = adsTriple.third
        )
    }.flowOn(Dispatchers.Default).catch { err ->
        if (err is CancellationException) throw err
        _actionMessage.value = err.message ?: "Marketplace sync failed"
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = MarketplaceUiState(isLoading = true)
    )

    private fun launchBusy(block: suspend () -> Unit) {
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

    fun selectWholesalerForReviews(wholesalerId: String) {
        _selectedWholesalerId.value = wholesalerId
    }

    fun submitReview(wholesaler: WholesalerListing, reviewerName: String, stars: Int, comment: String, onDone: () -> Unit = {}) {
        launchBusy {
            val res = marketplaceRepository.submitWholesalerReview(wholesaler, uid, reviewerName, stars, comment)
            res.onSuccess {
                _actionMessage.value = "Thank you! Rating updated."
                onDone()
            }.onFailure { _actionMessage.value = it.message ?: "Rating failed." }
        }
    }

    fun sendEnquiry(
        retailerBusiness: BusinessProfile,
        wholesaler: WholesalerListing,
        requestedItems: String,
        message: String,
        onDone: () -> Unit = {}
    ) {
        launchBusy {
            val res = marketplaceRepository.submitEnquiry(
                retailerUid = uid,
                retailerBusinessId = retailerBusiness.id,
                retailerName = retailerBusiness.name,
                wholesaler = wholesaler,
                requestedItems = requestedItems,
                message = message
            )
            res.onSuccess {
                _actionMessage.value = "Enquiry sent to ${wholesaler.name}."
                onDone()
            }.onFailure { _actionMessage.value = it.message ?: "Failed to send enquiry." }
        }
    }

    fun respondToEnquiry(enquiryId: String, quoteSummary: String, quoteAmountPaisa: Long, onDone: () -> Unit = {}) {
        launchBusy {
            val res = marketplaceRepository.respondToEnquiry(enquiryId, quoteSummary, quoteAmountPaisa)
            res.onSuccess {
                _actionMessage.value = "Quote sent to retailer."
                onDone()
            }.onFailure { _actionMessage.value = it.message ?: "Failed to send quote." }
        }
    }

    fun submitPromotionRequest(
        promoType: PromoType,
        business: BusinessProfile,
        headline: String,
        description: String,
        targetCity: String,
        audience: String,
        amountPaisa: Long,
        paymentRef: String,
        onDone: () -> Unit = {}
    ) {
        launchBusy {
            val res = marketplaceRepository.submitPromotionRequest(
                promoType, business, headline, description, targetCity, audience, amountPaisa, paymentRef
            )
            res.onSuccess {
                _actionMessage.value = "Request submitted for owner payment verification."
                onDone()
            }.onFailure { _actionMessage.value = it.message ?: "Submission failed." }
        }
    }

    fun submitSponsorApplication(
        business: BusinessProfile?,
        contactName: String,
        contactPhone: String,
        city: String,
        category: String,
        packageTier: String,
        headline: String,
        message: String,
        targetPlacement: AdPlacement,
        budgetPaisa: Long,
        onDone: () -> Unit = {}
    ) {
        if (!uiState.value.platformSettings.sponsorshipEnabled) {
            _actionMessage.value = "Sponsorship intake is currently paused by Platform Owner."
            return
        }
        launchBusy {
            val res = marketplaceRepository.submitSponsorApplication(
                applicantUid = uid,
                business = business,
                contactName = contactName,
                contactPhone = contactPhone,
                city = city,
                category = category,
                packageTier = packageTier,
                headline = headline,
                message = message,
                targetPlacement = targetPlacement,
                budgetPaisa = budgetPaisa
            )
            res.onSuccess {
                _actionMessage.value = "Sponsor application submitted for Owner review."
                onDone()
            }.onFailure { _actionMessage.value = it.message ?: "Sponsor submission failed." }
        }
    }

    fun submitAdCampaignRequest(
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
        paymentRef: String,
        onDone: () -> Unit = {}
    ) {
        val settings = uiState.value.platformSettings
        if (!settings.adsEnabled) {
            _actionMessage.value = "Advertising is temporarily paused by Platform Owner."
            return
        }
        if (!settings.isPlacementEnabled(placement)) {
            _actionMessage.value = "Selected placement (${placement.displayName}) is currently disabled."
            return
        }
        if (!settings.isFormatAllowed(format)) {
            _actionMessage.value = "Ad format ${format.name} is not enabled by platform configuration."
            return
        }
        launchBusy {
            val res = marketplaceRepository.submitAdCampaignRequest(
                business = business,
                sponsorApplicationId = sponsorApplicationId,
                format = format,
                placement = placement,
                headline = headline,
                description = description,
                mediaUrl = mediaUrl,
                thumbnailUrl = thumbnailUrl,
                mediaDurationSec = mediaDurationSec,
                ctaAction = ctaAction,
                destinationUrl = destinationUrl,
                targetCity = targetCity,
                audience = audience,
                amountPaisa = amountPaisa,
                paymentRef = paymentRef
            )
            res.onSuccess {
                _actionMessage.value = "Ad campaign submitted. Activation awaits Owner approval & manual cash confirmation."
                onDone()
            }.onFailure { _actionMessage.value = it.message ?: "Campaign submission failed." }
        }
    }

    fun editAdCampaign(
        existing: AdCampaignItem,
        headline: String,
        description: String,
        mediaUrl: String,
        thumbnailUrl: String,
        ctaAction: AdCtaAction,
        destinationUrl: String,
        targetCity: String,
        audience: String,
        onDone: () -> Unit = {}
    ) {
        launchBusy {
            val res = marketplaceRepository.editAdCampaign(
                campaign = existing,
                format = existing.format,
                placement = existing.placement,
                headline = headline,
                description = description,
                mediaUrl = mediaUrl,
                thumbnailUrl = thumbnailUrl,
                mediaDurationSec = existing.mediaDurationSec,
                ctaAction = ctaAction,
                destinationUrl = destinationUrl,
                targetCity = targetCity,
                audience = audience,
                paymentRef = existing.paymentRef
            )
            res.onSuccess {
                _actionMessage.value = "Ad creative updated and resubmitted for Owner review."
                onDone()
            }.onFailure { _actionMessage.value = it.message ?: "Failed to update ad campaign." }
        }
    }

    fun updateOwnAdCampaignStatus(
        campaign: AdCampaignItem,
        nextStatus: AdCampaignStatus,
        onDone: () -> Unit = {}
    ) {
        launchBusy {
            val res = marketplaceRepository.updateOwnAdCampaignStatus(campaign, nextStatus)
            res.onSuccess {
                _actionMessage.value = when (nextStatus) {
                    AdCampaignStatus.PAUSED -> "Campaign paused."
                    AdCampaignStatus.ACTIVE -> "Campaign resumed."
                    AdCampaignStatus.STOPPED -> "Campaign stopped."
                    else -> "Campaign updated to ${nextStatus.name}."
                }
                onDone()
            }.onFailure { _actionMessage.value = it.message ?: "Failed to update campaign status." }
        }
    }

    fun recordAdImpression(campaignId: String) {
        if (!AdSessionCooldownGuard.shouldRecordImpression(campaignId)) return
        viewModelScope.launch {
            marketplaceRepository.recordAdImpression(campaignId)
            val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(Date())
            preferencesRepository?.recordAdImpressionForToday(campaignId, dateKey)
        }
    }

    fun recordAdClick(campaignId: String) {
        viewModelScope.launch { marketplaceRepository.recordAdClick(campaignId) }
    }

    fun submitSupportTicket(
        business: BusinessProfile?,
        ticketType: TicketType,
        featureKey: String,
        subject: String,
        message: String,
        onDone: () -> Unit = {}
    ) {
        launchBusy {
            val res = supportRepository.submitSupportTicketWithIdentity(
                userId = uid,
                businessId = business?.id ?: "general",
                businessName = business?.name ?: "Account",
                profileId = business?.profileId.orEmpty(),
                accountType = business?.businessType?.name.orEmpty(),
                ticketType = ticketType,
                featureKey = featureKey,
                subject = subject,
                message = message
            )
            res.onSuccess {
                _actionMessage.value = "Message sent to Karobar Manager Owner."
                onDone()
            }.onFailure { _actionMessage.value = it.message ?: "Failed to submit ticket." }
        }
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    private data class PrimaryMktData(
        val allApproved: List<WholesalerListing>,
        val activePromos: List<PromotionItem>,
        val myPromos: List<PromotionItem>,
        val enquiries: List<EnquiryItem>
    )
}
