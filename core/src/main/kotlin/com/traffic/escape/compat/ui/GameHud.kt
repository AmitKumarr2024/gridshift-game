package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.traffic.escape.compat.model.LevelCompletionStats
import kotlin.math.max
import kotlin.math.min

data class GameHudLayout(
    val levelPanel: UiBounds,
    val movePanel: UiBounds,
    val coinPanel: UiBounds,
    val timerPanel: UiBounds,
    val livesPanel: UiBounds,
    val pauseButton: UiBounds,
    val undoButton: UiBounds,
    val hintButton: UiBounds,
    val restartButton: UiBounds
) {
    val reservedBounds: List<UiBounds>
        get() = listOf(
            levelPanel,
            movePanel,
            coinPanel,
            timerPanel,
            livesPanel,
            pauseButton,
            undoButton,
            hintButton,
            restartButton
        )

    companion object {
        fun create(screen: GameLayout, controls: GameControlsLayout): GameHudLayout {
            val panelHeight = min(42f, screen.screenHeight * 0.065f)
            val panelBottom = screen.screenHeight * 0.91f
            return GameHudLayout(
                levelPanel = UiBounds(
                    screen.screenWidth * 0.04f,
                    panelBottom,
                    screen.screenWidth * 0.34f,
                    panelHeight
                ),
                movePanel = UiBounds(
                    screen.screenWidth * 0.41f,
                    panelBottom,
                    screen.screenWidth * 0.19f,
                    panelHeight
                ),
                coinPanel = UiBounds(
                    screen.screenWidth * 0.63f,
                    panelBottom,
                    screen.screenWidth * 0.18f,
                    panelHeight
                ),
                timerPanel = UiBounds(
                    screen.screenWidth * 0.04f,
                    screen.screenHeight * 0.835f,
                    screen.screenWidth * 0.55f,
                    panelHeight
                ),
                livesPanel = UiBounds(
                    screen.screenWidth * 0.62f,
                    screen.screenHeight * 0.835f,
                    screen.screenWidth * 0.25f,
                    panelHeight
                ),
                pauseButton = controls.pause,
                undoButton = controls.undo,
                hintButton = controls.hint,
                restartButton = UiBounds(
                    screen.restartLeft,
                    screen.restartBottom,
                    screen.restartWidth,
                    screen.restartHeight
                )
            )
        }
    }
}

