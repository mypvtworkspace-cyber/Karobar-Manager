package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.domain.model.AnnouncementBanner
import com.example.domain.model.BusinessProfile
import com.example.domain.model.BusinessType
import com.example.domain.model.DashboardSummary
import com.example.domain.model.FeatureAccessDecision
import com.example.domain.model.FeatureEntitlementItem
import com.example.domain.model.FeatureKey
import com.example.domain.model.MessageReadStatus
import com.example.domain.model.NotificationEventItem
import com.example.domain.model.OwnerAccessState
import com.example.domain.model.OwnerMessageItem
import com.example.domain.model.PlatformSettings
import com.example.domain.model.RegistrationState
import com.example.domain.model.TimeGreetingPeriod
import com.example.domain.model.UserProfileItem
import com.example.domain.model.VerificationApplicationItem
import com.example.domain.repository.BusinessRepository
import com.example.domain.repository.MarketplaceRepository
import com.example.domain.repository.OperationsRepository
import com.example.domain.repository.PendingSyncSummary
import com.example.domain.repository.PreferencesRepository
import com.example.domain.repository.UserPreferencesState
import com.example.domain.rules.AnnouncementPolicy
import com.example.domain.rules.FeatureAccessPolicy
import com.example.domain.rules.FinancialAnalyticsEngine
import com.example.domain.rules.RegistrationStateMachine
import com.example.domain.rules.RoleAndEntitlementPolicy
import com.example.domain.util.PerformanceTelemetry
import com.example.ui.theme.ThemeMode
import com.google.firebase.firestore.FirebaseFirestoreException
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
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class SessionUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val businesses: List<BusinessProfile> = emptyList(),
    val activeBusiness: BusinessProfile? = null,
    val isOwnerAdmin: Boolean = false,
    val hasCustomerInsightsAccess: Boolean = false,
    val activeBanner: AnnouncementBanner? = null,
    val greetingPeriod: TimeGreetingPeriod = TimeGreetingPeriod.MORNING,
    val preferences: UserPreferencesState = UserPreferencesState(),
    val dashboardSummary: DashboardSummary = DashboardSummary(
        0, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0, 0L, 0L, emptyList(), emptyList()
    ),
    val pendingSyncSummary: PendingSyncSummary = PendingSyncSummary(),
    val ownerAccessState: OwnerAccessState = OwnerAccessState.Loading,
    val registrationState: RegistrationState = RegistrationState.IDENTITY_CREATED,
    val platformSettings: PlatformSettings = PlatformSettings(),
    val ownerMessages: List<OwnerMessageItem> = emptyList(),
    val unreadMessagesCount: Int = 0,
    val notifications: List<NotificationEventItem> = emptyList(),
    val unreadNotificationsCount: Int = 0,
    val userProfile: UserProfileItem? = null,
    val entitlementsMap: Map<String, FeatureEntitlementItem> = emptyMap(),
    val featureDecisions: Map<String, FeatureAccessDecision> = emptyMap(),
    val verificationApplications: List<VerificationApplicationItem> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainSessionViewModel(
    private val uid: String,
    private val email: String,
    private val displayName: String,
    private val businessRepository: BusinessRepository,
    private val operationsRepository: OperationsRepository,
    private val preferencesRepository: PreferencesRepository,
    private val marketplaceRepository: MarketplaceRepository? = null
) : ViewModel() {

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val authRefreshTrigger = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            val res = businessRepository.ensureUserProfileAndAdminBootstrap(uid, email, displayName)
            res.onFailure { _actionError.value = it.message }
        }
    }

    fun retrySessionBootstrap() {
        authRefreshTrigger.value += 1
        viewModelScope.launch {
            val res = businessRepository.ensureUserProfileAndAdminBootstrap(uid, email, displayName)
            res.onFailure { _actionError.value = it.message }
        }
    }

    private val businessesFlow = businessRepository.observeMyBusinesses(uid)
        .catch { err ->
            val fsErr = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsErr == null && err is CancellationException) throw err
            _actionError.value = (fsErr ?: err).message ?: "Failed to load businesses"
            emit(emptyList())
        }

    private val ownerAccessFlow = authRefreshTrigger.flatMapLatest {
        combine(
            businessRepository.observeOwnerAccessState(uid, email),
            businessRepository.observeIsOwnerAdmin(uid, email)
        ) { state, legacyAdmin ->
            when {
                state is OwnerAccessState.Authorized -> state
                state is OwnerAccessState.ErrorWithRetry -> state
                legacyAdmin -> OwnerAccessState.Authorized(email)
                else -> state
            }
        }
    }.onStart { emit(OwnerAccessState.Loading) }
        .catch { err ->
            val fsErr = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsErr == null && err is CancellationException) throw err
            emit(OwnerAccessState.ErrorWithRetry((fsErr ?: err).message ?: "Failed to verify owner authorization"))
        }

    private val userProfileFlow = businessRepository.observeUserProfile(uid)
        .onStart { emit(null) }
        .catch { emit(null) }

    private val announcementsFlow = businessRepository.observeActiveAnnouncements()
        .onStart { emit(emptyList()) }
        .catch { err ->
            val fsErr = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsErr == null && err is CancellationException) throw err
            emit(emptyList())
        }

    private val platformSettingsFlow = (marketplaceRepository?.observePlatformSettings() ?: flowOf(PlatformSettings()))
        .onStart { emit(PlatformSettings()) }
        .catch { emit(PlatformSettings()) }

    private val activeBusinessFlow = combine(businessesFlow, preferencesRepository.preferencesFlow) { businesses, prefs ->
        businesses.firstOrNull { it.id == prefs.activeBusinessId } ?: businesses.firstOrNull()
    }

    private val entitlementFlow = activeBusinessFlow.flatMapLatest { biz ->
        if (biz == null) flowOf<FeatureEntitlementItem?>(null)
        else businessRepository.observeFeatureEntitlement(biz.id, "customer_insights")
            .onStart { emit(null) }
    }

    private val entitlementsMapFlow = activeBusinessFlow.flatMapLatest { biz ->
        if (biz == null) flowOf(emptyMap())
        else businessRepository.observeAllEntitlementsForBusiness(biz.id)
            .onStart { emit(emptyMap()) }
            .catch { emit(emptyMap()) }
    }

    private val verificationAppsFlow = activeBusinessFlow.flatMapLatest { biz ->
        if (biz == null) flowOf(emptyList())
        else businessRepository.observeMyVerificationApplications(biz.id)
            .onStart { emit(emptyList()) }
            .catch { emit(emptyList()) }
    }

    private val inboxFlow = activeBusinessFlow.flatMapLatest { biz ->
        val bType = biz?.businessType ?: BusinessType.RETAILER
        combine(
            businessRepository.observeOwnerMessages(uid, bType).onStart { emit(emptyList()) },
            businessRepository.observeNotifications(uid).onStart { emit(emptyList()) }
        ) { msgs, notifs ->
            msgs to notifs
        }
    }

    private val analyticsFlow = activeBusinessFlow.flatMapLatest { biz ->
        if (biz == null) {
            flowOf(
                DashboardSummary(0, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0, 0L, 0L, emptyList(), emptyList()) to PendingSyncSummary()
            )
        } else {
            val baseData = combine(
                operationsRepository.observeProducts(biz.id),
                operationsRepository.observeCustomers(biz.id),
                operationsRepository.observeSuppliers(biz.id),
                operationsRepository.observeSales(biz.id),
                operationsRepository.observePurchases(biz.id)
            ) { prods, custs, sups, sales, purchases ->
                Tuple5(prods, custs, sups, sales, purchases)
            }
            combine(
                baseData,
                operationsRepository.observeExpenses(biz.id),
                operationsRepository.observePendingSyncSummary(biz.id)
            ) { tuple, expenses, syncSummary ->
                val summary = FinancialAnalyticsEngine.buildDashboardSummary(
                    products = tuple.first,
                    customers = tuple.second,
                    suppliers = tuple.third,
                    sales = tuple.fourth,
                    purchases = tuple.fifth,
                    expenses = expenses,
                    nowMs = System.currentTimeMillis()
                )
                summary to syncSummary
            }.flowOn(Dispatchers.Default)
        }
    }

    private val secondaryMetaFlow = combine(
        platformSettingsFlow,
        userProfileFlow,
        inboxFlow,
        entitlementsMapFlow,
        verificationAppsFlow
    ) { settings, profile, inbox, entMap, verApps ->
        Tuple5(settings, profile, inbox, entMap, verApps)
    }

    val uiState: StateFlow<SessionUiState> = combine(
        businessesFlow,
        preferencesRepository.preferencesFlow,
        ownerAccessFlow,
        announcementsFlow,
        entitlementFlow,
        analyticsFlow,
        secondaryMetaFlow
    ) { array ->
        @Suppress("UNCHECKED_CAST")
        val businesses = array[0] as List<BusinessProfile>
        val prefs = array[1] as UserPreferencesState
        val ownerAccess = array[2] as OwnerAccessState
        @Suppress("UNCHECKED_CAST")
        val announcements = array[3] as List<AnnouncementBanner>
        val entitlement = array[4] as FeatureEntitlementItem?
        @Suppress("UNCHECKED_CAST")
        val analyticsPair = array[5] as Pair<DashboardSummary, PendingSyncSummary>
        @Suppress("UNCHECKED_CAST")
        val meta = array[6] as Tuple5<PlatformSettings, UserProfileItem?, Pair<List<OwnerMessageItem>, List<NotificationEventItem>>, Map<String, FeatureEntitlementItem>, List<VerificationApplicationItem>>

        val settings = meta.first
        val userProfile = meta.second
        val ownerMessages = meta.third.first
        val notifications = meta.third.second
        val rawEntitlementsMap = meta.fourth
        val verificationApps = meta.fifth

        val mergedEntitlements = if (entitlement != null && FeatureKey.CUSTOMER_INSIGHTS.key !in rawEntitlementsMap) {
            rawEntitlementsMap + (FeatureKey.CUSTOMER_INSIGHTS.key to entitlement)
        } else {
            rawEntitlementsMap
        }

        val active = businesses.firstOrNull { it.id == prefs.activeBusinessId } ?: businesses.firstOrNull()
        val isAdmin = ownerAccess is OwnerAccessState.Authorized
        val nowMs = System.currentTimeMillis()
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val banner = AnnouncementPolicy.selectActiveBanner(
            announcements = announcements,
            businessType = active?.businessType ?: BusinessType.RETAILER,
            nowMs = nowMs
        )
        val decisionsMap = FeatureAccessPolicy.evaluateAll(
            business = active,
            entitlements = mergedEntitlements,
            settings = settings,
            nowMs = nowMs,
            isOwnerAdmin = isAdmin
        ).associateBy { it.featureKey }

        val insightsUnlocked = decisionsMap[FeatureKey.CUSTOMER_INSIGHTS.key]?.allowed
            ?: if (!settings.customerInsightsGateEnabled) true
            else RoleAndEntitlementPolicy.hasCustomerInsightsAccess(entitlement, isAdmin)

        val regState = RegistrationStateMachine.deriveState(
            isSignedIn = uid.isNotBlank(),
            isAuthenticating = false,
            hasUserProfile = userProfile != null || businesses.isNotEmpty(),
            activeBusiness = active
        )

        SessionUiState(
            isLoading = false,
            errorMessage = _actionError.value,
            businesses = businesses,
            activeBusiness = active,
            isOwnerAdmin = isAdmin,
            hasCustomerInsightsAccess = insightsUnlocked,
            activeBanner = banner,
            greetingPeriod = AnnouncementPolicy.greetingForLocalTime(hour),
            preferences = prefs,
            dashboardSummary = analyticsPair.first,
            pendingSyncSummary = analyticsPair.second,
            ownerAccessState = ownerAccess,
            registrationState = regState,
            platformSettings = settings,
            ownerMessages = ownerMessages,
            unreadMessagesCount = ownerMessages.count { it.readStatus == MessageReadStatus.UNREAD },
            notifications = notifications,
            unreadNotificationsCount = notifications.count { it.isUnread },
            userProfile = userProfile,
            entitlementsMap = mergedEntitlements,
            featureDecisions = decisionsMap,
            verificationApplications = verificationApps
        )
    }.onEach {
        PerformanceTelemetry.markUsableUi()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SessionUiState(isLoading = true)
    )

    fun createBusiness(
        name: String,
        businessType: BusinessType,
        city: String,
        phone: String,
        category: String,
        catalogSummary: String = "",
        moqText: String = "",
        onSuccess: (BusinessProfile) -> Unit = {}
    ) {
        viewModelScope.launch {
            val currentSettings = uiState.value.platformSettings
            if (!currentSettings.registrationEnabled) {
                _actionError.value = "New business registration is temporarily paused by the platform owner."
                return@launch
            }
            if (businessType == BusinessType.RETAILER && !currentSettings.retailerEnabled) {
                _actionError.value = "Retailer registration is disabled by platform configuration."
                return@launch
            }
            if (businessType == BusinessType.WHOLESALER && !currentSettings.wholesalerSignupEnabled) {
                _actionError.value = "Wholesaler registration is currently paused by platform configuration."
                return@launch
            }

            _isBusy.value = true
            _actionError.value = null
            val res = businessRepository.createBusiness(uid, name, businessType, city, phone, category, catalogSummary, moqText)
            res.onSuccess { biz ->
                preferencesRepository.setActiveBusinessId(biz.id)
                onSuccess(biz)
            }.onFailure { err ->
                _actionError.value = err.message ?: "Could not create business."
            }
            _isBusy.value = false
        }
    }

    fun selectActiveBusiness(businessId: String) {
        viewModelScope.launch {
            preferencesRepository.setActiveBusinessId(businessId)
        }
    }

    fun updateBusinessSettings(
        businessId: String,
        name: String,
        city: String,
        phone: String,
        category: String,
        taxRateBps: Int,
        allowNegativeStock: Boolean,
        onComplete: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = businessRepository.updateBusinessSettings(businessId, name, city, phone, category, taxRateBps, allowNegativeStock)
            res.onFailure { _actionError.value = it.message }
            _isBusy.value = false
            onComplete(res)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setLanguageCode(code: String) {
        viewModelScope.launch { preferencesRepository.setLanguageCode(code) }
    }

    fun markOwnerMessageAsRead(messageId: String) {
        viewModelScope.launch {
            businessRepository.markOwnerMessageAsRead(uid, messageId)
                .onFailure { _actionError.value = it.message ?: "Could not mark message as read" }
        }
    }

    fun markNotificationAsRead(eventId: String) {
        viewModelScope.launch {
            businessRepository.markNotificationAsRead(uid, eventId)
        }
    }

    fun triggerSync(businessId: String, onDone: (Result<Int>) -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = operationsRepository.syncPendingAndPullFromCloud(uid, businessId)
            operationsRepository.flushUserLevelOutbox(uid)
            res.onFailure { _actionError.value = it.message }
            _isBusy.value = false
            onDone(res)
        }
    }

    fun canUseFeature(featureKey: String): FeatureAccessDecision {
        val state = uiState.value
        return state.featureDecisions[featureKey] ?: FeatureAccessPolicy.evaluate(
            business = state.activeBusiness,
            entitlement = state.entitlementsMap[featureKey],
            settings = state.platformSettings,
            featureKey = featureKey,
            nowMs = System.currentTimeMillis(),
            isOwnerAdmin = state.isOwnerAdmin
        )
    }

    fun submitVerificationApplication(
        ownerName: String,
        phone: String,
        city: String,
        notes: String,
        evidenceUri: String,
        onDone: (Result<VerificationApplicationItem>) -> Unit = {}
    ) {
        val biz = uiState.value.activeBusiness
        if (biz == null) {
            onDone(Result.failure(IllegalStateException("Create your business profile before submitting verification.")))
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _actionError.value = null
            val res = businessRepository.submitVerificationApplication(
                uid = uid,
                business = biz,
                ownerName = ownerName,
                phone = phone,
                city = city,
                notes = notes,
                evidenceUri = evidenceUri
            )
            res.onFailure { _actionError.value = it.message ?: "Verification submission failed." }
            _isBusy.value = false
            onDone(res)
        }
    }

    fun clearError() {
        _actionError.value = null
    }

    private data class Tuple5<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)
}
