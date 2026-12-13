package com.traffic.escape.compat.ui

import com.traffic.escape.compat.model.LevelDefinition
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

data class DecorationBounds(
    val left: Float,
    val bottom: Float,
    val right: Float,
    val top: Float
) {
    val width: Float
        get() = right - left

    val height: Float
        get() = top - bottom

    fun intersects(other: DecorationBounds): Boolean =
        left < other.right && right > other.left && bottom < other.top && top > other.bottom

    fun expanded(amount: Float) = DecorationBounds(
        left - amount,
        bottom - amount,
        right + amount,
        top + amount
    )
}

data class CityDecorationPlacement(
    val path: String,
    val anchorX: Float,
    val anchorY: Float,
    val width: Float,
    val height: Float,
    val anchorRatioX: Float,
    val anchorRatioY: Float,
    val entrancePaths: List<DecorationBounds> = emptyList()
) {
    val bounds: DecorationBounds
        get() = DecorationBounds(
            left = anchorX - width * anchorRatioX,
            bottom = anchorY - height * anchorRatioY,
            right = anchorX + width * (1f - anchorRatioX),
            top = anchorY + height * (1f - anchorRatioY)
        )
}

object CityDecorationLayout {
    private val buildingPaths = listOf(
        "city/buildings/apartment/apartment-building.png",
        "city/buildings/convenience-store/convenience-store.png",
        "city/buildings/cafe/cafe-building.png",
        "city/buildings/office/office-building.png"
    )
    private val roadsideTreePaths = listOf(
        "nature/trees/tree-green-leafy.png",
        "nature/trees/tree-green-leafy.png"
    )

    fun create(
        level: LevelDefinition,
        layout: GameLayout,
        projection: WorldProjection? = null
    ): List<CityDecorationPlacement> {
        if (level.exits.isEmpty()) return emptyList()

        val sidewalkBounds = RoadEnvironmentLayout.cityBounds(layout).sidewalk
        val roadBounds = RoadDepartureLayout.roadSurfaceBounds(level, layout)
        val controls = GameControlsLayout.create(layout.screenWidth, layout.screenHeight)
        val hudBounds = GameHudLayout.create(layout, controls).reservedBounds.map {
            DecorationBounds(it.left, it.bottom, it.right, it.top)
        }
        val cell = layout.cellSize
        val protectedBounds = buildList {
            add(DecorationBounds(
                left = layout.boardLeft,
                bottom = layout.boardBottom,
                right = layout.boardRight,
                top = layout.boardTop
            ))
            addAll(roadBounds)
        }
        val screenProtectedBounds = hudBounds + DecorationBounds(
            layout.restartLeft,
            layout.restartBottom,
            layout.restartLeft + layout.restartWidth,
            layout.restartBottom + layout.restartHeight
        )

        val placements = mutableListOf<CityDecorationPlacement>()
        addNearRoadBuildings(
            layout,
            sidewalkBounds,
            protectedBounds,
            screenProtectedBounds,
            projection,
            placements
        )
        addRoadsideTrees(
            level,
            layout,
            sidewalkBounds,
            screenProtectedBounds,
            projection,
            placements
        )
        return connectBuildings(
            placements,
            sidewalkBounds,
            protectedBounds,
            screenProtectedBounds,
            projection,
            layout
        )
    }

