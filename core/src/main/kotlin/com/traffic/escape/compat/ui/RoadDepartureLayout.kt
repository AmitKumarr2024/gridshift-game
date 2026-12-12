package com.traffic.escape.compat.ui

import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle

data class RoadDepartureRoute(
    val exit: Exit,
    val vehicleLength: Int,
    val entryCenterline: List<RoadCenterlinePoint>,
    val centerline: List<RoadCenterlinePoint>,
    val departurePoint: Pair<Float, Float>,
    val destination: Pair<Float, Float>,
    val roadWidth: Float
)

object RoadDepartureLayout {
    fun create(
        level: LevelDefinition,
        layout: GameLayout,
        projection: IsometricProjection? = null
    ): List<RoadDepartureRoute> {
        val roadWidth = RoadEnvironmentLayout.loopBounds(layout).roadWidth
        return buildList {
            level.exits.forEach { exit ->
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
                                entryCenterline = path.entryRoadPoints(layout.cellSize * SAMPLE_STEP_CELLS),
                                centerline = path.departureRoadPoints(layout.cellSize * SAMPLE_STEP_CELLS),
                                departurePoint = path.departurePoint,
                                destination = path.destination,
                                roadWidth = roadWidth
                            )
                        )
                    }
            }
        }
    }

    fun clearanceBounds(level: LevelDefinition, layout: GameLayout): List<DecorationBounds> =
        create(level, layout).map { route ->
            val halfWidth = maxOf(layout.cellSize * ROUTE_CLEARANCE_CELLS, route.roadWidth / 2f)
            val points = route.entryCenterline + route.centerline
            val left = points.minOf { it.x } - halfWidth
            val right = points.maxOf { it.x } + halfWidth
            val bottom = points.minOf { it.y } - halfWidth
            val top = points.maxOf { it.y } + halfWidth
            DecorationBounds(left, bottom, right, top)
        }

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
