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
import com.traffic.escape.compat.settings.ScreenOrientation
import com.traffic.escape.compat.settings.UiSettingsRepository
import com.traffic.escape.compat.ui.ScreenUi
import com.traffic.escape.compat.ui.UiBounds
import com.traffic.escape.compat.ui.UiBackdrop
import com.traffic.escape.compat.ui.UiAboutActionGlyph
import com.traffic.escape.compat.ui.UiButtonStyle
import com.traffic.escape.compat.ui.UiButtonSymbol
import com.traffic.escape.compat.ui.LevelCardState
import com.traffic.escape.compat.ui.MIN_UI_TOUCH_TARGET
import com.traffic.escape.compat.ui.UiButtonPressState
import com.traffic.escape.compat.ui.UiHomeButtonStyle
import com.traffic.escape.compat.ui.UiHomeGlyph
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

abstract class UiGameScreen(
    protected val textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture> = emptyMap(),
    carTextures: Map<String, Texture> = emptyMap(),
    protected val uiSettings: UiSettingsRepository
) : ScreenAdapter() {
    protected val ui = ScreenUi(
        textures,
        environmentTextures,
        carTextures,
        uiSettings,
        developerScreenName()
    )
    protected val buttonPressState = UiButtonPressState()
    private var activeOriginalButton: UiBounds? = null
    protected abstract val input: InputProcessor

    override fun show() {
        Gdx.input.setCatchKey(Input.Keys.BACK, true)
        Gdx.input.setCatchKey(Input.Keys.ESCAPE, true)
        Gdx.input.inputProcessor = input
    }

    override fun hide() {
        buttonPressState.cancel()
        activeOriginalButton = null
        if (Gdx.input.inputProcessor === input) Gdx.input.inputProcessor = null
    }

    override fun resize(width: Int, height: Int) = ui.resize(width, height)

    override fun dispose() = ui.dispose()

    protected fun backKey(keycode: Int, action: () -> Unit): Boolean {
        return dispatchBackAction(keycode, Input.Keys.BACK, Input.Keys.ESCAPE, action)
    }

    protected fun screenSize() = ui.viewport.worldWidth to ui.viewport.worldHeight

    protected fun buttonContains(bounds: UiBounds, x: Float, y: Float): Boolean =
        ui.configuredButtonBounds(bounds).contains(x, y)

    protected fun pressButton(pointer: Int, bounds: UiBounds, x: Float, y: Float): Boolean {
        val configuredBounds = ui.configuredButtonBounds(bounds)
        if (!buttonPressState.press(pointer, configuredBounds, x, y)) return false
        activeOriginalButton = bounds
        return true
    }

    protected fun releaseButton(pointer: Int, x: Float, y: Float): UiBounds? {
        if (buttonPressState.release(pointer, x, y) == null) {
            activeOriginalButton = null
            return null
        }
        return activeOriginalButton.also { activeOriginalButton = null }
    }

    protected fun buttonPressed(bounds: UiBounds): Boolean =
        buttonPressState.isPressed(ui.configuredButtonBounds(bounds))

    protected fun centeredButton(index: Int, count: Int, width: Float, height: Float): UiBounds {
        val (screenWidth, screenHeight) = screenSize()
        val step = height * 1.28f * ui.spacingScale()
        val firstCenterY = screenHeight * 0.51f + step * (count - 1) / 2f
        return UiBounds(
            left = (screenWidth - width) / 2f,
            bottom = firstCenterY - index * step - height / 2f,
            width = width,
            height = height
        )
    }

    private fun developerScreenName(): String =
        javaClass.simpleName
            .removeSuffix("Screen")
            .replace(Regex("([a-z0-9])([A-Z])"), "\$1-\$2")
            .lowercase()
            .ifBlank { "default" }

    companion object {
        val WHITE = Color.valueOf("243542")
        val GOLD = Color.valueOf("9B661F")
        val MUTED = Color.valueOf("657986")
        val LOCK_ICON = "ui/icons/lock-icon.png"
        val STAR_GOLD = "ui/icons/star-gold.png"
        val STAR_OUTLINE = "ui/icons/star-outline.png"
    }
}

internal data class HomeScreenLayout(
    val brand: UiBounds,
    val stats: UiBounds,
    val info: UiBounds,
    val settings: UiBounds,
    val play: UiBounds,
    val levels: UiBounds,
    val tutorial: UiBounds,
    val about: UiBounds,
    val rate: UiBounds,
    val exit: UiBounds
)

data class HomeProgressSummary(
    val personalBestLevel: Int?,
    val starsEarned: Int,
    val totalStars: Int
)

internal fun homeProgressSummary(
    levelIds: List<String>,
    progress: LevelProgressRepository
): HomeProgressSummary {
    val bestLevelIndex = levelIds.indexOfLast { progress.stars(it) > 0 }
    return HomeProgressSummary(
        personalBestLevel = bestLevelIndex.takeIf { it >= 0 }?.plus(1),
        starsEarned = levelIds.sumOf(progress::stars),
        totalStars = levelIds.size * 3
    )
}

internal fun homeScreenLayout(width: Float, height: Float): HomeScreenLayout {
    require(width > 0f && height > 0f)
    return if (height >= width) {
        val margin = width * 0.04f
        val footerGap = max(4f, width * 0.014f)
        val footerHeight = max(MIN_UI_TOUCH_TARGET, min(82f, height * 0.102f))
        val footerWidth = (width - margin * 2f - footerGap * 2f) / 3f
        val footerY = max(8f, height * 0.06f)
        val footerButtons = (0..2).map { index ->
            UiBounds(margin + index * (footerWidth + footerGap), footerY, footerWidth, footerHeight)
        }

        val sectionGap = max(8f, height * 0.025f)
        val secondaryHeight = max(48f, min(64f, height * 0.08f))
        val secondaryMargin = width * 0.03f
        val secondaryButtonGap = max(7f, width * 0.02f)
        val secondaryWidth = (width - secondaryMargin * 2f - secondaryButtonGap) / 2f
        val secondaryY = footerY + footerHeight + sectionGap
        val playWidth = min(width * 0.72f, 360f)
        val playHeight = max(56f, min(82f, min(height * 0.105f, playWidth / 3.5f)))
        val playY = secondaryY + secondaryHeight + sectionGap
        val statsHeight = max(MIN_UI_TOUCH_TARGET, min(76f, height * 0.085f))
        val statsMargin = width * 0.055f
        val stats = UiBounds(
            statsMargin,
            playY + playHeight + sectionGap,
            width - statsMargin * 2f,
            statsHeight
        )
        val iconSize = max(MIN_UI_TOUCH_TARGET, min(48f, width * 0.13f))
        val topMargin = max(8f, height * 0.025f)
        val brandGap = max(8f, height * 0.0125f)
        val iconY = height - topMargin - iconSize
        val brandY = max(stats.top + brandGap, height * 0.72f)
        val maxBrandHeight = (height - topMargin - brandGap - brandY).coerceAtLeast(0f)
        val brandHeight = min(min(width * 0.55f, height * 0.25f), maxBrandHeight)
        val brandWidth = min(width * 0.84f, brandHeight * 2f)

        HomeScreenLayout(
            brand = UiBounds((width - brandWidth) / 2f, brandY, brandWidth, brandHeight),
            stats = stats,
            info = UiBounds(margin, iconY, iconSize, iconSize),
            settings = UiBounds(width - margin - iconSize, iconY, iconSize, iconSize),
            play = UiBounds((width - playWidth) / 2f, playY, playWidth, playHeight),
            levels = UiBounds(secondaryMargin, secondaryY, secondaryWidth, secondaryHeight),
            tutorial = UiBounds(
                secondaryMargin + secondaryWidth + secondaryButtonGap,
                secondaryY,
                secondaryWidth,
                secondaryHeight
            ),
            about = footerButtons[0],
            rate = footerButtons[1],
            exit = footerButtons[2]
        )
    } else {
        val margin = max(12f, width * 0.04f)
        val iconSize = max(MIN_UI_TOUCH_TARGET, min(48f, height * 0.15f))
        val iconY = height - max(8f, height * 0.04f) - iconSize
        val footerHeight = max(MIN_UI_TOUCH_TARGET, min(58f, height * 0.14f))
        val footerGap = max(4f, width * 0.012f)
        val footerMargin = width * 0.06f
        val footerWidth = (width - footerMargin * 2f - footerGap * 2f) / 3f
        val footerY = max(8f, height * 0.04f)
        val footerButtons = (0..2).map { index ->
            UiBounds(footerMargin + index * (footerWidth + footerGap), footerY, footerWidth, footerHeight)
        }
        val actionLeft = width * 0.54f
        val actionWidth = width * 0.4f
        val secondaryGap = max(7f, width * 0.015f)
        val secondaryWidth = (actionWidth - secondaryGap) / 2f
        val secondaryHeight = max(48f, min(58f, height * 0.17f))
        val secondaryY = height * 0.29f
        val playHeight = max(56f, min(78f, height * 0.2f))
        HomeScreenLayout(
            brand = UiBounds(width * 0.13f, height * 0.5f, width * 0.4f, height * 0.42f),
            stats = UiBounds(width * 0.08f, height * 0.235f, width * 0.42f, height * 0.14f),
            info = UiBounds(margin, iconY, iconSize, iconSize),
            settings = UiBounds(width - margin - iconSize, iconY, iconSize, iconSize),
            play = UiBounds(actionLeft, height * 0.5f, actionWidth, playHeight),
            levels = UiBounds(actionLeft, secondaryY, secondaryWidth, secondaryHeight),
            tutorial = UiBounds(actionLeft + secondaryWidth + secondaryGap, secondaryY, secondaryWidth, secondaryHeight),
            about = footerButtons[0],
            rate = footerButtons[1],
            exit = footerButtons[2]
        )
    }
}

class HomeScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    private val onPlay: () -> Unit,
    private val onLevels: () -> Unit,
    private val onSettings: () -> Unit,
    private val onExit: () -> Unit,
    private val onHowToPlay: () -> Unit,
    private val onAbout: () -> Unit,
    private val onRateUs: () -> Unit,
    uiSettings: UiSettingsRepository,
    private val progressSummary: HomeProgressSummary,
    carTextures: Map<String, Texture> = emptyMap()
) : UiGameScreen(textures, environmentTextures, carTextures, uiSettings) {
    private var layout = homeScreenLayout(ui.viewport.worldWidth, ui.viewport.worldHeight)

    override fun resize(width: Int, height: Int) {
        super.resize(width, height)
        layout = homeScreenLayout(ui.viewport.worldWidth, ui.viewport.worldHeight)
    }

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val layout = layout
            listOf(
                layout.play,
                layout.levels,
                layout.tutorial,
                layout.info,
                layout.settings,
                layout.about,
                layout.rate,
                layout.exit
            )
                .firstOrNull { buttonContains(it, point.x, point.y) }
                ?.let { pressButton(pointer, it, point.x, point.y) }
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            return buttonPressState.drag(pointer, point.x, point.y)
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val released = releaseButton(pointer, point.x, point.y)
            if (released != null) uiSettings.vibrateIfEnabled()
            val layout = layout
            when (released) {
                layout.play -> onPlay()
                layout.levels -> onLevels()
                layout.tutorial -> onHowToPlay()
                layout.info, layout.about -> onAbout()
                layout.settings -> onSettings()
                layout.rate -> onRateUs()
                layout.exit -> onExit()
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onExit)
    }

    override fun render(delta: Float) {
        val layout = layout
        ui.begin(backdrop = UiBackdrop.HOME_SCENE)
        drawHomeBrand(layout.brand)
        ui.drawHomeStatsPanel(
            layout.stats,
            progressSummary.personalBestLevel,
            progressSummary.starsEarned,
            progressSummary.totalStars
        )
        ui.drawHomeImageButton(
            layout.info,
            ScreenUi.HOME_INFO_BUTTON_PATH,
            buttonPressed(layout.info)
        )
        ui.drawHomeImageButton(
            layout.settings,
            ScreenUi.HOME_SETTINGS_BUTTON_PATH,
            buttonPressed(layout.settings)
        )
        ui.drawHomePlayButton(
            layout.play,
            pressed = buttonPressed(layout.play)
        )
        ui.drawHomeImageButton(
            layout.levels,
            ScreenUi.HOME_LEVELS_BUTTON_PATH,
            buttonPressed(layout.levels)
        )
        ui.drawHomeImageButton(
            layout.tutorial,
            ScreenUi.HOME_HOW_TO_PLAY_BUTTON_PATH,
            buttonPressed(layout.tutorial)
        )
        ui.drawHomeImageButton(
            layout.about,
            ScreenUi.HOME_ABOUT_BUTTON_PATH,
            buttonPressed(layout.about)
        )
        ui.drawHomeImageButton(
            layout.rate,
            ScreenUi.HOME_RATE_BUTTON_PATH,
            buttonPressed(layout.rate)
        )
        ui.drawHomeImageButton(
            layout.exit,
            ScreenUi.HOME_EXIT_BUTTON_PATH,
            buttonPressed(layout.exit)
        )
        ui.finishFrame(delta)
    }

    private fun drawHomeBrand(bounds: UiBounds) {
        ui.drawFittedSpriteExact(ScreenUi.HOME_TITLE_PATH, bounds)
    }

}

class LevelSelectionScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    private val levels: List<LevelDefinition>,
    private val progress: LevelProgressRepository,
    private val onSelect: (LevelDefinition) -> Unit,
    private val onBack: () -> Unit,
    uiSettings: UiSettingsRepository
) : UiGameScreen(textures, environmentTextures, uiSettings = uiSettings) {
    private var currentPage = 0
    private var pressedCardIndex: Int? = null
    private var animationElapsed = 0f
    private val levelIds = levels.map(LevelDefinition::id)
    private val pageCount = levelSelectionPageCount(levels.size)
    private val levelsOnPage: Int
        get() = (levels.size - levelSelectionPageStart(currentPage)).coerceIn(0, LEVELS_PER_PAGE)
    private val columns: Int
        get() = levelsOnPage.coerceIn(1, LEVEL_SELECTION_COLUMNS)
    private val rows: Int
        get() = if (levelsOnPage == 0) 1 else (levelsOnPage + columns - 1) / columns
    private val headerBounds: UiBounds
        get() {
            val (width, height) = screenSize()
            val headerWidth = min(width * 0.76f, height * 0.75f)
            val headerHeight = headerWidth * (100f / 291f)
            val bottom = min(height * 0.82f, height - headerHeight - 12f)
            return UiBounds((width - headerWidth) / 2f, bottom, headerWidth, headerHeight)
        }
    private val challengeBounds: UiBounds
        get() {
            val (width, height) = screenSize()
            val bannerWidth = min(width * 0.66f, height * 1.55f)
            val bannerHeight = bannerWidth * (52f / 288f)
            val bottom = min(height * 0.75f, headerBounds.bottom - bannerHeight - height * 0.025f)
            return UiBounds((width - bannerWidth) / 2f, bottom, bannerWidth, bannerHeight)
        }
    private val panelBounds: UiBounds
        get() {
            val (width, height) = screenSize()
            return UiBounds(width * 0.045f, height * 0.16f, width * 0.91f, height * 0.58f)
        }
    private val promptBounds: UiBounds
        get() {
            val (width, height) = screenSize()
            val promptWidth = min(width * 0.76f, height * 0.54f)
            val promptHeight = promptWidth * (58f / 302f)
            return UiBounds((width - promptWidth) / 2f, height * 0.035f, promptWidth, promptHeight)
        }
    private val backButton: UiBounds
        get() {
            val size = min(ui.viewport.worldWidth * 0.14f, 54f).coerceAtLeast(MIN_UI_TOUCH_TARGET)
            return UiBounds(12f, ui.viewport.worldHeight - size - 12f, size, size)
        }
    private val gridTop: Float
        get() = ui.viewport.worldHeight * 0.66f
    private val gridBottom: Float
        get() = ui.viewport.worldHeight * 0.29f
    private val cardHeight: Float
        get() {
            val width = ui.viewport.worldWidth
            val height = ui.viewport.worldHeight
            val heightLimited = (gridTop - gridBottom - rowGap * (rows - 1)) / rows
            val widthLimited = (width * 0.82f - (columns - 1) * columnGap) / columns
            val preferredHeight = height * if (levelsOnPage <= 2) 0.24f else 0.115f
            return min(widthLimited, min(heightLimited, preferredHeight))
        }
    private val rowGap: Float
        get() = max(4f, min(8f, ui.viewport.worldHeight * 0.02f))
    private val columnGap: Float
        get() = max(4f, min(8f, ui.viewport.worldWidth * 0.02f))
    private val columnStep: Float
        get() = cardWidth + columnGap
    private val cardWidth: Float
        get() = cardHeight
    private val gridContentHeight: Float
        get() = rows * cardHeight + (rows - 1) * rowGap
    private val firstRowTop: Float
        get() = (gridTop + gridBottom + gridContentHeight) / 2f
    private val previousPageButton: UiBounds
        get() {
            val (width, height) = screenSize()
            val buttonSize = min(58f, height * 0.12f).coerceAtLeast(MIN_UI_TOUCH_TARGET)
            return UiBounds(width * 0.015f, height * 0.46f, buttonSize, buttonSize)
        }
    private val nextPageButton: UiBounds
        get() {
            val (width, height) = screenSize()
            val buttonSize = min(58f, height * 0.12f).coerceAtLeast(MIN_UI_TOUCH_TARGET)
            return UiBounds(width - buttonSize - width * 0.015f, height * 0.46f, buttonSize, buttonSize)
        }

    private fun cardBounds(slot: Int): UiBounds {
        val row = slot / columns
        val column = slot % columns
        val rowStart = row * columns
        val itemsInRow = min(columns, levelsOnPage - rowStart)
        val rowWidth = itemsInRow * cardWidth + (itemsInRow - 1) * columnGap
        val rowLeft = (ui.viewport.worldWidth - rowWidth) / 2f
        val top = firstRowTop - row * (cardHeight + rowGap)
        return UiBounds(rowLeft + column * columnStep, top - cardHeight, cardWidth, cardHeight)
    }

    private fun cardAt(x: Float, y: Float): Pair<Int, UiBounds>? {
        if (y !in gridBottom..gridTop) return null
        val pageStart = levelSelectionPageStart(currentPage)
        for (slot in 0 until levelsOnPage) {
            val bounds = cardBounds(slot)
            if (buttonContains(bounds, x, y)) return (pageStart + slot) to bounds
        }
        return null
    }

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            if (buttonContains(backButton, point.x, point.y)) {
                pressButton(pointer, backButton, point.x, point.y)
                return true
            }
            if (buttonContains(promptBounds, point.x, point.y)) {
                pressButton(pointer, promptBounds, point.x, point.y)
                return true
            }
            when {
                currentPage > 0 && buttonContains(previousPageButton, point.x, point.y) -> {
                    pressButton(pointer, previousPageButton, point.x, point.y)
                    return true
                }
                currentPage < pageCount - 1 && buttonContains(nextPageButton, point.x, point.y) -> {
                    pressButton(pointer, nextPageButton, point.x, point.y)
                    return true
                }
            }
            pressedCardIndex = null
            val card = cardAt(point.x, point.y)
            val levelIndex = card?.first
            if (
                levelIndex != null &&
                levelIndex in levels.indices &&
                progress.isUnlocked(levelIds, levelIndex)
            ) {
                pressedCardIndex = levelIndex
                pressButton(pointer, card.second, point.x, point.y)
            }
            return point.y in gridBottom..gridTop
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            return buttonPressState.drag(pointer, point.x, point.y)
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val pressedIndex = pressedCardIndex
            val released = releaseButton(pointer, point.x, point.y)
            if (released != null) uiSettings.vibrateIfEnabled()
            pressedCardIndex = null
            when {
                released == backButton -> onBack()
                released == previousPageButton ->
                    currentPage = levelSelectionPageAfter(currentPage, pageCount, -1)
                released == nextPageButton ->
                    currentPage = levelSelectionPageAfter(currentPage, pageCount, 1)
                released == promptBounds -> {
                    val currentIndex = levels.indexOfFirst { it.id == progress.currentLevelId() }
                    levels.getOrNull(currentIndex)
                        ?.takeIf { progress.isUnlocked(levelIds, currentIndex) }
                        ?.let(onSelect)
                }
                released != null && pressedIndex != null && pressedIndex in levels.indices &&
                    progress.isUnlocked(levelIds, pressedIndex) -> onSelect(levels[pressedIndex])
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onBack)
    }

    override fun render(delta: Float) {
        ui.begin(backdrop = UiBackdrop.MODERN_MENU)
        val (width, height) = screenSize()
        animationElapsed = (animationElapsed + delta.coerceIn(0f, 0.1f)) % 5.4f
        val glowAlpha = 0.08f + (0.5f + 0.5f * sin(animationElapsed * 6.2831855f / 5.4f)) * 0.16f
        check(ui.drawCoverSpriteIfLoaded(LEVEL_SELECT_BACKGROUND)) {
            "The Level Select background is not loaded."
        }
        ui.drawSprite(LEVEL_SELECT_PANEL, panelBounds)
        ui.drawFittedSpriteExact(LEVEL_SELECT_HEADER, headerBounds)
        ui.drawTintedSprite(
            LEVEL_SELECT_HEADER,
            headerBounds,
            Color(1f, 0.88f, 0.3f, glowAlpha)
        )
        ui.drawFittedSpriteExact(LEVEL_SELECT_CHALLENGE, challengeBounds)
        ui.drawFittedSpriteExact(
            LEVEL_SELECT_CHECK_LEFT,
            UiBounds(headerBounds.left - headerBounds.width * 0.14f, headerBounds.bottom + headerBounds.height * 0.2f,
                headerBounds.width * 0.12f, headerBounds.height * 0.22f)
        )
        ui.drawFittedSpriteExact(
            LEVEL_SELECT_CHECK_RIGHT,
            UiBounds(headerBounds.right + headerBounds.width * 0.02f, headerBounds.bottom + headerBounds.height * 0.2f,
                headerBounds.width * 0.12f, headerBounds.height * 0.22f)
        )
        ui.drawFittedSpriteExact(
            LEVEL_SELECT_BACK_BUTTON,
            backButton,
            pressed = buttonPressed(backButton)
        )
        repeat(levelsOnPage) { slot ->
            val bounds = cardBounds(slot)
            val index = levelSelectionPageStart(currentPage) + slot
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
            ui.drawLevelSelectCard(
                bounds,
                index + 1,
                levelStars,
                cardState,
                glowAlpha,
                pressed = buttonPressed(bounds)
            )
        }
        if (levelsOnPage == 0) {
            ui.drawText("NO LEVELS AVAILABLE", width / 2f, height * 0.5f, MUTED, 0.9f, width * 0.8f)
        }
        ui.drawFittedSpriteExact(
            LEVEL_SELECT_TAP_PROMPT,
            promptBounds,
            pressed = buttonPressed(promptBounds)
        )
        if (pageCount > 1) {
            ui.drawFittedSpriteExact(
                LEVEL_SELECT_PREVIOUS,
                previousPageButton,
                pressed = buttonPressed(previousPageButton)
            )
            ui.drawPageDots(width / 2f, panelBounds.bottom + panelBounds.height * 0.12f, pageCount, currentPage)
            ui.drawFittedSpriteExact(
                LEVEL_SELECT_NEXT,
                nextPageButton,
                pressed = buttonPressed(nextPageButton)
            )
            ui.drawText(
                "${currentPage * LEVELS_PER_PAGE + 1}–${min((currentPage + 1) * LEVELS_PER_PAGE, levels.size)} of ${levels.size}",
                width / 2f + width * 0.2f,
                panelBounds.bottom + panelBounds.height * 0.09f,
                Color.WHITE,
                0.62f,
                width * 0.25f,
                panelBounds.height * 0.12f
            )
        }
        ui.finishFrame(delta)
    }

    private companion object {
        const val LEVEL_SELECT_BACKGROUND = "ui/level-select/background.png"
        const val LEVEL_SELECT_BACK_BUTTON = "ui/about/about-back-button.png"
        const val LEVEL_SELECT_PANEL = "ui/level-select/panel.png"
        const val LEVEL_SELECT_HEADER = "ui/level-select/header.png"
        const val LEVEL_SELECT_CHALLENGE = "ui/level-select/challenge-ready.png"
        const val LEVEL_SELECT_TAP_PROMPT = "ui/level-select/tap-to-play.png"
        const val LEVEL_SELECT_PREVIOUS = "ui/level-select/page-previous.png"
        const val LEVEL_SELECT_NEXT = "ui/level-select/page-next.png"
        const val LEVEL_SELECT_CHECK_LEFT = "ui/level-select/check-left.png"
        const val LEVEL_SELECT_CHECK_RIGHT = "ui/level-select/check-right.png"
    }
}

