package com.traffic.escape.compat

import com.badlogic.gdx.files.FileHandle
import com.traffic.escape.compat.data.LevelRepository
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.solver.BfsSolver
import com.traffic.escape.compat.solver.SolverResult
import com.traffic.escape.compat.ui.DecorationBounds
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.ui.ParkingBoardGeometry
import com.traffic.escape.compat.ui.PedestrianLayout
import com.traffic.escape.compat.ui.RoadDepartureLayout
import com.traffic.escape.compat.ui.WorldProjection
import com.traffic.escape.compat.ui.CityDecorationLayout
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ParkingBoardGeometryTest {
    @Test
    fun `perimeter curbs leave every parking exit opening clear`() {
        val level = packagedLevel()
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
            val curbOverlapsExit = segments.any { segment ->
                segment.side == exit.side &&
                    segment.start < openingEnd && segment.end > openingStart
            }
            assertTrue(!curbOverlapsExit, "The $exit parking opening must not have a curb.")
        }
    }

    @Test
    fun `each parking access has its own apron`() {
        val level = packagedLevel()
        val layout = GameLayout.create(720f, 1600f, level.board)
        val aprons = ParkingBoardGeometry.accessAprons(level, layout)

        assertEquals(level.parkingAccesses.distinct().size, aprons.size)
        assertEquals(level.parkingAccesses.distinct().toSet(), aprons.map { it.exit }.toSet())
        aprons.forEach { apron ->
            val access = RoadDepartureLayout.create(level, layout)
                .first { it.exit == apron.exit }
                .parkingAccessPoint
            assertTrue(access.first in apron.bounds.left..apron.bounds.right)
            assertTrue(access.second in apron.bounds.bottom..apron.bounds.top)
        }
    }

    @Test
    fun `level one has one perimeter walker covering three openings per side`() {
        val level = packagedLevel()
        val layout = GameLayout.create(720f, 1600f, level.board)
        val crossings = PedestrianLayout.crossingMarkings(level, layout)
        val routes = PedestrianLayout.create(
            level,
            layout,
            GameUiLayout.create(layout, 1f),
            CityDecorationLayout.create(level, layout)
        )

        assertEquals(12, crossings.size)
        assertEquals(ExitSide.entries.associateWith { 3 }, crossings.groupingBy { it.exit.side }.eachCount())
        assertEquals(4, routes.size)
        assertEquals(
            ExitSide.entries.toSet(),
            routes.map { route -> route.crossingExits.map { it.side }.distinct().single() }.toSet()
        )
        assertEquals(crossings.map { it.exit }.toSet(), routes.flatMap { it.crossingExits }.toSet())
        assertTrue(routes.all { it.crossingExits.size == 3 && it.loops })
        val boardBounds = ParkingBoardGeometry.surfaceBounds(layout)
        assertTrue(routes.none { it.bounds.intersects(boardBounds) })
    }

    @Test
    fun `board depth faces and top surface remain inside portrait framing`() {
        val level = packagedLevel()
        listOf(400f to 800f, 720f to 1600f).forEach { (width, height) ->
            val layout = GameLayout.create(width, height, level.board)
            val safeViewport = WorldProjection.safeViewport(width, height)
            val projection = WorldProjection.fit(
                WorldProjection.sceneBounds(layout),
                safeViewport
            )
            val boardBounds = projection.project(ParkingBoardGeometry.surfaceBounds(layout))

            assertTrue(boardBounds.left >= safeViewport.left - 0.01f)
            assertTrue(boardBounds.bottom >= safeViewport.bottom - 0.01f)
            assertTrue(boardBounds.right <= safeViewport.right + 0.01f)
            assertTrue(boardBounds.top <= safeViewport.top + 0.01f)
            ParkingBoardGeometry.depthFaces(level, layout).forEach { face ->
                val projectedFace = face.projectedBounds(projection)
                assertTrue(projectedFace.left >= safeViewport.left - 0.01f)
                assertTrue(projectedFace.bottom >= safeViewport.bottom - 0.01f)
                assertTrue(projectedFace.right <= safeViewport.right + 0.01f)
                assertTrue(projectedFace.top <= safeViewport.top + 0.01f)
            }
        }
    }

    @Test
    fun `every opening has an apron while every car route remains available`() {
        val level = packagedLevel()
        val layout = GameLayout.create(720f, 1600f, level.board)
        val aprons = ParkingBoardGeometry.accessAprons(level, layout).associateBy { it.exit }
        val depthFaces = ParkingBoardGeometry.depthFaces(level, layout)
        val routes = RoadDepartureLayout.create(level, layout).associateBy { it.exit }
        val roadMetrics = com.traffic.escape.compat.ui.RoadEnvironmentLayout.roadMetrics(layout)
        val roadSurfaceWidth = roadMetrics.roadWidth + roadMetrics.curbWidth * 2f

        assertEquals(level.parkingAccesses.distinct().size, aprons.size)
        level.parkingAccesses.forEach { exit ->
            val route = requireNotNull(routes[exit])
            val accessX = route.parkingAccessPoint.first
            val accessY = route.parkingAccessPoint.second
            assertEquals(accessX, route.centerline.first().x, 0.01f)
            assertEquals(accessY, route.centerline.first().y, 0.01f)
            assertTrue(route.centerline.size > 2, "Car exit $exit must retain its departure path.")
            val apron = requireNotNull(aprons[exit])
            assertTrue(accessX in apron.bounds.left..apron.bounds.right)
            assertTrue(accessY in apron.bounds.bottom..apron.bounds.top)
            when (exit.side) {
                ExitSide.LEFT, ExitSide.RIGHT ->
                    assertEquals(roadSurfaceWidth, apron.bounds.height, 0.01f)
                ExitSide.TOP, ExitSide.BOTTOM ->
                    assertEquals(roadSurfaceWidth, apron.bounds.width, 0.01f)
            }
            val openingStart: Float
            val openingEnd: Float
            when (exit.side) {
                ExitSide.LEFT, ExitSide.RIGHT -> {
                    openingStart = layout.boardTop - (exit.position + 1) * layout.cellSize
                    openingEnd = layout.boardTop - exit.position * layout.cellSize
                }
                ExitSide.TOP, ExitSide.BOTTOM -> {
                    openingStart = layout.boardLeft + exit.position * layout.cellSize
                    openingEnd = layout.boardLeft + (exit.position + 1) * layout.cellSize
                }
            }
            assertTrue(
                depthFaces.none { face ->
                    if (face.side != exit.side) return@none false
                    val faceStart = if (exit.side == ExitSide.RIGHT || exit.side == ExitSide.LEFT) {
                        face.start.y
                    } else {
                        face.start.x
                    }
                    val faceEnd = if (exit.side == ExitSide.RIGHT || exit.side == ExitSide.LEFT) {
                        face.end.y
                    } else {
                        face.end.x
                    }
                    minOf(faceStart, faceEnd) < openingEnd &&
                        maxOf(faceStart, faceEnd) > openingStart
                },
                "The $exit opening must remain free of raised side faces."
            )
        }
    }

    @Test
    fun `surface rendering geometry preserves logical cells and the level solver solution`() {
        val level = packagedLevel()
        val layout = GameLayout.create(720f, 1600f, level.board)
        val logicalPosition = Position(row = 5, column = 3)
        val logicalCenter = layout.cellCenter(logicalPosition)

        assertEquals(
            DecorationBounds(
                layout.boardLeft,
                layout.boardBottom,
                layout.boardRight,
                layout.boardTop
            ),
            ParkingBoardGeometry.surfaceBounds(layout)
        )
        ParkingBoardGeometry.depthFaces(level, layout)
        ParkingBoardGeometry.accessAprons(level, layout)
        assertEquals(logicalPosition, layout.boardPositionAt(logicalCenter.x, logicalCenter.y))

        val solved = assertIs<SolverResult.Solved>(BfsSolver().solve(level))
        assertEquals(level.optimalMoveCount, solved.solution.size)
    }

    private fun packagedLevel() =
        requireNotNull(javaClass.classLoader.getResource("level-1.json")) {
            "Packaged level source files must be available to core tests."
        }.let { source ->
            LevelRepository()
                .loadAll(FileHandle(File(source.toURI()).parentFile))
                .single { it.id == "level-1" }
        }
}
