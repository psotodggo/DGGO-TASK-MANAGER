package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dggoPrefsDataStore by preferencesDataStore(name = "dggo_prefs")

class ThemePreferenceStore(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme_mode")

    val themeModeFlow: Flow<ThemeMode> = context.dggoPrefsDataStore.data.map { prefs ->
        ThemeMode.fromRaw(prefs[themeKey])
    }

    suspend fun saveThemeMode(mode: ThemeMode) {
        context.dggoPrefsDataStore.edit { prefs ->
            prefs[themeKey] = mode.name
        }
    }
}
