package dev.purpose.serenade.design.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Unified Design Law for Serenade (`Serene Design Code v2`).
 * Concentric radii: 24.dp outer, 16.dp inner, 10.dp small, 6.dp group inner, 3.dp gap.
 * Every screen, card, bar, sheet, and pill reads from here.
 */
object SereneTokens {
    val Space4 = 4.dp
    val Space8 = 8.dp
    val Space12 = 12.dp
    val Space16 = 16.dp
    val Space20 = 20.dp
    val Space24 = 24.dp

    val ScreenPaddingH = 16.dp
    val ScreenPaddingTop = 12.dp
    val GroupGap = 3.dp
    val SectionGap = 16.dp
    val ItemGap = 12.dp

    // Top / Bottom address bar geometry (unified across New Tab and all webpages)
    val AddressBarHeight = 64.dp
    val AddressCapsuleHeight = 44.dp
    val MenuCircleSize = 44.dp
    val TouchTargetMin = 48.dp

    // Cards & rows
    val CardPadding = 14.dp
    val RowPaddingH = 16.dp
    val RowPaddingV = 12.dp
    val RowMinHeight = 50.dp

    // Controls
    val SegmentedHeight = 44.dp
    val IconButtonSize = 44.dp
    val PillPaddingH = 14.dp
    val PillPaddingV = 8.dp

    /** Concentric inner radius law: R_inner = max(minRadius, R_outer - padding). */
    fun concentric(outer: Dp, padding: Dp, minRadius: Dp = 8.dp): Dp =
        (outer - padding).coerceAtLeast(minRadius)
}

object SereneShapes {
    val OuterRadius = 24.dp
    val InnerRadius = 16.dp
    val SmallRadius = 10.dp
    val GroupInnerRadius = 6.dp
    val GroupGap = SereneTokens.GroupGap

    val Outer = RoundedCornerShape(OuterRadius)
    val Inner = RoundedCornerShape(InnerRadius)
    val Small = RoundedCornerShape(SmallRadius)
    val Capsule = CircleShape

    private val DefaultGroupSingle: Shape = RoundedCornerShape(OuterRadius)
    private val DefaultGroupFirst: Shape = RoundedCornerShape(
        topStart = OuterRadius,
        topEnd = OuterRadius,
        bottomStart = GroupInnerRadius,
        bottomEnd = GroupInnerRadius,
    )
    private val DefaultGroupLast: Shape = RoundedCornerShape(
        topStart = GroupInnerRadius,
        topEnd = GroupInnerRadius,
        bottomStart = OuterRadius,
        bottomEnd = OuterRadius,
    )
    private val DefaultGroupMiddle: Shape = RoundedCornerShape(GroupInnerRadius)

    fun expressiveGroupShape(
        index: Int,
        count: Int,
        outer: Dp = OuterRadius,
        inner: Dp = GroupInnerRadius,
    ): Shape {
        if (outer == OuterRadius && inner == GroupInnerRadius) {
            return when {
                count <= 1 -> DefaultGroupSingle
                index == 0 -> DefaultGroupFirst
                index == count - 1 -> DefaultGroupLast
                else -> DefaultGroupMiddle
            }
        }
        return when {
            count <= 1 -> RoundedCornerShape(outer)
            index == 0 -> RoundedCornerShape(
                topStart = outer,
                topEnd = outer,
                bottomStart = inner,
                bottomEnd = inner,
            )
            index == count - 1 -> RoundedCornerShape(
                topStart = inner,
                topEnd = inner,
                bottomStart = outer,
                bottomEnd = outer,
            )
            else -> RoundedCornerShape(inner)
        }
    }
}
