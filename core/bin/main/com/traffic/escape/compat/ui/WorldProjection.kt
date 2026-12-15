package com.traffic.escape.compat.ui

import com.badlogic.gdx.math.Matrix4
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class WorldPoint(val x: Float, val y: Float)

class WorldProjection private constructor(
    private val xAxisX: Float,
    private val xAxisY: Float,
    private val yAxisX: Float,
    private val yAxisY: Float,
    private val offsetX: Float,
    private val offsetY: Float,
    val fitScale: Float
) {
    fun project(worldX: Float, worldY: Float): WorldPoint = WorldPoint(
        x = offsetX + fitScale * (xAxisX * worldX + yAxisX * worldY),
        y = offsetY + fitScale * (xAxisY * worldX + yAxisY * worldY)
    )

    fun projectDirection(worldX: Float, worldY: Float): WorldPoint = WorldPoint(
        x = fitScale * (xAxisX * worldX + yAxisX * worldY),
        y = fitScale * (xAxisY * worldX + yAxisY * worldY)
    )

    fun projectedBoundsRadius(halfWidth: Float, halfHeight: Float): WorldPoint =
        WorldPoint(
            x = fitScale * (abs(xAxisX) * halfWidth + abs(yAxisX) * halfHeight),
            y = fitScale * (abs(xAxisY) * halfWidth + abs(yAxisY) * halfHeight)
        )

    fun unproject(screenX: Float, screenY: Float): WorldPoint {
        val projectedX = (screenX - offsetX) / fitScale
        val projectedY = (screenY - offsetY) / fitScale
        val determinant = xAxisX * yAxisY - yAxisX * xAxisY
        return WorldPoint(
            x = (yAxisY * projectedX - yAxisX * projectedY) / determinant,
            y = (xAxisX * projectedY - xAxisY * projectedX) / determinant
        )
    }

    fun matrix(): Matrix4 {
        val values = FloatArray(16)
        values[0] = fitScale * xAxisX
        values[1] = fitScale * xAxisY
        values[4] = fitScale * yAxisX
        values[5] = fitScale * yAxisY
        values[10] = 1f
        values[12] = offsetX
        values[13] = offsetY
        values[15] = 1f
        return Matrix4(values)
    }

    fun project(bounds: DecorationBounds): DecorationBounds {
        val corners = listOf(
            project(bounds.left, bounds.bottom),
            project(bounds.left, bounds.top),
            project(bounds.right, bounds.bottom),
            project(bounds.right, bounds.top)
        )
        return DecorationBounds(
            left = corners.minOf { it.x },
            bottom = corners.minOf { it.y },
            right = corners.maxOf { it.x },
            top = corners.maxOf { it.y }
        )
    }

    companion object {
        private const val X_AXIS_ANGLE_DEGREES = -2f
        private const val Y_AXIS_ANGLE_DEGREES = 85f
        private const val LANDSCAPE_X_AXIS_ANGLE_DEGREES = -85f
        private const val LANDSCAPE_Y_AXIS_ANGLE_DEGREES = 2f
        private const val Y_AXIS_DEPTH_SCALE = 0.96f

        fun fit(scene: DecorationBounds, viewport: DecorationBounds): WorldProjection {
            require(scene.width > 0f && scene.height > 0f) {
                "The world scene bounds must have positive dimensions."
            }
            require(viewport.width > 0f && viewport.height > 0f) {
                "The projection viewport bounds must have positive dimensions."
            }
            val degreesToRadians = Math.PI.toFloat() / 180f
            val landscape = viewport.width > viewport.height
            val xAxisAngle = (
                if (landscape) LANDSCAPE_X_AXIS_ANGLE_DEGREES else X_AXIS_ANGLE_DEGREES
                ) * degreesToRadians
            val yAxisAngle = (
                if (landscape) LANDSCAPE_Y_AXIS_ANGLE_DEGREES else Y_AXIS_ANGLE_DEGREES
                ) * degreesToRadians
            val xAxisX = cos(xAxisAngle)
            val xAxisY = sin(xAxisAngle)
            val yAxisX = cos(yAxisAngle) * Y_AXIS_DEPTH_SCALE
            val yAxisY = sin(yAxisAngle) * Y_AXIS_DEPTH_SCALE
            val projectedCorners = listOf(
                scene.left to scene.bottom,
                scene.left to scene.top,
                scene.right to scene.bottom,
                scene.right to scene.top
            ).map { (x, y) ->
                xAxisX * x + yAxisX * y to
                    xAxisY * x + yAxisY * y
            }
            val projectedLeft = projectedCorners.minOf { it.first }
            val projectedRight = projectedCorners.maxOf { it.first }
            val projectedBottom = projectedCorners.minOf { it.second }
            val projectedTop = projectedCorners.maxOf { it.second }
            val projectedWidth = projectedRight - projectedLeft
            val projectedHeight = projectedTop - projectedBottom
            val fitScale = min(
                viewport.width / projectedWidth,
                viewport.height / projectedHeight
            )
            val offsetX = viewport.left + viewport.width / 2f -
                (projectedLeft + projectedRight) * fitScale / 2f
            val offsetY = viewport.bottom + viewport.height / 2f -
                (projectedBottom + projectedTop) * fitScale / 2f
            return WorldProjection(
                xAxisX = xAxisX,
                xAxisY = xAxisY,
                yAxisX = yAxisX,
                yAxisY = yAxisY,
                offsetX = offsetX,
                offsetY = offsetY,
                fitScale = fitScale
            )
        }

        fun safeViewport(layout: GameLayout): DecorationBounds = layout.gameplayBounds

        fun safeViewport(width: Float, height: Float): DecorationBounds =
            safeViewport(GameLayout.create(width, height))

        fun depthKey(point: WorldPoint): Float = point.y

        fun backToFront(points: List<WorldPoint>): List<Int> =
            points.indices.sortedWith(
                compareByDescending<Int> { depthKey(points[it]) }
                    .thenBy { points[it].x }
            )

        fun sceneBounds(layout: GameLayout): DecorationBounds {
            val margin = max(1f, layout.cellSize * SCENE_MARGIN_RATIO)
            if (layout.screenWidth > layout.screenHeight) {
                return RoadEnvironmentLayout.cityBounds(layout).sidewalk.expanded(margin)
            }
            val board = DecorationBounds(
                layout.boardLeft,
                layout.boardBottom,
                layout.boardRight,
                layout.boardTop
            )
            val metrics = RoadEnvironmentLayout.roadMetrics(layout)
            val roadEnvelope = RoadEnvironmentLayout.roadCenterlineOffset(layout) +
                metrics.roadWidth / 2f + metrics.curbWidth + metrics.sidewalkWidth / 2f
            return board.expanded(roadEnvelope + margin)
        }

        private const val SCENE_MARGIN_RATIO = 0.08f
    }
}
