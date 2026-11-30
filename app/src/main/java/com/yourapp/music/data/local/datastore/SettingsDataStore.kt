package com.yourapp.music.data.local.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.yourapp.music.domain.model.AppTheme
import com.yourapp.music.domain.model.StreamingQuality
import com.yourapp.music.domain.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsDataStore @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val STREAMING_QUALITY =
            stringPreferencesKey("streaming_quality")

        val PLAYBACK_NOTIFICATIONS =
            booleanPreferencesKey("playback_notifications")

        val THEME =
            stringPreferencesKey("app_theme")

        val LANGUAGE =
            stringPreferencesKey("app_language")

        val REMEMBER_EMAIL =
            booleanPreferencesKey("remember_login_email")

        val SAVED_LOGIN_EMAIL =
            stringPreferencesKey("saved_login_email")

        val BIOMETRIC_LOGIN_ENABLED =
            booleanPreferencesKey("biometric_login_enabled")
    }

    val userSettings: Flow<UserSettings> =
        dataStore.data.map { prefs ->
            UserSettings(
                streamingQuality = prefs[Keys.STREAMING_QUALITY]
                    ?.let {
                        runCatching {
                            StreamingQuality.valueOf(it)
                        }.getOrNull()
                    } ?: StreamingQuality.NORMAL,

                playbackNotificationsEnabled =
                    prefs[Keys.PLAYBACK_NOTIFICATIONS]
                        ?: true,

                theme = prefs[Keys.THEME]
                    ?.let {
                        runCatching {
                            AppTheme.valueOf(it)
                        }.getOrNull()
                    } ?: AppTheme.SYSTEM,

                language = prefs[Keys.LANGUAGE] ?: "system"
            )
        }

    suspend fun updateSettings(settings: UserSettings) {
        dataStore.edit { prefs ->
            prefs[Keys.STREAMING_QUALITY] =
                settings.streamingQuality.name

            prefs[Keys.PLAYBACK_NOTIFICATIONS] =
                settings.playbackNotificationsEnabled

            prefs[Keys.THEME] =
                settings.theme.name

            prefs[Keys.LANGUAGE] =
                settings.language
        }
    }

    val rememberEmailEnabled: Flow<Boolean> =
        dataStore.data.map { prefs ->
            prefs[Keys.REMEMBER_EMAIL] ?: false
        }

    val savedLoginEmail: Flow<String> =
        dataStore.data.map { prefs ->
            prefs[Keys.SAVED_LOGIN_EMAIL] ?: ""
        }

    suspend fun setRememberEmailEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.REMEMBER_EMAIL] = enabled

            if (!enabled) {
                prefs.remove(Keys.SAVED_LOGIN_EMAIL)
            }
        }
    }

    suspend fun saveLoginEmail(email: String) {
        dataStore.edit { prefs ->
            if (prefs[Keys.REMEMBER_EMAIL] == true) {
                prefs[Keys.SAVED_LOGIN_EMAIL] = email.trim()
            }
        }
    }

    val biometricLoginEnabled: Flow<Boolean> =
        dataStore.data.map { prefs ->
            prefs[Keys.BIOMETRIC_LOGIN_ENABLED] ?: false
        }

    suspend fun setBiometricLoginEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.BIOMETRIC_LOGIN_ENABLED] = enabled
        }
    }
}
