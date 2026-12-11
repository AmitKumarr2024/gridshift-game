package com.traffic.escape.compat

import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import com.traffic.escape.compat.ui.RoadPort
import com.traffic.escape.compat.ui.RoadTileCatalog
import com.traffic.escape.compat.ui.RoadTilePlacement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RoadEnvironmentLayoutTest {
    @Test
    fun `catalog includes each road asset and declared connections`() {
        assertEquals(34, RoadTileCatalog.tiles.size)
        assertEquals(34, RoadTileCatalog.assetPaths.distinct().size)
        assertTrue(RoadTileCatalog.tiles.all { it.connectionInsetPixels == 6f })
        assertEquals(
            setOf(RoadPort.EAST, RoadPort.SOUTH, RoadPort.WEST),
            RoadTileCatalog.rotatedConnections("roads/intersections/t-junction-south-01.png", 0)
        )
        assertEquals(
            setOf(RoadPort.NORTH, RoadPort.EAST, RoadPort.SOUTH),
            RoadTileCatalog.rotatedConnections("roads/intersections/t-junction-south-01.png", 90)
        )
    }

    @Test
    fun `road loop connections meet at corners and straight tile boundaries`() {
        val layout = GameLayout.create(400f, 800f, BoardSize(12, 8))
        val placements = RoadEnvironmentLayout.create(level(BoardSize(12, 8)), layout)
        val topY = layout.boardTop + layout.cellSize * 0.42f
        val topChain = placements
            .filter {
                kotlin.math.abs(it.centerY - topY) < 0.01f &&
                    RoadPort.EAST in RoadTileCatalog.rotatedConnections(it.path, it.rotationDegrees) &&
                    RoadPort.WEST in RoadTileCatalog.rotatedConnections(it.path, it.rotationDegrees)
            }
            .sortedBy { it.centerX }
        topChain.zipWithNext().forEach { (first, second) ->
            assertConnected(first, RoadPort.EAST, second, RoadPort.WEST)
        }
        val bottomY = layout.boardBottom - layout.cellSize * 0.42f
        val bottomChain = placements
            .filter {
                kotlin.math.abs(it.centerY - bottomY) < 0.01f &&
                    RoadPort.EAST in RoadTileCatalog.rotatedConnections(it.path, it.rotationDegrees) &&
                    RoadPort.WEST in RoadTileCatalog.rotatedConnections(it.path, it.rotationDegrees)
            }
            .sortedBy { it.centerX }
        bottomChain.zipWithNext().forEach { (first, second) ->
            assertConnected(first, RoadPort.EAST, second, RoadPort.WEST)
        }

        val leftX = layout.boardLeft - layout.cellSize * 0.42f
        val leftChain = placements
            .filter {
                kotlin.math.abs(it.centerX - leftX) < 0.01f &&
                    RoadPort.NORTH in RoadTileCatalog.rotatedConnections(it.path, it.rotationDegrees) &&
                    RoadPort.SOUTH in RoadTileCatalog.rotatedConnections(it.path, it.rotationDegrees)
            }
            .sortedBy { it.centerY }
        leftChain.zipWithNext().forEach { (first, second) ->
            assertConnected(first, RoadPort.NORTH, second, RoadPort.SOUTH)
        }

        val rightX = layout.boardRight + layout.cellSize * 0.42f
        val rightChain = placements
            .filter {
                kotlin.math.abs(it.centerX - rightX) < 0.01f &&
                    RoadPort.NORTH in RoadTileCatalog.rotatedConnections(it.path, it.rotationDegrees) &&
                    RoadPort.SOUTH in RoadTileCatalog.rotatedConnections(it.path, it.rotationDegrees)
            }
            .sortedBy { it.centerY }
        rightChain.zipWithNext().forEach { (first, second) ->
            assertConnected(first, RoadPort.NORTH, second, RoadPort.SOUTH)
        }
    }

    @Test
    fun `all exit directions receive a connected junction and arrow within screen bounds`() {
        val exits = ExitSide.entries.mapIndexed { index, side -> Exit(side, index) }
        listOf(
            400f to 800f,
            800f to 400f
        ).forEach { (width, height) ->
            listOf(BoardSize(6, 6), BoardSize(8, 8), BoardSize(12, 12), BoardSize(12, 8)).forEach { board ->
                val layout = GameLayout.create(width, height, board)
                val placements = RoadEnvironmentLayout.create(
                    level(board, exits),
                    layout
                )
                val junctions = placements.filter {
                    it.path == "roads/intersections/four-way-crosswalk.png"
                }
                assertEquals(4, junctions.size)
                val arrows = placements.filter { it.path.startsWith("roads/arrows/") }
                assertEquals(8, arrows.size)
                exits.forEach { exit ->
                    val junction = junctions.minBy { tile ->
                        val (exitX, exitY) = exitCenter(layout, exit.side, exit.position)
                        kotlin.math.abs(tile.centerX - exitX) + kotlin.math.abs(tile.centerY - exitY)
                    }
                    val junctionPort: RoadPort
                    val arrowPath: String
                    val arrowRotation: Int
                    val arrowPort: RoadPort
                    when (exit.side) {
                        ExitSide.TOP -> {
                            junctionPort = RoadPort.SOUTH
                            arrowPath = "roads/arrows/arrow-up.png"
                            arrowRotation = 0
                            arrowPort = RoadPort.NORTH
                        }
                        ExitSide.BOTTOM -> {
                            junctionPort = RoadPort.NORTH
                            arrowPath = "roads/arrows/arrow-down.png"
                            arrowRotation = 0
                            arrowPort = RoadPort.SOUTH
                        }
                        ExitSide.LEFT -> {
                            junctionPort = RoadPort.EAST
                            arrowPath = "roads/arrows/arrow-up.png"
                            arrowRotation = 90
                            arrowPort = RoadPort.WEST
                        }
                        ExitSide.RIGHT -> {
                            junctionPort = RoadPort.WEST
                            arrowPath = "roads/arrows/arrow-up.png"
                            arrowRotation = 270
                            arrowPort = RoadPort.EAST
                        }
                    }
                    val arrow = arrows
                        .filter { it.path == arrowPath && it.rotationDegrees == arrowRotation }
                        .minBy { tile ->
                            val (junctionX, junctionY) = junction.connectionPoint(junctionPort)
                            val (arrowX, arrowY) = tile.connectionPoint(arrowPort)
                            kotlin.math.abs(tile.centerX - junctionX) +
                                kotlin.math.abs(tile.centerY - junctionY) +
                                kotlin.math.abs(arrowX - junctionX) +
                                kotlin.math.abs(arrowY - junctionY)
                        }
                    assertTrue(
                        junctionPort in RoadTileCatalog.rotatedConnections(
                            junction.path,
                            junction.rotationDegrees
                        )
                    )
                    assertTrue(
                        arrowPort in RoadTileCatalog.rotatedConnections(
                            arrow.path,
                            arrow.rotationDegrees
                        )
                    )
                    assertConnected(junction, junctionPort, arrow, arrowPort)
                }
                assertTrue(
                    placements.all {
                        it.centerX - it.width / 2f >= 0f &&
                            it.centerX + it.width / 2f <= width &&
                            it.centerY - it.height / 2f >= 0f &&
                            it.centerY + it.height / 2f <= height
                    },
                    "Road tiles must remain on-screen for ${width}x$height and ${board.columns}x${board.rows}."
                )
            }
        }
    }

    private fun assertConnected(
        first: RoadTilePlacement,
        firstPort: RoadPort,
        second: RoadTilePlacement,
        secondPort: RoadPort
    ) {
        val firstPoint = first.connectionPoint(firstPort)
        val secondPoint = second.connectionPoint(secondPort)
        val deltaX = secondPoint.first - firstPoint.first
        val deltaY = secondPoint.second - firstPoint.second
        val (outwardX, outwardY) = when (firstPort) {
            RoadPort.NORTH -> 0f to 1f
            RoadPort.EAST -> 1f to 0f
            RoadPort.SOUTH -> 0f to -1f
            RoadPort.WEST -> -1f to 0f
        }
        val overlap = -(deltaX * outwardX + deltaY * outwardY)
        val crossAxisDistance = kotlin.math.abs(deltaX * outwardY - deltaY * outwardX)
        assertTrue(crossAxisDistance < 0.25f, "Connection ports must share the same axis.")
        assertTrue(overlap >= -0.01f, "Connected artwork must not leave a gap.")
        assertTrue(
            overlap <= maxOf(first.scale, second.scale) * first.definition.connectionInsetPixels + 0.25f,
            "Connection overlap must remain within the transparent edge padding."
        )
    }

    private fun exitCenter(layout: GameLayout, side: ExitSide, position: Int): Pair<Float, Float> =
        when (side) {
            ExitSide.TOP ->
                (layout.boardLeft + (position + 0.5f) * layout.cellSize) to
                    (layout.boardTop + layout.cellSize * 0.42f)
            ExitSide.BOTTOM ->
                (layout.boardLeft + (position + 0.5f) * layout.cellSize) to
                    (layout.boardBottom - layout.cellSize * 0.42f)
            ExitSide.LEFT ->
                (layout.boardLeft - layout.cellSize * 0.42f) to
                (layout.boardTop - (position + 0.5f) * layout.cellSize)
            ExitSide.RIGHT ->
                (layout.boardRight + layout.cellSize * 0.42f) to
                (layout.boardTop - (position + 0.5f) * layout.cellSize)
        }

    private fun level(
        board: BoardSize,
        exits: List<Exit> = emptyList()
    ) = LevelDefinition(
        id = "road-test",
        title = "Road Test",
        board = board,
        exits = exits,
        targetVehicleId = "target",
        vehicles = listOf(Vehicle("target", Orientation.HORIZONTAL, 2, 0, 0))
    )
}
