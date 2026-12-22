package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.domain.model.AdCampaignItem
import com.example.domain.model.AdFormat
import com.example.domain.rules.AdDestinationValidator
import com.example.ui.navigation.AppRoute
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccentLight

@Composable
fun InboxBellButton(
    unreadCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.testTag("inbox_bell_button")
    ) {
        BadgedBox(
            badge = {
                if (unreadCount > 0) {
                    Badge { Text(if (unreadCount > 99) "99+" else "$unreadCount") }
                }
            }
        ) {
            Icon(
                imageVector = Icons.Filled.Notifications,
                contentDescription = "Inbox & Notifications ($unreadCount unread)"
            )
        }
    }
}

@Composable
fun AdCampaignCard(
    campaign: AdCampaignItem,
    onImpression: (String) -> Unit,
    onClick: (AdCampaignItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showVideoPreviewDialog by remember { mutableStateOf(false) }

    LaunchedEffect(campaign.campaignId) {
        onImpression(campaign.campaignId)
    }

    val performAdAction: () -> Unit = {
        onClick(campaign)
        val url = campaign.destinationUrl.trim()
        if (AdDestinationValidator.isValidDestinationUrl(url) && url.startsWith("https://", ignoreCase = true)) {
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }.onFailure {
                Toast.makeText(context, "Unable to open destination link on this device.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = performAdAction)
            .testTag("ad_card_${campaign.campaignId}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            when (campaign.format) {
                AdFormat.BANNER -> {
                    val imgUrl = campaign.mediaUrl.ifBlank { campaign.thumbnailUrl }
                    var bannerLoadFailed by remember(imgUrl) { mutableStateOf(false) }
                    if (imgUrl.isNotBlank() && !bannerLoadFailed) {
                        AsyncImage(
                            model = imgUrl,
                            contentDescription = campaign.headline,
                            contentScale = ContentScale.Crop,
                            onError = { bannerLoadFailed = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(84.dp)
                                .background(Brush.horizontalGradient(listOf(EmeraldPrimary, EmeraldContainer)))
                                .padding(14.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Campaign, contentDescription = null, tint = GoldAccentLight, modifier = Modifier.size(28.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = campaign.headline,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                AdFormat.VIDEO -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .background(Color(0xFF10241D))
                            .clickable {
                                if (campaign.mediaUrl.isNotBlank()) showVideoPreviewDialog = true
                                else performAdAction()
                            }
                    ) {
                        val thumb = campaign.thumbnailUrl.ifBlank { campaign.mediaUrl }
                        var thumbLoadFailed by remember(thumb) { mutableStateOf(false) }
                        if (thumb.isNotBlank() && !thumbLoadFailed) {
                            AsyncImage(
                                model = thumb,
                                contentDescription = campaign.headline,
                                contentScale = ContentScale.Crop,
                                onError = { thumbLoadFailed = true },
                                modifier = Modifier.fillMaxWidth().height(140.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(Color.Black.copy(alpha = 0.35f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Surface(shape = CircleShape, color = GoldAccentLight, modifier = Modifier.size(46.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.PlayCircle, contentDescription = "Video Ad", tint = Color(0xFF1E1400), modifier = Modifier.size(30.dp))
                                    }
                                }
                                if (campaign.mediaDurationSec > 0) {
                                    Spacer(Modifier.height(4.dp))
                                    Surface(color = Color.Black.copy(alpha = 0.65f), shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            text = "Video • ${campaign.mediaDurationSec}s",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                AdFormat.PROMO_CARD -> Unit
            }

            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SponsoredBadge()
                        Text(
                            text = campaign.format.name.replace('_', ' '),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (campaign.targetCity.isNotBlank() && !campaign.targetCity.equals("All", ignoreCase = true)) {
                        Text(
                            text = campaign.targetCity,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Text(
                    text = campaign.headline,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = campaign.businessName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                if (campaign.description.isNotBlank()) {
                    Text(
                        text = campaign.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = campaign.destinationUrl,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Button(
                        onClick = performAdAction,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.testTag("ad_cta_${campaign.campaignId}")
                    ) {
                        Text(campaign.ctaAction.label, style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }

    if (showVideoPreviewDialog && campaign.format == AdFormat.VIDEO) {
        var playbackError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showVideoPreviewDialog = false },
            title = { Text(campaign.headline) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (playbackError == null && campaign.mediaUrl.startsWith("https://", ignoreCase = true)) {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    val controller = MediaController(ctx)
                                    controller.setAnchorView(this)
                                    setMediaController(controller)
                                    setVideoURI(Uri.parse(campaign.mediaUrl))
                                    setOnPreparedListener { mp ->
                                        mp.isLooping = false
                                        start()
                                    }
                                    setOnErrorListener { _, what, extra ->
                                        playbackError = "Video playback unavailable (code $what/$extra). You can still open the sponsor offer below."
                                        true
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    } else {
                        Text(
                            text = playbackError ?: "Preview stream not available for this URL.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (campaign.description.isNotBlank()) {
                        Text(campaign.description, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showVideoPreviewDialog = false
                    performAdAction()
                }) {
                    Text(campaign.ctaAction.label)
                }
            },
            dismissButton = {
                TextButton(onClick = { showVideoPreviewDialog = false }) { Text("Close") }
            }
        )
    }
}

fun resolveInternalAdRoute(destinationUrl: String): AppRoute? {
    return when (destinationUrl.trim().lowercase()) {
        "karobar://discover_wholesalers" -> AppRoute.DiscoverWholesalers
        "karobar://best_wholesalers" -> AppRoute.BestWholesalers
        "karobar://advertise", "karobar://sponsor" -> AppRoute.AdvertiseWithUs
        "karobar://contact_owner" -> AppRoute.ContactOwner
        else -> null
    }
}
