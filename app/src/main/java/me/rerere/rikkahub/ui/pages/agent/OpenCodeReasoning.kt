package me.rerere.rikkahub.ui.pages.agent

import me.rerere.ai.core.ReasoningLevel

internal val openCodeLevels = listOf(ReasoningLevel.AUTO, ReasoningLevel.LOW, ReasoningLevel.HIGH, ReasoningLevel.MAX)

internal fun openCodeLevel(level: ReasoningLevel) = when (level) {
    ReasoningLevel.XHIGH, ReasoningLevel.MEDIUM, ReasoningLevel.OFF -> ReasoningLevel.AUTO
    else -> level
}
