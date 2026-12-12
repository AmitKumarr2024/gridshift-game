package com.traffic.escape.compat.ui

import com.badlogic.gdx.math.Matrix4
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class WorldPoint(val x: Float, val y: Float)

class WorldProjection private constructor(
    private val rotationCosine: Float,
    private val rotationSine: Float,
    private val offsetX: Float,
    private val offsetY: Float,
    val fitScale: Float
) {
    fun project(worldX: Float, worldY: Float): WorldPoint = WorldPoint(
        x = offsetX + fitScale * (rotationCosine * worldX - rotationSine * worldY),
        y = offsetY + fitScale * (rotationSine * worldX + rotationCosine * worldY)
    )

    fun projectDirection(worldX: Float, worldY: Float): WorldPoint = WorldPoint(
        x = fitScale * (rotationCosine * worldX - rotationSine * worldY),
        y = fitScale * (rotationSine * worldX + rotationCosine * worldY)
    )

    fun projectedBoundsRadius(halfWidth: Float, halfHeight: Float): WorldPoint =
        WorldPoint(
            x = fitScale * (abs(rotationCosine) * halfWidth + abs(rotationSine) * halfHeight),
            y = fitScale * (abs(rotationSine) * halfWidth + abs(rotationCosine) * halfHeight)
        )

    fun unproject(screenX: Float, screenY: Float): WorldPoint {
        val projectedX = (screenX - offsetX) / fitScale
        val projectedY = (screenY - offsetY) / fitScale
        return WorldPoint(
            x = rotationCosine * projectedX + rotationSine * projectedY,
            y = -rotationSine * projectedX + rotationCosine * projectedY
        )
    }

    fun matrix(): Matrix4 {
        val values = FloatArray(16)
        values[0] = fitScale * rotationCosine
        values[1] = fitScale * rotationSine
        values[4] = -fitScale * rotationSine
        values[5] = fitScale * rotationCosine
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
        private const val ROTATION_DEGREES = -8f

        fun fit(scene: DecorationBounds, viewport: DecorationBounds): WorldProjection {
            require(scene.width > 0f && scene.height > 0f) {
                "The world scene bounds must have positive dimensions."
            }
            require(viewport.width > 0f && viewport.height > 0f) {
                "The isometric viewport bounds must have positive dimensions."
            }
            val angle = ROTATION_DEGREES * (Math.PI.toFloat() / 180f)
            val rotationCosine = cos(angle)
            val rotationSine = sin(angle)
            val projectedCorners = listOf(
                scene.left to scene.bottom,
                scene.left to scene.top,
                scene.right to scene.bottom,
                scene.right to scene.top
            ).map { (x, y) ->
                rotationCosine * x - rotationSine * y to
                    rotationSine * x + rotationCosine * y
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
                rotationCosine = rotationCosine,
                rotationSine = rotationSine,
                offsetX = offsetX,
                offsetY = offsetY,
                fitScale = fitScale
            )
        }

        fun safeViewport(width: Float, height: Float): DecorationBounds {
            require(width > 0f && height > 0f)
            val landscape = width > height
            return DecorationBounds(
                left = width * SAFE_LEFT_RATIO,
                bottom = height * if (landscape) LANDSCAPE_SAFE_BOTTOM_RATIO else SAFE_BOTTOM_RATIO,
                right = width * SAFE_RIGHT_RATIO,
                top = height * if (landscape) LANDSCAPE_SAFE_TOP_RATIO else SAFE_TOP_RATIO
            )
        }

        fun depthKey(point: WorldPoint): Float = point.y

        fun backToFront(points: List<WorldPoint>): List<Int> =
            points.indices.sortedWith(
                compareByDescending<Int> { depthKey(points[it]) }
                    .thenBy { points[it].x }
            )

        fun sceneBounds(layout: GameLayout): DecorationBounds {
            val board = DecorationBounds(
                layout.boardLeft,
                layout.boardBottom,
                layout.boardRight,
                layout.boardTop
            )
            val bounds = listOf(
                RoadEnvironmentLayout.cityBounds(layout).sidewalk,
                board.expanded(layout.cellSize * BOARD_SHADOW_RATIO)
            )
            val union = DecorationBounds(
                left = bounds.minOf { it.left },
                bottom = bounds.minOf { it.bottom },
                right = bounds.maxOf { it.right },
                top = bounds.maxOf { it.top }
            )
            val margin = max(1f, layout.cellSize * SCENE_MARGIN_RATIO)
            return union.expanded(margin)
        }

        private const val SAFE_LEFT_RATIO = 0.02f
        private const val SAFE_RIGHT_RATIO = 0.98f
        private const val SAFE_BOTTOM_RATIO = 0.04f
        private const val SAFE_TOP_RATIO = 0.96f
        private const val LANDSCAPE_SAFE_BOTTOM_RATIO = 0.12f
        private const val LANDSCAPE_SAFE_TOP_RATIO = 0.81f
        private const val BOARD_SHADOW_RATIO = 0.08f
        private const val SCENE_MARGIN_RATIO = 0.08f
    }
}
