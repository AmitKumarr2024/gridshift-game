package com.traffic.escape.compat.screens

import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.VehicleSpriteLayout

internal object VehicleTouchGeometry {
    fun hitTest(
        engine: PuzzleEngine,
        state: com.traffic.escape.compat.model.BoardState,
        layout: GameLayout,
        logicalX: Float,
        logicalY: Float
    ): String? {
        if (!logicalX.isFinite() || !logicalY.isFinite()) return null

        for (index in engine.vehicles.indices) {
            val vehicle = engine.vehicles[index]
            if (engine.isVehicleCleared(state, vehicle.id) || vehicle.id in state.departingVehicleIds) {
                continue
            }

            val position = state.positions[index]
            val horizontal = vehicle.orientation == Orientation.HORIZONTAL
            val footprintWidth = if (horizontal) vehicle.length * layout.cellSize else layout.cellSize
            val footprintHeight = if (horizontal) layout.cellSize else vehicle.length * layout.cellSize
            val centerX = layout.boardLeft + position.column * layout.cellSize + footprintWidth / 2f
            val centerY = layout.boardTop - position.row * layout.cellSize - footprintHeight / 2f
            val fit = VehicleSpriteLayout.fitForVehicle(
                vehicle,
                engine.level.targetVehicleId,
                layout.cellSize
            )
            val renderedWidth = if (horizontal) fit.height else fit.width
            val renderedHeight = if (horizontal) fit.width else fit.height
            if (logicalX >= centerX - renderedWidth / 2f &&
                logicalX <= centerX + renderedWidth / 2f &&
                logicalY >= centerY - renderedHeight / 2f &&
                logicalY <= centerY + renderedHeight / 2f
            ) {
                return vehicle.id
            }
        }
        return null
    }

    fun axisCoordinate(
        vehicle: Vehicle,
        layout: GameLayout,
        logicalX: Float,
        logicalY: Float
    ): Float =
        when (vehicle.orientation) {
            Orientation.HORIZONTAL -> (logicalX - layout.boardLeft) / layout.cellSize
            Orientation.VERTICAL -> (layout.boardTop - logicalY) / layout.cellSize
        }
}
