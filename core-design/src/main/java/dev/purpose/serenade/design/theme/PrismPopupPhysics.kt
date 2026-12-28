package dev.purpose.serenade.design.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Classic Safari popover physics for the `⋯` menu and monochrome dialogs.
 * Crisp anchored scale (0.86 → 1.0) with critically damped springs — zero droplet dip or jelly wobble.
 */
object PrismPopupPhysics {
    const val OPEN_DURATION_S = 0.240
    const val DISMISS_DURATION_S = 0.160

    val openSpring = DampedSpring(1.0, 540.0, 0.94, 0.0, 1.0)
    val closeSpring = DampedSpring(1.0, 760.0, 1.0, 0.0, 1.0)

    fun easeOut(t: Double): Double = 1.0 - (1.0 - t.coerceIn(0.0, 1.0)).pow(3.0)

    fun easeIn(t: Double): Double {
        val u = t.coerceIn(0.0, 1.0)
        return u * u * u
    }

    fun lerp(a: Double, b: Double, t: Double): Double = a + (b - a) * t

    fun lerpOffset(a: Offset, b: Offset, t: Float): Offset = Offset(
        x = a.x + (b.x - a.x) * t,
        y = a.y + (b.y - a.y) * t,
    )

    data class MorphFrameState(
        val platter: Rect,
        val radiusPx: Float,
        val progress: Double,
        val contentAlpha: Float,
        val contentScale: Float,
        val scrimAlpha: Float,
        val fillAlpha: Float,
    )

    fun computeOpenFrame(
        timeS: Double,
        card: Rect,
        anchor: Rect?,
        cardRadiusPx: Float,
        density: Float,
    ): MorphFrameState {
        val progress = openSpring.x(timeS)
        val settled = progress.coerceIn(0.0, 1.0)
        val scale = lerp(0.86, 1.0, progress).toFloat()
        val w = max(1f, card.width * scale)
        val h = max(1f, card.height * scale)

        val targetCenter = card.center
        val startCenter = if (anchor != null) {
            Offset(
                x = lerp(anchor.center.x.toDouble(), card.center.x.toDouble(), 0.55).toFloat(),
                y = lerp(anchor.center.y.toDouble(), card.center.y.toDouble(), 0.65).toFloat(),
            )
        } else {
            card.center
        }
        val center = lerpOffset(startCenter, targetCenter, settled.toFloat())
        return MorphFrameState(
            platter = Rect(center.x - w / 2f, center.y - h / 2f, center.x + w / 2f, center.y + h / 2f),
            radiusPx = cardRadiusPx,
            progress = progress,
            contentAlpha = (settled * 1.85).coerceIn(0.0, 1.0).toFloat(),
            contentScale = scale,
            scrimAlpha = settled.toFloat(),
            fillAlpha = (settled * 2.4).coerceIn(0.0, 1.0).toFloat(),
        )
    }

    fun computeReturnFrame(
        timeS: Double,
        card: Rect,
        anchor: Rect?,
        cardRadiusPx: Float,
        density: Float,
        startOpening: MorphFrameState?,
    ): MorphFrameState {
        val from = startOpening?.platter ?: card
        val p = closeSpring.x(timeS).coerceIn(0.0, 1.0)
        val remaining = (1.0 - p).toFloat()
        val scale = lerp(1.0, 0.88, p).toFloat()
        val w = max(1f, from.width * scale)
        val h = max(1f, from.height * scale)

        val endCenter = if (anchor != null) {
            Offset(
                x = lerp(from.center.x.toDouble(), anchor.center.x.toDouble(), 0.35).toFloat(),
                y = lerp(from.center.y.toDouble(), anchor.center.y.toDouble(), 0.35).toFloat(),
            )
        } else {
            from.center
        }
        val center = lerpOffset(from.center, endCenter, p.toFloat())
        val fade = (1.0 - easeOut((timeS / DISMISS_DURATION_S).coerceIn(0.0, 1.0))).toFloat()
        return MorphFrameState(
            platter = Rect(center.x - w / 2f, center.y - h / 2f, center.x + w / 2f, center.y + h / 2f),
            radiusPx = cardRadiusPx,
            progress = 1.0 - p,
            contentAlpha = (startOpening?.contentAlpha ?: 1f) * fade,
            contentScale = scale,
            scrimAlpha = remaining,
            fillAlpha = fade,
        )
    }
}

class DampedSpring(
    private val mass: Double,
    private val stiffness: Double,
    private val dampingRatio: Double,
    private val start: Double,
    private val end: Double,
) {
    private val omega0 = sqrt(stiffness / mass)
    private val delta = start - end
    private val omegaD = if (dampingRatio < 1.0) {
        omega0 * sqrt(max(1e-6, 1.0 - dampingRatio * dampingRatio))
    } else {
        0.0
    }
    private val decay = dampingRatio * omega0

    fun x(t: Double): Double {
        if (t <= 0.0) return start
        return if (dampingRatio < 1.0) {
            val env = exp(-decay * t)
            end + env * (delta * cos(omegaD * t) + (decay * delta / omegaD) * sin(omegaD * t))
        } else {
            val env = exp(-omega0 * t)
            end + env * (delta + omega0 * delta * t)
        }
    }
}
