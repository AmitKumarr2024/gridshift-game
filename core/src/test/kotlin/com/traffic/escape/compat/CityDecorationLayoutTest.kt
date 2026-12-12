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
import com.traffic.escape.compat.ui.ExitDrivePath
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import com.traffic.escape.compat.ui.RoadTileCatalog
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
                    val (level, target) = levelFor(board, side)
                    val decorations = CityDecorationLayout.create(level, layout)
                    assertTrue(decorations.isNotEmpty(), "Expected decorations for $width x $height, $side.")

                    val roadTiles = RoadEnvironmentLayout.create(level, layout)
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
                    val path = ExitDrivePath.create(
                        level,
                        layout,
                        level.exit,
                        target,
                        target.initialPosition()
                    )
                    val horizontal = kotlin.math.abs(path.departureDirection.first) >=
                        kotlin.math.abs(path.departureDirection.second)
                    val roadTile = RoadTileCatalog.definition(
                        if (horizontal) {
                            "roads/straight/road-horizontal.png"
                        } else {
                            "roads/straight/road-vertical.png"
                        }
                    )
                    val roadScale = RoadEnvironmentLayout.loopBounds(layout).tileScale
                    val lateralWidth = if (horizontal) roadTile.height else roadTile.width
                    val halfRouteWidth = maxOf(
                        layout.cellSize * 0.62f,
                        lateralWidth * roadScale / 2f
                    )
                    val routeBounds = listOf(
                        DecorationBounds(
                            minOf(path.loopExitPoint.first, path.departurePoint.first) - halfRouteWidth,
                            minOf(path.loopExitPoint.second, path.departurePoint.second) - halfRouteWidth,
                            maxOf(path.loopExitPoint.first, path.departurePoint.first) + halfRouteWidth,
                            maxOf(path.loopExitPoint.second, path.departurePoint.second) + halfRouteWidth
                        ),
                        DecorationBounds(
                            minOf(path.departurePoint.first, path.destination.first) - halfRouteWidth,
                            minOf(path.departurePoint.second, path.destination.second) - halfRouteWidth,
                            maxOf(path.departurePoint.first, path.destination.first) + halfRouteWidth,
                            maxOf(path.departurePoint.second, path.destination.second) + halfRouteWidth
                        )
                    )
                    val city = RoadEnvironmentLayout.cityBounds(layout)
                    val sidewalk = city.sidewalk
                    val roadGeometry = RoadEnvironmentLayout.loopBounds(layout)
                    assertTrue(
                        abs(city.curb.right - city.road.right - roadGeometry.curbWidth) < 0.01f,
                        "The curb must directly continue from the loop-road edge."
                    )
                    assertTrue(
                        abs(city.sidewalk.right - city.curb.right - roadGeometry.sidewalkWidth) < 0.01f,
                        "The sidewalk must directly continue from the curb."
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
                        assertTrue(
                            bounds.left >= 0f && bounds.bottom >= 0f &&
                                bounds.right <= width && bounds.top <= height,
                            "Decoration '${decoration.path}' must remain on-screen."
                        )
                        assertTrue(!bounds.intersects(boardBounds), "Decorations must not cover the board.")
                        if (decoration.path !in sidewalkFixturePaths) {
                            assertTrue(!bounds.intersects(sidewalk), "City-block landscaping must not cover sidewalks.")
                        }
                        assertTrue(!bounds.intersects(topHudBounds), "Decorations must not cover the HUD.")
                        assertTrue(controlBounds.none(bounds::intersects), "Decorations must not cover gameplay controls.")
                        assertTrue(!bounds.intersects(restartBounds), "Decorations must not cover restart.")
                        assertTrue(
                            roadTiles.none { tile ->
                                bounds.intersects(
                                    DecorationBounds(
                                        tile.centerX - tile.width / 2f,
                                        tile.centerY - tile.height / 2f,
                                        tile.centerX + tile.width / 2f,
                                        tile.centerY + tile.height / 2f
                                    )
                                )
                            },
                            "Decorations must not cover road tiles."
                        )
                        assertTrue(
                            routeBounds.none(bounds::intersects),
                            "Decorations must not cover the $side exit route."
                        )
                        decoration.entrancePaths.forEach { entrance ->
                            assertTrue(!entrance.intersects(boardBounds), "Entrance paths must stay off the board.")
                            assertTrue(!entrance.intersects(topHudBounds), "Entrance paths must stay clear of the HUD.")
                            assertTrue(
                                roadTiles.none { tile ->
                                    entrance.intersects(
                                        DecorationBounds(
                                            tile.centerX - tile.width / 2f,
                                            tile.centerY - tile.height / 2f,
                                            tile.centerX + tile.width / 2f,
                                            tile.centerY + tile.height / 2f
                                        )
                                    )
                                },
                                "Entrance paths must not cover roads."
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
                            assertTrue(entrance.height <= layout.cellSize * 0.15f)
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
