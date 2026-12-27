package com.example

import android.Manifest
import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ApprovalStatus
import com.example.data.DggoAdminRepository
import com.example.data.DggoMessagingRepository
import com.example.data.DggoOfficialInstructionRepository
import com.example.data.DggoRepository
import com.example.data.ThemePreferenceStore
import com.example.data.UiState
import com.example.data.attemptAutoSignIn
import com.example.data.currentIsoDate
import com.example.data.signOutUser
import com.example.notifications.DggoNotificationChannels
import com.example.notifications.DggoNotificationRepository
import com.example.notifications.NotificationDeepLink
import com.example.notifications.NotificationDeviceStore
import com.example.notifications.NotificationRuntimeState
import com.example.ui.components.EmptyStateCard
import com.example.ui.screens.AccountStatusScreen
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GoogleSignInScreen
import com.example.ui.screens.MessagesScreen
import com.example.ui.screens.MessagesTab
import com.example.ui.screens.NotificationSettingsScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OfficerRegistrationScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.TaskDetailScreen
import com.example.ui.screens.TaskEditorDialog
import com.example.ui.screens.TasksScreen
import com.example.ui.theme.DggoTaskManagerTheme
import com.example.ui.theme.ThemeMode
import com.example.viewmodel.MainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    DASHBOARD("Home", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    TASKS("Tasks", Icons.Rounded.TaskAlt, Icons.Outlined.TaskAlt, "nav_tasks"),
    MESSAGES("Messages", Icons.Rounded.Mail, Icons.Outlined.MailOutline, "nav_messages"),
    REPORTS("Reports", Icons.Rounded.Assessment, Icons.Outlined.Assessment, "nav_reports"),
    NOTIFICATIONS("Alerts", Icons.Rounded.Notifications, Icons.Outlined.Notifications, "nav_notifications"),
    PROFILE("Profile", Icons.Rounded.Person, Icons.Outlined.Person, "nav_profile")
}

