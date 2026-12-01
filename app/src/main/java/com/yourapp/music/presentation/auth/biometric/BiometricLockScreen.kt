package com.yourapp.music.presentation.auth.biometric

import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yourapp.music.R
import com.yourapp.music.core.security.BiometricKeyManager
import com.yourapp.music.data.local.datastore.SettingsDataStore
import com.yourapp.music.domain.usecase.auth.LogoutUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import javax.crypto.Cipher
import javax.inject.Inject

@HiltViewModel
class BiometricLockViewModel @Inject constructor(
    private val logoutUseCase: LogoutUseCase,
    private val settingsDataStore: SettingsDataStore,
    private val biometricKeyManager: BiometricKeyManager
) : ViewModel() {

    private var recoveryInProgress = false

    fun createUnlockCipher(): Cipher? {
        return try {
            biometricKeyManager.createCipher()
        } catch (_: Exception) {
            null
        }
    }

    fun recoverToLogin(
        onComplete: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (recoveryInProgress) return

        recoveryInProgress = true

        viewModelScope.launch {
            // Logout must succeed before we leave the authenticated session.
            try {
                logoutUseCase()
            } catch (exception: CancellationException) {
                recoveryInProgress = false
                throw exception
            } catch (exception: Exception) {
                recoveryInProgress = false

                onError(
                    exception.localizedMessage
                        ?: "Unable to log out. Please try again."
                )
                return@launch
            }

            // Logout succeeded. Cleanup failures must not trap the user
            // on the biometric screen.
            var cleanupError: String? = null

            try {
                settingsDataStore.setBiometricLoginEnabled(
                    false
                )
            } catch (exception: CancellationException) {
                recoveryInProgress = false
                throw exception
            } catch (exception: Exception) {
                cleanupError = exception.localizedMessage
                    ?: "Unable to disable biometric login."
            }

            try {
                biometricKeyManager.deleteKey()
            } catch (exception: CancellationException) {
                recoveryInProgress = false
                throw exception
            } catch (exception: Exception) {
                cleanupError = listOfNotNull(
                    cleanupError,
                    exception.localizedMessage
                        ?: "Unable to remove the biometric security key."
                ).joinToString("\n")
            }

            recoveryInProgress = false

            if (cleanupError != null) {
                onError(
                    "You have been signed out, but biometric cleanup needs attention: $cleanupError"
                )
            }

            // Always leave the lock screen after successful logout.
            onComplete()
        }
    }
}

