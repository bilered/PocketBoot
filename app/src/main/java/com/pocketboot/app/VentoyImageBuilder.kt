package com.pocketboot.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.security.MessageDigest
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class VentoyFilesystem(val label: String, val subtitle: String, val badge: String? = null) {
    AUTO("Auto", "Fast exFAT when supported, else universal NTFS", "Recommended"),
    NTFS("NTFS", "Universal via bundled FUSE"),
    EXFAT("exFAT", "Fast native kernel format")
}

data class VentoyAssetInfo(
    val version: String,
    val isUpdatedInApp: Boolean,
    val ready: Boolean
)

data class VentoyRemoteRelease(
    val version: String,
    val downloadUrl: String,
    val assetName: String,
    val sha256: String = "",
    val sizeBytes: Long = 0L,
    val releaseNotesUrl: String = "",
    val source: String = "pages"
)

data class VentoyBootBundle(
    val bootImg: File,
    val coreImgXz: File,
    val diskImgXz: File,
    val version: String
)

data class VentoyDiskInfo(
    val scheme: PartitionScheme,
    val part1OffsetBytes: Long,
    val part1SizeBytes: Long,
    val part2StartLba: Long,
    val part2Sectors: Long,
    val totalBytes: Long
)

data class VentoyIsoItem(
    val name: String,
    val relativePath: String,
    val sizeBytes: Long
)

data class VentoyDriveContents(
    val info: VentoyDiskInfo,
    val fsType: String,
    val totalBytes: Long,
    val freeBytes: Long,
    val files: List<VentoyIsoItem>,
    val win11BypassCheck: Boolean,
    val win11BypassNro: Boolean,
    val savedExperience: WindowsExperienceConfig = WindowsExperienceConfig(bypassRequirements = win11BypassCheck, bypassMicrosoftAccount = win11BypassNro),
    val savedWinUtil: WinUtilTweaksConfig = WinUtilTweaksConfig(),
    val hasDriversZip: Boolean = false,
    val excludedAutoInstallIsos: Set<String> = emptySet(),
    val isoProfileIds: Map<String, List<String>> = emptyMap(),
    val savedCustomProfiles: Map<String, String> = emptyMap(),
    val menuConfig: MultiBootMenuConfig = MultiBootMenuConfig(),
    val persistenceEntries: List<MultiBootPersistenceEntry> = emptyList()
)

private data class PocketBootDriveMeta(
    val exists: Boolean,
    val experience: WindowsExperienceConfig,
    val winUtil: WinUtilTweaksConfig,
    val hasDriversZip: Boolean,
    val excludedAutoInstallIsos: Set<String> = emptySet(),
    val isoProfileIds: Map<String, List<String>> = emptyMap(),
    val savedCustomProfiles: Map<String, String> = emptyMap()
)

data class VentoyBuildConfig(
    val outputDir: String,
    val outputName: String,
    val sizeMb: Int = 8192,
    val scheme: PartitionScheme = PartitionScheme.GPT,
    val filesystem: VentoyFilesystem = VentoyFilesystem.AUTO,
    val win11BypassCheck: Boolean = false,
    val win11BypassNro: Boolean = false,
    val experience: WindowsExperienceConfig = WindowsExperienceConfig(bypassRequirements = win11BypassCheck, bypassMicrosoftAccount = win11BypassNro),
    val winUtil: WinUtilTweaksConfig = WinUtilTweaksConfig(),
    val driversDir: String = "",
    val extraDriverPackDirs: List<String> = emptyList(),
    val initialIsoToAdd: ImageFile? = null,
    val moveInitialIso: Boolean = false,
    val autoMountAfterBuild: Boolean = false,
    val volumeLabel: String = "",
    val directBlockTarget: OtgUsbDevice? = null
)

object VentoyImageBuilder {

    const val ENGINE_MANIFEST_URL = "https://bilered.github.io/PocketBoot/engine.json"
    const val ENGINE_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
    private const val VENTOY_LATEST_API = "https://api.github.com/repos/ventoy/Ventoy/releases/latest"
    internal const val TEMP_VENTOY_MNT = "/data/local/tmp/pb_ventoy_mnt"
    private const val ASSET_DIR = "ventoy"

    private fun nowTs(): String = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

    private fun shellQuote(value: String): String = ShellSafety.shellQuote(value)

    private fun userVentoyDir(context: Context): File = File(context.filesDir, "ventoy")

    fun getInstalledVentoyInfo(context: Context): VentoyAssetInfo {
        val uDir = userVentoyDir(context)
        val uBoot = File(uDir, "boot.img")
        val uCore = File(uDir, "core.img.xz")
        val uDisk = File(uDir, "ventoy.disk.img.xz")
        val uVer = File(uDir, "version.txt")
        if (uBoot.exists() && uCore.exists() && uDisk.exists() && uDisk.length() > 100_000L) {
            val ver = runCatching { uVer.readText().trim() }.getOrDefault("").ifBlank { "Updated" }
            return VentoyAssetInfo(version = ver, isUpdatedInApp = true, ready = true)
        }

        val bundledReady = runCatching {
            val list = context.assets.list(ASSET_DIR)?.toSet().orEmpty()
            "boot.img" in list && "core.img.xz" in list && "ventoy.disk.img.xz" in list
        }.getOrDefault(false)

        if (bundledReady) {
            val ver = runCatching {
                context.assets.open("$ASSET_DIR/version.txt").bufferedReader().use { it.readText().trim() }
            }.getOrDefault("Bundled")
            return VentoyAssetInfo(version = ver, isUpdatedInApp = false, ready = true)
        }

        return VentoyAssetInfo(version = "Not installed", isUpdatedInApp = false, ready = false)
    }

    fun resetVentoyToBundled(context: Context): Boolean {
        return runCatching {
            userVentoyDir(context).deleteRecursively()
        }.getOrDefault(false)
    }

