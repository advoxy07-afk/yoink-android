package com.yoink.downloader

import android.Manifest
import android.app.PictureInPictureParams
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yoink.downloader.core.DownloadRequestSpec
import com.yoink.downloader.core.DownloadStatus
import com.yoink.downloader.core.FormatChoice
import com.yoink.downloader.core.MediaKind
import com.yoink.downloader.core.MediaPreview
import com.yoink.downloader.core.RecommendationKind
import com.yoink.downloader.core.UrlUtils
import com.yoink.downloader.data.db.DownloadEntity
import com.yoink.downloader.data.db.PlaylistEntity
import com.yoink.downloader.data.db.PlaylistItemEntity
import com.yoink.downloader.data.db.SavedMediaEntity
import com.yoink.downloader.data.db.SearchHistoryEntity
import com.yoink.downloader.data.settings.YoinkSettings
import com.yoink.downloader.designsystem.YoinkGlassNavBar
import com.yoink.downloader.designsystem.YoinkNavDestination
import com.yoink.downloader.designsystem.YoinkTheme
import com.yoink.downloader.innertube.YtMusicItem
import com.yoink.downloader.playback.AudioEnhancementState
import com.yoink.downloader.playback.EqPresets
import com.yoink.downloader.storage.StorageHelper
import com.yoink.downloader.ui.AddToPlaylistSheet
import com.yoink.downloader.ui.BatchDownloadSheet
import com.yoink.downloader.ui.DownloadsScreen
import com.yoink.downloader.ui.EqualizerSheet
import com.yoink.downloader.ui.ExploreScreen
import com.yoink.downloader.ui.HomeFeedScreen
import com.yoink.downloader.ui.LibraryScreen
import com.yoink.downloader.ui.MediaPreviewSheet
import com.yoink.downloader.ui.MusicCollectionDetailSheet
import com.yoink.downloader.ui.MusicHomeScreen
import com.yoink.downloader.ui.NowPlayingScreen
import com.yoink.downloader.ui.PersistentMiniPlayer
import com.yoink.downloader.ui.PlaylistDetailSheet
import com.yoink.downloader.ui.QueueBottomSheet
import com.yoink.downloader.ui.SettingsScreen
import com.yoink.downloader.ui.VideoPlayerScreen
import kotlinx.coroutines.launch

private enum class YoinkTab(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    HOME("home", "Home", Icons.Outlined.Home, Icons.Rounded.Home),
    EXPLORE("explore", "Explore", Icons.Outlined.Explore, Icons.Rounded.Explore),
    MUSIC("music", "Music", Icons.Outlined.LibraryMusic, Icons.Rounded.LibraryMusic),
    DOWNLOADS("downloads", "Downloads", Icons.Outlined.Download, Icons.Rounded.Download),
    LIBRARY("library", "Library", Icons.Outlined.FolderOpen, Icons.Rounded.FolderOpen),
}

class MainActivity : ComponentActivity() {

    private var sharedUrlState = mutableStateOf<String?>(null)

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Best effort */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        sharedUrlState.value = extractIncomingUrl(intent)

        val app = application as YoinkApp
        app.playbackController.connect()

        setContent {
            val settings by app.settingsStore.settingsFlow.collectAsStateWithLifecycle(initialValue = YoinkSettings())
            YoinkTheme(themeMode = settings.themeMode, accent = settings.accentPreset) {
                YoinkRootApp(
                    app = app,
                    settings = settings,
                    incomingSharedUrl = sharedUrlState.value,
                    onConsumeSharedUrl = { sharedUrlState.value = null },
                    onEnterPip = { enterPipIfSupported() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingUrl(intent)?.let { sharedUrlState.value = it }
    }

    private fun enterPipIfSupported() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            runCatching { enterPictureInPictureMode(params) }
        }
    }

    private fun extractIncomingUrl(intent: Intent?): String? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_SEND -> UrlUtils.extractFirstUrl(intent.getStringExtra(Intent.EXTRA_TEXT))
            Intent.ACTION_VIEW -> intent.dataString?.takeIf { UrlUtils.isValidMediaUrl(it) }
            else -> null
        }
    }
}

