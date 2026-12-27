package com.example.notifications

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.data.DggoRepository
import com.example.data.NotificationPreferences
import com.example.data.OperationType
import com.example.data.PushRegistrationStatus
import com.example.data.TestNotificationRequest
import com.example.data.UserDevice
import com.example.data.handleFirestoreError
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class DggoNotificationRepository(
    private val context: Context,
    private val base: DggoRepository,
    val deviceStore: NotificationDeviceStore
) {
    private val db: FirebaseFirestore get() = base.db

    // --- Real-time Streams (owner-only) ---

    fun observeMyDevices(uid: String): Flow<List<UserDevice>> =
        db.collection("users").document(uid).collection("devices")
            .snapshots()
            .map { snap ->
                snap.toObjects(UserDevice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.lastUpdatedAt?.toDate()?.time ?: 0L }
            }

    fun observePreferences(uid: String): Flow<NotificationPreferences> =
        db.collection("users").document(uid)
            .collection("notificationSettings").document("preferences")
            .snapshots()
            .map { snap ->
                snap.toObject(NotificationPreferences::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: NotificationPreferences()
            }

    fun observeLatestTestRequest(uid: String): Flow<TestNotificationRequest?> =
        db.collection("testNotificationRequests")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(TestNotificationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .maxByOrNull { it.createdAt?.toDate()?.time ?: 0L }
            }

    // --- FCM Device Token Lifecycle ---

    suspend fun registerCurrentDevice(uid: String): PushRegistrationStatus {
        val permStatus = DggoNotificationChannels.permissionStatusString(context)
        if (permStatus == "DENIED") {
            // Still update permission status on an existing record if present, without claiming active push
            try {
                val deviceId = deviceStore.getOrCreateDeviceId()
                val ref = db.collection("users").document(uid).collection("devices").document(deviceId)
                if (ref.get().await().exists()) {
                    ref.update(
                        mapOf(
                            "notificationPermissionStatus" to "DENIED",
                            "lastUpdatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            } catch (_: Exception) {
                // Non-fatal metadata update
            }
            return PushRegistrationStatus.PermissionDenied(
                "Android notification permission is denied. Phone alerts will not appear until enabled in system settings."
            )
        }

        return try {
            val token = FirebaseMessaging.getInstance().token.await()
            if (token.isBlank()) {
                return PushRegistrationStatus.Unavailable("FCM returned an empty registration token.")
            }
            val deviceId = deviceStore.getOrCreateDeviceId()
            val deviceName = "${Build.MANUFACTURER.orEmpty()} ${Build.MODEL.orEmpty()}".trim()
                .ifBlank { "Android Device" }.take(120)
            val ref = db.collection("users").document(uid).collection("devices").document(deviceId)
            val exists = ref.get().await().exists()

            if (exists) {
                ref.update(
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
                ref.set(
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
            val now = System.currentTimeMillis()
            deviceStore.saveTokenRegistration(token, now)
            PushRegistrationStatus.Registered(
                tokenSuffix = token.takeLast(6),
                updatedAtMs = now
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("DggoNotifRepo", "FCM registration failed: ${e.javaClass.simpleName}")
            PushRegistrationStatus.Error(
                e.localizedMessage ?: "Unable to register device for FCM push notifications."
            )
        }
    }

    suspend fun deactivateCurrentDeviceOnSignOut(uid: String) {
        try {
            val deviceId = deviceStore.getOrCreateDeviceId()
            val ref = db.collection("users").document(uid).collection("devices").document(deviceId)
            if (ref.get().await().exists()) {
                ref.update(
                    mapOf(
                        "isActive" to false,
                        "lastUpdatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("DggoNotifRepo", "Could not deactivate FCM token on sign-out: ${e.javaClass.simpleName}")
        }
    }

    suspend fun removeDevice(uid: String, deviceId: String): Result<Unit> =
        base.runFirestoreWrite(OperationType.DELETE, "users/$uid/devices/$deviceId") {
            db.collection("users").document(uid).collection("devices").document(deviceId).delete().await()
        }

    // --- Admin Revocation (write-only isActive=false, never reads token) ---

    suspend fun revokeUserDevicesForDeactivation(targetUserId: String) {
        // Note: Client cannot list another user's private devices subcollection (zero-trust).
        // Cloud Function `onUserUpdated` disables all active tokens via Firebase Admin SDK immediately on deactivation.
        Log.i("DggoNotifRepo", "Server Cloud Function revokes device tokens for deactivated user $targetUserId")
    }

    // --- Notification Preferences ---

    suspend fun savePreferences(
        uid: String,
        isSuperAdmin: Boolean,
        prefs: NotificationPreferences
    ): Result<Unit> = base.runFirestoreWrite(
        OperationType.WRITE,
        "users/$uid/notificationSettings/preferences"
    ) {
        val safeMandatory = if (isSuperAdmin) prefs.mandatorySecurityEnabled else true
        val payload = mapOf<String, Any>(
            "pushEnabled" to prefs.pushEnabled,
            "taskUpdatesEnabled" to prefs.taskUpdatesEnabled,
            "progressUpdatesEnabled" to prefs.progressUpdatesEnabled,
            "deadlineRemindersEnabled" to prefs.deadlineRemindersEnabled,
            "messagesEnabled" to prefs.messagesEnabled,
            "announcementsEnabled" to prefs.announcementsEnabled,
            "adminUpdatesEnabled" to prefs.adminUpdatesEnabled,
            "vibrationEnabled" to prefs.vibrationEnabled,
            "soundPreference" to prefs.soundEnum.name,
            "hideLockScreenContent" to prefs.hideLockScreenContent,
            "reminderDays" to prefs.reminderDays.distinct().sortedDescending().take(8),
            "mandatorySecurityEnabled" to safeMandatory,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("users").document(uid)
            .collection("notificationSettings").document("preferences")
            .set(payload)
            .await()

        deviceStore.saveCachedSettings(
            pushEnabled = prefs.pushEnabled,
            vibrationEnabled = prefs.vibrationEnabled,
            hideLockScreenContent = prefs.hideLockScreenContent
        )
    }

    // --- Real Backend Test Push Request (processed by Cloud Functions Admin SDK) ---

    suspend fun queueTestPushRequest(uid: String): Result<String> = try {
        val deviceId = deviceStore.getOrCreateDeviceId()
        val ref = db.collection("testNotificationRequests").document()
        ref.set(
            mapOf(
                "userId" to uid,
                "deviceId" to deviceId,
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(ref.id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "testNotificationRequests")
        Result.failure(e)
    }
}
