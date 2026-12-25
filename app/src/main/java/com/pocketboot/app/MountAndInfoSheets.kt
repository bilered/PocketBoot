package com.pocketboot.app

import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Storage
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Eject
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Window
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MountProtocolSheet(
    file: ImageFile,
    osType: IsoOsType,
    mountedLun: Int?,
    multiLunSupported: Boolean,
    primaryOccupied: Boolean,
    secondaryOccupied: Boolean,
    existingVentoyDrive: ImageFile?,
    initialRememberMode: Boolean,
    onDismiss: () -> Unit,
    onSelectProtocol: (MountMode, Int, Boolean) -> Unit,
    onUnmountThis: (Int) -> Unit,
    onOpenWindowsBuilder: () -> Unit,
    onOpenLinuxBuilder: () -> Unit,
    onOpenVentoyForIso: () -> Unit,
    onOpenVentoyManager: () -> Unit
) {
    val isIso = file.name.endsWith(".iso", ignoreCase = true)
    val isWindows = osType == IsoOsType.WINDOWS
    val isLinux = osType == IsoOsType.LINUX || osType == IsoOsType.UTILITY
    val isVentoy = osType == IsoOsType.VENTOY_IMAGE
    val exceedsKernelCdLimit = isIso && file.sizeBytes > IsoInspector.KERNEL_CDROM_MAX_BYTES

    val recommendedMode = when {
        isVentoy -> MountMode.USB_RW
        isLinux -> MountMode.USB_RO
        isIso && !exceedsKernelCdLimit -> MountMode.CDROM
        isIso -> MountMode.USB_RO
        else -> MountMode.USB_RW
    }
    var selectedLun by remember(file.path, mountedLun, primaryOccupied, secondaryOccupied) {
        mutableIntStateOf(
            when {
                mountedLun != null -> mountedLun
                primaryOccupied && multiLunSupported && !secondaryOccupied -> 1
                else -> 0
            }
        )
    }
    var showOtherModes by remember(osType) { mutableStateOf(!isWindows && !isLinux && !isVentoy) }
    var rememberForQuickMount by remember(file.path) { mutableStateOf(initialRememberMode) }
    var confirmLargeCdMount by remember { mutableStateOf(false) }
    val options = listOf(MountMode.CDROM, MountMode.USB_RO, MountMode.USB_RW)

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
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (mountedLun != null) PocketColors.successBg else PocketColors.surfaceSubtle),
                    contentAlignment = Alignment.Center
                ) {
                    PocketOsIcon(
                        osType = osType,
                        fileName = file.name,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = when {
                            mountedLun != null -> "Mounted on LUN $mountedLun"
                            isVentoy -> "Multi-Boot Drive"
                            isWindows -> "Windows ISO"
                            osType == IsoOsType.UTILITY -> "Rescue / Tool ISO"
                            isLinux -> "Linux ISO"
                            else -> "Mount Drive"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = PocketColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${file.name} · ${UsbGadgetEngine.formatBytes(file.sizeBytes)}",
                        style = PocketColors.monoStyle,
                        color = PocketColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (mountedLun != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PocketColors.successBg,
                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.success)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = PocketColors.success, modifier = Modifier.size(19.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Active on LUN $mountedLun", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                            Text("Eject or select another mode to switch", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                        }
                        Button(
                            onClick = { onUnmountThis(mountedLun) },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PocketColors.danger, contentColor = PocketColors.onDanger)
                        ) {
                            Text("Eject", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Segmented Multi-LUN Slot Picker
            if (multiLunSupported) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = PocketColors.surfaceInput,
                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        listOf(0 to "Primary (LUN 0)", 1 to "Secondary (LUN 1)").forEach { (slot, label) ->
                            val selected = selectedLun == slot
                            val occupied = if (slot == 0) primaryOccupied else secondaryOccupied
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) PocketColors.surfaceSubtle else Color.Transparent)
                                    .clickable { selectedLun = slot }
                                    .padding(vertical = 8.dp, horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) PocketColors.textPrimary else PocketColors.textSecondary
                                )
                                Text(
                                    text = if (occupied) "In use" else "Free",
                                    fontSize = 11.sp,
                                    color = if (occupied) PocketColors.warning else PocketColors.textMuted
                                )
                            }
                        }
                    }
                }
            }

            if (isVentoy) {
                MountActionCard(
                    icon = Icons.Rounded.Usb,
                    title = "Mount to PC",
                    badge = "Recommended",
                    subtitle = "Writable USB · boots all over 2.2 GB Windows & Linux ISOs cleanly",
                    highlighted = true,
                    onClick = { onSelectProtocol(MountMode.USB_RW, selectedLun, rememberForQuickMount) }
                )
                MountActionCard(
                    icon = Icons.Rounded.Layers,
                    title = "Manage ISOs",
                    badge = null,
                    subtitle = "Add, move, or remove ISOs and Win 11 bypasses",
                    highlighted = false,
                    onClick = onOpenVentoyManager
                )
                TextButton(
                    onClick = { showOtherModes = !showOtherModes },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        text = if (showOtherModes) "Hide read-only mode" else "Mount as Read-Only USB (write-protected)",
                        fontSize = 12.sp,
                        color = PocketColors.textSecondary
                    )
                }
            } else if (isWindows) {
                if (exceedsKernelCdLimit) {
                    Text(
                        text = "Over 2.2 GB — use Windows USB Builder or Multi-Boot (Android caps raw Virtual CD at 2.2 GB).",
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketColors.warning
                    )
                }

                MountActionCard(
                    icon = Icons.Rounded.Window,
                    title = "Windows USB Builder",
                    badge = "NTFS Boot",
                    subtitle = "GPT (UEFI) or MBR (Legacy BIOS) with Win 11 bypasses",
                    highlighted = exceedsKernelCdLimit,
                    onClick = onOpenWindowsBuilder
                )
                MountActionCard(
                    icon = Icons.Rounded.Layers,
                    title = if (existingVentoyDrive != null) "Add to Multi-Boot Drive" else "Create Multi-Boot Drive",
                    badge = "No Extract",
                    subtitle = if (existingVentoyDrive != null) {
                        "Copy or move into ${existingVentoyDrive.name}"
                    } else {
                        "Boot raw over 2.2 GB ISOs directly in UEFI & BIOS"
                    },
                    highlighted = false,
                    onClick = onOpenVentoyForIso
                )
                if (!exceedsKernelCdLimit) {
                    MountActionCard(
                        icon = Icons.Rounded.Album,
                        title = "Mount as Virtual CD",
                        badge = "Instant",
                        subtitle = "Under 2.2 GB — boots directly with zero extra space",
                        highlighted = true,
                        onClick = { onSelectProtocol(MountMode.CDROM, selectedLun, rememberForQuickMount) }
                    )
                }
                TextButton(
                    onClick = { showOtherModes = !showOtherModes },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        text = if (showOtherModes) "Hide raw mount modes" else "Raw mount modes",
                        fontSize = 12.sp,
                        color = PocketColors.textSecondary
                    )
                }
            } else if (isLinux) {
                MountActionCard(
                    icon = Icons.Rounded.Usb,
                    title = "Mount as Read-Only USB",
                    badge = "Recommended",
                    subtitle = "No size cap · boots hybrid Linux ISOs on UEFI & BIOS",
                    highlighted = true,
                    onClick = { onSelectProtocol(MountMode.USB_RO, selectedLun, rememberForQuickMount) }
                )
                MountActionCard(
                    icon = Icons.Rounded.Terminal,
                    title = "Linux & Tool USB Builder",
                    badge = "2 Modes",
                    subtitle = "With Persistence (ext4) or Without Persistence (FAT32/DD)",
                    highlighted = false,
                    onClick = onOpenLinuxBuilder
                )
                MountActionCard(
                    icon = Icons.Rounded.Layers,
                    title = if (existingVentoyDrive != null) "Add to ${existingVentoyDrive.name}" else "Create Multi-Boot Drive",
                    badge = null,
                    subtitle = "Keep multiple OS ISOs in one bootable image",
                    highlighted = false,
                    onClick = onOpenVentoyForIso
                )
                TextButton(
                    onClick = { showOtherModes = !showOtherModes },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        text = if (showOtherModes) "Hide other modes" else "Other mount modes",
                        fontSize = 12.sp,
                        color = PocketColors.textSecondary
                    )
                }
            }

            AnimatedVisibility(visible = showOtherModes) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val modesToShow = when {
                        isVentoy -> listOf(MountMode.USB_RO)
                        isWindows && exceedsKernelCdLimit -> listOf(MountMode.CDROM, MountMode.USB_RO, MountMode.USB_RW)
                        isWindows -> listOf(MountMode.USB_RO, MountMode.USB_RW)
                        isLinux -> listOf(MountMode.CDROM, MountMode.USB_RW)
                        else -> options
                    }
                    modesToShow.forEach { mode ->
                        val isRec = !isWindows && !isLinux && !isVentoy && mode == recommendedMode
                        val isTruncatedCd = mode == MountMode.CDROM && exceedsKernelCdLimit
                        val icon = when (mode) {
                            MountMode.CDROM -> Icons.Rounded.Album
                            MountMode.USB_RO -> Icons.Rounded.Usb
                            else -> Icons.Rounded.Edit
                        }
                        MountActionCard(
                            icon = icon,
                            title = mode.friendlyTitle,
                            badge = when {
                                isTruncatedCd -> ">2.2 GB Cap"
                                isRec -> "Recommended"
                                else -> null
                            },
                            subtitle = if (isTruncatedCd) "Android truncates Virtual CD at 2.2 GB" else mode.helperText,
                            highlighted = isRec,
                            warning = isTruncatedCd,
                            onClick = {
                                if (isTruncatedCd) confirmLargeCdMount = true
                                else onSelectProtocol(mode, selectedLun, rememberForQuickMount)
                            }
                        )
                    }
                }
            }

            PocketToggleRow(
                title = "Remember mode for 1-tap mount",
                subtitle = "Tap Mount on Drives to reuse this mode next time",
                checked = rememberForQuickMount,
                onCheckedChange = { rememberForQuickMount = it }
            )

            Spacer(modifier = Modifier.height(22.dp))
        }
    }

    if (confirmLargeCdMount) {
        PocketConfirmDialog(
            title = "Mount >2.2 GB ISO as Virtual CD?",
            message = "Android's USB CD-ROM driver truncates images above 2.2 GB, so boot will likely fail. Use Windows USB Builder or Read-Only USB instead unless you specifically want to test CD mode.",
            confirmLabel = "Mount Anyway",
            destructive = true,
            onDismiss = { confirmLargeCdMount = false },
            onConfirm = { onSelectProtocol(MountMode.CDROM, selectedLun, rememberForQuickMount) }
        )
    }
}

