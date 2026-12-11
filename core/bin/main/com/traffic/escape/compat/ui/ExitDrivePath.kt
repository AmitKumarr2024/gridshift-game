package com.traffic.escape.compat.ui

import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow

enum class ExitDrivePhase {
    PUZZLE_SOLVED,
    CAR_ENTERING_ROAD,
    CAR_COMPLETING_LOOP,
    CAR_DEPARTING,
    LEVEL_COMPLETE
}

data class DrivePose(
    val x: Float,
    val y: Float,
    val rotationDegrees: Float
)

class ExitDrivePath private constructor(
    private val samples: List<PathSample>,
    val entryDistance: Float,
    val loopExitDistance: Float,
    val fullLoopDistance: Float,
    val totalDistance: Float,
    val gatePoint: Pair<Float, Float>,
    val entryPoint: Pair<Float, Float>,
    val loopExitPoint: Pair<Float, Float>,
    val loopExitDirection: Pair<Float, Float>,
    val departurePoint: Pair<Float, Float>,
    val departureDirection: Pair<Float, Float>,
    val destination: Pair<Float, Float>
) {
    val loopDistance: Float
        get() = loopExitDistance - entryDistance
    val loopCompletionRatio: Float
        get() = loopDistance / fullLoopDistance

    fun phaseAt(distance: Float): ExitDrivePhase = when {
        distance >= totalDistance -> ExitDrivePhase.LEVEL_COMPLETE
        distance < entryDistance -> ExitDrivePhase.CAR_ENTERING_ROAD
        distance < loopExitDistance -> ExitDrivePhase.CAR_COMPLETING_LOOP
        else -> ExitDrivePhase.CAR_DEPARTING
    }

    fun poseAt(distance: Float): DrivePose {
        val targetDistance = distance.coerceIn(0f, totalDistance)
        var low = 0
        var high = samples.lastIndex
        while (low + 1 < high) {
            val middle = (low + high) ushr 1
            if (samples[middle].distance < targetDistance) low = middle else high = middle
        }
        val start = samples[low]
        val end = samples[high]
        val segmentDistance = end.distance - start.distance
        val progress = if (segmentDistance > 0f) {
            ((targetDistance - start.distance) / segmentDistance).coerceIn(0f, 1f)
        } else {
            0f
        }
        val tangentDegrees = Math.toDegrees(
            atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
        ).toFloat()
        return DrivePose(
            x = start.x + (end.x - start.x) * progress,
            y = start.y + (end.y - start.y) * progress,
            rotationDegrees = tangentDegrees - 90f
        )
    }

    internal data class PathSample(val x: Float, val y: Float, val distance: Float)

    companion object {
        private const val BEZIER_CONTROL_RATIO = 0.5522848f
        private const val CURVE_SAMPLES = 48
        private const val DESTINATION_MARGIN_CELLS = 0.2f
        private const val VEHICLE_INSET_RATIO = 0.075f
        private const val EXIT_AFTER_LOOP_FRACTION = 0.95f
        private const val DEPARTURE_TURN_RADIUS_CELLS = 0.75f
        private const val DIRECTION_EPSILON = 0.0001f

        fun create(
            level: LevelDefinition,
            layout: GameLayout,
            exit: Exit,
            vehicle: Vehicle,
            startPosition: Position
        ): ExitDrivePath {
            require(exit in level.exits) { "Exit must belong to this level." }
            require(vehicle.id == level.targetVehicleId) { "Only the target vehicle can use an exit path." }
            val geometry = RoadEnvironmentLayout.loopBounds(layout)
            val (normalX, normalY, tangentX, tangentY) = directions(exit.side)
            val gate = exitPoint(level, layout, exit, geometry)
            val turnRadius = loopTurnRadius(exit.side, gate, geometry)
            val approachStart = gate.first - normalX * turnRadius to
                gate.second - normalY * turnRadius
            val loopEntry = gate.first + tangentX * turnRadius to
                gate.second + tangentY * turnRadius
            val start = vehicleCenter(level, layout, vehicle, startPosition)
            val builder = PathBuilder(start.first, start.second, layout.cellSize)

            builder.lineTo(approachStart.first, approachStart.second)
            builder.cubicTo(
                control1X = approachStart.first + normalX * turnRadius * BEZIER_CONTROL_RATIO,
                control1Y = approachStart.second + normalY * turnRadius * BEZIER_CONTROL_RATIO,
                control2X = loopEntry.first - tangentX * turnRadius * BEZIER_CONTROL_RATIO,
                control2Y = loopEntry.second - tangentY * turnRadius * BEZIER_CONTROL_RATIO,
                endX = loopEntry.first,
                endY = loopEntry.second
            )
            val entryDistance = builder.distance

            appendOneCircuit(builder, exit.side, loopEntry, geometry)
            val completeLoopDistance = builder.distance
            val loopCompletionRatio = EXIT_AFTER_LOOP_FRACTION
            val loopExitDistance = entryDistance +
                (completeLoopDistance - entryDistance) * loopCompletionRatio
            builder.truncateAt(loopExitDistance)
            val loopExitPoint = builder.lastPoint()
            val loopExitDirection = builder.lastDirection()
            val departureDirection = normalX to normalY
            val departurePoint = appendDepartureTurn(
                builder,
                loopExitPoint,
                loopExitDirection,
                departureDirection,
                layout.cellSize
            )
            val destination = offScreenDestination(layout, departurePoint, departureDirection, vehicle)
            builder.lineTo(destination.first, destination.second)

            val (samples, totalDistance) = builder.build()
            return ExitDrivePath(
                samples = samples,
                entryDistance = entryDistance,
                loopExitDistance = loopExitDistance,
                fullLoopDistance = completeLoopDistance - entryDistance,
                totalDistance = totalDistance,
                gatePoint = gate,
                entryPoint = loopEntry,
                loopExitPoint = loopExitPoint,
                loopExitDirection = loopExitDirection,
                departurePoint = departurePoint,
                departureDirection = departureDirection,
                destination = destination
            )
        }

        private fun appendDepartureTurn(
            builder: PathBuilder,
            start: Pair<Float, Float>,
            incomingDirection: Pair<Float, Float>,
            departureDirection: Pair<Float, Float>,
            cellSize: Float
        ): Pair<Float, Float> {
            val turnRadius = cellSize * DEPARTURE_TURN_RADIUS_CELLS
            val endX = start.first +
                incomingDirection.first * turnRadius +
                departureDirection.first * turnRadius
            val endY = start.second +
                incomingDirection.second * turnRadius +
                departureDirection.second * turnRadius
            val controlDistance = turnRadius * BEZIER_CONTROL_RATIO
            builder.cubicTo(
                control1X = start.first + incomingDirection.first * controlDistance,
                control1Y = start.second + incomingDirection.second * controlDistance,
                control2X = endX - departureDirection.first * controlDistance,
                control2Y = endY - departureDirection.second * controlDistance,
                endX = endX,
                endY = endY
            )
            return builder.lastPoint()
        }

        private fun appendOneCircuit(
            builder: PathBuilder,
            side: ExitSide,
            entry: Pair<Float, Float>,
            bounds: RoadLoopBounds
        ) {
            val left = bounds.left
            val right = bounds.right
            val bottom = bounds.bottom
            val top = bounds.top
            val rx = bounds.cornerRadiusX
            val ry = bounds.cornerRadiusY
            val east = 1f to 0f
            val south = 0f to -1f
            val west = -1f to 0f
            val north = 0f to 1f

            when (side) {
                ExitSide.TOP -> {
                    builder.lineTo(right - rx, top)
                    corner(builder, right - rx to top, right to top - ry, east, south, rx, ry)
                    builder.lineTo(right, bottom + ry)
                    corner(builder, right to bottom + ry, right - rx to bottom, south, west, ry, rx)
                    builder.lineTo(left + rx, bottom)
                    corner(builder, left + rx to bottom, left to bottom + ry, west, north, rx, ry)
                    builder.lineTo(left, top - ry)
                    corner(builder, left to top - ry, left + rx to top, north, east, ry, rx)
                    builder.lineTo(entry.first, entry.second)
                }
                ExitSide.RIGHT -> {
                    builder.lineTo(right, bottom + ry)
                    corner(builder, right to bottom + ry, right - rx to bottom, south, west, ry, rx)
                    builder.lineTo(left + rx, bottom)
                    corner(builder, left + rx to bottom, left to bottom + ry, west, north, rx, ry)
                    builder.lineTo(left, top - ry)
                    corner(builder, left to top - ry, left + rx to top, north, east, ry, rx)
                    builder.lineTo(right - rx, top)
                    corner(builder, right - rx to top, right to top - ry, east, south, rx, ry)
                    builder.lineTo(entry.first, entry.second)
                }
                ExitSide.BOTTOM -> {
                    builder.lineTo(left + rx, bottom)
                    corner(builder, left + rx to bottom, left to bottom + ry, west, north, rx, ry)
                    builder.lineTo(left, top - ry)
                    corner(builder, left to top - ry, left + rx to top, north, east, ry, rx)
                    builder.lineTo(right - rx, top)
                    corner(builder, right - rx to top, right to top - ry, east, south, rx, ry)
                    builder.lineTo(right, bottom + ry)
                    corner(builder, right to bottom + ry, right - rx to bottom, south, west, ry, rx)
                    builder.lineTo(entry.first, entry.second)
                }
                ExitSide.LEFT -> {
                    builder.lineTo(left, top - ry)
                    corner(builder, left to top - ry, left + rx to top, north, east, ry, rx)
                    builder.lineTo(right - rx, top)
                    corner(builder, right - rx to top, right to top - ry, east, south, rx, ry)
                    builder.lineTo(right, bottom + ry)
                    corner(builder, right to bottom + ry, right - rx to bottom, south, west, ry, rx)
                    builder.lineTo(left + rx, bottom)
                    corner(builder, left + rx to bottom, left to bottom + ry, west, north, rx, ry)
                    builder.lineTo(entry.first, entry.second)
                }
            }
        }

        private fun corner(
            builder: PathBuilder,
            start: Pair<Float, Float>,
            end: Pair<Float, Float>,
            startTangent: Pair<Float, Float>,
            endTangent: Pair<Float, Float>,
            startRadius: Float,
            endRadius: Float
        ) {
            builder.cubicTo(
                control1X = start.first + startTangent.first * startRadius * BEZIER_CONTROL_RATIO,
                control1Y = start.second + startTangent.second * startRadius * BEZIER_CONTROL_RATIO,
                control2X = end.first - endTangent.first * endRadius * BEZIER_CONTROL_RATIO,
                control2Y = end.second - endTangent.second * endRadius * BEZIER_CONTROL_RATIO,
                endX = end.first,
                endY = end.second
            )
        }

        private fun exitPoint(
            level: LevelDefinition,
            layout: GameLayout,
            exit: Exit,
            bounds: RoadLoopBounds
        ): Pair<Float, Float> = when (exit.side) {
            ExitSide.LEFT ->
                bounds.left to (layout.boardTop - (exit.position + 0.5f) * layout.cellSize)
            ExitSide.RIGHT ->
                bounds.right to (layout.boardTop - (exit.position + 0.5f) * layout.cellSize)
            ExitSide.TOP ->
                (layout.boardLeft + (exit.position + 0.5f) * layout.cellSize) to bounds.top
            ExitSide.BOTTOM ->
                (layout.boardLeft + (exit.position + 0.5f) * layout.cellSize) to bounds.bottom
        }

        private fun vehicleCenter(
            level: LevelDefinition,
            layout: GameLayout,
            vehicle: Vehicle,
            position: Position
        ): Pair<Float, Float> = when (vehicle.orientation) {
            Orientation.HORIZONTAL ->
                (layout.boardLeft + (position.column + vehicle.length / 2f) * layout.cellSize) to
                    (layout.boardTop - (position.row + 0.5f) * layout.cellSize)
            Orientation.VERTICAL ->
                (layout.boardLeft + (position.column + 0.5f) * layout.cellSize) to
                    (layout.boardTop - (position.row + vehicle.length / 2f) * layout.cellSize)
        }

        private fun directions(side: ExitSide): FloatArray = when (side) {
            ExitSide.LEFT -> floatArrayOf(-1f, 0f, 0f, 1f)
            ExitSide.RIGHT -> floatArrayOf(1f, 0f, 0f, -1f)
            ExitSide.TOP -> floatArrayOf(0f, 1f, 1f, 0f)
            ExitSide.BOTTOM -> floatArrayOf(0f, -1f, -1f, 0f)
        }

        private fun loopTurnRadius(
            side: ExitSide,
            gate: Pair<Float, Float>,
            bounds: RoadLoopBounds
        ): Float {
            val baseRadius = min(bounds.cornerRadiusX, bounds.cornerRadiusY)
            val straightRoom = when (side) {
                ExitSide.LEFT -> bounds.top - bounds.cornerRadiusY - gate.second
                ExitSide.RIGHT -> gate.second - bounds.bottom - bounds.cornerRadiusY
                ExitSide.TOP -> bounds.right - bounds.cornerRadiusX - gate.first
                ExitSide.BOTTOM -> gate.first - bounds.left - bounds.cornerRadiusX
            }
            require(straightRoom > 0f) { "Exit must have room to join the road loop before its corner." }
            return min(baseRadius, straightRoom / 3f)
        }

        private fun offScreenDestination(
            layout: GameLayout,
            start: Pair<Float, Float>,
            direction: Pair<Float, Float>,
            vehicle: Vehicle
        ): Pair<Float, Float> {
            val longBody =
                vehicle.length * layout.cellSize * (1f - VEHICLE_INSET_RATIO * 2f)
            val margin = longBody / 2f + layout.cellSize * DESTINATION_MARGIN_CELLS
            val distanceToHorizontalEdge = when {
                direction.first > DIRECTION_EPSILON ->
                    (layout.screenWidth + margin - start.first) / direction.first
                direction.first < -DIRECTION_EPSILON ->
                    (-margin - start.first) / direction.first
                else -> Float.POSITIVE_INFINITY
            }
            val distanceToVerticalEdge = when {
                direction.second > DIRECTION_EPSILON ->
                    (layout.screenHeight + margin - start.second) / direction.second
                direction.second < -DIRECTION_EPSILON ->
                    (-margin - start.second) / direction.second
                else -> Float.POSITIVE_INFINITY
            }
            val distance = min(distanceToHorizontalEdge, distanceToVerticalEdge)
            require(distance.isFinite() && distance > 0f) {
                "The road exit direction must lead toward a screen edge."
            }
            return (start.first + direction.first * distance) to
                (start.second + direction.second * distance)
        }
    }

    private class PathBuilder(startX: Float, startY: Float, private val cellSize: Float) {
        private val samples = mutableListOf(PathSample(startX, startY, 0f))
        var distance = 0f
            private set

        fun lineTo(endX: Float, endY: Float) {
            val start = samples.last()
            val length = hypot(endX - start.x, endY - start.y)
            if (length <= DISTANCE_EPSILON) return
            val steps = maxOf(1, ceil(length / (cellSize * LINE_SAMPLE_RATIO)).toInt())
            for (step in 1..steps) {
                val progress = step.toFloat() / steps
                append(
                    start.x + (endX - start.x) * progress,
                    start.y + (endY - start.y) * progress
                )
            }
        }

        fun cubicTo(
            control1X: Float,
            control1Y: Float,
            control2X: Float,
            control2Y: Float,
            endX: Float,
            endY: Float
        ) {
            val start = samples.last()
            for (step in 1..CURVE_SAMPLES) {
                val t = step.toFloat() / CURVE_SAMPLES
                val oneMinusT = 1f - t
                val x = oneMinusT.pow(3) * start.x +
                    3f * oneMinusT.pow(2) * t * control1X +
                    3f * oneMinusT * t.pow(2) * control2X +
                    t.pow(3) * endX
                val y = oneMinusT.pow(3) * start.y +
                    3f * oneMinusT.pow(2) * t * control1Y +
                    3f * oneMinusT * t.pow(2) * control2Y +
                    t.pow(3) * endY
                append(x, y)
            }
        }

        fun build(): Pair<List<PathSample>, Float> = samples.toList() to distance

        fun truncateAt(targetDistance: Float) {
            require(targetDistance in 0f..distance)
            val lowerIndex = samples.indexOfLast { it.distance <= targetDistance }
            val start = samples[lowerIndex]
            val end = samples.getOrNull(lowerIndex + 1)
            samples.subList(lowerIndex + 1, samples.size).clear()
            if (end != null && targetDistance > start.distance) {
                val progress = (targetDistance - start.distance) / (end.distance - start.distance)
                samples += PathSample(
                    start.x + (end.x - start.x) * progress,
                    start.y + (end.y - start.y) * progress,
                    targetDistance
                )
            }
            distance = targetDistance
        }

        fun lastPoint(): Pair<Float, Float> = samples.last().let { it.x to it.y }

        fun lastDirection(): Pair<Float, Float> {
            val last = samples.last()
            val previous = samples[samples.lastIndex - 1]
            val deltaX = last.x - previous.x
            val deltaY = last.y - previous.y
            val length = hypot(deltaX, deltaY)
            check(length > DISTANCE_EPSILON)
            return (deltaX / length) to (deltaY / length)
        }

        private fun append(x: Float, y: Float) {
            val previous = samples.last()
            val segmentLength = hypot(x - previous.x, y - previous.y)
            if (segmentLength <= DISTANCE_EPSILON) return
            distance += segmentLength
            samples += PathSample(x, y, distance)
        }

        private companion object {
            const val CURVE_SAMPLES = 48
            const val DISTANCE_EPSILON = 0.0001f
            const val LINE_SAMPLE_RATIO = 0.08f
        }
    }
}

