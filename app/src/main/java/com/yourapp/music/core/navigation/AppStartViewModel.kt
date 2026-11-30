package com.yourapp.music.core.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yourapp.music.data.local.datastore.SettingsDataStore
import com.yourapp.music.domain.usecase.auth.GetCurrentUserUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppStartViewModel @Inject constructor(
    private val getCurrentUserUseCase: GetCurrentUserUseCase,
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    private val _startDestination =
        MutableStateFlow<String?>(null)

    val startDestination = _startDestination.asStateFlow()

    init {
        viewModelScope.launch {
            val currentUser = getCurrentUserUseCase()

            val biometricEnabled =
                settingsDataStore.biometricLoginEnabled.first()

            _startDestination.value = when {
                currentUser == null -> Screen.Login.route

                biometricEnabled -> Screen.BiometricLock.route

                else -> "main"
            }
        }
    }

    fun checkBiometricEnabled(
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val currentUser = getCurrentUserUseCase()

            val enabled =
                settingsDataStore.biometricLoginEnabled.first()

            onResult(currentUser != null && enabled)
        }
    }
}