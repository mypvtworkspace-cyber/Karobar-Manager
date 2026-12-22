package com.example.ui.owner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.AdCampaignStatus
import com.example.domain.model.AnnouncementAudience
import com.example.domain.model.AnnouncementStatus
import com.example.domain.model.BusinessProfile
import com.example.domain.model.BusinessStatus
import com.example.domain.model.BusinessType
import com.example.domain.model.OwnerAccessState
import com.example.domain.model.PromoStatus
import com.example.domain.model.SponsorLifecycleState
import com.example.domain.model.SubscriptionStatus
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material.icons.filled.Badge
import com.example.domain.model.TicketStatus
import com.example.domain.model.VerificationStatus
import com.example.domain.util.MoneyUtils
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.ProfileIdBadgeChip
import com.example.ui.theme.LocalKarobarColors
import com.example.ui.viewmodel.OwnerControlUiState
import com.example.ui.viewmodel.OwnerViewModel

@Composable
fun OwnerControlCenterScreen(
    isOwnerAdmin: Boolean,
    state: OwnerControlUiState,
    viewModel: OwnerViewModel,
    ownerAccessState: OwnerAccessState? = null,
    onRetryAccess: () -> Unit = {},
    isBusy: Boolean = false
) {
    when {
        ownerAccessState is OwnerAccessState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize().testTag("owner_access_loading"),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text("Verifying Owner Authorization...", style = MaterialTheme.typography.bodyMedium)
                }
            }
            return
        }

        ownerAccessState is OwnerAccessState.ErrorWithRetry -> {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp).testTag("owner_access_error"),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Could Not Verify Owner Access", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(8.dp))
                Text(ownerAccessState.message, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onRetryAccess,
                    modifier = Modifier.testTag("retry_owner_access_button")
                ) {
                    Text("Retry Authorization")
                }
            }
            return
        }

        !isOwnerAdmin || ownerAccessState is OwnerAccessState.AccessDenied -> {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp).testTag("owner_access_denied"),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Owner Authorization Required", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = (ownerAccessState as? OwnerAccessState.AccessDenied)?.reason
                        ?: "Only verified platform owner accounts can access the Owner Control Center.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            return
        }
    }

    val extended = LocalKarobarColors.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var statusTarget by remember { mutableStateOf<Pair<BusinessProfile, BusinessStatus>?>(null) }
    var accessFeeTarget by remember { mutableStateOf<BusinessProfile?>(null) }
    var promoTarget by remember { mutableStateOf<Triple<com.example.domain.model.PromotionItem, PromoStatus, Int>?>(null) }
    var entitlementTarget by remember { mutableStateOf<Pair<BusinessProfile, Boolean>?>(null) }

    LaunchedEffect(selectedTab) {
        viewModel.ensureTabLoaded(selectedTab)
    }

    val tabs = listOf(
        "Overview",
        "Businesses",
        "Payments",
        "Entitlements",
        "Banners & Inbox",
        "Tickets",
        "Audit",
        "Config",
        "Sponsors",
        "Ads & Cash",
        "Profiles & Search"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("owner_control_center_screen")
    ) {
        if (!state.errorState.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(state.errorState, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    OutlinedButton(
                        onClick = { viewModel.retryLoad() },
                        modifier = Modifier.testTag("owner_retry_load_button")
                    ) { Text("Retry") }
                }
            }
        }

        ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(label) },
                    modifier = Modifier.testTag("owner_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            0 -> {
                val pendingWholesalers = state.businesses.count { it.businessType == BusinessType.WHOLESALER && it.status == BusinessStatus.PENDING_APPROVAL }
                val pendingPayments = state.promotions.count { it.status == PromoStatus.PENDING_PAYMENT_VERIFICATION } +
                    state.adCampaigns.count { !it.paymentConfirmed && it.approvalStatus == "APPROVED" }
                val activeAds = state.adCampaigns.count { it.status == AdCampaignStatus.ACTIVE }
                val pendingSponsors = state.sponsorApplications.count {
                    it.state == SponsorLifecycleState.SPONSOR_APPLICATION_SUBMITTED || it.state == SponsorLifecycleState.PENDING_OWNER_REVIEW
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isWide = maxWidth >= 840.dp
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (isWide) {
                            item {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    KpiMetricCard("Businesses", "${state.businesses.size}", "${state.businesses.count { it.businessType == BusinessType.WHOLESALER }} wholesalers", Icons.Filled.Business, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                                    KpiMetricCard("Pending Review", "$pendingWholesalers", "Wholesaler apps", Icons.Filled.AdminPanelSettings, extended.warning, Modifier.weight(1f))
                                    KpiMetricCard("Pending Cash", "$pendingPayments", "Manual receipts", Icons.Filled.Payments, extended.info, Modifier.weight(1f))
                                    KpiMetricCard("Active Ads", "$activeAds", "$pendingSponsors sponsors pending", Icons.Filled.Campaign, extended.gold, Modifier.weight(1f))
                                }
                            }
                        } else {
                            item {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    KpiMetricCard("Businesses", "${state.businesses.size}", "${state.businesses.count { it.businessType == BusinessType.WHOLESALER }} wholesalers", Icons.Filled.Business, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                                    KpiMetricCard("Pending Review", "$pendingWholesalers", "Wholesaler apps", Icons.Filled.AdminPanelSettings, extended.warning, Modifier.weight(1f))
                                }
                            }
                            item {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    KpiMetricCard("Pending Cash", "$pendingPayments", "Manual verification", Icons.Filled.Payments, extended.info, Modifier.weight(1f))
                                    KpiMetricCard("Active Ads", "$activeAds", "${state.announcements.count { it.status == AnnouncementStatus.ACTIVE }} banners", Icons.Filled.Campaign, extended.gold, Modifier.weight(1f))
                                }
                            }
                        }
                        item {
                            val pendingVerifications = state.businesses.count {
                                it.verificationStatus == VerificationStatus.PENDING ||
                                    it.verificationStatus == VerificationStatus.UNDER_REVIEW
                            }
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Platform Config v${state.platformSettings.configurationVersion}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Registration: ${if (state.platformSettings.registrationEnabled) "Open" else "Paused"} • Ads: ${if (state.platformSettings.adsEnabled) "Enabled" else "Paused"} • Sponsors: ${if (state.platformSettings.sponsorshipEnabled) "Open" else "Paused"} • Pending Verifications: $pendingVerifications",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    OutlinedButton(
                                        onClick = { selectedTab = 10 },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("overview_open_profile_directory")
                                    ) {
                                        Icon(Icons.Filled.Badge, contentDescription = null)
                                        Spacer(Modifier.padding(horizontal = 4.dp))
                                        Text("Open KMR / KMW Profile Directory ($pendingVerifications Pending)")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                var bizQuery by rememberSaveable { mutableStateOf("") }
                val filteredBiz = remember(state.businesses, bizQuery) {
                    val q = bizQuery.trim().lowercase()
                    if (q.isEmpty()) state.businesses
                    else state.businesses.filter { it.name.lowercase().contains(q) || it.city.lowercase().contains(q) }
                }
                LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        OutlinedTextField(
                            value = bizQuery,
                            onValueChange = { bizQuery = it },
                            label = { Text("Search business or city") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    items(filteredBiz, key = { it.id }) { biz ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${biz.name} (${biz.businessType.name})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.inspectProfile(biz)
                                            selectedTab = 10
                                        },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("inspect_business_${biz.id}")
                                    ) { Text("Inspect") }
                                }
                                ProfileIdBadgeChip(profileId = biz.profileId, verificationStatus = biz.verificationStatus)
                                Text("${biz.city} • ${biz.category} • Status: ${biz.status.name} • Access Fee: ${biz.subscriptionStatus.name}", style = MaterialTheme.typography.bodySmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (biz.businessType == BusinessType.WHOLESALER && biz.status != BusinessStatus.APPROVED) {
                                        Button(onClick = { statusTarget = biz to BusinessStatus.APPROVED }, enabled = !isBusy) { Text("Approve") }
                                    }
                                    if (biz.status != BusinessStatus.SUSPENDED) {
                                        OutlinedButton(onClick = { statusTarget = biz to BusinessStatus.SUSPENDED }, enabled = !isBusy) { Text("Suspend") }
                                    }
                                    if (biz.status != BusinessStatus.ACTIVE && biz.businessType == BusinessType.RETAILER) {
                                        Button(onClick = { statusTarget = biz to BusinessStatus.ACTIVE }, enabled = !isBusy) { Text("Activate") }
                                    }
                                    if (biz.businessType == BusinessType.WHOLESALER) {
                                        OutlinedButton(
                                            onClick = { accessFeeTarget = biz },
                                            enabled = !isBusy
                                        ) { Text("30d Access Fee") }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.promotions, key = { it.id }) { promo ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${promo.promoType.name}: ${promo.headline}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("${promo.businessName} • Ref: ${promo.paymentRef} • ${MoneyUtils.formatPkr(promo.amountPaisa)}", style = MaterialTheme.typography.bodySmall)
                                Text("Status: ${promo.status.name}", style = MaterialTheme.typography.labelSmall)
                                if (promo.status == PromoStatus.PENDING_PAYMENT_VERIFICATION) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { promoTarget = Triple(promo, PromoStatus.ACTIVE, 30) },
                                            enabled = !isBusy
                                        ) { Text("Verify & Activate 30d") }
                                        OutlinedButton(
                                            onClick = { promoTarget = Triple(promo, PromoStatus.REJECTED, 0) },
                                            enabled = !isBusy
                                        ) { Text("Reject") }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            3 -> {
                LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.businesses, key = { it.id }) { biz ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(biz.name, style = MaterialTheme.typography.titleSmall)
                                    Text("Feature: customer_insights", style = MaterialTheme.typography.bodySmall)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Button(onClick = { entitlementTarget = biz to true }, enabled = !isBusy) { Text("Grant") }
                                    OutlinedButton(onClick = { entitlementTarget = biz to false }, enabled = !isBusy) { Text("Revoke") }
                                }
                            }
                        }
                    }
                }
            }

            4 -> {
                var title by rememberSaveable { mutableStateOf("") }
                var msg by rememberSaveable { mutableStateOf("") }
                var audience by remember { mutableStateOf(AnnouncementAudience.ALL) }
                var days by rememberSaveable { mutableIntStateOf(3) }

                var inboxTitle by rememberSaveable { mutableStateOf("") }
                var inboxBody by rememberSaveable { mutableStateOf("") }
                var recipientScope by rememberSaveable { mutableStateOf("ALL") }
                var recipientUid by rememberSaveable { mutableStateOf("ALL") }

                LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Card(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Publish Top Banner (Max 3 Days)", style = MaterialTheme.typography.titleMedium)
                                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Banner Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = msg, onValueChange = { msg = it }, label = { Text("Message *") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AnnouncementAudience.entries.forEach { aud ->
                                        FilterChip(selected = audience == aud, onClick = { audience = aud }, label = { Text(aud.name) })
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    (1..3).forEach { d ->
                                        FilterChip(selected = days == d, onClick = { days = d }, label = { Text("${d}d") })
                                    }
                                }
                                Button(
                                    onClick = {
                                        if (title.isNotBlank() && msg.isNotBlank()) {
                                            viewModel.publishAnnouncement(title, msg, audience, days) {
                                                title = ""
                                                msg = ""
                                            }
                                        }
                                    },
                                    enabled = !isBusy && title.isNotBlank() && msg.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth().testTag("publish_banner_button")
                                ) { Text("Publish Announcement") }
                            }
                        }
                    }

                    item {
                        Card(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    androidx.compose.material3.Icon(Icons.Filled.Email, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text("Send Persistent Owner Inbox Message", style = MaterialTheme.typography.titleMedium)
                                }
                                Text("Unread messages are NEVER auto-deleted or hidden after 9h/restarts.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("ALL", "RETAILERS", "WHOLESALERS").forEach { sc ->
                                        FilterChip(selected = recipientScope == sc, onClick = { recipientScope = sc }, label = { Text(sc) })
                                    }
                                }
                                OutlinedTextField(value = recipientUid, onValueChange = { recipientUid = it }, label = { Text("Recipient UID ('ALL' for broadcast)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = inboxTitle, onValueChange = { inboxTitle = it }, label = { Text("Inbox Message Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = inboxBody, onValueChange = { inboxBody = it }, label = { Text("Inbox Message Body *") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                                Button(
                                    onClick = {
                                        if (inboxTitle.isNotBlank() && inboxBody.isNotBlank()) {
                                            viewModel.sendOwnerMessage(recipientUid, recipientScope, inboxTitle, inboxBody, 3) {
                                                inboxTitle = ""
                                                inboxBody = ""
                                            }
                                        }
                                    },
                                    enabled = !isBusy && inboxTitle.isNotBlank() && inboxBody.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth().testTag("send_owner_inbox_msg_button")
                                ) { Text("Send Persistent Owner Message") }
                            }
                        }
                    }

                    items(state.announcements, key = { it.id }) { ann ->
                        Card(shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${ann.title} (${ann.status.name})", style = MaterialTheme.typography.titleSmall)
                                    Text(ann.message, style = MaterialTheme.typography.bodySmall)
                                }
                                if (ann.status == AnnouncementStatus.ACTIVE) {
                                    OutlinedButton(onClick = { viewModel.withdrawAnnouncement(ann.id, "Withdrawn by owner") }, enabled = !isBusy) { Text("Withdraw") }
                                }
                            }
                        }
                    }
                }
            }

            5 -> {
                var ticketFilter by rememberSaveable { mutableStateOf("ALL") }
                val filteredTickets = remember(state.tickets, ticketFilter) {
                    if (ticketFilter == "ALL") state.tickets
                    else state.tickets.filter { it.status.name == ticketFilter }
                }
                LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("ALL", "OPEN", "REPLIED", "RESOLVED").forEach { st ->
                                FilterChip(
                                    selected = ticketFilter == st,
                                    onClick = { ticketFilter = st },
                                    label = { Text(st) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("ticket_filter_$st")
                                )
                            }
                        }
                    }
                    items(filteredTickets, key = { it.id }) { t ->
                        var reply by remember(t.id) { mutableStateOf(t.ownerReply) }
                        Card(shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${t.businessName}: ${t.subject} (${t.status.name})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                val metaLine = listOfNotNull(
                                    t.profileId.takeIf { it.isNotBlank() }?.let { "ID: $it" },
                                    t.accountType.takeIf { it.isNotBlank() },
                                    t.featureKey.takeIf { it.isNotBlank() }?.let { "Feature: $it" }
                                ).joinToString(" • ")
                                if (metaLine.isNotBlank()) {
                                    Text(metaLine, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                Text(t.message, style = MaterialTheme.typography.bodySmall)
                                OutlinedTextField(value = reply, onValueChange = { reply = it }, label = { Text("Owner Reply") }, modifier = Modifier.fillMaxWidth())
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            if (reply.isNotBlank()) {
                                                viewModel.resolveTicketStatus(t.id, TicketStatus.REPLIED, reply)
                                            }
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) { Text("Send Reply") }
                                    if (t.status != TicketStatus.RESOLVED) {
                                        OutlinedButton(
                                            onClick = {
                                                viewModel.resolveTicketStatus(
                                                    t.id,
                                                    TicketStatus.RESOLVED,
                                                    reply.ifBlank { "Resolved by Platform Owner" }
                                                )
                                            },
                                            enabled = !isBusy,
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("resolve_ticket_${t.id}")
                                        ) { Text("Mark Resolved") }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            6 -> {
                LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.auditLogs, key = { it.id }) { log ->
                        Card(shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                            Column(Modifier.padding(12.dp)) {
                                Text("${log.action} • ${log.targetType}:${log.targetId}", style = MaterialTheme.typography.titleSmall)
                                Text("${log.actorEmail} — ${log.reason}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            7 -> OwnerPlatformConfigTab(
                settings = state.platformSettings,
                configHistory = state.configHistory,
                isBusy = isBusy,
                viewModel = viewModel
            )
            8 -> OwnerSponsorsTab(state = state, viewModel = viewModel)
            9 -> OwnerAdsAndCashTab(state = state, viewModel = viewModel)
            else -> OwnerProfilesSearchTab(state = state, isBusy = isBusy, viewModel = viewModel)
        }
    }

    statusTarget?.let { (biz, newStatus) ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { statusTarget = null },
            title = { Text("Set ${biz.name} -> ${newStatus.name}") },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Mandatory Audit Reason *") },
                    minLines = 2
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (reason.isNotBlank()) {
                        viewModel.updateBusinessStatus(biz, newStatus, reason)
                        statusTarget = null
                    }
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { statusTarget = null }) { Text("Cancel") } }
        )
    }

    accessFeeTarget?.let { biz ->
        AlertDialog(
            onDismissRequest = { accessFeeTarget = null },
            title = { Text("Activate 30-Day Access Fee?") },
            text = { Text("Activate manual 30-day Wholesaler Access Fee for ${biz.name} (${biz.profileId.ifBlank { biz.id }}). No automatic billing applies.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateSubscription(biz, SubscriptionStatus.ACTIVE, 30, "Owner manual access fee activation")
                    accessFeeTarget = null
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { accessFeeTarget = null }) { Text("Cancel") } }
        )
    }

    promoTarget?.let { (promo, newStatus, days) ->
        AlertDialog(
            onDismissRequest = { promoTarget = null },
            title = { Text("Confirm Promotion -> ${newStatus.name}") },
            text = { Text("${promo.businessName}: ${promo.headline} (${MoneyUtils.formatPkr(promo.amountPaisa)})") },
            confirmButton = {
                Button(onClick = {
                    val reason = if (newStatus == PromoStatus.ACTIVE) "Payment verified by owner" else "Reference could not be verified"
                    viewModel.verifyPromotion(promo, newStatus, days, reason)
                    promoTarget = null
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { promoTarget = null }) { Text("Cancel") } }
        )
    }

    entitlementTarget?.let { (biz, grant) ->
        AlertDialog(
            onDismissRequest = { entitlementTarget = null },
            title = { Text(if (grant) "Grant Customer Insights?" else "Revoke Customer Insights?") },
            text = { Text("${biz.name} (${biz.profileId.ifBlank { biz.id }})") },
            confirmButton = {
                Button(onClick = {
                    viewModel.setCustomerInsightsEntitlement(biz, grant, if (grant) "Granted by owner" else "Revoked by owner")
                    entitlementTarget = null
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { entitlementTarget = null }) { Text("Cancel") } }
        )
    }
}
