package com.traffic.escape.compat.engine

import com.traffic.escape.compat.model.BoardState
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Move
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle

sealed interface MoveResult {
    data class Success(val state: BoardState, val move: Move) : MoveResult
    data class Failure(val reason: String) : MoveResult
}

class PuzzleEngine(val level: LevelDefinition) {
    val vehicles: List<Vehicle> = level.vehicles.sortedBy { it.id }
    private val vehicleIndices = vehicles.withIndex().associate { it.value.id to it.index }
    private val targetIndex = vehicleIndices[level.targetVehicleId]
        ?: throw IllegalArgumentException("Target vehicle '${level.targetVehicleId}' is missing.")
    val initialState = BoardState(vehicles.map { it.initialPosition() })

    init {
        val validation = BoardValidator.validate(level)
        require(validation.isValid) { validation.errors.joinToString(" ") }
    }

    fun occupiedCells(state: BoardState): Map<Position, String> {
        require(state.positions.size == vehicles.size) { "State does not match this level." }
        val occupied = linkedMapOf<Position, String>()
        vehicles.forEachIndexed { index, vehicle ->
            repeat(vehicle.length) { offset ->
                val anchor = state.positions[index]
                val cell = when (vehicle.orientation) {
                    Orientation.HORIZONTAL -> Position(anchor.row, anchor.column + offset)
                    Orientation.VERTICAL -> Position(anchor.row + offset, anchor.column)
                }
                occupied[cell] = vehicle.id
            }
        }
        return occupied
    }

    fun maxMovementDistance(state: BoardState, vehicleId: String, direction: Int): Int {
        require(direction == -1 || direction == 1) { "Direction must be -1 or 1." }
        if (state.targetEscaped) return 0
        val index = vehicleIndices[vehicleId] ?: return 0
        val vehicle = vehicles[index]
        val anchor = state.positions[index]
        val occupancy = occupiedCells(state)
        var distance = 0
        while (true) {
            val nextAnchor = when (vehicle.orientation) {
                Orientation.HORIZONTAL -> anchor.copy(column = anchor.column + direction * (distance + 1))
                Orientation.VERTICAL -> anchor.copy(row = anchor.row + direction * (distance + 1))
            }
            val withinBoard = when (vehicle.orientation) {
                Orientation.HORIZONTAL -> nextAnchor.column >= 0 &&
                    nextAnchor.column + vehicle.length <= level.board.columns
                Orientation.VERTICAL -> nextAnchor.row >= 0 &&
                    nextAnchor.row + vehicle.length <= level.board.rows
            }
            if (!withinBoard) break
            val collides = (0 until vehicle.length).any { offset ->
                val cell = when (vehicle.orientation) {
                    Orientation.HORIZONTAL -> Position(nextAnchor.row, nextAnchor.column + offset)
                    Orientation.VERTICAL -> Position(nextAnchor.row + offset, nextAnchor.column)
                }
                occupancy[cell]?.let { it != vehicle.id } ?: false
            }
            if (collides) break
            distance++
        }
        return distance
    }

    fun canTargetEscape(state: BoardState): Boolean {
        return level.exits.any { canTargetEscape(state, it) }
    }

    fun canTargetEscape(state: BoardState, exit: Exit): Boolean {
        if (state.targetEscaped || exit !in level.exits) return false
        val target = vehicles[targetIndex]
        val anchor = state.positions[targetIndex]
        val aligned = when (exit.side) {
            ExitSide.LEFT, ExitSide.RIGHT ->
                target.orientation == Orientation.HORIZONTAL && anchor.row == exit.position
            ExitSide.TOP, ExitSide.BOTTOM ->
                target.orientation == Orientation.VERTICAL && anchor.column == exit.position
        }
        if (!aligned) return false
        val occupancy = occupiedCells(state)
        return when (exit.side) {
            ExitSide.RIGHT ->
                (anchor.column + target.length until level.board.columns)
                    .all { column -> occupancy[Position(anchor.row, column)] == null }
            ExitSide.LEFT ->
                (0 until anchor.column).all { column -> occupancy[Position(anchor.row, column)] == null }
            ExitSide.TOP ->
                (0 until anchor.row).all { row -> occupancy[Position(row, anchor.column)] == null }
            ExitSide.BOTTOM ->
                (anchor.row + target.length until level.board.rows)
                    .all { row -> occupancy[Position(row, anchor.column)] == null }
        }
    }

