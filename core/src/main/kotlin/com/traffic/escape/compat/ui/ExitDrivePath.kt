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

data class RoadCenterlinePoint(
    val x: Float,
    val y: Float
)

object DriveCollision {
    fun overlaps(
        firstPose: DrivePose,
        firstVehicle: Vehicle,
        secondPose: DrivePose,
        secondVehicle: Vehicle,
        cellSize: Float
    ): Boolean {
        val firstAngle = Math.toRadians((firstPose.rotationDegrees + 90f).toDouble())
        val secondAngle = Math.toRadians((secondPose.rotationDegrees + 90f).toDouble())
        val firstLongX = kotlin.math.cos(firstAngle).toFloat()
        val firstLongY = kotlin.math.sin(firstAngle).toFloat()
        val firstWideX = -firstLongY
        val firstWideY = firstLongX
        val secondLongX = kotlin.math.cos(secondAngle).toFloat()
        val secondLongY = kotlin.math.sin(secondAngle).toFloat()
        val secondWideX = -secondLongY
        val secondWideY = secondLongX
        val firstHalfLength = firstVehicle.length * cellSize * (1f - 2f * VEHICLE_INSET_RATIO) / 2f
        val firstHalfWidth = cellSize * (1f - 2f * VEHICLE_INSET_RATIO) / 2f
        val secondHalfLength = secondVehicle.length * cellSize * (1f - 2f * VEHICLE_INSET_RATIO) / 2f
        val secondHalfWidth = cellSize * (1f - 2f * VEHICLE_INSET_RATIO) / 2f
        val dx = secondPose.x - firstPose.x
        val dy = secondPose.y - firstPose.y

        return !separatedOnAxis(
            firstLongX, firstLongY, dx, dy,
            firstLongX, firstLongY, firstWideX, firstWideY,
            firstHalfLength, firstHalfWidth,
            secondLongX, secondLongY, secondWideX, secondWideY,
            secondHalfLength, secondHalfWidth
        ) &&
            !separatedOnAxis(
                firstWideX, firstWideY, dx, dy,
                firstLongX, firstLongY, firstWideX, firstWideY,
                firstHalfLength, firstHalfWidth,
                secondLongX, secondLongY, secondWideX, secondWideY,
                secondHalfLength, secondHalfWidth
            ) &&
            !separatedOnAxis(
                secondLongX, secondLongY, dx, dy,
                firstLongX, firstLongY, firstWideX, firstWideY,
                firstHalfLength, firstHalfWidth,
                secondLongX, secondLongY, secondWideX, secondWideY,
                secondHalfLength, secondHalfWidth
            ) &&
            !separatedOnAxis(
                secondWideX, secondWideY, dx, dy,
                firstLongX, firstLongY, firstWideX, firstWideY,
                firstHalfLength, firstHalfWidth,
                secondLongX, secondLongY, secondWideX, secondWideY,
                secondHalfLength, secondHalfWidth
            )
    }

    fun overlapsRectangle(
        pose: DrivePose,
        vehicle: Vehicle,
        cellSize: Float,
        left: Float,
        bottom: Float,
        right: Float,
        top: Float
    ): Boolean {
        val angle = Math.toRadians((pose.rotationDegrees + 90f).toDouble())
        val longAxis = kotlin.math.cos(angle).toFloat() to kotlin.math.sin(angle).toFloat()
        val wideAxis = -longAxis.second to longAxis.first
        val halfLength = vehicle.length * cellSize * (1f - 2f * VEHICLE_INSET_RATIO) / 2f
        val halfWidth = cellSize * (1f - 2f * VEHICLE_INSET_RATIO) / 2f
        val halfBoardWidth = (right - left) / 2f
        val halfBoardHeight = (top - bottom) / 2f
        val centerX = (left + right) / 2f
        val centerY = (bottom + top) / 2f
        val dx = centerX - pose.x
        val dy = centerY - pose.y

        return listOf(longAxis, wideAxis, 1f to 0f, 0f to 1f).none { axis ->
            val distance = kotlin.math.abs(dx * axis.first + dy * axis.second)
            val vehicleRadius = halfLength * kotlin.math.abs(longAxis.first * axis.first + longAxis.second * axis.second) +
                halfWidth * kotlin.math.abs(wideAxis.first * axis.first + wideAxis.second * axis.second)
            val boardRadius = halfBoardWidth * kotlin.math.abs(axis.first) +
                halfBoardHeight * kotlin.math.abs(axis.second)
            distance >= vehicleRadius + boardRadius
        }
    }

