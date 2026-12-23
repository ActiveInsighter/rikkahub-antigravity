package me.rerere.rikkahub.ui.pages.codeeditor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Key01
import me.rerere.hugeicons.stroke.Refresh03
import me.rerere.hugeicons.stroke.Search01
import me.rerere.hugeicons.stroke.Tick01
import me.rerere.hugeicons.stroke.View
import me.rerere.hugeicons.stroke.ViewOff
import me.rerere.rikkahub.data.codeeditor.CodeEditorSettings
import me.rerere.rikkahub.data.codeeditor.CodeLanguageCatalog
import me.rerere.rikkahub.data.codeeditor.CompilerInfo
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.CardGroupValue
import me.rerere.rikkahub.ui.components.ui.ConnectedChoiceButtons
import me.rerere.rikkahub.ui.components.ui.RikkaBottomSheet
import me.rerere.rikkahub.ui.components.ui.cardGroupItemShape
import me.rerere.rikkahub.ui.components.ui.switchItem
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.ui.theme.JetbrainsMono
import me.rerere.rikkahub.ui.theme.surfaceTokens
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LanguagePickerSheet(
    compilers: List<CompilerInfo>,
    selectedCompilerId: String,
    isLoading: Boolean,
    onSelect: (String) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }

    val filtered = remember(compilers, query) {
        val q = query.trim()
        if (q.isEmpty()) {
            compilers
        } else {
            compilers.filter { c ->
                c.name.contains(q, ignoreCase = true) ||
                    c.id.contains(q, ignoreCase = true) ||
                    c.packages.any { it.name.contains(q, ignoreCase = true) }
            }
        }
    }

    RikkaBottomSheet(
        onDismissRequest = onDismiss,
        title = "选择语言与编译器",
        subtitle = "共 ${compilers.size} 个云端运行环境",
        actions = {
            IconButton(onClick = onRefresh, enabled = !isLoading) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = HugeIcons.Refresh03,
                        contentDescription = "刷新编译器列表",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .navigationBarsPadding(),
        ) {
            // Borderless tonal search pill
            Surface(
                shape = CircleShape,
                color = MaterialTheme.surfaceTokens.cardMuted,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .height(44.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = HugeIcons.Search01,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (query.isEmpty()) {
                            Text(
                                text = "搜索语言、编译器或预装库…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(
                                imageVector = HugeIcons.Cancel01,
                                contentDescription = "清除",
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (query.isBlank()) {
                    item(key = "popular_header") {
                        Text(
                            text = "常用语言",
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 8.dp),
                        )
                    }
                    item(key = "popular_chips") {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CodeLanguageCatalog.popularPresets.forEach { preset ->
                                val isSelected = preset.compilerId == selectedCompilerId
                                val accent = Color(preset.accentHex)
                                Surface(
                                    onClick = {
                                        onSelect(preset.compilerId)
                                        onDismiss()
                                    },
                                    shape = CircleShape,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        CustomColors.listItemColors.containerColor
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .background(accent, CircleShape),
                                        )
                                        Text(
                                            text = preset.displayName.substringBefore(" ("),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item(key = "all_header") {
                        Text(
                            text = "全部云端编译器",
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 8.dp),
                        )
                    }
                }

                if (filtered.isEmpty()) {
                    item(key = "empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "未找到匹配的编译器",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    itemsIndexed(filtered, key = { _, item -> item.id }) { index, compiler ->
                        val preset = remember(compiler.id, compiler.name) {
                            CodeLanguageCatalog.presetFor(compiler.id, compiler.name)
                        }
                        val isSelected = compiler.id == selectedCompilerId
                        val accent = Color(preset.accentHex)
                        val shape = cardGroupItemShape(index, filtered.size)

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .clickable {
                                    onSelect(compiler.id)
                                    onDismiss()
                                },
                            shape = shape,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                CustomColors.listItemColors.containerColor
                            },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = accent.copy(alpha = 0.14f),
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = preset.shortBadge.take(4),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetbrainsMono,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp,
                                            ),
                                            color = accent,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = compiler.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val pkgHint = if (compiler.packages.isNotEmpty()) {
                                        val topPkgs = compiler.packages.take(3).joinToString(", ") { it.name }
                                        "${compiler.id} · 含 $topPkgs 等 ${compiler.packages.size} 个库"
                                    } else {
                                        compiler.id
                                    }
                                    Text(
                                        text = pkgHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = HugeIcons.Tick01,
                                        contentDescription = "已选中",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CodeEditorSettingsSheet(
    settings: CodeEditorSettings,
    onFontSizeChange: (Float) -> Unit,
    onWordWrapChange: (Boolean) -> Unit,
    onShowLineNumbersChange: (Boolean) -> Unit,
    onPinLineNumberChange: (Boolean) -> Unit,
    onSaveApiKey: (String) -> Unit,
    onResetApiKey: () -> Unit,
    onTimeLimitChange: (Int) -> Unit,
    onMemoryLimitChange: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var apiKeyDraft by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var apiKeyVisible by remember { mutableStateOf(false) }

    RikkaBottomSheet(
        onDismissRequest = onDismiss,
        title = "编辑器与运行设置",
        subtitle = "Sora Editor · api.onlinecompiler.io",
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CardGroup(title = { Text("编辑器显示") }) {
                formItem(
                    headlineContent = { Text("代码字号") },
                    trailingContent = { CardGroupValue("${settings.fontSizeSp.roundToInt()} sp") },
                ) {
                    Slider(
                        value = settings.fontSizeSp.coerceIn(10f, 20f),
                        onValueChange = { onFontSizeChange(it.roundToInt().toFloat()) },
                        valueRange = 10f..20f,
                        steps = 9,
                    )
                }
                switchItem(
                    checked = settings.wordWrap,
                    onCheckedChange = onWordWrapChange,
                    supportingContent = { Text("长代码行自动折行显示") },
                ) {
                    Text("自动换行")
                }
                switchItem(
                    checked = settings.showLineNumbers,
                    onCheckedChange = onShowLineNumbersChange,
                    supportingContent = { Text("在左侧显示行号") },
                ) {
                    Text("显示行号")
                }
                switchItem(
                    checked = settings.pinLineNumber,
                    onCheckedChange = onPinLineNumberChange,
                    enabled = settings.showLineNumbers && !settings.wordWrap,
                    supportingContent = { Text("横向滚动时保持行号固定可见") },
                ) {
                    Text("固定行号栏")
                }
            }

            CardGroup(title = { Text("OnlineCompiler 云端接口") }) {
                formItem(
                    headlineContent = { Text("API Key") },
                    supportingContent = { Text("用于调用 api.onlinecompiler.io/api/run-code-sync/") },
                ) {
                    // Borderless tonal input field
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.surfaceTokens.pageBackground,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = HugeIcons.Key01,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (apiKeyDraft.isEmpty()) {
                                    Text(
                                        text = "输入 OnlineCompiler API Key",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    )
                                }
                                BasicTextField(
                                    value = apiKeyDraft,
                                    onValueChange = { apiKeyDraft = it },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    visualTransformation = if (apiKeyVisible) {
                                        VisualTransformation.None
                                    } else {
                                        PasswordVisualTransformation()
                                    },
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = JetbrainsMono,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                )
                            }
                            IconButton(
                                onClick = { apiKeyVisible = !apiKeyVisible },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = if (apiKeyVisible) HugeIcons.ViewOff else HugeIcons.View,
                                    contentDescription = if (apiKeyVisible) "隐藏" else "显示",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = onResetApiKey,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("恢复默认")
                        }
                        Button(
                            onClick = { onSaveApiKey(apiKeyDraft) },
                            enabled = apiKeyDraft.trim().isNotEmpty() && apiKeyDraft.trim() != settings.apiKey,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("保存 Key")
                        }
                    }
                }

                formItem(
                    headlineContent = { Text("运行超时限制") },
                    trailingContent = { CardGroupValue("${settings.timeLimitSec} s") },
                ) {
                    ConnectedChoiceButtons(
                        options = listOf(5, 15, 30),
                        selected = settings.timeLimitSec,
                        onSelect = onTimeLimitChange,
                        minHeight = 40.dp,
                    ) { sec, _ ->
                        Text("${sec}s")
                    }
                }

                formItem(
                    headlineContent = { Text("内存上限") },
                    trailingContent = { CardGroupValue("${settings.memoryLimitMb} MB") },
                ) {
                    ConnectedChoiceButtons(
                        options = listOf(256, 512, 1024),
                        selected = settings.memoryLimitMb,
                        onSelect = onMemoryLimitChange,
                        minHeight = 40.dp,
                    ) { mb, _ ->
                        Text("${mb} MB")
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}
