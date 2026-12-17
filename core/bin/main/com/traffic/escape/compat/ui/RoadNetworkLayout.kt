package com.traffic.escape.compat.ui

import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

data class RoadNetworkNode(
    val id: String,
    val point: RoadCenterlinePoint
)

data class RoadNetworkSegment(
    val id: String,
    val from: String,
    val to: String,
    val centerline: List<RoadCenterlinePoint>
)

data class RoadLoopJourneyRoute(
    val centerline: List<RoadCenterlinePoint>,
    val loopJourneyCenterline: List<RoadCenterlinePoint>,
    val loopStartPoint: RoadCenterlinePoint,
    val loopEndPoint: RoadCenterlinePoint,
    val loopStartPosition: Float,
    val loopJourneyDistance: Float,
    val loopPerimeterLength: Float
)

data class RoadNetwork(
    val nodes: List<RoadNetworkNode>,
    val segments: List<RoadNetworkSegment>,
    val openings: Map<Exit, String>,
    val outlets: Map<ExitSide, String>
) {
    fun isConnected(from: String, to: String): Boolean =
        route(from, to) != null

    fun route(from: String, to: String): List<RoadCenterlinePoint>? {
        if (from !in nodesById || to !in nodesById) return null
        val previous = mutableMapOf<String, Pair<String, RoadNetworkSegment>>()
        val distances = mutableMapOf(from to 0f)
        val pending = mutableListOf(from)
        val visited = mutableSetOf<String>()
        while (pending.isNotEmpty()) {
            val current = pending.minBy { distances.getValue(it) }
            pending.remove(current)
            if (!visited.add(current)) continue
            if (current == to) break
            segments.forEach { segment ->
                val next = when (current) {
                    segment.from -> segment.to
                    segment.to -> segment.from
                    else -> return@forEach
                }
                if (next !in visited) {
                    val candidateDistance = distances.getValue(current) + segment.length
                    if (candidateDistance < (distances[next] ?: Float.POSITIVE_INFINITY)) {
                        distances[next] = candidateDistance
                        previous[next] = current to segment
                        if (next !in pending) pending += next
                    }
                }
            }
        }
        if (to !in distances) return null

        val reversed = mutableListOf<Pair<String, RoadNetworkSegment>>()
        var current = to
        while (current != from) {
            val step = previous[current] ?: return null
            reversed += step
            current = step.first
        }
        val path = mutableListOf<RoadCenterlinePoint>()
        reversed.asReversed().forEach { (parent, segment) ->
            val points = if (segment.from == parent) segment.centerline else segment.centerline.asReversed()
            if (path.isEmpty()) path += points else path.addAll(points.drop(1))
        }
        return path
    }

    private val RoadNetworkSegment.length: Float
        get() {
            var result = 0f
            for (index in 0 until centerline.lastIndex) {
                val deltaX = centerline[index + 1].x - centerline[index].x
                val deltaY = centerline[index + 1].y - centerline[index].y
                result += sqrt(deltaX * deltaX + deltaY * deltaY)
            }
            return result
        }

    private val nodesById: Set<String> = nodes.mapTo(mutableSetOf()) { it.id }
}

object RoadNetworkLayout {
    fun perimeterCornerRadius(layout: GameLayout): Float =
        min(
            RoadEnvironmentLayout.roadMetrics(layout).roadWidth * CORNER_RADIUS_ROAD_RATIO,
            layout.cellSize * CORNER_RADIUS_CELL_RATIO
        )

    fun perimeterCenterline(layout: GameLayout): List<RoadCenterlinePoint> {
        val offset = RoadEnvironmentLayout.roadCenterlineOffset(layout)
        val left = layout.boardLeft - offset
        val right = layout.boardRight + offset
        val bottom = layout.boardBottom - offset
        val top = layout.boardTop + offset
        val centerX = (left + right) / 2f
        val centerY = (bottom + top) / 2f
        val corners = listOf(
            RoadCenterlinePoint(centerX, top),
            RoadCenterlinePoint(right, top),
            RoadCenterlinePoint(right, centerY),
            RoadCenterlinePoint(right, bottom),
            RoadCenterlinePoint(centerX, bottom),
            RoadCenterlinePoint(left, bottom),
            RoadCenterlinePoint(left, centerY),
            RoadCenterlinePoint(left, top)
        )
        return roundedClosedPolyline(
            corners,
            perimeterCornerRadius(layout)
        )
    }

