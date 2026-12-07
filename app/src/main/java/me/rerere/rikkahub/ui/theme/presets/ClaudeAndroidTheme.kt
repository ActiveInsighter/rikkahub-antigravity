package me.rerere.rikkahub.ui.theme.presets

import androidx.compose.material3.Text
import me.rerere.rikkahub.ui.theme.ClaudeDarkScheme
import me.rerere.rikkahub.ui.theme.ClaudeLightScheme
import me.rerere.rikkahub.ui.theme.PresetTheme

internal const val CLAUDE_ANDROID_THEME_ID = "claude-android"

val ClaudeAndroidThemePreset by lazy {
    PresetTheme(
        id = CLAUDE_ANDROID_THEME_ID,
        name = { Text("Claude") },
        standardLight = ClaudeLightScheme,
        standardDark = ClaudeDarkScheme,
    )
}
