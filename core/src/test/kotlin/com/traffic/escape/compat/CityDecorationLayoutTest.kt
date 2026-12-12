package com.traffic.escape.compat

import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.CityDecorationLayout
import com.traffic.escape.compat.ui.DecorationBounds
import com.traffic.escape.compat.ui.EnvironmentSpriteCatalog
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import com.traffic.escape.compat.ui.RoadDepartureLayout
import com.traffic.escape.compat.ui.WorldProjection
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CityDecorationLayoutTest {
    @Test
    fun `decorations stay clear of puzzle roads HUD and all exit routes`() {
        val screenSizes = listOf(400f to 800f, 800f to 400f)
        val exitSides = ExitSide.entries

        screenSizes.forEach { (width, height) ->
            listOf(BoardSize(6, 6), BoardSize(8, 12), BoardSize(12, 8), BoardSize(12, 12)).forEach { board ->
                exitSides.forEach { side ->
                    val layout = GameLayout.create(width, height, board)
                    val projection = WorldProjection.fit(
                        WorldProjection.sceneBounds(layout),
                        WorldProjection.safeViewport(width, height)
                    )
                    val (level, _) = levelFor(board, side)
                    val decorations = CityDecorationLayout.create(level, layout, projection)
                    assertTrue(decorations.isNotEmpty(), "Expected decorations for $width x $height, $side.")

                    val departureRoadBounds = RoadDepartureLayout.clearanceBounds(
                        level,
                        layout,
                        projection
                    )
                    val boardBounds = DecorationBounds(
                        layout.boardLeft,
                        layout.boardBottom,
                        layout.boardRight,
                        layout.boardTop
                    )
                    val topHudBounds = DecorationBounds(
                        width * 0.4f,
                        height * 0.74f,
                        width * 0.6f,
                        height
                    )
                    val restartBounds = DecorationBounds(
                        layout.restartLeft,
                        layout.restartBottom,
                        layout.restartLeft + layout.restartWidth,
                        layout.restartBottom + layout.restartHeight
                    )
                    val routeBounds = departureRoadBounds
                    val city = RoadEnvironmentLayout.cityBounds(layout)
                    val sidewalk = city.sidewalk
                    val roadGeometry = RoadEnvironmentLayout.roadMetrics(layout)
                    assertTrue(
                        abs(city.sidewalk.right - city.pedestrianPath.right - roadGeometry.sidewalkWidth / 2f) < 0.01f,
                        "The city sidewalk must stay aligned with the pedestrian path."
                    )
                    assertTrue(
                        roadGeometry.roadWidth > 0f && roadGeometry.curbWidth > 0f,
                        "Direct road surfaces must have measurable road and curb widths."
                    )
                    val controls = com.traffic.escape.compat.ui.GameControlsLayout.create(width, height)
                    val controlBounds = listOf(controls.pause, controls.undo, controls.hint).map {
                        DecorationBounds(it.left, it.bottom, it.right, it.top)
                    }
                    val buildings = decorations.filter { it.path.startsWith("city/buildings/") }
                    assertTrue(buildings.isNotEmpty(), "Expected buildings for $width x $height, $side.")
                    assertTrue(buildings.all { it.entrancePaths.size == 1 }, "Buildings must have one direct paved entrance.")
                    val sidewalkFixturePaths = setOf(
                        "city/furniture/benches/bench-wooden.png",
                        "city/furniture/trash-bins/trash-bin-green.png",
                        "city/streetlights/streetlight-classic.png",
                        "city/traffic-signs/sign-parking.png",
                        "city/infrastructure/road-barriers/road-barriers/road-barrier-red-white.png"
                    )
                    val sidewalkFixtures = decorations.filter { it.path in sidewalkFixturePaths }
                    assertTrue(sidewalkFixtures.isNotEmpty(), "Expected roadside or sidewalk infrastructure.")
                    assertTrue(
                        sidewalkFixtures.all { fixture ->
                            fixture.anchorX in sidewalk.left..sidewalk.right &&
                                fixture.anchorY in sidewalk.bottom..sidewalk.top &&
                                fixture.bounds.intersects(sidewalk)
                        },
                        "Street furniture must be grounded at the sidewalk edge."
                    )

                    decorations.forEach { decoration ->
                        val bounds = decoration.bounds
                        val projectedBounds = projection.project(bounds)
                        assertTrue(
                            bounds.left >= 0f && bounds.bottom >= 0f &&
                                bounds.right <= width && bounds.top <= height,
                            "Decoration '${decoration.path}' must remain on-screen."
                        )
                        assertTrue(
                            projectedBounds.left >= 0f && projectedBounds.bottom >= 0f &&
                                projectedBounds.right <= width && projectedBounds.top <= height,
                            "Projected decoration '${decoration.path}' must remain on-screen: $projectedBounds."
                        )
                        assertTrue(!projectedBounds.intersects(topHudBounds), "Projected decorations must clear the HUD.")
                        assertTrue(
                            controlBounds.none(projectedBounds::intersects),
                            "Projected decorations must clear gameplay controls."
                        )
                        assertTrue(
                            !projectedBounds.intersects(restartBounds),
                            "Projected decorations must clear restart."
                        )
                        assertTrue(!bounds.intersects(boardBounds), "Decorations must not cover the board.")
                        if (decoration.path !in sidewalkFixturePaths) {
                            assertTrue(!bounds.intersects(sidewalk), "City-block landscaping must not cover sidewalks.")
                        }
                        assertTrue(!bounds.intersects(topHudBounds), "Decorations must not cover the HUD.")
                        assertTrue(controlBounds.none(bounds::intersects), "Decorations must not cover gameplay controls.")
                        assertTrue(!bounds.intersects(restartBounds), "Decorations must not cover restart.")
                        assertTrue(
                            routeBounds.none(bounds::intersects),
                            "Decorations must not cover direct departure roads."
                        )
                        assertTrue(
                            routeBounds.none(bounds::intersects),
                            "Decorations must not cover the $side exit route."
                        )
                        decoration.entrancePaths.forEach { entrance ->
                            val projectedEntrance = projection.project(entrance)
                            assertTrue(
                                projectedEntrance.left >= 0f && projectedEntrance.bottom >= 0f &&
                                    projectedEntrance.right <= width && projectedEntrance.top <= height,
                                "Projected building entrances must remain on-screen."
                            )
                            assertTrue(!projectedEntrance.intersects(topHudBounds))
                            assertTrue(controlBounds.none(projectedEntrance::intersects))
                            assertTrue(!projectedEntrance.intersects(restartBounds))
                            assertTrue(!entrance.intersects(boardBounds), "Entrance paths must stay off the board.")
                            assertTrue(!entrance.intersects(topHudBounds), "Entrance paths must stay clear of the HUD.")
                            assertTrue(
                                routeBounds.none(entrance::intersects),
                                "Entrance paths must not cover direct departure roads."
                            )
                            assertTrue(routeBounds.none(entrance::intersects), "Entrance paths must stay clear of exit routes.")
                        }
                        if (decoration.path.startsWith("city/buildings/")) {
                            val entrance = decoration.entrancePaths.single()
                            assertTrue(
                                entrance.bottom <= sidewalk.top && entrance.top >= sidewalk.top ||
                                    entrance.bottom <= sidewalk.bottom && entrance.top >= sidewalk.bottom,
                                "Building entrance paths must overlap the sidewalk edge."
                            )
                            assertTrue(
                                abs(entrance.width - maxOf(8f, layout.cellSize * 0.32f)) < 0.001f
                            )
                            assertTrue(abs(entrance.left + entrance.width / 2f - decoration.anchorX) < 0.001f)
                            assertTrue(
                                entrance.height <= layout.cellSize * 0.15f,
                                "Entrance for '${decoration.path}' is too long: $entrance."
                            )
                            if (decoration.bounds.bottom >= sidewalk.top) {
                                assertTrue(abs(entrance.top - decoration.bounds.bottom) < 0.001f)
                            } else {
                                assertTrue(abs(entrance.bottom - decoration.bounds.top) < 0.001f)
                            }
                        }
                        assertTrue(
                            controlBounds.none { control -> decoration.entrancePaths.any(control::intersects) },
                            "Entrances must stay clear of gameplay controls."
                        )
                    }
                    assertTrue(
                        decorations.map { it.path }.all(EnvironmentSpriteCatalog.assetPaths::contains),
                        "Every placed sprite must be registered for loading."
                    )
                }
            }
        }
    }

    @Test
    fun `city placement is deterministic for the live board layout`() {
        val layout = GameLayout.create(400f, 800f, BoardSize(8, 12))
        val (level, _) = levelFor(BoardSize(8, 12), ExitSide.RIGHT)

        assertEquals(
            CityDecorationLayout.create(level, layout),
            CityDecorationLayout.create(level, layout)
        )
    }

    private fun levelFor(board: BoardSize, side: ExitSide): Pair<LevelDefinition, Vehicle> {
        val middle = board.rows / 2
        val orientation = when (side) {
            ExitSide.LEFT, ExitSide.RIGHT -> Orientation.HORIZONTAL
            ExitSide.TOP, ExitSide.BOTTOM -> Orientation.VERTICAL
        }
        val target = when (orientation) {
            Orientation.HORIZONTAL -> Vehicle("target", orientation, 2, middle, 1, side)
            Orientation.VERTICAL -> Vehicle("target", orientation, 2, 1, middle, side)
        }
        val exit = Exit(side, middle)
        return LevelDefinition(
            id = "decoration-test",
            title = "Decoration Test",
            board = board,
            exits = listOf(exit),
            targetVehicleId = target.id,
            vehicles = listOf(target)
        ) to target
    }
}