@Composable
fun BiometricLockScreen(
    onUnlocked: () -> Unit,
    onLogout: () -> Unit,
    viewModel: BiometricLockViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val lifecycleOwner = LocalLifecycleOwner.current

    val biometricManager = remember(context) {
        BiometricManager.from(context)
    }

    val authenticators =
        BiometricManager.Authenticators.BIOMETRIC_STRONG

    var biometricStatus by remember(biometricManager) {
        mutableIntStateOf(
            biometricManager.canAuthenticate(authenticators)
        )
    }

    var promptLaunched by remember {
        mutableStateOf(false)
    }

    val currentOnUnlocked by rememberUpdatedState(onUnlocked)
    val currentOnLogout by rememberUpdatedState(onLogout)

    val promptInfo = remember(context) {
        BiometricPrompt.PromptInfo.Builder()
            .setTitle(context.getString(R.string.biometric_prompt_title))
            .setSubtitle(context.getString(R.string.biometric_prompt_subtitle))
            .setNegativeButtonText(context.getString(R.string.cancel))
            .setAllowedAuthenticators(authenticators)
            .build()
    }

    val prompt = remember(activity) {
        activity?.let { fragmentActivity ->
            BiometricPrompt(
                fragmentActivity,
                ContextCompat.getMainExecutor(context),
                object :
                    BiometricPrompt.AuthenticationCallback() {

                    override fun onAuthenticationSucceeded(
                        result: BiometricPrompt.AuthenticationResult
                    ) {
                        promptLaunched = false

                        try {
                            val authenticatedCipher =
                                result.cryptoObject?.cipher
                                    ?: throw IllegalStateException(
                                        "Biometric authentication did not return a valid cipher."
                                    )

                            // Complete the authenticated Keystore operation.
                            authenticatedCipher.doFinal(
                                byteArrayOf(0x58)
                            )

                            currentOnUnlocked()

                        } catch (_: Exception) {
                            viewModel.recoverToLogin(
                                onComplete = currentOnLogout,
                                onError = { message ->
                                    Toast.makeText(
                                        context,
                                        message,
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            )
                        }
                    }

                    override fun onAuthenticationError(
                        errorCode: Int,
                        errString: CharSequence
                    ) {
                        promptLaunched = false

                        when (errorCode) {
                            BiometricPrompt.ERROR_NO_BIOMETRICS,
                            BiometricPrompt.ERROR_HW_NOT_PRESENT -> {
                                viewModel.recoverToLogin(
                                    onComplete = currentOnLogout,
                                    onError = { message ->
                                        Toast.makeText(
                                            context,
                                            message,
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                )
                            }

                            BiometricPrompt.ERROR_HW_UNAVAILABLE,
                            BiometricPrompt.ERROR_LOCKOUT,
                            BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> {
                                Toast.makeText(
                                    context,
                                    errString,
                                    Toast.LENGTH_LONG
                                ).show()
                            }

                            BiometricPrompt.ERROR_USER_CANCELED,
                            BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                            BiometricPrompt.ERROR_CANCELED -> {
                                Toast.makeText(
                                    context,
                                    R.string.biometric_auth_cancelled,
                                    Toast.LENGTH_SHORT
                                ).show()
                            }

                            else -> {
                                Toast.makeText(
                                    context,
                                    errString,
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                }
            )
        }
    }

    fun authenticateWithKeystore() {
        if (prompt == null || promptLaunched) return

        val cipher = viewModel.createUnlockCipher()

        if (cipher == null) {
            viewModel.recoverToLogin(
                onComplete = currentOnLogout,
                onError = { message ->
                    Toast.makeText(
                        context,
                        message,
                        Toast.LENGTH_LONG
                    ).show()
                }
            )
            return
        }

        promptLaunched = true

        try {
            prompt.authenticate(
                promptInfo,
                BiometricPrompt.CryptoObject(cipher)
            )
        } catch (exception: Exception) {
            promptLaunched = false

            Toast.makeText(
                context,
                exception.localizedMessage
                    ?: context.getString(R.string.biometric_unavailable),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    DisposableEffect(lifecycleOwner, biometricManager) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                biometricStatus =
                    biometricManager.canAuthenticate(
                        authenticators
                    )
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(prompt, biometricStatus) {
        when (biometricStatus) {
            BiometricManager.BIOMETRIC_SUCCESS -> {
                authenticateWithKeystore()
            }

            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED,
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> {
                viewModel.recoverToLogin(
                    onComplete = currentOnLogout,
                    onError = { message ->
                        Toast.makeText(
                            context,
                            message,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                )
            }

            else -> {
                Toast.makeText(
                    context,
                    R.string.biometric_unavailable,
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Fingerprint,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )

        Spacer(Modifier.height(20.dp))

        Text(
            text = stringResource(R.string.biometric_lock_title),
            style = MaterialTheme.typography.headlineSmall
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.biometric_lock_description),
            style = MaterialTheme.typography.bodyMedium
        )

        Spacer(Modifier.height(24.dp))

        Button(
            onClick = {
                val currentStatus =
                    biometricManager.canAuthenticate(
                        authenticators
                    )

                biometricStatus = currentStatus

                when (currentStatus) {
                    BiometricManager.BIOMETRIC_SUCCESS -> {
                        authenticateWithKeystore()
                    }

                    BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED,
                    BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> {
                        viewModel.recoverToLogin(
                            onComplete = currentOnLogout,
                            onError = { message ->
                                Toast.makeText(
                                    context,
                                    message,
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        )
                    }

                    else -> {
                        Toast.makeText(
                            context,
                            R.string.biometric_unavailable,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            },
            enabled = prompt != null && !promptLaunched
        ) {
            Text(stringResource(R.string.biometric_try_again))
        }

        TextButton(
            onClick = {
                viewModel.recoverToLogin(
                    onComplete = currentOnLogout,
                    onError = { message ->
                        Toast.makeText(
                            context,
                            message,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                )
            }
        ) {
            Text(stringResource(R.string.logout))
        }
    }
}