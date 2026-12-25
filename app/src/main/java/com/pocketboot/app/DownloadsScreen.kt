package com.pocketboot.app

import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.CircularProgressIndicator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dedicated full-screen Transfer Manager: Active Turbo Download telemetry, Direct URL downloader,
 * destination & speed settings, resumable `.part` downloads, and completed SHA-256 actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    settings: AppSettings,
    multiBootDrives: List<ImageFile>,
    autoMountAfterDownload: Boolean,
    onAutoMountChanged: (Boolean) -> Unit,
    onUpdateSettings: (AppSettings) -> Unit,
    onStartTurboDownload: (title: String, url: String, fileName: String, approxBytes: Long, expectedSha256: String, refreshSourceKey: String) -> Unit,
    onDownloadCompleted: (DownloadCompletionEvent) -> Unit,
    onQuickMountCompleted: (String) -> Unit,
    onOpenWindowsBuilderForPath: (String) -> Unit,
    onAddCompletedToMultiBoot: (String) -> Unit,
    onBrowseCatalog: () -> Unit,
    onResumablesCountChanged: (Int) -> Unit = {},
    onAppendLog: (LogEntry) -> Unit,
    onMessage: (String, Boolean) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val defaultDir = settings.defaultDir
    val activeDownloads by FastIsoDownloader.activeDownloads.collectAsState()
    val turboState = activeDownloads.firstOrNull { !it.isPaused } ?: activeDownloads.firstOrNull()
    val runningCount = activeDownloads.count { !it.isPaused }
    val maxConcurrent = settings.maxConcurrentDownloads.coerceIn(1, 4)
    val slotsFull = runningCount >= maxConcurrent
    val lastCompletion by FastIsoDownloader.lastCompletion.collectAsState()
    val queuedDownloads by FastIsoDownloader.queue.collectAsState()
    var selectedInspectorId by remember { mutableStateOf<String?>(null) }
    var pendingCancelId by remember { mutableStateOf<String?>(null) }
    var showConfirmCancelAll by remember { mutableStateOf(false) }
    var lastFailedTransfer by remember { mutableStateOf<Pair<String, PendingResumableDownload?>?>(null) }
    var showConfirmClearQueue by remember { mutableStateOf(false) }
    var pendingDiscardResumable by remember { mutableStateOf<PendingResumableDownload?>(null) }
    var showConfirmClearHistory by remember { mutableStateOf(false) }

    BackHandler { onClose() }

    val activeMultiBootTarget = remember(settings.downloadTargetMultiBootPath, multiBootDrives) {
        val target = settings.downloadTargetMultiBootPath
        if (target.isBlank()) null else multiBootDrives.firstOrNull {
            UsbGadgetEngine.resolveDirectPath(it.path) == UsbGadgetEngine.resolveDirectPath(target)
        }
    }

    var pendingResumables by remember { mutableStateOf<List<PendingResumableDownload>>(emptyList()) }
    val turboActive = activeDownloads.isNotEmpty()
    LaunchedEffect(activeDownloads.map { it.id }) {
        if (selectedInspectorId != null && activeDownloads.none { it.id == selectedInspectorId }) {
            selectedInspectorId = null
        }
    }
    LaunchedEffect(activeDownloads.size, settings.defaultDir) {
        val list = withContext(Dispatchers.IO) {
            FastIsoDownloader.scanPendingResumableDownloads(context)
        }
        pendingResumables = list
        onResumablesCountChanged(list.size)
    }

    var customUrl by rememberSaveable { mutableStateOf("") }
    var folderMenuExpanded by remember { mutableStateOf(false) }
    var showAddFolderDialog by remember { mutableStateOf(false) }
    var showSpeedSettingsDialog by remember { mutableStateOf(false) }
    var historyExpanded by rememberSaveable { mutableStateOf(false) }
    var showAllHistory by rememberSaveable { mutableStateOf(false) }
    var historyEntries by remember { mutableStateOf<List<DownloadHistoryEntry>>(emptyList()) }
    var verifyingHistoryId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit, lastCompletion, historyExpanded) {
        historyEntries = withContext(Dispatchers.IO) { DownloadHistoryStore.load(context) }
    }
    var freeBytes by remember(defaultDir) { mutableStateOf(0L) }
    var dirFreeMap by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }

    var hasNotifPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    var askedNotifOnce by rememberSaveable { mutableStateOf(false) }
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        askedNotifOnce = true
    }

    LaunchedEffect(defaultDir, turboState == null) {
        freeBytes = withContext(Dispatchers.IO) { UsbGadgetEngine.getFreeSpaceBytes(defaultDir) }
    }
    LaunchedEffect(folderMenuExpanded, settings.scanDirs) {
        if (folderMenuExpanded) {
            dirFreeMap = withContext(Dispatchers.IO) {
                settings.scanDirs.associateWith { d -> UsbGadgetEngine.getFreeSpaceBytes(d) }
            }
        }
    }

    val trimmedCustomUrl = customUrl.trim()
    val urlInvalid = trimmedCustomUrl.isNotEmpty() && !ShellSafety.isValidHttpUrl(trimmedCustomUrl)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = PocketColors.bgCanvas
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            val destSummary = activeMultiBootTarget?.let { "→ ${it.name}" }
                ?: buildString {
                    append(UsbGadgetEngine.friendlyFolderName(defaultDir))
                    if (freeBytes > 0L) append(" · ${UsbGadgetEngine.formatBytes(freeBytes)} free")
                }
            val headerSub = when {
                activeDownloads.size > 1 -> "$runningCount/$maxConcurrent active · ${FastIsoDownloader.formatSpeed(activeDownloads.filterNot { it.isPaused }.sumOf { it.speedBytesPerSec })} total"
                turboState != null -> turboState.statusText.ifBlank { "Active transfer" }
                queuedDownloads.isNotEmpty() -> "${queuedDownloads.size} queued · $destSummary"
                pendingResumables.isNotEmpty() -> "${pendingResumables.size} paused · $destSummary"
                lastCompletion != null -> "Download complete · $destSummary"
                else -> destSummary
            }
            PocketScreenTopBar(
                title = "Transfers",
                subtitle = headerSub,
                onBack = onClose,
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box {
                            val isDirectMb = activeMultiBootTarget != null
                            Surface(
                                modifier = Modifier.bounceClick {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    folderMenuExpanded = true
                                },
                                shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                                color = if (isDirectMb) PocketColors.violetBg else PocketColors.surfaceSubtle,
                                border = BorderStroke(
                                    0.75.dp,
                                    if (isDirectMb) PocketColors.violet.copy(alpha = 0.65f) else PocketColors.border
                                )
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isDirectMb) Icons.Rounded.Layers else Icons.Rounded.FolderOpen,
                                        contentDescription = "Destination folder",
                                        tint = if (isDirectMb) PocketColors.violet else PocketColors.accentSoft,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = folderMenuExpanded,
                                onDismissRequest = { folderMenuExpanded = false },
                                modifier = Modifier.background(PocketColors.surfaceCard)
                            ) {
                                settings.scanDirs.forEach { dir ->
                                    val isSelected = activeMultiBootTarget == null && dir == defaultDir
                                    val dirFree = dirFreeMap[dir] ?: 0L
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(
                                                    text = UsbGadgetEngine.friendlyFolderName(dir),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = if (isSelected) PocketColors.accentSoft else PocketColors.textPrimary
                                                )
                                                Text(
                                                    text = if (dirFree > 0L) {
                                                        "${dir.replaceFirst("/data/media/0", "Internal")} · ${UsbGadgetEngine.formatBytes(dirFree)} free"
                                                    } else {
                                                        dir.replaceFirst("/data/media/0", "Internal")
                                                    },
                                                    style = PocketColors.monoStyle,
                                                    color = PocketColors.textMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (isSelected) Icons.Rounded.Check else Icons.Rounded.Folder,
                                                contentDescription = null,
                                                tint = if (isSelected) PocketColors.accentSoft else PocketColors.textSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            folderMenuExpanded = false
                                            val reordered = (listOf(dir) + settings.scanDirs.filter { it != dir }).distinct()
                                            onUpdateSettings(settings.copy(defaultDir = dir, scanDirs = reordered, downloadTargetMultiBootPath = ""))
                                            onMessage("Save folder set to ${UsbGadgetEngine.friendlyFolderName(dir)}.", false)
                                        }
                                    )
                                }

                                if (multiBootDrives.isNotEmpty()) {
                                    PocketHairlineDivider()
                                    multiBootDrives.forEach { mb ->
                                        val isSelMb = activeMultiBootTarget?.path == mb.path
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(
                                                        text = "Directly into ${mb.name}",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = if (isSelMb) PocketColors.violet else PocketColors.textPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "Auto-moves downloaded ISO into Multi-Boot",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = PocketColors.textMuted
                                                    )
                                                }
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (isSelMb) Icons.Rounded.Check else Icons.Rounded.Layers,
                                                    contentDescription = null,
                                                    tint = PocketColors.violet,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                folderMenuExpanded = false
                                                onUpdateSettings(settings.copy(downloadTargetMultiBootPath = mb.path))
                                                onMessage("Downloads will move directly into ${mb.name}.", false)
                                            }
                                        )
                                    }
                                }

                                PocketHairlineDivider()
                                DropdownMenuItem(
                                    text = { Text("Add new folder…", style = MaterialTheme.typography.labelLarge, color = PocketColors.accentSoft) },
                                    leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null, tint = PocketColors.accentSoft, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        folderMenuExpanded = false
                                        showAddFolderDialog = true
                                    }
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier.padding(end = 6.dp).bounceClick { showSpeedSettingsDialog = true },
                            shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                            color = PocketColors.surfaceSubtle,
                            border = BorderStroke(0.75.dp, PocketColors.border)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Rounded.Tune, "Transfer settings", tint = PocketColors.textSecondary, modifier = Modifier.size(15.dp))
                                Text(
                                    if (settings.downloadSpeedLimitMbSec > 0) "$maxConcurrent× · ${settings.downloadConnections}t · ${settings.downloadSpeedLimitMbSec}M" else "${maxConcurrent} act · ${settings.downloadConnections}x",
                                    style = PocketColors.monoStyle,
                                    color = PocketColors.textPrimary
                                )
                            }
                        }
                    }
                }
            )

            // ===== SCROLLABLE BODY =====
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = PocketColors.infoBlueBg,
                        border = BorderStroke(0.75.dp, PocketColors.infoBlue.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            Icon(Icons.Rounded.Info, null, tint = PocketColors.infoBlue, modifier = Modifier.size(18.dp))
                            Text(
                                "Enable notifications to see live background progress and Pause/Cancel controls.",
                                style = MaterialTheme.typography.bodySmall,
                                color = PocketColors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            val permPermanentlyDenied = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                askedNotifOnce &&
                                (context as? Activity)?.let {
                                    !ActivityCompat.shouldShowRequestPermissionRationale(it, android.Manifest.permission.POST_NOTIFICATIONS)
                                } == true
                            TextButton(onClick = {
                                if (permPermanentlyDenied) {
                                    runCatching {
                                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        }
                                        context.startActivity(intent)
                                    }.onFailure {
                                        onMessage("Could not open notification settings.", true)
                                    }
                                } else {
                                    notifPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }) {
                                Text(if (permPermanentlyDenied) "Settings" else "Grant", color = PocketColors.infoBlue, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // 1. Active Turbo Downloads (Supports 1..4 concurrent active slots)
                AnimatedVisibility(
                    visible = activeDownloads.isNotEmpty(),
                    enter = fadeIn(tween(220)) + expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
                    exit = fadeOut(tween(180)) + shrinkVertically()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (activeDownloads.size > 1) {
                            val totalSpd = activeDownloads.filterNot { it.isPaused }.sumOf { it.speedBytesPerSec }
                            val allPaused = activeDownloads.all { it.isPaused }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PocketSectionHeader(
                                    "Active · $runningCount/$maxConcurrent (${FastIsoDownloader.formatSpeed(totalSpd)})",
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(
                                        onClick = { if (allPaused) FastIsoDownloader.resumeAll() else FastIsoDownloader.pauseAll() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            if (allPaused) "Resume all" else "Pause all",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PocketColors.accentSoft
                                        )
                                    }
                                    TextButton(
                                        onClick = { showConfirmCancelAll = true },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("Cancel all", style = MaterialTheme.typography.labelSmall, color = PocketColors.danger)
                                    }
                                }
                            }
                        }
                        activeDownloads.forEach { dl ->
                            key(dl.id) {
                                val animatedProgress by animateFloatAsState(
                                    targetValue = dl.progress.coerceIn(0f, 1f),
                                    animationSpec = tween(320),
                                    label = "dlProgress_${dl.id}"
                                )
                                Surface(
                                    modifier = Modifier.fillMaxWidth().bounceClick { selectedInspectorId = dl.id },
                                    shape = RoundedCornerShape(PocketTokens.CardRadius),
                                    color = PocketColors.surfaceCard,
                                    border = BorderStroke(0.75.dp, PocketColors.accent.copy(alpha = 0.45f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(11.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(PocketColors.surfaceInput)
                                                    .padding(7.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                PocketOsIcon(
                                                    osType = IsoInspector.quickGuessByName(dl.fileName),
                                                    fileName = dl.fileName,
                                                    modifier = Modifier.size(26.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    dl.title,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = PocketColors.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = if (dl.targetMultiBootPath.isNotBlank()) "${dl.fileName} → ${dl.targetMultiBootPath.substringAfterLast('/')}" else dl.fileName,
                                                    style = PocketColors.monoStyle,
                                                    color = PocketColors.textMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (dl.supportsRange && !dl.isVerifying && !dl.isInjectingMultiBoot) {
                                                    IconButton(
                                                        onClick = { if (dl.isPaused) FastIsoDownloader.resume(dl.id) else FastIsoDownloader.pause(dl.id) },
                                                        modifier = Modifier.size(44.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = if (dl.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                                            contentDescription = if (dl.isPaused) "Resume" else "Pause",
                                                            tint = PocketColors.textPrimary,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    onClick = { pendingCancelId = dl.id },
                                                    modifier = Modifier.size(44.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Close, "Cancel", tint = PocketColors.textMuted, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }

                                        if (dl.isVerifying || dl.isInjectingMultiBoot) {
                                            LinearProgressIndicator(
                                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                                                color = if (dl.isVerifying) PocketColors.success else PocketColors.accent,
                                                trackColor = PocketColors.surfaceSubtle
                                            )
                                            Text(dl.statusText, style = PocketColors.monoStyle, color = if (dl.isVerifying) PocketColors.success else PocketColors.textSecondary)
                                        } else if (dl.totalBytes > 0L) {
                                            SolidDownloadProgressBar(progress = animatedProgress, heightDp = 6)
                                            if (dl.chunks.isNotEmpty()) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(0.55f),
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    dl.chunks.take(8).forEach { ch ->
                                                        val p = ch.progress.coerceIn(0f, 1f)
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .height(4.dp)
                                                                .clip(RoundedCornerShape(2.dp))
                                                                .background(
                                                                    when {
                                                                        p >= 0.99f -> PocketColors.accent
                                                                        p > 0f -> PocketColors.accent.copy(alpha = 0.45f)
                                                                        else -> PocketColors.surfaceSubtle
                                                                    }
                                                                )
                                                        )
                                                    }
                                                }
                                            }
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(
                                                    text = "${UsbGadgetEngine.formatBytes(dl.downloadedBytes)} / ${UsbGadgetEngine.formatBytes(dl.totalBytes)} · ${(dl.progress * 100).toInt()}%",
                                                    style = PocketColors.monoStyle,
                                                    color = PocketColors.textSecondary
                                                )
                                                Text(
                                                    text = if (dl.isPaused) "Paused" else "${FastIsoDownloader.formatSpeed(dl.speedBytesPerSec)} · ${FastIsoDownloader.formatEta(dl.etaSeconds)}",
                                                    style = PocketColors.monoStyle,
                                                    color = if (dl.isPaused) PocketColors.textMuted else PocketColors.textSecondary
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = buildList {
                                                        if (dl.chunks.isNotEmpty()) add("${dl.chunks.size} chunks")
                                                        if (dl.peakSpeedBytesPerSec > 0L) add("Peak ${FastIsoDownloader.formatSpeed(dl.peakSpeedBytesPerSec)}")
                                                        if (dl.finalHost.isNotBlank()) add(dl.finalHost)
                                                    }.joinToString(" · ").ifBlank { "Tap card for live details" },
                                                    style = PocketColors.monoStyle,
                                                    color = PocketColors.textMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text("Chunks & Details", style = MaterialTheme.typography.labelSmall, color = PocketColors.accentSoft)
                                                    Icon(Icons.Rounded.ExpandMore, null, tint = PocketColors.accentSoft, modifier = Modifier.size(15.dp))
                                                }
                                            }
                                        } else {
                                            LinearProgressIndicator(
                                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                                                color = PocketColors.accent,
                                                trackColor = PocketColors.surfaceSubtle
                                            )
                                            Text("${UsbGadgetEngine.formatBytes(dl.downloadedBytes)} · ${FastIsoDownloader.formatSpeed(dl.speedBytesPerSec)}", style = PocketColors.monoStyle, color = PocketColors.accentSoft)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Recent Completed Download Card
                AnimatedVisibility(
                    visible = lastCompletion != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    lastCompletion?.let { done ->
                        val isMismatch = done.checksumStatus == ChecksumVerifyStatus.MISMATCH
                        val isVerified = done.checksumStatus == ChecksumVerifyStatus.VERIFIED_MATCH
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = when {
                                isMismatch -> PocketColors.dangerBg
                                isVerified -> PocketColors.successBg
                                else -> PocketColors.surfaceCard
                            },
                            border = BorderStroke(
                                1.dp,
                                when {
                                    isMismatch -> PocketColors.danger
                                    isVerified -> PocketColors.success
                                    else -> PocketColors.accent
                                }
                            )
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(
                                        imageVector = if (isMismatch) Icons.Rounded.WarningAmber else Icons.Rounded.VerifiedUser,
                                        contentDescription = null,
                                        tint = when {
                                            isMismatch -> PocketColors.danger
                                            isVerified -> PocketColors.success
                                            else -> PocketColors.accentSoft
                                        },
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = when {
                                                isMismatch -> "SHA-256 Checksum Mismatch!"
                                                isVerified -> "Verified Genuine ISO"
                                                done.injectedMultiBootPath != null -> "Added to ${done.injectedMultiBootPath.substringAfterLast('/')}"
                                                else -> "Download Complete"
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = PocketColors.textPrimary
                                        )
                                        Text(done.fileName, style = PocketColors.monoStyle, color = PocketColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (!done.computedSha256.isNullOrBlank()) {
                                        IconButton(
                                            onClick = {
                                                val cm = context.getSystemService(ClipboardManager::class.java)
                                                cm?.setPrimaryClip(ClipData.newPlainText("SHA-256", done.computedSha256))
                                                onMessage("SHA-256 copied.", false)
                                            },
                                            modifier = Modifier.size(44.dp)
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, "Copy SHA-256", tint = PocketColors.accentSoft, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    IconButton(
                                        onClick = { FastIsoDownloader.dismissLastCompletion() },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(Icons.Rounded.Close, "Dismiss", tint = PocketColors.textMuted, modifier = Modifier.size(16.dp))
                                    }
                                }
                                if (!done.computedSha256.isNullOrBlank()) {
                                    Text(
                                        text = "SHA-256: ${done.computedSha256}",
                                        style = PocketColors.monoStyle,
                                        color = PocketColors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isMismatch && done.injectedMultiBootPath == null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Surface(
                                            modifier = Modifier.weight(1f).bounceClick {
                                                scope.launch {
                                                    val res = UsbGadgetEngine.deleteImageFile(done.savedPath, null, context)
                                                    onMessage(res.userMessage, !res.success)
                                                    if (res.success) {
                                                        val savedResolved = UsbGadgetEngine.resolveDirectPath(done.savedPath)
                                                        DownloadHistoryStore.load(context)
                                                            .filter { UsbGadgetEngine.resolveDirectPath(it.savedPath) == savedResolved }
                                                            .forEach { DownloadHistoryStore.remove(context, it.id) }
                                                        FastIsoDownloader.dismissLastCompletion()
                                                    }
                                                }
                                            },
                                            shape = RoundedCornerShape(PocketTokens.CompactButtonRadius),
                                            color = PocketColors.dangerBg,
                                            border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.danger)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Rounded.DeleteOutline, null, tint = PocketColors.danger, modifier = Modifier.size(15.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Delete Corrupt File", style = MaterialTheme.typography.labelMedium, color = PocketColors.danger, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                } else if (!isMismatch && done.injectedMultiBootPath == null) {
                                    val isWinIso = done.fileName.endsWith(".iso", true) &&
                                        (IsoInspector.quickGuessByName(done.fileName) == IsoOsType.WINDOWS || done.title.contains("Win", true))
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Surface(
                                            modifier = Modifier.weight(1f).bounceClick {
                                                onClose()
                                                onQuickMountCompleted(done.savedPath)
                                            },
                                            shape = RoundedCornerShape(PocketTokens.CompactButtonRadius),
                                            color = PocketColors.accentBg,
                                            border = BorderStroke(1.dp, PocketColors.accent)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Rounded.Usb, null, tint = PocketColors.accentSoft, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Mount", style = MaterialTheme.typography.labelSmall, color = PocketColors.accentSoft, maxLines = 1)
                                            }
                                        }
                                        if (isWinIso) {
                                            Surface(
                                                modifier = Modifier.weight(1.25f).bounceClick {
                                                    onClose()
                                                    onOpenWindowsBuilderForPath(done.savedPath)
                                                },
                                                shape = RoundedCornerShape(PocketTokens.CompactButtonRadius),
                                                color = PocketColors.infoBlueBg,
                                                border = BorderStroke(1.dp, PocketColors.infoBlue)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                                                    horizontalArrangement = Arrangement.Center,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(Icons.Rounded.Build, null, tint = PocketColors.infoBlue, modifier = Modifier.size(14.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Win USB", style = MaterialTheme.typography.labelSmall, color = PocketColors.infoBlue, maxLines = 1)
                                                }
                                            }
                                        }
                                        if (done.fileName.endsWith(".iso", true) && multiBootDrives.isNotEmpty()) {
                                            Surface(
                                                modifier = Modifier.weight(1.25f).bounceClick {
                                                    onClose()
                                                    onAddCompletedToMultiBoot(done.savedPath)
                                                },
                                                shape = RoundedCornerShape(PocketTokens.CompactButtonRadius),
                                                color = PocketColors.violetBg,
                                                border = BorderStroke(1.dp, PocketColors.violet)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                                                    horizontalArrangement = Arrangement.Center,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(Icons.Rounded.Layers, null, tint = PocketColors.violet, modifier = Modifier.size(14.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Multi-Boot", style = MaterialTheme.typography.labelSmall, color = PocketColors.violet, maxLines = 1)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 2b. Queued Downloads (FIFO Waitlist)
                AnimatedVisibility(
                    visible = queuedDownloads.isNotEmpty(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PocketSectionHeader("Download Queue · ${queuedDownloads.size}", modifier = Modifier.weight(1f))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (!slotsFull) {
                                    TextButton(
                                        onClick = {
                                            val started = FastIsoDownloader.startQueue(context)
                                            if (started > 0) onMessage("Started $started queued download(s).", false)
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            if (runningCount == 0) "Start queue" else "Fill slots",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PocketColors.accentSoft
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = { showConfirmClearQueue = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("Clear all", style = MaterialTheme.typography.labelSmall, color = PocketColors.danger)
                                }
                            }
                        }
                        PocketGroupedCard {
                            queuedDownloads.forEachIndexed { qIdx, qItem ->
                                if (qIdx > 0) PocketHairlineDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PocketStatusBadge("#${qIdx + 1}", PocketColors.infoBlue, PocketColors.infoBlueBg)
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(qItem.title, style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(qItem.fileName, style = PocketColors.monoStyle, color = PocketColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (!slotsFull) {
                                        IconButton(
                                            onClick = {
                                                val ok = FastIsoDownloader.startQueuedNow(qItem.id, context)
                                                if (!ok) onMessage("All $maxConcurrent active download slots are currently busy.", false)
                                            },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, "Start now", tint = PocketColors.success, modifier = Modifier.size(19.dp))
                                        }
                                    }
                                    if (qIdx > 0) {
                                        IconButton(
                                            onClick = { FastIsoDownloader.moveQueueItemToTop(qItem.id) },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(Icons.Rounded.ExpandLess, "Move to top of queue", tint = PocketColors.accentSoft, modifier = Modifier.size(19.dp))
                                        }
                                    }
                                    IconButton(
                                        onClick = { FastIsoDownloader.removeFromQueue(qItem.id) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(Icons.Rounded.Close, "Remove from queue", tint = PocketColors.textMuted, modifier = Modifier.size(17.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Resumable Unfinished Downloads
                AnimatedVisibility(
                    visible = pendingResumables.isNotEmpty(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PocketSectionHeader("Unfinished Downloads · Resumable", trailing = "${pendingResumables.size}")
                        pendingResumables.forEach { item ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = PocketColors.surfaceCard,
                                border = BorderStroke(1.dp, PocketColors.warning.copy(alpha = 0.7f))
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(PocketColors.warningBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PocketOsIcon(
                                            osType = IsoInspector.quickGuessByName(item.fileName),
                                            fileName = item.fileName,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(item.title, style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "${(item.progress * 100).toInt()}% · ${UsbGadgetEngine.formatBytes(item.downloadedBytes)} / ${UsbGadgetEngine.formatBytes(item.totalBytes)}",
                                            style = PocketColors.monoStyle,
                                            color = PocketColors.warning
                                        )
                                    }
                                    IconButton(
                                        onClick = { pendingDiscardResumable = item },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, "Discard", tint = PocketColors.danger, modifier = Modifier.size(18.dp))
                                    }
                                    Surface(
                                        modifier = Modifier.bounceClick {
                                            FastIsoDownloader.resumeFromSidecar(
                                                context = context,
                                                pending = item,
                                                autoVerifySha256 = settings.autoVerifySha256,
                                                onComplete = { evt -> scope.launch { onDownloadCompleted(evt) } },
                                                onError = { err ->
                                                    scope.launch {
                                                        val list = withContext(Dispatchers.IO) {
                                                            FastIsoDownloader.scanPendingResumableDownloads(context)
                                                        }
                                                        pendingResumables = list
                                                        onResumablesCountChanged(list.size)
                                                        lastFailedTransfer = err to item
                                                        onMessage(err, true)
                                                    }
                                                },
                                                onLog = { entry -> scope.launch { onAppendLog(entry) } }
                                            )
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        color = PocketColors.accent
                                    ) {
                                        Text("Resume", modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = PocketColors.onAccent)
                                    }
                                }
                            }
                        }
                    }
                }

                // 3b. Inline Failed Transfer Retry / Refresh Card
                lastFailedTransfer?.let { (errText, retrySidecar) ->
                    Surface(
                        shape = RoundedCornerShape(PocketTokens.CardRadius),
                        color = PocketColors.dangerBg,
                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.danger.copy(alpha = 0.7f))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(13.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.WarningAmber, null, tint = PocketColors.danger, modifier = Modifier.size(18.dp))
                                Text(
                                    "Transfer Failed",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PocketColors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { lastFailedTransfer = null },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, "Dismiss", tint = PocketColors.textMuted, modifier = Modifier.size(16.dp))
                                }
                            }
                            Text(errText, style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                            if (retrySidecar != null) {
                                Button(
                                    onClick = {
                                        lastFailedTransfer = null
                                        FastIsoDownloader.resumeFromSidecar(
                                            context = context,
                                            pending = retrySidecar,
                                            autoVerifySha256 = settings.autoVerifySha256,
                                            onComplete = { evt -> scope.launch { onDownloadCompleted(evt) } },
                                            onError = { err ->
                                                scope.launch {
                                                    lastFailedTransfer = err to retrySidecar
                                                    onMessage(err, true)
                                                }
                                            },
                                            onLog = { entry -> scope.launch { onAppendLog(entry) } }
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth().height(PocketTokens.PrimaryButtonHeight),
                                    shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                                ) {
                                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry / Refresh Link", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // 4. Direct URL & Auto-mount
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PocketSectionHeader("Direct link")
                    Surface(
                        shape = RoundedCornerShape(PocketTokens.CardRadius),
                        color = PocketColors.surfaceCard,
                        border = BorderStroke(0.75.dp, PocketColors.border)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = customUrl,
                                        onValueChange = { customUrl = it },
                                        placeholder = { Text("Paste .iso or .img URL…", style = MaterialTheme.typography.bodyMedium, color = PocketColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        leadingIcon = { Icon(Icons.Rounded.Link, null, tint = PocketColors.textSecondary, modifier = Modifier.size(18.dp)) },
                                        trailingIcon = {
                                            if (customUrl.isNotEmpty()) {
                                                IconButton(onClick = { customUrl = "" }) {
                                                    Icon(Icons.Rounded.Close, "Clear URL", tint = PocketColors.textMuted, modifier = Modifier.size(17.dp))
                                                }
                                            } else {
                                                IconButton(
                                                    onClick = {
                                                        val cm = context.getSystemService(ClipboardManager::class.java)
                                                        val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                                        if (clipText.isNotBlank()) customUrl = clipText.trim() else onMessage("Clipboard is empty.", false)
                                                    }
                                                ) {
                                                    Icon(Icons.Rounded.ContentPaste, "Paste URL", tint = PocketColors.accentSoft, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        },
                                        isError = urlInvalid,
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                        keyboardActions = KeyboardActions(
                                            onGo = {
                                                if (ShellSafety.isValidHttpUrl(trimmedCustomUrl)) {
                                                    val name = Uri.parse(trimmedCustomUrl).lastPathSegment
                                                        ?.takeIf { it.contains('.') } ?: "custom-image.iso"
                                                    onStartTurboDownload(name, trimmedCustomUrl, name, 0L, "", "")
                                                    customUrl = ""
                                                }
                                            }
                                        ),
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = PocketColors.accent,
                                            unfocusedBorderColor = PocketColors.border,
                                            focusedContainerColor = PocketColors.surfaceInput,
                                            unfocusedContainerColor = PocketColors.surfaceInput,
                                            focusedTextColor = PocketColors.textPrimary,
                                            unfocusedTextColor = PocketColors.textPrimary
                                        )
                                    )
                                    val canSubmitUrl = trimmedCustomUrl.isNotEmpty() && !urlInvalid
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(PocketTokens.ButtonRadius))
                                            .background(if (canSubmitUrl) PocketColors.accent else PocketColors.surfaceSubtle)
                                            .bounceClick(enabled = canSubmitUrl) {
                                                val guessedName = Uri.parse(trimmedCustomUrl).lastPathSegment
                                                    ?.takeIf { it.contains('.') } ?: "custom-image.iso"
                                                onStartTurboDownload(guessedName, trimmedCustomUrl, guessedName, 0L, "", "")
                                                customUrl = ""
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Download,
                                            contentDescription = if (slotsFull) "Queue URL" else "Download URL",
                                            tint = if (canSubmitUrl) PocketColors.onAccent else PocketColors.textMuted,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                if (urlInvalid) {
                                    Text(
                                        "Enter a valid http:// or https:// image URL.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PocketColors.danger
                                    )
                                } else if (slotsFull) {
                                    Text(
                                        "All $maxConcurrent active slot(s) busy — new links queue next.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PocketColors.textMuted
                                    )
                                } else if (turboActive) {
                                    Text(
                                        "$runningCount / $maxConcurrent active — new links start immediately.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PocketColors.textMuted
                                    )
                                }
                            }
                            PocketHairlineDivider()
                            PocketToggleRow(
                                title = "Auto-mount when complete",
                                checked = autoMountAfterDownload,
                                onCheckedChange = {
                                    onAutoMountChanged(it)
                                    FastIsoDownloader.updateAutoMount(it)
                                },
                                padding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // 5. Idle Empty State
                if (turboState == null && queuedDownloads.isEmpty() && pendingResumables.isEmpty() && lastCompletion == null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(PocketTokens.CardRadius),
                        color = PocketColors.surfaceCard,
                        border = BorderStroke(0.75.dp, PocketColors.border)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(52.dp).clip(CircleShape).background(PocketColors.accentBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Download, null, tint = PocketColors.accentSoft, modifier = Modifier.size(24.dp))
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("Ready to transfer", style = MaterialTheme.typography.titleMedium, color = PocketColors.textPrimary)
                                Text(
                                    "Paste a direct ISO or IMG link above, or browse verified images in the Catalog.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PocketColors.textMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                            OutlinedButton(
                                onClick = onBrowseCatalog,
                                modifier = Modifier.height(42.dp),
                                shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                                border = BorderStroke(0.75.dp, PocketColors.accent.copy(alpha = 0.5f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = PocketColors.surfaceSubtle,
                                    contentColor = PocketColors.accentSoft
                                )
                            ) {
                                Text("Open Catalog", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // 6. Inline Collapsible History Card
                val dateFmt = remember { SimpleDateFormat("MMM d · HH:mm", Locale.US) }
                val chevronRot by animateFloatAsState(
                    targetValue = if (historyExpanded) 180f else 0f,
                    animationSpec = tween(200),
                    label = "historyChevron"
                )
                PocketGroupedCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bounceClick {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                historyExpanded = !historyExpanded
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = PocketColors.infoBlueBg,
                            border = BorderStroke(0.75.dp, PocketColors.infoBlue.copy(alpha = 0.3f))
                        ) {
                            Box(modifier = Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.History, null, tint = PocketColors.infoBlue, modifier = Modifier.size(18.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("History", style = MaterialTheme.typography.titleSmall, color = PocketColors.textPrimary)
                            Text(
                                if (historyEntries.isEmpty()) "No completed transfers yet"
                                else "Recent completed downloads",
                                style = MaterialTheme.typography.bodySmall,
                                color = PocketColors.textMuted
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (historyEntries.isNotEmpty()) PocketColors.infoBlueBg else PocketColors.surfaceInput,
                            border = BorderStroke(0.75.dp, if (historyEntries.isNotEmpty()) PocketColors.infoBlue.copy(alpha = 0.35f) else PocketColors.border)
                        ) {
                            Text(
                                text = "${historyEntries.size}",
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
                                style = PocketColors.monoStyle,
                                fontWeight = FontWeight.SemiBold,
                                color = if (historyEntries.isNotEmpty()) PocketColors.infoBlue else PocketColors.textMuted
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = if (historyExpanded) "Collapse history" else "Expand history",
                            tint = PocketColors.textMuted,
                            modifier = Modifier.size(20.dp).rotate(chevronRot)
                        )
                    }

                    AnimatedVisibility(
                        visible = historyExpanded,
                        enter = fadeIn(tween(180)) + expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
                        exit = fadeOut(tween(140)) + shrinkVertically()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            PocketHairlineDivider()
                            if (historyEntries.isEmpty()) {
                                Text(
                                    "Completed ISO downloads and their verified SHA-256 hashes will appear here automatically.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PocketColors.textSecondary,
                                    modifier = Modifier.padding(14.dp)
                                )
                            } else {
                                val visibleEntries = if (showAllHistory || historyEntries.size <= 20) historyEntries else historyEntries.take(20)
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (visibleEntries.size < historyEntries.size) "Latest ${visibleEntries.size} of ${historyEntries.size}" else "Recent transfers",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PocketColors.textMuted
                                        )
                                        TextButton(
                                            onClick = { showConfirmClearHistory = true },
                                            enabled = verifyingHistoryId == null,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("Clear all", style = MaterialTheme.typography.labelSmall, color = PocketColors.danger)
                                        }
                                    }

                                    visibleEntries.forEach { item ->
                                        val st = item.checksumStatus
                                        val isVerifyingItem = verifyingHistoryId == item.id
                                        Surface(
                                            shape = RoundedCornerShape(11.dp),
                                            color = PocketColors.surfaceInput,
                                            border = BorderStroke(
                                                0.75.dp,
                                                when (st) {
                                                    ChecksumVerifyStatus.VERIFIED_MATCH -> PocketColors.success.copy(alpha = 0.55f)
                                                    ChecksumVerifyStatus.MISMATCH -> PocketColors.danger.copy(alpha = 0.6f)
                                                    else -> PocketColors.border
                                                }
                                            )
                                        ) {
                                            Column(
                                                modifier = Modifier.fillMaxWidth().padding(11.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    PocketOsIcon(
                                                        osType = IsoInspector.quickGuessByName(item.fileName),
                                                        fileName = item.fileName,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                                        Text(item.title, style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        Text(
                                                            "${UsbGadgetEngine.formatBytes(item.sizeBytes)} · ${item.host.ifBlank { "Direct" }} · ${dateFmt.format(Date(item.timestampMs))}",
                                                            style = PocketColors.monoStyle,
                                                            color = PocketColors.textSecondary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    when (st) {
                                                        ChecksumVerifyStatus.VERIFIED_MATCH -> PocketStatusBadge("Verified", PocketColors.success, PocketColors.successBg)
                                                        ChecksumVerifyStatus.MISMATCH -> PocketStatusBadge("Mismatch", PocketColors.danger, PocketColors.dangerBg)
                                                        ChecksumVerifyStatus.COMPUTED_ONLY -> PocketStatusBadge("Local hash", PocketColors.textSecondary, PocketColors.surfaceInput)
                                                        ChecksumVerifyStatus.NONE -> Unit
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            scope.launch {
                                                                historyEntries = withContext(Dispatchers.IO) {
                                                                    DownloadHistoryStore.remove(context, item.id)
                                                                }
                                                            }
                                                        },
                                                        enabled = verifyingHistoryId == null,
                                                        modifier = Modifier.size(44.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.DeleteOutline, "Remove entry", tint = PocketColors.textMuted, modifier = Modifier.size(17.dp))
                                                    }
                                                }
                                                if (item.computedSha256.isNotBlank()) {
                                                    Text(
                                                        "SHA-256: ${item.computedSha256.take(20)}…${item.computedSha256.takeLast(8)}",
                                                        style = PocketColors.monoStyle,
                                                        color = PocketColors.textMuted
                                                    )
                                                }
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Surface(
                                                        modifier = Modifier.weight(1f).bounceClick(enabled = verifyingHistoryId == null && !item.isMultiBootInjected) {
                                                            scope.launch {
                                                                verifyingHistoryId = item.id
                                                                val liveHash = try {
                                                                    UsbGadgetEngine.computeSha256(item.savedPath)
                                                                } finally {
                                                                    verifyingHistoryId = null
                                                                }
                                                                if (liveHash == null) {
                                                                    onMessage("File no longer exists at ${item.savedPath.substringAfterLast('/')}.", true)
                                                                } else {
                                                                    val nextSt: ChecksumVerifyStatus
                                                                    val msg: String
                                                                    val isErr: Boolean
                                                                    when {
                                                                        item.expectedSha256.isNotBlank() && liveHash.equals(item.expectedSha256, true) -> {
                                                                            nextSt = ChecksumVerifyStatus.VERIFIED_MATCH
                                                                            msg = "SHA-256 matches official hash for ${item.fileName}."
                                                                            isErr = false
                                                                        }
                                                                        item.expectedSha256.isNotBlank() -> {
                                                                            nextSt = ChecksumVerifyStatus.MISMATCH
                                                                            msg = "SHA-256 mismatch on ${item.fileName}!"
                                                                            isErr = true
                                                                        }
                                                                        item.computedSha256.isNotBlank() && !liveHash.equals(item.computedSha256, true) -> {
                                                                            nextSt = ChecksumVerifyStatus.MISMATCH
                                                                            msg = "File changed or corrupted since download on ${item.fileName}!"
                                                                            isErr = true
                                                                        }
                                                                        item.computedSha256.isNotBlank() -> {
                                                                            nextSt = ChecksumVerifyStatus.COMPUTED_ONLY
                                                                            msg = "Matches previous local SHA-256 (no official hash) for ${item.fileName}."
                                                                            isErr = false
                                                                        }
                                                                        else -> {
                                                                            nextSt = ChecksumVerifyStatus.COMPUTED_ONLY
                                                                            msg = "Computed local SHA-256 for ${item.fileName}."
                                                                            isErr = false
                                                                        }
                                                                    }
                                                                    historyEntries = withContext(Dispatchers.IO) {
                                                                        DownloadHistoryStore.updateVerification(context, item.id, liveHash, nextSt)
                                                                    }
                                                                    onMessage(msg, isErr)
                                                                }
                                                            }
                                                        },
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = PocketColors.surfaceCard,
                                                        border = BorderStroke(0.75.dp, PocketColors.border)
                                                    ) {
                                                        Row(modifier = Modifier.padding(vertical = 7.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                                            if (isVerifyingItem) {
                                                                CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = PocketColors.accent)
                                                            } else {
                                                                Icon(Icons.Rounded.Fingerprint, null, tint = PocketColors.accentSoft, modifier = Modifier.size(14.dp))
                                                            }
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text(
                                                                when {
                                                                    item.isMultiBootInjected -> "In Multi-Boot"
                                                                    isVerifyingItem -> "Checking…"
                                                                    else -> "Re-verify"
                                                                },
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = if (item.isMultiBootInjected) PocketColors.textMuted else PocketColors.textPrimary,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }
                                                    if (item.computedSha256.isNotBlank()) {
                                                        Surface(
                                                            modifier = Modifier.bounceClick {
                                                                val cm = context.getSystemService(ClipboardManager::class.java)
                                                                cm?.setPrimaryClip(ClipData.newPlainText("SHA-256", item.computedSha256))
                                                                onMessage("SHA-256 copied.", false)
                                                            },
                                                            shape = RoundedCornerShape(8.dp),
                                                            color = PocketColors.surfaceCard,
                                                            border = BorderStroke(0.75.dp, PocketColors.border)
                                                        ) {
                                                            Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
                                                                Icon(Icons.Rounded.ContentCopy, "Copy SHA-256", tint = PocketColors.accentSoft, modifier = Modifier.size(15.dp))
                                                            }
                                                        }
                                                    }
                                                    if (ShellSafety.isValidHttpUrl(item.url)) {
                                                        Surface(
                                                            modifier = Modifier.weight(1f).bounceClick(enabled = verifyingHistoryId == null) {
                                                                onStartTurboDownload(item.title, item.url, item.fileName, item.sizeBytes, item.expectedSha256, item.refreshSourceKey)
                                                            },
                                                            shape = RoundedCornerShape(8.dp),
                                                            color = PocketColors.accentBg,
                                                            border = BorderStroke(0.75.dp, PocketColors.accent.copy(alpha = 0.55f))
                                                        ) {
                                                            Row(modifier = Modifier.padding(vertical = 7.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                                                Icon(Icons.Rounded.Download, null, tint = PocketColors.accentSoft, modifier = Modifier.size(14.dp))
                                                                Spacer(modifier = Modifier.width(4.dp))
                                                                Text(if (slotsFull) "Queue" else "Re-download", style = MaterialTheme.typography.labelSmall, color = PocketColors.accentSoft, maxLines = 1)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (historyEntries.size > 20) {
                                        TextButton(
                                            onClick = { showAllHistory = !showAllHistory },
                                            modifier = Modifier.align(Alignment.CenterHorizontally)
                                        ) {
                                            Text(
                                                if (showAllHistory) "Show fewer" else "Show all ${historyEntries.size} entries",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PocketColors.accentSoft
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    if (showSpeedSettingsDialog) {
        TransferSettingsBottomSheet(
            settings = settings,
            onUpdateSettings = onUpdateSettings,
            onDismiss = { showSpeedSettingsDialog = false }
        )
    }

    val inspectedDl = selectedInspectorId?.let { id -> activeDownloads.firstOrNull { it.id == id } }
    if (inspectedDl != null) {
        DownloadInspectorBottomSheet(
            dl = inspectedDl,
            onDismiss = { selectedInspectorId = null },
            onPauseResume = { if (inspectedDl.isPaused) FastIsoDownloader.resume(inspectedDl.id) else FastIsoDownloader.pause(inspectedDl.id) },
            onRefreshLink = {
                FastIsoDownloader.refreshLinkNow(inspectedDl.id) { ok, msg ->
                    scope.launch { onMessage(msg, !ok) }
                }
            },
            onCopyUrl = {
                val cm = context.getSystemService(ClipboardManager::class.java)
                cm?.setPrimaryClip(ClipData.newPlainText("Download URL", inspectedDl.url))
                onMessage("Copied download URL.", false)
            },
            onCancel = {
                val targetId = inspectedDl.id
                selectedInspectorId = null
                FastIsoDownloader.cancel(targetId, deleteTemp = true)
                onMessage("Download cancelled.", false)
            }
        )
    }

    if (showAddFolderDialog) {
        var newPath by remember { mutableStateOf("/sdcard/ISOs") }
        val candidateResolved = UsbGadgetEngine.resolveDirectPath(newPath.trim())
        val candidateValid = newPath.trim().isNotEmpty() && ShellSafety.isCleanAbsolutePath(candidateResolved)
        PocketModalBottomSheet(
            onDismissRequest = { showAddFolderDialog = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = PocketColors.surfaceCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PocketSheetHeader(
                    icon = Icons.Rounded.CreateNewFolder,
                    tint = PocketColors.accentSoft,
                    iconBg = PocketColors.accentBg,
                    title = "Add Download Folder",
                    subtitle = "Creates the folder if needed and sets it as your active destination"
                )
                OutlinedTextField(
                    value = newPath,
                    onValueChange = { newPath = it },
                    label = { Text("Folder path") },
                    placeholder = { Text("/sdcard/ISOs") },
                    isError = newPath.trim().isNotEmpty() && !candidateValid,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                    colors = pocketTextFieldColors()
                )
                if (newPath.trim().isNotEmpty() && !candidateValid) {
                    Text(
                        "Enter a clean absolute path (no '..', spaces/control chars, or shell symbols).",
                        style = MaterialTheme.typography.labelSmall,
                        color = PocketColors.danger
                    )
                }
                Button(
                    onClick = {
                        val snapshot = settings
                        val resolved = candidateResolved
                        if (candidateValid) {
                            scope.launch {
                                val created = UsbGadgetEngine.ensureDirectoryExists(resolved, context)
                                if (created) {
                                    val updatedDirs = (listOf(resolved) + snapshot.scanDirs.filter { it != resolved }).distinct()
                                    onUpdateSettings(snapshot.copy(defaultDir = resolved, scanDirs = updatedDirs, downloadTargetMultiBootPath = ""))
                                    onMessage("Added and selected ${UsbGadgetEngine.friendlyFolderName(resolved)}.", false)
                                } else {
                                    onMessage("Could not create or access $resolved.", true)
                                }
                            }
                            showAddFolderDialog = false
                        }
                    },
                    enabled = candidateValid,
                    modifier = Modifier.fillMaxWidth().height(PocketTokens.PrimaryButtonHeight),
                    shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) {
                    Text("Add & Select", fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    pendingCancelId?.let { cancelId ->
        val cancelTitle = activeDownloads.firstOrNull { it.id == cancelId }?.fileName ?: "this download"
        PocketConfirmDialog(
            title = "Cancel Download?",
            message = "Cancel $cancelTitle and permanently delete its temporary .part data?",
            confirmLabel = "Cancel & Delete",
            onDismiss = { pendingCancelId = null },
            onConfirm = {
                FastIsoDownloader.cancel(cancelId, deleteTemp = true)
                pendingCancelId = null
                scope.launch {
                    val list = withContext(Dispatchers.IO) {
                        FastIsoDownloader.scanPendingResumableDownloads(context)
                    }
                    pendingResumables = list
                    onResumablesCountChanged(list.size)
                    onMessage("Download cancelled.", false)
                }
            }
        )
    }

    if (showConfirmCancelAll) {
        PocketConfirmDialog(
            title = "Cancel All Active Downloads?",
            message = "Cancel all ${activeDownloads.size} active download(s) and delete their temporary .part data? Queued items stay in the list.",
            confirmLabel = "Cancel All",
            onDismiss = { showConfirmCancelAll = false },
            onConfirm = {
                FastIsoDownloader.cancelAll(deleteTemp = true)
                showConfirmCancelAll = false
                scope.launch {
                    val list = withContext(Dispatchers.IO) {
                        FastIsoDownloader.scanPendingResumableDownloads(context)
                    }
                    pendingResumables = list
                    onResumablesCountChanged(list.size)
                    onMessage("Cancelled all active downloads.", false)
                }
            }
        )
    }

    if (showConfirmClearQueue) {
        PocketConfirmDialog(
            title = "Clear Download Queue?",
            message = "Remove all ${queuedDownloads.size} queued item(s)? The active download won't be affected.",
            confirmLabel = "Clear Queue",
            onDismiss = { showConfirmClearQueue = false },
            onConfirm = { FastIsoDownloader.clearQueue() }
        )
    }

    pendingDiscardResumable?.let { item ->
        PocketConfirmDialog(
            title = "Discard Paused Download?",
            message = "Permanently delete ${UsbGadgetEngine.formatBytes(item.downloadedBytes)} downloaded for ${item.fileName}?",
            confirmLabel = "Discard",
            onDismiss = { pendingDiscardResumable = null },
            onConfirm = {
                scope.launch {
                    val list = withContext(Dispatchers.IO) {
                        FastIsoDownloader.discardPendingDownload(context, item)
                        FastIsoDownloader.scanPendingResumableDownloads(context)
                    }
                    pendingResumables = list
                    onResumablesCountChanged(list.size)
                    onMessage("Discarded partial download for ${item.fileName}.", false)
                }
            }
        )
    }

    if (showConfirmClearHistory) {
        PocketConfirmDialog(
            title = "Clear Download History?",
            message = "Remove all ${historyEntries.size} history entries? Downloaded files stay on your phone.",
            confirmLabel = "Clear History",
            onDismiss = { showConfirmClearHistory = false },
            onConfirm = {
                scope.launch {
                    withContext(Dispatchers.IO) { DownloadHistoryStore.clear(context) }
                    historyEntries = emptyList()
                    onMessage("Cleared download history.", false)
                }
            }
        )
    }
}


@Composable
private fun SolidDownloadProgressBar(
    progress: Float,
    heightDp: Int = 8
) {
    val safeProg = progress.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(PocketColors.surfaceSubtle)
    ) {
        if (safeProg > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(safeProg)
                    .clip(RoundedCornerShape(999.dp))
                    .background(PocketColors.accent)
            )
        }
    }
}

@Composable
private fun CompactChunkGrid(
    chunks: List<DownloadChunkInfo>
) {
    val columns = 4
    val rows = chunks.chunked(columns)
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        rows.forEach { rowChunks ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                rowChunks.forEach { ch ->
                    key(ch.index) {
                    val fillFrac by animateFloatAsState(
                        targetValue = ch.progress.coerceIn(0f, 1f),
                        animationSpec = tween(280),
                        label = "chunkBox_${ch.index}"
                    )
                    val accentCol = when (ch.status) {
                        "Done" -> PocketColors.success
                        "Retrying" -> PocketColors.warning
                        "Paused", "Waiting" -> PocketColors.textMuted
                        else -> PocketColors.accent
                    }
                    val pct = (ch.progress * 100f).toInt().coerceIn(0, 100)
                    val speedShort = when {
                        ch.status == "Done" -> "Done"
                        ch.status == "Paused" -> "Paused"
                        ch.status == "Waiting" -> "Waiting"
                        ch.status == "Retrying" -> "Retry"
                        ch.speedBytesPerSec >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB/s", ch.speedBytesPerSec / (1024.0 * 1024.0))
                        ch.speedBytesPerSec >= 1024L -> "${ch.speedBytesPerSec / 1024L} KB/s"
                        else -> "…"
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp),
                        shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                        color = PocketColors.surfaceInput,
                        border = BorderStroke(
                            0.75.dp,
                            when (ch.status) {
                                "Done" -> PocketColors.success.copy(alpha = 0.7f)
                                "Retrying" -> PocketColors.warning.copy(alpha = 0.55f)
                                else -> PocketColors.border
                            }
                        )
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (fillFrac > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(fillFrac)
                                        .background(accentCol.copy(alpha = if (ch.status == "Done") 0.24f else 0.28f))
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                                verticalArrangement = Arrangement.SpaceBetween,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "#${ch.index + 1}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PocketColors.textSecondary,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "$pct%",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (ch.status == "Done") PocketColors.success else PocketColors.textPrimary,
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = speedShort,
                                    style = PocketColors.monoStyle,
                                    color = if (ch.status == "Done") PocketColors.success else PocketColors.accentSoft,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    }
                }
                repeat(columns - rowChunks.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SpeedSparklineChart(
    samples: List<Long>,
    modifier: Modifier = Modifier
) {
    val lineColor = PocketColors.accent
    val gridColor = PocketColors.border
    val fillColor = PocketColors.accent.copy(alpha = 0.16f)
    val linePath = remember { Path() }
    val fillPath = remember { Path() }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        drawLine(
            color = gridColor,
            start = Offset(0f, h * 0.5f),
            end = Offset(w, h * 0.5f),
            strokeWidth = 1f
        )
        if (samples.size < 2) return@Canvas
        val maxVal = ((samples.maxOrNull()?.coerceAtLeast(1024L)?.toFloat() ?: 1024f) * 1.22f)
        val stepX = w / (samples.size - 1).coerceAtLeast(1)
        linePath.reset()
        fillPath.reset()
        samples.forEachIndexed { idx, v ->
            val x = idx * stepX
            val y = h - ((v.toFloat() / maxVal).coerceIn(0f, 1f) * (h * 0.86f)) - (h * 0.06f)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()
        drawPath(path = fillPath, color = fillColor)
        drawPath(path = linePath, color = lineColor, style = Stroke(width = 2.5f, cap = StrokeCap.Round))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadInspectorBottomSheet(
    dl: TurboDownloadState,
    onDismiss: () -> Unit,
    onPauseResume: () -> Unit,
    onRefreshLink: () -> Unit,
    onCopyUrl: () -> Unit,
    onCancel: () -> Unit
) {
    val remainingBytes = (dl.totalBytes - dl.downloadedBytes).coerceAtLeast(0L)
    val elapsedText = remember(dl.elapsedSeconds) {
        val m = dl.elapsedSeconds / 60L
        val s = dl.elapsedSeconds % 60L
        if (m > 0L) "${m}m ${s}s" else "${s}s"
    }
    val animatedInspectorProgress by animateFloatAsState(
        targetValue = dl.progress.coerceIn(0f, 1f),
        animationSpec = tween(300),
        label = "inspectorProgress"
    )
    PocketModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = PocketColors.surfaceCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = PocketColors.surfaceInput,
                    border = BorderStroke(0.75.dp, PocketColors.border)
                ) {
                    Box(modifier = Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                        PocketOsIcon(
                            osType = IsoInspector.quickGuessByName(dl.fileName),
                            fileName = dl.fileName,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = dl.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 17.sp,
                        color = PocketColors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = dl.fileName,
                        style = PocketColors.monoStyle,
                        color = PocketColors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (dl.totalBytes > 0L) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (dl.isPaused) "Paused" else "Downloading",
                            style = MaterialTheme.typography.labelMedium,
                            color = PocketColors.textSecondary
                        )
                        Text(
                            text = "${(dl.progress * 100).toInt()}% · ${dl.chunks.count { it.status == "Done" }}/${dl.chunks.size.coerceAtLeast(1)} chunks",
                            style = PocketColors.monoStyle,
                            color = PocketColors.textMuted
                        )
                    }
                    SolidDownloadProgressBar(progress = animatedInspectorProgress, heightDp = 8)
                }
            }

            if (dl.speedHistory.size >= 2) {
                Surface(
                    shape = RoundedCornerShape(PocketTokens.CardRadius),
                    color = PocketColors.surfaceInput,
                    border = BorderStroke(0.75.dp, PocketColors.border)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Text(
                                text = FastIsoDownloader.formatSpeed(dl.speedBytesPerSec),
                                color = PocketColors.accentSoft,
                                style = PocketColors.monoLargeStyle
                            )
                            Text(
                                text = "Peak ${FastIsoDownloader.formatSpeed(dl.peakSpeedBytesPerSec)}",
                                style = PocketColors.monoStyle,
                                color = PocketColors.textMuted
                            )
                        }
                        SpeedSparklineChart(
                            samples = dl.speedHistory,
                            modifier = Modifier.fillMaxWidth().height(64.dp)
                        )
                    }
                }
            }

            PocketGroupedCard {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        InspectorMetricCell(
                            "Downloaded",
                            if (dl.totalBytes > 0L) "${UsbGadgetEngine.formatBytes(dl.downloadedBytes)} / ${UsbGadgetEngine.formatBytes(dl.totalBytes)}" else UsbGadgetEngine.formatBytes(dl.downloadedBytes),
                            Modifier.weight(1f)
                        )
                        InspectorMetricCell(
                            "Remaining",
                            if (dl.totalBytes > 0L) UsbGadgetEngine.formatBytes(remainingBytes) else "Unknown",
                            Modifier.weight(1f)
                        )
                    }
                    PocketHairlineDivider()
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        InspectorMetricCell("Avg speed", FastIsoDownloader.formatSpeed(dl.avgSpeedBytesPerSec), Modifier.weight(1f))
                        InspectorMetricCell("Elapsed · ETA", "$elapsedText · ${FastIsoDownloader.formatEta(dl.etaSeconds)}", Modifier.weight(1f))
                    }
                    PocketHairlineDivider()
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        InspectorMetricCell("Connections", "${dl.activeThreads} active · ${if (dl.supportsRange) "Resumable" else "Single stream"}", Modifier.weight(1f))
                        InspectorMetricCell("Server", dl.finalHost.ifBlank { "Direct HTTPS" }, Modifier.weight(1f))
                    }
                    PocketHairlineDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Source URL",
                            style = MaterialTheme.typography.labelSmall,
                            color = PocketColors.textMuted
                        )
                        Surface(
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .bounceClick(onClick = onCopyUrl),
                            shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                            color = PocketColors.surfaceSubtle,
                            border = BorderStroke(0.75.dp, PocketColors.border)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, null, tint = PocketColors.textSecondary, modifier = Modifier.size(14.dp))
                                Text("Copy URL", style = MaterialTheme.typography.labelSmall, color = PocketColors.textPrimary)
                            }
                        }
                    }
                }
            }

            if (dl.chunks.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PocketSectionHeader("Active Chunks", trailing = "Parallel chunks")
                    CompactChunkGrid(chunks = dl.chunks)
                }
            }

            PocketGroupedCard {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (dl.targetMultiBootPath.isNotBlank()) Icons.Rounded.Layers else Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = PocketColors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("Destination", style = MaterialTheme.typography.labelSmall, color = PocketColors.textMuted)
                            Text(
                                if (dl.targetMultiBootPath.isNotBlank()) "Multi-Boot: ${dl.targetMultiBootPath.substringAfterLast('/')}" else UsbGadgetEngine.friendlyFolderName(dl.targetDir),
                                style = PocketColors.monoStyle,
                                color = PocketColors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (dl.expectedSha256.length == 64) {
                        PocketHairlineDivider()
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("SHA-256 auto-verify", style = MaterialTheme.typography.labelSmall, color = PocketColors.textMuted)
                            Text(
                                "${dl.expectedSha256.take(20)}…${dl.expectedSha256.takeLast(8)}",
                                style = PocketColors.monoStyle,
                                color = PocketColors.success
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
        PocketHairlineDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (dl.supportsRange && !dl.isVerifying && !dl.isInjectingMultiBoot) {
                Button(
                    onClick = onPauseResume,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) {
                    Icon(if (dl.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (dl.isPaused) "Resume" else "Pause", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
            if (dl.refreshSourceKey.isNotBlank()) {
                OutlinedButton(
                    onClick = onRefreshLink,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    border = BorderStroke(0.75.dp, PocketColors.infoBlue.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = PocketColors.infoBlueBg,
                        contentColor = PocketColors.infoBlue
                    )
                ) {
                    Icon(Icons.Rounded.Refresh, null, tint = PocketColors.infoBlue, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Refresh", fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f).height(46.dp),
                shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                contentPadding = PaddingValues(horizontal = 6.dp),
                border = BorderStroke(0.75.dp, PocketColors.danger.copy(alpha = 0.4f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = PocketColors.dangerBg,
                    contentColor = PocketColors.danger
                )
            ) {
                Icon(Icons.Rounded.Close, null, tint = PocketColors.danger, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Cancel", fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
        }
    }
}

