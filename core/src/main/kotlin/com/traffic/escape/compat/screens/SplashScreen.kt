package com.traffic.escape.compat.screens

import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.traffic.escape.compat.settings.UiSettingsRepository
import com.traffic.escape.compat.ui.ScreenUi
import com.traffic.escape.compat.ui.UiBackdrop
import com.traffic.escape.compat.ui.UiBounds
import kotlin.math.min

internal const val MINIMUM_SPLASH_SECONDS = 2f

internal fun splashShouldTransition(elapsedSeconds: Float, splashArtworkReady: Boolean = true): Boolean =
    splashArtworkReady && elapsedSeconds >= MINIMUM_SPLASH_SECONDS

class SplashScreen(
    uiTextures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    private val carTextures: Map<String, Texture>,
    private val uiSettings: UiSettingsRepository,
    private val splashArtworkReady: () -> Boolean,
    private val onReady: () -> Unit
) : ScreenAdapter() {
    private val ui = ScreenUi(
        textures = uiTextures,
        environmentTextures = environmentTextures,
        carTextures = carTextures,
        uiSettings = uiSettings,
        screenName = "splash"
    )
    private var elapsed = 0f
    private var transitioned = false

    override fun render(delta: Float) {
        elapsed += delta.coerceAtLeast(0f)
        ui.begin(backdrop = UiBackdrop.SPLASH)
        val width = ui.viewport.worldWidth
        val height = ui.viewport.worldHeight
        ui.drawCoverSpriteIfLoaded(ScreenUi.SPLASH_SCENE_PATH)

        val logoPanel = UiBounds(width * 0.17f, height * 0.59f, width * 0.66f, height * 0.34f)
        ui.drawModernPanel(logoPanel, fillAlpha = 0.82f, accent = true)

        val iconSize = min(width * 0.2f, height * 0.12f)
        ui.drawFittedSpriteIfLoaded(
            ScreenUi.GAME_ICON_PATH,
            UiBounds(width / 2f - iconSize / 2f, height * 0.78f, iconSize, iconSize)
        )
        ui.drawText(
            "CAR PARKING",
            width / 2f,
            height * 0.73f,
            fontScale = 1.18f,
            maxWidth = logoPanel.width * 0.9f,
            maxHeight = height * 0.06f
        )
        ui.drawText(
            "PUZZLE",
            width / 2f,
            height * 0.68f,
            color = Color.valueOf("FFD166"),
            fontScale = 1.02f,
            maxWidth = logoPanel.width * 0.9f,
            maxHeight = height * 0.05f
        )
        ui.drawText(
            "THINK · SLIDE · ESCAPE",
            width / 2f,
            height * 0.625f,
            color = Color.valueOf("A8E7FF"),
            fontScale = 0.8f,
            maxWidth = logoPanel.width * 0.9f,
            maxHeight = height * 0.04f
        )
        ui.drawParkingSign(UiBounds(width * 0.03f, height * 0.59f, width * 0.13f, height * 0.15f))
        ui.drawTrafficCone(UiBounds(width * 0.84f, height * 0.59f, width * 0.13f, height * 0.12f))

        ui.finishFrame(delta)

        if (!transitioned && splashShouldTransition(elapsed, splashArtworkReady())) {
            transitioned = true
            onReady()
        }
    }

    override fun resize(width: Int, height: Int) = ui.resize(width, height)

    override fun dispose() = ui.dispose()
}
