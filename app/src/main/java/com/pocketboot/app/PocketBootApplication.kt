package com.pocketboot.app

import android.app.Application
import com.topjohnwu.superuser.Shell

class PocketBootApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching {
            Shell.enableVerboseLogging = false
            Shell.setDefaultBuilder(
                Shell.Builder.create()
                    .setFlags(Shell.FLAG_MOUNT_MASTER or Shell.FLAG_REDIRECT_STDERR)
                    .setTimeout(30)
            )
        }
    }
}
