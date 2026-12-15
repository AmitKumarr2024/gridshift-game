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
    val levelText: UiBounds,
    val livesPanel: UiBounds,
    val movePanel: UiBounds,
    val carsPanel: UiBounds,
    val pauseButton: UiBounds,
    val undoButton: UiBounds,
    val hintButton: UiBounds,
    val restartButton: UiBounds
) {
    val reservedBounds: List<UiBounds>
        get() = listOf(
            levelPanel,
            livesPanel,
            movePanel,
            carsPanel,
            pauseButton,
            undoButton,
            hintButton,
            restartButton
        )

    companion object {
        fun create(screen: GameLayout, controls: GameControlsLayout): GameHudLayout =
            create(screen.screenWidth, screen.screenHeight, controls)

        fun create(width: Float, height: Float, controls: GameControlsLayout): GameHudLayout {
            val landscape = width > height
            val headerGap = min(6f, width * 0.02f)
            val sidePanelWidth = if (landscape) {
                min(width * 0.16f, 112f)
            } else {
                min(width * 0.22f, 88f)
            }
            val sidePanelGap = min(4f, width * 0.015f)
            val centralLeft = if (landscape) {
                controls.pause.right + sidePanelGap + sidePanelWidth + headerGap
            } else {
                controls.pause.right + headerGap
            }
            val levelWidth = min(
                width * 0.30f,
                width - centralLeft * 2f
            ).coerceAtLeast(0f)
            val levelHeight = min(40f, controls.pause.height * 0.82f)
            val levelPanel = UiBounds(
                (width - levelWidth) / 2f,
                controls.pause.bottom + (controls.pause.height - levelHeight) / 2f,
                levelWidth,
                levelHeight
            )
            val sidePanelHeight = min(38f, height * 0.09f)
            val sidePanelBottom = if (landscape) {
                height - sidePanelHeight - min(12f, height * 0.045f)
            } else {
                controls.pause.bottom - sidePanelGap - sidePanelHeight
            }
            val heartSize = min(15f, levelPanel.height * 0.38f)
            val heartGap = min(3f, width * 0.006f)
            val livesWidth = heartSize * 3f + heartGap * 2f
            val livesPanel = UiBounds(
                levelPanel.right - livesWidth - headerGap,
                levelPanel.bottom + (levelPanel.height - heartSize) / 2f,
                livesWidth,
                heartSize
            )
            val levelText = UiBounds(
                levelPanel.left + headerGap,
                levelPanel.bottom,
                (livesPanel.left - levelPanel.left - headerGap * 2f).coerceAtLeast(0f),
                levelPanel.height
            )
            val movePanel = if (landscape) {
                UiBounds(
                    controls.pause.right + sidePanelGap,
                    sidePanelBottom,
                    sidePanelWidth,
                    sidePanelHeight
                )
            } else {
                UiBounds(
                    controls.pause.left,
                    sidePanelBottom,
                    sidePanelWidth,
                    sidePanelHeight
                )
            }
            val carsPanel = if (landscape) {
                UiBounds(
                    controls.restart.left - sidePanelGap - sidePanelWidth,
                    sidePanelBottom,
                    sidePanelWidth,
                    sidePanelHeight
                )
            } else {
                UiBounds(
                    controls.restart.right - sidePanelWidth,
                    sidePanelBottom,
                    sidePanelWidth,
                    sidePanelHeight
                )
            }

            return GameHudLayout(
                levelPanel = levelPanel,
                levelText = levelText,
                livesPanel = livesPanel,
                movePanel = movePanel,
                carsPanel = carsPanel,
                pauseButton = controls.pause,
                restartButton = controls.restart,
                undoButton = controls.undo,
                hintButton = controls.hint
            )
        }
    }
}

private enum class HudGlyph {
    Pause,
    Restart,
    Undo,
    Hint
}

internal fun fitHudTextScale(
    measuredWidth: Float,
    measuredHeight: Float,
    maxWidth: Float,
    maxHeight: Float? = null
): Float {
    val widthScale = if (measuredWidth > maxWidth) maxWidth / measuredWidth else 1f
    val heightScale = maxHeight?.let {
        if (measuredHeight > it) it / measuredHeight else 1f
    } ?: 1f
    return min(widthScale, heightScale)
}

