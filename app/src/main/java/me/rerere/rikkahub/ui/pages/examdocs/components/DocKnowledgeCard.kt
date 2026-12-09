package me.rerere.rikkahub.ui.pages.examdocs.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import me.rerere.bettertext.markdown.MarkdownBlock
import me.rerere.bettertext.markdown.plainText
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.AlertCircle
import me.rerere.hugeicons.stroke.ArrowLeft01
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.Book02
import me.rerere.hugeicons.stroke.Eye
import me.rerere.hugeicons.stroke.Folder01
import me.rerere.hugeicons.stroke.Fullscreen
import me.rerere.hugeicons.stroke.Idea
import me.rerere.hugeicons.stroke.Menu03
import me.rerere.hugeicons.stroke.Search01
import me.rerere.rikkahub.data.examdocs.ExamDocsSegment
import me.rerere.rikkahub.ui.components.ui.RikkaBottomSheet
import me.rerere.rikkahub.ui.theme.GoogleSansFlex
import me.rerere.rikkahub.ui.theme.LocalDarkMode

internal enum class KnowledgeStudyMode(val label: String) {
    Browse("概览"),
    Recite("自测"),
}

@Immutable
@Serializable
internal data class KnowledgePointNode(
    val title: String,
    val summary: String = "",
    val detail: String = "",
    val tag: String? = null,
    val children: List<KnowledgePointNode> = emptyList(),
) {
    fun totalNodeCount(): Int = 1 + children.sumOf { it.totalNodeCount() }
}

@Immutable
@Serializable
internal data class KnowledgeCard(
    val id: String? = null,
    val title: String,
    val subtitle: String? = null,
    val summary: String = "",
    val label: String? = null,
    val category: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val keyPoints: List<String> = emptyList(),
    val detail: String = "",
    val pitfalls: List<String> = emptyList(),
    val mnemonics: String? = null,
    val children: List<KnowledgePointNode> = emptyList(),
) {
    fun totalSubNodeCount(): Int = children.sumOf { it.totalNodeCount() }
}

@Immutable
internal data class KnowledgePalette(val surface: Color, val accent: Color, val ink: Color)

private val knowledgePalettes = listOf(
    KnowledgePalette(Color(0xFFDFEBF5), Color(0xFF4C657D), Color(0xFF25394A)),
    KnowledgePalette(Color(0xFFE0EBD9), Color(0xFF4D6B4B), Color(0xFF233522)),
    KnowledgePalette(Color(0xFFEAE3F4), Color(0xFF6F5A87), Color(0xFF3B2C4C)),
    KnowledgePalette(Color(0xFFF2E3DA), Color(0xFF815E48), Color(0xFF432F22)),
    KnowledgePalette(Color(0xFFDBEBE4), Color(0xFF406B61), Color(0xFF233C36)),
    KnowledgePalette(Color(0xFFF0E8D6), Color(0xFF796237), Color(0xFF3F341E)),
    KnowledgePalette(Color(0xFFF1E0E6), Color(0xFF80586B), Color(0xFF432C38)),
)

private val knowledgeCardJson = Json { ignoreUnknownKeys = true }
private const val KNOWLEDGE_PAGE_SIZE = 20

internal val knowledgeCardBlockTypes = setOf(
    "knowledgecards",
    "knowledge",
    "knowledges",
    "kcards",
)

