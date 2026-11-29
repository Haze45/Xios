package com.yourapp.music.data.repository

import com.yourapp.music.core.util.Resource
import com.yourapp.music.data.mapper.toDomain
import com.yourapp.music.data.remote.supabase.ProfileApi
import com.yourapp.music.domain.model.UserStats
import com.yourapp.music.domain.repository.ProfileRepository
import com.yourapp.music.domain.repository.XiosProfile
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProfileRepositoryImpl @Inject constructor(
    private val profileApi: ProfileApi
) : ProfileRepository {

    override suspend fun getUserStats(
        userId: String
    ): Resource<UserStats> = try {
        val stats = profileApi
            .getProfileStats(userId)
            ?.toDomain() ?: UserStats()

        Resource.Success(stats)
    } catch (e: Exception) {
        Resource.Error(
            e.message ?: "Couldn't load profile stats",
            e
        )
    }

    override suspend fun getProfileDetails(
        userId: String
    ): Resource<XiosProfile> = try {
        val profile = profileApi.getProfile(userId)

        Resource.Success(
            XiosProfile(
                username = profile?.username.orEmpty(),
                photoUrl = profile?.photo_url
            )
        )
    } catch (e: Exception) {
        Resource.Error(
            e.message ?: "Couldn't load Xios profile",
            e
        )
    }

    override suspend fun updateProfileDetails(
        userId: String,
        username: String,
        photoUrl: String?
    ): Resource<Unit> = try {
        profileApi.updateProfileDetails(
            userId = userId,
            username = username,
            photoUrl = photoUrl
        )

        Resource.Success(Unit)
    } catch (e: Exception) {
        Resource.Error(
            e.message ?: "Couldn't update Xios profile",
            e
        )
    }

    override suspend fun syncProfileCounts(
        userId: String,
        followingCount: Int,
        playlistCount: Int
    ): Resource<Unit> = try {
        profileApi.upsertProfile(
            userId,
            followingCount,
            playlistCount
        )

        Resource.Success(Unit)
    } catch (e: Exception) {
        Resource.Error(
            e.message ?: "Couldn't sync profile",
            e
        )
    }

    override suspend fun uploadProfilePhoto(
        userId: String,
        bytes: ByteArray
    ): Resource<String> = try {
        Resource.Success(
            profileApi.uploadProfilePhoto(userId, bytes)
        )
    } catch (e: Exception) {
        Resource.Error(
            e.message ?: "Couldn't upload photo",
            e
        )
    }
}
