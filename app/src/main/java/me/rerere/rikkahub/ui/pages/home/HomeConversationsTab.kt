package me.rerere.rikkahub.ui.pages.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.Pin
import me.rerere.hugeicons.stroke.PinOff
import me.rerere.hugeicons.stroke.Refresh01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.agent.AgentDemoFixtures
import me.rerere.rikkahub.data.datastore.ConversationSortOrder
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.getAssistantById
import me.rerere.rikkahub.data.model.Avatar
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.ui.components.ui.UIAvatar
import me.rerere.rikkahub.ui.pages.chat.ConversationListItem
import me.rerere.rikkahub.utils.toLocalString
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.uuid.Uuid

/** 会话 tab：全部会话平铺成清爽的列表，按置顶 / 日期加小标题；空库时展示可点击预览的本地示例会话 */
@Composable
fun ConversationsTab(
    conversations: LazyPagingItems<ConversationListItem>,
    generatingIds: Set<Uuid>,
    selectedId: String?,
    settings: Settings,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onClick: (Conversation) -> Unit,
    onTogglePinned: (Conversation) -> Unit,
    onRegenerateTitle: (Conversation) -> Unit,
    onDelete: (Conversation) -> Unit,
    onOpenDemoAgent: ((Uuid) -> Unit)? = null,
    palette: HomePalette = rememberHomePalette(),
) {
    // 首次加载完成前不显示空状态，避免一闪而过
    if (conversations.itemCount == 0 && conversations.loadState.refresh is LoadState.NotLoading) {
        DemoConversationsPlaceholder(
            contentPadding = contentPadding,
            palette = palette,
            onOpenDemoAgent = onOpenDemoAgent,
        )
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        items(
            count = conversations.itemCount,
            key = conversations.itemKey { item ->
                when (item) {
                    is ConversationListItem.DateHeader -> "date_${item.sortOrder}_${item.date}"
                    is ConversationListItem.PinnedHeader -> "pinned_header"
                    is ConversationListItem.Item -> item.conversation.id.toString()
                }
            },
            contentType = conversations.itemContentType { it::class },
        ) { index ->
            when (val item = conversations[index]) {
                is ConversationListItem.PinnedHeader -> GroupHeader(
                    label = stringResource(R.string.pinned_chats),
                    icon = HugeIcons.Pin,
                    first = index == 0,
                    modifier = Modifier.animateItem(),
                )

                is ConversationListItem.DateHeader -> GroupHeader(
                    label = item.label,
                    first = index == 0,
                    modifier = Modifier.animateItem(),
                )

                is ConversationListItem.Item -> {
                    ConversationRow(
                        conversation = item.conversation,
                        settings = settings,
                        generating = item.conversation.id in generatingIds,
                        selected = item.conversation.id.toString() == selectedId,
                        palette = palette,
                        onClick = { onClick(item.conversation) },
                        onTogglePinned = { onTogglePinned(item.conversation) },
                        onRegenerateTitle = { onRegenerateTitle(item.conversation) },
                        onDelete = { onDelete(item.conversation) },
                        modifier = Modifier.animateItem(),
                    )
                }

                null -> Unit
            }
        }
    }
}

