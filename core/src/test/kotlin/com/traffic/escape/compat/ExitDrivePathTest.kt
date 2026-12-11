package com.traffic.escape.compat

import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.ExitDrivePath
import com.traffic.escape.compat.ui.ExitDrivePhase
import com.traffic.escape.compat.ui.ExitDriveSequence
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExitDrivePathTest {
    @Test
    fun `all four exits connect to the road loop and leave the screen`() {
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
            val bounds = RoadEnvironmentLayout.loopBounds(layout)
            val expected = when (side) {
                ExitSide.LEFT ->
                    bounds.left to (layout.boardTop - (level.exit.position + 0.5f) * layout.cellSize)
                ExitSide.RIGHT ->
                    bounds.right to (layout.boardTop - (level.exit.position + 0.5f) * layout.cellSize)
                ExitSide.TOP ->
                    (layout.boardLeft + (level.exit.position + 0.5f) * layout.cellSize) to bounds.top
                ExitSide.BOTTOM ->
                    (layout.boardLeft + (level.exit.position + 0.5f) * layout.cellSize) to bounds.bottom
            }
            assertPointEquals(expected, path.gatePoint)
            when (side) {
                ExitSide.LEFT, ExitSide.RIGHT -> assertEquals(expected.first, path.entryPoint.first, 0.01f)
                ExitSide.TOP, ExitSide.BOTTOM -> assertEquals(expected.second, path.entryPoint.second, 0.01f)
            }
            assertPointEquals(path.entryPoint, path.poseAt(path.entryDistance).let { it.x to it.y })
            assertPointEquals(path.loopExitPoint, path.poseAt(path.loopExitDistance).let { it.x to it.y })
            assertEquals(0.95f, path.loopCompletionRatio, 0.001f)
            assertTrue(path.loopDistance > 0f)
            assertTrue(path.fullLoopDistance > path.loopDistance)

            val exitHeading = path.poseAt(path.loopExitDistance).rotationDegrees
            val turnHeading = path.poseAt(path.loopExitDistance + 0.1f).rotationDegrees
            assertAngleEquals(exitHeading, turnHeading, "Departure turn must preserve tangent continuity for $side.")

            val expectedDeparture = when (side) {
                ExitSide.LEFT -> -1f to 0f
                ExitSide.RIGHT -> 1f to 0f
                ExitSide.TOP -> 0f to 1f
                ExitSide.BOTTOM -> 0f to -1f
            }
            assertPointEquals(expectedDeparture, path.departureDirection)
            val routeX = path.destination.first - path.departurePoint.first
            val routeY = path.destination.second - path.departurePoint.second
            assertTrue(
                abs(routeX * path.departureDirection.second - routeY * path.departureDirection.first) < 0.1f,
                "Departure route must follow the selected exit for $side: " +
                    "direction=${path.departureDirection}, destination=${path.destination}, " +
                    "start=${path.departurePoint}."
            )

            val pose = path.poseAt(path.totalDistance)
            val fullDepartureDistance = vehicle.length * layout.cellSize * (1f - 0.075f * 2f) / 2f
            when (side) {
                ExitSide.LEFT -> assertTrue(pose.x < -fullDepartureDistance)
                ExitSide.RIGHT -> assertTrue(pose.x > layout.screenWidth + fullDepartureDistance)
                ExitSide.TOP -> assertTrue(pose.y > layout.screenHeight + fullDepartureDistance)
                ExitSide.BOTTOM -> assertTrue(pose.y < -fullDepartureDistance)
            }
        }
    }

    @Test
    fun `loop supports configured boards in portrait and landscape`() {
        for (size in listOf(6, 8, 10, 12)) {
            for ((width, height) in listOf(400f to 800f, 800f to 400f)) {
                ExitSide.entries.forEach { side ->
                    val level = level(BoardSize(size, size), side)
                    val layout = GameLayout.create(width, height, level.board)
                    val vehicle = level.vehicles.single()
                    val path = ExitDrivePath.create(
                        level,
                        layout,
                        level.exit,
                        vehicle,
                        vehicle.initialPosition()
                    )
                    val sampleCount = maxOf(400, ceil(path.totalDistance / (layout.cellSize * 0.15f)).toInt())
                    val points = (0..sampleCount).map {
                        path.poseAt(path.totalDistance * it / sampleCount)
                    }
                    val jump = points.zipWithNext().mapIndexed { index, (first, second) ->
                        index to kotlin.math.hypot(second.x - first.x, second.y - first.y)
                    }.maxBy { it.second }
                    assertTrue(
                        points.all { it.x.isFinite() && it.y.isFinite() },
                        "Expected finite path for ${size}x$size on ${width}x$height via $side."
                    )
                    assertTrue(
                        jump.second < layout.cellSize * 0.2f,
                        "Path jump ${jump.second} at ${jump.first} for ${size}x$size on ${width}x$height via $side."
                    )
                }
            }
        }
    }

    @Test
    fun `drive sequence completes only after one loop and full departure`() {
        val level = level(BoardSize(6, 6), ExitSide.RIGHT)
        val layout = GameLayout.create(400f, 800f, level.board)
        val vehicle = level.vehicles.single()
        val path = ExitDrivePath.create(level, layout, level.exit, vehicle, vehicle.initialPosition())
        val sequence = ExitDriveSequence(path, speed = layout.cellSize * 4f)

        assertEquals(ExitDrivePhase.PUZZLE_SOLVED, sequence.phase)
        assertFalse(sequence.isComplete)
        sequence.advance(0.2f)
        assertEquals(ExitDrivePhase.PUZZLE_SOLVED, sequence.phase)
        sequence.advance(0.1f)
        assertEquals(ExitDrivePhase.CAR_ENTERING_ROAD, sequence.phase)
        assertFalse(sequence.isComplete)

        val speed = layout.cellSize * 4f
        val entryMotion = (path.entryDistance - sequence.distanceTravelled) / speed + 0.01f
        sequence.advance(entryMotion)
        assertEquals(ExitDrivePhase.CAR_COMPLETING_LOOP, sequence.phase)
        assertFalse(sequence.isComplete)

        sequence.advance(path.loopDistance / speed + 0.01f)
        assertEquals(ExitDrivePhase.CAR_DEPARTING, sequence.phase)
        assertFalse(sequence.isComplete)

        sequence.advance(path.totalDistance / speed + 1f)
        assertEquals(ExitDrivePhase.LEVEL_COMPLETE, sequence.phase)
        assertTrue(sequence.isComplete)
        val finishedDistance = sequence.distanceTravelled
        sequence.advance(5f)
        assertEquals(finishedDistance, sequence.distanceTravelled)
    }

    @Test
    fun `car rotation follows the road tangent smoothly`() {
        ExitSide.entries.forEach { side ->
            val level = level(BoardSize(6, 6), side)
            val layout = GameLayout.create(400f, 800f, level.board)
            val vehicle = level.vehicles.single()
            val path = ExitDrivePath.create(level, layout, level.exit, vehicle, vehicle.initialPosition())
            val entryPose = path.poseAt(path.entryDistance)
            val expectedEntryRotation = when (side) {
                ExitSide.RIGHT -> -180f
                ExitSide.LEFT -> 0f
                ExitSide.TOP -> -90f
                ExitSide.BOTTOM -> 90f
            }
            assertAngleEquals(
                expectedEntryRotation,
                entryPose.rotationDegrees,
                "Unexpected entry tangent for $side."
            )

            val rotations = (0..600).map {
                path.poseAt(path.totalDistance * it / 600f).rotationDegrees
            }
            val rotationJump = rotations.zipWithNext().mapIndexed { index, (first, second) ->
                index to abs(shortestAngleDelta(first, second))
            }.maxBy { it.second }
            assertTrue(
                rotationJump.second < 18f,
                "Car heading jump ${rotationJump.second} at ${rotationJump.first} " +
                    "(${rotations[rotationJump.first]} to ${rotations[rotationJump.first + 1]}) for $side."
            )
        }
    }

    private fun level(board: BoardSize, side: ExitSide): LevelDefinition {
        val position = board.rows / 2
        val vehicle = when (side) {
            ExitSide.LEFT, ExitSide.RIGHT ->
                Vehicle("target", Orientation.HORIZONTAL, 2, position, 1)
            ExitSide.TOP, ExitSide.BOTTOM ->
                Vehicle("target", Orientation.VERTICAL, 2, 1, position)
        }
        return LevelDefinition(
            id = "drive-${side.name.lowercase()}",
            title = "Drive Test",
            board = board,
            exits = listOf(Exit(side, position)),
            targetVehicleId = vehicle.id,
            vehicles = listOf(vehicle)
        )
    }

    private fun assertPointEquals(expected: Pair<Float, Float>, actual: Pair<Float, Float>) {
        assertTrue(abs(expected.first - actual.first) < 0.01f)
        assertTrue(abs(expected.second - actual.second) < 0.01f)
    }

    private fun assertAngleEquals(expected: Float, actual: Float, message: String) {
        assertTrue(abs(shortestAngleDelta(expected, actual)) < 2f, "$message expected=$expected actual=$actual")
    }

    private fun shortestAngleDelta(first: Float, second: Float): Float =
        ((second - first + 540f) % 360f) - 180f
}
