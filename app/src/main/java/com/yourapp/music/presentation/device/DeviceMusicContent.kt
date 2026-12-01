package com.yourapp.music.presentation.device

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yourapp.music.domain.model.Song
import com.yourapp.music.domain.usecase.song.SongSearchMatcher
import com.yourapp.music.presentation.components.ShimmerSongRow
import com.yourapp.music.presentation.components.SongListItem

@Composable
fun DeviceMusicContent(
    modifier: Modifier = Modifier,
    searchQuery: String,
    onSongClick: (Song, List<Song>) -> Unit,
    currentlyPlayingSongId: String?,
    isPlaying: Boolean,
    viewModel: DeviceMusicViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    var showSortMenu by remember {
        mutableStateOf(false)
    }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Shared fuzzy search used by Xios online search.
    val filteredSongs = remember(state.songs, searchQuery) {
        if (searchQuery.isBlank()) {
            state.songs
        } else {
            SongSearchMatcher.search(
                songs = state.songs,
                rawQuery = searchQuery
            )
        }
    }

    val audioPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                audioPermission
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            hasPermission = granted
        }

    // Recheck permission when returning from Android Settings.
    DisposableEffect(
        lifecycleOwner,
        audioPermission,
        hasPermission
    ) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    if (hasPermission) {
                        viewModel.startObservingDeviceMusic()
                    }
                }

                Lifecycle.Event.ON_RESUME -> {
                    val permissionGranted =
                        ContextCompat.checkSelfPermission(
                            context,
                            audioPermission
                        ) == PackageManager.PERMISSION_GRANTED

                    hasPermission = permissionGranted

                    if (permissionGranted) {
                        viewModel.loadDeviceSongs()
                    }
                }

                Lifecycle.Event.ON_STOP -> {
                    viewModel.stopObservingDeviceMusic()
                }

                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        // Handle the case where the screen is already active.
        if (
            hasPermission &&
            lifecycleOwner.lifecycle.currentState.isAtLeast(
                Lifecycle.State.STARTED
            )
        ) {
            viewModel.startObservingDeviceMusic()
        }

        if (
            hasPermission &&
            lifecycleOwner.lifecycle.currentState.isAtLeast(
                Lifecycle.State.RESUMED
            )
        ) {
            viewModel.loadDeviceSongs()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopObservingDeviceMusic()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
    ) {
        when {
            !hasPermission -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Access your device music",
                        style = MaterialTheme.typography.titleLarge
                    )

                    Spacer(Modifier.height(8.dp))

                    Text(
                        text = "Allow Xios to find audio files stored on your phone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(16.dp))

                    Button(
                        onClick = {
                            permissionLauncher.launch(
                                audioPermission
                            )
                        }
                    ) {
                        Text("Allow access")
                    }
                }
            }

            // Initial loading: show shimmer placeholders.
            state.isLoading && state.songs.isEmpty() -> {
                LazyColumn(
                    modifier = Modifier.weight(1f)
                ) {
                    items(6) {
                        ShimmerSongRow()
                    }
                }
            }

            state.errorMessage != null && state.songs.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = state.errorMessage
                            ?: "Unable to load device music.",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            state.songs.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No music found on this device.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            filteredSongs.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No matching songs found.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${filteredSongs.size} songs",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            IconButton(
                                onClick = {
                                    showSortMenu = true
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Sort,
                                    contentDescription = "Sort songs"
                                )
                            }

                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = {
                                    showSortMenu = false
                                }
                            ) {
                                DeviceSortOrder.entries.forEach { sortOrder ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(sortOrder.label)
                                        },
                                        onClick = {
                                            showSortMenu =
                                                false
                                            viewModel.changeSortOrder(
                                                sortOrder
                                            )
                                        },
                                        trailingIcon = {
                                            if (
                                                state.sortOrder == sortOrder
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = "Selected"
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = {
                                viewModel.loadDeviceSongs()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh device music"
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 160.dp)
                ) {
                    items(
                        items = filteredSongs,
                        key = { it.id }
                    ) { song ->
                        SongListItem(
                            song = song,
                            onClick = {
                                onSongClick(
                                    song,
                                    state.songs
                                )
                            },
                            onPlayClick = {
                                onSongClick(
                                    song,
                                    state.songs
                                )
                            },
                            isCurrentSong =
                                currentlyPlayingSongId == song.id,
                            isActivelyPlaying =
                                currentlyPlayingSongId == song.id && isPlaying
                        )
                    }

                    // Refresh loading: keep old songs visible and show shimmer rows.
                    if (state.isLoading) {
                        items(3) {
                            ShimmerSongRow()
                        }
                    }

                    if (state.errorMessage != null) {
                        item {
                            Text(
                                text = state.errorMessage
                                    ?: "Unable to refresh device music.",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(
                                    vertical = 12.dp
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
