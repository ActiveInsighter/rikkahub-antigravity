package me.rerere.rikkahub.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Claude-inspired Design Token System tailored for Rikkahub.
 *
 * Design principles:
 * 1. Warm Stone Neutrals: R channel slightly warmer than B, avoiding harsh #FFFFFF / #000000 glare.
 * 2. Gentle Surface Layering: Warm alabaster page canvas (#F4F3EE) beneath crisp elevated cards (#FFFFFF)
 *    in light mode; warm charcoal (#151514 / #181816) beneath lifted stone cards (#222220) in dark mode.
 * 3. Balanced Multi-Color Semantics: Terracotta primary for brand CTAs, warm stone for neutral tonal
 *    containers, calm slate-blue for interactive/informational accents, and an 8-hue soft semantic palette.
 */
object RikkaDesignTokens {

    object Neutral {
        // Light mode warm stone scale
        val LightCanvas = Color(0xFFF4F3EE)            // Page / Scaffold background
        val LightSurface = Color(0xFFF8F7F3)           // Main reading / chat background
        val LightCard = Color(0xFFFFFFFF)              // Elevated card / list item
        val LightContainerLowest = Color(0xFFFFFFFF)
        val LightContainerLow = Color(0xFFEFECE4)      // Input bar, notice cards
        val LightContainer = Color(0xFFF4F3EE)         // TopBar & grouped page canvas
        val LightContainerHigh = Color(0xFFE8E5DC)     // User bubble, active pills, chips
        val LightContainerHighest = Color(0xFFDFDCD2)  // Pressed states, tracks
        val LightSurfaceDim = Color(0xFFE5E2D9)

        val LightTextPrimary = Color(0xFF1A1918)
        val LightTextSecondary = Color(0xFF57554F)
        val LightTextMuted = Color(0xFF7B7870)
        val LightOutline = Color(0x4D1E1E1D)           // 30% warm ink
        val LightOutlineVariant = Color(0x241E1E1D)    // 14% warm ink

        // Dark mode warm charcoal scale
        val DarkCanvas = Color(0xFF181816)             // Page / Scaffold background
        val DarkSurface = Color(0xFF151514)            // Main reading / chat background
        val DarkCard = Color(0xFF222220)               // Elevated card / list item
        val DarkContainerLowest = Color(0xFF111110)
        val DarkContainerLow = Color(0xFF1C1C1A)       // Input bar, notice cards
        val DarkContainer = Color(0xFF181816)          // TopBar & grouped page canvas
        val DarkContainerHigh = Color(0xFF282825)      // User bubble, active pills, chips
        val DarkContainerHighest = Color(0xFF33322E)   // Pressed states, tracks
        val DarkSurfaceDim = Color(0xFF131312)

        val DarkTextPrimary = Color(0xFFF2F0EA)
        val DarkTextSecondary = Color(0xFFC2BFB4)
        val DarkTextMuted = Color(0xFF949187)
        val DarkOutline = Color(0x4DE1E0D9)            // 30% warm off-white
        val DarkOutlineVariant = Color(0x24E1E0D9)     // 14% warm off-white
    }

    object Brand {
        // Primary: Claude Terracotta
        val Terracotta = Color(0xFFD97757)
        val TerracottaPressed = Color(0xFFBA5B3C)
        val TerracottaContainerLight = Color(0xFFF9ECE7)
        val OnTerracottaContainerLight = Color(0xFF863311)

        val TerracottaDark = Color(0xFFE38B6D)
        val OnTerracottaDark = Color(0xFF3B1406)
        val TerracottaContainerDark = Color(0xFF4B2112)
        val OnTerracottaContainerDark = Color(0xFFFBD8CC)

        // Secondary: Warm Stone Slate (for calm tonal icons, chips, secondary surfaces)
        val WarmSlateLight = Color(0xFF5D5B53)
        val WarmSlateContainerLight = Color(0xFFECEAE2)
        val OnWarmSlateContainerLight = Color(0xFF36342F)

        val WarmSlateDark = Color(0xFFC8C5BA)
        val OnWarmSlateDark = Color(0xFF2A2925)
        val WarmSlateContainerDark = Color(0xFF2E2D29)
        val OnWarmSlateContainerDark = Color(0xFFE8E6DD)

        // Tertiary: Calm Interactive Blue (links, info highlights, secondary accents)
        val InteractiveBlueLight = Color(0xFF256ABF)
        val InteractiveBlueContainerLight = Color(0xFFE7F1FB)
        val OnInteractiveBlueContainerLight = Color(0xFF184F95)

        val InteractiveBlueDark = Color(0xFF6DA7EC)
        val OnInteractiveBlueDark = Color(0xFF0A2444)
        val InteractiveBlueContainerDark = Color(0xFF0D366B)
        val OnInteractiveBlueContainerDark = Color(0xFFCFE2FA)
    }

    object Semantic {
        val ErrorLight = Color(0xFFD03B3B)
        val ErrorContainerLight = Color(0xFFFAD6D6)
        val OnErrorContainerLight = Color(0xFF8E2626)

        val ErrorDark = Color(0xFFE66767)
        val OnErrorDark = Color(0xFF3B0909)
        val ErrorContainerDark = Color(0xFF511212)
        val OnErrorContainerDark = Color(0xFFFAD6D6)

        val SuccessLight = Color(0xFF1B7252)
        val SuccessContainerLight = Color(0xFFE2F4ED)
        val OnSuccessContainerLight = Color(0xFF065F49)

        val SuccessDark = Color(0xFF47B88E)
        val SuccessContainerDark = Color(0xFF022720)
        val OnSuccessContainerDark = Color(0xFF7AD7B4)

        val WarningLight = Color(0xFFB56A00)
        val WarningContainerLight = Color(0xFFF9EEDA)
        val OnWarningContainerLight = Color(0xFF734500)

        val WarningDark = Color(0xFFDB9300)
        val WarningContainerDark = Color(0xFF311A00)
        val OnWarningContainerDark = Color(0xFFF9EEDA)
    }

    data class SemanticColorGroup(
        val bgAlpha: Color,
        val bg: Color,
        val border: Color,
        val fg: Color,
    )

    object PaletteLight {
        val Red = SemanticColorGroup(Color(0xFFFFFBFB), Color(0xFFFBEBEB), Color(0xFFF4ABAB), Color(0xFF8E2626))
        val Orange = SemanticColorGroup(Color(0xFFFEFBFA), Color(0xFFF9ECE7), Color(0xFFF4AE94), Color(0xFF863311))
        val Yellow = SemanticColorGroup(Color(0xFFFEFCF8), Color(0xFFF9EEDA), Color(0xFFFAB219), Color(0xFF734500))
        val Olive = SemanticColorGroup(Color(0xFFFAFDFA), Color(0xFFE5F4E4), Color(0xFF91D68B), Color(0xFF006300))
        val Green = SemanticColorGroup(Color(0xFFF9FDFB), Color(0xFFE2F4ED), Color(0xFF7AD7B4), Color(0xFF065F49))
        val Blue = SemanticColorGroup(Color(0xFFFAFCFF), Color(0xFFE7F1FB), Color(0xFF9EC5F4), Color(0xFF184F95))
        val Purple = SemanticColorGroup(Color(0xFFFCFBFF), Color(0xFFEFEDFF), Color(0xFFBFB9F5), Color(0xFF4A3AA7))
        val Pink = SemanticColorGroup(Color(0xFFFEFBFC), Color(0xFFFAEBF0), Color(0xFFF3A8C3), Color(0xFF862A4C))
    }

    object PaletteDark {
        val Red = SemanticColorGroup(Color(0xFF280B0B), Color(0xFF3C0E0E), Color(0xFF641919), Color(0xFFEC7E7E))
        val Orange = SemanticColorGroup(Color(0xFF250F06), Color(0xFF371407), Color(0xFF5D230B), Color(0xFFEC835A))
        val Yellow = SemanticColorGroup(Color(0xFF211200), Color(0xFF311A00), Color(0xFF512E00), Color(0xFFDB9300))
        val Olive = SemanticColorGroup(Color(0xFF0B1A0A), Color(0xFF11260F), Color(0xFF074506), Color(0xFF55BF50))
        val Green = SemanticColorGroup(Color(0xFF031B16), Color(0xFF022720), Color(0xFF034235), Color(0xFF3BBD8C))
        val Blue = SemanticColorGroup(Color(0xFF04162D), Color(0xFF032042), Color(0xFF0D366B), Color(0xFF6DA7EC))
        val Purple = SemanticColorGroup(Color(0xFF140F32), Color(0xFF1D1649), Color(0xFF322777), Color(0xFFA096EB))
        val Pink = SemanticColorGroup(Color(0xFF260A15), Color(0xFF390F1F), Color(0xFF5E1C34), Color(0xFFE87BA4))
    }

    object Shapes {
        val CardCorner = 16.dp
        val GroupOuterCorner = 20.dp
        val GroupInnerCorner = 4.dp
        val ChipCorner = 10.dp
        val BorderWidth = 1.dp
    }
}
