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
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.ui.IsometricProjection
import com.traffic.escape.compat.ui.PedestrianLayout
import com.traffic.escape.compat.ui.RoadDepartureLayout
import com.traffic.escape.compat.ui.RoadDepartureRoute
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
    fun `every packaged exit has a connected and offscreen departure road`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json")) {
            "Packaged level source files must be available to core tests."
        }
        val levels = LevelRepository().loadAll(FileHandle(File(source.toURI()).parentFile))

        assertTrue(levels.isNotEmpty())
        levels.forEach { level ->
            val layout = GameLayout.create(720f, 1600f, level.board)
            val projection = projectionFor(level, layout)
            val routes = RoadDepartureLayout.create(level, layout, projection)

            level.exits.forEach { exit ->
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
                val entryStart = path.poseAt(path.mergeHoldDistance)
                assertEquals(entryStart.x, route.entryCenterline.first().x, 0.01f)
                assertEquals(entryStart.y, route.entryCenterline.first().y, 0.01f)
                assertEquals(path.entryPoint.first, route.entryCenterline.last().x, 0.01f)
                assertEquals(path.entryPoint.second, route.entryCenterline.last().y, 0.01f)
                assertEquals(path.loopExitPoint.first, route.centerline.first().x, 0.01f)
                assertEquals(path.loopExitPoint.second, route.centerline.first().y, 0.01f)
                assertEquals(path.destination.first, route.centerline.last().x, 0.01f)
                assertEquals(path.destination.second, route.centerline.last().y, 0.01f)
                assertTrue(route.centerline.size >= 2)
                assertTrue(route.centerline.zipWithNext().all { (first, second) ->
                    hypot(second.x - first.x, second.y - first.y) <= layout.cellSize * 0.201f
                })
                assertTrue(route.entryCenterline.zipWithNext().all { (first, second) ->
                    hypot(second.x - first.x, second.y - first.y) <= layout.cellSize * 0.201f
                })
                assertEquals(path.entryPoint.first, path.loopExitPoint.first, 0.01f)
                assertEquals(path.entryPoint.second, path.loopExitPoint.second, 0.01f)
                assertGateLaneAlignment(route, path)
                assertDestinationIsOffscreen(route, vehicle.length, layout)
                assertProjectedDestinationIsOffscreen(route, vehicle.length, layout, projection)
            }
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
                        route,
                        route.vehicleLength,
                        layout,
                        projection
                    )
                }
            }
        }
    }

    @Test
    fun `same edge departure lanes remain distinct and decorations avoid them`() {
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

    private fun assertGateLaneAlignment(route: RoadDepartureRoute, path: ExitDrivePath) {
        val roadLane = when (route.exit.side) {
            ExitSide.LEFT, ExitSide.RIGHT -> route.departurePoint.second
            ExitSide.TOP, ExitSide.BOTTOM -> route.departurePoint.first
        }
        val gateLane = when (route.exit.side) {
            ExitSide.LEFT, ExitSide.RIGHT -> path.gatePoint.second
            ExitSide.TOP, ExitSide.BOTTOM -> path.gatePoint.first
        }
        assertEquals(gateLane, roadLane, 0.01f)
    }

    private fun assertDestinationIsOffscreen(
        route: RoadDepartureRoute,
        vehicleLength: Int,
        layout: GameLayout
    ) {
        val halfBodyLength = vehicleLength * layout.cellSize * 0.425f
        val beyondScreen = when (route.exit.side) {
            ExitSide.LEFT -> -route.destination.first - halfBodyLength
            ExitSide.RIGHT -> route.destination.first - layout.screenWidth - halfBodyLength
            ExitSide.TOP -> route.destination.second - layout.screenHeight - halfBodyLength
            ExitSide.BOTTOM -> -route.destination.second - halfBodyLength
        }
        assertTrue(beyondScreen >= layout.cellSize * 0.19f)
    }

    private fun assertProjectedDestinationIsOffscreen(
        route: RoadDepartureRoute,
        vehicleLength: Int,
        layout: GameLayout,
        projection: IsometricProjection
    ) {
        val center = projection.project(route.destination.first, route.destination.second)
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

    private fun projectionFor(level: LevelDefinition, layout: GameLayout): IsometricProjection {
        val decorations = CityDecorationLayout.create(level, layout)
        return IsometricProjection.fit(
            IsometricProjection.sceneBounds(layout, decorations),
            IsometricProjection.safeViewport(layout.screenWidth, layout.screenHeight)
        )
    }

    private fun laneCoordinate(route: RoadDepartureRoute): Float = when (route.exit.side) {
        ExitSide.LEFT, ExitSide.RIGHT -> route.departurePoint.second
        ExitSide.TOP, ExitSide.BOTTOM -> route.departurePoint.first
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