class MainActivity : ComponentActivity() {
    private val pendingDeepLink = MutableStateFlow<NotificationDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        DggoNotificationChannels.createAllChannels(applicationContext)
        pendingDeepLink.value = NotificationDeepLink.fromIntent(intent)
        setContent {
            val deepLink by pendingDeepLink.collectAsStateWithLifecycle()
            DggoTaskManagerApp(
                pendingDeepLink = deepLink,
                onDeepLinkConsumed = { pendingDeepLink.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        NotificationDeepLink.fromIntent(intent)?.let {
            pendingDeepLink.value = it
        }
    }

    override fun onStart() {
        super.onStart()
        NotificationRuntimeState.isAppInForeground.set(true)
    }

    override fun onStop() {
        NotificationRuntimeState.isAppInForeground.set(false)
        super.onStop()
    }
}

@Composable
private fun DggoTaskManagerApp(
    pendingDeepLink: NotificationDeepLink?,
    onDeepLinkConsumed: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val themeStore = remember(context) { ThemePreferenceStore(context.applicationContext) }
    val localThemeMode by themeStore.themeModeFlow.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)

    var firebaseUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            firebaseUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { firebaseUser = Firebase.auth.currentUser },
                onUnauthenticated = {}
            )
        }
    }

    val activeUser = firebaseUser
    if (activeUser == null) {
        DggoTaskManagerTheme(themeMode = localThemeMode) {
            GoogleSignInScreen(
                onAuthSuccess = { firebaseUser = Firebase.auth.currentUser }
            )
        }
    } else {
        key(activeUser.uid) {
            val vm: MainViewModel = viewModel(
                key = activeUser.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = this[APPLICATION_KEY] as Application
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        val repo = DggoRepository(db, Firebase.auth)
                        val adminRepo = DggoAdminRepository(repo)
                        val msgRepo = DggoMessagingRepository(repo)
                        val instructionRepo = DggoOfficialInstructionRepository(repo)
                        val deviceStore = NotificationDeviceStore(app)
                        val notifRepo = DggoNotificationRepository(app, repo, deviceStore)
                        MainViewModel(
                            repository = repo,
                            adminRepository = adminRepo,
                            messagingRepository = msgRepo,
                            notificationRepository = notifRepo,
                            instructionRepository = instructionRepo,
                            themeStore = ThemePreferenceStore(app),
                            currentUserId = activeUser.uid,
                            currentUserEmail = activeUser.email.orEmpty()
                        )
                    }
                }
            )

            val themeMode by vm.themeMode.collectAsStateWithLifecycle()

            DggoTaskManagerTheme(themeMode = themeMode) {
                AuthenticatedAppContent(
                    viewModel = vm,
                    defaultDisplayName = activeUser.displayName.orEmpty(),
                    pendingDeepLink = pendingDeepLink,
                    onDeepLinkConsumed = onDeepLinkConsumed,
                    onSignOut = {
                        signOutUser(
                            credentialManager = credentialManager,
                            scope = scope,
                            beforeSignOut = { vm.deactivateDeviceBeforeSignOut() },
                            onSignOutComplete = { firebaseUser = null }
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedAppContent(
    viewModel: MainViewModel,
    defaultDisplayName: String,
    pendingDeepLink: NotificationDeepLink?,
    onDeepLinkConsumed: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val appointments by viewModel.appointments.collectAsStateWithLifecycle()
    val kras by viewModel.kras.collectAsStateWithLifecycle()
    val allTasks by viewModel.allTasks.collectAsStateWithLifecycle()
    val filteredTasks by viewModel.filteredTasks.collectAsStateWithLifecycle()
    val filter by viewModel.taskFilter.collectAsStateWithLifecycle()
    val summary by viewModel.dashboardSummary.collectAsStateWithLifecycle()
    val kraStats by viewModel.kraStats.collectAsStateWithLifecycle()
    val apptStats by viewModel.appointmentStats.collectAsStateWithLifecycle()
    val extensions by viewModel.allExtensions.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val messageNotifications by viewModel.messageNotifications.collectAsStateWithLifecycle()
    val unifiedUnreadCount by viewModel.unifiedUnreadAlertCount.collectAsStateWithLifecycle()
    val registeredDevices by viewModel.registeredDevices.collectAsStateWithLifecycle()
    val notificationPreferences by viewModel.notificationPreferences.collectAsStateWithLifecycle()
    val pushStatus by viewModel.pushRegistrationStatus.collectAsStateWithLifecycle()
    val latestTestRequest by viewModel.latestTestPushRequest.collectAsStateWithLifecycle()
    val allUsers by viewModel.allUsers.collectAsStateWithLifecycle()
    val myRegistrationApplications by viewModel.myRegistrationApplications.collectAsStateWithLifecycle()
    val allRegistrationApplications by viewModel.allRegistrationApplications.collectAsStateWithLifecycle()
    val userDeletionRequests by viewModel.userDeletionRequests.collectAsStateWithLifecycle()
    val deletedAccountRecords by viewModel.deletedAccountRecords.collectAsStateWithLifecycle()
    val selectedTaskOfficialInstructions by viewModel.selectedTaskOfficialInstructions.collectAsStateWithLifecycle()
    val vacantAppointments by viewModel.vacantAppointments.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val directory by viewModel.directoryEntries.collectAsStateWithLifecycle()
    val inboxRecipients by viewModel.inboxRecipients.collectAsStateWithLifecycle()
    val sentRecipients by viewModel.sentRecipients.collectAsStateWithLifecycle()
    val myMessages by viewModel.myMessages.collectAsStateWithLifecycle()
    val myConversations by viewModel.myConversations.collectAsStateWithLifecycle()
    val myMessageAttachments by viewModel.myMessageAttachments.collectAsStateWithLifecycle()
    val deletedForMeIds by viewModel.deletedForMeIds.collectAsStateWithLifecycle()
    val conversationStates by viewModel.conversationStates.collectAsStateWithLifecycle()
    val unreadMessageCount by viewModel.unreadMessageCount.collectAsStateWithLifecycle()
    val selectedConversationId by viewModel.selectedConversationId.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val selectedTaskId by viewModel.selectedTaskId.collectAsStateWithLifecycle()
    val selectedTaskDetail by viewModel.selectedTaskDetail.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var activeTab by remember { mutableStateOf(MainTab.DASHBOARD) }
    var messagesInitialTab by remember { mutableStateOf(MessagesTab.INBOX) }
    var showAdminPanel by remember { mutableStateOf(false) }
    var showNotificationSettings by remember { mutableStateOf(false) }
    var showCreateTaskDialog by remember { mutableStateOf(false) }
    var showPermissionRationale by remember { mutableStateOf(false) }
    var highlightOfficialInstructions by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.registerDeviceForPush()
        if (!granted) {
            scope.launch {
                snackbarHostState.showSnackbar(
                    "Phone notifications are disabled. You can enable them anytime in Notification Settings."
                )
            }
        }
    }

    LaunchedEffect(statusMessage, errorMessage) {
        val msg = errorMessage ?: statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    LaunchedEffect(Unit) {
        NotificationRuntimeState.foregroundEvents.collect { evt ->
            val res = snackbarHostState.showSnackbar(
                message = "${evt.title}: ${evt.body}",
                actionLabel = if (evt.deepLink != null) "Open" else null,
                duration = SnackbarDuration.Short
            )
            if (res == SnackbarResult.ActionPerformed && evt.deepLink != null) {
                val dl = evt.deepLink
                if (dl.conversationId.isNotBlank()) {
                    showAdminPanel = false
                    showNotificationSettings = false
                    activeTab = MainTab.MESSAGES
                    viewModel.selectConversation(dl.conversationId)
                } else if (dl.taskId.isNotBlank()) {
                    showAdminPanel = false
                    showNotificationSettings = false
                    viewModel.selectTask(dl.taskId)
                }
            }
        }
    }

    when (val state = profileState) {
        is UiState.Loading -> {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }

        is UiState.Error -> {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(modifier = Modifier.padding(24.dp), contentAlignment = Alignment.Center) {
                    EmptyStateCard(title = "Connection Error", message = state.message)
                }
            }
        }

        is UiState.Success -> {
            val user = state.data
            if (user == null) {
                OfficerRegistrationScreen(
                    email = viewModel.currentUserEmail,
                    defaultName = defaultDisplayName,
                    isBootstrapAdmin = viewModel.isBootstrapEmail,
                    appointments = appointments,
                    isBusy = isBusy,
                    errorMessage = errorMessage,
                    onBootstrapPso = { name, contact -> viewModel.bootstrapPsoAndSeed(name, contact) },
                    onRegisterOfficer = { name, appt, contact -> viewModel.registerOfficer(name, appt, contact) },
                    onSignOut = onSignOut
                )
                return
            }

            if (!user.isActiveApproved) {
                AccountStatusScreen(
                    profile = user,
                    isRejected = user.approvalEnum == ApprovalStatus.REJECTED,
                    appointments = appointments,
                    previousAttempts = myRegistrationApplications,
                    isBusy = isBusy,
                    errorMessage = errorMessage,
                    onResubmit = { name, appt, contact ->
                        viewModel.resubmitRegistration(name, appt, contact)
                    },
                    onSignOut = onSignOut
                )
                return
            }

            // Register device token and show one-time Android 13+ permission rationale for approved active users
            LaunchedEffect(user.userId, user.isActiveApproved) {
                viewModel.registerDeviceForPush()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !DggoNotificationChannels.hasNotificationPermission(context) &&
                    !viewModel.notificationRepository.deviceStore.hasShownRationale()
                ) {
                    showPermissionRationale = true
                    viewModel.notificationRepository.deviceStore.markRationaleShown()
                }
            }

            // Process notification tap deep link strictly AFTER auth & active approval checks
            LaunchedEffect(pendingDeepLink, user.userId, allTasks.isNotEmpty()) {
                val link = pendingDeepLink ?: return@LaunchedEffect
                if (link.notificationId.isNotBlank()) {
                    viewModel.markNotificationRead(link.notificationId)
                }
                when {
                    link.conversationId.isNotBlank() || link.route.contains("message") || link.route.contains("announcement") -> {
                        showAdminPanel = false
                        showNotificationSettings = false
                        viewModel.selectTask(null)
                        activeTab = MainTab.MESSAGES
                        if (link.conversationId.isNotBlank()) {
                            viewModel.selectConversation(link.conversationId)
                        }
                        onDeepLinkConsumed()
                    }
                    link.taskId.isNotBlank() -> {
                        showAdminPanel = false
                        showNotificationSettings = false
                        highlightOfficialInstructions =
                            link.eventType.contains("OFFICIAL_INSTRUCTION", ignoreCase = true) ||
                                link.route.contains("instruction", ignoreCase = true)
                        activeTab = MainTab.TASKS
                        viewModel.selectTask(link.taskId)
                        onDeepLinkConsumed()
                    }
                    else -> {
                        activeTab = MainTab.NOTIFICATIONS
                        onDeepLinkConsumed()
                    }
                }
            }

            val selectedTask = remember(allTasks, selectedTaskId) {
                if (selectedTaskId == null) null else allTasks.firstOrNull { it.taskId == selectedTaskId || it.docId == selectedTaskId }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!useRail && selectedTask == null && !showAdminPanel && !showNotificationSettings) {
                            NavigationBar {
                                MainTab.entries.forEach { tab ->
                                    NavigationBarItem(
                                        selected = activeTab == tab,
                                        onClick = { activeTab = tab },
                                        modifier = Modifier.testTag(tab.tag),
                                        icon = {
                                            val badgeCount = when (tab) {
                                                MainTab.NOTIFICATIONS -> unifiedUnreadCount
                                                MainTab.MESSAGES -> unreadMessageCount
                                                else -> 0
                                            }
                                            if (badgeCount > 0) {
                                                BadgedBox(badge = { Badge { Text(badgeCount.coerceAtMost(99).toString()) } }) {
                                                    Icon(
                                                        if (activeTab == tab) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = tab.label
                                                    )
                                                }
                                            } else {
                                                Icon(
                                                    if (activeTab == tab) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label
                                                )
                                            }
                                        },
                                        label = { Text(tab.label, maxLines = 1, softWrap = false) }
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail && selectedTask == null && !showAdminPanel && !showNotificationSettings) {
                            NavigationRail {
                                MainTab.entries.forEach { tab ->
                                    NavigationRailItem(
                                        selected = activeTab == tab,
                                        onClick = { activeTab = tab },
                                        modifier = Modifier.testTag(tab.tag),
                                        icon = {
                                            val badgeCount = when (tab) {
                                                MainTab.NOTIFICATIONS -> unifiedUnreadCount
                                                MainTab.MESSAGES -> unreadMessageCount
                                                else -> 0
                                            }
                                            if (badgeCount > 0) {
                                                BadgedBox(badge = { Badge { Text(badgeCount.coerceAtMost(99).toString()) } }) {
                                                    Icon(
                                                        if (activeTab == tab) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = tab.label
                                                    )
                                                }
                                            } else {
                                                Icon(
                                                    if (activeTab == tab) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label
                                                )
                                            }
                                        },
                                        label = { Text(tab.label) }
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                            when {
                                selectedTask != null -> {
                                    TaskDetailScreen(
                                        task = selectedTask,
                                        user = user,
                                        kras = kras,
                                        appointments = appointments,
                                        directoryEntries = directory,
                                        officialInstructions = selectedTaskOfficialInstructions,
                                        highlightOfficialInstructions = highlightOfficialInstructions,
                                        detail = selectedTaskDetail,
                                        isBusy = isBusy,
                                        onBack = {
                                            highlightOfficialInstructions = false
                                            viewModel.selectTask(null)
                                        },
                                        onSaveProgress = { prog, st, rag, work, out, rem, next, note ->
                                            viewModel.saveProgress(selectedTask, prog, st, rag, work, out, rem, next, note)
                                        },
                                        onOfficialComplete = { rem -> viewModel.officiallyCompleteTask(selectedTask, rem) },
                                        onReopenTask = { st, prog, rem -> viewModel.reopenTask(selectedTask, st, prog, rem) },
                                        onSubmitFeedback = { text -> viewModel.submitFeedback(selectedTask, text) },
                                        onRequestExtension = { target, reason, out, plan ->
                                            viewModel.requestExtension(selectedTask, target, reason, out, plan)
                                        },
                                        onAttachDocument = { fn, mime, size, note ->
                                            viewModel.recordDocument(selectedTask.taskId, fn, mime, size, note)
                                        },
                                        onEditTask = { kraId, title, desc, assigned, target, prio, expOut, ev, rem ->
                                            viewModel.editTask(selectedTask, kraId, title, desc, assigned, target, prio, expOut, ev, rem)
                                        },
                                        onSendOfficialInstruction = { recipients, subject, body, attachment, onSent ->
                                            val kraCode = kras.firstOrNull { it.docId == selectedTask.kraId }?.code ?: selectedTask.kraId.uppercase()
                                            viewModel.sendOfficialInstruction(
                                                task = selectedTask,
                                                kraCode = kraCode,
                                                selectedRecipients = recipients,
                                                subject = subject,
                                                instructionBody = body,
                                                attachmentSummary = attachment,
                                                onSent = onSent
                                            )
                                        },
                                        onMarkInstructionRead = { inst -> viewModel.markOfficialInstructionRead(inst) },
                                        onAcknowledgeInstruction = { inst -> viewModel.acknowledgeOfficialInstruction(inst) },
                                        onSubmitInstructionResponse = { inst, body, onSent ->
                                            viewModel.submitOfficialInstructionResponse(inst, body, onSent)
                                        }
                                    )
                                }

                                showNotificationSettings -> {
                                    NotificationSettingsScreen(
                                        isSuperAdmin = user.isSuperAdmin,
                                        preferences = notificationPreferences,
                                        devices = registeredDevices,
                                        registrationStatus = pushStatus,
                                        latestTestRequest = latestTestRequest,
                                        isBusy = isBusy,
                                        onBack = { showNotificationSettings = false },
                                        onRequestPermission = {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            } else {
                                                DggoNotificationChannels.openAppNotificationSettings(context)
                                            }
                                        },
                                        onRefreshRegistration = { viewModel.registerDeviceForPush() },
                                        onSavePreferences = { prefs -> viewModel.saveNotificationPreferences(prefs) },
                                        onRemoveDevice = { devId -> viewModel.removeRegisteredDevice(devId) },
                                        onQueueTestPush = { viewModel.queueTestPushNotification() }
                                    )
                                }

                                showAdminPanel && user.isSuperAdmin -> {
                                    AdminPanelScreen(
                                        currentAdminUid = user.userId,
                                        users = allUsers,
                                        applications = allRegistrationApplications,
                                        deletionRequests = userDeletionRequests,
                                        deletedRecords = deletedAccountRecords,
                                        vacantAppointments = vacantAppointments,
                                        appointments = appointments,
                                        kras = kras,
                                        existingTasks = allTasks,
                                        extensions = extensions,
                                        auditLogs = auditLogs,
                                        mySentMessages = myMessages.filter { it.senderUid == user.userId }
                                            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L },
                                        settings = settings,
                                        isBusy = isBusy,
                                        onBack = { showAdminPanel = false },
                                        onCreateTaskClick = { showCreateTaskDialog = true },
                                        onUpdateUser = { target, st, role, appt, reason ->
                                            viewModel.approveOrUpdateUser(target, st, role, appt, reason)
                                        },
                                        onEditUserInfo = { target, name, contact, appt, role ->
                                            viewModel.editUserInformation(target, name, contact, appt, role)
                                        },
                                        onDeactivateUser = { target, reason, removeActive ->
                                            viewModel.deactivateUser(target, reason, removeActive)
                                        },
                                        onRemoveUserFromActive = { target, reason ->
                                            viewModel.removeUserFromActiveList(target, reason)
                                        },
                                        onReactivateUser = { target, reason ->
                                            viewModel.reactivateUser(target, reason)
                                        },
                                        onCheckUserRecords = { target, onResult ->
                                            viewModel.checkUserHistoricalRecords(target, onResult)
                                        },
                                        onRequestPermanentDelete = { target, confirmText, check ->
                                            viewModel.requestPermanentUserDeletion(target, confirmText, check)
                                        },
                                        onApproveApplication = { app, role, appt ->
                                            viewModel.approveRegistrationApplication(app, role, appt)
                                        },
                                        onRejectApplication = { app, reason ->
                                            viewModel.rejectRegistrationApplication(app, reason)
                                        },
                                        onSyncUserDirectory = { viewModel.syncUserDirectory() },
                                        onOpenMessages = { msgTab ->
                                            messagesInitialTab = msgTab
                                            showAdminPanel = false
                                            activeTab = MainTab.MESSAGES
                                        },
                                        onDecideExtension = { ext, dec, rem ->
                                            viewModel.decideExtension(ext, dec, rem)
                                        },
                                        onSaveAppointment = { id, name, abbr, cat, order, active ->
                                            viewModel.saveAppointment(id, name, abbr, cat, order, active)
                                        },
                                        onUpdateKra = { kra, title, focus ->
                                            viewModel.updateKra(kra, title, focus)
                                        },
                                        onPublishDrafts = { fn, ft, drafts, done ->
                                            viewModel.publishImportDrafts(fn, ft, drafts, done)
                                        },
                                        onSaveSettings = { ver, date, apkUrl, webUrl, notes ->
                                            viewModel.saveAppSettings(ver, date, apkUrl, webUrl, notes)
                                        },
                                        onSeedOfficialData = { viewModel.triggerOfficialSeed() }
                                    )
                                }

                                else -> when (activeTab) {
                                    MainTab.DASHBOARD -> DashboardScreen(
                                        user = user,
                                        summary = summary,
                                        kraStats = kraStats,
                                        appointmentStats = apptStats,
                                        allTasks = allTasks,
                                        themeMode = themeMode,
                                        isSeeded = (settings?.seededOfficialData == true) || allTasks.isNotEmpty(),
                                        onToggleTheme = {
                                            val next = when (themeMode) {
                                                ThemeMode.LIGHT -> ThemeMode.DARK
                                                ThemeMode.DARK -> ThemeMode.SYSTEM
                                                ThemeMode.SYSTEM -> ThemeMode.LIGHT
                                            }
                                            viewModel.setThemeMode(next)
                                        },
                                        onOpenTasksWithFilter = { nextFilter ->
                                            viewModel.updateFilter { nextFilter }
                                            activeTab = MainTab.TASKS
                                        },
                                        onOpenTask = { taskId -> viewModel.selectTask(taskId) },
                                        onOpenAdminPanel = { if (user.isSuperAdmin) showAdminPanel = true },
                                        onSeedOfficialData = { viewModel.triggerOfficialSeed() }
                                    )

                                    MainTab.TASKS -> TasksScreen(
                                        user = user,
                                        tasks = filteredTasks,
                                        kras = kras,
                                        appointments = appointments,
                                        filter = filter,
                                        onUpdateFilter = { transform -> viewModel.updateFilter(transform) },
                                        onResetFilters = { viewModel.resetFilters() },
                                        onOpenTask = { taskId -> viewModel.selectTask(taskId) },
                                        onCreateTaskClick = { showCreateTaskDialog = true }
                                    )

                                    MainTab.MESSAGES -> MessagesScreen(
                                        currentUser = user,
                                        directory = directory,
                                        appointments = appointments,
                                        inboxRecipients = inboxRecipients,
                                        sentRecipients = sentRecipients,
                                        myMessages = myMessages,
                                        myConversations = myConversations,
                                        attachments = myMessageAttachments,
                                        deletedForMeIds = deletedForMeIds,
                                        conversationStates = conversationStates,
                                        selectedConversationId = selectedConversationId,
                                        isBusy = isBusy,
                                        initialTab = messagesInitialTab,
                                        onSelectConversation = { convId -> viewModel.selectConversation(convId) },
                                        onSendMessage = { recUids, apptIds, subj, body, type, atts, conv, replyTo ->
                                            viewModel.sendMessage(recUids, apptIds, subj, body, type, atts, conv, replyTo)
                                        },
                                        onMarkMessageRead = { msgId -> viewModel.markMessageRead(msgId) },
                                        onDeleteMessageForMe = { msgId -> viewModel.deleteMessageForMe(msgId) },
                                        onDeleteMessageForEveryone = { msg -> viewModel.deleteMessageForEveryone(msg) },
                                        onDeleteConversationForMe = { convId -> viewModel.deleteConversationForMe(convId) },
                                        onClearConversationForMe = { convId -> viewModel.clearConversationForMe(convId) },
                                        onLeaveGroup = { conv -> viewModel.leaveGroupConversation(conv) }
                                    )

                                    MainTab.REPORTS -> ReportsScreen(
                                        summary = summary,
                                        tasks = allTasks,
                                        kras = kras,
                                        appointments = appointments,
                                        extensions = extensions
                                    )

                                    MainTab.NOTIFICATIONS -> NotificationsScreen(
                                        notifications = notifications,
                                        messageNotifications = messageNotifications,
                                        onMarkRead = { id -> viewModel.markNotificationRead(id) },
                                        onMarkMessageNotifRead = { id -> viewModel.markMessageNotificationRead(id) },
                                        onMarkAllRead = { viewModel.markAllUnifiedAlertsRead() },
                                        onOpenTask = { taskId ->
                                            highlightOfficialInstructions = false
                                            if (taskId.isNotBlank()) viewModel.selectTask(taskId)
                                        },
                                        onOpenOfficialInstructionTask = { taskId ->
                                            highlightOfficialInstructions = true
                                            if (taskId.isNotBlank()) viewModel.selectTask(taskId)
                                        },
                                        onOpenConversation = { convId ->
                                            activeTab = MainTab.MESSAGES
                                            viewModel.selectConversation(convId)
                                        },
                                        onOpenSettings = { showNotificationSettings = true }
                                    )

                                    MainTab.PROFILE -> ProfileScreen(
                                        user = user,
                                        themeMode = themeMode,
                                        settings = settings,
                                        isBusy = isBusy,
                                        onChangeTheme = { mode -> viewModel.setThemeMode(mode) },
                                        onUpdateProfile = { name, contact -> viewModel.updateProfile(name, contact) },
                                        onOpenNotificationSettings = { showNotificationSettings = true },
                                        onOpenAdminPanel = { if (user.isSuperAdmin) showAdminPanel = true },
                                        onSignOut = onSignOut
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showCreateTaskDialog && user.isSuperAdmin) {
                TaskEditorDialog(
                    title = "Create New Task (Sequential TSK-N)",
                    kras = kras,
                    appointments = appointments,
                    onDismiss = { showCreateTaskDialog = false },
                    onSave = { kraId, title, desc, assigned, target, prio, expOut, ev, rem ->
                        viewModel.createTask(
                            kraId = kraId,
                            title = title,
                            description = desc,
                            assignedIds = assigned,
                            dateAssigned = currentIsoDate(),
                            targetDate = target,
                            priority = prio,
                            expectedOutput = expOut,
                            evidenceRequired = ev,
                            remarksInstructions = rem,
                            onCreated = { showCreateTaskDialog = false }
                        )
                    }
                )
            }

            if (showPermissionRationale) {
                AlertDialog(
                    onDismissRequest = { showPermissionRationale = false },
                    title = { Text("Enable Phone Notifications?") },
                    text = {
                        Text(
                            "Allow DGGO Task Manager to send Android notifications for new task assignments, shared progress updates, approaching deadlines, direct messages, and official announcements—even when the app is closed."
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                showPermissionRationale = false
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            modifier = Modifier.testTag("notif_rationale_allow")
                        ) {
                            Text("Allow")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { showPermissionRationale = false },
                            modifier = Modifier.testTag("notif_rationale_later")
                        ) {
                            Text("Not Now")
                        }
                    }
                )
            }
        }
    }
}
