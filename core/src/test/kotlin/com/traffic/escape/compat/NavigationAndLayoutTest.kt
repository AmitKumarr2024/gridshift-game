package com.traffic.escape.compat

import com.badlogic.gdx.Preferences
import com.traffic.escape.compat.data.PreferencesLevelProgressStore
import com.traffic.escape.compat.data.LevelProgressRepository
import com.traffic.escape.compat.data.LevelProgressStore
import com.traffic.escape.compat.screens.LEVELS_PER_PAGE
import com.traffic.escape.compat.screens.LEVEL_SELECTION_COLUMNS
import com.traffic.escape.compat.screens.LEVEL_SELECTION_ROWS
import com.traffic.escape.compat.screens.levelSelectionDisplayedLevelCount
import com.traffic.escape.compat.screens.levelSelectionPageAfter
import com.traffic.escape.compat.screens.levelSelectionPageCount
import com.traffic.escape.compat.screens.levelSelectionPageStart
import com.traffic.escape.compat.screens.SETTINGS_ROW_COUNT
import com.traffic.escape.compat.screens.settingsAudioSliderBounds
import com.traffic.escape.compat.screens.settingsPanelBounds
import com.traffic.escape.compat.screens.settingsRowBounds
import com.traffic.escape.compat.screens.settingsToggleBounds
import com.traffic.escape.compat.screens.ScreenNavigation
import com.traffic.escape.compat.screens.ScreenRoute
import com.traffic.escape.compat.screens.aboutScreenLayout
import com.traffic.escape.compat.screens.dispatchBackAction
import com.traffic.escape.compat.screens.homeScreenLayout
import com.traffic.escape.compat.screens.homeProgressSummary
import com.traffic.escape.compat.screens.HomeProgressSummary
import com.traffic.escape.compat.screens.pauseScreenLayout
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.settings.PreferencesUiSettingsStore
import com.traffic.escape.compat.settings.UiSettings
import com.traffic.escape.compat.settings.UiSettingsRepository
import com.traffic.escape.compat.screens.AboutScreenLayout
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameControlsLayout
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import com.traffic.escape.compat.ui.UiBounds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NavigationAndLayoutTest {
    @Test
    fun `Android back and escape dispatch the supplied screen action`() {
        var actions = 0
        val back: () -> Unit = { actions++; Unit }

        assertFalse(dispatchBackAction(7, 4, 27, back))
        assertTrue(dispatchBackAction(4, 4, 27, back))
        assertTrue(dispatchBackAction(27, 4, 27, back))
        assertEquals(2, actions)
    }

    @Test
    fun `navigation stack returns to the previous route and can reset home`() {
        val navigation = ScreenNavigation()
        navigation.navigate(ScreenRoute.LEVELS)
        navigation.navigate(ScreenRoute.GAMEPLAY)
        navigation.navigate(ScreenRoute.PAUSE)

        assertEquals(ScreenRoute.PAUSE, navigation.current)
        assertTrue(navigation.isGameplayPaused)
        assertEquals(ScreenRoute.GAMEPLAY, navigation.back())
        assertFalse(navigation.isGameplayPaused)
        navigation.navigate(ScreenRoute.PAUSE)
        navigation.navigate(ScreenRoute.SETTINGS)
        assertTrue(navigation.isGameplayPaused)
        navigation.goHome()
        assertEquals(ScreenRoute.HOME, navigation.current)
        assertEquals(ScreenRoute.HOME, navigation.back())
        assertEquals(null, navigation.previous)
    }

    @Test
    fun `cancelled level loading returns to the tutorial screen`() {
        val navigation = ScreenNavigation()
        navigation.navigate(ScreenRoute.TUTORIAL)
        navigation.navigate(ScreenRoute.LOADING)

        assertEquals(ScreenRoute.TUTORIAL, navigation.back())
        assertEquals(ScreenRoute.HOME, navigation.back())
    }

    @Test
    fun `about screen returns to settings`() {
        val navigation = ScreenNavigation()
        navigation.navigate(ScreenRoute.GAMEPLAY)
        navigation.navigate(ScreenRoute.PAUSE)
        navigation.navigate(ScreenRoute.SETTINGS)
        navigation.navigate(ScreenRoute.ABOUT)

        assertTrue(navigation.isGameplayPaused)
        assertEquals(ScreenRoute.SETTINGS, navigation.back())
        assertTrue(navigation.isGameplayPaused)
    }

    @Test
    fun `about layout keeps portrait controls and content inside the screen`() {
        listOf(360f to 800f, 320f to 568f).forEach { (width, height) ->
            val layout = aboutScreenLayout(width, height)

            assertAboutLayoutFits(layout, width, height)
            assertTrue(layout.gameIcon.bottom > layout.gameTitle.top)
            assertTrue(layout.gameTitle.bottom > layout.versionTag.top)
            assertTrue(layout.versionTag.bottom > layout.poweredBy.top)
            assertTrue(layout.poweredBy.bottom > layout.descriptionPanel.top)
            assertTrue(layout.descriptionPanel.bottom > layout.actions.first().top)
            assertTrue(layout.actions[0].bottom > layout.actions[1].top)
            assertTrue(layout.actions[1].bottom > layout.actions[2].top)
            assertTrue(layout.actions.all { it.left >= layout.panel.left && it.right <= layout.panel.right })
        }
    }

    @Test
    fun `pause portrait layout keeps the existing vertical actions`() {
        val layout = pauseScreenLayout(360f, 800f)

        assertEquals(4, layout.buttons.size)
        assertTrue(layout.buttons.all { it.left == layout.buttons.first().left })
        assertTrue((0 until layout.buttons.lastIndex).all {
            layout.buttons[it].bottom > layout.buttons[it + 1].top
        })
    }

    @Test
    fun `back routing preserves gameplay through pause settings and duplicate routes`() {
        val navigation = ScreenNavigation()
        navigation.navigate(ScreenRoute.LEVELS)
        navigation.navigate(ScreenRoute.GAMEPLAY)
        navigation.navigate(ScreenRoute.PAUSE)
        navigation.navigate(ScreenRoute.PAUSE)

        assertEquals(ScreenRoute.GAMEPLAY, navigation.previous)
        navigation.navigate(ScreenRoute.SETTINGS)
        assertTrue(navigation.isGameplayPaused)
        assertEquals(ScreenRoute.PAUSE, navigation.back())
        assertTrue(navigation.isGameplayPaused)
        assertEquals(ScreenRoute.GAMEPLAY, navigation.back())
        assertFalse(navigation.isGameplayPaused)
        assertEquals(ScreenRoute.LEVELS, navigation.back())
        assertEquals(ScreenRoute.HOME, navigation.back())
        assertEquals(ScreenRoute.HOME, navigation.back())
    }

    @Test
    fun `level completion preserves best stars and unlocks the following available level`() {
        val store = MemoryLevelProgressStore()
        val progress = LevelProgressRepository(store)

        assertTrue(progress.isUnlocked(listOf("level-1", "level-2"), 0))
        assertFalse(progress.isUnlocked(listOf("level-1", "level-2"), 1))
        progress.recordCompletion("level-1", 2)
        progress.recordCompletion("level-1", 1)
        assertEquals(24_000L, progress.recordBestTime("level-1", 24_000L))
        assertEquals(24_000L, progress.recordBestTime("level-1", 31_000L))
        assertEquals(6, progress.recordBestMoves("level-1", 6))
        assertEquals(4, progress.recordBestMoves("level-1", 4))
        assertEquals(4, progress.recordBestMoves("level-1", 8))

        assertEquals(2, progress.stars("level-1"))
        assertEquals(24_000L, progress.bestTimeMillis("level-1"))
        assertEquals(4, progress.bestMoves("level-1"))
        assertTrue(progress.isUnlocked(listOf("level-1", "level-2"), 1))
        assertEquals(3, LevelProgressRepository.starsForMoves(4, 4))
        assertEquals(2, LevelProgressRepository.starsForMoves(6, 4))
        assertEquals(1, LevelProgressRepository.starsForMoves(7, 4))
    }

    @Test
    fun `saved coin balance survives level selection and repository recreation`() {
        val preferences = MemoryPreferences()
        preferences.putInteger("coins", 20)
        val initialProgress = LevelProgressRepository(PreferencesLevelProgressStore(preferences))
        initialProgress.recordCompletion("level-1", 2)
        initialProgress.recordBestTime("level-1", 24_000L)
        initialProgress.recordBestMoves("level-1", 7)

        assertEquals(20, initialProgress.coinBalance())
        assertEquals(30, initialProgress.addCoins(10))
        initialProgress.selectLevel("level-1")

        val restartedProgress = LevelProgressRepository(PreferencesLevelProgressStore(preferences))

        assertEquals(30, restartedProgress.coinBalance())
        assertEquals(2, restartedProgress.stars("level-1"))
        assertEquals(24_000L, restartedProgress.bestTimeMillis("level-1"))
        assertEquals(7, restartedProgress.bestMoves("level-1"))
        assertTrue(restartedProgress.isUnlocked(listOf("level-1", "level-2"), 1))
        assertEquals("level-1", preferences.getString("current-level"))
        assertEquals(30, preferences.getInteger("coins", 0))
    }

    @Test
    fun `coin balance defaults to zero without granting coins`() {
        val progress = LevelProgressRepository(PreferencesLevelProgressStore(MemoryPreferences()))

        assertEquals(0, progress.coinBalance())
    }

    @Test
    fun `home progress summary reflects completed levels and their saved stars`() {
        val progress = LevelProgressRepository(MemoryLevelProgressStore())
        val levelIds = listOf("level-1", "level-2", "level-3")

        assertEquals(HomeProgressSummary(null, 0, 9), homeProgressSummary(levelIds, progress))

        progress.recordCompletion("level-1", 2)
        progress.recordCompletion("level-3", 1)

        assertEquals(HomeProgressSummary(3, 3, 9), homeProgressSummary(levelIds, progress))
    }

    @Test
    fun `ui settings persist scale vibration and tutorial state`() {
        val preferences = MemoryPreferences()
        val repository = UiSettingsRepository(PreferencesUiSettingsStore(preferences))

        assertEquals(UiSettings(), repository.settings)
        repository.setVibrationEnabled(true)
        repository.setUiScale(1.15f)
        repository.markTutorialSeen()

        assertEquals(
            UiSettings(true, 1.15f, tutorialSeen = true),
            PreferencesUiSettingsStore(preferences).load()
        )
    }

    @Test
    fun `ui scale is clamped to supported bounds`() {
        val repository = UiSettingsRepository(PreferencesUiSettingsStore(MemoryPreferences()))

        repository.setUiScale(5f)
        assertEquals(UiSettings.MAX_UI_SCALE, repository.settings.uiScale)
        repository.setUiScale(0f)
        assertEquals(UiSettings.MIN_UI_SCALE, repository.settings.uiScale)
    }

    @Test
    fun `settings controls fit without overlap in portrait layouts`() {
        listOf(
            320f to 400f,
            320f to 568f,
            360f to 800f,
            400f to 800f,
            720f to 1600f
        )
            .forEach { (width, height) ->
                val panel = settingsPanelBounds(width, height)
                val rows = (0 until SETTINGS_ROW_COUNT).map { settingsRowBounds(it, width, height) }
                val sliders = (0..1).map { settingsAudioSliderBounds(it, width, height) }
                val toggles = (0..2).map { settingsToggleBounds(it, width, height) }
                assertTrue(rows.all {
                    it.left >= panel.left && it.right <= panel.right &&
                        it.bottom >= panel.bottom && it.top <= panel.top
                }, "Settings rows exceed the panel at ${width}x$height: $rows")
                rows.indices.forEach { first ->
                    (first + 1 until rows.size).forEach { second ->
                        val a = rows[first]
                        val b = rows[second]
                        assertTrue(
                            a.right <= b.left || b.right <= a.left || a.top <= b.bottom || b.top <= a.bottom,
                            "Settings rows $first and $second overlap at ${width}x$height."
                        )
                    }
                }
                assertTrue(sliders.indices.all {
                    sliders[it].left >= rows[it].left && sliders[it].right < toggles[it].left &&
                        sliders[it].top <= rows[it].top && sliders[it].bottom >= rows[it].bottom
                }, "Audio sliders do not fit their rows at ${width}x$height.")
                assertTrue(toggles.indices.all {
                    toggles[it].left >= rows[it].left && toggles[it].right <= rows[it].right &&
                        toggles[it].bottom >= rows[it].bottom && toggles[it].top <= rows[it].top
                }, "Settings toggles do not fit their rows at ${width}x$height.")
            }
    }

    @Test
    fun `home elements fit without overlap in portrait layouts`() {
            listOf(320f to 568f, 360f to 800f, 400f to 800f, 720f to 1600f)
                .forEach { (width, height) ->
                    val layout = homeScreenLayout(width, height)
                    val elements = listOf(
                        layout.brand,
                        layout.stats,
                        layout.play,
                        layout.levels,
                        layout.tutorial,
                        layout.info,
                        layout.settings,
                        layout.about,
                        layout.rate,
                        layout.exit
                    )
                    assertTrue(elements.all {
                        it.left >= 0f && it.bottom >= 0f && it.right <= width && it.top <= height
                    }, "Home elements exceed the viewport at ${width}x$height: $elements")
                    val interactiveElements = elements.drop(1)
                    interactiveElements.indices.forEach { first ->
                        (first + 1 until interactiveElements.size).forEach { second ->
                            val a = interactiveElements[first]
                            val b = interactiveElements[second]
                            assertTrue(
                                a.right <= b.left || b.right <= a.left || a.top <= b.bottom || b.top <= a.bottom,
                                "Home controls $first and $second overlap at ${width}x$height."
                            )
                        }
                    }
                    listOf(
                        layout.stats,
                        layout.play,
                        layout.levels,
                        layout.tutorial,
                        layout.about,
                        layout.rate,
                        layout.exit
                    ).forEach { element ->
                        assertTrue(
                            layout.brand.right <= element.left || element.right <= layout.brand.left ||
                                layout.brand.top <= element.bottom || element.top <= layout.brand.bottom,
                            "Home brand overlaps a content element at ${width}x$height."
                        )
                    }
                }
    }

    @Test
    fun `fixed camera keeps board cells directly touchable in portrait`() {
        listOf(320f to 720f, 400f to 800f, 720f to 1600f).forEach { (width, height) ->
            val layout = GameLayout.create(width, height, BoardSize(12, 8))
            val cell = Position(5, 3)
            val center = layout.cellCenter(cell)
            val screenY = height - center.y
            val worldY = height - screenY

            assertEquals(cell, layout.boardPositionAt(center.x, center.y))
            assertEquals(cell, layout.boardPositionAt(center.x, worldY))
            assertTrue(layout.boardLeft >= 0f && layout.boardRight <= width)
            assertTrue(layout.boardBottom >= 0f && layout.boardTop <= height)
        }
    }

    @Test
    fun `fixed camera keeps the board and city sidewalk inside portrait screens`() {
        listOf(320f to 720f, 400f to 800f, 720f to 1600f).forEach { (width, height) ->
            val layout = GameLayout.create(width, height, BoardSize(12, 8))
            val sidewalk = RoadEnvironmentLayout.cityBounds(layout).sidewalk
            assertTrue(
                sidewalk.left >= 0f && sidewalk.right <= width,
                "Sidewalk was clipped by the horizontal viewport at ${width}x$height: $sidewalk"
            )
            assertTrue(
                sidewalk.bottom >= 0f && sidewalk.top <= height,
                "Sidewalk was clipped by the vertical viewport at ${width}x$height: $sidewalk"
            )
        }
    }

    @Test
    fun `undo hint restart and pause controls remain inside the fixed gameplay viewport`() {
        listOf(360f to 800f, 720f to 1600f).forEach { (width, height) ->
            val layout = GameLayout.create(width, height, BoardSize(12, 8))
            val controls = GameControlsLayout.create(width, height)
            val gameplayControls = listOf(
                controls.pause,
                controls.restart,
                controls.undo,
                controls.hint
            )
            gameplayControls.forEach { bounds ->
                assertTrue(bounds.left >= 0f && bounds.bottom >= 0f)
                assertTrue(bounds.right <= width && bounds.top <= height)
            }
            assertTrue(controls.undo.right < controls.hint.left)
            assertTrue(controls.pause.right < controls.restart.left)
            assertTrue(controls.pause.bottom > controls.undo.top)
        }
    }

    @Test
    fun `level selection fills a twenty-card page and provides five locked-placeholder pages`() {
        assertEquals(LEVELS_PER_PAGE, LEVEL_SELECTION_COLUMNS * LEVEL_SELECTION_ROWS)
        assertEquals(5, LEVEL_SELECTION_COLUMNS)
        assertEquals(4, LEVEL_SELECTION_ROWS)
        assertEquals(20, LEVELS_PER_PAGE)
        assertEquals(1, levelSelectionPageCount(0))
        assertEquals(1, levelSelectionPageCount(1))
        assertEquals(5, levelSelectionPageCount(100))
        assertEquals(6, levelSelectionPageCount(101))
        assertEquals(80, levelSelectionPageStart(4))
        assertEquals(100, levelSelectionDisplayedLevelCount(0))
        assertEquals(100, levelSelectionDisplayedLevelCount(1))
        assertEquals(100, levelSelectionDisplayedLevelCount(100))
        assertEquals(101, levelSelectionDisplayedLevelCount(101))
        assertEquals(5, levelSelectionPageCount(levelSelectionDisplayedLevelCount(1)))
    }

    @Test
    fun `level page arrows stay within the available page range`() {
        assertEquals(0, levelSelectionPageAfter(0, 5, -1))
        assertEquals(1, levelSelectionPageAfter(0, 5, 1))
        assertEquals(4, levelSelectionPageAfter(4, 5, 1))
        assertEquals(3, levelSelectionPageAfter(4, 5, -1))
    }

    private fun assertAboutLayoutFits(layout: AboutScreenLayout, width: Float, height: Float) {
        val bounds = listOf(
            layout.panel,
            layout.header,
            layout.backButton,
            layout.gameIcon,
            layout.gameTitle,
            layout.versionTag,
            layout.poweredBy,
            layout.descriptionPanel,
            layout.descriptionText,
            layout.footer
        ) + layout.checkers + layout.laurels + layout.dividers + layout.actions

        bounds.forEach {
            assertTrue(it.left >= 0f && it.bottom >= 0f, "About element starts outside the screen: $it")
            assertTrue(it.right <= width && it.top <= height, "About element ends outside the screen: $it")
        }
    }

    private class MemoryLevelProgressStore : LevelProgressStore {
        private val savedStars = mutableMapOf<String, Int>()
        private val savedBestTimes = mutableMapOf<String, Long>()
        private val savedBestMoves = mutableMapOf<String, Int>()
        private var selectedLevel: String? = null
        private var savedCoins = 0

        override fun stars(levelId: String): Int = savedStars[levelId] ?: 0

        override fun saveStars(levelId: String, stars: Int) {
            savedStars[levelId] = stars
        }

        override fun bestTimeMillis(levelId: String): Long = savedBestTimes[levelId] ?: 0L

        override fun saveBestTimeMillis(levelId: String, timeMillis: Long) {
            savedBestTimes[levelId] = timeMillis
        }

        override fun bestMoves(levelId: String): Int = savedBestMoves[levelId] ?: 0

        override fun saveBestMoves(levelId: String, moves: Int) {
            savedBestMoves[levelId] = moves
        }

        override fun currentLevelId(): String? = selectedLevel

        override fun saveCurrentLevelId(levelId: String) {
            selectedLevel = levelId
        }

        override fun coinBalance(): Int = savedCoins

        override fun saveCoinBalance(balance: Int) {
            savedCoins = balance
        }
    }

    private class MemoryPreferences : Preferences {
        private val values = mutableMapOf<String, Any?>()

        override fun putBoolean(key: String, value: Boolean): Preferences = putValue(key, value)
        override fun putInteger(key: String, value: Int): Preferences = putValue(key, value)
        override fun putLong(key: String, value: Long): Preferences = putValue(key, value)
        override fun putFloat(key: String, value: Float): Preferences = putValue(key, value)
        override fun putString(key: String, value: String): Preferences = putValue(key, value)
        override fun put(values: MutableMap<String, *>): Preferences {
            this.values.putAll(values)
            return this
        }

        override fun getBoolean(key: String): Boolean = getBoolean(key, false)
        override fun getInteger(key: String): Int = getInteger(key, 0)
        override fun getLong(key: String): Long = getLong(key, 0L)
        override fun getFloat(key: String): Float = getFloat(key, 0f)
        override fun getString(key: String): String = getString(key, "")
        override fun getBoolean(key: String, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue
        override fun getInteger(key: String, defValue: Int): Int = values[key] as? Int ?: defValue
        override fun getLong(key: String, defValue: Long): Long = values[key] as? Long ?: defValue
        override fun getFloat(key: String, defValue: Float): Float = values[key] as? Float ?: defValue
        override fun getString(key: String, defValue: String): String = values[key] as? String ?: defValue
        override fun get(): MutableMap<String, *> = values.toMutableMap()
        override fun contains(key: String): Boolean = values.containsKey(key)
        override fun clear() = values.clear()
        override fun remove(key: String) {
            values.remove(key)
        }

        override fun flush() = Unit

        private fun putValue(key: String, value: Any): Preferences {
            values[key] = value
            return this
        }
    }
}
