package com.yoink.downloader

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
import com.yoink.downloader.data.settings.YoinkSettings
import com.yoink.downloader.designsystem.YoinkTheme
import com.yoink.downloader.storage.StorageHelper
import com.yoink.downloader.ui.BatchDownloadSheet
import com.yoink.downloader.ui.DownloadsScreen
import com.yoink.downloader.ui.HomeScreen
import com.yoink.downloader.ui.LibraryScreen
import com.yoink.downloader.ui.MediaPreviewSheet
import com.yoink.downloader.ui.SettingsScreen
import kotlinx.coroutines.launch

private enum class YoinkTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    DOWNLOADS("Downloads", Icons.Rounded.Download),
    LIBRARY("Library", Icons.Rounded.FolderOpen),
    SETTINGS("Settings", Icons.Rounded.Settings),
}

class MainActivity : ComponentActivity() {

    private var sharedUrlState = mutableStateOf<String?>(null)

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Best effort; downloads work either way */ }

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
        setContent {
            val settings by app.settingsStore.settingsFlow.collectAsStateWithLifecycle(initialValue = YoinkSettings())
            YoinkTheme(themeMode = settings.themeMode, dynamicColor = settings.dynamicColor) {
                YoinkRootApp(
                    app = app,
                    settings = settings,
                    incomingSharedUrl = sharedUrlState.value,
                    onConsumeSharedUrl = { sharedUrlState.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingUrl(intent)?.let { sharedUrlState.value = it }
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
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    val downloads by app.database.downloadDao().observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val profiles by app.database.profileDao().observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val templates by app.database.commandTemplateDao().observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val engineHealth by app.engine.health.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(YoinkTab.HOME) }
    var urlInput by remember { mutableStateOf("") }
    var quickMode by remember { mutableStateOf(MediaKind.VIDEO) }
    var isFetching by remember { mutableStateOf(false) }
    var homeError by remember { mutableStateOf<String?>(null) }
    var clipboardSuggestion by remember { mutableStateOf<String?>(null) }
    var activePreview by remember { mutableStateOf<MediaPreview?>(null) }
    var showBatchSheet by remember { mutableStateOf(false) }
    var pendingDuplicateSpec by remember { mutableStateOf<DownloadRequestSpec?>(null) }
    var engineStatusMsg by remember { mutableStateOf<String?>(null) }

    fun inspectUrl(raw: String) {
        val normalized = UrlUtils.normalizeUrl(raw)
        if (!UrlUtils.isValidMediaUrl(normalized)) {
            homeError = "Please paste a valid http/https media link."
            return
        }
        homeError = null
        isFetching = true
        scope.launch {
            app.engine.fetchPreview(normalized, settings)
                .onSuccess { preview ->
                    activePreview = preview
                }
                .onFailure { err ->
                    homeError = err.localizedMessage ?: "Could not inspect this link."
                }
            isFetching = false
        }
    }

    // Check clipboard once on foreground resume (no background polling)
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
            currentTab = YoinkTab.HOME
            urlInput = incomingSharedUrl
            onConsumeSharedUrl()
            inspectUrl(incomingSharedUrl)
        }
    }

    val activeCount = downloads.count {
        it.parsedStatus == DownloadStatus.RUNNING ||
            it.parsedStatus == DownloadStatus.FETCHING ||
            it.parsedStatus == DownloadStatus.QUEUED
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                YoinkTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = {
                            if (tab == YoinkTab.DOWNLOADS && activeCount > 0) {
                                BadgedBox(badge = { Badge { Text("$activeCount") } }) {
                                    Icon(tab.icon, contentDescription = tab.label)
                                }
                            } else {
                                Icon(tab.icon, contentDescription = tab.label)
                            }
                        },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when (currentTab) {
                YoinkTab.HOME -> HomeScreen(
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
                    onOpenDownloads = { currentTab = YoinkTab.DOWNLOADS },
                    onOpenLibrary = { currentTab = YoinkTab.LIBRARY },
                    onOpenEngineHealth = { currentTab = YoinkTab.SETTINGS },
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
                )

                YoinkTab.DOWNLOADS -> DownloadsScreen(
                    downloads = downloads,
                    onCancel = { app.queueManager.cancel(it) },
                    onRetry = { app.queueManager.retry(it) },
                    onDelete = { app.queueManager.delete(it) },
                    onClearCompleted = { app.queueManager.clearCompleted() },
                    onClearFailed = { app.queueManager.clearFailed() },
                )

                YoinkTab.LIBRARY -> LibraryScreen(
                    downloads = downloads,
                    onToggleFavorite = { id, fav ->
                        scope.launch { app.database.downloadDao().setFavorite(id, fav) }
                    },
                    onDelete = { app.queueManager.delete(it) },
                )

                YoinkTab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    settingsStore = app.settingsStore,
                    scope = scope,
                    engineHealth = engineHealth,
                    profiles = profiles,
                    templates = templates,
                    statusMessage = engineStatusMsg,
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
                )
            }
        }
    }

    // Smart Media Preview & Playlist Sheet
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
                        snackbarHostState.showSnackbar("Added to queue")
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
