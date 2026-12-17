package com.traffic.escape.compat

import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.screens.VehicleTouchGeometry
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.VehicleSpriteLayout
import com.traffic.escape.compat.ui.WorldProjection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VehicleTouchGeometryTest {
    @Test
    fun `hit testing selects the visible horizontal or vertical vehicle sprite`() {
        val engine = PuzzleEngine(level())
        val layout = GameLayout.create(720f, 1600f, engine.level.board)
        val horizontal = engine.vehicles.single { it.id == "horizontal" }
        val vertical = engine.vehicles.single { it.id == "vertical" }
        val horizontalCenter = layout.boardLeft + (horizontal.column + horizontal.length / 2f) * layout.cellSize to
            layout.boardTop - (horizontal.row + 0.5f) * layout.cellSize
        val verticalCenter = layout.boardLeft + (vertical.column + 0.5f) * layout.cellSize to
            layout.boardTop - (vertical.row + vertical.length / 2f) * layout.cellSize

        assertEquals(
            "horizontal",
            VehicleTouchGeometry.hitTest(
                engine,
                engine.initialState,
                layout,
                horizontalCenter.first,
                horizontalCenter.second
            )
        )
        assertEquals(
            "vertical",
            VehicleTouchGeometry.hitTest(
                engine,
                engine.initialState,
                layout,
                verticalCenter.first,
                verticalCenter.second
            )
        )
    }

    @Test
    fun `hit testing rejects empty space and transparent sprite margins`() {
        val engine = PuzzleEngine(level())
        val layout = GameLayout.create(720f, 1600f, engine.level.board)
        val horizontal = engine.vehicles.single { it.id == "horizontal" }
        val centerX = layout.boardLeft + (horizontal.column + horizontal.length / 2f) * layout.cellSize
        val centerY = layout.boardTop - (horizontal.row + 0.5f) * layout.cellSize
        val fit = VehicleSpriteLayout.fitForVehicle(
            horizontal,
            engine.level.targetVehicleId,
            layout.cellSize
        )
        val outsideVisibleSpriteY = centerY + (fit.width + layout.cellSize) / 4f
        val emptyCell = layout.cellCenter(com.traffic.escape.compat.model.Position(0, 0))

        assertNull(
            VehicleTouchGeometry.hitTest(
                engine,
                engine.initialState,
                layout,
                centerX,
                outsideVisibleSpriteY
            )
        )
        assertNull(
            VehicleTouchGeometry.hitTest(
                engine,
                engine.initialState,
                layout,
                emptyCell.x,
                emptyCell.y
            )
        )
    }

    @Test
    fun `axis coordinate uses horizontal x and vertical y displacement only`() {
        val engine = PuzzleEngine(level())
        val layout = GameLayout.create(720f, 1600f, engine.level.board)
        val horizontal = engine.vehicles.single { it.id == "horizontal" }
        val vertical = engine.vehicles.single { it.id == "vertical" }
        val dx = 0.4f * layout.cellSize
        val dy = 0.3f * layout.cellSize
        val horizontalStart = layout.boardLeft to layout.boardTop
        val verticalStart = layout.boardLeft to layout.boardTop

        assertEquals(
            0.4f,
            VehicleTouchGeometry.axisCoordinate(
                horizontal,
                layout,
                horizontalStart.first + dx,
                horizontalStart.second + dy
            ) - VehicleTouchGeometry.axisCoordinate(
                horizontal,
                layout,
                horizontalStart.first,
                horizontalStart.second
            ),
            0.001f
        )
        assertEquals(
            -0.3f,
            VehicleTouchGeometry.axisCoordinate(
                vertical,
                layout,
                verticalStart.first + dx,
                verticalStart.second + dy
            ) - VehicleTouchGeometry.axisCoordinate(
                vertical,
                layout,
                verticalStart.first,
                verticalStart.second
            ),
            0.001f
        )
    }

    @Test
    fun `projection round trip preserves a touch on a rendered vehicle`() {
        val engine = PuzzleEngine(level())
        val layout = GameLayout.create(720f, 1600f, engine.level.board)
        val projection = WorldProjection.fit(
            WorldProjection.sceneBounds(layout),
            WorldProjection.safeViewport(layout),
            alignToBoard = true
        )
        val vehicle = engine.vehicles.single { it.id == "horizontal" }
        val x = layout.boardLeft + (vehicle.column + vehicle.length / 2f) * layout.cellSize
        val y = layout.boardTop - (vehicle.row + 0.5f) * layout.cellSize
        val screen = projection.project(x, y)
        val logical = projection.unproject(screen.x, screen.y)

        assertEquals(
            "horizontal",
            VehicleTouchGeometry.hitTest(engine, engine.initialState, layout, logical.x, logical.y)
        )
    }

    private fun level() = LevelDefinition(
        id = "vehicle-touch-test",
        title = "Vehicle Touch Test",
        board = BoardSize(6, 6),
        exits = listOf(Exit(ExitSide.LEFT, 1), Exit(ExitSide.TOP, 4)),
        targetVehicleId = "horizontal",
        vehicles = listOf(
            Vehicle("horizontal", Orientation.HORIZONTAL, 2, 1, 1, frontSide = ExitSide.LEFT),
            Vehicle("vertical", Orientation.VERTICAL, 2, 3, 4, frontSide = ExitSide.TOP)
        ),
        schemaVersion = 3,
        optimalMoveCount = 1
    )
}
