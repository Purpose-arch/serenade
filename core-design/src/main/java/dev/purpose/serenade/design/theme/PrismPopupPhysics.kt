package dev.purpose.serenade.design.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Analytic liquid-droplet morph physics for the `⋯` popover menu and dialogs.
 * Synchronized directly with `MotionArchetype.MORPH` (open) and `MotionArchetype.SETTLE` (close),
 * with corners leading size by `CornerLeadMultiplier` (1.12x) and `+0.04` damping.
 */
object PrismPopupPhysics {
    const val OPEN_DURATION_S = 0.280
    const val DISMISS_DURATION_S = 0.210

    val openSpring = DampedSpring(
        mass = 1.0,
        stiffness = MotionArchetype.MORPH.stiffness.toDouble(),
        dampingRatio = MotionArchetype.MORPH.dampingRatio.toDouble(),
        start = 0.0,
        end = 1.0,
    )
    val closeSpring = DampedSpring(
        mass = 1.0,
        stiffness = MotionArchetype.SETTLE.stiffness.toDouble(),
        dampingRatio = MotionArchetype.SETTLE.dampingRatio.toDouble(),
        start = 0.0,
        end = 1.0,
    )
    private val cornerSpring = DampedSpring(
        mass = 1.0,
        stiffness = (MotionArchetype.MORPH.stiffness * SereneMotion.CornerLeadMultiplier).toDouble(),
        dampingRatio = (MotionArchetype.MORPH.dampingRatio + SereneMotion.CornerDampingBonus).coerceAtMost(1f).toDouble(),
        start = 0.0,
        end = 1.0,
    )
    private val cornerCloseSpring = DampedSpring(
        mass = 1.0,
        stiffness = (MotionArchetype.SETTLE.stiffness * SereneMotion.CornerLeadMultiplier).toDouble(),
        dampingRatio = (MotionArchetype.SETTLE.dampingRatio + SereneMotion.CornerDampingBonus).coerceAtMost(1f).toDouble(),
        start = 0.0,
        end = 1.0,
    )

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
        val scaledT = timeS * SereneMotionState.debugSpeedScale.coerceIn(0.25f, 1f)
        val progress = openSpring.x(scaledT)
        val settled = progress.coerceIn(0.0, 1.0)
        val cornerP = cornerSpring.x(scaledT).coerceIn(0.0, 1.0)

        val originW = anchor?.width?.coerceAtLeast(24f * density) ?: (card.width * 0.65f)
        val originH = anchor?.height?.coerceAtLeast(24f * density) ?: (card.height * 0.65f)
        val originRadius = min(originW, originH) * 0.5f

        val w = max(1f, lerp(originW.toDouble(), card.width.toDouble(), progress).toFloat())
        val h = max(1f, lerp(originH.toDouble(), card.height.toDouble(), progress).toFloat())
        val radiusPx = lerp(originRadius.toDouble(), cardRadiusPx.toDouble(), cornerP).toFloat()

        val startCenter = anchor?.center ?: Offset(card.center.x, card.center.y - 18f * density)
        val arcOffset = (sin(settled * Math.PI) * 6.0 * density).toFloat()
        val direction = if (anchor != null && anchor.center.y > card.center.y) -1f else 1f
        val center = Offset(
            x = lerp(startCenter.x.toDouble(), card.center.x.toDouble(), progress).toFloat(),
            y = lerp(startCenter.y.toDouble(), card.center.y.toDouble(), progress).toFloat() + arcOffset * direction,
        )

        val contentReveal = ((settled - 0.14) / 0.66).coerceIn(0.0, 1.0)
        val contentScale = lerp(0.92, 1.0, progress).toFloat().coerceIn(0.84f, 1.03f)
        return MorphFrameState(
            platter = Rect(center.x - w / 2f, center.y - h / 2f, center.x + w / 2f, center.y + h / 2f),
            radiusPx = max(cardRadiusPx * 0.5f, radiusPx),
            progress = progress,
            contentAlpha = easeOut(contentReveal).toFloat(),
            contentScale = contentScale,
            scrimAlpha = easeOut((scaledT / 0.220).coerceIn(0.0, 1.0)).toFloat(),
            fillAlpha = easeOut((scaledT / 0.085).coerceIn(0.0, 1.0)).toFloat(),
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
        val scaledT = timeS * SereneMotionState.debugSpeedScale.coerceIn(0.25f, 1f)
        val from = startOpening?.platter ?: card
        val p = closeSpring.x(scaledT).coerceIn(0.0, 1.0)
        val cornerP = cornerCloseSpring.x(scaledT).coerceIn(0.0, 1.0)
        val remaining = (1.0 - p).toFloat()

        val endW = anchor?.width?.coerceAtLeast(24f * density) ?: (from.width * 0.72f)
        val endH = anchor?.height?.coerceAtLeast(24f * density) ?: (from.height * 0.72f)
        val endRadius = min(endW, endH) * 0.5f
        val endCenter = anchor?.center ?: Offset(from.center.x, from.center.y - 12f * density)

        val w = max(1f, lerp(from.width.toDouble(), endW.toDouble(), p).toFloat())
        val h = max(1f, lerp(from.height.toDouble(), endH.toDouble(), p).toFloat())
        val radiusPx = lerp((startOpening?.radiusPx ?: cardRadiusPx).toDouble(), endRadius.toDouble(), cornerP).toFloat()

        val arcOffset = (sin(p * Math.PI) * 5.0 * density).toFloat()
        val direction = if (anchor != null && anchor.center.y > from.center.y) -1f else 1f
        val linearCenter = lerpOffset(from.center, endCenter, p.toFloat())
        val center = Offset(linearCenter.x, linearCenter.y + arcOffset * direction)

        val contentFade = (1.0 - easeOut((scaledT / (DISMISS_DURATION_S * SereneMotion.ExitFadeFraction)).coerceIn(0.0, 1.0))).toFloat()
        val shellFade = (1.0 - easeIn((scaledT / DISMISS_DURATION_S).coerceIn(0.0, 1.0))).toFloat()
        return MorphFrameState(
            platter = Rect(center.x - w / 2f, center.y - h / 2f, center.x + w / 2f, center.y + h / 2f),
            radiusPx = max(endRadius * 0.8f, radiusPx),
            progress = 1.0 - p,
            contentAlpha = (startOpening?.contentAlpha ?: 1f) * contentFade,
            contentScale = lerp(1.0, 0.92, p).toFloat(),
            scrimAlpha = remaining,
            fillAlpha = (startOpening?.fillAlpha ?: 1f) * shellFade,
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
        return when {
            dampingRatio < 1.0 -> {
                val env = exp(-decay * t)
                end + env * (delta * cos(omegaD * t) + (decay * delta / omegaD) * sin(omegaD * t))
            }
            dampingRatio > 1.0 -> {
                val root = sqrt(dampingRatio * dampingRatio - 1.0)
                val r1 = -omega0 * (dampingRatio - root)
                val r2 = -omega0 * (dampingRatio + root)
                val c2 = (r1 * delta) / (r1 - r2)
                val c1 = delta - c2
                end + c1 * exp(r1 * t) + c2 * exp(r2 * t)
            }
            else -> {
                val env = exp(-omega0 * t)
                end + env * (delta + omega0 * delta * t)
            }
        }
    }
}
