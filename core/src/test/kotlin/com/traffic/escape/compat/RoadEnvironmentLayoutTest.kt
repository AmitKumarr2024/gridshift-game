package com.traffic.escape.compat

import com.badlogic.gdx.files.FileHandle
import com.traffic.escape.compat.data.LevelRepository
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.ui.CityDecorationLayout
import com.traffic.escape.compat.ui.DecorationBounds
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.ui.PedestrianLayout
import com.traffic.escape.compat.ui.RoadDepartureLayout
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import com.traffic.escape.compat.ui.RoadNetworkLayout
import com.traffic.escape.compat.ui.RoadPort
import com.traffic.escape.compat.ui.RoadSurfaceGeometry
import com.traffic.escape.compat.ui.RoadTileCatalog
import com.traffic.escape.compat.ui.WorldProjection
import com.traffic.escape.compat.ui.roundedRectRingTriangles
import java.io.File
import kotlin.math.abs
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
    fun `rounded sidewalk ring uses curved inner and outer corners`() {
        val bounds = DecorationBounds(0f, 0f, 300f, 200f)
        val triangles = roundedRectRingTriangles(bounds, 32f, 48f)
        val vertices = triangles.flatMap { listOf(it.first, it.second, it.third) }

        assertEquals(96, triangles.size)
        assertTrue(vertices.all {
            it.x in bounds.left..bounds.right && it.y in bounds.bottom..bounds.top
        })
        assertTrue(vertices.none {
            (it.x == bounds.left || it.x == bounds.right) &&
                (it.y == bounds.bottom || it.y == bounds.top)
        })
    }

    @Test
    fun `perimeter road receives evenly spaced lane dashes`() {
        val layout = GameLayout.create(720f, 1600f, BoardSize(8, 12))
        val roadWidth = RoadEnvironmentLayout.roadMetrics(layout).roadWidth
        val markings = RoadSurfaceGeometry.centerlineDashes(
            com.traffic.escape.compat.ui.RoadNetworkLayout.perimeterCenterline(layout),
            roadWidth
        )

        assertTrue(markings.size >= 20)
        markings.forEach { marking ->
            val length = marking.points.zipWithNext().fold(0f) { total, (start, end) ->
                total + kotlin.math.hypot(end.x - start.x, end.y - start.y)
            }
            assertEquals(roadWidth * 0.46f, length, 0.01f)
            assertTrue(marking.points.zipWithNext().all { (start, end) ->
                abs(start.x - end.x) < 0.001f || abs(start.y - end.y) < 0.001f
            }, "Lane dashes must stay on straight road sections, not trace the corner curves.")
        }
    }

    @Test
    fun `lane dashes span sampled exit-road straights but skip rounded turns`() {
        val centerline = listOf(
            com.traffic.escape.compat.ui.RoadCenterlinePoint(0f, 0f),
            com.traffic.escape.compat.ui.RoadCenterlinePoint(0.2f, 0f),
            com.traffic.escape.compat.ui.RoadCenterlinePoint(0.4f, 0f),
            com.traffic.escape.compat.ui.RoadCenterlinePoint(0.6f, 0f),
            com.traffic.escape.compat.ui.RoadCenterlinePoint(0.8f, 0f),
            com.traffic.escape.compat.ui.RoadCenterlinePoint(1f, 0f),
            com.traffic.escape.compat.ui.RoadCenterlinePoint(1.2f, 0.2f),
            com.traffic.escape.compat.ui.RoadCenterlinePoint(1.4f, 0.4f),
            com.traffic.escape.compat.ui.RoadCenterlinePoint(1.6f, 0.6f),
            com.traffic.escape.compat.ui.RoadCenterlinePoint(1.8f, 0.8f),
            com.traffic.escape.compat.ui.RoadCenterlinePoint(1.8f, 1f),
            com.traffic.escape.compat.ui.RoadCenterlinePoint(1.8f, 1.2f),
            com.traffic.escape.compat.ui.RoadCenterlinePoint(1.8f, 1.4f),
            com.traffic.escape.compat.ui.RoadCenterlinePoint(1.8f, 1.6f)
        )
        val markings = RoadSurfaceGeometry.centerlineDashes(centerline, 1f)

        assertTrue(markings.size >= 2)
        markings.forEach { marking ->
            assertTrue(marking.points.zipWithNext().all { (start, end) ->
                abs(start.x - end.x) < 0.001f || abs(start.y - end.y) < 0.001f
            }, "Lane dashes must not follow the rounded turn.")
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

    @Test
    fun `sidewalk outer curve offsets the road corner by asphalt curb and pavement widths`() {
        listOf(
            400f to 800f,
            720f to 1600f,
            800f to 400f,
            1280f to 720f
        ).forEach { (width, height) ->
            val layout = GameLayout.create(width, height, BoardSize(8, 12))
            val metrics = RoadEnvironmentLayout.roadMetrics(layout)
            val roadOuterRadius = RoadNetworkLayout.perimeterCornerRadius(layout) +
                metrics.roadWidth / 2f + metrics.curbWidth
            val sidewalkOuterRadius = RoadEnvironmentLayout.sidewalkOuterCornerRadius(layout)

            assertEquals(metrics.sidewalkWidth, sidewalkOuterRadius - roadOuterRadius, 0.001f)
            assertEquals(
                RoadNetworkLayout.perimeterCornerRadius(layout) +
                    metrics.roadWidth / 2f + metrics.curbWidth,
                sidewalkOuterRadius - metrics.sidewalkWidth,
                0.001f
            )
        }
    }

    @Test
    fun `decorated sidewalk tiles stay in their bands without covering gameplay routes`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json"))
        val level = LevelRepository().load(FileHandle(File(source.toURI())))
        listOf(
            400f to 800f,
            720f to 1600f,
            800f to 400f,
            1280f to 720f
        ).forEach { (width, height) ->
            val layout = GameLayout.create(width, height, level.board)
            val projection = WorldProjection.fit(
                WorldProjection.sceneBounds(layout),
                WorldProjection.safeViewport(width, height)
            )
            val roadBounds = RoadDepartureLayout.roadSurfaceBounds(level, layout, projection)
            val allTiles = RoadEnvironmentLayout.sidewalkDecorationTiles(layout)
            val tiles = RoadEnvironmentLayout.sidewalkDecorationTiles(layout, roadBounds)
            val board = DecorationBounds(layout.boardLeft, layout.boardBottom, layout.boardRight, layout.boardTop)
            val sidewalk = RoadEnvironmentLayout.cityBounds(layout).sidewalk
            val thickness = RoadEnvironmentLayout.roadMetrics(layout).sidewalkWidth
            val cornerExtent = RoadEnvironmentLayout.sidewalkOuterCornerRadius(layout)
            val bands = listOf(
                DecorationBounds(
                    sidewalk.left + cornerExtent,
                    sidewalk.top - thickness,
                    sidewalk.right - cornerExtent,
                    sidewalk.top
                ),
                DecorationBounds(
                    sidewalk.left + cornerExtent,
                    sidewalk.bottom,
                    sidewalk.right - cornerExtent,
                    sidewalk.bottom + thickness
                ),
                DecorationBounds(
                    sidewalk.left,
                    sidewalk.bottom + cornerExtent,
                    sidewalk.left + thickness,
                    sidewalk.top - cornerExtent
                ),
                DecorationBounds(
                    sidewalk.right - thickness,
                    sidewalk.bottom + cornerExtent,
                    sidewalk.right,
                    sidewalk.top - cornerExtent
                )
            )

            assertTrue(tiles.isNotEmpty())
            val leftCurvePath = "roads/environment/sidewalks/sidewalk-curve-left.png"
            val rightCurvePath = "roads/environment/sidewalks/sidewalk-curve-right.png"
            val cornerTiles = allTiles.filter {
                it.path == leftCurvePath || it.path == rightCurvePath
            }
            assertEquals(4, cornerTiles.size)
            assertEquals(
                listOf(
                    leftCurvePath to setOf(RoadPort.EAST, RoadPort.SOUTH),
                    rightCurvePath to setOf(RoadPort.WEST, RoadPort.SOUTH),
                    leftCurvePath to setOf(RoadPort.WEST, RoadPort.NORTH),
                    rightCurvePath to setOf(RoadPort.EAST, RoadPort.NORTH)
                ),
                cornerTiles.map { corner ->
                    corner.path to RoadTileCatalog.rotatedConnections(
                        corner.path,
                        corner.rotationDegrees.toInt()
                    )
                }
            )
            val expectedCornerBounds = listOf(
                DecorationBounds(
                    sidewalk.left,
                    sidewalk.top - cornerExtent,
                    sidewalk.left + cornerExtent,
                    sidewalk.top
                ),
                DecorationBounds(
                    sidewalk.right - cornerExtent,
                    sidewalk.top - cornerExtent,
                    sidewalk.right,
                    sidewalk.top
                ),
                DecorationBounds(
                    sidewalk.right - cornerExtent,
                    sidewalk.bottom,
                    sidewalk.right,
                    sidewalk.bottom + cornerExtent
                ),
                DecorationBounds(
                    sidewalk.left,
                    sidewalk.bottom,
                    sidewalk.left + cornerExtent,
                    sidewalk.bottom + cornerExtent
                )
            )
            cornerTiles.forEachIndexed { index, corner ->
                assertEquals(cornerExtent, corner.width, 0.01f)
                assertEquals(cornerExtent, corner.height, 0.01f)
                val expected = expectedCornerBounds[index]
                val actual = corner.bounds
                assertEquals(expected.left, actual.left, 0.01f)
                assertEquals(expected.bottom, actual.bottom, 0.01f)
                assertEquals(expected.right, actual.right, 0.01f)
                assertEquals(expected.top, actual.top, 0.01f)
            }
            val topTiles = allTiles.filter {
                it.path.endsWith("sidewalk-straight-flower.png") && it.rotationDegrees == 0f
            }
            assertTrue(
                topTiles.minOf { it.bounds.left } >= sidewalk.left + cornerExtent - 0.01f &&
                    topTiles.maxOf { it.bounds.right } <= sidewalk.right - cornerExtent + 0.01f,
                "Straight sidewalk artwork must stop at the rounded corner tile boundaries."
            )
            assertTrue(
                topTiles.sortedBy { it.bounds.left }.zipWithNext().all { (left, right) ->
                    right.bounds.left <= left.bounds.right + 0.01f
                },
                "Straight sidewalk artwork must not leave gaps between tiles."
            )
            assertEquals(
                sidewalk.left + cornerExtent,
                expectedCornerBounds[0].right,
                0.01f
            )
            assertEquals(
                sidewalk.top - cornerExtent,
                expectedCornerBounds[0].bottom,
                0.01f
            )
            assertEquals(
                sidewalk.right - cornerExtent,
                expectedCornerBounds[1].left,
                0.01f
            )
            assertEquals(
                sidewalk.bottom + cornerExtent,
                expectedCornerBounds[2].top,
                0.01f
            )
            assertEquals(
                sidewalk.left + cornerExtent,
                expectedCornerBounds[3].right,
                0.01f
            )
            assertEquals(
                setOf(-90f, 0f, 90f, 180f),
                allTiles.map { it.rotationDegrees }.toSet()
            )
            tiles.forEach { tile ->
                val bounds = tile.bounds
                if (tile.path == leftCurvePath || tile.path == rightCurvePath) {
                    assertTrue(expectedCornerBounds.contains(bounds))
                } else {
                    assertTrue(
                        bands.any { band ->
                        bounds.left >= band.left - 0.001f &&
                            bounds.bottom >= band.bottom - 0.001f &&
                            bounds.right <= band.right + 0.001f &&
                            bounds.top <= band.top + 0.001f
                        },
                        "Sidewalk tile '${tile.path}' must stay inside its pavement band: $bounds."
                    )
                }
                assertTrue(!bounds.intersects(board), "Sidewalk tiles must not cover the puzzle board.")
                assertTrue(
                    roadBounds.none(bounds::intersects),
                    "Sidewalk tile '${tile.path}' must not cover asphalt or exit routes: $bounds."
                )
                val projected = projection.project(bounds)
                assertTrue(
                    projected.left >= 0f && projected.bottom >= 0f &&
                        projected.right <= width && projected.top <= height,
                    "Projected sidewalk tile must remain visible: $projected."
                )
            }

            val decorations = CityDecorationLayout.create(level, layout, projection)
            assertTrue(
                decorations.none { it.path.startsWith("roads/environment/sidewalks/") },
                "Walkable sidewalk artwork must remain a visual underlay, not a pedestrian obstacle."
            )
            assertTrue(
                PedestrianLayout.create(
                    level,
                    layout,
                    GameUiLayout.create(layout, 1f),
                    decorations,
                    projection
                ).isNotEmpty(),
                "The sidewalk scenery must not eliminate pedestrian routes."
            )
        }
    }
}
