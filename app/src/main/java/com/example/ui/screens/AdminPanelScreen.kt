package com.example.ui.screens

import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ApplicationSettings
import com.example.data.Appointment
import com.example.data.AppointmentCategory
import com.example.data.ApprovalStatus
import com.example.data.AuditLog
import com.example.data.DeadlineExtension
import com.example.data.DeletedAccountRecord
import com.example.data.ExtensionStatus
import com.example.data.ExtractedTaskDraft
import com.example.data.Kra
import com.example.data.MessageRecord
import com.example.data.RegistrationApplication
import com.example.data.TaskItem
import com.example.data.UserDeletionRequest
import com.example.data.UserProfile
import com.example.data.UserRecordCheckResult
import com.example.data.UserRole
import com.example.data.formatTimestamp
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.MonoFontFamily
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.UUID

private enum class AdminSectionTab(val label: String) {
    USERS("User Management"),
    MESSAGING("Messaging & Alerts"),
    CREATE_IMPORT("Create & Import"),
    EXTENSIONS("Extensions"),
    APPOINTMENTS("Appointments"),
    KRAS("KRAs"),
    AUDIT("Audit Logs"),
    SETTINGS("Settings")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPanelScreen(
    currentAdminUid: String,
    users: List<UserProfile>,
    applications: List<RegistrationApplication>,
    deletionRequests: List<UserDeletionRequest>,
    deletedRecords: List<DeletedAccountRecord>,
    vacantAppointments: List<Appointment>,
    appointments: List<Appointment>,
    kras: List<Kra>,
    existingTasks: List<TaskItem>,
    extensions: List<DeadlineExtension>,
    auditLogs: List<AuditLog>,
    mySentMessages: List<MessageRecord>,
    settings: ApplicationSettings?,
    isBusy: Boolean,
    onBack: () -> Unit,
    onCreateTaskClick: () -> Unit,
    onUpdateUser: (UserProfile, ApprovalStatus, UserRole, Appointment, String) -> Unit,
    onEditUserInfo: (UserProfile, String, String, Appointment, UserRole) -> Unit,
    onDeactivateUser: (UserProfile, String, Boolean) -> Unit,
    onRemoveUserFromActive: (UserProfile, String) -> Unit,
    onReactivateUser: (UserProfile, String) -> Unit,
    onCheckUserRecords: (UserProfile, (UserRecordCheckResult) -> Unit) -> Unit,
    onRequestPermanentDelete: (UserProfile, String, UserRecordCheckResult) -> Unit,
    onApproveApplication: (RegistrationApplication, UserRole, Appointment) -> Unit,
    onRejectApplication: (RegistrationApplication, String) -> Unit,
    onSyncUserDirectory: () -> Unit,
    onOpenMessages: (MessagesTab) -> Unit,
    onDecideExtension: (DeadlineExtension, ExtensionStatus, String) -> Unit,
    onSaveAppointment: (id: String?, name: String, abbr: String, category: AppointmentCategory, sortOrder: Long, active: Boolean) -> Unit,
    onUpdateKra: (Kra, String, String) -> Unit,
    onPublishDrafts: (fileName: String, fileType: String, drafts: List<ExtractedTaskDraft>, onDone: () -> Unit) -> Unit,
    onSaveSettings: (version: String, date: String, apkUrl: String, webUrl: String, notes: String) -> Unit,
    onSeedOfficialData: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(AdminSectionTab.USERS) }
    var editingAppointment by remember { mutableStateOf<Appointment?>(null) }
    var showAddAppointment by remember { mutableStateOf(false) }

    // User Management filters
    var userListMode by remember { mutableStateOf(UserListMode.ACTIVE) }
    var userSearch by remember { mutableStateOf("") }
    var userRoleFilter by remember { mutableStateOf<UserRole?>(null) }
    var userApptFilter by remember { mutableStateOf<String?>(null) }

