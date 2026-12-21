package me.rerere.rikkahub.ui.components.nav

import androidx.navigationevent.NavigationEvent
import me.rerere.rikkahub.ui.theme.AmoledNeutralSurfaceTokens
import me.rerere.rikkahub.ui.theme.DarkNeutralSurfaceTokens
import me.rerere.rikkahub.ui.theme.LightNeutralSurfaceTokens
import org.junit.Assert.assertEquals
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
        assertTrue(left.targetScale in 0.80f..0.90f)
        assertTrue(right.targetScale in 0.80f..0.90f)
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
