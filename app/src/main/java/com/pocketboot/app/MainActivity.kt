package com.pocketboot.app

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import android.net.Uri
import androidx.compose.material.icons.rounded.Link
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import android.app.Activity
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon as AndroidIcon
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Source
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding

class MainActivity : ComponentActivity() {
    companion object {
        const val ACTION_QUICK_MOUNT = "com.pocketboot.app.ACTION_QUICK_MOUNT"
        const val EXTRA_SHORTCUT_PATH = "extra_shortcut_path"
    }

    private var shortcutRequest by mutableStateOf<Pair<String, Int>?>(null)
    private var sharedUrlRequest by mutableStateOf<Pair<String, Int>?>(null)
    private var sharedFileUriRequest by mutableStateOf<Pair<Uri, Int>?>(null)
    private var intentNonce = 0

    private fun handleIncomingIntent(intent: Intent?) {
        when (intent?.action) {
            ACTION_QUICK_MOUNT -> {
                val path = intent.getStringExtra(EXTRA_SHORTCUT_PATH)?.trim().orEmpty()
                if (path.isNotBlank()) {
                    intentNonce++
                    shortcutRequest = path to intentNonce
                }
            }
            Intent.ACTION_SEND -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                    ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
                val url = ShareIntentParser.extractSharedHttpUrl(sharedText)
                if (url != null) {
                    intentNonce++
                    sharedUrlRequest = url to intentNonce
                }
            }
            Intent.ACTION_VIEW -> {
                val uri = intent.data
                if (uri != null) {
                    intentNonce++
                    sharedFileUriRequest = uri to intentNonce
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)
        setContent {
            PocketBootApp(
                shortcutRequest = shortcutRequest,
                sharedUrlRequest = sharedUrlRequest,
                sharedFileUriRequest = sharedFileUriRequest
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }
}

private enum class NavTab(val title: String, val navLabel: String, val index: Int) {
    HOME("PocketBoot", "Drives", 0),
    DOWNLOAD("Catalog", "Catalog", 1),
    SETTINGS("Settings", "Settings", 2)
}

private data class PendingDuplicateDownload(
    val title: String,
    val url: String,
    val fileName: String,
    val approxBytes: Long,
    val expectedSha256: String,
    val refreshSourceKey: String,
    val existingFile: ImageFile
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PocketBootApp(
    shortcutRequest: Pair<String, Int>? = null,
    sharedUrlRequest: Pair<String, Int>? = null,
    sharedFileUriRequest: Pair<Uri, Int>? = null,
    vm: PocketBootViewModel = viewModel()
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var activeTab by rememberSaveable { mutableStateOf(NavTab.HOME) }
    var showDownloadsScreen by rememberSaveable { mutableStateOf(false) }
    var autoMountDownload by rememberSaveable { mutableStateOf(false) }
    var catalogSyncNonce by remember { mutableIntStateOf(0) }
    var catalogReposNonce by remember { mutableIntStateOf(0) }
    BackHandler(enabled = activeTab != NavTab.HOME && !showDownloadsScreen) { activeTab = NavTab.HOME }

    val settings by vm.settings.collectAsState()
    val status by vm.status.collectAsState()
    val images by vm.images.collectAsState()
    val isoTypes by vm.isoTypes.collectAsState()
    val logs by vm.logs.collectAsState()
    val busy by vm.busy.collectAsState()
    val refreshingDrives by vm.refreshingDrives.collectAsState()
    val statusBannerError by vm.statusBannerError.collectAsState()
    val drivesFreeBytes by vm.drivesFreeBytes.collectAsState()
    val tempCacheBytes by vm.tempCacheBytes.collectAsState()
    val pendingResumablesCount by vm.pendingResumablesCount.collectAsState()
    val watchdogStatus by LinkWatchdogTracker.state.collectAsState()

    var forceExpandSettingsLog by remember { mutableStateOf(false) }

    var showCreateSheet by remember { mutableStateOf(false) }
    var showRootBrowserSheet by remember { mutableStateOf(false) }
    var pendingMountFile by remember { mutableStateOf<ImageFile?>(null) }
    var windowsBuilderTarget by remember { mutableStateOf<ImageFile?>(null) }
    var linuxBuilderTarget by remember { mutableStateOf<ImageFile?>(null) }
    var showVentoyBuilder by remember { mutableStateOf(false) }
    var ventoyBuilderInitialIso by remember { mutableStateOf<ImageFile?>(null) }
    var ventoyManagerTarget by remember { mutableStateOf<ImageFile?>(null) }
    var ventoyManagerBusy by remember { mutableStateOf(false) }
    var imageExplorerTarget by remember { mutableStateOf<ImageFile?>(null) }
    var imageExplorerBusy by remember { mutableStateOf(false) }
    var showDualLunCombosSheet by remember { mutableStateOf(false) }
    var decompressTarget by remember { mutableStateOf<ImageFile?>(null) }
    var compressTarget by remember { mutableStateOf<ImageFile?>(null) }
    var showStorageHygieneSheet by remember { mutableStateOf(false) }
    var showOtgFlasherSheet by remember { mutableStateOf(false) }
    var otgFlashInitialSource by remember { mutableStateOf<ImageFile?>(null) }
    var selectedInfoFile by remember { mutableStateOf<ImageFile?>(null) }
    var renameTargetFile by remember { mutableStateOf<ImageFile?>(null) }
    var confirmDeleteFile by remember { mutableStateOf<ImageFile?>(null) }
    var showQuickDiagnostics by remember { mutableStateOf(false) }
    var lastHandledShortcutNonce by rememberSaveable { mutableIntStateOf(0) }
    var lastHandledSharedUrlNonce by rememberSaveable { mutableIntStateOf(0) }
    var lastHandledSharedUriNonce by rememberSaveable { mutableIntStateOf(0) }
    var pendingSharedUrl by remember { mutableStateOf<String?>(null) }
    var pendingDuplicateDl by remember { mutableStateOf<PendingDuplicateDownload?>(null) }

    val isLightSurface = settings.surfaceMode == SurfaceMode.LIGHT
    val activeTurboDl by FastIsoDownloader.state.collectAsState()
    val queuedTurboDownloads by FastIsoDownloader.queue.collectAsState()
    val lastDownloadCompletion by FastIsoDownloader.lastCompletion.collectAsState()
    val activeUsbBuild by UsbBuildManager.state.collectAsState()
    val hasTransferActivity = activeTurboDl != null || queuedTurboDownloads.isNotEmpty() || pendingResumablesCount > 0 || lastDownloadCompletion != null
    val usbBuildCompletion by UsbBuildManager.completion.collectAsState()
    val anyBuildActive = activeUsbBuild != null || ventoyManagerBusy || imageExplorerBusy
    val anyBuildOrDlActive = anyBuildActive || (activeTurboDl != null && activeTurboDl?.isPaused != true)
    val keepScreenAwake = settings.keepScreenAwakeDuringBuilds && anyBuildOrDlActive

    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = isLightSurface
        controller.isAppearanceLightNavigationBars = isLightSurface
        if (keepScreenAwake) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(images.size, settings.defaultDir, activeUsbBuild != null) {
        vm.refreshStorageMetrics()
    }

    LaunchedEffect(activeTurboDl != null, settings.defaultDir, showDownloadsScreen) {
        vm.refreshPendingResumablesCount()
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {}

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
        }
    }

    LaunchedEffect(Unit) {
        vm.feedbackEvents.collect { evt ->
            val res = snackbarHostState.showSnackbar(
                message = evt.message,
                actionLabel = evt.actionLabel,
                duration = if (evt.isError || evt.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (res == SnackbarResult.ActionPerformed) {
                when (evt.actionKind) {
                    FeedbackActionKind.OPEN_DOWNLOADS -> showDownloadsScreen = true
                    FeedbackActionKind.VIEW_LOG, FeedbackActionKind.NONE -> {
                        forceExpandSettingsLog = true
                        activeTab = NavTab.SETTINGS
                    }
                }
            }
        }
    }

    LaunchedEffect(watchdogStatus.recentLogs) {
        vm.mirrorWatchdogLogs(watchdogStatus.recentLogs)
    }

    LaunchedEffect(watchdogStatus.refreshSignal) {
        if (watchdogStatus.refreshSignal > 0) {
            vm.refreshStatusOnly()
        }
    }

    LaunchedEffect(images) {
        vm.inspectMissingIsoTypes(images)
    }

    // Quiet 24h check against CDN-cached GitHub Pages engine.json (zero API rate limits)
    var didRunEngineCheck by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(settings.hasCompletedSetup) {
        if (!settings.hasCompletedSetup || didRunEngineCheck) return@LaunchedEffect
        didRunEngineCheck = true
        val now = System.currentTimeMillis()
        if (now - settings.lastEngineCheckMs < VentoyImageBuilder.ENGINE_CHECK_INTERVAL_MS) return@LaunchedEffect
        val remote = VentoyImageBuilder.fetchLatestReleaseInfo(allowGitHubApiFallback = false) ?: return@LaunchedEffect
        val installed = withContext(Dispatchers.IO) { VentoyImageBuilder.getInstalledVentoyInfo(context) }
        val updatedSettings = vm.settings.value.copy(
            lastEngineCheckMs = now,
            latestRemoteVentoyVersion = remote.version
        )
        vm.updateSettings(updatedSettings, rescan = false)
        val isNewer = installed.ready && AppUpdateChecker.compareSemVer(remote.version, installed.version) > 0
        if (
            isNewer &&
            updatedSettings.autoUpdateVentoyOnWifi &&
            remote.sha256.length == 64 &&
            UsbBuildManager.state.value == null &&
            VentoyImageBuilder.isUnmeteredWifiConnected(context)
        ) {
            val res = VentoyImageBuilder.updateVentoyFromGitHub(context, preResolved = remote) {}
            if (res.entries.isNotEmpty()) vm.appendLogs(res.entries)
            if (res.success) {
                vm.emitFeedback("Multi-Boot engine auto-updated to v${remote.version}.", false)
            }
        }
    }

    fun updateSettings(updated: AppSettings, rescan: Boolean = true) = vm.updateSettings(updated, rescan)
    fun refreshAll() = vm.refreshAll()
    fun showFeedback(
        message: String,
        isError: Boolean = false,
        actionLabel: String? = if (isError) "View Log" else null,
        actionKind: FeedbackActionKind = if (isError) FeedbackActionKind.VIEW_LOG else FeedbackActionKind.NONE
    ) = vm.emitFeedback(message, isError, actionLabel, actionKind)

    val multiBootDrives = remember(images, isoTypes) {
        images.filter {
            (isoTypes[it.path] ?: IsoInspector.quickGuessByName(it.name)) == IsoOsType.VENTOY_IMAGE
        }
    }

    fun addBrowsedFiles(paths: List<String>) = vm.addBrowsedFiles(paths)
    fun addBrowsedFile(resolvedPath: String) = vm.addBrowsedFiles(listOf(resolvedPath))

    val systemPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            scope.launch {
                val resolved = UsbGadgetEngine.resolveUriToPath(context, uri)
                if (resolved != null) {
                    addBrowsedFile(resolved)
                } else {
                    showFeedback("Could not locate that file on storage. Try picking it in PocketBoot Root Browser.", true)
                }
            }
        }
    }

    fun openSystemFilePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        runCatching {
            systemPickerLauncher.launch(intent)
        }.onFailure {
            showFeedback("System file picker unavailable.", true)
        }
    }

    fun pinHomeScreenShortcut(file: ImageFile) {
        runCatching {
            val sm = context.getSystemService(ShortcutManager::class.java)
            if (sm == null || !sm.isRequestPinShortcutSupported) {
                showFeedback("Your launcher does not support pinned shortcuts.", true)
                return
            }
            val intent = Intent(context, MainActivity::class.java).apply {
                action = MainActivity.ACTION_QUICK_MOUNT
                putExtra(MainActivity.EXTRA_SHORTCUT_PATH, file.path)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val shortLabel = file.name.substringBeforeLast('.').take(20).ifBlank { "Mount Drive" }
            val shortcut = ShortcutInfo.Builder(context, "pb_mount_${file.path.hashCode()}")
                .setShortLabel(shortLabel)
                .setLongLabel("Mount ${file.name}")
                .setIcon(AndroidIcon.createWithResource(context, R.drawable.ic_usb))
                .setIntent(intent)
                .build()
            sm.requestPinShortcut(shortcut, null)
            showFeedback("Requested Home Screen shortcut for ${file.name}.")
        }.onFailure {
            showFeedback("Could not create shortcut: ${it.message}", true)
        }
    }

    fun mountPath(path: String, chosenMode: MountMode, lunIndex: Int = 0, rememberMode: Boolean = false) =
        vm.mountPath(path, chosenMode, lunIndex, rememberMode)

    fun mountCombo(combo: DualLunCombo) = vm.mountCombo(combo)
    fun unmountSlot(lunIndex: Int? = null) = vm.unmountSlot(lunIndex)
    fun forceReconnectUsb() = vm.forceReconnectUsb()

    LaunchedEffect(shortcutRequest, status.hasRoot) {
        val req = shortcutRequest ?: return@LaunchedEffect
        val (shortcutPath, nonce) = req
        if (shortcutPath.isNotBlank() && nonce != lastHandledShortcutNonce && status.hasRoot) {
            lastHandledShortcutNonce = nonce
            val existingLun = status.mountedLunFor(shortcutPath)
            if (existingLun != null) {
                unmountSlot(existingLun)
            } else {
                mountPath(shortcutPath, MountMode.AUTO, lunIndex = 0, rememberMode = false)
            }
        }
    }

    LaunchedEffect(sharedUrlRequest) {
        val req = sharedUrlRequest ?: return@LaunchedEffect
        val (url, nonce) = req
        if (url.isNotBlank() && nonce != lastHandledSharedUrlNonce) {
            lastHandledSharedUrlNonce = nonce
            pendingSharedUrl = url
        }
    }

    LaunchedEffect(sharedFileUriRequest) {
        val req = sharedFileUriRequest ?: return@LaunchedEffect
        val (uri, nonce) = req
        if (nonce != lastHandledSharedUriNonce) {
            lastHandledSharedUriNonce = nonce
            val resolved = UsbGadgetEngine.resolveUriToPath(context, uri)
            if (resolved != null && IsoInspector.isSupportedDriveFileName(resolved.substringAfterLast('/'))) {
                addBrowsedFile(resolved)
                val leaf = resolved.substringAfterLast('/')
                val sz = withContext(Dispatchers.IO) { UsbGadgetEngine.queryFileSizeBytes(resolved) }
                selectedInfoFile = ImageFile(
                    path = resolved,
                    name = leaf,
                    sizeBytes = sz,
                    folderLabel = UsbGadgetEngine.friendlyFolderName(resolved.substringBeforeLast('/')),
                    isPinned = true
                )
            } else {
                showFeedback("Could not open that file directly. Import it via PocketBoot Root Browser.", true)
            }
        }
    }

    LaunchedEffect(usbBuildCompletion?.id) {
        val evt = usbBuildCompletion ?: return@LaunchedEffect
        UsbBuildManager.consumeCompletion(evt.id)
        val res = evt.result
        vm.appendLogs(res.entries)
        if (evt.cancelled) {
            showFeedback(res.userMessage, false)
        } else if (res.success && evt.kind == UsbBuildKind.OTG_FLASH) {
            showOtgFlasherSheet = false
            otgFlashInitialSource = null
            refreshAll()
            showFeedback(res.userMessage, false)
        } else if (res.success && res.createdPath != null) {
            when (evt.kind) {
                UsbBuildKind.WINDOWS -> windowsBuilderTarget = null
                UsbBuildKind.LINUX -> linuxBuilderTarget = null
                UsbBuildKind.MULTIBOOT -> {
                    showVentoyBuilder = false
                    ventoyBuilderInitialIso = null
                    vm.markIsoType(res.createdPath, IsoOsType.VENTOY_IMAGE)
                }
                UsbBuildKind.DECOMPRESS -> {
                    decompressTarget = null
                }
                UsbBuildKind.COMPRESS -> {
                    compressTarget = null
                }
                UsbBuildKind.OTG_FLASH, UsbBuildKind.OTG_BACKUP -> {
                    showOtgFlasherSheet = false
                    otgFlashInitialSource = null
                }
            }
            val updated = settings.copy(
                pinnedFiles = (settings.pinnedFiles + res.createdPath).distinct(),
                hiddenFiles = settings.hiddenFiles - res.createdPath
            )
            updateSettings(updated, rescan = true)
            if (evt.autoMountAfterBuild) {
                mountPath(res.createdPath, evt.autoMountMode, lunIndex = 0)
            } else {
                showFeedback(res.userMessage, false)
            }
        } else {
            showFeedback(res.userMessage, true)
        }
    }

    fun handleDownloadCompleted(evt: DownloadCompletionEvent) {
        vm.handleDownloadCompleted(evt) {
            showDownloadsScreen = false
            activeTab = NavTab.HOME
        }
    }

    fun startManagedTurboDownload(
        title: String,
        url: String,
        fileName: String,
        approxBytes: Long = 0L,
        expectedSha256: String = "",
        refreshSourceKey: String = "",
        bypassDuplicateCheck: Boolean = false
    ) {
        if (!bypassDuplicateCheck) {
            val dup = vm.findDuplicateImage(fileName)
            if (dup != null) {
                pendingDuplicateDl = PendingDuplicateDownload(
                    title = title,
                    url = url,
                    fileName = fileName,
                    approxBytes = approxBytes,
                    expectedSha256 = expectedSha256,
                    refreshSourceKey = refreshSourceKey,
                    existingFile = dup
                )
                return
            }
        }
        vm.startManagedTurboDownload(
            title = title,
            url = url,
            fileName = fileName,
            approxBytes = approxBytes,
            expectedSha256 = expectedSha256,
            refreshSourceKey = refreshSourceKey,
            autoMount = autoMountDownload,
            isDownloadsScreenOpen = showDownloadsScreen
        ) {
            showDownloadsScreen = false
            activeTab = NavTab.HOME
        }
    }

    PocketBootTheme(
        surfaceMode = settings.surfaceMode,
        useMonet = settings.useMonet,
        accentHex = settings.accentHex
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
        val reducedMotion = LocalReducedMotion.current
        AnimatedVisibility(
            visible = !showDownloadsScreen,
            enter = if (reducedMotion) fadeIn(tween(0)) else fadeIn(tween(200)),
            exit = if (reducedMotion) fadeOut(tween(0)) else fadeOut(tween(150))
        ) {
        Scaffold(
            containerColor = PocketColors.bgCanvas,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = PocketColors.bgCanvas,
                        titleContentColor = PocketColors.textPrimary
                    ),
                    title = {
                        Text(
                            text = if (activeTab == NavTab.HOME) "PocketBoot" else activeTab.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = PocketColors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    actions = {
                        if (hasTransferActivity) {
                            val dl = activeTurboDl
                            Surface(
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .bounceClick { showDownloadsScreen = true },
                                shape = RoundedCornerShape(999.dp),
                                color = if (dl != null) PocketColors.accentBg else PocketColors.surfaceCard,
                                border = BorderStroke(
                                    1.dp,
                                    when {
                                        dl != null -> PocketColors.accent
                                        pendingResumablesCount > 0 -> PocketColors.warning
                                        else -> PocketColors.success
                                    }
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (dl != null) {
                                        if (dl.isVerifying || dl.isInjectingMultiBoot || dl.totalBytes <= 0L) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(13.dp),
                                                strokeWidth = 2.dp,
                                                color = if (dl.isVerifying) PocketColors.success else PocketColors.accent
                                            )
                                        } else {
                                            CircularProgressIndicator(
                                                progress = { dl.progress.coerceIn(0f, 1f) },
                                                modifier = Modifier.size(13.dp),
                                                strokeWidth = 2.dp,
                                                color = if (dl.isPaused) PocketColors.warning else PocketColors.accent,
                                                trackColor = PocketColors.surfaceSubtle
                                            )
                                        }
                                        val pillText = when {
                                            dl.isVerifying -> "SHA"
                                            dl.isInjectingMultiBoot -> "Move"
                                            dl.isPaused -> "Paused"
                                            dl.totalBytes > 0L -> "${(dl.progress * 100).toInt()}%"
                                            else -> "DL"
                                        }
                                        val qSuffix = if (queuedTurboDownloads.isNotEmpty()) " +${queuedTurboDownloads.size}" else ""
                                        Text(
                                            text = "$pillText$qSuffix",
                                            style = PocketColors.monoStyle,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (dl.isPaused) PocketColors.warning else PocketColors.accentSoft
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Download,
                                            contentDescription = "Open Downloads",
                                            tint = if (pendingResumablesCount > 0) PocketColors.warning else PocketColors.success,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = if (pendingResumablesCount > 0) "$pendingResumablesCount" else "Done",
                                            style = PocketColors.monoStyle,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (pendingResumablesCount > 0) PocketColors.warning else PocketColors.success
                                        )
                                    }
                                }
                            }
                        } else if (activeTab == NavTab.DOWNLOAD) {
                            IconButton(onClick = { showDownloadsScreen = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Downloads",
                                    tint = PocketColors.accentSoft,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                        if (activeTab == NavTab.DOWNLOAD) {
                            IconButton(onClick = { catalogSyncNonce++ }) {
                                Icon(Icons.Rounded.Sync, "Sync Catalog", tint = PocketColors.textSecondary, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { catalogReposNonce++ }) {
                                Icon(Icons.Rounded.Source, "Repositories", tint = PocketColors.textSecondary, modifier = Modifier.size(20.dp))
                            }
                        }
                        if (activeTab == NavTab.HOME) {
                            IconButton(onClick = { showQuickDiagnostics = true }) {
                                Icon(Icons.Rounded.HealthAndSafety, "Pre-Flight Diagnostics", tint = PocketColors.textSecondary, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { refreshAll() }, enabled = !busy) {
                                if (busy) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = PocketColors.accent)
                                } else {
                                    Icon(Icons.Rounded.Refresh, "Refresh", tint = PocketColors.textSecondary, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                )
            },
            bottomBar = {
                Column(modifier = Modifier.background(PocketColors.bgCanvas)) {
                    val miniHaptic = LocalHapticFeedback.current
                    AnimatedVisibility(
                        visible = activeTurboDl != null && !showDownloadsScreen,
                        enter = if (reducedMotion) fadeIn(tween(0)) else fadeIn(tween(180)) + expandVertically(),
                        exit = if (reducedMotion) fadeOut(tween(0)) else fadeOut(tween(140)) + shrinkVertically()
                    ) {
                        activeTurboDl?.let { dl ->
                            val barColor = when {
                                dl.isVerifying -> PocketColors.success
                                dl.isPaused -> PocketColors.warning
                                else -> PocketColors.accent
                            }
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .bounceClick {
                                        miniHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showDownloadsScreen = true
                                    },
                                shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                                color = PocketColors.surfaceCard,
                                border = BorderStroke(0.75.dp, barColor.copy(alpha = 0.45f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 11.dp, end = 6.dp, top = 8.dp, bottom = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        PocketOsIcon(
                                            osType = IsoInspector.quickGuessByName(dl.fileName),
                                            fileName = dl.fileName,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                        ) {
                                            Text(
                                                text = dl.title,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = PocketColors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val metaText = when {
                                                dl.isVerifying -> "Verifying SHA-256…"
                                                dl.isInjectingMultiBoot -> "Moving to Multi-Boot…"
                                                dl.isPaused -> "Paused · ${(dl.progress * 100).toInt()}%"
                                                dl.totalBytes > 0L -> "${FastIsoDownloader.formatSpeed(dl.speedBytesPerSec)} · ${(dl.progress * 100).toInt()}%"
                                                else -> FastIsoDownloader.formatSpeed(dl.speedBytesPerSec)
                                            }
                                            Text(
                                                text = metaText + if (queuedTurboDownloads.isNotEmpty()) " · +${queuedTurboDownloads.size} queued" else "",
                                                style = PocketColors.monoStyle,
                                                fontSize = 11.sp,
                                                color = barColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (dl.supportsRange && !dl.isVerifying && !dl.isInjectingMultiBoot) {
                                            IconButton(
                                                onClick = {
                                                    miniHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (dl.isPaused) FastIsoDownloader.resume() else FastIsoDownloader.pause()
                                                },
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (dl.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                                    contentDescription = if (dl.isPaused) "Resume download" else "Pause download",
                                                    tint = PocketColors.textPrimary,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (dl.isVerifying || dl.isInjectingMultiBoot || dl.totalBytes <= 0L) {
                                        LinearProgressIndicator(
                                            modifier = Modifier.fillMaxWidth().height(3.dp),
                                            color = barColor,
                                            trackColor = PocketColors.surfaceSubtle
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            progress = { dl.progress.coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth().height(3.dp),
                                            color = barColor,
                                            trackColor = PocketColors.surfaceSubtle
                                        )
                                    }
                                }
                            }
                        }
                    }
                    PocketHairlineDivider()
                    NavigationBar(
                        containerColor = PocketColors.bgCanvas,
                        tonalElevation = 0.dp
                    ) {
                        NavigationBarItem(
                            selected = activeTab == NavTab.HOME,
                            onClick = { activeTab = NavTab.HOME },
                            icon = { Icon(Icons.Rounded.Storage, contentDescription = "Drives", modifier = Modifier.size(21.dp)) },
                            label = { Text(NavTab.HOME.navLabel, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = PocketColors.textPrimary,
                                selectedTextColor = PocketColors.textPrimary,
                                indicatorColor = PocketColors.surfaceSubtle,
                                unselectedIconColor = PocketColors.textMuted,
                                unselectedTextColor = PocketColors.textMuted
                            )
                        )
                        NavigationBarItem(
                            selected = activeTab == NavTab.DOWNLOAD,
                            onClick = { activeTab = NavTab.DOWNLOAD },
                            icon = { Icon(Icons.Rounded.Download, contentDescription = "Catalog", modifier = Modifier.size(21.dp)) },
                            label = { Text(NavTab.DOWNLOAD.navLabel, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = PocketColors.textPrimary,
                                selectedTextColor = PocketColors.textPrimary,
                                indicatorColor = PocketColors.surfaceSubtle,
                                unselectedIconColor = PocketColors.textMuted,
                                unselectedTextColor = PocketColors.textMuted
                            )
                        )
                        NavigationBarItem(
                            selected = activeTab == NavTab.SETTINGS,
                            onClick = {
                                forceExpandSettingsLog = false
                                activeTab = NavTab.SETTINGS
                            },
                            icon = { Icon(Icons.Rounded.Settings, contentDescription = "Settings", modifier = Modifier.size(21.dp)) },
                            label = { Text(NavTab.SETTINGS.navLabel, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = PocketColors.textPrimary,
                                selectedTextColor = PocketColors.textPrimary,
                                indicatorColor = PocketColors.surfaceSubtle,
                                unselectedIconColor = PocketColors.textMuted,
                                unselectedTextColor = PocketColors.textMuted
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            // Smooth directional slide + fade transition between tabs
            AnimatedContent(
                targetState = activeTab,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                transitionSpec = {
                    val forward = targetState.index >= initialState.index
                    val slideIn = slideInHorizontally(
                        animationSpec = tween(220, easing = FastOutSlowInEasing)
                    ) { width -> if (forward) width / 9 else -width / 9 }
                    val slideOut = slideOutHorizontally(
                        animationSpec = tween(180, easing = FastOutSlowInEasing)
                    ) { width -> if (forward) -width / 9 else width / 9 }
                    (slideIn + fadeIn(tween(220))) togetherWith (slideOut + fadeOut(tween(150)))
                },
                label = "tabTransition"
            ) { tab ->
                when (tab) {
                    NavTab.HOME -> {
                        HomeScreen(
                            status = status,
                            watchdogStatus = watchdogStatus,
                            activeUsbBuild = activeUsbBuild,
                            onCancelUsbBuild = {
                                UsbBuildManager.cancelActiveBuild(context)
                                showFeedback("Cancelling ${activeUsbBuild?.kind?.label ?: "USB"} build...")
                            },
                            images = images,
                            isoTypes = isoTypes,
                            busy = busy,
                            isRefreshing = refreshingDrives,
                            errorBanner = statusBannerError,
                            onDismissError = { vm.dismissErrorBanner() },
                            onDismissWatchdogBanner = { LinkWatchdogTracker.dismissBanner() },
                            onViewLog = {
                                forceExpandSettingsLog = true
                                activeTab = NavTab.SETTINGS
                            },
                            onRetryRoot = { refreshAll() },
                            verifiedPaths = settings.verifiedIsoPaths.toSet(),
                            rememberedModes = settings.fileModes,
                            onQuickMount = { img, mode -> mountPath(img.path, mode, lunIndex = 0, rememberMode = false) },
                            onRequestMount = { img -> pendingMountFile = img },
                            onUnmountSlot = { lun -> unmountSlot(lun) },
                            onForceReconnect = { forceReconnectUsb() },
                            onOpenCreateBlank = { showCreateSheet = true },
                            onOpenCreateVentoy = {
                                ventoyBuilderInitialIso = null
                                showVentoyBuilder = true
                            },
                            onOpenBrowse = { showRootBrowserSheet = true },
                            onOpenOtgFlasher = {
                                otgFlashInitialSource = null
                                showOtgFlasherSheet = true
                            },
                            onOpenDecompress = { img -> decompressTarget = img },
                            dualLunCombos = settings.dualLunCombos,
                            onMountDualLunCombo = { combo -> mountCombo(combo) },
                            onOpenDualLunCombos = { showDualLunCombosSheet = true },
                            onToggleMountedReadOnly = { lun -> vm.toggleMountedReadOnly(lun) },
                            onBatchHide = { paths -> vm.batchHideImages(paths) },
                            onBatchDelete = { filesToDel -> vm.batchDeleteImages(filesToDel) },
                            onBatchCopyToMultiBoot = { filesToCopy, mbPath -> vm.batchCopyToMultiBoot(filesToCopy, mbPath) },
                            onOpenStorageHygiene = { showStorageHygieneSheet = true },
                            onTapFileCard = { img -> selectedInfoFile = img },
                            onOpenCatalog = { activeTab = NavTab.DOWNLOAD },
                            freeSpaceBytes = drivesFreeBytes
                        )
                    }

                    NavTab.DOWNLOAD -> {
                        DownloadScreen(
                            settings = settings,
                            existingFileNames = images.map { it.name.lowercase() }.toSet(),
                            externalSyncNonce = catalogSyncNonce,
                            externalReposNonce = catalogReposNonce,
                            onConsumeSyncNonce = { catalogSyncNonce = 0 },
                            onConsumeReposNonce = { catalogReposNonce = 0 },
                            onUpdateSettings = { updated -> updateSettings(updated, rescan = false) },
                            onStartTurboDownload = { title, url, fileName, approxBytes, sha, refreshKey ->
                                startManagedTurboDownload(title, url, fileName, approxBytes, sha, refreshKey)
                            },
                            onAppendLog = { entry -> vm.appendLog(entry) },
                            onMessage = { msg, isErr -> showFeedback(msg, isErr) }
                        )
                    }

                    NavTab.SETTINGS -> {
                        SettingsScreen(
                            status = status,
                            settings = settings,
                            logs = logs,
                            forceExpandLogs = forceExpandSettingsLog,
                            isOperationActive = anyBuildActive || activeTurboDl != null,
                            onUpdateSettings = { updated -> updateSettings(updated, rescan = true) },
                            onResetNormalUsb = { unmountSlot(null) },
                            onClearLogs = { vm.clearLogs() },
                            onOpenStorageHygiene = { showStorageHygieneSheet = true },
                            onMessage = { msg, isErr -> showFeedback(msg, isErr) }
                        )
                    }
                }
            }
        }

        }
        AnimatedVisibility(
            visible = showDownloadsScreen,
            enter = if (reducedMotion) fadeIn(tween(0)) else fadeIn(tween(220)) + slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 10 },
            exit = if (reducedMotion) fadeOut(tween(0)) else fadeOut(tween(160)) + slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { it / 10 }
        ) {
            DownloadsScreen(
                settings = settings,
                multiBootDrives = multiBootDrives,
                autoMountAfterDownload = autoMountDownload,
                onAutoMountChanged = { autoMountDownload = it },
                onUpdateSettings = { updated -> updateSettings(updated, rescan = false) },
                onStartTurboDownload = { title, url, fileName, approxBytes, sha, refreshKey ->
                    startManagedTurboDownload(title, url, fileName, approxBytes, sha, refreshKey)
                },
                onDownloadCompleted = { evt -> handleDownloadCompleted(evt) },
                onQuickMountCompleted = { path ->
                    val resolved = UsbGadgetEngine.resolveDirectPath(path)
                    val found = images.firstOrNull { UsbGadgetEngine.resolveDirectPath(it.path) == resolved }
                    if (found != null) {
                        pendingMountFile = found
                    } else {
                        mountPath(resolved, MountMode.AUTO, lunIndex = 0, rememberMode = false)
                    }
                },
                onOpenWindowsBuilderForPath = { path ->
                    val resolved = UsbGadgetEngine.resolveDirectPath(path)
                    val cached = images.firstOrNull { UsbGadgetEngine.resolveDirectPath(it.path) == resolved }
                    if (cached != null && cached.sizeBytes > 0L) {
                        windowsBuilderTarget = cached
                    } else {
                        scope.launch {
                            val resolvedImg = withContext(Dispatchers.IO) {
                                val publicF = java.io.File(resolved.replaceFirst("/data/media/0", "/storage/emulated/0"))
                                val sz = if (publicF.exists() && publicF.length() > 0L) {
                                    publicF.length()
                                } else {
                                    val q = ShellSafety.shellQuote(resolved)
                                    com.topjohnwu.superuser.Shell.cmd("stat -c '%s' $q 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
                                }
                                val parent = resolved.substringBeforeLast('/', "")
                                ImageFile(
                                    path = resolved,
                                    name = resolved.substringAfterLast('/'),
                                    sizeBytes = sz,
                                    folderLabel = UsbGadgetEngine.friendlyFolderName(parent)
                                )
                            }
                            windowsBuilderTarget = resolvedImg
                        }
                    }
                },
                onAddCompletedToMultiBoot = { path ->
                    val resolved = UsbGadgetEngine.resolveDirectPath(path)
                    val targetMb = multiBootDrives.firstOrNull()
                    if (targetMb != null) {
                        ventoyManagerTarget = targetMb
                        showFeedback("Select ${resolved.substringAfterLast('/')} inside Multi-Boot Manager to add.")
                    }
                },
                onBrowseCatalog = {
                    showDownloadsScreen = false
                    activeTab = NavTab.DOWNLOAD
                },
                onResumablesCountChanged = { count -> vm.setPendingResumablesCount(count) },
                onAppendLog = { entry -> vm.appendLog(entry) },
                onMessage = { msg, isErr -> showFeedback(msg, isErr) },
                onClose = { showDownloadsScreen = false }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = if (showDownloadsScreen) 8.dp else 74.dp)
        )
        }

        // First-Launch Default Folder Setup Dialog
        if (!settings.hasCompletedSetup) {
            FirstLaunchFolderDialog(
                onConfirm = { chosenDir ->
                    scope.launch {
                        UsbGadgetEngine.ensureDirectoryExists(chosenDir, context)
                        val updatedDirs = listOf(chosenDir)
                        updateSettings(
                            settings.copy(
                                hasCompletedSetup = true,
                                defaultDir = chosenDir,
                                scanDirs = updatedDirs
                            ),
                            rescan = true
                        )
                        showFeedback("Default folder set to ${UsbGadgetEngine.friendlyFolderName(chosenDir)}.")
                    }
                }
            )
        }

        // OS-Aware Mount / Unmount / Multi-LUN Protocol Sheet (with >2.2 GB CD-ROM guard & Ventoy)
        pendingMountFile?.let { file ->
            val osType = isoTypes[file.path] ?: IsoInspector.quickGuessByName(file.name)
            val mountedLun = status.mountedLunFor(file.path)
            val existingVentoy = images.firstOrNull {
                (isoTypes[it.path] ?: IsoInspector.quickGuessByName(it.name)) == IsoOsType.VENTOY_IMAGE
            }
            MountProtocolSheet(
                file = file,
                osType = osType,
                mountedLun = mountedLun,
                multiLunSupported = status.multiLunSupported,
                primaryOccupied = status.isMounted && status.mountedFile != file.path,
                secondaryOccupied = status.isSecondaryMounted && status.secondaryMountedFile != file.path,
                existingVentoyDrive = existingVentoy,
                initialRememberMode = settings.fileModes.containsKey(file.path),
                onDismiss = { pendingMountFile = null },
                onSelectProtocol = { mode, lun, rememberFlag ->
                    pendingMountFile = null
                    if (!rememberFlag && settings.fileModes.containsKey(file.path)) {
                        val cleared = settings.fileModes - file.path
                        updateSettings(settings.copy(fileModes = cleared), rescan = false)
                    }
                    mountPath(file.path, mode, lun, rememberMode = rememberFlag)
                },
                onUnmountThis = { lun ->
                    pendingMountFile = null
                    unmountSlot(lun)
                },
                onOpenWindowsBuilder = {
                    pendingMountFile = null
                    windowsBuilderTarget = file
                },
                onOpenLinuxBuilder = {
                    pendingMountFile = null
                    linuxBuilderTarget = file
                },
                onOpenVentoyForIso = {
                    pendingMountFile = null
                    if (existingVentoy != null) {
                        ventoyManagerTarget = existingVentoy
                    } else {
                        ventoyBuilderInitialIso = file
                        showVentoyBuilder = true
                    }
                },
                onOpenVentoyManager = {
                    pendingMountFile = null
                    ventoyManagerTarget = file
                }
            )
        }

        // Rufus-Style Windows Bootable USB Builder Sheet (with Custom Presets)
        windowsBuilderTarget?.let { isoFile ->
            WindowsBuilderSheet(
                isoFile = isoFile,
                defaultDir = settings.defaultDir,
                presets = settings.autounattendPresets,
                systemTweaksPresets = settings.systemTweaksPresets,
                systemTweaksSearchHistory = settings.systemTweaksSearchHistory,
                building = activeUsbBuild?.kind == UsbBuildKind.WINDOWS,
                progress = if (activeUsbBuild?.kind == UsbBuildKind.WINDOWS) activeUsbBuild?.progress ?: WindowsBuildProgress() else WindowsBuildProgress(),
                onDismiss = { windowsBuilderTarget = null },
                onCancelBuild = {
                    UsbBuildManager.cancelActiveBuild(context)
                    showFeedback("Cancelling Windows USB build...")
                },
                onSavePreset = { preset ->
                    val updatedPresets = (settings.autounattendPresets.filterNot { it.name.equals(preset.name, true) } + preset)
                    updateSettings(settings.copy(autounattendPresets = updatedPresets), rescan = false)
                    showFeedback("Saved preset \"${preset.name}\".")
                },
                onDeletePreset = { presetName ->
                    val updatedPresets = settings.autounattendPresets.filterNot { it.name == presetName }
                    updateSettings(settings.copy(autounattendPresets = updatedPresets), rescan = false)
                    showFeedback("Deleted preset \"$presetName\".")
                },
                onSaveSystemTweaksPreset = { tp ->
                    val updated = settings.systemTweaksPresets.filterNot { it.name.equals(tp.name, true) } + tp
                    updateSettings(settings.copy(systemTweaksPresets = updated), rescan = false)
                    showFeedback("Saved System Tweaks preset \"${tp.name}\".")
                },
                onDeleteSystemTweaksPreset = { tpName ->
                    val updated = settings.systemTweaksPresets.filterNot { it.name == tpName }
                    updateSettings(settings.copy(systemTweaksPresets = updated), rescan = false)
                    showFeedback("Deleted System Tweaks preset \"$tpName\".")
                },
                onUpdateSearchHistory = { hist ->
                    updateSettings(settings.copy(systemTweaksSearchHistory = hist), rescan = false)
                },
                onStartBuild = { cfg ->
                    if (anyBuildActive || !UsbBuildManager.startWindowsBuild(context, cfg)) {
                        showFeedback("Another USB build is already running. Wait or cancel it first.", true)
                    }
                }
            )
        }

        // Linux Persistent USB Builder Sheet (casper-rw / persistence ext4)
        linuxBuilderTarget?.let { isoFile ->
            LinuxBuilderSheet(
                isoFile = isoFile,
                defaultDir = settings.defaultDir,
                building = activeUsbBuild?.kind == UsbBuildKind.LINUX,
                progress = if (activeUsbBuild?.kind == UsbBuildKind.LINUX) activeUsbBuild?.progress ?: WindowsBuildProgress() else WindowsBuildProgress(),
                onDismiss = { linuxBuilderTarget = null },
                onCancelBuild = {
                    UsbBuildManager.cancelActiveBuild(context)
                    showFeedback("Cancelling Linux USB build...")
                },
                onStartBuild = { cfg ->
                    if (anyBuildActive || !UsbBuildManager.startLinuxBuild(context, cfg)) {
                        showFeedback("Another USB build is already running. Wait or cancel it first.", true)
                    }
                }
            )
        }

        // Ventoy Multi-Boot .img Builder Sheet
        if (showVentoyBuilder) {
            VentoyBuilderSheet(
                defaultDir = settings.defaultDir,
                initialIso = ventoyBuilderInitialIso,
                presets = settings.autounattendPresets,
                systemTweaksPresets = settings.systemTweaksPresets,
                systemTweaksSearchHistory = settings.systemTweaksSearchHistory,
                building = activeUsbBuild?.kind == UsbBuildKind.MULTIBOOT,
                onSavePreset = { preset ->
                    val updatedPresets = (settings.autounattendPresets.filterNot { it.name.equals(preset.name, true) } + preset)
                    updateSettings(settings.copy(autounattendPresets = updatedPresets), rescan = false)
                    showFeedback("Saved preset \"${preset.name}\".")
                },
                onDeletePreset = { presetName ->
                    val updatedPresets = settings.autounattendPresets.filterNot { it.name == presetName }
                    updateSettings(settings.copy(autounattendPresets = updatedPresets), rescan = false)
                    showFeedback("Deleted preset \"$presetName\".")
                },
                onSaveSystemTweaksPreset = { tp ->
                    val updated = settings.systemTweaksPresets.filterNot { it.name.equals(tp.name, true) } + tp
                    updateSettings(settings.copy(systemTweaksPresets = updated), rescan = false)
                    showFeedback("Saved System Tweaks preset \"${tp.name}\".")
                },
                onDeleteSystemTweaksPreset = { tpName ->
                    val updated = settings.systemTweaksPresets.filterNot { it.name == tpName }
                    updateSettings(settings.copy(systemTweaksPresets = updated), rescan = false)
                    showFeedback("Deleted System Tweaks preset \"$tpName\".")
                },
                onUpdateSearchHistory = { hist ->
                    updateSettings(settings.copy(systemTweaksSearchHistory = hist), rescan = false)
                },
                latestRemoteVentoyVersion = settings.latestRemoteVentoyVersion,
                progress = if (activeUsbBuild?.kind == UsbBuildKind.MULTIBOOT) activeUsbBuild?.progress ?: WindowsBuildProgress() else WindowsBuildProgress(),
                onDismiss = {
                    showVentoyBuilder = false
                    ventoyBuilderInitialIso = null
                },
                onCancelBuild = {
                    UsbBuildManager.cancelActiveBuild(context)
                    showFeedback("Cancelling Multi-Boot drive build...")
                },
                onStartBuild = { cfg ->
                    if (anyBuildActive || !UsbBuildManager.startMultiBootBuild(context, cfg)) {
                        showFeedback("Another USB build is already running. Wait or cancel it first.", true)
                    }
                },
                onMessage = { msg, isErr -> showFeedback(msg, isErr) }
            )
        }

        // In-App Ventoy ISO Manager Sheet (Add / Remove ISOs anytime)
        if (showDualLunCombosSheet) {
            DualLunCombosSheet(
                combos = settings.dualLunCombos,
                images = images.filterNot { IsoInspector.isCompressedImageName(it.name) },
                multiLunSupported = status.multiLunSupported,
                busy = busy,
                onDismiss = { showDualLunCombosSheet = false },
                onMountCombo = { combo ->
                    showDualLunCombosSheet = false
                    mountCombo(combo)
                },
                onSaveCombo = { newCombo ->
                    val updated = settings.dualLunCombos.filterNot { it.id == newCombo.id } + newCombo
                    updateSettings(settings.copy(dualLunCombos = updated), rescan = false)
                    showFeedback("Saved Dual-LUN combo '${newCombo.name}'.")
                },
                onDeleteCombo = { comboId ->
                    val updated = settings.dualLunCombos.filterNot { it.id == comboId }
                    updateSettings(settings.copy(dualLunCombos = updated), rescan = false)
                    showFeedback("Removed Dual-LUN combo.")
                }
            )
        }

        decompressTarget?.let { compFile ->
            val isDecompActive = activeUsbBuild?.kind == UsbBuildKind.DECOMPRESS
            val decompProgress = if (isDecompActive) activeUsbBuild?.progress ?: WindowsBuildProgress() else WindowsBuildProgress()
            CompressedImageSheet(
                sourceFile = compFile,
                defaultDir = settings.defaultDir,
                building = isDecompActive,
                progress = decompProgress,
                onDismiss = { if (!isDecompActive) decompressTarget = null },
                onCancelBuild = { UsbBuildManager.cancelActiveBuild(context) },
                onStartDecompress = { cfg ->
                    if (!UsbBuildManager.startDecompress(context, cfg)) {
                        showFeedback("Another build or flash job is already running.", true)
                    }
                }
            )
        }

        if (showOtgFlasherSheet) {
            val isOtgActive = activeUsbBuild?.kind == UsbBuildKind.OTG_FLASH || activeUsbBuild?.kind == UsbBuildKind.OTG_BACKUP
            val otgProgress = if (isOtgActive) activeUsbBuild?.progress ?: WindowsBuildProgress() else WindowsBuildProgress()
            OtgFlasherSheet(
                initialSource = otgFlashInitialSource,
                availableImages = images,
                defaultDir = settings.defaultDir,
                presets = settings.autounattendPresets,
                systemTweaksPresets = settings.systemTweaksPresets,
                systemTweaksSearchHistory = settings.systemTweaksSearchHistory,
                isAnyVirtualDriveMounted = status.isAnyMounted,
                flashing = isOtgActive,
                progress = otgProgress,
                onDismiss = {
                    if (!isOtgActive) {
                        showOtgFlasherSheet = false
                        otgFlashInitialSource = null
                    }
                },
                onUnmountAllVirtual = { unmountSlot(null) },
                onCancelFlash = { UsbBuildManager.cancelActiveBuild(context) },
                onSavePreset = { preset ->
                    val updatedPresets = (settings.autounattendPresets.filterNot { it.name.equals(preset.name, true) } + preset)
                    updateSettings(settings.copy(autounattendPresets = updatedPresets), rescan = false)
                    showFeedback("Saved preset \"${preset.name}\".")
                },
                onDeletePreset = { presetName ->
                    val updatedPresets = settings.autounattendPresets.filterNot { it.name == presetName }
                    updateSettings(settings.copy(autounattendPresets = updatedPresets), rescan = false)
                    showFeedback("Deleted preset \"$presetName\".")
                },
                onSaveSystemTweaksPreset = { tp ->
                    val updated = settings.systemTweaksPresets.filterNot { it.name.equals(tp.name, true) } + tp
                    updateSettings(settings.copy(systemTweaksPresets = updated), rescan = false)
                    showFeedback("Saved System Tweaks preset \"${tp.name}\".")
                },
                onDeleteSystemTweaksPreset = { tpName ->
                    val updated = settings.systemTweaksPresets.filterNot { it.name == tpName }
                    updateSettings(settings.copy(systemTweaksPresets = updated), rescan = false)
                    showFeedback("Deleted System Tweaks preset \"$tpName\".")
                },
                onUpdateSearchHistory = { hist ->
                    updateSettings(settings.copy(systemTweaksSearchHistory = hist), rescan = false)
                },
                onStartRawFlash = { cfg ->
                    if (!UsbBuildManager.startOtgFlash(context, cfg)) {
                        showFeedback("Another build or flash job is already running.", true)
                    }
                },
                onStartWindowsOtgFlash = { cfg ->
                    if (!UsbBuildManager.startOtgWindowsFlash(context, cfg)) {
                        showFeedback("Another build or flash job is already running.", true)
                    }
                },
                onStartLinuxOtgFlash = { cfg ->
                    if (!UsbBuildManager.startOtgLinuxFlash(context, cfg)) {
                        showFeedback("Another build or flash job is already running.", true)
                    }
                },
                onStartMultiBootOtgFlash = { cfg ->
                    if (!UsbBuildManager.startOtgMultiBootFlash(context, cfg)) {
                        showFeedback("Another build or flash job is already running.", true)
                    }
                },
                onStartOtgBackup = { cfg ->
                    if (!UsbBuildManager.startOtgBackup(context, cfg)) {
                        showFeedback("Another build or backup job is already running.", true)
                    }
                }
            )
        }

        imageExplorerTarget?.let { expFile ->
            val expMountedLun = status.mountedLunFor(expFile.path)
            ImageExplorerSheet(
                imgFile = expFile,
                isMountedToPc = expMountedLun != null,
                defaultExportDir = settings.defaultDir,
                onDismiss = {
                    imageExplorerBusy = false
                    imageExplorerTarget = null
                },
                onUnmountFirst = { unmountSlot(expMountedLun) },
                onImageModified = {
                    vm.rescanImagesOnly()
                },
                onMessage = { msg, err -> showFeedback(msg, err) },
                onBusyChanged = { imageExplorerBusy = it }
            )
        }

        ventoyManagerTarget?.let { vFile ->
            val vMountedLun = status.mountedLunFor(vFile.path)
            VentoyManagerSheet(
                ventoyFile = vFile,
                isMountedToPc = vMountedLun != null,
                availableIsos = images,
                presets = settings.autounattendPresets,
                systemTweaksPresets = settings.systemTweaksPresets,
                systemTweaksSearchHistory = settings.systemTweaksSearchHistory,
                defaultDir = settings.defaultDir,
                onSavePreset = { preset ->
                    val updatedPresets = (settings.autounattendPresets.filterNot { it.name.equals(preset.name, true) } + preset)
                    updateSettings(settings.copy(autounattendPresets = updatedPresets), rescan = false)
                    showFeedback("Saved preset \"${preset.name}\".")
                },
                onDeletePreset = { presetName ->
                    val updatedPresets = settings.autounattendPresets.filterNot { it.name == presetName }
                    updateSettings(settings.copy(autounattendPresets = updatedPresets), rescan = false)
                    showFeedback("Deleted preset \"$presetName\".")
                },
                onSaveSystemTweaksPreset = { tp ->
                    val updated = settings.systemTweaksPresets.filterNot { it.name.equals(tp.name, true) } + tp
                    updateSettings(settings.copy(systemTweaksPresets = updated), rescan = false)
                    showFeedback("Saved System Tweaks preset \"${tp.name}\".")
                },
                onDeleteSystemTweaksPreset = { tpName ->
                    val updated = settings.systemTweaksPresets.filterNot { it.name == tpName }
                    updateSettings(settings.copy(systemTweaksPresets = updated), rescan = false)
                    showFeedback("Deleted System Tweaks preset \"$tpName\".")
                },
                onUpdateSearchHistory = { hist ->
                    updateSettings(settings.copy(systemTweaksSearchHistory = hist), rescan = false)
                },
                onDismiss = {
                    ventoyManagerBusy = false
                    ventoyManagerTarget = null
                },
                onUnmountFirst = { unmountSlot(vMountedLun) },
                onLibraryChanged = { refreshAll() },
                onMessage = { msg, isErr -> showFeedback(msg, isErr) },
                onBusyChanged = { ventoyManagerBusy = it }
            )
        }

        // Built-in Root File Browser Sheet
        if (showRootBrowserSheet) {
            val mountedSet = buildSet {
                if (status.mountedFile.isNotEmpty()) add(status.mountedFile)
                if (status.secondaryMountedFile.isNotEmpty()) add(status.secondaryMountedFile)
            }
            val addedSet = remember(images) {
                images.map { UsbGadgetEngine.resolveDirectPath(it.path) }.toSet()
            }
            RootFileBrowserSheet(
                initialDir = settings.defaultDir,
                defaultDir = settings.defaultDir,
                addedPaths = addedSet,
                mountedPaths = mountedSet,
                onDismiss = { showRootBrowserSheet = false },
                onOpenSystemPicker = { openSystemFilePicker() },
                onSelectFiles = { selectedPaths ->
                    showRootBrowserSheet = false
                    addBrowsedFiles(selectedPaths)
                },
                onFileRenamed = { oldPath, newPath ->
                    val updatedPinned = settings.pinnedFiles.map { if (it == oldPath) newPath else it }
                    val updatedModes = settings.fileModes.toMutableMap().apply {
                        remove(oldPath)?.let { put(newPath, it) }
                    }
                    updateSettings(settings.copy(pinnedFiles = updatedPinned, fileModes = updatedModes), rescan = true)
                },
                onFileDeleted = { deletedPath ->
                    val updated = settings.copy(
                        pinnedFiles = settings.pinnedFiles - deletedPath,
                        hiddenFiles = settings.hiddenFiles - deletedPath
                    )
                    updateSettings(updated, rescan = true)
                },
                onMessage = { msg, isErr -> showFeedback(msg, isErr) }
            )
        }

        // Create Blank Drive Bottom Sheet
        if (showCreateSheet) {
            PocketModalBottomSheet(
                onDismissRequest = { if (!busy) showCreateSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = PocketColors.surfaceCard
            ) {
                CreateBlankSheetContent(
                    defaultDir = settings.defaultDir,
                    busy = busy,
                    onCreate = { dir, name, sizeMb, mountNow ->
                        vm.createBlankDrive(dir, name, sizeMb, mountNow) {
                            showCreateSheet = false
                        }
                    }
                )
            }
        }

        // File Tap Action Sheet: Direct Mount / Unmount / OS Builder / Checksum / Rename / Delete
        selectedInfoFile?.let { file ->
            val osType = isoTypes[file.path] ?: IsoInspector.quickGuessByName(file.name)
            val mountedLun = status.mountedLunFor(file.path)
            FileInfoBottomSheet(
                file = file,
                mountedLun = mountedLun,
                osType = osType,
                hasRoot = status.hasRoot,
                busy = busy,
                rememberedModeLabel = settings.fileModes[file.path]?.let { runCatching { MountMode.valueOf(it).shortLabel }.getOrNull() },
                onDismiss = { selectedInfoFile = null },
                onOpenMountSheet = {
                    selectedInfoFile = null
                    pendingMountFile = file
                },
                onUnmountThis = { lun ->
                    selectedInfoFile = null
                    unmountSlot(lun)
                },
                onOpenWindowsBuilder = {
                    selectedInfoFile = null
                    windowsBuilderTarget = file
                },
                onOpenLinuxBuilder = {
                    selectedInfoFile = null
                    linuxBuilderTarget = file
                },
                onOpenVentoyManager = {
                    selectedInfoFile = null
                    ventoyManagerTarget = file
                },
                onOpenImageExplorer = {
                    selectedInfoFile = null
                    imageExplorerTarget = file
                },
                onOpenDecompress = {
                    selectedInfoFile = null
                    decompressTarget = file
                },
                onOpenCompress = {
                    selectedInfoFile = null
                    compressTarget = file
                },
                onOpenOtgFlasherForFile = {
                    selectedInfoFile = null
                    otgFlashInitialSource = file
                    showOtgFlasherSheet = true
                },
                onClearRememberedMode = {
                    updateSettings(settings.copy(fileModes = settings.fileModes - file.path), rescan = false)
                    showFeedback("Cleared 1-tap quick mount mode for ${file.name}.")
                },
                onRequestRename = {
                    selectedInfoFile = null
                    renameTargetFile = file
                },
                onRemoveFromList = {
                    val updated = settings.copy(
                        pinnedFiles = settings.pinnedFiles - file.path,
                        hiddenFiles = (settings.hiddenFiles + file.path).distinct()
                    )
                    selectedInfoFile = null
                    updateSettings(updated, rescan = true)
                    showFeedback("Removed ${file.name} from list (file kept on phone).")
                },
                onRequestDelete = {
                    selectedInfoFile = null
                    confirmDeleteFile = file
                },
                onMessage = { msg, isErr -> showFeedback(msg, isErr) }
            )
        }

        // Rename File Dialog
        renameTargetFile?.let { file ->
            val isMounted = status.mountedLunFor(file.path) != null
            val ext = when {
                file.name.endsWith(".img.xz", true) -> ".img.xz"
                file.name.endsWith(".img.gz", true) -> ".img.gz"
                file.name.endsWith(".img.zst", true) -> ".img.zst"
                file.name.endsWith(".iso.xz", true) -> ".iso.xz"
                file.name.endsWith(".iso.gz", true) -> ".iso.gz"
                file.name.endsWith(".iso.zst", true) -> ".iso.zst"
                file.name.endsWith(".iso", true) -> ".iso"
                file.name.endsWith(".img", true) -> ".img"
                else -> ""
            }
            val baseName = if (ext.isNotEmpty()) file.name.dropLast(ext.length) else file.name
            var newName by remember(file.path) { mutableStateOf(baseName) }

            AlertDialog(
                onDismissRequest = { renameTargetFile = null },
                containerColor = PocketColors.surfaceCard,
                title = { Text("Rename File", color = PocketColors.textPrimary) },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isMounted) {
                            Text("Unmount this drive before renaming it.", style = MaterialTheme.typography.bodySmall, color = PocketColors.warning)
                        }
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            label = { Text("New name") },
                            suffix = if (ext.isNotEmpty()) {
                                { Text(ext, style = MaterialTheme.typography.labelMedium, color = PocketColors.accentSoft) }
                            } else null,
                            singleLine = true,
                            enabled = !isMounted,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            renameTargetFile = null
                            vm.renameImage(file, newName, isMounted)
                        },
                        enabled = !isMounted && newName.trim().isNotEmpty() && !newName.contains('/'),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PocketColors.accent,
                            contentColor = PocketColors.onAccent
                        )
                    ) {
                        Text("Rename", fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { renameTargetFile = null }) {
                        Text("Cancel", color = PocketColors.textSecondary)
                    }
                }
            )
        }

        // Permanent Delete Confirmation Dialog
        confirmDeleteFile?.let { file ->
            AlertDialog(
                onDismissRequest = { confirmDeleteFile = null },
                containerColor = PocketColors.surfaceCard,
                title = { Text("Delete Permanently?", color = PocketColors.textPrimary) },
                text = {
                    Text(
                        text = "Delete ${file.name} from your phone? This frees ${UsbGadgetEngine.formatBytes(file.sizeBytes)} and cannot be undone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PocketColors.textSecondary
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val delLun = status.mountedLunFor(file.path)
                            confirmDeleteFile = null
                            vm.deleteImage(file, delLun)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PocketColors.danger,
                            contentColor = Color.White
                        )
                    ) {
                        Text("Delete")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDeleteFile = null }) {
                        Text("Cancel", color = PocketColors.textSecondary)
                    }
                }
            )
        }

        compressTarget?.let { cFile ->
            val compActive = activeUsbBuild?.kind == UsbBuildKind.COMPRESS
            CompressImageSheet(
                sourceFile = cFile,
                defaultDir = settings.defaultDir,
                compressing = compActive,
                progress = if (compActive) activeUsbBuild?.progress ?: WindowsBuildProgress() else WindowsBuildProgress(),
                onDismiss = { if (!compActive) compressTarget = null },
                onCancelCompress = { UsbBuildManager.cancelActiveBuild(context) },
                onStartCompress = { cfg ->
                    if (!UsbBuildManager.startCompress(context, cfg)) {
                        showFeedback("Another build or archive job is already running.", true)
                    }
                }
            )
        }

        if (showStorageHygieneSheet) {
            StorageHygieneSheet(
                images = images,
                isoTypes = isoTypes,
                status = status,
                settings = settings,
                isOperationActive = anyBuildActive || activeTurboDl != null,
                onDismiss = { showStorageHygieneSheet = false },
                onLibraryChanged = { refreshAll() },
                onMessage = { msg, isErr -> showFeedback(msg, isErr) }
            )
        }

        pendingSharedUrl?.let { sharedUrl ->
            var sharedName by remember(sharedUrl) { mutableStateOf(ShareIntentParser.deriveFileNameFromUrl(sharedUrl)) }
            PocketModalBottomSheet(
                onDismissRequest = { pendingSharedUrl = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = PocketColors.surfaceCard
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PocketSheetHeader(
                        icon = Icons.Rounded.Link,
                        tint = PocketColors.accentSoft,
                        iconBg = PocketColors.accentBg,
                        title = "Download Shared Link",
                        subtitle = sharedUrl,
                        subtitleMono = true
                    )
                    OutlinedTextField(
                        value = sharedName,
                        onValueChange = { sharedName = it },
                        label = { Text("Save filename") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Button(
                        onClick = {
                            val cleanF = sharedName.trim().ifBlank { "shared-image.iso" }
                            pendingSharedUrl = null
                            showDownloadsScreen = true
                            startManagedTurboDownload(
                                title = cleanF.substringBeforeLast('.'),
                                url = sharedUrl,
                                fileName = cleanF
                            )
                        },
                        enabled = sharedName.trim().isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                    ) {
                        Text(
                            if (activeTurboDl != null) "Add to Download Queue" else "Start Turbo Download",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                }
            }
        }

        pendingDuplicateDl?.let { dupReq ->
            AlertDialog(
                onDismissRequest = { pendingDuplicateDl = null },
                containerColor = PocketColors.surfaceCard,
                title = { Text("ISO Already in Drives", color = PocketColors.warning) },
                text = {
                    Text(
                        "${dupReq.existingFile.name} (${UsbGadgetEngine.formatBytes(dupReq.existingFile.sizeBytes)}) already exists in ${dupReq.existingFile.folderLabel}. Download another copy anyway?",
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketColors.textPrimary
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            pendingDuplicateDl = null
                            startManagedTurboDownload(
                                title = dupReq.title,
                                url = dupReq.url,
                                fileName = dupReq.fileName,
                                approxBytes = dupReq.approxBytes,
                                expectedSha256 = dupReq.expectedSha256,
                                refreshSourceKey = dupReq.refreshSourceKey,
                                bypassDuplicateCheck = true
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                    ) {
                        Text("Download Anyway", fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDuplicateDl = null }) {
                        Text("Cancel", color = PocketColors.textSecondary)
                    }
                }
            )
        }

        if (showQuickDiagnostics) {
            DiagnosticsSheet(onDismiss = { showQuickDiagnostics = false })
        }
    }
}

