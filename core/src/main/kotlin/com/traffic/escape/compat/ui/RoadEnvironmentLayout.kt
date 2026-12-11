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
    val tileScale: Float
)

object RoadEnvironmentLayout {
    private const val ROAD_OFFSET_CELL_RATIO = 0.42f
    private const val HORIZONTAL_STRAIGHT_COUNT = 8
    private const val VERTICAL_STRAIGHT_COUNT = 10
    private const val CONNECTION_OVERLAP_PIXELS = 6f
    private const val TARGET_JOIN_OVERLAP_PIXELS = 2f
    private const val VERTICAL_SEGMENT_COUNT = VERTICAL_STRAIGHT_COUNT + 2
    private const val VERTICAL_ROUTE_SPAN_UNITS =
        (172f / 2f - 6f) + (177f / 2f - 6f) +
            VERTICAL_STRAIGHT_COUNT * (173f - 12f) + (145f - 12f) + (108f - 12f)
    private const val ROAD_SPAN_UNITS =
        VERTICAL_ROUTE_SPAN_UNITS -
            ((VERTICAL_SEGMENT_COUNT - 1) * TARGET_JOIN_OVERLAP_PIXELS + 2f * CONNECTION_OVERLAP_PIXELS)

    fun loopBounds(layout: GameLayout): RoadLoopBounds {
        val offset = layout.cellSize * ROAD_OFFSET_CELL_RATIO
        val span = layout.boardSize + offset * 2f
        val scale = span / ROAD_SPAN_UNITS
        val centerX = layout.boardLeft + layout.boardSize / 2f
        val centerY = layout.boardBottom + layout.boardSize / 2f
        val corner = RoadTileCatalog.definition("roads/curves/road-corner-east-south-01.png")
        val inset = corner.connectionInsetPixels
        return RoadLoopBounds(
            left = centerX - span / 2f,
            right = centerX + span / 2f,
            bottom = centerY - span / 2f,
            top = centerY + span / 2f,
            cornerRadiusX = (corner.width / 2f - inset) * scale,
            cornerRadiusY = (corner.height / 2f - inset) * scale,
            tileScale = scale
        )
    }

    fun create(level: LevelDefinition, layout: GameLayout): List<RoadTilePlacement> {
        val cell = layout.cellSize
        val offset = cell * ROAD_OFFSET_CELL_RATIO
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
            topToBottom = false
        )
        val bottomLeftEast = bottomLeft.connectionPoint(RoadPort.EAST)
        val bottomRightWest = bottomRight.connectionPoint(RoadPort.WEST)
        appendHorizontal(
            placements,
            bottomLeftEast.first,
            bottomRightWest.first,
            bottomLeftEast.second,
            scale,
            topToBottom = true
        )
        val bottomLeftNorth = bottomLeft.connectionPoint(RoadPort.NORTH)
        val topLeftSouth = topLeft.connectionPoint(RoadPort.SOUTH)
        appendVertical(
            placements,
            bottomLeftNorth.second,
            topLeftSouth.second,
            bottomLeftNorth.first,
            scale,
            leftToRight = false
        )
        val bottomRightNorth = bottomRight.connectionPoint(RoadPort.NORTH)
        val topRightSouth = topRight.connectionPoint(RoadPort.SOUTH)
        appendVertical(
            placements,
            bottomRightNorth.second,
            topRightSouth.second,
            bottomRightNorth.first,
            scale,
            leftToRight = true
        )

