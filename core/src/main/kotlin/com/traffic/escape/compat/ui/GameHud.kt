package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.traffic.escape.compat.dev.DeveloperScreenUiConfig
import com.traffic.escape.compat.dev.DeveloperUiConfigContext
import com.traffic.escape.compat.model.LevelCompletionStats
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal fun formatHintBadgeCount(count: Int): String {
    val safeCount = count.coerceAtLeast(0)
    return if (safeCount > 99) "99+" else safeCount.toString()
}

data class GameHudLayout(
    val statusPanel: UiBounds,
    val topBar: UiBounds,
    val levelPanel: UiBounds,
    val levelText: UiBounds,
    val movePanel: UiBounds,
    val carsPanel: UiBounds,
    val pauseButton: UiBounds,
    val undoButton: UiBounds,
    val hintButton: UiBounds,
    val restartButton: UiBounds
) {
    val reservedBounds: List<UiBounds>
        get() = listOf(
            statusPanel,
            pauseButton,
            undoButton,
            hintButton,
            restartButton
        )

    companion object {
        fun create(screen: GameLayout, controls: GameControlsLayout): GameHudLayout =
            create(screen.screenWidth, screen.screenHeight, controls)

        fun create(width: Float, height: Float, controls: GameControlsLayout): GameHudLayout {
            val panelGap = min(6f, width * 0.02f)
            val availableWidth = (
                controls.restart.left - controls.pause.right - panelGap * 2f
                ).coerceAtLeast(0f)
            val statusHeight = min(56f, min(height * 0.08f, controls.pause.height * 0.92f))
            val statusWidth = availableWidth
            val statusPanel = UiBounds(
                left = (width - statusWidth) / 2f,
                bottom = controls.pause.bottom + (controls.pause.height - statusHeight) / 2f,
                width = statusWidth,
                height = statusHeight
            )
            val sectionWidth = statusWidth / 3f
            val movePanel = UiBounds(
                statusPanel.left,
                statusPanel.bottom,
                sectionWidth,
                statusHeight
            )
            val levelPanel = UiBounds(
                statusPanel.left + sectionWidth,
                statusPanel.bottom,
                sectionWidth,
                statusHeight
            )
            val carsPanel = UiBounds(
                statusPanel.left + sectionWidth * 2f,
                statusPanel.bottom,
                statusPanel.width - sectionWidth * 2f,
                statusHeight
            )
            val panelConfig = DeveloperUiConfigContext.current?.screen("gameplay")?.panels
            fun configured(bounds: UiBounds): UiBounds = panelConfig?.apply(bounds) ?: bounds

            return GameHudLayout(
                statusPanel = configured(statusPanel),
                topBar = configured(UiBounds(
                    controls.pause.left,
                    controls.pause.bottom,
                    controls.restart.right - controls.pause.left,
                    controls.pause.height
                )),
                levelPanel = configured(levelPanel),
                levelText = configured(levelPanel),
                movePanel = configured(movePanel),
                carsPanel = configured(carsPanel),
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
    private var uiScale = 1f
    private var cachedScreen: GameLayout? = null
    private var cachedControls: GameControlsLayout? = null
    private var cachedHudLayout: GameHudLayout? = null
    private var cachedConfig: DeveloperScreenUiConfig? = null
    private var animationTime = 0f
    private var previousMoves: Int? = null
    private var previousCarsCleared: Int? = null
    private var previousHintCount: Int? = null
    private var movesPulse = 0f
    private var carsPulse = 0f
    private var hintsPulse = 0f
    private val developerConfig: DeveloperScreenUiConfig?
        get() = DeveloperUiConfigContext.current?.screen("gameplay")

    fun draw(
        levelTitle: String,
        moves: Int,
        screen: GameLayout,
        controls: GameControlsLayout,
        hint: String?,
        carsCleared: Int,
        totalCars: Int,
        undoEnabled: Boolean = false,
        pressedControl: GameControl? = null,
        uiScale: Float = 1f,
        hintsRemaining: Int = MAX_HINTS_PER_LEVEL,
        delta: Float = 0f
    ) {
        this.uiScale = (uiScale * (developerConfig?.fontScale ?: 1f)).coerceIn(0.5f, 2f)
        updateCounterAnimations(delta, moves, carsCleared, hintsRemaining)
        val hud = layoutFor(screen, controls)
        drawReferenceHud(hud, levelTitle, moves, carsCleared, totalCars, undoEnabled, pressedControl, hintsRemaining)
        if (hint != null) {
            val hintPanelWidth = min(screen.screenWidth * 0.92f, screen.screenHeight * 0.45f)
            val hintBounds = UiBounds(
                (screen.screenWidth - hintPanelWidth) / 2f,
                screen.screenHeight * 0.17f,
                hintPanelWidth,
                hintPanelWidth / 3f
            )
            drawHudSprite(HINT_MESSAGE_PANEL_PATH, hintBounds)
            drawBoldFittedText(
                hint,
                hintBounds.left + hintBounds.width * 0.65f,
                hintBounds.bottom + hintBounds.height * 0.6f,
                Color.WHITE,
                hintBounds.width * 0.62f,
                preferredScale = 1.65f,
                maxHeight = hintBounds.height * 0.48f,
                boldness = 0.9f
            )
        }
        flushText()
    }

    private fun drawReferenceHud(
        hud: GameHudLayout,
        levelTitle: String,
        moves: Int,
        carsCleared: Int,
        totalCars: Int,
        undoEnabled: Boolean,
        pressedControl: GameControl?,
        hintsRemaining: Int
    ) {
        drawTopBarBackdrop(hud.topBar)
        drawHudSprite(MOVES_PANEL_PATH, hud.movePanel)
        drawHudSprite(LEVEL_PANEL_PATH, hud.levelPanel)
        drawHudSprite(CARS_PANEL_PATH, hud.carsPanel)
        drawHudSprite(PAUSE_BUTTON_PATH, hud.pauseButton, pressedControl == GameControl.Pause)
        drawHudSprite(RESTART_BUTTON_PATH, hud.restartButton, pressedControl == GameControl.Restart)
        drawHudSprite(
            UNDO_BUTTON_PATH,
            hud.undoButton,
            pressedControl == GameControl.Undo,
            if (undoEnabled) Color.WHITE else HUD_DISABLED_TINT
        )
        drawHudSprite(
            HINT_BUTTON_PATH,
            hud.hintButton,
            pressedControl == GameControl.Hint,
            if (hintsRemaining > 0) Color.WHITE else HUD_DISABLED_TINT,
            animationScale = if (hintsRemaining > 0) {
                1f + (sin(animationTime * 2.8f).toFloat() + 1f) * HINT_IDLE_PULSE_SCALE
            } else {
                1f
            }
        )
        drawDynamicCounter(
            moves.toString(),
            hud.movePanel,
            0.5f,
            0.54f,
            0.88f,
            movesPulse,
            preferredScale = 2f
        )
        val levelNumber = levelTitle.trim().substringAfterLast(' ').toIntOrNull()
            ?.toString()
            ?.padStart(2, '0')
            ?: levelTitle.trim().uppercase()
        drawDynamicCounter(
            levelNumber,
            hud.levelPanel,
            0.5f,
            0.56f,
            0.72f,
            0f,
            preferredScale = 1.9f,
            maxHeightRatio = 0.34f
        )
        drawLevelEmbellishments(hud.levelPanel)
        drawDynamicCounter(
            "$carsCleared/$totalCars",
            hud.carsPanel,
            0.5f,
            0.54f,
            0.88f,
            carsPulse,
            preferredScale = 1.9f
        )
        drawHintCountBadge(hud.hintButton, hintsRemaining)
    }

    private fun drawTopBarBackdrop(bounds: UiBounds) {
        val radius = min(bounds.height * 0.44f, bounds.width * 0.08f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        fillRoundRectGeometry(
            UiBounds(bounds.left, bounds.bottom - TOP_BAR_SHADOW_OFFSET, bounds.width, bounds.height),
            radius,
            TOP_BAR_SHADOW_COLOR
        )
        fillRoundRectGeometry(bounds, radius, TOP_BAR_BACKDROP_COLOR)
        shapes.end()
    }

    private fun drawLevelEmbellishments(bounds: UiBounds) {
        val starSize = min(bounds.width * 0.14f, bounds.height * 0.22f)
        val starGap = starSize * 0.08f
        val pulse = 1f + sin(animationTime * 2.6f).toFloat() * 0.045f
        val animatedSize = starSize * pulse
        val totalWidth = animatedSize * 3f + starGap * 2f
        val firstStar = bounds.left + (bounds.width - totalWidth) / 2f
        repeat(3) { index ->
            drawSpriteFit(
                STAR_PATH,
                UiBounds(
                    firstStar + index * (animatedSize + starGap),
                    bounds.bottom + bounds.height * 0.045f,
                    animatedSize,
                    animatedSize
                )
            )
        }
        val laurelWidth = bounds.width * 0.14f
        val laurelHeight = bounds.height * 0.44f
        val laurelBottom = bounds.bottom + bounds.height * 0.31f
        drawSpriteFit(
            LAUREL_LEFT_PATH,
            UiBounds(
                bounds.left + bounds.width * 0.13f,
                laurelBottom,
                laurelWidth,
                laurelHeight
            )
        )
        drawSpriteFit(
            LAUREL_RIGHT_PATH,
            UiBounds(
                bounds.right - bounds.width * 0.13f - laurelWidth,
                laurelBottom,
                laurelWidth,
                laurelHeight
            )
        )
    }

    private fun drawLegacyHud(
        hud: GameHudLayout,
        levelTitle: String,
        moves: Int,
        carsCleared: Int,
        totalCars: Int,
        undoEnabled: Boolean,
        pressedControl: GameControl?,
        hintsRemaining: Int
    ) {
        drawHudPanel(hud.statusPanel, borderThickness = 1.5f, fillColor = STATUS_PANEL_COLOR)
        drawStatusDividers(hud)
        drawLevelTitle(levelTitle, hud.levelText)
        drawMovesPanel(hud.movePanel, moves)
        drawCarsPanel(hud.carsPanel, carsCleared, totalCars)
        drawTopIconButton(hud.pauseButton, HudGlyph.Pause, pressedControl == GameControl.Pause)
        drawTopIconButton(hud.restartButton, HudGlyph.Restart, pressedControl == GameControl.Restart)
        drawActionButton(
            hud.undoButton,
            "UNDO",
            HudGlyph.Undo,
            undoEnabled,
            pressedControl == GameControl.Undo
        )
        drawActionButton(
            hud.hintButton,
            "HINT",
            HudGlyph.Hint,
            hintsRemaining > 0,
            pressedControl == GameControl.Hint
        )
        drawHintCountBadge(hud.hintButton, hintsRemaining)
    }

    private fun updateCounterAnimations(delta: Float, moves: Int, carsCleared: Int, hintsRemaining: Int) {
        val elapsed = delta.coerceAtLeast(0f)
        animationTime += elapsed
        movesPulse = counterPulse(previousMoves, moves, movesPulse, elapsed).also { previousMoves = moves }
        carsPulse = counterPulse(previousCarsCleared, carsCleared, carsPulse, elapsed)
            .also { previousCarsCleared = carsCleared }
        hintsPulse = counterPulse(previousHintCount, hintsRemaining, hintsPulse, elapsed)
            .also { previousHintCount = hintsRemaining }
    }

    private fun counterPulse(previous: Int?, current: Int, remaining: Float, delta: Float): Float =
        when {
            previous == null -> 0f
            previous != current -> COUNTER_PULSE_SECONDS
            else -> max(0f, remaining - delta)
        }

    private fun counterScale(remaining: Float): Float {
        val progress = (remaining / COUNTER_PULSE_SECONDS).coerceIn(0f, 1f)
        return 1f + COUNTER_PULSE_SCALE * progress * progress
    }

    private fun drawDynamicCounter(
        text: String,
        bounds: UiBounds,
        centerRatio: Float,
        baselineRatio: Float,
        maxWidthRatio: Float,
        pulse: Float,
        preferredScale: Float,
        maxHeightRatio: Float = 0.62f
    ) {
        val horizontalPadding = bounds.width * 0.04f
        drawBoldFittedText(
            text,
            bounds.left + bounds.width * centerRatio,
            bounds.bottom + bounds.height * (baselineRatio + 0.05f),
            HUD_COUNTER_GOLD,
            bounds.width * maxWidthRatio - horizontalPadding * 2f,
            preferredScale * counterScale(pulse),
            bounds.height * maxHeightRatio,
            boldness = 1f
        )
    }

    private fun drawHintCountBadge(bounds: UiBounds, count: Int) {
        val centerX = bounds.left + bounds.width * 0.86f
        val centerY = bounds.bottom + bounds.height * 0.85f
        val radius = min(bounds.width * 0.095f, bounds.height * 0.2f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HINT_BADGE_CENTER
        shapes.circle(centerX, centerY, radius, 40)
        shapes.end()
        val idlePulse = 1f + (sin(animationTime * 2.8f).toFloat() + 1f) * 0.01f
        val countText = formatHintBadgeCount(count)
        val preferredScale = when (countText.length) {
            1 -> 1.8f
            2 -> 1.5f
            else -> 1.25f
        }
        drawBoldFittedText(
            countText,
            centerX,
            centerY + radius * 0.3f,
            Color.WHITE,
            radius * 1.55f,
            counterScale(hintsPulse) * idlePulse * preferredScale,
            radius * 1.25f,
            boldness = 1f
        )
    }

    private fun drawHudSprite(
        path: String,
        bounds: UiBounds,
        pressed: Boolean = false,
        tint: Color = Color.WHITE,
        animationScale: Float = 1f
    ) {
        val texture = uiTextures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        val pressScale = (if (pressed) HUD_PRESS_SCALE else 1f) * animationScale
        val width = bounds.width * pressScale
        val height = bounds.height * pressScale
        batch.begin()
        batch.color = tint
        batch.draw(
            texture,
            bounds.left + (bounds.width - width) / 2f,
            bounds.bottom + (bounds.height - height) / 2f,
            width,
            height
        )
        batch.color = Color.WHITE
        batch.end()
    }

    private fun layoutFor(screen: GameLayout, controls: GameControlsLayout): GameHudLayout {
        val config = developerConfig
        if (cachedScreen != screen || cachedControls != controls || cachedConfig != config) {
            cachedScreen = screen
            cachedControls = controls
            cachedConfig = config
            cachedHudLayout = GameHudLayout.create(screen, controls)
        }
        return cachedHudLayout
            ?: error("The HUD layout has not been initialized.")
    }

    private fun drawStatusDividers(hud: GameHudLayout) {
        val lineWidth = unitsPerPixel * 1.25f
        val bottom = hud.statusPanel.bottom + hud.statusPanel.height * 0.18f
        val height = hud.statusPanel.height * 0.64f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = BUTTON_BORDER
        shapes.rect(hud.levelPanel.left - lineWidth / 2f, bottom, lineWidth, height)
        shapes.rect(hud.carsPanel.left - lineWidth / 2f, bottom, lineWidth, height)
        shapes.end()
    }

    private fun drawCounterBar(bounds: UiBounds) {
        drawHudPanel(bounds, borderThickness = 1.5f, fillColor = STATUS_PANEL_COLOR)
    }

    private fun drawLevelTitle(title: String, bounds: UiBounds) {
        val number = title.trim().substringAfterLast(' ').toIntOrNull()
        val centerX = bounds.left + bounds.width / 2f
        if (number == null) {
            drawBoldFittedText(
                title.trim().uppercase(),
                centerX,
                bounds.bottom + bounds.height * 0.52f,
                TEXT_COLOR,
                bounds.width * 0.92f,
                maxHeight = bounds.height * 0.7f
            )
            return
        }
        val numberText = number.toString().padStart(2, '0')
        drawBoldFittedText(
            "LEVEL",
            centerX,
            bounds.bottom + bounds.height * 0.76f,
            LABEL_COLOR,
            bounds.width * 0.92f,
            0.9f,
            bounds.height * 0.34f
        )
        drawBoldFittedText(
            numberText,
            centerX,
            bounds.bottom + bounds.height * 0.34f,
            AMBER,
            bounds.width * 0.92f,
            HUD_VALUE_SCALE,
            bounds.height * 0.42f
        )
    }

    private fun drawMovesPanel(bounds: UiBounds, moves: Int) {
        val centerX = bounds.left + bounds.width / 2f
        drawFittedText(
            "MOVES",
            centerX,
            bounds.bottom + bounds.height * 0.76f,
            LABEL_COLOR,
            bounds.width * 0.92f,
            1f
        )
        drawFittedText(
            moves.toString(),
            centerX,
            bounds.bottom + bounds.height * 0.4f,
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
            bounds.bottom + bounds.height * 0.76f,
            LABEL_COLOR,
            bounds.width * 0.92f,
            1f
        )
        drawFittedText(
            "$cleared/$total",
            centerX,
            bounds.bottom + bounds.height * 0.4f,
            TEXT_COLOR,
            bounds.width * 0.92f,
            HUD_VALUE_SCALE,
            bounds.height * HUD_VALUE_HEIGHT_RATIO
        )
    }

    private fun drawTopIconButton(bounds: UiBounds, glyph: HudGlyph, pressed: Boolean) {
        drawHudPanel(bounds, borderThickness = 1.5f, pressed = pressed)
        drawGlyph(
            glyph,
            bounds.left + bounds.width / 2f,
            bounds.bottom + bounds.height / 2f,
            min(bounds.width, bounds.height) * 0.58f,
            if (pressed) AMBER else TEXT_COLOR
        )
    }

    private fun drawActionButton(
        bounds: UiBounds,
        label: String,
        glyph: HudGlyph,
        enabled: Boolean,
        pressed: Boolean = false
    ) {
        val panel = bounds
        val radius = min(panel.height * 0.16f, 8f) * (developerConfig?.borderRadiusScale ?: 1f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        fillRoundRectGeometry(
            UiBounds(panel.left, panel.bottom - if (pressed) 1f else 3f, panel.width, panel.height),
            radius,
            BUTTON_SHADOW
        )
        fillRoundRectGeometry(
            panel,
            radius,
            if (enabled) configuredButtonColor(BUTTON_BORDER) else BUTTON_DISABLED
        )
        fillRoundRectGeometry(
            UiBounds(panel.left + 2f, panel.bottom + 2f, panel.width - 4f, panel.height - 4f),
            max(1f, radius - 2f),
            if (pressed && enabled) configuredButtonColor(BUTTON_PRESSED_COLOR)
            else configuredPanelColor(PANEL_COLOR)
        )
        shapes.end()
        val iconSize = min(panel.height * 0.72f, panel.width * 0.26f) * uiScale
        val iconColor = if (enabled) TEXT_COLOR else LABEL_DISABLED
        if (glyph == HudGlyph.Hint) {
            drawSpriteFit(
                "ui/buttons/hint-button.png",
                UiBounds(
                    panel.left + panel.width * 0.27f - iconSize / 2f,
                    panel.bottom + (panel.height - iconSize) / 2f,
                    iconSize,
                    iconSize
                ),
                if (pressed) PRESSED_ICON_TINT else iconColor
            )
        } else {
            drawGlyph(
                glyph,
                panel.left + panel.width * 0.27f,
                panel.bottom + panel.height / 2f,
                iconSize,
                if (pressed && enabled) AMBER else iconColor
            )
        }
        drawFittedText(
            label,
            panel.left + panel.width * 0.65f,
            panel.bottom + panel.height * 0.6f,
            if (enabled) TEXT_COLOR else LABEL_DISABLED,
            panel.width * 0.47f,
            0.8f
        )
    }

    private fun drawGlyph(glyph: HudGlyph, centerX: Float, centerY: Float, size: Float, color: Color) {
        when (glyph) {
            HudGlyph.Pause -> {
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = color
                val barWidth = size * 0.25f
                val barHeight = size * 0.78f
                val radius = barWidth * 0.4f
                fillRoundRectGeometry(
                    UiBounds(
                        centerX - size * 0.34f,
                        centerY - barHeight / 2f,
                        barWidth,
                        barHeight
                    ),
                    radius,
                    color
                )
                fillRoundRectGeometry(
                    UiBounds(
                        centerX + size * 0.09f,
                        centerY - barHeight / 2f,
                        barWidth,
                        barHeight
                    ),
                    radius,
                    color
                )
                shapes.end()
            }
            HudGlyph.Restart -> drawRestartGlyph(centerX, centerY, size, color)
            HudGlyph.Undo -> drawUndoGlyph(centerX, centerY, size, color)
            HudGlyph.Hint -> drawHintGlyph(centerX, centerY, size, color)
        }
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
        val strokeRadius = size * 0.075f
        val startDegrees = 50.0
        val endDegrees = 325.0
        var endX = centerX
        var endY = centerY
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = color
        for (step in 0..20) {
            val angle = Math.toRadians(startDegrees + (endDegrees - startDegrees) * step / 20f)
            endX = centerX + radius * kotlin.math.cos(angle).toFloat()
            endY = centerY + radius * kotlin.math.sin(angle).toFloat()
            shapes.circle(endX, endY, strokeRadius, 10)
        }
        val endAngle = Math.toRadians(endDegrees)
        val directionX = -kotlin.math.sin(endAngle).toFloat()
        val directionY = kotlin.math.cos(endAngle).toFloat()
        val baseX = endX - directionX * size * 0.2f
        val baseY = endY - directionY * size * 0.2f
        val sideX = -directionY * size * 0.13f
        val sideY = directionX * size * 0.13f
        shapes.triangle(
            endX,
            endY,
            baseX + sideX,
            baseY + sideY,
            baseX - sideX,
            baseY - sideY
        )
        shapes.end()
    }

    fun drawWinOverlay(stats: LevelCompletionStats, screen: GameLayout, ui: GameUiLayout) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color(0.91f, 0.95f, 0.97f, 0.88f)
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
            panel.bottom + panel.height * 0.39f,
            TEXT_COLOR
        )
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
        val scaledPreferredScale = preferredScale * uiScale
        font.data.setScale(originalScaleX * scaledPreferredScale, originalScaleY * scaledPreferredScale)
        layout.setText(font, text)
        val scale = fitHudTextScale(layout.width, layout.height, maxWidth, maxHeight)
        font.data.setScale(
            originalScaleX * scaledPreferredScale * scale,
            originalScaleY * scaledPreferredScale * scale
        )
        drawText(text, centerX, baselineY, color)
        font.data.setScale(originalScaleX, originalScaleY)
    }

    private fun drawBoldFittedText(
        text: String,
        centerX: Float,
        baselineY: Float,
        color: Color,
        maxWidth: Float,
        preferredScale: Float = 1f,
        maxHeight: Float? = null,
        boldness: Float = 0.45f
    ) {
        val offset = unitsPerPixel * boldness
        drawFittedText(text, centerX - offset, baselineY, color, maxWidth, preferredScale, maxHeight)
        drawFittedText(text, centerX + offset, baselineY, color, maxWidth, preferredScale, maxHeight)
    }

    private fun drawSpriteFit(path: String, bounds: UiBounds, tint: Color = Color.WHITE) {
        val texture = uiTextures[path]
            ?: error("No loaded UI texture is mapped to '$path'.")
        val spriteScale = minOf(bounds.width / texture.width, bounds.height / texture.height)
        val spriteWidth = texture.width * spriteScale
        val spriteHeight = texture.height * spriteScale
        batch.begin()
        batch.color = tint
        batch.draw(
            texture,
            bounds.left + (bounds.width - spriteWidth) / 2f,
            bounds.bottom + (bounds.height - spriteHeight) / 2f,
            spriteWidth,
            spriteHeight
        )
        batch.color = Color.WHITE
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

    private fun drawSprite(path: String, bounds: UiBounds) {
        val texture = uiTextures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        batch.begin()
        batch.draw(texture, bounds.left, bounds.bottom, bounds.width, bounds.height)
        batch.end()
    }

    private fun drawHudPanel(
        bounds: UiBounds,
        borderColor: Color = BUTTON_BORDER,
        borderThickness: Float = 2f,
        fillColor: Color = PANEL_COLOR,
        pressed: Boolean = false
    ) {
        val radius = min(bounds.height * 0.16f, bounds.width * 0.12f) *
            (developerConfig?.borderRadiusScale ?: 1f)
        val inset = borderThickness.coerceAtMost(min(bounds.width, bounds.height) / 2f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        fillRoundRectGeometry(
            UiBounds(bounds.left, bounds.bottom - if (pressed) 1f else 2f, bounds.width, bounds.height),
            radius,
            BUTTON_SHADOW
        )
        fillRoundRectGeometry(bounds, radius, configuredButtonColor(borderColor))
        fillRoundRectGeometry(
            UiBounds(bounds.left + inset, bounds.bottom + inset, bounds.width - inset * 2f, bounds.height - inset * 2f),
            max(1f, radius - inset),
            if (pressed) configuredButtonColor(BUTTON_PRESSED_COLOR) else configuredPanelColor(fillColor)
        )
        shapes.end()
    }

    private fun configuredButtonColor(fallback: Color): Color =
        developerConfig?.buttonColor?.let(Color::valueOf) ?: fallback

    private fun configuredPanelColor(fallback: Color): Color =
        developerConfig?.panelColor?.let(Color::valueOf) ?: fallback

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
        const val MAX_HINTS_PER_LEVEL = 3
        private const val MOVES_PANEL_PATH = "ui/hud/gameplay-moves-panel.png"
        private const val LEVEL_PANEL_PATH = "ui/hud/gameplay-level-panel.png"
        private const val CARS_PANEL_PATH = "ui/hud/gameplay-cars-panel.png"
        private const val PAUSE_BUTTON_PATH = "ui/hud/gameplay-pause-button.png"
        private const val RESTART_BUTTON_PATH = "ui/hud/gameplay-restart-button.png"
        private const val UNDO_BUTTON_PATH = "ui/hud/gameplay-undo-button.png"
        private const val HINT_BUTTON_PATH = "ui/hud/gameplay-hint-button.png"
        private const val HINT_MESSAGE_PANEL_PATH = "ui/hud/gameplay-hint-message-panel.png"
        private const val STAR_PATH = "ui/icons/star-gold.png"
        private const val LAUREL_LEFT_PATH = "ui/hud/gameplay-laurel-left.png"
        private const val LAUREL_RIGHT_PATH = "ui/hud/gameplay-laurel-right.png"
        private const val COUNTER_PULSE_SECONDS = 0.34f
        private const val COUNTER_PULSE_SCALE = 0.2f
        private const val HINT_IDLE_PULSE_SCALE = 0.025f
        private const val HUD_PRESS_SCALE = 0.94f
        private const val HUD_VALUE_SCALE = 1.3f
        private const val HUD_VALUE_HEIGHT_RATIO = 0.36f
        private const val TOP_BAR_SHADOW_OFFSET = 2f

        val TEXT_COLOR = Color.valueOf("243542")
        val LABEL_COLOR = Color.valueOf("657986")
        val AMBER = Color.valueOf("9B661F")
        private val HUD_COUNTER_GOLD = Color.valueOf("FFCB05")
        private val HUD_DISABLED_TINT = Color(0.74f, 0.79f, 0.84f, 1f)
        private val HINT_BADGE_CENTER = Color.valueOf("F22D24")
        val LABEL_DISABLED = Color.valueOf("87949D")
        val BUTTON_COLOR = Color.valueOf("247F79")
        val BUTTON_BORDER = Color.valueOf("1C6A65")
        val BUTTON_SHADOW = Color(0.12f, 0.19f, 0.25f, 0.16f)
        val BUTTON_DISABLED = Color.valueOf("E1E7EC")
        val PANEL_COLOR = Color.valueOf("FFFFFF")
        val STATUS_PANEL_COLOR = Color.valueOf("F6F9FB")
        private val TOP_BAR_BACKDROP_COLOR = Color(0.02f, 0.1f, 0.19f, 0.2f)
        private val TOP_BAR_SHADOW_COLOR = Color(0.01f, 0.05f, 0.1f, 0.12f)
        private val BUTTON_PRESSED_COLOR = Color.valueOf("E5F0F0")
        private val PRESSED_ICON_TINT = Color(0.42f, 0.66f, 0.63f, 1f)
        val VICTORY_RED = Color(0.92f, 0.18f, 0.26f, 1f)
    }
}
