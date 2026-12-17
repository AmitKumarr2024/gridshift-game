package com.traffic.escape.compat.ui

import com.traffic.escape.compat.model.LevelDefinition
import java.util.Random
import kotlin.math.floor
import kotlin.math.min

object ForestDecorationLayout {
    fun groundBounds(layout: GameLayout): DecorationBounds =
        DecorationBounds(0f, 0f, layout.screenWidth, layout.screenHeight)

    fun create(
        level: LevelDefinition,
        layout: GameLayout,
        projection: WorldProjection?,
        protectedDecorations: List<CityDecorationPlacement> = emptyList()
    ): List<CityDecorationPlacement> {
        val placementLimit = MAX_PLACEMENTS
        val projectionScale = projection?.fitScale ?: 1f
        val board = DecorationBounds(
            layout.boardLeft,
            layout.boardBottom,
            layout.boardRight,
            layout.boardTop
        )
        val blockedScreenBounds = buildList {
            add(projection?.project(board) ?: board)
            addAll(RoadEnvironmentLayout.perimeterRoadSurfaceBounds(layout).map {
                projection?.project(it) ?: it
            })
            addAll(RoadDepartureLayout.roadSurfaceBounds(level, layout).map {
                projection?.project(it) ?: it
            })
            addAll(RoadDepartureLayout.roadSurfaceBounds(level, layout, projection))
            addAll(RoadEnvironmentLayout.sidewalkSegments(layout).map {
                projection?.project(it) ?: it
            })
            addAll(
                HeavenRiverLayout.create(layout, projection).map {
                    it.bounds.expanded(layout.cellSize * projectionScale * RIVER_BANK_CLEARANCE_RATIO)
                }
            )
        }
        val random = Random(
            level.id.hashCode().toLong() xor
                (layout.screenWidth.toBits().toLong() shl 32) xor
                layout.screenHeight.toBits().toLong()
        )
        val placements = mutableListOf<CityDecorationPlacement>()
        val cell = layout.cellSize * projectionScale
        val blockedBounds = BoundsIndex(blockedScreenBounds, cell * 4f)
        val rowStep = cell * GRID_ROW_STEP_CELL_RATIO
        val columnStep = cell * GRID_COLUMN_STEP_CELL_RATIO
        val rows = floor(layout.screenHeight / rowStep).toInt()

        for (row in 0..rows) {
            val y = (row + 0.5f) * rowStep + random.nextFloat() * rowStep * GRID_JITTER_RATIO
            var x = random.nextFloat() * columnStep
            while (x <= layout.screenWidth && placements.size < placementLimit) {
                val screenX = x + random.nextFloat() * columnStep * GRID_JITTER_RATIO
                val screenY = y + random.nextFloat() * rowStep * GRID_JITTER_RATIO
                val candidate = createPlacement(screenX, screenY, cell, random)
                val bounds = candidate.bounds
                val clear = bounds.left >= 0f && bounds.bottom >= 0f &&
                    bounds.right <= layout.screenWidth && bounds.top <= layout.screenHeight &&
                    !blockedBounds.intersectsAny(bounds)
                if (
                    clear &&
                    !overlapsBuilding(candidate, placements) &&
                    !overlapsBuilding(candidate, protectedDecorations)
                ) {
                    placements += candidate
                }
                x += columnStep * (GRID_STEP_VARIATION_MIN + random.nextFloat() * GRID_STEP_VARIATION_RANGE)
            }
        }
        return placements
    }

    private class BoundsIndex(
        private val bounds: List<DecorationBounds>,
        cellSize: Float
    ) {
        private val gridSize = cellSize.coerceAtLeast(1f)
        private val buckets = mutableMapOf<Long, MutableList<Int>>()
        private val visited = IntArray(bounds.size)
        private var queryToken = 0

        init {
            bounds.forEachIndexed { index, rectangle ->
                val minX = cellCoordinate(rectangle.left)
                val maxX = cellCoordinate(rectangle.right)
                val minY = cellCoordinate(rectangle.bottom)
                val maxY = cellCoordinate(rectangle.top)
                var y = minY
                while (y <= maxY) {
                    var x = minX
                    while (x <= maxX) {
                        buckets.getOrPut(cellKey(x, y), ::mutableListOf).add(index)
                        x++
                    }
                    y++
                }
            }
        }

        fun intersectsAny(candidate: DecorationBounds): Boolean {
            if (queryToken == Int.MAX_VALUE) {
                visited.fill(0)
                queryToken = 1
            } else {
                queryToken++
            }
            val minX = cellCoordinate(candidate.left)
            val maxX = cellCoordinate(candidate.right)
            val minY = cellCoordinate(candidate.bottom)
            val maxY = cellCoordinate(candidate.top)
            var y = minY
            while (y <= maxY) {
                var x = minX
                while (x <= maxX) {
                    val indices = buckets[cellKey(x, y)]
                    if (indices != null) {
                        for (index in indices) {
                            if (visited[index] != queryToken) {
                                visited[index] = queryToken
                                if (candidate.intersects(bounds[index])) return true
                            }
                        }
                    }
                    x++
                }
                y++
            }
            return false
        }

        private fun cellCoordinate(value: Float): Int = floor(value / gridSize).toInt()

        private fun cellKey(x: Int, y: Int): Long =
            (x.toLong() shl 32) xor (y.toLong() and 0xffffffffL)
    }

