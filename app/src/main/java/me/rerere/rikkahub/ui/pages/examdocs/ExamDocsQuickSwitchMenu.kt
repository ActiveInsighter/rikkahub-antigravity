package me.rerere.rikkahub.ui.pages.examdocs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Clock01
import me.rerere.hugeicons.stroke.Favourite
import me.rerere.rikkahub.data.examdocs.ExamDocQuickEntry

@Composable
internal fun ExamDocsQuickSwitchMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    currentPageUrl: String?,
    bookmarks: List<ExamDocQuickEntry>,
    recentReads: List<ExamDocQuickEntry>,
    onSelectEntry: (ExamDocQuickEntry) -> Unit,
    onRemoveBookmark: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    DropdownMenuPopup(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = Modifier.widthIn(min = 276.dp, max = 336.dp),
    ) {
        DropdownMenuGroup(shapes = MenuDefaults.groupShape(index = 0, count = 2)) {
            QuickSwitchSectionHeader(
                icon = HugeIcons.Favourite,
                title = "收藏的页面",
                count = bookmarks.size,
                limit = 5,
                accentColor = colors.primary,
                badgeContainerColor = colors.primaryContainer.copy(alpha = 0.72f),
                badgeContentColor = colors.onPrimaryContainer,
            )
            if (bookmarks.isEmpty()) {
                QuickSwitchEmptyRow("暂无收藏 · 可在右上角菜单收藏本页")
            } else {
                bookmarks.forEachIndexed { index, entry ->
                    val isCurrent = entry.url == currentPageUrl
                    QuickSwitchEntryItem(
                        entry = entry,
                        icon = HugeIcons.Favourite,
                        isCurrent = isCurrent,
                        index = index,
                        count = bookmarks.size,
                        onClick = {
                            onDismissRequest()
                            onSelectEntry(entry)
                        },
                        trailingContent = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (isCurrent) {
                                    CurrentPageBadge()
                                }
                                IconButton(
                                    onClick = { onRemoveBookmark(entry.url) },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        imageVector = HugeIcons.Cancel01,
                                        contentDescription = "取消收藏",
                                        modifier = Modifier.size(14.dp),
                                        tint = colors.onSurfaceVariant.copy(alpha = 0.75f),
                                    )
                                }
                            }
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(MenuDefaults.GroupSpacing))

        DropdownMenuGroup(shapes = MenuDefaults.groupShape(index = 1, count = 2)) {
            QuickSwitchSectionHeader(
                icon = HugeIcons.Clock01,
                title = "最近阅读",
                count = recentReads.size,
                limit = 5,
                accentColor = colors.secondary,
                badgeContainerColor = colors.secondaryContainer.copy(alpha = 0.72f),
                badgeContentColor = colors.onSecondaryContainer,
            )
            if (recentReads.isEmpty()) {
                QuickSwitchEmptyRow("暂无最近阅读记录")
            } else {
                recentReads.forEachIndexed { index, entry ->
                    val isCurrent = entry.url == currentPageUrl
                    QuickSwitchEntryItem(
                        entry = entry,
                        icon = HugeIcons.Clock01,
                        isCurrent = isCurrent,
                        index = index,
                        count = recentReads.size,
                        onClick = {
                            onDismissRequest()
                            onSelectEntry(entry)
                        },
                        trailingContent = if (isCurrent) {
                            { CurrentPageBadge() }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickSwitchSectionHeader(
    icon: ImageVector,
    title: String,
    count: Int,
    limit: Int,
    accentColor: Color,
    badgeContainerColor: Color,
    badgeContentColor: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = accentColor,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = accentColor,
            modifier = Modifier.weight(1f),
        )
        Surface(
            shape = CircleShape,
            color = badgeContainerColor,
        ) {
            Text(
                text = "$count/$limit",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = badgeContentColor,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun QuickSwitchEmptyRow(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

@Composable
private fun QuickSwitchEntryItem(
    entry: ExamDocQuickEntry,
    icon: ImageVector,
    isCurrent: Boolean,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    DropdownMenuItem(
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = entry.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                )
                if (entry.breadcrumb.isNotBlank()) {
                    Text(
                        text = entry.breadcrumb,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant.copy(alpha = 0.75f),
                    )
                }
            }
        },
        onClick = onClick,
        shape = MenuDefaults.itemShape(index = index, count = count).shape,
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        },
        trailingContent = trailingContent,
        colors = if (isCurrent) {
            MenuDefaults.itemColors(
                textColor = colors.primary,
                leadingIconColor = colors.primary,
            )
        } else {
            MenuDefaults.itemColors()
        },
    )
}

@Composable
private fun CurrentPageBadge() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Text(
            text = "当前",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}
