package dev.purpose.serenade.design.theme

/**
 * Coordinates address bar position, corner radius, and padding with IME keyboard height
 * so the toolbar rides smoothly above the soft keyboard without jumps or gaps.
 */
data class ImeToolbarMetrics(
    val translationY: Float,
    val bottomPaddingPx: Float,
    val cornerRadiusScale: Float,
    val keyboardFraction: Float,
    val shouldForceExpandBar: Boolean,
)

object ImeToolbarSync {
    fun compute(
        imeHeightPx: Float,
        navBarHeightPx: Float,
        maxExpectedImeHeightPx: Float = 900f,
    ): ImeToolbarMetrics {
        val safeIme = imeHeightPx.coerceAtLeast(0f)
        val safeNav = navBarHeightPx.coerceAtLeast(0f)
        val effectiveLift = (safeIme - safeNav).coerceAtLeast(0f)
        val fraction = if (maxExpectedImeHeightPx <= 0f) {
            0f
        } else {
            (safeIme / maxExpectedImeHeightPx).coerceIn(0f, 1f)
        }
        // Slightly tighten corner radius as bar docks right above the keyboard.
        val cornerScale = 1f - (0.18f * fraction)
        val bottomPad = (1f - fraction) * safeNav
        return ImeToolbarMetrics(
            translationY = -effectiveLift,
            bottomPaddingPx = bottomPad,
            cornerRadiusScale = cornerScale,
            keyboardFraction = fraction,
            shouldForceExpandBar = safeIme > safeNav,
        )
    }
}
