package me.rerere.rikkahub.ui.theme.presets

import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import me.rerere.rikkahub.R
import me.rerere.rikkahub.ui.theme.DarkSemanticColors
import me.rerere.rikkahub.ui.theme.LightSemanticColors
import me.rerere.rikkahub.ui.theme.PresetTheme

internal const val DefaultThemeId = "claude"

val ClaudeThemePreset by lazy {
    PresetTheme(
        id = DefaultThemeId,
        name = { Text(stringResource(R.string.theme_name_claude)) },
        standardLight = lightScheme,
        standardDark = darkScheme,
    )
}

private val ink = Color(0xFF282520)
// Match the window backgrounds in values/themes.xml and values-night/themes.xml.
private val paper = Color(0xFFF3F0EA)
private val charcoal = Color(0xFF1A1917)
private val chalk = Color(0xFFF1ECE4)
private val primaryFixed = Color(0xFFFFDACB)
private val primaryFixedDim = Color(0xFFF0B39B)
private val onPrimaryFixed = Color(0xFF371409)
private val secondaryFixed = Color(0xFFDCE9F3)
private val secondaryFixedDim = Color(0xFFB1CFE7)
private val onSecondaryFixed = Color(0xFF102B41)
private val tertiaryFixed = Color(0xFFF0E1C7)
private val tertiaryFixedDim = Color(0xFFDCC395)
private val onTertiaryFixed = Color(0xFF30220A)

private val lightScheme = lightColorScheme(
    primary = LightSemanticColors.terracotta.accent,
    onPrimary = Color(0xFFFFF9F4),
    primaryContainer = LightSemanticColors.terracotta.container,
    onPrimaryContainer = LightSemanticColors.terracotta.content,
    secondary = LightSemanticColors.info.accent,
    onSecondary = Color(0xFFF9FCFF),
    secondaryContainer = LightSemanticColors.info.container,
    onSecondaryContainer = LightSemanticColors.info.content,
    tertiary = LightSemanticColors.warning.accent,
    onTertiary = Color(0xFFFFFBF2),
    tertiaryContainer = LightSemanticColors.warning.container,
    onTertiaryContainer = LightSemanticColors.warning.content,
    error = LightSemanticColors.danger.accent,
    onError = Color(0xFFFFF9F7),
    errorContainer = LightSemanticColors.danger.container,
    onErrorContainer = LightSemanticColors.danger.content,
    background = paper,
    onBackground = ink,
    surface = Color(0xFFF7F4EF),
    onSurface = ink,
    surfaceVariant = Color(0xFFE8E2D9),
    onSurfaceVariant = Color(0xFF5D564C),
    outline = Color(0xFF857B70),
    outlineVariant = Color(0xFFD9D1C6),
    scrim = charcoal,
    inverseSurface = Color(0xFF36312B),
    inverseOnSurface = chalk,
    inversePrimary = DarkSemanticColors.terracotta.accent,
    surfaceTint = LightSemanticColors.terracotta.accent,
    surfaceDim = Color(0xFFE4DED4),
    surfaceBright = Color(0xFFFCFAF6),
    surfaceContainerLowest = Color(0xFFFFFCF8),
    surfaceContainerLow = Color(0xFFF8F5F0),
    surfaceContainer = Color(0xFFF0EBE3),
    surfaceContainerHigh = Color(0xFFEAE4DB),
    surfaceContainerHighest = Color(0xFFE4DDD2),
    primaryFixed = primaryFixed,
    primaryFixedDim = primaryFixedDim,
    onPrimaryFixed = onPrimaryFixed,
    onPrimaryFixedVariant = LightSemanticColors.terracotta.content,
    secondaryFixed = secondaryFixed,
    secondaryFixedDim = secondaryFixedDim,
    onSecondaryFixed = onSecondaryFixed,
    onSecondaryFixedVariant = LightSemanticColors.info.content,
    tertiaryFixed = tertiaryFixed,
    tertiaryFixedDim = tertiaryFixedDim,
    onTertiaryFixed = onTertiaryFixed,
    onTertiaryFixedVariant = LightSemanticColors.warning.content,
)

private val darkScheme = darkColorScheme(
    primary = DarkSemanticColors.terracotta.accent,
    onPrimary = Color(0xFF422015),
    primaryContainer = DarkSemanticColors.terracotta.container,
    onPrimaryContainer = DarkSemanticColors.terracotta.content,
    secondary = DarkSemanticColors.info.accent,
    onSecondary = Color(0xFF142E43),
    secondaryContainer = DarkSemanticColors.info.container,
    onSecondaryContainer = DarkSemanticColors.info.content,
    tertiary = DarkSemanticColors.warning.accent,
    onTertiary = Color(0xFF382A12),
    tertiaryContainer = DarkSemanticColors.warning.container,
    onTertiaryContainer = DarkSemanticColors.warning.content,
    error = DarkSemanticColors.danger.accent,
    onError = Color(0xFF451D1D),
    errorContainer = DarkSemanticColors.danger.container,
    onErrorContainer = DarkSemanticColors.danger.content,
    background = charcoal,
    onBackground = chalk,
    surface = Color(0xFF201E1B),
    onSurface = chalk,
    surfaceVariant = Color(0xFF3A352E),
    onSurfaceVariant = Color(0xFFC9BEB1),
    outline = Color(0xFF9C9082),
    outlineVariant = Color(0xFF48423A),
    scrim = Color(0xFF100F0D),
    inverseSurface = chalk,
    inverseOnSurface = ink,
    inversePrimary = LightSemanticColors.terracotta.accent,
    surfaceTint = DarkSemanticColors.terracotta.accent,
    surfaceDim = charcoal,
    surfaceBright = Color(0xFF39342E),
    surfaceContainerLowest = Color(0xFF151412),
    surfaceContainerLow = Color(0xFF24211E),
    surfaceContainer = Color(0xFF2A2723),
    surfaceContainerHigh = Color(0xFF302C27),
    surfaceContainerHighest = Color(0xFF38332D),
    primaryFixed = primaryFixed,
    primaryFixedDim = primaryFixedDim,
    onPrimaryFixed = onPrimaryFixed,
    onPrimaryFixedVariant = LightSemanticColors.terracotta.content,
    secondaryFixed = secondaryFixed,
    secondaryFixedDim = secondaryFixedDim,
    onSecondaryFixed = onSecondaryFixed,
    onSecondaryFixedVariant = LightSemanticColors.info.content,
    tertiaryFixed = tertiaryFixed,
    tertiaryFixedDim = tertiaryFixedDim,
    onTertiaryFixed = onTertiaryFixed,
    onTertiaryFixedVariant = LightSemanticColors.warning.content,
)
