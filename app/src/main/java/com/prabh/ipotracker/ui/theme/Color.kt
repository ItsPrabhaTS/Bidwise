package com.prabh.ipotracker.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Palette. */
object AppColors {

    // --- Brand ---
    val IndigoLight = Color(0xFF4B57E8)
    val IndigoDark = Color(0xFF9AA2FF)
    val IndigoContainerLight = Color(0xFFE3E5FF)
    val IndigoContainerDark = Color(0xFF262C58)

    val TealLight = Color(0xFF0E7490)
    val TealDark = Color(0xFF67D3F0)

    // --- Light surfaces ---
    val LightBackground = Color(0xFFF6F7FB)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceVariant = Color(0xFFEDF0F6)
    val LightOutline = Color(0xFFDDE2EC)
    val LightOnSurface = Color(0xFF0E1320)
    val LightOnSurfaceVariant = Color(0xFF5B6577)

    // --- Dark surfaces ---
    val DarkBackground = Color(0xFF0A0D14)
    val DarkSurface = Color(0xFF121826)
    val DarkSurfaceVariant = Color(0xFF1B2333)
    val DarkOutline = Color(0xFF283142)
    val DarkOnSurface = Color(0xFFE9ECF4)
    val DarkOnSurfaceVariant = Color(0xFF97A1B5)

    // --- Semantic: money ---
    // Deliberately not derived from the brand hue.
    val GainLight = Color(0xFF07784F)
    val GainDark = Color(0xFF34D399)
    val GainContainerLight = Color(0xFFD8F5E7)
    val GainContainerDark = Color(0xFF10362A)

    val LossLight = Color(0xFFC0342B)
    val LossDark = Color(0xFFFF7A70)
    val LossContainerLight = Color(0xFFFDE4E1)
    val LossContainerDark = Color(0xFF3D1F1C)

    val WarningLight = Color(0xFF9A5B00)
    val WarningDark = Color(0xFFFBBF5B)
    val WarningContainerLight = Color(0xFFFDEBD2)
    val WarningContainerDark = Color(0xFF382812)

    val InfoLight = Color(0xFF1D4ED8)
    val InfoDark = Color(0xFF8FB2FF)

    val NeutralLight = Color(0xFF5B6577)
    val NeutralDark = Color(0xFF97A1B5)

    val ErrorLight = Color(0xFFB3261E)
    val ErrorDark = Color(0xFFFFB4AB)
}

/** Colours that carry domain meaning. */
@Immutable
data class SemanticColors(
    val gain: Color,
    val onGain: Color,
    val gainContainer: Color,
    val loss: Color,
    val onLoss: Color,
    val lossContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val info: Color,
    val neutral: Color,
    /** Hairline card/divider stroke - the main depth cue in this design. */
    val hairline: Color,
    /** Chart ink, ordered so adjacent series stay distinguishable. */
    val chartSeries: List<Color>,
    val shimmerBase: Color,
    val shimmerHighlight: Color,
    /** Three-stop hero gradient and its content colour; derived from the active scheme in AppTheme. */
    val heroStart: Color = Color.Unspecified,
    val heroMid: Color = Color.Unspecified,
    val heroEnd: Color = Color.Unspecified,
    val onHero: Color = Color.Unspecified,
) {
    /** Green for a rise, red for a fall, neutral when there is nothing to compare. */
    fun forDelta(value: Double?): Color = when {
        value == null -> neutral
        value > 0.0 -> gain
        value < 0.0 -> loss
        else -> neutral
    }

    /** Subscription heat. */
    fun forSubscription(times: Double?): Color = when {
        times == null -> neutral
        times >= 10.0 -> gain
        times >= 1.0 -> info
        else -> warning
    }
}

val LightSemanticColors = SemanticColors(
    gain = AppColors.GainLight,
    onGain = Color.White,
    gainContainer = AppColors.GainContainerLight,
    loss = AppColors.LossLight,
    onLoss = Color.White,
    lossContainer = AppColors.LossContainerLight,
    warning = AppColors.WarningLight,
    warningContainer = AppColors.WarningContainerLight,
    info = AppColors.InfoLight,
    neutral = AppColors.NeutralLight,
    hairline = AppColors.LightOutline,
    chartSeries = listOf(
        AppColors.IndigoLight,
        AppColors.TealLight,
        AppColors.WarningLight,
        AppColors.GainLight,
        AppColors.LossLight,
        Color(0xFF7C3AED),
    ),
    shimmerBase = Color(0xFFE7EAF1),
    shimmerHighlight = Color(0xFFF6F8FC),
)

