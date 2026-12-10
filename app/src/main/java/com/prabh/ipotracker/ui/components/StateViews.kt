package com.prabh.ipotracker.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.ui.theme.AppTheme
import com.prabh.ipotracker.ui.theme.Radii
import com.prabh.ipotracker.ui.theme.Sizes
import com.prabh.ipotracker.ui.theme.Spacing

/** Human-readable copy for a failure, with a recovery hint rather than a raw code. */
fun AppError.displayMessage(): String = when (this) {
    is AppError.Offline -> "You're offline. Showing the last saved data."
    is AppError.Timeout -> "The exchange took too long to respond."
    is AppError.RateLimited -> "The exchange is throttling requests. Try again shortly."
    is AppError.Http -> when {
        code == 401 || code == 403 -> "The exchange rejected the request. Pull to refresh to retry."
        code >= 500 -> "The exchange is having trouble right now."
        else -> "Couldn't load data (HTTP $code)."
    }
    is AppError.Parse -> "The exchange returned data in an unexpected format."
    is AppError.ProviderUnavailable -> reason
    is AppError.NoData -> "No data available yet."
    is AppError.Unknown -> detail ?: "Something went wrong."
}

/** Thin banner for a non-blocking problem. */
@Composable
fun InlineStatusBanner(
    visible: Boolean,
    message: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    onRetry: (() -> Unit)? = null,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        val semantic = AppTheme.semantic
        val container = if (isError) semantic.lossContainer else semantic.warningContainer
        val content = if (isError) semantic.loss else semantic.warning

        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.screenHorizontal, vertical = Spacing.xs)
                .background(container, RoundedCornerShape(Radii.md))
                .padding(horizontal = Spacing.md, vertical = Spacing.sm)
                .semantics { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(Sizes.iconMd),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = content,
                modifier = Modifier.weight(1f),
            )
            if (onRetry != null) {
                TextButton(onClick = onRetry) {
                    Text("Retry", style = MaterialTheme.typography.labelMedium, color = content)
                }
            }
        }
    }
}

/** Full-area state for "nothing here", with an action wherever one makes sense. */
@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.Inbox,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(
            modifier = Modifier
                .padding(bottom = Spacing.sm)
                .size(96.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Button(
                onClick = onAction,
                shape = CircleShape,
                modifier = Modifier.padding(top = Spacing.sm),
            ) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(Sizes.iconMd),
                )
                Text(
                    text = actionLabel,
                    modifier = Modifier.padding(start = Spacing.sm),
                )
            }
        }
    }
}

/** Explains that a data source is deliberately not wired up. */
@Composable
fun ProviderUnavailableCard(
    title: String,
    reason: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    SurfaceCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Sizes.iconMd),
                )
                Text(text = title, style = MaterialTheme.typography.titleSmall)
            }
            Text(
                text = reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (actionLabel != null && onAction != null) {
                TextButton(
                    onClick = onAction,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                ) {
                    Text(actionLabel, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

/** Blocking error, used when there is nothing cached to fall back on. */
@Composable
fun ErrorState(
    error: AppError,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
) {
    EmptyState(
        modifier = modifier,
        icon = if (error is AppError.Offline) Icons.Rounded.CloudOff else Icons.Rounded.ErrorOutline,
        title = if (error is AppError.Offline) "You're offline" else "Couldn't load",
        message = error.displayMessage(),
        actionLabel = if (error.isRetryable && onRetry != null) "Try again" else null,
        onAction = onRetry,
    )
}
