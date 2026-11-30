package com.yourapp.music.presentation.auth.register

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.yourapp.music.R
import com.yourapp.music.presentation.components.AppMessageText
import com.yourapp.music.core.theme.BackgroundBlack
import com.yourapp.music.core.theme.TextSecondary
import com.yourapp.music.presentation.auth.GoogleSignInButton
import android.util.Patterns
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.platform.LocalUriHandler

@Composable
fun RegisterScreen(
    onRegisterSuccess: () -> Unit,
    onNavigateToLogin: () -> Unit,
    viewModel: RegisterViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val uriHandler = LocalUriHandler.current

    val privacyPolicyUrl =
        "https://sites.google.com/view/victer/privacy-policy"

    val termsOfServiceUrl =
        "https://sites.google.com/view/victer/terms-of-service"
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember {
        mutableStateOf(
            false
        )
    }
    var linkPasswordVisible by remember {
        mutableStateOf(
            false
        )
    }

    LaunchedEffect(state.isRegisterSuccessful) {
        if (state.isRegisterSuccessful) {
            onRegisterSuccess()
        }
    }

    // Email verification confirmation
    if (state.isVerificationEmailSent) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(BackgroundBlack)
                .systemBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Verify your email",
                style = MaterialTheme.typography.headlineMedium
            )

            Spacer(Modifier.height(16.dp))

            Text(
                text = "We've sent a verification link to ${state.email}. " +
                        "Please open your inbox and verify your email address. " +
                        "After verification, return to the login screen.",
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary
            )

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = onNavigateToLogin,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text("Go to login")
            }
        }

        return
    }

    // Google account linking dialog
    if (state.showGoogleLinkDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!state.isLoading) {
                    viewModel.dismissGoogleLinkDialog()
                }
            },
            title = {
                Text(
                    stringResource(R.string.link_google_account_title)
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(
                        12.dp
                    )
                ) {
                    Text(
                        stringResource(
                            R.string.link_google_account_message,
                            state.pendingGoogleEmail.orEmpty()
                        )
                    )

                    OutlinedTextField(
                        value = state.googleLinkPassword,
                        onValueChange =
                            viewModel::onGoogleLinkPasswordChange,
                        label = {
                            Text(stringResource(R.string.password))
                        },
                        visualTransformation = if (linkPasswordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = {
                                linkPasswordVisible =
                                    !linkPasswordVisible
                            }) {
                                Icon(
                                    imageVector = if (linkPasswordVisible) {
                                        Icons.Filled.VisibilityOff
                                    } else {
                                        Icons.Filled.Visibility
                                    },
                                    contentDescription = if (linkPasswordVisible) {
                                        "Hide password"
                                    } else {
                                        "Show password"
                                    }
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password
                        ),
                        singleLine = true,
                        enabled = !state.isLoading,
                        modifier = Modifier.fillMaxWidth()
                    )

                    state.errorMessage?.let { message ->
                        AppMessageText(
                            message,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = viewModel::confirmGoogleAccountLink,
                    enabled = !state.isLoading
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(stringResource(R.string.link_account))
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissGoogleLinkDialog,
                    enabled = !state.isLoading
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundBlack)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription =
                stringResource(R.string.xios_logo_description),
            modifier = Modifier.size(130.dp)
        )

        Spacer(Modifier.height(14.dp))

        Text(
            stringResource(R.string.create_account),
            style = MaterialTheme.typography.headlineLarge
        )

        Spacer(Modifier.height(6.dp))

        Text(
            stringResource(R.string.register_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )

        Spacer(Modifier.height(22.dp))

        OutlinedTextField(
            value = state.displayName,
            onValueChange = viewModel::onNameChange,
            label = { Text(stringResource(R.string.name)) },
            singleLine = true,
            enabled = !state.isLoading,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))

        val emailInvalid = state.email.isNotBlank() &&
                !Patterns.EMAIL_ADDRESS.matcher(state.email.trim())
                    .matches()

        OutlinedTextField(
            value = state.email,
            onValueChange = viewModel::onEmailChange,
            label = { Text(stringResource(R.string.email)) },
            isError = emailInvalid,
            supportingText = {
                if (emailInvalid) {
                    Text(stringResource(R.string.validation_invalid_email))
                }
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email
            ),
            singleLine = true,
            enabled = !state.isLoading,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))

        val password = state.password

        val passwordStrength = listOf(
            password.length >= 8,
            password.any { it.isUpperCase() },
            password.any { it.isLowerCase() },
            password.any { it.isDigit() },
            password.any { !it.isLetterOrDigit() }
        ).count { it }

        val passwordStrengthLabel = when {
            password.isEmpty() -> ""
            password.length < 6 -> stringResource(R.string.password_strength_weak)
            passwordStrength <= 2 -> stringResource(R.string.password_strength_weak)
            passwordStrength == 3 -> stringResource(R.string.password_strength_fair)
            passwordStrength == 4 -> stringResource(R.string.password_strength_good)
            else -> stringResource(R.string.password_strength_strong)
        }
        OutlinedTextField(
            value = state.password,
            onValueChange = viewModel::onPasswordChange,
            isError = state.password.isNotEmpty() &&
                    state.password.length < 6,
            supportingText = {
                if (state.password.isNotEmpty() &&
                    state.password.length < 6
                ) {
                    Text(stringResource(R.string.validation_password_min_length))
                }
            },
            label = { Text(stringResource(R.string.password)) },
            visualTransformation = if (passwordVisible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            trailingIcon = {
                IconButton(onClick = {
                    passwordVisible = !passwordVisible
                }) {
                    Icon(
                        imageVector = if (passwordVisible) {
                            Icons.Filled.VisibilityOff
                        } else {
                            Icons.Filled.Visibility
                        },
                        contentDescription = if (passwordVisible) {
                            "Hide password"
                        } else {
                            "Show password"
                        }
                    )
                }
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password
            ),
            singleLine = true,
            enabled = !state.isLoading,
            modifier = Modifier.fillMaxWidth()
        )
        if (password.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                LinearProgressIndicator(
                    progress = { passwordStrength / 5f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                    color = when {
                        passwordStrength <= 2 ->
                            MaterialTheme.colorScheme.error

                        passwordStrength == 3 ->
                            MaterialTheme.colorScheme.tertiary

                        passwordStrength == 4 ->
                            MaterialTheme.colorScheme.secondary

                        else ->
                            MaterialTheme.colorScheme.primary
                    },
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = ProgressIndicatorDefaults.LinearStrokeCap,
                )

                Spacer(Modifier.height(5.dp))

                Text(
                    text = passwordStrengthLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = state.confirmPassword,
            onValueChange = viewModel::onConfirmPasswordChange,
            isError = state.confirmPassword.isNotEmpty() &&
                    state.confirmPassword != state.password,
            supportingText = {
                if (state.confirmPassword.isNotEmpty() &&
                    state.confirmPassword != state.password
                ) {
                    Text(stringResource(R.string.validation_password_mismatch))
                }
            },
            label = {
                Text(stringResource(R.string.confirm_password))
            },
            visualTransformation = if (confirmPasswordVisible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            trailingIcon = {
                IconButton(onClick = {
                    confirmPasswordVisible =
                        !confirmPasswordVisible
                }) {
                    Icon(
                        imageVector = if (confirmPasswordVisible) {
                            Icons.Filled.VisibilityOff
                        } else {
                            Icons.Filled.Visibility
                        },
                        contentDescription = if (confirmPasswordVisible) {
                            "Hide password"
                        } else {
                            "Show password"
                        }
                    )
                }
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password
            ),
            singleLine = true,
            enabled = !state.isLoading,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = state.hasAcceptedTerms,
                onCheckedChange = viewModel::onTermsAcceptanceChange,
                enabled = !state.isLoading
            )

            Text(
                text = stringResource(R.string.terms_acceptance_label),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = {
                    uriHandler.openUri(termsOfServiceUrl)
                }
            ) {
                Text(
                    text = stringResource(R.string.terms_of_service),
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Text(
                text = "•",
                color = TextSecondary
            )

            TextButton(
                onClick = {
                    uriHandler.openUri(privacyPolicyUrl)
                }
            ) {
                Text(
                    text = stringResource(R.string.privacy_policy),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        state.errorMessage?.let { message ->
            Spacer(Modifier.height(10.dp))

            AppMessageText(
                message,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.height(18.dp))

        Button(
            onClick = viewModel::register,
            enabled = !state.isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            if (state.isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp
                )

                Spacer(Modifier.width(10.dp))

                Text(
                    stringResource(R.string.creating_account_loading)
                )
            } else {
                Text(stringResource(R.string.sign_up))
            }
        }

        Spacer(Modifier.height(16.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            HorizontalDivider(
                Modifier.weight(1f),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            Text(
                stringResource(R.string.or),
                modifier = Modifier.padding(horizontal = 14.dp),
                color = TextSecondary
            )

            HorizontalDivider(
                Modifier.weight(1f),
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }

        Spacer(Modifier.height(16.dp))

        GoogleSignInButton(
            enabled = !state.isLoading,
            isLoading = state.isLoading,
            onLoadingChange = viewModel::setGoogleLoading,
            onTokenReceived = { token, email ->
                viewModel.registerWithGoogle(
                    idToken = token,
                    googleEmail = email
                )
            },
            onError = viewModel::onGoogleError
        )

        Spacer(Modifier.height(14.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.have_account_prompt),
                color = TextSecondary
            )

            TextButton(
                onClick = onNavigateToLogin,
                enabled = !state.isLoading
            ) {
                Text(
                    stringResource(R.string.log_in),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
