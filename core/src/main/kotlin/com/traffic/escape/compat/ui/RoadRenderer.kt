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
    private var perimeterCenterline: List<RoadCenterlinePoint> = emptyList()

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
        perimeterCenterline = RoadNetworkLayout.perimeterCenterline(layout)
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
            drawRoadStrip(
                perimeterCenterline,
                metrics.roadWidth + 2f * (metrics.curbWidth + metrics.sidewalkWidth),
                SIDEWALK_SURFACE
            )
            drawRoadStrip(
                perimeterCenterline,
                metrics.roadWidth + 2f * metrics.curbWidth,
                CURB_SURFACE
            )
            drawRoadStrip(perimeterCenterline, metrics.roadWidth, ROAD_SURFACE)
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
        shapes.end()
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

    private companion object {
        val GROUND_SURFACE = Color(0.66f, 0.61f, 0.51f, 1f)
        val ROAD_SURFACE = Color(0.17f, 0.18f, 0.2f, 1f)
        val CURB_SURFACE = Color(0.46f, 0.45f, 0.41f, 1f)
        val SIDEWALK_SURFACE = Color(0.73f, 0.7f, 0.64f, 1f)
    }
}
