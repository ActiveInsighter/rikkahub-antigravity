package me.rerere.rikkahub.ui.components.nav

import androidx.navigationevent.NavigationEvent
import me.rerere.rikkahub.ui.theme.AmoledNeutralSurfaceTokens
import me.rerere.rikkahub.ui.theme.DarkNeutralSurfaceTokens
import me.rerere.rikkahub.ui.theme.LightNeutralSurfaceTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class NavMotionAndTokensTest {
    @Test
    fun lightSurfaceTokensAreStrictlyAchromaticNeutral() {
        val neutralSurfaces = listOf(
            LightNeutralSurfaceTokens.shellBackdrop,
            LightNeutralSurfaceTokens.contentSheet,
            LightNeutralSurfaceTokens.pageBackground,
            LightNeutralSurfaceTokens.drawerContainer,
            LightNeutralSurfaceTokens.drawerControlSurface,
            LightNeutralSurfaceTokens.drawerSelectedItem,
            LightNeutralSurfaceTokens.drawerRecessBackdrop,
            LightNeutralSurfaceTokens.topBarControlSurface,
            LightNeutralSurfaceTokens.cardMuted,
            LightNeutralSurfaceTokens.cardSelected,
            LightNeutralSurfaceTokens.activeTabPill,
            LightNeutralSurfaceTokens.primaryActionContainer,
            LightNeutralSurfaceTokens.primaryActionContent,
            LightNeutralSurfaceTokens.secondaryActionContainer,
            LightNeutralSurfaceTokens.containerHighest,
            LightNeutralSurfaceTokens.inkPrimary,
            LightNeutralSurfaceTokens.inkSecondary,
            LightNeutralSurfaceTokens.inkMuted,
            LightNeutralSurfaceTokens.hairline,
        )
        neutralSurfaces.forEach { color ->
            assertEquals("Expected neutral R==G for $color", color.red, color.green, 0.001f)
            assertEquals("Expected neutral G==B for $color", color.green, color.blue, 0.001f)
        }
        assertTrue(DarkNeutralSurfaceTokens.contentSheet.red > DarkNeutralSurfaceTokens.shellBackdrop.red)
        assertEquals(0f, AmoledNeutralSurfaceTokens.shellBackdrop.red, 0.0001f)
    }

    @Test
    fun drawerRecessProgressHandlesClosedMidOpenAndNan() {
        assertEquals(0f, calculateDrawerRecessProgress(-300f, 300f, fallbackOpen = false), 0.0001f)
        assertEquals(0.5f, calculateDrawerRecessProgress(-150f, 300f, fallbackOpen = false), 0.0001f)
        assertEquals(1f, calculateDrawerRecessProgress(0f, 300f, fallbackOpen = false), 0.0001f)
        assertEquals(0f, calculateDrawerRecessProgress(Float.NaN, 300f, fallbackOpen = false), 0.0001f)
        assertEquals(1f, calculateDrawerRecessProgress(Float.NaN, 300f, fallbackOpen = true), 0.0001f)
        assertEquals(0f, calculateDrawerRecessProgress(-100f, 0f, fallbackOpen = false), 0.0001f)
    }

    @Test
    fun drawerRecessMetricsAreIdentityClosedAndRecessedOpen() {
        val closed = calculateDrawerRecessMetrics(0f)
        assertEquals(1f, closed.scale, 0.0001f)
        assertEquals(0f, closed.cornerRadiusDp, 0.0001f)
        assertEquals(0f, closed.backdropAlpha, 0.0001f)

        val open = calculateDrawerRecessMetrics(1f)
        assertTrue(open.scale in 0.91f..0.94f)
        assertEquals(28f, open.cornerRadiusDp, 0.01f)
        assertEquals(1f, open.backdropAlpha, 0.0001f)
        assertTrue(open.translationXFraction > 0f)
    }

    @Test
    fun claudeV2EasingsAndNormalizedPushCurveMatchReportSpecs() {
        assertEquals(0.09f, ClaudePush200Easing.transform(0f), 0.0001f)
        assertEquals(0.59f, ClaudePush200Easing.transform(0.5f), 0.0001f)
        assertEquals(1.0f, ClaudePush200Easing.transform(0.91f), 0.0001f)
        assertEquals(1.0f, ClaudePush200Easing.transform(1.0f), 0.0001f)

        assertTrue(ClaudePushHostEasing.transform(0f) > 0f)
        assertEquals(1.0f, ClaudePushHostEasing.transform(0.90f), 0.0001f)

        assertEquals(0f, claudePushNormalizedEase(0f), 0.0001f)
        assertEquals(1.0f, claudePushNormalizedEase(2f / 3f), 0.002f)
        assertEquals(1.049f, claudePushNormalizedEase(1.0f), 0.005f)
    }

    @Test
    fun claudeV2PushTransformUses30dpRoundedPixelsRtlFlipAndSettleScale() {
        val density = 3f
        val enterStart = calculateClaudePushLayerTransform(
            progress = 1f,
            role = ClaudeSceneRole.ENTER_FRONT,
            density = density,
            isRtl = false,
        )
        val expectedStartPx = (CLAUDE_PUSH_OFFSET_DP * density * claudePushNormalizedEase(1f)).roundToInt().toFloat()
        assertEquals(expectedStartPx, enterStart.translationX, 0.01f)
        assertEquals(0f, enterStart.alpha, 0.0001f)
        assertEquals(0f, enterStart.zIndex, 0.0001f)
        assertEquals(1f, enterStart.scale, 0.0001f)

        val enterStartRtl = calculateClaudePushLayerTransform(
            progress = 1f,
            role = ClaudeSceneRole.ENTER_FRONT,
            density = density,
            isRtl = true,
        )
        assertEquals(-expectedStartPx, enterStartRtl.translationX, 0.01f)

        val exitBack = calculateClaudePushLayerTransform(
            progress = 0.5f,
            role = ClaudeSceneRole.EXIT_BACK,
            density = density,
            isRtl = false,
        )
        assertTrue("Back role should shift negative in LTR", exitBack.translationX < 0f)
        assertEquals(-1f, exitBack.zIndex, 0.0001f)
        assertEquals(1f, exitBack.alpha, 0.0001f)

        val nearRest = calculateClaudePushLayerTransform(
            progress = 0.001f,
            role = ClaudeSceneRole.ENTER_FRONT,
            density = density,
        )
        assertEquals(0f, nearRest.translationX, 0.0001f)
        assertEquals(1f + 0.05f * 0.001f, nearRest.scale, 0.0001f)
    }

    @Test
    fun predictiveBackFrameKeepsForegroundOpaqueDuringDragAndBackgroundFullBleed() {
        val width = 1080f
        val height = 2400f
        val density = 3f

        val startDrag = calculateClaudePredictiveBackFrame(
            dragProgress = 0.05f,
            commitProgress = 0f,
            swipeEdge = NavigationEvent.EDGE_LEFT,
            widthPx = width,
            heightPx = height,
            density = density,
        )
        val fullDragLeft = calculateClaudePredictiveBackFrame(
            dragProgress = 1f,
            commitProgress = 0f,
            swipeEdge = NavigationEvent.EDGE_LEFT,
            widthPx = width,
            heightPx = height,
            density = density,
            deltaTouchYPx = 180f,
        )
        val fullDragRight = calculateClaudePredictiveBackFrame(
            dragProgress = 1f,
            commitProgress = 0f,
            swipeEdge = NavigationEvent.EDGE_RIGHT,
            widthPx = width,
            heightPx = height,
            density = density,
            deltaTouchYPx = 180f,
        )

        // Foreground stays 100% opaque throughout drag (never vanishes at 5%) and scales 1 -> 0.90.
        assertEquals(1f, startDrag.foreground.alpha, 0.0001f)
        assertEquals(1f, fullDragLeft.foreground.alpha, 0.0001f)
        assertEquals(1f, fullDragRight.foreground.alpha, 0.0001f)
        assertEquals(0.90f, fullDragLeft.foreground.scale, 0.0001f)

        // Edge-aware shift pulls cleanly away from swiped edge.
        val expectedShift = (width * 0.05f) - (8f * density)
        assertEquals(expectedShift, fullDragLeft.foreground.translationX, 0.01f)
        assertEquals(-expectedShift, fullDragRight.foreground.translationX, 0.01f)
        assertTrue(fullDragLeft.foreground.translationY > 0f)

        // Background stays 100% full-bleed (no shrunk floating cards) with clearing scrim.
        assertEquals(1f, fullDragLeft.background.scale, 0.0001f)
        assertEquals(1f, fullDragLeft.background.alpha, 0.0001f)
        assertEquals(0f, fullDragLeft.background.translationX, 0.0001f)
        assertEquals(0f, fullDragLeft.background.cornerRadiusPx, 0.0001f)
        assertTrue(fullDragLeft.background.scrimAlpha < startDrag.background.scrimAlpha)

        // Commit glides further and dissolves cleanly while background scrim reaches 0.
        val committed = calculateClaudePredictiveBackFrame(
            dragProgress = 1f,
            commitProgress = 1f,
            swipeEdge = NavigationEvent.EDGE_LEFT,
            widthPx = width,
            heightPx = height,
            density = density,
            deltaTouchYPx = 180f,
        )
        assertEquals(0f, committed.foreground.alpha, 0.0001f)
        assertTrue(committed.foreground.scale < fullDragLeft.foreground.scale)
        assertEquals(width * 0.24f, committed.foreground.translationX, 0.01f)
        assertEquals(0f, committed.foreground.translationY, 0.0001f)
        assertEquals(0f, committed.background.scrimAlpha, 0.0001f)
    }

    @Test
    fun navPredictivePhaseResolutionIsContinuousAtReleaseAndProtectedFromPopClobber() {
        val releaseRaw = 0.45f
        val (dragAtRelease, commitBeforeRelease) = resolveNavPredictivePhases(
            rawFraction = releaseRaw,
            isCommitted = false,
            commitStartRawFraction = 0f,
        )
        val (dragRightAfterRelease, commitRightAfterRelease) = resolveNavPredictivePhases(
            rawFraction = releaseRaw,
            isCommitted = true,
            commitStartRawFraction = releaseRaw,
        )
        assertEquals(0f, commitBeforeRelease, 0.0001f)
        assertEquals(0f, commitRightAfterRelease, 0.0001f)
        assertEquals(dragAtRelease, dragRightAfterRelease, 0.0001f)

        val (dragDone, commitDone) = resolveNavPredictivePhases(
            rawFraction = 1f,
            isCommitted = true,
            commitStartRawFraction = releaseRaw,
        )
        assertEquals(1f, dragDone, 0.0001f)
        assertEquals(1f, commitDone, 0.0001f)

        val state = NavTransitionDirectionState()
        state.beginPredictivePop(NavigationEvent.EDGE_LEFT)
        state.recordLivePredictiveRaw(0.4f)
        state.onBackInvoked()
        assertTrue(state.isGestureCommitted)
        assertTrue(state.isPredictiveCommitInFlight)
        assertEquals(0.4f, state.commitStartRawProgress, 0.0001f)

        state.beginPop()
        assertEquals(NavTransitionMode.PredictivePop, state.mode)
        assertTrue(state.isGestureCommitted)

        state.onTransitionSettled()
        assertFalse(state.isGestureCommitted)
        assertFalse(state.isPredictiveCommitInFlight)

        state.beginPop()
        assertEquals(NavTransitionMode.Pop, state.mode)
    }

    @Test
    fun deviceCornerRadiiInterpolatesSmoothlyFromZeroAtRestToPhysicalCorners() {
        val corners = DeviceCornerRadiiPx(
            topStartPx = 96f,
            topEndPx = 96f,
            bottomEndPx = 48f,
            bottomStartPx = 48f,
            topStartFixed = true,
            topEndFixed = true,
            bottomEndFixed = false,
            bottomStartFixed = false,
        )
        assertEquals(0f, corners.maxRadiusAt(0f, fallbackCornerPx = 48f), 0.01f)
        assertEquals(48f, corners.maxRadiusAt(0.5f, fallbackCornerPx = 48f), 0.01f)
        assertEquals(96f, corners.maxRadiusAt(1.0f, fallbackCornerPx = 48f), 0.01f)
    }

    @Test
    fun smoothLargeTopAppBarMorphClearsBackButtonWithoutEarlyLurch() {
        val density = 3f
        val expandedX = 20f * density
        val collapsedX = 68f * density
        val expandedY = 88.6f * density
        val collapsedY = 32f * density

        val start = calculateLargeTitleMorphMetrics(0f, expandedX, collapsedX, expandedY, collapsedY, density)
        assertEquals(1f, start.scale, 0.0001f)
        assertEquals(expandedX, start.startXPx, 0.01f)
        assertEquals(expandedY, start.centerYPx, 0.01f)
        assertEquals(1f, start.subtitleAlpha, 0.0001f)

        val mid = calculateLargeTitleMorphMetrics(0.5f, expandedX, collapsedX, expandedY, collapsedY, density)
        val linearMidX = (expandedX + collapsedX) / 2f
        assertTrue("Horizontal glide should arc gently ahead of linear midpoint", mid.startXPx > linearMidX + 5f * density)
        assertTrue("Horizontal glide should not lurch excessively early", mid.startXPx < linearMidX + 12f * density)
        assertEquals((expandedY + collapsedY) / 2f, mid.centerYPx, 0.01f)
        assertEquals(0f, mid.subtitleAlpha, 0.0001f)

        val end = calculateLargeTitleMorphMetrics(1f, expandedX, collapsedX, expandedY, collapsedY, density)
        assertEquals(LARGE_TITLE_COLLAPSED_SCALE, end.scale, 0.0001f)
        assertEquals(collapsedX, end.startXPx, 0.01f)
        assertEquals(collapsedY, end.centerYPx, 0.01f)
        assertEquals(0f, end.subtitleAlpha, 0.0001f)

        assertEquals(0f, calculateTopBarDividerAlpha(0f, 0f, density), 0.0001f)
        assertEquals(1f, calculateTopBarDividerAlpha(-120f, 1f, density), 0.0001f)
    }
}
