package com.example.notifications

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap

class DggoFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.i(TAG, "FCM registration token refreshed")
        val uid = Firebase.auth.currentUser?.uid ?: return
        val appCtx = applicationContext
        serviceScope.launch {
            try {
                val store = NotificationDeviceStore(appCtx)
                val deviceId = store.getOrCreateDeviceId()
                val dbId = appCtx.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                val deviceRef = db.collection("users").document(uid)
                    .collection("devices").document(deviceId)
                val exists = deviceRef.get().await().exists()
                val deviceName = "${Build.MANUFACTURER.orEmpty()} ${Build.MODEL.orEmpty()}".trim()
                    .ifBlank { "Android Device" }.take(120)
                val permStatus = DggoNotificationChannels.permissionStatusString(appCtx)

                if (exists) {
                    deviceRef.update(
                        mapOf(
                            "fcmToken" to token,
                            "platform" to "android",
                            "deviceName" to deviceName,
                            "isActive" to true,
                            "notificationPermissionStatus" to permStatus,
                            "lastUpdatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    deviceRef.set(
                        mapOf(
                            "fcmToken" to token,
                            "platform" to "android",
                            "deviceName" to deviceName,
                            "isActive" to true,
                            "notificationPermissionStatus" to permStatus,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "lastUpdatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                store.saveTokenRegistration(token, System.currentTimeMillis())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to persist refreshed FCM token: ${e.javaClass.simpleName}")
            }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        val appCtx = applicationContext
        DggoNotificationChannels.createAllChannels(appCtx)

        val data = remoteMessage.data
        val channelId = DggoNotificationChannels.validChannelId(
            data["channelId"] ?: remoteMessage.notification?.channelId
        )
        val eventType = data["eventType"].orEmpty()
        val isMandatorySecurity = channelId == DggoNotificationChannels.SECURITY_NOTIFICATIONS ||
            eventType.startsWith("SECURITY_")

        val rawTitle = data["title"] ?: remoteMessage.notification?.title ?: "DGGO Task Manager"
        val rawBody = data["body"] ?: remoteMessage.notification?.body
            ?: "You have a new official update. Tap to view."
        val dedupeKey = data["idempotencyKey"]
            ?: data["notificationId"]
            ?: remoteMessage.messageId
            ?: "${channelId}_${rawTitle}_${rawBody.hashCode()}"

        if (isDuplicateRecent(dedupeKey)) {
            Log.d(TAG, "Skipping duplicate notification event")
            return
        }

        val deepLink = NotificationDeepLink(
            route = data["route"] ?: data["deepLink"].orEmpty(),
            taskId = data["taskId"] ?: data["relatedTaskId"].orEmpty(),
            conversationId = data["conversationId"].orEmpty(),
            messageId = data["messageId"] ?: data["relatedMessageId"].orEmpty(),
            notificationId = data["notificationId"].orEmpty(),
            eventType = eventType,
            openFeedback = eventType.contains("FEEDBACK", ignoreCase = true)
        )

        serviceScope.launch {
            val store = NotificationDeviceStore(appCtx)
            val cached = store.getCachedSettings()
            if (!cached.pushEnabled && !isMandatorySecurity) {
                return@launch
            }

            if (NotificationRuntimeState.isAppInForeground.get()) {
                NotificationRuntimeState.emitForegroundEvent(
                    ForegroundNotificationEvent(
                        title = rawTitle,
                        body = rawBody,
                        channelId = channelId,
                        deepLink = deepLink.takeUnless { it.isEmpty }
                    )
                )
            }

            val isMessageChannel = channelId == DggoNotificationChannels.DIRECT_MESSAGES ||
                channelId == DggoNotificationChannels.GROUP_MESSAGES
            val isInstructionChannel = channelId == DggoNotificationChannels.DGGO_TASK_INSTRUCTIONS ||
                channelId == DggoNotificationChannels.PSO_TASK_INSTRUCTIONS

            if (DggoNotificationChannels.hasNotificationPermission(appCtx)) {
                showSystemNotification(
                    context = appCtx,
                    channelId = channelId,
                    title = rawTitle,
                    body = rawBody,
                    deepLink = deepLink,
                    dedupeKey = dedupeKey,
                    hideLockScreen = cached.hideLockScreenContent || isMessageChannel || isInstructionChannel,
                    enableVibration = cached.vibrationEnabled,
                    isHighPriority = isMandatorySecurity ||
                        isMessageChannel ||
                        isInstructionChannel ||
                        channelId == DggoNotificationChannels.TASK_ASSIGNMENTS ||
                        channelId == DggoNotificationChannels.DEADLINE_ALERTS ||
                        channelId == DggoNotificationChannels.OFFICIAL_ANNOUNCEMENTS
                )
            }
        }
    }

    private fun showSystemNotification(
        context: Context,
        channelId: String,
        title: String,
        body: String,
        deepLink: NotificationDeepLink,
        dedupeKey: String,
        hideLockScreen: Boolean,
        enableVibration: Boolean,
        isHighPriority: Boolean
    ) {
        val notifId = stableNotificationId(dedupeKey)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            deepLink.applyToIntent(this)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicFallback = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_dggo_notification)
            .setColor(ContextCompat.getColor(context, R.color.dggo_notification_accent))
            .setContentTitle("DGGO Task Manager")
            .setContentText("New official notification. Unlock to view.")
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_dggo_notification)
            .setColor(ContextCompat.getColor(context, R.color.dggo_notification_accent))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setShowWhen(true)
            .setWhen(System.currentTimeMillis())
            .setContentIntent(pendingIntent)
            .setPriority(
                if (isHighPriority) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .setVisibility(
                if (hideLockScreen) NotificationCompat.VISIBILITY_PRIVATE
                else NotificationCompat.VISIBILITY_PUBLIC
            )
            .setPublicVersion(publicFallback)

        if (!enableVibration) {
            builder.setVibrate(longArrayOf(0L))
        }
        when (channelId) {
            DggoNotificationChannels.OFFICIAL_ANNOUNCEMENTS ->
                builder.setCategory(Notification.CATEGORY_EVENT)
            DggoNotificationChannels.DIRECT_MESSAGES,
            DggoNotificationChannels.GROUP_MESSAGES ->
                builder.setCategory(Notification.CATEGORY_MESSAGE)
            DggoNotificationChannels.DGGO_TASK_INSTRUCTIONS,
            DggoNotificationChannels.PSO_TASK_INSTRUCTIONS ->
                builder.setCategory(Notification.CATEGORY_REMINDER)
            DggoNotificationChannels.SECURITY_NOTIFICATIONS ->
                builder.setCategory(Notification.CATEGORY_ALARM)
        }

        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (e: SecurityException) {
            Log.w(TAG, "POST_NOTIFICATIONS permission missing at notify time")
        }
    }

    companion object {
        private const val TAG = "DggoFcmService"
        private const val DEDUPE_WINDOW_MS = 60_000L
        private val recentKeys = ConcurrentHashMap<String, Long>()

        private fun isDuplicateRecent(key: String): Boolean {
            val now = System.currentTimeMillis()
            recentKeys.entries.removeIf { now - it.value > DEDUPE_WINDOW_MS }
            val previous = recentKeys.putIfAbsent(key, now)
            return previous != null && (now - previous) < DEDUPE_WINDOW_MS
        }

        fun stableNotificationId(key: String): Int =
            (key.hashCode() and 0x7FFFFFFF).coerceAtLeast(1)
    }
}
