package com.traffic.escape.compat.ui

import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition

data class RoadTilePlacement(
    val path: String,
    val centerX: Float,
    val centerY: Float,
    val scale: Float,
    val rotationDegrees: Int
) {
    val definition: RoadTileDefinition
        get() = RoadTileCatalog.definition(path)

    val width: Float
        get() = orientedWidth * scale

    val height: Float
        get() = orientedHeight * scale

    val drawWidth: Float
        get() = definition.width * scale

    val drawHeight: Float
        get() = definition.height * scale

    fun connectionPoint(port: RoadPort): Pair<Float, Float> {
        require(port in RoadTileCatalog.rotatedConnections(path, rotationDegrees)) {
            "Road tile '$path' has no ${port.name.lowercase()} connection at $rotationDegrees degrees."
        }
        val inset = definition.connectionInsetPixels * scale
        return when (port) {
            RoadPort.NORTH -> centerX to (centerY + height / 2f - inset)
            RoadPort.EAST -> (centerX + width / 2f - inset) to centerY
            RoadPort.SOUTH -> centerX to (centerY - height / 2f + inset)
            RoadPort.WEST -> (centerX - width / 2f + inset) to centerY
        }
    }

    private val orientedWidth: Int
        get() = if (rotationDegrees % 180 == 0) definition.width else definition.height

    private val orientedHeight: Int
        get() = if (rotationDegrees % 180 == 0) definition.height else definition.width
}

data class RoadLoopBounds(
    val left: Float,
    val right: Float,
    val bottom: Float,
    val top: Float,
    val cornerRadiusX: Float,
    val cornerRadiusY: Float,
    val tileScale: Float,
    val roadWidth: Float,
    val curbWidth: Float,
    val sidewalkWidth: Float
)

data class CityBlockBounds(
    val road: DecorationBounds,
    val curb: DecorationBounds,
    val sidewalk: DecorationBounds,
    val pedestrianPath: DecorationBounds
)

data class ExitRoadConnector(
    val side: ExitSide,
    val bounds: DecorationBounds
)

object RoadEnvironmentLayout {
    private const val ROAD_OFFSET_CELL_RATIO = 0.22f
    private const val ROAD_WIDTH_CELL_RATIO = 0.35f
    private const val CURB_WIDTH_CELL_RATIO = 0.05f
    private const val SIDEWALK_WIDTH_CELL_RATIO = 0.62f

    fun loopBounds(layout: GameLayout): RoadLoopBounds {
        val offset = layout.cellSize * ROAD_OFFSET_CELL_RATIO
        val spanX = layout.boardWidth + offset * 2f
        val spanY = layout.boardHeight + offset * 2f
        val scale = layout.cellSize * ROAD_WIDTH_CELL_RATIO / RoadTileCatalog.definition(
            "roads/straight/road-horizontal.png"
        ).height
        val centerX = layout.boardLeft + layout.boardWidth / 2f
        val centerY = layout.boardBottom + layout.boardHeight / 2f
        val corner = RoadTileCatalog.definition("roads/curves/road-corner-east-south-01.png")
        val inset = corner.connectionInsetPixels
        return RoadLoopBounds(
            left = centerX - spanX / 2f,
            right = centerX + spanX / 2f,
            bottom = centerY - spanY / 2f,
            top = centerY + spanY / 2f,
            cornerRadiusX = (corner.width / 2f - inset) * scale,
            cornerRadiusY = (corner.height / 2f - inset) * scale,
            tileScale = scale,
            roadWidth = RoadTileCatalog.definition("roads/straight/road-horizontal.png").height * scale,
            curbWidth = layout.cellSize * CURB_WIDTH_CELL_RATIO,
            sidewalkWidth = layout.cellSize * SIDEWALK_WIDTH_CELL_RATIO
        )
    }

