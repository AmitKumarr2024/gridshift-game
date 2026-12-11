package com.traffic.escape.compat

import com.traffic.escape.compat.data.LevelProgressRepository
import com.traffic.escape.compat.data.LevelProgressStore
import com.traffic.escape.compat.screens.levelSelectionScrollOffset
import com.traffic.escape.compat.screens.ScreenNavigation
import com.traffic.escape.compat.screens.ScreenRoute
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.ui.BoardCameraTransform
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameControlsLayout
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NavigationAndCameraTest {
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

        assertEquals(2, progress.stars("level-1"))
        assertTrue(progress.isUnlocked(listOf("level-1", "level-2"), 1))
        assertEquals(3, LevelProgressRepository.starsForMoves(4, 4))
        assertEquals(2, LevelProgressRepository.starsForMoves(6, 4))
        assertEquals(1, LevelProgressRepository.starsForMoves(7, 4))
    }

    @Test
    fun `camera zoom preserves focal point and reset restores original framing`() {
        val camera = BoardCameraTransform(400f, 300f, 800f, 600f, 800f, 600f)
        val before = camera.worldPointAt(300f, 240f)

        camera.zoomAt(300f, 240f, 1.8f)
        val after = camera.worldPointAt(300f, 240f)
        assertEquals(before.x, after.x, 0.001f)
        assertEquals(before.y, after.y, 0.001f)
        assertTrue(camera.isZoomed)
        val beforePanX = camera.centerX
        val beforePanY = camera.centerY
        camera.panBy(100f, 50f)
        assertTrue(camera.centerX < beforePanX)
        assertTrue(camera.centerY > beforePanY)
        camera.zoomAt(400f, 300f, 100f)
        assertEquals(2.5f, camera.zoom)
        assertTrue(camera.centerX in 300f..500f)
        camera.reset()
        assertEquals(1f, camera.zoom)
        assertFalse(camera.isZoomed)
        assertEquals(400f, camera.centerX, 0.001f)
        assertEquals(300f, camera.centerY, 0.001f)
    }

    @Test
    fun `rectangular board touch cell remains stable at the zoom focal point`() {
        val layout = GameLayout.create(400f, 800f, BoardSize(12, 8))
        val camera = BoardCameraTransform(200f, 400f, 400f, 800f, 400f, 800f)
        val cell = Position(5, 3)
        val center = layout.cellCenter(cell)
        val screenX = center.x
        val screenY = 800f - center.y

        val beforeZoom = camera.worldPointAt(screenX, screenY)
        camera.zoomAt(screenX, screenY, 1.8f)
        val afterZoom = camera.worldPointAt(screenX, screenY)

        assertEquals(beforeZoom.x, afterZoom.x, 0.001f)
        assertEquals(beforeZoom.y, afterZoom.y, 0.001f)
        assertEquals(cell, layout.boardPositionAt(beforeZoom.x, beforeZoom.y))
        assertEquals(cell, layout.boardPositionAt(afterZoom.x, afterZoom.y))
    }

    @Test
    fun `game controls remain within portrait and landscape screens`() {
        listOf(400f to 800f, 800f to 400f).forEach { (width, height) ->
            val layout = GameLayout.create(width, height, BoardSize(12, 8))
            val controls = GameControlsLayout.create(width, height, layout)
            listOf(
                controls.pause,
                controls.undo,
                controls.hint,
                controls.zoomOut,
                controls.zoomIn,
                controls.resetZoom
            ).forEach { bounds ->
                assertTrue(bounds.left >= 0f && bounds.bottom >= 0f)
                assertTrue(bounds.right <= width && bounds.top <= height)
            }
        }
    }

    @Test
    fun `game action buttons stay clear of footpaths with compact camera controls`() {
            listOf(360f to 800f, 800f to 400f).forEach { (width, height) ->
                val layout = GameLayout.create(width, height, BoardSize(12, 8))
                val controls = GameControlsLayout.create(width, height, layout)
                val footpath = RoadEnvironmentLayout.cityBounds(layout).sidewalk
                assertTrue(controls.undo.right < controls.hint.left)
                assertTrue(controls.hint.right < layout.restartLeft)
                assertTrue(controls.zoomIn.bottom > controls.zoomOut.bottom)
                assertTrue(controls.zoomOut.bottom > controls.resetZoom.bottom)
                assertTrue(controls.zoomIn.right < footpath.left)
                assertTrue(controls.zoomIn.width <= 22f)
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
        private var selectedLevel: String? = null

        override fun stars(levelId: String): Int = savedStars[levelId] ?: 0

        override fun saveStars(levelId: String, stars: Int) {
            savedStars[levelId] = stars
        }

        override fun currentLevelId(): String? = selectedLevel

        override fun saveCurrentLevelId(levelId: String) {
            selectedLevel = levelId
        }
    }
}
