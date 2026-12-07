package me.rerere.rikkahub.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

@Immutable
internal data class Tone(
    val container: Color,
    val accent: Color,
    val content: Color,
)

@Immutable
internal data class SemanticColors(
    val danger: Tone,
    val terracotta: Tone,
    val warning: Tone,
    val olive: Tone,
    val success: Tone,
    val info: Tone,
    val violet: Tone,
    val rose: Tone,
)

// Accent is for icons and indicators. Content is the stronger tone for text and syntax.
internal val LightSemanticColors = SemanticColors(
    danger = Tone(Color(0xFFF6E8E5), Color(0xFFA94845), Color(0xFF852F2E)),
    terracotta = Tone(Color(0xFFF3E3D8), Color(0xFFA05338), Color(0xFF803E28)),
    warning = Tone(Color(0xFFF2E9D5), Color(0xFF8C651F), Color(0xFF6D4A13)),
    olive = Tone(Color(0xFFE7EBDD), Color(0xFF5B6F43), Color(0xFF445732)),
    success = Tone(Color(0xFFE3EDE5), Color(0xFF397557), Color(0xFF285B43)),
    info = Tone(Color(0xFFE3EBF2), Color(0xFF386891), Color(0xFF2B557B)),
    violet = Tone(Color(0xFFEBE6F2), Color(0xFF705A8C), Color(0xFF58426F)),
    rose = Tone(Color(0xFFF2E6EC), Color(0xFF92566F), Color(0xFF793D57)),
)

internal val DarkSemanticColors = SemanticColors(
    danger = Tone(Color(0xFF3F2726), Color(0xFFE38E89), Color(0xFFF3B2AD)),
    terracotta = Tone(Color(0xFF412C24), Color(0xFFE8A187), Color(0xFFF6C0A9)),
    warning = Tone(Color(0xFF3B3120), Color(0xFFDCB56E), Color(0xFFECCB92)),
    olive = Tone(Color(0xFF2E3526), Color(0xFFABB988), Color(0xFFC9D5AB)),
    success = Tone(Color(0xFF25382F), Color(0xFF8CBEA3), Color(0xFFAFD8BE)),
    info = Tone(Color(0xFF263544), Color(0xFF91B8DB), Color(0xFFB4D2EB)),
    violet = Tone(Color(0xFF352D41), Color(0xFFB7A2D6), Color(0xFFD3C0ED)),
    rose = Tone(Color(0xFF3E2C36), Color(0xFFD29AB4), Color(0xFFEABBD0)),
)

internal val MaterialTheme.semanticColors: SemanticColors
    @Composable @ReadOnlyComposable get() = if (LocalDarkMode.current) DarkSemanticColors else LightSemanticColors
