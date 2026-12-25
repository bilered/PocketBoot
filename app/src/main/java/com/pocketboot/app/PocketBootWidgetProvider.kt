package com.pocketboot.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

data class WidgetDisplayState(
    val title: String,
    val subtitle: String,
    val actionLabel: String,
    val isMounted: Boolean
)

/**
 * Internal non-exported receiver handling 1-tap widget Mount/Eject/Refresh actions safely
 * so external apps cannot send spoofed privileged USB gadget broadcasts.
 */
class PocketBootWidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != PocketBootWidgetProvider.ACTION_WIDGET_TOGGLE &&
            action != PocketBootWidgetProvider.ACTION_WIDGET_REFRESH
        ) return
        val pendingResult = goAsync()
        PocketBootWidgetProvider.handleInternalAction(context.applicationContext, action) {
            pendingResult.finish()
        }
    }
}

class PocketBootWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        widgetScope.launch {
            try {
                updateAllWidgetsInternal(context.applicationContext, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_WIDGET_TOGGLE = "com.pocketboot.app.ACTION_WIDGET_TOGGLE"
        const val ACTION_WIDGET_REFRESH = "com.pocketboot.app.ACTION_WIDGET_REFRESH"
        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        internal fun handleInternalAction(appCtx: Context, action: String, onFinished: () -> Unit) {
            widgetScope.launch {
                try {
                    if (action == ACTION_WIDGET_TOGGLE) {
                        val status = UsbGadgetEngine.getStatus()
                        if (status.isAnyMounted) {
                            UsbGadgetEngine.requestAbortWatchdog()
                            UsbKeepAliveService.stop(appCtx)
                            UsbGadgetEngine.unmountImage(null)
                            NotificationHelper.cancel(appCtx)
                        } else {
                            val settings = AppPrefs(appCtx).load()
                            val favPath = settings.favoriteQuickMountPath.trim()
                            if (favPath.isNotBlank() && status.hasRoot) {
                                val res = UsbGadgetEngine.mountImage(favPath, MountMode.AUTO, settings, lunIndex = 0)
                                val post = UsbGadgetEngine.getStatus()
                                if (res.success && post.isAnyMounted) {
                                    val name = post.mountedFile.substringAfterLast('/')
                                    UsbKeepAliveService.start(
                                        appCtx,
                                        "Mounted: $name",
                                        "${post.activeProtocolLabel} • Keep-Alive active",
                                        settings.keepAdbActive
                                    )
                                } else if (!res.success) {
                                    AppLog.w("widget", "Widget quick-mount failed: ${res.userMessage}")
                                }
                            }
                        }
                    }
                    val mgr = AppWidgetManager.getInstance(appCtx)
                    val ids = mgr.getAppWidgetIds(ComponentName(appCtx, PocketBootWidgetProvider::class.java))
                    if (ids.isNotEmpty()) {
                        updateAllWidgetsInternal(appCtx, mgr, ids)
                    }
                } finally {
                    onFinished()
                }
            }
        }

        internal fun buildDisplayState(status: GadgetStatus, favoriteQuickMountPath: String): WidgetDisplayState {
            return when {
                status.isMounted && status.isSecondaryMounted -> WidgetDisplayState(
                    title = "Dual LUN Mounted",
                    subtitle = "${status.mountedFile.substringAfterLast('/')} +1",
                    actionLabel = "Eject",
                    isMounted = true
                )
                status.isMounted -> WidgetDisplayState(
                    title = "Mounted · LUN 0",
                    subtitle = status.mountedFile.substringAfterLast('/').ifBlank { "Active USB" },
                    actionLabel = "Eject",
                    isMounted = true
                )
                status.isSecondaryMounted -> WidgetDisplayState(
                    title = "Mounted · LUN 1",
                    subtitle = status.secondaryMountedFile.substringAfterLast('/').ifBlank { "Active USB" },
                    actionLabel = "Eject",
                    isMounted = true
                )
                favoriteQuickMountPath.isNotBlank() -> WidgetDisplayState(
                    title = "PocketBoot Ready",
                    subtitle = favoriteQuickMountPath.substringAfterLast('/'),
                    actionLabel = "Mount",
                    isMounted = false
                )
                else -> WidgetDisplayState(
                    title = "PocketBoot",
                    subtitle = "USB Idle · Tap to open",
                    actionLabel = "Open",
                    isMounted = false
                )
            }
        }

        fun requestRefresh(context: Context) {
            runCatching {
                val appCtx = context.applicationContext
                val mgr = AppWidgetManager.getInstance(appCtx)
                val ids = mgr.getAppWidgetIds(ComponentName(appCtx, PocketBootWidgetProvider::class.java))
                if (ids.isEmpty()) return
                val intent = Intent(appCtx, PocketBootWidgetActionReceiver::class.java).apply {
                    action = ACTION_WIDGET_REFRESH
                }
                appCtx.sendBroadcast(intent)
            }
        }

        private suspend fun updateAllWidgetsInternal(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val status = runCatching { UsbGadgetEngine.getStatus() }.getOrDefault(GadgetStatus())
            val favPath = runCatching { AppPrefs(context).load().favoriteQuickMountPath.trim() }.getOrDefault("")
            val ui = buildDisplayState(status, favPath)

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                context,
                401,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val actionPi = if (ui.isMounted || favPath.isNotBlank()) {
                val toggleIntent = Intent(context, PocketBootWidgetActionReceiver::class.java).apply {
                    action = ACTION_WIDGET_TOGGLE
                }
                PendingIntent.getBroadcast(
                    context,
                    402,
                    toggleIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            } else {
                openPi
            }

            appWidgetIds.forEach { widgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_pocketboot).apply {
                    setTextViewText(R.id.widget_title, ui.title)
                    setTextViewText(R.id.widget_subtitle, ui.subtitle)
                    setTextViewText(R.id.widget_action_btn, ui.actionLabel)
                    setOnClickPendingIntent(R.id.widget_root, openPi)
                    setOnClickPendingIntent(R.id.widget_action_btn, actionPi)
                }
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
