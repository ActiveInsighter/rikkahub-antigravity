package me.rerere.rikkahub.ui.components.richtext

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.takeOrElse
import me.rerere.bettertext.latex.LatexBlock

/** 块级公式，居中显示，太宽时横向滚动；字号和颜色默认跟随当前文字样式 */
@Composable
fun MathBlock(
    latex: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = TextUnit.Unspecified
) {
    val style = LocalTextStyle.current
    val context = LocalContext.current
    val layout = remember(latex, context) { DisplayMathLayoutCache.getOrCreate(latex, context) }
    LatexBlock(
        layout = layout,
        modifier = modifier.padding(8.dp),
        fontSize = fontSize.takeOrElse { style.fontSize.takeOrElse { 16.sp } },
        scale = 1.15f,
        color = style.color.takeOrElse { LocalContentColor.current },
    )
}
