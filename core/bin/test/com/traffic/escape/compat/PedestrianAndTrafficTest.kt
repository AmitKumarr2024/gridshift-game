package com.traffic.escape.compat

import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.AmbientTrafficController
import com.traffic.escape.compat.ui.CityDecorationLayout
import com.traffic.escape.compat.ui.DecorationBounds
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
        val screenSizes = listOf(400f to 800f, 800f to 400f)
        for ((width, height) in screenSizes) {
            for (board in listOf(BoardSize(6, 6), BoardSize(8, 12), BoardSize(12, 12))) {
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
                    assertEquals(4, routes.size)
                    val boardBounds = DecorationBounds(
                        layout.boardLeft,
                        layout.boardBottom,
                        layout.boardRight,
                        layout.boardTop
                    )
                    val roadTiles = RoadEnvironmentLayout.create(level, layout)
                    val ui = GameUiLayout.create(layout, 1f)
                    val controls = GameControlsLayout.create(width, height, layout)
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
                        ),
                        DecorationBounds(
                            controls.zoomOut.left,
                            controls.zoomOut.bottom,
                            controls.zoomOut.right,
                            controls.zoomOut.top + 24f
                        ),
                        DecorationBounds(
                            controls.zoomIn.left,
                            controls.zoomIn.bottom,
                            controls.zoomIn.right,
                            controls.zoomIn.top + 24f
                        ),
                        DecorationBounds(
                            controls.resetZoom.left,
                            controls.resetZoom.bottom,
                            controls.resetZoom.right,
                            controls.resetZoom.top + 24f
                        )
                    )

                    routes.forEach { route ->
                        assertEquals(route.points.first(), route.points.last())
                        assertTrue(route.loops)
                        val footpath = RoadEnvironmentLayout.cityBounds(layout).pedestrianPath
                        route.points.forEach { (x, y) ->
                            assertTrue(x in footpath.left..footpath.right && y in footpath.bottom..footpath.top)
                        }
                        route.points.zipWithNext().forEach { (start, end) ->
                            val segmentBounds = if (start.first == end.first) {
                                DecorationBounds(
                                    start.first - route.spriteWidth / 2f,
                                    minOf(start.second, end.second) - route.spriteHeight / 2f,
                                    start.first + route.spriteWidth / 2f,
                                    maxOf(start.second, end.second) + route.spriteHeight / 2f
                                )
                            } else {
                                DecorationBounds(
                                    minOf(start.first, end.first) - route.spriteWidth / 2f,
                                    start.second - route.spriteHeight / 2f,
                                    maxOf(start.first, end.first) + route.spriteWidth / 2f,
                                    start.second + route.spriteHeight / 2f
                                )
                            }
                            assertTrue(segmentBounds.left >= 0f && segmentBounds.bottom >= 0f)
                            assertTrue(segmentBounds.right <= width && segmentBounds.top <= height)
                            assertTrue(!segmentBounds.intersects(boardBounds))
                            val overlappingRoadTile = roadTiles.firstOrNull { tile ->
                                segmentBounds.intersects(
                                    DecorationBounds(
                                        tile.centerX - tile.width / 2f,
                                        tile.centerY - tile.height / 2f,
                                        tile.centerX + tile.width / 2f,
                                        tile.centerY + tile.height / 2f
                                    )
                                )
                            }
                            assertTrue(
                                overlappingRoadTile == null,
                                "Pedestrian footpath intersects ${overlappingRoadTile?.path} at ${width}x$height, board=$board, exit=$side, segment=$start->$end."
                            )
                            assertTrue(decorations.none { segmentBounds.intersects(it.bounds) })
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
                    }
                }
            }
        }
    }

    @Test
    fun `ambient cars remain inside the road loop with safe spacing and pause for exit`() {
        val screen = GameLayout.create(400f, 800f, BoardSize(12, 8))
        val controller = AmbientTrafficController()
        controller.resize(screen)
        val road = controller.loopPath.roadBounds
        val lane = controller.loopPath.laneBounds
        val initialPositions = (0..1).map { controller.pose(it).x to controller.pose(it).y }
        assertEquals(-90f, controller.pose(0).rotationDegrees, 0.01f)
        assertTrue(controller.loopPath.laneOffset > 0f)

        for (sample in 0..100) {
            val pose = com.traffic.escape.compat.ui.TrafficPose()
            controller.loopPath.poseAt(controller.loopPath.length * sample / 100f, pose)
            assertTrue(pose.x >= road.left && pose.x <= road.right)
            assertTrue(pose.y >= road.bottom && pose.y <= road.top)
            assertTrue(pose.x >= lane.left && pose.x <= lane.right)
            assertTrue(pose.y >= lane.bottom && pose.y <= lane.top)
        }
        assertTrue(controller.pathDistanceBetweenCars() >= controller.requiredClearance())

        controller.setPaused(true)
        controller.update(2f)
        assertEquals(initialPositions, (0..1).map { controller.pose(it).x to controller.pose(it).y })
        controller.setPaused(false)
        controller.update(0.2f)
        assertTrue(initialPositions != (0..1).map { controller.pose(it).x to controller.pose(it).y })
        assertTrue(controller.pathDistanceBetweenCars() >= controller.requiredClearance())
    }

    private fun levelFor(board: BoardSize, side: ExitSide): LevelDefinition {
        val position = board.rows / 2
        val orientation = when (side) {
            ExitSide.LEFT, ExitSide.RIGHT -> Orientation.HORIZONTAL
            ExitSide.TOP, ExitSide.BOTTOM -> Orientation.VERTICAL
        }
        val target = when (orientation) {
            Orientation.HORIZONTAL -> Vehicle("target", orientation, 2, position, 1)
            Orientation.VERTICAL -> Vehicle("target", orientation, 2, 1, position)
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
}
