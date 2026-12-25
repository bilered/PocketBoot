package com.pocketboot.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding

enum class DiagLevel { PASS, WARN, FAIL }

data class DiagCheckItem(
    val title: String,
    val detail: String,
    val level: DiagLevel
)

object PreFlightDiagnostics {

    suspend fun runAll(context: Context): List<DiagCheckItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<DiagCheckItem>()
        val status = UsbGadgetEngine.getStatus()

        val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "unknown" }
        val isArm64 = Build.SUPPORTED_ABIS.any { it.equals("arm64-v8a", ignoreCase = true) }
        items.add(
            if (isArm64) {
                DiagCheckItem(
                    title = "CPU Architecture (ARM64)",
                    detail = "Primary ABI: $primaryAbi · Bundled static tools supported",
                    level = DiagLevel.PASS
                )
            } else {
                DiagCheckItem(
                    title = "Non-ARM64 Device ($primaryAbi)",
                    detail = "Bundled formatting & ISO builder tools are ARM64-only. Mounting existing images still works if kernel supports f_mass_storage.",
                    level = DiagLevel.WARN
                )
            }
        )

        items.add(
            if (status.hasRoot) {
                DiagCheckItem(
                    title = "Root Access (${status.rootManager})",
                    detail = "Root granted · SELinux: ${status.selinuxMode} · Kernel: ${status.kernelVersion}",
                    level = DiagLevel.PASS
                )
            } else {
                DiagCheckItem(
                    title = "Root Access Missing",
                    detail = "Grant root permission in Magisk, KernelSU, or APatch.",
                    level = DiagLevel.FAIL
                )
            }
        )

        items.add(
            when {
                !status.configFsReady -> DiagCheckItem(
                    title = "ConfigFS USB Gadget",
                    detail = "ConfigFS gadget directory not found on this kernel.",
                    level = DiagLevel.FAIL
                )
                status.multiLunSupported -> DiagCheckItem(
                    title = "ConfigFS + Multi-LUN (LUN 0 & LUN 1)",
                    detail = "${status.gadgetPath} ready · Dual simultaneous mounts supported",
                    level = DiagLevel.PASS
                )
                else -> DiagCheckItem(
                    title = "ConfigFS Ready (Single LUN)",
                    detail = "${status.gadgetPath} ready · Kernel supports LUN 0 only",
                    level = DiagLevel.WARN
                )
            }
        )

        val diagProbeScript = """
            echo "CFS=${'$'}(getprop sys.usb.configfs 2>/dev/null | head -n 1)"
            echo "FUSEDEV=${'$'}([ -e /dev/fuse ] && echo yes || echo no)"
            echo "LOOPCNT=${'$'}(ls /dev/block/loop[0-9]* 2>/dev/null | wc -l | tr -d ' ')"
            echo "PROCFS_START"
            cat /proc/filesystems 2>/dev/null
            echo "PROCFS_END"
        """.trimIndent()
        var cfsProp = ""
        var hasFuseDev = false
        var loopCount = 0
        val procFsSet = mutableSetOf<String>()
        var inProcFs = false
        if (status.hasRoot) {
            runCatching {
                Shell.cmd(diagProbeScript).exec().out.forEach { rawLine ->
                    val line = rawLine.trim()
                    when {
                        line == "PROCFS_START" -> inProcFs = true
                        line == "PROCFS_END" -> inProcFs = false
                        inProcFs -> {
                            val fs = line.substringAfterLast('\t').substringAfterLast(' ').lowercase()
                            if (fs.isNotEmpty()) procFsSet.add(fs)
                        }
                        line.startsWith("CFS=") -> cfsProp = line.removePrefix("CFS=")
                        line.startsWith("FUSEDEV=") -> hasFuseDev = line.removePrefix("FUSEDEV=") == "yes"
                        line.startsWith("LOOPCNT=") -> loopCount = line.removePrefix("LOOPCNT=").toIntOrNull() ?: 0
                    }
                }
            }
        }
        items.add(
            if (status.udcName.isNotBlank()) {
                DiagCheckItem(
                    title = "Physical USB-C Controller",
                    detail = "UDC: ${status.udcName} · configfs=$cfsProp",
                    level = DiagLevel.PASS
                )
            } else {
                DiagCheckItem(
                    title = "USB Controller (UDC)",
                    detail = "No physical controller detected under /sys/class/udc.",
                    level = DiagLevel.FAIL
                )
            }
        )

        val speedLow = status.usbLinkSpeed.lowercase()
        val stateLow = status.usbLinkState.lowercase()
        items.add(
            when {
                stateLow == "configured" && (speedLow.contains("super") || speedLow.contains("5000") || speedLow.contains("10000")) ->
                    DiagCheckItem(
                        title = "USB-C Cable & Link Speed",
                        detail = "${status.friendlySpeedLabel} · Connected to PC host (optimal for fast OS booting)",
                        level = DiagLevel.PASS
                    )
                stateLow == "configured" && speedLow.contains("high") ->
                    DiagCheckItem(
                        title = "USB-C Cable & Link Speed",
                        detail = "${status.friendlySpeedLabel} · Working, but using a USB 3.0+ data cable/port will boot Windows much faster",
                        level = DiagLevel.WARN
                    )
                else ->
                    DiagCheckItem(
                        title = "USB-C Cable & Link Speed",
                        detail = "Link: ${status.friendlySpeedLabel} (state=${status.usbLinkState}). Plug into a PC with a data-capable USB-C cable (avoid charge-only cables).",
                        level = DiagLevel.WARN
                    )
            }
        )

        val procFs: Set<String> = procFsSet
        val hasNtfs3 = "ntfs3" in procFs || "tntfs" in procFs || "ufsd" in procFs
        val hasFuse = ("fuse" in procFs || "fuseblk" in procFs) && hasFuseDev
        val hasExfat = "exfat" in procFs || "sdfat" in procFs
        val hasVfat = "vfat" in procFs
        val hasExt4 = "ext4" in procFs

        items.add(
            DiagCheckItem(
                title = "Kernel Loop Devices",
                detail = if (loopCount >= 8) {
                    "$loopCount loop nodes available for mounting & exploring .img drives"
                } else if (loopCount > 0) {
                    "Only $loopCount loop nodes detected (may limit simultaneous operations)"
                } else {
                    "Could not inspect /dev/block/loop* nodes"
                },
                level = when {
                    loopCount >= 8 -> DiagLevel.PASS
                    loopCount > 0 -> DiagLevel.WARN
                    else -> DiagLevel.WARN
                }
            )
        )

        val libDir = context.applicationInfo.nativeLibraryDir
        fun hasExec(name: String): Boolean = File(libDir, name).let { it.exists() && it.canExecute() }
        val has7z = hasExec("lib7zzs.so")
        val hasZstd = hasExec("libzstd.so")
        val hasNtfs = hasExec("libmkfs_ntfs.so")
        val hasNtfs3g = hasExec("libntfs_3g.so")
        val hasMsSys = hasExec("libms_sys.so")
        val hasExfatBin = hasExec("libmkfs_exfat.so")
        val hasFatBin = hasExec("libmkfs_fat.so")
        val hasNtfsResize = hasExec("libntfsresize.so")
        val hasUefiAsset = runCatching { context.assets.open("uefi-ntfs.img").use { it.available() > 0 } }.getOrDefault(false)

        val ntfsMode = when {
            hasNtfs3 -> "Kernel NTFS"
            hasFuse && hasNtfs3g -> "FUSE NTFS"
            else -> "Unavailable"
        }
        val fsDetail = "NTFS=$ntfsMode · fuse=${if (hasFuse) "YES" else "NO"} · ext4=${if (hasExt4) "YES" else "NO"} · exfat=${if (hasExfat) "YES" else "NO"}"
        items.add(
            DiagCheckItem(
                title = "Kernel & FUSE Filesystems",
                detail = fsDetail,
                level = when {
                    (hasNtfs3 || (hasFuse && hasNtfs3g)) && hasExt4 -> DiagLevel.PASS
                    hasVfat -> DiagLevel.WARN
                    else -> DiagLevel.FAIL
                }
            )
        )

        val toolDetail = "7zzs=${if (has7z) "OK" else "NO"} · zstd=${if (hasZstd) "OK" else "NO"} · NTFS=${if (hasNtfs && hasNtfs3g) "OK" else "NO"} · Resize=${if (hasNtfsResize) "OK" else "NO"} · exFAT=${if (hasExfatBin) "OK" else "NO"} · FAT32=${if (hasFatBin) "OK" else "NO"} · MBR=${if (hasMsSys) "OK" else "NO"} · UEFI=${if (hasUefiAsset) "OK" else "NO"}"
        items.add(
            DiagCheckItem(
                title = "Bundled Static ARM64 Tools",
                detail = toolDetail,
                level = when {
                    has7z && hasZstd && hasNtfs && hasNtfs3g && hasNtfsResize && hasExfatBin && hasFatBin && hasMsSys && hasUefiAsset -> DiagLevel.PASS
                    has7z && hasNtfs -> DiagLevel.WARN
                    else -> DiagLevel.FAIL
                }
            )
        )

        val stayOn = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, 0) > 0
        }.getOrDefault(false)
        val ignoringBattery = runCatching {
            val pm = context.getSystemService(PowerManager::class.java)
            pm?.isIgnoringBatteryOptimizations(context.packageName) ?: true
        }.getOrDefault(true)
        val winTools = BuildThermalHelper.inspectWindowsTools(context)
        val winDetail = "7zzs=${if (winTools.sevenZip != null) "OK" else "NO"} · wimlib=${if (winTools.wimlib != null) "OK" else "NO"} · reged=${if (winTools.chntpw != null) "OK" else "NO"}"
        items.add(
            DiagCheckItem(
                title = "Windows Imaging Tools",
                detail = winDetail,
                level = if (winTools.ready) DiagLevel.PASS else DiagLevel.WARN
            )
        )

        val ventoyInfo = VentoyImageBuilder.getInstalledVentoyInfo(context)
        items.add(
            DiagCheckItem(
                title = "Multi-Boot Engine",
                detail = if (ventoyInfo.ready) {
                    "v${ventoyInfo.version} (${if (ventoyInfo.isUpdatedInApp) "Updated in-app" else "Bundled in APK"}) · Unlimited over 2.2 GB ISO boot via USB Disk"
                } else {
                    "Boot files missing — tap Settings → Multi-Boot Engine → Update"
                },
                level = if (ventoyInfo.ready) DiagLevel.PASS else DiagLevel.WARN
            )
        )

        items.add(
            DiagCheckItem(
                title = "Battery Optimization Exemption",
                detail = if (ignoringBattery) {
                    "Unrestricted background execution enabled for long ISO downloads & builds"
                } else {
                    "Restricted — Android may kill active transfers or builds when screen is off"
                },
                level = if (ignoringBattery) DiagLevel.PASS else DiagLevel.WARN
            )
        )

        items.add(
            DiagCheckItem(
                title = "USB Stability & Hot-Plug Guard",
                detail = if (stayOn) {
                    "Stay awake ON · Hot-plug auto-rebind active · Virtual CD cap: 2.2 GB (USB Disk unlimited)"
                } else {
                    "Enable 'Stay awake' in Developer Options · Hot-plug active · Virtual CD cap: 2.2 GB"
                },
                level = if (stayOn) DiagLevel.PASS else DiagLevel.WARN
            )
        )

        items
    }

    suspend fun runStorageBenchmark(context: Context, sizeMb: Int = 64): Pair<Double, Double>? = withContext(Dispatchers.IO) {
        val totalBytes = sizeMb * 1024L * 1024L
        val freeBytes = runCatching { context.cacheDir.usableSpace }.getOrDefault(0L)
        if (freeBytes in 1L until (totalBytes + 64L * 1024L * 1024L)) {
            return@withContext null
        }
        val chunk = ByteArray(1024 * 1024) { (it and 0xFF).toByte() }
        val tmp = File(context.cacheDir, "pb_bench_${System.currentTimeMillis()}.tmp")
        try {
            val wStart = System.nanoTime()
            tmp.outputStream().use { fos ->
                repeat(sizeMb) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    fos.write(chunk)
                }
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            val wSec = ((System.nanoTime() - wStart) / 1_000_000_000.0).coerceAtLeast(0.001)
            val writeMbPerSec = sizeMb / wSec

            val readBuf = ByteArray(1024 * 1024)
            var readTotal = 0L
            val rStart = System.nanoTime()
            tmp.inputStream().use { fis ->
                while (true) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    val n = fis.read(readBuf)
                    if (n <= 0) break
                    readTotal += n
                }
            }
            val rSec = ((System.nanoTime() - rStart) / 1_000_000_000.0).coerceAtLeast(0.001)
            val readMbPerSec = (readTotal / (1024.0 * 1024.0)) / rSec
            if (readTotal < totalBytes) return@withContext null
            writeMbPerSec to readMbPerSec
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { tmp.delete() }
        }
    }

    fun formatReport(items: List<DiagCheckItem>, context: Context? = null): String {
        val sb = StringBuilder()
        sb.appendLine("PocketBoot v${BuildConfig.VERSION_NAME} Compatibility Report")
        sb.appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.HARDWARE})")
        sb.appendLine("OS: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ABIs: ${Build.SUPPORTED_ABIS.joinToString()}")
        if (context != null) {
            val extra = runCatching {
                val res = Shell.cmd(
                    """
                    echo "KERNEL=${'$'}(uname -r 2>/dev/null)"
                    echo "GETENFORCE=${'$'}(getenforce 2>/dev/null)"
                    echo "UDCS=${'$'}(ls /sys/class/udc 2>/dev/null | tr '\n' ' ')"
                    echo "FUNCS=${'$'}(ls /config/usb_gadget/g1/functions 2>/dev/null | tr '\n' ' ')"
                    echo "LOSETUP=${'$'}(command -v losetup 2>/dev/null || echo missing)"
                    echo "TRUNCATE=${'$'}(command -v truncate 2>/dev/null || echo missing)"
                    echo "DIR_Z=${'$'}(ls -Zd /data/media/0/PocketBoot /data/media/0/Download 2>/dev/null | awk '{print ${'$'}1}' | tr '\n' ' ')"
                    """.trimIndent()
                ).exec()
                res.out.joinToString("\n")
            }.getOrDefault("")
            if (extra.isNotBlank()) {
                sb.appendLine("--- Kernel & Gadget (no personal files) ---")
                sb.appendLine(extra.trim())
            }
        }
        sb.appendLine("--- Checks ---")
        items.forEach { item ->
            sb.appendLine("[${item.level.name}] ${item.title}: ${item.detail}")
        }
        return sb.toString().trim()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsSheet(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checks by remember { mutableStateOf<List<DiagCheckItem>>(emptyList()) }
    var running by remember { mutableStateOf(true) }
    var copiedReport by remember { mutableStateOf(false) }
    var benchRunning by remember { mutableStateOf(false) }
    var benchSizeMb by remember { mutableStateOf(64) }
    var benchUsbLabel by remember { mutableStateOf("") }
    var benchResult by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var benchFailed by remember { mutableStateOf(false) }

    fun runChecks() {
        if (running && checks.isNotEmpty()) return
        scope.launch {
            copiedReport = false
            running = true
            try {
                checks = PreFlightDiagnostics.runAll(context)
            } finally {
                running = false
            }
        }
    }

    LaunchedEffect(Unit) { runChecks() }
    LaunchedEffect(copiedReport) {
        if (copiedReport) {
            kotlinx.coroutines.delay(2000L)
            copiedReport = false
        }
    }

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
        ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PocketSheetHeader(
                icon = Icons.Rounded.HealthAndSafety,
                tint = PocketColors.success,
                iconBg = PocketColors.successBg,
                title = "Pre-Flight Diagnostics",
                subtitle = "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}"
            )

            if (running) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(color = PocketColors.accent)
                        Text("Inspecting kernel, ConfigFS & bundled tools…", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                    }
                }
            } else {
                val passCount = checks.count { it.level == DiagLevel.PASS }
                val warnCount = checks.count { it.level == DiagLevel.WARN }
                val failCount = checks.count { it.level == DiagLevel.FAIL }
                if (checks.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        PocketStatusBadge("$passCount Pass", PocketColors.success, PocketColors.successBg)
                        if (warnCount > 0) PocketStatusBadge("$warnCount Warn", PocketColors.warning, PocketColors.warningBg)
                        if (failCount > 0) PocketStatusBadge("$failCount Fail", PocketColors.danger, PocketColors.dangerBg)
                    }
                }
                checks.forEach { item ->
                    val (bg, tint, icon) = when (item.level) {
                        DiagLevel.PASS -> Triple(PocketColors.successBg, PocketColors.success, Icons.Rounded.CheckCircle)
                        DiagLevel.WARN -> Triple(PocketColors.warningBg, PocketColors.warning, Icons.Rounded.WarningAmber)
                        DiagLevel.FAIL -> Triple(PocketColors.dangerBg, PocketColors.danger, Icons.Rounded.ErrorOutline)
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = PocketColors.surfaceInput,
                        border = BorderStroke(PocketTokens.CardBorderWidth, if (item.level == DiagLevel.PASS) PocketColors.border else tint)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(bg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(item.title, style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                                Text(item.detail, style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                            }
                            if (item.level != DiagLevel.PASS && item.detail.contains("Stay awake", ignoreCase = true)) {
                                TextButton(onClick = {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
                                }) {
                                    Text("Fix", color = PocketColors.accentSoft, fontWeight = FontWeight.SemiBold)
                                }
                            } else if (item.level != DiagLevel.PASS && item.title.contains("Battery Optimization", ignoreCase = true)) {
                                TextButton(onClick = {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                                }) {
                                    Text("Allow", color = PocketColors.accentSoft, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // 64 MB / 100 MB Sequential Storage Benchmark + USB Link Card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PocketColors.surfaceInput,
                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(PocketColors.infoBlueBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Speed, null, tint = PocketColors.infoBlue, modifier = Modifier.size(18.dp))
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Storage Speed Benchmark", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                                Text(
                                    text = when {
                                        benchRunning -> "Writing & reading $benchSizeMb MB temp file…"
                                        benchResult != null -> String.format(java.util.Locale.US, "Write %.0f MB/s · Read %.0f MB/s ($benchSizeMb MB · cached read)", benchResult!!.first, benchResult!!.second)
                                        benchFailed -> "Benchmark failed (check free storage space)"
                                        else -> "Measure real sequential write/read MB/s"
                                    },
                                    style = if (benchResult != null) PocketColors.monoStyle else MaterialTheme.typography.bodySmall,
                                    color = if (benchFailed) PocketColors.danger else PocketColors.textSecondary
                                )
                                if (benchUsbLabel.isNotBlank()) {
                                    Text("USB link: $benchUsbLabel", style = PocketColors.monoStyle, color = PocketColors.accentSoft)
                                }
                            }
                            if (benchRunning) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = PocketColors.accent)
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            benchRunning = true
                                            benchFailed = false
                                            try {
                                                val st = UsbGadgetEngine.getStatus()
                                                benchUsbLabel = st.friendlySpeedLabel
                                                val r = PreFlightDiagnostics.runStorageBenchmark(context, benchSizeMb)
                                                benchResult = r
                                                benchFailed = r == null
                                            } finally {
                                                benchRunning = false
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                                ) {
                                    Text(if (benchResult != null) "Re-run" else "Run", style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary)
                                }
                            }
                        }
                        PocketSegmentedControl(
                            options = listOf(64, 100),
                            selected = benchSizeMb,
                            labelFor = { "$it MB" },
                            onSelect = { if (!benchRunning) benchSizeMb = it }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
        if (!running) {
            PocketHairlineDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { runChecks() },
                    modifier = Modifier
                        .weight(0.85f)
                        .height(PocketTokens.PrimaryButtonHeight),
                    shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                ) {
                    Icon(Icons.Rounded.Refresh, null, tint = PocketColors.textPrimary, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Re-run", style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary, maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        val report = PreFlightDiagnostics.formatReport(checks, context)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "PocketBoot Compatibility Report (${Build.MODEL})")
                            putExtra(Intent.EXTRA_TEXT, report)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(shareIntent, "Share Compatibility Report"))
                        }
                    },
                    modifier = Modifier
                        .weight(0.9f)
                        .height(PocketTokens.PrimaryButtonHeight),
                    shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                ) {
                    Icon(Icons.Rounded.Share, null, tint = PocketColors.textPrimary, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Share", style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary, maxLines = 1)
                }
                Button(
                    onClick = {
                        val report = PreFlightDiagnostics.formatReport(checks, context)
                        val cm = context.getSystemService(ClipboardManager::class.java)
                        cm?.setPrimaryClip(ClipData.newPlainText("PocketBoot Compatibility Report", report))
                        copiedReport = true
                    },
                    modifier = Modifier
                        .weight(1.1f)
                        .height(PocketTokens.PrimaryButtonHeight),
                    shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PocketColors.accent,
                        contentColor = PocketColors.onAccent
                    )
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (copiedReport) "Copied!" else "Copy", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
        }
    }
}