class GameHud(
    private val batch: SpriteBatch,
    private val shapes: ShapeRenderer,
    private val font: BitmapFont,
    private val uiTextures: Map<String, Texture>,
    private val unitsPerPixel: Float = 1f
) {
    private val layout = GlyphLayout()

    fun draw(
        levelTitle: String,
        moves: Int,
        screen: GameLayout,
        controls: GameControlsLayout,
        canUndo: Boolean,
        hint: String?,
        elapsedMillis: Long,
        carsCleared: Int,
        totalCars: Int,
        collisions: Int,
        livesRemaining: Int,
        coins: Int
    ) {
        val hud = GameHudLayout.create(screen, controls)
        val panelHeight = min(42f, screen.screenHeight * 0.065f)
        drawHudPanel(hud.levelPanel)
        drawHudPanel(hud.movePanel)
        drawHudPanel(hud.coinPanel)
        drawHudPanel(hud.timerPanel)
        drawHudPanel(hud.livesPanel)
        drawFittedText(
            levelTitle,
            hud.levelPanel.left + hud.levelPanel.width / 2f,
            hud.levelPanel.bottom + panelHeight * 0.62f,
            TEXT_COLOR,
            hud.levelPanel.width * 0.88f
        )
        drawFittedText(
            "MOVES $moves",
            hud.movePanel.left + hud.movePanel.width / 2f,
            hud.movePanel.bottom + panelHeight * 0.62f,
            TEXT_COLOR,
            hud.movePanel.width * 0.88f
        )
        drawCoinCounter(hud.coinPanel, coins)
        drawFittedText(
            "TIME ${formatElapsedTime(elapsedMillis)}  CARS $carsCleared/$totalCars  HITS $collisions",
            hud.timerPanel.left + hud.timerPanel.width / 2f,
            hud.timerPanel.bottom + panelHeight * 0.62f,
            TEXT_COLOR,
            hud.timerPanel.width * 0.92f
        )
        drawLifePips(hud.livesPanel, livesRemaining)
        drawSpriteFit("ui/buttons/pause-button.png", hud.pauseButton)
        drawHudButton(hud.undoButton, "UNDO", "ui/buttons/back-button.png", canUndo)
        drawHudButton(hud.hintButton, "HINT", "ui/buttons/hint-button.png", true)
        drawHudButton(hud.restartButton, "RESTART", "ui/buttons/restart-button.png", true)
        if (hint != null) {
            val hintBounds = UiBounds(screen.screenWidth * 0.18f, screen.screenHeight * 0.2f, screen.screenWidth * 0.64f, 36f)
            drawHudPanel(hintBounds)
            drawFittedText(
                hint,
                screen.screenWidth / 2f,
                hintBounds.bottom + hintBounds.height * 0.62f,
                TEXT_COLOR,
                hintBounds.width * 0.9f
            )
        }
    }

    fun drawWinOverlay(stats: LevelCompletionStats, screen: GameLayout, ui: GameUiLayout) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color(0.015f, 0.025f, 0.05f, 0.84f)
        shapes.rect(0f, 0f, screen.screenWidth, screen.screenHeight)
        shapes.end()
        val panel = ui.completionPanel
        drawHudPanel(panel)
        drawStars(3, panel.left + panel.width / 2f, panel.top - panel.height * 0.16f, min(34f, panel.height * 0.12f))
        val banner = UiBounds(
            panel.left + panel.width * 0.1f,
            panel.bottom + panel.height * 0.62f,
            panel.width * 0.8f,
            panel.height * 0.16f
        )
        fillRoundRect(banner, banner.height * 0.35f, VICTORY_RED)
        drawText("LEVEL COMPLETE", banner.left + banner.width / 2f, banner.bottom + banner.height * 0.32f, Color.WHITE)
        drawText(
            "TIME ${formatElapsedTime(stats.elapsedTimeMillis)}  CARS ${stats.carsCleared}",
            panel.left + panel.width / 2f,
            panel.bottom + panel.height * 0.46f,
            TEXT_COLOR
        )
        drawText(
            "COLLISIONS ${stats.collisions}  LIVES ${stats.livesRemaining}",
            panel.left + panel.width / 2f,
            panel.bottom + panel.height * 0.3f,
            TEXT_COLOR
        )
    }

    fun drawGameOverOverlay(
        collisions: Int,
        livesRemaining: Int,
        carsCleared: Int,
        totalCars: Int,
        screen: GameLayout,
        ui: GameUiLayout
    ) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color(0.015f, 0.025f, 0.05f, 0.88f)
        shapes.rect(0f, 0f, screen.screenWidth, screen.screenHeight)
        shapes.end()
        val panel = ui.completionPanel
        drawHudPanel(panel)
        drawText(
            "GAME OVER",
            panel.left + panel.width / 2f,
            panel.bottom + panel.height * 0.67f,
            Color(1f, 0.44f, 0.36f, 1f)
        )
        drawText(
            "$collisions COLLISIONS  |  LIVES $livesRemaining",
            panel.left + panel.width / 2f,
            panel.bottom + panel.height * 0.53f,
            TEXT_COLOR
        )
        drawText(
            "CARS CLEARED $carsCleared/$totalCars",
            panel.left + panel.width / 2f,
            panel.bottom + panel.height * 0.42f,
            TEXT_COLOR
        )
        val retry = UiBounds(
            panel.left + panel.width * 0.25f,
            panel.bottom + panel.height * 0.2f,
            panel.width * 0.5f,
            panel.height * 0.14f
        )
        fillRoundRect(retry, retry.height * 0.35f, BUTTON_COLOR)
        drawText("RETRY", retry.left + retry.width / 2f, retry.bottom + retry.height * 0.34f, Color.WHITE)
    }

    private fun drawText(text: String, centerX: Float, baselineY: Float, color: Color) {
        layout.setText(font, text)
        batch.begin()
        val x = GameFont.snapToPixel(centerX - layout.width / 2f, unitsPerPixel)
        val y = GameFont.snapToPixel(baselineY, unitsPerPixel)
        font.color = color
        font.draw(batch, text, x, y)
        batch.end()
    }

    private fun drawFittedText(
        text: String,
        centerX: Float,
        baselineY: Float,
        color: Color,
        maxWidth: Float
    ) {
        layout.setText(font, text)
        val originalScaleX = font.data.scaleX
        val originalScaleY = font.data.scaleY
        val scale = if (layout.width > maxWidth) maxWidth / layout.width else 1f
        font.data.setScale(originalScaleX * scale, originalScaleY * scale)
        drawText(text, centerX, baselineY, color)
        font.data.setScale(originalScaleX, originalScaleY)
    }

    private fun drawSprite(path: String, bounds: UiBounds) {
        val texture = uiTextures[path]
            ?: error("No loaded UI texture is mapped to '$path'.")
        batch.begin()
        batch.draw(texture, bounds.left, bounds.bottom, bounds.width, bounds.height)
        batch.end()
    }

    private fun drawSpriteFit(path: String, bounds: UiBounds) {
        val texture = uiTextures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        val scale = minOf(bounds.width / texture.width, bounds.height / texture.height)
        val width = texture.width * scale
        val height = texture.height * scale
        drawSprite(
            path,
            UiBounds(
                bounds.left + (bounds.width - width) / 2f,
                bounds.bottom + (bounds.height - height) / 2f,
                width,
                height
            )
        )
    }

    private fun drawHudButton(bounds: UiBounds, label: String, iconPath: String, enabled: Boolean) {
        val radius = min(bounds.height * 0.42f, bounds.width * 0.14f)
        fillRoundRect(UiBounds(bounds.left, bounds.bottom - 3f, bounds.width, bounds.height), radius, BUTTON_SHADOW)
        fillRoundRect(bounds, radius, BUTTON_BORDER)
        fillRoundRect(
            UiBounds(bounds.left + 2f, bounds.bottom + 2f, bounds.width - 4f, bounds.height - 4f),
            max(1f, radius - 2f),
            if (enabled) BUTTON_COLOR else BUTTON_DISABLED
        )
        val iconSize = min(bounds.height * 0.58f, bounds.width * 0.27f)
        drawSpriteFit(
            iconPath,
            UiBounds(
                bounds.left + bounds.width * 0.08f,
                bounds.bottom + (bounds.height - iconSize) / 2f,
                iconSize,
                iconSize
            )
        )
        drawText(label, bounds.left + bounds.width * 0.64f, bounds.bottom + bounds.height * 0.62f, if (enabled) TEXT_COLOR else Color.GRAY)
    }

    private fun drawHudPanel(bounds: UiBounds) {
        val radius = min(bounds.height * 0.42f, bounds.width * 0.12f)
        fillRoundRect(UiBounds(bounds.left, bounds.bottom - 2f, bounds.width, bounds.height), radius, BUTTON_SHADOW)
        fillRoundRect(bounds, radius, BUTTON_BORDER)
        fillRoundRect(
            UiBounds(bounds.left + 2f, bounds.bottom + 2f, bounds.width - 4f, bounds.height - 4f),
            max(1f, radius - 2f),
            PANEL_COLOR
        )
    }

    private fun drawCoinCounter(bounds: UiBounds, coins: Int) {
        val iconSize = min(bounds.height * 0.56f, bounds.width * 0.28f)
        drawSpriteFit(
            ScreenUi.COIN_ICON_PATH,
            UiBounds(
                bounds.left + bounds.width * 0.08f,
                bounds.bottom + (bounds.height - iconSize) / 2f,
                iconSize,
                iconSize
            )
        )
        drawFittedText(
            "COINS $coins",
            bounds.left + bounds.width * 0.63f,
            bounds.bottom + bounds.height * 0.62f,
            COIN_TEXT_COLOR,
            bounds.width * 0.62f
        )
    }

    private fun drawLifePips(bounds: UiBounds, livesRemaining: Int) {
        drawText(
            "LIVES",
            bounds.left + bounds.width * 0.27f,
            bounds.bottom + bounds.height * 0.62f,
            TEXT_COLOR
        )
        val radius = bounds.height * 0.14f
        val spacing = bounds.width * 0.17f
        val centerX = bounds.left + bounds.width * 0.57f
        val centerY = bounds.bottom + bounds.height * 0.52f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        repeat(3) { index ->
            val x = centerX + index * spacing
            val alive = index < livesRemaining.coerceIn(0, 3)
            shapes.color = LIFE_OUTLINE
            shapes.circle(x, centerY, radius + 1.5f, 18)
            shapes.color = if (alive) LIFE_ACTIVE else LIFE_INACTIVE
            shapes.circle(x, centerY, radius, 18)
            if (alive) {
                shapes.color = LIFE_HIGHLIGHT
                shapes.circle(x - radius * 0.28f, centerY + radius * 0.3f, radius * 0.22f, 12)
            }
        }
        shapes.end()
    }

    private fun drawStars(count: Int, centerX: Float, centerY: Float, size: Float) {
        val iconWidth = size * 1.02f
        val gap = size * 0.08f
        val total = iconWidth * 3f + gap * 2f
        repeat(3) { index ->
            val path = if (index < count.coerceIn(0, 3)) ScreenUi.STAR_GOLD_PATH else ScreenUi.STAR_OUTLINE_PATH
            drawSpriteFit(
                path,
                UiBounds(centerX - total / 2f + index * (iconWidth + gap), centerY - size / 2f, iconWidth, size)
            )
        }
    }

    private fun fillRoundRect(bounds: UiBounds, requestedRadius: Float, color: Color) {
        val radius = min(requestedRadius, min(bounds.width, bounds.height) / 2f).coerceAtLeast(0f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = color
        shapes.rect(bounds.left + radius, bounds.bottom, max(0f, bounds.width - radius * 2f), bounds.height)
        shapes.rect(bounds.left, bounds.bottom + radius, bounds.width, max(0f, bounds.height - radius * 2f))
        shapes.circle(bounds.left + radius, bounds.bottom + radius, radius, 20)
        shapes.circle(bounds.right - radius, bounds.bottom + radius, radius, 20)
        shapes.circle(bounds.right - radius, bounds.top - radius, radius, 20)
        shapes.circle(bounds.left + radius, bounds.top - radius, radius, 20)
        shapes.end()
    }

    companion object {
        fun formatElapsedTime(timeMillis: Long): String {
            val seconds = (timeMillis / 1_000L).coerceAtLeast(0L)
            return "%02d:%02d".format(seconds / 60L, seconds % 60L)
        }

        val TEXT_COLOR = Color(0.93f, 0.96f, 1f, 1f)
        val COIN_TEXT_COLOR = Color(1f, 0.9f, 0.48f, 1f)
        val BUTTON_COLOR = Color(0.16f, 0.38f, 0.62f, 1f)
        val BUTTON_BORDER = Color(1f, 0.84f, 0.43f, 1f)
        val BUTTON_SHADOW = Color(0.02f, 0.07f, 0.16f, 0.92f)
        val BUTTON_DISABLED = Color(0.24f, 0.31f, 0.4f, 1f)
        val PANEL_COLOR = Color(0.055f, 0.16f, 0.27f, 1f)
        val LIFE_OUTLINE = Color(0.02f, 0.07f, 0.14f, 1f)
        val LIFE_ACTIVE = Color(1f, 0.28f, 0.39f, 1f)
        val LIFE_INACTIVE = Color(0.35f, 0.4f, 0.48f, 1f)
        val LIFE_HIGHLIGHT = Color(1f, 0.8f, 0.78f, 0.9f)
        val VICTORY_RED = Color(0.92f, 0.18f, 0.26f, 1f)
    }
}
