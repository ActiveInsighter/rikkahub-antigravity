package me.rerere.rikkahub.ui.pages.examdocs.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import me.rerere.bettertext.markdown.MarkdownBlock
import me.rerere.bettertext.markdown.plainText
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowLeft01
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.Eye
import me.rerere.hugeicons.stroke.Fullscreen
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
internal data class KnowledgeItem(
    val title: String,
    val tag: String? = null,
    val summary: String = "",
    val content: String = "",
    val notes: List<String> = emptyList(),
)

@Immutable
@Serializable
internal data class KnowledgeCard(
    val title: String,
    val tag: String? = null,
    val summary: String = "",
    val items: List<KnowledgeItem> = emptyList(),
)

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
    var activeCard by mutableIntStateOf(-1)
    var activeItem by mutableIntStateOf(-1)

    val filtered by derivedStateOf {
        val term = query.trim()
        if (term.isEmpty()) {
            cards.indices.toList()
        } else {
            cards.indices.filter { index -> cards[index].matchesQuery(term) }
        }
    }
}

private fun KnowledgeCard.matchesQuery(term: String): Boolean {
    if (title.contains(term, ignoreCase = true)) return true
    if (tag?.contains(term, ignoreCase = true) == true) return true
    if (summary.contains(term, ignoreCase = true)) return true
    return items.any { item ->
        item.title.contains(term, ignoreCase = true) ||
            item.summary.contains(term, ignoreCase = true) ||
            item.content.contains(term, ignoreCase = true) ||
            item.notes.any { it.contains(term, ignoreCase = true) }
    }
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
        if (state.cards.size > 10) {
            OutlinedTextField(
                value = state.query,
                onValueChange = { state.query = it },
                placeholder = { Text("搜索知识点或内容") },
                leadingIcon = { Icon(HugeIcons.Search01, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            )
        }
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
    if (activePosition < 0) return

    val card = state.cards[activeCard]
    val tone = palettes[activeCard % palettes.size]
    val previous = filtered.getOrNull(activePosition - 1)
    val next = filtered.getOrNull(activePosition + 1)

    // Level 1 Popup: Knowledge Card Overview + Single-Level Item Menu
    KnowledgeCardOverviewSheet(
        card = card,
        tone = tone,
        position = activePosition + 1,
        totalCount = filtered.size,
        onPrevious = previous?.let {
            {
                state.activeItem = -1
                state.activeCard = it
            }
        },
        onNext = next?.let {
            {
                state.activeItem = -1
                state.activeCard = it
            }
        },
        onSelectItem = { itemIndex -> state.activeItem = itemIndex },
        onDismiss = {
            state.activeItem = -1
            state.activeCard = -1
        },
    )

    // Level 2 Popup: Selected Menu Item Detail
    val activeItemIndex = state.activeItem
    if (activeItemIndex in card.items.indices) {
        val item = card.items[activeItemIndex]
        val prevItem = if (activeItemIndex > 0) activeItemIndex - 1 else null
        val nextItem = if (activeItemIndex < card.items.lastIndex) activeItemIndex + 1 else null
        KnowledgeItemDetailSheet(
            cardTitle = card.title,
            item = item,
            tone = tone,
            position = activeItemIndex + 1,
            totalCount = card.items.size,
            onPrevious = prevItem?.let { { state.activeItem = it } },
            onNext = nextItem?.let { { state.activeItem = it } },
            onDismiss = { state.activeItem = -1 },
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
                    onExpand = {
                        state.activeItem = -1
                        state.activeCard = index
                    },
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

@Composable
private fun KnowledgeCardFace(
    card: KnowledgeCard,
    tone: KnowledgePalette,
    mode: KnowledgeStudyMode,
    onExpand: () -> Unit,
) {
    var revealed by rememberSaveable(mode, card.title) { mutableStateOf(false) }
    val hidden = mode == KnowledgeStudyMode.Recite && !revealed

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = card.title,
                    fontFamily = GoogleSansFlex.Title.Emphasized.Large,
                    fontSize = 18.5.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = tone.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                card.tag?.takeIf(String::isNotBlank)?.let { tag ->
                    KnowledgeBadge(label = tag, tone = tone)
                }
                IconButton(
                    onClick = onExpand,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = HugeIcons.Fullscreen,
                        contentDescription = "展开 ${card.title}",
                        tint = tone.ink.copy(alpha = 0.78f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (hidden) {
                KnowledgeRevealChip(
                    label = "点击显示概括",
                    tone = tone,
                    onClick = { revealed = true },
                )
            } else {
                if (card.summary.isNotBlank()) {
                    Text(
                        text = card.summary,
                        fontSize = 14.sp,
                        lineHeight = 20.5.sp,
                        color = lerp(tone.ink, tone.surface, 0.14f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = 4.dp),
                    )
                }

                if (card.items.isNotEmpty()) {
                    Column(
                        modifier = Modifier.padding(top = 2.dp, end = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        card.items.take(3).forEachIndexed { idx, item ->
                            KnowledgePreviewRow(
                                indexLabel = item.tag?.takeIf(String::isNotBlank) ?: "${idx + 1}",
                                title = item.title,
                                tone = tone,
                            )
                        }
                        if (card.items.size > 3) {
                            Text(
                                text = "共 ${card.items.size} 项内容 · 点击展开",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = lerp(tone.accent, tone.ink, 0.55f),
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KnowledgePreviewRow(
    indexLabel: String,
    title: String,
    tone: KnowledgePalette,
) {
    val pillBg = lerp(tone.surface, tone.accent, 0.15f)
    val pillInk = lerp(tone.accent, tone.ink, 0.65f)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = CircleShape,
            color = pillBg,
            contentColor = pillInk,
            modifier = Modifier.defaultMinSize(minWidth = 26.dp),
        ) {
            Text(
                text = indexLabel,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        Text(
            text = title,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Medium,
            color = lerp(tone.ink, tone.surface, 0.08f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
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

@Composable
private fun KnowledgeCardOverviewSheet(
    card: KnowledgeCard,
    tone: KnowledgePalette,
    position: Int,
    totalCount: Int,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    onSelectItem: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scrollState = rememberScrollState()
    LaunchedEffect(card) { scrollState.scrollTo(0) }

    RikkaBottomSheet(
        onDismissRequest = onDismiss,
        title = card.title,
        subtitle = "$position / $totalCount",
        actions = {
            card.tag?.takeIf(String::isNotBlank)?.let { tag ->
                KnowledgeBadge(label = tag, tone = tone)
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
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = card.title,
                        fontFamily = GoogleSansFlex.Headline.Emphasized.Small,
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = tone.ink,
                    )
                    if (card.summary.isNotBlank()) {
                        Text(
                            text = card.summary,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            color = lerp(tone.ink, tone.surface, 0.1f),
                        )
                    }
                }
            }

            if (card.items.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "知识目录",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "点击查看详情",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    card.items.forEachIndexed { index, item ->
                        Surface(
                            color = scheme.surfaceContainerLow,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onSelectItem(index) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = tone.surface,
                                    contentColor = tone.ink,
                                    modifier = Modifier.defaultMinSize(minWidth = 28.dp),
                                ) {
                                    Text(
                                        text = "${index + 1}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = scheme.onSurface,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        item.tag?.takeIf(String::isNotBlank)?.let { tag ->
                                            Surface(
                                                shape = CircleShape,
                                                color = tone.surface,
                                                contentColor = tone.ink,
                                            ) {
                                                Text(
                                                    text = tag,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                    if (item.summary.isNotBlank()) {
                                        Text(
                                            text = item.summary,
                                            fontSize = 13.5.sp,
                                            lineHeight = 19.sp,
                                            color = scheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = HugeIcons.ArrowRight01,
                                    contentDescription = "查看 ${item.title}",
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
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
private fun KnowledgeItemDetailSheet(
    cardTitle: String,
    item: KnowledgeItem,
    tone: KnowledgePalette,
    position: Int,
    totalCount: Int,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scrollState = rememberScrollState()
    LaunchedEffect(item) { scrollState.scrollTo(0) }

    RikkaBottomSheet(
        onDismissRequest = onDismiss,
        title = item.title,
        subtitle = "$cardTitle · $position / $totalCount",
        canNavigateBack = true,
        onNavigateBack = onDismiss,
        actions = {
            item.tag?.takeIf(String::isNotBlank)?.let { tag ->
                KnowledgeBadge(label = tag, tone = tone)
            }
            IconButton(
                onClick = { onPrevious?.invoke() },
                enabled = onPrevious != null,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(HugeIcons.ArrowLeft01, "上一项", modifier = Modifier.size(20.dp))
            }
            IconButton(
                onClick = { onNext?.invoke() },
                enabled = onNext != null,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(HugeIcons.ArrowRight01, "下一项", modifier = Modifier.size(20.dp))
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
            if (item.summary.isNotBlank()) {
                Surface(
                    color = tone.surface,
                    contentColor = tone.ink,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = item.summary,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }

            if (item.content.isNotBlank()) {
                Surface(
                    color = scheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "详细解析",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        )
                        Text(
                            text = item.content,
                            fontSize = 14.5.sp,
                            lineHeight = 22.sp,
                            color = scheme.onSurface,
                        )
                    }
                }
            }

            if (item.notes.isNotEmpty()) {
                Surface(
                    color = scheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "要点提示",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        )
                        item.notes.forEachIndexed { idx, note ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = tone.surface,
                                    contentColor = tone.ink,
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
                                    text = note,
                                    fontSize = 14.5.sp,
                                    lineHeight = 21.sp,
                                    color = scheme.onSurface,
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
    val items = mutableListOf<KnowledgeItem>()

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
                                    items += KnowledgeItem(title = text)
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }
            is ExamDocsSegment.CustomBlock -> {
                val childParagraphs = child.blocks
                    .filterIsInstance<ExamDocsSegment.Markdown>()
                    .flatMap { it.document.blocks }
                    .filterIsInstance<MarkdownBlock.Paragraph>()
                    .map { it.content.plainText().trim() }
                    .filter { it.isNotEmpty() }
                items += KnowledgeItem(
                    title = child.title?.takeIf(String::isNotBlank) ?: child.type,
                    tag = child.attrs["tag"] ?: child.attrs["label"],
                    summary = childParagraphs.firstOrNull().orEmpty(),
                    content = childParagraphs.drop(1).joinToString("\n\n"),
                )
            }
        }
    }

    return listOf(
        KnowledgeCard(
            title = title,
            tag = block.attrs["tag"] ?: block.attrs["label"],
            summary = paragraphs.joinToString("\n\n"),
            items = items,
        ),
    )
}