    private fun resolveBootBundle(context: Context): VentoyBootBundle? {
        val uDir = userVentoyDir(context)
        val uBoot = File(uDir, "boot.img")
        val uCore = File(uDir, "core.img.xz")
        val uDisk = File(uDir, "ventoy.disk.img.xz")
        val uVer = File(uDir, "version.txt")
        if (uBoot.exists() && uCore.exists() && uDisk.exists() && uDisk.length() > 100_000L) {
            val ver = runCatching { uVer.readText().trim() }.getOrDefault("Updated")
            return VentoyBootBundle(uBoot, uCore, uDisk, ver)
        }

        val cacheDir = File(context.cacheDir, "ventoy_bundled").apply { mkdirs() }
        val cBoot = File(cacheDir, "boot.img")
        val cCore = File(cacheDir, "core.img.xz")
        val cDisk = File(cacheDir, "ventoy.disk.img.xz")

        return runCatching {
            listOf("boot.img" to cBoot, "core.img.xz" to cCore, "ventoy.disk.img.xz" to cDisk).forEach { (assetName, dest) ->
                context.assets.open("$ASSET_DIR/$assetName").use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                }
            }
            val ver = runCatching {
                context.assets.open("$ASSET_DIR/version.txt").bufferedReader().use { it.readText().trim() }
            }.getOrDefault("Bundled")
            if (cBoot.exists() && cCore.exists() && cDisk.length() > 100_000L) {
                VentoyBootBundle(cBoot, cCore, cDisk, ver)
            } else null
        }.getOrNull()
    }

    fun isUnmeteredWifiConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    internal fun parseEngineManifestJson(rawJson: String): VentoyRemoteRelease? = runCatching {
        val obj = JSONObject(rawJson.trim())
        val version = obj.optString("version", "").removePrefix("v").removePrefix("V").trim()
        val downloadUrl = obj.optString("downloadUrl", "").trim()
        val assetName = obj.optString("assetName", "").trim()
            .ifBlank { downloadUrl.substringAfterLast('/').ifBlank { "ventoy-$version-linux.tar.gz" } }
        val sha256 = obj.optString("sha256", "").trim().lowercase(Locale.ROOT)
            .takeIf { it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }.orEmpty()
        val sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L)
        val notesUrl = obj.optString("releaseNotesUrl", "").trim()
        if (version.isBlank() || !AppUpdateChecker.isTrustedReleaseUrl(downloadUrl)) return null
        VentoyRemoteRelease(
            version = version,
            downloadUrl = downloadUrl,
            assetName = assetName,
            sha256 = sha256,
            sizeBytes = sizeBytes,
            releaseNotesUrl = notesUrl,
            source = "pages"
        )
    }.getOrNull()

    suspend fun fetchLatestReleaseInfo(allowGitHubApiFallback: Boolean = true): VentoyRemoteRelease? = withContext(Dispatchers.IO) {
        // 1. Prefer CDN-cached GitHub Pages manifest (zero API rate limits + verified SHA-256)
        runCatching {
            val conn = (URL(ENGINE_MANIFEST_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 9000
                readTimeout = 12000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "PocketBoot-Android")
            }
            try {
                if (conn.responseCode in 200..299 && conn.url.protocol.equals("https", ignoreCase = true)) {
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    parseEngineManifestJson(body)?.let { return@withContext it }
                }
            } finally {
                conn.disconnect()
            }
        }
        if (!allowGitHubApiFallback) return@withContext null

        // 2. Fallback to official GitHub Releases API when Pages is unavailable
        runCatching {
            val apiUrl = URL(VENTOY_LATEST_API)
            val apiConn = (apiUrl.openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 15000
                setRequestProperty("User-Agent", "PocketBoot-Android")
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            val jsonText = try {
                if (apiConn.responseCode !in 200..299 || !apiConn.url.protocol.equals("https", ignoreCase = true)) {
                    return@runCatching null
                }
                apiConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                apiConn.disconnect()
            }
            val root = JSONObject(jsonText)
            val tag = root.optString("tag_name", "").removePrefix("v").removePrefix("V").trim()
            val assets = root.optJSONArray("assets") ?: JSONArray()
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val n = a.optString("name", "")
                if (n.endsWith("-linux.tar.gz")) {
                    val dl = a.optString("browser_download_url", "").trim()
                    if (!AppUpdateChecker.isTrustedReleaseUrl(dl) || tag.isBlank()) return@runCatching null
                    val rawDigest = a.optString("digest", "").trim()
                    val sha = if (rawDigest.startsWith("sha256:", true)) {
                        rawDigest.substringAfter(':').lowercase(Locale.ROOT)
                            .takeIf { it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }.orEmpty()
                    } else ""
                    return@runCatching VentoyRemoteRelease(
                        version = tag,
                        downloadUrl = dl,
                        assetName = n,
                        sha256 = sha,
                        sizeBytes = a.optLong("size", 0L).coerceAtLeast(0L),
                        releaseNotesUrl = root.optString("html_url", "").trim(),
                        source = "github-api"
                    )
                }
            }
            null
        }.getOrNull()
    }

    /**
     * Checks GitHub Pages engine.json (falling back to official Ventoy GitHub Releases API),
     * downloads ventoy-X.Y.Z-linux.tar.gz, verifies its SHA-256 when provided, and atomically
     * swaps boot.img, core.img.xz, and ventoy.disk.img.xz into app-private storage.
     */
    suspend fun updateVentoyFromGitHub(
        context: Context,
        preResolved: VentoyRemoteRelease? = null,
        onProgress: (WindowsBuildProgress) -> Unit
    ): ActionResult = withContext(Dispatchers.IO) {
        val ts = nowTs()
        val entries = mutableListOf<LogEntry>()
        val dlFile = File(context.cacheDir, "ventoy_release.tar.gz")
        val extractDir = File(context.cacheDir, "ventoy_extract")

        return@withContext try {
            val remote = if (preResolved != null) {
                preResolved
            } else {
                onProgress(WindowsBuildProgress("Checking for updates...", "Querying PocketBoot Pages & official Ventoy release", 0.08f, true))
                fetchLatestReleaseInfo(allowGitHubApiFallback = true)
                    ?: return@withContext ActionResult(false, "Could not fetch latest Multi-Boot engine release info.", entries = entries)
            }
            val tag = remote.version
            val downloadUrl = remote.downloadUrl
            val assetName = remote.assetName
            if (!AppUpdateChecker.isTrustedReleaseUrl(downloadUrl)) {
                return@withContext ActionResult(false, "Refused untrusted Multi-Boot engine download URL.", entries = entries)
            }
            val parsedDlUrl = URL(downloadUrl)

            entries.add(LogEntry(ts, "multiboot-upd", "Found Multi-Boot engine v$tag ($assetName via ${remote.source})"))
            onProgress(WindowsBuildProgress("Downloading Engine v$tag...", assetName, 0.15f, false))

            val dlConn = (parsedDlUrl.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "PocketBoot-Android")
            }
            val maxArchiveBytes = 128L * 1024L * 1024L
            val digest = MessageDigest.getInstance("SHA-256")
            try {
                val dlCode = dlConn.responseCode
                if (!dlConn.url.protocol.equals("https", ignoreCase = true)) {
                    return@withContext ActionResult(false, "Refused insecure redirect while downloading Multi-Boot engine.", entries = entries)
                }
                if (dlCode !in 200..299) {
                    return@withContext ActionResult(false, "Download failed (HTTP $dlCode).", entries = entries)
                }
                val totalLen = dlConn.contentLengthLong
                if (totalLen > maxArchiveBytes) {
                    return@withContext ActionResult(false, "Multi-Boot engine archive exceeds 128 MB safety limit.", entries = entries)
                }
                var downloaded = 0L
                dlFile.delete()
                dlConn.inputStream.use { input ->
                    FileOutputStream(dlFile).use { output ->
                        val buf = ByteArray(65536)
                        while (true) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            downloaded += r
                            if (downloaded > maxArchiveBytes) {
                                throw IllegalStateException("Archive exceeded 128 MB safety limit")
                            }
                            digest.update(buf, 0, r)
                            output.write(buf, 0, r)
                            if (totalLen > 0L) {
                                val pct = 0.15f + (downloaded.toFloat() / totalLen.toFloat()) * 0.65f
                                onProgress(
                                    WindowsBuildProgress(
                                        "Downloading Engine v$tag...",
                                        "${UsbGadgetEngine.formatBytes(downloaded)} / ${UsbGadgetEngine.formatBytes(totalLen)}",
                                        pct,
                                        false
                                    )
                                )
                            }
                        }
                    }
                }
                if (downloaded <= 0L || (totalLen > 0L && downloaded != totalLen)) {
                    dlFile.delete()
                    return@withContext ActionResult(false, "Downloaded archive was truncated ($downloaded / $totalLen bytes).", entries = entries)
                }
            } finally {
                dlConn.disconnect()
            }

            if (remote.sha256.length == 64) {
                onProgress(WindowsBuildProgress("Verifying SHA-256...", "Checking official Ventoy signature", 0.82f, true))
                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actualSha.equals(remote.sha256, ignoreCase = true)) {
                    dlFile.delete()
                    entries.add(LogEntry(ts, "multiboot-upd", "SHA-256 mismatch for $assetName (expected ${remote.sha256.take(12)}…, got ${actualSha.take(12)}…)", true))
                    return@withContext ActionResult(false, "Multi-Boot engine download failed SHA-256 verification.", entries = entries)
                }
                entries.add(LogEntry(ts, "multiboot-upd", "SHA-256 verified (${actualSha.take(12)}…)"))
            }

            onProgress(WindowsBuildProgress("Extracting boot engine...", "Preparing offline boot files", 0.86f, true))
            extractDir.deleteRecursively()
            extractDir.mkdirs()

            val qTar = shellQuote(dlFile.absolutePath)
            val qExt = shellQuote(extractDir.absolutePath)
            val sevenZip = WindowsImageBuilder.findBundledBinary(context, "lib7zzs.so")

            val extCmd = if (sevenZip != null) {
                val q7z = shellQuote(sevenZip)
                "(tar -xzf $qTar -C $qExt 2>/dev/null) || ($q7z x -y -so $qTar 2>/dev/null | $q7z x -y -si -ttar -o$qExt 2>&1)"
            } else {
                "tar -xzf $qTar -C $qExt 2>&1"
            }
            val extRes = Shell.cmd(extCmd).exec()
            if (!extRes.isSuccess) {
                return@withContext ActionResult(false, "Could not extract downloaded Multi-Boot engine archive.", entries = entries)
            }
            val canonicalRoot = extractDir.canonicalPath.trimEnd(File.separatorChar) + File.separator
            fun safeExtractedFile(targetName: String): File? = extractDir.walkTopDown().firstOrNull { f ->
                f.isFile && f.name == targetName &&
                    runCatching { f.canonicalPath.startsWith(canonicalRoot) }.getOrDefault(false)
            }

            val foundBoot = safeExtractedFile("boot.img")
            val foundCore = safeExtractedFile("core.img.xz")
            val foundDisk = safeExtractedFile("ventoy.disk.img.xz")

            if (foundBoot == null || foundCore == null || foundDisk == null || foundDisk.length() < 100_000L) {
                return@withContext ActionResult(false, "Downloaded archive did not contain expected boot engine files.", entries = entries)
            }

            val targetDir = userVentoyDir(context).apply { mkdirs() }
            val stagedFiles = listOf(
                foundBoot to "boot.img",
                foundCore to "core.img.xz",
                foundDisk to "ventoy.disk.img.xz"
            )
            val tmpCopies = mutableListOf<Pair<File, File>>()
            for ((srcF, leaf) in stagedFiles) {
                val tmpDst = File(targetDir, "$leaf.tmp")
                srcF.copyTo(tmpDst, overwrite = true)
                if (tmpDst.length() != srcF.length()) {
                    tmpDst.delete()
                    tmpCopies.forEach { it.first.delete() }
                    return@withContext ActionResult(false, "Failed to stage $leaf cleanly.", entries = entries)
                }
                tmpCopies.add(tmpDst to File(targetDir, leaf))
            }
            for ((tmpDst, finalDst) in tmpCopies) {
                if (!tmpDst.renameTo(finalDst)) {
                    tmpDst.copyTo(finalDst, overwrite = true)
                    tmpDst.delete()
                }
            }
            val tmpVer = File(targetDir, "version.txt.tmp").apply { writeText(tag, Charsets.UTF_8) }
            val finalVer = File(targetDir, "version.txt")
            if (!tmpVer.renameTo(finalVer)) {
                finalVer.writeText(tag, Charsets.UTF_8)
                tmpVer.delete()
            }

            onProgress(WindowsBuildProgress("Updated to Engine v$tag!", "Ready for offline multi-boot builds", 1f, false))
            entries.add(LogEntry(ts, "multiboot-upd", "Installed Multi-Boot engine v$tag in app storage"))
            ActionResult(true, "Updated Multi-Boot engine to v$tag.", entries = entries)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            entries.add(LogEntry(ts, "multiboot-upd", "Update error: ${e.message}", true))
            ActionResult(false, "Multi-Boot engine update failed: ${e.message ?: "Network error"}", entries = entries)
        } finally {
            dlFile.delete()
            extractDir.deleteRecursively()
        }
    }

    /**
     * Quickly probes an .img file to see if it is a genuine Ventoy Multi-Boot disk image
     * (works for both PocketBoot-created and PC Ventoy2Disk-created GPT/MBR images).
     */
    suspend fun probeVentoyImage(imgPath: String): VentoyDiskInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = UsbGadgetEngine.resolveDirectPath(imgPath)
            val qPath = shellQuote(resolved)
            val totalBytes = Shell.cmd("stat -c '%s' $qPath 2>/dev/null")
                .exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: return@withContext null
            if (totalBytes < 64L * 1024L * 1024L) return@withContext null

            // Read LBA 0..3 (2048 bytes: MBR + GPT Header + first 8 GPT entries) via base64 so app UID never reads /data/local/tmp
            val b64Out = Shell.cmd("dd if=$qPath bs=512 count=4 2>/dev/null | base64").exec()
            if (!b64Out.isSuccess || b64Out.out.isEmpty()) return@withContext null
            val b64 = b64Out.out.joinToString("\n").trim()
            if (b64.isEmpty()) return@withContext null
            val raw = runCatching { android.util.Base64.decode(b64, android.util.Base64.DEFAULT) }.getOrNull()
                ?: return@withContext null
            if (raw.size < 2048) return@withContext null
            run {
                val buf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)

                // Check for GPT signature "EFI PART" at offset 512
                val isGpt = String(raw, 512, 8, Charsets.US_ASCII) == "EFI PART"
                val scheme: PartitionScheme
                val p1Start: Long
                val p1Sectors: Long
                val p2Start: Long
                val p2Sectors: Long

                if (isGpt) {
                    scheme = PartitionScheme.GPT
                    // Entry 0 at 1024, Entry 1 at 1152
                    val e0First = buf.getLong(1024 + 32)
                    val e0Last = buf.getLong(1024 + 40)
                    val e1First = buf.getLong(1152 + 32)
                    val e1Last = buf.getLong(1152 + 40)
                    if (e0First <= 0L || e0Last <= e0First || e1First <= 0L || e1Last <= e1First) return@withContext null
                    p1Start = e0First
                    p1Sectors = e0Last - e0First + 1L
                    p2Start = e1First
                    p2Sectors = e1Last - e1First + 1L
                } else {
                    scheme = PartitionScheme.MBR
                    val p2Type = raw[462 + 4].toInt() and 0xFF
                    if (p2Type != 0xEF) return@withContext null
                    p1Start = buf.getInt(446 + 8).toLong() and 0xFFFFFFFFL
                    p1Sectors = buf.getInt(446 + 12).toLong() and 0xFFFFFFFFL
                    p2Start = buf.getInt(462 + 8).toLong() and 0xFFFFFFFFL
                    p2Sectors = buf.getInt(462 + 12).toLong() and 0xFFFFFFFFL
                }

                // Ventoy Partition 2 is always 32 MiB (65536 sectors) with FAT16 volume label "VTOYEFI" at byte 43
                if (p2Sectors != DiskPartitioner.VENTOY_EFI_SECTORS) return@withContext null
                val label = Shell.cmd(
                    "dd if=$qPath bs=512 skip=$p2Start count=1 2>/dev/null | dd bs=1 skip=43 count=11 2>/dev/null | tr -cd 'A-Za-z0-9'"
                ).exec().out.firstOrNull().orEmpty().uppercase()

                if (!label.contains("VTOYEFI")) return@withContext null

                VentoyDiskInfo(
                    scheme = scheme,
                    part1OffsetBytes = p1Start * 512L,
                    part1SizeBytes = p1Sectors * 512L,
                    part2StartLba = p2Start,
                    part2Sectors = p2Sectors,
                    totalBytes = totalBytes
                )
            }
        }.getOrNull()
    }

    private fun decompressXzFile(context: Context, xzFile: File, outFile: File): Boolean {
        val sevenZip = WindowsImageBuilder.findBundledBinary(context, "lib7zzs.so")
        val workDir = File(context.cacheDir, "vtoy_xz_${System.nanoTime()}").apply { mkdirs() }
        return try {
            outFile.delete()
            if (sevenZip != null) {
                val res = Shell.cmd(
                    "${shellQuote(sevenZip)} e -y -o${shellQuote(workDir.absolutePath)} ${shellQuote(xzFile.absolutePath)} 2>&1"
                ).exec()
                val extracted = workDir.listFiles()?.firstOrNull { it.isFile && it.length() > 0L }
                if (res.isSuccess && extracted != null) {
                    extracted.copyTo(outFile, overwrite = true)
                    return true
                }
            }
            val fallback = Shell.cmd("xz -dc ${shellQuote(xzFile.absolutePath)} > ${shellQuote(outFile.absolutePath)} 2>/dev/null").exec()
            fallback.isSuccess && outFile.exists() && outFile.length() > 0L
        } finally {
            workDir.deleteRecursively()
        }
    }

    private fun writeVentoyBootStructures(
        context: Context,
        outPath: String,
        scheme: PartitionScheme,
        layout: DiskLayoutSpec,
        bundle: VentoyBootBundle,
        writePartitionTable: Boolean
    ): String? {
        val qOut = shellQuote(outPath)
        val bootBytes = bundle.bootImg.readBytes()
        if (bootBytes.size < 446) return "Invalid Multi-Boot boot.img"

        val coreRaw = File(context.cacheDir, "vtoy_core.img")
        val efiRaw = File(context.cacheDir, "vtoy_efi.img")
        try {
            if (!decompressXzFile(context, bundle.coreImgXz, coreRaw)) {
                return "Failed to decompress Multi-Boot core.img.xz"
            }
            if (!decompressXzFile(context, bundle.diskImgXz, efiRaw)) {
                return "Failed to decompress Multi-Boot EFI disk image"
            }

            if (writePartitionTable) {
                if (scheme == PartitionScheme.GPT) {
                    val gpt = DiskPartitioner.buildVentoyGptBuffers(layout, bootBytes)
                    val fPrim = File(context.cacheDir, "pb_vtoy_prim.bin").apply { writeBytes(gpt.primarySectors) }
                    val fBack = File(context.cacheDir, "pb_vtoy_back.bin").apply { writeBytes(gpt.backupSectors) }
                    try {
                        val res = Shell.cmd(
                            "dd if=${shellQuote(fPrim.absolutePath)} of=$qOut bs=512 seek=0 count=34 conv=notrunc 2>&1 && " +
                                "dd if=${shellQuote(fBack.absolutePath)} of=$qOut bs=512 seek=${layout.totalSectors - 33L} count=33 conv=notrunc 2>&1"
                        ).exec()
                        if (!res.isSuccess) return (res.out + res.err).joinToString(" ").take(200)
                    } finally {
                        fPrim.delete()
                        fBack.delete()
                    }
                } else {
                    val mbr = DiskPartitioner.buildVentoyMbrSector(layout, bootBytes)
                    val fMbr = File(context.cacheDir, "pb_vtoy_mbr.bin").apply { writeBytes(mbr) }
                    try {
                        val res = Shell.cmd("dd if=${shellQuote(fMbr.absolutePath)} of=$qOut bs=512 seek=0 count=1 conv=notrunc 2>&1").exec()
                        if (!res.isSuccess) return (res.out + res.err).joinToString(" ").take(200)
                    } finally {
                        fMbr.delete()
                    }
                }
            } else {
                // Non-destructive bootloader upgrade: patch ONLY bytes 0..445 (+ byte 92=0x22 on GPT), keep partition table intact!
                val boot446 = bootBytes.copyOf(446)
                if (scheme == PartitionScheme.GPT) {
                    boot446[92] = 0x22.toByte()
                }
                val fBoot = File(context.cacheDir, "pb_vtoy_446.bin").apply { writeBytes(boot446) }
                try {
                    val res = Shell.cmd("dd if=${shellQuote(fBoot.absolutePath)} of=$qOut bs=1 seek=0 count=446 conv=notrunc 2>&1").exec()
                    if (!res.isSuccess) return (res.out + res.err).joinToString(" ").take(200)
                } finally {
                    fBoot.delete()
                }
            }

            // Write core.img (LBA 34 + byte 17908=0x23 for GPT; LBA 1 for MBR)
            if (scheme == PartitionScheme.GPT) {
                val coreBytes = coreRaw.readBytes()
                val patchedCore = coreBytes.copyOf(coreBytes.size.coerceAtMost(2014 * 512))
                // Byte 17908 on disk = (34 * 512) + 500 -> offset 500 inside core.img!
                if (patchedCore.size > 500) {
                    patchedCore[500] = 0x23.toByte()
                }
                val fCore = File(context.cacheDir, "pb_vtoy_core_gpt.bin").apply { writeBytes(patchedCore) }
                try {
                    val res = Shell.cmd("dd if=${shellQuote(fCore.absolutePath)} of=$qOut bs=512 seek=34 count=2014 conv=notrunc 2>&1").exec()
                    if (!res.isSuccess) return (res.out + res.err).joinToString(" ").take(200)
                } finally {
                    fCore.delete()
                }
            } else {
                val res = Shell.cmd("dd if=${shellQuote(coreRaw.absolutePath)} of=$qOut bs=512 seek=1 count=2047 conv=notrunc 2>&1").exec()
                if (!res.isSuccess) return (res.out + res.err).joinToString(" ").take(200)
            }

            // Write full 32 MiB VTOYEFI partition at part2StartLba (no pipe short-reads!)
            val efiRes = Shell.cmd(
                "dd if=${shellQuote(efiRaw.absolutePath)} of=$qOut bs=512 seek=${layout.part2StartLba} count=${DiskPartitioner.VENTOY_EFI_SECTORS} conv=notrunc 2>&1"
            ).exec()
            if (!efiRes.isSuccess) return (efiRes.out + efiRes.err).joinToString(" ").take(200)

            return null
        } finally {
            coreRaw.delete()
            efiRaw.delete()
        }
    }

    internal fun attachPartition1Loop(imgPath: String, offsetBytes: Long, sizeBytes: Long): String {
        val qImg = shellQuote(imgPath)
        val cmd = """
            L=${'$'}(losetup -f -s -o $offsetBytes -S $sizeBytes $qImg 2>/dev/null)
            if [ -z "${'$'}L" ]; then
                L=${'$'}(losetup -f --show -o $offsetBytes --sizelimit $sizeBytes $qImg 2>/dev/null)
            fi
            if [ -z "${'$'}L" ]; then
                CAND=${'$'}(losetup -f 2>/dev/null)
                if [ -n "${'$'}CAND" ]; then
                    if losetup -o $offsetBytes -S $sizeBytes "${'$'}CAND" $qImg 2>/dev/null || \
                       losetup -o $offsetBytes --sizelimit $sizeBytes "${'$'}CAND" $qImg 2>/dev/null; then
                        L="${'$'}CAND"
                    fi
                fi
            fi
            echo "${'$'}L"
        """.trimIndent()
        return Shell.cmd(cmd).exec().out.lastOrNull().orEmpty().trim()
    }

    internal fun mountVentoyPartition1(context: Context, loopDev: String): String? {
        val qLoop = shellQuote(loopDev)
        val procFs = Shell.cmd("cat /proc/filesystems 2>/dev/null").exec().out
            .map { it.trim().substringAfterLast('\t').substringAfterLast(' ').lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()
        val ntfs3gBin = WindowsImageBuilder.findBundledBinary(
            context,
            "libntfs_3g.so",
            listOf("ntfs-3g", "/system/bin/ntfs-3g")
        )
        val hasFuse = ("fuse" in procFs || "fuseblk" in procFs) && Shell.cmd("[ -e /dev/fuse ]").exec().isSuccess

        Shell.cmd("mkdir -p $TEMP_VENTOY_MNT && umount $TEMP_VENTOY_MNT 2>/dev/null || true").exec()

        val candidates = mutableListOf<Pair<String, String>>()
        if ("ntfs3" in procFs) candidates.add("NTFS (ntfs3)" to "mount -t ntfs3 -o rw $qLoop $TEMP_VENTOY_MNT 2>&1")
        if ("tntfs" in procFs) candidates.add("NTFS (tntfs)" to "mount -t tntfs -o rw $qLoop $TEMP_VENTOY_MNT 2>&1")
        if ("exfat" in procFs) candidates.add("exFAT" to "mount -t exfat -o rw $qLoop $TEMP_VENTOY_MNT 2>&1")
        if ("sdfat" in procFs) candidates.add("exFAT (sdfat)" to "mount -t sdfat -o rw $qLoop $TEMP_VENTOY_MNT 2>&1")
        if (ntfs3gBin != null && hasFuse) {
            val qN3g = shellQuote(ntfs3gBin)
            candidates.add("NTFS (ntfs-3g FUSE)" to "$qN3g -o rw,big_writes,noatime $qLoop $TEMP_VENTOY_MNT 2>&1")
            candidates.add("NTFS (ntfs-3g FUSE)" to "$qN3g -o rw $qLoop $TEMP_VENTOY_MNT 2>&1")
        }
        candidates.add("FAT32" to "mount -t vfat -o rw $qLoop $TEMP_VENTOY_MNT 2>&1")
        candidates.add("Auto" to "mount -o rw $qLoop $TEMP_VENTOY_MNT 2>&1")

        for ((label, cmd) in candidates) {
            if (Shell.cmd(cmd).exec().isSuccess) return label
        }
        return null
    }

    internal fun unmountVentoyPartition1(loopDev: String) {
        BuildThermalHelper.unmountAndDetachClean(
            mountPoints = listOf(TEMP_VENTOY_MNT),
            loopDevices = if (loopDev.isNotBlank()) listOf(loopDev) else emptyList(),
            removeDirs = true
        )
    }

    /**
     * Android-universal filesystem capacity probe (works across toybox, busybox, and GNU).
     * Returns (totalBytes, availableBytes) or (-1L, -1L) if unavailable.
     * Avoids relying solely on GNU `df -B1` which is unsupported on many Android toybox builds.
     */
    internal fun queryMountSpaceBytes(mountOrDirPath: String): Pair<Long, Long> {
        val qPath = shellQuote(mountOrDirPath)
        val statLine = Shell.cmd("stat -f -c '%b %a %S' $qPath 2>/dev/null").exec().out.firstOrNull().orEmpty().trim()
        val statParts = statLine.split(Regex("\\s+"))
        if (statParts.size >= 3) {
            val blocks = statParts[0].toLongOrNull() ?: -1L
            val avail = statParts[1].toLongOrNull() ?: -1L
            val blkSize = statParts[2].toLongOrNull() ?: -1L
            if (blocks > 0L && avail >= 0L && blkSize > 0L) {
                return (blocks * blkSize) to (avail * blkSize)
            }
        }
        val dfKLine = Shell.cmd("df -k -P $qPath 2>/dev/null | tail -n 1").exec().out.firstOrNull().orEmpty().trim()
        val dfKParts = dfKLine.split(Regex("\\s+"))
        if (dfKParts.size >= 4) {
            val totK = dfKParts[1].toLongOrNull() ?: -1L
            val availK = dfKParts[3].toLongOrNull() ?: -1L
            if (totK > 0L && availK >= 0L) {
                return (totK * 1024L) to (availK * 1024L)
            }
        }
        val dfBLine = Shell.cmd("df -B1 $qPath 2>/dev/null | tail -n 1").exec().out.firstOrNull().orEmpty().trim()
        val dfBParts = dfBLine.split(Regex("\\s+"))
        if (dfBParts.size >= 4) {
            val totB = dfBParts[1].toLongOrNull() ?: -1L
            val availB = dfBParts[3].toLongOrNull() ?: -1L
            if (totB > 0L && availB >= 0L) {
                return totB to availB
            }
        }
        return -1L to -1L
    }

    internal fun queryHostFreeSpaceBytes(dirPath: String): Long {
        val statFsFree = UsbGadgetEngine.getFreeSpaceBytes(dirPath)
        if (statFsFree > 0L) return statFsFree
        val (_, shellFree) = queryMountSpaceBytes(dirPath)
        return shellFree
    }

    fun normalizeVentoyRelPath(relPath: String): String =
        "/" + relPath.trim().trimStart('/')

    fun isWindowsDesktopAutoInstallEligible(fileName: String): Boolean {
        if (!fileName.lowercase().endsWith(".iso")) return false
        if (IsoInspector.quickGuessByName(fileName) != IsoOsType.WINDOWS) return false
        val kind = WindowsCustomizationEngine.detectWindowsOsKind(fileName)
        return kind == WindowsOsKind.WIN11 || kind == WindowsOsKind.WIN10 || kind == WindowsOsKind.UNKNOWN
    }

    private fun findWindowsIsoRelPathsOnMounted(): List<String> {
        val out = Shell.cmd("cd $TEMP_VENTOY_MNT 2>/dev/null && find . -maxdepth 3 -type f -iname '*.iso' ! -path './ventoy/*' 2>/dev/null || true").exec().out
        return out.map { it.trim().removePrefix("./") }
            .filter { rel -> rel.isNotBlank() && IsoInspector.quickGuessByName(rel.substringAfterLast('/')) == IsoOsType.WINDOWS }
            .map { "/$it" }.distinct().sorted()
    }

    private fun packDriversInjectionOnMounted(context: Context, driversDirs: List<String>): Boolean {
        val cleanDirs = driversDirs.map { UsbGadgetEngine.resolveDirectPath(it).trimEnd('/') }
            .filter { it.isNotBlank() }.distinct()
        if (cleanDirs.isEmpty()) return false
        val sevenZip = WindowsImageBuilder.findBundledBinary(context, "lib7zzs.so", listOf("7zzs", "7zz", "7z")) ?: return false
        val privateBase = BuildThermalHelper.ensurePrivateRootTmpDir(context)
        val stageDir = "$privateBase/pb_vtoy_drv_stage_${System.nanoTime()}"
        val tmpZip = "$privateBase/pb_vtoy_drivers_${System.nanoTime()}.zip"
        val qStage = shellQuote(stageDir)
        val qTmpZip = shellQuote(tmpZip)
        val dstZip = "$TEMP_VENTOY_MNT/ventoy/drivers_inject.zip"
        val tmpDstZip = "$TEMP_VENTOY_MNT/ventoy/drivers_inject.zip.tmp"
        val tmpBat = File(context.cacheDir, "VentoyAutoRun.bat").apply {
            writeText("@echo off\r\nif exist \"X:\\Drivers\" (for /r \"X:\\Drivers\" %%F in (*.inf) do drvload \"%%~fF\" >nul 2>&1)\r\nexit /b 0\r\n", Charsets.UTF_8)
        }
        val copyBlocks = cleanDirs.mapIndexed { idx, srcDir ->
            val subSlug = DriverPackManager.sanitizePackSlug(srcDir.substringAfterLast('/'))
            val dstSub = if (cleanDirs.size == 1) "$stageDir/Drivers" else "$stageDir/Drivers/${idx + 1}_$subSlug"
            "[ -d ${shellQuote(srcDir)} ] && mkdir -p ${shellQuote(dstSub)} && cp -rf ${shellQuote(srcDir)}/. ${shellQuote(dstSub)}/"
        }.joinToString("\n                    ")
        return try {
            val res = Shell.cmd("""
                (
                    set -e
                    rm -rf $qStage $qTmpZip && mkdir -p -m 0700 $qStage/Drivers
                    $copyBlocks
                    cp -f ${shellQuote(tmpBat.absolutePath)} $qStage/VentoyAutoRun.bat
                    cd $qStage && ${shellQuote(sevenZip)} a -tzip -y $qTmpZip . >/dev/null 2>&1
                    SRC_SZ=${'$'}(stat -c '%s' $qTmpZip 2>/dev/null || echo 0)
                    [ "${'$'}SRC_SZ" -gt 0 ]
                    mkdir -p $TEMP_VENTOY_MNT/ventoy
                    rm -f $tmpDstZip
                    cp -f $qTmpZip $tmpDstZip
                    DST_SZ=${'$'}(stat -c '%s' $tmpDstZip 2>/dev/null || echo 0)
                    if [ "${'$'}DST_SZ" != "${'$'}SRC_SZ" ]; then
                        rm -f $tmpDstZip
                        exit 1
                    fi
                    mv -f $tmpDstZip $dstZip
                )
            """.trimIndent()).exec()
            if (!res.isSuccess) {
                Shell.cmd("rm -f ${shellQuote(tmpDstZip)} 2>/dev/null || true").exec()
            }
            res.isSuccess
        } finally {
            tmpBat.delete()
            Shell.cmd("rm -rf ${shellQuote(stageDir)} ${shellQuote(tmpZip)} 2>/dev/null || true").exec()
        }
    }

    internal const val PROFILE_ID_DEFAULT = "default"
    internal const val PROFILE_ID_STANDARD = "builtin:standard"
    internal const val PROFILE_ID_MINIMAL = "builtin:minimal"
    internal const val PROFILE_ID_ADVANCED = "builtin:advanced"
    internal const val PROFILE_ID_DESKTOP = "builtin:desktop"
    internal const val PROFILE_ID_LAPTOP = "builtin:laptop"

    internal fun profileSlug(profileId: String): String {
        val clean = profileId.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(36)
        return clean.ifBlank { "default" }
    }

    internal fun profileDisplayLabel(profileId: String): String = when (profileId) {
        PROFILE_ID_DEFAULT -> "Drive Default"
        PROFILE_ID_STANDARD -> "Standard"
        PROFILE_ID_MINIMAL -> "Minimal"
        PROFILE_ID_ADVANCED -> "Advanced"
        PROFILE_ID_DESKTOP -> "Desktop"
        PROFILE_ID_LAPTOP -> "Laptop"
        else -> profileId.removePrefix("custom:").ifBlank { "Custom" }
    }

    internal fun resolveProfileWinUtil(
        profileId: String,
        driveWinUtil: WinUtilTweaksConfig,
        customProfiles: Map<String, String>
    ): WinUtilTweaksConfig = when (profileId) {
        PROFILE_ID_DEFAULT -> driveWinUtil
        PROFILE_ID_STANDARD -> WinUtilTweaksConfig.standardPreset()
        PROFILE_ID_MINIMAL -> WinUtilTweaksConfig.minimalPreset()
        PROFILE_ID_ADVANCED -> WinUtilTweaksConfig.advancedPreset()
        PROFILE_ID_DESKTOP -> WinUtilTweaksConfig.desktopPreset()
        PROFILE_ID_LAPTOP -> WinUtilTweaksConfig.laptopSafePreset()
        else -> customProfiles[profileId]?.let { WinUtilTweaksConfig.fromJsonString(it) } ?: driveWinUtil
    }

    internal fun parseIsoProfileIdsJson(obj: JSONObject?): Map<String, List<String>> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<String, List<String>>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val arr = obj.optJSONArray(k) ?: continue
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val id = arr.optString(i, "").trim()
                if (id.isNotEmpty() && id !in list) list.add(id)
            }
            if (list.isNotEmpty()) out[normalizeVentoyRelPath(k)] = list
        }
        return out
    }

    internal fun encodeIsoProfileIdsJson(map: Map<String, List<String>>): JSONObject {
        val obj = JSONObject()
        map.entries.sortedBy { it.key.lowercase(Locale.US) }.forEach { (k, v) ->
            val distinct = v.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            if (distinct.isNotEmpty()) {
                obj.put(normalizeVentoyRelPath(k), JSONArray(distinct))
            }
        }
        return obj
    }

    private fun writeVentoyJsonOnMounted(
        context: Context,
        bypassCheck: Boolean,
        bypassNro: Boolean,
        experience: WindowsExperienceConfig? = null,
        winUtil: WinUtilTweaksConfig? = null,
        driversDir: String? = null,
        excludedAutoInstallIsos: Set<String>? = null,
        isoProfileIds: Map<String, List<String>>? = null,
        savedCustomProfiles: Map<String, String>? = null,
        extraDriverPackDirs: List<String>? = null
    ): Boolean {
        var driversOk = true
        val existingRaw = Shell.cmd("cat $TEMP_VENTOY_MNT/ventoy/ventoy.json 2>/dev/null").exec().out.joinToString("\n")
        val rootObj = runCatching { if (existingRaw.isNotBlank()) JSONObject(existingRaw) else JSONObject() }.getOrDefault(JSONObject())
        VentoyThemeCatalog.mergeBypassControlPreservingTimeout(rootObj, bypassCheck, bypassNro)

        val existingMeta = readPocketBootMetaOnMounted(bypassCheck, bypassNro)
        val winIsos = findWindowsIsoRelPathsOnMounted()
        val winIsoSet = winIsos.toSet()
        val effExp = experience ?: existingMeta.experience.copy(
            bypassRequirements = bypassCheck,
            bypassMicrosoftAccount = bypassNro
        )
        val effWu = winUtil ?: existingMeta.winUtil
        val rawExcluded = excludedAutoInstallIsos ?: existingMeta.excludedAutoInstallIsos
        val effExcluded = rawExcluded.map { normalizeVentoyRelPath(it) }.filter { it in winIsoSet }.toSet()

        val rawProfileMap = isoProfileIds ?: existingMeta.isoProfileIds
        val effProfileMap = rawProfileMap
            .mapKeys { normalizeVentoyRelPath(it.key) }
            .filterKeys { it in winIsoSet && it !in effExcluded }
            .mapValues { it.value.map { id -> id.trim() }.filter { id -> id.isNotEmpty() }.distinct() }
            .filterValues { it.isNotEmpty() }

        val mergedCustomProfiles = LinkedHashMap<String, String>(existingMeta.savedCustomProfiles)
        savedCustomProfiles?.forEach { (k, v) -> if (k.isNotBlank() && v.isNotBlank()) mergedCustomProfiles[k] = v }

        val shouldPersistMeta = (experience != null && winUtil != null) ||
            excludedAutoInstallIsos != null ||
            isoProfileIds != null ||
            existingMeta.exists

        val eligibleWinIsos = winIsos.filter { rel ->
            isWindowsDesktopAutoInstallEligible(rel.substringAfterLast('/')) && rel !in effExcluded
        }

        if (shouldPersistMeta) {
            Shell.cmd("rm -f $TEMP_VENTOY_MNT/ventoy/scripts/pocketboot_unattend*.xml $TEMP_VENTOY_MNT/ventoy/scripts/pocketboot_profile_*.xml 2>/dev/null").exec()

            val requiredPairs = linkedSetOf<Pair<String, String>>()
            eligibleWinIsos.forEach { rel ->
                val arch = WindowsCustomizationEngine.detectProcessorArchitecture(rel.substringAfterLast('/'))
                val profiles = effProfileMap[rel].orEmpty().ifEmpty { listOf(PROFILE_ID_DEFAULT) }
                profiles.forEach { pid -> requiredPairs.add(pid to arch) }
            }
            if (requiredPairs.isEmpty() && (effExp.hasAnyActive() || effWu.hasAnyActive())) {
                requiredPairs.add(PROFILE_ID_DEFAULT to "amd64")
            }

            requiredPairs.forEach { (pid, arch) ->
                val pWu = resolveProfileWinUtil(pid, effWu, mergedCustomProfiles)
                if (effExp.hasAnyActive() || pWu.hasAnyActive()) {
                    val fileName = if (pid == PROFILE_ID_DEFAULT) {
                        "pocketboot_unattend_$arch.xml"
                    } else {
                        "pocketboot_profile_${profileSlug(pid)}_$arch.xml"
                    }
                    val tmpXml = File(context.cacheDir, fileName).apply {
                        writeText(WindowsCustomizationEngine.generateVentoySelfContainedXml(effExp, pWu, arch), Charsets.UTF_8)
                    }
                    try {
                        Shell.cmd("mkdir -p ${shellQuote("$TEMP_VENTOY_MNT/ventoy/scripts")} && cp -f ${shellQuote(tmpXml.absolutePath)} ${shellQuote("$TEMP_VENTOY_MNT/ventoy/scripts/$fileName")}").exec()
                    } finally {
                        tmpXml.delete()
                    }
                }
            }

            val customObj = JSONObject()
            mergedCustomProfiles.forEach { (k, v) -> customObj.put(k, v) }
            val metaObj = JSONObject().apply {
                put("bypassRequirements", effExp.bypassRequirements)
                put("bypassMicrosoftAccount", effExp.bypassMicrosoftAccount)
                put("disableDataCollection", effExp.disableDataCollection)
                put("disableBitLocker", effExp.disableBitLocker)
                put("qolImprovements", effExp.qolImprovements)
                put("disableSponsoredApps", effExp.disableSponsoredApps)
                put("classicContextMenu", false)
                put("skipWifiSetup", effExp.skipWifiSetup)
                put("createLocalUser", effExp.createLocalUser)
                put("localUsername", effExp.localUsername)
                put("skipOobe", effExp.skipOobe)
                put("applySkuSiPolicy", effExp.applySkuSiPolicy)
                put("externalUnattendXmlPath", effExp.externalUnattendXmlPath)
                put("customPostInstallScriptPath", effExp.customPostInstallScriptPath)
                put("useCa2023Bootloaders", effExp.useCa2023Bootloaders)
                put("winUtilJson", effWu.toJsonString())
                put("excludedAutoInstallIsos", JSONArray(effExcluded.sorted()))
                put("isoProfileIds", encodeIsoProfileIdsJson(effProfileMap))
                put("savedCustomProfiles", customObj)
            }
            val tmpMeta = File(context.cacheDir, "pb_vtoy_meta.json").apply { writeText(metaObj.toString(), Charsets.UTF_8) }
            try { Shell.cmd("mkdir -p $TEMP_VENTOY_MNT/ventoy && cp -f ${shellQuote(tmpMeta.absolutePath)} $TEMP_VENTOY_MNT/ventoy/pocketboot_meta.json").exec() } finally { tmpMeta.delete() }
        }
        if (driversDir != null || extraDriverPackDirs != null) {
            val combinedDrivers = (extraDriverPackDirs.orEmpty() + listOfNotNull(driversDir))
                .map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (combinedDrivers.isNotEmpty()) {
                driversOk = packDriversInjectionOnMounted(context, combinedDrivers)
            } else {
                Shell.cmd("rm -f $TEMP_VENTOY_MNT/ventoy/drivers_inject.zip 2>/dev/null").exec()
            }
        }
        val hasDrvZip = driversOk && Shell.cmd("[ -s $TEMP_VENTOY_MNT/ventoy/drivers_inject.zip ] && echo 1 || echo 0").exec().out.lastOrNull()?.trim() == "1"
        val autoArr = JSONArray()
        eligibleWinIsos.forEach { rel ->
            val arch = WindowsCustomizationEngine.detectProcessorArchitecture(rel.substringAfterLast('/'))
            val profiles = effProfileMap[rel].orEmpty().ifEmpty { listOf(PROFILE_ID_DEFAULT) }
            val templatePaths = mutableListOf<String>()
            profiles.forEach { pid ->
                val relXml = if (pid == PROFILE_ID_DEFAULT) {
                    "/ventoy/scripts/pocketboot_unattend_$arch.xml"
                } else {
                    "/ventoy/scripts/pocketboot_profile_${profileSlug(pid)}_$arch.xml"
                }
                val exists = Shell.cmd("[ -f ${shellQuote("$TEMP_VENTOY_MNT$relXml")} ] && echo 1 || echo 0").exec().out.lastOrNull()?.trim() == "1"
                if (exists && relXml !in templatePaths) {
                    templatePaths.add(relXml)
                }
            }
            if (templatePaths.isEmpty()) {
                val legacyXml = "/ventoy/scripts/pocketboot_unattend.xml"
                if (Shell.cmd("[ -f ${shellQuote("$TEMP_VENTOY_MNT$legacyXml")} ] && echo 1 || echo 0").exec().out.lastOrNull()?.trim() == "1") {
                    templatePaths.add(legacyXml)
                }
            }
            if (templatePaths.isNotEmpty()) {
                autoArr.put(JSONObject().apply {
                    put("image", rel)
                    put("template", JSONArray(templatePaths))
                    put("autosel", if (templatePaths.size == 1) 1 else 0)
                    put("timeout", if (templatePaths.size == 1) 3 else 10)
                })
            }
        }
        if (autoArr.length() > 0) rootObj.put("auto_install", autoArr) else rootObj.remove("auto_install")
        if (hasDrvZip && winIsos.isNotEmpty()) {
            val injArr = JSONArray()
            winIsos.forEach { rel -> injArr.put(JSONObject().apply { put("image", rel); put("archive", "/ventoy/drivers_inject.zip") }) }
            rootObj.put("injection", injArr)
        } else rootObj.remove("injection")
        val tmpJson = File(context.cacheDir, "ventoy.json").apply { writeText(rootObj.toString(2), Charsets.UTF_8) }
        val jsonOk = try {
            Shell.cmd("mkdir -p $TEMP_VENTOY_MNT/ventoy && cp -f ${shellQuote(tmpJson.absolutePath)} $TEMP_VENTOY_MNT/ventoy/ventoy.json 2>&1").exec().isSuccess
        } finally { tmpJson.delete() }
        if (!jsonOk) {
            AppLog.e("ventoy", "Failed to write /ventoy/ventoy.json on mounted image")
            return false
        }
        return driversOk
    }

    private fun readPocketBootMetaOnMounted(defaultCheck: Boolean, defaultNro: Boolean): PocketBootDriveMeta {
        val hasDrv = Shell.cmd("[ -f $TEMP_VENTOY_MNT/ventoy/drivers_inject.zip ] && echo 1 || echo 0").exec().out.lastOrNull()?.trim() == "1"
        val raw = Shell.cmd("cat $TEMP_VENTOY_MNT/ventoy/pocketboot_meta.json 2>/dev/null").exec().out.joinToString("\n")
        if (raw.isBlank()) {
            return PocketBootDriveMeta(
                exists = false,
                experience = WindowsExperienceConfig.stock().copy(bypassRequirements = defaultCheck, bypassMicrosoftAccount = defaultNro),
                winUtil = WinUtilTweaksConfig(),
                hasDriversZip = hasDrv,
                excludedAutoInstallIsos = emptySet()
            )
        }
        return runCatching {
            val o = JSONObject(raw)
            val exp = WindowsExperienceConfig(
                bypassRequirements = o.optBoolean("bypassRequirements", defaultCheck),
                bypassMicrosoftAccount = o.optBoolean("bypassMicrosoftAccount", defaultNro),
                disableDataCollection = o.optBoolean("disableDataCollection", false),
                disableBitLocker = o.optBoolean("disableBitLocker", false),
                qolImprovements = o.optBoolean("qolImprovements", false),
                disableSponsoredApps = o.optBoolean("disableSponsoredApps", false),
                classicContextMenu = false,
                skipWifiSetup = o.optBoolean("skipWifiSetup", false),
                createLocalUser = o.optBoolean("createLocalUser", false),
                localUsername = o.optString("localUsername", ""),
                skipOobe = o.optBoolean("skipOobe", false),
                applySkuSiPolicy = o.optBoolean("applySkuSiPolicy", false),
                externalUnattendXmlPath = o.optString("externalUnattendXmlPath", ""),
                customPostInstallScriptPath = o.optString("customPostInstallScriptPath", ""),
                useCa2023Bootloaders = o.optBoolean("useCa2023Bootloaders", false)
            )
            val legacyClassic = o.optBoolean("classicContextMenu", false)
            val excluded = mutableSetOf<String>()
            o.optJSONArray("excludedAutoInstallIsos")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optString(i, "").trim().takeIf { it.isNotEmpty() }?.let { excluded.add(normalizeVentoyRelPath(it)) }
                }
            }
            val profileIds = parseIsoProfileIdsJson(o.optJSONObject("isoProfileIds"))
            val customMap = LinkedHashMap<String, String>()
            o.optJSONObject("savedCustomProfiles")?.let { cp ->
                val keys = cp.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = cp.optString(k, "").trim()
                    if (k.isNotBlank() && v.isNotBlank()) customMap[k] = v
                }
            }
            PocketBootDriveMeta(
                exists = true,
                experience = exp,
                winUtil = WinUtilTweaksConfig.fromJsonString(o.optString("winUtilJson", ""), legacyClassicContextMenu = legacyClassic),
                hasDriversZip = hasDrv,
                excludedAutoInstallIsos = excluded,
                isoProfileIds = profileIds,
                savedCustomProfiles = customMap
            )
        }.getOrDefault(
            PocketBootDriveMeta(
                exists = false,
                experience = WindowsExperienceConfig.stock().copy(bypassRequirements = defaultCheck, bypassMicrosoftAccount = defaultNro),
                winUtil = WinUtilTweaksConfig(),
                hasDriversZip = hasDrv,
                excludedAutoInstallIsos = emptySet()
            )
        )
    }

    private fun readVentoyJsonOnMounted(): Pair<Boolean, Boolean> {
        val txt = Shell.cmd("cat $TEMP_VENTOY_MNT/ventoy/ventoy.json 2>/dev/null").exec().out.joinToString("\n")
        if (txt.isBlank()) return true to true
        return runCatching {
            val obj = JSONObject(txt)
            val arr = obj.optJSONArray("control") ?: return true to true
            var check = true
            var nro = true
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                if (item.has("VTOY_WIN11_BYPASS_CHECK")) check = item.optString("VTOY_WIN11_BYPASS_CHECK") != "0"
                if (item.has("VTOY_WIN11_BYPASS_NRO")) nro = item.optString("VTOY_WIN11_BYPASS_NRO") != "0"
            }
            check to nro
        }.getOrDefault(true to true)
    }

    fun cancelActiveBuild() {
        BuildThermalHelper.cancelActiveBuildProcess()
    }

    suspend fun buildVentoyImage(
        context: Context,
        config: VentoyBuildConfig,
        onProgress: (WindowsBuildProgress) -> Unit
    ): ActionResult = withContext(Dispatchers.IO) {
        BuildThermalHelper.resetCancelFlag()
        val ts = nowTs()
        val entries = mutableListOf<LogEntry>()
        val isDirectBlock = config.directBlockTarget != null
        val safeDir = UsbGadgetEngine.resolveDirectPath(config.outputDir).trimEnd('/')
        val safeName = if (isDirectBlock) {
            config.directBlockTarget?.displayTitle ?: "USB-C OTG Drive"
        } else {
            UsbGadgetEngine.sanitizeOutputFileName(config.outputName, ".img", IsoInspector.DEFAULT_MULTIBOOT_FILE_BASE)
        }
        var outPath = if (isDirectBlock) config.directBlockTarget?.devPath.orEmpty() else "$safeDir/$safeName"
        var qOut = shellQuote(outPath)
        val qDir = shellQuote(safeDir)
        var loopDev = ""
        var loopIsLoopNode = true
        var imgAllocated = false
        var verifiedOtg: OtgUsbDevice? = null

        fun cleanupVentoyBuild(deletePartial: Boolean) {
            if (loopDev.isNotEmpty()) {
                BuildThermalHelper.unmountAndDetachClean(
                    mountPoints = listOf(TEMP_VENTOY_MNT),
                    loopDevices = if (loopIsLoopNode) listOf(loopDev) else emptyList(),
                    removeDirs = true
                )
                loopDev = ""
            }
            if (deletePartial && imgAllocated && !isDirectBlock) {
                Shell.cmd("rm -f $qOut 2>/dev/null || true").exec()
            }
        }

        return@withContext runCatching {
            if (!Shell.getShell().isRoot) {
                return@withContext ActionResult(false, "Root access is required.", entries = entries)
            }
            if (!isDirectBlock) {
                config.initialIsoToAdd?.let { initIso ->
                    if (outPath.equals(UsbGadgetEngine.resolveDirectPath(initIso.path), ignoreCase = true)) {
                        return@withContext ActionResult(false, "Output drive cannot overwrite the source ISO.", entries = entries)
                    }
                }
                if (UsbGadgetEngine.getStatus().mountedLunFor(outPath) != null) {
                    return@withContext ActionResult(false, "$safeName is currently mounted to your PC. Unmount it before overwriting.", entries = entries)
                }
            }

            onProgress(WindowsBuildProgress("Checking Multi-Boot engine...", "Loading offline boot files", 0.06f, true))
            val bundle = resolveBootBundle(context)
                ?: return@withContext ActionResult(
                    false,
                    "Multi-Boot engine files missing. Open Settings → Multi-Boot Engine → Update.",
                    entries = entries
                )

            val allDriverDirs = (config.extraDriverPackDirs + listOf(config.driversDir))
                .map { it.trim() }.filter { it.isNotBlank() }.distinct()
            val drvSizeBytes = allDriverDirs.sumOf { UsbGadgetEngine.queryDirSizeBytes(it) }
            val initIsoSizeBytes = config.initialIsoToAdd?.let { initIso ->
                val resolvedInit = UsbGadgetEngine.resolveDirectPath(initIso.path)
                val sz = Shell.cmd("stat -c '%s' ${shellQuote(resolvedInit)} 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: initIso.sizeBytes
                if (sz <= 0L) {
                    return@withContext ActionResult(false, "Source ISO not found or empty: ${initIso.name}", entries = entries)
                }
                sz
            } ?: 0L

            val effectiveScheme: PartitionScheme
            val layout: DiskLayoutSpec
            val sizeLabel: String
            if (isDirectBlock) {
                val reqTarget = config.directBlockTarget
                    ?: return@withContext ActionResult(false, "No physical USB-C OTG drive selected.", entries = entries)
                onProgress(WindowsBuildProgress("Verifying USB-C drive...", reqTarget.displayTitle, 0.10f, true))
                val (prepDev, prepErr) = OtgUsbFlasher.verifyPhysicalOtgDisk(reqTarget)
                if (prepDev == null) {
                    return@withContext ActionResult(false, prepErr ?: "USB-C OTG drive preparation failed.", entries = entries)
                }
                verifiedOtg = prepDev
                outPath = prepDev.devPath
                qOut = shellQuote(outPath)
                effectiveScheme = DiskPartitioner.effectiveSchemeForDisk(config.scheme, prepDev.sizeBytes)
                val minPart1Bytes = (initIsoSizeBytes + drvSizeBytes + (192L * 1024L * 1024L)).coerceAtLeast(128L * 1024L * 1024L)
                layout = DiskPartitioner.calculateFixedVentoyLayout(
                    totalDiskBytes = prepDev.sizeBytes,
                    minPart1Bytes = minPart1Bytes,
                    scheme = effectiveScheme
                ) ?: return@withContext ActionResult(
                    false,
                    "USB pen drive (${UsbGadgetEngine.formatBytes(prepDev.sizeBytes)}) is too small for Multi-Boot + selected ISO/drivers (need at least ${UsbGadgetEngine.formatBytes(minPart1Bytes + 64L * 1024L * 1024L)}).",
                    entries = entries
                )
                sizeLabel = UsbGadgetEngine.formatBytes(prepDev.sizeBytes)
            } else {
                effectiveScheme = config.scheme
                layout = DiskPartitioner.calculateVentoyLayoutMb(config.sizeMb, effectiveScheme)
                sizeLabel = if (config.sizeMb >= 1024) {
                    String.format(Locale.US, "%.1f GB", config.sizeMb / 1024.0).replace(".0 GB", " GB")
                } else {
                    "${config.sizeMb} MB"
                }
                config.initialIsoToAdd?.let { initIso ->
                    val requiredPart1Bytes = initIsoSizeBytes + drvSizeBytes + (192L * 1024L * 1024L)
                    if (layout.part1SizeBytes < requiredPart1Bytes) {
                        val minGb = ((requiredPart1Bytes + (1024L * 1024L * 1024L) - 1L) / (1024L * 1024L * 1024L)).coerceAtLeast(1L)
                        return@withContext ActionResult(
                            false,
                            "Drive size ($sizeLabel) is too small for ${initIso.name} (${UsbGadgetEngine.formatBytes(initIsoSizeBytes)}). Increase Drive Capacity to at least $minGb GB and try again.",
                            entries = entries
                        )
                    }
                    val rawPhoneFreeB = queryHostFreeSpaceBytes(safeDir)
                    val existingOutAllocB = Shell.cmd("stat -c '%b' $qOut 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull()?.times(512L)?.coerceAtLeast(0L) ?: 0L
                    val effectivePhoneFreeB = if (rawPhoneFreeB >= 0L) rawPhoneFreeB + existingOutAllocB else -1L
                    val phoneNeededB = initIsoSizeBytes + drvSizeBytes + (96L * 1024L * 1024L)
                    if (effectivePhoneFreeB in 0L until phoneNeededB) {
                        return@withContext ActionResult(
                            false,
                            "Not enough free phone storage (${UsbGadgetEngine.formatBytes(effectivePhoneFreeB)} available). Need at least ${UsbGadgetEngine.formatBytes(phoneNeededB)} free to copy ${initIso.name}.",
                            entries = entries
                        )
                    }
                }
                if (config.initialIsoToAdd == null && drvSizeBytes > 0L) {
                    val requiredDrvPart1Bytes = drvSizeBytes + (192L * 1024L * 1024L)
                    if (layout.part1SizeBytes < requiredDrvPart1Bytes) {
                        val minGb = ((requiredDrvPart1Bytes + (1024L * 1024L * 1024L) - 1L) / (1024L * 1024L * 1024L)).coerceAtLeast(1L)
                        return@withContext ActionResult(
                            false,
                            "Drive size ($sizeLabel) is too small for the selected Drivers folder (${UsbGadgetEngine.formatBytes(drvSizeBytes)}). Increase Drive Capacity to at least $minGb GB and try again.",
                            entries = entries
                        )
                    }
                    val rawPhoneFreeB = queryHostFreeSpaceBytes(safeDir)
                    val existingOutAllocB = Shell.cmd("stat -c '%b' $qOut 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull()?.times(512L)?.coerceAtLeast(0L) ?: 0L
                    val effectivePhoneFreeB = if (rawPhoneFreeB >= 0L) rawPhoneFreeB + existingOutAllocB else -1L
                    val phoneNeededB = drvSizeBytes + (96L * 1024L * 1024L)
                    if (effectivePhoneFreeB in 0L until phoneNeededB) {
                        return@withContext ActionResult(
                            false,
                            "Not enough free phone storage (${UsbGadgetEngine.formatBytes(effectivePhoneFreeB)} available). Need at least ${UsbGadgetEngine.formatBytes(phoneNeededB)} free for the Drivers folder.",
                            entries = entries
                        )
                    }
                }
            }
            val procFs = Shell.cmd("cat /proc/filesystems 2>/dev/null").exec().out
                .map { it.trim().substringAfterLast('\t').substringAfterLast(' ').lowercase() }
                .filter { it.isNotEmpty() }
                .toSet()

            val exfatFormatter = WindowsImageBuilder.findBundledBinary(
                context,
                "libmkfs_exfat.so",
                listOf("mkfs.exfat", "mkfs.exfat_sec", "mkexfatfs")
            )
            val ntfsFormatter = WindowsImageBuilder.findBundledBinary(
                context,
                "libmkfs_ntfs.so",
                listOf("mkfs.ntfs", "mkntfs")
            )
            val hasKernelExfat = "exfat" in procFs || "sdfat" in procFs
            val useExfat = when (config.filesystem) {
                VentoyFilesystem.AUTO -> exfatFormatter != null && hasKernelExfat
                VentoyFilesystem.EXFAT -> exfatFormatter != null && hasKernelExfat
                VentoyFilesystem.NTFS -> false
            }
            if (!useExfat && ntfsFormatter == null) {
                return@withContext ActionResult(false, "No NTFS or exFAT formatter found.", entries = entries)
            }

            // Step 1: Allocate SPARSE .img (skipped when writing directly to physical OTG drive)
            if (!isDirectBlock) {
                onProgress(
                    WindowsBuildProgress(
                        "Creating $sizeLabel sparse Multi-Boot drive...",
                        "Engine v${bundle.version} (${effectiveScheme.label} · ${if (useExfat) "exFAT" else "NTFS"})",
                        0.16f,
                        false
                    )
                )
                val allocRes = Shell.cmd(
                    "mkdir -p $qDir && rm -f $qOut && (truncate -s ${layout.totalBytes} $qOut 2>/dev/null || dd if=/dev/zero of=$qOut bs=1M count=0 seek=${layout.totalBytes / (1024L * 1024L)} 2>/dev/null)"
                ).exec()
                if (!allocRes.isSuccess) {
                    return@withContext ActionResult(false, "Failed to create sparse image at $outPath.", entries = entries)
                }
                imgAllocated = true
            } else {
                val otgToWipe = verifiedOtg ?: return@withContext ActionResult(false, "USB-C OTG drive unavailable.", entries = entries)
                onProgress(WindowsBuildProgress("Unmounting & wiping USB drive...", otgToWipe.displayTitle, 0.18f, true))
                OtgUsbFlasher.unmountAndWipeOtgDisk(otgToWipe, entries, ts)?.let { err ->
                    return@withContext ActionResult(false, err, entries = entries)
                }
            }

            // Step 2: Write Multi-Boot GPT/MBR partition table + boot.img + core.img + 32 MB EFI
            onProgress(WindowsBuildProgress("Writing Multi-Boot bootloader...", "Preparing 32 MB EFI boot partition (${effectiveScheme.label})", 0.34f, false))
            val writeErr = writeVentoyBootStructures(
                context = context,
                outPath = outPath,
                scheme = effectiveScheme,
                layout = layout,
                bundle = bundle,
                writePartitionTable = true
            )
            if (writeErr != null) {
                cleanupVentoyBuild(deletePartial = true)
                return@withContext ActionResult(false, "Multi-Boot bootloader write failed: $writeErr", entries = entries)
            }
            entries.add(LogEntry(ts, "multiboot", "Wrote Multi-Boot v${bundle.version} ${effectiveScheme.label} + EFI partition at LBA=${layout.part2StartLba}"))

            // Step 3: Attach Partition 1 & format NTFS or exFAT
            onProgress(
                WindowsBuildProgress(
                    "Formatting Partition 1...",
                    if (useExfat) "exFAT" else "NTFS (Universal)",
                    0.56f,
                    false
                )
            )
            val otgForAttach = verifiedOtg
            if (otgForAttach != null) {
                val (attached, isLoop) = OtgUsbFlasher.attachOtgPartitionSlice(otgForAttach, 1, layout.part1OffsetBytes, layout.part1SizeBytes)
                loopDev = attached
                loopIsLoopNode = isLoop
            } else {
                loopDev = attachPartition1Loop(outPath, layout.part1OffsetBytes, layout.part1SizeBytes)
                loopIsLoopNode = true
            }
            if (loopDev.isBlank() || !loopDev.startsWith("/dev/")) {
                cleanupVentoyBuild(deletePartial = true)
                return@withContext ActionResult(false, "Could not attach Multi-Boot Partition 1.", entries = entries)
            }
            val qLoop = shellQuote(loopDev)

            val defaultMbLbl = IsoInspector.defaultMultiBootLabel(useExfat)
            val volLabel = if (useExfat) {
                IsoInspector.sanitizeFatLabel(config.volumeLabel.ifBlank { defaultMbLbl }, defaultMbLbl, uppercase = false)
            } else {
                IsoInspector.sanitizeNtfsLabel(config.volumeLabel.ifBlank { defaultMbLbl }, defaultMbLbl)
            }
            val qVolLbl = shellQuote(volLabel)
            val fmtRes = if (useExfat) {
                val fmtBin = exfatFormatter ?: run {
                    cleanupVentoyBuild(deletePartial = true)
                    return@withContext ActionResult(false, "exFAT formatter unavailable on device.", entries = entries)
                }
                val qFmt = shellQuote(fmtBin)
                Shell.cmd("$qFmt -L $qVolLbl $qLoop 2>&1 || $qFmt -n $qVolLbl $qLoop 2>&1 || $qFmt $qLoop 2>&1").exec()
            } else {
                val fmtBin = ntfsFormatter ?: run {
                    cleanupVentoyBuild(deletePartial = true)
                    return@withContext ActionResult(false, "NTFS formatter unavailable on device.", entries = entries)
                }
                val qFmt = shellQuote(fmtBin)
                Shell.cmd("$qFmt -F -Q -c 4096 -L $qVolLbl -H 255 -S 63 -p ${layout.part1StartLba} $qLoop 2>&1").exec()
            }
            if (!fmtRes.isSuccess) {
                cleanupVentoyBuild(deletePartial = true)
                val err = (fmtRes.out + fmtRes.err).joinToString(" ").take(200)
                return@withContext ActionResult(false, "Multi-Boot format failed: $err", entries = entries)
            }

            // Step 4: Mount Partition 1, write ventoy.json bypasses, optionally copy/move initial ISO
            onProgress(WindowsBuildProgress("Configuring Multi-Boot...", "Writing boot configuration", 0.70f, false))
            val mntType = mountVentoyPartition1(context, loopDev)
            if (mntType == null) {
                cleanupVentoyBuild(deletePartial = true)
                return@withContext ActionResult(false, "Could not mount formatted Partition 1 to configure Multi-Boot drive.", entries = entries)
            }
            config.initialIsoToAdd?.let { iso ->
                val srcPath = UsbGadgetEngine.resolveDirectPath(iso.path)
                val destName = iso.name
                val destPath = "$TEMP_VENTOY_MNT/$destName"
                val srcSize = Shell.cmd("stat -c '%s' ${shellQuote(srcPath)} 2>/dev/null")
                    .exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: iso.sizeBytes.coerceAtLeast(1L)
                val (_, partFreeB) = queryMountSpaceBytes(TEMP_VENTOY_MNT)
                val requiredInsideB = srcSize + drvSizeBytes + (32L * 1024L * 1024L)
                if (partFreeB <= 0L || partFreeB < requiredInsideB) {
                    val minGb = ((requiredInsideB + (192L * 1024L * 1024L) + (1024L * 1024L * 1024L) - 1L) / (1024L * 1024L * 1024L)).coerceAtLeast(1L)
                    cleanupVentoyBuild(deletePartial = true)
                    return@withContext ActionResult(
                        false,
                        "Partition 1 only has ${if (partFreeB > 0L) UsbGadgetEngine.formatBytes(partFreeB) else "insufficient"} usable space for $destName (${UsbGadgetEngine.formatBytes(srcSize)}). Increase Drive Capacity to at least $minGb GB and retry.",
                        entries = entries
                    )
                }
                onProgress(
                    WindowsBuildProgress(
                        stage = if (config.moveInitialIso) "Moving ISO into Multi-Boot..." else "Copying ISO into Multi-Boot...",
                        detail = "$destName (${UsbGadgetEngine.formatBytes(srcSize)})",
                        progress = 0.72f,
                        isIndeterminate = false
                    )
                )
                var otgYankedMb = false
                val otgCheckDev = verifiedOtg
                val copyJob = launch(Dispatchers.IO) {
                    while (isActive) {
                        delay(600L)
                        if (otgCheckDev != null && !OtgUsbFlasher.isOtgDeviceStillConnected(otgCheckDev.devName)) {
                            otgYankedMb = true
                            BuildThermalHelper.cancelActiveBuildProcess()
                            break
                        }
                        val cur = Shell.cmd("stat -c '%s' ${shellQuote(destPath)} 2>/dev/null")
                            .exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
                        val frac = (cur.toFloat() / srcSize.toFloat()).coerceIn(0f, 1f)
                        onProgress(
                            WindowsBuildProgress(
                                stage = if (config.moveInitialIso) "Moving ISO into Multi-Boot..." else "Copying ISO into Multi-Boot...",
                                detail = "$destName • ${UsbGadgetEngine.formatBytes(cur)} / ${UsbGadgetEngine.formatBytes(srcSize)}",
                                progress = 0.72f + frac * 0.24f,
                                isIndeterminate = false
                            )
                        )
                    }
                }
                val vProf = BuildThermalHelper.currentDefaultThermalProfile()
                val cpRes = try {
                    BuildThermalHelper.runIsolatedRootScript(
                        context,
                        "ventoy_cp",
                        "set -e\n${BuildThermalHelper.thermalExecPrefix(vProf)}\n\$THERM_PFX cp -f ${shellQuote(srcPath)} ${shellQuote(destPath)} 2>&1",
                        trackPid = true
                    )
                } finally {
                    copyJob.cancel()
                }
                if (otgYankedMb) {
                    cleanupVentoyBuild(deletePartial = true)
                    return@withContext ActionResult(false, "USB-C pen drive was unplugged while copying $destName.", entries = entries)
                }
                if (!isActive || BuildThermalHelper.isBuildCancelled()) {
                    cleanupVentoyBuild(deletePartial = true)
                    return@withContext ActionResult(false, "Multi-Boot drive build cancelled.", entries = entries)
                }
                val copiedBytes = Shell.cmd("stat -c '%s' ${shellQuote(destPath)} 2>/dev/null")
                    .exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
                if (!cpRes.isSuccess || copiedBytes != srcSize) {
                    Shell.cmd("rm -f ${shellQuote(destPath)} 2>/dev/null || true").exec()
                    cleanupVentoyBuild(deletePartial = true)
                    val rawErr = (cpRes.out + cpRes.err).joinToString(" ").take(120).trim()
                    entries.add(LogEntry(ts, "multiboot", "Copy failed for $destName ($copiedBytes / $srcSize bytes): $rawErr", true))
                    return@withContext ActionResult(
                        false,
                        "Failed to copy $destName (wrote ${UsbGadgetEngine.formatBytes(copiedBytes)} of ${UsbGadgetEngine.formatBytes(srcSize)}). Check drive capacity and try again.",
                        entries = entries
                    )
                }
                if (config.moveInitialIso) {
                    Shell.cmd("rm -f ${shellQuote(srcPath)} 2>/dev/null").exec()
                }
                entries.add(LogEntry(ts, "multiboot", "${if (config.moveInitialIso) "Moved" else "Copied"} $destName (${UsbGadgetEngine.formatBytes(copiedBytes)} verified) into Multi-Boot drive"))
            }
            val driversPackedOk = writeVentoyJsonOnMounted(context, config.experience.bypassRequirements, config.experience.bypassMicrosoftAccount, config.experience, config.winUtil, config.driversDir, extraDriverPackDirs = config.extraDriverPackDirs)
            if (!driversPackedOk && allDriverDirs.isNotEmpty()) {
                entries.add(LogEntry(ts, "multiboot", "Warning: Drivers folder could not be packed into drivers_inject.zip.", true))
            }
            entries.add(LogEntry(ts, "multiboot", "Mounted Partition 1 via $mntType ($volLabel) and synced Windows boot config & drivers"))

            onProgress(
                WindowsBuildProgress(
                    stage = if (isDirectBlock) "Flushing USB write cache — do NOT unplug..." else "Finalizing Multi-Boot drive...",
                    detail = if (isDirectBlock) "Syncing partition table on $safeName" else "Syncing & fixing storage permissions",
                    progress = 0.96f,
                    isIndeterminate = isDirectBlock
                )
            )
            cleanupVentoyBuild(deletePartial = false)

            val drvWarn = if (!driversPackedOk && allDriverDirs.isNotEmpty()) " (warning: Drivers failed to pack)" else ""
            val otgDone = verifiedOtg
            if (otgDone != null) {
                if (!OtgUsbFlasher.isOtgDeviceStillConnected(otgDone.devName)) {
                    return@withContext ActionResult(false, "USB-C pen drive was disconnected before final flush completed.", entries = entries)
                }
                OtgUsbFlasher.finalizeOtgDiskClean(otgDone)
                onProgress(WindowsBuildProgress("USB Ready!", "Safe to unplug ${otgDone.displayTitle}", 1f, false))
                ActionResult(
                    success = true,
                    userMessage = "Installed Multi-Boot drive on ${otgDone.displayTitle} ($sizeLabel, ${effectiveScheme.label}, ${if (useExfat) "exFAT" else "NTFS"})$drvWarn. Safe to unplug USB-C OTG drive.",
                    createdPath = null,
                    entries = entries
                )
            } else {
                UsbGadgetEngine.fixUserStoragePermissions(context, safeDir, isDir = true)
                UsbGadgetEngine.fixUserStoragePermissions(context, outPath, isDir = false)
                val vOutBytes = Shell.cmd("stat -c '%s' $qOut 2>/dev/null || echo 0").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
                if (vOutBytes > 0L) UsbGadgetEngine.syncMediaStoreFileSize(context, outPath, vOutBytes)
                IsoInspector.invalidate(outPath)

                onProgress(WindowsBuildProgress("Done!", safeName, 1f, false))
                ActionResult(
                    success = true,
                    userMessage = "Created Multi-Boot drive: $safeName ($sizeLabel sparse, ${if (useExfat) "exFAT" else "NTFS"})$drvWarn.",
                    createdPath = outPath,
                    entries = entries
                )
            }
        }.getOrElse { e ->
            cleanupVentoyBuild(deletePartial = true)
            entries.add(LogEntry(ts, "multiboot", "Error: ${e.message}", true))
            ActionResult(false, "Multi-Boot build failed: ${e.message ?: "Unexpected error"}", entries = entries)
        }
    }

    suspend fun inspectDriveContents(context: Context, imgPath: String): VentoyDriveContents? = withContext(Dispatchers.IO) {
        val resolved = UsbGadgetEngine.resolveDirectPath(imgPath)
        val info = probeVentoyImage(resolved) ?: return@withContext null
        val loopDev = attachPartition1Loop(resolved, info.part1OffsetBytes, info.part1SizeBytes)
        if (loopDev.isBlank() || !loopDev.startsWith("/dev/")) return@withContext null
        return@withContext try {
            val fsLabel = mountVentoyPartition1(context, loopDev) ?: return@withContext null
            val (queriedTotalB, queriedFreeB) = queryMountSpaceBytes(TEMP_VENTOY_MNT)
            val totalB = if (queriedTotalB > 0L) queriedTotalB else info.part1SizeBytes
            val freeB = if (queriedFreeB >= 0L) queriedFreeB else 0L

            val fileLines = Shell.cmd(
                """
                find $TEMP_VENTOY_MNT -maxdepth 3 -type f \( -iname '*.iso' -o -iname '*.img' -o -iname '*.wim' -o -iname '*.vhd' -o -iname '*.vhdx' \) 2>/dev/null | while IFS= read -r f; do
                    sz=${'$'}(stat -c '%s' "${'$'}f" 2>/dev/null)
                    rel=${'$'}{f#$TEMP_VENTOY_MNT/}
                    echo "${'$'}sz|${'$'}rel"
                done
                """.trimIndent()
            ).exec().out

            val items = fileLines.mapNotNull { line ->
                val sep = line.indexOf('|')
                if (sep <= 0) return@mapNotNull null
                val sz = line.substring(0, sep).trim().toLongOrNull() ?: 0L
                val rel = line.substring(sep + 1).trim()
                if (rel.isEmpty() || rel.startsWith("ventoy/")) return@mapNotNull null
                VentoyIsoItem(name = rel.substringAfterLast('/'), relativePath = rel, sizeBytes = sz)
            }.sortedBy { it.name.lowercase() }

            val (bypassCheck, bypassNro) = readVentoyJsonOnMounted()
            val meta = readPocketBootMetaOnMounted(bypassCheck, bypassNro)
            val rawJson = Shell.cmd("cat $TEMP_VENTOY_MNT/ventoy/ventoy.json 2>/dev/null").exec().out.joinToString("\n")
            val rootJson = runCatching { if (rawJson.isNotBlank()) JSONObject(rawJson) else JSONObject() }.getOrDefault(JSONObject())
            val menuCfg = VentoyThemeCatalog.readMenuConfig(rootJson)
            val persList = VentoyThemeCatalog.readPersistenceEntries(rootJson).map { pe ->
                val datSz = Shell.cmd("stat -c '%s' ${shellQuote("$TEMP_VENTOY_MNT${pe.backendPath}")} 2>/dev/null")
                    .exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
                pe.copy(sizeBytes = datSz)
            }
            VentoyDriveContents(
                info = info,
                fsType = fsLabel,
                totalBytes = totalB,
                freeBytes = freeB,
                files = items,
                win11BypassCheck = bypassCheck,
                win11BypassNro = bypassNro,
                savedExperience = meta.experience,
                savedWinUtil = meta.winUtil,
                hasDriversZip = meta.hasDriversZip,
                excludedAutoInstallIsos = meta.excludedAutoInstallIsos,
                isoProfileIds = meta.isoProfileIds,
                savedCustomProfiles = meta.savedCustomProfiles,
                menuConfig = menuCfg,
                persistenceEntries = persList
            )
        } finally {
            unmountVentoyPartition1(loopDev)
        }
    }

    internal suspend fun mountedGuardError(resolvedImg: String, actionLabel: String): String? {
        return if (UsbGadgetEngine.getStatus().mountedLunFor(resolvedImg) != null) {
            "${resolvedImg.substringAfterLast('/')} is currently mounted to your PC. Unmount it before $actionLabel."
        } else null
    }

    suspend fun addIsoToVentoy(
        context: Context,
        ventoyImgPath: String,
        sourceIsoPath: String,
        moveFile: Boolean,
        onProgress: (WindowsBuildProgress) -> Unit
    ): ActionResult = withContext(Dispatchers.IO) {
        val ts = nowTs()
        val entries = mutableListOf<LogEntry>()
        val resolvedImg = UsbGadgetEngine.resolveDirectPath(ventoyImgPath)
        val resolvedSrc = UsbGadgetEngine.resolveDirectPath(sourceIsoPath)
        mountedGuardError(resolvedImg, "adding ISOs")?.let { return@withContext ActionResult(false, it, entries = entries) }
        if (moveFile) {
            mountedGuardError(resolvedSrc, "moving it")?.let { return@withContext ActionResult(false, it, entries = entries) }
        }
        val isoName = resolvedSrc.substringAfterLast('/')
        val info = probeVentoyImage(resolvedImg)
            ?: return@withContext ActionResult(false, "Selected file is not a valid Multi-Boot .img drive.", entries = entries)

        val srcSize = Shell.cmd("stat -c '%s' ${shellQuote(resolvedSrc)} 2>/dev/null")
            .exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
        if (srcSize <= 0L) {
            return@withContext ActionResult(false, "Source ISO not found or empty.", entries = entries)
        }

        val loopDev = attachPartition1Loop(resolvedImg, info.part1OffsetBytes, info.part1SizeBytes)
        if (loopDev.isBlank() || !loopDev.startsWith("/dev/")) {
            return@withContext ActionResult(false, "Could not attach Multi-Boot partition.", entries = entries)
        }

        return@withContext try {
            onProgress(WindowsBuildProgress("Opening Multi-Boot drive...", "Mounting Partition 1", 0.05f, true))
            val fsLabel = mountVentoyPartition1(context, loopDev)
                ?: return@withContext ActionResult(false, "Could not mount Multi-Boot Partition 1.", entries = entries)

            val destPath = "$TEMP_VENTOY_MNT/$isoName"
            val existingDestSize = Shell.cmd("stat -c '%s' ${shellQuote(destPath)} 2>/dev/null")
                .exec().out.firstOrNull()?.trim()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val (_, rawFreeB) = queryMountSpaceBytes(TEMP_VENTOY_MNT)
            val effectiveFreeB = if (rawFreeB >= 0L) rawFreeB + existingDestSize else -1L
            val neededInsideB = srcSize + (32L * 1024L * 1024L)
            if (effectiveFreeB <= 0L || effectiveFreeB < neededInsideB) {
                return@withContext ActionResult(
                    false,
                    "Not enough free space inside Multi-Boot drive. Need ${UsbGadgetEngine.formatBytes(srcSize)}, only ${if (effectiveFreeB > 0L) UsbGadgetEngine.formatBytes(effectiveFreeB) else "0 B"} available. Use 'Resize Drive' to increase capacity first.",
                    entries = entries
                )
            }
            val imgParent = resolvedImg.substringBeforeLast('/', "/data/media/0/Download")
            val rawPhoneFreeB = queryHostFreeSpaceBytes(imgParent)
            val effectivePhoneFreeB = if (rawPhoneFreeB >= 0L) rawPhoneFreeB + existingDestSize else -1L
            if (effectivePhoneFreeB in 0L until (srcSize + (64L * 1024L * 1024L))) {
                return@withContext ActionResult(
                    false,
                    "Not enough free phone storage (${UsbGadgetEngine.formatBytes(effectivePhoneFreeB)} available) to copy $isoName (${UsbGadgetEngine.formatBytes(srcSize)}).",
                    entries = entries
                )
            }
            val verb = if (moveFile) "Moving" else "Copying"
            val progressJob = launch(Dispatchers.IO) {
                while (isActive) {
                    delay(550L)
                    val cur = Shell.cmd("stat -c '%s' ${shellQuote(destPath)} 2>/dev/null")
                        .exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
                    val frac = (cur.toFloat() / srcSize.toFloat()).coerceIn(0f, 1f)
                    onProgress(
                        WindowsBuildProgress(
                            stage = "$verb $isoName...",
                            detail = "${UsbGadgetEngine.formatBytes(cur)} / ${UsbGadgetEngine.formatBytes(srcSize)} ($fsLabel)",
                            progress = 0.08f + frac * 0.86f,
                            isIndeterminate = false
                        )
                    )
                }
            }

            val cpRes = Shell.cmd("cp -f ${shellQuote(resolvedSrc)} ${shellQuote(destPath)} 2>&1").exec()
            progressJob.cancel()

            val copiedBytes = Shell.cmd("stat -c '%s' ${shellQuote(destPath)} 2>/dev/null")
                .exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
            if (!cpRes.isSuccess || copiedBytes != srcSize) {
                Shell.cmd("rm -f ${shellQuote(destPath)} 2>/dev/null").exec()
                val err = (cpRes.out + cpRes.err).joinToString(" ").take(160).trim()
                return@withContext ActionResult(
                    false,
                    "Copy incomplete (wrote ${UsbGadgetEngine.formatBytes(copiedBytes)} of ${UsbGadgetEngine.formatBytes(srcSize)}). Partial file removed — resize drive or check free space.${if (err.isNotBlank()) " ($err)" else ""}",
                    entries = entries
                )
            }

            if (moveFile) {
                Shell.cmd("rm -f ${shellQuote(resolvedSrc)} 2>/dev/null").exec()
            }

            val (curChk, curNro) = readVentoyJsonOnMounted()
            writeVentoyJsonOnMounted(context, curChk, curNro)
            onProgress(WindowsBuildProgress("Syncing Multi-Boot drive...", "Flushing writes safely", 0.97f, false))
            entries.add(LogEntry(ts, "multiboot", "${if (moveFile) "Moved" else "Copied"} $isoName into ${resolvedImg.substringAfterLast('/')}"))
            ActionResult(true, "${if (moveFile) "Moved" else "Added"} $isoName to Multi-Boot drive.", entries = entries)
        } finally {
            unmountVentoyPartition1(loopDev)
        }
    }

    suspend fun removeIsoFromVentoy(context: Context, ventoyImgPath: String, relativePath: String): ActionResult = withContext(Dispatchers.IO) {
        val resolvedImg = UsbGadgetEngine.resolveDirectPath(ventoyImgPath)
        mountedGuardError(resolvedImg, "removing ISOs")?.let { return@withContext ActionResult(false, it) }
        val info = probeVentoyImage(resolvedImg)
            ?: return@withContext ActionResult(false, "Not a valid Multi-Boot image.")
        val loopDev = attachPartition1Loop(resolvedImg, info.part1OffsetBytes, info.part1SizeBytes)
        if (loopDev.isBlank() || !loopDev.startsWith("/dev/")) {
            return@withContext ActionResult(false, "Could not attach Multi-Boot partition.")
        }
        return@withContext try {
            mountVentoyPartition1(context, loopDev)
                ?: return@withContext ActionResult(false, "Could not mount Multi-Boot partition.")
            val normTargetRel = VentoyThemeCatalog.normalizeRelPath(relativePath)
            val target = "$TEMP_VENTOY_MNT$normTargetRel"
            if (normTargetRel.length <= 1 || !ShellSafety.isStrictChildPath(TEMP_VENTOY_MNT, target)) {
                return@withContext ActionResult(false, "Invalid ISO path inside Multi-Boot image.")
            }
            val res = Shell.cmd("rm -f ${shellQuote(target)} 2>&1").exec()
            if (res.isSuccess) {
                val normRemoved = normalizeVentoyRelPath(normTargetRel)
                val rawJ = Shell.cmd("cat $TEMP_VENTOY_MNT/ventoy/ventoy.json 2>/dev/null").exec().out.joinToString("\n")
                if (rawJ.isNotBlank()) {
                    runCatching {
                        val rootJ = JSONObject(rawJ)
                        val (_, oldDat) = VentoyThemeCatalog.removePersistenceEntry(rootJ, normRemoved)
                        if (!oldDat.isNullOrBlank()) {
                            val safeOldDat = VentoyThemeCatalog.normalizeRelPath(oldDat)
                            val oldDatFull = "$TEMP_VENTOY_MNT$safeOldDat"
                            if (safeOldDat.length > 1 && ShellSafety.isStrictChildPath(TEMP_VENTOY_MNT, oldDatFull)) {
                                Shell.cmd("rm -f ${shellQuote(oldDatFull)} 2>/dev/null || true").exec()
                            }
                        }
                        val curMenu = VentoyThemeCatalog.readMenuConfig(rootJ)
                        if (normRemoved in curMenu.menuAliases) {
                            VentoyThemeCatalog.applyMenuConfigPreservingAll(
                                rootJ,
                                curMenu.copy(menuAliases = curMenu.menuAliases - normRemoved)
                            )
                        }
                        val tmpClean = File(context.cacheDir, "pb_vtoy_rm_clean.json").apply { writeText(rootJ.toString(2), Charsets.UTF_8) }
                        val cleanOk = try {
                            Shell.cmd("cp -f ${shellQuote(tmpClean.absolutePath)} $TEMP_VENTOY_MNT/ventoy/ventoy.json 2>&1").exec().isSuccess
                        } finally {
                            tmpClean.delete()
                        }
                        if (!cleanOk) AppLog.w("ventoy", "Could not update ventoy.json after removing alias for $normRemoved")
                    }
                }
                val (curChk, curNro) = readVentoyJsonOnMounted()
                writeVentoyJsonOnMounted(context, curChk, curNro)
            }
            ActionResult(
                success = res.isSuccess,
                userMessage = if (res.isSuccess) "Removed ${relativePath.substringAfterLast('/')} from Multi-Boot drive." else "Could not remove file."
            )
        } finally {
            unmountVentoyPartition1(loopDev)
        }
    }

    suspend fun updateVentoyJson(context: Context, ventoyImgPath: String, bypassCheck: Boolean, bypassNro: Boolean): ActionResult = withContext(Dispatchers.IO) {
        val resolvedImg = UsbGadgetEngine.resolveDirectPath(ventoyImgPath)
        mountedGuardError(resolvedImg, "updating boot settings")?.let { return@withContext ActionResult(false, it) }
        val info = probeVentoyImage(resolvedImg)
            ?: return@withContext ActionResult(false, "Not a valid Multi-Boot image.")
        val loopDev = attachPartition1Loop(resolvedImg, info.part1OffsetBytes, info.part1SizeBytes)
        if (loopDev.isBlank() || !loopDev.startsWith("/dev/")) {
            return@withContext ActionResult(false, "Could not attach Multi-Boot partition.")
        }
        return@withContext try {
            mountVentoyPartition1(context, loopDev)
                ?: return@withContext ActionResult(false, "Could not mount Multi-Boot partition.")
            writeVentoyJsonOnMounted(context, bypassCheck, bypassNro)
            ActionResult(true, "Saved Multi-Boot Windows 11 bypass settings.")
        } finally {
            unmountVentoyPartition1(loopDev)
        }
    }

    suspend fun updateVentoyCustomization(
        context: Context,
        ventoyImgPath: String,
        experience: WindowsExperienceConfig,
        winUtil: WinUtilTweaksConfig,
        driversDir: String? = null,
        extraDriverPackDirs: List<String>? = null
    ): ActionResult = withContext(Dispatchers.IO) {
        val resolvedImg = UsbGadgetEngine.resolveDirectPath(ventoyImgPath)
        mountedGuardError(resolvedImg, "updating tweaks or drivers")?.let { return@withContext ActionResult(false, it) }
        val info = probeVentoyImage(resolvedImg) ?: return@withContext ActionResult(false, "Not a valid Multi-Boot image.")
        val loopDev = attachPartition1Loop(resolvedImg, info.part1OffsetBytes, info.part1SizeBytes)
        if (loopDev.isBlank() || !loopDev.startsWith("/dev/")) return@withContext ActionResult(false, "Could not attach Multi-Boot partition.")
        return@withContext try {
            mountVentoyPartition1(context, loopDev) ?: return@withContext ActionResult(false, "Could not mount Multi-Boot partition.")
            val driversPackedOk = writeVentoyJsonOnMounted(
                context = context,
                bypassCheck = experience.bypassRequirements,
                bypassNro = experience.bypassMicrosoftAccount,
                experience = experience,
                winUtil = winUtil,
                driversDir = driversDir,
                extraDriverPackDirs = extraDriverPackDirs
            )
            val requestedAnyDrivers = !driversDir.isNullOrBlank() || !extraDriverPackDirs.isNullOrEmpty()
            if (!driversPackedOk && requestedAnyDrivers) {
                ActionResult(false, "Saved tweaks, but failed to pack the selected Drivers (check folder access & free space).")
            } else {
                ActionResult(true, "Saved Windows Experience, System Tweaks & drivers to Multi-Boot drive.")
            }
        } finally { unmountVentoyPartition1(loopDev) }
    }

    suspend fun setIsoProfileSelection(
        context: Context,
        ventoyImgPath: String,
        relativePath: String,
        selectedProfileIds: List<String>,
        customProfileJsonById: Map<String, String> = emptyMap()
    ): ActionResult = withContext(Dispatchers.IO) {
        val resolvedImg = UsbGadgetEngine.resolveDirectPath(ventoyImgPath)
        mountedGuardError(resolvedImg, "updating per-ISO tweak profiles")?.let { return@withContext ActionResult(false, it) }
        val info = probeVentoyImage(resolvedImg) ?: return@withContext ActionResult(false, "Not a valid Multi-Boot image.")
        val loopDev = attachPartition1Loop(resolvedImg, info.part1OffsetBytes, info.part1SizeBytes)
        if (loopDev.isBlank() || !loopDev.startsWith("/dev/")) return@withContext ActionResult(false, "Could not attach Multi-Boot partition.")
        return@withContext try {
            mountVentoyPartition1(context, loopDev) ?: return@withContext ActionResult(false, "Could not mount Multi-Boot partition.")
            val (curChk, curNro) = readVentoyJsonOnMounted()
            val meta = readPocketBootMetaOnMounted(curChk, curNro)
            val normPath = normalizeVentoyRelPath(relativePath)
            val cleanIds = selectedProfileIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            val updatedExcluded = if (cleanIds.isEmpty()) meta.excludedAutoInstallIsos + normPath else meta.excludedAutoInstallIsos - normPath
            val updatedMap = LinkedHashMap<String, List<String>>(meta.isoProfileIds)
            if (cleanIds.isEmpty()) updatedMap.remove(normPath) else updatedMap[normPath] = cleanIds
            writeVentoyJsonOnMounted(
                context = context,
                bypassCheck = curChk,
                bypassNro = curNro,
                experience = meta.experience,
                winUtil = meta.winUtil,
                driversDir = null,
                excludedAutoInstallIsos = updatedExcluded,
                isoProfileIds = updatedMap,
                savedCustomProfiles = customProfileJsonById
            )
            val leaf = relativePath.substringAfterLast('/')
            val msg = when (cleanIds.size) {
                0 -> "Set $leaf to Stock (no tweaks)."
                1 -> "Assigned ${profileDisplayLabel(cleanIds.first())} profile to $leaf."
                else -> "Attached ${cleanIds.size} boot-menu tweak profiles to $leaf."
            }
            ActionResult(true, msg)
        } finally {
            unmountVentoyPartition1(loopDev)
        }
    }

    suspend fun updateMenuConfig(
        context: Context,
        ventoyImgPath: String,
        menuConfig: MultiBootMenuConfig,
        existingRelPaths: Set<String>? = null
    ): ActionResult = withContext(Dispatchers.IO) {
        val resolvedImg = UsbGadgetEngine.resolveDirectPath(ventoyImgPath)
        mountedGuardError(resolvedImg, "updating boot menu settings")?.let { return@withContext ActionResult(false, it) }
        val info = probeVentoyImage(resolvedImg) ?: return@withContext ActionResult(false, "Not a valid Multi-Boot image.")
        val loopDev = attachPartition1Loop(resolvedImg, info.part1OffsetBytes, info.part1SizeBytes)
        if (loopDev.isBlank() || !loopDev.startsWith("/dev/")) return@withContext ActionResult(false, "Could not attach Multi-Boot partition.")
        return@withContext try {
            mountVentoyPartition1(context, loopDev) ?: return@withContext ActionResult(false, "Could not mount Multi-Boot partition.")
            val raw = Shell.cmd("cat $TEMP_VENTOY_MNT/ventoy/ventoy.json 2>/dev/null").exec().out.joinToString("\n")
            val rootObj = runCatching { if (raw.isNotBlank()) JSONObject(raw) else JSONObject() }.getOrDefault(JSONObject())
            VentoyThemeCatalog.applyMenuConfigPreservingAll(rootObj, menuConfig, existingRelPaths)
            VentoyThemeCatalog.writeThemeAssetsOnMounted(context, TEMP_VENTOY_MNT, menuConfig.themePreset)
            val tmpJson = File(context.cacheDir, "pb_vtoy_menu.json").apply { writeText(rootObj.toString(2), Charsets.UTF_8) }
            val savedOk = try {
                Shell.cmd("mkdir -p $TEMP_VENTOY_MNT/ventoy && cp -f ${shellQuote(tmpJson.absolutePath)} $TEMP_VENTOY_MNT/ventoy/ventoy.json 2>&1").exec().isSuccess
            } finally {
                tmpJson.delete()
            }
            if (!savedOk) {
                return@withContext ActionResult(false, "Could not save /ventoy/ventoy.json on Multi-Boot drive.")
            }
            ActionResult(true, "Saved Multi-Boot menu appearance & aliases.")
        } finally {
            unmountVentoyPartition1(loopDev)
        }
    }

    /**
     * Non-destructively updates the Ventoy bootloader (boot.img, core.img, VTOYEFI Partition 2)
     * on an existing Ventoy .img without touching any ISOs on Partition 1.
     */
    suspend fun upgradeVentoyBootloader(context: Context, ventoyImgPath: String): ActionResult = withContext(Dispatchers.IO) {
        val resolvedImg = UsbGadgetEngine.resolveDirectPath(ventoyImgPath)
        mountedGuardError(resolvedImg, "upgrading the bootloader")?.let { return@withContext ActionResult(false, it) }
        val info = probeVentoyImage(resolvedImg)
            ?: return@withContext ActionResult(false, "Not a valid Multi-Boot image.")
        val bundle = resolveBootBundle(context)
            ?: return@withContext ActionResult(false, "Multi-Boot engine files missing. Update in Settings first.")

        val layout = DiskLayoutSpec(
            totalBytes = info.totalBytes,
            totalSectors = info.totalBytes / 512L,
            part1StartLba = info.part1OffsetBytes / 512L,
            part1Sectors = info.part1SizeBytes / 512L,
            part2StartLba = info.part2StartLba,
            part2Sectors = info.part2Sectors
        )
        val err = writeVentoyBootStructures(
            context = context,
            outPath = resolvedImg,
            scheme = info.scheme,
            layout = layout,
            bundle = bundle,
            writePartitionTable = false
        )
        if (err != null) {
            ActionResult(false, "Bootloader upgrade failed: $err")
        } else {
            ActionResult(true, "Updated Multi-Boot bootloader on ${resolvedImg.substringAfterLast('/')} to v${bundle.version} (ISOs preserved).")
        }
    }

    /**
     * Sparse Space Reclaim: zeros deleted/free space inside Partition 1 and punches sparse
     * holes (`fallocate -d` or sparse `cp --sparse=always`) so Android immediately regains
     * gigabytes freed after deleting ISOs from a Multi-Boot drive.
     */
    internal fun isAllZeroBlock(buf: ByteArray, len: Int): Boolean {
        var i = 0
        while (i < len) {
            if (buf[i] != 0.toByte()) return false
            i++
        }
        return true
    }

    /**
     * Android-universal sparse hole-puncher (works on 100% of Android Toybox ROMs without GNU `fallocate -d` or `cp --sparse=always`).
     * Streams the image sequentially via root `cat`, writes only non-zero 256 KiB blocks via `RandomAccessFile.seek()`
     * inside `context.cacheDir` (direct ext4/f2fs `/data` partition — never FUSE), sets exact virtual length,
     * verifies byte count, and atomically swaps into place.
     */
    private fun reclaimViaKotlinSparseCopy(
        context: Context,
        resolvedImg: String,
        expectedBytes: Long,
        onProgress: (WindowsBuildProgress) -> Unit
    ): Boolean {
        val localOut = File(context.applicationContext.cacheDir, "pb_sparse_${System.currentTimeMillis()}.img")
        val qImg = shellQuote(resolvedImg)
        val qLocal = shellQuote(localOut.absolutePath)
        var proc: Process? = null
        return try {
            if (localOut.exists()) localOut.delete()
            proc = runCatching {
                ProcessBuilder("su", "-mm", "-c", "cat $qImg").start()
            }.getOrElse {
                ProcessBuilder("su", "-c", "cat $qImg").start()
            }
            val stderrBuf = StringBuilder()
            val errDrainer = Thread {
                runCatching {
                    proc?.errorStream?.bufferedReader(Charsets.UTF_8)?.useLines { seq ->
                        seq.forEach { if (stderrBuf.length < 1024) stderrBuf.appendLine(it) }
                    }
                }
            }.apply { isDaemon = true; start() }
            val buf = ByteArray(262_144)
            var offset = 0L
            var lastReportMs = 0L
            RandomAccessFile(localOut, "rw").use { raf ->
                proc.inputStream.buffered(262_144).use { input ->
                    while (true) {
                        if (BuildThermalHelper.isBuildCancelled()) {
                            runCatching { proc?.destroy() }
                            return false
                        }
                        var filled = 0
                        while (filled < buf.size) {
                            val r = input.read(buf, filled, buf.size - filled)
                            if (r <= 0) break
                            filled += r
                        }
                        if (filled <= 0) break
                        if (!isAllZeroBlock(buf, filled)) {
                            raf.seek(offset)
                            raf.write(buf, 0, filled)
                        }
                        offset += filled.toLong()
                        val now = System.currentTimeMillis()
                        if (expectedBytes > 0L && (now - lastReportMs) >= 350L) {
                            lastReportMs = now
                            val frac = (offset.toFloat() / expectedBytes.toFloat()).coerceIn(0f, 1f)
                            onProgress(
                                WindowsBuildProgress(
                                    "Punching sparse holes...",
                                    "${UsbGadgetEngine.formatBytes(offset)} / ${UsbGadgetEngine.formatBytes(expectedBytes)}",
                                    0.60f + frac * 0.35f,
                                    false
                                )
                            )
                        }
                    }
                }
                raf.setLength(expectedBytes)
                raf.fd.sync()
            }
            val exitCode = proc.waitFor()
            runCatching { errDrainer.join(500L) }
            if (BuildThermalHelper.isBuildCancelled()) return false
            if (exitCode != 0 || offset != expectedBytes || localOut.length() != expectedBytes) {
                if (stderrBuf.isNotBlank()) AppLog.w("ventoy-sparse", "cat stderr: ${stderrBuf.toString().trim().take(160)}")
                return false
            }
            // Prefer atomic rename on same FS; fall back to copy-verify-swap if cacheDir & target span filesystems
            val swapRes = Shell.cmd(
                "mv -f $qLocal $qImg 2>/dev/null || (cp --sparse=always -f $qLocal $qImg.pb_sp_tmp 2>/dev/null && sync && mv -f $qImg.pb_sp_tmp $qImg 2>/dev/null) || (cp -f $qLocal $qImg.pb_sp_tmp 2>/dev/null && sync && mv -f $qImg.pb_sp_tmp $qImg 2>/dev/null)"
            ).exec()
            if (!swapRes.isSuccess) {
                Shell.cmd("rm -f $qImg.pb_sp_tmp 2>/dev/null || true").exec()
                return false
            }
            val finalSz = Shell.cmd("stat -c '%s' $qImg 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
            finalSz == expectedBytes
        } catch (_: Exception) {
            false
        } finally {
            runCatching { proc?.destroy() }
            if (localOut.exists()) runCatching { localOut.delete() }
        }
    }

    suspend fun reclaimSparseSpace(
        context: Context,
        ventoyImgPath: String,
        onProgress: (WindowsBuildProgress) -> Unit
    ): ActionResult = withContext(Dispatchers.IO) {
        val resolvedImg = UsbGadgetEngine.resolveDirectPath(ventoyImgPath)
        mountedGuardError(resolvedImg, "reclaiming sparse space")?.let { return@withContext ActionResult(false, it) }
        val info = probeVentoyImage(resolvedImg)
            ?: return@withContext ActionResult(false, "Not a valid Multi-Boot image.")
        val qImg = shellQuote(resolvedImg)
        val beforeBlocks = Shell.cmd("stat -c '%b' $qImg 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
        val beforeDisk = beforeBlocks * 512L

        var loopDev = attachPartition1Loop(resolvedImg, info.part1OffsetBytes, info.part1SizeBytes)
        if (loopDev.isBlank() || !loopDev.startsWith("/dev/")) {
            return@withContext ActionResult(false, "Could not attach Multi-Boot partition.")
        }

        return@withContext runCatching {
            onProgress(WindowsBuildProgress("Scanning free blocks...", "Mounting Partition 1", 0.12f, true))
            val fsLabel = mountVentoyPartition1(context, loopDev)
                ?: return@withContext ActionResult(false, "Could not mount Multi-Boot partition.")

            val (partTotalB, partFreeB) = queryMountSpaceBytes(TEMP_VENTOY_MNT)
            val partUsedB = if (partTotalB > 0L && partFreeB >= 0L) (partTotalB - partFreeB).coerceAtLeast(0L) else -1L
            // Estimate expected compact disk footprint (used Partition 1 data + 32 MiB VTOYEFI + 48 MiB FS overhead)
            val alreadyCompact = partUsedB >= 0L && beforeDisk <= (partUsedB + 80L * 1024L * 1024L)
            if (alreadyCompact) {
                unmountVentoyPartition1(loopDev)
                loopDev = ""
                onProgress(WindowsBuildProgress("Done!", "Now ${UsbGadgetEngine.formatBytes(beforeDisk)} on disk", 1f, false))
                return@withContext ActionResult(
                    true,
                    "Drive already optimized (${UsbGadgetEngine.formatBytes(beforeDisk)} on disk)."
                )
            }

            onProgress(WindowsBuildProgress("Trimming deleted ISO blocks...", "Preparing sparse hole punch ($fsLabel)", 0.35f, true))
            val trimmed = Shell.cmd("command -v fstrim >/dev/null 2>&1 && fstrim $TEMP_VENTOY_MNT 2>/dev/null").exec().isSuccess
            if (!trimmed) {
                val parentDir = resolvedImg.substringBeforeLast('/')
                val hostFreeB = queryHostFreeSpaceBytes(parentDir)
                val safeZeroBudget = if (partFreeB > 0L && hostFreeB > 0L && hostFreeB >= partFreeB + (256L * 1024L * 1024L)) {
                    partFreeB
                } else 0L
                if (safeZeroBudget > 0L) {
                    Shell.cmd(
                        "dd if=/dev/zero of=$TEMP_VENTOY_MNT/.pb_zero_reclaim bs=4M 2>/dev/null || true; sync; rm -f $TEMP_VENTOY_MNT/.pb_zero_reclaim; sync"
                    ).exec()
                }
            }
            unmountVentoyPartition1(loopDev)
            loopDev = ""

            onProgress(WindowsBuildProgress("Reclaiming Android storage...", "Punching sparse holes in .img", 0.58f, true))
            val digOk = Shell.cmd("command -v fallocate >/dev/null 2>&1 && fallocate -d $qImg 2>/dev/null").exec().isSuccess
            if (!digOk) {
                val parentDir = resolvedImg.substringBeforeLast('/')
                val currentDisk = (Shell.cmd("stat -c '%b' $qImg 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: beforeBlocks) * 512L
                val expectedSparseOut = if (partUsedB >= 0L) (partUsedB + 128L * 1024L * 1024L) else (beforeDisk + 128L * 1024L * 1024L)
                val hostFreeB = queryHostFreeSpaceBytes(parentDir)
                val minNeed = minOf(currentDisk, expectedSparseOut).coerceAtLeast(128L * 1024L * 1024L)
                if (hostFreeB in 0L until minNeed) {
                    return@withContext ActionResult(
                        false,
                        "Not enough free phone storage for safe sparse reclaim (${UsbGadgetEngine.formatBytes(hostFreeB)} free, need ${UsbGadgetEngine.formatBytes(minNeed)})."
                    )
                }
                // Try GNU cp --sparse=always first; fall back to universal pure-Kotlin RandomAccessFile sparse copy
                val tmpWork = UsbGadgetEngine.createSafeTempWorkDir(context, parentDir, "reclaim_${System.currentTimeMillis() % 10000}")
                val qTmpImg = shellQuote("$tmpWork/sparse.img")
                val cpRes = Shell.cmd("cp --sparse=always $qImg $qTmpImg 2>/dev/null").exec()
                val tmpSize = if (cpRes.isSuccess) {
                    Shell.cmd("stat -c '%s' $qTmpImg 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
                } else 0L
                val gnuSwapped = cpRes.isSuccess && tmpSize == info.totalBytes &&
                    Shell.cmd("mv -f $qTmpImg $qImg 2>/dev/null").exec().isSuccess
                UsbGadgetEngine.cleanupTempWorkDir(tmpWork)
                if (!gnuSwapped) {
                    val ktOk = reclaimViaKotlinSparseCopy(context, resolvedImg, info.totalBytes, onProgress)
                    if (!ktOk) {
                        return@withContext ActionResult(false, "Sparse reclaim aborted safely (could not write verified sparse copy).")
                    }
                }
            }

            UsbGadgetEngine.fixUserStoragePermissions(context, resolvedImg, isDir = false)
            Shell.cmd("stat -c '%s' $qImg 2>/dev/null || echo 0").exec().out.firstOrNull()?.trim()?.toLongOrNull()?.takeIf { it > 0L }?.let {
                UsbGadgetEngine.syncMediaStoreFileSize(context, resolvedImg, it)
            }
            IsoInspector.invalidate(resolvedImg)
            val afterBlocks = Shell.cmd("stat -c '%b' $qImg 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: beforeBlocks
            val afterDisk = afterBlocks * 512L
            val saved = (beforeDisk - afterDisk).coerceAtLeast(0L)
            onProgress(WindowsBuildProgress("Done!", "Now ${UsbGadgetEngine.formatBytes(afterDisk)} on disk", 1f, false))
            ActionResult(
                success = true,
                userMessage = if (saved > 1024L * 1024L) {
                    "Reclaimed ${UsbGadgetEngine.formatBytes(saved)} (now ${UsbGadgetEngine.formatBytes(afterDisk)} on disk)."
                } else {
                    "Drive already optimized (${UsbGadgetEngine.formatBytes(afterDisk)} on disk)."
                }
            )
        }.getOrElse { e ->
            if (loopDev.isNotEmpty()) unmountVentoyPartition1(loopDev)
            ActionResult(false, "Reclaim failed: ${e.message ?: "Unexpected error"}")
        }
    }

    /**
     * Non-Destructive Multi-Boot Resize: expands an existing Multi-Boot .img to a larger capacity
     * (e.g., 8 GB -> 16/32/64/128 GB) while preserving every ISO and ventoy.json configuration.
     * Uses in-place `libntfsresize.so` for NTFS drives when available, and falls back to a verified
     * copy-and-swap rebuild inside `<parent>/.pocketboot_tmp/` for exFAT drives.
     */
    suspend fun resizeVentoyImage(
        context: Context,
        ventoyImgPath: String,
        newSizeGb: Int,
        onProgress: (WindowsBuildProgress) -> Unit
    ): ActionResult = withContext(Dispatchers.IO) {
        BuildThermalHelper.resetCancelFlag()
        val resolvedImg = UsbGadgetEngine.resolveDirectPath(ventoyImgPath)
        mountedGuardError(resolvedImg, "resizing this drive")?.let { return@withContext ActionResult(false, it) }
        val info = probeVentoyImage(resolvedImg)
            ?: return@withContext ActionResult(false, "Not a valid Multi-Boot image.")
        val bundle = resolveBootBundle(context)
            ?: return@withContext ActionResult(false, "Multi-Boot engine files missing.")

        val newSizeMb = newSizeGb.coerceIn(2, 128) * 1024
        val newLayout = DiskPartitioner.calculateVentoyLayoutMb(newSizeMb, info.scheme)
        if (newLayout.totalBytes <= info.totalBytes) {
            return@withContext ActionResult(false, "Select a size larger than the current drive capacity.")
        }

        val qImg = shellQuote(resolvedImg)
        val p1Magic = Shell.cmd(
            "dd if=$qImg bs=512 skip=${info.part1OffsetBytes / 512L} count=1 2>/dev/null | tr -cd 'A-Za-z0-9 '"
        ).exec().out.joinToString("").uppercase()
        val isNtfs = p1Magic.contains("NTFS")
        val ntfsResizeBin = WindowsImageBuilder.findBundledBinary(context, "libntfsresize.so", listOf("ntfsresize"))

        // Path A: Safe NTFS expansion via bundled static libntfsresize.so with pre-flight dry-run,
        // MBR/GPT/VTOYEFI backup & automatic rollback on failure, and cancel support.
        if (isNtfs && ntfsResizeBin != null) {
            var loopDev = ""
            val parentDirA = resolvedImg.substringBeforeLast('/')
            val freeHostA = queryHostFreeSpaceBytes(parentDirA)
            val neededBackupBytes = (40L * 1024L * 1024L)
            if (freeHostA in 1L until neededBackupBytes) {
                return@withContext ActionResult(
                    false,
                    "Not enough free phone storage for safe NTFS resize backup (${UsbGadgetEngine.formatBytes(freeHostA)} free; need ~40 MB)."
                )
            }
            val backupDir = UsbGadgetEngine.createSafeTempWorkDir(context, parentDirA, "ntfs_rsz_bak_${System.currentTimeMillis() % 10000}")
            val hdrBak = "$backupDir/hdr.bin"
            val efiBak = "$backupDir/vtoyefi.bin"
            val bkpGptBak = "$backupDir/gpt_bak.bin"
            val qHdrBak = shellQuote(hdrBak)
            val qEfiBak = shellQuote(efiBak)
            val qBkpGptBak = shellQuote(bkpGptBak)
            val oldTotalBytes = info.totalBytes
            val oldPart2Sectors = info.part2Sectors
            val oldPart2Skip = info.part2StartLba
            val oldGptSkip = (oldTotalBytes / 512L) - 33L
            var tableModified = false
            var fileExpanded = false

            fun restoreNtfsHeaderAndSize() {
                runCatching {
                    val restoreScript = buildString {
                        appendLine("set +e")
                        if (fileExpanded) appendLine("truncate -s $oldTotalBytes $qImg 2>/dev/null || true")
                        if (tableModified) {
                            appendLine("[ -s $qHdrBak ] && dd if=$qHdrBak of=$qImg bs=512 count=34 conv=notrunc 2>/dev/null || true")
                            if (oldPart2Sectors > 0L) {
                                appendLine("[ -s $qEfiBak ] && dd if=$qEfiBak of=$qImg bs=512 seek=$oldPart2Skip count=$oldPart2Sectors conv=notrunc 2>/dev/null || true")
                            }
                            if (info.scheme == PartitionScheme.GPT && oldGptSkip > 0L) {
                                appendLine("[ -s $qBkpGptBak ] && dd if=$qBkpGptBak of=$qImg bs=512 seek=$oldGptSkip count=33 conv=notrunc 2>/dev/null || true")
                            }
                        }
                        appendLine("sync 2>/dev/null || true")
                    }
                    ShellUtils.runRootWithTimeout(restoreScript, timeoutSec = 30L)
                }
            }

            return@withContext try {
                onProgress(WindowsBuildProgress("Checking NTFS filesystem...", "Running pre-flight backup & validation", 0.12f, true))
                // 1) Backup primary MBR/GPT header (34 sectors), old VTOYEFI, and old backup GPT before touching anything
                val bakScript = buildString {
                    appendLine("set -e")
                    appendLine("dd if=$qImg of=$qHdrBak bs=512 count=34 2>/dev/null")
                    if (oldPart2Sectors > 0L) {
                        appendLine("dd if=$qImg of=$qEfiBak bs=512 skip=$oldPart2Skip count=$oldPart2Sectors 2>/dev/null")
                    }
                    if (info.scheme == PartitionScheme.GPT && oldGptSkip > 0L) {
                        appendLine("dd if=$qImg of=$qBkpGptBak bs=512 skip=$oldGptSkip count=33 2>/dev/null")
                    }
                }
                val (bakOk, bakOut) = ShellUtils.runRootWithTimeout(bakScript, timeoutSec = 30L)
                if (!bakOk) {
                    return@withContext ActionResult(false, "Could not back up partition table before NTFS resize: ${bakOut.takeLast(2).joinToString(" ").take(140)}")
                }
                if (!isActive || BuildThermalHelper.isBuildCancelled()) {
                    return@withContext ActionResult(false, "Resize cancelled (original drive untouched).")
                }

                // 2) Dry-run ntfsresize -n on current partition BEFORE modifying file size or partition table
                val preLoop = attachPartition1Loop(resolvedImg, info.part1OffsetBytes, info.part1SizeBytes)
                if (preLoop.isBlank()) {
                    return@withContext ActionResult(false, "Could not attach partition for NTFS pre-flight check.")
                }
                val preCheckRes = BuildThermalHelper.runIsolatedRootScript(
                    context,
                    "ntfs_rsz_dryrun",
                    "${shellQuote(ntfsResizeBin)} -n -f -s ${newLayout.part1SizeBytes} ${shellQuote(preLoop)} 2>&1 || ${shellQuote(ntfsResizeBin)} -i -f ${shellQuote(preLoop)} 2>&1",
                    trackPid = true
                )
                unmountVentoyPartition1(preLoop)
                if (!isActive || BuildThermalHelper.isBuildCancelled()) {
                    return@withContext ActionResult(false, "Resize cancelled (original drive untouched).")
                }
                if (!preCheckRes.isSuccess) {
                    val err = (preCheckRes.out + preCheckRes.err).takeLast(3).joinToString(" ").take(160)
                    return@withContext ActionResult(false, "NTFS pre-flight check failed (original drive untouched): $err")
                }

                onProgress(WindowsBuildProgress("Expanding sparse image to $newSizeGb GB...", "Extending disk boundaries", 0.30f, false))
                val truncOk = Shell.cmd("truncate -s ${newLayout.totalBytes} $qImg 2>&1").exec().isSuccess
                val expandedSz = if (truncOk) Shell.cmd("stat -c '%s' $qImg 2>/dev/null").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L else 0L
                if (!truncOk || expandedSz != newLayout.totalBytes) {
                    return@withContext ActionResult(false, "Failed to expand image file to ${UsbGadgetEngine.formatBytes(newLayout.totalBytes)}.")
                }
                fileExpanded = true

                onProgress(WindowsBuildProgress("Updating partition table & EFI...", "Relocating 32 MB VTOYEFI to new end", 0.50f, false))
                tableModified = true
                val tblErr = writeVentoyBootStructures(
                    context = context,
                    outPath = resolvedImg,
                    scheme = info.scheme,
                    layout = newLayout,
                    bundle = bundle,
                    writePartitionTable = true
                )
                if (tblErr != null) {
                    restoreNtfsHeaderAndSize()
                    return@withContext ActionResult(false, "Partition table update failed (original table restored): $tblErr")
                }
                if (!isActive || BuildThermalHelper.isBuildCancelled()) {
                    restoreNtfsHeaderAndSize()
                    return@withContext ActionResult(false, "Resize cancelled (original drive restored).")
                }

                onProgress(WindowsBuildProgress("Expanding NTFS filesystem...", "Running ntfsresize (all ISOs kept)", 0.72f, true))
                loopDev = attachPartition1Loop(resolvedImg, newLayout.part1OffsetBytes, newLayout.part1SizeBytes)
                if (loopDev.isBlank()) {
                    restoreNtfsHeaderAndSize()
                    return@withContext ActionResult(false, "Could not attach expanded partition (original drive restored).")
                }
                val qLoop = shellQuote(loopDev)
                val qNr = shellQuote(ntfsResizeBin)
                val nrRes = BuildThermalHelper.runIsolatedRootScript(
                    context,
                    "ntfs_rsz_exec",
                    "printf 'y\\n' | $qNr -f -b $qLoop 2>&1 || printf 'y\\n' | $qNr -f $qLoop 2>&1",
                    trackPid = true
                )
                unmountVentoyPartition1(loopDev)
                loopDev = ""
                if (!isActive || BuildThermalHelper.isBuildCancelled() || !nrRes.isSuccess) {
                    restoreNtfsHeaderAndSize()
                    if (!isActive || BuildThermalHelper.isBuildCancelled()) {
                        return@withContext ActionResult(false, "Resize cancelled (original drive restored).")
                    }
                    return@withContext ActionResult(false, "ntfsresize failed (original drive restored): ${(nrRes.out + nrRes.err).takeLast(3).joinToString(" ").take(160)}")
                }
                UsbGadgetEngine.fixUserStoragePermissions(context, resolvedImg, isDir = false)
                Shell.cmd("stat -c '%s' $qImg 2>/dev/null || echo 0").exec().out.firstOrNull()?.trim()?.toLongOrNull()?.takeIf { it > 0L }?.let { UsbGadgetEngine.syncMediaStoreFileSize(context, resolvedImg, it) }
                IsoInspector.invalidate(resolvedImg)
                onProgress(WindowsBuildProgress("Done!", "Expanded to $newSizeGb GB", 1f, false))
                ActionResult(true, "Expanded ${resolvedImg.substringAfterLast('/')} to $newSizeGb GB (all ISOs preserved).")
            } catch (e: CancellationException) {
                if (loopDev.isNotEmpty()) { unmountVentoyPartition1(loopDev); loopDev = "" }
                restoreNtfsHeaderAndSize()
                throw e
            } catch (e: Exception) {
                if (loopDev.isNotEmpty()) { unmountVentoyPartition1(loopDev); loopDev = "" }
                restoreNtfsHeaderAndSize()
                ActionResult(false, "Resize failed (original drive restored): ${e.message ?: "Unexpected error"}")
            } finally {
                if (loopDev.isNotEmpty()) unmountVentoyPartition1(loopDev)
                UsbGadgetEngine.cleanupTempWorkDir(backupDir)
            }
        }

        // Path B: Universal safe copy-and-swap (works for exFAT and NTFS without ntfsresize)
        val parentDir = resolvedImg.substringBeforeLast('/')
        val existingAllocBytes = Shell.cmd("stat -c '%b' $qImg 2>/dev/null")
            .exec().out.firstOrNull()?.trim()?.toLongOrNull()?.times(512L)?.coerceAtLeast(0L) ?: 0L
        val hostFreeForResize = queryHostFreeSpaceBytes(parentDir)
        val resizeTempNeeded = existingAllocBytes + (128L * 1024L * 1024L)
        if (hostFreeForResize in 0L until resizeTempNeeded) {
            return@withContext ActionResult(
                false,
                "Not enough free phone storage for safe exFAT resize (${UsbGadgetEngine.formatBytes(hostFreeForResize)} free). Need at least ${UsbGadgetEngine.formatBytes(resizeTempNeeded)} free to hold the temporary expanded copy."
            )
        }
        val workDir = UsbGadgetEngine.createSafeTempWorkDir(context, parentDir, "resize_${System.currentTimeMillis() % 10000}")
        val newImgName = "expanded.img"
        val newImgPath = "$workDir/$newImgName"
        val oldMnt = "$workDir/old_mnt"
        val newMnt = "$workDir/new_mnt"
        var oldLoop = ""
        var newLoop = ""
        return@withContext try {
            val fsChoice = if (isNtfs) VentoyFilesystem.NTFS else VentoyFilesystem.EXFAT
            onProgress(WindowsBuildProgress("Creating $newSizeGb GB container...", "Safe non-destructive rebuild", 0.15f, false))
            val existingLabel = run {
                val tmpLoop = attachPartition1Loop(resolvedImg, info.part1OffsetBytes, info.part1SizeBytes)
                if (tmpLoop.startsWith("/dev/")) {
                    val blkOut = Shell.cmd("blkid ${shellQuote(tmpLoop)} 2>/dev/null").exec().out.joinToString(" ")
                    BuildThermalHelper.unmountAndDetachClean(emptyList(), listOf(tmpLoop), removeDirs = false)
                    Regex("""\bLABEL=(?:"([^"]+)"|([^\s]+))""").find(blkOut)
                        ?.let { m -> m.groupValues[1].ifEmpty { m.groupValues[2] } }
                        ?.trim()
                        .orEmpty()
                } else ""
            }
            val buildRes = buildVentoyImage(
                context = context,
                config = VentoyBuildConfig(
                    outputDir = workDir,
                    outputName = newImgName,
                    sizeMb = newSizeMb,
                    scheme = info.scheme,
                    filesystem = fsChoice,
                    win11BypassCheck = false,
                    win11BypassNro = false,
                    experience = WindowsExperienceConfig.stock(),
                    winUtil = WinUtilTweaksConfig(),
                    autoMountAfterBuild = false,
                    volumeLabel = existingLabel
                ),
                onProgress = { p -> onProgress(p.copy(progress = 0.15f + p.progress * 0.30f)) }
            )
            if (!buildRes.success) {
                return@withContext ActionResult(false, "Could not create expanded drive: ${buildRes.userMessage}")
            }

            onProgress(WindowsBuildProgress("Copying existing ISOs...", "Preserving all ISOs & boot config", 0.55f, true))
            oldLoop = attachPartition1Loop(resolvedImg, info.part1OffsetBytes, info.part1SizeBytes)
            newLoop = attachPartition1Loop(newImgPath, newLayout.part1OffsetBytes, newLayout.part1SizeBytes)
            if (oldLoop.isBlank() || newLoop.isBlank()) {
                return@withContext ActionResult(false, "Could not attach partitions for migration.")
            }

            val procFs = Shell.cmd("cat /proc/filesystems 2>/dev/null").exec().out.joinToString(" ").lowercase()
            val ntfs3g = WindowsImageBuilder.findBundledBinary(context, "libntfs_3g.so", listOf("ntfs-3g"))
            fun mntExpr(loop: String, dst: String): String {
                val ql = shellQuote(loop)
                val qd = shellQuote(dst)
                return buildList {
                    if (procFs.contains("ntfs3")) add("mount -t ntfs3 -o rw $ql $qd 2>/dev/null")
                    if (procFs.contains("exfat")) add("mount -t exfat -o rw $ql $qd 2>/dev/null")
                    if (procFs.contains("sdfat")) add("mount -t sdfat -o rw $ql $qd 2>/dev/null")
                    if (ntfs3g != null) add("${shellQuote(ntfs3g)} -o rw,big_writes,noatime $ql $qd 2>/dev/null")
                    add("mount -o rw $ql $qd 2>/dev/null")
                }.joinToString(" || ")
            }
            val mntBoth = Shell.cmd(
                "mkdir -p ${shellQuote(oldMnt)} ${shellQuote(newMnt)} && (${mntExpr(oldLoop, oldMnt)}) && (${mntExpr(newLoop, newMnt)})"
            ).exec()
            if (!mntBoth.isSuccess) return@withContext ActionResult(false, "Could not mount partitions for ISO copy.")

            val qOldMnt = shellQuote(oldMnt)
            val qNewMnt = shellQuote(newMnt)
            val qVerifyList = shellQuote("$workDir/verify_files.list")
            val migrateScript = """
                set -e
                OLD_MNT=$qOldMnt
                NEW_MNT=$qNewMnt
                VERIFY_LIST=$qVerifyList
                rm -rf "${'$'}NEW_MNT/ventoy"
                cp -rf "${'$'}OLD_MNT/." "${'$'}NEW_MNT/" 2>&1
                sync 2>/dev/null || true
                cd "${'$'}OLD_MNT"
                # Verify byte sizes of EVERY regular file (including ./ventoy/** persistence .dat, drivers, ventoy.json)
                find . -type f 2>/dev/null > "${'$'}VERIFY_LIST"
                VERIFY_COUNT=0
                while IFS= read -r rel; do
                    [ -z "${'$'}rel" ] && continue
                    src_sz=${'$'}(stat -c '%s' "${'$'}rel" 2>/dev/null || echo -1)
                    dst_sz=${'$'}(stat -c '%s' "${'$'}NEW_MNT/${'$'}rel" 2>/dev/null || echo -2)
                    if [ "${'$'}src_sz" != "${'$'}dst_sz" ] || [ "${'$'}src_sz" -lt 0 ]; then
                        echo "VERIFY_MISMATCH:${'$'}rel:${'$'}dst_sz/${'$'}src_sz"
                        rm -f "${'$'}VERIFY_LIST" 2>/dev/null || true
                        exit 1
                    fi
                    VERIFY_COUNT=${'$'}((VERIFY_COUNT + 1))
                done < "${'$'}VERIFY_LIST"
                rm -f "${'$'}VERIFY_LIST" 2>/dev/null || true
                echo "VERIFIED_FILES=${'$'}VERIFY_COUNT"
            """.trimIndent()
            val cpRes = BuildThermalHelper.runIsolatedRootScript(
                context,
                "multiboot_resize_cp",
                migrateScript,
                trackPid = true
            )
            BuildThermalHelper.unmountAndDetachClean(
                mountPoints = listOf(oldMnt, newMnt),
                loopDevices = listOf(oldLoop, newLoop).filter { it.isNotBlank() },
                removeDirs = false
            )
            oldLoop = ""
            newLoop = ""
            if (!isActive || BuildThermalHelper.isBuildCancelled()) {
                return@withContext ActionResult(false, "Resize cancelled (original drive untouched).")
            }
            if (!cpRes.isSuccess) {
                val errHint = (cpRes.out + cpRes.err).takeLast(2).joinToString(" ").take(140).trim()
                return@withContext ActionResult(false, "ISO migration failed during resize (original drive untouched).${if (errHint.isNotBlank()) " $errHint" else ""}")
            }

            onProgress(WindowsBuildProgress("Replacing with $newSizeGb GB drive...", "Finalizing atomic swap", 0.94f, false))
            val expectedNewBytes = Shell.cmd("stat -c '%s' ${shellQuote(newImgPath)} 2>/dev/null || echo 0").exec().out
                .firstOrNull()?.trim()?.toLongOrNull() ?: 0L
            val bakImgPath = "$resolvedImg.pb_bak_${System.nanoTime()}"
            val qBakImg = shellQuote(bakImgPath)
            val swapRes = Shell.cmd(
                """
                (
                    set -e
                    rm -f $qBakImg
                    mv -f $qImg $qBakImg
                    if ! mv -f ${shellQuote(newImgPath)} $qImg; then
                        [ -e $qBakImg ] && [ ! -e $qImg ] && mv -f $qBakImg $qImg 2>/dev/null || true
                        exit 1
                    fi
                    POST_SZ=${'$'}(stat -c '%s' $qImg 2>/dev/null || echo 0)
                    if [ "${'$'}POST_SZ" != "$expectedNewBytes" ] || [ "${'$'}POST_SZ" -le 0 ]; then
                        rm -f $qImg 2>/dev/null || true
                        [ -e $qBakImg ] && mv -f $qBakImg $qImg 2>/dev/null || true
                        exit 1
                    fi
                    rm -f $qBakImg 2>/dev/null || true
                )
                """.trimIndent()
            ).exec()
            if (!swapRes.isSuccess) return@withContext ActionResult(false, "Failed to finalize resized drive (original drive preserved).")

            UsbGadgetEngine.fixUserStoragePermissions(context, resolvedImg, isDir = false); Shell.cmd("stat -c '%s' $qImg 2>/dev/null || echo 0").exec().out.firstOrNull()?.trim()?.toLongOrNull()?.takeIf { it > 0L }?.let { UsbGadgetEngine.syncMediaStoreFileSize(context, resolvedImg, it) }
            IsoInspector.invalidate(resolvedImg)
            onProgress(WindowsBuildProgress("Done!", "Expanded to $newSizeGb GB", 1f, false))
            ActionResult(true, "Expanded ${resolvedImg.substringAfterLast('/')} to $newSizeGb GB (all ISOs preserved).")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ActionResult(false, "Resize failed: ${e.message ?: "Unexpected error"}")
        } finally {
            val remMounts = buildList {
                if (oldLoop.isNotEmpty()) add(oldMnt)
                if (newLoop.isNotEmpty()) add(newMnt)
            }
            val remLoops = listOf(oldLoop, newLoop).filter { it.isNotEmpty() }
            if (remMounts.isNotEmpty() || remLoops.isNotEmpty()) {
                BuildThermalHelper.unmountAndDetachClean(remMounts, remLoops, removeDirs = false)
            }
            UsbGadgetEngine.cleanupTempWorkDir(workDir)
        }
    }
}

