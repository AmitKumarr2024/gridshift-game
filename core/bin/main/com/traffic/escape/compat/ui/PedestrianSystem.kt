package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.math.Matrix4
import com.traffic.escape.compat.model.LevelDefinition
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
    val spriteHeight: Float,
    val waypoints: List<Pair<Float, Float>> = emptyList(),
    val loops: Boolean = false
) {
    val points: List<Pair<Float, Float>>
        get() = if (waypoints.isEmpty()) listOf(startX to startY, endX to endY) else waypoints

    val length: Float
        get() = points.zipWithNext().fold(0f) { total, (start, end) ->
            total + kotlin.math.hypot(end.first - start.first, end.second - start.second)
        }

    val bounds: DecorationBounds
        get() {
            val points = points
            return DecorationBounds(
                points.minOf { it.first } - spriteWidth / 2f,
                points.minOf { it.second } - spriteHeight / 2f,
                points.maxOf { it.first } + spriteWidth / 2f,
                points.maxOf { it.second } + spriteHeight / 2f
            )
        }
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
    private val segments = route.points.zipWithNext().map { (start, end) ->
        Segment(start, end, kotlin.math.hypot(end.first - start.first, end.second - start.second))
    }

    var characterIndex: Int = Math.floorMod(initialCharacterIndex, PedestrianAssetCatalog.characterIds.size)
        private set
    val animationDirection: PedestrianDirection
        get() = animator.direction
    val frameIndex: Int
        get() = animator.frameIndex
    val x: Float
        get() = position().first
    val y: Float
        get() = position().second

    init {
        require(route.length > 0f)
        require(speed > 0f)
        require(initialDistance in 0f..route.length)
        faceTravelDirection()
    }

    fun update(delta: Float) {
        require(delta >= 0f)
        var remaining = speed * delta
        if (route.loops) {
            distance = (distance + remaining).let { it % route.length }
            faceTravelDirection()
            animator.advance(delta)
            return
        }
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
        faceTravelDirection()
        animator.advance(delta)
    }

    private fun faceTravelDirection() {
        val segment = segmentAndOffset(distance).first
        val dx = segment.end.first - segment.start.first
        val dy = segment.end.second - segment.start.second
        val horizontal = abs(dx) >= abs(dy)
        val forward = if (directionSign > 0) 1 else -1
        val direction = if (horizontal) {
            if (dx * forward >= 0f) PedestrianDirection.RIGHT else PedestrianDirection.LEFT
        } else {
            if (dy * forward >= 0f) PedestrianDirection.UP else PedestrianDirection.DOWN
        }
        animator.face(direction)
    }

    private fun position(): Pair<Float, Float> {
        val (segment, remaining) = segmentAndOffset(distance)
        val ratio = if (segment.length == 0f) 0f else remaining / segment.length
        return segment.start.first + (segment.end.first - segment.start.first) * ratio to
            segment.start.second + (segment.end.second - segment.start.second) * ratio
    }

    private fun segmentAndOffset(distance: Float): Pair<Segment, Float> {
        var remaining = distance.coerceIn(0f, route.length)
        segments.forEach { segment ->
            if (remaining <= segment.length) return segment to remaining
            remaining -= segment.length
        }
        return segments.last() to segments.last().length
    }

    private data class Segment(
        val start: Pair<Float, Float>,
        val end: Pair<Float, Float>,
        val length: Float
    )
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
    private const val MAX_WALKERS = 4
    private const val ROUTE_CLEARANCE = 2f

    fun create(
        level: LevelDefinition,
        layout: GameLayout,
        ui: GameUiLayout,
        decorations: List<CityDecorationPlacement>,
        projection: WorldProjection? = null
    ): List<PedestrianRoute> {
        val spriteHeight = min(layout.cellSize * 0.52f, 44f)
        val spriteWidth = spriteHeight * PedestrianAssetCatalog.FRAME_WIDTH /
            PedestrianAssetCatalog.FRAME_HEIGHT

        val city = RoadEnvironmentLayout.cityBounds(layout)
        val board = DecorationBounds(layout.boardLeft, layout.boardBottom, layout.boardRight, layout.boardTop)
        val departureRoads = RoadDepartureLayout.clearanceBounds(level, layout)
        val controls = GameControlsLayout.create(layout.screenWidth, layout.screenHeight)
        val restricted = buildList {
            add(board)
            addAll(departureRoads)
            addAll(decorations.map { it.bounds })
            add(DecorationBounds(
                layout.screenWidth * 0.4f,
                layout.screenHeight * 0.74f,
                layout.screenWidth * 0.6f,
                layout.screenHeight
            ))
            add(DecorationBounds(
                layout.restartLeft,
                layout.restartBottom,
                layout.restartLeft + layout.restartWidth,
                layout.restartBottom + layout.restartHeight
            ))
            add(DecorationBounds(ui.restartButton.left, ui.restartButton.bottom, ui.restartButton.right, ui.restartButton.top))
            addAll(
                listOf(
                    controls.pause,
                    controls.undo.copy(bottom = controls.undo.bottom - 22f),
                    controls.hint.copy(bottom = controls.hint.bottom - 22f)
                ).map { DecorationBounds(it.left, it.bottom, it.right, it.top) }
            )
        }
        val routes = routesAround(city.pedestrianPath, restricted, spriteWidth, spriteHeight)
        val selected = mutableListOf<PedestrianRoute>()
        routes.sortedByDescending { it.length }.forEach { route ->
            if (isClearOnScreen(route, layout, ui, projection) &&
                selected.none { it.bounds.expanded(ROUTE_CLEARANCE).intersects(route.bounds) }
            ) {
                selected += route
            }
        }
        return selected.take(MAX_WALKERS)
    }

    private fun isClearOnScreen(
        route: PedestrianRoute,
        layout: GameLayout,
        ui: GameUiLayout,
        projection: WorldProjection?
    ): Boolean {
        if (projection == null) return true

        val controls = GameControlsLayout.create(layout.screenWidth, layout.screenHeight)
        val protectedBounds = buildList {
            add(DecorationBounds(
                layout.screenWidth * 0.4f,
                layout.screenHeight * 0.74f,
                layout.screenWidth * 0.6f,
                layout.screenHeight
            ))
            add(DecorationBounds(
                layout.restartLeft,
                layout.restartBottom,
                layout.restartLeft + layout.restartWidth,
                layout.restartBottom + layout.restartHeight
            ))
            add(DecorationBounds(
                ui.restartButton.left,
                ui.restartButton.bottom,
                ui.restartButton.right,
                ui.restartButton.top
            ))
            addAll(listOf(controls.pause, controls.undo, controls.hint).map {
                DecorationBounds(it.left, it.bottom, it.right, it.top)
            })
        }
        val screen = DecorationBounds(0f, 0f, layout.screenWidth, layout.screenHeight)
        return route.points.zipWithNext().all { (start, end) ->
            val segment = DecorationBounds(
                min(start.first, end.first) - route.spriteWidth / 2f,
                min(start.second, end.second) - route.spriteHeight / 2f,
                max(start.first, end.first) + route.spriteWidth / 2f,
                max(start.second, end.second) + route.spriteHeight / 2f
            )
            val projected = projection.project(segment)
            projected.left >= screen.left && projected.bottom >= screen.bottom &&
                projected.right <= screen.right && projected.top <= screen.top &&
                protectedBounds.none(projected::intersects)
        }
    }

    private fun routesAround(
        path: DecorationBounds,
        restricted: List<DecorationBounds>,
        spriteWidth: Float,
        spriteHeight: Float
    ): List<PedestrianRoute> {
        val width = path.width
        val height = path.height
        val perimeter = (width + height) * 2f
        val sides = listOf(
            PerimeterSide(0f, width, horizontal = true, fixed = path.bottom, start = path.left, direction = 1f),
            PerimeterSide(width, height, horizontal = false, fixed = path.right, start = path.bottom, direction = 1f),
            PerimeterSide(width + height, width, horizontal = true, fixed = path.top, start = path.right, direction = -1f),
            PerimeterSide(width * 2f + height, height, horizontal = false, fixed = path.left, start = path.top, direction = -1f)
        )
        val blockedIntervals = mutableListOf<BlockedInterval>()
        sides.forEach { side ->
            val halfAlong = if (side.horizontal) spriteWidth / 2f else spriteHeight / 2f
            val halfAcross = if (side.horizontal) spriteHeight / 2f else spriteWidth / 2f
            restricted.forEach { blockedBounds ->
                val bounds = blockedBounds.expanded(ROUTE_CLEARANCE)
                val crossesSide = if (side.horizontal) {
                    bounds.bottom <= side.fixed + halfAcross && bounds.top >= side.fixed - halfAcross
                } else {
                    bounds.left <= side.fixed + halfAcross && bounds.right >= side.fixed - halfAcross
                }
                if (!crossesSide) return@forEach
                val axisStart = (if (side.horizontal) bounds.left else bounds.bottom) - halfAlong
                val axisEnd = (if (side.horizontal) bounds.right else bounds.top) + halfAlong
                val first = (axisStart - side.start) / side.direction
                val second = (axisEnd - side.start) / side.direction
                val localStart = min(first, second).coerceIn(0f, side.length)
                val localEnd = max(first, second).coerceIn(0f, side.length)
                if (localStart < localEnd) {
                    blockedIntervals += BlockedInterval(
                        side.startDistance + localStart,
                        side.startDistance + localEnd
                    )
                }
            }
        }

        val mergedIntervals = mutableListOf<BlockedInterval>()
        blockedIntervals.sortedBy { it.start }.forEach { interval ->
            val previous = mergedIntervals.lastOrNull()
            if (previous != null && interval.start <= previous.end) {
                mergedIntervals[mergedIntervals.lastIndex] = previous.copy(end = max(previous.end, interval.end))
            } else {
                mergedIntervals += interval
            }
        }

        fun pointAt(distance: Float): Pair<Float, Float> {
            val normalized = ((distance % perimeter) + perimeter) % perimeter
            val side = sides.first { normalized <= it.startDistance + it.length }
            val along = (normalized - side.startDistance).coerceIn(0f, side.length)
            val coordinate = (side.start + side.direction * along).coerceIn(
                if (side.horizontal) path.left else path.bottom,
                if (side.horizontal) path.right else path.top
            )
            return if (side.horizontal) coordinate to side.fixed else side.fixed to coordinate
        }

        fun createRoute(start: Float, end: Float, loops: Boolean): PedestrianRoute? {
            if (end - start < max(spriteWidth, spriteHeight) * 1.5f) return null
            val points = mutableListOf(pointAt(start))
            var cycle = floor(start / perimeter).toInt()
            while (cycle * perimeter < end) {
                listOf(0f, width, width + height, width * 2f + height).forEach { corner ->
                    val distance = cycle * perimeter + corner
                    if (distance > start && distance < end) points += pointAt(distance)
                }
                cycle++
            }
            points += pointAt(end)
            return PedestrianRoute(
                startX = points.first().first,
                startY = points.first().second,
                endX = points.last().first,
                endY = points.last().second,
                spriteWidth = spriteWidth,
                spriteHeight = spriteHeight,
                waypoints = points,
                loops = loops
            )
        }

        if (mergedIntervals.isEmpty()) {
            return listOfNotNull(createRoute(0f, perimeter, loops = true))
        }
        return mergedIntervals.indices.mapNotNull { index ->
            val interval = mergedIntervals[index]
            val next = mergedIntervals.getOrNull(index + 1)
            val end = next?.start ?: mergedIntervals.first().start + perimeter
            createRoute(interval.end, end, loops = false)
        }
    }

    private data class PerimeterSide(
        val startDistance: Float,
        val length: Float,
        val horizontal: Boolean,
        val fixed: Float,
        val start: Float,
        val direction: Float
    )

    private data class BlockedInterval(val start: Float, val end: Float)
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
        decorations: List<CityDecorationPlacement>,
        projection: WorldProjection? = null
    ) {
        val routes = PedestrianLayout.create(level, layout, ui, decorations, projection)
        system = PedestrianSystem(
            routes.mapIndexed { index, route ->
                PedestrianWalker(
                    route = route,
                    initialCharacterIndex = index,
                    speed = max(18f, layout.cellSize * 0.42f),
                    initialDistance = route.length * index / max(1, routes.size)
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
        val depthOrder = WorldProjection.backToFront(
            (0 until system.size).map { index ->
                val walker = system.walker(index)
                WorldPoint(walker.x, walker.y)
            }
        )
        depthOrder.forEach { index ->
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
