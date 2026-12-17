package com.traffic.escape.compat

import com.traffic.escape.compat.engine.MoveResult
import com.traffic.escape.compat.engine.MoveCounter
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.engine.MovementOutcome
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
import kotlin.test.assertFalse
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
        assertEquals(MovementOutcome.MOVED, completion.outcome)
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
        assertEquals(MovementOutcome.IGNORED, completion.outcome)
        assertEquals(0, counter.moves)
    }

    @Test
    fun `drag follows a bounded fixed step and release commits a legal lane move`() {
        val engine = PuzzleEngine(openLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        assertNull(controller.dragTo(engine.initialState, 1.6f))
        assertTrue(requireNotNull(controller.pose()).column > 0f)
        assertEquals(1f, controller.pose()?.row)
        controller.release()
        val completion = advanceUntilComplete(controller)

        assertEquals(2, completion.move?.deltaCells)
        val applied = engine.applyMove(engine.initialState, requireNotNull(completion.move))
        assertTrue(applied is MoveResult.Success)
        assertEquals(3, applied.state.positions.single().column)
    }

    @Test
    fun `vertical drag follows the finger without changing its column`() {
        val engine = PuzzleEngine(verticalOpenLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        assertNull(controller.dragTo(engine.initialState, 0.75f))
        val pose = requireNotNull(controller.pose())

        assertEquals(1f, pose.column)
        assertEquals(1.75f, pose.row, 0.001f)
        controller.release()
        val completion = advanceUntilComplete(controller)
        assertEquals(1, completion.move?.deltaCells)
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
    fun `blocked vehicle impact identifies the struck car`() {
        val engine = PuzzleEngine(blockedLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        val impact = controller.dragTo(engine.initialState, 1.4f)

        assertNotNull(impact)
        assertEquals(MovementOutcome.BLOCKED, impact.outcome)
        assertEquals("blocker", impact.struckVehicleId)
        assertNull(impact.curbId)
        assertTrue(requireNotNull(controller.pose()).column <= 1f)
    }

    @Test
    fun `repeated blocked drag produces another impact only after contact clears`() {
        val engine = PuzzleEngine(blockedLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        val firstImpact = assertNotNull(controller.dragTo(engine.initialState, 1.4f))
        assertNull(controller.dragTo(engine.initialState, 1.6f))
        assertNull(controller.dragTo(engine.initialState, 1.5f))
        assertNull(controller.dragTo(engine.initialState, 1f))
        val repeatedImpact = assertNotNull(controller.dragTo(engine.initialState, 1.4f))

        assertEquals(firstImpact.struckVehicleId, repeatedImpact.struckVehicleId)
    }

    @Test
    fun `released non-conflicting movements animate simultaneously`() {
        val engine = PuzzleEngine(nonConflictingLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        controller.dragTo(engine.initialState, 1.6f)
        controller.release()
        assertTrue(controller.isMoving("car"))
        assertFalse(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        assertTrue(controller.begin(engine.initialState, "target", maximumSpeedCellsPerSecond = 2f))
        controller.dragTo(engine.initialState, 1f)
        controller.release()
        assertEquals(setOf("car", "target"), controller.movingVehicleIds)

        val completions = mutableListOf<VehicleMotionCompletion>()
        repeat(240) {
            controller.advance(1f / 60f)?.let(completions::add)
        }
        assertEquals(setOf("car", "target"), completions.map { it.vehicleId }.toSet())
        assertTrue(controller.movingVehicleIds.isEmpty())
        var state = engine.initialState
        completions.forEach { completion ->
            state = (engine.applyMove(state, requireNotNull(completion.move)) as MoveResult.Success).state
        }
        assertEquals(2, state.positions[engine.vehicles.indexOfFirst { it.id == "car" }].column)
        assertEquals(1, state.positions[engine.vehicles.indexOfFirst { it.id == "target" }].column)
    }

    @Test
    fun `conflicting in-flight routes block the new drag reservation`() {
        val engine = PuzzleEngine(crossingRoutesLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "target", maximumSpeedCellsPerSecond = 2f))
        controller.dragTo(engine.initialState, 2f)
        controller.release()
        assertTrue(controller.begin(engine.initialState, "vertical", maximumSpeedCellsPerSecond = 2f))

        val impact = controller.dragTo(engine.initialState, 2f)
        assertEquals("target", impact?.struckVehicleId)
        assertEquals(0f, controller.pose("vertical")?.row)
    }

    @Test
    fun `parking boundary impact identifies curb and valid exit drag stays eligible`() {
        val curbEngine = PuzzleEngine(curbLevel())
        val curbController = VehicleMovementController(curbEngine)
        assertTrue(curbController.begin(curbEngine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        val curbImpact = curbController.dragTo(curbEngine.initialState, 1.4f)
        assertEquals("right", curbImpact?.curbId)
        assertTrue(requireNotNull(curbController.pose()).column <= 2f)

        val exitEngine = PuzzleEngine(exitLevel())
        val exitController = VehicleMovementController(exitEngine)
        assertTrue(exitController.begin(exitEngine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        assertNull(exitController.dragTo(exitEngine.initialState, 1.4f))
        exitController.release()
        val completion = advanceUntilComplete(exitController)

        assertTrue(completion.exitRequested)
        assertEquals(MovementOutcome.EXITED, completion.outcome)
        assertEquals(1, completion.move?.deltaCells)
        val moved = exitEngine.applyMove(exitEngine.initialState, requireNotNull(completion.move))
        assertTrue(moved is MoveResult.Success)
        assertTrue(exitEngine.canVehicleExit(moved.state, "car", exitEngine.level.exits.single()))
    }

    @Test
    fun `cancelled drag restores the original board state and permits another pointer`() {
        val engine = PuzzleEngine(openLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        controller.dragTo(engine.initialState, 0.8f)
        assertTrue(requireNotNull(controller.pose()).column > 1f)
        controller.cancelDrag()

        assertNull(controller.pose())
        assertFalse(controller.isDragging)
        assertNull(controller.advance(1f / 60f))
        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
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

    private fun verticalOpenLevel() = LevelDefinition(
        id = "vertical-open-lane",
        title = "Vertical Open Lane",
        board = BoardSize(4, 4),
        exits = listOf(Exit(ExitSide.BOTTOM, 1)),
        targetVehicleId = "car",
        vehicles = listOf(
            Vehicle("car", Orientation.VERTICAL, 2, 1, 1, frontSide = ExitSide.BOTTOM)
        ),
        schemaVersion = 3,
        optimalMoveCount = 1
    )

    private fun nonConflictingLevel() = LevelDefinition(
        id = "parallel-lanes",
        title = "Parallel Lanes",
        board = BoardSize(6, 6),
        exits = listOf(Exit(ExitSide.RIGHT, 2)),
        targetVehicleId = "target",
        vehicles = listOf(
            Vehicle("target", Orientation.HORIZONTAL, 2, 2, 0),
            Vehicle("car", Orientation.HORIZONTAL, 2, 0, 0)
        )
    )

    private fun crossingRoutesLevel() = LevelDefinition(
        id = "crossing-routes",
        title = "Crossing Routes",
        board = BoardSize(6, 6),
        exits = listOf(Exit(ExitSide.RIGHT, 2)),
        targetVehicleId = "target",
        vehicles = listOf(
            Vehicle("target", Orientation.HORIZONTAL, 2, 2, 0),
            Vehicle("vertical", Orientation.VERTICAL, 2, 0, 3)
        )
    )
}
