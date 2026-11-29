package com.pocketboot.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PartitionSchemeSelector(
    selected: PartitionScheme,
    onSelect: (PartitionScheme) -> Unit,
    disableMbr: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PartitionScheme.entries.forEach { s ->
            val disabled = disableMbr && s == PartitionScheme.MBR
            val isSel = selected == s
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .bounceClick(enabled = !disabled) { onSelect(s) },
                shape = RoundedCornerShape(12.dp),
                color = if (isSel) PocketColors.accentBg else PocketColors.surfaceCard,
                border = BorderStroke(
                    if (isSel) 1.25.dp else 0.75.dp,
                    if (isSel) PocketColors.accent else PocketColors.border
                )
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
}

@Composable
fun WindowsArchitectureSelector(
    arches: List<String>,
    selectedArch: String,
    onSelect: (String) -> Unit
) {
    val compactLabels = arches.size >= 3
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        arches.forEach { arch ->
            val isSel = selectedArch.equals(arch, ignoreCase = true)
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
                    .bounceClick { onSelect(arch) },
                shape = RoundedCornerShape(12.dp),
                color = if (isSel) PocketColors.accentBg else PocketColors.surfaceCard,
                border = BorderStroke(
                    if (isSel) 1.5.dp else 0.75.dp,
                    if (isSel) PocketColors.accent else PocketColors.border
                )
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
    customizeVolumeLabel: Boolean,
    onToggleCustomizeVolumeLabel: () -> Unit,
    customVolumeLabel: String,
    onCustomVolumeLabelChange: (String) -> Unit,
    sectionTitle: String = "Drive & USB Volume Name",
    extraHint: String = ""
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PocketSectionHeader(sectionTitle)
        OutlinedTextField(
            value = driveName,
            onValueChange = onDriveNameChange,
            label = { Text("Drive Name") },
            placeholder = { Text(placeholder) },
            suffix = { Text(".img", style = PocketColors.monoStyle, color = PocketColors.accentSoft) },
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
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "USB Volume: $effectiveVolumeLabel · $fsLabel (${effectiveVolumeLabel.length}/$maxVolumeChars)",
                style = PocketColors.monoStyle,
                color = PocketColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                modifier = Modifier.bounceClick(onClick = onToggleCustomizeVolumeLabel),
                shape = RoundedCornerShape(8.dp),
                color = if (customizeVolumeLabel) PocketColors.accentBg else PocketColors.surfaceSubtle,
                border = BorderStroke(0.5.dp, if (customizeVolumeLabel) PocketColors.accent else PocketColors.border)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = if (customizeVolumeLabel) PocketColors.accentSoft else PocketColors.textSecondary,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = if (customizeVolumeLabel) "Sync" else "Custom",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (customizeVolumeLabel) PocketColors.accentSoft else PocketColors.textSecondary
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = customizeVolumeLabel,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            OutlinedTextField(
                value = customVolumeLabel,
                onValueChange = onCustomVolumeLabelChange,
                label = { Text("Custom USB Volume Label (max $maxVolumeChars chars)") },
                placeholder = { Text(effectiveVolumeLabel) },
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
        }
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
    onStyleChange: (LinuxPersistenceStyle) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PocketSectionHeader("USB Mode")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LinuxUsbMode.entries.forEach { mode ->
                    val isSel = usbMode == mode
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .bounceClick { onUsbModeChange(mode) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSel) PocketColors.accentBg else PocketColors.surfaceCard,
                        border = BorderStroke(
                            if (isSel) 1.25.dp else 0.75.dp,
                            if (isSel) PocketColors.accent else PocketColors.border
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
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
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .bounceClick(enabled = !disabled) { onWriteMethodChange(wm) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSel) PocketColors.accentBg else PocketColors.surfaceCard,
                        border = BorderStroke(
                            if (isSel) 1.25.dp else 0.75.dp,
                            if (isSel) PocketColors.accent else PocketColors.border
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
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
                PocketSectionHeader("Persistence Format")
                PocketGroupedCard {
                    LinuxPersistenceStyle.entries.forEachIndexed { idx, st ->
                        if (idx > 0) PocketHairlineDivider()
                        val isSel = style == st
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isSel) PocketColors.accentBg.copy(alpha = 0.65f) else PocketColors.surfaceCard)
                                .bounceClick { onStyleChange(st) }
                                .padding(horizontal = 13.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = st.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSel) PocketColors.accentSoft else PocketColors.textPrimary
                                )
                                Text(
                                    text = st.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PocketColors.textSecondary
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
