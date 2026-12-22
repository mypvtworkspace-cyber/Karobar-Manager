package com.example.ui.support

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AdCampaignItem
import com.example.domain.model.AdCampaignStatus
import com.example.domain.model.AdCtaAction
import com.example.domain.model.AdFormat
import com.example.domain.model.AdPlacement
import com.example.domain.model.BusinessProfile
import com.example.domain.model.BusinessType
import com.example.domain.model.PromoStatus
import com.example.domain.model.PromoType
import com.example.domain.model.SponsorLifecycleState
import com.example.domain.model.SyncStatus
import com.example.domain.model.TicketType
import com.example.domain.rules.AdDestinationValidator
import com.example.domain.util.MoneyUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SyncStatusBadge
import com.example.ui.theme.LocalKarobarColors
import com.example.ui.theme.MoneyTextStyle
import com.example.ui.viewmodel.MarketplaceUiState
import com.example.ui.viewmodel.MarketplaceViewModel
import com.example.ui.viewmodel.SessionUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvertiseWithUsScreen(
    business: BusinessProfile,
    marketplaceState: MarketplaceUiState,
    viewModel: MarketplaceViewModel
) {
    val extended = LocalKarobarColors.current
    val settings = marketplaceState.platformSettings
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    var selectedSection by rememberSaveable { mutableIntStateOf(0) } // 0 = Ad Campaign, 1 = Become a Sponsor, 2 = Manual Access Fee

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("advertise_screen")
    ) {
        SecondaryTabRow(selectedTabIndex = selectedSection) {
            Tab(
                selected = selectedSection == 0,
                onClick = { selectedSection = 0 },
                text = { Text("Ad Campaigns") },
                modifier = Modifier.testTag("adv_tab_campaigns")
            )
            Tab(
                selected = selectedSection == 1,
                onClick = { selectedSection = 1 },
                text = { Text("Become a Sponsor") },
                modifier = Modifier.testTag("adv_tab_sponsor")
            )
            Tab(
                selected = selectedSection == 2,
                onClick = { selectedSection = 2 },
                text = { Text("Access Fee") },
                modifier = Modifier.testTag("adv_tab_plans")
            )
        }

        when (selectedSection) {
            0 -> {
                var selectedFormat by remember { mutableStateOf(AdFormat.BANNER) }
                var selectedPlacement by remember { mutableStateOf(AdPlacement.RETAILER_DASHBOARD_BANNER) }
                var selectedCta by remember { mutableStateOf(AdCtaAction.LEARN_MORE) }
                var headline by rememberSaveable { mutableStateOf("") }
                var description by rememberSaveable { mutableStateOf("") }
                var mediaUrl by rememberSaveable { mutableStateOf("") }
                var thumbnailUrl by rememberSaveable { mutableStateOf("") }
                var durationStr by rememberSaveable { mutableStateOf("15") }
                var destinationUrl by rememberSaveable { mutableStateOf("karobar://discover_wholesalers") }
                var targetCity by rememberSaveable { mutableStateOf(business.city) }
                var audience by rememberSaveable { mutableStateOf("ALL") }
                var paymentRef by rememberSaveable { mutableStateOf("") }
                var formError by rememberSaveable { mutableStateOf<String?>(null) }
                var editingCampaign by remember { mutableStateOf<AdCampaignItem?>(null) }

                val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                    if (uri != null) mediaUrl = uri.toString()
                }
                val thumbPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                    if (uri != null) thumbnailUrl = uri.toString()
                }

                val approvedSponsorId = marketplaceState.mySponsorApplications
                    .firstOrNull { it.state == SponsorLifecycleState.APPROVED || it.state == SponsorLifecycleState.ACTIVE }
                    ?.applicationId ?: ""

                LazyColumn(
                    modifier = Modifier.testTag("adv_campaigns_lazy_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Launch Sponsored Ad Campaign", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    text = "Campaign Fee: ${MoneyUtils.formatPkr(settings.advertisementFeePaisa)} • Cash receipt must be confirmed manually by Owner before activation.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!settings.adsEnabled) {
                                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        Text("Advertising is currently paused by Owner configuration.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(10.dp))
                                    }
                                }

                                Text("Format", style = MaterialTheme.typography.labelLarge)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(AdFormat.entries) { fmt ->
                                        FilterChip(
                                            selected = selectedFormat == fmt,
                                            enabled = settings.isFormatAllowed(fmt),
                                            onClick = { selectedFormat = fmt },
                                            label = { Text(fmt.name) }
                                        )
                                    }
                                }

                                Text("Placement", style = MaterialTheme.typography.labelLarge)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    AdPlacement.entries.forEach { plc ->
                                        FilterChip(
                                            selected = selectedPlacement == plc,
                                            enabled = settings.isPlacementEnabled(plc),
                                            onClick = { selectedPlacement = plc },
                                            label = { Text(plc.displayName) }
                                        )
                                    }
                                }

                                OutlinedTextField(value = headline, onValueChange = { headline = it; formError = null }, label = { Text("Headline *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("ad_headline_input"))
                                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Offer / Ad Copy") }, minLines = 2, modifier = Modifier.fillMaxWidth())

                                if (selectedFormat == AdFormat.BANNER || selectedFormat == AdFormat.VIDEO) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                val mediaType = if (selectedFormat == AdFormat.VIDEO) ActivityResultContracts.PickVisualMedia.VideoOnly
                                                else ActivityResultContracts.PickVisualMedia.ImageOnly
                                                mediaPicker.launch(PickVisualMediaRequest(mediaType))
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (mediaUrl.isBlank()) "Pick ${selectedFormat.name}" else "Selected")
                                        }
                                        if (selectedFormat == AdFormat.VIDEO) {
                                            OutlinedButton(
                                                onClick = { thumbPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(if (thumbnailUrl.isBlank()) "Pick Thumbnail" else "Thumb Set")
                                            }
                                        }
                                    }
                                    OutlinedTextField(
                                        value = mediaUrl,
                                        onValueChange = { mediaUrl = it; formError = null },
                                        label = { Text("Media URL (HTTPS or picked URI) *") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (selectedFormat == AdFormat.VIDEO) {
                                        OutlinedTextField(value = durationStr, onValueChange = { durationStr = it }, label = { Text("Video Duration (sec)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                    }
                                }

                                Text("Call-to-Action (CTA)", style = MaterialTheme.typography.labelLarge)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(AdCtaAction.entries) { cta ->
                                        FilterChip(selected = selectedCta == cta, onClick = { selectedCta = cta }, label = { Text(cta.label) })
                                    }
                                }
                                OutlinedTextField(
                                    value = destinationUrl,
                                    onValueChange = { destinationUrl = it; formError = null },
                                    label = { Text("Destination URL (https://... or karobar://...) *") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("ad_destination_input")
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(value = targetCity, onValueChange = { targetCity = it }, label = { Text("Target City / All") }, singleLine = true, modifier = Modifier.weight(1f))
                                    OutlinedTextField(value = audience, onValueChange = { audience = it }, label = { Text("Audience (ALL/RETAILERS)") }, singleLine = true, modifier = Modifier.weight(1f))
                                }
                                OutlinedTextField(value = paymentRef, onValueChange = { paymentRef = it }, label = { Text("Cash / Bank Reference Note") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                                formError?.let { err ->
                                    Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                                }

                                Button(
                                    onClick = {
                                        val mediaReq = selectedFormat == AdFormat.BANNER || selectedFormat == AdFormat.VIDEO
                                        when {
                                            headline.isBlank() -> formError = "Please enter campaign headline."
                                            !AdDestinationValidator.isValidDestinationUrl(destinationUrl) ->
                                                formError = "Destination must be valid https:// URL or karobar:// route."
                                            mediaReq && !AdDestinationValidator.isValidMediaUrl(mediaUrl, required = true) ->
                                                formError = "Banner and Video ads require a selected media asset or valid https:// URL."
                                            else -> {
                                                formError = null
                                                viewModel.submitAdCampaignRequest(
                                                    business = business,
                                                    sponsorApplicationId = approvedSponsorId,
                                                    format = selectedFormat,
                                                    placement = selectedPlacement,
                                                    headline = headline.trim(),
                                                    description = description.trim(),
                                                    mediaUrl = mediaUrl.trim(),
                                                    thumbnailUrl = thumbnailUrl.trim(),
                                                    mediaDurationSec = durationStr.toIntOrNull() ?: 0,
                                                    ctaAction = selectedCta,
                                                    destinationUrl = destinationUrl.trim(),
                                                    targetCity = targetCity.trim().ifBlank { "All" },
                                                    audience = audience.trim().ifBlank { "ALL" },
                                                    amountPaisa = settings.advertisementFeePaisa,
                                                    paymentRef = paymentRef.trim()
                                                ) {
                                                    headline = ""
                                                    description = ""
                                                    mediaUrl = ""
                                                    thumbnailUrl = ""
                                                    paymentRef = ""
                                                }
                                            }
                                        }
                                    },
                                    enabled = settings.adsEnabled && !isBusy,
                                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("submit_ad_campaign_button")
                                ) { Text("Submit Ad Campaign for Owner Review") }
                            }
                        }
                    }

                    item {
                        Text("My Ad Campaigns (${marketplaceState.myAdCampaigns.size})", style = MaterialTheme.typography.titleMedium)
                    }

                    items(marketplaceState.myAdCampaigns, key = { it.campaignId }) { camp ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${camp.format.name}: ${camp.headline}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    Text(
                                        camp.status.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (camp.status == AdCampaignStatus.ACTIVE) extended.success else extended.warning,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text("Placement: ${camp.placement.displayName} • Cash: ${if (camp.paymentConfirmed) "Confirmed" else "Pending"}", style = MaterialTheme.typography.bodySmall)
                                Text("Impressions: ${camp.impressionsCount} • Clicks: ${camp.clicksCount}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                if (camp.reviewReason.isNotBlank()) {
                                    Text("Owner Note: ${camp.reviewReason}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                val canEdit = camp.status == AdCampaignStatus.PENDING_OWNER_REVIEW ||
                                    camp.status == AdCampaignStatus.CHANGES_REQUESTED
                                val isApprovedPaid = camp.approvalStatus == "APPROVED" && camp.paymentConfirmed
                                if (canEdit || isApprovedPaid) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (canEdit) {
                                            OutlinedButton(
                                                onClick = { editingCampaign = camp },
                                                enabled = !isBusy,
                                                modifier = Modifier.testTag("edit_ad_${camp.campaignId}")
                                            ) { Text("Edit Creative") }
                                        }
                                        if (isApprovedPaid && camp.status == AdCampaignStatus.ACTIVE) {
                                            OutlinedButton(
                                                onClick = { viewModel.updateOwnAdCampaignStatus(camp, AdCampaignStatus.PAUSED) },
                                                enabled = !isBusy,
                                                modifier = Modifier.testTag("pause_ad_${camp.campaignId}")
                                            ) { Text("Pause") }
                                        }
                                        if (isApprovedPaid && camp.status == AdCampaignStatus.PAUSED) {
                                            Button(
                                                onClick = { viewModel.updateOwnAdCampaignStatus(camp, AdCampaignStatus.ACTIVE) },
                                                enabled = !isBusy,
                                                modifier = Modifier.testTag("resume_ad_${camp.campaignId}")
                                            ) { Text("Resume") }
                                        }
                                        if (isApprovedPaid && (camp.status == AdCampaignStatus.ACTIVE || camp.status == AdCampaignStatus.PAUSED)) {
                                            OutlinedButton(
                                                onClick = { viewModel.updateOwnAdCampaignStatus(camp, AdCampaignStatus.STOPPED) },
                                                enabled = !isBusy,
                                                modifier = Modifier.testTag("stop_ad_${camp.campaignId}")
                                            ) { Text("Stop") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                editingCampaign?.let { target ->
                    var editHeadline by remember(target.campaignId) { mutableStateOf(target.headline) }
                    var editDescription by remember(target.campaignId) { mutableStateOf(target.description) }
                    var editMediaUrl by remember(target.campaignId) { mutableStateOf(target.mediaUrl) }
                    var editThumbnailUrl by remember(target.campaignId) { mutableStateOf(target.thumbnailUrl) }
                    var editDestinationUrl by remember(target.campaignId) { mutableStateOf(target.destinationUrl) }
                    var editError by remember(target.campaignId) { mutableStateOf<String?>(null) }

                    AlertDialog(
                        onDismissRequest = { editingCampaign = null },
                        title = { Text("Edit Ad Creative") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = editHeadline,
                                    onValueChange = { editHeadline = it; editError = null },
                                    label = { Text("Headline *") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = editDescription,
                                    onValueChange = { editDescription = it },
                                    label = { Text("Ad Copy") },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = editDestinationUrl,
                                    onValueChange = { editDestinationUrl = it; editError = null },
                                    label = { Text("Destination URL *") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (target.format == AdFormat.BANNER || target.format == AdFormat.VIDEO) {
                                    OutlinedTextField(
                                        value = editMediaUrl,
                                        onValueChange = { editMediaUrl = it; editError = null },
                                        label = { Text("Media URL *") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                if (target.format == AdFormat.VIDEO) {
                                    OutlinedTextField(
                                        value = editThumbnailUrl,
                                        onValueChange = { editThumbnailUrl = it },
                                        label = { Text("Thumbnail URL") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                editError?.let { err ->
                                    Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                enabled = !isBusy,
                                onClick = {
                                    val mediaReq = target.format == AdFormat.BANNER || target.format == AdFormat.VIDEO
                                    when {
                                        editHeadline.isBlank() -> editError = "Headline cannot be empty."
                                        !AdDestinationValidator.isValidDestinationUrl(editDestinationUrl) ->
                                            editError = "Destination must be valid https:// URL or karobar:// route."
                                        mediaReq && !AdDestinationValidator.isValidMediaUrl(editMediaUrl, required = true) ->
                                            editError = "Media URL must be valid for ${target.format.name} ad."
                                        else -> {
                                            viewModel.editAdCampaign(
                                                existing = target,
                                                headline = editHeadline.trim(),
                                                description = editDescription.trim(),
                                                mediaUrl = editMediaUrl.trim(),
                                                thumbnailUrl = editThumbnailUrl.trim(),
                                                ctaAction = target.ctaAction,
                                                destinationUrl = editDestinationUrl.trim(),
                                                targetCity = target.targetCity,
                                                audience = target.audience
                                            ) {
                                                editingCampaign = null
                                            }
                                        }
                                    }
                                }
                            ) { Text("Save & Resubmit") }
                        },
                        dismissButton = {
                            TextButton(onClick = { editingCampaign = null }) { Text("Cancel") }
                        }
                    )
                }
            }

            1 -> {
                var contactName by rememberSaveable { mutableStateOf(business.name) }
                var contactPhone by rememberSaveable { mutableStateOf(business.phone) }
                var city by rememberSaveable { mutableStateOf(business.city) }
                var category by rememberSaveable { mutableStateOf(business.category) }
                var tier by rememberSaveable { mutableStateOf("Gold Partner") }
                var headline by rememberSaveable { mutableStateOf("") }
                var message by rememberSaveable { mutableStateOf("") }
                var targetPlacement by remember { mutableStateOf(AdPlacement.BEST_WHOLESALERS) }
                var budgetStr by rememberSaveable { mutableStateOf((settings.sponsorshipFeePaisa / 100L).toString()) }

                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Handshake, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Become a Karobar Manager Sponsor", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                                Text("Optional partnership workflow. Apply anytime without affecting your normal retailer or wholesaler operations.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                OutlinedTextField(value = contactName, onValueChange = { contactName = it }, label = { Text("Brand / Contact Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("sponsor_contact_input"))
                                OutlinedTextField(value = contactPhone, onValueChange = { contactPhone = it }, label = { Text("Phone / WhatsApp *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City") }, singleLine = true, modifier = Modifier.weight(1f))
                                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.weight(1f))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("Silver", "Gold Partner", "Title Sponsor").forEach { t ->
                                        FilterChip(selected = tier == t, onClick = { tier = t }, label = { Text(t) })
                                    }
                                }
                                AdPlacement.entries.forEach { plc ->
                                    FilterChip(selected = targetPlacement == plc, onClick = { targetPlacement = plc }, label = { Text(plc.displayName) })
                                }
                                OutlinedTextField(value = headline, onValueChange = { headline = it }, label = { Text("Sponsorship Headline *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("sponsor_headline_input"))
                                OutlinedTextField(value = message, onValueChange = { message = it }, label = { Text("Sponsorship Goals / Notes") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = budgetStr, onValueChange = { budgetStr = it }, label = { Text("Estimated Budget (PKR)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                                Button(
                                    onClick = {
                                        if (contactName.isNotBlank() && headline.isNotBlank()) {
                                            viewModel.submitSponsorApplication(
                                                business = business,
                                                contactName = contactName.trim(),
                                                contactPhone = contactPhone.trim(),
                                                city = city.trim(),
                                                category = category.trim(),
                                                packageTier = tier,
                                                headline = headline.trim(),
                                                message = message.trim(),
                                                targetPlacement = targetPlacement,
                                                budgetPaisa = MoneyUtils.rupeesToPaisa(budgetStr) ?: settings.sponsorshipFeePaisa
                                            ) {
                                                headline = ""
                                                message = ""
                                            }
                                        }
                                    },
                                    enabled = settings.sponsorshipEnabled && !isBusy,
                                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("submit_sponsor_app_button")
                                ) { Text("Submit Sponsor Application") }
                            }
                        }
                    }

                    item {
                        Text("My Sponsor Applications (${marketplaceState.mySponsorApplications.size})", style = MaterialTheme.typography.titleMedium)
                    }

                    items(marketplaceState.mySponsorApplications, key = { it.applicationId }) { app ->
                        Card(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${app.packageTier}: ${app.headline}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(app.state.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                }
                                Text("${app.targetPlacement.displayName} • ${MoneyUtils.formatPkr(app.budgetPaisa)}", style = MaterialTheme.typography.bodySmall)
                                if (app.ownerNote.isNotBlank()) {
                                    Text("Owner Note: ${app.ownerNote}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                val availableTypes = remember(business.businessType) {
                    if (business.businessType == BusinessType.WHOLESALER) {
                        listOf(PromoType.SUBSCRIPTION, PromoType.SPONSORSHIP, PromoType.ADVERTISEMENT)
                    } else {
                        listOf(PromoType.ADVERTISEMENT)
                    }
                }
                var selectedType by remember(business.businessType) { mutableStateOf(availableTypes.first()) }
                var headline by remember { mutableStateOf("") }
                var description by remember { mutableStateOf("") }
                var targetCity by remember { mutableStateOf(business.city) }
                var paymentRef by remember { mutableStateOf("") }

                val feePaisa = when (selectedType) {
                    PromoType.SUBSCRIPTION -> settings.monthlySubscriptionFeePaisa
                    PromoType.SPONSORSHIP -> settings.sponsorshipFeePaisa
                    PromoType.ADVERTISEMENT -> settings.advertisementFeePaisa
                }

                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Select Access / Promotion Request (Manual Approval)", style = MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    availableTypes.forEach { pt ->
                                        val labelText = if (pt == PromoType.SUBSCRIPTION) "ACCESS_FEE" else pt.name
                                        FilterChip(selected = selectedType == pt, onClick = { selectedType = pt }, label = { Text(labelText) })
                                    }
                                }
                                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("30-Day Manual Access / Promo Fee (No Auto-Renewal)", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                        Text(MoneyUtils.formatPkr(feePaisa), style = MoneyTextStyle, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                OutlinedTextField(value = headline, onValueChange = { headline = it }, label = { Text("Campaign / Plan Headline *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Offer / Catalog Details") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = targetCity, onValueChange = { targetCity = it }, label = { Text("Target City") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(
                                    value = paymentRef,
                                    onValueChange = { paymentRef = it },
                                    label = { Text("Payment Reference ID (JazzCash / Bank TID) *") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        if (headline.isNotBlank() && paymentRef.isNotBlank()) {
                                            viewModel.submitPromotionRequest(
                                                promoType = selectedType,
                                                business = business,
                                                headline = headline,
                                                description = description,
                                                targetCity = targetCity,
                                                audience = if (selectedType == PromoType.ADVERTISEMENT) "ALL" else "RETAILERS",
                                                amountPaisa = feePaisa,
                                                paymentRef = paymentRef
                                            ) {
                                                headline = ""
                                                description = ""
                                                paymentRef = ""
                                            }
                                        }
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("submit_promo_button")
                                ) {
                                    Text("Submit for Owner Payment Verification")
                                }
                            }
                        }
                    }

                    item { Text("My Submitted Requests (${marketplaceState.myPromotions.size})", style = MaterialTheme.typography.titleMedium) }
                    items(marketplaceState.myPromotions, key = { it.id }) { promo ->
                        val statusColor = when (promo.status) {
                            PromoStatus.ACTIVE -> extended.success
                            PromoStatus.PENDING_PAYMENT_VERIFICATION -> extended.warning
                            else -> MaterialTheme.colorScheme.error
                        }
                        Card(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${promo.promoType.name}: ${promo.headline}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(promo.status.name, style = MaterialTheme.typography.labelSmall, color = statusColor, fontWeight = FontWeight.Bold)
                                }
                                Text("Ref: ${promo.paymentRef} • ${MoneyUtils.formatPkr(promo.amountPaisa)}", style = MaterialTheme.typography.bodySmall)
                                if (promo.reviewReason.isNotBlank()) {
                                    Text("Owner Review: ${promo.reviewReason}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ContactOwnerScreen(
    business: BusinessProfile,
    marketplaceState: MarketplaceUiState,
    viewModel: MarketplaceViewModel
) {
    val extended = LocalKarobarColors.current
    var subject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("contact_owner_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.SupportAgent, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Contact Platform Owner", style = MaterialTheme.typography.headlineMedium)
                    Text("Works offline too — tickets auto-sync with ID ${business.profileId.ifBlank { "Pending" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(8.dp))
            com.example.ui.components.ProfileIdBadgeChip(
                profileId = business.profileId,
                verificationStatus = business.verificationStatus
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("ticket_subject_input"))
                    OutlinedTextField(value = message, onValueChange = { message = it }, label = { Text("Message *") }, minLines = 3, modifier = Modifier.fillMaxWidth().testTag("ticket_message_input"))
                    Button(
                        onClick = {
                            if (subject.isNotBlank() && message.isNotBlank()) {
                                viewModel.submitSupportTicket(business, TicketType.SUPPORT, "", subject, message) {
                                    subject = ""
                                    message = ""
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("submit_ticket_button")
                    ) {
                        Text("Send Support Ticket")
                    }
                }
            }
        }

        item { Text("My Support Tickets", style = MaterialTheme.typography.titleMedium) }

        if (marketplaceState.supportTickets.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.SupportAgent,
                    title = "No Support Tickets",
                    description = "Any tickets or feature access requests you send to the platform owner appear here."
                )
            }
        } else {
            items(marketplaceState.supportTickets, key = { it.id }) { t ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(t.subject, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text(
                                text = if (t.syncStatus != SyncStatus.SYNCED) "${t.status.name} (QUEUED)" else t.status.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (t.syncStatus != SyncStatus.SYNCED) extended.warning else extended.info
                            )
                        }
                        Text(t.message, style = MaterialTheme.typography.bodySmall)
                        if (t.ownerReply.isNotBlank()) {
                            Surface(color = extended.successContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Text("Owner Reply: ${t.ownerReply}", style = MaterialTheme.typography.bodySmall, color = extended.success, modifier = Modifier.padding(8.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GoogleBackupRestoreScreen(
    session: SessionUiState,
    business: BusinessProfile,
    userEmail: String,
    onSyncAndRestore: () -> Unit
) {
    val lastSyncText = remember(session.pendingSyncSummary.lastSyncEpochMs) {
        if (session.pendingSyncSummary.lastSyncEpochMs <= 0L) "Not synced yet in this session"
        else SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date(session.pendingSyncSummary.lastSyncEpochMs))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("google_backup_screen"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Column {
                Text("Google Cloud Backup & Restore", style = MaterialTheme.typography.headlineMedium)
                Text("Account: $userEmail", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Sync Health", style = MaterialTheme.typography.titleMedium)
                    SyncStatusBadge(summary = session.pendingSyncSummary, onSyncClick = onSyncAndRestore)
                }
                Text("Active Business: ${business.name}", style = MaterialTheme.typography.bodyMedium)
                Text("Pending Queue Items: ${session.pendingSyncSummary.pendingCount} | Failed Retries: ${session.pendingSyncSummary.failedCount} | Conflicts: ${session.pendingSyncSummary.conflictCount}", style = MaterialTheme.typography.bodySmall)
                Text("Last Cloud Sync: $lastSyncText • Auto-Interval: ${session.platformSettings.offlineSyncIntervalMinutes}m", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Button(
                    onClick = onSyncAndRestore,
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("sync_now_button")
                ) {
                    Icon(Icons.Filled.CloudSync, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Sync Local Queue & Restore from Cloud")
                }
            }
        }
    }
}
