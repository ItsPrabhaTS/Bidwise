package com.prabh.ipotracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.prabh.ipotracker.core.util.Formatters
import com.prabh.ipotracker.domain.model.IpoBoard
import com.prabh.ipotracker.domain.model.IpoStatus
import com.prabh.ipotracker.ui.theme.AppTheme
import com.prabh.ipotracker.ui.theme.Radii
import com.prabh.ipotracker.ui.theme.Sizes

/** Lifecycle badge. */
@Composable
fun StatusBadge(status: IpoStatus, modifier: Modifier = Modifier) {
    val semantic = AppTheme.semantic
    val scheme = MaterialTheme.colorScheme

    val (container, content, icon: ImageVector) = when (status) {
        IpoStatus.OPEN -> Triple(semantic.gainContainer, semantic.gain, Icons.Rounded.RadioButtonChecked)
        IpoStatus.CLOSING_TODAY -> Triple(semantic.warningContainer, semantic.warning, Icons.Rounded.HourglassEmpty)
        IpoStatus.UPCOMING -> Triple(scheme.secondaryContainer, scheme.onSecondaryContainer, Icons.Rounded.Schedule)
        IpoStatus.ALLOTMENT -> Triple(scheme.tertiaryContainer, scheme.onTertiaryContainer, Icons.Rounded.CalendarToday)
        IpoStatus.LISTING_TODAY -> Triple(semantic.gainContainer, semantic.gain, Icons.Rounded.TrendingUp)
        IpoStatus.LISTED -> Triple(scheme.surfaceContainerHighest, scheme.onSurfaceVariant, Icons.Rounded.CheckCircle)
        IpoStatus.CLOSED -> Triple(scheme.surfaceContainerHighest, scheme.onSurfaceVariant, Icons.Rounded.CheckCircle)
        IpoStatus.UNKNOWN -> Triple(scheme.surfaceContainerHighest, scheme.onSurfaceVariant, Icons.Rounded.Schedule)
    }

    StatusPill(
        text = status.label,
        containerColor = container,
        contentColor = content,
        icon = icon,
        modifier = modifier,
    )
}

/** Mainboard vs SME. */
@Composable
fun BoardBadge(board: IpoBoard, modifier: Modifier = Modifier) {
    if (board == IpoBoard.UNKNOWN) return

    val semantic = AppTheme.semantic
    val scheme = MaterialTheme.colorScheme

    val (container, content) = when (board) {
        IpoBoard.SME -> semantic.warningContainer to semantic.warning
        else -> scheme.primaryContainer to scheme.onPrimaryContainer
    }

    StatusPill(
        text = board.label,
        containerColor = container,
        contentColor = content,
        modifier = modifier,
    )
}

/**
 * Company avatar: an asymmetric squircle (one tight corner) with a two-tone wash of the company's
 * tint and a shadow in the same hue.
 */
@Composable
fun CompanyLogo(
    companyName: String,
    modifier: Modifier = Modifier,
    logoUrl: String? = null,
    size: Dp = Sizes.logo,
) {
    val palette = AppTheme.semantic.chartSeries
    val tint = palette[(companyName.hashCode().mod(palette.size))]
    val compact = size < 40.dp
    val round = if (compact) 12.dp else 16.dp
    val tight = if (compact) 4.dp else 5.dp
    val shape = RoundedCornerShape(topStart = round, topEnd = round, bottomEnd = tight, bottomStart = round)
    val wash = Brush.linearGradient(listOf(tint.copy(alpha = 0.24f), tint.copy(alpha = 0.08f)))

    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = if (compact) 3.dp else 6.dp,
                shape = shape,
                ambientColor = tint.copy(alpha = 0.30f),
                spotColor = tint.copy(alpha = 0.40f),
            )
            // Opaque base first: a translucent wash alone would let the shadow show through.
            .background(MaterialTheme.colorScheme.surface)
            .background(wash),
        contentAlignment = Alignment.Center,
    ) {
        if (!logoUrl.isNullOrBlank()) {
            AsyncImage(
                model = logoUrl,
                contentDescription = null,
                modifier = Modifier.size(size),
            )
        } else {
            Text(
                text = Formatters.monogram(companyName),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = tint,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Small coloured dot used in chart legends and calendar day cells. */
@Composable
fun LegendDot(color: Color, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 8.dp) {
    Box(
        modifier
            .size(size)
            .background(color, RoundedCornerShape(Radii.pill)),
    )
}