@Composable
private fun MountActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .bounceClick(enabled = enabled) { onClick() }
            .padding(horizontal = 13.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = PocketColors.textSecondary,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = PocketColors.textMuted)
        }
    }
}

@Composable
private fun MountActionCard(
    icon: ImageVector,
    title: String,
    badge: String?,
    subtitle: String,
    highlighted: Boolean,
    warning: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .bounceClick(enabled = enabled) { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) PocketColors.accentBg else PocketColors.surfaceInput,
        border = BorderStroke(
            if (highlighted) 1.dp else 0.5.dp,
            when {
                warning -> PocketColors.warning
                highlighted -> PocketColors.accent
                else -> PocketColors.border
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (highlighted) PocketColors.accent else PocketColors.surfaceSubtle),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (highlighted) PocketColors.onAccent else PocketColors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(title, style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                    if (!badge.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = if (warning) PocketColors.warningBg else PocketColors.successBg
                        ) {
                            Text(
                                text = badge,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (warning) PocketColors.warning else PocketColors.success
                            )
                        }
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (warning) PocketColors.warning else PocketColors.textSecondary
                )
            }
        }
    }
}

@Composable
internal fun FirstLaunchFolderDialog(
    onConfirm: (String) -> Unit
) {
    val presets = listOf(
        Triple("PocketBoot folder (Recommended)", "/sdcard/PocketBoot", "/data/media/0/PocketBoot"),
        Triple("Custom folder", "Pick or enter any folder path", "CUSTOM")
    )
    var selectedOption by remember { mutableStateOf(presets[0].third) }
    var customPath by remember { mutableStateOf("/sdcard/MyISOs") }
    var showFolderBrowser by remember { mutableStateOf(false) }

    val customResolved = UsbGadgetEngine.resolveDirectPath(customPath.trim())
    val customValid = selectedOption != "CUSTOM" ||
        (customPath.trim().isNotEmpty() && ShellSafety.isCleanAbsolutePath(customResolved))

    AlertDialog(
        onDismissRequest = {},
        containerColor = PocketColors.surfaceCard,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Choose default folder", style = MaterialTheme.typography.titleLarge, color = PocketColors.textPrimary)
                Text(
                    text = "Where PocketBoot saves downloaded ISOs and blank drives. Change anytime in Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PocketColors.textMuted
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                presets.forEach { (label, subtitle, value) ->
                    val isSelected = selectedOption == value
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(PocketTokens.CardRadius))
                            .bounceClick { selectedOption = value },
                        shape = RoundedCornerShape(PocketTokens.CardRadius),
                        color = if (isSelected) PocketColors.accentBg else PocketColors.surfaceInput,
                        border = BorderStroke(
                            width = if (isSelected) 1.25.dp else 0.5.dp,
                            color = if (isSelected) PocketColors.accent else PocketColors.border
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (value == "CUSTOM") Icons.Rounded.Edit else Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = if (isSelected) PocketColors.accentSoft else PocketColors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PocketColors.textPrimary
                                )
                                Text(
                                    text = subtitle,
                                    style = if (value == "CUSTOM") MaterialTheme.typography.bodySmall else PocketColors.monoStyle,
                                    color = PocketColors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = if (isSelected) "Selected" else null,
                                tint = if (isSelected) PocketColors.accent else PocketColors.textMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                if (selectedOption == "CUSTOM") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customPath,
                                onValueChange = { customPath = it },
                                placeholder = { Text("/sdcard/MyISOs") },
                                isError = !customValid,
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(PocketTokens.ButtonRadius)
                            )
                            Button(
                                onClick = { showFolderBrowser = true },
                                modifier = Modifier.height(52.dp),
                                shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PocketColors.surfaceSubtle,
                                    contentColor = PocketColors.textPrimary
                                )
                            ) {
                                Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Browse", fontSize = 12.sp)
                            }
                        }
                        if (!customValid) {
                            Text(
                                text = "Enter a clean absolute path (no '..' or shell symbols).",
                                style = MaterialTheme.typography.labelSmall,
                                color = PocketColors.danger
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chosen = if (selectedOption == "CUSTOM") {
                        customResolved.ifBlank { "/data/media/0/PocketBoot" }
                    } else {
                        selectedOption
                    }
                    onConfirm(chosen)
                },
                enabled = customValid,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PocketColors.accent,
                    contentColor = PocketColors.onAccent
                )
            ) {
                Text("Continue", fontWeight = FontWeight.SemiBold)
            }
        }
    )
    if (showFolderBrowser) {
        RootFolderPickerSheet(
            title = "Select Startup Folder",
            subtitle = "Choose or create your PocketBoot ISO folder",
            initialDir = customResolved.ifBlank { "/data/media/0" },
            onDismiss = { showFolderBrowser = false },
            onSelectFolder = { chosen ->
                customPath = chosen.replaceFirst("/data/media/0", "/sdcard")
                selectedOption = "CUSTOM"
                showFolderBrowser = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FileInfoBottomSheet(
    file: ImageFile,
    mountedLun: Int?,
    osType: IsoOsType,
    hasRoot: Boolean,
    busy: Boolean,
    rememberedModeLabel: String?,
    onDismiss: () -> Unit,
    onOpenMountSheet: () -> Unit,
    onUnmountThis: (Int) -> Unit,
    onOpenWindowsBuilder: () -> Unit,
    onOpenLinuxBuilder: () -> Unit,
    onOpenVentoyManager: () -> Unit,
    onOpenImageExplorer: () -> Unit,
    onOpenDecompress: () -> Unit,
    onOpenOtgFlasherForFile: () -> Unit,
    onClearRememberedMode: () -> Unit,
    onRequestRename: () -> Unit,
    onRemoveFromList: () -> Unit,
    onRequestDelete: () -> Unit,
    onImageChanged: () -> Unit = {},
    onMessage: (String, Boolean) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sha256 by remember(file.path) { mutableStateOf<String?>(null) }
    var catalogMatch by remember(file.path) { mutableStateOf<CatalogShaMatch?>(null) }
    var hashing by remember(file.path) { mutableStateOf(false) }
    var formatting by remember(file.path) { mutableStateOf(false) }
    var growing by remember(file.path) { mutableStateOf(false) }
    var showFormatPicker by remember(file.path) { mutableStateOf(false) }
    var showGrowPicker by remember(file.path) { mutableStateOf(false) }
    var pendingFormatFs by remember(file.path) { mutableStateOf<BlankDriveFilesystem?>(null) }
    var bootReport by remember(file.path) { mutableStateOf<BootReadinessReport?>(null) }
    var reportNonce by remember(file.path) { mutableIntStateOf(0) }
    val isActive = mountedLun != null
    val isIso = file.name.endsWith(".iso", true)
    val isCompressed = osType == IsoOsType.COMPRESSED_IMAGE || IsoInspector.isCompressedImageName(file.name)

    LaunchedEffect(file.path, isCompressed, reportNonce) {
        bootReport = if (isCompressed) null else IsoInspector.inspectBootReadiness(context, file.path, file.sizeBytes)
    }

    PocketModalBottomSheet(
        onDismissRequest = { if (!hashing && !formatting && !growing) onDismiss() },
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { !hashing && !formatting }
        ),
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
            val fileSpec = PocketSmartIcons.forFile(osType, file.name, isActive = isActive)
            val sheetIcon = if (fileSpec.icon == Icons.Rounded.Storage && file.name.endsWith(".img", ignoreCase = true)) {
                Icons.Rounded.SdStorage
            } else {
                fileSpec.icon
            }
            PocketSheetHeader(
                icon = sheetIcon,
                tint = if (isActive) PocketColors.success else PocketColors.textPrimary,
                iconBg = if (isActive) PocketColors.successBg else PocketColors.surfaceSubtle,
                title = file.name,
                subtitle = if (isActive) "Mounted · LUN $mountedLun" else "${osType.displayType} · ${UsbGadgetEngine.formatBytes(file.sizeBytes)}",
                subtitleMono = true
            )

            // Primary Action Row
            if (isCompressed) {
                Button(
                    onClick = onOpenDecompress,
                    enabled = !busy && hasRoot,
                    modifier = Modifier.fillMaxWidth().height(PocketTokens.PrimaryButtonHeight),
                    shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) {
                    Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(7.dp))
                    Text("Decompress to ${CompressedImageEngine.targetExtensionFor(file.name)}", fontWeight = FontWeight.SemiBold)
                }
            } else if (mountedLun != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onUnmountThis(mountedLun) },
                        enabled = !busy && hasRoot,
                        modifier = Modifier.weight(1.2f).height(PocketTokens.PrimaryButtonHeight),
                        shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                        colors = ButtonDefaults.buttonColors(containerColor = PocketColors.danger, contentColor = PocketColors.onDanger)
                    ) {
                        Icon(Icons.Rounded.Eject, null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Eject LUN $mountedLun", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = onOpenMountSheet,
                        enabled = !busy && hasRoot,
                        modifier = Modifier.weight(1f).height(PocketTokens.PrimaryButtonHeight),
                        shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, null, tint = PocketColors.textPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Switch", color = PocketColors.textPrimary, fontSize = 13.sp)
                    }
                }
            } else {
                Button(
                    onClick = onOpenMountSheet,
                    enabled = !busy && hasRoot,
                    modifier = Modifier.fillMaxWidth().height(PocketTokens.PrimaryButtonHeight),
                    shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) {
                    Icon(Icons.Rounded.Usb, null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(7.dp))
                    Text("Mount to PC", fontWeight = FontWeight.SemiBold)
                }
            }

            // OS-Specific & Image Tools (grouped cleanly with subtle border + hairline dividers)
            val toolsEnabled = !busy && !hashing && !formatting && !growing
            val hasOsTool = osType == IsoOsType.WINDOWS || osType == IsoOsType.LINUX || osType == IsoOsType.UTILITY || osType == IsoOsType.VENTOY_IMAGE
            val hasImgExplore = !isCompressed && file.name.endsWith(".img", ignoreCase = true)
            val hasFormatImg = hasImgExplore && mountedLun == null && hasRoot && file.sizeBytes >= 16L * 1024L * 1024L
            if (hasOsTool || hasImgExplore || hasRoot) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(PocketTokens.CardRadius),
                    color = PocketColors.surfaceInput,
                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        var renderedAny = false
                        when (osType) {
                            IsoOsType.WINDOWS -> {
                                MountActionRow(Icons.Rounded.Build, "Windows USB Builder", "GPT or MBR with bypasses & Driver folder injection", toolsEnabled, onOpenWindowsBuilder)
                                renderedAny = true
                            }
                            IsoOsType.LINUX, IsoOsType.UTILITY -> {
                                MountActionRow(Icons.Rounded.Terminal, "Linux & Tool USB Builder", "With persistence or standard FAT32/DD", toolsEnabled, onOpenLinuxBuilder)
                                renderedAny = true
                            }
                            IsoOsType.VENTOY_IMAGE -> {
                                MountActionRow(Icons.Rounded.Layers, "Manage ISOs", "Add, move, or remove ISOs inside this drive", toolsEnabled, onOpenVentoyManager)
                                renderedAny = true
                            }
                            else -> {}
                        }
                        if (hasImgExplore) {
                            if (renderedAny) PocketHairlineDivider()
                            MountActionRow(Icons.Rounded.FolderOpen, "Explore files inside .img", "Browse, import, export, or delete on phone", toolsEnabled, onOpenImageExplorer)
                            renderedAny = true
                        }
                        if (hasFormatImg) {
                            if (renderedAny) PocketHairlineDivider()
                            MountActionRow(
                                Icons.Rounded.SdStorage,
                                when {
                                    formatting -> "Formatting image…"
                                    growing -> "Resizing image…"
                                    else -> "Resize .img (Grow / Shrink)"
                                },
                                "Slider & manual size — preserves data where supported",
                                toolsEnabled,
                                { showGrowPicker = true }
                            )
                            PocketHairlineDivider()
                            MountActionRow(
                                Icons.Rounded.SdStorage,
                                if (formatting) "Formatting image…" else "Format / Re-format .img",
                                "Wipe and create a clean exFAT, FAT32, or NTFS partition",
                                toolsEnabled,
                                { showFormatPicker = true }
                            )
                            renderedAny = true
                        }
                        if (hasRoot) {
                            if (renderedAny) PocketHairlineDivider()
                            MountActionRow(
                                Icons.Rounded.Usb,
                                "Flash to USB-C OTG drive",
                                if (isCompressed) "Streams directly onto a physical USB drive" else "Erase & write to a physical USB-C drive",
                                toolsEnabled,
                                onOpenOtgFlasherForFile
                            )
                        }
                    }
                }
            }

            // Boot Readiness Inspector Card (hidden for compressed archives)
            if (!isCompressed) Surface(
                shape = RoundedCornerShape(12.dp),
                color = PocketColors.surfaceInput,
                border = BorderStroke(PocketTokens.CardBorderWidth, if (bootReport?.isBootReady == true) PocketColors.success.copy(alpha = 0.6f) else PocketColors.border)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Boot readiness", style = MaterialTheme.typography.labelSmall, color = PocketColors.textMuted)
                        val rpt = bootReport
                        if (rpt == null) {
                            Text("Inspecting…", style = PocketColors.monoStyle, color = PocketColors.textMuted)
                        } else {
                            val isFormattedData = !rpt.isBootReady &&
                                rpt.filesystem in setOf("exFAT", "FAT32", "NTFS", "ext4")
                            val badgeLabel = when {
                                rpt.isBootReady -> "Boot Ready"
                                isFormattedData -> "Data Drive"
                                else -> "Unformatted"
                            }
                            val badgeBg = when {
                                rpt.isBootReady -> PocketColors.successBg
                                isFormattedData -> PocketColors.infoBlueBg
                                else -> PocketColors.warningBg
                            }
                            val badgeFg = when {
                                rpt.isBootReady -> PocketColors.success
                                isFormattedData -> PocketColors.infoBlue
                                else -> PocketColors.warning
                            }
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = badgeBg
                            ) {
                                Text(
                                    text = badgeLabel,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeFg
                                )
                            }
                        }
                    }
                    bootReport?.let { rpt ->
                        Text("${rpt.partitionScheme} · ${rpt.filesystem}", style = PocketColors.monoStyle, color = PocketColors.textPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                "UEFI x64" to rpt.hasUefiX64,
                                "UEFI ARM64" to rpt.hasUefiArm64,
                                "Legacy BIOS" to rpt.hasLegacyBios
                            ).forEach { (lbl, ok) ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (ok) PocketColors.successBg else PocketColors.surfaceSubtle
                                ) {
                                    Text(
                                        text = if (ok) "✓ $lbl" else lbl,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (ok) PocketColors.success else PocketColors.textMuted
                                    )
                                }
                            }
                        }
                        Text(rpt.summaryNote, style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                        val isUnformattedImg = !rpt.isBootReady &&
                            rpt.filesystem !in setOf("exFAT", "FAT32", "NTFS", "ext4") &&
                            hasFormatImg
                        if (isUnformattedImg) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Surface(
                                    modifier = Modifier.weight(1f).bounceClick(enabled = toolsEnabled) { showFormatPicker = true },
                                    shape = RoundedCornerShape(PocketTokens.CompactButtonRadius),
                                    color = PocketColors.accentBg,
                                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.accent)
                                ) {
                                    Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                        Text("Format .img", style = MaterialTheme.typography.labelMedium, color = PocketColors.accentSoft, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                Surface(
                                    modifier = Modifier.weight(1f).bounceClick(enabled = toolsEnabled) { showGrowPicker = true },
                                    shape = RoundedCornerShape(PocketTokens.CompactButtonRadius),
                                    color = PocketColors.surfaceSubtle,
                                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                                ) {
                                    Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                        Text("Resize .img", style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (rememberedModeLabel != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = PocketColors.accentBg,
                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.accent)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("1-Tap Quick Mount: $rememberedModeLabel", style = MaterialTheme.typography.labelMedium, color = PocketColors.accentSoft)
                        TextButton(onClick = onClearRememberedMode, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                            Text("Clear", fontSize = 11.5.sp, color = PocketColors.textPrimary)
                        }
                    }
                }
            }

            // Compact Metadata Surface
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = PocketColors.surfaceInput,
                border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    InfoRow("Path", file.path)
                    val sizeLine = if (file.isSparseSaved) {
                        "${UsbGadgetEngine.formatBytes(file.actualDiskBytes)} on disk · ${UsbGadgetEngine.formatBytes(file.sizeBytes)} virtual"
                    } else {
                        UsbGadgetEngine.formatBytes(file.sizeBytes)
                    }
                    InfoRow("Folder & Size", "${file.folderLabel} · $sizeLine")
                }
            }

            // Checksum Row
            val resolvedSha = sha256
            if (resolvedSha != null) {
                var expectedShaInput by remember(file.path) { mutableStateOf("") }
                val shaCompareResult = remember(resolvedSha, expectedShaInput) {
                    IsoInspector.compareSha256(resolvedSha, expectedShaInput)
                }
                PocketGroupedCard(
                    borderColor = when (shaCompareResult) {
                        true -> PocketColors.success
                        false -> PocketColors.danger
                        null -> PocketColors.border
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("SHA-256", style = MaterialTheme.typography.labelSmall, color = PocketColors.textMuted)
                                when (shaCompareResult) {
                                    true -> PocketStatusBadge("MATCH", PocketColors.success, PocketColors.successBg)
                                    false -> PocketStatusBadge("MISMATCH", PocketColors.danger, PocketColors.dangerBg)
                                    null -> Unit
                                }
                            }
                            Text(resolvedSha, style = PocketColors.monoStyle, color = PocketColors.textPrimary)
                            catalogMatch?.let { m ->
                                PocketStatusBadge("Official Match · ${m.title}", PocketColors.success, PocketColors.successBg)
                            }
                        }
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(ClipboardManager::class.java)
                                cm?.setPrimaryClip(ClipData.newPlainText("SHA-256", resolvedSha))
                                onMessage("SHA-256 copied.", false)
                            }
                        ) {
                            Icon(Icons.Rounded.ContentCopy, "Copy", tint = PocketColors.accentSoft, modifier = Modifier.size(17.dp))
                        }
                    }
                    PocketHairlineDivider()
                    OutlinedTextField(
                        value = expectedShaInput,
                        onValueChange = { expectedShaInput = it },
                        placeholder = { Text("Paste expected SHA-256 to compare…", fontSize = 12.sp, color = PocketColors.textMuted) },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(ClipboardManager::class.java)
                                    val clip = runCatching {
                                        val pc = cm?.primaryClip
                                        if (pc != null && pc.itemCount > 0) pc.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim() else ""
                                    }.getOrDefault("")
                                    if (clip.isNotBlank()) expectedShaInput = clip
                                }
                            ) {
                                Icon(Icons.Rounded.ContentPaste, "Paste hash", tint = PocketColors.accentSoft, modifier = Modifier.size(17.dp))
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PocketColors.accent,
                            unfocusedBorderColor = PocketColors.border,
                            focusedContainerColor = PocketColors.surfaceInput,
                            unfocusedContainerColor = PocketColors.surfaceInput
                        )
                    )
                }
            } else {
                Button(
                    onClick = {
                        scope.launch {
                            hashing = true
                            try {
                                val computed = UsbGadgetEngine.computeSha256(file.path)
                                sha256 = computed
                                if (computed == null) {
                                    onMessage("Could not calculate SHA-256.", true)
                                } else {
                                    catalogMatch = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        CatalogShaMatcher.findOfficialMatch(context, computed)
                                    }
                                    catalogMatch?.let { m -> onMessage("Official match: ${m.title}", false) }
                                }
                            } finally {
                                hashing = false
                            }
                        }
                    },
                    enabled = !hashing,
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PocketColors.surfaceSubtle,
                        contentColor = PocketColors.textPrimary
                    )
                ) {
                    if (hashing) {
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = PocketColors.accent)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Calculating SHA-256…", fontSize = 12.5.sp, color = PocketColors.textPrimary)
                    } else {
                        Icon(Icons.Rounded.Fingerprint, null, tint = PocketColors.textSecondary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Verify SHA-256", fontSize = 12.5.sp, color = PocketColors.textPrimary)
                    }
                }
            }

            PocketHairlineDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRequestRename,
                    enabled = !busy && !hashing,
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                    shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PocketColors.surfaceSubtle,
                        contentColor = PocketColors.textPrimary
                    )
                ) {
                    Icon(Icons.Rounded.DriveFileRenameOutline, null, tint = PocketColors.textSecondary, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Rename", color = PocketColors.textPrimary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                Button(
                    onClick = onRemoveFromList,
                    enabled = !busy && !hashing && mountedLun == null,
                    modifier = Modifier.weight(1f).heightIn(min = PocketTokens.MinTouchTarget),
                    shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PocketColors.surfaceSubtle,
                        contentColor = PocketColors.textPrimary
                    )
                ) {
                    Icon(Icons.Rounded.VisibilityOff, null, tint = if (mountedLun == null) PocketColors.textSecondary else PocketColors.textMuted, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Hide", color = if (mountedLun == null) PocketColors.textPrimary else PocketColors.textMuted, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                Button(
                    onClick = onRequestDelete,
                    enabled = !busy && !hashing && !formatting && !growing,
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.dangerBg, contentColor = PocketColors.danger)
                ) {
                    Icon(Icons.Rounded.DeleteForever, null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Delete", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Spacer(modifier = Modifier.height(22.dp))
        }
    }

    if (showFormatPicker) {
        val imgSizeMb = (file.sizeBytes / (1024L * 1024L)).toInt()
        AlertDialog(
            onDismissRequest = { showFormatPicker = false },
            containerColor = PocketColors.surfaceCard,
            title = { Text("Format ${file.name}", color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Choose a filesystem. All existing files inside this .img will be erased.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketColors.textSecondary
                    )
                    listOf(BlankDriveFilesystem.EXFAT, BlankDriveFilesystem.FAT32, BlankDriveFilesystem.NTFS).forEach { fs ->
                        val supported = fs.supportsSizeMb(imgSizeMb)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (supported) 1f else 0.45f)
                                .bounceClick {
                                    if (supported) {
                                        showFormatPicker = false
                                        pendingFormatFs = fs
                                    }
                                },
                            shape = RoundedCornerShape(PocketTokens.InnerCardRadius),
                            color = PocketColors.surfaceInput,
                            border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(fs.label, style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                                Text(
                                    if (supported) fs.summary else "Requires 64 MB–32 GB image size.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PocketColors.textSecondary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFormatPicker = false }) {
                    Text("Cancel", color = PocketColors.textSecondary)
                }
            }
        )
    }

    if (showGrowPicker) {
        val currentMb = (file.sizeBytes / (1024L * 1024L)).toInt().coerceAtLeast(64)
        val rptFs = bootReport?.filesystem.orEmpty()
        val canShrinkSafe = rptFs.equals("NTFS", true) ||
            rptFs.equals("ext4", true) ||
            rptFs.equals("Unformatted", true) ||
            rptFs.contains("Raw", true)
        val sliderMinMb = if (canShrinkSafe) 64 else currentMb
        val sliderMaxMb = maxOf(currentMb + 16384, (currentMb * 2).coerceAtMost(65536)).coerceAtLeast(sliderMinMb + 64)
        var targetMb by remember(file.path) { mutableIntStateOf(currentMb) }
        var sizeUnit by remember(file.path) { mutableStateOf(if (currentMb >= 1024) "GB" else "MB") }
        var sizeInput by remember(file.path) {
            mutableStateOf(
                if (currentMb >= 1024) String.format(java.util.Locale.US, "%.2f", currentMb / 1024.0).trimEnd('0').trimEnd('.')
                else currentMb.toString()
            )
        }
        val deltaMb = targetMb - currentMb
        val isShrink = deltaMb < 0
        val parsedStrictMb: Int? = run {
            val trimmed = sizeInput.trim()
            if (trimmed.isEmpty() || trimmed.count { it == '.' } > 1 || trimmed == ".") null
            else {
                val num = trimmed.toDoubleOrNull()
                if (num == null || !num.isFinite() || num <= 0.0) null
                else if (sizeUnit == "GB") kotlin.math.round(num * 1024.0).toInt()
                else trimmed.toIntOrNull()
            }
        }
        val inputValid = parsedStrictMb != null && parsedStrictMb in sliderMinMb..131072 && targetMb == parsedStrictMb && deltaMb != 0
        val fsNote = when {
            rptFs.equals("NTFS", true) -> "NTFS — supports safe grow & shrink without formatting (uses ntfsresize)."
            rptFs.equals("ext4", true) -> "ext4 — supports grow & shrink if resize2fs is available."
            rptFs.equals("Unformatted", true) || rptFs.contains("Raw", true) -> "Raw / Unformatted — grow & shrink freely."
            else -> "${rptFs.ifBlank { "Current FS" }} — grow is supported; shrink is locked to prevent data loss without formatting."
        }
        AlertDialog(
            onDismissRequest = { if (!growing) showGrowPicker = false },
            containerColor = PocketColors.surfaceCard,
            title = { Text("Resize ${file.name}", color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Current: ${UsbGadgetEngine.formatBytes(file.sizeBytes)}",
                        style = PocketColors.monoStyle,
                        color = PocketColors.textSecondary
                    )
                    Text(fsNote, style = MaterialTheme.typography.bodySmall, color = PocketColors.textMuted)
                    PocketSegmentedControl(
                        options = listOf("MB", "GB"),
                        selected = sizeUnit,
                        labelFor = { it },
                        onSelect = { newUnit ->
                            if (newUnit != sizeUnit) {
                                sizeUnit = newUnit
                                sizeInput = if (newUnit == "GB") {
                                    String.format(java.util.Locale.US, "%.2f", targetMb / 1024.0).trimEnd('0').trimEnd('.')
                                } else targetMb.toString()
                            }
                        }
                    )
                    OutlinedTextField(
                        value = sizeInput,
                        onValueChange = { raw ->
                            val filtered = raw.filter { it.isDigit() || (sizeUnit == "GB" && it == '.') }
                            val clean = buildString {
                                var seenDot = false
                                for (ch in filtered) {
                                    if (ch == '.') {
                                        if (seenDot) continue
                                        seenDot = true
                                    }
                                    append(ch)
                                }
                            }.take(8)
                            sizeInput = clean
                            val num = if (clean.isEmpty() || clean == ".") null else clean.toDoubleOrNull()
                            if (num != null && num.isFinite() && num > 0.0) {
                                val parsedMb = if (sizeUnit == "GB") kotlin.math.round(num * 1024.0).toInt() else num.toInt()
                                targetMb = parsedMb.coerceIn(64, 131072)
                            }
                        },
                        label = { Text("Target size ($sizeUnit)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = if (sizeUnit == "GB") KeyboardType.Decimal else KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        colors = pocketTextFieldColors()
                    )
                    Slider(
                        value = targetMb.coerceIn(sliderMinMb, sliderMaxMb).toFloat(),
                        onValueChange = { v ->
                            val snapped = ((v / 64f).let { kotlin.math.round(it) } * 64f).toInt().coerceIn(sliderMinMb, sliderMaxMb)
                            targetMb = snapped
                            sizeInput = if (sizeUnit == "GB") {
                                String.format(java.util.Locale.US, "%.2f", snapped / 1024.0).trimEnd('0').trimEnd('.')
                            } else snapped.toString()
                        },
                        valueRange = sliderMinMb.toFloat()..sliderMaxMb.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = if (isShrink) PocketColors.warning else PocketColors.accent,
                            activeTrackColor = if (isShrink) PocketColors.warning else PocketColors.accent
                        )
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${sliderMinMb} MB", style = PocketColors.monoStyle, color = PocketColors.textMuted)
                        val deltaText = when {
                            deltaMb > 0 -> "+${UsbGadgetEngine.formatBytes(deltaMb.toLong() * 1024L * 1024L)} (Grow)"
                            deltaMb < 0 -> "-${UsbGadgetEngine.formatBytes((-deltaMb).toLong() * 1024L * 1024L)} (Shrink)"
                            else -> "Unchanged"
                        }
                        Text(
                            deltaText,
                            style = PocketColors.monoStyle,
                            color = when {
                                deltaMb > 0 -> PocketColors.infoBlue
                                deltaMb < 0 -> PocketColors.warning
                                else -> PocketColors.textMuted
                            }
                        )
                        Text("${sliderMaxMb / 1024} GB", style = PocketColors.monoStyle, color = PocketColors.textMuted)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = inputValid && !growing && !formatting && !busy,
                    onClick = {
                        val chosenMb = targetMb
                        showGrowPicker = false
                        scope.launch {
                            growing = true
                            try {
                                val res = UsbGadgetEngine.resizeImageToMb(file.path, chosenMb, context)
                                onMessage(res.userMessage, !res.success)
                                if (res.success) {
                                    reportNonce++
                                    onImageChanged()
                                }
                            } finally {
                                growing = false
                            }
                        }
                    }
                ) {
                    Text(
                        when {
                            isShrink -> "Shrink"
                            deltaMb > 0 -> "Grow"
                            else -> "Resize"
                        },
                        color = if (!inputValid) PocketColors.textMuted else if (isShrink) PocketColors.warning else PocketColors.accentSoft,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(enabled = !growing, onClick = { showGrowPicker = false }) {
                    Text("Cancel", color = PocketColors.textSecondary)
                }
            }
        )
    }

    pendingFormatFs?.let { targetFs ->
        PocketConfirmDialog(
            title = "Erase & Format as ${targetFs.label}?",
            message = "This permanently wipes all partitions and files inside ${file.name} (${UsbGadgetEngine.formatBytes(file.sizeBytes)}) and writes a clean ${targetFs.label} partition.",
            confirmLabel = "Format ${targetFs.label}",
            destructive = true,
            onDismiss = { pendingFormatFs = null },
            onConfirm = {
                pendingFormatFs = null
                scope.launch {
                    formatting = true
                    try {
                        val res = UsbGadgetEngine.formatExistingImage(file.path, targetFs, context)
                        onMessage(res.userMessage, !res.success)
                        if (res.success) {
                            reportNonce++
                            onImageChanged()
                        }
                    } finally {
                        formatting = false
                    }
                }
            }
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = PocketColors.textMuted)
        Text(value, style = PocketColors.monoStyle, color = PocketColors.textPrimary)
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DualLunCombosSheet(
    combos: List<DualLunCombo>,
    images: List<ImageFile>,
    multiLunSupported: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onMountCombo: (DualLunCombo) -> Unit,
    onSaveCombo: (DualLunCombo) -> Unit,
    onDeleteCombo: (String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingCombo by remember { mutableStateOf<DualLunCombo?>(null) }
    var pendingDeleteCombo by remember { mutableStateOf<DualLunCombo?>(null) }
    val availablePathSet = remember(images) { images.map { UsbGadgetEngine.resolveDirectPath(it.path) }.toSet() }

    PocketModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { !busy }
        ),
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
                icon = Icons.Rounded.SwapHoriz,
                tint = PocketColors.accentSoft,
                iconBg = PocketColors.accentBg,
                title = "Dual-LUN Quick-Mount Combos",
                subtitle = "Mount two images (LUN 0 + LUN 1) in a single USB rebind"
            )

            if (!multiLunSupported) {
                Surface(shape = RoundedCornerShape(12.dp), color = PocketColors.warningBg, border = BorderStroke(0.75.dp, PocketColors.warning)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Icon(Icons.Rounded.WarningAmber, null, tint = PocketColors.warning, modifier = Modifier.size(18.dp))
                        Text(
                            "Your phone kernel reported single-LUN only. Dual-LUN mounting requires a kernel that allows creating mass_storage/lun.1.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketColors.textPrimary
                        )
                    }
                }
            }

            Button(
                onClick = { showCreateDialog = true },
                enabled = images.size >= 2,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
            ) {
                Icon(Icons.Rounded.AddCircleOutline, null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (images.size < 2) "Add at least 2 images to create a combo" else "New Dual-LUN Combo", fontWeight = FontWeight.SemiBold)
            }

            if (combos.isEmpty()) {
                Surface(shape = RoundedCornerShape(12.dp), color = PocketColors.surfaceInput, border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)) {
                    Text(
                        "No saved combos yet. Example: Pair Windows 11 ISO on LUN 0 (CD-ROM) with a Writable Drivers/Tools .img on LUN 1.",
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketColors.textSecondary
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    combos.forEach { combo ->
                        val l0Name = combo.lun0Path.substringAfterLast('/')
                        val l1Name = combo.lun1Path.substringAfterLast('/')
                        val m0Label = runCatching { MountMode.valueOf(combo.lun0Mode).shortLabel }.getOrDefault("Auto")
                        val m1Label = runCatching { MountMode.valueOf(combo.lun1Mode).shortLabel }.getOrDefault("USB RW")
                        val l0Missing = UsbGadgetEngine.resolveDirectPath(combo.lun0Path) !in availablePathSet
                        val l1Missing = UsbGadgetEngine.resolveDirectPath(combo.lun1Path) !in availablePathSet
                        val anyMissing = l0Missing || l1Missing
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = PocketColors.surfaceInput,
                            border = BorderStroke(PocketTokens.CardBorderWidth, if (anyMissing) PocketColors.warning else PocketColors.border)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(combo.name, style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "LUN 0 ($m0Label): $l0Name" + if (l0Missing) " [Missing]" else "",
                                        fontSize = 11.sp,
                                        color = if (l0Missing) PocketColors.warning else PocketColors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "LUN 1 ($m1Label): $l1Name" + if (l1Missing) " [Missing]" else "",
                                        fontSize = 11.sp,
                                        color = if (l1Missing) PocketColors.warning else PocketColors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Button(
                                    onClick = { onMountCombo(combo) },
                                    enabled = !busy && multiLunSupported && !anyMissing,
                                    shape = RoundedCornerShape(9.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                                ) {
                                    Text("Mount", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                                if (images.size >= 2) {
                                    IconButton(
                                        onClick = {
                                            editingCombo = combo
                                            showCreateDialog = true
                                        },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(Icons.Rounded.Edit, "Edit combo", tint = PocketColors.textSecondary, modifier = Modifier.size(16.dp))
                                    }
                                }
                                IconButton(
                                    onClick = { pendingDeleteCombo = combo },
                                    enabled = !busy,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, "Delete combo", tint = PocketColors.danger, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    pendingDeleteCombo?.let { target ->
        PocketConfirmDialog(
            title = "Delete Saved Combo?",
            message = "Remove \"${target.name}\" from Dual-LUN Quick-Mount Combos?",
            confirmLabel = "Delete",
            onDismiss = { pendingDeleteCombo = null },
            onConfirm = { onDeleteCombo(target.id) }
        )
    }

    if (showCreateDialog && images.size >= 2) {
        val editTarget = editingCombo
        var comboName by remember(editTarget?.id) { mutableStateOf(editTarget?.name.orEmpty()) }
        var lun0Path by remember(editTarget?.id) {
            mutableStateOf(
                editTarget?.lun0Path?.takeIf { UsbGadgetEngine.resolveDirectPath(it) in availablePathSet } ?: images[0].path
            )
        }
        var lun1Path by remember(editTarget?.id) {
            mutableStateOf(
                editTarget?.lun1Path?.takeIf { UsbGadgetEngine.resolveDirectPath(it) in availablePathSet } ?: images[1].path
            )
        }
        var lun0Mode by remember(editTarget?.id) {
            mutableStateOf(runCatching { MountMode.valueOf(editTarget?.lun0Mode.orEmpty()) }.getOrDefault(MountMode.AUTO))
        }
        var lun1Mode by remember(editTarget?.id) {
            mutableStateOf(runCatching { MountMode.valueOf(editTarget?.lun1Mode.orEmpty()) }.getOrDefault(MountMode.USB_RW))
        }
        val validationErr = UsbGadgetEngine.validateDualLunComboPaths(lun0Path, lun1Path)
        val canSave = comboName.trim().isNotEmpty() && validationErr == null

        AlertDialog(
            onDismissRequest = {
                showCreateDialog = false
                editingCombo = null
            },
            containerColor = PocketColors.surfaceCard,
            title = { Text(if (editTarget != null) "Edit Dual-LUN Combo" else "Create Dual-LUN Combo", color = PocketColors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = comboName,
                        onValueChange = { comboName = it.take(32) },
                        label = { Text("Combo Name") },
                        placeholder = { Text("e.g., Win11 + Drivers") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = pocketTextFieldColors()
                    )

                    Text("LUN 0 (Primary Boot Drive · ${images.size} files)", style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        images.forEach { img ->
                            val sel = UsbGadgetEngine.resolveDirectPath(lun0Path) == UsbGadgetEngine.resolveDirectPath(img.path)
                            Surface(
                                modifier = Modifier.fillMaxWidth().bounceClick { lun0Path = img.path },
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) PocketColors.accentBg else PocketColors.surfaceInput,
                                border = BorderStroke(if (sel) 1.25.dp else 0.5.dp, if (sel) PocketColors.accent else PocketColors.border)
                            ) {
                                Text(img.name, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), fontSize = 11.5.sp, color = if (sel) PocketColors.accentSoft else PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(MountMode.AUTO, MountMode.CDROM, MountMode.USB_RO, MountMode.USB_RW).forEach { m ->
                            val sel = lun0Mode == m
                            Surface(
                                modifier = Modifier.weight(1f).bounceClick { lun0Mode = m },
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) PocketColors.accentBg else PocketColors.surfaceInput,
                                border = BorderStroke(if (sel) 1.25.dp else 0.5.dp, if (sel) PocketColors.accent else PocketColors.border)
                            ) {
                                Box(modifier = Modifier.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                                    Text(m.shortLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (sel) PocketColors.accentSoft else PocketColors.textPrimary)
                                }
                            }
                        }
                    }

                    Text("LUN 1 (Secondary Data / Tools Drive · ${images.size} files)", style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        images.forEach { img ->
                            val sel = UsbGadgetEngine.resolveDirectPath(lun1Path) == UsbGadgetEngine.resolveDirectPath(img.path)
                            Surface(
                                modifier = Modifier.fillMaxWidth().bounceClick { lun1Path = img.path },
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) PocketColors.accentBg else PocketColors.surfaceInput,
                                border = BorderStroke(if (sel) 1.25.dp else 0.5.dp, if (sel) PocketColors.accent else PocketColors.border)
                            ) {
                                Text(img.name, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), fontSize = 11.5.sp, color = if (sel) PocketColors.accentSoft else PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(MountMode.AUTO, MountMode.USB_RW, MountMode.USB_RO, MountMode.CDROM).forEach { m ->
                            val sel = lun1Mode == m
                            Surface(
                                modifier = Modifier.weight(1f).bounceClick { lun1Mode = m },
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) PocketColors.accentBg else PocketColors.surfaceInput,
                                border = BorderStroke(if (sel) 1.25.dp else 0.5.dp, if (sel) PocketColors.accent else PocketColors.border)
                            ) {
                                Box(modifier = Modifier.padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                                    Text(m.shortLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (sel) PocketColors.accentSoft else PocketColors.textPrimary)
                                }
                            }
                        }
                    }

                    if (validationErr != null) {
                        Text(validationErr, fontSize = 11.sp, color = PocketColors.danger)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = comboName.trim()
                        val targetId = editTarget?.id ?: "combo_${System.currentTimeMillis()}"
                        showCreateDialog = false
                        editingCombo = null
                        onSaveCombo(
                            DualLunCombo(
                                id = targetId,
                                name = trimmed,
                                lun0Path = lun0Path,
                                lun0Mode = lun0Mode.name,
                                lun1Path = lun1Path,
                                lun1Mode = lun1Mode.name
                            )
                        )
                    },
                    enabled = canSave,
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) { Text(if (editTarget != null) "Update Combo" else "Save Combo", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreateDialog = false
                    editingCombo = null
                }) { Text("Cancel", color = PocketColors.textSecondary) }
            }
        )
    }
}