    private fun addRoadsideTrees(
        level: LevelDefinition,
        layout: GameLayout,
        sidewalk: DecorationBounds,
        screenProtectedBounds: List<DecorationBounds>,
        projection: WorldProjection?,
        placements: MutableList<CityDecorationPlacement>
    ) {
        val cell = layout.cellSize
        val board = DecorationBounds(
            layout.boardLeft,
            layout.boardBottom,
            layout.boardRight,
            layout.boardTop
        )
        val roadBounds = RoadDepartureLayout.roadSurfaceBounds(level, layout, projection)
        val vehicleClearanceBounds = RoadDepartureLayout.clearanceBounds(level, layout, projection)
        val pedestrianClearance = RoadEnvironmentLayout.cityBounds(layout)
            .pedestrianPath
            .expanded(cell * TREE_PEDESTRIAN_CLEARANCE_CELL_RATIO)
        val treeSizes = listOf(0.78f, 0.84f)
        val treeClearance = cell * TREE_CLEARANCE_CELL_RATIO
        val cornerInset = cell * TREE_CORNER_INSET_CELL_RATIO

        Edge.entries.forEach { edge ->
            val horizontal = edge == Edge.TOP || edge == Edge.BOTTOM
            val edgeLength = if (horizontal) sidewalk.width else sidewalk.height
            val availableLength = (edgeLength - cornerInset * 2f).coerceAtLeast(0f)
            val intervals = floor(
                availableLength / (cell * TREE_SPACING_CELL_RATIO)
            ).toInt().coerceAtLeast(1)
            val slotCount = intervals + 1
            val spacing = if (slotCount == 1) 0f else availableLength / intervals

            repeat(slotCount) { index ->
                val along = (if (horizontal) sidewalk.left else sidewalk.bottom) +
                    cornerInset + index * spacing
                val sprite = EnvironmentSpriteCatalog.sprite(
                    roadsideTreePaths[(edge.ordinal + index) % roadsideTreePaths.size]
                )
                val sizeRatio = treeSizes[(edge.ordinal + index) % treeSizes.size] *
                    when (edge) {
                        Edge.TOP -> 1f
                        Edge.BOTTOM -> 0.75f
                        Edge.LEFT, Edge.RIGHT -> 0.55f
                    }
                val treeHeight = cell * sizeRatio
                val scale = treeHeight / sprite.height
                val width = sprite.width * scale
                val height = sprite.height * scale
                val centerX: Float
                val centerY: Float
                when (edge) {
                    Edge.TOP -> {
                        centerX = along
                        centerY = sidewalk.top + treeClearance + height / 2f
                    }
                    Edge.BOTTOM -> {
                        centerX = along
                        centerY = sidewalk.bottom - treeClearance - height / 2f
                    }
                    Edge.LEFT -> {
                        centerX = sidewalk.left - treeClearance - width / 2f
                        centerY = along
                    }
                    Edge.RIGHT -> {
                        centerX = sidewalk.right + treeClearance + width / 2f
                        centerY = along
                    }
                }
                val candidate = CityDecorationPlacement(
                    path = sprite.path,
                    anchorX = centerX - width * (0.5f - sprite.anchorX),
                    anchorY = centerY - height * (0.5f - sprite.anchorY),
                    width = width,
                    height = height,
                    anchorRatioX = sprite.anchorX,
                    anchorRatioY = sprite.anchorY
                )
                val bounds = candidate.bounds
                val overlapsExisting = placements.any { existing ->
                    overlaps(bounds, existing.bounds, projection) ||
                        existing.entrancePaths.any { overlaps(bounds, it, projection) }
                }
                val clear = bounds.left >= 0f && bounds.bottom >= 0f &&
                    bounds.right <= layout.screenWidth && bounds.top <= layout.screenHeight &&
                    !bounds.intersects(board) &&
                    roadBounds.none(bounds::intersects) &&
                    vehicleClearanceBounds.none(bounds::intersects) &&
                    !bounds.intersects(pedestrianClearance) &&
                    isClearOnScreen(bounds, layout, screenProtectedBounds, projection) &&
                    !overlapsExisting
                if (clear) placements += candidate
            }
        }
    }

