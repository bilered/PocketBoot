package com.pocketboot.app

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class OtgFlashMode(val shortLabel: String, val title: String, val subtitle: String) {
    DIRECT_WINDOWS("Win", "Direct Windows USB", "GPT/MBR + NTFS + UEFI:NTFS, Tweaks, Bypass & Drivers"),
    DIRECT_LINUX("Linux", "Direct Linux + Persistence", "Extracted FAT32 or Hybrid DD + ext4 Persistence"),
    DIRECT_MULTIBOOT("Multi", "Direct Multi-Boot USB", "Full-capacity Multi-Boot pen drive + Tweaks & Drivers"),
    RAW_DD("DD", "Raw / Streaming DD", "Sector-for-sector .img / .xz / .gz / .zst + Verify"),
    BACKUP_USB("Backup", "Backup / Clone USB", "Read-only clone of physical USB drive to .img or .img.zst")
}

data class OtgUsbDevice(
    val devName: String,
    val devPath: String,
    val vendor: String,
    val model: String,
    val sizeBytes: Long,
    val sysfsRealPath: String,
    val readOnly: Boolean,
    val mountedPoints: List<String> = emptyList(),
    val logicalBlockSize: Int = 512,
    val devMajorMinor: String = ""
) {
    val displayTitle: String
        get() = listOf(vendor, model).map { it.trim() }.filter { it.isNotEmpty() }
            .joinToString(" ").ifBlank { "USB Storage ($devName)" }
}

data class OtgFlashConfig(
    val sourceFile: ImageFile,
    val targetDevice: OtgUsbDevice,
    val verifyAfterFlash: Boolean = true,
    val fullSha256Verify: Boolean = false
)

data class OtgBackupConfig(
    val sourceDevice: OtgUsbDevice,
    val outputDir: String,
    val outputName: String,
    val compressZst: Boolean = true,
    val computeSha256: Boolean = true
)

/**
 * Physical USB-C OTG pen drive flasher with a 9-layer anti-brick safety lock:
 * 1. Whole-disk regex (`^sd[a-z]+$`), never partitions or mmcblk/loop/dm/zram.
 * 2. Strict canonical sysfs USB bus proof (`/usb\d+/`) + internal bus denylist (`ufshc`, `mmc`, `nvme`, `virtual`).
 * 3. `/proc/mounts` system-mount cross-check (disqualifies any disk touching `/`, `/system`, `/data`, `/vendor`, etc.).
 * 4. Writable (`ro == 0`) & minimum capacity >= 64 MB check.
 * 5. 512-byte logical sector size guard (rejects 4Kn enclosures that would corrupt 512-byte LBA tables).
 * 6. Source size <= target disk capacity fail-closed check (+ 768 MiB Windows boot.wim headroom).
 * 7. USB-C port mutual-exclusion guard (cannot run while ConfigFS LUN is mounted to PC).
 * 8. Multi-namespace Android `sm unmount` + exact `(major,minor)` `vold` unmount gate.
 * 9. Explicit typed `FLASH` confirmation displaying exact hardware fingerprint & mode summary.
 */
object OtgUsbFlasher {

    private const val MIN_OTG_BYTES = 64L * 1024L * 1024L
    private const val VERIFY_CHUNK_MB = 16L
    private const val VERIFY_CHUNK_BYTES = VERIFY_CHUNK_MB * 1024L * 1024L

    private val WHOLE_SD_DISK_RE = Regex("^sd[a-z]+$")
    private val USB_BUS_RE = Regex("/usb\\d+/")
    private val FORBIDDEN_BUS_TOKENS = listOf(
        "ufshc", "/ufs", "mmc", "nvme", "/virtual/", "/loop", "/zram", "/dm-", "/ram", "platform/soc/1d84000"
    )
    private val SYSTEM_MOUNT_PREFIXES = listOf(
        "/", "/system", "/vendor", "/data", "/metadata", "/apex", "/odm",
        "/product", "/efs", "/persist", "/mnt/vendor", "/cache", "/boot", "/system_ext"
    )

    private fun nowTs(): String = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

    private fun shellQuote(value: String): String = ShellSafety.shellQuote(value)

    fun cancelActiveFlash() {
        BuildThermalHelper.cancelActiveBuildProcess()
    }

    fun deriveBackupFileName(dev: OtgUsbDevice, compressZst: Boolean): String {
        val base = dev.displayTitle
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(28)
            .ifBlank { "usb_backup" }
        return if (compressZst) "${base}_backup.img.zst" else "${base}_backup.img"
    }

    fun recommendModeForSource(source: ImageFile?): OtgFlashMode {
        if (source == null) return OtgFlashMode.RAW_DD
        val name = source.name
        if (IsoInspector.isCompressedImageName(name) || name.endsWith(".img", ignoreCase = true)) {
            return OtgFlashMode.RAW_DD
        }
        return when (IsoInspector.quickGuessByName(name)) {
            IsoOsType.WINDOWS -> OtgFlashMode.DIRECT_WINDOWS
            IsoOsType.LINUX, IsoOsType.UTILITY -> OtgFlashMode.DIRECT_LINUX
            else -> OtgFlashMode.RAW_DD
        }
    }

