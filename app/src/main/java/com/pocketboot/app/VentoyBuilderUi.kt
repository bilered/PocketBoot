package com.pocketboot.app

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Layers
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding


private enum class MultiBootSizeUnit(val label: String) {
    MB("MB"),
    GB("GB")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VentoyBuilderSheet(
    defaultDir: String,
    initialIso: ImageFile?,
    presets: List<AutounattendPreset> = emptyList(),
    systemTweaksPresets: List<SystemTweaksPreset> = emptyList(),
    systemTweaksSearchHistory: List<String> = emptyList(),
    building: Boolean,
    progress: WindowsBuildProgress,
    onDismiss: () -> Unit,
    onCancelBuild: () -> Unit,
    onSavePreset: (AutounattendPreset) -> Unit = {},
    onDeletePreset: (String) -> Unit = {},
    onSaveSystemTweaksPreset: (SystemTweaksPreset) -> Unit = {},
    onDeleteSystemTweaksPreset: (String) -> Unit = {},
    onUpdateSearchHistory: (List<String>) -> Unit = {},
    onStartBuild: (VentoyBuildConfig) -> Unit,
    onMessage: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var assetInfo by remember { mutableStateOf(VentoyAssetInfo(version = "", isUpdatedInApp = false, ready = false)) }
    LaunchedEffect(Unit) {
        assetInfo = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            VentoyImageBuilder.getInstalledVentoyInfo(context)
        }
    }
    var updatingAssets by remember { mutableStateOf(false) }
    var pendingOverwriteConfig by remember { mutableStateOf<VentoyBuildConfig?>(null) }
    var updateProgress by remember { mutableStateOf(WindowsBuildProgress()) }

    var outputName by remember { mutableStateOf(IsoInspector.DEFAULT_MULTIBOOT_FILE_BASE) }
    var selectedPresetMb by remember { mutableIntStateOf(8192) }
    var isCustomSize by remember { mutableStateOf(false) }
    var customSizeText by remember { mutableStateOf("24") }
    var customUnit by remember { mutableStateOf(MultiBootSizeUnit.GB) }
    var scheme by remember { mutableStateOf(PartitionScheme.GPT) }
    var filesystem by remember { mutableStateOf(VentoyFilesystem.AUTO) }
    var experience by remember { mutableStateOf(WindowsExperienceConfig()) }
    var winUtil by remember { mutableStateOf(WinUtilTweaksConfig()) }
    var driversDir by remember { mutableStateOf("") }
    var savedDriverPacks by remember { mutableStateOf<List<DriverPackItem>>(emptyList()) }
    var selectedDriverPackDirs by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBuilderPackManager by remember { mutableStateOf(false) }
    var builderPackReloadNonce by remember { mutableIntStateOf(0) }
    var driversBytes by remember { mutableStateOf(0L) }
    var showDriversPicker by remember { mutableStateOf(false) }
    var includeInitial by remember(initialIso?.path) { mutableStateOf(initialIso != null) }
    var moveInitial by remember { mutableStateOf(false) }
    var autoMount by remember { mutableStateOf(false) }

    LaunchedEffect(defaultDir, builderPackReloadNonce) {
        val loaded = DriverPackManager.listPacks(defaultDir)
        savedDriverPacks = loaded
        val validDirs = loaded.map { it.dirPath }.toSet()
        selectedDriverPackDirs = selectedDriverPackDirs.intersect(validDirs)
    }
    LaunchedEffect(driversDir, selectedDriverPackDirs, savedDriverPacks) {
        val packBytes = savedDriverPacks.filter { it.dirPath in selectedDriverPackDirs }.sumOf { it.sizeBytes }
        val manualBytes = if (driversDir.isBlank()) 0L else withContext(Dispatchers.IO) {
            UsbGadgetEngine.queryDirSizeBytes(driversDir)
        }
        driversBytes = packBytes + manualBytes
    }

