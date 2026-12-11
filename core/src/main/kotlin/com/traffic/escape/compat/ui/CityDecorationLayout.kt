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
    val anchorRatioY: Float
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
    private val topLeftPrimary = listOf(
        "city/buildings/cafe/cafe-building.png",
        "city/buildings/apartment/apartment-building.png",
        "city/buildings/office/office-building.png"
    )
    private val topLeftSecondary = listOf(
        "nature/trees/tree-green-leafy.png",
        "nature/flower-beds/flower-bed-purple.png",
        "city/decorations/flower-planters/flower-planter-pink.png"
    )
    private val topRightSecondary = listOf(
        "city/buildings/convenience-store/convenience-store.png",
        "nature/bushes/bush-yellow-green.png",
        "city/traffic-signs/sign-parking.png"
    )
    private val topRightPrimary = listOf(
        "nature/trees/tree-pink-flowering.png",
        "city/infrastructure/road-barriers/road-barriers/road-barrier-red-white.png",
        "city/infrastructure/fences/fences/fence-metal.png"
    )
    private val bottomLeft = listOf(
        "nature/gardens/garden-rectangular.png",
        "city/furniture/benches/bench-wooden.png",
        "city/furniture/trash-bins/trash-bin-green.png"
    )
    private val bottomRight = listOf(
        "nature/gardens/garden-curved.png",
        "city/streetlights/streetlight-classic.png",
        "nature/decorative-plants/plant-broad-leaf-green.png"
    )

    fun create(level: LevelDefinition, layout: GameLayout): List<CityDecorationPlacement> {
        val roadTiles = RoadEnvironmentLayout.create(level, layout)
        if (roadTiles.isEmpty()) return emptyList()

        val roadBounds = roadTiles.bounds()
        val cell = layout.cellSize
        val margin = max(4f, cell * 0.12f)
        val roadGap = max(4f, cell * 0.18f)
        val topBand = DecorationBounds(
            left = margin,
            bottom = roadBounds.top + roadGap,
            right = layout.screenWidth - margin,
            top = layout.screenHeight - margin
        )
        val bottomBand = DecorationBounds(
            left = margin,
            bottom = margin,
            right = layout.screenWidth - margin,
            top = roadBounds.bottom - roadGap
        )
        val protectedBounds = buildList {
            add(DecorationBounds(
                left = layout.boardLeft,
                bottom = layout.boardBottom,
                right = layout.boardLeft + layout.boardSize,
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
            addAll(exitCorridors(level, layout))
        }

        val placements = mutableListOf<CityDecorationPlacement>()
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
        return placements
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
                val path = ExitDrivePath.create(level, layout, exit, target, target.initialPosition())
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

    private fun List<RoadTilePlacement>.bounds(): DecorationBounds = DecorationBounds(
        left = minOf { it.centerX - it.width / 2f },
        bottom = minOf { it.centerY - it.height / 2f },
        right = maxOf { it.centerX + it.width / 2f },
        top = maxOf { it.centerY + it.height / 2f }
    )

    private data class ColumnSlots(
        val centerRatio: Float,
        val widthRatio: Float,
        val paths: List<String>
    )
}
