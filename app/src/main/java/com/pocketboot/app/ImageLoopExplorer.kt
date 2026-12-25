package com.pocketboot.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Eject
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ImagePartitionSlice(
    val schemeLabel: String,
    val offsetBytes: Long,
    val sizeBytes: Long
)

data class ImageMountSession(
    val imgPath: String,
    val loopDev: String,
    val mountPoint: String,
    val fsLabel: String,
    val schemeLabel: String,
    val readOnly: Boolean,
    @Volatile var modified: Boolean = false
)

data class ImageExplorerEntry(
    val relPath: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val modifiedEpochSec: Long = 0L
)

private enum class ExplorerSortMode(val label: String) {
    NAME("Name"),
    SIZE("Size"),
    DATE("Date")
}

private data class ExplorerClipboard(
    val relPaths: List<String>,
    val isCut: Boolean
)

object ImageLoopExplorer {
    private const val MOUNT_BASE = "/data/local/tmp"
    private val sessionMutex = Mutex()
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val ILLEGAL_FOLDER_CHARS = ":*?\"<>|"
    internal const val MAX_PREVIEW_TEXT_BYTES = 512L * 1024L
    private val TEXT_PREVIEW_EXTS = setOf(
        "xml", "json", "cfg", "conf", "txt", "log", "ini", "cmd", "bat",
        "ps1", "sh", "md", "inf", "yml", "yaml", "csv", "lst", "reg"
    )

    internal fun isPreviewableTextFile(fileName: String): Boolean {
        val ext = fileName.trim().substringAfterLast('.', "").lowercase()
        return ext.isNotEmpty() && ext in TEXT_PREVIEW_EXTS
    }

