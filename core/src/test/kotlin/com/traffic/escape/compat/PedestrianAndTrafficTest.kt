package com.traffic.escape.compat

import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.CityDecorationLayout
import com.traffic.escape.compat.ui.CityDecorationPlacement
import com.traffic.escape.compat.ui.DecorationBounds
import com.traffic.escape.compat.ui.ExitDrivePath
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.ui.PedestrianAnimator
import com.traffic.escape.compat.ui.PedestrianAssetCatalog
import com.traffic.escape.compat.ui.PedestrianDirection
import com.traffic.escape.compat.ui.PedestrianLayout
import com.traffic.escape.compat.ui.PedestrianSystem
import com.traffic.escape.compat.ui.PedestrianWalker
import com.traffic.escape.compat.ui.GameControlsLayout
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import com.traffic.escape.compat.ui.RoadTileCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PedestrianAndTrafficTest {
    @Test
    fun `pedestrian assets and animation support every manifest direction`() {
        assertEquals(8, PedestrianAssetCatalog.characterIds.size)
        assertEquals(8, PedestrianAssetCatalog.assetPaths.size)
        assertEquals(listOf(0, 1, 2, 3), PedestrianDirection.entries.map { it.rowIndex })

        val animator = PedestrianAnimator()
        PedestrianDirection.entries.forEach { direction ->
            animator.face(direction)
            assertEquals(direction, animator.direction)
            assertEquals(0, animator.frameIndex)
            animator.advance(0.06f)
            assertEquals(0, animator.frameIndex)
            animator.advance(0.06f)
            assertEquals(1, animator.frameIndex)
            animator.advance(PedestrianAssetCatalog.FRAME_DURATION_SECONDS * 3f)
            assertEquals(0, animator.frameIndex)
        }
    }

    @Test
    fun `walkers reverse deterministically cycle characters and respect pause`() {
        val route = com.traffic.escape.compat.ui.PedestrianRoute(
            startX = 0f,
            startY = 10f,
            endX = 100f,
            endY = 10f,
            spriteWidth = 12f,
            spriteHeight = 16f
        )
        val walker = PedestrianWalker(route, initialCharacterIndex = 0, speed = 10f)
        val system = PedestrianSystem(listOf(walker))

        system.setPaused(true)
        system.update(1f)
        assertEquals(0f, walker.x)
        assertEquals(PedestrianDirection.RIGHT, walker.animationDirection)

        system.setPaused(false)
        system.update(10f)
        assertEquals(100f, walker.x)
        assertEquals(PedestrianDirection.LEFT, walker.animationDirection)
        assertEquals(1, walker.characterIndex)

        system.update(80f)
        assertEquals(1, walker.characterIndex)
        assertEquals(PedestrianDirection.LEFT, walker.animationDirection)

        val verticalWalker = PedestrianWalker(
            route = route.copy(startX = 20f, startY = 0f, endX = 20f, endY = 100f),
            initialCharacterIndex = 0,
            speed = 10f
        )
        assertEquals(PedestrianDirection.UP, verticalWalker.animationDirection)
        verticalWalker.update(10f)
        assertEquals(PedestrianDirection.DOWN, verticalWalker.animationDirection)
    }

    @Test
    fun `looping pedestrians turn with their connected footpath`() {
        val route = com.traffic.escape.compat.ui.PedestrianRoute(
            startX = 0f,
            startY = 0f,
            endX = 0f,
            endY = 0f,
            spriteWidth = 8f,
            spriteHeight = 12f,
            waypoints = listOf(0f to 0f, 10f to 0f, 10f to 10f, 0f to 10f, 0f to 0f),
            loops = true
        )
        val walker = PedestrianWalker(route, initialCharacterIndex = 0, speed = 10f, initialDistance = 9f)

        walker.update(0.2f)
        assertEquals(10f, walker.x, 0.001f)
        assertEquals(1f, walker.y, 0.001f)
        assertEquals(PedestrianDirection.UP, walker.animationDirection)

        walker.update(1f)
        assertEquals(9f, walker.x, 0.001f)
        assertEquals(10f, walker.y, 0.001f)
        assertEquals(PedestrianDirection.LEFT, walker.animationDirection)
    }

    @Test
    fun `pedestrian routes remain on footpaths away from roads decorations and controls`() {
        val screenSizes = listOf(320f to 720f, 400f to 800f, 800f to 400f, 1280f to 720f)
        for ((width, height) in screenSizes) {
            for (board in listOf(BoardSize(6, 6), BoardSize(8, 12), BoardSize(12, 8), BoardSize(12, 12))) {
                for (side in ExitSide.entries) {
                    val layout = GameLayout.create(width, height, board)
                    val level = levelFor(board, side)
                    val decorations = CityDecorationLayout.create(level, layout)
                    val routes = PedestrianLayout.create(
                        level,
                        layout,
                        GameUiLayout.create(layout, 1f),
                        decorations
                    )
                    assertTrue(routes.isNotEmpty())
                    assertTrue(routes.size <= 4)
                    val boardBounds = DecorationBounds(
                        layout.boardLeft,
                        layout.boardBottom,
                        layout.boardRight,
                        layout.boardTop
                    )
                    val roadTiles = RoadEnvironmentLayout.create(level, layout).map { tile ->
                        DecorationBounds(
                            tile.centerX - tile.width / 2f,
                            tile.centerY - tile.height / 2f,
                            tile.centerX + tile.width / 2f,
                            tile.centerY + tile.height / 2f
                        )
                    }
                    val ui = GameUiLayout.create(layout, 1f)
                    val controls = GameControlsLayout.create(width, height)
                    val controlClearances = listOf(
                        DecorationBounds(
                            controls.pause.left,
                            controls.pause.bottom,
                            controls.pause.right,
                            controls.pause.top
                        ),
                        DecorationBounds(
                            controls.undo.left,
                            controls.undo.bottom - 22f,
                            controls.undo.right,
                            controls.undo.top
                        ),
                        DecorationBounds(
                            controls.hint.left,
                            controls.hint.bottom - 22f,
                            controls.hint.right,
                            controls.hint.top
                        )
                    )
                    val target = level.vehicles.first { it.id == level.targetVehicleId }
                    val departureCorridors = level.exits.filter { exit ->
                        when (exit.side) {
                            ExitSide.LEFT, ExitSide.RIGHT -> target.orientation == Orientation.HORIZONTAL
                            ExitSide.TOP, ExitSide.BOTTOM -> target.orientation == Orientation.VERTICAL
                        }
                    }.flatMap { exit ->
                        val drive = ExitDrivePath.create(level, layout, exit, target, target.initialPosition())
                        val horizontal = kotlin.math.abs(drive.departureDirection.first) >=
                            kotlin.math.abs(drive.departureDirection.second)
                        val road = RoadTileCatalog.definition(
                            if (horizontal) "roads/straight/road-horizontal.png"
                            else "roads/straight/road-vertical.png"
                        )
                        val halfWidth = maxOf(
                            layout.cellSize * 0.62f,
                            (if (horizontal) road.height else road.width) *
                                RoadEnvironmentLayout.loopBounds(layout).tileScale / 2f
                        )
                        listOf(
                            segmentBounds(drive.loopExitPoint, drive.departurePoint, halfWidth),
                            segmentBounds(drive.departurePoint, drive.destination, halfWidth)
                        )
                    }

                    routes.forEach { route ->
                        assertTrue(route.length > 0f)
                        assertTrue(route.points.size >= 2)
                        assertEquals(route.startX to route.startY, route.points.first())
                        assertEquals(route.endX to route.endY, route.points.last())
                        assertTrue(route.points.zipWithNext().all { (start, end) -> start != end })
                        assertTrue(
                            route.points.zipWithNext().all { (start, end) ->
                                kotlin.math.abs(start.first - end.first) < 0.01f ||
                                    kotlin.math.abs(start.second - end.second) < 0.01f
                            },
                            "Pedestrian waypoints must follow connected straight sidewalk segments: ${route.points}"
                        )
                        val footpath = RoadEnvironmentLayout.cityBounds(layout).pedestrianPath
                        val sidewalk = RoadEnvironmentLayout.cityBounds(layout).sidewalk
                        assertTrue(
                            route.bounds.left >= 0f && route.bounds.bottom >= 0f,
                            "Pedestrian route exceeded the lower/left viewport at ${width}x$height, board=$board, exit=$side: ${route.bounds}"
                        )
                        assertTrue(
                            route.bounds.right <= width && route.bounds.top <= height,
                            "Pedestrian route exceeded the upper/right viewport at ${width}x$height, board=$board, exit=$side: ${route.bounds}"
                        )
                        assertTrue(
                            route.bounds.left >= sidewalk.left &&
                                route.bounds.bottom >= sidewalk.bottom &&
                                route.bounds.right <= sidewalk.right &&
                                route.bounds.top <= sidewalk.top,
                            "Pedestrian sprites must remain on the sidewalk."
                        )
                        route.points.forEach { (x, y) ->
                            assertTrue(
                                x in footpath.left..footpath.right && y in footpath.bottom..footpath.top,
                                "Pedestrian waypoint $x,$y is outside the sidewalk path $footpath."
                            )
                        }
                        route.points.zipWithNext().forEach { (start, end) ->
                            val segmentBounds = segmentBounds(start, end, route.spriteWidth, route.spriteHeight)
                            assertTrue(segmentBounds.left >= 0f && segmentBounds.bottom >= 0f)
                            assertTrue(segmentBounds.right <= width && segmentBounds.top <= height)
                            assertTrue(!segmentBounds.intersects(boardBounds))
                            val overlappingRoadTile = roadTiles.firstOrNull(segmentBounds::intersects)
                            assertTrue(
                                overlappingRoadTile == null,
                                "Pedestrian footpath intersects a road at ${width}x$height, board=$board, exit=$side, segment=$start->$end."
                            )
                            assertTrue(decorations.none { segmentBounds.intersects(it.bounds) })
                            assertTrue(
                                departureCorridors.none(segmentBounds::intersects),
                                "Pedestrian segment $start->$end overlaps an exit route at ${width}x$height, board=$board, exit=$side."
                            )
                            assertTrue(
                                !segmentBounds.intersects(
                                    DecorationBounds(
                                        layout.restartLeft,
                                        layout.restartBottom,
                                        layout.restartLeft + layout.restartWidth,
                                        layout.restartBottom + layout.restartHeight
                                    )
                                )
                            )
                            assertTrue(
                                !segmentBounds.intersects(
                                    DecorationBounds(
                                        ui.restartButton.left,
                                        ui.restartButton.bottom,
                                        ui.restartButton.right,
                                        ui.restartButton.top
                                    )
                                )
                            )
                            val overlappingControl = controlClearances.firstOrNull(segmentBounds::intersects)
                            assertTrue(
                                overlappingControl == null,
                                "Pedestrian route $start->$end overlaps control $overlappingControl for ${width}x$height board=$board exit=$side."
                            )
                        }
                        routes.forEachIndexed { index, route ->
                            routes.drop(index + 1).forEach { other ->
                                assertTrue(
                                    !route.bounds.intersects(other.bounds),
                                    "Pedestrian routes must leave safe spacing between sprites."
                                )
                            }
                        }
                    }
                }
            }
        }

    }

    @Test
    fun `pedestrian layout returns no walkers when every sidewalk path is obstructed`() {
        val layout = GameLayout.create(400f, 800f, BoardSize(12, 8))
        val level = levelFor(BoardSize(12, 8), ExitSide.RIGHT)
        val fullScreenBlocker = CityDecorationPlacement(
            path = "city/furniture/benches/bench-wooden.png",
            anchorX = layout.screenWidth / 2f,
            anchorY = layout.screenHeight / 2f,
            width = layout.screenWidth * 2f,
            height = layout.screenHeight * 2f,
            anchorRatioX = 0.5f,
            anchorRatioY = 0.5f
        )

        val routes = PedestrianLayout.create(
            level,
            layout,
            GameUiLayout.create(layout, 1f),
            listOf(fullScreenBlocker)
        )

        assertTrue(routes.isEmpty())
        assertEquals(0, PedestrianSystem(emptyList()).size)
    }

    @Test
    fun `pedestrian routes are deterministic and remain capped on the live board`() {
        val layout = GameLayout.create(400f, 800f, BoardSize(8, 12))
        val level = levelFor(BoardSize(8, 12), ExitSide.RIGHT)
        val decorations = CityDecorationLayout.create(level, layout)
        val ui = GameUiLayout.create(layout, 1f)

        val routes = PedestrianLayout.create(level, layout, ui, decorations)

        assertTrue(routes.size <= 4)
        assertEquals(routes, PedestrianLayout.create(level, layout, ui, decorations))
    }

    private fun levelFor(board: BoardSize, side: ExitSide): LevelDefinition {
        val position = board.rows / 2
        val orientation = when (side) {
            ExitSide.LEFT, ExitSide.RIGHT -> Orientation.HORIZONTAL
            ExitSide.TOP, ExitSide.BOTTOM -> Orientation.VERTICAL
        }
        val target = when (orientation) {
            Orientation.HORIZONTAL -> Vehicle("target", orientation, 2, position, 1, side)
            Orientation.VERTICAL -> Vehicle("target", orientation, 2, 1, position, side)
        }
        return LevelDefinition(
            id = "pedestrian-layout-test",
            title = "Pedestrian Layout Test",
            board = board,
            exits = listOf(Exit(side, position)),
            targetVehicleId = target.id,
            vehicles = listOf(target)
        )
    }

    private fun segmentBounds(
        start: Pair<Float, Float>,
        end: Pair<Float, Float>,
        width: Float,
        height: Float
    ) = DecorationBounds(
        minOf(start.first, end.first) - width / 2f,
        minOf(start.second, end.second) - height / 2f,
        maxOf(start.first, end.first) + width / 2f,
        maxOf(start.second, end.second) + height / 2f
    )

    private fun segmentBounds(
        start: Pair<Float, Float>,
        end: Pair<Float, Float>,
        halfWidth: Float
    ) = DecorationBounds(
        minOf(start.first, end.first) - halfWidth,
        minOf(start.second, end.second) - halfWidth,
        maxOf(start.first, end.first) + halfWidth,
        maxOf(start.second, end.second) + halfWidth
    )
}