    fun create(level: LevelDefinition, layout: GameLayout): RoadNetwork {
        val offset = RoadEnvironmentLayout.roadCenterlineOffset(layout)
        val left = layout.boardLeft - offset
        val right = layout.boardRight + offset
        val bottom = layout.boardBottom - offset
        val top = layout.boardTop + offset
        val centerX = (left + right) / 2f
        val centerY = (bottom + top) / 2f
        val points = linkedMapOf(
            "north" to RoadCenterlinePoint(centerX, top),
            "north-east" to RoadCenterlinePoint(right, top),
            "east" to RoadCenterlinePoint(right, centerY),
            "south-east" to RoadCenterlinePoint(right, bottom),
            "south" to RoadCenterlinePoint(centerX, bottom),
            "south-west" to RoadCenterlinePoint(left, bottom),
            "west" to RoadCenterlinePoint(left, centerY),
            "north-west" to RoadCenterlinePoint(left, top)
        )
        val nodes = points.map { (id, point) -> RoadNetworkNode(id, point) }.toMutableList()
        val segments = mutableListOf<RoadNetworkSegment>()
        val ring = listOf(
            "north", "north-east", "east", "south-east",
            "south", "south-west", "west", "north-west"
        )
        ring.indices.forEach { index ->
            val from = ring[index]
            val to = ring[(index + 1) % ring.size]
            segments += RoadNetworkSegment(
                id = "perimeter-$from-$to",
                from = from,
                to = to,
                centerline = listOf(points.getValue(from), points.getValue(to))
            )
        }

        val outlets = linkedMapOf<ExitSide, String>()
        ExitSide.entries.forEach { side ->
            val id = "outlet-${side.name.lowercase()}"
            val start = points.getValue(side.nodeId())
            val distance = maxOf(layout.screenWidth, layout.screenHeight) * OUTBOUND_DISTANCE_VIEWPORTS
            val destination = when (side) {
                ExitSide.LEFT -> start.copy(x = start.x - distance)
                ExitSide.RIGHT -> start.copy(x = start.x + distance)
                ExitSide.TOP -> start.copy(y = start.y + distance)
                ExitSide.BOTTOM -> start.copy(y = start.y - distance)
            }
            nodes += RoadNetworkNode(id, destination)
            segments += RoadNetworkSegment(
                id = "outbound-${side.name.lowercase()}",
                from = side.nodeId(),
                to = id,
                centerline = listOf(start, destination)
            )
            outlets[side] = id
        }

        val openings = linkedMapOf<Exit, String>()
        level.parkingAccesses.forEach { exit ->
            val id = exit.nodeId()
            val access = accessPoint(layout, exit)
            val entry = roadEntryPoint(layout, exit, access)
            nodes += RoadNetworkNode(id, access)
            adjacentNodeIds(exit.side).forEach { adjacent ->
                segments += RoadNetworkSegment(
                    id = "opening-${exit.side.name.lowercase()}-${exit.position}-$adjacent",
                    from = id,
                    to = adjacent,
                    centerline = listOf(access, entry, points.getValue(adjacent))
                )
            }
            openings[exit] = id
        }
        return RoadNetwork(nodes, segments, openings, outlets)
    }

    fun routeToOutlet(
        level: LevelDefinition,
        layout: GameLayout,
        exit: Exit,
        outletSide: ExitSide = outletSide(exit, layout)
    ): List<RoadCenterlinePoint> =
        loopJourneyRouteToOutlet(level, layout, exit, outletSide).centerline

    fun directSideDepartureRoute(
        level: LevelDefinition,
        layout: GameLayout,
        exit: Exit,
        outletSide: ExitSide = outletSide(exit, layout)
    ): List<RoadCenterlinePoint> {
        val network = create(level, layout)
        val opening = network.openings[exit]
            ?: throw IllegalArgumentException("Exit '$exit' is not part of this road network.")
        val outlet = network.outlets.getValue(outletSide)
        return requireNotNull(network.route(opening, outlet)) {
            "Exit '$exit' has no connected road route to the $outletSide outlet."
        }
    }

