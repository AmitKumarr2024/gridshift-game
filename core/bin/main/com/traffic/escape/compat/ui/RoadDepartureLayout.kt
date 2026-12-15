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
    val networkPoint: Pair<Float, Float>,
    val destination: Pair<Float, Float>,
    val departureDirection: Pair<Float, Float>,
    val roadWidth: Float
)

object RoadDepartureLayout {
    @Volatile
    private var cachedRoutes: CachedRoutes? = null
    private val cacheLock = Any()

    fun create(
        level: LevelDefinition,
        layout: GameLayout,
        projection: WorldProjection? = null
    ): List<RoadDepartureRoute> {
        cachedRoutes?.let { cached ->
            if (cached.matches(level, layout, projection)) return cached.routes
        }
        return synchronized(cacheLock) {
            cachedRoutes?.let { cached ->
                if (cached.matches(level, layout, projection)) return@synchronized cached.routes
            }
            buildRoutes(level, layout, projection).also { routes ->
                cachedRoutes = CachedRoutes(level, layout, projection, routes)
            }
        }
    }

    private fun buildRoutes(
        level: LevelDefinition,
        layout: GameLayout,
        projection: WorldProjection?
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
                                networkPoint = path.networkPoint,
                                destination = path.destination,
                                departureDirection = path.departureDirection,
                                roadWidth = roadWidth
                            )
                        )
                    }
            }
        }
    }

    private data class CachedRoutes(
        val level: LevelDefinition,
        val layout: GameLayout,
        val projection: WorldProjection?,
        val routes: List<RoadDepartureRoute>
    ) {
        fun matches(
            requestedLevel: LevelDefinition,
            requestedLayout: GameLayout,
            requestedProjection: WorldProjection?
        ): Boolean =
            level == requestedLevel &&
                layout == requestedLayout &&
                projection === requestedProjection
    }

    fun clearanceBounds(
        level: LevelDefinition,
        layout: GameLayout,
        projection: WorldProjection? = null
    ): List<DecorationBounds> = roadSurfaceBounds(level, layout, projection)

    fun roadSurfaceBounds(
        level: LevelDefinition,
        layout: GameLayout,
        projection: WorldProjection? = null
    ): List<DecorationBounds> =
        create(level, layout, projection).flatMap { route ->
            val metrics = RoadEnvironmentLayout.roadMetrics(layout)
            val roadRadius = route.roadWidth / 2f + metrics.curbWidth
            route.centerline.zipWithNext().map { (start, end) ->
                DecorationBounds(
                    minOf(start.x, end.x) - roadRadius,
                    minOf(start.y, end.y) - roadRadius,
                    maxOf(start.x, end.x) + roadRadius,
                    maxOf(start.y, end.y) + roadRadius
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
            (level.schemaVersion < 3 || level.schemaVersion >= 5 ||
                vehicle.frontSide == exit.side)
    }

    private const val SAMPLE_STEP_CELLS = 0.2f
}