        level.exits.forEach { exit ->
            val boardCell = cell
            val x: Float
            val y: Float
            val rotation: Int
            val arrowPath: String
            val arrowRotation: Int
            val junctionPort: RoadPort
            val arrowPort: RoadPort
            val outwardX: Float
            val outwardY: Float
            when (exit.side) {
                ExitSide.TOP -> {
                    x = layout.boardLeft + (exit.position + 0.5f) * boardCell
                    y = layout.boardBottom + layout.boardSize + offset
                    rotation = 0
                    arrowPath = "roads/arrows/arrow-up.png"
                    arrowRotation = 0
                    junctionPort = RoadPort.NORTH
                    arrowPort = RoadPort.SOUTH
                    outwardX = 0f
                    outwardY = 1f
                }
                ExitSide.BOTTOM -> {
                    x = layout.boardLeft + (exit.position + 0.5f) * boardCell
                    y = layout.boardBottom - offset
                    rotation = 180
                    arrowPath = "roads/arrows/arrow-down.png"
                    arrowRotation = 0
                    junctionPort = RoadPort.SOUTH
                    arrowPort = RoadPort.NORTH
                    outwardX = 0f
                    outwardY = -1f
                }
                ExitSide.LEFT -> {
                    x = layout.boardLeft - offset
                    y = layout.boardBottom + layout.boardSize - (exit.position + 0.5f) * boardCell
                    rotation = 270
                    arrowPath = "roads/arrows/arrow-up.png"
                    arrowRotation = 90
                    junctionPort = RoadPort.WEST
                    arrowPort = RoadPort.EAST
                    outwardX = -1f
                    outwardY = 0f
                }
                ExitSide.RIGHT -> {
                    x = layout.boardLeft + layout.boardSize + offset
                    y = layout.boardBottom + layout.boardSize - (exit.position + 0.5f) * boardCell
                    rotation = 90
                    arrowPath = "roads/arrows/arrow-up.png"
                    arrowRotation = 270
                    junctionPort = RoadPort.EAST
                    arrowPort = RoadPort.WEST
                    outwardX = 1f
                    outwardY = 0f
                }
            }

            val junction = placement(
                "roads/intersections/four-way-crosswalk.png",
                x,
                y,
                scale,
                rotation
            )
            placements += junction
            val junctionPoint = junction.connectionPoint(junctionPort)
            val arrowTemplate = placement(arrowPath, 0f, 0f, scale, arrowRotation)
            val arrowOffset = arrowTemplate.connectionPoint(arrowPort)
            val overlap = CONNECTION_OVERLAP_PIXELS * scale
            placements += arrowTemplate.copy(
                centerX = junctionPoint.first - arrowOffset.first - outwardX * overlap,
                centerY = junctionPoint.second - arrowOffset.second - outwardY * overlap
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
        topToBottom: Boolean
    ) {
        val arrowRotation = if (topToBottom) 90 else 270
        val segments = buildList {
            repeat(HORIZONTAL_STRAIGHT_COUNT) {
                add("roads/straight/road-horizontal.png" to 0)
            }
            add("roads/markings/crosswalk-road-horizontal.png" to 0)
            add("roads/arrows/arrow-up.png" to arrowRotation)
        }
        appendChain(placements, segments, startX, endX, y, scale, horizontal = true)
    }

    private fun appendVertical(
        placements: MutableList<RoadTilePlacement>,
        startY: Float,
        endY: Float,
        x: Float,
        scale: Float,
        leftToRight: Boolean
    ) {
        val arrowPath = if (leftToRight) {
            "roads/arrows/arrow-down.png"
        } else {
            "roads/arrows/arrow-up.png"
        }
        val segments = buildList {
            repeat(VERTICAL_STRAIGHT_COUNT) {
                add("roads/straight/road-vertical.png" to 0)
            }
            add("roads/markings/crosswalk-road-vertical.png" to 0)
            add(arrowPath to 0)
        }
        appendChain(placements, segments, startY, endY, x, scale, horizontal = false)
    }

    private fun appendChain(
        placements: MutableList<RoadTilePlacement>,
        segments: List<Pair<String, Int>>,
        start: Float,
        end: Float,
        fixed: Float,
        scale: Float,
        horizontal: Boolean
    ) {
        val lengths = segments.map { (path, rotation) ->
            val definition = RoadTileCatalog.definition(path)
            val sourceLength = if (horizontal) {
                if (rotation % 180 == 0) definition.width else definition.height
            } else {
                if (rotation % 180 == 0) definition.height else definition.width
            }
            (sourceLength - definition.connectionInsetPixels * 2f) * scale
        }
        val overlap = CONNECTION_OVERLAP_PIXELS * scale
        val spacing = if (segments.size > 1) {
            (
                end - start - lengths.sum() +
                    (segments.size - 3) * overlap
                ) / (segments.size - 1)
        } else {
            0f
        }
        var cursor = start - overlap
        segments.forEachIndexed { index, (path, rotation) ->
            val length = lengths[index]
            val center = cursor + length / 2f
            placements += if (horizontal) {
                placement(path, center, fixed, scale, rotation)
            } else {
                placement(path, fixed, center, scale, rotation)
            }
            cursor += length + spacing - overlap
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