    fun loopJourneyRouteToOutlet(
        level: LevelDefinition,
        layout: GameLayout,
        exit: Exit,
        outletSide: ExitSide = outletSide(exit, layout)
    ): RoadLoopJourneyRoute {
        val network = create(level, layout)
        val opening = network.openings[exit]
            ?: throw IllegalArgumentException("Exit '$exit' is not part of this road network.")
        val outlet = network.outlets.getValue(outletSide)
        val approach = approachNode(exit)
        val openingRoute = network.route(opening, approach)
        val outletNode = outletNodeId(outletSide)
        val outboundRoute = network.route(outletNode, outlet)
        val accessToApproach = requireNotNull(openingRoute) {
            "Exit '$exit' has no connected road route to its loop entry."
        }
        val departureRoute = requireNotNull(outboundRoute) {
            "The $outletSide road has no connected departure segment."
        }
        val ring = loopRing(network)
        val outletDistance = ring.distanceOf(outletNode)
        val startDistance = ring.wrap(outletDistance + ring.length * LOOP_JOURNEY_ENTRY_FRACTION)
        val approachDistance = ring.distanceOf(approach)
        val connector = ring.arc(
            approachDistance,
            ring.clockwiseDistance(approachDistance, startDistance),
            clockwise = true
        )
        val loopJourney = ring.arc(
            startDistance,
            ring.length * LOOP_JOURNEY_FRACTION,
            clockwise = true
        )
        val centerline = accessToApproach
            .plus(connector.drop(1))
            .plus(loopJourney.drop(1))
            .plus(departureRoute.drop(1))
        return RoadLoopJourneyRoute(
            centerline = centerline,
            loopJourneyCenterline = loopJourney,
            loopStartPoint = loopJourney.first(),
            loopEndPoint = loopJourney.last(),
            loopStartPosition = startDistance,
            loopJourneyDistance = ring.length * LOOP_JOURNEY_FRACTION,
            loopPerimeterLength = ring.length
        )
    }

    fun outletSide(exit: Exit, layout: GameLayout): ExitSide = when (exit.side) {
        ExitSide.LEFT, ExitSide.RIGHT -> exit.side
        ExitSide.TOP, ExitSide.BOTTOM ->
            if (exit.position < layout.board.columns / 2) ExitSide.LEFT else ExitSide.RIGHT
    }

    fun outletSides(exit: Exit, layout: GameLayout): List<ExitSide> {
        val preferred = outletSide(exit, layout)
        val alternatives = when (preferred) {
            ExitSide.LEFT -> listOf(ExitSide.RIGHT, ExitSide.TOP, ExitSide.BOTTOM)
            ExitSide.RIGHT -> listOf(ExitSide.LEFT, ExitSide.TOP, ExitSide.BOTTOM)
            ExitSide.TOP -> listOf(ExitSide.BOTTOM, ExitSide.LEFT, ExitSide.RIGHT)
            ExitSide.BOTTOM -> listOf(ExitSide.TOP, ExitSide.LEFT, ExitSide.RIGHT)
        }
        return listOf(preferred) + alternatives
    }

    fun centerlines(level: LevelDefinition, layout: GameLayout): List<List<RoadCenterlinePoint>> =
        create(level, layout).segments.map { it.centerline }

    fun parkingConnector(layout: GameLayout, exit: Exit): List<RoadCenterlinePoint> {
        val access = accessPoint(layout, exit)
        return listOf(access, roadEntryPoint(layout, exit, access))
    }

    fun parkingConnectorToRoadEdge(layout: GameLayout, exit: Exit): List<RoadCenterlinePoint> {
        val access = accessPoint(layout, exit)
        val metrics = RoadEnvironmentLayout.roadMetrics(layout)
        val surfaceHalfWidth = metrics.roadWidth / 2f + metrics.curbWidth
        val overlap = layout.cellSize * CONNECTOR_ROAD_OVERLAP_CELL_RATIO
        val distance = RoadEnvironmentLayout.roadCenterlineOffset(layout) - surfaceHalfWidth + overlap
        require(distance > 0f) { "The parking connector must reach the perimeter road surface." }
        return listOf(access, roadEntryPoint(layout, exit, access, distance))
    }

