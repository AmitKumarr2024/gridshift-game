package com.traffic.escape.compat.ui

data class RoadSurfaceMetrics(
    val roadWidth: Float,
    val curbWidth: Float,
    val sidewalkWidth: Float
)

data class CityBlockBounds(
    val sidewalk: DecorationBounds,
    val pedestrianPath: DecorationBounds
)

object RoadEnvironmentLayout {
    private const val ROAD_OFFSET_CELL_RATIO = 1.4f
    private const val ROAD_WIDTH_CELL_RATIO = 0.9f
    private const val CURB_WIDTH_CELL_RATIO = 0.05f
    private const val SIDEWALK_WIDTH_CELL_RATIO = 0.62f

    fun roadMetrics(layout: GameLayout): RoadSurfaceMetrics = RoadSurfaceMetrics(
        roadWidth = layout.cellSize * ROAD_WIDTH_CELL_RATIO,
        curbWidth = layout.cellSize * CURB_WIDTH_CELL_RATIO,
        sidewalkWidth = layout.cellSize * SIDEWALK_WIDTH_CELL_RATIO
    )

    fun roadCenterlineOffset(layout: GameLayout): Float =
        layout.cellSize * ROAD_OFFSET_CELL_RATIO

    fun cityBounds(layout: GameLayout): CityBlockBounds {
        val metrics = roadMetrics(layout)
        val pedestrianOffset = roadCenterlineOffset(layout) +
            metrics.roadWidth / 2f + metrics.curbWidth + metrics.sidewalkWidth / 2f
        val pedestrianPath = DecorationBounds(
            layout.boardLeft - pedestrianOffset,
            layout.boardBottom - pedestrianOffset,
            layout.boardRight + pedestrianOffset,
            layout.boardTop + pedestrianOffset
        )
        return CityBlockBounds(
            sidewalk = pedestrianPath.expanded(metrics.sidewalkWidth / 2f),
            pedestrianPath = pedestrianPath
        )
    }

    fun sidewalkSegments(layout: GameLayout): List<DecorationBounds> {
        val bounds = cityBounds(layout).sidewalk
        val width = roadMetrics(layout).sidewalkWidth
        val innerLeft = bounds.left + width
        val innerRight = bounds.right - width
        val innerBottom = bounds.bottom + width
        val innerTop = bounds.top - width
        return listOf(
            DecorationBounds(bounds.left, innerTop, bounds.right, bounds.top),
            DecorationBounds(bounds.left, bounds.bottom, bounds.right, innerBottom),
            DecorationBounds(bounds.left, bounds.bottom, innerLeft, bounds.top),
            DecorationBounds(innerRight, bounds.bottom, bounds.right, bounds.top)
        )
    }
}
