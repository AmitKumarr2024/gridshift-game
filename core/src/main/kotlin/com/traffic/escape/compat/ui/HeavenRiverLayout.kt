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
        val gameplay = if (layout.screenWidth > layout.screenHeight) {
            layout.gameplayBounds
        } else {
            DecorationBounds(0f, 0f, layout.screenWidth, layout.screenHeight)
        }
        return listOfNotNull(
            createRiver(layout, topOfRoads, gameplay.top - topOfRoads, projection, false, 0.4f),
            createRiver(layout, bottomOfRoads, bottomOfRoads - gameplay.bottom, projection, true, 2.1f)
        )
    }

    private fun createRiver(
        layout: GameLayout,
        roadEdge: Float,
        availableSpace: Float,
        projection: WorldProjection?,
        flowsLeft: Boolean,
        phase: Float
    ): HeavenRiverPath? {
        val space = availableSpace.takeIf { it > 0f } ?: return null
        val width = minOf(
            layout.cellSize * (projection?.fitScale ?: 1f) * RIVER_WIDTH_CELL_RATIO,
            space * 0.18f
        )
        if (space < width * MIN_CLEARANCE_WIDTH_RATIO) return null

        val centerY = if (flowsLeft) {
            roadEdge - space * RIVER_CENTER_CLEARANCE_RATIO
        } else {
            roadEdge + space * RIVER_CENTER_CLEARANCE_RATIO
        }
        val amplitude = space * RIVER_WAVE_AMPLITUDE_RATIO
        val points = (0..RIVER_POINT_COUNT).map { index ->
            val ratio = index.toFloat() / RIVER_POINT_COUNT
            val xPadding = width / 2f + RIVER_SCREEN_EDGE_PADDING
            val x = xPadding + (layout.screenWidth - xPadding * 2f) * ratio
            val wave = (
                sin(ratio * PI.toFloat() * 2f + phase) * 0.68f +
                    sin(ratio * PI.toFloat() * 5f + phase * 1.7f) * 0.32f
                ) * amplitude
            val y = if (flowsLeft) centerY - wave else centerY + wave
            WorldPoint(x, y)
        }
        return HeavenRiverPath(points, width, flowsLeft)
    }

    private const val RIVER_WIDTH_CELL_RATIO = 0.72f
    private const val MIN_CLEARANCE_WIDTH_RATIO = 2.8f
    private const val RIVER_CENTER_CLEARANCE_RATIO = 0.56f
    private const val RIVER_WAVE_AMPLITUDE_RATIO = 0.13f
    private const val RIVER_POINT_COUNT = 24
    private const val RIVER_SCREEN_EDGE_PADDING = 0.05f
}