    fun targetEscapeMoves(state: BoardState): List<Move> {
        if (state.targetEscaped) return emptyList()
        val target = vehicles[targetIndex]
        val anchor = state.positions[targetIndex]
        return level.exits.mapNotNull { exit ->
            if (!canTargetEscape(state, exit)) return@mapNotNull null
            Move(target.id, targetEscapeDelta(target, anchor, exit), escapes = true)
        }
    }

    fun applyMove(state: BoardState, move: Move): MoveResult {
        if (state.targetEscaped) return MoveResult.Failure("The level is already complete.")
        if (state.positions.size != vehicles.size) return MoveResult.Failure("State does not match this level.")
        val index = vehicleIndices[move.vehicleId] ?: return MoveResult.Failure("Unknown vehicle '${move.vehicleId}'.")
        if (move.deltaCells == 0) return MoveResult.Failure("A zero-distance move is a no-op.")

        val vehicle = vehicles[index]
        val anchor = state.positions[index]
        if (move.escapes) {
            if (index != targetIndex) return MoveResult.Failure("Only the target vehicle can escape.")
            val exit = matchingExit(state, move)
                ?: return MoveResult.Failure("The target is not aligned with a matching exit.")
            if (!canTargetEscape(state, exit)) {
                return MoveResult.Failure("The target's route to the ${exit.side.name.lowercase()} exit is blocked.")
            }
            if (move.deltaCells != targetEscapeDelta(vehicle, anchor, exit)) {
                return MoveResult.Failure("Escape move must drag the target completely off the board.")
            }
            val positions = state.positions.toMutableList()
            positions[index] = when (vehicle.orientation) {
                Orientation.HORIZONTAL -> anchor.copy(column = anchor.column + move.deltaCells)
                Orientation.VERTICAL -> anchor.copy(row = anchor.row + move.deltaCells)
            }
            return MoveResult.Success(BoardState(positions.toList(), targetEscaped = true), move)
        }

        val direction = move.deltaCells.compareTo(0)
        val distance = kotlin.math.abs(move.deltaCells)
        if (distance > maxMovementDistance(state, move.vehicleId, direction)) {
            return MoveResult.Failure("Move is blocked or outside the board.")
        }
        val destination = when (vehicle.orientation) {
            Orientation.HORIZONTAL -> anchor.copy(column = anchor.column + move.deltaCells)
            Orientation.VERTICAL -> anchor.copy(row = anchor.row + move.deltaCells)
        }
        val positions = state.positions.toMutableList()
        positions[index] = destination
        return MoveResult.Success(BoardState(positions.toList()), move)
    }

    private fun matchingExit(state: BoardState, move: Move): Exit? {
        if (move.deltaCells == 0) return null
        val target = vehicles[targetIndex]
        val anchor = state.positions[targetIndex]
        val side = when (target.orientation) {
            Orientation.HORIZONTAL -> if (move.deltaCells > 0) ExitSide.RIGHT else ExitSide.LEFT
            Orientation.VERTICAL -> if (move.deltaCells > 0) ExitSide.BOTTOM else ExitSide.TOP
        }
        return level.exits.firstOrNull { exit ->
            exit.side == side && when (side) {
                ExitSide.LEFT, ExitSide.RIGHT -> anchor.row == exit.position
                ExitSide.TOP, ExitSide.BOTTOM -> anchor.column == exit.position
            }
        }
    }

    private fun targetEscapeDelta(vehicle: Vehicle, anchor: Position, exit: Exit): Int =
        when (exit.side) {
            ExitSide.RIGHT -> level.board.columns - anchor.column
            ExitSide.LEFT -> -anchor.column - vehicle.length
            ExitSide.TOP -> -anchor.row - vehicle.length
            ExitSide.BOTTOM -> level.board.rows - anchor.row
        }
}

class MoveCounter {
    var moves: Int = 0
        private set

    fun record(result: MoveResult): Int {
        if (result is MoveResult.Success) moves++
        return moves
    }

    fun reset() {
        moves = 0
    }

    fun restore(moves: Int) {
        require(moves >= 0)
        this.moves = moves
    }
}
