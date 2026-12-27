package com.example.ui.screens

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.OfficialInstructionBundle
import com.example.data.TaskItem
import com.example.data.TaskOfficialInstruction
import com.example.data.UserDirectoryEntry
import com.example.data.UserProfile
import com.example.data.formatTimestamp
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyDeepest
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.StatusCompleted
import com.example.ui.theme.StatusPending

@Composable
fun OfficialInstructionsSection(
    task: TaskItem,
    kraCode: String,
    assignedAppointmentLabels: List<String>,
    user: UserProfile,
    directoryEntries: List<UserDirectoryEntry>,
    bundles: List<OfficialInstructionBundle>,
    highlight: Boolean,
    isBusy: Boolean,
    onSendInstruction: (
        selectedRecipients: List<UserDirectoryEntry>,
        subject: String,
        body: String,
        attachmentSummary: String,
        onSent: () -> Unit
    ) -> Unit,
    onMarkRead: (TaskOfficialInstruction) -> Unit,
    onAcknowledge: (TaskOfficialInstruction) -> Unit,
    onSubmitResponse: (TaskOfficialInstruction, String, () -> Unit) -> Unit
) {
    // Equal DGGO & PSO authority: both Super Admins see Send Official Instruction; Directors/Staff Officers never do
    val canIssueInstructions = user.isDggoOrPsoCommand
    var showComposer by remember { mutableStateOf(false) }

    val eligibleRecipients = remember(directoryEntries, task.taskId, task.assignedAppointmentIds, task.supportingOfficerIds, user.userId) {
        directoryEntries.filter { entry ->
            entry.active &&
                entry.userId.isNotBlank() &&
                entry.userId != user.userId &&
                (entry.appointmentId in task.assignedAppointmentIds || entry.userId in task.supportingOfficerIds)
        }.distinctBy { it.userId }.sortedBy { it.appointmentAbbr }
    }

    // If non-DGGO non-recipient user has no instructions visible, still show minimal official banner
    val hasInstructions = bundles.isNotEmpty()

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (highlight) 2.dp else 1.5.dp,
            color = if (highlight) GoldPrimary else NavyPrimary.copy(alpha = 0.45f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dggo_official_instructions_section")
    ) {
        Column {
            // Authoritative Navy / Gold / White Header Banner
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NavyDeepest)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Gavel,
                            contentDescription = null,
                            tint = GoldPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "OFFICIAL TASK INSTRUCTIONS",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                    Surface(
                        color = GoldPrimary.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(99.dp)
                    ) {
                        Text(
                            text = task.taskId,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = GoldPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Text(
                    text = "Command directives linked specifically to this task. Separate from Progress Updates, Feedback, and Internal Messages.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFD0DCEB)
                )

                if (canIssueInstructions) {
                    Spacer(Modifier.height(2.dp))
                    Button(
                        enabled = !isBusy,
                        onClick = { showComposer = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldPrimary,
                            contentColor = NavyDeepest
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("send_official_instruction_button")
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "SEND OFFICIAL INSTRUCTION",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!hasInstructions) {
                    Text(
                        text = if (canIssueInstructions)
                            "No official instructions issued for ${task.taskId} yet. Use the button above to issue a directive to assigned active officers."
                        else
                            "No official instructions from DGGO or PSO have been issued to you for ${task.taskId}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    bundles.forEach { bundle ->
                        OfficialInstructionCard(
                            bundle = bundle,
                            user = user,
                            highlight = highlight,
                            isBusy = isBusy,
                            onMarkRead = onMarkRead,
                            onAcknowledge = onAcknowledge,
                            onSubmitResponse = onSubmitResponse
                        )
                    }
                }
            }
        }
    }

    if (showComposer && canIssueInstructions) {
        OfficialInstructionComposerDialog(
            task = task,
            kraCode = kraCode,
            assignedAppointmentLabels = assignedAppointmentLabels,
            eligibleRecipients = eligibleRecipients,
            isBusy = isBusy,
            onDismiss = { showComposer = false },
            onSend = { selected, subject, body, attachment ->
                onSendInstruction(selected, subject, body, attachment) {
                    showComposer = false
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OfficialInstructionCard(
    bundle: OfficialInstructionBundle,
    user: UserProfile,
    highlight: Boolean,
    isBusy: Boolean,
    onMarkRead: (TaskOfficialInstruction) -> Unit,
    onAcknowledge: (TaskOfficialInstruction) -> Unit,
    onSubmitResponse: (TaskOfficialInstruction, String, () -> Unit) -> Unit
) {
    val inst = bundle.instruction
    val isRecipient = user.userId in inst.recipientUserIds
    val myStatus = bundle.statusFor(user.userId)
    val isCommandAdmin = user.isDggoOrPsoCommand

    var responseText by remember { mutableStateOf("") }

    // Auto-mark as read for assigned recipients when viewed
    LaunchedEffect(inst.docId, isRecipient, myStatus?.readFlag) {
        if (isRecipient && myStatus != null && !myStatus.readFlag && inst.docId.isNotBlank()) {
            onMarkRead(inst)
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (highlight) 1.5.dp else 1.dp,
            color = if (myStatus?.acknowledgedFlag == false && isRecipient) GoldPrimary
            else NavyPrimary.copy(alpha = 0.25f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("official_instruction_card_${inst.docId}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Official badge row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = NavyPrimary,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = null,
                            tint = GoldPrimary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            "OFFICIAL INSTRUCTION FROM ${inst.senderAppointment.ifBlank { "DGGO" }}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                }
                Text(
                    formatTimestamp(inst.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = inst.subject,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = NavyPrimary.copy(alpha = 0.05f),
                border = BorderStroke(1.dp, NavyPrimary.copy(alpha = 0.14f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = inst.instructionBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(12.dp)
                )
            }

            Text(
                text = "Issued by ${inst.senderName} (${inst.senderAppointment}) · Recipients: ${inst.recipientAppointments.joinToString(", ")}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (inst.attachmentSummary.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AttachFile,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "Attachment Ref: ${inst.attachmentSummary}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Recipient Read & Acknowledge Controls
            if (isRecipient) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        color = if (myStatus?.readFlag == true) StatusCompleted.copy(alpha = 0.14f) else StatusPending.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(99.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.MarkEmailRead,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = if (myStatus?.readFlag == true) StatusCompleted else StatusPending
                            )
                            Text(
                                if (myStatus?.readFlag == true) "Read" else "Unread",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (myStatus?.readFlag == true) StatusCompleted else StatusPending
                            )
                        }
                    }
                    Surface(
                        color = if (myStatus?.acknowledgedFlag == true) StatusCompleted.copy(alpha = 0.14f) else GoldPrimary.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(99.dp)
                    ) {
                        Text(
                            if (myStatus?.acknowledgedFlag == true)
                                "Acknowledged · ${formatTimestamp(myStatus.acknowledgedAt)}"
                            else
                                "Acknowledgment Required",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (myStatus?.acknowledgedFlag == true) StatusCompleted else NavyDeepest,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                if (myStatus?.acknowledgedFlag != true) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Button(
                            enabled = !isBusy,
                            onClick = { onAcknowledge(inst) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NavyPrimary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("acknowledge_instruction_${inst.docId}")
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ACKNOWLEDGE INSTRUCTION")
                        }
                        Text(
                            "Acknowledging confirms receipt only — it does not mark ${inst.taskId} complete.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // DGGO & PSO Per-Recipient Read & Acknowledgment Tracker
            if (isCommandAdmin && bundle.statuses.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    "Recipient Status Tracker (${bundle.statuses.count { it.acknowledgedFlag }}/${bundle.statuses.size} acknowledged)",
                    style = MaterialTheme.typography.labelLarge,
                    color = NavyPrimary
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    bundle.statuses.forEach { st ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${st.recipientName} (${st.recipientAppointment})",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                when {
                                    st.acknowledgedFlag -> "ACK · ${formatTimestamp(st.acknowledgedAt)}"
                                    st.readFlag -> "READ"
                                    else -> "SENT"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = when {
                                    st.acknowledgedFlag -> StatusCompleted
                                    st.readFlag -> StatusPending
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            // Linked Official Instruction Responses Thread
            HorizontalDivider()
            Text(
                "Response to ${inst.senderAppointment.ifBlank { "Command" }} (${bundle.responses.size})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (bundle.responses.isEmpty()) {
                Text(
                    "No responses submitted yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                bundle.responses.forEach { resp ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "${resp.senderName} (${resp.senderAppointment})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    formatTimestamp(resp.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(resp.body, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (isRecipient || isCommandAdmin) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = responseText,
                        onValueChange = { responseText = it },
                        placeholder = {
                            Text(if (isCommandAdmin) "Add follow-up note..." else "Optional response to ${inst.senderAppointment.ifBlank { "Command" }}...")
                        },
                        maxLines = 3,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("instruction_response_input_${inst.docId}")
                    )
                    Button(
                        enabled = !isBusy && responseText.trim().isNotEmpty(),
                        onClick = {
                            val msg = responseText.trim()
                            onSubmitResponse(inst, msg) { responseText = "" }
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("instruction_response_send_${inst.docId}")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send response", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OfficialInstructionComposerDialog(
    task: TaskItem,
    kraCode: String,
    assignedAppointmentLabels: List<String>,
    eligibleRecipients: List<UserDirectoryEntry>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSend: (
        selected: List<UserDirectoryEntry>,
        subject: String,
        body: String,
        attachmentSummary: String
    ) -> Unit
) {
    val context = LocalContext.current
    var selectedUids by remember(eligibleRecipients) {
        mutableStateOf(eligibleRecipients.map { it.userId }.toSet())
    }
    var subject by remember { mutableStateOf("") }
    var instructionBody by remember { mutableStateOf("") }
    var attachmentSummary by remember { mutableStateOf("") }

    val attachPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            var name = "reference_document"
            var sizeBytes = 0L
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst()) {
                    if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                    if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                }
            }
            val sizeKb = (sizeBytes / 1024L).coerceAtLeast(1L)
            attachmentSummary = "$name (${sizeKb} KB — metadata reference)"
        }
    }

    val selectedEntries = eligibleRecipients.filter { it.userId in selectedUids }
    val allSelected = eligibleRecipients.isNotEmpty() && selectedUids.size == eligibleRecipients.size

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Gavel, contentDescription = null, tint = GoldPrimary)
                Text("Issue Official Instruction")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Read-only Task Context
                Surface(
                    color = NavyDeepest,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            "${task.taskId} · $kraCode",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = GoldPrimary
                        )
                        Text(
                            task.title.ifBlank { task.description.take(120) },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            maxLines = 2
                        )
                        Text(
                            "Assigned Appointments: ${assignedAppointmentLabels.ifEmpty { listOf("None") }.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFB8C7DC)
                        )
                    }
                }

                // Recipients: strictly active officers assigned to this task
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Active Assigned Recipients (${selectedEntries.size}/${eligibleRecipients.size})",
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (eligibleRecipients.isNotEmpty()) {
                        TextButton(onClick = {
                            selectedUids = if (allSelected) emptySet() else eligibleRecipients.map { it.userId }.toSet()
                        }) {
                            Text(if (allSelected) "Clear" else "All Assigned")
                        }
                    }
                }

                if (eligibleRecipients.isEmpty()) {
                    Surface(
                        color = StatusPending.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = StatusPending, modifier = Modifier.size(18.dp))
                            Text(
                                "No active assigned officers exist for ${task.taskId}. Assign an active officer to this task's appointment before sending an official instruction.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusPending
                            )
                        }
                    }
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        eligibleRecipients.forEach { officer ->
                            val isSelected = officer.userId in selectedUids
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedUids = if (isSelected) selectedUids - officer.userId else selectedUids + officer.userId
                                },
                                label = { Text("${officer.appointmentAbbr} · ${officer.fullName.substringBefore(' ')}") }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Instruction Subject *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("official_instruction_subject_input")
                )

                OutlinedTextField(
                    value = instructionBody,
                    onValueChange = { instructionBody = it },
                    label = { Text("Official Instruction / Directive *") },
                    minLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("official_instruction_body_input")
                )

                OutlinedButton(
                    onClick = { attachPicker.launch(arrayOf("application/pdf", "image/*", "text/*", "application/*")) },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (attachmentSummary.isBlank()) "Add Attachment Reference (Optional)" else "Replace Attachment Reference")
                }
                if (attachmentSummary.isNotBlank()) {
                    OutlinedTextField(
                        value = attachmentSummary,
                        onValueChange = { attachmentSummary = it },
                        label = { Text("Attachment Metadata Reference") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text(
                    "Note: Official instructions are immutable once issued and cannot be silently edited or deleted. Recipients receive a safe push alert without exposing the directive body on lock screens.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy &&
                    selectedEntries.isNotEmpty() &&
                    subject.trim().length >= 2 &&
                    instructionBody.trim().length >= 2,
                colors = ButtonDefaults.buttonColors(
                    containerColor = NavyPrimary,
                    contentColor = Color.White
                ),
                onClick = {
                    onSend(selectedEntries, subject, instructionBody, attachmentSummary)
                },
                modifier = Modifier.testTag("official_instruction_send_confirm")
            ) {
                Text("Send Instruction")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
