package com.traffic.escape.compat.screens

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.InputProcessor
import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.traffic.escape.compat.ui.ScreenUi
import com.traffic.escape.compat.ui.UiBackdrop
import com.traffic.escape.compat.ui.UiBounds
import com.traffic.escape.compat.settings.UiSettingsRepository
import kotlin.math.min
import kotlin.math.max
import kotlin.math.roundToInt

internal fun smoothLevelLoadingProgress(
    displayedProgress: Float,
    targetProgress: Float,
    delta: Float
): Float {
    val current = displayedProgress.coerceIn(0f, 1f)
    val target = targetProgress.coerceIn(0f, 1f)
    val interpolation = (delta.coerceAtLeast(0f) * PROGRESS_SMOOTHING_RATE).coerceIn(0f, 1f)
    return max(current, current + (target - current) * interpolation)
}

internal fun levelLoadingPercentage(progress: Float): Int =
    (progress.coerceIn(0f, 1f) * 100f).roundToInt()

internal const val MINIMUM_LEVEL_LOADING_SECONDS = 0.55f

internal fun levelLoadingShouldComplete(elapsedSeconds: Float, prepared: Boolean): Boolean =
    prepared && elapsedSeconds >= MINIMUM_LEVEL_LOADING_SECONDS

private const val PROGRESS_SMOOTHING_RATE = 4f

class LevelLoadingScreen(
    uiTextures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    private val onCancel: () -> Unit,
    uiSettings: UiSettingsRepository,
    carTextures: Map<String, Texture> = emptyMap(),
    private val progress: () -> Float,
    private val onComplete: () -> Unit
) : ScreenAdapter() {
    private val ui = ScreenUi(uiTextures, environmentTextures, carTextures, uiSettings, "level-loading")
    private var failed = false
    private var displayedProgress = 0f
    private var elapsed = 0f
    private var prepared = false
    private var completed = false

    private val input: InputProcessor = object : InputAdapter() {
        override fun keyDown(keycode: Int): Boolean {
            return dispatchBackAction(keycode, Input.Keys.BACK, Input.Keys.ESCAPE, onCancel)
        }
    }

    override fun show() {
        Gdx.input.setCatchKey(Input.Keys.BACK, true)
        Gdx.input.setCatchKey(Input.Keys.ESCAPE, true)
        Gdx.input.inputProcessor = input
    }

    override fun hide() {
        if (Gdx.input.inputProcessor === input) Gdx.input.inputProcessor = null
    }

    override fun resize(width: Int, height: Int) = ui.resize(width, height)

    override fun render(delta: Float) {
        val frameDelta = delta.coerceAtLeast(0f)
        elapsed += frameDelta
        if (!failed) {
            displayedProgress = smoothLevelLoadingProgress(displayedProgress, progress(), frameDelta)
        }
        ui.begin(backdrop = UiBackdrop.LOADING)
        val width = ui.viewport.worldWidth
        val height = ui.viewport.worldHeight
        val title = if (failed) "LEVEL COULD NOT BE LOADED" else "GETTING READY"
        ui.drawText(title, width / 2f, height * 0.86f, TITLE, 1.08f, width * 0.88f)
        if (!failed) {
            ui.drawText(
                "SETTING UP YOUR PUZZLE",
                width / 2f,
                height * 0.81f,
                MUTED,
                0.72f,
                width * 0.8f
            )
        }
        ui.drawParkingPreview(
            UiBounds(width * 0.12f, height * 0.39f, width * 0.76f, min(height * 0.23f, 150f)),
            ScreenUi.LOADING_CAR_PATH
        )
        val panelWidth = min(width * 0.82f, 420f)
        val panelHeight = min(height * 0.19f, 132f)
        val panel = UiBounds((width - panelWidth) / 2f, height * 0.1f, panelWidth, panelHeight)
        ui.drawPanel(panel)
        if (!failed) {
            val labelY = panel.bottom + panel.height * 0.82f
            ui.drawText(
                "LOADING LEVEL",
                panel.left + panel.width * 0.28f,
                labelY,
                TEXT,
                0.78f,
                panel.width * 0.5f
            )
            ui.drawText(
                "${levelLoadingPercentage(displayedProgress)}%",
                panel.left + panel.width * 0.83f,
                labelY,
                TITLE,
                0.96f,
                panel.width * 0.22f
            )
            ui.drawProgressBar(
                UiBounds(
                    panel.left + panel.width * 0.08f,
                    panel.bottom + panel.height * 0.22f,
                    panel.width * 0.84f,
                    min(panel.height * 0.2f, 16f)
                ),
                displayedProgress
            )
        } else {
            ui.drawText(
                "LOAD ERROR",
                width / 2f,
                panel.bottom + panel.height * 0.62f,
                TEXT,
                0.9f,
                panel.width * 0.8f
            )
        }
        if (failed) {
            ui.drawText("Press Back to return", width / 2f, height * 0.09f, MUTED, 0.8f, width * 0.9f)
        }
        ui.finishFrame(delta)
        if (!completed && levelLoadingShouldComplete(elapsed, prepared)) {
            completed = true
            onComplete()
        }
    }

    fun showError() {
        failed = true
    }

    fun markPrepared() {
        prepared = true
    }

    override fun dispose() {
        ui.dispose()
    }

    companion object {
        private val TITLE = Color.valueOf("1D6269")
        private val MUTED = Color.valueOf("657986")
        private val TEXT = Color.valueOf("243542")
    }
}
