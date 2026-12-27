package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import com.example.data.Appointment
import com.example.data.Conversation
import com.example.data.ConversationUserState
import com.example.data.MessageAttachment
import com.example.data.MessageRecipient
import com.example.data.MessageRecord
import com.example.data.MessageType
import com.example.data.PendingAttachment
import com.example.data.UserDirectoryEntry
import com.example.data.UserProfile
import com.example.data.formatTimestamp
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusCompleted
import com.example.ui.theme.StatusInProgress

enum class MessagesTab(val label: String) {
    INBOX("Inbox"),
    SENT("Sent Messages"),
    NEW("New Message"),
    GROUP("Group Messages"),
    ANNOUNCEMENTS("Announcements")
}

private data class DisplayInboxItem(
    val rec: MessageRecipient,
    val isClearedPlaceholder: Boolean = false
)

private data class DisplaySentItem(
    val msg: MessageRecord,
    val isClearedPlaceholder: Boolean = false
)

@Composable
fun MessagesScreen(
    currentUser: UserProfile,
    directory: List<UserDirectoryEntry>,
    appointments: List<Appointment>,
    inboxRecipients: List<MessageRecipient>,
    sentRecipients: List<MessageRecipient>,
    myMessages: List<MessageRecord>,
    myConversations: List<Conversation>,
    attachments: List<MessageAttachment>,
    deletedForMeIds: Set<String> = emptySet(),
    conversationStates: Map<String, ConversationUserState> = emptyMap(),
    selectedConversationId: String?,
    isBusy: Boolean,
    initialTab: MessagesTab = MessagesTab.INBOX,
    onSelectConversation: (String?) -> Unit,
    onSendMessage: (
        recipientUids: List<String>,
        targetAppointmentIds: List<String>,
        subject: String,
        body: String,
        type: MessageType,
        attachments: List<PendingAttachment>,
        existingConversation: Conversation?,
        replyToMessageId: String
    ) -> Unit,
    onMarkMessageRead: (String) -> Unit,
    onDeleteMessageForMe: (String) -> Unit = {},
    onDeleteMessageForEveryone: (MessageRecord) -> Unit = {},
    onDeleteConversationForMe: (String) -> Unit = {},
    onClearConversationForMe: (String) -> Unit = {},
    onLeaveGroup: (Conversation) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var pendingDeleteConvId by remember { mutableStateOf<String?>(null) }
    var pendingClearConvId by remember { mutableStateOf<String?>(null) }
    var pendingLeaveConv by remember { mutableStateOf<Conversation?>(null) }

    val conversationsMap = remember(myConversations) { myConversations.associateBy { it.docId } }

    // Distinguish hidden (deleted from list) vs cleared (kept in list with "Conversation cleared" preview)
    val visibleInbox = remember(inboxRecipients, deletedForMeIds, conversationStates) {
        val out = mutableListOf<DisplayInboxItem>()
        val clearedPlaceholdersAdded = mutableSetOf<String>()
        val grouped = inboxRecipients.groupBy { it.conversationId }
        inboxRecipients.forEach { rec ->
            val state = conversationStates[rec.conversationId]
            val clearedMs = state?.clearedBeforeAt?.toDate()?.time
            val msgTs = rec.createdAt?.toDate()?.time ?: 0L
            val afterClear = clearedMs == null || msgTs > clearedMs

            if (state != null && state.hiddenFlag) {
                // Deleted conversation: hide messages at or before deletion timestamp
                if (rec.messageId !in deletedForMeIds && afterClear) {
                    out.add(DisplayInboxItem(rec))
                }
            } else if (state != null && !state.hiddenFlag && clearedMs != null) {
                // Cleared conversation: show newer messages, or ONE placeholder keeping conversation visible
                if (rec.messageId !in deletedForMeIds && afterClear) {
                    out.add(DisplayInboxItem(rec))
                } else {
                    val hasNewer = grouped[rec.conversationId].orEmpty().any { cand ->
                        val cTs = cand.createdAt?.toDate()?.time ?: 0L
                        cand.messageId !in deletedForMeIds && cTs > clearedMs
                    }
                    if (!hasNewer && clearedPlaceholdersAdded.add(rec.conversationId)) {
                        out.add(DisplayInboxItem(rec.copy(readFlag = true), isClearedPlaceholder = true))
                    }
                }
            } else {
                if (rec.messageId !in deletedForMeIds) {
                    out.add(DisplayInboxItem(rec))
                }
            }
        }
        out
    }
    val unreadCount = visibleInbox.count { !it.isClearedPlaceholder && !it.rec.readFlag }

    // If a conversation is selected, render full thread screen
    if (!selectedConversationId.isNullOrBlank()) {
        val conv = conversationsMap[selectedConversationId]
        val convState = conversationStates[selectedConversationId]
        val clearedBefore = convState?.clearedBeforeAt?.toDate()?.time
        val wasCleared = convState != null && clearedBefore != null
        val threadMessages = remember(myMessages, selectedConversationId, deletedForMeIds, clearedBefore) {
            myMessages.filter { msg ->
                val msgTs = msg.createdAt?.toDate()?.time ?: 0L
                msg.conversationId == selectedConversationId &&
                    msg.docId !in deletedForMeIds &&
                    (clearedBefore == null || msgTs > clearedBefore)
            }
        }
        val threadAttachments = remember(attachments, selectedConversationId) {
            attachments.filter { it.conversationId == selectedConversationId && !it.revoked }
        }
        val threadReadReceipts = remember(sentRecipients, selectedConversationId) {
            sentRecipients.filter { it.conversationId == selectedConversationId }
        }
        ConversationThreadScreen(
            currentUser = currentUser,
            conversation = conv,
            messages = threadMessages,
            wasCleared = wasCleared,
            attachments = threadAttachments,
            sentReceipts = threadReadReceipts,
            directory = directory,
            isBusy = isBusy,
            onBack = { onSelectConversation(null) },
            onReply = { replyBody, replyToId ->
                val lastMsg = threadMessages.lastOrNull()
                val recipientIds = when {
                    conv != null -> conv.participantUids.filter { it != currentUser.userId }
                    lastMsg != null -> (listOf(lastMsg.senderUid) + lastMsg.recipientUids).filter { it != currentUser.userId }.distinct()
                    else -> emptyList()
                }
                val replyType = if (conv?.typeEnum == MessageType.GROUP) MessageType.GROUP else MessageType.DIRECT
                val subject = conv?.subject ?: lastMsg?.subject ?: "Reply"
                if (recipientIds.isNotEmpty()) {
                    onSendMessage(
                        recipientIds,
                        conv?.appointmentIds ?: emptyList(),
                        subject,
                        replyBody,
                        replyType,
                        emptyList(),
                        conv,
                        replyToId.ifBlank { lastMsg?.docId ?: "" }
                    )
                }
            },
            onDeleteMessageForMe = onDeleteMessageForMe,
            onDeleteMessageForEveryone = onDeleteMessageForEveryone,
            onClearConversationForMe = { onClearConversationForMe(selectedConversationId) },
            onDeleteConversationForMe = { onDeleteConversationForMe(selectedConversationId) },
            onLeaveGroup = { conv?.let(onLeaveGroup) }
        )
        return
    }

    val availableTabs = remember(currentUser.isSuperAdmin) {
        if (currentUser.isSuperAdmin) {
            MessagesTab.entries
        } else {
            listOf(MessagesTab.INBOX, MessagesTab.SENT, MessagesTab.NEW, MessagesTab.ANNOUNCEMENTS)
        }
    }

    val directoryMap = remember(directory) { directory.associateBy { it.userId } }
    val sentByMessage = remember(myMessages, currentUser.userId, deletedForMeIds, conversationStates) {
        val mySent = myMessages
            .filter { it.senderUid == currentUser.userId }
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        val grouped = mySent.groupBy { it.conversationId }
        val clearedPlaceholdersAdded = mutableSetOf<String>()
        val out = mutableListOf<DisplaySentItem>()

        mySent.forEach { msg ->
            val state = conversationStates[msg.conversationId]
            val clearedMs = state?.clearedBeforeAt?.toDate()?.time
            val msgTs = msg.createdAt?.toDate()?.time ?: 0L
            val afterClear = clearedMs == null || msgTs > clearedMs

            if (state != null && state.hiddenFlag) {
                if (msg.docId !in deletedForMeIds && afterClear) {
                    out.add(DisplaySentItem(msg))
                }
            } else if (state != null && !state.hiddenFlag && clearedMs != null) {
                if (msg.docId !in deletedForMeIds && afterClear) {
                    out.add(DisplaySentItem(msg))
                } else {
                    val hasNewer = grouped[msg.conversationId].orEmpty().any { cand ->
                        val cTs = cand.createdAt?.toDate()?.time ?: 0L
                        cand.docId !in deletedForMeIds && cTs > clearedMs
                    }
                    if (!hasNewer && clearedPlaceholdersAdded.add(msg.conversationId)) {
                        out.add(DisplaySentItem(msg, isClearedPlaceholder = true))
                    }
                }
            } else {
                if (msg.docId !in deletedForMeIds) {
                    out.add(DisplaySentItem(msg))
                }
            }
        }
        out
    }
    val announcementInbox = remember(visibleInbox) {
        visibleInbox.filter { it.rec.typeEnum == MessageType.ANNOUNCEMENT }
    }
    val groupInbox = remember(visibleInbox) {
        visibleInbox.filter { it.rec.typeEnum == MessageType.GROUP }
    }

    if (pendingClearConvId != null) {
        AlertDialog(
            onDismissRequest = { pendingClearConvId = null },
            title = { Text("Clear Conversation for Me?") },
            text = { Text("This clears the visible message history from your view only while keeping this conversation in your list. Other participants remain unaffected.") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingClearConvId?.let(onClearConversationForMe)
                        pendingClearConvId = null
                    }
                ) { Text("Clear for Me") }
            },
            dismissButton = {
                TextButton(onClick = { pendingClearConvId = null }) { Text("Cancel") }
            }
        )
    }

    if (pendingDeleteConvId != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteConvId = null },
            title = { Text("Delete Conversation for Me?") },
            text = { Text("This removes the conversation and its messages from your view only. Other participants will continue seeing the original conversation.") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteConvId?.let(onDeleteConversationForMe)
                        pendingDeleteConvId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete for Me") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteConvId = null }) { Text("Cancel") }
            }
        )
    }

    pendingLeaveConv?.let { targetConv ->
        AlertDialog(
            onDismissRequest = { pendingLeaveConv = null },
            title = { Text("Leave Group Conversation?") },
            text = { Text("You will be removed from this group conversation and stop receiving new group messages here. Other members remain unaffected.") },
            confirmButton = {
                Button(
                    onClick = {
                        onLeaveGroup(targetConv)
                        pendingLeaveConv = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Leave Group") }
            },
            dismissButton = {
                TextButton(onClick = { pendingLeaveConv = null }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Internal Messages",
                subtitle = "$unreadCount unread · Private & role-protected communication"
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(availableTabs) { tab ->
                    val label = if (tab == MessagesTab.INBOX && unreadCount > 0) "Inbox ($unreadCount)" else tab.label
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = { Text(label) },
                        modifier = Modifier.testTag("messages_tab_${tab.name.lowercase()}")
                    )
                }
            }
        }

        when (activeTab) {
            MessagesTab.INBOX -> {
                if (visibleInbox.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = "Inbox is Empty",
                            message = "Direct messages, group briefings, and official announcements addressed to you appear here."
                        )
                    }
                } else {
                    items(visibleInbox, key = { "${it.isClearedPlaceholder}_${it.rec.docId.ifBlank { it.rec.messageId }}" }) { item ->
                        val rec = item.rec
                        val conv = conversationsMap[rec.conversationId]
                        val canLeaveGroup = conv?.typeEnum == MessageType.GROUP && currentUser.userId in conv.participantUids
                        InboxMessageCard(
                            rec = rec,
                            isClearedPlaceholder = item.isClearedPlaceholder,
                            onOpen = {
                                if (!item.isClearedPlaceholder) onMarkMessageRead(rec.messageId)
                                onSelectConversation(rec.conversationId)
                            },
                            onMarkRead = { onMarkMessageRead(rec.messageId) },
                            onClearConvForMe = { pendingClearConvId = rec.conversationId },
                            onDeleteConvForMe = { pendingDeleteConvId = rec.conversationId },
                            onLeaveGroup = if (canLeaveGroup && conv != null) ({ pendingLeaveConv = conv }) else null
                        )
                    }
                }
            }

            MessagesTab.SENT -> {
                if (sentByMessage.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = "No Sent Messages",
                            message = "Messages you send to officers, appointments, or all active users appear here with delivery and read status."
                        )
                    }
                } else {
                    items(sentByMessage, key = { "${it.isClearedPlaceholder}_${it.msg.docId.ifBlank { it.msg.hashCode().toString() }}" }) { item ->
                        val msg = item.msg
                        val receipts = sentRecipients.filter { it.messageId == msg.docId }
                        val readCount = receipts.count { it.readFlag }
                        val conv = conversationsMap[msg.conversationId]
                        val canLeaveGroup = conv?.typeEnum == MessageType.GROUP && currentUser.userId in conv.participantUids
                        SentMessageCard(
                            msg = msg,
                            isClearedPlaceholder = item.isClearedPlaceholder,
                            totalRecipients = msg.recipientUids.size,
                            readCount = readCount,
                            directoryMap = directoryMap,
                            onOpen = { onSelectConversation(msg.conversationId) },
                            onClearConvForMe = { pendingClearConvId = msg.conversationId },
                            onDeleteConvForMe = { pendingDeleteConvId = msg.conversationId },
                            onLeaveGroup = if (canLeaveGroup && conv != null) ({ pendingLeaveConv = conv }) else null
                        )
                    }
                }
            }

            MessagesTab.NEW -> {
                item {
                    MessageComposerCard(
                        currentUser = currentUser,
                        directory = directory,
                        appointments = appointments,
                        mode = MessageType.DIRECT,
                        isBusy = isBusy,
                        onSend = { recUids, apptIds, subj, body, type, atts ->
                            onSendMessage(recUids, apptIds, subj, body, type, atts, null, "")
                            activeTab = MessagesTab.SENT
                        }
                    )
                }
            }

            MessagesTab.GROUP -> {
                if (currentUser.isSuperAdmin) {
                    item {
                        MessageComposerCard(
                            currentUser = currentUser,
                            directory = directory,
                            appointments = appointments,
                            mode = MessageType.GROUP,
                            isBusy = isBusy,
                            onSend = { recUids, apptIds, subj, body, type, atts ->
                                onSendMessage(recUids, apptIds, subj, body, type, atts, null, "")
                                activeTab = MessagesTab.SENT
                            }
                        )
                    }
                }
                if (groupInbox.isNotEmpty()) {
                    item {
                        Text("Received Group Messages", style = MaterialTheme.typography.titleSmall)
                    }
                    items(groupInbox, key = { "grp_${it.isClearedPlaceholder}_${it.rec.docId}" }) { item ->
                        val rec = item.rec
                        val conv = conversationsMap[rec.conversationId]
                        val canLeaveGroup = conv?.typeEnum == MessageType.GROUP && currentUser.userId in conv.participantUids
                        InboxMessageCard(
                            rec = rec,
                            isClearedPlaceholder = item.isClearedPlaceholder,
                            onOpen = {
                                if (!item.isClearedPlaceholder) onMarkMessageRead(rec.messageId)
                                onSelectConversation(rec.conversationId)
                            },
                            onMarkRead = { onMarkMessageRead(rec.messageId) },
                            onClearConvForMe = { pendingClearConvId = rec.conversationId },
                            onDeleteConvForMe = { pendingDeleteConvId = rec.conversationId },
                            onLeaveGroup = if (canLeaveGroup && conv != null) ({ pendingLeaveConv = conv }) else null
                        )
                    }
                }
            }

            MessagesTab.ANNOUNCEMENTS -> {
                if (currentUser.isSuperAdmin) {
                    item {
                        MessageComposerCard(
                            currentUser = currentUser,
                            directory = directory,
                            appointments = appointments,
                            mode = MessageType.ANNOUNCEMENT,
                            isBusy = isBusy,
                            onSend = { recUids, apptIds, subj, body, type, atts ->
                                onSendMessage(recUids, apptIds, subj, body, type, atts, null, "")
                                activeTab = MessagesTab.SENT
                            }
                        )
                    }
                }
                if (announcementInbox.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = "No Announcements Yet",
                            message = "Official DGGO/PSO announcements sent to all active users will appear here."
                        )
                    }
                } else {
                    items(announcementInbox, key = { "ann_${it.isClearedPlaceholder}_${it.rec.docId}" }) { item ->
                        val rec = item.rec
                        InboxMessageCard(
                            rec = rec,
                            isClearedPlaceholder = item.isClearedPlaceholder,
                            onOpen = {
                                if (!item.isClearedPlaceholder) onMarkMessageRead(rec.messageId)
                                onSelectConversation(rec.conversationId)
                            },
                            onMarkRead = { onMarkMessageRead(rec.messageId) },
                            onClearConvForMe = { pendingClearConvId = rec.conversationId },
                            onDeleteConvForMe = { pendingDeleteConvId = rec.conversationId }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InboxMessageCard(
    rec: MessageRecipient,
    isClearedPlaceholder: Boolean = false,
    onOpen: () -> Unit,
    onMarkRead: () -> Unit,
    onClearConvForMe: (() -> Unit)? = null,
    onDeleteConvForMe: (() -> Unit)? = null,
    onLeaveGroup: (() -> Unit)? = null
) {
    val isUnread = !isClearedPlaceholder && !rec.readFlag
    val badgeColor = when (rec.typeEnum) {
        MessageType.ANNOUNCEMENT -> GoldPrimary
        MessageType.GROUP -> StatusInProgress
        MessageType.DIRECT -> MaterialTheme.colorScheme.primary
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (isUnread) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isUnread) 1.5.dp else 1.dp,
            color = if (isUnread) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .testTag("inbox_msg_${rec.messageId}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    if (isUnread) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                    when (rec.typeEnum) {
                        MessageType.ANNOUNCEMENT -> Icon(Icons.Rounded.Campaign, contentDescription = "Announcement", tint = badgeColor, modifier = Modifier.size(16.dp))
                        MessageType.GROUP -> Icon(Icons.Rounded.Group, contentDescription = "Group", tint = badgeColor, modifier = Modifier.size(16.dp))
                        MessageType.DIRECT -> Unit
                    }
                    Text(
                        "${rec.senderName} (${rec.senderAppointment})",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    formatTimestamp(rec.createdAt),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                rec.subject,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (isUnread) FontWeight.Bold else FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                if (isClearedPlaceholder) "Conversation cleared" else rec.messagePreview,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontStyle = if (isClearedPlaceholder) FontStyle.Italic else FontStyle.Normal
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(color = badgeColor.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                    Text(
                        "${rec.typeEnum.label.uppercase()} · ${if (isClearedPlaceholder) "CLEARED" else if (isUnread) "UNREAD" else "READ"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isUnread) {
                        IconButton(onClick = onMarkRead) {
                            Icon(Icons.Rounded.MarkEmailRead, contentDescription = "Mark as read", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    if (onClearConvForMe != null || onDeleteConvForMe != null || onLeaveGroup != null) {
                        Box {
                            var menuOpen by remember { mutableStateOf(false) }
                            IconButton(
                                onClick = { menuOpen = true },
                                modifier = Modifier.testTag("inbox_conv_menu_${rec.conversationId}")
                            ) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Conversation options", modifier = Modifier.size(18.dp))
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                if (onClearConvForMe != null) {
                                    DropdownMenuItem(
                                        text = { Text("Clear Conversation for Me") },
                                        leadingIcon = { Icon(Icons.Rounded.ClearAll, contentDescription = null) },
                                        onClick = {
                                            menuOpen = false
                                            onClearConvForMe()
                                        }
                                    )
                                }
                                if (onDeleteConvForMe != null) {
                                    DropdownMenuItem(
                                        text = { Text("Delete Conversation for Me", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            menuOpen = false
                                            onDeleteConvForMe()
                                        }
                                    )
                                }
                                if (onLeaveGroup != null) {
                                    DropdownMenuItem(
                                        text = { Text("Leave Group", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            menuOpen = false
                                            onLeaveGroup()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SentMessageCard(
    msg: MessageRecord,
    isClearedPlaceholder: Boolean = false,
    totalRecipients: Int,
    readCount: Int,
    directoryMap: Map<String, UserDirectoryEntry>,
    onOpen: () -> Unit,
    onClearConvForMe: (() -> Unit)? = null,
    onDeleteConvForMe: (() -> Unit)? = null,
    onLeaveGroup: (() -> Unit)? = null
) {
    val recipientNames = remember(msg.recipientUids, directoryMap) {
        msg.recipientUids.take(3).mapNotNull { directoryMap[it]?.appointmentAbbr ?: directoryMap[it]?.fullName }
            .joinToString(", ")
            .let { base -> if (msg.recipientUids.size > 3) "$base +${msg.recipientUids.size - 3}" else base }
            .ifBlank { "${msg.recipientUids.size} recipient(s)" }
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .testTag("sent_msg_${msg.docId}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("To: $recipientNames", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(formatTimestamp(msg.createdAt), style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(msg.subject, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    isClearedPlaceholder -> "Conversation cleared"
                    msg.deletedForEveryone -> "This message was deleted."
                    else -> msg.body
                },
                style = MaterialTheme.typography.bodySmall.copy(
                    fontStyle = if (isClearedPlaceholder || msg.deletedForEveryone) FontStyle.Italic else FontStyle.Normal
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (readCount >= totalRecipients && totalRecipients > 0) Icons.Rounded.DoneAll else Icons.Rounded.CheckCircle,
                        contentDescription = "Delivery status",
                        tint = if (readCount > 0) StatusCompleted else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        if (isClearedPlaceholder) {
                            "${msg.typeEnum.label} · History cleared for you"
                        } else {
                            "${msg.typeEnum.label} · Delivered: $totalRecipients · Read: $readCount/$totalRecipients"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (onClearConvForMe != null || onDeleteConvForMe != null || onLeaveGroup != null) {
                    Box {
                        var menuOpen by remember { mutableStateOf(false) }
                        IconButton(
                            onClick = { menuOpen = true },
                            modifier = Modifier.testTag("sent_conv_menu_${msg.conversationId}")
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Conversation options", modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            if (onClearConvForMe != null) {
                                DropdownMenuItem(
                                    text = { Text("Clear Conversation for Me") },
                                    leadingIcon = { Icon(Icons.Rounded.ClearAll, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        onClearConvForMe()
                                    }
                                )
                            }
                            if (onDeleteConvForMe != null) {
                                DropdownMenuItem(
                                    text = { Text("Delete Conversation for Me", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        menuOpen = false
                                        onDeleteConvForMe()
                                    }
                                )
                            }
                            if (onLeaveGroup != null) {
                                DropdownMenuItem(
                                    text = { Text("Leave Group", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        menuOpen = false
                                        onLeaveGroup()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun ConversationThreadScreen(
    currentUser: UserProfile,
    conversation: Conversation?,
    messages: List<MessageRecord>,
    wasCleared: Boolean = false,
    attachments: List<MessageAttachment>,
    sentReceipts: List<MessageRecipient>,
    directory: List<UserDirectoryEntry>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onReply: (String, String) -> Unit,
    onDeleteMessageForMe: (String) -> Unit,
    onDeleteMessageForEveryone: (MessageRecord) -> Unit,
    onClearConversationForMe: () -> Unit,
    onDeleteConversationForMe: () -> Unit,
    onLeaveGroup: () -> Unit
) {
    BackHandler(onBack = onBack)
    val clipboard = LocalClipboardManager.current
    var replyText by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<MessageRecord?>(null) }
    var showConvMenu by remember { mutableStateOf(false) }
    var confirmClearConv by remember { mutableStateOf(false) }
    var confirmDeleteConv by remember { mutableStateOf(false) }
    var confirmLeaveGroup by remember { mutableStateOf(false) }
    var confirmDeleteForEveryone by remember { mutableStateOf<MessageRecord?>(null) }
    var confirmDeleteForMe by remember { mutableStateOf<MessageRecord?>(null) }

    val allowReply = conversation?.typeEnum != MessageType.ANNOUNCEMENT || currentUser.isSuperAdmin
    val isGroup = conversation?.typeEnum == MessageType.GROUP && currentUser.userId in conversation.participantUids

    if (confirmClearConv) {
        AlertDialog(
            onDismissRequest = { confirmClearConv = false },
            title = { Text("Clear Conversation for Me?") },
            text = { Text("This clears the visible message history from your view only while keeping this conversation in your list. Other participants keep seeing all messages.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClearConv = false
                        onClearConversationForMe()
                    }
                ) { Text("Clear for Me") }
            },
            dismissButton = { TextButton(onClick = { confirmClearConv = false }) { Text("Cancel") } }
        )
    }

    if (confirmDeleteConv) {
        AlertDialog(
            onDismissRequest = { confirmDeleteConv = false },
            title = { Text("Delete Conversation for Me?") },
            text = { Text("This removes the entire conversation from your view only. Other participants keep seeing all messages.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteConv = false
                        onDeleteConversationForMe()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete for Me") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteConv = false }) { Text("Cancel") } }
        )
    }

    if (confirmLeaveGroup) {
        AlertDialog(
            onDismissRequest = { confirmLeaveGroup = false },
            title = { Text("Leave Group Conversation?") },
            text = { Text("You will be removed from this group conversation and stop receiving new group messages here. Other members remain unaffected.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmLeaveGroup = false
                        onLeaveGroup()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Leave Group") }
            },
            dismissButton = { TextButton(onClick = { confirmLeaveGroup = false }) { Text("Cancel") } }
        )
    }

    confirmDeleteForMe?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDeleteForMe = null },
            title = { Text("Delete Message for Me?") },
            text = { Text("This message will be removed from your view only. Other participants will still see the original message.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteMessageForMe(target.docId)
                        confirmDeleteForMe = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete for Me") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteForMe = null }) { Text("Cancel") } }
        )
    }

    confirmDeleteForEveryone?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDeleteForEveryone = null },
            title = { Text("Delete Message for Everyone?") },
            text = { Text("This will replace your message with \"This message was deleted.\" for all participants and revoke its attachment references. This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteMessageForEveryone(target)
                        confirmDeleteForEveryone = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete for Everyone") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteForEveryone = null }) { Text("Cancel") } }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(conversation?.subject ?: "Conversation", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        conversation?.let {
                            Text(
                                "${it.typeEnum.label} · ${it.participantUids.size} participant(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("conv_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Messages")
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { showConvMenu = true }, modifier = Modifier.testTag("conv_more_options")) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Conversation options")
                        }
                        DropdownMenu(expanded = showConvMenu, onDismissRequest = { showConvMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Clear Conversation for Me") },
                                leadingIcon = { Icon(Icons.Rounded.ClearAll, contentDescription = null) },
                                onClick = {
                                    showConvMenu = false
                                    confirmClearConv = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete Conversation for Me", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    showConvMenu = false
                                    confirmDeleteConv = true
                                }
                            )
                            if (isGroup) {
                                DropdownMenuItem(
                                    text = { Text("Leave Group", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showConvMenu = false
                                        confirmLeaveGroup = true
                                    }
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = if (wasCleared) "Conversation Cleared" else "No Messages Visible",
                            message = if (wasCleared) {
                                "Previous messages were cleared from your view. New messages will appear here."
                            } else {
                                "Messages in this thread will appear here."
                            }
                        )
                    }
                }
                items(messages, key = { it.docId.ifBlank { it.hashCode().toString() } }) { msg ->
                    val isMine = msg.senderUid == currentUser.userId
                    val isDeleted = msg.deletedForEveryone
                    val msgAtts = if (isDeleted) emptyList() else attachments.filter { it.messageId == msg.docId }
                    val readCount = sentReceipts.count { it.messageId == msg.docId && it.readFlag }
                    var showMsgMenu by remember { mutableStateOf(false) }

                    Box {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = when {
                                isDeleted -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                isMine -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                else -> MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = { showMsgMenu = true }
                                )
                                .testTag("thread_msg_${msg.docId}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        if (isMine) "You (${msg.senderAppointment})" else "${msg.senderName} (${msg.senderAppointment})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        formatTimestamp(msg.createdAt),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    IconButton(
                                        onClick = { showMsgMenu = true },
                                        modifier = Modifier.testTag("msg_menu_btn_${msg.docId}")
                                    ) {
                                        Icon(Icons.Rounded.MoreVert, contentDescription = "Message options", modifier = Modifier.size(18.dp))
                                    }
                                }
                                if (isDeleted) {
                                    Text(
                                        "This message was deleted.",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Text(msg.body, style = MaterialTheme.typography.bodyMedium)
                                    if (msgAtts.isNotEmpty()) {
                                        HorizontalDivider()
                                        msgAtts.forEach { att ->
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Text("${att.fileName} (${(att.sizeBytes / 1024L).coerceAtLeast(1)} KB)", style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    } else if (msg.attachmentSummary.isNotBlank()) {
                                        Text("Attachments: ${msg.attachmentSummary}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (isMine) {
                                    Text(
                                        "Delivered: ${msg.recipientUids.size} · Read: $readCount/${msg.recipientUids.size}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // WhatsApp-style Message Options Menu (NO Delete for Everyone for non-senders!)
                        DropdownMenu(
                            expanded = showMsgMenu,
                            onDismissRequest = { showMsgMenu = false }
                        ) {
                            if (!isDeleted && allowReply) {
                                DropdownMenuItem(
                                    text = { Text("Reply") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = null) },
                                    onClick = {
                                        showMsgMenu = false
                                        replyingTo = msg
                                    }
                                )
                            }
                            if (!isDeleted) {
                                DropdownMenuItem(
                                    text = { Text("Copy") },
                                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                                    onClick = {
                                        showMsgMenu = false
                                        clipboard.setText(AnnotatedString(msg.body))
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Delete Message for Me") },
                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                                onClick = {
                                    showMsgMenu = false
                                    confirmDeleteForMe = msg
                                }
                            )
                            // STRICT SENDER-ONLY: NEVER shown to recipients, group admins, or DGGO/PSO on another user's message
                            if (isMine && !isDeleted) {
                                DropdownMenuItem(
                                    text = { Text("Delete Message for Everyone", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showMsgMenu = false
                                        confirmDeleteForEveryone = msg
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (allowReply) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        replyingTo?.let { quoted ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Replying to ${quoted.senderAppointment}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    Text(quoted.body, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { replyingTo = null }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Cancel reply", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = replyText,
                                onValueChange = { replyText = it },
                                placeholder = { Text("Write a reply...") },
                                modifier = Modifier.weight(1f).testTag("msg_reply_input"),
                                maxLines = 3
                            )
                            Button(
                                enabled = !isBusy && replyText.trim().isNotEmpty(),
                                onClick = {
                                    onReply(replyText, replyingTo?.docId.orEmpty())
                                    replyText = ""
                                    replyingTo = null
                                },
                                modifier = Modifier.height(48.dp).testTag("msg_reply_send_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send reply")
                            }
                        }
                    }
                }
            }
        }
    }
}
