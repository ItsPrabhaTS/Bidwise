package com.prabh.ipotracker.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext

/** Root theme. */
@Composable
fun AppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current

    val colorScheme: ColorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkScheme
        else -> LightScheme
    }

    // The hero gradient follows the scheme in use (brand or wallpaper colours) rather than a
    // fixed palette: deep containers in dark mode, the brand colours themselves in light mode.
    val semanticColors = (if (darkTheme) DarkSemanticColors else LightSemanticColors).let { base ->
        if (darkTheme) {
            base.copy(
                heroStart = colorScheme.primaryContainer,
                heroMid = lerp(colorScheme.primaryContainer, colorScheme.tertiaryContainer, 0.5f),
                heroEnd = colorScheme.tertiaryContainer,
                onHero = colorScheme.onPrimaryContainer,
            )
        } else {
            base.copy(
                heroStart = colorScheme.primary,
                heroMid = lerp(colorScheme.primary, colorScheme.tertiary, 0.5f),
                heroEnd = colorScheme.tertiary,
                onHero = colorScheme.onPrimary,
            )
        }
    }

    CompositionLocalProvider(LocalAppColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

/** Shorthand for the domain palette: `AppTheme.semantic.gain`. */
object AppTheme {
    val semantic: SemanticColors
        @Composable get() = LocalAppColors.current
}
