package com.traffic.escape.compat.ui

import kotlin.math.PI
import kotlin.math.sin

data class HeavenRiverPath(
    val points: List<WorldPoint>,
    val width: Float,
    val flowsLeft: Boolean
) {
    val bounds: DecorationBounds
        get() = DecorationBounds(
            points.minOf { it.x } - width / 2f,
            points.minOf { it.y } - width / 2f,
            points.maxOf { it.x } + width / 2f,
            points.maxOf { it.y } + width / 2f
        )
}

object HeavenRiverLayout {
    fun create(layout: GameLayout, projection: WorldProjection? = null): List<HeavenRiverPath> {
        val roadBounds = RoadEnvironmentLayout.perimeterRoadSurfaceBounds(layout)
            .map { bounds -> projection?.project(bounds) ?: bounds }
        val topOfRoads = roadBounds.maxOfOrNull { it.top } ?: return emptyList()
        val bottomOfRoads = roadBounds.minOfOrNull { it.bottom } ?: return emptyList()
        val gameplay = DecorationBounds(0f, 0f, layout.screenWidth, layout.screenHeight)
        return listOfNotNull(
            createRiver(layout, topOfRoads, gameplay.top - topOfRoads, projection, false),
            createRiver(layout, bottomOfRoads, bottomOfRoads - gameplay.bottom, projection, true)
        )
    }

    private fun createRiver(
        layout: GameLayout,
        roadEdge: Float,
        availableSpace: Float,
        projection: WorldProjection?,
        flowsLeft: Boolean
    ): HeavenRiverPath? {
        val space = availableSpace.takeIf { it > 0f } ?: return null
        val width = minOf(
            layout.cellSize * (projection?.fitScale ?: 1f) * RIVER_WIDTH_CELL_RATIO,
            space * 0.18f
        )
        if (space < width * MIN_CLEARANCE_WIDTH_RATIO) return null

        val centerline = if (flowsLeft) BOTTOM_RIVER_CENTERLINE else TOP_RIVER_CENTERLINE
        val points = (0..RIVER_POINT_COUNT).map { index ->
            val ratio = index.toFloat() / RIVER_POINT_COUNT
            val xPadding = width / 2f + RIVER_SCREEN_EDGE_PADDING
            val x = xPadding + (layout.screenWidth - xPadding * 2f) * ratio
            val requestedY = layout.screenHeight * (1f - sampleCenterlineY(centerline, ratio))
            val y = if (flowsLeft) {
                requestedY.coerceIn(width / 2f, roadEdge - width / 2f)
            } else {
                requestedY.coerceIn(roadEdge + width / 2f, layout.screenHeight - width / 2f)
            }
            WorldPoint(x, y)
        }
        return HeavenRiverPath(points, width, flowsLeft)
    }

    private fun sampleCenterlineY(centerline: List<RiverCurvePoint>, x: Float): Float {
        var segment = 0
        while (segment < centerline.lastIndex - 1 && x > centerline[segment + 1].x) {
            segment++
        }

        val start = centerline[segment]
        val end = centerline[segment + 1]
        val previous = centerline[(segment - 1).coerceAtLeast(0)]
        val next = centerline[(segment + 2).coerceAtMost(centerline.lastIndex)]
        val segmentWidth = end.x - start.x
        val t = ((x - start.x) / segmentWidth).coerceIn(0f, 1f)
        val startTangent = if (segment == 0) {
            end.yFromTop - start.yFromTop
        } else {
            (end.yFromTop - previous.yFromTop) /
                (end.x - previous.x) * segmentWidth
        }
        val endTangent = if (segment + 1 == centerline.lastIndex) {
            end.yFromTop - start.yFromTop
        } else {
            (next.yFromTop - start.yFromTop) /
                (next.x - start.x) * segmentWidth
        }
        val t2 = t * t
        val t3 = t2 * t
        return (
            (2f * t3 - 3f * t2 + 1f) * start.yFromTop +
                (t3 - 2f * t2 + t) * startTangent +
                (-2f * t3 + 3f * t2) * end.yFromTop +
                (t3 - t2) * endTangent
            ).coerceIn(0f, 1f)
    }

    private data class RiverCurvePoint(val x: Float, val yFromTop: Float)

    private val TOP_RIVER_CENTERLINE = listOf(
        RiverCurvePoint(0f, 0.105f),
        RiverCurvePoint(0.12f, 0.091f),
        RiverCurvePoint(0.27f, 0.086f),
        RiverCurvePoint(0.42f, 0.103f),
        RiverCurvePoint(0.57f, 0.105f),
        RiverCurvePoint(0.72f, 0.089f),
        RiverCurvePoint(0.87f, 0.085f),
        RiverCurvePoint(1f, 0.105f)
    )
    private val BOTTOM_RIVER_CENTERLINE = listOf(
        RiverCurvePoint(0f, 0.907f),
        RiverCurvePoint(0.12f, 0.891f),
        RiverCurvePoint(0.27f, 0.889f),
        RiverCurvePoint(0.42f, 0.908f),
        RiverCurvePoint(0.57f, 0.917f),
        RiverCurvePoint(0.72f, 0.896f),
        RiverCurvePoint(0.87f, 0.883f),
        RiverCurvePoint(1f, 0.905f)
    )

    private const val RIVER_WIDTH_CELL_RATIO = 0.72f
    private const val MIN_CLEARANCE_WIDTH_RATIO = 2.8f
    private const val RIVER_POINT_COUNT = 24
    private const val RIVER_SCREEN_EDGE_PADDING = 0.05f
}
