package me.rerere.rikkahub.ui.components.nav

import androidx.navigationevent.NavigationEvent
import me.rerere.rikkahub.ui.theme.AmoledNeutralSurfaceTokens
import me.rerere.rikkahub.ui.theme.DarkNeutralSurfaceTokens
import me.rerere.rikkahub.ui.theme.LightNeutralSurfaceTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun predictiveBackEdgeTransformDiffersBySwipeEdgeAndStaysInRange() {
        val left = predictiveEdgeTransform(NavigationEvent.EDGE_LEFT)
        val right = predictiveEdgeTransform(NavigationEvent.EDGE_RIGHT)
        val none = predictiveEdgeTransform(NavigationEvent.EDGE_NONE)

        assertTrue("Left-edge swipe should pivot toward right", left.pivotX > 0.65f)
        assertTrue("Right-edge swipe should pivot toward left", right.pivotX < 0.45f)
        assertEquals(0.5f, none.pivotX, 0.001f)
        assertTrue(left.targetScale in 0.85f..0.92f)
        assertTrue(right.targetScale in 0.85f..0.92f)
    }

    @Test
    fun claudePredictiveBackFrameIsAsymmetricByEdgeAndOpaqueDuringDrag() {
        val width = 1200f
        val height = 2600f
        val density = 3f

        val leftDrag = calculateClaudePredictiveBackFrame(
            dragProgress = 1f,
            commitProgress = 0f,
            swipeEdge = NavigationEvent.EDGE_LEFT,
            widthPx = width,
            heightPx = height,
            density = density,
            deltaTouchYPx = 180f,
        )
        val rightDrag = calculateClaudePredictiveBackFrame(
            dragProgress = 1f,
            commitProgress = 0f,
            swipeEdge = NavigationEvent.EDGE_RIGHT,
            widthPx = width,
            heightPx = height,
            density = density,
            deltaTouchYPx = 180f,
        )

        // Foreground stays 100% opaque during drag and scales to 0.90.
        assertEquals(1f, leftDrag.foreground.alpha, 0.0001f)
        assertEquals(1f, rightDrag.foreground.alpha, 0.0001f)
        assertEquals(0.90f, leftDrag.foreground.scale, 0.0001f)
        assertEquals(0.90f, rightDrag.foreground.scale, 0.0001f)

        // Asymmetric Claude geometry: LEFT swipe hugs the right edge (positive shift),
        // RIGHT swipe stays horizontally centered (0 shift), while BOTH reveal background on left.
        assertEquals((width * 0.05f) - (8f * density), leftDrag.foreground.translationX, 0.01f)
        assertEquals(0f, rightDrag.foreground.translationX, 0.0001f)
        assertTrue(leftDrag.background.translationX < 0f)
        assertTrue(rightDrag.background.translationX < 0f)
        assertTrue(leftDrag.foreground.translationY > 0f)
        assertTrue(leftDrag.background.scrimAlpha > 0.20f)
        assertEquals(PREDICTIVE_BACK_CORNER_RADIUS_DP * density, leftDrag.foreground.cornerRadiusPx, 0.01f)

        // Commit phase glides foreground right + dissolves to 0, settles background cleanly to identity.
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
        assertEquals(width * 0.22f, committed.foreground.translationX, 0.01f)
        assertEquals(0f, committed.foreground.translationY, 0.0001f)
        assertEquals(1f, committed.background.scale, 0.0001f)
        assertEquals(0f, committed.background.translationX, 0.0001f)
        assertEquals(0f, committed.background.translationY, 0.0001f)
        assertEquals(0f, committed.background.scrimAlpha, 0.0001f)
    }

    @Test
    fun claudePredictiveBackFrameMirrorsInRtl() {
        val rtlRight = calculateClaudePredictiveBackFrame(
            dragProgress = 1f,
            commitProgress = 0f,
            swipeEdge = NavigationEvent.EDGE_RIGHT,
            widthPx = 1000f,
            heightPx = 2000f,
            density = 2f,
            isRtl = true,
        )
        assertTrue("RTL start edge (RIGHT) should shift left", rtlRight.foreground.translationX < 0f)
        assertTrue("RTL background should peek from the right", rtlRight.background.translationX > 0f)
    }

    @Test
    fun navPredictivePhaseResolutionIsContinuousAtReleaseAndResetsOnNewGesture() {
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
        assertEquals(0.4f, state.commitStartRawProgress, 0.0001f)

        // Starting a fresh predictive gesture must clear prior committed flag.
        state.beginPredictivePop(NavigationEvent.EDGE_RIGHT)
        assertFalse(state.isGestureCommitted)
        assertEquals(NavigationEvent.EDGE_RIGHT, state.gestureSwipeEdge)
        assertEquals(0f, state.commitStartRawProgress, 0.0001f)
    }

    @Test
    fun smoothLargeTopAppBarMorphClearsBackButtonMidArcAndReachesExactTargets() {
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
        assertTrue("Horizontal glide should arc ahead of linear midpoint to clear back button", mid.startXPx > linearMidX + 10f * density)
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

    @Test
    fun predictiveBackEasingsKeepCardOpaqueDuringDragAndRoundCornersEarly() {
        assertEquals(0f, PredictiveBackLateFadeEasing.transform(0f), 0.0001f)
        assertEquals(0f, PredictiveBackLateFadeEasing.transform(0.5f), 0.0001f)
        assertEquals(0f, PredictiveBackLateFadeEasing.transform(0.72f), 0.0001f)
        assertTrue(PredictiveBackLateFadeEasing.transform(0.86f) in 0.45f..0.55f)
        assertEquals(1f, PredictiveBackLateFadeEasing.transform(1f), 0.0001f)

        assertEquals(0f, PredictiveBackEarlyCornerEasing.transform(0f), 0.0001f)
        assertTrue(PredictiveBackEarlyCornerEasing.transform(0.175f) in 0.45f..0.55f)
        assertEquals(1f, PredictiveBackEarlyCornerEasing.transform(0.35f), 0.0001f)
        assertEquals(1f, PredictiveBackEarlyCornerEasing.transform(1f), 0.0001f)
    }
}
