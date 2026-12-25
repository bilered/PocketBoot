package com.pocketboot.app

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicLongArray
import java.util.zip.ZipInputStream

enum class ChecksumVerifyStatus {
    NONE,
    VERIFIED_MATCH,
    COMPUTED_ONLY,
    MISMATCH
}

enum class EnqueueOutcome {
    STARTED,
    QUEUED,
    DUPLICATE_ACTIVE,
    DUPLICATE_QUEUED,
    DUPLICATE_RESUMABLE,
    DEBOUNCED
}

data class DownloadCompletionEvent(
    val title: String,
    val fileName: String,
    val savedPath: String,
    val injectedMultiBootPath: String?,
    val computedSha256: String?,
    val expectedSha256: String?,
    val checksumStatus: ChecksumVerifyStatus,
    val autoMount: Boolean,
    val buildBenchmark: String? = null,
    val bootVerifiedLabel: String? = null
)

data class PendingResumableDownload(
    val metaFilePath: String,
    val partFilePath: String,
    val title: String,
    val fileName: String,
    val url: String,
    val targetDir: String,
    val targetMultiBootPath: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val expectedSha256: String,
    val autoMount: Boolean,
    val refreshSourceKey: String = ""
) {
    val progress: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class DownloadChunkInfo(
    val index: Int,
    val startByte: Long,
    val endByte: Long,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val status: String
) {
    val progress: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class QueuedDownloadRequest(
    val id: String,
    val title: String,
    val url: String,
    val fileName: String,
    val targetDir: String,
    val targetMultiBootPath: String = "",
    val approxBytes: Long = 0L,
    val expectedSha256: String = "",
    val refreshSourceKey: String = "",
    val connections: Int = 8,
    val autoMount: Boolean = false,
    val autoVerifySha256: Boolean = true
)

data class TurboDownloadState(
    val title: String,
    val fileName: String,
    val url: String,
    val targetDir: String,
    val targetMultiBootPath: String = "",
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val peakSpeedBytesPerSec: Long = 0L,
    val avgSpeedBytesPerSec: Long = 0L,
    val elapsedSeconds: Long = 0L,
    val etaSeconds: Long = -1L,
    val activeThreads: Int = 1,
    val supportsRange: Boolean = false,
    val isPaused: Boolean = false,
    val isVerifying: Boolean = false,
    val isInjectingMultiBoot: Boolean = false,
    val statusText: String = "Connecting...",
    val refreshSourceKey: String = "",
    val finalHost: String = "",
    val expectedSha256: String = "",
    val speedHistory: List<Long> = emptyList(),
    val chunks: List<DownloadChunkInfo> = emptyList(),
    val id: String = ""
) {
    val progress: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

class TurboDownloadService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val isPausedAction = intent?.action == ACTION_PAUSE_LOCKS
        val notif = NotificationHelper.buildDownloadNotification(this, FastIsoDownloader.state.value)
        val promoted = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NotificationHelper.DL_NOTIF_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NotificationHelper.DL_NOTIF_ID, notif)
            }
        }.isSuccess
        if (!promoted) {
            releaseLocks()
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (isPausedAction) {
            releaseLocks()
        } else {
            acquireLocks()
        }
        return START_NOT_STICKY
    }

    private fun acquireLocks() {
        runCatching {
            if (wakeLock == null) {
                val pm = getSystemService(PowerManager::class.java)
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PocketBoot::TurboDownload")?.apply {
                    setReferenceCounted(false)
                }
            }
            wakeLock?.acquire(2L * 60L * 60L * 1000L)
        }
        runCatching {
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(WifiManager::class.java)
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm?.createWifiLock(mode, "PocketBoot::TurboWifi")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wifiLock?.isHeld == false) wifiLock?.acquire()
        }
    }

    private fun releaseLocks() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        FastIsoDownloader.pauseAll()
        releaseLocks()
        stopSelf(startId)
    }

    override fun onDestroy() {
        releaseLocks()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_PAUSE_LOCKS = "com.pocketboot.app.ACTION_TURBO_PAUSE_LOCKS"

        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, TurboDownloadService::class.java))
            }
        }

        fun pauseLocks(context: Context) {
            runCatching {
                context.stopService(Intent(context, TurboDownloadService::class.java))
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, TurboDownloadService::class.java))
            }
        }
    }
}

object FastIsoDownloader {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _activeDownloads = MutableStateFlow<List<TurboDownloadState>>(emptyList())
    val activeDownloads: StateFlow<List<TurboDownloadState>> = _activeDownloads.asStateFlow()

    private val _state = MutableStateFlow<TurboDownloadState?>(null)
    val state: StateFlow<TurboDownloadState?> = _state.asStateFlow()

    private val _lastCompletion = MutableStateFlow<DownloadCompletionEvent?>(null)
    val lastCompletion: StateFlow<DownloadCompletionEvent?> = _lastCompletion.asStateFlow()

    private val _queue = MutableStateFlow<List<QueuedDownloadRequest>>(emptyList())
    val queue: StateFlow<List<QueuedDownloadRequest>> = _queue.asStateFlow()

    private class MutableChunkRange(
        val index: Int,
        val start: Long,
        val end: AtomicLong,
        val cursor: AtomicLong,
        @Volatile var status: String = "Active",
        @Volatile var speedBps: Long = 0L
    )

    private class TransferToken {
        val paused = AtomicBoolean(false)
        val cancelled = AtomicBoolean(false)
        val activeConnections = CopyOnWriteArrayList<HttpURLConnection>()
        @Volatile var job: Job? = null

        fun isStopped(): Boolean = paused.get() || cancelled.get()

        fun abortConnectionsAsync() {
            val snapshot = activeConnections.toList()
            activeConnections.clear()
            if (snapshot.isNotEmpty()) {
                Thread {
                    snapshot.forEach { conn -> runCatching { conn.disconnect() } }
                }.apply { isDaemon = true; name = "pb-dl-abort"; start() }
            }
        }
    }

    private class DownloadSession(
        val id: String,
        val originalUrl: String,
        val originalFileName: String,
        val refreshSourceKey: String,
        val title: String,
        @Volatile var activeFileName: String,
        val targetDir: String,
        val targetMultiBootPath: String,
        val connections: Int,
        @Volatile var autoMount: Boolean,
        val autoVerifySha256: Boolean,
        @Volatile var expectedSha256: String,
        val onComplete: (DownloadCompletionEvent) -> Unit,
        val onError: (String) -> Unit,
        val onLog: (LogEntry) -> Unit
    ) {
        val chunkLock = Any()
        val activeChunkRanges = CopyOnWriteArrayList<MutableChunkRange>()
        var chunkStarts: LongArray = LongArray(0)
        var chunkEnds: LongArray = LongArray(0)
        @Volatile var chunkCursors: AtomicLongArray = AtomicLongArray(0)
        @Volatile var stagingFile: File? = null
        @Volatile var sidecarFile: File? = null
        @Volatile var cachedFinalUrl: String = ""
        @Volatile var cachedTotalBytes: Long = 0L
        @Volatile var cachedUserAgent: String = BROWSER_UA
        @Volatile var downloadStartedAtMs: Long = 0L
        val urlRefreshMutex = Mutex()
        @Volatile var lastUrlRefreshMs: Long = 0L
        val autoPausedForWifiFlag = AtomicBoolean(false)
        @Volatile var token: TransferToken = TransferToken()
        @Volatile var snapshot: TurboDownloadState? = null
        val metaLock = Any()
    }

    private val sessionsLock = Any()
    private val activeSessions = LinkedHashMap<String, DownloadSession>()
    private val queueLock = Any()
    private val submitDebounceLock = Any()
    private val recentSubmitTimes = LinkedHashMap<String, Long>()
    private const val SUBMIT_DEBOUNCE_MS = 1500L

    private const val MAX_WORK_STEAL_CHUNKS = 24
    private const val MIN_STEAL_REMAINING_BYTES = 16L * 1024L * 1024L
    private const val BROWSER_UA = "Mozilla/5.0 (Linux; Android 15) PocketBoot/1.0.0"
    private const val WGET_UA = "Wget/1.21.4"
    private const val CURL_UA = "curl/8.5.0"
    private const val QUEUE_FILE_NAME = "download_queue.json"
    private val queueInitialized = AtomicBoolean(false)

    @Volatile private var cachedContext: Context? = null
    @Volatile private var globalOnComplete: ((DownloadCompletionEvent) -> Unit)? = null
    @Volatile private var globalOnError: ((String) -> Unit)? = null
    @Volatile private var globalOnLog: ((LogEntry) -> Unit)? = null
    @Volatile private var policyPauseOnCellular: Boolean = false
    @Volatile private var policyAutoWaitOnDrop: Boolean = true
    @Volatile private var policySpeedLimitBytesPerSec: Long = 0L
    @Volatile private var policyMaxConcurrentDownloads: Int = 1
    @Volatile private var activeNetworkCallback: ConnectivityManager.NetworkCallback? = null
    @Volatile private var lastNotifUpdateMs: Long = 0L

    private val throttleLock = Any()
    private var throttleWindowStartMs: Long = 0L
    private var throttleWindowBytes: Long = 0L

    private fun logDl(msg: String, isError: Boolean = false, sessionLog: ((LogEntry) -> Unit)? = null) {
        val entry = LogEntry(SimpleDateFormat("HH:mm:ss", Locale.US).format(Date()), "download", msg, isError)
        (sessionLog ?: globalOnLog)?.invoke(entry)
    }

    private fun publishStates() {
        val list = synchronized(sessionsLock) {
            activeSessions.values.mapNotNull { it.snapshot }
        }
        _activeDownloads.value = list
        _state.value = list.firstOrNull { !it.isPaused } ?: list.firstOrNull()
    }

    private fun updateSessionState(session: DownloadSession, transform: (TurboDownloadState) -> TurboDownloadState) {
        val updated = synchronized(sessionsLock) {
            if (activeSessions[session.id] !== session) return
            val cur = session.snapshot ?: return
            val next = transform(cur)
            session.snapshot = next
            next
        }
        publishStates()
        val now = System.currentTimeMillis()
        if (now - lastNotifUpdateMs >= 700L || updated.isPaused || updated.isVerifying || updated.isInjectingMultiBoot) {
            lastNotifUpdateMs = now
            pushAggregateNotification()
        }
    }

    private fun pushAggregateNotification() {
        val ctx = cachedContext ?: return
        val list = _activeDownloads.value
        if (list.isEmpty()) {
            NotificationHelper.cancelDownloadNotification(ctx)
            return
        }
        if (list.size > 1) {
            NotificationHelper.updateDownloadsProgress(ctx, list, _queue.value.size)
        } else {
            NotificationHelper.updateDownloadProgress(ctx, list.first())
        }
    }

    private fun syncServiceAndGuard(ctx: Context) {
        val (hasAny, hasRunning) = synchronized(sessionsLock) {
            val any = activeSessions.isNotEmpty()
            val running = activeSessions.values.any { it.snapshot?.isPaused == false }
            any to running
        }
        if (hasAny) {
            registerNetworkGuard(ctx)
        } else {
            unregisterNetworkGuard(ctx)
        }
        if (hasRunning) {
            TurboDownloadService.start(ctx)
        } else if (hasAny) {
            TurboDownloadService.pauseLocks(ctx)
            pushAggregateNotification()
        } else {
            TurboDownloadService.stop(ctx)
            NotificationHelper.cancelDownloadNotification(ctx)
        }
    }

    internal fun isSameDownloadIdentity(
        fileNameA: String,
        urlA: String,
        refreshKeyA: String,
        fileNameB: String,
        urlB: String,
        refreshKeyB: String
    ): Boolean {
        val fa = fileNameA.trim()
        val fb = fileNameB.trim()
        if (fa.isNotEmpty() && fb.isNotEmpty() && fa.equals(fb, ignoreCase = true)) return true
        val ua = urlA.trim()
        val ub = urlB.trim()
        if (ua.isNotEmpty() && ub.isNotEmpty() && ua == ub) return true
        val ka = refreshKeyA.trim()
        val kb = refreshKeyB.trim()
        if (ka.isNotEmpty() && kb.isNotEmpty() && ka == kb) return true
        return false
    }

    private fun matchesSession(session: DownloadSession, fileName: String, url: String, refreshKey: String): Boolean {
        if (isSameDownloadIdentity(session.originalFileName, session.originalUrl, session.refreshSourceKey, fileName, url, refreshKey)) return true
        if (isSameDownloadIdentity(session.activeFileName, session.cachedFinalUrl, session.refreshSourceKey, fileName, url, refreshKey)) return true
        return false
    }

    internal fun deduplicateQueue(items: List<QueuedDownloadRequest>): List<QueuedDownloadRequest> {
        val out = mutableListOf<QueuedDownloadRequest>()
        for (item in items) {
            val dup = out.any {
                isSameDownloadIdentity(it.fileName, it.url, it.refreshSourceKey, item.fileName, item.url, item.refreshSourceKey)
            }
            if (!dup) out.add(item)
        }
        return out
    }

