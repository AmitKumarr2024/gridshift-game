package com.traffic.escape.compat.ui

import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import kotlin.math.abs

data class ParkingCurbSegment(
    val id: String,
    val side: ExitSide,
    val start: Float,
    val end: Float
)

data class BoardDepthFace(
    val side: ExitSide,
    val start: WorldPoint,
    val end: WorldPoint,
    val offsetX: Float,
    val offsetY: Float
) {
    fun projectedBounds(projection: WorldProjection): DecorationBounds {
        val first = projection.project(start.x, start.y)
        val second = projection.project(end.x, end.y)
        val third = projection.project(end.x + offsetX, end.y + offsetY)
        val fourth = projection.project(start.x + offsetX, start.y + offsetY)
        return DecorationBounds(
            minOf(first.x, second.x, third.x, fourth.x),
            minOf(first.y, second.y, third.y, fourth.y),
            maxOf(first.x, second.x, third.x, fourth.x),
            maxOf(first.y, second.y, third.y, fourth.y)
        )
    }
}

data class BoardAccessApron(
    val exit: Exit,
    val bounds: DecorationBounds
)

object ParkingBoardGeometry {
    fun surfaceBounds(layout: GameLayout): DecorationBounds = DecorationBounds(
        layout.boardLeft,
        layout.boardBottom,
        layout.boardRight,
        layout.boardTop
    )

    fun curbSegments(level: LevelDefinition, layout: GameLayout): List<ParkingCurbSegment> =
        ExitSide.entries.flatMap { side ->
            val edgeStart: Float
            val edgeEnd: Float
            when (side) {
                ExitSide.LEFT, ExitSide.RIGHT -> {
                    edgeStart = layout.boardBottom
                    edgeEnd = layout.boardTop
                }
                ExitSide.TOP, ExitSide.BOTTOM -> {
                    edgeStart = layout.boardLeft
                    edgeEnd = layout.boardRight
                }
            }

            val openings = level.exits.asSequence()
                .filter { it.side == side }
                .map { exit ->
                    when (side) {
                        ExitSide.LEFT, ExitSide.RIGHT ->
                            layout.boardTop - (exit.position + 1) * layout.cellSize to
                                layout.boardTop - exit.position * layout.cellSize
                        ExitSide.TOP, ExitSide.BOTTOM ->
                            layout.boardLeft + exit.position * layout.cellSize to
                                layout.boardLeft + (exit.position + 1) * layout.cellSize
                    }
                }
                .sortedBy { it.first }
                .toList()

            val segments = mutableListOf<ParkingCurbSegment>()
            var cursor = edgeStart
            openings.forEach { (openingStart, openingEnd) ->
                val boundedStart = openingStart.coerceIn(edgeStart, edgeEnd)
                val boundedEnd = openingEnd.coerceIn(edgeStart, edgeEnd)
                if (boundedStart > cursor) {
                    segments += ParkingCurbSegment(
                        id = "${side.name.lowercase()}-${segments.size}",
                        side = side,
                        start = cursor,
                        end = boundedStart
                    )
                }
                cursor = maxOf(cursor, boundedEnd)
            }
            if (cursor < edgeEnd) {
                segments += ParkingCurbSegment(
                    id = "${side.name.lowercase()}-${segments.size}",
                    side = side,
                    start = cursor,
                    end = edgeEnd
                )
            }
            segments
        }

    fun depthFaces(level: LevelDefinition, layout: GameLayout): List<BoardDepthFace> {
        val depthX = layout.cellSize * BOARD_DEPTH_X_CELL_RATIO
        val depthY = -layout.cellSize * BOARD_DEPTH_Y_CELL_RATIO
        return curbSegments(level, layout).mapNotNull { segment ->
            when (segment.side) {
                ExitSide.BOTTOM -> BoardDepthFace(
                    side = segment.side,
                    start = WorldPoint(segment.start, layout.boardBottom),
                    end = WorldPoint(segment.end, layout.boardBottom),
                    offsetX = depthX,
                    offsetY = depthY
                )
                ExitSide.RIGHT -> BoardDepthFace(
                    side = segment.side,
                    start = WorldPoint(layout.boardRight, segment.start),
                    end = WorldPoint(layout.boardRight, segment.end),
                    offsetX = depthX,
                    offsetY = depthY
                )
                ExitSide.LEFT, ExitSide.TOP -> null
            }
        }
    }

    fun accessAprons(level: LevelDefinition, layout: GameLayout): List<BoardAccessApron> {
        val roadMetrics = RoadEnvironmentLayout.roadMetrics(layout)
        val halfRoadSurfaceWidth = roadMetrics.roadWidth / 2f + roadMetrics.curbWidth
        val apronDepth = layout.cellSize * ACCESS_APRON_DEPTH_CELL_RATIO
        return level.parkingAccesses.distinct().map { exit ->
            val bounds = when (exit.side) {
                ExitSide.LEFT, ExitSide.RIGHT -> {
                    val centerY = layout.boardTop - (exit.position + 0.5f) * layout.cellSize
                    if (exit.side == ExitSide.LEFT) {
                        DecorationBounds(
                            layout.boardLeft,
                            centerY - halfRoadSurfaceWidth,
                            layout.boardLeft + apronDepth,
                            centerY + halfRoadSurfaceWidth
                        )
                    } else {
                        DecorationBounds(
                            layout.boardRight - apronDepth,
                            centerY - halfRoadSurfaceWidth,
                            layout.boardRight,
                            centerY + halfRoadSurfaceWidth
                        )
                    }
                }
                ExitSide.TOP, ExitSide.BOTTOM -> {
                    val centerX = layout.boardLeft + (exit.position + 0.5f) * layout.cellSize
                    if (exit.side == ExitSide.TOP) {
                        DecorationBounds(
                            centerX - halfRoadSurfaceWidth,
                            layout.boardTop - apronDepth,
                            centerX + halfRoadSurfaceWidth,
                            layout.boardTop
                        )
                    } else {
                        DecorationBounds(
                            centerX - halfRoadSurfaceWidth,
                            layout.boardBottom,
                            centerX + halfRoadSurfaceWidth,
                            layout.boardBottom + apronDepth
                        )
                    }
                }
            }
            BoardAccessApron(exit, bounds)
        }
    }

    fun curbSegmentId(
        level: LevelDefinition,
        layout: GameLayout,
        side: ExitSide,
        alongEdgePosition: Float
    ): String? {
        val segments = curbSegments(level, layout).filter { it.side == side }
        return segments.minByOrNull { segment ->
            when {
                alongEdgePosition < segment.start -> segment.start - alongEdgePosition
                alongEdgePosition > segment.end -> alongEdgePosition - segment.end
                else -> 0f
            }
        }
            ?.id
    }

    private const val BOARD_DEPTH_X_CELL_RATIO = 0.035f
    private const val BOARD_DEPTH_Y_CELL_RATIO = 0.14f
    private const val ACCESS_APRON_DEPTH_CELL_RATIO = 0.36f
}
