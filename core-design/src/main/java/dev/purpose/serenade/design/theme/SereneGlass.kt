package dev.purpose.serenade.design.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object SereneGlassState {
    var enabled: Boolean by mutableStateOf(true)
}

object SereneGlassTokens {
    const val SPECULAR_TOP_DEFAULT: Float = 0.08f
    const val SPECULAR_TOP_BUTTON: Float = 0.12f
    const val SPECULAR_TOP_CONTROL: Float = 0.14f

    const val RIM_TOP_ALPHA_DARK: Float = 0.13f
    const val RIM_BOTTOM_ALPHA_DARK: Float = 0.03f
    const val RIM_TOP_ALPHA_LIGHT: Float = 0.72f
    const val RIM_BOTTOM_ALPHA_LIGHT: Float = 0.36f

    val RimWidthDefault: Dp = 0.75.dp
    val BorderWidthRow: Dp = 0.65.dp

    fun rimTop(isDark: Boolean): Color =
        Color.White.copy(alpha = if (isDark) RIM_TOP_ALPHA_DARK else RIM_TOP_ALPHA_LIGHT)

    fun rimBottom(isDark: Boolean): Color =
        Color.White.copy(alpha = if (isDark) RIM_BOTTOM_ALPHA_DARK else RIM_BOTTOM_ALPHA_LIGHT)
}

/**
 * Classic Safari frosted chrome surface using `drawWithCache`.
 * Clean translucent fill with a crisp 0.5dp hairline border — zero neon sheen/glint slop.
 */
fun Modifier.sereneGlass(
    shape: Shape,
    fillColor: Color,
    rimTop: Color,
    rimBottom: Color,
    rimWidth: Dp = 0.5.dp,
    specularTopAlpha: Float = 0f,
): Modifier {
    val glassOn = SereneGlassState.enabled
    return this
        .clip(shape)
        .background(color = fillColor, shape = shape)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val strokePx = rimWidth.coerceAtMost(0.75.dp).toPx()
            val rimBrush = if (glassOn) {
                Brush.verticalGradient(colors = listOf(rimTop, rimBottom))
            } else {
                null
            }
            onDrawWithContent {
                drawContent()
                if (rimBrush != null) {
                    drawOutline(
                        outline = outline,
                        brush = rimBrush,
                        style = Stroke(width = strokePx),
                    )
                }
            }
        }
}

/**
 * Matte row/card container. Intentionally omits `.clip(shape)` so child growing capsules
 * never get sliced by the parent bounds.
 */
fun Modifier.sereneRowSurface(
    shape: Shape,
    fillColor: Color,
    borderColor: Color = Color.Transparent,
    borderWidth: Dp = SereneGlassTokens.BorderWidthRow,
): Modifier = this
    .background(color = fillColor, shape = shape)
    .then(
        if (borderColor != Color.Transparent) {
            Modifier.border(borderWidth, borderColor, shape)
        } else {
            Modifier
        },
    )

@Composable
fun Modifier.sereneClickable(
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    return this.clickable(
        interactionSource = interactionSource,
        indication = null,
        enabled = enabled,
        onClick = onClick,
    )
}
