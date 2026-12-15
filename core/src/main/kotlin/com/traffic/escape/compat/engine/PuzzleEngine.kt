package com.traffic.escape.compat.engine

import com.traffic.escape.compat.model.BoardState
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Move
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle

enum class MovementOutcome {
    MOVED,
    BLOCKED,
    IGNORED,
    EXITED
}

sealed interface MoveResult {
    val outcome: MovementOutcome

    data class Success(val state: BoardState, val move: Move) : MoveResult {
        override val outcome: MovementOutcome
            get() = if (move.escapes) MovementOutcome.EXITED else MovementOutcome.MOVED
    }

    data class Failure(
        val reason: String,
        override val outcome: MovementOutcome = MovementOutcome.IGNORED
    ) : MoveResult
}

class PuzzleEngine(val level: LevelDefinition) {
    val vehicles: List<Vehicle> = level.vehicles.sortedBy { it.id }
    private val vehicleIndices = vehicles.withIndex().associate { it.value.id to it.index }
    private val targetIndex = vehicleIndices[level.targetVehicleId]
        ?: throw IllegalArgumentException("Target vehicle '${level.targetVehicleId}' is missing.")
    private val allCarsMustExit = level.schemaVersion >= ALL_CARS_SCHEMA_VERSION
    val initialState = BoardState(vehicles.map { it.initialPosition() })

    init {
        val validation = BoardValidator.validate(level)
        require(validation.isValid) { validation.errors.joinToString(" ") }
    }

