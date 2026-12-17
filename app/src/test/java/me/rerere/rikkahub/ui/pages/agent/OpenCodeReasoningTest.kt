package me.rerere.rikkahub.ui.pages.agent

import me.rerere.ai.core.ReasoningLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class OpenCodeReasoningTest {
    @Test
    fun flashOffersOnlySupportedEfforts() {
        assertEquals(listOf("AUTO", "LOW", "HIGH", "MAX"), openCodeLevels.map { it.name })
        for (level in ReasoningLevel.entries) {
            assertEquals(if (level in openCodeLevels) level else ReasoningLevel.AUTO, openCodeLevel(level))
        }
    }
}
