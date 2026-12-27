package com.example.ui.screens

import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.example.data.Appointment
import com.example.data.ExtensionStatus
import com.example.data.Kra
import com.example.data.OfficialInstructionBundle
import com.example.data.RagStatus
import com.example.data.TaskItem
import com.example.data.TaskOfficialInstruction
import com.example.data.TaskPriority
import com.example.data.TaskStatus
import com.example.data.UserDirectoryEntry
import com.example.data.UserProfile
import com.example.data.formatTimestamp
import com.example.ui.components.DggoProgressBar
import com.example.ui.components.OfficerReportedBadge
import com.example.ui.components.OverduePill
import com.example.ui.components.RagBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.TaskIdBadge
import com.example.ui.components.taskStatusColor
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusCompleted
import com.example.ui.theme.StatusPending
import com.example.viewmodel.TaskDetailBundle
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskDetailScreen(
    task: TaskItem,
    user: UserProfile,
    kras: List<Kra>,
    appointments: List<Appointment>,
    directoryEntries: List<UserDirectoryEntry>,
    officialInstructions: List<OfficialInstructionBundle>,
    highlightOfficialInstructions: Boolean = false,
    detail: TaskDetailBundle,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSaveProgress: (
        progress: Int, status: TaskStatus, rag: RagStatus,
        workCompleted: String, outstanding: String, remarks: String,
        nextAction: String, supportingNote: String
    ) -> Unit,
    onOfficialComplete: (remarks: String) -> Unit,
    onReopenTask: (status: TaskStatus, progress: Int, remarks: String) -> Unit,
    onSubmitFeedback: (String) -> Unit,
    onRequestExtension: (targetDate: String, reason: String, outstanding: String, plan: String) -> Unit,
    onAttachDocument: (fileName: String, mimeType: String, sizeBytes: Long, note: String) -> Unit,
    onEditTask: (
        kraId: String, title: String, description: String, assignedIds: List<String>,
        targetDate: String, priority: TaskPriority, expectedOutput: String,
        evidenceRequired: String, remarksInstructions: String
    ) -> Unit,
    onSendOfficialInstruction: (
        selectedRecipients: List<UserDirectoryEntry>,
        subject: String,
        body: String,
        attachmentSummary: String,
        onSent: () -> Unit
    ) -> Unit,
    onMarkInstructionRead: (TaskOfficialInstruction) -> Unit,
    onAcknowledgeInstruction: (TaskOfficialInstruction) -> Unit,
    onSubmitInstructionResponse: (TaskOfficialInstruction, String, () -> Unit) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val apptMap = remember(appointments) { appointments.associate { it.docId to it.abbreviation } }
    val kra = remember(kras, task.kraId) { kras.firstOrNull { it.docId == task.kraId } }
    val canUpdateProgress = user.isSuperAdmin || (task.isAssignedTo(user) && task.statusEnum != TaskStatus.COMPLETED)

    // Progress update form state (ALL TEXT FIELDS OPTIONAL)
    var sliderVal by remember(task.taskId, task.version) { mutableFloatStateOf(task.progressInt.toFloat()) }
    var selectedStatus by remember(task.taskId, task.version) { mutableStateOf(task.statusEnum) }
    var selectedRag by remember(task.taskId, task.version) { mutableStateOf(task.ragEnum) }
    var progressRemarks by remember { mutableStateOf("") }
    var workCompleted by remember { mutableStateOf("") }
    var outstandingWork by remember { mutableStateOf("") }
    var nextAction by remember { mutableStateOf("") }
    var showOptionalFields by remember { mutableStateOf(false) }

    // Feedback
    var feedbackText by remember { mutableStateOf("") }

    // Extension request dialog
    var showExtDialog by remember { mutableStateOf(false) }
    var showCompleteDialog by remember { mutableStateOf(false) }
    var showReopenDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }

    // Zero-permission SAF document picker
    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            var name = "attached_document"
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
            onAttachDocument(
                name,
                mime,
                size,
                "Metadata recorded on device. Enable Firebase Storage in Firebase Console to host cloud binaries."
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TaskIdBadge(task.taskId)
                        Text(kra?.code ?: "", style = MaterialTheme.typography.titleMedium)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("task_detail_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (user.isSuperAdmin) {
                        IconButton(onClick = { showEditDialog = true }, modifier = Modifier.testTag("edit_task_button")) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit Task")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Core Task Info Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatusPill(task.statusEnum)
                            RagBadge(task.ragEnum)
                            if (task.isOverdue()) OverduePill()
                            if (task.officerReportedComplete) OfficerReportedBadge()
                        }

                        if (kra != null) {
                            Text(
                                text = "${kra.code} – ${kra.title}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Text(
                            text = task.description,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        HorizontalDivider()

                        Text("Assigned Appointments (Shared Progress)", style = MaterialTheme.typography.titleSmall)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (task.assignedAppointmentIds.isEmpty()) {
                                Text("Unassigned — awaiting admin assignment", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                task.assignedAppointmentIds.forEach { aid ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            apptMap[aid] ?: aid,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }

                        DggoProgressBar(
                            percentage = task.progressInt,
                            accentColor = taskStatusColor(task.statusEnum)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Original Target Date", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(task.originalTargetDate.ifBlank { "Not set" }, style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Active / Revised Target", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(task.activeTargetDate.ifBlank { "Not set" }, style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily))
                            }
                        }

                        if (task.remarksInstructions.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(10.dp)) {
                                    Text("Remarks / Instructions", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(2.dp))
                                    Text(task.remarksInstructions, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }

                        if (task.statusEnum == TaskStatus.COMPLETED) {
                            Surface(
                                color = StatusCompleted.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, StatusCompleted.copy(alpha = 0.45f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "OFFICIALLY COMPLETED",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = StatusCompleted
                                    )
                                    Text(
                                        "Verified by ${task.completionByName} (${task.completionByAbbr}) · ${formatTimestamp(task.completedAt)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    if (task.completionRemarks.isNotBlank()) {
                                        Text(task.completionRemarks, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }

                        // Official Completion / Reopen Buttons (DGGO & PSO ONLY)
                        if (user.isSuperAdmin) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (task.statusEnum != TaskStatus.COMPLETED) {
                                    Button(
                                        onClick = { showCompleteDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = StatusCompleted, contentColor = Color.White),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("mark_completed_button")
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("MARK AS COMPLETED")
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { showReopenDialog = true },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("reopen_task_button")
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Reopen Task")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Dedicated DGGO-Only Official Instructions Section (separate from Feedback/Progress/Messages)
            item {
                OfficialInstructionsSection(
                    task = task,
                    kraCode = kra?.code ?: task.kraId.uppercase(),
                    assignedAppointmentLabels = task.assignedAppointmentIds.map { apptMap[it] ?: it },
                    user = user,
                    directoryEntries = directoryEntries,
                    bundles = officialInstructions,
                    highlight = highlightOfficialInstructions,
                    isBusy = isBusy,
                    onSendInstruction = onSendOfficialInstruction,
                    onMarkRead = onMarkInstructionRead,
                    onAcknowledge = onAcknowledgeInstruction,
                    onSubmitResponse = onSubmitInstructionResponse
                )
            }

            // Simple Progress Update Card (ALL remarks OPTIONAL!)
            if (canUpdateProgress) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Update Shared Progress", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "All text fields below are optional. Adjust the progress percentage and save anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            val pct = sliderVal.roundToInt()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Progress Percentage", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "$pct%",
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = sliderVal,
                                onValueChange = { sliderVal = it },
                                valueRange = 0f..100f,
                                modifier = Modifier.testTag("progress_slider")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(0, 25, 50, 75, 100).forEach { preset ->
                                    FilterChip(
                                        selected = pct == preset,
                                        onClick = { sliderVal = preset.toFloat() },
                                        label = { Text("$preset%") },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            if (!user.isSuperAdmin && pct == 100) {
                                Surface(
                                    color = StatusPending.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        "Setting 100% records an Officer-Reported Completion. Official COMPLETED status can only be verified by DGGO or PSO.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StatusPending,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            Text("Task Status", style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TaskStatus.entries.filter { user.isSuperAdmin || it != TaskStatus.COMPLETED }.forEach { st ->
                                    FilterChip(
                                        selected = selectedStatus == st,
                                        onClick = { selectedStatus = st },
                                        label = { Text(st.label) }
                                    )
                                }
                            }

                            Text("RAG Status", style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                RagStatus.entries.forEach { rag ->
                                    FilterChip(
                                        selected = selectedRag == rag,
                                        onClick = { selectedRag = rag },
                                        label = { Text("${rag.name} · ${rag.label}") }
                                    )
                                }
                            }

                            TextButton(onClick = { showOptionalFields = !showOptionalFields }) {
                                Text(if (showOptionalFields) "Hide Optional Details ▲" else "Add Optional Remarks / Details ▼")
                            }

                            if (showOptionalFields) {
                                OutlinedTextField(
                                    value = progressRemarks,
                                    onValueChange = { progressRemarks = it },
                                    label = { Text("Progress Remarks (Optional)") },
                                    modifier = Modifier.fillMaxWidth(),
                                    minLines = 2
                                )
                                OutlinedTextField(
                                    value = workCompleted,
                                    onValueChange = { workCompleted = it },
                                    label = { Text("Work Completed (Optional)") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = outstandingWork,
                                    onValueChange = { outstandingWork = it },
                                    label = { Text("Outstanding Work (Optional)") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = nextAction,
                                    onValueChange = { nextAction = it },
                                    label = { Text("Next Action (Optional)") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            Button(
                                onClick = {
                                    onSaveProgress(
                                        pct, selectedStatus, selectedRag,
                                        workCompleted, outstandingWork, progressRemarks, nextAction, ""
                                    )
                                    progressRemarks = ""
                                    workCompleted = ""
                                    outstandingWork = ""
                                    nextAction = ""
                                },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("save_progress_button")
                            ) {
                                Text("Save Progress")
                            }
                        }
                    }
                }
            }

            // Actions Row: Deadline Extension + Supporting Document
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (task.isAssignedTo(user) || user.isSuperAdmin) {
                        OutlinedButton(
                            onClick = { showExtDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("request_extension_button")
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Extend Date")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            docPickerLauncher.launch(arrayOf("application/pdf", "image/*", "text/*", "application/*"))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("attach_document_button")
                    ) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Attach Doc")
                    }
                }
            }

            // Separate Feedback Section
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Feedback (Separate from Progress)", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = feedbackText,
                            onValueChange = { feedbackText = it },
                            placeholder = { Text("Enter task feedback or coordination note...") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2
                        )
                        Button(
                            onClick = {
                                onSubmitFeedback(feedbackText)
                                feedbackText = ""
                            },
                            enabled = !isBusy && feedbackText.isNotBlank(),
                            modifier = Modifier.testTag("submit_feedback_button")
                        ) {
                            Text("Submit Feedback")
                        }
                        detail.feedback.forEach { fb ->
                            HorizontalDivider()
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "${fb.submittedByName} (${fb.submittedByAppointment}) · ${formatTimestamp(fb.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(fb.text, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            // Deadline Extension History
            if (detail.extensions.isNotEmpty()) {
                item {
                    Text("Deadline Extension History", style = MaterialTheme.typography.titleMedium)
                }
                items(detail.extensions, key = { it.docId }) { ext ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${ext.currentTargetDate.ifBlank { "Unset" }} → ${ext.requestedTargetDate}", style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily))
                                Text(ext.statusEnum.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Text("Requested by ${ext.requestedByName} (${ext.requestedByAppointment})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Reason: ${ext.reason}", style = MaterialTheme.typography.bodySmall)
                            if (ext.decisionByName.isNotBlank()) {
                                Text("Decision by ${ext.decisionByName} (${ext.decisionByAbbr}): ${ext.decisionRemarks}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            // Supporting Document References
            if (detail.documents.isNotEmpty()) {
                item {
                    Text("Supporting Documents", style = MaterialTheme.typography.titleMedium)
                }
                items(detail.documents, key = { it.docId }) { doc ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(doc.fileName, style = MaterialTheme.typography.titleSmall)
                            Text("${doc.uploadedByName} · ${formatTimestamp(doc.createdAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (doc.storageNote.isNotBlank()) {
                                Text(doc.storageNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // Immutable Progress & Completion History
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Progress & Completion History", style = MaterialTheme.typography.titleMedium)
                }
            }
            if (detail.history.isEmpty()) {
                item {
                    Text("No progress updates recorded yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                items(detail.history, key = { it.docId }) { h ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "${h.entryType.replace('_', ' ')} · ${h.previousProgress}% → ${h.newProgress}%",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                    color = if (h.entryType == "OFFICIAL_COMPLETION") StatusCompleted else MaterialTheme.colorScheme.onSurface
                                )
                                Text(formatTimestamp(h.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                "${h.updatedByName} (${h.updatedByAppointment}) · ${h.newStatus.replace('_', ' ')}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (h.progressRemarks.isNotBlank()) Text("Remarks: ${h.progressRemarks}", style = MaterialTheme.typography.bodySmall)
                            if (h.workCompleted.isNotBlank()) Text("Completed: ${h.workCompleted}", style = MaterialTheme.typography.bodySmall)
                            if (h.outstandingWork.isNotBlank()) Text("Outstanding: ${h.outstandingWork}", style = MaterialTheme.typography.bodySmall)
                            if (h.nextAction.isNotBlank()) Text("Next Action: ${h.nextAction}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showCompleteDialog) {
        var remarks by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCompleteDialog = false },
            title = { Text("Officially Complete ${task.taskId}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(task.description, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = remarks,
                        onValueChange = { remarks = it },
                        label = { Text("Completion Remarks (Optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onOfficialComplete(remarks)
                        showCompleteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusCompleted, contentColor = Color.White)
                ) {
                    Text("Confirm Completed")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCompleteDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showReopenDialog) {
        var remarks by remember { mutableStateOf("") }
        var newPct by remember { mutableFloatStateOf(75f) }
        AlertDialog(
            onDismissRequest = { showReopenDialog = false },
            title = { Text("Reopen ${task.taskId}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Previous completion history will be preserved permanently.", style = MaterialTheme.typography.bodySmall)
                    Text("New Progress: ${newPct.roundToInt()}%", style = MaterialTheme.typography.titleSmall)
                    Slider(value = newPct, onValueChange = { newPct = it }, valueRange = 0f..95f)
                    OutlinedTextField(
                        value = remarks,
                        onValueChange = { remarks = it },
                        label = { Text("Reason / Remarks (Optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onReopenTask(TaskStatus.IN_PROGRESS, newPct.roundToInt(), remarks)
                    showReopenDialog = false
                }) { Text("Reopen") }
            },
            dismissButton = {
                TextButton(onClick = { showReopenDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showExtDialog) {
        var reqDate by remember { mutableStateOf("") }
        var reason by remember { mutableStateOf("") }
        var outWork by remember { mutableStateOf("") }
        var plan by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showExtDialog = false },
            title = { Text("Request Deadline Extension") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Current Target: ${task.activeTargetDate.ifBlank { task.originalTargetDate }.let { if (it.isBlank()) "Not set" else com.example.ui.components.formatIsoToDisplay(it) }}",
                        style = MaterialTheme.typography.labelMedium
                    )
                    com.example.ui.components.DggoDatePickerField(
                        label = "Requested Date *",
                        valueIso = reqDate,
                        onValueIsoChange = { reqDate = it },
                        testTag = "ext_requested_date_picker"
                    )
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason for Extension *") }, minLines = 2)
                    OutlinedTextField(value = outWork, onValueChange = { outWork = it }, label = { Text("Outstanding Work (Optional)") })
                    OutlinedTextField(value = plan, onValueChange = { plan = it }, label = { Text("Proposed Plan (Optional)") })
                }
            },
            confirmButton = {
                Button(
                    enabled = reqDate.trim().length >= 8 && reason.trim().length >= 2,
                    onClick = {
                        onRequestExtension(reqDate, reason, outWork, plan)
                        showExtDialog = false
                    }
                ) { Text("Submit") }
            },
            dismissButton = { TextButton(onClick = { showExtDialog = false }) { Text("Cancel") } }
        )
    }

    if (showEditDialog) {
        TaskEditorDialog(
            title = "Edit ${task.taskId}",
            kras = kras,
            appointments = appointments,
            initialKraId = task.kraId,
            initialTitle = task.title,
            initialDescription = task.description,
            initialAssignedIds = task.assignedAppointmentIds,
            initialTargetDate = task.originalTargetDate,
            initialPriority = task.priorityEnum,
            initialExpectedOutput = task.expectedOutput,
            initialEvidenceRequired = task.evidenceRequired,
            initialRemarks = task.remarksInstructions,
            onDismiss = { showEditDialog = false },
            onSave = { kraId, t, desc, assigned, target, prio, expOut, ev, rem ->
                onEditTask(kraId, t, desc, assigned, target, prio, expOut, ev, rem)
                showEditDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskEditorDialog(
    title: String,
    kras: List<Kra>,
    appointments: List<Appointment>,
    initialKraId: String = "kra_1",
    initialTitle: String = "",
    initialDescription: String = "",
    initialAssignedIds: List<String> = emptyList(),
    initialTargetDate: String = "",
    initialPriority: TaskPriority = TaskPriority.MEDIUM,
    initialExpectedOutput: String = "",
    initialEvidenceRequired: String = "",
    initialRemarks: String = "",
    onDismiss: () -> Unit,
    onSave: (
        kraId: String, title: String, description: String, assignedIds: List<String>,
        targetDate: String, priority: TaskPriority, expectedOutput: String,
        evidenceRequired: String, remarksInstructions: String
    ) -> Unit
) {
    var kraId by remember { mutableStateOf(initialKraId) }
    var taskTitle by remember { mutableStateOf(initialTitle) }
    var desc by remember { mutableStateOf(initialDescription) }
    var assigned by remember { mutableStateOf(initialAssignedIds.toSet()) }
    var targetDate by remember { mutableStateOf(initialTargetDate) }
    var priority by remember { mutableStateOf(initialPriority) }
    var expectedOutput by remember { mutableStateOf(initialExpectedOutput) }
    var evidenceReq by remember { mutableStateOf(initialEvidenceRequired) }
    var remarks by remember { mutableStateOf(initialRemarks) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("KRA Category", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    kras.forEach { k ->
                        FilterChip(selected = kraId == k.docId, onClick = { kraId = k.docId }, label = { Text(k.code) })
                    }
                }
                OutlinedTextField(value = taskTitle, onValueChange = { taskTitle = it }, label = { Text("Task Title *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Original Task Description *") }, minLines = 3, modifier = Modifier.fillMaxWidth())

                Text("Assigned Appointments (Shared Task)", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    appointments.filter { it.active }.forEach { appt ->
                        val sel = appt.docId in assigned
                        FilterChip(
                            selected = sel,
                            onClick = { assigned = if (sel) assigned - appt.docId else assigned + appt.docId },
                            label = { Text(appt.abbreviation) }
                        )
                    }
                }

                com.example.ui.components.DggoDatePickerField(
                    label = "Original Target Date",
                    valueIso = targetDate,
                    onValueIsoChange = { targetDate = it },
                    allowClear = true,
                    testTag = "task_editor_target_date_picker"
                )
                Text("Priority", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(p.label) })
                    }
                }
                OutlinedTextField(value = expectedOutput, onValueChange = { expectedOutput = it }, label = { Text("Expected Output (Optional)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = evidenceReq, onValueChange = { evidenceReq = it }, label = { Text("Evidence Required (Optional)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = remarks, onValueChange = { remarks = it }, label = { Text("Remarks / Instructions (Optional)") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            }
        },
        confirmButton = {
            Button(
                enabled = taskTitle.trim().length >= 2 && desc.trim().length >= 2,
                onClick = {
                    onSave(kraId, taskTitle, desc, assigned.toList(), targetDate, priority, expectedOutput, evidenceReq, remarks)
                }
            ) { Text("Save Task") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
