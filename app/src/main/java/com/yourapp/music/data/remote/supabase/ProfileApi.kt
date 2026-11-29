package com.yourapp.music.data.remote.supabase

import com.yourapp.music.core.util.Constants
import com.yourapp.music.data.remote.supabase.dto.ProfileDto
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.storage.storage
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProfileApi @Inject constructor(
    private val supabase: SupabaseClient
) {
    suspend fun getProfile(userId: String): ProfileDto? =
        supabase.from(Constants.PROFILES_TABLE)
            .select(Columns.ALL) {
                filter {
                    eq("user_id", userId)
                }
            }
            .decodeSingleOrNull()

    suspend fun getProfileStats(userId: String): ProfileDto? =
        getProfile(userId)

    suspend fun upsertProfile(
        userId: String,
        followingCount: Int,
        playlistCount: Int
    ) {
        val existing = getProfile(userId)

        supabase.from(Constants.PROFILES_TABLE).upsert(
            ProfileDto(
                user_id = userId,
                following_count = followingCount,
                followers_count = existing?.followers_count
                    ?: 0,
                playlist_count = playlistCount,
                username = existing?.username,
                photo_url = existing?.photo_url
            )
        )
    }

    suspend fun updateProfileDetails(
        userId: String,
        username: String,
        photoUrl: String?
    ) {
        val existing = getProfile(userId)

        supabase.from(Constants.PROFILES_TABLE).upsert(
            ProfileDto(
                user_id = userId,
                following_count = existing?.following_count
                    ?: 0,
                followers_count = existing?.followers_count
                    ?: 0,
                playlist_count = existing?.playlist_count
                    ?: 0,
                username = username.trim(),
                photo_url = photoUrl
            )
        )
    }

    suspend fun uploadProfilePhoto(
        userId: String,
        bytes: ByteArray
    ): String {
        val bucket = supabase.storage
            .from(Constants.PROFILE_PHOTOS_BUCKET)

        val path = "$userId.jpg"

        bucket.upload(
            path,
            bytes,
            upsert = true
        )

        return bucket.publicUrl(path)
    }
}
