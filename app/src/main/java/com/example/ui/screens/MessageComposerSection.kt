package com.example.ui.screens

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.Appointment
import com.example.data.MessageType
import com.example.data.PendingAttachment
import com.example.data.UserDirectoryEntry
import com.example.data.UserProfile
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.NavyDeepest
import com.example.ui.theme.StatusBlocked
import com.example.ui.theme.StatusPending

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MessageComposerCard(
    currentUser: UserProfile,
    directory: List<UserDirectoryEntry>,
    appointments: List<Appointment>,
    mode: MessageType,
    isBusy: Boolean,
    onSend: (
        recipientUids: List<String>,
        targetAppointmentIds: List<String>,
        subject: String,
        body: String,
        type: MessageType,
        attachments: List<PendingAttachment>
    ) -> Unit
) {
    val context = LocalContext.current
    val activeOthers = remember(directory, currentUser.userId) {
        directory.filter { it.active && it.userId != currentUser.userId }
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedUserIds by remember(mode) { mutableStateOf<Set<String>>(emptySet()) }
    var selectedApptIds by remember(mode) { mutableStateOf<Set<String>>(emptySet()) }
    var subject by remember(mode) { mutableStateOf("") }
    var body by remember(mode) { mutableStateOf("") }
    var attachments by remember(mode) { mutableStateOf<List<PendingAttachment>>(emptyList()) }
    var attachmentError by remember { mutableStateOf<String?>(null) }
    var showAnnouncementConfirm by remember { mutableStateOf(false) }

    val matchingUsers = remember(activeOthers, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) activeOthers.take(12)
        else activeOthers.filter {
            it.fullName.lowercase().contains(q) ||
                it.appointmentAbbr.lowercase().contains(q) ||
                it.email.lowercase().contains(q)
        }.take(20)
    }

    val resolvedApptRecipientIds = remember(activeOthers, selectedApptIds) {
        if (selectedApptIds.isEmpty()) emptySet()
        else activeOthers.filter { it.appointmentId in selectedApptIds }.map { it.userId }.toSet()
    }

    val finalRecipientIds = remember(mode, activeOthers, selectedUserIds, resolvedApptRecipientIds) {
        when (mode) {
            MessageType.ANNOUNCEMENT -> activeOthers.map { it.userId }
            MessageType.DIRECT -> selectedUserIds.toList().take(1)
            MessageType.GROUP -> (selectedUserIds + resolvedApptRecipientIds).toList()
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        var name = "attachment"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (cursor.moveToFirst()) {
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        if (size > 10_485_760L) {
            attachmentError = "File '$name' exceeds the 10 MB limit."
        } else {
            attachmentError = null
            attachments = (attachments + PendingAttachment(name, mime, size)).take(10)
        }
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (mode == MessageType.ANNOUNCEMENT) {
                    Icon(Icons.Rounded.Campaign, contentDescription = null, tint = GoldPrimary)
                }
                Text(
                    text = when (mode) {
                        MessageType.DIRECT -> "New Direct Message"
                        MessageType.GROUP -> "New Group / Appointment Message"
                        MessageType.ANNOUNCEMENT -> "SEND ANNOUNCEMENT TO ALL USERS"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (mode == MessageType.ANNOUNCEMENT) {
                Surface(
                    color = StatusPending.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, StatusPending.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "This official announcement will be delivered to ALL ${activeOthers.size} active approved user(s). Pending-approval and deactivated (INACTIVE) accounts are excluded automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            } else {
                if (mode == MessageType.GROUP) {
                    Text("Select Appointments (auto-adds active users)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        appointments.filter { it.active }.forEach { appt ->
                            val sel = appt.docId in selectedApptIds
                            val activeInAppt = activeOthers.count { it.appointmentId == appt.docId }
                            FilterChip(
                                selected = sel,
                                onClick = {
                                    selectedApptIds = if (sel) selectedApptIds - appt.docId else selectedApptIds + appt.docId
                                },
                                label = { Text("${appt.abbreviation} ($activeInAppt)") }
                            )
                        }
                    }
                    HorizontalDivider()
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search officer by name, appointment, or email...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("msg_recipient_search")
                )

                if (selectedUserIds.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        selectedUserIds.forEach { uid ->
                            val entry = activeOthers.firstOrNull { it.userId == uid }
                            InputChip(
                                selected = true,
                                onClick = { selectedUserIds = selectedUserIds - uid },
                                label = { Text(entry?.let { "${it.fullName} (${it.appointmentAbbr})" } ?: uid) },
                                trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Remove recipient", modifier = Modifier.size(16.dp)) }
                            )
                        }
                    }
                }

                if (matchingUsers.isEmpty()) {
                    Text(
                        "No active recipients match your search. Ask an admin to sync the messaging directory if newly approved officers are missing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        matchingUsers.forEach { entry ->
                            val sel = entry.userId in selectedUserIds
                            FilterChip(
                                selected = sel,
                                onClick = {
                                    selectedUserIds = when (mode) {
                                        MessageType.DIRECT -> if (sel) emptySet() else setOf(entry.userId)
                                        else -> if (sel) selectedUserIds - entry.userId else selectedUserIds + entry.userId
                                    }
                                },
                                label = { Text("${entry.appointmentAbbr} · ${entry.fullName}") }
                            )
                        }
                    }
                }

                Text(
                    "Selected recipients: ${finalRecipientIds.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it },
                label = { Text("Message Subject *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("msg_subject_input")
            )

            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text("Message Body *") },
                minLines = 4,
                modifier = Modifier.fillMaxWidth().testTag("msg_body_input")
            )

            // Optional Attachments
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { filePicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" Attach File (Optional · Max 10 MB)")
                }
                if (attachmentError != null) {
                    Text(attachmentError!!, style = MaterialTheme.typography.bodySmall, color = StatusBlocked)
                }
                if (attachments.isNotEmpty()) {
                    Text(
                        "Note: File metadata is saved securely. Binary file downloads require enabling Firebase Storage in Firebase Console.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    attachments.forEachIndexed { idx, att ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "${att.fileName} (${(att.sizeBytes / 1024L).coerceAtLeast(1)} KB)",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { attachments = attachments.toMutableList().also { it.removeAt(idx) } }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove attachment")
                            }
                        }
                    }
                }
            }

            val canSend = !isBusy && subject.trim().isNotEmpty() && body.trim().isNotEmpty() && finalRecipientIds.isNotEmpty()
            Button(
                enabled = canSend,
                onClick = {
                    if (mode == MessageType.ANNOUNCEMENT) {
                        showAnnouncementConfirm = true
                    } else {
                        onSend(finalRecipientIds, selectedApptIds.toList(), subject, body, mode, attachments)
                        subject = ""
                        body = ""
                        selectedUserIds = emptySet()
                        selectedApptIds = emptySet()
                        attachments = emptyList()
                    }
                },
                colors = if (mode == MessageType.ANNOUNCEMENT) {
                    ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = NavyDeepest)
                } else ButtonDefaults.buttonColors(),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("msg_send_button")
            ) {
                Icon(
                    if (mode == MessageType.ANNOUNCEMENT) Icons.Rounded.Campaign else Icons.AutoMirrored.Rounded.Send,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    when (mode) {
                        MessageType.ANNOUNCEMENT -> " Confirm & Send Announcement"
                        else -> " Send Message (${finalRecipientIds.size})"
                    }
                )
            }
        }
    }

    if (showAnnouncementConfirm) {
        AlertDialog(
            onDismissRequest = { showAnnouncementConfirm = false },
            title = { Text("Send Announcement to All Users?") },
            text = {
                Text(
                    "You are about to send \"$subject\" to ${activeOthers.size} active approved user(s). Pending and deactivated accounts are excluded. Sent messages cannot be modified or deleted.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = NavyDeepest),
                    onClick = {
                        onSend(finalRecipientIds, emptyList(), subject, body, MessageType.ANNOUNCEMENT, attachments)
                        subject = ""
                        body = ""
                        attachments = emptyList()
                        showAnnouncementConfirm = false
                    }
                ) { Text("Send to All (${activeOthers.size})") }
            },
            dismissButton = { TextButton(onClick = { showAnnouncementConfirm = false }) { Text("Cancel") } }
        )
    }
}
