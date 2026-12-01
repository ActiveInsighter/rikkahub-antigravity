package me.rerere.rikkahub.ui.pages.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.CloudServer
import me.rerere.hugeicons.stroke.Database02
import me.rerere.hugeicons.stroke.Download01
import me.rerere.hugeicons.stroke.GitFork
import me.rerere.hugeicons.stroke.Settings03
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.update.usesAntigravityUpdates
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.CardGroupIcon
import me.rerere.rikkahub.ui.context.LocalNavController

@Composable
internal fun ToolsPage() {
    val navigator = LocalNavController.current
    val colors = MaterialTheme.colorScheme

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.home_tab_tool), style = MaterialTheme.typography.headlineSmallEmphasized)
                },
                actions = {
                    if (usesAntigravityUpdates) {
                        IconButton(onClick = { navigator.navigate(Screen.ApkDownloads) }) {
                            Icon(HugeIcons.Download01, stringResource(R.string.apk_updates_title))
                        }
                    }
                    IconButton(onClick = { navigator.navigate(Screen.Setting) }) {
                        Icon(HugeIcons.Settings03, stringResource(R.string.settings))
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            CardGroup(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(16.dp)) {
                item(
                    onClick = { navigator.navigate(Screen.Workflow) { launchSingleTop = true } },
                    leadingContent = {
                        CardGroupIcon(
                            icon = HugeIcons.GitFork,
                            containerColor = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer,
                        )
                    },
                    supportingContent = { Text(stringResource(R.string.home_tools_workflow_description)) },
                    trailingContent = { ToolChevron() },
                ) {
                    Text(stringResource(R.string.home_tools_workflow))
                }
                item(
                    onClick = { navigator.navigate(Screen.PocketBase) { launchSingleTop = true } },
                    leadingContent = { CardGroupIcon(HugeIcons.Database02) },
                    supportingContent = { Text(stringResource(R.string.home_tools_database_description)) },
                    trailingContent = { ToolChevron() },
                ) {
                    Text(stringResource(R.string.home_tools_database))
                }
                item(
                    onClick = { navigator.navigate(Screen.Beszel) { launchSingleTop = true } },
                    leadingContent = {
                        CardGroupIcon(
                            icon = HugeIcons.CloudServer,
                            containerColor = colors.tertiaryContainer,
                            contentColor = colors.onTertiaryContainer,
                        )
                    },
                    supportingContent = { Text(stringResource(R.string.home_tools_server_description)) },
                    trailingContent = { ToolChevron() },
                ) {
                    Text(stringResource(R.string.home_tools_server))
                }
            }
        }
    }
}

@Composable
private fun ToolChevron() {
    Icon(
        imageVector = HugeIcons.ArrowRight01,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
    )
}