    private fun connectBuildings(
        placements: List<CityDecorationPlacement>,
        sidewalk: DecorationBounds,
        protectedBounds: List<DecorationBounds>,
        screenProtectedBounds: List<DecorationBounds>,
        projection: WorldProjection?,
        layout: GameLayout
    ): List<CityDecorationPlacement> {
        val entranceWidth = max(8f, layout.cellSize * 0.32f)
        val sidewalkOverlap = layout.cellSize * 0.03f
        return placements.mapNotNull { placement ->
            if (!placement.path.startsWith("city/buildings/")) return@mapNotNull placement
            val bounds = placement.bounds
            val entrance = when {
                bounds.bottom >= sidewalk.top -> DecorationBounds(
                    placement.anchorX - entranceWidth / 2f,
                    sidewalk.top - sidewalkOverlap,
                    placement.anchorX + entranceWidth / 2f,
                    bounds.bottom
                )
                bounds.top <= sidewalk.bottom -> DecorationBounds(
                    placement.anchorX - entranceWidth / 2f,
                    bounds.top,
                    placement.anchorX + entranceWidth / 2f,
                    sidewalk.bottom + sidewalkOverlap
                )
                bounds.right <= sidewalk.left -> DecorationBounds(
                    bounds.right,
                    placement.anchorY - entranceWidth / 2f,
                    sidewalk.left + sidewalkOverlap,
                    placement.anchorY + entranceWidth / 2f
                )
                bounds.left >= sidewalk.right -> DecorationBounds(
                    sidewalk.right - sidewalkOverlap,
                    placement.anchorY - entranceWidth / 2f,
                    bounds.left,
                    placement.anchorY + entranceWidth / 2f
                )
                else -> return@mapNotNull null
            }
            val clear = entrance.left >= 0f && entrance.bottom >= 0f &&
                entrance.right <= layout.screenWidth && entrance.top <= layout.screenHeight &&
                protectedBounds.none(entrance::intersects) &&
                isClearOnScreen(entrance, layout, screenProtectedBounds, projection) &&
                placements.none { other -> other !== placement && entrance.intersects(other.bounds) }
            if (clear) placement.copy(entrancePaths = listOf(entrance)) else null
        }
    }

