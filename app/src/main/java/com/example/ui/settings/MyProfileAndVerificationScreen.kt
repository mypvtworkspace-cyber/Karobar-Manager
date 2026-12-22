package com.example.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.BusinessProfile
import com.example.domain.model.BusinessStatus
import com.example.domain.model.BusinessType
import com.example.domain.model.FeatureAccessDecision
import com.example.domain.model.FeatureKey
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.VerificationStatus
import com.example.domain.util.MoneyUtils
import com.example.ui.components.ProfileIdBadgeChip
import com.example.ui.theme.LocalKarobarColors
import com.example.ui.theme.LocalKarobarStrings
import com.example.ui.viewmodel.SessionUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MyProfileAndVerificationScreen(
    uid: String,
    userEmail: String,
    session: SessionUiState,
    business: BusinessProfile,
    isBusy: Boolean,
    onSubmitVerification: (
        ownerName: String,
        phone: String,
        city: String,
        notes: String,
        evidenceUri: String,
        onDone: (Boolean) -> Unit
    ) -> Unit,
    onLockedFeatureClick: (FeatureAccessDecision) -> Unit,
    onContactOwner: () -> Unit
) {
    val strings = LocalKarobarStrings.current
    val extended = LocalKarobarColors.current
    val clipboard = LocalClipboardManager.current
    val isUrdu = session.preferences.languageCode == "ur"

    var copiedNotice by remember { mutableStateOf(false) }
    var ownerName by rememberSaveable(business.id) { mutableStateOf(business.ownerName.ifBlank { session.userProfile?.displayName.orEmpty() }) }
    var phone by rememberSaveable(business.id) { mutableStateOf(business.phone) }
    var city by rememberSaveable(business.id) { mutableStateOf(business.city) }
    var notes by rememberSaveable(business.id) { mutableStateOf("") }
    var evidenceUri by rememberSaveable(business.id) { mutableStateOf("") }
    var submitStatusText by remember { mutableStateOf<String?>(null) }

    val evidencePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            evidenceUri = uri.toString()
        }
    }

    val createdText = remember(business.createdAtEpochMs) {
        if (business.createdAtEpochMs <= 0L) "Just created"
        else SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date(business.createdAtEpochMs))
    }

    val relevantFeatures = remember(business.businessType) {
        if (business.businessType == BusinessType.WHOLESALER) {
            listOf(
                FeatureKey.WHOLESALER_QUOTES,
                FeatureKey.WHOLESALER_MARKETPLACE,
                FeatureKey.SPONSORSHIP_ADS,
                FeatureKey.AI_BUSINESS_ADVISOR,
                FeatureKey.CUSTOMER_INSIGHTS
            )
        } else {
            listOf(
                FeatureKey.POS_BILLING,
                FeatureKey.INVENTORY,
                FeatureKey.LEDGER,
                FeatureKey.WHOLESALER_MARKETPLACE,
                FeatureKey.CUSTOMER_INSIGHTS,
                FeatureKey.AI_BUSINESS_ADVISOR,
                FeatureKey.SPONSORSHIP_ADS
            )
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("my_profile_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Identity Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Badge, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        Column(Modifier.weight(1f)) {
                            Text(business.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "${business.businessType.name} • ${business.category} • ${business.city}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    ProfileIdBadgeChip(
                        profileId = business.profileId,
                        verificationStatus = business.verificationStatus
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(strings.profileIdLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = business.profileId.ifBlank { strings.pendingServerAllocation },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("profile_id_value")
                            )
                        }
                        if (business.profileId.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(business.profileId))
                                    copiedNotice = true
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("copy_profile_id_button")
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = strings.copyIdLabel, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (copiedNotice) strings.copiedLabel else strings.copyIdLabel)
                            }
                        }
                    }

                    Text(
                        text = "Firebase Auth UID: $uid",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("profile_uid_value")
                    )
                    Text(
                        text = "Owner Email: ${business.ownerEmail.ifBlank { userEmail }} • Created: $createdText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (business.verificationNote.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Owner Verification Note: ${business.verificationNote}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (business.businessType == BusinessType.WHOLESALER) {
                        val nowMs = System.currentTimeMillis()
                        val feeExpired = business.subscriptionStatus == SubscriptionStatus.EXPIRED ||
                            (business.subscriptionStatus == SubscriptionStatus.ACTIVE &&
                                business.subscriptionExpiresAtEpochMs in 1L..nowMs)
                        val feeExpText = if (business.subscriptionExpiresAtEpochMs > 0L) {
                            SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(business.subscriptionExpiresAtEpochMs))
                        } else "Not active"
                        val assessedFeeText = MoneyUtils.formatPkr(session.platformSettings.monthlySubscriptionFeePaisa)
                        val paymentVerificationLabel = when {
                            business.subscriptionStatus == SubscriptionStatus.ACTIVE && !feeExpired -> "VERIFIED BY OWNER"
                            feeExpired -> "RENEWAL VERIFICATION REQUIRED"
                            else -> "AWAITING OWNER FEE RECEIPT"
                        }
                        val quoteDecision = session.featureDecisions[FeatureKey.WHOLESALER_QUOTES.key]
                        val marketDecision = session.featureDecisions[FeatureKey.WHOLESALER_MARKETPLACE.key]
                        val featureEligibilityLabel = when {
                            quoteDecision?.allowed == true || marketDecision?.allowed == true -> "UNLOCKED (Active Marketplace & Quotes)"
                            else -> "LOCKED (${(quoteDecision ?: marketDecision)?.reasonCode ?: "RESTRICTED"})"
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wholesaler_six_status_card")
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    "Wholesaler Lifecycle (6 Independent Gates)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("1. Registration: ${business.status.name}", style = MaterialTheme.typography.bodySmall)
                                Text("2. Identity Verification: ${business.verificationStatus.name}", style = MaterialTheme.typography.bodySmall)
                                Text("3. Monthly Fee Assessment: $assessedFeeText / month", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "4. Monthly Fee Payment: ${if (feeExpired) "EXPIRED" else business.subscriptionStatus.name} • Until: $feeExpText",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (feeExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                )
                                Text("5. Payment Verification: $paymentVerificationLabel", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "6. Feature Eligibility: $featureEligibilityLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (quoteDecision?.allowed == true || marketDecision?.allowed == true) {
                                        extended.success
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Feature Permission Breakdown
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Feature Permissions & Verification Status", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    relevantFeatures.forEach { fk ->
                        val decision = session.featureDecisions[fk.key]
                        val allowed = decision?.allowed ?: false
                        val ent = session.entitlementsMap[fk.key]
                        val expiryText = if (ent != null && ent.expiresAtEpochMs > 0L) {
                            " • Expires ${SimpleDateFormat("dd MMM", Locale.US).format(Date(ent.expiresAtEpochMs))}"
                        } else ""

                        Surface(
                            onClick = {
                                if (!allowed && decision != null) onLockedFeatureClick(decision)
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (allowed) extended.successContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, if (allowed) extended.success.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("profile_feature_row_${fk.key}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(if (isUrdu) fk.labelUr else fk.labelEn, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = (if (isUrdu) decision?.reasonMessageUr else decision?.reasonMessageEn).orEmpty() + expiryText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = if (allowed) Icons.Filled.CheckCircle else Icons.Filled.Lock,
                                    contentDescription = if (allowed) "Unlocked" else "Locked",
                                    tint = if (allowed) extended.success else extended.warning
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onContactOwner,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("profile_contact_owner_button")
                    ) {
                        Icon(Icons.Filled.SupportAgent, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.contactOwnerLabel)
                    }
                }
            }
        }

        // 3. Verification Submission / Evidence Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.testTag("verification_submission_card")
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = if (business.verificationStatus == VerificationStatus.VERIFIED) "Verification Completed" else "Submit / Update Verification Details",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedTextField(
                        value = ownerName,
                        onValueChange = { ownerName = it },
                        label = { Text("Owner / Proprietor Full Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("verification_owner_name_input")
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Contact Phone / WhatsApp *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("verification_phone_input")
                    )
                    OutlinedTextField(
                        value = city,
                        onValueChange = { city = it },
                        label = { Text("Shop City / Mandi *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("verification_city_input")
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Shop Address / Trade Details for Owner Review") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("verification_notes_input")
                    )

                    OutlinedButton(
                        onClick = {
                            evidencePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("pick_verification_photo_button")
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (evidenceUri.isBlank()) "Attach Shop / Bill Photo (Optional Photo Picker)" else "Evidence Photo Attached")
                    }

                    submitStatusText?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }

                    Button(
                        enabled = !isBusy && ownerName.isNotBlank() && phone.isNotBlank() && city.isNotBlank(),
                        onClick = {
                            submitStatusText = null
                            onSubmitVerification(ownerName.trim(), phone.trim(), city.trim(), notes.trim(), evidenceUri) { ok ->
                                submitStatusText = if (ok) {
                                    "Verification request submitted for ${business.profileId.ifBlank { business.name }}."
                                } else {
                                    "Submission queued or failed; check connection and retry."
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 50.dp)
                            .testTag("submit_verification_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Submit Verification Request")
                    }
                }
            }
        }

        if (session.verificationApplications.isNotEmpty()) {
            item {
                Text("My Verification Submissions (${session.verificationApplications.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(session.verificationApplications, key = { it.applicationId }) { app ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(app.profileId.ifBlank { app.businessName }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(app.status.name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                        Text("${app.ownerName} • ${app.phone} • ${app.city}", style = MaterialTheme.typography.bodySmall)
                        if (app.reviewReason.isNotBlank()) {
                            Text("Owner Decision Note: ${app.reviewReason}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
