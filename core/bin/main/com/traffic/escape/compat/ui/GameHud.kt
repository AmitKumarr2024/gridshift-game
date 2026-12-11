package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer

class GameHud(
    private val batch: SpriteBatch,
    private val shapes: ShapeRenderer,
    private val font: BitmapFont
) {
    private val layout = GlyphLayout()

    fun draw(levelTitle: String, moves: Int, screen: GameLayout) {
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
        drawText("RESTART", screen.screenWidth / 2f, screen.restartBottom + screen.restartHeight * 0.63f, TEXT_COLOR)
    }

    fun drawWinOverlay(moves: Int, screen: GameLayout) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color(0.015f, 0.025f, 0.05f, 0.84f)
        shapes.rect(0f, 0f, screen.screenWidth, screen.screenHeight)
        shapes.color = PANEL_COLOR
        roundedRect(
            screen.screenWidth * 0.1f,
            screen.screenHeight * 0.34f,
            screen.screenWidth * 0.8f,
            screen.screenHeight * 0.32f,
            screen.screenWidth * 0.045f
        )
        shapes.end()
        drawText("LEVEL COMPLETE!", screen.screenWidth / 2f, screen.screenHeight * 0.59f, WIN_COLOR)
        drawText("Solved in $moves moves", screen.screenWidth / 2f, screen.screenHeight * 0.51f, TEXT_COLOR)
        drawText("Great escape!", screen.screenWidth / 2f, screen.screenHeight * 0.455f, TEXT_COLOR)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = BUTTON_COLOR
        roundedRect(
            screen.screenWidth * 0.3f,
            screen.screenHeight * 0.36f,
            screen.screenWidth * 0.4f,
            screen.screenHeight * 0.06f,
            screen.screenHeight * 0.018f
        )
        shapes.end()
        drawText("PLAY AGAIN", screen.screenWidth / 2f, screen.screenHeight * 0.383f, TEXT_COLOR)
    }

    private fun drawText(text: String, centerX: Float, baselineY: Float, color: Color) {
        layout.setText(font, text)
        batch.begin()
        font.color = color
        font.draw(batch, text, centerX - layout.width / 2f, baselineY)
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
        val PANEL_COLOR = Color(0.08f, 0.13f, 0.21f, 1f)
        val WIN_COLOR = Color(0.35f, 0.9f, 0.7f, 1f)
    }
}
