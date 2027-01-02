package dev.purpose.serenade.design.components

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.invalidatePlacement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.purpose.serenade.design.theme.AnimationPreset
import dev.purpose.serenade.design.theme.SereneMotionState
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.tanh
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private fun readReducedMotionSetting(context: Context): Boolean {
    if (SereneMotionState.preset == AnimationPreset.OFF ||
        SereneMotionState.preset == AnimationPreset.REDUCED
    ) {
        return true
    }
    return try {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    } catch (_: Throwable) {
        false
    }
}

private val PressSpatialSpring get() = dev.purpose.serenade.design.theme.SereneMotion.TouchSpring
private val ReleaseSpatialSpring get() = dev.purpose.serenade.design.theme.SereneMotion.SettleSpring
private val EffectsFastSpring get() = dev.purpose.serenade.design.theme.SereneMotion.TouchSpring

internal data class TactileCapsuleTransform(
    val translationX: Float,
    val translationY: Float,
    val scaleX: Float,
    val scaleY: Float,
)

/**
 * Anchored omni-directional liquid-glass stretch physics:
 * - tight translation anchor (mostly stays put instead of floating away)
 * - pronounced area-preserving elastic stretch along the actual 2D pull vector
 */
internal fun computeTactileCapsuleTransform(
    pressed: Boolean,
    dragDeltaX: Float,
    dragDeltaY: Float,
    @Suppress("UNUSED_PARAMETER") widthPx: Float,
    pressScale: Float = 1.10f,
    maxDragPx: Float = 10f,
    dragFalloffPx: Float = 96f,
): TactileCapsuleTransform {
    val safeFalloff = dragFalloffPx.coerceAtLeast(1f)
    // Keep displacement subtle so the element feels physically anchored in place.
    val anchorMaxPx = (maxDragPx * 0.42f).coerceAtMost(14f)
    val tx = if (pressed) anchorMaxPx * tanh((dragDeltaX / safeFalloff).toDouble()).toFloat() else 0f
    val ty = if (pressed) anchorMaxPx * tanh((dragDeltaY / safeFalloff).toDouble()).toFloat() else 0f
    val grow = if (pressed) pressScale else 1f
    val pullX = if (pressed) tanh((abs(dragDeltaX) / safeFalloff).toDouble()).toFloat() else 0f
    val pullY = if (pressed) tanh((abs(dragDeltaY) / safeFalloff).toDouble()).toFloat() else 0f
    // Pronounced elastic stretch along pull axis with gentle orthogonal squash.
    val stretchX = pullX * 0.16f - pullY * 0.06f
    val stretchY = pullY * 0.16f - pullX * 0.06f
    val sx = (grow * (1f + stretchX)).coerceIn(0.86f, 1.34f)
    val sy = (grow * (1f + stretchY)).coerceIn(0.86f, 1.34f)
    return TactileCapsuleTransform(
        translationX = tx,
        translationY = ty,
        scaleX = sx,
        scaleY = sy,
    )
}

/**
 * Zero-recomposition tactile liquid-glass capsule modifier backed by [Modifier.Node].
 * Uses [PointerEventPass.Initial] so `clickable`, haptics, and accessibility continue working.
 * Set [consumeDrag] = true on standalone playful controls (like the `⋯` button) so dragging
 * them never leaks into a parent container's swipe/drag gesture.
 */
fun Modifier.sereneTactileCapsule(
    enabled: Boolean = true,
    shape: Shape,
    pressScale: Float = 1.07f,
    maxDragDp: Float = 9f,
    glowColor: Color = Color.White,
    glowAlpha: Float = 0.24f,
    consumeDrag: Boolean = false,
): Modifier {
    if (!enabled) return this
    return this then TactileCapsuleElement(
        shape = shape,
        pressScale = pressScale,
        maxDragDp = maxDragDp,
        glowColor = glowColor,
        glowAlpha = glowAlpha,
        consumeDrag = consumeDrag,
    )
}

