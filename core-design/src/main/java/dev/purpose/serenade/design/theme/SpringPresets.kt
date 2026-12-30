package dev.purpose.serenade.design.theme

/**
 * Shared spring presets aligned with expressive Material motion and
 * crisp zero-jank UI physics across toolbars, tabs, sheets, and segmented controls.
 */
data class SpringSpecParams(
    val stiffness: Float,
    val dampingRatio: Float,
)

object SpringPresets {
    /** Fast, snappy detent for segmented controls, toggles, and active tab pills. */
    val SnappyControl = SpringSpecParams(stiffness = 620f, dampingRatio = 0.78f)

    /** Balanced tactile spring for address bar expansion and icon morphing. */
    val ExpressiveStandard = SpringSpecParams(stiffness = 420f, dampingRatio = 0.80f)

    /** Smooth gentle spring for full sheets and tab stack transitions. */
    val FluidSheet = SpringSpecParams(stiffness = 300f, dampingRatio = 0.86f)

    /** Subtle damped settle for glass refraction/elevation scale changes. */
    val ElevationScale = SpringSpecParams(stiffness = 380f, dampingRatio = 0.90f)

    /** Crisp micro-bounce for prism popups and context menus. */
    val PrismPopup = SpringSpecParams(stiffness = 500f, dampingRatio = 0.72f)
}
