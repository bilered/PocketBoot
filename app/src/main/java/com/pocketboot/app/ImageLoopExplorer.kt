package com.pocketboot.app

import androidx.compose.ui.draw.clip
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Eject
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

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
    var modified: Boolean = false
)

data class ImageExplorerEntry(
    val relPath: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long
)

object ImageLoopExplorer {
    private const val TEMP_EXPLORE_MNT = "/data/local/tmp/pb_img_explore_mnt"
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
     * Pure-JVM testable GPT/MBR/Superfloppy Partition 1 slicer from the first 17,408 bytes (LBA 0..33) of an `.img`.
     */
    fun parsePartition1Slice(headerBytes: ByteArray, totalImgBytes: Long): ImagePartitionSlice {
        if (headerBytes.size >= 512 * 3) {
            val gptSig = String(headerBytes, 512, 8, Charsets.US_ASCII)
            if (gptSig == "EFI PART") {
                val p1FirstLba = ByteBuffer.wrap(headerBytes.copyOfRange(1024 + 32, 1024 + 40))
                    .order(ByteOrder.LITTLE_ENDIAN).long
                val p1LastLba = ByteBuffer.wrap(headerBytes.copyOfRange(1024 + 40, 1024 + 48))
                    .order(ByteOrder.LITTLE_ENDIAN).long
                if (p1FirstLba > 0L && p1LastLba >= p1FirstLba && p1FirstLba <= totalImgBytes / 512L) {
                    val off = p1FirstLba * 512L
                    val maxRemainingLbas = ((totalImgBytes - off) / 512L) + 1L
                    val spanLbas = p1LastLba - p1FirstLba
                    if (spanLbas < maxRemainingLbas) {
                        val sz = (spanLbas + 1L) * 512L
                        return ImagePartitionSlice("GPT Part 1", off, sz.coerceAtMost(totalImgBytes - off))
                    }
                }
            }
        }
        if (headerBytes.size >= 512 &&
            headerBytes[510] == 0x55.toByte() &&
            headerBytes[511] == 0xAA.toByte()
        ) {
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
                        return ImagePartitionSlice("MBR Part ${slot + 1}", off, sz.coerceAtMost(totalImgBytes - off))
                    }
                }
            }
        }
        return ImagePartitionSlice("Raw Image", 0L, totalImgBytes.coerceAtLeast(0L))
    }

    suspend fun openSession(context: Context, imgPath: String): Pair<ImageMountSession?, String?> =
        sessionMutex.withLock {
        withContext(Dispatchers.IO) {
            val resolved = UsbGadgetEngine.resolveDirectPath(imgPath)
            if (UsbGadgetEngine.getStatus().mountedLunFor(resolved) != null) {
                return@withContext null to "${resolved.substringAfterLast('/')} is currently mounted to your PC. Unmount it before exploring files."
            }
            val qImg = shellQuote(resolved)
            val totalSize = Shell.cmd("stat -c '%s' $qImg 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
            if (totalSize < 65_536L) {
                return@withContext null to "Image file not found or too small to contain a filesystem."
            }

            val hdrTmp = File(context.cacheDir, "pb_explore_hdr_${System.nanoTime()}.bin")
            val slice = try {
                val qHdr = shellQuote(hdrTmp.absolutePath)
                Shell.cmd("dd if=$qImg of=$qHdr bs=512 count=34 2>/dev/null && chmod 0644 $qHdr").exec()
                val raw = if (hdrTmp.exists()) hdrTmp.readBytes() else ByteArray(0)
                parsePartition1Slice(raw, totalSize)
            } finally {
                hdrTmp.delete()
            }

            BuildThermalHelper.unmountAndDetachClean(listOf(TEMP_EXPLORE_MNT), emptyList(), removeDirs = true)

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
            val loopDev = Shell.cmd(loopCmd).exec().out.lastOrNull().orEmpty().trim()
            if (loopDev.isBlank() || !loopDev.startsWith("/dev/")) {
                return@withContext null to "Could not attach kernel loop device for ${resolved.substringAfterLast('/')}."
            }

            val qLoop = shellQuote(loopDev)
            val procFs = Shell.cmd("cat /proc/filesystems 2>/dev/null").exec().out
                .map { it.trim().substringAfterLast('\t').substringAfterLast(' ').lowercase() }
                .filter { it.isNotEmpty() }.toSet()
            val ntfs3gBin = WindowsImageBuilder.findBundledBinary(context, "libntfs_3g.so", listOf("ntfs-3g", "/system/bin/ntfs-3g"))
            val hasFuse = ("fuse" in procFs || "fuseblk" in procFs) && Shell.cmd("[ -e /dev/fuse ]").exec().isSuccess

            Shell.cmd("mkdir -p $TEMP_EXPLORE_MNT").exec()

            val rwCandidates = mutableListOf<Pair<String, String>>()
            if ("ntfs3" in procFs) rwCandidates.add("NTFS (ntfs3)" to "mount -t ntfs3 -o rw,nosuid,nodev,noexec $qLoop $TEMP_EXPLORE_MNT 2>&1")
            if ("tntfs" in procFs) rwCandidates.add("NTFS (tntfs)" to "mount -t tntfs -o rw,nosuid,nodev,noexec $qLoop $TEMP_EXPLORE_MNT 2>&1")
            if ("exfat" in procFs) rwCandidates.add("exFAT" to "mount -t exfat -o rw,nosuid,nodev,noexec $qLoop $TEMP_EXPLORE_MNT 2>&1")
            if ("sdfat" in procFs) rwCandidates.add("exFAT (sdfat)" to "mount -t sdfat -o rw,nosuid,nodev,noexec $qLoop $TEMP_EXPLORE_MNT 2>&1")
            if (ntfs3gBin != null && hasFuse) {
                val qN3g = shellQuote(ntfs3gBin)
                rwCandidates.add("NTFS (ntfs-3g)" to "$qN3g -o rw,nosuid,nodev,noexec,big_writes,noatime $qLoop $TEMP_EXPLORE_MNT 2>&1")
            }
            rwCandidates.add("FAT32" to "mount -t vfat -o rw,nosuid,nodev,noexec $qLoop $TEMP_EXPLORE_MNT 2>&1")
            if ("ext4" in procFs) rwCandidates.add("ext4" to "mount -t ext4 -o rw,nosuid,nodev,noexec $qLoop $TEMP_EXPLORE_MNT 2>&1")
            rwCandidates.add("Auto" to "mount -o rw,nosuid,nodev,noexec $qLoop $TEMP_EXPLORE_MNT 2>&1")

            for ((label, cmd) in rwCandidates) {
                if (Shell.cmd(cmd).exec().isSuccess) {
                    return@withContext ImageMountSession(
                        imgPath = resolved,
                        loopDev = loopDev,
                        mountPoint = TEMP_EXPLORE_MNT,
                        fsLabel = label,
                        schemeLabel = slice.schemeLabel,
                        readOnly = false
                    ) to null
                }
            }

            val roCandidates = listOf(
                "Read-Only Auto" to "mount -o ro $qLoop $TEMP_EXPLORE_MNT 2>&1",
                "UDF (RO)" to "mount -t udf -o ro $qLoop $TEMP_EXPLORE_MNT 2>&1",
                "ISO9660 (RO)" to "mount -t iso9660 -o ro $qLoop $TEMP_EXPLORE_MNT 2>&1"
            )
            for ((label, cmd) in roCandidates) {
                if (Shell.cmd(cmd).exec().isSuccess) {
                    return@withContext ImageMountSession(
                        imgPath = resolved,
                        loopDev = loopDev,
                        mountPoint = TEMP_EXPLORE_MNT,
                        fsLabel = label,
                        schemeLabel = slice.schemeLabel,
                        readOnly = true
                    ) to null
                }
            }

            BuildThermalHelper.unmountAndDetachClean(listOf(TEMP_EXPLORE_MNT), listOf(loopDev), removeDirs = true)
            null to "No formatted filesystem found in ${slice.schemeLabel} (blank/unformatted images must be formatted on a PC first)."
        }
        }

    fun closeSessionSync(context: Context?, session: ImageMountSession?) {
        if (session == null) return
        BuildThermalHelper.unmountAndDetachClean(
            mountPoints = listOf(session.mountPoint),
            loopDevices = listOf(session.loopDev),
            removeDirs = true
        )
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

    fun closeSessionAsync(context: Context?, session: ImageMountSession?) {
        if (session == null) return
        val appCtx = context?.applicationContext
        cleanupScope.launch {
            sessionMutex.withLock {
                closeSessionSync(appCtx, session)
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
            val out = Shell.cmd("if [ -d $qDir ]; then find $qDir -mindepth 1 -maxdepth 1 -exec stat -c '%F|%s|%n' {} + 2>/dev/null || true; fi").exec().out
            val items = out.mapNotNull { line ->
                val p = line.split("|", limit = 3)
                if (p.size < 3) return@mapNotNull null
                val typeLow = p[0].lowercase()
                val isDir = typeLow.contains("directory")
                val isReg = typeLow.contains("regular")
                if (!isDir && !isReg) return@mapNotNull null
                val sz = if (isDir) 0L else (p[1].toLongOrNull() ?: 0L)
                val full = p[2]
                val name = full.substringAfterLast('/')
                if (name.isEmpty() || name == "*") return@mapNotNull null
                val childRel = if (cleanRelDir.isEmpty()) name else "$cleanRelDir/$name"
                ImageExplorerEntry(relPath = childRel, name = name, isDirectory = isDir, sizeBytes = sz)
            }.sortedWith(compareBy<ImageExplorerEntry> { !it.isDirectory }.thenBy { it.name.lowercase() })
            val space = VentoyImageBuilder.queryMountSpaceBytes(session.mountPoint)
            items to space
        }
        }

    suspend fun createDir(session: ImageMountSession, relDir: String, rawFolderName: String): ActionResult =
        withContext(Dispatchers.IO) {
            if (session.readOnly) return@withContext ActionResult(false, "Image is mounted read-only.")
            val cleanName = sanitizeFolderName(rawFolderName)
            if (cleanName.isEmpty()) return@withContext ActionResult(false, "Enter a valid folder name.")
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

    suspend fun renameEntry(session: ImageMountSession, relPath: String, rawNewName: String): ActionResult =
        withContext(Dispatchers.IO) {
            if (session.readOnly) return@withContext ActionResult(false, "Image is mounted read-only.")
            val cleanRel = relPath.trim('/')
            if (cleanRel.isEmpty()) return@withContext ActionResult(false, "Cannot rename root directory.")
            val newName = sanitizeEntryName(rawNewName)
            if (newName.isEmpty()) return@withContext ActionResult(false, "Invalid name (avoid /, \\, .., or illegal characters).")
            val oldName = cleanRel.substringAfterLast('/')
            if (oldName == newName) return@withContext ActionResult(true, "Name unchanged.")
            val parentRel = cleanRel.substringBeforeLast('/', "")
            val newRel = if (parentRel.isEmpty()) newName else "$parentRel/$newName"
            val src = safeInsidePath(session, cleanRel)
            val dst = safeInsidePath(session, newRel)
            if (src == session.mountPoint || dst == session.mountPoint) {
                return@withContext ActionResult(false, "Refused to rename root directory.")
            }
            val qSrc = shellQuote(src)
            val qDst = shellQuote(dst)
            val caseOnlyRename = oldName.equals(newName, ignoreCase = true)
            if (!caseOnlyRename && Shell.cmd("[ -e $qDst ]").exec().isSuccess) {
                return@withContext ActionResult(false, "'$newName' already exists in this folder.")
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

    suspend fun readTextFilePreview(
        context: Context,
        session: ImageMountSession,
        relFilePath: String,
        maxBytes: Long = MAX_PREVIEW_TEXT_BYTES
    ): Pair<String?, String?> = withContext(Dispatchers.IO) {
        val src = safeInsidePath(session, relFilePath)
        val qSrc = shellQuote(src)
        val sz = Shell.cmd("stat -c '%s' $qSrc 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: -1L
        if (sz < 0L) return@withContext null to "File not found inside image."
        if (sz > maxBytes) {
            return@withContext null to "File is ${UsbGadgetEngine.formatBytes(sz)} (inline viewer supports up to ${UsbGadgetEngine.formatBytes(maxBytes)}). Export it to view."
        }
        val tmp = File(context.cacheDir, "pb_txt_view_${System.nanoTime()}.tmp")
        try {
            val qTmp = shellQuote(tmp.absolutePath)
            val ok = Shell.cmd("cp -f $qSrc $qTmp 2>/dev/null && chmod 0644 $qTmp 2>/dev/null").exec().isSuccess
            if (!ok || !tmp.exists()) return@withContext null to "Could not read file inside image."
            val bytes = tmp.readBytes()
            val nulCount = bytes.count { it == 0.toByte() }
            if (bytes.isNotEmpty() && nulCount > bytes.size / 10) {
                return@withContext null to "This looks like a binary file rather than plain text."
            }
            val text = bytes.toString(Charsets.UTF_8)
            text to null
        } catch (e: Exception) {
            null to (e.message ?: "Could not read file.")
        } finally {
            runCatching { tmp.delete() }
        }
    }

    suspend fun deleteEntry(session: ImageMountSession, relPath: String): ActionResult =
        withContext(Dispatchers.IO) {
            if (session.readOnly) return@withContext ActionResult(false, "Image is mounted read-only.")
            val cleanRel = relPath.trim('/')
            if (cleanRel.isEmpty()) return@withContext ActionResult(false, "Cannot delete root directory.")
            val target = safeInsidePath(session, cleanRel)
            if (target == session.mountPoint) return@withContext ActionResult(false, "Cannot delete root directory.")
            val ok = Shell.cmd("rm -rf ${shellQuote(target)} 2>&1").exec().isSuccess
            if (ok) {
                session.modified = true
                ActionResult(true, "Deleted ${cleanRel.substringAfterLast('/')}.")
            } else {
                ActionResult(false, "Could not delete ${cleanRel.substringAfterLast('/')}.")
            }
        }

    suspend fun importFileIntoImage(session: ImageMountSession, hostFilePath: String, relDir: String): ActionResult =
        withContext(Dispatchers.IO) {
            if (session.readOnly) return@withContext ActionResult(false, "Image is mounted read-only.")
            val resolvedSrc = UsbGadgetEngine.resolveDirectPath(hostFilePath)
            if (isSelfImportPath(resolvedSrc, session.imgPath)) {
                return@withContext ActionResult(false, "Cannot import an image file into itself.")
            }
            val qSrc = shellQuote(resolvedSrc)
            val srcSize = Shell.cmd("stat -c '%s' $qSrc 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: -1L
            if (srcSize < 0L) return@withContext ActionResult(false, "Source file not found.")
            val fileName = resolvedSrc.substringAfterLast('/')
            val targetRel = if (relDir.trim('/').isEmpty()) fileName else "${relDir.trim('/')}/$fileName"
            val dst = safeInsidePath(session, targetRel)
            val qDst = shellQuote(dst)

            val existingDst = Shell.cmd("stat -c '%s' $qDst 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
            val (_, rawFree) = VentoyImageBuilder.queryMountSpaceBytes(session.mountPoint)
            val effFree = if (rawFree >= 0L) rawFree + existingDst else -1L
            if (effFree >= 0L && srcSize > effFree) {
                return@withContext ActionResult(
                    false,
                    "Not enough free space inside image (need ${UsbGadgetEngine.formatBytes(srcSize)}, only ${UsbGadgetEngine.formatBytes(effFree)} free)."
                )
            }
            val imgParentDir = session.imgPath.substringBeforeLast('/')
            val rawHostFree = UsbGadgetEngine.getFreeSpaceBytes(imgParentDir)
            val effHostFree = if (rawHostFree > 0L) rawHostFree + existingDst else -1L
            if (effHostFree in 1L until (srcSize + (64L * 1024L * 1024L))) {
                return@withContext ActionResult(
                    false,
                    "Not enough free phone storage (${UsbGadgetEngine.formatBytes(effHostFree)} free) to grow this sparse image by ${UsbGadgetEngine.formatBytes(srcSize)}."
                )
            }
            val cpOk = Shell.cmd("cp -f $qSrc $qDst 2>&1").exec().isSuccess
            val copiedSz = Shell.cmd("stat -c '%s' $qDst 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: -1L
            if (!cpOk || copiedSz != srcSize) {
                Shell.cmd("rm -f $qDst 2>/dev/null || true").exec()
                return@withContext ActionResult(false, "Failed to copy $fileName into image (wrote ${UsbGadgetEngine.formatBytes(copiedSz.coerceAtLeast(0L))}).")
            }
            session.modified = true
            ActionResult(true, "Copied $fileName (${UsbGadgetEngine.formatBytes(srcSize)}) into image.")
        }

    suspend fun exportFileFromImage(
        context: Context,
        session: ImageMountSession,
        relFilePath: String,
        destHostDir: String
    ): ActionResult = withContext(Dispatchers.IO) {
        val src = safeInsidePath(session, relFilePath)
        val qSrc = shellQuote(src)
        val srcSize = Shell.cmd("stat -c '%s' $qSrc 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: -1L
        if (srcSize < 0L) return@withContext ActionResult(false, "File not found inside image.")
        val safeDir = UsbGadgetEngine.resolveDirectPath(destHostDir).trimEnd('/')
        val rawLeaf = relFilePath.replace('\\', '/').substringAfterLast('/').trim()
        if (rawLeaf.isEmpty() || rawLeaf == "." || rawLeaf == ".." || rawLeaf.any { it.code < 0x20 }) {
            return@withContext ActionResult(false, "Refused to export invalid filename.")
        }
        val fileName = rawLeaf
        val dst = "$safeDir/$fileName"
        if (!ShellSafety.isStrictChildPath(safeDir, dst)) {
            return@withContext ActionResult(false, "Refused to export outside destination folder.")
        }
        val qDst = shellQuote(dst)
        val existingHostDst = Shell.cmd("stat -c '%s' $qDst 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
        val rawFreeHost = UsbGadgetEngine.getFreeSpaceBytes(safeDir)
        val effFreeHost = if (rawFreeHost > 0L) rawFreeHost + existingHostDst else 0L
        if (effFreeHost in 1L until (srcSize + (32L * 1024L * 1024L))) {
            return@withContext ActionResult(false, "Not enough free phone storage (${UsbGadgetEngine.formatBytes(effFreeHost)} free).")
        }
        val cpOk = Shell.cmd("mkdir -p ${shellQuote(safeDir)} && cp -f $qSrc $qDst 2>&1").exec().isSuccess
        val copiedSz = Shell.cmd("stat -c '%s' $qDst 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: -1L
        if (!cpOk || copiedSz != srcSize) {
            Shell.cmd("rm -f $qDst 2>/dev/null || true").exec()
            return@withContext ActionResult(false, "Export failed for $fileName.")
        }
        UsbGadgetEngine.fixUserStoragePermissions(context, safeDir, isDir = true)
        UsbGadgetEngine.fixUserStoragePermissions(context, dst, isDir = false)
        if (copiedSz > 0L) UsbGadgetEngine.syncMediaStoreFileSize(context, dst, copiedSz)
        ActionResult(true, "Exported $fileName to ${UsbGadgetEngine.friendlyFolderName(safeDir)}.")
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
    var session by remember { mutableStateOf<ImageMountSession?>(null) }
    var openError by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var opBusy by remember { mutableStateOf(false) }
    var currentRelDir by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<ImageExplorerEntry>>(emptyList()) }
    var spaceTotal by remember { mutableStateOf(0L) }
    var spaceFree by remember { mutableStateOf(0L) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var showImportPicker by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    val haptics = LocalHapticFeedback.current
    var pendingDelete by remember { mutableStateOf<ImageExplorerEntry?>(null) }
    var pendingRename by remember { mutableStateOf<ImageExplorerEntry?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var selectedRelPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var previewTitle by remember { mutableStateOf<String?>(null) }
    var previewContent by remember { mutableStateOf<String?>(null) }
    var previewError by remember { mutableStateOf<String?>(null) }
    var previewLoading by remember { mutableStateOf(false) }
    var previewCopied by remember { mutableStateOf(false) }
    val multiSelectMode = selectedRelPaths.isNotEmpty()
    LaunchedEffect(currentRelDir, entries) {
        val valid = entries.map { it.relPath }.toSet()
        selectedRelPaths = selectedRelPaths.intersect(valid)
    }

    LaunchedEffect(opBusy) { onBusyChanged(opBusy) }

    LaunchedEffect(imgFile.path, isMountedToPc) {
        if (isMountedToPc) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        openError = null
        val (sess, err) = ImageLoopExplorer.openSession(context, imgFile.path)
        session = sess
        openError = err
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
            session = null
            onBusyChanged(false)
            if (activeSession != null) {
                ImageLoopExplorer.closeSessionAsync(context.applicationContext, activeSession)
            }
        }
    }

    fun closeCleanly() {
        if (opBusy) return
        val activeSession = session
        session = null
        scope.launch {
            opBusy = true
            val wasMod = activeSession?.modified == true
            ImageLoopExplorer.closeSession(context, activeSession)
            opBusy = false
            if (wasMod) onImageModified()
            onDismiss()
        }
    }

    PocketModalBottomSheet(
        onDismissRequest = { if (!opBusy) closeCleanly() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = PocketColors.surfaceCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        IconButton(onClick = { reloadNonce++ }) {
                            Icon(Icons.Rounded.Refresh, "Refresh", tint = PocketColors.textSecondary, modifier = Modifier.size(19.dp))
                        }
                    }
                } else null
            )

            val currentSess = session
            if (isMountedToPc) {
                Surface(shape = RoundedCornerShape(12.dp), color = PocketColors.warningBg, border = BorderStroke(1.dp, PocketColors.warning)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.WarningAmber, null, tint = PocketColors.warning, modifier = Modifier.size(19.dp))
                            Text("Drive Mounted to PC", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                        }
                        Text("Unmount this .img from your PC before mounting it on-phone to prevent filesystem corruption.", style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                        Button(
                            onClick = onUnmountFirst,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PocketColors.danger, contentColor = Color.White)
                        ) {
                            Icon(Icons.Rounded.Eject, null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Unmount Drive Now", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else if (openError != null) {
                Surface(shape = RoundedCornerShape(12.dp), color = PocketColors.dangerBg, border = BorderStroke(1.dp, PocketColors.danger)) {
                    Text(openError.orEmpty(), modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                }
            } else if (currentSess != null) {
                Surface(shape = RoundedCornerShape(10.dp), color = PocketColors.surfaceInput, border = BorderStroke(0.5.dp, PocketColors.border)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "/${currentRelDir.trim('/')}",
                            style = PocketColors.monoStyle,
                            color = PocketColors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (spaceTotal > 0L && spaceFree >= 0L) {
                            Text(
                                text = "${UsbGadgetEngine.formatBytes(spaceFree)} free",
                                style = MaterialTheme.typography.labelSmall,
                                color = PocketColors.success
                            )
                        }
                    }
                }

                if (!currentSess.readOnly) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { showImportPicker = true },
                            enabled = !opBusy,
                            modifier = Modifier.weight(1.2f).height(42.dp),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Import File", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { newFolderName = ""; showNewFolderDialog = true },
                            enabled = !opBusy,
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            border = BorderStroke(0.5.dp, PocketColors.border)
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, null, tint = PocketColors.accentSoft, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("New Folder", fontSize = 12.sp, color = PocketColors.textPrimary)
                        }
                    }
                }

                AnimatedVisibility(visible = multiSelectMode) {
                    val selEntries = remember(entries, selectedRelPaths) { entries.filter { it.relPath in selectedRelPaths } }
                    val selFiles = selEntries.filter { !it.isDirectory }
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = PocketColors.accentBg,
                        border = BorderStroke(1.dp, PocketColors.accent)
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
                                Text(
                                    "${selEntries.size} selected",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PocketColors.accentSoft
                                )
                                Text(
                                    "Cancel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PocketColors.textPrimary,
                                    modifier = Modifier.clickable { selectedRelPaths = emptySet() }.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                if (selFiles.isNotEmpty()) {
                                    Surface(
                                        modifier = Modifier.weight(1f).bounceClick(enabled = !opBusy) {
                                            val toExport = selFiles
                                            selectedRelPaths = emptySet()
                                            scope.launch {
                                                opBusy = true
                                                var ok = 0
                                                for (f in toExport) {
                                                    if (ImageLoopExplorer.exportFileFromImage(context, currentSess, f.relPath, defaultExportDir).success) ok++
                                                }
                                                opBusy = false
                                                onMessage("Exported $ok/${toExport.size} file(s) to ${UsbGadgetEngine.friendlyFolderName(defaultExportDir)}.", ok == 0)
                                            }
                                        },
                                        shape = RoundedCornerShape(9.dp),
                                        color = PocketColors.infoBlueBg,
                                        border = BorderStroke(0.5.dp, PocketColors.infoBlue)
                                    ) {
                                        Row(modifier = Modifier.padding(vertical = 7.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.CloudDownload, null, tint = PocketColors.infoBlue, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Export (${selFiles.size})", style = MaterialTheme.typography.labelSmall, color = PocketColors.infoBlue)
                                        }
                                    }
                                }
                                if (!currentSess.readOnly) {
                                    Surface(
                                        modifier = Modifier.weight(1f).bounceClick(enabled = !opBusy) { showBatchDeleteConfirm = true },
                                        shape = RoundedCornerShape(9.dp),
                                        color = PocketColors.dangerBg,
                                        border = BorderStroke(0.5.dp, PocketColors.danger)
                                    ) {
                                        Row(modifier = Modifier.padding(vertical = 7.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.DeleteOutline, null, tint = PocketColors.danger, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Delete (${selEntries.size})", style = MaterialTheme.typography.labelSmall, color = PocketColors.danger)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (loading || opBusy) {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), color = PocketColors.accent)
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (currentRelDir.isNotEmpty()) {
                                item("parent_up") {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            currentRelDir = currentRelDir.substringBeforeLast('/', "")
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = PocketColors.surfaceSubtle,
                                        border = BorderStroke(0.5.dp, PocketColors.border)
                                    ) {
                                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = PocketColors.accentSoft, modifier = Modifier.size(18.dp))
                                            Text(".. (Parent Folder)", style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary)
                                        }
                                    }
                                }
                            }
                            if (entries.isEmpty()) {
                                item("empty_dir") {
                                    Text(
                                        "This folder is empty.",
                                        modifier = Modifier.padding(14.dp),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PocketColors.textSecondary
                                    )
                                }
                            }
                            items(entries, key = { it.relPath }) { item ->
                                val isSel = item.relPath in selectedRelPaths
                                val canPreview = !item.isDirectory && ImageLoopExplorer.isPreviewableTextFile(item.name)
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .combinedClickable(
                                            onClick = {
                                                if (multiSelectMode) {
                                                    selectedRelPaths = if (isSel) selectedRelPaths - item.relPath else selectedRelPaths + item.relPath
                                                } else if (item.isDirectory) {
                                                    currentRelDir = item.relPath
                                                } else if (canPreview) {
                                                    previewTitle = item.name
                                                    previewContent = null
                                                    previewError = null
                                                    previewCopied = false
                                                    previewLoading = true
                                                    scope.launch {
                                                        val (txt, err) = ImageLoopExplorer.readTextFilePreview(context, currentSess, item.relPath)
                                                        previewContent = txt
                                                        previewError = err
                                                        previewLoading = false
                                                    }
                                                }
                                            },
                                            onLongClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                selectedRelPaths = if (isSel) selectedRelPaths - item.relPath else selectedRelPaths + item.relPath
                                            }
                                        ),
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSel) PocketColors.accentBg.copy(alpha = 0.45f) else PocketColors.surfaceInput,
                                    border = BorderStroke(if (isSel) 1.25.dp else 0.5.dp, if (isSel) PocketColors.accent else PocketColors.border)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (multiSelectMode) {
                                            Icon(
                                                imageVector = if (isSel) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                                contentDescription = "Select",
                                                tint = if (isSel) PocketColors.accent else PocketColors.textMuted,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = when {
                                                    item.isDirectory -> Icons.Rounded.Folder
                                                    canPreview -> Icons.Rounded.Code
                                                    else -> Icons.AutoMirrored.Rounded.InsertDriveFile
                                                },
                                                contentDescription = null,
                                                tint = when {
                                                    item.isDirectory -> PocketColors.accentSoft
                                                    canPreview -> PocketColors.infoBlue
                                                    else -> PocketColors.textSecondary
                                                },
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.name, style = MaterialTheme.typography.labelLarge, color = PocketColors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                when {
                                                    item.isDirectory -> "Folder"
                                                    canPreview -> "${UsbGadgetEngine.formatBytes(item.sizeBytes)} · Tap to view"
                                                    else -> UsbGadgetEngine.formatBytes(item.sizeBytes)
                                                },
                                                style = PocketColors.monoStyle,
                                                color = PocketColors.textMuted
                                            )
                                        }
                                        if (!multiSelectMode) {
                                            if (!item.isDirectory) {
                                                IconButton(
                                                    onClick = {
                                                        scope.launch {
                                                            opBusy = true
                                                            val res = ImageLoopExplorer.exportFileFromImage(context, currentSess, item.relPath, defaultExportDir)
                                                            opBusy = false
                                                            onMessage(res.userMessage, !res.success)
                                                        }
                                                    },
                                                    modifier = Modifier.size(38.dp)
                                                ) {
                                                    Icon(Icons.Rounded.CloudDownload, "Export to phone", tint = PocketColors.infoBlue, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            if (!currentSess.readOnly) {
                                                IconButton(
                                                    onClick = {
                                                        renameInput = item.name
                                                        pendingRename = item
                                                    },
                                                    modifier = Modifier.size(38.dp)
                                                ) {
                                                    Icon(Icons.Rounded.DriveFileRenameOutline, "Rename", tint = PocketColors.accentSoft, modifier = Modifier.size(17.dp))
                                                }
                                                IconButton(
                                                    onClick = { pendingDelete = item },
                                                    modifier = Modifier.size(38.dp)
                                                ) {
                                                    Icon(Icons.Rounded.DeleteOutline, "Delete", tint = PocketColors.danger, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PocketColors.accent)
                }
            }

            OutlinedButton(
                onClick = { closeCleanly() },
                enabled = !opBusy,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp).height(46.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(0.75.dp, PocketColors.border)
            ) {
                Text("Save & Close Image", color = PocketColors.textPrimary, fontWeight = FontWeight.SemiBold)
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
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it.replace("/", "").replace("\\", "") },
                        label = { Text("Folder name") },
                        placeholder = { Text("e.g., Drivers") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNewFolderDialog = false
                        val folderToMake = safePreview
                        newFolderName = ""
                        scope.launch {
                            opBusy = true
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
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 20.dp),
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
                    shape = RoundedCornerShape(12.dp)
                )
                Button(
                    onClick = {
                        val targetName = sanitized
                        pendingRename = null
                        if (activeSess != null && targetName.isNotEmpty()) {
                            scope.launch {
                                opBusy = true
                                val res = ImageLoopExplorer.renameEntry(activeSess, item.relPath, targetName)
                                opBusy = false
                                onMessage(res.userMessage, !res.success)
                                reloadNonce++
                            }
                        }
                    },
                    enabled = sanitized.isNotEmpty() && sanitized != item.name,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.accent, contentColor = PocketColors.onAccent)
                ) {
                    Text("Rename", fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }

    previewTitle?.let { pTitle ->
        PocketModalBottomSheet(
            onDismissRequest = { previewTitle = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = PocketColors.surfaceCard
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PocketSheetHeader(
                    icon = Icons.Rounded.Code,
                    tint = PocketColors.infoBlue,
                    iconBg = PocketColors.infoBlueBg,
                    title = pTitle,
                    subtitle = "Read-only config & log viewer",
                    trailing = previewContent?.let { txt ->
                        {
                            Surface(
                                modifier = Modifier.bounceClick {
                                    val cm = context.getSystemService(ClipboardManager::class.java)
                                    cm?.setPrimaryClip(ClipData.newPlainText(pTitle, txt))
                                    previewCopied = true
                                },
                                shape = RoundedCornerShape(9.dp),
                                color = PocketColors.accentBg,
                                border = BorderStroke(0.75.dp, PocketColors.accent)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, "Copy", tint = if (previewCopied) PocketColors.success else PocketColors.accentSoft, modifier = Modifier.size(14.dp))
                                    Text(if (previewCopied) "Copied!" else "Copy", style = MaterialTheme.typography.labelSmall, color = if (previewCopied) PocketColors.success else PocketColors.accentSoft)
                                }
                            }
                        }
                    }
                )
                Surface(
                    modifier = Modifier.fillMaxWidth().height(340.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = PocketColors.bgCanvas,
                    border = BorderStroke(0.5.dp, PocketColors.border)
                ) {
                    when {
                        previewLoading -> Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = PocketColors.accent)
                        }
                        previewError != null -> Text(
                            text = previewError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketColors.warning,
                            modifier = Modifier.padding(12.dp)
                        )
                        else -> SelectionContainer {
                            Text(
                                text = previewContent.orEmpty().ifEmpty { "(Empty file)" },
                                style = PocketColors.monoStyle,
                                fontSize = 11.sp,
                                color = PocketColors.textSecondary,
                                modifier = Modifier.padding(11.dp).verticalScroll(rememberScrollState())
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showBatchDeleteConfirm && selectedRelPaths.isNotEmpty()) {
        val activeSess = session
        val toDelete = entries.filter { it.relPath in selectedRelPaths }
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            containerColor = PocketColors.surfaceCard,
            title = { Text("Delete ${toDelete.size} Item(s)?", color = PocketColors.danger) },
            text = {
                Text(
                    "Remove ${toDelete.size} selected item(s) from ${imgFile.name}?",
                    style = MaterialTheme.typography.bodySmall,
                    color = PocketColors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBatchDeleteConfirm = false
                        selectedRelPaths = emptySet()
                        if (activeSess != null) {
                            scope.launch {
                                opBusy = true
                                var ok = 0
                                for (it in toDelete) {
                                    if (ImageLoopExplorer.deleteEntry(activeSess, it.relPath).success) ok++
                                }
                                opBusy = false
                                onMessage("Deleted $ok/${toDelete.size} item(s) inside image.", ok == 0)
                                reloadNonce++
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.danger, contentColor = Color.White)
                ) { Text("Delete", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirm = false }) { Text("Cancel", color = PocketColors.textSecondary) }
            }
        )
    }

    pendingDelete?.let { item ->
        val activeSess = session
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = PocketColors.surfaceCard,
            title = { Text("Delete Inside Image?", color = PocketColors.textPrimary) },
            text = {
                Text(
                    "Remove ${item.name} from ${imgFile.name}?",
                    style = MaterialTheme.typography.bodySmall,
                    color = PocketColors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDelete = null
                        if (activeSess != null) {
                            scope.launch {
                                opBusy = true
                                val res = ImageLoopExplorer.deleteEntry(activeSess, item.relPath)
                                opBusy = false
                                onMessage(res.userMessage, !res.success)
                                reloadNonce++
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PocketColors.danger, contentColor = Color.White)
                ) { Text("Delete", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel", color = PocketColors.textSecondary) }
            }
        )
    }
}
