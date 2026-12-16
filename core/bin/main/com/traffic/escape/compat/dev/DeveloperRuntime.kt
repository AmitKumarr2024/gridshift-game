package com.traffic.escape.compat.dev

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.InputMultiplexer
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.utils.Align
import com.badlogic.gdx.utils.GdxRuntimeException
import com.badlogic.gdx.utils.TimeUtils
import com.badlogic.gdx.utils.viewport.ScreenViewport
import com.traffic.escape.compat.ui.UiBounds
import com.traffic.escape.compat.dev.DevelopmentTextureOverrides.Companion.DEVELOPMENT_DIRECTORY
import com.traffic.escape.compat.dev.DevelopmentTextureOverrides.Companion.RELOAD_REQUEST_FILE

class DeveloperRuntime {
    val textureOverrides = DevelopmentTextureOverrides()
    private val configRepository = DeveloperUiConfigRepository(
        Gdx.files.external(DevelopmentTextureOverrides.UI_CONFIG_FILE)
    )
    private val overlay = DeveloperOverlay(this)
    private val inputMultiplexer = InputMultiplexer()
    private val pendingAssetPaths = linkedSetOf<String>()
    private var reloadAllAssetsPending = false
    private var reloadUiPending = false
    private var resetUiPending = false
    private var nextRequestPollAt = 0L
    private var uiConfigurationEnabled = true

    init {
        Gdx.files.external(DEVELOPMENT_DIRECTORY).mkdirs()
        configRepository.reload()
        applyUiConfigurationState()
        Gdx.app.log(
            TAG,
            "Development tools enabled; external directory is ${Gdx.files.external(DEVELOPMENT_DIRECTORY).file().absolutePath}."
        )
        inputMultiplexer.addProcessor(overlay)
        DeveloperUiConfigContext.current = configRepository.config
    }

    fun screenConfig(screenName: String): DeveloperScreenUiConfig? =
        if (uiConfigurationEnabled) configRepository.config.screen(screenName) else null

    fun isUiConfigurationEnabled(): Boolean = uiConfigurationEnabled

    fun toggleUiConfiguration() {
        uiConfigurationEnabled = !uiConfigurationEnabled
        applyUiConfigurationState()
        Gdx.app.log(TAG, "Runtime UI configuration ${if (uiConfigurationEnabled) "enabled" else "disabled"}.")
    }

    fun installInputProcessor() {
        val current = Gdx.input.inputProcessor
        if (current === inputMultiplexer) return
        inputMultiplexer.clear()
        inputMultiplexer.addProcessor(overlay)
        if (current !== overlay) current?.let(inputMultiplexer::addProcessor)
        Gdx.input.inputProcessor = inputMultiplexer
    }

    fun processPendingChanges() {
        pollReloadRequest()
        if (resetUiPending) {
            resetUiPending = false
            reloadUiPending = false
            configRepository.reset()
            applyUiConfigurationState()
        } else if (reloadUiPending) {
            reloadUiPending = false
            configRepository.reload()
            applyUiConfigurationState()
        }

        if (reloadAllAssetsPending) {
            reloadAllAssetsPending = false
            pendingAssetPaths.clear()
            textureOverrides.reloadAll()
        } else if (pendingAssetPaths.isNotEmpty()) {
            val paths = pendingAssetPaths.toList()
            pendingAssetPaths.clear()
            textureOverrides.reload(paths)
        }
    }

    fun renderOverlay(screenName: String) {
        overlay.render(screenName)
    }

    fun requestUiReload() {
        reloadUiPending = true
    }

    fun requestUiReset() {
        resetUiPending = true
    }

    fun requestAssetReload() {
        reloadAllAssetsPending = true
    }

    fun dispose() {
        if (Gdx.input.inputProcessor === inputMultiplexer) Gdx.input.inputProcessor = null
        overlay.dispose()
        textureOverrides.dispose()
        if (DeveloperUiConfigContext.current === configRepository.config) {
            DeveloperUiConfigContext.current = null
        }
    }

