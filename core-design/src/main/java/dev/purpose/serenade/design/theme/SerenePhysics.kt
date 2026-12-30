package dev.purpose.serenade.design.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationResult
import androidx.compose.animation.core.AnimationVector
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

object SereneDockPhysics {
    const val PressGrowthRatio = 1f / 16f
    const val MaxPressGrowthPx = 8f
    const val JellySpeedScale = 3.2f
    const val JellyStretchMax = 0.075f
    const val JellyBrakeScale = 24f
    const val JellySquashMax = 0.055f
    const val OverdragLimit = 0.32f
    const val FlingProjectionSec = 0.11f

    // Unified archetype-backed springs (TODO.md §0.1)
    val FollowSpring = SpringParams(
        dampingRatio = MotionArchetype.TOUCH.dampingRatio,
        stiffness = MotionArchetype.TOUCH.stiffness,
    )
    val StackSnapSpring = SpringParams(
        dampingRatio = MotionArchetype.MORPH.dampingRatio,
        stiffness = MotionArchetype.MORPH.stiffness,
    )
    val StackScrollSpring = SpringParams(
        dampingRatio = MotionArchetype.SPATIAL.dampingRatio,
        stiffness = MotionArchetype.SPATIAL.stiffness,
    )
    val TravelSpring = SpringParams(
        dampingRatio = MotionArchetype.SETTLE.dampingRatio,
        stiffness = MotionArchetype.SETTLE.stiffness,
    )

    fun stickyPullPx(
        touchPos: Float,
        centerPos: Float,
        sizePx: Float,
        maxPullFraction: Float = 0.11f,
        reachFraction: Float = 0.72f,
    ): Float {
        if (touchPos.isNaN() || sizePx <= 1f) return 0f
        val delta = touchPos - centerPos
        return (sizePx * maxPullFraction) * tanh((delta / (sizePx * reachFraction)).toDouble()).toFloat()
    }

    /** Single shared rubber-band resistance function (0.55f coefficient) for all overdrags. */
    fun rubberBand(overshoot: Float, limit: Float): Float {
        if (limit <= 0f || overshoot == 0f) return 0f
        val pull = 1f - 1f / (abs(overshoot) * 0.55f / limit + 1f)
        return limit * pull * sign(overshoot)
    }

    fun saturate(value: Float): Float {
        val clamped = value.coerceIn(-10f, 10f)
        return 1f - 2f / (exp(2f * clamped) + 1f)
    }

    fun jellyTarget(velocity: Float, acceleration: Float): Float {
        val speedStretch = JellyStretchMax * saturate(abs(velocity) / JellySpeedScale)
        val braking = max(0f, -acceleration * sign(velocity))
        val brakeSquash = JellySquashMax * saturate(braking / JellyBrakeScale)
        return (speedStretch - brakeSquash).coerceIn(-0.06f, 0.085f)
    }

    fun projectFlingIndex(
        targetPos: Float,
        velocityPxPerSec: Float,
        slotPx: Float,
        currentIndex: Int,
        lastIndex: Int,
    ): Int {
        if (slotPx <= 1f || lastIndex <= 0) return currentIndex.coerceIn(0, lastIndex.coerceAtLeast(0))
        val leadSlots = (velocityPxPerSec / slotPx) * FlingProjectionSec
        val raw = round(targetPos + leadSlots).toInt()
        return raw.coerceIn(0, lastIndex)
    }

    fun pressGrowth(longestSidePx: Float): Float {
        if (longestSidePx <= 1f) return 0f
        return min(PressGrowthRatio * 0.55f, MaxPressGrowthPx / longestSidePx)
    }
}

/**
 * Retargetable animation helper that always preserves current velocity when interrupted,
 * preventing zero-velocity stalls or jumps during gesture handoffs (TODO.md §0.1).
 */
suspend fun <T, V : AnimationVector> Animatable<T, V>.animateRetargetable(
    targetValue: T,
    archetype: MotionArchetype,
    mode: SereneMotionMode = SereneMotionMode.FULL,
    velocityOverride: T? = null,
): AnimationResult<T, V>? {
    if (mode == SereneMotionMode.OFF) {
        snapTo(targetValue)
        return null
    }
    val initial = velocityOverride ?: velocity
    val spec = if (mode == SereneMotionMode.REDUCED) {
        SereneMotion.modeAwareFade<T>(mode)
    } else {
        SereneMotion.archetypeSpring<T>(archetype)
    }
    return animateTo(
        targetValue = targetValue,
        animationSpec = spec,
        initialVelocity = initial,
    )
}

