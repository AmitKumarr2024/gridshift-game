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
import com.traffic.escape.compat.engine.VehicleMovementController
import com.traffic.escape.compat.model.BoardState
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.LevelCompletionStats
import com.traffic.escape.compat.model.Move
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.solver.BfsSolver
import com.traffic.escape.compat.solver.SolverResult
import com.traffic.escape.compat.ui.BoardRenderer
import com.traffic.escape.compat.ui.CarSpriteCatalog
import com.traffic.escape.compat.ui.CityDecorationRenderer
import com.traffic.escape.compat.ui.ElasticObstacleResponse
import com.traffic.escape.compat.ui.ExitDrivePath
import com.traffic.escape.compat.ui.ExitDriveSequence
import com.traffic.escape.compat.ui.ActiveExitDrive
import com.traffic.escape.compat.ui.ExitDriveSafety
import com.traffic.escape.compat.ui.ExitMotion
import com.traffic.escape.compat.ui.GameHud
import com.traffic.escape.compat.ui.GameFont
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameControlsLayout
import com.traffic.escape.compat.ui.GameControl
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.ui.VehicleCollisionShake
import com.traffic.escape.compat.ui.WorldProjection
import com.traffic.escape.compat.ui.PedestrianFrameSet
import com.traffic.escape.compat.ui.PedestrianRenderer
import com.traffic.escape.compat.ui.ParkingBoardGeometry
import com.traffic.escape.compat.ui.RenderPosition
import com.traffic.escape.compat.ui.RoadRenderer
import com.traffic.escape.compat.ui.VisualEffectsRenderer
import com.traffic.escape.compat.ui.VehicleVisualType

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
    private val vehicleMovementController = VehicleMovementController(engine)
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
    private val elasticObstacleResponse = ElasticObstacleResponse()
    private val winVisible: Boolean
        get() = victoryTrigger.isTriggered
    private var selectedVehicleId: String? = null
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
            collisionShake,
            elasticObstacleResponse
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
                highlighted = selectedVehicleId == vehicleId,
                collisionShake = collisionShake
            )
        }
        batch.projectionMatrix = uiViewport.camera.combined
        shapes.projectionMatrix = uiViewport.camera.combined
        hud.draw(
            level.title,
            moveCounter.moves,
            layout,
            controls,
            hintText,
            clearanceTimer.elapsedMillis(),
            engine.clearedVehicleCount(state),
            engine.vehicles.size,
            collisionTracker.collisions,
            collisionTracker.livesRemaining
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
        elasticObstacleResponse.advance(delta)
        if (!screenPaused) {
            vehicleMovementController.advance(delta)?.let(::completeVehicleMotion)
        }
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
        val positions = engine.vehicles.mapIndexed { index, vehicle ->
            vehicle.id to state.positions[index].let { RenderPosition(it.row.toFloat(), it.column.toFloat()) }
        }.toMap().toMutableMap()
        vehicleMovementController.pose()?.let { pose ->
            positions[pose.vehicleId] = RenderPosition(pose.row, pose.column)
        }
        return positions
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
        vehicleMovementController.reset()
        moveCounter.reset()
        collisionTracker.reset()
        clearanceTimer.reset()
        tapExitController.reset()
        exitDrives.clear()
        collisionShake.reset()
        elasticObstacleResponse.reset()
        victoryTrigger.reset()
        victoryNotificationPending = false
        selectedVehicleId = null
        hintText = null
        hintTimer = 0f
        effectsRenderer.reset()
    }

    fun restartFromPause() {
        resetLevel()
    }

    private fun requestHint() {
        if (exitDrives.isNotEmpty() || vehicleMovementController.activeVehicleId != null) {
            hintText = "Wait for cars to stop"
            hintTimer = HINT_DISPLAY_SECONDS
            return
        }
        hintText = when (val result = BfsSolver().solve(level, state)) {
            is SolverResult.Solved -> {
                val move = result.solution.firstOrNull()
                when {
                    move == null -> "Level already cleared"
                    move.escapes -> "Drag ${move.vehicleId} toward its exit"
                    else -> {
                        val vehicle = engine.vehicles.first { it.id == move.vehicleId }
                        val direction = when (vehicle.orientation) {
                            Orientation.HORIZONTAL -> if (move.deltaCells > 0) "right" else "left"
                            Orientation.VERTICAL -> if (move.deltaCells > 0) "down" else "up"
                        }
                        "Move ${move.vehicleId} $direction ${kotlin.math.abs(move.deltaCells)}"
                    }
                }
            }
            is SolverResult.Unsolvable -> "No solution found"
            is SolverResult.SearchLimitExceeded -> "Hint search limit reached"
            is SolverResult.InvalidLevel -> "Hint unavailable"
        }
        hintTimer = HINT_DISPLAY_SECONDS
    }

    private fun completeVehicleMotion(completion: com.traffic.escape.compat.engine.VehicleMotionCompletion) {
        completion.move?.let { move ->
            when (val applied = engine.applyMove(state, move)) {
                is com.traffic.escape.compat.engine.MoveResult.Success -> {
                    state = applied.state
                    if (!completion.exitRequested) moveCounter.record(applied)
                }
                is com.traffic.escape.compat.engine.MoveResult.Failure -> {
                    error("Vehicle movement controller generated an illegal move: ${applied.reason}")
                }
            }
        }
        if (completion.exitRequested) startVehicleExit(completion.vehicleId)
    }

    private fun startVehicleExit(vehicleId: String) {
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
                // Keep occupancy until the departure animation clears the parking area.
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

    private fun recordVehicleImpact(impact: com.traffic.escape.compat.engine.VehicleMotionImpact) {
        collisionShake.startImpact(
            impact.movingVehicleId,
            impact.struckVehicleId,
            impact.normalX,
            impact.normalY
        )
        impact.curbId?.let { curbSide ->
            val side = ExitSide.valueOf(curbSide.uppercase())
            val motionPose = vehicleMovementController.pose() ?: return@let
            val alongEdge = when (side) {
                ExitSide.LEFT, ExitSide.RIGHT ->
                    layout.boardTop - (motionPose.row + 0.5f) * layout.cellSize
                ExitSide.TOP, ExitSide.BOTTOM ->
                    layout.boardLeft + (motionPose.column + 0.5f) * layout.cellSize
            }
            ParkingBoardGeometry.curbSegmentId(level, layout, side, alongEdge)?.let { segmentId ->
                elasticObstacleResponse.start(segmentId, impact.normalX, impact.normalY)
            }
        }
        audioManager.play(AudioCue.INVALID_MOVE)
    }

    private fun maximumVehicleSpeed(vehicle: Vehicle): Float =
        when (CarSpriteCatalog.skinFor(vehicle, level.targetVehicleId).type) {
            VehicleVisualType.COMPACT -> 2.4f
            VehicleVisualType.SEDAN -> 2f
            VehicleVisualType.SUV -> 1.7f
            VehicleVisualType.VAN -> 1.45f
        }

    private fun axisCoordinate(vehicle: Vehicle, logicalX: Float, logicalY: Float): Float =
        when (vehicle.orientation) {
            Orientation.HORIZONTAL -> (logicalX - layout.boardLeft) / layout.cellSize
            Orientation.VERTICAL -> (layout.boardTop - logicalY) / layout.cellSize
        }

    private inner class GameInput : InputAdapter() {
        private var dragVehicleId: String? = null
        private var dragStartAxisCoordinate = 0f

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
            if (engine.isLevelComplete(state)) return true
            val logical = worldProjection.unproject(world.x, world.y)
            val cell = layout.boardPositionAt(logical.x, logical.y) ?: return false
            val vehicleId = engine.occupiedCells(state)[cell] ?: return false
            if (vehicleMovementController.activeVehicleId != null) return true
            if (selectedVehicleId != vehicleId) {
                selectedVehicleId = vehicleId
                return true
            }
            val vehicle = engine.vehicles.first { it.id == vehicleId }
            if (vehicleMovementController.begin(state, vehicleId, maximumVehicleSpeed(vehicle))) {
                clearanceTimer.start()
                dragVehicleId = vehicleId
                dragStartAxisCoordinate = axisCoordinate(vehicle, logical.x, logical.y)
            }
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            val vehicleId = dragVehicleId ?: return false
            if (pointer != 0) return false
            val vehicle = engine.vehicles.first { it.id == vehicleId }
            val world = screenToWorld(screenX, screenY)
            val logical = worldProjection.unproject(world.x, world.y)
            val delta = axisCoordinate(vehicle, logical.x, logical.y) - dragStartAxisCoordinate
            vehicleMovementController.dragTo(state, delta)?.let(::recordVehicleImpact)
            return true
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0 || dragVehicleId == null) return false
            vehicleMovementController.release()
            dragVehicleId = null
            return true
        }

        override fun keyDown(keycode: Int): Boolean {
            if (keycode != Input.Keys.BACK && keycode != Input.Keys.ESCAPE) return false
            onPauseRequest()
            return true
        }

        private fun handleControlTouch(uiX: Float, uiY: Float): Boolean {
            when (controls.activeControlAt(uiX, uiY)) {
                GameControl.Pause -> {
                    audioManager.play(AudioCue.BUTTON_CLICK)
                    onPauseRequest()
                }
                GameControl.Restart -> {
                    audioManager.play(AudioCue.BUTTON_CLICK)
                    resetLevel()
                }
                GameControl.Hint -> {
                    audioManager.play(AudioCue.BUTTON_CLICK)
                    requestHint()
                }
                null -> return false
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
    }
}