    private fun separatedOnAxis(
        axisX: Float,
        axisY: Float,
        dx: Float,
        dy: Float,
        firstLongX: Float,
        firstLongY: Float,
        firstWideX: Float,
        firstWideY: Float,
        firstHalfLength: Float,
        firstHalfWidth: Float,
        secondLongX: Float,
        secondLongY: Float,
        secondWideX: Float,
        secondWideY: Float,
        secondHalfLength: Float,
        secondHalfWidth: Float
    ): Boolean {
        val distance = kotlin.math.abs(dx * axisX + dy * axisY)
        val firstRadius = firstHalfLength *
            kotlin.math.abs(firstLongX * axisX + firstLongY * axisY) +
            firstHalfWidth * kotlin.math.abs(firstWideX * axisX + firstWideY * axisY)
        val secondRadius = secondHalfLength *
            kotlin.math.abs(secondLongX * axisX + secondLongY * axisY) +
            secondHalfWidth * kotlin.math.abs(secondWideX * axisX + secondWideY * axisY)
        return distance >= firstRadius + secondRadius
    }

    private const val VEHICLE_INSET_RATIO = 0.075f
}

class ExitDrivePath private constructor(
    private val samples: List<PathSample>,
    val exitSide: ExitSide,
    val mergeHoldDistance: Float,
    val entryDistance: Float,
    val parkingClearDistance: Float,
    val loopOrder: Float,
    val loopCircumference: Float,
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
        val currentHeading = headingBetween(start, end)
        val previousHeading = if (low > 0) {
            headingBetween(samples[low - 1], start)
        } else {
            currentHeading
        }
        val nextHeading = if (high < samples.lastIndex) {
            headingBetween(end, samples[high + 1])
        } else {
            currentHeading
        }
        val startHeading = interpolateHeading(previousHeading, currentHeading, 0.5f)
        val endHeading = interpolateHeading(currentHeading, nextHeading, 0.5f)
        val heading = interpolateHeading(startHeading, endHeading, progress)
        return DrivePose(
            x = start.x + (end.x - start.x) * progress,
            y = start.y + (end.y - start.y) * progress,
            rotationDegrees = heading - 90f
        )
    }

    private fun headingBetween(start: PathSample, end: PathSample): Float =
        Math.toDegrees(atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())).toFloat()

    private fun interpolateHeading(from: Float, to: Float, progress: Float): Float {
        var delta = (to - from) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return from + delta * progress
    }

    fun entryRoadPoints(maxStepDistance: Float): List<RoadCenterlinePoint> =
        roadPointsBetween(mergeHoldDistance, entryDistance, maxStepDistance)

    fun departureRoadPoints(maxStepDistance: Float): List<RoadCenterlinePoint> =
        roadPointsBetween(loopExitDistance, totalDistance, maxStepDistance)

    private fun roadPointsBetween(
        startDistance: Float,
        endDistance: Float,
        maxStepDistance: Float
    ): List<RoadCenterlinePoint> {
        require(maxStepDistance > 0f)
        val distance = endDistance - startDistance
        val steps = maxOf(1, ceil(distance / maxStepDistance).toInt())
        return (0..steps).map { step ->
            val pose = poseAt(startDistance + distance * step / steps)
            RoadCenterlinePoint(pose.x, pose.y)
        }
    }

    internal data class PathSample(val x: Float, val y: Float, val distance: Float)

    companion object {
        private const val BEZIER_CONTROL_RATIO = 0.5522848f
        private const val CURVE_SAMPLES = 48
        private const val DESTINATION_MARGIN_CELLS = 0.2f
        private const val VEHICLE_INSET_RATIO = 0.075f
        private const val LOOP_COMPLETION_RATIO = 1f
        private const val ENTRY_NORMAL_CONTROL_RATIO = 0.24f
        private const val ENTRY_TANGENT_CONTROL_RATIO = 0.66f
        private const val DIRECTION_EPSILON = 0.0001f

        fun create(
            level: LevelDefinition,
            layout: GameLayout,
            exit: Exit,
            vehicle: Vehicle,
            startPosition: Position,
            projection: IsometricProjection? = null
        ): ExitDrivePath {
            require(exit in level.exits) { "Exit must belong to this level." }
            require(level.schemaVersion < 3 || exit.side == vehicle.frontSide) {
                "A vehicle must leave through its configured front."
            }
            val geometry = RoadEnvironmentLayout.loopBounds(layout)
            val (normalX, normalY, tangentX, tangentY) = directions(exit.side)
            val gate = exitPoint(layout, exit, geometry)
            val halfBodyLength = vehicle.length * layout.cellSize * (1f - 2f * VEHICLE_INSET_RATIO) / 2f
            val boardEdge = when (exit.side) {
                ExitSide.LEFT -> layout.boardLeft
                ExitSide.RIGHT -> layout.boardRight
                ExitSide.TOP -> layout.boardTop
                ExitSide.BOTTOM -> layout.boardBottom
            }
            val gateCoordinate = when (exit.side) {
                ExitSide.LEFT, ExitSide.RIGHT -> gate.first
                ExitSide.TOP, ExitSide.BOTTOM -> gate.second
            }
            val approachDistance = kotlin.math.abs(gateCoordinate - boardEdge)
            val maxTurnRadius = (
                approachDistance - halfBodyLength - layout.cellSize * 0.08f
                ).coerceAtLeast(layout.cellSize * 0.04f)
            val turnRadius = min(
                loopTurnRadius(exit.side, gate, geometry, layout.cellSize),
                maxTurnRadius
            )
            val approachStart = gate.first - normalX * approachDistance to
                gate.second - normalY * approachDistance
            val loopEntry = gate.first - tangentX * turnRadius to
                gate.second - tangentY * turnRadius
            val start = vehicleCenter(layout, vehicle, startPosition)
            val builder = PathBuilder(start.first, start.second, layout.cellSize)

            builder.lineTo(approachStart.first, approachStart.second)
            val mergeHoldDistance = builder.distance
            val entryNormalControlDistance = approachDistance * ENTRY_NORMAL_CONTROL_RATIO
            val entryTangentControlDistance = approachDistance * ENTRY_TANGENT_CONTROL_RATIO
            builder.cubicTo(
                control1X = approachStart.first + normalX * entryNormalControlDistance,
                control1Y = approachStart.second + normalY * entryNormalControlDistance,
                control2X = loopEntry.first - tangentX * entryTangentControlDistance,
                control2Y = loopEntry.second - tangentY * entryTangentControlDistance,
                endX = loopEntry.first,
                endY = loopEntry.second
            )
            val entryDistance = builder.distance

            appendOneCircuit(builder, exit.side, loopEntry, geometry)
            val fullLoopDistance = builder.distance - entryDistance
            val loopExitDistance = (entryDistance + fullLoopDistance * LOOP_COMPLETION_RATIO)
                .coerceAtMost(builder.distance)
            builder.truncateAt(loopExitDistance)
            val loopExitPoint = builder.lastPoint()
            val loopExitDirection = builder.lastDirection()
            val departureDirection = normalX to normalY
            val departurePoint = appendDepartureTurn(
                builder,
                loopExitPoint,
                loopExitDirection,
                departureDirection,
                turnRadius
            )
            val destination = offScreenDestination(
                layout,
                departurePoint,
                departureDirection,
                vehicle,
                projection
            )
            builder.lineTo(destination.first, destination.second)

            val (samples, totalDistance) = builder.build()
            val parkingClearDistance = samples.withIndex().firstOrNull { (index, sample) ->
                if (sample.distance > entryDistance) return@firstOrNull false
                val next = samples.getOrNull(index + 1) ?: sample
                val heading = atan2((next.y - sample.y).toDouble(), (next.x - sample.x).toDouble())
                    .let { Math.toDegrees(it).toFloat() - 90f }
                !DriveCollision.overlapsRectangle(
                    DrivePose(sample.x, sample.y, heading),
                    vehicle,
                    layout.cellSize,
                    layout.boardLeft,
                    layout.boardBottom,
                    layout.boardRight,
                    layout.boardTop
                )
            }?.value?.distance ?: entryDistance
            val loopOrder = clockwiseLoopOrder(exit.side, loopEntry, geometry)
            return ExitDrivePath(
                samples = samples,
                exitSide = exit.side,
                mergeHoldDistance = mergeHoldDistance,
                entryDistance = entryDistance,
                parkingClearDistance = parkingClearDistance,
                loopOrder = loopOrder,
                loopCircumference = fullLoopDistance,
                loopExitDistance = loopExitDistance,
                fullLoopDistance = fullLoopDistance,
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
            turnRadius: Float
        ): Pair<Float, Float> {
            val radius = turnRadius
            val endX = start.first + incomingDirection.first * radius + departureDirection.first * radius
            val endY = start.second + incomingDirection.second * radius + departureDirection.second * radius
            val controlDistance = radius * BEZIER_CONTROL_RATIO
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
            layout: GameLayout,
            exit: Exit,
            bounds: RoadLoopBounds
        ): Pair<Float, Float> = when (exit.side) {
            ExitSide.LEFT -> bounds.left to (layout.boardTop - (exit.position + 0.5f) * layout.cellSize)
            ExitSide.RIGHT -> bounds.right to (layout.boardTop - (exit.position + 0.5f) * layout.cellSize)
            ExitSide.TOP -> (layout.boardLeft + (exit.position + 0.5f) * layout.cellSize) to bounds.top
            ExitSide.BOTTOM -> (layout.boardLeft + (exit.position + 0.5f) * layout.cellSize) to bounds.bottom
        }

        private fun vehicleCenter(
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
            bounds: RoadLoopBounds,
            cellSize: Float
        ): Float {
            val baseRadius = min(bounds.cornerRadiusX, bounds.cornerRadiusY)
            val straightRoom = when (side) {
                ExitSide.LEFT -> bounds.top - bounds.cornerRadiusY - gate.second
                ExitSide.RIGHT -> gate.second - bounds.bottom - bounds.cornerRadiusY
                ExitSide.TOP -> bounds.right - bounds.cornerRadiusX - gate.first
                ExitSide.BOTTOM -> gate.first - bounds.left - bounds.cornerRadiusX
            }
            return min(baseRadius, maxOf(cellSize * 0.12f, straightRoom / 3f))
        }

        private fun clockwiseLoopOrder(
            side: ExitSide,
            entry: Pair<Float, Float>,
            bounds: RoadLoopBounds
        ): Float {
            val width = bounds.right - bounds.left
            val height = bounds.top - bounds.bottom
            return when (side) {
                ExitSide.TOP -> entry.first - bounds.left
                ExitSide.RIGHT -> width + bounds.top - entry.second
                ExitSide.BOTTOM -> width + height + bounds.right - entry.first
                ExitSide.LEFT -> width * 2f + height + entry.second - bounds.bottom
            }
        }

        private fun offScreenDestination(
            layout: GameLayout,
            start: Pair<Float, Float>,
            direction: Pair<Float, Float>,
            vehicle: Vehicle,
            projection: IsometricProjection?
        ): Pair<Float, Float> {
            val bodyLength = vehicle.length * layout.cellSize * (1f - 2f * VEHICLE_INSET_RATIO)
            val margin = bodyLength / 2f + layout.cellSize * DESTINATION_MARGIN_CELLS
            val horizontalDistance = when {
                direction.first > DIRECTION_EPSILON ->
                    (layout.screenWidth + margin - start.first) / direction.first
                direction.first < -DIRECTION_EPSILON ->
                    (-margin - start.first) / direction.first
                else -> Float.POSITIVE_INFINITY
            }
            val verticalDistance = when {
                direction.second > DIRECTION_EPSILON ->
                    (layout.screenHeight + margin - start.second) / direction.second
                direction.second < -DIRECTION_EPSILON ->
                    (-margin - start.second) / direction.second
                else -> Float.POSITIVE_INFINITY
            }
            val worldDistance = min(horizontalDistance, verticalDistance)
            val projectedDistance = projection?.let {
                val projectedStart = it.project(start.first, start.second)
                val projectedDirection = it.projectDirection(direction.first, direction.second)
                val projectedRadius = it.projectedBoundsRadius(bodyLength / 2f, layout.cellSize / 2f)
                val projectedMarginX = projectedRadius.x +
                    it.fitScale * layout.cellSize * DESTINATION_MARGIN_CELLS
                val projectedMarginY = projectedRadius.y +
                    it.fitScale * layout.cellSize * DESTINATION_MARGIN_CELLS
                val distanceToHorizontalEdge = when {
                    projectedDirection.x > DIRECTION_EPSILON ->
                        (layout.screenWidth + projectedMarginX - projectedStart.x) / projectedDirection.x
                    projectedDirection.x < -DIRECTION_EPSILON ->
                        (-projectedMarginX - projectedStart.x) / projectedDirection.x
                    else -> Float.POSITIVE_INFINITY
                }
                val distanceToVerticalEdge = when {
                    projectedDirection.y > DIRECTION_EPSILON ->
                        (layout.screenHeight + projectedMarginY - projectedStart.y) / projectedDirection.y
                    projectedDirection.y < -DIRECTION_EPSILON ->
                        (-projectedMarginY - projectedStart.y) / projectedDirection.y
                    else -> Float.POSITIVE_INFINITY
                }
                min(distanceToHorizontalEdge, distanceToVerticalEdge)
            } ?: 0f
            val distance = maxOf(worldDistance, projectedDistance)
            require(distance.isFinite() && distance > 0f) {
                "The road exit direction must lead toward a screen edge."
            }
            return start.first + direction.first * distance to
                start.second + direction.second * distance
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
            val index = samples.indexOfLast { it.distance <= targetDistance }
            val start = samples[index]
            val end = samples.getOrNull(index + 1)
            samples.subList(index + 1, samples.size).clear()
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
    private val speed: Float
) {
    var phase: ExitDrivePhase = path.phaseAt(0f)
        private set
    var pose: DrivePose = path.poseAt(0f)
        private set
    var distanceTravelled: Float = 0f
        private set
    private var elapsedSeconds = 0f
    private val durationSeconds = path.totalDistance / speed * 2f

    init {
        require(speed > 0f)
    }

    val isComplete: Boolean
        get() = phase == ExitDrivePhase.LEVEL_COMPLETE

    val hasLeftParking: Boolean
        get() = distanceTravelled >= path.parkingClearDistance

    fun previewPose(deltaSeconds: Float): DrivePose {
        return path.poseAt(previewDistance(deltaSeconds))
    }

    fun previewDistance(deltaSeconds: Float): Float {
        require(deltaSeconds >= 0f)
        return distanceAt(elapsedSeconds + deltaSeconds)
    }

    fun advance(deltaSeconds: Float): DrivePose {
        require(deltaSeconds >= 0f)
        if (isComplete) return pose
        return advanceToDistance(previewDistance(deltaSeconds))
    }

    fun advanceToDistance(distance: Float): DrivePose {
        require(distance in distanceTravelled..path.totalDistance)
        val progress = (distance / path.totalDistance).coerceIn(0f, 1f)
        elapsedSeconds = inverseSmoothstep(progress) * durationSeconds
        distanceTravelled = distance
        pose = path.poseAt(distanceTravelled)
        phase = path.phaseAt(distanceTravelled)
        return pose
    }

    private fun distanceAt(elapsed: Float): Float {
        val progress = (elapsed / durationSeconds).coerceIn(0f, 1f)
        return path.totalDistance * smoothstep(progress)
    }

    private fun inverseSmoothstep(value: Float): Float {
        var low = 0f
        var high = 1f
        repeat(INVERSE_STEPS) {
            val middle = (low + high) / 2f
            if (smoothstep(middle) < value) low = middle else high = middle
        }
        return (low + high) / 2f
    }

    private fun smoothstep(value: Float): Float =
        value * value * (3f - 2f * value)

    private companion object {
        const val INVERSE_STEPS = 24
    }
}

data class ActiveExitDrive(
    val vehicleId: String,
    val vehicle: Vehicle,
    val sequence: ExitDriveSequence
)

object ExitDriveSafety {
    fun advance(drives: List<ActiveExitDrive>, deltaSeconds: Float, cellSize: Float) {
        require(deltaSeconds >= 0f)
        var index = 0
        while (index < drives.size) {
            val drive = drives[index]
            val sequence = drive.sequence
            val leaderIndex = queueLeaderIndex(drives, index)
            if (leaderIndex >= 0) {
                val leader = drives[leaderIndex]
                if (!leader.sequence.isComplete) {
                    index++
                    continue
                }
            }
            val candidateDistance = sequence.previewDistance(deltaSeconds)
            val candidatePose = sequence.path.poseAt(candidateDistance)
            var collision = false
            var otherIndex = 0
            while (otherIndex < drives.size && !collision) {
                if (otherIndex != index && !drives[otherIndex].sequence.isComplete) {
                    val other = drives[otherIndex]
                    collision = DriveCollision.overlaps(
                        candidatePose,
                        drive.vehicle,
                        other.sequence.pose,
                        other.vehicle,
                        cellSize
                    )
                }
                otherIndex++
            }
            if (!collision) {
                sequence.advanceToDistance(candidateDistance)
            }
            index++
        }
    }

    private fun queueLeaderIndex(drives: List<ActiveExitDrive>, followerIndex: Int): Int {
        val follower = drives[followerIndex]
        var leaderIndex = -1
        var index = 0
        while (index < drives.size) {
            if (index != followerIndex) {
                val candidate = drives[index]
                if (candidate.sequence.path.exitSide == follower.sequence.path.exitSide &&
                    precedes(candidate, follower)
                ) {
                    if (leaderIndex < 0 || precedes(drives[leaderIndex], candidate)) {
                        leaderIndex = index
                    }
                }
            }
            index++
        }
        return leaderIndex
    }

    private fun precedes(first: ActiveExitDrive, second: ActiveExitDrive): Boolean {
        val order = first.sequence.path.loopOrder.compareTo(second.sequence.path.loopOrder)
        return order > 0 || (order == 0 && first.vehicleId < second.vehicleId)
    }

}