    fun cityBounds(layout: GameLayout): CityBlockBounds {
        val road = loopBounds(layout)
        val roadBounds = DecorationBounds(
            road.left - road.roadWidth / 2f,
            road.bottom - road.roadWidth / 2f,
            road.right + road.roadWidth / 2f,
            road.top + road.roadWidth / 2f
        )
        val curbBounds = roadBounds.expanded(road.curbWidth)
        return CityBlockBounds(
            road = roadBounds,
            curb = curbBounds,
            sidewalk = curbBounds.expanded(road.sidewalkWidth),
            pedestrianPath = roadBounds.expanded(road.curbWidth + road.sidewalkWidth * 0.5f)
        )
    }

    fun sidewalkSegments(layout: GameLayout): List<DecorationBounds> {
        val bounds = loopBounds(layout)
        val sidewalkExtension = bounds.roadWidth / 2f + bounds.curbWidth + bounds.sidewalkWidth
        val curbExtension = bounds.roadWidth / 2f + bounds.curbWidth
        return listOf(
            DecorationBounds(
                bounds.left - sidewalkExtension,
                bounds.top + curbExtension,
                bounds.right + sidewalkExtension,
                bounds.top + sidewalkExtension
            ),
            DecorationBounds(
                bounds.left - sidewalkExtension,
                bounds.bottom - sidewalkExtension,
                bounds.right + sidewalkExtension,
                bounds.bottom - curbExtension
            ),
            DecorationBounds(
                bounds.left - sidewalkExtension,
                bounds.bottom - sidewalkExtension,
                bounds.left - curbExtension,
                bounds.top + sidewalkExtension
            ),
            DecorationBounds(
                bounds.right + curbExtension,
                bounds.bottom - sidewalkExtension,
                bounds.right + sidewalkExtension,
                bounds.top + sidewalkExtension
            )
        )
    }

    fun exitRoadConnectors(level: LevelDefinition, layout: GameLayout): List<ExitRoadConnector> {
        val connectorLength = (
            layout.cellSize * ROAD_OFFSET_CELL_RATIO - loopBounds(layout).roadWidth / 2f
        ).coerceAtLeast(0f)
        return level.exits.map { exit ->
            val centerX: Float
            val centerY: Float
            when (exit.side) {
                ExitSide.TOP -> {
                    centerX = layout.boardLeft + (exit.position + 0.5f) * layout.cellSize
                    centerY = layout.boardTop + connectorLength / 2f
                }
                ExitSide.BOTTOM -> {
                    centerX = layout.boardLeft + (exit.position + 0.5f) * layout.cellSize
                    centerY = layout.boardBottom - connectorLength / 2f
                }
                ExitSide.LEFT -> {
                    centerX = layout.boardLeft - connectorLength / 2f
                    centerY = layout.boardTop - (exit.position + 0.5f) * layout.cellSize
                }
                ExitSide.RIGHT -> {
                    centerX = layout.boardRight + connectorLength / 2f
                    centerY = layout.boardTop - (exit.position + 0.5f) * layout.cellSize
                }
            }
            val halfRoadWidth = loopBounds(layout).roadWidth / 2f
            val bounds = when (exit.side) {
                ExitSide.TOP -> DecorationBounds(
                    centerX - halfRoadWidth,
                    layout.boardTop,
                    centerX + halfRoadWidth,
                    layout.boardTop + connectorLength
                )
                ExitSide.BOTTOM -> DecorationBounds(
                    centerX - halfRoadWidth,
                    layout.boardBottom - connectorLength,
                    centerX + halfRoadWidth,
                    layout.boardBottom
                )
                ExitSide.LEFT -> DecorationBounds(
                    layout.boardLeft - connectorLength,
                    centerY - halfRoadWidth,
                    layout.boardLeft,
                    centerY + halfRoadWidth
                )
                ExitSide.RIGHT -> DecorationBounds(
                    layout.boardRight,
                    centerY - halfRoadWidth,
                    layout.boardRight + connectorLength,
                    centerY + halfRoadWidth
                )
            }
            ExitRoadConnector(exit.side, bounds)
        }
    }

