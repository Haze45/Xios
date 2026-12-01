package com.yourapp.music.domain.usecase.song

import com.yourapp.music.domain.model.Song
import com.yourapp.music.domain.repository.FavoriteRepository
import com.yourapp.music.domain.repository.PlaylistRepository
import com.yourapp.music.domain.repository.SongRepository
import javax.inject.Inject

class SyncDeviceSongsUseCase @Inject constructor(
    private val songRepository: SongRepository,
    private val favoriteRepository: FavoriteRepository,
    private val playlistRepository: PlaylistRepository
) {
    suspend operator fun invoke(
        songs: List<Song>
    ): List<String> {

        val removedSongIds =
            songRepository.syncDeviceSongs(songs)

        if (removedSongIds.isNotEmpty()) {
            favoriteRepository.removeDeviceFavorites(
                removedSongIds
            )

            playlistRepository.removeDeviceSongsFromPlaylists(
                removedSongIds
            )
        }

        return removedSongIds
    }
}