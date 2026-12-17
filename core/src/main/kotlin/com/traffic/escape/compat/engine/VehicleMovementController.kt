package com.traffic.escape.compat.engine

import com.traffic.escape.compat.model.BoardState
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.Move
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

data class VehicleMotionPose(
    val vehicleId: String,
    val row: Float,
    val column: Float
)

data class VehicleMotionImpact(
    val movingVehicleId: String,
    val struckVehicleId: String? = null,
    val curbId: String? = null,
    val normalX: Float,
    val normalY: Float,
    val outcome: MovementOutcome = MovementOutcome.BLOCKED
)

data class VehicleMotionCompletion(
    val vehicleId: String,
    val move: Move?,
    val exitRequested: Boolean,
    val exitDirection: Int? = null
) {
    val outcome: MovementOutcome
        get() = when {
            exitRequested -> MovementOutcome.EXITED
            move != null -> MovementOutcome.MOVED
            else -> MovementOutcome.IGNORED
        }
}

data class VehicleMovementTuning(
    val accelerationCellsPerSecondSquared: Float = 8f
) {
    init {
        require(accelerationCellsPerSecondSquared.isFinite() && accelerationCellsPerSecondSquared > 0f)
    }
}

class VehicleMovementController(
    private val engine: PuzzleEngine,
    private val tuning: VehicleMovementTuning = VehicleMovementTuning()
) {
    private val activeMotions = linkedMapOf<String, ActiveMotion>()
    private var draggingVehicleId: String? = null

    val activeVehicleId: String?
        get() = draggingVehicleId ?: activeMotions.keys.firstOrNull()

    val isDragging: Boolean
        get() = draggingVehicleId != null

    val movingVehicleIds: Set<String>
        get() = activeMotions.keys.toSet()

    val reservedCells: Set<Position>
        get() = activeMotions.values.flatMapTo(linkedSetOf()) { it.reservedCells }

    fun reservedCellsExcept(vehicleId: String): Set<Position> =
        activeMotions.values
            .filter { it.vehicle.id != vehicleId }
            .flatMapTo(linkedSetOf()) { it.reservedCells }

    fun isMoving(vehicleId: String): Boolean = vehicleId in activeMotions

    fun begin(state: BoardState, vehicleId: String, maximumSpeedCellsPerSecond: Float): Boolean {
        if (draggingVehicleId != null || !maximumSpeedCellsPerSecond.isFinite() ||
            maximumSpeedCellsPerSecond <= 0f || engine.isLevelComplete(state) ||
            vehicleId in activeMotions
        ) return false
        val index = engine.vehicles.indexOfFirst { it.id == vehicleId }
        if (index < 0 || engine.isVehicleCleared(state, vehicleId) ||
            vehicleId in state.departingVehicleIds
        ) return false
        val vehicle = engine.vehicles[index]
        val motion = ActiveMotion(
            vehicle = vehicle,
            originRow = state.positions[index].row,
            originColumn = state.positions[index].column,
            negativeLimit = engine.maxMovementDistance(state, vehicleId, -1),
            positiveLimit = engine.maxMovementDistance(state, vehicleId, 1),
            maximumSpeed = maximumSpeedCellsPerSecond
        )
        motion.reservedCells = routeCells(motion, 0f)
        if (reservationOwner(motion.reservedCells, vehicleId) != null) return false
        activeMotions[vehicleId] = motion
        draggingVehicleId = vehicleId
        return true
    }

    fun dragTo(state: BoardState, requestedDeltaCells: Float): VehicleMotionImpact? {
        val vehicleId = draggingVehicleId ?: return null
        val motion = activeMotions[vehicleId] ?: return null
        if (motion.released || !requestedDeltaCells.isFinite()) return null

        val direction = if (requestedDeltaCells < 0f) -1 else 1
        val limit = if (direction < 0) motion.negativeLimit else motion.positiveLimit
        val clamped = requestedDeltaCells.coerceIn(
            -motion.negativeLimit.toFloat(),
            motion.positiveLimit.toFloat()
        )
        val beyondLimit = abs(requestedDeltaCells) > limit + EXIT_DRAG_OVERTRAVEL_CELLS
        val canExit = beyondLimit && canExitInDirection(state, motion.vehicle, direction)
        val candidateRoute = routeCells(motion, clamped, includeExit = canExit, state = state, direction = direction)
        val blockingVehicleId = reservationOwner(candidateRoute, vehicleId)
        if (blockingVehicleId != null) {
            return blockedImpact(motion, direction, blockingVehicleId)
        }

        motion.targetOffset = clamped
        motion.offset = clamped
        motion.velocity = 0f
        motion.accumulator = 0f
        motion.reservedCells = candidateRoute
        motion.exitRequested = canExit
        motion.exitDirection = if (canExit) direction else 0

        if (!beyondLimit || canExit) {
            motion.impactLatched = false
            return null
        }
        return blockedImpact(
            motion,
            direction,
            engine.blockingVehicle(state, vehicleId, direction)
        )
    }

    fun release() {
        val vehicleId = draggingVehicleId ?: return
        val motion = activeMotions[vehicleId] ?: return
        if (motion.released) return
        motion.released = true
        motion.targetOffset = if (motion.exitRequested) {
            (motion.exitDirection * if (motion.exitDirection < 0) motion.negativeLimit else motion.positiveLimit)
                .toFloat()
        } else {
            motion.targetOffset.roundToInt()
                .coerceIn(-motion.negativeLimit, motion.positiveLimit)
                .toFloat()
        }
        draggingVehicleId = null
    }

    fun cancelDrag() {
        val vehicleId = draggingVehicleId ?: return
        activeMotions.remove(vehicleId)
        draggingVehicleId = null
    }

    fun advance(deltaSeconds: Float): VehicleMotionCompletion? {
        require(deltaSeconds >= 0f && deltaSeconds.isFinite())
        val frameStep = deltaSeconds.coerceAtMost(MAX_FRAME_STEP_SECONDS)
        activeMotions.values.forEach { motion ->
            motion.accumulator = (motion.accumulator + frameStep)
                .coerceAtMost(FIXED_STEP_SECONDS * MAX_CATCH_UP_STEPS)
            var steps = 0
            while (motion.accumulator >= FIXED_STEP_SECONDS && steps < MAX_CATCH_UP_STEPS) {
                simulateStep(motion, FIXED_STEP_SECONDS)
                motion.accumulator -= FIXED_STEP_SECONDS
                steps++
            }
        }

        val completed = activeMotions.values.firstOrNull { motion ->
            motion.released &&
                abs(motion.offset - motion.targetOffset) <= SETTLED_EPSILON &&
                abs(motion.velocity) <= SETTLED_EPSILON
        } ?: return null
        val deltaCells = completed.offset.roundToInt()
        val completion = VehicleMotionCompletion(
            vehicleId = completed.vehicle.id,
            move = deltaCells.takeIf { it != 0 }?.let { Move(completed.vehicle.id, it) },
            exitRequested = completed.exitRequested,
            exitDirection = completed.exitDirection.takeIf { completed.exitRequested }
        )
        activeMotions.remove(completed.vehicle.id)
        return completion
    }

    fun pose(): VehicleMotionPose? =
        (draggingVehicleId ?: activeMotions.keys.firstOrNull())?.let(::pose)

    fun pose(vehicleId: String): VehicleMotionPose? {
        val motion = activeMotions[vehicleId] ?: return null
        return when (motion.vehicle.orientation) {
            Orientation.HORIZONTAL -> VehicleMotionPose(
                motion.vehicle.id,
                motion.originRow.toFloat(),
                motion.originColumn + motion.offset
            )
            Orientation.VERTICAL -> VehicleMotionPose(
                motion.vehicle.id,
                motion.originRow + motion.offset,
                motion.originColumn.toFloat()
            )
        }
    }

    fun poses(): List<VehicleMotionPose> = activeMotions.keys.mapNotNull(::pose)

    fun reset() {
        activeMotions.clear()
        draggingVehicleId = null
    }

    private fun blockedImpact(
        motion: ActiveMotion,
        direction: Int,
        struckVehicleId: String?
    ): VehicleMotionImpact? {
        if (motion.impactLatched) return null
        motion.impactLatched = true
        val curbId = if (struckVehicleId == null) {
            when (motion.vehicle.orientation) {
                Orientation.HORIZONTAL -> if (direction < 0) ExitSide.LEFT else ExitSide.RIGHT
                Orientation.VERTICAL -> if (direction < 0) ExitSide.TOP else ExitSide.BOTTOM
            }.name.lowercase()
        } else {
            null
        }
        return VehicleMotionImpact(
            movingVehicleId = motion.vehicle.id,
            struckVehicleId = struckVehicleId,
            curbId = curbId,
            normalX = if (motion.vehicle.orientation == Orientation.HORIZONTAL) direction.toFloat() else 0f,
            normalY = if (motion.vehicle.orientation == Orientation.VERTICAL) -direction.toFloat() else 0f
        )
    }

    private fun routeCells(
        motion: ActiveMotion,
        targetOffset: Float,
        includeExit: Boolean = false,
        state: BoardState? = null,
        direction: Int = 0
    ): Set<Position> {
        val target = targetOffset.roundToInt()
        val cells = linkedSetOf<Position>()
        val start = minOf(0, target)
        val end = maxOf(0, target)
        for (offset in start..end) {
            repeat(motion.vehicle.length) { bodyOffset ->
                cells += when (motion.vehicle.orientation) {
                    Orientation.HORIZONTAL -> Position(
                        motion.originRow,
                        motion.originColumn + offset + bodyOffset
                    )
                    Orientation.VERTICAL -> Position(
                        motion.originRow + offset + bodyOffset,
                        motion.originColumn
                    )
                }
            }
        }
        if (includeExit && state != null) {
            val index = engine.vehicles.indexOfFirst { it.id == motion.vehicle.id }
            val anchor = state.positions[index]
            val side = when (motion.vehicle.orientation) {
                Orientation.HORIZONTAL -> if (direction < 0) ExitSide.LEFT else ExitSide.RIGHT
                Orientation.VERTICAL -> if (direction < 0) ExitSide.TOP else ExitSide.BOTTOM
            }
            val exit = engine.level.exits.firstOrNull {
                it.side == side && engine.canVehicleExit(state, motion.vehicle.id, it)
            }
            if (exit != null) {
                val deltaCells = when (side) {
                    ExitSide.RIGHT -> engine.level.board.columns - anchor.column
                    ExitSide.LEFT -> -anchor.column - motion.vehicle.length
                    ExitSide.TOP -> -anchor.row - motion.vehicle.length
                    ExitSide.BOTTOM -> engine.level.board.rows - anchor.row
                }
                cells += engine.exitPathCells(state, Move(motion.vehicle.id, deltaCells, escapes = true))
            }
        }
        return cells
    }

    private fun reservationOwner(cells: Set<Position>, exceptVehicleId: String): String? =
        activeMotions.values.firstOrNull { motion ->
            motion.vehicle.id != exceptVehicleId && motion.reservedCells.any(cells::contains)
        }?.vehicle?.id

    private fun canExitInDirection(state: BoardState, vehicle: Vehicle, direction: Int): Boolean {
        val side = when (vehicle.orientation) {
            Orientation.HORIZONTAL -> if (direction < 0) ExitSide.LEFT else ExitSide.RIGHT
            Orientation.VERTICAL -> if (direction < 0) ExitSide.TOP else ExitSide.BOTTOM
        }
        val index = engine.vehicles.indexOfFirst { it.id == vehicle.id }
        val exit = engine.level.exits.firstOrNull { candidate ->
            candidate.side == side && when (side) {
                ExitSide.LEFT, ExitSide.RIGHT -> state.positions[index].row == candidate.position
                ExitSide.TOP, ExitSide.BOTTOM -> state.positions[index].column == candidate.position
            }
        } ?: return false
        return engine.canVehicleExit(state, vehicle.id, exit)
    }

    private fun simulateStep(motion: ActiveMotion, deltaSeconds: Float) {
        val error = motion.targetOffset - motion.offset
        if (abs(error) <= SETTLED_EPSILON) {
            motion.offset = motion.targetOffset
            motion.velocity = 0f
            return
        }
        val brakingSpeed = kotlin.math.sqrt(2f * tuning.accelerationCellsPerSecondSquared * abs(error))
        val desiredVelocity = error.sign * minOf(motion.maximumSpeed, brakingSpeed)
        val velocityChange = tuning.accelerationCellsPerSecondSquared * deltaSeconds
        motion.velocity = when {
            motion.velocity < desiredVelocity -> minOf(desiredVelocity, motion.velocity + velocityChange)
            motion.velocity > desiredVelocity -> maxOf(desiredVelocity, motion.velocity - velocityChange)
            else -> motion.velocity
        }
        val nextOffset = motion.offset + motion.velocity * deltaSeconds
        if ((motion.targetOffset - motion.offset).sign != (motion.targetOffset - nextOffset).sign) {
            motion.offset = motion.targetOffset
            motion.velocity = 0f
        } else {
            motion.offset = nextOffset
        }
    }

    private class ActiveMotion(
        val vehicle: Vehicle,
        val originRow: Int,
        val originColumn: Int,
        val negativeLimit: Int,
        val positiveLimit: Int,
        val maximumSpeed: Float
    ) {
        var accumulator = 0f
        var offset = 0f
        var velocity = 0f
        var targetOffset = 0f
        var exitRequested = false
        var exitDirection = 0
        var released = false
        var impactLatched = false
        var reservedCells: Set<Position> = emptySet()
    }

    private companion object {
        const val FIXED_STEP_SECONDS = 1f / 120f
        const val MAX_FRAME_STEP_SECONDS = 0.1f
        const val MAX_CATCH_UP_STEPS = 12
        const val EXIT_DRAG_OVERTRAVEL_CELLS = 0.25f
        const val SETTLED_EPSILON = 0.001f
    }
}
