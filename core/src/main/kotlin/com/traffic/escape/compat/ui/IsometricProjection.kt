package com.traffic.escape.compat.ui

import com.badlogic.gdx.math.Matrix4
import kotlin.math.max
import kotlin.math.min

data class IsometricPoint(val x: Float, val y: Float)

class IsometricProjection private constructor(
    private val horizontalScale: Float,
    private val verticalScale: Float,
    private val offsetX: Float,
    private val offsetY: Float,
    val fitScale: Float
) {
    fun project(worldX: Float, worldY: Float): IsometricPoint = IsometricPoint(
        x = offsetX + fitScale * horizontalScale * (worldX - worldY),
        y = offsetY + fitScale * verticalScale * (worldX + worldY)
    )

    fun projectDirection(worldX: Float, worldY: Float): IsometricPoint = IsometricPoint(
        x = fitScale * horizontalScale * (worldX - worldY),
        y = fitScale * verticalScale * (worldX + worldY)
    )

    fun projectedBoundsRadius(halfWidth: Float, halfHeight: Float): IsometricPoint {
        val extent = halfWidth + halfHeight
        return IsometricPoint(
            x = fitScale * horizontalScale * extent,
            y = fitScale * verticalScale * extent
        )
    }

    fun unproject(screenX: Float, screenY: Float): IsometricPoint {
        val projectedX = (screenX - offsetX) / (fitScale * horizontalScale)
        val projectedY = (screenY - offsetY) / (fitScale * verticalScale)
        return IsometricPoint(
            x = (projectedX + projectedY) / 2f,
            y = (projectedY - projectedX) / 2f
        )
    }

    fun matrix(): Matrix4 {
        val xScale = fitScale * horizontalScale
        val yScale = fitScale * verticalScale
        val values = FloatArray(16)
        values[0] = xScale
        values[1] = yScale
        values[4] = -xScale
        values[5] = yScale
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
        private const val HORIZONTAL_BASIS = 0.8660254f
        private const val VERTICAL_BASIS = 0.75f

        fun fit(scene: DecorationBounds, viewport: DecorationBounds): IsometricProjection {
            require(scene.width > 0f && scene.height > 0f) {
                "The isometric scene bounds must have positive dimensions."
            }
            require(viewport.width > 0f && viewport.height > 0f) {
                "The isometric viewport bounds must have positive dimensions."
            }
            val projectedLeft = HORIZONTAL_BASIS * (scene.left - scene.top)
            val projectedRight = HORIZONTAL_BASIS * (scene.right - scene.bottom)
            val projectedBottom = VERTICAL_BASIS * (scene.left + scene.bottom)
            val projectedTop = VERTICAL_BASIS * (scene.right + scene.top)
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
            return IsometricProjection(
                horizontalScale = HORIZONTAL_BASIS,
                verticalScale = VERTICAL_BASIS,
                offsetX = offsetX,
                offsetY = offsetY,
                fitScale = fitScale
            )
        }

        fun safeViewport(width: Float, height: Float): DecorationBounds {
            require(width > 0f && height > 0f)
            return DecorationBounds(
                left = width * SAFE_LEFT_RATIO,
                bottom = height * SAFE_BOTTOM_RATIO,
                right = width * SAFE_RIGHT_RATIO,
                top = height * SAFE_TOP_RATIO
            )
        }

        fun depthKey(point: IsometricPoint): Float = point.x + point.y

        fun backToFront(points: List<IsometricPoint>): List<Int> =
            points.indices.sortedWith(
                compareByDescending<Int> { depthKey(points[it]) }
                    .thenBy { points[it].x }
            )

        fun sceneBounds(
            layout: GameLayout,
            decorations: List<CityDecorationPlacement>
        ): DecorationBounds {
            val board = DecorationBounds(
                layout.boardLeft,
                layout.boardBottom,
                layout.boardRight,
                layout.boardTop
            )
            val bounds = buildList {
                add(RoadEnvironmentLayout.cityBounds(layout).sidewalk)
                add(board.expanded(layout.cellSize * BOARD_SHADOW_RATIO))
                decorations.forEach { decoration ->
                    add(decoration.bounds)
                    addAll(decoration.entrancePaths)
                }
            }
            val union = DecorationBounds(
                left = bounds.minOf { it.left },
                bottom = bounds.minOf { it.bottom },
                right = bounds.maxOf { it.right },
                top = bounds.maxOf { it.top }
            )
            val margin = max(1f, layout.cellSize * SCENE_MARGIN_RATIO)
            return union.expanded(margin)
        }

        private const val SAFE_LEFT_RATIO = 0.035f
        private const val SAFE_RIGHT_RATIO = 0.965f
        private const val SAFE_BOTTOM_RATIO = 0.16f
        private const val SAFE_TOP_RATIO = 0.81f
        private const val BOARD_SHADOW_RATIO = 0.08f
        private const val SCENE_MARGIN_RATIO = 0.08f
    }
}
