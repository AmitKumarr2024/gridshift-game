package com.traffic.escape.compat.solver

import com.traffic.escape.compat.model.LevelDefinition

enum class DifficultyCategory {
    EASY,
    MEDIUM,
    HARD,
    UNKNOWN
}

data class DifficultyReport(
    val solvable: Boolean,
    val shortestSolutionMoves: Int?,
    val exploredStates: Int,
    val expandedStates: Int,
    val generatedMoves: Int,
    val averageAvailableMoves: Double,
    val difficulty: DifficultyCategory
)

class LevelDifficultyAnalyzer(private val solver: BfsSolver = BfsSolver()) {
    fun analyze(level: LevelDefinition): DifficultyReport {
        val result = solver.solve(level)
        val solved = result as? SolverResult.Solved
        val average = if (result.expandedStates == 0) 0.0
        else result.generatedMoves.toDouble() / result.expandedStates
        val difficulty = when {
            solved == null -> DifficultyCategory.UNKNOWN
            result.exploredStates > 10_000 || (solved.solution.size > 8 && average > 7.0) ->
                DifficultyCategory.HARD
            solved.solution.size > 5 || result.exploredStates > 1_000 || average > 6.0 ->
                DifficultyCategory.MEDIUM
            else -> DifficultyCategory.EASY
        }
        return DifficultyReport(
            solvable = solved != null,
            shortestSolutionMoves = solved?.solution?.size,
            exploredStates = result.exploredStates,
            expandedStates = result.expandedStates,
            generatedMoves = result.generatedMoves,
            averageAvailableMoves = average,
            difficulty = difficulty
        )
    }
}