internal const val LEVELS_PER_PAGE = 20
internal const val LEVEL_SELECTION_COLUMNS = 5
internal const val LEVEL_SELECTION_ROWS = 4

internal fun levelSelectionPageCount(levelCount: Int): Int {
    require(levelCount >= 0)
    val requiredPages = (levelCount + LEVELS_PER_PAGE - 1) / LEVELS_PER_PAGE
    return max(1, requiredPages)
}

internal fun levelSelectionPageStart(pageIndex: Int): Int {
    require(pageIndex >= 0)
    return pageIndex * LEVELS_PER_PAGE
}

internal fun levelSelectionPageAfter(currentPage: Int, pageCount: Int, direction: Int): Int {
    require(pageCount > 0)
    require(currentPage in 0 until pageCount)
    require(direction == -1 || direction == 1)
    return (currentPage + direction).coerceIn(0, pageCount - 1)
}

class HowToPlayScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    carTextures: Map<String, Texture>,
    private val onBack: () -> Unit,
    private val onStartPlaying: () -> Unit,
    uiSettings: UiSettingsRepository
) : UiGameScreen(textures, environmentTextures, carTextures, uiSettings) {
    private var currentPage = 0
    private val panel: UiBounds
        get() = UiBounds(
            ui.viewport.worldWidth * 0.06f,
            ui.viewport.worldHeight * 0.04f,
            ui.viewport.worldWidth * 0.88f,
            ui.viewport.worldHeight * 0.84f
        )
    private val backButton: UiBounds
        get() {
            val size = min(ui.viewport.worldWidth * 0.14f, 54f).coerceAtLeast(MIN_UI_TOUCH_TARGET)
            return UiBounds(12f, ui.viewport.worldHeight - size - 12f, size, size)
        }
    private val illustration: UiBounds
        get() {
            val width = ui.viewport.worldWidth
            val height = ui.viewport.worldHeight
            val illustrationWidth = width * 0.76f
            val illustrationHeight = min(height * 0.36f, illustrationWidth * 0.82f)
            return UiBounds((width - illustrationWidth) / 2f, height * 0.49f,
                illustrationWidth, illustrationHeight)
        }
    private val previousButton: UiBounds
        get() {
            val size = max(MIN_UI_TOUCH_TARGET, min(54f, ui.viewport.worldHeight * 0.075f))
            return UiBounds(14f, ui.viewport.worldHeight * 0.055f, size, size)
        }
    private val nextButton: UiBounds
        get() {
            val size = max(MIN_UI_TOUCH_TARGET, min(54f, ui.viewport.worldHeight * 0.075f))
            return UiBounds(ui.viewport.worldWidth - size - 14f, ui.viewport.worldHeight * 0.055f, size, size)
        }
    private val startButton: UiBounds
        get() {
            val width = ui.viewport.worldWidth * 0.64f
            val height = max(MIN_UI_TOUCH_TARGET, min(58f, ui.viewport.worldHeight * 0.09f))
            return UiBounds((ui.viewport.worldWidth - width) / 2f, ui.viewport.worldHeight * 0.17f,
                width, height)
        }

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            when {
                buttonContains(backButton, point.x, point.y) ->
                    pressButton(pointer, backButton, point.x, point.y)
                buttonContains(previousButton, point.x, point.y) && currentPage > 0 ->
                    pressButton(pointer, previousButton, point.x, point.y)
                buttonContains(nextButton, point.x, point.y) && currentPage < PAGE_COUNT - 1 ->
                    pressButton(pointer, nextButton, point.x, point.y)
                currentPage == PAGE_COUNT - 1 && buttonContains(startButton, point.x, point.y) ->
                    pressButton(pointer, startButton, point.x, point.y)
            }
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            return buttonPressState.drag(pointer, point.x, point.y)
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val released = releaseButton(pointer, point.x, point.y)
            if (released != null) uiSettings.vibrateIfEnabled()
            when (released) {
                backButton -> onBack()
                previousButton -> currentPage = (currentPage - 1).coerceAtLeast(0)
                nextButton -> currentPage = (currentPage + 1).coerceAtMost(PAGE_COUNT - 1)
                startButton -> if (currentPage == PAGE_COUNT - 1) onStartPlaying()
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onBack)
    }

    override fun render(delta: Float) {
        ui.begin(backdrop = UiBackdrop.TUTORIAL)
        val (width, height) = screenSize()
        ui.drawPanel(panel)
        ui.drawTitle("HOW TO PLAY")
        ui.drawBackButton(backButton, pressed = buttonPressed(backButton))
        ui.drawTutorialIllustration(illustration, currentPage)
        val instruction = when (currentPage) {
            0 -> "Slide the cars to create a clear path\nand move the green car to the exit."
            1 -> "Move blocking cars out of the green car's path,\nthen slide it toward the exit."
            else -> "Tap Undo to reverse your last move. Hint shows a\nsuggested next move when you get stuck."
        }
        ui.drawText(instruction, width / 2f, height * 0.39f, WHITE, 0.84f, width * 0.82f,
            maxHeight = height * 0.09f)
        if (currentPage == 0) {
            ui.drawText(
                "Horizontal cars slide left/right; vertical cars slide up/down.",
                width / 2f,
                height * 0.295f,
                MUTED,
                0.68f,
                width * 0.82f
            )
        }
        if (currentPage == PAGE_COUNT - 1) {
            ui.drawPillButton(
                startButton,
                "START PLAYING",
                UiButtonStyle.GREEN,
                symbol = UiButtonSymbol.PLAY,
                pressed = buttonPressed(startButton),
                glossy = true
            )
        }
        val navigationY = previousButton.bottom + previousButton.height / 2f
        ui.drawCircleButton(
            previousButton,
            "<",
            enabled = currentPage > 0,
            pressed = buttonPressed(previousButton)
        )
        ui.drawTutorialProgressDots(width / 2f, navigationY, PAGE_COUNT, currentPage)
        ui.drawCircleButton(
            nextButton,
            ">",
            enabled = currentPage < PAGE_COUNT - 1,
            pressed = buttonPressed(nextButton)
        )
        ui.finishFrame(delta)
    }

    private companion object {
        const val PAGE_COUNT = 3
    }
}

class PauseScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    private val onResume: () -> Unit,
    private val onRestart: () -> Unit,
    private val onSettings: () -> Unit,
    private val onHome: () -> Unit,
    uiSettings: UiSettingsRepository
) : UiGameScreen(textures, environmentTextures, uiSettings = uiSettings) {
    private var pauseLightElapsed = 0f

    private val buttons: List<UiBounds>
        get() {
            val (width, height) = screenSize()
            val panelWidth = min(width * 0.86f, height * 0.42f)
            val buttonHeight = max(MIN_UI_TOUCH_TARGET, height * 0.083f)
            val buttonWidth = min(buttonHeight * PAUSE_BUTTON_ASPECT_RATIO, panelWidth * 0.84f)
            return (0..3).map { index ->
                val centerY = height * (0.67f - index * 0.105f)
                UiBounds(
                    (width - buttonWidth) / 2f,
                    centerY - buttonHeight / 2f,
                    buttonWidth,
                    buttonHeight
                )
            }
        }

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            buttons.firstOrNull { buttonContains(it, point.x, point.y) }
                ?.let { pressButton(pointer, it, point.x, point.y) }
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            return buttonPressState.drag(pointer, point.x, point.y)
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val released = releaseButton(pointer, point.x, point.y)
            if (released != null) uiSettings.vibrateIfEnabled()
            when (released) {
                buttons[0] -> onResume()
                buttons[1] -> onRestart()
                buttons[2] -> onSettings()
                buttons[3] -> onHome()
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onResume)
    }

    override fun render(delta: Float) {
        pauseLightElapsed = (pauseLightElapsed + delta.coerceIn(0f, 0.1f)) % PAUSE_LIGHT_CYCLE_SECONDS
        val lightPulse =
            (sin(pauseLightElapsed * Math.PI.toFloat() * 2f / PAUSE_LIGHT_CYCLE_SECONDS).toFloat() + 1f) / 2f
        ui.begin()
        ui.drawDimOverlay(PAUSE_DIM_BASE_ALPHA + lightPulse * PAUSE_DIM_PULSE_ALPHA)
        val (width, height) = screenSize()
        val panelWidth = min(width * 0.86f, height * 0.42f)
        val naturalPanelHeight = panelWidth / PAUSE_PANEL_ASPECT_RATIO
        val panelHeight = max(naturalPanelHeight, height * PAUSE_PANEL_HEIGHT_RATIO)
        val panelTop = (height + naturalPanelHeight) / 2f
        val panel = UiBounds(
            (width - panelWidth) / 2f,
            panelTop - panelHeight,
            panelWidth,
            panelHeight
        )
        ui.drawSprite(PAUSE_PANEL_PATH, panel)

        val headerWidth = min(width * 0.76f, panel.width * 0.94f)
        val headerHeight = headerWidth / PAUSE_HEADER_ASPECT_RATIO
        val header = UiBounds(
            (width - headerWidth) / 2f,
            panel.top + headerHeight * 0.46f - headerHeight / 2f,
            headerWidth,
            headerHeight
        )
        ui.drawFittedSpriteExact(PAUSE_HEADER_PATH, header)

        listOf(
            PAUSE_RESUME_BUTTON_PATH,
            PAUSE_RESTART_BUTTON_PATH,
            PAUSE_SETTINGS_BUTTON_PATH,
            PAUSE_HOME_BUTTON_PATH
        ).forEachIndexed { index, path ->
            ui.drawFittedSpriteExact(
                path,
                ui.configuredButtonBounds(buttons[index]),
                buttonPressed(buttons[index])
            )
        }
        ui.finishFrame(delta)
    }

    private companion object {
        const val PAUSE_PANEL_PATH = "ui/pause/pause-panel.png"
        const val PAUSE_HEADER_PATH = "ui/pause/pause-header.png"
        const val PAUSE_RESUME_BUTTON_PATH = "ui/pause/pause-resume-button.png"
        const val PAUSE_RESTART_BUTTON_PATH = "ui/pause/pause-restart-button.png"
        const val PAUSE_SETTINGS_BUTTON_PATH = "ui/pause/pause-settings-button.png"
        const val PAUSE_HOME_BUTTON_PATH = "ui/pause/pause-home-button.png"
        const val PAUSE_PANEL_ASPECT_RATIO = 500f / 640f
        const val PAUSE_HEADER_ASPECT_RATIO = 475f / 250f
        const val PAUSE_BUTTON_ASPECT_RATIO = 475f / 100f
        const val PAUSE_PANEL_HEIGHT_RATIO = 0.55f
        const val PAUSE_LIGHT_CYCLE_SECONDS = 12f
        const val PAUSE_DIM_BASE_ALPHA = 0.16f
        const val PAUSE_DIM_PULSE_ALPHA = 0.045f
    }
}

class VictoryScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    private val completion: LevelCompletionStats,
    private val stars: Int,
    private val bestMoves: Int,
    private val nextAvailable: Boolean,
    private val onReplay: () -> Unit,
    private val onNext: () -> Unit,
    private val onLevels: () -> Unit,
    uiSettings: UiSettingsRepository
) : UiGameScreen(textures, environmentTextures, uiSettings = uiSettings) {
    private var elapsed = 0f
    private val nextButton: UiBounds
        get() = UiBounds(
            ui.viewport.worldWidth * 0.13f,
            ui.viewport.worldHeight * 0.235f,
            ui.viewport.worldWidth * 0.74f,
            max(MIN_UI_TOUCH_TARGET, min(64f, ui.viewport.worldHeight * 0.09f))
        )
    private val secondaryButtons: List<UiBounds>
        get() {
            val width = ui.viewport.worldWidth
            val margin = width * 0.1f
            val gap = width * 0.06f
            val buttonWidth = (width - margin * 2f - gap) / 2f
            val buttonHeight = max(MIN_UI_TOUCH_TARGET, min(54f, ui.viewport.worldHeight * 0.075f))
            return (0..1).map { index ->
                UiBounds(margin + index * (buttonWidth + gap), ui.viewport.worldHeight * 0.1f,
                    buttonWidth, buttonHeight)
            }
        }
    private val buttons: List<UiBounds>
        get() = listOf(nextButton) + secondaryButtons

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            buttons.forEachIndexed { index, bounds ->
                if ((index != 0 || nextAvailable) && buttonContains(bounds, point.x, point.y)) {
                    pressButton(pointer, bounds, point.x, point.y)
                }
            }
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            return buttonPressState.drag(pointer, point.x, point.y)
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val released = releaseButton(pointer, point.x, point.y)
            if (released != null) uiSettings.vibrateIfEnabled()
            when (released) {
                buttons[0] -> if (nextAvailable) onNext()
                buttons[1] -> onReplay()
                buttons[2] -> onLevels()
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onLevels)
    }

    override fun render(delta: Float) {
        elapsed += delta.coerceAtLeast(0f)
        ui.begin(backdrop = UiBackdrop.VICTORY)
        val (width, height) = screenSize()
        ui.drawVictoryConfetti(elapsed)
        ui.drawCelebrationStars(
            stars,
            width / 2f,
            height * 0.87f,
            min(width * 0.18f, height * 0.12f),
            width * 0.72f,
            elapsed
        )
        val badgeSize = min(width * 0.15f, height * 0.11f)
        ui.drawFittedSpriteExact(
            ScreenUi.VICTORY_BADGE_PATH,
            UiBounds(width * 0.08f, height * 0.665f, badgeSize, badgeSize)
        )
        ui.drawVictoryRibbon(
            UiBounds(width * 0.23f, height * 0.68f, width * 0.66f, min(66f, height * 0.1f)),
            "Level Complete!"
        )
        val statistics = UiBounds(width * 0.12f, height * 0.4f, width * 0.76f, min(190f, height * 0.23f))
        ui.drawPanel(statistics, fillAlpha = 0.96f)
        val rows = listOf(
            "MOVES" to completion.moves.toString(),
            "BEST MOVES" to bestMoves.toString(),
            "CARS CLEARED" to completion.carsCleared.toString()
        )
        val rowHeight = statistics.height / rows.size
        rows.forEachIndexed { index, (label, value) ->
            val baseline = statistics.top - rowHeight * (index + 0.63f)
            if (index == 1) {
                ui.drawFittedSpriteExact(
                    ScreenUi.TROPHY_ICON_PATH,
                    UiBounds(
                        statistics.left + statistics.width * 0.06f,
                        baseline - rowHeight * 0.17f,
                        rowHeight * 0.38f,
                        rowHeight * 0.34f
                    )
                )
            }
            ui.drawText(label, statistics.left + statistics.width * 0.43f, baseline, MUTED, 0.78f,
                statistics.width * 0.52f)
            ui.drawText(value, statistics.left + statistics.width * 0.81f, baseline, WHITE, 0.92f,
                statistics.width * 0.18f)
        }
        ui.drawPillButton(
            buttons[0],
            "NEXT LEVEL",
            if (nextAvailable) UiButtonStyle.GREEN else UiButtonStyle.DISABLED,
            iconPath = "ui/buttons/play-button.png",
            enabled = nextAvailable,
            pressed = buttonPressed(buttons[0]),
            glossy = true
        )
        ui.drawPillButton(
            buttons[1],
            "REPLAY",
            UiButtonStyle.BLUE,
            iconPath = "ui/buttons/restart-button.png",
            pressed = buttonPressed(buttons[1]),
            glossy = true
        )
        ui.drawPillButton(
            buttons[2],
            "LEVELS",
            UiButtonStyle.BLUE,
            symbol = UiButtonSymbol.GRID,
            pressed = buttonPressed(buttons[2]),
            glossy = true
        )
        if (!nextAvailable) {
            ui.drawText("More levels are not installed yet.", width / 2f, height * 0.045f, MUTED, 0.7f)
        }
        ui.finishFrame(delta)
    }
}

class LevelFailedScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    private val onRetry: () -> Unit,
    private val onLevels: () -> Unit,
    uiSettings: UiSettingsRepository
) : UiGameScreen(textures, environmentTextures, uiSettings = uiSettings) {
    private val retryButton: UiBounds
        get() = UiBounds(
            ui.viewport.worldWidth * 0.13f,
            ui.viewport.worldHeight * 0.255f,
            ui.viewport.worldWidth * 0.74f,
            max(MIN_UI_TOUCH_TARGET, min(64f, ui.viewport.worldHeight * 0.09f))
        )
    private val levelsButton: UiBounds
        get() = UiBounds(
            ui.viewport.worldWidth * 0.18f,
            ui.viewport.worldHeight * 0.12f,
            ui.viewport.worldWidth * 0.64f,
            max(MIN_UI_TOUCH_TARGET, min(56f, ui.viewport.worldHeight * 0.075f))
        )

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            listOf(retryButton, levelsButton).firstOrNull { buttonContains(it, point.x, point.y) }
                ?.let { pressButton(pointer, it, point.x, point.y) }
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            return buttonPressState.drag(pointer, point.x, point.y)
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val released = releaseButton(pointer, point.x, point.y)
            if (released != null) uiSettings.vibrateIfEnabled()
            when (released) {
                retryButton -> onRetry()
                levelsButton -> onLevels()
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onLevels)
    }

    override fun render(delta: Float) {
        ui.begin(backdrop = UiBackdrop.FAILED)
        val (width, height) = screenSize()
        ui.drawFailureIcon(width / 2f, height * 0.83f, min(width * 0.32f, height * 0.19f))
        ui.drawFailureBarrier(
            UiBounds(width * 0.2f, height * 0.64f, width * 0.6f, min(70f, height * 0.1f))
        )
        ui.drawFailureRibbon(
            UiBounds(width * 0.11f, height * 0.51f, width * 0.78f, min(64f, height * 0.09f)),
            "Level Failed!"
        )
        ui.drawText(
            "Try again with fewer moves.",
            width / 2f,
            height * 0.455f,
            WHITE,
            0.9f,
            width * 0.82f
        )
        ui.drawPillButton(
            retryButton,
            "RETRY",
            UiButtonStyle.GREEN,
            iconPath = "ui/buttons/restart-button.png",
            pressed = buttonPressed(retryButton),
            glossy = true
        )
        ui.drawPillButton(
            levelsButton,
            "LEVELS",
            UiButtonStyle.BLUE,
            symbol = UiButtonSymbol.GRID,
            pressed = buttonPressed(levelsButton),
            glossy = true
        )
        ui.finishFrame(delta)
    }
}

class SettingsScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    private val audioManager: GameAudioManager,
    uiSettings: UiSettingsRepository,
    private val onBack: () -> Unit,
    private val onAbout: () -> Unit = {}
) : UiGameScreen(textures, environmentTextures, uiSettings = uiSettings) {
    private enum class InfoPage {
        Privacy
    }

    private var settingsAnimationElapsed = 0f
    private val headerPulseTint = Color.WHITE.cpy()

    private val backButton: UiBounds
        get() {
            val size = min(ui.viewport.worldWidth * 0.14f, 54f).coerceAtLeast(MIN_UI_TOUCH_TARGET)
            return UiBounds(12f, ui.viewport.worldHeight - size - 12f, size, size)
        }
    private val panel: UiBounds
        get() {
            val expandedLayout = ui.viewport.worldHeight >= 700f &&
                ui.viewport.worldHeight >= ui.viewport.worldWidth
            val bottom = ui.viewport.worldHeight * if (expandedLayout) 0.10f else 0.04f
            return UiBounds(
                ui.viewport.worldWidth * 0.05f,
                bottom,
                ui.viewport.worldWidth * 0.90f,
                ui.viewport.worldHeight * 0.96f - bottom
            )
        }
    private val legacyPanel: UiBounds
        get() = UiBounds(
            ui.viewport.worldWidth * 0.06f,
            ui.viewport.worldHeight * 0.005f,
            ui.viewport.worldWidth * 0.88f,
            ui.viewport.worldHeight * 0.99f
        )
    private var infoPage: InfoPage? = null
    private var activeSlider: UiBounds? = null

    private fun rowBounds(index: Int): UiBounds {
        return settingsRowBounds(index, ui.viewport.worldWidth, ui.viewport.worldHeight)
    }

    private fun toggleBounds(index: Int): UiBounds {
        val row = rowBounds(index)
        val width = row.width * 0.22f
        val height = max(MIN_UI_TOUCH_TARGET, row.height * 0.68f)
        val centerY = row.bottom + row.height * 0.5f
        return UiBounds(row.left + row.width * 0.76f, centerY - height / 2f, width, height)
    }

    private val musicToggle: UiBounds get() = toggleBounds(1)
    private val sfxToggle: UiBounds get() = toggleBounds(0)
    private val vibrationToggle: UiBounds get() = toggleBounds(2)
    private val musicVolumeSlider: UiBounds get() = audioVolumeSlider(1)
    private val sfxVolumeSlider: UiBounds get() = audioVolumeSlider(0)
    private val orientationButtons: List<UiBounds>
        get() {
            val row = rowBounds(3)
            val width = row.width * SETTINGS_ORIENTATION_BUTTON_WIDTH_RATIO
            val gap = row.width * SETTINGS_ORIENTATION_BUTTON_GAP_RATIO
            val left = row.left + row.width * SETTINGS_ORIENTATION_BUTTON_LEFT_RATIO
            val visualHeight = min(
                row.height * SETTINGS_ORIENTATION_BUTTON_HEIGHT_RATIO,
                width / SETTINGS_ORIENTATION_ASPECT
            )
            val height = max(MIN_UI_TOUCH_TARGET, visualHeight)
            val centerY = row.bottom + row.height * SETTINGS_ORIENTATION_BUTTON_CENTER_Y_RATIO
            val bottom = centerY - height / 2f
            return (0..2).map { index ->
                UiBounds(left + index * (width + gap), bottom, width, height)
            }
        }
    private val privacyAboutButtons: List<UiBounds>
        get() = listOf(rowBounds(4), rowBounds(5))

    private fun audioVolumeSlider(index: Int): UiBounds {
        val row = rowBounds(index)
        val height = max(4f, row.height * 0.12f)
        return UiBounds(
            row.left + row.width * 0.23f,
            row.bottom + row.height * 0.32f,
            row.width * 0.52f,
            height
        )
    }

    private fun sliderTouchBounds(bounds: UiBounds): UiBounds {
        val height = max(MIN_UI_TOUCH_TARGET, bounds.height)
        return UiBounds(bounds.left, bounds.bottom + (bounds.height - height) / 2f, bounds.width, height)
    }

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            when {
                buttonContains(backButton, point.x, point.y) ->
                    pressButton(pointer, backButton, point.x, point.y)
                infoPage != null -> Unit
                buttonContains(musicToggle, point.x, point.y) ->
                    pressButton(pointer, musicToggle, point.x, point.y)
                buttonContains(sfxToggle, point.x, point.y) ->
                    pressButton(pointer, sfxToggle, point.x, point.y)
                buttonContains(vibrationToggle, point.x, point.y) ->
                    pressButton(pointer, vibrationToggle, point.x, point.y)
                orientationButtons.any { buttonContains(it, point.x, point.y) } -> {
                    val bounds = orientationButtons.first { buttonContains(it, point.x, point.y) }
                    pressButton(pointer, bounds, point.x, point.y)
                }
                privacyAboutButtons.any { buttonContains(it, point.x, point.y) } -> {
                    val bounds = privacyAboutButtons.first { buttonContains(it, point.x, point.y) }
                    pressButton(pointer, bounds, point.x, point.y)
                }
                buttonContains(sliderTouchBounds(musicVolumeSlider), point.x, point.y) -> {
                    activeSlider = musicVolumeSlider
                    setVolume(musicVolumeSlider, point.x) { audioManager.setMusicVolume(it) }
                }
                buttonContains(sliderTouchBounds(sfxVolumeSlider), point.x, point.y) -> {
                    activeSlider = sfxVolumeSlider
                    setVolume(sfxVolumeSlider, point.x) { audioManager.setSfxVolume(it) }
                }
            }
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != 0) return false
            val slider = activeSlider ?: return false
            val x = ui.unproject(screenX, screenY).x
            when (slider) {
                musicVolumeSlider -> setVolume(slider, x) { audioManager.setMusicVolume(it) }
                sfxVolumeSlider -> setVolume(slider, x) { audioManager.setSfxVolume(it) }
            }
            return true
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val released = releaseButton(pointer, point.x, point.y)
            activeSlider = null
            if (released != null) uiSettings.vibrateIfEnabled()
            when {
                released == backButton -> {
                    if (infoPage == null) onBack() else infoPage = null
                }
                released == musicToggle ->
                    audioManager.setMusicEnabled(!audioManager.settings.musicEnabled)
                released == sfxToggle ->
                    audioManager.setSfxEnabled(!audioManager.settings.sfxEnabled)
                released == vibrationToggle ->
                    uiSettings.setVibrationEnabled(!uiSettings.settings.vibrationEnabled)
                released != null && released in orientationButtons ->
                    uiSettings.setOrientation(ORIENTATIONS[orientationButtons.indexOf(released)])
                released == privacyAboutButtons[0] -> infoPage = InfoPage.Privacy
                released == privacyAboutButtons[1] -> onAbout()
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode) {
            if (infoPage == null) onBack() else infoPage = null
        }
    }

    private fun setVolume(bounds: UiBounds, x: Float, apply: (Float) -> Unit) {
        apply(((x - bounds.left) / bounds.width).coerceIn(0f, 1f))
    }

    private fun drawToggle(
        rowIndex: Int,
        label: String,
        enabled: Boolean,
        toggle: UiBounds
    ) {
        val row = rowBounds(rowIndex)
        ui.drawText(
            label,
            row.left + row.width * 0.34f,
            row.bottom + row.height * 0.45f,
            WHITE,
            0.9f,
            row.width * 0.58f
        )
        ui.drawModernSwitch(toggle, enabled, pressed = buttonPressed(toggle))
    }

    private fun drawAudioToggle(
        rowIndex: Int,
        enabled: Boolean,
        toggle: UiBounds,
        volumeSlider: UiBounds,
        volume: Float
    ) {
        val row = rowBounds(rowIndex)
        ui.drawText(
            if (rowIndex == 0) "SOUND EFFECTS" else "MUSIC",
            row.left + row.width * 0.34f,
            row.bottom + row.height * 0.67f,
            WHITE,
            0.82f,
            row.width * 0.58f
        )
        ui.drawModernSwitch(toggle, enabled, pressed = buttonPressed(toggle))
        ui.drawModernSlider(volumeSlider, volume, pressed = activeSlider == volumeSlider)
    }

    override fun render(delta: Float) {
        if (ui.viewport.worldWidth > ui.viewport.worldHeight) {
            renderLegacySettings(delta)
        } else {
            renderReferenceSettings(delta)
        }
    }

    private fun renderLegacySettings(delta: Float) {
        ui.begin(backdrop = UiBackdrop.MODERN_MENU)
        ui.drawModernPanel(legacyPanel, fillAlpha = 0.58f)
        ui.drawText(
            when (infoPage) {
                InfoPage.Privacy -> "PRIVACY"
                null -> "SETTINGS"
            },
            ui.viewport.worldWidth / 2f,
            ui.viewport.worldHeight * 0.955f,
            WHITE,
            1.12f,
            ui.viewport.worldWidth * 0.72f
        )
        ui.drawText(
            "PREFERENCES",
            ui.viewport.worldWidth / 2f,
            ui.viewport.worldHeight * 0.89f,
            MUTED,
            0.72f,
            ui.viewport.worldWidth * 0.7f
        )
        ui.drawModernButton(
            backButton,
            "<",
            pressed = buttonPressed(backButton)
        )
        if (infoPage != null) {
            drawInfoPage(infoPage!!, legacyPanel)
            ui.finishFrame(delta)
            return
        }
        val settings = audioManager.settings
        for (index in 0 until SETTINGS_ROW_COUNT) {
            ui.drawModernPanel(rowBounds(index), fillAlpha = 0.94f)
        }
        drawAudioToggle(0, settings.sfxEnabled, sfxToggle, sfxVolumeSlider, settings.sfxVolume)
        drawAudioToggle(1, settings.musicEnabled, musicToggle, musicVolumeSlider, settings.musicVolume)
        drawToggle(2, "VIBRATION", uiSettings.settings.vibrationEnabled, vibrationToggle)
        drawOrientationRow()
        val privacyAbout = privacyAboutButtons
        ui.drawModernActionRow(
            privacyAbout[0],
            "PRIVACY",
            pressed = buttonPressed(privacyAbout[0])
        )
        ui.drawModernActionRow(
            privacyAbout[1],
            "ABOUT",
            pressed = buttonPressed(privacyAbout[1])
        )
        ui.finishFrame(delta)
    }

    private fun renderReferenceSettings(delta: Float) {
        settingsAnimationElapsed = (settingsAnimationElapsed + delta.coerceIn(0f, 0.1f)) % SETTINGS_LIGHT_CYCLE
        val pulse = 0.5f + 0.5f * sin(settingsAnimationElapsed * TWO_PI / SETTINGS_LIGHT_CYCLE)
        ui.begin(backdrop = UiBackdrop.CITY)
        ui.drawDimOverlay(0.10f + pulse * 0.04f)
        drawSettingsPanelSlices()
        if (infoPage == null) {
            ui.drawFittedSpriteExact(SETTINGS_HEADER_ASSET, settingsHeaderBounds())
            headerPulseTint.a = 0.025f + pulse * 0.06f
            ui.drawTintedSprite(SETTINGS_HEADER_ASSET, settingsHeaderBounds(), headerPulseTint)
            ui.drawFittedSpriteExact(SETTINGS_PREFERENCES_ASSET, settingsPreferencesBounds())
        } else {
            ui.drawText(
                "PRIVACY",
                ui.viewport.worldWidth / 2f,
                ui.viewport.worldHeight * 0.86f,
                GOLD,
                1.05f,
                ui.viewport.worldWidth * 0.7f
            )
        }
        ui.drawFittedSpriteExact(SETTINGS_BACK_ASSET, backButton, pressed = buttonPressed(backButton))
        if (infoPage != null) {
            drawInfoPage(infoPage!!, panel)
            ui.finishFrame(delta)
            return
        }

        val settings = audioManager.settings
        for (index in 0 until SETTINGS_ROW_COUNT) {
            val rowAsset = if (index == ORIENTATION_ROW_INDEX) {
                SETTINGS_ORIENTATION_PANEL_ASSET
            } else {
                SETTINGS_ROW_ASSETS[index]
            }
            ui.drawSprite(rowAsset, rowBounds(index))
        }
        drawAssetAudioControls(settings.sfxEnabled, sfxToggle, sfxVolumeSlider, settings.sfxVolume)
        drawAssetAudioControls(
            settings.musicEnabled,
            musicToggle,
            musicVolumeSlider,
            settings.musicVolume
        )
        drawAssetSwitch(uiSettings.settings.vibrationEnabled, vibrationToggle)
        drawAssetOrientationButtons()
        ui.finishFrame(delta)
    }

    private fun drawSettingsPanelSlices() {
        val frame = panel
        val capHeight = frame.width * SETTINGS_PANEL_CAP_RATIO
        val footerHeight = frame.width * SETTINGS_PANEL_FOOTER_RATIO
        val middleHeight = (frame.height - capHeight - footerHeight).coerceAtLeast(1f)
        ui.drawSprite(
            SETTINGS_PANEL_FOOTER_ASSET,
            UiBounds(frame.left, frame.bottom, frame.width, footerHeight)
        )
        ui.drawSprite(
            SETTINGS_PANEL_MIDDLE_ASSET,
            UiBounds(frame.left, frame.bottom + footerHeight, frame.width, middleHeight)
        )
        ui.drawSprite(
            SETTINGS_PANEL_TOP_ASSET,
            UiBounds(frame.left, frame.top - capHeight, frame.width, capHeight)
        )
    }

    private fun settingsHeaderBounds(): UiBounds {
        val width = min(ui.viewport.worldWidth * 0.61f, panel.width * 0.78f)
        val height = width / SETTINGS_HEADER_ASPECT
        return UiBounds(
            (ui.viewport.worldWidth - width) / 2f,
            ui.viewport.worldHeight * 0.92f - height / 2f,
            width,
            height
        )
    }

    private fun settingsPreferencesBounds(): UiBounds {
        val width = min(ui.viewport.worldWidth * 0.76f, panel.width * 0.9f)
        val height = width / SETTINGS_PREFERENCES_ASPECT
        return UiBounds(
            (ui.viewport.worldWidth - width) / 2f,
            ui.viewport.worldHeight * 0.82f - height / 2f,
            width,
            height
        )
    }

    private fun drawAssetAudioControls(
        enabled: Boolean,
        toggle: UiBounds,
        volumeSlider: UiBounds,
        volume: Float
    ) {
        ui.drawSettingsSlider(volumeSlider, volume, pressed = activeSlider == volumeSlider)
        drawAssetSwitch(enabled, toggle)
    }

    private fun drawAssetSwitch(enabled: Boolean, toggle: UiBounds) {
        ui.drawFittedSpriteExact(
            if (enabled) SETTINGS_SWITCH_ON_ASSET else SETTINGS_SWITCH_OFF_ASSET,
            ui.configuredButtonBounds(toggle),
            pressed = buttonPressed(toggle)
        )
    }

    private fun drawAssetOrientationButtons() {
        val row = rowBounds(ORIENTATION_ROW_INDEX)
        val centerY = row.bottom + row.height * SETTINGS_ORIENTATION_BUTTON_CENTER_Y_RATIO
        val visualHeight = min(
            row.height * SETTINGS_ORIENTATION_BUTTON_HEIGHT_RATIO,
            row.width * SETTINGS_ORIENTATION_BUTTON_WIDTH_RATIO / SETTINGS_ORIENTATION_ASPECT
        )
        val selected = uiSettings.settings.orientation
        orientationButtons.forEachIndexed { index, bounds ->
            val path = when (ORIENTATIONS[index]) {
                ScreenOrientation.Auto ->
                    if (selected == ScreenOrientation.Auto) {
                        SETTINGS_AUTO_BUTTON_ASSET
                    } else {
                        SETTINGS_AUTO_BUTTON_OFF_ASSET
                    }
                ScreenOrientation.Portrait ->
                    if (selected == ScreenOrientation.Portrait) {
                        SETTINGS_PORTRAIT_SELECTED_ASSET
                    } else {
                        SETTINGS_PORTRAIT_BUTTON_ASSET
                    }
                ScreenOrientation.Landscape ->
                    if (selected == ScreenOrientation.Landscape) {
                        SETTINGS_LANDSCAPE_SELECTED_ASSET
                    } else {
                        SETTINGS_LANDSCAPE_BUTTON_ASSET
                    }
            }
            ui.drawFittedSpriteExact(
                path,
                UiBounds(bounds.left, centerY - visualHeight / 2f, bounds.width, visualHeight),
                pressed = buttonPressed(bounds)
            )
        }
    }

    private fun drawOrientationRow() {
        val row = rowBounds(3)
        ui.drawText(
            "ORIENTATION",
            row.left + row.width * 0.22f,
            row.bottom + row.height * 0.47f,
            MUTED,
            0.76f,
            row.width * 0.34f
        )
        orientationButtons.forEachIndexed { index, bounds ->
            val orientation = ORIENTATIONS[index]
            val selected = uiSettings.settings.orientation == orientation
            ui.drawModernButton(
                bounds,
                ORIENTATION_LABELS[index],
                primary = selected,
                pressed = buttonPressed(bounds)
            )
        }
    }

    private fun drawInfoPage(page: InfoPage, contentPanel: UiBounds) {
        val centerX = contentPanel.left + contentPanel.width / 2f
        val maxWidth = contentPanel.width * 0.84f
        val lines = when (page) {
            InfoPage.Privacy -> listOf(
                "Progress and preferences are stored",
                "locally on this device.",
                "This game does not request account sign-in",
                "or network access."
            )
        }
        val firstY = contentPanel.bottom + contentPanel.height * 0.69f
        lines.forEachIndexed { index, line ->
            ui.drawText(
                line,
                centerX,
                firstY - index * contentPanel.height * 0.12f,
                if (index == 0) GOLD else WHITE,
                if (index == 0) 0.9f else 0.78f,
                maxWidth
            )
        }
    }

    private companion object {
        const val SETTINGS_LIGHT_CYCLE = 7.5f
        const val TWO_PI = 6.2831855f
        const val ORIENTATION_ROW_INDEX = 3
        const val SETTINGS_PANEL_CAP_RATIO = 160f / 440f
        const val SETTINGS_PANEL_FOOTER_RATIO = 130f / 440f
        const val SETTINGS_HEADER_ASPECT = 425f / 162f
        const val SETTINGS_PREFERENCES_ASPECT = 445f / 56f
        const val SETTINGS_ORIENTATION_ASPECT = 145f / 53f
        const val SETTINGS_ORIENTATION_BUTTON_WIDTH_RATIO = 0.268f
        const val SETTINGS_ORIENTATION_BUTTON_GAP_RATIO = 0.014f
        const val SETTINGS_ORIENTATION_BUTTON_LEFT_RATIO = 0.087f
        const val SETTINGS_ORIENTATION_BUTTON_HEIGHT_RATIO = 0.30f
        const val SETTINGS_ORIENTATION_BUTTON_CENTER_Y_RATIO = 0.435f
        const val SETTINGS_PANEL_TOP_ASSET = "ui/settings/settings-screen-panel-top.png"
        const val SETTINGS_PANEL_MIDDLE_ASSET = "ui/settings/settings-screen-panel-middle.png"
        const val SETTINGS_PANEL_FOOTER_ASSET = "ui/settings/settings-screen-panel-footer.png"
        const val SETTINGS_HEADER_ASSET = "ui/settings/settings-screen-header.png"
        const val SETTINGS_BACK_ASSET = "ui/settings/settings-screen-back-button.png"
        const val SETTINGS_PREFERENCES_ASSET = "ui/settings/settings-screen-preferences.png"
        const val SETTINGS_SWITCH_ON_ASSET = "ui/settings/settings-screen-switch-on.png"
        const val SETTINGS_SWITCH_OFF_ASSET = "ui/settings/settings-screen-switch-off.png"
        const val SETTINGS_AUTO_BUTTON_ASSET = "ui/settings/settings-screen-auto-button.png"
        const val SETTINGS_AUTO_BUTTON_OFF_ASSET = "ui/settings/settings-screen-auto-button-off.png"
        const val SETTINGS_PORTRAIT_BUTTON_ASSET = "ui/settings/settings-screen-portrait-button.png"
        const val SETTINGS_PORTRAIT_SELECTED_ASSET = "ui/settings/settings-screen-portrait-selected.png"
        const val SETTINGS_LANDSCAPE_BUTTON_ASSET = "ui/settings/settings-screen-landscape-button.png"
        const val SETTINGS_LANDSCAPE_SELECTED_ASSET = "ui/settings/settings-screen-landscape-selected.png"
        const val SETTINGS_ORIENTATION_PANEL_ASSET = "ui/settings/settings-screen-orientation-panel.png"
        val SETTINGS_ROW_ASSETS = listOf(
            "ui/settings/settings-screen-sound-row.png",
            "ui/settings/settings-screen-music-row.png",
            "ui/settings/settings-screen-vibration-row.png",
            "ui/settings/settings-screen-orientation-row.png",
            "ui/settings/settings-screen-privacy-row.png",
            "ui/settings/settings-screen-about-row.png"
        )
        val ORIENTATIONS = listOf(
            ScreenOrientation.Auto,
            ScreenOrientation.Portrait,
            ScreenOrientation.Landscape
        )
        val ORIENTATION_LABELS = listOf("AUTO", "PORTRAIT", "LANDSCAPE")
    }
}

