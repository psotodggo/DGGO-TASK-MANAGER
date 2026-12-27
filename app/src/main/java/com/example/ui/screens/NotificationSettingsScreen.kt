package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.NotificationPreferences
import com.example.data.NotificationSoundOption
import com.example.data.PushRegistrationStatus
import com.example.data.TestNotificationRequest
import com.example.data.UserDevice
import com.example.data.formatTimestamp
import com.example.notifications.DggoNotificationChannels
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotificationSettingsScreen(
    isSuperAdmin: Boolean,
    preferences: NotificationPreferences,
    devices: List<UserDevice>,
    registrationStatus: PushRegistrationStatus,
    latestTestRequest: TestNotificationRequest?,
    isBusy: Boolean,
    onBack: () -> Unit,
    onRequestPermission: () -> Unit,
    onRefreshRegistration: () -> Unit,
    onSavePreferences: (NotificationPreferences) -> Unit,
    onRemoveDevice: (String) -> Unit,
    onQueueTestPush: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var permGranted by remember { mutableStateOf(DggoNotificationChannels.hasNotificationPermission(context)) }
    var permLabel by remember { mutableStateOf(DggoNotificationChannels.permissionStatusString(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permGranted = DggoNotificationChannels.hasNotificationPermission(context)
                permLabel = DggoNotificationChannels.permissionStatusString(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("notif_settings_back")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Notification Settings", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Android push channels, permissions & preferences",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Honest Permission & Device Registration Status Card
        item {
            val statusColor = when {
                !permGranted -> MaterialTheme.colorScheme.error
                registrationStatus is PushRegistrationStatus.Registered -> Color(0xFF15803D)
                registrationStatus is PushRegistrationStatus.Error -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.primary
            }
            val statusHeadline = when {
                !permGranted -> "Phone Notifications Disabled"
                registrationStatus is PushRegistrationStatus.Registered -> "Device Token Registered"
                registrationStatus is PushRegistrationStatus.Registering -> "Registering Device..."
                registrationStatus is PushRegistrationStatus.PermissionDenied -> "Permission Denied"
                registrationStatus is PushRegistrationStatus.Unavailable -> "FCM Unavailable"
                registrationStatus is PushRegistrationStatus.Error -> "Registration Issue"
                else -> "Awaiting Device Registration"
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(
                            imageVector = when {
                                !permGranted -> Icons.Rounded.NotificationsOff
                                registrationStatus is PushRegistrationStatus.Registered -> Icons.Rounded.CheckCircle
                                registrationStatus is PushRegistrationStatus.Error -> Icons.Rounded.ErrorOutline
                                else -> Icons.Rounded.NotificationsActive
                            },
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(Modifier.weight(1f)) {
                            Text(statusHeadline, style = MaterialTheme.typography.titleMedium, color = statusColor)
                            Text(
                                "Permission: $permLabel · Active devices: ${devices.count { it.activeFlag }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    when (registrationStatus) {
                        is PushRegistrationStatus.Registered -> {
                            val ts = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US)
                                .format(Date(registrationStatus.updatedAtMs))
                            Text(
                                "Last successful token sync: $ts (ending …${registrationStatus.tokenSuffix})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        is PushRegistrationStatus.PermissionDenied -> {
                            Text(
                                registrationStatus.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        is PushRegistrationStatus.Error -> {
                            Text(
                                registrationStatus.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        is PushRegistrationStatus.Unavailable -> {
                            Text(
                                registrationStatus.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        else -> Unit
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Background & closed-app push delivery requires deploying the Firebase Cloud Functions in the project's /functions folder to Firebase project gen-lang-client-0141992384 and testing on a physical Android device.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        if (!permGranted) {
                            Button(
                                onClick = onRequestPermission,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("request_notif_permission_btn")
                            ) {
                                Text("Enable Alerts")
                            }
                        } else {
                            OutlinedButton(
                                onClick = onRefreshRegistration,
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("refresh_fcm_token_btn")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Refresh Token")
                            }
                        }
                        OutlinedButton(
                            onClick = { DggoNotificationChannels.openAppNotificationSettings(context) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("open_os_notif_settings_btn")
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Phone Settings")
                        }
                    }

                    Button(
                        onClick = onQueueTestPush,
                        enabled = !isBusy && permGranted,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("queue_test_push_btn")
                    ) {
                        Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Send Backend Test Push Request")
                    }

                    if (latestTestRequest != null) {
                        Text(
                            "Latest test request: ${latestTestRequest.status}" +
                                if (latestTestRequest.resultMessage.isNotBlank()) " — ${latestTestRequest.resultMessage}"
                                else " (queued ${formatTimestamp(latestTestRequest.createdAt)}; awaits Cloud Function worker)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Category Preferences
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Alert Categories", style = MaterialTheme.typography.titleMedium)

                    PrefSwitchRow(
                        title = "Enable Push Notifications",
                        subtitle = "Master switch for non-mandatory phone notifications",
                        checked = preferences.pushEnabled,
                        onCheckedChange = { onSavePreferences(preferences.copy(pushEnabled = it)) },
                        tag = "pref_push_enabled"
                    )
                    HorizontalDivider()
                    PrefSwitchRow(
                        title = "Task Assignments & Updates",
                        subtitle = "New tasks, assignment, priority, and status changes",
                        checked = preferences.taskUpdatesEnabled,
                        enabled = preferences.pushEnabled,
                        onCheckedChange = { onSavePreferences(preferences.copy(taskUpdatesEnabled = it)) },
                        tag = "pref_tasks"
                    )
                    PrefSwitchRow(
                        title = "Progress & Feedback Updates",
                        subtitle = "Shared progress updates, remarks, evidence, and feedback",
                        checked = preferences.progressUpdatesEnabled,
                        enabled = preferences.pushEnabled,
                        onCheckedChange = { onSavePreferences(preferences.copy(progressUpdatesEnabled = it)) },
                        tag = "pref_progress"
                    )
                    PrefSwitchRow(
                        title = "Deadline Reminders & Extensions",
                        subtitle = "Approaching deadlines, overdue alerts, and extension decisions",
                        checked = preferences.deadlineRemindersEnabled,
                        enabled = preferences.pushEnabled,
                        onCheckedChange = { onSavePreferences(preferences.copy(deadlineRemindersEnabled = it)) },
                        tag = "pref_deadlines"
                    )
                    PrefSwitchRow(
                        title = "Internal Messages",
                        subtitle = "Direct messages, group messages, and replies",
                        checked = preferences.messagesEnabled,
                        enabled = preferences.pushEnabled,
                        onCheckedChange = { onSavePreferences(preferences.copy(messagesEnabled = it)) },
                        tag = "pref_messages"
                    )
                    PrefSwitchRow(
                        title = "Official Announcements",
                        subtitle = "Directorate-wide DGGO and PSO notices",
                        checked = preferences.announcementsEnabled,
                        enabled = preferences.pushEnabled,
                        onCheckedChange = { onSavePreferences(preferences.copy(announcementsEnabled = it)) },
                        tag = "pref_announcements"
                    )
                    PrefSwitchRow(
                        title = "Administrative Updates",
                        subtitle = "Appointment, KRA, import, and registration notices",
                        checked = preferences.adminUpdatesEnabled,
                        enabled = preferences.pushEnabled,
                        onCheckedChange = { onSavePreferences(preferences.copy(adminUpdatesEnabled = it)) },
                        tag = "pref_admin"
                    )
                    HorizontalDivider()
                    // Mandatory Security Alerts (locked ON for ordinary users)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Mandatory Security Alerts", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                if (isSuperAdmin) "Account & security policy alerts"
                                else "Required by DGGO policy and cannot be disabled",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = if (isSuperAdmin) preferences.mandatorySecurityEnabled else true,
                            enabled = isSuperAdmin,
                            onCheckedChange = { onSavePreferences(preferences.copy(mandatorySecurityEnabled = it)) },
                            modifier = Modifier.testTag("pref_security")
                        )
                    }
                }
            }
        }

        // Delivery, Sound, Privacy & Reminder Timing
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Sound, Vibration & Lock-Screen Privacy", style = MaterialTheme.typography.titleMedium)

                    PrefSwitchRow(
                        title = "Vibration",
                        subtitle = "Vibrate on incoming notifications where channel allows",
                        checked = preferences.vibrationEnabled,
                        onCheckedChange = { onSavePreferences(preferences.copy(vibrationEnabled = it)) },
                        tag = "pref_vibration"
                    )
                    PrefSwitchRow(
                        title = "Hide Content on Lock Screen",
                        subtitle = "Show generic DGGO notice instead of task or message previews",
                        checked = preferences.hideLockScreenContent,
                        onCheckedChange = { onSavePreferences(preferences.copy(hideLockScreenContent = it)) },
                        tag = "pref_privacy"
                    )

                    Text("Sound Preference", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        NotificationSoundOption.entries.forEach { opt ->
                            FilterChip(
                                selected = preferences.soundEnum == opt,
                                onClick = { onSavePreferences(preferences.copy(soundPreference = opt.name)) },
                                label = { Text(opt.label) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text("Automatic Deadline Reminder Intervals", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(7L to "7 days", 3L to "3 days", 1L to "1 day", 0L to "Due date", -1L to "Overdue").forEach { (day, label) ->
                            val selected = day in preferences.reminderDays
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = if (selected) preferences.reminderDays - day
                                    else preferences.reminderDays + day
                                    onSavePreferences(preferences.copy(reminderDays = next.sortedDescending()))
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        // Registered Devices (Multi-Device Support)
        if (devices.isNotEmpty()) {
            item {
                Text("Registered Devices (${devices.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(devices, key = { it.docId }) { dev ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.PhoneAndroid,
                            contentDescription = null,
                            tint = if (dev.activeFlag) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column(Modifier.weight(1f)) {
                            Text(dev.deviceName.ifBlank { dev.platform.uppercase() }, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${if (dev.activeFlag) "Active" else "Signed out / Inactive"} · ${dev.notificationPermissionStatus} · ${formatTimestamp(dev.lastUpdatedAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onRemoveDevice(dev.docId) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove device", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        // Android System Notification Channels
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Android Notification Channels", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tap any channel to customize its sound, importance, or banner style in Android Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    DggoNotificationChannels.allSpecs.forEach { spec ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { DggoNotificationChannels.openChannelSettings(context, spec.id) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(spec.name, style = MaterialTheme.typography.bodyMedium)
                                Text(spec.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(
                                Icons.Rounded.Settings,
                                contentDescription = "Configure ${spec.name}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        HorizontalDivider()
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PrefSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}