@Stable
internal class DocKnowledgeCardsState(
    val cards: List<KnowledgeCard>,
) {
    var query by mutableStateOf("")
    var mode by mutableStateOf(KnowledgeStudyMode.Browse)
    var selectedCategoryPath by mutableStateOf<List<String>>(emptyList())
    var activeCard by mutableIntStateOf(-1)

    val hasCategories: Boolean = cards.any { it.category.isNotEmpty() }

    /**
     * Multi-level category options derived from [cards] and [selectedCategoryPath].
     * Level 0 always lists top-level categories; each selected prefix unlocks the next level.
     */
    val categoryLevels by derivedStateOf {
        if (!hasCategories) {
            emptyList()
        } else {
            buildList<List<String>> {
                val maxLevels = selectedCategoryPath.size + 1
                for (depth in 0 until maxLevels) {
                    val prefix = selectedCategoryPath.take(depth)
                    val options = cards.asSequence()
                        .filter { card ->
                            card.category.size > depth &&
                                card.category.take(depth) == prefix
                        }
                        .map { it.category[depth] }
                        .distinct()
                        .toList()
                    if (options.isEmpty()) break
                    add(options)
                }
            }
        }
    }

    val filtered by derivedStateOf {
        val term = query.trim()
        val path = selectedCategoryPath
        cards.indices.filter { index ->
            val card = cards[index]
            val matchesCategory = path.isEmpty() || (
                card.category.size >= path.size && card.category.take(path.size) == path
                )
            if (!matchesCategory) return@filter false
            if (term.isEmpty()) return@filter true
            card.matchesQuery(term)
        }
    }

    fun selectCategoryAtLevel(depth: Int, category: String?) {
        selectedCategoryPath = if (category == null) {
            selectedCategoryPath.take(depth)
        } else {
            val prefix = selectedCategoryPath.take(depth)
            if (selectedCategoryPath.getOrNull(depth) == category) {
                prefix
            } else {
                prefix + category
            }
        }
    }
}

private fun KnowledgeCard.matchesQuery(term: String): Boolean {
    if (title.contains(term, ignoreCase = true)) return true
    if (subtitle?.contains(term, ignoreCase = true) == true) return true
    if (summary.contains(term, ignoreCase = true)) return true
    if (detail.contains(term, ignoreCase = true)) return true
    if (tags.any { it.contains(term, ignoreCase = true) }) return true
    if (category.any { it.contains(term, ignoreCase = true) }) return true
    if (keyPoints.any { it.contains(term, ignoreCase = true) }) return true
    if (children.any { it.matchesQuery(term) }) return true
    return false
}

private fun KnowledgePointNode.matchesQuery(term: String): Boolean {
    if (title.contains(term, ignoreCase = true)) return true
    if (summary.contains(term, ignoreCase = true)) return true
    if (detail.contains(term, ignoreCase = true)) return true
    if (tag?.contains(term, ignoreCase = true) == true) return true
    return children.any { it.matchesQuery(term) }
}

@Composable
internal fun rememberDocKnowledgeCardsState(block: ExamDocsSegment.CustomBlock): DocKnowledgeCardsState {
    val cards = remember(block) { parseKnowledgeCards(block) }
    return remember(cards) { DocKnowledgeCardsState(cards) }
}

@Composable
internal fun rememberKnowledgePalettes(): List<KnowledgePalette> {
    val dark = LocalDarkMode.current
    val scheme = MaterialTheme.colorScheme
    return remember(dark, scheme) {
        knowledgePalettes.map { tone ->
            if (dark) {
                KnowledgePalette(
                    surface = lerp(scheme.surfaceContainerHigh, tone.accent, 0.27f),
                    accent = lerp(tone.accent, tone.surface, 0.78f),
                    ink = lerp(scheme.onSurface, tone.surface, 0.2f),
                )
            } else {
                tone.copy(surface = lerp(tone.surface, scheme.surfaceContainerLowest, 0.2f))
            }
        }
    }
}

@Composable
private fun knowledgePalette(index: Int): KnowledgePalette {
    val resolved = rememberKnowledgePalettes()
    return resolved[index % resolved.size]
}

