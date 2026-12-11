package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.math.Matrix4
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

class PedestrianAnimator(
    private val frameDurationSeconds: Float = PedestrianAssetCatalog.FRAME_DURATION_SECONDS
) {
    var direction: PedestrianDirection = PedestrianDirection.DOWN
        private set
    var frameIndex: Int = 0
        private set
    private var elapsedInFrame = 0f

    init {
        require(frameDurationSeconds > 0f)
    }

    fun face(nextDirection: PedestrianDirection) {
        if (direction == nextDirection) return
        direction = nextDirection
        frameIndex = 0
        elapsedInFrame = 0f
    }

    fun advance(delta: Float) {
        require(delta >= 0f)
        val total = elapsedInFrame + delta
        val frames = floor(total / frameDurationSeconds).toInt()
        if (frames > 0) {
            frameIndex = (frameIndex + frames) % PedestrianAssetCatalog.FRAMES_PER_DIRECTION
            elapsedInFrame = total - frames * frameDurationSeconds
        } else {
            elapsedInFrame = total
        }
    }
}

data class PedestrianRoute(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val spriteWidth: Float,
    val spriteHeight: Float
) {
    val length: Float
        get() = kotlin.math.hypot(endX - startX, endY - startY)

    val bounds: DecorationBounds
        get() = DecorationBounds(
            min(startX, endX) - spriteWidth / 2f,
            min(startY, endY) - spriteHeight / 2f,
            max(startX, endX) + spriteWidth / 2f,
            max(startY, endY) + spriteHeight / 2f
        )
}

class PedestrianWalker(
    val route: PedestrianRoute,
    initialCharacterIndex: Int,
    private val speed: Float,
    initialDistance: Float = 0f
) {
    private var distance = initialDistance
    private var directionSign = 1
    private val animator = PedestrianAnimator()

    var characterIndex: Int = Math.floorMod(initialCharacterIndex, PedestrianAssetCatalog.characterIds.size)
        private set
    val animationDirection: PedestrianDirection
        get() = animator.direction
    val frameIndex: Int
        get() = animator.frameIndex
    val x: Float
        get() = route.startX + (route.endX - route.startX) * (distance / route.length)
    val y: Float
        get() = route.startY + (route.endY - route.startY) * (distance / route.length)

    init {
        require(route.length > 0f)
        require(speed > 0f)
        require(initialDistance in 0f..route.length)
        faceTravelDirection()
    }

    fun update(delta: Float) {
        require(delta >= 0f)
        var remaining = speed * delta
        while (remaining > 0f) {
            val distanceToEnd = if (directionSign > 0) route.length - distance else distance
            if (remaining < distanceToEnd) {
                distance += directionSign * remaining
                remaining = 0f
            } else {
                distance = if (directionSign > 0) route.length else 0f
                remaining -= distanceToEnd
                directionSign = -directionSign
                characterIndex = (characterIndex + 1) % PedestrianAssetCatalog.characterIds.size
                faceTravelDirection()
            }
        }
        animator.advance(delta)
    }

    private fun faceTravelDirection() {
        val dx = route.endX - route.startX
        val dy = route.endY - route.startY
        val horizontal = abs(dx) >= abs(dy)
        val forward = if (directionSign > 0) 1 else -1
        val direction = if (horizontal) {
            if (dx * forward >= 0f) PedestrianDirection.RIGHT else PedestrianDirection.LEFT
        } else {
            if (dy * forward >= 0f) PedestrianDirection.UP else PedestrianDirection.DOWN
        }
        animator.face(direction)
    }
}

class PedestrianSystem(walkers: List<PedestrianWalker>) {
    private val walkers = walkers.toTypedArray()

    var isPaused: Boolean = false
        private set

    fun setPaused(paused: Boolean) {
        isPaused = paused
    }

    fun update(delta: Float) {
        require(delta >= 0f)
        if (isPaused) return
        walkers.forEach { it.update(delta) }
    }

    fun walker(index: Int): PedestrianWalker = walkers[index]

    val size: Int
        get() = walkers.size
}

object PedestrianLayout {
    private const val MAX_WALKERS = 8
    private const val SCREEN_MARGIN = 5f

