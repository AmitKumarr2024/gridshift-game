package com.traffic.escape.compat

import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.ui.GameLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GameLayoutTest {
    @Test
    fun `board stays square and centered in portrait and landscape`() {
        listOf(400f to 800f, 800f to 400f).forEach { (width, height) ->
            val layout = GameLayout.create(width, height)
            assertEquals(minOf(width * 0.72f, height * 0.44f), layout.boardSize)
            assertEquals(width / 2f, layout.boardLeft + layout.boardSize / 2f)
            assertEquals(height * 0.47f, layout.boardBottom + layout.boardSize / 2f)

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

    @Test
    fun `configured board sizes retain square cells in portrait and landscape`() {
        listOf(400f to 800f, 800f to 400f).forEach { (width, height) ->
            listOf(6, 8, 10, 12).forEach { size ->
                val layout = GameLayout.create(width, height, BoardSize(size, size))
                assertTrue(kotlin.math.abs(layout.boardSize - layout.cellSize * size) < 0.001f)
                assertEquals(Position(0, 0), layout.boardPositionAt(layout.boardLeft, layout.boardTop - 0.01f))
                assertEquals(
                    Position(size - 1, size - 1),
                    layout.boardPositionAt(
                        layout.boardLeft + layout.boardSize - 0.01f,
                        layout.boardBottom + 0.01f
                    )
                )
            }
        }
    }
}
