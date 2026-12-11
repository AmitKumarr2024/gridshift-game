package com.traffic.escape.compat

import com.traffic.escape.compat.ui.GameFont
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GameFontTest {
    @Test
    fun `high resolution font preserves existing logical sizing across device densities`() {
        assertTrue(GameFont.GENERATED_SIZE >= GameFont.BASE_LOGICAL_SIZE * 4f)
        listOf(1f, 2f, 2.8f, 3f).forEach { density ->
            val renderedPixels = GameFont.GENERATED_SIZE * GameFont.atlasScale(0.92f) * density
            assertEquals(GameFont.BASE_LOGICAL_SIZE * 0.92f * density, renderedPixels, 0.001f)
        }
    }

    @Test
    fun `text positions snap to physical pixels`() {
        val unitsPerPixel = 1f / 2.8f
        val snapped = GameFont.snapToPixel(123.456f, unitsPerPixel)
        assertEquals(0f, snapped / unitsPerPixel - kotlin.math.round(snapped / unitsPerPixel), 0.0001f)
    }
}
