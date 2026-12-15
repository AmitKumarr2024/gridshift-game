package com.traffic.escape.compat.ui

import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min

enum class ExitDrivePhase {
    CAR_ENTERING_ROAD,
    CAR_DEPARTING,
    RETURNING_TO_PARKING,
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
    val exit: Exit,
    val exitSide: ExitSide,
    val parkingAccessDistance: Float,
    val networkDistance: Float,
    val parkingClearDistance: Float,
    val queueDistanceToNetwork: Float,
    val totalDistance: Float,
    val parkingAccessPoint: Pair<Float, Float>,
    val networkPoint: Pair<Float, Float>,
    val departureDirection: Pair<Float, Float>,
    val destination: Pair<Float, Float>,
    val roadWidth: Float
) {
    private val corridorCache = ConcurrentHashMap<ExitDrivePath, CorridorResult>()

    fun phaseAt(distance: Float): ExitDrivePhase = when {
        distance >= totalDistance -> ExitDrivePhase.LEVEL_COMPLETE
        distance < parkingClearDistance -> ExitDrivePhase.CAR_ENTERING_ROAD
        else -> ExitDrivePhase.CAR_DEPARTING
    }

    fun poseAt(distance: Float): DrivePose = interpolatedPoseAt(samples, distance)

    fun roadCenterlinePoints(maxStepDistance: Float): List<RoadCenterlinePoint> =
        roadPointsBetween(parkingAccessDistance, totalDistance, maxStepDistance)

    internal fun sharesDepartureCorridor(other: ExitDrivePath, cellSize: Float): Boolean {
        return sharedCorridor(other, cellSize) != null
    }

    internal fun sharedCorridor(other: ExitDrivePath, cellSize: Float): SharedCorridor? {
        corridorCache[other]?.let { return it.corridor }
        val tolerance = (roadWidth + other.roadWidth) / 2f
        val otherDistances = other.samples.filter { it.distance >= other.parkingAccessDistance }
        val bucketSize = maxOf(tolerance, cellSize * 0.25f)
        val otherBuckets = otherDistances.groupBy { sample ->
            floor(sample.x / bucketSize).toInt() to floor(sample.y / bucketSize).toInt()
        }
        var thisStart: Float? = null
        var otherStart: Float? = null
        samples.asSequence()
            .filter { it.distance >= parkingAccessDistance }
            .forEach { first ->
                val bucketX = floor(first.x / bucketSize).toInt()
                val bucketY = floor(first.y / bucketSize).toInt()
                for (offsetX in -1..1) {
                    for (offsetY in -1..1) {
                        otherBuckets[bucketX + offsetX to bucketY + offsetY]
                            .orEmpty()
                            .forEach { second ->
                                if (hypot(first.x - second.x, first.y - second.y) <= tolerance) {
                                    thisStart = thisStart?.let { minOf(it, first.distance) } ?: first.distance
                                    otherStart = otherStart?.let { minOf(it, second.distance) } ?: second.distance
                                }
                            }
                }
            }
        }
        val shared = SharedCorridor(
            thisStartDistance = minOf(thisStart ?: queueDistanceToNetwork, queueDistanceToNetwork),
            thisEndDistance = totalDistance,
            otherStartDistance = minOf(otherStart ?: other.queueDistanceToNetwork, other.queueDistanceToNetwork),
            otherEndDistance = other.totalDistance
        )
        val result = CorridorResult(shared)
        corridorCache.putIfAbsent(other, result)
        other.corridorCache.putIfAbsent(this, CorridorResult(shared?.reversed()))
        return corridorCache[other]?.corridor ?: shared
    }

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

    internal data class SharedCorridor(
        val thisStartDistance: Float,
        val thisEndDistance: Float,
        val otherStartDistance: Float,
        val otherEndDistance: Float
    ) {
        fun reversed() = SharedCorridor(
            thisStartDistance = otherStartDistance,
            thisEndDistance = otherEndDistance,
            otherStartDistance = thisStartDistance,
            otherEndDistance = thisEndDistance
        )
    }

    private data class CorridorResult(val corridor: SharedCorridor?)

    companion object {
        private const val DESTINATION_MARGIN_CELLS = 0.2f
        private const val HUD_CLEARANCE_CELLS = 0.2f
        private const val TURN_RADIUS_CELL_RATIO = 0.2f
        private const val VEHICLE_INSET_RATIO = 0.075f
        private const val DIRECTION_EPSILON = 0.0001f

        private fun interpolatedPoseAt(
            samples: List<PathSample>,
            distance: Float
        ): DrivePose {
            val targetDistance = distance.coerceIn(0f, samples.last().distance)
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

        fun create(
            level: LevelDefinition,
            layout: GameLayout,
            exit: Exit,
            vehicle: Vehicle,
            startPosition: Position,
            projection: WorldProjection? = null
        ): ExitDrivePath {
            require(exit in level.parkingAccesses) { "Parking access must belong to this level." }
            require(level.schemaVersion < 3 || level.schemaVersion >= 5 ||
                exit.side == vehicle.frontSide
            ) {
                "A vehicle must leave through its configured front."
            }
            val access = parkingAccessPoint(layout, exit)
            val start = vehicleCenter(layout, vehicle, startPosition)
            val metrics = RoadEnvironmentLayout.roadMetrics(layout)
            val radius = min(
                metrics.roadWidth * 0.25f,
                layout.cellSize * TURN_RADIUS_CELL_RATIO
            )
            val candidates = RoadNetworkLayout.outletSides(exit, layout).map { outletSide ->
                createCandidate(
                    level,
                    layout,
                    exit,
                    vehicle,
                    startPosition,
                    projection,
                    metrics,
                    radius,
                    start,
                    access,
                    outletSide
                )
            }
            val selected = candidates.firstOrNull { candidate ->
                projection == null || routeClearsHud(candidate, projection, layout, vehicle, metrics)
            } ?: throw IllegalArgumentException(
                "No road route from parking access $exit clears the HUD at " +
                    "${layout.screenWidth}x${layout.screenHeight}."
            )
            val parkingClearDistance = selected.samples.firstOrNull { sample ->
                !DriveCollision.overlapsRectangle(
                    interpolatedPoseAt(selected.samples, sample.distance),
                    vehicle,
                    layout.cellSize,
                    layout.boardLeft,
                    layout.boardBottom,
                    layout.boardRight,
                    layout.boardTop
                )
            }?.distance ?: selected.parkingAccessDistance
            return ExitDrivePath(
                samples = selected.samples,
                exit = exit,
                exitSide = exit.side,
                parkingAccessDistance = selected.parkingAccessDistance,
                networkDistance = selected.networkDistance,
                parkingClearDistance = parkingClearDistance,
                queueDistanceToNetwork = selected.queueDistanceToNetwork,
                totalDistance = selected.totalDistance,
                parkingAccessPoint = access,
                networkPoint = selected.networkPoint,
                departureDirection = selected.departureDirection,
                destination = selected.destination,
                roadWidth = metrics.roadWidth
            )
        }

        private fun createCandidate(
            level: LevelDefinition,
            layout: GameLayout,
            exit: Exit,
            vehicle: Vehicle,
            startPosition: Position,
            projection: WorldProjection?,
            metrics: RoadSurfaceMetrics,
            radius: Float,
            start: Pair<Float, Float>,
            access: Pair<Float, Float>,
            outletSide: ExitSide
        ): PathCandidate {
            val direction = when (outletSide) {
                ExitSide.LEFT -> -1f to 0f
                ExitSide.RIGHT -> 1f to 0f
                ExitSide.TOP -> 0f to 1f
                ExitSide.BOTTOM -> 0f to -1f
            }
            val route = RoadNetworkLayout.routeToOutlet(level, layout, exit, outletSide)
            val junction = route[route.lastIndex - 1]
            val networkPoint = RoadCenterlinePoint(
                junction.x + direction.first * radius,
                junction.y + direction.second * radius
            )
            val destination = offScreenDestination(
                layout,
                networkPoint.x to networkPoint.y,
                direction,
                vehicle,
                projection
            )
            val centerline = route.dropLast(1).map { it.x to it.y } + listOf(destination)
            val builder = PathBuilder(start.first, start.second, layout.cellSize)
            builder.roundedPolyline(listOf(start) + centerline, radius)
            val parkingAccessDistance = builder.distanceAt(access)
            val networkDistance = builder.distanceAt(networkPoint.x to networkPoint.y)
            val queueDistanceToNetwork = networkDistance
            builder.lineTo(destination.first, destination.second)
            val (samples, totalDistance) = builder.build()
            return PathCandidate(
                samples = samples,
                totalDistance = totalDistance,
                parkingAccessDistance = parkingAccessDistance,
                networkDistance = networkDistance,
                queueDistanceToNetwork = queueDistanceToNetwork,
                networkPoint = networkPoint.x to networkPoint.y,
                departureDirection = direction,
                destination = destination
            )
        }

        private fun routeClearsHud(
            candidate: PathCandidate,
            projection: WorldProjection,
            layout: GameLayout,
            vehicle: Vehicle,
            metrics: RoadSurfaceMetrics
        ): Boolean {
            val controls = GameControlsLayout.create(layout.screenWidth, layout.screenHeight)
            val hudBounds = GameHudLayout.create(layout, controls).reservedBounds.map { bounds ->
                DecorationBounds(bounds.left, bounds.bottom, bounds.right, bounds.top)
            }
            val halfLength = vehicle.length * layout.cellSize *
                (1f - 2f * VEHICLE_INSET_RATIO) / 2f
            val halfWidth = layout.cellSize * (1f - 2f * VEHICLE_INSET_RATIO) / 2f
            val vehicleRadius = projection.projectedBoundsRadius(halfLength, halfWidth)
            val roadRadiusWorld = metrics.roadWidth / 2f + metrics.curbWidth +
                metrics.sidewalkWidth + layout.cellSize * HUD_CLEARANCE_CELLS
            val roadRadius = projection.projectedBoundsRadius(roadRadiusWorld, roadRadiusWorld)
            val radiusX = maxOf(vehicleRadius.x, roadRadius.x)
            val radiusY = maxOf(vehicleRadius.y, roadRadius.y)
            return candidate.samples.asSequence()
                .filter { it.distance >= candidate.parkingAccessDistance }
                .none { sample ->
                    val point = projection.project(sample.x, sample.y)
                    val bounds = DecorationBounds(
                        point.x - radiusX,
                        point.y - radiusY,
                        point.x + radiusX,
                        point.y + radiusY
                    )
                    hudBounds.any(bounds::intersects)
                }
        }

        private data class PathCandidate(
            val samples: List<PathSample>,
            val totalDistance: Float,
            val parkingAccessDistance: Float,
            val networkDistance: Float,
            val queueDistanceToNetwork: Float,
            val networkPoint: Pair<Float, Float>,
            val departureDirection: Pair<Float, Float>,
            val destination: Pair<Float, Float>
        )

        private fun parkingAccessPoint(layout: GameLayout, exit: Exit): Pair<Float, Float> =
            when (exit.side) {
                ExitSide.LEFT ->
                    layout.boardLeft to (layout.boardTop - (exit.position + 0.5f) * layout.cellSize)
                ExitSide.RIGHT ->
                    layout.boardRight to (layout.boardTop - (exit.position + 0.5f) * layout.cellSize)
                ExitSide.TOP ->
                    (layout.boardLeft + (exit.position + 0.5f) * layout.cellSize) to layout.boardTop
                ExitSide.BOTTOM ->
                    (layout.boardLeft + (exit.position + 0.5f) * layout.cellSize) to layout.boardBottom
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

        private fun offScreenDestination(
            layout: GameLayout,
            start: Pair<Float, Float>,
            direction: Pair<Float, Float>,
            vehicle: Vehicle,
            projection: WorldProjection?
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

        fun distanceAt(point: Pair<Float, Float>): Float {
            var nearestDistance = 0f
            var nearestSquaredDistance = Float.POSITIVE_INFINITY
            for (index in 0 until samples.lastIndex) {
                val start = samples[index]
                val end = samples[index + 1]
                val deltaX = end.x - start.x
                val deltaY = end.y - start.y
                val segmentLengthSquared = deltaX * deltaX + deltaY * deltaY
                val progress = if (segmentLengthSquared <= DISTANCE_EPSILON) {
                    0f
                } else {
                    (((point.first - start.x) * deltaX + (point.second - start.y) * deltaY) /
                        segmentLengthSquared).coerceIn(0f, 1f)
                }
                val offsetX = point.first - (start.x + deltaX * progress)
                val offsetY = point.second - (start.y + deltaY * progress)
                val squaredDistance = offsetX * offsetX + offsetY * offsetY
                if (squaredDistance < nearestSquaredDistance) {
                    nearestSquaredDistance = squaredDistance
                    nearestDistance = start.distance + (end.distance - start.distance) * progress
                }
            }
            return nearestDistance
        }

        fun roundedPolyline(points: List<Pair<Float, Float>>, radius: Float) {
            require(points.size >= 2)
            require(radius >= 0f)
            lineTo(points.first().first, points.first().second)
            for (index in 1 until points.lastIndex) {
                val previous = points[index - 1]
                val corner = points[index]
                val next = points[index + 1]
                val incomingX = previous.first - corner.first
                val incomingY = previous.second - corner.second
                val outgoingX = next.first - corner.first
                val outgoingY = next.second - corner.second
                val incomingLength = hypot(incomingX, incomingY)
                val outgoingLength = hypot(outgoingX, outgoingY)
                val cross = incomingX * outgoingY - incomingY * outgoingX
                val dot = incomingX * outgoingX + incomingY * outgoingY
                if (
                    radius <= DISTANCE_EPSILON ||
                    incomingLength <= DISTANCE_EPSILON ||
                    outgoingLength <= DISTANCE_EPSILON ||
                    kotlin.math.abs(cross) <= DISTANCE_EPSILON ||
                    dot < 0f
                ) {
                    lineTo(corner.first, corner.second)
                    continue
                }
                val turnDistance = min(radius, min(incomingLength, outgoingLength) * 0.45f)
                val incomingUnitX = incomingX / incomingLength
                val incomingUnitY = incomingY / incomingLength
                val outgoingUnitX = outgoingX / outgoingLength
                val outgoingUnitY = outgoingY / outgoingLength
                val curveStartX = corner.first + incomingUnitX * turnDistance
                val curveStartY = corner.second + incomingUnitY * turnDistance
                val curveEndX = corner.first + outgoingUnitX * turnDistance
                val curveEndY = corner.second + outgoingUnitY * turnDistance
                val controlDistance = turnDistance * TURN_CONTROL_RATIO
                lineTo(curveStartX, curveStartY)
                cubicTo(
                    control1X = curveStartX - incomingUnitX * controlDistance,
                    control1Y = curveStartY - incomingUnitY * controlDistance,
                    control2X = curveEndX - outgoingUnitX * controlDistance,
                    control2Y = curveEndY - outgoingUnitY * controlDistance,
                    endX = curveEndX,
                    endY = curveEndY
                )
            }
            lineTo(points.last().first, points.last().second)
        }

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
                val x = oneMinusT * oneMinusT * oneMinusT * start.x +
                    3f * oneMinusT * oneMinusT * t * control1X +
                    3f * oneMinusT * t * t * control2X +
                    t * t * t * endX
                val y = oneMinusT * oneMinusT * oneMinusT * start.y +
                    3f * oneMinusT * oneMinusT * t * control1Y +
                    3f * oneMinusT * t * t * control2Y +
                    t * t * t * endY
                append(x, y)
            }
        }

        private companion object {
            const val CURVE_SAMPLES = 32
            const val DISTANCE_EPSILON = 0.0001f
            const val LINE_SAMPLE_RATIO = 0.08f
            const val TURN_CONTROL_RATIO = 0.5522848f
        }

        fun build(): Pair<List<PathSample>, Float> = samples.toList() to distance

        private fun append(x: Float, y: Float) {
            val previous = samples.last()
            val segmentLength = hypot(x - previous.x, y - previous.y)
            if (segmentLength <= DISTANCE_EPSILON) return
            distance += segmentLength
            samples += PathSample(x, y, distance)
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
    private var returningToParking = false
    private var returnStartDistance = 0f
    private var returnElapsedSeconds = 0f
    private var returnDurationSeconds = 0f

    init {
        require(speed > 0f)
    }

    val isComplete: Boolean
        get() = phase == ExitDrivePhase.LEVEL_COMPLETE

    val hasLeftParking: Boolean
        get() = !returningToParking && distanceTravelled >= path.parkingClearDistance

    val isReturningToParking: Boolean
        get() = returningToParking

    val hasReturnedToParking: Boolean
        get() = returningToParking && distanceTravelled <= DISTANCE_EPSILON

    fun previewPose(deltaSeconds: Float): DrivePose {
        return path.poseAt(previewDistance(deltaSeconds))
    }

    fun previewDistance(deltaSeconds: Float): Float {
        require(deltaSeconds >= 0f)
        return if (returningToParking) {
            returnDistanceAt(returnElapsedSeconds + deltaSeconds)
        } else {
            distanceAt(elapsedSeconds + deltaSeconds)
        }
    }

    fun advance(deltaSeconds: Float): DrivePose {
        require(deltaSeconds >= 0f)
        if (isComplete) return pose
        return advanceToDistance(previewDistance(deltaSeconds))
    }

    fun startReturnToParking() {
        if (returningToParking || isComplete) return
        returningToParking = true
        returnStartDistance = distanceTravelled
        returnElapsedSeconds = 0f
        returnDurationSeconds = if (returnStartDistance <= DISTANCE_EPSILON) {
            0f
        } else {
            returnStartDistance / speed * 2f
        }
        phase = ExitDrivePhase.RETURNING_TO_PARKING
    }

    fun advanceToDistance(distance: Float): DrivePose {
        if (returningToParking) {
            require(distance in 0f..distanceTravelled)
            val progress = if (returnStartDistance <= DISTANCE_EPSILON) {
                1f
            } else {
                1f - distance / returnStartDistance
            }
            returnElapsedSeconds = inverseSmoothstep(progress) * returnDurationSeconds
            phase = ExitDrivePhase.RETURNING_TO_PARKING
        } else {
            require(distance in distanceTravelled..path.totalDistance)
            val progress = (distance / path.totalDistance).coerceIn(0f, 1f)
            elapsedSeconds = inverseSmoothstep(progress) * durationSeconds
            phase = path.phaseAt(distance)
        }
        distanceTravelled = distance
        pose = path.poseAt(distanceTravelled)
        return pose
    }

    private fun distanceAt(elapsed: Float): Float {
        val progress = (elapsed / durationSeconds).coerceIn(0f, 1f)
        return path.totalDistance * smoothstep(progress)
    }

    private fun returnDistanceAt(elapsed: Float): Float {
        if (returnStartDistance <= DISTANCE_EPSILON) return 0f
        val progress = (elapsed / returnDurationSeconds).coerceIn(0f, 1f)
        return returnStartDistance * (1f - smoothstep(progress))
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
        const val DISTANCE_EPSILON = 0.0001f
        const val INVERSE_STEPS = 24
    }
}

data class ActiveExitDrive(
    val vehicleId: String,
    val vehicle: Vehicle,
    val sequence: ExitDriveSequence
)

object ExitDriveSafety {
    fun advance(
        drives: List<ActiveExitDrive>,
        deltaSeconds: Float,
        cellSize: Float,
        shouldYield: (ActiveExitDrive, DrivePose) -> Boolean = { _, _ -> false }
    ): List<ActiveExitDrive> {
        require(deltaSeconds >= 0f)
        val pedestrianImpacts = mutableListOf<ActiveExitDrive>()
        val sharedCorridors =
            Array(drives.size) { arrayOfNulls<ExitDrivePath.SharedCorridor>(drives.size) }
        drives.indices.forEach { firstIndex ->
            for (secondIndex in firstIndex + 1 until drives.size) {
                val firstPath = drives[firstIndex].sequence.path
                val secondPath = drives[secondIndex].sequence.path
                val shared = firstPath.sharedCorridor(secondPath, cellSize)
                sharedCorridors[firstIndex][secondIndex] = shared
                sharedCorridors[secondIndex][firstIndex] = shared?.reversed()
            }
        }
        var index = 0
        while (index < drives.size) {
            val drive = drives[index]
            val sequence = drive.sequence
            val leaderIndex = queueLeaderIndex(drives, index, sharedCorridors)
            var candidateDistance = sequence.previewDistance(deltaSeconds)
            if (!sequence.isReturningToParking &&
                (shouldYield(drive, sequence.pose) ||
                    shouldYield(drive, sequence.path.poseAt(candidateDistance)))
            ) {
                sequence.startReturnToParking()
                pedestrianImpacts += drive
                candidateDistance = sequence.previewDistance(deltaSeconds)
            }
            if (sequence.isReturningToParking &&
                shouldYield(drive, sequence.path.poseAt(candidateDistance))
            ) {
                candidateDistance = sequence.distanceTravelled
            }
            if (leaderIndex >= 0 && !sequence.isReturningToParking) {
                val leader = drives[leaderIndex]
                val followerCorridor = requireNotNull(sharedCorridors[index][leaderIndex])
                val leaderCorridor = requireNotNull(sharedCorridors[leaderIndex][index])
                val leaderClearance = leader.vehicle.length * cellSize +
                    leader.sequence.path.roadWidth / 2f
                if (leader.sequence.distanceTravelled <
                    minOf(
                        leaderCorridor.thisEndDistance + leaderClearance,
                        leader.sequence.path.totalDistance
                    )
                ) {
                    val followerClearance = drive.vehicle.length * cellSize +
                        sequence.path.roadWidth / 2f
                    val holdingDistance =
                        (followerCorridor.thisStartDistance - followerClearance).coerceAtLeast(0f)
                    candidateDistance = minOf(
                        candidateDistance,
                        maxOf(sequence.distanceTravelled, holdingDistance)
                    )
                }
            }
            val candidatePoseAfterYield = sequence.path.poseAt(candidateDistance)
            var collision = false
            var otherIndex = 0
            while (otherIndex < drives.size && !collision) {
                if (otherIndex != index && !drives[otherIndex].sequence.isComplete) {
                    val other = drives[otherIndex]
                    collision = DriveCollision.overlaps(
                        candidatePoseAfterYield,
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
        return pedestrianImpacts
    }

    private fun queueLeaderIndex(
        drives: List<ActiveExitDrive>,
        followerIndex: Int,
        sharedCorridors: Array<Array<ExitDrivePath.SharedCorridor?>>
    ): Int {
        val follower = drives[followerIndex]
        var leaderIndex = -1
        var index = 0
        while (index < drives.size) {
            if (index != followerIndex) {
                val candidate = drives[index]
                if (sharedCorridors[followerIndex][index] != null &&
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
        val distanceOrder = first.sequence.path.queueDistanceToNetwork.compareTo(
            second.sequence.path.queueDistanceToNetwork
        )
        return distanceOrder < 0 || (distanceOrder == 0 && first.vehicleId < second.vehicleId)
    }

}
