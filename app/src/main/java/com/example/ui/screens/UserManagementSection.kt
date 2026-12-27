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
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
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
import com.example.data.Appointment
import com.example.data.ApprovalStatus
import com.example.data.DeletedAccountRecord
import com.example.data.OfficialKraSeedData
import com.example.data.RegistrationApplication
import com.example.data.UserDeletionRequest
import com.example.data.UserProfile
import com.example.data.UserRecordCheckResult
import com.example.data.UserRole
import com.example.data.formatTimestamp
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusBlocked
import com.example.ui.theme.StatusCompleted
import com.example.ui.theme.StatusPending

enum class UserListMode(val label: String) {
    ACTIVE("Active Users"),
    PENDING_REG("Pending Registrations"),
    REJECTED_APPS("Rejected Applications"),
    INACTIVE("Inactive / Removed"),
    DELETED("Deleted Records"),
    REG_HISTORY("Registration History"),
    ACTIVITY("Activity History")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UserManagementHeader(
    users: List<UserProfile>,
    applications: List<RegistrationApplication>,
    deletedRecords: List<DeletedAccountRecord>,
    deletionRequests: List<UserDeletionRequest>,
    activityCount: Int,
    vacantAppointments: List<Appointment>,
    listMode: UserListMode,
    searchQuery: String,
    roleFilter: UserRole?,
    apptFilterId: String?,
    appointments: List<Appointment>,
    isBusy: Boolean,
    onModeChange: (UserListMode) -> Unit,
    onSearchChange: (String) -> Unit,
    onRoleFilter: (UserRole?) -> Unit,
    onApptFilter: (String?) -> Unit,
    onSyncDirectory: () -> Unit
) {
    val activeCount = users.count { it.isActiveApproved }
    val pendingRegCount = applications.count { it.statusEnum == ApprovalStatus.PENDING } +
        users.count { u -> u.approvalEnum == ApprovalStatus.PENDING && applications.none { it.userId == u.userId && it.statusEnum == ApprovalStatus.PENDING } }
    val rejectedCount = applications.count { it.statusEnum == ApprovalStatus.REJECTED }
    val inactiveCount = users.count { it.approvalEnum == ApprovalStatus.INACTIVE || (it.removedFromActiveList && it.approvalEnum != ApprovalStatus.DELETED) }
    val deletedCount = maxOf(deletedRecords.size, deletionRequests.size, users.count { it.approvalEnum == ApprovalStatus.DELETED })

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (vacantAppointments.isNotEmpty()) {
            Surface(
                color = StatusPending.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, StatusPending.copy(alpha = 0.5f)),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = StatusPending, modifier = Modifier.size(18.dp))
                    Column {
                        Text("Vacant Appointments Alert", style = MaterialTheme.typography.labelLarge, color = StatusPending)
                        Text(
                            "No active assigned officer for: ${vacantAppointments.joinToString(", ") { it.abbreviation }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "USER & REGISTRATION MANAGEMENT",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            TextButton(enabled = !isBusy, onClick = onSyncDirectory) {
                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(" Sync")
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            UserListMode.entries.forEach { mode ->
                val countSuffix = when (mode) {
                    UserListMode.ACTIVE -> " ($activeCount)"
                    UserListMode.PENDING_REG -> " ($pendingRegCount)"
                    UserListMode.REJECTED_APPS -> " ($rejectedCount)"
                    UserListMode.INACTIVE -> " ($inactiveCount)"
                    UserListMode.DELETED -> " ($deletedCount)"
                    UserListMode.REG_HISTORY -> " (${applications.size})"
                    UserListMode.ACTIVITY -> " ($activityCount)"
                }
                FilterChip(
                    selected = listMode == mode,
                    onClick = { onModeChange(mode) },
                    label = { Text(mode.label + countSuffix) },
                    modifier = Modifier.testTag("user_mode_${mode.name.lowercase()}")
                )
            }
        }

        if (listMode != UserListMode.ACTIVITY) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search name, email, or appointment...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("user_mgmt_search_input")
            )
        }

