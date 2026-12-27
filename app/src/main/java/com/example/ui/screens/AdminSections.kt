package com.example.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ApplicationSettings
import com.example.data.Appointment
import com.example.data.AppointmentCategory
import com.example.data.ApprovalStatus
import com.example.data.AuditLog
import com.example.data.DeadlineExtension
import com.example.data.ExtensionStatus
import com.example.data.ExtractedTaskDraft
import com.example.data.Kra
import com.example.data.UserProfile
import com.example.data.UserRole
import com.example.data.formatTimestamp
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.TaskIdBadge
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusBlocked
import com.example.ui.theme.StatusCompleted
import com.example.ui.theme.StatusPending

@Composable
internal fun AdminUserCard(
    target: UserProfile,
    appointments: List<Appointment>,
    isBusy: Boolean,
    onUpdateUser: (UserProfile, ApprovalStatus, UserRole, Appointment, String) -> Unit
) {
    var showEditDialog by remember { mutableStateOf(false) }
    var showRejectDialog by remember { mutableStateOf(false) }
    val statusColor = when (target.approvalEnum) {
        ApprovalStatus.APPROVED -> StatusCompleted
        ApprovalStatus.PENDING -> StatusPending
        ApprovalStatus.REJECTED -> StatusBlocked
        ApprovalStatus.INACTIVE -> Color(0xFF64748B)
        ApprovalStatus.DELETED -> Color(0xFF991B1B)
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (target.approvalEnum == ApprovalStatus.PENDING) StatusPending.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(target.fullName, style = MaterialTheme.typography.titleMedium)
                    Text(target.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Surface(color = statusColor.copy(alpha = 0.14f), shape = RoundedCornerShape(99.dp)) {
                    Text(
                        target.approvalEnum.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        target.appointmentAbbr.ifBlank { target.appointmentId },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        target.roleEnum.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            if (target.contactNumber.isNotBlank()) {
                Text("Contact: ${target.contactNumber}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (target.approvalEnum == ApprovalStatus.PENDING) {
                    Button(
                        enabled = !isBusy,
                        onClick = {
                            val appt = appointments.firstOrNull { it.docId == target.appointmentId } ?: appointments.firstOrNull()
                            if (appt != null) {
                                onUpdateUser(target, ApprovalStatus.APPROVED, target.roleEnum, appt, "")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StatusCompleted, contentColor = Color.White),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Approve") }
                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = { showRejectDialog = true },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Reject", color = StatusBlocked) }
                }
                OutlinedButton(
                    enabled = !isBusy,
                    onClick = { showEditDialog = true },
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(" Edit", maxLines = 1)
                }
            }
        }
    }

    if (showRejectDialog) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRejectDialog = false },
            title = { Text("Reject ${target.fullName}?") },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Rejection Reason (Optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = StatusBlocked, contentColor = Color.White),
                    onClick = {
                        val appt = appointments.firstOrNull { it.docId == target.appointmentId }
                            ?: Appointment(docId = target.appointmentId, abbreviation = target.appointmentAbbr, name = target.appointmentAbbr)
                        onUpdateUser(target, ApprovalStatus.REJECTED, target.roleEnum, appt, reason)
                        showRejectDialog = false
                    }
                ) { Text("Confirm Reject") }
            },
            dismissButton = { TextButton(onClick = { showRejectDialog = false }) { Text("Cancel") } }
        )
    }

    if (showEditDialog) {
        AdminEditUserDialog(
            target = target,
            appointments = appointments,
            onDismiss = { showEditDialog = false },
            onSave = { status, role, appt ->
                onUpdateUser(target, status, role, appt, "")
                showEditDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminEditUserDialog(
    target: UserProfile,
    appointments: List<Appointment>,
    onDismiss: () -> Unit,
    onSave: (ApprovalStatus, UserRole, Appointment) -> Unit
) {
    var status by remember { mutableStateOf(target.approvalEnum) }
    var role by remember { mutableStateOf(target.roleEnum) }
    var selectedAppt by remember {
        mutableStateOf(
            appointments.firstOrNull { it.docId == target.appointmentId } ?: appointments.firstOrNull()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Access Control · ${target.fullName}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Approval Status", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ApprovalStatus.entries.filter { it != ApprovalStatus.DELETED }.forEach { st ->
                        FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.label) })
                    }
                }
                Text("System Role (DGGO / PSO are equal SUPER_ADMIN)", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    UserRole.entries.forEach { r ->
                        FilterChip(selected = role == r, onClick = { role = r }, label = { Text(r.label) })
                    }
                }
                Text("Appointment", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    appointments.forEach { a ->
                        FilterChip(
                            selected = selectedAppt?.docId == a.docId,
                            onClick = { selectedAppt = a },
                            label = { Text(a.abbreviation) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedAppt != null,
                onClick = { selectedAppt?.let { onSave(status, role, it) } }
            ) { Text("Save Access") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdminCreateAndImportSection(
    kras: List<Kra>,
    appointments: List<Appointment>,
    drafts: List<ExtractedTaskDraft>,
    importedFileName: String,
    isBusy: Boolean,
    onCreateTaskClick: () -> Unit,
    onPickDocumentClick: () -> Unit,
    onUpdateDraft: (Int, ExtractedTaskDraft) -> Unit,
    onClearDrafts: () -> Unit,
    onPublishDrafts: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Create Official Task", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Assigns the next sequential TSK-N ID atomically across the Directorate.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onCreateTaskClick,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_create_task_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" Create New Task")
                }
            }
        }

        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Batch Import Tasks (.txt / .csv)", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Upload a plain text or CSV task list to preview, assign KRAs/appointments, check duplicates, and publish with sequential TSK-N IDs. Note: OCR for scanned PDFs requires a server-side Cloud Function/Vision pipeline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onPickDocumentClick,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_import_file_button")
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" Select .TXT or .CSV File")
                }
            }
        }

        if (drafts.isNotEmpty()) {
            val selectedCount = drafts.count { it.selected }
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Preview: $importedFileName (${drafts.size} extracted, $selectedCount selected)", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            enabled = !isBusy && selectedCount > 0,
                            onClick = onPublishDrafts,
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("Confirm & Publish ($selectedCount)") }
                        OutlinedButton(
                            onClick = onClearDrafts,
                            modifier = Modifier.height(48.dp)
                        ) { Text("Clear") }
                    }
                }
            }

            drafts.forEachIndexed { idx, draft ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (draft.possibleDuplicate) StatusPending else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = draft.selected,
                                onCheckedChange = { onUpdateDraft(idx, draft.copy(selected = it)) }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(draft.title, style = MaterialTheme.typography.titleSmall)
                                if (draft.possibleDuplicate) {
                                    Text("Possible duplicate detected", style = MaterialTheme.typography.labelSmall, color = StatusPending)
                                }
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            kras.forEach { k ->
                                FilterChip(
                                    selected = draft.kraId == k.docId,
                                    onClick = { onUpdateDraft(idx, draft.copy(kraId = k.docId)) },
                                    label = { Text(k.code) }
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            appointments.filter { it.active }.take(10).forEach { appt ->
                                val sel = appt.docId in draft.assignedAppointmentIds
                                FilterChip(
                                    selected = sel,
                                    onClick = {
                                        val next = if (sel) draft.assignedAppointmentIds - appt.docId else draft.assignedAppointmentIds + appt.docId
                                        onUpdateDraft(idx, draft.copy(assignedAppointmentIds = next))
                                    },
                                    label = { Text(appt.abbreviation) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AdminExtensionCard(
    ext: DeadlineExtension,
    isBusy: Boolean,
    onDecide: (DeadlineExtension, ExtensionStatus, String) -> Unit
) {
    var decisionDialog by remember { mutableStateOf<ExtensionStatus?>(null) }
    val statusColor = when (ext.statusEnum) {
        ExtensionStatus.APPROVED -> StatusCompleted
        ExtensionStatus.REJECTED -> StatusBlocked
        ExtensionStatus.CLARIFICATION_REQUESTED -> StatusPending
        ExtensionStatus.PENDING -> MaterialTheme.colorScheme.primary
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TaskIdBadge(ext.taskId)
                Surface(color = statusColor.copy(alpha = 0.14f), shape = RoundedCornerShape(99.dp)) {
                    Text(
                        ext.statusEnum.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                "Requested by ${ext.requestedByName} (${ext.requestedByAppointment})",
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                "Current Target: ${ext.currentTargetDate.ifBlank { "Not set" }}  →  Requested: ${ext.requestedTargetDate}",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily)
            )
            Text("Reason: ${ext.reason}", style = MaterialTheme.typography.bodyMedium)
            if (ext.outstandingWork.isNotBlank()) {
                Text("Outstanding: ${ext.outstandingWork}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (ext.decisionRemarks.isNotBlank()) {
                Text("Decision Remarks (${ext.decisionByAbbr}): ${ext.decisionRemarks}", style = MaterialTheme.typography.bodySmall, color = statusColor)
            }
            if (ext.statusEnum == ExtensionStatus.PENDING || ext.statusEnum == ExtensionStatus.CLARIFICATION_REQUESTED) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        enabled = !isBusy,
                        onClick = { decisionDialog = ExtensionStatus.APPROVED },
                        colors = ButtonDefaults.buttonColors(containerColor = StatusCompleted, contentColor = Color.White),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Approve") }
                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = { decisionDialog = ExtensionStatus.CLARIFICATION_REQUESTED },
                        modifier = Modifier.height(48.dp)
                    ) { Text("Clarify") }
                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = { decisionDialog = ExtensionStatus.REJECTED },
                        modifier = Modifier.height(48.dp)
                    ) { Text("Reject", color = StatusBlocked) }
                }
            }
        }
    }

    decisionDialog?.let { dec ->
        var remarks by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { decisionDialog = null },
            title = { Text("${dec.label}: ${ext.taskId}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (dec == ExtensionStatus.APPROVED) {
                        Text("Active target date will update to ${ext.requestedTargetDate}. Original target date is preserved permanently.", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = remarks,
                        onValueChange = { remarks = it },
                        label = { Text("Decision Remarks (Optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onDecide(ext, dec, remarks)
                    decisionDialog = null
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { decisionDialog = null }) { Text("Cancel") } }
        )
    }
}

@Composable
internal fun AdminAppointmentRow(
    appt: Appointment,
    onEdit: () -> Unit,
    onToggleActive: (Boolean) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("${appt.abbreviation} — ${appt.name}", style = MaterialTheme.typography.titleSmall)
                Text("${appt.categoryEnum.label} · Order ${appt.sortOrder}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = appt.active, onCheckedChange = onToggleActive)
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit appointment ${appt.abbreviation}")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdminAppointmentDialog(
    existing: Appointment?,
    defaultSortOrder: Long,
    onDismiss: () -> Unit,
    onSave: (id: String?, name: String, abbr: String, category: AppointmentCategory, sortOrder: Long, active: Boolean) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var abbr by remember { mutableStateOf(existing?.abbreviation ?: "") }
    var category by remember { mutableStateOf(existing?.categoryEnum ?: AppointmentCategory.STAFF_OFFICERS) }
    var sortText by remember { mutableStateOf((existing?.sortOrder ?: defaultSortOrder).toString()) }
    var active by remember { mutableStateOf(existing?.active ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Appointment" else "Edit ${existing.abbreviation}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Official Name *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = abbr, onValueChange = { abbr = it }, label = { Text("Abbreviation *") }, modifier = Modifier.fillMaxWidth())
                Text("Category", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppointmentCategory.entries.forEach { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat.label) })
                    }
                }
                OutlinedTextField(value = sortText, onValueChange = { sortText = it.filter(Char::isDigit) }, label = { Text("Sort Order") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Active", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = active, onCheckedChange = { active = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().length >= 2 && abbr.trim().isNotBlank(),
                onClick = { onSave(existing?.docId, name, abbr, category, sortText.toLongOrNull() ?: defaultSortOrder, active) }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun AdminKraCard(
    kra: Kra,
    onSaveKra: (Kra, String, String) -> Unit
) {
    var editing by remember { mutableStateOf(false) }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${kra.code} — ${kra.title}", style = MaterialTheme.typography.titleSmall)
                Text(kra.focusDescription, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { editing = true }) {
                Icon(Icons.Rounded.Edit, contentDescription = "Edit ${kra.code}")
            }
        }
    }

    if (editing) {
        var title by remember { mutableStateOf(kra.title) }
        var focus by remember { mutableStateOf(kra.focusDescription) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Edit ${kra.code}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = focus, onValueChange = { focus = it }, label = { Text("Focus Description") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = title.trim().length >= 3,
                    onClick = {
                        onSaveKra(kra, title, focus)
                        editing = false
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } }
        )
    }
}

@Composable
internal fun AdminAuditLogRow(log: AuditLog) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(log.actionType, style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                Text(formatTimestamp(log.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("${log.fullName} (${log.appointment}) · ${log.email}", style = MaterialTheme.typography.bodySmall)
            if (log.taskId.isNotBlank()) {
                Text("Ref Task: ${log.taskId}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily))
            }
            if (log.newValue.isNotBlank() || log.previousValue.isNotBlank()) {
                Text(
                    buildString {
                        if (log.previousValue.isNotBlank()) append("From: ${log.previousValue}  →  ")
                        append("To: ${log.newValue}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (log.referenceInfo.isNotBlank()) {
                Text(log.referenceInfo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun AdminSettingsSection(
    settings: ApplicationSettings?,
    isBusy: Boolean,
    onSaveSettings: (version: String, date: String, apkUrl: String, webUrl: String, notes: String) -> Unit,
    onSeedOfficialData: () -> Unit
) {
    var version by remember(settings?.releaseVersion) { mutableStateOf(settings?.releaseVersion ?: "1.0.0") }
    var date by remember(settings?.releaseDate) { mutableStateOf(settings?.releaseDate ?: "2026-12-27") }
    var apkUrl by remember(settings?.apkDownloadUrl) { mutableStateOf(settings?.apkDownloadUrl ?: "") }
    var webUrl by remember(settings?.webAppUrl) { mutableStateOf(settings?.webAppUrl ?: "") }
    var notes by remember(settings?.notes) { mutableStateOf(settings?.notes ?: "") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Official KRA PDF Seed Data", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Idempotently verifies and imports the 14 official appointments, 8 KRAs, and all 107 verbatim tasks (TSK-1 to TSK-107). Existing edits and counters are preserved.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    enabled = !isBusy,
                    onClick = onSeedOfficialData,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_seed_official_button")
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" Verify / Seed Official 107 Tasks")
                }
            }
        }

        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Release & Distribution Settings", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Only enter a verified HTTPS download URL after uploading a signed release APK. Leave blank until published.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(value = version, onValueChange = { version = it }, label = { Text("Release Version") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                com.example.ui.components.DggoDatePickerField(
                    label = "Release Date",
                    valueIso = date,
                    onValueIsoChange = { date = it },
                    testTag = "admin_release_date_picker"
                )
                OutlinedTextField(value = apkUrl, onValueChange = { apkUrl = it }, label = { Text("APK Download URL (https://...)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = webUrl, onValueChange = { webUrl = it }, label = { Text("Web App URL (https://...)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Release Notes") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                HorizontalDivider()
                Button(
                    enabled = !isBusy && (apkUrl.isBlank() || apkUrl.startsWith("https://")),
                    onClick = { onSaveSettings(version, date, apkUrl, webUrl, notes) },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_save_settings_button")
                ) { Text("Save Settings") }
            }
        }
    }
}
