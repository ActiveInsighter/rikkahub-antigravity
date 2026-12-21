package me.rerere.rikkahub.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Unified neutral surface and chrome design tokens shared across Home, Drawers, and Navigation.
 *
 * Calibrated to an achromatic neutral gray / pure-white / charcoal-ink ramp (eliminating warm
 * yellow casts in light mode) with harmonized obsidian and AMOLED dark counterparts.
 */
@Immutable
data class AppSurfaceTokens(
    val shellBackdrop: Color,
    val contentSheet: Color,
    val pageBackground: Color,
    val drawerContainer: Color,
    val drawerControlSurface: Color,
    val drawerSelectedItem: Color,
    val drawerRecessBackdrop: Color,
    val drawerRecessCardScrim: Color,
    val topBarControlSurface: Color,
    val cardMuted: Color,
    val cardSelected: Color,
    val activeTabPill: Color,
    val primaryActionContainer: Color,
    val primaryActionContent: Color,
    val secondaryActionContainer: Color,
    val containerHighest: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val hairline: Color,
    val transitionBackdropScrim: Color,
)

internal val LightNeutralSurfaceTokens = AppSurfaceTokens(
    shellBackdrop = Color(0xFFEFEFEF),
    contentSheet = Color(0xFFFFFFFF),
    pageBackground = Color(0xFFF9F9F9),
    drawerContainer = Color(0xFFF3F3F3),
    drawerControlSurface = Color(0xFFFFFFFF),
    drawerSelectedItem = Color(0xFFE6E6E6),
    drawerRecessBackdrop = Color(0xFF9D9D9D),
    drawerRecessCardScrim = Color(0x38000000),
    topBarControlSurface = Color(0xFFFFFFFF),
    cardMuted = Color(0xFFF3F3F3),
    cardSelected = Color(0xFFEAEAEA),
    activeTabPill = Color(0xFFF2F2F2),
    primaryActionContainer = Color(0xFF191919),
    primaryActionContent = Color(0xFFFFFFFF),
    secondaryActionContainer = Color(0xFFE5E5E5),
    containerHighest = Color(0xFFDDDDDD),
    inkPrimary = Color(0xFF171717),
    inkSecondary = Color(0xFF6B6B6B),
    inkMuted = Color(0xFF8E8E8E),
    hairline = Color(0xFFE4E4E4),
    transitionBackdropScrim = Color(0x2E000000),
)

internal val DarkNeutralSurfaceTokens = AppSurfaceTokens(
    shellBackdrop = Color(0xFF121212),
    contentSheet = Color(0xFF1B1B1B),
    pageBackground = Color(0xFF141414),
    drawerContainer = Color(0xFF171717),
    drawerControlSurface = Color(0xFF242424),
    drawerSelectedItem = Color(0xFF2A2A2A),
    drawerRecessBackdrop = Color(0xFF070707),
    drawerRecessCardScrim = Color(0x6B000000),
    topBarControlSurface = Color(0xFF242424),
    cardMuted = Color(0xFF232323),
    cardSelected = Color(0xFF2B2B2B),
    activeTabPill = Color(0xFF2A2A2A),
    primaryActionContainer = Color(0xFFF2F2F2),
    primaryActionContent = Color(0xFF141414),
    secondaryActionContainer = Color(0xFF2C2C2C),
    containerHighest = Color(0xFF343434),
    inkPrimary = Color(0xFFF2F2F2),
    inkSecondary = Color(0xFFA0A0A0),
    inkMuted = Color(0xFF7A7A7A),
    hairline = Color(0xFF2E2E2E),
    transitionBackdropScrim = Color(0x5C000000),
)

internal val AmoledNeutralSurfaceTokens = DarkNeutralSurfaceTokens.copy(
    shellBackdrop = Color(0xFF000000),
    contentSheet = Color(0xFF0F0F0F),
    pageBackground = Color(0xFF000000),
    drawerContainer = Color(0xFF0B0B0B),
    drawerControlSurface = Color(0xFF1A1A1A),
    drawerSelectedItem = Color(0xFF222222),
    drawerRecessBackdrop = Color(0xFF000000),
    topBarControlSurface = Color(0xFF1A1A1A),
    cardMuted = Color(0xFF181818),
    cardSelected = Color(0xFF222222),
    activeTabPill = Color(0xFF202020),
    hairline = Color(0xFF242424),
)

val LocalSurfaceTokens = compositionLocalOf { LightNeutralSurfaceTokens }

val MaterialTheme.surfaceTokens: AppSurfaceTokens
    @Composable
    @ReadOnlyComposable
    get() = LocalSurfaceTokens.current
