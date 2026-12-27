package com.example.notifications

import android.content.Intent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.atomic.AtomicBoolean

data class NotificationDeepLink(
    val route: String = "",
    val taskId: String = "",
    val conversationId: String = "",
    val messageId: String = "",
    val notificationId: String = "",
    val eventType: String = "",
    val openFeedback: Boolean = false
) {
    val isEmpty: Boolean
        get() = route.isBlank() && taskId.isBlank() && conversationId.isBlank() && messageId.isBlank()

    companion object {
        const val EXTRA_ROUTE = "dggo_route"
        const val EXTRA_TASK_ID = "dggo_task_id"
        const val EXTRA_CONVERSATION_ID = "dggo_conversation_id"
        const val EXTRA_MESSAGE_ID = "dggo_message_id"
        const val EXTRA_NOTIFICATION_ID = "dggo_notification_id"
        const val EXTRA_EVENT_TYPE = "dggo_event_type"

        fun fromIntent(intent: Intent?): NotificationDeepLink? {
            if (intent == null) return null
            val extras = intent.extras ?: return null
            val taskId = extras.getString(EXTRA_TASK_ID)
                ?: extras.getString("taskId")
                ?: extras.getString("relatedTaskId")
                ?: ""
            val conversationId = extras.getString(EXTRA_CONVERSATION_ID)
                ?: extras.getString("conversationId")
                ?: ""
            val messageId = extras.getString(EXTRA_MESSAGE_ID)
                ?: extras.getString("messageId")
                ?: extras.getString("relatedMessageId")
                ?: ""
            val notificationId = extras.getString(EXTRA_NOTIFICATION_ID)
                ?: extras.getString("notificationId")
                ?: ""
            val eventType = extras.getString(EXTRA_EVENT_TYPE)
                ?: extras.getString("eventType")
                ?: ""
            val route = extras.getString(EXTRA_ROUTE)
                ?: extras.getString("route")
                ?: extras.getString("deepLink")
                ?: ""

            // Parse optional dggo:// scheme URI fallback
            var parsedTaskId = taskId
            var parsedConvId = conversationId
            val uri = intent.data
            if (uri != null && uri.scheme == "dggo") {
                val segs = uri.pathSegments
                when (uri.host) {
                    "tasks" -> if (parsedTaskId.isBlank() && segs.isNotEmpty()) parsedTaskId = segs[0]
                    "messages" -> if (parsedConvId.isBlank() && segs.isNotEmpty()) parsedConvId = segs[0]
                    "announcements" -> if (parsedConvId.isBlank() && segs.isNotEmpty()) parsedConvId = segs[0]
                }
            }

            val link = NotificationDeepLink(
                route = sanitizeId(route, 80),
                taskId = sanitizeId(parsedTaskId, 40),
                conversationId = sanitizeId(parsedConvId, 128),
                messageId = sanitizeId(messageId, 128),
                notificationId = sanitizeId(notificationId, 128),
                eventType = sanitizeId(eventType, 60),
                openFeedback = eventType.contains("FEEDBACK", ignoreCase = true)
            )
            return if (link.isEmpty) null else link
        }

        private fun sanitizeId(raw: String, maxLen: Int): String =
            raw.trim().take(maxLen).replace(Regex("[^a-zA-Z0-9_\\-:/]"), "")
    }

    fun applyToIntent(intent: Intent) {
        if (route.isNotBlank()) intent.putExtra(EXTRA_ROUTE, route)
        if (taskId.isNotBlank()) intent.putExtra(EXTRA_TASK_ID, taskId)
        if (conversationId.isNotBlank()) intent.putExtra(EXTRA_CONVERSATION_ID, conversationId)
        if (messageId.isNotBlank()) intent.putExtra(EXTRA_MESSAGE_ID, messageId)
        if (notificationId.isNotBlank()) intent.putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        if (eventType.isNotBlank()) intent.putExtra(EXTRA_EVENT_TYPE, eventType)
    }
}

data class ForegroundNotificationEvent(
    val title: String,
    val body: String,
    val channelId: String,
    val deepLink: NotificationDeepLink?
)

object NotificationRuntimeState {
    val isAppInForeground = AtomicBoolean(false)

    private val _foregroundEvents = MutableSharedFlow<ForegroundNotificationEvent>(extraBufferCapacity = 16)
    val foregroundEvents: SharedFlow<ForegroundNotificationEvent> = _foregroundEvents.asSharedFlow()

    fun emitForegroundEvent(event: ForegroundNotificationEvent) {
        _foregroundEvents.tryEmit(event)
    }
}
