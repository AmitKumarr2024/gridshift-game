package com.traffic.escape.compat

import com.traffic.escape.compat.engine.MoveResult
import com.traffic.escape.compat.engine.MoveCounter
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.engine.VehicleMotionCompletion
import com.traffic.escape.compat.engine.VehicleMovementController
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VehicleMovementControllerTest {
    @Test
    fun `one-cell in-board drag commits and increments the move counter exactly once`() {
        val engine = PuzzleEngine(openLevel())
        val controller = VehicleMovementController(engine)
        val counter = MoveCounter()

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        assertNull(controller.dragTo(engine.initialState, 0.8f))
        controller.release()
        val completion = advanceUntilComplete(controller)
        val applied = engine.applyMove(engine.initialState, requireNotNull(completion.move))

        assertEquals(1, completion.move?.deltaCells)
        assertTrue(applied is MoveResult.Success)
        assertEquals(1, counter.record(applied))
        assertEquals(1, counter.moves)
        assertNull(controller.advance(1f / 60f))
    }

    @Test
    fun `sub-cell drag that settles at origin does not count as a move`() {
        val engine = PuzzleEngine(openLevel())
        val controller = VehicleMovementController(engine)
        val counter = MoveCounter()

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        assertNull(controller.dragTo(engine.initialState, 0.2f))
        controller.release()
        val completion = advanceUntilComplete(controller)

        assertNull(completion.move)
        assertEquals(0, counter.moves)
    }

    @Test
    fun `drag follows a bounded fixed step and release commits a legal lane move`() {
        val engine = PuzzleEngine(openLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        assertNull(controller.dragTo(engine.initialState, 1.6f))
        controller.advance(0.1f)
        assertTrue(requireNotNull(controller.pose()).column > 0f)
        controller.release()
        val completion = advanceUntilComplete(controller)

        assertEquals(2, completion.move?.deltaCells)
        val applied = engine.applyMove(engine.initialState, requireNotNull(completion.move))
        assertTrue(applied is MoveResult.Success)
        assertEquals(3, applied.state.positions.single().column)
    }

    @Test
    fun `negative drag moves a vehicle backward along its lane`() {
        val engine = PuzzleEngine(openLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        assertNull(controller.dragTo(engine.initialState, -0.8f))
        controller.release()
        val completion = advanceUntilComplete(controller)

        assertEquals(-1, completion.move?.deltaCells)
    }

    @Test
    fun `blocked vehicle impact identifies the struck car without changing collision lives`() {
        val engine = PuzzleEngine(blockedLevel())
        val controller = VehicleMovementController(engine)
        val collisionTracker = com.traffic.escape.compat.engine.CollisionTracker()

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        val impact = controller.dragTo(engine.initialState, 1.4f)

        assertNotNull(impact)
        assertEquals("blocker", impact.struckVehicleId)
        assertNull(impact.curbId)
        assertEquals(0, collisionTracker.collisions)
        assertEquals(3, collisionTracker.livesRemaining)
    }

    @Test
    fun `parking boundary impact identifies curb and valid exit drag stays eligible`() {
        val curbEngine = PuzzleEngine(curbLevel())
        val curbController = VehicleMovementController(curbEngine)
        assertTrue(curbController.begin(curbEngine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        val curbImpact = curbController.dragTo(curbEngine.initialState, 1.4f)
        assertEquals("right", curbImpact?.curbId)

        val exitEngine = PuzzleEngine(exitLevel())
        val exitController = VehicleMovementController(exitEngine)
        assertTrue(exitController.begin(exitEngine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        assertNull(exitController.dragTo(exitEngine.initialState, 1.4f))
        exitController.release()
        val completion = advanceUntilComplete(exitController)

        assertTrue(completion.exitRequested)
        assertEquals(1, completion.move?.deltaCells)
        val moved = exitEngine.applyMove(exitEngine.initialState, requireNotNull(completion.move))
        assertTrue(moved is MoveResult.Success)
        assertTrue(exitEngine.canVehicleExit(moved.state, "car", exitEngine.level.exits.single()))
    }

    private fun advanceUntilComplete(controller: VehicleMovementController): VehicleMotionCompletion {
        repeat(240) {
            controller.advance(1f / 60f)?.let { return it }
        }
        error("Vehicle movement did not settle within the bounded test duration.")
    }

    private fun openLevel() = LevelDefinition(
        id = "open-lane",
        title = "Open Lane",
        board = BoardSize(4, 5),
        exits = listOf(Exit(ExitSide.LEFT, 1)),
        targetVehicleId = "car",
        vehicles = listOf(
            Vehicle("car", Orientation.HORIZONTAL, 2, 1, 1, frontSide = ExitSide.LEFT)
        ),
        schemaVersion = 2
    )

    private fun blockedLevel() = LevelDefinition(
        id = "blocked-lane",
        title = "Blocked Lane",
        board = BoardSize(6, 6),
        exits = listOf(Exit(ExitSide.RIGHT, 2)),
        targetVehicleId = "car",
        vehicles = listOf(
            Vehicle("car", Orientation.HORIZONTAL, 2, 2, 0),
            Vehicle("blocker", Orientation.VERTICAL, 2, 2, 3)
        ),
        schemaVersion = 2
    )

    private fun curbLevel() = LevelDefinition(
        id = "curb-lane",
        title = "Curb Lane",
        board = BoardSize(4, 4),
        exits = listOf(Exit(ExitSide.LEFT, 1)),
        targetVehicleId = "car",
        vehicles = listOf(
            Vehicle("car", Orientation.HORIZONTAL, 2, 1, 1, frontSide = ExitSide.LEFT)
        ),
        schemaVersion = 3,
        optimalMoveCount = 1
    )

    private fun exitLevel() = LevelDefinition(
        id = "exit-lane",
        title = "Exit Lane",
        board = BoardSize(4, 4),
        exits = listOf(Exit(ExitSide.RIGHT, 1)),
        targetVehicleId = "car",
        vehicles = listOf(
            Vehicle("car", Orientation.HORIZONTAL, 2, 1, 1, frontSide = ExitSide.RIGHT)
        ),
        schemaVersion = 3,
        optimalMoveCount = 1
    )
}
