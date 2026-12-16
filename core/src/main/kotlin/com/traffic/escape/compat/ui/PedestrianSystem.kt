package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.utils.Align
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Vehicle
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.hypot

class PedestrianAnimator(
    private val frameDurationSeconds: Float = PedestrianAssetCatalog.FRAME_DURATION_SECONDS
) {
    var direction: PedestrianDirection = PedestrianDirection.DOWN
        private set
    var frameIndex: Int = 0
        private set
    private var elapsedInFrame = 0f
    private var distanceInGaitCycle = 0f

    init {
        require(frameDurationSeconds > 0f)
    }

    fun face(nextDirection: PedestrianDirection) {
        if (direction == nextDirection) return
        direction = nextDirection
        frameIndex = 0
        elapsedInFrame = 0f
        distanceInGaitCycle = 0f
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

    fun advanceDistance(distance: Float, gaitCycleLength: Float) {
        require(distance >= 0f)
        require(gaitCycleLength > 0f)
        if (distance == 0f) return
        distanceInGaitCycle = (distanceInGaitCycle + distance) % gaitCycleLength
        frameIndex = floor(
            distanceInGaitCycle / gaitCycleLength * PedestrianAssetCatalog.FRAMES_PER_DIRECTION
        ).toInt()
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
    private val routeLength = route.length
    private val gaitCycleLength = (route.spriteHeight * WALK_CYCLE_STRIDE_RATIO).coerceAtLeast(1f)
    private val segments = route.points.zipWithNext().map { (start, end) ->
        Segment(start, end, kotlin.math.hypot(end.first - start.first, end.second - start.second))
    }
    private var positionX = 0f
    private var positionY = 0f

    var characterIndex: Int = Math.floorMod(initialCharacterIndex, PedestrianAssetCatalog.characterIds.size)
        private set
    val animationDirection: PedestrianDirection
        get() = animator.direction
    val frameIndex: Int
        get() = animator.frameIndex
    val x: Float
        get() = positionX
    val y: Float
        get() = positionY

    init {
        require(routeLength > 0f)
        require(speed > 0f)
        require(initialDistance in 0f..routeLength)
        updatePosition()
        faceTravelDirection()
    }

    fun update(delta: Float) {
        require(delta >= 0f)
        val travelledDistance = speed * delta
        var remaining = travelledDistance
        if (route.loops) {
            distance = (distance + remaining).let { it % routeLength }
            updatePosition()
            faceTravelDirection()
            animator.advanceDistance(travelledDistance, gaitCycleLength)
            return
        }
        while (remaining > 0f) {
            val distanceToEnd = if (directionSign > 0) routeLength - distance else distance
            if (remaining < distanceToEnd) {
                distance += directionSign * remaining
                remaining = 0f
            } else {
                distance = if (directionSign > 0) routeLength else 0f
                remaining -= distanceToEnd
                directionSign = -directionSign
                characterIndex = (characterIndex + 1) % PedestrianAssetCatalog.characterIds.size
                faceTravelDirection()
            }
        }
        updatePosition()
        faceTravelDirection()
        animator.advanceDistance(travelledDistance, gaitCycleLength)
    }

    internal fun update(delta: Float, blocksPosition: (Float, Float) -> Boolean) {
        require(delta >= 0f)
        var remaining = speed * delta
        var travelledDistance = 0f
        val maximumStep = (min(route.spriteWidth, route.spriteHeight) * 0.25f).coerceAtLeast(0.5f)
        while (remaining > 0f) {
            val step = min(remaining, maximumStep)
            val previousDistance = distance
            val previousDirection = directionSign
            val previousCharacter = characterIndex
            advanceDistance(step)
            updatePosition()
            if (blocksPosition(x, y)) {
                distance = previousDistance
                directionSign = previousDirection
                characterIndex = previousCharacter
                updatePosition()
                faceTravelDirection()
                break
            }
            travelledDistance += step
            remaining -= step
        }
        faceTravelDirection()
        animator.advanceDistance(travelledDistance, gaitCycleLength)
    }

    private fun advanceDistance(amount: Float) {
        if (route.loops) {
            distance = (distance + amount) % routeLength
            faceTravelDirection()
            return
        }
        var remaining = amount
        while (remaining > 0f) {
            val distanceToEnd = if (directionSign > 0) routeLength - distance else distance
            if (remaining < distanceToEnd) {
                distance += directionSign * remaining
                remaining = 0f
            } else {
                distance = if (directionSign > 0) routeLength else 0f
                remaining -= distanceToEnd
                directionSign = -directionSign
                characterIndex = (characterIndex + 1) % PedestrianAssetCatalog.characterIds.size
                faceTravelDirection()
            }
        }
    }

    private fun faceTravelDirection() {
        val segment = segmentAt(distance)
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

    private fun updatePosition() {
        var remaining = distance.coerceIn(0f, routeLength)
        var segment = segments.last()
        for (candidate in segments) {
            if (remaining <= candidate.length) {
                segment = candidate
                break
            }
            remaining -= candidate.length
        }
        val ratio = if (segment.length == 0f) 0f else remaining / segment.length
        positionX = segment.start.first + (segment.end.first - segment.start.first) * ratio
        positionY = segment.start.second + (segment.end.second - segment.start.second) * ratio
    }

    private fun segmentAt(distance: Float): Segment {
        var remaining = distance.coerceIn(0f, routeLength)
        for (segment in segments) {
            if (remaining <= segment.length) return segment
            remaining -= segment.length
        }
        return segments.last()
    }

    private data class Segment(
        val start: Pair<Float, Float>,
        val end: Pair<Float, Float>,
        val length: Float
    )

    private companion object {
        const val WALK_CYCLE_STRIDE_RATIO = 0.9f
    }
}

data class PedestrianVehicleObstacle(
    var pose: DrivePose,
    val vehicle: Vehicle,
    val cellSize: Float
)

class PedestrianSystem(walkers: List<PedestrianWalker>) {
    private val walkers = walkers.toTypedArray()

    var isPaused: Boolean = false
        private set

    fun setPaused(paused: Boolean) {
        isPaused = paused
    }

    fun update(delta: Float, vehicleObstacles: List<PedestrianVehicleObstacle> = emptyList()) {
        require(delta >= 0f)
        if (isPaused) return
        if (vehicleObstacles.isEmpty()) {
            walkers.forEach { it.update(delta) }
            return
        }
        walkers.forEach { walker ->
            walker.update(delta) { x, y ->
                val halfWidth = walker.route.spriteWidth / 2f
                val halfHeight = walker.route.spriteHeight / 2f
                vehicleObstacles.any { obstacle ->
                    DriveCollision.overlapsRectangle(
                        obstacle.pose,
                        obstacle.vehicle,
                        obstacle.cellSize,
                        x - halfWidth,
                        y - halfHeight,
                        x + halfWidth,
                        y + halfHeight
                    )
                }
            }
        }
    }

    fun walker(index: Int): PedestrianWalker = walkers[index]

    fun blocksVehicle(
        pose: DrivePose,
        vehicle: Vehicle,
        cellSize: Float,
        safetyMargin: Float = cellSize * BLOCKING_MARGIN_CELL_RATIO
    ): Boolean = walkerIndex(pose, vehicle, cellSize, safetyMargin) != null

    fun warningWalkerIndex(
        pose: DrivePose,
        vehicle: Vehicle,
        cellSize: Float,
        safetyMargin: Float = cellSize * WARNING_MARGIN_CELL_RATIO
    ): Int? = walkerIndex(pose, vehicle, cellSize, safetyMargin)

    private fun walkerIndex(
        pose: DrivePose,
        vehicle: Vehicle,
        cellSize: Float,
        safetyMargin: Float
    ): Int? {
        require(cellSize > 0f && safetyMargin >= 0f)
        return walkers.indices.mapNotNull { index ->
            val walker = walkers[index]
            val halfWidth = walker.route.spriteWidth / 2f + safetyMargin
            val halfHeight = walker.route.spriteHeight / 2f + safetyMargin
            val overlaps = DriveCollision.overlapsRectangle(
                pose,
                vehicle,
                cellSize,
                walker.x - halfWidth,
                walker.y - halfHeight,
                walker.x + halfWidth,
                walker.y + halfHeight
            )
            if (!overlaps) return@mapNotNull null
            val deltaX = walker.x - pose.x
            val deltaY = walker.y - pose.y
            index to (deltaX * deltaX + deltaY * deltaY)
        }.minByOrNull { it.second }?.first
    }

    private companion object {
        const val WARNING_MARGIN_CELL_RATIO = 0.55f
        const val BLOCKING_MARGIN_CELL_RATIO = 0.02f
    }

    val size: Int
        get() = walkers.size
}

data class PedestrianCrossingMarking(
    val exit: Exit,
    val centerX: Float,
    val centerY: Float,
    val tangentX: Float,
    val tangentY: Float,
    val roadWidth: Float
) {
    private val bounds by lazy { RoadSurfaceGeometry.crossingBounds(this) }

    fun overlapsVehicle(pose: DrivePose, vehicle: Vehicle, cellSize: Float): Boolean =
        DriveCollision.overlapsRectangle(
            pose,
            vehicle,
            cellSize,
            bounds.left,
            bounds.bottom,
            bounds.right,
            bounds.top
        )
}

object PedestrianLayout {
    private const val MAX_WALKERS = 4
    private const val ROUTE_CLEARANCE = 0.05f

    fun crossingMarkings(
        level: LevelDefinition,
        layout: GameLayout,
        projection: WorldProjection? = null
    ): List<PedestrianCrossingMarking> {
        val spriteHeight = pedestrianSpriteHeight(layout)
        val crossingDistance = pedestrianCorridorOffset(layout, spriteHeight)
        return RoadDepartureLayout.create(level, layout, projection)
            .groupBy { it.exit }
            .values
            .mapNotNull { departures ->
                val departure = departures.firstOrNull() ?: return@mapNotNull null
                val point = pointAlong(departure.centerline, crossingDistance)
                    ?: return@mapNotNull null
                PedestrianCrossingMarking(
                    exit = departure.exit,
                    centerX = point.first.first,
                    centerY = point.first.second,
                    tangentX = point.second.first,
                    tangentY = point.second.second,
                    roadWidth = departure.roadWidth
                )
            }
    }

    fun create(
        level: LevelDefinition,
        layout: GameLayout,
        ui: GameUiLayout,
        decorations: List<CityDecorationPlacement>,
        projection: WorldProjection? = null
    ): List<PedestrianRoute> {
        val spriteHeight = pedestrianSpriteHeight(layout)
        val spriteWidth = spriteHeight * PedestrianAssetCatalog.FRAME_WIDTH /
            PedestrianAssetCatalog.FRAME_HEIGHT

        val board = DecorationBounds(layout.boardLeft, layout.boardBottom, layout.boardRight, layout.boardTop)
        val offset = pedestrianCorridorOffset(layout, spriteHeight)
        val centerline = board.expanded(offset)
        val controls = GameControlsLayout.create(layout.screenWidth, layout.screenHeight)
        val restricted = buildList {
            add(board)
            addAll(decorations.filterNot(CityDecorationPlacement::isBackground).map { it.bounds })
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
        val cornerInset = max(spriteWidth, spriteHeight) + ROUTE_CLEARANCE
        val corridorRoutes = mapOf(
            ExitSide.BOTTOM to PedestrianRoute(
                startX = centerline.left + cornerInset,
                startY = centerline.bottom,
                endX = centerline.right - cornerInset,
                endY = centerline.bottom,
                spriteWidth = spriteWidth,
                spriteHeight = spriteHeight
            ),
            ExitSide.TOP to PedestrianRoute(
                startX = centerline.left + cornerInset,
                startY = centerline.top,
                endX = centerline.right - cornerInset,
                endY = centerline.top,
                spriteWidth = spriteWidth,
                spriteHeight = spriteHeight
            ),
            ExitSide.LEFT to PedestrianRoute(
                startX = centerline.left,
                startY = centerline.bottom + cornerInset,
                endX = centerline.left,
                endY = centerline.top - cornerInset,
                spriteWidth = spriteWidth,
                spriteHeight = spriteHeight
            ),
            ExitSide.RIGHT to PedestrianRoute(
                startX = centerline.right,
                startY = centerline.bottom + cornerInset,
                endX = centerline.right,
                endY = centerline.top - cornerInset,
                spriteWidth = spriteWidth,
                spriteHeight = spriteHeight
            )
        )
        val routes = crossingMarkings(level, layout, projection).mapNotNull { crossing ->
            corridorRoutes[crossing.exit.side]
        }.distinct()
        val selected = mutableListOf<PedestrianRoute>()
        routes.forEach { route ->
            if (isClearOfRestrictedBounds(route, restricted) &&
                isClearOnScreen(route, layout, ui, projection) &&
                selected.none { it.bounds.expanded(ROUTE_CLEARANCE).intersects(route.bounds) }
            ) {
                selected += route
            }
        }
        return selected.take(MAX_WALKERS)
    }

    private fun pedestrianCorridorOffset(layout: GameLayout, spriteHeight: Float): Float {
        val innerRoadEdge = RoadEnvironmentLayout.roadCenterlineOffset(layout) -
            RoadEnvironmentLayout.roadMetrics(layout).roadWidth / 2f
        return innerRoadEdge - spriteHeight / 2f - layout.cellSize * 0.05f
    }

    private fun pedestrianSpriteHeight(layout: GameLayout): Float =
        min(layout.cellSize * 0.78f, 64f)

    private fun pointAlong(
        points: List<RoadCenterlinePoint>,
        requestedDistance: Float
    ): Pair<Pair<Float, Float>, Pair<Float, Float>>? {
        var remaining = requestedDistance
        points.zipWithNext().forEach { (start, end) ->
            val dx = end.x - start.x
            val dy = end.y - start.y
            val length = hypot(dx, dy)
            if (length <= 0.0001f) return@forEach
            if (remaining <= length) {
                return (start.x + dx * remaining / length to start.y + dy * remaining / length) to
                    (dx / length to dy / length)
            }
            remaining -= length
        }
        return null
    }

    private fun isClearOfRestrictedBounds(
        route: PedestrianRoute,
        restricted: List<DecorationBounds>
    ): Boolean = route.points.zipWithNext().all { (start, end) ->
        val segmentBounds = DecorationBounds(
            min(start.first, end.first) - route.spriteWidth / 2f,
            min(start.second, end.second) - route.spriteHeight / 2f,
            max(start.first, end.first) + route.spriteWidth / 2f,
            max(start.second, end.second) + route.spriteHeight / 2f
        )
        restricted.none(segmentBounds::intersects)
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

}

class PedestrianRenderer(
    private val batch: SpriteBatch,
    private val frames: PedestrianFrameSet,
    private val shapes: ShapeRenderer,
    private val font: BitmapFont
) {
    var projection: Matrix4 = Matrix4()
    var uiProjection: Matrix4 = Matrix4()
    private var system = PedestrianSystem(emptyList())
    private val dialogueLayout = GlyphLayout()
    private var dialogueWalkerIndex: Int? = null
    private var worldProjection: WorldProjection? = null
    private var dialogueProtectedBounds: List<UiBounds> = emptyList()
    private var screenWidth = 0f
    private var screenHeight = 0f
    private var cellSize = 0f
    private var depthOrder = IntArray(0)

    fun resize(
        level: LevelDefinition,
        layout: GameLayout,
        ui: GameUiLayout,
        decorations: List<CityDecorationPlacement>,
        projection: WorldProjection? = null
    ) {
        screenWidth = layout.screenWidth
        screenHeight = layout.screenHeight
        cellSize = layout.cellSize
        this.worldProjection = projection
        dialogueProtectedBounds = GameHudLayout.create(
            layout,
            GameControlsLayout.create(layout.screenWidth, layout.screenHeight)
        ).reservedBounds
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
        depthOrder = IntArray(system.size)
    }

    fun update(
        delta: Float,
        paused: Boolean,
        vehicleObstacles: List<PedestrianVehicleObstacle> = emptyList()
    ) {
        system.setPaused(paused)
        system.update(delta, vehicleObstacles)
    }

    fun blocksVehicle(pose: DrivePose, vehicle: Vehicle, cellSize: Float): Boolean =
        system.blocksVehicle(pose, vehicle, cellSize)

    fun walkerNearVehicle(pose: DrivePose, vehicle: Vehicle, cellSize: Float): Int? =
        system.warningWalkerIndex(pose, vehicle, cellSize)

    fun setWarningWalker(index: Int?) {
        require(index == null || index in 0 until system.size)
        dialogueWalkerIndex = index
    }

    fun draw(visible: Boolean = true) {
        if (!visible || system.size == 0) return
        batch.projectionMatrix = projection
        batch.setColor(1f, 1f, 1f, 1f)
        batch.begin()
        for (index in 0 until system.size) {
            var insertion = index - 1
            while (insertion >= 0 && walkerComesBefore(index, depthOrder[insertion])) {
                depthOrder[insertion + 1] = depthOrder[insertion]
                insertion--
            }
            depthOrder[insertion + 1] = index
        }
        for (orderIndex in 0 until system.size) {
            val walker = system.walker(depthOrder[orderIndex])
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

    private fun walkerComesBefore(firstIndex: Int, secondIndex: Int): Boolean {
        val first = system.walker(firstIndex)
        val second = system.walker(secondIndex)
        return first.y > second.y || (first.y == second.y && first.x < second.x)
    }

    fun drawDialogue() {
        val index = dialogueWalkerIndex ?: return
        if (index !in 0 until system.size) return
        val walker = system.walker(index)
        val fontData = font.data
        val scaleX = fontData.scaleX
        val scaleY = fontData.scaleY
        fontData.setScale(scaleX * THOUGHT_TEXT_SCALE, scaleY * THOUGHT_TEXT_SCALE)
        try {
            drawThoughtBubbleDialogue(walker)
        } finally {
            font.color = Color.WHITE
            fontData.setScale(scaleX, scaleY)
        }
    }

    private fun drawThoughtBubbleDialogue(walker: PedestrianWalker) {
        val paddingX = cellSize * THOUGHT_BUBBLE_PADDING_X_RATIO
        val maxBubbleWidth = ThoughtBubbleGeometry.maxWidth(screenWidth, screenHeight)
        val headTop = walker.y + walker.route.spriteHeight / 2f
        val projectedHead = worldProjection?.project(walker.x, headTop)
            ?: WorldPoint(walker.x, headTop)
        val maxTextWidth = (maxBubbleWidth - paddingX * 2f).coerceAtLeast(1f)
        dialogueLayout.setText(
            font,
            WARNING_DIALOGUE,
            DIALOGUE_TEXT,
            maxTextWidth,
            Align.center,
            true
        )
        val lineCount = max(1, ceil(dialogueLayout.height / font.lineHeight).toInt())
        val thoughtBubble = ThoughtBubbleGeometry.layout(
            headX = projectedHead.x,
            headTop = projectedHead.y,
            measuredTextWidth = dialogueLayout.width,
            measuredTextHeight = dialogueLayout.height,
            lineCount = lineCount,
            lineHeight = font.lineHeight,
            cellSize = cellSize,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            protectedBounds = dialogueProtectedBounds
        )

        shapes.projectionMatrix = uiProjection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color.BLACK
        drawThoughtCloud(thoughtBubble, inset = 0f)
        thoughtBubble.dots.forEach { dot ->
            shapes.circle(dot.x, dot.y, dot.radius, THOUGHT_DOT_SEGMENTS)
        }
        shapes.color = Color.WHITE
        drawThoughtCloud(thoughtBubble, thoughtBubble.outlineThickness)
        thoughtBubble.dots.forEach { dot ->
            shapes.circle(
                dot.x,
                dot.y,
                ThoughtBubbleGeometry.dotInnerRadius(dot.radius, thoughtBubble.outlineThickness),
                THOUGHT_DOT_SEGMENTS
            )
        }
        shapes.end()

        batch.projectionMatrix = uiProjection
        batch.begin()
        font.color = DIALOGUE_TEXT
        font.draw(
            batch,
            WARNING_DIALOGUE,
            thoughtBubble.left + (thoughtBubble.width - dialogueLayout.width) / 2f,
            thoughtBubble.bottom + (thoughtBubble.height + dialogueLayout.height) / 2f
        )
        batch.end()
    }

    private fun drawThoughtCloud(layout: ThoughtBubbleShape, inset: Float) {
        val left = layout.left + inset
        val bottom = layout.bottom + inset
        val width = layout.width - inset * 2f
        val height = layout.height - inset * 2f
        val vertices = ThoughtBubbleGeometry.normalizedOutline
        val centerX = left + width / 2f
        val centerY = bottom + height / 2f

        for (index in vertices.indices step 2) {
            val next = (index + 2) % vertices.size
            shapes.triangle(
                centerX,
                centerY,
                left + vertices[index] * width,
                bottom + vertices[index + 1] * height,
                left + vertices[next] * width,
                bottom + vertices[next + 1] * height
            )
        }
    }

    private companion object {
        const val WARNING_DIALOGUE = "Watch out!"
        const val THOUGHT_BUBBLE_PADDING_X_RATIO = 0.22f
        const val THOUGHT_DOT_SEGMENTS = 20
        const val THOUGHT_TEXT_SCALE = 0.72f
        val DIALOGUE_TEXT = Color.BLACK
    }
}