    fun create(level: LevelDefinition, layout: GameLayout): List<RoadTilePlacement> {
        val bounds = loopBounds(layout)
        val scale = bounds.tileScale
        val left = bounds.left
        val right = bounds.right
        val bottom = bounds.bottom
        val top = bounds.top
        val placements = mutableListOf<RoadTilePlacement>()

        placements += placement("roads/curves/road-corner-east-south-01.png", left, top, scale, 0)
        placements += placement("roads/curves/road-corner-west-south-01.png", right, top, scale, 0)
        placements += placement("roads/curves/road-corner-east-south-01.png", left, bottom, scale, 90)
        placements += placement("roads/curves/road-corner-east-south-01.png", right, bottom, scale, 180)

        val topLeft = placements[0]
        val topRight = placements[1]
        val bottomLeft = placements[2]
        val bottomRight = placements[3]
        val topLeftEast = topLeft.connectionPoint(RoadPort.EAST)
        val topRightWest = topRight.connectionPoint(RoadPort.WEST)
        appendHorizontal(
            placements,
            topLeftEast.first,
            topRightWest.first,
            topLeftEast.second,
            scale,
            topToBottom = false,
            straightCount = straightCount(
                topRightWest.first - topLeftEast.first,
                scale,
                horizontal = true
            )
        )
        val bottomLeftEast = bottomLeft.connectionPoint(RoadPort.EAST)
        val bottomRightWest = bottomRight.connectionPoint(RoadPort.WEST)
        appendHorizontal(
            placements,
            bottomLeftEast.first,
            bottomRightWest.first,
            bottomLeftEast.second,
            scale,
            topToBottom = true,
            straightCount = straightCount(
                bottomRightWest.first - bottomLeftEast.first,
                scale,
                horizontal = true
            )
        )
        val bottomLeftNorth = bottomLeft.connectionPoint(RoadPort.NORTH)
        val topLeftSouth = topLeft.connectionPoint(RoadPort.SOUTH)
        appendVertical(
            placements,
            bottomLeftNorth.second,
            topLeftSouth.second,
            bottomLeftNorth.first,
            scale,
            leftToRight = false,
            straightCount = straightCount(
                topLeftSouth.second - bottomLeftNorth.second,
                scale,
                horizontal = false
            )
        )
        val bottomRightNorth = bottomRight.connectionPoint(RoadPort.NORTH)
        val topRightSouth = topRight.connectionPoint(RoadPort.SOUTH)
        appendVertical(
            placements,
            bottomRightNorth.second,
            topRightSouth.second,
            bottomRightNorth.first,
            scale,
            leftToRight = true,
            straightCount = straightCount(
                topRightSouth.second - bottomRightNorth.second,
                scale,
                horizontal = false
            )
        )

        level.exits.forEach { exit ->
            val x: Float
            val y: Float
            val rotation: Int
            when (exit.side) {
                ExitSide.TOP -> {
                    x = layout.boardLeft + (exit.position + 0.5f) * layout.cellSize
                    y = layout.boardTop + layout.cellSize * ROAD_OFFSET_CELL_RATIO
                    rotation = 0
                }
                ExitSide.BOTTOM -> {
                    x = layout.boardLeft + (exit.position + 0.5f) * layout.cellSize
                    y = layout.boardBottom - layout.cellSize * ROAD_OFFSET_CELL_RATIO
                    rotation = 180
                }
                ExitSide.LEFT -> {
                    x = layout.boardLeft - layout.cellSize * ROAD_OFFSET_CELL_RATIO
                    y = layout.boardTop - (exit.position + 0.5f) * layout.cellSize
                    rotation = 270
                }
                ExitSide.RIGHT -> {
                    x = layout.boardRight + layout.cellSize * ROAD_OFFSET_CELL_RATIO
                    y = layout.boardTop - (exit.position + 0.5f) * layout.cellSize
                    rotation = 90
                }
            }

            placements += placement(
                "roads/intersections/four-way-crosswalk.png",
                x,
                y,
                scale,
                rotation
            )
        }

        return placements
    }

