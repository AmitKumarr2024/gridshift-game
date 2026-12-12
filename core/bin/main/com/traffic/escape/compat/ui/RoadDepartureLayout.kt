package com.traffic.escape.compat.ui

import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle

data class RoadDepartureRoute(
    val exit: Exit,
    val vehicleLength: Int,
    val centerline: List<RoadCenterlinePoint>,
    val parkingAccessPoint: Pair<Float, Float>,
    val gatePoint: Pair<Float, Float>,
    val destination: Pair<Float, Float>,
    val departureDirection: Pair<Float, Float>,
    val roadWidth: Float
)

data class SharedExitGateGeometry(
    val topRoadY: Float,
    val queuePoint: Pair<Float, Float>,
    val gatePoint: Pair<Float, Float>,
    val turnPoint: Pair<Float, Float>
)

object SharedExitGateLayout {
    fun create(level: LevelDefinition, layout: GameLayout): SharedExitGateGeometry {
        val centerX = layout.boardLeft + level.sharedExitGate.centerColumn * layout.cellSize
        val topRoadY = layout.boardTop + RoadEnvironmentLayout.roadCenterlineOffset(layout)
        val gatePoint = centerX to (topRoadY + layout.cellSize * GATE_OFFSET_CELL_RATIO)
        return SharedExitGateGeometry(
            topRoadY = topRoadY,
            queuePoint = centerX to topRoadY,
            gatePoint = gatePoint,
            turnPoint = centerX to (gatePoint.second + layout.cellSize * TURN_OFFSET_CELL_RATIO)
        )
    }

    private const val GATE_OFFSET_CELL_RATIO = 0.35f
    private const val TURN_OFFSET_CELL_RATIO = 0.45f
}

object RoadDepartureLayout {
    fun create(
        level: LevelDefinition,
        layout: GameLayout,
        projection: WorldProjection? = null
    ): List<RoadDepartureRoute> {
        val roadWidth = RoadEnvironmentLayout.roadMetrics(layout).roadWidth
        return buildList {
            level.parkingAccesses.forEach { exit ->
                level.vehicles.asSequence()
                    .filter { vehicle -> vehicleCanUseExit(level, vehicle, exit) }
                    .distinctBy { it.length }
                    .forEach { vehicle ->
                        val path = ExitDrivePath.create(
                            level,
                            layout,
                            exit,
                            vehicle,
                            vehicle.initialPosition(),
                            projection
                        )
                        add(
                            RoadDepartureRoute(
                                exit = exit,
                                vehicleLength = vehicle.length,
                                centerline = path.roadCenterlinePoints(layout.cellSize * SAMPLE_STEP_CELLS),
                                parkingAccessPoint = path.parkingAccessPoint,
                                gatePoint = path.gatePoint,
                                destination = path.destination,
                                departureDirection = path.departureDirection,
                                roadWidth = roadWidth
                            )
                        )
                    }
            }
        }
    }

    fun clearanceBounds(
        level: LevelDefinition,
        layout: GameLayout,
        projection: WorldProjection? = null
    ): List<DecorationBounds> =
        create(level, layout, projection).flatMap { route ->
            val metrics = RoadEnvironmentLayout.roadMetrics(layout)
            val clearance = maxOf(
                layout.cellSize * ROUTE_CLEARANCE_CELLS,
                route.roadWidth / 2f + metrics.curbWidth + metrics.sidewalkWidth
            )
            route.centerline.zipWithNext().map { (start, end) ->
                DecorationBounds(
                    minOf(start.x, end.x) - clearance,
                    minOf(start.y, end.y) - clearance,
                    maxOf(start.x, end.x) + clearance,
                    maxOf(start.y, end.y) + clearance
                )
            }
        }.distinct()

    private fun vehicleCanUseExit(
        level: LevelDefinition,
        vehicle: Vehicle,
        exit: Exit
    ): Boolean {
        val alignsWithExit = when (exit.side) {
            ExitSide.LEFT, ExitSide.RIGHT ->
                vehicle.orientation == Orientation.HORIZONTAL && vehicle.row == exit.position
            ExitSide.TOP, ExitSide.BOTTOM ->
                vehicle.orientation == Orientation.VERTICAL && vehicle.column == exit.position
        }
        return alignsWithExit &&
            (level.schemaVersion < 3 || vehicle.frontSide == exit.side)
    }

    private const val SAMPLE_STEP_CELLS = 0.2f
    private const val ROUTE_CLEARANCE_CELLS = 0.62f
}
