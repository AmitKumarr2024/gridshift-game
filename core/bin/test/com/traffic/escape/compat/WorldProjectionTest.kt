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
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import com.traffic.escape.compat.ui.WorldPoint
import com.traffic.escape.compat.ui.WorldProjection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.math.atan2

class WorldProjectionTest {
    @Test
    fun `world axes match the balanced reference tilt and remain reversible`() {
        val projection = WorldProjection.fit(
            DecorationBounds(0f, 0f, 500f, 800f),
            WorldProjection.safeViewport(720f, 1600f)
        )
        val xAxis = projection.projectDirection(1f, 0f)
        val yAxis = projection.projectDirection(0f, 1f)

        assertTrue(xAxis.x > 0f && xAxis.y < 0f)
        assertTrue(yAxis.x > 0f && yAxis.y > 0f)
        assertTrue(xAxis.x * yAxis.x + xAxis.y * yAxis.y > 0f)
        assertEquals(-2f, Math.toDegrees(atan2(xAxis.y, xAxis.x).toDouble()).toFloat(), 0.01f)
        assertEquals(85f, Math.toDegrees(atan2(yAxis.y, yAxis.x).toDouble()).toFloat(), 0.01f)

        val source = WorldPoint(237.5f, 481.25f)
        val projected = projection.project(source.x, source.y)
        val restored = projection.unproject(projected.x, projected.y)
        assertEquals(source.x, restored.x, 0.001f)
        assertEquals(source.y, restored.y, 0.001f)
    }

    @Test
    fun `world and screen transforms round trip and agree with the render matrix`() {
        val projection = WorldProjection.fit(
            DecorationBounds(12f, 18f, 390f, 760f),
            WorldProjection.safeViewport(400f, 800f)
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
            1280f to 720f,
            1600f to 720f
        )
        val board = BoardSize(rows = 12, columns = 8)
        val level = level(board)

        screenSizes.forEach { (width, height) ->
            val layout = GameLayout.create(width, height, board)
            val decorations = CityDecorationLayout.create(level, layout)
            val scene = WorldProjection.sceneBounds(layout)
            val safeViewport = WorldProjection.safeViewport(layout)
            val projection = WorldProjection.fit(scene, safeViewport)

            val projectedScene = projection.project(scene)
            assertTrue(projectedScene.left >= safeViewport.left - 0.01f)
            assertTrue(projectedScene.bottom >= safeViewport.bottom - 0.01f)
            assertTrue(projectedScene.right <= safeViewport.right + 0.01f)
            assertTrue(projectedScene.top <= safeViewport.top + 0.01f)

            val boardBounds = projection.project(
                DecorationBounds(
                    layout.boardLeft,
                    layout.boardBottom,
                    layout.boardRight,
                    layout.boardTop
                )
            )
            if (width == DEVICE_WIDTH && height == DEVICE_HEIGHT) {
                assertTrue(
                    boardBounds.width >= width * MIN_DEVICE_BOARD_WIDTH_RATIO,
                    "Projected board width ${boardBounds.width} is too small for 720x1600."
                )
                assertTrue(
                    boardBounds.height >= height * MIN_DEVICE_BOARD_HEIGHT_RATIO,
                    "Projected board height ${boardBounds.height} is too small for 720x1600."
                )
            }

            for (row in 0 until board.rows) {
                for (column in 0 until board.columns) {
                    val cell = Position(row, column)
                    val center = layout.cellCenter(cell)
                    val screen = projection.project(center.x, center.y)
                    val logical = projection.unproject(screen.x, screen.y)
                    assertEquals(cell, layout.boardPositionAt(logical.x, logical.y))
                }
            }

            @Test
            fun `landscape environment including the sidewalk remains inside the gameplay viewport`() {
                val layout = GameLayout.create(1600f, 720f, BoardSize(rows = 12, columns = 8))
                val viewport = WorldProjection.safeViewport(layout)
                val projection = WorldProjection.fit(WorldProjection.sceneBounds(layout), viewport)
                val sidewalk = projection.project(RoadEnvironmentLayout.cityBounds(layout).sidewalk)
                val board = projection.project(
                    DecorationBounds(layout.boardLeft, layout.boardBottom, layout.boardRight, layout.boardTop)
                )

                assertTrue(sidewalk.left >= viewport.left - 0.01f)
                assertTrue(sidewalk.bottom >= viewport.bottom - 0.01f)
                assertTrue(sidewalk.right <= viewport.right + 0.01f)
                assertTrue(sidewalk.top <= viewport.top + 0.01f)
                assertTrue(board.left > viewport.left)
                assertTrue(board.bottom > viewport.bottom)
                assertTrue(board.right < viewport.right)
                assertTrue(board.top < viewport.top)
                assertEquals(
                    (viewport.left + viewport.right) / 2f,
                    (projection.project(WorldProjection.sceneBounds(layout)).left +
                        projection.project(WorldProjection.sceneBounds(layout)).right) / 2f,
                    0.01f
                )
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
            WorldPoint(0f, 0f),
            WorldPoint(4f, 2f),
            WorldPoint(1f, 3f),
            WorldPoint(2f, 1f)
        )

        assertEquals(listOf(2, 1, 3, 0), WorldProjection.backToFront(points))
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
        const val MIN_DEVICE_BOARD_WIDTH_RATIO = 0.58f
        const val MIN_DEVICE_BOARD_HEIGHT_RATIO = 0.35f
        const val DEVICE_WIDTH = 720f
        const val DEVICE_HEIGHT = 1600f
    }
}
