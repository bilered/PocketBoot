package com.pocketboot.app

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Eject
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Window
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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


@Composable
fun OtgFlasherSheet(
    initialSource: ImageFile?,
    availableImages: List<ImageFile>,
    defaultDir: String,
    presets: List<AutounattendPreset>,
    systemTweaksPresets: List<SystemTweaksPreset>,
    systemTweaksSearchHistory: List<String>,
    isAnyVirtualDriveMounted: Boolean,
    flashing: Boolean,
    progress: WindowsBuildProgress,
    onDismiss: () -> Unit,
    onUnmountAllVirtual: () -> Unit,
    onCancelFlash: () -> Unit,
    onSavePreset: (AutounattendPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    onSaveSystemTweaksPreset: (SystemTweaksPreset) -> Unit,
    onDeleteSystemTweaksPreset: (String) -> Unit,
    onUpdateSearchHistory: (List<String>) -> Unit,
    onStartRawFlash: (OtgFlashConfig) -> Unit,
    onStartWindowsOtgFlash: (WindowsBuildConfig) -> Unit,
    onStartLinuxOtgFlash: (LinuxBuildConfig) -> Unit,
    onStartMultiBootOtgFlash: (VentoyBuildConfig) -> Unit,
    onStartOtgBackup: (OtgBackupConfig) -> Unit = {},
    onMessage: (String, Boolean) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val isoImages = remember(availableImages) { availableImages.filter { it.name.endsWith(".iso", ignoreCase = true) } }
    val defaultInitialSource = initialSource ?: availableImages.firstOrNull()
    var selectedMode by remember(initialSource?.path) {
        mutableStateOf(OtgUsbFlasher.recommendModeForSource(defaultInitialSource))
    }
    var selectedSource by remember(initialSource?.path) {
        mutableStateOf(defaultInitialSource)
    }
    var otgDevices by remember { mutableStateOf<List<OtgUsbDevice>>(emptyList()) }
    var selectedDevice by remember { mutableStateOf<OtgUsbDevice?>(null) }
    var scanning by remember { mutableStateOf(true) }
    var scanNonce by remember { mutableIntStateOf(0) }

    // Raw DD options
    var verifyAfterFlash by remember { mutableStateOf(true) }
    var fullSha256Verify by remember { mutableStateOf(false) }

    // Direct Windows OTG options
    var winScheme by remember { mutableStateOf(PartitionScheme.GPT) }
    var winEditions by remember { mutableStateOf<List<WindowsEditionItem>>(emptyList()) }
    var winSelectedEdIdx by remember { mutableStateOf<Int?>(null) }
    var winTrimToEdition by remember { mutableStateOf(false) }
    var winLoadingEditions by remember { mutableStateOf(false) }
    var winExp by remember { mutableStateOf(WindowsExperienceConfig()) }
    var winTweaksCfg by remember { mutableStateOf(WinUtilTweaksConfig()) }
    var winEiCfgUnlock by remember { mutableStateOf(false) }
    var winVolumeLabel by remember { mutableStateOf("") }
    var winDriversDir by remember { mutableStateOf("") }
    var savedDriverPacks by remember { mutableStateOf<List<DriverPackItem>>(emptyList()) }
    var selectedDriverPackDirs by remember { mutableStateOf<Set<String>>(emptySet()) }
    var driverPackReloadNonce by remember { mutableIntStateOf(0) }
    var showDriversFolderPicker by remember { mutableStateOf(false) }
    var showDriverPackManager by remember { mutableStateOf(false) }

    // Direct Linux OTG options
    var linuxUsbMode by remember { mutableStateOf(LinuxUsbMode.WITH_PERSISTENCE) }
    var linuxWriteMethod by remember { mutableStateOf(LinuxWriteMethod.EXTRACTED_FAT32) }
    var linuxPersistGb by remember { mutableIntStateOf(4) }
    var linuxStyle by remember { mutableStateOf(LinuxPersistenceStyle.UBUNTU_WRITABLE) }
    var linuxVolumeLabel by remember { mutableStateOf("") }
    var linuxIsoHasOver4Gb by remember { mutableStateOf(false) }
    var linuxProbingIso by remember { mutableStateOf(false) }

    // Direct Multi-Boot OTG options
    var mbScheme by remember { mutableStateOf(PartitionScheme.GPT) }
    var mbFs by remember { mutableStateOf(VentoyFilesystem.AUTO) }
    var mbVolumeLabel by remember { mutableStateOf("POCKETBOOT") }
    var mbInitialIso by remember(initialSource?.path) {
        mutableStateOf(initialSource?.takeIf { it.name.endsWith(".iso", ignoreCase = true) })
    }
    var mbMoveInitialIso by remember { mutableStateOf(false) }
    var mbShowTweaks by remember { mutableStateOf(false) }
    var mbExp by remember { mutableStateOf(WindowsExperienceConfig()) }
    var mbTweaksCfg by remember { mutableStateOf(WinUtilTweaksConfig()) }
    var mbDriversDir by remember { mutableStateOf("") }
    var mbSelectedPackDirs by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showMbDriversPicker by remember { mutableStateOf(false) }

    // Confirm Dialog state
    var showConfirmFlashDialog by remember { mutableStateOf(false) }
    var confirmInput by remember { mutableStateOf("") }
    var showSourcePickerDialog by remember { mutableStateOf(false) }
    var showWinEdPickerDialog by remember { mutableStateOf(false) }
    var showMbIsoPickerDialog by remember { mutableStateOf(false) }
    var winCustExpanded by remember { mutableStateOf(false) }
    var backupCompressZst by remember { mutableStateOf(true) }
    var backupComputeSha by remember { mutableStateOf(true) }
    var backupFileName by remember { mutableStateOf("") }
    var backupTargetExists by remember { mutableStateOf(false) }
    var showConfirmBackupOverwrite by remember { mutableStateOf(false) }
    LaunchedEffect(defaultDir, backupFileName) {
        val targetName = backupFileName.trim()
        backupTargetExists = if (targetName.isEmpty()) {
            false
        } else {
            withContext(Dispatchers.IO) {
                UsbGadgetEngine.fileExistsInDir(UsbGadgetEngine.resolveDirectPath(defaultDir).trimEnd('/'), targetName)
            }
        }
    }
    var winManualDriversBytes by remember { mutableStateOf(0L) }
    var mbManualDriversBytes by remember { mutableStateOf(0L) }
    LaunchedEffect(winDriversDir) {
        winManualDriversBytes = if (winDriversDir.isBlank()) 0L else withContext(Dispatchers.IO) {
            runCatching {
                File(UsbGadgetEngine.resolveDirectPath(winDriversDir)).walkTopDown().maxDepth(6).take(5000).filter { it.isFile }.sumOf { it.length() }
            }.getOrDefault(0L)
        }
    }
    LaunchedEffect(mbDriversDir) {
        mbManualDriversBytes = if (mbDriversDir.isBlank()) 0L else withContext(Dispatchers.IO) {
            runCatching {
                File(UsbGadgetEngine.resolveDirectPath(mbDriversDir)).walkTopDown().maxDepth(6).take(5000).filter { it.isFile }.sumOf { it.length() }
            }.getOrDefault(0L)
        }
    }
    var phoneFreeBytes by remember(defaultDir) { mutableStateOf(0L) }
    LaunchedEffect(defaultDir, selectedMode) {
        if (selectedMode == OtgFlashMode.BACKUP_USB) {
            phoneFreeBytes = withContext(Dispatchers.IO) { UsbGadgetEngine.getFreeSpaceBytes(defaultDir) }
        }
    }
    LaunchedEffect(selectedDevice?.devPath, backupCompressZst) {
        selectedDevice?.let { dev ->
            backupFileName = OtgUsbFlasher.deriveBackupFileName(dev, backupCompressZst)
        }
    }

    LaunchedEffect(scanNonce, isAnyVirtualDriveMounted) {
        if (isAnyVirtualDriveMounted) {
            scanning = false
            otgDevices = emptyList()
            selectedDevice = null
            return@LaunchedEffect
        }
        scanning = true
        val found = OtgUsbFlasher.scanUsbOtgDevices()
        otgDevices = found
        selectedDevice = found.firstOrNull { it.devPath == selectedDevice?.devPath } ?: found.firstOrNull()
        scanning = false
    }

    LaunchedEffect(defaultDir, driverPackReloadNonce) {
        val loaded = DriverPackManager.listPacks(defaultDir)
        savedDriverPacks = loaded
        val valid = loaded.map { it.dirPath }.toSet()
        selectedDriverPackDirs = selectedDriverPackDirs.intersect(valid)
        mbSelectedPackDirs = mbSelectedPackDirs.intersect(valid)
    }

    LaunchedEffect(selectedMode, isoImages) {
        if (selectedMode == OtgFlashMode.DIRECT_WINDOWS) {
            val cur = selectedSource
            val curIsWin = cur != null && cur.name.endsWith(".iso", true) && IsoInspector.quickGuessByName(cur.name) == IsoOsType.WINDOWS
            if (!curIsWin) {
                selectedSource = isoImages.firstOrNull { IsoInspector.quickGuessByName(it.name) == IsoOsType.WINDOWS } ?: cur?.takeIf { it.name.endsWith(".iso", true) } ?: isoImages.firstOrNull()
            }
        } else if (selectedMode == OtgFlashMode.DIRECT_LINUX) {
            val cur = selectedSource
            val curIsNonWinIso = cur != null && cur.name.endsWith(".iso", true) && IsoInspector.quickGuessByName(cur.name) != IsoOsType.WINDOWS
            if (!curIsNonWinIso) {
                selectedSource = isoImages.firstOrNull { IsoInspector.quickGuessByName(it.name) != IsoOsType.WINDOWS } ?: cur?.takeIf { it.name.endsWith(".iso", true) } ?: isoImages.firstOrNull()
            }
        }
    }

    val activeSource = selectedSource
    val activeTarget = selectedDevice
    LaunchedEffect(selectedMode, activeSource?.path) {
        if (selectedMode == OtgFlashMode.DIRECT_WINDOWS && activeSource != null && activeSource.name.endsWith(".iso", true)) {
            winLoadingEditions = true
            winSelectedEdIdx = null
            try {
                winEditions = WindowsImageBuilder.inspectWindowsEditions(context, activeSource.path)
            } finally {
                winLoadingEditions = false
            }
        } else {
            winEditions = emptyList()
            winSelectedEdIdx = null
            winLoadingEditions = false
        }
        if (selectedMode == OtgFlashMode.DIRECT_LINUX && activeSource != null && activeSource.name.endsWith(".iso", true)) {
            linuxProbingIso = true
            try {
                val maxF = LinuxImageBuilder.inspectMaxFileBytesInIso(context, activeSource.path)
                linuxIsoHasOver4Gb = maxF > 4_294_967_295L
                if (linuxIsoHasOver4Gb) {
                    linuxWriteMethod = LinuxWriteMethod.HYBRID_DD
                }
                linuxStyle = LinuxImageBuilder.recommendedPersistenceStyle(activeSource.name)
            } finally {
                linuxProbingIso = false
            }
        } else {
            linuxIsoHasOver4Gb = false
            linuxProbingIso = false
        }
    }

    val over2TiB = activeTarget != null && DiskPartitioner.isOverMbrLimit(activeTarget.sizeBytes)
    LaunchedEffect(over2TiB) {
        if (over2TiB) {
            winScheme = PartitionScheme.GPT
            mbScheme = PartitionScheme.GPT
        }
    }

    val maxLinuxPersist = remember(activeTarget?.sizeBytes, activeSource?.sizeBytes) {
        if (activeTarget != null && activeSource != null) {
            DiskPartitioner.maxLinuxPersistenceGb(activeTarget.sizeBytes, activeSource.sizeBytes)
        } else 16
    }
    LaunchedEffect(maxLinuxPersist) {
        if (maxLinuxPersist > 0) {
            linuxPersistGb = linuxPersistGb.coerceIn(1, maxLinuxPersist)
        }
    }

    val isCompressedSrc = activeSource != null && CompressedImageEngine.detectFormat(activeSource.name) != null
    val detectedWinOs = remember(activeSource?.name) {
        if (activeSource != null) WindowsCustomizationEngine.detectWindowsOsKind(activeSource.name) else WindowsOsKind.WIN11
    }
    val detectedWinArch = remember(activeSource?.name) {
        if (activeSource != null) WindowsCustomizationEngine.detectProcessorArchitecture(activeSource.name) else "amd64"
    }

    val winPacksBytes = remember(savedDriverPacks, selectedDriverPackDirs, winManualDriversBytes) {
        savedDriverPacks.filter { it.dirPath in selectedDriverPackDirs }.sumOf { it.sizeBytes } + winManualDriversBytes
    }
    val mbPacksBytes = remember(savedDriverPacks, mbSelectedPackDirs, mbManualDriversBytes) {
        savedDriverPacks.filter { it.dirPath in mbSelectedPackDirs }.sumOf { it.sizeBytes } + mbManualDriversBytes
    }

    val validationError: String? = when (selectedMode) {
        OtgFlashMode.DIRECT_WINDOWS -> when {
            activeTarget == null -> null
            activeSource == null || !activeSource.name.endsWith(".iso", true) -> "Select a Windows .iso file for Direct Windows USB Mode."
            activeTarget.sizeBytes < activeSource.sizeBytes + winPacksBytes + (768L * 1024L * 1024L) ->
                "USB drive (${UsbGadgetEngine.formatBytes(activeTarget.sizeBytes)}) needs at least ${UsbGadgetEngine.formatBytes(activeSource.sizeBytes + winPacksBytes + 768L * 1024L * 1024L)} for ISO + Driver Packs + boot.wim patching."
            else -> null
        }
        OtgFlashMode.DIRECT_LINUX -> when {
            activeTarget == null -> null
            activeSource == null || !activeSource.name.endsWith(".iso", true) -> "Select a Linux or Rescue .iso file."
            activeTarget.sizeBytes < activeSource.sizeBytes + (256L * 1024L * 1024L) ->
                "USB drive (${UsbGadgetEngine.formatBytes(activeTarget.sizeBytes)}) is too small for ${activeSource.name}."
            linuxUsbMode == LinuxUsbMode.WITH_PERSISTENCE && maxLinuxPersist < 1 ->
                "Not enough remaining space on USB drive for a 1 GB persistence partition. Turn off Persistence or use a larger drive."
            else -> null
        }
        OtgFlashMode.DIRECT_MULTIBOOT -> when {
            activeTarget == null -> null
            activeTarget.sizeBytes < (mbInitialIso?.sizeBytes ?: 0L) + mbPacksBytes + (256L * 1024L * 1024L) ->
                "USB drive (${UsbGadgetEngine.formatBytes(activeTarget.sizeBytes)}) is too small for Multi-Boot + selected ISO & Driver Packs."
            else -> null
        }
        OtgFlashMode.RAW_DD -> when {
            activeTarget == null -> null
            activeSource == null -> "Select an image file to flash."
            !isCompressedSrc -> OtgUsbFlasher.validateSourceFitsDevice(activeSource.sizeBytes, activeTarget.sizeBytes)
            else -> null
        }
        OtgFlashMode.BACKUP_USB -> {
            val cleanBackup = backupFileName.trim()
            when {
                activeTarget == null -> null
                cleanBackup.isEmpty() -> "Enter a backup filename."
                cleanBackup.contains("..") || cleanBackup == "." || cleanBackup.contains('/') || cleanBackup.contains('\\') || cleanBackup.any { it.code < 32 || it.code == 127 } ->
                    "Backup filename cannot contain '..', slashes, or control characters."
                phoneFreeBytes > 0L && !backupCompressZst && phoneFreeBytes < activeTarget.sizeBytes + (256L * 1024L * 1024L) ->
                    "Not enough phone storage for uncompressed clone (${UsbGadgetEngine.formatBytes(phoneFreeBytes)} free; enable Zstd compression)."
                else -> null
            }
        }
    }

    val canStartFlash = activeTarget != null && validationError == null &&
        !(selectedMode == OtgFlashMode.DIRECT_WINDOWS && winLoadingEditions) &&
        !(selectedMode == OtgFlashMode.DIRECT_LINUX && linuxProbingIso) &&
        (selectedMode == OtgFlashMode.DIRECT_MULTIBOOT || selectedMode == OtgFlashMode.BACKUP_USB || activeSource != null)

    val modeSummaryForConfirm = when (selectedMode) {
        OtgFlashMode.DIRECT_WINDOWS -> {
            val effSch = if (activeTarget != null) DiskPartitioner.effectiveSchemeForDisk(winScheme, activeTarget.sizeBytes) else winScheme
            val drvs = selectedDriverPackDirs.size + if (winDriversDir.isNotBlank()) 1 else 0
            "Direct Windows (${effSch.label}, NTFS) · ${activeSource?.name ?: ""} · ${winExp.activeCount()} Exp / ${winTweaksCfg.activeCount()} Tweaks" +
                if (drvs > 0) " · $drvs Driver Source(s)" else ""
        }
        OtgFlashMode.DIRECT_LINUX -> {
            val pTxt = if (linuxUsbMode == LinuxUsbMode.WITH_PERSISTENCE) " + $linuxPersistGb GB ${linuxStyle.volumeLabel}" else " (Live only)"
            "Direct Linux (${linuxWriteMethod.title})$pTxt · ${activeSource?.name ?: ""}"
        }
        OtgFlashMode.DIRECT_MULTIBOOT -> {
            val effSch = if (activeTarget != null) DiskPartitioner.effectiveSchemeForDisk(mbScheme, activeTarget.sizeBytes) else mbScheme
            "Direct Multi-Boot (${effSch.label}, ${mbFs.label})" + (mbInitialIso?.let { " + ${it.name}" } ?: " (Empty ready for ISOs)")
        }
        OtgFlashMode.RAW_DD -> "Raw / Stream DD · ${activeSource?.name ?: ""}"
        OtgFlashMode.BACKUP_USB -> "Read-Only USB Backup -> ${backupFileName.ifBlank { "usb_backup" }}"
    }

    Dialog(
        onDismissRequest = { if (!flashing) onDismiss() },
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
                    title = "USB-C OTG Flasher",
                    subtitle = "Direct Windows, Linux, Multi-Boot & Raw DD",
                    icon = Icons.Rounded.Usb,
                    iconTint = PocketColors.warning,
                    iconBg = PocketColors.warningBg,
                    onBack = { if (!flashing) onDismiss() },
                    backEnabled = !flashing,
                    trailing = if (!flashing && !isAnyVirtualDriveMounted) {
                        {
                            IconButton(onClick = { scanNonce++ }) {
                                Icon(Icons.Rounded.Refresh, "Rescan USB-C OTG", tint = PocketColors.textSecondary, modifier = Modifier.size(20.dp))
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

            if (flashing) {
                Surface(shape = RoundedCornerShape(14.dp), color = PocketColors.surfaceInput, border = BorderStroke(1.dp, PocketColors.accent)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(progress.stage, style = MaterialTheme.typography.titleMedium, color = PocketColors.textPrimary)
                        if (progress.detail.isNotBlank()) {
                            Text(progress.detail, style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                        }
                        if (progress.isIndeterminate) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)),
                                color = PocketColors.accent,
                                trackColor = PocketColors.surfaceSubtle
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { progress.progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)),
                                color = PocketColors.accent,
                                trackColor = PocketColors.surfaceSubtle
                            )
                        }
                        val isBackupRunning = selectedMode == OtgFlashMode.BACKUP_USB
                        Text(
                            if (isBackupRunning) "Do not unplug your USB-C pen drive while cloning." else "Do not unplug your USB-C pen drive while flashing.",
                            fontSize = 11.sp,
                            color = PocketColors.warning
                        )
                    }
                }
                val isBackupCancel = selectedMode == OtgFlashMode.BACKUP_USB
                OutlinedButton(
                    onClick = onCancelFlash,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, PocketColors.danger)
                ) {
                    Icon(Icons.Rounded.Close, null, tint = PocketColors.danger, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isBackupCancel) "Cancel Backup" else "Cancel Flash", color = PocketColors.danger, fontWeight = FontWeight.SemiBold)
                }
            } else if (isAnyVirtualDriveMounted) {
                Surface(shape = RoundedCornerShape(12.dp), color = PocketColors.warningBg, border = BorderStroke(1.dp, PocketColors.warning)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.WarningAmber, null, tint = PocketColors.warning, modifier = Modifier.size(19.dp))
                            Text("Virtual PC Drive Currently Active", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                        }
                        Text(
                            "Your phone's USB-C port cannot act as a virtual PC drive and a USB-C OTG Host at the same time. Eject all virtual drives first.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketColors.textSecondary
                        )
                        Button(
                            onClick = onUnmountAllVirtual,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PocketColors.danger, contentColor = PocketColors.onDanger)
                        ) {
                            Icon(Icons.Rounded.Eject, null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Eject Virtual Drive(s)", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                // Step 1: Target Physical USB-C OTG Drive
                PocketSectionHeader("Target USB-C Drive", trailing = if (otgDevices.isEmpty()) "Unplugged" else "${otgDevices.size} found")
                if (scanning) {
                    Surface(shape = RoundedCornerShape(12.dp), color = PocketColors.surfaceInput, border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)) {
                        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = PocketColors.accent)
                            Text("Scanning external USB-C OTG block devices...", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                        }
                    }
                } else if (otgDevices.isEmpty()) {
                    Surface(shape = RoundedCornerShape(12.dp), color = PocketColors.surfaceInput, border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("No external USB-C pen drive detected", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                            Text(
                                "Plug a physical USB pen drive into your phone via a USB-C OTG adapter, then tap Refresh above. Internal UFS/eMMC phone storage and 4Kn enclosures are permanently blocked.",
                                style = MaterialTheme.typography.bodySmall,
                                color = PocketColors.textSecondary
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        otgDevices.forEach { dev ->
                            val sel = selectedDevice?.devPath == dev.devPath
                            Surface(
                                modifier = Modifier.fillMaxWidth().bounceClick { selectedDevice = dev },
                                shape = RoundedCornerShape(12.dp),
                                color = if (sel) PocketColors.accentBg else PocketColors.surfaceInput,
                                border = BorderStroke(if (sel) 1.5.dp else 0.5.dp, if (sel) PocketColors.accent else PocketColors.border)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Rounded.Storage, null, tint = if (sel) PocketColors.accentSoft else PocketColors.textSecondary, modifier = Modifier.size(20.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(dev.displayTitle, style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${dev.devPath} · ${UsbGadgetEngine.formatBytes(dev.sizeBytes)} · ${dev.logicalBlockSize} B verified",
                                            style = PocketColors.monoStyle,
                                            color = PocketColors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(Icons.Rounded.VerifiedUser, null, tint = PocketColors.success, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PocketSectionHeader("Flash Mode", trailing = "0 GB phone storage")
                    PocketSegmentedControl(
                        options = OtgFlashMode.entries.toList(),
                        selected = selectedMode,
                        labelFor = { it.shortLabel },
                        onSelect = { selectedMode = it }
                    )
                    Text(selectedMode.subtitle, style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                }

                if (selectedMode != OtgFlashMode.DIRECT_MULTIBOOT && selectedMode != OtgFlashMode.BACKUP_USB) {
                    val candidates = if (selectedMode == OtgFlashMode.RAW_DD) availableImages else isoImages
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PocketSectionHeader(
                            title = if (selectedMode == OtgFlashMode.RAW_DD) "Source Image" else "Source ISO",
                            trailing = "${candidates.size} available"
                        )
                        if (candidates.isEmpty()) {
                            PocketGroupedCard {
                                Text("No matching files found in Your Drives.", modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                            }
                        } else {
                            val srcSmart = activeSource?.let { PocketSmartIcons.forFile(IsoInspector.quickGuessByName(it.name), it.name) }
                            PocketSourcePickerRow(
                                icon = srcSmart?.icon ?: Icons.Rounded.Album,
                                title = activeSource?.name ?: "Select image...",
                                subtitle = activeSource?.let { "${UsbGadgetEngine.formatBytes(it.sizeBytes)} · ${IsoInspector.quickGuessByName(it.name).badgeLabel}" } ?: "Tap to choose",
                                accentBorder = activeSource != null,
                                iconTint = srcSmart?.tint ?: PocketColors.accentSoft,
                                iconBg = srcSmart?.bg ?: PocketColors.accentBg,
                                onClick = { showSourcePickerDialog = true }
                            )
                            val wrongOsWarn = activeSource?.let { src ->
                                val guess = IsoInspector.quickGuessByName(src.name)
                                when {
                                    selectedMode == OtgFlashMode.DIRECT_WINDOWS && guess != IsoOsType.WINDOWS -> "Selected file looks like ${guess.badgeLabel}, not a Windows ISO."
                                    selectedMode == OtgFlashMode.DIRECT_LINUX && guess == IsoOsType.WINDOWS -> "Selected file looks like a Windows ISO — switch Flash Mode to Windows."
                                    else -> null
                                }
                            }
                            if (wrongOsWarn != null) {
                                Text(wrongOsWarn, style = MaterialTheme.typography.bodySmall, color = PocketColors.warning)
                            }
                        }
                    }
                }

                // Step 4: Mode-Specific Controls (smooth animated mode cross-fade)
                AnimatedContent(
                    targetState = selectedMode,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "otgModeBody"
                ) { modeBranch ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (modeBranch) {
                    OtgFlashMode.DIRECT_WINDOWS -> {
                        PocketSectionHeader("Partition Scheme")
                        PartitionSchemeSelector(selected = winScheme, onSelect = { winScheme = it }, disableMbr = over2TiB)

                        if (winLoadingEditions) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = PocketColors.accent)
                                Text("Inspecting Windows editions...", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                            }
                        } else if (winEditions.isNotEmpty()) {
                            val edLbl = winEditions.firstOrNull { it.index == winSelectedEdIdx }?.name ?: "Ask during Setup"
                            PocketSectionHeader("Windows Edition", trailing = "${winEditions.size} in ISO")
                            PocketSourcePickerRow(
                                icon = Icons.Rounded.Window,
                                title = edLbl,
                                subtitle = if (winSelectedEdIdx == null) "Default official Windows Setup prompt" else "Unattended WinPE pre-select",
                                subtitleMono = false,
                                accentBorder = winSelectedEdIdx != null,
                                onClick = { showWinEdPickerDialog = true }
                            )
                            if (winSelectedEdIdx != null && winEditions.size > 1) {
                                PocketGroupedCard {
                                    PocketToggleRow(
                                        title = "Trim to Selected Edition Only",
                                        subtitle = "Exports only this edition via wimlib (saves ~1.5–2.5 GB)",
                                        checked = winTrimToEdition,
                                        onCheckedChange = { winTrimToEdition = it },
                                        activeColor = PocketColors.success
                                    )
                                }
                            }
                        }

                        val wExpCnt = winExp.activeCount()
                        val wTwkCnt = winTweaksCfg.activeCount()
                        val wDrvCnt = selectedDriverPackDirs.size + if (winDriversDir.isNotBlank()) 1 else 0
                        val wSummary = buildList {
                            if (wExpCnt > 0) add("$wExpCnt ${if (wExpCnt == 1) "bypass" else "bypasses"}")
                            if (wTwkCnt > 0) add("$wTwkCnt ${if (wTwkCnt == 1) "tweak" else "tweaks"}")
                            if (wDrvCnt > 0) add("$wDrvCnt ${if (wDrvCnt == 1) "driver" else "drivers"}")
                            if (winEiCfgUnlock) add("ei.cfg")
                        }.joinToString(" · ").ifBlank { "Stock (no tweaks or drivers)" }

                        CollapsibleWindowsCustomizationCard(
                            summary = wSummary,
                            hasActiveCustomizations = wExpCnt > 0 || wTwkCnt > 0 || wDrvCnt > 0 || winEiCfgUnlock,
                            expanded = winCustExpanded,
                            onToggleExpanded = { winCustExpanded = !winCustExpanded }
                        ) {
                            WindowsTwoPaneCustomizer(
                                osKind = detectedWinOs,
                                arch = detectedWinArch,
                                experience = winExp,
                                winUtil = winTweaksCfg,
                                presets = presets,
                                systemTweaksPresets = systemTweaksPresets,
                                systemTweaksSearchHistory = systemTweaksSearchHistory,
                                showCa2023Option = true,
                                showCustomScriptOption = true,
                                defaultBrowseDir = defaultDir,
                                selectedEditionIndex = winSelectedEdIdx,
                                onExperienceChange = { winExp = it },
                                onWinUtilChange = { winTweaksCfg = it },
                                onApplyPreset = { p ->
                                    winScheme = runCatching { PartitionScheme.valueOf(p.schemeName) }.getOrDefault(winScheme)
                                    winExp = winExp.copy(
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
                                    winTweaksCfg = WinUtilTweaksConfig.fromJsonString(p.winUtilJson, legacyClassicContextMenu = p.classicContextMenu)
                                },
                                onSavePreset = { n -> onSavePreset(AutounattendPreset(n, winScheme.name, winExp.bypassRequirements, winExp.bypassMicrosoftAccount, winExp.disableDataCollection, winExp.disableBitLocker, winExp.disableSponsoredApps, false, winExp.skipWifiSetup, winExp.createLocalUser, winExp.localUsername, winExp.skipOobe, winExp.qolImprovements, winExp.useCa2023Bootloaders, winExp.applySkuSiPolicy, winTweaksCfg.toJsonString())) },
                                onDeletePreset = onDeletePreset,
                                onSaveSystemTweaksPreset = onSaveSystemTweaksPreset,
                                onDeleteSystemTweaksPreset = onDeleteSystemTweaksPreset,
                                onUpdateSearchHistory = onUpdateSearchHistory
                            )
                            PocketGroupedCard {
                                PocketToggleRow(
                                    title = "Unlock All Editions (ei.cfg)",
                                    subtitle = "Bypass OEM motherboard Home key lock",
                                    checked = winEiCfgUnlock,
                                    onCheckedChange = { winEiCfgUnlock = it }
                                )
                            }
                            DriverPackMultiSelectorSection(
                                packs = savedDriverPacks,
                                selectedPackDirs = selectedDriverPackDirs,
                                onTogglePack = { dir -> selectedDriverPackDirs = if (dir in selectedDriverPackDirs) selectedDriverPackDirs - dir else selectedDriverPackDirs + dir },
                                onOpenManager = { showDriverPackManager = true },
                                targetArch = detectedWinArch
                            )
                            Surface(
                                modifier = Modifier.fillMaxWidth().bounceClick { showDriversFolderPicker = true },
                                shape = RoundedCornerShape(12.dp),
                                color = PocketColors.surfaceInput,
                                border = BorderStroke(0.75.dp, if (winDriversDir.isNotBlank()) PocketColors.accent else PocketColors.border)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                    Icon(Icons.Rounded.FolderOpen, null, tint = PocketColors.accentSoft, modifier = Modifier.size(18.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Extra Drivers / Apps Folder (/Drivers)", style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary)
                                        Text(if (winDriversDir.isNotBlank()) winDriversDir.replace("/data/media/0", "/sdcard") else "Optional — tap to browse", fontSize = 11.sp, color = if (winDriversDir.isNotBlank()) PocketColors.accentSoft else PocketColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (winDriversDir.isNotBlank()) {
                                        IconButton(onClick = { winDriversDir = "" }, modifier = Modifier.size(44.dp)) {
                                            Icon(Icons.Rounded.Close, "Clear", tint = PocketColors.textMuted, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = winVolumeLabel,
                            onValueChange = { winVolumeLabel = it.take(32) },
                            label = { Text("USB Volume Label (Optional)") },
                            placeholder = { Text("Auto (e.g., WIN11_USB)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    OtgFlashMode.DIRECT_LINUX -> {
                        if (linuxProbingIso) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = PocketColors.accent)
                                Text("Checking ISO FAT32 compatibility...", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                            }
                        }
                        LinuxPersistenceConfigurator(
                            usbMode = linuxUsbMode,
                            onUsbModeChange = { linuxUsbMode = it },
                            writeMethod = linuxWriteMethod,
                            onWriteMethodChange = { linuxWriteMethod = it },
                            fat32Blocked = linuxIsoHasOver4Gb,
                            persistGb = linuxPersistGb,
                            onPersistGbChange = { linuxPersistGb = it },
                            maxPersistGb = if (activeTarget != null) maxLinuxPersist else null,
                            maxPersistHint = if (activeTarget != null) "Max ${maxLinuxPersist} GB on drive" else "Plug in USB to calc max",
                            style = linuxStyle,
                            onStyleChange = { linuxStyle = it },
                            recommendedStyle = activeSource?.let { LinuxImageBuilder.recommendedPersistenceStyle(it.name) }
                        )
                        if (linuxWriteMethod == LinuxWriteMethod.EXTRACTED_FAT32) {
                            OutlinedTextField(
                                value = linuxVolumeLabel,
                                onValueChange = { linuxVolumeLabel = it.take(11) },
                                label = { Text("FAT32 Volume Label (Optional)") },
                                placeholder = { Text("Auto from ISO") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }

                    OtgFlashMode.DIRECT_MULTIBOOT -> {
                        PocketSectionHeader("Partition Scheme")
                        PartitionSchemeSelector(selected = mbScheme, onSelect = { mbScheme = it }, disableMbr = over2TiB)

                        PocketSectionHeader("ISO Filesystem")
                        VentoyFilesystemSelector(selected = mbFs, onSelect = { mbFs = it })

                        OutlinedTextField(
                            value = mbVolumeLabel,
                            onValueChange = { mbVolumeLabel = it.take(16) },
                            label = { Text("Multi-Boot Partition Label") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        PocketSectionHeader("Initial ISO to Copy", trailing = "Optional")
                        PocketSourcePickerRow(
                            icon = Icons.Rounded.Album,
                            title = mbInitialIso?.name ?: "None (Clean Multi-Boot pen drive)",
                            subtitle = mbInitialIso?.let { UsbGadgetEngine.formatBytes(it.sizeBytes) } ?: "Add ISOs later from PC or phone",
                            subtitleMono = mbInitialIso != null,
                            accentBorder = mbInitialIso != null,
                            onClick = { showMbIsoPickerDialog = true }
                        )

                        if (mbInitialIso != null) {
                            PocketGroupedCard {
                                PocketToggleRow(
                                    title = "Delete source ISO after verified copy",
                                    subtitle = "Frees phone storage once copied to pen drive",
                                    checked = mbMoveInitialIso,
                                    onCheckedChange = { mbMoveInitialIso = it }
                                )
                            }
                        }

                        val mbExpCnt = mbExp.activeCount()
                        val mbTweaksCnt = mbTweaksCfg.activeCount()
                        val mbDrvCnt = mbSelectedPackDirs.size + if (mbDriversDir.isNotBlank()) 1 else 0
                        val mbSummary = buildList {
                            if (mbExpCnt > 0) add("$mbExpCnt ${if (mbExpCnt == 1) "bypass" else "bypasses"}")
                            if (mbTweaksCnt > 0) add("$mbTweaksCnt ${if (mbTweaksCnt == 1) "tweak" else "tweaks"}")
                            if (mbDrvCnt > 0) add("$mbDrvCnt ${if (mbDrvCnt == 1) "driver" else "drivers"}")
                        }.joinToString(" · ").ifBlank { "Optional · Stock (no tweaks)" }

                        CollapsibleWindowsCustomizationCard(
                            title = "Windows Auto-Tweaks & WinPE Drivers",
                            summary = mbSummary,
                            hasActiveCustomizations = mbExpCnt > 0 || mbTweaksCnt > 0 || mbDrvCnt > 0,
                            expanded = mbShowTweaks,
                            onToggleExpanded = { mbShowTweaks = !mbShowTweaks }
                        ) {
                            WindowsTwoPaneCustomizer(
                                osKind = WindowsOsKind.WIN11,
                                arch = "amd64",
                                experience = mbExp,
                                winUtil = mbTweaksCfg,
                                presets = presets,
                                systemTweaksPresets = systemTweaksPresets,
                                systemTweaksSearchHistory = systemTweaksSearchHistory,
                                showCa2023Option = false,
                                showCustomScriptOption = false,
                                defaultBrowseDir = defaultDir,
                                onExperienceChange = { mbExp = it },
                                onWinUtilChange = { mbTweaksCfg = it },
                                onApplyPreset = { p ->
                                    mbExp = mbExp.copy(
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
                                    mbTweaksCfg = WinUtilTweaksConfig.fromJsonString(p.winUtilJson, legacyClassicContextMenu = p.classicContextMenu)
                                },
                                onSavePreset = { n -> onSavePreset(AutounattendPreset(n, mbScheme.name, mbExp.bypassRequirements, mbExp.bypassMicrosoftAccount, mbExp.disableDataCollection, mbExp.disableBitLocker, mbExp.disableSponsoredApps, false, mbExp.skipWifiSetup, mbExp.createLocalUser, mbExp.localUsername, mbExp.skipOobe, mbExp.qolImprovements, mbExp.useCa2023Bootloaders, mbExp.applySkuSiPolicy, mbTweaksCfg.toJsonString())) },
                                onDeletePreset = onDeletePreset,
                                onSaveSystemTweaksPreset = onSaveSystemTweaksPreset,
                                onDeleteSystemTweaksPreset = onDeleteSystemTweaksPreset,
                                onUpdateSearchHistory = onUpdateSearchHistory
                            )
                            DriverPackMultiSelectorSection(
                                packs = savedDriverPacks,
                                selectedPackDirs = mbSelectedPackDirs,
                                onTogglePack = { dir ->
                                    mbSelectedPackDirs = if (dir in mbSelectedPackDirs) mbSelectedPackDirs - dir else mbSelectedPackDirs + dir
                                },
                                onOpenManager = { showDriverPackManager = true }
                            )
                            Surface(
                                modifier = Modifier.fillMaxWidth().bounceClick { showMbDriversPicker = true },
                                shape = RoundedCornerShape(11.dp),
                                color = PocketColors.surfaceInput,
                                border = BorderStroke(PocketTokens.CardBorderWidth, if (mbDriversDir.isNotBlank()) PocketColors.accent else PocketColors.border)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Rounded.FolderOpen, null, tint = PocketColors.accentSoft, modifier = Modifier.size(17.dp))
                                    Text(if (mbDriversDir.isNotBlank()) mbDriversDir.replace("/data/media/0", "/sdcard") else "Extra WinPE Drivers Folder (Optional)", fontSize = 11.5.sp, color = PocketColors.textSecondary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (mbDriversDir.isNotBlank()) {
                                        IconButton(onClick = { mbDriversDir = "" }, modifier = Modifier.size(44.dp)) {
                                            Icon(Icons.Rounded.Close, "Clear", tint = PocketColors.textMuted, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OtgFlashMode.RAW_DD -> {
                        PocketSectionHeader("Verification")
                        PocketGroupedCard {
                            PocketToggleRow(
                                title = "Read-Back Verification (Recommended)",
                                subtitle = "Catches faulty or fake-capacity USB drives immediately",
                                checked = verifyAfterFlash,
                                onCheckedChange = { verifyAfterFlash = it },
                                activeColor = PocketColors.success
                            )
                            if (verifyAfterFlash && !isCompressedSrc) {
                                PocketHairlineDivider()
                                PocketToggleRow(
                                    title = "Full Drive SHA-256 Check",
                                    subtitle = "Off = fast Head 16 MB + Tail 16 MB verification",
                                    checked = fullSha256Verify,
                                    onCheckedChange = { fullSha256Verify = it }
                                )
                            }
                        }
                    }

                    OtgFlashMode.BACKUP_USB -> {
                        PocketSectionHeader(
                            "Backup Output",
                            trailing = if (phoneFreeBytes > 0L) "Phone free: ${UsbGadgetEngine.formatBytes(phoneFreeBytes)}" else ""
                        )
                        OutlinedTextField(
                            value = backupFileName,
                            onValueChange = { raw ->
                                backupFileName = raw.filter { it.code >= 32 && it.code != 127 && it != '/' && it != '\\' }
                            },
                            label = { Text("Backup Filename") },
                            isError = selectedMode == OtgFlashMode.BACKUP_USB && validationError != null && backupFileName.isNotBlank(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        PocketGroupedCard {
                            PocketToggleRow(
                                title = "Compress with Zstd (.img.zst)",
                                subtitle = "Streams through bundled zstd to save 2x–5x phone storage",
                                checked = backupCompressZst,
                                onCheckedChange = { backupCompressZst = it },
                                activeColor = PocketColors.success
                            )
                            PocketHairlineDivider()
                            PocketToggleRow(
                                title = "Compute SHA-256 After Backup",
                                subtitle = "Generates checksum for future verification",
                                checked = backupComputeSha,
                                onCheckedChange = { backupComputeSha = it },
                                activeColor = PocketColors.infoBlue
                            )
                        }
                        Surface(shape = RoundedCornerShape(10.dp), color = PocketColors.successBg, border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.success)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(11.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.VerifiedUser, null, tint = PocketColors.success, modifier = Modifier.size(17.dp))
                                Text("Read-only operation — zero bytes are written to your USB drive.", style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                            }
                        }
                    }
                }
                }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
                }

                if (!flashing && !isAnyVirtualDriveMounted) {
                    val otgFooterText = when {
                        validationError != null -> validationError
                        activeTarget != null -> "Target: ${activeTarget.displayTitle} (${UsbGadgetEngine.formatBytes(activeTarget.sizeBytes)})"
                        else -> "Plug in a USB-C pen drive and tap Refresh above"
                    }
                    PocketStickyBottomBar(
                        summaryText = otgFooterText,
                        summaryTint = if (validationError != null) PocketColors.danger else PocketColors.textSecondary,
                        summaryIcon = if (validationError != null) Icons.Rounded.WarningAmber else Icons.Rounded.Usb
                    ) {
                        val isBackupMode = selectedMode == OtgFlashMode.BACKUP_USB
                        Button(
                            onClick = {
                                if (isBackupMode && activeTarget != null) {
                                    val targetName = backupFileName.trim()
                                    if (backupTargetExists) {
                                        showConfirmBackupOverwrite = true
                                    } else {
                                        onStartOtgBackup(
                                            OtgBackupConfig(
                                                sourceDevice = activeTarget,
                                                outputDir = defaultDir,
                                                outputName = targetName,
                                                compressZst = backupCompressZst,
                                                computeSha256 = backupComputeSha
                                            )
                                        )
                                    }
                                } else {
                                    confirmInput = ""
                                    showConfirmFlashDialog = true
                                }
                            },
                            enabled = canStartFlash,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isBackupMode) PocketColors.accent else PocketColors.danger,
                                contentColor = if (isBackupMode) PocketColors.onAccent else PocketColors.onDanger
                            )
                        ) {
                            if (selectedMode == OtgFlashMode.DIRECT_WINDOWS && winLoadingEditions) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = PocketColors.onDanger)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Inspecting ISO Editions...", fontWeight = FontWeight.SemiBold)
                            } else if (isBackupMode) {
                                Icon(Icons.Rounded.Storage, null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Clone USB Drive to Phone", fontWeight = FontWeight.SemiBold)
                            } else {
                                Icon(Icons.Rounded.WarningAmber, null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Erase & Flash ${selectedMode.title}...", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
            }
        }
    }

    if (showSourcePickerDialog) {
        val candidates = if (selectedMode == OtgFlashMode.RAW_DD) availableImages else isoImages
        AlertDialog(
            onDismissRequest = { showSourcePickerDialog = false },
            containerColor = PocketColors.surfaceCard,
            title = { Text(if (selectedMode == OtgFlashMode.RAW_DD) "Select Source Image" else "Select Source ISO", style = MaterialTheme.typography.titleMedium, color = PocketColors.textPrimary) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    candidates.forEach { img ->
                        val isSel = selectedSource?.path == img.path
                        Surface(
                            modifier = Modifier.fillMaxWidth().bounceClick { selectedSource = img; showSourcePickerDialog = false },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSel) PocketColors.accentBg else PocketColors.surfaceInput,
                            border = BorderStroke(if (isSel) 1.dp else 0.5.dp, if (isSel) PocketColors.accent else PocketColors.border)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(img.name, style = MaterialTheme.typography.labelLarge, color = if (isSel) PocketColors.accentSoft else PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${UsbGadgetEngine.formatBytes(img.sizeBytes)} · ${IsoInspector.quickGuessByName(img.name).badgeLabel}", style = PocketColors.monoStyle, color = PocketColors.textMuted)
                                }
                                if (isSel) Icon(Icons.Rounded.Check, null, tint = PocketColors.accentSoft, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSourcePickerDialog = false }) { Text("Close", color = PocketColors.accentSoft) } }
        )
    }

    if (showWinEdPickerDialog) {
        AlertDialog(
            onDismissRequest = { showWinEdPickerDialog = false },
            containerColor = PocketColors.surfaceCard,
            title = { Text("Pre-Select Windows Edition", style = MaterialTheme.typography.titleMedium, color = PocketColors.textPrimary) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val isAsk = winSelectedEdIdx == null
                    Surface(
                        modifier = Modifier.fillMaxWidth().bounceClick { winSelectedEdIdx = null; showWinEdPickerDialog = false },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isAsk) PocketColors.accentBg else PocketColors.surfaceInput,
                        border = BorderStroke(if (isAsk) 1.dp else 0.5.dp, if (isAsk) PocketColors.accent else PocketColors.border)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Ask during Windows Setup (Default)", style = MaterialTheme.typography.labelLarge, color = if (isAsk) PocketColors.accentSoft else PocketColors.textPrimary)
                            if (isAsk) Icon(Icons.Rounded.Check, null, tint = PocketColors.accentSoft, modifier = Modifier.size(18.dp))
                        }
                    }
                    winEditions.forEach { ed ->
                        val isSel = winSelectedEdIdx == ed.index
                        Surface(
                            modifier = Modifier.fillMaxWidth().bounceClick { winSelectedEdIdx = ed.index; showWinEdPickerDialog = false },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSel) PocketColors.accentBg else PocketColors.surfaceInput,
                            border = BorderStroke(if (isSel) 1.dp else 0.5.dp, if (isSel) PocketColors.accent else PocketColors.border)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(ed.name, style = MaterialTheme.typography.labelLarge, color = if (isSel) PocketColors.accentSoft else PocketColors.textPrimary, modifier = Modifier.weight(1f))
                                if (isSel) Icon(Icons.Rounded.Check, null, tint = PocketColors.accentSoft, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showWinEdPickerDialog = false }) { Text("Close", color = PocketColors.accentSoft) } }
        )
    }

    if (showMbIsoPickerDialog) {
        AlertDialog(
            onDismissRequest = { showMbIsoPickerDialog = false },
            containerColor = PocketColors.surfaceCard,
            title = { Text("Initial ISO to Copy", style = MaterialTheme.typography.titleMedium, color = PocketColors.textPrimary) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val isNone = mbInitialIso == null
                    Surface(
                        modifier = Modifier.fillMaxWidth().bounceClick { mbInitialIso = null; showMbIsoPickerDialog = false },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isNone) PocketColors.accentBg else PocketColors.surfaceInput,
                        border = BorderStroke(if (isNone) 1.dp else 0.5.dp, if (isNone) PocketColors.accent else PocketColors.border)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("None — clean Multi-Boot pen drive only", style = MaterialTheme.typography.labelLarge, color = if (isNone) PocketColors.accentSoft else PocketColors.textPrimary, modifier = Modifier.weight(1f))
                            if (isNone) Icon(Icons.Rounded.Check, null, tint = PocketColors.accentSoft, modifier = Modifier.size(18.dp))
                        }
                    }
                    isoImages.forEach { img ->
                        val isSel = mbInitialIso?.path == img.path
                        Surface(
                            modifier = Modifier.fillMaxWidth().bounceClick {
                                if (mbInitialIso?.path != img.path) mbMoveInitialIso = false
                                mbInitialIso = img
                                showMbIsoPickerDialog = false
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSel) PocketColors.accentBg else PocketColors.surfaceInput,
                            border = BorderStroke(if (isSel) 1.dp else 0.5.dp, if (isSel) PocketColors.accent else PocketColors.border)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(img.name, style = MaterialTheme.typography.labelLarge, color = if (isSel) PocketColors.accentSoft else PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(UsbGadgetEngine.formatBytes(img.sizeBytes), style = PocketColors.monoStyle, color = PocketColors.textMuted)
                                }
                                if (isSel) Icon(Icons.Rounded.Check, null, tint = PocketColors.accentSoft, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMbIsoPickerDialog = false }) { Text("Close", color = PocketColors.accentSoft) } }
        )
    }

    if (showDriversFolderPicker) {
        RootFolderPickerSheet("Select Drivers / Apps Folder", "Files inside will be copied to /Drivers on the USB drive", winDriversDir.ifBlank { defaultDir }, { showDriversFolderPicker = false }) {
            winDriversDir = it
            showDriversFolderPicker = false
        }
    }
    if (showMbDriversPicker) {
        RootFolderPickerSheet("Select WinPE Drivers Folder", "Packed into drivers_inject.zip on the Multi-Boot USB", mbDriversDir.ifBlank { defaultDir }, { showMbDriversPicker = false }) {
            mbDriversDir = it
            showMbDriversPicker = false
        }
    }
    if (showDriverPackManager) {
        DriverPackManagerSheet(
            defaultDir = defaultDir,
            onDismiss = { showDriverPackManager = false },
            onPacksChanged = { driverPackReloadNonce++ },
            onMessage = onMessage
        )
    }

    if (showConfirmBackupOverwrite && activeTarget != null) {
        PocketConfirmDialog(
            title = "Overwrite Existing Backup?",
            message = "\"${backupFileName.trim()}\" already exists in this folder and will be overwritten by the new USB backup.",
            confirmLabel = "Overwrite",
            onDismiss = { showConfirmBackupOverwrite = false },
            onConfirm = {
                onStartOtgBackup(
                    OtgBackupConfig(
                        sourceDevice = activeTarget,
                        outputDir = defaultDir,
                        outputName = backupFileName.trim(),
                        compressZst = backupCompressZst,
                        computeSha256 = backupComputeSha
                    )
                )
            }
        )
    }

    if (showConfirmFlashDialog && activeTarget != null && canStartFlash) {
        val typedOk = confirmInput.trim().equals("FLASH", ignoreCase = true)
        AlertDialog(
            onDismissRequest = { showConfirmFlashDialog = false },
            containerColor = PocketColors.surfaceCard,
            title = { Text("Confirm Destructive Flash", color = PocketColors.danger) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Text(
                        "ALL DATA on this external USB drive will be permanently erased:",
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketColors.textPrimary
                    )
                    Surface(shape = RoundedCornerShape(9.dp), color = PocketColors.dangerBg, border = BorderStroke(0.75.dp, PocketColors.danger)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Target: ${activeTarget.displayTitle}", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                            val devIdMeta = buildString {
                                append(activeTarget.devPath)
                                if (activeTarget.devMajorMinor.isNotBlank()) append(" · dev ${activeTarget.devMajorMinor}")
                                append(" · ${activeTarget.logicalBlockSize} B")
                            }
                            Text("Device: $devIdMeta (${UsbGadgetEngine.formatBytes(activeTarget.sizeBytes)})", style = PocketColors.monoStyle, color = PocketColors.textSecondary)
                            Text("Mode: $modeSummaryForConfirm", style = PocketColors.monoStyle, color = PocketColors.textSecondary)
                        }
                    }
                    OutlinedTextField(
                        value = confirmInput,
                        onValueChange = { confirmInput = it.take(10) },
                        label = { Text("Type FLASH to confirm") },
                        placeholder = { Text("FLASH") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmFlashDialog = false
                        when (selectedMode) {
                            OtgFlashMode.DIRECT_WINDOWS -> {
                                val src = activeSource ?: return@Button
                                onStartWindowsOtgFlash(
                                    WindowsBuildConfig(
                                        isoFile = src,
                                        outputDir = defaultDir,
                                        outputName = activeTarget.displayTitle,
                                        scheme = DiskPartitioner.effectiveSchemeForDisk(winScheme, activeTarget.sizeBytes),
                                        selectedEditionIndex = winSelectedEdIdx,
                                        selectedEditionName = winEditions.firstOrNull { it.index == winSelectedEdIdx }?.name,
                                        trimToSelectedEdition = winTrimToEdition && winSelectedEdIdx != null,
                                        osKind = detectedWinOs,
                                        arch = detectedWinArch,
                                        experience = winExp,
                                        winUtil = winTweaksCfg,
                                        eiCfgUnlock = winEiCfgUnlock,
                                        extraDriversDir = winDriversDir,
                                        extraDriverPackDirs = selectedDriverPackDirs.toList(),
                                        autoMountAfterBuild = false,
                                        volumeLabel = winVolumeLabel.trim(),
                                        directBlockTarget = activeTarget
                                    )
                                )
                            }
                            OtgFlashMode.DIRECT_LINUX -> {
                                val src = activeSource ?: return@Button
                                onStartLinuxOtgFlash(
                                    LinuxBuildConfig(
                                        isoFile = src,
                                        outputDir = defaultDir,
                                        outputName = activeTarget.displayTitle,
                                        usbMode = linuxUsbMode,
                                        writeMethod = if (linuxIsoHasOver4Gb) LinuxWriteMethod.HYBRID_DD else linuxWriteMethod,
                                        scheme = PartitionScheme.MBR,
                                        persistenceGb = linuxPersistGb.coerceIn(1, maxLinuxPersist.coerceAtLeast(1)),
                                        style = linuxStyle,
                                        autoMountAfterBuild = false,
                                        volumeLabel = linuxVolumeLabel.trim(),
                                        directBlockTarget = activeTarget
                                    )
                                )
                            }
                            OtgFlashMode.DIRECT_MULTIBOOT -> {
                                onStartMultiBootOtgFlash(
                                    VentoyBuildConfig(
                                        outputDir = defaultDir,
                                        outputName = activeTarget.displayTitle,
                                        sizeMb = ((activeTarget.sizeBytes / 1_048_576L).coerceIn(512L, 131072L)).toInt(),
                                        scheme = DiskPartitioner.effectiveSchemeForDisk(mbScheme, activeTarget.sizeBytes),
                                        filesystem = mbFs,
                                        win11BypassCheck = mbExp.bypassRequirements,
                                        win11BypassNro = mbExp.bypassMicrosoftAccount,
                                        experience = mbExp,
                                        winUtil = mbTweaksCfg,
                                        driversDir = mbDriversDir,
                                        extraDriverPackDirs = mbSelectedPackDirs.toList(),
                                        initialIsoToAdd = mbInitialIso,
                                        moveInitialIso = mbMoveInitialIso,
                                        autoMountAfterBuild = false,
                                        volumeLabel = mbVolumeLabel.trim().ifBlank { "POCKETBOOT" },
                                        directBlockTarget = activeTarget
                                    )
                                )
                            }
                            OtgFlashMode.RAW_DD -> {
                                val src = activeSource ?: return@Button
                                onStartRawFlash(
                                    OtgFlashConfig(
                                        sourceFile = src,
                                        targetDevice = activeTarget,
                                        verifyAfterFlash = verifyAfterFlash,
                                        fullSha256Verify = fullSha256Verify && !isCompressedSrc
                                    )
                                )
                            }
                            OtgFlashMode.BACKUP_USB -> Unit
                        }
                    },
                    enabled = typedOk,
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.danger, contentColor = PocketColors.onDanger)
                ) { Text("Start Flashing", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmFlashDialog = false }) { Text("Cancel", color = PocketColors.textSecondary) }
            }
        )
    }
}
