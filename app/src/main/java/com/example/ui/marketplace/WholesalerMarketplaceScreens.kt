package com.example.ui.marketplace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.AdPlacement
import com.example.domain.model.BusinessProfile
import com.example.domain.model.EnquiryItem
import com.example.domain.model.FeatureKey
import com.example.domain.model.TicketType
import com.example.domain.model.WholesalerListing
import com.example.domain.rules.AdDeliveryEngine
import com.example.domain.rules.RoleAndEntitlementPolicy
import com.example.domain.rules.WholesalerRankingPolicy
import com.example.domain.util.MoneyUtils
import com.example.ui.components.AdCampaignCard
import com.example.ui.components.AnnouncementOrGreetingBanner
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ProfileIdBadgeChip
import com.example.ui.components.SponsoredBadge
import com.example.ui.components.resolveInternalAdRoute
import com.example.ui.navigation.AppRoute
import com.example.ui.theme.LocalKarobarColors
import com.example.ui.theme.LocalKarobarStrings
import com.example.ui.viewmodel.MarketplaceUiState
import com.example.ui.viewmodel.MarketplaceViewModel
import com.example.ui.viewmodel.SessionUiState

@Composable
fun DiscoverWholesalersScreen(
    uid: String,
    session: SessionUiState,
    business: BusinessProfile,
    marketplaceState: MarketplaceUiState,
    viewModel: MarketplaceViewModel,
    onNavigateRoute: (AppRoute) -> Unit = {}
) {
    WholesalerDirectoryBaseScreen(
        title = LocalKarobarStrings.current.discoverWholesalers,
        subtitle = "Browse all owner-approved wholesale suppliers",
        isRankedBestView = false,
        placement = AdPlacement.DISCOVER_WHOLESALERS,
        listings = marketplaceState.discoverWholesalers,
        enquiries = marketplaceState.enquiries,
        marketplaceState = marketplaceState,
        uid = uid,
        session = session,
        business = business,
        viewModel = viewModel,
        onNavigateRoute = onNavigateRoute,
        testTag = "discover_wholesalers_screen"
    )
}

@Composable
fun BestWholesalersScreen(
    uid: String,
    session: SessionUiState,
    business: BusinessProfile,
    marketplaceState: MarketplaceUiState,
    viewModel: MarketplaceViewModel,
    onNavigateRoute: (AppRoute) -> Unit = {}
) {
    WholesalerDirectoryBaseScreen(
        title = LocalKarobarStrings.current.bestWholesalers,
        subtitle = "Active sponsorships appear cleanly badged alongside verified organic retailer ratings",
        isRankedBestView = true,
        placement = AdPlacement.BEST_WHOLESALERS,
        listings = marketplaceState.bestWholesalers,
        enquiries = marketplaceState.enquiries,
        marketplaceState = marketplaceState,
        uid = uid,
        session = session,
        business = business,
        viewModel = viewModel,
        onNavigateRoute = onNavigateRoute,
        testTag = "best_wholesalers_screen"
    )
}

