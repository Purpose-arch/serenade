package dev.purpose.serenade.design.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.concurrent.ConcurrentHashMap

/**
 * Caches RoundedCornerShape instances by integer half-dp bucket to avoid allocations
 * inside draw/scroll hot paths (e.g. DepthStackTabSwitcher and PrismPopupPhysics).
 */
object SereneShapeCache {
    private val cache = ConcurrentHashMap<Int, RoundedCornerShape>(32)

    fun rounded(radius: Dp): RoundedCornerShape {
        val bucket = (radius.value * 2f).toInt().coerceIn(0, 256)
        return cache.getOrPut(bucket) { RoundedCornerShape((bucket / 2f).dp) }
    }
}
