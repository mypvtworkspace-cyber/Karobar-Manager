package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Loyalty
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.BusinessProfile
import com.example.domain.model.FeatureAccessDecision
import com.example.domain.model.FeatureKey
import com.example.ui.navigation.AppRoute
import com.example.ui.theme.LocalKarobarColors
import com.example.ui.theme.LocalKarobarStrings
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.MainSessionViewModel
import com.example.ui.viewmodel.SessionUiState

@Composable
fun MoreHubSettingsScreen(
    session: SessionUiState,
    business: BusinessProfile,
    viewModel: MainSessionViewModel,
    onNavigate: (AppRoute) -> Unit,
    onAddAnotherBusiness: () -> Unit,
    onSignOut: () -> Unit,
    onFeatureLocked: (FeatureAccessDecision) -> Unit = {}
) {
    val strings = LocalKarobarStrings.current
    val clipboard = LocalClipboardManager.current
    var showEditBusiness by remember { mutableStateOf(false) }
    var idCopied by remember { mutableStateOf(false) }
    val totalUnread = session.unreadMessagesCount + session.unreadNotificationsCount

    fun openGatedRoute(featureKey: FeatureKey, route: AppRoute) {
        val decision = session.featureDecisions[featureKey.key]
        if (decision == null || decision.allowed) {
            onNavigate(route)
        } else {
            onFeatureLocked(decision)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("more_hub_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("More Hub & Settings", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "${business.name} (${business.businessType.name}) • Config v${session.platformSettings.configurationVersion}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Permanent KMR / KMW Identity & Verification Card (Always accessible)
        item {
            val idText = business.profileId.ifBlank { strings.pendingServerAllocation }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigate(AppRoute.MyProfile) }
                    .testTag("hub_my_profile"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Badge, contentDescription = strings.myProfileTitle, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(strings.viewMyProfileLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "ID: $idText • ${business.verificationStatus.name}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (idCopied) {
                                Text(strings.copiedLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    if (business.profileId.isNotBlank()) {
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(business.profileId))
                                idCopied = true
                            },
                            modifier = Modifier.testTag("hub_copy_profile_id")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = strings.copyIdLabel, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        // Persistent Owner Inbox & Notifications Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigate(AppRoute.MessagesInbox) }
                    .testTag("hub_messages_inbox"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.MarkEmailUnread, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Inbox & Notifications", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Persistent Owner messages (${session.unreadMessagesCount} unread) & platform alerts (${session.unreadNotificationsCount} new)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    if (totalUnread > 0) {
                        Badge { Text("$totalUnread") }
                    }
                }
            }
        }

        // Modules Grid
        item {
            Text("Business Modules", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    val purchasesLocked = session.featureDecisions[FeatureKey.POS_BILLING.key]?.allowed == false
                    HubTile("Purchases & P&L", Icons.Filled.ShoppingBag, Modifier.weight(1f), "hub_purchases", isLocked = purchasesLocked) {
                        openGatedRoute(FeatureKey.POS_BILLING, AppRoute.PurchasesReports)
                    }
                    if (session.platformSettings.aiAdvisorEnabled) {
                        val aiLocked = session.featureDecisions[FeatureKey.AI_BUSINESS_ADVISOR.key]?.allowed == false
                        HubTile(strings.aiAdvisor, Icons.Filled.AutoAwesome, Modifier.weight(1f), "hub_ai", isLocked = aiLocked) {
                            openGatedRoute(FeatureKey.AI_BUSINESS_ADVISOR, AppRoute.AiAdvisor)
                        }
                    } else {
                        HubTile("Owner Inbox", Icons.Filled.MarkEmailUnread, Modifier.weight(1f), "hub_inbox_alt") {
                            onNavigate(AppRoute.MessagesInbox)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    val mktLocked = session.featureDecisions[FeatureKey.WHOLESALER_MARKETPLACE.key]?.allowed == false
                    HubTile(strings.discoverWholesalers, Icons.Filled.LocalShipping, Modifier.weight(1f), "hub_discover", isLocked = mktLocked) {
                        openGatedRoute(FeatureKey.WHOLESALER_MARKETPLACE, AppRoute.DiscoverWholesalers)
                    }
                    HubTile(strings.bestWholesalers, Icons.Filled.Star, Modifier.weight(1f), "hub_best", isLocked = mktLocked) {
                        openGatedRoute(FeatureKey.WHOLESALER_MARKETPLACE, AppRoute.BestWholesalers)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    val insightsLocked = session.featureDecisions[FeatureKey.CUSTOMER_INSIGHTS.key]?.allowed == false
                    HubTile(strings.customerInsights, Icons.Filled.Loyalty, Modifier.weight(1f), "hub_insights", isLocked = insightsLocked) {
                        onNavigate(AppRoute.CustomerInsights)
                    }
                    HubTile("Cloud Backup", Icons.Filled.Backup, Modifier.weight(1f), "hub_backup") {
                        onNavigate(AppRoute.GoogleBackup)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    val adsLocked = session.featureDecisions[FeatureKey.SPONSORSHIP_ADS.key]?.allowed == false
                    HubTile("Become a Sponsor", Icons.Filled.Handshake, Modifier.weight(1f), "hub_sponsor", isLocked = adsLocked) {
                        openGatedRoute(FeatureKey.SPONSORSHIP_ADS, AppRoute.AdvertiseWithUs)
                    }
                    HubTile("Advertise / Campaigns", Icons.Filled.Campaign, Modifier.weight(1f), "hub_advertise", isLocked = adsLocked) {
                        openGatedRoute(FeatureKey.SPONSORSHIP_ADS, AppRoute.AdvertiseWithUs)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    HubTile("Contact Owner", Icons.Filled.SupportAgent, Modifier.weight(1f), "hub_contact") {
                        onNavigate(AppRoute.ContactOwner)
                    }
                }
            }
        }

        if (session.isOwnerAdmin) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onNavigate(AppRoute.OwnerControlCenter) }.testTag("hub_owner_control"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary)
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(strings.ownerControlCenter, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Approvals, sponsors, ad cash & scheduling, inbox, config v${session.platformSettings.configurationVersion} & audit logs", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        // Theme & Language
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Appearance & Language", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = session.preferences.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(mode.name) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = session.preferences.languageCode == "en",
                            onClick = { viewModel.setLanguageCode("en") },
                            label = { Text("English (LTR)") },
                            modifier = Modifier.testTag("lang_en_chip")
                        )
                        FilterChip(
                            selected = session.preferences.languageCode == "ur",
                            onClick = { viewModel.setLanguageCode("ur") },
                            label = { Text("اردو (RTL)") },
                            modifier = Modifier.testTag("lang_ur_chip")
                        )
                    }
                }
            }
        }

        // Business Profile & Switcher
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Business Settings", style = MaterialTheme.typography.titleMedium)
                    Text("Tax Rate: ${business.taxRateBps / 100.0}% • Negative Stock: ${if (business.allowNegativeStock) "Allowed" else "Blocked"}")
                    OutlinedButton(onClick = { showEditBusiness = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Settings, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Edit Business & Tax Settings")
                    }
                    if (session.businesses.size > 1) {
                        Text("Switch Active Business", style = MaterialTheme.typography.labelLarge)
                        session.businesses.forEach { b ->
                            FilterChip(
                                selected = b.id == business.id,
                                onClick = { viewModel.selectActiveBusiness(b.id) },
                                label = { Text("${b.name} (${b.businessType.name})") }
                            )
                        }
                    }
                    OutlinedButton(onClick = onAddAnotherBusiness, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.AddBusiness, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Register Another Business")
                    }
                }
            }
        }

        item {
            Button(
                onClick = onSignOut,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Sign Out")
            }
        }
    }

    if (showEditBusiness) {
        var name by remember { mutableStateOf(business.name) }
        var city by remember { mutableStateOf(business.city) }
        var phone by remember { mutableStateOf(business.phone) }
        var category by remember { mutableStateOf(business.category) }
        var taxPercent by remember { mutableStateOf((business.taxRateBps / 100.0).toString()) }
        var allowNeg by remember { mutableStateOf(business.allowNegativeStock) }

        AlertDialog(
            onDismissRequest = { showEditBusiness = false },
            title = { Text("Business & POS Settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Business Name") }, singleLine = true)
                    OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City") }, singleLine = true)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true)
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true)
                    OutlinedTextField(value = taxPercent, onValueChange = { taxPercent = it }, label = { Text("POS Tax Rate (%)") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Allow Negative Stock")
                        Switch(checked = allowNeg, onCheckedChange = { allowNeg = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val bps = ((taxPercent.toDoubleOrNull() ?: 0.0) * 100.0).toInt().coerceIn(0, 5000)
                    viewModel.updateBusinessSettings(business.id, name, city, phone, category, bps, allowNeg) {
                        showEditBusiness = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showEditBusiness = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun HubTile(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    testTag: String,
    isLocked: Boolean = false,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(text = title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (isLocked) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Locked",
                    tint = LocalKarobarColors.current.warning,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
