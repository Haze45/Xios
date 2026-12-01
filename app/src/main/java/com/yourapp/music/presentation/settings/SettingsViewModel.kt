package com.yourapp.music.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yourapp.music.core.security.BiometricKeyManager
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
import javax.crypto.Cipher
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val getUserSettingsUseCase: GetUserSettingsUseCase,
    private val updateSettingsUseCase: UpdateSettingsUseCase,
    private val logoutUseCase: LogoutUseCase,
    private val settingsDataStore: SettingsDataStore,
    private val biometricKeyManager: BiometricKeyManager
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

    fun prepareBiometricCipher(): Cipher? {
        return try {
            biometricKeyManager.createKey()
            biometricKeyManager.createCipher()
        } catch (exception: Exception) {
            try {
                biometricKeyManager.deleteKey()
            } catch (cleanupException: Exception) {
                exception.addSuppressed(cleanupException)
            }

            null
        }
    }

    fun onBiometricAuthenticationSucceeded(
        cipher: Cipher?,
        onComplete: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val authenticatedCipher = cipher
                    ?: throw IllegalStateException(
                        "Biometric authentication did not return a valid cipher."
                    )

                authenticatedCipher.doFinal(byteArrayOf(0x58))

                settingsDataStore.setBiometricLoginEnabled(
                    true
                )

                onComplete()

            } catch (exception: kotlinx.coroutines.CancellationException) {
                throw exception
            } catch (exception: Exception) {

                try {
                    settingsDataStore.setBiometricLoginEnabled(
                        false
                    )
                    biometricKeyManager.deleteKey()
                } catch (cleanupException: Exception) {
                    exception.addSuppressed(cleanupException)
                }

                onError(
                    exception.localizedMessage
                        ?: "Unable to enable biometric login."
                )
            }
        }
    }

    fun cancelBiometricEnrollment(
        onComplete: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                settingsDataStore.setBiometricLoginEnabled(
                    false
                )
                biometricKeyManager.deleteKey()
                onComplete()

            } catch (exception: kotlinx.coroutines.CancellationException) {
                throw exception
            } catch (exception: Exception) {
                onError(
                    exception.localizedMessage
                        ?: "Unable to cancel biometric setup."
                )
            }
        }
    }

    fun onBiometricLoginToggle(
        enabled: Boolean,
        onComplete: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (enabled) return

        viewModelScope.launch {
            try {
                // Disable biometric login first.
                settingsDataStore.setBiometricLoginEnabled(
                    false
                )

                // Remove the old Keystore key.
                biometricKeyManager.deleteKey()

                onComplete()

            } catch (exception: kotlinx.coroutines.CancellationException) {
                throw exception
            } catch (exception: Exception) {
                onError(
                    exception.localizedMessage
                        ?: "Unable to disable biometric login completely."
                )
            }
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

    fun logout(
        onComplete: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            // First, attempt account logout.
            try {
                logoutUseCase()
            } catch (exception: kotlinx.coroutines.CancellationException) {
                throw exception
            } catch (exception: Exception) {
                onError(
                    exception.localizedMessage
                        ?: "Unable to log out. Please try again."
                )
                return@launch
            }

            // Logout succeeded. Clean up biometric settings.
            val cleanupErrors = mutableListOf<String>()

            try {
                settingsDataStore.setBiometricLoginEnabled(
                    false
                )
            } catch (exception: kotlinx.coroutines.CancellationException) {
                throw exception
            } catch (_: Exception) {
                cleanupErrors.add(
                    "Unable to disable biometric login."
                )
            }

            try {
                biometricKeyManager.deleteKey()
            } catch (exception: kotlinx.coroutines.CancellationException) {
                throw exception
            } catch (_: Exception) {
                cleanupErrors.add(
                    "Unable to delete the biometric security key."
                )
            }

            // Account logout succeeded, so navigate to Login.
            if (cleanupErrors.isNotEmpty()) {
                onError(cleanupErrors.joinToString("\n"))
            }

            onComplete()
        }
    }
}
