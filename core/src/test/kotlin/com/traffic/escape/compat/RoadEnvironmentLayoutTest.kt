package com.traffic.escape.compat

import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import com.traffic.escape.compat.ui.RoadPort
import com.traffic.escape.compat.ui.RoadTileCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RoadEnvironmentLayoutTest {
    @Test
    fun `catalog retains the existing road assets and declared connections`() {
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
    fun `city sidewalk segments join around the board and stay in the viewport`() {
        listOf(400f to 800f, 800f to 400f).forEach { (width, height) ->
            val layout = GameLayout.create(width, height, BoardSize(8, 12))
            val city = RoadEnvironmentLayout.cityBounds(layout)
            val sidewalks = RoadEnvironmentLayout.sidewalkSegments(layout)
            assertEquals(4, sidewalks.size)
            assertTrue(
                sidewalks.all {
                    it.left >= 0f && it.bottom >= 0f && it.right <= width && it.top <= height
                },
                "City sidewalks must remain inside ${width}x$height."
            )
            assertTrue(
                city.pedestrianPath.left < layout.boardLeft &&
                    city.pedestrianPath.right > layout.boardRight
            )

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
            assertEquals(sidewalks.indices.toSet(), connected, "Sidewalk slabs must join at the corners.")
        }
    }

    @Test
    fun `road surface metrics and sidewalk clearances scale with the board cell size`() {
        listOf(BoardSize(6, 6), BoardSize(8, 12), BoardSize(12, 8)).forEach { board ->
            val layout = GameLayout.create(720f, 1600f, board)
            val metrics = RoadEnvironmentLayout.roadMetrics(layout)
            val city = RoadEnvironmentLayout.cityBounds(layout)

            assertTrue(metrics.roadWidth > 0f)
            assertTrue(metrics.curbWidth > 0f)
            assertTrue(metrics.sidewalkWidth > metrics.curbWidth)
            assertEquals(
                metrics.sidewalkWidth / 2f,
                city.sidewalk.right - city.pedestrianPath.right,
                0.01f
            )
        }
    }
}
