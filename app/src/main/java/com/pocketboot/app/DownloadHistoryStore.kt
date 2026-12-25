package com.pocketboot.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URL

data class DownloadHistoryEntry(
    val id: String,
    val timestampMs: Long,
    val title: String,
    val fileName: String,
    val savedPath: String,
    val url: String,
    val host: String,
    val sizeBytes: Long,
    val computedSha256: String = "",
    val expectedSha256: String = "",
    val checksumStatusName: String = ChecksumVerifyStatus.NONE.name,
    val refreshSourceKey: String = "",
    val isMultiBootInjected: Boolean = false
) {
    val checksumStatus: ChecksumVerifyStatus
        get() = runCatching { ChecksumVerifyStatus.valueOf(checksumStatusName) }
            .getOrDefault(ChecksumVerifyStatus.NONE)
}

object DownloadHistoryStore {
    const val MAX_HISTORY_ENTRIES = 100
    private const val HISTORY_FILE_NAME = "download_history.json"
    private val ioLock = Any()

    internal fun encodeHistoryJson(entries: List<DownloadHistoryEntry>): String {
        val arr = JSONArray()
        entries.take(MAX_HISTORY_ENTRIES).forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("timestampMs", e.timestampMs)
                put("title", e.title)
                put("fileName", e.fileName)
                put("savedPath", e.savedPath)
                put("url", e.url)
                put("host", e.host)
                put("sizeBytes", e.sizeBytes)
                put("computedSha256", e.computedSha256)
                put("expectedSha256", e.expectedSha256)
                put("checksumStatusName", e.checksumStatusName)
                put("refreshSourceKey", e.refreshSourceKey)
                put("isMultiBootInjected", e.isMultiBootInjected)
            })
        }
        return JSONObject().put("version", 1).put("entries", arr).toString()
    }

    internal fun parseHistoryJson(raw: String): List<DownloadHistoryEntry> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("entries") ?: return@runCatching emptyList()
            val out = mutableListOf<DownloadHistoryEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val fileName = o.optString("fileName", "").trim()
                val savedPath = o.optString("savedPath", "").trim()
                val url = o.optString("url", "").trim()
                if (fileName.isEmpty() || savedPath.isEmpty() || !ShellSafety.isCleanAbsolutePath(savedPath)) continue
                if (url.isNotEmpty() && !ShellSafety.isValidHttpUrl(url)) continue
                val ts = o.optLong("timestampMs", 0L).coerceAtLeast(0L)
                val id = o.optString("id", "").ifBlank { "${ts}_${fileName.hashCode()}" }
                out.add(
                    DownloadHistoryEntry(
                        id = id,
                        timestampMs = ts,
                        title = o.optString("title", fileName).ifBlank { fileName },
                        fileName = fileName,
                        savedPath = savedPath,
                        url = url,
                        host = o.optString("host", ""),
                        sizeBytes = o.optLong("sizeBytes", 0L).coerceAtLeast(0L),
                        computedSha256 = o.optString("computedSha256", "").trim().lowercase(),
                        expectedSha256 = o.optString("expectedSha256", "").trim().lowercase(),
                        checksumStatusName = o.optString("checksumStatusName", ChecksumVerifyStatus.NONE.name),
                        refreshSourceKey = o.optString("refreshSourceKey", ""),
                        isMultiBootInjected = o.optBoolean("isMultiBootInjected", false)
                    )
                )
            }
            out.take(MAX_HISTORY_ENTRIES)
        }.getOrDefault(emptyList())
    }

    private fun historyFile(context: Context): File =
        File(FastIsoDownloader.stagingDir(context), HISTORY_FILE_NAME)

    fun load(context: Context): List<DownloadHistoryEntry> = synchronized(ioLock) {
        runCatching {
            val f = historyFile(context.applicationContext)
            if (f.exists() && f.isFile) parseHistoryJson(f.readText(Charsets.UTF_8)) else emptyList()
        }.getOrDefault(emptyList())
    }

    fun record(context: Context, entry: DownloadHistoryEntry) = synchronized(ioLock) {
        val ctx = context.applicationContext
        val existing = load(ctx).filterNot { it.id == entry.id }
        val updated = (listOf(entry) + existing).take(MAX_HISTORY_ENTRIES)
        FastIsoDownloader.writeSidecarAtomically(historyFile(ctx), encodeHistoryJson(updated))
    }

    fun updateVerification(
        context: Context,
        entryId: String,
        computedSha256: String,
        status: ChecksumVerifyStatus
    ): List<DownloadHistoryEntry> = synchronized(ioLock) {
        val ctx = context.applicationContext
        val updated = load(ctx).map { e ->
            if (e.id == entryId) {
                e.copy(
                    computedSha256 = computedSha256.trim().lowercase(),
                    checksumStatusName = status.name
                )
            } else e
        }
        FastIsoDownloader.writeSidecarAtomically(historyFile(ctx), encodeHistoryJson(updated))
        updated
    }

    fun remove(context: Context, entryId: String): List<DownloadHistoryEntry> = synchronized(ioLock) {
        val ctx = context.applicationContext
        val updated = load(ctx).filterNot { it.id == entryId }
        FastIsoDownloader.writeSidecarAtomically(historyFile(ctx), encodeHistoryJson(updated))
        updated
    }

    fun clear(context: Context) = synchronized(ioLock) {
        runCatching {
            val f = historyFile(context.applicationContext)
            if (f.exists()) f.delete()
        }
    }
}

object ShareIntentParser {
    private val HTTP_URL_REGEX = Regex("""https?://[^\s<>"'`]+""", RegexOption.IGNORE_CASE)

    fun extractSharedHttpUrl(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        val match = HTTP_URL_REGEX.find(rawText) ?: return null
        val cleaned = match.value.trimEnd('.', ',', ';', ')', ']', '>', '!', '?')
        return cleaned.takeIf { ShellSafety.isValidHttpUrl(it) }
    }

    fun deriveFileNameFromUrl(url: String, fallback: String = "shared-image.iso"): String {
        val rawPath = runCatching {
            URL(url).path.substringBefore('?').substringBefore('#').trimEnd('/')
        }.getOrDefault("")
        val segments = rawPath.split('/').filter { it.isNotBlank() }
        val rawLeaf = if (segments.size >= 2 && segments.last().equals("download", ignoreCase = true)) {
            segments[segments.size - 2]
        } else {
            segments.lastOrNull().orEmpty()
        }
        // Protect literal '+' (e.g. C++ / g++) from URLDecoder turning '+' into ' '
        val decoded = runCatching {
            java.net.URLDecoder.decode(rawLeaf.replace("+", "%2B"), "UTF-8")
        }.getOrDefault(rawLeaf)
        val cleaned = decoded
            .replace('\\', '/')
            .substringAfterLast('/')
            .replace("..", "")
            .replace(Regex("[^A-Za-z0-9._+-]"), "_")
            .trim('.')
        return when {
            cleaned.isBlank() -> fallback
            cleaned.contains('.') -> cleaned
            else -> "$cleaned.iso"
        }
    }
}
