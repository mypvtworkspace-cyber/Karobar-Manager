package com.example.ui.inbox

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.MessageReadStatus
import com.example.domain.model.NotificationEventItem
import com.example.domain.model.OwnerMessageItem
import com.example.ui.components.EmptyStateCard
import com.example.ui.navigation.AppRoute
import com.example.ui.theme.LocalKarobarColors
import com.example.ui.viewmodel.SessionUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesInboxScreen(
    session: SessionUiState,
    onMarkMessageRead: (String) -> Unit,
    onMarkNotificationRead: (String) -> Unit,
    onNavigateRoute: (AppRoute) -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val extended = LocalKarobarColors.current
    val fmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.US)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("messages_inbox_screen")
    ) {
        SecondaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Owner Inbox (${session.unreadMessagesCount} unread)") },
                modifier = Modifier.testTag("inbox_tab_messages")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Notifications (${session.unreadNotificationsCount})") },
                modifier = Modifier.testTag("inbox_tab_notifications")
            )
        }

        if (selectedTab == 0) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Unread Owner messages are safely retained forever across restarts and offline periods until you explicitly mark them as read.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                if (session.ownerMessages.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.MarkEmailRead,
                            title = "No Owner Inbox Messages",
                            description = "Official notices and direct owner communications will stay here until read."
                        )
                    }
                } else {
                    items(session.ownerMessages, key = { it.messageId }) { msg ->
                        OwnerMessageCard(
                            message = msg,
                            formattedTime = fmt.format(Date(msg.createdAtEpochMs.coerceAtLeast(1L))),
                            onMarkRead = { onMarkMessageRead(msg.messageId) }
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (session.notifications.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.NotificationsActive,
                            title = "No Notifications Yet",
                            description = "Sponsor updates, ad campaign approvals, support replies, and sync events appear here."
                        )
                    }
                } else {
                    items(session.notifications, key = { it.eventId }) { notif ->
                        NotificationEventCard(
                            event = notif,
                            formattedTime = fmt.format(Date(notif.createdAtEpochMs.coerceAtLeast(1L))),
                            unreadAccent = extended.info,
                            onClick = {
                                if (notif.isUnread) onMarkNotificationRead(notif.eventId)
                                when (notif.targetRoute) {
                                    "advertise_with_us" -> onNavigateRoute(AppRoute.AdvertiseWithUs)
                                    "contact_owner" -> onNavigateRoute(AppRoute.ContactOwner)
                                    "owner_control_center" -> onNavigateRoute(AppRoute.OwnerControlCenter)
                                    "discover_wholesalers" -> onNavigateRoute(AppRoute.DiscoverWholesalers)
                                    "best_wholesalers" -> onNavigateRoute(AppRoute.BestWholesalers)
                                    "messages_inbox" -> selectedTab = 0
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnerMessageCard(
    message: OwnerMessageItem,
    formattedTime: String,
    onMarkRead: () -> Unit
) {
    val isUnread = message.readStatus == MessageReadStatus.UNREAD
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("owner_msg_${message.messageId}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isUnread) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (isUnread) 1.5.dp else 1.dp,
            color = if (isUnread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = if (isUnread) Icons.Filled.MarkEmailUnread else Icons.Filled.MarkEmailRead,
                        contentDescription = if (isUnread) "Unread" else "Read",
                        tint = if (isUnread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(message.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Surface(
                    color = if (isUnread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = if (isUnread) "UNREAD" else "READ",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUnread) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Text(message.messageText, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "From: ${message.senderId} • Scope: ${message.recipientScope} • $formattedTime",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (isUnread) {
                Spacer(Modifier.height(2.dp))
                Button(
                    onClick = onMarkRead,
                    modifier = Modifier.testTag("mark_read_${message.messageId}")
                ) {
                    Icon(Icons.Filled.DoneAll, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Mark as Read")
                }
            }
        }
    }
}

@Composable
private fun NotificationEventCard(
    event: NotificationEventItem,
    formattedTime: String,
    unreadAccent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("notif_${event.eventId}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (event.isUnread) unreadAccent else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(event.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (event.isUnread) {
                    Surface(color = unreadAccent, shape = RoundedCornerShape(6.dp)) {
                        Text("NEW", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                }
            }
            Text(event.body, style = MaterialTheme.typography.bodySmall)
            Text("${event.category} • $formattedTime", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
