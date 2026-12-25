package com.pocketboot.app

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Eject
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.UsbOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive


private enum class SortBy(val label: String) {
    NAME("Name"),
    SIZE("Size"),
    FOLDER("Folder")
}

private enum class DriveFilter(val label: String) {
    ALL("All"),
    WINDOWS("Windows"),
    LINUX("Linux"),
    MULTIBOOT("Multi-Boot"),
    IMAGES("Images")
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreen(
    status: GadgetStatus,
    watchdogStatus: LinkWatchdogStatus,
    activeUsbBuild: UsbBuildState? = null,
    onCancelUsbBuild: () -> Unit = {},
    images: List<ImageFile>,
    isoTypes: Map<String, IsoOsType>,
    busy: Boolean,
    isRefreshing: Boolean = false,
    errorBanner: String?,
    onDismissError: () -> Unit,
    onDismissWatchdogBanner: () -> Unit,
    onViewLog: () -> Unit,
    onRetryRoot: () -> Unit,
    verifiedPaths: Set<String>,
    rememberedModes: Map<String, String>,
    lastMountedTimes: Map<String, Long> = emptyMap(),
    onQuickMount: (ImageFile, MountMode) -> Unit,
    onRequestMount: (ImageFile) -> Unit,
    onUnmountSlot: (Int?) -> Unit,
    onForceReconnect: () -> Unit,
    onOpenCreateBlank: () -> Unit,
    onOpenCreateVentoy: () -> Unit,
    onOpenBrowse: () -> Unit,
    onOpenOtgFlasher: () -> Unit = {},
    onOpenDecompress: (ImageFile) -> Unit = {},
    dualLunCombos: List<DualLunCombo> = emptyList(),
    onMountDualLunCombo: (DualLunCombo) -> Unit = {},
    onOpenDualLunCombos: () -> Unit = {},
    onToggleMountedReadOnly: (Int) -> Unit = {},
    onBatchHide: (Set<String>) -> Unit = {},
    onBatchDelete: (List<ImageFile>) -> Unit = {},
    onBatchCopyToMultiBoot: (List<ImageFile>, String) -> Unit = { _, _ -> },
    onOpenStorageHygiene: () -> Unit = {},
    onTapFileCard: (ImageFile) -> Unit,
    onOpenImageExplorer: (ImageFile) -> Unit = {},
    onOpenCatalog: () -> Unit = {},
    freeSpaceBytes: Long = 0L
) {
    val haptics = LocalHapticFeedback.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var sortBy by rememberSaveable { mutableStateOf(SortBy.NAME) }
    var activeFilter by rememberSaveable { mutableStateOf(DriveFilter.ALL) }
    var selectedPaths by rememberSaveable(
        stateSaver = listSaver<Set<String>, String>(
            save = { it.toList() },
            restore = { it.toSet() }
        )
    ) { mutableStateOf(emptySet()) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var showBatchMbPicker by remember { mutableStateOf(false) }
    var showConfirmCancelBuild by remember { mutableStateOf(false) }
    var pendingCardEjectLun by remember { mutableStateOf<Int?>(null) }
    val multiSelectMode = selectedPaths.isNotEmpty()
    BackHandler(enabled = multiSelectMode) { selectedPaths = emptySet() }
    val multiBootTargets = remember(images, isoTypes) {
        images.filter { (isoTypes[it.path] ?: IsoInspector.quickGuessByName(it.name)) == IsoOsType.VENTOY_IMAGE }
    }
    LaunchedEffect(images) {
        val valid = images.map { it.path }.toSet()
        selectedPaths = selectedPaths.intersect(valid)
        if (selectedPaths.isEmpty()) {
            showBatchDeleteConfirm = false
            showBatchMbPicker = false
        }
        if (images.size < 4 && (searchQuery.isNotEmpty() || activeFilter != DriveFilter.ALL)) {
            searchQuery = ""
            activeFilter = DriveFilter.ALL
        }
    }

    val filteredImages = remember(images, searchQuery, sortBy, activeFilter, isoTypes) {
        val q = searchQuery.trim().lowercase()
        val byQuery = if (q.isEmpty()) images else images.filter {
            it.name.lowercase().contains(q) || it.folderLabel.lowercase().contains(q)
        }
        val byFilter = when (activeFilter) {
            DriveFilter.ALL -> byQuery
            DriveFilter.WINDOWS -> byQuery.filter { (isoTypes[it.path] ?: IsoInspector.quickGuessByName(it.name)) == IsoOsType.WINDOWS }
            DriveFilter.LINUX -> byQuery.filter { (isoTypes[it.path] ?: IsoInspector.quickGuessByName(it.name)) == IsoOsType.LINUX }
            DriveFilter.MULTIBOOT -> byQuery.filter { (isoTypes[it.path] ?: IsoInspector.quickGuessByName(it.name)) == IsoOsType.VENTOY_IMAGE }
            DriveFilter.IMAGES -> byQuery.filter { it.name.endsWith(".img", true) || IsoInspector.isCompressedImageName(it.name) }
        }
        when (sortBy) {
            SortBy.NAME -> byFilter.sortedBy { it.name.lowercase() }
            SortBy.SIZE -> byFilter.sortedByDescending { it.sizeBytes }
            SortBy.FOLDER -> byFilter.sortedBy { it.folderLabel.lowercase() }
        }
    }

    var dockInfoTarget by remember { mutableStateOf<FeatureInfoSpec?>(null) }
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { if (!busy) onRetryRoot() },
        modifier = Modifier.fillMaxSize()
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "home_top_section") {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Animated Error Banner
        AnimatedVisibility(
            visible = !errorBanner.isNullOrBlank(),
            enter = fadeIn(tween(200)) + expandVertically(),
            exit = fadeOut(tween(150)) + shrinkVertically()
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = PocketColors.dangerBg,
                border = BorderStroke(1.dp, PocketColors.danger)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Icon(Icons.Rounded.ErrorOutline, null, tint = PocketColors.danger, modifier = Modifier.size(19.dp))
                    Text(errorBanner.orEmpty(), style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary, modifier = Modifier.weight(1f))
                    Text(
                        text = "View Log",
                        style = MaterialTheme.typography.labelMedium,
                        color = PocketColors.accentSoft,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                onDismissError()
                                onViewLog()
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Live Background USB Build Progress Banner
        AnimatedVisibility(
            visible = activeUsbBuild != null,
            enter = fadeIn(tween(200)) + expandVertically(),
            exit = fadeOut(tween(150)) + shrinkVertically()
        ) {
            activeUsbBuild?.let { b ->
                val pct = (b.progress.progress * 100f).toInt().coerceIn(0, 100)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PocketColors.surfaceCard,
                    border = BorderStroke(1.dp, PocketColors.accent)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = PocketColors.accent
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (b.progress.isIndeterminate) "${b.kind.label} · ${b.progress.stage}" else "${b.kind.label} · $pct%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PocketColors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = b.progress.detail.ifBlank { b.targetName },
                                    style = PocketColors.monoStyle,
                                    color = PocketColors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "Cancel",
                                style = MaterialTheme.typography.labelMedium,
                                color = PocketColors.danger,
                                modifier = Modifier.clickable { showConfirmCancelBuild = true }.padding(horizontal = 10.dp, vertical = 10.dp)
                            )
                        }
                        if (b.progress.isIndeterminate) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
                                color = PocketColors.accent,
                                trackColor = PocketColors.surfaceSubtle
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { b.progress.progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
                                color = PocketColors.accent,
                                trackColor = PocketColors.surfaceSubtle
                            )
                        }
                    }
                }
            }
        }

        // Animated Hot-Plug / Watchdog Pill
        val alertText = when {
            status.isAnyMounted && watchdogStatus.cableDisconnected -> "Waiting for USB-C cable · plug in anytime"
            !watchdogStatus.lastEventMessage.isNullOrBlank() -> watchdogStatus.lastEventMessage
            else -> null
        }
        AnimatedVisibility(
            visible = alertText != null,
            enter = fadeIn(tween(200)) + expandVertically(),
            exit = fadeOut(tween(150)) + shrinkVertically()
        ) {
            val isDisconnect = status.isAnyMounted && watchdogStatus.cableDisconnected
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isDisconnect) PocketColors.warningBg else PocketColors.accentBg,
                border = BorderStroke(1.dp, if (isDisconnect) PocketColors.warning else PocketColors.accent)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isDisconnect) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = if (isDisconnect) PocketColors.warning else PocketColors.success,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(alertText.orEmpty(), style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton(
                        onClick = onDismissWatchdogBanner,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss",
                            tint = PocketColors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Rich Hero Connection Card (with subtle border + optional storage breakdown bar)
        val isoBytesSum = remember(images) {
            images.filter { it.name.endsWith(".iso", ignoreCase = true) }.sumOf { it.actualDiskBytes.takeIf { b -> b > 0L } ?: it.sizeBytes }
        }
        val imgBytesSum = remember(images) {
            images.filterNot { it.name.endsWith(".iso", ignoreCase = true) }.sumOf { it.actualDiskBytes.takeIf { b -> b > 0L } ?: it.sizeBytes }
        }
        ConnectionStatusCard(
            status = status,
            watchdogStatus = watchdogStatus,
            busy = busy,
            showStorageBar = images.isNotEmpty() && freeSpaceBytes > 0L,
            isoBytes = isoBytesSum,
            imgBytes = imgBytesSum,
            freeBytes = freeSpaceBytes,
            onRetryRoot = onRetryRoot,
            onUnmountSlot = onUnmountSlot,
            onToggleReadOnly = onToggleMountedReadOnly,
            onForceReconnect = onForceReconnect
        )

        // 2x2 Quick Action Grid (preserves signature colors + soft accent borders)
        if (status.hasRoot) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CommandActionTile(
                        Icons.Rounded.Layers, "Multi-Boot", "Multi-Boot .img", PocketColors.violet, PocketColors.violetBg, !busy, Modifier.weight(1f),
                        onLongClick = { dockInfoTarget = FeatureInfoSpec("Multi-Boot Drive", "Creates a sparse Ventoy-powered virtual USB image that holds multiple Windows, Linux & rescue ISOs on one drive.", "Best when you want one bootable drive with a menu for multiple operating systems.") },
                        onClick = onOpenCreateVentoy
                    )
                    CommandActionTile(
                        Icons.Rounded.AddCircleOutline, "Blank Drive", "Empty FAT/NTFS", PocketColors.infoBlue, PocketColors.infoBlueBg, !busy, Modifier.weight(1f),
                        onLongClick = { dockInfoTarget = FeatureInfoSpec("Blank Virtual USB", "Creates an empty sparse .img drive formatted as FAT32, exFAT, or NTFS.", "Useful for transferring files to a PC, BIOS updates, or storing drivers.") },
                        onClick = onOpenCreateBlank
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CommandActionTile(
                        Icons.Rounded.Usb, "OTG Flash", "USB-C pen drive", PocketColors.warning, PocketColors.warningBg, !busy, Modifier.weight(1f),
                        onLongClick = { dockInfoTarget = FeatureInfoSpec("USB-C OTG Flasher", "Directly flashes a physical USB pen drive plugged into your phone via OTG (Windows NTFS, Linux Persistent, Multi-Boot, or Raw DD).", "Use when you need a standalone physical bootable pen drive.") },
                        onClick = onOpenOtgFlasher
                    )
                    CommandActionTile(
                        Icons.Rounded.FolderOpen, "Import ISO", "From storage", PocketColors.success, PocketColors.successBg, !busy, Modifier.weight(1f),
                        onLongClick = { dockInfoTarget = FeatureInfoSpec("Import / Root Browser", "Browse any folder on your phone storage to import existing .iso, .img, or compressed archives into PocketBoot.", "Use if you downloaded an ISO in a browser outside your default PocketBoot folder.") },
                        onClick = onOpenBrowse
                    )
                }
            }

            if (status.multiLunSupported && dualLunCombos.isNotEmpty()) {
                val availablePaths = remember(images) { images.map { UsbGadgetEngine.resolveDirectPath(it.path) }.toSet() }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        PocketSectionHeader("Dual-LUN Combos", modifier = Modifier.weight(1f))
                        Text("Manage", style = MaterialTheme.typography.labelSmall, color = PocketColors.accentSoft, modifier = Modifier.bounceClick { onOpenDualLunCombos() }.padding(horizontal = 4.dp, vertical = 2.dp))
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        items(dualLunCombos, key = { it.id }) { combo ->
                            val hasBoth = UsbGadgetEngine.resolveDirectPath(combo.lun0Path) in availablePaths &&
                                UsbGadgetEngine.resolveDirectPath(combo.lun1Path) in availablePaths
                            Surface(
                                modifier = Modifier.bounceClick(enabled = !busy && activeUsbBuild == null) {
                                    if (hasBoth) onMountDualLunCombo(combo) else onOpenDualLunCombos()
                                },
                                shape = RoundedCornerShape(9.dp),
                                color = if (hasBoth) PocketColors.accentBg else PocketColors.warningBg,
                                border = BorderStroke(0.75.dp, if (hasBoth) PocketColors.accent.copy(alpha = 0.6f) else PocketColors.warning)
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Icon(if (hasBoth) Icons.Rounded.Bolt else Icons.Rounded.WarningAmber, null, tint = if (hasBoth) PocketColors.accentSoft else PocketColors.warning, modifier = Modifier.size(14.dp))
                                    Text(if (hasBoth) combo.name else "${combo.name} (missing)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = if (hasBoth) PocketColors.accentSoft else PocketColors.warning, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier.animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedVisibility(visible = multiSelectMode) {
                val selectedItems = remember(images, selectedPaths) { images.filter { it.path in selectedPaths } }
                val hasSelectedIsos = selectedItems.any { it.name.endsWith(".iso", true) }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PocketColors.accentBg,
                    border = BorderStroke(1.dp, PocketColors.accent)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "${selectedPaths.size} selected · ${UsbGadgetEngine.formatBytes(selectedItems.sumOf { it.actualDiskBytes.takeIf { b -> b > 0L } ?: it.sizeBytes })}",
                                style = MaterialTheme.typography.labelLarge,
                                color = PocketColors.accentSoft,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                if (selectedPaths.size == filteredImages.size && filteredImages.isNotEmpty()) "Clear" else "Select All",
                                style = MaterialTheme.typography.labelMedium,
                                color = PocketColors.accentSoft,
                                modifier = Modifier.clickable {
                                    selectedPaths = if (selectedPaths.size == filteredImages.size) emptySet()
                                    else filteredImages.map { it.path }.toSet()
                                }.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            Text(
                                "Cancel",
                                style = MaterialTheme.typography.labelMedium,
                                color = PocketColors.textPrimary,
                                modifier = Modifier.clickable { selectedPaths = emptySet() }.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Surface(
                                modifier = Modifier.weight(1f).bounceClick {
                                    onBatchHide(selectedPaths)
                                    selectedPaths = emptySet()
                                },
                                shape = RoundedCornerShape(9.dp),
                                color = PocketColors.surfaceCard,
                                border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                            ) {
                                Row(modifier = Modifier.padding(vertical = 7.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.VisibilityOff, null, tint = PocketColors.textSecondary, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Hide", style = MaterialTheme.typography.labelSmall, color = PocketColors.textPrimary)
                                }
                            }
                            if (hasSelectedIsos && multiBootTargets.isNotEmpty()) {
                                Surface(
                                    modifier = Modifier.weight(1.2f).bounceClick { showBatchMbPicker = true },
                                    shape = RoundedCornerShape(9.dp),
                                    color = PocketColors.violetBg,
                                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.violet)
                                ) {
                                    Row(modifier = Modifier.padding(vertical = 7.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Layers, null, tint = PocketColors.violet, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("To Multi-Boot", style = MaterialTheme.typography.labelSmall, color = PocketColors.violet)
                                    }
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f).bounceClick { showBatchDeleteConfirm = true },
                                shape = RoundedCornerShape(9.dp),
                                color = PocketColors.dangerBg,
                                border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.danger)
                            ) {
                                Row(modifier = Modifier.padding(vertical = 7.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.DeleteForever, null, tint = PocketColors.danger, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Delete", style = MaterialTheme.typography.labelSmall, color = PocketColors.danger)
                                }
                            }
                        }
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                PocketSectionHeader(title = "Drives (${filteredImages.size})", modifier = Modifier.weight(1f))
                if (status.hasRoot) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = PocketColors.infoBlueBg,
                        border = BorderStroke(0.75.dp, PocketColors.infoBlue.copy(alpha = 0.45f)),
                        modifier = Modifier.bounceClick(onClick = onOpenStorageHygiene)
                    ) {
                        Text(
                            text = if (freeSpaceBytes > 0L) "${UsbGadgetEngine.formatBytes(freeSpaceBytes)} free" else "Storage",
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            style = PocketColors.monoStyle,
                            color = PocketColors.infoBlue
                        )
                    }
                }
                if (status.hasRoot && dualLunCombos.isEmpty()) {
                    Surface(shape = RoundedCornerShape(8.dp), color = PocketColors.surfaceCard, border = BorderStroke(0.75.dp, PocketColors.border), modifier = Modifier.bounceClick { onOpenDualLunCombos() }) {
                        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Rounded.SwapHoriz, null, tint = PocketColors.textSecondary, modifier = Modifier.size(13.dp))
                            Text("Dual-LUN", style = MaterialTheme.typography.labelSmall, color = PocketColors.textSecondary)
                        }
                    }
                }
                if (images.size >= 2) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = PocketColors.surfaceCard,
                        border = BorderStroke(0.75.dp, PocketColors.border),
                        modifier = Modifier.bounceClick {
                            val nextIdx = (SortBy.entries.indexOf(sortBy) + 1) % SortBy.entries.size
                            sortBy = SortBy.entries[nextIdx]
                        }
                    ) {
                        Text("Sort: ${sortBy.label}", modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall, color = PocketColors.accentSoft)
                    }
                }
            }

            if (images.size >= 4) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search drives…", style = MaterialTheme.typography.bodyMedium, color = PocketColors.textMuted) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = PocketColors.accentSoft, modifier = Modifier.size(18.dp)) },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, "Clear", tint = PocketColors.textSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PocketColors.accent,
                        unfocusedBorderColor = PocketColors.border,
                        focusedContainerColor = PocketColors.surfaceCard,
                        unfocusedContainerColor = PocketColors.surfaceCard,
                        focusedTextColor = PocketColors.textPrimary,
                        unfocusedTextColor = PocketColors.textPrimary
                    )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    DriveFilter.entries.forEach { f ->
                        val selected = activeFilter == f
                        val chipBg by animateColorAsState(
                            if (selected) PocketColors.accentBg else PocketColors.surfaceCard,
                            tween(180),
                            label = "fltBg"
                        )
                        val chipBorder by animateColorAsState(
                            if (selected) PocketColors.accent else PocketColors.border,
                            tween(180),
                            label = "fltBorder"
                        )
                        val chipText by animateColorAsState(
                            if (selected) PocketColors.accentSoft else PocketColors.textSecondary,
                            tween(180),
                            label = "fltText"
                        )
                        Surface(
                            modifier = Modifier.bounceClick { activeFilter = f },
                            shape = RoundedCornerShape(999.dp),
                            color = chipBg,
                            border = BorderStroke(if (selected) 1.dp else 0.75.dp, chipBorder)
                        ) {
                            Text(
                                text = f.label,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = chipText
                            )
                        }
                    }
                }
            }

        }
        }
        }

        if (filteredImages.isEmpty()) {
            item(key = "home_empty_drives") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = PocketColors.surfaceCard,
                    border = BorderStroke(1.dp, PocketColors.border)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(52.dp).clip(CircleShape).background(PocketColors.accentBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Usb, null, tint = PocketColors.accentSoft, modifier = Modifier.size(26.dp))
                        }
                        Text(
                            text = if (images.isEmpty()) "No Drive Files Yet" else "No Matching Drives",
                            style = MaterialTheme.typography.titleMedium,
                            color = PocketColors.textPrimary
                        )
                        Text(
                            text = if (images.isEmpty()) {
                                "Import an ISO, create a Multi-Boot drive, or grab an OS from Catalog."
                            } else {
                                "Try clearing your search or switching the filter."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketColors.textSecondary
                        )
                        if (images.isEmpty()) {
                            Row(
                                modifier = Modifier.padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onOpenCatalog,
                                    shape = RoundedCornerShape(11.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                                ) {
                                    Text("Open Catalog", fontWeight = FontWeight.SemiBold)
                                }
                                if (status.hasRoot) {
                                    OutlinedButton(
                                        onClick = onOpenBrowse,
                                        shape = RoundedCornerShape(11.dp),
                                        border = BorderStroke(0.75.dp, PocketColors.border)
                                    ) {
                                        Text("Import File", color = PocketColors.textPrimary)
                                    }
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    searchQuery = ""
                                    activeFilter = DriveFilter.ALL
                                },
                                shape = RoundedCornerShape(11.dp),
                                border = BorderStroke(0.75.dp, PocketColors.border)
                            ) {
                                Text("Clear Filters", color = PocketColors.textPrimary)
                            }
                        }
                    }
                }
            }
        } else {
            itemsIndexed(filteredImages, key = { _, img -> img.path }) { _, img ->
                        val mountedLun = status.mountedLunFor(img.path)
                        val isActive = mountedLun != null
                        val osType = isoTypes[img.path] ?: IsoInspector.quickGuessByName(img.name)

                        val isSelected = img.path in selectedPaths
                        val rowBg by animateColorAsState(
                            when {
                                isSelected -> PocketColors.surfaceSubtle
                                isActive -> PocketColors.successBg.copy(alpha = 0.35f)
                                else -> PocketColors.surfaceCard
                            },
                            tween(180),
                            label = "rowBg"
                        )

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(PocketTokens.CardRadius))
                                .combinedClickable(
                                    onClick = {
                                        if (multiSelectMode) {
                                            selectedPaths = if (isSelected) selectedPaths - img.path else selectedPaths + img.path
                                        } else {
                                            onTapFileCard(img)
                                        }
                                    },
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        selectedPaths = if (isSelected) selectedPaths - img.path else selectedPaths + img.path
                                    }
                                ),
                            shape = RoundedCornerShape(PocketTokens.CardRadius),
                            color = rowBg,
                            border = BorderStroke(
                                width = if (isSelected || isActive) 1.25.dp else 0.75.dp,
                                color = when {
                                    isSelected -> PocketColors.accent
                                    isActive -> PocketColors.success.copy(alpha = 0.75f)
                                    else -> PocketColors.border
                                }
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 15.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                if (multiSelectMode) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                        contentDescription = "Select drive",
                                        tint = if (isSelected) PocketColors.accent else PocketColors.textSecondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.size(32.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PocketOsIcon(
                                            osType = osType,
                                            fileName = img.name,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = img.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = PocketColors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (verifiedPaths.contains(img.path)) {
                                            Icon(
                                                imageVector = Icons.Rounded.VerifiedUser,
                                                contentDescription = "Verified SHA-256",
                                                tint = PocketColors.success,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                    val lunPrefix = if (mountedLun != null) "LUN $mountedLun · " else ""
                                    val sizeDisplay = if (img.isSparseSaved) {
                                        "${UsbGadgetEngine.formatBytes(img.sizeBytes)} sparse · ${UsbGadgetEngine.formatBytes(img.actualDiskBytes)} used"
                                    } else {
                                        "${UsbGadgetEngine.formatBytes(img.sizeBytes)} · ${osType.badgeLabel}"
                                    }
                                    val lastMountedAgo = if (mountedLun == null) {
                                        StorageFormatters.formatRelativeAge(lastMountedTimes[img.path] ?: 0L)
                                    } else ""
                                    val metaLine = if (lastMountedAgo.isNotEmpty()) "$lunPrefix$sizeDisplay · $lastMountedAgo" else "$lunPrefix$sizeDisplay"
                                    Text(
                                        text = metaLine,
                                        style = PocketColors.monoStyle,
                                        color = if (isActive) PocketColors.success else PocketColors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (mountedLun != null) {
                                    Surface(
                                        modifier = Modifier.bounceClick(enabled = !busy) { pendingCardEjectLun = mountedLun },
                                        shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                                        color = PocketColors.dangerBg
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "Eject",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = PocketColors.danger
                                            )
                                        }
                                    }
                                } else if (osType == IsoOsType.COMPRESSED_IMAGE || IsoInspector.isCompressedImageName(img.name)) {
                                    Surface(
                                        modifier = Modifier.bounceClick(enabled = !busy && status.hasRoot) {
                                            onOpenDecompress(img)
                                        },
                                        shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                                        color = if (!busy && status.hasRoot) PocketColors.infoBlueBg else PocketColors.surfaceSubtle,
                                        border = if (!busy && status.hasRoot) BorderStroke(1.dp, PocketColors.infoBlue.copy(alpha = 0.65f)) else null
                                    ) {
                                        Text(
                                            text = "Extract",
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (!busy && status.hasRoot) PocketColors.infoBlue else PocketColors.textMuted
                                        )
                                    }
                                } else {
                                    val savedMode = rememberedModes[img.path]?.let { mName ->
                                        runCatching { MountMode.valueOf(mName) }.getOrNull()?.takeIf { it != MountMode.AUTO }
                                    }
                                    val mountReady = !busy && status.hasRoot
                                    val canQuickExplore = !busy && status.hasRoot && img.name.endsWith(".img", ignoreCase = true)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (canQuickExplore) {
                                            Surface(
                                                modifier = Modifier.bounceClick { onOpenImageExplorer(img) },
                                                shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                                                color = PocketColors.surfaceSubtle,
                                                border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                                            ) {
                                                Box(modifier = Modifier.padding(8.dp), contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        Icons.Rounded.FolderOpen,
                                                        contentDescription = "Explore .img",
                                                        tint = PocketColors.textSecondary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Surface(
                                            modifier = Modifier.bounceClick(enabled = mountReady) {
                                                if (savedMode != null) onQuickMount(img, savedMode) else onRequestMount(img)
                                            },
                                            shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                                            color = if (mountReady) PocketColors.accent else PocketColors.surfaceSubtle
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = if (savedMode != null) 12.dp else 15.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (savedMode != null) {
                                                    Icon(
                                                        Icons.Rounded.Bolt,
                                                        "Quick Mount",
                                                        tint = if (mountReady) PocketColors.onAccent else PocketColors.textMuted,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                                Text(
                                                    if (savedMode != null) "Mount · ${savedMode.shortLabel}" else "Mount",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (mountReady) PocketColors.onAccent else PocketColors.textMuted
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
            }
        }



        item(key = "home_bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
    }
    dockInfoTarget?.let { FeatureInfoBottomSheet(info = it, onDismiss = { dockInfoTarget = null }) }
    if (showConfirmCancelBuild) {
        PocketConfirmDialog(
            title = "Cancel Active Build?",
            message = "Stop the currently running image build or USB operation?",
            confirmLabel = "Stop Build",
            onDismiss = { showConfirmCancelBuild = false },
            onConfirm = onCancelUsbBuild
        )
    }
    pendingCardEjectLun?.let { lun ->
        PocketConfirmDialog(
            title = "Eject Mounted Drive?",
            message = "Disconnect LUN $lun from your PC? Wait until any copy or OS installer is idle to avoid corruption.",
            confirmLabel = "Eject",
            onDismiss = { pendingCardEjectLun = null },
            onConfirm = { onUnmountSlot(lun) }
        )
    }
    if (showBatchDeleteConfirm && selectedPaths.isNotEmpty()) {
        val targets = images.filter { it.path in selectedPaths }
        val totalAlloc = targets.sumOf { it.actualDiskBytes.takeIf { b -> b > 0L } ?: it.sizeBytes }
        PocketConfirmDialog(
            title = "Delete ${targets.size} ${if (targets.size == 1) "File" else "Files"}?",
            message = "Permanently delete ${targets.size} selected ${if (targets.size == 1) "file" else "files"} (~${UsbGadgetEngine.formatBytes(totalAlloc)} on disk)? Mounted drives are automatically skipped.",
            confirmLabel = "Delete",
            onDismiss = { showBatchDeleteConfirm = false },
            onConfirm = {
                onBatchDelete(targets)
                selectedPaths = emptySet()
            }
        )
    }
    if (showBatchMbPicker && multiBootTargets.isNotEmpty()) {
        val targets = images.filter { it.path in selectedPaths && it.name.endsWith(".iso", ignoreCase = true) }
        PocketModalBottomSheet(
            onDismissRequest = { showBatchMbPicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = PocketColors.surfaceCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PocketSheetHeader(
                    icon = Icons.Rounded.Layers,
                    tint = PocketColors.violet,
                    iconBg = PocketColors.violetBg,
                    title = "Copy ISOs to Multi-Boot",
                    subtitle = "Choose target Multi-Boot drive"
                )
                multiBootTargets.forEach { mb ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().bounceClick {
                            showBatchMbPicker = false
                            onBatchCopyToMultiBoot(targets, mb.path)
                            selectedPaths = emptySet()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = PocketColors.surfaceInput,
                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.Layers, null, tint = PocketColors.violet, modifier = Modifier.size(19.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mb.name, style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(UsbGadgetEngine.formatBytes(mb.sizeBytes), style = PocketColors.monoStyle, color = PocketColors.textSecondary)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(22.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CommandActionTile(
    icon: ImageVector,
    label: String,
    subtitle: String,
    tint: Color,
    iconBg: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .alpha(if (enabled) 1f else 0.48f)
            .combinedClickable(
                enabled = enabled,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
                onLongClick = onLongClick?.let { cb ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        cb()
                    }
                }
            ),
        shape = RoundedCornerShape(PocketTokens.CardRadius),
        color = PocketColors.surfaceCard,
        border = BorderStroke(0.75.dp, tint.copy(alpha = 0.30f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PocketColors.surfaceCard)
                .padding(horizontal = 13.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = PocketColors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun ConnectionStatusCard(
    status: GadgetStatus,
    watchdogStatus: LinkWatchdogStatus,
    busy: Boolean,
    showStorageBar: Boolean = false,
    isoBytes: Long = 0L,
    imgBytes: Long = 0L,
    freeBytes: Long = 0L,
    onRetryRoot: () -> Unit,
    onUnmountSlot: (Int?) -> Unit,
    onToggleReadOnly: (Int) -> Unit = {},
    onForceReconnect: () -> Unit
) {
    var techExpanded by remember { mutableStateOf(false) }
    var pendingUnsafeEjectLun by remember { mutableStateOf<Pair<Boolean, Int?>?>(null) }
    var showConfirmReconnect by remember { mutableStateOf(false) }
    var pendingToggleRoLun by remember { mutableStateOf<Int?>(null) }
    var ioBytesPerSec by remember { mutableStateOf(0L) }
    var peakBytesPerSec by remember { mutableStateOf(0L) }
    var sessionTransferredBytes by remember { mutableStateOf(0L) }
    var hasByteCounter by remember { mutableStateOf(false) }
    var usbIrqsPerSec by remember { mutableStateOf(0L) }
    var peakIrqsPerSec by remember { mutableStateOf(0L) }
    var sessionUsbIrqs by remember { mutableStateOf(0L) }
    var pcReadingActive by remember { mutableStateOf(false) }
    var liveLinkState by remember(status.usbLinkState) { mutableStateOf(status.usbLinkState) }
    var liveLinkSpeed by remember(status.usbLinkSpeed) { mutableStateOf(status.usbLinkSpeed) }

    LaunchedEffect(status.isAnyMounted, status.isMounted, status.isSecondaryMounted) {
        pendingUnsafeEjectLun?.let { (_, targetLun) ->
            val stillMounted = when (targetLun) {
                0 -> status.isMounted
                1 -> status.isSecondaryMounted
                else -> status.isAnyMounted
            }
            if (!stillMounted) pendingUnsafeEjectLun = null
        }
        pendingToggleRoLun?.let { targetLun ->
            val stillMounted = if (targetLun == 1) status.isSecondaryMounted else status.isMounted
            if (!stillMounted) pendingToggleRoLun = null
        }
        if (!status.isAnyMounted) showConfirmReconnect = false
    }

    val currentBusy by rememberUpdatedState(busy)
    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, _ ->
            isAppStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(status.isAnyMounted, status.mountedFile, status.secondaryMountedFile, isAppStarted) {
        if (!status.isAnyMounted) {
            ioBytesPerSec = 0L
            peakBytesPerSec = 0L
            sessionTransferredBytes = 0L
            hasByteCounter = false
            usbIrqsPerSec = 0L
            peakIrqsPerSec = 0L
            sessionUsbIrqs = 0L
            pcReadingActive = false
            return@LaunchedEffect
        }
        if (!isAppStarted) return@LaunchedEffect
        ioBytesPerSec = 0L
        peakBytesPerSec = 0L
        sessionTransferredBytes = 0L
        hasByteCounter = false
        usbIrqsPerSec = 0L
        peakIrqsPerSec = 0L
        sessionUsbIrqs = 0L
        var baselineBytes = -1L
        var carriedBytes = 0L
        var prevBytes = -1L
        var baselineIrqs = -1L
        var carriedIrqs = 0L
        var prevIrqs = -1L
        var prevMs = System.currentTimeMillis()
        while (isActive) {
            if (currentBusy) { delay(800L); continue }
            val sample = UsbGadgetEngine.readUsbActivitySample()
            val nowMs = System.currentTimeMillis()
            if (sample.linkState.isNotBlank()) liveLinkState = sample.linkState
            if (sample.speed.isNotBlank()) liveLinkSpeed = sample.speed

            val dt = (nowMs - prevMs).coerceAtLeast(1L)

            if (sample.ioBytesTotal > 0L) {
                hasByteCounter = true
                if (baselineBytes < 0L) {
                    baselineBytes = sample.ioBytesTotal
                } else if (prevBytes >= 0L && sample.ioBytesTotal < prevBytes) {
                    carriedBytes += (prevBytes - baselineBytes).coerceAtLeast(0L)
                    baselineBytes = sample.ioBytesTotal
                } else if (sample.ioBytesTotal < baselineBytes) {
                    baselineBytes = sample.ioBytesTotal
                }
                sessionTransferredBytes = carriedBytes + (sample.ioBytesTotal - baselineBytes).coerceAtLeast(0L)
            }
            var byteDelta = 0L
            if (prevBytes >= 0L && sample.ioBytesTotal >= prevBytes) {
                byteDelta = sample.ioBytesTotal - prevBytes
                val rate = (byteDelta * 1000L) / dt
                ioBytesPerSec = rate
                if (rate > peakBytesPerSec) peakBytesPerSec = rate
            } else {
                ioBytesPerSec = 0L
            }

            var irqDelta = 0L
            if (sample.usbIrqCount > 0L) {
                if (baselineIrqs < 0L) {
                    baselineIrqs = sample.usbIrqCount
                } else if (prevIrqs >= 0L && sample.usbIrqCount < prevIrqs) {
                    carriedIrqs += (prevIrqs - baselineIrqs).coerceAtLeast(0L)
                    baselineIrqs = sample.usbIrqCount
                } else if (sample.usbIrqCount < baselineIrqs) {
                    baselineIrqs = sample.usbIrqCount
                }
                sessionUsbIrqs = carriedIrqs + (sample.usbIrqCount - baselineIrqs).coerceAtLeast(0L)
                if (prevIrqs >= 0L && sample.usbIrqCount >= prevIrqs) {
                    irqDelta = sample.usbIrqCount - prevIrqs
                    val irqRate = (irqDelta * 1000L) / dt
                    usbIrqsPerSec = irqRate
                    if (irqRate > peakIrqsPerSec) peakIrqsPerSec = irqRate
                }
            }
            pcReadingActive = sample.kernelReadingActive || byteDelta > 16_384L || irqDelta > 120L

            prevBytes = sample.ioBytesTotal
            prevIrqs = sample.usbIrqCount
            prevMs = nowMs
            delay(1500L)
        }
    }

    val cardStateKey = when {
        !status.hasRoot -> 0
        status.isAnyMounted -> 2
        else -> 1
    }

    AnimatedContent(
        targetState = cardStateKey,
        transitionSpec = {
            (fadeIn(tween(240)) + expandVertically(spring(stiffness = Spring.StiffnessMediumLow))) togetherWith
                (fadeOut(tween(160)) + shrinkVertically())
        },
        label = "statusHeroTransition"
    ) { stateMode ->
        when (stateMode) {
            0 -> {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = PocketColors.surfaceCard,
                    border = BorderStroke(1.5.dp, PocketColors.warning)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PocketColors.warningBg.copy(alpha = 0.28f))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(PocketColors.warningBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.UsbOff, null, tint = PocketColors.warning, modifier = Modifier.size(22.dp))
                            }
                            Column {
                                Text("Root Access Required", style = MaterialTheme.typography.titleMedium, color = PocketColors.textPrimary)
                                Text("Grant root in Magisk, KernelSU, or APatch to emulate USB drives.", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                            }
                        }
                        Button(
                            onClick = onRetryRoot,
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            shape = RoundedCornerShape(11.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PocketColors.warning, contentColor = PocketColors.onWarning)
                        ) {
                            Text("Check Root Again", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Distinct Graphite Standby Hero Card (subtle border + status pill + mini storage bar)
            1 -> {
                val isLinked = status.usbLinkState.equals("configured", true)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
                        .bounceClick { techExpanded = !techExpanded },
                    shape = RoundedCornerShape(PocketTokens.HeroCardRadius),
                    color = PocketColors.surfaceCard,
                    border = BorderStroke(0.75.dp, if (isLinked) PocketColors.success.copy(alpha = 0.55f) else PocketColors.border)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isLinked) PocketColors.successBg else PocketColors.surfaceSubtle),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Usb,
                                    contentDescription = null,
                                    tint = if (isLinked) PocketColors.success else PocketColors.accentSoft,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Text(
                                        text = "Ready to mount",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = PocketColors.textPrimary
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (isLinked) PocketColors.successBg else PocketColors.accentBg,
                                        border = BorderStroke(0.75.dp, if (isLinked) PocketColors.success.copy(alpha = 0.5f) else PocketColors.accent.copy(alpha = 0.4f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isLinked) PocketColors.success else PocketColors.accent)
                                            )
                                            Text(
                                                text = if (isLinked) "PC Linked" else "Ready",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isLinked) PocketColors.success else PocketColors.accentSoft
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = if (isLinked) "PC connected · Root active" else "USB-C gadget idle · Root active",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PocketColors.textMuted
                                )
                            }
                            Icon(
                                imageVector = if (techExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = "Toggle details",
                                tint = PocketColors.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        if (showStorageBar && (isoBytes + imgBytes + freeBytes) > 0L) {
                            val total = (isoBytes + imgBytes + freeBytes).toFloat()
                            val isoFrac = (isoBytes / total).coerceIn(0f, 1f)
                            val imgFrac = (imgBytes / total).coerceIn(0f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(PocketColors.surfaceSubtle)
                                ) {
                                    if (isoFrac > 0.005f) {
                                        Box(modifier = Modifier.weight(isoFrac.coerceAtLeast(0.02f)).fillMaxHeight().background(PocketColors.infoBlue))
                                    }
                                    if (imgFrac > 0.005f) {
                                        Box(modifier = Modifier.weight(imgFrac.coerceAtLeast(0.02f)).fillMaxHeight().background(PocketColors.violet))
                                    }
                                    Box(modifier = Modifier.weight((1f - isoFrac - imgFrac).coerceAtLeast(0.04f)).fillMaxHeight().background(PocketColors.surfaceSubtle))
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "ISOs ${UsbGadgetEngine.formatBytes(isoBytes)} · Drives ${UsbGadgetEngine.formatBytes(imgBytes)}",
                                        style = PocketColors.monoStyle,
                                        color = PocketColors.textMuted
                                    )
                                    Text(
                                        text = "${UsbGadgetEngine.formatBytes(freeBytes)} free",
                                        style = PocketColors.monoStyle,
                                        color = PocketColors.infoBlue
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = techExpanded,
                            enter = fadeIn(tween(180)) + expandVertically(),
                            exit = fadeOut(tween(140)) + shrinkVertically()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(PocketTokens.InnerCardRadius),
                                color = PocketColors.surfaceInput
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    TelemetryLine(
                                        label = "Hardware Port",
                                        value = if (status.udcName.isNotBlank()) "USB-C (${status.udcName})" else "Not detected",
                                        valueColor = PocketColors.textPrimary
                                    )
                                    TelemetryLine(
                                        label = "Link & Mode",
                                        value = if (isLinked) status.friendlySpeedLabel else "Hot-plug auto-connect ready",
                                        valueColor = if (isLinked) PocketColors.success else PocketColors.textSecondary
                                    )
                                    TelemetryLine(
                                        label = "ConfigFS Path",
                                        value = if (status.configFsReady) status.gadgetPath else "Unavailable",
                                        valueColor = PocketColors.textSecondary
                                    )
                                    if (status.configFsReady) {
                                        TelemetryLine(
                                            label = "Multi-LUN",
                                            value = if (status.multiLunSupported) "Supported" else "Single LUN only",
                                            valueColor = PocketColors.textSecondary
                                        )
                                    }
                                    TelemetryLine(
                                        label = "USB Daemon",
                                        value = "sys.usb.config=${status.activeUsbConfig.ifBlank { "none" }}",
                                        valueColor = PocketColors.textSecondary
                                    )
                                    TelemetryLine(
                                        label = "Security / Root",
                                        value = "${status.rootManager} · SELinux ${status.selinuxMode}",
                                        valueColor = PocketColors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Calm Graphite Mounted Hero Card with subtle emerald left edge
            else -> {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
                    shape = RoundedCornerShape(PocketTokens.HeroCardRadius),
                    color = PocketColors.surfaceCard,
                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.success.copy(alpha = 0.45f))
                ) {
                    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(PocketColors.success)
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(PocketColors.success)
                                )
                                Text(
                                    text = if (status.isMounted && status.isSecondaryMounted) "Mounted · LUN 0 & 1" else "Mounted · LUN 0",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PocketColors.success
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.bounceClick(enabled = !busy) { showConfirmReconnect = true },
                                    shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                                    color = PocketColors.surfaceSubtle
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Rounded.Sync, "Reconnect USB", tint = PocketColors.textSecondary, modifier = Modifier.size(13.dp))
                                        Text("Reconnect", style = MaterialTheme.typography.labelSmall, color = PocketColors.textPrimary)
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { techExpanded = !techExpanded }
                                        .padding(horizontal = 5.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text("Details", style = MaterialTheme.typography.labelSmall, color = PocketColors.textSecondary)
                                    Icon(
                                        imageVector = if (techExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = "Toggle details",
                                        tint = PocketColors.textSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }

                        if (status.isMounted) {
                            val mountedName = status.mountedFile.substringAfterLast('/')
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PocketOsIcon(
                                    osType = IsoInspector.quickGuessByName(mountedName),
                                    fileName = mountedName,
                                    modifier = Modifier.size(26.dp)
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = mountedName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = PocketColors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "LUN 0 · ${UsbGadgetEngine.formatBytes(status.mountedSizeBytes)} · ${status.activeModeLabel}",
                                        style = PocketColors.monoStyle,
                                        color = PocketColors.textSecondary
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    val canToggleLun0 = !status.isCdrom && status.mountedFile.endsWith(".img", ignoreCase = true)
                                    if (canToggleLun0) {
                                        Surface(
                                            modifier = Modifier.bounceClick(enabled = !busy) { pendingToggleRoLun = 0 },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (status.isReadOnly) PocketColors.infoBlueBg else PocketColors.warningBg,
                                            border = BorderStroke(PocketTokens.CardBorderWidth, if (status.isReadOnly) PocketColors.infoBlue else PocketColors.warning)
                                        ) {
                                            Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Icon(Icons.Rounded.SwapHoriz, null, tint = if (status.isReadOnly) PocketColors.infoBlue else PocketColors.warning, modifier = Modifier.size(13.dp))
                                                Text(if (status.isReadOnly) "RO → RW" else "RW → RO", style = MaterialTheme.typography.labelSmall, color = if (status.isReadOnly) PocketColors.infoBlue else PocketColors.warning)
                                            }
                                        }
                                    }
                                    if (status.isSecondaryMounted) {
                                        TextButton(
                                            onClick = {
                                                if (pcReadingActive || ioBytesPerSec >= 1024L) pendingUnsafeEjectLun = true to 0
                                                else onUnmountSlot(0)
                                            },
                                            enabled = !busy,
                                            contentPadding = PaddingValues(horizontal = 8.dp)
                                        ) {
                                            Text("Eject 0", fontSize = 12.sp, color = PocketColors.danger)
                                        }
                                    }
                                }
                            }
                        }

                        if (status.isSecondaryMounted) {
                            val secMountedName = status.secondaryMountedFile.substringAfterLast('/')
                            PocketHairlineDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PocketOsIcon(
                                    osType = IsoInspector.quickGuessByName(secMountedName),
                                    fileName = secMountedName,
                                    modifier = Modifier.size(24.dp)
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = secMountedName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = PocketColors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "LUN 1 · ${UsbGadgetEngine.formatBytes(status.secondaryMountedSizeBytes)} · ${status.activeSecondaryModeLabel}",
                                        style = PocketColors.monoStyle,
                                        color = PocketColors.textSecondary
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    val canToggleLun1 = !status.secondaryIsCdrom && status.secondaryMountedFile.endsWith(".img", ignoreCase = true)
                                    if (canToggleLun1) {
                                        Surface(
                                            modifier = Modifier.bounceClick(enabled = !busy) { pendingToggleRoLun = 1 },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (status.secondaryIsReadOnly) PocketColors.infoBlueBg else PocketColors.warningBg,
                                            border = BorderStroke(PocketTokens.CardBorderWidth, if (status.secondaryIsReadOnly) PocketColors.infoBlue else PocketColors.warning)
                                        ) {
                                            Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Icon(Icons.Rounded.SwapHoriz, null, tint = if (status.secondaryIsReadOnly) PocketColors.infoBlue else PocketColors.warning, modifier = Modifier.size(13.dp))
                                                Text(if (status.secondaryIsReadOnly) "RO → RW" else "RW → RO", style = MaterialTheme.typography.labelSmall, color = if (status.secondaryIsReadOnly) PocketColors.infoBlue else PocketColors.warning)
                                            }
                                        }
                                    }
                                    if (status.isMounted) {
                                        TextButton(
                                            onClick = {
                                                if (pcReadingActive || ioBytesPerSec >= 1024L) pendingUnsafeEjectLun = true to 1
                                                else onUnmountSlot(1)
                                            },
                                            enabled = !busy,
                                            contentPadding = PaddingValues(horizontal = 8.dp)
                                        ) {
                                            Text("Eject 1", fontSize = 12.sp, color = PocketColors.danger)
                                        }
                                    }
                                }
                            }
                        }

                        // Live Hardware Telemetry Box (borderless tonal layer)
                        Surface(
                            shape = RoundedCornerShape(PocketTokens.InnerCardRadius),
                            color = PocketColors.surfaceInput
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                TelemetryLine("USB Protocol", status.activeProtocolLabel, PocketColors.success)
                                val isConfiguredLive = liveLinkState.equals("configured", true)
                                val liveSpeedLabel = status.copy(usbLinkState = liveLinkState, usbLinkSpeed = liveLinkSpeed).friendlySpeedLabel
                                TelemetryLine(
                                    label = "Link Speed",
                                    value = liveSpeedLabel,
                                    valueColor = if (isConfiguredLive) PocketColors.success else PocketColors.warning
                                )
                                val activityLabel = when {
                                    !isConfiguredLive -> "Waiting for PC host"
                                    ioBytesPerSec >= 1024L -> "PC Transferring · ${FastIsoDownloader.formatSpeed(ioBytesPerSec)}"
                                    pcReadingActive && usbIrqsPerSec >= 20L -> "PC Transferring · $usbIrqsPerSec irq/s"
                                    pcReadingActive -> "PC Actively Reading"
                                    else -> "Connected · Idle"
                                }
                                TelemetryLine(
                                    label = "USB-C Activity",
                                    value = activityLabel,
                                    valueColor = when {
                                        !isConfiguredLive -> PocketColors.warning
                                        pcReadingActive || ioBytesPerSec >= 1024L -> PocketColors.infoBlue
                                        else -> PocketColors.success
                                    }
                                )
                                if (isConfiguredLive || sessionTransferredBytes > 0L || sessionUsbIrqs > 0L) {
                                    val statsValue = if (hasByteCounter || sessionTransferredBytes >= 1024L || peakBytesPerSec >= 1024L) {
                                        "Session ${UsbGadgetEngine.formatBytes(sessionTransferredBytes)} · Peak ${FastIsoDownloader.formatSpeed(peakBytesPerSec)}"
                                    } else {
                                        "USB IRQs: $sessionUsbIrqs · Peak $peakIrqsPerSec/s"
                                    }
                                    TelemetryLine(
                                        label = "Transfer Stats",
                                        value = statsValue,
                                        valueColor = PocketColors.textSecondary
                                    )
                                }

                                AnimatedVisibility(
                                    visible = techExpanded,
                                    enter = fadeIn(tween(180)) + expandVertically(),
                                    exit = fadeOut(tween(140)) + shrinkVertically()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(top = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        PocketHairlineDivider()
                                        Spacer(modifier = Modifier.height(2.dp))
                                        TelemetryLine("Hardware Port", status.udcName.ifBlank { "None" }, PocketColors.textPrimary)
                                        TelemetryLine("Keep-Alive", if (watchdogStatus.serviceActive) "Active · ${watchdogStatus.recoveryCount} recoveries" else "Standby", PocketColors.textSecondary)
                                        TelemetryLine("LUN 0 Flags", if (status.isMounted) "ro=${if (status.isReadOnly) 1 else 0}, cdrom=${if (status.isCdrom) 1 else 0}" else "Empty", PocketColors.textSecondary)
                                        if (status.isSecondaryMounted) {
                                            TelemetryLine("LUN 1 Flags", "ro=${if (status.secondaryIsReadOnly) 1 else 0}, cdrom=${if (status.secondaryIsCdrom) 1 else 0}", PocketColors.textSecondary)
                                        }
                                    }
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .bounceClick(enabled = !busy) {
                                    if (pcReadingActive || ioBytesPerSec >= 1024L) {
                                        pendingUnsafeEjectLun = true to null
                                    } else {
                                        onUnmountSlot(null)
                                    }
                                },
                            shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                            color = PocketColors.dangerBg
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (status.isMounted && status.isSecondaryMounted) "Eject all drives" else "Eject",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PocketColors.danger
                                )
                            }
                        }
                        }
                    }
                }
            }
        }
    }
    if (showConfirmReconnect) {
        PocketConfirmDialog(
            title = "Reconnect USB Gadget?",
            message = "Briefly unplug and re-enumerate the virtual USB drive(s) on your PC. Active file copies or OS installers may be interrupted.",
            confirmLabel = "Reconnect",
            onDismiss = { showConfirmReconnect = false },
            onConfirm = onForceReconnect
        )
    }
    pendingToggleRoLun?.let { targetLun ->
        val isCurrentlyRo = if (targetLun == 1) status.secondaryIsReadOnly else status.isReadOnly
        PocketConfirmDialog(
            title = if (isCurrentlyRo) "Switch LUN $targetLun to Read-Write?" else "Switch LUN $targetLun to Read-Only?",
            message = if (isCurrentlyRo) {
                "Your PC will gain write access to this .img. The gadget will briefly re-mount LUN $targetLun; make sure no active copy is in progress."
            } else {
                "Switch LUN $targetLun to read-only protection. The gadget will briefly re-mount; flush any pending writes on your PC first to avoid corruption."
            },
            confirmLabel = if (isCurrentlyRo) "Enable Write" else "Make Read-Only",
            destructive = false,
            onDismiss = { pendingToggleRoLun = null },
            onConfirm = { onToggleReadOnly(targetLun) }
        )
    }
    pendingUnsafeEjectLun?.let { (_, targetLun) ->
        val isTargetRw = when (targetLun) {
            0 -> !status.isReadOnly && !status.isCdrom
            1 -> !status.secondaryIsReadOnly && !status.secondaryIsCdrom
            else -> (!status.isReadOnly && !status.isCdrom) || (status.isSecondaryMounted && !status.secondaryIsReadOnly && !status.secondaryIsCdrom)
        }
        PocketConfirmDialog(
            title = "Active PC Transfer Detected",
            message = if (isTargetRw) {
                "Your PC appears to be actively reading or writing to this writable drive. Ejecting now could interrupt an OS installation or corrupt files. Eject anyway?"
            } else {
                "Your PC appears to be actively reading from this read-only drive/CD-ROM. Ejecting now won't corrupt the image, but it may interrupt an active boot or installer. Eject anyway?"
            },
            confirmLabel = "Eject Anyway",
            cancelLabel = "Wait",
            onDismiss = { pendingUnsafeEjectLun = null },
            onConfirm = { onUnmountSlot(targetLun) }
        )
    }
}

@Composable
private fun TelemetryLine(
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = PocketColors.textMuted)
        Text(
            text = value,
            style = PocketColors.monoStyle,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}