        if (listMode == UserListMode.ACTIVE || listMode == UserListMode.INACTIVE) {
            Text("Filter by Role", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                UserRole.entries.forEach { role ->
                    FilterChip(
                        selected = roleFilter == role,
                        onClick = { onRoleFilter(if (roleFilter == role) null else role) },
                        label = { Text(role.label) }
                    )
                }
            }
        }

        if (appointments.isNotEmpty() && listMode != UserListMode.ACTIVITY && listMode != UserListMode.DELETED) {
            var showAppts by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val activeApptLabel = appointments.firstOrNull { it.docId == apptFilterId }?.abbreviation ?: "All"
                Text("Appointment Filter: $activeApptLabel", style = MaterialTheme.typography.labelMedium)
                TextButton(onClick = { showAppts = !showAppts }) {
                    Text(if (showAppts) "Hide" else "Choose")
                }
            }
            if (showAppts) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = apptFilterId == null, onClick = { onApptFilter(null) }, label = { Text("All") })
                    appointments.forEach { appt ->
                        FilterChip(
                            selected = apptFilterId == appt.docId,
                            onClick = { onApptFilter(if (apptFilterId == appt.docId) null else appt.docId) },
                            label = { Text(appt.abbreviation) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RegistrationApplicationCard(
    app: RegistrationApplication,
    appointments: List<Appointment>,
    isBusy: Boolean,
    onApprove: (RegistrationApplication, UserRole, Appointment) -> Unit,
    onReject: (RegistrationApplication, String) -> Unit
) {
    var showApproveDialog by remember { mutableStateOf(false) }
    var showRejectDialog by remember { mutableStateOf(false) }

    val statusColor = when (app.statusEnum) {
        ApprovalStatus.APPROVED -> StatusCompleted
        ApprovalStatus.PENDING -> StatusPending
        ApprovalStatus.REJECTED -> StatusBlocked
        ApprovalStatus.INACTIVE -> Color(0xFF64748B)
        ApprovalStatus.DELETED -> Color(0xFF991B1B)
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (app.statusEnum == ApprovalStatus.PENDING) StatusPending.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(app.fullName, style = MaterialTheme.typography.titleMedium)
                    Text(app.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Surface(color = statusColor.copy(alpha = 0.14f), shape = RoundedCornerShape(99.dp)) {
                    Text(
                        app.statusEnum.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        app.appointmentAbbr.ifBlank { app.appointmentId },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        "Attempt #${app.attemptNumber}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                if (app.isResubmission) {
                    Surface(color = StatusPending.copy(alpha = 0.18f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            "RESUBMISSION",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = StatusPending,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (app.contactNumber.isNotBlank()) {
                Text("Contact: ${app.contactNumber}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                "Submitted: ${formatTimestamp(app.createdAt)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (app.reviewedByName.isNotBlank() || app.reviewedAt != null) {
                Text(
                    "Reviewed by ${app.reviewedByName} (${app.reviewedByAbbr}) · ${formatTimestamp(app.reviewedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (app.rejectionReason.isNotBlank()) {
                Surface(
                    color = StatusBlocked.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Rejection Remarks: ${app.rejectionReason}",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusBlocked,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            if (app.statusEnum == ApprovalStatus.PENDING) {
                HorizontalDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        enabled = !isBusy,
                        onClick = { showApproveDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = StatusCompleted, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("approve_app_${app.docId}")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" Approve")
                    }
                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = { showRejectDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("reject_app_${app.docId}")
                    ) {
                        Text("Reject", color = StatusBlocked)
                    }
                }
                Text(
                    "Note: Rejecting a pending application does not permanently block the applicant from re-applying.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showApproveDialog) {
        var role by remember { mutableStateOf(UserRole.STAFF_OFFICER) }
        var selectedAppt by remember {
            mutableStateOf(
                appointments.firstOrNull { it.docId == app.appointmentId }
                    ?: appointments.firstOrNull { it.active }
                    ?: appointments.firstOrNull()
            )
        }
        AlertDialog(
            onDismissRequest = { showApproveDialog = false },
            title = { Text("Approve ${app.fullName}") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        "Assign system role and confirm appointment before granting access.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("System Role", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UserRole.entries.forEach { r ->
                            FilterChip(selected = role == r, onClick = { role = r }, label = { Text(r.label) })
                        }
                    }
                    Text("Appointment", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        appointments.filter { it.active }.forEach { a ->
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
                    colors = ButtonDefaults.buttonColors(containerColor = StatusCompleted, contentColor = Color.White),
                    onClick = {
                        selectedAppt?.let { onApprove(app, role, it) }
                        showApproveDialog = false
                    }
                ) { Text("Confirm Approve") }
            },
            dismissButton = { TextButton(onClick = { showApproveDialog = false }) { Text("Cancel") } }
        )
    }

    if (showRejectDialog) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRejectDialog = false },
            title = { Text("Reject Application?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Rejecting ${app.fullName} (${app.email}) denies access for this attempt only. They may correct their details and submit a new registration application.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Rejection Remarks (Optional)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = StatusBlocked, contentColor = Color.White),
                    onClick = {
                        onReject(app, reason)
                        showRejectDialog = false
                    }
                ) { Text("Confirm Reject") }
            },
            dismissButton = { TextButton(onClick = { showRejectDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
internal fun DeletedAccountRecordCard(
    record: DeletedAccountRecord,
    request: UserDeletionRequest?
) {
    val effectiveStatus = request?.status ?: record.deletionStatus
    val statusColor = when (effectiveStatus.uppercase()) {
        "COMPLETED" -> StatusCompleted
        "PARTIAL", "PENDING", "PENDING_AUTH_DELETION" -> StatusPending
        "FAILED" -> StatusBlocked
        else -> Color(0xFF64748B)
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Color(0xFF991B1B).copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${record.displayName} (${record.appointmentAbbr.ifBlank { "Officer" }})",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
                Surface(color = statusColor.copy(alpha = 0.14f), shape = RoundedCornerShape(99.dp)) {
                    Text(
                        effectiveStatus.replace('_', ' '),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                "Deleted by ${record.deletedByName} (${record.deletedByAbbr}) · ${formatTimestamp(record.createdAt)} · Previous role: ${record.previousRole}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Auth deleted: ${if (request?.authDeleted == true) "Yes (email released)" else "Pending / Requires Cloud Function"}",
                style = MaterialTheme.typography.labelSmall,
                color = if (request?.authDeleted == true) StatusCompleted else StatusPending
            )
            if (record.erasedSummary.isNotBlank()) {
                Text("Personal data erased: ${record.erasedSummary}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (record.retainedSummary.isNotBlank()) {
                Text("Official records: ${record.retainedSummary}", style = MaterialTheme.typography.bodySmall)
            }
            if (!request?.errorNote.isNullOrBlank()) {
                Text("Status note: ${request?.errorNote}", style = MaterialTheme.typography.bodySmall, color = StatusBlocked)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ManagedUserCard(
    target: UserProfile,
    currentAdminUid: String,
    activeSuperAdminCount: Int,
    appointments: List<Appointment>,
    isBusy: Boolean,
    onApproveOrUpdate: (UserProfile, ApprovalStatus, UserRole, Appointment, String) -> Unit,
    onEditInfo: (UserProfile, String, String, Appointment, UserRole) -> Unit,
    onDeactivate: (UserProfile, String, Boolean) -> Unit,
    onRemoveFromActive: (UserProfile, String) -> Unit,
    onReactivate: (UserProfile, String) -> Unit,
    onCheckRecords: (UserProfile, (UserRecordCheckResult) -> Unit) -> Unit,
    onRequestPermanentDelete: (UserProfile, String, UserRecordCheckResult) -> Unit
) {
    val isSelf = target.userId == currentAdminUid
    val isBootstrap = target.email.equals(OfficialKraSeedData.BOOTSTRAP_PSO_EMAIL, ignoreCase = true)
    val isLastSuperAdmin = target.isSuperAdmin && activeSuperAdminCount <= 1

    var showProfileDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showRejectDialog by remember { mutableStateOf(false) }
    var showDeactivateDialog by remember { mutableStateOf(false) }
    var showRemoveDialog by remember { mutableStateOf(false) }
    var showReactivateDialog by remember { mutableStateOf(false) }
    var recordCheckState by remember { mutableStateOf<UserRecordCheckResult?>(null) }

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
        border = BorderStroke(
            1.dp,
            when (target.approvalEnum) {
                ApprovalStatus.PENDING -> StatusPending.copy(alpha = 0.5f)
                ApprovalStatus.INACTIVE -> StatusBlocked.copy(alpha = 0.35f)
                ApprovalStatus.DELETED -> Color(0xFF991B1B).copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${target.fullName}${if (isSelf) " (You)" else ""}",
                        style = MaterialTheme.typography.titleMedium
                    )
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

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                if (target.removedFromActiveList && target.approvalEnum != ApprovalStatus.DELETED) {
                    Surface(color = StatusBlocked.copy(alpha = 0.12f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            "REMOVED FROM ACTIVE LIST",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusBlocked,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Text(
                "Registered: ${formatTimestamp(target.createdAt)} · Last Login: ${if (target.lastLoginAt != null) formatTimestamp(target.lastLoginAt) else "Not recorded"}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (target.approvalEnum == ApprovalStatus.INACTIVE || target.approvalEnum == ApprovalStatus.DELETED) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "${if (target.approvalEnum == ApprovalStatus.DELETED) "Deleted" else "Deactivated"} by ${target.deactivatedByAbbr.ifBlank { target.deactivatedByName.ifBlank { "Admin" } }} · ${formatTimestamp(target.deactivatedAt)}",
                            style = MaterialTheme.typography.labelSmall
                        )
                        if (target.deactivationReason.isNotBlank()) {
                            Text("Reason: ${target.deactivationReason}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            HorizontalDivider()

            // Primary profile / edit / pending / reactivate / deactivate actions
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { showProfileDialog = true }, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(" View")
                }
                if (target.approvalEnum != ApprovalStatus.DELETED) {
                    OutlinedButton(enabled = !isBusy, onClick = { showEditDialog = true }, modifier = Modifier.height(48.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" Edit")
                    }
                }

                if (target.approvalEnum == ApprovalStatus.PENDING) {
                    Button(
                        enabled = !isBusy,
                        onClick = {
                            val appt = appointments.firstOrNull { it.docId == target.appointmentId } ?: appointments.firstOrNull()
                            if (appt != null) {
                                onApproveOrUpdate(target, ApprovalStatus.APPROVED, target.roleEnum, appt, "")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StatusCompleted, contentColor = Color.White),
                        modifier = Modifier.height(48.dp)
                    ) { Text("Approve") }
                    OutlinedButton(enabled = !isBusy, onClick = { showRejectDialog = true }, modifier = Modifier.height(48.dp)) {
                        Text("Reject", color = StatusBlocked)
                    }
                }

                if (target.approvalEnum == ApprovalStatus.INACTIVE) {
                    Button(
                        enabled = !isBusy,
                        onClick = { showReactivateDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = StatusCompleted, contentColor = Color.White),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" Reactivate")
                    }
                } else if (target.approvalEnum == ApprovalStatus.APPROVED && !isSelf && !isBootstrap) {
                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = { showDeactivateDialog = true },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("deactivate_user_${target.userId}")
                    ) {
                        Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp), tint = StatusPending)
                        Text(" Deactivate", color = StatusPending)
                    }
                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = { showRemoveDialog = true },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("remove_user_${target.userId}")
                    ) {
                        Icon(Icons.Rounded.PersonOff, contentDescription = null, modifier = Modifier.size(16.dp), tint = StatusBlocked)
                        Text(" Remove", color = StatusBlocked)
                    }
                }
            }

            // Visually separated Permanent Delete zone (DGGO & PSO equal authority, strict safeguards)
            if (target.approvalEnum != ApprovalStatus.DELETED && !isSelf && !isBootstrap && !isLastSuperAdmin) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF991B1B).copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, Color(0xFF991B1B).copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Danger Zone",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFF991B1B)
                            )
                            Text(
                                "Separate from Reject / Remove. Requires typing DELETE.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            enabled = !isBusy,
                            border = BorderStroke(1.dp, Color(0xFF991B1B).copy(alpha = 0.6f)),
                            onClick = {
                                onCheckRecords(target) { check -> recordCheckState = check }
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("delete_user_${target.userId}")
                        ) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF991B1B))
                            Text(" Permanent Delete", color = Color(0xFF991B1B), maxLines = 1)
                        }
                    }
                }
            } else if (target.approvalEnum != ApprovalStatus.DELETED && (isSelf || isBootstrap || isLastSuperAdmin)) {
                Text(
                    when {
                        isSelf -> "Protected: You cannot deactivate or permanently delete your own account."
                        isBootstrap -> "Protected: Primary bootstrap PSO administrator cannot be permanently deleted."
                        else -> "Protected: Cannot delete the last remaining active SUPER_ADMIN."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showProfileDialog) {
        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            title = { Text(target.fullName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text("UID: ${target.userId}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily))
                    Text("Email: ${target.email}", style = MaterialTheme.typography.bodyMedium)
                    Text("Appointment: ${target.appointmentAbbr} (${target.appointmentId})", style = MaterialTheme.typography.bodyMedium)
                    Text("System Role: ${target.roleEnum.label}", style = MaterialTheme.typography.bodyMedium)
                    Text("Account Status: ${target.approvalEnum.label}", style = MaterialTheme.typography.bodyMedium)
                    Text("Contact: ${target.contactNumber.ifBlank { "Not provided" }}", style = MaterialTheme.typography.bodyMedium)
                    Text("Registered: ${formatTimestamp(target.createdAt)}", style = MaterialTheme.typography.bodySmall)
                    Text("Last Login: ${if (target.lastLoginAt != null) formatTimestamp(target.lastLoginAt) else "Not recorded"}", style = MaterialTheme.typography.bodySmall)
                    if (target.approvedBy.isNotBlank()) Text("Approved by: ${target.approvedBy}", style = MaterialTheme.typography.bodySmall)
                    if (target.deactivationReason.isNotBlank()) Text("Deactivation / Deletion Note: ${target.deactivationReason}", style = MaterialTheme.typography.bodySmall, color = StatusBlocked)
                }
            },
            confirmButton = { TextButton(onClick = { showProfileDialog = false }) { Text("Close") } }
        )
    }

    if (showEditDialog) {
        var name by remember { mutableStateOf(target.fullName) }
        var contact by remember { mutableStateOf(target.contactNumber) }
        var role by remember { mutableStateOf(target.roleEnum) }
        var selectedAppt by remember { mutableStateOf(appointments.firstOrNull { it.docId == target.appointmentId } ?: appointments.firstOrNull()) }

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit User · ${target.fullName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name *") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = contact, onValueChange = { contact = it }, label = { Text("Contact Number") }, modifier = Modifier.fillMaxWidth())
                    Text("System Role (DGGO / PSO are equal SUPER_ADMIN)", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UserRole.entries.forEach { r ->
                            FilterChip(selected = role == r, onClick = { role = r }, label = { Text(r.label) })
                        }
                    }
                    Text("Appointment", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        appointments.forEach { a ->
                            FilterChip(selected = selectedAppt?.docId == a.docId, onClick = { selectedAppt = a }, label = { Text(a.abbreviation) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = name.trim().length >= 2 && selectedAppt != null,
                    onClick = {
                        selectedAppt?.let { onEditInfo(target, name, contact, it, role) }
                        showEditDialog = false
                    }
                ) { Text("Save Changes") }
            },
            dismissButton = { TextButton(onClick = { showEditDialog = false }) { Text("Cancel") } }
        )
    }

    if (showRejectDialog) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRejectDialog = false },
            title = { Text("Reject ${target.fullName}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Rejected users are not permanently blocked and may submit a new registration application.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Rejection Reason (Optional)") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = StatusBlocked, contentColor = Color.White),
                    onClick = {
                        val appt = appointments.firstOrNull { it.docId == target.appointmentId }
                            ?: Appointment(docId = target.appointmentId, abbreviation = target.appointmentAbbr, name = target.appointmentAbbr)
                        onApproveOrUpdate(target, ApprovalStatus.REJECTED, target.roleEnum, appt, reason)
                        showRejectDialog = false
                    }
                ) { Text("Confirm Reject") }
            },
            dismissButton = { TextButton(onClick = { showRejectDialog = false }) { Text("Cancel") } }
        )
    }

    if (showDeactivateDialog) {
        var reason by remember { mutableStateOf("") }
        var removeActive by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showDeactivateDialog = false },
            title = { Text("Deactivate ${target.fullName}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Access to DGGO Task Manager will be revoked immediately. All historical tasks, progress history, feedback, and audit logs remain preserved permanently. Full Firebase Auth login revocation executes via the Cloud Function.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason for Deactivation (Optional)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Remove from active user list", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = removeActive, onCheckedChange = { removeActive = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = StatusPending, contentColor = Color.White),
                    onClick = {
                        onDeactivate(target, reason, removeActive)
                        showDeactivateDialog = false
                    }
                ) { Text("Deactivate User") }
            },
            dismissButton = { TextButton(onClick = { showDeactivateDialog = false }) { Text("Cancel") } }
        )
    }

    if (showRemoveDialog) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRemoveDialog = false },
            title = { Text("Remove from Active List?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "This marks ${target.fullName} as INACTIVE and removes them from active appointment membership and messaging recipient lists while preserving all official history.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason (Optional)") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = StatusBlocked, contentColor = Color.White),
                    onClick = {
                        onRemoveFromActive(target, reason)
                        showRemoveDialog = false
                    }
                ) { Text("Remove User") }
            },
            dismissButton = { TextButton(onClick = { showRemoveDialog = false }) { Text("Cancel") } }
        )
    }

    if (showReactivateDialog) {
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReactivateDialog = false },
            title = { Text("Reactivate ${target.fullName}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val targetRestore = target.previousApprovalStatus.ifBlank { ApprovalStatus.APPROVED.name }
                    Text("Account will be restored to its previous approval status ($targetRestore).", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note (Optional)") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = StatusCompleted, contentColor = Color.White),
                    onClick = {
                        onReactivate(target, note)
                        showReactivateDialog = false
                    }
                ) { Text("Reactivate") }
            },
            dismissButton = { TextButton(onClick = { showReactivateDialog = false }) { Text("Cancel") } }
        )
    }

    recordCheckState?.let { check ->
        var confirmText by remember { mutableStateOf("") }
        val isConfirmed = confirmText == "DELETE"
        AlertDialog(
            onDismissRequest = { recordCheckState = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = Color(0xFF991B1B))
                    Text("Permanent Delete Safeguard")
                }
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Surface(
                        color = Color(0xFF991B1B).copy(alpha = 0.08f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Target Account:", style = MaterialTheme.typography.labelSmall, color = Color(0xFF991B1B))
                            Text(target.fullName, style = MaterialTheme.typography.titleSmall)
                            Text(target.email, style = MaterialTheme.typography.bodySmall)
                            Text("Appointment: ${target.appointmentAbbr} · Role: ${target.roleEnum.label}", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    Text(
                        "What will be erased:",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        "• Access revoked immediately and status set to DELETED.\n• Active directory entry and contact number removed.\n• Full Firebase Auth login deletion, device token wipe, and email release for fresh re-registration are queued for execution by the Cloud Function.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (check.hasHistoricalRecords) {
                        Text("Official records preserved for audit integrity:", style = MaterialTheme.typography.labelLarge, color = StatusPending)
                        check.recordBreakdown.forEach { line ->
                            Text("• $line", style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            "Note: Because official records exist, this action does NOT claim full erasure of organizational history. A minimal audit record is retained.",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusPending
                        )
                    } else {
                        Text(
                            "No historical task, progress, feedback, extension, document, audit, or message records were detected.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusCompleted
                        )
                    }

                    OutlinedTextField(
                        value = confirmText,
                        onValueChange = { confirmText = it },
                        label = { Text("Type exact word DELETE to confirm") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("permanent_delete_confirm_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = isConfirmed,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF991B1B), contentColor = Color.White),
                    onClick = {
                        onRequestPermanentDelete(target, confirmText, check)
                        recordCheckState = null
                    },
                    modifier = Modifier.testTag("confirm_permanent_delete_button")
                ) { Text("Confirm Permanent Delete") }
            },
            dismissButton = {
                TextButton(onClick = { recordCheckState = null }) { Text("Cancel") }
            }
        )
    }
}
