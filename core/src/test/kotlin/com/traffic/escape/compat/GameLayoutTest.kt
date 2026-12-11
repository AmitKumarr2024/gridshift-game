package com.traffic.escape.compat

import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.ui.GameLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class GameLayoutTest {
    @Test
    fun `board stays square and centered in portrait and landscape`() {
        listOf(400f to 800f, 800f to 400f).forEach { (width, height) ->
            val layout = GameLayout.create(width, height)
            assertEquals(minOf(width * 0.84f, height * 0.54f), layout.boardSize)
            assertEquals(width / 2f, layout.boardLeft + layout.boardSize / 2f)
            assertEquals(height / 2f, layout.boardBottom + layout.boardSize / 2f)

            val center = layout.cellCenter(Position(2, 3))
            assertEquals(Position(2, 3), layout.boardPositionAt(center.x, center.y))
        }
    }

    @Test
    fun `restart button bounds are usable in both orientations`() {
        listOf(400f to 800f, 800f to 400f).forEach { (width, height) ->
            val layout = GameLayout.create(width, height)
            assertNotNull(layout.takeIf {
                it.containsRestart(
                    it.restartLeft + it.restartWidth / 2f,
                    it.restartBottom + it.restartHeight / 2f
                )
            })
        }
    }
}