@Composable
private fun YoinkRootApp(
    app: YoinkApp,
    settings: YoinkSettings,
    incomingSharedUrl: String?,
    onConsumeSharedUrl: () -> Unit,
    onEnterPip: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    val downloads by app.database.downloadDao().observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val recentlyPlayed by app.database.downloadDao().observeRecentlyPlayed().collectAsStateWithLifecycle(initialValue = emptyList())
    val playlists by app.database.playlistDao().observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val playlistItems by app.database.playlistDao().observeAllItems().collectAsStateWithLifecycle(initialValue = emptyList())
    val profiles by app.database.profileDao().observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val templates by app.database.commandTemplateDao().observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val searchHistory by app.database.searchHistoryDao().observeRecent().collectAsStateWithLifecycle(initialValue = emptyList())
    val engineHealth by app.engine.health.collectAsStateWithLifecycle()
    val playbackState by app.playbackController.state.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(YoinkTab.HOME) }
    var urlInput by remember { mutableStateOf("") }
    var quickMode by remember { mutableStateOf(MediaKind.VIDEO) }
    var isFetching by remember { mutableStateOf(false) }
    var homeError by remember { mutableStateOf<String?>(null) }
    var clipboardSuggestion by remember { mutableStateOf<String?>(null) }
    var activePreview by remember { mutableStateOf<MediaPreview?>(null) }
    var showBatchSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSettingsOverlay by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var showVideoPlayer by remember { mutableStateOf(false) }
    var openCollection by remember { mutableStateOf<YtMusicItem?>(null) }
    var pendingDuplicateSpec by remember { mutableStateOf<DownloadRequestSpec?>(null) }
    var pendingAddToPlaylistIds by remember { mutableStateOf<List<String>?>(null) }
    var openPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var engineStatusMsg by remember { mutableStateOf<String?>(null) }

    val activeDownloadCount = remember(downloads) {
        downloads.count {
            it.parsedStatus == DownloadStatus.RUNNING ||
                it.parsedStatus == DownloadStatus.FETCHING ||
                it.parsedStatus == DownloadStatus.QUEUED
        }
    }
    val completedMusic = remember(downloads) {
        downloads.filter { it.parsedStatus == DownloadStatus.COMPLETED && it.mediaKind == "AUDIO" }
    }

    fun inspectUrl(raw: String) {
        val normalized = UrlUtils.normalizeUrl(raw)
        if (!UrlUtils.isValidMediaUrl(normalized)) {
            homeError = "Please paste a valid http/https media link."
            return
        }
        homeError = null
        isFetching = true
        scope.launch {
            snackbarHostState.showSnackbar("Inspecting media formats...")
            app.engine.fetchPreview(normalized, settings)
                .onSuccess { preview ->
                    activePreview = preview
                }
                .onFailure { err ->
                    homeError = err.localizedMessage ?: "Could not inspect this link."
                    snackbarHostState.showSnackbar(homeError ?: "Failed to inspect URL")
                }
            isFetching = false
        }
    }

    fun playLocalMedia(item: DownloadEntity, queueContext: List<DownloadEntity>) {
        val list = queueContext.ifEmpty { listOf(item) }
        val idx = list.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        app.playbackController.playQueue(
            items = list,
            startIndex = idx,
            resumeLastPosition = settings.resumePlayback,
        )
        if (item.mediaKind == "VIDEO") {
            showNowPlaying = false
            showVideoPlayer = true
        } else {
            showVideoPlayer = false
            showNowPlaying = true
        }
    }

    // Back handler collapses overlays before exiting app
    BackHandler(enabled = showVideoPlayer || showNowPlaying || showSettingsOverlay) {
        when {
            showVideoPlayer -> showVideoPlayer = false
            showNowPlaying -> showNowPlaying = false
            showSettingsOverlay -> showSettingsOverlay = false
        }
    }

    // Sync settings with persistent playback controller
    LaunchedEffect(
        playbackState.connected,
        settings.defaultPlaybackSpeed,
        settings.sponsorBlockEnabled,
        settings.autoplayEnabled,
        settings.equalizerEnabled,
        settings.equalizerPreset,
        settings.equalizerBands,
        settings.bassBoostStrength,
        settings.virtualizerStrength,
        settings.loudnessGainMb,
    ) {
        if (playbackState.connected) {
            app.playbackController.setPlaybackSpeed(settings.defaultPlaybackSpeed)
            app.playbackController.updateSponsorBlockEnabled(settings.sponsorBlockEnabled)
            app.playbackController.updateAutoplayEnabled(settings.autoplayEnabled)
            app.playbackController.applyAudioEnhancements(
                AudioEnhancementState(
                    enabled = settings.equalizerEnabled,
                    presetName = settings.equalizerPreset,
                    bandsMb = EqPresets.parseBands(settings.equalizerBands),
                    bassBoost = settings.bassBoostStrength,
                    virtualizer = settings.virtualizerStrength,
                    loudnessGainMb = settings.loudnessGainMb,
                )
            )
        }
    }

    // Check clipboard once on foreground resume
    DisposableEffect(lifecycleOwner, settings.clipboardSuggestions) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && settings.clipboardSuggestions) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val clip = cm?.primaryClip?.getItemAt(0)?.text?.toString()
                val found = UrlUtils.extractFirstUrl(clip)
                if (found != null && found != urlInput && UrlUtils.isValidMediaUrl(found)) {
                    clipboardSuggestion = found
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Handle Share-to-YOINK intents immediately
    LaunchedEffect(incomingSharedUrl) {
        if (!incomingSharedUrl.isNullOrBlank()) {
            showNowPlaying = false
            showVideoPlayer = false
            showSettingsOverlay = false
            currentTab = YoinkTab.HOME
            urlInput = incomingSharedUrl
            onConsumeSharedUrl()
            inspectUrl(incomingSharedUrl)
        }
    }

    val navDestinations = remember(activeDownloadCount) {
        YoinkTab.entries.map { tab ->
            YoinkNavDestination(
                id = tab.id,
                label = tab.label,
                icon = tab.icon,
                selectedIcon = tab.selectedIcon,
                badgeCount = if (tab == YoinkTab.DOWNLOADS) activeDownloadCount else 0,
            )
        }
    }
    val miniBarPadding = if (playbackState.hasMedia) PaddingValues(bottom = 8.dp) else PaddingValues(0.dp)

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                Column {
                    PersistentMiniPlayer(
                        playbackState = playbackState,
                        onExpand = {
                            if (playbackState.isVideo) {
                                showVideoPlayer = true
                            } else {
                                showNowPlaying = true
                            }
                        },
                        onTogglePlayPause = { app.playbackController.togglePlayPause() },
                        onNext = { app.playbackController.next() },
                        onOpenQueue = { showQueueSheet = true },
                    )
                    YoinkGlassNavBar(
                        destinations = navDestinations,
                        selectedId = currentTab.id,
                        onSelect = { id ->
                            YoinkTab.entries.firstOrNull { it.id == id }?.let { currentTab = it }
                        },
                    )
                }
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                when (currentTab) {
                    YoinkTab.HOME -> HomeFeedScreen(
                        urlInput = urlInput,
                        onUrlChange = {
                            urlInput = it
                            homeError = null
                        },
                        quickMode = quickMode,
                        onQuickModeChange = { quickMode = it },
                        isFetching = isFetching,
                        errorMessage = homeError,
                        clipboardSuggestion = clipboardSuggestion,
                        onAcceptClipboard = { link ->
                            urlInput = link
                            clipboardSuggestion = null
                            inspectUrl(link)
                        },
                        onDismissClipboard = { clipboardSuggestion = null },
                        onYoinkClick = { inspectUrl(urlInput) },
                        onOpenBatch = { showBatchSheet = true },
                        onOpenSettings = { showSettingsOverlay = true },
                        onOpenDownloadsTab = { currentTab = YoinkTab.DOWNLOADS },
                        onOpenMusicTab = { currentTab = YoinkTab.MUSIC },
                        onOpenLibraryTab = { currentTab = YoinkTab.LIBRARY },
                        onPlayLocalMedia = { item, list -> playLocalMedia(item, list) },
                        onPlayOnlineVideo = { video ->
                            app.playbackController.playOnlineVideo(video, preferredHeight = settings.preferredStreamQuality)
                            showNowPlaying = false
                            showVideoPlayer = true
                        },
                        onDownloadUrl = { url -> inspectUrl(url) },
                        onPlayMusicItem = { item, list ->
                            val idx = list.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                            app.playbackController.playOnlineMusicQueue(list, idx)
                            showVideoPlayer = false
                            showNowPlaying = true
                        },
                        onOpenMusicCollection = { openCollection = it },
                        onOpenPlaylist = { openPlaylist = it },
                        onUpdateAndRetry = {
                            scope.launch {
                                homeError = null
                                isFetching = true
                                val res = app.engine.updateYtDlp(settings.useNightlyChannel)
                                res.onSuccess { msg ->
                                    app.settingsStore.recordEngineVersion(app.engine.health.value.ytDlpVersion)
                                    snackbarHostState.showSnackbar(msg)
                                }.onFailure { err ->
                                    snackbarHostState.showSnackbar(err.localizedMessage ?: "Update failed")
                                }
                                inspectUrl(urlInput)
                            }
                        },
                        engineHealth = engineHealth,
                        downloads = downloads,
                        recentlyPlayed = recentlyPlayed,
                        playlists = playlists,
                        playlistItems = playlistItems,
                        bottomContentPadding = miniBarPadding,
                    )

                    YoinkTab.EXPLORE -> ExploreScreen(
                        searchHistory = searchHistory,
                        onSaveSearchHistory = { q, s ->
                            scope.launch { app.database.searchHistoryDao().upsert(SearchHistoryEntity(q, s)) }
                        },
                        onDeleteSearchHistory = { q ->
                            scope.launch { app.database.searchHistoryDao().delete(q) }
                        },
                        onClearSearchHistory = {
                            scope.launch { app.database.searchHistoryDao().clearAll() }
                        },
                        onPlayVideo = { video ->
                            app.playbackController.playOnlineVideo(video, preferredHeight = settings.preferredStreamQuality)
                            showNowPlaying = false
                            showVideoPlayer = true
                        },
                        onDownloadUrl = { inspectUrl(it) },
                        onPlayMusicItem = { item, list ->
                            val idx = list.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                            app.playbackController.playOnlineMusicQueue(list, idx)
                            showVideoPlayer = false
                            showNowPlaying = true
                        },
                        onOpenMusicCollection = { openCollection = it },
                        bottomContentPadding = miniBarPadding,
                    )

                    YoinkTab.MUSIC -> MusicHomeScreen(
                        localMusic = completedMusic,
                        currentMediaId = playbackState.currentMedia?.id,
                        onPlayLocalMusic = { item, list -> playLocalMedia(item, list) },
                        onPlayMusicItem = { item, list ->
                            val idx = list.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                            app.playbackController.playOnlineMusicQueue(list, idx)
                            showVideoPlayer = false
                            showNowPlaying = true
                        },
                        onOpenCollection = { openCollection = it },
                        onDownloadUrl = { inspectUrl(it) },
                        onOpenEqualizer = { showEqualizerSheet = true },
                        bottomContentPadding = miniBarPadding,
                    )

                    YoinkTab.DOWNLOADS -> DownloadsScreen(
                        downloads = downloads,
                        customOutputDir = settings.customOutputDir,
                        onPlayItem = { item -> playLocalMedia(item, downloads) },
                        onCancel = { app.queueManager.cancel(it) },
                        onRetry = { app.queueManager.retry(it) },
                        onDelete = { app.queueManager.delete(it) },
                        onClearCompleted = { app.queueManager.clearCompleted() },
                        onClearFailed = { app.queueManager.clearFailed() },
                        onOpenBatch = { showBatchSheet = true },
                        bottomContentPadding = miniBarPadding,
                    )

                    YoinkTab.LIBRARY -> LibraryScreen(
                        downloads = downloads,
                        recentlyPlayed = recentlyPlayed,
                        playlists = playlists,
                        playlistItems = playlistItems,
                        onPlayItem = { item, list -> playLocalMedia(item, list) },
                        onPlayNext = { item ->
                            app.playbackController.playNext(item)
                            scope.launch { snackbarHostState.showSnackbar("Playing next") }
                        },
                        onAddToQueue = { item ->
                            app.playbackController.addToQueue(item)
                            scope.launch { snackbarHostState.showSnackbar("Added to queue") }
                        },
                        onToggleFavorite = { id, fav ->
                            scope.launch { app.database.downloadDao().setFavorite(id, fav) }
                        },
                        onRenameItem = { id, newTitle ->
                            scope.launch { app.database.downloadDao().rename(id, newTitle) }
                        },
                        onDeleteItem = { app.queueManager.delete(it) },
                        onDeleteMany = { ids -> ids.forEach { app.queueManager.delete(it) } },
                        onRequestAddToPlaylist = { ids -> pendingAddToPlaylistIds = ids },
                        onCreatePlaylist = { name ->
                            scope.launch {
                                app.database.playlistDao().insertPlaylist(PlaylistEntity(name = name))
                                snackbarHostState.showSnackbar("Created \"$name\"")
                            }
                        },
                        onOpenPlaylist = { openPlaylist = it },
                        onDeletePlaylist = { id ->
                            scope.launch {
                                app.database.playlistDao().clearPlaylistItems(id)
                                app.database.playlistDao().deletePlaylist(id)
                            }
                        },
                        bottomContentPadding = miniBarPadding,
                    )
                }
            }
        }

        // Settings full-screen overlay
        AnimatedVisibility(
            visible = showSettingsOverlay,
            enter = slideInVertically(initialOffsetY = { it / 4 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 4 }) + fadeOut(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { showSettingsOverlay = false }) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                SettingsScreen(
                    settings = settings,
                    settingsStore = app.settingsStore,
                    scope = scope,
                    engineHealth = engineHealth,
                    downloads = downloads,
                    profiles = profiles,
                    templates = templates,
                    statusMessage = engineStatusMsg,
                    onPlaybackSpeedChanged = { app.playbackController.setPlaybackSpeed(it) },
                    onUpdateEngine = {
                        scope.launch {
                            engineStatusMsg = "Checking yt-dlp updates..."
                            app.engine.updateYtDlp(settings.useNightlyChannel)
                                .onSuccess { msg ->
                                    engineStatusMsg = msg
                                    app.settingsStore.recordEngineVersion(app.engine.health.value.ytDlpVersion)
                                }
                                .onFailure { err ->
                                    engineStatusMsg = err.localizedMessage ?: "Update failed"
                                }
                        }
                    },
                    onCleanupTemp = {
                        val removed = StorageHelper.cleanTempPartFiles(context)
                        scope.launch {
                            snackbarHostState.showSnackbar("Cleaned $removed temporary file${if (removed == 1) "" else "s"}")
                        }
                    },
                    bottomContentPadding = PaddingValues(bottom = 24.dp),
                )
            }
        }

        // Full-screen Now Playing (Apple Music x ReChord: Default, Vinyl, Poster, Tape Deck + Synced Lyrics)
        AnimatedVisibility(
            visible = showNowPlaying && playbackState.hasMedia,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        ) {
            NowPlayingScreen(
                playbackState = playbackState,
                settings = settings,
                lyricsRepository = app.lyricsRepository,
                onDismiss = { showNowPlaying = false },
                onTogglePlayPause = { app.playbackController.togglePlayPause() },
                onSeekTo = { app.playbackController.seekTo(it) },
                onNext = { app.playbackController.next() },
                onPrevious = { app.playbackController.previous() },
                onToggleShuffle = { app.playbackController.toggleShuffle() },
                onCycleRepeat = { app.playbackController.cycleRepeatMode() },
                onSetSpeed = { app.playbackController.setPlaybackSpeed(it) },
                onToggleFavorite = { id, fav ->
                    scope.launch {
                        if (playbackState.currentMedia?.isOnline == true) {
                            app.database.savedMediaDao().setFavorite(id, fav)
                        } else {
                            app.database.downloadDao().setFavorite(id, fav)
                        }
                    }
                },
                onOpenQueue = { showQueueSheet = true },
                onSetSkin = { skin ->
                    scope.launch { app.settingsStore.setPlayerSkin(skin) }
                },
            )
        }

        // Full-screen unified Video Watch Player (offline local + online YouTube streams)
        AnimatedVisibility(
            visible = showVideoPlayer && playbackState.hasMedia,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            VideoPlayerScreen(
                playbackState = playbackState,
                controller = app.playbackController,
                onDismiss = { showVideoPlayer = false },
                onEnterPip = onEnterPip,
                onDownloadUrl = { url ->
                    showVideoPlayer = false
                    inspectUrl(url)
                },
                onPlayRelatedVideo = { rel ->
                    app.playbackController.playOnlineVideo(rel, preferredHeight = settings.preferredStreamQuality)
                },
                onSaveVideo = {
                    val m = playbackState.currentMedia ?: return@VideoPlayerScreen
                    scope.launch {
                        app.database.savedMediaDao().upsert(
                            SavedMediaEntity(
                                id = m.id,
                                itemType = "VIDEO",
                                title = m.title,
                                subtitle = m.subtitle,
                                artworkUrl = m.artworkUrl,
                                durationSeconds = m.durationSeconds,
                                isFavorite = true,
                            )
                        )
                        snackbarHostState.showSnackbar("Saved to Library")
                    }
                },
                onSwitchToAudioPlayer = {
                    showVideoPlayer = false
                    showNowPlaying = true
                },
            )
        }
    }

    // Equalizer & Audio Enhancements Sheet
    if (showEqualizerSheet) {
        EqualizerSheet(
            state = playbackState.enhancements,
            onUpdate = { next ->
                app.playbackController.applyAudioEnhancements(next)
                scope.launch {
                    app.settingsStore.setEqualizerState(
                        enabled = next.enabled,
                        preset = next.presetName,
                        bands = EqPresets.formatBands(next.bandsMb),
                        bassBoost = next.bassBoost,
                        virtualizer = next.virtualizer,
                        loudnessGainMb = next.loudnessGainMb,
                    )
                }
            },
            onDismiss = { showEqualizerSheet = false },
        )
    }

    // Music Collection Detail Sheet (Album / Artist / Playlist)
    openCollection?.let { col ->
        MusicCollectionDetailSheet(
            item = col,
            currentMediaId = playbackState.currentMedia?.id,
            onDismiss = { openCollection = null },
            onPlayTracks = { tracks, startIdx ->
                openCollection = null
                app.playbackController.playOnlineMusicQueue(tracks, startIdx)
                showVideoPlayer = false
                showNowPlaying = true
            },
            onOpenNestedCollection = { openCollection = it },
            onDownloadUrl = { url ->
                openCollection = null
                inspectUrl(url)
            },
        )
    }

    // Queue Sheet
    if (showQueueSheet) {
        QueueBottomSheet(
            playbackState = playbackState,
            onDismiss = { showQueueSheet = false },
            onPlayIndex = { idx ->
                val target = playbackState.mediaQueue.getOrNull(idx) ?: return@QueueBottomSheet
                app.playbackController.playMediaAtIndex(idx)
                showQueueSheet = false
                if (target.isVideo) {
                    showNowPlaying = false
                    showVideoPlayer = true
                } else {
                    showVideoPlayer = false
                    showNowPlaying = true
                }
            },
            onMoveItem = { from, to -> app.playbackController.moveQueueItem(from, to) },
            onRemoveItem = { idx -> app.playbackController.removeFromQueue(idx) },
            onClearQueue = {
                app.playbackController.clearQueue()
                showQueueSheet = false
                showNowPlaying = false
                showVideoPlayer = false
            },
            onToggleShuffle = { app.playbackController.toggleShuffle() },
            onCycleRepeat = { app.playbackController.cycleRepeatMode() },
        )
    }

    // Add to Playlist Sheet
    pendingAddToPlaylistIds?.let { ids ->
        AddToPlaylistSheet(
            playlists = playlists,
            playlistItems = playlistItems,
            onDismiss = { pendingAddToPlaylistIds = null },
            onSelectPlaylist = { playlistId ->
                pendingAddToPlaylistIds = null
                scope.launch {
                    val existingCount = app.database.playlistDao().getItemsForPlaylist(playlistId).size
                    ids.forEachIndexed { offset, downloadId ->
                        app.database.playlistDao().insertItem(
                            PlaylistItemEntity(
                                playlistId = playlistId,
                                downloadId = downloadId,
                                position = existingCount + offset,
                            )
                        )
                    }
                    snackbarHostState.showSnackbar("Added to playlist")
                }
            },
            onCreatePlaylist = { name ->
                scope.launch {
                    val newId = app.database.playlistDao().insertPlaylist(PlaylistEntity(name = name))
                    ids.forEachIndexed { idx, downloadId ->
                        app.database.playlistDao().insertItem(
                            PlaylistItemEntity(playlistId = newId, downloadId = downloadId, position = idx)
                        )
                    }
                    pendingAddToPlaylistIds = null
                    snackbarHostState.showSnackbar("Created \"$name\"")
                }
            },
        )
    }

    // Playlist Detail Sheet
    openPlaylist?.let { playlist ->
        val freshPlaylist = playlists.find { it.id == playlist.id } ?: playlist
        val orderedIds = playlistItems
            .filter { it.playlistId == freshPlaylist.id }
            .sortedWith(compareBy({ it.position }, { it.addedAt }))
            .map { it.downloadId }
        val resolvedItems = orderedIds.mapNotNull { id -> downloads.find { it.id == id } }

        PlaylistDetailSheet(
            playlist = freshPlaylist,
            items = resolvedItems,
            onDismiss = { openPlaylist = null },
            onPlayAll = { list, idx ->
                openPlaylist = null
                val target = list.getOrNull(idx) ?: return@PlaylistDetailSheet
                app.playbackController.playQueue(list, idx, resumeLastPosition = false)
                if (target.mediaKind == "VIDEO") {
                    showNowPlaying = false
                    showVideoPlayer = true
                } else {
                    showVideoPlayer = false
                    showNowPlaying = true
                }
            },
            onShufflePlay = { list ->
                openPlaylist = null
                val shuffled = list.shuffled()
                val first = shuffled.firstOrNull() ?: return@PlaylistDetailSheet
                app.playbackController.playQueue(shuffled, 0, resumeLastPosition = false)
                if (first.mediaKind == "VIDEO") {
                    showNowPlaying = false
                    showVideoPlayer = true
                } else {
                    showVideoPlayer = false
                    showNowPlaying = true
                }
            },
            onAddToQueue = { list ->
                list.forEach { app.playbackController.addToQueue(it) }
                scope.launch { snackbarHostState.showSnackbar("Added ${list.size} items to queue") }
            },
            onRemoveTrack = { downloadId ->
                scope.launch { app.database.playlistDao().removeItem(freshPlaylist.id, downloadId) }
            },
            onMoveTrack = { from, to ->
                if (from in resolvedItems.indices && to in resolvedItems.indices) {
                    val reordered = resolvedItems.toMutableList().apply {
                        val moved = removeAt(from)
                        add(to, moved)
                    }
                    scope.launch {
                        reordered.forEachIndexed { idx, item ->
                            app.database.playlistDao().updatePosition(freshPlaylist.id, item.id, idx)
                        }
                    }
                }
            },
            onRenamePlaylist = { newName ->
                scope.launch { app.database.playlistDao().renamePlaylist(freshPlaylist.id, newName) }
            },
            onDeletePlaylist = {
                openPlaylist = null
                scope.launch {
                    app.database.playlistDao().clearPlaylistItems(freshPlaylist.id)
                    app.database.playlistDao().deletePlaylist(freshPlaylist.id)
                }
            },
        )
    }

    // Smart Media Preview & Playlist Download Sheet
    activePreview?.let { preview ->
        MediaPreviewSheet(
            preview = preview,
            settings = settings,
            quickMode = quickMode,
            availableStorageBytes = remember(settings.customOutputDir) {
                StorageHelper.getAvailableBytes(settings.customOutputDir)
            },
            onDismiss = { activePreview = null },
            onConfirmDownload = { spec ->
                activePreview = null
                scope.launch {
                    val dup = app.queueManager.findDuplicate(spec.url, spec.choice.label)
                    if (dup != null) {
                        pendingDuplicateSpec = spec
                    } else {
                        app.queueManager.enqueue(spec, settings)
                        currentTab = YoinkTab.DOWNLOADS
                        snackbarHostState.showSnackbar("Added to download queue")
                    }
                }
            },
            onConfirmPlaylist = { urls, choice, embedMeta, embedThumb, embedSubs ->
                activePreview = null
                scope.launch {
                    var added = 0
                    urls.forEachIndexed { idx, itemUrl ->
                        val entry = preview.playlistEntries.find { it.url == itemUrl }
                        if (!app.database.downloadDao().hasCompletedForUrl(itemUrl)) {
                            app.queueManager.enqueue(
                                DownloadRequestSpec(
                                    url = itemUrl,
                                    title = entry?.title ?: "${preview.title} #${idx + 1}",
                                    creator = entry?.creator ?: preview.creator,
                                    platform = preview.platform,
                                    thumbnailUrl = entry?.thumbnailUrl ?: preview.thumbnailUrl,
                                    durationSeconds = entry?.durationSeconds ?: 0,
                                    choice = choice,
                                    embedMetadata = embedMeta,
                                    embedThumbnail = embedThumb,
                                    embedSubtitles = embedSubs,
                                    useAria2c = settings.useAria2c,
                                    filenameTemplate = settings.filenameTemplate,
                                ),
                                settings,
                            )
                            added++
                        }
                    }
                    currentTab = YoinkTab.DOWNLOADS
                    snackbarHostState.showSnackbar("Queued $added playlist item${if (added == 1) "" else "s"}")
                }
            },
        )
    }

    // Batch multi-link sheet
    if (showBatchSheet) {
        BatchDownloadSheet(
            onDismiss = { showBatchSheet = false },
            onEnqueueBatch = { urls, kind ->
                showBatchSheet = false
                scope.launch {
                    val defaultChoice = if (kind == MediaKind.AUDIO) {
                        FormatChoice(
                            id = "batch-audio",
                            label = settings.defaultAudioFormat.label,
                            detail = "Best audio",
                            kind = MediaKind.AUDIO,
                            selector = "bestaudio/best",
                            container = settings.defaultAudioFormat.ext.uppercase(),
                            recommendation = RecommendationKind.AUDIO_ONLY,
                            audioFormat = settings.defaultAudioFormat,
                        )
                    } else {
                        FormatChoice(
                            id = "batch-video",
                            label = "Best ${settings.defaultVideoContainer.label}",
                            detail = "Best available",
                            kind = MediaKind.VIDEO,
                            selector = "bestvideo+bestaudio/best",
                            container = settings.defaultVideoContainer.label,
                            recommendation = RecommendationKind.RECOMMENDED,
                        )
                    }
                    urls.forEach { link ->
                        app.queueManager.enqueue(
                            DownloadRequestSpec(
                                url = link,
                                title = UrlUtils.detectPlatform(link) + " download",
                                creator = UrlUtils.detectPlatform(link),
                                platform = UrlUtils.detectPlatform(link),
                                thumbnailUrl = null,
                                durationSeconds = 0,
                                choice = defaultChoice,
                                embedMetadata = settings.embedMetadata,
                                embedThumbnail = settings.embedThumbnail,
                                useAria2c = settings.useAria2c,
                                filenameTemplate = settings.filenameTemplate,
                            ),
                            settings,
                        )
                    }
                    currentTab = YoinkTab.DOWNLOADS
                    snackbarHostState.showSnackbar("Queued ${urls.size} link${if (urls.size == 1) "" else "s"}")
                }
            },
        )
    }

    // Duplicate detection dialog
    pendingDuplicateSpec?.let { spec ->
        AlertDialog(
            onDismissRequest = { pendingDuplicateSpec = null },
            title = { Text("Already downloaded") },
            text = { Text("You already saved \"${spec.title}\" in ${spec.choice.label}. Download it again?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDuplicateSpec = null
                        scope.launch {
                            app.queueManager.enqueue(spec, settings)
                            currentTab = YoinkTab.DOWNLOADS
                        }
                    }
                ) { Text("Download again") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDuplicateSpec = null }) { Text("Skip") }
            },
        )
    }
}
