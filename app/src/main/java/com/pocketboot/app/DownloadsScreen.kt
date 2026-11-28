package com.pocketboot.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dedicated full-screen Transfer Manager: Active Turbo Download telemetry, Direct URL downloader,
 * destination & speed settings, resumable `.part` downloads, and completed SHA-256 actions.
 */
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
    val scope = rememberCoroutineScope()
    val defaultDir = settings.defaultDir
    val turboState by FastIsoDownloader.state.collectAsState()
    val lastCompletion by FastIsoDownloader.lastCompletion.collectAsState()

    BackHandler { onClose() }

    val activeMultiBootTarget = remember(settings.downloadTargetMultiBootPath, multiBootDrives) {
        val target = settings.downloadTargetMultiBootPath
        if (target.isBlank()) null else multiBootDrives.firstOrNull {
            UsbGadgetEngine.resolveDirectPath(it.path) == UsbGadgetEngine.resolveDirectPath(target)
        }
    }

    var pendingResumables by remember { mutableStateOf<List<PendingResumableDownload>>(emptyList()) }
    val turboActive = turboState != null
    LaunchedEffect(turboActive, settings.defaultDir) {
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
    var freeBytes by remember(defaultDir) { mutableStateOf(0L) }
    var dirFreeMap by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }

    var hasNotifPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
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
            // ===== TOP BAR =====
            Surface(
                color = PocketColors.surfaceCard,
                border = BorderStroke(0.5.dp, PocketColors.border)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = PocketColors.textPrimary)
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(PocketColors.accentBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Download, null, tint = PocketColors.accentSoft, modifier = Modifier.size(19.dp))
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("Downloads", style = MaterialTheme.typography.titleMedium, color = PocketColors.textPrimary)
                        val sub = when {
                            turboState != null -> turboState?.statusText.orEmpty().ifBlank { "Active transfer" }
                            pendingResumables.isNotEmpty() -> "${pendingResumables.size} paused · Resumable"
                            lastCompletion != null -> "Last download ready"
                            else -> "Turbo ${settings.downloadConnections}x · Direct URL & Transfers"
                        }
                        Text(sub, style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Surface(
                        modifier = Modifier.padding(end = 6.dp).bounceClick { showSpeedSettingsDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        color = PocketColors.warningBg,
                        border = BorderStroke(0.75.dp, PocketColors.warning.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(Icons.Rounded.Bolt, "Turbo Speed", tint = PocketColors.warning, modifier = Modifier.size(15.dp))
                            Text("${settings.downloadConnections}x", style = PocketColors.monoStyle, color = PocketColors.warning)
                        }
                    }
                }
            }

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
                            TextButton(onClick = {
                                notifPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            }) {
                                Text("Grant", color = PocketColors.infoBlue, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // 1. Active Turbo Download Card
                AnimatedVisibility(
                    visible = turboState != null,
                    enter = fadeIn(tween(220)) + expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
                    exit = fadeOut(tween(180)) + shrinkVertically()
                ) {
                    turboState?.let { dl ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = PocketColors.surfaceCard,
                            border = BorderStroke(1.5.dp, PocketColors.accent)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(dl.title, style = MaterialTheme.typography.titleMedium, color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                            Surface(shape = RoundedCornerShape(6.dp), color = PocketColors.warningBg) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = PocketColors.warning, modifier = Modifier.size(12.dp))
                                                    Text("${dl.activeThreads}x", style = MaterialTheme.typography.labelSmall, color = PocketColors.warning)
                                                }
                                            }
                                        }
                                        Text(
                                            text = if (dl.targetMultiBootPath.isNotBlank()) "${dl.fileName} → ${dl.targetMultiBootPath.substringAfterLast('/')}" else dl.fileName,
                                            style = PocketColors.monoStyle,
                                            color = PocketColors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (dl.supportsRange && !dl.isVerifying && !dl.isInjectingMultiBoot) {
                                            IconButton(
                                                onClick = { if (dl.isPaused) FastIsoDownloader.resume() else FastIsoDownloader.pause() },
                                                modifier = Modifier.size(44.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (dl.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                                    contentDescription = if (dl.isPaused) "Resume" else "Pause",
                                                    tint = PocketColors.accentSoft,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                FastIsoDownloader.cancel(deleteTemp = true)
                                                scope.launch {
                                                    val list = withContext(Dispatchers.IO) {
                                                        FastIsoDownloader.scanPendingResumableDownloads(context)
                                                    }
                                                    pendingResumables = list
                                                    onResumablesCountChanged(list.size)
                                                    onMessage("Download cancelled.", false)
                                                }
                                            },
                                            modifier = Modifier.size(44.dp)
                                        ) {
                                            Icon(Icons.Rounded.Close, "Cancel", tint = PocketColors.danger, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }

                                if (dl.isVerifying || dl.isInjectingMultiBoot) {
                                    LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                                        color = if (dl.isVerifying) PocketColors.success else PocketColors.violet,
                                        trackColor = PocketColors.surfaceSubtle
                                    )
                                    Text(dl.statusText, style = PocketColors.monoStyle, color = if (dl.isVerifying) PocketColors.success else PocketColors.violet)
                                } else if (dl.totalBytes > 0L) {
                                    LinearProgressIndicator(
                                        progress = { dl.progress },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                                        color = PocketColors.accent,
                                        trackColor = PocketColors.surfaceSubtle
                                    )
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            text = "${(dl.progress * 100).toInt()}% · ${UsbGadgetEngine.formatBytes(dl.downloadedBytes)} / ${UsbGadgetEngine.formatBytes(dl.totalBytes)}",
                                            style = PocketColors.monoStyle,
                                            color = PocketColors.accentSoft
                                        )
                                        Text(
                                            text = if (dl.isPaused) "Paused · Resumable" else "${FastIsoDownloader.formatSpeed(dl.speedBytesPerSec)} · ${FastIsoDownloader.formatEta(dl.etaSeconds)}",
                                            style = PocketColors.monoStyle,
                                            color = PocketColors.success
                                        )
                                    }
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                                        color = PocketColors.accent,
                                        trackColor = PocketColors.surfaceSubtle
                                    )
                                    Text("${UsbGadgetEngine.formatBytes(dl.downloadedBytes)} · ${FastIsoDownloader.formatSpeed(dl.speedBytesPerSec)}", style = PocketColors.monoStyle, color = PocketColors.accentSoft)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Auto-mount when finished", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                                    PocketSwitch(
                                        checked = autoMountAfterDownload,
                                        onCheckedChange = {
                                            onAutoMountChanged(it)
                                            FastIsoDownloader.updateAutoMount(it)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Recent Completed Download Card
                AnimatedVisibility(
                    visible = lastCompletion != null && turboState == null,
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
                                                Toast.makeText(context, "SHA-256 copied.", Toast.LENGTH_SHORT).show()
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
                                if (!isMismatch && done.injectedMultiBootPath == null) {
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

                // 3. Resumable Unfinished Downloads
                AnimatedVisibility(
                    visible = pendingResumables.isNotEmpty() && turboState == null,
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
                                        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(PocketColors.warningBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.History, null, tint = PocketColors.warning, modifier = Modifier.size(19.dp))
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
                                        onClick = {
                                            scope.launch {
                                                val list = withContext(Dispatchers.IO) {
                                                    FastIsoDownloader.discardPendingDownload(item)
                                                    FastIsoDownloader.scanPendingResumableDownloads(context)
                                                }
                                                pendingResumables = list
                                                onResumablesCountChanged(list.size)
                                            }
                                        },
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

                // 4. Direct URL & Destination Card
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PocketSectionHeader("Direct URL & Destination")
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = PocketColors.surfaceCard,
                        border = BorderStroke(0.75.dp, PocketColors.border)
                    ) {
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
                                    placeholder = { Text("Paste .iso or .img URL...", fontSize = 13.sp, color = PocketColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    leadingIcon = { Icon(Icons.Rounded.Link, null, tint = PocketColors.accentSoft, modifier = Modifier.size(18.dp)) },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = {
                                                val cm = context.getSystemService(ClipboardManager::class.java)
                                                val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                                if (clipText.isNotBlank()) customUrl = clipText.trim() else onMessage("Clipboard is empty.", false)
                                            }
                                        ) {
                                            Icon(Icons.Rounded.ContentPaste, "Paste URL", tint = PocketColors.accentSoft, modifier = Modifier.size(17.dp))
                                        }
                                    },
                                    isError = urlInvalid,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                    keyboardActions = KeyboardActions(
                                        onGo = {
                                            if (!turboActive && ShellSafety.isValidHttpUrl(trimmedCustomUrl)) {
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
                                val canSubmitUrl = trimmedCustomUrl.isNotEmpty() && !urlInvalid && !turboActive
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(12.dp))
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
                                        contentDescription = "Download URL",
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
                            }

                            Box(modifier = Modifier.fillMaxWidth()) {
                                val isDirectMb = activeMultiBootTarget != null
                                Surface(
                                    modifier = Modifier.fillMaxWidth().bounceClick { folderMenuExpanded = true },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isDirectMb) PocketColors.violetBg else PocketColors.surfaceInput,
                                    border = BorderStroke(
                                        0.75.dp,
                                        when {
                                            folderMenuExpanded -> PocketColors.accent
                                            isDirectMb -> PocketColors.violet.copy(alpha = 0.7f)
                                            else -> PocketColors.border
                                        }
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isDirectMb) Icons.Rounded.Layers else Icons.Rounded.Storage,
                                            contentDescription = null,
                                            tint = if (isDirectMb) PocketColors.violet else PocketColors.accentSoft,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = activeMultiBootTarget?.let { "Directly into ${it.name}" }
                                                ?: "Save to: ${UsbGadgetEngine.friendlyFolderName(defaultDir)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = PocketColors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (!isDirectMb && freeBytes > 0L) {
                                            Text(
                                                text = "${UsbGadgetEngine.formatBytes(freeBytes)} free",
                                                style = PocketColors.monoStyle,
                                                color = PocketColors.success,
                                                maxLines = 1
                                            )
                                        }
                                        Icon(Icons.Rounded.ExpandMore, "Select destination", tint = PocketColors.textSecondary, modifier = Modifier.size(17.dp))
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
                                        text = { Text("Add New Folder...", style = MaterialTheme.typography.labelLarge, color = PocketColors.accentSoft) },
                                        leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null, tint = PocketColors.accentSoft, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            folderMenuExpanded = false
                                            showAddFolderDialog = true
                                        }
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Auto-mount downloaded ISO/IMG", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                                PocketSwitch(
                                    checked = autoMountAfterDownload,
                                    onCheckedChange = {
                                        onAutoMountChanged(it)
                                        FastIsoDownloader.updateAutoMount(it)
                                    }
                                )
                            }
                        }
                    }
                }

                // 5. Idle Empty State
                if (turboState == null && pendingResumables.isEmpty() && lastCompletion == null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = PocketColors.surfaceCard,
                        border = BorderStroke(0.75.dp, PocketColors.border)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(50.dp).clip(CircleShape).background(PocketColors.accentBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Download, null, tint = PocketColors.accentSoft, modifier = Modifier.size(24.dp))
                            }
                            Text("No Active Transfers", style = MaterialTheme.typography.titleMedium, color = PocketColors.textPrimary)
                            Text(
                                "Paste a direct ISO/IMG URL above or pick a Windows, Linux, or rescue image from the OS Catalog.",
                                style = MaterialTheme.typography.bodySmall,
                                color = PocketColors.textSecondary
                            )
                            OutlinedButton(
                                onClick = onBrowseCatalog,
                                shape = RoundedCornerShape(11.dp),
                                border = BorderStroke(0.75.dp, PocketColors.accent)
                            ) {
                                Text("Browse OS Catalog", color = PocketColors.accentSoft, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    if (showSpeedSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSpeedSettingsDialog = false },
            containerColor = PocketColors.surfaceCard,
            title = { Text("Turbo Downloader Settings", color = PocketColors.textPrimary) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Runs in a dedicated background Foreground Service with automatic pause/resume across restarts and single-stream fallback.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketColors.textSecondary
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Parallel Connections", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                            Text(if (settings.downloadConnections == 8) "8x (Recommended)" else "${settings.downloadConnections}x", style = PocketColors.monoStyle, color = PocketColors.accentSoft)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            listOf(4, 8, 12, 16).forEach { n ->
                                val isSel = settings.downloadConnections == n
                                Surface(
                                    modifier = Modifier.weight(1f).bounceClick { onUpdateSettings(settings.copy(downloadConnections = n)) },
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (isSel) PocketColors.accentBg else PocketColors.surfaceInput,
                                    border = BorderStroke(if (isSel) 1.5.dp else 0.5.dp, if (isSel) PocketColors.accent else PocketColors.border)
                                ) {
                                    Column(modifier = Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("${n}x", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = if (isSel) PocketColors.accentSoft else PocketColors.textPrimary)
                                        if (n == 8) Text("Rec", fontSize = 11.sp, color = PocketColors.success)
                                    }
                                }
                            }
                        }
                    }

                    PocketHairlineDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Verify SHA-256", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                            Text("Check integrity right after download finishes", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        PocketSwitch(
                            checked = settings.autoVerifySha256,
                            onCheckedChange = { onUpdateSettings(settings.copy(autoVerifySha256 = it)) },
                            activeColor = PocketColors.success
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedSettingsDialog = false }) {
                    Text("Done", color = PocketColors.accentSoft)
                }
            }
        )
    }

    if (showAddFolderDialog) {
        var newPath by remember { mutableStateOf("/sdcard/ISOs") }
        AlertDialog(
            onDismissRequest = { showAddFolderDialog = false },
            containerColor = PocketColors.surfaceCard,
            title = { Text("Add Download Folder", color = PocketColors.textPrimary) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter a storage path. PocketBoot will create it if needed and set it as your active save folder.", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                    OutlinedTextField(value = newPath, onValueChange = { newPath = it }, label = { Text("Folder path") }, placeholder = { Text("/sdcard/ISOs") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val resolved = UsbGadgetEngine.resolveDirectPath(newPath)
                        if (resolved.isNotBlank()) {
                            scope.launch {
                                UsbGadgetEngine.ensureDirectoryExists(resolved, context)
                                val updatedDirs = (listOf(resolved) + settings.scanDirs.filter { it != resolved }).distinct()
                                onUpdateSettings(settings.copy(defaultDir = resolved, scanDirs = updatedDirs, downloadTargetMultiBootPath = ""))
                                onMessage("Added and selected ${UsbGadgetEngine.friendlyFolderName(resolved)}.", false)
                            }
                            showAddFolderDialog = false
                        }
                    },
                    enabled = newPath.trim().isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) {
                    Text("Add & Select", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddFolderDialog = false }) { Text("Cancel", color = PocketColors.textSecondary) }
            }
        )
    }
}
