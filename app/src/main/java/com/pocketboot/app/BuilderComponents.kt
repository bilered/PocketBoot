package com.pocketboot.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PartitionSchemeSelector(
    selected: PartitionScheme,
    onSelect: (PartitionScheme) -> Unit,
    disableMbr: Boolean = false
) {
    val haptics = LocalHapticFeedback.current
    var infoTarget by remember { mutableStateOf<FeatureInfoSpec?>(null) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PartitionScheme.entries.forEach { s ->
            val disabled = disableMbr && s == PartitionScheme.MBR
            val isSel = selected == s
            val cardBg by animateColorAsState(if (isSel && !disabled) PocketColors.accentBg else PocketColors.surfaceCard, tween(180), label = "psBg")
            val cardBorder by animateColorAsState(if (isSel && !disabled) PocketColors.accent else PocketColors.border, tween(180), label = "psBorder")
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
                    .semantics {
                        this.role = Role.RadioButton
                        this.selected = isSel
                    }
                    .combinedClickable(
                        onClick = {
                            if (!disabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(s)
                            }
                        },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            infoTarget = if (s == PartitionScheme.GPT) {
                                FeatureInfoSpec(
                                    title = "GPT (UEFI)",
                                    whatItDoes = "Creates a modern GUID Partition Table with a UEFI:NTFS boot partition so Windows/Linux boots natively on UEFI firmware.",
                                    whenToUse = "Choose this for almost all PCs and laptops built since 2013, and whenever Secure Boot or drives over 2 TiB are used.",
                                    notes = "Required for Windows 11 native UEFI Secure Boot."
                                )
                            } else {
                                FeatureInfoSpec(
                                    title = "MBR (BIOS / UEFI-CSM)",
                                    whatItDoes = "Creates a classic Master Boot Record partition table with Legacy BIOS boot code.",
                                    whenToUse = "Choose this only for older Legacy BIOS motherboards or PCs with UEFI-CSM compatibility mode enabled.",
                                    notes = "MBR cannot address disks larger than 2 TiB."
                                )
                            }
                        }
                    ),
                shape = RoundedCornerShape(12.dp),
                color = cardBg,
                border = BorderStroke(if (isSel) 1.25.dp else 0.75.dp, cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = s.label,
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                        color = when {
                            disabled -> PocketColors.textMuted
                            isSel -> PocketColors.accentSoft
                            else -> PocketColors.textPrimary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = when {
                            disabled -> "Locked (>2 TiB disk)"
                            s == PartitionScheme.GPT -> "Modern UEFI PCs"
                            else -> "Legacy BIOS & CSM"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = PocketColors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
    infoTarget?.let { FeatureInfoBottomSheet(info = it, onDismiss = { infoTarget = null }) }
}

@Composable
fun WindowsArchitectureSelector(
    arches: List<String>,
    selectedArch: String,
    onSelect: (String) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val compactLabels = arches.size >= 3
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        arches.forEach { arch ->
            val isSel = selectedArch.equals(arch, ignoreCase = true)
            val cardBg by animateColorAsState(if (isSel) PocketColors.accentBg else PocketColors.surfaceCard, tween(180), label = "archBg")
            val cardBorder by animateColorAsState(if (isSel) PocketColors.accent else PocketColors.border, tween(180), label = "archBorder")
            val displayLabel = when (arch.lowercase()) {
                "x64", "amd64" -> if (compactLabels) "x64" else "x64 (64-bit)"
                "x86", "x32" -> if (compactLabels) "x86" else "x86 (32-bit)"
                "arm64", "aarch64" -> if (compactLabels) "ARM64" else "ARM64 (ARM)"
                else -> arch
            }
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = 44.dp)
                    .semantics {
                        this.role = Role.RadioButton
                        this.selected = isSel
                    }
                    .bounceClick {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(arch)
                    },
                shape = RoundedCornerShape(12.dp),
                color = cardBg,
                border = BorderStroke(if (isSel) 1.5.dp else 0.75.dp, cardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (compactLabels) 6.dp else 10.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Memory,
                        contentDescription = null,
                        tint = if (isSel) PocketColors.accentSoft else PocketColors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = displayLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        color = if (isSel) PocketColors.accentSoft else PocketColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun UnifiedDriveNameField(
    driveName: String,
    onDriveNameChange: (String) -> Unit,
    placeholder: String,
    effectiveVolumeLabel: String,
    fsLabel: String,
    maxVolumeChars: Int,
    sectionTitle: String = "Drive & USB Volume Name",
    extraHint: String = ""
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        PocketSectionHeader(
            title = sectionTitle,
            trailing = "$fsLabel · ${effectiveVolumeLabel.length}/$maxVolumeChars"
        )
        OutlinedTextField(
            value = driveName,
            onValueChange = onDriveNameChange,
            placeholder = { Text(placeholder) },
            suffix = { Text(".img", style = PocketColors.monoStyle, color = PocketColors.accentSoft) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(PocketTokens.ButtonRadius),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PocketColors.accent,
                unfocusedBorderColor = PocketColors.border,
                focusedContainerColor = PocketColors.surfaceCard,
                unfocusedContainerColor = PocketColors.surfaceCard,
                focusedTextColor = PocketColors.textPrimary,
                unfocusedTextColor = PocketColors.textPrimary
            )
        )
        Text(
            text = "USB Label: $effectiveVolumeLabel",
            style = PocketColors.monoStyle,
            color = PocketColors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (extraHint.isNotBlank()) {
            Text(extraHint, fontSize = 11.sp, color = PocketColors.textSecondary)
        }
        if (maxVolumeChars > IsoInspector.EXPLORER_SINGLE_LINE_SAFE_MAX && effectiveVolumeLabel.length > IsoInspector.EXPLORER_SINGLE_LINE_SAFE_MAX) {
            Text(
                text = "Over ${IsoInspector.EXPLORER_SINGLE_LINE_SAFE_MAX} chars may wrap in Windows Explorer Tiles view.",
                fontSize = 11.sp,
                color = PocketColors.warning
            )
        }
    }
}

@Composable
fun VentoyFilesystemSelector(
    selected: VentoyFilesystem,
    onSelect: (VentoyFilesystem) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PocketSegmentedControl(
            options = VentoyFilesystem.entries.toList(),
            selected = selected,
            labelFor = { fs ->
                when (fs) {
                    VentoyFilesystem.AUTO -> "Auto (Rec)"
                    VentoyFilesystem.NTFS -> "NTFS"
                    VentoyFilesystem.EXFAT -> "exFAT"
                }
            },
            onSelect = onSelect
        )
        Text(
            text = when (selected) {
                VentoyFilesystem.AUTO -> "Uses native exFAT when supported, otherwise NTFS."
                VentoyFilesystem.NTFS -> "Universal via bundled NTFS driver; full 32-char volume label."
                VentoyFilesystem.EXFAT -> "Fast native kernel exFAT; clamps volume label to 11 chars."
            },
            style = MaterialTheme.typography.bodySmall,
            color = PocketColors.textSecondary
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LinuxPersistenceConfigurator(
    usbMode: LinuxUsbMode,
    onUsbModeChange: (LinuxUsbMode) -> Unit,
    writeMethod: LinuxWriteMethod,
    onWriteMethodChange: (LinuxWriteMethod) -> Unit,
    fat32Blocked: Boolean,
    persistGb: Int,
    onPersistGbChange: (Int) -> Unit,
    maxPersistGb: Int?,
    maxPersistHint: String,
    style: LinuxPersistenceStyle,
    onStyleChange: (LinuxPersistenceStyle) -> Unit,
    recommendedStyle: LinuxPersistenceStyle? = null
) {
    val haptics = LocalHapticFeedback.current
    var infoTarget by remember { mutableStateOf<FeatureInfoSpec?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PocketSectionHeader("USB Mode", trailing = "Hold option for info")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LinuxUsbMode.entries.forEach { mode ->
                    val isSel = usbMode == mode
                    val bg by animateColorAsState(if (isSel) PocketColors.accentBg else PocketColors.surfaceCard, tween(180), label = "umBg")
                    val border by animateColorAsState(if (isSel) PocketColors.accent else PocketColors.border, tween(180), label = "umBd")
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(12.dp))
                            .semantics {
                                this.role = Role.RadioButton
                                this.selected = isSel
                            }
                            .combinedClickable(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onUsbModeChange(mode)
                                },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    infoTarget = if (mode == LinuxUsbMode.WITH_PERSISTENCE) {
                                        FeatureInfoSpec(
                                            title = "With Persistence",
                                            whatItDoes = "Adds a dedicated ext4 storage partition inside the USB image so installed apps, Wi-Fi networks, and saved files survive reboots.",
                                            whenToUse = "Ideal for portable Linux systems (Ubuntu, Mint, Kali, Rescuezilla) that you boot regularly.",
                                            notes = "Mount the resulting drive as Writable USB (RW) so Linux can save changes."
                                        )
                                    } else {
                                        FeatureInfoSpec(
                                            title = "Without Persistence",
                                            whatItDoes = "Builds a standard read-only Live USB that runs in RAM and resets cleanly on every reboot.",
                                            whenToUse = "Best for one-time OS installation, clean recovery sessions, or maximum speed with smaller image size."
                                        )
                                    }
                                }
                            ),
                        shape = RoundedCornerShape(12.dp),
                        color = bg,
                        border = BorderStroke(if (isSel) 1.25.dp else 0.75.dp, border)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = mode.title,
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                                color = if (isSel) PocketColors.accentSoft else PocketColors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (mode == LinuxUsbMode.WITH_PERSISTENCE) "Saves files & settings" else "Standard Live USB",
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                color = PocketColors.textSecondary,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PocketSectionHeader("Write Method")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LinuxWriteMethod.entries.forEach { wm ->
                    val disabled = fat32Blocked && wm == LinuxWriteMethod.EXTRACTED_FAT32
                    val isSel = writeMethod == wm
                    val bg by animateColorAsState(if (isSel) PocketColors.accentBg else PocketColors.surfaceCard, tween(180), label = "wmBg")
                    val border by animateColorAsState(if (isSel) PocketColors.accent else PocketColors.border, tween(180), label = "wmBd")
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(12.dp))
                            .semantics {
                                this.role = Role.RadioButton
                                this.selected = isSel
                            }
                            .combinedClickable(
                                enabled = !disabled,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onWriteMethodChange(wm)
                                },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    infoTarget = if (wm == LinuxWriteMethod.HYBRID_DD) {
                                        FeatureInfoSpec(
                                            title = "Hybrid DD / ISO",
                                            whatItDoes = "Writes the raw ISO sectors verbatim, preserving the distro's exact bootloader layout and hybrid partition table.",
                                            whenToUse = "Fastest and most reliable default for modern Linux ISOs (Ubuntu, Fedora, Arch, Kali, Linux Mint)."
                                        )
                                    } else {
                                        FeatureInfoSpec(
                                            title = "Extracted FAT32",
                                            whatItDoes = "Formats the USB as a clean FAT32 filesystem, extracts ISO files into it, and injects persistence kernel flags into GRUB/Syslinux.",
                                            whenToUse = "Use when you want to browse or add extra files onto the USB from Windows, or for rescue tools that prefer FAT32.",
                                            notes = "Unavailable if the ISO contains any single file larger than 4 GB."
                                        )
                                    }
                                }
                            ),
                        shape = RoundedCornerShape(12.dp),
                        color = bg,
                        border = BorderStroke(if (isSel) 1.25.dp else 0.75.dp, border)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = wm.title,
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                                color = when {
                                    disabled -> PocketColors.textMuted
                                    isSel -> PocketColors.accentSoft
                                    else -> PocketColors.textPrimary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = when {
                                    disabled -> "Blocked (ISO has >4 GB file)"
                                    wm == LinuxWriteMethod.HYBRID_DD -> "Fastest raw ISO sectors"
                                    else -> "Clean FAT32 + auto boot flag"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                color = PocketColors.textSecondary,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }

        if (usbMode == LinuxUsbMode.WITH_PERSISTENCE) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PocketSectionHeader("Persistence Size", trailing = maxPersistHint)
                val sizeOptions = listOf(1, 2, 4, 8, 16)
                PocketSegmentedControl(
                    options = sizeOptions,
                    selected = persistGb,
                    labelFor = { "${it} GB" },
                    onSelect = onPersistGbChange,
                    enabledFor = { maxPersistGb == null || it <= maxPersistGb }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PocketSectionHeader(
                    title = "Persistence Format",
                    trailing = if (recommendedStyle != null) "Auto: ${recommendedStyle.volumeLabel}" else ""
                )
                PocketGroupedCard {
                    LinuxPersistenceStyle.entries.forEachIndexed { idx, st ->
                        if (idx > 0) PocketHairlineDivider()
                        val isSel = style == st
                        val isAuto = recommendedStyle == st
                        val rowBg by animateColorAsState(
                            if (isSel) PocketColors.accentBg.copy(alpha = 0.65f) else PocketColors.surfaceCard,
                            tween(180),
                            label = "pfRowBg"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(rowBg)
                                .semantics {
                                    this.role = Role.RadioButton
                                    this.selected = isSel
                                }
                                .combinedClickable(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onStyleChange(st)
                                    },
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        infoTarget = when (st) {
                                            LinuxPersistenceStyle.UBUNTU_WRITABLE -> FeatureInfoSpec(
                                                title = st.title,
                                                whatItDoes = "Creates an ext4 partition labeled 'writable' and adds the 'persistent' kernel boot flag (modern Casper).",
                                                whenToUse = "Use for Ubuntu 20.04+, Linux Mint, Linux Lite, Zorin OS, Elementary OS, and Rescuezilla."
                                            )
                                            LinuxPersistenceStyle.CASPER_RW -> FeatureInfoSpec(
                                                title = st.title,
                                                whatItDoes = "Creates an ext4 partition labeled 'casper-rw' with the 'persistent' boot flag (legacy Casper).",
                                                whenToUse = "Use for Pop!_OS and older Ubuntu 18.04-based distributions."
                                            )
                                            LinuxPersistenceStyle.DEBIAN_KALI -> FeatureInfoSpec(
                                                title = st.title,
                                                whatItDoes = "Creates an ext4 partition labeled 'persistence', writes '/persistence.conf' containing '/ union', and adds the 'persistence' boot flag.",
                                                whenToUse = "Use for Debian Live, Kali Linux, Parrot OS, GParted Live, Clonezilla, and Tails."
                                            )
                                        }
                                    }
                                )
                                .padding(horizontal = 13.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = st.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSel) PocketColors.accentSoft else PocketColors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isAuto) {
                                        PocketStatusBadge("Auto", PocketColors.success, PocketColors.successBg)
                                    }
                                }
                                Text(
                                    text = st.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PocketColors.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = st.volumeLabel,
                                style = PocketColors.monoStyle,
                                fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSel) PocketColors.accentSoft else PocketColors.textMuted
                            )
                        }
                    }
                }
            }
        }
    }
    infoTarget?.let { FeatureInfoBottomSheet(info = it, onDismiss = { infoTarget = null }) }
}