    private fun checkAndRecordSubmitDebounce(fileName: String, url: String, refreshKey: String): Boolean {
        val key = when {
            refreshKey.isNotBlank() -> "rk:$refreshKey"
            fileName.isNotBlank() -> "fn:${fileName.trim().lowercase(Locale.US)}"
            else -> "url:${url.trim()}"
        }
        val now = System.currentTimeMillis()
        synchronized(submitDebounceLock) {
            val iter = recentSubmitTimes.entries.iterator()
            while (iter.hasNext()) {
                if (now - iter.next().value > 10_000L) iter.remove()
            }
            val prev = recentSubmitTimes[key]
            if (prev != null && now - prev < SUBMIT_DEBOUNCE_MS) return true
            recentSubmitTimes[key] = now
            return false
        }
    }

    fun runningDownloadCount(): Int = synchronized(sessionsLock) {
        activeSessions.values.count { it.snapshot?.isPaused == false }
    }

    fun hasOpenDownloadSlot(maxConcurrent: Int = policyMaxConcurrentDownloads): Boolean =
        runningDownloadCount() < maxConcurrent.coerceIn(1, 4)

    fun configureTransferPolicy(
        pauseOnCellular: Boolean,
        autoWaitOnDrop: Boolean,
        speedLimitMbSec: Int,
        maxConcurrentDownloads: Int = policyMaxConcurrentDownloads
    ) {
        val clampedMax = maxConcurrentDownloads.coerceIn(1, 4)
        val increasedLimit = clampedMax > policyMaxConcurrentDownloads
        policyPauseOnCellular = pauseOnCellular
        policyAutoWaitOnDrop = autoWaitOnDrop
        policySpeedLimitBytesPerSec = speedLimitMbSec.coerceIn(0, 100).toLong() * 1024L * 1024L
        policyMaxConcurrentDownloads = clampedMax
        if (!pauseOnCellular) {
            val autoPausedIds = synchronized(sessionsLock) {
                activeSessions.values
                    .filter { it.autoPausedForWifiFlag.compareAndSet(true, false) && it.snapshot?.isPaused == true }
                    .map { it.id }
            }
            autoPausedIds.forEach { resume(it) }
        }
        if (increasedLimit && runningDownloadCount() > 0) {
            cachedContext?.let { drainQueueIfSlotsAvailable(it) }
        }
    }

    internal fun computeThrottleDelayMs(
        bytesJustRead: Long,
        limitBytesPerSec: Long,
        windowBytesUsed: Long,
        windowElapsedMs: Long
    ): Long {
        if (limitBytesPerSec <= 0L || bytesJustRead <= 0L) return 0L
        val totalWindowBytes = windowBytesUsed + bytesJustRead
        val expectedMs = (totalWindowBytes * 1000L) / limitBytesPerSec
        return (expectedMs - windowElapsedMs).coerceIn(0L, 1000L)
    }

    private suspend fun throttleReadBytes(bytesRead: Long) {
        val limit = policySpeedLimitBytesPerSec
        if (limit <= 0L || bytesRead <= 0L) return
        val sleepMs = synchronized(throttleLock) {
            val now = System.currentTimeMillis()
            if (throttleWindowStartMs == 0L || (now - throttleWindowStartMs) >= 1000L) {
                throttleWindowStartMs = now
                throttleWindowBytes = 0L
            }
            val delayMs = computeThrottleDelayMs(
                bytesJustRead = bytesRead,
                limitBytesPerSec = limit,
                windowBytesUsed = throttleWindowBytes,
                windowElapsedMs = (now - throttleWindowStartMs).coerceAtLeast(0L)
            )
            throttleWindowBytes += bytesRead
            delayMs
        }
        if (sleepMs > 0L) delay(sleepMs)
    }

    private fun isWifiConnected(context: Context?): Boolean {
        val ctx = context ?: return true
        return runCatching {
            val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return@runCatching true
            val net = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(net) ?: return@runCatching false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }.getOrDefault(true)
    }

