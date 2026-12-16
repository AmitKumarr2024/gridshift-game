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
import kotlin.math.sqrt

enum class ExitDrivePhase {
    CAR_ENTERING_ROAD,
    ROAD_TRAVEL,
    CAR_DEPARTING,
    RETURNING_TO_PARKING,
    LEVEL_COMPLETE
}

data class DrivePose(
    val x: Float,
    val y: Float,
    val rotationDegrees: Float
)

data class SpriteScreenBounds(
    val left: Float,
    val bottom: Float,
    val right: Float,
    val top: Float
) {
    fun isOutside(width: Float, height: Float): Boolean =
        right <= 0f || left >= width || top <= 0f || bottom >= height
}

object TransformedSpriteBounds {
    fun calculate(
        pose: DrivePose,
        spriteWidth: Float,
        spriteHeight: Float,
        projection: WorldProjection? = null
    ): SpriteScreenBounds {
        require(spriteWidth > 0f && spriteHeight > 0f)
        val radians = Math.toRadians(pose.rotationDegrees.toDouble())
        val widthAxisX = kotlin.math.cos(radians).toFloat()
        val widthAxisY = kotlin.math.sin(radians).toFloat()
        val heightAxisX = -widthAxisY
        val heightAxisY = widthAxisX
        val projectedWidthAxis = projection?.projectDirection(widthAxisX, widthAxisY)
            ?: WorldPoint(widthAxisX, widthAxisY)
        val projectedHeightAxis = projection?.projectDirection(heightAxisX, heightAxisY)
            ?: WorldPoint(heightAxisX, heightAxisY)
        val center = projection?.project(pose.x, pose.y) ?: WorldPoint(pose.x, pose.y)
        val halfWidth = spriteWidth / 2f
        val halfHeight = spriteHeight / 2f
        val extentX = kotlin.math.abs(projectedWidthAxis.x) * halfWidth +
            kotlin.math.abs(projectedHeightAxis.x) * halfHeight
        val extentY = kotlin.math.abs(projectedWidthAxis.y) * halfWidth +
            kotlin.math.abs(projectedHeightAxis.y) * halfHeight
        return SpriteScreenBounds(
            left = center.x - extentX,
            bottom = center.y - extentY,
            right = center.x + extentX,
            top = center.y + extentY
        )
    }

