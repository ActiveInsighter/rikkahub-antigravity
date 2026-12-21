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
    fun slidingPillCentersOnEachSlotAtRest() {
        val rowWidth = 400f
        val maxPill = 74f
        val minInset = 6f
        for (index in 0..3) {
            val metrics = calculateSlidingPillMetrics(
                rowWidthPx = rowWidth,
                tabCount = 4,
                position = index.toFloat(),
                maxPillWidthPx = maxPill,
                minInsetPx = minInset,
            )
            val expectedCenter = (index + 0.5f) * 100f
            val actualCenter = metrics.leftPx + metrics.widthPx / 2f
            assertEquals(maxPill, metrics.widthPx, 0.01f)
            assertEquals(expectedCenter, actualCenter, 0.01f)
        }
    }

    @Test
    fun slidingPillStretchesSmoothlyMidTransitionAndStaysWithinBounds() {
        val rest = calculateSlidingPillMetrics(
            rowWidthPx = 400f,
            tabCount = 4,
            position = 1f,
            maxPillWidthPx = 74f,
            minInsetPx = 6f,
        )
        val mid = calculateSlidingPillMetrics(
            rowWidthPx = 400f,
            tabCount = 4,
            position = 1.5f,
            maxPillWidthPx = 74f,
            minInsetPx = 6f,
        )
        assertTrue("Expected pill to stretch mid-glide", mid.widthPx > rest.widthPx)
        assertEquals(200f, mid.leftPx + mid.widthPx / 2f, 0.01f)

        // Narrow pane clamping check
        val narrow = calculateSlidingPillMetrics(
            rowWidthPx = 180f,
            tabCount = 4,
            position = 3.4f,
            maxPillWidthPx = 74f,
            minInsetPx = 6f,
        )
        assertTrue(narrow.leftPx >= 0f)
        assertTrue(narrow.leftPx + narrow.widthPx <= 180.01f)
    }

    @Test
    fun slidingPillHandlesEmptyInputSafely() {
        val zero = calculateSlidingPillMetrics(0f, 4, 1f, 74f, 6f)
        assertEquals(0f, zero.widthPx, 0.001f)
        val noTabs = calculateSlidingPillMetrics(400f, 0, 0f, 74f, 6f)
        assertEquals(0f, noTabs.widthPx, 0.001f)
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
    fun tabHistoryWalksBackThroughVisitedTabsUntilHomeRoot() {
        val state = HomeTabHistoryState()
        assertEquals(HomeTab.Conversations, state.currentTab)
        assertFalse(state.canGoBack)
        assertNull(state.peekBackTarget())

        assertTrue(state.selectTab(HomeTab.Documents))
        assertTrue(state.selectTab(HomeTab.Agent))
        assertTrue(state.selectTab(HomeTab.Workflow))
        assertEquals(
            listOf(HomeTab.Conversations, HomeTab.Documents, HomeTab.Agent),
            state.history,
        )
        assertEquals(HomeTabViewState(HomeTab.Agent), state.peekBackTarget())

        assertTrue(state.popBack())
        assertEquals(HomeTab.Agent, state.currentTab)
        assertTrue(state.popBack())
        assertEquals(HomeTab.Documents, state.currentTab)
        assertTrue(state.popBack())
        assertEquals(HomeTab.Conversations, state.currentTab)
        assertFalse(state.canGoBack)
        assertFalse(state.popBack())
    }

    @Test
    fun tabHistoryDeduplicatesMruRevisitsAndResetsOnExplicitHomeTap() {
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
        assertFalse("Selecting current tab should report unchanged", state.selectTab(HomeTab.Documents))

        // Explicitly tapping Home tab clears history so Back exits cleanly.
        assertTrue(state.selectTab(HomeTab.Conversations))
        assertTrue(state.history.isEmpty())
        assertFalse(state.canGoBack)
    }

    @Test
    fun tabHistoryPrioritizesAssistantsSubviewBeforeExitingHome() {
        val state = HomeTabHistoryState()
        state.toggleAssistants()
        assertTrue(state.assistants)
        assertTrue(state.canGoBack)
        assertEquals(HomeTabViewState(HomeTab.Conversations, assistants = false), state.peekBackTarget())

        assertTrue(state.popBack())
        assertFalse(state.assistants)
        assertEquals(HomeTab.Conversations, state.currentTab)
        assertFalse(state.canGoBack)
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
        assertEquals(listOf(HomeTab.Conversations, HomeTab.Documents), restored.history)
        assertFalse(restored.assistants)
    }
}
