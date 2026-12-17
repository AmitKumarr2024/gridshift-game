package com.traffic.escape.compat

import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.ActiveExitDrive
import com.traffic.escape.compat.ui.DriveCollision
import com.traffic.escape.compat.ui.DrivePose
import com.traffic.escape.compat.ui.ExitDrivePath
import com.traffic.escape.compat.ui.ExitDrivePhase
import com.traffic.escape.compat.ui.ExitDriveSafety
import com.traffic.escape.compat.ui.ExitDriveSequence
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.PedestrianLayout
import com.traffic.escape.compat.ui.RoadNetworkLayout
import com.traffic.escape.compat.ui.TransformedSpriteBounds
import com.traffic.escape.compat.ui.VehicleSpriteLayout
import com.traffic.escape.compat.ui.WorldProjection
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExitDrivePathTest {
    private val perimeterNodeIds = setOf(
        "north", "north-east", "east", "south-east",
        "south", "south-west", "west", "north-west"
    )

    @Test
    fun `vehicle waits at an occupied zebra crossing and resumes after it clears`() {
        val board = BoardSize(8, 8)
        val level = level(board, ExitSide.RIGHT)
        val layout = GameLayout.create(400f, 800f, board)
        val vehicle = level.vehicles.single()
        val path = ExitDrivePath.create(level, layout, level.exit, vehicle, vehicle.initialPosition())
        val crossing = PedestrianLayout.crossingMarkings(level, layout).single()
        val sequence = ExitDriveSequence(path, layout.cellSize * 4f)
        val crossingDistance = (0..10_000)
            .map { path.totalDistance * it / 10_000f }
            .first { crossing.overlapsVehicle(path.poseAt(it), vehicle, layout.cellSize) }
        sequence.advanceToDistance(crossingDistance)
        val drive = ActiveExitDrive(vehicle.id, vehicle, sequence, crossing)
        var crossingOccupied = true
        val waitingDrives = ExitDriveSafety.advance(
            listOf(drive),
            1f / 60f,
            layout.cellSize,
            { _, _ -> crossingOccupied }
        )
        assertEquals(listOf(vehicle.id), waitingDrives.map(ActiveExitDrive::vehicleId))
        assertFalse(sequence.isReturningToParking)
        assertEquals(crossingDistance, sequence.distanceTravelled)

        repeat(10) {
            val stillWaiting = ExitDriveSafety.advance(
                listOf(drive),
                1f / 60f,
                layout.cellSize,
                { _, _ -> crossingOccupied }
            )
            assertEquals(listOf(drive), stillWaiting)
            assertEquals(crossingDistance, sequence.distanceTravelled)
        }

        crossingOccupied = false
        assertTrue(
            ExitDriveSafety.advance(
                listOf(drive),
                1f / 60f,
                layout.cellSize,
                { _, _ -> crossingOccupied }
            ).isEmpty()
        )
        assertTrue(sequence.distanceTravelled > crossingDistance)
        assertFalse(sequence.isReturningToParking)
    }

    @Test
    fun `pedestrians do not affect a vehicle after it clears the zebra crossing`() {
        val board = BoardSize(8, 8)
        val level = level(board, ExitSide.RIGHT)
        val layout = GameLayout.create(400f, 800f, board)
        val vehicle = level.vehicles.single()
        val path = ExitDrivePath.create(level, layout, level.exit, vehicle, vehicle.initialPosition())
        val crossing = PedestrianLayout.crossingMarkings(level, layout).single()
        val sampleStep = path.totalDistance / 10_000f
        val lastCrossingDistance = (0..10_000)
            .map { path.totalDistance * it / 10_000f }
            .last { crossing.overlapsVehicle(path.poseAt(it), vehicle, layout.cellSize) }
        val afterCrossingDistance = lastCrossingDistance + sampleStep * 2f
        assertFalse(
            crossing.overlapsVehicle(
                path.poseAt(afterCrossingDistance),
                vehicle,
                layout.cellSize
            )
        )

        val sequence = ExitDriveSequence(path, layout.cellSize * 4f)
        sequence.advanceToDistance(afterCrossingDistance)
        val drive = ActiveExitDrive(vehicle.id, vehicle, sequence, crossing)
        val impacts = ExitDriveSafety.advance(
            listOf(drive),
            1f / 60f,
            layout.cellSize,
            { _, _ -> true }
        )

        assertTrue(impacts.isEmpty())
        assertFalse(sequence.isReturningToParking)
        assertTrue(sequence.distanceTravelled > afterCrossingDistance)
    }

    @Test
    fun `each parking access reaches the nearest outlet without a perimeter lap`() {
        ExitSide.entries.forEach { side ->
            val level = level(BoardSize(6, 6), side)
            val layout = GameLayout.create(400f, 800f, level.board)
            val vehicle = level.vehicles.single()
            val outletSide = RoadNetworkLayout.outletSide(level.exit, layout)
            val route = RoadNetworkLayout.directSideDepartureRoute(
                level,
                layout,
                level.exit,
                outletSide
            )
            val path = ExitDrivePath.create(
                level,
                layout,
                level.exit,
                vehicle,
                vehicle.initialPosition()
            )
            val direction = direction(outletSide)
            val initialPose = path.poseAt(0f)
            val networkPose = path.poseAt(path.networkDistance)
            val roadPoints = path.roadCenterlinePoints(layout.cellSize * 0.2f)
            val network = RoadNetworkLayout.create(level, layout)
            val perimeterPoints = network.nodes
                .filter { it.id in perimeterNodeIds }
                .map { it.point }

            assertEquals(side, path.exitSide)
            assertTrue(
                route.count { it in perimeterPoints } < perimeterPoints.size,
                "$side route must not complete a perimeter lap."
            )
            assertEquals(path.parkingAccessPoint.first, roadPoints.first().x, 0.01f)
            assertEquals(path.parkingAccessPoint.second, roadPoints.first().y, 0.01f)
            assertEquals(path.networkPoint.first, networkPose.x, layout.cellSize * 0.1f)
            assertEquals(path.networkPoint.second, networkPose.y, layout.cellSize * 0.1f)
            assertEquals(direction.first, path.departureDirection.first, 0.001f)
            assertEquals(direction.second, path.departureDirection.second, 0.001f)
            assertTrue(abs(shortestAngleDelta(expectedRotation(side), initialPose.rotationDegrees)) < 0.1f)
            assertTrue(path.parkingClearDistance > path.parkingAccessDistance)
            assertTrue(path.parkingClearDistance < path.networkDistance)
            assertTrue(path.parkingClearDistance < path.totalDistance)
            assertEquals(
                ExitDrivePhase.ROAD_TRAVEL,
                path.phaseAt((path.parkingClearDistance + path.networkDistance) / 2f)
            )
            assertEquals(path.destination.first, roadPoints.last().x, 0.01f)
            assertEquals(path.destination.second, roadPoints.last().y, 0.01f)

            val sampleCount = (path.totalDistance / (layout.cellSize * 0.05f)).toInt().coerceAtLeast(1000)
            val poses = (0..sampleCount).map { path.poseAt(path.totalDistance * it / sampleCount) }
            assertTrue(poses.zipWithNext().all { (first, second) ->
                abs(second.x - first.x) + abs(second.y - first.y) < layout.cellSize * 0.1f
            }, "$side route must remain continuous through its turns.")
            assertTrue(
                abs(shortestAngleDelta(expectedRotation(outletSide), poses.last().rotationDegrees)) < 0.1f
            )

            val end = path.poseAt(path.totalDistance)
            val spriteFit = VehicleSpriteLayout.fitForVehicle(vehicle, level.targetVehicleId, layout.cellSize)
            assertTrue(
                path.isSpriteOutsideViewport(end, spriteFit.width, spriteFit.height),
                "$side vehicle's complete transformed sprite must clear the viewport."
            )
            assertFalse(
                path.isSpriteOutsideViewport(
                    path.poseAt(path.totalDistance - layout.cellSize * 0.25f),
                    spriteFit.width,
                    spriteFit.height
                ),
                "$side vehicle must remain active while any part of its sprite is visible."
            )
            assertEquals(ExitDrivePhase.CAR_ENTERING_ROAD, path.phaseAt(0f))
            assertEquals(ExitDrivePhase.CAR_DEPARTING, path.phaseAt(path.networkDistance))
            assertEquals(ExitDrivePhase.LEVEL_COMPLETE, path.phaseAt(path.totalDistance))
        }
    }

    @Test
    fun `legacy level can use a direct exit opposite the configured vehicle front`() {
        val board = BoardSize(8, 8)
        val vehicle = Vehicle("target", Orientation.HORIZONTAL, 2, 3, 1, ExitSide.RIGHT)
        val exit = Exit(ExitSide.LEFT, 3)
        val level = LevelDefinition(
            id = "legacy-left-exit",
            title = "Legacy Exit",
            board = board,
            exits = listOf(exit),
            targetVehicleId = vehicle.id,
            vehicles = listOf(vehicle),
            schemaVersion = 2
        )
        val layout = GameLayout.create(400f, 800f, board)

        val path = ExitDrivePath.create(level, layout, exit, vehicle, vehicle.initialPosition())

        assertEquals(ExitSide.LEFT, path.exitSide)
        assertEquals(-1f, path.departureDirection.first)
        assertEquals(0f, path.departureDirection.second)
        assertTrue(path.destination.first < path.networkPoint.first)
    }

    @Test
    fun `side road paths turn smoothly from parking into a connected outlet`() {
        ExitSide.entries.forEach { side ->
            val level = level(BoardSize(8, 8), side)
            val layout = GameLayout.create(400f, 800f, level.board)
            val vehicle = level.vehicles.single()
            val path = ExitDrivePath.create(level, layout, level.exit, vehicle, vehicle.initialPosition())
            val outletSide = RoadNetworkLayout.outletSide(level.exit, layout)
            val sampleCount = (path.totalDistance / (layout.cellSize * 0.02f)).toInt().coerceAtLeast(4000)
            val poses = (0..sampleCount).map { path.poseAt(path.totalDistance * it / sampleCount) }

            assertTrue(poses.all { it.x.isFinite() && it.y.isFinite() && it.rotationDegrees.isFinite() })
            assertTrue(abs(shortestAngleDelta(expectedRotation(side), poses.first().rotationDegrees)) < 0.1f)
            assertTrue(abs(shortestAngleDelta(expectedRotation(outletSide), poses.last().rotationDegrees)) < 0.1f)
            assertTrue(poses.zipWithNext().all { (first, second) ->
                abs(first.x - second.x) + abs(first.y - second.y) < layout.cellSize * 0.1f
            })
            assertTrue(poses.zipWithNext().all { (first, second) ->
                abs(shortestAngleDelta(first.rotationDegrees, second.rotationDegrees)) < 8f
            }, "$side route must steer continuously through its turns.")
        }
    }

    @Test
    fun `HUD-safe departure bends stay continuous and end with the road direction`() {
        ExitSide.entries.forEach { side ->
            val level = level(BoardSize(8, 8), side)
            val layout = GameLayout.create(400f, 800f, level.board)
            val projection = WorldProjection.fit(
                WorldProjection.sceneBounds(layout),
                WorldProjection.safeViewport(layout.screenWidth, layout.screenHeight)
            )
            val vehicle = level.vehicles.single()
            val path = ExitDrivePath.create(
                level,
                layout,
                level.exit,
                vehicle,
                vehicle.initialPosition(),
                projection
            )
            val sampleCount = (path.totalDistance / (layout.cellSize * 0.02f)).toInt().coerceAtLeast(4000)
            val poses = (0..sampleCount).map { path.poseAt(path.totalDistance * it / sampleCount) }
            val angleSteps = poses.zipWithNext().mapIndexed { index, (first, second) ->
                index to abs(shortestAngleDelta(first.rotationDegrees, second.rotationDegrees))
            }
            val largestAngle = angleSteps.maxByOrNull { it.second }
            val largestAngleStep = largestAngle?.second ?: 0f
            val angleIndex = largestAngle?.first ?: 0
            val spriteFit = VehicleSpriteLayout.fitForVehicle(vehicle, level.targetVehicleId, layout.cellSize)
            val expectedDepartureRotation = Math.toDegrees(
                atan2(
                    path.departureDirection.second.toDouble(),
                    path.departureDirection.first.toDouble()
                )
            ).toFloat() - 90f

            assertTrue(
                largestAngleStep < 8f,
                "$side route has a discontinuous turn ($largestAngleStep degrees at $angleIndex: " +
                    "${poses.subList((angleIndex - 2).coerceAtLeast(0), (angleIndex + 4).coerceAtMost(poses.size))})."
            )
            assertTrue(
                abs(shortestAngleDelta(expectedDepartureRotation, poses.last().rotationDegrees)) < 0.1f
            )
            assertTrue(
                path.isSpriteOutsideViewport(
                    path.poseAt(path.totalDistance),
                    spriteFit.width,
                    spriteFit.height,
                    projection
                ),
                "$side vehicle must fully clear the projected viewport."
            )
        }
    }

    @Test
    fun `rotated sprite bounds prevent removal while a transformed corner remains visible`() {
        val width = 120f
        val height = 48f
        val rotation = 90f
        val halfExtentX = height / 2f

        val partiallyVisible = TransformedSpriteBounds.calculate(
            DrivePose(-halfExtentX + 1f, 200f, rotation),
            width,
            height
        )
        val fullyOutside = TransformedSpriteBounds.calculate(
            DrivePose(-halfExtentX, 200f, rotation),
            width,
            height
        )

        assertFalse(partiallyVisible.isOutside(400f, 800f))
        assertTrue(fullyOutside.isOutside(400f, 800f))
    }

    @Test
    fun `exit sequence accelerates smoothly and completes only after offscreen departure`() {
        val level = level(BoardSize(6, 6), ExitSide.RIGHT)
        val layout = GameLayout.create(400f, 800f, level.board)
        val vehicle = level.vehicles.single()
        val path = ExitDrivePath.create(level, layout, level.exit, vehicle, vehicle.initialPosition())
        val sequence = ExitDriveSequence(path, speed = layout.cellSize * 4f)

        assertEquals(ExitDrivePhase.CAR_ENTERING_ROAD, sequence.phase)
        assertFalse(sequence.hasLeftParking)
        assertFalse(sequence.isComplete)
        assertEquals(0f, sequence.currentSpeed)
        sequence.advance(0.1f)
        val firstStepDistance = sequence.distanceTravelled
        assertTrue(firstStepDistance > 0f)
        assertEquals(layout.cellSize * 4f * 2f * 0.1f, sequence.currentSpeed, 0.01f)
        assertFalse(sequence.isComplete)
        sequence.advance(0.1f)
        assertTrue(sequence.distanceTravelled - firstStepDistance > firstStepDistance)
        assertEquals(layout.cellSize * 4f * 2f * 0.2f, sequence.currentSpeed, 0.01f)

        sequence.advance(0.5f)
        assertEquals(layout.cellSize * 4f, sequence.currentSpeed, 0.01f)
        sequence.advance(100f)
        assertEquals(ExitDrivePhase.LEVEL_COMPLETE, sequence.phase)
        assertTrue(sequence.hasLeftParking)
        assertTrue(sequence.isComplete)
        assertEquals(0f, sequence.currentSpeed)
        val finishedPose = sequence.pose
        sequence.advance(5f)
        assertEquals(finishedPose, sequence.pose)
    }

    @Test
    fun `moving vehicle boxes cannot overlap while parallel traffic may pass side by side`() {
        val vehicle = Vehicle("car", Orientation.HORIZONTAL, 2, 0, 0, ExitSide.RIGHT)
        val sameLane = Vehicle("same-lane", Orientation.HORIZONTAL, 2, 0, 0, ExitSide.RIGHT)
        val parallel = Vehicle("parallel", Orientation.HORIZONTAL, 2, 0, 0, ExitSide.RIGHT)

        assertTrue(
            DriveCollision.overlaps(
                DrivePose(100f, 100f, -90f),
                vehicle,
                DrivePose(100f, 100f, -90f),
                sameLane,
                40f
            )
        )
        assertFalse(
            DriveCollision.overlaps(
                DrivePose(100f, 100f, -90f),
                vehicle,
                DrivePose(100f, 140f, -90f),
                parallel,
                40f
            )
        )
    }

    @Test
    fun `vehicles taking separate nearest outlets exit without collisions`() {
        val board = BoardSize(12, 8)
        val exits = listOf(
            Exit(ExitSide.BOTTOM, 1),
            Exit(ExitSide.BOTTOM, 5),
            Exit(ExitSide.BOTTOM, 9)
        )
        val vehicles = listOf(
            Vehicle("bottom-left", Orientation.VERTICAL, 3, 9, 1, ExitSide.BOTTOM),
            Vehicle("bottom-middle", Orientation.VERTICAL, 3, 9, 5, ExitSide.BOTTOM),
            Vehicle("bottom-right", Orientation.VERTICAL, 3, 9, 9, ExitSide.BOTTOM)
        )
        val level = LevelDefinition(
            id = "shared-bottom-exit",
            title = "Shared Bottom Exit",
            board = board,
            exits = exits,
            targetVehicleId = vehicles.last().id,
            vehicles = vehicles,
            schemaVersion = 3
        )
        val layout = GameLayout.create(720f, 1600f, board)
        val drives = vehicles.mapIndexed { index, vehicle ->
            ActiveExitDrive(
                vehicle.id,
                vehicle,
                ExitDriveSequence(
                    ExitDrivePath.create(
                        level,
                        layout,
                        exits[index],
                        vehicle,
                        vehicle.initialPosition()
                    ),
                    layout.cellSize * 10f
                )
            )
        }
        val queueLeader = drives.minBy { it.sequence.path.queueDistanceToNetwork }

        for (frame in 0 until 20_000) {
            if (drives.all { it.sequence.isComplete }) break
            ExitDriveSafety.advance(drives, 1f / 60f, layout.cellSize)
            if (frame == 0) {
                assertTrue(queueLeader.sequence.distanceTravelled > 0f)
            }
            for (first in drives.indices) {
                for (second in first + 1 until drives.size) {
                    if (!drives[first].sequence.isComplete && !drives[second].sequence.isComplete) {
                        assertFalse(
                            DriveCollision.overlaps(
                                drives[first].sequence.pose,
                                drives[first].vehicle,
                                drives[second].sequence.pose,
                                drives[second].vehicle,
                                layout.cellSize
                            )
                        )
                    }
                }
            }
        }

        assertTrue(
            drives.all { it.sequence.isComplete },
            drives.joinToString { "${it.vehicleId}=${it.sequence.distanceTravelled}/${it.sequence.path.totalDistance},queue=${it.sequence.path.queueDistanceToNetwork}" } +
                "; corridor=${drives[0].sequence.path.sharedCorridor(drives[1].sequence.path, layout.cellSize)}"
        )
    }

    @Test
    fun `vehicles merging from adjacent exits reserve the shared departure corridor`() {
        val board = BoardSize(12, 8)
        val vehicles = listOf(
            Vehicle("bottom-left", Orientation.VERTICAL, 3, 9, 0, ExitSide.BOTTOM),
            Vehicle("bottom-next", Orientation.VERTICAL, 3, 9, 1, ExitSide.BOTTOM)
        )
        val exits = listOf(Exit(ExitSide.BOTTOM, 0), Exit(ExitSide.BOTTOM, 1))
        val level = LevelDefinition(
            id = "shared-departure-corridor",
            title = "Shared Departure Corridor",
            board = board,
            exits = exits,
            targetVehicleId = vehicles.first().id,
            vehicles = vehicles,
            schemaVersion = 3
        )
        val layout = GameLayout.create(720f, 1600f, board)
        val projection = WorldProjection.fit(
            WorldProjection.sceneBounds(layout),
            WorldProjection.safeViewport(layout.screenWidth, layout.screenHeight)
        )
        val drives = vehicles.mapIndexed { index, vehicle ->
            ActiveExitDrive(
                vehicle.id,
                vehicle,
                ExitDriveSequence(
                    ExitDrivePath.create(
                        level,
                        layout,
                        exits[index],
                        vehicle,
                        vehicle.initialPosition(),
                        projection
                    ),
                    layout.cellSize * 10f
                )
            )
        }

        assertTrue(
            drives[0].sequence.path.sharesDepartureCorridor(
                drives[1].sequence.path,
                layout.cellSize
            )
        )
        val queueLeader = drives.minBy { it.sequence.path.queueDistanceToNetwork }
        val follower = drives.single { it !== queueLeader }

        for (frame in 0 until 20_000) {
            if (drives.all { it.sequence.isComplete }) break
            ExitDriveSafety.advance(drives, 1f / 60f, layout.cellSize)
            if (frame == 0) {
                assertTrue(queueLeader.sequence.distanceTravelled > 0f)
                val shared = requireNotNull(
                    follower.sequence.path.sharedCorridor(
                        queueLeader.sequence.path,
                        layout.cellSize
                    )
                )
                assertTrue(follower.sequence.distanceTravelled < shared.thisStartDistance)
            }
            if (drives.none { it.sequence.isComplete }) {
                assertFalse(
                    DriveCollision.overlaps(
                        drives[0].sequence.pose,
                        drives[0].vehicle,
                        drives[1].sequence.pose,
                        drives[1].vehicle,
                        layout.cellSize
                    ),
                    "Collision at frame $frame: ${drives[0].sequence.pose}/${drives[1].sequence.pose}; " +
                        "distances=${drives[0].sequence.distanceTravelled},${drives[1].sequence.distanceTravelled}; " +
                        "corridor=${drives[0].sequence.path.sharedCorridor(drives[1].sequence.path, layout.cellSize)}."
                )
            }
        }

        assertTrue(
            drives.all { it.sequence.isComplete },
            drives.joinToString {
                "${it.vehicleId}=${it.sequence.distanceTravelled}/${it.sequence.path.totalDistance}," +
                    "queue=${it.sequence.path.queueDistanceToNetwork}"
            } +
                "; corridor=${drives[0].sequence.path.sharedCorridor(drives[1].sequence.path, layout.cellSize)}"
        )
    }

    @Test
    fun `separate lanes on the same edge depart concurrently`() {
        val board = BoardSize(12, 8)
        val vehicles = listOf(
            Vehicle("bottom-left", Orientation.VERTICAL, 3, 9, 0, ExitSide.BOTTOM),
            Vehicle("bottom-right", Orientation.VERTICAL, 3, 9, 9, ExitSide.BOTTOM)
        )
        val exits = listOf(Exit(ExitSide.BOTTOM, 0), Exit(ExitSide.BOTTOM, 9))
        val level = LevelDefinition(
            id = "independent-same-edge-exits",
            title = "Independent Same-edge Exits",
            board = board,
            exits = exits,
            targetVehicleId = vehicles.first().id,
            vehicles = vehicles,
            schemaVersion = 3
        )
        val layout = GameLayout.create(720f, 1600f, board)
        val drives = vehicles.mapIndexed { index, vehicle ->
            ActiveExitDrive(
                vehicle.id,
                vehicle,
                ExitDriveSequence(
                    ExitDrivePath.create(
                        level,
                        layout,
                        exits[index],
                        vehicle,
                        vehicle.initialPosition()
                    ),
                    layout.cellSize * 10f
                )
            )
        }

        repeat(30) {
            ExitDriveSafety.advance(drives, 1f / 60f, layout.cellSize)
        }

        assertTrue(drives.all { it.sequence.distanceTravelled > 0f })
    }

    @Test
    fun `independent direct exits advance concurrently without car overlaps`() {
        val board = BoardSize(8, 8)
        val rightCar = Vehicle("right", Orientation.HORIZONTAL, 3, 1, 0, ExitSide.RIGHT)
        val bottomCar = Vehicle("bottom", Orientation.VERTICAL, 2, 6, 6, ExitSide.BOTTOM)
        val level = LevelDefinition(
            id = "independent-direct-drives",
            title = "Independent Direct Drives",
            board = board,
            exits = listOf(Exit(ExitSide.RIGHT, 1), Exit(ExitSide.BOTTOM, 6)),
            targetVehicleId = rightCar.id,
            vehicles = listOf(rightCar, bottomCar),
            schemaVersion = 3
        )
        val layout = GameLayout.create(400f, 800f, board)
        val drives = listOf(
            ActiveExitDrive(
                rightCar.id,
                rightCar,
                ExitDriveSequence(
                    ExitDrivePath.create(level, layout, level.exits[0], rightCar, rightCar.initialPosition()),
                    layout.cellSize * 4f
                )
            ),
            ActiveExitDrive(
                bottomCar.id,
                bottomCar,
                ExitDriveSequence(
                    ExitDrivePath.create(level, layout, level.exits[1], bottomCar, bottomCar.initialPosition()),
                    layout.cellSize * 4f
                )
            )
        )

        repeat(20_000) { frame ->
            if (drives.all { drive -> drive.sequence.isComplete }) return@repeat
            ExitDriveSafety.advance(drives, 1f / 60f, layout.cellSize)
            if (drives.none { it.sequence.isComplete }) {
                assertFalse(
                    DriveCollision.overlaps(
                        drives[0].sequence.pose,
                        rightCar,
                        drives[1].sequence.pose,
                        bottomCar,
                        layout.cellSize
                    ),
                    "Collision at frame $frame: ${drives[0].sequence.pose} / ${drives[1].sequence.pose}; " +
                        "distances=${drives[0].sequence.distanceTravelled},${drives[1].sequence.distanceTravelled}; " +
                        "queues=${drives[0].sequence.path.queueDistanceToNetwork},${drives[1].sequence.path.queueDistanceToNetwork}; " +
                        "corridor=${drives[0].sequence.path.sharedCorridor(drives[1].sequence.path, layout.cellSize)}."
                )
            }
        }

        assertTrue(drives.all { it.sequence.isComplete })
    }

    private fun level(board: BoardSize, side: ExitSide): LevelDefinition {
        val position = board.rows / 2
        val vehicle = when (side) {
            ExitSide.LEFT -> Vehicle("target", Orientation.HORIZONTAL, 2, position, 1, ExitSide.LEFT)
            ExitSide.RIGHT -> Vehicle("target", Orientation.HORIZONTAL, 2, position, 1, ExitSide.RIGHT)
            ExitSide.TOP -> Vehicle("target", Orientation.VERTICAL, 2, 1, position, ExitSide.TOP)
            ExitSide.BOTTOM -> Vehicle("target", Orientation.VERTICAL, 2, 1, position, ExitSide.BOTTOM)
        }
        return LevelDefinition(
            id = "drive-${side.name.lowercase()}",
            title = "Drive Test",
            board = board,
            exits = listOf(Exit(side, position)),
            targetVehicleId = vehicle.id,
            vehicles = listOf(vehicle),
            schemaVersion = 3,
            optimalMoveCount = 1
        )
    }

    private fun direction(side: ExitSide): Pair<Float, Float> = when (side) {
        ExitSide.LEFT -> -1f to 0f
        ExitSide.RIGHT -> 1f to 0f
        ExitSide.TOP -> 0f to 1f
        ExitSide.BOTTOM -> 0f to -1f
    }

    private fun expectedRotation(side: ExitSide): Float = when (side) {
        ExitSide.LEFT -> 90f
        ExitSide.RIGHT -> -90f
        ExitSide.TOP -> 0f
        ExitSide.BOTTOM -> 180f
    }

    private fun shortestAngleDelta(from: Float, to: Float): Float {
        val difference = (to - from) % 360f
        return when {
            difference > 180f -> difference - 360f
            difference < -180f -> difference + 360f
            else -> difference
        }
    }
}