    internal fun sanitizeEntryName(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed == "." || trimmed == ".." || trimmed.contains('/') || trimmed.contains('\\') || trimmed.contains("..")) {
            return ""
        }
        val cleaned = trimmed
            .filter { it.code >= 0x20 && it !in ILLEGAL_FOLDER_CHARS }
            .trim()
            .trimEnd('.')
            .take(120)
        return if (cleaned == "." || cleaned == "..") "" else cleaned
    }

    private fun shellQuote(value: String): String = ShellSafety.shellQuote(value)

    internal fun isSelfImportPath(hostFilePath: String, sessionImgPath: String): Boolean {
        val a = UsbGadgetEngine.resolveDirectPath(hostFilePath).trimEnd('/')
        val b = UsbGadgetEngine.resolveDirectPath(sessionImgPath).trimEnd('/')
        return a.isNotEmpty() && a == b
    }

    internal fun sanitizeFolderName(raw: String): String = raw
        .replace('/', ' ')
        .replace('\\', ' ')
        .replace("..", "")
        .filter { ch -> ch.code >= 0x20 && ch !in ILLEGAL_FOLDER_CHARS }
        .trim()
        .trim('.')

    /**
     * Parses ALL valid GPT or MBR partitions from the first 17,408 bytes (LBA 0..33) of an `.img`.
     * Pure-JVM testable so GPT Part 1 + EFI Part 2 and MBR slots are cleanly exposed.
     */
    fun parsePartitions(headerBytes: ByteArray, totalImgBytes: Long): List<ImagePartitionSlice> {
        if (headerBytes.size >= 512 * 3) {
            val gptSig = String(headerBytes, 512, 8, Charsets.US_ASCII)
            if (gptSig == "EFI PART") {
                val results = mutableListOf<ImagePartitionSlice>()
                val hdrBuf = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN)
                val entriesStartLba = hdrBuf.getLong(512 + 72)
                val declaredCount = hdrBuf.getInt(512 + 80)
                val entrySize = hdrBuf.getInt(512 + 84)
                val entriesOffset = (entriesStartLba * 512L).toInt()
                val safeEntrySize = if (entrySize >= 128 && entrySize % 8 == 0) entrySize else 128
                val safeEntriesOffset = if (entriesStartLba >= 2L && entriesOffset in 1024 until headerBytes.size) entriesOffset else 1024
                val maxFit = ((headerBytes.size - safeEntriesOffset) / safeEntrySize).coerceAtLeast(0)
                val numEntries = (if (declaredCount in 1..128) declaredCount else maxFit).coerceAtMost(maxFit)
                for (idx in 0 until numEntries) {
                    val base = safeEntriesOffset + idx * safeEntrySize
                    val typeZero = (0 until 16).all { headerBytes[base + it] == 0.toByte() }
                    if (typeZero) continue
                    val firstLba = ByteBuffer.wrap(headerBytes.copyOfRange(base + 32, base + 40))
                        .order(ByteOrder.LITTLE_ENDIAN).long
                    val lastLba = ByteBuffer.wrap(headerBytes.copyOfRange(base + 40, base + 48))
                        .order(ByteOrder.LITTLE_ENDIAN).long
                    if (firstLba > 0L && lastLba >= firstLba && firstLba <= totalImgBytes / 512L) {
                        val off = firstLba * 512L
                        val maxRemainingLbas = ((totalImgBytes - off) / 512L) + 1L
                        val spanLbas = lastLba - firstLba
                        if (spanLbas < maxRemainingLbas) {
                            val sz = ((spanLbas + 1L) * 512L).coerceAtMost(totalImgBytes - off)
                            val nameRaw = String(headerBytes, base + 56, 72, Charsets.UTF_16LE).trim('\u0000', ' ')
                            val label = if (nameRaw.isNotBlank() && nameRaw.length <= 16) {
                                "Part ${idx + 1} · $nameRaw"
                            } else {
                                "GPT Part ${idx + 1}"
                            }
                            results.add(ImagePartitionSlice(label, off, sz))
                        }
                    }
                }
                if (results.isNotEmpty()) return results
            }
        }
        if (headerBytes.size >= 512 &&
            headerBytes[510] == 0x55.toByte() &&
            headerBytes[511] == 0xAA.toByte()
        ) {
            val results = mutableListOf<ImagePartitionSlice>()
            for (slot in 0 until 4) {
                val base = 446 + slot * 16
                val pType = headerBytes[base + 4].toInt() and 0xFF
                if (pType == 0x00 || pType == 0xEE) continue
                val startLba = ByteBuffer.wrap(headerBytes.copyOfRange(base + 8, base + 12))
                    .order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                val sectors = ByteBuffer.wrap(headerBytes.copyOfRange(base + 12, base + 16))
                    .order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                if (startLba > 0L && sectors > 0L) {
                    val off = startLba * 512L
                    val sz = sectors * 512L
                    if (off < totalImgBytes) {
                        val hint = when (pType) {
                            0xEF -> "EFI"
                            0x0C, 0x0B -> "FAT"
                            0x83 -> "Linux"
                            0x07 -> "Data"
                            else -> "Part ${slot + 1}"
                        }
                        val label = if (results.isEmpty() && slot == 0 && hint == "Data") {
                            "MBR Part 1"
                        } else {
                            "MBR Part ${slot + 1} · $hint"
                        }
                        results.add(ImagePartitionSlice(label, off, sz.coerceAtMost(totalImgBytes - off)))
                    }
                }
            }
            if (results.isNotEmpty()) return results
        }
        return listOf(ImagePartitionSlice("Raw Image", 0L, totalImgBytes.coerceAtLeast(0L)))
    }

    /**
     * Pure-JVM testable GPT/MBR/Superfloppy Partition 1 slicer from the first 17,408 bytes (LBA 0..33) of an `.img`.
     */
    fun parsePartition1Slice(headerBytes: ByteArray, totalImgBytes: Long): ImagePartitionSlice {
        val list = parsePartitions(headerBytes, totalImgBytes)
        val first = list.first()
        val compatLabel = when {
            first.schemeLabel.startsWith("Part 1") -> "GPT Part 1"
            first.schemeLabel.startsWith("MBR Part 1") -> "MBR Part 1"
            else -> first.schemeLabel
        }
        return first.copy(schemeLabel = compatLabel)
    }

    suspend fun probePartitions(context: Context, imgPath: String): Pair<List<ImagePartitionSlice>, Long> =
        withContext(Dispatchers.IO) {
            val resolved = UsbGadgetEngine.resolveDirectPath(imgPath)
            val qImg = shellQuote(resolved)
            val (_, szOut) = ShellUtils.runRootWithTimeout("stat -c '%s' $qImg 2>/dev/null", timeoutSec = 8L)
            val totalSize = szOut.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
            if (totalSize < 65_536L) return@withContext emptyList<ImagePartitionSlice>() to totalSize
            val hdrTmp = File(context.cacheDir, "pb_explore_hdr_${System.nanoTime()}.bin")
            val parts = try {
                val qHdr = shellQuote(hdrTmp.absolutePath)
                ShellUtils.runRootWithTimeout(
                    "dd if=$qImg of=$qHdr bs=512 count=34 2>/dev/null && chmod 0644 $qHdr",
                    timeoutSec = 8L
                )
                val raw = if (hdrTmp.exists()) hdrTmp.readBytes() else ByteArray(0)
                parsePartitions(raw, totalSize)
            } finally {
                runCatching { hdrTmp.delete() }
            }
            parts to totalSize
        }

    private fun peekFilesystemHint(loopDev: String): String {
        val qLoop = shellQuote(loopDev)
        val (ok, out) = ShellUtils.runRootWithTimeout(
            """
            H=${'$'}(dd if=$qLoop bs=512 count=1 2>/dev/null | tr -cd 'A-Za-z0-9 ')
            BLK=${'$'}(blkid $qLoop 2>/dev/null || true)
            EXT=${'$'}(dd if=$qLoop bs=1 skip=1080 count=2 2>/dev/null | od -An -tx1 2>/dev/null | tr -d ' \n')
            echo "${'$'}H|${'$'}EXT|${'$'}BLK"
            """.trimIndent(),
            timeoutSec = 6L
        )
        if (!ok) return ""
        val raw = out.lastOrNull().orEmpty()
        val parts = raw.split("|", limit = 3)
        val vbr = parts.getOrNull(0).orEmpty().uppercase()
        val extMagic = parts.getOrNull(1).orEmpty().lowercase()
        val blk = parts.getOrNull(2).orEmpty().uppercase()
        return when {
            vbr.contains("EXFAT") || blk.contains("TYPE=\"EXFAT\"") -> "exfat"
            vbr.contains("NTFS") || blk.contains("TYPE=\"NTFS\"") -> "ntfs"
            vbr.contains("FAT32") || vbr.contains("FAT16") || vbr.contains("FAT12") || blk.contains("TYPE=\"VFAT\"") -> "vfat"
            extMagic == "53ef" || blk.contains("TYPE=\"EXT4\"") || blk.contains("TYPE=\"EXT3\"") || blk.contains("TYPE=\"EXT2\"") -> "ext4"
            blk.contains("TYPE=\"ISO9660\"") -> "iso9660"
            blk.contains("TYPE=\"UDF\"") -> "udf"
            else -> ""
        }
    }

    suspend fun openSession(
        context: Context,
        imgPath: String,
        preferredSlice: ImagePartitionSlice? = null,
        onStage: (String) -> Unit = {}
    ): Pair<ImageMountSession?, String?> =
        sessionMutex.withLock {
            withContext(Dispatchers.IO) {
                onStage("Checking drive status…")
                val resolved = UsbGadgetEngine.resolveDirectPath(imgPath)
                if (UsbGadgetEngine.getStatus().mountedLunFor(resolved) != null) {
                    return@withContext null to "${resolved.substringAfterLast('/')} is currently mounted to your PC. Unmount it before exploring files."
                }
                val qImg = shellQuote(resolved)
                onStage("Reading partition table…")
                val slice = if (preferredSlice != null) {
                    preferredSlice
                } else {
                    val (parts, totalSize) = probePartitions(context, resolved)
                    if (totalSize < 65_536L || parts.isEmpty()) {
                        return@withContext null to "Image file not found or too small to contain a filesystem."
                    }
                    parts.first()
                }

                // Clean up only stale loop bindings targeting THIS exact image file (never global 11x sync!)
                onStage("Attaching kernel loop device…")
                val mountPoint = "$MOUNT_BASE/pb_exp_${System.nanoTime()}"
                val qMnt = shellQuote(mountPoint)
                val loopCmd = if (slice.offsetBytes > 0L && slice.sizeBytes > 0L) {
                    """
                    L=${'$'}(losetup -f -s -o ${slice.offsetBytes} -S ${slice.sizeBytes} $qImg 2>/dev/null)
                    if [ -z "${'$'}L" ]; then L=${'$'}(losetup -f --show -o ${slice.offsetBytes} --sizelimit ${slice.sizeBytes} $qImg 2>/dev/null); fi
                    if [ -z "${'$'}L" ]; then
                        CAND=${'$'}(losetup -f 2>/dev/null)
                        if [ -n "${'$'}CAND" ] && (losetup -o ${slice.offsetBytes} -S ${slice.sizeBytes} "${'$'}CAND" $qImg 2>/dev/null || losetup -o ${slice.offsetBytes} --sizelimit ${slice.sizeBytes} "${'$'}CAND" $qImg 2>/dev/null); then L="${'$'}CAND"; fi
                    fi
                    echo "${'$'}L"
                    """.trimIndent()
                } else {
                    """
                    L=${'$'}(losetup -f -s $qImg 2>/dev/null)
                    if [ -z "${'$'}L" ]; then L=${'$'}(losetup -f --show $qImg 2>/dev/null); fi
                    if [ -z "${'$'}L" ]; then
                        CAND=${'$'}(losetup -f 2>/dev/null)
                        if [ -n "${'$'}CAND" ] && losetup "${'$'}CAND" $qImg 2>/dev/null; then L="${'$'}CAND"; fi
                    fi
                    echo "${'$'}L"
                    """.trimIndent()
                }
                val (loopOk, loopOut) = ShellUtils.runRootWithTimeout(loopCmd, timeoutSec = 10L)
                val loopDev = loopOut.lastOrNull().orEmpty().trim()
                if (!loopOk || loopDev.isBlank() || !loopDev.startsWith("/dev/")) {
                    return@withContext null to "Could not attach kernel loop device for ${resolved.substringAfterLast('/')} (timed out or out of loop devices)."
                }

                val qLoop = shellQuote(loopDev)
                val (_, fsOut) = ShellUtils.runRootWithTimeout("cat /proc/filesystems 2>/dev/null", timeoutSec = 5L)
                val procFs = fsOut
                    .map { it.trim().substringAfterLast('\t').substringAfterLast(' ').lowercase() }
                    .filter { it.isNotEmpty() }.toSet()
                val ntfs3gBin = WindowsImageBuilder.findBundledBinary(context, "libntfs_3g.so", listOf("ntfs-3g", "/system/bin/ntfs-3g"))
                val hasFuse = ("fuse" in procFs || "fuseblk" in procFs) &&
                    ShellUtils.runRootWithTimeout("[ -e /dev/fuse ]", timeoutSec = 4L).first

                ShellUtils.runRootWithTimeout("mkdir -p $qMnt", timeoutSec = 5L)

                onStage("Detecting filesystem…")
                val fsHint = peekFilesystemHint(loopDev)

                val rwCandidates = mutableListOf<Pair<String, String>>()
                fun addNtfsCandidates() {
                    if ("ntfs3" in procFs) rwCandidates.add("NTFS (ntfs3)" to "mount -t ntfs3 -o rw,nosuid,nodev,noexec $qLoop $qMnt 2>&1")
                    if ("tntfs" in procFs) rwCandidates.add("NTFS (tntfs)" to "mount -t tntfs -o rw,nosuid,nodev,noexec $qLoop $qMnt 2>&1")
                    if (ntfs3gBin != null && hasFuse) {
                        val qN3g = shellQuote(ntfs3gBin)
                        // Isolated timeout prevents dirty NTFS journals from deadlocking libsu's shared root shell.
                        rwCandidates.add("NTFS (ntfs-3g)" to "$qN3g -o rw,nosuid,nodev,noexec,big_writes,noatime $qLoop $qMnt 2>&1")
                    }
                }
                fun addExfatCandidates() {
                    if ("exfat" in procFs) rwCandidates.add("exFAT" to "mount -t exfat -o rw,nosuid,nodev,noexec $qLoop $qMnt 2>&1")
                    if ("sdfat" in procFs) rwCandidates.add("exFAT (sdfat)" to "mount -t sdfat -o rw,nosuid,nodev,noexec $qLoop $qMnt 2>&1")
                }

                // Order candidates by detected magic first so healthy drives mount in ONE call!
                when (fsHint) {
                    "exfat" -> { addExfatCandidates(); rwCandidates.add("Auto" to "mount -o rw,nosuid,nodev,noexec $qLoop $qMnt 2>&1") }
                    "ntfs" -> { addNtfsCandidates(); rwCandidates.add("Auto" to "mount -o rw,nosuid,nodev,noexec $qLoop $qMnt 2>&1") }
                    "vfat" -> { rwCandidates.add("FAT32" to "mount -t vfat -o rw,nosuid,nodev,noexec $qLoop $qMnt 2>&1"); rwCandidates.add("Auto" to "mount -o rw,nosuid,nodev,noexec $qLoop $qMnt 2>&1") }
                    "ext4" -> { if ("ext4" in procFs) rwCandidates.add("ext4" to "mount -t ext4 -o rw,nosuid,nodev,noexec $qLoop $qMnt 2>&1"); rwCandidates.add("Auto" to "mount -o rw,nosuid,nodev,noexec $qLoop $qMnt 2>&1") }
                    "iso9660", "udf" -> { /* Jump straight to read-only candidates below */ }
                    else -> {
                        addExfatCandidates()
                        addNtfsCandidates()
                        rwCandidates.add("FAT32" to "mount -t vfat -o rw,nosuid,nodev,noexec $qLoop $qMnt 2>&1")
                        if ("ext4" in procFs) rwCandidates.add("ext4" to "mount -t ext4 -o rw,nosuid,nodev,noexec $qLoop $qMnt 2>&1")
                        rwCandidates.add("Auto" to "mount -o rw,nosuid,nodev,noexec $qLoop $qMnt 2>&1")
                    }
                }

                for ((label, cmd) in rwCandidates) {
                    onStage("Mounting $label…")
                    val (ok, mOut) = ShellUtils.runRootWithTimeout(cmd, timeoutSec = 10L)
                    if (ok) {
                        // Verify actual mount flags in /proc/mounts — kernel may silently remount dirty FS as ro!
                        val actualRo = Shell.cmd(
                            "awk -v mp=${shellQuote(mountPoint)} '\$2==mp {print \$4; exit}' /proc/mounts 2>/dev/null"
                        ).exec().out.firstOrNull().orEmpty().split(',').any { it.trim() == "ro" }
                        AppLog.i("img-open", "Mounted ${resolved.substringAfterLast('/')} ($label, ro=$actualRo) at $mountPoint via $loopDev")
                        return@withContext ImageMountSession(
                            imgPath = resolved,
                            loopDev = loopDev,
                            mountPoint = mountPoint,
                            fsLabel = if (actualRo && !label.contains("RO")) "$label (RO)" else label,
                            schemeLabel = slice.schemeLabel,
                            readOnly = actualRo
                        ) to null
                    } else {
                        val err = mOut.joinToString(" ").trim().take(180)
                        if (err.isNotBlank()) AppLog.w("img-open", "RW mount $label failed for ${resolved.substringAfterLast('/')}: $err")
                    }
                }

                val roCandidates = buildList {
                    if (fsHint == "ntfs" && ntfs3gBin != null && hasFuse) {
                        add("NTFS (RO)" to "${shellQuote(ntfs3gBin)} -o ro,nosuid,nodev,noexec $qLoop $qMnt 2>&1")
                    }
                    if (fsHint == "iso9660") add("ISO9660 (RO)" to "mount -t iso9660 -o ro $qLoop $qMnt 2>&1")
                    if (fsHint == "udf") add("UDF (RO)" to "mount -t udf -o ro $qLoop $qMnt 2>&1")
                    add("Read-Only Auto" to "mount -o ro $qLoop $qMnt 2>&1")
                    if (fsHint != "udf") add("UDF (RO)" to "mount -t udf -o ro $qLoop $qMnt 2>&1")
                    if (fsHint != "iso9660") add("ISO9660 (RO)" to "mount -t iso9660 -o ro $qLoop $qMnt 2>&1")
                }
                for ((label, cmd) in roCandidates) {
                    onStage("Trying $label…")
                    val (ok, _) = ShellUtils.runRootWithTimeout(cmd, timeoutSec = 8L)
                    if (ok) {
                        return@withContext ImageMountSession(
                            imgPath = resolved,
                            loopDev = loopDev,
                            mountPoint = mountPoint,
                            fsLabel = label,
                            schemeLabel = slice.schemeLabel,
                            readOnly = true
                        ) to null
                    }
                }

                detachMountFast(mountPoint, loopDev, syncFirst = false)
                null to "No formatted filesystem found in ${slice.schemeLabel}. Use Format in Drive Info to initialize this image on-phone."
            }
        }

    private fun detachMountFast(mountPoint: String, loopDev: String, syncFirst: Boolean) {
        val qMnt = shellQuote(mountPoint)
        val qLoop = shellQuote(loopDev)
        val syncCmd = if (syncFirst) "sync 2>/dev/null || true" else ""
        ShellUtils.runRootWithTimeout(
            """
            $syncCmd
            if [ -d $qMnt ]; then
                umount $qMnt 2>/dev/null || umount -l $qMnt 2>/dev/null || true
                rmdir $qMnt 2>/dev/null || true
            fi
            [ -n $qLoop ] && losetup -d $qLoop 2>/dev/null || true
            """.trimIndent(),
            timeoutSec = 10L
        )
    }

    fun closeSessionSync(context: Context?, session: ImageMountSession?) {
        if (session == null) return
        detachMountFast(session.mountPoint, session.loopDev, syncFirst = session.modified)
        if (session.modified) {
            UsbGadgetEngine.fixUserStoragePermissions(context, session.imgPath, isDir = false)
            val sz = Shell.cmd("stat -c '%s' ${shellQuote(session.imgPath)} 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
            if (sz > 0L) UsbGadgetEngine.syncMediaStoreFileSize(context, session.imgPath, sz)
            IsoInspector.invalidate(session.imgPath)
        }
    }

    suspend fun closeSession(context: Context?, session: ImageMountSession?) {
        if (session == null) return
        sessionMutex.withLock {
            withContext(Dispatchers.IO) {
                closeSessionSync(context, session)
            }
        }
    }

    fun closeSessionAsync(
        context: Context?,
        session: ImageMountSession?,
        onClosed: (() -> Unit)? = null
    ) {
        if (session == null) {
            onClosed?.invoke()
            return
        }
        val appCtx = context?.applicationContext
        cleanupScope.launch {
            try {
                sessionMutex.withLock {
                    closeSessionSync(appCtx, session)
                }
            } finally {
                if (onClosed != null) {
                    withContext(Dispatchers.Main) { onClosed() }
                }
            }
        }
    }

    private fun safeInsidePath(session: ImageMountSession, relPath: String): String {
        val clean = relPath.replace('\\', '/').split('/')
            .filter { it.isNotEmpty() && it != "." && it != ".." }
            .joinToString("/")
        return if (clean.isEmpty()) session.mountPoint else "${session.mountPoint}/$clean"
    }

    suspend fun listDir(session: ImageMountSession, relDir: String): Pair<List<ImageExplorerEntry>, Pair<Long, Long>> =
        sessionMutex.withLock {
            withContext(Dispatchers.IO) {
                val fullDir = safeInsidePath(session, relDir)
                val qDir = shellQuote(fullDir)
                val cleanRelDir = relDir.trim('/')
                // Single-process batch stat (much faster than find -exec stat)
                val (_, out) = ShellUtils.runRootWithTimeout(
                    "if [ -d $qDir ]; then stat -c '%F|%s|%Y|%n' $qDir/* $qDir/.[!.]* $qDir/..?* 2>/dev/null || true; fi",
                    timeoutSec = 10L
                )
                val items = out.mapNotNull { line ->
                    val p = line.split("|", limit = 4)
                    if (p.size < 4) return@mapNotNull null
                    val typeLow = p[0].lowercase()
                    val isDir = typeLow.contains("directory")
                    val isReg = typeLow.contains("regular")
                    if (!isDir && !isReg) return@mapNotNull null
                    val sz = if (isDir) 0L else (p[1].toLongOrNull() ?: 0L)
                    val mtime = p[2].toLongOrNull() ?: 0L
                    val full = p[3]
                    val name = full.substringAfterLast('/')
                    if (name.isEmpty() || name == "." || name == ".." || name == "*" || name == ".!.*" || name == "..?*") return@mapNotNull null
                    val childRel = if (cleanRelDir.isEmpty()) name else "$cleanRelDir/$name"
                    ImageExplorerEntry(relPath = childRel, name = name, isDirectory = isDir, sizeBytes = sz, modifiedEpochSec = mtime)
                }.distinctBy { it.relPath }
                    .sortedWith(compareBy<ImageExplorerEntry> { !it.isDirectory }.thenBy { it.name.lowercase() })
                val space = VentoyImageBuilder.queryMountSpaceBytes(session.mountPoint)
                items to space
            }
        }

    suspend fun createDir(session: ImageMountSession, relDir: String, rawFolderName: String): ActionResult =
        withContext(Dispatchers.IO) {
            sessionMutex.withLock {
                if (session.readOnly) return@withLock ActionResult(false, "Image is mounted read-only.")
                val cleanName = sanitizeFolderName(rawFolderName)
                if (cleanName.isEmpty()) return@withLock ActionResult(false, "Enter a valid folder name.")
                val targetRel = if (relDir.trim('/').isEmpty()) cleanName else "${relDir.trim('/')}/$cleanName"
                val dst = safeInsidePath(session, targetRel)
                val ok = Shell.cmd("mkdir -p ${shellQuote(dst)} 2>&1").exec().isSuccess
                if (ok) {
                    session.modified = true
                    ActionResult(true, "Created folder $cleanName.")
                } else {
                    ActionResult(false, "Could not create folder $cleanName.")
                }
            }
        }

    suspend fun renameEntry(session: ImageMountSession, relPath: String, rawNewName: String): ActionResult =
        withContext(Dispatchers.IO) {
            sessionMutex.withLock {
                if (session.readOnly) return@withLock ActionResult(false, "Image is mounted read-only.")
                val cleanRel = relPath.trim('/')
                if (cleanRel.isEmpty()) return@withLock ActionResult(false, "Cannot rename root directory.")
                val newName = sanitizeEntryName(rawNewName)
                if (newName.isEmpty()) return@withLock ActionResult(false, "Invalid name (avoid /, \\, .., or illegal characters).")
                val oldName = cleanRel.substringAfterLast('/')
                if (oldName == newName) return@withLock ActionResult(true, "Name unchanged.")
                val parentRel = cleanRel.substringBeforeLast('/', "")
                val newRel = if (parentRel.isEmpty()) newName else "$parentRel/$newName"
                val src = safeInsidePath(session, cleanRel)
                val dst = safeInsidePath(session, newRel)
                if (src == session.mountPoint || dst == session.mountPoint) {
                    return@withLock ActionResult(false, "Refused to rename root directory.")
                }
                val qSrc = shellQuote(src)
                val qDst = shellQuote(dst)
                val caseOnlyRename = oldName.equals(newName, ignoreCase = true)
                if (!caseOnlyRename && Shell.cmd("[ -e $qDst ]").exec().isSuccess) {
                    return@withLock ActionResult(false, "'$newName' already exists in this folder.")
                }
                val mvOk = if (caseOnlyRename) {
                    val tmp = "${src}.pb_ren_${System.currentTimeMillis() % 10000}"
                    val qTmp = shellQuote(tmp)
                    Shell.cmd("mv -- $qSrc $qTmp 2>&1 && mv -- $qTmp $qDst 2>&1").exec().isSuccess
                } else {
                    Shell.cmd("mv -- $qSrc $qDst 2>&1").exec().isSuccess
                }
                if (mvOk) {
                    session.modified = true
                    ActionResult(true, "Renamed '$oldName' to '$newName'.")
                } else {
                    ActionResult(false, "Could not rename '$oldName'.")
                }
            }
        }

    suspend fun copyOrMoveInside(
        session: ImageMountSession,
        srcRelPath: String,
        destRelDir: String,
        move: Boolean
    ): ActionResult = withContext(Dispatchers.IO) {
        sessionMutex.withLock {
            if (session.readOnly) return@withLock ActionResult(false, "Image is mounted read-only.")
            val cleanSrc = srcRelPath.trim('/')
            if (cleanSrc.isEmpty()) return@withLock ActionResult(false, "Invalid source item.")
            val leaf = cleanSrc.substringAfterLast('/')
            val cleanDest = destRelDir.trim('/')
            val targetRel = if (cleanDest.isEmpty()) leaf else "$cleanDest/$leaf"
            if (targetRel == cleanSrc) return@withLock ActionResult(true, "$leaf is already here.")
            if (targetRel.startsWith("$cleanSrc/")) return@withLock ActionResult(false, "Cannot paste a folder inside itself.")
            val src = safeInsidePath(session, cleanSrc)
            val dst = safeInsidePath(session, targetRel)
            val qSrc = shellQuote(src)
            val qDst = shellQuote(dst)
            val dstExists = Shell.cmd("[ -e $qDst ]").exec().isSuccess
            val srcIsDir = Shell.cmd("[ -d $qSrc ]").exec().isSuccess
            val dstIsDir = Shell.cmd("[ -d $qDst ]").exec().isSuccess
            if (dstExists && srcIsDir && dstIsDir) {
                return@withLock ActionResult(false, "Folder \"$leaf\" already exists here. Rename or delete it first.")
            }
            val cmd = if (move) "mv -f -- $qSrc $qDst 2>&1" else "cp -rf -- $qSrc $qDst 2>&1"
            val (ok, out) = ShellUtils.runRootWithTimeout(cmd, timeoutSec = 120L)
            if (ok) {
                session.modified = true
                ActionResult(true, "${if (move) "Moved" else "Copied"} $leaf.")
            } else {
                ActionResult(false, "Failed to ${if (move) "move" else "copy"} $leaf: ${out.joinToString(" ").take(160)}")
            }
        }
    }

    suspend fun readTextFilePreview(
        context: Context,
        session: ImageMountSession,
        relFilePath: String,
        maxBytes: Long = MAX_PREVIEW_TEXT_BYTES
    ): Pair<String?, String?> = withContext(Dispatchers.IO) {
        sessionMutex.withLock {
            val src = safeInsidePath(session, relFilePath)
            val qSrc = shellQuote(src)
            val sz = Shell.cmd("stat -c '%s' $qSrc 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: -1L
            if (sz < 0L) return@withLock null to "File not found inside image."
            if (sz > maxBytes) {
                return@withLock null to "File is ${UsbGadgetEngine.formatBytes(sz)} (inline editor supports up to ${UsbGadgetEngine.formatBytes(maxBytes)}). Export it to edit."
            }
            val tmp = File(context.cacheDir, "pb_txt_view_${System.nanoTime()}.tmp")
            try {
                val qTmp = shellQuote(tmp.absolutePath)
                val ok = Shell.cmd("cp -f $qSrc $qTmp 2>/dev/null && chmod 0644 $qTmp 2>/dev/null").exec().isSuccess
                if (!ok || !tmp.exists()) return@withLock null to "Could not read file inside image."
                val bytes = tmp.readBytes()
                when {
                    bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
                        String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE) to null
                    bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
                        String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE) to null
                    bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
                        String(bytes, 3, bytes.size - 3, Charsets.UTF_8) to null
                    bytes.isNotEmpty() && bytes.count { it == 0.toByte() } > bytes.size / 10 ->
                        null to "This looks like a binary file rather than plain text."
                    else -> bytes.toString(Charsets.UTF_8) to null
                }
            } catch (e: Exception) {
                null to (e.message ?: "Could not read file.")
            } finally {
                runCatching { tmp.delete() }
            }
        }
    }

    suspend fun writeTextFile(
        context: Context,
        session: ImageMountSession,
        relFilePath: String,
        content: String
    ): ActionResult = withContext(Dispatchers.IO) {
        sessionMutex.withLock {
            if (session.readOnly) return@withLock ActionResult(false, "Image is mounted read-only.")
            val dst = safeInsidePath(session, relFilePath)
            if (dst == session.mountPoint) return@withLock ActionResult(false, "Invalid target file.")
            val tmp = File(context.cacheDir, "pb_txt_save_${System.nanoTime()}.tmp")
            try {
                tmp.writeText(content, Charsets.UTF_8)
                val newBytes = tmp.length()
                val qTmp = shellQuote(tmp.absolutePath)
                val qDst = shellQuote(dst)
                val existingSz = Shell.cmd("stat -c '%s' $qDst 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
                val freeInImg = Shell.cmd("df -Pk ${shellQuote(session.mountPoint)} 2>/dev/null | awk 'NR==2 {print \$4}'").exec()
                    .out.firstOrNull()?.trim()?.toLongOrNull()?.times(1024L) ?: 0L
                if (freeInImg > 0L && (freeInImg + existingSz) < newBytes + 64L * 1024L) {
                    return@withLock ActionResult(false, "Not enough free space inside image to save (${UsbGadgetEngine.formatBytes(freeInImg)} free).")
                }
                val dstDir = dst.substringBeforeLast('/')
                val leaf = dst.substringAfterLast('/')
                val stageDst = "$dstDir/.${leaf}.pb_tmp_${System.nanoTime()}"
                val qStageDst = shellQuote(stageDst)
                val (ok, out) = ShellUtils.runRootWithTimeout(
                    "cp -f $qTmp $qStageDst 2>&1 && sync 2>/dev/null || true",
                    timeoutSec = 15L
                )
                val writtenSz = Shell.cmd("stat -c '%s' $qStageDst 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: -1L
                if (ok && writtenSz == newBytes) {
                    val (mvOk, mvOut) = ShellUtils.runRootWithTimeout(
                        "mv -f $qStageDst $qDst 2>&1 && sync 2>/dev/null || true",
                        timeoutSec = 10L
                    )
                    val finalSz = if (mvOk) {
                        Shell.cmd("stat -c '%s' $qDst 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: -1L
                    } else -1L
                    if (mvOk && finalSz == newBytes) {
                        session.modified = true
                        ActionResult(true, "Saved ${relFilePath.substringAfterLast('/')}.")
                    } else {
                        ShellUtils.runRootWithTimeout("rm -f $qStageDst 2>/dev/null || true", timeoutSec = 5L)
                        ActionResult(false, "Could not finalize saved file: ${mvOut.joinToString(" ").take(160).ifBlank { "size mismatch ($finalSz != $newBytes)" }}")
                    }
                } else {
                    ShellUtils.runRootWithTimeout("rm -f $qStageDst 2>/dev/null || true", timeoutSec = 5L)
                    ActionResult(false, "Could not save file: ${out.joinToString(" ").take(160).ifBlank { "size mismatch ($writtenSz != $newBytes)" }}")
                }
            } finally {
                runCatching { tmp.delete() }
            }
        }
    }

    suspend fun deleteEntry(session: ImageMountSession, relPath: String): ActionResult =
        withContext(Dispatchers.IO) {
            sessionMutex.withLock {
                if (session.readOnly) return@withLock ActionResult(false, "Image is mounted read-only.")
                val cleanRel = relPath.trim('/')
                if (cleanRel.isEmpty()) return@withLock ActionResult(false, "Cannot delete root directory.")
                val target = safeInsidePath(session, cleanRel)
                if (target == session.mountPoint) return@withLock ActionResult(false, "Cannot delete root directory.")
                val ok = Shell.cmd("rm -rf ${shellQuote(target)} 2>&1").exec().isSuccess
                if (ok) {
                    session.modified = true
                    ActionResult(true, "Deleted ${cleanRel.substringAfterLast('/')}.")
                } else {
                    ActionResult(false, "Could not delete ${cleanRel.substringAfterLast('/')}.")
                }
            }
        }

    suspend fun importFileIntoImage(session: ImageMountSession, hostFilePath: String, relDir: String): ActionResult =
        withContext(Dispatchers.IO) {
            sessionMutex.withLock {
                val imgName = session.imgPath.substringAfterLast('/')
                if (session.readOnly) {
                    val msg = "Cannot copy into $imgName: image is mounted read-only (${session.fsLabel})."
                    AppLog.e("img-import", msg)
                    return@withLock ActionResult(false, msg)
                }
                val resolvedSrc = UsbGadgetEngine.resolveDirectPath(hostFilePath).trimEnd('/')
                if (isSelfImportPath(resolvedSrc, session.imgPath)) {
                    val msg = "Cannot import an image file into itself ($resolvedSrc)."
                    AppLog.e("img-import", msg)
                    return@withLock ActionResult(false, msg)
                }
                val qSrc = shellQuote(resolvedSrc)
                val isDir = Shell.cmd("[ -d $qSrc ]").exec().isSuccess
                val fileName = resolvedSrc.substringAfterLast('/')
                if (fileName.isEmpty() || fileName.any { it in ":*?\"<>|" }) {
                    val msg = "Invalid filename \"$fileName\" for filesystem (${session.fsLabel})."
                    AppLog.e("img-import", msg)
                    return@withLock ActionResult(false, msg)
                }
                val targetRel = if (relDir.trim('/').isEmpty()) fileName else "${relDir.trim('/')}/$fileName"
                val dst = safeInsidePath(session, targetRel)
                val qDst = shellQuote(dst)

                if (isDir) {
                    val dstExists = Shell.cmd("[ -e $qDst ]").exec().isSuccess
                    if (dstExists) {
                        val dstIsDir = Shell.cmd("[ -d $qDst ]").exec().isSuccess
                        val msg = if (dstIsDir) {
                            "Folder \"$fileName\" already exists inside this folder. Rename or delete it first."
                        } else {
                            "A file named \"$fileName\" already exists inside this folder. Rename or delete it first."
                        }
                        AppLog.e("img-import", msg)
                        return@withLock ActionResult(false, msg)
                    }
                    val srcDirBytes = Shell.cmd("du -sk $qSrc 2>/dev/null | awk '{print \$1}'").exec()
                        .out.firstOrNull()?.trim()?.toLongOrNull()?.times(1024L) ?: 0L
                    val (_, rawFreeDir) = VentoyImageBuilder.queryMountSpaceBytes(session.mountPoint)
                    if (rawFreeDir >= 0L && srcDirBytes > rawFreeDir) {
                        val msg = "Not enough free space inside $imgName for folder $fileName (need ${UsbGadgetEngine.formatBytes(srcDirBytes)}, ${UsbGadgetEngine.formatBytes(rawFreeDir)} free)."
                        AppLog.e("img-import", msg)
                        return@withLock ActionResult(false, msg)
                    }
                    AppLog.i("img-import", "Copying folder '$resolvedSrc' (${UsbGadgetEngine.formatBytes(srcDirBytes)}) -> '$dst' [${session.fsLabel}]")
                    val (cpOk, cpLines) = ShellUtils.runRootWithTimeout("cp -rf -- $qSrc $qDst 2>&1", timeoutSec = 300L)
                    if (!cpOk) {
                        val err = cpLines.joinToString(" ").trim().ifBlank { "cp -rf failed" }.take(220)
                        AppLog.e("img-import", "Folder copy FAILED src='$resolvedSrc' dst='$dst' fs='${session.fsLabel}': $err")
                        return@withLock ActionResult(false, "Failed to copy folder $fileName into image: $err")
                    }
                    ShellUtils.runRootWithTimeout("sync 2>/dev/null || true", timeoutSec = 8L)
                    session.modified = true
                    AppLog.i("img-import", "Copied folder '$fileName' into $imgName")
                    return@withLock ActionResult(true, "Copied folder $fileName into image.")
                }

                val srcSize = Shell.cmd("stat -c '%s' $qSrc 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: -1L
                if (srcSize < 0L) {
                    val msg = "Source file not found or unreadable: $resolvedSrc"
                    AppLog.e("img-import", msg)
                    return@withLock ActionResult(false, msg)
                }
                if (session.fsLabel.contains("FAT", ignoreCase = true) && srcSize > 4_294_967_295L) {
                    val msg = "$fileName (${UsbGadgetEngine.formatBytes(srcSize)}) exceeds FAT32's 4 GB single-file limit. Re-format as exFAT or NTFS."
                    AppLog.e("img-import", msg)
                    return@withLock ActionResult(false, msg)
                }

                val existingDst = Shell.cmd("stat -c '%s' $qDst 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
                val (_, rawFree) = VentoyImageBuilder.queryMountSpaceBytes(session.mountPoint)
                val effFree = if (rawFree >= 0L) rawFree + existingDst else -1L
                if (effFree >= 0L && srcSize > effFree) {
                    val msg = "Not enough free space inside $imgName (need ${UsbGadgetEngine.formatBytes(srcSize)}, only ${UsbGadgetEngine.formatBytes(effFree)} free)."
                    AppLog.e("img-import", msg)
                    return@withLock ActionResult(false, msg)
                }
                val imgParentDir = session.imgPath.substringBeforeLast('/')
                val rawHostFree = UsbGadgetEngine.getFreeSpaceBytes(imgParentDir)
                val effHostFree = if (rawHostFree > 0L) rawHostFree + existingDst else -1L
                if (effHostFree in 1L until (srcSize + (64L * 1024L * 1024L))) {
                    val msg = "Not enough free phone storage (${UsbGadgetEngine.formatBytes(effHostFree)} free) to grow sparse image by ${UsbGadgetEngine.formatBytes(srcSize)}."
                    AppLog.e("img-import", msg)
                    return@withLock ActionResult(false, msg)
                }

                AppLog.i("img-import", "Copying '$resolvedSrc' (${UsbGadgetEngine.formatBytes(srcSize)}) -> '$dst' [${session.fsLabel}, imgFree=${UsbGadgetEngine.formatBytes(effFree.coerceAtLeast(0L))}]")
                // Run mount check + cp + sync + stat inside ONE su -mm shell call so namespace/cache stay 100% consistent.
                val qMnt = shellQuote(session.mountPoint)
                val copyScript = """
                    MNT_LINE=${'$'}(awk -v mp=$qMnt '${'$'}2==mp {print; exit}' /proc/mounts 2>/dev/null)
                    if [ -z "${'$'}MNT_LINE" ]; then
                        echo "PB_ERR=Target image is no longer mounted at $qMnt"
                        exit 2
                    fi
                    echo "PB_MNT=${'$'}MNT_LINE"
                    CP_OUT=${'$'}(cp -f -- $qSrc $qDst 2>&1)
                    CP_RC=${'$'}?
                    sync 2>/dev/null || true
                    SZ=${'$'}(stat -c '%s' $qDst 2>/dev/null || echo -1)
                    if [ "${'$'}CP_RC" -eq 0 ] && [ "${'$'}SZ" != "$srcSize" ] && [ "$srcSize" -gt 0 ]; then
                        sleep 1
                        SZ=${'$'}(stat -c '%s' $qDst 2>/dev/null || echo -1)
                        if [ "${'$'}SZ" != "$srcSize" ]; then
                            WC=${'$'}(wc -c < $qDst 2>/dev/null | tr -d ' ')
                            [ "${'$'}WC" = "$srcSize" ] && SZ="${'$'}WC"
                        fi
                    fi
                    echo "PB_CP_RC=${'$'}CP_RC"
                    echo "PB_WROTE=${'$'}SZ"
                    [ -n "${'$'}CP_OUT" ] && echo "PB_CP_OUT=${'$'}CP_OUT"
                    [ "${'$'}CP_RC" -eq 0 ] && [ "${'$'}SZ" = "$srcSize" ]
                """.trimIndent()
                val (cpOk, cpLines) = ShellUtils.runRootWithTimeout(copyScript, timeoutSec = 300L)
                var copiedSz = -1L
                var cpRc = -1
                var cpOut = ""
                var mntLine = ""
                var pbErr = ""
                cpLines.forEach { raw ->
                    when {
                        raw.startsWith("PB_WROTE=") -> copiedSz = raw.removePrefix("PB_WROTE=").trim().toLongOrNull() ?: -1L
                        raw.startsWith("PB_CP_RC=") -> cpRc = raw.removePrefix("PB_CP_RC=").trim().toIntOrNull() ?: -1
                        raw.startsWith("PB_CP_OUT=") -> cpOut = raw.removePrefix("PB_CP_OUT=").trim()
                        raw.startsWith("PB_MNT=") -> mntLine = raw.removePrefix("PB_MNT=").trim()
                        raw.startsWith("PB_ERR=") -> pbErr = raw.removePrefix("PB_ERR=").trim()
                    }
                }
                if (mntLine.isNotBlank()) AppLog.i("img-import", "Mount state: $mntLine")
                if (!cpOk || copiedSz != srcSize) {
                    val fallbackText = cpLines.filterNot { it.startsWith("PB_") }.joinToString(" ").trim()
                    val reason = listOf(pbErr, cpOut, fallbackText).firstOrNull { it.isNotBlank() }
                        ?: "cpRc=$cpRc, src=${srcSize}B, wrote=${copiedSz.coerceAtLeast(0L)}B, fs=${session.fsLabel}"
                    AppLog.e("img-import", "Copy FAILED src='$resolvedSrc' dst='$dst' fs='${session.fsLabel}': $reason")
                    ShellUtils.runRootWithTimeout("rm -f $qDst 2>/dev/null || true", timeoutSec = 8L)
                    return@withLock ActionResult(
                        false,
                        "Failed to copy $fileName into image (wrote ${UsbGadgetEngine.formatBytes(copiedSz.coerceAtLeast(0L))}): ${reason.take(220)}"
                    )
                }
                session.modified = true
                AppLog.i("img-import", "Copied '$fileName' (${UsbGadgetEngine.formatBytes(srcSize)}) into $imgName")
                ActionResult(true, "Copied $fileName (${UsbGadgetEngine.formatBytes(srcSize)}) into image.")
            }
        }

    suspend fun exportFileFromImage(
        context: Context,
        session: ImageMountSession,
        relFilePath: String,
        destHostDir: String
    ): ActionResult = withContext(Dispatchers.IO) {
        sessionMutex.withLock {
            val src = safeInsidePath(session, relFilePath)
            val qSrc = shellQuote(src)
            val isDir = Shell.cmd("[ -d $qSrc ]").exec().isSuccess
            val safeDir = UsbGadgetEngine.resolveDirectPath(destHostDir).trimEnd('/')
            val rawLeaf = relFilePath.replace('\\', '/').substringAfterLast('/').trim()
            if (rawLeaf.isEmpty() || rawLeaf == "." || rawLeaf == ".." || rawLeaf.any { it.code < 0x20 }) {
                return@withLock ActionResult(false, "Refused to export invalid filename.")
            }
            val dst = "$safeDir/$rawLeaf"
            if (!ShellSafety.isStrictChildPath(safeDir, dst)) {
                return@withLock ActionResult(false, "Refused to export outside destination folder.")
            }
            val qDst = shellQuote(dst)
            if (isDir) {
                val srcFolderBytes = Shell.cmd("du -sk $qSrc 2>/dev/null | awk '{print \$1}'").exec()
                    .out.firstOrNull()?.trim()?.toLongOrNull()?.times(1024L) ?: 0L
                val rawFreeHostDir = UsbGadgetEngine.getFreeSpaceBytes(safeDir)
                if (rawFreeHostDir > 0L && srcFolderBytes > 0L && rawFreeHostDir < srcFolderBytes + 32L * 1024L * 1024L) {
                    return@withLock ActionResult(false, "Not enough free phone storage for folder export (${UsbGadgetEngine.formatBytes(rawFreeHostDir)} free).")
                }
                if (Shell.cmd("[ -e $qDst ]").exec().isSuccess) {
                    return@withLock ActionResult(false, "Folder \"$rawLeaf\" already exists in destination. Rename or delete it first.")
                }
                val (cpOk, _) = ShellUtils.runRootWithTimeout("mkdir -p ${shellQuote(safeDir)} && cp -rf $qSrc $qDst 2>&1", timeoutSec = 300L)
                if (!cpOk) {
                    Shell.cmd("rm -rf $qDst 2>/dev/null || true").exec()
                    return@withLock ActionResult(false, "Folder export failed for $rawLeaf.")
                }
                UsbGadgetEngine.fixUserStoragePermissionsRecursive(context, dst)
                return@withLock ActionResult(true, "Exported folder $rawLeaf to ${UsbGadgetEngine.friendlyFolderName(safeDir)}.")
            }
            val srcSize = Shell.cmd("stat -c '%s' $qSrc 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: -1L
            if (srcSize < 0L) return@withLock ActionResult(false, "File not found inside image.")
            val existingHostDst = Shell.cmd("stat -c '%s' $qDst 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
            val rawFreeHost = UsbGadgetEngine.getFreeSpaceBytes(safeDir)
            val effFreeHost = if (rawFreeHost > 0L) rawFreeHost + existingHostDst else 0L
            if (effFreeHost in 1L until (srcSize + (32L * 1024L * 1024L))) {
                return@withLock ActionResult(false, "Not enough free phone storage (${UsbGadgetEngine.formatBytes(effFreeHost)} free).")
            }
            val (cpOk, _) = ShellUtils.runRootWithTimeout("mkdir -p ${shellQuote(safeDir)} && cp -f $qSrc $qDst 2>&1", timeoutSec = 300L)
            val copiedSz = Shell.cmd("stat -c '%s' $qDst 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: -1L
            if (!cpOk || copiedSz != srcSize) {
                Shell.cmd("rm -f $qDst 2>/dev/null || true").exec()
                return@withLock ActionResult(false, "Export failed for $rawLeaf.")
            }
            UsbGadgetEngine.fixUserStoragePermissions(context, safeDir, isDir = true)
            UsbGadgetEngine.fixUserStoragePermissions(context, dst, isDir = false)
            if (copiedSz > 0L) UsbGadgetEngine.syncMediaStoreFileSize(context, dst, copiedSz)
            ActionResult(true, "Exported $rawLeaf to ${UsbGadgetEngine.friendlyFolderName(safeDir)}.")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ImageExplorerSheet(
    imgFile: ImageFile,
    isMountedToPc: Boolean,
    defaultExportDir: String,
    onDismiss: () -> Unit,
    onUnmountFirst: () -> Unit,
    onImageModified: () -> Unit,
    onMessage: (String, Boolean) -> Unit,
    onBusyChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val dateFmt = remember { SimpleDateFormat("MMM d", Locale.US) }

    var partitions by remember(imgFile.path) { mutableStateOf<List<ImagePartitionSlice>>(emptyList()) }
    var activePartitionIndex by remember(imgFile.path) { mutableIntStateOf(0) }
    var session by remember { mutableStateOf<ImageMountSession?>(null) }
    var openError by remember { mutableStateOf<String?>(null) }
    var openStage by remember { mutableStateOf("Opening image…") }
    var openAttemptNonce by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var opBusy by remember { mutableStateOf(false) }
    var opLabel by remember { mutableStateOf("") }

    var currentRelDir by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<ImageExplorerEntry>>(emptyList()) }
    var spaceTotal by remember { mutableStateOf(0L) }
    var spaceFree by remember { mutableStateOf(0L) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var anyPartitionModified by remember { mutableStateOf(false) }

    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(ExplorerSortMode.NAME) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var clipboard by remember { mutableStateOf<ExplorerClipboard?>(null) }

    var showImportPicker by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<ImageExplorerEntry?>(null) }
    var pendingRename by remember { mutableStateOf<ImageExplorerEntry?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var fallbackActionTarget by remember { mutableStateOf<ImageExplorerEntry?>(null) }
    var selectedRelPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    var previewEntry by remember { mutableStateOf<ImageExplorerEntry?>(null) }
    var previewContent by remember { mutableStateOf("") }
    var previewOriginal by remember { mutableStateOf("") }
    var previewEditing by remember { mutableStateOf(false) }
    var previewError by remember { mutableStateOf<String?>(null) }
    var previewLoading by remember { mutableStateOf(false) }
    var previewSaving by remember { mutableStateOf(false) }
    var previewCopied by remember { mutableStateOf(false) }

    val multiSelectMode = selectedRelPaths.isNotEmpty()
    LaunchedEffect(currentRelDir, entries) {
        val valid = entries.map { it.relPath }.toSet()
        selectedRelPaths = selectedRelPaths.intersect(valid)
    }
    LaunchedEffect(opBusy) { onBusyChanged(opBusy) }

    // Open image with partition probing & isolated timeout mount
    LaunchedEffect(imgFile.path, isMountedToPc, activePartitionIndex, openAttemptNonce) {
        if (isMountedToPc) {
            val prev = session
            if (prev != null) {
                if (prev.modified) anyPartitionModified = true
                session = null
                ImageLoopExplorer.closeSession(context, prev)
            }
            loading = false
            return@LaunchedEffect
        }
        loading = true
        openError = null
        openStage = "Reading partition table…"
        val prev = session
        if (prev != null) {
            if (prev.modified) anyPartitionModified = true
            session = null
            ImageLoopExplorer.closeSession(context, prev)
        }
        if (partitions.isEmpty()) {
            val (found, total) = ImageLoopExplorer.probePartitions(context, imgFile.path)
            if (total < 65_536L || found.isEmpty()) {
                openError = "Image file not found or too small to contain a filesystem."
                loading = false
                return@LaunchedEffect
            }
            partitions = found
        }
        val targetSlice = partitions.getOrNull(activePartitionIndex) ?: partitions.firstOrNull()
        val (sess, err) = ImageLoopExplorer.openSession(
            context = context,
            imgPath = imgFile.path,
            preferredSlice = targetSlice,
            onStage = { st -> openStage = st }
        )
        session = sess
        openError = err
        currentRelDir = ""
        searchQuery = ""
        selectedRelPaths = emptySet()
        clipboard = null
        entries = emptyList()
        spaceTotal = 0L
        spaceFree = 0L
        loading = false
    }

    LaunchedEffect(session, currentRelDir, reloadNonce) {
        val s = session ?: return@LaunchedEffect
        loading = true
        val (list, space) = ImageLoopExplorer.listDir(s, currentRelDir)
        entries = list
        spaceTotal = space.first
        spaceFree = space.second
        loading = false
    }

    DisposableEffect(imgFile.path) {
        onDispose {
            val activeSession = session
            val wasAnyMod = anyPartitionModified || activeSession?.modified == true
            session = null
            onBusyChanged(false)
            if (activeSession != null) {
                ImageLoopExplorer.closeSessionAsync(
                    context = context.applicationContext,
                    session = activeSession,
                    onClosed = if (wasAnyMod) ({ onImageModified() }) else null
                )
            } else if (wasAnyMod) {
                onImageModified()
            }
        }
    }

    val visibleEntries = remember(entries, searchQuery, sortMode) {
        val q = searchQuery.trim().lowercase()
        val filtered = if (q.isEmpty()) entries else entries.filter { it.name.lowercase().contains(q) }
        when (sortMode) {
            ExplorerSortMode.NAME -> filtered.sortedWith(compareBy<ImageExplorerEntry> { !it.isDirectory }.thenBy { it.name.lowercase() })
            ExplorerSortMode.SIZE -> filtered.sortedWith(compareBy<ImageExplorerEntry> { !it.isDirectory }.thenByDescending { it.sizeBytes }.thenBy { it.name.lowercase() })
            ExplorerSortMode.DATE -> filtered.sortedWith(compareBy<ImageExplorerEntry> { !it.isDirectory }.thenByDescending { it.modifiedEpochSec }.thenBy { it.name.lowercase() })
        }
    }

    fun closeCleanly() {
        val activeSession = session
        session = null
        scope.launch {
            opBusy = true
            opLabel = "Closing image…"
            val wasMod = anyPartitionModified || activeSession?.modified == true
            anyPartitionModified = false
            ImageLoopExplorer.closeSession(context, activeSession)
            opBusy = false
            if (wasMod) onImageModified()
            onDismiss()
        }
    }

    val canStepUp = currentRelDir.isNotEmpty()
    BackHandler(enabled = !opBusy && canStepUp) {
        currentRelDir = currentRelDir.substringBeforeLast('/', "")
        searchQuery = ""
    }

    PocketModalBottomSheet(
        onDismissRequest = { if (!opBusy) closeCleanly() },
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { !opBusy }
        ),
        containerColor = PocketColors.surfaceCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            PocketSheetHeader(
                icon = Icons.Rounded.FolderOpen,
                tint = PocketColors.infoBlue,
                iconBg = PocketColors.infoBlueBg,
                title = "Image File Explorer",
                subtitle = session?.let { "${imgFile.name} · ${it.schemeLabel} (${it.fsLabel})" } ?: imgFile.name,
                subtitleMono = true,
                trailing = if (session != null && !opBusy) {
                    {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { reloadNonce++ }) {
                                Icon(Icons.Rounded.Refresh, "Refresh", tint = PocketColors.textSecondary, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                } else null
            )

            // Multi-Partition Switcher when GPT/MBR has >1 partition (e.g. Data + EFI)
            if (partitions.size > 1 && !isMountedToPc) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    partitions.forEachIndexed { idx, part ->
                        val active = idx == activePartitionIndex
                        Surface(
                            modifier = Modifier.bounceClick(enabled = !opBusy && !loading) {
                                if (activePartitionIndex != idx) activePartitionIndex = idx
                            },
                            shape = RoundedCornerShape(PocketTokens.PillRadius),
                            color = if (active) PocketColors.accentBg else PocketColors.surfaceInput,
                            border = BorderStroke(PocketTokens.CardBorderWidth, if (active) PocketColors.accent else PocketColors.border)
                        ) {
                            Text(
                                text = "${part.schemeLabel} · ${UsbGadgetEngine.formatBytes(part.sizeBytes)}",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) PocketColors.accentSoft else PocketColors.textSecondary
                            )
                        }
                    }
                }
            }

            val currentSess = session
            if (isMountedToPc) {
                Surface(shape = RoundedCornerShape(PocketTokens.InnerCardRadius), color = PocketColors.warningBg, border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.warning)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.WarningAmber, null, tint = PocketColors.warning, modifier = Modifier.size(19.dp))
                            Text("Drive Mounted to PC", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                        }
                        Text("Unmount this .img from your PC before mounting it on-phone to prevent filesystem corruption.", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                        Button(
                            onClick = onUnmountFirst,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                            colors = ButtonDefaults.buttonColors(containerColor = PocketColors.danger, contentColor = PocketColors.onDanger)
                        ) {
                            Icon(Icons.Rounded.Eject, null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Unmount Drive Now", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else if (openError != null) {
                Surface(shape = RoundedCornerShape(PocketTokens.InnerCardRadius), color = PocketColors.dangerBg, border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.danger)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(openError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                        OutlinedButton(
                            onClick = { openAttemptNonce++ },
                            shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                            border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.danger)
                        ) {
                            Icon(Icons.Rounded.Refresh, null, tint = PocketColors.textPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry", color = PocketColors.textPrimary)
                        }
                    }
                }
            } else if (currentSess != null) {
                // Used / Total Space Bar
                if (spaceTotal > 0L && spaceFree >= 0L) {
                    val used = (spaceTotal - spaceFree).coerceAtLeast(0L)
                    val frac = (used.toFloat() / spaceTotal.toFloat()).coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "${UsbGadgetEngine.formatBytes(used)} used of ${UsbGadgetEngine.formatBytes(spaceTotal)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = PocketColors.textMuted
                            )
                            Text(
                                "${UsbGadgetEngine.formatBytes(spaceFree)} free",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (frac > 0.9f) PocketColors.warning else PocketColors.success
                            )
                        }
                        LinearProgressIndicator(
                            progress = { frac },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)),
                            color = if (frac > 0.9f) PocketColors.warning else PocketColors.accent,
                            trackColor = PocketColors.surfaceSubtle
                        )
                    }
                }

                // Tappable Breadcrumbs
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val segments = currentRelDir.trim('/').split('/').filter { it.isNotEmpty() }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (segments.isEmpty()) PocketColors.accentBg else PocketColors.surfaceInput,
                        modifier = Modifier.clickable { currentRelDir = ""; searchQuery = "" }
                    ) {
                        Text(
                            "Root",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (segments.isEmpty()) PocketColors.accentSoft else PocketColors.textSecondary
                        )
                    }
                    segments.forEachIndexed { idx, seg ->
                        Icon(Icons.Rounded.ChevronRight, null, tint = PocketColors.textMuted, modifier = Modifier.size(14.dp))
                        val isLast = idx == segments.lastIndex
                        val targetPath = segments.take(idx + 1).joinToString("/")
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isLast) PocketColors.accentBg else PocketColors.surfaceInput,
                            modifier = Modifier.clickable { currentRelDir = targetPath; searchQuery = "" }
                        ) {
                            Text(
                                seg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isLast) PocketColors.accentSoft else PocketColors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Search + Sort Toolbar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search folder…", style = MaterialTheme.typography.bodySmall) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = PocketColors.textMuted, modifier = Modifier.size(16.dp)) },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, "Clear", tint = PocketColors.textMuted, modifier = Modifier.size(16.dp))
                                }
                            }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(PocketTokens.InnerCardRadius),
                        colors = pocketTextFieldColors()
                    )
                    Box {
                        Surface(
                            modifier = Modifier.bounceClick { sortMenuOpen = true },
                            shape = RoundedCornerShape(PocketTokens.InnerCardRadius),
                            color = PocketColors.surfaceInput,
                            border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Sort, "Sort", tint = PocketColors.textSecondary, modifier = Modifier.size(16.dp))
                                Text(sortMode.label, style = MaterialTheme.typography.labelSmall, color = PocketColors.textPrimary)
                            }
                        }
                        DropdownMenu(
                            expanded = sortMenuOpen,
                            onDismissRequest = { sortMenuOpen = false },
                            modifier = Modifier.background(PocketColors.surfaceCard)
                        ) {
                            ExplorerSortMode.entries.forEach { m ->
                                DropdownMenuItem(
                                    text = { Text("Sort by ${m.label}", color = if (sortMode == m) PocketColors.accentSoft else PocketColors.textPrimary) },
                                    onClick = { sortMode = m; sortMenuOpen = false }
                                )
                            }
                        }
                    }
                }

                // Actions Bar (Import / New Folder / Paste)
                if (!currentSess.readOnly) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { showImportPicker = true },
                            enabled = !opBusy,
                            modifier = Modifier.weight(1.2f).height(42.dp),
                            shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Import", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { newFolderName = ""; showNewFolderDialog = true },
                            enabled = !opBusy,
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, null, tint = PocketColors.accentSoft, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Folder", style = MaterialTheme.typography.labelMedium, color = PocketColors.textPrimary)
                        }
                        clipboard?.let { clip ->
                            Button(
                                onClick = {
                                    scope.launch {
                                        opBusy = true
                                        val failed = mutableListOf<String>()
                                        var ok = 0
                                        for ((idx, srcRel) in clip.relPaths.withIndex()) {
                                            opLabel = "${if (clip.isCut) "Moving" else "Copying"} ${idx + 1}/${clip.relPaths.size}…"
                                            if (ImageLoopExplorer.copyOrMoveInside(currentSess, srcRel, currentRelDir, clip.isCut).success) {
                                                ok++
                                            } else {
                                                failed.add(srcRel)
                                            }
                                        }
                                        clipboard = if (failed.isEmpty()) null else clip.copy(relPaths = failed)
                                        opBusy = false
                                        onMessage("${if (clip.isCut) "Moved" else "Copied"} $ok/${clip.relPaths.size} item(s).", ok == 0)
                                        reloadNonce++
                                    }
                                },
                                enabled = !opBusy,
                                modifier = Modifier.height(42.dp),
                                shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = PocketColors.infoBlueBg, contentColor = PocketColors.infoBlue)
                            ) {
                                Icon(Icons.Rounded.ContentPaste, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Paste (${clip.relPaths.size})", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                // Multi-Select Action Bar
                AnimatedVisibility(visible = multiSelectMode) {
                    val selEntries = remember(entries, selectedRelPaths) { entries.filter { it.relPath in selectedRelPaths } }
                    Surface(
                        shape = RoundedCornerShape(PocketTokens.InnerCardRadius),
                        color = PocketColors.accentBg,
                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.accent)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${selEntries.size} selected", style = MaterialTheme.typography.labelLarge, color = PocketColors.accentSoft)
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "All",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = PocketColors.accentSoft,
                                        modifier = Modifier.clickable { selectedRelPaths = visibleEntries.map { it.relPath }.toSet() }.padding(4.dp)
                                    )
                                    Text(
                                        "Cancel",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = PocketColors.textPrimary,
                                        modifier = Modifier.clickable { selectedRelPaths = emptySet() }.padding(4.dp)
                                    )
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (!currentSess.readOnly) {
                                    Surface(
                                        modifier = Modifier.weight(1f).bounceClick {
                                            clipboard = ExplorerClipboard(selEntries.map { it.relPath }, isCut = false)
                                            selectedRelPaths = emptySet()
                                            onMessage("Copied ${selEntries.size} item(s). Open destination folder and tap Paste.", false)
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = PocketColors.surfaceCard,
                                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                                    ) {
                                        Row(modifier = Modifier.padding(vertical = 7.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.ContentCopy, null, tint = PocketColors.textPrimary, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("Copy", style = MaterialTheme.typography.labelSmall, color = PocketColors.textPrimary)
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier.weight(1f).bounceClick {
                                            clipboard = ExplorerClipboard(selEntries.map { it.relPath }, isCut = true)
                                            selectedRelPaths = emptySet()
                                            onMessage("Cut ${selEntries.size} item(s). Open destination folder and tap Paste.", false)
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = PocketColors.surfaceCard,
                                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                                    ) {
                                        Row(modifier = Modifier.padding(vertical = 7.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.ContentCut, null, tint = PocketColors.textPrimary, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("Move", style = MaterialTheme.typography.labelSmall, color = PocketColors.textPrimary)
                                        }
                                    }
                                }
                                Surface(
                                    modifier = Modifier.weight(1f).bounceClick(enabled = !opBusy) {
                                        val toExport = selEntries
                                        selectedRelPaths = emptySet()
                                        scope.launch {
                                            opBusy = true
                                            var ok = 0
                                            val fails = mutableListOf<String>()
                                            for ((idx, item) in toExport.withIndex()) {
                                                opLabel = "Exporting ${idx + 1}/${toExport.size}: ${item.name}"
                                                val r = ImageLoopExplorer.exportFileFromImage(context, currentSess, item.relPath, defaultExportDir)
                                                if (r.success) ok++ else fails.add(item.name)
                                            }
                                            opBusy = false
                                            val msg = if (fails.isEmpty()) {
                                                "Exported $ok item(s) to ${UsbGadgetEngine.friendlyFolderName(defaultExportDir)}."
                                            } else {
                                                "Exported $ok/${toExport.size}. Failed: ${fails.take(2).joinToString(", ")}"
                                            }
                                            onMessage(msg, ok == 0)
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = PocketColors.infoBlueBg,
                                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.infoBlue)
                                ) {
                                    Row(modifier = Modifier.padding(vertical = 7.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.CloudDownload, null, tint = PocketColors.infoBlue, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Export", style = MaterialTheme.typography.labelSmall, color = PocketColors.infoBlue)
                                    }
                                }
                                if (!currentSess.readOnly) {
                                    Surface(
                                        modifier = Modifier.weight(1f).bounceClick(enabled = !opBusy) { showBatchDeleteConfirm = true },
                                        shape = RoundedCornerShape(8.dp),
                                        color = PocketColors.dangerBg,
                                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.danger)
                                    ) {
                                        Row(modifier = Modifier.padding(vertical = 7.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.DeleteOutline, null, tint = PocketColors.danger, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("Delete", style = MaterialTheme.typography.labelSmall, color = PocketColors.danger)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                PocketHairlineDivider()

                // Flat Modern File List
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (loading || opBusy) {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp), color = PocketColors.accent)
                                Text(
                                    if (opBusy) opLabel.ifBlank { "Working…" } else "Loading folder…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PocketColors.textSecondary
                                )
                            }
                        }
                    } else if (visibleEntries.isEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    if (searchQuery.isNotBlank()) "No items matched \"$searchQuery\"" else "This folder is empty",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = PocketColors.textSecondary
                                )
                                if (searchQuery.isNotBlank()) {
                                    TextButton(onClick = { searchQuery = "" }) {
                                        Text("Clear Search", color = PocketColors.accentSoft)
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn {
                            items(visibleEntries, key = { it.relPath }) { item ->
                                val isSel = item.relPath in selectedRelPaths
                                val canPreview = !item.isDirectory && ImageLoopExplorer.isPreviewableTextFile(item.name)
                                val dateStr = if (item.modifiedEpochSec > 0L) dateFmt.format(Date(item.modifiedEpochSec * 1000L)) else ""
                                var rowMenuOpen by remember(item.relPath) { mutableStateOf(false) }

                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(if (isSel) PocketColors.accentBg.copy(alpha = 0.5f) else PocketColors.surfaceCard)
                                            .combinedClickable(
                                                onClick = {
                                                    if (multiSelectMode) {
                                                        selectedRelPaths = if (isSel) selectedRelPaths - item.relPath else selectedRelPaths + item.relPath
                                                    } else if (item.isDirectory) {
                                                        currentRelDir = item.relPath
                                                        searchQuery = ""
                                                    } else if (canPreview) {
                                                        previewEntry = item
                                                        previewContent = ""
                                                        previewOriginal = ""
                                                        previewEditing = false
                                                        previewError = null
                                                        previewCopied = false
                                                        previewLoading = true
                                                        scope.launch {
                                                            val (txt, err) = ImageLoopExplorer.readTextFilePreview(context, currentSess, item.relPath)
                                                            previewContent = txt.orEmpty()
                                                            previewOriginal = txt.orEmpty()
                                                            previewError = err
                                                            previewLoading = false
                                                        }
                                                    } else {
                                                        fallbackActionTarget = item
                                                    }
                                                },
                                                onLongClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    selectedRelPaths = if (isSel) selectedRelPaths - item.relPath else selectedRelPaths + item.relPath
                                                }
                                            )
                                            .padding(horizontal = 4.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (multiSelectMode) {
                                            Icon(
                                                imageVector = if (isSel) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                                contentDescription = "Select",
                                                tint = if (isSel) PocketColors.accent else PocketColors.textMuted,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        } else {
                                            when {
                                                item.isDirectory -> Icon(Icons.Rounded.Folder, null, tint = PocketColors.accentSoft, modifier = Modifier.size(22.dp))
                                                canPreview -> Icon(Icons.Rounded.Code, null, tint = PocketColors.infoBlue, modifier = Modifier.size(22.dp))
                                                else -> PocketOsIcon(IsoInspector.quickGuessByName(item.name), item.name, modifier = Modifier.size(22.dp))
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                            Text(item.name, style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            val meta = buildString {
                                                append(if (item.isDirectory) "Folder" else UsbGadgetEngine.formatBytes(item.sizeBytes))
                                                if (dateStr.isNotEmpty()) append(" · $dateStr")
                                                if (canPreview) append(if (currentSess.readOnly) " · View" else " · Edit")
                                            }
                                            Text(meta, style = PocketColors.monoStyle, color = PocketColors.textMuted)
                                        }
                                        if (!multiSelectMode) {
                                            if (item.isDirectory) {
                                                Icon(Icons.Rounded.ChevronRight, null, tint = PocketColors.textMuted, modifier = Modifier.size(18.dp))
                                            }
                                            Box {
                                                IconButton(onClick = { rowMenuOpen = true }, modifier = Modifier.size(44.dp)) {
                                                    Icon(Icons.Rounded.MoreVert, "Actions", tint = PocketColors.textSecondary, modifier = Modifier.size(18.dp))
                                                }
                                                DropdownMenu(
                                                    expanded = rowMenuOpen,
                                                    onDismissRequest = { rowMenuOpen = false },
                                                    modifier = Modifier.background(PocketColors.surfaceCard)
                                                ) {
                                                    DropdownMenuItem(
                                                        text = { Text(if (item.isDirectory) "Export Folder" else "Export to Phone", color = PocketColors.textPrimary) },
                                                        leadingIcon = { Icon(Icons.Rounded.CloudDownload, null, tint = PocketColors.infoBlue, modifier = Modifier.size(17.dp)) },
                                                        onClick = {
                                                            rowMenuOpen = false
                                                            scope.launch {
                                                                opBusy = true
                                                                opLabel = "Exporting ${item.name}…"
                                                                val res = ImageLoopExplorer.exportFileFromImage(context, currentSess, item.relPath, defaultExportDir)
                                                                opBusy = false
                                                                onMessage(res.userMessage, !res.success)
                                                            }
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Select Multiple", color = PocketColors.textPrimary) },
                                                        leadingIcon = { Icon(Icons.Rounded.SelectAll, null, tint = PocketColors.accentSoft, modifier = Modifier.size(17.dp)) },
                                                        onClick = { rowMenuOpen = false; selectedRelPaths = setOf(item.relPath) }
                                                    )
                                                    if (!currentSess.readOnly) {
                                                        DropdownMenuItem(
                                                            text = { Text("Copy", color = PocketColors.textPrimary) },
                                                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, tint = PocketColors.textSecondary, modifier = Modifier.size(17.dp)) },
                                                            onClick = {
                                                                rowMenuOpen = false
                                                                clipboard = ExplorerClipboard(listOf(item.relPath), isCut = false)
                                                                onMessage("Copied ${item.name}. Navigate and tap Paste.", false)
                                                            }
                                                        )
                                                        DropdownMenuItem(
                                                            text = { Text("Move / Cut", color = PocketColors.textPrimary) },
                                                            leadingIcon = { Icon(Icons.Rounded.ContentCut, null, tint = PocketColors.textSecondary, modifier = Modifier.size(17.dp)) },
                                                            onClick = {
                                                                rowMenuOpen = false
                                                                clipboard = ExplorerClipboard(listOf(item.relPath), isCut = true)
                                                                onMessage("Cut ${item.name}. Navigate and tap Paste.", false)
                                                            }
                                                        )
                                                        DropdownMenuItem(
                                                            text = { Text("Rename", color = PocketColors.textPrimary) },
                                                            leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null, tint = PocketColors.accentSoft, modifier = Modifier.size(17.dp)) },
                                                            onClick = {
                                                                rowMenuOpen = false
                                                                renameInput = item.name
                                                                pendingRename = item
                                                            }
                                                        )
                                                        DropdownMenuItem(
                                                            text = { Text("Delete", color = PocketColors.danger) },
                                                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = PocketColors.danger, modifier = Modifier.size(17.dp)) },
                                                            onClick = { rowMenuOpen = false; pendingDelete = item }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    PocketHairlineDivider()
                                }
                            }
                        }
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(color = PocketColors.accent)
                        Text(openStage, style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                    }
                }
            }

            OutlinedButton(
                onClick = { if (!opBusy) closeCleanly() else onDismiss() },
                enabled = !opBusy,
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp).height(PocketTokens.SecondaryButtonHeight + 4.dp),
                shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
            ) {
                Text(
                    if (session?.readOnly == true || session == null) "Close" else "Save & Close Image",
                    color = PocketColors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    // Fallback Action Sheet for binary / non-previewable files
    fallbackActionTarget?.let { item ->
        val activeSess = session
        PocketModalBottomSheet(
            onDismissRequest = { fallbackActionTarget = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = PocketColors.surfaceCard
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PocketSheetHeader(
                    icon = Icons.AutoMirrored.Rounded.InsertDriveFile,
                    tint = PocketColors.textSecondary,
                    iconBg = PocketColors.surfaceSubtle,
                    title = item.name,
                    subtitle = "${UsbGadgetEngine.formatBytes(item.sizeBytes)} · Binary file",
                    subtitleMono = true
                )
                if (activeSess != null) {
                    Button(
                        onClick = {
                            fallbackActionTarget = null
                            scope.launch {
                                opBusy = true
                                opLabel = "Exporting ${item.name}…"
                                val res = ImageLoopExplorer.exportFileFromImage(context, activeSess, item.relPath, defaultExportDir)
                                opBusy = false
                                onMessage(res.userMessage, !res.success)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(PocketTokens.PrimaryButtonHeight),
                        shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                        colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                    ) {
                        Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export to ${UsbGadgetEngine.friendlyFolderName(defaultExportDir)}", fontWeight = FontWeight.SemiBold)
                    }
                    if (!activeSess.readOnly) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { fallbackActionTarget = null; renameInput = item.name; pendingRename = item },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                                border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                            ) { Text("Rename", color = PocketColors.textPrimary) }
                            OutlinedButton(
                                onClick = { fallbackActionTarget = null; pendingDelete = item },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                                border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.danger)
                            ) { Text("Delete", color = PocketColors.danger) }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    val importSess = session
    if (showImportPicker && importSess != null) {
        RootSingleFilePickerSheet(
            title = "Import File Into .img",
            subtitle = "Choose any file on your phone to copy into /${currentRelDir.trim('/')}",
            allowedExtensions = emptySet(),
            initialDir = defaultExportDir,
            onDismiss = { showImportPicker = false },
            onSelectFile = { chosenPath ->
                showImportPicker = false
                scope.launch {
                    opBusy = true
                    opLabel = "Importing ${chosenPath.substringAfterLast('/')}…"
                    val res = ImageLoopExplorer.importFileIntoImage(importSess, chosenPath, currentRelDir)
                    opBusy = false
                    onMessage(res.userMessage, !res.success)
                    reloadNonce++
                }
            }
        )
    }

    val mkdirSess = session
    if (showNewFolderDialog && mkdirSess != null) {
        val safePreview = ImageLoopExplorer.sanitizeFolderName(newFolderName)
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            containerColor = PocketColors.surfaceCard,
            title = { Text("Create Folder Inside .img", color = PocketColors.textPrimary) },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it.replace("/", "").replace("\\", "") },
                    label = { Text("Folder name") },
                    placeholder = { Text("e.g., Drivers") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = pocketTextFieldColors()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNewFolderDialog = false
                        val folderToMake = safePreview
                        newFolderName = ""
                        scope.launch {
                            opBusy = true
                            opLabel = "Creating folder…"
                            val res = ImageLoopExplorer.createDir(mkdirSess, currentRelDir, folderToMake)
                            opBusy = false
                            onMessage(res.userMessage, !res.success)
                            reloadNonce++
                        }
                    },
                    enabled = safePreview.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) { Text("Create", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel", color = PocketColors.textSecondary) }
            }
        )
    }

    pendingRename?.let { item ->
        val activeSess = session
        val sanitized = ImageLoopExplorer.sanitizeEntryName(renameInput)
        PocketModalBottomSheet(
            onDismissRequest = { pendingRename = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = PocketColors.surfaceCard
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PocketSheetHeader(
                    icon = Icons.Rounded.DriveFileRenameOutline,
                    tint = PocketColors.accentSoft,
                    iconBg = PocketColors.accentBg,
                    title = "Rename Inside Image",
                    subtitle = item.name,
                    subtitleMono = true
                )
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it.replace("/", "").replace("\\", "") },
                    label = { Text("New name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(PocketTokens.InnerCardRadius),
                    colors = pocketTextFieldColors()
                )
                Button(
                    onClick = {
                        val targetName = sanitized
                        pendingRename = null
                        if (activeSess != null && targetName.isNotEmpty()) {
                            scope.launch {
                                opBusy = true
                                opLabel = "Renaming…"
                                val res = ImageLoopExplorer.renameEntry(activeSess, item.relPath, targetName)
                                opBusy = false
                                onMessage(res.userMessage, !res.success)
                                reloadNonce++
                            }
                        }
                    },
                    enabled = sanitized.isNotEmpty() && sanitized != item.name,
                    modifier = Modifier.fillMaxWidth().height(PocketTokens.PrimaryButtonHeight),
                    shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) {
                    Text("Rename", fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }

    // Inline Text Viewer + Editor (Edit & Save writable files inside .img!)
    previewEntry?.let { entry ->
        val activeSess = session
        val isDirty = previewContent != previewOriginal
        var confirmDiscardEditor by remember(entry.relPath) { mutableStateOf(false) }
        PocketModalBottomSheet(
            onDismissRequest = {
                if (previewSaving) return@PocketModalBottomSheet
                if (isDirty) confirmDiscardEditor = true else previewEntry = null
            },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = PocketColors.surfaceCard
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PocketSheetHeader(
                    icon = if (previewEditing) Icons.Rounded.Edit else Icons.Rounded.Code,
                    tint = PocketColors.infoBlue,
                    iconBg = PocketColors.infoBlueBg,
                    title = entry.name,
                    subtitle = when {
                        activeSess?.readOnly == true -> "Read-only viewer"
                        previewEditing -> "Editing · Tap Save to write into .img"
                        else -> "Config & text viewer"
                    },
                    trailing = if (!previewLoading && previewError == null) {
                        {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (activeSess != null && !activeSess.readOnly) {
                                    Surface(
                                        modifier = Modifier.bounceClick {
                                            if (previewEditing && isDirty) {
                                                confirmDiscardEditor = true
                                            } else {
                                                previewEditing = !previewEditing
                                            }
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (previewEditing) PocketColors.accentBg else PocketColors.surfaceInput,
                                        border = BorderStroke(PocketTokens.CardBorderWidth, if (previewEditing) PocketColors.accent else PocketColors.border)
                                    ) {
                                        Text(
                                            if (previewEditing) "Preview" else "Edit",
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (previewEditing) PocketColors.accentSoft else PocketColors.textPrimary
                                        )
                                    }
                                }
                                Surface(
                                    modifier = Modifier.bounceClick {
                                        val cm = context.getSystemService(ClipboardManager::class.java)
                                        cm?.setPrimaryClip(ClipData.newPlainText(entry.name, previewContent))
                                        previewCopied = true
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = PocketColors.surfaceInput,
                                    border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                                ) {
                                    Icon(
                                        Icons.Rounded.ContentCopy,
                                        "Copy",
                                        tint = if (previewCopied) PocketColors.success else PocketColors.accentSoft,
                                        modifier = Modifier.padding(6.dp).size(15.dp)
                                    )
                                }
                            }
                        }
                    } else null
                )
                when {
                    previewLoading -> Box(modifier = Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = PocketColors.accent)
                    }
                    previewError != null -> Text(
                        text = previewError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketColors.warning,
                        modifier = Modifier.padding(12.dp)
                    )
                    previewEditing -> {
                        OutlinedTextField(
                            value = previewContent,
                            onValueChange = { previewContent = it },
                            modifier = Modifier.fillMaxWidth().height(340.dp),
                            textStyle = PocketColors.monoStyle.copy(color = PocketColors.textPrimary),
                            shape = RoundedCornerShape(PocketTokens.InnerCardRadius),
                            colors = pocketTextFieldColors()
                        )
                        Button(
                            onClick = {
                                if (activeSess != null) {
                                    scope.launch {
                                        previewSaving = true
                                        val res = ImageLoopExplorer.writeTextFile(context, activeSess, entry.relPath, previewContent)
                                        previewSaving = false
                                        onMessage(res.userMessage, !res.success)
                                        if (res.success) {
                                            previewOriginal = previewContent
                                            previewEditing = false
                                            reloadNonce++
                                        }
                                    }
                                }
                            },
                            enabled = isDirty && !previewSaving,
                            modifier = Modifier.fillMaxWidth().height(PocketTokens.PrimaryButtonHeight),
                            shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                            colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                        ) {
                            Icon(Icons.Rounded.Save, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (previewSaving) "Saving…" else "Save Changes", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    else -> Surface(
                        modifier = Modifier.fillMaxWidth().height(340.dp),
                        shape = RoundedCornerShape(PocketTokens.InnerCardRadius),
                        color = PocketColors.bgCanvas,
                        border = BorderStroke(PocketTokens.CardBorderWidth, PocketColors.border)
                    ) {
                        androidx.compose.foundation.text.selection.SelectionContainer {
                            Text(
                                text = previewContent.ifEmpty { "(Empty file)" },
                                style = PocketColors.monoStyle,
                                color = PocketColors.textSecondary,
                                modifier = Modifier.padding(11.dp).verticalScroll(rememberScrollState())
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
        if (confirmDiscardEditor) {
            PocketConfirmDialog(
                title = "Discard Unsaved Changes?",
                message = "You have unsaved edits in ${entry.name}. Discard them and return to preview?",
                confirmLabel = "Discard",
                destructive = true,
                onDismiss = { confirmDiscardEditor = false },
                onConfirm = {
                    confirmDiscardEditor = false
                    previewContent = previewOriginal
                    previewEditing = false
                }
            )
        }
    }

    if (showBatchDeleteConfirm && selectedRelPaths.isNotEmpty()) {
        val activeSess = session
        val toDelete = entries.filter { it.relPath in selectedRelPaths }
        PocketConfirmDialog(
            title = "Delete ${toDelete.size} ${if (toDelete.size == 1) "Item" else "Items"}?",
            message = "Remove ${toDelete.size} selected ${if (toDelete.size == 1) "item" else "items"} from ${imgFile.name}?",
            confirmLabel = "Delete",
            onDismiss = { showBatchDeleteConfirm = false },
            onConfirm = {
                selectedRelPaths = emptySet()
                if (activeSess != null) {
                    scope.launch {
                        opBusy = true
                        var ok = 0
                        for ((idx, item) in toDelete.withIndex()) {
                            opLabel = "Deleting ${idx + 1}/${toDelete.size}…"
                            if (ImageLoopExplorer.deleteEntry(activeSess, item.relPath).success) ok++
                        }
                        opBusy = false
                        onMessage("Deleted $ok/${toDelete.size} item(s) inside image.", ok == 0)
                        reloadNonce++
                    }
                }
            }
        )
    }

    pendingDelete?.let { item ->
        val activeSess = session
        PocketConfirmDialog(
            title = "Delete Inside Image?",
            message = "Remove ${item.name} from ${imgFile.name}?",
            confirmLabel = "Delete",
            onDismiss = { pendingDelete = null },
            onConfirm = {
                if (activeSess != null) {
                    scope.launch {
                        opBusy = true
                        opLabel = "Deleting ${item.name}…"
                        val res = ImageLoopExplorer.deleteEntry(activeSess, item.relPath)
                        opBusy = false
                        onMessage(res.userMessage, !res.success)
                        reloadNonce++
                    }
                }
            }
        )
    }
}
