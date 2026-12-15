package com.traffic.escape.compat.ui

import com.traffic.escape.compat.model.LevelDefinition
import kotlin.math.abs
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
    val entrancePaths: List<DecorationBounds> = emptyList(),
    val isBackground: Boolean = false
) {
    val bounds: DecorationBounds
        get() = DecorationBounds(
            left = anchorX - width * anchorRatioX,
            bottom = anchorY - height * anchorRatioY,
            right = anchorX + width * (1f - anchorRatioX),
            top = anchorY + height * (1f - anchorRatioY)
        )
}

data class PreparedCityScene(
        val pixelWidth: Int,
        val pixelHeight: Int,
        val layout: GameLayout,
        val projection: WorldProjection,
        val roadBounds: List<DecorationBounds>,
        val placements: List<CityDecorationPlacement>
)

object CityDecorationLayout {
    private val buildingPaths = listOf(
        "city/buildings/cafe/cafe-building.png",
        "city/buildings/convenience-store/convenience-store.png"
    )
    private val roadsideTreePaths = listOf(
        "nature/trees/tree-green-leafy.png",
        "nature/trees/tree-dark-green.png",
        "nature/trees/tree-light-green.png",
        "nature/trees/tree-palm.png",
        "nature/trees/tree-fruit-bearing.png"
    )

    fun prepare(
        level: LevelDefinition,
        pixelWidth: Int,
        pixelHeight: Int,
        density: Float
    ): PreparedCityScene {
        require(pixelWidth > 0 && pixelHeight > 0) { "Viewport dimensions must be positive." }
        require(density > 0f && density.isFinite()) { "Viewport density must be positive and finite." }
        val layout = GameLayout.create(pixelWidth / density, pixelHeight / density, level.board)
        val projection = WorldProjection.fit(
            WorldProjection.sceneBounds(layout),
            WorldProjection.safeViewport(layout)
        )
        val roadBounds = RoadDepartureLayout.roadSurfaceBounds(level, layout, projection)
        val placements = create(level, layout, projection, roadBounds)
        return PreparedCityScene(pixelWidth, pixelHeight, layout, projection, roadBounds, placements)
    }

    fun create(
        level: LevelDefinition,
        layout: GameLayout,
        projection: WorldProjection? = null
    ): List<CityDecorationPlacement> {
        if (level.exits.isEmpty()) return emptyList()
        return create(
            level,
            layout,
            projection,
            RoadDepartureLayout.roadSurfaceBounds(level, layout, projection)
        )
    }

