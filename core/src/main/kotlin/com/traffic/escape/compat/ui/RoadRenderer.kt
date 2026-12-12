package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Matrix4
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition

class RoadRenderer(private val shapes: ShapeRenderer) {
    var projection: Matrix4 = Matrix4()
    private var screenWidth = 0f
    private var screenHeight = 0f
    private var loop: RoadLoopBounds? = null
    private var exits: List<ExitRoadConnector> = emptyList()
    private var departureRoutes: List<RoadDepartureRoute> = emptyList()

    fun resize(level: LevelDefinition, layout: GameLayout) {
        screenWidth = layout.screenWidth
        screenHeight = layout.screenHeight
        loop = RoadEnvironmentLayout.loopBounds(layout)
        exits = RoadEnvironmentLayout.exitRoadConnectors(level, layout)
        departureRoutes = RoadDepartureLayout.create(level, layout)
    }

    fun draw() {
        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = PARKING_SURFACE
        shapes.rect(0f, 0f, screenWidth, screenHeight)
        loop?.let(::drawLoopSurroundings)
        loop?.let(::drawLoop)
        exits.forEach(::drawExitConnector)
        departureRoutes.forEach { route ->
            drawRoadStrip(route.entryCenterline, route.roadWidth)
            drawRoadStrip(route.centerline, route.roadWidth)
        }
        departureRoutes.forEach(::drawDepartureMarkings)
        shapes.end()
    }

    private fun drawLoopSurroundings(bounds: RoadLoopBounds) {
        val halfRoadWidth = bounds.roadWidth / 2f
        val sidewalkExtension = halfRoadWidth + bounds.curbWidth + bounds.sidewalkWidth
        val curbExtension = halfRoadWidth + bounds.curbWidth
        val spanX = bounds.right - bounds.left
        val spanY = bounds.top - bounds.bottom

        shapes.color = SIDEWALK_SURFACE
        shapes.rect(
            bounds.left - sidewalkExtension,
            bounds.top + curbExtension,
            spanX + sidewalkExtension * 2f,
            bounds.sidewalkWidth
        )
        shapes.rect(
            bounds.left - sidewalkExtension,
            bounds.bottom - sidewalkExtension,
            spanX + sidewalkExtension * 2f,
            bounds.sidewalkWidth
        )
        shapes.rect(
            bounds.left - sidewalkExtension,
            bounds.bottom - sidewalkExtension,
            bounds.sidewalkWidth,
            spanY + sidewalkExtension * 2f
        )
        shapes.rect(
            bounds.right + curbExtension,
            bounds.bottom - sidewalkExtension,
            bounds.sidewalkWidth,
            spanY + sidewalkExtension * 2f
        )

        shapes.color = CURB_SURFACE
        shapes.rect(
            bounds.left - curbExtension,
            bounds.top + halfRoadWidth,
            spanX + curbExtension * 2f,
            bounds.curbWidth
        )
        shapes.rect(
            bounds.left - curbExtension,
            bounds.bottom - curbExtension,
            spanX + curbExtension * 2f,
            bounds.curbWidth
        )
        shapes.rect(
            bounds.left - curbExtension,
            bounds.bottom - curbExtension,
            bounds.curbWidth,
            spanY + curbExtension * 2f
        )
        shapes.rect(
            bounds.right + halfRoadWidth,
            bounds.bottom - curbExtension,
            bounds.curbWidth,
            spanY + curbExtension * 2f
        )
    }

