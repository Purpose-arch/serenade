package dev.purpose.serenade.design.theme

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

/**
 * Pure fan-stack geometry for DepthStackTabSwitcher cards,
 * inspired by Safari card stack curves with smooth perspective scaling,
 * tilt angle, vertical spacing, rubber-band edge overscroll, and alpha fade.
 */
data class TabCardTransform(
    val translationY: Float,
    val scale: Float,
    val rotationXDeg: Float,
    val alpha: Float,
    val zIndex: Float,
)

object TabFanGeometry {
    private const val MIN_SCALE = 0.72f
    private const val MAX_ROTATION_X_DEG = 18f
    private const val CARD_SPACING_FACTOR = 0.19f
    private const val EDGE_OVERSCROLL_LIMIT = 0.42f

    fun applyEdgeRubberBand(rawScrollIndex: Float, lastIndex: Int): Float {
        val maxIdx = lastIndex.coerceAtLeast(0).toFloat()
        return when {
            rawScrollIndex < 0f -> SereneDockPhysics.rubberBand(rawScrollIndex, EDGE_OVERSCROLL_LIMIT)
            rawScrollIndex > maxIdx -> maxIdx + SereneDockPhysics.rubberBand(rawScrollIndex - maxIdx, EDGE_OVERSCROLL_LIMIT)
            else -> rawScrollIndex
        }
    }

    fun transformForCard(
        index: Int,
        activeScrollIndex: Float,
        viewportHeightPx: Float,
    ): TabCardTransform {
        val distance = index - activeScrollIndex
        val absDist = abs(distance)

        val scale = (1f - 0.085f * absDist).coerceIn(MIN_SCALE, 1.02f)
        val rotationX = (distance * -6.5f).coerceIn(-MAX_ROTATION_X_DEG, MAX_ROTATION_X_DEG)
        val offsetY = if (distance >= 0f) {
            distance * viewportHeightPx * CARD_SPACING_FACTOR * exp(-0.08f * distance)
        } else {
            distance * viewportHeightPx * (CARD_SPACING_FACTOR * 0.65f)
        }
        val alpha = when {
            distance < -2.2f -> 0f
            distance < -1.0f -> (1f - (absDist - 1.0f) / 1.2f).coerceIn(0f, 1f)
            distance > 5.0f -> (1f - (distance - 5.0f) / 2.0f).coerceIn(0f, 1f)
            else -> 1f
        }
        val zIndex = max(0f, 100f - absDist * 2f)

        return TabCardTransform(
            translationY = offsetY,
            scale = scale,
            rotationXDeg = rotationX,
            alpha = alpha,
            zIndex = zIndex,
        )
    }

    fun snapIndex(currentIndex: Float, velocityCardsPerSec: Float, tabCount: Int): Int {
        if (tabCount <= 0) return 0
        val projected = currentIndex + velocityCardsPerSec * SereneDockPhysics.FlingProjectionSec
        return kotlin.math.round(projected).toInt().coerceIn(0, tabCount - 1)
    }
}
