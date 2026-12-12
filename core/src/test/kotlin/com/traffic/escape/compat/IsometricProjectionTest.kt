package com.traffic.escape.compat

import com.badlogic.gdx.math.Vector3
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.CityDecorationLayout
import com.traffic.escape.compat.ui.DecorationBounds
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.IsometricPoint
import com.traffic.escape.compat.ui.IsometricProjection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IsometricProjectionTest {
    @Test
    fun `world and screen transforms round trip and agree with the render matrix`() {
        val projection = IsometricProjection.fit(
            DecorationBounds(12f, 18f, 390f, 760f),
            IsometricProjection.safeViewport(400f, 800f)
        )
        val points = listOf(12f to 18f, 200f to 390f, 390f to 760f, 87.5f to 612.25f)

        points.forEach { (worldX, worldY) ->
            val screen = projection.project(worldX, worldY)
            val world = projection.unproject(screen.x, screen.y)
            assertEquals(worldX, world.x, 0.001f)
            assertEquals(worldY, world.y, 0.001f)

            val matrixPoint = Vector3(worldX, worldY, 0f).mul(projection.matrix())
            assertEquals(screen.x, matrixPoint.x, 0.001f)
            assertEquals(screen.y, matrixPoint.y, 0.001f)
        }
    }

    @Test
    fun `projected board cells remain accurately touchable across aspect ratios`() {
        val screenSizes = listOf(
            320f to 720f,
            400f to 800f,
            720f to 1600f,
            800f to 400f,
            1280f to 720f
        )
        val board = BoardSize(8, 12)
        val level = level(board)

        screenSizes.forEach { (width, height) ->
            val layout = GameLayout.create(width, height, board)
            val decorations = CityDecorationLayout.create(level, layout)
            val scene = IsometricProjection.sceneBounds(layout, decorations)
            val safeViewport = IsometricProjection.safeViewport(width, height)
            val projection = IsometricProjection.fit(scene, safeViewport)

            val projectedScene = projection.project(scene)
            assertTrue(projectedScene.left >= safeViewport.left - 0.01f)
            assertTrue(projectedScene.bottom >= safeViewport.bottom - 0.01f)
            assertTrue(projectedScene.right <= safeViewport.right + 0.01f)
            assertTrue(projectedScene.top <= safeViewport.top + 0.01f)

            for (row in 0 until board.rows) {
                for (column in 0 until board.columns) {
                    val cell = Position(row, column)
                    val center = layout.cellCenter(cell)
                    val screen = projection.project(center.x, center.y)
                    val logical = projection.unproject(screen.x, screen.y)
                    assertEquals(cell, layout.boardPositionAt(logical.x, logical.y))
                }
            }

            val cellBounds = projection.project(
                DecorationBounds(
                    layout.boardLeft,
                    layout.boardBottom,
                    layout.boardLeft + layout.cellSize,
                    layout.boardBottom + layout.cellSize
                )
            )
            assertTrue(
                cellBounds.height >= minOf(width, height) * MIN_TOUCH_CELL_RATIO,
                "Projected cells are too small at ${width}x$height: $cellBounds"
            )
        }
    }

    @Test
    fun `depth order draws distant world anchors before nearer ones`() {
        val points = listOf(
            IsometricPoint(0f, 0f),
            IsometricPoint(4f, 2f),
            IsometricPoint(1f, 3f),
            IsometricPoint(2f, 1f)
        )

        assertEquals(listOf(1, 2, 3, 0), IsometricProjection.backToFront(points))
    }

    private fun level(board: BoardSize) = LevelDefinition(
        id = "isometric-projection-test",
        title = "Isometric Projection Test",
        board = board,
        exits = emptyList(),
        targetVehicleId = "target",
        vehicles = listOf(
            Vehicle("target", Orientation.HORIZONTAL, 2, board.rows / 2, 1)
        )
    )

    private companion object {
        const val MIN_TOUCH_CELL_RATIO = 0.03f
    }
}
