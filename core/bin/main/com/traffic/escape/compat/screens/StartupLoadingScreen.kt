package com.traffic.escape.compat.screens

import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.Texture
import com.traffic.escape.compat.settings.UiSettingsRepository
import com.traffic.escape.compat.ui.ScreenUi
import com.traffic.escape.compat.ui.UiBackdrop
import com.traffic.escape.compat.ui.UiBounds
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal const val MINIMUM_LOADING_SECONDS = 0.65f

internal fun startupLoadingShouldComplete(elapsedSeconds: Float, assetsReady: Boolean): Boolean =
    assetsReady && elapsedSeconds >= MINIMUM_LOADING_SECONDS

class StartupLoadingScreen(
    uiTextures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    carTextures: Map<String, Texture>,
    private val assetProgress: () -> Float,
    private val assetsReady: () -> Boolean,
    uiSettings: UiSettingsRepository,
    private val onComplete: () -> Unit
) : ScreenAdapter() {
    private val ui = ScreenUi(uiTextures, environmentTextures, carTextures, uiSettings, "startup-loading")
    private var elapsed = 0f
    private var displayedProgress = 0f
    private var completed = false

    override fun render(delta: Float) {
        val frameDelta = delta.coerceAtLeast(0f)
        elapsed += frameDelta
        val ready = assetsReady()
        val targetProgress = if (ready) 1f else assetProgress().coerceIn(0f, 1f)
        val smoothing = (frameDelta * PROGRESS_SMOOTHING_RATE).coerceIn(0f, 1f)
        displayedProgress = max(
            displayedProgress,
            displayedProgress + (targetProgress - displayedProgress) * smoothing
        )
        if (ready && elapsed >= MINIMUM_LOADING_SECONDS) displayedProgress = 1f

        ui.begin(backdrop = UiBackdrop.MODERN_MENU)
        val width = ui.viewport.worldWidth
        val height = ui.viewport.worldHeight
        ui.drawBrandLogo(width / 2f, height * 0.63f, min(width * 0.84f, height * 1.7f))
        ui.drawText(
            "CAR PARKING PUZZLE",
            width / 2f,
            height * 0.56f,
            fontScale = 0.92f,
            maxWidth = width * 0.76f
        )
        ui.drawLoadingIllustration(
            UiBounds(width * 0.12f, height * 0.25f, width * 0.76f, height * 0.27f),
            ScreenUi.LOADING_CAR_PATH
        )
        ui.drawText(
            "Loading...",
            width / 2f,
            height * 0.19f,
            fontScale = 0.92f,
            maxWidth = width * 0.7f
        )
        val bar = UiBounds(width * 0.12f, height * 0.105f, width * 0.76f, min(18f, height * 0.03f))
        ui.drawProgressBar(bar, displayedProgress)
        ui.drawText(
            "${(displayedProgress * 100f).roundToInt()}%",
            width / 2f,
            height * 0.052f,
            fontScale = 0.78f,
            maxWidth = width * 0.3f
        )
        ui.finishFrame(delta)

        if (!completed && startupLoadingShouldComplete(elapsed, ready)) {
            completed = true
            onComplete()
        }
    }

    override fun resize(width: Int, height: Int) = ui.resize(width, height)

    override fun dispose() = ui.dispose()

    private companion object {
        const val PROGRESS_SMOOTHING_RATE = 4f
    }
}