private data class TactileCapsuleElement(
    val shape: Shape,
    val pressScale: Float,
    val maxDragDp: Float,
    val glowColor: Color,
    val glowAlpha: Float,
    val consumeDrag: Boolean,
) : ModifierNodeElement<TactileCapsuleNode>() {
    override fun create(): TactileCapsuleNode = TactileCapsuleNode(
        shape = shape,
        pressScale = pressScale,
        maxDragDp = maxDragDp,
        glowColor = glowColor,
        glowAlpha = glowAlpha,
        consumeDrag = consumeDrag,
    )

    override fun update(node: TactileCapsuleNode) {
        node.updateParams(
            shape = shape,
            pressScale = pressScale,
            maxDragDp = maxDragDp,
            glowColor = glowColor,
            glowAlpha = glowAlpha,
            consumeDrag = consumeDrag,
        )
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "sereneTactileCapsule"
        properties["shape"] = shape
        properties["pressScale"] = pressScale
        properties["maxDragDp"] = maxDragDp
        properties["glowColor"] = glowColor
        properties["glowAlpha"] = glowAlpha
        properties["consumeDrag"] = consumeDrag
    }
}

private class TactileCapsuleNode(
    private var shape: Shape,
    private var pressScale: Float,
    private var maxDragDp: Float,
    private var glowColor: Color,
    private var glowAlpha: Float,
    private var consumeDrag: Boolean,
) : DelegatingNode(),
    LayoutModifierNode,
    DrawModifierNode,
    CompositionLocalConsumerModifierNode {

    private var pointerPosState = androidx.compose.runtime.mutableStateOf(Offset.Unspecified)
    private var widthPx: Float = 0f
    private var isPressed: Boolean = false
    private var reducedMotion: Boolean = false
    private var maxDragPx: Float = 0f
    private var falloffPx: Float = 1f

    private val animTx = Animatable(0f)
    private val animTy = Animatable(0f)
    private val animSx = Animatable(1f)
    private val animSy = Animatable(1f)
    private val animGlow = Animatable(0f)
    private var releaseTxJob: Job? = null
    private var releaseTyJob: Job? = null
    private var releaseSxJob: Job? = null
    private var releaseSyJob: Job? = null
    private var releaseGlowJob: Job? = null

    @Suppress("unused")
    private val pointerInputNode = delegate(
        SuspendingPointerInputModifierNode {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                // Cancel any lingering release animations so press #2, #3, ... always track immediately
                releaseTxJob?.cancel()
                releaseTyJob?.cancel()
                releaseSxJob?.cancel()
                releaseSyJob?.cancel()
                releaseGlowJob?.cancel()

                reducedMotion = readReducedMotionSetting(currentValueOf(LocalContext))
                val startPos = down.position
                pointerPosState.value = startPos
                isPressed = true
                invalidatePlacement()
                invalidateDraw()

                val glowJob: Job = coroutineScope.launch {
                    animGlow.animateTo(glowAlpha, EffectsFastSpring)
                }
                var pressSxJob: Job? = null
                var pressSyJob: Job? = null
                var dragSnapJob: Job? = null
                if (!reducedMotion) {
                    val t = computeTactileCapsuleTransform(
                        pressed = true,
                        dragDeltaX = 0f,
                        dragDeltaY = 0f,
                        widthPx = widthPx,
                        pressScale = pressScale,
                        maxDragPx = maxDragPx,
                        dragFalloffPx = falloffPx,
                    )
                    pressSxJob = coroutineScope.launch { animSx.animateTo(t.scaleX, PressSpatialSpring) }
                    pressSyJob = coroutineScope.launch { animSy.animateTo(t.scaleY, PressSpatialSpring) }
                }
                try {
                    var dragSlopPassed = false
                    val dragSlopPx = (maxDragPx * 0.25f).coerceIn(4f, 12f)
                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        pointerPosState.value = change.position
                        invalidateDraw()
                        val d = change.position - startPos
                        if (consumeDrag) {
                            if (!dragSlopPassed && hypot(d.x, d.y) > dragSlopPx) {
                                dragSlopPassed = true
                            }
                            if (dragSlopPassed) {
                                change.consume()
                            }
                        }
                        if (!reducedMotion) {
                            val t = computeTactileCapsuleTransform(
                                pressed = true,
                                dragDeltaX = d.x,
                                dragDeltaY = d.y,
                                widthPx = widthPx,
                                pressScale = pressScale,
                                maxDragPx = maxDragPx,
                                dragFalloffPx = falloffPx,
                            )
                            val pressStillSettling = pressSxJob?.isActive == true || pressSyJob?.isActive == true
                            dragSnapJob?.cancel()
                            dragSnapJob = coroutineScope.launch {
                                animTx.snapTo(t.translationX)
                                animTy.snapTo(t.translationY)
                                // Keep PressSpatialSpring converging on micro-jitter instead of snapping scale
                                if (!pressStillSettling) {
                                    animSx.snapTo(t.scaleX)
                                    animSy.snapTo(t.scaleY)
                                }
                            }
                        }
                    }
                } finally {
                    isPressed = false
                    invalidatePlacement()
                    invalidateDraw()
                    pressSxJob?.cancel()
                    pressSyJob?.cancel()
                    dragSnapJob?.cancel()
                    glowJob.cancel()
                    releaseGlowJob = coroutineScope.launch { animGlow.animateTo(0f, EffectsFastSpring) }
                    if (!reducedMotion) {
                        releaseTxJob = coroutineScope.launch { animTx.animateTo(0f, ReleaseSpatialSpring) }
                        releaseTyJob = coroutineScope.launch { animTy.animateTo(0f, ReleaseSpatialSpring) }
                        releaseSxJob = coroutineScope.launch { animSx.animateTo(1f, ReleaseSpatialSpring) }
                        releaseSyJob = coroutineScope.launch { animSy.animateTo(1f, ReleaseSpatialSpring) }
                    }
                }
            }
        },
    )

    override fun onDetach() {
        isPressed = false
        pointerPosState.value = Offset.Unspecified
        releaseTxJob?.cancel()
        releaseTyJob?.cancel()
        releaseSxJob?.cancel()
        releaseSyJob?.cancel()
        releaseGlowJob?.cancel()
    }

    override fun onReset() {
        isPressed = false
        pointerPosState.value = Offset.Unspecified
        releaseTxJob?.cancel()
        releaseTyJob?.cancel()
        releaseSxJob?.cancel()
        releaseSyJob?.cancel()
        releaseGlowJob?.cancel()
        super.onReset()
    }

    fun updateParams(
        shape: Shape,
        pressScale: Float,
        maxDragDp: Float,
        glowColor: Color,
        glowAlpha: Float,
        consumeDrag: Boolean,
    ) {
        val needsRedraw = this.glowColor != glowColor || this.glowAlpha != glowAlpha
        val needsPlacement = this.shape != shape ||
            this.pressScale != pressScale ||
            this.maxDragDp != maxDragDp ||
            this.consumeDrag != consumeDrag
        this.shape = shape
        this.pressScale = pressScale
        this.maxDragDp = maxDragDp
        this.glowColor = glowColor
        this.glowAlpha = glowAlpha
        this.consumeDrag = consumeDrag
        if (isAttached) {
            if (needsPlacement) invalidatePlacement()
            if (needsRedraw) invalidateDraw()
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        maxDragPx = maxDragDp.dp.toPx()
        falloffPx = 48.dp.toPx()
        val placeable = measurable.measure(constraints)
        widthPx = placeable.width.toFloat()
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(
                x = 0,
                y = 0,
                zIndex = if (isPressed) 1f else 0f,
            ) {
                translationX = animTx.value
                translationY = animTy.value
                scaleX = animSx.value
                scaleY = animSy.value
                clip = true
                this.shape = this@TactileCapsuleNode.shape
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val g = animGlow.value
        val raw = pointerPosState.value
        if (g > 0.005f && raw != Offset.Unspecified) {
            val clamped = Offset(
                x = raw.x.coerceIn(0f, size.width),
                y = raw.y.coerceIn(0f, size.height),
            )
            val outline = shape.createOutline(size, layoutDirection, this)
            // Crisp finger-tracking optical spot (stays localized even on compact 44dp circular buttons).
            val radius = (size.minDimension * 0.68f).coerceAtMost(size.maxDimension * 0.48f).coerceAtLeast(30f)
            drawOutline(
                outline = outline,
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to glowColor.copy(alpha = (g * 1.15f).coerceAtMost(0.55f)),
                        0.48f to glowColor.copy(alpha = g * 0.42f),
                        1.0f to Color.Transparent,
                    ),
                    center = clamped,
                    radius = radius,
                ),
            )
        }
    }
}
