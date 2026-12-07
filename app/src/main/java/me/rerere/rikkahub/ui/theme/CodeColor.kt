package me.rerere.rikkahub.ui.theme

import androidx.compose.ui.graphics.Color
import me.rerere.bettertext.highlight.HighlightTextColorPalette

private val lightCodePalette = codePalette(LightSemanticColors, Color(0xFF29251F), Color(0xFF675D52))
private val darkCodePalette = codePalette(DarkSemanticColors, Color(0xFFF1ECE4), Color(0xFFB3A89A))

internal fun codePalette(dark: Boolean): HighlightTextColorPalette =
    if (dark) darkCodePalette else lightCodePalette

private fun codePalette(tones: SemanticColors, ink: Color, comment: Color) = HighlightTextColorPalette(
    keyword = tones.violet.content,
    string = tones.olive.content,
    number = tones.terracotta.content,
    comment = comment,
    function = tones.info.content,
    operator = tones.success.content,
    punctuation = ink,
    className = tones.warning.content,
    property = tones.rose.content,
    boolean = tones.terracotta.content,
    variable = tones.rose.content,
    tag = tones.danger.content,
    attrName = tones.warning.content,
    attrValue = tones.olive.content,
    fallback = ink,
)
