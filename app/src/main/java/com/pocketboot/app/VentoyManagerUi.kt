package com.pocketboot.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.roundToInt
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Eject
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VentoyManagerSheet(
    ventoyFile: ImageFile,
    isMountedToPc: Boolean,
    availableIsos: List<ImageFile>,
    presets: List<AutounattendPreset> = emptyList(),
    systemTweaksPresets: List<SystemTweaksPreset> = emptyList(),
    systemTweaksSearchHistory: List<String> = emptyList(),
    defaultDir: String = "/data/media/0/Download",
    onSavePreset: (AutounattendPreset) -> Unit = {},
    onDeletePreset: (String) -> Unit = {},
    onSaveSystemTweaksPreset: (SystemTweaksPreset) -> Unit = {},
    onDeleteSystemTweaksPreset: (String) -> Unit = {},
    onUpdateSearchHistory: (List<String>) -> Unit = {},
    onDismiss: () -> Unit,
    onUnmountFirst: () -> Unit,
    onLibraryChanged: () -> Unit,
    onMessage: (String, Boolean) -> Unit,
    onBusyChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var contents by remember { mutableStateOf<VentoyDriveContents?>(null) }
    var opBusy by remember { mutableStateOf(false) }
    var mgrExp by remember { mutableStateOf(WindowsExperienceConfig()) }
    var mgrWinUtil by remember { mutableStateOf(WinUtilTweaksConfig()) }
    var mgrDriversDir by remember { mutableStateOf("") }
    var mgrSavedPacks by remember { mutableStateOf<List<DriverPackItem>>(emptyList()) }
    var mgrSelectedPackDirs by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showMgrPackManager by remember { mutableStateOf(false) }
    var mgrPackReloadNonce by remember { mutableIntStateOf(0) }
    var showMgrDriversPicker by remember { mutableStateOf(false) }
    var showMgrTweaksPanel by remember { mutableStateOf(false) }
    var opProgress by remember { mutableStateOf(WindowsBuildProgress()) }
    var showAddIsoPicker by remember { mutableStateOf(false) }
    var showResizeDialog by remember { mutableStateOf(false) }
    var pendingRemoveIso by remember { mutableStateOf<VentoyIsoItem?>(null) }
    var pendingReplaceIso by remember { mutableStateOf<ImageFile?>(null) }
    var showConfirmClearDrivers by remember { mutableStateOf(false) }
    var showConfirmApplyDriversNotice by remember { mutableStateOf(false) }
    var pendingRemovePersistence by remember { mutableStateOf<VentoyIsoItem?>(null) }
    var pendingReplacePersistence by remember { mutableStateOf<Triple<VentoyIsoItem, Int, LinuxPersistenceStyle>?>(null) }
    var moveOnAdd by remember { mutableStateOf(false) }
    var assetInfo by remember { mutableStateOf(VentoyAssetInfo(version = "", isUpdatedInApp = false, ready = false)) }
    LaunchedEffect(Unit) {
        assetInfo = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            VentoyImageBuilder.getInstalledVentoyInfo(context)
        }
    }
    var showMenuAppearancePanel by remember { mutableStateOf(false) }
    var mgrActiveTab by remember { mutableIntStateOf(0) }
    var mgrThemeId by remember { mutableStateOf(MultiBootThemePreset.STOCK.id) }
    var mgrMenuTimeout by remember { mutableIntStateOf(0) }
    var mgrDisplayMode by remember { mutableStateOf("GUI") }
    var mgrGfxMode by remember { mutableStateOf("auto") }
    var mgrDefaultImage by remember { mutableStateOf("") }
    var aliasEditTarget by remember { mutableStateOf<VentoyIsoItem?>(null) }
    var profileEditTarget by remember { mutableStateOf<VentoyIsoItem?>(null) }
    var persistenceEditTarget by remember { mutableStateOf<VentoyIsoItem?>(null) }

    var reloadJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun reloadContents(resetDrafts: Boolean = true) {
        if (isMountedToPc) {
            loading = false
            return
        }
        reloadJob?.cancel()
        reloadJob = scope.launch {
            loading = true
            try {
                val loaded = VentoyImageBuilder.inspectDriveContents(context, ventoyFile.path)
                contents = loaded
                if (loaded != null && resetDrafts) {
                    mgrExp = loaded.savedExperience
                    mgrWinUtil = loaded.savedWinUtil
                    mgrThemeId = loaded.menuConfig.themeId
                    mgrMenuTimeout = loaded.menuConfig.menuTimeoutSec
                    mgrDisplayMode = loaded.menuConfig.displayMode
                    mgrGfxMode = loaded.menuConfig.gfxMode
                    mgrDefaultImage = loaded.menuConfig.defaultImagePath
                }
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(opBusy) {
        onBusyChanged(opBusy)
    }

    LaunchedEffect(defaultDir, mgrPackReloadNonce) {
        val loaded = DriverPackManager.listPacks(defaultDir)
        mgrSavedPacks = loaded
        val validDirs = loaded.map { it.dirPath }.toSet()
        mgrSelectedPackDirs = mgrSelectedPackDirs.intersect(validDirs)
    }

    LaunchedEffect(ventoyFile.path, isMountedToPc) {
        reloadContents()
    }

    Dialog(
        onDismissRequest = { if (!opBusy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = PocketColors.bgCanvas
        ) {
            PocketAnimatedScreenContent(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                PocketScreenTopBar(
                    title = "Multi-Boot Manager",
                    subtitle = ventoyFile.name,
                    icon = Icons.Rounded.Layers,
                    iconTint = PocketColors.violet,
                    iconBg = PocketColors.violetBg,
                    onBack = { if (!opBusy) onDismiss() },
                    backEnabled = !opBusy,
                    trailing = if (!isMountedToPc && !opBusy) {
                        {
                            IconButton(onClick = { reloadContents() }) {
                                Icon(Icons.Rounded.Refresh, "Refresh", tint = PocketColors.textSecondary)
                            }
                        }
                    } else null
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {

            if (isMountedToPc) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PocketColors.warningBg,
                    border = BorderStroke(1.dp, PocketColors.warning)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.WarningAmber, null, tint = PocketColors.warning, modifier = Modifier.size(20.dp))
                            Text("Drive Currently Mounted to PC", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                        }
                        Text(
                            "Unmount this Multi-Boot drive before adding or removing ISOs on your phone to prevent filesystem corruption.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketColors.textSecondary
                        )
                        Button(
                            onClick = onUnmountFirst,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PocketColors.danger, contentColor = PocketColors.onDanger)
                        ) {
                            Icon(Icons.Rounded.Eject, null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Unmount Drive Now", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else if (opBusy) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PocketColors.surfaceInput,
                    border = BorderStroke(1.dp, PocketColors.accent)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(opProgress.stage, style = MaterialTheme.typography.titleMedium, color = PocketColors.textPrimary)
                        if (opProgress.detail.isNotBlank()) {
                            Text(opProgress.detail, style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                        }
                        if (opProgress.isIndeterminate) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)),
                                color = PocketColors.accent,
                                trackColor = PocketColors.surfaceSubtle
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { opProgress.progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)),
                                color = PocketColors.accent,
                                trackColor = PocketColors.surfaceSubtle
                            )
                        }
                    }
                }
            } else if (loading) {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(color = PocketColors.accent)
                        Text("Inspecting Multi-Boot partition…", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                    }
                }
            } else {
                val c = contents
                if (c == null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = PocketColors.dangerBg,
                        border = BorderStroke(1.dp, PocketColors.danger)
                    ) {
                        Text(
                            "Could not mount Multi-Boot Partition 1. Check Root & Filesystems in Pre-Flight Diagnostics.",
                            modifier = Modifier.padding(14.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketColors.textPrimary
                        )
                    }
                } else {
                val usedBytes = (c.totalBytes - c.freeBytes).coerceAtLeast(0L)
                val usedRatio = if (c.totalBytes > 0L) (usedBytes.toFloat() / c.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

                // Storage & Partition Info Card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PocketColors.surfaceInput,
                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${c.info.scheme.label} · ${c.fsType}", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                            Text("${UsbGadgetEngine.formatBytes(c.freeBytes)} free", style = MaterialTheme.typography.labelMedium, color = PocketColors.success)
                        }
                        LinearProgressIndicator(
                            progress = { usedRatio },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                            color = PocketColors.accent,
                            trackColor = PocketColors.surfaceSubtle
                        )
                        Text(
                            "Used ${UsbGadgetEngine.formatBytes(usedBytes)} of ${UsbGadgetEngine.formatBytes(c.totalBytes)} · ${c.files.size} bootable file(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketColors.textSecondary
                        )
                    }
                }

                PocketSegmentedControl(
                    options = listOf(0, 1, 2),
                    selected = mgrActiveTab,
                    labelFor = { idx ->
                        when (idx) {
                            0 -> "ISOs (${c.files.size})"
                            1 -> "Boot & Tweaks"
                            else -> "Tools"
                        }
                    },
                    onSelect = { mgrActiveTab = it }
                )

                AnimatedContent(
                    targetState = mgrActiveTab,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "ventoyMgrTab"
                ) { activeMgrTab ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (activeMgrTab == 2) {
                    PocketSectionHeader("Maintenance & Engine")
                    PocketGroupedCard {
                        Row(
                            modifier = Modifier.fillMaxWidth().bounceClick(enabled = assetInfo.ready && !opBusy) {
                                scope.launch {
                                    opBusy = true
                                    try {
                                        opProgress = WindowsBuildProgress("Updating Multi-Boot bootloader…", "Writing Engine v${assetInfo.version} (ISOs kept)", 0.5f, true)
                                        val res = VentoyImageBuilder.upgradeVentoyBootloader(context, ventoyFile.path)
                                        onMessage(res.userMessage, !res.success)
                                    } finally {
                                        opBusy = false
                                    }
                                }
                            }.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.SystemUpdateAlt, null, tint = if (assetInfo.ready) PocketColors.accentSoft else PocketColors.textMuted, modifier = Modifier.size(20.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (assetInfo.ready) "Sync Bootloader v${assetInfo.version}" else "Sync Bootloader (Engine Missing)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (assetInfo.ready) PocketColors.textPrimary else PocketColors.textMuted
                                )
                                Text(
                                    if (assetInfo.ready) "Non-destructively updates Multi-Boot boot files while keeping all ISOs" else "Open Settings → Multi-Boot Engine to download it first",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PocketColors.textSecondary
                                )
                            }
                        }
                        PocketHairlineDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth().bounceClick {
                                scope.launch {
                                    opBusy = true
                                    try {
                                        opProgress = WindowsBuildProgress("Reclaiming free space…", "Zeroing deleted blocks & punching sparse holes", 0.3f, true)
                                        val res = VentoyImageBuilder.reclaimSparseSpace(context, ventoyFile.path) { opProgress = it }
                                        onMessage(res.userMessage, !res.success)
                                        if (res.success) onLibraryChanged()
                                        reloadContents(resetDrafts = false)
                                    } finally {
                                        opBusy = false
                                    }
                                }
                            }.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.CleaningServices, null, tint = PocketColors.success, modifier = Modifier.size(20.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Reclaim Sparse Space", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                                Text("Shrinks phone disk usage after removing ISOs", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                            }
                        }
                        PocketHairlineDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth().bounceClick { showResizeDialog = true }.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.AspectRatio, null, tint = PocketColors.accentSoft, modifier = Modifier.size(20.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Resize Drive Capacity", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                                Text("Non-destructively expand virtual drive size up to 128 GB", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                            }
                        }
                    }
                }

                if (activeMgrTab == 0) {
                Button(
                    onClick = { showAddIsoPicker = true },
                    modifier = Modifier.fillMaxWidth().height(PocketTokens.PrimaryButtonHeight),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add ISO to Drive", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }

                PocketSectionHeader("ISOs Inside This Drive", trailing = "${c.files.size}")
                if (c.files.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = PocketColors.surfaceInput,
                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Info, null, tint = PocketColors.accentSoft, modifier = Modifier.size(18.dp))
                            Text("No ISOs inside yet. Tap 'Add ISO to Drive' above to add Windows 11, Linux, or rescue ISOs.", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val hasDriveTweaks = c.savedExperience.hasAnyActive() || c.savedWinUtil.hasAnyActive()
                        c.files.forEach { item ->
                            val isWinIso = IsoInspector.quickGuessByName(item.name) == IsoOsType.WINDOWS
                            val winKind = if (isWinIso) WindowsCustomizationEngine.detectWindowsOsKind(item.name) else WindowsOsKind.UNKNOWN
                            val eligible = VentoyImageBuilder.isWindowsDesktopAutoInstallEligible(item.name)
                            val linuxPersistEligible = VentoyPersistenceHelper.isLinuxPersistenceEligible(item.name)
                            val isoArch = if (isWinIso) WindowsCustomizationEngine.detectProcessorArchitecture(item.name) else ""
                            val normRel = VentoyImageBuilder.normalizeVentoyRelPath(item.relativePath)
                            val tweaksOnForIso = eligible && normRel !in c.excludedAutoInstallIsos
                            val assignedProfiles = if (!tweaksOnForIso) emptyList() else c.isoProfileIds[normRel].orEmpty().ifEmpty { listOf(VentoyImageBuilder.PROFILE_ID_DEFAULT) }
                            val aliasText = c.menuConfig.menuAliases[normRel].orEmpty()
                            val persEntry = c.persistenceEntries.firstOrNull { it.imagePath.equals(normRel, ignoreCase = true) }
                            val metaSubtitle = buildString {
                                if (aliasText.isNotBlank()) {
                                    append(item.name)
                                    append(" · ")
                                }
                                append(UsbGadgetEngine.formatBytes(item.sizeBytes))
                                if (eligible) {
                                    append(" · ")
                                    append(winKind.label)
                                    append(" · ")
                                    append(isoArch)
                                } else if (isWinIso) {
                                    append(" · ")
                                    append(winKind.label)
                                    append(" (Stock only)")
                                } else if (persEntry != null) {
                                    append(" · Persist ")
                                    append(if (persEntry.sizeBytes > 0L) UsbGadgetEngine.formatBytes(persEntry.sizeBytes) else persEntry.styleLabel)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = PocketColors.surfaceInput,
                                border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PocketOsIcon(
                                        osType = IsoInspector.quickGuessByName(item.name),
                                        fileName = item.name,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = aliasText.ifBlank { item.name },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = PocketColors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(metaSubtitle, style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (eligible) {
                                        val activePill = assignedProfiles.isNotEmpty() && (assignedProfiles.any { it != VentoyImageBuilder.PROFILE_ID_DEFAULT } || hasDriveTweaks)
                                        val pillText = when (assignedProfiles.size) {
                                            0 -> "Stock"
                                            1 -> if (assignedProfiles.first() == VentoyImageBuilder.PROFILE_ID_DEFAULT) {
                                                if (hasDriveTweaks) "Tweaks" else "Stock"
                                            } else VentoyImageBuilder.profileDisplayLabel(assignedProfiles.first()).take(10)
                                            else -> "${assignedProfiles.size} Profiles"
                                        }
                                        Surface(
                                            modifier = Modifier.bounceClick { profileEditTarget = item },
                                            shape = RoundedCornerShape(8.dp),
                                            color = when {
                                                activePill -> PocketColors.accentBg
                                                tweaksOnForIso -> PocketColors.surfaceSubtle
                                                else -> PocketColors.surfaceCard
                                            },
                                            border = BorderStroke(
                                                0.75.dp,
                                                if (activePill) PocketColors.accent else PocketColors.border
                                            )
                                        ) {
                                            Text(
                                                text = pillText,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = when {
                                                    activePill -> PocketColors.accentSoft
                                                    tweaksOnForIso -> PocketColors.textPrimary
                                                    else -> PocketColors.textMuted
                                                }
                                            )
                                        }
                                    } else if (linuxPersistEligible) {
                                        val hasPers = persEntry != null
                                        Surface(
                                            modifier = Modifier.bounceClick { persistenceEditTarget = item },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (hasPers) PocketColors.successBg else PocketColors.surfaceCard,
                                            border = BorderStroke(0.75.dp, if (hasPers) PocketColors.success else PocketColors.border)
                                        ) {
                                            Text(
                                                text = if (hasPers) "Persist" else "+ Persist",
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (hasPers) PocketColors.success else PocketColors.textSecondary
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { aliasEditTarget = item },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(Icons.Rounded.Edit, "Boot menu alias", tint = PocketColors.textSecondary, modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = { pendingRemoveIso = item },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, "Remove", tint = PocketColors.danger, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                }

                if (activeMgrTab == 1) {
                PocketSectionHeader("Windows 11 Quick Bypasses")
                PocketGroupedCard {
                    PocketToggleRow(
                        title = "Win 11 TPM / Secure Boot Bypass",
                        subtitle = "Skips Win 11 TPM, Secure Boot & RAM checks",
                        checked = c.win11BypassCheck,
                        onCheckedChange = { newVal ->
                            scope.launch {
                                opBusy = true
                                try {
                                    opProgress = WindowsBuildProgress("Updating boot config…", "", 0.5f, true)
                                    val res = VentoyImageBuilder.updateVentoyJson(context, ventoyFile.path, newVal, c.win11BypassNro)
                                    onMessage(res.userMessage, !res.success)
                                    if (res.success) {
                                        contents = contents?.copy(win11BypassCheck = newVal)
                                        mgrExp = mgrExp.copy(bypassRequirements = newVal)
                                    }
                                } finally {
                                    opBusy = false
                                }
                            }
                        },
                        activeColor = PocketColors.success
                    )
                    PocketHairlineDivider()
                    PocketToggleRow(
                        title = "Win 11 Offline Account Bypass (NRO)",
                        subtitle = "Enables offline local account during Win 11 OOBE",
                        checked = c.win11BypassNro,
                        onCheckedChange = { newVal ->
                            scope.launch {
                                opBusy = true
                                try {
                                    opProgress = WindowsBuildProgress("Updating boot config…", "", 0.5f, true)
                                    val res = VentoyImageBuilder.updateVentoyJson(context, ventoyFile.path, c.win11BypassCheck, newVal)
                                    onMessage(res.userMessage, !res.success)
                                    if (res.success) {
                                        contents = contents?.copy(win11BypassNro = newVal)
                                        mgrExp = mgrExp.copy(bypassMicrosoftAccount = newVal)
                                    }
                                } finally {
                                    opBusy = false
                                }
                            }
                        },
                        activeColor = PocketColors.success
                    )
                }

                // Boot Menu Theme & Timeout Card (Feature 2.2)
                Surface(
                    modifier = Modifier.fillMaxWidth().bounceClick { showMenuAppearancePanel = !showMenuAppearancePanel },
                    shape = RoundedCornerShape(12.dp),
                    color = PocketColors.surfaceInput,
                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Palette, null, tint = PocketColors.infoBlue, modifier = Modifier.size(19.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Boot Menu Theme & Timeout", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                            Text(
                                "${MultiBootThemePreset.fromId(mgrThemeId).label} · ${if (mgrMenuTimeout > 0) "${mgrMenuTimeout}s timeout" else "No auto-boot timeout"} · ${c.menuConfig.menuAliases.size} alias(es)",
                                fontSize = 11.sp,
                                color = PocketColors.textSecondary
                            )
                        }
                        Text(if (showMenuAppearancePanel) "Hide" else "Edit", style = MaterialTheme.typography.labelSmall, color = PocketColors.accentSoft)
                    }
                }
                if (showMenuAppearancePanel) {
                    Surface(shape = RoundedCornerShape(12.dp), color = PocketColors.surfaceInput, border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                            Text("Visual Theme Studio", style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary)
                            MultiBootThemePreset.entries.chunked(2).forEach { pair ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    pair.forEach { preset ->
                                        val sel = mgrThemeId == preset.id
                                        val bgC = Color(android.graphics.Color.parseColor(preset.bgHex))
                                        val accC = Color(android.graphics.Color.parseColor(preset.accentHex))
                                        val fgC = Color(android.graphics.Color.parseColor(preset.fgHex))
                                        Surface(
                                            modifier = Modifier.weight(1f).bounceClick { mgrThemeId = preset.id },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (sel) PocketColors.accentBg else PocketColors.surfaceCard,
                                            border = BorderStroke(if (sel) 1.5.dp else 0.5.dp, if (sel) PocketColors.accent else PocketColors.border)
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Canvas(modifier = Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(6.dp))) {
                                                    drawRect(color = bgC)
                                                    drawRoundRect(color = accC, topLeft = Offset(size.width * 0.22f, size.height * 0.14f), size = Size(size.width * 0.56f, 4.dp.toPx()), cornerRadius = CornerRadius(2.dp.toPx()))
                                                    drawRoundRect(color = accC.copy(alpha = 0.28f), topLeft = Offset(size.width * 0.10f, size.height * 0.36f), size = Size(size.width * 0.80f, 9.dp.toPx()), cornerRadius = CornerRadius(3.dp.toPx()))
                                                    drawRoundRect(color = accC, topLeft = Offset(size.width * 0.14f, size.height * 0.43f), size = Size(size.width * 0.42f, 3.dp.toPx()), cornerRadius = CornerRadius(2.dp.toPx()))
                                                    drawRoundRect(color = fgC.copy(alpha = 0.55f), topLeft = Offset(size.width * 0.14f, size.height * 0.67f), size = Size(size.width * 0.52f, 3.dp.toPx()), cornerRadius = CornerRadius(2.dp.toPx()))
                                                    drawRoundRect(color = fgC.copy(alpha = 0.3f), topLeft = Offset(size.width * 0.25f, size.height * 0.84f), size = Size(size.width * 0.50f, 2.dp.toPx()), cornerRadius = CornerRadius(1.dp.toPx()))
                                                }
                                                Text(
                                                    preset.label,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (sel) PocketColors.accentSoft else PocketColors.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(modifier = Modifier.weight(0.9f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text("Display Mode", style = MaterialTheme.typography.labelSmall, color = PocketColors.textSecondary)
                                    PocketSegmentedControl(
                                        options = VentoyThemeCatalog.VALID_DISPLAY_MODES,
                                        selected = mgrDisplayMode,
                                        labelFor = { it },
                                        onSelect = { mgrDisplayMode = it }
                                    )
                                }
                                Column(modifier = Modifier.weight(1.3f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text("Resolution", style = MaterialTheme.typography.labelSmall, color = PocketColors.textSecondary)
                                    PocketSegmentedControl(
                                        options = listOf("auto", "1920x1080", "1280x720", "1024x768", "max"),
                                        selected = if (mgrGfxMode in VentoyThemeCatalog.VALID_GFX_MODES) mgrGfxMode else "auto",
                                        labelFor = { when (it) { "auto" -> "Auto"; "1920x1080" -> "1080p"; "1280x720" -> "720p"; "1024x768" -> "XGA"; else -> "Max" } },
                                        onSelect = { mgrGfxMode = it }
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Boot Menu Timeout", style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary)
                                    Text(if (mgrMenuTimeout <= 0) "Off (Manual)" else "${mgrMenuTimeout}s", style = PocketColors.monoStyle, color = PocketColors.accentSoft)
                                }
                                Slider(
                                    value = mgrMenuTimeout.coerceIn(0, 120).toFloat(),
                                    onValueChange = { mgrMenuTimeout = (it / 5f).roundToInt() * 5 },
                                    valueRange = 0f..120f,
                                    steps = 23,
                                    colors = SliderDefaults.colors(thumbColor = PocketColors.accent, activeTrackColor = PocketColors.accent)
                                )
                            }

                            // Live PC Boot Menu Preview
                            run {
                                val previewTheme = MultiBootThemePreset.fromId(mgrThemeId)
                                val bgCol = runCatching { androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(previewTheme.bgHex)) }.getOrDefault(PocketColors.bgCanvas)
                                val accCol = runCatching { androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(previewTheme.accentHex)) }.getOrDefault(PocketColors.accent)
                                val txtCol = runCatching { androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(previewTheme.fgHex)) }.getOrDefault(PocketColors.textPrimary)
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(PocketTokens.InnerCardRadius),
                                    color = bgCol,
                                    border = BorderStroke(PocketTokens.CardBorderWidth, accCol.copy(alpha = 0.55f))
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("Boot Menu Preview · ${previewTheme.label}", style = MaterialTheme.typography.labelSmall, color = accCol)
                                            Text("$mgrDisplayMode · ${if (mgrGfxMode == "auto") "Auto" else mgrGfxMode}", style = PocketColors.monoStyle, color = txtCol.copy(alpha = 0.65f))
                                        }
                                        val sampleItems = c.files.take(3)
                                        if (sampleItems.isEmpty()) {
                                            Text("▸ Windows 11 Setup.iso", style = PocketColors.monoStyle, color = accCol)
                                            Text("  Ubuntu Desktop.iso", style = PocketColors.monoStyle, color = txtCol.copy(alpha = 0.8f))
                                        } else {
                                            sampleItems.forEachIndexed { idx, iso ->
                                                val norm = VentoyImageBuilder.normalizeVentoyRelPath(iso.relativePath)
                                                val isDef = (mgrDefaultImage.isBlank() && idx == 0) || mgrDefaultImage.equals(norm, ignoreCase = true)
                                                val disp = c.menuConfig.menuAliases[norm]?.takeIf { it.isNotBlank() } ?: iso.name
                                                Text(
                                                    "${if (isDef) "▸ " else "  "}$disp",
                                                    style = PocketColors.monoStyle,
                                                    color = if (isDef) accCol else txtCol.copy(alpha = 0.85f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Text(
                                            if (mgrMenuTimeout > 0) "Auto-boot in ${mgrMenuTimeout}s · Press arrow keys to cancel" else "Manual selection (timeout off)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = txtCol.copy(alpha = 0.55f)
                                        )
                                    }
                                }
                            }

                            if (c.files.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Default Boot ISO", style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary)
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        val isNone = mgrDefaultImage.isBlank()
                                        Surface(
                                            modifier = Modifier.bounceClick { mgrDefaultImage = "" },
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isNone) PocketColors.accentBg else PocketColors.surfaceCard,
                                            border = BorderStroke(0.75.dp, if (isNone) PocketColors.accent else PocketColors.border)
                                        ) {
                                            Text("None (Top)", modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp), fontSize = 11.sp, color = if (isNone) PocketColors.accentSoft else PocketColors.textSecondary)
                                        }
                                        c.files.forEach { isoItem ->
                                            val norm = VentoyImageBuilder.normalizeVentoyRelPath(isoItem.relativePath)
                                            val isSel = mgrDefaultImage.equals(norm, ignoreCase = true)
                                            Surface(
                                                modifier = Modifier.bounceClick { mgrDefaultImage = norm },
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isSel) PocketColors.accentBg else PocketColors.surfaceCard,
                                                border = BorderStroke(0.75.dp, if (isSel) PocketColors.accent else PocketColors.border)
                                            ) {
                                                Text(
                                                    isoItem.name,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp).widthIn(max = 180.dp),
                                                    fontSize = 11.sp,
                                                    color = if (isSel) PocketColors.accentSoft else PocketColors.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    scope.launch {
                                        opBusy = true
                                        try {
                                            opProgress = WindowsBuildProgress("Applying boot menu studio…", MultiBootThemePreset.fromId(mgrThemeId).label, 0.5f, true)
                                            val nextCfg = c.menuConfig.copy(
                                                themeId = mgrThemeId,
                                                menuTimeoutSec = mgrMenuTimeout,
                                                displayMode = mgrDisplayMode,
                                                gfxMode = mgrGfxMode,
                                                defaultImagePath = mgrDefaultImage
                                            )
                                            val existingRels = c.files.map { VentoyImageBuilder.normalizeVentoyRelPath(it.relativePath) }.toSet()
                                            val res = VentoyImageBuilder.updateMenuConfig(context, ventoyFile.path, nextCfg, existingRels)
                                            onMessage(res.userMessage, !res.success)
                                            reloadContents(resetDrafts = false)
                                        } finally {
                                            opBusy = false
                                        }
                                    }
                                },
                                enabled = !opBusy,
                                modifier = Modifier.fillMaxWidth().height(42.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                            ) {
                                Text("Save Boot Menu Studio", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                Surface(modifier = Modifier.fillMaxWidth().bounceClick { showMgrTweaksPanel = !showMgrTweaksPanel }, shape = RoundedCornerShape(12.dp), color = PocketColors.accentBg, border = BorderStroke(0.75.dp, PocketColors.accent)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Windows Experience, System Tweaks & Drivers Injection", style = MaterialTheme.typography.labelLarge, color = PocketColors.accentSoft)
                            Text("Applies per architecture to Windows 10/11 ISOs marked Tweaks (Win 7/Server & Linux untouched)", fontSize = 11.sp, color = PocketColors.textSecondary)
                        }
                        Text(if (showMgrTweaksPanel) "Hide" else "Configure", style = MaterialTheme.typography.labelSmall, color = PocketColors.accentSoft)
                    }
                }
                if (showMgrTweaksPanel) {
                    WindowsTwoPaneCustomizer(
                        osKind = WindowsOsKind.WIN11, arch = "amd64", experience = mgrExp, winUtil = mgrWinUtil, presets = presets,
                        systemTweaksPresets = systemTweaksPresets,
                        systemTweaksSearchHistory = systemTweaksSearchHistory,
                        showCa2023Option = false, showCustomScriptOption = false, defaultBrowseDir = defaultDir,
                        onExperienceChange = { mgrExp = it }, onWinUtilChange = { mgrWinUtil = it },
                        onApplyPreset = { p ->
                            mgrExp = mgrExp.copy(
                                bypassRequirements = p.bypassRequirements,
                                bypassMicrosoftAccount = p.bypassMicrosoftAccount,
                                disableDataCollection = p.disableDataCollection,
                                disableBitLocker = p.disableBitLocker,
                                qolImprovements = p.qolImprovements,
                                disableSponsoredApps = p.disableSponsoredApps,
                                classicContextMenu = false,
                                skipWifiSetup = p.skipWifiSetup,
                                createLocalUser = p.createLocalUser,
                                localUsername = p.localUsername,
                                skipOobe = p.skipOobe,
                                useCa2023Bootloaders = p.useCa2023Bootloaders,
                                applySkuSiPolicy = p.applySkuSiPolicy
                            )
                            mgrWinUtil = WinUtilTweaksConfig.fromJsonString(p.winUtilJson, legacyClassicContextMenu = p.classicContextMenu)
                        },
                        onSavePreset = { n -> onSavePreset(AutounattendPreset(n, PartitionScheme.GPT.name, mgrExp.bypassRequirements, mgrExp.bypassMicrosoftAccount, mgrExp.disableDataCollection, mgrExp.disableBitLocker, mgrExp.disableSponsoredApps, false, mgrExp.skipWifiSetup, mgrExp.createLocalUser, mgrExp.localUsername, mgrExp.skipOobe, mgrExp.qolImprovements, mgrExp.useCa2023Bootloaders, mgrExp.applySkuSiPolicy, mgrWinUtil.toJsonString())) },
                        onDeletePreset = onDeletePreset,
                        onSaveSystemTweaksPreset = onSaveSystemTweaksPreset,
                        onDeleteSystemTweaksPreset = onDeleteSystemTweaksPreset,
                        onUpdateSearchHistory = onUpdateSearchHistory
                    )
                    DriverPackMultiSelectorSection(
                        packs = mgrSavedPacks,
                        selectedPackDirs = mgrSelectedPackDirs,
                        onTogglePack = { dir ->
                            mgrSelectedPackDirs = if (dir in mgrSelectedPackDirs) mgrSelectedPackDirs - dir else mgrSelectedPackDirs + dir
                        },
                        onOpenManager = { showMgrPackManager = true }
                    )
                    Surface(modifier = Modifier.fillMaxWidth().bounceClick { showMgrDriversPicker = true }, shape = RoundedCornerShape(12.dp), color = PocketColors.surfaceInput, border = BorderStroke(0.75.dp, if (mgrDriversDir.isNotBlank()) PocketColors.accent else PocketColors.border)) {
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.FolderOpen, null, tint = PocketColors.accentSoft, modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Inject Drivers Folder (WinPE)", style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary)
                                Text(when { mgrDriversDir.isNotBlank() -> mgrDriversDir.replace("/data/media/0", "/sdcard"); c.hasDriversZip -> "Active (Driver archive ready) · Tap to replace"; else -> "Tap to browse folder" }, fontSize = 11.sp, color = PocketColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (mgrDriversDir.isNotBlank()) {
                                IconButton(onClick = { mgrDriversDir = "" }, modifier = Modifier.size(44.dp)) {
                                    Icon(Icons.Rounded.Close, "Clear selected folder", tint = PocketColors.textMuted, modifier = Modifier.size(15.dp))
                                }
                            } else if (c.hasDriversZip) {
                                TextButton(
                                    onClick = { showConfirmClearDrivers = true },
                                    enabled = !opBusy
                                ) {
                                    Text("Clear", fontSize = 11.sp, color = PocketColors.danger)
                                }
                            } else {
                                Text("Browse", style = MaterialTheme.typography.labelSmall, color = PocketColors.accentSoft)
                            }
                        }
                    }
                    Button(
                        onClick = {
                            if (c.hasDriversZip && mgrSelectedPackDirs.isEmpty() && mgrDriversDir.isBlank()) {
                                showConfirmApplyDriversNotice = true
                            } else {
                                scope.launch {
                                    opBusy = true
                                    try {
                                        opProgress = WindowsBuildProgress("Applying Windows tweaks & drivers…", ventoyFile.name, 0.5f, true)
                                        val res = VentoyImageBuilder.updateVentoyCustomization(
                                            context = context,
                                            ventoyImgPath = ventoyFile.path,
                                            experience = mgrExp,
                                            winUtil = mgrWinUtil,
                                            driversDir = mgrDriversDir.ifBlank { null },
                                            extraDriverPackDirs = mgrSelectedPackDirs.toList().takeIf { it.isNotEmpty() }
                                        )
                                        onMessage(res.userMessage, !res.success)
                                        reloadContents(resetDrafts = false)
                                    } finally {
                                        opBusy = false
                                    }
                                }
                            }
                        },
                        enabled = !opBusy, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                    ) { Text("Apply Tweaks & Drivers to Multi-Boot", fontWeight = FontWeight.SemiBold) }
                }
                }
                }
                }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))
                }
            }
            }
        }
    }

    pendingRemoveIso?.let { target ->
        PocketConfirmDialog(
            title = "Remove ISO from Multi-Boot?",
            message = "Remove ${target.name} (${UsbGadgetEngine.formatBytes(target.sizeBytes)}) from ${ventoyFile.name}? Any associated boot-menu profile or persistence mapping for this ISO will also be cleaned up.",
            confirmLabel = "Remove ISO",
            onDismiss = { pendingRemoveIso = null },
            onConfirm = {
                scope.launch {
                    opBusy = true
                    try {
                        opProgress = WindowsBuildProgress("Removing ISO…", target.name, 0.5f, true)
                        val res = VentoyImageBuilder.removeIsoFromVentoy(context, ventoyFile.path, target.relativePath)
                        onMessage(res.userMessage, !res.success)
                        reloadContents(resetDrafts = false)
                    } finally {
                        opBusy = false
                    }
                }
            }
        )
    }

    if (showAddIsoPicker) {
        val isoCandidates = remember(availableIsos) {
            availableIsos.filter { it.name.endsWith(".iso", true) }
        }
        PocketModalBottomSheet(
            onDismissRequest = { showAddIsoPicker = false },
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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PocketSheetHeader(
                    icon = Icons.Rounded.Add,
                    tint = PocketColors.violet,
                    iconBg = PocketColors.violetBg,
                    title = "Add ISO to Multi-Boot",
                    subtitle = "Choose an ISO from your library"
                )
                    PocketGroupedCard {
                        PocketToggleRow(
                            title = "Move ISO (instead of Copy)",
                            subtitle = "Avoids keeping 2 copies on phone",
                            checked = moveOnAdd,
                            onCheckedChange = { moveOnAdd = it },
                            activeColor = PocketColors.warning
                        )
                    }

                    contents?.let { cNow ->
                        Text(
                            text = "Available inside drive: ${UsbGadgetEngine.formatBytes(cNow.freeBytes)}",
                            fontSize = 11.sp,
                            color = PocketColors.textSecondary
                        )
                    }

                    if (isoCandidates.isEmpty()) {
                        Text(
                            "No .iso files found in Your Drive Files. Tap Browse on Home to add an ISO first.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketColors.textSecondary
                        )
                    } else {
                        val currentDriveFree = contents?.freeBytes ?: -1L
                        val existingByName = contents?.files?.filter { !it.relativePath.trimStart('/').contains('/') }?.associateBy { it.name.lowercase() }.orEmpty()
                        isoCandidates.forEach { iso ->
                            val existingMatch = existingByName[iso.name.lowercase()]
                            val availForThisIso = if (currentDriveFree >= 0L) currentDriveFree + (existingMatch?.sizeBytes ?: 0L) else -1L
                            val isoTooLarge = availForThisIso >= 0L && (iso.sizeBytes + (32L * 1024L * 1024L)) > availForThisIso
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isoTooLarge) {
                                        if (existingMatch != null) {
                                            showAddIsoPicker = false
                                            pendingReplaceIso = iso
                                        } else {
                                            showAddIsoPicker = false
                                            scope.launch {
                                                val doMove = moveOnAdd
                                                moveOnAdd = false
                                                opBusy = true
                                                try {
                                                    opProgress = WindowsBuildProgress("Preparing…", iso.name, 0.03f, true)
                                                    val res = VentoyImageBuilder.addIsoToVentoy(
                                                        context = context,
                                                        ventoyImgPath = ventoyFile.path,
                                                        sourceIsoPath = iso.path,
                                                        moveFile = doMove,
                                                        onProgress = { opProgress = it }
                                                    )
                                                    onMessage(res.userMessage, !res.success)
                                                    if (res.success && doMove) onLibraryChanged()
                                                    reloadContents(resetDrafts = false)
                                                } finally {
                                                    opBusy = false
                                                }
                                            }
                                        }
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isoTooLarge) PocketColors.dangerBg else PocketColors.surfaceInput,
                                border = BorderStroke(PocketTokens.CardBorderWidth, if (isoTooLarge) PocketColors.danger else PocketColors.border)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (isoTooLarge) {
                                        Icon(
                                            Icons.Rounded.ErrorOutline,
                                            null,
                                            tint = PocketColors.danger,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    } else {
                                        PocketOsIcon(
                                            osType = IsoInspector.quickGuessByName(iso.name),
                                            fileName = iso.name,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            iso.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isoTooLarge) PocketColors.textSecondary else PocketColors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (isoTooLarge) {
                                                "${UsbGadgetEngine.formatBytes(iso.sizeBytes)} · Too large (use Resize Drive first)"
                                            } else if (existingMatch != null) {
                                                "${UsbGadgetEngine.formatBytes(iso.sizeBytes)} · Replaces existing ISO"
                                            } else {
                                                UsbGadgetEngine.formatBytes(iso.sizeBytes)
                                            },
                                            fontSize = 11.sp,
                                            color = if (isoTooLarge) PocketColors.danger else PocketColors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showResizeDialog) {
        val liveBytes = contents?.info?.totalBytes?.takeIf { it > 0L } ?: ventoyFile.sizeBytes
        val currentGb = ((liveBytes / (1024L * 1024L * 1024L)).toInt()).coerceAtLeast(1)
        val optionsGb = listOf(16, 32, 64, 128).filter { it > currentGb }
        var targetGb by remember(currentGb) { mutableIntStateOf(optionsGb.firstOrNull() ?: (currentGb + 16).coerceAtMost(128)) }

        AlertDialog(
            onDismissRequest = { showResizeDialog = false },
            containerColor = PocketColors.surfaceCard,
            title = { Text("Resize Multi-Boot Drive", color = PocketColors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Non-destructively expand ${ventoyFile.name} (currently ~${currentGb} GB) while keeping all stored ISOs intact.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketColors.textSecondary
                    )
                    if (optionsGb.isEmpty()) {
                        Text("This drive is already at maximum capacity (128 GB).", style = MaterialTheme.typography.bodySmall, color = PocketColors.warning)
                    } else {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            optionsGb.forEach { gb ->
                                val sel = targetGb == gb
                                Surface(
                                    modifier = Modifier.weight(1f).bounceClick { targetGb = gb },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (sel) PocketColors.accentBg else PocketColors.surfaceInput,
                                    border = BorderStroke(if (sel) 1.5.dp else 0.5.dp, if (sel) PocketColors.accent else PocketColors.border)
                                ) {
                                    Box(modifier = Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                        Text("${gb} GB", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (sel) PocketColors.accentSoft else PocketColors.textPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResizeDialog = false
                        scope.launch {
                            opBusy = true
                            try {
                                opProgress = WindowsBuildProgress("Resizing Multi-Boot drive…", "Expanding to $targetGb GB", 0.1f, true)
                                val res = VentoyImageBuilder.resizeVentoyImage(context, ventoyFile.path, targetGb) { opProgress = it }
                                onMessage(res.userMessage, !res.success)
                                if (res.success) onLibraryChanged()
                                reloadContents(resetDrafts = false)
                            } finally {
                                opBusy = false
                            }
                        }
                    },
                    enabled = optionsGb.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) {
                    Text(if (optionsGb.isEmpty()) "Max Capacity (128 GB)" else "Expand to $targetGb GB", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResizeDialog = false }) {
                    Text("Cancel", color = PocketColors.textSecondary)
                }
            }
        )
    }

    if (showMgrDriversPicker) RootFolderPickerSheet("Select Drivers Folder (WinPE)", "Packed into driver archive for Windows ISOs", mgrDriversDir.ifBlank { defaultDir }, { showMgrDriversPicker = false }) { mgrDriversDir = it; showMgrDriversPicker = false }
    if (showMgrPackManager) {
        DriverPackManagerSheet(
            defaultDir = defaultDir,
            onDismiss = { showMgrPackManager = false },
            onPacksChanged = { mgrPackReloadNonce++ },
            onMessage = onMessage
        )
    }

    // Boot Menu Alias Dialog (Feature 2.2)
    aliasEditTarget?.let { item ->
        val cNow = contents
        val normRel = VentoyImageBuilder.normalizeVentoyRelPath(item.relativePath)
        var aliasInput by remember(item.relativePath) { mutableStateOf(cNow?.menuConfig?.menuAliases?.get(normRel).orEmpty()) }
        AlertDialog(
            onDismissRequest = { aliasEditTarget = null },
            containerColor = PocketColors.surfaceCard,
            title = { Text("Boot Menu Display Name", color = PocketColors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Set a friendly name shown on your PC's Multi-Boot menu for ${item.name} (leave blank to use filename).",
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketColors.textSecondary
                    )
                    OutlinedTextField(
                        value = aliasInput,
                        onValueChange = { aliasInput = it.take(80) },
                        label = { Text("Menu Alias") },
                        placeholder = { Text("e.g., Windows 11 Pro (Clean)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetItem = item
                        val newAlias = aliasInput.trim()
                        aliasEditTarget = null
                        if (cNow != null) {
                            scope.launch {
                                opBusy = true
                                try {
                                    opProgress = WindowsBuildProgress("Saving boot alias…", targetItem.name, 0.5f, true)
                                    val nextAliases = cNow.menuConfig.menuAliases.toMutableMap().apply {
                                        if (newAlias.isEmpty()) remove(normRel) else put(normRel, newAlias)
                                    }
                                    val existingRels = cNow.files.map { VentoyImageBuilder.normalizeVentoyRelPath(it.relativePath) }.toSet()
                                    val res = VentoyImageBuilder.updateMenuConfig(
                                        context,
                                        ventoyFile.path,
                                        cNow.menuConfig.copy(menuAliases = nextAliases),
                                        existingRels
                                    )
                                    onMessage(res.userMessage, !res.success)
                                } finally {
                                    opBusy = false
                                }
                                reloadContents(resetDrafts = false)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) { Text("Save", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { aliasEditTarget = null }) { Text("Cancel", color = PocketColors.textSecondary) }
            }
        )
    }

    // Per-ISO Multi-Template Tweak Profile Picker Dialog (Feature 2.3)
    profileEditTarget?.let { item ->
        val cNow = contents
        val normRel = VentoyImageBuilder.normalizeVentoyRelPath(item.relativePath)
        val initialSelected = remember(item.relativePath, cNow) {
            if (cNow == null || normRel in cNow.excludedAutoInstallIsos) emptySet()
            else cNow.isoProfileIds[normRel].orEmpty().ifEmpty { listOf(VentoyImageBuilder.PROFILE_ID_DEFAULT) }.toSet()
        }
        var selectedIds by remember(item.relativePath) { mutableStateOf(initialSelected) }
        val builtInProfiles = listOf(
            VentoyImageBuilder.PROFILE_ID_DEFAULT to "Drive Default (uses your configured drive tweaks)",
            VentoyImageBuilder.PROFILE_ID_STANDARD to "Standard Preset (balanced privacy & clean UI)",
            VentoyImageBuilder.PROFILE_ID_MINIMAL to "Minimal Preset (lightweight safe tweaks)",
            VentoyImageBuilder.PROFILE_ID_ADVANCED to "Advanced Preset (deep debloat & services)",
            VentoyImageBuilder.PROFILE_ID_DESKTOP to "Desktop Preset (performance & power plan)",
            VentoyImageBuilder.PROFILE_ID_LAPTOP to "Laptop Preset (battery-friendly defaults)"
        )
        val customMap = remember(systemTweaksPresets) {
            systemTweaksPresets.associate { "custom:${it.name}" to it.tweaksJson }
        }

        AlertDialog(
            onDismissRequest = { profileEditTarget = null },
            containerColor = PocketColors.surfaceCard,
            title = { Text("Boot-Menu Tweak Profiles", color = PocketColors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Pick 0 profiles for Stock install, 1 for auto-apply, or 2+ to choose the tweak profile right at your PC boot menu for ${item.name}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketColors.textSecondary
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth().bounceClick { selectedIds = emptySet() },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selectedIds.isEmpty()) PocketColors.warningBg else PocketColors.surfaceInput,
                        border = BorderStroke(if (selectedIds.isEmpty()) 1.25.dp else 0.5.dp, if (selectedIds.isEmpty()) PocketColors.warning else PocketColors.border)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(if (selectedIds.isEmpty()) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, null, tint = if (selectedIds.isEmpty()) PocketColors.warning else PocketColors.textMuted, modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Stock (No Auto-Unattend)", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                                Text("Boot untouched ISO without injecting scripts", fontSize = 11.sp, color = PocketColors.textSecondary)
                            }
                        }
                    }
                    builtInProfiles.forEach { (pid, desc) ->
                        val checked = pid in selectedIds
                        Surface(
                            modifier = Modifier.fillMaxWidth().bounceClick {
                                selectedIds = if (checked) selectedIds - pid else selectedIds + pid
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (checked) PocketColors.accentBg else PocketColors.surfaceInput,
                            border = BorderStroke(if (checked) 1.25.dp else 0.5.dp, if (checked) PocketColors.accent else PocketColors.border)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(if (checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, null, tint = if (checked) PocketColors.accent else PocketColors.textMuted, modifier = Modifier.size(18.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(VentoyImageBuilder.profileDisplayLabel(pid), style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                                    Text(desc, fontSize = 11.sp, color = PocketColors.textSecondary)
                                }
                            }
                        }
                    }
                    systemTweaksPresets.forEach { preset ->
                        val pid = "custom:${preset.name}"
                        val checked = pid in selectedIds
                        Surface(
                            modifier = Modifier.fillMaxWidth().bounceClick {
                                selectedIds = if (checked) selectedIds - pid else selectedIds + pid
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (checked) PocketColors.accentBg else PocketColors.surfaceInput,
                            border = BorderStroke(if (checked) 1.25.dp else 0.5.dp, if (checked) PocketColors.accent else PocketColors.border)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(if (checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, null, tint = if (checked) PocketColors.accent else PocketColors.textMuted, modifier = Modifier.size(18.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(preset.name, style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                                    Text("Saved System Tweaks preset", fontSize = 11.sp, color = PocketColors.textSecondary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetItem = item
                        val chosen = selectedIds.toList()
                        profileEditTarget = null
                        scope.launch {
                            opBusy = true
                            try {
                                opProgress = WindowsBuildProgress("Writing boot templates…", targetItem.name, 0.5f, true)
                                val res = VentoyImageBuilder.setIsoProfileSelection(context, ventoyFile.path, targetItem.relativePath, chosen, customMap)
                                onMessage(res.userMessage, !res.success)
                                reloadContents(resetDrafts = false)
                            } finally {
                                opBusy = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) { Text("Apply (${selectedIds.size})", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { profileEditTarget = null }) { Text("Cancel", color = PocketColors.textSecondary) }
            }
        )
    }

    // Linux Persistence Dialog Inside Multi-Boot (Feature 2.1)
    persistenceEditTarget?.let { item ->
        val cNow = contents
        val normRel = VentoyImageBuilder.normalizeVentoyRelPath(item.relativePath)
        val existingPers = cNow?.persistenceEntries?.firstOrNull { it.imagePath.equals(normRel, ignoreCase = true) }
        val defaultStyle = remember(item.name) { VentoyPersistenceHelper.guessStyleForIso(item.name) }
        var persStyle by remember(item.relativePath) { mutableStateOf(defaultStyle) }
        val existingGb = existingPers?.sizeBytes?.let { (it / (1024L * 1024L * 1024L)).toInt() }
            ?.takeIf { it > 0 }?.let { sz -> listOf(1, 2, 4, 8, 16).minByOrNull { kotlin.math.abs(it - sz) } ?: 4 } ?: 4
        var persSizeGb by remember(item.relativePath) { mutableIntStateOf(existingGb) }
        val isFat32Drive = cNow?.fsType?.contains("FAT", ignoreCase = true) == true
        val persBytes = persSizeGb.toLong() * 1024L * 1024L * 1024L
        val persFreeAvail = (cNow?.freeBytes ?: -1L).let { if (it >= 0L) it + (existingPers?.sizeBytes ?: 0L) else -1L }
        val persTooLargeForDrive = persFreeAvail >= 0L && (persBytes + 64L * 1024L * 1024L) > persFreeAvail
        val persFat32Blocked = isFat32Drive && persSizeGb >= 4

        AlertDialog(
            onDismissRequest = { persistenceEditTarget = null },
            containerColor = PocketColors.surfaceCard,
            title = { Text("Linux Live Persistence", color = PocketColors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Attach an ext4 persistence .dat volume inside Multi-Boot for ${item.name} so installed packages and files survive reboots.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketColors.textSecondary
                    )
                    if (existingPers != null) {
                        Surface(shape = RoundedCornerShape(9.dp), color = PocketColors.successBg, border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.success)) {
                            Text(
                                "Active: ${existingPers.backendPath.substringAfterLast('/')} (${if (existingPers.sizeBytes > 0L) UsbGadgetEngine.formatBytes(existingPers.sizeBytes) else existingPers.styleLabel})",
                                modifier = Modifier.fillMaxWidth().padding(9.dp),
                                fontSize = 11.sp,
                                color = PocketColors.textPrimary
                            )
                        }
                    }
                    Text("Distro Format", style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            LinuxPersistenceStyle.UBUNTU_WRITABLE to "Ubuntu 20+",
                            LinuxPersistenceStyle.CASPER_RW to "Pop! / Legacy",
                            LinuxPersistenceStyle.DEBIAN_KALI to "Debian / Kali"
                        ).forEach { (st, lbl) ->
                            val sel = persStyle == st
                            Surface(
                                modifier = Modifier.weight(1f).bounceClick { persStyle = st },
                                shape = RoundedCornerShape(9.dp),
                                color = if (sel) PocketColors.accentBg else PocketColors.surfaceInput,
                                border = BorderStroke(if (sel) 1.5.dp else 0.5.dp, if (sel) PocketColors.accent else PocketColors.border)
                            ) {
                                Box(modifier = Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                                    Text(lbl, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (sel) PocketColors.accentSoft else PocketColors.textPrimary)
                                }
                            }
                        }
                    }
                    Text("Persistence Size", style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1, 2, 4, 8, 16).forEach { gb ->
                            val sel = persSizeGb == gb
                            Surface(
                                modifier = Modifier.weight(1f).bounceClick { persSizeGb = gb },
                                shape = RoundedCornerShape(9.dp),
                                color = if (sel) PocketColors.accentBg else PocketColors.surfaceInput,
                                border = BorderStroke(if (sel) 1.5.dp else 0.5.dp, if (sel) PocketColors.accent else PocketColors.border)
                            ) {
                                Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                    Text("${gb}G", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (sel) PocketColors.accentSoft else PocketColors.textPrimary)
                                }
                            }
                        }
                    }
                    if (persFat32Blocked) {
                        Text(
                            "FAT32 cannot store files ≥ 4 GB. Pick 1 GB or 2 GB persistence.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketColors.danger
                        )
                    } else if (persTooLargeForDrive) {
                        Text(
                            "Not enough free space inside this Multi-Boot drive for ${persSizeGb} GB persistence.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketColors.danger
                        )
                    }
                    if (existingPers != null) {
                        OutlinedButton(
                            onClick = {
                                val targetItem = item
                                persistenceEditTarget = null
                                pendingRemovePersistence = targetItem
                            },
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                            border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.danger)
                        ) {
                            Text("Remove Existing Persistence", style = MaterialTheme.typography.labelMedium, color = PocketColors.danger)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetItem = item
                        val gb = persSizeGb
                        val st = persStyle
                        persistenceEditTarget = null
                        if (existingPers != null) {
                            pendingReplacePersistence = Triple(targetItem, gb, st)
                        } else {
                            scope.launch {
                                opBusy = true
                                try {
                                    opProgress = WindowsBuildProgress("Creating ${gb} GB persistence…", targetItem.name, 0.2f, true)
                                    val res = VentoyPersistenceHelper.createPersistenceForIso(context, ventoyFile.path, targetItem.relativePath, gb, st) { opProgress = it }
                                    onMessage(res.userMessage, !res.success)
                                    if (res.success) onLibraryChanged()
                                    reloadContents(resetDrafts = false)
                                } finally {
                                    opBusy = false
                                }
                            }
                        }
                    },
                    enabled = !persFat32Blocked && !persTooLargeForDrive,
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) { Text(if (existingPers != null) "Replace (${persSizeGb} GB)" else "Create (${persSizeGb} GB)", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { persistenceEditTarget = null }) { Text("Cancel", color = PocketColors.textSecondary) }
            }
        )
    }

    pendingReplaceIso?.let { iso ->
        PocketConfirmDialog(
            title = "Replace Existing ISO?",
            message = "${iso.name} already exists inside ${ventoyFile.name} and will be overwritten.",
            confirmLabel = "Replace ISO",
            onDismiss = { pendingReplaceIso = null },
            onConfirm = {
                scope.launch {
                    val doMove = moveOnAdd
                    moveOnAdd = false
                    opBusy = true
                    try {
                        opProgress = WindowsBuildProgress("Preparing…", iso.name, 0.03f, true)
                        val res = VentoyImageBuilder.addIsoToVentoy(
                            context = context,
                            ventoyImgPath = ventoyFile.path,
                            sourceIsoPath = iso.path,
                            moveFile = doMove,
                            onProgress = { opProgress = it }
                        )
                        onMessage(res.userMessage, !res.success)
                        if (res.success && doMove) onLibraryChanged()
                        reloadContents(resetDrafts = false)
                    } finally {
                        opBusy = false
                    }
                }
            }
        )
    }

    if (showConfirmApplyDriversNotice) {
        PocketConfirmDialog(
            title = "Keep Existing Driver Archive?",
            message = "No new driver folder or Driver Packs are selected, so applying tweaks will keep the existing WinPE driver bundle as-is. To remove it, tap Clear on the drivers row.",
            confirmLabel = "Apply & Keep Drivers",
            destructive = false,
            onDismiss = { showConfirmApplyDriversNotice = false },
            onConfirm = {
                scope.launch {
                    opBusy = true
                    try {
                        opProgress = WindowsBuildProgress("Applying Windows tweaks & drivers…", ventoyFile.name, 0.5f, true)
                        val res = VentoyImageBuilder.updateVentoyCustomization(
                            context = context,
                            ventoyImgPath = ventoyFile.path,
                            experience = mgrExp,
                            winUtil = mgrWinUtil,
                            driversDir = null,
                            extraDriverPackDirs = null
                        )
                        onMessage(res.userMessage, !res.success)
                        reloadContents(resetDrafts = false)
                    } finally {
                        opBusy = false
                    }
                }
            }
        )
    }

    if (showConfirmClearDrivers) {
        PocketConfirmDialog(
            title = "Clear WinPE Drivers?",
            message = "Remove /ventoy/drivers_inject.zip from ${ventoyFile.name}?",
            confirmLabel = "Clear Drivers",
            onDismiss = { showConfirmClearDrivers = false },
            onConfirm = {
                scope.launch {
                    opBusy = true
                    try {
                        opProgress = WindowsBuildProgress("Removing drivers archive…", ventoyFile.name, 0.5f, true)
                        val res = VentoyImageBuilder.updateVentoyCustomization(context, ventoyFile.path, mgrExp, mgrWinUtil, driversDir = "", extraDriverPackDirs = emptyList())
                        onMessage(if (res.success) "Removed WinPE drivers archive from Multi-Boot drive." else res.userMessage, !res.success)
                        reloadContents(resetDrafts = false)
                    } finally {
                        opBusy = false
                    }
                }
            }
        )
    }

    pendingRemovePersistence?.let { targetItem ->
        PocketConfirmDialog(
            title = "Remove Linux Persistence?",
            message = "Delete the persistence .dat volume for ${targetItem.name}? All saved Linux files and packages inside it will be permanently lost.",
            confirmLabel = "Remove",
            onDismiss = { pendingRemovePersistence = null },
            onConfirm = {
                scope.launch {
                    opBusy = true
                    try {
                        opProgress = WindowsBuildProgress("Removing persistence…", targetItem.name, 0.5f, true)
                        val res = VentoyPersistenceHelper.removePersistenceForIso(context, ventoyFile.path, targetItem.relativePath)
                        onMessage(res.userMessage, !res.success)
                        if (res.success) onLibraryChanged()
                        reloadContents(resetDrafts = false)
                    } finally {
                        opBusy = false
                    }
                }
            }
        )
    }

    pendingReplacePersistence?.let { (targetItem, gb, st) ->
        PocketConfirmDialog(
            title = "Replace Persistence Volume?",
            message = "Replace the existing persistence volume for ${targetItem.name} with a brand-new ${gb} GB volume? Saved Linux data inside the old volume will be wiped.",
            confirmLabel = "Replace (${gb} GB)",
            onDismiss = { pendingReplacePersistence = null },
            onConfirm = {
                scope.launch {
                    opBusy = true
                    try {
                        opProgress = WindowsBuildProgress("Creating ${gb} GB persistence…", targetItem.name, 0.2f, true)
                        val res = VentoyPersistenceHelper.createPersistenceForIso(context, ventoyFile.path, targetItem.relativePath, gb, st) { opProgress = it }
                        onMessage(res.userMessage, !res.success)
                        if (res.success) onLibraryChanged()
                        reloadContents(resetDrafts = false)
                    } finally {
                        opBusy = false
                    }
                }
            }
        )
    }
}
