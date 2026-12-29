package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.ApiKeyStore
import com.example.data.local.ChatRepository
import com.example.data.local.TurathDatabase
import com.example.data.remote.GroqStreamingClient
import com.example.data.remote.MalayTranslationRepository
import com.example.data.remote.TurathRepository
import com.example.ui.components.ModuleNavigationDrawerSheet
import com.example.ui.components.SejarahPerbualanOverlay
import com.example.ui.screens.BookmarksScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.KitabReaderScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SettingsDatabaseScreen
import com.example.ui.theme.PastelGradientEnd
import com.example.data.local.OfflineSyncPreferences
import com.example.ui.theme.PastelGradientMid
import com.example.ui.theme.PastelGradientStart
import com.example.ui.theme.TautHadisTheme
import com.example.ui.viewmodel.BookmarksViewModel
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.ReaderViewModel
import com.example.ui.viewmodel.SettingsDatabaseViewModel
import kotlinx.coroutines.launch

private const val ROUTE_CHAT = "chat"
private const val ROUTE_LIBRARY = "library"
private const val ROUTE_BOOKMARKS = "bookmarks"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_READER = "reader/{bookId}/{page}"

private data class NavDestinationItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TOP_DESTINATIONS = listOf(
    NavDestinationItem(
        route = ROUTE_CHAT,
        labelRes = R.string.nav_chat,
        selectedIcon = Icons.AutoMirrored.Filled.Chat,
        unselectedIcon = Icons.AutoMirrored.Outlined.Chat
    ),
    NavDestinationItem(
        route = ROUTE_LIBRARY,
        labelRes = R.string.nav_library,
        selectedIcon = Icons.AutoMirrored.Filled.MenuBook,
        unselectedIcon = Icons.AutoMirrored.Outlined.MenuBook
    ),
    NavDestinationItem(
        route = ROUTE_BOOKMARKS,
        labelRes = R.string.nav_bookmarks,
        selectedIcon = Icons.Filled.AutoStories,
        unselectedIcon = Icons.Outlined.AutoStories
    ),
    NavDestinationItem(
        route = ROUTE_SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings
    )
)

private val PastelBackgroundBrush = Brush.verticalGradient(
    colors = listOf(
        PastelGradientStart,
        PastelGradientMid,
        PastelGradientEnd
    )
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TautHadisTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    TautHadisApp()
                }
            }
        }
    }
}

