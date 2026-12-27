package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AppointmentProgressStat
import com.example.data.DashboardSummary
import com.example.data.KraProgressStat
import com.example.data.TaskFilterState
import com.example.data.TaskItem
import com.example.data.TaskStatus
import com.example.data.UserProfile
import com.example.ui.components.DggoProgressBar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.RagBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TaskIdBadge
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyDeepest
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.StatusBlocked
import com.example.ui.theme.StatusCompleted
import com.example.ui.theme.StatusInProgress
import com.example.ui.theme.StatusNotStarted
import com.example.ui.theme.StatusOnHold
import com.example.ui.theme.StatusPending
import com.example.ui.theme.ThemeMode

@Composable
fun DashboardScreen(
    user: UserProfile,
    summary: DashboardSummary,
    kraStats: List<KraProgressStat>,
    appointmentStats: List<AppointmentProgressStat>,
    allTasks: List<TaskItem>,
    themeMode: ThemeMode,
    isSeeded: Boolean,
    onToggleTheme: () -> Unit,
    onOpenTasksWithFilter: (TaskFilterState) -> Unit,
    onOpenTask: (String) -> Unit,
    onOpenAdminPanel: () -> Unit,
    onSeedOfficialData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previewBanner = if (LocalInspectionMode.current) painterResource(R.drawable.img_command_banner_1798385192144) else null
    val myTasks = allTasks.filter { !it.archived && it.isAssignedTo(user) }
    val recentUpdated = allTasks.filter { !it.archived }
        .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
        .take(5)
    val attentionTasks = allTasks.filter { it.needsAttention() }.take(4)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Executive Command Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(NavyPrimary)
            ) {
                AsyncImage(
                    model = R.drawable.img_command_banner_1798385192144,
                    contentDescription = null,
                    placeholder = previewBanner,
                    error = previewBanner,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(NavyDeepest.copy(alpha = 0.88f), NavyPrimary.copy(alpha = 0.55f))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DIRECTORATE OF GROUND OPERATIONS",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldPrimary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = user.fullName,
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${user.appointmentAbbr} · ${user.roleEnum.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCBD5E1)
                            )
                        }
                        Row {
                            IconButton(
                                onClick = onToggleTheme,
                                modifier = Modifier.testTag("dashboard_theme_toggle")
                            ) {
                                Icon(
                                    imageVector = if (themeMode == ThemeMode.DARK) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                    contentDescription = "Switch Theme",
                                    tint = GoldPrimary
                                )
                            }
                            if (user.isSuperAdmin) {
                                IconButton(
                                    onClick = onOpenAdminPanel,
                                    modifier = Modifier.testTag("dashboard_admin_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AdminPanelSettings,
                                        contentDescription = "Open Admin Panel",
                                        tint = GoldPrimary
                                    )
                                }
                            }
                        }
                    }

                    // Overall Completion Indicator
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Overall Organizational Progress",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFE2E8F0)
                            )
                            Text(
                                text = "${summary.overallProgress}%",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                                color = GoldPrimary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { summary.overallProgress / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(99.dp)),
                            color = GoldPrimary,
                            trackColor = Color.White.copy(alpha = 0.2f),
                            strokeCap = StrokeCap.Round
                        )
                        Text(
                            text = "${summary.completed} of ${summary.total} officially completed · ${myTasks.size} assigned to ${user.appointmentAbbr}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFCBD5E1)
                        )
                    }
                }
            }
        }

        // First-time Admin Import Banner if tasks not yet seeded
        if (user.isSuperAdmin && !isSeeded && allTasks.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Ready to Import Official KRA PDF",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Load all 14 official appointments, KRA 1–8 definitions, and 107 verbatim tasks (TSK-1 to TSK-107) from your attached PDF into Firestore.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Button(
                            onClick = onSeedOfficialData,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NavyPrimary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.testTag("seed_official_data_button")
                        ) {
                            Icon(Icons.Rounded.AddTask, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Import 107 Official Tasks")
                        }
                    }
                }
            }
        }

        // 9 Summary KPI Cards (clickable -> filtered Task list)
        item {
            SectionHeader(
                title = "Task Summary",
                subtitle = "Tap any card to open the filtered task list"
            )
            Spacer(Modifier.height(10.dp))
            val cards = listOf(
                Triple("Total Tasks", summary.total, MaterialTheme.colorScheme.primary) to TaskFilterState(),
                Triple("Completed", summary.completed, StatusCompleted) to TaskFilterState(status = TaskStatus.COMPLETED),
                Triple("In Progress", summary.inProgress, StatusInProgress) to TaskFilterState(status = TaskStatus.IN_PROGRESS),
                Triple("Pending", summary.pending, StatusPending) to TaskFilterState(status = TaskStatus.PENDING),
                Triple("Not Started", summary.notStarted, StatusNotStarted) to TaskFilterState(status = TaskStatus.NOT_STARTED),
                Triple("On Hold", summary.onHold, StatusOnHold) to TaskFilterState(status = TaskStatus.ON_HOLD),
                Triple("Blocked", summary.blocked, StatusBlocked) to TaskFilterState(status = TaskStatus.BLOCKED),
                Triple("Overdue", summary.overdue, StatusBlocked) to TaskFilterState(overdueOnly = true),
                Triple("Attention Req.", summary.attentionRequired, StatusPending) to TaskFilterState(attentionOnly = true)
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                cards.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { (meta, filter) ->
                            val (label, count, color) = meta
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onOpenTasksWithFilter(filter) },
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = count.toString(),
                                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = MonoFontFamily),
                                        color = color
                                    )
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // KRA 1–8 Clickable Cards
        item {
            SectionHeader(
                title = "KRA-Wise Progress (KRA 1–8)",
                subtitle = "Arithmetic average of distinct active tasks"
            )
        }

        if (kraStats.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No KRAs Loaded Yet",
                    message = "Once the PSO Super Admin imports the official KRA 1–8 dataset, all eight cards appear here automatically."
                )
            }
        } else {
            items(kraStats.chunked(2), key = { row -> row.joinToString("_") { it.kra.docId } }) { rowPair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowPair.forEach { stat ->
                        KraProgressCard(
                            stat = stat,
                            onClick = { onOpenTasksWithFilter(TaskFilterState(kraId = stat.kra.docId)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowPair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        // Appointment-Wise Dashboard
        item {
            SectionHeader(
                title = "Appointment-Wise Progress",
                subtitle = "Tap an appointment to view its assigned tasks"
            )
            Spacer(Modifier.height(10.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(appointmentStats, key = { it.appointment.docId }) { stat ->
                    Surface(
                        modifier = Modifier
                            .width(176.dp)
                            .clickable { onOpenTasksWithFilter(TaskFilterState(appointmentId = stat.appointment.docId)) },
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (stat.appointment.docId == user.appointmentId) GoldPrimary else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stat.appointment.abbreviation,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${stat.summary.total}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            DggoProgressBar(
                                percentage = stat.summary.overallProgress,
                                accentColor = if (stat.summary.overdue > 0) StatusBlocked else MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Done ${stat.summary.completed} · Active ${stat.summary.inProgress} · Overdue ${stat.summary.overdue}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Attention Required / Critical Tasks
        if (attentionTasks.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Attention Required",
                    subtitle = "Overdue, blocked, critical, or awaiting verification"
                )
            }
            items(attentionTasks, key = { "att_${it.taskId}" }) { task ->
                DashboardTaskRow(task = task, onClick = { onOpenTask(task.taskId) })
            }
        }

        // Recently Updated Tasks
        if (recentUpdated.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Recently Updated",
                    subtitle = "Latest synchronized progress across DGGO"
                )
            }
            items(recentUpdated, key = { "rec_${it.taskId}" }) { task ->
                DashboardTaskRow(task = task, onClick = { onOpenTask(task.taskId) })
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun KraProgressCard(
    stat: KraProgressStat,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = stat.kra.code,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Text(
                    text = "${stat.summary.total} tasks",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = stat.kra.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.height(36.dp)
            )
            DggoProgressBar(percentage = stat.summary.overallProgress)
            Text(
                text = if (stat.summary.total == 0) "No tasks currently assigned"
                else "Done ${stat.summary.completed} · Prog ${stat.summary.inProgress} · Blk ${stat.summary.blocked}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DashboardTaskRow(task: TaskItem, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    TaskIdBadge(task.taskId)
                    RagBadge(task.ragEnum)
                }
                StatusPill(task.statusEnum)
            }
            Text(
                text = task.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (task.activeTargetDate.isNotBlank()) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(task.activeTargetDate, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box(modifier = Modifier.weight(1f)) {
                    DggoProgressBar(percentage = task.progressInt)
                }
            }
        }
    }
}
