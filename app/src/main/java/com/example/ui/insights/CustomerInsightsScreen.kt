package com.example.ui.insights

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Loyalty
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.domain.model.FeatureKey
import com.example.domain.model.LoyaltyTier
import com.example.domain.model.TicketType
import com.example.domain.util.MoneyUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ProfileIdBadgeChip
import com.example.ui.theme.LocalKarobarColors
import com.example.ui.theme.LocalKarobarStrings
import com.example.ui.theme.MoneyTextStyle
import com.example.ui.viewmodel.MarketplaceViewModel
import com.example.ui.viewmodel.OperationsUiState
import com.example.ui.viewmodel.SessionUiState

@Composable
fun CustomerInsightsScreen(
    session: SessionUiState,
    business: BusinessProfile,
    opsState: OperationsUiState,
    marketplaceViewModel: MarketplaceViewModel,
    onViewMyProfile: () -> Unit = {}
) {
    val strings = LocalKarobarStrings.current
    val extended = LocalKarobarColors.current
    val isUrdu = session.preferences.languageCode == "ur"
    val decision = session.featureDecisions[FeatureKey.CUSTOMER_INSIGHTS.key]
    val hasAccess = session.hasCustomerInsightsAccess && (decision?.allowed ?: true)

    if (!hasAccess) {
        val idLabel = business.profileId.ifBlank { strings.pendingServerAllocation }
        var note by remember { mutableStateOf("Requesting access to Customer Insights & Loyalty analytics for $idLabel (${business.name}).") }
        var sent by remember { mutableStateOf(false) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp)
                .testTag("customer_insights_locked"),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.Lock, contentDescription = "Locked Feature", tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(44.dp))
                    Text(strings.customerInsights, style = MaterialTheme.typography.headlineMedium)
                    ProfileIdBadgeChip(
                        profileId = business.profileId,
                        verificationStatus = business.verificationStatus,
                        onClick = onViewMyProfile
                    )
                    Text(
                        text = if (isUrdu) (decision?.reasonMessageUr ?: strings.limitedFeatureNotice)
                        else (decision?.reasonMessageEn ?: strings.limitedFeatureNotice),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Reason for access request") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = !sent,
                        onClick = {
                            marketplaceViewModel.submitSupportTicket(
                                business = business,
                                ticketType = TicketType.FEATURE_ACCESS,
                                featureKey = "customer_insights",
                                subject = "Access Request: Customer Insights [$idLabel]",
                                message = note
                            ) { sent = true }
                        },
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("request_insights_access_button")
                    ) {
                        Text(if (sent) "Request Submitted to Owner" else strings.requestAccess)
                    }
                    OutlinedButton(
                        onClick = onViewMyProfile,
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("insights_view_profile_button")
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

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("customer_insights_authorized"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(strings.customerInsights, style = MaterialTheme.typography.headlineMedium)
            Text("Real customer loyalty scores computed from observed Room/Firestore purchases & on-time Khata payments.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (opsState.loyaltyInsights.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Loyalty,
                    title = "No Customer Purchase History Yet",
                    description = "Add customers in Khata and assign POS sales to them to generate verified loyalty tiers."
                )
            }
        } else {
            items(opsState.loyaltyInsights, key = { it.customer.id }) { insight ->
                val badgeColor = when (insight.tier) {
                    LoyaltyTier.PLATINUM -> MaterialTheme.colorScheme.primary
                    LoyaltyTier.GOLD -> extended.gold
                    LoyaltyTier.SILVER -> extended.info
                    LoyaltyTier.BRONZE -> extended.warning
                }
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(insight.customer.name, style = MaterialTheme.typography.titleMedium)
                                Surface(color = badgeColor.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = insight.tier.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = badgeColor,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Visits: ${insight.customer.visitCount} • On-time payments: ${insight.customer.onTimePayments} • Avg Ticket: ${MoneyUtils.formatPkr(insight.averageTicketPaisa)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text("Total Spend: ${MoneyUtils.formatPkr(insight.customer.totalSpendPaisa)}", style = MoneyTextStyle)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${insight.score}/100", style = MaterialTheme.typography.titleLarge, color = badgeColor, fontWeight = FontWeight.Bold)
                            Text("Score", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}
