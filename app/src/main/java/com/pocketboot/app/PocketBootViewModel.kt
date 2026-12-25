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
import java.util.concurrent.atomic.AtomicInteger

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

    val logs: StateFlow<List<LogEntry>> = AppLog.entries

    private val busyCount = AtomicInteger(0)
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private fun beginBusy() {
        busyCount.incrementAndGet()
        _busy.value = true
    }

    private fun endBusy() {
        if (busyCount.decrementAndGet() <= 0) {
            busyCount.set(0)
            _busy.value = false
        }
    }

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
        AppLog.init(appContext)
        FastIsoDownloader.initQueue(appContext)
        BuildThermalHelper.configureThermal(
            _settings.value.buildThermalProfile,
            _settings.value.autoThermalCooldown
        )
        FastIsoDownloader.configureTransferPolicy(
            _settings.value.pauseDownloadOnCellular,
            _settings.value.autoWaitOnNetworkDrop,
            _settings.value.downloadSpeedLimitMbSec,
            _settings.value.maxConcurrentDownloads
        )
        FastIsoDownloader.registerGlobalCallbacks(
            onComplete = { evt ->
                viewModelScope.launch { handleDownloadCompleted(evt) {} }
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
        refreshAll()
    }

    fun emitFeedback(
        message: String,
        isError: Boolean = false,
        actionLabel: String? = if (isError) "View Log" else null,
        actionKind: FeedbackActionKind = if (isError) FeedbackActionKind.VIEW_LOG else FeedbackActionKind.NONE
    ) {
        if (isError) AppLog.e("ui", message) else AppLog.i("ui", message)
        _statusBannerError.value = if (isError) message else null
        _feedbackEvents.tryEmit(UiFeedbackEvent(message, isError, actionLabel, actionKind))
    }

    fun dismissErrorBanner() {
        _statusBannerError.value = null
    }

    fun appendLog(entry: LogEntry) {
        AppLog.append(entry)
    }

    fun appendLogs(entries: List<LogEntry>) {
        AppLog.appendAll(entries)
    }

    fun mirrorWatchdogLogs(recent: List<LogEntry>) {
        AppLog.mergeUnique(recent)
    }

    fun clearLogs() {
        AppLog.clear()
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
        val keepAdbChanged = updated.keepAdbActive != _settings.value.keepAdbActive
        _settings.value = updated
        prefs.save(updated)
        if (keepAdbChanged) {
            UsbKeepAliveService.updateKeepAdb(appContext, updated.keepAdbActive)
        }
        BuildThermalHelper.configureThermal(updated.buildThermalProfile, updated.autoThermalCooldown)
        FastIsoDownloader.configureTransferPolicy(
            updated.pauseDownloadOnCellular,
            updated.autoWaitOnNetworkDrop,
            updated.downloadSpeedLimitMbSec,
            updated.maxConcurrentDownloads
        )
        if (rescan) {
            refreshJob?.cancel()
            refreshJob = viewModelScope.launch {
                beginBusy()
                try {
                    val st = UsbGadgetEngine.getStatus()
                    _status.value = st
                    _images.value = UsbGadgetEngine.scanImages(updated.scanDirs, updated.pinnedFiles, updated.hiddenFiles)
                    syncKeepAlive(st)
                } finally {
                    endBusy()
                }
            }
        }
    }

    fun refreshAll() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            beginBusy()
            _refreshingDrives.value = true
            try {
                val cur = _settings.value
                val st = UsbGadgetEngine.getStatus()
                _status.value = st
                _images.value = UsbGadgetEngine.scanImages(cur.scanDirs, cur.pinnedFiles, cur.hiddenFiles)
                syncKeepAlive(st, forceRestart = false)
            } finally {
                endBusy()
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
            beginBusy()
            try {
                val cur = _settings.value
                val resolvedMode = chosenMode.resolveForFile(path, cur.fileModes)
                val res = UsbGadgetEngine.mountImage(path, chosenMode, cur, lunIndex)
                appendLogs(res.entries)
                val st = UsbGadgetEngine.getStatus()
                _status.value = st
                if (res.success) {
                    val now = System.currentTimeMillis()
                    val updatedLastMounted = _settings.value.lastMountedTimes.toMutableMap().apply { put(path, now) }
                    val updatedModes = if (rememberMode && chosenMode != MountMode.AUTO) {
                        _settings.value.fileModes.toMutableMap().apply { put(path, resolvedMode.name) }
                    } else _settings.value.fileModes
                    updateSettings(_settings.value.copy(fileModes = updatedModes, lastMountedTimes = updatedLastMounted), rescan = false)
                    syncKeepAlive(st)
                }
                emitFeedback(res.userMessage, !res.success)
            } catch (e: Exception) {
                appendLog(LogEntry("now", "crash-guard", e.message ?: "Mount failed", true))
                emitFeedback("Mount failed: ${e.message}", true)
            } finally {
                endBusy()
            }
        }
    }

    fun mountCombo(combo: DualLunCombo) {
        viewModelScope.launch {
            beginBusy()
            try {
                val res = UsbGadgetEngine.mountDualLunCombo(combo, _settings.value)
                appendLogs(res.entries)
                val st = UsbGadgetEngine.getStatus()
                _status.value = st
                if (res.success) {
                    val now = System.currentTimeMillis()
                    val updatedLastMounted = _settings.value.lastMountedTimes.toMutableMap().apply {
                        put(combo.lun0Path, now)
                        put(combo.lun1Path, now)
                    }
                    updateSettings(_settings.value.copy(lastMountedTimes = updatedLastMounted), rescan = false)
                    syncKeepAlive(st, forceRestart = true)
                }
                emitFeedback(res.userMessage, !res.success)
            } catch (e: Exception) {
                appendLog(LogEntry("now", "crash-guard", e.message ?: "Dual-LUN mount failed", true))
                emitFeedback("Dual-LUN mount failed: ${e.message}", true)
            } finally {
                endBusy()
            }
        }
    }

    fun unmountSlot(lunIndex: Int? = null) {
        refreshJob?.cancel()
        viewModelScope.launch {
            beginBusy()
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
                endBusy()
            }
        }
    }

    fun toggleMountedReadOnly(lunIndex: Int) {
        if (_busy.value) return
        viewModelScope.launch {
            beginBusy()
            try {
                val res = UsbGadgetEngine.remountReadOnlyToggle(lunIndex, _settings.value)
                appendLogs(res.entries)
                val st = UsbGadgetEngine.getStatus()
                _status.value = st
                if (res.success) syncKeepAlive(st, forceRestart = true)
                emitFeedback(res.userMessage, !res.success)
            } finally {
                endBusy()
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
            beginBusy()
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
                endBusy()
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
            beginBusy()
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
                endBusy()
            }
        }
    }

    fun forceReconnectUsb() {
        if (_busy.value) return
        viewModelScope.launch {
            beginBusy()
            try {
                val res = UsbGadgetEngine.forceUsbReconnect(_settings.value.keepAdbActive)
                appendLogs(res.entries)
                _status.value = UsbGadgetEngine.getStatus()
                emitFeedback(res.userMessage, !res.success)
            } finally {
                endBusy()
            }
        }
    }

    fun createBlankDrive(
        dir: String,
        name: String,
        sizeMb: Int,
        filesystem: BlankDriveFilesystem = BlankDriveFilesystem.EXFAT,
        mountNow: Boolean,
        onSheetDismiss: () -> Unit
    ) {
        viewModelScope.launch {
            beginBusy()
            try {
                val cur = _settings.value
                val createRes = UsbGadgetEngine.createBlankImage(dir, name, sizeMb, appContext, filesystem)
                appendLogs(createRes.entries)
                _images.value = UsbGadgetEngine.scanImages(cur.scanDirs, cur.pinnedFiles, cur.hiddenFiles)
                onSheetDismiss()
                if (createRes.success && mountNow && createRes.createdPath != null) {
                    mountPath(createRes.createdPath, MountMode.USB_RW, lunIndex = 0)
                } else {
                    emitFeedback(createRes.userMessage, !createRes.success)
                }
            } finally {
                endBusy()
            }
        }
    }

    fun renameImage(file: ImageFile, newName: String, isMounted: Boolean) {
        viewModelScope.launch {
            beginBusy()
            try {
                val res = UsbGadgetEngine.renameImageFile(file.path, newName, isMounted, appContext)
                appendLogs(res.entries)
                if (res.success && res.createdPath != null) {
                    val newPath = res.createdPath
                    UsbGadgetEngine.fixUserStoragePermissions(appContext, newPath, isDir = false)
                    val cur = _settings.value
                    val oldResolved = UsbGadgetEngine.resolveDirectPath(file.path)
                    val updatedPinned = cur.pinnedFiles.map { if (UsbGadgetEngine.resolveDirectPath(it) == oldResolved) newPath else it }
                    val updatedModes = cur.fileModes
                        .filterKeys { UsbGadgetEngine.resolveDirectPath(it) != oldResolved }
                        .toMutableMap().apply {
                            cur.fileModes.entries.firstOrNull { UsbGadgetEngine.resolveDirectPath(it.key) == oldResolved }
                                ?.value?.let { put(newPath, it) }
                        }
                    val updatedLastMounted = cur.lastMountedTimes
                        .filterKeys { UsbGadgetEngine.resolveDirectPath(it) != oldResolved }
                        .toMutableMap().apply {
                            cur.lastMountedTimes.entries.firstOrNull { UsbGadgetEngine.resolveDirectPath(it.key) == oldResolved }
                                ?.value?.let { put(newPath, it) }
                        }
                    val updatedVerified = cur.verifiedIsoPaths.map {
                        if (UsbGadgetEngine.resolveDirectPath(it) == oldResolved) newPath else it
                    }.distinct()
                    val updatedCombos = cur.dualLunCombos.map { c ->
                        c.copy(
                            lun0Path = if (UsbGadgetEngine.resolveDirectPath(c.lun0Path) == oldResolved) newPath else c.lun0Path,
                            lun1Path = if (UsbGadgetEngine.resolveDirectPath(c.lun1Path) == oldResolved) newPath else c.lun1Path
                        )
                    }
                    val updatedFav = if (UsbGadgetEngine.resolveDirectPath(cur.favoriteQuickMountPath) == oldResolved) newPath else cur.favoriteQuickMountPath
                    val updatedMbTarget = if (UsbGadgetEngine.resolveDirectPath(cur.downloadTargetMultiBootPath) == oldResolved) newPath else cur.downloadTargetMultiBootPath
                    IsoInspector.invalidate(file.path)
                    IsoInspector.invalidate(newPath)
                    updateSettings(
                        cur.copy(
                            pinnedFiles = updatedPinned,
                            fileModes = updatedModes,
                            lastMountedTimes = updatedLastMounted,
                            verifiedIsoPaths = updatedVerified,
                            dualLunCombos = updatedCombos,
                            favoriteQuickMountPath = updatedFav,
                            downloadTargetMultiBootPath = updatedMbTarget
                        ),
                        rescan = true
                    )
                }
                emitFeedback(res.userMessage, !res.success)
            } finally {
                endBusy()
            }
        }
    }

    fun deleteImage(file: ImageFile, delLun: Int?) {
        viewModelScope.launch {
            beginBusy()
            try {
                val res = UsbGadgetEngine.deleteImageFile(file.path, delLun, appContext)
                appendLogs(res.entries)
                if (delLun != null) {
                    val afterStatus = UsbGadgetEngine.getStatus()
                    if (!afterStatus.isAnyMounted) UsbKeepAliveService.stop(appContext)
                }
                val cur = _settings.value
                val delResolved = UsbGadgetEngine.resolveDirectPath(file.path)
                IsoInspector.invalidate(file.path)
                val updated = cur.copy(
                    pinnedFiles = cur.pinnedFiles.filterNot { UsbGadgetEngine.resolveDirectPath(it) == delResolved },
                    hiddenFiles = cur.hiddenFiles.filterNot { UsbGadgetEngine.resolveDirectPath(it) == delResolved },
                    fileModes = cur.fileModes.filterKeys { UsbGadgetEngine.resolveDirectPath(it) != delResolved },
                    lastMountedTimes = cur.lastMountedTimes.filterKeys { UsbGadgetEngine.resolveDirectPath(it) != delResolved },
                    verifiedIsoPaths = cur.verifiedIsoPaths.filterNot { UsbGadgetEngine.resolveDirectPath(it) == delResolved }
                )
                updateSettings(updated, rescan = true)
                emitFeedback(res.userMessage, !res.success)
            } finally {
                endBusy()
            }
        }
    }

    fun handleDownloadCompleted(evt: DownloadCompletionEvent, onAutoMountRedirectHome: () -> Unit) {
        val targetPath = evt.injectedMultiBootPath ?: evt.savedPath
        IsoInspector.invalidate(evt.savedPath)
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
        val req = QueuedDownloadRequest(
            id = "dl_${System.currentTimeMillis()}_${cleanName.hashCode()}",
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
        )
        val outcome = FastIsoDownloader.submitOrEnqueue(
            context = appContext,
            req = req,
            maxConcurrent = cur.maxConcurrentDownloads,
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
        when (outcome) {
            EnqueueOutcome.STARTED -> {
                if (isDownloadsScreenOpen) {
                    emitFeedback("Started (${cur.downloadConnections}x): $cleanName$destLabel")
                } else {
                    emitFeedback(
                        message = "Started (${cur.downloadConnections}x): $cleanName$destLabel",
                        isError = false,
                        actionLabel = "View",
                        actionKind = FeedbackActionKind.OPEN_DOWNLOADS
                    )
                }
            }
            EnqueueOutcome.QUEUED -> {
                emitFeedback(
                    message = "Added $cleanName to download queue (${FastIsoDownloader.runningDownloadCount()}/${cur.maxConcurrentDownloads} active).",
                    isError = false,
                    actionLabel = "Queue",
                    actionKind = FeedbackActionKind.OPEN_DOWNLOADS
                )
            }
            EnqueueOutcome.DUPLICATE_ACTIVE -> {
                emitFeedback("$cleanName is already downloading.")
            }
            EnqueueOutcome.DUPLICATE_QUEUED -> {
                emitFeedback("$cleanName is already in the download queue.")
            }
            EnqueueOutcome.DUPLICATE_RESUMABLE -> {
                emitFeedback(
                    message = "$cleanName has an unfinished download — tap Resume in Transfers.",
                    isError = false,
                    actionLabel = "Open",
                    actionKind = FeedbackActionKind.OPEN_DOWNLOADS
                )
            }
            EnqueueOutcome.DEBOUNCED -> Unit
        }
    }
}