    /**
     * Pure-JVM testable hardware safety validator.
     * Returns `(true, "OK")` ONLY if the block device is proven to be a writable 512 B external USB pen drive.
     */
    fun evaluateBlockDeviceSafety(
        devName: String,
        sysfsRealPath: String,
        readOnly: Boolean,
        sizeBytes: Long,
        procMountsLines: List<String>,
        logicalBlockSize: Int = 512
    ): Pair<Boolean, String> {
        val cleanName = devName.trim()
        if (!WHOLE_SD_DISK_RE.matches(cleanName)) {
            return false to "Rejected $cleanName: not a whole SCSI/USB disk (sd*)."
        }
        val lowSys = sysfsRealPath.trim().lowercase(Locale.US)
        if (lowSys.isEmpty() || !USB_BUS_RE.containsMatchIn(lowSys)) {
            return false to "Rejected $cleanName: sysfs path is not on an external USB host bus."
        }
        FORBIDDEN_BUS_TOKENS.firstOrNull { lowSys.contains(it) }?.let { bad ->
            return false to "Rejected $cleanName: internal/virtual bus token '$bad' detected."
        }
        if (readOnly) {
            return false to "Rejected $cleanName: drive is hardware write-protected (read-only)."
        }
        if (logicalBlockSize != 512) {
            return false to "Rejected $cleanName: unsupported logical sector size ($logicalBlockSize B; 512 B required)."
        }
        if (sizeBytes < MIN_OTG_BYTES) {
            return false to "Rejected $cleanName: capacity too small (${UsbGadgetEngine.formatBytes(sizeBytes)})."
        }
        val devToken1 = "/dev/block/$cleanName"
        val devToken2 = "/dev/$cleanName"
        for (line in procMountsLines) {
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size < 2) continue
            val src = parts[0]
            val mnt = parts[1]
            val matchesThisDisk =
                src == devToken1 || src == devToken2 ||
                    (src.startsWith(devToken1) && src.length > devToken1.length && src[devToken1.length].isDigit()) ||
                    (src.startsWith(devToken2) && src.length > devToken2.length && src[devToken2.length].isDigit())
            if (matchesThisDisk) {
                val isSystemMnt = SYSTEM_MOUNT_PREFIXES.any { pref ->
                    if (pref == "/") mnt == "/" else (mnt == pref || mnt.startsWith("$pref/"))
                }
                if (isSystemMnt) {
                    return false to "Rejected $cleanName: mounted on protected Android system path ($mnt)."
                }
            }
        }
        return true to "OK"
    }

    fun validateSourceFitsDevice(sourceBytes: Long, targetDiskBytes: Long): String? {
        if (sourceBytes <= 0L) return "Source image is empty or missing."
        if (targetDiskBytes < MIN_OTG_BYTES) return "Target USB drive size could not be determined."
        if (sourceBytes > targetDiskBytes) {
            return "Image (${UsbGadgetEngine.formatBytes(sourceBytes)}) is larger than target USB drive (${UsbGadgetEngine.formatBytes(targetDiskBytes)})."
        }
        return null
    }

    fun parseSectorsWrittenFromStat(statLine: String): Long {
        val fields = statLine.trim().split(Regex("\\s+"))
        return fields.getOrNull(6)?.toLongOrNull() ?: 0L
    }

    /**
     * Pure-JVM testable parser extracting ONLY Android `sm` public volume IDs (`public:major,minor`)
     * matching [targetDevNumbers] so sibling USB drives on a hub are never unmounted.
     */
    fun parseSmPublicVolumeIds(smLines: List<String>, targetDevNumbers: Set<String>): List<String> {
        val exactIds = targetDevNumbers
            .map { it.trim().replace(':', ',') }
            .filter { Regex("^\\d+,\\d+$").matches(it) }
            .map { "public:$it" }
            .toSet()
        if (exactIds.isEmpty()) return emptyList()
        val found = linkedSetOf<String>()
        for (raw in smLines) {
            val cols = raw.trim().split(Regex("\\s+"))
            if (cols.size >= 2) {
                val volId = cols[0]
                val state = cols[1].lowercase(Locale.US)
                if (volId in exactIds && state != "unmounted" && state != "ejected") {
                    found.add(volId)
                }
            }
        }
        return found.toList()
    }

    /**
     * Pure-JVM testable parser returning ONLY mount points belonging to [devName], its numeric partitions,
     * or the exact `(major:minor)` pairs in [targetDevNumbers] (never unmounting sibling `sd*` drives on major 8).
     * Decodes `/proc/mounts` octal space escapes (`\040`).
     */
    fun extractTargetMountPoints(
        devName: String,
        targetDevNumbers: Set<String>,
        procMountsLines: List<String>
    ): List<String> {
        val cleanDev = devName.trim()
        if (!WHOLE_SD_DISK_RE.matches(cleanDev)) return emptyList()
        val exactVoldTokens = targetDevNumbers
            .map { it.trim().replace(':', ',') }
            .filter { Regex("^\\d+,\\d+$").matches(it) }
            .map { "/dev/block/vold/public:$it" }
            .toSet()

        val p1 = "/dev/block/$cleanDev"
        val p2 = "/dev/$cleanDev"
        val result = linkedSetOf<String>()
        for (line in procMountsLines) {
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size < 2) continue
            val src = parts[0]
            val rawMp = parts[1]
            val matches =
                src == p1 || src == p2 ||
                    (src.startsWith(p1) && src.length > p1.length && src[p1.length].isDigit()) ||
                    (src.startsWith(p2) && src.length > p2.length && src[p2.length].isDigit()) ||
                    src in exactVoldTokens
            if (matches && rawMp.isNotBlank()) {
                val decodedMp = rawMp
                    .replace("\\040", " ")
                    .replace("\\011", "\t")
                    .replace("\\134", "\\")
                result.add(decodedMp)
            }
        }
        return result.toList()
    }

    suspend fun scanUsbOtgDevices(): List<OtgUsbDevice> = withContext(Dispatchers.IO) {
        if (!Shell.getShell().isRoot) return@withContext emptyList()
        val procMounts = Shell.cmd("cat /proc/mounts 2>/dev/null").exec().out
        val rawOut = Shell.cmd(
            """
            for d in /sys/block/sd*; do
                [ -d "${'$'}d" ] || continue
                name=${'$'}{d##*/}
                real=${'$'}(readlink -f "${'$'}d" 2>/dev/null || echo "")
                sectors=${'$'}(cat "${'$'}d/size" 2>/dev/null || echo 0)
                ro=${'$'}(cat "${'$'}d/ro" 2>/dev/null || echo 1)
                lbs=${'$'}(cat "${'$'}d/queue/logical_block_size" 2>/dev/null || echo 0)
                devnum=${'$'}(cat "${'$'}d/dev" 2>/dev/null | tr -d '\n\r|' || echo "")
                vendor=${'$'}(cat "${'$'}d/device/vendor" 2>/dev/null | tr '\n\r|' '   ' || echo "")
                model=${'$'}(cat "${'$'}d/device/model" 2>/dev/null | tr '\n\r|' '   ' || echo "")
                printf '%s|%s|%s|%s|%s|%s|%s|%s\n' "${'$'}name" "${'$'}real" "${'$'}sectors" "${'$'}ro" "${'$'}lbs" "${'$'}devnum" "${'$'}vendor" "${'$'}model"
            done
            """.trimIndent()
        ).exec().out

        val devices = mutableListOf<OtgUsbDevice>()
        for (line in rawOut) {
            val p = line.split("|", limit = 8)
            if (p.size < 8) continue
            val name = p[0].trim()
            val real = p[1].trim()
            val sectors = p[2].trim().toLongOrNull() ?: 0L
            val ro = p[3].trim() != "0"
            val lbs = p[4].trim().toIntOrNull() ?: 0
            val devNum = p[5].trim()
            val vendor = p[6].trim()
            val model = p[7].trim()
            // Linux kernel ABI (/sys/block/<dev>/size) is ALWAYS reported in 512-byte units regardless of logical_block_size
            val sizeBytes = sectors * 512L

            val (safe, _) = evaluateBlockDeviceSafety(name, real, ro, sizeBytes, procMounts, logicalBlockSize = lbs)
            if (!safe) continue

            val devPath = if (Shell.cmd("[ -b ${shellQuote("/dev/block/$name")} ]").exec().isSuccess) {
                "/dev/block/$name"
            } else if (Shell.cmd("[ -b ${shellQuote("/dev/$name")} ]").exec().isSuccess) {
                "/dev/$name"
            } else {
                continue
            }

            val mntPoints = procMounts.mapNotNull { mLine ->
                val mp = mLine.trim().split(Regex("\\s+"))
                if (mp.size >= 2 && (mp[0].startsWith("/dev/block/$name") || mp[0].startsWith("/dev/$name"))) {
                    mp[1]
                } else null
            }.distinct()

            devices.add(
                OtgUsbDevice(
                    devName = name,
                    devPath = devPath,
                    vendor = vendor,
                    model = model,
                    sizeBytes = sizeBytes,
                    sysfsRealPath = real,
                    readOnly = ro,
                    mountedPoints = mntPoints,
                    logicalBlockSize = lbs,
                    devMajorMinor = devNum
                )
            )
        }
        devices
    }

    internal fun computeTailWipeSectorRange(totalDiskBytes: Long): Pair<Long, Long>? {
        val totalSectors = totalDiskBytes / 512L
        if (totalSectors <= 8192L) return null
        val wipeCount = 4096L // Exact 2 MiB right up to physical last sector (totalSectors - 1)
        return (totalSectors - wipeCount) to wipeCount
    }

    private fun queryTargetDevNumbers(devName: String): Set<String> {
        val qSys = shellQuote("/sys/block/$devName")
        val out = Shell.cmd(
            """
            cat $qSys/dev 2>/dev/null || true
            for p in $qSys/${devName}[0-9]*/dev; do
                [ -f "${'$'}p" ] && cat "${'$'}p" 2>/dev/null || true
            done
            """.trimIndent()
        ).exec().out
        return out.map { it.trim() }.filter { Regex("^\\d+:\\d+$").matches(it) }.toSet()
    }

    internal fun unmountOtgPartitionsClean(devName: String): Pair<Boolean, String> {
        val devNums = queryTargetDevNumbers(devName)
        val smOut = Shell.cmd("sm list-volumes public 2>/dev/null || true").exec().out
        val smVols = parseSmPublicVolumeIds(smOut, devNums)
        if (smVols.isNotEmpty()) {
            for (volId in smVols) {
                Shell.cmd("sm unmount ${shellQuote(volId)} 2>/dev/null || true").exec()
            }
            Shell.cmd("sleep 0.3").exec()
        }

        val initialMounts = extractTargetMountPoints(
            devName,
            devNums,
            Shell.cmd("cat /proc/mounts 2>/dev/null").exec().out
        )
        if (initialMounts.isNotEmpty()) {
            Shell.cmd("sync").exec()
            for (mp in initialMounts.sortedByDescending { it.length }) {
                val qMp = shellQuote(mp)
                Shell.cmd("umount $qMp 2>/dev/null || true").exec()
            }
            Shell.cmd("sync").exec()
        }

        val remaining = extractTargetMountPoints(
            devName,
            devNums,
            Shell.cmd("cat /proc/mounts 2>/dev/null").exec().out
        )
        return if (remaining.isEmpty()) {
            true to "OK"
        } else {
            false to "USB drive partition is still busy/mounted (${remaining.first()}). Close any file manager using it and retry."
        }
    }

    internal fun isOtgDeviceStillConnected(devName: String): Boolean {
        if (!WHOLE_SD_DISK_RE.matches(devName.trim())) return false
        val qSys = shellQuote("/sys/block/$devName")
        val qBlk1 = shellQuote("/dev/block/$devName")
        val qBlk2 = shellQuote("/dev/$devName")
        return Shell.cmd("[ -d $qSys ] && ( [ -b $qBlk1 ] || [ -b $qBlk2 ] )").exec().isSuccess
    }

    /**
     * Full pre-flight preparation for direct writing on a physical OTG drive:
     * 1. ConfigFS mutual-exclusion guard.
     * 2. Re-scan & verify exact sysfs + 512 B sector safety.
     * 3. Multi-namespace `sm unmount` + exact `vold` unmount gate.
     * 4. Zero first 4 MiB + last 2 MiB to destroy stale MBR, primary/backup GPT, and filesystem signatures.
     */
    /**
     * Read-only pre-flight hardware verification (writes 0 bytes to disk).
     * Must be called BEFORE checking capacity, layouts, tools, and assets so a failed check NEVER wipes the USB drive.
     */
    /**
     * Layer 10 physical identity lock: verifies the re-scanned OTG drive matches exact device name,
     * canonical sysfs USB bus path, kernel major:minor (when present), 512-byte sector size, exact
     * byte capacity, vendor, and model so hot-swapping another USB drive into the same port fails closed.
     */
    internal fun matchesVerifiedOtgTarget(
        requested: OtgUsbDevice,
        fresh: OtgUsbDevice,
        allowReadOnly: Boolean = false
    ): Boolean {
        val majorMinorOk = requested.devMajorMinor.isNotBlank() &&
            fresh.devMajorMinor.isNotBlank() &&
            fresh.devMajorMinor == requested.devMajorMinor
        return fresh.devName == requested.devName &&
            fresh.sysfsRealPath == requested.sysfsRealPath &&
            fresh.logicalBlockSize == 512 &&
            (allowReadOnly || !fresh.readOnly) &&
            fresh.sizeBytes == requested.sizeBytes &&
            fresh.vendor == requested.vendor &&
            fresh.model == requested.model &&
            majorMinorOk
    }

    internal suspend fun verifyPhysicalOtgDisk(
        requestedTarget: OtgUsbDevice,
        allowReadOnly: Boolean = false
    ): Pair<OtgUsbDevice?, String?> = withContext(Dispatchers.IO) {
        if (UsbGadgetEngine.getStatus().isAnyMounted) {
            return@withContext null to "Unmount your virtual PC drive before accessing a physical USB-C OTG pen drive."
        }
        val freshList = scanUsbOtgDevices()
        val verified = freshList.firstOrNull { matchesVerifiedOtgTarget(requestedTarget, it, allowReadOnly = allowReadOnly) }
            ?: return@withContext null to "Target USB drive (${requestedTarget.devPath}) disconnected, changed identity, or failed safety verification. Re-scan and retry."
        verified to null
    }

    /**
     * Destructive disk preparation called ONLY AFTER all capacity, layout, tool, and asset checks pass:
     * 1. Multi-namespace `sm unmount` + exact `(major:minor)` `vold` unmount gate.
     * 2. Zero first 4 MiB + exact final 4096 sectors (`totalSectors - 4096 .. totalSectors - 1`)
     *    so stale Backup GPT headers are destroyed even on non-MiB-aligned consumer pen drives.
     */
    internal suspend fun unmountAndWipeOtgDisk(
        verified: OtgUsbDevice,
        entries: MutableList<LogEntry>,
        ts: String
    ): String? = withContext(Dispatchers.IO) {
        val (unmountedOk, umntErr) = unmountOtgPartitionsClean(verified.devName)
        if (!unmountedOk) {
            return@withContext umntErr
        }
        val qDev = shellQuote(verified.devPath)
        val wipeHead = Shell.cmd("dd if=/dev/zero of=$qDev bs=1048576 count=4 2>&1").exec()
        if (!wipeHead.isSuccess) {
            val err = (wipeHead.out + wipeHead.err).takeLast(2).joinToString(" ").take(120)
            return@withContext "Could not erase USB drive header: ${err.ifBlank { "I/O error" }}"
        }
        computeTailWipeSectorRange(verified.sizeBytes)?.let { (tailSeekSec, tailCountSec) ->
            Shell.cmd("dd if=/dev/zero of=$qDev bs=512 seek=$tailSeekSec count=$tailCountSec 2>/dev/null || true").exec()
        }
        Shell.cmd("sync").exec()
        entries.add(LogEntry(ts, "otg-prep", "Unmounted & wiped header/tail on ${verified.devPath} (${verified.displayTitle}, ${UsbGadgetEngine.formatBytes(verified.sizeBytes)}, 512B sectors)"))
        null
    }

    private fun unmountSinglePartitionNode(devName: String, partIndex: Int) {
        val partName = "$devName$partIndex"
        val qSysPart = shellQuote("/sys/block/$devName/$partName/dev")
        val partDevNum = Shell.cmd("cat $qSysPart 2>/dev/null || true").exec().out.firstOrNull().orEmpty().trim()
        val devNums = if (Regex("^\\d+:\\d+$").matches(partDevNum)) setOf(partDevNum) else emptySet()
        if (devNums.isNotEmpty()) {
            val smOut = Shell.cmd("sm list-volumes public 2>/dev/null || true").exec().out
            for (volId in parseSmPublicVolumeIds(smOut, devNums)) {
                Shell.cmd("sm unmount ${shellQuote(volId)} 2>/dev/null || true").exec()
            }
            Shell.cmd("sleep 0.2").exec()
        }
        val exactVold = devNums.map { "/dev/block/vold/public:${it.replace(':', ',')}" }.toSet()
        val p1 = "/dev/block/$partName"
        val p2 = "/dev/$partName"
        val mps = Shell.cmd("cat /proc/mounts 2>/dev/null").exec().out.mapNotNull { line ->
            val cols = line.trim().split(Regex("\\s+"))
            if (cols.size >= 2 && (cols[0] == p1 || cols[0] == p2 || cols[0] in exactVold)) {
                cols[1].replace("\\040", " ").replace("\\011", "\t").replace("\\134", "\\")
            } else null
        }.distinct().sortedByDescending { it.length }
        for (mp in mps) {
            val qMp = shellQuote(mp)
            Shell.cmd("umount $qMp 2>/dev/null || umount -l $qMp 2>/dev/null || true").exec()
        }
    }

    /**
     * Attaches a partition slice on a physical OTG block device for formatting/mounting.
     * Prefers silent `losetup -o/-S` over `/dev/block/sdX` (zero kernel uevent -> Android `vold` cannot hijack mid-build).
     * Automatically falls back to `blockdev --rereadpt` + `/dev/block/sdX<partIndex>` if the kernel refuses loop-on-block.
     * Returns `(blockNodeToUse, isLoopDevice)`.
     */
    internal fun attachOtgPartitionSlice(
        dev: OtgUsbDevice,
        partIndex: Int,
        offsetBytes: Long,
        sizeBytes: Long
    ): Pair<String, Boolean> {
        val qDev = shellQuote(dev.devPath)
        val loopCmd = """
            L=${'$'}(losetup -f -s -o $offsetBytes -S $sizeBytes $qDev 2>/dev/null)
            if [ -z "${'$'}L" ]; then
                L=${'$'}(losetup -f --show -o $offsetBytes --sizelimit $sizeBytes $qDev 2>/dev/null)
            fi
            if [ -z "${'$'}L" ]; then
                CAND=${'$'}(losetup -f 2>/dev/null)
                if [ -n "${'$'}CAND" ]; then
                    if losetup -o $offsetBytes -S $sizeBytes "${'$'}CAND" $qDev 2>/dev/null || \
                       losetup -o $offsetBytes --sizelimit $sizeBytes "${'$'}CAND" $qDev 2>/dev/null; then
                        L="${'$'}CAND"
                    fi
                fi
            fi
            echo "${'$'}L"
        """.trimIndent()
        val loopNode = Shell.cmd(loopCmd).exec().out.lastOrNull().orEmpty().trim()
        if (loopNode.startsWith("/dev/")) {
            return loopNode to true
        }

        Shell.cmd("sync && blockdev --rereadpt $qDev 2>/dev/null || true").exec()
        val p1 = "/dev/block/${dev.devName}$partIndex"
        val p2 = "/dev/${dev.devName}$partIndex"
        var foundNode = ""
        for (attempt in 0 until 12) {
            if (Shell.cmd("[ -b ${shellQuote(p1)} ]").exec().isSuccess) {
                foundNode = p1
                break
            }
            if (Shell.cmd("[ -b ${shellQuote(p2)} ]").exec().isSuccess) {
                foundNode = p2
                break
            }
            Shell.cmd("sleep 0.2").exec()
        }
        if (foundNode.isNotBlank()) {
            // Unmount ONLY the specific partition being attached so sibling partitions stay intact
            unmountSinglePartitionNode(dev.devName, partIndex)
            return foundNode to false
        }
        return "" to false
    }

    internal fun finalizeOtgDiskClean(dev: OtgUsbDevice) {
        val qDev = shellQuote(dev.devPath)
        Shell.cmd("sync && blockdev --flushbufs $qDev 2>/dev/null || true").exec()
        Shell.cmd("blockdev --rereadpt $qDev 2>/dev/null || true").exec()
        Shell.cmd("sync").exec()
    }

    internal fun buildSha256RangeCommand(fileOrDevPath: String, totalBytesToRead: Long): String {
        val qPath = shellQuote(fileOrDevPath)
        val safeBytes = totalBytesToRead.coerceAtLeast(0L)
        val mb = safeBytes / 1_048_576L
        val remAfterMb = safeBytes % 1_048_576L
        val sec = remAfterMb / 512L
        val tail = remAfterMb % 512L
        val parts = mutableListOf<String>()
        if (mb > 0L) {
            parts.add("dd if=$qPath bs=1048576 count=$mb 2>/dev/null")
        }
        if (sec > 0L) {
            parts.add("dd if=$qPath bs=512 skip=${mb * 2048L} count=$sec 2>/dev/null")
        }
        if (tail > 0L) {
            parts.add("dd if=$qPath bs=1 skip=${mb * 1_048_576L + sec * 512L} count=$tail 2>/dev/null")
        }
        return when (parts.size) {
            0 -> "printf '' | sha256sum 2>/dev/null"
            1 -> "${parts[0]} | sha256sum 2>/dev/null"
            else -> "( ${parts.joinToString("; ")} ) | sha256sum 2>/dev/null"
        }
    }

    private fun sha256RangeToyboxSafe(fileOrDevPath: String, totalBytesToRead: Long): String {
        val cmd = buildSha256RangeCommand(fileOrDevPath, totalBytesToRead)
        return Shell.cmd(cmd).exec().out.firstOrNull().orEmpty().trim().substringBefore(' ')
    }

    suspend fun flashImageToOtg(
        context: Context,
        config: OtgFlashConfig,
        onProgress: (WindowsBuildProgress) -> Unit
    ): ActionResult = withContext(Dispatchers.IO) {
        BuildThermalHelper.resetCancelFlag()
        val ts = nowTs()
        val entries = mutableListOf<LogEntry>()
        val target = config.targetDevice
        val srcPath = UsbGadgetEngine.resolveDirectPath(config.sourceFile.path)
        val srcName = srcPath.substringAfterLast('/')
        val compFmt = CompressedImageEngine.detectFormat(srcName)

        if (UsbGadgetEngine.getStatus().isAnyMounted) {
            return@withContext ActionResult(
                false,
                "Unmount your virtual PC drive before flashing a physical USB-C OTG pen drive.",
                entries = entries
            )
        }

        val freshList = scanUsbOtgDevices()
        val verifiedTarget = freshList.firstOrNull {
            matchesVerifiedOtgTarget(target, it, allowReadOnly = false)
        } ?: return@withContext ActionResult(
            false,
            "Target USB drive (${target.devPath}) disconnected, changed identity, or failed safety verification. Re-scan and retry.",
            entries = entries
        )

        val qSrc = shellQuote(srcPath)
        val qDev = shellQuote(verifiedTarget.devPath)
        val rawSrcBytes = Shell.cmd("stat -c '%s' $qSrc 2>/dev/null").exec().out
            .firstOrNull()?.trim()?.toLongOrNull() ?: config.sourceFile.sizeBytes
        if (rawSrcBytes <= 0L) {
            return@withContext ActionResult(false, "Source image not found or empty: $srcName", entries = entries)
        }

        val expectedWriteBytes: Long
        var streamCmd = ""
        if (compFmt != null) {
            val probe = CompressedImageEngine.probeCompressedImage(context, srcPath)
            expectedWriteBytes = if (probe?.sizeReliable == true) probe.uncompressedBytes else -1L
            if (expectedWriteBytes > 0L) {
                validateSourceFitsDevice(expectedWriteBytes, verifiedTarget.sizeBytes)?.let { err ->
                    return@withContext ActionResult(false, err, entries = entries)
                }
            }
            val toolBin = when (compFmt) {
                CompressedFormat.ZST -> CompressedImageEngine.findZstdBinary(context)
                    ?: return@withContext ActionResult(false, "Bundled zstd binary unavailable on this build.", entries = entries)
                CompressedFormat.XZ, CompressedFormat.GZ -> CompressedImageEngine.find7zBinary(context)
                    ?: return@withContext ActionResult(false, "Bundled 7-Zip extractor unavailable on this build.", entries = entries)
            }
            val qTool = shellQuote(toolBin)
            streamCmd = when (compFmt) {
                CompressedFormat.ZST -> "$qTool -d -c $qSrc"
                CompressedFormat.XZ, CompressedFormat.GZ -> "$qTool x -y -so $qSrc"
            }
        } else {
            expectedWriteBytes = rawSrcBytes
            validateSourceFitsDevice(expectedWriteBytes, verifiedTarget.sizeBytes)?.let { err ->
                return@withContext ActionResult(false, err, entries = entries)
            }
        }

        var cleanupRcFile = ""
        var cleanupHeadTmpFile = ""
        return@withContext runCatching {
            onProgress(WindowsBuildProgress("Unmounting USB partitions...", verifiedTarget.displayTitle, 0.04f, true))
            val (unmountedOk, umntErr) = unmountOtgPartitionsClean(verifiedTarget.devName)
            if (!unmountedOk) {
                return@withContext ActionResult(false, umntErr, entries = entries)
            }

            entries.add(LogEntry(ts, "otg-flash", "Flashing $srcName -> ${verifiedTarget.devPath} (${verifiedTarget.displayTitle}, ${UsbGadgetEngine.formatBytes(verifiedTarget.sizeBytes)})"))

            val statPath = "/sys/block/${verifiedTarget.devName}/stat"
            val qStat = shellQuote(statPath)
            val startSectors = parseSectorsWrittenFromStat(
                Shell.cmd("cat $qStat 2>/dev/null").exec().out.firstOrNull().orEmpty()
            )
            val prof = BuildThermalHelper.currentDefaultThermalProfile()
            val privateTmp = BuildThermalHelper.ensurePrivateRootTmpDir(context)
            val stamp = System.nanoTime()
            val rcFile = "$privateTmp/pb_otg_pipe_rc_$stamp"
            cleanupRcFile = rcFile
            val qRc = shellQuote(rcFile)
            val headTmpFile = "$privateTmp/pb_otg_head_chk_$stamp.bin"
            cleanupHeadTmpFile = headTmpFile
            val qHeadTmp = shellQuote(headTmpFile)

            val flashScript = if (compFmt == null) {
                """
                set -e
                ${BuildThermalHelper.thermalExecPrefix(prof)}
                ${'$'}THERM_PFX dd if=$qSrc of=$qDev bs=4M 2>&1
                sync
                """.trimIndent()
            } else {
                """
                set -e
                ${BuildThermalHelper.thermalExecPrefix(prof)}
                rm -f $qRc
                ( $streamCmd; echo ${'$'}? > $qRc ) | ${'$'}THERM_PFX dd of=$qDev ibs=64k obs=4M 2>&1
                PIPE_RC=${'$'}(cat $qRc 2>/dev/null || echo 1)
                rm -f $qRc
                [ "${'$'}PIPE_RC" = "0" ]
                sync
                """.trimIndent()
            }

            var disconnectedMidFlash = false
            val pollJob = launch(Dispatchers.IO) {
                while (isActive) {
                    delay(500L)
                    if (!isOtgDeviceStillConnected(verifiedTarget.devName)) {
                        disconnectedMidFlash = true
                        BuildThermalHelper.cancelActiveBuildProcess()
                        break
                    }
                    val curSectors = parseSectorsWrittenFromStat(
                        Shell.cmd("cat $qStat 2>/dev/null").exec().out.firstOrNull().orEmpty()
                    )
                    val writtenBytes = ((curSectors - startSectors).coerceAtLeast(0L)) * 512L
                    if (expectedWriteBytes > 0L) {
                        val frac = (writtenBytes.toFloat() / expectedWriteBytes.toFloat()).coerceIn(0f, 0.96f)
                        val scaled = 0.06f + frac * (if (config.verifyAfterFlash) 0.78f else 0.90f)
                        onProgress(
                            WindowsBuildProgress(
                                stage = "Flashing USB-C Pen Drive...",
                                detail = "${UsbGadgetEngine.formatBytes(writtenBytes)} / ${UsbGadgetEngine.formatBytes(expectedWriteBytes)}",
                                progress = scaled,
                                isIndeterminate = false
                            )
                        )
                    } else {
                        onProgress(
                            WindowsBuildProgress(
                                stage = "Streaming to USB-C Pen Drive...",
                                detail = "Written ${UsbGadgetEngine.formatBytes(writtenBytes)} to ${verifiedTarget.devName}",
                                progress = 0.5f,
                                isIndeterminate = true
                            )
                        )
                    }
                }
            }

            val flashRes = try {
                BuildThermalHelper.runIsolatedRootScript(context, "pb_otg_flash", flashScript, trackPid = true)
            } finally {
                pollJob.cancel()
            }

            if (disconnectedMidFlash) {
                Shell.cmd("rm -f $qRc $qHeadTmp 2>/dev/null || true").exec()
                return@withContext ActionResult(false, "USB-C pen drive was unplugged during flashing.", entries = entries)
            }
            if (!isActive || BuildThermalHelper.isBuildCancelled()) {
                Shell.cmd("rm -f $qRc $qHeadTmp 2>/dev/null || true; sync; blockdev --flushbufs $qDev 2>/dev/null || true").exec()
                return@withContext ActionResult(false, "USB-C OTG flash cancelled.", entries = entries)
            }
            if (!flashRes.isSuccess) {
                Shell.cmd("rm -f $qRc $qHeadTmp 2>/dev/null || true").exec()
                val errHint = (flashRes.out + flashRes.err).takeLast(2).joinToString(" ").take(150).trim()
                entries.add(LogEntry(ts, "otg-flash", "Flash failed: $errHint", true))
                return@withContext ActionResult(false, "USB-C OTG flash failed: ${errHint.ifBlank { "I/O error writing to pen drive" }}", entries = entries)
            }

            onProgress(WindowsBuildProgress("Flushing USB write cache — do NOT unplug...", verifiedTarget.displayTitle, 0.85f, true))
            val syncRes = Shell.cmd("sync").exec()
            if (!syncRes.isSuccess) {
                entries.add(LogEntry(ts, "otg-flash", "Kernel sync returned non-zero status after write.", true))
                return@withContext ActionResult(
                    false,
                    "Flash wrote data, but final kernel sync failed. Do not unplug abruptly; retry or safely eject.",
                    entries = entries
                )
            }
            val flushRes = Shell.cmd("if command -v blockdev >/dev/null 2>&1; then blockdev --flushbufs $qDev 2>&1; else true; fi").exec()
            if (!flushRes.isSuccess) {
                val hint = (flushRes.out + flushRes.err).takeLast(1).joinToString(" ").take(90)
                entries.add(LogEntry(ts, "otg-flash", "blockdev --flushbufs unsupported/busy ($hint); sync succeeded — proceeding to read-back verification."))
                Shell.cmd("sync").exec()
            }

            var verifySummary = "Verification skipped"
            if (config.verifyAfterFlash) {
                if (!isActive || BuildThermalHelper.isBuildCancelled()) {
                    return@withContext ActionResult(false, "USB-C OTG flash cancelled before verification.", entries = entries)
                }
                if (compFmt == null) {
                    if (config.fullSha256Verify) {
                        onProgress(WindowsBuildProgress("Verifying full SHA-256...", verifiedTarget.devName, 0.88f, true))
                        val srcHash = Shell.cmd("sha256sum $qSrc 2>/dev/null").exec().out.firstOrNull().orEmpty().trim().substringBefore(' ')
                        val dstHash = sha256RangeToyboxSafe(verifiedTarget.devPath, expectedWriteBytes)
                        if (srcHash.length != 64 || srcHash != dstHash) {
                            entries.add(LogEntry(ts, "otg-flash", "Full SHA-256 mismatch! src=$srcHash dst=$dstHash", true))
                            return@withContext ActionResult(false, "Verification FAILED: USB pen drive data does not match source image (possible bad/fake flash).", entries = entries)
                        }
                        verifySummary = "Full SHA-256 verified"
                    } else {
                        onProgress(WindowsBuildProgress("Verifying head & tail blocks...", verifiedTarget.devName, 0.88f, true))
                        val checkBytes = expectedWriteBytes.coerceAtMost(VERIFY_CHUNK_BYTES)
                        val srcHead = sha256RangeToyboxSafe(srcPath, checkBytes)
                        val dstHead = sha256RangeToyboxSafe(verifiedTarget.devPath, checkBytes)
                        if (srcHead.length != 64 || srcHead != dstHead) {
                            entries.add(LogEntry(ts, "otg-flash", "Head block mismatch! src=$srcHead dst=$dstHead", true))
                            return@withContext ActionResult(false, "Verification FAILED on head blocks (possible faulty USB pen drive).", entries = entries)
                        }
                        if (!isActive || BuildThermalHelper.isBuildCancelled()) {
                            return@withContext ActionResult(false, "USB-C OTG flash cancelled during verification.", entries = entries)
                        }
                        val totalFullMb = expectedWriteBytes / (1024L * 1024L)
                        val tailSkipMb = (totalFullMb - VERIFY_CHUNK_MB).coerceAtLeast(0L)
                        if (totalFullMb > VERIFY_CHUNK_MB && tailSkipMb >= 1L) {
                            val tailCountMb = (totalFullMb - tailSkipMb).coerceIn(1L, VERIFY_CHUNK_MB)
                            val srcTail = Shell.cmd("dd if=$qSrc bs=1048576 skip=$tailSkipMb count=$tailCountMb 2>/dev/null | sha256sum 2>/dev/null").exec().out.firstOrNull().orEmpty().trim().substringBefore(' ')
                            val dstTail = Shell.cmd("dd if=$qDev bs=1048576 skip=$tailSkipMb count=$tailCountMb 2>/dev/null | sha256sum 2>/dev/null").exec().out.firstOrNull().orEmpty().trim().substringBefore(' ')
                            if (srcTail.length != 64 || srcTail != dstTail) {
                                entries.add(LogEntry(ts, "otg-flash", "Tail block mismatch! src=$srcTail dst=$dstTail", true))
                                return@withContext ActionResult(false, "Verification FAILED on tail blocks (possible fake-capacity USB drive).", entries = entries)
                            }
                        }
                        verifySummary = "Head & Tail blocks verified"
                    }
                } else {
                    onProgress(WindowsBuildProgress("Verifying written head blocks...", verifiedTarget.devName, 0.88f, true))
                    val checkBytes = if (expectedWriteBytes > 0L) expectedWriteBytes.coerceAtMost(VERIFY_CHUNK_BYTES) else VERIFY_CHUNK_BYTES
                    val capRes = try {
                        Shell.cmd(
                            """
                            rm -f $qHeadTmp
                            if head -c 1 </dev/zero >/dev/null 2>&1; then
                                $streamCmd 2>/dev/null | head -c $checkBytes > $qHeadTmp 2>/dev/null || true
                            else
                                $streamCmd 2>/dev/null | dd bs=65536 count=${(checkBytes / 65536L).coerceAtLeast(1L)} > $qHeadTmp 2>/dev/null || true
                            fi
                            """.trimIndent()
                        ).exec()
                        val capBytes = Shell.cmd("stat -c '%s' $qHeadTmp 2>/dev/null").exec().out
                            .firstOrNull()?.trim()?.toLongOrNull() ?: 0L
                        if (capBytes <= 0L) {
                            Triple(0L, "", "")
                        } else {
                            val srcHead = Shell.cmd("sha256sum $qHeadTmp 2>/dev/null").exec().out
                                .firstOrNull().orEmpty().trim().substringBefore(' ')
                            val dstHead = sha256RangeToyboxSafe(verifiedTarget.devPath, capBytes)
                            Triple(capBytes, srcHead, dstHead)
                        }
                    } finally {
                        Shell.cmd("rm -f $qHeadTmp 2>/dev/null || true").exec()
                    }
                    val (verifiedBytes, srcHead, dstHead) = capRes
                    if (verifiedBytes <= 0L || srcHead.length != 64 || srcHead != dstHead) {
                        entries.add(LogEntry(ts, "otg-flash", "Streamed head block mismatch ($verifiedBytes B)! src=$srcHead dst=$dstHead", true))
                        return@withContext ActionResult(false, "Verification FAILED on written head blocks.", entries = entries)
                    }
                    verifySummary = "Head ${UsbGadgetEngine.formatBytes(verifiedBytes)} verified"
                }
            }

            finalizeOtgDiskClean(verifiedTarget)
            entries.add(LogEntry(ts, "otg-flash", "Flashed $srcName to ${verifiedTarget.displayTitle} cleanly ($verifySummary)"))
            onProgress(WindowsBuildProgress("USB Ready!", verifySummary, 1f, false))
            ActionResult(
                success = true,
                userMessage = "Flashed $srcName to ${verifiedTarget.displayTitle} ($verifySummary). Safe to unplug USB-C OTG drive.",
                entries = entries
            )
        }.getOrElse { e ->
            val staleTargets = listOf(cleanupRcFile, cleanupHeadTmpFile)
                .filter { it.isNotBlank() }
                .joinToString(" ") { shellQuote(it) }
            if (staleTargets.isNotBlank()) {
                Shell.cmd("rm -f $staleTargets 2>/dev/null || true").exec()
            }
            entries.add(LogEntry(ts, "otg-flash", "Error: ${e.message}", true))
            ActionResult(false, "USB-C OTG flash failed: ${e.message ?: "Unexpected error"}", entries = entries)
        }
    }

    suspend fun backupOtgDeviceToImage(
        context: Context,
        config: OtgBackupConfig,
        onProgress: (WindowsBuildProgress) -> Unit
    ): ActionResult = withContext(Dispatchers.IO) {
        BuildThermalHelper.resetCancelFlag()
        val ts = nowTs()
        val entries = mutableListOf<LogEntry>()
        val requested = config.sourceDevice

        val (verifiedSource, verifyErr) = verifyPhysicalOtgDisk(requested, allowReadOnly = true)
        if (verifiedSource == null) {
            return@withContext ActionResult(false, verifyErr ?: "USB drive failed safety verification.", entries = entries)
        }
        val zstdBin = if (config.compressZst) {
            CompressedImageEngine.findZstdBinary(context)
                ?: return@withContext ActionResult(false, "Bundled zstd binary (libzstd.so) is missing on this build.", entries = entries)
        } else null

        val safeDir = UsbGadgetEngine.resolveDirectPath(config.outputDir).trimEnd('/')
        val ext = if (config.compressZst) ".img.zst" else ".img"
        val defaultName = deriveBackupFileName(verifiedSource, config.compressZst)
        val safeName = UsbGadgetEngine.sanitizeOutputFileName(
            config.outputName.ifBlank { defaultName },
            ext,
            defaultName.removeSuffix(ext)
        )
        val outPath = "$safeDir/$safeName"
        val tmpPath = "$outPath.pb_otg_backup_tmp"
        if (UsbGadgetEngine.getStatus().mountedLunFor(outPath) != null) {
            return@withContext ActionResult(false, "$safeName is currently mounted to your PC.", entries = entries)
        }

        val srcBytes = verifiedSource.sizeBytes
        val freePhone = UsbGadgetEngine.getFreeSpaceBytes(safeDir)
        val minNeeded = if (config.compressZst) {
            (srcBytes / 3L).coerceAtLeast(512L * 1024L * 1024L) + (256L * 1024L * 1024L)
        } else {
            srcBytes + (256L * 1024L * 1024L)
        }
        if (freePhone in 1L until minNeeded) {
            return@withContext ActionResult(
                false,
                "Not enough free phone storage. Need at least ${UsbGadgetEngine.formatBytes(minNeeded)}, only ${UsbGadgetEngine.formatBytes(freePhone)} free.",
                entries = entries
            )
        }

        val qDev = shellQuote(verifiedSource.devPath)
        val qTmp = shellQuote(tmpPath)
        val qOut = shellQuote(outPath)
        val qDir = shellQuote(safeDir)
        val privateTmp = BuildThermalHelper.ensurePrivateRootTmpDir(context)
        val qRc = shellQuote("$privateTmp/pb_otg_backup_rc_${System.nanoTime()}")

        return@withContext runCatching {
            onProgress(WindowsBuildProgress("Cloning USB drive (read-only)...", verifiedSource.displayTitle, 0.04f, false))
            entries.add(LogEntry(ts, "otg-backup", "Read-only clone: ${verifiedSource.devPath} (${UsbGadgetEngine.formatBytes(srcBytes)}) -> $safeName"))
            Shell.cmd("mkdir -p $qDir && rm -f $qTmp $qRc 2>/dev/null || true").exec()

            val prof = BuildThermalHelper.currentDefaultThermalProfile()
            val backupScript = if (config.compressZst && zstdBin != null) {
                val qZstd = shellQuote(zstdBin)
                """
                ${BuildThermalHelper.thermalExecPrefix(prof)}
                ( dd if=$qDev bs=4194304 2>/dev/null; echo ${'$'}? > $qRc ) | ${'$'}THERM_PFX $qZstd -3 -T0 -f -o $qTmp
                ZRC=${'$'}?
                DRC=${'$'}(cat $qRc 2>/dev/null || echo 1)
                rm -f $qRc 2>/dev/null || true
                [ "${'$'}ZRC" = "0" ] && [ "${'$'}DRC" = "0" ]
                """.trimIndent()
            } else {
                """
                ${BuildThermalHelper.thermalExecPrefix(prof)}
                ${'$'}THERM_PFX dd if=$qDev of=$qTmp bs=4194304 conv=sparse 2>&1 || ${'$'}THERM_PFX dd if=$qDev of=$qTmp bs=4194304 2>&1
                """.trimIndent()
            }

            var unplugged = false
            val pollJob = launch {
                while (isActive && !BuildThermalHelper.isBuildCancelled()) {
                    delay(1200L)
                    if (!isOtgDeviceStillConnected(verifiedSource.devName)) {
                        unplugged = true
                        BuildThermalHelper.cancelActiveBuildProcess()
                        break
                    }
                    val written = Shell.cmd("stat -c '%s' $qTmp 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
                    val frac = if (srcBytes > 0L) (written.toFloat() / srcBytes.toFloat()).coerceIn(0.05f, 0.90f) else 0.25f
                    onProgress(
                        WindowsBuildProgress(
                            stage = if (config.compressZst) "Cloning & Compressing (.zst)..." else "Cloning USB sectors...",
                            detail = "${UsbGadgetEngine.formatBytes(written)} written · ${verifiedSource.displayTitle}",
                            progress = frac,
                            isIndeterminate = config.compressZst
                        )
                    )
                }
            }

            val res = try {
                BuildThermalHelper.runIsolatedRootScript(context, "pb_otg_backup", backupScript, trackPid = true)
            } finally {
                pollJob.cancel()
            }

            if (unplugged) {
                Shell.cmd("rm -f $qTmp $qRc 2>/dev/null || true").exec()
                return@withContext ActionResult(false, "USB-C drive was unplugged during backup.", entries = entries)
            }
            if (!isActive || BuildThermalHelper.isBuildCancelled()) {
                Shell.cmd("rm -f $qTmp $qRc 2>/dev/null || true").exec()
                return@withContext ActionResult(false, "USB backup cancelled.", entries = entries)
            }
            if (!res.isSuccess) {
                Shell.cmd("rm -f $qTmp $qRc 2>/dev/null || true").exec()
                val errHint = (res.out + res.err).takeLast(2).joinToString(" ").take(140).trim()
                entries.add(LogEntry(ts, "otg-backup", "Backup failed: $errHint", true))
                return@withContext ActionResult(false, "USB backup failed: ${errHint.ifBlank { "I/O read error" }}", entries = entries)
            }

            val finalBytes = Shell.cmd("stat -c '%s' $qTmp 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
            if (finalBytes < 1024L) {
                Shell.cmd("rm -f $qTmp 2>/dev/null || true").exec()
                return@withContext ActionResult(false, "Backup produced an empty image file.", entries = entries)
            }
            val mvOk = Shell.cmd("mv -f $qTmp $qOut").exec().isSuccess
            if (!mvOk) {
                Shell.cmd("rm -f $qTmp 2>/dev/null || true").exec()
                return@withContext ActionResult(false, "Could not finalize backup file $safeName.", entries = entries)
            }

            UsbGadgetEngine.fixUserStoragePermissions(context, outPath, isDir = false)
            UsbGadgetEngine.syncMediaStoreFileSize(context, outPath, finalBytes)

            var hashNote = ""
            if (config.computeSha256) {
                onProgress(WindowsBuildProgress("Computing backup SHA-256...", safeName, 0.94f, true))
                val sha = UsbGadgetEngine.computeSha256(outPath)
                if (!sha.isNullOrBlank()) {
                    entries.add(LogEntry(ts, "otg-backup", "Backup SHA-256: $sha"))
                    hashNote = " · SHA-256 ${sha.take(12)}…"
                }
            }

            entries.add(LogEntry(ts, "otg-backup", "Saved $safeName (${UsbGadgetEngine.formatBytes(finalBytes)})"))
            onProgress(WindowsBuildProgress("Backup Ready!", safeName, 1f, false))
            ActionResult(
                success = true,
                userMessage = "Backed up ${verifiedSource.displayTitle} -> $safeName (${UsbGadgetEngine.formatBytes(finalBytes)}$hashNote).",
                createdPath = outPath,
                entries = entries
            )
        }.getOrElse { e ->
            Shell.cmd("rm -f $qTmp $qRc 2>/dev/null || true").exec()
            entries.add(LogEntry(ts, "otg-backup", "Error: ${e.message}", true))
            ActionResult(false, "USB backup failed: ${e.message ?: "Unexpected error"}", entries = entries)
        }
    }
}

