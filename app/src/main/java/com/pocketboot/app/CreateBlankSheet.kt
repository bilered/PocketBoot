package com.pocketboot.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.rounded.WarningAmber

private enum class SizeUnit(val label: String) {
    MB("MB"),
    GB("GB")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CreateBlankSheetContent(
    defaultDir: String,
    busy: Boolean,
    templates: List<BlankDriveTemplate> = emptyList(),
    onUpdateTemplates: (List<BlankDriveTemplate>) -> Unit = {},
    onCreate: (dir: String, name: String, sizeMb: Int, filesystem: BlankDriveFilesystem, mountNow: Boolean) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var fileName by remember { mutableStateOf("") }
    var selectedPresetMb by remember { mutableStateOf(1024) }
    var isCustomSize by remember { mutableStateOf(false) }
    var customSizeText by remember { mutableStateOf("2") }
    var customUnit by remember { mutableStateOf(SizeUnit.GB) }
    var selectedFs by remember { mutableStateOf(BlankDriveFilesystem.EXFAT) }
    var mountImmediately by remember { mutableStateOf(false) }
    var fsAutoSwitchedNotice by remember { mutableStateOf<String?>(null) }
    var confirmOverwrite by remember { mutableStateOf(false) }
    var showTemplateEditor by remember { mutableStateOf(false) }
    var editingTemplate by remember { mutableStateOf<BlankDriveTemplate?>(null) }
    var actionMenuTemplate by remember { mutableStateOf<BlankDriveTemplate?>(null) }
    var pendingDeleteTemplate by remember { mutableStateOf<BlankDriveTemplate?>(null) }

    val trimmedName = fileName.trim()
    val isNameValid = trimmedName.isNotEmpty() && !trimmedName.contains('/') && !trimmedName.contains('\\')

    val rawCustomNum = customSizeText.toDoubleOrNull()
    val rawCustomMb = if (rawCustomNum != null) {
        if (customUnit == SizeUnit.GB) (rawCustomNum * 1024.0).roundToInt() else rawCustomNum.roundToInt()
    } else 0
    val effectiveSizeMb = if (isCustomSize) {
        rawCustomMb.coerceIn(16, 65536)
    } else {
        selectedPresetMb
    }
    val customValid = !isCustomSize || (rawCustomNum != null && rawCustomMb in 16..65536)
    LaunchedEffect(effectiveSizeMb) {
        if (!selectedFs.supportsSizeMb(effectiveSizeMb)) {
            val oldLabel = selectedFs.label
            selectedFs = BlankDriveFilesystem.EXFAT
            fsAutoSwitchedNotice = "Switched from $oldLabel to exFAT (FAT32 supports 64 MB–32 GB)."
        } else if (fsAutoSwitchedNotice != null && BlankDriveFilesystem.FAT32.supportsSizeMb(effectiveSizeMb)) {
            fsAutoSwitchedNotice = null
        }
    }

    val displaySize = if (effectiveSizeMb >= 1024) {
        String.format(Locale.US, "%.2f GB", effectiveSizeMb / 1024.0)
            .replace(Regex("(\\.\\d*?[1-9])0+ GB$"), "$1 GB")
            .replace(".00 GB", " GB")
    } else {
        "$effectiveSizeMb MB"
    }
    val finalName = UsbGadgetEngine.sanitizeOutputFileName(trimmedName, ".img", "blank-usb")
    var targetExists by remember(defaultDir) { mutableStateOf(false) }
    var freeBytes by remember(defaultDir) { mutableStateOf(0L) }
    LaunchedEffect(defaultDir) {
        freeBytes = withContext(Dispatchers.IO) { UsbGadgetEngine.getFreeSpaceBytes(defaultDir) }
    }
    LaunchedEffect(defaultDir, finalName, isNameValid) {
        if (!isNameValid) {
            targetExists = false
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(250L)
        targetExists = UsbGadgetEngine.fileExistsInDir(defaultDir, finalName)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        PocketSheetHeader(
            icon = Icons.Rounded.AddCircleOutline,
            tint = PocketColors.infoBlue,
            iconBg = PocketColors.infoBlueBg,
            title = "Create Blank USB Drive",
            subtitle = if (freeBytes > 0L) "${UsbGadgetEngine.friendlyFolderName(defaultDir)} · ${UsbGadgetEngine.formatBytes(freeBytes)} free · Sparse" else "Saves into ${UsbGadgetEngine.friendlyFolderName(defaultDir)} · Sparse allocation"
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PocketSectionHeader(
                "Quick Templates",
                trailing = if (templates.isNotEmpty()) "Hold to edit" else null
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                templates.forEach { tpl ->
                    val tplActive = effectiveSizeMb == tpl.sizeMb && selectedFs == tpl.filesystem
                    val tplSizeShort = if (tpl.sizeMb >= 1024 && tpl.sizeMb % 1024 == 0) {
                        "${tpl.sizeMb / 1024}G"
                    } else if (tpl.sizeMb >= 1024) {
                        String.format(Locale.US, "%.1fG", tpl.sizeMb / 1024.0)
                    } else {
                        "${tpl.sizeMb}M"
                    }
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(PocketTokens.ButtonRadius))
                            .combinedClickable(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (tpl.sizeMb in listOf(512, 1024, 4096, 8192, 16384)) {
                                        isCustomSize = false
                                        selectedPresetMb = tpl.sizeMb
                                    } else {
                                        isCustomSize = true
                                        if (tpl.sizeMb >= 1024 && tpl.sizeMb % 1024 == 0) {
                                            customUnit = SizeUnit.GB
                                            customSizeText = (tpl.sizeMb / 1024).toString()
                                        } else {
                                            customUnit = SizeUnit.MB
                                            customSizeText = tpl.sizeMb.toString()
                                        }
                                    }
                                    selectedFs = tpl.filesystem
                                    if (tpl.defaultName.isNotBlank()) {
                                        fileName = tpl.defaultName
                                    }
                                },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    actionMenuTemplate = tpl
                                }
                            ),
                        shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                        color = if (tplActive) PocketColors.accentBg else PocketColors.surfaceInput,
                        border = BorderStroke(
                            PocketTokens.CardBorderWidth,
                            if (tplActive) PocketColors.accent else PocketColors.border
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                tpl.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (tplActive) PocketColors.accentSoft else PocketColors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Text(
                                "$tplSizeShort · ${tpl.filesystem.label}",
                                style = PocketColors.monoStyle,
                                color = PocketColors.textMuted,
                                maxLines = 1
                            )
                        }
                    }
                }

                // "+ Add" template button
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(PocketTokens.ButtonRadius))
                        .combinedClickable(
                            onClick = {
                                editingTemplate = null
                                showTemplateEditor = true
                            }
                        ),
                    shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                    color = PocketColors.surfaceSubtle,
                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.accent.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = PocketColors.accentSoft, modifier = Modifier.size(16.dp))
                        Text(
                            if (templates.isEmpty()) "Add Quick Template" else "Add",
                            style = MaterialTheme.typography.labelSmall,
                            color = PocketColors.accentSoft,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PocketSectionHeader("Drive Name")
            OutlinedTextField(
                value = fileName,
                onValueChange = { fileName = it },
                placeholder = { Text("e.g. backup-usb") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                suffix = { Text(".img", style = MaterialTheme.typography.labelMedium, color = PocketColors.accentSoft) },
                colors = pocketTextFieldColors()
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PocketSectionHeader("Drive Size", trailing = displaySize)
            val presets = listOf(
                "512 MB" to 512,
                "1 GB" to 1024,
                "4 GB" to 4096,
                "8 GB" to 8192,
                "16 GB" to 16384,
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
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) PocketColors.accentSoft else PocketColors.textPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Custom Size Input with MB / GB Switch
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
                            val filtered = if (customUnit == SizeUnit.GB) {
                                val chars = input.filter { it.isDigit() || it == '.' }
                                val firstDot = chars.indexOf('.')
                                if (firstDot == -1) chars else chars.substring(0, firstDot + 1) + chars.substring(firstDot + 1).replace(".", "")
                            } else {
                                input.filter { it.isDigit() }
                            }
                            customSizeText = filtered
                        },
                        label = { Text("Size (${customUnit.label})") },
                        singleLine = true,
                        isError = isCustomSize && customSizeText.isNotEmpty() && !customValid,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (customUnit == SizeUnit.GB) KeyboardType.Decimal else KeyboardType.Number
                        ),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = pocketTextFieldColors()
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = PocketColors.surfaceInput,
                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                    ) {
                        Row(modifier = Modifier.padding(4.dp)) {
                            SizeUnit.entries.forEach { unit ->
                                val active = customUnit == unit
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) PocketColors.accent else PocketColors.surfaceInput,
                                    modifier = Modifier.bounceClick {
                                        if (customUnit != unit) {
                                            val currentVal = customSizeText.toDoubleOrNull()
                                            customUnit = unit
                                            if (currentVal != null && currentVal > 0.0) {
                                                customSizeText = if (unit == SizeUnit.GB) {
                                                    String.format(Locale.US, "%.3f", currentVal / 1024.0)
                                                        .trimEnd('0')
                                                        .trimEnd('.')
                                                } else {
                                                    (currentVal * 1024.0).roundToInt().toString()
                                                }
                                            }
                                        }
                                    }
                                ) {
                                    Text(
                                        text = unit.label,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (active) PocketColors.onAccent else PocketColors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PocketSectionHeader(
                "Filesystem",
                trailing = if (selectedFs == BlankDriveFilesystem.RAW) "Unformatted" else "MBR · ${selectedFs.label}"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BlankDriveFilesystem.entries.forEach { fs ->
                    val supported = fs.supportsSizeMb(effectiveSizeMb)
                    val selected = selectedFs == fs
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .alpha(if (supported) 1f else 0.45f)
                            .then(
                                if (supported) Modifier.bounceClick { selectedFs = fs } else Modifier
                            ),
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) PocketColors.accentBg else PocketColors.surfaceInput,
                        border = BorderStroke(PocketTokens.CardBorderWidth, if (selected) PocketColors.accent else PocketColors.border)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = fs.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) PocketColors.accentSoft else PocketColors.textPrimary
                            )
                        }
                    }
                }
            }
            val note = fsAutoSwitchedNotice
            if (note != null) {
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = PocketColors.warning
                )
            } else if (!BlankDriveFilesystem.FAT32.supportsSizeMb(effectiveSizeMb)) {
                Text(
                    text = "FAT32 is available for sizes between 64 MB and 32 GB.",
                    style = MaterialTheme.typography.bodySmall,
                    color = PocketColors.textMuted
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(PocketTokens.InnerCardRadius),
            color = PocketColors.surfaceInput,
            border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Info, null, tint = PocketColors.accentSoft, modifier = Modifier.size(16.dp))
                Text(
                    text = selectedFs.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = PocketColors.textSecondary
                )
            }
        }

        val exceedsFree = freeBytes > 0L && (effectiveSizeMb.toLong() * 1024L * 1024L) > freeBytes
        if (exceedsFree) {
            Surface(
                shape = RoundedCornerShape(PocketTokens.InnerCardRadius),
                color = PocketColors.warningBg,
                border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.warning)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.WarningAmber, null, tint = PocketColors.warning, modifier = Modifier.size(16.dp))
                    Text(
                        "Virtual size exceeds ${UsbGadgetEngine.formatBytes(freeBytes)} free. Filling past free space will fail.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketColors.textPrimary
                    )
                }
            }
        }

        PocketToggleRow(
            title = "Mount immediately",
            subtitle = "Mount as Writable USB once created",
            checked = mountImmediately,
            onCheckedChange = { mountImmediately = it }
        )

        if (targetExists) {
            Surface(shape = RoundedCornerShape(PocketTokens.InnerCardRadius), color = PocketColors.warningBg, border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.warning)) {
                Row(modifier = Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WarningAmber, null, tint = PocketColors.warning, modifier = Modifier.size(16.dp))
                    Text("$finalName already exists in this folder and will be overwritten.", style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                }
            }
        }

        Button(
            onClick = {
                if (targetExists) confirmOverwrite = true
                else onCreate(defaultDir, finalName, effectiveSizeMb, selectedFs, mountImmediately)
            },
            enabled = !busy && isNameValid && customValid,
            modifier = Modifier
                .fillMaxWidth()
                .height(PocketTokens.PrimaryButtonHeight),
            shape = RoundedCornerShape(PocketTokens.ButtonRadius),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (targetExists) PocketColors.danger else PocketColors.accent,
                contentColor = if (targetExists) PocketColors.onDanger else PocketColors.onAccent
            )
        ) {
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = PocketColors.onAccent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Creating…", fontWeight = FontWeight.SemiBold)
            } else {
                Icon(Icons.Rounded.AddCircleOutline, null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        targetExists -> "Overwrite & Create"
                        mountImmediately -> "Create & Mount"
                        selectedFs == BlankDriveFilesystem.RAW -> "Create Raw Drive"
                        else -> "Create ${selectedFs.label} Drive"
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    if (confirmOverwrite) {
        PocketConfirmDialog(
            title = "Overwrite Existing Drive?",
            message = "$finalName already exists in ${UsbGadgetEngine.friendlyFolderName(defaultDir)}. Creating a new drive will erase all files inside it.",
            confirmLabel = "Overwrite & Create",
            destructive = true,
            onDismiss = { confirmOverwrite = false },
            onConfirm = { onCreate(defaultDir, finalName, effectiveSizeMb, selectedFs, mountImmediately) }
        )
    }

    actionMenuTemplate?.let { tpl ->
        AlertDialog(
            onDismissRequest = { actionMenuTemplate = null },
            containerColor = PocketColors.surfaceCard,
            title = { Text(tpl.label, color = PocketColors.textPrimary, maxLines = 1) },
            text = {
                val szText = if (tpl.sizeMb >= 1024 && tpl.sizeMb % 1024 == 0) "${tpl.sizeMb / 1024} GB" else "${tpl.sizeMb} MB"
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "$szText · ${tpl.filesystem.label}${if (tpl.defaultName.isNotBlank()) " · ${tpl.defaultName}.img" else ""}",
                        style = PocketColors.monoStyle,
                        color = PocketColors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = {
                            actionMenuTemplate = null
                            editingTemplate = tpl
                            showTemplateEditor = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accentBg, contentColor = PocketColors.accentSoft)
                    ) {
                        Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Edit Template", fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = {
                            actionMenuTemplate = null
                            pendingDeleteTemplate = tpl
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, PocketColors.danger.copy(alpha = 0.7f))
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, null, tint = PocketColors.danger, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Delete Template", color = PocketColors.danger, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { actionMenuTemplate = null }) {
                    Text("Close", color = PocketColors.textSecondary)
                }
            }
        )
    }

    pendingDeleteTemplate?.let { tpl ->
        PocketConfirmDialog(
            title = "Delete Template?",
            message = "Remove quick template \"${tpl.label}\"?",
            confirmLabel = "Delete",
            destructive = true,
            onDismiss = { pendingDeleteTemplate = null },
            onConfirm = {
                pendingDeleteTemplate = null
                onUpdateTemplates(templates.filterNot { it.id == tpl.id })
            }
        )
    }

    if (showTemplateEditor) {
        val existing = editingTemplate
        var tplLabel by remember(existing?.id) { mutableStateOf(existing?.label.orEmpty()) }
        var tplDefaultName by remember(existing?.id) { mutableStateOf(existing?.defaultName ?: trimmedName) }
        var tplSizeUnit by remember(existing?.id) {
            val initMb = existing?.sizeMb ?: effectiveSizeMb
            mutableStateOf(if (initMb >= 1024 && initMb % 1024 == 0) SizeUnit.GB else SizeUnit.MB)
        }
        var tplSizeText by remember(existing?.id) {
            val initMb = existing?.sizeMb ?: effectiveSizeMb
            mutableStateOf(
                if (initMb >= 1024 && initMb % 1024 == 0) (initMb / 1024).toString()
                else initMb.toString()
            )
        }
        var tplFs by remember(existing?.id) { mutableStateOf(existing?.filesystem ?: selectedFs) }
        val parsedNum = tplSizeText.trim().toDoubleOrNull()
        val parsedMb = if (parsedNum != null && parsedNum.isFinite() && parsedNum > 0.0) {
            if (tplSizeUnit == SizeUnit.GB) (parsedNum * 1024.0).roundToInt() else parsedNum.roundToInt()
        } else 0
        val tplSizeOk = parsedMb in 16..65536
        val tplFsOk = tplSizeOk && tplFs.supportsSizeMb(parsedMb)
        val tplValid = tplLabel.trim().isNotEmpty() && tplSizeOk && tplFsOk

        AlertDialog(
            onDismissRequest = { showTemplateEditor = false },
            containerColor = PocketColors.surfaceCard,
            title = { Text(if (existing == null) "Add Quick Template" else "Edit Quick Template", color = PocketColors.textPrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).dismissFocusOnTap(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = tplLabel,
                        onValueChange = { tplLabel = it.take(24) },
                        label = { Text("Template label") },
                        placeholder = { Text("e.g. BIOS, Tools 4G") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = pocketTextFieldColors()
                    )
                    OutlinedTextField(
                        value = tplDefaultName,
                        onValueChange = { tplDefaultName = it.replace("/", "").replace("\\", "").take(48) },
                        label = { Text("Default filename (optional)") },
                        placeholder = { Text("e.g. bios-update") },
                        suffix = { Text(".img", style = MaterialTheme.typography.labelSmall, color = PocketColors.accentSoft) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = pocketTextFieldColors()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = tplSizeText,
                            onValueChange = { raw ->
                                tplSizeText = if (tplSizeUnit == SizeUnit.GB) {
                                    val c = raw.filter { it.isDigit() || it == '.' }
                                    val d = c.indexOf('.')
                                    if (d == -1) c else c.substring(0, d + 1) + c.substring(d + 1).replace(".", "")
                                } else {
                                    raw.filter { it.isDigit() }
                                }.take(6)
                            },
                            label = { Text("Size (${tplSizeUnit.label})") },
                            singleLine = true,
                            isError = tplSizeText.isNotEmpty() && !tplSizeOk,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = if (tplSizeUnit == SizeUnit.GB) KeyboardType.Decimal else KeyboardType.Number
                            ),
                            modifier = Modifier.weight(1f),
                            colors = pocketTextFieldColors()
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = PocketColors.surfaceInput,
                            border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                        ) {
                            Row(modifier = Modifier.padding(4.dp)) {
                                SizeUnit.entries.forEach { newU ->
                                    val active = tplSizeUnit == newU
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (active) PocketColors.accent else PocketColors.surfaceInput,
                                        modifier = Modifier.bounceClick {
                                            if (newU != tplSizeUnit) {
                                                val cur = tplSizeText.toDoubleOrNull()
                                                tplSizeUnit = newU
                                                if (cur != null && cur > 0.0) {
                                                    tplSizeText = if (newU == SizeUnit.GB) {
                                                        String.format(Locale.US, "%.2f", cur / 1024.0).trimEnd('0').trimEnd('.')
                                                    } else (cur * 1024.0).roundToInt().toString()
                                                }
                                            }
                                        }
                                    ) {
                                        Text(
                                            text = newU.label,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (active) PocketColors.onAccent else PocketColors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BlankDriveFilesystem.entries.forEach { fs ->
                            val fsActive = tplFs == fs
                            val fsAllowed = !tplSizeOk || fs.supportsSizeMb(parsedMb)
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .alpha(if (fsAllowed) 1f else 0.45f)
                                    .bounceClick(enabled = fsAllowed) { tplFs = fs },
                                shape = RoundedCornerShape(8.dp),
                                color = if (fsActive) PocketColors.accentBg else PocketColors.surfaceInput,
                                border = BorderStroke(PocketTokens.CardBorderWidth, if (fsActive) PocketColors.accent else PocketColors.border)
                            ) {
                                Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        fs.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (fsActive) PocketColors.accentSoft else PocketColors.textPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    if (tplSizeOk && !tplFsOk) {
                        Text(
                            "FAT32 supports 64 MB–32 GB. Pick another size or filesystem.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketColors.danger
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = tplValid,
                    onClick = {
                        val saved = BlankDriveTemplate(
                            id = existing?.id ?: "tpl_${System.currentTimeMillis()}",
                            label = tplLabel.trim(),
                            defaultName = tplDefaultName.trim(),
                            sizeMb = parsedMb,
                            filesystemName = tplFs.name
                        )
                        val updatedList = if (existing == null) {
                            templates + saved
                        } else {
                            templates.map { if (it.id == existing.id) saved else it }
                        }
                        onUpdateTemplates(updatedList)
                        showTemplateEditor = false
                    }
                ) {
                    Text(if (existing == null) "Save" else "Update", color = if (tplValid) PocketColors.accentSoft else PocketColors.textMuted, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTemplateEditor = false }) {
                    Text("Cancel", color = PocketColors.textSecondary)
                }
            }
        )
    }
}
