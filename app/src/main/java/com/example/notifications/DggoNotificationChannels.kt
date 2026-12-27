package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

data class DggoChannelSpec(
    val id: String,
    val name: String,
    val description: String,
    val importance: Int,
    val enableVibration: Boolean = true,
    val defaultSound: Boolean = true
)

object DggoNotificationChannels {
    // All 12 dedicated DGGO Task Manager Android Notification Channels
    const val GENERAL_UPDATES = "general_updates"
    const val DIRECT_MESSAGES = "direct_messages"
    const val GROUP_MESSAGES = "group_messages"
    const val OFFICIAL_ANNOUNCEMENTS = "official_announcements"
    const val DGGO_TASK_INSTRUCTIONS = "dggo_task_instructions"
    const val PSO_TASK_INSTRUCTIONS = "pso_task_instructions"
    const val TASK_ASSIGNMENTS = "task_assignments"
    const val TASK_PROGRESS = "task_progress"
    const val DEADLINE_ALERTS = "deadline_alerts"
    const val FEEDBACK_RESPONSES = "feedback_responses"
    const val ADMINISTRATIVE_UPDATES = "administrative_updates"
    const val SECURITY_NOTIFICATIONS = "security_notifications"

    // Legacy alias routed to DIRECT_MESSAGES so old payloads continue working without duplicate channels
    const val INTERNAL_MESSAGES = DIRECT_MESSAGES

    val allSpecs: List<DggoChannelSpec> = listOf(
        DggoChannelSpec(
            id = GENERAL_UPDATES,
            name = "General Application Updates",
            description = "General operational notices and application updates.",
            importance = NotificationManager.IMPORTANCE_DEFAULT
        ),
        DggoChannelSpec(
            id = DIRECT_MESSAGES,
            name = "Direct Messages",
            description = "One-to-one direct messages and replies.",
            importance = NotificationManager.IMPORTANCE_HIGH
        ),
        DggoChannelSpec(
            id = GROUP_MESSAGES,
            name = "Group Messages",
            description = "Group chat conversations and appointment-based messages.",
            importance = NotificationManager.IMPORTANCE_HIGH
        ),
        DggoChannelSpec(
            id = OFFICIAL_ANNOUNCEMENTS,
            name = "Official Announcements",
            description = "DGGO and PSO official directorate-wide announcements.",
            importance = NotificationManager.IMPORTANCE_HIGH
        ),
        DggoChannelSpec(
            id = DGGO_TASK_INSTRUCTIONS,
            name = "DGGO Task Instructions",
            description = "Official task-specific directives issued by DGGO.",
            importance = NotificationManager.IMPORTANCE_HIGH
        ),
        DggoChannelSpec(
            id = PSO_TASK_INSTRUCTIONS,
            name = "PSO Task Instructions",
            description = "Official task-specific directives issued by PSO.",
            importance = NotificationManager.IMPORTANCE_HIGH
        ),
        DggoChannelSpec(
            id = TASK_ASSIGNMENTS,
            name = "Task Assignments",
            description = "New tasks, assignment changes, priority updates, and status changes.",
            importance = NotificationManager.IMPORTANCE_HIGH
        ),
        DggoChannelSpec(
            id = TASK_PROGRESS,
            name = "Progress Updates",
            description = "Shared progress updates, remarks, and supporting evidence.",
            importance = NotificationManager.IMPORTANCE_DEFAULT
        ),
        DggoChannelSpec(
            id = DEADLINE_ALERTS,
            name = "Deadline and Overdue Alerts",
            description = "Approaching deadlines, overdue alerts, and deadline extension decisions.",
            importance = NotificationManager.IMPORTANCE_HIGH
        ),
        DggoChannelSpec(
            id = FEEDBACK_RESPONSES,
            name = "Feedback and Responses",
            description = "Task feedback, review responses, and official instruction replies.",
            importance = NotificationManager.IMPORTANCE_DEFAULT
        ),
        DggoChannelSpec(
            id = ADMINISTRATIVE_UPDATES,
            name = "Administrative Notifications",
            description = "Registration approvals, appointment updates, imports, and KRA notices.",
            importance = NotificationManager.IMPORTANCE_DEFAULT
        ),
        DggoChannelSpec(
            id = SECURITY_NOTIFICATIONS,
            name = "Security Notifications",
            description = "Mandatory account security, access changes, and policy alerts.",
            importance = NotificationManager.IMPORTANCE_HIGH
        )
    )

    @Volatile
    private var initialized = false

    fun createAllChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val existingIds = manager.notificationChannels.map { it.id }.toSet()
            allSpecs.forEach { spec ->
                if (spec.id !in existingIds) {
                    val channel = NotificationChannel(spec.id, spec.name, spec.importance).apply {
                        description = spec.description
                        enableVibration(spec.enableVibration)
                        setShowBadge(true)
                        if (!spec.defaultSound) {
                            setSound(null, null)
                        }
                    }
                    manager.createNotificationChannel(channel)
                }
            }
            initialized = true
        }
    }

    fun validChannelId(raw: String?): String = when (raw) {
        "internal_messages" -> DIRECT_MESSAGES
        else -> allSpecs.firstOrNull { it.id == raw }?.id ?: GENERAL_UPDATES
    }

    fun channelDisplayName(channelId: String): String =
        allSpecs.firstOrNull { it.id == validChannelId(channelId) }?.name ?: "General Application Updates"

    fun hasNotificationPermission(context: Context): Boolean {
        val systemEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!systemEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun permissionStatusString(context: Context): String {
        val systemEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!systemEnabled) return "DENIED"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) "GRANTED" else "DENIED"
        } else {
            "NOT_REQUIRED"
        }
    }

    fun openAppNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun openChannelSettings(context: Context, channelId: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            createAllChannels(context)
            val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, validChannelId(channelId))
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } else {
            openAppNotificationSettings(context)
        }
    }
}
