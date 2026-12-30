package dev.purpose.serenade.adblock

/**
 * Typed snapshot preload status modeled after `ClintBrowser/QuiverGuardEngine.kt`.
 * Prevents a corrupted `engine.dat` from thrashing disk and CPU on every request.
 */
enum class PreloadResult(val requiresRecompile: Boolean) {
    LOADED(requiresRecompile = false),
    NO_DATABASE(requiresRecompile = true),
    FAILED(requiresRecompile = false),
    VERSION_MISMATCH(requiresRecompile = true),
    BAD_HEADER(requiresRecompile = true),
    BAD_CHECKSUM(requiresRecompile = true),
    FLATBUFFER_PARSING_ERROR(requiresRecompile = true),
}
