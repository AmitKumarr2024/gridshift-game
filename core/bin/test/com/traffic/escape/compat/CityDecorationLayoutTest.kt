package com.traffic.escape.compat

import com.badlogic.gdx.files.FileHandle
import com.traffic.escape.compat.data.LevelRepository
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
import com.traffic.escape.compat.ui.GameHudLayout
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.ui.PedestrianLayout
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import com.traffic.escape.compat.ui.RoadDepartureLayout
import com.traffic.escape.compat.ui.WorldProjection
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CityDecorationLayoutTest {
    @Test
    fun `dense live parking board retains visible buildings and landscaping`() {
        val level = denseLiveLevel()
        val layout = GameLayout.create(720f / 1.75f, 1600f / 1.75f, level.board)
        val projection = WorldProjection.fit(
            WorldProjection.sceneBounds(layout),
            WorldProjection.safeViewport(layout.screenWidth, layout.screenHeight)
        )
        val decorations = CityDecorationLayout.create(level, layout, projection)

        val buildingCount = decorations.count { it.path.startsWith("city/buildings/") }
        assertTrue(
            buildingCount >= 4,
            "The live board should retain a small set of building frontages around its perimeter; " +
                "found $buildingCount in ${decorations.map { it.path }} with layout $layout."
        )
        val landscapeCount = decorations.count { it.path.startsWith("nature/") }
        assertTrue(
            landscapeCount >= 5,
            "The live board should fill available city blocks with existing landscaping; " +
                "found $landscapeCount in ${decorations.map { it.path }}."
        )
        val buildingTypes = decorations.map { it.path }
            .filter { it.startsWith("city/buildings/") }
            .distinct()
        assertTrue(buildingTypes.size >= 4, "The city should use every existing building/shop sprite.")
        assertTrue(
            decorations.size >= 10,
            "The live board should retain visible city blocks and a restrained tree line; " +
                "found ${decorations.count { it.path.startsWith("city/buildings/") }} buildings and " +
                "$landscapeCount nature sprites among ${decorations.size} decorations."
        )
    }

    @Test
    fun `building frontages are at least one and a half times the previous scale and remain clear`() {
        val level = denseLiveLevel()
        val layout = GameLayout.create(720f / 1.75f, 1600f / 1.75f, level.board)
        val projection = WorldProjection.fit(
            WorldProjection.sceneBounds(layout),
            WorldProjection.safeViewport(layout.screenWidth, layout.screenHeight)
        )
        val buildings = CityDecorationLayout.create(level, layout, projection)
            .filter { it.path.startsWith("city/buildings/") }
        val board = DecorationBounds(
            layout.boardLeft,
            layout.boardBottom,
            layout.boardRight,
            layout.boardTop
        )
        val sidewalk = RoadEnvironmentLayout.cityBounds(layout).sidewalk
        val roads = RoadDepartureLayout.roadSurfaceBounds(level, layout)

        assertTrue(buildings.isNotEmpty())
        buildings.forEach { building ->
            val sprite = EnvironmentSpriteCatalog.sprite(building.path)
            val previousScale = minOf(
                1.8f * layout.cellSize / sprite.width,
                1.8f * layout.cellSize / sprite.height
            )
            val actualScaleX = building.width / sprite.width
            val actualScaleY = building.height / sprite.height
            assertTrue(
                actualScaleX >= previousScale * 1.5f && actualScaleY >= previousScale * 1.5f,
                "Building '${building.path}' must be at least 1.5x its previous rendered dimensions."
            )
            assertTrue(
                abs(actualScaleX - actualScaleY) < 0.001f,
                "Building '${building.path}' must preserve its source aspect ratio."
            )
            assertTrue(!building.bounds.intersects(board), "Buildings must not cover the parking board.")
            assertTrue(!building.bounds.intersects(sidewalk), "Building footprints must stay outside the sidewalk.")
            assertTrue(roads.none(building.bounds::intersects), "Buildings must stay clear of road surfaces.")
            assertEquals(1, building.entrancePaths.size)
        }
    }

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

                    val routeBounds = RoadDepartureLayout.roadSurfaceBounds(level, layout)
                    val boardBounds = DecorationBounds(
                        layout.boardLeft,
                        layout.boardBottom,
                        layout.boardRight,
                        layout.boardTop
                    )
                    val restartBounds = DecorationBounds(
                        layout.restartLeft,
                        layout.restartBottom,
                        layout.restartLeft + layout.restartWidth,
                        layout.restartBottom + layout.restartHeight
                    )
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
                    val hudBounds = GameHudLayout.create(layout, controls).reservedBounds.map {
                        DecorationBounds(it.left, it.bottom, it.right, it.top)
                    }
                    val controlBounds = listOf(controls.pause, controls.undo, controls.hint).map {
                        DecorationBounds(it.left, it.bottom, it.right, it.top)
                    }
                    val buildings = decorations.filter { it.path.startsWith("city/buildings/") }
                    assertTrue(buildings.isNotEmpty(), "Expected buildings for $width x $height, $side.")
                    assertTrue(buildings.all { it.entrancePaths.size == 1 }, "Buildings must have one direct paved entrance.")
                    assertTrue(
                        decorations.none {
                            it.path.contains("flower") || it.path.contains("planter") ||
                                it.path.contains("bush") || it.path.contains("garden")
                        },
                        "Decorative flower beds and planters should not crowd the gameplay header."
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
                        assertTrue(
                            hudBounds.none(projectedBounds::intersects),
                            "Projected decorations must clear the HUD."
                        )
                        assertTrue(
                            controlBounds.none(projectedBounds::intersects),
                            "Projected decorations must clear gameplay controls."
                        )
                        assertTrue(
                            !projectedBounds.intersects(restartBounds),
                            "Projected decoration '${decoration.path}' at $width x $height must clear restart " +
                                "$restartBounds: $projectedBounds."
                        )
                        assertTrue(!bounds.intersects(boardBounds), "Decorations must not cover the board.")
                        if (decoration.path.startsWith("nature/trees/")) {
                            assertTrue(
                                sidewalkSegments.none(bounds::intersects),
                                "Roadside trees must stay outside pedestrian sidewalk slabs."
                            )
                        } else if (decoration.path !in sidewalkFixturePaths) {
                            assertTrue(!bounds.intersects(sidewalk), "City-block landscaping must not cover sidewalks.")
                        }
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
                            assertTrue(hudBounds.none(projectedEntrance::intersects))
                            assertTrue(controlBounds.none(projectedEntrance::intersects))
                            assertTrue(!projectedEntrance.intersects(restartBounds))
                            assertTrue(!entrance.intersects(boardBounds), "Entrance paths must stay off the board.")
                            assertTrue(
                                routeBounds.none(entrance::intersects),
                                "Entrance paths must not cover direct departure roads."
                            )
                            assertTrue(routeBounds.none(entrance::intersects), "Entrance paths must stay clear of exit routes.")
                        }
                        if (decoration.path.startsWith("city/buildings/")) {
                            val entrance = decoration.entrancePaths.single()
                            val building = decoration.bounds
                            val connectsTop = building.bottom >= sidewalk.top &&
                                entrance.bottom <= sidewalk.top && entrance.top >= sidewalk.top &&
                                abs(entrance.top - building.bottom) < 0.001f
                            val connectsBottom = building.top <= sidewalk.bottom &&
                                entrance.bottom <= sidewalk.bottom && entrance.top >= sidewalk.bottom &&
                                abs(entrance.bottom - building.top) < 0.001f
                            val connectsLeft = building.right <= sidewalk.left &&
                                entrance.left <= sidewalk.left && entrance.right >= sidewalk.left &&
                                abs(entrance.left - building.right) < 0.001f
                            val connectsRight = building.left >= sidewalk.right &&
                                entrance.left <= sidewalk.right && entrance.right >= sidewalk.right &&
                                abs(entrance.right - building.left) < 0.001f
                            assertTrue(
                                connectsTop || connectsBottom || connectsLeft || connectsRight,
                                "Entrance $entrance does not connect building $building to sidewalk $sidewalk."
                            )
                            assertTrue(
                                abs(maxOf(entrance.width, entrance.height) -
                                    maxOf(8f, layout.cellSize * 0.32f)) < 0.001f
                            )
                            assertTrue(
                                maxOf(entrance.width, entrance.height) <= layout.cellSize * 0.5f,
                                "Entrance for '${decoration.path}' is too long: $entrance."
                            )
                            if (connectsTop || connectsBottom) {
                                assertTrue(abs(entrance.left + entrance.width / 2f - decoration.anchorX) < 0.001f)
                            } else {
                                assertTrue(abs(entrance.bottom + entrance.height / 2f - decoration.anchorY) < 0.001f)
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

    @Test
    fun `roadside trees form a sparse deterministic line clear of roads pedestrians and HUD on M12`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json")) {
            "Packaged level source files must be available to core tests."
        }
        val level = LevelRepository().load(FileHandle(File(source.toURI())))
        val layout = GameLayout.create(720f / 1.75f, 1600f / 1.75f, level.board)
        val projection = WorldProjection.fit(
            WorldProjection.sceneBounds(layout),
            WorldProjection.safeViewport(layout.screenWidth, layout.screenHeight)
        )
        val decorations = CityDecorationLayout.create(level, layout, projection)
        val boardBounds = DecorationBounds(layout.boardLeft, layout.boardBottom, layout.boardRight, layout.boardTop)
        val sidewalkBounds = RoadEnvironmentLayout.cityBounds(layout).sidewalk
        val allTrees = decorations.filter { it.path.startsWith("nature/trees/") }
        val sidewalkTolerance = layout.cellSize * 0.05f
        val trees = allTrees.filter { tree ->
            val bounds = tree.bounds
            listOf(
                abs(bounds.bottom - sidewalkBounds.top),
                abs(bounds.top - sidewalkBounds.bottom),
                abs(bounds.right - sidewalkBounds.left),
                abs(bounds.left - sidewalkBounds.right)
            ).any { it <= sidewalkTolerance }
        }
        val topTrees = trees.count { it.anchorY > sidewalkBounds.top }
        val bottomTrees = trees.count { it.anchorY < sidewalkBounds.bottom }
        val leftTrees = trees.count { it.anchorX < sidewalkBounds.left }
        val rightTrees = trees.count { it.anchorX > sidewalkBounds.right }
        val roadSurfaces = RoadDepartureLayout.roadSurfaceBounds(level, layout, projection)
        val vehicleRoutes = RoadDepartureLayout.clearanceBounds(level, layout, projection)
        val pedestrianRoutes = PedestrianLayout.create(
            level,
            layout,
            GameUiLayout.create(layout, 1f),
            decorations,
            projection
        )

        assertTrue(
            trees.size >= 6,
            "Expected a sparse roadside tree line on Level 1; found ${trees.size} " +
                "(top=$topTrees, bottom=$bottomTrees, left=$leftTrees, right=$rightTrees)."
        )
        assertTrue(
            topTrees >= 1 && bottomTrees >= 1 && leftTrees >= 1 && rightTrees >= 1,
            "Trees should be balanced across the four road edges; " +
                "top=$topTrees, bottom=$bottomTrees, left=$leftTrees, right=$rightTrees."
        )
        assertEquals(setOf("nature/trees/tree-green-leafy.png"), trees.map { it.path }.toSet())
        assertTrue(trees.map { it.height }.distinct().size >= 3)
        assertTrue(pedestrianRoutes.isNotEmpty())
        assertEquals(decorations, CityDecorationLayout.create(level, layout, projection))

        allTrees.forEach { tree ->
            val bounds = tree.bounds
            val projected = projection.project(bounds)
            assertTrue(!bounds.intersects(boardBounds), "Trees must not overlap parking or vehicle touch targets.")
            assertTrue(roadSurfaces.none(bounds::intersects), "Trees must remain off asphalt.")
            assertTrue(vehicleRoutes.none(bounds::intersects), "Trees must clear departure and turning routes.")
            assertTrue(
                projected.left >= 0f && projected.bottom >= 0f &&
                    projected.right <= layout.screenWidth && projected.top <= layout.screenHeight,
                "Tree '${tree.path}' must remain visible in the M12 viewport."
            )
        }
        trees.forEach { tree ->
            assertTrue(
                RoadEnvironmentLayout.sidewalkSegments(layout).none { it.intersects(tree.bounds) },
                "Roadside trees must remain outside pedestrian sidewalk slabs."
            )
        }
        pedestrianRoutes.forEach { route ->
            route.points.zipWithNext().forEach { (start, end) ->
                val segment = DecorationBounds(
                    minOf(start.first, end.first) - route.spriteWidth / 2f,
                    minOf(start.second, end.second) - route.spriteHeight / 2f,
                    maxOf(start.first, end.first) + route.spriteWidth / 2f,
                    maxOf(start.second, end.second) + route.spriteHeight / 2f
                )
                assertTrue(trees.none { segment.intersects(it.bounds) }, "Trees must not block pedestrian routes.")
            }
        }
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

    private fun denseLiveLevel(): LevelDefinition {
        val exits = buildList {
            add(Exit(ExitSide.RIGHT, 0))
            add(Exit(ExitSide.LEFT, 4))
            add(Exit(ExitSide.RIGHT, 8))
            (0 until 8).forEach { position ->
                add(Exit(ExitSide.TOP, position))
                add(Exit(ExitSide.BOTTOM, position))
            }
        }
        val vehicles = buildList {
            listOf(
                Triple(0, ExitSide.RIGHT, listOf(0 to 3, 3 to 3, 6 to 2)),
                Triple(4, ExitSide.LEFT, listOf(0 to 3, 3 to 3, 6 to 2)),
                Triple(8, ExitSide.RIGHT, listOf(0 to 3, 3 to 3, 6 to 2))
            ).forEach { (row, front, cars) ->
                cars.forEach { (column, length) ->
                    val id = if (row == 0 && column == 6) "target" else "h-$row-$column"
                    add(Vehicle(id, Orientation.HORIZONTAL, length, row, column, front))
                }
            }
            listOf(1 to ExitSide.TOP, 5 to ExitSide.BOTTOM, 9 to ExitSide.BOTTOM)
                .forEach { (row, front) ->
                    (0 until 8).forEach { column ->
                        add(Vehicle("v-$row-$column", Orientation.VERTICAL, 3, row, column, front))
                    }
                }
        }
        return LevelDefinition(
            id = "dense-live-level",
            title = "Dense Live Level",
            board = BoardSize(12, 8),
            exits = exits,
            targetVehicleId = "target",
            vehicles = vehicles,
            schemaVersion = 3
        )
    }
}
