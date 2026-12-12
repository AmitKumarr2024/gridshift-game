package com.traffic.escape.compat

import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.DriveCollision
import com.traffic.escape.compat.ui.DrivePose
import com.traffic.escape.compat.ui.ActiveExitDrive
import com.traffic.escape.compat.ui.ExitDrivePath
import com.traffic.escape.compat.ui.ExitDrivePhase
import com.traffic.escape.compat.ui.ExitDriveSafety
import com.traffic.escape.compat.ui.ExitDriveSequence
import com.traffic.escape.compat.ui.GameLayout
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExitDrivePathTest {
    @Test
    fun `cars follow the connected loop and depart completely beyond every screen edge`() {
        ExitSide.entries.forEach { side ->
            val level = level(BoardSize(6, 6), side)
            val layout = GameLayout.create(400f, 800f, level.board)
            val vehicle = level.vehicles.single()
            val path = ExitDrivePath.create(
                level,
                layout,
                level.exits.single(),
                vehicle,
                vehicle.initialPosition()
            )

            assertTrue(path.parkingClearDistance <= path.entryDistance)
            assertFalse(
                DriveCollision.overlapsRectangle(
                    path.poseAt(path.parkingClearDistance),
                    vehicle,
                    layout.cellSize,
                    layout.boardLeft,
                    layout.boardBottom,
                    layout.boardRight,
                    layout.boardTop
                )
            )
            assertEquals(1f, path.loopCompletionRatio, 0.0001f)
            assertTrue(path.loopDistance > layout.cellSize * 6f)
            assertEquals(path.fullLoopDistance, path.loopDistance, 0.01f)
            assertEquals(path.entryPoint.first, path.poseAt(path.entryDistance).x, 0.01f)
            assertEquals(path.entryPoint.second, path.poseAt(path.entryDistance).y, 0.01f)
            assertEquals(path.loopExitPoint.first, path.poseAt(path.loopExitDistance).x, 0.01f)
            assertEquals(path.loopExitPoint.second, path.poseAt(path.loopExitDistance).y, 0.01f)
            assertEquals(path.entryPoint.first, path.loopExitPoint.first, 0.01f)
            assertEquals(path.entryPoint.second, path.loopExitPoint.second, 0.01f)
            val departureLane = when (side) {
                ExitSide.LEFT, ExitSide.RIGHT -> path.departurePoint.second
                ExitSide.TOP, ExitSide.BOTTOM -> path.departurePoint.first
            }
            val gateLane = when (side) {
                ExitSide.LEFT, ExitSide.RIGHT -> path.gatePoint.second
                ExitSide.TOP, ExitSide.BOTTOM -> path.gatePoint.first
            }
            assertEquals(gateLane, departureLane, 0.01f)

            val end = path.poseAt(path.totalDistance)
            val halfLength = vehicle.length * layout.cellSize * 0.425f
            val beyondScreen = when (side) {
                ExitSide.LEFT -> -end.x - halfLength
                ExitSide.RIGHT -> end.x - layout.screenWidth - halfLength
                ExitSide.TOP -> end.y - layout.screenHeight - halfLength
                ExitSide.BOTTOM -> -end.y - halfLength
            }
            assertTrue(beyondScreen >= layout.cellSize * 0.19f)
            assertEquals(expectedRotation(side), end.rotationDegrees, 0.1f)
            assertEquals(ExitDrivePhase.CAR_ENTERING_ROAD, path.phaseAt(0f))
            assertEquals(ExitDrivePhase.CAR_COMPLETING_LOOP, path.phaseAt(path.entryDistance))
            assertEquals(ExitDrivePhase.CAR_DEPARTING, path.phaseAt(path.loopExitDistance))
            assertEquals(ExitDrivePhase.LEVEL_COMPLETE, path.phaseAt(path.totalDistance))
        }
    }

    @Test
    fun `legacy level can use an exit that differs from the vehicle front`() {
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

        assertEquals(1f, path.loopCompletionRatio, 0.0001f)
        assertEquals(ExitSide.LEFT, path.exitSide)
    }

    @Test
    fun `loop path remains continuous through rounded turns`() {
        ExitSide.entries.forEach { side ->
            val level = level(BoardSize(8, 8), side)
            val layout = GameLayout.create(400f, 800f, level.board)
            val vehicle = level.vehicles.single()
            val path = ExitDrivePath.create(level, layout, level.exit, vehicle, vehicle.initialPosition())
            val poses = (0..4000).map { path.poseAt(path.totalDistance * it / 4000f) }

            assertTrue(poses.all { it.x.isFinite() && it.y.isFinite() && it.rotationDegrees.isFinite() })
            assertTrue(poses.zipWithNext().all { (first, second) ->
                abs(first.x - second.x) + abs(first.y - second.y) < layout.cellSize * 0.1f
            })
            val largestAngleStep = poses.zipWithNext().mapIndexed { index, (first, second) ->
                index to abs(shortestAngleDelta(first.rotationDegrees, second.rotationDegrees))
            }.maxBy { it.second }
            val distanceAtLargestStep = path.totalDistance * largestAngleStep.first / 4000f
            val firstPose = poses[largestAngleStep.first]
            val secondPose = poses[largestAngleStep.first + 1]
            assertTrue(
                largestAngleStep.second < 8f,
                "$side path changed heading by ${largestAngleStep.second} degrees at " +
                    "$distanceAtLargestStep (${path.phaseAt(distanceAtLargestStep)}): " +
                    "$firstPose -> $secondPose."
            )
        }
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
        sequence.advance(0.1f)
        val firstStepDistance = sequence.distanceTravelled
        assertTrue(firstStepDistance > 0f)
        assertFalse(sequence.isComplete)
        sequence.advance(0.1f)
        assertTrue(sequence.distanceTravelled - firstStepDistance > firstStepDistance)

        sequence.advance(path.totalDistance / (layout.cellSize * 4f) * 2f)
        assertEquals(ExitDrivePhase.LEVEL_COMPLETE, sequence.phase)
        assertTrue(sequence.hasLeftParking)
        assertTrue(sequence.isComplete)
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
    fun `independent exit drives advance concurrently without car overlaps`() {
        val board = BoardSize(8, 8)
        val rightCar = Vehicle("right", Orientation.HORIZONTAL, 3, 5, 0, ExitSide.RIGHT)
        val bottomCar = Vehicle("bottom", Orientation.VERTICAL, 2, 1, 6, ExitSide.BOTTOM)
        val level = LevelDefinition(
            id = "concurrent-loop-drives",
            title = "Concurrent Loop Drives",
            board = board,
            exits = listOf(Exit(ExitSide.RIGHT, 5), Exit(ExitSide.BOTTOM, 6)),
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

        repeat(20_000) {
            if (drives.all { drive -> drive.sequence.isComplete }) return@repeat
            ExitDriveSafety.advance(drives, 1f / 60f, layout.cellSize)
            assertFalse(
                DriveCollision.overlaps(
                    drives[0].sequence.pose,
                    rightCar,
                    drives[1].sequence.pose,
                    bottomCar,
                    layout.cellSize
                )
            )
        }

        assertTrue(drives.all { drive -> drive.sequence.isComplete })
    }

    @Test
    fun `same-edge exits queue safely instead of colliding or deadlocking`() {
        val board = BoardSize(12, 8)
        val vehicles = (0 until board.columns).map { column ->
            Vehicle("bottom-$column", Orientation.VERTICAL, 3, 9, column, ExitSide.BOTTOM)
        }
        val level = LevelDefinition(
            id = "bottom-edge-queue",
            title = "Bottom Edge Queue",
            board = board,
            exits = (0 until board.columns).map { Exit(ExitSide.BOTTOM, it) },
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
                        level.exits[index],
                        vehicle,
                        vehicle.initialPosition()
                    ),
                    layout.cellSize * 10f
                )
            )
        }
        val queueLeader = drives.maxBy { it.sequence.path.loopOrder }
        val queueFollowers = drives.filter { it !== queueLeader }
        var queueProgressedAfterLeadCleared = false

        for (frame in 0 until 20_000) {
            if (drives.all { it.sequence.isComplete }) break
            ExitDriveSafety.advance(drives, 1f / 60f, layout.cellSize)
            if (frame == 0) {
                assertTrue(queueLeader.sequence.distanceTravelled > 0f)
                assertTrue(queueFollowers.all { it.sequence.distanceTravelled == 0f })
            }
            if (queueLeader.sequence.hasLeftParking &&
                queueFollowers.any { it.sequence.distanceTravelled > 0f }
            ) {
                queueProgressedAfterLeadCleared = true
            }
            for (first in drives.indices) {
                for (second in first + 1 until drives.size) {
                    if (!drives[first].sequence.isComplete &&
                        !drives[second].sequence.isComplete
                    ) {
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

        assertTrue(queueProgressedAfterLeadCleared, "The same-edge queue did not release a follower.")
        assertTrue(
            drives.all { it.sequence.isComplete },
            drives.joinToString { drive ->
                "${drive.vehicleId}:${drive.sequence.distanceTravelled}/" +
                    "${drive.sequence.path.mergeHoldDistance}/${drive.sequence.path.entryDistance}/" +
                    "${drive.sequence.phase}/${drive.sequence.pose}/" +
                        "blockers=${drives.filter { other -> other != drive &&
                            DriveCollision.overlaps(
                                drive.sequence.previewPose(1f / 60f),
                                drive.vehicle,
                                other.sequence.pose,
                                other.vehicle,
                                layout.cellSize
                            )
                        }.map { it.vehicleId }}" +
                    "order=${drive.sequence.path.loopOrder}"
            }
        )
    }

    @Test
    fun `same-edge queue does not serialize an independent exit`() {
        val board = BoardSize(12, 8)
        val leader = Vehicle("bottom-left", Orientation.VERTICAL, 3, 9, 0, ExitSide.BOTTOM)
        val follower = Vehicle("bottom-next", Orientation.VERTICAL, 3, 9, 1, ExitSide.BOTTOM)
        val independent = Vehicle("right-side", Orientation.HORIZONTAL, 2, 4, 5, ExitSide.RIGHT)
        val exits = listOf(
            Exit(ExitSide.BOTTOM, 0),
            Exit(ExitSide.BOTTOM, 1),
            Exit(ExitSide.RIGHT, 4)
        )
        val level = LevelDefinition(
            id = "independent-exit-queue",
            title = "Independent Exit Queue",
            board = board,
            exits = exits,
            targetVehicleId = leader.id,
            vehicles = listOf(leader, follower, independent),
            schemaVersion = 3
        )
        val layout = GameLayout.create(720f, 1600f, board)
        fun drive(vehicle: Vehicle, exit: Exit) = ActiveExitDrive(
            vehicle.id,
            vehicle,
            ExitDriveSequence(
                ExitDrivePath.create(level, layout, exit, vehicle, vehicle.initialPosition()),
                layout.cellSize * 10f
            )
        )
        val queuedFollower = drive(follower, exits[1])
        val independentDrive = drive(independent, exits[2])
        val queueLeaderDrive = drive(leader, exits[0])
        val drives = listOf(queuedFollower, independentDrive, queueLeaderDrive)

        repeat(30) {
            ExitDriveSafety.advance(drives, 1f / 60f, layout.cellSize)
            assertFalse(
                DriveCollision.overlaps(
                    queueLeaderDrive.sequence.pose,
                    leader,
                    queuedFollower.sequence.pose,
                    follower,
                    layout.cellSize
                )
            )
        }

        assertTrue(queueLeaderDrive.sequence.distanceTravelled > 0f)
        assertEquals(0f, queuedFollower.sequence.distanceTravelled)
        assertTrue(independentDrive.sequence.distanceTravelled > 0f)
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

    private fun expectedRotation(side: ExitSide): Float = when (side) {
        ExitSide.LEFT -> 90f
        ExitSide.RIGHT -> -90f
        ExitSide.TOP -> 0f
        ExitSide.BOTTOM -> -180f
    }

    private fun shortestAngleDelta(from: Float, to: Float): Float {
        val difference = (to - from) % 360f
        return if (difference > 180f) difference - 360f else if (difference < -180f) difference + 360f else difference
    }
}
