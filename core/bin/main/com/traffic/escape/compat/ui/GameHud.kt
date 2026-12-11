package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer

class GameHud(
    private val batch: SpriteBatch,
    private val shapes: ShapeRenderer,
    private val font: BitmapFont,
    private val uiTextures: Map<String, Texture>
) {
    private val layout = GlyphLayout()

    fun draw(levelTitle: String, moves: Int, screen: GameLayout, ui: GameUiLayout) {
        drawText("$levelTitle", screen.screenWidth / 2f, screen.screenHeight * 0.92f, TITLE_COLOR)
        drawText("Moves: $moves", screen.screenWidth / 2f, screen.screenHeight * 0.79f, TEXT_COLOR)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = BUTTON_COLOR
        roundedRect(
            screen.restartLeft,
            screen.restartBottom,
            screen.restartWidth,
            screen.restartHeight,
            screen.restartHeight * 0.3f
        )
        shapes.end()
        drawSprite("ui/buttons/restart-button.png", ui.restartButton)
        drawText(
            "RESTART",
            screen.restartLeft + screen.restartWidth * 0.63f,
            screen.restartBottom + screen.restartHeight * 0.63f,
            TEXT_COLOR
        )
    }

    fun drawWinOverlay(moves: Int, screen: GameLayout, ui: GameUiLayout) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color(0.015f, 0.025f, 0.05f, 0.84f)
        shapes.rect(0f, 0f, screen.screenWidth, screen.screenHeight)
        shapes.end()
        drawSprite("ui/panels/level-complete-panel.png", ui.completionPanel)
        drawSprite("ui/badges/victory-badge.png", ui.victoryBadge)
        drawFittedText(
            "Solved in $moves moves",
            ui.moveTextCenterX,
            ui.moveTextBaselineY,
            TEXT_COLOR,
            ui.moveTextMaxWidth
        )
    }

    private fun drawText(text: String, centerX: Float, baselineY: Float, color: Color) {
        layout.setText(font, text)
        batch.begin()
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

    private fun roundedRect(x: Float, y: Float, width: Float, height: Float, radius: Float) {
        shapes.rect(x + radius, y, width - radius * 2f, height)
        shapes.rect(x, y + radius, width, height - radius * 2f)
        shapes.circle(x + radius, y + radius, radius, 14)
        shapes.circle(x + width - radius, y + radius, radius, 14)
        shapes.circle(x + radius, y + height - radius, radius, 14)
        shapes.circle(x + width - radius, y + height - radius, radius, 14)
    }

    private companion object {
        val TITLE_COLOR = Color(0.95f, 0.97f, 1f, 1f)
        val TEXT_COLOR = Color(0.86f, 0.9f, 0.96f, 1f)
        val BUTTON_COLOR = Color(0.18f, 0.3f, 0.44f, 1f)
    }
}
