package com.example.ui.owner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.domain.model.AdCampaignItem
import com.example.domain.model.AdCampaignStatus
import com.example.domain.model.AdFormat
import com.example.domain.model.AdPlacement
import com.example.domain.model.BusinessType
import com.example.domain.model.PlatformConfigSnapshot
import com.example.domain.model.PlatformSettings
import com.example.domain.model.SponsorApplicationItem
import com.example.domain.model.SponsorLifecycleState
import com.example.domain.rules.AdDeliveryEngine
import com.example.domain.util.MoneyUtils
import com.example.ui.theme.LocalKarobarColors
import com.example.ui.viewmodel.OwnerControlUiState
import com.example.ui.viewmodel.OwnerViewModel

@Composable
fun OwnerPlatformConfigTab(
    settings: PlatformSettings,
    configHistory: List<PlatformConfigSnapshot> = emptyList(),
    isBusy: Boolean,
    viewModel: OwnerViewModel
) {
    var subStr by remember(settings.configurationVersion) { mutableStateOf((settings.monthlySubscriptionFeePaisa / 100L).toString()) }
    var sponsStr by remember(settings.configurationVersion) { mutableStateOf((settings.sponsorshipFeePaisa / 100L).toString()) }
    var adStr by remember(settings.configurationVersion) { mutableStateOf((settings.advertisementFeePaisa / 100L).toString()) }
    var regEnabled by remember(settings.configurationVersion) { mutableStateOf(settings.registrationEnabled) }
    var retailerEnabled by remember(settings.configurationVersion) { mutableStateOf(settings.retailerEnabled) }
    var wholesalerSignupEnabled by remember(settings.configurationVersion) { mutableStateOf(settings.wholesalerSignupEnabled) }
    var sponsorshipEnabled by remember(settings.configurationVersion) { mutableStateOf(settings.sponsorshipEnabled) }
    var adsEnabled by remember(settings.configurationVersion) { mutableStateOf(settings.adsEnabled) }
    var retailerBannerEnabled by remember(settings.configurationVersion) { mutableStateOf(settings.retailerBannerPlacementEnabled) }
    var discoverEnabled by remember(settings.configurationVersion) { mutableStateOf(settings.discoverPlacementEnabled) }
    var bestEnabled by remember(settings.configurationVersion) { mutableStateOf(settings.bestWholesalersPlacementEnabled) }
    var allowBanner by remember(settings.configurationVersion) { mutableStateOf(settings.isFormatAllowed(AdFormat.BANNER)) }
    var allowVideo by remember(settings.configurationVersion) { mutableStateOf(settings.isFormatAllowed(AdFormat.VIDEO)) }
    var allowPromoCard by remember(settings.configurationVersion) { mutableStateOf(settings.isFormatAllowed(AdFormat.PROMO_CARD)) }
    var aiAdvisorEnabled by remember(settings.configurationVersion) { mutableStateOf(settings.aiAdvisorEnabled) }
    var insightsGateEnabled by remember(settings.configurationVersion) { mutableStateOf(settings.customerInsightsGateEnabled) }
    var tzId by remember(settings.configurationVersion) { mutableStateOf(settings.defaultTimezoneId) }
    var maxAdDaysStr by remember(settings.configurationVersion) { mutableStateOf(settings.maxAdDurationDays.toString()) }
    var syncMinsStr by remember(settings.configurationVersion) { mutableStateOf(settings.offlineSyncIntervalMinutes.toString()) }
    var batchStr by remember(settings.configurationVersion) { mutableStateOf(settings.syncBatchLimit.toString()) }
    var retailerRequireVerification by remember(settings.configurationVersion) { mutableStateOf(settings.retailerRequireVerification) }
    var wholesalerRequireVerification by remember(settings.configurationVersion) { mutableStateOf(settings.wholesalerRequireVerification) }
    var ownerSupportPhone by remember(settings.configurationVersion) { mutableStateOf(settings.ownerSupportPhone) }
    var ownerSupportWhatsApp by remember(settings.configurationVersion) { mutableStateOf(settings.ownerSupportWhatsApp) }
    var ownerSupportEmail by remember(settings.configurationVersion) { mutableStateOf(settings.ownerSupportEmail) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("owner_config_tab"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    "Centralized Platform Config • v${settings.configurationVersion}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Changes persist to Firestore + Room cache and enforce immediately across registration, ads, sync & AI.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Text("Pricing (PKR)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = subStr, onValueChange = { subStr = it }, label = { Text("Wholesaler Monthly Access Fee (PKR — Manual Owner Approval)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = sponsStr, onValueChange = { sponsStr = it }, label = { Text("Sponsor Package / Badge Fee (PKR)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = adStr, onValueChange = { adStr = it }, label = { Text("Advertisement Campaign Base Fee (PKR)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        HorizontalDivider()
        Text("Registration & Role Feature Flags", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        ConfigToggleRow("New User & Business Registration", regEnabled, "toggle_registration") { regEnabled = it }
        ConfigToggleRow("Retailer Onboarding", retailerEnabled, "toggle_retailer") { retailerEnabled = it }
        ConfigToggleRow("Wholesaler Signup Intake", wholesalerSignupEnabled, "toggle_wholesaler") { wholesalerSignupEnabled = it }
        ConfigToggleRow("Become a Sponsor Program", sponsorshipEnabled, "toggle_sponsorship") { sponsorshipEnabled = it }

        HorizontalDivider()
        Text("Advertising Placements & Formats", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        ConfigToggleRow("Global Ad Delivery Enabled", adsEnabled, "toggle_ads_global") { adsEnabled = it }
        ConfigToggleRow("Placement: Retailer Dashboard Banner", retailerBannerEnabled, "toggle_place_banner") { retailerBannerEnabled = it }
        ConfigToggleRow("Placement: Discover Wholesalers", discoverEnabled, "toggle_place_discover") { discoverEnabled = it }
        ConfigToggleRow("Placement: Best Wholesalers", bestEnabled, "toggle_place_best") { bestEnabled = it }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = allowBanner, onClick = { allowBanner = !allowBanner }, label = { Text("BANNER") })
            FilterChip(selected = allowVideo, onClick = { allowVideo = !allowVideo }, label = { Text("VIDEO") })
            FilterChip(selected = allowPromoCard, onClick = { allowPromoCard = !allowPromoCard }, label = { Text("PROMO_CARD") })
        }

        HorizontalDivider()
        Text("Operations, Sync & Intelligence Controls", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        ConfigToggleRow("AI Business Advisor Enabled", aiAdvisorEnabled, "toggle_ai_advisor") { aiAdvisorEnabled = it }
        ConfigToggleRow("Gate Customer Insights by Entitlement", insightsGateEnabled, "toggle_insights_gate") { insightsGateEnabled = it }
        ConfigToggleRow("Require Verification to Unlock Retailer Features", retailerRequireVerification, "toggle_retailer_verification") { retailerRequireVerification = it }
        ConfigToggleRow("Require Verification for Wholesalers", wholesalerRequireVerification, "toggle_wholesaler_verification") { wholesalerRequireVerification = it }

        HorizontalDivider()
        Text("Owner Support Channels (Shown in Locked Feature Dialogs)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = ownerSupportPhone,
            onValueChange = { ownerSupportPhone = it },
            label = { Text("Owner Support Phone") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("config_owner_phone_input")
        )
        OutlinedTextField(
            value = ownerSupportWhatsApp,
            onValueChange = { ownerSupportWhatsApp = it },
            label = { Text("Owner Support WhatsApp (e.g. +923001234567)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("config_owner_whatsapp_input")
        )
        OutlinedTextField(
            value = ownerSupportEmail,
            onValueChange = { ownerSupportEmail = it },
            label = { Text("Owner Support Email") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("config_owner_email_input")
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(value = tzId, onValueChange = { tzId = it }, label = { Text("Timezone ID") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = maxAdDaysStr, onValueChange = { maxAdDaysStr = it }, label = { Text("Max Ad Days") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(value = syncMinsStr, onValueChange = { syncMinsStr = it }, label = { Text("Sync Interval (5..180m)") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = batchStr, onValueChange = { batchStr = it }, label = { Text("Sync Batch (10..200)") }, singleLine = true, modifier = Modifier.weight(1f))
        }

        Button(
            onClick = {
                val formats = buildList {
                    if (allowBanner) add(AdFormat.BANNER.name)
                    if (allowVideo) add(AdFormat.VIDEO.name)
                    if (allowPromoCard) add(AdFormat.PROMO_CARD.name)
                }.ifEmpty { listOf(AdFormat.PROMO_CARD.name) }

                viewModel.updatePlatformSettings(
                    settings.copy(
                        monthlySubscriptionFeePaisa = MoneyUtils.rupeesToPaisa(subStr) ?: settings.monthlySubscriptionFeePaisa,
                        sponsorshipFeePaisa = MoneyUtils.rupeesToPaisa(sponsStr) ?: settings.sponsorshipFeePaisa,
                        advertisementFeePaisa = MoneyUtils.rupeesToPaisa(adStr) ?: settings.advertisementFeePaisa,
                        registrationEnabled = regEnabled,
                        retailerEnabled = retailerEnabled,
                        wholesalerSignupEnabled = wholesalerSignupEnabled,
                        sponsorshipEnabled = sponsorshipEnabled,
                        adsEnabled = adsEnabled,
                        retailerBannerPlacementEnabled = retailerBannerEnabled,
                        discoverPlacementEnabled = discoverEnabled,
                        bestWholesalersPlacementEnabled = bestEnabled,
                        allowedAdFormats = formats,
                        defaultTimezoneId = tzId.trim().ifBlank { "Asia/Karachi" },
                        maxAdDurationDays = maxAdDaysStr.toIntOrNull()?.coerceIn(1, 365) ?: 90,
                        offlineSyncIntervalMinutes = syncMinsStr.toIntOrNull()?.coerceIn(5, 180) ?: 15,
                        syncBatchLimit = batchStr.toIntOrNull()?.coerceIn(10, 200) ?: 50,
                        aiAdvisorEnabled = aiAdvisorEnabled,
                        customerInsightsGateEnabled = insightsGateEnabled,
                        retailerRequireVerification = retailerRequireVerification,
                        wholesalerRequireVerification = wholesalerRequireVerification,
                        ownerSupportPhone = ownerSupportPhone.trim(),
                        ownerSupportWhatsApp = ownerSupportWhatsApp.trim(),
                        ownerSupportEmail = ownerSupportEmail.trim()
                    )
                )
            },
            enabled = !isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("save_platform_config_button")
        ) {
            Text("Save Platform Configuration (v${settings.configurationVersion + 1})")
        }

        if (configHistory.isNotEmpty()) {
            var rollbackTarget by remember { mutableStateOf<PlatformConfigSnapshot?>(null) }
            HorizontalDivider()
            Text("Configuration History & Rollback", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            configHistory.forEach { snap ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "v${snap.configurationVersion} • Reg=${snap.settings.registrationEnabled} • Ads=${snap.settings.adsEnabled}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Fee: ${MoneyUtils.formatPkr(snap.settings.monthlySubscriptionFeePaisa)} • Sync: ${snap.settings.offlineSyncIntervalMinutes}m",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (snap.configurationVersion != settings.configurationVersion) {
                            OutlinedButton(
                                onClick = { rollbackTarget = snap },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("rollback_config_v${snap.configurationVersion}")
                            ) {
                                Text("Rollback")
                            }
                        }
                    }
                }
            }

            rollbackTarget?.let { target ->
                AlertDialog(
                    onDismissRequest = { rollbackTarget = null },
                    title = { Text("Rollback to v${target.configurationVersion}?") },
                    text = {
                        Text(
                            "Restores pricing, feature flags, ad placements, and sync settings from v${target.configurationVersion} as a new tracked version."
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                viewModel.rollbackPlatformSettings(target.configurationVersion)
                                rollbackTarget = null
                            },
                            modifier = Modifier.testTag("confirm_rollback_button")
                        ) { Text("Restore Profile") }
                    },
                    dismissButton = {
                        TextButton(onClick = { rollbackTarget = null }) { Text("Cancel") }
                    }
                )
            }
        }
    }
}

@Composable
private fun ConfigToggleRow(
    label: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
fun OwnerSponsorsTab(
    state: OwnerControlUiState,
    viewModel: OwnerViewModel
) {
    val extended = LocalKarobarColors.current
    var reviewTarget by remember { mutableStateOf<Pair<SponsorApplicationItem, SponsorLifecycleState>?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize().testTag("owner_sponsors_tab")
    ) {
        if (state.sponsorApplications.isEmpty()) {
            item {
                Text("No Sponsor Applications yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(state.sponsorApplications, key = { it.applicationId }) { app ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${app.contactName} • ${app.businessName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                app.state.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (app.state == SponsorLifecycleState.APPROVED || app.state == SponsorLifecycleState.ACTIVE) extended.success else extended.warning,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text("${app.city} • ${app.category} • Phone: ${app.contactPhone}", style = MaterialTheme.typography.bodySmall)
                        Text("Placement: ${app.targetPlacement.displayName} • Tier: ${app.packageTier} • Budget: ${MoneyUtils.formatPkr(app.budgetPaisa)}", style = MaterialTheme.typography.bodySmall)
                        if (app.headline.isNotBlank()) Text("Headline: ${app.headline}", style = MaterialTheme.typography.bodySmall)
                        if (app.ownerNote.isNotBlank()) Text("Owner Note: ${app.ownerNote}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { reviewTarget = app to SponsorLifecycleState.APPROVED },
                                modifier = Modifier.testTag("approve_sponsor_${app.applicationId}")
                            ) { Text("Approve") }
                            OutlinedButton(onClick = { reviewTarget = app to SponsorLifecycleState.CHANGES_REQUESTED }) { Text("Changes") }
                            OutlinedButton(onClick = { reviewTarget = app to SponsorLifecycleState.REJECTED }) { Text("Reject") }
                        }
                    }
                }
            }
        }
    }

    reviewTarget?.let { (app, newState) ->
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reviewTarget = null },
            title = { Text("Sponsor -> ${newState.name}") },
            text = {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Owner Review Note") },
                    minLines = 2
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.reviewSponsorApplication(app, newState, note)
                    reviewTarget = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { reviewTarget = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun OwnerAdsAndCashTab(
    state: OwnerControlUiState,
    viewModel: OwnerViewModel
) {
    val extended = LocalKarobarColors.current
    var statusFilter by rememberSaveable { mutableStateOf("ALL") }
    var cashTarget by remember { mutableStateOf<AdCampaignItem?>(null) }
    var scheduleTarget by remember { mutableStateOf<AdCampaignItem?>(null) }
    var reviewTarget by remember { mutableStateOf<Pair<AdCampaignItem, String>?>(null) }

    val filterOptions = listOf("ALL", "PENDING_OWNER_REVIEW", "APPROVED_PAYMENT_PENDING", "CASH_CONFIRMED_READY", "ACTIVE", "SCHEDULED", "PAUSED", "STOPPED")
    val filteredCampaigns = remember(state.adCampaigns, statusFilter) {
        if (statusFilter == "ALL") state.adCampaigns else state.adCampaigns.filter { it.status.name == statusFilter }
    }
    val nowMs = System.currentTimeMillis()

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize().testTag("owner_ads_tab")
    ) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(filterOptions) { st ->
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = st },
                        label = { Text(st.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        if (filteredCampaigns.isEmpty()) {
            item {
                Text("No Ad Campaigns in $statusFilter.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(filteredCampaigns, key = { it.campaignId }) { camp ->
                val diag = AdDeliveryEngine.evaluateDiagnostic(
                    campaign = camp,
                    settings = state.platformSettings,
                    placement = camp.placement,
                    viewerBusinessType = BusinessType.RETAILER,
                    viewerCity = "",
                    dailyImpressionCountForCampaign = 0,
                    nowMs = nowMs
                )
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${camp.format.name} • ${camp.headline}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text(
                                camp.status.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (camp.status == AdCampaignStatus.ACTIVE) extended.success else extended.warning,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text("${camp.businessName} • Placement: ${camp.placement.displayName}", style = MaterialTheme.typography.bodySmall)
                        Text("CTA: ${camp.ctaAction.label} -> ${camp.destinationUrl}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "Approval: ${camp.approvalStatus} | Cash: ${if (camp.paymentConfirmed) "CONFIRMED (${camp.paymentReceiptId})" else "PENDING"} | Priority: ${camp.priority} | Freq Cap: ${camp.maxDailyFrequency}/day",
                            style = MaterialTheme.typography.labelSmall
                        )
                        val ctr = if (camp.impressionsCount > 0) (camp.clicksCount * 100.0 / camp.impressionsCount) else 0.0
                        Text(
                            text = "Metrics: ${camp.impressionsCount} impressions • ${camp.clicksCount} clicks (${String.format(java.util.Locale.US, "%.1f", ctr)}% CTR)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Surface(
                            color = if (diag.isEligible) extended.successContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (diag.isEligible) "Delivery Diagnostic: ELIGIBLE NOW (${camp.timezoneId})"
                                else "Delivery Blocked: ${diag.reasons.joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (diag.isEligible) extended.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(8.dp)
                            )
                        }

                        // Step 1: Review
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (camp.approvalStatus != "APPROVED") {
                                item {
                                    Button(
                                        onClick = { reviewTarget = camp to "APPROVED" },
                                        modifier = Modifier.testTag("approve_ad_${camp.campaignId}")
                                    ) { Text("1. Approve Ad") }
                                }
                                item {
                                    OutlinedButton(onClick = { reviewTarget = camp to "CHANGES_REQUESTED" }) { Text("Request Changes") }
                                }
                                item {
                                    OutlinedButton(onClick = { reviewTarget = camp to "REJECTED" }) { Text("Reject") }
                                }
                            }
                            if (!camp.paymentConfirmed && camp.approvalStatus == "APPROVED") {
                                item {
                                    Button(
                                        onClick = { cashTarget = camp },
                                        modifier = Modifier.testTag("confirm_cash_${camp.campaignId}")
                                    ) { Text("2. Confirm Manual Cash") }
                                }
                            }
                            if (camp.approvalStatus == "APPROVED" && camp.paymentConfirmed) {
                                item {
                                    Button(
                                        onClick = { scheduleTarget = camp },
                                        modifier = Modifier.testTag("schedule_ad_${camp.campaignId}")
                                    ) { Text("3. Schedule & Activate") }
                                }
                            }
                            if (camp.status == AdCampaignStatus.ACTIVE) {
                                item {
                                    OutlinedButton(onClick = {
                                        viewModel.configureAndScheduleAdCampaign(
                                            camp.campaignId, camp.placement, camp.format,
                                            camp.startAtEpochMs, camp.expiresAtEpochMs,
                                            camp.dailyStartMinute, camp.dailyEndMinute, camp.timezoneId,
                                            camp.audience, camp.priority, camp.maxDailyFrequency, camp.targetCity,
                                            AdCampaignStatus.PAUSED
                                        )
                                    }) { Text("Pause") }
                                }
                            } else if (camp.status == AdCampaignStatus.PAUSED && camp.paymentConfirmed) {
                                item {
                                    Button(onClick = {
                                        viewModel.configureAndScheduleAdCampaign(
                                            camp.campaignId, camp.placement, camp.format,
                                            camp.startAtEpochMs, camp.expiresAtEpochMs,
                                            camp.dailyStartMinute, camp.dailyEndMinute, camp.timezoneId,
                                            camp.audience, camp.priority, camp.maxDailyFrequency, camp.targetCity,
                                            AdCampaignStatus.ACTIVE
                                        )
                                    }) { Text("Resume") }
                                }
                            }
                            if (camp.status == AdCampaignStatus.ACTIVE || camp.status == AdCampaignStatus.SCHEDULED || camp.status == AdCampaignStatus.PAUSED) {
                                item {
                                    OutlinedButton(onClick = {
                                        viewModel.configureAndScheduleAdCampaign(
                                            camp.campaignId, camp.placement, camp.format,
                                            camp.startAtEpochMs, camp.expiresAtEpochMs,
                                            camp.dailyStartMinute, camp.dailyEndMinute, camp.timezoneId,
                                            camp.audience, camp.priority, camp.maxDailyFrequency, camp.targetCity,
                                            AdCampaignStatus.STOPPED
                                        )
                                    }) { Text("Stop") }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.adPayments.isNotEmpty()) {
            item {
                Spacer(Modifier.height(6.dp))
                Text("Immutable Manual Cash Ledger (${state.adPayments.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            items(state.adPayments, key = { it.paymentId }) { pay ->
                Card(shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(10.dp)) {
                        Text("Receipt ${pay.paymentId} • ${MoneyUtils.formatPkr(pay.amountPaisa)}", style = MaterialTheme.typography.titleSmall)
                        Text("${pay.businessName} • Ref: ${pay.paymentRef} • Campaign: ${pay.campaignId}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }

    reviewTarget?.let { (camp, decision) ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reviewTarget = null },
            title = { Text("Ad Review: $decision") },
            text = {
                OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason / Owner Note") }, minLines = 2)
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.reviewAdCampaign(camp, decision, reason)
                    reviewTarget = null
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { reviewTarget = null }) { Text("Cancel") } }
        )
    }

    cashTarget?.let { camp ->
        var amountStr by remember { mutableStateOf((camp.amountPaisa / 100L).toString()) }
        var refStr by remember { mutableStateOf(camp.paymentRef) }
        var note by remember { mutableStateOf("Manual cash receipt verified by Owner") }
        AlertDialog(
            onDismissRequest = { cashTarget = null },
            title = { Text("Confirm Manual Cash Receipt") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Separate cash verification ledger (`adPayments`) required before campaign activation.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = amountStr, onValueChange = { amountStr = it }, label = { Text("Cash Amount (PKR) *") }, singleLine = true)
                    OutlinedTextField(value = refStr, onValueChange = { refStr = it }, label = { Text("Receipt / Cash Ref") }, singleLine = true)
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Ledger Note") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val paisa = MoneyUtils.rupeesToPaisa(amountStr) ?: 0L
                        if (paisa > 0L) {
                            viewModel.confirmAdManualCashPayment(camp, paisa, refStr, note)
                            cashTarget = null
                        }
                    },
                    modifier = Modifier.testTag("confirm_cash_dialog_button")
                ) { Text("Record Cash Receipt") }
            },
            dismissButton = { TextButton(onClick = { cashTarget = null }) { Text("Cancel") } }
        )
    }

    scheduleTarget?.let { camp ->
        var placement by remember { mutableStateOf(camp.placement) }
        var startDelayDaysStr by remember { mutableStateOf("0") }
        var durationDaysStr by remember { mutableStateOf("30") }
        var startHourStr by remember { mutableStateOf("%02d:%02d".format(camp.dailyStartMinute / 60, camp.dailyStartMinute % 60)) }
        var endHourStr by remember { mutableStateOf("%02d:%02d".format(camp.dailyEndMinute / 60, camp.dailyEndMinute % 60)) }
        var timezoneId by remember { mutableStateOf(camp.timezoneId.ifBlank { state.platformSettings.defaultTimezoneId }) }
        var priorityStr by remember { mutableStateOf(camp.priority.toString()) }
        var maxFreqStr by remember { mutableStateOf(camp.maxDailyFrequency.toString()) }
        var targetCity by remember { mutableStateOf(camp.targetCity) }
        var audience by remember { mutableStateOf(camp.audience) }

        AlertDialog(
            onDismissRequest = { scheduleTarget = null },
            title = { Text("Schedule & Delivery Controls") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Placement", style = MaterialTheme.typography.labelLarge)
                    AdPlacement.entries.forEach { p ->
                        FilterChip(selected = placement == p, onClick = { placement = p }, label = { Text(p.displayName) })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = startDelayDaysStr, onValueChange = { startDelayDaysStr = it }, label = { Text("Start +Days") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = durationDaysStr, onValueChange = { durationDaysStr = it }, label = { Text("Duration (d)") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = startHourStr, onValueChange = { startHourStr = it }, label = { Text("Daily Start HH:mm") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = endHourStr, onValueChange = { endHourStr = it }, label = { Text("Daily End HH:mm") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = timezoneId, onValueChange = { timezoneId = it }, label = { Text("Timezone (e.g. Asia/Karachi)") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = priorityStr, onValueChange = { priorityStr = it }, label = { Text("Priority 1..10") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = maxFreqStr, onValueChange = { maxFreqStr = it }, label = { Text("Max Daily Cap (1..100)") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = targetCity, onValueChange = { targetCity = it }, label = { Text("City / All") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = audience, onValueChange = { audience = it }, label = { Text("Audience") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                val saveWithStatus: (AdCampaignStatus) -> Unit = { st ->
                    val delay = startDelayDaysStr.toIntOrNull()?.coerceAtLeast(0) ?: 0
                    val dur = durationDaysStr.toIntOrNull()?.coerceIn(1, state.platformSettings.maxAdDurationDays) ?: 30
                    val now = System.currentTimeMillis()
                    val startMs = now + delay * 86_400_000L
                    val expMs = startMs + dur * 86_400_000L
                    viewModel.configureAndScheduleAdCampaign(
                        campaignId = camp.campaignId,
                        placement = placement,
                        format = camp.format,
                        startAtEpochMs = startMs,
                        expiresAtEpochMs = expMs,
                        dailyStartMinute = parseHourMinToMinutes(startHourStr, 0),
                        dailyEndMinute = parseHourMinToMinutes(endHourStr, 1439),
                        timezoneId = timezoneId.trim().ifBlank { "Asia/Karachi" },
                        audience = audience.trim().ifBlank { "ALL" },
                        priority = priorityStr.toIntOrNull()?.coerceIn(1, 10) ?: 5,
                        maxDailyFrequency = maxFreqStr.toIntOrNull()?.coerceIn(1, 100) ?: 10,
                        targetCity = targetCity.trim().ifBlank { "All" },
                        newStatus = st
                    )
                    scheduleTarget = null
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { saveWithStatus(AdCampaignStatus.SCHEDULED) }) { Text("Schedule") }
                    Button(
                        onClick = { saveWithStatus(AdCampaignStatus.ACTIVE) },
                        modifier = Modifier.testTag("activate_ad_dialog_button")
                    ) { Text("Activate") }
                }
            },
            dismissButton = { TextButton(onClick = { scheduleTarget = null }) { Text("Cancel") } }
        )
    }
}

private fun parseHourMinToMinutes(raw: String, fallback: Int): Int {
    val parts = raw.trim().split(":")
    if (parts.size != 2) return fallback
    val h = parts[0].toIntOrNull()?.coerceIn(0, 23) ?: return fallback
    val m = parts[1].toIntOrNull()?.coerceIn(0, 59) ?: return fallback
    return h * 60 + m
}
