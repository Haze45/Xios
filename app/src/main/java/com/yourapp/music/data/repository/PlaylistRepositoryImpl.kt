package com.yourapp.music.data.repository

import com.yourapp.music.core.util.Resource
import com.yourapp.music.data.local.dao.PlaylistDao
import com.yourapp.music.data.mapper.toDomain
import com.yourapp.music.data.mapper.toEntity
import com.yourapp.music.data.remote.supabase.PlaylistApi
import com.yourapp.music.data.remote.supabase.dto.PlaylistDto
import com.yourapp.music.domain.model.Playlist
import com.yourapp.music.domain.repository.PlaylistRepository
import com.yourapp.music.domain.repository.SongRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaylistRepositoryImpl @Inject constructor(
    private val playlistApi: PlaylistApi,
    private val playlistDao: PlaylistDao,
    private val songRepository: SongRepository
) : PlaylistRepository {

    override fun getAllPlaylists(): Flow<List<Playlist>> =
        playlistDao.getAllPlaylists()
            .map { list -> list.map { it.toDomain() } }

    override fun observeUserPlaylists(userId: String): Flow<List<Playlist>> =
        playlistDao.getPlaylistsByOwner(userId)
            .map { list -> list.map { it.toDomain() } }

    override fun observePlaylistById(id: String): Flow<Playlist?> =
        playlistDao.getPlaylistByIdFlow(id)
            .map { it?.toDomain() }

    override suspend fun getTopDailyPlaylists(): Resource<List<Playlist>> =
        try {
            Resource.Success(
                playlistApi.getTopDailyPlaylists()
                    .map { it.toDomain() }
            )
        } catch (e: Exception) {
            Resource.Error(
                e.message
                    ?: "Couldn't load daily playlists",
                e
            )
        }

    override suspend fun getUserPlaylists(
        userId: String
    ): Resource<List<Playlist>> =
        try {
            val remote =
                playlistApi.getUserPlaylists(userId)

            val mergedPlaylists = remote.map { playlist ->
                val merged = mergeRemotePlaylist(playlist)

                playlistDao.upsertPlaylists(
                    listOf(merged)
                )

                merged.toDomain()
            }

            Resource.Success(mergedPlaylists)
        } catch (e: Exception) {
            Resource.Error(
                e.message ?: "Couldn't load your playlists",
                e
            )
        }

    override suspend fun getPlaylistById(id: String): Playlist? =
        playlistDao.getPlaylistById(id)?.toDomain()

    override suspend fun createPlaylist(
        title: String,
        ownerId: String
    ): Resource<Playlist> = try {
        val dto = PlaylistDto(
            id = UUID.randomUUID().toString(),
            title = title,
            owner_id = ownerId,
            owner_name = "",
            cover_url = "",
            song_count = 0
        )

        val created = playlistApi.createPlaylist(dto)
        playlistDao.upsertPlaylists(
            listOf(created.toEntity())
        )

        Resource.Success(created.toDomain())
    } catch (e: Exception) {
        Resource.Error(
            e.message ?: "Couldn't create playlist",
            e
        )
    }

    override suspend fun addSongToPlaylist(
        playlistId: String,
        songId: String
    ): Resource<Unit> {

        // Device songs are stored only in Room.
        if (songId.startsWith("device_")) {
            return addDeviceSongToPlaylist(
                playlistId,
                songId
            )
        }

        return try {
            val remotePlaylist =
                playlistApi.getPlaylistById(playlistId)
                    ?: return Resource.Error("Playlist not found")

            val remoteIds =
                remotePlaylist.song_ids.filterNot {
                    it.startsWith("device_")
                }

            if (songId in remoteIds) {
                return Resource.Success(Unit)
            }

            applyUpdatedSongIds(
                playlistId = playlistId,
                remotePlaylist = remotePlaylist,
                updatedSongIds = remoteIds + songId
            )

            Resource.Success(Unit)
        } catch (e: Exception) {
            Resource.Error(
                e.message
                    ?: "Couldn't add song to playlist",
                e
            )
        }
    }

    private suspend fun addDeviceSongToPlaylist(
        playlistId: String,
        songId: String
    ): Resource<Unit> {
        return try {
            val playlist =
                playlistDao.getPlaylistById(playlistId)
                    ?: return Resource.Error("Playlist not found")

            val song =
                songRepository.getSongById(songId)
                    ?: return Resource.Error("Device song not found")

            if (songId in playlist.songIds) {
                return Resource.Success(Unit)
            }

            val updatedIds =
                (playlist.songIds + songId).distinct()

            val updatedPlaylist = playlist.copy(
                songIds = updatedIds,
                songCount = updatedIds.size,
                coverUrl = song.albumArtUrl
                    .takeIf { it.isNotBlank() }
                    ?: playlist.coverUrl
            )

            playlistDao.upsertPlaylists(
                listOf(updatedPlaylist)
            )

            Resource.Success(Unit)
        } catch (e: Exception) {
            Resource.Error(
                e.message
                    ?: "Couldn't add device song to playlist",
                e
            )
        }
    }

    override suspend fun removeSongFromPlaylist(
        playlistId: String,
        songId: String
    ): Resource<Unit> {

        // Removing a Device song must never call Supabase.
        if (songId.startsWith("device_")) {
            return removeDeviceSongFromPlaylist(
                playlistId,
                songId
            )
        }

        return try {
            val remotePlaylist =
                playlistApi.getPlaylistById(playlistId)
                    ?: return Resource.Error("Playlist not found")

            val remoteIds =
                remotePlaylist.song_ids.filterNot {
                    it.startsWith("device_")
                }

            if (songId !in remoteIds) {
                return Resource.Success(Unit)
            }

            applyUpdatedSongIds(
                playlistId = playlistId,
                remotePlaylist = remotePlaylist,
                updatedSongIds = remoteIds - songId
            )

            Resource.Success(Unit)
        } catch (e: Exception) {
            Resource.Error(
                e.message
                    ?: "Couldn't remove song from playlist",
                e
            )
        }
    }

    private suspend fun removeDeviceSongFromPlaylist(
        playlistId: String,
        songId: String
    ): Resource<Unit> {
        return try {
            val playlist =
                playlistDao.getPlaylistById(playlistId)
                    ?: return Resource.Error("Playlist not found")

            if (songId !in playlist.songIds) {
                return Resource.Success(Unit)
            }

            val updatedIds = playlist.songIds - songId

            val newCover = findCover(updatedIds)

            playlistDao.upsertPlaylists(
                listOf(
                    playlist.copy(
                        songIds = updatedIds,
                        songCount = updatedIds.size,
                        coverUrl = newCover
                    )
                )
            )

            Resource.Success(Unit)
        } catch (e: Exception) {
            Resource.Error(
                e.message ?: "Couldn't remove device song",
                e
            )
        }
    }

    /**
     * Remote song IDs go to Supabase.
     * Device song IDs remain exclusively in the Room cache.
     */
    private suspend fun applyUpdatedSongIds(
        playlistId: String,
        remotePlaylist: PlaylistDto,
        updatedSongIds: List<String>
    ) {
        val localDeviceIds =
            playlistDao.getPlaylistById(playlistId)
                ?.songIds
                ?.filter { it.startsWith("device_") }
                .orEmpty()

        // Only online song IDs are sent to Supabase.
        val onlineIds = updatedSongIds.filterNot {
            it.startsWith("device_")
        }

        // Keep both types in the local Room playlist.
        val combinedIds =
            (onlineIds + localDeviceIds).distinct()

        // Remote cover must never contain a local content:// URI.
        val remoteCover = findCover(onlineIds)
            .ifBlank {
                remotePlaylist.cover_url.takeIf {
                    it.startsWith("https://") ||
                            it.startsWith("http://")
                }.orEmpty()
            }

        // Local cover can use Device artwork.
        val localCover = findCover(combinedIds)
            .ifBlank { remoteCover }

        // Update Supabase with online information only.
        playlistApi.updatePlaylistSongIds(
            playlistId = playlistId,
            songIds = onlineIds,
            songCount = onlineIds.size,
            coverUrl = remoteCover
        )

        // Preserve Device entries in Room.
        val updatedEntity = remotePlaylist.toEntity().copy(
            songIds = combinedIds,
            songCount = combinedIds.size,
            coverUrl = localCover
        )

        playlistDao.upsertPlaylists(
            listOf(updatedEntity)
        )
    }

    /**
     * Preserve local Device song IDs when refreshing remote playlists.
     * Also recovers valid Device IDs from older cached/remote entries.
     */
    private suspend fun mergeRemotePlaylist(
        remote: PlaylistDto
    ): com.yourapp.music.data.local.entity.PlaylistEntity {

        val existing =
            playlistDao.getPlaylistById(remote.id)

        val cachedDeviceIds =
            existing?.songIds
                ?.filter { it.startsWith("device_") }
                .orEmpty()

        val legacyDeviceIds =
            remote.song_ids.filter {
                it.startsWith("device_")
            }

        val validDeviceIds =
            (cachedDeviceIds + legacyDeviceIds)
                .distinct()
                .filter { songRepository.getSongById(it) != null }

        val onlineIds =
            remote.song_ids.filterNot {
                it.startsWith("device_")
            }

        val combinedIds =
            (onlineIds + validDeviceIds).distinct()

        val cover = findCover(combinedIds)
            .ifBlank { remote.cover_url }

        return remote.toEntity().copy(
            songIds = combinedIds,
            songCount = combinedIds.size,
            coverUrl = cover
        )
    }

    private suspend fun findCover(
        songIds: List<String>
    ): String {
        for (id in songIds.asReversed()) {
            val artwork = songRepository.getSongById(id)
                ?.albumArtUrl
                ?.takeIf { it.isNotBlank() }

            if (artwork != null) return artwork
        }

        return ""
    }

    override suspend fun removeDeviceSongsFromPlaylists(
        songIds: List<String>
    ) {
        if (songIds.isEmpty()) return

        val removedIds = songIds.toSet()
        val playlists = playlistDao.getAllPlaylistsOnce()

        playlists.forEach { playlist ->
            val updatedIds =
                playlist.songIds.filterNot {
                    it in removedIds
                }

            if (updatedIds.size != playlist.songIds.size) {
                playlistDao.upsertPlaylists(
                    listOf(
                        playlist.copy(
                            songIds = updatedIds,
                            songCount = updatedIds.size,
                            coverUrl = findCover(updatedIds)
                        )
                    )
                )
            }
        }
    }

    override suspend fun renamePlaylist(
        playlistId: String,
        newTitle: String
    ): Resource<Unit> = try {
        playlistApi.renamePlaylist(playlistId, newTitle)

        val existing =
            playlistDao.getPlaylistById(playlistId)

        if (existing != null) {
            playlistDao.upsertPlaylists(
                listOf(existing.copy(title = newTitle))
            )
        }

        Resource.Success(Unit)
    } catch (e: Exception) {
        Resource.Error(
            e.message ?: "Couldn't rename playlist",
            e
        )
    }

    override suspend fun deletePlaylist(
        playlistId: String
    ): Resource<Unit> =
        try {
            playlistApi.deletePlaylist(playlistId)
            playlistDao.deletePlaylist(playlistId)
            Resource.Success(Unit)
        } catch (e: Exception) {
            Resource.Error(
                e.message ?: "Couldn't delete playlist",
                e
            )
        }

    override suspend fun refreshPlaylists(): Resource<Unit> =
        try {
            val remote = playlistApi.getAllPlaylists()

            remote.forEach { playlist ->
                playlistDao.upsertPlaylists(
                    listOf(mergeRemotePlaylist(playlist))
                )
            }

            Resource.Success(Unit)
        } catch (e: Exception) {
            Resource.Error(
                e.message ?: "Couldn't refresh playlists",
                e
            )
        }
}
