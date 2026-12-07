package me.rerere.rikkahub.ui.theme.presets

import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import me.rerere.rikkahub.ui.theme.PresetTheme

internal const val CLAUDE_ANDROID_THEME_ID = "claude-android"

private val lightCanvas = Color(0xFFF0EFEC)
private val lightInk = Color(0xFF0B0B0B)
private val darkCanvas = Color(0xFF0D0D0D)
private val darkInk = Color(0xFFF0EFEC)
private val clayLight = Color(0xFFBA5B3C)
private val clayDark = Color(0xFFEC835A)
private val clayContainerLight = Color(0xFFF9ECE7)
private val clayContainerDark = Color(0xFF371407)
private val clayInkLight = Color(0xFF863311)
private val clayInkDark = Color(0xFFF4AE94)
private val blueLight = Color(0xFF184F95)
private val blueDark = Color(0xFF6DA7EC)
private val blueContainerLight = Color(0xFFE7F1FB)
private val blueContainerDark = Color(0xFF032042)
private val blueInkDark = Color(0xFF9EC5F4)

internal val ClaudeAndroidThemePreset by lazy {
    PresetTheme(
        id = CLAUDE_ANDROID_THEME_ID,
        name = { Text("Claude Android") },
        standardLight = lightColorScheme(
            primary = clayLight,
            onPrimary = Color.White,
            primaryContainer = clayContainerLight,
            onPrimaryContainer = clayInkLight,
            inversePrimary = clayDark,
            secondary = Color(0xFF52514E),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFE7E6E1),
            onSecondaryContainer = lightInk,
            tertiary = blueLight,
            onTertiary = Color.White,
            tertiaryContainer = blueContainerLight,
            onTertiaryContainer = blueLight,
            background = lightCanvas,
            onBackground = lightInk,
            surface = Color(0xFFF6F6F4),
            onSurface = lightInk,
            surfaceVariant = Color(0xFFEDECE8),
            onSurfaceVariant = Color(0xFF52514E),
            surfaceTint = clayLight,
            inverseSurface = Color(0xFF20201F),
            inverseOnSurface = darkInk,
            error = Color(0xFF8E2626),
            onError = Color.White,
            errorContainer = Color(0xFFFBEBEB),
            onErrorContainer = Color(0xFF8E2626),
            outline = Color(0xFF6D6B67),
            outlineVariant = Color(0xFFE1E0D9),
            scrim = Color.Black,
            surfaceBright = Color(0xFFFCFCFB),
            surfaceDim = Color(0xFFE7E6E1),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFF9F9F7),
            surfaceContainer = lightCanvas,
            surfaceContainerHigh = Color(0xFFEDECE8),
            surfaceContainerHighest = Color(0xFFE7E6E1),
            primaryFixed = clayContainerLight,
            primaryFixedDim = clayInkDark,
            onPrimaryFixed = clayContainerDark,
            onPrimaryFixedVariant = clayInkLight,
            secondaryFixed = Color(0xFFF3F3F0),
            secondaryFixedDim = Color(0xFFE1E0D9),
            onSecondaryFixed = lightInk,
            onSecondaryFixedVariant = Color(0xFF52514E),
            tertiaryFixed = blueContainerLight,
            tertiaryFixedDim = blueInkDark,
            onTertiaryFixed = blueContainerDark,
            onTertiaryFixedVariant = blueLight,
        ),
        standardDark = darkColorScheme(
            primary = clayDark,
            onPrimary = clayContainerDark,
            primaryContainer = clayContainerDark,
            onPrimaryContainer = clayInkDark,
            inversePrimary = clayLight,
            secondary = Color(0xFFC3C2B7),
            onSecondary = Color(0xFF20201F),
            secondaryContainer = Color(0xFF2C2C2A),
            onSecondaryContainer = darkInk,
            tertiary = blueDark,
            onTertiary = blueContainerDark,
            tertiaryContainer = blueContainerDark,
            onTertiaryContainer = blueInkDark,
            background = darkCanvas,
            onBackground = darkInk,
            surface = Color(0xFF151515),
            onSurface = darkInk,
            surfaceVariant = Color(0xFF2C2C2A),
            onSurfaceVariant = Color(0xFFC3C2B7),
            surfaceTint = clayDark,
            inverseSurface = Color(0xFFF6F6F4),
            inverseOnSurface = lightInk,
            error = Color(0xFFEC7E7E),
            onError = Color(0xFF3C0E0E),
            errorContainer = Color(0xFF3C0E0E),
            onErrorContainer = Color(0xFFEC7E7E),
            outline = Color(0xFF898781),
            outlineVariant = Color(0xFF383835),
            scrim = Color.Black,
            surfaceBright = Color(0xFF383835),
            surfaceDim = Color(0xFF111111),
            surfaceContainerLowest = Color(0xFF0B0B0B),
            surfaceContainerLow = Color(0xFF151515),
            surfaceContainer = darkCanvas,
            surfaceContainerHigh = Color(0xFF20201F),
            surfaceContainerHighest = Color(0xFF2C2C2A),
            primaryFixed = clayContainerLight,
            primaryFixedDim = clayInkDark,
            onPrimaryFixed = clayContainerDark,
            onPrimaryFixedVariant = clayInkLight,
            secondaryFixed = Color(0xFFF3F3F0),
            secondaryFixedDim = Color(0xFFE1E0D9),
            onSecondaryFixed = lightInk,
            onSecondaryFixedVariant = Color(0xFF52514E),
            tertiaryFixed = blueContainerLight,
            tertiaryFixedDim = blueInkDark,
            onTertiaryFixed = blueContainerDark,
            onTertiaryFixedVariant = blueLight,
        ),
    )
}