@Composable
fun CollapsibleWindowsCustomizationCard(
    title: String = "Windows Customization & Drivers",
    summary: String,
    hasActiveCustomizations: Boolean,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(PocketTokens.CardRadius),
        color = PocketColors.surfaceCard,
        border = BorderStroke(
            0.75.dp,
            if (expanded || hasActiveCustomizations) PocketColors.accent.copy(alpha = 0.55f) else PocketColors.border
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        this.role = Role.Button
                        this.stateDescription = if (expanded) "Expanded" else "Collapsed"
                    }
                    .bounceClick(onClick = onToggleExpanded)
                    .padding(horizontal = 13.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (hasActiveCustomizations) PocketColors.accentBg else PocketColors.infoBlueBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = if (hasActiveCustomizations) PocketColors.accentSoft else PocketColors.infoBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = PocketColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hasActiveCustomizations) PocketColors.accentSoft else PocketColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = PocketColors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    PocketHairlineDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        content()
                    }
                }
            }
        }
    }
}

@Composable
fun BuilderProgressCard(
    stage: String,
    detail: String,
    progress: Float,
    indeterminate: Boolean = false,
    onCancel: (() -> Unit)? = null
) {
    PocketGroupedCard(borderColor = PocketColors.accent.copy(alpha = 0.65f)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stage,
                    style = MaterialTheme.typography.labelLarge,
                    color = PocketColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onCancel != null) {
                    TextButton(onClick = onCancel) {
                        Text("Cancel", color = PocketColors.danger, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (indeterminate) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                    color = PocketColors.accent,
                    trackColor = PocketColors.surfaceSubtle
                )
            } else {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                    color = PocketColors.accent,
                    trackColor = PocketColors.surfaceSubtle
                )
            }
            if (detail.isNotBlank()) {
                Text(
                    detail,
                    style = PocketColors.monoStyle,
                    color = PocketColors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BuilderRecipeBar(
    recipes: List<BuildRecipe>,
    onApplyRecipe: (BuildRecipe) -> Unit,
    onDeleteRecipe: (BuildRecipe) -> Unit,
    onSaveNewRecipe: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PocketSectionHeader("Quick Recipes")
            Surface(
                modifier = Modifier.bounceClick(onClick = onSaveNewRecipe),
                shape = RoundedCornerShape(PocketTokens.CompactButtonRadius),
                color = PocketColors.accentBg,
                border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.accent.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, null, tint = PocketColors.accentSoft, modifier = Modifier.size(13.dp))
                    Text("Save Recipe", style = MaterialTheme.typography.labelSmall, color = PocketColors.accentSoft)
                }
            }
        }
        if (recipes.isEmpty()) {
            Text(
                "Save your current bypasses, tweaks, and partition scheme as a 2-tap recipe. Long-press a recipe to delete.",
                style = MaterialTheme.typography.bodySmall,
                color = PocketColors.textMuted
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                recipes.forEach { recipe ->
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(PocketTokens.ButtonRadius))
                            .combinedClickable(
                                onClick = { onApplyRecipe(recipe) },
                                onLongClick = { onDeleteRecipe(recipe) }
                            ),
                        shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                        color = PocketColors.surfaceInput,
                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                recipe.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = PocketColors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                recipe.schemeName,
                                style = PocketColors.monoStyle,
                                color = PocketColors.accentSoft
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            IconButton(
                                onClick = { onDeleteRecipe(recipe) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Rounded.Close, "Remove recipe", tint = PocketColors.textMuted, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
