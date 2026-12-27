package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Appointment
import com.example.data.Kra
import com.example.data.RagStatus
import com.example.data.TaskFilterState
import com.example.data.TaskItem
import com.example.data.TaskPriority
import com.example.data.TaskStatus
import com.example.data.UserProfile
import com.example.ui.components.DggoProgressBar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.OfficerReportedBadge
import com.example.ui.components.OverduePill
import com.example.ui.components.RagBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.TaskIdBadge
import com.example.ui.components.priorityColor
import com.example.ui.components.taskStatusColor

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TasksScreen(
    user: UserProfile,
    tasks: List<TaskItem>,
    kras: List<Kra>,
    appointments: List<Appointment>,
    filter: TaskFilterState,
    onUpdateFilter: ((TaskFilterState) -> TaskFilterState) -> Unit,
    onResetFilters: () -> Unit,
    onOpenTask: (String) -> Unit,
    onCreateTaskClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showFilterSheet by remember { mutableStateOf(false) }
    val apptMap = remember(appointments) { appointments.associate { it.docId to it.abbreviation } }
    val kraMap = remember(kras) { kras.associate { it.docId to it } }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (user.isSuperAdmin) {
                FloatingActionButton(
                    onClick = onCreateTaskClick,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("create_task_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Create New Task")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Search & Filter Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = filter.query,
                        onValueChange = { q -> onUpdateFilter { it.copy(query = q) } },
                        placeholder = { Text("Search TSK-ID, title, remarks...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (filter.query.isNotBlank()) {
                                IconButton(onClick = { onUpdateFilter { it.copy(query = "") } }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tasks_search_input")
                    )
                    Surface(
                        onClick = { showFilterSheet = true },
                        shape = RoundedCornerShape(14.dp),
                        color = if (filter.isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (filter.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("tasks_filter_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FilterList,
                            contentDescription = "Open Filters",
                            tint = if (filter.isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                // Quick filter chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = filter.myTasksOnly,
                        onClick = { onUpdateFilter { it.copy(myTasksOnly = !it.myTasksOnly) } },
                        label = { Text("My Tasks (${user.appointmentAbbr})") }
                    )
                    FilterChip(
                        selected = filter.overdueOnly,
                        onClick = { onUpdateFilter { it.copy(overdueOnly = !it.overdueOnly) } },
                        label = { Text("Overdue") }
                    )
                    FilterChip(
                        selected = filter.officerReportedOnly,
                        onClick = { onUpdateFilter { it.copy(officerReportedOnly = !it.officerReportedOnly) } },
                        label = { Text("100% Reported") }
                    )
                    filter.kraId?.let { kid ->
                        FilterChip(
                            selected = true,
                            onClick = { onUpdateFilter { it.copy(kraId = null) } },
                            label = { Text("${kraMap[kid]?.code ?: kid} ×") }
                        )
                    }
                    filter.appointmentId?.let { aid ->
                        FilterChip(
                            selected = true,
                            onClick = { onUpdateFilter { it.copy(appointmentId = null) } },
                            label = { Text("${apptMap[aid] ?: aid} ×") }
                        )
                    }
                    filter.status?.let { st ->
                        FilterChip(
                            selected = true,
                            onClick = { onUpdateFilter { it.copy(status = null) } },
                            label = { Text("${st.label} ×") }
                        )
                    }
                    if (filter.isActive) {
                        TextButton(onClick = onResetFilters) {
                            Text("Reset All")
                        }
                    }
                }

                Text(
                    text = "Showing ${tasks.size} task${if (tasks.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (tasks.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp)
                ) {
                    EmptyStateCard(
                        title = "No Matching Tasks",
                        message = if (filter.isActive)
                            "Try clearing one or more filters or changing your search keyword."
                        else
                            "No tasks are currently available in Firestore."
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(tasks, key = { it.taskId }) { task ->
                        TaskListCard(
                            task = task,
                            kraCode = kraMap[task.kraId]?.code ?: task.kraId,
                            appointmentLabels = task.assignedAppointmentIds.map { apptMap[it] ?: it },
                            onClick = { onOpenTask(task.taskId) }
                        )
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        ModalBottomSheet(onDismissRequest = { showFilterSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Filter Tasks", style = MaterialTheme.typography.headlineSmall)

                Text("KRA Category", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    kras.forEach { kra ->
                        FilterChip(
                            selected = filter.kraId == kra.docId,
                            onClick = {
                                onUpdateFilter { it.copy(kraId = if (it.kraId == kra.docId) null else kra.docId) }
                            },
                            label = { Text(kra.code) }
                        )
                    }
                }

                Text("Task Status", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TaskStatus.entries.forEach { st ->
                        FilterChip(
                            selected = filter.status == st,
                            onClick = {
                                onUpdateFilter { it.copy(status = if (it.status == st) null else st) }
                            },
                            label = { Text(st.label) }
                        )
                    }
                }

                Text("RAG Status", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RagStatus.entries.forEach { rag ->
                        FilterChip(
                            selected = filter.ragStatus == rag,
                            onClick = {
                                onUpdateFilter { it.copy(ragStatus = if (it.ragStatus == rag) null else rag) }
                            },
                            label = { Text("${rag.name} (${rag.label})") }
                        )
                    }
                }

                Text("Priority", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(
                            selected = filter.priority == p,
                            onClick = {
                                onUpdateFilter { it.copy(priority = if (it.priority == p) null else p) }
                            },
                            label = { Text(p.label) }
                        )
                    }
                }

                Text("Appointment", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    appointments.filter { it.active }.forEach { appt ->
                        FilterChip(
                            selected = filter.appointmentId == appt.docId,
                            onClick = {
                                onUpdateFilter { it.copy(appointmentId = if (it.appointmentId == appt.docId) null else appt.docId) }
                            },
                            label = { Text(appt.abbreviation) }
                        )
                    }
                }

                Text("Target Date Range", style = MaterialTheme.typography.titleSmall)
                com.example.ui.components.DggoDateRangePickerRow(
                    startLabel = "From",
                    endLabel = "To",
                    startIso = filter.targetDateFrom,
                    endIso = filter.targetDateTo,
                    onStartChange = { v -> onUpdateFilter { it.copy(targetDateFrom = v) } },
                    onEndChange = { v -> onUpdateFilter { it.copy(targetDateTo = v) } }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onResetFilters()
                            showFilterSheet = false
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Reset Filters")
                    }
                    Button(
                        onClick = { showFilterSheet = false },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Apply")
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskListCard(
    task: TaskItem,
    kraCode: String,
    appointmentLabels: List<String>,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("task_card_${task.taskId}"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TaskIdBadge(task.taskId)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = kraCode,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = task.priorityEnum.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = priorityColor(task.priorityEnum)
                    )
                }
                StatusPill(task.statusEnum)
            }

            Text(
                text = task.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RagBadge(task.ragEnum)
                if (task.isOverdue()) OverduePill()
                if (task.officerReportedComplete) OfficerReportedBadge()
                if (appointmentLabels.isEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            "Unassigned",
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    appointmentLabels.take(4).forEach { abbr ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                abbr,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    if (appointmentLabels.size > 4) {
                        Text(
                            "+${appointmentLabels.size - 4}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                    }
                }
            }

            DggoProgressBar(
                percentage = task.progressInt,
                accentColor = taskStatusColor(task.statusEnum)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = task.activeTargetDate.ifBlank { task.originalTargetDate.ifBlank { "Target date not set" } },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (task.remarksInstructions.isNotBlank()) {
                    Text(
                        text = "Has Remarks",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
