package io.github.barreltong.iris

import android.os.Bundle
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.tween
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.barreltong.iris.ui.screens.HomeViewModel
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.barreltong.iris.data.DbManager
import io.github.barreltong.iris.data.Favorites
import io.github.barreltong.iris.data.Gallery
import io.github.barreltong.iris.ui.screens.FavoritesScreen
import io.github.barreltong.iris.ui.screens.HistoryScreen
import io.github.barreltong.iris.ui.screens.HomeScreen
import io.github.barreltong.iris.ui.screens.ReaderScreen
import io.github.barreltong.iris.ui.screens.SettingsScreen
import io.github.barreltong.iris.ui.theme.IrisTheme
import io.github.barreltong.iris.ui.theme.LocalAppLanguage
import io.github.barreltong.iris.ui.theme.tr
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            IrisMainApp()
        }
    }
}

@Composable
fun IrisMainApp() {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val homeState: HomeViewModel = viewModel()
    var pendingSearch by remember { mutableStateOf<String?>(null) }

    var favorites by remember { mutableStateOf(Favorites()) }
    var themeMode by remember { mutableStateOf("dark") }
    var readerMode by remember { mutableStateOf("verticalPage") }
    var doublePageOrder by remember { mutableStateOf("japanese") }
    var listingMode by remember { mutableStateOf("scroll") }
    var cardViewMode by remember { mutableStateOf("detailed") }
    var defaultLanguage by remember { mutableStateOf("korean") }
    var appLanguage by remember { mutableStateOf("ko") }
    var pageTurnDirection by remember { mutableStateOf("left") }

    LaunchedEffect(Unit) {
        val settings = DbManager.loadSettings()
        themeMode = settings["themeModeKey"] ?: settings["themeMode"] ?: "dark"
        readerMode = settings["readerMode"] ?: "verticalPage"
        doublePageOrder = settings["doublePageOrder"] ?: "japanese"
        listingMode = settings["listingMode"] ?: "scroll"
        cardViewMode = settings["cardViewMode"] ?: "detailed"
        defaultLanguage = settings["defaultLanguage"] ?: "korean"
        appLanguage = settings["appLanguage"] ?: "ko"
        pageTurnDirection = settings["pageTurnDirection"] ?: "left"
        favorites = DbManager.loadFavorites()
    }

    fun updateSetting(key: String, value: String) {
        scope.launch {
            DbManager.saveSetting(key, value)
        }
    }

    fun toggleFavorite(type: String, value: String, gallery: Gallery? = null) {
        scope.launch {
            val (resolvedType, resolvedValue) = Favorites.resolveTypeAndValue(type, value)
            val isFav = favorites.isFavorite(resolvedType, resolvedValue)
            if (isFav) {
                DbManager.removeFavorite(resolvedType, resolvedValue)
            } else {
                DbManager.addFavorite(resolvedType, resolvedValue)
                if (resolvedType == "gallery" && gallery != null) {
                    DbManager.cacheGallery(gallery)
                }
            }
            favorites = DbManager.loadFavorites()
        }
    }

    IrisTheme(themeMode = themeMode) {
        CompositionLocalProvider(LocalAppLanguage provides appLanguage) {
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route ?: "home"

        val showBottomBar = currentRoute in listOf("home", "favorites", "history", "settings")

        val focusManager = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        val openReader: (Long, Int) -> Unit = { targetId, page ->
            keyboard?.hide()
            focusManager.clearFocus()
            navController.navigate("reader/$targetId?page=$page")
        }

        val searchFromAnyScreen: (String) -> Unit = { tag ->
            pendingSearch = tag
            navController.navigate("home") {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        Scaffold(
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 0.dp
                    ) {
                        val navItemColors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        NavigationBarItem(
                            selected = currentRoute == "home",
                            onClick = {
                                navController.navigate("home") {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == "home") Icons.Rounded.Home else Icons.Outlined.Home,
                                    contentDescription = tr("홈", "Home")
                                )
                            },
                            label = { Text(tr("홈", "Home"), fontWeight = if (currentRoute == "home") FontWeight.Bold else FontWeight.Normal) },
                            colors = navItemColors
                        )
                        NavigationBarItem(
                            selected = currentRoute == "favorites",
                            onClick = {
                                navController.navigate("favorites") {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == "favorites") Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = tr("즐겨찾기", "Favorites")
                                )
                            },
                            label = { Text(tr("즐겨찾기", "Favorites"), fontWeight = if (currentRoute == "favorites") FontWeight.Bold else FontWeight.Normal) },
                            colors = navItemColors
                        )
                        NavigationBarItem(
                            selected = currentRoute == "history",
                            onClick = {
                                navController.navigate("history") {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == "history") Icons.Rounded.History else Icons.Outlined.History,
                                    contentDescription = tr("기록", "History")
                                )
                            },
                            label = { Text(tr("기록", "History"), fontWeight = if (currentRoute == "history") FontWeight.Bold else FontWeight.Normal) },
                            colors = navItemColors
                        )
                        NavigationBarItem(
                            selected = currentRoute == "settings",
                            onClick = {
                                navController.navigate("settings") {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == "settings") Icons.Rounded.Settings else Icons.Outlined.Settings,
                                    contentDescription = tr("설정", "Settings")
                                )
                            },
                            label = { Text(tr("설정", "Settings"), fontWeight = if (currentRoute == "settings") FontWeight.Bold else FontWeight.Normal) },
                            colors = navItemColors
                        )
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = "home",
                modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)
            ) {
                composable("home") {
                    HomeScreen(
                        favorites = favorites,
                        onFavoriteToggle = ::toggleFavorite,
                        onStartReader = openReader,
                        listingMode = listingMode,
                        cardViewMode = cardViewMode,
                        onCardViewModeChange = {
                            cardViewMode = it
                            updateSetting("cardViewMode", it)
                        },
                        defaultLanguage = defaultLanguage,
                        pendingSearch = pendingSearch,
                        onPendingSearchConsumed = { pendingSearch = null },
                        state = homeState
                    )
                }

                composable(
                    route = "reader/{galleryId}?page={page}",
                    enterTransition = { slideInVertically(tween(300)) { it } },
                    arguments = listOf(
                        navArgument("galleryId") { type = NavType.LongType },
                        navArgument("page") {
                            type = NavType.IntType
                            defaultValue = 0
                        }
                    )
                ) { backStackEntry ->
                    val id = backStackEntry.arguments?.getLong("galleryId") ?: 0L
                    val page = backStackEntry.arguments?.getInt("page") ?: 0
                    ReaderScreen(
                        galleryId = id,
                        initialPage = page,
                        initialMode = readerMode,
                        onModeChange = { readerMode = it; updateSetting("readerMode", it) },
                        initialDoublePageOrder = doublePageOrder,
                        initialPageTurnDirection = pageTurnDirection,
                        favorites = favorites,
                        onFavoriteToggle = ::toggleFavorite,
                        onSearchTag = searchFromAnyScreen,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("favorites") {
                    FavoritesScreen(
                        favorites = favorites,
                        onFavoriteToggle = ::toggleFavorite,
                        onStartReader = openReader,
                        onSearchTag = searchFromAnyScreen,
                        listingMode = listingMode,
                        cardViewMode = cardViewMode
                    )
                }

                // Keep old saved navigation states valid after merging the creators tab.
                composable("creators") {
                    LaunchedEffect(Unit) {
                        navController.navigate("favorites") {
                            popUpTo("creators") { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }
                composable("history") {
                    HistoryScreen(
                        favorites = favorites,
                        onFavoriteToggle = ::toggleFavorite,
                        onStartReader = openReader,
                        onSearchTag = searchFromAnyScreen,
                        cardViewMode = cardViewMode
                    )
                }

                composable("settings") {
                    SettingsScreen(
                        themeMode = themeMode,
                        onThemeModeChange = {
                            themeMode = it
                            updateSetting("themeModeKey", it)
                        },
                        appLanguage = appLanguage,
                        onAppLanguageChange = {
                            appLanguage = it
                            updateSetting("appLanguage", it)
                        },
                        readerMode = readerMode,
                        onReaderModeChange = {
                            readerMode = it
                            updateSetting("readerMode", it)
                        },
                        doublePageOrder = doublePageOrder,
                        onDoublePageOrderChange = {
                            doublePageOrder = it
                            updateSetting("doublePageOrder", it)
                        },
                        pageTurnDirection = pageTurnDirection,
                        onPageTurnDirectionChange = {
                            pageTurnDirection = it
                            updateSetting("pageTurnDirection", it)
                        },
                        listingMode = listingMode,
                        onListingModeChange = {
                            listingMode = it
                            updateSetting("listingMode", it)
                        },
                        cardViewMode = cardViewMode,
                        onCardViewModeChange = {
                            cardViewMode = it
                            updateSetting("cardViewMode", it)
                        },
                        defaultLanguage = defaultLanguage,
                        onDefaultLanguageChange = {
                            defaultLanguage = it
                            updateSetting("defaultLanguage", it)
                        },
                        favorites = favorites,
                        onFavoritesImported = { imported ->
                            favorites = imported
                        },
                        onResetData = {
                            favorites = Favorites()
                            themeMode = "dark"
                            readerMode = "verticalPage"
                            doublePageOrder = "japanese"
                            pageTurnDirection = "left"
                            listingMode = "scroll"
                            cardViewMode = "detailed"
                            defaultLanguage = "korean"
                            appLanguage = "ko"
                            homeState.clear()
                        },
                        onClearCache = { homeState.clear() }
                    )
                }
            }
        }
        }
    }
}
