package com.yourapp.music.presentation.device

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yourapp.music.domain.model.Song
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import androidx.core.net.toUri
import com.yourapp.music.domain.usecase.song.SyncDeviceSongsUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds

enum class DeviceSortOrder(
    val label: String
) {
    RECENTLY_ADDED("Recently added"),
    TITLE("Title (A–Z)"),
    ARTIST("Artist (A–Z)")
}

data class DeviceMusicUiState(
    val songs: List<Song> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val sortOrder: DeviceSortOrder = DeviceSortOrder.RECENTLY_ADDED
)

@HiltViewModel
class DeviceMusicViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val syncDeviceSongsUseCase: SyncDeviceSongsUseCase
) : ViewModel() {

    private val _uiState =
        MutableStateFlow(DeviceMusicUiState())
    val uiState = _uiState.asStateFlow()

    private var loadSongsJob: Job? = null
    private var contentObserver: ContentObserver? = null
    private var refreshDebounceJob: Job? = null

    override fun onCleared() {
        stopObservingDeviceMusic()
        loadSongsJob?.cancel()
        super.onCleared()
    }

    fun loadDeviceSongs() {
        loadSongsJob?.cancel()

        loadSongsJob = viewModelScope.launch {
            val selectedSortOrder = _uiState.value.sortOrder

            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null
                )
            }

            try {
                val songs = withContext(Dispatchers.IO) {
                    queryDeviceSongs(selectedSortOrder)
                }

                syncDeviceSongsUseCase(songs)

                _uiState.update {
                    it.copy(
                        songs = songs,
                        isLoading = false,
                        errorMessage = null
                    )
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = exception.localizedMessage
                            ?: "Unable to load device music."
                    )
                }
            }
        }
    }

    private fun queryDeviceSongs(sortOrder: DeviceSortOrder): List<Song> {
        val collection =
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID
        )

        val selection =
            "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND " +
                    "${MediaStore.Audio.Media.DURATION} > 0"

        val mediaSortOrder = when (sortOrder) {
            DeviceSortOrder.RECENTLY_ADDED ->
                "${MediaStore.Audio.Media.DATE_ADDED} DESC"

            DeviceSortOrder.TITLE ->
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

            DeviceSortOrder.ARTIST ->
                "${MediaStore.Audio.Media.ARTIST} COLLATE NOCASE ASC"
        }

        val songs = mutableListOf<Song>()

        val cursor = context.contentResolver.query(
            collection,
            projection,
            selection,
            null,
            mediaSortOrder
        ) ?: throw IllegalStateException(
            "Unable to read music from device storage."
        )

        cursor.use {

            val idColumn =
                cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)

            val titleColumn =
                cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)

            val artistColumn =
                cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)

            val albumColumn =
                cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)

            val durationColumn =
                cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

            val albumIdColumn =
                cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)

            while (cursor.moveToNext()) {
                val mediaId = cursor.getLong(idColumn)
                val albumId = cursor.getLong(albumIdColumn)

                val audioUri = ContentUris.withAppendedId(
                    collection,
                    mediaId
                )

                val albumArtUri =
                    if (albumId > 0L) {
                        ContentUris.withAppendedId(
                            "content://media/external/audio/albumart".toUri(),
                            albumId
                        ).toString()
                    } else {
                        ""
                    }

                val title = cursor.getString(titleColumn)
                    ?.takeIf { it.isNotBlank() }
                    ?: "Unknown title"

                val artist = cursor.getString(artistColumn)
                    ?.takeIf {
                        it.isNotBlank() && it != "<unknown>"
                    }
                    ?: "Unknown artist"

                val album =
                    cursor.getString(albumColumn) ?: ""

                val duration =
                    cursor.getLong(durationColumn)

                songs.add(
                    Song(
                        id = "device_$mediaId",
                        title = title,
                        artist = artist,
                        album = album,
                        albumArtUrl = albumArtUri,
                        audioUrl = audioUri.toString(),
                        durationMs = duration
                    )
                )
            }
        }

        return songs
    }

    fun changeSortOrder(sortOrder: DeviceSortOrder) {
        if (_uiState.value.sortOrder == sortOrder) return

        _uiState.update {
            it.copy(sortOrder = sortOrder)
        }

        loadDeviceSongs()
    }

    fun startObservingDeviceMusic() {
        if (contentObserver != null) return

        try {
            val observer = object : ContentObserver(
                Handler(Looper.getMainLooper())
            ) {
                override fun onChange(selfChange: Boolean) {
                    super.onChange(selfChange)
                    scheduleDeviceMusicRefresh()
                }
            }

            context.contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )

            contentObserver = observer

        } catch (_: SecurityException) {
            contentObserver = null
        }
    }

    fun stopObservingDeviceMusic() {
        refreshDebounceJob?.cancel()
        refreshDebounceJob = null

        contentObserver?.let { observer ->
            context.contentResolver.unregisterContentObserver(
                observer
            )
        }

        contentObserver = null
    }

    private fun scheduleDeviceMusicRefresh() {
        refreshDebounceJob?.cancel()

        refreshDebounceJob = viewModelScope.launch {
            delay(700.milliseconds)

            loadDeviceSongs()
        }
    }
}