    private fun drawLoop(bounds: RoadLoopBounds) {
        val halfRoadWidth = bounds.roadWidth / 2f
        shapes.color = ROAD_SURFACE
        shapes.rect(
            bounds.left - halfRoadWidth,
            bounds.top - halfRoadWidth,
            bounds.right - bounds.left + bounds.roadWidth,
            bounds.roadWidth
        )
        shapes.rect(
            bounds.left - halfRoadWidth,
            bounds.bottom - halfRoadWidth,
            bounds.right - bounds.left + bounds.roadWidth,
            bounds.roadWidth
        )
        shapes.rect(
            bounds.left - halfRoadWidth,
            bounds.bottom,
            bounds.roadWidth,
            bounds.top - bounds.bottom
        )
        shapes.rect(
            bounds.right - halfRoadWidth,
            bounds.bottom,
            bounds.roadWidth,
            bounds.top - bounds.bottom
        )

        shapes.color = LANE_MARKING
        val lineWidth = bounds.roadWidth * 0.035f
        val dashLength = bounds.roadWidth * 0.8f
        val dashGap = bounds.roadWidth * 0.65f
        drawHorizontalDashes(
            bounds.left + bounds.cornerRadiusX,
            bounds.right - bounds.cornerRadiusX,
            bounds.top,
            lineWidth,
            dashLength,
            dashGap
        )
        drawHorizontalDashes(
            bounds.left + bounds.cornerRadiusX,
            bounds.right - bounds.cornerRadiusX,
            bounds.bottom,
            lineWidth,
            dashLength,
            dashGap
        )
        drawVerticalDashes(
            bounds.bottom + bounds.cornerRadiusY,
            bounds.top - bounds.cornerRadiusY,
            bounds.left,
            lineWidth,
            dashLength,
            dashGap
        )
        drawVerticalDashes(
            bounds.bottom + bounds.cornerRadiusY,
            bounds.top - bounds.cornerRadiusY,
            bounds.right,
            lineWidth,
            dashLength,
            dashGap
        )
    }

    private fun drawExitConnector(connector: ExitRoadConnector) {
        val bounds = connector.bounds
        shapes.color = ROAD_SURFACE
        shapes.rect(bounds.left, bounds.bottom, bounds.width, bounds.height)
        shapes.color = LANE_MARKING
        val lineWidth = minOf(bounds.width, bounds.height) * 0.035f
        val dashLength = minOf(bounds.width, bounds.height) * 0.28f
        val dashGap = minOf(bounds.width, bounds.height) * 0.2f
        if (bounds.height > bounds.width) {
            drawVerticalDashes(
                bounds.bottom,
                bounds.top,
                (bounds.left + bounds.right) / 2f,
                lineWidth,
                dashLength,
                dashGap
            )
        } else {
            drawHorizontalDashes(
                bounds.left,
                bounds.right,
                (bounds.bottom + bounds.top) / 2f,
                lineWidth,
                dashLength,
                dashGap
            )
        }
    }

    private fun drawRoadStrip(points: List<RoadCenterlinePoint>, roadWidth: Float) {
        val halfWidth = roadWidth / 2f
        var previousNormalX = 0f
        var previousNormalY = 0f
        var previousPoint: RoadCenterlinePoint? = null

        shapes.color = ROAD_SURFACE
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
        when (route.exit.side) {
            ExitSide.TOP,
            ExitSide.BOTTOM -> drawVerticalDashes(
                minOf(route.departurePoint.second, route.destination.second),
                maxOf(route.departurePoint.second, route.destination.second),
                route.departurePoint.first,
                lineWidth,
                dashLength,
                dashGap
            )
            ExitSide.LEFT,
            ExitSide.RIGHT -> drawHorizontalDashes(
                minOf(route.departurePoint.first, route.destination.first),
                maxOf(route.departurePoint.first, route.destination.first),
                route.departurePoint.second,
                lineWidth,
                dashLength,
                dashGap
            )
        }
    }

    private fun drawHorizontalDashes(
        start: Float,
        end: Float,
        centerY: Float,
        thickness: Float,
        dashLength: Float,
        gap: Float
    ) {
        var x = start
        while (x < end) {
            val length = minOf(dashLength, end - x)
            shapes.rect(x, centerY - thickness / 2f, length, thickness)
            x += dashLength + gap
        }
    }

    private fun drawVerticalDashes(
        start: Float,
        end: Float,
        centerX: Float,
        thickness: Float,
        dashLength: Float,
        gap: Float
    ) {
        var y = start
        while (y < end) {
            val length = minOf(dashLength, end - y)
            shapes.rect(centerX - thickness / 2f, y, thickness, length)
            y += dashLength + gap
        }
    }

    private companion object {
        val PARKING_SURFACE = Color(0.19f, 0.2f, 0.21f, 1f)
        val ROAD_SURFACE = Color(0.13f, 0.14f, 0.16f, 1f)
        val LANE_MARKING = Color(0.68f, 0.64f, 0.47f, 0.9f)
        val CURB_SURFACE = Color(0.29f, 0.3f, 0.3f, 1f)
        val SIDEWALK_SURFACE = Color(0.36f, 0.36f, 0.34f, 1f)
    }
}
