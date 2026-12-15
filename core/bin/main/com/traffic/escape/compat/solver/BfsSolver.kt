package com.traffic.escape.compat.solver

import com.traffic.escape.compat.engine.BoardValidator
import com.traffic.escape.compat.engine.MoveResult
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.model.BoardState
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Move

sealed interface SolverResult {
    val exploredStates: Int
    val expandedStates: Int
    val generatedMoves: Int

    data class Solved(
        val solution: List<Move>,
        override val exploredStates: Int,
        override val expandedStates: Int,
        override val generatedMoves: Int
    ) : SolverResult

    data class Unsolvable(
        override val exploredStates: Int,
        override val expandedStates: Int,
        override val generatedMoves: Int
    ) : SolverResult

    data class SearchLimitExceeded(
        override val exploredStates: Int,
        override val expandedStates: Int,
        override val generatedMoves: Int,
        val limit: Int
    ) : SolverResult

    data class InvalidLevel(val errors: List<String>) : SolverResult {
        override val exploredStates = 0
        override val expandedStates = 0
        override val generatedMoves = 0
    }
}

class BfsSolver(private val maxStates: Int = DEFAULT_MAX_STATES) {
    init {
        require(maxStates > 0) { "Search limit must be positive." }
    }

    fun solve(level: LevelDefinition, initialState: BoardState? = null): SolverResult {
        val validation = BoardValidator.validate(level)
        if (!validation.isValid) return SolverResult.InvalidLevel(validation.errors)

        val engine = PuzzleEngine(level)
        val start = initialState ?: engine.initialState
        if (engine.isLevelComplete(start)) {
            return SolverResult.Solved(emptyList(), 1, 0, 0)
        }
        if (level.schemaVersion in LEGACY_TAP_ONLY_SCHEMA_RANGE) {
            return solveTapOnly(engine, start)
        }
        if (maxStates < 1) {
            return SolverResult.SearchLimitExceeded(0, 0, 0, maxStates)
        }

        val queue = ArrayDeque<BoardState>()
        val predecessors = mutableMapOf<BoardState, Pair<BoardState, Move>?>()
        queue.addLast(start)
        predecessors[start] = null
        var expanded = 0
        var generated = 0

        while (queue.isNotEmpty()) {
            val state = queue.removeFirst()
            val moves = availableMoves(engine, state)
            expanded++
            generated += moves.size

            for (move in moves) {
                val applied = engine.applyMove(state, move)
                if (applied !is MoveResult.Success) continue
                val next = applied.state
                if (next in predecessors) continue
                if (predecessors.size >= maxStates) {
                    return SolverResult.SearchLimitExceeded(predecessors.size, expanded, generated, maxStates)
                }
                predecessors[next] = state to move
                if (engine.isLevelComplete(next)) {
                    val solution = reconstruct(start, next, predecessors)
                    verifySolution(engine, start, solution)
                    return SolverResult.Solved(solution, predecessors.size, expanded, generated)
                }
                queue.addLast(next)
            }
        }
        return SolverResult.Unsolvable(predecessors.size, expanded, generated)
    }

    private fun solveTapOnly(engine: PuzzleEngine, start: BoardState): SolverResult {
        var state = start
        val solution = mutableListOf<Move>()
        var generated = 0
        while (!engine.isLevelComplete(state)) {
            val candidates = engine.exitMoves(state)
            generated += candidates.size
            val move = candidates.firstOrNull()
                ?: return SolverResult.Unsolvable(solution.size + 1, solution.size, generated)
            if (solution.size + 1 >= maxStates) {
                return SolverResult.SearchLimitExceeded(solution.size + 1, solution.size, generated, maxStates)
            }
            val result = engine.applyMove(state, move)
            check(result is MoveResult.Success) { "Engine rejected an eligible tap-to-exit move." }
            solution += move
            state = result.state
        }
        verifySolution(engine, start, solution)
        return SolverResult.Solved(solution, solution.size + 1, solution.size, generated)
    }

    private fun availableMoves(engine: PuzzleEngine, state: BoardState): List<Move> {
        if (engine.level.schemaVersion >= FLEXIBLE_EXIT_SCHEMA) {
            val exits = engine.exitMoves(state)
            if (exits.isNotEmpty()) return exits
        }
        val result = mutableListOf<Move>()
        engine.vehicles.forEach { vehicle ->
            listOf(1, -1).forEach { direction ->
                val max = engine.maxMovementDistance(state, vehicle.id, direction)
                for (distance in max downTo 1) {
                    result += Move(vehicle.id, direction * distance)
                }
            }
        }
        result += engine.exitMoves(state)
        return result
    }

    private fun reconstruct(
        start: BoardState,
        goal: BoardState,
        predecessors: Map<BoardState, Pair<BoardState, Move>?>
    ): List<Move> {
        val reversed = mutableListOf<Move>()
        var current = goal
        while (current != start) {
            val previous = predecessors[current] ?: error("Missing predecessor while reconstructing solution.")
            reversed += previous.second
            current = previous.first
        }
        return reversed.asReversed()
    }

    private fun verifySolution(engine: PuzzleEngine, start: BoardState, solution: List<Move>) {
        var state = start
        solution.forEach { move ->
            val result = engine.applyMove(state, move)
            check(result is MoveResult.Success) {
                "Solver produced an invalid move '${move.vehicleId}' (${move.deltaCells} cells)."
            }
            state = result.state
        }
        check(engine.isLevelComplete(state)) { "Solver solution did not clear every required vehicle." }
    }

    private companion object {
        const val DEFAULT_MAX_STATES = 250_000
        const val FLEXIBLE_EXIT_SCHEMA = 5
        val LEGACY_TAP_ONLY_SCHEMA_RANGE = 3..4
    }
}
