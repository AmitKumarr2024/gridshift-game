package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Matrix4
import com.traffic.escape.compat.model.LevelDefinition

class RoadRenderer(private val shapes: ShapeRenderer) {
    var projection: Matrix4 = Matrix4()
    private var screenWidth = 0f
    private var screenHeight = 0f
    private var loop: RoadLoopBounds? = null
    private var exits: List<ExitRoadConnector> = emptyList()

    fun resize(level: LevelDefinition, layout: GameLayout) {
        screenWidth = layout.screenWidth
        screenHeight = layout.screenHeight
        loop = RoadEnvironmentLayout.loopBounds(layout)
        exits = RoadEnvironmentLayout.exitRoadConnectors(level, layout)
    }

    fun draw() {
        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = PARKING_SURFACE
        shapes.rect(0f, 0f, screenWidth, screenHeight)
        loop?.let(::drawLoop)
        exits.forEach(::drawExitConnector)
        shapes.end()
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
    }
}
