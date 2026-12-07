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

fun lightExtendColors(): ExtendColors = ExtendColors(
    red1 = Color(0xFFFFFBFB),
    red2 = Color(0xFFFBEBEB),
    red3 = Color(0xFFF7D3D3),
    red4 = Color(0xFFF4ABAB),
    red5 = Color(0xFFE57373),
    red6 = Color(0xFFD03B3B),
    red7 = Color(0xFFB22F2F),
    red8 = Color(0xFF8E2626),
    red9 = Color(0xFF6D1B1B),
    red10 = Color(0xFF4D1111),
    orange1 = Color(0xFFFEFBFA),
    orange2 = Color(0xFFF9ECE7),
    orange3 = Color(0xFFF6D4C7),
    orange4 = Color(0xFFF4AE94),
    orange5 = Color(0xFFE58E6D),
    orange6 = Color(0xFFD97757),
    orange7 = Color(0xFFBA5B3C),
    orange8 = Color(0xFF863311),
    orange9 = Color(0xFF64240B),
    orange10 = Color(0xFF441706),
    green1 = Color(0xFFF9FDFB),
    green2 = Color(0xFFE2F4ED),
    green3 = Color(0xFFB8E7D5),
    green4 = Color(0xFF7AD7B4),
    green5 = Color(0xFF47B88E),
    green6 = Color(0xFF2E8B66),
    green7 = Color(0xFF1B7252),
    green8 = Color(0xFF065F49),
    green9 = Color(0xFF044736),
    green10 = Color(0xFF023024),
    blue1 = Color(0xFFFAFCFF),
    blue2 = Color(0xFFE7F1FB),
    blue3 = Color(0xFFC6DDF7),
    blue4 = Color(0xFF9EC5F4),
    blue5 = Color(0xFF6DA7EC),
    blue6 = Color(0xFF3B82D6),
    blue7 = Color(0xFF256ABF),
    blue8 = Color(0xFF184F95),
    blue9 = Color(0xFF10396E),
    blue10 = Color(0xFF082447),
    gray1 = Color(0xFFF9F8F4),
    gray2 = Color(0xFFF3F2EC),
    gray3 = Color(0xFFE7E4DC),
    gray4 = Color(0xFFD6D3C9),
    gray5 = Color(0xFFABA79C),
    gray6 = Color(0xFF7B7870),
    gray7 = Color(0xFF57554F),
    gray8 = Color(0xFF3A3834),
    gray9 = Color(0xFF262522),
    gray10 = Color(0xFF1A1918),
)

fun darkExtendColors(): ExtendColors = ExtendColors(
    red1 = Color(0xFF280B0B),
    red2 = Color(0xFF3C0E0E),
    red3 = Color(0xFF641919),
    red4 = Color(0xFF8E2626),
    red5 = Color(0xFFB83B3B),
    red6 = Color(0xFFE66767),
    red7 = Color(0xFFEC7E7E),
    red8 = Color(0xFFF2A3A3),
    red9 = Color(0xFFF7C8C8),
    red10 = Color(0xFFFBEBEB),
    orange1 = Color(0xFF250F06),
    orange2 = Color(0xFF371407),
    orange3 = Color(0xFF5D230B),
    orange4 = Color(0xFF863311),
    orange5 = Color(0xFFB85432),
    orange6 = Color(0xFFE38B6D),
    orange7 = Color(0xFFEC835A),
    orange8 = Color(0xFFF4AE94),
    orange9 = Color(0xFFF8CDBB),
    orange10 = Color(0xFFF9ECE7),
    green1 = Color(0xFF031B16),
    green2 = Color(0xFF022720),
    green3 = Color(0xFF034235),
    green4 = Color(0xFF065F49),
    green5 = Color(0xFF1B8A63),
    green6 = Color(0xFF3BBD8C),
    green7 = Color(0xFF5CD0A4),
    green8 = Color(0xFF7AD7B4),
    green9 = Color(0xFFB5EAD6),
    green10 = Color(0xFFE2F4ED),
    blue1 = Color(0xFF04162D),
    blue2 = Color(0xFF032042),
    blue3 = Color(0xFF0D366B),
    blue4 = Color(0xFF184F95),
    blue5 = Color(0xFF256ABF),
    blue6 = Color(0xFF5598E7),
    blue7 = Color(0xFF6DA7EC),
    blue8 = Color(0xFF9EC5F4),
    blue9 = Color(0xFFC8E0FA),
    blue10 = Color(0xFFE7F1FB),
    gray1 = Color(0xFF151514),
    gray2 = Color(0xFF1E1E1C),
    gray3 = Color(0xFF282825),
    gray4 = Color(0xFF383733),
    gray5 = Color(0xFF57554F),
    gray6 = Color(0xFF7B7870),
    gray7 = Color(0xFF9E9B91),
    gray8 = Color(0xFFC2BFB4),
    gray9 = Color(0xFFE0DDD3),
    gray10 = Color(0xFFF2F0EA),
)

object CustomColors {
    var black = false

    val topBarColors: TopAppBarColors
        @Composable get() {
            return if (!LocalDarkMode.current) TopAppBarDefaults.topAppBarColors(
                containerColor = colorScheme.surfaceContainer,
                scrolledContainerColor = colorScheme.surfaceContainer
            ) else TopAppBarDefaults.topAppBarColors()
        }

    val cardColors: CardColors
        @Composable get() = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainer)

    val cardColorsOnSurfaceContainer: CardColors
        @Composable get() = CardDefaults.cardColors(containerColor = colorScheme.surfaceBright)

    val listItemColors: ListItemColors
        @Composable get() = ListItemDefaults.colors(containerColor = colorScheme.surfaceBright)

    // 浅色模式下页面背景和悬浮工具栏默认的底色相同，用强调色的版本才分得开
    val floatingToolbarColors: FloatingToolbarColors
        @Composable get() = FloatingToolbarDefaults.vibrantFloatingToolbarColors()
}
