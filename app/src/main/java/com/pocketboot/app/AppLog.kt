package com.pocketboot.app

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Centralized, thread-safe, persistent whole-app logger.
 * Every UI error, copy/export/mount failure, and root operation logs here so nothing
 * silently disappears between screens or across app restarts.
 * Persists to `filesDir/pocketboot.log` (rotated to `.1` at 512 KB).
 */
object AppLog {

    private const val MAX_MEMORY_ENTRIES = 800
    private const val MAX_LOG_FILE_BYTES = 512L * 1024L
    private const val LOG_FILE_NAME = "pocketboot.log"

    private val lock = Any()
    private val writerPool = Executors.newSingleThreadExecutor()
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Volatile private var logFile: File? = null
    @Volatile private var initialized = false

    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    fun nowTs(): String = synchronized(timeFmt) { timeFmt.format(Date()) }

    fun init(context: Context) {
        if (initialized) return
        val file = synchronized(lock) {
            if (initialized) return
            initialized = true
            File(context.applicationContext.filesDir, LOG_FILE_NAME).also { logFile = it }
        }
        writerPool.execute {
            val loaded = readPersistedTail(file)
            if (loaded.isNotEmpty()) {
                synchronized(lock) {
                    // Preserve any entries already appended before the async tail load finished
                    _entries.value = (loaded + _entries.value).takeLast(MAX_MEMORY_ENTRIES)
                }
            }
        }
        i("app", "PocketBoot started — log ready (${file.name})")
    }

    fun i(tag: String, message: String) = append(LogEntry(nowTs(), tag, message, isError = false))
    fun w(tag: String, message: String) = append(LogEntry(nowTs(), tag, "[WARN] $message", isError = false))
    fun e(tag: String, message: String) = append(LogEntry(nowTs(), tag, message, isError = true))

    fun append(entry: LogEntry) {
        val clean = if (entry.timestamp.isBlank() || entry.timestamp == "now") {
            entry.copy(timestamp = nowTs())
        } else entry
        synchronized(lock) {
            _entries.value = (_entries.value + clean).takeLast(MAX_MEMORY_ENTRIES)
        }
        persistLine(clean)
    }

    fun appendAll(newEntries: List<LogEntry>) {
        if (newEntries.isEmpty()) return
        val normalized = newEntries.map { e ->
            if (e.timestamp.isBlank() || e.timestamp == "now") e.copy(timestamp = nowTs()) else e
        }
        synchronized(lock) {
            _entries.value = (_entries.value + normalized).takeLast(MAX_MEMORY_ENTRIES)
        }
        normalized.forEach { persistLine(it) }
    }

    fun mergeUnique(newEntries: List<LogEntry>) {
        if (newEntries.isEmpty()) return
        val added = mutableListOf<LogEntry>()
        synchronized(lock) {
            val cur = _entries.value
            val unique = newEntries.filter { entry ->
                cur.none { it.timestamp == entry.timestamp && it.message == entry.message }
            }
            if (unique.isNotEmpty()) {
                _entries.value = (cur + unique).takeLast(MAX_MEMORY_ENTRIES)
                added.addAll(unique)
            }
        }
        added.forEach { persistLine(it) }
    }

    fun clear() {
        synchronized(lock) {
            _entries.value = emptyList()
        }
        val f = logFile ?: return
        writerPool.execute {
            runCatching {
                f.delete()
                File(f.parentFile, "$LOG_FILE_NAME.1").delete()
            }
        }
    }

    fun exportText(): String {
        val f = logFile
        val diskText = if (f != null) {
            runCatching {
                writerPool.submit<String> {
                    if (!f.exists()) return@submit ""
                    val backup = File(f.parentFile, "$LOG_FILE_NAME.1")
                    val part1 = if (backup.exists()) backup.readText(Charsets.UTF_8) else ""
                    val part2 = f.readText(Charsets.UTF_8)
                    (part1 + part2).trim()
                }.get(5L, java.util.concurrent.TimeUnit.SECONDS)
            }.getOrDefault("")
        } else ""
        if (diskText.isNotEmpty()) return diskText
        return _entries.value.joinToString("\n") { formatLine(it) }
    }

    private fun formatLine(e: LogEntry): String {
        val lvl = if (e.isError) "ERR" else "INF"
        val safeMsg = e.message.replace("\r\n", " \\n ").replace('\n', ' ').replace('\r', ' ')
        return "[${e.timestamp}] [$lvl] ${e.tag}: $safeMsg"
    }

    private fun persistLine(entry: LogEntry) {
        val f = logFile ?: return
        val line = formatLine(entry) + "\n"
        writerPool.execute {
            runCatching {
                if (f.exists() && f.length() > MAX_LOG_FILE_BYTES) {
                    val rot = File(f.parentFile, "$LOG_FILE_NAME.1")
                    rot.delete()
                    if (!f.renameTo(rot)) {
                        runCatching { f.copyTo(rot, overwrite = true); f.delete() }
                    }
                }
                f.appendText(line, Charsets.UTF_8)
            }
        }
    }

    private fun readPersistedTail(file: File): List<LogEntry> = runCatching {
        if (!file.exists()) return emptyList()
        val lines = file.readLines(Charsets.UTF_8).takeLast(MAX_MEMORY_ENTRIES)
        lines.mapNotNull { raw ->
            // Format: [HH:mm:ss] [INF|ERR] tag: message
            val m = Regex("^\\[([^\\]]+)]\\s+\\[(INF|ERR)]\\s+([^:]+):\\s*(.*)$").matchEntire(raw)
            if (m != null) {
                LogEntry(
                    timestamp = m.groupValues[1],
                    tag = m.groupValues[3].trim(),
                    message = m.groupValues[4],
                    isError = m.groupValues[2] == "ERR"
                )
            } else if (raw.isNotBlank()) {
                LogEntry(timestamp = "", tag = "app", message = raw, isError = false)
            } else null
        }
    }.getOrDefault(emptyList())
}
