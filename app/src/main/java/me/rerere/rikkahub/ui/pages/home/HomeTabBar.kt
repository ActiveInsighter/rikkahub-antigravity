package me.rerere.rikkahub.ui.pages.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Book02
import me.rerere.hugeicons.stroke.Message01
import me.rerere.hugeicons.stroke.Sparkles
import me.rerere.hugeicons.stroke.Tools
import me.rerere.rikkahub.R
import me.rerere.rikkahub.ui.context.HomeTab

@Composable
internal fun HomeTabBar(selected: HomeTab, onSelect: (HomeTab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val haptics = LocalHapticFeedback.current
    val tabs = HomeTab.entries
    val selectedPosition by animateFloatAsState(
        targetValue = selected.ordinal.toFloat(),
        animationSpec = motion.fastSpatialSpec(),
        label = "Home tab indicator",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(start = 16.dp, end = 16.dp, top = 5.dp, bottom = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            color = colors.surfaceContainerHigh,
            border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f)),
            shadowElevation = 4.dp,
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(4.dp)) {
                val slot = maxWidth / tabs.size
                val indicator = (slot - 6.dp).coerceIn(0.dp, 64.dp)
                Box(
                    Modifier
                        .offset {
                            val position = selectedPosition.coerceIn(0f, tabs.lastIndex.toFloat())
                            IntOffset(
                                x = (slot * position + (slot - indicator) / 2).roundToPx(),
                                y = 4.dp.roundToPx(),
                            )
                        }
                        .width(indicator)
                        .height(31.dp)
                        .background(colors.primaryContainer, CircleShape)
                )

                Row(Modifier.fillMaxWidth().selectableGroup()) {
                    for (tab in tabs) {
                        val isSelected = tab == selected
                        val iconTint by animateColorAsState(
                            targetValue = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            animationSpec = motion.fastEffectsSpec(),
                            label = "Tab icon tint",
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.08f else 1f,
                            animationSpec = motion.fastSpatialSpec(),
                            label = "Tab icon scale",
                        )
                        val (label, icon) = when (tab) {
                            HomeTab.Docs -> R.string.home_tab_docs to HugeIcons.Book02
                            HomeTab.Agent -> R.string.home_tab_agent to HugeIcons.Sparkles
                            HomeTab.Chat -> R.string.home_tab_chat to HugeIcons.Message01
                            HomeTab.Tool -> R.string.home_tab_tool to HugeIcons.Tools
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .testTag("home_tab_${tab.name.lowercase()}")
                                .selectable(selected = isSelected, role = Role.Tab) {
                                    if (!isSelected) {
                                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        onSelect(tab)
                                    }
                                }
                                .padding(top = 4.dp, bottom = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Box(Modifier.height(31.dp), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = iconTint,
                                    modifier = Modifier.size(21.dp).graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    },
                                )
                            }
                            Text(
                                text = stringResource(label),
                                style = MaterialTheme.typography.labelMediumEmphasized,
                                color = if (isSelected) colors.onSurface else colors.onSurfaceVariant,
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