    private fun appendHorizontal(
        placements: MutableList<RoadTilePlacement>,
        startX: Float,
        endX: Float,
        y: Float,
        scale: Float,
        topToBottom: Boolean,
        straightCount: Int
    ) {
        val arrowRotation = if (topToBottom) 90 else 270
        val segments = buildList {
            repeat(straightCount) {
                add("roads/straight/road-horizontal.png" to 0)
            }
            add("roads/markings/crosswalk-road-horizontal.png" to 0)
            add("roads/arrows/arrow-up.png" to arrowRotation)
        }
        appendChain(placements, segments, startX, endX, y, horizontal = true)
    }

    private fun appendVertical(
        placements: MutableList<RoadTilePlacement>,
        startY: Float,
        endY: Float,
        x: Float,
        scale: Float,
        leftToRight: Boolean,
        straightCount: Int
    ) {
        val arrowPath = if (leftToRight) {
            "roads/arrows/arrow-down.png"
        } else {
            "roads/arrows/arrow-up.png"
        }
        val segments = buildList {
            repeat(straightCount) {
                add("roads/straight/road-vertical.png" to 0)
            }
            add("roads/markings/crosswalk-road-vertical.png" to 0)
            add(arrowPath to 0)
        }
        appendChain(placements, segments, startY, endY, x, horizontal = false)
    }

    private fun appendChain(
        placements: MutableList<RoadTilePlacement>,
        segments: List<Pair<String, Int>>,
        start: Float,
        end: Float,
        fixed: Float,
        horizontal: Boolean
    ) {
        val sourceLengths = segments.map { (path, rotation) ->
            val definition = RoadTileCatalog.definition(path)
            val sourceLength = if (horizontal) {
                if (rotation % 180 == 0) definition.width else definition.height
            } else {
                if (rotation % 180 == 0) definition.height else definition.width
            }
            sourceLength - definition.connectionInsetPixels * 2f
        }
        val chainScale = (end - start) / sourceLengths.sum()
        var cursor = start
        segments.forEachIndexed { index, (path, rotation) ->
            val length = sourceLengths[index] * chainScale
            val center = cursor + length / 2f
            placements += if (horizontal) {
                placement(path, center, fixed, chainScale, rotation)
            } else {
                placement(path, fixed, center, chainScale, rotation)
            }
            cursor += length
        }
    }

    private fun straightCount(span: Float, scale: Float, horizontal: Boolean): Int {
        val straight = RoadTileCatalog.definition(
            if (horizontal) "roads/straight/road-horizontal.png" else "roads/straight/road-vertical.png"
        )
        val crosswalk = RoadTileCatalog.definition(
            if (horizontal) "roads/markings/crosswalk-road-horizontal.png"
            else "roads/markings/crosswalk-road-vertical.png"
        )
        val arrow = RoadTileCatalog.definition("roads/arrows/arrow-up.png")
        val straightLength = (if (horizontal) straight.width else straight.height) -
            straight.connectionInsetPixels * 2f
        val crosswalkLength = (if (horizontal) crosswalk.width else crosswalk.height) -
            crosswalk.connectionInsetPixels * 2f
        val arrowLength = arrow.height - arrow.connectionInsetPixels * 2f
        val idealCount = (span / scale - crosswalkLength - arrowLength) / straightLength
        val lower = kotlin.math.floor(idealCount).toInt().coerceAtLeast(1)
        return (lower..lower + 1).minBy { count ->
            val sourceLength = count * straightLength + crosswalkLength + arrowLength
            kotlin.math.abs(span / sourceLength - scale)
        }
    }

    private fun placement(
        path: String,
        centerX: Float,
        centerY: Float,
        scale: Float,
        rotationDegrees: Int
    ) = RoadTilePlacement(path, centerX, centerY, scale, rotationDegrees)
}
