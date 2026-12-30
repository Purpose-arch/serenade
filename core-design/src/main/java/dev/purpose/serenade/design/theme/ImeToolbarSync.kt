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
    val shouldFreezeBarHide: Boolean,
)

object ImeToolbarSync {
    fun compute(
        imeHeightPx: Float,
        navBarHeightPx: Float,
        maxExpectedImeHeightPx: Float = 900f,
        isImeAnimating: Boolean = false,
    ): ImeToolbarMetrics {
        val safeIme = imeHeightPx.coerceAtLeast(0f)
        val safeNav = navBarHeightPx.coerceAtLeast(0f)
        val effectiveLift = (safeIme - safeNav).coerceAtLeast(0f)
        val fraction = if (maxExpectedImeHeightPx <= 0f) {
            0f
        } else {
            (safeIme / maxExpectedImeHeightPx).coerceIn(0f, 1f)
        }
        // Lead corner tightening ahead of size (TODO.md §0.3 CornerLeadMultiplier).
        val cornerFraction = (fraction * SereneMotion.CornerLeadMultiplier).coerceIn(0f, 1f)
        val cornerScale = 1f - (0.18f * cornerFraction)
        val bottomPad = (1f - fraction) * safeNav
        return ImeToolbarMetrics(
            translationY = -effectiveLift,
            bottomPaddingPx = bottomPad,
            cornerRadiusScale = cornerScale,
            keyboardFraction = fraction,
            shouldForceExpandBar = safeIme > safeNav,
            shouldFreezeBarHide = isImeAnimating || safeIme > safeNav,
        )
    }
}