val DarkSemanticColors = SemanticColors(
    gain = AppColors.GainDark,
    onGain = Color(0xFF04231A),
    gainContainer = AppColors.GainContainerDark,
    loss = AppColors.LossDark,
    onLoss = Color(0xFF2B0F0C),
    lossContainer = AppColors.LossContainerDark,
    warning = AppColors.WarningDark,
    warningContainer = AppColors.WarningContainerDark,
    info = AppColors.InfoDark,
    neutral = AppColors.NeutralDark,
    hairline = AppColors.DarkOutline,
    chartSeries = listOf(
        AppColors.IndigoDark,
        AppColors.TealDark,
        AppColors.WarningDark,
        AppColors.GainDark,
        AppColors.LossDark,
        Color(0xFFC4A2FF),
    ),
    shimmerBase = Color(0xFF1A2130),
    shimmerHighlight = Color(0xFF252E40),
)

val LocalAppColors = staticCompositionLocalOf { LightSemanticColors }

internal val LightScheme = lightColorScheme(
    primary = AppColors.IndigoLight,
    onPrimary = Color.White,
    primaryContainer = AppColors.IndigoContainerLight,
    onPrimaryContainer = Color(0xFF161B4D),
    secondary = Color(0xFF515B78),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDE1F5),
    onSecondaryContainer = Color(0xFF0E1631),
    tertiary = AppColors.TealLight,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD3F1FA),
    onTertiaryContainer = Color(0xFF032530),
    background = AppColors.LightBackground,
    onBackground = AppColors.LightOnSurface,
    surface = AppColors.LightSurface,
    onSurface = AppColors.LightOnSurface,
    surfaceVariant = AppColors.LightSurfaceVariant,
    onSurfaceVariant = AppColors.LightOnSurfaceVariant,
    surfaceContainer = Color(0xFFF1F3F9),
    surfaceContainerHigh = Color(0xFFEAEDF5),
    surfaceContainerHighest = Color(0xFFE4E8F1),
    surfaceContainerLow = Color(0xFFF8F9FC),
    surfaceContainerLowest = Color.White,
    outline = AppColors.LightOutline,
    outlineVariant = Color(0xFFE8ECF3),
    error = AppColors.ErrorLight,
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    scrim = Color(0xFF000000),
)

internal val DarkScheme = darkColorScheme(
    primary = AppColors.IndigoDark,
    onPrimary = Color(0xFF10163A),
    primaryContainer = AppColors.IndigoContainerDark,
    onPrimaryContainer = Color(0xFFE0E3FF),
    secondary = Color(0xFFB9C1E4),
    onSecondary = Color(0xFF232B47),
    secondaryContainer = Color(0xFF39415F),
    onSecondaryContainer = Color(0xFFDDE1F5),
    tertiary = AppColors.TealDark,
    onTertiary = Color(0xFF00303F),
    tertiaryContainer = Color(0xFF08475A),
    onTertiaryContainer = Color(0xFFD3F1FA),
    background = AppColors.DarkBackground,
    onBackground = AppColors.DarkOnSurface,
    surface = AppColors.DarkSurface,
    onSurface = AppColors.DarkOnSurface,
    surfaceVariant = AppColors.DarkSurfaceVariant,
    onSurfaceVariant = AppColors.DarkOnSurfaceVariant,
    surfaceContainer = Color(0xFF161D2C),
    surfaceContainerHigh = Color(0xFF1D2534),
    surfaceContainerHighest = Color(0xFF242D3E),
    surfaceContainerLow = Color(0xFF0F1420),
    surfaceContainerLowest = Color(0xFF070A11),
    outline = AppColors.DarkOutline,
    outlineVariant = Color(0xFF1F2736),
    error = AppColors.ErrorDark,
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    scrim = Color(0xFF000000),
)
