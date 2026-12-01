package com.yourapp.music.presentation.settings

import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import com.yourapp.music.R
import com.yourapp.music.core.theme.ErrorRed
import com.yourapp.music.domain.model.AppLanguage
import com.yourapp.music.domain.model.AppTheme
import com.yourapp.music.domain.model.StreamingQuality
import com.yourapp.music.presentation.components.SettingsToggleItem

@Composable
fun SettingsScreen(
    onLogout: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val settings = state.settings

    var showLogoutDialog by remember {
        mutableStateOf(false)
    }

    var biometricSetupInProgress by remember {
        mutableStateOf(false)
    }

    val languageOptions =
        AppLanguage.supported.map { language ->
            val label = if (language.code == "system") {
                stringResource(R.string.language_system_default)
            } else {
                language.displayName
            }
            label to language.code
        }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = {
                showLogoutDialog = false
            },
            title = {
                Text(stringResource(R.string.logout_confirmation_title))
            },
            text = {
                Text(stringResource(R.string.logout_confirmation_message))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutDialog = false
                        viewModel.logout(
                            onComplete = onLogout,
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
                    Text(
                        stringResource(R.string.logout),
                        color = ErrorRed
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showLogoutDialog = false
                    }
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            horizontal = 20.dp,
            vertical = 20.dp
        )
    ) {
        item {
            Column {
                Spacer(Modifier.height(20.dp))

                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium
                )

                SectionTitle(stringResource(R.string.playback_section))

                SelectorRow(
                    icon = {
                        Icon(
                            Icons.Default.HighQuality,
                            contentDescription = null
                        )
                    },
                    title = stringResource(R.string.streaming_quality),
                    subtitle = stringResource(R.string.preferred_audio_quality),
                    selected = settings.streamingQuality.localizedLabel(),
                    options = StreamingQuality.entries.map {
                        it.localizedLabel() to it
                    },
                    onSelect = viewModel::onStreamingQualityChange
                )

                SectionTitle(stringResource(R.string.security_section))

                SettingsToggleItem(
                    icon = Icons.Default.Fingerprint,
                    label = stringResource(R.string.biometric_login),
                    subtitle = stringResource(R.string.biometric_login_description),
                    checked = state.biometricLoginEnabled,
                    onCheckedChange = { enabled ->

                        if (biometricSetupInProgress) {
                            return@SettingsToggleItem
                        }

                        if (!enabled) {
                            biometricSetupInProgress = true

                            viewModel.onBiometricLoginToggle(
                                enabled = false,
                                onComplete = {
                                    biometricSetupInProgress =
                                        false
                                },
                                onError = { message ->
                                    biometricSetupInProgress =
                                        false

                                    Toast.makeText(
                                        context,
                                        message,
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            )

                            return@SettingsToggleItem
                        }

                        biometricSetupInProgress = true

                        val activity =
                            context as? FragmentActivity

                        if (activity == null) {
                            biometricSetupInProgress = false

                            Toast.makeText(
                                context,
                                R.string.biometric_unavailable,
                                Toast.LENGTH_SHORT
                            ).show()

                            return@SettingsToggleItem
                        }

                        val biometricManager =
                            BiometricManager.from(context)

                        val authenticators =
                            BiometricManager.Authenticators.BIOMETRIC_STRONG

                        if (
                            biometricManager.canAuthenticate(
                                authenticators
                            ) != BiometricManager.BIOMETRIC_SUCCESS
                        ) {
                            biometricSetupInProgress = false

                            Toast.makeText(
                                context,
                                R.string.biometric_unavailable,
                                Toast.LENGTH_LONG
                            ).show()

                            return@SettingsToggleItem
                        }

                        val cipher =
                            viewModel.prepareBiometricCipher()

                        if (cipher == null) {
                            biometricSetupInProgress = false

                            Toast.makeText(
                                context,
                                R.string.biometric_unavailable,
                                Toast.LENGTH_LONG
                            ).show()

                            return@SettingsToggleItem
                        }

                        val prompt = BiometricPrompt(
                            activity,
                            ContextCompat.getMainExecutor(
                                context
                            ),
                            object :
                                BiometricPrompt.AuthenticationCallback() {

                                override fun onAuthenticationSucceeded(
                                    result: BiometricPrompt.AuthenticationResult
                                ) {
                                    viewModel.onBiometricAuthenticationSucceeded(
                                        cipher = result.cryptoObject?.cipher,
                                        onComplete = {
                                            biometricSetupInProgress =
                                                false

                                            Toast.makeText(
                                                context,
                                                R.string.biometric_enabled,
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        onError = { message ->
                                            biometricSetupInProgress =
                                                false

                                            Toast.makeText(
                                                context,
                                                message,
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    )
                                }

                                override fun onAuthenticationError(
                                    errorCode: Int,
                                    errString: CharSequence
                                ) {
                                    viewModel.cancelBiometricEnrollment(
                                        onComplete = {
                                            biometricSetupInProgress =
                                                false
                                        },
                                        onError = { message ->
                                            biometricSetupInProgress =
                                                false

                                            Toast.makeText(
                                                context,
                                                message,
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    )

                                    Toast.makeText(
                                        context,
                                        errString,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )

                        val promptInfo =
                            BiometricPrompt.PromptInfo.Builder()
                                .setTitle(
                                    context.getString(
                                        R.string.biometric_prompt_title
                                    )
                                )
                                .setSubtitle(
                                    context.getString(
                                        R.string.biometric_prompt_subtitle
                                    )
                                )
                                .setNegativeButtonText(
                                    context.getString(
                                        R.string.cancel
                                    )
                                )
                                .setAllowedAuthenticators(
                                    authenticators
                                )
                                .build()

                        try {
                            prompt.authenticate(
                                promptInfo,
                                BiometricPrompt.CryptoObject(
                                    cipher
                                )
                            )
                        } catch (exception: Exception) {
                            viewModel.cancelBiometricEnrollment(
                                onComplete = {
                                    biometricSetupInProgress =
                                        false
                                },
                                onError = { message ->
                                    biometricSetupInProgress =
                                        false

                                    Toast.makeText(
                                        context,
                                        message,
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            )

                            Toast.makeText(
                                context,
                                exception.localizedMessage
                                    ?: context.getString(R.string.biometric_unavailable),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                )

                SectionTitle(stringResource(R.string.notifications_section))

                SettingsToggleItem(
                    icon = Icons.Default.Notifications,
                    label = stringResource(R.string.playback_notification),
                    subtitle = stringResource(R.string.playback_notification_description),
                    checked = settings.playbackNotificationsEnabled,
                    onCheckedChange = viewModel::onPlaybackNotificationsToggle
                )

                SectionTitle(stringResource(R.string.appearance_section))

                SelectorRow(
                    icon = {
                        Icon(
                            Icons.Default.Palette,
                            contentDescription = null
                        )
                    },
                    title = stringResource(R.string.theme),
                    subtitle = stringResource(R.string.choose_app_appearance),
                    selected = settings.theme.localizedLabel(),
                    options = AppTheme.entries.map {
                        it.localizedLabel() to it
                    },
                    onSelect = viewModel::onThemeChange
                )

                SectionTitle(stringResource(R.string.language_section))

                SelectorRow(
                    icon = {
                        Icon(
                            Icons.Default.Language,
                            contentDescription = null
                        )
                    },
                    title = stringResource(R.string.app_language),
                    subtitle = stringResource(R.string.choose_preferred_language),
                    selected = languageOptions
                        .firstOrNull { it.second == settings.language }
                        ?.first
                        ?: stringResource(R.string.language_system_default),
                    options = languageOptions,
                    onSelect = viewModel::onLanguageChange
                )

                Spacer(Modifier.height(28.dp))

                TextButton(
                    onClick = {
                        showLogoutDialog = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        tint = ErrorRed
                    )

                    Spacer(Modifier.width(8.dp))

                    Text(
                        stringResource(R.string.logout),
                        color = ErrorRed
                    )
                }

                Spacer(Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(
                top = 22.dp,
                bottom = 8.dp
            )
        )
    }

    @Composable
    private fun <T> SelectorRow(
        icon: @Composable () -> Unit,
        title: String,
        subtitle: String,
        selected: String,
        options: List<Pair<String, T>>,
        onSelect: (T) -> Unit
    ) {
        var expanded by remember {
            mutableStateOf(false)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            icon()

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp)
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                TextButton(
                    onClick = {
                        expanded = true
                    }
                ) {
                    Text(
                        selected,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = {
                        expanded = false
                    }
                ) {
                    options.forEach { (label, value) ->
                        DropdownMenuItem(
                            text = {
                                Text(label)
                            },
                            onClick = {
                                onSelect(value)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun StreamingQuality.localizedLabel(): String =
        stringResource(
            when (this) {
                StreamingQuality.LOW -> R.string.quality_low
                StreamingQuality.NORMAL -> R.string.quality_normal
                StreamingQuality.HIGH -> R.string.quality_high
            }
        )

    @Composable
    private fun AppTheme.localizedLabel(): String =
        stringResource(
            when (this) {
                AppTheme.SYSTEM -> R.string.theme_system
                AppTheme.LIGHT -> R.string.theme_light
                AppTheme.DARK -> R.string.theme_dark
            }
        )