class ExitDriveSequence(
    val path: ExitDrivePath,
    private val speed: Float,
    private val solvedPauseSeconds: Float = 0.25f
) {
    var phase: ExitDrivePhase = ExitDrivePhase.PUZZLE_SOLVED
        private set
    var pose: DrivePose = path.poseAt(0f)
        private set
    var distanceTravelled: Float = 0f
        private set
    private var solvedPauseElapsed = 0f

    init {
        require(speed > 0f)
        require(solvedPauseSeconds >= 0f)
    }

    val isComplete: Boolean
        get() = phase == ExitDrivePhase.LEVEL_COMPLETE

    fun advance(deltaSeconds: Float): DrivePose {
        require(deltaSeconds >= 0f)
        if (isComplete) return pose

        var remaining = deltaSeconds
        if (phase == ExitDrivePhase.PUZZLE_SOLVED) {
            val untilMotion = solvedPauseSeconds - solvedPauseElapsed
            val pauseStep = min(remaining, untilMotion)
            solvedPauseElapsed += pauseStep
            remaining -= pauseStep
            if (solvedPauseElapsed >= solvedPauseSeconds) {
                phase = ExitDrivePhase.CAR_ENTERING_ROAD
            }
        }

        if (remaining > 0f && phase != ExitDrivePhase.PUZZLE_SOLVED) {
            distanceTravelled = (distanceTravelled + speed * remaining).coerceAtMost(path.totalDistance)
            phase = path.phaseAt(distanceTravelled)
            pose = path.poseAt(distanceTravelled)
        }
        return pose
    }
}

