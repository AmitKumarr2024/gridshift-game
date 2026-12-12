package com.traffic.escape.compat.screens

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.viewport.ScreenViewport
import com.traffic.escape.compat.audio.AudioCue
import com.traffic.escape.compat.audio.GameAudioManager
import com.traffic.escape.compat.audio.MusicTrack
import com.traffic.escape.compat.data.LevelProgressRepository
import com.traffic.escape.compat.engine.ClearanceTimer
import com.traffic.escape.compat.engine.CollisionTracker
import com.traffic.escape.compat.engine.LevelVictoryTrigger
import com.traffic.escape.compat.engine.MoveCounter
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.engine.TapExitController
import com.traffic.escape.compat.engine.TapExitResult
import com.traffic.escape.compat.model.BoardState
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.LevelCompletionStats
import com.traffic.escape.compat.model.Move
import com.traffic.escape.compat.ui.BoardRenderer
import com.traffic.escape.compat.ui.CityDecorationRenderer
import com.traffic.escape.compat.ui.ExitDrivePath
import com.traffic.escape.compat.ui.ExitDriveSequence
import com.traffic.escape.compat.ui.ActiveExitDrive
import com.traffic.escape.compat.ui.ExitDriveSafety
import com.traffic.escape.compat.ui.ExitMotion
import com.traffic.escape.compat.ui.GameHud
import com.traffic.escape.compat.ui.GameFont
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameControlsLayout
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.ui.VehicleCollisionShake
import com.traffic.escape.compat.ui.WorldProjection
import com.traffic.escape.compat.ui.PedestrianFrameSet
import com.traffic.escape.compat.ui.PedestrianRenderer
import com.traffic.escape.compat.ui.RenderPosition
import com.traffic.escape.compat.ui.RoadRenderer
import com.traffic.escape.compat.ui.VisualEffectsRenderer

