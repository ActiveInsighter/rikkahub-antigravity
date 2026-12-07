package me.rerere.rikkahub.ui.theme.presets

import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import me.rerere.rikkahub.R
import me.rerere.rikkahub.ui.theme.PresetTheme
import me.rerere.rikkahub.ui.theme.RikkaDesignTokens

/**
 * Claude 风格主题：
 * - 浅色模式：暖米白页面画布 (#F4F3EE) + 柔和象牙白阅读底色 (#F8F7F3) + 纯白抬升卡片 (#FFFFFF)，消除刺眼纯白。
 * - 深色模式：暖深炭黑 (#151514 / #181816) + 暖灰石卡片 (#222220)，低眩光高可读。
 * - 强调色：陶土橙 (#D97757) 作主品牌色，暖灰石作中性容器，沉稳交互蓝 (#256ABF / #6DA7EC) 作辅助交互点缀。
 */
val ClaudeThemePreset by lazy {
    PresetTheme(
        id = "claude",
        name = {
            Text(stringResource(id = R.string.theme_name_claude))
        },
        standardLight = lightScheme,
        standardDark = darkScheme,
    )
}

private val lightScheme = lightColorScheme(
    primary = RikkaDesignTokens.Brand.Terracotta,
    onPrimary = Color.White,
    primaryContainer = RikkaDesignTokens.Brand.TerracottaContainerLight,
    onPrimaryContainer = RikkaDesignTokens.Brand.OnTerracottaContainerLight,

    secondary = RikkaDesignTokens.Brand.WarmSlateLight,
    onSecondary = Color.White,
    secondaryContainer = RikkaDesignTokens.Brand.WarmSlateContainerLight,
    onSecondaryContainer = RikkaDesignTokens.Brand.OnWarmSlateContainerLight,

    tertiary = RikkaDesignTokens.Brand.InteractiveBlueLight,
    onTertiary = Color.White,
    tertiaryContainer = RikkaDesignTokens.Brand.InteractiveBlueContainerLight,
    onTertiaryContainer = RikkaDesignTokens.Brand.OnInteractiveBlueContainerLight,

    error = RikkaDesignTokens.Semantic.ErrorLight,
    onError = Color.White,
    errorContainer = RikkaDesignTokens.Semantic.ErrorContainerLight,
    onErrorContainer = RikkaDesignTokens.Semantic.OnErrorContainerLight,

    background = RikkaDesignTokens.Neutral.LightSurface,
    onBackground = RikkaDesignTokens.Neutral.LightTextPrimary,
    surface = RikkaDesignTokens.Neutral.LightSurface,
    onSurface = RikkaDesignTokens.Neutral.LightTextPrimary,
    surfaceVariant = RikkaDesignTokens.Neutral.LightContainerHigh,
    onSurfaceVariant = RikkaDesignTokens.Neutral.LightTextSecondary,

    outline = RikkaDesignTokens.Neutral.LightOutline,
    outlineVariant = RikkaDesignTokens.Neutral.LightOutlineVariant,
    scrim = Color.Black,

    inverseSurface = Color(0xFF2B2A27),
    inverseOnSurface = Color(0xFFF4F3EE),
    inversePrimary = RikkaDesignTokens.Brand.TerracottaDark,

    surfaceDim = RikkaDesignTokens.Neutral.LightSurfaceDim,
    surfaceBright = RikkaDesignTokens.Neutral.LightCard,
    surfaceContainerLowest = RikkaDesignTokens.Neutral.LightContainerLowest,
    surfaceContainerLow = RikkaDesignTokens.Neutral.LightContainerLow,
    surfaceContainer = RikkaDesignTokens.Neutral.LightContainer,
    surfaceContainerHigh = RikkaDesignTokens.Neutral.LightContainerHigh,
    surfaceContainerHighest = RikkaDesignTokens.Neutral.LightContainerHighest,
)

private val darkScheme = darkColorScheme(
    primary = RikkaDesignTokens.Brand.TerracottaDark,
    onPrimary = RikkaDesignTokens.Brand.OnTerracottaDark,
    primaryContainer = RikkaDesignTokens.Brand.TerracottaContainerDark,
    onPrimaryContainer = RikkaDesignTokens.Brand.OnTerracottaContainerDark,

    secondary = RikkaDesignTokens.Brand.WarmSlateDark,
    onSecondary = RikkaDesignTokens.Brand.OnWarmSlateDark,
    secondaryContainer = RikkaDesignTokens.Brand.WarmSlateContainerDark,
    onSecondaryContainer = RikkaDesignTokens.Brand.OnWarmSlateContainerDark,

    tertiary = RikkaDesignTokens.Brand.InteractiveBlueDark,
    onTertiary = RikkaDesignTokens.Brand.OnInteractiveBlueDark,
    tertiaryContainer = RikkaDesignTokens.Brand.InteractiveBlueContainerDark,
    onTertiaryContainer = RikkaDesignTokens.Brand.OnInteractiveBlueContainerDark,

    error = RikkaDesignTokens.Semantic.ErrorDark,
    onError = RikkaDesignTokens.Semantic.OnErrorDark,
    errorContainer = RikkaDesignTokens.Semantic.ErrorContainerDark,
    onErrorContainer = RikkaDesignTokens.Semantic.OnErrorContainerDark,

    background = RikkaDesignTokens.Neutral.DarkSurface,
    onBackground = RikkaDesignTokens.Neutral.DarkTextPrimary,
    surface = RikkaDesignTokens.Neutral.DarkSurface,
    onSurface = RikkaDesignTokens.Neutral.DarkTextPrimary,
    surfaceVariant = RikkaDesignTokens.Neutral.DarkContainerHigh,
    onSurfaceVariant = RikkaDesignTokens.Neutral.DarkTextSecondary,

    outline = RikkaDesignTokens.Neutral.DarkOutline,
    outlineVariant = RikkaDesignTokens.Neutral.DarkOutlineVariant,
    scrim = Color.Black,

    inverseSurface = Color(0xFFF2F0EA),
    inverseOnSurface = Color(0xFF262522),
    inversePrimary = RikkaDesignTokens.Brand.Terracotta,

    surfaceDim = RikkaDesignTokens.Neutral.DarkSurfaceDim,
    surfaceBright = RikkaDesignTokens.Neutral.DarkCard,
    surfaceContainerLowest = RikkaDesignTokens.Neutral.DarkContainerLowest,
    surfaceContainerLow = RikkaDesignTokens.Neutral.DarkContainerLow,
    surfaceContainer = RikkaDesignTokens.Neutral.DarkContainer,
    surfaceContainerHigh = RikkaDesignTokens.Neutral.DarkContainerHigh,
    surfaceContainerHighest = RikkaDesignTokens.Neutral.DarkContainerHighest,
)