    private fun roundedClosedPolyline(
        points: List<RoadCenterlinePoint>,
        radius: Float
    ): List<RoadCenterlinePoint> {
        val result = mutableListOf<RoadCenterlinePoint>()
        points.indices.forEach { index ->
            val previous = points[(index - 1 + points.size) % points.size]
            val corner = points[index]
            val next = points[(index + 1) % points.size]
            val inX = previous.x - corner.x
            val inY = previous.y - corner.y
            val outX = next.x - corner.x
            val outY = next.y - corner.y
            val inLength = kotlin.math.hypot(inX, inY)
            val outLength = kotlin.math.hypot(outX, outY)
            val cross = inX * outY - inY * outX
            if (abs(cross) < 0.001f || inLength == 0f || outLength == 0f) {
                result += corner
                return@forEach
            }
            val distance = min(radius, min(inLength, outLength) * 0.45f)
            val start = RoadCenterlinePoint(
                corner.x + inX / inLength * distance,
                corner.y + inY / inLength * distance
            )
            val end = RoadCenterlinePoint(
                corner.x + outX / outLength * distance,
                corner.y + outY / outLength * distance
            )
            result += start
            repeat(CORNER_CURVE_STEPS) { step ->
                val t = (step + 1f) / CORNER_CURVE_STEPS
                val inverse = 1f - t
                result += RoadCenterlinePoint(
                    inverse * inverse * start.x + 2f * inverse * t * corner.x + t * t * end.x,
                    inverse * inverse * start.y + 2f * inverse * t * corner.y + t * t * end.y
                )
            }
        }
        return result + result.first()
    }

    private fun accessPoint(layout: GameLayout, exit: Exit): RoadCenterlinePoint =
        when (exit.side) {
            ExitSide.LEFT -> RoadCenterlinePoint(
                layout.boardLeft,
                layout.boardTop - (exit.position + 0.5f) * layout.cellSize
            )
            ExitSide.RIGHT -> RoadCenterlinePoint(
                layout.boardRight,
                layout.boardTop - (exit.position + 0.5f) * layout.cellSize
            )
            ExitSide.TOP -> RoadCenterlinePoint(
                layout.boardLeft + (exit.position + 0.5f) * layout.cellSize,
                layout.boardTop
            )
            ExitSide.BOTTOM -> RoadCenterlinePoint(
                layout.boardLeft + (exit.position + 0.5f) * layout.cellSize,
                layout.boardBottom
            )
        }

    private fun roadEntryPoint(
        layout: GameLayout,
        exit: Exit,
        access: RoadCenterlinePoint,
        distance: Float = RoadEnvironmentLayout.roadCenterlineOffset(layout)
    ): RoadCenterlinePoint {
        return when (exit.side) {
            ExitSide.LEFT -> access.copy(x = access.x - distance)
            ExitSide.RIGHT -> access.copy(x = access.x + distance)
            ExitSide.TOP -> access.copy(y = access.y + distance)
            ExitSide.BOTTOM -> access.copy(y = access.y - distance)
        }
    }

    private fun Exit.nodeId(): String = "opening-${side.name.lowercase()}-$position"

    private fun ExitSide.nodeId(): String = when (this) {
        ExitSide.TOP -> "north"
        ExitSide.RIGHT -> "east"
        ExitSide.BOTTOM -> "south"
        ExitSide.LEFT -> "west"
    }

    private fun approachNode(exit: Exit): String = when (exit.side) {
        ExitSide.TOP -> "north-east"
        ExitSide.RIGHT -> "south-east"
        ExitSide.BOTTOM -> "south-west"
        ExitSide.LEFT -> "north-west"
    }