    fun create(
        level: LevelDefinition,
        layout: GameLayout,
        ui: GameUiLayout,
        decorations: List<CityDecorationPlacement>
    ): List<PedestrianRoute> {
        val spriteHeight = min(layout.cellSize * 0.52f, 44f)
        val spriteWidth = spriteHeight * PedestrianAssetCatalog.FRAME_WIDTH /
            PedestrianAssetCatalog.FRAME_HEIGHT
        val halfWidth = spriteWidth / 2f
        val halfHeight = spriteHeight / 2f
        val gap = max(3f, layout.cellSize * 0.05f)
        val roadTiles = RoadEnvironmentLayout.create(level, layout)
        val roadBounds = roadTiles.bounds()
        val controls = GameControlsLayout.create(layout.screenWidth, layout.screenHeight)
        val obstacles = buildList {
            addAll(roadTiles.map { it.bounds() })
            addAll(decorations.map { it.bounds })
            add(controls.pause.toDecorationBounds())
            add(controls.undo.toDecorationBounds(paddingBottom = 22f))
            add(controls.hint.toDecorationBounds(paddingBottom = 22f))
            add(controls.zoomOut.toDecorationBounds(paddingTop = 24f))
            add(controls.zoomIn.toDecorationBounds(paddingTop = 24f))
            add(controls.resetZoom.toDecorationBounds(paddingTop = 24f))
            add(
                DecorationBounds(
                    layout.boardLeft,
                    layout.boardBottom,
                    layout.boardLeft + layout.boardSize,
                    layout.boardTop
                )
            )
            add(
                DecorationBounds(
                    layout.restartLeft,
                    layout.restartBottom,
                    layout.restartLeft + layout.restartWidth,
                    layout.restartBottom + layout.restartHeight
                )
            )
            add(ui.restartButton.toDecorationBounds())
            add(
                DecorationBounds(
                    layout.screenWidth * 0.1f,
                    layout.screenHeight * 0.88f,
                    layout.screenWidth * 0.9f,
                    layout.screenHeight * 0.98f
                )
            )
            add(
                DecorationBounds(
                    layout.screenWidth * 0.1f,
                    layout.screenHeight * 0.75f,
                    layout.screenWidth * 0.9f,
                    layout.screenHeight * 0.83f
                )
            )
            addAll(exitCorridors(level, layout))
        }
        val safeBands = listOf(
            roadBounds.top + halfHeight + gap to layout.screenHeight - halfHeight - SCREEN_MARGIN,
            SCREEN_MARGIN + halfHeight to roadBounds.bottom - halfHeight - gap
        )
        val sideBands = listOf(
            SCREEN_MARGIN + halfWidth to roadBounds.left - halfWidth - gap,
            roadBounds.right + halfWidth + gap to layout.screenWidth - halfWidth - SCREEN_MARGIN
        )
        val routes = mutableListOf<PedestrianRoute>()
        val minRouteLength = max(spriteWidth * 2.2f, layout.cellSize * 0.65f)

        sideBands.forEach { (bandStart, bandEnd) ->
            if (bandStart > bandEnd) return@forEach
            var x = bandStart
            val columnSpacing = spriteWidth + gap * 2f
            while (x <= bandEnd && routes.size < MAX_WALKERS) {
                val routeX = x
                val blocked = obstacles
                    .filter { it.left < routeX + halfWidth && it.right > routeX - halfWidth }
                    .map { it.bottom to it.top }
                val intervals = freeIntervals(
                    start = halfHeight + SCREEN_MARGIN,
                    end = layout.screenHeight - halfHeight - SCREEN_MARGIN,
                    blocked = blocked,
                    padding = halfHeight + gap
                )
                intervals.forEach { (bottom, top) ->
                    if (top - bottom < minRouteLength || routes.size >= MAX_WALKERS) return@forEach
                    val candidate = PedestrianRoute(
                        startX = routeX,
                        startY = bottom,
                        endX = routeX,
                        endY = top,
                        spriteWidth = spriteWidth,
                        spriteHeight = spriteHeight
                    )
                    if (routes.none { candidate.bounds.intersects(it.bounds) }) routes += candidate
                }
                x += columnSpacing
            }
        }

        safeBands.forEach { (bandStart, bandEnd) ->
            if (bandStart > bandEnd) return@forEach
            var y = bandStart
            val rowSpacing = spriteHeight + gap * 2f
            while (y <= bandEnd && routes.size < MAX_WALKERS) {
                val routeY = y
                val blocked = obstacles
                    .filter { it.bottom < routeY + halfHeight && it.top > routeY - halfHeight }
                    .map { it.left to it.right }
                val intervals = freeIntervals(
                    start = halfWidth + SCREEN_MARGIN,
                    end = layout.screenWidth - halfWidth - SCREEN_MARGIN,
                    blocked = blocked,
                    padding = halfWidth + gap
                )
                intervals.forEach { (left, right) ->
                    if (right - left < minRouteLength || routes.size >= MAX_WALKERS) return@forEach
                    val candidate = PedestrianRoute(
                        startX = left,
                        startY = routeY,
                        endX = right,
                        endY = routeY,
                        spriteWidth = spriteWidth,
                        spriteHeight = spriteHeight
                    )
                    if (routes.none { candidate.bounds.intersects(it.bounds) }) routes += candidate
                }
                y += rowSpacing
            }
        }
        return routes
    }

