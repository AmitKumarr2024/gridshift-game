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
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.ui.PedestrianAnimator
import com.traffic.escape.compat.ui.PedestrianAssetCatalog
import com.traffic.escape.compat.ui.PedestrianDirection
import com.traffic.escape.compat.ui.PedestrianLayout
import com.traffic.escape.compat.ui.PedestrianCrossingMarking
import com.traffic.escape.compat.ui.PedestrianRoute
import com.traffic.escape.compat.ui.PedestrianSystem
import com.traffic.escape.compat.ui.PedestrianVehicleObstacle
import com.traffic.escape.compat.ui.PedestrianWalker
import com.traffic.escape.compat.ui.RoadCenterlinePoint
import com.traffic.escape.compat.ui.RoadDepartureLayout
import com.traffic.escape.compat.ui.RoadNetworkLayout
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import com.traffic.escape.compat.ui.RoadSurfaceGeometry
import com.traffic.escape.compat.ui.WorldProjection
import com.traffic.escape.compat.ui.DriveCollision
import com.traffic.escape.compat.ui.DrivePose
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PedestrianAndTrafficTest {
    @Test
    fun `shared driveway curb flares gently into the perimeter road`() {
        val surface = RoadSurfaceGeometry.connectorSurface(
            RoadCenterlinePoint(10f, 20f),
            RoadCenterlinePoint(10f, 40f),
            startWidth = 8f,
            endWidth = 12f
        )

        assertEquals(8f, kotlin.math.hypot(
            surface.first.x - surface.fourth.x,
            surface.first.y - surface.fourth.y
        ), 0.01f)
        assertEquals(12f, kotlin.math.hypot(
            surface.second.x - surface.third.x,
            surface.second.y - surface.third.y
        ), 0.01f)
    }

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
    fun `pedestrian gait follows distance travelled and stops when blocked`() {
        val route = com.traffic.escape.compat.ui.PedestrianRoute(
            startX = 0f,
            startY = 10f,
            endX = 100f,
            endY = 10f,
            spriteWidth = 20f,
            spriteHeight = 20f
        )
        val slowWalker = PedestrianWalker(route, initialCharacterIndex = 0, speed = 10f)
        val fastWalker = PedestrianWalker(route, initialCharacterIndex = 0, speed = 20f)

        slowWalker.update(0.5f)
        fastWalker.update(0.25f)

        assertEquals(5f, slowWalker.x, 0.001f)
        assertEquals(5f, fastWalker.x, 0.001f)
        assertEquals(slowWalker.frameIndex, fastWalker.frameIndex)
        assertTrue(slowWalker.frameIndex > 0)

        val blockedWalker = PedestrianWalker(route, initialCharacterIndex = 0, speed = 10f)
        blockedWalker.update(1f) { _, _ -> true }
        assertEquals(0f, blockedWalker.x, 0.001f)
        assertEquals(0, blockedWalker.frameIndex)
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
    fun `pedestrian routes stay in the green lane between parking and road`() {
        val screenSizes = listOf(320f to 720f, 400f to 800f, 720f to 1600f)
        for ((width, height) in screenSizes) {
            for (board in listOf(BoardSize(6, 6), BoardSize(8, 12), BoardSize(12, 8), BoardSize(12, 12))) {
                for (side in ExitSide.entries) {
                    val layout = GameLayout.create(width, height, board)
                    val level = levelFor(board, side)
                    val projection = WorldProjection.fit(
                        WorldProjection.sceneBounds(layout),
                        WorldProjection.safeViewport(width, height)
                    )
                    val decorations = CityDecorationLayout.create(level, layout, projection)
                    val routes = PedestrianLayout.create(
                        level,
                        layout,
                        GameUiLayout.create(layout, 1f),
                        decorations,
                        projection
                    )
                    val markings = PedestrianLayout.crossingMarkings(level, layout)
                    assertEquals(1, markings.size)
                    assertEquals(side, markings.single().exit.side)
                    if (routes.isEmpty()) continue
                    assertEquals(1, routes.size)
                    assertEquals(setOf(markings.single().exit), routes.single().crossingExits)
                    val boardBounds = DecorationBounds(
                        layout.boardLeft,
                        layout.boardBottom,
                        layout.boardRight,
                        layout.boardTop
                    )
                    val roadBounds = RoadEnvironmentLayout.perimeterRoadSurfaceBounds(layout)

                    routes.forEach { route ->
                        assertEquals(minOf(layout.cellSize * 0.7f, 64f), route.spriteHeight, 0.001f)
                        assertEquals(
                            route.spriteHeight * PedestrianAssetCatalog.FRAME_WIDTH /
                                PedestrianAssetCatalog.FRAME_HEIGHT,
                            route.spriteWidth,
                            0.001f
                        )
                        assertTrue(route.length > 0f)
                        assertTrue(route.points.size >= 2)
                        assertEquals(route.startX to route.startY, route.points.first())
                        assertEquals(route.endX to route.endY, route.points.last())
                        assertTrue(route.points.zipWithNext().all { (start, end) ->
                            kotlin.math.abs(start.first - end.first) < 0.01f ||
                                kotlin.math.abs(start.second - end.second) < 0.01f
                        })
                        val segmentBounds = route.points.zipWithNext().map { (start, end) ->
                            segmentBounds(start, end, route.spriteWidth, route.spriteHeight)
                        }
                        assertTrue(segmentBounds.all { !it.intersects(boardBounds) })
                        assertTrue(
                            segmentBounds.none { bounds -> roadBounds.any(bounds::intersects) },
                            "Pedestrian route $route enters the perimeter road for ${width}x$height, board=$board, exit=$side."
                        )
                        assertTrue(
                            decorations.filterNot(CityDecorationPlacement::isBackground)
                                .none { placement -> segmentBounds.any { it.intersects(placement.bounds) } }
                        )
                        segmentBounds.forEach { bounds ->
                            val projectedBounds = projection.project(bounds)
                            assertTrue(projectedBounds.left >= 0f && projectedBounds.bottom >= 0f)
                            assertTrue(projectedBounds.right <= width && projectedBounds.top <= height)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `pedestrian layout returns no walkers when every crossing is obstructed`() {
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
    fun `pedestrian routes are deterministic and include every opening on the live board`() {
        val layout = GameLayout.create(400f, 800f, BoardSize(8, 12))
        val level = levelFor(BoardSize(8, 12), ExitSide.RIGHT)
        val decorations = CityDecorationLayout.create(level, layout)
        val ui = GameUiLayout.create(layout, 1f)

        val routes = PedestrianLayout.create(level, layout, ui, decorations)

        assertEquals(level.parkingAccesses.distinct().size, routes.size)
        assertEquals(routes, PedestrianLayout.create(level, layout, ui, decorations))
    }

    @Test
    fun `pedestrians yield only when their crossing occupies a moving vehicle`() {
        val route = com.traffic.escape.compat.ui.PedestrianRoute(
            startX = 0f,
            startY = 50f,
            endX = 100f,
            endY = 50f,
            spriteWidth = 12f,
            spriteHeight = 16f
        )
        val walker = PedestrianWalker(route, initialCharacterIndex = 0, speed = 10f, initialDistance = 50f)
        val system = PedestrianSystem(listOf(walker))
        val vehicle = Vehicle("car", Orientation.HORIZONTAL, 2, 0, 0)

        val nearPose = DrivePose(50f, 50f, 0f)
        assertTrue(system.blocksVehicle(nearPose, vehicle, 30f))
        assertEquals(0, system.warningWalkerIndex(nearPose, vehicle, 30f))
        val approachingPose = DrivePose(50f, 90f, 0f)
        assertTrue(!system.blocksVehicle(approachingPose, vehicle, 30f))
        assertEquals(0, system.warningWalkerIndex(approachingPose, vehicle, 30f))
        assertTrue(!system.blocksVehicle(DrivePose(50f, 100f, 0f), vehicle, 30f))
        assertEquals(null, system.warningWalkerIndex(DrivePose(50f, 100f, 0f), vehicle, 30f))
    }

    @Test
    fun `pedestrian occupancy is scoped to its zebra crossing and clears after walking through`() {
        val exit = Exit(ExitSide.RIGHT, 4)
        val crossing = PedestrianCrossingMarking(
            exit = exit,
            centerX = 50f,
            centerY = 50f,
            tangentX = 1f,
            tangentY = 0f,
            roadWidth = 20f
        )
        val route = PedestrianRoute(
            startX = 0f,
            startY = 50f,
            endX = 100f,
            endY = 50f,
            spriteWidth = 10f,
            spriteHeight = 10f,
            crossingExits = setOf(exit)
        )
        val system = PedestrianSystem(
            listOf(PedestrianWalker(route, initialCharacterIndex = 0, speed = 10f, initialDistance = 50f))
        )

        assertTrue(system.isCrossingOccupied(crossing))
        system.update(2f)
        assertTrue(!system.isCrossingOccupied(crossing))
    }

    @Test
    fun `pedestrian in the parallel sidewalk lane does not block a vehicle`() {
        val cellSize = 100f
        val vehicle = Vehicle("car", Orientation.HORIZONTAL, 2, 0, 0)
        val vehiclePose = DrivePose(50f, 140f, -90f)
        val walker = PedestrianWalker(
            route = com.traffic.escape.compat.ui.PedestrianRoute(
                startX = 0f,
                startY = 51f,
                endX = 100f,
                endY = 51f,
                spriteWidth = 52f,
                spriteHeight = 78f
            ),
            initialCharacterIndex = 0,
            speed = 10f,
            initialDistance = 50f
        )

        assertTrue(!PedestrianSystem(listOf(walker)).blocksVehicle(vehiclePose, vehicle, cellSize))
    }

    @Test
    fun `pedestrian stops before an active vehicle and resumes after it clears`() {
        val route = com.traffic.escape.compat.ui.PedestrianRoute(
            startX = 0f,
            startY = 50f,
            endX = 200f,
            endY = 50f,
            spriteWidth = 12f,
            spriteHeight = 16f
        )
        val walker = PedestrianWalker(route, initialCharacterIndex = 0, speed = 100f, initialDistance = 50f)
        val vehicle = Vehicle("car", Orientation.HORIZONTAL, 2, 0, 0)
        val obstacle = PedestrianVehicleObstacle(DrivePose(100f, 50f, -90f), vehicle, 30f)
        val system = PedestrianSystem(listOf(walker))

        system.update(0.5f, listOf(obstacle))

        assertTrue(walker.x < 69f, "walker x=${walker.x}")
        assertTrue(
            !DriveCollision.overlapsRectangle(
                obstacle.pose,
                vehicle,
                obstacle.cellSize,
                walker.x - route.spriteWidth / 2f,
                walker.y - route.spriteHeight / 2f,
                walker.x + route.spriteWidth / 2f,
                walker.y + route.spriteHeight / 2f
            )
        )

        system.update(1f)
        assertTrue(walker.x > 67f)
    }

    @Test
    fun `nearby warning identifies the closest pedestrian`() {
        val route = com.traffic.escape.compat.ui.PedestrianRoute(
            startX = 0f,
            startY = 50f,
            endX = 100f,
            endY = 50f,
            spriteWidth = 12f,
            spriteHeight = 16f
        )
        val system = PedestrianSystem(
            listOf(
                PedestrianWalker(route, initialCharacterIndex = 0, speed = 10f, initialDistance = 44f),
                PedestrianWalker(route, initialCharacterIndex = 1, speed = 10f, initialDistance = 52f)
            )
        )
        val vehicle = Vehicle("car", Orientation.HORIZONTAL, 2, 0, 0)

        assertEquals(1, system.warningWalkerIndex(DrivePose(50f, 50f, 0f), vehicle, 30f))
    }

    @Test
    fun `crossing markings and walkers cover every parking opening`() {
        val board = BoardSize(8, 8)
        val exits = listOf(
            Exit(ExitSide.LEFT, 3),
            Exit(ExitSide.LEFT, 1),
            Exit(ExitSide.RIGHT, 4),
            Exit(ExitSide.RIGHT, 6),
            Exit(ExitSide.TOP, 2),
            Exit(ExitSide.TOP, 5),
            Exit(ExitSide.BOTTOM, 5),
            Exit(ExitSide.BOTTOM, 1)
        )
        val vehicles = listOf(
            Vehicle("west", Orientation.HORIZONTAL, 2, 3, 0, ExitSide.LEFT),
            Vehicle("east", Orientation.HORIZONTAL, 2, 4, 6, ExitSide.RIGHT),
            Vehicle("north", Orientation.VERTICAL, 2, 0, 2, ExitSide.TOP),
            Vehicle("south", Orientation.VERTICAL, 2, 6, 5, ExitSide.BOTTOM)
        )
        val level = LevelDefinition(
            id = "four-side-pedestrian-test",
            title = "Four-Side Pedestrian Test",
            board = board,
            exits = exits,
            targetVehicleId = vehicles.first().id,
            vehicles = vehicles,
            schemaVersion = 5
        )
        val layout = GameLayout.create(400f, 800f, board)
        val markings = PedestrianLayout.crossingMarkings(level, layout)
        val routes = PedestrianLayout.create(
            level,
            layout,
            GameUiLayout.create(layout, 1f),
            emptyList()
        )

        assertEquals(ExitSide.entries.toSet(), markings.map { it.exit.side }.toSet())
        assertEquals(exits.size, markings.size)
        assertEquals(exits.toSet(), markings.map { it.exit }.toSet())
        val metrics = RoadEnvironmentLayout.roadMetrics(layout)
        val roadSurfaceHalfWidth = metrics.roadWidth / 2f + metrics.curbWidth
        val greenLaneDepth = RoadEnvironmentLayout.roadCenterlineOffset(layout) - roadSurfaceHalfWidth
        val crossingWidth = roadSurfaceHalfWidth * 2f
        val boardBounds = DecorationBounds(layout.boardLeft, layout.boardBottom, layout.boardRight, layout.boardTop)
        markings.forEach { crossing ->
            when (crossing.exit.side) {
                ExitSide.LEFT -> {
                    assertEquals(-1f, crossing.tangentX)
                    assertEquals(0f, crossing.tangentY)
                }
                ExitSide.RIGHT -> {
                    assertEquals(1f, crossing.tangentX)
                    assertEquals(0f, crossing.tangentY)
                }
                ExitSide.TOP -> {
                    assertEquals(0f, crossing.tangentX)
                    assertEquals(1f, crossing.tangentY)
                }
                ExitSide.BOTTOM -> {
                    assertEquals(0f, crossing.tangentX)
                    assertEquals(-1f, crossing.tangentY)
                }
            }
            assertEquals(crossingWidth, crossing.roadWidth, 0.01f)
            assertEquals(greenLaneDepth, crossing.stripeScale, 0.01f)
            val expectedCenter = when (crossing.exit.side) {
                ExitSide.LEFT -> layout.boardLeft - greenLaneDepth / 2f to
                    layout.boardTop - (crossing.exit.position + 0.5f) * layout.cellSize
                ExitSide.RIGHT -> layout.boardRight + greenLaneDepth / 2f to
                    layout.boardTop - (crossing.exit.position + 0.5f) * layout.cellSize
                ExitSide.TOP -> layout.boardLeft + (crossing.exit.position + 0.5f) * layout.cellSize to
                    layout.boardTop + greenLaneDepth / 2f
                ExitSide.BOTTOM -> layout.boardLeft + (crossing.exit.position + 0.5f) * layout.cellSize to
                    layout.boardBottom - greenLaneDepth / 2f
            }
            assertEquals(expectedCenter.first, crossing.centerX, 0.01f)
            assertEquals(expectedCenter.second, crossing.centerY, 0.01f)
            val zebraBounds = RoadSurfaceGeometry.crossingBounds(crossing)
            assertTrue(crossing.centerX in zebraBounds.left..zebraBounds.right)
            assertTrue(crossing.centerY in zebraBounds.bottom..zebraBounds.top)
            assertTrue(!zebraBounds.intersects(boardBounds), "The ${crossing.exit.side} crossing must not enter parking.")
            assertTrue(
                RoadEnvironmentLayout.perimeterRoadSurfaceBounds(layout).none(zebraBounds::intersects),
                "The ${crossing.exit.side} crossing must stay in the green lane, off the perimeter road."
            )
        }
        assertEquals(ExitSide.entries.size, routes.size)
        assertEquals(exits.toSet(), routes.flatMap { it.crossingExits }.toSet())
        routes.forEach { route ->
            val side = route.crossingExits.map { it.side }.distinct().single()
            assertEquals(exits.filter { it.side == side }.toSet(), route.crossingExits)
            assertTrue(route.loops)
            assertEquals(route.points.first(), route.points.last())
            assertTrue(route.points.zipWithNext().all { (start, end) ->
                kotlin.math.abs(start.first - end.first) < 0.01f ||
                    kotlin.math.abs(start.second - end.second) < 0.01f
            })
            assertTrue(!route.bounds.intersects(boardBounds), "Pedestrian entered the parking board: $route")
            route.crossingExits.forEach { exit ->
                val crossing = markings.single { it.exit == exit }
                val crossingSegment = route.points.zipWithNext().firstOrNull { (start, end) ->
                    if (side == ExitSide.LEFT || side == ExitSide.RIGHT) {
                        kotlin.math.abs(start.second - crossing.centerY) < 0.01f &&
                            kotlin.math.abs(end.second - crossing.centerY) < 0.01f &&
                            crossing.centerX in minOf(start.first, end.first)..maxOf(start.first, end.first)
                    } else {
                        kotlin.math.abs(start.first - crossing.centerX) < 0.01f &&
                            kotlin.math.abs(end.first - crossing.centerX) < 0.01f &&
                            crossing.centerY in minOf(start.second, end.second)..maxOf(start.second, end.second)
                    }
                }
                assertTrue(crossingSegment != null, "Walker route misses zebra crossing $exit.")
                val (start, end) = requireNotNull(crossingSegment)
                assertTrue(
                    crossing.overlapsWalker(
                        (start.first + end.first) / 2f,
                        (start.second + end.second) / 2f,
                        route.spriteWidth,
                        route.spriteHeight
                    ),
                    "Walker route must occupy the zebra crossing for $exit."
                )
            }
        }

        val projection = WorldProjection.fit(
            WorldProjection.sceneBounds(layout),
            WorldProjection.safeViewport(layout.screenWidth, layout.screenHeight)
        )
        markings.forEach { crossing ->
            val stripes = RoadSurfaceGeometry.crossingStripes(crossing)
            assertEquals(5, stripes.size)
            stripes.forEach { stripe ->
                val alongX = stripe.second.x - stripe.first.x
                val alongY = stripe.second.y - stripe.first.y
                val acrossX = stripe.fourth.x - stripe.first.x
                val acrossY = stripe.fourth.y - stripe.first.y
                assertEquals(
                    0f,
                    alongX * acrossX + alongY * acrossY,
                    0.001f,
                    "Crosswalk bars must remain perpendicular to the road tangent."
                )
                assertEquals(
                    crossing.roadWidth,
                    kotlin.math.hypot(acrossX, acrossY),
                    0.001f,
                    "Crosswalk bars must span the full road width."
                )
            }
            val centerStripe = stripes[stripes.lastIndex / 2]
            val projectedStripeCenter = projection.project(
                (centerStripe.first.x + centerStripe.second.x +
                    centerStripe.third.x + centerStripe.fourth.x) / 4f,
                (centerStripe.first.y + centerStripe.second.y +
                    centerStripe.third.y + centerStripe.fourth.y) / 4f
            )
            val projectedCrossingCenter = projection.project(crossing.centerX, crossing.centerY)
            assertEquals(projectedCrossingCenter.x, projectedStripeCenter.x, 0.001f)
            assertEquals(projectedCrossingCenter.y, projectedStripeCenter.y, 0.001f)
        }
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

}
