package com.yourapp.music.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.yourapp.music.R
import com.yourapp.music.core.theme.SurfaceElevated
import com.yourapp.music.core.theme.TextSecondary
import com.yourapp.music.domain.model.Song
import com.yourapp.music.presentation.components.AlbumCard
import com.yourapp.music.presentation.components.AppMessageText
import com.yourapp.music.presentation.components.FeaturedPlaylistCard
import com.yourapp.music.presentation.components.FilterPill
import com.yourapp.music.presentation.components.ShimmerAlbumCard
import com.yourapp.music.presentation.components.ShimmerSongCard
import com.yourapp.music.presentation.device.DeviceMusicContent

@Composable
fun HomeScreen(
    onSearchClick: () -> Unit,
    onProfileClick: () -> Unit,
    onFavoritesClick: () -> Unit,
    onAlbumClick: (String) -> Unit,
    currentlyPlayingSongId: String?,
    isPlaying: Boolean,
    onSongPlay: (Song, List<Song>) -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    var deviceSearchQuery by rememberSaveable {
        mutableStateOf("")
    }

    var showDeviceSearch by rememberSaveable {
        mutableStateOf(false)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {

        // Home header
        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.photoUrl != null) {
                AsyncImage(
                    model = state.photoUrl,
                    contentDescription = stringResource(R.string.my_profile),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onProfileClick)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(SurfaceElevated)
                        .clickable(onClick = onProfileClick)
                )
            }

            Row {
                IconButton(
                    onClick = {
                        if (state.selectedFilter == HomeFilter.DEVICE) {
                            showDeviceSearch =
                                !showDeviceSearch

                            if (!showDeviceSearch) {
                                deviceSearchQuery = ""
                            }
                        } else {
                            onSearchClick()
                        }
                    }
                ) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = stringResource(
                            R.string.search
                        )
                    )
                }

                IconButton(onClick = onFavoritesClick) {
                    Icon(
                        Icons.Filled.FavoriteBorder,
                        contentDescription = stringResource(
                            R.string.favorites
                        )
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (state.userName.isNotBlank()) {
            Text(
                text = stringResource(
                    R.string.home_greeting,
                    state.userName
                ),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        }

        Spacer(Modifier.height(16.dp))

        // All / Device filters
        LazyRow(
            modifier = Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(HomeFilter.entries.toList()) { filter ->
                FilterPill(
                    label = filter.localizedLabel(),
                    selected = state.selectedFilter == filter,
                    onClick = {
                        viewModel.onFilterSelected(filter)
                    }
                )
            }
        }

        if (
            state.selectedFilter == HomeFilter.DEVICE &&
            showDeviceSearch
        ) {
            OutlinedTextField(
                value = deviceSearchQuery,
                onValueChange = {
                    deviceSearchQuery = it
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                placeholder = {
                    Text("Search device music")
                },
                leadingIcon = {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = "Search device music"
                    )
                },
                trailingIcon = {
                    if (deviceSearchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                deviceSearchQuery = ""
                            }
                        ) {
                            Icon(
                                Icons.Filled.Clear,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.large
            )

            Spacer(Modifier.height(12.dp))
        }

        Spacer(Modifier.height(16.dp))

        when (state.selectedFilter) {

            HomeFilter.DEVICE -> {
                DeviceMusicContent(
                    modifier = Modifier.weight(1f),
                    searchQuery = deviceSearchQuery,
                    onSongClick = onSongPlay,
                    currentlyPlayingSongId = currentlyPlayingSongId,
                    isPlaying = isPlaying
                )
            }

            HomeFilter.ALL -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 160.dp)
                ) {

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.picked_for_you),
                            style = MaterialTheme.typography.titleLarge
                        )

                        TextButton(
                            onClick = viewModel::refreshPersonalizedRecommendations,
                            enabled = !state.isRecommendationsLoading
                        ) {
                            Text(
                                stringResource(R.string.refresh),
                                color = TextSecondary
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    when {
                        state.isRecommendationsLoading -> {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(
                                    12.dp
                                ),
                                userScrollEnabled = false
                            ) {
                                items(3) {
                                    ShimmerSongCard()
                                }
                            }
                        }

                        state.recommendedSongs.isNotEmpty() -> {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(
                                    12.dp
                                )
                            ) {
                                items(
                                    items = state.recommendedSongs,
                                    key = { it.id }
                                ) { song ->
                                    FeaturedPlaylistCard(
                                        title = song.title,
                                        description = stringResource(
                                            R.string.by_artist,
                                            song.artist
                                        ),
                                        imageUrl = song.albumArtUrl,
                                        isPlaying =
                                            currentlyPlayingSongId == song.id &&
                                                    isPlaying,
                                        onClick = {
                                            onSongPlay(
                                                song,
                                                state.recommendedSongs
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        state.recommendationMessage != null -> {
                            Text(
                                text = stringResource(
                                    when (state.recommendationMessage) {
                                        "recommendations_need_activity" ->
                                            R.string.recommendations_need_activity

                                        "recommendations_load_failed" ->
                                            R.string.recommendations_load_failed

                                        else -> R.string.error_generic
                                    }
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }

                    Spacer(Modifier.height(24.dp))

                    if (state.recentlyPlayedSongs.isNotEmpty()) {
                        Text(
                            stringResource(R.string.recently_played),
                            style = MaterialTheme.typography.titleLarge
                        )

                        Spacer(Modifier.height(12.dp))

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(
                                12.dp
                            )
                        ) {
                            items(
                                items = state.recentlyPlayedSongs,
                                key = { it.id }
                            ) { song ->
                                FeaturedPlaylistCard(
                                    title = song.title,
                                    description = stringResource(
                                        R.string.by_artist,
                                        song.artist
                                    ),
                                    imageUrl = song.albumArtUrl,
                                    isPlaying =
                                        currentlyPlayingSongId == song.id &&
                                                isPlaying,
                                    onClick = {
                                        onSongPlay(
                                            song,
                                            state.recentlyPlayedSongs
                                        )
                                    }
                                )
                            }
                        }

                        Spacer(Modifier.height(24.dp))
                    }

                    Text(
                        stringResource(R.string.albums),
                        style = MaterialTheme.typography.titleLarge
                    )

                    Spacer(Modifier.height(12.dp))

                    when {
                        state.isLoading -> {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(
                                    12.dp
                                ),
                                userScrollEnabled = false
                            ) {
                                items(3) {
                                    ShimmerAlbumCard()
                                }
                            }
                        }

                        state.albums.isEmpty() -> {
                            Text(
                                stringResource(R.string.no_albums_yet),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }

                        else -> {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(
                                    12.dp
                                )
                            ) {
                                items(
                                    items = state.albums,
                                    key = { it.id }
                                ) { album ->
                                    AlbumCard(
                                        album = album,
                                        onClick = {
                                            onAlbumClick(
                                                album.id
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(24.dp))

                    state.errorMessage?.let { message ->
                        AppMessageText(messageKey = message)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeFilter.localizedLabel(): String =
    stringResource(
        when (this) {
            HomeFilter.ALL -> R.string.filter_all
            HomeFilter.DEVICE -> R.string.device
        }
    )
