package com.traffic.escape.compat.screens

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.viewport.ScreenViewport
import com.traffic.escape.compat.engine.MoveCounter
import com.traffic.escape.compat.engine.MoveResult
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.model.BoardState
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Move
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.ui.BoardRenderer
import com.traffic.escape.compat.ui.GameHud
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.RenderPosition
import kotlin.math.abs
import kotlin.math.roundToInt

class GameScreen(
    private val level: LevelDefinition,
    private val carTextures: Map<String, Texture>
) : ScreenAdapter() {
    private val engine = PuzzleEngine(level)
    private val moveCounter = MoveCounter()
    private val viewport = ScreenViewport()
    private val pointerWorld = Vector3()
    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer
    private lateinit var font: BitmapFont
    private lateinit var boardRenderer: BoardRenderer
    private lateinit var hud: GameHud
    private lateinit var layout: GameLayout

    private var state: BoardState = engine.initialState
    private var animation: Animation? = null
    private var blockedTimer = 0f
    private var winVisible = false
    private var drag: Drag? = null

    override fun show() {
        batch = SpriteBatch()
        shapes = ShapeRenderer()
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
        font = BitmapFont()
        font.data.setScale(0.92f)
        boardRenderer = BoardRenderer(shapes, batch, carTextures)
        hud = GameHud(batch, shapes, font)
        viewport.unitsPerPixel = 1f / Gdx.graphics.density.coerceAtLeast(1f)
        resize(Gdx.graphics.width, Gdx.graphics.height)
        Gdx.input.inputProcessor = GameInput()
    }

    override fun resize(width: Int, height: Int) {
        viewport.update(width, height, true)
        layout = GameLayout.create(viewport.worldWidth, viewport.worldHeight, level.board)
        boardRenderer.projection = viewport.camera.combined
        shapes.projectionMatrix = viewport.camera.combined
        batch.projectionMatrix = viewport.camera.combined
    }

    override fun render(delta: Float) {
        val dt = delta.coerceAtMost(0.05f)
        updateAnimation(dt)
        blockedTimer = (blockedTimer - dt).coerceAtLeast(0f)

        Gdx.gl.glClearColor(0.035f, 0.055f, 0.095f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        val positions = renderedPositions()
        boardRenderer.draw(level, layout, positions, blockedTimer)
        hud.draw(level.title, moveCounter.moves, layout)
        if (winVisible) hud.drawWinOverlay(moveCounter.moves, layout)
    }

    override fun hide() {
        if (Gdx.input.inputProcessor is GameInput) Gdx.input.inputProcessor = null
        drag = null
    }

    override fun dispose() {
        if (::font.isInitialized) font.dispose()
        if (::batch.isInitialized) batch.dispose()
        if (::shapes.isInitialized) shapes.dispose()
    }

    private fun updateAnimation(delta: Float) {
        val active = animation ?: return
        active.elapsed += delta
        if (active.elapsed >= active.duration) {
            animation = null
            if (active.escaping) winVisible = true
        }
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
                return
            }
            if (distance < abs(rawDelta)) blockedTimer = 0.22f
            Move(vehicle.id, direction * distance)
        }

        when (val result = engine.applyMove(state, move)) {
            is MoveResult.Failure -> blockedTimer = 0.22f
            is MoveResult.Success -> {
                val old = activeDrag.startPosition
                val nextIndex = engine.vehicles.indexOfFirst { it.id == vehicle.id }
                val end = result.state.positions[nextIndex]
                state = result.state
                moveCounter.record(result)
                animation = Animation(
                    vehicleId = vehicle.id,
                    from = RenderPosition(old.row.toFloat(), old.column.toFloat()),
                    to = RenderPosition(end.row.toFloat(), end.column.toFloat()),
                    duration = if (move.escapes) ESCAPE_ANIMATION_SECONDS else SLIDE_ANIMATION_SECONDS,
                    escaping = move.escapes
                )
            }
        }
    }

    private fun screenToWorld(screenX: Int, screenY: Int): Vector3 {
        pointerWorld.set(screenX.toFloat(), screenY.toFloat(), 0f)
        return viewport.unproject(pointerWorld)
    }

    private fun resetLevel() {
        state = engine.initialState
        moveCounter.reset()
        animation = null
        blockedTimer = 0f
        winVisible = false
        drag = null
    }

    private inner class GameInput : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0 || animation != null) return false
            val world = screenToWorld(screenX, screenY)
            if (layout.containsRestart(world.x, world.y) ||
                (winVisible && layout.containsWinRestart(world.x, world.y))
            ) {
                resetLevel()
                return true
            }
            if (winVisible || state.targetEscaped) return true
            val cell = layout.boardPositionAt(world.x, world.y) ?: return false
            val vehicleId = engine.occupiedCells(state)[cell] ?: return false
            val index = engine.vehicles.indexOfFirst { it.id == vehicleId }
            drag = Drag(vehicleId, world.x, world.y, state.positions[index])
            return true
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            val active = drag ?: return false
            drag = null
            if (pointer != 0 || animation != null) return true
            commitDrag(active, screenX, screenY)
            return true
        }

        override fun touchCancelled(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            drag = null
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
        val escaping: Boolean,
        var elapsed: Float = 0f
    )

    private companion object {
        const val SLIDE_ANIMATION_SECONDS = 0.15f
        const val ESCAPE_ANIMATION_SECONDS = 0.48f
    }
}
