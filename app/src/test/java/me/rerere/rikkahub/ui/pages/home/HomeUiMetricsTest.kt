package me.rerere.rikkahub.ui.pages.home

import androidx.compose.foundation.shape.CircleShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeUiMetricsTest {
    @Test
    fun litTabMetricsCenterCappedIndicatorInsideEqualCellsAndMirrorInRtl() {
        val totalWidth = 412f
        val spacing = 4f
        val maxPill = 64f
        // 4 cells + 3 gaps of 4px = 400px -> each cell is 100px wide, indicator is 64px centered
        for (index in 0..3) {
            val ltr = calculateLitTabMetrics(
                totalWidthPx = totalWidth,
                tabCount = 4,
                litTabPosition = index.toFloat(),
                horizontalPaddingPx = 0f,
                itemSpacingPx = spacing,
                maxIndicatorWidthPx = maxPill,
                isRtl = false,
            )
            val expectedCenter = index * 104f + 50f
            assertEquals(maxPill, ltr.widthPx, 0.01f)
            assertEquals(expectedCenter, ltr.leftPx + ltr.widthPx * 0.5f, 0.01f)

            val rtl = calculateLitTabMetrics(
                totalWidthPx = totalWidth,
                tabCount = 4,
                litTabPosition = index.toFloat(),
                horizontalPaddingPx = 0f,
                itemSpacingPx = spacing,
                maxIndicatorWidthPx = maxPill,
                isRtl = true,
            )
            assertEquals(maxPill, rtl.widthPx, 0.01f)
            assertEquals(totalWidth - expectedCenter, rtl.leftPx + rtl.widthPx * 0.5f, 0.01f)
        }
    }

    @Test
    fun litTabMetricsSpanFullCellWhenUncappedAndHandleEmptyInputSafely() {
        val full = calculateLitTabMetrics(
            totalWidthPx = 412f,
            tabCount = 4,
            litTabPosition = 1.5f,
            itemSpacingPx = 4f,
            maxIndicatorWidthPx = 0f,
        )
        assertEquals(100f, full.widthPx, 0.01f)
        assertEquals(1.5f * 104f, full.leftPx, 0.01f)

        val zero = calculateLitTabMetrics(0f, 4, 1f)
        assertEquals(0f, zero.widthPx, 0.001f)
        val noTabs = calculateLitTabMetrics(400f, 0, 0f)
        assertEquals(0f, noTabs.widthPx, 0.001f)
    }

    @Test
    fun flourishImpulseStartsAndEndsAtZeroWithMidPeak() {
        assertEquals(0f, claudeFlourishImpulse(0f), 0.0001f)
        assertEquals(1f, claudeFlourishImpulse(0.35f), 0.001f)
        assertTrue(claudeFlourishImpulse(0.6f) in 0.1f..0.7f)
        assertEquals(0f, claudeFlourishImpulse(1f), 0.0001f)
    }

    @Test
    fun tabSelectionProgressInterpolatesSymmetrically() {
        assertEquals(1f, tabSelectionProgress(2, 2f), 0.0001f)
        assertEquals(0.5f, tabSelectionProgress(2, 1.5f), 0.0001f)
        assertEquals(0.5f, tabSelectionProgress(1, 1.5f), 0.0001f)
        assertEquals(0f, tabSelectionProgress(0, 1.5f), 0.0001f)
        assertEquals(0f, tabSelectionProgress(3, 1.5f), 0.0001f)
    }

    @Test
    fun pageTransitionValuesAreIdentityAtRestAndSmoothlyDampedOffCenter() {
        val rest = pageTransitionValues(0f)
        assertEquals(1f, rest.scale, 0.0001f)
        assertEquals(1f, rest.alpha, 0.0001f)
        assertEquals(0f, rest.parallaxFraction, 0.0001f)

        val offRight = pageTransitionValues(1f)
        val offLeft = pageTransitionValues(-1f)
        assertTrue(offRight.scale in 0.94f..0.99f)
        assertTrue(offRight.alpha in 0.50f..0.65f)
        assertEquals(offRight.scale, offLeft.scale, 0.0001f)
        assertEquals(-1f, offRight.parallaxFraction, 0.0001f)
        assertEquals(1f, offLeft.parallaxFraction, 0.0001f)

        val attenuated = pageTransitionValues(0f, attenuateAsIntermediate = true)
        assertTrue(attenuated.alpha < 0.25f)
    }

    @Test
    fun segmentedPillShapesMatchSegmentCount() {
        assertEquals(CircleShape, segmentedPillShape(0, 1))
        val left = segmentedPillShape(0, 2)
        val right = segmentedPillShape(1, 2)
        assertNotEquals(left, right)
        assertNotEquals(CircleShape, left)
        val middle = segmentedPillShape(1, 3)
        assertNotEquals(left, middle)
        assertNotEquals(right, middle)
    }

    @Test
    fun homeTabsPreserveExpectedOrder() {
        assertEquals(
            listOf(HomeTab.Documents, HomeTab.Agent, HomeTab.Conversations, HomeTab.Workflow),
            HomeTab.entries,
        )
    }

    @Test
    fun selectSectionSmartResetAndMruWalkBackMatchClaudeK41Spec() {
        val state = HomeTabHistoryState()
        assertEquals(HomeTab.Conversations, state.currentTab)
        assertEquals(RootBackPolicy.LeavesApp, state.rootBackPolicy)
        assertFalse(state.canGoBack)
        assertNull(state.peekBackTarget())

        val r1 = state.selectTab(HomeTab.Documents)
        assertTrue(r1.tabChanged)
        assertFalse(r1.showList)
        assertTrue(r1.closedOverlays)
        assertEquals(TabResetMode.PopToRoot, r1.resolvedReset)
        assertEquals(RootBackPolicy.WalksBack, state.rootBackPolicy)

        assertTrue(state.selectTab(HomeTab.Agent).tabChanged)
        assertTrue(state.selectTab(HomeTab.Workflow).tabChanged)
        assertEquals(
            listOf(HomeTab.Conversations, HomeTab.Documents, HomeTab.Agent),
            state.history,
        )
        assertEquals(HomeTabViewState(HomeTab.Agent), state.peekBackTarget())

        // Re-tapping active tab uses StackCopy + emits ShowList without mutating MRU history.
        val retap = state.selectTab(HomeTab.Workflow)
        assertFalse(retap.tabChanged)
        assertTrue(retap.showList)
        assertEquals(TabResetMode.StackCopy, retap.resolvedReset)
        assertEquals(
            listOf(HomeTab.Conversations, HomeTab.Documents, HomeTab.Agent),
            state.history,
        )

        // Back walks MRU history in reverse until returning to Conversations and exiting cleanly.
        assertTrue(state.popBack())
        assertEquals(HomeTab.Agent, state.currentTab)
        assertTrue(state.popBack())
        assertEquals(HomeTab.Documents, state.currentTab)
        assertTrue(state.popBack())
        assertEquals(HomeTab.Conversations, state.currentTab)
        assertEquals(RootBackPolicy.LeavesApp, state.rootBackPolicy)
        assertFalse(state.canGoBack)
        assertFalse(state.popBack())
    }

    @Test
    fun tabHistoryDeduplicatesMruRevisitsAnchorsHomeAndRespectsBackPriorityTree() {
        val state = HomeTabHistoryState()
        state.selectTab(HomeTab.Documents)
        state.selectTab(HomeTab.Agent)
        state.selectTab(HomeTab.Workflow)
        // Re-visiting Documents promotes it and deduplicates history.
        state.selectTab(HomeTab.Documents)
        assertEquals(HomeTab.Documents, state.currentTab)
        assertEquals(
            listOf(HomeTab.Conversations, HomeTab.Agent, HomeTab.Workflow),
            state.history,
        )

        // Explicitly tapping Conversations anchors back at Home so Back exits cleanly.
        state.selectTab(HomeTab.Conversations)
        assertTrue(state.history.isEmpty())
        assertEquals(RootBackPolicy.LeavesApp, state.rootBackPolicy)

        // Back decision priority: Claimed > DismissOverlay > PopSubview > ExitApp.
        state.toggleAssistants()
        assertEquals(
            HomeBackDecision.Claimed,
            state.resolveBackDecision(hasClaimedBack = true, hasDismissibleOverlay = true),
        )
        assertEquals(
            HomeBackDecision.DismissOverlay,
            state.resolveBackDecision(hasClaimedBack = false, hasDismissibleOverlay = true),
        )
        assertEquals(HomeBackDecision.PopSubview, state.resolveBackDecision())
        assertTrue(state.popBack())
        assertFalse(state.assistants)
        assertEquals(HomeBackDecision.ExitApp, state.resolveBackDecision())
    }

    @Test
    fun tabHistoryPersistsThroughSaverRoundTrip() {
        val state = HomeTabHistoryState()
        state.selectTab(HomeTab.Documents)
        state.selectTab(HomeTab.Workflow)

        val saved = with(HomeTabHistoryState.Saver) {
            androidx.compose.runtime.saveable.SaverScope { true }.save(state)
        }!!
        val restored = HomeTabHistoryState.Saver.restore(saved)!!
        assertEquals(HomeTab.Workflow, restored.currentTab)
        assertEquals(RootBackPolicy.WalksBack, restored.rootBackPolicy)
        assertEquals(listOf(HomeTab.Conversations, HomeTab.Documents), restored.history)
        assertFalse(restored.assistants)
    }
}
