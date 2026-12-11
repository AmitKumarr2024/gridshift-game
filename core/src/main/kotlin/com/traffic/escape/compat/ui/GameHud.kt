package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import kotlin.math.max
import kotlin.math.min

class GameHud(
    private val batch: SpriteBatch,
    private val shapes: ShapeRenderer,
    private val font: BitmapFont,
    private val uiTextures: Map<String, Texture>
) {
    private val layout = GlyphLayout()

    fun draw(
        levelTitle: String,
        moves: Int,
        screen: GameLayout,
        controls: GameControlsLayout,
        stars: Int,
        canUndo: Boolean,
        hint: String?
    ) {
        val panelHeight = min(42f, screen.screenHeight * 0.065f)
        val panelBottom = screen.screenHeight * 0.91f
        val levelPanel = UiBounds(screen.screenWidth * 0.04f, panelBottom, screen.screenWidth * 0.4f, panelHeight)
        val movePanel = UiBounds(screen.screenWidth * 0.48f, panelBottom, screen.screenWidth * 0.31f, panelHeight)
        drawHudPanel(levelPanel)
        drawHudPanel(movePanel)
        drawText(levelTitle, levelPanel.left + levelPanel.width / 2f, levelPanel.bottom + panelHeight * 0.35f, TEXT_COLOR)
        drawText("Moves: $moves", movePanel.left + movePanel.width / 2f, movePanel.bottom + panelHeight * 0.35f, TEXT_COLOR)
        drawStars(stars, screen.screenWidth * 0.64f, screen.screenHeight * 0.855f, min(22f, screen.screenWidth * 0.06f))
        drawSpriteFit("ui/buttons/pause-button.png", controls.pause)
        drawHudButton(controls.undo, "UNDO", "ui/buttons/back-button.png", canUndo)
        drawHudButton(controls.hint, "HINT", "ui/buttons/hint-button.png", true)
        val restartBounds = UiBounds(screen.restartLeft, screen.restartBottom, screen.restartWidth, screen.restartHeight)
        drawHudButton(restartBounds, "RESTART", "ui/buttons/restart-button.png", true)
        drawCircleControl(controls.zoomOut, "-")
        drawCircleControl(controls.zoomIn, "+")
        drawResetControl(controls.resetZoom)
        if (hint != null) {
            val hintBounds = UiBounds(screen.screenWidth * 0.18f, screen.screenHeight * 0.2f, screen.screenWidth * 0.64f, 36f)
            drawHudPanel(hintBounds)
            drawFittedText(hint, screen.screenWidth / 2f, hintBounds.bottom + 12f, TEXT_COLOR, hintBounds.width * 0.9f)
        }
    }

    fun drawWinOverlay(moves: Int, screen: GameLayout, ui: GameUiLayout) {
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
            "Solved in $moves moves",
            panel.left + panel.width / 2f,
            panel.bottom + panel.height * 0.46f,
            TEXT_COLOR
        )
        drawSpriteFit(
            ScreenUi.COIN_ICON_PATH,
            UiBounds(panel.left + panel.width * 0.32f, panel.bottom + panel.height * 0.25f, panel.height * 0.12f, panel.height * 0.12f)
        )
        drawText("+10", panel.left + panel.width * 0.58f, panel.bottom + panel.height * 0.29f, GOLD_COLOR)
    }

    private fun drawText(text: String, centerX: Float, baselineY: Float, color: Color) {
        layout.setText(font, text)
        batch.begin()
        font.color = SHADOW_COLOR
        font.draw(batch, text, centerX - layout.width / 2f + 1f, baselineY - 2f)
        font.color = color
        font.draw(batch, text, centerX - layout.width / 2f, baselineY)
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
        drawText(label, bounds.left + bounds.width * 0.64f, bounds.bottom + bounds.height * 0.35f, if (enabled) TEXT_COLOR else Color.GRAY)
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

    private fun drawCircleControl(bounds: UiBounds, label: String) {
        val radius = min(bounds.width, bounds.height) / 2f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = BUTTON_SHADOW
        shapes.circle(bounds.left + radius, bounds.bottom + radius - 2f, radius)
        shapes.color = BUTTON_BORDER
        shapes.circle(bounds.left + radius, bounds.bottom + radius, radius)
        shapes.color = BUTTON_COLOR
        shapes.circle(bounds.left + radius, bounds.bottom + radius, radius * 0.84f)
        shapes.end()
        drawText(label, bounds.left + radius, bounds.bottom + radius - bounds.height * 0.16f, TEXT_COLOR)
    }

    private fun drawResetControl(bounds: UiBounds) {
        val radius = min(bounds.width, bounds.height) / 2f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = BUTTON_SHADOW
        shapes.circle(bounds.left + radius, bounds.bottom + radius - 1f, radius)
        shapes.color = BUTTON_BORDER
        shapes.circle(bounds.left + radius, bounds.bottom + radius, radius)
        shapes.color = BUTTON_COLOR
        shapes.circle(bounds.left + radius, bounds.bottom + radius, radius * 0.84f)
        shapes.end()
        val iconSize = radius * 0.82f
        drawSpriteFit(
            "ui/buttons/restart-button.png",
            UiBounds(bounds.left + radius - iconSize / 2f, bounds.bottom + radius - iconSize / 2f, iconSize, iconSize)
        )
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

    private companion object {
        val TEXT_COLOR = Color(0.86f, 0.9f, 0.96f, 1f)
        val BUTTON_COLOR = Color(0.12f, 0.2f, 0.32f, 1f)
        val BUTTON_BORDER = Color(0.96f, 0.86f, 0.55f, 1f)
        val BUTTON_SHADOW = Color(0.02f, 0.09f, 0.17f, 0.92f)
        val BUTTON_DISABLED = Color(0.24f, 0.31f, 0.4f, 1f)
        val PANEL_COLOR = Color(0.035f, 0.12f, 0.23f, 1f)
        val SHADOW_COLOR = Color(0.015f, 0.07f, 0.14f, 1f)
        val VICTORY_RED = Color(0.77f, 0.08f, 0.12f, 1f)
        val GOLD_COLOR = Color(1f, 0.78f, 0.16f, 1f)
    }
}
