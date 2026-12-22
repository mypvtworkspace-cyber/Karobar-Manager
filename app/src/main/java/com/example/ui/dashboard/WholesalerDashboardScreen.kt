package com.example.ui.dashboard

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.BusinessProfile
import com.example.domain.model.BusinessStatus
import com.example.domain.model.EnquiryItem
import com.example.domain.model.EnquiryStatus
import com.example.domain.model.FeatureAccessDecision
import com.example.domain.model.FeatureKey
import com.example.domain.model.WholesalerListing
import com.example.domain.util.MoneyUtils
import com.example.ui.components.AnnouncementOrGreetingBanner
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.InboxBellButton
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.ProfileIdBadgeChip
import com.example.ui.components.SyncStatusBadge
import com.example.ui.navigation.AppRoute
import com.example.ui.theme.LocalKarobarColors
import com.example.ui.theme.LocalKarobarStrings
import com.example.ui.theme.MoneyTextStyle
import com.example.ui.viewmodel.SessionUiState

@Composable
fun WholesalerDashboardScreen(
    session: SessionUiState,
    business: BusinessProfile,
    myListing: WholesalerListing?,
    enquiries: List<EnquiryItem>,
    onRespondToEnquiry: (enquiryId: String, quoteSummary: String, quoteAmountPaisa: Long) -> Unit,
    onNavigate: (AppRoute) -> Unit,
    onSyncNow: () -> Unit,
    onFeatureLocked: (FeatureAccessDecision) -> Unit = {}
) {
    val strings = LocalKarobarStrings.current
    val extended = LocalKarobarColors.current
    var quotingEnquiry by remember { mutableStateOf<EnquiryItem?>(null) }
    val totalUnread = session.unreadMessagesCount + session.unreadNotificationsCount

    fun runIfFeatureAllowed(key: FeatureKey, action: () -> Unit) {
        val decision = session.featureDecisions[key.key]
        if (decision == null || decision.allowed) {
            action()
        } else {
            onFeatureLocked(decision)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("wholesaler_dashboard_screen"),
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
                    Text(business.name, style = MaterialTheme.typography.headlineMedium)
                    Text("Wholesaler Portal • ${business.city}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                modifier = Modifier.testTag("wholesaler_profile_chip")
            )
        }

        item {
            AnnouncementOrGreetingBanner(
                announcement = session.activeBanner,
                greetingPeriod = session.greetingPeriod,
                businessName = business.name
            )
        }

        if (business.status != BusinessStatus.APPROVED && business.status != BusinessStatus.ACTIVE) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.HourglassTop, contentDescription = "Pending Approval", tint = MaterialTheme.colorScheme.tertiary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Approval: ${business.status.name} • Verification: ${business.verificationStatus.name}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = strings.wholesalerPendingUrdu,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        if (business.statusReason.isNotBlank()) {
                            Text("Owner note: ${business.statusReason}", style = MaterialTheme.typography.bodySmall)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onNavigate(AppRoute.ContactOwner) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("wholesaler_contact_owner_button")
                            ) {
                                Text("Contact Owner")
                            }
                            OutlinedButton(
                                onClick = { onNavigate(AppRoute.MyProfile) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("wholesaler_view_profile_button")
                            ) {
                                Icon(Icons.Filled.Person, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(strings.viewMyProfileLabel)
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiMetricCard(
                    title = "Retailer Enquiries",
                    value = "${enquiries.size}",
                    subtitle = "${enquiries.count { it.status == EnquiryStatus.OPEN }} open",
                    icon = Icons.Filled.QuestionAnswer,
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricCard(
                    title = "Verified Rating",
                    value = if ((myListing?.ratingCount ?: 0) > 0) String.format(java.util.Locale.US, "%.1f ★", myListing!!.ratingAvg) else "New",
                    subtitle = "${myListing?.ratingCount ?: 0} retailer reviews",
                    icon = Icons.Filled.Star,
                    accentColor = extended.gold,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Visibility & Manual Access Fee", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Access Fee Status: ${business.subscriptionStatus.name} (Manual Owner Approval)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (myListing != null) {
                        Text("MOQ: ${myListing.moqText}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Catalog: ${myListing.catalogSummary}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val adsLocked = session.featureDecisions[FeatureKey.SPONSORSHIP_ADS.key]?.allowed == false
                    Button(
                        onClick = {
                            runIfFeatureAllowed(FeatureKey.SPONSORSHIP_ADS) {
                                onNavigate(AppRoute.AdvertiseWithUs)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("wholesaler_promote_button")
                    ) {
                        Icon(if (adsLocked) Icons.Filled.Lock else Icons.Filled.Campaign, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Promote My Business / Sponsor / Ads")
                    }
                }
            }
        }

        item {
            Text("Incoming Retailer Enquiries", style = MaterialTheme.typography.titleMedium)
        }

        if (enquiries.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.LocalShipping,
                    title = "No Enquiries Yet",
                    description = "Once your wholesaler account is approved, retailers in Discover & Best Wholesalers can send bulk quote requests."
                )
            }
        } else {
            items(enquiries, key = { it.id }) { enq ->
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
                            Text(enq.retailerName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Surface(
                                color = if (enq.status == EnquiryStatus.OPEN) extended.warningContainer else extended.successContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = enq.status.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text("Items: ${enq.requestedItems}", style = MaterialTheme.typography.bodyMedium)
                        if (enq.message.isNotBlank()) {
                            Text(enq.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (enq.status == EnquiryStatus.QUOTED) {
                            Text(
                                text = "Quoted: ${MoneyUtils.formatPkr(enq.quoteAmountPaisa)} — ${enq.quoteSummary}",
                                style = MoneyTextStyle,
                                color = extended.success
                            )
                        } else {
                            val quoteLocked = session.featureDecisions[FeatureKey.WHOLESALER_QUOTES.key]?.allowed == false
                            Button(
                                onClick = {
                                    runIfFeatureAllowed(FeatureKey.WHOLESALER_QUOTES) {
                                        quotingEnquiry = enq
                                    }
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("reply_enquiry_${enq.id}")
                            ) {
                                if (quoteLocked) {
                                    Icon(Icons.Filled.Lock, contentDescription = "Locked")
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text("Send Price Quote")
                            }
                        }
                    }
                }
            }
        }
    }

    quotingEnquiry?.let { enq ->
        var summary by remember { mutableStateOf("") }
        var amountStr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { quotingEnquiry = null },
            title = { Text("Send Quote to ${enq.retailerName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Requested: ${enq.requestedItems}", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        label = { Text("Quoted Total (PKR)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = summary,
                        onValueChange = { summary = it },
                        label = { Text("Terms, delivery & unit breakdown") },
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val paisa = MoneyUtils.rupeesToPaisa(amountStr) ?: 0L
                        if (summary.isNotBlank() && paisa > 0L) {
                            onRespondToEnquiry(enq.id, summary, paisa)
                            quotingEnquiry = null
                        }
                    }
                ) { Text("Send Quote") }
            },
            dismissButton = {
                TextButton(onClick = { quotingEnquiry = null }) { Text("Cancel") }
            }
        )
    }
}
