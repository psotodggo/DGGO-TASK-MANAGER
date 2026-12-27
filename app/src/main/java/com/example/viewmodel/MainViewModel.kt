package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppNotification
import com.example.data.ApplicationSettings
import com.example.data.Appointment
import com.example.data.AppointmentCategory
import com.example.data.AppointmentProgressStat
import com.example.data.ApprovalStatus
import com.example.data.AuditLog
import com.example.data.Conversation
import com.example.data.ConversationUserState
import com.example.data.DashboardSummary
import com.example.data.DeadlineExtension
import com.example.data.DeletedAccountRecord
import com.example.data.DggoAdminRepository
import com.example.data.DggoMessagingRepository
import com.example.data.DggoOfficialInstructionRepository
import com.example.data.DggoRepository
import com.example.data.ExtensionStatus
import com.example.data.ExtractedTaskDraft
import com.example.data.FeedbackItem
import com.example.data.ImportBatch
import com.example.data.Kra
import com.example.data.KraProgressStat
import com.example.data.MessageAttachment
import com.example.data.MessageNotification
import com.example.data.MessageRecipient
import com.example.data.MessageRecord
import com.example.data.MessageType
import com.example.data.NotificationPreferences
import com.example.data.OfficialInstructionBundle
import com.example.data.OfficialKraSeedData
import com.example.data.OperationType
import com.example.data.PendingAttachment
import com.example.data.ProgressHistory
import com.example.data.PushRegistrationStatus
import com.example.data.RagStatus
import com.example.data.RegistrationApplication
import com.example.data.TaskFilterState
import com.example.data.TaskItem
import com.example.data.TaskOfficialInstruction
import com.example.data.TaskPriority
import com.example.data.TaskStatus
import com.example.data.TestNotificationRequest
import com.example.data.ThemePreferenceStore
import com.example.data.UiState
import com.example.data.UploadedDocument
import com.example.data.UserDeletionRequest
import com.example.data.UserDevice
import com.example.data.UserDirectoryEntry
import com.example.data.UserProfile
import com.example.data.UserRecordCheckResult
import com.example.data.UserRole
import com.example.data.computeSummary
import com.example.data.friendlyFirestoreMessage
import com.example.data.handleFirestoreError
import com.example.notifications.DggoNotificationRepository
import com.example.ui.theme.ThemeMode
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TaskDetailBundle(
    val history: List<ProgressHistory> = emptyList(),
    val feedback: List<FeedbackItem> = emptyList(),
    val extensions: List<DeadlineExtension> = emptyList(),
    val documents: List<UploadedDocument> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    val repository: DggoRepository,
    val adminRepository: DggoAdminRepository,
    val messagingRepository: DggoMessagingRepository,
    val notificationRepository: DggoNotificationRepository,
    val instructionRepository: DggoOfficialInstructionRepository,
    private val themeStore: ThemePreferenceStore,
    val currentUserId: String,
    val currentUserEmail: String
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _taskFilter = MutableStateFlow(TaskFilterState())
    val taskFilter: StateFlow<TaskFilterState> = _taskFilter.asStateFlow()

    private val _selectedTaskId = MutableStateFlow<String?>(null)
    val selectedTaskId: StateFlow<String?> = _selectedTaskId.asStateFlow()

    private val _localThemeMode = MutableStateFlow(ThemeMode.SYSTEM)

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catchFirestore("users/$currentUserId", OperationType.GET)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val themeMode: StateFlow<ThemeMode> = combine(
        userProfileState,
        _localThemeMode
    ) { profileState, local ->
        val remote = (profileState as? UiState.Success)?.data?.themeMode
        if (!remote.isNullOrBlank()) ThemeMode.fromRaw(remote) else local
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ThemeMode.SYSTEM)

    val appointments: StateFlow<List<Appointment>> =
        repository.observeAppointments()
            .catchEmpty("appointments")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val settings: StateFlow<ApplicationSettings?> =
        repository.observeSettings()
            .catchNull("applicationSettings/global")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    // Only subscribe to protected organizational data once user profile is APPROVED & active
    private val isApprovedFlow: Flow<Boolean> = userProfileState.map { state ->
        (state as? UiState.Success)?.data?.isActiveApproved == true
    }

    private val isSuperAdminFlow: Flow<Boolean> = userProfileState.map { state ->
        (state as? UiState.Success)?.data?.isSuperAdmin == true
    }

    val kras: StateFlow<List<Kra>> = isApprovedFlow.flatMapLatest { approved ->
        if (!approved) flowOf(emptyList()) else repository.observeKras().catchEmpty("kras")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val tasksState: StateFlow<UiState<List<TaskItem>>> = isApprovedFlow.flatMapLatest { approved ->
        if (!approved) flowOf(UiState.Success(emptyList()))
        else repository.observeTasks()
            .map<List<TaskItem>, UiState<List<TaskItem>>> { UiState.Success(it) }
            .catchFirestore("tasks", OperationType.LIST)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val allTasks: StateFlow<List<TaskItem>> = tasksState.map {
        (it as? UiState.Success)?.data ?: emptyList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allExtensions: StateFlow<List<DeadlineExtension>> = isApprovedFlow.flatMapLatest { approved ->
        if (!approved) flowOf(emptyList())
        else repository.observeAllExtensions().catchEmpty("deadlineExtensions")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val notifications: StateFlow<List<AppNotification>> =
        repository.observeNotifications(currentUserId)
            .catchEmpty("notifications")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val unreadNotificationCount: StateFlow<Int> = notifications.map { list ->
        list.count { !it.readFlag }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    // Super Admin only streams
    val allUsers: StateFlow<List<UserProfile>> = isSuperAdminFlow.flatMapLatest { admin ->
        if (!admin) flowOf(emptyList())
        else adminRepository.observeAllUsers().catchEmpty("users")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val auditLogs: StateFlow<List<AuditLog>> = isSuperAdminFlow.flatMapLatest { admin ->
        if (!admin) flowOf(emptyList())
        else adminRepository.observeAuditLogs().catchEmpty("auditLogs")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val importBatches: StateFlow<List<ImportBatch>> = isSuperAdminFlow.flatMapLatest { admin ->
        if (!admin) flowOf(emptyList())
        else adminRepository.observeImportBatches().catchEmpty("importBatches")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val myRegistrationApplications: StateFlow<List<RegistrationApplication>> =
        repository.observeMyRegistrationApplications(currentUserId)
            .catchEmpty("registrationApplications/mine")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allRegistrationApplications: StateFlow<List<RegistrationApplication>> = isSuperAdminFlow.flatMapLatest { admin ->
        if (!admin) flowOf(emptyList())
        else adminRepository.observeRegistrationApplications().catchEmpty("registrationApplications")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val userDeletionRequests: StateFlow<List<UserDeletionRequest>> = isSuperAdminFlow.flatMapLatest { admin ->
        if (!admin) flowOf(emptyList())
        else adminRepository.observeUserDeletionRequests().catchEmpty("userDeletionRequests")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val deletedAccountRecords: StateFlow<List<DeletedAccountRecord>> = isSuperAdminFlow.flatMapLatest { admin ->
        if (!admin) flowOf(emptyList())
        else adminRepository.observeDeletedAccountRecords().catchEmpty("deletedAccountRecords")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val isDggoOrPsoFlow: Flow<Boolean> = userProfileState.map { state ->
        (state as? UiState.Success)?.data?.isDggoOrPsoCommand == true
    }

    private fun activeCommandUids(): List<String> =
        directoryEntries.value
            .filter { it.active && it.roleEnum == UserRole.SUPER_ADMIN && (it.appointmentId == "DGGO" || it.appointmentId == "PSO") }
            .map { it.userId }

    val myOfficialInstructions: StateFlow<List<TaskOfficialInstruction>> = combine(
        isApprovedFlow,
        isDggoOrPsoFlow
    ) { approved, isCmd -> approved to isCmd }
        .flatMapLatest { (approved, isCmd) ->
            if (!approved) flowOf(emptyList())
            else instructionRepository.observeInstructionsForUser(currentUserId, isCmd)
                .catchEmpty("taskOfficialInstructions")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val selectedTaskOfficialInstructions: StateFlow<List<OfficialInstructionBundle>> = combine(
        _selectedTaskId,
        myOfficialInstructions,
        isDggoOrPsoFlow
    ) { taskId, list, isCmd ->
        Triple(taskId, if (taskId.isNullOrBlank()) emptyList() else list.filter { it.taskId == taskId }, isCmd)
    }.flatMapLatest { (_, taskInstructions, isCmd) ->
        if (taskInstructions.isEmpty()) flowOf(emptyList())
        else instructionRepository.observeBundlesForTask(taskInstructions, currentUserId, isCmd)
            .catchEmpty("taskOfficialInstructions/bundles")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val vacantAppointments: StateFlow<List<Appointment>> = combine(
        appointments,
        allUsers
    ) { apptList, userList ->
        if (userList.isEmpty()) emptyList()
        else apptList.filter { appt ->
            appt.active && userList.none { u -> u.appointmentId == appt.docId && u.isActiveApproved }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Internal Direct Messaging streams (strictly participant-scoped)
    val directoryEntries: StateFlow<List<UserDirectoryEntry>> = isApprovedFlow.flatMapLatest { approved ->
        if (!approved) flowOf(emptyList())
        else messagingRepository.observeDirectory().catchEmpty("userDirectory")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val inboxRecipients: StateFlow<List<MessageRecipient>> = isApprovedFlow.flatMapLatest { approved ->
        if (!approved) flowOf(emptyList())
        else messagingRepository.observeInboxRecipients(currentUserId).catchEmpty("messageRecipients/inbox")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val sentRecipients: StateFlow<List<MessageRecipient>> = isApprovedFlow.flatMapLatest { approved ->
        if (!approved) flowOf(emptyList())
        else messagingRepository.observeSentRecipients(currentUserId).catchEmpty("messageRecipients/sent")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val myMessages: StateFlow<List<MessageRecord>> = isApprovedFlow.flatMapLatest { approved ->
        if (!approved) flowOf(emptyList())
        else messagingRepository.observeMyMessages(currentUserId).catchEmpty("messages")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val myConversations: StateFlow<List<Conversation>> = isApprovedFlow.flatMapLatest { approved ->
        if (!approved) flowOf(emptyList())
        else messagingRepository.observeMyConversations(currentUserId).catchEmpty("conversations")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val myMessageAttachments: StateFlow<List<MessageAttachment>> = isApprovedFlow.flatMapLatest { approved ->
        if (!approved) flowOf(emptyList())
        else messagingRepository.observeMyAttachments(currentUserId).catchEmpty("messageAttachments")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val messageNotifications: StateFlow<List<MessageNotification>> = isApprovedFlow.flatMapLatest { approved ->
        if (!approved) flowOf(emptyList())
        else messagingRepository.observeMessageNotifications(currentUserId).catchEmpty("messageNotifications")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val deletedForMeIds: StateFlow<Set<String>> = isApprovedFlow.flatMapLatest { approved ->
        if (!approved) flowOf(emptySet())
        else messagingRepository.observeDeletedForMeIds(currentUserId).catchEmptySet("messageUserStates/messages")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val conversationStates: StateFlow<Map<String, ConversationUserState>> = isApprovedFlow.flatMapLatest { approved ->
        if (!approved) flowOf(emptyMap())
        else messagingRepository.observeConversationStates(currentUserId).catchEmptyMap("messageUserStates/conversations")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyMap())

    private fun <T> Flow<Set<T>>.catchEmptySet(path: String): Flow<Set<T>> =
        catch { e ->
            if (e is CancellationException) throw e
            handleFirestoreError(e, OperationType.LIST, path)
            emit(emptySet())
        }

    private fun <K, V> Flow<Map<K, V>>.catchEmptyMap(path: String): Flow<Map<K, V>> =
        catch { e ->
            if (e is CancellationException) throw e
            handleFirestoreError(e, OperationType.LIST, path)
            emit(emptyMap())
        }

    val unreadMessageCount: StateFlow<Int> = combine(
        inboxRecipients,
        deletedForMeIds,
        conversationStates
    ) { list, deletedIds, states ->
        list.count { rec ->
            if (rec.readFlag || rec.messageId in deletedIds) return@count false
            val clearedMs = states[rec.conversationId]?.clearedBeforeAt?.toDate()?.time
            val msgTs = rec.createdAt?.toDate()?.time ?: 0L
            clearedMs == null || msgTs > clearedMs
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val unifiedUnreadAlertCount: StateFlow<Int> = combine(
        notifications,
        messageNotifications
    ) { taskAlerts, msgAlerts ->
        taskAlerts.count { !it.readFlag } + msgAlerts.count { !it.readFlag }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    // Push notification device tokens, preferences & test push requests
    val registeredDevices: StateFlow<List<UserDevice>> =
        notificationRepository.observeMyDevices(currentUserId)
            .catchEmpty("users/$currentUserId/devices")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val notificationPreferences: StateFlow<NotificationPreferences> =
        notificationRepository.observePreferences(currentUserId)
            .catch { emit(NotificationPreferences()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), NotificationPreferences())

    val latestTestPushRequest: StateFlow<TestNotificationRequest?> = isApprovedFlow.flatMapLatest { approved ->
        if (!approved) flowOf(null)
        else notificationRepository.observeLatestTestRequest(currentUserId).catchNull("testNotificationRequests")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val _pushRegistrationStatus = MutableStateFlow<PushRegistrationStatus>(PushRegistrationStatus.Idle)
    val pushRegistrationStatus: StateFlow<PushRegistrationStatus> = _pushRegistrationStatus.asStateFlow()

    private val _selectedConversationId = MutableStateFlow<String?>(null)
    val selectedConversationId: StateFlow<String?> = _selectedConversationId.asStateFlow()

    // Derived Dashboard Stats (each shared task counted ONCE!)
    val dashboardSummary: StateFlow<DashboardSummary> = allTasks.map { computeSummary(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DashboardSummary())

    val kraStats: StateFlow<List<KraProgressStat>> = combine(kras, allTasks) { kraList, taskList ->
        kraList.sortedBy { it.kraNumber }.map { kra ->
            KraProgressStat(kra, computeSummary(taskList.filter { it.kraId == kra.docId }))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val appointmentStats: StateFlow<List<AppointmentProgressStat>> = combine(appointments, allTasks) { apptList, taskList ->
        apptList.filter { it.active }.sortedBy { it.sortOrder }.map { appt ->
            AppointmentProgressStat(appt, computeSummary(taskList.filter { appt.docId in it.assignedAppointmentIds }))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val filteredTasks: StateFlow<List<TaskItem>> = combine(
        allTasks,
        taskFilter,
        userProfileState
    ) { list, filter, profileState ->
        val user = (profileState as? UiState.Success)?.data
        val q = filter.query.trim().lowercase()
        list.filter { task ->
            if (task.archived) return@filter false
            if (filter.kraId != null && task.kraId != filter.kraId) return@filter false
            if (filter.appointmentId != null && filter.appointmentId !in task.assignedAppointmentIds) return@filter false
            if (filter.status != null && task.statusEnum != filter.status) return@filter false
            if (filter.ragStatus != null && task.ragEnum != filter.ragStatus) return@filter false
            if (filter.priority != null && task.priorityEnum != filter.priority) return@filter false
            if (filter.overdueOnly && !task.isOverdue()) return@filter false
            if (filter.attentionOnly && !task.needsAttention()) return@filter false
            if (filter.officerReportedOnly && !task.officerReportedComplete) return@filter false
            if (filter.myTasksOnly && user != null && !task.isAssignedTo(user)) return@filter false
            val activeTarget = task.activeTargetDate.ifBlank { task.originalTargetDate }
            if (filter.targetDateFrom.isNotBlank() && (activeTarget.isBlank() || activeTarget < filter.targetDateFrom)) return@filter false
            if (filter.targetDateTo.isNotBlank() && (activeTarget.isBlank() || activeTarget > filter.targetDateTo)) return@filter false
            if (q.isNotBlank()) {
                val matches = task.taskId.lowercase().contains(q) ||
                    task.title.lowercase().contains(q) ||
                    task.description.lowercase().contains(q) ||
                    task.remarksInstructions.lowercase().contains(q)
                if (!matches) return@filter false
            }
            true
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val selectedTaskDetail: StateFlow<TaskDetailBundle> = combine(
        _selectedTaskId,
        isApprovedFlow
    ) { id, approved -> if (approved) id else null }
        .flatMapLatest { taskId ->
            if (taskId.isNullOrBlank()) flowOf(TaskDetailBundle())
            else combine(
                repository.observeProgressHistory(taskId).catchEmpty("progressHistory"),
                repository.observeFeedback(taskId).catchEmpty("feedback"),
                repository.observeExtensionsForTask(taskId).catchEmpty("deadlineExtensions"),
                repository.observeDocumentsForTask(taskId).catchEmpty("uploadedDocuments")
            ) { hist, fb, ext, docs ->
                TaskDetailBundle(hist, fb, ext, docs)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), TaskDetailBundle())

    init {
        viewModelScope.launch {
            themeStore.themeModeFlow.collect { _localThemeMode.value = it }
        }
        viewModelScope.launch {
            repository.recordLastLogin()
        }
    }

    val isBootstrapEmail: Boolean
        get() = currentUserEmail.equals(OfficialKraSeedData.BOOTSTRAP_PSO_EMAIL, ignoreCase = true)

    fun selectTask(taskId: String?) {
        _selectedTaskId.value = taskId
    }

    fun updateFilter(transform: (TaskFilterState) -> TaskFilterState) {
        _taskFilter.value = transform(_taskFilter.value)
    }

    fun resetFilters() {
        _taskFilter.value = TaskFilterState()
    }

    fun clearMessages() {
        _statusMessage.value = null
        _errorMessage.value = null
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            _localThemeMode.value = mode
            themeStore.saveThemeMode(mode)
            val profile = (userProfileState.value as? UiState.Success)?.data
            if (profile != null) {
                repository.updateUserThemeMode(mode.name)
            }
        }
    }

    fun bootstrapPsoAndSeed(fullName: String, contact: String) {
        runAction("PSO Super Admin profile created. Seeding official KRA data...") {
            val res = repository.bootstrapPsoAdminProfile(fullName, contact)
            if (res.isFailure) return@runAction Result.failure(res.exceptionOrNull()!!)
            val admin = UserProfile(
                userId = currentUserId,
                fullName = fullName.ifBlank { "Personal Staff Officer (PSO)" },
                email = currentUserEmail,
                appointmentId = "PSO",
                appointmentAbbr = "PSO",
                role = UserRole.SUPER_ADMIN.name,
                approvalStatus = ApprovalStatus.APPROVED.name
            )
            adminRepository.seedOfficialDggoData(admin).map { Unit }
        }
    }

    fun triggerOfficialSeed() {
        val admin = currentProfile() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            val res = adminRepository.seedOfficialDggoData(admin)
            _isBusy.value = false
            res.onSuccess { _statusMessage.value = it }
                .onFailure { _errorMessage.value = friendlyFirestoreMessage(it, "Failed to import official data.") }
        }
    }

    fun registerOfficer(fullName: String, appointment: Appointment, contact: String) {
        runAction("Registration submitted! Awaiting DGGO or PSO approval.") {
            repository.registerOfficer(fullName, appointment, contact)
        }
    }

    fun resubmitRegistration(fullName: String, appointment: Appointment, contact: String) {
        val profile = currentProfile() ?: return
        runAction("New registration application submitted! Awaiting DGGO or PSO approval.") {
            repository.resubmitRegistration(profile, fullName, appointment, contact, myRegistrationApplications.value)
        }
    }

    fun updateProfile(fullName: String, contact: String) {
        runAction("Profile updated.") {
            repository.updateOwnProfile(fullName, contact)
        }
    }

    fun saveProgress(
        task: TaskItem,
        newProgress: Int,
        newStatus: TaskStatus,
        newRag: RagStatus,
        workCompleted: String,
        outstandingWork: String,
        progressRemarks: String,
        nextAction: String,
        supportingNote: String
    ) {
        val actor = currentProfile() ?: return
        val note = if (!actor.isSuperAdmin && newProgress == 100) {
            "Progress saved at 100% (Officer-Reported). Awaiting DGGO/PSO official completion."
        } else {
            "Progress saved ($newProgress%)."
        }
        runAction(note) {
            repository.updateTaskProgress(
                task, actor, newProgress, newStatus, newRag,
                workCompleted, outstandingWork, progressRemarks, nextAction, supportingNote
            )
        }
    }

    fun officiallyCompleteTask(task: TaskItem, remarks: String) {
        val admin = currentProfile() ?: return
        runAction("${task.taskId} officially marked COMPLETED.") {
            adminRepository.officiallyCompleteTask(task, admin, remarks)
        }
    }

    fun reopenTask(task: TaskItem, newStatus: TaskStatus, newProgress: Int, remarks: String) {
        val admin = currentProfile() ?: return
        runAction("${task.taskId} reopened.") {
            adminRepository.reopenTask(task, admin, newStatus, newProgress, remarks)
        }
    }

    fun submitFeedback(task: TaskItem, text: String) {
        val actor = currentProfile() ?: return
        runAction("Feedback recorded.") {
            repository.submitFeedback(task, actor, text)
        }
    }

    fun requestExtension(task: TaskItem, requestedDate: String, reason: String, outstanding: String, plan: String) {
        val actor = currentProfile() ?: return
        runAction("Deadline extension request submitted.") {
            repository.requestDeadlineExtension(task, actor, requestedDate, reason, outstanding, plan)
        }
    }

    fun decideExtension(ext: DeadlineExtension, decision: ExtensionStatus, remarks: String) {
        val admin = currentProfile() ?: return
        val task = allTasks.value.firstOrNull { it.taskId == ext.taskId }
        runAction("Extension request marked ${decision.label}.") {
            adminRepository.decideExtension(ext, task, admin, decision, remarks)
        }
    }

    fun recordDocument(taskId: String, fileName: String, mimeType: String, sizeBytes: Long, note: String) {
        val actor = currentProfile() ?: return
        runAction("Document reference attached.") {
            repository.recordUploadedDocument(taskId, fileName, mimeType, sizeBytes, "SUPPORTING_EVIDENCE", note, actor)
        }
    }

    fun createTask(
        kraId: String,
        title: String,
        description: String,
        assignedIds: List<String>,
        dateAssigned: String,
        targetDate: String,
        priority: TaskPriority,
        expectedOutput: String,
        evidenceRequired: String,
        remarksInstructions: String,
        onCreated: (String) -> Unit = {}
    ) {
        val admin = currentProfile() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            val res = adminRepository.createTask(
                admin, kraId, title, description, assignedIds,
                dateAssigned, targetDate, priority, expectedOutput, evidenceRequired, remarksInstructions
            )
            _isBusy.value = false
            res.onSuccess { taskId ->
                _statusMessage.value = "Task $taskId created successfully."
                onCreated(taskId)
            }.onFailure {
                _errorMessage.value = friendlyFirestoreMessage(it, "Could not create task.")
            }
        }
    }

    fun editTask(
        task: TaskItem,
        kraId: String,
        title: String,
        description: String,
        assignedIds: List<String>,
        targetDate: String,
        priority: TaskPriority,
        expectedOutput: String,
        evidenceRequired: String,
        remarksInstructions: String
    ) {
        val admin = currentProfile() ?: return
        runAction("${task.taskId} updated.") {
            adminRepository.updateTaskDetails(
                task, admin, kraId, title, description, assignedIds,
                targetDate, priority, expectedOutput, evidenceRequired, remarksInstructions
            )
        }
    }

    fun approveOrUpdateUser(
        target: UserProfile,
        status: ApprovalStatus,
        role: UserRole,
        appointment: Appointment,
        rejectionReason: String = ""
    ) {
        val admin = currentProfile() ?: return
        runAction("${target.fullName} updated to ${status.label}.") {
            adminRepository.updateUserAccess(target, admin, status, role, appointment, rejectionReason)
        }
    }

    fun saveAppointment(
        existingId: String?,
        name: String,
        abbr: String,
        category: AppointmentCategory,
        sortOrder: Long,
        active: Boolean
    ) {
        val admin = currentProfile() ?: return
        runAction(if (existingId == null) "Appointment added." else "Appointment updated.") {
            adminRepository.saveAppointment(existingId, name, abbr, category, sortOrder, active, admin, appointments.value)
        }
    }

    fun updateKra(kra: Kra, title: String, focus: String) {
        val admin = currentProfile() ?: return
        runAction("${kra.code} updated.") {
            adminRepository.updateKra(kra, title, focus, admin)
        }
    }

    fun publishImportDrafts(fileName: String, fileType: String, drafts: List<ExtractedTaskDraft>, onDone: () -> Unit = {}) {
        val admin = currentProfile() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            val res = adminRepository.publishImportDrafts(fileName, fileType, drafts, admin)
            _isBusy.value = false
            res.onSuccess { count ->
                _statusMessage.value = "Published $count tasks with sequential TSK IDs."
                onDone()
            }.onFailure {
                _errorMessage.value = friendlyFirestoreMessage(it, "Failed to publish imported tasks.")
            }
        }
    }

    fun saveAppSettings(version: String, date: String, apkUrl: String, webUrl: String, notes: String) {
        val admin = currentProfile() ?: return
        val current = settings.value ?: ApplicationSettings()
        runAction("Application settings saved.") {
            adminRepository.saveAppSettings(current, version, date, apkUrl, webUrl, notes, admin)
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { repository.markNotificationRead(id) }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            repository.markAllNotificationsRead(notifications.value)
        }
    }

    // --- User Lifecycle Management (Deactivate, Remove, Reactivate, Safe Delete) ---

    fun editUserInformation(
        target: UserProfile,
        fullName: String,
        contact: String,
        appointment: Appointment,
        role: UserRole
    ) {
        val admin = currentProfile() ?: return
        runAction("${target.fullName}'s profile updated.") {
            adminRepository.editUserInformation(target, admin, fullName, contact, appointment, role)
        }
    }

    fun deactivateUser(target: UserProfile, reason: String, removeFromActiveList: Boolean) {
        val admin = currentProfile() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            val res = adminRepository.deactivateUser(target, admin, reason, removeFromActiveList, allUsers.value)
            _isBusy.value = false
            res.onSuccess { _statusMessage.value = it }
                .onFailure { _errorMessage.value = friendlyFirestoreMessage(it, "Unable to deactivate user.") }
        }
    }

    fun removeUserFromActiveList(target: UserProfile, reason: String) {
        val admin = currentProfile() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            val res = adminRepository.removeUserFromActiveList(target, admin, reason, allUsers.value)
            _isBusy.value = false
            res.onSuccess { _statusMessage.value = it }
                .onFailure { _errorMessage.value = friendlyFirestoreMessage(it, "Unable to remove user from active list.") }
        }
    }

    fun reactivateUser(target: UserProfile, reason: String = "") {
        val admin = currentProfile() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            val res = adminRepository.reactivateUser(target, admin, reason)
            _isBusy.value = false
            res.onSuccess { _statusMessage.value = it }
                .onFailure { _errorMessage.value = friendlyFirestoreMessage(it, "Unable to reactivate user.") }
        }
    }

    fun checkUserHistoricalRecords(target: UserProfile, onResult: (UserRecordCheckResult) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = adminRepository.checkUserHistoricalRecords(target)
            _isBusy.value = false
            res.onSuccess { onResult(it) }
                .onFailure { _errorMessage.value = friendlyFirestoreMessage(it, "Unable to verify user records.") }
        }
    }

    fun permanentlyDeleteUser(target: UserProfile) {
        val admin = currentProfile() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            val res = adminRepository.permanentlyDeleteUser(target, admin)
            _isBusy.value = false
            res.onSuccess { _statusMessage.value = it }
                .onFailure { _errorMessage.value = friendlyFirestoreMessage(it, "Permanent deletion blocked.") }
        }
    }

    fun requestPermanentUserDeletion(target: UserProfile, confirmationText: String, checkResult: UserRecordCheckResult) {
        val admin = currentProfile() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            val res = adminRepository.requestPermanentUserDeletion(target, admin, confirmationText, checkResult, allUsers.value)
            _isBusy.value = false
            res.onSuccess { _statusMessage.value = it }
                .onFailure { _errorMessage.value = friendlyFirestoreMessage(it, "Permanent deletion request failed.") }
        }
    }

    fun approveRegistrationApplication(app: RegistrationApplication, role: UserRole, appointment: Appointment) {
        val admin = currentProfile() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            val res = adminRepository.approveRegistrationApplication(app, admin, role, appointment, allUsers.value)
            _isBusy.value = false
            res.onSuccess { _statusMessage.value = it }
                .onFailure { _errorMessage.value = friendlyFirestoreMessage(it, "Could not approve registration.") }
        }
    }

    fun rejectRegistrationApplication(app: RegistrationApplication, reason: String) {
        val admin = currentProfile() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            val res = adminRepository.rejectRegistrationApplication(app, admin, reason)
            _isBusy.value = false
            res.onSuccess { _statusMessage.value = it }
                .onFailure { _errorMessage.value = friendlyFirestoreMessage(it, "Could not reject registration.") }
        }
    }

    // --- Equal DGGO & PSO Task-Specific Official Instructions Actions ---

    fun sendOfficialInstruction(
        task: TaskItem,
        kraCode: String,
        selectedRecipients: List<UserDirectoryEntry>,
        subject: String,
        instructionBody: String,
        attachmentSummary: String,
        onSent: () -> Unit = {}
    ) {
        val commandUser = currentProfile() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            val res = instructionRepository.sendOfficialInstruction(
                task, kraCode, commandUser, selectedRecipients, subject, instructionBody, attachmentSummary
            )
            _isBusy.value = false
            res.onSuccess {
                _statusMessage.value = "Official instruction issued to ${selectedRecipients.size} assigned officer(s)."
                onSent()
            }.onFailure {
                _errorMessage.value = friendlyFirestoreMessage(it, "Only DGGO or PSO can issue official instructions.")
            }
        }
    }

    fun markOfficialInstructionRead(instruction: TaskOfficialInstruction) {
        val user = currentProfile() ?: return
        viewModelScope.launch {
            instructionRepository.markInstructionRead(instruction, user)
        }
    }

    fun acknowledgeOfficialInstruction(instruction: TaskOfficialInstruction) {
        val user = currentProfile() ?: return
        runAction("Instruction acknowledged.") {
            instructionRepository.acknowledgeInstruction(instruction, user, activeCommandUids())
        }
    }

    fun submitOfficialInstructionResponse(instruction: TaskOfficialInstruction, body: String, onSent: () -> Unit = {}) {
        val user = currentProfile() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            val res = instructionRepository.submitResponse(instruction, user, body, activeCommandUids())
            _isBusy.value = false
            res.onSuccess {
                _statusMessage.value = "Response submitted."
                onSent()
            }.onFailure {
                _errorMessage.value = friendlyFirestoreMessage(it, "Could not submit response.")
            }
        }
    }

    fun syncUserDirectory() {
        viewModelScope.launch {
            _isBusy.value = true
            val res = adminRepository.syncAllUsersToDirectory()
            _isBusy.value = false
            res.onSuccess { _statusMessage.value = "Messaging directory synced ($it user(s))." }
                .onFailure { _errorMessage.value = friendlyFirestoreMessage(it, "Failed to sync directory.") }
        }
    }

    // --- Internal Direct Messaging Actions ---

    fun selectConversation(conversationId: String?) {
        _selectedConversationId.value = conversationId
        if (!conversationId.isNullOrBlank()) {
            viewModelScope.launch {
                messagingRepository.markConversationRead(conversationId, currentUserId, inboxRecipients.value)
            }
        }
    }

    fun sendMessage(
        recipientUids: List<String>,
        targetAppointmentIds: List<String>,
        subject: String,
        body: String,
        messageType: MessageType,
        attachments: List<PendingAttachment> = emptyList(),
        existingConversation: Conversation? = null,
        replyToMessageId: String = "",
        onSent: (String) -> Unit = {}
    ) {
        val sender = currentProfile() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            val res = messagingRepository.sendMessage(
                sender = sender,
                recipientUids = recipientUids,
                targetAppointmentIds = targetAppointmentIds,
                subject = subject,
                body = body,
                messageType = messageType,
                attachments = attachments,
                existingConversation = existingConversation,
                replyToMessageId = replyToMessageId
            )
            _isBusy.value = false
            res.onSuccess { convId ->
                _statusMessage.value = if (existingConversation != null) "Reply sent." else "${messageType.label} message sent."
                onSent(convId)
            }.onFailure {
                _errorMessage.value = friendlyFirestoreMessage(it, "Could not send message.")
            }
        }
    }

    fun markMessageRead(messageId: String) {
        viewModelScope.launch {
            messagingRepository.markMessageRead(messageId, currentUserId)
        }
    }

    fun markAllMessageNotificationsRead() {
        viewModelScope.launch {
            messagingRepository.markAllMessageNotificationsRead(messageNotifications.value)
        }
    }

    fun markMessageNotificationRead(notifId: String) {
        viewModelScope.launch {
            messagingRepository.markMessageNotificationRead(notifId)
        }
    }

    fun deleteMessageForMe(messageId: String) {
        val actor = currentProfile() ?: return
        runAction("Message deleted for you.") {
            messagingRepository.deleteMessageForMe(messageId, actor)
        }
    }

    fun deleteMessageForEveryone(message: MessageRecord) {
        val actor = currentProfile() ?: return
        runAction("Message deleted for everyone.") {
            messagingRepository.deleteMessageForEveryone(message, actor)
        }
    }

    fun deleteConversationForMe(conversationId: String, onDone: () -> Unit = {}) {
        val actor = currentProfile() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            val res = messagingRepository.deleteConversationForMe(conversationId, actor)
            _isBusy.value = false
            res.onSuccess {
                _statusMessage.value = "Conversation deleted from your view."
                if (_selectedConversationId.value == conversationId) {
                    _selectedConversationId.value = null
                }
                onDone()
            }.onFailure {
                _errorMessage.value = friendlyFirestoreMessage(it, "Could not delete conversation.")
            }
        }
    }

    fun clearConversationForMe(conversationId: String) {
        val actor = currentProfile() ?: return
        runAction("Conversation cleared from your view.") {
            messagingRepository.clearConversationForMe(conversationId, actor)
        }
    }

    fun leaveGroupConversation(conversation: Conversation, onDone: () -> Unit = {}) {
        val actor = currentProfile() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            val res = messagingRepository.leaveGroupConversation(conversation, actor)
            _isBusy.value = false
            res.onSuccess {
                _statusMessage.value = "You left the group conversation."
                if (_selectedConversationId.value == conversation.docId) {
                    _selectedConversationId.value = null
                }
                onDone()
            }.onFailure {
                _errorMessage.value = friendlyFirestoreMessage(it, "Could not leave group.")
            }
        }
    }

    fun markAllUnifiedAlertsRead() {
        viewModelScope.launch {
            repository.markAllNotificationsRead(notifications.value)
            messagingRepository.markAllMessageNotificationsRead(messageNotifications.value)
        }
    }

    // --- Push Notification Registration & Preferences ---

    fun registerDeviceForPush() {
        viewModelScope.launch {
            _pushRegistrationStatus.value = PushRegistrationStatus.Registering
            _pushRegistrationStatus.value = notificationRepository.registerCurrentDevice(currentUserId)
        }
    }

    fun saveNotificationPreferences(prefs: NotificationPreferences) {
        val profile = currentProfile() ?: return
        runAction("Notification preferences saved.") {
            notificationRepository.savePreferences(currentUserId, profile.isSuperAdmin, prefs)
        }
    }

    fun removeRegisteredDevice(deviceId: String) {
        runAction("Device removed from push notifications.") {
            notificationRepository.removeDevice(currentUserId, deviceId)
        }
    }

    fun queueTestPushNotification() {
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            val res = notificationRepository.queueTestPushRequest(currentUserId)
            _isBusy.value = false
            res.onSuccess {
                _statusMessage.value = "Test push request queued in Firestore. Requires deployed Cloud Function worker for remote FCM delivery."
            }.onFailure {
                _errorMessage.value = friendlyFirestoreMessage(it, "Could not queue test push request.")
            }
        }
    }

    suspend fun deactivateDeviceBeforeSignOut() {
        notificationRepository.deactivateCurrentDeviceOnSignOut(currentUserId)
    }

    fun currentProfile(): UserProfile? = (userProfileState.value as? UiState.Success)?.data

    private fun runAction(successMessage: String, block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _isBusy.value = true
            clearMessages()
            val res = block()
            _isBusy.value = false
            res.onSuccess { _statusMessage.value = successMessage }
                .onFailure { _errorMessage.value = friendlyFirestoreMessage(it, "Action failed. Please try again.") }
        }
    }

    private fun <T> Flow<UiState<T>>.catchFirestore(path: String, op: OperationType): Flow<UiState<T>> =
        catch { error ->
            val firestoreErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreErr == null && error is CancellationException) throw error
            val root = firestoreErr ?: error
            handleFirestoreError(root, op, path)
            emit(UiState.Error(friendlyFirestoreMessage(root, "Unable to load data.")))
        }

    private fun <T> Flow<List<T>>.catchEmpty(path: String): Flow<List<T>> =
        catch { error ->
            val firestoreErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreErr == null && error is CancellationException) throw error
            Log.w("MainViewModel", "Listener error on $path", firestoreErr ?: error)
            emit(emptyList())
        }

    private fun <T> Flow<T?>.catchNull(path: String): Flow<T?> =
        catch { error ->
            val firestoreErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreErr == null && error is CancellationException) throw error
            Log.w("MainViewModel", "Listener error on $path", firestoreErr ?: error)
            emit(null)
        }
}
