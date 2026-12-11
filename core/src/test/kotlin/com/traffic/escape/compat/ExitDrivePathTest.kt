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
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExitDrivePathTest {
    @Test
    fun `cars leave straight through each edge and disappear beyond the board boundary`() {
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
            val end = path.poseAt(path.totalDistance)
            val start = path.poseAt(0f)

            assertEquals(
                when (side) {
                    ExitSide.LEFT -> layout.boardLeft - vehicle.length * layout.cellSize * 0.425f
                    ExitSide.RIGHT -> layout.boardRight + vehicle.length * layout.cellSize * 0.425f
                    ExitSide.TOP -> layout.boardTop + vehicle.length * layout.cellSize * 0.425f
                    ExitSide.BOTTOM -> layout.boardBottom - vehicle.length * layout.cellSize * 0.425f
                },
                when (side) {
                    ExitSide.LEFT, ExitSide.RIGHT -> end.x
                    ExitSide.TOP, ExitSide.BOTTOM -> end.y
                },
                0.01f
            )
            assertTrue(path.totalDistance < layout.boardWidth + layout.boardHeight)
            assertEquals(start.rotationDegrees, end.rotationDegrees)
            assertEquals(
                when (side) {
                    ExitSide.LEFT, ExitSide.RIGHT -> start.y
                    ExitSide.TOP, ExitSide.BOTTOM -> start.x
                },
                when (side) {
                    ExitSide.LEFT, ExitSide.RIGHT -> end.y
                    ExitSide.TOP, ExitSide.BOTTOM -> end.x
                },
                0.01f
            )
        }
    }

    @Test
    fun `exit sequence begins immediately and finishes at the road boundary`() {
        val level = level(BoardSize(6, 6), ExitSide.RIGHT)
        val layout = GameLayout.create(400f, 800f, level.board)
        val vehicle = level.vehicles.single()
        val path = ExitDrivePath.create(level, layout, level.exit, vehicle, vehicle.initialPosition())
        val sequence = ExitDriveSequence(path, speed = layout.cellSize * 4f)

        assertEquals(ExitDrivePhase.CAR_EXITING, sequence.phase)
        assertFalse(sequence.isComplete)
        sequence.advance(0.1f)
        assertTrue(sequence.distanceTravelled > 0f)
        sequence.advance(path.totalDistance / (layout.cellSize * 4f))
        assertEquals(ExitDrivePhase.LEVEL_COMPLETE, sequence.phase)
        assertTrue(sequence.isComplete)
        val finishedPose = sequence.pose
        sequence.advance(5f)
        assertEquals(finishedPose, sequence.pose)
    }

    @Test
    fun `straight exit animation remains finite for portrait and landscape boards`() {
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
                    val samples = (0..100).map {
                        path.poseAt(path.totalDistance * it / 100f)
                    }
                    assertTrue(samples.all { it.x.isFinite() && it.y.isFinite() })
                    assertTrue(samples.zipWithNext().all { (first, second) ->
                        abs(first.x - second.x) + abs(first.y - second.y) < layout.cellSize * 0.2f
                    })
                }
            }
        }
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
}