    val effectiveSizeMb = if (isCustomSize) {
        val rawNum = customSizeText.toDoubleOrNull() ?: 0.0
        val mb = if (customUnit == MultiBootSizeUnit.GB) (rawNum * 1024.0).roundToInt() else rawNum.roundToInt()
        mb.coerceIn(512, 131072)
    } else {
        selectedPresetMb
    }
    val customValid = !isCustomSize || ((customSizeText.toDoubleOrNull() ?: 0.0) > 0.0)
    val includeIsoBytes = if (includeInitial && initialIso != null) initialIso.sizeBytes.coerceAtLeast(0L) else 0L
    val hasPayloadToFit = (includeInitial && initialIso != null) || driversBytes > 0L
    val requiredBytesForInitial = if (hasPayloadToFit) {
        includeIsoBytes + driversBytes + (256L * 1024L * 1024L)
    } else 0L
    val part1CapacityBytes = effectiveSizeMb.toLong() * 1024L * 1024L
    val capacityInsufficient = hasPayloadToFit && part1CapacityBytes < requiredBytesForInitial
    val minRequiredGb = if (requiredBytesForInitial > 0L) {
        ((requiredBytesForInitial + (1024L * 1024L * 1024L) - 1L) / (1024L * 1024L * 1024L)).toInt().coerceAtLeast(1)
    } else 1
    val suggestedPresetGb = listOf(8, 16, 32, 64, 128).firstOrNull { it >= minRequiredGb }
    val displaySize = if (effectiveSizeMb >= 1024) {
        String.format(Locale.US, "%.2f GB", effectiveSizeMb / 1024.0)
            .replace(Regex("(\\.\\d*?[1-9])0+ GB$"), "$1 GB")
            .replace(".00 GB", " GB")
    } else {
        "$effectiveSizeMb MB"
    }
    val trimmedName = outputName.trim().ifBlank { IsoInspector.DEFAULT_MULTIBOOT_FILE_BASE }
    val finalImgName = if (trimmedName.endsWith(".img", ignoreCase = true)) trimmedName else "$trimmedName.img"

    var targetExists by remember(defaultDir) { mutableStateOf(false) }
    var mbCustomExpanded by remember { mutableStateOf(false) }
    val resolvedOutName = remember(finalImgName) { UsbGadgetEngine.sanitizeOutputFileName(finalImgName, ".img", IsoInspector.DEFAULT_MULTIBOOT_FILE_BASE) }
    LaunchedEffect(defaultDir, resolvedOutName) {
        targetExists = UsbGadgetEngine.fileExistsInDir(defaultDir, resolvedOutName)
    }

