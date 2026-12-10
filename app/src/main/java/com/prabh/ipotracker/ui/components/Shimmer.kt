package com.prabh.ipotracker.ui.components

import android.provider.Settings
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prabh.ipotracker.ui.theme.AppTheme
import com.prabh.ipotracker.ui.theme.Radii
import com.prabh.ipotracker.ui.theme.Sizes
import com.prabh.ipotracker.ui.theme.Spacing

/**
 * True when the user has turned animations off system-wide (Developer options, or the accessibility
 * "remove animations" setting).
 */
@Composable
private fun animationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) != 0f
        }.getOrDefault(true)
    }
}

/** Sweeping-highlight placeholder. */
fun Modifier.shimmer(shape: Shape = RoundedCornerShape(Radii.sm)): Modifier = composed {
    val colors = AppTheme.semantic
    val animate = animationsEnabled()

    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer-progress",
    )

    this
        .clip(shape)
        .drawWithCache {
            val width = size.width
            val sweep = width * 1.4f
            val start = -sweep + (width + sweep) * progress

            val brush = if (animate) {
                Brush.linearGradient(
                    colors = listOf(
                        colors.shimmerBase,
                        colors.shimmerHighlight,
                        colors.shimmerBase,
                    ),
                    start = Offset(start, 0f),
                    end = Offset(start + sweep, size.height),
                )
            } else {
                Brush.linearGradient(listOf(colors.shimmerBase, colors.shimmerBase))
            }

            onDrawBehind { drawRect(brush) }
        }
}

/** A single placeholder block. */
@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    height: Dp = 14.dp,
    widthFraction: Float = 1f,
    shape: Shape = RoundedCornerShape(Radii.sm),
) {
    Box(
        modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .shimmer(shape),
    )
}

/** Placeholder matching the geometry of [IpoCard]. */
@Composable
fun IpoCardSkeleton(modifier: Modifier = Modifier) {
    SurfaceCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(Sizes.logo)
                        .shimmer(RoundedCornerShape(Radii.md)),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    SkeletonBox(height = 16.dp, widthFraction = 0.7f)
                    SkeletonBox(height = 12.dp, widthFraction = 0.4f)
                }
                Box(
                    Modifier
                        .width(56.dp)
                        .height(24.dp)
                        .shimmer(RoundedCornerShape(Radii.pill)),
                )
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(Sizes.hairline)
                    .background(AppTheme.semantic.hairline),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xxl)) {
                repeat(3) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                    ) {
                        SkeletonBox(height = 10.dp, widthFraction = 0.6f)
                        SkeletonBox(height = 15.dp, widthFraction = 0.85f)
                    }
                }
            }
        }
    }
}

/** A screenful of card skeletons. */
@Composable
fun IpoListSkeleton(count: Int = 5, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        repeat(count) { IpoCardSkeleton() }
    }
}