@Composable
fun TautHadisApp() {
    val context = LocalContext.current
    val apiKeyStore = remember(context) { ApiKeyStore.getInstance(context) }
    val sharedMalayTranslationRepository = remember { MalayTranslationRepository() }

    val chatViewModel: ChatViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dao = TurathDatabase.getInstance(app).turathDao()
                ChatViewModel(
                    chatRepository = ChatRepository(dao),
                    turathRepository = TurathRepository(
                        baseUrlProvider = { OfflineSyncPreferences.getInstance(app).getSnapshot().studioBaseUrl }
                    ),
                    groqClient = GroqStreamingClient(apiKeyStore = ApiKeyStore.getInstance(app))
                )
            }
        }
    )

    val libraryViewModel: LibraryViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dao = TurathDatabase.getInstance(app).turathDao()
                LibraryViewModel(
                    turathRepository = TurathRepository(
                        baseUrlProvider = { OfflineSyncPreferences.getInstance(app).getSnapshot().studioBaseUrl }
                    ),
                    chatRepository = ChatRepository(dao)
                )
            }
        }
    )

    val bookmarksViewModel: BookmarksViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dao = TurathDatabase.getInstance(app).turathDao()
                BookmarksViewModel(chatRepository = ChatRepository(dao))
            }
        }
    )

    val readerViewModel: ReaderViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dao = TurathDatabase.getInstance(app).turathDao()
                ReaderViewModel(
                    turathRepository = TurathRepository(
                        baseUrlProvider = { OfflineSyncPreferences.getInstance(app).getSnapshot().studioBaseUrl }
                    ),
                    chatRepository = ChatRepository(dao),
                    groqClient = GroqStreamingClient(apiKeyStore = ApiKeyStore.getInstance(app)),
                    malayTranslationRepository = sharedMalayTranslationRepository
                )
            }
        }
    )

    val settingsViewModel: SettingsDatabaseViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dao = TurathDatabase.getInstance(app).turathDao()
                SettingsDatabaseViewModel(
                    app = app,
                    chatRepository = ChatRepository(dao)
                )
            }
        }
    )

    // Automatically trigger full 100% offline download from tauthadis.ai.studio on first launch
    // and resume in the background via WorkManager whenever incomplete
    LaunchedEffect(Unit) {
        settingsViewModel.ensureInitialFullOfflineSync()
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isReaderRoute = currentRoute?.startsWith("reader/") == true

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    var showHistoryOverlay by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val selectedDrawerCategory by bookmarksViewModel.selectedModuleState.collectAsStateWithLifecycle()

    fun navigateToRoute(route: String) {
        if (currentRoute != route) {
            navController.navigate(route) {
                popUpTo(ROUTE_CHAT) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = !isReaderRoute && !showHistoryOverlay,
            drawerContent = {
                ModuleNavigationDrawerSheet(
                    currentRoute = currentRoute,
                    selectedCategory = selectedDrawerCategory,
                    onNavigate = { route ->
                        navigateToRoute(route)
                        scope.launch { drawerState.close() }
                    },
                    onSelectCategory = { category ->
                        bookmarksViewModel.openCategoryShelf(category)
                        navigateToRoute(ROUTE_BOOKMARKS)
                        scope.launch { drawerState.close() }
                    },
                    onClose = {
                        scope.launch { drawerState.close() }
                    }
                )
            }
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PastelBackgroundBrush)
            ) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        if (!useRail && !isReaderRoute) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                tonalElevation = 0.dp
                            ) {
                                TOP_DESTINATIONS.forEach { dest ->
                                    val selected = currentRoute == dest.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateToRoute(dest.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = stringResource(dest.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(dest.labelRes)) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = Modifier.testTag("nav_bar_${dest.route}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail && !isReaderRoute) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.statusBarsPadding()
                            ) {
                                Spacer(modifier = Modifier.height(8.dp))
                                TOP_DESTINATIONS.forEach { dest ->
                                    val selected = currentRoute == dest.route
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateToRoute(dest.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = stringResource(dest.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(dest.labelRes)) },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = Modifier.testTag("nav_rail_${dest.route}")
                                    )
                                }
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_CHAT,
                            modifier = Modifier.weight(1f)
                        ) {
                            composable(ROUTE_CHAT) {
                                val chatUiState by chatViewModel.uiState.collectAsStateWithLifecycle()
                                ChatScreen(
                                    uiState = chatUiState,
                                    onOpenMenuDrawer = { scope.launch { drawerState.open() } },
                                    onOpenHistoryOverlay = { showHistoryOverlay = true },
                                    onNewChat = { chatViewModel.startNewChat() },
                                    onSelectAiMode = { chatViewModel.setAiMode(it) },
                                    onNavigateToCariSemua = { navigateToRoute(ROUTE_LIBRARY) },
                                    onSendMessage = { chatViewModel.sendMessage(it) },
                                    onStartEditingMessage = { msg -> chatViewModel.setEditingMessage(msg.id) },
                                    onCancelEditingMessage = { chatViewModel.setEditingMessage(null) },
                                    onStopGeneration = { chatViewModel.stopGeneration() },
                                    onOpenCitationReader = { bookId, page ->
                                        navController.navigate("reader/$bookId/$page")
                                    },
                                    onToggleBookmark = { chatViewModel.toggleBookmark(it) }
                                )
                            }

                            composable(ROUTE_LIBRARY) {
                                val libraryUiState by libraryViewModel.uiState.collectAsStateWithLifecycle()
                                LibraryScreen(
                                    uiState = libraryUiState,
                                    onQueryChange = { libraryViewModel.updateSearchQuery(it) },
                                    onSearch = { libraryViewModel.searchAll(it) },
                                    onSelectModule = { libraryViewModel.selectModule(it) },
                                    onOpenCitationReader = { bookId, page ->
                                        navController.navigate("reader/$bookId/$page")
                                    },
                                    onToggleBookmark = { libraryViewModel.toggleBookmark(it) }
                                )
                            }

                            composable(ROUTE_BOOKMARKS) {
                                val bookmarksUiState by bookmarksViewModel.uiState.collectAsStateWithLifecycle()
                                BookmarksScreen(
                                    uiState = bookmarksUiState,
                                    onOpenMenuDrawer = { scope.launch { drawerState.open() } },
                                    onSelectSubTab = { bookmarksViewModel.selectSubTab(it) },
                                    onShelfSearchChange = { bookmarksViewModel.updateShelfSearch(it) },
                                    onSelectModule = { bookmarksViewModel.selectModule(it) },
                                    onOpenReader = { bookId, page ->
                                        navController.navigate("reader/$bookId/$page")
                                    },
                                    onRemoveBookmark = { bookmarksViewModel.removeBookmark(it) }
                                )
                            }

                            composable(ROUTE_SETTINGS) {
                                val settingsUiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
                                SettingsDatabaseScreen(
                                    uiState = settingsUiState,
                                    onStartDownloadAllOffline = {
                                        settingsViewModel.startDownloadAll110KitabOffline(forceRestart = true)
                                    },
                                    onToggleBackgroundDownload = { enabled ->
                                        settingsViewModel.setBackgroundDownloadEnabled(enabled)
                                    },
                                    onDiscoverAndDownloadStudioJson = { url ->
                                        settingsViewModel.discoverAndDownloadStudioJson(url)
                                    },
                                    onDownloadSingleJsonSource = { url ->
                                        settingsViewModel.downloadSingleJsonSource(url)
                                    },
                                    onImportLocalJson = { uri, name ->
                                        settingsViewModel.importLocalJsonFile(uri, name)
                                    },
                                    onExportDatabaseJson = { uri ->
                                        settingsViewModel.exportOfflineDatabaseJson(uri)
                                    }
                                )
                            }

                            composable(
                                route = ROUTE_READER,
                                arguments = listOf(
                                    navArgument("bookId") { type = NavType.IntType },
                                    navArgument("page") { type = NavType.IntType }
                                )
                            ) { entry ->
                                val bookId = entry.arguments?.getInt("bookId") ?: 0
                                val page = entry.arguments?.getInt("page") ?: 1
                                val readerUiState by readerViewModel.uiState.collectAsStateWithLifecycle()

                                LaunchedEffect(bookId, page) {
                                    readerViewModel.openBook(bookId, page)
                                }

                                KitabReaderScreen(
                                    uiState = readerUiState,
                                    onBack = { navController.popBackStack() },
                                    onEnsurePageLoaded = { pg -> readerViewModel.ensurePageLoaded(pg) },
                                    onVisiblePageChanged = { pg -> readerViewModel.onVisiblePageChanged(pg) },
                                    onJumpToPage = { pg -> readerViewModel.jumpToPage(pg) },
                                    onSelectLanguageMode = { mode -> readerViewModel.setLanguageMode(mode) },
                                    onTranslatePage = { pg -> readerViewModel.translatePageOnDemand(pg) },
                                    onClearTranslationFeedback = { readerViewModel.clearTranslationFeedback() },
                                    onInBookSearchQueryChange = { q -> readerViewModel.updateInBookSearchQuery(q) },
                                    onExecuteInBookSearch = { readerViewModel.executeInBookSearch() },
                                    onToggleBookmark = { pg -> readerViewModel.toggleBookmarkForPage(pg) },
                                    onAskAiAboutPage = { pageContent ->
                                        val excerpt = pageContent.text.take(600)
                                        val prompt = "Jelaskan kandungan hukum fikih, hadis atau tafsir daripada halaman ${pageContent.pageNumber} kitab ${pageContent.bookTitle} berikut ini:\n\n$excerpt"
                                        chatViewModel.startNewChat()
                                        navController.navigate(ROUTE_CHAT) {
                                            popUpTo(ROUTE_CHAT) { inclusive = false }
                                            launchSingleTop = true
                                        }
                                        chatViewModel.sendMessage(prompt)
                                    },
                                    onRetryLoadBook = { readerViewModel.retryLoadBook() }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Full-Screen Animated Sejarah Perbualan Panel triggered from top-right History icon
        HistoryOverlayContainer(
            visible = showHistoryOverlay,
            chatViewModel = chatViewModel,
            apiKeyStore = apiKeyStore,
            onClose = { showHistoryOverlay = false }
        )
    }
}

@Composable
private fun HistoryOverlayContainer(
    visible: Boolean,
    chatViewModel: ChatViewModel,
    apiKeyStore: ApiKeyStore,
    onClose: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInHorizontally(initialOffsetX = { it / 2 }),
        exit = fadeOut() + slideOutHorizontally(targetOffsetX = { it / 2 }),
        modifier = Modifier.fillMaxSize()
    ) {
        val chatUiState by chatViewModel.uiState.collectAsStateWithLifecycle()
        val aiConfig by apiKeyStore.aiConfig.collectAsStateWithLifecycle()

        SejarahPerbualanOverlay(
            activeSessions = chatUiState.activeSessions,
            trashedSessions = chatUiState.trashedSessions,
            activeSessionId = chatUiState.activeSessionId,
            aiConfig = aiConfig,
            onClose = onClose,
            onSelectSession = { session ->
                chatViewModel.selectSession(session)
                onClose()
            },
            onRenameSession = { id, newTitle ->
                chatViewModel.renameSession(id, newTitle)
            },
            onSoftDeleteSessions = { ids ->
                chatViewModel.softDeleteSessions(ids)
            },
            onRestoreSessions = { ids ->
                chatViewModel.restoreSessions(ids)
            },
            onSaveUniversalAiConfig = { apiKey, providerId, customBaseUrl, customModel ->
                apiKeyStore.saveUniversalConfig(
                    apiKey = apiKey,
                    providerId = providerId,
                    customBaseUrl = customBaseUrl,
                    customModel = customModel
                )
            },
            onDeleteUniversalAiConfig = {
                apiKeyStore.clearUniversalConfig()
            }
        )
    }
}
