package com.pocketboot.app

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.Date
import java.util.Locale

enum class BlankDriveFilesystem(
    val label: String,
    val mbrTypeByte: Int,
    val summary: String
) {
    EXFAT("exFAT", 0x07, "Best for Windows, macOS & Linux · Supports files > 4 GB."),
    FAT32("FAT32", 0x0C, "Maximum compatibility (BIOS/older devices) · Max 4 GB per file."),
    NTFS("NTFS", 0x07, "Windows native filesystem · Quick-formatted, stays sparse."),
    RAW("Raw", 0x00, "Unformatted sparse drive — format on your PC when first plugged in.");

    fun supportsSizeMb(sizeMb: Int): Boolean = when (this) {
        FAT32 -> sizeMb in 64..32768
        else -> sizeMb >= 16
    }
}

enum class MountMode(
    val shortLabel: String,
    val friendlyTitle: String,
    val helperText: String,
    val ro: Int,
    val cdrom: Int
) {
    AUTO(
        shortLabel = "Auto",
        friendlyTitle = "Auto Mode",
        helperText = "Uses Virtual CD for .iso and Writable USB for .img.",
        ro = 1,
        cdrom = 0
    ),
    CDROM(
        shortLabel = "Virtual CD",
        friendlyTitle = "Virtual CD (CD-ROM)",
        helperText = "Presents the file as an optical CD/DVD drive. Prevents Windows format prompts on ISO files.",
        ro = 1,
        cdrom = 1
    ),
    USB_RO(
        shortLabel = "Read-Only USB",
        friendlyTitle = "Read-Only USB Drive",
        helperText = "Presents the file as a read-only USB stick. Great if your PC BIOS doesn't list Virtual CD.",
        ro = 1,
        cdrom = 0
    ),
    USB_RW(
        shortLabel = "Writable USB",
        friendlyTitle = "Writable USB Drive",
        helperText = "Lets your PC format and save files onto the drive. Best for blank .img drives.",
        ro = 0,
        cdrom = 0
    );

    fun resolveForFile(path: String, rememberedModes: Map<String, String>): MountMode {
        if (this != AUTO) return this
        val savedName = rememberedModes[path]
        if (savedName != null) {
            entries.firstOrNull { it.name == savedName && it != AUTO }?.let { return it }
        }
        return if (path.endsWith(".iso", ignoreCase = true)) CDROM else USB_RW
    }
}

data class ImageFile(
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val folderLabel: String,
    val isPinned: Boolean = false,
    val actualDiskBytes: Long = sizeBytes
) {
    val isSparseSaved: Boolean
        get() = name.endsWith(".img", ignoreCase = true) &&
            sizeBytes > 64L * 1024L * 1024L &&
            actualDiskBytes in 1L until ((sizeBytes * 85L) / 100L)
}

data class TempStorageStats(
    val workTempBytes: Long = 0L,
    val resumableBytes: Long = 0L,
    val rootTmpBytes: Long = 0L
) {
    val totalBytes: Long get() = workTempBytes + resumableBytes + rootTmpBytes
}

data class BrowserEntry(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val modifiedEpochSec: Long = 0L
)

data class WatchdogTickResult(
    val hasMountedLun: Boolean = false,
    val recoveredUdc: Boolean = false,
    val bouncedHotPlug: Boolean = false,
    val vbusOnline: Boolean = false,
    val udcName: String = "",
    val linkState: String = "",
    val primaryName: String = ""
)

data class UsbActivitySample(
    val linkState: String = "",
    val speed: String = "",
    val ioBytesTotal: Long = 0L,
    val kernelReadingActive: Boolean = false,
    val threadCpuTicks: Long = 0L,
    val usbIrqCount: Long = 0L
)

data class GadgetStatus(
    val hasRoot: Boolean = false,
    val rootManager: String = "None",
    val gadgetPath: String = "/config/usb_gadget/g1",
    val udcName: String = "",
    val usbLinkSpeed: String = "Unknown",
    val usbLinkState: String = "Unknown",
    val activeUsbConfig: String = "",
    val configFsReady: Boolean = false,
    val isUdcBound: Boolean = false,
    val multiLunSupported: Boolean = false,
    val mountedFile: String = "",
    val mountedSizeBytes: Long = 0L,
    val isReadOnly: Boolean = true,
    val isCdrom: Boolean = false,
    val secondaryMountedFile: String = "",
    val secondaryMountedSizeBytes: Long = 0L,
    val secondaryIsReadOnly: Boolean = true,
    val secondaryIsCdrom: Boolean = false,
    val adbBound: Boolean = false,
    val selinuxMode: String = "Unknown",
    val kernelVersion: String = ""
) {
    val isMounted: Boolean get() = mountedFile.isNotEmpty()
    val isSecondaryMounted: Boolean get() = secondaryMountedFile.isNotEmpty()
    val isAnyMounted: Boolean get() = isMounted || isSecondaryMounted

    fun mountedLunFor(path: String): Int? = when {
        mountedFile == path -> 0
        secondaryMountedFile == path -> 1
        else -> null
    }

    val activeModeLabel: String
        get() = when {
            !isMounted -> "Not Mounted"
            isCdrom -> "Virtual CD Drive"
            isReadOnly -> "Read-Only USB Drive"
            else -> "Writable USB Drive"
        }

    val activeSecondaryModeLabel: String
        get() = when {
            !isSecondaryMounted -> "Empty"
            secondaryIsCdrom -> "Virtual CD Drive"
            secondaryIsReadOnly -> "Read-Only USB Drive"
            else -> "Writable USB Drive"
        }

    val activeProtocolLabel: String
        get() {
            val base = when {
                !isAnyMounted -> "Standard Phone USB (${activeUsbConfig.ifBlank { "MTP / Charging" }})"
                isMounted && isSecondaryMounted -> "Dual-LUN MSC (LUN 0 + LUN 1)"
                isMounted && isCdrom -> "MSC Bulk-Only (CD-ROM)"
                isMounted && isReadOnly -> "MSC Bulk-Only (Read-Only Disk)"
                isMounted -> "MSC Bulk-Only (Writable Disk)"
                secondaryIsCdrom -> "MSC Bulk-Only LUN 1 (CD-ROM)"
                secondaryIsReadOnly -> "MSC Bulk-Only LUN 1 (Read-Only Disk)"
                else -> "MSC Bulk-Only LUN 1 (Writable Disk)"
            }
            return if (isAnyMounted && adbBound) "$base + ADB" else base
        }

    val friendlySpeedLabel: String
        get() = when (usbLinkSpeed.lowercase()) {
            "super-speed", "super-speed-plus" -> "USB 3.0 SuperSpeed (5+ Gbps)"
            "high-speed" -> "USB 2.0 High-Speed (480 Mbps)"
            "full-speed" -> "USB 1.1 Full-Speed (12 Mbps)"
            else -> if (usbLinkState.equals("configured", ignoreCase = true)) {
                "Connected ($usbLinkSpeed)"
            } else {
                "Cable Disconnected"
            }
        }
}

data class LogEntry(
    val timestamp: String,
    val tag: String,
    val message: String,
    val isError: Boolean = false
)

data class ActionResult(
    val success: Boolean,
    val userMessage: String,
    val createdPath: String? = null,
    val entries: List<LogEntry> = emptyList()
)

object UsbGadgetEngine {
    private val gadgetMutex = Mutex()
    private val ejectRequested = AtomicBoolean(false)
    fun requestAbortWatchdog() { ejectRequested.set(true) }
    fun clearAbortWatchdog() { ejectRequested.set(false) }

