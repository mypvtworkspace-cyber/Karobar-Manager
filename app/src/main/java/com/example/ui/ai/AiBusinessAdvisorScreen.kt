package com.example.ui.ai

import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AssistChip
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.BusinessProfile
import com.example.domain.model.FeatureKey
import com.example.domain.util.MoneyUtils
import com.example.ui.components.ProfileIdBadgeChip
import com.example.ui.theme.LocalKarobarStrings
import com.example.ui.viewmodel.AiAdvisorUiState
import com.example.ui.viewmodel.AiAdvisorViewModel
import com.example.ui.viewmodel.OperationsUiState
import com.example.ui.viewmodel.SessionUiState

@Composable
fun AiBusinessAdvisorScreen(
    session: SessionUiState,
    business: BusinessProfile,
    opsState: OperationsUiState,
    aiState: AiAdvisorUiState,
    viewModel: AiAdvisorViewModel,
    onViewMyProfile: () -> Unit = {},
    onContactOwner: () -> Unit = {}
) {
    val context = LocalContext.current
    val strings = LocalKarobarStrings.current
    val summary = session.dashboardSummary
    val isUrdu = session.preferences.languageCode == "ur"
    val aiDecision = session.featureDecisions[FeatureKey.AI_BUSINESS_ADVISOR.key]
    if (aiDecision != null && !aiDecision.allowed) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp)
                .testTag("ai_advisor_locked"),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.Lock, contentDescription = strings.featureLockedTitle, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(44.dp))
                    Text(strings.aiAdvisor, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    ProfileIdBadgeChip(profileId = business.profileId, verificationStatus = business.verificationStatus, onClick = onViewMyProfile)
                    Text(
                        text = if (isUrdu) aiDecision.reasonMessageUr else aiDecision.reasonMessageEn,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onContactOwner,
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("ai_locked_contact_owner_button")
                    ) {
                        Icon(Icons.Filled.SupportAgent, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.contactOwnerLabel)
                    }
                    OutlinedButton(
                        onClick = onViewMyProfile,
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("ai_locked_view_profile_button")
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

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val bitmap = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val src = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(src) { decoder, _, _ -> decoder.isMutableRequired = false }
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
            } catch (_: Exception) {
                null
            }
            viewModel.attachBitmap(bitmap)
        }
    }

    val presets = listOf(
        "Cash Flow & Khata Recovery" to "Analyze my today's sales split, receivable Khata (${MoneyUtils.formatPkr(summary.totalReceivablePaisa)}), and payable (${MoneyUtils.formatPkr(summary.totalPayablePaisa)}). Recommend concrete cash recovery actions.",
        "Restock Priority Plan" to "Review my ${summary.lowStockCount} low-stock products and inventory cost value (${MoneyUtils.formatPkr(summary.inventoryCostValuePaisa)}). What should I restock first?",
        "Margin & Expense Audit" to "Review my gross profit (${MoneyUtils.formatPkr(summary.todayGrossProfitPaisa)}) and net profit (${MoneyUtils.formatPkr(summary.todayNetProfitPaisa)}) and suggest practical margin improvements."
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("ai_business_advisor_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Column {
                Text(strings.aiAdvisor, style = MaterialTheme.typography.headlineMedium)
                Text("Grounded strictly in your observed ${business.name} metrics", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Observed Metrics Snapshot", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Today Revenue: ${MoneyUtils.formatPkr(summary.todayRevenuePaisa)} • Receivable: ${MoneyUtils.formatPkr(summary.totalReceivablePaisa)} • Low Stock: ${summary.lowStockCount}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { (label, prompt) ->
                item {
                    AssistChip(
                        onClick = { viewModel.askAdvisor(business, summary, opsState.products, prompt) },
                        label = { Text(label) }
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            ) {
                Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (aiState.attachedBitmap == null) "Attach Invoice/Shelf Photo" else "Change Photo")
            }
            if (aiState.attachedBitmap != null) {
                OutlinedButton(onClick = { viewModel.attachBitmap(null) }) { Text("Remove") }
            }
        }

        aiState.attachedBitmap?.let { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Attached invoice or shelf photo",
                modifier = Modifier.fillMaxWidth().height(140.dp)
            )
        }

        OutlinedTextField(
            value = aiState.promptText,
            onValueChange = { viewModel.setPromptText(it) },
            label = { Text("Ask Karobar AI Advisor (English or Roman Urdu)") },
            placeholder = { Text("e.g. How should I improve weekly cash flow?") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth().testTag("ai_prompt_input")
        )

        if (!session.platformSettings.aiAdvisorEnabled) {
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    "AI Business Advisor is currently disabled by Platform Owner configuration.",
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        Button(
            onClick = { viewModel.askAdvisor(business, summary, opsState.products) },
            enabled = !aiState.isGenerating && session.platformSettings.aiAdvisorEnabled,
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("ai_ask_button")
        ) {
            if (aiState.isGenerating) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Analyzing Real Metrics...")
            } else {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Ask AI Advisor")
            }
        }

        aiState.errorMessage?.let { err ->
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text(err, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
            }
        }

        if (aiState.responseText.isNotBlank()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("AI Recommendations (Advisory Only)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text(aiState.responseText, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
