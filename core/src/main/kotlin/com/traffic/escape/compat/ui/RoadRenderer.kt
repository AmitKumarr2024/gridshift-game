package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Matrix4
import com.traffic.escape.compat.model.LevelDefinition
import kotlin.math.abs
import kotlin.math.hypot

data class RoadSurfaceQuad(
    val first: WorldPoint,
    val second: WorldPoint,
    val third: WorldPoint,
    val fourth: WorldPoint
)

data class RoadLaneMarking(val points: List<RoadCenterlinePoint>)

object RoadSurfaceGeometry {
    fun centerlineDashes(
        centerline: List<RoadCenterlinePoint>,
        roadWidth: Float
    ): List<RoadLaneMarking> {
        if (centerline.size < 2 || roadWidth <= 0f) return emptyList()

        val dashLength = roadWidth * LANE_DASH_LENGTH_RATIO
        val dashGap = roadWidth * LANE_DASH_GAP_RATIO
        val markings = mutableListOf<RoadLaneMarking>()
        var runStart: RoadCenterlinePoint? = null
        var runEnd: RoadCenterlinePoint? = null
        var horizontalRun: Boolean? = null
        var runDirection = 0

        fun finishRun() {
            val start = runStart
            val end = runEnd
            if (start != null && end != null) {
                val dx = end.x - start.x
                val dy = end.y - start.y
                val runLength = hypot(dx, dy)
                val dashCount = ((runLength + dashGap) / (dashLength + dashGap)).toInt()
                if (dashCount > 0) {
                    val patternLength = dashCount * dashLength + (dashCount - 1) * dashGap
                    val inset = (runLength - patternLength) / 2f
                    repeat(dashCount) { index ->
                        val dashStart = inset + index * (dashLength + dashGap)
                        markings += RoadLaneMarking(
                            listOf(
                                interpolate(start, end, dashStart / runLength),
                                interpolate(start, end, (dashStart + dashLength) / runLength)
                            )
                        )
                    }
                }
            }
            runStart = null
            runEnd = null
            horizontalRun = null
            runDirection = 0
        }

        centerline.zipWithNext().forEach { (start, end) ->
            val dx = end.x - start.x
            val dy = end.y - start.y
            val horizontal = when {
                abs(dy) <= STRAIGHT_SEGMENT_TOLERANCE && abs(dx) > STRAIGHT_SEGMENT_TOLERANCE -> true
                abs(dx) <= STRAIGHT_SEGMENT_TOLERANCE && abs(dy) > STRAIGHT_SEGMENT_TOLERANCE -> false
                else -> null
            }
            if (horizontal == null) {
                finishRun()
                return@forEach
            }
            val direction = if (if (horizontal) dx > 0f else dy > 0f) 1 else -1
            val currentEnd = runEnd
            val canExtend = currentEnd != null &&
                horizontalRun == horizontal &&
                runDirection == direction &&
                if (horizontal) {
                    abs(currentEnd.y - start.y) <= STRAIGHT_SEGMENT_TOLERANCE
                } else {
                    abs(currentEnd.x - start.x) <= STRAIGHT_SEGMENT_TOLERANCE
                }
            if (!canExtend) {
                finishRun()
                runStart = start
                horizontalRun = horizontal
                runDirection = direction
            }
            runEnd = end
        }
        finishRun()
        return markings
    }

    fun crossingStripes(crossing: PedestrianCrossingMarking): List<RoadSurfaceQuad> {
        val acrossX = -crossing.tangentY
        val acrossY = crossing.tangentX
        val halfRoadWidth = crossing.roadWidth / 2f
        val stripeHalfLength = maxOf(1f, crossing.roadWidth * 0.045f)
        val stripeSpacing = crossing.roadWidth * 0.18f
        return List(CROSSWALK_STRIPE_COUNT) { index ->
            val offset = (index - (CROSSWALK_STRIPE_COUNT - 1) / 2f) * stripeSpacing
            val centerX = crossing.centerX + crossing.tangentX * offset
            val centerY = crossing.centerY + crossing.tangentY * offset
            RoadSurfaceQuad(
                first = WorldPoint(
                    centerX - crossing.tangentX * stripeHalfLength - acrossX * halfRoadWidth,
                    centerY - crossing.tangentY * stripeHalfLength - acrossY * halfRoadWidth
                ),
                second = WorldPoint(
                    centerX + crossing.tangentX * stripeHalfLength - acrossX * halfRoadWidth,
                    centerY + crossing.tangentY * stripeHalfLength - acrossY * halfRoadWidth
                ),
                third = WorldPoint(
                    centerX + crossing.tangentX * stripeHalfLength + acrossX * halfRoadWidth,
                    centerY + crossing.tangentY * stripeHalfLength + acrossY * halfRoadWidth
                ),
                fourth = WorldPoint(
                    centerX - crossing.tangentX * stripeHalfLength + acrossX * halfRoadWidth,
                    centerY - crossing.tangentY * stripeHalfLength + acrossY * halfRoadWidth
                )
            )
        }
    }

