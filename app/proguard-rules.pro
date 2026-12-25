# PocketBoot release shrinker/obfuscation preservation rules
# Keep Android @JavascriptInterface bridge methods used by WindowsDirectCatalog and NtriverCatalog
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes *Annotation*
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep libsu shell callbacks and topjohnwu classes
-keep class com.topjohnwu.superuser.** { *; }

# Keep PocketBoot enums serialized via Enum.valueOf
-keepclassmembers enum com.pocketboot.app.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep AndroidManifest components (Services, TileService, Receivers, AppWidgetProvider) & ViewModel
-keep class com.pocketboot.app.PocketBootWidgetProvider { *; }
-keep class com.pocketboot.app.PocketBootWidgetActionReceiver { *; }
-keep class com.pocketboot.app.DisconnectReceiver { *; }
-keep class com.pocketboot.app.TurboDownloadActionReceiver { *; }
-keep class com.pocketboot.app.UsbBuildActionReceiver { *; }
-keep class com.pocketboot.app.UsbKeepAliveService { *; }
-keep class com.pocketboot.app.TurboDownloadService { *; }
-keep class com.pocketboot.app.UsbBuildService { *; }
-keep class com.pocketboot.app.UnmountTileService { *; }
-keep class com.pocketboot.app.PocketBootViewModel { *; }