class GameHud(
    private val batch: SpriteBatch,
    private val shapes: ShapeRenderer,
    private val font: BitmapFont,
    private val uiTextures: Map<String, Texture>,
    private val unitsPerPixel: Float = 1f
) {
    private val layout = GlyphLayout()
    private val queuedText = ArrayList<QueuedText>(24)
    private var queuedTextCount = 0
    private var cachedScreen: GameLayout? = null
    private var cachedControls: GameControlsLayout? = null
    private var cachedHudLayout: GameHudLayout? = null

    fun draw(
        levelTitle: String,
        moves: Int,
        screen: GameLayout,
        controls: GameControlsLayout,
        hint: String?,
        carsCleared: Int,
        totalCars: Int,
        collisions: Int,
        livesRemaining: Int
    ) {
        val hud = layoutFor(screen, controls)
        drawLevelPanel(hud)
        drawHudPanel(hud.movePanel)
        drawHudPanel(hud.carsPanel)
        drawLevelTitle(levelTitle, hud.levelText)
        drawLifeIndicators(livesRemaining, hud.livesPanel)
        drawMovesPanel(hud.movePanel, moves)
        drawCarsPanel(hud.carsPanel, carsCleared, totalCars)
        drawTopIconButton(hud.pauseButton, HudGlyph.Pause, "PAUSE")
        drawTopIconButton(hud.restartButton, HudGlyph.Restart, "RESTART")
        drawActionButton(hud.undoButton, "UNDO", HudGlyph.Undo, false)
        drawActionButton(hud.hintButton, "HINT", HudGlyph.Hint, true)
        if (hint != null) {
            val hintBounds = UiBounds(
                screen.screenWidth * 0.16f,
                screen.screenHeight * 0.17f,
                screen.screenWidth * 0.68f,
                min(38f, screen.screenHeight * 0.05f)
            )
            drawHudPanel(hintBounds)
            drawFittedText(
                hint,
                screen.screenWidth / 2f,
                hintBounds.bottom + hintBounds.height * 0.62f,
                TEXT_COLOR,
                hintBounds.width * 0.9f
            )
        }
        flushText()
    }

    private fun layoutFor(screen: GameLayout, controls: GameControlsLayout): GameHudLayout {
        if (cachedScreen != screen || cachedControls != controls) {
            cachedScreen = screen
            cachedControls = controls
            cachedHudLayout = GameHudLayout.create(screen, controls)
        }
        return cachedHudLayout
            ?: error("The HUD layout has not been initialized.")
    }

    private fun drawLevelPanel(hud: GameHudLayout) {
        drawHudPanel(hud.levelPanel)
        val dividerX = (hud.levelText.right + hud.livesPanel.left) / 2f
        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color = HEADER_DIVIDER
        shapes.line(
            dividerX,
            hud.levelPanel.bottom + hud.levelPanel.height * 0.22f,
            dividerX,
            hud.levelPanel.top - hud.levelPanel.height * 0.22f
        )
        shapes.end()
    }

    private fun drawLevelTitle(title: String, bounds: UiBounds) {
        val number = title.trim().substringAfterLast(' ').toIntOrNull()
        val centerX = bounds.left + bounds.width / 2f
        if (number == null) {
            drawFittedText(title.trim().uppercase(), centerX, bounds.bottom + bounds.height * 0.64f, TEXT_COLOR, bounds.width)
            return
        }
        val numberText = number.toString().padStart(2, '0')
        if (bounds.width < 64f) {
            drawFittedText(
                "LEVEL",
                centerX,
                bounds.bottom + bounds.height * 0.72f,
                LABEL_COLOR,
                bounds.width * 0.95f,
                0.85f
            )
            drawFittedText(
                numberText,
                centerX,
                bounds.bottom + bounds.height * 0.38f,
                AMBER,
                bounds.width * 0.95f,
                HUD_VALUE_SCALE,
                bounds.height * 0.4f
            )
        } else {
            drawFittedText(
                "LEVEL",
                centerX - bounds.width * 0.21f,
                bounds.bottom + bounds.height * 0.43f,
                LABEL_COLOR,
                bounds.width * 0.38f,
                1f
            )
            drawFittedText(
                numberText,
                centerX + bounds.width * 0.2f,
                bounds.bottom + bounds.height * 0.34f,
                AMBER,
                bounds.width * 0.36f,
                HUD_VALUE_SCALE,
                bounds.height * 0.46f
            )
        }
    }

    private fun drawLifeIndicators(livesRemaining: Int, bounds: UiBounds) {
        val heartSize = min(bounds.height, bounds.width / 3.2f)
        val gap = (bounds.width - heartSize * 3f) / 2f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        repeat(3) { index ->
            val centerX = bounds.left + heartSize / 2f + index * (heartSize + gap)
            drawHeart(
                centerX,
                bounds.bottom + bounds.height / 2f + heartSize * 0.06f,
                heartSize,
                if (index < livesRemaining.coerceIn(0, 3)) HEART_RED else HEART_EMPTY
            )
        }
        shapes.end()
    }

    private fun drawMovesPanel(bounds: UiBounds, moves: Int) {
        val centerX = bounds.left + bounds.width / 2f
        drawFittedText(
            "MOVES",
            centerX,
            bounds.bottom + bounds.height * 0.84f,
            LABEL_COLOR,
            bounds.width * 0.92f,
            0.9f
        )
        drawFittedText(
            moves.toString(),
            centerX,
            bounds.bottom + bounds.height * 0.56f,
            TEXT_COLOR,
            bounds.width * 0.92f,
            HUD_VALUE_SCALE,
            bounds.height * HUD_VALUE_HEIGHT_RATIO
        )
    }

    private fun drawCarsPanel(bounds: UiBounds, cleared: Int, total: Int) {
        val centerX = bounds.left + bounds.width / 2f
        drawFittedText(
            "CARS",
            centerX,
            bounds.bottom + bounds.height * 0.84f,
            LABEL_COLOR,
            bounds.width * 0.92f,
            0.9f
        )
        drawFittedText(
            "$cleared/$total",
            centerX,
            bounds.bottom + bounds.height * 0.56f,
            TEXT_COLOR,
            bounds.width * 0.92f,
            HUD_VALUE_SCALE,
            bounds.height * HUD_VALUE_HEIGHT_RATIO
        )
    }

    private fun drawTopIconButton(bounds: UiBounds, glyph: HudGlyph, label: String) {
        drawHudPanel(bounds)
        drawGlyph(glyph, bounds.left + bounds.width / 2f, bounds.bottom + bounds.height * 0.64f, bounds.height * 0.35f, Color.WHITE)
        drawFittedText(label, bounds.left + bounds.width / 2f, bounds.bottom + bounds.height * 0.32f, Color.WHITE, bounds.width * 0.85f, 0.55f)
    }

    private fun drawActionButton(bounds: UiBounds, label: String, glyph: HudGlyph, enabled: Boolean) {
        val panel = bounds
        val radius = panel.height * 0.36f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        fillRoundRectGeometry(
            UiBounds(panel.left, panel.bottom - 3f, panel.width, panel.height),
            radius,
            BUTTON_SHADOW
        )
        fillRoundRectGeometry(panel, radius, if (enabled) BUTTON_BORDER else BUTTON_DISABLED)
        fillRoundRectGeometry(
            UiBounds(panel.left + 2f, panel.bottom + 2f, panel.width - 4f, panel.height - 4f),
            max(1f, radius - 2f),
            PANEL_COLOR
        )
        shapes.end()
        val iconSize = min(panel.height * 0.48f, panel.width * 0.18f)
        drawGlyph(
            glyph,
            panel.left + panel.width * 0.27f,
            panel.bottom + panel.height / 2f,
            iconSize,
            if (enabled) if (glyph == HudGlyph.Hint) AMBER else Color.WHITE else LABEL_DISABLED
        )
        drawFittedText(
            label,
            panel.left + panel.width * 0.65f,
            panel.bottom + panel.height * 0.6f,
            if (enabled) Color.WHITE else LABEL_DISABLED,
            panel.width * 0.47f,
            0.8f
        )
    }

    private fun drawGlyph(glyph: HudGlyph, centerX: Float, centerY: Float, size: Float, color: Color) {
        when (glyph) {
            HudGlyph.Pause -> {
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = color
                val barWidth = size * 0.23f
                val barHeight = size * 0.9f
                shapes.rect(centerX - size * 0.34f, centerY - barHeight / 2f, barWidth, barHeight)
                shapes.rect(centerX + size * 0.11f, centerY - barHeight / 2f, barWidth, barHeight)
                shapes.end()
            }
            HudGlyph.Restart -> drawRestartGlyph(centerX, centerY, size, color)
            HudGlyph.Undo -> drawUndoGlyph(centerX, centerY, size, color)
            HudGlyph.Hint -> drawHintGlyph(centerX, centerY, size, color)
        }
    }

    private fun drawHeart(centerX: Float, centerY: Float, size: Float, color: Color) {
        shapes.color = color
        val lobeRadius = size * 0.24f
        val lobeY = centerY + size * 0.12f
        shapes.circle(centerX - lobeRadius * 0.78f, lobeY, lobeRadius, 16)
        shapes.circle(centerX + lobeRadius * 0.78f, lobeY, lobeRadius, 16)
        shapes.triangle(
            centerX - size * 0.4f,
            lobeY,
            centerX + size * 0.4f,
            lobeY,
            centerX,
            centerY - size * 0.48f
        )
    }

    private fun drawUndoGlyph(centerX: Float, centerY: Float, size: Float, color: Color) {
        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color = color
        shapes.line(centerX - size * 0.42f, centerY + size * 0.12f, centerX + size * 0.14f, centerY + size * 0.12f)
        shapes.line(centerX + size * 0.14f, centerY + size * 0.12f, centerX + size * 0.34f, centerY - size * 0.08f)
        shapes.line(centerX + size * 0.34f, centerY - size * 0.08f, centerX + size * 0.34f, centerY - size * 0.34f)
        shapes.end()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = color
        shapes.triangle(
            centerX - size * 0.42f,
            centerY + size * 0.12f,
            centerX - size * 0.12f,
            centerY + size * 0.38f,
            centerX - size * 0.12f,
            centerY - size * 0.14f
        )
        shapes.end()
    }

    private fun drawHintGlyph(centerX: Float, centerY: Float, size: Float, color: Color) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = color
        shapes.circle(centerX, centerY + size * 0.08f, size * 0.28f, 16)
        shapes.rect(centerX - size * 0.16f, centerY - size * 0.18f, size * 0.32f, size * 0.12f)
        shapes.rect(centerX - size * 0.11f, centerY - size * 0.31f, size * 0.22f, size * 0.07f)
        shapes.end()
    }

    private fun drawRestartGlyph(centerX: Float, centerY: Float, size: Float, color: Color) {
        val radius = size * 0.36f
        val startDegrees = -42.0
        val sweepDegrees = 286.0
        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color = color
        var previousX = centerX + radius * kotlin.math.cos(Math.toRadians(startDegrees)).toFloat()
        var previousY = centerY + radius * kotlin.math.sin(Math.toRadians(startDegrees)).toFloat()
        for (step in 1..10) {
            val angle = Math.toRadians(startDegrees + sweepDegrees * step / 10f)
            val nextX = centerX + radius * kotlin.math.cos(angle).toFloat()
            val nextY = centerY + radius * kotlin.math.sin(angle).toFloat()
            shapes.line(previousX, previousY, nextX, nextY)
            previousX = nextX
            previousY = nextY
        }
        shapes.end()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = color
        shapes.triangle(
            previousX,
            previousY,
            previousX - size * 0.25f,
            previousY + size * 0.12f,
            previousX - size * 0.12f,
            previousY + size * 0.25f
        )
        shapes.end()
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
            "MOVES ${stats.moves}  CARS ${stats.carsCleared}",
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
        flushText()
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
        flushText()
    }

    private fun drawText(text: String, centerX: Float, baselineY: Float, color: Color) {
        layout.setText(font, text)
        val queued = if (queuedTextCount < queuedText.size) {
            queuedText[queuedTextCount]
        } else {
            QueuedText().also(queuedText::add)
        }
        queued.text = text
        queued.x = GameFont.snapToPixel(centerX - layout.width / 2f, unitsPerPixel)
        queued.y = GameFont.snapToPixel(baselineY, unitsPerPixel)
        queued.color = color
        queued.scaleX = font.data.scaleX
        queued.scaleY = font.data.scaleY
        queuedTextCount++
    }

    private fun flushText() {
        if (queuedTextCount == 0) return
        val originalScaleX = font.data.scaleX
        val originalScaleY = font.data.scaleY
        batch.begin()
        repeat(queuedTextCount) { index ->
            val text = queuedText[index]
            font.data.setScale(text.scaleX, text.scaleY)
            font.color = text.color
            font.draw(batch, text.text, text.x, text.y)
        }
        batch.end()
        font.data.setScale(originalScaleX, originalScaleY)
        font.color = Color.WHITE
        queuedTextCount = 0
    }

    private fun drawFittedText(
        text: String,
        centerX: Float,
        baselineY: Float,
        color: Color,
        maxWidth: Float,
        preferredScale: Float = 1f,
        maxHeight: Float? = null
    ) {
        val originalScaleX = font.data.scaleX
        val originalScaleY = font.data.scaleY
        font.data.setScale(originalScaleX * preferredScale, originalScaleY * preferredScale)
        layout.setText(font, text)
        val scale = fitHudTextScale(layout.width, layout.height, maxWidth, maxHeight)
        font.data.setScale(originalScaleX * preferredScale * scale, originalScaleY * preferredScale * scale)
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

    private fun drawHudPanel(
        bounds: UiBounds,
        borderColor: Color = BUTTON_BORDER,
        borderThickness: Float = 2f
    ) {
        val radius = min(bounds.height * 0.42f, bounds.width * 0.12f)
        val inset = borderThickness.coerceAtMost(min(bounds.width, bounds.height) / 2f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        fillRoundRectGeometry(
            UiBounds(bounds.left, bounds.bottom - 2f, bounds.width, bounds.height),
            radius,
            BUTTON_SHADOW
        )
        fillRoundRectGeometry(bounds, radius, borderColor)
        fillRoundRectGeometry(
            UiBounds(bounds.left + inset, bounds.bottom + inset, bounds.width - inset * 2f, bounds.height - inset * 2f),
            max(1f, radius - inset),
            PANEL_COLOR
        )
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
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        fillRoundRectGeometry(bounds, requestedRadius, color)
        shapes.end()
    }

    private fun fillRoundRectGeometry(bounds: UiBounds, requestedRadius: Float, color: Color) {
        val radius = min(requestedRadius, min(bounds.width, bounds.height) / 2f).coerceAtLeast(0f)
        shapes.color = color
        shapes.rect(bounds.left + radius, bounds.bottom, max(0f, bounds.width - radius * 2f), bounds.height)
        shapes.rect(bounds.left, bounds.bottom + radius, bounds.width, max(0f, bounds.height - radius * 2f))
        shapes.circle(bounds.left + radius, bounds.bottom + radius, radius, 20)
        shapes.circle(bounds.right - radius, bounds.bottom + radius, radius, 20)
        shapes.circle(bounds.right - radius, bounds.top - radius, radius, 20)
        shapes.circle(bounds.left + radius, bounds.top - radius, radius, 20)
    }

    private class QueuedText {
        var text: String = ""
        var x = 0f
        var y = 0f
        var color = Color.WHITE
        var scaleX = 1f
        var scaleY = 1f
    }

    companion object {
        private const val HUD_VALUE_SCALE = 1.3f
        private const val HUD_VALUE_HEIGHT_RATIO = 0.36f

        val TEXT_COLOR = Color.WHITE
        val LABEL_COLOR = Color.valueOf("20B9D2")
        val AMBER = Color.valueOf("FFB547")
        val HEADER_DIVIDER = Color(0.18f, 0.43f, 0.56f, 0.9f)
        val HEART_RED = Color.valueOf("EF3340")
        val HEART_EMPTY = Color(0.25f, 0.34f, 0.4f, 1f)
        val LABEL_DISABLED = Color(0.48f, 0.54f, 0.59f, 1f)
        val BUTTON_COLOR = Color.valueOf("20B9D2")
        val BUTTON_BORDER = Color.valueOf("20B9D2")
        val BUTTON_SHADOW = Color(0.02f, 0.06f, 0.1f, 0.68f)
        val BUTTON_DISABLED = Color(0.22f, 0.3f, 0.36f, 1f)
        val PANEL_COLOR = Color.valueOf("102D46")
        val VICTORY_RED = Color(0.92f, 0.18f, 0.26f, 1f)
    }
}
