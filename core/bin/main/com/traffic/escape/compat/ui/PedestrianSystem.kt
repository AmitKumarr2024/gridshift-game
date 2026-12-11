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

    @Suppress("UNUSED_PARAMETER")
    fun create(
        level: LevelDefinition,
        layout: GameLayout,
        ui: GameUiLayout,
        decorations: List<CityDecorationPlacement>
    ): List<PedestrianRoute> {
        val spriteHeight = min(layout.cellSize * 0.52f, 44f)
        val spriteWidth = spriteHeight * PedestrianAssetCatalog.FRAME_WIDTH /
            PedestrianAssetCatalog.FRAME_HEIGHT
        val path = RoadEnvironmentLayout.cityBounds(layout).pedestrianPath
        val left = path.left
        val right = path.right
        val bottom = path.bottom
        val top = path.top
        require(left < right && bottom < top) { "Pedestrian footpath is too small for the current layout." }
        val points = listOf(
            left to bottom,
            right to bottom,
            right to top,
            left to top,
            left to bottom
        )
        val route = PedestrianRoute(
            startX = left,
            startY = bottom,
            endX = left,
            endY = bottom,
            spriteWidth = spriteWidth,
            spriteHeight = spriteHeight,
            waypoints = points,
            loops = true
        )
        require(
            route.bounds.left >= 0f && route.bounds.bottom >= 0f &&
                route.bounds.right <= layout.screenWidth && route.bounds.top <= layout.screenHeight
        ) { "Pedestrian footpath extends outside the screen." }
        require(level.exits.isNotEmpty()) { "Pedestrian paths require a level with an exit." }
        return List(MAX_WALKERS) { route }
    }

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
