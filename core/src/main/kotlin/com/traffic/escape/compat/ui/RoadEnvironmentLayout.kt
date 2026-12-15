package com.traffic.escape.compat.ui

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class RoadSurfaceMetrics(
    val roadWidth: Float,
    val curbWidth: Float,
    val sidewalkWidth: Float
)

data class CityBlockBounds(
    val sidewalk: DecorationBounds,
    val pedestrianPath: DecorationBounds
)

data class RoadsideTilePlacement(
    val path: String,
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val rotationDegrees: Float
) {
    val bounds: DecorationBounds
        get() {
            val angle = Math.toRadians(rotationDegrees.toDouble())
            val rotatedWidth = abs(cos(angle)).toFloat() * width +
                abs(sin(angle)).toFloat() * height
            val rotatedHeight = abs(sin(angle)).toFloat() * width +
                abs(cos(angle)).toFloat() * height
            return DecorationBounds(
                centerX - rotatedWidth / 2f,
                centerY - rotatedHeight / 2f,
                centerX + rotatedWidth / 2f,
                centerY + rotatedHeight / 2f
            )
        }
}

private data class SidewalkCornerSpec(
        val path: String,
        val connections: Set<RoadPort>,
        val centerX: Float,
        val centerY: Float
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

    fun sidewalkOuterCornerRadius(layout: GameLayout): Float {
        val metrics = roadMetrics(layout)
        return RoadNetworkLayout.perimeterCornerRadius(layout) +
            metrics.roadWidth / 2f +
            metrics.curbWidth +
            metrics.sidewalkWidth
    }

    fun perimeterRoadSurfaceBounds(layout: GameLayout): List<DecorationBounds> {
        val metrics = roadMetrics(layout)
        val roadRadius = metrics.roadWidth / 2f + metrics.curbWidth
        return RoadNetworkLayout.perimeterCenterline(layout).zipWithNext { start, end ->
            DecorationBounds(
                minOf(start.x, end.x) - roadRadius,
                minOf(start.y, end.y) - roadRadius,
                maxOf(start.x, end.x) + roadRadius,
                maxOf(start.y, end.y) + roadRadius
            )
        }
    }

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

    fun sidewalkDecorationTiles(
        layout: GameLayout,
        blockedBounds: List<DecorationBounds> = emptyList()
    ): List<RoadsideTilePlacement> {
        val sidewalk = cityBounds(layout).sidewalk
        val thickness = roadMetrics(layout).sidewalkWidth
        val cornerExtent = sidewalkOuterCornerRadius(layout)
        val innerLeft = sidewalk.left + cornerExtent
        val innerRight = sidewalk.right - cornerExtent
        val innerBottom = sidewalk.bottom + cornerExtent
        val innerTop = sidewalk.top - cornerExtent
        val leftCurvePath = "roads/environment/sidewalks/sidewalk-curve-left.png"
        val rightCurvePath = "roads/environment/sidewalks/sidewalk-curve-right.png"
        return buildList {
            addStraightTiles(
                this,
                "roads/environment/sidewalks/sidewalk-straight-flower.png",
                innerLeft,
                innerRight,
                sidewalk.top - thickness / 2f,
                thickness,
                0f
            )
            addStraightTiles(
                this,
                "roads/environment/sidewalks/sidewalk-straight-shrub.png",
                innerLeft,
                innerRight,
                sidewalk.bottom + thickness / 2f,
                thickness,
                180f
            )
            addStraightTiles(
                this,
                "roads/environment/sidewalks/sidewalk-straight-shrub.png",
                innerBottom,
                innerTop,
                sidewalk.left + thickness / 2f,
                thickness,
                90f
            )
            addStraightTiles(
                this,
                "roads/environment/sidewalks/sidewalk-straight-flower.png",
                innerBottom,
                innerTop,
                sidewalk.right - thickness / 2f,
                thickness,
                -90f
            )
            listOf(
                SidewalkCornerSpec(
                    leftCurvePath,
                    setOf(RoadPort.EAST, RoadPort.SOUTH),
                    sidewalk.left + cornerExtent / 2f,
                    sidewalk.top - cornerExtent / 2f
                ),
                SidewalkCornerSpec(
                    rightCurvePath,
                    setOf(RoadPort.WEST, RoadPort.SOUTH),
                    sidewalk.right - cornerExtent / 2f,
                    sidewalk.top - cornerExtent / 2f
                ),
                SidewalkCornerSpec(
                    leftCurvePath,
                    setOf(RoadPort.WEST, RoadPort.NORTH),
                    sidewalk.right - cornerExtent / 2f,
                    sidewalk.bottom + cornerExtent / 2f
                ),
                SidewalkCornerSpec(
                    rightCurvePath,
                    setOf(RoadPort.EAST, RoadPort.NORTH),
                    sidewalk.left + cornerExtent / 2f,
                    sidewalk.bottom + cornerExtent / 2f
                )
            ).forEach { corner ->
                addCornerTile(
                    this,
                    corner.path,
                    corner.centerX,
                    corner.centerY,
                    cornerExtent,
                    cornerExtent,
                    cornerRotationDegrees(corner.path, corner.connections)
                )
            }
        }.filterNot { tile -> blockedBounds.any(tile.bounds::intersects) }
    }

    private fun cornerRotationDegrees(path: String, connections: Set<RoadPort>): Float {
        val rotation = (0..3)
            .map { it * 90 }
            .firstOrNull { degrees ->
                RoadTileCatalog.rotatedConnections(path, degrees) == connections
            }
            ?: error("No rotation of '$path' connects sidewalk ports $connections.")
        return if (rotation > 180) (rotation - 360).toFloat() else rotation.toFloat()
    }

    private fun addCornerTile(
        output: MutableList<RoadsideTilePlacement>,
        path: String,
        centerX: Float,
        centerY: Float,
        width: Float,
        height: Float,
        rotationDegrees: Float
    ) {
        output += RoadsideTilePlacement(
            path,
            centerX,
            centerY,
            width,
            height,
            rotationDegrees
        )
    }

    private fun addStraightTiles(
        output: MutableList<RoadsideTilePlacement>,
        path: String,
        start: Float,
        end: Float,
        fixedCenter: Float,
        thickness: Float,
        rotationDegrees: Float
    ) {
        val sprite = EnvironmentSpriteCatalog.sprite(path)
        val scale = thickness / sprite.height
        val tileLength = sprite.width * scale
        val segmentLength = end - start
        if (segmentLength < tileLength || tileLength <= 0f) return
        val count = (segmentLength / tileLength).roundToInt().coerceAtLeast(1)
        val fittedTileLength = segmentLength / count
        repeat(count) { index ->
            val along = start + fittedTileLength * (index + 0.5f)
            val horizontal = rotationDegrees == 0f || abs(rotationDegrees) == 180f
            output += RoadsideTilePlacement(
                path = path,
                centerX = if (horizontal) along else fixedCenter,
                centerY = if (horizontal) fixedCenter else along,
                width = fittedTileLength,
                height = thickness,
                rotationDegrees = rotationDegrees
            )
        }
    }
}