    private fun addNearRoadBuildings(
        layout: GameLayout,
        sidewalk: DecorationBounds,
        protectedBounds: List<DecorationBounds>,
        screenProtectedBounds: List<DecorationBounds>,
        projection: WorldProjection?,
        placements: MutableList<CityDecorationPlacement>
    ) {
        val metrics = RoadEnvironmentLayout.roadMetrics(layout)
        val roadSetback = (
            metrics.roadWidth / 2f + metrics.curbWidth - metrics.sidewalkWidth / 2f
            ).coerceAtLeast(0f)
        val setback = max(
            layout.cellSize * MIN_BUILDING_SETBACK_CELL_RATIO,
            roadSetback + layout.cellSize * BUILDING_ROAD_GAP_CELL_RATIO
        )
        val buildingGap = layout.cellSize * BUILDING_BLOCK_GAP_CELL_RATIO
        val edges = listOf(Edge.TOP, Edge.BOTTOM, Edge.LEFT, Edge.RIGHT)
        var buildingIndex = 0

        edges.forEach { edge ->
            val horizontal = edge == Edge.TOP || edge == Edge.BOTTOM
            val sideLength = if (horizontal) sidewalk.width else sidewalk.height
            val spriteAlongRatio = if (horizontal) {
                buildingPaths.maxOf { path ->
                    val sprite = EnvironmentSpriteCatalog.sprite(path)
                    sprite.width * min(
                        BUILDING_SCALE_CELL_RATIO * layout.cellSize / sprite.width,
                        BUILDING_SCALE_CELL_RATIO * layout.cellSize / sprite.height
                    )
                }
            } else {
                buildingPaths.maxOf { path ->
                    val sprite = EnvironmentSpriteCatalog.sprite(path)
                    sprite.height * min(
                        BUILDING_SCALE_CELL_RATIO * layout.cellSize / sprite.width,
                        BUILDING_SCALE_CELL_RATIO * layout.cellSize / sprite.height
                    )
                }
            }
            val slotCount = ((sideLength + buildingGap) / (spriteAlongRatio + buildingGap))
                .toInt()
                .coerceAtLeast(1)
            val anchors = (0 until slotCount).map { slot ->
                val ratio = (slot + 0.5f) / slotCount
                if (horizontal) sidewalk.left + sidewalk.width * ratio
                else sidewalk.bottom + sidewalk.height * ratio
            }

            anchors.forEach anchorLoop@{ along ->
                if (buildingIndex >= MAX_CITY_BUILDINGS) return
                val path = buildingPaths[buildingIndex % buildingPaths.size]
                val sprite = EnvironmentSpriteCatalog.sprite(path)
                val scale = min(
                    BUILDING_SCALE_CELL_RATIO * layout.cellSize / sprite.width,
                    BUILDING_SCALE_CELL_RATIO * layout.cellSize / sprite.height
                )
                val width = sprite.width * scale
                val height = sprite.height * scale
                val anchorX: Float
                val anchorY: Float
                when (edge) {
                    Edge.TOP -> {
                        anchorX = along
                        anchorY = sidewalk.top + setback + height * sprite.anchorY
                    }
                    Edge.BOTTOM -> {
                        anchorX = along
                        anchorY = sidewalk.bottom - setback - height * (1f - sprite.anchorY)
                    }
                    Edge.LEFT -> {
                        anchorX = sidewalk.left - setback - width * (1f - sprite.anchorX)
                        anchorY = along
                    }
                    Edge.RIGHT -> {
                        anchorX = sidewalk.right + setback + width * sprite.anchorX
                        anchorY = along
                    }
                }
                val candidate = CityDecorationPlacement(
                    path = path,
                    anchorX = anchorX,
                    anchorY = anchorY,
                    width = width,
                    height = height,
                    anchorRatioX = sprite.anchorX,
                    anchorRatioY = sprite.anchorY
                )
                val bounds = candidate.bounds
                val clear = bounds.left >= 0f && bounds.bottom >= 0f &&
                    bounds.right <= layout.screenWidth && bounds.top <= layout.screenHeight &&
                    !bounds.intersects(sidewalk) &&
                    protectedBounds.none(bounds::intersects) &&
                    isClearOnScreen(bounds, layout, screenProtectedBounds, projection) &&
                    placements.none { other -> overlaps(bounds, other.bounds, projection) }
                if (!clear) return@anchorLoop

                val connected = connectBuildings(
                    placements + candidate,
                    sidewalk,
                    protectedBounds,
                    screenProtectedBounds,
                    projection,
                    layout
                )
                if (connected.size != placements.size + 1) return@anchorLoop
                val connectedCandidate = connected.firstOrNull {
                    it.path == candidate.path &&
                        it.anchorX == candidate.anchorX &&
                        it.anchorY == candidate.anchorY
                } ?: return@anchorLoop
                placements += connectedCandidate
                buildingIndex++
            }
        }
    }

    private fun overlaps(
        first: DecorationBounds,
        second: DecorationBounds,
        projection: WorldProjection?
    ): Boolean =
        first.intersects(second) ||
            (projection != null && projection.project(first).intersects(projection.project(second)))

    private fun isClearOnScreen(
        bounds: DecorationBounds,
        layout: GameLayout,
        protectedBounds: List<DecorationBounds>,
        projection: WorldProjection?
    ): Boolean {
        val screenBounds = projection?.project(bounds) ?: bounds
        return screenBounds.left >= 0f && screenBounds.bottom >= 0f &&
            screenBounds.right <= layout.screenWidth && screenBounds.top <= layout.screenHeight &&
            protectedBounds.none(screenBounds::intersects)
    }

    private enum class Edge {
        TOP,
        BOTTOM,
        LEFT,
        RIGHT
    }

    private const val MIN_BUILDING_SETBACK_CELL_RATIO = 0.08f
    private const val BUILDING_ROAD_GAP_CELL_RATIO = 0.02f
    private const val BUILDING_BLOCK_GAP_CELL_RATIO = 0.22f
    private const val BUILDING_SCALE_CELL_RATIO = 2.8f
    private const val MAX_CITY_BUILDINGS = 8
    private const val TREE_CLEARANCE_CELL_RATIO = 0.02f
    private const val TREE_PEDESTRIAN_CLEARANCE_CELL_RATIO = 0.06f
    private const val TREE_CORNER_INSET_CELL_RATIO = 0.65f
    private const val TREE_SPACING_CELL_RATIO = 2.8f
}