    private fun pollReloadRequest() {
        val now = TimeUtils.millis()
        if (now < nextRequestPollAt) return
        nextRequestPollAt = now + RELOAD_POLL_INTERVAL_MILLIS

        val requestFile = Gdx.files.external(RELOAD_REQUEST_FILE)
        if (!requestFile.exists()) return
        val request = try {
            requestFile.readString("UTF-8")
        } catch (error: GdxRuntimeException) {
            Gdx.app.error(TAG, "Could not read development reload request.", error)
            return
        }
        if (!requestFile.delete() && requestFile.exists()) {
            Gdx.app.error(TAG, "Could not clear development reload request; it will be retried.")
        }
        Gdx.app.log(TAG, "Processing development reload request.")

        request.lineSequence()
            .map(String::trim)
            .filter(String::isNotEmpty)
            .forEach { entry ->
                when {
                    entry == "ui-config" -> reloadUiPending = true
                    entry == "all" -> reloadAllAssetsPending = true
                    entry.startsWith("delete:") -> pendingAssetPaths += entry.removePrefix("delete:")
                    else -> pendingAssetPaths += entry
                }
            }
    }

    private fun applyUiConfigurationState() {
        DeveloperUiConfigContext.current =
            if (uiConfigurationEnabled) configRepository.config else null
    }

    private companion object {
        const val TAG = "DeveloperRuntime"
        const val RELOAD_POLL_INTERVAL_MILLIS = 350L
    }
}