    private fun hasInternetConnectivity(context: Context?): Boolean {
        val ctx = context ?: return true
        return runCatching {
            val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return@runCatching true
            val net = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(net) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    private fun registerNetworkGuard(context: Context) {
        if (activeNetworkCallback != null) return
        runCatching {
            val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java) ?: return
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    val onWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                    if (policyPauseOnCellular && !onWifi) {
                        val toPause = synchronized(sessionsLock) {
                            activeSessions.values.filter { it.snapshot?.isPaused == false }.toList()
                        }
                        if (toPause.isNotEmpty()) {
                            logDl("Switched off Wi-Fi — auto-pausing ${toPause.size} download(s) (Wi-Fi Only Guard)")
                            toPause.forEach { pauseSessionInternal(it, "Paused · Waiting for Wi-Fi", autoForWifi = true) }
                        }
                    } else if (onWifi) {
                        val toResume = synchronized(sessionsLock) {
                            activeSessions.values
                                .filter { it.autoPausedForWifiFlag.compareAndSet(true, false) && it.snapshot?.isPaused == true }
                                .map { it.id }
                        }
                        if (toResume.isNotEmpty()) {
                            logDl("Wi-Fi restored — auto-resuming ${toResume.size} download(s)")
                            toResume.forEach { resume(it) }
                        }
                    }
                }

                override fun onLost(network: Network) {
                    if (policyPauseOnCellular && !isWifiConnected(context)) {
                        val toPause = synchronized(sessionsLock) {
                            activeSessions.values.filter { it.snapshot?.isPaused == false }.toList()
                        }
                        if (toPause.isNotEmpty()) {
                            logDl("Wi-Fi lost — auto-pausing ${toPause.size} download(s) (Wi-Fi Only Guard)")
                            toPause.forEach { pauseSessionInternal(it, "Paused · Waiting for Wi-Fi", autoForWifi = true) }
                        }
                    }
                }
            }
            cm.registerDefaultNetworkCallback(cb)
            activeNetworkCallback = cb
        }
    }

    private fun unregisterNetworkGuard(context: Context?) {
        val cb = activeNetworkCallback ?: return
        activeNetworkCallback = null
        runCatching {
            context?.applicationContext?.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb)
        }
    }

    internal fun parseSha256SidecarText(raw: String, targetFileName: String): String? {
        if (raw.isBlank()) return null
        val leaf = targetFileName.trim().substringAfterLast('/')
        val hexRe = Regex("""\b([0-9a-fA-F]{64})\b""")
        val lines = raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.toList()
        if (lines.isEmpty()) return null
        if (leaf.isNotBlank()) {
            lines.firstOrNull { it.contains(leaf, ignoreCase = true) }?.let { matched ->
                hexRe.find(matched)?.groupValues?.get(1)?.lowercase()?.let { return it }
            }
        }
        if (lines.size == 1) {
            hexRe.find(lines.first())?.groupValues?.get(1)?.lowercase()?.let { return it }
        }
        return null
    }

    private fun probeSiblingSha256Sidecar(finalUrl: String, fileName: String): String? {
        if (!ShellSafety.isValidHttpUrl(finalUrl)) return null
        val baseUrl = finalUrl.substringBefore('?').substringBefore('#')
        if (baseUrl.endsWith(".sha256", ignoreCase = true)) return null
        val sidecarUrl = "$baseUrl.sha256"
        return runCatching {
            val conn = openFollowingRedirects(sidecarUrl, "GET", userAgent = BROWSER_UA)
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val cType = conn.contentType.orEmpty().lowercase(Locale.ROOT)
                if (cType.contains("text/html")) return@runCatching null
                val buf = ByteArray(65_536)
                val sb = StringBuilder()
                conn.inputStream.use { inp ->
                    var total = 0
                    while (total < buf.size) {
                        val r = inp.read(buf, total, buf.size - total)
                        if (r <= 0) break
                        total += r
                    }
                    sb.append(String(buf, 0, total, Charsets.UTF_8))
                }
                parseSha256SidecarText(sb.toString(), fileName)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun sanitizeDownloadFileName(raw: String, fallback: String = "downloaded-image.iso"): String {
        val cleaned = raw
            .replace('\\', '/')
            .substringAfterLast('/')
            .replace("..", "")
            .replace(Regex("[^A-Za-z0-9._ -]"), "_")
            .trim()
            .trim('.')
        return cleaned.ifBlank { fallback }
    }

    fun dismissLastCompletion() {
        _lastCompletion.value = null
    }

    fun formatSpeed(bytesPerSec: Long): String = when {
        bytesPerSec >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
        bytesPerSec >= 1024L -> String.format(Locale.US, "%.0f KB/s", bytesPerSec / 1024.0)
        bytesPerSec > 0L -> "$bytesPerSec B/s"
        else -> "0 KB/s"
    }

    fun formatEta(seconds: Long): String {
        if (seconds < 0L || seconds > 86_400L) return "--:--"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) String.format(Locale.US, "%dh %02dm", h, m)
        else String.format(Locale.US, "%02d:%02d", m, s)
    }

    internal fun stagingDir(context: Context): File {
        val baseDir = context.applicationContext.getExternalFilesDir(null) ?: context.applicationContext.cacheDir
        return File(baseDir, "turbo_dl").apply { mkdirs() }
    }

    internal fun isValidPendingMeta(
        stagingDirPath: String,
        partPath: String,
        targetDir: String,
        targetMultiBootPath: String
    ): Boolean {
        if (!ShellSafety.isStrictChildPath(stagingDirPath, partPath)) return false
        if (!ShellSafety.isCleanAbsolutePath(targetDir)) return false
        if (targetMultiBootPath.isNotBlank() && !ShellSafety.isCleanAbsolutePath(targetMultiBootPath)) return false
        return true
    }

    fun scanPendingResumableDownloads(context: Context): List<PendingResumableDownload> {
        val dir = stagingDir(context)
        val activePartPaths = synchronized(sessionsLock) {
            activeSessions.values.mapNotNull { it.stagingFile?.absolutePath }.toSet()
        }
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".pbmeta") }
            ?.mapNotNull { meta ->
                runCatching {
                    val obj = JSONObject(meta.readText(Charsets.UTF_8))
                    val partPath = obj.optString("partFilePath", "")
                    val rawTargetDir = obj.optString("targetDir", "/data/media/0/Download")
                    val rawMbPath = obj.optString("targetMultiBootPath", "")
                    if (partPath.isBlank() || partPath in activePartPaths) return@mapNotNull null
                    if (!isValidPendingMeta(dir.absolutePath, partPath, rawTargetDir, rawMbPath)) {
                        meta.delete()
                        return@mapNotNull null
                    }
                    val partFile = File(partPath)
                    if (!partFile.exists()) {
                        meta.delete()
                        return@mapNotNull null
                    }
                    val starts = obj.optJSONArray("chunkStarts") ?: return@mapNotNull null
                    val cursors = obj.optJSONArray("chunkCursors") ?: return@mapNotNull null
                    var done = 0L
                    for (i in 0 until minOf(starts.length(), cursors.length())) {
                        done += (cursors.optLong(i) - starts.optLong(i)).coerceAtLeast(0L)
                    }
                    val safeName = sanitizeDownloadFileName(obj.optString("fileName", partFile.name.removeSuffix(".part")))
                    PendingResumableDownload(
                        metaFilePath = meta.absolutePath,
                        partFilePath = partPath,
                        title = obj.optString("title", safeName),
                        fileName = safeName,
                        url = obj.optString("url", ""),
                        targetDir = rawTargetDir,
                        targetMultiBootPath = rawMbPath,
                        downloadedBytes = done,
                        totalBytes = obj.optLong("totalBytes", 0L),
                        expectedSha256 = obj.optString("expectedSha256", ""),
                        autoMount = obj.optBoolean("autoMount", false),
                        refreshSourceKey = obj.optString("refreshSourceKey", "")
                    )
                }.getOrNull()
            }
            ?.sortedByDescending { it.downloadedBytes }
            .orEmpty()
    }

    fun discardPendingDownload(context: Context, pending: PendingResumableDownload) {
        val dirPath = stagingDir(context).absolutePath
        if (ShellSafety.isStrictChildPath(dirPath, pending.partFilePath)) {
            runCatching { File(pending.partFilePath).delete() }
        }
        if (ShellSafety.isStrictChildPath(dirPath, pending.metaFilePath)) {
            runCatching { File(pending.metaFilePath).delete() }
        }
    }

    internal fun writeSidecarAtomically(metaFile: File, jsonPayload: String): Boolean {
        return runCatching {
            val tmpFile = File(metaFile.parentFile, "${metaFile.name}.tmp")
            tmpFile.writeText(jsonPayload, Charsets.UTF_8)
            if (tmpFile.renameTo(metaFile)) {
                true
            } else {
                metaFile.writeText(jsonPayload, Charsets.UTF_8)
                tmpFile.delete()
                true
            }
        }.getOrDefault(false)
    }

    internal fun encodeQueueJson(items: List<QueuedDownloadRequest>): String {
        val arr = JSONArray()
        items.forEach { q ->
            arr.put(JSONObject().apply {
                put("id", q.id)
                put("title", q.title)
                put("url", q.url)
                put("fileName", q.fileName)
                put("targetDir", q.targetDir)
                put("targetMultiBootPath", q.targetMultiBootPath)
                put("approxBytes", q.approxBytes)
                put("expectedSha256", q.expectedSha256)
                put("refreshSourceKey", q.refreshSourceKey)
                put("connections", q.connections)
                put("autoMount", q.autoMount)
                put("autoVerifySha256", q.autoVerifySha256)
            })
        }
        return JSONObject().put("version", 1).put("items", arr).toString()
    }

    internal fun parseQueueJson(raw: String): List<QueuedDownloadRequest> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("items") ?: return@runCatching emptyList()
            val out = mutableListOf<QueuedDownloadRequest>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url", "").trim()
                val rawFileName = o.optString("fileName", "").trim()
                val targetDir = o.optString("targetDir", "/data/media/0/Download").trim()
                val targetMb = o.optString("targetMultiBootPath", "").trim()
                if (url.isEmpty() || rawFileName.isEmpty() || !ShellSafety.isValidHttpUrl(url)) continue
                if (!ShellSafety.isCleanAbsolutePath(targetDir)) continue
                if (targetMb.isNotEmpty() && !ShellSafety.isCleanAbsolutePath(targetMb)) continue
                val fileName = sanitizeDownloadFileName(rawFileName)
                val id = o.optString("id", "").ifBlank { "${i}_${fileName.hashCode()}" }
                out.add(
                    QueuedDownloadRequest(
                        id = id,
                        title = o.optString("title", fileName).ifBlank { fileName },
                        url = url,
                        fileName = fileName,
                        targetDir = targetDir,
                        targetMultiBootPath = targetMb,
                        approxBytes = o.optLong("approxBytes", 0L).coerceAtLeast(0L),
                        expectedSha256 = o.optString("expectedSha256", ""),
                        refreshSourceKey = o.optString("refreshSourceKey", ""),
                        connections = o.optInt("connections", 8).coerceIn(1, 16),
                        autoMount = o.optBoolean("autoMount", false),
                        autoVerifySha256 = o.optBoolean("autoVerifySha256", true)
                    )
                )
            }
            deduplicateQueue(out)
        }.getOrDefault(emptyList())
    }

    fun initQueue(context: Context) {
        val appCtx = context.applicationContext
        cachedContext = appCtx
        if (!queueInitialized.compareAndSet(false, true)) return
        runCatching {
            val qFile = File(stagingDir(appCtx), QUEUE_FILE_NAME)
            if (qFile.exists() && qFile.isFile) {
                val loaded = parseQueueJson(qFile.readText(Charsets.UTF_8))
                synchronized(queueLock) {
                    if (loaded.isNotEmpty() && _queue.value.isEmpty()) {
                        _queue.value = loaded
                    }
                }
            }
        }
    }

    fun registerGlobalCallbacks(
        onComplete: (DownloadCompletionEvent) -> Unit,
        onError: (String) -> Unit,
        onLog: (LogEntry) -> Unit
    ) {
        globalOnComplete = onComplete
        globalOnError = onError
        globalOnLog = onLog
    }

    private fun persistQueue(context: Context? = cachedContext) {
        val ctx = context ?: return
        runCatching {
            val qFile = File(stagingDir(ctx), QUEUE_FILE_NAME)
            val items = synchronized(queueLock) { _queue.value }
            if (items.isEmpty()) {
                if (qFile.exists()) qFile.delete()
            } else {
                writeSidecarAtomically(qFile, encodeQueueJson(items))
            }
        }
    }

    fun enqueue(req: QueuedDownloadRequest, context: Context? = null): Boolean {
        if (context != null) cachedContext = context.applicationContext
        val checkCtx = context?.applicationContext ?: cachedContext
        val hasPendingOnDisk = checkCtx != null &&
            scanPendingResumableDownloads(checkCtx).any {
                isSameDownloadIdentity(it.fileName, it.url, it.refreshSourceKey, req.fileName, req.url, req.refreshSourceKey)
            }
        if (hasPendingOnDisk) return false
        val isDupActive = synchronized(sessionsLock) {
            activeSessions.values.any { matchesSession(it, req.fileName, req.url, req.refreshSourceKey) }
        }
        if (isDupActive) return false
        val added = synchronized(queueLock) {
            val cur = _queue.value
            if (cur.any { isSameDownloadIdentity(it.fileName, it.url, it.refreshSourceKey, req.fileName, req.url, req.refreshSourceKey) }) {
                return@synchronized false
            }
            _queue.value = cur + req
            true
        }
        if (added) {
            persistQueue()
            pushAggregateNotification()
        }
        return added
    }

    /**
     * Unified entry point used by the ViewModel/UI:
     * - Debounces accidental double-taps (1.5s per identity)
     * - Deduplicates across ALL active sessions (by original & resolved name/URL/refreshKey), queue, and resumable `.pbmeta` files
     * - Starts immediately if running count < maxConcurrentDownloads, otherwise queues cleanly in FIFO order.
     */
    fun submitOrEnqueue(
        context: Context,
        req: QueuedDownloadRequest,
        maxConcurrent: Int = policyMaxConcurrentDownloads,
        checkPendingResumables: Boolean = true,
        onComplete: (DownloadCompletionEvent) -> Unit,
        onError: (String) -> Unit,
        onLog: (LogEntry) -> Unit = {}
    ): EnqueueOutcome {
        val appCtx = context.applicationContext
        cachedContext = appCtx
        policyMaxConcurrentDownloads = maxConcurrent.coerceIn(1, 4)
        globalOnComplete = onComplete
        globalOnError = onError
        globalOnLog = onLog

        val cleanName = sanitizeDownloadFileName(req.fileName, "downloaded-image.iso")
        val cleanReq = req.copy(fileName = cleanName, url = req.url.trim(), connections = req.connections.coerceIn(1, 16))

        if (checkAndRecordSubmitDebounce(cleanReq.fileName, cleanReq.url, cleanReq.refreshSourceKey)) {
            return EnqueueOutcome.DEBOUNCED
        }

        val dupActive = synchronized(sessionsLock) {
            activeSessions.values.any { matchesSession(it, cleanReq.fileName, cleanReq.url, cleanReq.refreshSourceKey) }
        }
        if (dupActive) return EnqueueOutcome.DUPLICATE_ACTIVE

        val dupQueued = synchronized(queueLock) {
            _queue.value.any { isSameDownloadIdentity(it.fileName, it.url, it.refreshSourceKey, cleanReq.fileName, cleanReq.url, cleanReq.refreshSourceKey) }
        }
        if (dupQueued) return EnqueueOutcome.DUPLICATE_QUEUED

        if (checkPendingResumables) {
            val hasPendingOnDisk = scanPendingResumableDownloads(appCtx).any {
                isSameDownloadIdentity(it.fileName, it.url, it.refreshSourceKey, cleanReq.fileName, cleanReq.url, cleanReq.refreshSourceKey)
            }
            if (hasPendingOnDisk) return EnqueueOutcome.DUPLICATE_RESUMABLE
        }

        val shouldStartNow = synchronized(sessionsLock) {
            activeSessions.values.count { it.snapshot?.isPaused == false } < policyMaxConcurrentDownloads
        }
        return if (shouldStartNow) {
            launchSession(appCtx, cleanReq, onComplete, onError, onLog)
            EnqueueOutcome.STARTED
        } else {
            val added = synchronized(queueLock) {
                if (_queue.value.any { isSameDownloadIdentity(it.fileName, it.url, it.refreshSourceKey, cleanReq.fileName, cleanReq.url, cleanReq.refreshSourceKey) }) {
                    false
                } else {
                    _queue.value = _queue.value + cleanReq
                    true
                }
            }
            if (added) {
                persistQueue(appCtx)
                pushAggregateNotification()
                EnqueueOutcome.QUEUED
            } else {
                EnqueueOutcome.DUPLICATE_QUEUED
            }
        }
    }

    fun startQueue(
        context: Context? = cachedContext,
        onComplete: ((DownloadCompletionEvent) -> Unit)? = globalOnComplete,
        onError: ((String) -> Unit)? = globalOnError,
        onLog: ((LogEntry) -> Unit)? = globalOnLog
    ): Int {
        val ctx = context?.applicationContext ?: return 0
        cachedContext = ctx
        if (onComplete != null) globalOnComplete = onComplete
        if (onError != null) globalOnError = onError
        if (onLog != null) globalOnLog = onLog
        return drainQueueIfSlotsAvailable(ctx)
    }

    fun startQueuedNow(
        id: String,
        context: Context? = cachedContext,
        onComplete: ((DownloadCompletionEvent) -> Unit)? = globalOnComplete,
        onError: ((String) -> Unit)? = globalOnError,
        onLog: ((LogEntry) -> Unit)? = globalOnLog
    ): Boolean {
        val ctx = context?.applicationContext ?: return false
        cachedContext = ctx
        val comp = onComplete ?: globalOnComplete ?: return false
        val err = onError ?: globalOnError ?: return false
        val lg = onLog ?: globalOnLog ?: {}
        if (!hasOpenDownloadSlot()) return false
        val req = synchronized(queueLock) {
            val cur = _queue.value
            val found = cur.firstOrNull { it.id == id } ?: return@synchronized null
            _queue.value = cur.filterNot { it.id == id }
            found
        } ?: return false
        persistQueue(ctx)
        launchSession(ctx, req, comp, err, lg)
        return true
    }

    private fun drainQueueIfSlotsAvailable(ctx: Context): Int {
        val comp = globalOnComplete
        val err = globalOnError
        val lg = globalOnLog ?: {}
        if (comp == null || err == null) {
            syncServiceAndGuard(ctx)
            return 0
        }
        val toStart = mutableListOf<QueuedDownloadRequest>()
        synchronized(sessionsLock) {
            val running = activeSessions.values.count { it.snapshot?.isPaused == false }
            val available = (policyMaxConcurrentDownloads - running).coerceAtLeast(0)
            if (available > 0) {
                synchronized(queueLock) {
                    val cur = _queue.value.toMutableList()
                    while (toStart.size < available && cur.isNotEmpty()) {
                        val candidate = cur.removeAt(0)
                        val alreadyActive = activeSessions.values.any {
                            matchesSession(it, candidate.fileName, candidate.url, candidate.refreshSourceKey)
                        }
                        if (!alreadyActive) toStart.add(candidate)
                    }
                    _queue.value = cur
                }
            }
        }
        if (toStart.isNotEmpty()) {
            persistQueue(ctx)
            toStart.forEach { req ->
                launchSession(ctx, req, comp, err, lg)
            }
        } else {
            syncServiceAndGuard(ctx)
        }
        return toStart.size
    }

    fun moveQueueItemUp(id: String): Boolean {
        synchronized(queueLock) {
            val cur = _queue.value
            val idx = cur.indexOfFirst { it.id == id }
            if (idx <= 0) return false
            val mut = cur.toMutableList()
            val item = mut.removeAt(idx)
            mut.add(idx - 1, item)
            _queue.value = mut
        }
        persistQueue()
        return true
    }

    fun moveQueueItemToTop(id: String): Boolean {
        synchronized(queueLock) {
            val cur = _queue.value
            val idx = cur.indexOfFirst { it.id == id }
            if (idx <= 0) return false
            val mut = cur.toMutableList()
            val item = mut.removeAt(idx)
            mut.add(0, item)
            _queue.value = mut
        }
        persistQueue()
        return true
    }

    fun removeFromQueue(id: String) {
        synchronized(queueLock) {
            _queue.value = _queue.value.filterNot { it.id == id }
        }
        persistQueue()
        pushAggregateNotification()
    }

    fun clearQueue() {
        synchronized(queueLock) {
            _queue.value = emptyList()
        }
        persistQueue()
        pushAggregateNotification()
    }

    private fun resolveTargetSession(id: String?): DownloadSession? = synchronized(sessionsLock) {
        if (!id.isNullOrBlank()) {
            activeSessions[id]
        } else {
            activeSessions.values.firstOrNull { it.snapshot?.isPaused == false }
                ?: activeSessions.values.firstOrNull()
        }
    }

    fun refreshLinkNow(id: String? = null, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        val session = resolveTargetSession(id)
        val cur = session?.snapshot
        if (session == null || cur == null || session.refreshSourceKey.isBlank()) {
            onResult(false, "This download does not support automatic URL refresh.")
            return
        }
        scope.launch {
            val ok = tryRefreshExpiredUrl(session, session.cachedFinalUrl.ifBlank { cur.url }, System.currentTimeMillis() + 1000L, session.token)
            onResult(ok, if (ok) "Refreshed signed download URL cleanly." else "Could not refresh download link right now.")
        }
    }

    internal fun computeTailSplitRange(cursor: Long, end: Long, minRemainingBytes: Long = MIN_STEAL_REMAINING_BYTES): Triple<Long, Long, Long>? {
        val rem = end - cursor + 1L
        if (rem < minRemainingBytes) return null
        val mid = ((cursor + rem / 2L) / 4096L) * 4096L
        if (mid <= cursor + 4096L || mid >= end - 4096L) return null
        return Triple(mid - 1L, mid, end)
    }

    private fun extractHostLabel(urlStr: String): String = runCatching {
        URL(urlStr).host.orEmpty()
    }.getOrDefault("")

    private fun syncLegacyArraysFromRanges(session: DownloadSession) {
        synchronized(session.chunkLock) {
            if (session.activeChunkRanges.isEmpty()) return
            val snap = session.activeChunkRanges.toList()
            session.chunkStarts = LongArray(snap.size) { snap[it].start }
            session.chunkEnds = LongArray(snap.size) { snap[it].end.get() }
            session.chunkCursors = AtomicLongArray(LongArray(snap.size) { snap[it].cursor.get() })
        }
    }

    private fun initActiveChunkRangesFromArrays(session: DownloadSession) {
        synchronized(session.chunkLock) {
            session.activeChunkRanges.clear()
            for (i in session.chunkStarts.indices) {
                val s = session.chunkStarts[i]
                val e = session.chunkEnds[i]
                val c = if (i < session.chunkCursors.length()) session.chunkCursors.get(i) else s
                session.activeChunkRanges.add(
                    MutableChunkRange(
                        index = i,
                        start = s,
                        end = AtomicLong(e),
                        cursor = AtomicLong(c),
                        status = if (c > e) "Done" else "Active"
                    )
                )
            }
        }
    }

    private fun saveSidecarMeta(session: DownloadSession) {
        synchronized(session.metaLock) {
            val cur = session.snapshot ?: return
            val part = session.stagingFile ?: return
            val meta = session.sidecarFile ?: return
            syncLegacyArraysFromRanges(session)
            val cursors = session.chunkCursors
            if (!cur.supportsRange || session.chunkStarts.isEmpty() || cursors.length() < session.chunkStarts.size) return
            runCatching {
                val obj = JSONObject().apply {
                    put("title", cur.title)
                    put("fileName", cur.fileName)
                    put("url", cur.url)
                    put("finalUrl", session.cachedFinalUrl)
                    put("targetDir", cur.targetDir)
                    put("targetMultiBootPath", session.targetMultiBootPath)
                    put("partFilePath", part.absolutePath)
                    put("totalBytes", session.cachedTotalBytes)
                    put("expectedSha256", session.expectedSha256)
                    put("refreshSourceKey", session.refreshSourceKey)
                    put("autoMount", session.autoMount)
                    put("autoVerifySha256", session.autoVerifySha256)
                    put("threadCount", session.chunkStarts.size)
                    put("chunkStarts", JSONArray().apply { session.chunkStarts.forEach { put(it) } })
                    put("chunkEnds", JSONArray().apply { session.chunkEnds.forEach { put(it) } })
                    put("chunkCursors", JSONArray().apply {
                        for (i in 0 until session.chunkStarts.size) put(cursors.get(i))
                    })
                }
                writeSidecarAtomically(meta, obj.toString())
            }
        }
    }

    private fun normalizeDownloadUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim(); val low = trimmed.lowercase()
        if (low.contains("sourceforge.net/projects/") && low.contains("/files/") && !low.endsWith("/download")) return trimmed.trimEnd('/') + "/download"
        if (low.contains("github.com/") && low.contains("/blob/")) return trimmed.replace("/blob/", "/raw/")
        return trimmed
    }

    private fun resolveDynamicApiUrl(rawUrl: String, sessionLog: ((LogEntry) -> Unit)? = null): Triple<String, String?, String?> {
        val low = rawUrl.lowercase()
        if (low.contains("api.pop-os.org/builds/")) {
            logDl("Resolving latest Pop!_OS ISO from System76 API...", sessionLog = sessionLog)
            val conn = openFollowingRedirects(rawUrl, "GET", userAgent = CURL_UA)
            try {
                if (conn.responseCode in 200..299) {
                    val obj = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val isoUrl = obj.optString("url", "").trim(); val sha = obj.optString("sha_sum", "").trim()
                    if (ShellSafety.isValidHttpUrl(isoUrl)) {
                        logDl("Pop!_OS resolved -> $isoUrl", sessionLog = sessionLog)
                        return Triple(isoUrl, sha.ifBlank { null }, isoUrl.substringAfterLast('/').substringBefore('?').ifBlank { null })
                    }
                }
            } finally { conn.disconnect() }
        }
        if (low.contains("tails.net/install/v2/tails/") && low.endsWith(".json")) {
            logDl("Resolving latest Tails stable image from tails.net...", sessionLog = sessionLog)
            val conn = openFollowingRedirects(rawUrl, "GET", userAgent = CURL_UA)
            try {
                if (conn.responseCode in 200..299) {
                    val paths = JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).optJSONArray("installations")?.optJSONObject(0)?.optJSONArray("installation-paths")
                    if (paths != null) for (i in 0 until paths.length()) {
                        val tfs = paths.optJSONObject(i)?.optJSONArray("target-files") ?: continue
                        for (j in 0 until tfs.length()) {
                            val tf = tfs.optJSONObject(j) ?: continue; val u = tf.optString("url", "").trim(); val sha = tf.optString("sha256", "").trim()
                            if (ShellSafety.isValidHttpUrl(u) && (u.endsWith(".img") || u.endsWith(".iso"))) {
                                logDl("Tails resolved -> $u", sessionLog = sessionLog)
                                return Triple(u, sha.ifBlank { null }, u.substringAfterLast('/').ifBlank { null })
                            }
                        }
                    }
                }
            } finally { conn.disconnect() }
        }
        return Triple(rawUrl, null, null)
    }

    private fun prefersCliUserAgent(urlStr: String): Boolean {
        val low = urlStr.lowercase()
        return low.contains("sourceforge.net") || low.contains("osdn.net") || low.contains("fosshub.com")
    }

    internal fun selectCookiesForHost(cookiesByHost: Map<String, Map<String, String>>, host: String): String {
        val h = host.trim().lowercase(Locale.US)
        if (h.isEmpty()) return ""
        val hostJar = cookiesByHost[h].orEmpty()
        return if (hostJar.isEmpty()) "" else hostJar.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun openFollowingRedirects(urlStr: String, method: String, rangeHeader: String? = null, userAgent: String = BROWSER_UA, token: TransferToken? = null): HttpURLConnection {
        var current = urlStr; var redirects = 0
        val startedStrictHttps = runCatching {
            val u = URL(urlStr)
            u.protocol.equals("https", true) && ShellSafety.isStrictHttpsHost(u.host.orEmpty())
        }.getOrDefault(false)
        val cookiesByHost = LinkedHashMap<String, LinkedHashMap<String, String>>()
        while (redirects < 12) {
            val curUrl = URL(current)
            val curHost = curUrl.host.orEmpty().lowercase(Locale.US)
            val cookieHeader = selectCookiesForHost(cookiesByHost, curHost)
            val conn = (curUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = method; instanceFollowRedirects = false; connectTimeout = 15_000; readTimeout = 25_000
                setRequestProperty("User-Agent", userAgent); setRequestProperty("Accept", "*/*"); setRequestProperty("Accept-Encoding", "identity"); setRequestProperty("Connection", "keep-alive")
                if (cookieHeader.isNotEmpty()) setRequestProperty("Cookie", cookieHeader)
                if (rangeHeader != null) setRequestProperty("Range", rangeHeader)
            }
            val code = try {
                token?.activeConnections?.add(conn)
                if (token?.isStopped() == true) {
                    token.activeConnections.remove(conn)
                    conn.disconnect()
                    throw CancellationException("Download stopped")
                }
                conn.responseCode
            } catch (e: Exception) {
                token?.activeConnections?.remove(conn)
                conn.disconnect()
                throw e
            }
            val hostJar = cookiesByHost.getOrPut(curHost) { LinkedHashMap() }
            conn.headerFields.entries
                .filter { it.key.equals("Set-Cookie", ignoreCase = true) }
                .flatMap { it.value.orEmpty() }
                .forEach { rc ->
                    val pair = rc.substringBefore(';').trim()
                    val eq = pair.indexOf('=')
                    if (eq > 0) hostJar[pair.substring(0, eq).trim()] = pair.substring(eq + 1).trim()
                }
            if (code in listOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")
                token?.activeConnections?.remove(conn)
                conn.disconnect()
                if (loc.isNullOrBlank()) throw IllegalStateException("Redirect without Location header")
                val nextUrl = URL(curUrl, loc).toString()
                val nextIsHttp = nextUrl.lowercase(Locale.US).startsWith("http://")
                if (ShellSafety.isForbiddenHttpsDowngrade(current, nextUrl) || (startedStrictHttps && nextIsHttp)) {
                    throw IllegalStateException("Blocked insecure HTTPS-to-HTTP redirect from trusted host")
                }
                current = nextUrl
                redirects++
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects (12+)")
    }

    private data class ProbeResult(val finalUrl: String, val totalBytes: Long, val acceptsRanges: Boolean, val isHtmlPage: Boolean, val httpCode: Int = 200, val contentType: String = "", val negotiatedUserAgent: String = BROWSER_UA)

    private fun extractMirrorUrlFromHtml(baseUrl: String, html: String): String? {
        Regex("""<meta[^>]+http-equiv=["']?refresh["']?[^>]+content=["'][^"']*url=([^"'\s>]+)""", RegexOption.IGNORE_CASE).find(html)?.groupValues?.getOrNull(1)?.let { raw ->
            val clean = raw.replace("&amp;", "&").trim()
            if (clean.startsWith("http") || clean.startsWith("/")) {
                val resolved = runCatching { URL(URL(baseUrl), clean).toString() }.getOrNull()
                if (resolved != null && ShellSafety.isValidHttpUrl(resolved) && !ShellSafety.isForbiddenHttpsDowngrade(baseUrl, resolved)) {
                    return resolved
                }
            }
        }
        val candidate = Regex("""href=["'](https?://[^"']+\.(?:iso|img|iso\.zip|img\.zip)(?:\?[^"']*)?)["']""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1)?.replace("&amp;", "&")
        return candidate?.takeIf { ShellSafety.isValidHttpUrl(it) && !ShellSafety.isForbiddenHttpsDowngrade(baseUrl, it) }
    }

    internal fun isUnexpectedSmallErrorPayload(contentType: String, contentLength: Long): Boolean {
        val ct = contentType.trim().lowercase(Locale.US)
        val isStructuredError = ct.contains("application/json") || ct.contains("application/xml") || ct.contains("text/xml")
        return isStructuredError && contentLength in 0L..65_535L
    }

    private fun probeWithUa(urlStr: String, ua: String, token: TransferToken? = null): Pair<ProbeResult, String?> {
        val conn = openFollowingRedirects(urlStr, "GET", rangeHeader = "bytes=0-32767", userAgent = ua, token = token)
        var retryWithoutRange = false
        try {
            val code = conn.responseCode; val finalUrl = conn.url.toString(); val cType = conn.contentType.orEmpty().lowercase(Locale.US)
            if (code == 416) {
                retryWithoutRange = true
            } else {
                if (cType.contains("text/html") || cType.contains("application/xhtml")) {
                    val snippet = runCatching { val s = if (code in 200..399) conn.inputStream else conn.errorStream; val buf = ByteArray(32_768); val n = s?.read(buf) ?: -1; if (n > 0) String(buf, 0, n, Charsets.UTF_8) else "" }.getOrDefault("")
                    return ProbeResult(finalUrl, -1L, false, true, code, cType, ua) to extractMirrorUrlFromHtml(finalUrl, snippet)
                }
                if (code == 206) {
                    val total = conn.getHeaderField("Content-Range").orEmpty().substringAfter('/', "").trim().toLongOrNull() ?: -1L
                    if (isUnexpectedSmallErrorPayload(cType, total)) {
                        throw IllegalStateException("Server returned unexpected $cType payload instead of binary image")
                    }
                    return ProbeResult(finalUrl, total, total > 0L, false, code, cType, ua) to null
                }
                if (code in 200..299) {
                    val len = conn.contentLengthLong
                    if (isUnexpectedSmallErrorPayload(cType, len)) {
                        throw IllegalStateException("Server returned unexpected $cType payload instead of binary image")
                    }
                    return ProbeResult(finalUrl, len, false, false, code, cType, ua) to null
                }
                throw IllegalStateException("Server returned HTTP $code ($finalUrl)")
            }
        } finally {
            token?.activeConnections?.remove(conn)
            conn.disconnect()
        }

        if (retryWithoutRange) {
            val plainConn = openFollowingRedirects(urlStr, "GET", rangeHeader = null, userAgent = ua, token = token)
            try {
                val code = plainConn.responseCode; val finalUrl = plainConn.url.toString(); val cType = plainConn.contentType.orEmpty().lowercase(Locale.US)
                if (cType.contains("text/html") || cType.contains("application/xhtml")) {
                    val snippet = runCatching { val s = if (code in 200..399) plainConn.inputStream else plainConn.errorStream; val buf = ByteArray(32_768); val n = s?.read(buf) ?: -1; if (n > 0) String(buf, 0, n, Charsets.UTF_8) else "" }.getOrDefault("")
                    return ProbeResult(finalUrl, -1L, false, true, code, cType, ua) to extractMirrorUrlFromHtml(finalUrl, snippet)
                }
                if (code in 200..299) {
                    val len = plainConn.contentLengthLong
                    if (isUnexpectedSmallErrorPayload(cType, len)) {
                        throw IllegalStateException("Server returned unexpected $cType payload instead of binary image")
                    }
                    return ProbeResult(finalUrl, len, false, false, code, cType, ua) to null
                }
                throw IllegalStateException("Server returned HTTP $code ($finalUrl)")
            } finally {
                token?.activeConnections?.remove(plainConn)
                plainConn.disconnect()
            }
        }
        throw IllegalStateException("Probe failed unexpectedly for $urlStr")
    }

    private fun probeServer(urlStr: String, token: TransferToken? = null, sessionLog: ((LogEntry) -> Unit)? = null): ProbeResult {
        val uaOrder = if (prefersCliUserAgent(urlStr)) listOf(WGET_UA, CURL_UA, BROWSER_UA) else listOf(BROWSER_UA, WGET_UA, CURL_UA)
        var lastProbe = ProbeResult(urlStr, -1L, false, true, 0, "unknown", uaOrder.first()); var extractedMirror: String? = null; var lastException: Exception? = null
        for (ua in uaOrder) {
            try {
                val (res, mirror) = probeWithUa(urlStr, ua, token); lastProbe = res
                if (mirror != null && extractedMirror == null) extractedMirror = mirror
                if (!res.isHtmlPage) {
                    if (ua != uaOrder.first()) logDl("Negotiated binary stream with UA=$ua -> ${res.finalUrl}", sessionLog = sessionLog)
                    return res
                }
                logDl("Host returned HTML (${res.httpCode}, ${res.contentType}) with UA=$ua; trying fallback...", sessionLog = sessionLog)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastException = e
                logDl("Probe attempt with UA=$ua failed: ${e.message}", isError = true, sessionLog = sessionLog)
            }
        }
        if (!extractedMirror.isNullOrBlank() && extractedMirror != urlStr) {
            logDl("Found mirror redirect in HTML -> $extractedMirror", sessionLog = sessionLog)
            runCatching { val (res, _) = probeWithUa(extractedMirror, WGET_UA, token); if (!res.isHtmlPage) return res }
        }
        if (lastProbe.httpCode == 0 && lastException != null) throw lastException
        return lastProbe
    }

    /**
     * Backward-compatible start method. Launches a new concurrent session when a slot is open,
     * otherwise cleanly replaces only if explicitly called with maxConcurrent=1 & no queue.
     */
    fun start(
        context: Context,
        title: String,
        url: String,
        fileName: String,
        targetDir: String,
        targetMultiBootPath: String = "",
        approxBytes: Long = 0L,
        expectedSha256: String = "",
        refreshSourceKey: String = "",
        connections: Int = 8,
        autoMount: Boolean = false,
        autoVerifySha256: Boolean = true,
        onComplete: (DownloadCompletionEvent) -> Unit,
        onError: (String) -> Unit,
        onLog: (LogEntry) -> Unit = {}
    ) {
        val cleanName = sanitizeDownloadFileName(fileName, "downloaded-image.iso")
        val req = QueuedDownloadRequest(
            id = "dl_${System.currentTimeMillis()}_${cleanName.hashCode()}",
            title = title,
            url = url.trim(),
            fileName = cleanName,
            targetDir = targetDir,
            targetMultiBootPath = targetMultiBootPath.trim(),
            approxBytes = approxBytes,
            expectedSha256 = expectedSha256.trim().lowercase(),
            refreshSourceKey = refreshSourceKey.trim(),
            connections = connections.coerceIn(1, 16),
            autoMount = autoMount,
            autoVerifySha256 = autoVerifySha256
        )
        globalOnComplete = onComplete
        globalOnError = onError
        globalOnLog = onLog
        launchSession(context.applicationContext, req, onComplete, onError, onLog)
    }

    private fun launchSession(
        ctx: Context,
        req: QueuedDownloadRequest,
        onComplete: (DownloadCompletionEvent) -> Unit,
        onError: (String) -> Unit,
        onLog: (LogEntry) -> Unit
    ) {
        cachedContext = ctx
        val cleanName = sanitizeDownloadFileName(req.fileName, "downloaded-image.iso")
        val clampedThreads = req.connections.coerceIn(1, 16)
        val sessionId = req.id.ifBlank { "dl_${System.currentTimeMillis()}_${cleanName.hashCode()}" }

        val session = DownloadSession(
            id = sessionId,
            originalUrl = req.url.trim(),
            originalFileName = cleanName,
            refreshSourceKey = req.refreshSourceKey.trim(),
            title = req.title,
            activeFileName = cleanName,
            targetDir = req.targetDir,
            targetMultiBootPath = req.targetMultiBootPath.trim(),
            connections = clampedThreads,
            autoMount = req.autoMount,
            autoVerifySha256 = req.autoVerifySha256,
            expectedSha256 = req.expectedSha256.trim().lowercase(),
            onComplete = onComplete,
            onError = onError,
            onLog = onLog
        )
        val token = TransferToken()
        session.token = token
        session.snapshot = TurboDownloadState(
            id = session.id,
            title = session.title,
            fileName = cleanName,
            url = session.originalUrl,
            targetDir = session.targetDir,
            targetMultiBootPath = session.targetMultiBootPath,
            totalBytes = req.approxBytes,
            activeThreads = clampedThreads,
            statusText = "Probing server...",
            refreshSourceKey = session.refreshSourceKey
        )

        synchronized(sessionsLock) {
            // Avoid clobbering an identical session already running
            if (activeSessions.values.any { matchesSession(it, cleanName, session.originalUrl, session.refreshSourceKey) }) {
                return
            }
            activeSessions[session.id] = session
        }
        // Remove any matching entry from the waiting queue so it never runs twice
        synchronized(queueLock) {
            val filtered = _queue.value.filterNot {
                isSameDownloadIdentity(it.fileName, it.url, it.refreshSourceKey, cleanName, session.originalUrl, session.refreshSourceKey)
            }
            if (filtered.size != _queue.value.size) {
                _queue.value = filtered
                persistQueue(ctx)
            }
        }
        publishStates()
        syncServiceAndGuard(ctx)

        token.job = scope.launch {
            try {
                val normalized = normalizeDownloadUrl(session.originalUrl)
                logDl("Starting download: ${session.title} ($normalized)", sessionLog = session.onLog)
                val (resolvedUrl, dynamicSha, dynamicName) = resolveDynamicApiUrl(normalized, session.onLog)
                if (!dynamicSha.isNullOrBlank() && session.expectedSha256.isBlank()) {
                    session.expectedSha256 = dynamicSha.lowercase()
                }
                var activeName = cleanName
                if (!dynamicName.isNullOrBlank() && (cleanName.startsWith("pop-os_latest", true) || cleanName.startsWith("tails-amd64-latest", true))) {
                    val safeDynamic = sanitizeDownloadFileName(dynamicName, cleanName)
                    val collides = synchronized(sessionsLock) {
                        activeSessions.values.any { it !== session && it.activeFileName.equals(safeDynamic, ignoreCase = true) }
                    }
                    if (collides) {
                        throw IllegalStateException("Another active download is already saving $safeDynamic.")
                    }
                    activeName = safeDynamic
                    session.activeFileName = safeDynamic
                    updateSessionState(session) { it.copy(fileName = safeDynamic) }
                }
                val probe = probeServer(resolvedUrl, token, session.onLog)
                if (probe.isHtmlPage) {
                    val isMsLink = resolvedUrl.contains("microsoft.com", true) || resolvedUrl.contains("software-static", true)
                    val hint = if (isMsLink) "Disable VPN or switch networks and retry, or tap Copy Link." else "Check Activity Log for the resolved URL or try another mirror."
                    val msg = "Server returned a web page (HTTP ${probe.httpCode}, ${probe.contentType.ifBlank { "text/html" }}) instead of an ISO file. $hint"
                    logDl("HTML rejection at ${probe.finalUrl} (HTTP ${probe.httpCode}, ${probe.contentType})", isError = true, sessionLog = session.onLog)
                    throw IllegalStateException(msg)
                }
                session.cachedUserAgent = probe.negotiatedUserAgent
                val total = if (probe.totalBytes > 0L) probe.totalBytes else req.approxBytes
                val useThreads = if (probe.acceptsRanges && probe.totalBytes >= 4L * 1024L * 1024L) clampedThreads else 1
                session.cachedFinalUrl = probe.finalUrl
                session.cachedTotalBytes = probe.totalBytes
                if (session.expectedSha256.isBlank() && session.autoVerifySha256) {
                    val siblingSha = probeSiblingSha256Sidecar(probe.finalUrl, activeName)
                    if (!siblingSha.isNullOrBlank()) {
                        session.expectedSha256 = siblingSha
                        logDl("Auto-discovered sibling SHA-256 sidecar: ${siblingSha.take(16)}…", sessionLog = session.onLog)
                    }
                }
                logDl("Resolved stream: ${probe.finalUrl} (${UsbGadgetEngine.formatBytes(total)}, range=${probe.acceptsRanges}, ${useThreads}x)", sessionLog = session.onLog)

                val dlDir = stagingDir(ctx)
                val tmpFile = File(dlDir, "$activeName.part")
                val metaFile = File(dlDir, "$activeName.part.pbmeta")
                if (tmpFile.exists()) tmpFile.delete()
                if (metaFile.exists()) metaFile.delete()
                if (total > 0L) {
                    val freeStage = UsbGadgetEngine.getFreeSpaceBytes(dlDir.absolutePath)
                    val neededStage = total + (128L * 1024L * 1024L)
                    if (freeStage in 1L until neededStage) {
                        throw IllegalStateException("Not enough free phone storage (${UsbGadgetEngine.formatBytes(freeStage)} free). Need at least ${UsbGadgetEngine.formatBytes(neededStage)} for $activeName.")
                    }
                    val resolvedTarget = UsbGadgetEngine.resolveDirectPath(session.targetDir)
                    val freeTarget = UsbGadgetEngine.getFreeSpaceBytes(resolvedTarget)
                    if (freeTarget > 0L && freeTarget < neededStage) {
                        throw IllegalStateException("Not enough free space in destination (${UsbGadgetEngine.formatBytes(freeTarget)} free). Need at least ${UsbGadgetEngine.formatBytes(neededStage)} for $activeName.")
                    }
                }
                session.stagingFile = tmpFile
                session.sidecarFile = metaFile

                synchronized(session.chunkLock) { session.activeChunkRanges.clear() }
                if (useThreads > 1 && probe.totalBytes > 0L) {
                    RandomAccessFile(tmpFile, "rw").use { it.setLength(probe.totalBytes) }
                    session.chunkStarts = LongArray(useThreads)
                    session.chunkEnds = LongArray(useThreads)
                    val initCursors = AtomicLongArray(useThreads)
                    val slice = probe.totalBytes / useThreads
                    for (i in 0 until useThreads) {
                        val s = i * slice
                        val e = if (i == useThreads - 1) probe.totalBytes - 1L else (s + slice - 1L)
                        session.chunkStarts[i] = s
                        session.chunkEnds[i] = e
                        initCursors.set(i, s)
                    }
                    session.chunkCursors = initCursors
                    initActiveChunkRangesFromArrays(session)
                } else {
                    session.chunkStarts = longArrayOf(0L)
                    session.chunkEnds = longArrayOf(if (probe.totalBytes > 0L) probe.totalBytes - 1L else -1L)
                    session.chunkCursors = AtomicLongArray(longArrayOf(0L))
                }

                updateSessionState(session) {
                    it.copy(
                        totalBytes = total,
                        activeThreads = useThreads,
                        supportsRange = probe.acceptsRanges,
                        statusText = if (useThreads > 1) "$useThreads connections · Resumable" else "Single-stream download"
                    )
                }
                saveSidecarMeta(session)

                if (policyPauseOnCellular && !isWifiConnected(ctx) && probe.acceptsRanges) {
                    logDl("Cellular active with Wi-Fi Only Guard enabled — pausing until Wi-Fi connects", sessionLog = session.onLog)
                    pauseSessionInternal(session, "Paused · Waiting for Wi-Fi", autoForWifi = true)
                    return@launch
                }

                runDownloadWorkers(ctx, session, token, useThreads, probe.acceptsRanges)
            } catch (_: CancellationException) {
                // Handled by pause() or cancel()
            } catch (e: Exception) {
                if (session.token !== token || token.isStopped()) return@launch
                saveSidecarMeta(session)
                removeSession(session)
                logDl("Download failed (${session.title}): ${e.message ?: "Network error"}", isError = true, sessionLog = session.onLog)
                session.onError("Download failed (${session.activeFileName}): ${e.message ?: "Network error"}")
                drainQueueIfSlotsAvailable(ctx)
            }
        }
    }

    private fun removeSession(session: DownloadSession) {
        synchronized(sessionsLock) {
            if (activeSessions[session.id] === session) {
                activeSessions.remove(session.id)
            }
        }
        publishStates()
    }

    internal fun parseValidatedSidecarChunks(obj: JSONObject): Triple<LongArray, LongArray, LongArray>? {
        val sArr = obj.optJSONArray("chunkStarts") ?: return null
        val eArr = obj.optJSONArray("chunkEnds") ?: return null
        val cArr = obj.optJSONArray("chunkCursors") ?: return null
        val n = sArr.length()
        if (n !in 1..MAX_WORK_STEAL_CHUNKS || eArr.length() != n || cArr.length() != n) return null
        val starts = LongArray(n)
        val ends = LongArray(n)
        val cursors = LongArray(n)
        for (i in 0 until n) {
            val st = sArr.optLong(i, -1L)
            val en = eArr.optLong(i, -1L)
            if (st < 0L || en < st) return null
            starts[i] = st
            ends[i] = en
            cursors[i] = cArr.optLong(i, st).coerceIn(st, en + 1L)
        }
        if (n > 1) {
            val sortedIdx = (0 until n).sortedBy { starts[it] }
            if (starts[sortedIdx.first()] != 0L) return null
            for (k in 1 until sortedIdx.size) {
                val prev = sortedIdx[k - 1]
                val cur = sortedIdx[k]
                if (starts[cur] != ends[prev] + 1L) return null
            }
        }
        return Triple(starts, ends, cursors)
    }

    fun resumeFromSidecar(
        context: Context,
        pending: PendingResumableDownload,
        autoVerifySha256: Boolean,
        onComplete: (DownloadCompletionEvent) -> Unit,
        onError: (String) -> Unit,
        onLog: (LogEntry) -> Unit = {}
    ) {
        val appCtx = context.applicationContext
        cachedContext = appCtx
        globalOnComplete = onComplete
        globalOnError = onError
        globalOnLog = onLog

        val metaFile = File(pending.metaFilePath)
        val partFile = File(pending.partFilePath)
        if (!metaFile.exists() || !partFile.exists()) {
            onError("Resumable session files are no longer available.")
            return
        }
        val obj = runCatching { JSONObject(metaFile.readText(Charsets.UTF_8)) }.getOrNull()
        if (obj == null) {
            onError("Corrupted resume metadata.")
            return
        }

        val validated = parseValidatedSidecarChunks(obj)
        if (validated == null) {
            onError("Incomplete or corrupted resume metadata.")
            return
        }
        val (parsedStarts, parsedEnds, parsedCursors) = validated
        val n = parsedStarts.size

        val candidateUrlCheck = obj.optString("finalUrl", pending.url).ifBlank { pending.url }.trim()
        if (!ShellSafety.isValidHttpUrl(candidateUrlCheck)) {
            onError("Resumable session has an invalid download URL.")
            return
        }

        val dupActive = synchronized(sessionsLock) {
            activeSessions.values.any { matchesSession(it, pending.fileName, pending.url, pending.refreshSourceKey) }
        }
        if (dupActive) {
            onError("${pending.fileName} is already active.")
            return
        }

        val sessionId = "res_${System.currentTimeMillis()}_${pending.fileName.hashCode()}"
        val session = DownloadSession(
            id = sessionId,
            originalUrl = pending.url,
            originalFileName = pending.fileName,
            refreshSourceKey = obj.optString("refreshSourceKey", pending.refreshSourceKey),
            title = pending.title,
            activeFileName = pending.fileName,
            targetDir = pending.targetDir,
            targetMultiBootPath = obj.optString("targetMultiBootPath", pending.targetMultiBootPath),
            connections = n,
            autoMount = obj.optBoolean("autoMount", pending.autoMount),
            autoVerifySha256 = autoVerifySha256,
            expectedSha256 = obj.optString("expectedSha256", pending.expectedSha256),
            onComplete = onComplete,
            onError = onError,
            onLog = onLog
        )
        val token = TransferToken()
        session.token = token
        session.chunkStarts = parsedStarts
        session.chunkEnds = parsedEnds
        session.chunkCursors = AtomicLongArray(parsedCursors)
        session.stagingFile = partFile
        session.sidecarFile = metaFile
        session.cachedFinalUrl = candidateUrlCheck
        session.cachedTotalBytes = obj.optLong("totalBytes", pending.totalBytes)
        session.cachedUserAgent = BROWSER_UA

        val done = (0 until n).sumOf { i -> (session.chunkCursors.get(i) - session.chunkStarts[i]).coerceAtLeast(0L) }
        session.snapshot = TurboDownloadState(
            id = session.id,
            title = pending.title,
            fileName = pending.fileName,
            url = pending.url,
            targetDir = pending.targetDir,
            targetMultiBootPath = session.targetMultiBootPath,
            downloadedBytes = done,
            totalBytes = session.cachedTotalBytes,
            activeThreads = n,
            supportsRange = true,
            isPaused = false,
            statusText = "Resuming · $n connections",
            refreshSourceKey = session.refreshSourceKey
        )

        synchronized(sessionsLock) {
            activeSessions[session.id] = session
        }
        // Strip matching item from queue so it doesn't download twice later
        synchronized(queueLock) {
            val filtered = _queue.value.filterNot {
                isSameDownloadIdentity(it.fileName, it.url, it.refreshSourceKey, pending.fileName, pending.url, session.refreshSourceKey)
            }
            if (filtered.size != _queue.value.size) {
                _queue.value = filtered
                persistQueue(appCtx)
            }
        }
        publishStates()
        if (policyPauseOnCellular && !isWifiConnected(appCtx)) {
            logDl("Cellular active with Wi-Fi Only Guard enabled — pausing resumed download until Wi-Fi connects", sessionLog = session.onLog)
            pauseSessionInternal(session, "Paused · Waiting for Wi-Fi", autoForWifi = true)
            return
        }
        syncServiceAndGuard(appCtx)

        token.job = scope.launch {
            try {
                val candidateUrl = session.cachedFinalUrl.ifBlank { pending.url }
                val reqStartedMs = System.currentTimeMillis()
                var remoteSizeMismatch = false
                val probeOk = runCatching {
                    val probe = probeServer(candidateUrl, token, session.onLog)
                    val sizeOk = session.cachedTotalBytes <= 0L || probe.totalBytes <= 0L || probe.totalBytes == session.cachedTotalBytes
                    if (!sizeOk) remoteSizeMismatch = true
                    if (!probe.isHtmlPage && probe.finalUrl.isNotBlank() && probe.acceptsRanges && sizeOk) {
                        session.cachedFinalUrl = probe.finalUrl
                        session.cachedUserAgent = probe.negotiatedUserAgent
                        true
                    } else false
                }.getOrDefault(false)
                if (!probeOk) {
                    if (session.refreshSourceKey.isNotBlank()) {
                        if (!tryRefreshExpiredUrl(session, candidateUrl, reqStartedMs, token)) {
                            throw IllegalStateException("Download link expired and could not be refreshed. Tap Retry or re-download from the catalog.")
                        }
                    } else if (remoteSizeMismatch) {
                        throw IllegalStateException("Remote file size changed since download was paused; discard and restart to prevent a corrupt ISO.")
                    } else {
                        throw IllegalStateException("Could not verify resumable download link (HTTP error or no Range support). Check connection or retry.")
                    }
                }
                runDownloadWorkers(appCtx, session, token, n, true)
            } catch (_: CancellationException) {
                // Paused or cancelled
            } catch (e: Exception) {
                if (session.token !== token || token.isStopped()) return@launch
                saveSidecarMeta(session)
                removeSession(session)
                session.onError("Resume failed (${session.activeFileName}): ${e.message ?: "Network error"}")
                drainQueueIfSlotsAvailable(appCtx)
            }
        }
    }

    fun pause(id: String? = null) {
        val session = resolveTargetSession(id) ?: return
        pauseSessionInternal(session, "Paused", autoForWifi = false)
    }

    fun pauseAll() {
        val all = synchronized(sessionsLock) { activeSessions.values.toList() }
        all.forEach { pauseSessionInternal(it, "Paused", autoForWifi = false) }
    }

    private fun pauseSessionInternal(session: DownloadSession, reasonText: String, autoForWifi: Boolean) {
        val cur = session.snapshot ?: return
        if (!cur.supportsRange || cur.isPaused || cur.isVerifying || cur.isInjectingMultiBoot) return
        session.autoPausedForWifiFlag.set(autoForWifi)
        val tok = session.token
        tok.paused.set(true)
        tok.job?.cancel()
        tok.job = null
        tok.abortConnectionsAsync()
        saveSidecarMeta(session)
        val pausedChunks = cur.chunks.map { ch ->
            if (ch.status == "Done") ch else ch.copy(status = "Paused", speedBytesPerSec = 0L)
        }
        updateSessionState(session) {
            it.copy(
                isPaused = true,
                speedBytesPerSec = 0L,
                etaSeconds = -1L,
                statusText = reasonText,
                chunks = pausedChunks
            )
        }
        cachedContext?.let { syncServiceAndGuard(it) }
    }

    fun resume(id: String? = null) {
        val session = resolveTargetSession(id) ?: return
        val cur = session.snapshot ?: return
        if (!cur.isPaused) return
        val ctx = cachedContext
        if (policyPauseOnCellular && !isWifiConnected(ctx)) {
            session.autoPausedForWifiFlag.set(true)
            updateSessionState(session) { it.copy(statusText = "Paused · Waiting for Wi-Fi") }
            return
        }
        session.autoPausedForWifiFlag.set(false)
        val prevTok = session.token
        prevTok.paused.set(true)
        prevTok.job?.cancel()
        prevTok.abortConnectionsAsync()
        val token = TransferToken()
        session.token = token
        updateSessionState(session) { it.copy(isPaused = false, statusText = "Resuming · ${cur.activeThreads} connections") }
        if (ctx == null) return
        syncServiceAndGuard(ctx)
        token.job = scope.launch {
            try {
                if (session.refreshSourceKey.isNotBlank()) {
                    val reqStartedMs = System.currentTimeMillis()
                    val stillAlive = runCatching {
                        val p = probeServer(session.cachedFinalUrl, token, session.onLog)
                        val rangeOk = !cur.supportsRange || p.acceptsRanges
                        val sizeOk = session.cachedTotalBytes <= 0L || p.totalBytes <= 0L || p.totalBytes == session.cachedTotalBytes
                        if (!p.isHtmlPage && p.httpCode in 200..299 && rangeOk && sizeOk) {
                            session.cachedFinalUrl = p.finalUrl
                            session.cachedUserAgent = p.negotiatedUserAgent
                            true
                        } else false
                    }.getOrDefault(false)
                    if (!stillAlive) {
                        if (!tryRefreshExpiredUrl(session, session.cachedFinalUrl, reqStartedMs, token)) {
                            throw IllegalStateException("Download link expired while paused and could not be refreshed.")
                        }
                    }
                }
                runDownloadWorkers(ctx, session, token, cur.activeThreads, cur.supportsRange)
            } catch (_: CancellationException) {
                // Paused or cancelled
            } catch (e: Exception) {
                if (session.token !== token || token.isStopped()) return@launch
                saveSidecarMeta(session)
                removeSession(session)
                session.onError("Resume failed (${session.activeFileName}): ${e.message ?: "Network error"}")
                drainQueueIfSlotsAvailable(ctx)
            }
        }
    }

    fun resumeAll() {
        val pausedIds = synchronized(sessionsLock) {
            activeSessions.values.filter { it.snapshot?.isPaused == true }.map { it.id }
        }
        pausedIds.forEach { resume(it) }
    }

    fun updateAutoMount(value: Boolean, id: String? = null) {
        val targets = synchronized(sessionsLock) {
            if (!id.isNullOrBlank()) listOfNotNull(activeSessions[id]) else activeSessions.values.toList()
        }
        targets.forEach {
            it.autoMount = value
            saveSidecarMeta(it)
        }
    }

    fun cancel(id: String, deleteTemp: Boolean = true, advanceQueue: Boolean = true) {
        val session = synchronized(sessionsLock) { activeSessions.remove(id) } ?: return
        stopAndCleanSession(session, deleteTemp)
        publishStates()
        val ctx = cachedContext
        if (ctx != null) {
            if (advanceQueue) {
                drainQueueIfSlotsAvailable(ctx)
            } else {
                syncServiceAndGuard(ctx)
            }
        }
    }

    fun cancel(deleteTemp: Boolean = true) {
        val target = resolveTargetSession(null) ?: run {
            cachedContext?.let { syncServiceAndGuard(it) }
            return
        }
        cancel(target.id, deleteTemp = deleteTemp, advanceQueue = true)
    }

    fun cancelAll(deleteTemp: Boolean = true) {
        val all = synchronized(sessionsLock) {
            val copy = activeSessions.values.toList()
            activeSessions.clear()
            copy
        }
        all.forEach { stopAndCleanSession(it, deleteTemp) }
        publishStates()
        cachedContext?.let { syncServiceAndGuard(it) }
    }

    private fun stopAndCleanSession(session: DownloadSession, deleteTemp: Boolean) {
        session.autoPausedForWifiFlag.set(false)
        val tok = session.token
        tok.cancelled.set(true)
        tok.paused.set(false)
        tok.job?.cancel()
        tok.job = null
        tok.abortConnectionsAsync()
        synchronized(session.chunkLock) { session.activeChunkRanges.clear() }
        if (deleteTemp) {
            runCatching { session.stagingFile?.delete() }
            runCatching { session.sidecarFile?.delete() }
            session.stagingFile = null
            session.sidecarFile = null
        }
    }

    private suspend fun runDownloadWorkers(ctx: Context, session: DownloadSession, token: TransferToken, threadCount: Int, useRanges: Boolean) {
        val tmpFile = session.stagingFile ?: throw IllegalStateException("Missing staging file")
        if (useRanges && session.cachedTotalBytes > 0L) {
            initActiveChunkRangesFromArrays(session)
        } else {
            synchronized(session.chunkLock) { session.activeChunkRanges.clear() }
        }
        val initialDone = if (session.activeChunkRanges.isNotEmpty()) {
            session.activeChunkRanges.sumOf { (it.cursor.get() - it.start).coerceAtLeast(0L) }
        } else 0L
        val totalDownloaded = AtomicLong(initialDone)
        session.downloadStartedAtMs = System.currentTimeMillis()

        val meterJob = scope.launch {
            var lastBytes = totalDownloaded.get()
            var lastTime = System.currentTimeMillis()
            var smoothedSpeed = 0.0
            var peakSpeed = 0L
            val speedBuf = ArrayDeque<Long>(26)
            val prevChunkCursors = HashMap<Int, Long>()
            var tickCounter = 0
            while (isActive && !token.isStopped()) {
                delay(400L)
                tickCounter++
                val now = System.currentTimeMillis()
                val curBytes = totalDownloaded.get()
                val dt = (now - lastTime).coerceAtLeast(1L)
                val instant = ((curBytes - lastBytes).coerceAtLeast(0L) * 1000.0) / dt.toDouble()
                smoothedSpeed = if (smoothedSpeed == 0.0) instant else (smoothedSpeed * 0.72 + instant * 0.28)
                lastBytes = curBytes
                lastTime = now

                val curState = session.snapshot ?: break
                val speed = smoothedSpeed.toLong()
                if (speed > peakSpeed) peakSpeed = speed
                if (speedBuf.size >= 24) speedBuf.removeFirst()
                speedBuf.addLast(speed)

                val elapsedSec = ((now - session.downloadStartedAtMs) / 1000L).coerceAtLeast(1L)
                val sessionBytes = (curBytes - initialDone).coerceAtLeast(0L)
                val avgSpeed = sessionBytes / elapsedSec
                val etaBasis = if (speed > 1024L) speed else avgSpeed
                val remaining = (curState.totalBytes - curBytes).coerceAtLeast(0L)
                val eta = if (etaBasis > 1024L && curState.totalBytes > 0L) remaining / etaBasis else -1L

                val chunkSnaps = session.activeChunkRanges.sortedBy { it.start }.map { r ->
                    val endVal = r.end.get()
                    val curVal = r.cursor.get().coerceAtMost(endVal + 1L)
                    val prevC = prevChunkCursors.put(r.index, curVal) ?: curVal
                    val cSpd = ((curVal - prevC).coerceAtLeast(0L) * 1000L) / dt
                    r.speedBps = cSpd
                    val cTotal = (endVal - r.start + 1L).coerceAtLeast(0L)
                    val cDone = (curVal - r.start).coerceIn(0L, cTotal)
                    DownloadChunkInfo(
                        index = r.index,
                        startByte = r.start,
                        endByte = endVal,
                        downloadedBytes = cDone,
                        totalBytes = cTotal,
                        speedBytesPerSec = cSpd,
                        status = if (cDone >= cTotal && cTotal > 0L) "Done" else r.status
                    )
                }
                val liveActiveCount = chunkSnaps.count { it.status == "Active" || it.status == "Retrying" }.coerceAtLeast(if (curState.isPaused) 0 else 1)

                updateSessionState(session) {
                    it.copy(
                        downloadedBytes = curBytes,
                        speedBytesPerSec = speed,
                        peakSpeedBytesPerSec = peakSpeed,
                        avgSpeedBytesPerSec = avgSpeed,
                        elapsedSeconds = elapsedSec,
                        etaSeconds = eta,
                        activeThreads = if (chunkSnaps.isNotEmpty()) liveActiveCount else it.activeThreads,
                        finalHost = extractHostLabel(session.cachedFinalUrl.ifBlank { it.url }),
                        expectedSha256 = session.expectedSha256,
                        speedHistory = speedBuf.toList(),
                        chunks = chunkSnaps
                    )
                }
                if (tickCounter % 5 == 0) {
                    saveSidecarMeta(session)
                }
            }
        }

        try {
            if (useRanges && session.activeChunkRanges.isNotEmpty() && session.cachedTotalBytes > 0L) {
                val initialSnapshot = session.activeChunkRanges.toList()
                coroutineScope {
                    initialSnapshot.map { range ->
                        async(Dispatchers.IO) {
                            var currentRange: MutableChunkRange? = range
                            while (currentRange != null && !token.isStopped()) {
                                downloadChunkRangeWithRetries(session, token, tmpFile, currentRange, totalDownloaded)
                                if (token.isStopped()) break
                                currentRange.status = "Done"
                                currentRange = tryStealTailChunk(session)
                            }
                        }
                    }.awaitAll()
                }
            } else {
                downloadSingleStream(session, token, tmpFile, totalDownloaded)
            }
        } finally {
            meterJob.cancel()
        }

        if (token.isStopped() || session.token !== token) return
        val finalState = session.snapshot ?: return
        updateSessionState(session) {
            it.copy(
                downloadedBytes = it.totalBytes.coerceAtLeast(totalDownloaded.get()),
                speedBytesPerSec = 0L,
                etaSeconds = 0L,
                statusText = "Saving to ${UsbGadgetEngine.friendlyFolderName(it.targetDir)}..."
            )
        }

        val targetDir = UsbGadgetEngine.resolveDirectPath(finalState.targetDir).trimEnd('/')
        val expectedBytes = tmpFile.length()
        if (expectedBytes <= 0L) {
            throw IllegalStateException("Downloaded staging file is missing or empty.")
        }
        var destName = finalState.fileName
        var finalDest = "$targetDir/$destName"
        if (UsbGadgetEngine.getStatus().mountedLunFor(finalDest) != null) {
            val stem = destName.substringBeforeLast('.')
            val ext = if (destName.contains('.')) ".${destName.substringAfterLast('.')}" else ""
            destName = "${stem}_new_${System.currentTimeMillis() % 10000}$ext"
            finalDest = "$targetDir/$destName"
            logDl("Target file is currently mounted to PC; saving download safely as $destName", sessionLog = session.onLog)
        }
        val qSrc = "'${tmpFile.absolutePath.replace("'", "'\\''")}'"
        val qDir = "'${targetDir.replace("'", "'\\''")}'"
        val qDst = "'${finalDest.replace("'", "'\\''")}'"

        val movedViaRoot = runCatching {
            val mvRes = Shell.cmd("mkdir -p $qDir && mv -f $qSrc $qDst").exec()
            if (!mvRes.isSuccess) return@runCatching false
            val dlSz = Shell.cmd("stat -c '%s' $qDst 2>/dev/null || echo 0").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
            if (dlSz != expectedBytes) {
                Shell.cmd("rm -f $qDst 2>/dev/null || true").exec()
                return@runCatching false
            }
            true
        }.getOrDefault(false)

        val savedPath = if (movedViaRoot) {
            UsbGadgetEngine.fixUserStoragePermissions(ctx, targetDir, isDir = true)
            UsbGadgetEngine.fixUserStoragePermissions(ctx, finalDest, isDir = false)
            UsbGadgetEngine.syncMediaStoreFileSize(ctx, finalDest, expectedBytes)
            finalDest
        } else {
            val fallback = File(targetDir.replaceFirst("/data/media/0", "/storage/emulated/0"), destName)
            val fallbackOk = runCatching {
                fallback.parentFile?.mkdirs()
                tmpFile.copyTo(fallback, overwrite = true)
                if (fallback.length() != expectedBytes) {
                    fallback.delete()
                    return@runCatching false
                }
                tmpFile.delete()
                UsbGadgetEngine.fixUserStoragePermissions(ctx, finalDest, isDir = false)
                UsbGadgetEngine.syncMediaStoreFileSize(ctx, finalDest, expectedBytes)
                true
            }.getOrDefault(false)
            if (!fallbackOk) {
                throw IllegalStateException("Could not save $destName to ${UsbGadgetEngine.friendlyFolderName(finalState.targetDir)} (check free space & folder permissions).")
            }
            finalDest
        }

        IsoInspector.invalidate(savedPath)
        runCatching { session.sidecarFile?.delete() }
        session.stagingFile = null; session.sidecarFile = null
        var effectiveSavedPath = savedPath; var effectiveFileName = destName
        if (effectiveFileName.endsWith(".iso.zip", true) || effectiveFileName.endsWith(".img.zip", true)) {
            updateSessionState(session) { it.copy(statusText = "Extracting ISO from zip archive...") }
            extractImageFromZipArchive(ctx, effectiveSavedPath, targetDir, session.onLog)?.let {
                effectiveSavedPath = it
                effectiveFileName = it.substringAfterLast('/')
                logDl("Auto-extracted archive -> $effectiveFileName", sessionLog = session.onLog)
            }
        }

        var computedHash: String? = null
        var checksumStatus = ChecksumVerifyStatus.NONE
        if (session.autoVerifySha256 || session.expectedSha256.isNotBlank()) {
            updateSessionState(session) {
                it.copy(
                    downloadedBytes = it.totalBytes.coerceAtLeast(totalDownloaded.get()),
                    isVerifying = true,
                    statusText = "Verifying SHA-256 checksum..."
                )
            }
            computedHash = UsbGadgetEngine.computeSha256(effectiveSavedPath)?.trim()?.lowercase()
            checksumStatus = when {
                computedHash == null -> ChecksumVerifyStatus.NONE
                session.expectedSha256.isNotBlank() && computedHash.equals(session.expectedSha256, ignoreCase = true) ->
                    ChecksumVerifyStatus.VERIFIED_MATCH
                session.expectedSha256.isNotBlank() ->
                    ChecksumVerifyStatus.MISMATCH
                else -> ChecksumVerifyStatus.COMPUTED_ONLY
            }
        }

        var injectedMultiBoot: String? = null
        if (session.targetMultiBootPath.isNotBlank() && checksumStatus != ChecksumVerifyStatus.MISMATCH) {
            val mbPath = UsbGadgetEngine.resolveDirectPath(session.targetMultiBootPath)
            val statusNow = UsbGadgetEngine.getStatus()
            val mbMounted = statusNow.mountedLunFor(mbPath) != null
            if (!mbMounted) {
                val mbName = mbPath.substringAfterLast('/')
                updateSessionState(session) {
                    it.copy(
                        isVerifying = false,
                        isInjectingMultiBoot = true,
                        statusText = "Moving ISO into $mbName..."
                    )
                }
                val addRes = VentoyImageBuilder.addIsoToVentoy(
                    context = ctx,
                    ventoyImgPath = mbPath,
                    sourceIsoPath = effectiveSavedPath,
                    moveFile = true,
                    onProgress = { p ->
                        updateSessionState(session) { it.copy(statusText = p.detail.ifBlank { p.stage }) }
                    }
                )
                if (addRes.success) {
                    injectedMultiBoot = mbPath
                } else {
                    logDl("Multi-Boot auto-inject failed: ${addRes.userMessage}", isError = true, sessionLog = session.onLog)
                }
            }
        }

        val completion = DownloadCompletionEvent(
            title = finalState.title,
            fileName = effectiveFileName,
            savedPath = effectiveSavedPath,
            injectedMultiBootPath = injectedMultiBoot,
            computedSha256 = computedHash,
            expectedSha256 = session.expectedSha256.ifBlank { null },
            checksumStatus = checksumStatus,
            autoMount = session.autoMount
        )
        runCatching {
            DownloadHistoryStore.record(
                ctx,
                DownloadHistoryEntry(
                    id = "${System.currentTimeMillis()}_${effectiveFileName.hashCode()}",
                    timestampMs = System.currentTimeMillis(),
                    title = finalState.title,
                    fileName = effectiveFileName,
                    savedPath = effectiveSavedPath,
                    url = finalState.url,
                    host = finalState.finalHost.ifBlank { extractHostLabel(session.cachedFinalUrl.ifBlank { finalState.url }) },
                    sizeBytes = finalState.totalBytes.coerceAtLeast(totalDownloaded.get()),
                    computedSha256 = computedHash.orEmpty(),
                    expectedSha256 = session.expectedSha256,
                    checksumStatusName = checksumStatus.name,
                    refreshSourceKey = session.refreshSourceKey,
                    isMultiBootInjected = injectedMultiBoot != null
                )
            )
        }
        synchronized(session.chunkLock) { session.activeChunkRanges.clear() }
        _lastCompletion.value = completion
        removeSession(session)

        val notifSub = when {
            injectedMultiBoot != null -> "Added to ${injectedMultiBoot.substringAfterLast('/')}"
            checksumStatus == ChecksumVerifyStatus.VERIFIED_MATCH -> "Verified genuine SHA-256 · Ready to mount"
            checksumStatus == ChecksumVerifyStatus.MISMATCH -> "Warning: SHA-256 checksum mismatch!"
            else -> "Saved to ${UsbGadgetEngine.friendlyFolderName(targetDir)}"
        }
        NotificationHelper.showDownloadComplete(ctx, finalState.title, notifSub)
        session.onComplete(completion)

        drainQueueIfSlotsAvailable(ctx)
    }

    private fun extractImageFromZipArchive(context: Context, zipPath: String, targetDir: String, sessionLog: ((LogEntry) -> Unit)? = null): String? = runCatching {
        val localZip = File(zipPath.replaceFirst("/data/media/0", "/storage/emulated/0"))
        val stagedZip = File(context.cacheDir, "pb_extract_in_${System.nanoTime()}.zip")
        val qZip = ShellSafety.shellQuote(zipPath)
        if (!localZip.canRead()) Shell.cmd("cp -f $qZip ${ShellSafety.shellQuote(stagedZip.absolutePath)} 2>/dev/null").exec()
        val srcFile = if (localZip.canRead()) localZip else stagedZip
        if (!srcFile.exists()) return null
        var extractedName: String? = null
        val outTmp = File(context.cacheDir, "pb_extract_out_${System.nanoTime()}.bin")
        if (outTmp.exists()) outTmp.delete()
        try {
            ZipInputStream(srcFile.inputStream().buffered()).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (!entry.isDirectory) {
                        val rawLeaf = entry.name.replace('\\', '/').substringAfterLast('/')
                        if (rawLeaf.endsWith(".iso", true) || rawLeaf.endsWith(".img", true)) {
                            val reqExt = if (rawLeaf.endsWith(".img", true)) ".img" else ".iso"
                            val safeLeaf = UsbGadgetEngine.sanitizeOutputFileName(rawLeaf, reqExt, "extracted")
                            val entrySize = entry.size
                            if (entrySize > 0L) {
                                val freeCache = UsbGadgetEngine.getFreeSpaceBytes(context.cacheDir.absolutePath)
                                if (freeCache in 1L until (entrySize + (64L * 1024L * 1024L))) {
                                    logDl("Not enough free space (${UsbGadgetEngine.formatBytes(freeCache)}) to extract $safeLeaf (${UsbGadgetEngine.formatBytes(entrySize)})", isError = true, sessionLog = sessionLog)
                                    return null
                                }
                            }
                            val maxZipExtractBytes = 32L * 1024L * 1024L * 1024L
                            var written = 0L
                            val copyBuf = ByteArray(262_144)
                            outTmp.outputStream().buffered().use { out ->
                                while (true) {
                                    val n = zis.read(copyBuf)
                                    if (n <= 0) break
                                    written += n.toLong()
                                    if (written > maxZipExtractBytes) {
                                        outTmp.delete()
                                        throw IllegalStateException("Archive entry exceeds 32 GB safety limit")
                                    }
                                    out.write(copyBuf, 0, n)
                                }
                            }
                            extractedName = safeLeaf
                            break
                        }
                    }
                }
            }
        } finally {
            stagedZip.delete()
        }
        val finalName = extractedName ?: run { outTmp.delete(); return null }
        if (!outTmp.exists() || outTmp.length() <= 0L) {
            outTmp.delete()
            return null
        }
        val expectedOutBytes = outTmp.length()
        val finalOutPath = "${targetDir.trimEnd('/')}/$finalName"
        val qTmp = ShellSafety.shellQuote(outTmp.absolutePath)
        val qDst = ShellSafety.shellQuote(finalOutPath)
        if (Shell.cmd("mv -f $qTmp $qDst").exec().isSuccess) {
            val zSz = Shell.cmd("stat -c '%s' $qDst 2>/dev/null || echo 0").exec().out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
            if (zSz != expectedOutBytes) {
                Shell.cmd("rm -f $qDst 2>/dev/null || true").exec()
                logDl("Extracted image size verification failed ($zSz != $expectedOutBytes); preserved source archive.", isError = true, sessionLog = sessionLog)
                return null
            }
            Shell.cmd("rm -f $qZip 2>/dev/null || true").exec()
            UsbGadgetEngine.fixUserStoragePermissions(context, finalOutPath, false)
            UsbGadgetEngine.syncMediaStoreFileSize(context, finalOutPath, zSz)
            IsoInspector.invalidate(finalOutPath)
            finalOutPath
        } else {
            outTmp.delete()
            null
        }
    }.getOrNull()

    private suspend fun tryRefreshExpiredUrl(
        session: DownloadSession,
        failedUrl: String,
        failedAtMs: Long = System.currentTimeMillis(),
        token: TransferToken = session.token
    ): Boolean {
        val key = session.refreshSourceKey
        val ctx = cachedContext ?: return false
        if (key.isBlank()) return false
        return session.urlRefreshMutex.withLock {
            if (token.isStopped() || session.token !== token) return@withLock false
            if (session.lastUrlRefreshMs >= failedAtMs && session.cachedFinalUrl.isNotBlank()) {
                return@withLock true
            }
            if (session.cachedFinalUrl != failedUrl && (System.currentTimeMillis() - session.lastUrlRefreshMs) < 15_000L) {
                return@withLock true
            }
            logDl("Signed URL expired — refreshing download link ($key)...", sessionLog = session.onLog)
            val res = NtriverCatalog.resolveByRefreshKey(ctx, key)
            if (token.isStopped() || session.token !== token) return@withLock false
            val freshUrl = res.url ?: return@withLock false
            val probe = runCatching { probeServer(freshUrl, token, session.onLog) }.getOrNull() ?: return@withLock false
            if (token.isStopped() || session.token !== token) return@withLock false
            if (probe.isHtmlPage || probe.finalUrl.isBlank()) return@withLock false
            if ((session.chunkStarts.size > 1 || session.snapshot?.supportsRange == true) && !probe.acceptsRanges) {
                logDl("Refreshed URL does not support HTTP byte ranges; refusing to corrupt partial resume.", isError = true, sessionLog = session.onLog)
                return@withLock false
            }
            if (session.cachedTotalBytes > 0L && probe.totalBytes > 0L && probe.totalBytes != session.cachedTotalBytes) {
                logDl("Refreshed URL size mismatch (${probe.totalBytes} != ${session.cachedTotalBytes}); refusing to corrupt partial file.", isError = true, sessionLog = session.onLog)
                return@withLock false
            }
            session.cachedFinalUrl = probe.finalUrl
            session.cachedUserAgent = probe.negotiatedUserAgent
            session.lastUrlRefreshMs = System.currentTimeMillis()
            updateSessionState(session) { it.copy(url = freshUrl) }
            saveSidecarMeta(session)
            logDl("Refreshed signed download URL cleanly.", sessionLog = session.onLog)
            true
        }
    }

    private fun tryStealTailChunk(session: DownloadSession): MutableChunkRange? {
        synchronized(session.chunkLock) {
            if (session.activeChunkRanges.size >= MAX_WORK_STEAL_CHUNKS) return null
            val victim = session.activeChunkRanges
                .filter { it.status == "Active" || it.status == "Retrying" }
                .maxByOrNull { it.end.get() - it.cursor.get() + 1L }
                ?: return null
            val split = computeTailSplitRange(victim.cursor.get(), victim.end.get()) ?: return null
            victim.end.set(split.first)
            val stolen = MutableChunkRange(
                index = session.activeChunkRanges.size,
                start = split.second,
                end = AtomicLong(split.third),
                cursor = AtomicLong(split.second),
                status = "Active"
            )
            session.activeChunkRanges.add(stolen)
            logDl("Split tail of chunk #${victim.index + 1} -> spawned helper #${stolen.index + 1}", sessionLog = session.onLog)
            return stolen
        }
    }

    private suspend fun downloadChunkRangeWithRetries(
        session: DownloadSession,
        token: TransferToken,
        file: File,
        range: MutableChunkRange,
        totalCounter: AtomicLong
    ) {
        val idx = range.index
        var attempt = 0
        var refreshCount = 0
        val buf = ByteArray(262_144)
        while (range.cursor.get() <= range.end.get() && !token.isStopped() && session.token === token) {
            range.status = if (attempt > 0) "Retrying" else "Active"
            val usedUrl = session.cachedFinalUrl
            val reqStartedMs = System.currentTimeMillis()
            var needRefresh = false
            try {
                val startPos = range.cursor.get()
                val reqEnd = range.end.get()
                if (startPos > reqEnd) break
                val conn = openFollowingRedirects(usedUrl, "GET", rangeHeader = "bytes=$startPos-$reqEnd", userAgent = session.cachedUserAgent, token = token)
                try {
                    val code = conn.responseCode
                    if (startPos > 0L && code == 200) {
                        throw IllegalStateException("Server ignored Range header (HTTP 200 at offset $startPos) on chunk $idx")
                    }
                    if (code == 206) {
                        val cr = conn.getHeaderField("Content-Range").orEmpty().trim()
                        val crStart = Regex("^bytes\\s+(\\d+)-").find(cr)?.groupValues?.getOrNull(1)?.toLongOrNull()
                        if (crStart != null && crStart != startPos) {
                            throw IllegalStateException("Server returned mismatched Content-Range ($cr) for offset $startPos on chunk $idx")
                        }
                    }
                    if (code in listOf(401, 403, 404, 410) && session.refreshSourceKey.isNotBlank() && refreshCount < 3) {
                        needRefresh = true
                    } else if (code != 206 && code != 200) {
                        throw IllegalStateException("HTTP $code on chunk $idx")
                    }
                    if (!needRefresh) {
                        RandomAccessFile(file, "rw").use { raf ->
                            raf.seek(startPos)
                            conn.inputStream.use { input ->
                                while (!token.isStopped() && session.token === token) {
                                    if (range.cursor.get() > range.end.get()) break
                                    val read = input.read(buf)
                                    if (read <= 0) break
                                    val toWrite = synchronized(session.chunkLock) {
                                        if (token.isStopped() || session.token !== token) return@synchronized 0
                                        val dynamicEnd = range.end.get()
                                        val cur = range.cursor.get()
                                        val remaining = (dynamicEnd - cur + 1L).coerceAtLeast(0L)
                                        minOf(read.toLong(), remaining).toInt()
                                    }
                                    if (toWrite <= 0) break
                                    raf.write(buf, 0, toWrite)
                                    range.cursor.addAndGet(toWrite.toLong())
                                    totalCounter.addAndGet(toWrite.toLong())
                                    throttleReadBytes(toWrite.toLong())
                                }
                            }
                        }
                    }
                } finally {
                    token.activeConnections.remove(conn)
                    conn.disconnect()
                }
                if (needRefresh) {
                    refreshCount++
                    if (tryRefreshExpiredUrl(session, usedUrl, reqStartedMs, token)) {
                        attempt = 0
                        continue
                    }
                    throw IllegalStateException("Signed download link expired and could not be refreshed on chunk $idx")
                }
                if (range.cursor.get() <= startPos && range.cursor.get() <= range.end.get() && !token.isStopped() && session.token === token) {
                    throw IllegalStateException("Server closed stream with 0 bytes read on chunk $idx")
                }
                attempt = 0
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (token.isStopped() || session.token !== token) return
                if (policyAutoWaitOnDrop && !hasInternetConnectivity(cachedContext)) {
                    range.status = "Waiting"
                    range.speedBps = 0L
                    updateSessionState(session) { it.copy(statusText = "Waiting for network reconnect...") }
                    var waitedMs = 0L
                    while (waitedMs < 120_000L && !token.isStopped() && session.token === token && !hasInternetConnectivity(cachedContext)) {
                        delay(2000L)
                        waitedMs += 2000L
                    }
                    if (token.isStopped() || session.token !== token) return
                    if (hasInternetConnectivity(cachedContext)) {
                        attempt = 0
                        continue
                    }
                }
                attempt++
                range.status = "Retrying"
                if (attempt > 5) throw e
                delay(700L * attempt)
            }
        }
        range.status = if (range.cursor.get() > range.end.get()) "Done" else "Paused"
    }

    private suspend fun downloadSingleStream(session: DownloadSession, token: TransferToken, file: File, totalCounter: AtomicLong) {
        val buf = ByteArray(262_144)
        val conn = openFollowingRedirects(session.cachedFinalUrl, "GET", userAgent = session.cachedUserAgent, token = token)
        var written = 0L
        var expectedLen = -1L
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            expectedLen = conn.contentLengthLong
            if (expectedLen > 0L) {
                updateSessionState(session) { it.copy(totalBytes = expectedLen) }
            }
            RandomAccessFile(file, "rw").use { raf ->
                raf.setLength(0L)
                conn.inputStream.use { input ->
                    while (!token.isStopped() && session.token === token) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        raf.write(buf, 0, read)
                        written += read.toLong()
                        totalCounter.addAndGet(read.toLong())
                        throttleReadBytes(read.toLong())
                    }
                }
            }
        } finally {
            token.activeConnections.remove(conn)
            conn.disconnect()
        }
        if (!token.isStopped() && session.token === token) {
            if (written <= 0L) throw IllegalStateException("Download stream returned 0 bytes")
            if (expectedLen > 0L && written != expectedLen) {
                throw IllegalStateException("Truncated download ($written / $expectedLen bytes)")
            }
        }
    }
}
