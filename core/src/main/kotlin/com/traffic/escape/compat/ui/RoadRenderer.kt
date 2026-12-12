package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Matrix4
import com.traffic.escape.compat.model.LevelDefinition

class RoadRenderer(private val shapes: ShapeRenderer) {
    var projection: Matrix4 = Matrix4()
    var backgroundProjection: Matrix4 = Matrix4()
    private var screenWidth = 0f
    private var screenHeight = 0f
    private var sidewalkSegments: List<DecorationBounds> = emptyList()
    private var roadMetrics: RoadSurfaceMetrics? = null
    private var departureRoutes: List<RoadDepartureRoute> = emptyList()
    private var sharedGate: SharedExitGateGeometry? = null

    fun resize(
        level: LevelDefinition,
        layout: GameLayout,
        worldProjection: WorldProjection? = null
    ) {
        screenWidth = layout.screenWidth
        screenHeight = layout.screenHeight
        roadMetrics = RoadEnvironmentLayout.roadMetrics(layout)
        sidewalkSegments = RoadEnvironmentLayout.sidewalkSegments(layout)
        departureRoutes = RoadDepartureLayout.create(level, layout, worldProjection)
        sharedGate = SharedExitGateLayout.create(level, layout)
    }

    fun draw() {
        shapes.projectionMatrix = backgroundProjection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = GROUND_SURFACE
        shapes.rect(0f, 0f, screenWidth, screenHeight)
        shapes.end()

        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        drawCitySidewalks()
        roadMetrics?.let { metrics ->
            departureRoutes.forEach { route ->
                drawRoadStrip(
                    route.centerline,
                    route.roadWidth + 2f * (metrics.curbWidth + metrics.sidewalkWidth),
                    SIDEWALK_SURFACE
                )
            }
            departureRoutes.forEach { route ->
                drawRoadStrip(
                    route.centerline,
                    route.roadWidth + 2f * metrics.curbWidth,
                    CURB_SURFACE
                )
            }
            departureRoutes.forEach { route ->
                drawRoadStrip(route.centerline, route.roadWidth, ROAD_SURFACE)
            }
        }
        departureRoutes.forEach(::drawDepartureMarkings)
        roadMetrics?.let { metrics ->
            sharedGate?.let { gate -> drawSharedExitGate(gate, metrics.roadWidth) }
        }
        shapes.end()
    }

    private fun drawSharedExitGate(gate: SharedExitGateGeometry, roadWidth: Float) {
        val halfRoadWidth = roadWidth / 2f
        val gateBandHeight = roadWidth * GATE_BAND_HEIGHT_RATIO
        val left = gate.gatePoint.first - halfRoadWidth
        val bottom = gate.gatePoint.second - gateBandHeight / 2f
        val stripeWidth = roadWidth / GATE_STRIPE_COUNT
        repeat(GATE_STRIPE_COUNT) { index ->
            shapes.color = if (index % 2 == 0) GATE_STRIPE_LIGHT else GATE_STRIPE_DARK
            shapes.rect(
                left + index * stripeWidth,
                bottom,
                stripeWidth,
                gateBandHeight
            )
        }

        val postSize = roadWidth * GATE_POST_SIZE_RATIO
        val postCenterY = gate.gatePoint.second
        shapes.color = GATE_POST
        shapes.rect(
            gate.gatePoint.first - halfRoadWidth - postSize,
            postCenterY - postSize / 2f,
            postSize,
            postSize
        )
        shapes.rect(
            gate.gatePoint.first + halfRoadWidth,
            postCenterY - postSize / 2f,
            postSize,
            postSize
        )

        val armWidth = postSize * GATE_ARM_WIDTH_RATIO
        val armLength = roadWidth * GATE_ARM_LENGTH_RATIO
        shapes.color = GATE_ARM
        shapes.rect(
            gate.gatePoint.first - halfRoadWidth - postSize / 2f - armWidth / 2f,
            postCenterY + postSize / 2f,
            armWidth,
            armLength
        )
        shapes.rect(
            gate.gatePoint.first + halfRoadWidth + postSize / 2f - armWidth / 2f,
            postCenterY + postSize / 2f,
            armWidth,
            armLength
        )
        shapes.color = GATE_STOP_LINE
        shapes.rect(
            left,
            postCenterY - gateBandHeight * GATE_STOP_LINE_HEIGHT_RATIO / 2f,
            roadWidth,
            gateBandHeight * GATE_STOP_LINE_HEIGHT_RATIO
        )
    }

