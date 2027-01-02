package dev.purpose.serenade.adblock

import android.util.Log

/**
 * Safe JNI wrapper over `rust/adblock-jni` (`brave/adblock-rust`).
 * Gracefully degrades to a no-op engine if the native library is absent (e.g. JVM unit tests).
 */
object AdblockNativeBridge {
    private const val TAG = "serenade.adblock"

    val isLibraryLoaded: Boolean = runCatching {
        System.loadLibrary("adblock_jni")
        true
    }.onFailure { err ->
        Log.w(TAG, "libadblock_jni.so not loaded: ${err.message}")
    }.getOrDefault(false)

    @JvmStatic
    external fun nativeInitFromSnapshot(
        snapshotPath: String,
        resourcesJson: String?,
    ): Boolean

    @JvmStatic
    external fun nativeCompileAndSave(
        rawLists: Array<String>,
        resourcesJson: String?,
        outPath: String,
    ): Boolean

    @JvmStatic
    external fun nativeCompileAndSaveWithTrust(
        rawLists: Array<String>,
        trustedFlags: BooleanArray,
        resourcesJson: String?,
        outPath: String,
    ): Boolean

    @JvmStatic
    external fun nativeShouldBlock(
        url: String,
        sourceUrl: String,
        requestType: String,
    ): String?

    @JvmStatic
    external fun nativeShouldBlockWithMethod(
        url: String,
        sourceUrl: String,
        requestType: String,
        method: String,
    ): String?

    @JvmStatic
    external fun nativeShouldBlockDebug(
        url: String,
        sourceUrl: String,
        requestType: String,
    ): String?

    @JvmStatic
    external fun nativeCosmeticResources(url: String): String?

    @JvmStatic
    external fun nativeEngineStats(): String?
}
