package dev.purpose.serenade.design.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Analytic droplet morph physics for Prism Morph Menu (`⋯`) and monochrome dialogs.
 */
object PrismPopupPhysics {
    const val OPEN_DURATION_S = 0.360
    const val DISMISS_DURATION_S = 0.260
    const val CORNERS_DELAY_S = 0.045
    const val CORNERS_REACH_PER_WIDTH = 0.44
    const val PLATTER_IN_CONTROL = 0.41
    const val DROPLET_CONTENT_OUT_S = 0.12

    val openSpring = DampedSpring(1.0, 440.0, 0.78, 0.0, 1.0)
    val cornersSpring = DampedSpring(1.0, 340.0, 0.76, 1.0, 0.0)
    val dropletSpring = DampedSpring(1.0, 340.0, 0.85, 0.0, 1.0)

    fun riseAndFall(time: Double, peak: Double, sharpness: Double): Double {
        if (time <= 0.0) return 0.0
        val x = time / peak
        return x.pow(sharpness) * exp(sharpness * (1.0 - x))
    }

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

    private fun beyondRound(anchor: Rect): Size = Size(
        width = max(0f, anchor.width - anchor.height),
        height = max(0f, anchor.height - anchor.width),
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
        if (anchor == null) {
            val scale = lerp(0.88, 1.0, progress).toFloat()
            val w = card.width * scale
            val h = card.height * scale
            val cx = card.center.x
            val cy = card.center.y
            return MorphFrameState(
                platter = Rect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f),
                radiusPx = cardRadiusPx * scale,
                progress = progress,
                contentAlpha = (settled * 1.45).coerceIn(0.0, 1.0).toFloat(),
                contentScale = scale,
                scrimAlpha = settled.toFloat(),
                fillAlpha = (settled * 2.2).coerceIn(0.0, 1.0).toFloat(),
            )
        }
        val shortest = min(anchor.width, anchor.height).toDouble()
        val scale = lerp(
            (PLATTER_IN_CONTROL * shortest / max(1f, card.width)).coerceIn(0.14, 0.92),
            1.0,
            progress,
        )
        val isCompactAnchor = anchor.width < card.width * 0.6f
        val startHeight = if (isCompactAnchor) card.width.toDouble() else card.height.toDouble() * 0.85
        val height = lerp(startHeight, card.height.toDouble(), progress)
        val toCard = (card.center.y - anchor.center.y).toDouble()
        val distance = abs(toCard)
        val dip = if (isCompactAnchor) {
            sign(toCard) * (min(1.0, distance / 30.0) * 16.0 + 0.08 * distance) *
                riseAndFall(timeS, 0.085, 3.2) * (density / 2.75)
        } else {
            0.0
        }
        val beyond = beyondRound(anchor)
        val beyondFactor = (1.0 - progress).coerceIn(0.0, 1.0).toFloat()
        val center = lerpOffset(anchor.center, card.center, progress.toFloat()) + Offset(0f, dip.toFloat())
        val platterW = max(1f, (card.width * scale + beyond.width * beyondFactor).toFloat())
        val platterH = max(1f, (height * scale + beyond.height * beyondFactor).toFloat())
        val platter = Rect(
            left = center.x - platterW / 2f,
            top = center.y - platterH / 2f,
            right = center.x + platterW / 2f,
            bottom = center.y + platterH / 2f,
        )
        val cornersVal = cornersSpring.x(max(0.0, timeS - CORNERS_DELAY_S))
        val corners = cardRadiusPx + card.width * CORNERS_REACH_PER_WIDTH * cornersVal
        val radius = max(0.0, min(height / 2.0, corners) * scale).toFloat()
        val contentScale = (platterW / max(1f, card.width)).coerceIn(0.18f, 1.12f)
        return MorphFrameState(
            platter = platter,
            radiusPx = radius,
            progress = progress,
            contentAlpha = settled.toFloat(),
            contentScale = contentScale,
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
        val fromRadius = startOpening?.radiusPx ?: cardRadiusPx
        val ringing = 1.0 - easeIn(((timeS - DISMISS_DURATION_S * 0.76) / (DISMISS_DURATION_S * 0.24)).coerceIn(0.0, 1.0))
        val progress = 1.0 + (dropletSpring.x(timeS) - 1.0) * ringing
        val clamped = progress.coerceIn(0.0, 1.0)
        val remaining = (1.0 - clamped).toFloat()

        if (anchor == null) {
            val scale = lerp(1.0, 0.88, clamped).toFloat()
            val w = from.width * scale
            val h = from.height * scale
            val cx = from.center.x
            val cy = from.center.y
            val fadeOut = (1.0 - easeOut((timeS / (DISMISS_DURATION_S * 0.65)).coerceIn(0.0, 1.0))).toFloat()
            return MorphFrameState(
                platter = Rect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f),
                radiusPx = (fromRadius + 6f * density * clamped.toFloat()) * scale,
                progress = progress,
                contentAlpha = (startOpening?.contentAlpha ?: 1f) * fadeOut,
                contentScale = scale,
                scrimAlpha = remaining,
                fillAlpha = fadeOut,
            )
        }

        val shortest = min(anchor.width, anchor.height).toDouble()
        val scale = lerp(
            1.0,
            (PLATTER_IN_CONTROL * shortest / max(from.width, from.height).coerceAtLeast(1f)).coerceIn(0.12, 0.85),
            clamped,
        )
        val beyond = beyondRound(anchor)
        val beyondFactor = clamped.toFloat()
        val center = lerpOffset(from.center, anchor.center, clamped.toFloat())
        val platterW = max(1f, (from.width * scale + beyond.width * beyondFactor).toFloat())
        val platterH = max(
            1f,
            (lerp(from.height.toDouble(), from.width.toDouble(), clamped) * scale + beyond.height * beyondFactor).toFloat(),
        )
        val platter = Rect(
            left = center.x - platterW / 2f,
            top = center.y - platterH / 2f,
            right = center.x + platterW / 2f,
            bottom = center.y + platterH / 2f,
        )
        val platterRadius = max(
            0.0,
            lerp(fromRadius.toDouble(), (from.width / 2f).toDouble(), clamped) * scale,
        ).toFloat()
        val reveal = (startOpening?.progress?.coerceIn(0.0, 1.0) ?: 1.0) *
            (1.0 - easeOut((timeS / DROPLET_CONTENT_OUT_S).coerceIn(0.0, 1.0)))
        val fillFade = (1.0 - easeIn(((clamped - 0.62) / 0.38).coerceIn(0.0, 1.0))).toFloat()
        val contentScale = min(platterW / max(1f, card.width), platterH / max(1f, card.height))
            .coerceIn(0.16f, 1.05f)
        return MorphFrameState(
            platter = platter,
            radiusPx = platterRadius,
            progress = progress,
            contentAlpha = reveal.toFloat().coerceIn(0f, 1f),
            contentScale = contentScale,
            scrimAlpha = remaining,
            fillAlpha = fillFade.coerceIn(0f, 1f),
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