    fun projectedHalfExtents(
        rotationDegrees: Float,
        spriteWidth: Float,
        spriteHeight: Float,
        projection: WorldProjection? = null
    ): WorldPoint {
        require(spriteWidth > 0f && spriteHeight > 0f)
        val radians = Math.toRadians(rotationDegrees.toDouble())
        val widthAxisX = kotlin.math.cos(radians).toFloat()
        val widthAxisY = kotlin.math.sin(radians).toFloat()
        val heightAxisX = -widthAxisY
        val heightAxisY = widthAxisX
        val projectedWidthAxis = projection?.projectDirection(widthAxisX, widthAxisY)
            ?: WorldPoint(widthAxisX, widthAxisY)
        val projectedHeightAxis = projection?.projectDirection(heightAxisX, heightAxisY)
            ?: WorldPoint(heightAxisX, heightAxisY)
        return WorldPoint(
            x = kotlin.math.abs(projectedWidthAxis.x) * spriteWidth / 2f +
                kotlin.math.abs(projectedHeightAxis.x) * spriteHeight / 2f,
            y = kotlin.math.abs(projectedWidthAxis.y) * spriteWidth / 2f +
                kotlin.math.abs(projectedHeightAxis.y) * spriteHeight / 2f
        )
    }
}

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
    val roadWidth: Float,
    private val screenWidth: Float,
    private val screenHeight: Float,
    private val projection: WorldProjection?
) {
    private val corridorCache = ConcurrentHashMap<ExitDrivePath, CorridorResult>()

    fun phaseAt(distance: Float): ExitDrivePhase = when {
        distance >= totalDistance -> ExitDrivePhase.LEVEL_COMPLETE
        distance < parkingClearDistance -> ExitDrivePhase.CAR_ENTERING_ROAD
        distance < networkDistance -> ExitDrivePhase.ROAD_TRAVEL
        else -> ExitDrivePhase.CAR_DEPARTING
    }

    fun poseAt(distance: Float): DrivePose =
        interpolatedPoseAt(samples, distance)

    fun isSpriteOutsideViewport(
        pose: DrivePose,
        spriteWidth: Float,
        spriteHeight: Float,
        currentProjection: WorldProjection? = projection,
        currentScreenWidth: Float = screenWidth,
        currentScreenHeight: Float = screenHeight
    ): Boolean = TransformedSpriteBounds.calculate(
        pose,
        spriteWidth,
        spriteHeight,
        currentProjection
    ).isOutside(currentScreenWidth, currentScreenHeight)

    fun poseBeyondDestination(distance: Float): DrivePose {
        require(distance >= 0f && distance.isFinite())
        val endPose = poseAt(totalDistance)
        return DrivePose(
            x = endPose.x + departureDirection.first * distance,
            y = endPose.y + departureDirection.second * distance,
            rotationDegrees = endPose.rotationDegrees
        )
    }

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
        val sharedStart = thisStart
        val otherSharedStart = otherStart
        if (sharedStart == null || otherSharedStart == null) {
            val result = CorridorResult(null)
            corridorCache.putIfAbsent(other, result)
            other.corridorCache.putIfAbsent(this, result)
            return corridorCache[other]?.corridor
        }
        val shared = SharedCorridor(
            thisStartDistance = minOf(sharedStart, queueDistanceToNetwork),
            thisEndDistance = totalDistance,
            otherStartDistance = minOf(otherSharedStart, other.queueDistanceToNetwork),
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

    internal data class PathSample(
        val x: Float,
        val y: Float,
        val distance: Float,
        var rotationDegrees: Float = 0f
    )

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
        private const val TURN_RADIUS_CELL_RATIO = 0.45f
        private const val ORIENTATION_SMOOTHING_CELLS = 0.25f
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
            val rotationDelta = ((end.rotationDegrees - start.rotationDegrees + 540f) % 360f) - 180f
            return DrivePose(
                x = start.x + (end.x - start.x) * progress,
                y = start.y + (end.y - start.y) * progress,
                rotationDegrees = start.rotationDegrees + rotationDelta * progress
            )
        }

        private fun withSmoothedHeadings(
            samples: List<PathSample>,
            smoothingDistance: Float
        ) {
            var startIndex = 0
            var endIndex = 0
            val lastSegment = samples.lastIndex - 1
            for (sample in samples) {
                val startDistance = (sample.distance - smoothingDistance).coerceAtLeast(0f)
                val endDistance = (sample.distance + smoothingDistance)
                    .coerceAtMost(samples.last().distance)
                while (startIndex < lastSegment &&
                    samples[startIndex + 1].distance < startDistance
                ) {
                    startIndex++
                }
                while (endIndex < lastSegment &&
                    samples[endIndex + 1].distance < endDistance
                ) {
                    endIndex++
                }
                val startX = coordinateAt(samples, startIndex, startDistance, useX = true)
                val startY = coordinateAt(samples, startIndex, startDistance, useX = false)
                val endX = coordinateAt(samples, endIndex, endDistance, useX = true)
                val endY = coordinateAt(samples, endIndex, endDistance, useX = false)
                val rotation = Math.toDegrees(
                    atan2((endY - startY).toDouble(), (endX - startX).toDouble())
                ).toFloat() - 90f
                sample.rotationDegrees = rotation
            }
        }

        private fun coordinateAt(
            samples: List<PathSample>,
            startIndex: Int,
            distance: Float,
            useX: Boolean
        ): Float {
            val start = samples[startIndex]
            val end = samples[startIndex + 1]
            val segmentDistance = end.distance - start.distance
            val progress = if (segmentDistance > 0f) {
                ((distance - start.distance) / segmentDistance).coerceIn(0f, 1f)
            } else {
                0f
            }
            val startCoordinate = if (useX) start.x else start.y
            val endCoordinate = if (useX) end.x else end.y
            return startCoordinate + (endCoordinate - startCoordinate) * progress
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
            val spriteFit = VehicleSpriteLayout.fitForVehicle(
                vehicle,
                level.targetVehicleId,
                layout.cellSize
            )
            val radius = min(
                metrics.roadWidth * 0.55f,
                layout.cellSize * TURN_RADIUS_CELL_RATIO
            )
            val candidates = RoadNetworkLayout.outletSides(exit, layout).map { outletSide ->
                createCandidate(
                    level,
                    layout,
                    exit,
                    projection,
                    metrics,
                    radius,
                    start,
                    access,
                    outletSide,
                    spriteFit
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
                    interpolatedPoseAt(
                        selected.samples,
                        sample.distance
                    ),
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
                roadWidth = metrics.roadWidth,
                screenWidth = layout.screenWidth,
                screenHeight = layout.screenHeight,
                projection = projection
            )
        }

        private fun createCandidate(
            level: LevelDefinition,
            layout: GameLayout,
            exit: Exit,
            projection: WorldProjection?,
            metrics: RoadSurfaceMetrics,
            radius: Float,
            start: Pair<Float, Float>,
            access: Pair<Float, Float>,
            outletSide: ExitSide,
            spriteFit: SpriteFit
        ): PathCandidate {
            val direction = when (outletSide) {
                ExitSide.LEFT -> -1f to 0f
                ExitSide.RIGHT -> 1f to 0f
                ExitSide.TOP -> 0f to 1f
                ExitSide.BOTTOM -> 0f to -1f
            }
            val route = RoadNetworkLayout.directSideDepartureRoute(level, layout, exit, outletSide)
            val junction = route[route.lastIndex - 1]
            val networkPoint =
                junction.x + direction.first * radius to junction.y + direction.second * radius
            val destination = offScreenDestination(
                layout,
                networkPoint,
                direction,
                spriteFit,
                projection
            )
            val centerline = route.dropLast(1).map { it.x to it.y } + listOf(destination)
            val builder = PathBuilder(start.first, start.second, layout.cellSize)
            builder.roundedPolyline(listOf(start) + centerline, radius)
            val parkingAccessDistance = builder.distanceAt(access)
            val networkDistance = builder.distanceAt(
                networkPoint,
                parkingAccessDistance
            )
            val queueDistanceToNetwork = networkDistance
            val (samples, totalDistance) = builder.build()
            withSmoothedHeadings(
                samples,
                layout.cellSize * ORIENTATION_SMOOTHING_CELLS
            )
            val networkPose = interpolatedPoseAt(samples, networkDistance)
            return PathCandidate(
                samples = samples,
                totalDistance = totalDistance,
                parkingAccessDistance = parkingAccessDistance,
                networkDistance = networkDistance,
                queueDistanceToNetwork = queueDistanceToNetwork,
                networkPoint = networkPose.x to networkPose.y,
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
            spriteFit: SpriteFit,
            projection: WorldProjection?
        ): Pair<Float, Float> {
            val rotation = Math.toDegrees(
                atan2(direction.second.toDouble(), direction.first.toDouble())
            ).toFloat() - 90f
            val extents = TransformedSpriteBounds.projectedHalfExtents(
                rotation,
                spriteFit.width,
                spriteFit.height,
                projection
            )
            val projectedStart = projection?.project(start.first, start.second)
                ?: WorldPoint(start.first, start.second)
            val projectedDirection = projection?.projectDirection(direction.first, direction.second)
                ?: WorldPoint(direction.first, direction.second)
            val distance = min(
                when {
                    projectedDirection.x > DIRECTION_EPSILON ->
                        (layout.screenWidth + extents.x - projectedStart.x) / projectedDirection.x
                    projectedDirection.x < -DIRECTION_EPSILON ->
                        (-extents.x - projectedStart.x) / projectedDirection.x
                    else -> Float.POSITIVE_INFINITY
                },
                when {
                    projectedDirection.y > DIRECTION_EPSILON ->
                        (layout.screenHeight + extents.y - projectedStart.y) / projectedDirection.y
                    projectedDirection.y < -DIRECTION_EPSILON ->
                        (-extents.y - projectedStart.y) / projectedDirection.y
                    else -> Float.POSITIVE_INFINITY
                }
            ) + (projection?.fitScale ?: 1f) * layout.cellSize *
                DESTINATION_MARGIN_CELLS / hypot(projectedDirection.x, projectedDirection.y)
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

        fun distanceAt(point: Pair<Float, Float>, minimumDistance: Float = 0f): Float {
            var nearestDistance = 0f
            var nearestSquaredDistance = Float.POSITIVE_INFINITY
            for (index in 0 until samples.lastIndex) {
                val start = samples[index]
                val end = samples[index + 1]
                if (end.distance < minimumDistance) continue
                val deltaX = end.x - start.x
                val deltaY = end.y - start.y
                val segmentLengthSquared = deltaX * deltaX + deltaY * deltaY
                val minimumProgress = if (end.distance > start.distance) {
                    ((minimumDistance - start.distance) / (end.distance - start.distance))
                        .coerceIn(0f, 1f)
                } else {
                    0f
                }
                val progress = if (segmentLengthSquared <= DISTANCE_EPSILON) {
                    0f
                } else {
                    (((point.first - start.x) * deltaX + (point.second - start.y) * deltaY) /
                        segmentLengthSquared).coerceIn(minimumProgress, 1f)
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
                if (
                    radius <= DISTANCE_EPSILON ||
                    incomingLength <= DISTANCE_EPSILON ||
                    outgoingLength <= DISTANCE_EPSILON ||
                    kotlin.math.abs(cross) <= DISTANCE_EPSILON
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

        fun build(): Pair<List<PathSample>, Float> = samples to distance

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
    private val speed: Float,
    private val acceleration: Float = speed * DEFAULT_ACCELERATION_FACTOR
) {
    var phase: ExitDrivePhase = path.phaseAt(0f)
        private set
    var pose: DrivePose = path.poseAt(0f)
        private set
    var distanceTravelled: Float = 0f
        private set
    val currentSpeed: Float
        get() = if (returningToParking) {
            returnProfile?.speedAt(returnStartDistance - distanceTravelled) ?: 0f
        } else {
            outboundProfile.speedAt(distanceTravelled)
        }
    private var elapsedSeconds = 0f
    private val outboundProfile: KinematicMotionProfile
    private var returningToParking = false
    private var returnStartDistance = 0f
    private var returnElapsedSeconds = 0f
    private var returnProfile: KinematicMotionProfile? = null
    private var departureExtensionDistance = 0f
    private var departureExtensionSpeed = 0f

    init {
        require(speed > 0f)
        require(acceleration > 0f)
        outboundProfile = KinematicMotionProfile(path.totalDistance, speed, acceleration)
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
        require(deltaSeconds >= 0f && deltaSeconds.isFinite())
        return if (returningToParking) {
            returnStartDistance - requireNotNull(returnProfile)
                .distanceAt(returnElapsedSeconds + deltaSeconds)
        } else {
            outboundProfile.distanceAt(elapsedSeconds + deltaSeconds)
        }
    }

    fun advance(deltaSeconds: Float): DrivePose {
        require(deltaSeconds >= 0f)
        if (isComplete) return pose
        return advanceToDistance(previewDistance(deltaSeconds))
    }

    fun advanceBeyondDestination(deltaSeconds: Float): DrivePose {
        require(deltaSeconds >= 0f && deltaSeconds.isFinite())
        if (!isComplete || deltaSeconds == 0f) return pose
        val nextSpeed = min(speed, departureExtensionSpeed + acceleration * deltaSeconds)
        departureExtensionDistance += (departureExtensionSpeed + nextSpeed) * 0.5f * deltaSeconds
        departureExtensionSpeed = nextSpeed
        distanceTravelled = path.totalDistance + departureExtensionDistance
        pose = path.poseBeyondDestination(departureExtensionDistance)
        return pose
    }

    fun startReturnToParking() {
        if (returningToParking || isComplete) return
        returningToParking = true
        returnStartDistance = distanceTravelled
        returnElapsedSeconds = 0f
        returnProfile = KinematicMotionProfile(returnStartDistance, speed, acceleration)
        phase = ExitDrivePhase.RETURNING_TO_PARKING
    }

    fun advanceToDistance(distance: Float): DrivePose {
        if (returningToParking) {
            require(distance in 0f..distanceTravelled)
            returnElapsedSeconds = requireNotNull(returnProfile)
                .elapsedAt(returnStartDistance - distance)
            phase = ExitDrivePhase.RETURNING_TO_PARKING
        } else {
            require(distance in distanceTravelled..path.totalDistance)
            elapsedSeconds = outboundProfile.elapsedAt(distance)
            phase = path.phaseAt(distance)
        }
        distanceTravelled = distance
        pose = path.poseAt(distanceTravelled)
        return pose
    }

    private companion object {
        const val DISTANCE_EPSILON = 0.0001f
        const val DEFAULT_ACCELERATION_FACTOR = 2f
    }
}

private class KinematicMotionProfile(
    private val distance: Float,
    maximumSpeed: Float,
    private val acceleration: Float
) {
    private val peakSpeed = min(maximumSpeed, sqrt(distance * acceleration))
    private val accelerationTime = if (peakSpeed > DISTANCE_EPSILON) peakSpeed / acceleration else 0f
    private val accelerationDistance = 0.5f * peakSpeed * peakSpeed / acceleration
    private val cruiseDistance = (distance - accelerationDistance * 2f).coerceAtLeast(0f)
    private val cruiseTime = if (peakSpeed > DISTANCE_EPSILON) cruiseDistance / peakSpeed else 0f
    private val duration = accelerationTime * 2f + cruiseTime

    fun distanceAt(elapsedSeconds: Float): Float {
        if (distance <= DISTANCE_EPSILON || elapsedSeconds <= 0f) return 0f
        val elapsed = elapsedSeconds.coerceAtMost(duration)
        return when {
            elapsed < accelerationTime ->
                (0.5f * acceleration * elapsed * elapsed).coerceAtMost(distance)
            elapsed < accelerationTime + cruiseTime ->
                accelerationDistance + peakSpeed * (elapsed - accelerationTime)
            else -> {
                val remaining = duration - elapsed
                distance - 0.5f * acceleration * remaining * remaining
            }
        }.coerceIn(0f, distance)
    }

    fun elapsedAt(travelledDistance: Float): Float {
        if (distance <= DISTANCE_EPSILON) return 0f
        val travelled = travelledDistance.coerceIn(0f, distance)
        return when {
            travelled <= accelerationDistance ->
                sqrt(2f * travelled / acceleration)
            travelled < distance - accelerationDistance ->
                accelerationTime + (travelled - accelerationDistance) / peakSpeed
            else -> duration - sqrt(2f * (distance - travelled) / acceleration)
        }.coerceIn(0f, duration)
    }

    fun speedAt(travelledDistance: Float): Float {
        if (distance <= DISTANCE_EPSILON) return 0f
        val travelled = travelledDistance.coerceIn(0f, distance)
        return when {
            travelled <= accelerationDistance ->
                sqrt(2f * acceleration * travelled)
            travelled >= distance - accelerationDistance ->
                sqrt(2f * acceleration * (distance - travelled))
            else -> peakSpeed
        }.coerceAtMost(peakSpeed)
    }

    private companion object {
        const val DISTANCE_EPSILON = 0.0001f
    }
}

data class ActiveExitDrive(
    val vehicleId: String,
    val vehicle: Vehicle,
    val sequence: ExitDriveSequence,
    val pedestrianCrossing: PedestrianCrossingMarking? = null
)

object ExitDriveSafety {
    private const val VEHICLE_COLLISION_HALF_LENGTH_RATIO = 0.425f

    fun advance(
        drives: List<ActiveExitDrive>,
        deltaSeconds: Float,
        cellSize: Float,
        shouldYield: (ActiveExitDrive, DrivePose) -> Boolean = { _, _ -> false }
    ): List<ActiveExitDrive> {
        require(deltaSeconds >= 0f)
        var pedestrianImpacts: MutableList<ActiveExitDrive>? = null
        var index = 0
        while (index < drives.size) {
            val drive = drives[index]
            val sequence = drive.sequence
            if (sequence.isComplete) {
                index++
                continue
            }
            var candidateDistance = sequence.previewDistance(deltaSeconds)
            if (!sequence.isReturningToParking &&
                (shouldYieldAtCrossing(drive, sequence.pose, cellSize, shouldYield) ||
                    shouldYieldAtCrossing(
                        drive,
                        sequence.path.poseAt(candidateDistance),
                        cellSize,
                        shouldYield
                    ))
            ) {
                sequence.startReturnToParking()
                val impacts = pedestrianImpacts ?: mutableListOf<ActiveExitDrive>().also {
                    pedestrianImpacts = it
                }
                impacts += drive
                candidateDistance = sequence.previewDistance(deltaSeconds)
            }
            if (sequence.isReturningToParking &&
                shouldYieldAtCrossing(
                    drive,
                    sequence.path.poseAt(candidateDistance),
                    cellSize,
                    shouldYield
                )
            ) {
                candidateDistance = sequence.distanceTravelled
            }
            if (!sequence.isReturningToParking) {
                var otherIndex = 0
                while (otherIndex < drives.size) {
                    if (otherIndex != index) {
                        val other = drives[otherIndex]
                        val shared = sequence.path.sharedCorridor(other.sequence.path, cellSize)
                        val thisLeads = sequence.path.queueDistanceToNetwork <
                            other.sequence.path.queueDistanceToNetwork ||
                            (sequence.path.queueDistanceToNetwork ==
                                other.sequence.path.queueDistanceToNetwork &&
                                drive.vehicleId < other.vehicleId)
                        if (shared != null && !thisLeads && !other.sequence.isComplete &&
                            !other.sequence.isReturningToParking &&
                            other.sequence.distanceTravelled <= shared.otherEndDistance
                        ) {
                            val stoppingGap =
                                (drive.vehicle.length + other.vehicle.length) * cellSize *
                                    VEHICLE_COLLISION_HALF_LENGTH_RATIO +
                                    maxOf(sequence.path.roadWidth, other.sequence.path.roadWidth) / 2f
                            val safeStopDistance =
                                (shared.thisStartDistance - stoppingGap).coerceAtLeast(0f)
                            candidateDistance = minOf(
                                candidateDistance,
                                maxOf(sequence.distanceTravelled, safeStopDistance)
                            )
                        }
                    }
                    otherIndex++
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
        return pedestrianImpacts ?: emptyList()
    }

    private fun shouldYieldAtCrossing(
        drive: ActiveExitDrive,
        pose: DrivePose,
        cellSize: Float,
        shouldYield: (ActiveExitDrive, DrivePose) -> Boolean
    ): Boolean =
        drive.pedestrianCrossing?.overlapsVehicle(pose, drive.vehicle, cellSize) == true &&
            shouldYield(drive, pose)
}
