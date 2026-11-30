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
import com.yourapp.music.data.local.datastore.SettingsDataStore
import com.yourapp.music.domain.usecase.auth.LogoutUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BiometricLockViewModel @Inject constructor(
    private val logoutUseCase: LogoutUseCase,
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    private var recoveryInProgress = false

    fun recoverToLogin(onComplete: () -> Unit) {
        if (recoveryInProgress) return

        recoveryInProgress = true

        viewModelScope.launch {
            try {
                settingsDataStore.setBiometricLoginEnabled(
                    false
                )
                logoutUseCase()
                onComplete()
            } catch (_: Exception) {
                recoveryInProgress = false
            }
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
                        currentOnUnlocked()
                    }

                    override fun onAuthenticationError(
                        errorCode: Int,
                        errString: CharSequence
                    ) {
                        promptLaunched = false

                        when (errorCode) {
                            BiometricPrompt.ERROR_NO_BIOMETRICS,
                            BiometricPrompt.ERROR_HW_NOT_PRESENT -> {
                                viewModel.recoverToLogin {
                                    currentOnLogout()
                                }
                            }

                            BiometricPrompt.ERROR_HW_UNAVAILABLE -> {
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

                            BiometricPrompt.ERROR_LOCKOUT,
                            BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> {
                                Toast.makeText(
                                    context,
                                    errString,
                                    Toast.LENGTH_LONG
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

    // Refresh biometric availability whenever the app resumes.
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

    // Automatically show the prompt once when biometric authentication is available.
    LaunchedEffect(prompt, biometricStatus) {
        when (biometricStatus) {
            BiometricManager.BIOMETRIC_SUCCESS -> {
                if (prompt != null && !promptLaunched) {
                    promptLaunched = true
                    prompt.authenticate(promptInfo)
                }
            }

            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED,
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> {
                viewModel.recoverToLogin {
                    currentOnLogout()
                }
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

                if (
                    currentStatus == BiometricManager.BIOMETRIC_SUCCESS &&
                    prompt != null &&
                    !promptLaunched
                ) {
                    promptLaunched = true
                    prompt.authenticate(promptInfo)
                }
            },
            enabled = prompt != null &&
                    biometricStatus == BiometricManager.BIOMETRIC_SUCCESS &&
                    !promptLaunched
        ) {
            Text(stringResource(R.string.biometric_try_again))
        }

        TextButton(
            onClick = {
                viewModel.recoverToLogin {
                    currentOnLogout()
                }
            }
        ) {
            Text(stringResource(R.string.logout))
        }
    }
}