package com.pocketboot.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class StorageHygieneSummary(
    val isoBytes: Long = 0L,
    val isoCount: Int = 0,
    val imgActualBytes: Long = 0L,
    val imgVirtualBytes: Long = 0L,
    val imgCount: Int = 0,
    val sparseSavedBytes: Long = 0L,
    val compressedBytes: Long = 0L,
    val compressedCount: Int = 0,
    val driverPacksBytes: Long = 0L,
    val driverPacksCount: Int = 0,
    val tempBytes: Long = 0L,
    val safeTempBytes: Long = 0L,
    val resumableBytes: Long = 0L,
    val phoneFreeBytes: Long = 0L
) {
    val totalOnDiskBytes: Long get() = isoBytes + imgActualBytes + compressedBytes + driverPacksBytes + tempBytes
}

object StorageHygieneCalculator {
    fun summarize(
        images: List<ImageFile>,
        driverPacks: List<DriverPackItem>,
        tempStats: TempStorageStats,
        phoneFreeBytes: Long
    ): StorageHygieneSummary {
        var isoBytes = 0L; var isoCount = 0
        var imgActual = 0L; var imgVirtual = 0L; var imgCount = 0
        var compBytes = 0L; var compCount = 0
        images.forEach { img ->
            val actual = img.actualDiskBytes.takeIf { it > 0L } ?: img.sizeBytes
            when {
                IsoInspector.isCompressedImageName(img.name) -> {
                    compBytes += actual
                    compCount++
                }
                img.name.endsWith(".iso", ignoreCase = true) -> {
                    isoBytes += actual
                    isoCount++
                }
                else -> {
                    imgActual += actual
                    imgVirtual += img.sizeBytes
                    imgCount++
                }
            }
        }
        val sparseSaved = (imgVirtual - imgActual).coerceAtLeast(0L)
        return StorageHygieneSummary(
            isoBytes = isoBytes,
            isoCount = isoCount,
            imgActualBytes = imgActual,
            imgVirtualBytes = imgVirtual,
            imgCount = imgCount,
            sparseSavedBytes = sparseSaved,
            compressedBytes = compBytes,
            compressedCount = compCount,
            driverPacksBytes = driverPacks.sumOf { it.sizeBytes },
            driverPacksCount = driverPacks.size,
            tempBytes = tempStats.totalBytes,
            safeTempBytes = tempStats.workTempBytes + tempStats.rootTmpBytes,
            resumableBytes = tempStats.resumableBytes,
            phoneFreeBytes = phoneFreeBytes
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageHygieneSheet(
    images: List<ImageFile>,
    isoTypes: Map<String, IsoOsType>,
    status: GadgetStatus,
    settings: AppSettings,
    isOperationActive: Boolean,
    onDismiss: () -> Unit,
    onLibraryChanged: () -> Unit,
    onMessage: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var summary by remember { mutableStateOf<StorageHygieneSummary?>(null) }
    var busyOp by remember { mutableStateOf<String?>(null) }
    var refreshNonce by remember { mutableStateOf(0) }
    var confirmClearResumables by remember { mutableStateOf(false) }

    val unmountedMultiBoot = remember(images, isoTypes, status) {
        images.filter { img ->
            val os = isoTypes[img.path] ?: IsoInspector.quickGuessByName(img.name)
            os == IsoOsType.VENTOY_IMAGE && status.mountedLunFor(img.path) == null
        }
    }

    LaunchedEffect(images, settings.defaultDir, settings.scanDirs, refreshNonce, isOperationActive) {
        if (isOperationActive) return@LaunchedEffect
        summary = withContext(Dispatchers.IO) {
            val packs = DriverPackManager.listPacks(settings.defaultDir)
            val temp = UsbGadgetEngine.getTempStorageStats(context, settings.scanDirs + settings.defaultDir)
            val free = UsbGadgetEngine.getFreeSpaceBytes(settings.defaultDir)
            StorageHygieneCalculator.summarize(images, packs, temp, free)
        }
    }

    PocketModalBottomSheet(
        onDismissRequest = { if (busyOp == null) onDismiss() },
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { busyOp == null }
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
                icon = Icons.Rounded.Storage,
                tint = PocketColors.infoBlue,
                iconBg = PocketColors.infoBlueBg,
                title = "Storage Hygiene",
                subtitle = summary?.let {
                    "${UsbGadgetEngine.formatBytes(it.totalOnDiskBytes)} used · ${UsbGadgetEngine.formatBytes(it.phoneFreeBytes)} free"
                } ?: "Analyzing phone storage…",
                subtitleMono = true
            )

            val s = summary
            if (s == null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isOperationActive) {
                        Text(
                            "Paused while an active build or download is running.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketColors.warning
                        )
                    } else {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = PocketColors.accent)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Calculating real vs. virtual disk usage…", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                    }
                }
            } else {
                PocketGroupedCard {
                    Column(modifier = Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        HygieneRow("ISO Images (${s.isoCount})", UsbGadgetEngine.formatBytes(s.isoBytes), PocketColors.accentSoft)
                        PocketHairlineDivider()
                        HygieneRow(
                            "Virtual Drives (${s.imgCount})",
                            if (s.sparseSavedBytes > 64L * 1024L * 1024L) {
                                "${UsbGadgetEngine.formatBytes(s.imgActualBytes)} real / ${UsbGadgetEngine.formatBytes(s.imgVirtualBytes)} virtual"
                            } else {
                                UsbGadgetEngine.formatBytes(s.imgActualBytes)
                            },
                            PocketColors.infoBlue
                        )
                        if (s.sparseSavedBytes > 64L * 1024L * 1024L) {
                            Text(
                                "Sparse allocation is currently saving ${UsbGadgetEngine.formatBytes(s.sparseSavedBytes)} of phone storage.",
                                fontSize = 11.sp,
                                color = PocketColors.success
                            )
                        }
                        PocketHairlineDivider()
                        HygieneRow("Compressed Archives (${s.compressedCount})", UsbGadgetEngine.formatBytes(s.compressedBytes), PocketColors.violet)
                        PocketHairlineDivider()
                        HygieneRow("Saved Driver Packs (${s.driverPacksCount})", UsbGadgetEngine.formatBytes(s.driverPacksBytes), PocketColors.textPrimary)
                        PocketHairlineDivider()
                        HygieneRow(
                            "Temp & Staging Cache",
                            UsbGadgetEngine.formatBytes(s.safeTempBytes),
                            if (s.safeTempBytes > 0L) PocketColors.warning else PocketColors.success
                        )
                        if (s.resumableBytes > 0L) {
                            PocketHairlineDivider()
                            HygieneRow(
                                "Paused Downloads (Resumable)",
                                UsbGadgetEngine.formatBytes(s.resumableBytes),
                                PocketColors.infoBlue
                            )
                        }
                    }
                }

                val topLargest = remember(images) {
                    images
                        .sortedByDescending { it.actualDiskBytes.takeIf { b -> b > 0L } ?: it.sizeBytes }
                        .take(5)
                }
                if (topLargest.isNotEmpty()) {
                    PocketSectionHeader("Top ${topLargest.size} Largest Drives")
                    PocketGroupedCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(13.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            topLargest.forEachIndexed { idx, img ->
                                val actual = img.actualDiskBytes.takeIf { it > 0L } ?: img.sizeBytes
                                val sizeColor = when {
                                    actual >= 8L * 1024L * 1024L * 1024L -> PocketColors.warning
                                    actual >= 4L * 1024L * 1024L * 1024L -> PocketColors.accentSoft
                                    else -> PocketColors.textPrimary
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${idx + 1}.",
                                        style = PocketColors.monoStyle,
                                        color = PocketColors.textMuted
                                    )
                                    Text(
                                        img.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PocketColors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        UsbGadgetEngine.formatBytes(actual),
                                        style = PocketColors.monoStyle,
                                        color = sizeColor
                                    )
                                }
                                if (idx != topLargest.lastIndex) PocketHairlineDivider()
                            }
                        }
                    }
                }