    private fun drawCitySidewalks() {
        shapes.color = SIDEWALK_SURFACE
        sidewalkSegments.forEach { sidewalk ->
            shapes.rect(sidewalk.left, sidewalk.bottom, sidewalk.width, sidewalk.height)
        }
    }

    private fun drawRoadStrip(
        points: List<RoadCenterlinePoint>,
        roadWidth: Float,
        color: Color
    ) {
        val halfWidth = roadWidth / 2f
        var previousNormalX = 0f
        var previousNormalY = 0f
        var previousPoint: RoadCenterlinePoint? = null

        shapes.color = color
        points.zipWithNext().forEach { (start, end) ->
            val dx = end.x - start.x
            val dy = end.y - start.y
            val length = kotlin.math.hypot(dx, dy)
            if (length <= 0.0001f) return@forEach
            val normalX = -dy / length * halfWidth
            val normalY = dx / length * halfWidth

            previousPoint?.let { joint ->
                shapes.triangle(
                    joint.x,
                    joint.y,
                    joint.x + previousNormalX,
                    joint.y + previousNormalY,
                    joint.x + normalX,
                    joint.y + normalY
                )
                shapes.triangle(
                    joint.x,
                    joint.y,
                    joint.x - previousNormalX,
                    joint.y - previousNormalY,
                    joint.x - normalX,
                    joint.y - normalY
                )
            }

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

            previousPoint = end
            previousNormalX = normalX
            previousNormalY = normalY
        }
    }

    private fun drawDepartureMarkings(route: RoadDepartureRoute) {
        val lineWidth = route.roadWidth * 0.035f
        val dashLength = route.roadWidth * 0.8f
        val dashGap = route.roadWidth * 0.65f
        shapes.color = LANE_MARKING
        val totalLength = route.centerline.zipWithNext().sumOf { (start, end) ->
            kotlin.math.hypot(end.x - start.x, end.y - start.y).toDouble()
        }.toFloat()
        var dashStart = 0f
        while (dashStart < totalLength) {
            val dashEnd = minOf(dashStart + dashLength, totalLength)
            drawRoadStrip(
                listOf(
                    pointAtDistance(route.centerline, dashStart),
                    pointAtDistance(route.centerline, dashEnd)
                ),
                lineWidth,
                LANE_MARKING
            )
            dashStart += dashLength + dashGap
        }
    }

    private fun pointAtDistance(
        points: List<RoadCenterlinePoint>,
        distance: Float
    ): RoadCenterlinePoint {
        var remaining = distance
        points.zipWithNext().forEach { (start, end) ->
            val segmentLength = kotlin.math.hypot(end.x - start.x, end.y - start.y)
            if (remaining <= segmentLength) {
                val progress = if (segmentLength == 0f) 0f else remaining / segmentLength
                return RoadCenterlinePoint(
                    start.x + (end.x - start.x) * progress,
                    start.y + (end.y - start.y) * progress
                )
            }
            remaining -= segmentLength
        }
        return points.last()
    }

    private companion object {
        val GROUND_SURFACE = Color(0.22f, 0.32f, 0.24f, 1f)
        val ROAD_SURFACE = Color(0.13f, 0.14f, 0.16f, 1f)
        val LANE_MARKING = Color(0.68f, 0.64f, 0.47f, 0.9f)
        val CURB_SURFACE = Color(0.29f, 0.3f, 0.3f, 1f)
        val SIDEWALK_SURFACE = Color(0.36f, 0.36f, 0.34f, 1f)
        val GATE_STRIPE_LIGHT = Color(0.96f, 0.78f, 0.19f, 1f)
        val GATE_STRIPE_DARK = Color(0.16f, 0.16f, 0.17f, 1f)
        val GATE_POST = Color(0.9f, 0.22f, 0.12f, 1f)
        val GATE_ARM = Color(0.96f, 0.9f, 0.78f, 1f)
        val GATE_STOP_LINE = Color(0.95f, 0.89f, 0.69f, 1f)
        const val GATE_STRIPE_COUNT = 8
        const val GATE_BAND_HEIGHT_RATIO = 0.28f
        const val GATE_POST_SIZE_RATIO = 0.2f
        const val GATE_ARM_WIDTH_RATIO = 0.3f
        const val GATE_ARM_LENGTH_RATIO = 0.5f
        const val GATE_STOP_LINE_HEIGHT_RATIO = 0.12f
    }
}
