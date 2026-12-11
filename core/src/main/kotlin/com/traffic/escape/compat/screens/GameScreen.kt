package com.traffic.escape.compat.screens

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.viewport.ScreenViewport
import com.traffic.escape.compat.audio.AudioCue
import com.traffic.escape.compat.audio.GameAudioManager
import com.traffic.escape.compat.audio.MusicTrack
import com.traffic.escape.compat.engine.MoveCounter
import com.traffic.escape.compat.engine.MoveResult
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.model.BoardState
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Move
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.ui.BoardRenderer
import com.traffic.escape.compat.ui.AmbientTrafficRenderer
import com.traffic.escape.compat.ui.CityDecorationRenderer
import com.traffic.escape.compat.ui.CityDecorationLayout
import com.traffic.escape.compat.ui.ExitDrivePath
import com.traffic.escape.compat.ui.ExitDriveSequence
import com.traffic.escape.compat.ui.GameHud
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameControlsLayout
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.solver.BfsSolver
import com.traffic.escape.compat.solver.SolverResult
import com.traffic.escape.compat.ui.PedestrianFrameSet
import com.traffic.escape.compat.ui.PedestrianRenderer
import com.traffic.escape.compat.ui.RenderPosition
import com.traffic.escape.compat.ui.RoadRenderer
import com.traffic.escape.compat.ui.VisualEffectsRenderer
import kotlin.math.abs
import kotlin.math.roundToInt