    var drafts by remember { mutableStateOf<List<ExtractedTaskDraft>>(emptyList()) }
    var importedFileName by remember { mutableStateOf("") }
    var importedFileType by remember { mutableStateOf("TXT") }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        var name = "import.txt"
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && idx >= 0) {
                name = cursor.getString(idx) ?: name
            }
        }
        val lines = mutableListOf<String>()
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BufferedReader(InputStreamReader(stream)).useLines { seq ->
                seq.take(200).forEach { raw ->
                    val cleaned = raw.trim()
                    if (cleaned.length >= 4) lines.add(cleaned)
                }
            }
        }
        val existingTitles = existingTasks.map { it.title.trim().lowercase() }.toSet()
        val parsed = lines.mapNotNull { line ->
            val firstCell = if (name.endsWith(".csv", ignoreCase = true)) {
                line.split(",").firstOrNull()?.trim()?.removeSurrounding("\"") ?: line
            } else line
            if (firstCell.length < 4 || firstCell.equals("title", ignoreCase = true)) return@mapNotNull null
            val isDup = existingTitles.contains(firstCell.lowercase())
            ExtractedTaskDraft(
                localId = UUID.randomUUID().toString(),
                kraId = kras.firstOrNull()?.docId ?: "kra_1",
                title = firstCell.take(120),
                description = line.take(500),
                possibleDuplicate = isDup,
                selected = !isDup
            )
        }
        importedFileName = name
        importedFileType = if (name.endsWith(".csv", ignoreCase = true)) "CSV" else "TXT"
        drafts = parsed
    }

    val activeSuperAdminCount = remember(users) { users.count { it.isSuperAdmin && it.isActiveApproved } }
    val pendingRegCount = remember(users, applications) {
        applications.count { it.statusEnum == ApprovalStatus.PENDING } +
            users.count { u -> u.approvalEnum == ApprovalStatus.PENDING && applications.none { it.userId == u.userId && it.statusEnum == ApprovalStatus.PENDING } }
    }
    val pendingExtsCount = remember(extensions) { extensions.count { it.statusEnum == ExtensionStatus.PENDING } }
    val accountActivityLogs = remember(auditLogs) {
        auditLogs.filter {
            it.actionType.startsWith("USER_") ||
                it.actionType.startsWith("REGISTRATION_") ||
                it.actionType.startsWith("OFFICIAL_INSTRUCTION_")
        }
    }

    val filteredUsers = remember(users, userListMode, userSearch, userRoleFilter, userApptFilter) {
        val q = userSearch.trim().lowercase()
        users.filter { u ->
            val matchesMode = when (userListMode) {
                UserListMode.ACTIVE -> u.isActiveApproved
                UserListMode.INACTIVE -> u.approvalEnum == ApprovalStatus.INACTIVE || (u.removedFromActiveList && u.approvalEnum != ApprovalStatus.DELETED)
                UserListMode.PENDING_REG -> u.approvalEnum == ApprovalStatus.PENDING
                UserListMode.DELETED -> u.approvalEnum == ApprovalStatus.DELETED
                else -> false
            }
            if (!matchesMode) return@filter false
            if (userRoleFilter != null && u.roleEnum != userRoleFilter) return@filter false
            if (userApptFilter != null && u.appointmentId != userApptFilter) return@filter false
            if (q.isNotBlank()) {
                val hit = u.fullName.lowercase().contains(q) ||
                    u.email.lowercase().contains(q) ||
                    u.appointmentAbbr.lowercase().contains(q) ||
                    u.appointmentId.lowercase().contains(q)
                if (!hit) return@filter false
            }
            true
        }.sortedBy { it.fullName.lowercase() }
    }

    val filteredApplications = remember(applications, userListMode, userSearch, userApptFilter) {
        val q = userSearch.trim().lowercase()
        applications.filter { app ->
            val matchesMode = when (userListMode) {
                UserListMode.PENDING_REG -> app.statusEnum == ApprovalStatus.PENDING
                UserListMode.REJECTED_APPS -> app.statusEnum == ApprovalStatus.REJECTED
                UserListMode.REG_HISTORY -> true
                else -> false
            }
            if (!matchesMode) return@filter false
            if (userApptFilter != null && app.appointmentId != userApptFilter) return@filter false
            if (q.isNotBlank()) {
                val hit = app.fullName.lowercase().contains(q) ||
                    app.email.lowercase().contains(q) ||
                    app.appointmentAbbr.lowercase().contains(q)
                if (!hit) return@filter false
            }
            true
        }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }

    val filteredDeletedRecords = remember(deletedRecords, deletionRequests, userSearch) {
        val q = userSearch.trim().lowercase()
        deletedRecords.filter { rec ->
            if (q.isBlank()) true
            else rec.displayName.lowercase().contains(q) ||
                rec.appointmentAbbr.lowercase().contains(q) ||
                rec.deletedByName.lowercase().contains(q)
        }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Super Admin Panel") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AdminSectionTab.entries) { tab ->
                        val label = when (tab) {
                            AdminSectionTab.USERS -> if (pendingRegCount > 0) "${tab.label} ($pendingRegCount)" else tab.label
                            AdminSectionTab.EXTENSIONS -> if (pendingExtsCount > 0) "${tab.label} ($pendingExtsCount)" else tab.label
                            else -> tab.label
                        }
                        FilterChip(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            label = { Text(label) },
                            modifier = Modifier.testTag("admin_tab_${tab.name.lowercase()}")
                        )
                    }
                }
            }

            when (selectedTab) {
                AdminSectionTab.USERS -> {
                    item {
                        UserManagementHeader(
                            users = users,
                            applications = applications,
                            deletedRecords = deletedRecords,
                            deletionRequests = deletionRequests,
                            activityCount = accountActivityLogs.size,
                            vacantAppointments = vacantAppointments,
                            listMode = userListMode,
                            searchQuery = userSearch,
                            roleFilter = userRoleFilter,
                            apptFilterId = userApptFilter,
                            appointments = appointments,
                            isBusy = isBusy,
                            onModeChange = { userListMode = it },
                            onSearchChange = { userSearch = it },
                            onRoleFilter = { userRoleFilter = it },
                            onApptFilter = { userApptFilter = it },
                            onSyncDirectory = onSyncUserDirectory
                        )
                    }
                    when (userListMode) {
                        UserListMode.ACTIVE, UserListMode.INACTIVE -> {
                            if (filteredUsers.isEmpty()) {
                                item {
                                    EmptyStateCard(
                                        title = if (userListMode == UserListMode.ACTIVE) "No Active Users Found" else "No Inactive Users",
                                        message = "Adjust search or filters to view matching DGGO accounts."
                                    )
                                }
                            } else {
                                items(filteredUsers, key = { it.userId.ifBlank { it.docId } }) { u ->
                                    ManagedUserCard(
                                        target = u,
                                        currentAdminUid = currentAdminUid,
                                        activeSuperAdminCount = activeSuperAdminCount,
                                        appointments = appointments,
                                        isBusy = isBusy,
                                        onApproveOrUpdate = onUpdateUser,
                                        onEditInfo = onEditUserInfo,
                                        onDeactivate = onDeactivateUser,
                                        onRemoveFromActive = onRemoveUserFromActive,
                                        onReactivate = onReactivateUser,
                                        onCheckRecords = onCheckUserRecords,
                                        onRequestPermanentDelete = onRequestPermanentDelete
                                    )
                                }
                            }
                        }

                        UserListMode.PENDING_REG -> {
                            val legacyPendingUsers = filteredUsers.filter { u ->
                                applications.none { it.userId == u.userId && it.statusEnum == ApprovalStatus.PENDING }
                            }
                            if (filteredApplications.isEmpty() && legacyPendingUsers.isEmpty()) {
                                item {
                                    EmptyStateCard(
                                        title = "No Pending Registrations",
                                        message = "New and resubmitted officer registration requests will appear here for DGGO or PSO approval."
                                    )
                                }
                            } else {
                                items(filteredApplications, key = { "app_${it.docId}" }) { app ->
                                    RegistrationApplicationCard(
                                        app = app,
                                        appointments = appointments,
                                        isBusy = isBusy,
                                        onApprove = onApproveApplication,
                                        onReject = onRejectApplication
                                    )
                                }
                                items(legacyPendingUsers, key = { "usr_${it.userId}" }) { u ->
                                    ManagedUserCard(
                                        target = u,
                                        currentAdminUid = currentAdminUid,
                                        activeSuperAdminCount = activeSuperAdminCount,
                                        appointments = appointments,
                                        isBusy = isBusy,
                                        onApproveOrUpdate = onUpdateUser,
                                        onEditInfo = onEditUserInfo,
                                        onDeactivate = onDeactivateUser,
                                        onRemoveFromActive = onRemoveUserFromActive,
                                        onReactivate = onReactivateUser,
                                        onCheckRecords = onCheckUserRecords,
                                        onRequestPermanentDelete = onRequestPermanentDelete
                                    )
                                }
                            }
                        }

                        UserListMode.REJECTED_APPS, UserListMode.REG_HISTORY -> {
                            if (filteredApplications.isEmpty()) {
                                item {
                                    EmptyStateCard(
                                        title = if (userListMode == UserListMode.REJECTED_APPS) "No Rejected Applications" else "No Registration History",
                                        message = "Submitted, approved, and rejected registration attempts are tracked here."
                                    )
                                }
                            } else {
                                items(filteredApplications, key = { "hist_${it.docId}" }) { app ->
                                    RegistrationApplicationCard(
                                        app = app,
                                        appointments = appointments,
                                        isBusy = isBusy,
                                        onApprove = onApproveApplication,
                                        onReject = onRejectApplication
                                    )
                                }
                            }
                        }

                        UserListMode.DELETED -> {
                            if (filteredDeletedRecords.isEmpty() && filteredUsers.isEmpty()) {
                                item {
                                    EmptyStateCard(
                                        title = "No Deleted Account Records",
                                        message = "Deleted accounts and their Firebase Auth removal status appear here for authorized DGGO and PSO audit review."
                                    )
                                }
                            } else {
                                items(filteredDeletedRecords, key = { "del_${it.docId}" }) { rec ->
                                    val matchingReq = deletionRequests.firstOrNull { it.targetUserId == rec.targetUserId }
                                    DeletedAccountRecordCard(record = rec, request = matchingReq)
                                }
                                items(filteredUsers, key = { "delusr_${it.userId}" }) { u ->
                                    ManagedUserCard(
                                        target = u,
                                        currentAdminUid = currentAdminUid,
                                        activeSuperAdminCount = activeSuperAdminCount,
                                        appointments = appointments,
                                        isBusy = isBusy,
                                        onApproveOrUpdate = onUpdateUser,
                                        onEditInfo = onEditUserInfo,
                                        onDeactivate = onDeactivateUser,
                                        onRemoveFromActive = onRemoveUserFromActive,
                                        onReactivate = onReactivateUser,
                                        onCheckRecords = onCheckUserRecords,
                                        onRequestPermanentDelete = onRequestPermanentDelete
                                    )
                                }
                            }
                        }

                        UserListMode.ACTIVITY -> {
                            if (accountActivityLogs.isEmpty()) {
                                item {
                                    EmptyStateCard(
                                        title = "No Account Activity Yet",
                                        message = "Approvals, rejections, resubmissions, deactivations, permanent deletion requests, and official instruction logs appear here."
                                    )
                                }
                            } else {
                                items(accountActivityLogs.take(100), key = { "act_${it.docId}" }) { log ->
                                    AdminAuditLogRow(log)
                                }
                            }
                        }
                    }
                }

                AdminSectionTab.MESSAGING -> {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Internal Communication Hub", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Send direct messages, group briefings, appointment-wide notices, or official all-user announcements. DGGO and PSO have equal authority and do not automatically read private third-party messages.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = { onOpenMessages(MessagesTab.NEW) },
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Mail, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(" Send Direct Message")
                                }
                                OutlinedButton(
                                    onClick = { onOpenMessages(MessagesTab.GROUP) },
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(" Group / Appointment Message")
                                }
                                OutlinedButton(
                                    onClick = { onOpenMessages(MessagesTab.ANNOUNCEMENTS) },
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text(" Send All-User Announcement")
                                }
                            }
                        }
                    }

                    item {
                        Text("Your Sent Message History (${mySentMessages.size})", style = MaterialTheme.typography.titleSmall)
                    }
                    if (mySentMessages.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No Sent Messages Yet",
                                message = "Messages and announcements you send will appear here."
                            )
                        }
                    } else {
                        items(mySentMessages.take(25), key = { it.docId.ifBlank { it.hashCode().toString() } }) { msg ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${msg.typeEnum.label.uppercase()} · ${msg.recipientUids.size} recipient(s)", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = MaterialTheme.colorScheme.primary)
                                        Text(formatTimestamp(msg.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(msg.subject, style = MaterialTheme.typography.titleSmall)
                                    Text(msg.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                }
                            }
                        }
                    }
                }

                AdminSectionTab.CREATE_IMPORT -> {
                    item {
                        AdminCreateAndImportSection(
                            kras = kras,
                            appointments = appointments,
                            drafts = drafts,
                            importedFileName = importedFileName,
                            isBusy = isBusy,
                            onCreateTaskClick = onCreateTaskClick,
                            onPickDocumentClick = {
                                filePicker.launch(arrayOf("text/plain", "text/csv", "text/comma-separated-values"))
                            },
                            onUpdateDraft = { idx, updated ->
                                drafts = drafts.toMutableList().also { it[idx] = updated }
                            },
                            onClearDrafts = { drafts = emptyList() },
                            onPublishDrafts = {
                                onPublishDrafts(importedFileName, importedFileType, drafts) {
                                    drafts = emptyList()
                                }
                            }
                        )
                    }
                }

                AdminSectionTab.EXTENSIONS -> {
                    val sortedExts = extensions.sortedWith(
                        compareBy<DeadlineExtension> { if (it.statusEnum == ExtensionStatus.PENDING) 0 else 1 }
                            .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    )
                    if (sortedExts.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No Extension Requests",
                                message = "Deadline extension requests submitted by officers will appear here for review."
                            )
                        }
                    } else {
                        items(sortedExts, key = { it.docId.ifBlank { it.hashCode().toString() } }) { ext ->
                            AdminExtensionCard(
                                ext = ext,
                                isBusy = isBusy,
                                onDecide = onDecideExtension
                            )
                        }
                    }
                }

                AdminSectionTab.APPOINTMENTS -> {
                    item {
                        Button(
                            onClick = { showAddAppointment = true },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_add_appointment_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Text(" Add Official Appointment")
                        }
                    }
                    items(appointments.sortedBy { it.sortOrder }, key = { it.docId }) { appt ->
                        AdminAppointmentRow(
                            appt = appt,
                            onEdit = { editingAppointment = appt },
                            onToggleActive = { active ->
                                onSaveAppointment(appt.docId, appt.name, appt.abbreviation, appt.categoryEnum, appt.sortOrder, active)
                            }
                        )
                    }
                }

                AdminSectionTab.KRAS -> {
                    items(kras.sortedBy { it.kraNumber }, key = { it.docId }) { kra ->
                        AdminKraCard(kra = kra, onSaveKra = onUpdateKra)
                    }
                }

                AdminSectionTab.AUDIT -> {
                    if (auditLogs.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No Audit Entries",
                                message = "Immutable records of registrations, edits, deactivations, deletions, completions, extensions, and messages appear here."
                            )
                        }
                    } else {
                        items(auditLogs.take(150), key = { it.docId.ifBlank { it.hashCode().toString() } }) { log ->
                            AdminAuditLogRow(log)
                        }
                    }
                }

                AdminSectionTab.SETTINGS -> {
                    item {
                        AdminSettingsSection(
                            settings = settings,
                            isBusy = isBusy,
                            onSaveSettings = onSaveSettings,
                            onSeedOfficialData = onSeedOfficialData
                        )
                    }
                }
            }
        }
    }

    if (showAddAppointment || editingAppointment != null) {
        AdminAppointmentDialog(
            existing = editingAppointment,
            defaultSortOrder = (appointments.maxOfOrNull { it.sortOrder } ?: 0L) + 1L,
            onDismiss = {
                showAddAppointment = false
                editingAppointment = null
            },
            onSave = { id, name, abbr, category, sortOrder, active ->
                onSaveAppointment(id, name, abbr, category, sortOrder, active)
                showAddAppointment = false
                editingAppointment = null
            }
        )
    }
}
