package me.rerere.rikkahub.ui.theme

import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingToolbarColors
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

data class ExtendColors(
    val red1: Color,
    val red2: Color,
    val red3: Color,
    val red4: Color,
    val red5: Color,
    val red6: Color,
    val red7: Color,
    val red8: Color,
    val red9: Color,
    val red10: Color,
    val orange1: Color,
    val orange2: Color,
    val orange3: Color,
    val orange4: Color,
    val orange5: Color,
    val orange6: Color,
    val orange7: Color,
    val orange8: Color,
    val orange9: Color,
    val orange10: Color,
    val green1: Color,
    val green2: Color,
    val green3: Color,
    val green4: Color,
    val green5: Color,
    val green6: Color,
    val green7: Color,
    val green8: Color,
    val green9: Color,
    val green10: Color,
    val blue1: Color,
    val blue2: Color,
    val blue3: Color,
    val blue4: Color,
    val blue5: Color,
    val blue6: Color,
    val blue7: Color,
    val blue8: Color,
    val blue9: Color,
    val blue10: Color,
    val gray1: Color,
    val gray2: Color,
    val gray3: Color,
    val gray4: Color,
    val gray5: Color,
    val gray6: Color,
    val gray7: Color,
    val gray8: Color,
    val gray9: Color,
    val gray10: Color,
)

internal val LightPageBackground = Color(0xFFF0EFEB)
private val LightReadingBackground = Color(0xFFF9FAF7)
private val LightInsetBackground = Color(0xFFF3F4EF)

object CustomColors {
    val pageBackground: Color
        @Composable get() = colorScheme.background

    val readingBackground: Color
        @Composable get() = if (LocalDarkMode.current) pageBackground else LightReadingBackground

    val chromeBackground: Color
        @Composable get() = if (LocalDarkMode.current) Color(0xFF111111) else Color(0xFFF0EFEC)

    val drawerBackground: Color
        @Composable get() = if (LocalDarkMode.current) Color(0xFF1A1A19) else LightInsetBackground

    val codeBackground: Color
        @Composable get() = if (LocalDarkMode.current) Color(0xFF20201F) else LightInsetBackground

    val codeHeader: Color
        @Composable get() = if (LocalDarkMode.current) Color(0xFF2C2C2A) else LightPageBackground

    val brandAccent: Color
        @Composable get() = if (LocalDarkMode.current) Color(0xFFEC835A) else Color(0xFFBA5B3C)

    val link: Color
        @Composable get() = if (LocalDarkMode.current) Color(0xFF6DA7EC) else Color(0xFF184F95)

    val topBarColors: TopAppBarColors
        @Composable get() = TopAppBarDefaults.topAppBarColors(
            containerColor = chromeBackground,
            scrolledContainerColor = chromeBackground,
        )

    val cardColors: CardColors
        @Composable get() = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainer)

    val cardColorsOnSurfaceContainer: CardColors
        @Composable get() = CardDefaults.cardColors(containerColor = colorScheme.surfaceBright)

    val listItemColors: ListItemColors
        @Composable get() = ListItemDefaults.colors(
            containerColor = if (LocalDarkMode.current) colorScheme.surfaceBright else Color.White,
        )

    val floatingToolbarColors: FloatingToolbarColors
        @Composable get() = FloatingToolbarDefaults.vibrantFloatingToolbarColors()
}