    fun crossingBounds(crossing: PedestrianCrossingMarking): DecorationBounds {
        val stripes = crossingStripes(crossing)
        return DecorationBounds(
            left = stripes.minOf { minOf(it.first.x, it.second.x, it.third.x, it.fourth.x) },
            bottom = stripes.minOf { minOf(it.first.y, it.second.y, it.third.y, it.fourth.y) },
            right = stripes.maxOf { maxOf(it.first.x, it.second.x, it.third.x, it.fourth.x) },
            top = stripes.maxOf { maxOf(it.first.y, it.second.y, it.third.y, it.fourth.y) }
        )
    }

    private fun interpolate(
        start: RoadCenterlinePoint,
        end: RoadCenterlinePoint,
        progress: Float
    ) = RoadCenterlinePoint(
        start.x + (end.x - start.x) * progress,
        start.y + (end.y - start.y) * progress
    )

    private const val STRAIGHT_SEGMENT_TOLERANCE = 0.001f
    private const val LANE_DASH_LENGTH_RATIO = 0.46f
    private const val LANE_DASH_GAP_RATIO = 0.32f
    private const val CROSSWALK_STRIPE_COUNT = 5
}

internal object RoadSurfacePalette {
    val GROUND = Color(0.12f, 0.34f, 0.13f, 1f)
    val ASPHALT = Color(0.17f, 0.18f, 0.2f, 1f)
    val LANE_MARKING = Color(0.96f, 0.82f, 0.43f, 0.94f)
    val CROSSWALK = Color(0.92f, 0.91f, 0.84f, 1f)
    val RIVER_GRASS_BANK = Color(0.24f, 0.48f, 0.16f, 1f)
    val RIVER_STONE_BANK = Color(0.48f, 0.47f, 0.39f, 1f)
    val RIVER_STONE = Color(0.67f, 0.65f, 0.54f, 1f)
    val RIVER_WATER = Color(0.08f, 0.53f, 0.78f, 1f)
    val RIVER_FLOW = Color(0.78f, 0.95f, 1f, 0.9f)
}

private data class RoadSurfaceStrip(
    val centerline: List<RoadCenterlinePoint>,
    val roadWidth: Float,
    val curbWidth: Float
)

class RoadRenderer(private val shapes: ShapeRenderer) {
    var projection: Matrix4 = Matrix4()
    var backgroundProjection: Matrix4 = Matrix4()
    private var screenWidth = 0f
    private var screenHeight = 0f
    private var roadStrips: List<RoadSurfaceStrip> = emptyList()
    private var departureRoadStrips: List<RoadSurfaceStrip> = emptyList()
    private var perimeterLaneMarkings: List<RoadLaneMarking> = emptyList()
    private var departureLaneMarkings: List<RoadLaneMarking> = emptyList()
    private var laneMarkingWidth = 0f
    private var crossingStripes: List<RoadSurfaceQuad> = emptyList()
    private var rivers: List<HeavenRiverPath> = emptyList()
    private var riverPhase = 0f

    fun resize(
        level: LevelDefinition,
        layout: GameLayout,
        worldProjection: WorldProjection? = null
    ) {
        screenWidth = layout.screenWidth
        screenHeight = layout.screenHeight
        rivers = HeavenRiverLayout.create(layout, worldProjection)
        val metrics = RoadEnvironmentLayout.roadMetrics(layout)
        val perimeterCenterline = RoadNetworkLayout.perimeterCenterline(layout)
        perimeterLaneMarkings = RoadSurfaceGeometry.centerlineDashes(
            perimeterCenterline,
            metrics.roadWidth
        )
        laneMarkingWidth = metrics.roadWidth * LANE_MARKING_WIDTH_RATIO
        val routes = RoadDepartureLayout.create(level, layout, worldProjection)
        departureRoadStrips = routes.map { route ->
            RoadSurfaceStrip(
                route.centerline,
                route.roadWidth,
                metrics.curbWidth
            )
        }
        departureLaneMarkings = routes.flatMap { route ->
            val networkIndex = route.centerline.indices.minByOrNull { index ->
                val point = route.centerline[index]
                hypot(point.x - route.networkPoint.first, point.y - route.networkPoint.second)
            } ?: return@flatMap emptyList()
            RoadSurfaceGeometry.centerlineDashes(
                route.centerline.take(networkIndex + 1),
                metrics.roadWidth
            )
        }.distinct()
        roadStrips = buildList {
            add(
                RoadSurfaceStrip(
                    perimeterCenterline,
                    metrics.roadWidth,
                    metrics.curbWidth
                )
            )
        }.distinctBy { it.centerline to it.roadWidth }
        crossingStripes = PedestrianLayout.crossingMarkings(level, layout, worldProjection)
            .flatMap(RoadSurfaceGeometry::crossingStripes)
    }