    private fun freeIntervals(
        start: Float,
        end: Float,
        blocked: List<Pair<Float, Float>>,
        padding: Float
    ): List<Pair<Float, Float>> {
        var intervals = mutableListOf(start to end)
        blocked.forEach { (blockStart, blockEnd) ->
            val blockedLeft = blockStart - padding
            val blockedRight = blockEnd + padding
            val updated = mutableListOf<Pair<Float, Float>>()
            intervals.forEach { (left, right) ->
                if (blockedRight <= left || blockedLeft >= right) {
                    updated += left to right
                } else {
                    if (blockedLeft > left) updated += left to blockedLeft
                    if (blockedRight < right) updated += blockedRight to right
                }
            }
            intervals = updated
        }
        return intervals
    }

    private fun exitCorridors(level: LevelDefinition, layout: GameLayout): List<DecorationBounds> {
        val target = level.vehicles.firstOrNull { it.id == level.targetVehicleId }
            ?: error("Level '${level.id}' has no target vehicle for pedestrian placement.")
        return level.exits
            .filter { exit ->
                when (exit.side) {
                    ExitSide.LEFT, ExitSide.RIGHT -> target.orientation == Orientation.HORIZONTAL
                    ExitSide.TOP, ExitSide.BOTTOM -> target.orientation == Orientation.VERTICAL
                }
            }
            .flatMap { exit ->
            val path = ExitDrivePath.create(level, layout, exit, target, target.initialPosition())
            val horizontal = abs(path.departureDirection.first) >= abs(path.departureDirection.second)
            val roadTile = RoadTileCatalog.definition(
                if (horizontal) "roads/straight/road-horizontal.png"
                else "roads/straight/road-vertical.png"
            )
            val roadScale = RoadEnvironmentLayout.loopBounds(layout).tileScale
            val halfWidth = max(
                layout.cellSize * 0.62f,
                (if (horizontal) roadTile.height else roadTile.width) * roadScale / 2f
            )
            listOf(
                segmentBounds(path.loopExitPoint, path.departurePoint, halfWidth),
                segmentBounds(path.departurePoint, path.destination, halfWidth)
            )
            }
    }

    private fun segmentBounds(
        start: Pair<Float, Float>,
        end: Pair<Float, Float>,
        padding: Float
    ) = DecorationBounds(
        min(start.first, end.first) - padding,
        min(start.second, end.second) - padding,
        max(start.first, end.first) + padding,
        max(start.second, end.second) + padding
    )

    private fun RoadTilePlacement.bounds() = DecorationBounds(
        centerX - width / 2f,
        centerY - height / 2f,
        centerX + width / 2f,
        centerY + height / 2f
    )

    private fun List<RoadTilePlacement>.bounds() = DecorationBounds(
        minOf { it.centerX - it.width / 2f },
        minOf { it.centerY - it.height / 2f },
        maxOf { it.centerX + it.width / 2f },
        maxOf { it.centerY + it.height / 2f }
    )

    private fun UiBounds.toDecorationBounds(
        paddingBottom: Float = 0f,
        paddingTop: Float = 0f
    ) = DecorationBounds(left, bottom - paddingBottom, right, top + paddingTop)
}

class PedestrianRenderer(
    private val batch: SpriteBatch,
    private val frames: PedestrianFrameSet
) {
    var projection: Matrix4 = Matrix4()
    private var system = PedestrianSystem(emptyList())

    fun resize(
        level: LevelDefinition,
        layout: GameLayout,
        ui: GameUiLayout,
        decorations: List<CityDecorationPlacement>
    ) {
        val routes = PedestrianLayout.create(level, layout, ui, decorations)
        system = PedestrianSystem(
            routes.mapIndexed { index, route ->
                PedestrianWalker(
                    route = route,
                    initialCharacterIndex = index,
                    speed = max(18f, layout.cellSize * 0.42f)
                )
            }
        )
    }

    fun update(delta: Float, paused: Boolean) {
        system.setPaused(paused)
        system.update(delta)
    }

    fun draw(visible: Boolean = true) {
        if (!visible || system.size == 0) return
        batch.projectionMatrix = projection
        batch.setColor(1f, 1f, 1f, 1f)
        batch.begin()
        repeat(system.size) { index ->
            val walker = system.walker(index)
            val characterId = PedestrianAssetCatalog.characterIds[walker.characterIndex]
            val characterFrames = frames[characterId]
                ?: error("No frame regions are loaded for pedestrian '$characterId'.")
            val region = characterFrames[walker.animationDirection.rowIndex][walker.frameIndex]
            batch.draw(
                region,
                walker.x - walker.route.spriteWidth / 2f,
                walker.y - walker.route.spriteHeight / 2f,
                walker.route.spriteWidth,
                walker.route.spriteHeight
            )
        }
        batch.setColor(1f, 1f, 1f, 1f)
        batch.end()
    }
}
