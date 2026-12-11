package com.traffic.escape.compat.data

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences

interface LevelProgressStore {
    fun stars(levelId: String): Int
    fun saveStars(levelId: String, stars: Int)
    fun currentLevelId(): String?
    fun saveCurrentLevelId(levelId: String)
}

class PreferencesLevelProgressStore(
    private val preferences: Preferences = Gdx.app.getPreferences(PREFERENCES_NAME)
) : LevelProgressStore {
    override fun stars(levelId: String): Int =
        preferences.getInteger(starsKey(levelId), 0).coerceIn(0, MAX_STARS)

    override fun saveStars(levelId: String, stars: Int) {
        require(stars in 0..MAX_STARS)
        preferences.putInteger(starsKey(levelId), stars)
        preferences.flush()
    }

    override fun currentLevelId(): String? =
        preferences.getString(CURRENT_LEVEL_KEY).takeIf(String::isNotBlank)

    override fun saveCurrentLevelId(levelId: String) {
        require(levelId.isNotBlank())
        preferences.putString(CURRENT_LEVEL_KEY, levelId)
        preferences.flush()
    }

    private fun starsKey(levelId: String) = "stars.$levelId"

    private companion object {
        const val PREFERENCES_NAME = "gridshift-progress"
        const val CURRENT_LEVEL_KEY = "current-level"
        const val MAX_STARS = 3
    }
}

class LevelProgressRepository(private val store: LevelProgressStore) {
    fun stars(levelId: String): Int = store.stars(levelId).coerceIn(0, MAX_STARS)

    fun recordCompletion(levelId: String, stars: Int) {
        require(levelId.isNotBlank())
        require(stars in 1..MAX_STARS)
        store.saveStars(levelId, maxOf(stars, store.stars(levelId)))
    }

    fun isUnlocked(levelIds: List<String>, index: Int): Boolean =
        index in levelIds.indices && (index == 0 || stars(levelIds[index - 1]) > 0)

    fun currentLevelId(): String? = store.currentLevelId()

    fun selectLevel(levelId: String) {
        require(levelId.isNotBlank())
        store.saveCurrentLevelId(levelId)
    }

    companion object {
        fun starsForMoves(moves: Int, optimalMoves: Int): Int {
            require(moves > 0) { "A completed level must contain at least one move." }
            require(optimalMoves > 0) { "An optimal solution must contain at least one move." }
            return when {
                moves <= optimalMoves -> 3
                moves <= optimalMoves + 2 -> 2
                else -> 1
            }
        }

        private const val MAX_STARS = 3
    }
}