    fun update(delta: Float) {
        require(delta >= 0f)
        riverPhase = (riverPhase + delta * RIVER_FLOW_SPEED) % 1f
    }

    fun draw() {
        drawGround()
        drawRoadNetwork()
    }

    fun drawGround() {
        shapes.projectionMatrix = backgroundProjection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = RoadSurfacePalette.GROUND
        shapes.rect(0f, 0f, screenWidth, screenHeight)
        shapes.end()
    }

    fun drawRoadNetwork() {
        shapes.projectionMatrix = backgroundProjection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        rivers.forEach(::drawRiver)
        shapes.end()

        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        roadStrips.forEach { strip ->
            drawRoadStrip(
                strip.centerline,
                strip.roadWidth + strip.curbWidth * 2f,
                RoadSurfacePalette.ASPHALT
            )
        }
        drawLaneMarkings(perimeterLaneMarkings)
        shapes.end()
    }

    fun drawDepartureConnections() {
        if (departureRoadStrips.isEmpty()) return

        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        departureRoadStrips.forEach { strip ->
            drawRoadStrip(
                strip.centerline,
                strip.roadWidth + strip.curbWidth * 2f,
                RoadSurfacePalette.ASPHALT
            )
        }
        drawLaneMarkings(departureLaneMarkings)
        drawCrossingMarkings()
        shapes.end()
    }

    private fun drawLaneMarkings(markings: List<RoadLaneMarking>) {
        shapes.color = RoadSurfacePalette.LANE_MARKING
        markings.forEach { marking ->
            val points = marking.points
            for (index in 0 until points.lastIndex) {
                val start = points[index]
                val end = points[index + 1]
                shapes.rectLine(
                    start.x,
                    start.y,
                    end.x,
                    end.y,
                    laneMarkingWidth
                )
            }
        }
    }

    private fun drawCrossingMarkings() {
        shapes.color = RoadSurfacePalette.CROSSWALK
        crossingStripes.forEach { stripe ->
            shapes.triangle(
                stripe.first.x, stripe.first.y,
                stripe.second.x, stripe.second.y,
                stripe.third.x, stripe.third.y
            )
            shapes.triangle(
                stripe.first.x, stripe.first.y,
                stripe.third.x, stripe.third.y,
                stripe.fourth.x, stripe.fourth.y
            )
        }
    }

    private fun drawRiver(river: HeavenRiverPath) {
        drawRiverLine(river.points, river.width * RIVER_GRASS_BANK_WIDTH_RATIO, RoadSurfacePalette.RIVER_GRASS_BANK)
        drawRiverLine(river.points, river.width, RoadSurfacePalette.RIVER_STONE_BANK)
        drawRiverLine(river.points, river.width * RIVER_WATER_WIDTH_RATIO, RoadSurfacePalette.RIVER_WATER)
        drawRiverStones(river)
        repeat(RIVER_FLOW_STREAK_COUNT) { index ->
            val start = (riverPhase + index.toFloat() / RIVER_FLOW_STREAK_COUNT) % 1f
            val end = start + RIVER_FLOW_STREAK_LENGTH
            if (end <= 1f) {
                shapes.color = RoadSurfacePalette.RIVER_FLOW
                val firstX = pointAlongX(river, start)
                val firstY = pointAlongY(river, start)
                val lastX = pointAlongX(river, end)
                val lastY = pointAlongY(river, end)
                shapes.rectLine(firstX, firstY, lastX, lastY, maxOf(1f, river.width * RIVER_FLOW_WIDTH_RATIO))
            }
        }
    }