class GameScreen(
    private val level: LevelDefinition,
    private val effectTextures: Map<String, Texture>,
    private val environmentTextures: Map<String, Texture>,
    private val pedestrianFrames: PedestrianFrameSet,
    private val audioManager: GameAudioManager,
    private val uiTextures: Map<String, Texture>,
    private val progress: LevelProgressRepository,
    private val optimalMoveCount: Int,
    private val onPauseRequest: () -> Unit,
    private val onVictory: (LevelCompletionStats) -> Unit
) : ScreenAdapter() {
    private val engine = PuzzleEngine(level)
    private val moveCounter = MoveCounter()
    private val collisionTracker = CollisionTracker()
    private val tapExitController = TapExitController(engine, collisionTracker)
    private val victoryTrigger = LevelVictoryTrigger()
    private val clearanceTimer = ClearanceTimer()
    private val worldCamera = OrthographicCamera()
    private val uiCamera = OrthographicCamera()
    private val viewport = ScreenViewport(worldCamera)
    private val uiViewport = ScreenViewport(uiCamera)
    private val pointerWorld = Vector3()
    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer
    private lateinit var font: com.badlogic.gdx.graphics.g2d.BitmapFont
    private lateinit var boardRenderer: BoardRenderer
    private lateinit var effectsRenderer: VisualEffectsRenderer
    private lateinit var roadRenderer: RoadRenderer
    private lateinit var cityRenderer: CityDecorationRenderer
    private lateinit var pedestrianRenderer: PedestrianRenderer
    private lateinit var hud: GameHud
    private lateinit var layout: GameLayout
    private lateinit var uiLayout: GameUiLayout
    private lateinit var controls: GameControlsLayout
    private lateinit var worldProjection: WorldProjection

    private var state: BoardState = engine.initialState
    private val exitDrives = linkedMapOf<String, ActiveExit>()
    private val collisionShake = VehicleCollisionShake()
    private val winVisible: Boolean
        get() = victoryTrigger.isTriggered
    private var selectedVehicleId: String? = null
    private var selectionTimer = 0f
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
            font = GameFont.create()
            font.data.setScale(GameFont.atlasScale(0.92f))
            roadRenderer = RoadRenderer(shapes)
            effectsRenderer = VisualEffectsRenderer(batch, effectTextures)
            cityRenderer = CityDecorationRenderer(batch, environmentTextures, shapes)
            pedestrianRenderer = PedestrianRenderer(batch, pedestrianFrames)
            boardRenderer = BoardRenderer(shapes)
            viewport.unitsPerPixel = 1f / Gdx.graphics.density.coerceAtLeast(1f)
            uiViewport.unitsPerPixel = viewport.unitsPerPixel
            hud = GameHud(batch, shapes, font, uiTextures, uiViewport.unitsPerPixel)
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
        worldProjection = WorldProjection.fit(
            WorldProjection.sceneBounds(layout),
            WorldProjection.safeViewport(layout.screenWidth, layout.screenHeight)
        )
        val decorations = cityRenderer.resize(level, layout, worldProjection)
        pedestrianRenderer.resize(level, layout, uiLayout, decorations, worldProjection)
        val worldMatrix = viewport.camera.combined.cpy().mul(worldProjection.matrix())
        boardRenderer.projection = worldMatrix
        roadRenderer.projection = worldMatrix
        roadRenderer.backgroundProjection = viewport.camera.combined
        cityRenderer.projection = worldMatrix
        pedestrianRenderer.projection = worldMatrix
        if (::effectsRenderer.isInitialized) {
            effectsRenderer.projection = worldMatrix
            effectsRenderer.uiProjection = uiViewport.camera.combined
            effectsRenderer.resize(layout)
        }
        shapes.projectionMatrix = worldMatrix
        batch.projectionMatrix = worldMatrix
        roadRenderer.resize(level, layout, worldProjection)
    }

    override fun render(delta: Float) {
        val dt = delta.coerceAtMost(0.05f)
        updateAnimation(dt)
        clearanceTimer.advance(dt, winVisible)
        selectionTimer = (selectionTimer - dt).coerceAtLeast(0f)
        if (selectionTimer == 0f) selectedVehicleId = null

        Gdx.gl.glClearColor(0.035f, 0.055f, 0.095f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        val activeExits = exitDrives.toList().sortedByDescending { (_, active) ->
            active.sequence.pose.x + active.sequence.pose.y
        }
        roadRenderer.draw()
        cityRenderer.draw()
        pedestrianRenderer.update(dt, screenPaused || winVisible || collisionTracker.gameOver)
        pedestrianRenderer.draw()
        val hiddenVehicleIds = engine.vehicles
            .filter { engine.isVehicleCleared(state, it.id) || it.id in exitDrives }
            .mapTo(mutableSetOf()) { it.id }
        boardRenderer.draw(
            level,
            layout,
            renderedPositions(),
            hiddenVehicleIds,
            selectedVehicleId?.takeIf { it !in exitDrives },
            collisionShake
        )
        val activeMotions = activeExits.map { (vehicleId, active) ->
            ExitMotion(vehicleId, active.vehicle, active.sequence.pose)
        }
        effectsRenderer.draw(
            layout = layout,
            driveMotions = activeMotions
        )
        activeExits.forEach { (vehicleId, active) ->
            boardRenderer.drawExitingVehicle(
                level,
                vehicleId,
                layout.cellSize,
                active.sequence.pose,
                highlighted = selectedVehicleId == vehicleId && selectionTimer > 0f
            )
        }
        batch.projectionMatrix = uiViewport.camera.combined
        shapes.projectionMatrix = uiViewport.camera.combined
        hud.draw(
            level.title,
            moveCounter.moves,
            layout,
            controls,
            false,
            hintText,
            clearanceTimer.elapsedMillis(),
            engine.clearedVehicleCount(state),
            engine.vehicles.size,
            collisionTracker.collisions,
            collisionTracker.livesRemaining,
            progress.coinBalance()
        )
        if (winVisible) {
            hud.drawWinOverlay(completionStats(), layout, uiLayout)
            effectsRenderer.drawVictoryCelebration(uiLayout)
        } else if (collisionTracker.gameOver) {
            hud.drawGameOverOverlay(
                collisionTracker.collisions,
                collisionTracker.livesRemaining,
                engine.clearedVehicleCount(state),
                engine.vehicles.size,
                layout,
                uiLayout
            )
        }
        if (victoryNotificationPending) {
            victoryNotificationPending = false
            onVictory(completionStats())
        }
    }

    override fun hide() {
        screenPaused = true
        if (Gdx.input.inputProcessor is GameInput) Gdx.input.inputProcessor = null
        selectedVehicleId = null
        collisionShake.reset()
    }

    override fun pause() {
        screenPaused = true
        collisionShake.reset()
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
        collisionShake.advance(delta)
        ExitDriveSafety.advance(
            exitDrives.map { (vehicleId, active) ->
                ActiveExitDrive(vehicleId, active.vehicle, active.sequence)
            },
            delta,
            layout.cellSize
        )
        val iterator = exitDrives.iterator()
        while (iterator.hasNext()) {
            val (vehicleId, active) = iterator.next()
            if (active.sequence.hasLeftParking && !active.parkingCleared) {
                state = tapExitController.markDeparting(state, vehicleId)
                active.parkingCleared = true
            }
            if (active.sequence.isComplete) {
                check(active.parkingCleared) {
                    "Vehicle '$vehicleId' completed its route without clearing the parking area."
                }
                state = tapExitController.completeExit(state, vehicleId)
                progress.addCoins(COINS_PER_CLEARED_CAR)
                iterator.remove()
            }
        }
        if (victoryTrigger.tryTrigger(
                levelComplete = engine.isLevelComplete(state),
                hasActiveDepartures = exitDrives.isNotEmpty(),
                gameOver = collisionTracker.gameOver
            )
        ) {
            audioManager.play(AudioCue.LEVEL_COMPLETE)
            audioManager.playMusic(MusicTrack.VICTORY)
            victoryNotificationPending = true
        }
        effectsRenderer.update(
            delta,
            exitDrives.map { (vehicleId, active) ->
                ExitMotion(vehicleId, active.vehicle, active.sequence.pose)
            },
            winVisible
        )
        hintTimer = (hintTimer - delta).coerceAtLeast(0f)
        if (hintTimer == 0f) hintText = null
    }

    private fun completionStats() = LevelCompletionStats(
        moves = moveCounter.moves,
        elapsedTimeMillis = clearanceTimer.elapsedMillis(),
        carsCleared = engine.clearedVehicleCount(state),
        collisions = collisionTracker.collisions,
        livesRemaining = collisionTracker.livesRemaining
    )

    private fun renderedPositions(): Map<String, RenderPosition> {
        return engine.vehicles.mapIndexed { index, vehicle ->
            vehicle.id to state.positions[index].let { RenderPosition(it.row.toFloat(), it.column.toFloat()) }
        }.toMap()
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
        collisionTracker.reset()
        clearanceTimer.reset()
        tapExitController.reset()
        exitDrives.clear()
        collisionShake.reset()
        victoryTrigger.reset()
        victoryNotificationPending = false
        selectedVehicleId = null
        selectionTimer = 0f
        hintText = null
        hintTimer = 0f
        effectsRenderer.reset()
    }

    fun restartFromPause() {
        resetLevel()
    }

    private fun requestHint() {
        val move = engine.exitMoves(state).firstOrNull()
        if (move == null) {
            hintText = "No car can exit yet"
        } else {
            hintText = "Tap ${move.vehicleId} to exit"
        }
        hintTimer = HINT_DISPLAY_SECONDS
    }

    private fun tapVehicle(vehicleId: String) {
        clearanceTimer.start()
        selectedVehicleId = vehicleId
        selectionTimer = SELECTION_FEEDBACK_SECONDS
        when (val result = tapExitController.tap(state, vehicleId)) {
            is TapExitResult.Started -> {
                val vehicle = engine.vehicles.first { it.id == vehicleId }
                val position = state.positions[engine.vehicles.indexOf(vehicle)]
                val path = ExitDrivePath.create(
                    level,
                    layout,
                    result.exit,
                    vehicle,
                    position,
                    worldProjection
                )
                val applied = engine.applyMove(state, result.move)
                check(applied is com.traffic.escape.compat.engine.MoveResult.Success) {
                    "Tap controller accepted an exit move the engine rejected."
                }
                moveCounter.record(applied)
                exitDrives[vehicleId] = ActiveExit(
                    vehicle = vehicle,
                    sequence = ExitDriveSequence(path, layout.cellSize * DRIVE_SPEED_CELLS_PER_SECOND)
                )
                audioManager.play(AudioCue.TARGET_EXIT)
            }
            is TapExitResult.Blocked -> {
                collisionShake.start(vehicleId)
                hintText = "Collision! ${result.status.livesRemaining} lives left"
                hintTimer = COLLISION_FEEDBACK_SECONDS
                audioManager.play(AudioCue.INVALID_MOVE)
            }
            is TapExitResult.Waiting -> {
                collisionShake.start(vehicleId)
            }
            TapExitResult.Ignored -> Unit
        }
    }

    private inner class GameInput : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val uiPoint = screenToUi(screenX, screenY)
            if (collisionTracker.gameOver) {
                if (uiLayout.containsRetryAction(uiPoint.x, uiPoint.y)) {
                    audioManager.play(AudioCue.BUTTON_CLICK)
                    resetLevel()
                }
                return true
            }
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
            if (engine.isLevelComplete(state)) return true
            val logical = worldProjection.unproject(world.x, world.y)
            val cell = layout.boardPositionAt(logical.x, logical.y) ?: return false
            val vehicleId = engine.occupiedCells(state)[cell] ?: return false
            tapVehicle(vehicleId)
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

    private data class ActiveExit(
        val vehicle: com.traffic.escape.compat.model.Vehicle,
        val sequence: ExitDriveSequence,
        var parkingCleared: Boolean = false
    )

    private companion object {
        const val DRIVE_SPEED_CELLS_PER_SECOND = 10f
        const val COINS_PER_CLEARED_CAR = 10
        const val HINT_DISPLAY_SECONDS = 3f
        const val COLLISION_FEEDBACK_SECONDS = 1.6f
        const val SELECTION_FEEDBACK_SECONDS = 0.25f
    }
}
