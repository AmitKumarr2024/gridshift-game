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
        val topY = layout.boardTop + layout.cellSize * 0.7f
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
        val bottomY = layout.boardBottom - layout.cellSize * 0.7f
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

        val leftX = layout.boardLeft - layout.cellSize * 0.7f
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

        val rightX = layout.boardRight + layout.cellSize * 0.7f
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
    fun `all configured exits connect straight from the parking edge to the loop road`() {
        val exits = ExitSide.entries.mapIndexed { index, side -> Exit(side, index) }
        listOf(
            400f to 800f,
            800f to 400f
        ).forEach { (width, height) ->
            listOf(BoardSize(6, 6), BoardSize(8, 8), BoardSize(12, 12), BoardSize(12, 8)).forEach { board ->
                val layout = GameLayout.create(width, height, board)
                val connectors = RoadEnvironmentLayout.exitRoadConnectors(level(board, exits), layout)
                assertEquals(4, connectors.size)
                val loop = RoadEnvironmentLayout.loopBounds(layout)
                val halfRoadWidth = loop.roadWidth / 2f
                exits.forEach { exit ->
                    val connector = connectors.single { it.side == exit.side }
                    val connectorCenterX = (connector.bounds.left + connector.bounds.right) / 2f
                    val connectorCenterY = (connector.bounds.bottom + connector.bounds.top) / 2f
                    assertTrue(connector.bounds.width > 0f && connector.bounds.height > 0f)
                    when (exit.side) {
                        ExitSide.TOP -> {
                            assertEquals(layout.boardTop, connector.bounds.bottom, 0.01f)
                            assertEquals(loop.top - halfRoadWidth, connector.bounds.top, 0.01f)
                            assertEquals(layout.boardLeft + (exit.position + 0.5f) * layout.cellSize, connectorCenterX, 0.01f)
                        }
                        ExitSide.BOTTOM -> {
                            assertEquals(loop.bottom + halfRoadWidth, connector.bounds.bottom, 0.01f)
                            assertEquals(layout.boardBottom, connector.bounds.top, 0.01f)
                            assertEquals(layout.boardLeft + (exit.position + 0.5f) * layout.cellSize, connectorCenterX, 0.01f)
                        }
                        ExitSide.LEFT -> {
                            assertEquals(loop.left + halfRoadWidth, connector.bounds.left, 0.01f)
                            assertEquals(layout.boardLeft, connector.bounds.right, 0.01f)
                            assertEquals(layout.boardTop - (exit.position + 0.5f) * layout.cellSize, connectorCenterY, 0.01f)
                        }
                        ExitSide.RIGHT -> {
                            assertEquals(layout.boardRight, connector.bounds.left, 0.01f)
                            assertEquals(loop.right - halfRoadWidth, connector.bounds.right, 0.01f)
                            assertEquals(layout.boardTop - (exit.position + 0.5f) * layout.cellSize, connectorCenterY, 0.01f)
                        }
                    }
                }
                assertTrue(
                    loop.left - halfRoadWidth >= 0f &&
                        loop.right + halfRoadWidth <= width &&
                        loop.bottom - halfRoadWidth >= 0f &&
                        loop.top + halfRoadWidth <= height,
                    "Loop road must remain on-screen for ${width}x$height and ${board.columns}x${board.rows}."
                )
            }
        }
    }

    @Test
    fun `sidewalk segments form a connected perimeter within the viewport`() {
        listOf(400f to 800f, 800f to 400f).forEach { (width, height) ->
            val layout = GameLayout.create(width, height, BoardSize(8, 12))
            val sidewalks = RoadEnvironmentLayout.sidewalkSegments(layout)
            assertEquals(4, sidewalks.size)

            val connected = mutableSetOf(0)
            var changed = true
            while (changed) {
                changed = false
                sidewalks.indices.filter { it in connected }.forEach { current ->
                    sidewalks.indices.forEach { candidate ->
                        if (candidate !in connected && sidewalks[current].intersects(sidewalks[candidate])) {
                            connected += candidate
                            changed = true
                        }
                    }
                }
            }

            assertEquals(sidewalks.indices.toSet(), connected, "Sidewalk slabs must join at all corners.")
            assertTrue(
                sidewalks.all {
                    it.left >= 0f && it.bottom >= 0f && it.right <= width && it.top <= height
                },
                "Sidewalks must remain in the viewport."
            )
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
