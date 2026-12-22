package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AdCampaignItem
import com.example.domain.model.AdPlacement
import com.example.domain.model.BusinessProfile
import com.example.domain.model.FeatureAccessDecision
import com.example.domain.model.FeatureKey
import com.example.domain.model.LedgerEntryRecord
import com.example.domain.model.PromotionItem
import com.example.domain.model.VerificationStatus
import com.example.domain.model.WholesalerListing
import com.example.domain.rules.AdDeliveryEngine
import com.example.domain.util.MoneyUtils
import com.example.ui.components.AdCampaignCard
import com.example.ui.components.AnnouncementOrGreetingBanner
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.InboxBellButton
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.ProfileIdBadgeChip
import com.example.ui.components.SponsoredBadge
import com.example.ui.components.SyncStatusBadge
import com.example.ui.components.resolveInternalAdRoute
import com.example.ui.navigation.AppRoute
import com.example.ui.theme.LocalKarobarColors
import com.example.ui.theme.LocalKarobarStrings
import com.example.ui.theme.MoneyTextStyle
import com.example.ui.viewmodel.SessionUiState

@Composable
fun BusinessDashboardScreen(
    session: SessionUiState,
    business: BusinessProfile,
    bestWholesalers: List<WholesalerListing>,
    activePromotions: List<PromotionItem>,
    recentLedger: List<LedgerEntryRecord>,
    onNavigate: (AppRoute) -> Unit,
    onSyncNow: () -> Unit,
    deliverableAds: List<AdCampaignItem> = emptyList(),
    onAdImpression: (String) -> Unit = {},
    onAdClick: (AdCampaignItem) -> Unit = {},
    onFeatureLocked: (FeatureAccessDecision) -> Unit = {}
) {
    val strings = LocalKarobarStrings.current
    val extended = LocalKarobarColors.current
    val summary = session.dashboardSummary
    val totalUnread = session.unreadMessagesCount + session.unreadNotificationsCount

    fun navigateIfAllowed(featureKey: FeatureKey, route: AppRoute) {
        val decision = session.featureDecisions[featureKey.key]
        if (decision == null || decision.allowed) {
            onNavigate(route)
        } else {
            onFeatureLocked(decision)
        }
    }

    val eligibleBannerAds = remember(
        deliverableAds,
        session.platformSettings,
        business.businessType,
        business.city,
        session.preferences.dailyAdImpressions
    ) {
        AdDeliveryEngine.selectEligibleAds(
            campaigns = deliverableAds,
            settings = session.platformSettings,
            placement = AdPlacement.RETAILER_DASHBOARD_BANNER,
            viewerBusinessType = business.businessType,
            viewerCity = business.city,
            dailyImpressionCounts = session.preferences.dailyAdImpressions,
            nowMs = System.currentTimeMillis()
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("retailer_dashboard_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = business.name,
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${business.category} • ${business.city}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InboxBellButton(unreadCount = totalUnread, onClick = { onNavigate(AppRoute.MessagesInbox) })
                    SyncStatusBadge(summary = session.pendingSyncSummary, onSyncClick = onSyncNow)
                }
            }
            Spacer(Modifier.height(8.dp))
            ProfileIdBadgeChip(
                profileId = business.profileId,
                verificationStatus = business.verificationStatus,
                onClick = { onNavigate(AppRoute.MyProfile) },
                modifier = Modifier.testTag("dashboard_profile_chip")
            )
        }

        if (business.verificationStatus != VerificationStatus.VERIFIED && !session.isOwnerAdmin) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(AppRoute.MyProfile) }
                        .testTag("dashboard_verification_notice_card"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = extended.warningContainer.copy(alpha = 0.7f)),
                    border = BorderStroke(1.dp, extended.warning.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Verification: ${business.verificationStatus.name}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Your ID ${business.profileId.ifBlank { strings.pendingServerAllocation }} is ready. Tap to View My Profile or submit verification.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Filled.Lock, contentDescription = "View My Profile", tint = extended.warning)
                    }
                }
            }
        }

        item {
            AnnouncementOrGreetingBanner(
                announcement = session.activeBanner,
                greetingPeriod = session.greetingPeriod,
                businessName = business.name
            )
        }

        if (eligibleBannerAds.isNotEmpty()) {
            items(eligibleBannerAds.take(2), key = { it.campaignId }) { ad ->
                AdCampaignCard(
                    campaign = ad,
                    onImpression = onAdImpression,
                    onClick = { clicked ->
                        onAdClick(clicked)
                        resolveInternalAdRoute(clicked.destinationUrl)?.let(onNavigate)
                    }
                )
            }
        }

        // Quick Actions (No "Promote My Business" CTA for Retailers)
        item {
            Text("Quick Actions", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    val locked = session.featureDecisions[FeatureKey.POS_BILLING.key]?.allowed == false
                    QuickActionPill("New Sale (POS)", Icons.Filled.PointOfSale, MaterialTheme.colorScheme.primary, "quick_pos", isLocked = locked) {
                        navigateIfAllowed(FeatureKey.POS_BILLING, AppRoute.SalesPos)
                    }
                }
                item {
                    val locked = session.featureDecisions[FeatureKey.LEDGER.key]?.allowed == false
                    QuickActionPill("Udhaar Khata", Icons.Filled.AccountBalanceWallet, extended.warning, "quick_khata", isLocked = locked) {
                        navigateIfAllowed(FeatureKey.LEDGER, AppRoute.CustomersKhata)
                    }
                }
                item {
                    val locked = session.featureDecisions[FeatureKey.INVENTORY.key]?.allowed == false
                    QuickActionPill("Add Stock", Icons.Filled.Inventory, extended.info, "quick_products", isLocked = locked) {
                        navigateIfAllowed(FeatureKey.INVENTORY, AppRoute.Products)
                    }
                }
                item {
                    val locked = session.featureDecisions[FeatureKey.POS_BILLING.key]?.allowed == false
                    QuickActionPill("Purchases & P&L", Icons.Filled.ShoppingBag, extended.success, "quick_purchases", isLocked = locked) {
                        navigateIfAllowed(FeatureKey.POS_BILLING, AppRoute.PurchasesReports)
                    }
                }
                if (session.platformSettings.aiAdvisorEnabled) {
                    item {
                        val locked = session.featureDecisions[FeatureKey.AI_BUSINESS_ADVISOR.key]?.allowed == false
                        QuickActionPill("AI Advisor", Icons.Filled.AutoAwesome, MaterialTheme.colorScheme.tertiary, "quick_ai", isLocked = locked) {
                            navigateIfAllowed(FeatureKey.AI_BUSINESS_ADVISOR, AppRoute.AiAdvisor)
                        }
                    }
                }
            }
        }

        // Core KPIs Grid
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiMetricCard(
                    title = strings.totalRevenue,
                    value = MoneyUtils.formatPkr(summary.todayRevenuePaisa),
                    subtitle = "${summary.todaySalesCount} sales today",
                    icon = Icons.AutoMirrored.Filled.TrendingUp,
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate(AppRoute.PurchasesReports) }
                )
                KpiMetricCard(
                    title = strings.netProfit,
                    value = MoneyUtils.formatPkr(summary.todayNetProfitPaisa),
                    subtitle = "Gross ${MoneyUtils.formatPkr(summary.todayGrossProfitPaisa)}",
                    icon = Icons.Filled.Payments,
                    accentColor = extended.success,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiMetricCard(
                    title = strings.khataReceivable,
                    value = MoneyUtils.formatPkr(summary.totalReceivablePaisa),
                    subtitle = "Payable ${MoneyUtils.formatPkr(summary.totalPayablePaisa)}",
                    icon = Icons.Filled.AccountBalanceWallet,
                    accentColor = extended.warning,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate(AppRoute.CustomersKhata) }
                )
                KpiMetricCard(
                    title = "Inventory Alerts",
                    value = "${summary.lowStockCount} Low",
                    subtitle = "Cost ${MoneyUtils.formatPkr(summary.inventoryCostValuePaisa)}",
                    icon = Icons.Filled.Inventory,
                    accentColor = if (summary.lowStockCount > 0) MaterialTheme.colorScheme.error else extended.info,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigate(AppRoute.Products) }
                )
            }
        }

        // Payment Split Strip
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SplitMiniColumn(strings.cashReceived, MoneyUtils.formatPkr(summary.todayCashPaisa), extended.success)
                    SplitMiniColumn(strings.digitalReceived, MoneyUtils.formatPkr(summary.todayDigitalPaisa), extended.info)
                    SplitMiniColumn(strings.karzCreated, MoneyUtils.formatPkr(summary.todayCreditPaisa), extended.warning)
                }
            }
        }

        // 7-Day Revenue Trend Canvas Chart
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("7-Day Sales Trend (PKR)", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    val trend = summary.dailyTrendPaisa
                    val maxVal = (trend.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(100L)
                    val barColor = MaterialTheme.colorScheme.primary
                    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                    ) {
                        if (trend.isNotEmpty()) {
                            val slotW = size.width / trend.size
                            val barW = slotW * 0.52f
                            trend.forEachIndexed { idx, (_, amt) ->
                                val x = idx * slotW + (slotW - barW) / 2f
                                drawRoundRect(
                                    color = trackColor,
                                    topLeft = Offset(x, 0f),
                                    size = Size(barW, size.height),
                                    cornerRadius = CornerRadius(12f, 12f)
                                )
                                val ratio = (amt.toFloat() / maxVal.toFloat()).coerceIn(0.05f, 1f)
                                val barH = if (amt == 0L) 8f else size.height * ratio
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(x, size.height - barH),
                                    size = Size(barW, barH),
                                    cornerRadius = CornerRadius(12f, 12f)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                        trend.forEach { (day, _) ->
                            Text(day, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Separate B2B Wholesale Marketplace Shortcuts
        item {
            Text("Wholesale Marketplace", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Card(
                    modifier = Modifier.weight(1f).clickable {
                        navigateIfAllowed(FeatureKey.WHOLESALER_MARKETPLACE, AppRoute.DiscoverWholesalers)
                    }.testTag("card_discover_wholesalers"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Icon(Icons.Filled.LocalShipping, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(6.dp))
                        Text(strings.discoverWholesalers, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Browse all approved suppliers", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Card(
                    modifier = Modifier.weight(1f).clickable {
                        navigateIfAllowed(FeatureKey.WHOLESALER_MARKETPLACE, AppRoute.BestWholesalers)
                    }.testTag("card_best_wholesalers"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Icon(Icons.Filled.Star, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Spacer(Modifier.height(6.dp))
                        Text(strings.bestWholesalers, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("${bestWholesalers.size} ranked partners", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        if (activePromotions.isNotEmpty()) {
            item {
                Text("Featured Wholesale Offers", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(activePromotions.take(5), key = { it.id }) { promo ->
                        Card(
                            modifier = Modifier.width(240.dp).clickable { onNavigate(AppRoute.BestWholesalers) },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f))
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                SponsoredBadge()
                                Text(promo.headline, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(promo.businessName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(promo.description, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        // Recent Ledger Activity
        item {
            Text("Recent Khata & Ledger", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            if (recentLedger.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    title = "No Ledger Movements Yet",
                    description = "Complete a POS sale or record a customer/supplier Khata payment to track real-time balances."
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    recentLedger.take(5).forEach { entry ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.partyName, style = MaterialTheme.typography.titleSmall)
                                    Text("${entry.entryType.name} • ${entry.note}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(
                                    text = MoneyUtils.formatPkr(entry.amountPaisa),
                                    style = MoneyTextStyle,
                                    color = if (entry.amountPaisa >= 0) extended.warning else extended.success
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionPill(
    label: String,
    icon: ImageVector,
    tint: Color,
    testTag: String,
    isLocked: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.clickable(onClick = onClick).testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(text = label, style = MaterialTheme.typography.labelLarge)
            if (isLocked) {
                Spacer(Modifier.width(6.dp))
                Icon(imageVector = Icons.Filled.Lock, contentDescription = "Locked", tint = LocalKarobarColors.current.warning, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun SplitMiniColumn(label: String, value: String, color: Color) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
        Text(text = value, style = MoneyTextStyle, color = color)
    }
}
