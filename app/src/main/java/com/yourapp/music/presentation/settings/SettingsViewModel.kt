package com.yourapp.music.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yourapp.music.data.local.datastore.SettingsDataStore
import com.yourapp.music.domain.model.AppTheme
import com.yourapp.music.domain.model.StreamingQuality
import com.yourapp.music.domain.model.UserSettings
import com.yourapp.music.domain.usecase.auth.LogoutUseCase
import com.yourapp.music.domain.usecase.settings.GetUserSettingsUseCase
import com.yourapp.music.domain.usecase.settings.UpdateSettingsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val getUserSettingsUseCase: GetUserSettingsUseCase,
    private val updateSettingsUseCase: UpdateSettingsUseCase,
    private val logoutUseCase: LogoutUseCase,
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    private val _uiState =
        MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> =
        _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            getUserSettingsUseCase().collect { settings ->
                _uiState.update {
                    it.copy(
                        settings = settings,
                        isLoading = false
                    )
                }
            }
        }

        viewModelScope.launch {
            settingsDataStore.biometricLoginEnabled.collect { enabled ->
                _uiState.update {
                    it.copy(biometricLoginEnabled = enabled)
                }
            }
        }
    }

    fun onBiometricLoginToggle(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setBiometricLoginEnabled(
                enabled
            )
        }
    }

    fun onStreamingQualityChange(quality: StreamingQuality) {
        persist {
            it.copy(streamingQuality = quality)
        }
    }

    fun onPlaybackNotificationsToggle(enabled: Boolean) {
        persist {
            it.copy(playbackNotificationsEnabled = enabled)
        }
    }

    fun onThemeChange(theme: AppTheme) {
        persist {
            it.copy(theme = theme)
        }
    }

    fun onLanguageChange(languageCode: String) {
        persist {
            it.copy(language = languageCode)
        }
    }

    private fun persist(
        transform: (UserSettings) -> UserSettings
    ) {
        val updated = transform(_uiState.value.settings)

        _uiState.update {
            it.copy(settings = updated)
        }

        viewModelScope.launch {
            updateSettingsUseCase(updated)
        }
    }

    fun logout(onComplete: () -> Unit) {
        viewModelScope.launch {
            try {
                settingsDataStore.setBiometricLoginEnabled(
                    false
                )
                logoutUseCase()
                onComplete()
            } catch (_: Exception) {
                // Keep the user on Settings if logout fails.
            }
        }
    }
}
