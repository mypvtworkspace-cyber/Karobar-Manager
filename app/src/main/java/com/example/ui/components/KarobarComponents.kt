package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.model.AnnouncementBanner
import com.example.domain.model.BusinessProfile
import com.example.domain.model.FeatureAccessDecision
import com.example.domain.model.FeatureKey
import com.example.domain.model.PlatformSettings
import com.example.domain.model.TimeGreetingPeriod
import com.example.domain.model.VerificationStatus
import com.example.domain.repository.PendingSyncSummary
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldAccentLight
import com.example.ui.theme.LocalKarobarColors
import com.example.ui.theme.LocalKarobarStrings
import com.example.ui.theme.MoneyTextStyle

@Composable
fun AnnouncementOrGreetingBanner(
    announcement: AnnouncementBanner?,
    greetingPeriod: TimeGreetingPeriod,
    businessName: String,
    modifier: Modifier = Modifier
) {
    val strings = LocalKarobarStrings.current
    val extended = LocalKarobarColors.current
    val gradient = if (announcement != null) {
        Brush.horizontalGradient(listOf(EmeraldContainer, EmeraldPrimary))
    } else {
        Brush.horizontalGradient(listOf(EmeraldPrimary, Color(0xFF1A7A5B)))
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("top_banner_card"),
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradient)
                .padding(16.dp)
        ) {
            if (announcement != null) {
                Row(verticalAlignment = Alignment.Top) {
                    Surface(
                        shape = CircleShape,
                        color = GoldAccentLight.copy(alpha = 0.22f),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Campaign,
                                contentDescription = "Owner Announcement",
                                tint = GoldAccentLight,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Surface(
                            color = GoldAccentLight,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "OWNER NOTICE",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF2B1D00),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = announcement.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = announcement.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                }
            } else {
                val (greetingText, icon) = when (greetingPeriod) {
                    TimeGreetingPeriod.MORNING -> strings.goodMorning to Icons.Filled.WbSunny
                    TimeGreetingPeriod.AFTERNOON -> strings.goodAfternoon to Icons.Filled.WbTwilight
                    TimeGreetingPeriod.EVENING -> strings.goodEvening to Icons.Filled.NightsStay
                    TimeGreetingPeriod.NIGHT -> strings.goodNight to Icons.Filled.NightsStay
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = greetingText,
                            style = MaterialTheme.typography.labelLarge,
                            color = extended.gold.let { GoldAccentLight }
                        )
                        Text(
                            text = businessName.ifBlank { strings.appTitle },
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = greetingText,
                                tint = GoldAccentLight,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun KpiMetricCard(
    title: String,
    value: String,
    subtitle: String? = null,
    icon: ImageVector,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Card(
        modifier = modifier.then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = value,
                style = MoneyTextStyle.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SyncStatusBadge(
    summary: PendingSyncSummary,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalKarobarColors.current
    val (bg, fg, icon, label) = when {
        summary.failedCount > 0 -> Quad(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.error,
            Icons.Filled.ErrorOutline,
            "${summary.failedCount} sync retry"
        )
        summary.pendingCount > 0 -> Quad(
            extended.warningContainer,
            extended.warning,
            Icons.Filled.CloudSync,
            "${summary.pendingCount} pending"
        )
        else -> Quad(
            extended.successContainer,
            extended.success,
            Icons.Filled.CloudDone,
            "Synced"
        )
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = bg,
        modifier = modifier
            .clickable(onClick = onSyncClick)
            .testTag("sync_status_badge")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = fg, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun SponsoredBadge(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = GoldAccent.copy(alpha = 0.16f),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = "Sponsored",
                tint = GoldAccent,
                modifier = Modifier.size(12.dp)
            )
            Spacer(Modifier.width(3.dp))
            Text(
                text = "SPONSORED",
                style = MaterialTheme.typography.labelSmall,
                color = GoldAccent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (action != null) {
                Spacer(Modifier.height(14.dp))
                action()
            }
        }
    }
}

@Composable
fun ProfileIdBadgeChip(
    profileId: String,
    verificationStatus: VerificationStatus,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalKarobarStrings.current
    val extended = LocalKarobarColors.current
    val clipboardManager = LocalClipboardManager.current
    val displayId = profileId.ifBlank { strings.pendingServerAllocation }

    val (badgeBg, badgeFg, icon) = when (verificationStatus) {
        VerificationStatus.VERIFIED -> Triple(extended.successContainer, extended.success, Icons.Filled.VerifiedUser)
        VerificationStatus.REJECTED -> Triple(MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.error, Icons.Filled.ErrorOutline)
        VerificationStatus.CHANGES_REQUESTED -> Triple(extended.warningContainer, extended.warning, Icons.Filled.HourglassTop)
        VerificationStatus.PENDING, VerificationStatus.UNDER_REVIEW -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.primary,
            Icons.Filled.Badge
        )
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = badgeBg,
        border = BorderStroke(1.dp, badgeFg.copy(alpha = 0.35f)),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Icon(imageVector = icon, contentDescription = verificationStatus.name, tint = badgeFg, modifier = Modifier.size(18.dp))
            Text(
                text = "$displayId • ${verificationStatus.name}",
                style = MaterialTheme.typography.labelLarge,
                color = badgeFg,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (profileId.isNotBlank()) {
                IconButton(
                    onClick = { clipboardManager.setText(AnnotatedString(profileId)) },
                    modifier = Modifier.testTag("badge_copy_profile_id")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = strings.copyIdLabel,
                        tint = badgeFg,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun FeatureAccessGateDialog(
    decision: FeatureAccessDecision,
    business: BusinessProfile,
    platformSettings: PlatformSettings,
    isUrdu: Boolean,
    onDismiss: () -> Unit,
    onViewMyProfile: () -> Unit,
    onSubmitSupportTicket: (subject: String, message: String, onDone: () -> Unit) -> Unit
) {
    val strings = LocalKarobarStrings.current
    val context = LocalContext.current
    val featureEnum = FeatureKey.fromKey(decision.featureKey)
    val featureTitle = if (isUrdu) {
        featureEnum?.labelUr ?: decision.featureKey
    } else {
        featureEnum?.labelEn ?: decision.featureKey
    }
    val idLabel = business.profileId.ifBlank { strings.pendingServerAllocation }
    var note by remember(decision.featureKey, business.id) {
        mutableStateOf("Requesting access for $idLabel (${business.name}) — ${featureEnum?.labelEn ?: decision.featureKey}.")
    }
    var ticketSent by remember(decision.featureKey, business.id) { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 520.dp)
                .testTag("feature_access_gate_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = strings.featureLockedTitle,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Text(
                        text = featureTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${strings.profileIdLabel}: $idLabel",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${business.businessType.name} • Verification: ${business.verificationStatus.name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = if (isUrdu) decision.reasonMessageUr else decision.reasonMessageEn,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isUrdu) decision.reasonMessageEn else decision.reasonMessageUr,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note for Platform Owner") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gate_request_note_input")
                )

                if (ticketSent) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Request submitted with Profile ID $idLabel. Owner will review shortly.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                val hasExternalContact = platformSettings.ownerSupportWhatsApp.isNotBlank() ||
                    platformSettings.ownerSupportPhone.isNotBlank() ||
                    platformSettings.ownerSupportEmail.isNotBlank()
                if (hasExternalContact) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        if (platformSettings.ownerSupportWhatsApp.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    val digits = platformSettings.ownerSupportWhatsApp.filter { it.isDigit() }
                                    val encoded = Uri.encode("Assalam-o-Alaikum, Profile ID: $idLabel, Feature: ${decision.featureKey}. $note")
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits?text=$encoded"))
                                    try { context.startActivity(intent) } catch (_: Exception) {}
                                },
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("gate_whatsapp_owner_button")
                            ) {
                                Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("WhatsApp")
                            }
                        }
                        if (platformSettings.ownerSupportEmail.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    val intent = Intent(Intent.ACTION_SENDTO).apply {
                                        data = Uri.parse("mailto:${platformSettings.ownerSupportEmail}")
                                        putExtra(Intent.EXTRA_SUBJECT, "Karobar Access Request [$idLabel] - ${decision.featureKey}")
                                        putExtra(Intent.EXTRA_TEXT, "Profile ID: $idLabel\nUID: ${business.ownerUid}\n\n$note")
                                    }
                                    try { context.startActivity(intent) } catch (_: Exception) {}
                                },
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("gate_email_owner_button")
                            ) {
                                Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Email")
                            }
                        }
                        if (platformSettings.ownerSupportPhone.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${platformSettings.ownerSupportPhone}"))
                                    try { context.startActivity(intent) } catch (_: Exception) {}
                                },
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("gate_call_owner_button")
                            ) {
                                Icon(Icons.Filled.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Call")
                            }
                        }
                    }
                }

                Button(
                    enabled = !ticketSent,
                    onClick = {
                        val subject = "Feature Access: ${featureEnum?.labelEn ?: decision.featureKey} [$idLabel]"
                        onSubmitSupportTicket(subject, note.ifBlank { "Please verify and unlock ${decision.featureKey} for $idLabel." }) {
                            ticketSent = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("gate_contact_owner_button")
                ) {
                    Icon(Icons.Filled.SupportAgent, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (ticketSent) "Sent to Owner" else strings.contactOwnerLabel)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onViewMyProfile()
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("gate_view_profile_button")
                    ) {
                        Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.viewMyProfileLabel)
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("gate_close_button")
                    ) {
                        Text("Close")
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
