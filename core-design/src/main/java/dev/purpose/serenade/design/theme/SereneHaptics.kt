package dev.purpose.serenade.design.theme

import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Unified haptic feedback matrix with per-channel cooldowns (TODO.md §0.6).
 */
object SereneHaptics {
    @Volatile
    var enabled: Boolean = true

    const val COOLDOWN_TOGGLE_MS = 60L
    const val COOLDOWN_SEGMENT_TICK_MS = 45L
    const val COOLDOWN_GESTURE_MS = 120L
    const val COOLDOWN_CONFIRM_MS = 120L
    const val COOLDOWN_REJECT_MS = 150L

    private val lastFiredMs = HashMap<String, Long>(8)

    @Synchronized
    fun canFire(channel: String, cooldownMs: Long): Boolean {
        if (!enabled) return false
        val now = SystemClock.uptimeMillis()
        val prev = lastFiredMs[channel] ?: 0L
        if (now - prev < cooldownMs) return false
        lastFiredMs[channel] = now
        return true
    }

    fun resetCooldowns() {
        synchronized(this) { lastFiredMs.clear() }
    }
}

private fun View.performThrottledHaptic(channel: String, cooldownMs: Long, constant: Int) {
    if (!SereneHaptics.canFire(channel, cooldownMs)) return
    performHapticFeedback(constant)
}

fun View.performSereneToggle(checked: Boolean) {
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        if (checked) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF
    } else {
        HapticFeedbackConstants.CLOCK_TICK
    }
    performThrottledHaptic("toggle", SereneHaptics.COOLDOWN_TOGGLE_MS, constant)
}

fun View.performSereneConfirm() {
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.CONFIRM
    } else {
        HapticFeedbackConstants.LONG_PRESS
    }
    performThrottledHaptic("confirm", SereneHaptics.COOLDOWN_CONFIRM_MS, constant)
}

fun View.performSereneReject() {
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.REJECT
    } else {
        HapticFeedbackConstants.LONG_PRESS
    }
    performThrottledHaptic("reject", SereneHaptics.COOLDOWN_REJECT_MS, constant)
}

/** Fired synchronously with the first peak of the input error-shake curve. */
fun View.performSereneErrorShake() {
    performSereneReject()
}

/** Fired when a download transitions cleanly to the completed checkmark state. */
fun View.performSereneDownloadDone() {
    performSereneConfirm()
}

fun View.performSereneSegmentTick() {
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        HapticFeedbackConstants.SEGMENT_TICK
    } else {
        HapticFeedbackConstants.CLOCK_TICK
    }
    performThrottledHaptic("segment", SereneHaptics.COOLDOWN_SEGMENT_TICK_MS, constant)
}

fun View.performSereneSegmentFrequentTick() {
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
    } else {
        HapticFeedbackConstants.CLOCK_TICK
    }
    performThrottledHaptic("segment_freq", SereneHaptics.COOLDOWN_SEGMENT_TICK_MS, constant)
}

/** Tactile detent when the element picker locks onto a DOM node. */
fun View.performSerenePickerLock() {
    performSereneSegmentTick()
}

/** Subtle pulse when pull-to-refresh crosses its commit threshold (120ms cooldown). */
fun View.performSereneRefreshThreshold() {
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.GESTURE_START
    } else {
        HapticFeedbackConstants.CLOCK_TICK
    }
    performThrottledHaptic("gesture_start", SereneHaptics.COOLDOWN_GESTURE_MS, constant)
}

/** Crisp snap when a tab card is dismissed or closed (120ms cooldown). */
fun View.performSereneTabClose() {
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.GESTURE_END
    } else {
        HapticFeedbackConstants.CLOCK_TICK
    }
    performThrottledHaptic("gesture_end", SereneHaptics.COOLDOWN_GESTURE_MS, constant)
}

/** Distinct toggle haptic when switching between Normal and Private profile. */
fun View.performSerenePrivateSwitch(isPrivate: Boolean) {
    performSereneToggle(checked = isPrivate)
}
