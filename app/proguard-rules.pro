# Keep JNI bridges
-keep class dev.purpose.serenade.adblock.AdblockNativeBridge { *; }
-keep class dev.purpose.serenade.adblock.FilterUpdateWorker { *; }

# Keep Media3 & WorkManager services/workers
-keep class dev.purpose.serenade.media.audio.BackgroundMediaService { *; }
-keep class dev.purpose.serenade.media.download.DownloadWorker { *; }

# Keep Room 3.0 generated classes
-keep class * extends androidx.room3.RoomDatabase { *; }

# Keep Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
