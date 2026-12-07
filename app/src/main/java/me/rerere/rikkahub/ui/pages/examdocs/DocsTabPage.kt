package me.rerere.rikkahub.ui.pages.examdocs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ChartColumn
import me.rerere.hugeicons.stroke.Clock01
import me.rerere.hugeicons.stroke.Favourite
import me.rerere.hugeicons.stroke.Refresh03
import me.rerere.hugeicons.stroke.Settings03
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.context.LocalTabBarBottomPadding
import me.rerere.rikkahub.ui.theme.CustomColors
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun DocsTabPage() {
    val settings = LocalSettings.current
    if (!settings.displaySetting.docsFullscreen) {
        ExamDocsPage()
        return
    }

    val vm: ExamDocsVM = koinViewModel(
        key = "docs-tab-hub",
        parameters = { parametersOf(null as String?) },
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    val tabBarBottomPadding = LocalTabBarBottomPadding.current

    fun openDoc(url: String) {
        navController.navigate(Screen.ExamDocs(initialUrl = url))
    }

    Scaffold(
        containerColor = CustomColors.topBarColors.containerColor,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    Column {
                        Text(
                            text = "Docs",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = state.activeSite.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { navController.navigate(Screen.ExamDocsStats) },
                        enabled = state.sitesReady,
                    ) {
                        Icon(HugeIcons.ChartColumn, contentDescription = "答题统计")
                    }
                    IconButton(
                        onClick = vm::reload,
                        enabled = state.sitesReady && !state.isLoadingTree,
                    ) {
                        Icon(HugeIcons.Refresh03, contentDescription = "刷新目录")
                    }
                    IconButton(
                        onClick = { navController.navigate(Screen.ExamDocsSettings) },
                        enabled = state.sitesReady,
                    ) {
                        Icon(HugeIcons.Settings03, contentDescription = "文档设置")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
        ) {
            val quickItems = (
                state.bookmarks.take(3).map { Triple(it.url, it.title, true) } +
                    state.recentReads.take(4).map { Triple(it.url, it.title, false) }
                )
                .distinctBy { it.first }
                .take(6)
            if (quickItems.isNotEmpty() && state.searchQuery.isBlank()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(quickItems, key = { it.first }) { (url, title, isBookmarked) ->
                        Surface(
                            onClick = { openDoc(url) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = if (isBookmarked) HugeIcons.Favourite else HugeIcons.Clock01,
                                    contentDescription = null,
                                    tint = if (isBookmarked) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                ExamDocsDirectoryContent(
                    state = state,
                    onSelectSite = vm::switchSite,
                    onSelectModule = vm::selectModule,
                    onSearchQueryChange = vm::updateSearchQuery,
                    onRetry = vm::reload,
                    onSelectPage = { page -> openDoc(page.url) },
                    onOpenAccount = { navController.navigate(Screen.ExamDocsAccount) },
                    isDrawerOpen = true,
                    bottomPadding = innerPadding.calculateBottomPadding() + tabBarBottomPadding + 16.dp,
                    showHeader = true,
                )
            }
        }
    }
}