@Composable
internal fun KnowledgeCardsHeader(
    state: DocKnowledgeCardsState,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "${state.filtered.size} 个知识点",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            KnowledgeStudyModeTabs(
                selected = state.mode,
                onSelect = { state.mode = it },
            )
        }
        if (state.cards.size > 6) {
            OutlinedTextField(
                value = state.query,
                onValueChange = { state.query = it },
                placeholder = { Text("搜索知识点、概括或标签") },
                leadingIcon = { Icon(HugeIcons.Search01, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (state.hasCategories) {
            KnowledgeMultiLevelCategoryMenu(state = state)
        }
    }
}

@Composable
private fun KnowledgeMultiLevelCategoryMenu(
    state: DocKnowledgeCardsState,
) {
    val scheme = MaterialTheme.colorScheme
    val levels = state.categoryLevels
    if (levels.isEmpty()) return

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = scheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = HugeIcons.Folder01,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = if (state.selectedCategoryPath.isEmpty()) {
                        "多级目录筛选"
                    } else {
                        state.selectedCategoryPath.joinToString(" › ")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (state.selectedCategoryPath.isEmpty()) scheme.onSurfaceVariant else scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (state.selectedCategoryPath.isNotEmpty()) {
                    Surface(
                        shape = CircleShape,
                        color = scheme.surfaceContainerHigh,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { state.selectedCategoryPath = emptyList() },
                    ) {
                        Text(
                            text = "重置",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.primary,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            levels.forEachIndexed { depth, options ->
                val selectedAtDepth = state.selectedCategoryPath.getOrNull(depth)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (depth > 0) {
                        Text(
                            text = "L${depth + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.primary.copy(alpha = 0.8f),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(end = 2.dp),
                        )
                    }
                    CategoryFilterChip(
                        label = if (depth == 0) "全部" else "全部子项",
                        selected = selectedAtDepth == null,
                        onClick = { state.selectCategoryAtLevel(depth, null) },
                    )
                    options.forEach { option ->
                        CategoryFilterChip(
                            label = option,
                            selected = selectedAtDepth == option,
                            onClick = { state.selectCategoryAtLevel(depth, option) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = if (selected) scheme.primaryContainer else scheme.surface,
        contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
        )
    }
}

@Composable
internal fun KnowledgeCardItem(
    card: KnowledgeCard,
    tone: KnowledgePalette,
    mode: KnowledgeStudyMode,
    onExpand: () -> Unit,
) {
    KnowledgeCardFace(
        card = card,
        tone = tone,
        mode = mode,
        onExpand = onExpand,
    )
}

@Composable
internal fun KnowledgeCardsDetailSheet(
    state: DocKnowledgeCardsState,
    palettes: List<KnowledgePalette>,
) {
    val activeCard = state.activeCard
    if (activeCard < 0) return
    val filtered = state.filtered
    val activePosition = filtered.indexOf(activeCard)
    if (activePosition >= 0) {
        val previous = filtered.getOrNull(activePosition - 1)
        val next = filtered.getOrNull(activePosition + 1)
        KnowledgeDetails(
            card = state.cards[activeCard],
            tone = palettes[activeCard % palettes.size],
            position = activePosition + 1,
            totalCount = filtered.size,
            onPrevious = previous?.let { { state.activeCard = it } },
            onNext = next?.let { { state.activeCard = it } },
            onDismiss = { state.activeCard = -1 },
        )
    }
}

@Composable
internal fun DocKnowledgeCards(
    block: ExamDocsSegment.CustomBlock,
    modifier: Modifier = Modifier,
) {
    val state = rememberDocKnowledgeCardsState(block)
    if (state.cards.isEmpty()) return

    var visibleCount by rememberSaveable(block) { mutableIntStateOf(KNOWLEDGE_PAGE_SIZE) }
    val palettes = rememberKnowledgePalettes()

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        KnowledgeCardsHeader(state = state)

        val filtered = state.filtered
        for (index in filtered.take(visibleCount)) {
            key(index) {
                KnowledgeCardFace(
                    card = state.cards[index],
                    tone = knowledgePalette(index),
                    mode = state.mode,
                    onExpand = { state.activeCard = index },
                )
            }
        }
        if (filtered.isEmpty()) {
            Text("没有匹配的知识点", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (filtered.size > visibleCount) {
            TextButton(
                onClick = { visibleCount += KNOWLEDGE_PAGE_SIZE },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text("加载更多（剩余 ${filtered.size - visibleCount} 个）")
            }
        }
    }
    KnowledgeCardsDetailSheet(state = state, palettes = palettes)
}

@Composable
private fun KnowledgeStudyModeTabs(
    selected: KnowledgeStudyMode,
    onSelect: (KnowledgeStudyMode) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val entries = KnowledgeStudyMode.entries
    val selectedIndex = entries.indexOf(selected).coerceAtLeast(0)
    Surface(
        shape = CircleShape,
        color = scheme.surfaceContainerHigh,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .width(136.dp)
                .height(34.dp)
                .padding(3.dp),
        ) {
            val tabWidth = maxWidth / entries.size
            val indicatorOffset by animateDpAsState(
                targetValue = tabWidth * selectedIndex,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
                label = "knowledgeModeIndicator",
            )
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(tabWidth)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(scheme.surface),
            )
            Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                entries.forEach { mode ->
                    val active = mode == selected
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelect(mode) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) scheme.onSurface else scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KnowledgeCardFace(
    card: KnowledgeCard,
    tone: KnowledgePalette,
    mode: KnowledgeStudyMode,
    onExpand: () -> Unit,
) {
    var contentRevealed by rememberSaveable(mode, card.title) { mutableStateOf(false) }
    val hideSummary = mode == KnowledgeStudyMode.Recite && !contentRevealed
    val subNodeCount = remember(card) { card.totalSubNodeCount() }

    Surface(
        color = tone.surface,
        contentColor = tone.ink,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onExpand),
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (card.category.isNotEmpty()) {
                Text(
                    text = card.category.joinToString(" › "),
                    style = MaterialTheme.typography.labelSmall,
                    color = lerp(tone.accent, tone.ink, 0.45f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = card.title,
                        fontFamily = GoogleSansFlex.Title.Emphasized.Large,
                        fontSize = 19.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = tone.ink,
                    )
                    card.subtitle?.takeIf(String::isNotBlank)?.let { sub ->
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.labelMedium,
                            color = lerp(tone.ink, tone.surface, 0.34f),
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    card.label?.takeIf(String::isNotBlank)?.let { label ->
                        KnowledgeBadge(label = label, tone = tone)
                    }
                    IconButton(
                        onClick = onExpand,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = HugeIcons.Fullscreen,
                            contentDescription = "查看 ${card.title} 的详细内容",
                            tint = tone.ink.copy(alpha = 0.78f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (hideSummary) {
                KnowledgeRevealChip(
                    label = "点击显示概括与要点",
                    tone = tone,
                    onClick = { contentRevealed = true },
                )
            } else {
                if (card.summary.isNotBlank()) {
                    Text(
                        text = card.summary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = lerp(tone.ink, tone.surface, 0.14f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 4.dp),
                    )
                }

                if (card.keyPoints.isNotEmpty()) {
                    Column(
                        modifier = Modifier.padding(end = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        card.keyPoints.take(3).forEach { point ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 7.dp)
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(tone.accent.copy(alpha = 0.75f)),
                                )
                                Text(
                                    text = point,
                                    fontSize = 13.5.sp,
                                    lineHeight = 19.sp,
                                    color = lerp(tone.ink, tone.surface, 0.18f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        if (card.keyPoints.size > 3) {
                            Text(
                                text = "还有 ${card.keyPoints.size - 3} 条核心要点…",
                                style = MaterialTheme.typography.labelSmall,
                                color = lerp(tone.accent, tone.ink, 0.45f),
                                modifier = Modifier.padding(start = 13.dp),
                            )
                        }
                    }
                }
            }

            if (card.tags.isNotEmpty() || subNodeCount > 0) {
                FlowRow(
                    modifier = Modifier.padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (subNodeCount > 0) {
                        Surface(
                            shape = CircleShape,
                            color = lerp(tone.surface, tone.accent, 0.16f),
                            contentColor = lerp(tone.accent, tone.ink, 0.65f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = HugeIcons.Menu03,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = "含 $subNodeCount 个子菜单",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                    card.tags.take(3).forEach { tag ->
                        Surface(
                            shape = CircleShape,
                            color = lerp(tone.surface, tone.accent, 0.11f),
                            contentColor = lerp(tone.accent, tone.ink, 0.58f),
                        ) {
                            Text(
                                text = "#$tag",
                                fontSize = 11.5.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KnowledgeRevealChip(
    label: String,
    tone: KnowledgePalette,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = lerp(tone.surface, tone.accent, 0.14f),
        contentColor = lerp(tone.accent, tone.ink, 0.68f),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(HugeIcons.Eye, contentDescription = null, modifier = Modifier.size(14.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun KnowledgeBadge(label: String, tone: KnowledgePalette) {
    Surface(
        shape = CircleShape,
        color = lerp(tone.surface, tone.accent, 0.16f),
        contentColor = lerp(tone.accent, tone.ink, 0.74f),
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KnowledgeDetails(
    card: KnowledgeCard,
    tone: KnowledgePalette,
    position: Int,
    totalCount: Int,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val scrollState = rememberScrollState()
    LaunchedEffect(card) { scrollState.scrollTo(0) }

    RikkaBottomSheet(
        onDismissRequest = onDismiss,
        title = card.title,
        subtitle = "$position / $totalCount",
        actions = {
            card.label?.takeIf(String::isNotBlank)?.let { label ->
                KnowledgeBadge(label = label, tone = tone)
            }
            IconButton(
                onClick = { onPrevious?.invoke() },
                enabled = onPrevious != null,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(HugeIcons.ArrowLeft01, "上一个知识点", modifier = Modifier.size(20.dp))
            }
            IconButton(
                onClick = { onNext?.invoke() },
                enabled = onNext != null,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(HugeIcons.ArrowRight01, "下一个知识点", modifier = Modifier.size(20.dp))
            }
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                color = tone.surface,
                contentColor = tone.ink,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (card.category.isNotEmpty()) {
                        Text(
                            text = card.category.joinToString(" › "),
                            style = MaterialTheme.typography.labelMedium,
                            color = lerp(tone.accent, tone.ink, 0.5f),
                        )
                    }
                    Text(
                        text = card.title,
                        fontFamily = GoogleSansFlex.Headline.Emphasized.Small,
                        fontSize = 24.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = tone.ink,
                    )
                    card.subtitle?.takeIf(String::isNotBlank)?.let { sub ->
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.bodyMedium,
                            color = lerp(tone.ink, tone.surface, 0.34f),
                        )
                    }
                    if (card.summary.isNotBlank()) {
                        Text(
                            text = card.summary,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            color = lerp(tone.ink, tone.surface, 0.1f),
                        )
                    }
                    if (card.tags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            card.tags.forEach { tag ->
                                Surface(
                                    shape = CircleShape,
                                    color = lerp(tone.surface, tone.accent, 0.14f),
                                    contentColor = lerp(tone.accent, tone.ink, 0.65f),
                                ) {
                                    Text(
                                        text = "#$tag",
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (card.children.isNotEmpty()) {
                KnowledgeMultiLevelTreeSection(
                    nodes = card.children,
                    tone = tone,
                )
            }

            if (card.detail.isNotBlank()) {
                KnowledgeDetailSection(
                    title = "详细解析",
                    icon = HugeIcons.Book02,
                    tone = tone,
                    defaultExpanded = true,
                ) {
                    Text(
                        text = card.detail,
                        fontSize = 14.5.sp,
                        lineHeight = 22.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            if (card.keyPoints.isNotEmpty()) {
                KnowledgeDetailSection(
                    title = "核心要点 (${card.keyPoints.size})",
                    icon = HugeIcons.Menu03,
                    tone = tone,
                    defaultExpanded = true,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        card.keyPoints.forEachIndexed { idx, point ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = tone.accent.copy(alpha = 0.16f),
                                    contentColor = tone.accent,
                                    modifier = Modifier.padding(top = 2.dp),
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                    )
                                }
                                Text(
                                    text = point,
                                    fontSize = 14.5.sp,
                                    lineHeight = 21.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            card.mnemonics?.takeIf(String::isNotBlank)?.let { mnemonics ->
                KnowledgeDetailSection(
                    title = "记忆口诀",
                    icon = HugeIcons.Idea,
                    tone = tone,
                    defaultExpanded = true,
                ) {
                    Text(
                        text = mnemonics,
                        fontSize = 14.5.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            if (card.pitfalls.isNotEmpty()) {
                KnowledgeDetailSection(
                    title = "易错提醒 (${card.pitfalls.size})",
                    icon = HugeIcons.AlertCircle,
                    tone = tone,
                    defaultExpanded = false,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        card.pitfalls.forEach { pitfall ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Text(
                                    text = "•",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                Text(
                                    text = pitfall,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KnowledgeMultiLevelTreeSection(
    nodes: List<KnowledgePointNode>,
    tone: KnowledgePalette,
) {
    val scheme = MaterialTheme.colorScheme
    var expandAllVersion by remember { mutableIntStateOf(0) }
    var expandAllTarget by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "知识脉络 · 多级菜单",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            TextButton(
                onClick = {
                    expandAllTarget = !expandAllTarget
                    expandAllVersion++
                },
            ) {
                Text(if (expandAllTarget) "全部收起" else "全部展开")
            }
        }
        Surface(
            color = scheme.surfaceContainerLow,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                nodes.forEachIndexed { index, node ->
                    if (index > 0) {
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.35f))
                    }
                    KnowledgeNodeItem(
                        node = node,
                        depth = 0,
                        tone = tone,
                        expandSignalVersion = expandAllVersion,
                        expandSignalValue = expandAllTarget,
                    )
                }
            }
        }
    }
}

@Composable
private fun KnowledgeNodeItem(
    node: KnowledgePointNode,
    depth: Int,
    tone: KnowledgePalette,
    expandSignalVersion: Int,
    expandSignalValue: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val hasExpandableContent = node.detail.isNotBlank() || node.children.isNotEmpty()
    var expanded by rememberSaveable(node.title, depth) { mutableStateOf(depth == 0 && node.children.size <= 3) }
    LaunchedEffect(expandSignalVersion) {
        if (expandSignalVersion > 0 && hasExpandableContent) {
            expanded = expandSignalValue
        }
    }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        label = "knowledgeNodeArrow",
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = hasExpandableContent) { expanded = !expanded }
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (hasExpandableContent) {
                Icon(
                    imageVector = HugeIcons.ArrowRight01,
                    contentDescription = if (expanded) "收起 ${node.title}" else "展开 ${node.title}",
                    tint = tone.accent,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(16.dp)
                        .rotate(rotation),
                )
            } else {
                Box(
                    modifier = Modifier
                        .padding(top = 7.dp, start = 5.dp, end = 5.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(tone.accent.copy(alpha = 0.6f)),
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = node.title,
                        style = if (depth == 0) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    node.tag?.takeIf(String::isNotBlank)?.let { tag ->
                        Surface(
                            shape = CircleShape,
                            color = tone.accent.copy(alpha = 0.14f),
                            contentColor = tone.accent,
                        ) {
                            Text(
                                text = tag,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (node.children.isNotEmpty()) {
                        Text(
                            text = "${node.children.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                if (node.summary.isNotBlank()) {
                    Text(
                        text = node.summary,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = expanded && hasExpandableContent,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(start = 13.dp, top = 2.dp, bottom = 4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(tone.accent.copy(alpha = 0.25f)),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (node.detail.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = scheme.surface,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = node.detail,
                                fontSize = 13.5.sp,
                                lineHeight = 20.sp,
                                color = scheme.onSurface,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                            )
                        }
                    }
                    node.children.forEach { child ->
                        KnowledgeNodeItem(
                            node = child,
                            depth = depth + 1,
                            tone = tone,
                            expandSignalVersion = expandSignalVersion,
                            expandSignalValue = expandSignalValue,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KnowledgeDetailSection(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tone: KnowledgePalette,
    defaultExpanded: Boolean,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var expanded by rememberSaveable(title) { mutableStateOf(defaultExpanded) }
    val rotation by animateFloatAsState(if (expanded) 90f else 0f, label = "knowledgeSectionArrow")

    Surface(
        color = scheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = HugeIcons.ArrowRight01,
                    contentDescription = null,
                    tint = tone.accent,
                    modifier = Modifier
                        .size(16.dp)
                        .rotate(rotation),
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tone.accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                ) {
                    content()
                }
            }
        }
    }
}

internal fun parseKnowledgeCards(block: ExamDocsSegment.CustomBlock): List<KnowledgeCard> {
    val code = block.blocks.asSequence()
        .filterIsInstance<ExamDocsSegment.Markdown>()
        .flatMap { it.document.blocks.asSequence() }
        .filterIsInstance<MarkdownBlock.CodeBlock>()
        .firstOrNull()?.code?.trim()

    if (!code.isNullOrEmpty()) {
        runCatching { knowledgeCardJson.decodeFromString<List<KnowledgeCard>>(code) }
            .getOrNull()
            ?.let { return it }
        runCatching { knowledgeCardJson.decodeFromString<KnowledgeCard>(code) }
            .getOrNull()
            ?.let { return listOf(it) }
    }

    val title = block.title?.takeIf(String::isNotBlank) ?: return emptyList()
    val paragraphs = mutableListOf<String>()
    val children = mutableListOf<KnowledgePointNode>()

    for (child in block.blocks) {
        when (child) {
            is ExamDocsSegment.Markdown -> {
                for (mdBlock in child.document.blocks) {
                    when (mdBlock) {
                        is MarkdownBlock.Paragraph -> {
                            val text = mdBlock.content.plainText().trim()
                            if (text.isNotEmpty()) paragraphs += text
                        }
                        is MarkdownBlock.ListBlock -> {
                            mdBlock.items.forEach { item ->
                                val text = item.children.joinToString(" ") { sub ->
                                    when (sub) {
                                        is MarkdownBlock.Paragraph -> sub.content.plainText().trim()
                                        else -> ""
                                    }
                                }.trim()
                                if (text.isNotEmpty()) {
                                    children += KnowledgePointNode(title = text)
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }
            is ExamDocsSegment.CustomBlock -> {
                children += segmentToKnowledgeNode(child)
            }
        }
    }

    return listOf(
        KnowledgeCard(
            title = title,
            label = block.attrs["label"],
            summary = paragraphs.firstOrNull().orEmpty(),
            detail = paragraphs.drop(1).joinToString("\n\n"),
            children = children,
        ),
    )
}

private fun segmentToKnowledgeNode(block: ExamDocsSegment.CustomBlock): KnowledgePointNode {
    val summaryParts = mutableListOf<String>()
    val subNodes = mutableListOf<KnowledgePointNode>()
    for (child in block.blocks) {
        when (child) {
            is ExamDocsSegment.Markdown -> {
                child.document.blocks.filterIsInstance<MarkdownBlock.Paragraph>().forEach { p ->
                    val text = p.content.plainText().trim()
                    if (text.isNotEmpty()) summaryParts += text
                }
            }
            is ExamDocsSegment.CustomBlock -> {
                subNodes += segmentToKnowledgeNode(child)
            }
        }
    }
    return KnowledgePointNode(
        title = block.title?.takeIf(String::isNotBlank) ?: block.type,
        summary = summaryParts.firstOrNull().orEmpty(),
        detail = summaryParts.drop(1).joinToString("\n\n"),
        tag = block.attrs["label"],
        children = subNodes,
    )
}