class GameScreen(
    private val level: LevelDefinition,
    private val carTextures: Map<String, Texture>,
    private val effectTextures: Map<String, Texture>,
    private val audioManager: GameAudioManager,
    private val pedestrianFrames: PedestrianFrameSet,
    private val roadTextures: Map<String, Texture>,
    private val environmentTextures: Map<String, Texture>,
    private val uiTextures: Map<String, Texture>,
    private val optimalMoveCount: Int,
    private val onPauseRequest: () -> Unit,
    private val onVictory: (Int) -> Unit
) : ScreenAdapter() {
    private val engine = PuzzleEngine(level)
    private val moveCounter = MoveCounter()
    private val worldCamera = OrthographicCamera()
    private val uiCamera = OrthographicCamera()
    private val viewport = ScreenViewport(worldCamera)
    private val uiViewport = ScreenViewport(uiCamera)
    private val pointerWorld = Vector3()
    private val history = ArrayDeque<Snapshot>()
    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer
    private lateinit var font: BitmapFont
    private lateinit var boardRenderer: BoardRenderer
    private lateinit var effectsRenderer: VisualEffectsRenderer
    private lateinit var pedestrianRenderer: PedestrianRenderer
    private lateinit var trafficRenderer: AmbientTrafficRenderer
    private lateinit var roadRenderer: RoadRenderer
    private lateinit var cityDecorationRenderer: CityDecorationRenderer
    private lateinit var hud: GameHud
    private lateinit var layout: GameLayout
    private lateinit var uiLayout: GameUiLayout
    private lateinit var controls: GameControlsLayout

    private var state: BoardState = engine.initialState
    private var animation: Animation? = null
    private var exitDrive: ExitDriveSequence? = null
    private var activeExit: Exit? = null
    private var blockedTimer = 0f
    private var winVisible = false
    private var drag: Drag? = null
    private var screenPaused = false
    private var hintText: String? = null
    private var hintTimer = 0f
    private var victoryNotificationPending = false

    init {
        require(optimalMoveCount > 0) { "A playable level must have a positive optimal move count." }
    }

    override fun show() {
        screenPaused = false
        audioManager.playMusic(MusicTrack.GAMEPLAY)
        if (!::batch.isInitialized) {
            batch = SpriteBatch()
            shapes = ShapeRenderer()
            Gdx.gl.glEnable(GL20.GL_BLEND)
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
            font = BitmapFont()
            font.data.setScale(0.92f)
            roadRenderer = RoadRenderer(shapes, batch, roadTextures)
            effectsRenderer = VisualEffectsRenderer(batch, effectTextures)
            pedestrianRenderer = PedestrianRenderer(batch, pedestrianFrames)
            trafficRenderer = AmbientTrafficRenderer(batch, carTextures)
            cityDecorationRenderer = CityDecorationRenderer(batch, environmentTextures, shapes)
            boardRenderer = BoardRenderer(shapes, batch, carTextures)
            hud = GameHud(batch, shapes, font, uiTextures)
            viewport.unitsPerPixel = 1f / Gdx.graphics.density.coerceAtLeast(1f)
            uiViewport.unitsPerPixel = viewport.unitsPerPixel
            resize(Gdx.graphics.width, Gdx.graphics.height)
        }
        Gdx.input.setCatchKey(Input.Keys.BACK, true)
        Gdx.input.inputProcessor = GameInput()
    }

    override fun resize(width: Int, height: Int) {
        viewport.update(width, height, true)
        uiViewport.update(width, height, true)
        layout = GameLayout.create(viewport.worldWidth, viewport.worldHeight, level.board)
        uiLayout = GameUiLayout.create(layout, Gdx.graphics.density.coerceAtLeast(1f))
        controls = GameControlsLayout.create(uiViewport.worldWidth, uiViewport.worldHeight)
        boardRenderer.projection = viewport.camera.combined
        roadRenderer.projection = viewport.camera.combined
        pedestrianRenderer.projection = viewport.camera.combined
        trafficRenderer.projection = viewport.camera.combined
        if (::effectsRenderer.isInitialized) {
            effectsRenderer.projection = viewport.camera.combined
            effectsRenderer.resize(level, layout)
        }
        cityDecorationRenderer.projection = viewport.camera.combined
        shapes.projectionMatrix = viewport.camera.combined
        batch.projectionMatrix = viewport.camera.combined
        if (::roadRenderer.isInitialized) roadRenderer.resize(level, layout)
        if (::trafficRenderer.isInitialized) trafficRenderer.resize(layout)
        if (::cityDecorationRenderer.isInitialized) {
            cityDecorationRenderer.resize(level, layout)
            pedestrianRenderer.resize(
                level,
                layout,
                uiLayout,
                CityDecorationLayout.create(level, layout)
            )
        }
    }

    override fun render(delta: Float) {
        val dt = delta.coerceAtMost(0.05f)
        updateAnimation(dt)
        blockedTimer = (blockedTimer - dt).coerceAtLeast(0f)

        Gdx.gl.glClearColor(0.035f, 0.055f, 0.095f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        val positions = renderedPositions()
        roadRenderer.draw()
        trafficRenderer.draw(visible = !screenPaused && exitDrive == null && !winVisible)
        cityDecorationRenderer.draw()
        pedestrianRenderer.draw(visible = !screenPaused && exitDrive == null && !winVisible)
        val hiddenVehicleIds = if (exitDrive != null) {
            setOf(level.targetVehicleId)
        } else {
            emptySet()
        }
        boardRenderer.draw(level, layout, positions, blockedTimer, hiddenVehicleIds)
        val activeDrive = exitDrive?.takeUnless { it.isComplete }
        effectsRenderer.draw(
            layout = layout,
            activeExit = activeExit.takeIf { activeDrive != null },
            drivePose = activeDrive?.pose,
            targetVehicle = activeDrive?.let { level.vehicles.first { it.id == level.targetVehicleId } }
        )
        activeDrive?.let {
            boardRenderer.drawEscapingTarget(level, layout.cellSize, it.pose)
        }
        batch.projectionMatrix = uiViewport.camera.combined
        shapes.projectionMatrix = uiViewport.camera.combined
        val stars = currentStars()
        hud.draw(
            level.title,
            moveCounter.moves,
            layout,
            controls,
            stars,
            history.isNotEmpty(),
            hintText
        )
        if (winVisible) {
            hud.drawWinOverlay(moveCounter.moves, layout, uiLayout)
            effectsRenderer.drawVictoryCelebration(uiLayout)
        }
        if (victoryNotificationPending) {
            victoryNotificationPending = false
            onVictory(moveCounter.moves)
        }
    }

    override fun hide() {
        screenPaused = true
        if (::trafficRenderer.isInitialized) trafficRenderer.update(0f, paused = true)
        if (::pedestrianRenderer.isInitialized) pedestrianRenderer.update(0f, paused = true)
        if (Gdx.input.inputProcessor is GameInput) Gdx.input.inputProcessor = null
        drag = null
    }

    override fun pause() {
        screenPaused = true
    }

    override fun resume() {
        screenPaused = false
    }

    override fun dispose() {
        if (::font.isInitialized) font.dispose()
        if (::batch.isInitialized) batch.dispose()
        if (::shapes.isInitialized) shapes.dispose()
    }

    private fun updateAnimation(delta: Float) {
        val cinematicActive = exitDrive != null
        trafficRenderer.update(delta, paused = screenPaused || cinematicActive)
        pedestrianRenderer.update(delta, paused = screenPaused || cinematicActive || winVisible)
        val active = animation
        if (active != null) {
            active.elapsed += delta
            if (active.elapsed >= active.duration) animation = null
        }
        val drive = exitDrive
        drive?.advance(delta)
        effectsRenderer.update(
            delta,
            drive?.takeUnless { it.isComplete }?.pose,
            drive?.isComplete == true
        )
        if (drive?.isComplete == true && !winVisible) {
            winVisible = true
            audioManager.play(AudioCue.LEVEL_COMPLETE)
            audioManager.playMusic(MusicTrack.VICTORY)
            victoryNotificationPending = true
        }
        hintTimer = (hintTimer - delta).coerceAtLeast(0f)
        if (hintTimer == 0f) hintText = null
    }

    private fun renderedPositions(): Map<String, RenderPosition> {
        val result = engine.vehicles.mapIndexed { index, vehicle ->
            vehicle.id to state.positions[index].let { RenderPosition(it.row.toFloat(), it.column.toFloat()) }
        }.toMap()
        val active = animation ?: return result
        val progress = (active.elapsed / active.duration).coerceIn(0f, 1f)
        val eased = 1f - (1f - progress) * (1f - progress) * (1f - progress)
        val from = active.from
        val to = active.to
        val row = from.row + (to.row - from.row) * eased
        val column = from.column + (to.column - from.column) * eased
        return result + (active.vehicleId to RenderPosition(row, column))
    }

    private fun commitDrag(activeDrag: Drag, screenX: Int, screenY: Int) {
        pointerWorld.set(screenX.toFloat(), screenY.toFloat(), 0f)
        viewport.unproject(pointerWorld)
        val vehicle = engine.vehicles.first { it.id == activeDrag.vehicleId }
        val rawDelta = when (vehicle.orientation) {
            Orientation.HORIZONTAL -> ((pointerWorld.x - activeDrag.startX) / layout.cellSize).roundToInt()
            Orientation.VERTICAL -> ((activeDrag.startY - pointerWorld.y) / layout.cellSize).roundToInt()
        }
        if (rawDelta == 0) return

        val direction = rawDelta.compareTo(0)
        val anchor = activeDrag.startPosition
        val requestedExit = if (vehicle.id != level.targetVehicleId) {
            null
        } else {
            when (vehicle.orientation) {
                Orientation.HORIZONTAL -> when {
                    direction > 0 && anchor.column + rawDelta >= level.board.columns -> ExitSide.RIGHT
                    direction < 0 && anchor.column + rawDelta <= -vehicle.length -> ExitSide.LEFT
                    else -> null
                }
                Orientation.VERTICAL -> when {
                    direction > 0 && anchor.row + rawDelta >= level.board.rows -> ExitSide.BOTTOM
                    direction < 0 && anchor.row + rawDelta <= -vehicle.length -> ExitSide.TOP
                    else -> null
                }
            }
        }
        val escapeMove = requestedExit?.let { side ->
            engine.targetEscapeMoves(state).firstOrNull { move ->
                when (side) {
                    ExitSide.LEFT, ExitSide.TOP -> move.deltaCells < 0
                    ExitSide.RIGHT, ExitSide.BOTTOM -> move.deltaCells > 0
                }
            }
        }

        val move = escapeMove ?: run {
            val available = engine.maxMovementDistance(state, vehicle.id, direction)
            val distance = minOf(abs(rawDelta), available)
            if (distance == 0) {
                blockedTimer = 0.22f
                audioManager.play(AudioCue.INVALID_MOVE)
                return
            }
            if (distance < abs(rawDelta)) {
                blockedTimer = 0.22f
                audioManager.play(AudioCue.INVALID_MOVE)
            }
            Move(vehicle.id, direction * distance)
        }

        when (val result = engine.applyMove(state, move)) {
        is MoveResult.Failure -> {
            blockedTimer = 0.22f
            audioManager.play(AudioCue.INVALID_MOVE)
        }
            is MoveResult.Success -> {
                val old = activeDrag.startPosition
                val oldState = state
                val nextIndex = engine.vehicles.indexOfFirst { it.id == vehicle.id }
                val end = result.state.positions[nextIndex]
                state = result.state
                moveCounter.record(result)
                if (move.escapes) {
                    audioManager.play(AudioCue.TARGET_EXIT)
                    val exit = exitForMove(vehicle, move)
                    activeExit = exit
                    val path = ExitDrivePath.create(level, layout, exit, vehicle, old)
                    exitDrive = ExitDriveSequence(
                        path = path,
                        speed = layout.cellSize * DRIVE_SPEED_CELLS_PER_SECOND
                    )
                    animation = null
                } else {
                    history.addLast(Snapshot(oldState, moveCounter.moves - 1))
                    audioManager.play(AudioCue.VEHICLE_MOVED)
                    effectsRenderer.startSlide(vehicle, level.targetVehicleId, old, end, layout)
                    animation = Animation(
                        vehicleId = vehicle.id,
                        from = RenderPosition(old.row.toFloat(), old.column.toFloat()),
                        to = RenderPosition(end.row.toFloat(), end.column.toFloat()),
                        duration = SLIDE_ANIMATION_SECONDS
                    )
                }
            }
        }
    }

    private fun exitForMove(vehicle: com.traffic.escape.compat.model.Vehicle, move: Move) =
        when (vehicle.orientation) {
            Orientation.HORIZONTAL -> if (move.deltaCells > 0) ExitSide.RIGHT else ExitSide.LEFT
            Orientation.VERTICAL -> if (move.deltaCells > 0) ExitSide.BOTTOM else ExitSide.TOP
        }.let { side ->
            val position = when (side) {
                ExitSide.LEFT, ExitSide.RIGHT -> vehicle.row
                ExitSide.TOP, ExitSide.BOTTOM -> vehicle.column
            }
            level.exits.singleOrNull { it.side == side && it.position == position }
                ?: error("No matching $side exit exists for the escaped target.")
        }

    private fun screenToWorld(screenX: Int, screenY: Int): Vector3 {
        pointerWorld.set(screenX.toFloat(), screenY.toFloat(), 0f)
        return viewport.unproject(pointerWorld)
    }

    private fun screenToUi(screenX: Int, screenY: Int): Vector3 {
        pointerWorld.set(screenX.toFloat(), screenY.toFloat(), 0f)
        return uiViewport.unproject(pointerWorld)
    }

    private fun resetLevel() {
        state = engine.initialState
        moveCounter.reset()
        history.clear()
        animation = null
        blockedTimer = 0f
        winVisible = false
        victoryNotificationPending = false
        drag = null
        exitDrive = null
        activeExit = null
        hintText = null
        hintTimer = 0f
        effectsRenderer.reset()
    }

    fun restartFromPause() {
        resetLevel()
    }

    private fun undo() {
        if (history.isEmpty() || animation != null || exitDrive != null || winVisible) return
        val snapshot = history.removeLast()
        state = snapshot.state
        moveCounter.restore(snapshot.moves)
        animation = null
        hintText = null
        effectsRenderer.reset()
    }

    private fun requestHint() {
        val result = BfsSolver().solve(level, state)
        if (result !is SolverResult.Solved || result.solution.isEmpty()) {
            hintText = "No hint available"
        } else {
            val move = result.solution.first()
            val vehicle = engine.vehicles.first { it.id == move.vehicleId }
            val direction = when (vehicle.orientation) {
                Orientation.HORIZONTAL -> if (move.deltaCells > 0) "RIGHT" else "LEFT"
                Orientation.VERTICAL -> if (move.deltaCells > 0) "DOWN" else "UP"
            }
            hintText = "Move ${vehicle.id} $direction"
        }
        hintTimer = HINT_DISPLAY_SECONDS
    }

    private fun currentStars(): Int =
        if (moveCounter.moves <= optimalMoveCount) 3
        else if (moveCounter.moves <= optimalMoveCount + 2) 2
        else 1

    private inner class GameInput : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            if (animation != null || (exitDrive != null && exitDrive?.isComplete == false)) {
                return true
            }

            val uiPoint = screenToUi(screenX, screenY)
            if (handleControlTouch(uiPoint.x, uiPoint.y)) return true
            val world = screenToWorld(screenX, screenY)
            if (winVisible) {
                if (uiLayout.containsCompletionAction(world.x, world.y)) {
                    audioManager.play(AudioCue.BUTTON_CLICK)
                    resetLevel()
                }
                return true
            }
            if (layout.containsRestart(world.x, world.y)) {
                audioManager.play(AudioCue.BUTTON_CLICK)
                resetLevel()
                return true
            }
            if (state.targetEscaped) return true
            val cell = layout.boardPositionAt(world.x, world.y) ?: return false
            val vehicleId = engine.occupiedCells(state)[cell] ?: return false
            val index = engine.vehicles.indexOfFirst { it.id == vehicleId }
            drag = Drag(vehicleId, world.x, world.y, state.positions[index])
            return true
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val active = drag ?: return false
            drag = null
            if (animation != null) return true
            commitDrag(active, screenX, screenY)
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            return pointer == 0 && drag != null
        }

        override fun touchCancelled(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0) return false
            drag = null
            return true
        }

        override fun keyDown(keycode: Int): Boolean {
            if (keycode != Input.Keys.BACK && keycode != Input.Keys.ESCAPE) return false
            onPauseRequest()
            return true
        }

        private fun handleControlTouch(uiX: Float, uiY: Float): Boolean {
            when {
                controls.pause.contains(uiX, uiY) -> {
                    audioManager.play(AudioCue.BUTTON_CLICK)
                    onPauseRequest()
                }
                controls.undo.contains(uiX, uiY) -> {
                    audioManager.play(AudioCue.BUTTON_CLICK)
                    undo()
                }
                controls.hint.contains(uiX, uiY) -> {
                    audioManager.play(AudioCue.BUTTON_CLICK)
                    requestHint()
                }
                layout.containsRestart(uiX, uiY) -> {
                    audioManager.play(AudioCue.BUTTON_CLICK)
                    resetLevel()
                }
                else -> return false
            }
            return true
        }
    }

    private data class Drag(
        val vehicleId: String,
        val startX: Float,
        val startY: Float,
        val startPosition: Position
    )

    private data class Animation(
        val vehicleId: String,
        val from: RenderPosition,
        val to: RenderPosition,
        val duration: Float,
        var elapsed: Float = 0f
    )

    private data class Snapshot(val state: BoardState, val moves: Int)

    private companion object {
        const val SLIDE_ANIMATION_SECONDS = 0.15f
        const val DRIVE_SPEED_CELLS_PER_SECOND = 4f
        const val HINT_DISPLAY_SECONDS = 3f
    }
}
