package com.traffic.escape.compat

import com.badlogic.gdx.files.FileHandle
import com.traffic.escape.compat.data.LevelRepository
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.CityDecorationPlacement
import com.traffic.escape.compat.ui.CityDecorationLayout
import com.traffic.escape.compat.ui.DecorationBounds
import com.traffic.escape.compat.ui.EnvironmentSpriteCatalog
import com.traffic.escape.compat.ui.ForestDecorationLayout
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
    fun `environment catalog covers existing nature art with an explicit tree fallback`() {
        assertEquals(8, EnvironmentSpriteCatalog.treePaths.size)
        assertEquals(6, EnvironmentSpriteCatalog.bushPaths.size)
        assertEquals(3, EnvironmentSpriteCatalog.grassPaths.size)
        assertEquals(6, EnvironmentSpriteCatalog.flowerbedPaths.size)
        assertEquals(2, EnvironmentSpriteCatalog.gardenPaths.size)
        assertEquals(EnvironmentSpriteCatalog.sprites.size, EnvironmentSpriteCatalog.assetPaths.distinct().size)
        assertTrue(EnvironmentSpriteCatalog.sprites.all { it.width > 0 && it.height > 0 })
        assertEquals(
            "nature/trees/tree-green-leafy.png",
            EnvironmentSpriteCatalog.spriteOrFallback("nature/trees/missing-variant.png").path
        )
    }

    @Test
    fun `prepared city scenes include layouts for portrait and landscape viewports`() {
        val level = denseLiveLevel()
        val density = 1.75f
        val scenes = listOf(
            CityDecorationLayout.prepare(level, 720, 1600, density),
            CityDecorationLayout.prepare(level, 1600, 720, density)
        )

        assertEquals(720, scenes[0].pixelWidth)
        assertEquals(1600, scenes[0].pixelHeight)
        assertEquals(1600, scenes[1].pixelWidth)
        assertEquals(720, scenes[1].pixelHeight)
        assertTrue(scenes.all { it.roadBounds.isNotEmpty() })
        assertTrue(scenes.all { it.placements.isNotEmpty() })
        assertTrue(scenes[0].layout.screenHeight > scenes[0].layout.screenWidth)
        assertTrue(scenes[1].layout.screenWidth > scenes[1].layout.screenHeight)
    }

    @Test
    fun `dense live parking board retains visible buildings in a lush jungle scene`() {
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
            "The suburban scene should reuse existing roadside businesses in spaced groups; " +
                "found $buildingCount in ${decorations.map { it.path }} with layout $layout."
        )
        val landscapeCount = decorations.count { it.path.startsWith("nature/") }
        assertTrue(
            landscapeCount >= 80,
            "The live board should be surrounded by dense forest landscaping; " +
                "found $landscapeCount in ${decorations.map { it.path }}."
        )
        val forestCover = decorations.filter { it.isBackground }
        assertTrue(
            forestCover.size >= 60 &&
                forestCover.all { it.path.startsWith("nature/") },
            "A dense background canopy should use existing nature assets; found ${forestCover.size} placements."
        )
        val edgeCover = listOf(
            forestCover.count { it.anchorX < layout.screenWidth * FOREST_EDGE_RATIO },
            forestCover.count { it.anchorX > layout.screenWidth * (1f - FOREST_EDGE_RATIO) },
            forestCover.count { it.anchorY < layout.screenHeight * FOREST_EDGE_RATIO },
            forestCover.count { it.anchorY > layout.screenHeight * (1f - FOREST_EDGE_RATIO) }
        )
        assertTrue(
            edgeCover.all { it >= 5 },
            "Forest placements should reach every outer screen edge; counts=$edgeCover."
        )
        assertTrue(
            ForestDecorationLayout.groundBounds(layout) ==
                DecorationBounds(0f, 0f, layout.screenWidth, layout.screenHeight),
            "The forest floor must cover the complete visible scene."
        )
        val businesses = decorations.filter { it.path.startsWith("city/buildings/") }
        assertTrue(businesses.count { it.path == "city/buildings/cafe/cafe-building.png" } >= 2)
        assertTrue(businesses.count { it.path == "city/buildings/convenience-store/convenience-store.png" } >= 2)
        assertTrue(
            businesses.all { building ->
                businesses.filter { it !== building }.none {
                    projection.project(it.bounds).intersects(projection.project(building.bounds))
                }
            },
            "Repeated business sprites must not overlap."
        )
        val gardens = decorations.filter { it.path in EnvironmentSpriteCatalog.gardenPaths }
        assertTrue(
            gardens.none { it.width >= layout.cellSize * 4.3f },
            "The oversized central river-island garden must not be placed: $gardens."
        )
        assertTrue(decorations.any { it.path in EnvironmentSpriteCatalog.grassPaths })
        assertTrue(decorations.any { it.path in EnvironmentSpriteCatalog.flowerbedPaths })
        assertTrue(decorations.any { it.path in EnvironmentSpriteCatalog.bushPaths })
        assertTrue(
            decorations.size >= 10,
            "The live board should retain visible businesses and layered jungle scenery; " +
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
            val entrance = building.entrancePaths.single()
            val sidewalkWidth = RoadEnvironmentLayout.roadMetrics(layout).sidewalkWidth
            val connectsToRoad = listOf(
                abs(entrance.bottom - (sidewalk.top - sidewalkWidth)),
                abs(entrance.top - (sidewalk.bottom + sidewalkWidth)),
                abs(entrance.right - (sidewalk.left + sidewalkWidth)),
                abs(entrance.left - (sidewalk.right - sidewalkWidth))
            ).any { it <= layout.cellSize * 0.001f }
            assertTrue(connectsToRoad, "Building driveways must cross the sidewalk and reach the road edge.")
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

                    val routeBounds = RoadDepartureLayout.roadSurfaceBounds(level, layout, projection)
                    val routeWorldBounds = RoadDepartureLayout.roadSurfaceBounds(level, layout)
                    val perimeterRoadBounds = RoadEnvironmentLayout.perimeterRoadSurfaceBounds(layout)
                    val perimeterRoadScreenBounds = perimeterRoadBounds.map(projection::project)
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
                    assertTrue(
                        buildings.isNotEmpty(),
                        "Expected buildings for $width x $height, $side."
                    )
                    assertTrue(
                        buildings.filterNot(CityDecorationPlacement::isBackground)
                            .all { it.entrancePaths.size == 1 },
                        "Foreground buildings must have one direct paved entrance."
                    )
                    assertTrue(
                        decorations.filter {
                            it.path.contains("flower") || it.path.contains("bush") ||
                                it.path.contains("garden") || it.path.contains("grass")
                        }.filterNot(CityDecorationPlacement::isBackground).all { decoration ->
                            val projectedBounds = projection.project(decoration.bounds)
                            hudBounds.none(projectedBounds::intersects) &&
                                controlBounds.none(projectedBounds::intersects)
                        },
                        "Foreground landscaping must remain clear of the gameplay header and controls."
                    )

                    decorations.forEach { decoration ->
                        val bounds = decoration.bounds
                        val projectedBounds = if (decoration.isBackground) bounds else projection.project(bounds)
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
                            decoration.isBackground ||
                                (hudBounds.none(projectedBounds::intersects) &&
                                    controlBounds.none(projectedBounds::intersects) &&
                                    !projectedBounds.intersects(restartBounds)),
                            "Foreground landscaping must remain clear of the HUD and controls."
                        )
                        val protectedBoard = projection.project(boardBounds)
                        assertTrue(
                            !projectedBounds.intersects(protectedBoard),
                            "Decorations must not cover the board."
                        )
                        if (decoration.isBackground) {
                            val sidewalkScreenBounds = RoadEnvironmentLayout.sidewalkSegments(layout)
                                .map(projection::project)
                            assertTrue(sidewalkScreenBounds.none(projectedBounds::intersects))
                            assertTrue(perimeterRoadScreenBounds.none(projectedBounds::intersects))
                            assertTrue(routeBounds.none(projectedBounds::intersects))
                            if (width > height) {
                                assertTrue(hudBounds.none(projectedBounds::intersects))
                                assertTrue(controlBounds.none(projectedBounds::intersects))
                                assertTrue(!projectedBounds.intersects(restartBounds))
                            }
                        } else {
                            if (decoration.path.startsWith("nature/")) {
                                assertTrue(
                                    RoadEnvironmentLayout.sidewalkSegments(layout).none(bounds::intersects),
                                    "Street-side landscaping must stay outside pedestrian sidewalk slabs."
                                )
                                assertTrue(
                                    perimeterRoadBounds.none(bounds::intersects),
                                    "Street-side landscaping must not cover the connected perimeter road."
                                )
                            } else {
                                assertTrue(!bounds.intersects(sidewalk), "City-block landscaping must not cover sidewalks.")
                            }
                            assertTrue(routeWorldBounds.none(bounds::intersects))
                            assertTrue(routeBounds.none(bounds::intersects))
                        }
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
                        if (decoration.path.startsWith("city/buildings/") && !decoration.isBackground) {
                            val entrance = decoration.entrancePaths.single()
                            val building = decoration.bounds
                            val sidewalkWidth = roadGeometry.sidewalkWidth
                            val connectsTop = building.bottom >= sidewalk.top &&
                                entrance.bottom <= sidewalk.top - sidewalkWidth &&
                                abs(entrance.top - building.bottom) < 0.001f
                            val connectsBottom = building.top <= sidewalk.bottom &&
                                entrance.top >= sidewalk.bottom + sidewalkWidth &&
                                abs(entrance.bottom - building.top) < 0.001f
                            val connectsLeft = building.right <= sidewalk.left &&
                                entrance.right >= sidewalk.left + sidewalkWidth &&
                                abs(entrance.left - building.right) < 0.001f
                            val connectsRight = building.left >= sidewalk.right &&
                                entrance.left <= sidewalk.right - sidewalkWidth &&
                                abs(entrance.right - building.left) < 0.001f
                            assertTrue(
                                connectsTop || connectsBottom || connectsLeft || connectsRight,
                                "Driveway $entrance does not connect building $building to the road across $sidewalk."
                            )
                            assertTrue(
                                abs(minOf(entrance.width, entrance.height) -
                                    maxOf(8f, layout.cellSize * 0.32f)) < 0.001f
                            )
                            assertTrue(
                                maxOf(entrance.width, entrance.height) <= layout.cellSize * 1.2f,
                                "Driveway for '${decoration.path}' is too long: $entrance."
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
    fun `landscape background scenery stays clear of the board HUD and roads`() {
        val board = BoardSize(8, 12)
        val (level, _) = levelFor(board, ExitSide.RIGHT)
        val landscapeLayout = GameLayout.create(800f, 400f, board)
        val landscapeProjection = WorldProjection.fit(
            WorldProjection.sceneBounds(landscapeLayout),
            WorldProjection.safeViewport(800f, 400f)
        )
        val landscapeBackground = CityDecorationLayout.create(level, landscapeLayout, landscapeProjection)
            .filter(CityDecorationPlacement::isBackground)

        assertTrue(landscapeBackground.isNotEmpty())
        assertTrue(landscapeBackground.any { it.path.startsWith("city/buildings/") })
        assertTrue(landscapeBackground.any { it.path.startsWith("nature/trees/") })
        assertTrue(landscapeBackground.any { it.path.contains("flower") })
        val landscapePaths = landscapeBackground.map { it.path }.toSet()
        assertTrue(EnvironmentSpriteCatalog.treePaths.any(landscapePaths::contains))
        assertTrue(EnvironmentSpriteCatalog.bushPaths.any(landscapePaths::contains))
        assertTrue(EnvironmentSpriteCatalog.grassPaths.any(landscapePaths::contains))
        assertTrue(EnvironmentSpriteCatalog.flowerbedPaths.any(landscapePaths::contains))
        assertTrue(EnvironmentSpriteCatalog.gardenPaths.any(landscapePaths::contains))
        val controls = com.traffic.escape.compat.ui.GameControlsLayout.create(800f, 400f)
        val hudBounds = GameHudLayout.create(landscapeLayout, controls).reservedBounds.map {
            DecorationBounds(it.left, it.bottom, it.right, it.top)
        }

        @Test
        fun `central river island is absent while neighborhood gardens remain in portrait and landscape`() {
            listOf(720f to 1600f, 1600f to 720f).forEach { (width, height) ->
                val board = BoardSize(8, 12)
                val layout = GameLayout.create(width, height, board)
                val projection = WorldProjection.fit(
                    WorldProjection.sceneBounds(layout),
                    WorldProjection.safeViewport(width, height)
                )
                val (level, _) = levelFor(board, ExitSide.RIGHT)
                val gardens = CityDecorationLayout.create(level, layout, projection)
                    .filter { it.path in EnvironmentSpriteCatalog.gardenPaths }

                assertTrue(gardens.isNotEmpty(), "Neighborhood gardens should remain at ${width}x$height.")
                assertTrue(
                    gardens.none { it.width >= layout.cellSize * 4.3f },
                    "The oversized central river-island garden must be absent at ${width}x$height: $gardens."
                )
            }
        }
        val boardBounds = landscapeProjection.project(
            DecorationBounds(
                landscapeLayout.boardLeft,
                landscapeLayout.boardBottom,
                landscapeLayout.boardRight,
                landscapeLayout.boardTop
            )
        )
        val protectedScreenBounds = buildList {
            addAll(hudBounds)
            add(boardBounds)
            addAll(
                RoadEnvironmentLayout.perimeterRoadSurfaceBounds(landscapeLayout)
                    .map(landscapeProjection::project)
            )
            addAll(
                RoadEnvironmentLayout.sidewalkSegments(landscapeLayout)
                    .map(landscapeProjection::project)
            )
            addAll(RoadDepartureLayout.roadSurfaceBounds(level, landscapeLayout, landscapeProjection))
        }
        landscapeBackground.forEach { decoration ->
            assertTrue(
                decoration.bounds.left >= 0f && decoration.bounds.bottom >= 0f &&
                    decoration.bounds.right <= landscapeLayout.screenWidth &&
                    decoration.bounds.top <= landscapeLayout.screenHeight
            )
            assertTrue(protectedScreenBounds.none(decoration.bounds::intersects))
        }
        val projectedCellSize = landscapeLayout.cellSize * landscapeProjection.fitScale
        assertTrue(
            landscapeBackground.filter { it.path.startsWith("city/buildings/") }
                .all { it.height >= projectedCellSize * 2.8f * 3f * 0.9f },
            "Landscape background buildings should retain the 3x scale: " +
                landscapeBackground.filter { it.path.startsWith("city/buildings/") }
                    .map { it.path to it.height } +
                " at projected cell $projectedCellSize."
        )
    }

    @Test
    fun `roadside jungle trees form a dense deterministic line clear of roads pedestrians and HUD on M12`() {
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
        val forestCover = decorations.filter(CityDecorationPlacement::isBackground)
        val allTrees = decorations.filter { it.path.startsWith("nature/trees/") }
        val sidewalkTolerance = layout.cellSize * 0.05f
        val trees = allTrees.filterNot(CityDecorationPlacement::isBackground).filter { tree ->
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
            trees.size >= 8,
            "Expected a dense roadside tree line on Level 1; found ${trees.size} " +
                "(top=$topTrees, bottom=$bottomTrees, left=$leftTrees, right=$rightTrees)."
        )
        assertTrue(
            topTrees >= 1 && bottomTrees >= 1 && leftTrees >= 1 && rightTrees >= 1,
            "Dense tree cover should surround all four road edges; " +
                "top=$topTrees, bottom=$bottomTrees, left=$leftTrees, right=$rightTrees."
        )
        assertTrue(
            trees.map { it.path }.toSet().size >= 4 &&
                trees.none { it.path.contains("flowering") },
            "The jungle tree line should use several existing leafy varieties."
        )
        assertTrue(pedestrianRoutes.isNotEmpty())
        assertEquals(decorations, CityDecorationLayout.create(level, layout, projection))

        allTrees.forEach { tree ->
            val bounds = tree.bounds
            val projected = if (tree.isBackground) bounds else projection.project(bounds)
            assertTrue(!projected.intersects(projection.project(boardBounds)), "Trees must not overlap parking.")
            val overlappingRoad = roadSurfaces.firstOrNull(projected::intersects)
            assertTrue(
                overlappingRoad == null,
                "Tree '${tree.path}' (background=${tree.isBackground}) overlaps projected road $overlappingRoad: $projected."
            )
            assertTrue(vehicleRoutes.none(projected::intersects), "Trees must clear departure and turning routes.")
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
                val projectedSegment = projection.project(segment)
                assertTrue(
                    allTrees.none { tree ->
                        val treeBounds = if (tree.isBackground) tree.bounds else projection.project(tree.bounds)
                        projectedSegment.intersects(treeBounds)
                    },
                    "Trees must not block pedestrian routes."
                )
                assertTrue(
                    forestCover.none { projectedSegment.intersects(it.bounds) },
                    "Forest cover must not block pedestrian routes."
                )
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

    private companion object {
        const val FOREST_EDGE_RATIO = 0.2f
    }
}
