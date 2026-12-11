package com.traffic.escape.compat.screens

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.InputProcessor
import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.traffic.escape.compat.audio.GameAudioManager
import com.traffic.escape.compat.data.LevelProgressRepository
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.LevelCompletionStats
import com.traffic.escape.compat.ui.ScreenUi
import com.traffic.escape.compat.ui.GameHud
import com.traffic.escape.compat.ui.UiBounds
import com.traffic.escape.compat.ui.UiBackdrop
import com.traffic.escape.compat.ui.UiButtonStyle
import com.traffic.escape.compat.ui.UiButtonSymbol
import com.traffic.escape.compat.ui.LevelCardState
import kotlin.math.max
import kotlin.math.min

abstract class UiGameScreen(
    protected val textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture> = emptyMap(),
    carTextures: Map<String, Texture> = emptyMap()
) : ScreenAdapter() {
    protected val ui = ScreenUi(textures, environmentTextures, carTextures)
    protected abstract val input: InputProcessor

    override fun show() {
        Gdx.input.setCatchKey(Input.Keys.BACK, true)
        Gdx.input.inputProcessor = input
    }

    override fun hide() {
        if (Gdx.input.inputProcessor === input) Gdx.input.inputProcessor = null
    }

    override fun resize(width: Int, height: Int) = ui.resize(width, height)

    override fun dispose() = ui.dispose()

    protected fun backKey(keycode: Int, action: () -> Unit): Boolean {
        if (keycode != Input.Keys.BACK && keycode != Input.Keys.ESCAPE) return false
        action()
        return true
    }

    protected fun screenSize() = ui.viewport.worldWidth to ui.viewport.worldHeight

    protected fun centeredButton(index: Int, count: Int, width: Float, height: Float): UiBounds {
        val (screenWidth, screenHeight) = screenSize()
        val step = height * 1.28f
        val firstCenterY = screenHeight * 0.51f + step * (count - 1) / 2f
        return UiBounds(
            left = (screenWidth - width) / 2f,
            bottom = firstCenterY - index * step - height / 2f,
            width = width,
            height = height
        )
    }

    companion object {
        val WHITE = Color.WHITE
        val GOLD = Color(1f, 0.78f, 0.16f, 1f)
        val MUTED = Color(0.65f, 0.75f, 0.86f, 1f)
        val LOCK_ICON = "ui/icons/lock-icon.png"
        val STAR_GOLD = "ui/icons/star-gold.png"
        val STAR_OUTLINE = "ui/icons/star-outline.png"
    }
}

class HomeScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    carTextures: Map<String, Texture>,
    private val onPlay: () -> Unit,
    private val onLevels: () -> Unit,
    private val onSettings: () -> Unit
) : UiGameScreen(textures, environmentTextures, carTextures) {
    private val buttonWidth: Float
        get() = min(ui.viewport.worldWidth * 0.68f, ui.viewport.worldHeight * 0.65f)
    private val playButton: UiBounds
        get() = centeredButton(0, 3, buttonWidth, ui.viewport.worldHeight * 0.09f)
    private val levelsButton: UiBounds
        get() = centeredButton(1, 3, buttonWidth, ui.viewport.worldHeight * 0.09f)
    private val settingsButton: UiBounds
        get() = centeredButton(2, 3, buttonWidth, ui.viewport.worldHeight * 0.09f)

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            when {
                playButton.contains(point.x, point.y) -> onPlay()
                levelsButton.contains(point.x, point.y) -> onLevels()
                settingsButton.contains(point.x, point.y) -> onSettings()
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode) {}
    }

    override fun render(delta: Float) {
        ui.begin(backdrop = UiBackdrop.HOME)
        val (width, height) = screenSize()
        ui.drawBrandLogo(width / 2f, height * 0.73f, width * 0.9f)
        ui.drawPillButton(playButton, "PLAY", UiButtonStyle.GREEN, UiButtonSymbol.PLAY)
        ui.drawPillButton(levelsButton, "LEVELS", UiButtonStyle.ORANGE, UiButtonSymbol.GRID)
        ui.drawPillButton(settingsButton, "SETTINGS", UiButtonStyle.BLUE, UiButtonSymbol.SETTINGS)
    }
}

class LevelSelectionScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    carTextures: Map<String, Texture>,
    private val levels: List<LevelDefinition>,
    private val progress: LevelProgressRepository,
    private val onSelect: (LevelDefinition) -> Unit,
    private val onBack: () -> Unit
) : UiGameScreen(textures, environmentTextures, carTextures) {
    private var scrollOffset = 0f
    private var touchStartY = 0f
    private var touchStartScroll = 0f
    private var dragged = false
    private val itemCount = max(30, levels.size)
    private val levelIds = levels.map(LevelDefinition::id)
    private val columns = 4

    private val backButton: UiBounds
        get() {
            val size = min(ui.viewport.worldWidth * 0.14f, 54f)
            return UiBounds(12f, ui.viewport.worldHeight - size - 12f, size, size)
        }
    private val listTop: Float
        get() = ui.viewport.worldHeight * 0.74f
    private val listBottom: Float
        get() = listTop - (visibleRows * cardHeight + (visibleRows - 1) * rowGap)
    private val cardHeight: Float
        get() = min(78f, min(ui.viewport.worldHeight * 0.1f, ui.viewport.worldWidth * 0.22f))
    private val rowGap: Float
        get() = max(5f, cardHeight * 0.1f)
    private val columnGap: Float
        get() = max(5f, ui.viewport.worldWidth * 0.018f)
    private val visibleRows = 4
    private val rowStep: Float
        get() = cardHeight + rowGap
    private val columnStep: Float
        get() = cardWidth + columnGap
    private val cardWidth: Float
        get() = (ui.viewport.worldWidth - 24f - (columns - 1) * columnGap) / columns
    private val gridLeft: Float
        get() = (ui.viewport.worldWidth - (columns * cardWidth + (columns - 1) * columnGap)) / 2f
    private val cardStep: Float
        get() = rowStep
    private val totalRows: Int
        get() = (itemCount + columns - 1) / columns
    private val maxScroll: Float
        get() = (totalRows * cardStep - (listTop - listBottom)).coerceAtLeast(0f)
    private val previousPageButton: UiBounds
        get() = UiBounds(ui.viewport.worldWidth * 0.16f, ui.viewport.worldHeight * 0.075f, 38f, 38f)
    private val nextPageButton: UiBounds
        get() = UiBounds(ui.viewport.worldWidth * 0.74f, ui.viewport.worldHeight * 0.075f, 38f, 38f)

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            if (backButton.contains(point.x, point.y)) {
                onBack()
                return true
            }
            touchStartY = point.y
            touchStartScroll = scrollOffset
            dragged = false
            return point.y in listBottom..listTop ||
                previousPageButton.contains(point.x, point.y) ||
                nextPageButton.contains(point.x, point.y)
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != 0) return false
            val y = ui.unproject(screenX, screenY).y
            if (kotlin.math.abs(y - touchStartY) > 8f) dragged = true
            if (dragged) scrollOffset = levelSelectionScrollOffset(touchStartScroll, touchStartY, y, maxScroll)
            return true
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || dragged) return true
            val point = ui.unproject(screenX, screenY)
            if (previousPageButton.contains(point.x, point.y)) {
                scrollOffset = (scrollOffset - visibleRows * cardStep).coerceAtLeast(0f)
                return true
            }
            if (nextPageButton.contains(point.x, point.y)) {
                scrollOffset = (scrollOffset + visibleRows * cardStep).coerceAtMost(maxScroll)
                return true
            }
            if (point.y !in listBottom..listTop || point.x !in gridLeft..(gridLeft + columns * columnStep - columnGap)) {
                return true
            }
            val column = ((point.x - gridLeft) / columnStep).toInt()
            val row = ((listTop - point.y + scrollOffset) / rowStep).toInt()
            if (column !in 0 until columns || row < 0) return true
            val boundsTop = listTop - row * rowStep + scrollOffset
            val boundsBottom = boundsTop - cardHeight
            if (point.y !in boundsBottom..boundsTop) return true
            val index = row * columns + column
            if (index in levels.indices && progress.isUnlocked(levelIds, index)) {
                onSelect(levels[index])
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onBack)
    }

    override fun render(delta: Float) {
        ui.begin()
        val (width, height) = screenSize()
        ui.drawFittedSprite("ui/buttons/back-button.png", backButton)
        ui.drawPillButton(
            UiBounds(width * 0.23f, height * 0.88f, width * 0.54f, min(44f, height * 0.07f)),
            "SELECT LEVEL",
            UiButtonStyle.BLUE
        )
        val totalStars = levels.sumOf { progress.stars(it.id) }
        ui.drawPillButton(
            UiBounds(width * 0.77f, height * 0.91f, width * 0.2f, min(34f, height * 0.06f)),
            totalStars.toString(),
            UiButtonStyle.BLUE,
            iconPath = ScreenUi.STAR_GOLD_PATH
        )
        repeat(itemCount) { index ->
            val row = index / columns
            val column = index % columns
            val top = listTop - row * cardStep + scrollOffset
            val bottom = top - cardHeight
            if (bottom > listTop || top < listBottom) return@repeat
            val bounds = UiBounds(gridLeft + column * columnStep, bottom, cardWidth, cardHeight)
            val level = levels.getOrNull(index)
            val unlocked = level != null && progress.isUnlocked(levelIds, index)
            val current = level?.id == progress.currentLevelId()
            val cardState = when {
                !unlocked -> LevelCardState.LOCKED
                current -> LevelCardState.CURRENT
                progress.stars(level.id) > 0 -> LevelCardState.COMPLETED
                else -> LevelCardState.UNLOCKED
            }
            val levelStars = level?.let { progress.stars(it.id) } ?: 0
            ui.drawLevelCard(bounds, index + 1, levelStars, cardState)
        }
        val pageCount = max(1, (totalRows + visibleRows - 1) / visibleRows)
        val currentPage = (scrollOffset / (visibleRows * cardStep)).toInt().coerceIn(0, pageCount - 1)
        ui.drawCircleButton(previousPageButton, "<", currentPage > 0)
        ui.drawPageDots(width / 2f, height * 0.095f, pageCount, currentPage)
        ui.drawCircleButton(nextPageButton, ">", currentPage < pageCount - 1)
        ui.drawText("Swipe or tap arrows to browse", width / 2f, height * 0.025f, MUTED, 0.7f)
    }
}