private class DeveloperOverlay(
    private val runtime: DeveloperRuntime
) : InputAdapter() {
    private val viewport = ScreenViewport()
    private val batch = SpriteBatch()
    private val shapes = ShapeRenderer()
    private val font = BitmapFont()
    private val pointer = Vector2()
    private var visible = false
    private var togglePointer = -1
    private var overlayPointer = -1
    private var tapCount = 0
    private var lastTapAt = 0L
    private var pressedAction = -1
    private var screenWidth = -1
    private var screenHeight = -1

    init {
        viewport.unitsPerPixel = 1f / Gdx.graphics.density.coerceAtLeast(1f)
        resizeIfNeeded()
        font.setUseIntegerPositions(false)
    }

    override fun keyDown(keycode: Int): Boolean {
        if (keycode != Input.Keys.F1) return false
        visible = !visible
        return true
    }

    override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        if (button != Input.Buttons.LEFT) return false
        resizeIfNeeded()
        if (visible) {
            val world = viewport.unproject(this.pointer.set(screenX.toFloat(), screenY.toFloat()))
            if (panelBounds().contains(world.x, world.y)) {
                overlayPointer = pointer
                pressedAction = actionAt(world.x, world.y)
                return true
            }
        }

        if (isModeGestureZone(screenX, screenY)) {
            togglePointer = pointer
            return false
        }
        return false
    }

    override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        if (pointer == togglePointer) {
            togglePointer = -1
            val now = TimeUtils.millis()
            if (now - lastTapAt > MODE_GESTURE_WINDOW_MILLIS) tapCount = 0
            tapCount++
            lastTapAt = now
            if (tapCount >= MODE_GESTURE_TAPS) {
                visible = !visible
                tapCount = 0
            }
            return false
        }

        if (pointer == overlayPointer) {
            overlayPointer = -1
            val action = pressedAction
            pressedAction = -1
            if (action >= 0) {
                val world = viewport.unproject(this.pointer.set(screenX.toFloat(), screenY.toFloat()))
                if (action == actionAt(world.x, world.y)) performAction(action)
            }
            return true
        }
        return false
    }

    fun render(screenName: String) {
        if (!visible) return
        resizeIfNeeded()
        val panel = panelBounds()
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
        shapes.projectionMatrix = viewport.camera.combined
        batch.projectionMatrix = viewport.camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color(0.06f, 0.1f, 0.15f, 0.9f)
        shapes.rect(panel.left, panel.bottom, panel.width, panel.height)
        shapes.color = Color(0.24f, 0.55f, 0.53f, 1f)
        shapes.rect(panel.left, panel.bottom, panel.width, 2f)
        ACTION_LABELS.indices.forEach { index ->
            val bounds = actionBounds(index, panel)
            shapes.color = if (index == pressedAction) {
                Color(0.2f, 0.4f, 0.43f, 1f)
            } else {
                Color(0.12f, 0.2f, 0.25f, 1f)
            }
            shapes.rect(bounds.left, bounds.bottom, bounds.width, bounds.height)
        }
        shapes.end()

        val textScale = 0.75f
        font.data.setScale(textScale)
        font.color = Color.WHITE
        batch.begin()
        font.draw(
            batch,
            "DEV TOOLS | UI CONFIG ${if (runtime.isUiConfigurationEnabled()) "ON" else "OFF"}",
            panel.left + 10f,
            panel.top - 13f,
            panel.width - 20f,
            Align.left,
            true
        )
        font.draw(
            batch,
            "$screenName | ${Gdx.graphics.framesPerSecond} FPS | " +
                "${viewport.worldWidth.toInt()}x${viewport.worldHeight.toInt()} dp / " +
                "${Gdx.graphics.width}x${Gdx.graphics.height} px",
            panel.left + 10f,
            panel.top - 29f,
            panel.width - 20f,
            Align.left,
            true
        )
        ACTION_LABELS.forEachIndexed { index, label ->
            val currentLabel = if (index == ACTION_TOGGLE_UI) {
                if (runtime.isUiConfigurationEnabled()) "UI config ON" else "UI config OFF"
            } else {
                label
            }
            val bounds = actionBounds(index, panel)
            font.draw(
                batch,
                currentLabel,
                bounds.left + 3f,
                bounds.bottom + bounds.height * 0.63f,
                bounds.width - 6f,
                Align.center,
                true
            )
        }
        batch.end()
        font.color = Color.WHITE
        font.data.setScale(1f)
    }

    fun dispose() {
        font.dispose()
        batch.dispose()
        shapes.dispose()
    }

    private fun performAction(action: Int) {
        when (action) {
            ACTION_TOGGLE_UI -> runtime.toggleUiConfiguration()
            ACTION_RELOAD_UI -> runtime.requestUiReload()
            ACTION_RESET_UI -> runtime.requestUiReset()
            ACTION_RELOAD_ASSETS -> runtime.requestAssetReload()
            ACTION_CLOSE -> visible = false
        }
    }

    private fun panelBounds(): UiBounds {
        val width = minOf(viewport.worldWidth - 16f, 440f).coerceAtLeast(1f)
        return UiBounds(8f, viewport.worldHeight - 132f, width, 124f)
    }

    private fun actionBounds(index: Int, panel: UiBounds): UiBounds {
        val topRow = index < 3
        val columns = if (topRow) 3 else 2
        val column = if (topRow) index else index - 3
        val gap = 5f
        val width = (panel.width - 12f - gap * (columns - 1)) / columns
        val rowWidth = columns * width + (columns - 1) * gap
        val left = panel.left + (panel.width - rowWidth) / 2f
        val row = if (topRow) 1 else 0
        return UiBounds(
            left + column * (width + gap),
            panel.bottom + 7f + row * 37f,
            width,
            30f
        )
    }

    private fun actionAt(x: Float, y: Float): Int =
        ACTION_LABELS.indices.firstOrNull { actionBounds(it, panelBounds()).contains(x, y) } ?: -1

    private fun isModeGestureZone(screenX: Int, screenY: Int): Boolean =
        screenY in 0..(screenHeight * MODE_GESTURE_ZONE_HEIGHT_RATIO).toInt() &&
            screenX in (screenWidth * 0.42f).toInt()..(screenWidth * 0.58f).toInt()

    private fun resizeIfNeeded() {
        if (screenWidth == Gdx.graphics.width && screenHeight == Gdx.graphics.height) return
        screenWidth = Gdx.graphics.width
        screenHeight = Gdx.graphics.height
        viewport.update(screenWidth, screenHeight, true)
    }

    private companion object {
        const val ACTION_TOGGLE_UI = 0
        const val ACTION_RELOAD_UI = 1
        const val ACTION_RESET_UI = 2
        const val ACTION_RELOAD_ASSETS = 3
        const val ACTION_CLOSE = 4
        val ACTION_LABELS = listOf(
            "",
            "Reload UI",
            "Reset defaults",
            "Reload assets",
            "Close"
        )
        const val MODE_GESTURE_TAPS = 3
        const val MODE_GESTURE_WINDOW_MILLIS = 1_200L
        const val MODE_GESTURE_ZONE_HEIGHT_RATIO = 0.08f
    }
}
