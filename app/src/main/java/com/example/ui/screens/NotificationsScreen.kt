package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AppNotification
import com.example.data.MessageNotification
import com.example.data.MessageType
import com.example.data.formatTimestamp
import com.example.notifications.DggoNotificationChannels
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.TaskIdBadge
import com.example.ui.theme.GoldPrimary

private sealed class UnifiedAlertItem(
    val key: String,
    val timestampMs: Long,
    val isUnread: Boolean
) {
    class TaskAlert(val data: AppNotification) : UnifiedAlertItem(
        key = "task_${data.docId}",
        timestampMs = data.createdAt?.toDate()?.time ?: 0L,
        isUnread = !data.readFlag
    )

    class MsgAlert(val data: MessageNotification) : UnifiedAlertItem(
        key = "msg_${data.docId}",
        timestampMs = data.createdAt?.toDate()?.time ?: 0L,
        isUnread = !data.readFlag
    )
}

@Composable
fun NotificationsScreen(
    notifications: List<AppNotification>,
    messageNotifications: List<MessageNotification>,
    onMarkRead: (String) -> Unit,
    onMarkMessageNotifRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onOpenTask: (String) -> Unit,
    onOpenOfficialInstructionTask: (String) -> Unit = onOpenTask,
    onOpenConversation: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val permGranted = DggoNotificationChannels.hasNotificationPermission(context)

    var filter by remember { mutableStateOf("ALL") }
    val combined = remember(notifications, messageNotifications) {
        (notifications.map { UnifiedAlertItem.TaskAlert(it) } +
            messageNotifications.map { UnifiedAlertItem.MsgAlert(it) })
            .sortedByDescending { it.timestampMs }
    }

    val filtered = remember(combined, filter) {
        when (filter) {
            "UNREAD" -> combined.filter { it.isUnread }
            "INSTRUCTIONS" -> combined.filter {
                it is UnifiedAlertItem.TaskAlert &&
                    (it.data.activityType.contains("OFFICIAL_INSTRUCTION") || it.data.eventType.contains("OFFICIAL_INSTRUCTION"))
            }
            "MESSAGES" -> combined.filterIsInstance<UnifiedAlertItem.MsgAlert>()
            "PROGRESS" -> combined.filter {
                it is UnifiedAlertItem.TaskAlert &&
                    (it.data.activityType.contains("PROGRESS") || it.data.activityType.contains("REPORTED") || it.data.activityType.contains("FEEDBACK"))
            }
            "DEADLINES" -> combined.filter {
                it is UnifiedAlertItem.TaskAlert &&
                    (it.data.activityType.contains("DEADLINE") || it.data.activityType.contains("OVERDUE") || it.data.activityType.contains("EXTENSION"))
            }
            "COMPLETION" -> combined.filter {
                it is UnifiedAlertItem.TaskAlert &&
                    (it.data.activityType.contains("COMPLETION") || it.data.activityType.contains("REOPEN"))
            }
            else -> combined
        }
    }
    val unreadCount = combined.count { it.isUnread }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Notifications",
                subtitle = "$unreadCount unread alert${if (unreadCount == 1) "" else "s"}",
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (unreadCount > 0) {
                            TextButton(onClick = onMarkAllRead) {
                                Text("Mark all read")
                            }
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("open_notif_settings_icon")
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Notification Settings")
                        }
                    }
                }
            )

            if (!permGranted) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenSettings() }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.NotificationsOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Phone notifications are disabled",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                "Tap to enable Android notification permission in Notification Settings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "ALL" to "All",
                    "UNREAD" to "Unread",
                    "INSTRUCTIONS" to "Instructions",
                    "MESSAGES" to "Messages",
                    "PROGRESS" to "Progress",
                    "DEADLINES" to "Deadlines",
                    "COMPLETION" to "Completion"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = filter == key,
                        onClick = { filter = key },
                        label = { Text(label) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No Notifications",
                    message = "Task assignments, progress updates, deadlines, extensions, direct messages, and announcements appear here."
                )
            }
        } else {
            items(filtered, key = { it.key }) { item ->
                when (item) {
                    is UnifiedAlertItem.TaskAlert -> {
                        val n = item.data
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (!n.readFlag && n.docId.isNotBlank()) onMarkRead(n.docId)
                                    val isInstruction = n.activityType.contains("OFFICIAL_INSTRUCTION") || n.eventType.contains("OFFICIAL_INSTRUCTION")
                                    if (n.relatedMessageId.isNotBlank()) {
                                        onOpenConversation(n.relatedMessageId)
                                    } else if (n.taskId.isNotBlank()) {
                                        if (isInstruction) onOpenOfficialInstructionTask(n.taskId)
                                        else onOpenTask(n.taskId)
                                    }
                                },
                            shape = MaterialTheme.shapes.medium,
                            color = if (!n.readFlag) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, if (!n.readFlag) GoldPrimary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                if (!n.readFlag) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 6.dp)
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(GoldPrimary)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (n.taskId.isNotBlank()) {
                                            TaskIdBadge(n.taskId)
                                        } else {
                                            Text(
                                                (n.eventType.ifBlank { n.activityType }).replace('_', ' '),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Text(
                                            formatTimestamp(n.createdAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (n.title.isNotBlank()) {
                                        Text(n.title, style = MaterialTheme.typography.labelLarge)
                                    }
                                    Text(n.body.ifBlank { n.summary }, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "By ${n.actorName} (${n.actorAppointment})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    is UnifiedAlertItem.MsgAlert -> {
                        val m = item.data
                        val badgeLabel = when (m.typeEnum) {
                            MessageType.ANNOUNCEMENT -> "ANNOUNCEMENT"
                            MessageType.GROUP -> "GROUP MESSAGE"
                            MessageType.DIRECT -> "DIRECT MESSAGE"
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (!m.readFlag && m.docId.isNotBlank()) onMarkMessageNotifRead(m.docId)
                                    if (m.conversationId.isNotBlank()) onOpenConversation(m.conversationId)
                                },
                            shape = MaterialTheme.shapes.medium,
                            color = if (!m.readFlag) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, if (!m.readFlag) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                if (!m.readFlag) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 6.dp)
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(badgeLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        Text(formatTimestamp(m.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(m.subject, style = MaterialTheme.typography.labelLarge)
                                    Text("Tap to open message thread.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        "From ${m.senderName} (${m.senderAppointment})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
