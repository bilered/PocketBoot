package com.pocketboot.app

import androidx.compose.material.icons.rounded.Storage
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding

@Composable
private fun SettingsIconBadge(
    icon: ImageVector,
    tint: Color,
    bg: Color
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    status: GadgetStatus,
    settings: AppSettings,
    logs: List<LogEntry>,
    forceExpandLogs: Boolean,
    isOperationActive: Boolean = false,
    onUpdateSettings: (AppSettings) -> Unit,
    onResetNormalUsb: () -> Unit,
    onClearLogs: () -> Unit,
    onOpenStorageHygiene: () -> Unit = {},
    onMessage: (String, Boolean) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dirCounts = remember { mutableStateMapOf<String, Int>() }
    var showAddDirDialog by remember { mutableStateOf(false) }
    var showColorPickerDialog by remember { mutableStateOf(false) }
    var showDiagnosticsSheet by remember { mutableStateOf(false) }
    var showConfirmResetUsb by remember { mutableStateOf(false) }
    var showConfirmCleanTemp by remember { mutableStateOf(false) }
    var showConfirmResetVentoy by remember { mutableStateOf(false) }
    var pendingRemoveScanDir by remember { mutableStateOf<String?>(null) }
    var settingsInfoTarget by remember { mutableStateOf<FeatureInfoSpec?>(null) }
    var showConfirmClearLogs by remember { mutableStateOf(false) }
    var showActivityLogSheet by remember(forceExpandLogs) { mutableStateOf(forceExpandLogs) }
    var showCreditsDialog by remember { mutableStateOf(false) }
    var showDlSpeedDialog by remember { mutableStateOf(false) }
    var ventoyInfo by remember { mutableStateOf(VentoyAssetInfo(version = "", isUpdatedInApp = false, ready = false)) }
    LaunchedEffect(Unit) {
        ventoyInfo = withContext(Dispatchers.IO) { VentoyImageBuilder.getInstalledVentoyInfo(context) }
    }
    var updatingVentoy by remember { mutableStateOf(false) }
    var ventoyUpdateText by remember { mutableStateOf("") }
    var tempStats by remember { mutableStateOf(TempStorageStats()) }
    var cleaningTemp by remember { mutableStateOf(false) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var availableRelease by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var showDriverPackSheet by remember { mutableStateOf(false) }
    var driverPackCount by remember { mutableIntStateOf(0) }
    var driverPackRefreshNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(settings.defaultDir, driverPackRefreshNonce) {
        driverPackCount = DriverPackManager.listPacks(settings.defaultDir).size
    }

    val exportLogLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        val txt = AppLog.exportText().ifBlank {
                            logs.joinToString("\n") { "[${it.timestamp}] ${if (it.isError) "[ERR]" else "[INF]"} ${it.tag}: ${it.message}" }
                        }
                        val stream = context.contentResolver.openOutputStream(uri)
                            ?: error("Could not open destination file for writing.")
                        stream.use { it.write(txt.toByteArray(Charsets.UTF_8)) }
                    }
                }
                res.onSuccess {
                    onMessage("Activity log exported.", false)
                }.onFailure {
                    onMessage("Log export failed: ${it.message}", true)
                }
            }
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val snapshot = settings
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        val json = AppPrefs.exportBackupJson(snapshot)
                        val stream = context.contentResolver.openOutputStream(uri)
                            ?: error("Could not open destination file for writing.")
                        stream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    }
                }
                res.onSuccess {
                    onMessage("Settings & presets backup exported.", false)
                }.onFailure {
                    onMessage("Export failed: ${it.message}", true)
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val snapshot = settings
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        val maxBytes = 4 * 1024 * 1024
                        val stream = context.contentResolver.openInputStream(uri)
                            ?: error("Could not open selected backup file.")
                        val raw = stream.use { input ->
                            val buf = ByteArray(8192)
                            val out = java.io.ByteArrayOutputStream()
                            var total = 0
                            while (true) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                total += n
                                if (total > maxBytes) error("Backup file exceeds 4 MB safety limit.")
                                out.write(buf, 0, n)
                            }
                            out.toString(Charsets.UTF_8.name())
                        }
                        AppPrefs.importBackupJson(raw, snapshot)
                    }
                }
                res.onSuccess { restored ->
                    if (restored != null) {
                        onUpdateSettings(restored)
                        onMessage("Backup restored cleanly.", false)
                    } else {
                        onMessage("Invalid PocketBoot backup file.", true)
                    }
                }.onFailure {
                    onMessage("Restore failed: ${it.message}", true)
                }
            }
        }
    }

    var prevOpActive by remember { mutableStateOf(isOperationActive) }
    LaunchedEffect(settings.scanDirs) {
        tempStats = UsbGadgetEngine.getTempStorageStats(context, settings.scanDirs + settings.defaultDir)
    }
    LaunchedEffect(isOperationActive) {
        if (prevOpActive && !isOperationActive) {
            tempStats = UsbGadgetEngine.getTempStorageStats(context, settings.scanDirs + settings.defaultDir)
        }
        prevOpActive = isOperationActive
    }

    LaunchedEffect(settings.scanDirs) {
        val activeSet = settings.scanDirs.toSet()
        dirCounts.keys.toList().filterNot { it in activeSet }.forEach { dirCounts.remove(it) }
        settings.scanDirs.forEach { dir ->
            dirCounts[dir] = UsbGadgetEngine.countImagesInDir(dir)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Section 1: USB GADGET
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PocketSectionHeader("USB Gadget")
            PocketGroupedCard {
                PocketToggleRow(
                    title = "Keep USB Debugging On",
                    subtitle = "Keep ADB active alongside mounted drives",
                    checked = settings.keepAdbActive,
                    onCheckedChange = { onUpdateSettings(settings.copy(keepAdbActive = it)) },
                    leadingIcon = Icons.Rounded.BugReport,
                    leadingIconTint = PocketColors.infoBlue,
                    leadingIconBg = PocketColors.infoBlueBg,
                    onLongClick = {
                        settingsInfoTarget = FeatureInfoSpec(
                            title = "Keep USB Debugging On",
                            whatItDoes = "Keeps the ADB USB function bound alongside ConfigFS Mass Storage when mounting virtual drives.",
                            whenToUse = "Turn ON if you debug your phone over USB while mounting. Turn OFF for maximum PC BIOS/UEFI boot compatibility."
                        )
                    }
                )
                PocketHairlineDivider()
                PocketToggleRow(
                    title = "Auto-Fix File Permissions",
                    subtitle = "Auto-patch SELinux for ISO read access",
                    checked = settings.autoPatchSelinux,
                    onCheckedChange = { onUpdateSettings(settings.copy(autoPatchSelinux = it)) },
                    leadingIcon = Icons.Rounded.Security,
                    leadingIconTint = PocketColors.success,
                    leadingIconBg = PocketColors.successBg,
                    activeColor = PocketColors.success,
                    onLongClick = {
                        settingsInfoTarget = FeatureInfoSpec(
                            title = "Auto-Fix File Permissions",
                            whatItDoes = "Automatically applies SELinux read labels/permissions on mounted ISO/IMG files so the kernel USB gadget driver is never blocked with EACCES.",
                            whenToUse = "Keep ON for almost all Android 11–16 rooted devices."
                        )
                    }
                )
                PocketHairlineDivider()
                PocketToggleRow(
                    title = "BIOS Compatibility Profile",
                    subtitle = "Standard Generic Flash Disk inquiry for picky motherboards",
                    checked = settings.usbBiosCompatProfile,
                    onCheckedChange = { onUpdateSettings(settings.copy(usbBiosCompatProfile = it)) },
                    leadingIcon = Icons.Rounded.Usb,
                    leadingIconTint = PocketColors.warning,
                    leadingIconBg = PocketColors.warningBg,
                    onLongClick = {
                        settingsInfoTarget = FeatureInfoSpec(
                            title = "BIOS Compatibility Profile",
                            whatItDoes = "Writes a clean 'Generic Flash Disk' SCSI inquiry string alongside removable=1 and nofua=1 on supported ConfigFS kernels.",
                            whenToUse = "Enable if an older or strict UEFI/BIOS boot menu ignores your phone when mounted."
                        )
                    }
                )
                PocketHairlineDivider()

                    val remoteEngVer = settings.latestRemoteVentoyVersion
                    val engineUiState = ShellUtils.resolveEngineUpdateState(
                        installedReady = ventoyInfo.ready,
                        installedVersion = ventoyInfo.version,
                        latestRemoteVersion = remoteEngVer
                    )
                    val engineUpdateAvailable = engineUiState == EngineUpdateUiState.UPDATE_AVAILABLE
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsIconBadge(Icons.Rounded.Layers, PocketColors.violet, PocketColors.violetBg)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Multi-Boot Engine", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                                if (engineUpdateAvailable && !updatingVentoy) {
                                    PocketStatusBadge("v$remoteEngVer", PocketColors.accentSoft, PocketColors.accentBg)
                                }
                            }
                            Text(
                                text = when {
                                    updatingVentoy -> ventoyUpdateText.ifBlank { "Downloading latest engine…" }
                                    engineUpdateAvailable -> "v${ventoyInfo.version} installed · v$remoteEngVer ready"
                                    ventoyInfo.ready -> "v${ventoyInfo.version} · ${if (ventoyInfo.isUpdatedInApp) "Updated" else "Bundled"}"
                                    else -> "Not installed — tap Update"
                                },
                                style = if (ventoyInfo.ready && !updatingVentoy && !engineUpdateAvailable) PocketColors.monoStyle else MaterialTheme.typography.bodySmall,
                                color = when {
                                    engineUpdateAvailable -> PocketColors.accentSoft
                                    ventoyInfo.ready -> PocketColors.textSecondary
                                    else -> PocketColors.warning
                                }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (ventoyInfo.isUpdatedInApp && !updatingVentoy) {
                                TextButton(
                                    onClick = { showConfirmResetVentoy = true },
                                    contentPadding = PaddingValues(horizontal = 6.dp)
                                ) {
                                    Text("Reset", style = MaterialTheme.typography.labelSmall, color = PocketColors.textSecondary)
                                }
                            }
                            when {
                                updatingVentoy -> {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = PocketColors.accent)
                                }
                                engineUiState == EngineUpdateUiState.UP_TO_DATE -> {
                                    PocketStatusBadge("Up to date", PocketColors.success, PocketColors.successBg)
                                }
                                else -> {
                                    val isCheckOnly = engineUiState == EngineUpdateUiState.CHECK_NEEDED
                                    Surface(
                                        modifier = Modifier.bounceClick {
                                            scope.launch {
                                                updatingVentoy = true
                                                ventoyUpdateText = "Checking PocketBoot Pages…"
                                                try {
                                                    val res = VentoyImageBuilder.updateVentoyFromGitHub(context) { p ->
                                                        scope.launch(Dispatchers.Main) {
                                                            ventoyUpdateText = p.detail.ifBlank { p.stage }
                                                        }
                                                    }
                                                    ventoyInfo = withContext(Dispatchers.IO) { VentoyImageBuilder.getInstalledVentoyInfo(context) }
                                                    if (res.success && ventoyInfo.ready) {
                                                        onUpdateSettings(
                                                            settings.copy(
                                                                latestRemoteVentoyVersion = ventoyInfo.version,
                                                                lastEngineCheckMs = System.currentTimeMillis()
                                                            )
                                                        )
                                                    }
                                                    onMessage(res.userMessage, !res.success)
                                                } finally {
                                                    updatingVentoy = false
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                                        color = if (isCheckOnly) PocketColors.surfaceInput else PocketColors.accent,
                                        border = if (isCheckOnly) BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border) else null
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            val btnFg = if (isCheckOnly) PocketColors.textPrimary else PocketColors.onAccent
                                            Icon(
                                                if (isCheckOnly) Icons.Rounded.Refresh else Icons.Rounded.CloudDownload,
                                                null,
                                                tint = btnFg,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                if (isCheckOnly) "Check" else "Update",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = btnFg
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    PocketHairlineDivider()
                    PocketToggleRow(
                        title = "Auto-update engine on Wi-Fi",
                        subtitle = "Checks GitHub Pages daily & verifies SHA-256",
                        checked = settings.autoUpdateVentoyOnWifi,
                        onCheckedChange = { onUpdateSettings(settings.copy(autoUpdateVentoyOnWifi = it)) },
                        activeColor = PocketColors.violet
                    )

            }
        }

        // Section 1B: BUILDERS & PERFORMANCE
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PocketSectionHeader("Builders & Performance")
            PocketGroupedCard {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        SettingsIconBadge(Icons.Rounded.DeviceThermostat, PocketColors.infoBlue, PocketColors.infoBlueBg)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("Thermal Profile", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                            Text(settings.buildThermalProfile.subtitle, style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                        }
                    }
                    PocketSegmentedControl(
                        options = BuildThermalProfile.entries.toList(),
                        selected = settings.buildThermalProfile,
                        labelFor = { it.shortLabel },
                        onSelect = { onUpdateSettings(settings.copy(buildThermalProfile = it)) }
                    )
                }
                PocketHairlineDivider()
                PocketToggleRow(
                    title = "Auto thermal cooldown",
                    subtitle = "Pause between build steps if battery gets warm",
                    checked = settings.autoThermalCooldown,
                    onCheckedChange = { onUpdateSettings(settings.copy(autoThermalCooldown = it)) },
                    onLongClick = {
                        settingsInfoTarget = FeatureInfoSpec(
                            title = "Auto thermal cooldown",
                            whatItDoes = "Monitors battery temperature during long Windows/Multi-Boot/OTG operations and pauses briefly between steps if the phone gets warm.",
                            whenToUse = "Keep ON to protect battery health during multi-GB ISO extraction and flashing."
                        )
                    }
                )
                PocketHairlineDivider()
                PocketToggleRow(
                    title = "Keep Screen Awake During Builds",
                    subtitle = "Off (recommended): screen sleeps while wake lock runs",
                    checked = settings.keepScreenAwakeDuringBuilds,
                    onCheckedChange = { onUpdateSettings(settings.copy(keepScreenAwakeDuringBuilds = it)) },
                    onLongClick = {
                        settingsInfoTarget = FeatureInfoSpec(
                            title = "Keep Screen Awake During Builds",
                            whatItDoes = "Forces the display to stay on while a USB image build or flash is running.",
                            whenToUse = "Keep OFF to save battery and prevent AMOLED burn-in — PocketBoot's foreground service wake lock already keeps the CPU running with the screen off."
                        )
                    }
                )
                PocketHairlineDivider()
                Row(
                    modifier = Modifier.fillMaxWidth().bounceClick { showDriverPackSheet = true }.padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SettingsIconBadge(Icons.Rounded.Memory, PocketColors.infoBlue, PocketColors.infoBlueBg)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("Driver Pack Library", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                        Text(
                            text = if (driverPackCount > 0) "$driverPackCount saved pack(s) · Intel VMD, AMD RAID, Wi-Fi/LAN" else "Import reusable .inf folders or .zip/.7z packs",
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketColors.textSecondary
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = PocketColors.textMuted, modifier = Modifier.size(18.dp))
                }
                PocketHairlineDivider()
                Row(
                    modifier = Modifier.fillMaxWidth().bounceClick { showDlSpeedDialog = true }.padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SettingsIconBadge(Icons.Rounded.Bolt, PocketColors.warning, PocketColors.warningBg)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("Download Engine", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                        Text("${settings.maxConcurrentDownloads} active · ${settings.downloadConnections}x · ${if (settings.autoVerifySha256) "SHA-256 On" else "SHA-256 Off"}", style = PocketColors.monoStyle, color = PocketColors.textSecondary)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = PocketColors.textMuted, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Section 2: APPEARANCE
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PocketSectionHeader("Appearance")

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PocketColors.surfaceCard,
                border = BorderStroke(1.dp, PocketColors.border)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    PocketSegmentedControl(
                        options = SurfaceMode.entries.toList(),
                        selected = settings.surfaceMode,
                        labelFor = { it.label },
                        onSelect = { onUpdateSettings(settings.copy(surfaceMode = it)) }
                    )

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        PocketToggleRow(
                            title = "Dynamic Wallpaper Accent",
                            subtitle = "Follow system Monet palette",
                            checked = settings.useMonet,
                            onCheckedChange = { onUpdateSettings(settings.copy(useMonet = it)) },
                            padding = PaddingValues(vertical = 2.dp)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Accent Color", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                            Text(
                                text = if (settings.useMonet) "Monet" else String.format(Locale.US, "#%06X", 0xFFFFFF and settings.accentHex.toInt()),
                                style = PocketColors.monoStyle,
                                color = PocketColors.accentSoft
                            )
                        }

                        val swatches = listOf(
                            0xFFF59E0BL, // Signal Amber (Default)
                            0xFF15F5ABL, // Mint Neon
                            0xFF6366F1L, // Linear Indigo
                            0xFF38BDF8L, // Electric Cyan
                            0xFFF43F5EL, // Rose
                            0xFFE4E4E7L  // Monochrome Zinc
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            swatches.forEach { hex ->
                                val swatchColor = Color(hex)
                                val selected = !settings.useMonet && settings.accentHex == hex
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .bounceClick {
                                            onUpdateSettings(settings.copy(useMonet = false, accentHex = hex))
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor)
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) PocketColors.textPrimary else PocketColors.border,
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = if (swatchColor.luminance() > 0.48f) PocketColors.onBrightSurface else Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = PocketColors.surfaceSubtle,
                                border = BorderStroke(0.75.dp, PocketColors.border),
                                modifier = Modifier.bounceClick { showColorPickerDialog = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.Palette, null, tint = PocketColors.accentSoft, modifier = Modifier.size(14.dp))
                                    Text("Custom", style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 3: STORAGE
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PocketSectionHeader(
                title = "Storage",
                trailing = if (settings.scanDirs.size == 1) "1 folder" else "${settings.scanDirs.size} folders"
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PocketColors.surfaceCard,
                border = BorderStroke(1.dp, PocketColors.border)
            ) {
                Column {
                    settings.scanDirs.forEachIndexed { idx, dir ->
                        if (idx > 0) PocketHairlineDivider()
                        val isDefault = dir == settings.defaultDir
                        val count = dirCounts[dir] ?: 0
                        var menuOpen by remember(dir) { mutableStateOf(false) }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SettingsIconBadge(
                                icon = if (isDefault) Icons.Rounded.Lock else Icons.Rounded.Folder,
                                tint = if (isDefault) PocketColors.accentSoft else PocketColors.textSecondary,
                                bg = if (isDefault) PocketColors.accentBg else PocketColors.surfaceSubtle
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = UsbGadgetEngine.friendlyFolderName(dir),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = PocketColors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isDefault) {
                                        Surface(shape = RoundedCornerShape(5.dp), color = PocketColors.accentBg) {
                                            Text(
                                                text = "Default",
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PocketColors.accentSoft
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "$dir · $count file(s)",
                                    style = PocketColors.monoStyle,
                                    color = PocketColors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (!isDefault) {
                                Box {
                                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(44.dp)) {
                                        Icon(Icons.Rounded.MoreVert, "Folder options", tint = PocketColors.textSecondary, modifier = Modifier.size(18.dp))
                                    }
                                    DropdownMenu(
                                        expanded = menuOpen,
                                        onDismissRequest = { menuOpen = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Set as Default", color = PocketColors.textPrimary) },
                                            leadingIcon = { Icon(Icons.Rounded.Lock, null, tint = PocketColors.accentSoft, modifier = Modifier.size(17.dp)) },
                                            onClick = {
                                                menuOpen = false
                                                val reordered = (listOf(dir) + settings.scanDirs.filter { it != dir }).distinct()
                                                onUpdateSettings(settings.copy(defaultDir = dir, scanDirs = reordered))
                                                onMessage("Default folder: ${UsbGadgetEngine.friendlyFolderName(dir)}", false)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Remove Folder", color = PocketColors.danger) },
                                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = PocketColors.danger, modifier = Modifier.size(17.dp)) },
                                            onClick = {
                                                menuOpen = false
                                                pendingRemoveScanDir = dir
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    PocketHairlineDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = { showAddDirDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, null, tint = PocketColors.accentSoft, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Folder", style = MaterialTheme.typography.labelMedium, color = PocketColors.accentSoft)
                        }
                        if (settings.hiddenFiles.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    onUpdateSettings(settings.copy(hiddenFiles = emptyList()))
                                    onMessage("Restored hidden files.", false)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Restore, null, tint = PocketColors.textSecondary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Unhide (${settings.hiddenFiles.size})", style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary)
                            }
                        }
                    }

                    PocketHairlineDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bounceClick(onClick = onOpenStorageHygiene)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsIconBadge(Icons.Rounded.Storage, PocketColors.infoBlue, PocketColors.infoBlueBg)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("Storage Hygiene Dashboard", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                            Text("Real vs. virtual sparse disk usage & bulk reclaim", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                        }
                        Icon(Icons.Rounded.ChevronRight, null, tint = PocketColors.textMuted, modifier = Modifier.size(18.dp))
                    }
                    PocketHairlineDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsIconBadge(Icons.Rounded.CleaningServices, PocketColors.warning, PocketColors.warningBg)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("Temp & Build Cache", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                            Text(
                                text = when {
                                    isOperationActive -> "Paused while a build or download is active"
                                    tempStats.totalBytes > 0L -> "${UsbGadgetEngine.formatBytes(tempStats.totalBytes)} in .pocketboot_tmp & downloads"
                                    else -> "0 B · Workspace is clean"
                                },
                                style = PocketColors.monoStyle,
                                color = if (!isOperationActive && tempStats.totalBytes > 0L) PocketColors.warning else PocketColors.textSecondary
                            )
                        }
                        val canCleanTemp = !cleaningTemp && !isOperationActive && tempStats.totalBytes > 0L
                        Surface(
                            modifier = Modifier.bounceClick(enabled = canCleanTemp) { showConfirmCleanTemp = true },
                            shape = RoundedCornerShape(9.dp),
                            color = if (canCleanTemp) PocketColors.warningBg else PocketColors.surfaceSubtle,
                            border = BorderStroke(PocketTokens.CardBorderWidth, if (canCleanTemp) PocketColors.warning else PocketColors.border)
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
                                if (cleaningTemp) {
                                    CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp, color = PocketColors.warning)
                                } else {
                                    Text(
                                        text = "Clean",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (canCleanTemp) PocketColors.warning else PocketColors.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 4: SYSTEM
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PocketSectionHeader("System")

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PocketColors.surfaceCard,
                border = BorderStroke(1.dp, PocketColors.border)
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bounceClick { showDiagnosticsSheet = true }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsIconBadge(Icons.Rounded.HealthAndSafety, PocketColors.success, PocketColors.successBg)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("Pre-Flight Diagnostics", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                            Text("Root, ConfigFS, Multi-LUN, filesystems & tools", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                        }
                        Icon(Icons.Rounded.ChevronRight, null, tint = PocketColors.textMuted, modifier = Modifier.size(18.dp))
                    }

                    PocketHairlineDivider()

                    val batteryExempt = remember {
                        runCatching {
                            val pm = context.getSystemService(android.os.PowerManager::class.java)
                            pm?.isIgnoringBatteryOptimizations(context.packageName) == true
                        }.getOrDefault(false)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bounceClick {
                                runCatching {
                                    context.startActivity(
                                        Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                    )
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsIconBadge(
                            Icons.Rounded.BatteryChargingFull,
                            if (batteryExempt) PocketColors.success else PocketColors.warning,
                            if (batteryExempt) PocketColors.successBg else PocketColors.warningBg
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("Battery Optimization", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                            Text(
                                if (batteryExempt) "Unrestricted · safe for background mounts & builds" else "Restricted · tap to prevent OEM task killers",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (batteryExempt) PocketColors.textSecondary else PocketColors.warning
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, null, tint = PocketColors.textMuted, modifier = Modifier.size(18.dp))
                    }

                    PocketHairlineDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bounceClick { showActivityLogSheet = true }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsIconBadge(Icons.Rounded.Terminal, PocketColors.accentSoft, PocketColors.accentBg)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("Activity Log", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                            Text("${logs.size} event(s) this session", style = PocketColors.monoStyle, color = PocketColors.textSecondary)
                        }
                        Icon(Icons.Rounded.ChevronRight, null, tint = PocketColors.textMuted, modifier = Modifier.size(18.dp))
                    }

                    PocketHairlineDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsIconBadge(Icons.Rounded.Backup, PocketColors.infoBlue, PocketColors.infoBlueBg)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("Settings & Presets Backup", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                            Text("Export or restore folders, theme & Windows presets", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                modifier = Modifier.bounceClick { exportBackupLauncher.launch("pocketboot-backup.json") },
                                shape = RoundedCornerShape(8.dp),
                                color = PocketColors.accentBg,
                                border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.accent)
                            ) {
                                Text("Export", modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp), style = MaterialTheme.typography.labelSmall, color = PocketColors.accentSoft)
                            }
                            Surface(
                                modifier = Modifier.bounceClick { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                shape = RoundedCornerShape(8.dp),
                                color = PocketColors.surfaceSubtle,
                                border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                            ) {
                                Text("Restore", modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp), style = MaterialTheme.typography.labelSmall, color = PocketColors.textPrimary)
                            }
                        }
                    }
                }
            }
        }

        PocketGroupedCard(borderColor = PocketColors.danger.copy(alpha = 0.45f)) {
            Row(
                modifier = Modifier.fillMaxWidth().bounceClick { showConfirmResetUsb = true }.padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsIconBadge(Icons.Rounded.RestartAlt, PocketColors.danger, PocketColors.dangerBg)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text("Reset Normal USB", style = MaterialTheme.typography.labelLarge, color = PocketColors.danger)
                    Text("Restore standard MTP file transfer and charging", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = PocketColors.danger.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
            }
        }

        // Section 5: ABOUT (Rich gradient hero + crisp aligned single-line telemetry)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PocketSectionHeader("About")

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PocketColors.surfaceCard,
                border = BorderStroke(1.dp, PocketColors.border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PocketColors.surfaceCard)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(PocketColors.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Usb, null, tint = PocketColors.onAccent, modifier = Modifier.size(22.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("PocketBoot v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, color = PocketColors.textPrimary)
                            Text(
                                text = "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}",
                                style = MaterialTheme.typography.bodySmall,
                                color = PocketColors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            modifier = Modifier.bounceClick {
                                val info = "PocketBoot v${BuildConfig.VERSION_NAME}\nDevice: ${Build.MANUFACTURER} ${Build.MODEL}\nAndroid: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\nRoot: ${status.rootManager}\nSELinux: ${status.selinuxMode}\nUDC: ${status.udcName}\nKernel: ${status.kernelVersion}"
                                val cm = context.getSystemService(ClipboardManager::class.java)
                                cm?.setPrimaryClip(ClipData.newPlainText("Device Info", info))
                                onMessage("Device info copied.", false)
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = PocketColors.surfaceSubtle,
                            border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                        ) {
                            Box(modifier = Modifier.padding(8.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.ContentCopy, "Copy Device Info", tint = PocketColors.textSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    // Clean aligned hardware metadata strip (fixes awkward kernel line wrap)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = PocketColors.surfaceInput,
                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Kernel", style = MaterialTheme.typography.bodySmall, color = PocketColors.textMuted)
                                Text(
                                    text = status.kernelVersion.ifBlank { "Unknown" },
                                    style = PocketColors.monoStyle,
                                    color = PocketColors.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 12.dp)
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Security", style = MaterialTheme.typography.bodySmall, color = PocketColors.textMuted)
                                Text(
                                    text = "${status.rootManager} · SELinux ${status.selinuxMode}",
                                    style = PocketColors.monoStyle,
                                    color = PocketColors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            enabled = !checkingUpdate,
                            onClick = {
                                scope.launch {
                                    checkingUpdate = true
                                    val res = AppUpdateChecker.checkForUpdate(BuildConfig.VERSION_NAME)
                                    checkingUpdate = false
                                    if (res.success && res.updateAvailable && res.release != null) {
                                        availableRelease = res.release
                                    } else {
                                        onMessage(res.message, !res.success)
                                    }
                                }
                            }
                        ) {
                            if (checkingUpdate) {
                                CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp, color = PocketColors.accent)
                            } else {
                                Icon(Icons.Rounded.CloudDownload, null, tint = PocketColors.accentSoft, modifier = Modifier.size(14.dp))
                            }
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(if (checkingUpdate) "Checking…" else "Updates", fontSize = 12.sp, color = PocketColors.accentSoft)
                        }
                        TextButton(onClick = { showCreditsDialog = true }) {
                            Icon(Icons.Rounded.Info, null, tint = PocketColors.textSecondary, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Credits", fontSize = 12.sp, color = PocketColors.textSecondary)
                        }
                        TextButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(AppUpdateChecker.REPO_URL))
                                    )
                                }.onFailure {
                                    onMessage("No browser app found to open GitHub.", true)
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = PocketColors.accentSoft, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("GitHub", fontSize = 12.sp, color = PocketColors.accentSoft)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    // App Release Update Dialog
    availableRelease?.let { rel ->
        AlertDialog(
            onDismissRequest = { availableRelease = null },
            containerColor = PocketColors.surfaceCard,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Update Available · ${rel.tagName}", color = PocketColors.textPrimary)
                    if (rel.publishedAt.isNotBlank()) {
                        Text("Published ${rel.publishedAt} · Current v${BuildConfig.VERSION_NAME}", style = PocketColors.monoStyle, color = PocketColors.textMuted)
                    }
                }
            },
            text = {
                val fullNotes = rel.releaseNotes.ifBlank { "A newer PocketBoot release (${rel.tagName}) is ready on GitHub." }
                val truncatedNotes = fullNotes.length > 2400
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (truncatedNotes) fullNotes.take(2400).trimEnd() + "…" else fullNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketColors.textSecondary
                    )
                    if (truncatedNotes) {
                        TextButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rel.htmlUrl)))
                                }.onFailure {
                                    onMessage("Could not open browser for release notes.", true)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)
                        ) {
                            Text("Read full notes on GitHub", style = MaterialTheme.typography.labelMedium, color = PocketColors.accentSoft)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetUrl = rel.apkDownloadUrl ?: rel.htmlUrl
                        availableRelease = null
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
                        }.onFailure {
                            onMessage("Could not open browser for release link.", true)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) {
                    Text(if (rel.apkDownloadUrl != null) "Download APK" else "Open Release", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { availableRelease = null }) {
                    Text("Later", color = PocketColors.textSecondary)
                }
            }
        )
    }

    pendingRemoveScanDir?.let { dirToRm ->
        PocketConfirmDialog(
            title = "Remove Scan Folder?",
            message = "Stop scanning ${UsbGadgetEngine.friendlyFolderName(dirToRm)}? Files on your phone will NOT be deleted.",
            confirmLabel = "Remove",
            onDismiss = { pendingRemoveScanDir = null },
            onConfirm = {
                onUpdateSettings(settings.copy(scanDirs = settings.scanDirs - dirToRm))
            }
        )
    }

    if (showConfirmResetVentoy) {
        PocketConfirmDialog(
            title = "Reset Multi-Boot Engine?",
            message = "Delete the downloaded in-app Multi-Boot engine update and revert to the version bundled with the APK?",
            confirmLabel = "Reset Engine",
            onDismiss = { showConfirmResetVentoy = false },
            onConfirm = {
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { VentoyImageBuilder.resetVentoyToBundled(context) }
                    ventoyInfo = withContext(Dispatchers.IO) { VentoyImageBuilder.getInstalledVentoyInfo(context) }
                    onMessage(
                        if (ok) "Restored bundled Multi-Boot engine." else "Could not reset Multi-Boot engine.",
                        !ok
                    )
                }
            }
        )
    }

    if (showConfirmCleanTemp) {
        val resumableNote = if (tempStats.resumableBytes > 0L) {
            "\n\nWarning: This also deletes ${UsbGadgetEngine.formatBytes(tempStats.resumableBytes)} of paused/resumable download data."
        } else ""
        PocketConfirmDialog(
            title = "Clean Temp & Build Cache?",
            message = "Delete ${UsbGadgetEngine.formatBytes(tempStats.totalBytes)} of temporary build and download cache?$resumableNote",
            confirmLabel = "Clean Cache",
            onDismiss = { showConfirmCleanTemp = false },
            onConfirm = {
                scope.launch {
                    cleaningTemp = true
                    try {
                        val res = UsbGadgetEngine.cleanTempStorage(context, settings.scanDirs + settings.defaultDir)
                        tempStats = UsbGadgetEngine.getTempStorageStats(context, settings.scanDirs + settings.defaultDir)
                        onMessage(res.userMessage, !res.success)
                    } finally {
                        cleaningTemp = false
                    }
                }
            }
        )
    }

    if (showDriverPackSheet) {
        DriverPackManagerSheet(
            defaultDir = settings.defaultDir,
            onDismiss = { showDriverPackSheet = false },
            onPacksChanged = { driverPackRefreshNonce++ },
            onMessage = { msg, isErr -> onMessage(msg, isErr) }
        )
    }

    // Activity Log Bottom Sheet
    if (showActivityLogSheet) {
        PocketModalBottomSheet(
            onDismissRequest = { showActivityLogSheet = false },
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Activity Log", style = MaterialTheme.typography.titleLarge, color = PocketColors.textPrimary)
                        Text("${logs.size} event(s) recorded", style = PocketColors.monoStyle, color = PocketColors.textMuted)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { exportLogLauncher.launch("pocketboot-log.txt") },
                            enabled = logs.isNotEmpty(),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp),
                            border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                        ) {
                            Icon(Icons.Rounded.Backup, null, tint = PocketColors.accentSoft, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save", fontSize = 12.sp, color = PocketColors.accentSoft)
                        }
                        OutlinedButton(
                            onClick = {
                                val text = AppLog.exportText().ifBlank {
                                    logs.joinToString("\n") { "[${it.timestamp}] ${it.tag}: ${it.message}" }
                                }
                                val cm = context.getSystemService(ClipboardManager::class.java)
                                cm?.setPrimaryClip(ClipData.newPlainText("PocketBoot Log", text))
                                onMessage("Log copied.", false)
                            },
                            enabled = logs.isNotEmpty(),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, tint = PocketColors.textPrimary, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Copy", fontSize = 12.sp, color = PocketColors.textPrimary)
                        }
                        OutlinedButton(
                            onClick = { showConfirmClearLogs = true },
                            enabled = logs.isNotEmpty(),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, null, tint = PocketColors.danger, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Clear", fontSize = 12.sp, color = PocketColors.danger)
                        }
                    }
                }

                if (logs.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = PocketColors.surfaceInput,
                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                    ) {
                        Text(
                            text = "No activity recorded yet.",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketColors.textMuted
                        )
                    }
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = PocketColors.surfaceInput,
                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (logs.size > 80) {
                                Text(
                                    text = "Showing latest 80 of ${logs.size} events",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PocketColors.textMuted
                                )
                            }
                            SelectionContainer {
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    logs.takeLast(80).reversed().forEach { entry ->
                                        Text(
                                            text = "[${entry.timestamp}] ${entry.tag}: ${entry.message}",
                                            style = PocketColors.monoStyle,
                                            color = if (entry.isError) PocketColors.danger else PocketColors.textSecondary
                                        )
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

    if (showAddDirDialog) {
        var newPath by remember { mutableStateOf("/sdcard/ISOs") }
        var makeDefault by remember { mutableStateOf(false) }
        var showFolderBrowsePicker by remember { mutableStateOf(false) }
        val candidateResolved = remember(newPath) { UsbGadgetEngine.resolveDirectPath(newPath) }
        val candidateValid = candidateResolved.isNotBlank() && ShellSafety.isCleanAbsolutePath(candidateResolved)
        PocketModalBottomSheet(
            onDismissRequest = { showAddDirDialog = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = PocketColors.surfaceCard
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PocketSheetHeader(
                    icon = Icons.Rounded.CreateNewFolder,
                    tint = PocketColors.accentSoft,
                    iconBg = PocketColors.accentBg,
                    title = "Add Scan Folder",
                    subtitle = "Include another storage folder in Drives"
                )
                OutlinedTextField(
                    value = newPath,
                    onValueChange = { newPath = it },
                    label = { Text("Folder path") },
                    placeholder = { Text("/sdcard/ISOs") },
                    isError = newPath.isNotBlank() && !candidateValid,
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { showFolderBrowsePicker = true }) {
                            Icon(Icons.Rounded.FolderOpen, "Browse folder", tint = PocketColors.accentSoft)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                if (newPath.isNotBlank() && !candidateValid) {
                    Text("Enter a valid absolute folder path without '..' segments.", style = MaterialTheme.typography.bodySmall, color = PocketColors.danger)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { makeDefault = !makeDefault }
                ) {
                    Checkbox(checked = makeDefault, onCheckedChange = { makeDefault = it })
                    Text("Set as default save folder", style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                }
                Button(
                    onClick = {
                        val resolved = candidateResolved
                        val snapshot = settings
                        if (candidateValid) {
                            showAddDirDialog = false
                            scope.launch {
                                val ok = UsbGadgetEngine.ensureDirectoryExists(resolved, context)
                                if (!ok) {
                                    onMessage("Could not create or access $resolved.", true)
                                    return@launch
                                }
                                val updatedDirs = if (makeDefault) {
                                    (listOf(resolved) + snapshot.scanDirs.filter { it != resolved }).distinct()
                                } else {
                                    (snapshot.scanDirs + resolved).distinct()
                                }
                                onUpdateSettings(
                                    snapshot.copy(
                                        defaultDir = if (makeDefault) resolved else snapshot.defaultDir,
                                        scanDirs = updatedDirs
                                    )
                                )
                            }
                        }
                    },
                    enabled = candidateValid,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) {
                    Text("Add Folder", fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
        if (showFolderBrowsePicker) {
            RootFolderPickerSheet(
                title = "Pick Scan Folder",
                initialDir = candidateResolved.takeIf { candidateValid } ?: settings.defaultDir,
                onDismiss = { showFolderBrowsePicker = false },
                onSelectFolder = { picked ->
                    newPath = picked.replaceFirst("/data/media/0", "/sdcard")
                    showFolderBrowsePicker = false
                }
            )
        }
    }

    if (showColorPickerDialog) {
        val initialHsv = remember(settings.accentHex) {
            val out = FloatArray(3)
            android.graphics.Color.colorToHSV(Color(settings.accentHex).toArgb(), out)
            out
        }
        var hue by remember { mutableFloatStateOf(initialHsv[0]) }
        var sat by remember { mutableFloatStateOf(initialHsv[1].coerceIn(0.05f, 1f)) }
        val previewColor = Color.hsv(hue, sat, 0.96f)
        val previewLong = (0xFF000000L or (previewColor.toArgb().toLong() and 0x00FFFFFFL))

        PocketModalBottomSheet(
            onDismissRequest = { showColorPickerDialog = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = PocketColors.surfaceCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(previewColor)
                            .border(PocketTokens.CardBorderWidth, PocketColors.border, RoundedCornerShape(11.dp))
                    )
                    Column {
                        Text("Custom Accent", style = MaterialTheme.typography.titleLarge, color = PocketColors.textPrimary)
                        Text(
                            text = String.format(Locale.US, "#%06X", 0xFFFFFF and previewLong.toInt()),
                            style = PocketColors.monoStyle,
                            color = PocketColors.textSecondary
                        )
                    }
                }
                Column {
                    Text("Hue (${hue.toInt()}°)", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                    Slider(
                        value = hue,
                        onValueChange = { hue = it },
                        valueRange = 0f..360f,
                        colors = SliderDefaults.colors(thumbColor = previewColor, activeTrackColor = previewColor)
                    )
                }
                Column {
                    Text("Saturation (${(sat * 100).toInt()}%)", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                    Slider(
                        value = sat,
                        onValueChange = { sat = it },
                        valueRange = 0.05f..1f,
                        colors = SliderDefaults.colors(thumbColor = previewColor, activeTrackColor = previewColor)
                    )
                }
                Button(
                    onClick = {
                        onUpdateSettings(settings.copy(useMonet = false, accentHex = previewLong))
                        showColorPickerDialog = false
                    },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = previewColor, contentColor = if (previewColor.luminance() > 0.48f) PocketColors.onBrightSurface else Color.White)
                ) {
                    Text("Apply Accent", fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }

    settingsInfoTarget?.let { FeatureInfoBottomSheet(info = it, onDismiss = { settingsInfoTarget = null }) }
    if (showConfirmResetUsb) {
        PocketConfirmDialog(
            title = "Reset Normal USB?",
            message = if (status.isAnyMounted) {
                "A virtual drive is currently mounted to your PC. Resetting USB will immediately eject it and restore normal MTP & charging. Make sure no OS installation is still reading from it."
            } else {
                "Restore standard Android MTP file transfer and charging mode on this USB-C port."
            },
            confirmLabel = if (status.isAnyMounted) "Eject & Reset" else "Reset USB",
            onDismiss = { showConfirmResetUsb = false },
            onConfirm = { onResetNormalUsb() }
        )
    }

    if (showConfirmClearLogs) {
        PocketConfirmDialog(
            title = "Clear Activity Log?",
            message = "Remove all ${logs.size} diagnostic and operational log entries from this session?",
            confirmLabel = "Clear Log",
            onDismiss = { showConfirmClearLogs = false },
            onConfirm = { onClearLogs() }
        )
    }

    if (showDiagnosticsSheet) {
        DiagnosticsSheet(onDismiss = { showDiagnosticsSheet = false })
    }

    if (showCreditsDialog) {
        AlertDialog(
            onDismissRequest = { showCreditsDialog = false },
            containerColor = PocketColors.surfaceCard,
            title = { Text("Open-Source Credits", color = PocketColors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("PocketBoot uses the following open-source projects:", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                    Text("• Ventoy (GPLv3) — Multi-boot UEFI/BIOS engine", style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                    Text("• Rufus UEFI:NTFS (GPLv3) — UEFI NTFS boot driver", style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                    Text("• NTFS-3G / mkntfs / ntfsresize (GPLv2+) — NTFS formatter, resizer & FUSE driver", style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                    Text("• ms-sys (GPLv2+) — Legacy MBR & VBR bootsector writer", style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                    Text("• exfatprogs (GPLv2) — exFAT filesystem formatter", style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                    Text("• 7-Zip / 7zzs (LGPL / BSD) — ISO archive extractor", style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                    Text("• Zstandard / zstd (BSD) — Fast streaming image compression & extraction", style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                    Text("• wimlib (GPLv3/LGPLv3) — WIM/ESD imaging engine", style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                    Text("• chntpw / reged (GPLv2) — Offline Windows registry editor", style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                    Text("• libsu (Apache 2.0) — Root shell execution", style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                    Text("• Chris Titus Tech WinUtil (MIT) — Windows system tweak catalog & presets", style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                    Text("• NTriver.org (WindowsAddict, CC-BY-4.0) — Archival Windows RTM ISO catalog & SHA-256 checksums", style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                }
            },
            confirmButton = {
                TextButton(onClick = { showCreditsDialog = false }) {
                    Text("Close", color = PocketColors.accentSoft)
                }
            }
        )
    }

    if (showDlSpeedDialog) {
        TransferSettingsBottomSheet(
            settings = settings,
            onUpdateSettings = onUpdateSettings,
            onDismiss = { showDlSpeedDialog = false }
        )
    }
}
