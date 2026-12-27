package com.example.notifications

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.util.UUID

private val Context.notificationDeviceDataStore by preferencesDataStore(name = "dggo_notification_device")

data class CachedNotificationSettings(
    val pushEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val hideLockScreenContent: Boolean = false
)

class NotificationDeviceStore(private val context: Context) {
    private val keyDeviceId = stringPreferencesKey("device_id")
    private val keyLastToken = stringPreferencesKey("last_fcm_token")
    private val keyLastRegisteredAt = longPreferencesKey("last_registered_at_ms")
    private val keyPushEnabled = booleanPreferencesKey("cached_push_enabled")
    private val keyVibrationEnabled = booleanPreferencesKey("cached_vibration_enabled")
    private val keyHideLockScreen = booleanPreferencesKey("cached_hide_lockscreen")
    private val keyRationaleShown = booleanPreferencesKey("permission_rationale_shown")

    suspend fun getOrCreateDeviceId(): String {
        val prefs = context.notificationDeviceDataStore.data.first()
        val existing = prefs[keyDeviceId]
        if (!existing.isNullOrBlank()) return existing
        val generated = "android_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        context.notificationDeviceDataStore.edit { it[keyDeviceId] = generated }
        return generated
    }

    suspend fun saveTokenRegistration(token: String, timestampMs: Long) {
        context.notificationDeviceDataStore.edit {
            it[keyLastToken] = token
            it[keyLastRegisteredAt] = timestampMs
        }
    }

    suspend fun getLastRegistrationTimeMs(): Long {
        return context.notificationDeviceDataStore.data.first()[keyLastRegisteredAt] ?: 0L
    }

    suspend fun saveCachedSettings(
        pushEnabled: Boolean,
        vibrationEnabled: Boolean,
        hideLockScreenContent: Boolean
    ) {
        context.notificationDeviceDataStore.edit {
            it[keyPushEnabled] = pushEnabled
            it[keyVibrationEnabled] = vibrationEnabled
            it[keyHideLockScreen] = hideLockScreenContent
        }
    }

    suspend fun getCachedSettings(): CachedNotificationSettings {
        val prefs = context.notificationDeviceDataStore.data.first()
        return CachedNotificationSettings(
            pushEnabled = prefs[keyPushEnabled] ?: true,
            vibrationEnabled = prefs[keyVibrationEnabled] ?: true,
            hideLockScreenContent = prefs[keyHideLockScreen] ?: false
        )
    }

    suspend fun hasShownRationale(): Boolean =
        context.notificationDeviceDataStore.data.first()[keyRationaleShown] ?: false

    suspend fun markRationaleShown() {
        context.notificationDeviceDataStore.edit { it[keyRationaleShown] = true }
    }
}
