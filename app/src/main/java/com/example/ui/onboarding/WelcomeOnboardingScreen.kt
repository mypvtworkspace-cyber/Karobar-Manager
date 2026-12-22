package com.example.ui.onboarding

import android.animation.ValueAnimator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.BusinessType
import com.example.domain.model.PlatformSettings
import com.example.ui.theme.LocalKarobarStrings

@Composable
fun WelcomeOnboardingScreen(
    isBusy: Boolean,
    errorMessage: String?,
    onCreateBusiness: (
        name: String,
        type: BusinessType,
        city: String,
        phone: String,
        category: String,
        catalogSummary: String,
        moqText: String,
        wantsSponsorOptIn: Boolean,
        sponsorHeadline: String
    ) -> Unit,
    onCancelIfExisting: (() -> Unit)? = null,
    platformSettings: PlatformSettings = PlatformSettings()
) {
    BackHandler(enabled = onCancelIfExisting != null) {
        onCancelIfExisting?.invoke()
    }
    val strings = LocalKarobarStrings.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    var selectedTypeName by rememberSaveable {
        mutableStateOf(
            if (platformSettings.retailerEnabled) BusinessType.RETAILER.name else BusinessType.WHOLESALER.name
        )
    }
    var name by rememberSaveable { mutableStateOf("") }
    var city by rememberSaveable { mutableStateOf("Lahore") }
    var phone by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("Kiryana & Grocery") }
    var catalogSummary by rememberSaveable { mutableStateOf("") }
    var moqText by rememberSaveable { mutableStateOf("10 Cartons MOQ") }
    var wantsSponsorOptIn by rememberSaveable { mutableStateOf(false) }
    var sponsorHeadline by rememberSaveable { mutableStateOf("") }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }

    val selectedType = BusinessType.fromRaw(selectedTypeName)
    val selectedRoleEnabled = when (selectedType) {
        BusinessType.RETAILER -> platformSettings.registrationEnabled && platformSettings.retailerEnabled
        BusinessType.WHOLESALER -> platformSettings.registrationEnabled && platformSettings.wholesalerSignupEnabled
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (step > 0 || onCancelIfExisting != null) {
                    IconButton(
                        onClick = {
                            if (step > 0) step-- else onCancelIfExisting?.invoke()
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Karobar Setup • Step ${step + 1} of 4",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = when (step) {
                            0 -> "Choose Your Business Role"
                            1 -> "Shop & Contact Details"
                            2 -> if (selectedType == BusinessType.WHOLESALER) "Wholesale Catalog & Optional Sponsor" else "Workspace & Optional Sponsor"
                            else -> "Review & Activate"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            LinearProgressIndicator(
                progress = { (step + 1) / 4f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
            )

            if (!platformSettings.registrationEnabled) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "New business registration is temporarily paused by Platform Owner configuration.",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            val animEnabled = remember {
                try {
                    ValueAnimator.areAnimatorsEnabled()
                } catch (_: Exception) {
                    true
                }
            }
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    if (animEnabled) {
                        fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                    } else {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    }
                },
                label = "onboarding_step_transition"
            ) { currentStep ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (currentStep) {
                0 -> {
                    RoleChoiceCard(
                        title = "Retailer / Shopkeeper",
                        subtitle = "POS billing, stock conversion, customer Udhaar Khata, purchases, P&L & discover verified wholesalers.",
                        badge = if (platformSettings.retailerEnabled) "Instant Activation" else "Disabled by Config",
                        icon = Icons.Filled.Store,
                        selected = selectedType == BusinessType.RETAILER,
                        enabled = platformSettings.retailerEnabled,
                        testTag = "role_retailer_card",
                        onClick = { if (platformSettings.retailerEnabled) selectedTypeName = BusinessType.RETAILER.name }
                    )
                    RoleChoiceCard(
                        title = "Wholesaler / Mandi Supplier",
                        subtitle = "Receive retailer bulk enquiries, publish quotes, track ratings & apply for featured placement.",
                        badge = if (platformSettings.wholesalerSignupEnabled) "Owner Approval Required" else "Paused by Config",
                        icon = Icons.Filled.LocalShipping,
                        selected = selectedType == BusinessType.WHOLESALER,
                        enabled = platformSettings.wholesalerSignupEnabled,
                        testTag = "role_wholesaler_card",
                        onClick = { if (platformSettings.wholesalerSignupEnabled) selectedTypeName = BusinessType.WHOLESALER.name }
                    )
                    if (selectedType == BusinessType.WHOLESALER) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = strings.wholesalerPendingUrdu,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }

                1 -> {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; localError = null },
                        label = { Text("Business / Shop Name *") },
                        placeholder = { Text("e.g. Al-Madina General Store") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("onboarding_name_input")
                    )
                    OutlinedTextField(
                        value = city,
                        onValueChange = { city = it; localError = null },
                        label = { Text("City / Mandi *") },
                        placeholder = { Text("e.g. Lahore, Karachi, Faisalabad") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("onboarding_city_input")
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Business Phone / WhatsApp") },
                        placeholder = { Text("03XX-XXXXXXX") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("onboarding_phone_input")
                    )
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it; localError = null },
                        label = { Text("Trade Category *") },
                        placeholder = { Text("e.g. Kiryana, Pharmacy, Electronics, Garments") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("onboarding_category_input")
                    )
                }

                2 -> {
                    if (selectedType == BusinessType.WHOLESALER) {
                        OutlinedTextField(
                            value = catalogSummary,
                            onValueChange = { catalogSummary = it },
                            label = { Text("Wholesale Catalog Summary") },
                            placeholder = { Text("Cooking Oil, Sugar, Flour, Basmati Rice bulk cartons...") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = moqText,
                            onValueChange = { moqText = it },
                            label = { Text("Minimum Order Quantity (MOQ)") },
                            placeholder = { Text("e.g. 10 Cartons or Rs. 25,000 min order") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Retailer Workspace Ready", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Your POS terminal, unit converter (Bori/Carton/KG/Piece), Customer Khata, Supplier Payables, and Cloud Backup will be enabled immediately.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (platformSettings.sponsorshipEnabled) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Filled.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text("Become a Sponsor (Optional)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text("Express sponsorship interest without blocking activation", style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                    Switch(
                                        checked = wantsSponsorOptIn,
                                        onCheckedChange = { wantsSponsorOptIn = it },
                                        modifier = Modifier.testTag("onboarding_sponsor_switch")
                                    )
                                }
                                if (wantsSponsorOptIn) {
                                    OutlinedTextField(
                                        value = sponsorHeadline,
                                        onValueChange = { sponsorHeadline = it },
                                        label = { Text("Sponsorship Campaign Headline (Optional)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }

                else -> {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Confirm Business Profile", style = MaterialTheme.typography.titleLarge)
                            SummaryRow("Role", selectedType.name)
                            SummaryRow("Permanent ID Format", if (selectedType == BusinessType.WHOLESALER) "KMW-XXXXX (Assigned on creation)" else "KMR-XXXXX (Assigned on creation)")
                            SummaryRow("Business Name", name.trim())
                            SummaryRow("City", city.trim())
                            SummaryRow("Category", category.trim())
                            if (phone.isNotBlank()) SummaryRow("Phone", phone.trim())
                            SummaryRow("Verification", "PENDING (View My Profile accessible immediately)")
                            if (selectedType == BusinessType.WHOLESALER) {
                                SummaryRow("Approval", "Pending Owner Review")
                            }
                            if (wantsSponsorOptIn) {
                                SummaryRow("Sponsor Program", "Interest Submitted")
                            }
                        }
                    }
                }
            }
                }
            }

            val errToShow = localError ?: errorMessage
            if (!errToShow.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errToShow,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (step > 0) {
                    OutlinedButton(
                        onClick = { step-- },
                        modifier = Modifier.weight(1f).height(52.dp)
                    ) {
                        Text("Previous")
                    }
                }
                Button(
                    onClick = {
                        when (step) {
                            1 -> {
                                if (name.isBlank() || city.isBlank() || category.isBlank()) {
                                    localError = "Please enter shop name, city, and category."
                                } else {
                                    localError = null
                                    step++
                                }
                            }
                            0 -> {
                                if (!selectedRoleEnabled) {
                                    localError = "Selected role registration is currently disabled by Platform Owner."
                                } else {
                                    localError = null
                                    step++
                                }
                            }
                            2 -> step++
                            else -> {
                                onCreateBusiness(
                                    name.trim(),
                                    selectedType,
                                    city.trim(),
                                    phone.trim(),
                                    category.trim(),
                                    catalogSummary.trim(),
                                    moqText.trim(),
                                    wantsSponsorOptIn,
                                    sponsorHeadline.trim().ifBlank { "${name.trim()} Sponsor Interest" }
                                )
                            }
                        }
                    },
                    enabled = !isBusy && (step < 3 || selectedRoleEnabled),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(52.dp)
                        .testTag("onboarding_next_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(if (step < 3) "Continue" else "Create Business")
                        if (step < 3) {
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoleChoiceCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp)
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}
