package com.prabh.ipotracker.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A 4dp rhythm. */
object Spacing {
    val xxs: Dp = 2.dp
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 20.dp
    val xxl: Dp = 24.dp
    val xxxl: Dp = 32.dp
    val huge: Dp = 48.dp

    /** Horizontal page inset on a phone. */
    val screenHorizontal: Dp = 16.dp

    /** Clearance so list content is never trapped behind the bottom bar. */
    val bottomBarClearance: Dp = 96.dp
}

object Radii {
    val sm: Dp = 10.dp
    val md: Dp = 14.dp
    val lg: Dp = 18.dp
    val xl: Dp = 24.dp
    val pill: Dp = 999.dp
}

object Elevations {
    val flat: Dp = 0.dp
    val card: Dp = 1.dp
    val raised: Dp = 3.dp
    val sheet: Dp = 8.dp
}

object Sizes {
    /** Android's minimum touch target. */
    val minTouchTarget: Dp = 48.dp
    val logo: Dp = 44.dp
    val logoLarge: Dp = 56.dp
    val iconSm: Dp = 16.dp
    val iconMd: Dp = 20.dp
    val iconLg: Dp = 24.dp
    val hairline: Dp = 1.dp

    val chartHeight: Dp = 180.dp
    val chartHeightCompact: Dp = 120.dp
    val sparklineHeight: Dp = 40.dp

    /** Content stops widening past this on tablets - long lines are hard to scan. */
    val maxContentWidth: Dp = 640.dp
}

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(Radii.sm),
    small = RoundedCornerShape(Radii.md),
    medium = RoundedCornerShape(Radii.lg),
    large = RoundedCornerShape(Radii.xl),
    extraLarge = RoundedCornerShape(28.dp),
)

object MotionTokens {
    /** Micro-interactions. */
    const val FAST_MS = 150
    const val MEDIUM_MS = 250
    const val SLOW_MS = 400

    /** Exits run shorter than entrances so dismissals feel immediate. */
    const val EXIT_MS = 180

    /** Per-item delay when a list staggers in. */
    const val STAGGER_MS = 35
}