@Composable
private fun WholesalerDirectoryBaseScreen(
    title: String,
    subtitle: String,
    isRankedBestView: Boolean,
    placement: AdPlacement,
    listings: List<WholesalerListing>,
    enquiries: List<EnquiryItem>,
    marketplaceState: MarketplaceUiState,
    uid: String,
    session: SessionUiState,
    business: BusinessProfile,
    viewModel: MarketplaceViewModel,
    onNavigateRoute: (AppRoute) -> Unit,
    testTag: String
) {
    val strings = LocalKarobarStrings.current
    val isUrdu = session.preferences.languageCode == "ur"
    val marketDecision = session.featureDecisions[FeatureKey.WHOLESALER_MARKETPLACE.key]
    if (marketDecision != null && !marketDecision.allowed) {
        val idLabel = business.profileId.ifBlank { strings.pendingServerAllocation }
        var requestSent by remember { mutableStateOf(false) }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp)
                .testTag("${testTag}_locked"),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = strings.featureLockedTitle, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(44.dp))
                    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    ProfileIdBadgeChip(
                        profileId = business.profileId,
                        verificationStatus = business.verificationStatus,
                        onClick = { onNavigateRoute(AppRoute.MyProfile) }
                    )
                    Text(
                        text = if (isUrdu) marketDecision.reasonMessageUr else marketDecision.reasonMessageEn,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        enabled = !requestSent,
                        onClick = {
                            viewModel.submitSupportTicket(
                                business = business,
                                ticketType = TicketType.FEATURE_ACCESS,
                                featureKey = FeatureKey.WHOLESALER_MARKETPLACE.key,
                                subject = "Marketplace Unlock Request [$idLabel]",
                                message = "Requesting access to $title for $idLabel (${business.name})."
                            ) { requestSent = true }
                        },
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("marketplace_contact_owner_button")
                    ) {
                        Icon(Icons.Filled.SupportAgent, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (requestSent) "Sent to Owner" else strings.contactOwnerLabel)
                    }
                    OutlinedButton(
                        onClick = { onNavigateRoute(AppRoute.MyProfile) },
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("marketplace_view_profile_button")
                    ) {
                        Icon(Icons.Filled.Person, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.viewMyProfileLabel)
                    }
                }
            }
        }
        return
    }

    var search by remember { mutableStateOf("") }
    var cityFilter by remember { mutableStateOf("All") }
    var categoryFilter by remember { mutableStateOf("All") }
    var ratingTarget by remember { mutableStateOf<WholesalerListing?>(null) }
    var enquiryTarget by remember { mutableStateOf<WholesalerListing?>(null) }
    val compareList = remember { mutableStateListOf<WholesalerListing>() }
    var showCompareDialog by remember { mutableStateOf(false) }

    val cities = remember(listings) { listOf("All") + listings.map { it.city }.distinct().sorted() }
    val filtered = remember(listings, search, cityFilter, categoryFilter, isRankedBestView) {
        val base = WholesalerRankingPolicy.filterApprovedDirectory(listings, search, cityFilter, categoryFilter)
        if (isRankedBestView) WholesalerRankingPolicy.rankBestWholesalers(base, System.currentTimeMillis()) else base
    }
    val nowMs = System.currentTimeMillis()
    val eligibleAds = remember(
        marketplaceState.deliverableAds,
        marketplaceState.platformSettings,
        placement,
        business.businessType,
        business.city,
        session.preferences.dailyAdImpressions
    ) {
        AdDeliveryEngine.selectEligibleAds(
            campaigns = marketplaceState.deliverableAds,
            settings = marketplaceState.platformSettings,
            placement = placement,
            viewerBusinessType = business.businessType,
            viewerCity = business.city,
            dailyImpressionCounts = session.preferences.dailyAdImpressions,
            nowMs = System.currentTimeMillis()
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag(testTag),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AnnouncementOrGreetingBanner(
                announcement = session.activeBanner,
                greetingPeriod = session.greetingPeriod,
                businessName = business.name
            )
        }

        if (eligibleAds.isNotEmpty()) {
            items(eligibleAds.take(2), key = { it.campaignId }) { ad ->
                AdCampaignCard(
                    campaign = ad,
                    onImpression = { viewModel.recordAdImpression(it) },
                    onClick = { clicked ->
                        viewModel.recordAdClick(clicked.campaignId)
                        resolveInternalAdRoute(clicked.destinationUrl)?.let(onNavigateRoute)
                    }
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.headlineMedium)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (compareList.size >= 2) {
                    Button(onClick = { showCompareDialog = true }) {
                        Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Compare (${compareList.size})")
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("Search wholesaler, city, items...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(cities) { city ->
                    FilterChip(selected = cityFilter == city, onClick = { cityFilter = city }, label = { Text(city) })
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.LocalShipping,
                    title = "No Approved Wholesalers Found",
                    description = "Approved mandi suppliers matching your filters will appear here."
                )
            }
        } else {
            items(filtered, key = { it.businessId }) { item ->
                val isSponsored = item.isActivelySponsored(nowMs)
                val isCompared = compareList.any { it.businessId == item.businessId }
                val canRate = RoleAndEntitlementPolicy.canRateWholesaler(item, uid)
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        width = if (isSponsored && isRankedBestView) 1.5.dp else 1.dp,
                        color = if (isSponsored && isRankedBestView) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                if (isSponsored) {
                                    SponsoredBadge()
                                    Spacer(Modifier.height(4.dp))
                                }
                                Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("${item.category} • ${item.city}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Filled.Star, contentDescription = null, tint = LocalKarobarColors.current.gold, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (item.ratingCount > 0) "${String.format(java.util.Locale.US, "%.1f", item.ratingAvg)} (${item.ratingCount})" else "New",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }

                        Text(item.catalogSummary, style = MaterialTheme.typography.bodyMedium)
                        Text("MOQ: ${item.moqText}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { enquiryTarget = item },
                                modifier = Modifier.weight(1f).testTag("enquire_${item.businessId}")
                            ) {
                                Icon(Icons.Filled.QuestionAnswer, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Enquire")
                            }
                            if (canRate) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.selectWholesalerForReviews(item.businessId)
                                        ratingTarget = item
                                    },
                                    modifier = Modifier.testTag("rate_${item.businessId}")
                                ) {
                                    Text("Rate")
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    if (isCompared) compareList.removeAll { it.businessId == item.businessId }
                                    else if (compareList.size < 3) compareList.add(item)
                                }
                            ) {
                                Text(if (isCompared) "Added" else "Compare")
                            }
                        }
                    }
                }
            }
        }

        if (enquiries.isNotEmpty()) {
            item {
                Spacer(Modifier.height(6.dp))
                Text("My Sent Quote Enquiries", style = MaterialTheme.typography.titleMedium)
            }
            items(enquiries.take(10), key = { it.id }) { enq ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${enq.wholesalerName} • ${enq.status.name}", style = MaterialTheme.typography.titleSmall)
                        Text("Items: ${enq.requestedItems}", style = MaterialTheme.typography.bodySmall)
                        if (enq.quoteAmountPaisa > 0L) {
                            Text(
                                "Quote: ${MoneyUtils.formatPkr(enq.quoteAmountPaisa)} — ${enq.quoteSummary}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }

    enquiryTarget?.let { target ->
        var items by remember { mutableStateOf("") }
        var msg by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { enquiryTarget = null },
            title = { Text("Request Quote from ${target.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = items, onValueChange = { items = it }, label = { Text("Requested Items & Quantities *") }, minLines = 2)
                    OutlinedTextField(value = msg, onValueChange = { msg = it }, label = { Text("Delivery City / Notes") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (items.isNotBlank()) {
                        viewModel.sendEnquiry(business, target, items, msg) { enquiryTarget = null }
                    }
                }) { Text("Send Enquiry") }
            },
            dismissButton = { TextButton(onClick = { enquiryTarget = null }) { Text("Cancel") } }
        )
    }

    ratingTarget?.let { target ->
        var stars by remember { mutableIntStateOf(5) }
        var comment by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { ratingTarget = null },
            title = { Text("Rate ${target.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..5).forEach { s ->
                            IconButton(onClick = { stars = s }) {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = "$s stars",
                                    tint = if (s <= stars) LocalKarobarColors.current.gold else MaterialTheme.colorScheme.outlineVariant
                                )
                            }
                        }
                    }
                    OutlinedTextField(value = comment, onValueChange = { comment = it }, label = { Text("Review comment") }, minLines = 2)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.submitReview(target, business.name, stars, comment) { ratingTarget = null }
                }) { Text("Submit Rating") }
            },
            dismissButton = { TextButton(onClick = { ratingTarget = null }) { Text("Cancel") } }
        )
    }

    if (showCompareDialog) {
        AlertDialog(
            onDismissRequest = { showCompareDialog = false },
            title = { Text("Wholesaler Comparison") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    compareList.forEach { w ->
                        Card(shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                            Column(Modifier.padding(10.dp)) {
                                Text(w.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("${w.city} • Rating: ${String.format(java.util.Locale.US, "%.1f", w.ratingAvg)}★ (${w.ratingCount})")
                                Text("MOQ: ${w.moqText}", style = MaterialTheme.typography.bodySmall)
                                Text(w.catalogSummary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { showCompareDialog = false }) { Text("Close") } }
        )
    }
}
