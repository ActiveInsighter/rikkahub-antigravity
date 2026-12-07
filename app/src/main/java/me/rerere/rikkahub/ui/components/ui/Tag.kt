package me.rerere.rikkahub.ui.components.ui

import me.rerere.rikkahub.ui.theme.semanticColors
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

enum class TagType {
    DEFAULT,
    SUCCESS,
    ERROR,
    WARNING,
    INFO,
    TERRACOTTA,
    OLIVE,
    VIOLET,
    ROSE,
}

@Composable
fun Tag(
    modifier: Modifier = Modifier,
    type: TagType = TagType.DEFAULT,
    onClick: (() -> Unit)? = null,
    children: @Composable RowScope.() -> Unit
) {
    val colors = MaterialTheme.semanticColors
    val tone = when (type) {
        TagType.SUCCESS -> colors.success
        TagType.ERROR -> colors.danger
        TagType.WARNING -> colors.warning
        TagType.INFO -> colors.info
        TagType.TERRACOTTA -> colors.terracotta
        TagType.OLIVE -> colors.olive
        TagType.VIOLET -> colors.violet
        TagType.ROSE -> colors.rose
        TagType.DEFAULT -> null
    }
    val background = tone?.container ?: MaterialTheme.colorScheme.surfaceContainerHigh
    val textColor = tone?.content ?: MaterialTheme.colorScheme.onSurfaceVariant
    ProvideTextStyle(MaterialTheme.typography.labelSmall) {
        Row(
            modifier = modifier
                .clip(RoundedCornerShape(50))
                .background(background)
                .let {
                    if (onClick != null) {
                        it.clickable { onClick() }
                    } else {
                        it
                    }
                }
                .padding(horizontal = 6.dp, vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalContentColor provides textColor) { children() }
        }
    }
}

@Composable
@Preview(showBackground = true)
private fun TagPreview() {
    Column(
        modifier = Modifier.padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Tag(type = TagType.SUCCESS) {
            Text("测试")
        }
        Tag(type = TagType.ERROR) {
            Text("测试")
        }
        Tag(type = TagType.WARNING) {
            Text("测试")
        }
        Tag(type = TagType.INFO) {
            Text("测试")
        }
        Tag(type = TagType.DEFAULT) {
            Text("测试")
        }
    }
}
