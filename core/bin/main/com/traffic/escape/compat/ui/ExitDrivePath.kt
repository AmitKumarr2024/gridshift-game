package com.traffic.escape.compat.ui

import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle
import kotlin.math.hypot

enum class ExitDrivePhase {
    CAR_EXITING,
    LEVEL_COMPLETE
}

data class DrivePose(
    val x: Float,
    val y: Float,
    val rotationDegrees: Float
)

class ExitDrivePath private constructor(
    private val start: DrivePose,
    private val end: DrivePose,
    val totalDistance: Float,
    val departureDirection: Pair<Float, Float>,
    val loopExitPoint: Pair<Float, Float>,
    val departurePoint: Pair<Float, Float>,
    val destination: Pair<Float, Float>
) {
    fun poseAt(distance: Float): DrivePose {
        val progress = (distance / totalDistance).coerceIn(0f, 1f)
        return DrivePose(
            x = start.x + (end.x - start.x) * progress,
            y = start.y + (end.y - start.y) * progress,
            rotationDegrees = start.rotationDegrees
        )
    }

    companion object {
        private const val VEHICLE_INSET_RATIO = 0.075f

        fun create(
            level: LevelDefinition,
            layout: GameLayout,
            exit: Exit,
            vehicle: Vehicle,
            startPosition: Position
        ): ExitDrivePath {
            require(exit in level.exits) { "Exit must belong to this level." }
            val cell = layout.cellSize
            val bodyLength = vehicle.length * cell * (1f - 2f * VEHICLE_INSET_RATIO)
            val start = when (vehicle.orientation) {
                Orientation.HORIZONTAL -> DrivePose(
                    x = layout.boardLeft + (startPosition.column + vehicle.length / 2f) * cell,
                    y = layout.boardTop - (startPosition.row + 0.5f) * cell,
                    rotationDegrees = rotationForExit(exit.side)
                )
                Orientation.VERTICAL -> DrivePose(
                    x = layout.boardLeft + (startPosition.column + 0.5f) * cell,
                    y = layout.boardTop - (startPosition.row + vehicle.length / 2f) * cell,
                    rotationDegrees = rotationForExit(exit.side)
                )
            }
            val end = when (exit.side) {
                ExitSide.LEFT -> start.copy(x = layout.boardLeft - bodyLength / 2f)
                ExitSide.RIGHT -> start.copy(x = layout.boardRight + bodyLength / 2f)
                ExitSide.TOP -> start.copy(y = layout.boardTop + bodyLength / 2f)
                ExitSide.BOTTOM -> start.copy(y = layout.boardBottom - bodyLength / 2f)
            }
            val distance = hypot(end.x - start.x, end.y - start.y)
            require(distance > 0f && distance.isFinite()) { "Exit route must have a positive finite length." }
            val direction = when (exit.side) {
                ExitSide.LEFT -> -1f to 0f
                ExitSide.RIGHT -> 1f to 0f
                ExitSide.TOP -> 0f to 1f
                ExitSide.BOTTOM -> 0f to -1f
            }
            val gate = when (exit.side) {
                ExitSide.LEFT -> layout.boardLeft to (layout.boardTop - (exit.position + 0.5f) * cell)
                ExitSide.RIGHT -> layout.boardRight to (layout.boardTop - (exit.position + 0.5f) * cell)
                ExitSide.TOP -> (layout.boardLeft + (exit.position + 0.5f) * cell) to layout.boardTop
                ExitSide.BOTTOM -> (layout.boardLeft + (exit.position + 0.5f) * cell) to layout.boardBottom
            }
            val destination = end.x to end.y
            return ExitDrivePath(
                start = start,
                end = end,
                totalDistance = distance,
                departureDirection = direction,
                loopExitPoint = gate,
                departurePoint = destination,
                destination = destination
            )
        }

        private fun rotationForExit(side: ExitSide): Float = when (side) {
            ExitSide.RIGHT -> -90f
            ExitSide.LEFT -> 90f
            ExitSide.TOP -> 0f
            ExitSide.BOTTOM -> -180f
        }
    }
}

class ExitDriveSequence(
    val path: ExitDrivePath,
    private val speed: Float
) {
    var phase: ExitDrivePhase = ExitDrivePhase.CAR_EXITING
        private set
    var pose: DrivePose = path.poseAt(0f)
        private set
    var distanceTravelled: Float = 0f
        private set

    init {
        require(speed > 0f)
    }

    val isComplete: Boolean
        get() = phase == ExitDrivePhase.LEVEL_COMPLETE

    fun advance(deltaSeconds: Float): DrivePose {
        require(deltaSeconds >= 0f)
        if (isComplete) return pose
        distanceTravelled = (distanceTravelled + speed * deltaSeconds).coerceAtMost(path.totalDistance)
        pose = path.poseAt(distanceTravelled)
        if (distanceTravelled >= path.totalDistance) phase = ExitDrivePhase.LEVEL_COMPLETE
        return pose
    }
}
