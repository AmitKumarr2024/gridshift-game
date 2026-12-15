package com.traffic.escape.compat.engine

import com.traffic.escape.compat.model.BoardState
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.Move
import com.traffic.escape.compat.model.Orientation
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
    val normalY: Float
)

data class VehicleMotionCompletion(
    val vehicleId: String,
    val move: Move?,
    val exitRequested: Boolean,
    val exitDirection: Int? = null
)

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
    private var activeMotion: ActiveMotion? = null
    private var accumulator = 0f

    val activeVehicleId: String?
        get() = activeMotion?.vehicle?.id

    fun begin(state: BoardState, vehicleId: String, maximumSpeedCellsPerSecond: Float): Boolean {
        if (activeMotion != null || !maximumSpeedCellsPerSecond.isFinite() ||
            maximumSpeedCellsPerSecond <= 0f || engine.isLevelComplete(state)
        ) return false
        val index = engine.vehicles.indexOfFirst { it.id == vehicleId }
        if (index < 0 || engine.isVehicleCleared(state, vehicleId) ||
            vehicleId in state.departingVehicleIds
        ) return false
        val vehicle = engine.vehicles[index]
        activeMotion = ActiveMotion(
            vehicle = vehicle,
            originRow = state.positions[index].row,
            originColumn = state.positions[index].column,
            negativeLimit = engine.maxMovementDistance(state, vehicleId, -1),
            positiveLimit = engine.maxMovementDistance(state, vehicleId, 1),
            maximumSpeed = maximumSpeedCellsPerSecond
        )
        accumulator = 0f
        return true
    }

    fun dragTo(state: BoardState, requestedDeltaCells: Float): VehicleMotionImpact? {
        val motion = activeMotion ?: return null
        if (motion.released || !requestedDeltaCells.isFinite()) return null

        val limit = if (requestedDeltaCells < 0f) motion.negativeLimit else motion.positiveLimit
        val clamped = requestedDeltaCells.coerceIn(-motion.negativeLimit.toFloat(), motion.positiveLimit.toFloat())
        motion.targetOffset = clamped
        val beyondLimit = abs(requestedDeltaCells) > limit + EXIT_DRAG_OVERTRAVEL_CELLS
        if (!beyondLimit) {
            motion.exitRequested = false
            motion.impactLatched = false
            return null
        }

        val direction = requestedDeltaCells.sign.toInt()
        if (canExitInDirection(state, motion.vehicle, direction)) {
            motion.exitRequested = true
            motion.exitDirection = direction
            return null
        }
        motion.exitRequested = false
        motion.exitDirection = 0
        if (motion.impactLatched) return null
        motion.impactLatched = true

        val blocker = engine.blockingVehicle(state, motion.vehicle.id, direction)
        if (blocker != null) {
            return VehicleMotionImpact(
                movingVehicleId = motion.vehicle.id,
                struckVehicleId = blocker,
                normalX = if (motion.vehicle.orientation == Orientation.HORIZONTAL) direction.toFloat() else 0f,
                normalY = if (motion.vehicle.orientation == Orientation.VERTICAL) -direction.toFloat() else 0f
            )
        }

        val side = when (motion.vehicle.orientation) {
            Orientation.HORIZONTAL -> if (direction < 0) ExitSide.LEFT else ExitSide.RIGHT
            Orientation.VERTICAL -> if (direction < 0) ExitSide.TOP else ExitSide.BOTTOM
        }
        return VehicleMotionImpact(
            movingVehicleId = motion.vehicle.id,
            curbId = side.name.lowercase(),
            normalX = if (motion.vehicle.orientation == Orientation.HORIZONTAL) direction.toFloat() else 0f,
            normalY = if (motion.vehicle.orientation == Orientation.VERTICAL) -direction.toFloat() else 0f
        )
    }

    fun release() {
        val motion = activeMotion ?: return
        if (motion.released) return
        motion.released = true
        motion.targetOffset = if (motion.exitRequested) {
            (motion.exitDirection * if (motion.exitDirection < 0) motion.negativeLimit else motion.positiveLimit).toFloat()
        } else {
            motion.targetOffset.roundToInt()
                .coerceIn(-motion.negativeLimit, motion.positiveLimit)
                .toFloat()
        }
    }

    fun advance(deltaSeconds: Float): VehicleMotionCompletion? {
        require(deltaSeconds >= 0f && deltaSeconds.isFinite())
        val motion = activeMotion ?: return null
        accumulator = (accumulator + deltaSeconds.coerceAtMost(MAX_FRAME_STEP_SECONDS))
            .coerceAtMost(FIXED_STEP_SECONDS * MAX_CATCH_UP_STEPS)

        var steps = 0
        while (accumulator >= FIXED_STEP_SECONDS && steps < MAX_CATCH_UP_STEPS) {
            simulateStep(motion, FIXED_STEP_SECONDS)
            accumulator -= FIXED_STEP_SECONDS
            steps++
        }
        if (!motion.released || abs(motion.offset - motion.targetOffset) > SETTLED_EPSILON ||
            abs(motion.velocity) > SETTLED_EPSILON
        ) return null

        val deltaCells = motion.offset.roundToInt()
        val completion = VehicleMotionCompletion(
            vehicleId = motion.vehicle.id,
            move = deltaCells.takeIf { it != 0 }?.let { Move(motion.vehicle.id, it) },
            exitRequested = motion.exitRequested,
            exitDirection = motion.exitDirection.takeIf { motion.exitRequested }
        )
        activeMotion = null
        accumulator = 0f
        return completion
    }

    fun pose(): VehicleMotionPose? {
        val motion = activeMotion ?: return null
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

    fun reset() {
        activeMotion = null
        accumulator = 0f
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

    private fun canExitInDirection(state: BoardState, vehicle: Vehicle, direction: Int): Boolean {
        val side = when (vehicle.orientation) {
            Orientation.HORIZONTAL -> if (direction < 0) ExitSide.LEFT else ExitSide.RIGHT
            Orientation.VERTICAL -> if (direction < 0) ExitSide.TOP else ExitSide.BOTTOM
        }
        val exit = engine.level.exits.firstOrNull { candidate ->
            candidate.side == side && when (side) {
                ExitSide.LEFT, ExitSide.RIGHT -> state.positions[engine.vehicles.indexOf(vehicle)].row == candidate.position
                ExitSide.TOP, ExitSide.BOTTOM -> state.positions[engine.vehicles.indexOf(vehicle)].column == candidate.position
            }
        } ?: return false
        return engine.canVehicleExit(state, vehicle.id, exit)
    }

    private class ActiveMotion(
        val vehicle: Vehicle,
        val originRow: Int,
        val originColumn: Int,
        val negativeLimit: Int,
        val positiveLimit: Int,
        val maximumSpeed: Float
    ) {
        var offset = 0f
        var velocity = 0f
        var targetOffset = 0f
        var exitRequested = false
        var exitDirection = 0
        var released = false
        var impactLatched = false
    }

    private companion object {
        const val FIXED_STEP_SECONDS = 1f / 120f
        const val MAX_FRAME_STEP_SECONDS = 0.1f
        const val MAX_CATCH_UP_STEPS = 12
        const val EXIT_DRAG_OVERTRAVEL_CELLS = 0.25f
        const val SETTLED_EPSILON = 0.001f
    }
}
