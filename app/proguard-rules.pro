# Keep JNI bridges
-keep class dev.purpose.serenade.adblock.AdblockNativeBridge { *; }
-keep class dev.purpose.serenade.adblock.FilterUpdateWorker { *; }

# Keep @JavascriptInterface bridges & methods (prevents R8 stripping/renaming in release builds)
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class dev.purpose.serenade.ui.components.SerenadeWebViewHost* {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep WebViewCompat WebMessageListener, ContentBridge & Android entry points
-keep class * implements androidx.webkit.WebViewCompat$WebMessageListener { *; }
-keep class dev.purpose.serenade.engine.ContentBridge* { *; }
-keep class dev.purpose.serenade.SerenadeCustomTabsService { *; }
-keep class dev.purpose.serenade.IntentReceiverActivity { *; }
-keep class dev.purpose.serenade.IncomingLinkExtractor { *; }

# Keep Media3 & WorkManager services/workers
-keep class dev.purpose.serenade.media.audio.BackgroundMediaService { *; }
-keep class dev.purpose.serenade.media.download.DownloadWorker { *; }

# Keep Room 3.0 generated classes
-keep class * extends androidx.room3.RoomDatabase { *; }

# Keep Kotlinx Serialization & bridge payload models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class **$$serializer { *; }
-keep class dev.purpose.serenade.media.update.GitHubReleaseInfo** { *; }
-keep class dev.purpose.serenade.media.update.GitHubReleaseAsset** { *; }
-keep class dev.purpose.serenade.adblock.CosmeticResources** { *; }
-keep class dev.purpose.serenade.media.pip.PipPrepareResult** { *; }

# Aggressive R8 cross-package inlining & strip verbose/debug/info logging in release
-allowaccessmodification
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}