internal fun levelSelectionScrollOffset(startOffset: Float, startY: Float, currentY: Float, maxScroll: Float): Float =
    (startOffset + currentY - startY).coerceIn(0f, maxScroll)

class PauseScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    carTextures: Map<String, Texture>,
    private val onResume: () -> Unit,
    private val onRestart: () -> Unit,
    private val onSettings: () -> Unit,
    private val onHome: () -> Unit
) : UiGameScreen(textures, environmentTextures, carTextures) {
    private val buttons: List<UiBounds>
        get() = (0..3).map { centeredButton(it, 4, ui.viewport.worldWidth * 0.7f, ui.viewport.worldHeight * 0.085f) }

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            val index = buttons.indexOfFirst { it.contains(point.x, point.y) }
            when (index) {
                0 -> onResume()
                1 -> onRestart()
                2 -> onSettings()
                3 -> onHome()
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onResume)
    }

    override fun render(delta: Float) {
        ui.begin()
        ui.drawTitle("PAUSED")
        ui.drawPanel(UiBounds(ui.viewport.worldWidth * 0.08f, ui.viewport.worldHeight * 0.2f, ui.viewport.worldWidth * 0.84f, ui.viewport.worldHeight * 0.62f))
        listOf("RESUME", "RESTART", "SETTINGS", "HOME").forEachIndexed { index, text ->
            val icon = when (index) {
                0 -> "ui/buttons/resume-button.png"
                1 -> "ui/buttons/restart-button.png"
                2 -> "ui/icons/settings-icon.png"
                else -> "ui/buttons/home-button.png"
            }
            ui.drawButton(buttons[index], text, spritePath = icon)
        }
    }
}

class VictoryScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    carTextures: Map<String, Texture>,
    private val level: LevelDefinition,
    private val completion: LevelCompletionStats,
    private val bestTimeMillis: Long,
    private val stars: Int,
    private val nextAvailable: Boolean,
    private val onReplay: () -> Unit,
    private val onNext: () -> Unit,
    private val onHome: () -> Unit
) : UiGameScreen(textures, environmentTextures, carTextures) {
    private val buttons: List<UiBounds>
        get() {
            val screenWidth = ui.viewport.worldWidth
            val screenHeight = ui.viewport.worldHeight
            val margin = screenWidth * 0.055f
            val gap = screenWidth * 0.025f
            val width = (screenWidth - margin * 2f - gap * 2f) / 3f
            val height = min(50f, screenHeight * 0.07f)
            return (0..2).map { index ->
                UiBounds(margin + index * (width + gap), screenHeight * 0.08f, width, height)
            }
        }

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            when {
                buttons[0].contains(point.x, point.y) -> onHome()
                buttons[1].contains(point.x, point.y) -> onReplay()
                buttons[2].contains(point.x, point.y) && nextAvailable -> onNext()
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onHome)
    }

    override fun render(delta: Float) {
        ui.begin()
        val (width, height) = screenSize()
        ui.drawPaperPanel(UiBounds(width * 0.06f, height * 0.18f, width * 0.88f, height * 0.68f))
        ui.drawStars(stars, width / 2f, height * 0.81f, min(width * 0.15f, height * 0.11f), width * 0.62f)
        ui.drawPillButton(
            UiBounds(width * 0.1f, height * 0.68f, width * 0.8f, min(58f, height * 0.09f)),
            "LEVEL COMPLETE",
            UiButtonStyle.RED
        )
        ui.drawText(level.title, width / 2f, height * 0.61f, GOLD, 0.95f, width * 0.75f)
        ui.drawPaperPanel(UiBounds(width * 0.16f, height * 0.43f, width * 0.68f, height * 0.16f))
        ui.drawText(
            "TIME ${GameHud.formatElapsedTime(completion.elapsedTimeMillis)}  BEST ${GameHud.formatElapsedTime(bestTimeMillis)}",
            width / 2f,
            height * 0.56f,
            WHITE,
            0.78f,
            width * 0.62f
        )
        ui.drawText(
            "CARS ${completion.carsCleared}  COLLISIONS ${completion.collisions}",
            width / 2f,
            height * 0.515f,
            WHITE,
            0.78f,
            width * 0.62f
        )
        ui.drawText(
            "LIVES ${completion.livesRemaining}  MOVES ${completion.moves}",
            width / 2f,
            height * 0.47f,
            WHITE,
            0.78f,
            width * 0.62f
        )
        ui.drawPillButton(buttons[0], "HOME", UiButtonStyle.BLUE, iconPath = "ui/buttons/home-button.png")
        ui.drawPillButton(buttons[1], "REPLAY", UiButtonStyle.BLUE, iconPath = "ui/buttons/restart-button.png")
        ui.drawPillButton(
            buttons[2],
            "NEXT",
            if (nextAvailable) UiButtonStyle.GREEN else UiButtonStyle.DISABLED,
            symbol = UiButtonSymbol.PLAY,
            enabled = nextAvailable
        )
        if (!nextAvailable) {
            ui.drawText("More levels are not installed yet.", width / 2f, height * 0.045f, MUTED, 0.7f)
        }
    }
}

class SettingsScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    carTextures: Map<String, Texture>,
    private val audioManager: GameAudioManager,
    private val onBack: () -> Unit
) : UiGameScreen(textures, environmentTextures, carTextures) {
    private val backButton: UiBounds
        get() {
            val size = min(ui.viewport.worldWidth * 0.14f, 54f)
            return UiBounds(12f, ui.viewport.worldHeight - size - 12f, size, size)
        }
    private val panel: UiBounds
        get() = UiBounds(ui.viewport.worldWidth * 0.08f, ui.viewport.worldHeight * 0.2f, ui.viewport.worldWidth * 0.84f, ui.viewport.worldHeight * 0.56f)
    private val musicToggle: UiBounds
        get() = UiBounds(panel.left + panel.width * 0.72f, panel.bottom + panel.height * 0.72f, panel.width * 0.2f, panel.height * 0.13f)
    private val sfxToggle: UiBounds
        get() = UiBounds(panel.left + panel.width * 0.72f, panel.bottom + panel.height * 0.48f, panel.width * 0.2f, panel.height * 0.13f)
    private val musicSlider: UiBounds
        get() = UiBounds(panel.left + panel.width * 0.26f, panel.bottom + panel.height * 0.31f, panel.width * 0.66f, panel.height * 0.045f)
    private val sfxSlider: UiBounds
        get() = UiBounds(panel.left + panel.width * 0.26f, panel.bottom + panel.height * 0.13f, panel.width * 0.66f, panel.height * 0.045f)
    private var activeSlider: UiBounds? = null

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            when {
                backButton.contains(point.x, point.y) -> onBack()
                musicToggle.contains(point.x, point.y) -> audioManager.setMusicEnabled(!audioManager.settings.musicEnabled)
                sfxToggle.contains(point.x, point.y) -> audioManager.setSfxEnabled(!audioManager.settings.sfxEnabled)
                musicSlider.contains(point.x, point.y) -> {
                    activeSlider = musicSlider
                    setVolume(musicSlider, point.x) { audioManager.setMusicVolume(it) }
                }
                sfxSlider.contains(point.x, point.y) -> {
                    activeSlider = sfxSlider
                    setVolume(sfxSlider, point.x) { audioManager.setSfxVolume(it) }
                }
            }
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            val slider = activeSlider ?: return false
            val x = ui.unproject(screenX, screenY).x
            when (slider) {
                musicSlider -> setVolume(slider, x) { audioManager.setMusicVolume(it) }
                sfxSlider -> setVolume(slider, x) { audioManager.setSfxVolume(it) }
            }
            return true
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            activeSlider = null
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onBack)
    }

    private fun setVolume(bounds: UiBounds, x: Float, apply: (Float) -> Unit) {
        apply(((x - bounds.left) / bounds.width).coerceIn(0f, 1f))
    }

    override fun render(delta: Float) {
        ui.begin()
        val (width, height) = screenSize()
        ui.drawTitle("SETTINGS")
        ui.drawFittedSprite("ui/buttons/back-button.png", backButton)
        ui.drawPanel(panel)
        val settings = audioManager.settings
        ui.drawText("MUSIC", panel.left + panel.width * 0.46f, panel.bottom + panel.height * 0.78f, WHITE, 1f)
        ui.drawFittedSprite(
            if (settings.musicEnabled) ScreenUi.MUSIC_ON_PATH else ScreenUi.MUSIC_OFF_PATH,
            UiBounds(panel.left + panel.width * 0.1f, panel.bottom + panel.height * 0.715f, panel.height * 0.15f, panel.height * 0.15f)
        )
        ui.drawPillButton(
            musicToggle,
            if (settings.musicEnabled) "ON" else "OFF",
            if (settings.musicEnabled) UiButtonStyle.GREEN else UiButtonStyle.DISABLED
        )
        ui.drawText("SFX", panel.left + panel.width * 0.46f, panel.bottom + panel.height * 0.54f, WHITE, 1f)
        ui.drawFittedSprite(
            if (settings.sfxEnabled) ScreenUi.SOUND_ON_PATH else ScreenUi.SOUND_OFF_PATH,
            UiBounds(panel.left + panel.width * 0.1f, panel.bottom + panel.height * 0.475f, panel.height * 0.15f, panel.height * 0.15f)
        )
        ui.drawPillButton(
            sfxToggle,
            if (settings.sfxEnabled) "ON" else "OFF",
            if (settings.sfxEnabled) UiButtonStyle.GREEN else UiButtonStyle.DISABLED
        )
        drawSlider(musicSlider, settings.musicVolume, "Music volume")
        drawSlider(sfxSlider, settings.sfxVolume, "SFX volume")
        ui.drawText("Changes are saved automatically.", width / 2f, height * 0.12f, MUTED, 0.72f)
    }

    private fun drawSlider(bounds: UiBounds, value: Float, label: String) {
        ui.drawText(label, bounds.left + bounds.width / 2f, bounds.top + 16f, MUTED, 0.7f)
        ui.drawSlider(bounds, value)
    }
}