internal const val SETTINGS_ROW_COUNT = 6

internal fun settingsRowBounds(index: Int, width: Float, height: Float): UiBounds {
    require(index in 0 until SETTINGS_ROW_COUNT)
    require(width > 0f && height > 0f)

    if (width > height) {
        val panel = UiBounds(width * 0.06f, height * 0.005f, width * 0.88f, height * 0.99f)
        val gap = max(4f, min(8f, panel.height * 0.018f))
        val rowHeight = min(
            80f,
            max(MIN_UI_TOUCH_TARGET, (panel.height * 0.72f - gap * 3f) / 4f)
        )
        val columnGap = max(8f, panel.width * 0.035f)
        val columnWidth = (panel.width - 24f - columnGap) / 2f
        val column = if (index < 4) 0 else 1
        val row = if (index < 4) index else index - 4
        val firstTop = panel.bottom + panel.height * 0.84f
        val top = firstTop - row * (rowHeight + gap)
        return UiBounds(
            panel.left + 12f + column * (columnWidth + columnGap),
            top - rowHeight,
            columnWidth,
            rowHeight
        )
    }

    val expandedLayout = height >= 700f
    val panelBottom = if (expandedLayout) height * 0.10f else height * 0.04f
    val panel = UiBounds(width * 0.05f, panelBottom, width * 0.90f, height * 0.96f - panelBottom)
    val gap = if (expandedLayout) {
        15.5f
    } else {
        max(4f, min(16f, panel.height * 0.02f))
    }
    val regular = max(48f, min(if (expandedLayout) 66f else 62f, panel.height * 0.083f))
    val audio = max(48f, min(if (expandedLayout) 68f else 66f, panel.height * 0.092f))
    val orientation = if (expandedLayout) {
        max(90f, min(110f, (panel.width - 24f) / 2.985f))
    } else {
        max(50f, min(68f, panel.height * 0.095f))
    }
    val heights = listOf(audio, audio, regular, orientation, regular, regular)
    val contentHeight = heights.sum() + gap * (SETTINGS_ROW_COUNT - 1)
    val firstTop = max(height * if (expandedLayout) 0.80f else 0.81f, panel.bottom + contentHeight)
    val offset = (0 until index).fold(0f) { total, row -> total + heights[row] + gap }
    return UiBounds(
        panel.left + 12f,
        firstTop - offset - heights[index],
        panel.width - 24f,
        heights[index]
    )
}

internal data class AboutScreenLayout(
    val landscape: Boolean,
    val panel: UiBounds,
    val header: UiBounds,
    val backButton: UiBounds,
    val checkers: List<UiBounds>,
    val gameIcon: UiBounds,
    val gameTitle: UiBounds,
    val laurels: List<UiBounds>,
    val versionTag: UiBounds,
    val poweredBy: UiBounds,
    val dividers: List<UiBounds>,
    val descriptionPanel: UiBounds,
    val descriptionText: UiBounds,
    val actions: List<UiBounds>,
    val footer: UiBounds
)

