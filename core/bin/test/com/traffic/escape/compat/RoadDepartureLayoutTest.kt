package com.traffic.escape.compat

import com.badlogic.gdx.files.FileHandle
import com.traffic.escape.compat.data.LevelRepository
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.CityDecorationLayout
import com.traffic.escape.compat.ui.DecorationBounds
import com.traffic.escape.compat.ui.ExitDrivePath
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameControlsLayout
import com.traffic.escape.compat.ui.GameHudLayout
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.ui.WorldProjection
import com.traffic.escape.compat.ui.PedestrianLayout
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import com.traffic.escape.compat.ui.RoadDepartureLayout
import com.traffic.escape.compat.ui.RoadDepartureRoute
import com.traffic.escape.compat.ui.SharedExitGateLayout
import com.traffic.escape.compat.ui.UiBounds
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RoadDepartureLayoutTest {
    @Test
    fun `every packaged parking access joins the same top gate and offscreen outbound road`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json")) {
            "Packaged level source files must be available to core tests."
        }
        val levels = LevelRepository().loadAll(FileHandle(File(source.toURI()).parentFile))

        assertTrue(levels.isNotEmpty())
        levels.forEach { level ->
            val layout = GameLayout.create(720f, 1600f, level.board)
            val projection = projectionFor(level, layout)
            val routes = RoadDepartureLayout.create(level, layout, projection)
            val sharedGate = SharedExitGateLayout.create(level, layout).gatePoint

            level.parkingAccesses.forEach { exit ->
                val compatibleLengths = level.vehicles
                    .filter { vehicle -> vehicleCanUseExit(level, vehicle, exit) }
                    .map { it.length }
                    .distinct()
                assertTrue(compatibleLengths.isNotEmpty(), "No vehicle can use ${level.id}'s $exit.")
                assertEquals(
                    compatibleLengths.size,
                    routes.count { it.exit == exit },
                    "Each vehicle size must have one road for ${level.id}'s $exit."
                )
            }

            routes.forEach { route ->
                val vehicle = level.vehicles.first {
                    it.length == route.vehicleLength && vehicleCanUseExit(level, it, route.exit)
                }
                val path = ExitDrivePath.create(
                    level,
                    layout,
                    route.exit,
                    vehicle,
                    vehicle.initialPosition(),
                    projection
                )
                assertEquals(path.parkingAccessPoint.first, route.centerline.first().x, 0.01f)
                assertEquals(path.parkingAccessPoint.second, route.centerline.first().y, 0.01f)
                assertEquals(sharedGate.first, route.gatePoint.first, 0.01f)
                assertEquals(sharedGate.second, route.gatePoint.second, 0.01f)
                assertEquals(path.destination.first, route.centerline.last().x, 0.01f)
                assertEquals(path.destination.second, route.centerline.last().y, 0.01f)
                assertTrue(route.centerline.size >= 2)
                assertTrue(route.centerline.zipWithNext().all { (first, second) ->
                    hypot(second.x - first.x, second.y - first.y) <= layout.cellSize * 0.201f
                })
                assertEntryLaneAlignment(route, path)
                assertDestinationIsOffscreen(route, vehicle.length, layout)
                assertProjectedDestinationIsOffscreen(
                    route.destination,
                    vehicle.length,
                    layout,
                    projection
                )
            }
            assertEquals(1, routes.map { it.gatePoint }.distinct().size)
            assertTrue(routes.all { it.gatePoint.second > layout.boardTop })
        }
    }

    @Test
    fun `projected departure destinations clear the viewport across aspect ratios`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json"))
        val levels = LevelRepository().loadAll(FileHandle(File(source.toURI()).parentFile))
        val screenSizes = listOf(320f to 720f, 720f to 1600f, 800f to 400f, 1280f to 720f)

        levels.forEach { level ->
            screenSizes.forEach { (width, height) ->
                val layout = GameLayout.create(width, height, level.board)
                val projection = projectionFor(level, layout)
                RoadDepartureLayout.create(level, layout, projection).forEach { route ->
                    assertProjectedDestinationIsOffscreen(
                        route.destination,
                        route.vehicleLength,
                        layout,
                        projection
                    )
                }
            }
        }
    }

    @Test
    fun `every packaged vehicle follows its access lane to the common gate and offscreen`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json"))
        val levels = LevelRepository().loadAll(FileHandle(File(source.toURI()).parentFile))

        levels.forEach { level ->
            val layout = GameLayout.create(720f, 1600f, level.board)
            val projection = projectionFor(level, layout)
            val sharedGate = SharedExitGateLayout.create(level, layout).gatePoint

            level.vehicles.forEach { vehicle ->
                val access = level.parkingAccesses.firstOrNull { exit ->
                    vehicleCanUseExit(level, vehicle, exit)
                }
                assertTrue(access != null, "No parking access exists for ${level.id}/${vehicle.id}.")
                val path = ExitDrivePath.create(
                    level,
                    layout,
                    requireNotNull(access),
                    vehicle,
                    vehicle.initialPosition(),
                    projection
                )
                val accessPose = path.poseAt(path.parkingAccessDistance)
                val gatePose = path.poseAt(path.gateDistance)

                assertEquals(path.parkingAccessPoint.first, accessPose.x, 0.01f)
                assertEquals(path.parkingAccessPoint.second, accessPose.y, 0.01f)
                assertEquals(sharedGate.first, gatePose.x, 0.01f)
                assertEquals(sharedGate.second, gatePose.y, 0.01f)
                assertTrue(path.parkingAccessDistance < path.gateDistance)
                assertTrue(path.gateDistance < path.totalDistance)
                assertTrue(path.destination.first > sharedGate.first)
                assertProjectedDestinationIsOffscreen(
                    path.destination,
                    vehicle.length,
                    layout,
                    projection
                )
            }
        }
    }

    @Test
    fun `projected departure roads and vehicle sprites avoid HUD across supported layouts`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json"))
        val levels = LevelRepository().loadAll(FileHandle(File(source.toURI()).parentFile))
        val screenSizes = listOf(
            320f to 720f,
            400f to 800f,
            720f to 1600f,
            800f to 400f,
            1280f to 720f
        )

        levels.forEach { level ->
            screenSizes.forEach { (width, height) ->
                val layout = GameLayout.create(width, height, level.board)
                val projection = projectionFor(level, layout)
                val controls = GameControlsLayout.create(width, height)
                val hudBounds = GameHudLayout.create(layout, controls).reservedBounds.map {
                    DecorationBounds(it.left, it.bottom, it.right, it.top)
                }
                RoadDepartureLayout.create(level, layout, projection).forEach { route ->
                    val vehicle = level.vehicles.first {
                        it.length == route.vehicleLength && vehicleCanUseExit(level, it, route.exit)
                    }
                    val path = ExitDrivePath.create(
                        level,
                        layout,
                        route.exit,
                        vehicle,
                        vehicle.initialPosition(),
                        projection
                    )
                    val bodyHalfExtent = vehicle.length * layout.cellSize * 0.425f
                    val vehicleRadius = projection.projectedBoundsRadius(bodyHalfExtent, bodyHalfExtent)
                    val roadRadius = projection.projectedBoundsRadius(
                        route.roadWidth / 2f,
                        route.roadWidth / 2f
                    )
                    val points = route.centerline
                    points.forEach { point ->
                        val projected = projection.project(point.x, point.y)
                        val roadBounds = DecorationBounds(
                            projected.x - roadRadius.x,
                            projected.y - roadRadius.y,
                            projected.x + roadRadius.x,
                            projected.y + roadRadius.y
                        )
                        assertTrue(
                            hudBounds.none { it.intersects(roadBounds) },
                            "Road for ${route.exit} intersects HUD at $width x $height: $roadBounds."
                        )
                    }
                    val sampleCount = maxOf(1, (path.totalDistance / (layout.cellSize * 0.1f)).toInt())
                    (0..sampleCount).forEach { sample ->
                        val pose = path.poseAt(path.totalDistance * sample / sampleCount)
                        val projected = projection.project(pose.x, pose.y)
                        val vehicleBounds = DecorationBounds(
                            projected.x - vehicleRadius.x,
                            projected.y - vehicleRadius.y,
                            projected.x + vehicleRadius.x,
                            projected.y + vehicleRadius.y
                        )
                        assertTrue(
                            hudBounds.none { it.intersects(vehicleBounds) },
                            "Vehicle for ${route.exit} intersects HUD at $width x $height at " +
                                "distance=${path.totalDistance * sample / sampleCount}/${path.gateDistance}, " +
                                "pose=$pose: $vehicleBounds."
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `same edge parking access lanes remain distinct and decorations avoid the shared road network`() {
        val level = sameEdgeLevel()
        val layout = GameLayout.create(720f, 1600f, level.board)
        val routes = RoadDepartureLayout.create(level, layout)

        assertEquals(level.exits.size, routes.size)
        assertTrue(routes.all { it.roadWidth < layout.cellSize })
        val ordered = routes.sortedBy { it.exit.position }
        ordered.zipWithNext().forEach { (first, second) ->
            val firstLane = laneCoordinate(first)
            val secondLane = laneCoordinate(second)
            assertEquals(layout.cellSize, abs(secondLane - firstLane), 0.01f)
            assertTrue(abs(secondLane - firstLane) > first.roadWidth)
        }

        listOf(level, fourSideLevel()).forEach { testLevel ->
            val testLayout = GameLayout.create(720f, 1600f, testLevel.board)
            val departureBounds = RoadDepartureLayout.clearanceBounds(testLevel, testLayout)
            val decorations = CityDecorationLayout.create(testLevel, testLayout)
            decorations.forEach { decoration ->
                assertFalse(
                    departureBounds.any { it.intersects(decoration.bounds) },
                    "Decoration '${decoration.path}' overlaps a departure road."
                )
            }
        }
    }

    @Test
    fun `HUD-safe same-edge routes converge at one shared gate`() {
        val level = sameEdgeLevel()
        val layout = GameLayout.create(720f, 1600f, level.board)
        val projection = projectionFor(level, layout)
        val routes = RoadDepartureLayout.create(level, layout, projection)
            .sortedBy { it.exit.position }

        assertEquals(level.exits.size, routes.size)
        routes.zipWithNext().forEach { (first, second) ->
            assertTrue(abs(laneCoordinate(first) - laneCoordinate(second)) > 0f)
        }
        assertEquals(1, routes.map { it.gatePoint }.distinct().size)
    }

    @Test
    fun `bottom collector does not reconnect to the right perimeter road`() {
        val level = sameEdgeLevel()
        val layout = GameLayout.create(720f, 1600f, level.board)
        val routes = RoadDepartureLayout.create(level, layout)
        val rightLaneX = layout.boardRight + RoadEnvironmentLayout.roadCenterlineOffset(layout)
        val bottomLaneY = layout.boardBottom - RoadEnvironmentLayout.roadCenterlineOffset(layout)

        assertTrue(
            routes.filter { it.exit.side == ExitSide.BOTTOM }.all { route ->
                route.centerline.none { point ->
                    hypot(point.x - rightLaneX, point.y - bottomLaneY) <= route.roadWidth / 2f
                }
            },
            "The bottom collector must remain disconnected from the right-side lane."
        )
    }

    @Test
    fun `pedestrian routes leave clearance around every departure road`() {
        val level = fourSideLevel()
        val layout = GameLayout.create(720f, 1600f, level.board)
        val decorations = CityDecorationLayout.create(level, layout)
        val pedestrianRoutes = PedestrianLayout.create(level, layout, emptyUiLayout(), decorations)
        val departureBounds = RoadDepartureLayout.clearanceBounds(level, layout)

        assertTrue(decorations.isNotEmpty())
        assertTrue(pedestrianRoutes.isNotEmpty())
        pedestrianRoutes.forEach { route ->
            route.points.zipWithNext().forEach { (start, end) ->
                val horizontal = abs(end.first - start.first) >= abs(end.second - start.second)
                val halfWidth = (if (horizontal) route.spriteWidth else route.spriteHeight) / 2f
                val halfHeight = (if (horizontal) route.spriteHeight else route.spriteWidth) / 2f
                val segmentBounds = DecorationBounds(
                    minOf(start.first, end.first) - halfWidth,
                    minOf(start.second, end.second) - halfHeight,
                    maxOf(start.first, end.first) + halfWidth,
                    maxOf(start.second, end.second) + halfHeight
                )
                val overlap = departureBounds.firstOrNull { it.intersects(segmentBounds) }
                assertTrue(
                    overlap == null,
                    "Pedestrian segment $start -> $end overlaps departure bounds $overlap."
                )
            }
        }
    }

    private fun emptyUiLayout() = GameUiLayout(
        restartButton = UiBounds(0f, 0f, 0f, 0f),
        completionPanel = UiBounds(0f, 0f, 0f, 0f),
        victoryBadge = UiBounds(0f, 0f, 0f, 0f),
        completionActions = emptyList(),
        retryAction = UiBounds(0f, 0f, 0f, 0f),
        moveTextCenterX = 0f,
        moveTextBaselineY = 0f,
        moveTextMaxWidth = 0f
    )

    private fun assertEntryLaneAlignment(route: RoadDepartureRoute, path: ExitDrivePath) {
        val entry = route.centerline.first()
        assertEquals(path.parkingAccessPoint.first, entry.x, 0.01f)
        assertEquals(path.parkingAccessPoint.second, entry.y, 0.01f)
    }

    private fun assertDestinationIsOffscreen(
        route: RoadDepartureRoute,
        vehicleLength: Int,
        layout: GameLayout
    ) {
        val halfBodyLength = vehicleLength * layout.cellSize * 0.425f
        val beyondScreen = maxOf(
            -route.destination.first - halfBodyLength,
            route.destination.first - layout.screenWidth - halfBodyLength,
            -route.destination.second - halfBodyLength,
            route.destination.second - layout.screenHeight - halfBodyLength
        )
        assertTrue(beyondScreen >= layout.cellSize * 0.19f)
    }

    private fun assertProjectedDestinationIsOffscreen(
        destination: Pair<Float, Float>,
        vehicleLength: Int,
        layout: GameLayout,
        projection: WorldProjection
    ) {
        val center = projection.project(destination.first, destination.second)
        val bodyLength = vehicleLength * layout.cellSize * 0.85f
        val radius = projection.projectedBoundsRadius(bodyLength / 2f, layout.cellSize / 2f)
        val entirelyOutside = center.x + radius.x < 0f ||
            center.x - radius.x > layout.screenWidth ||
            center.y + radius.y < 0f ||
            center.y - radius.y > layout.screenHeight
        assertTrue(
            entirelyOutside,
            "Projected vehicle at $center remains visible for ${layout.screenWidth}x${layout.screenHeight}."
        )
    }

    private fun projectionFor(level: LevelDefinition, layout: GameLayout): WorldProjection {
        return WorldProjection.fit(
            WorldProjection.sceneBounds(layout),
            WorldProjection.safeViewport(layout.screenWidth, layout.screenHeight)
        )
    }

    private fun laneCoordinate(route: RoadDepartureRoute): Float = when (route.exit.side) {
        ExitSide.LEFT, ExitSide.RIGHT -> route.parkingAccessPoint.second
        ExitSide.TOP, ExitSide.BOTTOM -> route.parkingAccessPoint.first
    }

    private fun vehicleCanUseExit(
        level: LevelDefinition,
        vehicle: Vehicle,
        exit: Exit
    ): Boolean {
        val aligned = when (exit.side) {
            ExitSide.LEFT, ExitSide.RIGHT ->
                vehicle.orientation == Orientation.HORIZONTAL && vehicle.row == exit.position
            ExitSide.TOP, ExitSide.BOTTOM ->
                vehicle.orientation == Orientation.VERTICAL && vehicle.column == exit.position
        }
        return aligned && (level.schemaVersion < 3 || vehicle.frontSide == exit.side)
    }

    private fun fourSideLevel(): LevelDefinition {
        val board = BoardSize(8, 8)
        val vehicles = listOf(
            Vehicle("left", Orientation.HORIZONTAL, 2, 2, 0, ExitSide.LEFT),
            Vehicle("right", Orientation.HORIZONTAL, 2, 3, 6, ExitSide.RIGHT),
            Vehicle("top", Orientation.VERTICAL, 2, 0, 4, ExitSide.TOP),
            Vehicle("bottom", Orientation.VERTICAL, 2, 6, 5, ExitSide.BOTTOM)
        )
        return LevelDefinition(
            id = "four-side-departures",
            title = "Four-Side Departures",
            board = board,
            exits = listOf(
                Exit(ExitSide.LEFT, 2),
                Exit(ExitSide.RIGHT, 3),
                Exit(ExitSide.TOP, 4),
                Exit(ExitSide.BOTTOM, 5)
            ),
            targetVehicleId = vehicles.first().id,
            vehicles = vehicles,
            schemaVersion = 3
        )
    }

    private fun sameEdgeLevel(): LevelDefinition {
        val board = BoardSize(12, 8)
        val vehicles = (0 until board.columns).map { column ->
            Vehicle("bottom-$column", Orientation.VERTICAL, 3, 9, column, ExitSide.BOTTOM)
        }
        return LevelDefinition(
            id = "same-edge-departures",
            title = "Same-Edge Departures",
            board = board,
            exits = (0 until board.columns).map { Exit(ExitSide.BOTTOM, it) },
            targetVehicleId = vehicles.first().id,
            vehicles = vehicles,
            schemaVersion = 3
        )
    }
}
