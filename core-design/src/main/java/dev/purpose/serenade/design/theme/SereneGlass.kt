package dev.purpose.serenade.design.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object SereneGlassTokens {
    const val SPECULAR_TOP_DEFAULT: Float = 0.08f
    const val SPECULAR_TOP_BUTTON: Float = 0.12f
    const val SPECULAR_TOP_CONTROL: Float = 0.14f

    const val RIM_TOP_ALPHA_DARK: Float = 0.15f
    const val RIM_BOTTOM_ALPHA_DARK: Float = 0.11f
    const val RIM_TOP_ALPHA_LIGHT: Float = 0.72f
    const val RIM_BOTTOM_ALPHA_LIGHT: Float = 0.60f

    val RimWidthDefault: Dp = 0.75.dp
    val BorderWidthRow: Dp = 0.65.dp

    fun rimTop(isDark: Boolean): Color =
        Color.White.copy(alpha = if (isDark) RIM_TOP_ALPHA_DARK else RIM_TOP_ALPHA_LIGHT)

    fun rimBottom(isDark: Boolean): Color =
        Color.White.copy(alpha = if (isDark) RIM_BOTTOM_ALPHA_DARK else RIM_BOTTOM_ALPHA_LIGHT)
}

/**
 * Frosted glass surface using `drawWithCache` (zero per-frame allocations).
 * Supports animated specular highlight shift for press, drag, and morph interactions.
 */
fun Modifier.sereneGlass(
    shape: Shape,
    fillColor: Color,
    rimTop: Color,
    rimBottom: Color,
    rimWidth: Dp = 0.75.dp,
    specularTopAlpha: Float = 0f,
    specularShiftFraction: Float = 0f,
): Modifier = this
    .clip(shape)
    .background(color = fillColor, shape = shape)
    .drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val strokePx = rimWidth.coerceAtMost(0.75.dp).toPx()
        val shiftX = size.width * 0.25f * specularShiftFraction.coerceIn(-1f, 1f)
        val rimBrush = Brush.linearGradient(
            colors = listOf(rimTop, rimBottom),
            start = Offset(shiftX, 0f),
            end = Offset(size.width - shiftX, size.height),
        )
        val specularBrush = if (specularTopAlpha > 0f) {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = specularTopAlpha.coerceIn(0f, 0.24f)),
                    Color.Transparent,
                ),
                startY = 0f,
                endY = size.height * 0.52f,
            )
        } else {
            null
        }
        onDrawWithContent {
            drawContent()
            if (specularBrush != null) {
                drawOutline(outline = outline, brush = specularBrush)
            }
            drawOutline(
                outline = outline,
                brush = rimBrush,
                style = Stroke(width = strokePx),
            )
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
