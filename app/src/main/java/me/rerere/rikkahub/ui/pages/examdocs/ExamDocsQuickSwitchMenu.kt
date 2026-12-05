package me.rerere.rikkahub.ui.pages.examdocs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Clock01
import me.rerere.hugeicons.stroke.Favourite
import me.rerere.hugeicons.stroke.Tick01
import me.rerere.rikkahub.data.examdocs.ExamDocQuickEntry
import me.rerere.rikkahub.data.examdocs.ExamDocsSite
import me.rerere.rikkahub.data.examdocs.resolveExamDocsDestination
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Composable
internal fun ExamDocsQuickSwitchMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    currentPageUrl: String?,
    sites: List<ExamDocsSite>,
    bookmarks: List<ExamDocQuickEntry>,
    recentReads: List<ExamDocQuickEntry>,
    onSelectEntry: (ExamDocQuickEntry) -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = Modifier.width(320.dp),
        shape = RoundedCornerShape(22.dp),
    ) {
        val select: (ExamDocQuickEntry) -> Unit = {
            onDismissRequest()
            onSelectEntry(it)
        }
        QuickSwitchSection(
            icon = HugeIcons.Favourite,
            title = "收藏的页面",
            emptyText = "可在右上角菜单收藏本页",
            entries = bookmarks,
            currentPageUrl = currentPageUrl,
            sites = sites,
            onSelectEntry = select,
        )
        HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        QuickSwitchSection(
            icon = HugeIcons.Clock01,
            title = "最近阅读",
            emptyText = "暂无阅读记录",
            entries = recentReads,
            currentPageUrl = currentPageUrl,
            sites = sites,
            onSelectEntry = select,
        )
    }
}

@Composable
private fun QuickSwitchSection(
    icon: ImageVector,
    title: String,
    emptyText: String,
    entries: List<ExamDocQuickEntry>,
    currentPageUrl: String?,
    sites: List<ExamDocsSite>,
    onSelectEntry: (ExamDocQuickEntry) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(16.dp), tint = colors.primary)
        Text(title, style = MaterialTheme.typography.labelLarge, color = colors.primary)
    }
    if (entries.isEmpty()) {
        Text(
            text = emptyText,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
    entries.forEach { entry ->
        val isCurrent = entry.url == currentPageUrl
        val siteName = resolveExamDocsDestination(sites, entry.url)?.first?.name
            ?: entry.url.toHttpUrlOrNull()?.host.orEmpty()
        val folder = entry.breadcrumb.substringAfterLast(" / ")
        val subtitle = listOf(siteName, folder).filter(String::isNotBlank).joinToString(" · ")
        val shape = RoundedCornerShape(14.dp)
        DropdownMenuItem(
            modifier = Modifier
                .padding(horizontal = 6.dp)
                .fillMaxWidth()
                .clip(shape)
                .then(if (isCurrent) Modifier.background(colors.secondaryContainer) else Modifier)
                .semantics { selected = isCurrent },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = entry.title,
                        color = if (isCurrent) colors.onSecondaryContainer else colors.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCurrent) colors.onSecondaryContainer else colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            onClick = { onSelectEntry(entry) },
            trailingIcon = if (isCurrent) {
                { Icon(HugeIcons.Tick01, contentDescription = null, Modifier.size(18.dp), tint = colors.onSecondaryContainer) }
            } else {
                null
            },
        )
    }
}
