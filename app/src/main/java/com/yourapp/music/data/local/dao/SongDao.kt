package com.yourapp.music.data.local.dao

import androidx.room.*
import com.yourapp.music.data.local.entity.SongEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SongDao {

    // Online songs only: keeps Device music out of Home's All section.
    @Query("SELECT * FROM songs WHERE id NOT LIKE 'device_%'")
    fun getAllSongs(): Flow<List<SongEntity>>

    // Used by playlist details, where both online and Device songs are needed.
    @Query("SELECT * FROM songs")
    fun getAllSongsIncludingDevice(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE id = :songId")
    suspend fun getSongById(songId: String): SongEntity?

    @Query(
        """
        SELECT * FROM songs
        WHERE id NOT LIKE 'device_%'
        AND (
            title LIKE '%' || :query || '%'
            OR artist LIKE '%' || :query || '%'
            OR genre LIKE '%' || :query || '%'
        )
    """
    )
    fun searchSongs(query: String): Flow<List<SongEntity>>

    @Upsert
    suspend fun upsertSongs(songs: List<SongEntity>)

    @Query("SELECT id FROM songs WHERE id LIKE 'device_%'")
    suspend fun getDeviceSongIds(): List<String>

    @Query("DELETE FROM songs WHERE id IN (:songIds)")
    suspend fun deleteSongsByIds(songIds: List<String>)

    @Query("DELETE FROM songs")
    suspend fun clearAll()
}
