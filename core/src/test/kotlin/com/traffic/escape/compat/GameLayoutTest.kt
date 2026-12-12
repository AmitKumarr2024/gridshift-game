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
    fun `default rectangular board fits and stays centered in portrait and landscape`() {
        listOf(400f to 800f, 800f to 400f).forEach { (width, height) ->
            val layout = GameLayout.create(width, height)
            assertEquals(BoardSize(12, 8), layout.board)
            assertEquals(layout.cellSize * 8f, layout.boardWidth)
            assertEquals(layout.cellSize * 12f, layout.boardHeight)
            assertEquals(width / 2f, layout.boardLeft + layout.boardWidth / 2f)
            assertEquals(height * 0.49f, layout.boardBottom + layout.boardHeight / 2f)

            val center = layout.cellCenter(Position(5, 3))
            assertEquals(Position(5, 3), layout.boardPositionAt(center.x, center.y))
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
    fun `configured rectangular boards retain square cells in portrait and landscape`() {
        listOf(400f to 800f, 800f to 400f).forEach { (width, height) ->
            listOf(BoardSize(6, 6), BoardSize(8, 8), BoardSize(12, 12), BoardSize(12, 8)).forEach { board ->
                val layout = GameLayout.create(width, height, board)
                assertTrue(kotlin.math.abs(layout.boardWidth - layout.cellSize * board.columns) < 0.001f)
                assertTrue(kotlin.math.abs(layout.boardHeight - layout.cellSize * board.rows) < 0.001f)
                assertEquals(Position(0, 0), layout.boardPositionAt(layout.boardLeft, layout.boardTop - 0.01f))
                assertEquals(
                    Position(board.rows - 1, board.columns - 1),
                    layout.boardPositionAt(
                        layout.boardRight - 0.01f,
                        layout.boardBottom + 0.01f
                    )
                )
            }
        }

        @Test
        fun `every logical cell center remains touch-mapped on the 8 by 12 board`() {
            val board = BoardSize(rows = 12, columns = 8)
            val layout = GameLayout.create(400f, 800f, board)

            for (row in 0 until board.rows) {
                for (column in 0 until board.columns) {
                    val position = Position(row, column)
                    val center = layout.cellCenter(position)
                    assertEquals(position, layout.boardPositionAt(center.x, center.y))
                }
            }
        }
    }
}