                busyOp?.let { activeLabel ->
                    Surface(shape = RoundedCornerShape(10.dp), color = PocketColors.accentBg, border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.accent)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = PocketColors.accent)
                            Text(activeLabel, style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                        }
                    }
                }

                Button(
                    onClick = {
                        scope.launch {
                            busyOp = "Cleaning orphan temp & staging files…"
                            val res = UsbGadgetEngine.cleanTempStorage(
                                context,
                                settings.scanDirs + settings.defaultDir,
                                includeResumable = false
                            )
                            busyOp = null
                            refreshNonce++
                            onMessage(res.userMessage, !res.success)
                        }
                    },
                    enabled = busyOp == null && !isOperationActive && s.safeTempBytes > 0L,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) {
                    Icon(Icons.Rounded.CleaningServices, null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (s.safeTempBytes > 0L) "Clean Safe Cache (${UsbGadgetEngine.formatBytes(s.safeTempBytes)})" else "Staging Cache Clean",
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (s.resumableBytes > 0L) {
                    OutlinedButton(
                        onClick = { confirmClearResumables = true },
                        enabled = busyOp == null && !isOperationActive,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.danger.copy(alpha = 0.6f))
                    ) {
                        Text(
                            "Delete Paused Downloads (${UsbGadgetEngine.formatBytes(s.resumableBytes)})",
                            color = PocketColors.danger,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                if (unmountedMultiBoot.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                var okCount = 0
                                val errors = mutableListOf<String>()
                                for ((idx, mb) in unmountedMultiBoot.withIndex()) {
                                    busyOp = "Reclaiming sparse space (${idx + 1}/${unmountedMultiBoot.size}): ${mb.name}"
                                    val r = VentoyImageBuilder.reclaimSparseSpace(context, mb.path) {}
                                    if (r.success) okCount++
                                    else errors += "${mb.name}: ${r.userMessage}"
                                }
                                busyOp = null
                                refreshNonce++
                                onLibraryChanged()
                                val msg = buildString {
                                    append("Reclaimed sparse space on $okCount/${unmountedMultiBoot.size} Multi-Boot drive(s).")
                                    if (errors.isNotEmpty()) {
                                        append(" Failed: ")
                                        append(errors.joinToString("; "))
                                    }
                                }
                                onMessage(msg, errors.isNotEmpty())
                            }
                        },
                        enabled = busyOp == null && !isOperationActive,
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.75.dp, PocketColors.success)
                    ) {
                        Text(
                            "Reclaim Sparse Space (${unmountedMultiBoot.size} Multi-Boot Drive${if (unmountedMultiBoot.size == 1) "" else "s"})",
                            color = PocketColors.success,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }

    if (confirmClearResumables) {
        PocketConfirmDialog(
            title = "Delete Paused Downloads?",
            message = "This permanently removes ${UsbGadgetEngine.formatBytes(summary?.resumableBytes ?: 0L)} of paused resumable download progress.",
            confirmLabel = "Delete Paused",
            destructive = true,
            onDismiss = { confirmClearResumables = false },
            onConfirm = {
                scope.launch {
                    busyOp = "Removing paused download cache…"
                    val res = UsbGadgetEngine.cleanTempStorage(
                        context,
                        settings.scanDirs + settings.defaultDir,
                        includeResumable = true
                    )
                    busyOp = null
                    refreshNonce++
                    onMessage(res.userMessage, !res.success)
                }
            }
        )
    }
}

@Composable
private fun HygieneRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
        Text(value, style = PocketColors.monoStyle, color = valueColor)
    }
}
