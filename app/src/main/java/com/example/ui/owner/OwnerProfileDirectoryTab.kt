package com.example.ui.owner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.model.BusinessStatus
import com.example.domain.model.BusinessType
import com.example.domain.model.FeatureKey
import com.example.domain.model.OwnerProfileSearchResult
import com.example.domain.model.SubscriptionStatus
import com.example.domain.model.VerificationStatus
import com.example.domain.rules.FeatureAccessPolicy
import com.example.domain.util.MoneyUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ProfileIdBadgeChip
import com.example.ui.theme.LocalKarobarColors
import com.example.ui.viewmodel.OwnerControlUiState
import com.example.ui.viewmodel.OwnerViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OwnerProfilesSearchTab(
    state: OwnerControlUiState,
    isBusy: Boolean,
    viewModel: OwnerViewModel
) {
    var searchQuery by rememberSaveable { mutableStateOf(state.profileSearchQuery) }
    val typeOptions = listOf("ALL", "RETAILER", "WHOLESALER")
    val statusOptions = listOf("ALL", "PENDING", "VERIFIED", "SUSPENDED", "EXPIRED_FEE")

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("owner_profiles_search_tab")
    ) {
        val isWide = maxWidth >= 840.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // Search and filters header
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { next ->
                                searchQuery = next
                                viewModel.searchProfiles(
                                    query = next,
                                    typeFilter = state.profileTypeFilter,
                                    statusFilter = state.profileStatusFilter
                                )
                            },
                            label = { Text("Search KMR-XXXXX, KMW-XXXXX, UID, Name, Email, Phone") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    viewModel.searchProfiles(searchQuery, state.profileTypeFilter, state.profileStatusFilter)
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("owner_profile_search_input")
                        )
                        Button(
                            onClick = {
                                viewModel.searchProfiles(
                                    query = searchQuery,
                                    typeFilter = state.profileTypeFilter,
                                    statusFilter = state.profileStatusFilter
                                )
                            },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("owner_profile_search_button")
                        ) {
                            Text("Search")
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(typeOptions) { typeOpt ->
                            FilterChip(
                                selected = state.profileTypeFilter == typeOpt,
                                onClick = {
                                    viewModel.searchProfiles(
                                        query = searchQuery,
                                        typeFilter = typeOpt,
                                        statusFilter = state.profileStatusFilter
                                    )
                                },
                                label = { Text(typeOpt) },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("owner_filter_type_$typeOpt")
                            )
                        }
                        items(statusOptions) { statusOpt ->
                            FilterChip(
                                selected = state.profileStatusFilter == statusOpt,
                                onClick = {
                                    viewModel.searchProfiles(
                                        query = searchQuery,
                                        typeFilter = state.profileTypeFilter,
                                        statusFilter = statusOpt
                                    )
                                },
                                label = { Text(statusOpt.replace('_', ' ')) },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("owner_filter_status_$statusOpt")
                            )
                        }
                    }

                    if (state.isSearchingProfiles) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ProfileResultsList(
                        results = state.profileSearchResults,
                        selectedBusinessId = state.inspectedProfileBundle?.business?.id,
                        onInspect = { viewModel.inspectProfile(it.business) },
                        modifier = Modifier
                            .weight(0.45f)
                            .fillMaxHeight()
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .weight(0.55f)
                            .fillMaxHeight()
                    ) {
                        val bundle = state.inspectedProfileBundle
                        if (bundle == null) {
                            EmptyStateCard(
                                icon = Icons.Filled.Badge,
                                title = "Select a KMR / KMW Profile",
                                description = "Tap any profile on the left to inspect its permanent ID, verification documents, feature gates, and wholesaler fee ledger.",
                                modifier = Modifier.padding(24.dp)
                            )
                        } else {
                            OwnerProfileInspectorPane(
                                bundle = bundle,
                                state = state,
                                isBusy = isBusy,
                                viewModel = viewModel,
                                onClose = { viewModel.clearInspectedProfile() }
                            )
                        }
                    }
                }
            } else {
                ProfileResultsList(
                    results = state.profileSearchResults,
                    selectedBusinessId = state.inspectedProfileBundle?.business?.id,
                    onInspect = { viewModel.inspectProfile(it.business) },
                    modifier = Modifier.fillMaxSize()
                )

                val phoneBundle = state.inspectedProfileBundle
                if (phoneBundle != null) {
                    Dialog(
                        onDismissRequest = { viewModel.clearInspectedProfile() },
                        properties = DialogProperties(usePlatformDefaultWidth = false)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth(0.95f)
                                .fillMaxHeight(0.90f)
                        ) {
                            OwnerProfileInspectorPane(
                                bundle = phoneBundle,
                                state = state,
                                isBusy = isBusy,
                                viewModel = viewModel,
                                onClose = { viewModel.clearInspectedProfile() }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileResultsList(
    results: List<OwnerProfileSearchResult>,
    selectedBusinessId: String?,
    onInspect: (OwnerProfileSearchResult) -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalKarobarColors.current
    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.testTag("owner_profile_results_list")
    ) {
        if (results.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Search,
                    title = "No Matching Profiles",
                    description = "Try a KMR-XXXXX or KMW-XXXXX ID, Auth UID, owner email, phone, or clear status filters."
                )
            }
        } else {
            items(results, key = { it.business.id }) { res ->
                val biz = res.business
                val isSelected = biz.id == selectedBusinessId
                val feeExpired = biz.businessType == BusinessType.WHOLESALER &&
                    (biz.subscriptionStatus == SubscriptionStatus.EXPIRED ||
                        (biz.subscriptionStatus == SubscriptionStatus.ACTIVE &&
                            biz.subscriptionExpiresAtEpochMs in 1L..System.currentTimeMillis()))

                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        else MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onInspect(res) }
                        .testTag("owner_profile_card_${biz.id}")
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = biz.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (biz.verificationStatus == VerificationStatus.VERIFIED) extended.successContainer
                                else MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = biz.businessType.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        ProfileIdBadgeChip(
                            profileId = biz.profileId,
                            verificationStatus = biz.verificationStatus
                        )

                        Text(
                            text = "Owner: ${biz.ownerName.ifBlank { "—" }} • ${biz.ownerEmail.ifBlank { "No email" }} • ${biz.phone.ifBlank { "No phone" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "UID: ${biz.ownerUid} • Account: ${biz.status.name}" +
                                if (biz.businessType == BusinessType.WHOLESALER) {
                                    " • Fee: ${if (feeExpired) "EXPIRED" else biz.subscriptionStatus.name}"
                                } else {
                                    ""
                                },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (feeExpired || biz.status == BusinessStatus.SUSPENDED) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedButton(
                            onClick = { onInspect(res) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("owner_inspect_profile_${biz.id}")
                        ) {
                            Text("Inspect & Manage Profile")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OwnerProfileInspectorPane(
    bundle: OwnerProfileSearchResult,
    state: OwnerControlUiState,
    isBusy: Boolean,
    viewModel: OwnerViewModel,
    onClose: (() -> Unit)? = null
) {
    val biz = bundle.business
    val clipboardManager = LocalClipboardManager.current
    val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US) }

    var verifyReason by remember(biz.id, biz.verificationStatus) { mutableStateOf(biz.verificationNote) }
    var unlockAllOnVerify by remember(biz.id) { mutableStateOf(true) }
    var selectedExpiryDays by remember(biz.id) { mutableIntStateOf(0) } // 0 = no expiry
    var featureNote by remember(biz.id) { mutableStateOf("Owner feature gate update") }
    var statusReason by remember(biz.id) { mutableStateOf("") }
    var directMsgTitle by remember(biz.id) { mutableStateOf("") }
    var directMsgBody by remember(biz.id) { mutableStateOf("") }
    var showFeeDialog by remember(biz.id) { mutableStateOf(false) }
    var pendingStatusAction by remember(biz.id) { mutableStateOf<Triple<String, BusinessStatus, String>?>(null) }
    var pendingVerificationAction by remember(biz.id) { mutableStateOf<Triple<VerificationStatus, String, Boolean>?>(null) }

    val latestApp = bundle.latestVerification
        ?: state.verificationApplications.filter { it.businessId == biz.id }.maxByOrNull { it.submittedAtEpochMs }
    val approvalsForBiz = remember(state.wholesalerApprovals, biz.id) {
        state.wholesalerApprovals.filter { it.businessId == biz.id }
    }
    val paymentsForBiz = remember(state.wholesalerPayments, biz.id) {
        state.wholesalerPayments.filter { it.businessId == biz.id }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("owner_profile_inspector_pane"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(biz.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "${biz.businessType.name} • ${biz.city} • ${biz.category}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (onClose != null) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("owner_inspector_close_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close Inspector")
                }
            }
        }

        // Permanent Identity Summary Card
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ProfileIdBadgeChip(
                    profileId = biz.profileId,
                    verificationStatus = biz.verificationStatus
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Auth UID: ${biz.ownerUid}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { clipboardManager.setText(AnnotatedString(biz.ownerUid)) },
                        modifier = Modifier.testTag("owner_copy_uid_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy UID")
                    }
                }
                Text("Owner: ${biz.ownerName.ifBlank { "—" }} • Email: ${biz.ownerEmail.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall)
                Text("Phone: ${biz.phone.ifBlank { "—" }} • Business ID: ${biz.id}", style = MaterialTheme.typography.bodySmall)
                if (biz.createdAtEpochMs > 0L) {
                    Text(
                        "Created: ${dateFormatter.format(Date(biz.createdAtEpochMs))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (latestApp != null) {
                    HorizontalDivider()
                    Text(
                        "Latest Verification App (${latestApp.status.name}): ${latestApp.notes.ifBlank { "No notes" }}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (latestApp.evidenceUri.isNotBlank()) {
                        Text(
                            "Evidence Attached: ${latestApp.evidenceUri}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Verification Review Controls
        Card(
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Verification Review & Activation", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(
                    value = verifyReason,
                    onValueChange = { verifyReason = it },
                    label = { Text("Verification Review Reason / Note") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner_verify_reason_input")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { unlockAllOnVerify = !unlockAllOnVerify }
                ) {
                    Checkbox(
                        checked = unlockAllOnVerify,
                        onCheckedChange = { unlockAllOnVerify = it },
                        modifier = Modifier.testTag("owner_verify_unlock_all_checkbox")
                    )
                    Text("Unlock all standard features on VERIFIED approval", style = MaterialTheme.typography.bodySmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            pendingVerificationAction = Triple(
                                VerificationStatus.VERIFIED,
                                verifyReason.ifBlank { "Verified by Platform Owner" },
                                unlockAllOnVerify
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("owner_verify_approve_button")
                    ) { Text("Verify") }
                    OutlinedButton(
                        onClick = {
                            pendingVerificationAction = Triple(
                                VerificationStatus.CHANGES_REQUESTED,
                                verifyReason.ifBlank { "Additional verification info requested" },
                                false
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("owner_verify_changes_button")
                    ) { Text("Changes") }
                    OutlinedButton(
                        onClick = {
                            pendingVerificationAction = Triple(
                                VerificationStatus.REJECTED,
                                verifyReason.ifBlank { "Verification rejected by Owner" },
                                false
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("owner_verify_reject_button")
                    ) { Text("Reject") }
                }
            }
        }

        // Granular Feature Entitlements
        Card(
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Granular Feature Gates", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Optional Expiry for Unlocked Features:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "No Expiry", 7 to "7 Days", 30 to "30 Days").forEach { (days, label) ->
                        FilterChip(
                            selected = selectedExpiryDays == days,
                            onClick = { selectedExpiryDays = days },
                            label = { Text(label) },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = featureNote,
                    onValueChange = { featureNote = it },
                    label = { Text("Entitlement Audit Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                HorizontalDivider()
                FeatureKey.entries.forEach { fk ->
                    val existing = bundle.entitlements[fk.key]
                    val now = System.currentTimeMillis()
                    val isCurrentlyEnabled = existing?.enabled == true &&
                        (existing.expiresAtEpochMs == 0L || existing.expiresAtEpochMs > now)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(fk.labelEn, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            val expSuffix = if (existing != null && existing.expiresAtEpochMs > 0L) {
                                " • Exp: ${dateFormatter.format(Date(existing.expiresAtEpochMs))}"
                            } else ""
                            Text(
                                text = "${fk.key} • ${if (isCurrentlyEnabled) "UNLOCKED" else "LOCKED"}$expSuffix",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isCurrentlyEnabled,
                            enabled = !isBusy,
                            onCheckedChange = { enable ->
                                val expMs = if (enable && selectedExpiryDays > 0) {
                                    System.currentTimeMillis() + selectedExpiryDays * 86_400_000L
                                } else {
                                    0L
                                }
                                viewModel.setFeatureEntitlementWithExpiry(
                                    business = biz,
                                    featureKey = fk.key,
                                    enabled = enable,
                                    expiresAtEpochMs = expMs,
                                    note = featureNote.ifBlank { "Owner dashboard toggle" }
                                )
                            },
                            modifier = Modifier.testTag("owner_feature_switch_${fk.key}")
                        )
                    }
                }
            }
        }

        // Wholesaler Governance & Manual Monthly Fee Ledger
        if (biz.businessType == BusinessType.WHOLESALER) {
            Card(
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Payments, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Wholesaler Approval & Monthly Fee Ledger", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    val nowMs = System.currentTimeMillis()
                    val feeExpired = biz.subscriptionStatus == SubscriptionStatus.EXPIRED ||
                        (biz.subscriptionStatus == SubscriptionStatus.ACTIVE &&
                            biz.subscriptionExpiresAtEpochMs in 1L..nowMs)
                    val assessedFee = MoneyUtils.formatPkr(state.platformSettings.monthlySubscriptionFeePaisa)
                    val latestReceipt = paymentsForBiz.maxByOrNull { it.confirmedAtEpochMs }
                    val paymentVerificationStatus = when {
                        latestReceipt != null && !feeExpired && biz.subscriptionStatus == SubscriptionStatus.ACTIVE ->
                            "VERIFIED (${latestReceipt.paymentRef.ifBlank { latestReceipt.paymentId }})"
                        latestReceipt != null && feeExpired ->
                            "LAST RECEIPT EXPIRED (${latestReceipt.paymentRef.ifBlank { latestReceipt.paymentId }})"
                        biz.subscriptionStatus == SubscriptionStatus.ACTIVE && !feeExpired ->
                            "ACTIVE (Manual Owner Override)"
                        else -> "UNPAID / PENDING RECEIPT"
                    }
                    val quoteEligibility = FeatureAccessPolicy.evaluate(
                        business = biz,
                        entitlement = bundle.entitlements[FeatureKey.WHOLESALER_QUOTES.key],
                        settings = state.platformSettings,
                        featureKey = FeatureKey.WHOLESALER_QUOTES.key,
                        nowMs = nowMs,
                        isOwnerAdmin = false
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_wholesaler_six_status_summary")
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("1. Registration: ${biz.status.name}", style = MaterialTheme.typography.bodySmall)
                            Text("2. Identity Verification: ${biz.verificationStatus.name}", style = MaterialTheme.typography.bodySmall)
                            Text("3. Fee Assessment: $assessedFee / month", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "4. Fee Payment: ${if (feeExpired) "EXPIRED" else biz.subscriptionStatus.name}" +
                                    if (biz.subscriptionExpiresAtEpochMs > 0L) {
                                        " (Until ${dateFormatter.format(Date(biz.subscriptionExpiresAtEpochMs))})"
                                    } else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (feeExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                            )
                            Text("5. Payment Verification: $paymentVerificationStatus", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "6. Feature Eligibility (Quotes): ${if (quoteEligibility.allowed) "UNLOCKED" else "LOCKED (${quoteEligibility.reasonCode})"}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        if (biz.status != BusinessStatus.APPROVED) {
                            OutlinedButton(
                                onClick = {
                                    pendingStatusAction = Triple(
                                        "Approve Wholesaler",
                                        BusinessStatus.APPROVED,
                                        "Wholesaler approved in Profile Inspector"
                                    )
                                },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("owner_wholesaler_approve_button")
                            ) { Text("Approve Wholesaler") }
                        }
                        Button(
                            onClick = { showFeeDialog = true },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("owner_wholesaler_record_fee_button")
                        ) { Text("Record Fee Receipt") }
                    }
                    if (paymentsForBiz.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Recorded Fee Payments (${paymentsForBiz.size})", style = MaterialTheme.typography.labelLarge)
                        paymentsForBiz.take(5).forEach { pay ->
                            Text(
                                "• ${MoneyUtils.formatPkr(pay.amountPaisa)} (${pay.paymentMethod}, ${pay.periodDays}d) • Ref: ${pay.paymentRef.ifBlank { pay.paymentId }}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    if (approvalsForBiz.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Approval History (${approvalsForBiz.size})", style = MaterialTheme.typography.labelLarge)
                        approvalsForBiz.take(4).forEach { rec ->
                            Text(
                                "• ${rec.decision} by ${rec.decidedByEmail.ifBlank { rec.decidedByUid }}: ${rec.reason}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        // Suspend / Restore Account + Direct Owner Message
        Card(
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Account Suspension / Restoration", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = statusReason,
                    onValueChange = { statusReason = it },
                    label = { Text("Mandatory Audit Reason *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner_account_status_reason_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (biz.status != BusinessStatus.SUSPENDED) {
                        OutlinedButton(
                            onClick = {
                                val r = statusReason.trim()
                                if (r.isNotBlank()) {
                                    pendingStatusAction = Triple("Suspend Account", BusinessStatus.SUSPENDED, r)
                                }
                            },
                            enabled = !isBusy && statusReason.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("owner_suspend_button")
                        ) { Text("Suspend Account") }
                    } else {
                        val restoreTarget = if (biz.businessType == BusinessType.WHOLESALER) BusinessStatus.APPROVED else BusinessStatus.ACTIVE
                        Button(
                            onClick = {
                                val r = statusReason.trim()
                                if (r.isNotBlank()) {
                                    pendingStatusAction = Triple("Restore Account", restoreTarget, r)
                                }
                            },
                            enabled = !isBusy && statusReason.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("owner_activate_button")
                        ) { Text("Restore Account") }
                    }
                }

                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Email, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Send Direct Owner Inbox Message", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(
                    value = directMsgTitle,
                    onValueChange = { directMsgTitle = it },
                    label = { Text("Message Title *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = directMsgBody,
                    onValueChange = { directMsgBody = it },
                    label = { Text("Message Body *") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        viewModel.sendOwnerMessage(
                            recipientUid = biz.ownerUid,
                            recipientScope = "DIRECT",
                            title = directMsgTitle.trim(),
                            messageText = directMsgBody.trim(),
                            expiresAfterDays = 3
                        ) {
                            directMsgTitle = ""
                            directMsgBody = ""
                        }
                    },
                    enabled = !isBusy && directMsgTitle.isNotBlank() && directMsgBody.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("owner_direct_message_send_button")
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Send Persistent Message to ${biz.profileId.ifBlank { biz.name }}")
                }
            }
        }
    }

    if (showFeeDialog) {
        var amountStr by remember { mutableStateOf((state.platformSettings.monthlySubscriptionFeePaisa / 100L).toString()) }
        var paymentMethod by remember { mutableStateOf("CASH") }
        var paymentRef by remember { mutableStateOf("") }
        var periodDays by remember { mutableIntStateOf(30) }
        var feeNote by remember { mutableStateOf("Monthly wholesaler fee verified by Owner") }

        AlertDialog(
            onDismissRequest = { showFeeDialog = false },
            title = { Text("Record Wholesaler Fee Receipt") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${biz.name} (${biz.profileId.ifBlank { biz.id }})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        label = { Text("Amount (PKR) *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("fee_amount_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CASH", "JAZZCASH", "BANK").forEach { m ->
                            FilterChip(
                                selected = paymentMethod == m,
                                onClick = { paymentMethod = m },
                                label = { Text(m) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = paymentRef,
                        onValueChange = { paymentRef = it },
                        label = { Text("Receipt / Reference ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("fee_ref_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(30, 90, 365).forEach { d ->
                            FilterChip(
                                selected = periodDays == d,
                                onClick = { periodDays = d },
                                label = { Text("${d}d") },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = feeNote,
                        onValueChange = { feeNote = it },
                        label = { Text("Receipt Note") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("fee_note_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val paisa = MoneyUtils.rupeesToPaisa(amountStr) ?: 0L
                        if (paisa > 0L) {
                            viewModel.recordWholesalerFeePayment(
                                business = biz,
                                amountPaisa = paisa,
                                paymentMethod = paymentMethod,
                                paymentRef = paymentRef.trim(),
                                periodDays = periodDays,
                                note = feeNote.trim()
                            )
                            showFeeDialog = false
                        }
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("fee_confirm_button")
                ) { Text("Record Receipt") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showFeeDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Cancel") }
            }
        )
    }

    pendingStatusAction?.let { (actionTitle, targetStatus, reasonText) ->
        AlertDialog(
            onDismissRequest = { pendingStatusAction = null },
            title = { Text("Confirm: $actionTitle") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Business: ${biz.name} (${biz.profileId.ifBlank { biz.id }})", fontWeight = FontWeight.SemiBold)
                    Text("New Account Status: ${targetStatus.name}")
                    Text("Audit Reason: $reasonText", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateBusinessStatus(biz, targetStatus, reasonText)
                        if (targetStatus == BusinessStatus.SUSPENDED || targetStatus == BusinessStatus.APPROVED || targetStatus == BusinessStatus.ACTIVE) {
                            statusReason = ""
                        }
                        pendingStatusAction = null
                    },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("owner_sensitive_confirm_button")
                ) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingStatusAction = null },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("owner_sensitive_cancel_button")
                ) { Text("Cancel") }
            }
        )
    }

    pendingVerificationAction?.let { (decision, reasonText, unlockFeatures) ->
        AlertDialog(
            onDismissRequest = { pendingVerificationAction = null },
            title = { Text("Confirm Verification: ${decision.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Profile: ${biz.name} (${biz.profileId.ifBlank { biz.id }})", fontWeight = FontWeight.SemiBold)
                    Text("Unlock All Features: ${if (unlockFeatures) "Yes" else "No"}")
                    Text("Audit Note: $reasonText", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.reviewVerification(
                            business = biz,
                            decision = decision,
                            reason = reasonText,
                            unlockAllFeatures = unlockFeatures,
                            applicationId = latestApp?.applicationId.orEmpty()
                        )
                        pendingVerificationAction = null
                    },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("owner_verify_confirm_button")
                ) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingVerificationAction = null },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Cancel") }
            }
        )
    }
}