    private fun createPlacement(
        centerX: Float,
        centerY: Float,
        cell: Float,
        random: Random
    ): CityDecorationPlacement {
        val category = random.nextInt(CATEGORY_COUNT)
        val path: String
        val heightRatio: Float
        val maxWidthRatio: Float
        when {
            category < TREE_CATEGORY_LIMIT -> {
                path = forestTreePaths[random.nextInt(forestTreePaths.size)]
                heightRatio = 1.08f + random.nextFloat() * 0.36f
                maxWidthRatio = 1.25f
            }
            category < BUSH_CATEGORY_LIMIT -> {
                path = forestBushPaths[random.nextInt(forestBushPaths.size)]
                heightRatio = 0.78f + random.nextFloat() * 0.24f
                maxWidthRatio = 1.35f
            }
            category < GRASS_CATEGORY_LIMIT -> {
                path = EnvironmentSpriteCatalog.grassPaths[random.nextInt(EnvironmentSpriteCatalog.grassPaths.size)]
                heightRatio = 0.62f + random.nextFloat() * 0.18f
                maxWidthRatio = 1.65f
            }
            category < FLOWER_CATEGORY_LIMIT -> {
                path = EnvironmentSpriteCatalog.flowerbedPaths[random.nextInt(EnvironmentSpriteCatalog.flowerbedPaths.size)]
                heightRatio = 0.68f
                maxWidthRatio = 1.35f
            }
            else -> {
                path = PLANT_PATH
                heightRatio = 0.86f
                maxWidthRatio = 1.05f
            }
        }
        val sprite = EnvironmentSpriteCatalog.sprite(path)
        val height = cell * heightRatio
        val width = min(
            sprite.width * height / sprite.height,
            cell * maxWidthRatio
        )
        val scale = width / sprite.width
        val actualHeight = sprite.height * scale
        return CityDecorationPlacement(
            path = sprite.path,
            anchorX = centerX + width * (sprite.anchorX - 0.5f),
            anchorY = centerY + actualHeight * (sprite.anchorY - 0.5f),
            width = width,
            height = actualHeight,
            anchorRatioX = sprite.anchorX,
            anchorRatioY = sprite.anchorY,
            isBackground = true
        )
    }

    private fun overlapsBuilding(
        candidate: CityDecorationPlacement,
        existing: List<CityDecorationPlacement>
    ): Boolean {
        val candidateIsBuilding = candidate.path.startsWith("city/buildings/")
        return existing.any { placement ->
            (candidateIsBuilding || placement.path.startsWith("city/buildings/")) &&
                candidate.bounds.intersects(placement.bounds)
        }
    }

    private const val PLANT_PATH = "nature/decorative-plants/plant-broad-leaf-green.png"
    private val forestTreePaths = listOf(
        "nature/trees/tree-green-leafy.png",
        "nature/trees/tree-dark-green.png",
        "nature/trees/tree-light-green.png",
        "nature/trees/tree-fruit-bearing.png",
        "nature/trees/tree-palm.png"
    )
    private val forestBushPaths = listOf(
        "nature/bushes/bush-green-small.png",
        "nature/bushes/bush-dense-green.png",
        "nature/bushes/bush-yellow-green.png",
        "nature/bushes/bush-yellow-green-ornamental.png"
    )

    private const val GRID_ROW_STEP_CELL_RATIO = 0.58f
    private const val GRID_COLUMN_STEP_CELL_RATIO = 0.64f
    private const val GRID_JITTER_RATIO = 0.55f
    private const val GRID_STEP_VARIATION_MIN = 0.78f
    private const val GRID_STEP_VARIATION_RANGE = 0.45f
    private const val RIVER_BANK_CLEARANCE_RATIO = 0.35f
    private const val MAX_PLACEMENTS = 360
    private const val CATEGORY_COUNT = 100
    private const val TREE_CATEGORY_LIMIT = 29
    private const val BUSH_CATEGORY_LIMIT = 53
    private const val GRASS_CATEGORY_LIMIT = 83
    private const val FLOWER_CATEGORY_LIMIT = 94
}
