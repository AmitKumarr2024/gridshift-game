package com.traffic.escape.compat

import com.badlogic.gdx.files.FileHandle
import com.traffic.escape.compat.data.LevelRepository
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.ParkingBoardGeometry
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ParkingBoardGeometryTest {
    @Test
    fun `perimeter curbs stay in bounds and leave every exit lane open`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json")) {
            "Packaged level source files must be available to core tests."
        }
        val level = LevelRepository()
            .loadAll(FileHandle(File(source.toURI()).parentFile))
            .single { it.id == "level-1" }
        val layout = GameLayout.create(400f, 800f, level.board)
        val segments = ParkingBoardGeometry.curbSegments(level, layout)

        assertEquals(12, level.board.rows)
        assertEquals(8, level.board.columns)
        assertTrue(segments.isNotEmpty())
        segments.forEach { segment ->
            val (edgeStart, edgeEnd) = when (segment.side) {
                ExitSide.LEFT, ExitSide.RIGHT -> layout.boardBottom to layout.boardTop
                ExitSide.TOP, ExitSide.BOTTOM -> layout.boardLeft to layout.boardRight
            }
            assertTrue(segment.start >= edgeStart)
            assertTrue(segment.end <= edgeEnd)
            assertTrue(segment.start < segment.end)
        }
        level.exits.forEach { exit ->
            val (openingStart, openingEnd) = when (exit.side) {
                ExitSide.LEFT, ExitSide.RIGHT ->
                    layout.boardTop - (exit.position + 1) * layout.cellSize to
                        layout.boardTop - exit.position * layout.cellSize
                ExitSide.TOP, ExitSide.BOTTOM ->
                    layout.boardLeft + exit.position * layout.cellSize to
                        layout.boardLeft + (exit.position + 1) * layout.cellSize
            }
            assertTrue(
                segments.none { segment ->
                    segment.side == exit.side &&
                        segment.start < openingEnd && segment.end > openingStart
                },
                "The ${exit.side} curb must leave exit ${exit.position} unobstructed."
            )
        }
    }
}