internal fun aboutScreenLayout(width: Float, height: Float): AboutScreenLayout {
    require(width > 0f && height > 0f)

    fun centered(boxWidth: Float, boxHeight: Float, centerX: Float, centerY: Float) =
        UiBounds(centerX - boxWidth / 2f, centerY - boxHeight / 2f, boxWidth, boxHeight)

    if (width > height) {
        val panel = UiBounds(width * 0.035f, height * 0.04f, width * 0.93f, height * 0.92f)
        val headerWidth = min(width * 0.26f, min(height * 0.50f, panel.width * 0.30f))
        val backSize = min(height * 0.17f, 54f).coerceAtLeast(MIN_UI_TOUCH_TARGET)
        val checkerWidth = min(panel.width * 0.13f, width * 0.14f)
        val iconSize = min(height * 0.38f, panel.height * 0.43f)
        val titleWidth = min(panel.width * 0.30f, width * 0.30f)
        val title = centered(titleWidth, titleWidth / (382f / 48f), width * 0.21f, height * 0.20f)
        val laurelWidth = height * 0.045f
        val laurelGap = width * 0.012f
        val versionWidth = width * 0.16f
        val poweredWidth = width * 0.29f
        val description = UiBounds(width * 0.38f, height * 0.36f, width * 0.58f, height * 0.29f)
        val actionWidth = panel.width * 0.25f
        val actionGap = panel.width * 0.035f
        val actionHeight = height * 0.13f
        val actionStart = (width - (actionWidth * 3f + actionGap * 2f)) / 2f
        val footerWidth = panel.width * 0.36f
        return AboutScreenLayout(
            landscape = true,
            panel = panel,
            header = centered(headerWidth, headerWidth / (205f / 84f), width / 2f, height * 0.85f),
            backButton = UiBounds(width * 0.05f, height - backSize - 8f, backSize, backSize),
            checkers = listOf(
                centered(checkerWidth, checkerWidth / (88f / 29f), panel.left + panel.width * 0.18f, height * 0.71f),
                centered(checkerWidth, checkerWidth / (88f / 29f), panel.right - panel.width * 0.18f, height * 0.71f)
            ),
            gameIcon = centered(iconSize, iconSize, width * 0.21f, height * 0.52f),
            gameTitle = title,
            laurels = listOf(
                centered(laurelWidth, height * 0.16f, title.left - laurelWidth / 2f - laurelGap, height * 0.20f),
                centered(laurelWidth, height * 0.16f, title.right + laurelWidth / 2f + laurelGap, height * 0.20f)
            ),
            versionTag = centered(versionWidth, versionWidth / (115f / 40f), width * 0.50f, height * 0.82f),
            poweredBy = centered(poweredWidth, poweredWidth / (202f / 40f), width * 0.79f, height * 0.82f),
            dividers = listOf(
                centered(width * 0.05f, width * 0.05f / (77f / 18f), width * 0.61f, height * 0.82f),
                centered(width * 0.05f, width * 0.05f / (77f / 18f), width * 0.93f, height * 0.82f)
            ),
            descriptionPanel = description,
            descriptionText = centered(
                width * 0.52f,
                width * 0.52f / (336f / 66f),
                description.left + description.width * 0.51f,
                description.bottom + description.height * 0.54f
            ),
            actions = (0..2).map { index ->
                UiBounds(
                    actionStart + index * (actionWidth + actionGap),
                    height * 0.18f,
                    actionWidth,
                    actionHeight
                )
            },
            footer = centered(footerWidth, footerWidth / (312f / 50f), width / 2f, height * 0.095f)
        )
    }

    val panel = UiBounds(width * 0.07f, height * 0.035f, width * 0.86f, height * 0.92f)
    val headerWidth = min(width * 0.46f, panel.width * 0.55f)
    val iconSize = min(width * 0.38f, height * 0.18f)
    val titleWidth = panel.width * 0.70f
    val titleHeight = titleWidth / (382f / 48f)
    val title = centered(titleWidth, titleHeight, width / 2f, height * 0.615f)
    val laurelWidth = panel.width * 0.08f
    val laurelGap = width * 0.015f
    val versionWidth = width * 0.20f
    val poweredWidth = width * 0.40f
    val descriptionHeight = height * 0.145f
    val descriptionTop = height * 0.507f
    val description = UiBounds(
        (width - panel.width * 0.88f) / 2f,
        descriptionTop - descriptionHeight,
        panel.width * 0.88f,
        descriptionHeight
    )
    val actionWidth = panel.width * 0.84f
    val compactLayout = height < 700f
    val actionHeight = max(MIN_UI_TOUCH_TARGET, height * 0.06f)
    val actionGap = if (compactLayout) {
        max(4f, height * 0.012f)
    } else {
        max(10f, height * 0.018f)
    }
    val actionBottom = height * if (compactLayout) 0.10f else 0.14f
    val footerWidth = panel.width * 0.84f
    val backSize = min(width * 0.115f, 54f).coerceAtLeast(MIN_UI_TOUCH_TARGET)
    return AboutScreenLayout(
        landscape = false,
        panel = panel,
        header = centered(headerWidth, headerWidth / (205f / 84f), width / 2f, height * 0.93f),
        backButton = UiBounds(
            width * 0.045f,
            height - backSize - 12f,
            backSize,
            backSize
        ),
        checkers = listOf(
            centered(panel.width * 0.14f, panel.width * 0.14f / (88f / 29f), panel.left + panel.width * 0.16f, height * 0.87f),
            centered(panel.width * 0.14f, panel.width * 0.14f / (88f / 29f), panel.right - panel.width * 0.16f, height * 0.87f)
        ),
        gameIcon = centered(iconSize, iconSize * 1.25f, width / 2f, height * 0.75875f),
        gameTitle = title,
        laurels = listOf(
            centered(laurelWidth, height * 0.075f, title.left - laurelWidth / 2f - laurelGap, height * 0.615f),
            centered(laurelWidth, height * 0.075f, title.right + laurelWidth / 2f + laurelGap, height * 0.615f)
        ),
        versionTag = centered(versionWidth, versionWidth / (115f / 40f), width / 2f, height * 0.575f),
        poweredBy = centered(poweredWidth, poweredWidth / (202f / 40f), width / 2f, height * 0.535f),
        dividers = listOf(
            centered(width * 0.10f, width * 0.10f / (77f / 18f), width * 0.18f, height * 0.535f),
            centered(width * 0.10f, width * 0.10f / (77f / 18f), width * 0.82f, height * 0.535f)
        ),
        descriptionPanel = description,
        descriptionText = centered(
            panel.width * 0.82f,
            panel.width * 0.82f / (336f / 66f),
            width / 2f,
            description.bottom + description.height * 0.57f
        ),
        actions = (0..2).map { index ->
            val rowFromBottom = 2 - index
            UiBounds(
                panel.left + panel.width * 0.08f,
                actionBottom + rowFromBottom * (actionHeight + actionGap),
                actionWidth,
                actionHeight
            )
        },
        footer = centered(
            footerWidth,
            footerWidth / (312f / 50f),
            width / 2f,
            height * if (compactLayout) 0.075f else 0.09f
        )
    )
}

class AboutScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    uiSettings: UiSettingsRepository,
    private val actionHandler: AboutActionHandler,
    private val onBack: () -> Unit
) : UiGameScreen(textures, environmentTextures, uiSettings = uiSettings) {
    private var feedback: String? = null
    private var animationElapsed = 0f
    private val headerPulseTint = Color.WHITE.cpy()

    private val layout: AboutScreenLayout
        get() = aboutScreenLayout(ui.viewport.worldWidth, ui.viewport.worldHeight)

    private val panel: UiBounds
        get() = layout.panel

    private val backButton: UiBounds
        get() = layout.backButton

    private val actionButtons: List<UiBounds>
        get() = layout.actions

    private val actionDefinitions = listOf(
        Triple(AboutAction.RATE, "RATE US", UiAboutActionGlyph.RATING),
        Triple(AboutAction.SHARE, "SHARE GAME", UiAboutActionGlyph.SHARE),
        Triple(AboutAction.CONTACT, "CONTACT US", UiAboutActionGlyph.CONTACT)
    )

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            (listOf(backButton) + actionButtons)
                .firstOrNull { buttonContains(it, point.x, point.y) }
                ?.let { pressButton(pointer, it, point.x, point.y) }
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            return buttonPressState.drag(pointer, point.x, point.y)
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val released = releaseButton(pointer, point.x, point.y)
            if (released != null) uiSettings.vibrateIfEnabled()
            when {
                released == backButton -> onBack()
                released != null && released in actionButtons -> launchAction(actionButtons.indexOf(released))
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onBack)
    }

    private fun launchAction(index: Int) {
        val (action) = actionDefinitions[index]
        feedback = null
        actionHandler.launch(action) {
            val message = when (action) {
                AboutAction.RATE -> "Google Play and browser are unavailable."
                AboutAction.SHARE -> "No app is available to share."
                AboutAction.CONTACT -> "Contact method is unavailable."
            }
            Gdx.app.postRunnable { feedback = message }
        }
    }

    override fun render(delta: Float) {
        animationElapsed = (animationElapsed + delta.coerceIn(0f, 0.1f)) % ABOUT_LIGHT_CYCLE
        val pulse = 0.5f + 0.5f * sin(animationElapsed * ABOUT_TWO_PI / ABOUT_LIGHT_CYCLE)
        val screen = layout
        ui.begin(backdrop = UiBackdrop.CITY)
        check(ui.drawCoverSpriteIfLoaded(ABOUT_BACKGROUND_ASSET)) {
            "Missing About screen background."
        }
        ui.drawDimOverlay(0.025f + pulse * 0.025f)
        ui.drawSprite(ABOUT_PANEL_ASSET, screen.panel)
        screen.checkers.forEachIndexed { index, bounds ->
            ui.drawFittedSpriteExact(CHECKER_ASSETS[index], bounds)
        }
        ui.drawFittedSpriteExact(ABOUT_HEADER_ASSET, screen.header)
        headerPulseTint.a = 0.025f + pulse * 0.065f
        ui.drawTintedSprite(ABOUT_HEADER_ASSET, screen.header, headerPulseTint)
        ui.drawFittedSpriteExact(ABOUT_BACK_ASSET, screen.backButton, pressed = buttonPressed(backButton))
        ui.drawSprite(ABOUT_GAME_ICON_ASSET, screen.gameIcon)
        ui.drawFittedSpriteExact(ABOUT_GAME_TITLE_ASSET, screen.gameTitle)
        screen.laurels.forEachIndexed { index, bounds ->
            ui.drawFittedSpriteExact(LAUREL_ASSETS[index], bounds)
        }
        ui.drawFittedSpriteExact(ABOUT_VERSION_ASSET, screen.versionTag)
        ui.drawFittedSpriteExact(ABOUT_POWERED_BY_ASSET, screen.poweredBy)
        screen.dividers.forEachIndexed { index, bounds ->
            ui.drawFittedSpriteExact(DIVIDER_ASSETS[index], bounds)
        }
        ui.drawSprite(ABOUT_DESCRIPTION_PANEL_ASSET, screen.descriptionPanel)
        ui.drawFittedSpriteExact(ABOUT_DESCRIPTION_TEXT_ASSET, screen.descriptionText)
        ui.drawFittedSpriteExact(ABOUT_FOOTER_ASSET, screen.footer)
        val actions = actionButtons
        actions.forEachIndexed { index, bounds ->
            ui.drawFittedSpriteExact(
                ACTION_ASSETS[index],
                bounds,
                pressed = buttonPressed(bounds)
            )
        }
        feedback?.let {
            ui.drawText(
                it,
                ui.viewport.worldWidth / 2f,
                screen.descriptionPanel.bottom + screen.descriptionPanel.height * 0.15f,
                FEEDBACK_GOLD,
                0.62f,
                panel.width * 0.84f,
                maxHeight = 28f
            )
        }
        ui.finishFrame(delta)
    }

    private companion object {
        const val ABOUT_LIGHT_CYCLE = 6.5f
        const val ABOUT_TWO_PI = 6.2831855f
        const val ABOUT_BACKGROUND_ASSET = "ui/about/about-background.png"
        const val ABOUT_PANEL_ASSET = "ui/about/about-panel.png"
        const val ABOUT_HEADER_ASSET = "ui/about/about-header.png"
        const val ABOUT_BACK_ASSET = "ui/about/about-back-button.png"
        const val ABOUT_GAME_ICON_ASSET = "ui/brand/game-icon.png"
        const val ABOUT_GAME_TITLE_ASSET = "ui/about/about-game-title.png"
        const val ABOUT_VERSION_ASSET = "ui/about/about-version-tag.png"
        const val ABOUT_POWERED_BY_ASSET = "ui/about/about-powered-by.png"
        const val ABOUT_DESCRIPTION_PANEL_ASSET = "ui/about/about-description-panel.png"
        const val ABOUT_DESCRIPTION_TEXT_ASSET = "ui/about/about-description-text.png"
        const val ABOUT_FOOTER_ASSET = "ui/about/about-footer-decoration.png"
        val FEEDBACK_GOLD = Color.valueOf("FFE38A")
        val CHECKER_ASSETS = listOf(
            "ui/about/about-checker-left.png",
            "ui/about/about-checker-right.png"
        )
        val LAUREL_ASSETS = listOf(
            "ui/about/about-laurel-left.png",
            "ui/about/about-laurel-right.png"
        )
        val DIVIDER_ASSETS = listOf(
            "ui/about/about-divider-left.png",
            "ui/about/about-divider-right.png"
        )
        val ACTION_ASSETS = listOf(
            "ui/about/about-rate-button.png",
            "ui/about/about-share-button.png",
            "ui/about/about-contact-button.png"
        )
    }
}
