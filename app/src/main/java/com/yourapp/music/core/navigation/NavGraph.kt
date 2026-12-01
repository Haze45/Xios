package com.yourapp.music.core.navigation

import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.yourapp.music.presentation.album.AlbumDetailScreen
import com.yourapp.music.presentation.auth.biometric.BiometricLockScreen
import com.yourapp.music.presentation.auth.login.LoginScreen
import com.yourapp.music.presentation.auth.register.RegisterScreen
import com.yourapp.music.presentation.favorites.FavoritesScreen
import com.yourapp.music.presentation.player.PlayerScreen
import com.yourapp.music.presentation.player.PlayerViewModel
import com.yourapp.music.presentation.playlist.PlaylistDetailScreen
import com.yourapp.music.presentation.search.SearchScreen
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.compose.currentBackStackEntryAsState

@OptIn(UnstableApi::class)
@Composable
fun NavGraph(
    navController: NavHostController = rememberNavController(),
    openPlayerFromNotification: Boolean = false,
    onPlayerNavigationHandled: () -> Unit = {}
) {
    val appStartViewModel: AppStartViewModel =
        hiltViewModel()

    val startDestination by
    appStartViewModel.startDestination.collectAsState()

    val currentBackStackEntry by
    navController.currentBackStackEntryAsState()

    val currentRoute =
        currentBackStackEntry?.destination?.route

    val lifecycleOwner =
        LocalLifecycleOwner.current

    var wasBackgrounded by remember {
        mutableStateOf(false)
    }

    var biometricUnlockedForCurrentSession by remember {
        mutableStateOf(false)
    }

    DisposableEffect(lifecycleOwner) {
        val protectedRoutes = setOf(
            "main",
            Screen.Player.route,
            Screen.Search.route,
            Screen.Favorites.route,
        )

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    wasBackgrounded = true
                    biometricUnlockedForCurrentSession =
                        false
                }

                Lifecycle.Event.ON_START -> {
                    if (wasBackgrounded) {
                        wasBackgrounded = false

                        appStartViewModel.checkBiometricEnabled { enabled ->
                            if (enabled) {
                                val currentRoute =
                                    navController.currentDestination?.route

                                val isProtectedRoute =
                                    currentRoute in protectedRoutes ||
                                            currentRoute?.startsWith(
                                                "playlist_detail/"
                                            ) == true ||
                                            currentRoute?.startsWith(
                                                "album_detail/"
                                            ) == true

                                if (
                                    isProtectedRoute &&
                                    currentRoute != Screen.BiometricLock.route
                                ) {
                                    navController.navigate(
                                        Screen.BiometricLock.route
                                    ) {
                                        launchSingleTop =
                                            true
                                    }
                                }
                            }
                        }
                    }
                }

                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(
        openPlayerFromNotification,
        currentRoute,
        biometricUnlockedForCurrentSession
    ) {
        if (!openPlayerFromNotification) {
            return@LaunchedEffect
        }

        when (currentRoute) {
            "main" -> {
                if (biometricUnlockedForCurrentSession) {

                    navController.navigate(Screen.Player.route) {
                        launchSingleTop = true
                    }

                    onPlayerNavigationHandled()

                } else {
                    // Check whether biometric authentication is required.
                    appStartViewModel.checkBiometricEnabled { enabled ->

                        if (enabled) {
                            if (
                                navController.currentDestination?.route !=
                                Screen.BiometricLock.route
                            ) {
                                navController.navigate(
                                    Screen.BiometricLock.route
                                ) {
                                    launchSingleTop = true
                                }
                            }

                        } else {

                            navController.navigate(Screen.Player.route) {
                                launchSingleTop = true
                            }

                            onPlayerNavigationHandled()
                        }
                    }
                }
            }

            Screen.Player.route -> {
                onPlayerNavigationHandled()
            }

            else -> Unit
        }
    }

    val onLogout: () -> Unit = {
        biometricUnlockedForCurrentSession = false

        navController.navigate(Screen.Login.route) {
            popUpTo(0) {
                inclusive = true
            }
        }
    }

    val navigateAfterAuthentication: (String) -> Unit =
        { popUpToRoute ->
            biometricUnlockedForCurrentSession = false

            appStartViewModel.checkBiometricReadyAfterAuthentication { shouldLock ->

                navController.navigate("main") {
                    popUpTo(popUpToRoute) {
                        inclusive = true
                    }
                    launchSingleTop = true
                }

                if (shouldLock) {
                    navController.navigate(Screen.BiometricLock.route) {
                        launchSingleTop = true
                    }
                }
            }
        }

    if (startDestination == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
    } else {
        NavHost(
            navController = navController,
            startDestination = startDestination!!
        ) {

            composable(Screen.Login.route) {
                LoginScreen(
                    onLoginSuccess = {
                        navigateAfterAuthentication(Screen.Login.route)
                    },
                    onNavigateToRegister = {
                        navController.navigate(Screen.Register.route)
                    }
                )
            }

            composable(Screen.Register.route) {
                RegisterScreen(
                    onRegisterSuccess = {
                        navigateAfterAuthentication(Screen.Login.route)
                    },
                    onNavigateToLogin = {
                        navController.popBackStack()
                    }
                )
            }

            composable(Screen.BiometricLock.route) {
                BiometricLockScreen(
                    onUnlocked = {
                        biometricUnlockedForCurrentSession =
                            true
                        if (navController.previousBackStackEntry != null) {
                            navController.popBackStack()
                        } else {
                            navController.navigate("main") {
                                popUpTo(Screen.BiometricLock.route) {
                                    inclusive = true
                                }
                                launchSingleTop = true
                            }
                        }
                    },
                    onLogout = {
                        biometricUnlockedForCurrentSession =
                            false

                        navController.navigate(Screen.Login.route) {
                            popUpTo(0) {
                                inclusive = true
                            }
                        }
                    }
                )
            }

            composable("main") {
                MainShell(
                    onNavigateToSearch = {
                        navController.navigate(Screen.Search.route)
                    },
                    onNavigateToFavorites = {
                        navController.navigate(Screen.Favorites.route)
                    },
                    onNavigateToPlayer = {
                        navController.navigate(Screen.Player.route)
                    },
                    onNavigateToPlaylistDetail = { id ->
                        navController.navigate(
                            Screen.PlaylistDetail.createRoute(
                                id
                            )
                        )
                    },
                    onNavigateToAlbumDetail = { albumId ->
                        navController.navigate(
                            Screen.AlbumDetail.createRoute(
                                albumId
                            )
                        )
                    },
                    onLogout = onLogout
                )
            }

            composable(Screen.Player.route) {
                PlayerScreen(
                    onBackClick = {
                        navController.popBackStack()
                    }
                )
            }

            composable(Screen.Search.route) {
                val playerViewModel: PlayerViewModel =
                    hiltViewModel()

                SearchScreen(
                    onCancelClick = {
                        navController.popBackStack()
                    },
                    onSongClick = { song, queue ->
                        playerViewModel.playSong(
                            song,
                            queue
                        )
                        navController.navigate(Screen.Player.route)
                    }
                )
            }

            composable(
                route = Screen.PlaylistDetail.route,
                arguments = listOf(
                    navArgument("playlistId") {
                        type = NavType.StringType
                    }
                )
            ) {
                val playerViewModel: PlayerViewModel =
                    hiltViewModel()

                PlaylistDetailScreen(
                    onBackClick = {
                        navController.popBackStack()
                    },
                    onSongClick = { song, queue ->
                        playerViewModel.playSong(
                            song,
                            queue
                        )
                    },
                    onPlayAll = { songs ->
                        if (songs.isNotEmpty()) {
                            playerViewModel.playSong(
                                songs.first(),
                                songs
                            )
                            navController.navigate(Screen.Player.route)
                        }
                    },
                    onExpandPlayer = {
                        navController.navigate(Screen.Player.route)
                    }
                )
            }

            composable(
                route = Screen.AlbumDetail.route,
                arguments = listOf(
                    navArgument("albumId") {
                        type = NavType.StringType
                    }
                )
            ) {
                val playerViewModel: PlayerViewModel =
                    hiltViewModel()

                AlbumDetailScreen(
                    onBackClick = {
                        navController.popBackStack()
                    },
                    onSongClick = { song, queue ->
                        playerViewModel.playSong(
                            song,
                            queue
                        )
                    },
                    onPlayAll = { songs ->
                        if (songs.isNotEmpty()) {
                            playerViewModel.playSong(
                                songs.first(),
                                songs
                            )
                            navController.navigate(Screen.Player.route)
                        }
                    },
                    onExpandPlayer = {
                        navController.navigate(Screen.Player.route)
                    }
                )
            }

            composable(Screen.Favorites.route) {
                val playerViewModel: PlayerViewModel =
                    hiltViewModel()

                FavoritesScreen(
                    onBackClick = {
                        navController.popBackStack()
                    },
                    onSongClick = { song, queue ->
                        playerViewModel.playSong(
                            song,
                            queue
                        )
                    },
                    onExpandPlayer = {
                        navController.navigate(Screen.Player.route)
                    }
                )
            }


        }
    }


}
