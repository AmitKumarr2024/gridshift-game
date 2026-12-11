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
import kotlin.test.Test
import kotlin.test.assertTrue

class CityDecorationLayoutTest {
    @Test
    fun `decorations stay clear of puzzle roads HUD and all exit routes`() {
        val screenSizes = listOf(400f to 800f, 800f to 400f)
        val exitSides = ExitSide.entries

        screenSizes.forEach { (width, height) ->
            listOf(6, 8, 12).forEach { boardDimension ->
                exitSides.forEach { side ->
                    val board = BoardSize(boardDimension, boardDimension)
                    val layout = GameLayout.create(width, height, board)
                    val (level, target) = levelFor(board, side)
                    val decorations = CityDecorationLayout.create(level, layout)
                    assertTrue(decorations.isNotEmpty(), "Expected decorations for $width x $height, $side.")

                    val roadTiles = RoadEnvironmentLayout.create(level, layout)
                    val boardBounds = DecorationBounds(
                        layout.boardLeft,
                        layout.boardBottom,
                        layout.boardLeft + layout.boardSize,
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

                    decorations.forEach { decoration ->
                        val bounds = decoration.bounds
                        assertTrue(
                            bounds.left >= 0f && bounds.bottom >= 0f &&
                                bounds.right <= width && bounds.top <= height,
                            "Decoration '${decoration.path}' must remain on-screen."
                        )
                        assertTrue(!bounds.intersects(boardBounds), "Decorations must not cover the board.")
                        assertTrue(!bounds.intersects(topHudBounds), "Decorations must not cover the HUD.")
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
                    }
                    assertTrue(
                        decorations.map { it.path }.all(EnvironmentSpriteCatalog.assetPaths::contains),
                        "Every placed sprite must be registered for loading."
                    )
                }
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
            Orientation.HORIZONTAL -> Vehicle("target", orientation, 2, middle, 1)
            Orientation.VERTICAL -> Vehicle("target", orientation, 2, 1, middle)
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
