package com.yourapp.music.domain.repository

import com.yourapp.music.core.util.Resource
import com.yourapp.music.domain.model.UserStats

interface ProfileRepository {

    suspend fun getUserStats(
        userId: String
    ): Resource<UserStats>

    /**
     * Retrieves the custom Xios username and profile photo URL.
     */
    suspend fun getProfileDetails(
        userId: String
    ): Resource<XiosProfile>

    /**
     * Saves the custom Xios username and profile photo URL.
     */
    suspend fun updateProfileDetails(
        userId: String,
        username: String,
        photoUrl: String?
    ): Resource<Unit>

    /** Writes the counts this app tracks locally back to Supabase. */
    suspend fun syncProfileCounts(
        userId: String,
        followingCount: Int,
        playlistCount: Int
    ): Resource<Unit>

    /** Uploads a photo to Storage and returns its public URL. */
    suspend fun uploadProfilePhoto(
        userId: String,
        bytes: ByteArray
    ): Resource<String>
}

data class XiosProfile(
    val username: String,
    val photoUrl: String?
)
