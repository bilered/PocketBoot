package com.pocketboot.app

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class UnmountTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    companion object {
        private val ejectScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    override fun onStartListening() {
        super.onStartListening()
        scope.launch {
            val status = UsbGadgetEngine.getStatus()
            qsTile?.apply {
                if (status.isAnyMounted) {
                    state = Tile.STATE_ACTIVE; label = "Eject USB"
                    subtitle = status.mountedFile.substringAfterLast('/').ifBlank { status.secondaryMountedFile.substringAfterLast('/').ifBlank { "Tap to eject" } }
                } else { state = Tile.STATE_INACTIVE; label = "PocketBoot"; subtitle = "Tap to open" }
                updateTile()
            }
        }
    }

    override fun onClick() {
        super.onClick()
        val appCtx = applicationContext
        scope.launch {
            val status = UsbGadgetEngine.getStatus()
            if (status.isAnyMounted) {
                qsTile?.apply { state = Tile.STATE_INACTIVE; label = "PocketBoot"; subtitle = "Ejecting…"; updateTile() }
                // Run ConfigFS teardown on an app-scoped IO scope so tile unbind/onDestroy cannot interrupt unmount.
                ejectScope.launch {
                    UsbGadgetEngine.requestAbortWatchdog()
                    UsbKeepAliveService.stop(appCtx)
                    val res = UsbGadgetEngine.unmountImage(null)
                    if (res.success) {
                        NotificationHelper.cancel(appCtx)
                    } else {
                        AppLog.w("tile", "Quick Settings eject failed: ${res.userMessage}")
                    }
                    PocketBootWidgetProvider.requestRefresh(appCtx)
                    kotlinx.coroutines.withContext(Dispatchers.Main) {
                        runCatching {
                            val after = UsbGadgetEngine.getStatus()
                            qsTile?.apply {
                                if (after.isAnyMounted) {
                                    state = Tile.STATE_ACTIVE
                                    label = "Eject USB"
                                    subtitle = after.mountedFile.substringAfterLast('/')
                                        .ifBlank { after.secondaryMountedFile.substringAfterLast('/') }
                                        .ifBlank { "Tap to eject" }
                                } else {
                                    state = Tile.STATE_INACTIVE
                                    label = "PocketBoot"
                                    subtitle = "Tap to open"
                                }
                                updateTile()
                            }
                        }
                    }
                }
            } else {
                val intent = Intent(appCtx, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP }
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) startActivityAndCollapse(PendingIntent.getActivity(appCtx, 77, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                    else { @Suppress("DEPRECATION") startActivityAndCollapse(intent) }
                }
            }
        }
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
