package com.traffic.escape.compat.ui

import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition

data class ParkingCurbSegment(
    val side: ExitSide,
    val start: Float,
    val end: Float
)

object ParkingBoardGeometry {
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
                if (boundedStart > cursor) segments += ParkingCurbSegment(side, cursor, boundedStart)
                cursor = maxOf(cursor, boundedEnd)
            }
            if (cursor < edgeEnd) segments += ParkingCurbSegment(side, cursor, edgeEnd)
            segments
        }
}
