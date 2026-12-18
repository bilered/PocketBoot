package com.pocketboot.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FeedbackActionKind {
    NONE,
    VIEW_LOG,
    OPEN_DOWNLOADS
}

data class UiFeedbackEvent(
    val message: String,
    val isError: Boolean = false,
    val actionLabel: String? = if (isError) "View Log" else null,
    val actionKind: FeedbackActionKind = if (isError) FeedbackActionKind.VIEW_LOG else FeedbackActionKind.NONE
)

class PocketBootViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val prefs = AppPrefs(appContext)

    private val _settings = MutableStateFlow(prefs.load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _status = MutableStateFlow(GadgetStatus())
    val status: StateFlow<GadgetStatus> = _status.asStateFlow()

    private val _images = MutableStateFlow<List<ImageFile>>(emptyList())
    val images: StateFlow<List<ImageFile>> = _images.asStateFlow()

    private val _isoTypes = MutableStateFlow<Map<String, IsoOsType>>(emptyMap())
    val isoTypes: StateFlow<Map<String, IsoOsType>> = _isoTypes.asStateFlow()

    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _refreshingDrives = MutableStateFlow(false)
    val refreshingDrives: StateFlow<Boolean> = _refreshingDrives.asStateFlow()

    private val _statusBannerError = MutableStateFlow<String?>(null)
    val statusBannerError: StateFlow<String?> = _statusBannerError.asStateFlow()

    private val _drivesFreeBytes = MutableStateFlow(0L)
    val drivesFreeBytes: StateFlow<Long> = _drivesFreeBytes.asStateFlow()

    private val _tempCacheBytes = MutableStateFlow(0L)
    val tempCacheBytes: StateFlow<Long> = _tempCacheBytes.asStateFlow()

    private val _pendingResumablesCount = MutableStateFlow(0)
    val pendingResumablesCount: StateFlow<Int> = _pendingResumablesCount.asStateFlow()

    private val _feedbackEvents = MutableSharedFlow<UiFeedbackEvent>(extraBufferCapacity = 16)
    val feedbackEvents: SharedFlow<UiFeedbackEvent> = _feedbackEvents.asSharedFlow()

    private var refreshJob: Job? = null

    init {
        FastIsoDownloader.initQueue(appContext)
        BuildThermalHelper.configureThermal(
            _settings.value.buildThermalProfile,
            _settings.value.autoThermalCooldown
        )
        FastIsoDownloader.configureTransferPolicy(
            _settings.value.pauseDownloadOnCellular,
            _settings.value.autoWaitOnNetworkDrop,
            _settings.value.downloadSpeedLimitMbSec
        )
        refreshAll()
    }

    fun emitFeedback(
        message: String,
        isError: Boolean = false,
        actionLabel: String? = if (isError) "View Log" else null,
        actionKind: FeedbackActionKind = if (isError) FeedbackActionKind.VIEW_LOG else FeedbackActionKind.NONE
    ) {
        _statusBannerError.value = if (isError) message else null
        _feedbackEvents.tryEmit(UiFeedbackEvent(message, isError, actionLabel, actionKind))
    }

    fun dismissErrorBanner() {
        _statusBannerError.value = null
    }

    fun appendLog(entry: LogEntry) {
        _logs.update { (it + entry).takeLast(400) }
    }

    fun appendLogs(entries: List<LogEntry>) {
        if (entries.isEmpty()) return
        _logs.update { (it + entries).takeLast(400) }
    }

    fun mirrorWatchdogLogs(recent: List<LogEntry>) {
        if (recent.isEmpty()) return
        _logs.update { cur ->
            val toAdd = recent.filter { entry ->
                cur.none { it.timestamp == entry.timestamp && it.message == entry.message }
            }
            if (toAdd.isNotEmpty()) (cur + toAdd).takeLast(400) else cur
        }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    fun markIsoType(path: String, type: IsoOsType) {
        _isoTypes.update { it + (path to type) }
    }

    fun setPendingResumablesCount(count: Int) {
        _pendingResumablesCount.value = count.coerceAtLeast(0)
    }

    fun refreshStorageMetrics() {
        val curSettings = _settings.value
        viewModelScope.launch(Dispatchers.IO) {
            _drivesFreeBytes.value = UsbGadgetEngine.getFreeSpaceBytes(curSettings.defaultDir)
            _tempCacheBytes.value = UsbGadgetEngine.getTempStorageStats(
                appContext,
                curSettings.scanDirs + curSettings.defaultDir
            ).totalBytes
        }
    }

    fun refreshPendingResumablesCount() {
        viewModelScope.launch(Dispatchers.IO) {
            _pendingResumablesCount.value = FastIsoDownloader.scanPendingResumableDownloads(appContext).size
        }
    }

    fun refreshStatusOnly() {
        viewModelScope.launch {
            _status.value = UsbGadgetEngine.getStatus()
        }
    }

    fun rescanImagesOnly() {
        val cur = _settings.value
        viewModelScope.launch {
            _images.value = UsbGadgetEngine.scanImages(cur.scanDirs, cur.pinnedFiles, cur.hiddenFiles)
        }
    }

    fun inspectMissingIsoTypes(list: List<ImageFile>) {
        viewModelScope.launch {
            list.forEach { img ->
                if (!_isoTypes.value.containsKey(img.path)) {
                    val detected = IsoInspector.inspect(appContext, img.path, img.sizeBytes)
                    _isoTypes.update { it + (img.path to detected) }
                }
            }
        }
    }

    private fun syncKeepAlive(st: GadgetStatus, forceRestart: Boolean = false) {
        if (st.isAnyMounted) {
            if (!forceRestart && LinkWatchdogTracker.state.value.serviceActive) return
            val primaryName = st.mountedFile.substringAfterLast('/')
                .ifBlank { st.secondaryMountedFile.substringAfterLast('/') }
            val title = if (st.isMounted && st.isSecondaryMounted) "Dual LUN: $primaryName +1" else "Mounted: $primaryName"
            val sub = "${st.activeProtocolLabel} • Keep-Alive active"
            UsbKeepAliveService.start(appContext, title, sub, _settings.value.keepAdbActive)
        } else {
            UsbKeepAliveService.stop(appContext)
            NotificationHelper.cancel(appContext)
        }
        PocketBootWidgetProvider.requestRefresh(appContext)
    }

    fun updateSettings(updated: AppSettings, rescan: Boolean = true) {
        _settings.value = updated
        prefs.save(updated)
        BuildThermalHelper.configureThermal(updated.buildThermalProfile, updated.autoThermalCooldown)
        FastIsoDownloader.configureTransferPolicy(
            updated.pauseDownloadOnCellular,
            updated.autoWaitOnNetworkDrop,
            updated.downloadSpeedLimitMbSec
        )
        if (rescan) {
            viewModelScope.launch {
                _busy.value = true
                try {
                    val st = UsbGadgetEngine.getStatus()
                    _status.value = st
                    _images.value = UsbGadgetEngine.scanImages(updated.scanDirs, updated.pinnedFiles, updated.hiddenFiles)
                    syncKeepAlive(st)
                } finally {
                    _busy.value = false
                }
            }
        }
    }

    fun refreshAll() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _busy.value = true
            _refreshingDrives.value = true
            try {
                val cur = _settings.value
                val st = UsbGadgetEngine.getStatus()
                _status.value = st
                _images.value = UsbGadgetEngine.scanImages(cur.scanDirs, cur.pinnedFiles, cur.hiddenFiles)
                syncKeepAlive(st, forceRestart = false)
            } finally {
                _busy.value = false
                _refreshingDrives.value = false
            }
        }
    }

    fun addBrowsedFiles(paths: List<String>) {
        val valid = paths.filter {
            IsoInspector.isSupportedDriveFileName(it.substringAfterLast('/'))
        }.distinct()
        if (valid.isEmpty()) {
            emitFeedback("Only .iso, .img, and compressed (.xz/.gz/.zst) images are supported.", true)
            return
        }
        val cur = _settings.value
        val updated = cur.copy(
            pinnedFiles = (cur.pinnedFiles + valid).distinct(),
            hiddenFiles = cur.hiddenFiles - valid.toSet()
        )
        updateSettings(updated, rescan = true)
        val msg = if (valid.size == 1) {
            "Added ${valid.first().substringAfterLast('/')} to Your Drives."
        } else {
            "Added ${valid.size} files to Your Drives."
        }
        emitFeedback(msg)
    }

    fun mountPath(path: String, chosenMode: MountMode, lunIndex: Int = 0, rememberMode: Boolean = false) {
        viewModelScope.launch {
            _busy.value = true
            try {
                val cur = _settings.value
                val resolvedMode = chosenMode.resolveForFile(path, cur.fileModes)
                val res = UsbGadgetEngine.mountImage(path, chosenMode, cur, lunIndex)
                appendLogs(res.entries)
                val st = UsbGadgetEngine.getStatus()
                _status.value = st
                if (res.success) {
                    if (rememberMode && chosenMode != MountMode.AUTO) {
                        val updatedModes = _settings.value.fileModes.toMutableMap().apply { put(path, resolvedMode.name) }
                        updateSettings(_settings.value.copy(fileModes = updatedModes), rescan = false)
                    }
                    syncKeepAlive(st)
                }
                emitFeedback(res.userMessage, !res.success)
            } catch (e: Exception) {
                appendLog(LogEntry("now", "crash-guard", e.message ?: "Mount failed", true))
                emitFeedback("Mount failed: ${e.message}", true)
            } finally {
                _busy.value = false
            }
        }
    }

    fun mountCombo(combo: DualLunCombo) {
        viewModelScope.launch {
            _busy.value = true
            try {
                val res = UsbGadgetEngine.mountDualLunCombo(combo, _settings.value)
                appendLogs(res.entries)
                val st = UsbGadgetEngine.getStatus()
                _status.value = st
                if (res.success) {
                    syncKeepAlive(st, forceRestart = true)
                }
                emitFeedback(res.userMessage, !res.success)
            } catch (e: Exception) {
                appendLog(LogEntry("now", "crash-guard", e.message ?: "Dual-LUN mount failed", true))
                emitFeedback("Dual-LUN mount failed: ${e.message}", true)
            } finally {
                _busy.value = false
            }
        }
    }

    fun unmountSlot(lunIndex: Int? = null) {
        refreshJob?.cancel()
        viewModelScope.launch {
            _busy.value = true
            try {
                if (lunIndex == null) {
                    UsbGadgetEngine.requestAbortWatchdog()
                    UsbKeepAliveService.stop(appContext)
                }
                val res = UsbGadgetEngine.unmountImage(lunIndex)
                appendLogs(res.entries)
                val st = UsbGadgetEngine.getStatus()
                _status.value = st
                syncKeepAlive(st, forceRestart = false)
                emitFeedback(res.userMessage, !res.success)
            } finally {
                _busy.value = false
            }
        }
    }

    fun toggleMountedReadOnly(lunIndex: Int) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                val res = UsbGadgetEngine.remountReadOnlyToggle(lunIndex, _settings.value)
                appendLogs(res.entries)
                val st = UsbGadgetEngine.getStatus()
                _status.value = st
                if (res.success) syncKeepAlive(st, forceRestart = true)
                emitFeedback(res.userMessage, !res.success)
            } finally {
                _busy.value = false
            }
        }
    }

    fun batchHideImages(paths: Set<String>) {
        if (paths.isEmpty()) return
        val cur = _settings.value
        val updated = cur.copy(
            pinnedFiles = cur.pinnedFiles.filterNot { it in paths },
            hiddenFiles = (cur.hiddenFiles + paths).distinct()
        )
        updateSettings(updated, rescan = true)
        emitFeedback("Hidden ${paths.size} file(s) from Drives (kept on phone).")
    }

    fun batchDeleteImages(files: List<ImageFile>) {
        val unmounted = files.filter { _status.value.mountedLunFor(it.path) == null }
        val skipped = files.size - unmounted.size
        if (unmounted.isEmpty()) {
            emitFeedback("Mounted drives cannot be bulk-deleted. Eject them first.", true)
            return
        }
        viewModelScope.launch {
            _busy.value = true
            try {
                var deleted = 0
                val removedPaths = mutableSetOf<String>()
                for (f in unmounted) {
                    val res = UsbGadgetEngine.deleteImageFile(f.path, null, appContext)
                    appendLogs(res.entries)
                    if (res.success) {
                        deleted++
                        removedPaths.add(f.path)
                    }
                }
                val cur = _settings.value
                updateSettings(
                    cur.copy(
                        pinnedFiles = cur.pinnedFiles - removedPaths,
                        hiddenFiles = cur.hiddenFiles - removedPaths
                    ),
                    rescan = true
                )
                val skipNote = if (skipped > 0) " ($skipped mounted skipped)" else ""
                emitFeedback("Deleted $deleted file(s)$skipNote.", deleted == 0)
            } finally {
                _busy.value = false
            }
        }
    }

    fun batchCopyToMultiBoot(files: List<ImageFile>, ventoyPath: String) {
        if (_status.value.mountedLunFor(ventoyPath) != null) {
            emitFeedback("Unmount the Multi-Boot drive before copying ISOs into it.", true)
            return
        }
        val isoFiles = files.filter { it.name.endsWith(".iso", ignoreCase = true) && _status.value.mountedLunFor(it.path) == null }
        if (isoFiles.isEmpty()) {
            emitFeedback("Select unmounted .iso files to copy into Multi-Boot.", true)
            return
        }
        viewModelScope.launch {
            _busy.value = true
            try {
                var ok = 0
                for (iso in isoFiles) {
                    val res = VentoyImageBuilder.addIsoToVentoy(appContext, ventoyPath, iso.path, moveFile = false) {}
                    appendLogs(res.entries)
                    if (res.success) ok++
                }
                refreshAll()
                emitFeedback("Copied $ok/${isoFiles.size} ISO(s) into ${ventoyPath.substringAfterLast('/')}.", ok == 0)
            } finally {
                _busy.value = false
            }
        }
    }

    fun forceReconnectUsb() {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                val res = UsbGadgetEngine.forceUsbReconnect(_settings.value.keepAdbActive)
                appendLogs(res.entries)
                _status.value = UsbGadgetEngine.getStatus()
                emitFeedback(res.userMessage, !res.success)
            } finally {
                _busy.value = false
            }
        }
    }

    fun createBlankDrive(dir: String, name: String, sizeMb: Int, mountNow: Boolean, onSheetDismiss: () -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            try {
                val cur = _settings.value
                val createRes = UsbGadgetEngine.createBlankImage(dir, name, sizeMb, appContext)
                appendLogs(createRes.entries)
                _images.value = UsbGadgetEngine.scanImages(cur.scanDirs, cur.pinnedFiles, cur.hiddenFiles)
                onSheetDismiss()
                if (createRes.success && mountNow && createRes.createdPath != null) {
                    _busy.value = false
                    mountPath(createRes.createdPath, MountMode.USB_RW, lunIndex = 0)
                } else {
                    emitFeedback(createRes.userMessage, !createRes.success)
                }
            } finally {
                _busy.value = false
            }
        }
    }

    fun renameImage(file: ImageFile, newName: String, isMounted: Boolean) {
        viewModelScope.launch {
            _busy.value = true
            try {
                val res = UsbGadgetEngine.renameImageFile(file.path, newName, isMounted, appContext)
                appendLogs(res.entries)
                if (res.success && res.createdPath != null) {
                    val newPath = res.createdPath
                    UsbGadgetEngine.fixUserStoragePermissions(appContext, newPath, isDir = false)
                    val cur = _settings.value
                    val oldResolved = UsbGadgetEngine.resolveDirectPath(file.path)
                    val updatedPinned = cur.pinnedFiles.map { if (UsbGadgetEngine.resolveDirectPath(it) == oldResolved) newPath else it }
                    val updatedModes = cur.fileModes.toMutableMap().apply {
                        remove(file.path)?.let { put(newPath, it) }
                    }
                    val updatedCombos = cur.dualLunCombos.map { c ->
                        c.copy(
                            lun0Path = if (UsbGadgetEngine.resolveDirectPath(c.lun0Path) == oldResolved) newPath else c.lun0Path,
                            lun1Path = if (UsbGadgetEngine.resolveDirectPath(c.lun1Path) == oldResolved) newPath else c.lun1Path
                        )
                    }
                    val updatedFav = if (UsbGadgetEngine.resolveDirectPath(cur.favoriteQuickMountPath) == oldResolved) newPath else cur.favoriteQuickMountPath
                    val updatedMbTarget = if (UsbGadgetEngine.resolveDirectPath(cur.downloadTargetMultiBootPath) == oldResolved) newPath else cur.downloadTargetMultiBootPath
                    updateSettings(
                        cur.copy(
                            pinnedFiles = updatedPinned,
                            fileModes = updatedModes,
                            dualLunCombos = updatedCombos,
                            favoriteQuickMountPath = updatedFav,
                            downloadTargetMultiBootPath = updatedMbTarget
                        ),
                        rescan = true
                    )
                }
                emitFeedback(res.userMessage, !res.success)
            } finally {
                _busy.value = false
            }
        }
    }

    fun deleteImage(file: ImageFile, delLun: Int?) {
        viewModelScope.launch {
            _busy.value = true
            try {
                val res = UsbGadgetEngine.deleteImageFile(file.path, delLun, appContext)
                appendLogs(res.entries)
                if (delLun != null) {
                    val afterStatus = UsbGadgetEngine.getStatus()
                    if (!afterStatus.isAnyMounted) UsbKeepAliveService.stop(appContext)
                }
                val cur = _settings.value
                val updated = cur.copy(
                    pinnedFiles = cur.pinnedFiles - file.path,
                    hiddenFiles = cur.hiddenFiles - file.path
                )
                updateSettings(updated, rescan = true)
                emitFeedback(res.userMessage, !res.success)
            } finally {
                _busy.value = false
            }
        }
    }

    fun handleDownloadCompleted(evt: DownloadCompletionEvent, onAutoMountRedirectHome: () -> Unit) {
        val targetPath = evt.injectedMultiBootPath ?: evt.savedPath
        val cur = _settings.value
        val newVerified = if (evt.checksumStatus == ChecksumVerifyStatus.VERIFIED_MATCH && evt.injectedMultiBootPath == null) {
            (cur.verifiedIsoPaths + evt.savedPath).distinct()
        } else {
            cur.verifiedIsoPaths
        }
        val updated = cur.copy(
            pinnedFiles = (cur.pinnedFiles + targetPath).distinct(),
            hiddenFiles = cur.hiddenFiles - targetPath,
            verifiedIsoPaths = newVerified
        )
        updateSettings(updated, rescan = true)

        if (evt.checksumStatus == ChecksumVerifyStatus.MISMATCH) {
            emitFeedback("Warning: SHA-256 mismatch on ${evt.fileName}!", true)
        } else if (evt.autoMount && _status.value.hasRoot) {
            onAutoMountRedirectHome()
            val mode = if (evt.injectedMultiBootPath != null) MountMode.USB_RW else MountMode.AUTO
            mountPath(targetPath, mode, lunIndex = 0)
        } else if (evt.injectedMultiBootPath != null) {
            emitFeedback("Added ${evt.fileName} directly into ${evt.injectedMultiBootPath.substringAfterLast('/')}.")
        } else {
            val vTag = if (evt.checksumStatus == ChecksumVerifyStatus.VERIFIED_MATCH) " (Verified SHA-256)" else ""
            emitFeedback(
                message = "Downloaded ${evt.fileName}$vTag.",
                isError = false,
                actionLabel = "View",
                actionKind = FeedbackActionKind.OPEN_DOWNLOADS
            )
        }
    }

    fun findDuplicateImage(fileName: String): ImageFile? {
        val cleanName = fileName.trim().ifBlank { return null }
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
        return _images.value.firstOrNull {
            it.name.equals(cleanName, ignoreCase = true) ||
                it.name.equals(fileName.trim(), ignoreCase = true)
        }
    }

    fun startManagedTurboDownload(
        title: String,
        url: String,
        fileName: String,
        approxBytes: Long = 0L,
        expectedSha256: String = "",
        refreshSourceKey: String = "",
        autoMount: Boolean,
        isDownloadsScreenOpen: Boolean,
        onAutoMountRedirectHome: () -> Unit
    ) {
        val cleanUrl = url.trim()
        if (!ShellSafety.isValidHttpUrl(cleanUrl)) {
            emitFeedback("Please enter a valid http:// or https:// download link.", true)
            return
        }
        val cleanName = fileName.trim().ifBlank { "downloaded-image.iso" }
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
        val cur = _settings.value
        val typesMap = _isoTypes.value
        val mbDrives = _images.value.filter {
            (typesMap[it.path] ?: IsoInspector.quickGuessByName(it.name)) == IsoOsType.VENTOY_IMAGE
        }
        val activeMb = cur.downloadTargetMultiBootPath.takeIf { it.isNotBlank() }?.let { t ->
            mbDrives.firstOrNull { UsbGadgetEngine.resolveDirectPath(it.path) == UsbGadgetEngine.resolveDirectPath(t) }
        }
        val existingDl = FastIsoDownloader.state.value
        if (existingDl != null) {
            val queued = FastIsoDownloader.enqueue(
                QueuedDownloadRequest(
                    id = "${System.currentTimeMillis()}_${cleanName.hashCode()}",
                    title = title,
                    url = cleanUrl,
                    fileName = cleanName,
                    targetDir = cur.defaultDir,
                    targetMultiBootPath = activeMb?.path.orEmpty(),
                    approxBytes = approxBytes,
                    expectedSha256 = expectedSha256,
                    refreshSourceKey = refreshSourceKey,
                    connections = cur.downloadConnections,
                    autoMount = autoMount,
                    autoVerifySha256 = cur.autoVerifySha256
                ),
                context = appContext
            )
            if (queued) {
                emitFeedback(
                    message = "Added $cleanName to download queue.",
                    isError = false,
                    actionLabel = "Queue",
                    actionKind = FeedbackActionKind.OPEN_DOWNLOADS
                )
            } else {
                emitFeedback("$cleanName is already in the download queue.")
            }
            return
        }
        FastIsoDownloader.start(
            context = appContext,
            title = title,
            url = cleanUrl,
            fileName = cleanName,
            targetDir = cur.defaultDir,
            targetMultiBootPath = activeMb?.path.orEmpty(),
            approxBytes = approxBytes,
            expectedSha256 = expectedSha256,
            refreshSourceKey = refreshSourceKey,
            connections = cur.downloadConnections,
            autoMount = autoMount,
            autoVerifySha256 = cur.autoVerifySha256,
            onComplete = { evt ->
                viewModelScope.launch { handleDownloadCompleted(evt, onAutoMountRedirectHome) }
            },
            onError = { err ->
                viewModelScope.launch {
                    refreshPendingResumablesCount()
                    emitFeedback(err, true)
                }
            },
            onLog = { entry ->
                viewModelScope.launch { appendLog(entry) }
            }
        )
        val destLabel = if (activeMb != null) " → ${activeMb.name}" else ""
        if (isDownloadsScreenOpen) {
            emitFeedback("Started Turbo (${cur.downloadConnections}x): $cleanName$destLabel")
        } else {
            emitFeedback(
                message = "Started Turbo (${cur.downloadConnections}x): $cleanName$destLabel",
                isError = false,
                actionLabel = "View",
                actionKind = FeedbackActionKind.OPEN_DOWNLOADS
            )
        }
    }
}
