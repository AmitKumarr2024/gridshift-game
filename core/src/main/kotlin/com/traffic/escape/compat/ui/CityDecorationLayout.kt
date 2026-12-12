package com.traffic.escape.compat.ui

import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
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
    private val topLeftPrimary = emptyList<String>()
    private val topLeftSecondary = listOf(
        "nature/trees/tree-green-leafy.png",
        "nature/flower-beds/flower-bed-purple.png",
        "city/decorations/flower-planters/flower-planter-pink.png"
    )
    private val topRightSecondary = listOf(
        "nature/bushes/bush-yellow-green.png",
        "city/decorations/flower-planters/flower-planter-pink.png"
    )
    private val topRightPrimary = listOf(
        "nature/trees/tree-pink-flowering.png",
        "city/infrastructure/fences/fences/fence-metal.png",
        "nature/decorative-plants/plant-broad-leaf-green.png"
    )
    private val bottomLeft = listOf(
        "nature/gardens/garden-rectangular.png",
        "nature/flower-beds/flower-bed-purple.png",
        "nature/bushes/bush-yellow-green.png"
    )
    private val bottomRight = listOf(
        "nature/gardens/garden-curved.png",
        "nature/trees/tree-green-leafy.png",
        "city/decorations/flower-planters/flower-planter-pink.png"
    )

    fun create(level: LevelDefinition, layout: GameLayout): List<CityDecorationPlacement> {
        val roadTiles = RoadEnvironmentLayout.create(level, layout)
        if (roadTiles.isEmpty()) return emptyList()

        val sidewalkBounds = RoadEnvironmentLayout.cityBounds(layout).sidewalk
        val roadBounds = roadTiles.map { tile ->
            DecorationBounds(
                tile.centerX - tile.width / 2f,
                tile.centerY - tile.height / 2f,
                tile.centerX + tile.width / 2f,
                tile.centerY + tile.height / 2f
            )
        }
        val cell = layout.cellSize
        val margin = max(4f, cell * 0.12f)
        val roadGap = max(4f, cell * 0.18f)
        val topBand = DecorationBounds(
            left = margin,
            bottom = sidewalkBounds.top + roadGap,
            right = layout.screenWidth - margin,
            top = layout.screenHeight - margin
        )
        val bottomBand = DecorationBounds(
            left = margin,
            bottom = margin,
            right = layout.screenWidth - margin,
            top = sidewalkBounds.bottom - roadGap
        )
        val protectedBounds = buildList {
            add(DecorationBounds(
                left = layout.boardLeft,
                bottom = layout.boardBottom,
                right = layout.boardRight,
                top = layout.boardTop
            ))
            add(
                DecorationBounds(
                    left = layout.screenWidth * 0.4f,
                    bottom = layout.screenHeight * 0.74f,
                    right = layout.screenWidth * 0.6f,
                    top = layout.screenHeight
                )
            )
            add(
                DecorationBounds(
                    left = layout.restartLeft,
                    bottom = layout.restartBottom,
                    right = layout.restartLeft + layout.restartWidth,
                    top = layout.restartBottom + layout.restartHeight
                )
            )
            addAll(roadBounds)
            val controls = GameControlsLayout.create(layout.screenWidth, layout.screenHeight)
            addAll(
                listOf(
                    controls.pause,
                    controls.undo,
                    controls.hint
                ).map { DecorationBounds(it.left, it.bottom, it.right, it.top) }
            )
            addAll(exitCorridors(level, layout))
        }

        val placements = mutableListOf<CityDecorationPlacement>()
        addNearRoadBuildings(layout, sidewalkBounds, protectedBounds, placements)
        addBand(
            topBand,
            layout,
            listOf(
                ColumnSlots(0.22f, 0.1f, topLeftPrimary),
                ColumnSlots(0.32f, 0.06f, topLeftSecondary),
                ColumnSlots(0.68f, 0.06f, topRightSecondary),
                ColumnSlots(0.78f, 0.1f, topRightPrimary)
            ),
            protectedBounds,
            placements
        )
        addBand(
            bottomBand,
            layout,
            listOf(
                ColumnSlots(0.22f, 0.1f, bottomLeft),
                ColumnSlots(0.78f, 0.1f, bottomRight)
            ),
            protectedBounds,
            placements
        )
        val connectedBuildings = connectBuildings(placements, sidewalkBounds, protectedBounds, layout)
        val result = connectedBuildings.toMutableList()
        addSidewalkInfrastructure(sidewalkBounds, protectedBounds, result, layout)
        return result
    }

    private fun connectBuildings(
        placements: List<CityDecorationPlacement>,
        sidewalk: DecorationBounds,
        protectedBounds: List<DecorationBounds>,
        layout: GameLayout
    ): List<CityDecorationPlacement> {
        val entranceWidth = max(8f, layout.cellSize * 0.32f)
        val sidewalkOverlap = layout.cellSize * 0.03f
        return placements.mapNotNull { placement ->
            if (!placement.path.startsWith("city/buildings/")) return@mapNotNull placement
            val bounds = placement.bounds
            val fromTop = bounds.bottom >= sidewalk.top
            val facadeY = if (fromTop) bounds.bottom else bounds.top
            val sidewalkY = if (fromTop) sidewalk.top else sidewalk.bottom
            val entrance = DecorationBounds(
                left = placement.anchorX - entranceWidth / 2f,
                bottom = min(sidewalkY, facadeY) - if (fromTop) sidewalkOverlap else 0f,
                right = placement.anchorX + entranceWidth / 2f,
                top = max(sidewalkY, facadeY) + if (!fromTop) sidewalkOverlap else 0f
            )
            val clear = entrance.left >= 0f && entrance.bottom >= 0f &&
                entrance.right <= layout.screenWidth && entrance.top <= layout.screenHeight &&
                protectedBounds.none(entrance::intersects) &&
                placements.none { other -> other !== placement && entrance.intersects(other.bounds) }
            if (clear) placement.copy(entrancePaths = listOf(entrance)) else null
        }
    }

    private fun addNearRoadBuildings(
        layout: GameLayout,
        sidewalk: DecorationBounds,
        protectedBounds: List<DecorationBounds>,
        placements: MutableList<CityDecorationPlacement>
    ) {
        val setback = max(2f, layout.cellSize * 0.1f)
        buildingPaths.forEachIndexed { index, path ->
            val sprite = EnvironmentSpriteCatalog.sprite(path)
            val scale = min(
                1f,
                min(layout.cellSize * 1.25f / sprite.width, layout.cellSize * 1.25f / sprite.height)
            )
            val width = sprite.width * scale
            val height = sprite.height * scale
            val topSide = index < 2
            val centerRatio = if (index % 2 == 0) 0.22f else 0.78f
            val anchorY = if (topSide) {
                sidewalk.top + setback + height * sprite.anchorY
            } else {
                sidewalk.bottom - setback - height * (1f - sprite.anchorY)
            }
            val candidate = CityDecorationPlacement(
                path = path,
                anchorX = layout.screenWidth * centerRatio,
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
                placements.none { bounds.intersects(it.bounds) }
            if (clear) placements += candidate
        }
    }

    private fun addSidewalkInfrastructure(
        sidewalk: DecorationBounds,
        protectedBounds: List<DecorationBounds>,
        placements: MutableList<CityDecorationPlacement>,
        layout: GameLayout
    ) {
        val cell = layout.cellSize
        val fixtures = listOf(
            SidewalkFixture("city/furniture/benches/bench-wooden.png", Edge.TOP, 0.1f),
            SidewalkFixture("city/furniture/trash-bins/trash-bin-green.png", Edge.TOP, 0.9f),
            SidewalkFixture("city/streetlights/streetlight-classic.png", Edge.BOTTOM, 0.1f),
            SidewalkFixture("city/traffic-signs/sign-parking.png", Edge.LEFT, 0.5f),
            SidewalkFixture("city/infrastructure/road-barriers/road-barriers/road-barrier-red-white.png", Edge.RIGHT, 0.5f)
        )
        val entrancePaths = placements.flatMap { it.entrancePaths }

        fixtures.forEach { fixture ->
            val sprite = EnvironmentSpriteCatalog.sprite(fixture.path)
            val scale = min(
                1f,
                min(cell * 0.7f / sprite.height, cell * 0.7f / sprite.width)
            )
            val width = sprite.width * scale
            val height = sprite.height * scale
            val anchor = when (fixture.edge) {
                Edge.TOP -> sidewalk.left + sidewalk.width * fixture.position to sidewalk.top - cell * 0.08f
                Edge.BOTTOM -> sidewalk.left + sidewalk.width * fixture.position to sidewalk.bottom + cell * 0.08f
                Edge.LEFT -> sidewalk.left + cell * 0.08f to sidewalk.bottom + sidewalk.height * fixture.position
                Edge.RIGHT -> sidewalk.right - cell * 0.08f to sidewalk.bottom + sidewalk.height * fixture.position
            }
            val placement = CityDecorationPlacement(
                path = fixture.path,
                anchorX = anchor.first,
                anchorY = anchor.second,
                width = width,
                height = height,
                anchorRatioX = sprite.anchorX,
                anchorRatioY = sprite.anchorY
            )
            val bounds = placement.bounds
            val clear = bounds.left >= 0f && bounds.bottom >= 0f &&
                bounds.right <= layout.screenWidth && bounds.top <= layout.screenHeight &&
                protectedBounds.none(bounds::intersects) &&
                placements.none { other -> bounds.intersects(other.bounds) } &&
                entrancePaths.none(bounds::intersects)
            if (clear) placements += placement
        }
    }

    private fun addBand(
        band: DecorationBounds,
        layout: GameLayout,
        columns: List<ColumnSlots>,
        protectedBounds: List<DecorationBounds>,
        placements: MutableList<CityDecorationPlacement>
    ) {
        val bandHeight = band.height
        if (bandHeight < 16f) return
        val desiredRows = columns.maxOf { it.paths.size }
        val rowHeightFloor = max(14f, layout.cellSize * 0.6f)
        val rowCount = min(desiredRows, max(1, floor(bandHeight / rowHeightFloor).toInt()))
        val slotHeight = bandHeight / rowCount
        val maxHeight = slotHeight * 0.72f

        repeat(rowCount) { row ->
            val centerY = band.bottom + slotHeight * (row + 0.5f)
            columns.forEach { column ->
                val path = column.paths.getOrNull(row) ?: return@forEach
                val sprite = EnvironmentSpriteCatalog.sprite(path)
                val maxWidth = layout.screenWidth * column.widthRatio
                val scale = min(
                    1f,
                    min(maxWidth / sprite.width, maxHeight / sprite.height)
                )
                val width = sprite.width * scale
                val height = sprite.height * scale
                val candidate = CityDecorationPlacement(
                    path = path,
                    anchorX = layout.screenWidth * column.centerRatio,
                    anchorY = centerY - height * (0.5f - sprite.anchorY),
                    width = width,
                    height = height,
                    anchorRatioX = sprite.anchorX,
                    anchorRatioY = sprite.anchorY
                )
                val bounds = candidate.bounds
                check(
                    bounds.left >= 0f && bounds.bottom >= 0f &&
                        bounds.right <= layout.screenWidth && bounds.top <= layout.screenHeight
                ) { "Decoration '$path' extends outside the screen." }
                if (protectedBounds.any(bounds::intersects)) return@forEach
                if (placements.any { bounds.intersects(it.bounds) }) return@forEach
                placements += candidate
            }
        }
    }

    private fun exitCorridors(
        level: LevelDefinition,
        layout: GameLayout
    ): List<DecorationBounds> {
        val target = level.vehicles.firstOrNull { it.id == level.targetVehicleId }
            ?: error("Level '${level.id}' has no target vehicle for decoration placement.")
        return level.exits
            .filter { exit ->
                when (exit.side) {
                    ExitSide.LEFT, ExitSide.RIGHT -> target.orientation == Orientation.HORIZONTAL
                    ExitSide.TOP, ExitSide.BOTTOM -> target.orientation == Orientation.VERTICAL
                }
            }
            .map { exit ->
                val routeVehicle = target.copy(frontSide = exit.side)
                val path = ExitDrivePath.create(level, layout, exit, routeVehicle, target.initialPosition())
                val horizontal = abs(path.departureDirection.first) >=
                    abs(path.departureDirection.second)
                val roadTile = RoadTileCatalog.definition(
                    if (horizontal) {
                        "roads/straight/road-horizontal.png"
                    } else {
                        "roads/straight/road-vertical.png"
                    }
                )
                val roadScale = RoadEnvironmentLayout.loopBounds(layout).tileScale
                val roadWidth = if (horizontal) roadTile.height else roadTile.width
                val halfWidth = max(cellWidth(layout) * 0.62f, roadWidth * roadScale / 2f)
                val (turnStartX, turnStartY) = path.loopExitPoint
                val (turnEndX, turnEndY) = path.departurePoint
                val (destinationX, destinationY) = path.destination
                listOf(
                    DecorationBounds(
                        left = min(turnStartX, turnEndX) - halfWidth,
                        bottom = min(turnStartY, turnEndY) - halfWidth,
                        right = max(turnStartX, turnEndX) + halfWidth,
                        top = max(turnStartY, turnEndY) + halfWidth
                    ),
                    DecorationBounds(
                        left = min(turnEndX, destinationX) - halfWidth,
                        bottom = min(turnEndY, destinationY) - halfWidth,
                        right = max(turnEndX, destinationX) + halfWidth,
                        top = max(turnEndY, destinationY) + halfWidth
                    )
                )
            }
            .flatten()
    }

    private fun cellWidth(layout: GameLayout) = layout.cellSize

    private data class ColumnSlots(
        val centerRatio: Float,
        val widthRatio: Float,
        val paths: List<String>
    )

    private data class SidewalkFixture(
        val path: String,
        val edge: Edge,
        val position: Float
    )

    private enum class Edge {
        TOP,
        BOTTOM,
        LEFT,
        RIGHT
    }
}
