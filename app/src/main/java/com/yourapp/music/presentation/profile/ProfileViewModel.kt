package com.yourapp.music.presentation.profile

import android.content.Context
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yourapp.music.core.util.Resource
import com.yourapp.music.domain.repository.ProfileRepository
import com.yourapp.music.domain.usecase.artist.FollowArtistUseCase
import com.yourapp.music.domain.usecase.artist.GetFollowedArtistsUseCase
import com.yourapp.music.domain.usecase.artist.RefreshFollowedArtistsUseCase
import com.yourapp.music.domain.usecase.artist.UnfollowArtistUseCase
import com.yourapp.music.domain.usecase.auth.GetCurrentUserUseCase
import com.yourapp.music.domain.usecase.auth.LogoutUseCase
import com.yourapp.music.domain.usecase.playlist.GetUserPlaylistsUseCase
import com.yourapp.music.domain.usecase.playlist.ObserveUserPlaylistsUseCase
import com.yourapp.music.domain.usecase.profile.GetUserStatsUseCase
import com.yourapp.music.domain.usecase.profile.SyncProfileUseCase
import com.yourapp.music.domain.usecase.profile.UploadProfilePhotoUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    @param:ApplicationContext private val appContext: Context,
    private val getCurrentUserUseCase: GetCurrentUserUseCase,
    private val getUserStatsUseCase: GetUserStatsUseCase,
    private val getUserPlaylistsUseCase: GetUserPlaylistsUseCase,
    private val observeUserPlaylistsUseCase: ObserveUserPlaylistsUseCase,
    private val getFollowedArtistsUseCase: GetFollowedArtistsUseCase,
    private val refreshFollowedArtistsUseCase: RefreshFollowedArtistsUseCase,
    private val followArtistUseCase: FollowArtistUseCase,
    private val unfollowArtistUseCase: UnfollowArtistUseCase,
    private val uploadProfilePhotoUseCase: UploadProfilePhotoUseCase,
    private val syncProfileUseCase: SyncProfileUseCase,
    private val profileRepository: ProfileRepository,
    private val logoutUseCase: LogoutUseCase
) : ViewModel() {

    private val _uiState =
        MutableStateFlow(ProfileUiState())

    val uiState: StateFlow<ProfileUiState> =
        _uiState.asStateFlow()

    private val currentUser
        get() = getCurrentUserUseCase()

    private val userId: String?
        get() = currentUser?.uid

    init {
        loadXiosProfile()
        loadStats()
        loadPlaylists()
        observeFollowedArtists()
        refreshFollowedArtists()
        syncProfileCountsOnChange()
    }

    /**
     * Loads the Xios-owned profile from Supabase.
     * Firebase/Google display name and photo are deliberately
     * not used as the displayed Xios profile.
     */
    private fun loadXiosProfile() {
        val uid = userId ?: return

        viewModelScope.launch {
            when (
                val result =
                    profileRepository.getProfileDetails(uid)
            ) {
                is Resource.Success -> {
                    val savedProfile = result.data

                    // For existing accounts without a custom username,
                    // use the email prefix as a one-time fallback.
                    val fallbackName = currentUser
                        ?.email
                        ?.substringBefore("@")
                        ?.takeIf { it.isNotBlank() }
                        ?: "Xios User"

                    val username = savedProfile.username
                        .takeIf { it.isNotBlank() }
                        ?: fallbackName

                    _uiState.update {
                        it.copy(
                            displayName = username,
                            photoUrl = savedProfile.photoUrl
                        )
                    }

                    // Persist the fallback so future logins always
                    // load the same Xios username.
                    if (savedProfile.username.isBlank()) {
                        profileRepository.updateProfileDetails(
                            userId = uid,
                            username = username,
                            photoUrl = savedProfile.photoUrl
                        )
                    }
                }

                is Resource.Error -> {
                    _uiState.update {
                        it.copy(errorMessage = "error_generic")
                    }
                }

                is Resource.Loading -> Unit
            }
        }
    }

    /**
     * Synchronizes playlist and followed-artist counts.
     */
    private fun syncProfileCountsOnChange() {
        val uid = userId ?: return

        viewModelScope.launch {
            _uiState
                .map {
                    it.playlists.size to it.favoriteArtists.size
                }
                .distinctUntilChanged()
                .collect { (playlistCount, followingCount) ->
                    syncProfileUseCase(
                        uid,
                        followingCount,
                        playlistCount
                    )
                }
        }
    }

    private fun loadStats() {
        val uid = userId ?: return

        viewModelScope.launch {
            _uiState.update {
                it.copy(isLoading = true)
            }

            when (val result = getUserStatsUseCase(uid)) {
                is Resource.Success -> {
                    _uiState.update {
                        it.copy(
                            stats = result.data,
                            isLoading = false
                        )
                    }
                }

                is Resource.Error -> {
                    _uiState.update {
                        it.copy(
                            errorMessage = "error_generic",
                            isLoading = false
                        )
                    }
                }

                is Resource.Loading -> Unit
            }
        }
    }

    private fun loadPlaylists() {
        val uid = userId ?: return

        viewModelScope.launch {
            when (getUserPlaylistsUseCase(uid)) {
                is Resource.Error -> {
                    _uiState.update {
                        it.copy(errorMessage = "error_generic")
                    }
                }

                else -> Unit
            }

            observeUserPlaylistsUseCase(uid).collect { playlists ->
                _uiState.update {
                    it.copy(playlists = playlists)
                }
            }
        }
    }

    private fun observeFollowedArtists() {
        val uid = userId ?: return

        viewModelScope.launch {
            getFollowedArtistsUseCase(uid).collect { artists ->
                _uiState.update {
                    it.copy(favoriteArtists = artists)
                }
            }
        }
    }

    private fun refreshFollowedArtists() {
        val uid = userId ?: return

        viewModelScope.launch {
            refreshFollowedArtistsUseCase(uid)
        }
    }

    fun toggleFollow(
        artistId: String,
        isCurrentlyFollowing: Boolean
    ) {
        val uid = userId ?: return

        viewModelScope.launch {
            if (isCurrentlyFollowing) {
                unfollowArtistUseCase(artistId, uid)
            } else {
                followArtistUseCase(artistId, uid)
            }
        }
    }

    /**
     * Saves the Xios username and photo URL in Supabase.
     * Does not update Firebase or the Google profile.
     */
    fun updateProfile(
        displayName: String,
        photoUri: String?,
        onSaved: () -> Unit
    ) {
        val trimmedName = displayName.trim()

        if (trimmedName.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = "profile_name_empty")
            }
            return
        }

        val uid = userId ?: return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSaving = true,
                    errorMessage = null
                )
            }

            // Preserve the existing Xios photo if no new photo
            // was selected.
            var resolvedPhotoUrl = _uiState.value.photoUrl

            if (photoUri != null) {
                val bytes = try {
                    appContext.contentResolver
                        .openInputStream(photoUri.toUri())
                        ?.use { it.readBytes() }
                } catch (_: Exception) {
                    null
                }

                if (bytes == null) {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = "profile_photo_read_failed"
                        )
                    }
                    return@launch
                }

                when (
                    val uploadResult =
                        uploadProfilePhotoUseCase(
                            uid,
                            bytes
                        )
                ) {
                    is Resource.Success -> {
                        resolvedPhotoUrl = uploadResult.data
                    }

                    is Resource.Error -> {
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                errorMessage = "error_generic"
                            )
                        }
                        return@launch
                    }

                    is Resource.Loading -> Unit
                }
            }

            when (profileRepository.updateProfileDetails(
                        userId = uid,
                        username = trimmedName,
                        photoUrl = resolvedPhotoUrl
                    )
            ) {
                is Resource.Success -> {
                    _uiState.update {
                        it.copy(
                            displayName = trimmedName,
                            photoUrl = resolvedPhotoUrl,
                            isSaving = false,
                            errorMessage = null
                        )
                    }

                    onSaved()
                }

                is Resource.Error -> {
                    _uiState.update {
                        it.copy(
                            errorMessage = "error_generic",
                            isSaving = false
                        )
                    }
                }

                is Resource.Loading -> Unit
            }
        }
    }

    fun clearError() {
        _uiState.update {
            it.copy(errorMessage = null)
        }
    }

    fun logout() {
        logoutUseCase()
    }
}