@Composable
private fun DemoConversationsPlaceholder(
    contentPadding: PaddingValues,
    palette: HomePalette,
    onOpenDemoAgent: ((Uuid) -> Unit)?,
) {
    val demos = remember { AgentDemoFixtures.demoConversations() }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        item(key = "demo_chat_banner") {
            HomeSectionLabel(
                text = "快速预览",
                badge = "本地示例",
                palette = palette,
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.cardSurface,
                border = BorderStroke(0.6.dp, palette.divider),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "暂无本地聊天记录，以下为内置示例对话（无需登录），点击可直接查看 AI 回复、思考块弹窗与智能代码高亮。开始真实对话后将自动隐藏。",
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        items(demos, key = { "demo_conv_${it.id}" }) { demo ->
            val assistantLabel = if (demo.id == AgentDemoFixtures.PRIMARY_DEMO_ID) {
                "Antigravity Agent"
            } else {
                "Claude Code"
            }
            val timeLabel = demo.updateAt.toHomeShortDate()
            Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 1.dp)) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(enabled = onOpenDemoAgent != null) {
                            onOpenDemoAgent?.invoke(demo.id)
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        UIAvatar(
                            name = assistantLabel,
                            value = Avatar.Dummy,
                            onClick = { onOpenDemoAgent?.invoke(demo.id) },
                            modifier = Modifier.size(46.dp),
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = demo.title,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 15.5.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = palette.demoBadgeBg,
                                        contentColor = palette.demoBadgeContent,
                                    ) {
                                        Text(
                                            text = "示例",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = timeLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                    maxLines = 1,
                                )
                            }
                            Text(
                                text = "$assistantLabel · ${demo.preview}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupHeader(
    label: String,
    first: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    Row(
        modifier = modifier.padding(
            start = 20.dp,
            end = 20.dp,
            top = if (first) 6.dp else 18.dp,
            bottom = 6.dp,
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ConversationRow(
    conversation: Conversation,
    settings: Settings,
    generating: Boolean,
    selected: Boolean,
    palette: HomePalette,
    onClick: () -> Unit,
    onTogglePinned: () -> Unit,
    onRegenerateTitle: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showMenu by remember { mutableStateOf(false) }
    val assistant = settings.getAssistantById(conversation.assistantId)
    val assistantName = assistant?.name?.ifBlank { null }
        ?: stringResource(R.string.assistant_page_default_assistant)
    val nameColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
    val generatingColor = palette.statusDot
    val replyingText = stringResource(R.string.home_page_replying)
    val supportingText = remember(
        assistantName,
        conversation.preview,
        generating,
        replyingText,
        nameColor,
        generatingColor,
    ) {
        buildAnnotatedString {
            val message = if (generating) replyingText else conversation.preview
            if (message.isEmpty()) {
                append(assistantName)
                return@buildAnnotatedString
            }
            withStyle(SpanStyle(color = nameColor, fontWeight = FontWeight.Medium)) {
                append(assistantName)
                append(" · ")
            }
            if (generating) {
                withStyle(SpanStyle(color = generatingColor, fontWeight = FontWeight.Medium)) {
                    append(message)
                }
            } else {
                append(message)
            }
        }
    }
    val timeLabel = when (settings.displaySetting.conversationSortOrder) {
        ConversationSortOrder.CREATE_TIME -> conversation.createAt
        ConversationSortOrder.UPDATE_TIME -> conversation.updateAt
    }.toConversationTime(conversation.isPinned)

    Box(modifier = modifier.padding(horizontal = 10.dp, vertical = 1.dp)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (selected) palette.cardHighlight else Color.Transparent,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { showMenu = true },
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UIAvatar(
                    name = assistantName,
                    value = assistant?.avatar ?: Avatar.Dummy,
                    loading = generating,
                    onClick = onClick,
                    modifier = Modifier.size(46.dp),
                )
                Spacer(Modifier.width(14.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = conversation.title.ifBlank { stringResource(R.string.chat_page_new_message) },
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.5.sp,
                                fontWeight = if (generating) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = supportingText,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        ConversationMenu(
            expanded = showMenu,
            pinned = conversation.isPinned,
            onDismiss = { showMenu = false },
            onTogglePinned = onTogglePinned,
            onRegenerateTitle = onRegenerateTitle,
            onDelete = onDelete,
        )
    }
}

@Composable
private fun ConversationMenu(
    expanded: Boolean,
    pinned: Boolean,
    onDismiss: () -> Unit,
    onTogglePinned: () -> Unit,
    onRegenerateTitle: () -> Unit,
    onDelete: () -> Unit,
) {
    DropdownMenuPopup(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuGroup(shapes = MenuDefaults.groupShape(index = 0, count = 2)) {
            DropdownMenuItem(
                text = { Text(stringResource(if (pinned) R.string.unpin_chat else R.string.pin_chat)) },
                leadingIcon = { Icon(if (pinned) HugeIcons.PinOff else HugeIcons.Pin, null) },
                shape = MenuDefaults.itemShape(index = 0, count = 2).shape,
                onClick = {
                    onDismiss()
                    onTogglePinned()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.chat_page_regenerate_title)) },
                leadingIcon = { Icon(HugeIcons.Refresh01, null) },
                shape = MenuDefaults.itemShape(index = 1, count = 2).shape,
                onClick = {
                    onDismiss()
                    onRegenerateTitle()
                },
            )
        }
        Spacer(Modifier.height(MenuDefaults.GroupSpacing))
        DropdownMenuGroup(shapes = MenuDefaults.groupShape(index = 1, count = 2)) {
            val errorColor = MaterialTheme.colorScheme.error
            DropdownMenuItem(
                text = { Text(stringResource(R.string.chat_page_delete)) },
                leadingIcon = { Icon(HugeIcons.Delete01, null) },
                shape = MenuDefaults.itemShape(index = 0, count = 1).shape,
                colors = MenuDefaults.itemColors(textColor = errorColor, leadingIconColor = errorColor),
                onClick = {
                    onDismiss()
                    onDelete()
                },
            )
        }
    }
}

// 日期分组里日期已经在标题上了，行尾只显示时间；置顶分组不按日期分，不是今天的显示日期
private fun Instant.toConversationTime(pinned: Boolean): String {
    val dateTime = atZone(ZoneId.systemDefault())
    val date = dateTime.toLocalDate()
    val today = LocalDate.now()
    return if (pinned && date != today) {
        date.toLocalString(includeYear = date.year != today.year)
    } else {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault()).format(dateTime)
    }
}