    private fun adjacentNodeIds(side: ExitSide): List<String> = when (side) {
        ExitSide.TOP -> listOf("north-west", "north", "north-east")
        ExitSide.RIGHT -> listOf("north-east", "east", "south-east")
        ExitSide.BOTTOM -> listOf("south-west", "south", "south-east")
        ExitSide.LEFT -> listOf("north-west", "west", "south-west")
    }

    private fun loopRing(network: RoadNetwork): LoopRing {
        val ringNodeIds = listOf(
            "north",
            "north-east",
            "east",
            "south-east",
            "south",
            "south-west",
            "west",
            "north-west"
        )
        val points = ringNodeIds.map { id ->
            network.nodes.first { it.id == id }.point
        }
        val distances = FloatArray(points.size)
        for (index in 0 until points.lastIndex) {
            val next = points[(index + 1) % points.size]
            distances[index + 1] = distances[index] +
                kotlin.math.hypot(next.x - points[index].x, next.y - points[index].y)
        }
        return LoopRing(ringNodeIds, points, distances, distances.last() +
            kotlin.math.hypot(points.first().x - points.last().x, points.first().y - points.last().y))
    }

    private fun outletNodeId(side: ExitSide): String = when (side) {
        ExitSide.TOP -> "north"
        ExitSide.RIGHT -> "east"
        ExitSide.BOTTOM -> "south"
        ExitSide.LEFT -> "west"
    }

    private class LoopRing(
        private val nodeIds: List<String>,
        private val points: List<RoadCenterlinePoint>,
        private val distances: FloatArray,
        val length: Float
    ) {
        fun distanceOf(nodeId: String): Float =
            distances[nodeIds.indexOf(nodeId).also { require(it >= 0) }]

        fun wrap(distance: Float): Float = ((distance % length) + length) % length

        fun clockwiseDistance(from: Float, to: Float): Float = wrap(to - from)

        fun arc(startDistance: Float, travelDistance: Float, clockwise: Boolean): List<RoadCenterlinePoint> {
            require(travelDistance in 0f..length)
            val start = wrap(startDistance)
            val result = mutableListOf(pointAt(start))
            val intermediatePoints = mutableListOf<Pair<Float, RoadCenterlinePoint>>()
            points.indices.forEach { index ->
                val offset = if (clockwise) {
                    wrap(distances[index] - start)
                } else {
                    wrap(start - distances[index])
                }
                if (offset > LOOP_DISTANCE_EPSILON &&
                    offset < travelDistance - LOOP_DISTANCE_EPSILON
                ) {
                    intermediatePoints += offset to points[index]
                }
            }
            intermediatePoints.sortBy { it.first }
            intermediatePoints.forEach { (_, point) -> result += point }
            result += pointAt(wrap(start + if (clockwise) travelDistance else -travelDistance))
            return result
        }

        private fun pointAt(distance: Float): RoadCenterlinePoint {
            val wrappedDistance = wrap(distance)
            val index = points.indices.first { candidate ->
                val nextIndex = (candidate + 1) % points.size
                wrappedDistance >= distances[candidate] &&
                    (nextIndex == 0 || wrappedDistance <= distances[nextIndex])
            }
            val nextIndex = (index + 1) % points.size
            val startDistance = distances[index]
            val endDistance = if (nextIndex == 0) length else distances[nextIndex]
            val progress = (wrappedDistance - startDistance) / (endDistance - startDistance)
            val start = points[index]
            val end = points[nextIndex]
            return RoadCenterlinePoint(
                start.x + (end.x - start.x) * progress,
                start.y + (end.y - start.y) * progress
            )
        }
    }

    private const val OUTBOUND_DISTANCE_VIEWPORTS = 2.5f
    private const val CORNER_RADIUS_ROAD_RATIO = 1.3f
    private const val CORNER_RADIUS_CELL_RATIO = 1.05f
    private const val CORNER_CURVE_STEPS = 8
    private const val LOOP_JOURNEY_FRACTION = 0.92f
    private const val LOOP_JOURNEY_ENTRY_FRACTION = 1f - LOOP_JOURNEY_FRACTION
    private const val LOOP_DISTANCE_EPSILON = 0.0001f
    private const val CONNECTOR_ROAD_OVERLAP_CELL_RATIO = 0.02f
}
