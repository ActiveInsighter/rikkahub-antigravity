package me.rerere.rikkahub.ui.components.richtext

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

private fun Color.toMermaidCssColor(): String {
    val r = (red * 255f).roundToInt().coerceIn(0, 255)
    val g = (green * 255f).roundToInt().coerceIn(0, 255)
    val b = (blue * 255f).roundToInt().coerceIn(0, 255)
    return if (alpha >= 0.999f) {
        String.format(Locale.US, "#%02X%02X%02X", r, g, b)
    } else {
        String.format(Locale.US, "rgba(%d,%d,%d,%.3f)", r, g, b, alpha)
    }
}

internal fun mermaidConfig(colorScheme: ColorScheme): String {
    val isDark = colorScheme.background.luminance() < 0.5f
    val primaryColor = colorScheme.primaryContainer.toMermaidCssColor()
    val primaryBorder = colorScheme.primary.copy(alpha = 0.45f).toMermaidCssColor()
    val secondaryColor = colorScheme.secondaryContainer.toMermaidCssColor()
    val secondaryBorder = colorScheme.secondary.copy(alpha = 0.4f).toMermaidCssColor()
    val tertiaryColor = colorScheme.tertiaryContainer.toMermaidCssColor()
    val tertiaryBorder = colorScheme.tertiary.copy(alpha = 0.4f).toMermaidCssColor()
    val background = colorScheme.background.toMermaidCssColor()
    val surfaceContainerLow = colorScheme.surfaceContainerLow.toMermaidCssColor()
    val surfaceContainerHigh = colorScheme.surfaceContainerHigh.toMermaidCssColor()
    val outlineVariant = colorScheme.outlineVariant.toMermaidCssColor()
    val onPrimary = colorScheme.onPrimaryContainer.toMermaidCssColor()
    val onSecondary = colorScheme.onSecondaryContainer.toMermaidCssColor()
    val onTertiary = colorScheme.onTertiaryContainer.toMermaidCssColor()
    val onSurface = colorScheme.onSurface.toMermaidCssColor()
    val onSurfaceVariant = colorScheme.onSurfaceVariant.toMermaidCssColor()
    val errorColor = colorScheme.error.toMermaidCssColor()
    val onErrorColor = colorScheme.onError.toMermaidCssColor()

    val themeCss = """
        .flowchart-link, .messageLine0, .messageLine1, .transition {
            stroke-linejoin: round;
        }
        text.journey-section, text.task {
            fill: $onPrimary;
        }
        .actor-line {
            stroke-width: 1px;
            stroke-dasharray: 4 4;
        }
    """.trimIndent()

    return """
        {
            "startOnLoad": false,
            "theme": "base",
            "securityLevel": "strict",
            "suppressErrorRendering": true,
            "htmlLabels": false,
            "themeCSS": ${JSONObject.quote(themeCss)},
            "flowchart": {
                "htmlLabels": false,
                "curve": "basis",
                "padding": 10,
                "nodeSpacing": 28,
                "rankSpacing": 34,
                "useMaxWidth": false
            },
            "sequence": {
                "useMaxWidth": false,
                "actorMargin": 32,
                "messageMargin": 28,
                "noteMargin": 8
            },
            "block": {
                "padding": 10
            },
            "packet": {
                "bitWidth": 20,
                "rowHeight": 30,
                "paddingX": 3,
                "paddingY": 8
            },
            "journey": {
                "textPlacement": "tspan",
                "diagramMarginX": 16,
                "leftMargin": 96,
                "width": 124,
                "taskMargin": 24
            },
            "timeline": {
                "diagramMarginX": 20,
                "leftMargin": 90,
                "width": 132
            },
            "gantt": {
                "useWidth": 640,
                "fontSize": 13,
                "sectionFontSize": 13,
                "leftPadding": 56,
                "rightPadding": 32
            },
            "xyChart": {
                "width": 560,
                "height": 380
            },
            "quadrantChart": {
                "chartWidth": 420,
                "chartHeight": 420
            },
            "sankey": {
                "width": 500,
                "height": 340
            },
            "treemap": {
                "nodeWidth": 70,
                "nodeHeight": 34
            },
            "radar": {
                "width": 500,
                "height": 500,
                "marginTop": 36,
                "marginBottom": 36,
                "marginLeft": 36,
                "marginRight": 36
            },
            "themeVariables": {
                "darkMode": $isDark,
                "dropShadow": "none",
                "fontFamily": "sans-serif",
                "fontSize": "16px",

                "primaryColor": "$primaryColor",
                "primaryTextColor": "$onPrimary",
                "primaryBorderColor": "$primaryBorder",

                "secondaryColor": "$secondaryColor",
                "secondaryTextColor": "$onSecondary",
                "secondaryBorderColor": "$secondaryBorder",

                "tertiaryColor": "$tertiaryColor",
                "tertiaryTextColor": "$onTertiary",
                "tertiaryBorderColor": "$tertiaryBorder",

                "background": "$background",
                "mainBkg": "$primaryColor",
                "secondBkg": "$secondaryColor",

                "lineColor": "$onSurfaceVariant",
                "textColor": "$onSurface",
                "edgeLabelBackground": "$surfaceContainerHigh",

                "nodeBkg": "$primaryColor",
                "nodeBorder": "$primaryBorder",
                "clusterBkg": "$surfaceContainerLow",
                "clusterBorder": "$outlineVariant",

                "actorBorder": "$primaryBorder",
                "actorBkg": "$surfaceContainerLow",
                "actorTextColor": "$onSurface",
                "actorLineColor": "$outlineVariant",
                "signalColor": "$onSurfaceVariant",
                "signalTextColor": "$onSurface",

                "taskBorderColor": "$primaryBorder",
                "taskBkgColor": "$primaryColor",
                "taskTextLightColor": "$onPrimary",
                "taskTextDarkColor": "$onSurface",

                "labelColor": "$onSurface",
                "emSwimlaneBackgroundOdd": "$surfaceContainerLow",
                "emSwimlaneBackgroundStroke": "$outlineVariant",
                "emRelationStroke": "$onSurfaceVariant",
                "emArrowhead": "$onSurfaceVariant",
                "packet": {
                    "byteFontSize": "12px",
                    "labelFontSize": "15px",
                    "titleFontSize": "15px",
                    "labelColor": "$onSurface",
                    "titleColor": "$onSurface",
                    "startByteColor": "$onSurfaceVariant",
                    "endByteColor": "$onSurfaceVariant",
                    "blockFillColor": "$surfaceContainerHigh",
                    "blockStrokeColor": "$onSurfaceVariant",
                    "blockStrokeWidth": "1"
                },
                "errorBkgColor": "$errorColor",
                "errorTextColor": "$onErrorColor"
            }
        }
    """.trimIndent()
}