    internal fun create(
        level: LevelDefinition,
        layout: GameLayout,
        projection: WorldProjection?,
        roadBounds: List<DecorationBounds>
    ): List<CityDecorationPlacement> {
        val sidewalkBounds = RoadEnvironmentLayout.cityBounds(layout).sidewalk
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
        val decorationProtectedBounds = protectedBounds + roadBounds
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
            roadBounds,
            screenProtectedBounds,
            projection,
            placements
        )
        addNeighborhoodYards(
            layout,
            sidewalkBounds,
            decorationProtectedBounds,
            screenProtectedBounds,
            projection,
            placements
        )
        addStreetlights(
            layout,
            sidewalkBounds,
            decorationProtectedBounds,
            screenProtectedBounds,
            projection,
            placements
        )
        val connectedPlacements = connectBuildings(
            placements,
            sidewalkBounds,
            protectedBounds,
            screenProtectedBounds,
            projection,
            layout
        )
        return connectedPlacements + ForestDecorationLayout.create(
            level,
            layout,
            projection,
            connectedPlacements
        )
    }

    private fun addRoadsideTrees(
        level: LevelDefinition,
        layout: GameLayout,
        sidewalk: DecorationBounds,
        roadBounds: List<DecorationBounds>,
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
        val vehicleClearanceBounds = roadBounds
        val pedestrianClearance = RoadEnvironmentLayout.cityBounds(layout)
            .pedestrianPath
            .expanded(cell * TREE_PEDESTRIAN_CLEARANCE_CELL_RATIO)
        val treeSizes = listOf(0.78f, 0.84f, 0.9f)
        val landscape = layout.screenWidth > layout.screenHeight
        val decorationScale = landscapeDecorationScale(layout)
        val countScale = if (landscape) LANDSCAPE_SCENERY_SCALE else 1f
        val treeClearance = cell * TREE_CLEARANCE_CELL_RATIO
        val cornerInset = cell * TREE_CORNER_INSET_CELL_RATIO

        Edge.entries.forEach { edge ->
            val horizontal = edge == Edge.TOP || edge == Edge.BOTTOM
            val edgeLength = if (horizontal) sidewalk.width else sidewalk.height
            val availableLength = (edgeLength - cornerInset * 2f).coerceAtLeast(0f)
            val intervals = floor(
                availableLength / (cell * TREE_SPACING_CELL_RATIO / countScale)
            ).toInt().coerceAtLeast(1)
            val slotCount = intervals + 1
            val spacing = if (slotCount == 1) 0f else availableLength / intervals

            repeat(slotCount) { index ->
                val along = (if (horizontal) sidewalk.left else sidewalk.bottom) +
                    cornerInset + index * spacing
                val sprite = EnvironmentSpriteCatalog.spriteOrFallback(
                    roadsideTreePaths[(edge.ordinal + index) % roadsideTreePaths.size]
                )
                val sizeRatio = treeSizes[(edge.ordinal + index) % treeSizes.size] *
                    when (edge) {
                        Edge.TOP -> 1f
                        Edge.BOTTOM -> 0.75f
                        Edge.LEFT, Edge.RIGHT -> 0.55f
                    }
                val treeHeight = cell * sizeRatio * decorationScale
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
                val projectedBounds = projection?.project(bounds) ?: bounds
                val overlapsExisting = placements.any { existing ->
                    val treeOverlap = overlaps(bounds, existing.bounds, projection)
                    val bothTrees = landscape &&
                        sprite.path in roadsideTreePaths &&
                        existing.path in roadsideTreePaths
                    (!bothTrees && treeOverlap) ||
                        existing.entrancePaths.any { overlaps(bounds, it, projection) }
                }
                val clear = bounds.left >= 0f && bounds.bottom >= 0f &&
                    bounds.right <= layout.screenWidth && bounds.top <= layout.screenHeight &&
                    !bounds.intersects(board) &&
                    roadBounds.none(bounds::intersects) &&
                    roadBounds.none(projectedBounds::intersects) &&
                    vehicleClearanceBounds.none(bounds::intersects) &&
                    vehicleClearanceBounds.none(projectedBounds::intersects) &&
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
        val sidewalkWidth = RoadEnvironmentLayout.roadMetrics(layout).sidewalkWidth
        val roadEdgeInset = layout.cellSize * DRIVEWAY_ROAD_EDGE_INSET_CELL_RATIO
        return placements.mapNotNull { placement ->
            if (!placement.path.startsWith("city/buildings/")) return@mapNotNull placement
            val bounds = placement.bounds
            val entrance = when {
                bounds.bottom >= sidewalk.top -> DecorationBounds(
                    placement.anchorX - entranceWidth / 2f,
                    sidewalk.top - sidewalkWidth,
                    placement.anchorX + entranceWidth / 2f,
                    bounds.bottom
                )
                bounds.top <= sidewalk.bottom -> DecorationBounds(
                    placement.anchorX - entranceWidth / 2f,
                    bounds.top,
                    placement.anchorX + entranceWidth / 2f,
                    sidewalk.bottom + sidewalkWidth
                )
                bounds.right <= sidewalk.left -> DecorationBounds(
                    bounds.right,
                    placement.anchorY - entranceWidth / 2f,
                    sidewalk.left + sidewalkWidth,
                    placement.anchorY + entranceWidth / 2f
                )
                bounds.left >= sidewalk.right -> DecorationBounds(
                    sidewalk.right - sidewalkWidth,
                    placement.anchorY - entranceWidth / 2f,
                    bounds.left,
                    placement.anchorY + entranceWidth / 2f
                )
                else -> return@mapNotNull null
            }
            val roadConnected = when {
                bounds.bottom >= sidewalk.top ->
                    abs(entrance.bottom - (sidewalk.top - sidewalkWidth)) <= roadEdgeInset
                bounds.top <= sidewalk.bottom ->
                    abs(entrance.top - (sidewalk.bottom + sidewalkWidth)) <= roadEdgeInset
                bounds.right <= sidewalk.left ->
                    abs(entrance.right - (sidewalk.left + sidewalkWidth)) <= roadEdgeInset
                else ->
                    abs(entrance.left - (sidewalk.right - sidewalkWidth)) <= roadEdgeInset
            }
            val clear = roadConnected &&
                entrance.left >= 0f && entrance.bottom >= 0f &&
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
        val businessSites = if (layout.screenWidth > layout.screenHeight) {
            val ratios = listOf(0.08f, 0.25f, 0.42f, 0.58f, 0.75f, 0.92f)
            Edge.entries.flatMap { edge ->
                ratios.mapIndexed { index, ratio ->
                    BuildingSite(buildingPaths[(edge.ordinal + index) % buildingPaths.size], edge, ratio)
                }
            }
        } else {
            listOf(
                BuildingSite(buildingPaths[0], Edge.TOP, 0.18f),
                BuildingSite(buildingPaths[1], Edge.TOP, 0.82f),
                BuildingSite(buildingPaths[1], Edge.BOTTOM, 0.18f),
                BuildingSite(buildingPaths[0], Edge.BOTTOM, 0.82f),
                BuildingSite(buildingPaths[0], Edge.LEFT, 0.2f),
                BuildingSite(buildingPaths[1], Edge.LEFT, 0.8f),
                BuildingSite(buildingPaths[1], Edge.RIGHT, 0.2f),
                BuildingSite(buildingPaths[0], Edge.RIGHT, 0.8f)
            )
        }

        businessSites.forEach { site ->
            val candidate = placementAtEdge(
                path = site.path,
                edge = site.edge,
                alongRatio = site.alongRatio,
                gap = setback,
                maxWidth = layout.cellSize * BUILDING_SCALE_CELL_RATIO,
                maxHeight = layout.cellSize * BUILDING_SCALE_CELL_RATIO,
                sidewalk = sidewalk
            )
            if (!isClearPlacement(
                    candidate,
                    layout,
                    sidewalk,
                    protectedBounds,
                    screenProtectedBounds,
                    projection,
                    placements
                )
            ) return@forEach

            val connected = connectBuildings(
                placements + candidate,
                sidewalk,
                protectedBounds,
                screenProtectedBounds,
                projection,
                layout
            )
            val connectedCandidate = connected.firstOrNull {
                it.path == candidate.path &&
                    it.anchorX == candidate.anchorX &&
                    it.anchorY == candidate.anchorY
            } ?: return@forEach
            if (connected.size == placements.size + 1) placements += connectedCandidate
        }
    }

    private fun addNeighborhoodYards(
        layout: GameLayout,
        sidewalk: DecorationBounds,
        protectedBounds: List<DecorationBounds>,
        screenProtectedBounds: List<DecorationBounds>,
        projection: WorldProjection?,
        placements: MutableList<CityDecorationPlacement>
    ) {
        val cell = layout.cellSize
        val sites = listOf(
            YardSite(Edge.TOP, 0.72f, EnvironmentSpriteCatalog.gardenPaths[0], 0),
            YardSite(Edge.BOTTOM, 0.28f, EnvironmentSpriteCatalog.gardenPaths[1], 1)
        )
        sites.forEach { site ->
            val garden = placementAtEdge(
                path = site.gardenPath,
                edge = site.edge,
                alongRatio = site.alongRatio,
                gap = cell * YARD_GAP_CELL_RATIO,
                maxWidth = cell * YARD_GARDEN_WIDTH_CELL_RATIO,
                maxHeight = cell * YARD_GARDEN_HEIGHT_CELL_RATIO,
                sidewalk = sidewalk,
                sizeScale = landscapeDecorationScale(layout, site.gardenPath)
            )
            if (!isClearPlacement(
                    garden,
                    layout,
                    sidewalk,
                    protectedBounds,
                    screenProtectedBounds,
                    projection,
                    placements,
                    pedestrianClearance = RoadEnvironmentLayout.cityBounds(layout)
                        .pedestrianPath.expanded(cell * TREE_PEDESTRIAN_CLEARANCE_CELL_RATIO)
                )
            ) return@forEach
            placements += garden

            val grassPath = EnvironmentSpriteCatalog.grassPaths[site.variant % EnvironmentSpriteCatalog.grassPaths.size]
            val grass = placementBeside(
                garden,
                grassPath,
                site.edge,
                towardPositive = false,
                gap = cell * YARD_CLUSTER_GAP_CELL_RATIO,
                maxWidth = cell * YARD_GRASS_WIDTH_CELL_RATIO,
                maxHeight = cell * YARD_GRASS_HEIGHT_CELL_RATIO,
                sizeScale = landscapeDecorationScale(layout, grassPath)
            )
            if (isClearPlacement(
                    grass,
                    layout,
                    sidewalk,
                    protectedBounds,
                    screenProtectedBounds,
                    projection,
                    placements,
                    pedestrianClearance = RoadEnvironmentLayout.cityBounds(layout)
                        .pedestrianPath.expanded(cell * TREE_PEDESTRIAN_CLEARANCE_CELL_RATIO)
                )
            ) placements += grass

            val fence = placementBeside(
                garden,
                "city/infrastructure/fences/fences/fence-wooden.png",
                site.edge,
                towardPositive = true,
                gap = cell * YARD_CLUSTER_GAP_CELL_RATIO,
                maxWidth = cell * YARD_FENCE_WIDTH_CELL_RATIO,
                maxHeight = cell * YARD_FENCE_HEIGHT_CELL_RATIO
            )
            if (isClearPlacement(
                    fence,
                    layout,
                    sidewalk,
                    protectedBounds,
                    screenProtectedBounds,
                    projection,
                    placements,
                    pedestrianClearance = RoadEnvironmentLayout.cityBounds(layout)
                        .pedestrianPath.expanded(cell * TREE_PEDESTRIAN_CLEARANCE_CELL_RATIO)
                )
            ) placements += fence

            val accentPath = if (site.variant == 0) {
                EnvironmentSpriteCatalog.flowerbedPaths[1]
            } else {
                EnvironmentSpriteCatalog.bushPaths[3]
            }
            val accent = placementAtEdge(
                path = accentPath,
                edge = site.edge,
                alongRatio = if (site.variant == 0) 0.9f else 0.1f,
                gap = cell * YARD_ACCENT_GAP_CELL_RATIO,
                maxWidth = cell * YARD_ACCENT_WIDTH_CELL_RATIO,
                maxHeight = cell * YARD_ACCENT_HEIGHT_CELL_RATIO,
                sidewalk = sidewalk,
                sizeScale = landscapeDecorationScale(layout, accentPath)
            )
            if (isClearPlacement(
                    accent,
                    layout,
                    sidewalk,
                    protectedBounds,
                    screenProtectedBounds,
                    projection,
                    placements,
                    pedestrianClearance = RoadEnvironmentLayout.cityBounds(layout)
                        .pedestrianPath.expanded(cell * TREE_PEDESTRIAN_CLEARANCE_CELL_RATIO)
                )
            ) placements += accent
        }
    }

    private fun addStreetlights(
        layout: GameLayout,
        sidewalk: DecorationBounds,
        protectedBounds: List<DecorationBounds>,
        screenProtectedBounds: List<DecorationBounds>,
        projection: WorldProjection?,
        placements: MutableList<CityDecorationPlacement>
    ) {
        val cell = layout.cellSize
        val plans = listOf(
            Triple("city/streetlights/streetlight-single-arm.png", Edge.TOP, 0.12f),
            Triple("city/streetlights/streetlight-classic.png", Edge.RIGHT, 0.82f),
            Triple("city/streetlights/streetlight-single-arm.png", Edge.BOTTOM, 0.88f),
            Triple("city/streetlights/streetlight-classic.png", Edge.LEFT, 0.18f)
        )
        plans.forEach { (path, edge, ratio) ->
            val candidate = placementAtEdge(
                path = path,
                edge = edge,
                alongRatio = ratio,
                gap = cell * STREETLIGHT_GAP_CELL_RATIO,
                maxWidth = cell * STREETLIGHT_WIDTH_CELL_RATIO,
                maxHeight = cell * STREETLIGHT_HEIGHT_CELL_RATIO,
                sidewalk = sidewalk
            )
            if (isClearPlacement(
                    candidate,
                    layout,
                    sidewalk,
                    protectedBounds,
                    screenProtectedBounds,
                    projection,
                    placements
                )
            ) placements += candidate
        }
    }

    private fun placementAtEdge(
        path: String,
        edge: Edge,
        alongRatio: Float,
        gap: Float,
        maxWidth: Float,
        maxHeight: Float,
        sidewalk: DecorationBounds,
        sizeScale: Float = 1f
    ): CityDecorationPlacement {
        val sprite = EnvironmentSpriteCatalog.spriteOrFallback(path)
        val scale = min(maxWidth * sizeScale / sprite.width, maxHeight * sizeScale / sprite.height)
        val width = sprite.width * scale
        val height = sprite.height * scale
        val along = when (edge) {
            Edge.TOP, Edge.BOTTOM -> sidewalk.left + sidewalk.width * alongRatio
            Edge.LEFT, Edge.RIGHT -> sidewalk.bottom + sidewalk.height * alongRatio
        }
        val centerX: Float
        val centerY: Float
        when (edge) {
            Edge.TOP -> {
                centerX = along
                centerY = sidewalk.top + gap + height / 2f
            }
            Edge.BOTTOM -> {
                centerX = along
                centerY = sidewalk.bottom - gap - height / 2f
            }
            Edge.LEFT -> {
                centerX = sidewalk.left - gap - width / 2f
                centerY = along
            }
            Edge.RIGHT -> {
                centerX = sidewalk.right + gap + width / 2f
                centerY = along
            }
        }
        return CityDecorationPlacement(
            path = sprite.path,
            anchorX = centerX + width * (sprite.anchorX - 0.5f),
            anchorY = centerY + height * (sprite.anchorY - 0.5f),
            width = width,
            height = height,
            anchorRatioX = sprite.anchorX,
            anchorRatioY = sprite.anchorY
        )
    }

    private fun placementBeside(
        reference: CityDecorationPlacement,
        path: String,
        edge: Edge,
        towardPositive: Boolean,
        gap: Float,
        maxWidth: Float,
        maxHeight: Float,
        sizeScale: Float = 1f
    ): CityDecorationPlacement {
        val sprite = EnvironmentSpriteCatalog.spriteOrFallback(path)
        val scale = min(maxWidth * sizeScale / sprite.width, maxHeight * sizeScale / sprite.height)
        val width = sprite.width * scale
        val height = sprite.height * scale
        val displacement = when (edge) {
            Edge.TOP, Edge.BOTTOM -> reference.width / 2f + width / 2f + gap
            Edge.LEFT, Edge.RIGHT -> reference.height / 2f + height / 2f + gap
        } * if (towardPositive) 1f else -1f
        val centerX = reference.anchorX +
            reference.width * (0.5f - reference.anchorRatioX) +
            if (edge == Edge.TOP || edge == Edge.BOTTOM) displacement else 0f
        val centerY = reference.anchorY +
            reference.height * (0.5f - reference.anchorRatioY) +
            if (edge == Edge.LEFT || edge == Edge.RIGHT) displacement else 0f
        return CityDecorationPlacement(
            path = sprite.path,
            anchorX = centerX + width * (sprite.anchorX - 0.5f),
            anchorY = centerY + height * (sprite.anchorY - 0.5f),
            width = width,
            height = height,
            anchorRatioX = sprite.anchorX,
            anchorRatioY = sprite.anchorY
        )
    }

    private fun isClearPlacement(
        candidate: CityDecorationPlacement,
        layout: GameLayout,
        sidewalk: DecorationBounds,
        protectedBounds: List<DecorationBounds>,
        screenProtectedBounds: List<DecorationBounds>,
        projection: WorldProjection?,
        placements: List<CityDecorationPlacement>,
        pedestrianClearance: DecorationBounds? = null,
        useProjectedOverlap: Boolean = true
    ): Boolean {
        val bounds = candidate.bounds
        return bounds.left >= 0f && bounds.bottom >= 0f &&
            bounds.right <= layout.screenWidth && bounds.top <= layout.screenHeight &&
            !bounds.intersects(sidewalk) &&
            protectedBounds.none(bounds::intersects) &&
            pedestrianClearance?.intersects(bounds) != true &&
            isClearOnScreen(bounds, layout, screenProtectedBounds, projection) &&
            placements.none { existing ->
                (if (useProjectedOverlap) {
                    overlaps(bounds, existing.bounds, projection)
                } else {
                    bounds.intersects(existing.bounds)
                }) ||
                    existing.entrancePaths.any {
                        if (useProjectedOverlap) overlaps(bounds, it, projection) else bounds.intersects(it)
                    }
            }
    }

    private data class YardSite(
        val edge: Edge,
        val alongRatio: Float,
        val gardenPath: String,
        val variant: Int
    )

    private data class BuildingSite(
        val path: String,
        val edge: Edge,
        val alongRatio: Float
    )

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

    private fun landscapeDecorationScale(layout: GameLayout, path: String? = null): Float =
        if (
            layout.screenWidth > layout.screenHeight &&
            (path == null || path.startsWith("nature/") || path.startsWith("city/buildings/"))
        ) {
            LANDSCAPE_SCENERY_SCALE
        } else {
            1f
        }

    private enum class Edge {
        TOP,
        BOTTOM,
        LEFT,
        RIGHT
    }

    private const val MIN_BUILDING_SETBACK_CELL_RATIO = 0.08f
    private const val BUILDING_ROAD_GAP_CELL_RATIO = 0.02f
    private const val BUILDING_SCALE_CELL_RATIO = 2.8f
    private const val DRIVEWAY_ROAD_EDGE_INSET_CELL_RATIO = 0.001f
    private const val TREE_CLEARANCE_CELL_RATIO = 0.02f
    private const val TREE_PEDESTRIAN_CLEARANCE_CELL_RATIO = 0.06f
    private const val TREE_CORNER_INSET_CELL_RATIO = 0.65f
    private const val TREE_SPACING_CELL_RATIO = 2.6f
    private const val LANDSCAPE_SCENERY_SCALE = 3f
    private const val YARD_GAP_CELL_RATIO = 1.3f
    private const val YARD_GARDEN_WIDTH_CELL_RATIO = 3.1f
    private const val YARD_GARDEN_HEIGHT_CELL_RATIO = 1.35f
    private const val YARD_GRASS_WIDTH_CELL_RATIO = 1.7f
    private const val YARD_GRASS_HEIGHT_CELL_RATIO = 0.95f
    private const val YARD_FENCE_WIDTH_CELL_RATIO = 1.7f
    private const val YARD_FENCE_HEIGHT_CELL_RATIO = 0.8f
    private const val YARD_ACCENT_WIDTH_CELL_RATIO = 1.2f
    private const val YARD_ACCENT_HEIGHT_CELL_RATIO = 0.9f
    private const val YARD_CLUSTER_GAP_CELL_RATIO = 0.06f
    private const val YARD_ACCENT_GAP_CELL_RATIO = 0.18f
    private const val STREETLIGHT_GAP_CELL_RATIO = 0.12f
    private const val STREETLIGHT_WIDTH_CELL_RATIO = 0.82f
    private const val STREETLIGHT_HEIGHT_CELL_RATIO = 2.05f
}
