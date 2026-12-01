package com.yourapp.music.core.navigation

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yourapp.music.core.security.BiometricKeyManager
import com.yourapp.music.data.local.datastore.SettingsDataStore
import com.yourapp.music.domain.usecase.auth.GetCurrentUserUseCase
import com.yourapp.music.domain.usecase.auth.LogoutUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppStartViewModel @Inject constructor(
    private val getCurrentUserUseCase: GetCurrentUserUseCase,
    private val logoutUseCase: LogoutUseCase,
    private val settingsDataStore: SettingsDataStore,
    private val biometricKeyManager: BiometricKeyManager
) : ViewModel() {

    companion object {
        private const val TAG = "AppStartViewModel"
    }

    private val _startDestination =
        MutableStateFlow<String?>(null)

    val startDestination = _startDestination.asStateFlow()

    init {
        checkAppStartDestination()
    }

    private fun checkAppStartDestination() {
        viewModelScope.launch {
            try {
                val currentUser = getCurrentUserUseCase()

                if (currentUser == null) {
                    _startDestination.value =
                        Screen.Login.route
                    return@launch
                }

                val biometricEnabled =
                    settingsDataStore.biometricLoginEnabled.first()

                if (!biometricEnabled) {
                    _startDestination.value = "main"
                    return@launch
                }

                // Verify that the biometric key is available.
                try {
                    biometricKeyManager.createCipher()
                    _startDestination.value =
                        Screen.BiometricLock.route

                } catch (exception: CancellationException) {
                    throw exception

                } catch (exception: Exception) {
                    Log.w(
                        TAG,
                        "Biometric key is missing or invalidated. Starting recovery.",
                        exception
                    )

                    recoverFromInvalidKey()
                }

            } catch (exception: CancellationException) {
                throw exception

            } catch (exception: Exception) {
                Log.e(
                    TAG,
                    "Unable to determine app start destination.",
                    exception
                )

                _startDestination.value = Screen.Login.route
            }
        }
    }

    private suspend fun recoverFromInvalidKey() {
        try {
            logoutUseCase()

        } catch (exception: CancellationException) {
            throw exception

        } catch (exception: Exception) {
            Log.e(
                TAG,
                "Logout failed during biometric recovery.",
                exception
            )

            // Keep the lock screen. The user can retry recovery there.
            _startDestination.value =
                Screen.BiometricLock.route
            return
        }

        _startDestination.value = Screen.Login.route

        // Step 2: Disable biometric login.
        try {
            settingsDataStore.setBiometricLoginEnabled(false)

        } catch (exception: CancellationException) {
            throw exception

        } catch (exception: Exception) {
            Log.e(
                TAG,
                "Unable to disable biometric preference after logout.",
                exception
            )
        }

        // Step 3: Delete the old Keystore key.
        try {
            biometricKeyManager.deleteKey()

        } catch (exception: CancellationException) {
            throw exception

        } catch (exception: Exception) {
            Log.w(
                TAG,
                "Unable to delete the old biometric key.",
                exception
            )
        }
    }

    fun checkBiometricEnabled(
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val currentUser = getCurrentUserUseCase()

                if (currentUser == null) {
                    onResult(false)
                    return@launch
                }

                val enabled =
                    settingsDataStore.biometricLoginEnabled.first()

                onResult(enabled)

            } catch (exception: CancellationException) {
                throw exception

            } catch (exception: Exception) {
                Log.e(
                    TAG,
                    "Unable to verify biometric lock state.",
                    exception
                )

                // Fail closed: do not assume biometric protection is disabled.
                onResult(true)
            }
        }
    }

    fun checkBiometricReadyAfterAuthentication(
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val currentUser = getCurrentUserUseCase()

                if (currentUser == null) {
                    onResult(false)
                    return@launch
                }

                val biometricEnabled =
                    settingsDataStore.biometricLoginEnabled.first()

                if (!biometricEnabled) {
                    onResult(false)
                    return@launch
                }

                try {
                    // Check that the existing Keystore key is usable.
                    biometricKeyManager.createCipher()
                    onResult(true)

                } catch (exception: CancellationException) {
                    throw exception

                } catch (exception: Exception) {
                    Log.w(
                        TAG,
                        "Biometric key is unavailable after authentication. Disabling biometric login.",
                        exception
                    )

                    // The user has just authenticated normally,
                    // so we can safely continue without biometric lock.
                    try {
                        settingsDataStore.setBiometricLoginEnabled(
                            false
                        )
                        biometricKeyManager.deleteKey()
                    } catch (cleanupException: CancellationException) {
                        throw cleanupException
                    } catch (cleanupException: Exception) {
                        Log.e(
                            TAG,
                            "Unable to clean up invalid biometric configuration.",
                            cleanupException
                        )
                    }

                    onResult(false)
                }

            } catch (exception: CancellationException) {
                throw exception

            } catch (exception: Exception) {
                Log.e(
                    TAG,
                    "Unable to check biometric readiness after authentication. Failing closed.",
                    exception
                )

                onResult(true)
            }
        }
    }
}