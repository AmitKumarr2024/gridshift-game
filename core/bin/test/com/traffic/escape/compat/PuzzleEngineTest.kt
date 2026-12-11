package com.traffic.escape.compat

import com.traffic.escape.compat.engine.BoardValidator
import com.traffic.escape.compat.engine.MoveCounter
import com.traffic.escape.compat.engine.MoveResult
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Move
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.solver.BfsSolver
import com.traffic.escape.compat.solver.DifficultyCategory
import com.traffic.escape.compat.solver.LevelDifficultyAnalyzer
import com.traffic.escape.compat.solver.SolverResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PuzzleEngineTest {
    @Test
    fun `initial placement is valid`() {
        assertTrue(BoardValidator.validate(initialLevel()).isValid)
    }

    @Test
    fun `out of bounds vehicle is rejected`() {
        val level = initialLevel().copy(
            vehicles = listOf(initialLevel().vehicles[0].copy(column = 5), initialLevel().vehicles[1])
        )
        assertTrue(BoardValidator.validate(level).errors.any { "outside the board" in it })
    }

    @Test
    fun `overlapping vehicles are rejected`() {
        val level = initialLevel().copy(
            vehicles = listOf(initialLevel().vehicles[0], initialLevel().vehicles[1].copy(column = 1))
        )
        assertTrue(BoardValidator.validate(level).errors.any { "overlap" in it })
    }

    @Test
    fun `invalid target orientation is rejected`() {
        val level = initialLevel().copy(
            vehicles = initialLevel().vehicles.map {
                if (it.id == "target") it.copy(orientation = Orientation.VERTICAL) else it
            }
        )
        assertTrue(BoardValidator.validate(level).errors.any { "matching its orientation" in it })
    }

    @Test
    fun `target not aligned with exit is rejected`() {
        val level = initialLevel().copy(exits = listOf(Exit(ExitSide.RIGHT, 3)))
        assertTrue(BoardValidator.validate(level).errors.any { "align with an exit" in it })
    }

    @Test
    fun `configured square board sizes validate and BFS solves using their dimensions`() {
        listOf(6, 8, 10, 12).forEach { size ->
            val level = initialLevel(size)
            assertTrue(BoardValidator.validate(level).isValid, "Expected ${size}x$size to validate.")
            val engine = PuzzleEngine(level)
            assertEquals(4, engine.occupiedCells(engine.initialState).size)

            val solved = assertIs<SolverResult.Solved>(BfsSolver().solve(level))
            assertEquals(2, solved.solution.size, "Expected a two-slide solution on ${size}x$size.")
            assertTrue(solved.solution.last().escapes)
            assertEquals(2, LevelDifficultyAnalyzer().analyze(level).shortestSolutionMoves)
        }
    }

    @Test
    fun `rectangular board validates and BFS solves with all four exits present`() {
        val level = rectangularLevel()
        assertTrue(BoardValidator.validate(level).isValid)
        val engine = PuzzleEngine(level)
        assertEquals(12, engine.occupiedCells(engine.initialState).size)
        val solved = assertIs<SolverResult.Solved>(BfsSolver().solve(level))
        assertEquals(2, solved.solution.size)
        assertEquals("blocker", solved.solution.first().vehicleId)
        assertTrue(solved.solution.first().deltaCells != 0)
        assertEquals(Move("target", 8, escapes = true), solved.solution.last())
        assertTrue(solved.solution.last().escapes)
        val afterBlockerSlide = assertIs<MoveResult.Success>(
            engine.applyMove(engine.initialState, solved.solution.first())
        )
        assertTrue(engine.canTargetEscape(afterBlockerSlide.state))
        assertEquals(2, LevelDifficultyAnalyzer().analyze(level).shortestSolutionMoves)
    }

    @Test
    fun `rectangular exit indexes are validated against their respective dimensions`() {
        val level = rectangularLevel()
        assertTrue(
            BoardValidator.validate(initialLevel().copy(exits = emptyList())).errors.any { "at least one exit" in it }
        )
        val invalidRowExit = level.copy(exits = listOf(Exit(ExitSide.LEFT, level.board.rows)))
        assertTrue(BoardValidator.validate(invalidRowExit).errors.any { "position is outside" in it })
        val invalidColumnExit = level.copy(exits = listOf(Exit(ExitSide.TOP, level.board.columns)))
        assertTrue(BoardValidator.validate(invalidColumnExit).errors.any { "position is outside" in it })
    }

    @Test
    fun `target escapes through each matching exit direction`() {
        ExitSide.entries.forEach { side ->
            val level = exitLevel(side)
            val engine = PuzzleEngine(level)
            val escapeMove = engine.targetEscapeMoves(engine.initialState).single()
            val expectedDelta = when (side) {
                ExitSide.LEFT, ExitSide.TOP -> -4
                ExitSide.RIGHT, ExitSide.BOTTOM -> 4
            }
            assertEquals(expectedDelta, escapeMove.deltaCells)

            val escaped = assertIs<MoveResult.Success>(engine.applyMove(engine.initialState, escapeMove))
            assertTrue(escaped.state.targetEscaped)
        }
    }

    @Test
    fun `target escape is blocked by a vehicle at every exit side`() {
        ExitSide.entries.forEach { side ->
            val open = exitLevel(side)
            val blocker = when (side) {
                ExitSide.LEFT -> Vehicle("blocker", Orientation.HORIZONTAL, 2, 3, 0)
                ExitSide.RIGHT -> Vehicle("blocker", Orientation.HORIZONTAL, 2, 3, 6)
                ExitSide.TOP -> Vehicle("blocker", Orientation.VERTICAL, 2, 0, 3)
                ExitSide.BOTTOM -> Vehicle("blocker", Orientation.VERTICAL, 2, 6, 3)
            }
            val level = open.copy(vehicles = open.vehicles + blocker)
            val engine = PuzzleEngine(level)
            assertTrue(engine.targetEscapeMoves(engine.initialState).isEmpty(), "$side exit should be obstructed.")
        }
    }

    @Test
    fun `target cannot align with an exit on the wrong axis`() {
        val level = initialLevel().copy(exits = listOf(Exit(ExitSide.TOP, 0)))
        assertTrue(BoardValidator.validate(level).errors.any { "align with an exit" in it })
    }

    @Test
    fun `invalid escape direction and distance are rejected`() {
        val level = exitLevel(ExitSide.LEFT)
        val engine = PuzzleEngine(level)
        assertIs<MoveResult.Failure>(
            engine.applyMove(engine.initialState, Move("target", 4, escapes = true))
        )
        assertIs<MoveResult.Failure>(
            engine.applyMove(engine.initialState, Move("target", -3, escapes = true))
        )
    }

    @Test
    fun `horizontal and vertical vehicles move in both directions`() {
        val engine = PuzzleEngine(openLevel())
        val state = engine.initialState
        assertIs<MoveResult.Success>(engine.applyMove(state, Move("horizontal", 2)))
        assertIs<MoveResult.Success>(engine.applyMove(state, Move("horizontal", -1)))
        assertIs<MoveResult.Success>(engine.applyMove(state, Move("vertical", 1)))
        assertIs<MoveResult.Success>(engine.applyMove(state, Move("vertical", -2)))
    }

    @Test
    fun `movement distance stops at blockers and board boundary`() {
        val engine = PuzzleEngine(initialLevel())
        assertEquals(1, engine.maxMovementDistance(engine.initialState, "target", 1))
        assertEquals(0, engine.maxMovementDistance(engine.initialState, "target", -1))
        assertEquals(2, engine.maxMovementDistance(engine.initialState, "blocker", 1))
    }

    @Test
    fun `blocked movement is rejected without changing state`() {
        val engine = PuzzleEngine(initialLevel())
        val original = engine.initialState
        val result = engine.applyMove(original, Move("target", 2))
        assertIs<MoveResult.Failure>(result)
        assertEquals(listOf(Position(2, 3), Position(2, 0)), original.positions)
    }

    @Test
    fun `no-op movement is rejected`() {
        val engine = PuzzleEngine(initialLevel())
        assertIs<MoveResult.Failure>(engine.applyMove(engine.initialState, Move("target", 0)))
    }

    @Test
    fun `invalid vehicle identifier is rejected`() {
        val engine = PuzzleEngine(initialLevel())
        assertIs<MoveResult.Failure>(engine.applyMove(engine.initialState, Move("missing", 1)))
    }

    @Test
    fun `move counter counts a multi-cell slide once`() {
        val engine = PuzzleEngine(initialLevel())
        val result = engine.applyMove(engine.initialState, Move("blocker", 2))
        val counter = MoveCounter()
        assertEquals(1, counter.record(result))
    }

    @Test
    fun `move counter does not count no-op or invalid drags`() {
        val engine = PuzzleEngine(initialLevel())
        val counter = MoveCounter()
        assertEquals(0, counter.record(engine.applyMove(engine.initialState, Move("target", 0))))
        assertEquals(0, counter.record(engine.applyMove(engine.initialState, Move("target", 2))))
    }

    @Test
    fun `partially blocked slide records once when applied to last legal cell`() {
        val engine = PuzzleEngine(initialLevel())
        val distance = engine.maxMovementDistance(engine.initialState, "target", 1)
        val result = engine.applyMove(engine.initialState, Move("target", distance))
        val counter = MoveCounter()
        assertIs<MoveResult.Success>(result)
        assertEquals(1, counter.record(result))
    }

    @Test
    fun `target cannot escape while route is blocked`() {
        val engine = PuzzleEngine(initialLevel())
        assertFalse(engine.canTargetEscape(engine.initialState))
        assertIs<MoveResult.Failure>(
            engine.applyMove(engine.initialState, Move("target", 6, escapes = true))
        )
    }

    @Test
    fun `target escape is terminal and counts as one move`() {
        val engine = PuzzleEngine(initialLevel())
        val blockerMove = engine.applyMove(engine.initialState, Move("blocker", 2)) as MoveResult.Success
        assertTrue(engine.canTargetEscape(blockerMove.state))
        val escape = engine.applyMove(blockerMove.state, Move("target", 6, escapes = true))
        assertIs<MoveResult.Success>(escape)
        assertTrue(escape.state.targetEscaped)
        assertIs<MoveResult.Failure>(engine.applyMove(escape.state, Move("blocker", -1)))
        val counter = MoveCounter()
        counter.record(blockerMove)
        assertEquals(2, counter.record(escape))
    }

    @Test
    fun `BFS returns shortest two-move solution with requested blocker slide`() {
        val result = BfsSolver().solve(initialLevel())
        val solved = assertIs<SolverResult.Solved>(result)
        assertEquals(2, solved.solution.size)
        assertEquals(Move("blocker", 2), solved.solution[0])
        assertEquals(Move("target", 6, escapes = true), solved.solution[1])
    }

    @Test
    fun `BFS solution replays through engine`() {
        val level = initialLevel()
        val solved = assertIs<SolverResult.Solved>(BfsSolver().solve(level))
        val engine = PuzzleEngine(level)
        var state = engine.initialState
        solved.solution.forEach { move ->
            state = assertIs<MoveResult.Success>(engine.applyMove(state, move)).state
        }
        assertTrue(state.targetEscaped)
    }

    @Test
    fun `BFS distinguishes unsolvable level and search limit exhaustion`() {
        val blockedLevel = LevelDefinition(
            id = "blocked",
            title = "Blocked",
            board = BoardSize(6, 6),
            exit = Exit(ExitSide.RIGHT, 2),
            targetVehicleId = "target",
            vehicles = listOf(
                Vehicle("target", Orientation.HORIZONTAL, 2, 2, 0),
                Vehicle("upper-wall", Orientation.VERTICAL, 3, 0, 2),
                Vehicle("lower-wall", Orientation.VERTICAL, 3, 3, 2)
            )
        )
        assertIs<SolverResult.Unsolvable>(BfsSolver().solve(blockedLevel))
        val limited = assertIs<SolverResult.SearchLimitExceeded>(
            BfsSolver(maxStates = 1).solve(initialLevel())
        )
        assertEquals(1, limited.exploredStates)
    }

    @Test
    fun `already escaped state is solved with no additional moves`() {
        val engine = PuzzleEngine(initialLevel())
        val result = BfsSolver().solve(
            initialLevel(),
            engine.initialState.copy(targetEscaped = true)
        )
        val solved = assertIs<SolverResult.Solved>(result)
        assertTrue(solved.solution.isEmpty())
    }

    @Test
    fun `difficulty analyzer reports solution and provisional category`() {
        val report = LevelDifficultyAnalyzer().analyze(initialLevel())
        assertTrue(report.solvable)
        assertEquals(2, report.shortestSolutionMoves)
        assertTrue(report.exploredStates > 0)
        assertTrue(report.generatedMoves > 0)
        assertTrue(report.difficulty != DifficultyCategory.UNKNOWN)
    }

    private fun initialLevel(size: Int = 6) = LevelDefinition(
        id = "level-1",
        title = "Level 1",
        board = BoardSize(size, size),
        exit = Exit(ExitSide.RIGHT, 2),
        targetVehicleId = "target",
        vehicles = listOf(
            Vehicle("target", Orientation.HORIZONTAL, 2, 2, 0),
            Vehicle("blocker", Orientation.VERTICAL, 2, 2, 3)
        )
    )

    private fun rectangularLevel() = LevelDefinition(
        id = "level-1",
        title = "Level 1",
        board = BoardSize(12, 8),
        exits = listOf(
            Exit(ExitSide.LEFT, 0),
            Exit(ExitSide.RIGHT, 5),
            Exit(ExitSide.TOP, 3),
            Exit(ExitSide.BOTTOM, 3)
        ),
        targetVehicleId = "target",
        vehicles = listOf(
            Vehicle("target", Orientation.HORIZONTAL, 2, 5, 0),
            Vehicle("blocker", Orientation.VERTICAL, 3, 4, 3),
            Vehicle("car-a", Orientation.HORIZONTAL, 3, 0, 0),
            Vehicle("car-b", Orientation.VERTICAL, 2, 0, 5),
            Vehicle("car-c", Orientation.HORIZONTAL, 2, 8, 1)
        )
    )

    private fun exitLevel(side: ExitSide): LevelDefinition {
        val target = when (side) {
            ExitSide.LEFT -> Vehicle("target", Orientation.HORIZONTAL, 2, 3, 2)
            ExitSide.RIGHT -> Vehicle("target", Orientation.HORIZONTAL, 2, 3, 4)
            ExitSide.TOP -> Vehicle("target", Orientation.VERTICAL, 2, 2, 3)
            ExitSide.BOTTOM -> Vehicle("target", Orientation.VERTICAL, 2, 4, 3)
        }
        return LevelDefinition(
            id = "exit-${side.name.lowercase()}",
            title = "Exit ${side.name.lowercase()}",
            board = BoardSize(8, 8),
            exit = Exit(side, 3),
            targetVehicleId = target.id,
            vehicles = listOf(target)
        )
    }

    private fun openLevel() = LevelDefinition(
        id = "open",
        title = "Open",
        board = BoardSize(),
        exit = Exit(ExitSide.RIGHT, 2),
        targetVehicleId = "target",
        vehicles = listOf(
            Vehicle("target", Orientation.HORIZONTAL, 2, 2, 0),
            Vehicle("horizontal", Orientation.HORIZONTAL, 2, 0, 1),
            Vehicle("vertical", Orientation.VERTICAL, 2, 2, 5)
        )
    )
}