    Dialog(
        onDismissRequest = { if (!building && !updatingAssets) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = PocketColors.bgCanvas) {
            PocketAnimatedScreenContent(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                PocketScreenTopBar(
                    title = "Create Multi-Boot Drive",
                    subtitle = "Boot multiple Windows & Linux ISOs from one sparse drive",
                    icon = Icons.Rounded.Layers,
                    iconTint = PocketColors.violet,
                    iconBg = PocketColors.violetBg,
                    onBack = { if (!building && !updatingAssets) onDismiss() },
                    backEnabled = !building && !updatingAssets
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {

            // Multi-Boot Engine Version & In-App Update Bar
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = PocketColors.surfaceInput,
                border = BorderStroke(0.5.dp, if (assetInfo.ready) PocketColors.border else PocketColors.warning)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (assetInfo.ready) {
                                "Multi-Boot Engine v${assetInfo.version} (${if (assetInfo.isUpdatedInApp) "Updated" else "Bundled"})"
                            } else {
                                "Multi-Boot Engine Missing"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (assetInfo.ready) PocketColors.textPrimary else PocketColors.warning
                        )
                        Text(
                            text = if (updatingAssets) updateProgress.detail.ifBlank { updateProgress.stage } else "Offline ready · Tap Update for latest engine",
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketColors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = {
                            scope.launch {
                                updatingAssets = true
                                val res = VentoyImageBuilder.updateVentoyFromGitHub(context) { updateProgress = it }
                                assetInfo = VentoyImageBuilder.getInstalledVentoyInfo(context)
                                updatingAssets = false
                                onMessage(res.userMessage, !res.success)
                            }
                        },
                        enabled = !building && !updatingAssets
                    ) {
                        if (updatingAssets) {
                            CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = PocketColors.accent)
                        } else {
                            Icon(Icons.Rounded.CloudDownload, null, tint = PocketColors.accentSoft, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Update", fontSize = 12.sp, color = PocketColors.accentSoft)
                        }
                    }
                }
            }

            if (building) {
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
                    }
                }

                OutlinedButton(
                    onClick = onCancelBuild,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, PocketColors.danger)
                ) {
                    Icon(Icons.Rounded.Close, null, tint = PocketColors.danger, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Cancel", color = PocketColors.danger, fontWeight = FontWeight.SemiBold)
                }
            } else {
                val isExfatSelected = filesystem == VentoyFilesystem.EXFAT
                val maxLabelLen = if (isExfatSelected) 11 else 32
                val syncedMbLabel = remember(outputName, isExfatSelected) {
                    val raw = outputName.replace(Regex("(?i)\\.img$"), "")
                    if (isExfatSelected) {
                        IsoInspector.sanitizeFatLabel(raw, fallback = IsoInspector.DEFAULT_MULTIBOOT_EXFAT_LABEL, uppercase = false)
                    } else {
                        IsoInspector.sanitizeNtfsLabel(raw, fallback = IsoInspector.DEFAULT_MULTIBOOT_NTFS_LABEL)
                    }
                }
                UnifiedDriveNameField(
                    driveName = outputName.replace(Regex("(?i)\\.img$"), ""),
                    onDriveNameChange = { next -> outputName = next.replace(Regex("(?i)\\.img$"), "") },
                    placeholder = IsoInspector.DEFAULT_MULTIBOOT_FILE_BASE,
                    effectiveVolumeLabel = syncedMbLabel,
                    fsLabel = when (filesystem) {
                        VentoyFilesystem.EXFAT -> "exFAT"
                        VentoyFilesystem.NTFS -> "NTFS"
                        VentoyFilesystem.AUTO -> "Auto"
                    },
                    maxVolumeChars = maxLabelLen,
                    extraHint = if (filesystem == VentoyFilesystem.AUTO && syncedMbLabel.length > 11) {
                        "Auto Select clamps to 11 chars on exFAT or keeps full label on NTFS."
                    } else ""
                )

                // Drive Capacity Selector (matching Blank USB Drive layout: 2x3 presets + Custom MB/GB switch)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Drive Capacity (Sparse)", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                        Text(displaySize, style = MaterialTheme.typography.labelLarge, color = if (capacityInsufficient) PocketColors.danger else PocketColors.accentSoft)
                    }
                    val presets = listOf(
                        "8 GB" to 8192,
                        "16 GB" to 16384,
                        "32 GB" to 32768,
                        "64 GB" to 65536,
                        "128 GB" to 131072,
                        "Custom" to -1
                    )
                    presets.chunked(3).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { (label, mb) ->
                                val selected = if (mb == -1) isCustomSize else (!isCustomSize && selectedPresetMb == mb)
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .bounceClick {
                                            if (mb == -1) isCustomSize = true else {
                                                isCustomSize = false
                                                selectedPresetMb = mb
                                            }
                                        },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) PocketColors.accentBg else PocketColors.surfaceInput,
                                    border = BorderStroke(1.dp, if (selected) PocketColors.accent else PocketColors.border)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (selected) PocketColors.accentSoft else PocketColors.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = isCustomSize) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = customSizeText,
                                onValueChange = { input ->
                                    customSizeText = if (customUnit == MultiBootSizeUnit.GB) {
                                        input.filter { it.isDigit() || it == '.' }
                                    } else {
                                        input.filter { it.isDigit() }
                                    }
                                },
                                label = { Text("Size (${customUnit.label})") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = PocketColors.accent,
                                    unfocusedBorderColor = PocketColors.border,
                                    focusedContainerColor = PocketColors.surfaceInput,
                                    unfocusedContainerColor = PocketColors.surfaceInput,
                                    focusedTextColor = PocketColors.textPrimary,
                                    unfocusedTextColor = PocketColors.textPrimary
                                )
                            )

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = PocketColors.surfaceInput,
                                border = BorderStroke(0.5.dp, PocketColors.border)
                            ) {
                                Row(modifier = Modifier.padding(4.dp)) {
                                    MultiBootSizeUnit.entries.forEach { unit ->
                                        val active = customUnit == unit
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (active) PocketColors.accent else PocketColors.surfaceInput,
                                            modifier = Modifier.clickable {
                                                if (customUnit != unit) {
                                                    val cur = customSizeText.toDoubleOrNull()
                                                    customUnit = unit
                                                    if (cur != null && cur > 0.0) {
                                                        customSizeText = if (unit == MultiBootSizeUnit.GB) {
                                                            String.format(Locale.US, "%.1f", (cur / 1024.0).coerceAtLeast(1.0))
                                                                .removeSuffix(".0")
                                                        } else {
                                                            (cur * 1024.0).roundToInt().toString()
                                                        }
                                                    }
                                                }
                                            }
                                        ) {
                                            Text(
                                                text = unit.label,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (active) PocketColors.onAccent else PocketColors.textSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (capacityInsufficient) {
                        val presetHint = if (suggestedPresetGb != null && suggestedPresetGb != minRequiredGb) " (or tap $suggestedPresetGb GB)" else ""
                        val payloadDesc = if (includeInitial && initialIso != null) {
                            "${initialIso.name} (${UsbGadgetEngine.formatBytes(initialIso.sizeBytes)})" +
                                if (driversBytes > 0L) " + ${UsbGadgetEngine.formatBytes(driversBytes)} drivers" else ""
                        } else {
                            "selected Drivers folder (${UsbGadgetEngine.formatBytes(driversBytes)})"
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = PocketColors.dangerBg,
                            border = BorderStroke(0.75.dp, PocketColors.danger)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, null, tint = PocketColors.danger, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Too small for $payloadDesc. Note: Increase size to at least $minRequiredGb GB$presetHint.",
                                    fontSize = 11.sp,
                                    color = PocketColors.textPrimary
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PocketSectionHeader("Partition Scheme")
                    PartitionSchemeSelector(selected = scheme, onSelect = { scheme = it })
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PocketSectionHeader("ISO Partition Filesystem")
                    VentoyFilesystemSelector(selected = filesystem, onSelect = { filesystem = it })
                }

                val mbExpCnt = experience.activeCount()
                val mbTwkCnt = winUtil.activeCount()
                val mbDrvCnt = selectedDriverPackDirs.size + if (driversDir.isNotBlank()) 1 else 0
                val mbCustSummary = buildList {
                    if (mbExpCnt > 0) add("$mbExpCnt bypasses")
                    if (mbTwkCnt > 0) add("$mbTwkCnt tweaks")
                    if (mbDrvCnt > 0) add("$mbDrvCnt drivers")
                }.joinToString(" · ").ifBlank { "Optional · Stock (no tweaks)" }

                CollapsibleWindowsCustomizationCard(
                    title = "Windows Auto-Tweaks & Drivers",
                    summary = mbCustSummary,
                    hasActiveCustomizations = mbExpCnt > 0 || mbTwkCnt > 0 || mbDrvCnt > 0,
                    expanded = mbCustomExpanded,
                    onToggleExpanded = { mbCustomExpanded = !mbCustomExpanded }
                ) {
                WindowsTwoPaneCustomizer(
                    osKind = WindowsOsKind.WIN11, arch = "amd64", experience = experience, winUtil = winUtil, presets = presets,
                    systemTweaksPresets = systemTweaksPresets,
                    systemTweaksSearchHistory = systemTweaksSearchHistory,
                    showCa2023Option = false, showCustomScriptOption = false, defaultBrowseDir = defaultDir,
                    onExperienceChange = { experience = it }, onWinUtilChange = { winUtil = it },
                    onApplyPreset = { p ->
                        experience = experience.copy(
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
                        winUtil = WinUtilTweaksConfig.fromJsonString(p.winUtilJson, legacyClassicContextMenu = p.classicContextMenu)
                    },
                    onSavePreset = { n -> onSavePreset(AutounattendPreset(n, scheme.name, experience.bypassRequirements, experience.bypassMicrosoftAccount, experience.disableDataCollection, experience.disableBitLocker, experience.disableSponsoredApps, false, experience.skipWifiSetup, experience.createLocalUser, experience.localUsername, experience.skipOobe, experience.qolImprovements, experience.useCa2023Bootloaders, experience.applySkuSiPolicy, winUtil.toJsonString())) },
                    onDeletePreset = onDeletePreset,
                    onSaveSystemTweaksPreset = onSaveSystemTweaksPreset,
                    onDeleteSystemTweaksPreset = onDeleteSystemTweaksPreset,
                    onUpdateSearchHistory = onUpdateSearchHistory
                )
                DriverPackMultiSelectorSection(
                    packs = savedDriverPacks,
                    selectedPackDirs = selectedDriverPackDirs,
                    onTogglePack = { dir ->
                        selectedDriverPackDirs = if (dir in selectedDriverPackDirs) selectedDriverPackDirs - dir else selectedDriverPackDirs + dir
                    },
                    onOpenManager = { showBuilderPackManager = true }
                )
                Surface(modifier = Modifier.fillMaxWidth().bounceClick { showDriversPicker = true }, shape = RoundedCornerShape(12.dp), color = PocketColors.surfaceInput, border = BorderStroke(0.75.dp, if (driversDir.isNotBlank()) PocketColors.accent else PocketColors.border)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.FolderOpen, null, tint = PocketColors.accentSoft, modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Inject Windows Drivers Folder (Optional)", style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary)
                            Text(if (driversDir.isNotBlank()) driversDir.replace("/data/media/0", "/sdcard") else "Auto-loads .inf storage/Wi-Fi drivers automatically in WinPE", fontSize = 11.sp, color = if (driversDir.isNotBlank()) PocketColors.accentSoft else PocketColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (driversDir.isNotBlank()) { IconButton(onClick = { driversDir = "" }, modifier = Modifier.size(44.dp)) { Icon(Icons.Rounded.Close, "Clear", tint = PocketColors.textMuted, modifier = Modifier.size(15.dp)) } }
                        else Text("Browse", style = MaterialTheme.typography.labelSmall, color = PocketColors.accentSoft)
                    }
                }
                }

                if (initialIso != null) {
                    PocketGroupedCard(borderColor = PocketColors.accent.copy(alpha = 0.6f)) {
                        PocketToggleRow(
                            title = "Add ${initialIso.name} now",
                            subtitle = UsbGadgetEngine.formatBytes(initialIso.sizeBytes),
                            checked = includeInitial,
                            onCheckedChange = {
                                includeInitial = it
                                if (!it) moveInitial = false
                            },
                            activeColor = PocketColors.success
                        )
                        if (includeInitial) {
                            PocketHairlineDivider()
                            PocketToggleRow(
                                title = "Move instead of Copy",
                                subtitle = "Deletes source ISO after verified copy",
                                checked = moveInitial,
                                onCheckedChange = { moveInitial = it },
                                activeColor = PocketColors.warning
                            )
                        }
                    }
                }

                PocketGroupedCard {
                    PocketToggleRow(
                        title = "Mount as USB Drive when done",
                        subtitle = "Auto-mount as Writable USB when ready",
                        checked = autoMount,
                        onCheckedChange = { autoMount = it },
                        activeColor = PocketColors.success
                    )
                }

                if (capacityInsufficient) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = PocketColors.dangerBg,
                        border = BorderStroke(1.dp, PocketColors.danger)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, null, tint = PocketColors.danger, modifier = Modifier.size(18.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                val errTitle = if (includeInitial && initialIso != null) "Drive size is too small for this ISO" else "Drive size is too small for selected Drivers"
                                Text(errTitle, style = MaterialTheme.typography.labelLarge, color = PocketColors.danger)
                                val presetHint = if (suggestedPresetGb != null && suggestedPresetGb != minRequiredGb) " (or pick the $suggestedPresetGb GB preset)" else ""
                                val errDetail = if (includeInitial && initialIso != null) {
                                    val drvNote = if (driversBytes > 0L) " + ${UsbGadgetEngine.formatBytes(driversBytes)} drivers" else ""
                                    "${initialIso.name} is ${UsbGadgetEngine.formatBytes(initialIso.sizeBytes)}$drvNote, which will not fit inside a $displaySize drive. Note: Please increase Drive Capacity (Sparse) above to at least $minRequiredGb GB$presetHint to match your ISO size."
                                } else {
                                    "Your selected Drivers folder is ${UsbGadgetEngine.formatBytes(driversBytes)}, which will not fit inside a $displaySize drive. Note: Please increase Drive Capacity (Sparse) above to at least $minRequiredGb GB$presetHint."
                                }
                                Text(
                                    text = errDetail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PocketColors.textPrimary
                                )
                            }
                        }
                    }
                }

                if (targetExists) {
                    Surface(shape = RoundedCornerShape(10.dp), color = PocketColors.warningBg, border = BorderStroke(0.5.dp, PocketColors.warning)) {
                        Row(modifier = Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.WarningAmber, null, tint = PocketColors.warning, modifier = Modifier.size(16.dp))
                            Text("$resolvedOutName already exists in this folder and will be overwritten.", style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                        }
                    }
                }

            }

            Spacer(modifier = Modifier.height(12.dp))
                }

                if (!building) {
                    PocketStickyBottomBar(
                        summaryText = if (capacityInsufficient) "Drive too small · need at least $minRequiredGb GB" else "$displaySize sparse · ${scheme.label} · ${filesystem.label}",
                        summaryTint = if (capacityInsufficient) PocketColors.danger else PocketColors.textSecondary,
                        summaryIcon = if (capacityInsufficient) Icons.Rounded.ErrorOutline else Icons.Rounded.Layers
                    ) {
                        Button(
                            onClick = {
                                val cfg = VentoyBuildConfig(
                                    outputDir = defaultDir,
                                    outputName = finalImgName,
                                    sizeMb = effectiveSizeMb,
                                    scheme = scheme,
                                    filesystem = filesystem,
                                    win11BypassCheck = experience.bypassRequirements,
                                    win11BypassNro = experience.bypassMicrosoftAccount,
                                    experience = experience,
                                    winUtil = winUtil,
                                    driversDir = driversDir,
                                    extraDriverPackDirs = selectedDriverPackDirs.toList(),
                                    initialIsoToAdd = if (includeInitial) initialIso else null,
                                    moveInitialIso = includeInitial && moveInitial,
                                    autoMountAfterBuild = autoMount,
                                    volumeLabel = outputName.replace(Regex("(?i)\\.img$"), "").trim()
                                )
                                if (targetExists) {
                                    pendingOverwriteConfig = cfg
                                } else {
                                    onStartBuild(cfg)
                                }
                            },
                            enabled = assetInfo.ready && trimmedName.isNotBlank() && customValid && !updatingAssets && !capacityInsufficient,
                            modifier = Modifier.fillMaxWidth().height(PocketTokens.PrimaryButtonHeight),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                        ) {
                            Text(
                                text = if (capacityInsufficient) "Increase Drive Size (Need $minRequiredGb GB+)" else "Create $displaySize Multi-Boot Drive",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
            }
        }
    }

    pendingOverwriteConfig?.let { cfg ->
        PocketConfirmDialog(
            title = "Overwrite Existing Drive?",
            message = "$resolvedOutName already exists in this folder and all ISOs inside it will be replaced.",
            confirmLabel = "Overwrite & Create",
            onDismiss = { pendingOverwriteConfig = null },
            onConfirm = { onStartBuild(cfg) }
        )
    }

    if (showDriversPicker) RootFolderPickerSheet("Select Drivers Folder (WinPE)", "Packed into driver archive for Windows ISOs", driversDir.ifBlank { defaultDir }, { showDriversPicker = false }) { driversDir = it; showDriversPicker = false }
    if (showBuilderPackManager) {
        DriverPackManagerSheet(
            defaultDir = defaultDir,
            onDismiss = { showBuilderPackManager = false },
            onPacksChanged = { builderPackReloadNonce++ },
            onMessage = onMessage
        )
    }
}


