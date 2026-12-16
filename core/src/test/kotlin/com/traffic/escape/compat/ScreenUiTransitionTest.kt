package com.traffic.escape.compat

import com.traffic.escape.compat.ui.SCREEN_FADE_DURATION_SECONDS
import com.traffic.escape.compat.ui.coverImageBounds
import com.traffic.escape.compat.ui.screenFadeOverlayAlpha
import com.traffic.escape.compat.screens.splashShouldTransition
import com.traffic.escape.compat.screens.levelLoadingPercentage
import com.traffic.escape.compat.screens.levelLoadingShouldComplete
import com.traffic.escape.compat.screens.MINIMUM_LEVEL_LOADING_SECONDS
import com.traffic.escape.compat.screens.smoothLevelLoadingProgress
import com.traffic.escape.compat.screens.startupLoadingShouldComplete
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScreenUiTransitionTest {
    @Test
    fun `screen fade completes over a short bounded interval`() {
        assertEquals(1f, screenFadeOverlayAlpha(0f))
        assertEquals(0.5f, screenFadeOverlayAlpha(SCREEN_FADE_DURATION_SECONDS / 2f))
        assertEquals(0f, screenFadeOverlayAlpha(SCREEN_FADE_DURATION_SECONDS))
        assertEquals(0f, screenFadeOverlayAlpha(SCREEN_FADE_DURATION_SECONDS * 2f))
        assertEquals(1f, screenFadeOverlayAlpha(-1f))
    }

    @Test
    fun `splash stays visible until artwork is ready and two seconds have elapsed`() {
        assertFalse(splashShouldTransition(1.99f))
        assertFalse(splashShouldTransition(3f, splashArtworkReady = false))
        assertTrue(splashShouldTransition(2f))
    }

    @Test
    fun `splash cover bounds preserve artwork aspect ratio and fill viewport`() {
        val bounds = coverImageBounds(390f, 844f, 1024f, 1536f)
        assertEquals(1024f / 1536f, bounds.width / bounds.height, 0.0001f)
        assertTrue(bounds.left <= 0f)
        assertTrue(bounds.right >= 390f)
        assertEquals(0f, bounds.bottom, 0.0001f)
        assertEquals(844f, bounds.top, 0.0001f)
    }

    @Test
    fun `loading screen cannot complete until assets and minimum display time are ready`() {
        assertFalse(startupLoadingShouldComplete(1f, assetsReady = false))
        assertFalse(startupLoadingShouldComplete(0.64f, assetsReady = true))
        assertTrue(startupLoadingShouldComplete(0.65f, assetsReady = true))
    }

    @Test
    fun `level loading percentage follows bounded monotonic preparation progress`() {
        assertEquals(0.4f, smoothLevelLoadingProgress(0f, 1f, 0.1f), 0.0001f)
        assertEquals(0.4f, smoothLevelLoadingProgress(0.4f, 0.2f, 0.1f), 0.0001f)
        assertEquals(1f, smoothLevelLoadingProgress(0.4f, 1f, 1f))
        assertEquals(0, levelLoadingPercentage(-0.1f))
        assertEquals(57, levelLoadingPercentage(0.565f))
        assertEquals(100, levelLoadingPercentage(1.1f))
    }

    @Test
    fun `level loading waits for preparation and a short visible progress interval`() {
        assertFalse(levelLoadingShouldComplete(MINIMUM_LEVEL_LOADING_SECONDS, prepared = false))
        assertFalse(levelLoadingShouldComplete(MINIMUM_LEVEL_LOADING_SECONDS - 0.01f, prepared = true))
        assertTrue(levelLoadingShouldComplete(MINIMUM_LEVEL_LOADING_SECONDS, prepared = true))
    }
}