    private fun drawRiverStones(river: HeavenRiverPath) {
        shapes.color = RoadSurfacePalette.RIVER_STONE
        var index = 2
        while (index < river.points.lastIndex) {
            val previous = river.points[index - 1]
            val next = river.points[index + 1]
            val center = river.points[index]
            val dx = next.x - previous.x
            val dy = next.y - previous.y
            val length = maxOf(0.001f, kotlin.math.hypot(dx, dy))
            val side = if (index % 2 == 0) 1f else -1f
            val offset = river.width * RIVER_STONE_OFFSET_RATIO * side
            shapes.circle(
                center.x - dy / length * offset,
                center.y + dx / length * offset,
                maxOf(1f, river.width * RIVER_STONE_RADIUS_RATIO)
            )
            index += RIVER_STONE_SPACING_POINTS
        }
    }

    private fun drawRiverLine(points: List<WorldPoint>, width: Float, color: Color) {
        shapes.color = color
        for (index in 0 until points.lastIndex) {
            val start = points[index]
            val end = points[index + 1]
            shapes.rectLine(start.x, start.y, end.x, end.y, width)
        }
        val radius = width / 2f
        points.forEach { point ->
            shapes.circle(point.x, point.y, radius, ROUND_JOIN_SEGMENTS)
        }
    }

    private fun pointAlongX(river: HeavenRiverPath, progress: Float): Float {
        val position = progress.coerceIn(0f, 1f) * (river.points.size - 1)
        val index = position.toInt().coerceAtMost(river.points.lastIndex - 1)
        val fraction = position - index
        val startIndex = if (river.flowsLeft) river.points.lastIndex - index else index
        val endIndex = if (river.flowsLeft) startIndex - 1 else startIndex + 1
        val start = river.points[startIndex]
        val end = river.points[endIndex]
        return start.x + (end.x - start.x) * fraction
    }

    private fun pointAlongY(river: HeavenRiverPath, progress: Float): Float {
        val position = progress.coerceIn(0f, 1f) * (river.points.size - 1)
        val index = position.toInt().coerceAtMost(river.points.lastIndex - 1)
        val fraction = position - index
        val startIndex = if (river.flowsLeft) river.points.lastIndex - index else index
        val endIndex = if (river.flowsLeft) startIndex - 1 else startIndex + 1
        val start = river.points[startIndex]
        val end = river.points[endIndex]
        return start.y + (end.y - start.y) * fraction
    }

    private fun drawRoadStrip(
        points: List<RoadCenterlinePoint>,
        roadWidth: Float,
        color: Color
    ) {
        val halfWidth = roadWidth / 2f

        shapes.color = color
        for (index in 0 until points.lastIndex) {
            val start = points[index]
            val end = points[index + 1]
            val dx = end.x - start.x
            val dy = end.y - start.y
            val length = hypot(dx, dy)
            if (length <= 0.0001f) continue
            val normalX = -dy / length * halfWidth
            val normalY = dx / length * halfWidth

            val startLeftX = start.x + normalX
            val startLeftY = start.y + normalY
            val startRightX = start.x - normalX
            val startRightY = start.y - normalY
            val endLeftX = end.x + normalX
            val endLeftY = end.y + normalY
            val endRightX = end.x - normalX
            val endRightY = end.y - normalY
            shapes.triangle(
                startLeftX, startLeftY,
                startRightX, startRightY,
                endLeftX, endLeftY
            )
            shapes.triangle(
                startRightX, startRightY,
                endRightX, endRightY,
                endLeftX, endLeftY
            )
        }
        points.forEach { point ->
            shapes.circle(point.x, point.y, halfWidth, ROUND_JOIN_SEGMENTS)
        }
    }

    private companion object {
        const val ROUND_JOIN_SEGMENTS = 24
        const val RIVER_FLOW_SPEED = 0.2f
        const val RIVER_FLOW_STREAK_COUNT = 4
        const val RIVER_FLOW_STREAK_LENGTH = 0.055f
        const val RIVER_FLOW_WIDTH_RATIO = 0.075f
        const val RIVER_GRASS_BANK_WIDTH_RATIO = 1.4f
        const val RIVER_WATER_WIDTH_RATIO = 0.72f
        const val RIVER_STONE_OFFSET_RATIO = 0.46f
        const val RIVER_STONE_RADIUS_RATIO = 0.075f
        const val RIVER_STONE_SPACING_POINTS = 3
        const val LANE_MARKING_WIDTH_RATIO = 0.065f
    }
}
