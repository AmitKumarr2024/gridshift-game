package com.traffic.escape.compat

import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.ui.DecorationBounds
import com.traffic.escape.compat.ui.GameControlsLayout
import com.traffic.escape.compat.ui.GameHudLayout
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import com.traffic.escape.compat.ui.WorldProjection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GameLayoutTest {
    @Test
    fun `default rectangular board fits and stays centered in portrait and landscape`() {
        listOf(400f to 800f, 800f to 400f, 1600f to 720f).forEach { (width, height) ->
            val layout = GameLayout.create(width, height)
            assertEquals(BoardSize(12, 8), layout.board)
            assertEquals(layout.cellSize * 8f, layout.boardWidth)
            assertEquals(layout.cellSize * 12f, layout.boardHeight)
            assertEquals(width / 2f, layout.boardLeft + layout.boardWidth / 2f)
            if (width > height) {
                assertEquals(
                    layout.gameplayBounds.bottom + layout.gameplayBounds.height / 2f,
                    layout.boardBottom + layout.boardHeight / 2f,
                    0.001f
                )
            } else {
                assertEquals(height * 0.49f, layout.boardBottom + layout.boardHeight / 2f)
            }

            val center = layout.cellCenter(Position(5, 3))
            assertEquals(Position(5, 3), layout.boardPositionAt(center.x, center.y))
        }
    }

    @Test
    fun `parking board clears the HUD and bottom touch controls across aspect ratios`() {
        listOf(
            320f to 720f,
            411f to 914f,
            800f to 400f,
            914f to 411f,
            1600f to 720f,
            1280f to 720f
        ).forEach { (width, height) ->
            val layout = GameLayout.create(width, height)
            val controls = GameControlsLayout.create(width, height)
            val hud = GameHudLayout.create(layout, controls)
            val board = DecorationBounds(
                layout.boardLeft,
                layout.boardBottom,
                layout.boardRight,
                layout.boardTop
            )
            val projection = WorldProjection.fit(
                WorldProjection.sceneBounds(layout),
                WorldProjection.safeViewport(width, height)
            )
            val projectedBoard = projection.project(board)
            val hudBounds = hud.reservedBounds

            assertTrue(layout.boardLeft >= 0f && layout.boardRight <= width)
            assertTrue(layout.boardBottom >= controls.undo.top)
            if (width > height) {
                assertTrue(layout.gameplayBounds.bottom > controls.undo.top)
                assertTrue(layout.gameplayBounds.top < hud.pauseButton.bottom)
                assertTrue(layout.gameplayBounds.left < layout.gameplayBounds.right)
                assertTrue(layout.gameplayBounds.bottom < layout.gameplayBounds.top)
                assertEquals(
                    layout.gameplayBounds.bottom + layout.gameplayBounds.height / 2f,
                    layout.boardBottom + layout.boardHeight / 2f,
                    0.001f
                )
            }
            hudBounds.forEach { bounds ->
                assertTrue(
                    board.right <= bounds.left || board.left >= bounds.right ||
                        board.top <= bounds.bottom || board.bottom >= bounds.top,
                    "The parking board must not overlap HUD bounds at ${width}x$height."
                )
                assertTrue(
                    !projectedBoard.intersects(
                        DecorationBounds(bounds.left, bounds.bottom, bounds.right, bounds.top)
                    ),
                    "The rendered parking board must not overlap HUD bounds at ${width}x$height."
                )
            }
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
        listOf(400f to 800f, 800f to 400f, 1600f to 720f).forEach { (width, height) ->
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

    @Test
    fun `portrait device composition gives the parking board a prominent viewport share`() {
        val width = 720f / 1.75f
        val height = 1600f / 1.75f
        val layout = GameLayout.create(width, height, BoardSize(rows = 12, columns = 8))
        val projection = WorldProjection.fit(
            WorldProjection.sceneBounds(layout),
            WorldProjection.safeViewport(width, height)
        )
        val projectedBoard = projection.project(
            DecorationBounds(layout.boardLeft, layout.boardBottom, layout.boardRight, layout.boardTop)
        )

        assertTrue(
            projectedBoard.width >= width * 0.58f,
            "The projected board should use at least 58% of the portrait viewport width; " +
                "got ${projectedBoard.width} of $width."
        )
        assertTrue(
            RoadEnvironmentLayout.cityBounds(layout).sidewalk.left >= 0f &&
                RoadEnvironmentLayout.cityBounds(layout).sidewalk.right <= width
        )
    }
}