    fun occupiedCells(state: BoardState): Map<Position, String> {
        require(state.positions.size == vehicles.size) { "State does not match this level." }
        val occupied = linkedMapOf<Position, String>()
        vehicles.forEachIndexed { index, vehicle ->
            if (isVehicleCleared(state, vehicle.id) || vehicle.id in state.departingVehicleIds) {
                return@forEachIndexed
            }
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
        val index = vehicleIndices[vehicleId] ?: return 0
        if (isLevelComplete(state) || isVehicleCleared(state, vehicleId) ||
            vehicleId in state.departingVehicleIds
        ) return 0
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
        return canVehicleExit(state, level.targetVehicleId, exit)
    }

    fun canVehicleExit(state: BoardState, vehicleId: String, exit: Exit): Boolean {
        val index = vehicleIndices[vehicleId] ?: return false
        if (isLevelComplete(state) || isVehicleCleared(state, vehicleId) ||
            vehicleId in state.departingVehicleIds || exit !in level.exits
        ) return false
        val vehicle = vehicles[index]
        if (exit.side != vehicle.frontSide) return false
        val anchor = state.positions[index]
        val aligned = when (exit.side) {
            ExitSide.LEFT, ExitSide.RIGHT ->
                vehicle.orientation == Orientation.HORIZONTAL && anchor.row == exit.position
            ExitSide.TOP, ExitSide.BOTTOM ->
                vehicle.orientation == Orientation.VERTICAL && anchor.column == exit.position
        }
        if (!aligned) return false
        val occupancy = occupiedCells(state)
        return pathToBoundary(vehicle, anchor, exit.side).all { occupancy[it] == null }
    }

    fun exitForMove(state: BoardState, move: Move): Exit? {
        if (!move.escapes) return null
        val index = vehicleIndices[move.vehicleId] ?: return null
        val vehicle = vehicles[index]
        val exit = matchingExit(state, vehicle, move) ?: return null
        return exit.takeIf {
            move.deltaCells == escapeDelta(vehicle, state.positions[index], it) &&
                canVehicleExit(state, vehicle.id, it)
        }
    }

    fun exitPathCells(state: BoardState, move: Move): Set<Position> {
        val exit = exitForMove(state, move) ?: return emptySet()
        val vehicle = vehicles[vehicleIndices.getValue(move.vehicleId)]
        val anchor = state.positions[vehicleIndices.getValue(move.vehicleId)]
        val occupiedBody = (0 until vehicle.length).map { offset ->
            when (vehicle.orientation) {
                Orientation.HORIZONTAL -> Position(anchor.row, anchor.column + offset)
                Orientation.VERTICAL -> Position(anchor.row + offset, anchor.column)
            }
        }
        return (occupiedBody + pathToBoundary(vehicle, anchor, exit.side)).toSet()
    }

    fun markVehicleDeparting(state: BoardState, vehicleId: String): BoardState {
        require(vehicleId in vehicleIndices) { "Unknown vehicle '$vehicleId'." }
        require(!isVehicleCleared(state, vehicleId)) { "Vehicle '$vehicleId' has already exited." }
        require(vehicleId !in state.departingVehicleIds) { "Vehicle '$vehicleId' is already departing." }
        return state.copy(departingVehicleIds = state.departingVehicleIds + vehicleId)
    }

    fun cancelVehicleDeparture(state: BoardState, vehicleId: String): BoardState {
        require(vehicleId in vehicleIndices) { "Unknown vehicle '$vehicleId'." }
        require(vehicleId in state.departingVehicleIds) {
            "Vehicle '$vehicleId' is not currently departing."
        }
        require(!isVehicleCleared(state, vehicleId)) { "Vehicle '$vehicleId' has already exited." }
        return state.copy(departingVehicleIds = state.departingVehicleIds - vehicleId)
    }

    fun completeVehicleExit(state: BoardState, move: Move): BoardState {
        require(move.escapes) { "A completed exit must be an escape move." }
        val index = vehicleIndices[move.vehicleId] ?: error("Unknown vehicle '${move.vehicleId}'.")
        require(move.vehicleId in state.departingVehicleIds) {
            "Vehicle '${move.vehicleId}' must leave the parking area before completing its exit."
        }
        val vehicle = vehicles[index]
        val anchor = state.positions[index]
        val exit = matchingExit(state, vehicle, move)
            ?: error("Vehicle '${move.vehicleId}' cannot complete an exit through its front.")
        check(move.deltaCells == escapeDelta(vehicle, anchor, exit)) {
            "Completed exit move must take the complete vehicle beyond the board."
        }
        val positions = state.positions.toMutableList()
        positions[index] = when (vehicle.orientation) {
            Orientation.HORIZONTAL -> anchor.copy(column = anchor.column + move.deltaCells)
            Orientation.VERTICAL -> anchor.copy(row = anchor.row + move.deltaCells)
        }
        return state.copy(
            positions = positions,
            targetEscaped = state.targetEscaped || vehicle.id == level.targetVehicleId,
            clearedVehicleIds = state.clearedVehicleIds + vehicle.id,
            departingVehicleIds = state.departingVehicleIds - vehicle.id
        )
    }

    fun targetEscapeMoves(state: BoardState): List<Move> {
        return level.exits.mapNotNull { exit ->
            if (!canTargetEscape(state, exit)) return@mapNotNull null
            val target = vehicles[targetIndex]
            Move(target.id, escapeDelta(target, state.positions[targetIndex], exit), escapes = true)
        }
    }

    fun exitMoves(state: BoardState): List<Move> {
        if (isLevelComplete(state)) return emptyList()
        val candidates = if (allCarsMustExit) vehicles else listOf(vehicles[targetIndex])
        return candidates.flatMap { vehicle ->
            level.exits.mapNotNull { exit ->
                if (!canVehicleExit(state, vehicle.id, exit)) return@mapNotNull null
                Move(
                    vehicle.id,
                    escapeDelta(vehicle, state.positions[vehicleIndices.getValue(vehicle.id)], exit),
                    escapes = true
                )
            }
        }
    }

    fun isVehicleCleared(state: BoardState, vehicleId: String): Boolean =
        vehicleId in state.clearedVehicleIds ||
            (vehicleId == level.targetVehicleId && state.targetEscaped)

    fun isLevelComplete(state: BoardState): Boolean =
        if (allCarsMustExit) vehicles.all { isVehicleCleared(state, it.id) }
        else isVehicleCleared(state, level.targetVehicleId)

    fun clearedVehicleCount(state: BoardState): Int =
        vehicles.count { isVehicleCleared(state, it.id) }

    fun blockingVehicle(state: BoardState, vehicleId: String, direction: Int): String? {
        require(direction == -1 || direction == 1) { "Direction must be -1 or 1." }
        val index = vehicleIndices[vehicleId] ?: return null
        if (isVehicleCleared(state, vehicleId) || vehicleId in state.departingVehicleIds) return null
        val vehicle = vehicles[index]
        val anchor = state.positions[index]
        val distance = maxMovementDistance(state, vehicleId, direction)
        val nextAnchor = when (vehicle.orientation) {
            Orientation.HORIZONTAL -> anchor.copy(column = anchor.column + direction * distance)
            Orientation.VERTICAL -> anchor.copy(row = anchor.row + direction * distance)
        }
        val blockingCell = when {
            vehicle.orientation == Orientation.HORIZONTAL && direction > 0 ->
                Position(nextAnchor.row, nextAnchor.column + vehicle.length)
            vehicle.orientation == Orientation.HORIZONTAL ->
                Position(nextAnchor.row, nextAnchor.column - 1)
            vehicle.orientation == Orientation.VERTICAL && direction > 0 ->
                Position(nextAnchor.row + vehicle.length, nextAnchor.column)
            else -> Position(nextAnchor.row - 1, nextAnchor.column)
        }
        if (blockingCell.row !in 0 until level.board.rows ||
            blockingCell.column !in 0 until level.board.columns
        ) return null
        return occupiedCells(state)[blockingCell]?.takeIf { it != vehicleId }
    }

    fun applyMove(state: BoardState, move: Move): MoveResult {
        if (state.positions.size != vehicles.size) return MoveResult.Failure("State does not match this level.")
        if (isLevelComplete(state)) return MoveResult.Failure("The level is already complete.")
        val index = vehicleIndices[move.vehicleId] ?: return MoveResult.Failure("Unknown vehicle '${move.vehicleId}'.")
        if (isVehicleCleared(state, move.vehicleId) || move.vehicleId in state.departingVehicleIds) {
            return MoveResult.Failure("The vehicle has already exited or is currently departing.")
        }
        if (move.deltaCells == 0) return MoveResult.Failure("A zero-distance move is a no-op.")

        val vehicle = vehicles[index]
        val anchor = state.positions[index]
        if (move.escapes) {
            if (!allCarsMustExit && index != targetIndex) {
                return MoveResult.Failure("Only the target vehicle can escape in this level.")
            }
            val exit = matchingExit(state, vehicle, move)
                ?: return MoveResult.Failure("The vehicle cannot exit in that direction.")
            if (!canVehicleExit(state, vehicle.id, exit)) {
                return MoveResult.Failure(
                    "The vehicle's route to the ${exit.side.name.lowercase()} exit is blocked.",
                    MovementOutcome.BLOCKED
                )
            }
            if (move.deltaCells != escapeDelta(vehicle, anchor, exit)) {
                return MoveResult.Failure("Exit move must take the vehicle completely off the board.")
            }
            val positions = state.positions.toMutableList()
            positions[index] = when (vehicle.orientation) {
                Orientation.HORIZONTAL -> anchor.copy(column = anchor.column + move.deltaCells)
                Orientation.VERTICAL -> anchor.copy(row = anchor.row + move.deltaCells)
            }
            val cleared = state.clearedVehicleIds + vehicle.id
            return MoveResult.Success(
                BoardState(
                    positions = positions.toList(),
                    targetEscaped = state.targetEscaped || vehicle.id == level.targetVehicleId,
                    clearedVehicleIds = cleared,
                    departingVehicleIds = state.departingVehicleIds - vehicle.id
                ),
                move
            )
        }

        val direction = move.deltaCells.compareTo(0)
        val distance = kotlin.math.abs(move.deltaCells)
        if (distance > maxMovementDistance(state, move.vehicleId, direction)) {
            return MoveResult.Failure("Move is blocked or outside the board.", MovementOutcome.BLOCKED)
        }
        val destination = when (vehicle.orientation) {
            Orientation.HORIZONTAL -> anchor.copy(column = anchor.column + move.deltaCells)
            Orientation.VERTICAL -> anchor.copy(row = anchor.row + move.deltaCells)
        }
        val positions = state.positions.toMutableList()
        positions[index] = destination
        return MoveResult.Success(
            BoardState(
                positions = positions.toList(),
                targetEscaped = state.targetEscaped,
                clearedVehicleIds = state.clearedVehicleIds,
                departingVehicleIds = state.departingVehicleIds
            ),
            move
        )
    }

    private fun matchingExit(state: BoardState, vehicle: Vehicle, move: Move): Exit? {
        if (move.deltaCells == 0) return null
        val index = vehicleIndices.getValue(vehicle.id)
        val anchor = state.positions[index]
        val side = when (vehicle.orientation) {
            Orientation.HORIZONTAL -> if (move.deltaCells > 0) ExitSide.RIGHT else ExitSide.LEFT
            Orientation.VERTICAL -> if (move.deltaCells > 0) ExitSide.BOTTOM else ExitSide.TOP
        }
        if (side != vehicle.frontSide) return null
        return level.exits.firstOrNull { exit ->
            exit.side == side && when (side) {
                ExitSide.LEFT, ExitSide.RIGHT -> anchor.row == exit.position
                ExitSide.TOP, ExitSide.BOTTOM -> anchor.column == exit.position
            }
        }
    }

    private fun pathToBoundary(vehicle: Vehicle, anchor: Position, side: ExitSide): List<Position> =
        when (side) {
            ExitSide.RIGHT -> (anchor.column + vehicle.length until level.board.columns)
                .map { column -> Position(anchor.row, column) }
            ExitSide.LEFT -> (0 until anchor.column).map { column -> Position(anchor.row, column) }
            ExitSide.TOP -> (0 until anchor.row).map { row -> Position(row, anchor.column) }
            ExitSide.BOTTOM -> (anchor.row + vehicle.length until level.board.rows)
                .map { row -> Position(row, anchor.column) }
        }

    private fun escapeDelta(vehicle: Vehicle, anchor: Position, exit: Exit): Int =
        when (exit.side) {
            ExitSide.RIGHT -> level.board.columns - anchor.column
            ExitSide.LEFT -> -anchor.column - vehicle.length
            ExitSide.TOP -> -anchor.row - vehicle.length
            ExitSide.BOTTOM -> level.board.rows - anchor.row
        }

    private companion object {
        const val ALL_CARS_SCHEMA_VERSION = 3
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

data class CollisionStatus(
    val collisions: Int,
    val livesRemaining: Int,
    val gameOver: Boolean,
    val counted: Boolean
)

class CollisionTracker(private val maximumCollisions: Int = 3) {
    private var lastAttemptId: Long? = null
    private var nextAttemptId = 0L
    var collisions: Int = 0
        private set
    val livesRemaining: Int
        get() = (maximumCollisions - collisions).coerceAtLeast(0)
    val gameOver: Boolean
        get() = collisions >= maximumCollisions

    init {
        require(maximumCollisions > 0)
    }

    fun newAttemptId(): Long {
        nextAttemptId++
        return nextAttemptId
    }

    fun recordCollision(attemptId: Long): CollisionStatus {
        if (attemptId == lastAttemptId || gameOver) {
            return CollisionStatus(collisions, livesRemaining, gameOver, counted = false)
        }
        nextAttemptId = maxOf(nextAttemptId, attemptId)
        lastAttemptId = attemptId
        collisions++
        return CollisionStatus(collisions, livesRemaining, gameOver, counted = true)
    }

    fun reset() {
        lastAttemptId = null
        nextAttemptId = 0L
        collisions = 0
    }
}

class ClearanceTimer {
    var elapsedSeconds: Float = 0f
        private set
    var isRunning: Boolean = false
        private set

    fun start() {
        if (elapsedSeconds == 0f) isRunning = true
    }

    fun advance(deltaSeconds: Float, allCarsHaveLeft: Boolean) {
        require(deltaSeconds >= 0f)
        if (!isRunning) return
        elapsedSeconds += deltaSeconds
        if (allCarsHaveLeft) isRunning = false
    }

    fun resetAndStart() {
        reset()
        start()
    }

    fun reset() {
        elapsedSeconds = 0f
        isRunning = false
    }

    fun elapsedMillis(): Long = (elapsedSeconds * 1_000f).toLong()
}

sealed interface TapExitResult {
    data class Started(val move: Move, val exit: Exit) : TapExitResult
    data class Blocked(val blockerId: String, val status: CollisionStatus) : TapExitResult
    data class Waiting(val blockerId: String?) : TapExitResult
    data object Ignored : TapExitResult
}

class TapExitController(
    private val engine: PuzzleEngine,
    private val collisions: CollisionTracker
) {
    private val reservations = linkedMapOf<String, Reservation>()

    val movingVehicleIds: Set<String>
        get() = reservations.keys

    fun tap(state: BoardState, vehicleId: String, requestedDirection: Int? = null): TapExitResult {
        if (collisions.gameOver || engine.isLevelComplete(state) ||
            engine.isVehicleCleared(state, vehicleId) || vehicleId in reservations
        ) return TapExitResult.Ignored

        val attemptId = collisions.newAttemptId()
        val move = engine.exitMoves(state).firstOrNull {
            it.vehicleId == vehicleId &&
                (requestedDirection == null || it.deltaCells.compareTo(0) == requestedDirection.compareTo(0))
        }
        if (move == null) {
            val vehicle = engine.vehicles.firstOrNull { it.id == vehicleId } ?: return TapExitResult.Ignored
            val frontDirection = requestedDirection?.compareTo(0) ?: when (vehicle.frontSide) {
                ExitSide.LEFT, ExitSide.TOP -> -1
                ExitSide.RIGHT, ExitSide.BOTTOM -> 1
            }
            val blockerId = engine.blockingVehicle(state, vehicleId, frontDirection)
            if (blockerId == null || blockerId in reservations) return TapExitResult.Waiting(blockerId)
            return TapExitResult.Blocked(blockerId, collisions.recordCollision(attemptId))
        }

        val route = engine.exitPathCells(state, move)
        check(route.isNotEmpty()) { "An eligible exit move must reserve its complete route." }
        if (reservations.values.any { reservation ->
                !reservation.parkingCleared && reservation.cells.any(route::contains)
            }
        ) {
            return TapExitResult.Waiting(null)
        }
        val exit = checkNotNull(engine.exitForMove(state, move))
        reservations[vehicleId] = Reservation(move, route)
        return TapExitResult.Started(move, exit)
    }

    fun markDeparting(state: BoardState, vehicleId: String): BoardState {
        val reservation = reservations[vehicleId]
            ?: error("Vehicle '$vehicleId' has no active exit reservation.")
        check(!reservation.parkingCleared) { "Vehicle '$vehicleId' already left the parking area." }
        val departingState = engine.markVehicleDeparting(state, vehicleId)
        reservations[vehicleId] = reservation.copy(cells = emptySet(), parkingCleared = true)
        return departingState
    }

    fun completeExit(state: BoardState, vehicleId: String): BoardState {
        val reservation = reservations[vehicleId]
            ?: error("Vehicle '$vehicleId' has no active exit reservation.")
        check(reservation.parkingCleared) { "Vehicle '$vehicleId' must reach the loop before completing its exit." }
        val result = engine.completeVehicleExit(state, reservation.move)
        reservations.remove(vehicleId)
        return result
    }

    fun cancelExit(state: BoardState, vehicleId: String): BoardState {
        val reservation = reservations[vehicleId]
            ?: error("Vehicle '$vehicleId' has no active exit reservation.")
        val restoredState = if (reservation.parkingCleared) {
            engine.cancelVehicleDeparture(state, vehicleId)
        } else {
            state
        }
        reservations.remove(vehicleId)
        return restoredState
    }

    fun reset() {
        reservations.clear()
    }

    private data class Reservation(
        val move: Move,
        val cells: Set<Position>,
        val parkingCleared: Boolean = false
    )
}
