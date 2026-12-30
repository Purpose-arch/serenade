package dev.purpose.serenade.design.theme

/**
 * Single source of truth for Serenade's 5 physical spring archetypes (TODO.md §0.1).
 * All Compose springs, analytic damped springs, and popup physics derive from these constants.
 */
data class SpringSpecParams(
    val stiffness: Float,
    val dampingRatio: Float,
)

enum class MotionArchetype(
    val stiffness: Float,
    val dampingRatio: Float,
    val cssBezier: String,
    val cssDurationMs: Int,
) {
    /** Instant micro-response: press scale, segmented pill, toggle, checkbox, slider thumb, close button. */
    TOUCH(
        stiffness = 620f,
        dampingRatio = 0.80f,
        cssBezier = "cubic-bezier(0.20, 0.96, 0.30, 1.00)",
        cssDurationMs = 190,
    ),

    /** Liquid-glass shape morph: PrismMorphMenu open, AddressBar ↔ Omnibox, DownloadPill, Toast, picker morph. */
    MORPH(
        stiffness = 440f,
        dampingRatio = 0.78f,
        cssBezier = "cubic-bezier(0.22, 1.06, 0.36, 1.00)",
        cssDurationMs = 280,
    ),

    /** Confident card/window travel: DepthStackTabSwitcher, Sheets, ArchiveSheet, ImageContextMenu, Settings push. */
    SPATIAL(
        stiffness = 320f,
        dampingRatio = 0.86f,
        cssBezier = "cubic-bezier(0.22, 1.00, 0.36, 1.00)",
        cssDurationMs = 340,
    ),

    /** Fast, calm close/return settle: all reverse/dismiss transitions, return-arc, cancel swipe, collapse. */
    SETTLE(
        stiffness = 480f,
        dampingRatio = 0.90f,
        cssBezier = "cubic-bezier(0.28, 1.00, 0.42, 1.00)",
        cssDurationMs = 210,
    ),

    /** Soft optics & color without bounce: ThemePreset crossfade, dominant_color tint, BlurGradientMask, specular. */
    AMBIENT(
        stiffness = 300f,
        dampingRatio = 0.94f,
        cssBezier = "cubic-bezier(0.22, 1.00, 0.36, 1.00)",
        cssDurationMs = 360,
    ),
    ;

    fun toParams(): SpringSpecParams = SpringSpecParams(
        stiffness = stiffness,
        dampingRatio = dampingRatio,
    )
}

object SpringPresets {
    /** Fast, snappy detent for segmented controls, toggles, and active tab pills (`Touch`). */
    val SnappyControl = MotionArchetype.TOUCH.toParams()

    /** Balanced tactile spring for address bar expansion, menus, and icon morphing (`Morph`). */
    val ExpressiveStandard = MotionArchetype.MORPH.toParams()

    /** Smooth gentle spring for full sheets and tab stack transitions (`Spatial`). */
    val FluidSheet = MotionArchetype.SPATIAL.toParams()

    /** Calm damped settle for closes, returns, and elevation resets (`Settle`). */
    val ElevationScale = MotionArchetype.SETTLE.toParams()

    /** Unified prism popup open spring (`Morph` — synced with `PrismPopupPhysics.openSpring`). */
    val PrismPopup = MotionArchetype.MORPH.toParams()

    /** Unified prism popup close/return spring (`Settle` — synced with `PrismPopupPhysics.closeSpring`). */
    val PrismPopupClose = MotionArchetype.SETTLE.toParams()

    /** Soft ambient optical/color transition (`Ambient`). */
    val Ambient = MotionArchetype.AMBIENT.toParams()
}