/**
 * Hands off a gesture `VelocityTracker` velocity directly to a `DockSpring`
 * without resetting current momentum.
 */
fun DockSpring.retargetWithVelocity(
    newTarget: Float,
    handoffVelocity: Float,
    archetype: MotionArchetype = MotionArchetype.SETTLE,
) {
    updateVelocity(handoffVelocity)
    springTo(
        newTarget = newTarget,
        spring = SpringParams(
            dampingRatio = archetype.dampingRatio,
            stiffness = SereneMotionState.scaledStiffness(archetype.stiffness),
        ),
    )
}

data class SpringParams(
    val dampingRatio: Float,
    val stiffness: Float,
)

/**
 * Analytic continuous damped harmonic oscillator.
 * Updates targets in place without resetting velocity on 60/120/165 Hz displays.
 */
@Stable
class DockSpring(
    initialValue: Float,
    private val positionTolerance: Float = 0.0005f,
    private val velocityTolerance: Float = 0.001f,
) {
    var value by mutableFloatStateOf(initialValue)
        private set
    var velocity by mutableFloatStateOf(0f)
        private set
    var acceleration by mutableFloatStateOf(0f)
        private set
    var target by mutableFloatStateOf(initialValue)
        private set

    private var params: SpringParams = SereneDockPhysics.FollowSpring
    var isRunning by mutableStateOf(false)
        private set

    fun jumpTo(newValue: Float) {
        value = newValue
        target = newValue
        velocity = 0f
        acceleration = 0f
        isRunning = false
    }

    fun updateVelocity(v: Float) {
        velocity = v
        if (abs(v) > velocityTolerance) isRunning = true
    }

    fun springTo(newTarget: Float, spring: SpringParams = params) {
        target = newTarget
        params = spring
        if (!isRunning && (abs(value - target) > positionTolerance || abs(velocity) > velocityTolerance)) {
            isRunning = true
        }
    }

    fun step(dtSec: Float): Boolean {
        if (!isRunning) {
            acceleration = 0f
            return false
        }
        val dt = dtSec.coerceIn(0f, 0.05f)
        val x0 = value - target
        val v0 = velocity
        val k = params.stiffness
        val zeta = params.dampingRatio
        val omega0 = sqrt(k)
        val prevV = v0

        val x: Float
        val v: Float
        when {
            zeta < 0.9999f -> {
                val omegaD = omega0 * sqrt(1f - zeta * zeta)
                val decay = exp(-zeta * omega0 * dt)
                val c1 = x0
                val c2 = (v0 + zeta * omega0 * x0) / omegaD
                val cosT = cos(omegaD * dt)
                val sinT = sin(omegaD * dt)
                x = decay * (c1 * cosT + c2 * sinT)
                v = decay * (
                    (-zeta * omega0 * c1 + omegaD * c2) * cosT +
                        (-zeta * omega0 * c2 - omegaD * c1) * sinT
                    )
            }
            zeta <= 1.0001f -> {
                val decay = exp(-omega0 * dt)
                val c1 = x0
                val c2 = v0 + omega0 * x0
                x = decay * (c1 + c2 * dt)
                v = decay * (c2 - omega0 * (c1 + c2 * dt))
            }
            else -> {
                val r = sqrt(zeta * zeta - 1f)
                val r1 = -omega0 * (zeta - r)
                val r2 = -omega0 * (zeta + r)
                val c2 = (v0 - r1 * x0) / (r2 - r1)
                val c1 = x0 - c2
                val e1 = exp(r1 * dt)
                val e2 = exp(r2 * dt)
                x = c1 * e1 + c2 * e2
                v = c1 * r1 * e1 + c2 * r2 * e2
            }
        }

        if (abs(x) <= positionTolerance && abs(v) <= velocityTolerance) {
            value = target
            velocity = 0f
            acceleration = 0f
            isRunning = false
            return false
        }

        value = target + x
        velocity = v
        acceleration = if (dt > 0.0001f) (v - prevV) / dt else 0f
        return true
    }
}