    private fun runIndependentRootScript(script: String, timeoutSec: Long = 20L): String {
        var proc: Process? = null
        return runCatching {
            val p = runCatching {
                ProcessBuilder("su", "-mm", "-c", "sh").redirectErrorStream(true).start()
            }.getOrElse {
                ProcessBuilder("su", "-c", "sh").redirectErrorStream(true).start()
            }
            proc = p
            val outLines = java.util.Collections.synchronizedList(mutableListOf<String>())
            val readerThread = Thread {
                runCatching {
                    p.inputStream.bufferedReader(Charsets.UTF_8).useLines { seq ->
                        seq.forEach { outLines.add(it) }
                    }
                }
            }.apply { isDaemon = true; start() }
            p.outputStream.bufferedWriter(Charsets.UTF_8).use { w ->
                w.write(script)
                w.write("\nexit\n")
                w.flush()
            }
            val finished = p.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!finished) {
                p.destroyForcibly()
                return@runCatching ""
            }
            readerThread.join(1000L)
            outLines.lastOrNull { it.startsWith("OK|") || it == "NONE" } ?: outLines.lastOrNull().orEmpty()
        }.getOrDefault("").also {
            proc?.let { p -> if (p.isAlive) p.destroyForcibly() }
        }
    }

    private const val STATE_FILE = "/data/adb/.pocketboot_tmp/.pocketboot_prev_usb"
    private const val LEGACY_STATE_FILE = "/data/local/tmp/.pocketboot_prev_usb"

    // Universal ConfigFS gadget & config auto-detection snippet for Samsung, Pixel, OnePlus, Xiaomi, MediaTek, etc.
    private const val DETECT_GADGET_SH = """
        GADGET=""
        if [ -d "/config/usb_gadget/g1/configs" ]; then
            GADGET="/config/usb_gadget/g1"
        else
            for g in /config/usb_gadget/*; do
                if [ -d "${'$'}g/configs" ] && [ -e "${'$'}g/UDC" ]; then
                    GADGET="${'$'}g"
                    break
                fi
            done
        fi
        CFG=""
        if [ -n "${'$'}GADGET" ]; then
            if [ -d "${'$'}GADGET/configs/b.1" ]; then
                CFG="${'$'}GADGET/configs/b.1"
            elif [ -d "${'$'}GADGET/configs/c.1" ]; then
                CFG="${'$'}GADGET/configs/c.1"
            else
                for c in "${'$'}GADGET"/configs/*; do
                    if [ -d "${'$'}c" ]; then
                        CFG="${'$'}c"
                        break
                    fi
                done
            fi
        fi
    """

    private fun nowTs(): String = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

    fun resolveDirectPath(rawPath: String): String {
        return rawPath.trim()
            .replaceFirst(Regex("^/sdcard(?=/|$)"), "/data/media/0")
            .replaceFirst(Regex("^/storage/emulated/0(?=/|$)"), "/data/media/0")
    }

    fun friendlyFolderName(dirPath: String): String {
        return when (dirPath.trimEnd('/')) {
            "/data/media/0/Download" -> "Downloads"
            "/data/media/0/PocketBoot" -> "PocketBoot"
            "/data/media/0/DriveDroid" -> "DriveDroid"
            "/data/media/0/ISOs" -> "ISOs Folder"
            "/data/local/tmp" -> "Temporary Folder"
            "/data/media/0" -> "Internal Storage"
            else -> dirPath.replaceFirst("/data/media/0/", "").ifBlank { dirPath }
        }
    }

    fun formatBytes(bytes: Long): String = StorageFormatters.formatBytes(bytes)

    fun queryFileSizeBytes(path: String): Long {
        val resolved = resolveDirectPath(path)
        val direct = runCatching { File(resolved).takeIf { it.isFile }?.length() }.getOrNull()
        if (direct != null && direct > 0L) return direct
        return runCatching {
            Shell.cmd("stat -c '%s' ${shellQuote(resolved)} 2>/dev/null")
                .exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
        }.getOrDefault(0L)
    }

    fun getFreeSpaceBytes(dirPath: String): Long {
        val publicPath = dirPath.replaceFirst("/data/media/0", "/storage/emulated/0")
        return runCatching {
            var probe: File? = File(publicPath)
            while (probe != null && !probe.exists()) {
                probe = probe.parentFile
            }
            val target = probe?.absolutePath ?: "/storage/emulated/0"
            StatFs(target).availableBytes
        }.getOrElse { 0L }
    }

    /**
     * Android-universal directory size helper (works on Toybox, BusyBox, and GNU without relying on `awk` or GNU `du -b`).
     * Tries `du -sb`, falls back to POSIX `du -sk` (* 1024), and returns 0L if missing/empty.
     */
    fun queryDirSizeBytes(dirPath: String): Long {
        val resolved = resolveDirectPath(dirPath).trimEnd('/')
        if (resolved.isBlank()) return 0L
        val qPath = shellQuote(resolved)
        val bLine = Shell.cmd("if [ -e $qPath ]; then du -sb $qPath 2>/dev/null; fi")
            .exec().out.firstOrNull().orEmpty().trim()
        val exactB = bLine.split(Regex("\\s+")).firstOrNull()?.toLongOrNull()
        if (exactB != null && exactB >= 0L) return exactB
        val kLine = Shell.cmd("if [ -e $qPath ]; then du -sk $qPath 2>/dev/null; fi")
            .exec().out.firstOrNull().orEmpty().trim()
        val kb = kLine.split(Regex("\\s+")).firstOrNull()?.toLongOrNull()
        return if (kb != null && kb >= 0L) kb * 1024L else 0L
    }

    /**
     * Returns actual allocated on-disk bytes for an existing file (512-byte blocks via `stat -c '%b'`),
     * useful for overwrite-aware free-space checks on sparse or full images.
     */
    fun queryExistingFileAllocatedBytes(filePath: String): Long {
        val resolved = resolveDirectPath(filePath).trimEnd('/')
        if (resolved.isBlank()) return 0L
        val qPath = shellQuote(resolved)
        val blocks = Shell.cmd("stat -c '%b' $qPath 2>/dev/null")
            .exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
        return if (blocks > 0L) blocks * 512L else 0L
    }

    private fun shellQuote(value: String): String = ShellSafety.shellQuote(value)

    /**
     * Recursively fixes ownership/permissions on user-storage directories created or copied
     * as root so non-root apps and MTP can traverse folders (0775) and read/write files (0664).
     */
    fun fixUserStoragePermissionsRecursive(context: Context?, dirPath: String) {
        runCatching {
            val resolved = resolveDirectPath(dirPath).trimEnd('/')
            if (resolved.isBlank()) return
            val qPath = shellQuote(resolved)
            val isUserStorage = resolved.startsWith("/data/media/0") || resolved.startsWith("/storage/emulated/0")
            val script = if (isUserStorage) {
                """
                OWNER=${'$'}(stat -c '%u:%g' /data/media/0 2>/dev/null)
                [ -z "${'$'}OWNER" ] && OWNER="1023:1023"
                chown -R "${'$'}OWNER" $qPath 2>/dev/null || chown -R media_rw:media_rw $qPath 2>/dev/null || true
                find $qPath -type d -exec chmod 0775 {} + 2>/dev/null || true
                find $qPath -type f -exec chmod 0664 {} + 2>/dev/null || true
                if command -v restorecon >/dev/null 2>&1; then
                    restorecon -R $qPath 2>/dev/null || true
                fi
                """.trimIndent()
            } else {
                "find $qPath -type d -exec chmod 0775 {} + 2>/dev/null || true; find $qPath -type f -exec chmod 0664 {} + 2>/dev/null || true"
            }
            Shell.cmd(script).exec()
            if (context != null && isUserStorage) {
                val publicPath = resolved.replaceFirst("/data/media/0", "/storage/emulated/0")
                MediaScannerConnection.scanFile(context.applicationContext, arrayOf(publicPath), null, null)
            }
        }
    }

    fun fixUserStoragePermissions(context: Context?, path: String, isDir: Boolean = false) {
        runCatching {
            val resolved = resolveDirectPath(path).trimEnd('/')
            if (resolved.isBlank()) return
            val qPath = shellQuote(resolved)
            val isUserStorage = resolved.startsWith("/data/media/0") || resolved.startsWith("/storage/emulated/0")
            val modeFlag = if (isDir) "0775" else "0664"
            val script = if (isUserStorage) {
                """
                OWNER=${'$'}(stat -c '%u:%g' /data/media/0 2>/dev/null)
                [ -z "${'$'}OWNER" ] && OWNER="1023:1023"
                chown "${'$'}OWNER" $qPath 2>/dev/null || chown media_rw:media_rw $qPath 2>/dev/null || true
                chmod $modeFlag $qPath 2>/dev/null || true
                PARENT=${'$'}(dirname $qPath)
                if [ "${'$'}PARENT" != "/data/media/0" ] && [ -d "${'$'}PARENT" ]; then
                    chown "${'$'}OWNER" "${'$'}PARENT" 2>/dev/null || true
                    chmod 0775 "${'$'}PARENT" 2>/dev/null || true
                fi
                if command -v restorecon >/dev/null 2>&1; then
                    restorecon $qPath 2>/dev/null || true
                    [ "${'$'}PARENT" != "/data/media/0" ] && restorecon "${'$'}PARENT" 2>/dev/null || true
                fi
                """.trimIndent()
            } else {
                "chmod $modeFlag $qPath 2>/dev/null || true"
            }
            Shell.cmd(script).exec()

            if (context != null && isUserStorage) {
                val publicPath = resolved.replaceFirst("/data/media/0", "/storage/emulated/0")
                if (!isDir) {
                    // Non-destructive synchronous MediaProvider rescan: updates cached _size & date_modified for Android MTP
                    // when overwriting an existing ISO filename (NEVER call MediaStore delete on an existing file, as Android 11+ unlinks it!).
                    val qPub = shellQuote(publicPath)
                    Shell.cmd("touch $qPath 2>/dev/null || true; sync; stat $qPub >/dev/null 2>&1 || true; touch $qPub 2>/dev/null || true; content call --user 0 --uri content://media --method scan_file --arg $qPub >/dev/null 2>&1 || true").exec()
                }
                MediaScannerConnection.scanFile(context.applicationContext, arrayOf(publicPath), null, null)
            }
        }
    }

    /**
     * Verifies Android MediaStore's cached `_size` for an output ISO/IMG matches `expectedBytes`
     * so USB MTP transfers never truncate overwritten files to an older build's size.
     * Returns Pair(isSynced, mediaStoreReportedSize).
     */
    fun syncMediaStoreFileSize(context: Context?, path: String, expectedBytes: Long): Pair<Boolean, Long> {
        return runCatching {
            val resolved = resolveDirectPath(path).trimEnd('/')
            if (resolved.isBlank() || expectedBytes <= 0L) return Pair(false, -1L)
            val isUserStorage = resolved.startsWith("/data/media/0") || resolved.startsWith("/storage/emulated/0")
            if (!isUserStorage) return Pair(true, expectedBytes)
            val publicPath = resolved.replaceFirst("/data/media/0", "/storage/emulated/0")
            val qPub = shellQuote(publicPath)
            val escSql = publicPath.replace("'", "''")
            val qWhere = shellQuote("_data='$escSql'")

            fun triggerBlockingScan() {
                // Force FUSE dentry/stat refresh on /storage/emulated/0 before MediaProvider scans the file
                Shell.cmd("sync; stat $qPub >/dev/null 2>&1 || true; touch $qPub 2>/dev/null || true; content call --user 0 --uri content://media --method scan_file --arg $qPub >/dev/null 2>&1 || true").exec()
                if (context != null) {
                    val latch = CountDownLatch(1)
                    runCatching {
                        MediaScannerConnection.scanFile(
                            context.applicationContext,
                            arrayOf(publicPath),
                            arrayOf("application/octet-stream")
                        ) { _, _ -> latch.countDown() }
                        latch.await(6L, TimeUnit.SECONDS)
                    }
                }
            }

            fun querySize(): Long {
                val out = Shell.cmd("content query --user 0 --uri content://media/external/file --projection _size --where $qWhere 2>/dev/null || true").exec().out
                val m = Regex("""_size=(\d+)""").find(out.joinToString(" "))
                return m?.groupValues?.getOrNull(1)?.toLongOrNull() ?: -1L
            }

            triggerBlockingScan()
            var reported = querySize()
            if (reported != expectedBytes) {
                val mtimeSec = Shell.cmd("stat -c '%Y' ${shellQuote(resolved)} 2>/dev/null || date +%s").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: (System.currentTimeMillis() / 1000L)
                Shell.cmd("sync; content update --user 0 --uri content://media/external/file --bind _size:l:$expectedBytes --bind date_modified:l:$mtimeSec --where $qWhere >/dev/null 2>&1 || true").exec()
                triggerBlockingScan()
                reported = querySize()
            }
            Pair(reported == expectedBytes, reported)
        }.getOrDefault(Pair(false, -1L))
    }

    suspend fun ensureDirectoryExists(dirPath: String, context: Context? = null): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            if (!Shell.getShell().isRoot) return@withContext false
            val resolved = resolveDirectPath(dirPath)
            val qDir = shellQuote(resolved)
            val ok = Shell.cmd("mkdir -p $qDir").exec().isSuccess
            if (ok) {
                fixUserStoragePermissions(context, resolved, isDir = true)
            }
            ok
        }.getOrDefault(false)
    }

    suspend fun listDirectory(dirPath: String, showHidden: Boolean = false): List<BrowserEntry> = withContext(Dispatchers.IO) {
        runCatching {
            if (!Shell.getShell().isRoot) return@withContext emptyList()
            val resolved = resolveDirectPath(dirPath).trimEnd('/').ifBlank { "/data/media/0" }
            val qDir = shellQuote(resolved)
            // Single-process batch stat: ~30x faster than spawning basename + stat per file!
            val globPattern = if (showHidden) "$qDir/* $qDir/.[!.]* $qDir/..?*" else "$qDir/*"
            val cmd = """
                if [ -d $qDir ]; then
                    stat -L -c '%F|%s|%Y|%n' $globPattern 2>/dev/null || stat -c '%F|%s|%Y|%n' $globPattern 2>/dev/null || true
                fi
            """.trimIndent()
            val out = Shell.cmd(cmd).exec().out
            out.mapNotNull { line ->
                val parts = line.split("|", limit = 4)
                if (parts.size < 4) return@mapNotNull null
                val typeStr = parts[0].lowercase()
                val isDir = typeStr.contains("directory")
                val isReg = typeStr.contains("regular")
                if (!isDir && !isReg) return@mapNotNull null
                val size = if (isDir) 0L else (parts[1].toLongOrNull() ?: 0L)
                val mtime = parts[2].toLongOrNull() ?: 0L
                val fullPath = parts[3]
                val name = fullPath.substringAfterLast('/')
                if (name.isEmpty() || name == "." || name == ".." || name == "*" || name == ".!.*" || name == "..?*") return@mapNotNull null
                if (!showHidden && name.startsWith(".")) return@mapNotNull null
                BrowserEntry(
                    path = fullPath,
                    name = name,
                    isDirectory = isDir,
                    sizeBytes = size,
                    modifiedEpochSec = mtime
                )
            }.distinctBy { it.path }.sortedWith(compareBy<BrowserEntry> { !it.isDirectory }.thenBy { it.name.lowercase() })
        }.getOrDefault(emptyList())
    }

    suspend fun detectExternalStorageRoots(): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val out = Shell.cmd(
                """
                for d in /storage/*; do
                    [ -d "${'$'}d" ] || continue
                    case "${'$'}d" in
                        /storage/emulated|/storage/self|/storage/knox-emulated) continue ;;
                    esac
                    echo "${'$'}d"
                done 2>/dev/null || true
                """.trimIndent()
            ).exec().out
            out.map { it.trim() }.filter { it.startsWith("/storage/") && it.length > 9 }.map { path ->
                val leaf = path.substringAfterLast('/')
                leaf to path
            }
        }.getOrDefault(emptyList())
    }

    suspend fun createDirectory(context: Context?, parentDir: String, rawName: String): ActionResult =
        withContext(Dispatchers.IO) {
            val clean = rawName.trim().replace('/', ' ').replace('\\', ' ').replace("..", "")
                .filter { it.code >= 0x20 && it !in ":*?\"<>|" }.trim().trim('.')
            if (clean.isEmpty()) return@withContext ActionResult(false, "Enter a valid folder name.")
            val safeParent = resolveDirectPath(parentDir).trimEnd('/')
            val dst = "$safeParent/$clean"
            if (!ShellSafety.isStrictChildPath(safeParent, dst)) {
                return@withContext ActionResult(false, "Invalid folder destination.")
            }
            val ok = Shell.cmd("mkdir -p ${shellQuote(dst)} 2>&1").exec().isSuccess
            if (ok) {
                fixUserStoragePermissions(context, dst, isDir = true)
                ActionResult(true, "Created folder $clean.", createdPath = dst)
            } else {
                ActionResult(false, "Could not create folder $clean.")
            }
        }

    suspend fun copyOrMoveEntry(
        context: Context?,
        srcPath: String,
        destDir: String,
        move: Boolean
    ): ActionResult = withContext(Dispatchers.IO) {
        val safeSrc = resolveDirectPath(srcPath).trimEnd('/')
        val safeDestDir = resolveDirectPath(destDir).trimEnd('/')
        val leaf = safeSrc.substringAfterLast('/')
        if (leaf.isEmpty()) return@withContext ActionResult(false, "Invalid source path.")
        val dst = "$safeDestDir/$leaf"
        if (safeSrc == dst) return@withContext ActionResult(true, "Already in this folder.", createdPath = dst)
        if (!ShellSafety.isStrictChildPath(safeDestDir, dst)) {
            return@withContext ActionResult(false, "Invalid destination path.")
        }
        val qSrc = shellQuote(safeSrc)
        val qDst = shellQuote(dst)
        val qDir = shellQuote(safeDestDir)
        if (dst.startsWith("$safeSrc/")) {
            return@withContext ActionResult(false, "Cannot move or copy a folder into itself.")
        }
        if (move && getStatus().mountedLunFor(safeSrc) != null) {
            return@withContext ActionResult(false, "$leaf is mounted to your PC. Eject it before moving.")
        }
        val dstExists = Shell.cmd("[ -e $qDst ]").exec().isSuccess
        val srcIsDir = Shell.cmd("[ -d $qSrc ]").exec().isSuccess
        val dstIsDir = Shell.cmd("[ -d $qDst ]").exec().isSuccess
        if (dstExists && srcIsDir && dstIsDir) {
            return@withContext ActionResult(false, "Folder \"$leaf\" already exists in destination. Rename or delete it first.")
        }
        val verb = if (move) "Moved" else "Copied"
        val cmd = if (move) {
            "mkdir -p $qDir && mv -f -- $qSrc $qDst 2>&1"
        } else {
            "mkdir -p $qDir && cp -rf -- $qSrc $qDst 2>&1"
        }
        val res = Shell.cmd(cmd).exec()
        if (res.isSuccess) {
            if (Shell.cmd("[ -d $qDst ]").exec().isSuccess) {
                fixUserStoragePermissionsRecursive(context, dst)
            } else {
                fixUserStoragePermissions(context, dst, isDir = false)
            }
            IsoInspector.invalidate(safeSrc)
            IsoInspector.invalidate(dst)
            AppLog.i("files", "$verb '$safeSrc' -> '$dst'")
            ActionResult(true, "$verb $leaf to ${friendlyFolderName(safeDestDir)}.", createdPath = dst)
        } else {
            val err = (res.out + res.err).joinToString(" ").take(200)
            AppLog.e("files", "Failed to ${if (move) "move" else "copy"} '$safeSrc' -> '$dst': $err")
            ActionResult(false, "Failed to ${if (move) "move" else "copy"} $leaf: $err")
        }
    }

    suspend fun formatExistingImage(
        imgPath: String,
        filesystem: BlankDriveFilesystem,
        context: Context
    ): ActionResult = withContext(Dispatchers.IO) {
        val ts = nowTs()
        val entries = mutableListOf<LogEntry>()
        if (filesystem == BlankDriveFilesystem.RAW) {
            return@withContext ActionResult(false, "Pick exFAT, FAT32, or NTFS to format this image.", entries = entries)
        }
        val safePath = resolveDirectPath(imgPath)
        val safeName = safePath.substringAfterLast('/')
        if (getStatus().mountedLunFor(safePath) != null) {
            return@withContext ActionResult(false, "$safeName is mounted to your PC. Eject it before formatting.", entries = entries)
        }
        val qOut = shellQuote(safePath)
        val totalBytes = Shell.cmd("stat -c '%s' $qOut 2>/dev/null || echo 0").exec().out
            .firstOrNull()?.trim()?.toLongOrNull() ?: 0L
        val sizeMb = (totalBytes / (1024L * 1024L)).toInt()
        if (totalBytes < 16L * 1024L * 1024L) {
            return@withContext ActionResult(false, "Image is too small to format (${formatBytes(totalBytes)}).", entries = entries)
        }
        if (!filesystem.supportsSizeMb(sizeMb)) {
            return@withContext ActionResult(
                false,
                if (filesystem == BlankDriveFilesystem.FAT32) "FAT32 requires 64 MB–32 GB." else "Minimum size is 16 MB.",
                entries = entries
            )
        }
        val formatterBin: String = when (filesystem) {
            BlankDriveFilesystem.EXFAT -> WindowsImageBuilder.findBundledBinary(context, "libmkfs_exfat.so", listOf("mkfs.exfat", "mkfs.exfat_sec", "mkexfatfs"))
            BlankDriveFilesystem.FAT32 -> WindowsImageBuilder.findBundledBinary(context, "libmkfs_fat.so", listOf("mkfs.vfat", "mkfs.fat", "newfs_msdos"))
            BlankDriveFilesystem.NTFS -> WindowsImageBuilder.findBundledBinary(context, "libmkfs_ntfs.so", listOf("mkfs.ntfs", "mkntfs"))
            BlankDriveFilesystem.RAW -> null
        } ?: return@withContext ActionResult(false, "${filesystem.label} formatter unavailable on this device.", entries = entries)

        val baseLabel = safeName.substringBeforeLast('.')
        val mbrBytes = DiskPartitioner.buildSinglePartitionMbr(totalBytes, filesystem.mbrTypeByte)
        val part1OffsetBytes = 2048L * 512L
        val part1Sectors = (totalBytes / 512L).coerceAtMost(DiskPartitioner.MAX_MBR_USABLE_SECTORS) - 2048L
        val part1SizeBytes = part1Sectors * 512L
        val tempMbr = File.createTempFile("pb_reformat_mbr_", ".bin", context.cacheDir)
        var loopDev = ""
        try {
            tempMbr.writeBytes(mbrBytes)
            val qMbr = shellQuote(tempMbr.absolutePath)
            val (mbrOk, mbrOut) = ShellUtils.runRootWithTimeout(
                "dd if=/dev/zero of=$qOut bs=1M count=2 conv=notrunc 2>/dev/null || true; dd if=$qMbr of=$qOut bs=512 count=1 conv=notrunc 2>&1",
                timeoutSec = 20L
            )
            if (!mbrOk) {
                return@withContext ActionResult(false, "MBR write failed: ${mbrOut.joinToString(" ").take(200)}", entries = entries)
            }
            loopDev = VentoyImageBuilder.attachPartition1Loop(safePath, part1OffsetBytes, part1SizeBytes)
            if (loopDev.isBlank() || !loopDev.startsWith("/dev/")) {
                return@withContext ActionResult(false, "Could not attach Partition 1 loop device.", entries = entries)
            }
            val qLoop = shellQuote(loopDev)
            val qFmt = shellQuote(formatterBin)
            val fmtCmd = when (filesystem) {
                BlankDriveFilesystem.EXFAT -> {
                    val qLbl = shellQuote(IsoInspector.sanitizeFatLabel(baseLabel, "POCKETBOOT", uppercase = false))
                    "$qFmt -L $qLbl $qLoop 2>&1 || $qFmt -n $qLbl $qLoop 2>&1 || $qFmt $qLoop 2>&1"
                }
                BlankDriveFilesystem.FAT32 -> {
                    val qLbl = shellQuote(IsoInspector.sanitizeFatLabel(baseLabel, "POCKETBOOT", uppercase = true))
                    if (formatterBin.contains("newfs_msdos")) "$qFmt -F 32 -L $qLbl $qLoop 2>&1"
                    else "$qFmt -F 32 -I -n $qLbl $qLoop 2>&1"
                }
                BlankDriveFilesystem.NTFS -> {
                    val qLbl = shellQuote(IsoInspector.sanitizeNtfsLabel(baseLabel, "POCKETBOOT"))
                    "$qFmt -F -Q -c 4096 -L $qLbl -H 255 -S 63 -p 2048 $qLoop 2>&1"
                }
                BlankDriveFilesystem.RAW -> error("unreachable")
            }
            val (fmtOk, fmtOut) = ShellUtils.runRootWithTimeout(fmtCmd, timeoutSec = 60L)
            if (!fmtOk) {
                val cleanErr = fmtOut
                    .filterNot { it.contains("codepage 850", true) || it.contains("CP850 conversion", true) }
                    .joinToString(" ").trim().ifBlank { fmtOut.joinToString(" ") }.take(280)
                entries.add(LogEntry(ts, "format", "${filesystem.label} format failed: $cleanErr", true))
                return@withContext ActionResult(false, "${filesystem.label} format failed: $cleanErr", entries = entries)
            }
            fixUserStoragePermissions(context, safePath, isDir = false)
            syncMediaStoreFileSize(context, safePath, totalBytes)
            IsoInspector.invalidate(safePath)
            entries.add(LogEntry(ts, "format", "Reformatted $safeName as ${filesystem.label} (MBR LBA 2048)", false))
            ActionResult(true, "Formatted $safeName as ${filesystem.label}.", createdPath = safePath, entries = entries)
        } finally {
            if (loopDev.isNotBlank() && loopDev.startsWith("/dev/")) {
                ShellUtils.runRootWithTimeout("sync; losetup -d ${shellQuote(loopDev)} 2>/dev/null || true", timeoutSec = 8L)
            }
            runCatching { tempMbr.delete() }
        }
    }

    /**
     * Safely grows or shrinks an unmounted `.img` file to [targetMb] MB without formatting:
     * - Raw / Unformatted: free sparse grow & shrink.
     * - NTFS (single MBR partition, bundled `libntfsresize.so`): in-place grow & min-size-checked shrink.
     * - ext4 (if `e2fsck` + `resize2fs` are installed): in-place grow & shrink.
     * - FAT32 / exFAT: safe grow (preserves data); shrinking blocked to avoid truncating files.
     */
    suspend fun resizeImageToMb(
        imgPath: String,
        targetMb: Int,
        context: Context
    ): ActionResult = withContext(Dispatchers.IO) {
        val ts = nowTs()
        val entries = mutableListOf<LogEntry>()
        if (targetMb !in 64..131072) {
            return@withContext ActionResult(false, "Target size must be between 64 MB and 128 GB.", entries = entries)
        }
        val safePath = resolveDirectPath(imgPath)
        val safeName = safePath.substringAfterLast('/')
        if (getStatus().mountedLunFor(safePath) != null) {
            return@withContext ActionResult(false, "$safeName is mounted to your PC. Eject it before resizing.", entries = entries)
        }
        val qPath = shellQuote(safePath)
        val curBytes = Shell.cmd("stat -c '%s' $qPath 2>/dev/null || echo 0").exec().out
            .firstOrNull()?.trim()?.toLongOrNull() ?: 0L
        if (curBytes <= 0L) {
            return@withContext ActionResult(false, "Could not read current size of $safeName.", entries = entries)
        }
        val newBytes = targetMb.toLong() * 1024L * 1024L
        if (newBytes == curBytes) {
            return@withContext ActionResult(true, "$safeName is already ${formatBytes(curBytes)}.", createdPath = safePath, entries = entries)
        }
        val isShrink = newBytes < curBytes

        // Inspect MBR (first 512 bytes) + partition 1 header
        val mbrTmp = File.createTempFile("pb_rsz_mbr_", ".bin", context.cacheDir)
        var loopDev = ""
        try {
            val (rdOk, _) = ShellUtils.runRootWithTimeout(
                "dd if=$qPath of=${shellQuote(mbrTmp.absolutePath)} bs=512 count=1 2>/dev/null",
                timeoutSec = 10L
            )
            val mbr = if (rdOk && mbrTmp.exists() && mbrTmp.length() == 512L) mbrTmp.readBytes() else ByteArray(0)
            val hasMbrSig = mbr.size == 512 && mbr[510] == 0x55.toByte() && mbr[511] == 0xAA.toByte()
            var p1Type = 0
            var p1StartLba = 0L
            var p1Sectors = 0L
            var activeSlots = 0
            if (hasMbrSig) {
                for (slot in 0 until 4) {
                    val b = 446 + slot * 16
                    val t = mbr[b + 4].toInt() and 0xFF
                    if (t != 0) activeSlots++
                }
                p1Type = mbr[446 + 4].toInt() and 0xFF
                p1StartLba = java.nio.ByteBuffer.wrap(mbr, 446 + 8, 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                p1Sectors = java.nio.ByteBuffer.wrap(mbr, 446 + 12, 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
            }
            val isSingleMbr = hasMbrSig && activeSlots == 1 && p1Type != 0 && p1Type != 0xEE && p1StartLba >= 2048L
            val isGptProtected = hasMbrSig && activeSlots == 1 && p1Type == 0xEE
            val hasGptHeader = run {
                val gptTmp = File.createTempFile("pb_rsz_gpt_", ".bin", context.cacheDir)
                try {
                    val (gOk, _) = ShellUtils.runRootWithTimeout(
                        "dd if=$qPath of=${shellQuote(gptTmp.absolutePath)} bs=512 skip=1 count=1 2>/dev/null",
                        timeoutSec = 8L
                    )
                    if (gOk && gptTmp.exists() && gptTmp.length() >= 8L) {
                        val sig = gptTmp.readBytes().copyOfRange(0, 8).toString(Charsets.US_ASCII)
                        sig == "EFI PART"
                    } else false
                } finally {
                    runCatching { gptTmp.delete() }
                }
            }
            val hasRawFsOrCryptoMagic = run {
                val magicTmp = File.createTempFile("pb_rsz_mag_", ".bin", context.cacheDir)
                try {
                    // Check first 4 KiB (BitLocker/-FVE-FS-, LUKS, NTFS, FAT, exFAT, ext2/3/4 superblock at 1024+56, Btrfs)
                    val (mOk, _) = ShellUtils.runRootWithTimeout(
                        "dd if=$qPath of=${shellQuote(magicTmp.absolutePath)} bs=4096 count=1 2>/dev/null",
                        timeoutSec = 8L
                    )
                    val hdr = if (mOk && magicTmp.exists()) magicTmp.readBytes() else ByteArray(0)
                    val hasLuks = hdr.size >= 6 && hdr[0] == 'L'.code.toByte() && hdr[1] == 'U'.code.toByte() &&
                        hdr[2] == 'K'.code.toByte() && hdr[3] == 'S'.code.toByte() && hdr[4] == 0xBA.toByte() && hdr[5] == 0xBE.toByte()
                    val hasFve = hdr.size >= 11 && hdr.copyOfRange(3, 11).toString(Charsets.US_ASCII) == "-FVE-FS-"
                    val hasExt = hdr.size >= 1082 && hdr[1080] == 0x53.toByte() && hdr[1081] == 0xEF.toByte()
                    val hasNtfsOrExfat = hdr.size >= 11 && (
                        hdr.copyOfRange(3, 7).toString(Charsets.US_ASCII) == "NTFS" ||
                            hdr.copyOfRange(3, 8).toString(Charsets.US_ASCII) == "EXFAT"
                        )
                    val hasFat = hdr.size >= 90 && (
                        hdr.copyOfRange(54, 59).toString(Charsets.US_ASCII).startsWith("FAT") ||
                            hdr.copyOfRange(82, 87).toString(Charsets.US_ASCII).startsWith("FAT32")
                        )
                    val hasNonZeroMbrData = hasMbrSig && activeSlots > 0
                    val hasBtrfs = run {
                        val bTmp = File.createTempFile("pb_rsz_btrfs_", ".bin", context.cacheDir)
                        try {
                            val (bOk, _) = ShellUtils.runRootWithTimeout(
                                "dd if=$qPath of=${shellQuote(bTmp.absolutePath)} bs=1 skip=65600 count=8 2>/dev/null",
                                timeoutSec = 8L
                            )
                            bOk && bTmp.exists() && bTmp.length() == 8L &&
                                bTmp.readBytes().toString(Charsets.US_ASCII) == "_BHRfS_M"
                        } finally {
                            runCatching { bTmp.delete() }
                        }
                    }
                    hasLuks || hasFve || hasExt || hasNtfsOrExfat || hasFat || hasBtrfs || hasNonZeroMbrData
                } finally {
                    runCatching { magicTmp.delete() }
                }
            }
            val isTrulyRaw = !hasMbrSig && !isGptProtected && !hasGptHeader && activeSlots == 0 && !hasRawFsOrCryptoMagic

            val report = IsoInspector.inspectBootReadiness(context, safePath, curBytes)
            val fsName = report.filesystem
            val isNtfs = fsName.equals("NTFS", true)
            val isExt4 = fsName.equals("ext4", true)
            val isRawFs = isTrulyRaw && (fsName.equals("Unformatted", true) || fsName.contains("Raw", true))

            if (isShrink && !isRawFs && !(isSingleMbr && (isNtfs || isExt4))) {
                val msg = if (isGptProtected || hasGptHeader) {
                    "Shrinking GPT images in-place isn't supported yet — backup files or use a single-MBR NTFS/ext4 image."
                } else if (hasRawFsOrCryptoMagic && !isSingleMbr) {
                    "Detected a filesystem, partition table, or encrypted volume (BitLocker/LUKS/Btrfs/ext4) — refusing raw truncate to protect data."
                } else {
                    "Shrinking $fsName in-place without formatting isn't supported yet (only single-MBR NTFS, ext4, and blank Raw images can shrink safely)."
                }
                AppLog.w("resize", "$safeName: $msg")
                return@withContext ActionResult(false, msg, entries = entries)
            }

            fun writeMbrPart1Sectors(newPartSectors: Long): Boolean {
                if (!isSingleMbr || mbr.size != 512) return true
                val clamped = newPartSectors.coerceIn(1L, DiskPartitioner.MAX_MBR_USABLE_SECTORS)
                java.nio.ByteBuffer.wrap(mbr, 446 + 12, 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(clamped.toInt())
                mbrTmp.writeBytes(mbr)
                val (wOk, _) = ShellUtils.runRootWithTimeout(
                    "dd if=${shellQuote(mbrTmp.absolutePath)} of=$qPath bs=512 count=1 conv=notrunc 2>&1 && sync",
                    timeoutSec = 10L
                )
                return wOk
            }

            fun truncateTo(bytes: Long): Pair<Boolean, List<String>> {
                val seekMb = (bytes / (1024L * 1024L)).coerceAtLeast(1L)
                return ShellUtils.runRootWithTimeout(
                    "(command -v truncate >/dev/null 2>&1 && truncate -s $bytes $qPath 2>&1) || " +
                        "(dd if=/dev/zero of=$qPath bs=1M count=0 seek=$seekMb conv=notrunc 2>&1)",
                    timeoutSec = 20L
                )
            }

            val part1OffBytes = p1StartLba * 512L
            val curPartBytes = (p1Sectors * 512L).coerceAtMost((curBytes - part1OffBytes).coerceAtLeast(0L))
            val newPartBytes = (newBytes - part1OffBytes).coerceAtLeast(0L)
            val newPartSectors = (newPartBytes / 512L).coerceAtMost(DiskPartitioner.MAX_MBR_USABLE_SECTORS - p1StartLba)

            if (!isShrink) {
                // GROW: expand file first (instant sparse), then update MBR & grow NTFS/ext4 filesystem if applicable
                val (tOk, tOut) = truncateTo(newBytes)
                if (!tOk) {
                    val err = tOut.joinToString(" ").take(200).ifBlank { "truncate failed" }
                    AppLog.e("resize", "Grow truncate failed for $safeName: $err")
                    return@withContext ActionResult(false, "Failed to grow $safeName: $err", entries = entries)
                }
                if (isSingleMbr && newPartSectors > p1Sectors) {
                    writeMbrPart1Sectors(newPartSectors)
                }
                var fsExpanded = false
                if (isSingleMbr && isNtfs) {
                    val nrBin = WindowsImageBuilder.findBundledBinary(context, "libntfsresize.so", listOf("ntfsresize"))
                    if (nrBin != null) {
                        val (_, lOut) = ShellUtils.runRootWithTimeout(
                            "losetup -f --show -o $part1OffBytes --sizelimit ${newPartSectors * 512L} $qPath 2>&1",
                            timeoutSec = 10L
                        )
                        loopDev = lOut.lastOrNull().orEmpty().trim()
                        if (loopDev.startsWith("/dev/")) {
                            val (nOk, nOut) = ShellUtils.runRootWithTimeout(
                                "printf 'y\\n' | ${shellQuote(nrBin)} -f -b ${shellQuote(loopDev)} 2>&1 || printf 'y\\n' | ${shellQuote(nrBin)} -f ${shellQuote(loopDev)} 2>&1",
                                timeoutSec = 90L
                            )
                            fsExpanded = nOk
                            if (!nOk) AppLog.w("resize", "ntfsresize grow note for $safeName: ${nOut.takeLast(3).joinToString(" ").take(160)}")
                        }
                    }
                } else if (isSingleMbr && isExt4) {
                    val (_, lOut) = ShellUtils.runRootWithTimeout(
                        "losetup -f --show -o $part1OffBytes --sizelimit ${newPartSectors * 512L} $qPath 2>&1",
                        timeoutSec = 10L
                    )
                    loopDev = lOut.lastOrNull().orEmpty().trim()
                    if (loopDev.startsWith("/dev/")) {
                        val qLoop = shellQuote(loopDev)
                        val (eOk, eOut) = ShellUtils.runRootWithTimeout(
                            "if command -v resize2fs >/dev/null 2>&1; then " +
                                "e2fsck -fy $qLoop >/dev/null 2>&1; ERC=\$?; " +
                                "if [ \"\$ERC\" -ge 2 ]; then echo \"e2fsck failed (exit \$ERC)\"; exit 1; fi; " +
                                "resize2fs $qLoop 2>&1; " +
                                "else echo 'resize2fs unavailable'; exit 1; fi",
                            timeoutSec = 90L
                        )
                        fsExpanded = eOk
                        if (!eOk) AppLog.w("resize", "ext4 grow note for $safeName: ${eOut.takeLast(2).joinToString(" ").take(160)}")
                    }
                }
                if (loopDev.startsWith("/dev/")) {
                    ShellUtils.runRootWithTimeout("sync; losetup -d ${shellQuote(loopDev)} 2>/dev/null || true", timeoutSec = 8L)
                    loopDev = ""
                }
                fixUserStoragePermissions(context, safePath, isDir = false)
                syncMediaStoreFileSize(context, safePath, newBytes)
                IsoInspector.invalidate(safePath)
                val note = when {
                    fsExpanded -> "Grew $safeName to ${formatBytes(newBytes)} ($fsName filesystem expanded, all files kept)."
                    isRawFs -> "Grew $safeName to ${formatBytes(newBytes)} (sparse)."
                    else -> "Grew $safeName to ${formatBytes(newBytes)} sparse. Extend the $fsName filesystem on PC."
                }
                AppLog.i("resize", note)
                entries.add(LogEntry(ts, "resize", note, false))
                return@withContext ActionResult(true, note, createdPath = safePath, entries = entries)
            }

            // SHRINK: non-destructive shrink
            if (isRawFs) {
                val (tOk, tOut) = truncateTo(newBytes)
                if (!tOk) {
                    val err = tOut.joinToString(" ").take(200)
                    AppLog.e("resize", "Raw shrink failed for $safeName: $err")
                    return@withContext ActionResult(false, "Failed to shrink $safeName: $err", entries = entries)
                }
                fixUserStoragePermissions(context, safePath, isDir = false)
                syncMediaStoreFileSize(context, safePath, newBytes)
                IsoInspector.invalidate(safePath)
                val note = "Shrank $safeName from ${formatBytes(curBytes)} to ${formatBytes(newBytes)}."
                AppLog.i("resize", note)
                return@withContext ActionResult(true, note, createdPath = safePath, entries = entries)
            }

            if (isSingleMbr && isNtfs) {
                val nrBin = WindowsImageBuilder.findBundledBinary(context, "libntfsresize.so", listOf("ntfsresize"))
                    ?: return@withContext ActionResult(false, "ntfsresize is unavailable on this device.", entries = entries)
                val (_, lOut) = ShellUtils.runRootWithTimeout(
                    "losetup -f --show -o $part1OffBytes --sizelimit $curPartBytes $qPath 2>&1",
                    timeoutSec = 10L
                )
                loopDev = lOut.lastOrNull().orEmpty().trim()
                if (!loopDev.startsWith("/dev/")) {
                    return@withContext ActionResult(false, "Could not attach partition loop device for shrinking.", entries = entries)
                }
                val qLoop = shellQuote(loopDev)
                val qNr = shellQuote(nrBin)
                val (infoOk, infoOut) = ShellUtils.runRootWithTimeout("$qNr -i -f $qLoop 2>&1", timeoutSec = 60L)
                val minMatch = Regex("You might resize at\\s+(\\d+)\\s+bytes", RegexOption.IGNORE_CASE).find(infoOut.joinToString("\n"))
                val minSafeBytes = minMatch?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                if (!infoOk && minSafeBytes <= 0L) {
                    val err = infoOut.takeLast(3).joinToString(" ").take(180)
                    AppLog.e("resize", "ntfsresize --info failed for $safeName: $err")
                    return@withContext ActionResult(false, "Could not inspect NTFS minimum size: $err", entries = entries)
                }
                val safeTargetPartBytes = (newPartSectors * 512L)
                val minWithMargin = if (minSafeBytes > 0L) minSafeBytes + (32L * 1024L * 1024L) else 0L
                if (minWithMargin > 0L && safeTargetPartBytes < minWithMargin) {
                    val minTotalMb = ((part1OffBytes + minWithMargin) / (1024L * 1024L)) + 1L
                    val msg = "Cannot shrink below ~${minTotalMb} MB — existing NTFS data requires at least ${formatBytes(minSafeBytes)}."
                    AppLog.w("resize", "$safeName: $msg")
                    return@withContext ActionResult(false, msg, entries = entries)
                }
                val (nrOk, nrOut) = ShellUtils.runRootWithTimeout(
                    "printf 'y\\n' | $qNr -f -s $safeTargetPartBytes $qLoop 2>&1",
                    timeoutSec = 120L
                )
                ShellUtils.runRootWithTimeout("sync; losetup -d $qLoop 2>/dev/null || true", timeoutSec = 8L)
                loopDev = ""
                if (!nrOk) {
                    val err = nrOut.takeLast(3).joinToString(" ").take(180)
                    AppLog.e("resize", "ntfsresize shrink failed for $safeName: $err")
                    return@withContext ActionResult(false, "NTFS shrink failed: $err", entries = entries)
                }
                if (!writeMbrPart1Sectors(newPartSectors)) {
                    AppLog.e("resize", "MBR update failed after NTFS shrink for $safeName")
                    return@withContext ActionResult(false, "NTFS shrank but updating MBR partition size failed.", entries = entries)
                }
                val (tOk, tOut) = truncateTo(newBytes)
                if (!tOk) {
                    val err = tOut.joinToString(" ").take(160)
                    AppLog.e("resize", "Truncate after NTFS shrink failed for $safeName: $err")
                    return@withContext ActionResult(false, "NTFS shrank, but file truncate failed: $err", entries = entries)
                }
                fixUserStoragePermissions(context, safePath, isDir = false)
                syncMediaStoreFileSize(context, safePath, newBytes)
                IsoInspector.invalidate(safePath)
                val note = "Shrank $safeName (NTFS) from ${formatBytes(curBytes)} to ${formatBytes(newBytes)} — all files preserved."
                AppLog.i("resize", note)
                entries.add(LogEntry(ts, "resize", note, false))
                return@withContext ActionResult(true, note, createdPath = safePath, entries = entries)
            }

            if (isSingleMbr && isExt4) {
                val (hasTools, _) = ShellUtils.runRootWithTimeout("command -v e2fsck >/dev/null 2>&1 && command -v resize2fs >/dev/null 2>&1", timeoutSec = 5L)
                if (!hasTools) {
                    return@withContext ActionResult(false, "e2fsck / resize2fs not installed on this device — cannot shrink ext4 in-place.", entries = entries)
                }
                val (_, lOut) = ShellUtils.runRootWithTimeout(
                    "losetup -f --show -o $part1OffBytes --sizelimit $curPartBytes $qPath 2>&1",
                    timeoutSec = 10L
                )
                loopDev = lOut.lastOrNull().orEmpty().trim()
                if (!loopDev.startsWith("/dev/")) {
                    return@withContext ActionResult(false, "Could not attach ext4 loop device for shrinking.", entries = entries)
                }
                val qLoop = shellQuote(loopDev)
                val targetKb = (newPartSectors * 512L) / 1024L
                val (rOk, rOut) = ShellUtils.runRootWithTimeout(
                    "e2fsck -fy $qLoop >/dev/null 2>&1; ERC=\$?; " +
                        "if [ \"\$ERC\" -ge 2 ]; then echo \"e2fsck reported unresolved errors (exit \$ERC)\"; exit 1; fi; " +
                        "resize2fs $qLoop ${targetKb}K 2>&1",
                    timeoutSec = 120L
                )
                ShellUtils.runRootWithTimeout("sync; losetup -d $qLoop 2>/dev/null || true", timeoutSec = 8L)
                loopDev = ""
                if (!rOk) {
                    val err = rOut.takeLast(3).joinToString(" ").take(180)
                    AppLog.e("resize", "ext4 shrink failed for $safeName: $err")
                    return@withContext ActionResult(false, "ext4 shrink failed (target may be smaller than used files): $err", entries = entries)
                }
                if (!writeMbrPart1Sectors(newPartSectors)) {
                    return@withContext ActionResult(false, "ext4 shrank but MBR update failed.", entries = entries)
                }
                val (tOk, _) = truncateTo(newBytes)
                if (!tOk) return@withContext ActionResult(false, "ext4 shrank but image truncate failed.", entries = entries)
                fixUserStoragePermissions(context, safePath, isDir = false)
                syncMediaStoreFileSize(context, safePath, newBytes)
                IsoInspector.invalidate(safePath)
                val note = "Shrank $safeName (ext4) from ${formatBytes(curBytes)} to ${formatBytes(newBytes)} — all files preserved."
                AppLog.i("resize", note)
                return@withContext ActionResult(true, note, createdPath = safePath, entries = entries)
            }

            ActionResult(false, "Unsupported resize operation for $fsName.", entries = entries)
        } finally {
            if (loopDev.startsWith("/dev/")) {
                ShellUtils.runRootWithTimeout("sync; losetup -d ${shellQuote(loopDev)} 2>/dev/null || true", timeoutSec = 8L)
            }
            runCatching { mbrTmp.delete() }
        }
    }

    suspend fun readHostTextFilePreview(
        context: Context,
        hostPath: String,
        maxBytes: Long = 512L * 1024L
    ): Pair<String?, String?> = withContext(Dispatchers.IO) {
        val safeSrc = resolveDirectPath(hostPath)
        val qSrc = shellQuote(safeSrc)
        val sz = Shell.cmd("stat -c '%s' $qSrc 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: -1L
        if (sz < 0L) return@withContext null to "File not found."
        if (sz > maxBytes) {
            return@withContext null to "File is ${formatBytes(sz)} (viewer supports up to ${formatBytes(maxBytes)})."
        }
        val tmp = File(context.cacheDir, "pb_host_txt_${System.nanoTime()}.tmp")
        try {
            val qTmp = shellQuote(tmp.absolutePath)
            val ok = Shell.cmd("cp -f $qSrc $qTmp 2>/dev/null && chmod 0644 $qTmp 2>/dev/null").exec().isSuccess
            if (!ok || !tmp.exists()) return@withContext null to "Could not read file."
            val bytes = tmp.readBytes()
            if (bytes.isNotEmpty() && bytes.count { it == 0.toByte() } > bytes.size / 10) {
                return@withContext null to "This looks like a binary file."
            }
            bytes.toString(Charsets.UTF_8) to null
        } catch (e: Exception) {
            null to (e.message ?: "Could not read file.")
        } finally {
            runCatching { tmp.delete() }
        }
    }

    suspend fun resolveUriToPath(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            if (uri.scheme.equals("file", ignoreCase = true)) {
                uri.path?.let { return@withContext resolveDirectPath(it) }
            }

            if (DocumentsContract.isDocumentUri(context, uri)) {
                val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
                if (docId != null) {
                    if (docId.startsWith("raw:")) {
                        return@withContext resolveDirectPath(docId.removePrefix("raw:"))
                    }
                    val parts = docId.split(":", limit = 2)
                    if (parts.size == 2 && parts[0].equals("primary", ignoreCase = true)) {
                        return@withContext "/data/media/0/${parts[1]}"
                    }
                }
            }

            var displayName: String? = null
            var fileSize: Long = -1L
            runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val dataIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                        if (dataIdx >= 0) {
                            val rawData = cursor.getString(dataIdx)
                            if (!rawData.isNullOrBlank() && rawData.startsWith("/")) {
                                return@withContext resolveDirectPath(rawData)
                            }
                        }
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0) fileSize = cursor.getLong(sizeIdx)
                    }
                }
            }

            val uriPath = uri.path.orEmpty()
            val storageMarker = uriPath.indexOf("/storage/emulated/0/")
            if (storageMarker >= 0) {
                val candidate = resolveDirectPath(uriPath.substring(storageMarker))
                if (Shell.cmd("[ -f ${shellQuote(candidate)} ]").exec().isSuccess) {
                    return@withContext candidate
                }
            }
            val sdcardMarker = uriPath.indexOf("/sdcard/")
            if (sdcardMarker >= 0) {
                val candidate = resolveDirectPath(uriPath.substring(sdcardMarker))
                if (Shell.cmd("[ -f ${shellQuote(candidate)} ]").exec().isSuccess) {
                    return@withContext candidate
                }
            }

            val name = displayName?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
            if (!name.isNullOrBlank() && Shell.getShell().isRoot) {
                val qName = shellQuote(name)
                val findCmd = if (fileSize > 0L) {
                    """find /data/media/0 /data/local/tmp -maxdepth 5 -type f -name $qName 2>/dev/null | while IFS= read -r f; do sz=${'$'}(stat -c '%s' "${'$'}f" 2>/dev/null); if [ "${'$'}sz" = "$fileSize" ]; then echo "${'$'}f"; break; fi; done"""
                } else {
                    """find /data/media/0 /data/local/tmp -maxdepth 5 -type f -name $qName 2>/dev/null | head -n 1"""
                }
                val found = Shell.cmd(findCmd).exec().out.firstOrNull()?.trim()
                if (!found.isNullOrBlank()) {
                    return@withContext found
                }
            }
            null
        }.getOrNull()
    }

    suspend fun getStatus(): GadgetStatus = withContext(Dispatchers.IO) {
        runCatching {
            val isRoot = Shell.getShell().isRoot
            if (!isRoot) return@withContext GadgetStatus(hasRoot = false)

            // Batched single-script probe: replaces ~22 sequential su calls with 1 shell exec.
            val probeScript = """
                $DETECT_GADGET_SH
                [ -z "${'$'}GADGET" ] && GADGET="/config/usb_gadget/g1"
                [ -z "${'$'}CFG" ] && CFG="${'$'}GADGET/configs/b.1"
                PHYS_UDCS=${'$'}(ls /sys/class/udc 2>/dev/null | grep -v '^dummy_udc' | head -n 1)
                ACTIVE_UDC=${'$'}(cat "${'$'}GADGET/UDC" 2>/dev/null | head -n 1)
                UDC_NAME="${'$'}ACTIVE_UDC"
                if [ -z "${'$'}UDC_NAME" ] || echo "${'$'}UDC_NAME" | grep -q '^dummy_udc'; then
                    [ -n "${'$'}PHYS_UDCS" ] && UDC_NAME="${'$'}PHYS_UDCS"
                fi
                SPEED=""
                STATE=""
                if [ -n "${'$'}UDC_NAME" ]; then
                    SPEED=${'$'}(cat "/sys/class/udc/${'$'}UDC_NAME/current_speed" 2>/dev/null | head -n 1)
                    STATE=${'$'}(cat "/sys/class/udc/${'$'}UDC_NAME/state" 2>/dev/null | head -n 1)
                fi
                USB_CFG=${'$'}(getprop sys.usb.config 2>/dev/null | head -n 1)
                CFS_READY="no"; [ -d "${'$'}GADGET" ] && CFS_READY="yes"
                if command -v ksud >/dev/null 2>&1 || [ -d /data/adb/ksu ]; then ROOT_MGR="KernelSU"
                elif command -v apd >/dev/null 2>&1 || [ -d /data/adb/ap ]; then ROOT_MGR="APatch"
                elif command -v magisk >/dev/null 2>&1 || [ -d /data/adb/magisk ]; then ROOT_MGR="Magisk"
                else ROOT_MGR="Root"; fi
                FUNC=""
                for f in "${'$'}GADGET"/functions/mass_storage.*; do
                    if [ -d "${'$'}f/lun.0" ]; then FUNC="${'$'}f"; break; fi
                done
                [ -z "${'$'}FUNC" ] && FUNC="${'$'}GADGET/functions/mass_storage.0"
                L0="${'$'}FUNC/lun.0"
                L1="${'$'}FUNC/lun.1"
                M0=${'$'}(cat "${'$'}L0/file" 2>/dev/null | head -n 1)
                S0="0"; [ -n "${'$'}M0" ] && S0=${'$'}(stat -c '%s' "${'$'}M0" 2>/dev/null | head -n 1)
                RO0=${'$'}(cat "${'$'}L0/ro" 2>/dev/null | head -n 1)
                CD0=${'$'}(cat "${'$'}L0/cdrom" 2>/dev/null | head -n 1)
                M1=${'$'}(cat "${'$'}L1/file" 2>/dev/null | head -n 1)
                S1="0"; [ -n "${'$'}M1" ] && S1=${'$'}(stat -c '%s' "${'$'}M1" 2>/dev/null | head -n 1)
                RO1=${'$'}(cat "${'$'}L1/ro" 2>/dev/null | head -n 1)
                CD1=${'$'}(cat "${'$'}L1/cdrom" 2>/dev/null | head -n 1)
                if [ -d "${'$'}L1" ]; then MLUN="yes"
                elif [ -d "${'$'}FUNC" ] && mkdir "${'$'}L1" 2>/dev/null; then
                    MLUN="yes"
                    rmdir "${'$'}L1" 2>/dev/null || true
                elif [ ! -d "${'$'}FUNC" ] && [ -d "${'$'}GADGET/functions" ]; then MLUN="maybe"
                else MLUN="no"; fi
                ADB="no"; ls -l "${'$'}CFG/" 2>/dev/null | grep -q 'ffs.adb' && ADB="yes"
                SELIN=${'$'}(getenforce 2>/dev/null | head -n 1)
                KERN=${'$'}(uname -r 2>/dev/null | head -n 1)
                echo "GADGET=${'$'}GADGET"
                echo "ACTIVE_UDC=${'$'}ACTIVE_UDC"
                echo "UDC_NAME=${'$'}UDC_NAME"
                echo "SPEED=${'$'}SPEED"
                echo "STATE=${'$'}STATE"
                echo "USB_CFG=${'$'}USB_CFG"
                echo "CFS_READY=${'$'}CFS_READY"
                echo "ROOT_MGR=${'$'}ROOT_MGR"
                echo "M0=${'$'}M0"
                echo "S0=${'$'}S0"
                echo "RO0=${'$'}RO0"
                echo "CD0=${'$'}CD0"
                echo "M1=${'$'}M1"
                echo "S1=${'$'}S1"
                echo "RO1=${'$'}RO1"
                echo "CD1=${'$'}CD1"
                echo "MLUN=${'$'}MLUN"
                echo "ADB=${'$'}ADB"
                echo "SELIN=${'$'}SELIN"
                echo "KERN=${'$'}KERN"
            """.trimIndent()

            val kv = LinkedHashMap<String, String>()
            Shell.cmd(probeScript).exec().out.forEach { line ->
                val idx = line.indexOf('=')
                if (idx > 0) kv[line.substring(0, idx).trim()] = line.substring(idx + 1).trim()
            }

            val activeUdc = kv["ACTIVE_UDC"].orEmpty()
            GadgetStatus(
                hasRoot = true,
                rootManager = kv["ROOT_MGR"].orEmpty().ifBlank { "Root" },
                gadgetPath = kv["GADGET"].orEmpty().ifBlank { "/config/usb_gadget/g1" },
                udcName = kv["UDC_NAME"].orEmpty(),
                usbLinkSpeed = kv["SPEED"].orEmpty(),
                usbLinkState = kv["STATE"].orEmpty(),
                activeUsbConfig = kv["USB_CFG"].orEmpty(),
                configFsReady = kv["CFS_READY"] == "yes",
                isUdcBound = activeUdc.isNotEmpty(),
                multiLunSupported = kv["MLUN"] == "yes" || kv["MLUN"] == "maybe",
                mountedFile = kv["M0"].orEmpty(),
                mountedSizeBytes = kv["S0"]?.toLongOrNull() ?: 0L,
                isReadOnly = kv["RO0"] != "0",
                isCdrom = kv["CD0"] == "1",
                secondaryMountedFile = kv["M1"].orEmpty(),
                secondaryMountedSizeBytes = kv["S1"]?.toLongOrNull() ?: 0L,
                secondaryIsReadOnly = kv["RO1"] != "0",
                secondaryIsCdrom = kv["CD1"] == "1",
                adbBound = kv["ADB"] == "yes",
                selinuxMode = kv["SELIN"].orEmpty().ifBlank { "Unknown" },
                kernelVersion = kv["KERN"].orEmpty()
            )
        }.getOrElse { GadgetStatus(hasRoot = false) }
    }

    suspend fun scanImages(
        directories: List<String>,
        pinnedFiles: List<String> = emptyList(),
        hiddenFiles: List<String> = emptyList()
    ): List<ImageFile> = withContext(Dispatchers.IO) {
        runCatching {
            if (!Shell.getShell().isRoot) return@withContext emptyList()
            val hiddenSet = hiddenFiles.map { resolveDirectPath(it) }.toSet()
            val pinnedSet = pinnedFiles.map { resolveDirectPath(it) }.toSet()

            val found = LinkedHashMap<String, ImageFile>()

            val resolvedDirs = directories.map { resolveDirectPath(it) }.distinct()
            val quotedDirs = resolvedDirs.joinToString(" ") { shellQuote(it) }
            if (quotedDirs.isNotBlank()) {
                val cmd = """
                    find $quotedDirs -maxdepth 3 -not -path '*/.*' -type f \( -iname '*.iso' -o -iname '*.img' -o -iname '*.img.xz' -o -iname '*.img.gz' -o -iname '*.img.zst' -o -iname '*.iso.xz' -o -iname '*.iso.gz' -o -iname '*.iso.zst' \) 2>/dev/null | while IFS= read -r f; do
                        info=${'$'}(stat -c '%s|%b' "${'$'}f" 2>/dev/null || echo '0|0')
                        printf '%s|%s\n' "${'$'}info" "${'$'}f"
                    done | sort -t'|' -k3
                """.trimIndent()
                Shell.cmd(cmd).exec().out.forEach { line ->
                    val parts = line.split("|", limit = 3)
                    if (parts.size == 3) {
                        val size = parts[0].toLongOrNull() ?: 0L
                        val blocks = parts[1].toLongOrNull() ?: 0L
                        val actual = if (blocks > 0L) (blocks * 512L).coerceAtMost(size) else size
                        val path = parts[2].trim()
                        if (path.isNotBlank() && !hiddenSet.contains(path)) {
                            val parentDir = path.substringBeforeLast('/', "")
                            found[path] = ImageFile(
                                path = path,
                                name = path.substringAfterLast('/'),
                                sizeBytes = size,
                                folderLabel = friendlyFolderName(parentDir),
                                isPinned = pinnedSet.contains(path),
                                actualDiskBytes = actual
                            )
                        }
                    }
                }
            }

            pinnedSet.forEach { path ->
                if (!found.containsKey(path) && !hiddenSet.contains(path)) {
                    val qPath = shellQuote(path)
                    val out = Shell.cmd("[ -f $qPath ] && stat -c '%s|%b' $qPath 2>/dev/null").exec().out.firstOrNull()?.trim().orEmpty()
                    val parts = out.split("|")
                    val size = parts.getOrNull(0)?.toLongOrNull()
                    val blocks = parts.getOrNull(1)?.toLongOrNull() ?: 0L
                    if (size != null && size >= 0L) {
                        val actual = if (blocks > 0L) (blocks * 512L).coerceAtMost(size) else size
                        val parentDir = path.substringBeforeLast('/', "")
                        found[path] = ImageFile(
                            path = path,
                            name = path.substringAfterLast('/'),
                            sizeBytes = size,
                            folderLabel = friendlyFolderName(parentDir),
                            isPinned = true,
                            actualDiskBytes = actual
                        )
                    }
                }
            }

            found.values.toList()
        }.getOrDefault(emptyList())
    }

    suspend fun countImagesInDir(dir: String): Int = withContext(Dispatchers.IO) {
        runCatching {
            if (!Shell.getShell().isRoot) return@withContext 0
            val qDir = shellQuote(resolveDirectPath(dir))
            val out = Shell.cmd(
                "find $qDir -maxdepth 3 -not -path '*/.*' -type f \\( -iname '*.iso' -o -iname '*.img' -o -iname '*.img.xz' -o -iname '*.img.gz' -o -iname '*.img.zst' -o -iname '*.iso.xz' -o -iname '*.iso.gz' -o -iname '*.iso.zst' \\) 2>/dev/null | wc -l"
            ).exec().out.firstOrNull()?.trim()?.toIntOrNull()
            out ?: 0
        }.getOrDefault(0)
    }

    suspend fun computeSha256(path: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            if (!Shell.getShell().isRoot) return@withContext null
            val qPath = shellQuote(resolveDirectPath(path))
            val out = Shell.cmd("sha256sum $qPath 2>/dev/null").exec().out.firstOrNull().orEmpty().trim()
            val hash = out.split(Regex("\\s+")).firstOrNull()?.trim()
            hash?.takeIf { it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F' } }
        }.getOrNull()
    }

    suspend fun renameImageFile(
        oldPath: String,
        newNameInput: String,
        isCurrentlyMounted: Boolean,
        context: Context? = null
    ): ActionResult = withContext(Dispatchers.IO) {
        val ts = nowTs()
        val entries = mutableListOf<LogEntry>()
        if (isCurrentlyMounted) {
            return@withContext ActionResult(false, "Unmount this drive before renaming it.")
        }
        val cleanInput = newNameInput.trim()
        if (cleanInput.isEmpty() || cleanInput.contains('/') || cleanInput.contains('\\') || cleanInput.contains("..")) {
            return@withContext ActionResult(false, "Enter a valid filename without slashes or '..'.")
        }
        return@withContext runCatching {
            val resolvedOld = resolveDirectPath(oldPath)
            val parentDir = resolvedOld.substringBeforeLast('/')
            val oldName = resolvedOld.substringAfterLast('/')
            val oldExt = when {
                oldName.endsWith(".img.xz", ignoreCase = true) -> ".img.xz"
                oldName.endsWith(".img.gz", ignoreCase = true) -> ".img.gz"
                oldName.endsWith(".img.zst", ignoreCase = true) -> ".img.zst"
                oldName.endsWith(".iso.xz", ignoreCase = true) -> ".iso.xz"
                oldName.endsWith(".iso.gz", ignoreCase = true) -> ".iso.gz"
                oldName.endsWith(".iso.zst", ignoreCase = true) -> ".iso.zst"
                oldName.endsWith(".iso", ignoreCase = true) -> ".iso"
                oldName.endsWith(".img", ignoreCase = true) -> ".img"
                else -> ""
            }
            val finalName = if (oldExt.isNotEmpty()) {
                sanitizeOutputFileName(cleanInput, oldExt, oldName.dropLast(oldExt.length).ifBlank { "pocketboot" })
            } else {
                cleanInput.replace(Regex("[\\x00-\\x1F:*?\"<>|]"), "").trim().trim('.')
            }
            if (finalName.isBlank()) {
                return@withContext ActionResult(false, "Enter a valid filename.")
            }
            val newPath = "$parentDir/$finalName"
            if (newPath == resolvedOld) {
                return@withContext ActionResult(true, "Filename unchanged.", createdPath = newPath)
            }
            val qOld = shellQuote(resolvedOld)
            val qNew = shellQuote(newPath)
            val isCaseOnly = oldName.equals(finalName, ignoreCase = true) && oldName != finalName
            val res = if (isCaseOnly) {
                val tmpPath = "$parentDir/.pb_ren_${System.nanoTime()}"
                val qTmp = shellQuote(tmpPath)
                Shell.cmd("mv $qOld $qTmp 2>&1 && (mv $qTmp $qNew 2>&1 || (mv $qTmp $qOld 2>/dev/null; exit 1))").exec()
            } else {
                val exists = Shell.cmd("[ -e $qNew ] && echo yes || echo no").exec().out.firstOrNull()?.trim() == "yes"
                if (exists) {
                    return@withContext ActionResult(false, "A file named $finalName already exists in this folder.")
                }
                Shell.cmd("mv $qOld $qNew 2>&1").exec()
            }
            if (res.isSuccess) {
                IsoInspector.invalidate(resolvedOld)
                IsoInspector.invalidate(newPath)
                if (context != null) {
                    val oldPub = resolvedOld.replaceFirst("/data/media/0", "/storage/emulated/0")
                    val newPub = newPath.replaceFirst("/data/media/0", "/storage/emulated/0")
                    runCatching {
                        MediaScannerConnection.scanFile(context.applicationContext, arrayOf(oldPub, newPub), null, null)
                    }
                }
                entries.add(LogEntry(ts, "rename", "Renamed $oldName -> $finalName", false))
                ActionResult(true, "Renamed to $finalName.", createdPath = newPath, entries = entries)
            } else {
                val err = (res.out + res.err).joinToString(" ").ifBlank { "Permission denied" }
                entries.add(LogEntry(ts, "rename", "Failed to rename: $err", true))
                ActionResult(false, "Could not rename file: $err", entries = entries)
            }
        }.getOrElse { e ->
            entries.add(LogEntry(ts, "rename", "Exception: ${e.message}", true))
            ActionResult(false, "Rename failed: ${e.message}", entries = entries)
        }
    }

    fun sanitizeOutputFileName(raw: String, requiredExt: String, fallbackBase: String = "pocketboot"): String {
        val ext = if (requiredExt.startsWith(".")) requiredExt else ".$requiredExt"
        val stripped = raw
            .replace('\\', '/')
            .substringAfterLast('/')
            .replace("..", "")
            .replace(Regex("[\\x00-\\x1F:*?\"<>|\$`();&]"), "")
            .trim()
            .trim('.')
        val base = stripped.ifBlank { fallbackBase }
        return if (base.endsWith(ext, ignoreCase = true)) base else "$base$ext"
    }

    suspend fun fileExistsInDir(dir: String, fileName: String): Boolean = withContext(Dispatchers.IO) {
        val safeDir = resolveDirectPath(dir).trimEnd('/')
        if (safeDir.isBlank() || fileName.isBlank()) return@withContext false
        val full = "$safeDir/$fileName"
        runCatching { File(full).exists() }.getOrDefault(false) ||
            Shell.cmd("[ -e ${shellQuote(full)} ]").exec().isSuccess
    }

    suspend fun deleteImageFile(path: String, mountedLun: Int? = null, context: Context? = null): ActionResult = withContext(Dispatchers.IO) {
        val ts = nowTs()
        val entries = mutableListOf<LogEntry>()
        runCatching {
            val resolved = resolveDirectPath(path)
            val actualLun = mountedLun ?: getStatus().mountedLunFor(resolved)
            if (actualLun != null) {
                val unmountRes = unmountImage(actualLun)
                entries.addAll(unmountRes.entries)
                if (!unmountRes.success || getStatus().mountedLunFor(resolved) != null) {
                    return@withContext ActionResult(false, "Could not unmount ${resolved.substringAfterLast('/')} before deleting.", entries = entries)
                }
            }
            val qPath = shellQuote(resolved)
            val res = Shell.cmd("rm -f $qPath 2>&1").exec()
            val fileName = resolved.substringAfterLast('/')
            if (res.isSuccess) {
                IsoInspector.invalidate(resolved)
                if (context != null) {
                    val pub = resolved.replaceFirst("/data/media/0", "/storage/emulated/0")
                    runCatching {
                        MediaScannerConnection.scanFile(context.applicationContext, arrayOf(pub), null, null)
                    }
                }
                entries.add(LogEntry(ts, "delete", "Deleted $resolved", false))
                ActionResult(true, "Deleted $fileName from phone.", entries = entries)
            } else {
                val err = (res.out + res.err).joinToString(" ").ifBlank { "Permission denied" }
                entries.add(LogEntry(ts, "delete", "Failed to delete $fileName: $err", true))
                ActionResult(false, "Could not delete $fileName: $err", entries = entries)
            }
        }.getOrElse { e ->
            entries.add(LogEntry(ts, "delete", "Exception: ${e.message}", true))
            ActionResult(false, "Delete failed: ${e.message}", entries = entries)
        }
    }

    fun setUsbPowerControl(alwaysOn: Boolean) {
        val value = if (alwaysOn) "on" else "auto"
        val script = """
            for p in \
                /sys/bus/platform/devices/*dwc3*/power/control \
                /sys/bus/platform/devices/*ssusb*/power/control \
                /sys/bus/platform/devices/*mtu3*/power/control \
                /sys/bus/platform/devices/*musb*/power/control \
                /sys/class/udc/*/device/power/control; do
                [ -f "${'$'}p" ] && echo $value > "${'$'}p" 2>/dev/null || true
            done
        """.trimIndent()
        runCatching { Shell.cmd(script).exec() }
    }

    /**
     * Called by UsbKeepAliveService every 3 seconds AND immediately on USB plug-in.
     * Fixes Samsung/Qualcomm msm-dwc3 hot-plug failure when mounting BEFORE connecting USB:
     * 1. Removes the PD_DRP false-positive block (PC USB-C ports advertise USB_PD_DRP!).
     * 2. Detects cable attach reliably via power_supply + Android BatteryManager plug hint.
     * 3. Stage 1: Soft UDC bounce + soft_connect kick.
     * 4. Stage 2 (if still not configured after soft bounce): Performs a full 1.5s USB PHY wake
     *    pulse (temporarily restoring sys.usb.configfs=1 + mtp so msm-dwc3 / usb_notify exits
     *    idle/charging-only state, then immediately re-locking configfs=0 and re-binding LUN 0 & LUN 1).
     */
    fun watchdogTick(keepAdb: Boolean, allowHotPlugBounce: Boolean = false, androidPluggedHint: Boolean = false): WatchdogTickResult {
        if (ejectRequested.get()) return WatchdogTickResult(hasMountedLun = false)
        // Skip tick quietly if a mount/unmount operation is actively mutating ConfigFS.
        if (!gadgetMutex.tryLock()) return WatchdogTickResult(hasMountedLun = true)
        return try { runCatching {
            val adbRebind = if (keepAdb) """if [ -d "${'$'}GADGET/functions/ffs.adb" ] && [ "${'$'}(getprop sys.usb.ffs.ready 2>/dev/null)" = "1" ]; then [ ! -e "${'$'}CFG/f2" ] && ln -s "${'$'}GADGET/functions/ffs.adb" "${'$'}CFG/f2" 2>/dev/null || true; fi""" else ""
            val bounceFlag = if (allowHotPlugBounce) "1" else "0"; val hintFlag = if (androidPluggedHint) "1" else "0"
            val script = """
                $DETECT_GADGET_SH
                if [ -z "${'$'}GADGET" ] || [ -z "${'$'}CFG" ]; then echo "NONE"; exit 0; fi
                ACTIVE_FUNC=""
                for existing in "${'$'}GADGET"/functions/mass_storage.*; do if [ -d "${'$'}existing/lun.0" ]; then ACTIVE_FUNC="${'$'}existing"; break; fi; done
                if [ -z "${'$'}ACTIVE_FUNC" ]; then echo "NONE"; exit 0; fi
                F0=${'$'}(cat "${'$'}ACTIVE_FUNC/lun.0/file" 2>/dev/null); RO0=${'$'}(cat "${'$'}ACTIVE_FUNC/lun.0/ro" 2>/dev/null); CD0=${'$'}(cat "${'$'}ACTIVE_FUNC/lun.0/cdrom" 2>/dev/null)
                F1=${'$'}(cat "${'$'}ACTIVE_FUNC/lun.1/file" 2>/dev/null); RO1=${'$'}(cat "${'$'}ACTIVE_FUNC/lun.1/ro" 2>/dev/null); CD1=${'$'}(cat "${'$'}ACTIVE_FUNC/lun.1/cdrom" 2>/dev/null)
                if [ -z "${'$'}F0" ] && [ -z "${'$'}F1" ]; then echo "NONE"; exit 0; fi
                UDC=${'$'}(ls /sys/class/udc 2>/dev/null | grep -v '^dummy_udc' | head -n 1)
                CUR_UDC=${'$'}(cat "${'$'}GADGET/UDC" 2>/dev/null); STATE=""
                [ -n "${'$'}UDC" ] && STATE=${'$'}(cat "/sys/class/udc/${'$'}UDC/state" 2>/dev/null)
                VBUS=$hintFlag; IS_WALL_BRICK=0
                for ps in /sys/class/power_supply/*usb* /sys/class/power_supply/pc_port /sys/class/power_supply/otg /sys/class/power_supply/ac; do
                    [ -d "${'$'}ps" ] || continue
                    ONL=${'$'}(cat "${'$'}ps/online" 2>/dev/null); PRES=${'$'}(cat "${'$'}ps/present" 2>/dev/null); PTYPE=${'$'}(cat "${'$'}ps/type" 2>/dev/null); REAL_TYPE=${'$'}(cat "${'$'}ps/real_type" 2>/dev/null)
                    if [ "${'$'}ONL" = "1" ] || [ "${'$'}PRES" = "1" ]; then
                        VBUS=1
                        case "${'$'}REAL_TYPE" in USB_DCP|DCP|HVDCP|HVDCP_3|AFC|PE|QC*|USB_PD_PPS|PD_PPS|PPS|USB_FLOAT) IS_WALL_BRICK=1 ;; esac
                        case "${'$'}PTYPE" in USB_DCP|Mains) [ -z "${'$'}REAL_TYPE" ] && IS_WALL_BRICK=1 ;; esac
                    fi
                done
                if [ "${'$'}VBUS" = "0" ]; then [ "${'$'}(cat /sys/class/power_supply/battery/status 2>/dev/null)" = "Charging" ] && VBUS=1; fi
                RECOVERED=0; BOUNCED=0
                rebind_gadget_clean() {
                    for p in /sys/bus/platform/devices/*dwc3*/power/control /sys/bus/platform/devices/*ssusb*/power/control /sys/bus/platform/devices/*mtu3*/power/control /sys/bus/platform/devices/*musb*/power/control /sys/class/udc/*/device/power/control; do [ -f "${'$'}p" ] && echo on > "${'$'}p" 2>/dev/null || true; done
                    echo "" > "${'$'}GADGET/UDC" 2>/dev/null; rm -f "${'$'}CFG"/f* 2>/dev/null
                    if [ -n "${'$'}F0" ]; then echo "" > "${'$'}ACTIVE_FUNC/lun.0/file" 2>/dev/null; echo 1 > "${'$'}ACTIVE_FUNC/lun.0/removable" 2>/dev/null; [ -n "${'$'}RO0" ] && echo "${'$'}RO0" > "${'$'}ACTIVE_FUNC/lun.0/ro" 2>/dev/null; [ -n "${'$'}CD0" ] && echo "${'$'}CD0" > "${'$'}ACTIVE_FUNC/lun.0/cdrom" 2>/dev/null; [ -f "${'$'}ACTIVE_FUNC/lun.0/nofua" ] && echo 1 > "${'$'}ACTIVE_FUNC/lun.0/nofua" 2>/dev/null; echo "${'$'}F0" > "${'$'}ACTIVE_FUNC/lun.0/file" 2>/dev/null; fi
                    if [ -n "${'$'}F1" ] && [ -d "${'$'}ACTIVE_FUNC/lun.1" ]; then echo "" > "${'$'}ACTIVE_FUNC/lun.1/file" 2>/dev/null; echo 1 > "${'$'}ACTIVE_FUNC/lun.1/removable" 2>/dev/null; [ -n "${'$'}RO1" ] && echo "${'$'}RO1" > "${'$'}ACTIVE_FUNC/lun.1/ro" 2>/dev/null; [ -n "${'$'}CD1" ] && echo "${'$'}CD1" > "${'$'}ACTIVE_FUNC/lun.1/cdrom" 2>/dev/null; [ -f "${'$'}ACTIVE_FUNC/lun.1/nofua" ] && echo 1 > "${'$'}ACTIVE_FUNC/lun.1/nofua" 2>/dev/null; echo "${'$'}F1" > "${'$'}ACTIVE_FUNC/lun.1/file" 2>/dev/null; fi
                    ln -s "${'$'}ACTIVE_FUNC" "${'$'}CFG/f1" 2>/dev/null || true; $adbRebind
                    if ! echo "${'$'}UDC" > "${'$'}GADGET/UDC" 2>/dev/null; then if [ -e "${'$'}CFG/f2" ]; then rm -f "${'$'}CFG/f2" 2>/dev/null || true; echo "${'$'}UDC" > "${'$'}GADGET/UDC" 2>/dev/null; fi; fi
                }
                if [ -z "${'$'}CUR_UDC" ] && [ -n "${'$'}UDC" ]; then
                    setprop sys.usb.configfs 0 2>/dev/null || true; rebind_gadget_clean; [ -n "${'$'}(cat "${'$'}GADGET/UDC" 2>/dev/null)" ] && RECOVERED=1
                elif [ "$bounceFlag" = "1" ] && [ -n "${'$'}UDC" ] && [ "${'$'}VBUS" = "1" ] && [ "${'$'}IS_WALL_BRICK" = "0" ] && [ "${'$'}STATE" != "configured" ]; then
                    echo "" > "${'$'}GADGET/UDC" 2>/dev/null; rm -f "${'$'}CFG"/f* 2>/dev/null
                    for p in /sys/bus/platform/devices/*dwc3*/power/control /sys/bus/platform/devices/*ssusb*/power/control /sys/bus/platform/devices/*mtu3*/power/control /sys/bus/platform/devices/*musb*/power/control /sys/class/udc/*/device/power/control; do [ -f "${'$'}p" ] && echo auto > "${'$'}p" 2>/dev/null || true; done
                    sleep 0.12
                    WAKE_CFG=""; [ -f "$STATE_FILE" ] && WAKE_CFG=${'$'}(cat "$STATE_FILE" 2>/dev/null)
                    if [ -z "${'$'}WAKE_CFG" ] || [ "${'$'}WAKE_CFG" = "none" ]; then WAKE_CFG=${'$'}(getprop persist.sys.usb.config 2>/dev/null); fi
                    if [ -z "${'$'}WAKE_CFG" ] || [ "${'$'}WAKE_CFG" = "none" ]; then WAKE_CFG="mtp,adb"; fi
                    setprop sys.usb.configfs 1 2>/dev/null || true; setprop sys.usb.config "${'$'}WAKE_CFG" 2>/dev/null || true; svc usb setFunctions mtp 2>/dev/null || true
                    W=0; while [ "${'$'}W" -lt 20 ]; do sleep 0.12; UST=${'$'}(getprop sys.usb.state 2>/dev/null); UDC_ST=${'$'}(cat "/sys/class/udc/${'$'}UDC/state" 2>/dev/null); if [ "${'$'}UDC_ST" = "configured" ] || ([ -n "${'$'}UST" ] && [ "${'$'}UST" != "none" ]); then break; fi; W=${'$'}((W + 1)); done
                    sleep 0.25; setprop sys.usb.config none 2>/dev/null || true
                    W=0; while [ "${'$'}W" -lt 18 ]; do sleep 0.1; UST=${'$'}(getprop sys.usb.state 2>/dev/null); [ "${'$'}UST" = "none" ] || [ -z "${'$'}UST" ] && break; W=${'$'}((W + 1)); done
                    setprop sys.usb.configfs 0 2>/dev/null || true; rebind_gadget_clean
                    W=0; while [ "${'$'}W" -lt 10 ]; do sleep 0.12; STATE=${'$'}(cat "/sys/class/udc/${'$'}UDC/state" 2>/dev/null); [ "${'$'}STATE" = "configured" ] && break; W=${'$'}((W + 1)); done
                    BOUNCED=1
                fi
                [ -n "${'$'}UDC" ] && [ -z "${'$'}STATE" ] && STATE=${'$'}(cat "/sys/class/udc/${'$'}UDC/state" 2>/dev/null)
                PRIMARY=${'$'}{F0##*/}; [ -z "${'$'}PRIMARY" ] && PRIMARY=${'$'}{F1##*/}
                echo "OK|${'$'}RECOVERED|${'$'}BOUNCED|${'$'}VBUS|${'$'}UDC|${'$'}STATE|${'$'}PRIMARY"
            """.trimIndent()
            val out = runIndependentRootScript(script).trim()
            if (!out.startsWith("OK|")) WatchdogTickResult(hasMountedLun = false) else {
                val parts = out.split("|")
                WatchdogTickResult(true, parts.getOrNull(1) == "1", parts.getOrNull(2) == "1", parts.getOrNull(3) == "1", parts.getOrNull(4).orEmpty(), parts.getOrNull(5).orEmpty(), parts.getOrNull(6).orEmpty())
            }
        }.getOrDefault(WatchdogTickResult(hasMountedLun = false)) } finally {
            gadgetMutex.unlock()
        }
    }

    suspend fun forceUsbReconnect(keepAdb: Boolean): ActionResult = withContext(Dispatchers.IO) {
        val ts = nowTs()
        val entries = mutableListOf<LogEntry>()
        val tick = watchdogTick(
            keepAdb = keepAdb,
            allowHotPlugBounce = true,
            androidPluggedHint = true
        )
        if (!tick.hasMountedLun) {
            return@withContext ActionResult(false, "No drive currently mounted to reconnect.", entries = entries)
        }
        val configured = tick.linkState.equals("configured", ignoreCase = true)
        val msg = if (configured) {
            "USB link re-enumerated and connected to PC."
        } else {
            "USB controller bounced (${tick.linkState.ifBlank { "waiting for PC" }})."
        }
        entries.add(LogEntry(ts, "reconnect", msg))
        ActionResult(true, msg, entries = entries)
    }

    suspend fun readUsbActivitySample(): UsbActivitySample = withContext(Dispatchers.IO) {
        if (ejectRequested.get()) return@withContext UsbActivitySample()
        runCatching {
            val script = """
                UDC=${'$'}(ls /sys/class/udc 2>/dev/null | grep -v '^dummy_udc' | head -n 1); ST=""; SPD=""
                if [ -n "${'$'}UDC" ]; then ST=${'$'}(cat "/sys/class/udc/${'$'}UDC/state" 2>/dev/null); SPD=${'$'}(cat "/sys/class/udc/${'$'}UDC/current_speed" 2>/dev/null); fi
                RW_CHARS=0; RW_BYTES=0; ACTIVE=0; CPU_TICKS=0; PIDS=""
                for cf in /proc/[0-9]*/comm; do
                    [ -r "${'$'}cf" ] || continue
                    read -r cname < "${'$'}cf" 2>/dev/null || continue
                    case "${'$'}cname" in
                        file-storage*|f_mass_storage*)
                            p="${'$'}{cf#/proc/}"; p="${'$'}{p%/comm}"
                            PIDS="${'$'}PIDS ${'$'}p"
                            ;;
                    esac
                done
                if [ -z "${'$'}PIDS" ]; then
                    PIDS=${'$'}(pidof file-storage 2>/dev/null || true)
                fi
                for pid in ${'$'}PIDS; do
                    [ -r "/proc/${'$'}pid/status" ] || continue
                    PSTATE=""
                    while IFS= read -r st_line; do
                        case "${'$'}st_line" in
                            State:*) set -- ${'$'}st_line; PSTATE="${'$'}2"; break ;;
                        esac
                    done < "/proc/${'$'}pid/status" 2>/dev/null
                    if [ "${'$'}PSTATE" = "R" ] || [ "${'$'}PSTATE" = "D" ]; then ACTIVE=1; fi
                    if [ -r "/proc/${'$'}pid/stat" ]; then
                        read -r stat_raw < "/proc/${'$'}pid/stat" 2>/dev/null || stat_raw=""
                        rest="${'$'}{stat_raw##*) }"
                        if [ -n "${'$'}rest" ] && [ "${'$'}rest" != "${'$'}stat_raw" ]; then
                            set -- ${'$'}rest
                            # After "(comm) ", field 12=utime, field 13=stime
                            ut="${'$'}{12:-0}"; st="${'$'}{13:-0}"
                            case "${'$'}ut" in ''|*[!0-9]*) ut=0 ;; esac
                            case "${'$'}st" in ''|*[!0-9]*) st=0 ;; esac
                            CPU_TICKS=${'$'}((CPU_TICKS + ut + st))
                        fi
                    fi
                    if [ -r "/proc/${'$'}pid/io" ]; then
                        while IFS= read -r io_line; do
                            case "${'$'}io_line" in
                                rchar:*|wchar:*)
                                    set -- ${'$'}io_line
                                    case "${'$'}2" in ''|*[!0-9]*) ;; *) RW_CHARS=${'$'}((RW_CHARS + ${'$'}2)) ;; esac
                                    ;;
                                read_bytes:*|write_bytes:*)
                                    set -- ${'$'}io_line
                                    case "${'$'}2" in ''|*[!0-9]*) ;; *) RW_BYTES=${'$'}((RW_BYTES + ${'$'}2)) ;; esac
                                    ;;
                            esac
                        done < "/proc/${'$'}pid/io" 2>/dev/null
                    fi
                done
                IO_BYTES="${'$'}RW_CHARS"
                if [ "${'$'}IO_BYTES" -le 0 ]; then IO_BYTES="${'$'}RW_BYTES"; fi
                IRQ_TOTAL=0
                if [ -r /proc/interrupts ]; then
                    while IFS= read -r irql; do
                        case "${'$'}irql" in
                            *dwc3*|*ssusb*|*mtu3*|*musb*|*xhci-hcd*|*a600000*)
                                set -- ${'$'}irql
                                shift 2>/dev/null || continue
                                for tok in "${'$'}@"; do
                                    case "${'$'}tok" in
                                        ''|*[!0-9]*) break ;;
                                        *) IRQ_TOTAL=${'$'}((IRQ_TOTAL + tok)) ;;
                                    esac
                                done
                                ;;
                        esac
                    done < /proc/interrupts 2>/dev/null
                fi
                echo "OK|${'$'}ST|${'$'}SPD|${'$'}IO_BYTES|${'$'}ACTIVE|${'$'}CPU_TICKS|${'$'}IRQ_TOTAL"
            """.trimIndent()
            val outLines = Shell.cmd(script).exec().out
            val raw = (outLines.lastOrNull { it.startsWith("OK|") || it == "NONE" } ?: outLines.lastOrNull().orEmpty()).trim()
            if (!raw.startsWith("OK|")) return@runCatching UsbActivitySample()
            val parts = raw.split("|")
            UsbActivitySample(
                linkState = parts.getOrNull(1).orEmpty(),
                speed = parts.getOrNull(2).orEmpty(),
                ioBytesTotal = parts.getOrNull(3)?.toLongOrNull() ?: 0L,
                kernelReadingActive = parts.getOrNull(4) == "1",
                threadCpuTicks = parts.getOrNull(5)?.toLongOrNull() ?: 0L,
                usbIrqCount = parts.getOrNull(6)?.toLongOrNull() ?: 0L
            )
        }.getOrDefault(UsbActivitySample())
    }

    suspend fun mountImage(
        path: String,
        requestedMode: MountMode,
        settings: AppSettings,
        lunIndex: Int = 0
    ): ActionResult = withContext(Dispatchers.IO) { gadgetMutex.withLock {
        clearAbortWatchdog()
        val ts = nowTs()
        val entries = mutableListOf<LogEntry>()
        return@withContext runCatching {
            val img = resolveDirectPath(path)
            if (IsoInspector.isCompressedImageName(img.substringAfterLast('/'))) {
                return@withContext ActionResult(
                    false,
                    "Compressed images (.xz / .gz / .zst) cannot be mounted directly to a PC. Extract it first or stream-flash it to a USB-C OTG pen drive.",
                    entries = entries
                )
            }
            val mode = requestedMode.resolveForFile(img, settings.fileModes)
            val qImg = shellQuote(img)
            val targetLun = if (lunIndex == 1) 1 else 0
            val biosCompatBlock = if (settings.usbBiosCompatProfile) {
                "[ -w \"\$TARGET_LUN/inquiry_string\" ] && printf 'Generic Flash Disk      1.00' > \"\$TARGET_LUN/inquiry_string\" 2>/dev/null || true"
            } else ""

            val selinuxBlock = if (settings.autoPatchSelinux) {
                """
                PB_IMG_CTX=""
                if command -v ls >/dev/null 2>&1; then
                    PB_RAW_Z=${'$'}(ls -Z $qImg 2>/dev/null | awk '{print ${'$'}1}')
                    PB_IMG_CTX=${'$'}(printf '%s' "${'$'}PB_RAW_Z" | awk -F: '{print ${'$'}3}' | tr -cd 'a-zA-Z0-9_')
                fi
                pb_patch_ctx() {
                    TCTX="${'$'}1"
                    [ -z "${'$'}TCTX" ] && return 0
                    if command -v magiskpolicy >/dev/null 2>&1; then
                        magiskpolicy --live "allow kernel ${'$'}TCTX file { read write open getattr }" 2>/dev/null || true
                    elif command -v ksud >/dev/null 2>&1; then
                        ksud sepolicy patch "allow kernel ${'$'}TCTX file { read write open getattr }" 2>/dev/null || true
                    elif command -v apd >/dev/null 2>&1; then
                        apd sepolicy patch "allow kernel ${'$'}TCTX file { read write open getattr }" 2>/dev/null || true
                    fi
                }
                pb_patch_ctx "media_rw_data_file"
                if [ -n "${'$'}PB_IMG_CTX" ] && [ "${'$'}PB_IMG_CTX" != "media_rw_data_file" ]; then
                    pb_patch_ctx "${'$'}PB_IMG_CTX"
                    echo "LOG|permissions|Applied SELinux policy for target context (${'$'}PB_IMG_CTX)"
                else
                    echo "LOG|permissions|Applied SELinux file access policy"
                fi
                """.trimIndent()
            } else {
                """echo "LOG|permissions|Auto-fix file permissions disabled in settings""""
            }

            val adbBlock = if (settings.keepAdbActive) {
                """
                if [ -d "${'$'}GADGET/functions/ffs.adb" ]; then
                    start adbd 2>/dev/null || true
                    ADB_WAIT=0
                    while [ "${'$'}(getprop sys.usb.ffs.ready 2>/dev/null)" != "1" ] && [ "${'$'}ADB_WAIT" -lt 15 ]; do
                        sleep 0.1
                        ADB_WAIT=${'$'}((ADB_WAIT + 1))
                    done
                    if [ "${'$'}(getprop sys.usb.ffs.ready 2>/dev/null)" = "1" ]; then
                        ln -s "${'$'}GADGET/functions/ffs.adb" "${'$'}CFG/f2" 2>/dev/null
                        echo "LOG|usb|Enabled USB Debugging alongside virtual drive"
                    else
                        echo "LOG|usb|adbd endpoints not ready; mounting virtual drive only"
                    fi
                else
                    echo "LOG|usb|USB Debugging interface unavailable; mounted drive only"
                fi
                """.trimIndent()
            } else {
                """echo "LOG|usb|Linked virtual drive function""""
            }

            val script = """
                set +e
                pb_mount() {
                    if [ ! -f $qImg ] || [ ! -s $qImg ]; then
                        printf 'ERR|file|File not found or empty: %s\n' $qImg
                        return 1
                    fi

                    $DETECT_GADGET_SH
                    if [ -z "${'$'}GADGET" ] || [ -z "${'$'}CFG" ]; then
                        echo "ERR|usb|ConfigFS USB gadget not found on this device"
                        return 1
                    fi

                    UDC=${'$'}(ls /sys/class/udc 2>/dev/null | grep -v '^dummy_udc' | head -n 1)
                    if [ -z "${'$'}UDC" ]; then
                        echo "ERR|usb|No physical USB-C controller found"
                        return 1
                    fi

                    # Snapshot existing LUN 0 / LUN 1 state so we can restore an intact slot if mounting fails
                    SNAP_FUNC=""
                    for existing in "${'$'}GADGET"/functions/mass_storage.*; do
                        if [ -d "${'$'}existing/lun.0" ]; then SNAP_FUNC="${'$'}existing"; break; fi
                    done
                    SNAP_L0=""; SNAP_RO0=""; SNAP_CD0=""
                    SNAP_L1=""; SNAP_RO1=""; SNAP_CD1=""
                    if [ -n "${'$'}SNAP_FUNC" ]; then
                        SNAP_L0=${'$'}(cat "${'$'}SNAP_FUNC/lun.0/file" 2>/dev/null | tr -d '\r\n')
                        SNAP_RO0=${'$'}(cat "${'$'}SNAP_FUNC/lun.0/ro" 2>/dev/null | tr -d '\r\n')
                        SNAP_CD0=${'$'}(cat "${'$'}SNAP_FUNC/lun.0/cdrom" 2>/dev/null | tr -d '\r\n')
                        if [ -d "${'$'}SNAP_FUNC/lun.1" ]; then
                            SNAP_L1=${'$'}(cat "${'$'}SNAP_FUNC/lun.1/file" 2>/dev/null | tr -d '\r\n')
                            SNAP_RO1=${'$'}(cat "${'$'}SNAP_FUNC/lun.1/ro" 2>/dev/null | tr -d '\r\n')
                            SNAP_CD1=${'$'}(cat "${'$'}SNAP_FUNC/lun.1/cdrom" 2>/dev/null | tr -d '\r\n')
                        fi
                    fi

                    if [ ! -f "$STATE_FILE" ]; then
                        mkdir -p -m 0700 /data/adb/.pocketboot_tmp 2>/dev/null || true
                        CUR_PROP=${'$'}(getprop sys.usb.config 2>/dev/null)
                        [ -n "${'$'}CUR_PROP" ] && [ "${'$'}CUR_PROP" != "none" ] && printf '%s' "${'$'}CUR_PROP" > "$STATE_FILE" 2>/dev/null || true
                    fi

                    $selinuxBlock

                    for p in /sys/bus/platform/devices/*dwc3*/power/control /sys/bus/platform/devices/*ssusb*/power/control /sys/bus/platform/devices/*mtu3*/power/control /sys/bus/platform/devices/*musb*/power/control /sys/class/udc/*/device/power/control; do
                        [ -f "${'$'}p" ] && echo on > "${'$'}p" 2>/dev/null || true
                    done

                    if [ "${'$'}(getprop sys.usb.configfs 2>/dev/null)" != "0" ]; then
                        setprop sys.usb.config none 2>/dev/null
                        W=0
                        while [ "${'$'}W" -lt 12 ]; do sleep 0.1; UST=${'$'}(getprop sys.usb.state 2>/dev/null); [ "${'$'}UST" = "none" ] || [ -z "${'$'}UST" ] && break; W=${'$'}((W + 1)); done
                        setprop sys.usb.configfs 0 2>/dev/null
                        echo "LOG|usb|Locked ConfigFS against system USB daemon resets"
                    fi

                    echo "" > "${'$'}GADGET/UDC" 2>/dev/null
                    rm -f "${'$'}CFG"/f*

                    ACTIVE_FUNC=""
                    for existing in "${'$'}GADGET"/functions/mass_storage.*; do
                        if [ -d "${'$'}existing/lun.0" ]; then
                            ACTIVE_FUNC="${'$'}existing"
                            break
                        fi
                    done

                    if [ -z "${'$'}ACTIVE_FUNC" ]; then
                        ACTIVE_FUNC="${'$'}GADGET/functions/mass_storage.0"
                        MK_ERR=${'$'}(mkdir -p "${'$'}ACTIVE_FUNC" 2>&1)
                        if [ ! -d "${'$'}ACTIVE_FUNC/lun.0" ]; then
                            ALT_FUNC="${'$'}GADGET/functions/mass_storage.usb0"
                            MK_ERR2=${'$'}(mkdir -p "${'$'}ALT_FUNC" 2>&1)
                            if [ -d "${'$'}ALT_FUNC/lun.0" ]; then
                                ACTIVE_FUNC="${'$'}ALT_FUNC"
                                echo "LOG|usb|Using fallback function mass_storage.usb0"
                            else
                                setprop sys.usb.configfs 1 2>/dev/null
                                echo "ERR|usb|This kernel lacks f_mass_storage support — use OTG Flash mode or flash a kernel with Mass Storage enabled (${'$'}MK_ERR ${'$'}MK_ERR2)"
                                return 1
                            fi
                        fi
                    fi

                    TARGET_LUN="${'$'}ACTIVE_FUNC/lun.$targetLun"
                    if [ "$targetLun" = "1" ] && [ ! -d "${'$'}TARGET_LUN" ]; then
                        if ! mkdir "${'$'}TARGET_LUN" 2>/dev/null; then
                            echo "ERR|usb|This phone kernel does not support Secondary Slot (LUN 1). Mount on Primary (LUN 0) instead."
                            L0_CUR=${'$'}(cat "${'$'}ACTIVE_FUNC/lun.0/file" 2>/dev/null | tr -d '\r\n')
                            [ -n "${'$'}L0_CUR" ] && ln -s "${'$'}ACTIVE_FUNC" "${'$'}CFG/f1" 2>/dev/null && echo "${'$'}UDC" > "${'$'}GADGET/UDC" 2>/dev/null
                            return 1
                        fi
                    fi

                    OTHER_LUN="${'$'}ACTIVE_FUNC/lun.${if (targetLun == 0) 1 else 0}"
                    if [ -f "${'$'}OTHER_LUN/file" ] && [ "${'$'}(cat "${'$'}OTHER_LUN/file" 2>/dev/null)" = $qImg ]; then
                        echo "" > "${'$'}OTHER_LUN/file" 2>/dev/null
                    fi

                    echo "" > "${'$'}TARGET_LUN/file" 2>/dev/null
                    echo 1 > "${'$'}TARGET_LUN/removable" 2>/dev/null
                    echo ${mode.ro} > "${'$'}TARGET_LUN/ro" 2>/dev/null
                    echo ${mode.cdrom} > "${'$'}TARGET_LUN/cdrom" 2>/dev/null
                    [ -f "${'$'}TARGET_LUN/nofua" ] && echo 1 > "${'$'}TARGET_LUN/nofua" 2>/dev/null
                    $biosCompatBlock

                    ACTUAL_CDROM=${'$'}(cat "${'$'}TARGET_LUN/cdrom" 2>/dev/null)
                    ACTUAL_RO=${'$'}(cat "${'$'}TARGET_LUN/ro" 2>/dev/null)
                    echo "LOG|drive|LUN $targetLun configured (cdrom=${'$'}ACTUAL_CDROM, ro=${'$'}ACTUAL_RO)"

                    pb_restore_usb_single() {
                        # First try restoring the previously active intact LUN(s) + ADB if any were mounted
                        if [ -n "${'$'}SNAP_FUNC" ] && { [ -n "${'$'}SNAP_L0" ] || [ -n "${'$'}SNAP_L1" ]; }; then
                            echo "" > "${'$'}GADGET/UDC" 2>/dev/null || true
                            rm -f "${'$'}CFG"/f* 2>/dev/null || true
                            if [ -n "${'$'}SNAP_L0" ] && [ -d "${'$'}SNAP_FUNC/lun.0" ]; then
                                [ -n "${'$'}SNAP_RO0" ] && echo "${'$'}SNAP_RO0" > "${'$'}SNAP_FUNC/lun.0/ro" 2>/dev/null || true
                                [ -n "${'$'}SNAP_CD0" ] && echo "${'$'}SNAP_CD0" > "${'$'}SNAP_FUNC/lun.0/cdrom" 2>/dev/null || true
                                echo "${'$'}SNAP_L0" > "${'$'}SNAP_FUNC/lun.0/file" 2>/dev/null || true
                            else
                                [ -d "${'$'}SNAP_FUNC/lun.0" ] && echo "" > "${'$'}SNAP_FUNC/lun.0/file" 2>/dev/null || true
                            fi
                            if [ -n "${'$'}SNAP_L1" ] && [ -d "${'$'}SNAP_FUNC/lun.1" ]; then
                                [ -n "${'$'}SNAP_RO1" ] && echo "${'$'}SNAP_RO1" > "${'$'}SNAP_FUNC/lun.1/ro" 2>/dev/null || true
                                [ -n "${'$'}SNAP_CD1" ] && echo "${'$'}SNAP_CD1" > "${'$'}SNAP_FUNC/lun.1/cdrom" 2>/dev/null || true
                                echo "${'$'}SNAP_L1" > "${'$'}SNAP_FUNC/lun.1/file" 2>/dev/null || true
                            else
                                [ -d "${'$'}SNAP_FUNC/lun.1" ] && echo "" > "${'$'}SNAP_FUNC/lun.1/file" 2>/dev/null || true
                            fi
                            ln -s "${'$'}SNAP_FUNC" "${'$'}CFG/f1" 2>/dev/null || true
                            if [ -d "${'$'}GADGET/functions/ffs.adb" ] && [ "${'$'}(getprop sys.usb.ffs.ready 2>/dev/null)" = "1" ]; then
                                ln -s "${'$'}GADGET/functions/ffs.adb" "${'$'}CFG/f2" 2>/dev/null || true
                            fi
                            echo "${'$'}UDC" > "${'$'}GADGET/UDC" 2>/dev/null || { rm -f "${'$'}CFG/f2" 2>/dev/null || true; echo "${'$'}UDC" > "${'$'}GADGET/UDC" 2>/dev/null || true; }
                            return 0
                        fi
                        PREV_CFG="mtp"
                        if [ -f "$STATE_FILE" ]; then
                            READ_CFG=${'$'}(cat "$STATE_FILE" 2>/dev/null | tr -cd 'a-zA-Z0-9,_-')
                            [ -n "${'$'}READ_CFG" ] && [ "${'$'}READ_CFG" != "none" ] && PREV_CFG="${'$'}READ_CFG"
                            rm -f "$STATE_FILE" "$LEGACY_STATE_FILE" 2>/dev/null || true
                        fi
                        setprop sys.usb.configfs 1 2>/dev/null || true
                        setprop sys.usb.config "${'$'}PREV_CFG" 2>/dev/null || true
                    }

                    MOUNTED_TARGET=$qImg
                    FALLBACK_LOOP=""
                    if ! echo $qImg > "${'$'}TARGET_LUN/file" 2>/dev/null; then
                        # Fallback: attach image as a loop block device when kernel/SELinux/FUSE rejects direct path
                        if command -v losetup >/dev/null 2>&1; then
                            if [ "${mode.ro}" = "1" ]; then
                                FALLBACK_LOOP=${'$'}(losetup -f --show -r $qImg 2>/dev/null | tr -d '\r\n')
                            else
                                FALLBACK_LOOP=${'$'}(losetup -f --show $qImg 2>/dev/null | tr -d '\r\n')
                            fi
                        fi
                        if [ -n "${'$'}FALLBACK_LOOP" ] && echo "${'$'}FALLBACK_LOOP" > "${'$'}TARGET_LUN/file" 2>/dev/null; then
                            MOUNTED_TARGET="${'$'}FALLBACK_LOOP"
                            echo "LOG|usb|Kernel rejected direct file path; mounted via loop fallback (${'$'}FALLBACK_LOOP)"
                        else
                            [ -n "${'$'}FALLBACK_LOOP" ] && losetup -d "${'$'}FALLBACK_LOOP" 2>/dev/null || true
                            pb_restore_usb_single
                            printf 'ERR|permissions|System blocked access to %s. Check SELinux Auto-Fix in Settings.\n' $qImg
                            return 1
                        fi
                    fi

                    # Post-mount kernel readback verification
                    READBACK_FILE=${'$'}(cat "${'$'}TARGET_LUN/file" 2>/dev/null | tr -d '\r\n')
                    if [ -z "${'$'}READBACK_FILE" ]; then
                        [ -n "${'$'}FALLBACK_LOOP" ] && losetup -d "${'$'}FALLBACK_LOOP" 2>/dev/null || true
                        pb_restore_usb_single
                        echo "ERR|usb|Kernel cleared LUN $targetLun immediately after write (incompatible kernel or SELinux denial)."
                        return 1
                    fi
                    printf 'LOG|drive|Loaded %s on LUN %s (verified readback)\n' "${'$'}READBACK_FILE" $targetLun

                    ln -s "${'$'}ACTIVE_FUNC" "${'$'}CFG/f1"
                    $adbBlock

                    if ! echo "${'$'}UDC" > "${'$'}GADGET/UDC" 2>/dev/null; then
                        if [ -e "${'$'}CFG/f2" ]; then
                            rm -f "${'$'}CFG/f2"
                            echo "LOG|usb|USB Debugging could not co-bind on ${'$'}UDC; retrying drive only"
                            if ! echo "${'$'}UDC" > "${'$'}GADGET/UDC" 2>/dev/null; then
                                pb_restore_usb_single
                                echo "ERR|usb|Failed to bind USB controller ${'$'}UDC"
                                return 1
                            fi
                        else
                            pb_restore_usb_single
                            echo "ERR|usb|Failed to bind USB controller ${'$'}UDC"
                            return 1
                        fi
                    fi
                    BOUND=${'$'}(cat "${'$'}GADGET/UDC" 2>/dev/null)
                    echo "LOG|usb|Mounted LUN $targetLun on Physical USB-C (${'$'}BOUND)"
                }
                pb_mount
            """.trimIndent()

            val res = Shell.cmd(script).exec()
            var firstError: String? = null
            res.out.forEach { line ->
                when {
                    line.startsWith("LOG|") -> {
                        val parts = line.split("|", limit = 3)
                        if (parts.size == 3) entries.add(LogEntry(ts, parts[1], parts[2], false))
                    }
                    line.startsWith("ERR|") -> {
                        val parts = line.split("|", limit = 3)
                        if (parts.size == 3) {
                            if (firstError == null) firstError = parts[2]
                            entries.add(LogEntry(ts, parts[1], parts[2], true))
                        }
                    }
                    line.isNotBlank() -> entries.add(LogEntry(ts, "system", line, false))
                }
            }
            res.err.filter { it.isNotBlank() }.forEach {
                if (firstError == null) firstError = it
                entries.add(LogEntry(ts, "error", it, true))
            }

            val fileName = img.substringAfterLast('/')
            val slotTag = if (targetLun == 1) " (LUN 1)" else ""
            val userMsg = if (res.isSuccess && firstError == null) {
                "Mounted $fileName$slotTag as ${mode.friendlyTitle}."
            } else {
                firstError ?: "Could not mount $fileName."
            }
            ActionResult(res.isSuccess && firstError == null, userMsg, null, entries)
        }.getOrElse { e ->
            entries.add(LogEntry(ts, "crash-guard", "Mount exception: ${e.message}", true))
            ActionResult(false, "Mount failed: ${e.message ?: "Unexpected error"}", null, entries)
        }
    } }

    fun validateDualLunComboPaths(lun0Path: String, lun1Path: String): String? {
        val p0 = resolveDirectPath(lun0Path).trim()
        val p1 = resolveDirectPath(lun1Path).trim()
        if (p0.isEmpty() || p1.isEmpty()) return "Select both a LUN 0 and a LUN 1 image."
        if (p0 == p1) return "LUN 0 and LUN 1 must be two different image files."
        if (IsoInspector.isCompressedImageName(p0.substringAfterLast('/')) || IsoInspector.isCompressedImageName(p1.substringAfterLast('/'))) {
            return "Compressed archives (.xz/.gz/.zst) cannot be paired in Dual-LUN Combos. Decompress first."
        }
        return null
    }

    /**
     * Atomically mounts both LUN 0 and LUN 1 in a single USB ConfigFS controller rebind,
     * avoiding double disconnect/reconnect chimes on the host PC.
     */
    suspend fun remountReadOnlyToggle(
        lunIndex: Int,
        settings: AppSettings
    ): ActionResult = withContext(Dispatchers.IO) {
        val st = getStatus()
        val targetPath = if (lunIndex == 1) st.secondaryMountedFile else st.mountedFile
        val isCd = if (lunIndex == 1) st.secondaryIsCdrom else st.isCdrom
        val currentlyRo = if (lunIndex == 1) st.secondaryIsReadOnly else st.isReadOnly
        if (targetPath.isBlank()) {
            return@withContext ActionResult(false, "No drive is currently mounted on LUN $lunIndex.")
        }
        if (isCd || targetPath.endsWith(".iso", ignoreCase = true)) {
            return@withContext ActionResult(false, "ISO / CD-ROM images are always Read-Only and cannot be switched to Writable.")
        }
        val nextMode = if (currentlyRo) MountMode.USB_RW else MountMode.USB_RO
        mountImage(targetPath, nextMode, settings, lunIndex)
    }

    suspend fun mountDualLunCombo(
        combo: DualLunCombo,
        settings: AppSettings
    ): ActionResult = withContext(Dispatchers.IO) { gadgetMutex.withLock {
        clearAbortWatchdog()
        val ts = nowTs()
        val entries = mutableListOf<LogEntry>()
        validateDualLunComboPaths(combo.lun0Path, combo.lun1Path)?.let { err ->
            return@withContext ActionResult(false, err, entries = entries)
        }
        return@withContext runCatching {
            val img0 = resolveDirectPath(combo.lun0Path)
            val img1 = resolveDirectPath(combo.lun1Path)
            val reqMode0 = runCatching { MountMode.valueOf(combo.lun0Mode) }.getOrDefault(MountMode.AUTO)
            val reqMode1 = runCatching { MountMode.valueOf(combo.lun1Mode) }.getOrDefault(MountMode.USB_RW)
            val mode0 = reqMode0.resolveForFile(img0, settings.fileModes)
            val mode1 = reqMode1.resolveForFile(img1, settings.fileModes)
            val qImg0 = shellQuote(img0)
            val qImg1 = shellQuote(img1)

            val biosCompatBlock0 = if (settings.usbBiosCompatProfile) {
                "[ -w \"\$ACTIVE_FUNC/lun.0/inquiry_string\" ] && printf 'Generic Flash Disk      1.00' > \"\$ACTIVE_FUNC/lun.0/inquiry_string\" 2>/dev/null || true"
            } else ""
            val biosCompatBlock1 = if (settings.usbBiosCompatProfile) {
                "[ -w \"\$ACTIVE_FUNC/lun.1/inquiry_string\" ] && printf 'Generic Flash Disk      1.00' > \"\$ACTIVE_FUNC/lun.1/inquiry_string\" 2>/dev/null || true"
            } else ""
            val selinuxBlock = if (settings.autoPatchSelinux) {
                """
                pb_patch_ctx() {
                    TCTX="${'$'}1"
                    [ -z "${'$'}TCTX" ] && return 0
                    if command -v magiskpolicy >/dev/null 2>&1; then
                        magiskpolicy --live "allow kernel ${'$'}TCTX file { read write open getattr }" 2>/dev/null || true
                    elif command -v ksud >/dev/null 2>&1; then
                        ksud sepolicy patch "allow kernel ${'$'}TCTX file { read write open getattr }" 2>/dev/null || true
                    elif command -v apd >/dev/null 2>&1; then
                        apd sepolicy patch "allow kernel ${'$'}TCTX file { read write open getattr }" 2>/dev/null || true
                    fi
                }
                pb_patch_ctx "media_rw_data_file"
                for PB_TARGET in $qImg0 $qImg1; do
                    PB_RAW_Z=${'$'}(ls -Z "${'$'}PB_TARGET" 2>/dev/null | awk '{print ${'$'}1}')
                    PB_IMG_CTX=${'$'}(printf '%s' "${'$'}PB_RAW_Z" | awk -F: '{print ${'$'}3}' | tr -cd 'a-zA-Z0-9_')
                    if [ -n "${'$'}PB_IMG_CTX" ] && [ "${'$'}PB_IMG_CTX" != "media_rw_data_file" ]; then
                        pb_patch_ctx "${'$'}PB_IMG_CTX"
                        echo "LOG|permissions|Applied SELinux policy for target context (${'$'}PB_IMG_CTX)"
                    fi
                done
                """.trimIndent()
            } else {
                """echo "LOG|permissions|Auto-fix file permissions disabled in settings""""
            }

            val adbBlock = if (settings.keepAdbActive) {
                """
                if [ -d "${'$'}GADGET/functions/ffs.adb" ]; then
                    start adbd 2>/dev/null || true
                    ADB_WAIT=0
                    while [ "${'$'}(getprop sys.usb.ffs.ready 2>/dev/null)" != "1" ] && [ "${'$'}ADB_WAIT" -lt 15 ]; do
                        sleep 0.1
                        ADB_WAIT=${'$'}((ADB_WAIT + 1))
                    done
                    if [ "${'$'}(getprop sys.usb.ffs.ready 2>/dev/null)" = "1" ]; then
                        ln -s "${'$'}GADGET/functions/ffs.adb" "${'$'}CFG/f2" 2>/dev/null
                        echo "LOG|usb|Enabled USB Debugging alongside Dual-LUN combo"
                    else
                        echo "LOG|usb|adbd endpoints not ready; mounting Dual-LUN drives only"
                    fi
                fi
                """.trimIndent()
            } else {
                """echo "LOG|usb|Linked Dual-LUN virtual drive function""""
            }

            val script = """
                set +e
                pb_mount_combo() {
                    if [ ! -f $qImg0 ]; then printf 'ERR|file|LUN 0 file not found: %s\n' $qImg0; return 1; fi
                    if [ ! -f $qImg1 ]; then printf 'ERR|file|LUN 1 file not found: %s\n' $qImg1; return 1; fi

                    $DETECT_GADGET_SH
                    if [ -z "${'$'}GADGET" ] || [ -z "${'$'}CFG" ]; then
                        echo "ERR|usb|ConfigFS USB gadget not found on this device"
                        return 1
                    fi

                    UDC=${'$'}(ls /sys/class/udc 2>/dev/null | grep -v '^dummy_udc' | head -n 1)
                    if [ -z "${'$'}UDC" ]; then
                        echo "ERR|usb|No physical USB-C controller found"
                        return 1
                    fi

                    if [ ! -f "$STATE_FILE" ]; then
                        mkdir -p -m 0700 /data/adb/.pocketboot_tmp 2>/dev/null || true
                        CUR_PROP=${'$'}(getprop sys.usb.config 2>/dev/null)
                        [ -n "${'$'}CUR_PROP" ] && [ "${'$'}CUR_PROP" != "none" ] && printf '%s' "${'$'}CUR_PROP" > "$STATE_FILE" 2>/dev/null || true
                    fi

                    $selinuxBlock

                    for p in /sys/bus/platform/devices/*dwc3*/power/control /sys/bus/platform/devices/*ssusb*/power/control /sys/bus/platform/devices/*mtu3*/power/control /sys/bus/platform/devices/*musb*/power/control /sys/class/udc/*/device/power/control; do
                        [ -f "${'$'}p" ] && echo on > "${'$'}p" 2>/dev/null || true
                    done

                    pb_restore_usb_on_err() {
                        [ -n "${'$'}ACTIVE_FUNC" ] && echo "" > "${'$'}ACTIVE_FUNC/lun.0/file" 2>/dev/null || true
                        [ -n "${'$'}ACTIVE_FUNC" ] && [ -f "${'$'}ACTIVE_FUNC/lun.1/file" ] && echo "" > "${'$'}ACTIVE_FUNC/lun.1/file" 2>/dev/null || true
                        PREV_CFG="mtp"
                        if [ -f "$STATE_FILE" ]; then
                            READ_CFG=${'$'}(cat "$STATE_FILE" 2>/dev/null | tr -cd 'a-zA-Z0-9,_-')
                            [ -n "${'$'}READ_CFG" ] && [ "${'$'}READ_CFG" != "none" ] && PREV_CFG="${'$'}READ_CFG"
                            rm -f "$STATE_FILE" "$LEGACY_STATE_FILE" 2>/dev/null || true
                        fi
                        setprop sys.usb.configfs 1 2>/dev/null || true
                        setprop sys.usb.config "${'$'}PREV_CFG" 2>/dev/null || true
                    }

                    if [ "${'$'}(getprop sys.usb.configfs 2>/dev/null)" != "0" ]; then
                        setprop sys.usb.config none 2>/dev/null
                        W=0
                        while [ "${'$'}W" -lt 12 ]; do sleep 0.1; UST=${'$'}(getprop sys.usb.state 2>/dev/null); [ "${'$'}UST" = "none" ] || [ -z "${'$'}UST" ] && break; W=${'$'}((W + 1)); done
                        setprop sys.usb.configfs 0 2>/dev/null
                        echo "LOG|usb|Locked ConfigFS against system USB daemon resets"
                    fi

                    echo "" > "${'$'}GADGET/UDC" 2>/dev/null
                    rm -f "${'$'}CFG"/f*

                    ACTIVE_FUNC=""
                    for existing in "${'$'}GADGET"/functions/mass_storage.*; do
                        if [ -d "${'$'}existing/lun.0" ]; then
                            ACTIVE_FUNC="${'$'}existing"
                            break
                        fi
                    done
                    if [ -z "${'$'}ACTIVE_FUNC" ]; then
                        ACTIVE_FUNC="${'$'}GADGET/functions/mass_storage.0"
                        mkdir -p "${'$'}ACTIVE_FUNC" 2>/dev/null
                        if [ ! -d "${'$'}ACTIVE_FUNC/lun.0" ]; then
                            ALT_FUNC="${'$'}GADGET/functions/mass_storage.usb0"
                            mkdir -p "${'$'}ALT_FUNC" 2>/dev/null
                            if [ -d "${'$'}ALT_FUNC/lun.0" ]; then
                                ACTIVE_FUNC="${'$'}ALT_FUNC"
                            else
                                pb_restore_usb_on_err
                                echo "ERR|usb|Kernel failed to create mass_storage lun.0"
                                return 1
                            fi
                        fi
                    fi

                    if [ ! -d "${'$'}ACTIVE_FUNC/lun.1" ]; then
                        if ! mkdir "${'$'}ACTIVE_FUNC/lun.1" 2>/dev/null; then
                            pb_restore_usb_on_err
                            echo "ERR|usb|This kernel does not support Dual-LUN (LUN 1). Mount images individually on LUN 0."
                            return 1
                        fi
                    fi

                    echo "" > "${'$'}ACTIVE_FUNC/lun.0/file" 2>/dev/null
                    echo "" > "${'$'}ACTIVE_FUNC/lun.1/file" 2>/dev/null

                    echo 1 > "${'$'}ACTIVE_FUNC/lun.0/removable" 2>/dev/null
                    echo ${mode0.ro} > "${'$'}ACTIVE_FUNC/lun.0/ro" 2>/dev/null
                    echo ${mode0.cdrom} > "${'$'}ACTIVE_FUNC/lun.0/cdrom" 2>/dev/null
                    [ -f "${'$'}ACTIVE_FUNC/lun.0/nofua" ] && echo 1 > "${'$'}ACTIVE_FUNC/lun.0/nofua" 2>/dev/null
                    $biosCompatBlock0
                    if ! echo $qImg0 > "${'$'}ACTIVE_FUNC/lun.0/file" 2>/dev/null; then
                        pb_restore_usb_on_err
                        printf 'ERR|permissions|System blocked access to LUN 0 image: %s\n' $qImg0
                        return 1
                    fi
                    printf 'LOG|drive|Loaded %s on LUN 0 (cdrom=%s, ro=%s)\n' $qImg0 ${mode0.cdrom} ${mode0.ro}

                    echo 1 > "${'$'}ACTIVE_FUNC/lun.1/removable" 2>/dev/null
                    echo ${mode1.ro} > "${'$'}ACTIVE_FUNC/lun.1/ro" 2>/dev/null
                    echo ${mode1.cdrom} > "${'$'}ACTIVE_FUNC/lun.1/cdrom" 2>/dev/null
                    [ -f "${'$'}ACTIVE_FUNC/lun.1/nofua" ] && echo 1 > "${'$'}ACTIVE_FUNC/lun.1/nofua" 2>/dev/null
                    $biosCompatBlock1
                    if ! echo $qImg1 > "${'$'}ACTIVE_FUNC/lun.1/file" 2>/dev/null; then
                        pb_restore_usb_on_err
                        printf 'ERR|permissions|System blocked access to LUN 1 image: %s\n' $qImg1
                        return 1
                    fi
                    printf 'LOG|drive|Loaded %s on LUN 1 (cdrom=%s, ro=%s)\n' $qImg1 ${mode1.cdrom} ${mode1.ro}

                    ln -s "${'$'}ACTIVE_FUNC" "${'$'}CFG/f1"
                    $adbBlock

                    if ! echo "${'$'}UDC" > "${'$'}GADGET/UDC" 2>/dev/null; then
                        if [ -e "${'$'}CFG/f2" ]; then
                            rm -f "${'$'}CFG/f2"
                            if ! echo "${'$'}UDC" > "${'$'}GADGET/UDC" 2>/dev/null; then
                                pb_restore_usb_on_err
                                echo "ERR|usb|Failed to bind USB controller ${'$'}UDC"
                                return 1
                            fi
                        else
                            pb_restore_usb_on_err
                            echo "ERR|usb|Failed to bind USB controller ${'$'}UDC"
                            return 1
                        fi
                    fi
                    BOUND=${'$'}(cat "${'$'}GADGET/UDC" 2>/dev/null)
                    echo "LOG|usb|Mounted Dual-LUN combo on Physical USB-C (${'$'}BOUND)"
                }
                pb_mount_combo
            """.trimIndent()

            val res = Shell.cmd(script).exec()
            var firstError: String? = null
            res.out.forEach { line ->
                when {
                    line.startsWith("LOG|") -> {
                        val parts = line.split("|", limit = 3)
                        if (parts.size == 3) entries.add(LogEntry(ts, parts[1], parts[2], false))
                    }
                    line.startsWith("ERR|") -> {
                        val parts = line.split("|", limit = 3)
                        if (parts.size == 3) {
                            if (firstError == null) firstError = parts[2]
                            entries.add(LogEntry(ts, parts[1], parts[2], true))
                        }
                    }
                    line.isNotBlank() -> entries.add(LogEntry(ts, "system", line, false))
                }
            }
            res.err.filter { it.isNotBlank() }.forEach {
                if (firstError == null) firstError = it
                entries.add(LogEntry(ts, "error", it, true))
            }
            val ok = res.isSuccess && firstError == null
            val msg = if (ok) {
                "Mounted Dual-LUN combo '${combo.name}' (${img0.substringAfterLast('/')} + ${img1.substringAfterLast('/')})."
            } else {
                firstError ?: "Could not mount Dual-LUN combo '${combo.name}'."
            }
            ActionResult(ok, msg, null, entries)
        }.getOrElse { e ->
            entries.add(LogEntry(ts, "crash-guard", "Dual-LUN mount exception: ${e.message}", true))
            ActionResult(false, "Dual-LUN mount failed: ${e.message ?: "Unexpected error"}", null, entries)
        }
    } }

    suspend fun unmountImage(lunIndex: Int? = null): ActionResult = withContext(Dispatchers.IO) { gadgetMutex.withLock {
        if (lunIndex == null) requestAbortWatchdog()
        val ts = nowTs()
        val entries = mutableListOf<LogEntry>()
        return@withContext try { runCatching {
            val script = if (lunIndex != null) {
                val otherLun = if (lunIndex == 0) 1 else 0
                """
                set +e
                $DETECT_GADGET_SH
                ACTIVE_FUNC=""
                if [ -n "${'$'}GADGET" ]; then
                    for f in "${'$'}GADGET"/functions/mass_storage.*; do
                        if [ -d "${'$'}f/lun.0" ]; then ACTIVE_FUNC="${'$'}f"; break; fi
                    done
                fi

                OTHER_MOUNTED=""
                if [ -n "${'$'}ACTIVE_FUNC" ] && [ -f "${'$'}ACTIVE_FUNC/lun.$otherLun/file" ]; then
                    OTHER_MOUNTED=${'$'}(cat "${'$'}ACTIVE_FUNC/lun.$otherLun/file" 2>/dev/null | tr -d '\r\n')
                fi
                if [ -n "${'$'}ACTIVE_FUNC" ] && [ -n "${'$'}OTHER_MOUNTED" ]; then
                    OLD_TGT=${'$'}(cat "${'$'}ACTIVE_FUNC/lun.$lunIndex/file" 2>/dev/null | tr -d '\r\n')
                    UDC=${'$'}(ls /sys/class/udc 2>/dev/null | grep -v '^dummy_udc' | head -n 1)
                    echo "" > "${'$'}GADGET/UDC" 2>/dev/null
                    [ -f "${'$'}ACTIVE_FUNC/lun.$lunIndex/file" ] && echo "" > "${'$'}ACTIVE_FUNC/lun.$lunIndex/file" 2>/dev/null
                    case "${'$'}OLD_TGT" in /dev/block/loop*) losetup -d "${'$'}OLD_TGT" 2>/dev/null || true ;; esac
                    [ -n "${'$'}UDC" ] && echo "${'$'}UDC" > "${'$'}GADGET/UDC" 2>/dev/null
                    echo "LOG|usb|Unmounted LUN $lunIndex (LUN $otherLun remains mounted)"
                    echo "PARTIAL_OK"
                else
                    echo "FULL_UNMOUNT"
                fi
                """.trimIndent()
            } else {
                "echo FULL_UNMOUNT"
            }

            val partialRes = Shell.cmd(script).exec()
            if (lunIndex != null && partialRes.out.any { it.trim() == "PARTIAL_OK" }) {
                partialRes.out.filter { it.startsWith("LOG|") }.forEach { line ->
                    val parts = line.split("|", limit = 3)
                    if (parts.size == 3) entries.add(LogEntry(ts, parts[1], parts[2], false))
                }
                return@withContext ActionResult(
                    success = true,
                    userMessage = "Unmounted LUN $lunIndex.",
                    entries = entries
                )
            }

            val fullScript = """
                set +e
                $DETECT_GADGET_SH
                if [ -n "${'$'}GADGET" ]; then
                    echo "" > "${'$'}GADGET/UDC" 2>/dev/null
                    for lun in "${'$'}GADGET"/functions/mass_storage.*/lun.*/file; do
                        if [ -f "${'$'}lun" ]; then
                            OLD_TGT=${'$'}(cat "${'$'}lun" 2>/dev/null | tr -d '\r\n')
                            echo "" > "${'$'}lun" 2>/dev/null
                            case "${'$'}OLD_TGT" in /dev/block/loop*) losetup -d "${'$'}OLD_TGT" 2>/dev/null || true ;; esac
                        fi
                    done
                    [ -n "${'$'}CFG" ] && rm -f "${'$'}CFG"/f*
                fi
                for p in /sys/bus/platform/devices/*dwc3*/power/control /sys/bus/platform/devices/*ssusb*/power/control /sys/bus/platform/devices/*mtu3*/power/control /sys/bus/platform/devices/*musb*/power/control /sys/class/udc/*/device/power/control; do
                    [ -f "${'$'}p" ] && echo auto > "${'$'}p" 2>/dev/null || true
                done
                sleep 0.15

                PREV_CFG=""
                if [ -f "$STATE_FILE" ]; then
                    PREV_CFG=${'$'}(cat "$STATE_FILE" 2>/dev/null | tr -cd 'a-zA-Z0-9,_-')
                    rm -f "$STATE_FILE" "$LEGACY_STATE_FILE" 2>/dev/null || true
                elif [ -f "$LEGACY_STATE_FILE" ]; then
                    rm -f "$LEGACY_STATE_FILE" 2>/dev/null || true
                fi
                if [ -z "${'$'}PREV_CFG" ] || [ "${'$'}PREV_CFG" = "none" ]; then
                    PREV_CFG=${'$'}(getprop persist.sys.usb.config 2>/dev/null)
                fi
                if [ -z "${'$'}PREV_CFG" ] || [ "${'$'}PREV_CFG" = "none" ]; then
                    PREV_CFG="mtp,adb"
                fi

                setprop sys.usb.configfs 1 2>/dev/null
                setprop sys.usb.config "${'$'}PREV_CFG"
                echo "LOG|usb|Unmounted drive(s) and restored normal USB (${'$'}PREV_CFG)"
            """.trimIndent()

            val res = Shell.cmd(fullScript).exec()
            res.out.forEach { line ->
                if (line.startsWith("LOG|")) {
                    val parts = line.split("|", limit = 3)
                    if (parts.size == 3) entries.add(LogEntry(ts, parts[1], parts[2], false))
                } else if (line.isNotBlank()) {
                    entries.add(LogEntry(ts, "system", line, false))
                }
            }
            res.err.filter { it.isNotBlank() }.forEach {
                entries.add(LogEntry(ts, "error", it, true))
            }

            ActionResult(
                success = true,
                userMessage = "Unmounted drive and restored normal phone USB.",
                entries = entries
            )
        }.getOrElse { e ->
            entries.add(LogEntry(ts, "crash-guard", "Unmount exception: ${e.message}", true))
            ActionResult(false, "Unmount failed: ${e.message}", null, entries)
        } } finally {
            clearAbortWatchdog()
        }
    } }

    suspend fun createBlankImage(
        targetDir: String,
        fileName: String,
        sizeMb: Int,
        context: Context? = null,
        filesystem: BlankDriveFilesystem = BlankDriveFilesystem.EXFAT
    ): ActionResult = withContext(Dispatchers.IO) {
        val ts = nowTs()
        val entries = mutableListOf<LogEntry>()
        return@withContext runCatching {
            val safeDir = resolveDirectPath(targetDir).trimEnd('/')
            val safeName = sanitizeOutputFileName(fileName, ".img", "blank-usb")
            val outPath = "$safeDir/$safeName"
            if (getStatus().mountedLunFor(outPath) != null) {
                return@withContext ActionResult(false, "$safeName is currently mounted to your PC. Unmount it before overwriting.", entries = entries)
            }
            if (!filesystem.supportsSizeMb(sizeMb)) {
                val hint = if (filesystem == BlankDriveFilesystem.FAT32) {
                    "FAT32 requires a drive size between 64 MB and 32 GB."
                } else {
                    "Minimum blank drive size is 16 MB."
                }
                return@withContext ActionResult(false, hint, entries = entries)
            }
            val expectedBytes = sizeMb.toLong().coerceAtLeast(1L) * 1024L * 1024L
            val existingAllocB = queryExistingFileAllocatedBytes(outPath)
            val freeB = getFreeSpaceBytes(safeDir)
            if (freeB > 0L && (freeB + existingAllocB) < (16L * 1024L * 1024L)) {
                return@withContext ActionResult(false, "Phone storage is critically low (${formatBytes(freeB)} free). Free up space before creating a blank drive.", entries = entries)
            }
            if (filesystem != BlankDriveFilesystem.RAW && context == null) {
                return@withContext ActionResult(false, "App context unavailable to run ${filesystem.label} formatter.", entries = entries)
            }
            val formatterBin: String? = when (filesystem) {
                BlankDriveFilesystem.EXFAT -> context?.let {
                    WindowsImageBuilder.findBundledBinary(it, "libmkfs_exfat.so", listOf("mkfs.exfat", "mkfs.exfat_sec", "mkexfatfs"))
                }
                BlankDriveFilesystem.FAT32 -> context?.let {
                    WindowsImageBuilder.findBundledBinary(it, "libmkfs_fat.so", listOf("mkfs.vfat", "mkfs.fat", "newfs_msdos"))
                }
                BlankDriveFilesystem.NTFS -> context?.let {
                    WindowsImageBuilder.findBundledBinary(it, "libmkfs_ntfs.so", listOf("mkfs.ntfs", "mkntfs"))
                }
                BlankDriveFilesystem.RAW -> null
            }
            if (filesystem != BlankDriveFilesystem.RAW && formatterBin == null) {
                return@withContext ActionResult(
                    false,
                    "${filesystem.label} formatter is unavailable on this device. Choose another filesystem or Raw.",
                    entries = entries
                )
            }

            val qDir = shellQuote(safeDir)
            val qOut = shellQuote(outPath)
            val stagePath = "$safeDir/.${safeName}.pb_tmp_${System.nanoTime()}"
            val qStage = shellQuote(stagePath)

            val script = """
                (
                    set -e
                    mkdir -p $qDir
                    rm -f $qStage
                    if command -v truncate >/dev/null 2>&1; then
                        truncate -s $expectedBytes $qStage 2>&1
                        printf 'LOG|create|Created %s MB sparse drive at %s\n' $sizeMb $qOut
                    else
                        dd if=/dev/zero of=$qStage bs=1M count=0 seek=$sizeMb 2>/dev/null || dd if=/dev/zero of=$qStage bs=1M count=$sizeMb 2>&1
                        printf 'LOG|create|Created %s MB drive at %s\n' $sizeMb $qOut
                    fi
                )
            """.trimIndent()

            val res = Shell.cmd(script).exec()
            res.out.forEach { line ->
                when {
                    line.startsWith("LOG|") -> {
                        val parts = line.split("|", limit = 3)
                        if (parts.size == 3) entries.add(LogEntry(ts, parts[1], parts[2], false))
                    }
                    line.startsWith("ERR|") -> {
                        val parts = line.split("|", limit = 3)
                        if (parts.size == 3) entries.add(LogEntry(ts, parts[1], parts[2], true))
                    }
                    line.isNotBlank() -> entries.add(LogEntry(ts, "create", line, false))
                }
            }
            res.err.filter { it.isNotBlank() }.forEach {
                entries.add(LogEntry(ts, "error", it, true))
            }

            val createdBytes = if (res.isSuccess) {
                Shell.cmd("stat -c '%s' $qStage 2>/dev/null || echo 0").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
            } else 0L
            var verifiedOk = res.isSuccess && createdBytes == expectedBytes
            var formatError: String? = null

            if (verifiedOk && filesystem != BlankDriveFilesystem.RAW && context != null && formatterBin != null) {
                val baseLabel = safeName.removeSuffix(".img")
                val mbrBytes = DiskPartitioner.buildSinglePartitionMbr(expectedBytes, filesystem.mbrTypeByte)
                val part1OffsetBytes = 2048L * 512L
                val part1Sectors = (expectedBytes / 512L).coerceAtMost(DiskPartitioner.MAX_MBR_USABLE_SECTORS) - 2048L
                val part1SizeBytes = part1Sectors * 512L
                val tempMbr = File.createTempFile("pb_blank_mbr_", ".bin", context.cacheDir)
                var loopDev = ""
                try {
                    tempMbr.writeBytes(mbrBytes)
                    val qMbr = shellQuote(tempMbr.absolutePath)
                    val mbrRes = Shell.cmd("dd if=$qMbr of=$qStage bs=512 count=1 conv=notrunc 2>&1").exec()
                    if (!mbrRes.isSuccess) {
                        val err = (mbrRes.out + mbrRes.err).joinToString(" ").take(200)
                        formatError = "Failed to write MBR partition table: $err"
                        verifiedOk = false
                    } else {
                        loopDev = VentoyImageBuilder.attachPartition1Loop(stagePath, part1OffsetBytes, part1SizeBytes)
                        if (loopDev.isBlank() || !loopDev.startsWith("/dev/")) {
                            formatError = "Could not attach Partition 1 loop device for formatting."
                            verifiedOk = false
                        } else {
                            val qLoop = shellQuote(loopDev)
                            val qFmt = shellQuote(formatterBin)
                            val fmtRes = when (filesystem) {
                                BlankDriveFilesystem.EXFAT -> {
                                    val lbl = IsoInspector.sanitizeFatLabel(baseLabel, "POCKETBOOT", uppercase = false)
                                    val qLbl = shellQuote(lbl)
                                    Shell.cmd("$qFmt -L $qLbl $qLoop 2>&1 || $qFmt -n $qLbl $qLoop 2>&1 || $qFmt $qLoop 2>&1").exec()
                                }
                                BlankDriveFilesystem.FAT32 -> {
                                    val lbl = IsoInspector.sanitizeFatLabel(baseLabel, "POCKETBOOT", uppercase = true)
                                    val qLbl = shellQuote(lbl)
                                    val cmd = if (formatterBin.contains("newfs_msdos")) {
                                        "$qFmt -F 32 -L $qLbl $qLoop 2>&1"
                                    } else {
                                        "$qFmt -F 32 -I -n $qLbl $qLoop 2>&1"
                                    }
                                    Shell.cmd(cmd).exec()
                                }
                                BlankDriveFilesystem.NTFS -> {
                                    val lbl = IsoInspector.sanitizeNtfsLabel(baseLabel, "POCKETBOOT")
                                    val qLbl = shellQuote(lbl)
                                    Shell.cmd("$qFmt -F -Q -c 4096 -L $qLbl -H 255 -S 63 -p 2048 $qLoop 2>&1").exec()
                                }
                                BlankDriveFilesystem.RAW -> error("unreachable")
                            }
                            if (!fmtRes.isSuccess) {
                                val rawLines = (fmtRes.out + fmtRes.err)
                                val err = rawLines
                                    .filterNot { it.contains("codepage 850", true) || it.contains("CP850 conversion", true) }
                                    .joinToString(" ").trim()
                                    .ifBlank { rawLines.joinToString(" ") }
                                    .take(320)
                                formatError = "${filesystem.label} format failed: $err"
                                verifiedOk = false
                            } else {
                                entries.add(LogEntry(ts, "create", "Formatted Partition 1 as ${filesystem.label} (MBR LBA 2048)", false))
                            }
                        }
                    }
                } finally {
                    if (loopDev.isNotBlank() && loopDev.startsWith("/dev/")) {
                        Shell.cmd("sync; losetup -d ${shellQuote(loopDev)} 2>/dev/null || true").exec()
                    }
                    runCatching { tempMbr.delete() }
                }
            }

            if (verifiedOk) {
                val mvRes = Shell.cmd("sync; mv -f $qStage $qOut 2>&1").exec()
                val finalBytes = if (mvRes.isSuccess) {
                    Shell.cmd("stat -c '%s' $qOut 2>/dev/null || echo 0").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
                } else 0L
                if (!mvRes.isSuccess || finalBytes != expectedBytes) {
                    Shell.cmd("rm -f $qStage 2>/dev/null || true").exec()
                    formatError = "Failed to finalize blank image (${(mvRes.out + mvRes.err).joinToString(" ").take(160)})."
                    verifiedOk = false
                } else {
                    fixUserStoragePermissions(context, safeDir, isDir = true)
                    fixUserStoragePermissions(context, outPath, isDir = false)
                    syncMediaStoreFileSize(context, outPath, finalBytes)
                    IsoInspector.invalidate(outPath)
                }
            } else {
                Shell.cmd("rm -f $qStage 2>/dev/null || true").exec()
                val failMsg = formatError ?: "Verification failed ($createdBytes / $expectedBytes bytes)"
                entries.add(LogEntry(ts, "create", failMsg, true))
            }

            val sizeLabel = if (sizeMb >= 1024 && sizeMb % 1024 == 0) "${sizeMb / 1024} GB" else "$sizeMb MB"
            val fsLabel = if (filesystem == BlankDriveFilesystem.RAW) "Raw" else filesystem.label
            ActionResult(
                success = verifiedOk,
                userMessage = when {
                    verifiedOk -> "Created $safeName ($sizeLabel · $fsLabel)."
                    formatError != null -> formatError
                    else -> "Could not create $safeName (${formatBytes(createdBytes)} / ${formatBytes(expectedBytes)})."
                },
                createdPath = if (verifiedOk) outPath else null,
                entries = entries
            )
        }.getOrElse { e ->
            entries.add(LogEntry(ts, "crash-guard", "Create failed: ${e.message}", true))
            ActionResult(false, "Could not create drive: ${e.message}", null, entries)
        }
    }

    fun createSafeTempWorkDir(context: Context, defaultDir: String, prefix: String): String {
        val safePrefix = prefix.filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '_' || it == '-' }.ifBlank { "pb_work" }
        val resolvedDefault = resolveDirectPath(defaultDir).trimEnd('/')
        val parentTmp = "$resolvedDefault/.pocketboot_tmp"
        val candidate = "$parentTmp/$safePrefix"
        val qParent = shellQuote(parentTmp)
        val qCand = shellQuote(candidate)

        val posixOk = Shell.cmd(
            """
            mkdir -p $qCand 2>/dev/null &&
            touch $qParent/.nomedia 2>/dev/null &&
            ln -sf . $qCand/.pb_symtest 2>/dev/null &&
            rm -f $qCand/.pb_symtest 2>/dev/null
            """.trimIndent()
        ).exec().isSuccess

        if (posixOk) {
            fixUserStoragePermissions(context, parentTmp, isDir = true)
            fixUserStoragePermissions(context, candidate, isDir = true)
            Shell.cmd("chmod 0700 $qCand 2>/dev/null || true").exec()
            return candidate
        }

        val privateBase = BuildThermalHelper.ensurePrivateRootTmpDir(context)
        val fallback = "$privateBase/$safePrefix"
        val qFallback = shellQuote(fallback)
        Shell.cmd("mkdir -p -m 0700 $qFallback && chmod 0700 $qFallback").exec()
        return fallback
    }

    fun cleanupTempWorkDir(workDir: String) {
        val norm = workDir.trim().replace('\\', '/').trimEnd('/')
        val isAllowed = norm.contains("/.pocketboot_tmp/") && ShellSafety.isCleanAbsolutePath(norm)
        if (!isAllowed) return
        val qWork = shellQuote(norm)
        Shell.cmd("rm -rf $qWork 2>/dev/null || true").exec()
        val parent = norm.substringBeforeLast('/')
        if (parent.endsWith("/.pocketboot_tmp")) {
            val qParent = shellQuote(parent)
            Shell.cmd(
                "if [ -d $qParent ] && [ -z \"\$(ls -A $qParent 2>/dev/null | grep -v '^\\.nomedia\$')\" ]; then rm -rf $qParent 2>/dev/null || true; fi"
            ).exec()
        }
    }

    suspend fun getTempStorageStats(context: Context, scanDirs: List<String>): TempStorageStats =
        withContext(Dispatchers.IO) {
            runCatching {
                var workBytes = 0L
                scanDirs.map { resolveDirectPath(it).trimEnd('/') }.distinct().forEach { dir ->
                    workBytes += queryDirSizeBytes("$dir/.pocketboot_tmp")
                }
                val baseDir = context.applicationContext.getExternalFilesDir(null) ?: context.applicationContext.cacheDir
                val dlDir = File(baseDir, "turbo_dl")
                val resumableBytes = dlDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                val winStageBytes = File(baseDir, "pb_winbuild_cache").takeIf { it.exists() }
                    ?.walkTopDown()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
                val privateRootTmp = BuildThermalHelper.ensurePrivateRootTmpDir(context)
                val qPrivateRootTmp = shellQuote(privateRootTmp)
                val rootTmpPaths = Shell.cmd(
                    """
                    for p in /data/local/tmp/pb_* /data/adb/.pocketboot_tmp/pb_* $qPrivateRootTmp/pb_*; do
                        [ -e "${'$'}p" ] && echo "${'$'}p"
                    done 2>/dev/null
                    """.trimIndent()
                ).exec().out
                val rootTmpBytes = rootTmpPaths.map { it.trim() }.filter { it.isNotEmpty() }.distinct().sumOf { queryDirSizeBytes(it) } + winStageBytes
                TempStorageStats(workTempBytes = workBytes, resumableBytes = resumableBytes, rootTmpBytes = rootTmpBytes)
            }.getOrDefault(TempStorageStats())
        }

    suspend fun cleanTempStorage(
        context: Context,
        scanDirs: List<String>,
        includeResumable: Boolean = true
    ): ActionResult =
        withContext(Dispatchers.IO) {
            if (UsbBuildManager.isBusy()) {
                return@withContext ActionResult(false, "Cannot clean temporary storage while a build or flash is running.")
            }
            val stats = getTempStorageStats(context, scanDirs)
            val before = if (includeResumable) stats.totalBytes else (stats.workTempBytes + stats.rootTmpBytes)
            scanDirs.map { resolveDirectPath(it).trimEnd('/') }.distinct().forEach { dir ->
                val qTmp = shellQuote("$dir/.pocketboot_tmp")
                Shell.cmd(
                    """
                    if [ -d $qTmp ]; then
                        find $qTmp -mindepth 1 -maxdepth 1 ! -name '.nomedia' 2>/dev/null | while IFS= read -r sub; do
                            P_ESC=${'$'}(printf '%s' "${'$'}sub" | sed 's/ /\\040/g')
                            if grep -qsF " ${'$'}P_ESC" /proc/mounts 2>/dev/null; then
                                continue
                            fi
                            rm -rf "${'$'}sub" 2>/dev/null || true
                        done
                    fi
                    """.trimIndent()
                ).exec()
            }
            val baseDir = context.applicationContext.getExternalFilesDir(null) ?: context.applicationContext.cacheDir
            if (includeResumable) {
                val dlDir = File(baseDir, "turbo_dl")
                dlDir.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
            }
            val winStageDir = File(baseDir, "pb_winbuild_cache")
            runCatching { winStageDir.deleteRecursively() }
            val privateRootTmp = BuildThermalHelper.ensurePrivateRootTmpDir(context)
            val qPrivateRootTmp = shellQuote(privateRootTmp)
            Shell.cmd(
                """
                for p in /data/local/tmp/pb_* /data/adb/.pocketboot_tmp/pb_* $qPrivateRootTmp/pb_*; do
                    [ -e "${'$'}p" ] || continue
                    case "${'$'}p" in
                        *active_build_pid*) continue ;;
                    esac
                    P_ESC=${'$'}(printf '%s' "${'$'}p" | sed 's/ /\\040/g')
                    if grep -qsF " ${'$'}P_ESC " /proc/mounts 2>/dev/null; then
                        umount "${'$'}p" 2>/dev/null || continue
                    fi
                    if grep -qsF " ${'$'}P_ESC " /proc/mounts 2>/dev/null; then
                        continue
                    fi
                    if [ -d "${'$'}p" ]; then
                        rm -rf "${'$'}p" 2>/dev/null || true
                    else
                        rm -f "${'$'}p" 2>/dev/null || true
                    fi
                done
                """.trimIndent()
            ).exec()
            val label = if (includeResumable) "temporary build & download cache" else "temporary build & staging cache"
            ActionResult(true, "Cleaned ${formatBytes(before)} of $label.")
        }
}
