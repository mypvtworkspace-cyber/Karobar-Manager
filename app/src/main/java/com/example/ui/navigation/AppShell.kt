package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.AppContainer
import com.example.data.sync.KarobarSyncWorker
import com.example.domain.model.AdPlacement
import com.example.domain.model.FeatureAccessDecision
import com.example.domain.model.TicketType
import com.example.domain.rules.RoleAndEntitlementPolicy
import com.example.ui.ai.AiBusinessAdvisorScreen
import com.example.ui.components.FeatureAccessGateDialog
import com.example.ui.components.InboxBellButton
import com.example.ui.dashboard.BusinessDashboardScreen
import com.example.ui.dashboard.WholesalerDashboardScreen
import com.example.ui.inbox.MessagesInboxScreen
import com.example.ui.insights.CustomerInsightsScreen
import com.example.ui.inventory.ProductsInventoryScreen
import com.example.ui.khata.UdhaarKhataScreen
import com.example.ui.marketplace.BestWholesalersScreen
import com.example.ui.marketplace.DiscoverWholesalersScreen
import com.example.ui.onboarding.WelcomeOnboardingScreen
import com.example.ui.owner.OwnerControlCenterScreen
import com.example.ui.pos.PosTerminalScreen
import com.example.ui.purchases.PurchasesReportsScreen
import com.example.ui.settings.MoreHubSettingsScreen
import com.example.ui.settings.MyProfileAndVerificationScreen
import com.example.ui.support.AdvertiseWithUsScreen
import com.example.ui.support.ContactOwnerScreen
import com.example.ui.support.GoogleBackupRestoreScreen
import com.example.ui.theme.KarobarManagerTheme
import com.example.ui.theme.LocalKarobarStrings
import com.example.ui.viewmodel.AiAdvisorViewModel
import com.example.ui.viewmodel.MainSessionViewModel
import com.example.ui.viewmodel.MarketplaceViewModel
import com.example.ui.viewmodel.OperationsViewModel
import com.example.ui.viewmodel.OwnerViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KarobarAppRoot(
    uid: String,
    email: String,
    displayName: String,
    appContainer: AppContainer,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val sessionViewModel: MainSessionViewModel = viewModel(
        key = "session_$uid",
        factory = viewModelFactory {
            initializer {
                MainSessionViewModel(
                    uid = uid,
                    email = email,
                    displayName = displayName,
                    businessRepository = appContainer.businessRepository,
                    operationsRepository = appContainer.operationsRepository,
                    preferencesRepository = appContainer.preferencesRepository,
                    marketplaceRepository = appContainer.marketplaceRepository
                )
            }
        }
    )

    val session by sessionViewModel.uiState.collectAsStateWithLifecycle()
    val isBusy by sessionViewModel.isBusy.collectAsStateWithLifecycle()
    val actionError by sessionViewModel.actionError.collectAsStateWithLifecycle()
    var showCreateBusiness by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(session.platformSettings.offlineSyncIntervalMinutes) {
        KarobarSyncWorker.schedulePeriodicSync(
            context = context,
            intervalMinutes = session.platformSettings.offlineSyncIntervalMinutes
        )
    }

    KarobarManagerTheme(
        themeMode = session.preferences.themeMode,
        languageCode = session.preferences.languageCode
    ) {
        if (session.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@KarobarManagerTheme
        }

        val activeBusiness = session.activeBusiness
        var postOnboardingMessage by rememberSaveable { mutableStateOf<String?>(null) }
        if (activeBusiness == null || showCreateBusiness) {
            WelcomeOnboardingScreen(
                isBusy = isBusy,
                errorMessage = actionError,
                onCreateBusiness = { name, type, city, phone, cat, catalog, moq, wantsSponsor, sponsorHeadline ->
                    sessionViewModel.createBusiness(name, type, city, phone, cat, catalog, moq) { createdBiz ->
                        showCreateBusiness = false
                        val idLabel = createdBiz.profileId.ifBlank { "Pending Server Allocation" }
                        postOnboardingMessage = "Profile $idLabel created. Open My Profile to view ID & verification."
                        if (wantsSponsor) {
                            scope.launch {
                                val res = appContainer.marketplaceRepository.submitSponsorApplication(
                                    applicantUid = uid,
                                    business = createdBiz,
                                    contactName = createdBiz.name,
                                    contactPhone = phone,
                                    city = city,
                                    category = cat,
                                    packageTier = "Gold Partner",
                                    headline = sponsorHeadline,
                                    message = "Opted in during business onboarding",
                                    targetPlacement = AdPlacement.BEST_WHOLESALERS,
                                    budgetPaisa = session.platformSettings.sponsorshipFeePaisa
                                )
                                postOnboardingMessage = res.fold(
                                    onSuccess = { "Profile $idLabel & sponsor interest submitted for ${createdBiz.name}." },
                                    onFailure = { "Business $idLabel created, but sponsor request failed: ${it.message ?: "error"}" }
                                )
                            }
                        }
                    }
                },
                onCancelIfExisting = if (activeBusiness != null) { { showCreateBusiness = false } } else null,
                platformSettings = session.platformSettings
            )
            return@KarobarManagerTheme
        }

        val opsViewModel: OperationsViewModel = viewModel(
            key = "ops_${uid}_${activeBusiness.id}",
            factory = viewModelFactory {
                initializer {
                    OperationsViewModel(uid, activeBusiness.id, appContainer.operationsRepository)
                }
            }
        )
        val isWholesaler = RoleAndEntitlementPolicy.isWholesalerDashboardActive(activeBusiness)
        val marketplaceViewModel: MarketplaceViewModel = viewModel(
            key = "mkt_${uid}_$isWholesaler",
            factory = viewModelFactory {
                initializer {
                    MarketplaceViewModel(
                        uid = uid,
                        isWholesaler = isWholesaler,
                        marketplaceRepository = appContainer.marketplaceRepository,
                        supportRepository = appContainer.supportRepository,
                        preferencesRepository = appContainer.preferencesRepository
                    )
                }
            }
        )
        val aiViewModel: AiAdvisorViewModel = viewModel(
            key = "ai_$uid",
            factory = viewModelFactory {
                initializer { AiAdvisorViewModel(appContainer.aiAdvisorRepository) }
            }
        )
        // Properly keyed OwnerViewModel independent of transient UI rebuilds so Owner Portal never crashes or auto-exits
        val ownerViewModel: OwnerViewModel = viewModel(
            key = "owner_$uid",
            factory = viewModelFactory {
                initializer {
                    OwnerViewModel(
                        actorUid = uid,
                        actorEmail = email,
                        ownerAdminRepository = appContainer.ownerAdminRepository,
                        marketplaceRepository = appContainer.marketplaceRepository
                    )
                }
            }
        )

        val opsState by opsViewModel.uiState.collectAsStateWithLifecycle()
        val cartState by opsViewModel.cart.collectAsStateWithLifecycle()
        val lastSale by opsViewModel.lastCompletedSale.collectAsStateWithLifecycle()
        val opsBusy by opsViewModel.isBusy.collectAsStateWithLifecycle()
        val opsMsg by opsViewModel.message.collectAsStateWithLifecycle()

        val mktState by marketplaceViewModel.uiState.collectAsStateWithLifecycle()
        val mktMsg by marketplaceViewModel.actionMessage.collectAsStateWithLifecycle()
        val aiState by aiViewModel.uiState.collectAsStateWithLifecycle()
        val ownerState by ownerViewModel.uiState.collectAsStateWithLifecycle()
        val ownerMsg by ownerViewModel.statusMessage.collectAsStateWithLifecycle()
        val ownerBusy by ownerViewModel.isBusy.collectAsStateWithLifecycle()

        val snackbarHostState = remember { SnackbarHostState() }
        LaunchedEffect(opsMsg) {
            opsMsg?.let {
                snackbarHostState.showSnackbar(it)
                opsViewModel.clearMessage()
            }
        }
        LaunchedEffect(mktMsg) {
            mktMsg?.let {
                snackbarHostState.showSnackbar(it)
                marketplaceViewModel.clearMessage()
            }
        }
        LaunchedEffect(ownerMsg) {
            ownerMsg?.let {
                snackbarHostState.showSnackbar(it)
                ownerViewModel.clearMessage()
            }
        }
        LaunchedEffect(actionError) {
            actionError?.let {
                snackbarHostState.showSnackbar(it)
                sessionViewModel.clearError()
            }
        }
        LaunchedEffect(postOnboardingMessage) {
            postOnboardingMessage?.let {
                snackbarHostState.showSnackbar(it)
                postOnboardingMessage = null
            }
        }

        val navController = rememberNavController()
        val backEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backEntry?.destination?.route ?: AppRoute.Home.route
        val strings = LocalKarobarStrings.current
        var lockedDecisionDialog by remember { mutableStateOf<FeatureAccessDecision?>(null) }

        val navigateTopTab: (AppRoute) -> Unit = { target ->
            navController.navigate(target.route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
        val navigateAnyRoute: (AppRoute) -> Unit = { route ->
            if (PrimaryNavTabs.any { it.route == route }) navigateTopTab(route)
            else navController.navigate(route.route) { launchSingleTop = true }
        }

        val tabLabel: (String) -> String = { key ->
            when (key) {
                "home" -> strings.tabHome
                "sales" -> strings.tabSales
                "products" -> strings.tabProducts
                "customers" -> strings.tabCustomers
                else -> strings.tabMore
            }
        }

        val isPrimaryTab = PrimaryNavTabs.any { it.route.route == currentRoute }
        val totalUnread = session.unreadMessagesCount + session.unreadNotificationsCount

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.testTag("adaptive_navigation_rail")) {
                        PrimaryNavTabs.forEach { tab ->
                            val label = tabLabel(tab.labelResKey)
                            NavigationRailItem(
                                selected = currentRoute == tab.route.route,
                                onClick = { navigateTopTab(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = label) },
                                label = { Text(label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets.statusBars,
                    topBar = {
                        if (!isPrimaryTab) {
                            TopAppBar(
                                title = {
                                    Text(
                                        when (currentRoute) {
                                            AppRoute.PurchasesReports.route -> "Purchases & Reports"
                                            AppRoute.DiscoverWholesalers.route -> strings.discoverWholesalers
                                            AppRoute.BestWholesalers.route -> strings.bestWholesalers
                                            AppRoute.CustomerInsights.route -> strings.customerInsights
                                            AppRoute.AiAdvisor.route -> strings.aiAdvisor
                                            AppRoute.AdvertiseWithUs.route -> "Sponsor & Advertising"
                                            AppRoute.ContactOwner.route -> "Contact Owner"
                                            AppRoute.GoogleBackup.route -> "Cloud Backup & Restore"
                                            AppRoute.OwnerControlCenter.route -> strings.ownerControlCenter
                                            AppRoute.MessagesInbox.route -> "Inbox & Notifications"
                                            AppRoute.MyProfile.route -> strings.myProfileTitle
                                            else -> strings.appTitle
                                        }
                                    )
                                },
                                navigationIcon = {
                                    IconButton(
                                        onClick = { navController.popBackStack() },
                                        modifier = Modifier.testTag("top_bar_back")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                                    }
                                },
                                actions = {
                                    if (currentRoute != AppRoute.MessagesInbox.route) {
                                        InboxBellButton(
                                            unreadCount = totalUnread,
                                            onClick = { navigateAnyRoute(AppRoute.MessagesInbox) }
                                        )
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                            )
                        }
                    },
                    bottomBar = {
                        if (!useRail && isPrimaryTab) {
                            NavigationBar(
                                windowInsets = WindowInsets.navigationBars,
                                modifier = Modifier.testTag("adaptive_bottom_nav")
                            ) {
                                PrimaryNavTabs.forEach { tab ->
                                    val label = tabLabel(tab.labelResKey)
                                    NavigationBarItem(
                                        selected = currentRoute == tab.route.route,
                                        onClick = { navigateTopTab(tab.route) },
                                        icon = { Icon(tab.icon, contentDescription = label) },
                                        label = { Text(label, maxLines = 1) },
                                        modifier = Modifier.testTag(tab.testTag)
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = AppRoute.Home.route,
                        modifier = Modifier.fillMaxSize().padding(innerPadding)
                    ) {
                        composable(AppRoute.Home.route) {
                            if (isWholesaler) {
                                val myListing = mktState.discoverWholesalers.firstOrNull { it.businessId == activeBusiness.id }
                                WholesalerDashboardScreen(
                                    session = session,
                                    business = activeBusiness,
                                    myListing = myListing,
                                    enquiries = mktState.enquiries,
                                    onRespondToEnquiry = { id, sum, amt -> marketplaceViewModel.respondToEnquiry(id, sum, amt) },
                                    onNavigate = navigateAnyRoute,
                                    onSyncNow = { sessionViewModel.triggerSync(activeBusiness.id) },
                                    onFeatureLocked = { lockedDecisionDialog = it }
                                )
                            } else {
                                BusinessDashboardScreen(
                                    session = session,
                                    business = activeBusiness,
                                    bestWholesalers = mktState.bestWholesalers,
                                    activePromotions = mktState.activePromotions,
                                    recentLedger = opsState.ledgerEntries,
                                    onNavigate = navigateAnyRoute,
                                    onSyncNow = { sessionViewModel.triggerSync(activeBusiness.id) },
                                    deliverableAds = mktState.deliverableAds,
                                    onAdImpression = { marketplaceViewModel.recordAdImpression(it) },
                                    onAdClick = { marketplaceViewModel.recordAdClick(it.campaignId) },
                                    onFeatureLocked = { lockedDecisionDialog = it }
                                )
                            }
                        }
                        composable(AppRoute.SalesPos.route) {
                            PosTerminalScreen(
                                business = activeBusiness,
                                opsState = opsState,
                                cart = cartState,
                                lastCompletedSale = lastSale,
                                isBusy = opsBusy,
                                viewModel = opsViewModel,
                                onNavigateToProducts = { navigateTopTab(AppRoute.Products) }
                            )
                        }
                        composable(AppRoute.Products.route) {
                            ProductsInventoryScreen(opsState = opsState, viewModel = opsViewModel)
                        }
                        composable(AppRoute.CustomersKhata.route) {
                            UdhaarKhataScreen(
                                businessName = activeBusiness.name,
                                opsState = opsState,
                                viewModel = opsViewModel
                            )
                        }
                        composable(AppRoute.MoreHub.route) {
                            MoreHubSettingsScreen(
                                session = session,
                                business = activeBusiness,
                                viewModel = sessionViewModel,
                                onNavigate = navigateAnyRoute,
                                onAddAnotherBusiness = { showCreateBusiness = true },
                                onSignOut = onSignOut,
                                onFeatureLocked = { lockedDecisionDialog = it }
                            )
                        }
                        composable(AppRoute.PurchasesReports.route) {
                            PurchasesReportsScreen(opsState = opsState, viewModel = opsViewModel)
                        }
                        composable(AppRoute.DiscoverWholesalers.route) {
                            DiscoverWholesalersScreen(
                                uid = uid,
                                session = session,
                                business = activeBusiness,
                                marketplaceState = mktState,
                                viewModel = marketplaceViewModel,
                                onNavigateRoute = navigateAnyRoute
                            )
                        }
                        composable(AppRoute.BestWholesalers.route) {
                            BestWholesalersScreen(
                                uid = uid,
                                session = session,
                                business = activeBusiness,
                                marketplaceState = mktState,
                                viewModel = marketplaceViewModel,
                                onNavigateRoute = navigateAnyRoute
                            )
                        }
                        composable(AppRoute.CustomerInsights.route) {
                            CustomerInsightsScreen(
                                session = session,
                                business = activeBusiness,
                                opsState = opsState,
                                marketplaceViewModel = marketplaceViewModel,
                                onViewMyProfile = { navigateAnyRoute(AppRoute.MyProfile) }
                            )
                        }
                        composable(AppRoute.AiAdvisor.route) {
                            AiBusinessAdvisorScreen(
                                session = session,
                                business = activeBusiness,
                                opsState = opsState,
                                aiState = aiState,
                                viewModel = aiViewModel,
                                onViewMyProfile = { navigateAnyRoute(AppRoute.MyProfile) },
                                onContactOwner = { navigateAnyRoute(AppRoute.ContactOwner) }
                            )
                        }
                        composable(AppRoute.AdvertiseWithUs.route) {
                            AdvertiseWithUsScreen(
                                business = activeBusiness,
                                marketplaceState = mktState,
                                viewModel = marketplaceViewModel
                            )
                        }
                        composable(AppRoute.ContactOwner.route) {
                            ContactOwnerScreen(
                                business = activeBusiness,
                                marketplaceState = mktState,
                                viewModel = marketplaceViewModel
                            )
                        }
                        composable(AppRoute.GoogleBackup.route) {
                            GoogleBackupRestoreScreen(
                                session = session,
                                business = activeBusiness,
                                userEmail = email,
                                onSyncAndRestore = { sessionViewModel.triggerSync(activeBusiness.id) }
                            )
                        }
                        composable(AppRoute.MessagesInbox.route) {
                            MessagesInboxScreen(
                                session = session,
                                onMarkMessageRead = { sessionViewModel.markOwnerMessageAsRead(it) },
                                onMarkNotificationRead = { sessionViewModel.markNotificationAsRead(it) },
                                onNavigateRoute = navigateAnyRoute
                            )
                        }
                        composable(AppRoute.MyProfile.route) {
                            MyProfileAndVerificationScreen(
                                uid = uid,
                                userEmail = email,
                                session = session,
                                business = activeBusiness,
                                isBusy = isBusy,
                                onSubmitVerification = { ownerName, phone, city, notes, evidenceUri, onDone ->
                                    sessionViewModel.submitVerificationApplication(
                                        ownerName = ownerName,
                                        phone = phone,
                                        city = city,
                                        notes = notes,
                                        evidenceUri = evidenceUri
                                    ) { result ->
                                        onDone(result.isSuccess)
                                    }
                                },
                                onLockedFeatureClick = { lockedDecisionDialog = it },
                                onContactOwner = { navigateAnyRoute(AppRoute.ContactOwner) }
                            )
                        }
                        composable(AppRoute.OwnerControlCenter.route) {
                            OwnerControlCenterScreen(
                                isOwnerAdmin = session.isOwnerAdmin,
                                state = ownerState,
                                viewModel = ownerViewModel,
                                ownerAccessState = session.ownerAccessState,
                                onRetryAccess = { sessionViewModel.retrySessionBootstrap() },
                                isBusy = ownerBusy
                            )
                        }
                    }
                }
            }
        }

        lockedDecisionDialog?.let { decision ->
            FeatureAccessGateDialog(
                decision = decision,
                business = activeBusiness,
                platformSettings = session.platformSettings,
                isUrdu = session.preferences.languageCode == "ur",
                onDismiss = { lockedDecisionDialog = null },
                onViewMyProfile = { navigateAnyRoute(AppRoute.MyProfile) },
                onSubmitSupportTicket = { subject, message, onDone ->
                    marketplaceViewModel.submitSupportTicket(
                        business = activeBusiness,
                        ticketType = TicketType.FEATURE_ACCESS,
                        featureKey = decision.featureKey,
                        subject = subject,
                        message = message,
                        onDone = onDone
                    )
                }
            )
        }
    }
}
