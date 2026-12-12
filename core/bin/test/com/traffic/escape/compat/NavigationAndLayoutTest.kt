package com.traffic.escape.compat

import com.badlogic.gdx.Preferences
import com.traffic.escape.compat.data.PreferencesLevelProgressStore
import com.traffic.escape.compat.data.LevelProgressRepository
import com.traffic.escape.compat.data.LevelProgressStore
import com.traffic.escape.compat.screens.levelSelectionScrollOffset
import com.traffic.escape.compat.screens.ScreenNavigation
import com.traffic.escape.compat.screens.ScreenRoute
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameControlsLayout
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NavigationAndLayoutTest {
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

        assertEquals(2, progress.stars("level-1"))
        assertEquals(24_000L, progress.bestTimeMillis("level-1"))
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

        assertEquals(20, initialProgress.coinBalance())
        assertEquals(30, initialProgress.addCoins(10))
        initialProgress.selectLevel("level-1")

        val restartedProgress = LevelProgressRepository(PreferencesLevelProgressStore(preferences))

        assertEquals(30, restartedProgress.coinBalance())
        assertEquals(30, preferences.getInteger("coins", 0))
    }

    @Test
    fun `coin balance defaults to zero without granting coins`() {
        val progress = LevelProgressRepository(PreferencesLevelProgressStore(MemoryPreferences()))

        assertEquals(0, progress.coinBalance())
    }

    @Test
    fun `fixed camera keeps board cells directly touchable in portrait and landscape`() {
        listOf(320f to 720f, 400f to 800f, 800f to 400f, 1280f to 720f).forEach { (width, height) ->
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
    fun `fixed camera keeps the board and city sidewalk inside portrait and landscape screens`() {
        listOf(320f to 720f, 400f to 800f, 800f to 400f, 1280f to 720f).forEach { (width, height) ->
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
        listOf(360f to 800f, 800f to 400f).forEach { (width, height) ->
            val layout = GameLayout.create(width, height, BoardSize(12, 8))
            val controls = GameControlsLayout.create(width, height)
            val gameplayControls = listOf(
                controls.pause,
                controls.undo,
                controls.hint,
                com.traffic.escape.compat.ui.UiBounds(
                    layout.restartLeft,
                    layout.restartBottom,
                    layout.restartWidth,
                    layout.restartHeight
                )
            )
            gameplayControls.forEach { bounds ->
                assertTrue(bounds.left >= 0f && bounds.bottom >= 0f)
                assertTrue(bounds.right <= width && bounds.top <= height)
            }
            val retry = GameUiLayout.create(layout, density = 1f).retryAction
            assertTrue(retry.left >= 0f && retry.bottom >= 0f)
            assertTrue(retry.right <= width && retry.top <= height)
            assertTrue(controls.undo.right < controls.hint.left)
            assertTrue(controls.hint.right < layout.restartLeft)
        }
    }

    @Test
    fun `level grid swipes scroll in the finger direction and clamp to content`() {
        assertEquals(120f, levelSelectionScrollOffset(0f, 200f, 320f, 500f))
        assertEquals(0f, levelSelectionScrollOffset(100f, 320f, 220f, 500f))
        assertEquals(500f, levelSelectionScrollOffset(450f, 200f, 400f, 500f))
    }

    private class MemoryLevelProgressStore : LevelProgressStore {
        private val savedStars = mutableMapOf<String, Int>()
        private val savedBestTimes = mutableMapOf<String, Long>()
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
