package com.traffic.escape.compat.data

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences

interface LevelProgressStore {
    fun stars(levelId: String): Int
    fun saveStars(levelId: String, stars: Int)
    fun bestTimeMillis(levelId: String): Long
    fun saveBestTimeMillis(levelId: String, timeMillis: Long)
    fun bestMoves(levelId: String): Int
    fun saveBestMoves(levelId: String, moves: Int)
    fun currentLevelId(): String?
    fun saveCurrentLevelId(levelId: String)
    fun coinBalance(): Int
    fun saveCoinBalance(balance: Int)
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

    override fun bestTimeMillis(levelId: String): Long =
        preferences.getLong(bestTimeKey(levelId), 0L).coerceAtLeast(0L)

    override fun saveBestTimeMillis(levelId: String, timeMillis: Long) {
        require(timeMillis > 0L)
        preferences.putLong(bestTimeKey(levelId), timeMillis)
        preferences.flush()
    }

    override fun bestMoves(levelId: String): Int =
        preferences.getInteger(bestMovesKey(levelId), 0).coerceAtLeast(0)

    override fun saveBestMoves(levelId: String, moves: Int) {
        require(moves > 0)
        preferences.putInteger(bestMovesKey(levelId), moves)
        preferences.flush()
    }

    override fun currentLevelId(): String? =
        preferences.getString(CURRENT_LEVEL_KEY).takeIf(String::isNotBlank)

    override fun saveCurrentLevelId(levelId: String) {
        require(levelId.isNotBlank())
        preferences.putString(CURRENT_LEVEL_KEY, levelId)
        preferences.flush()
    }

    override fun coinBalance(): Int =
        preferences.getInteger(COIN_BALANCE_KEY, 0).coerceAtLeast(0)

    override fun saveCoinBalance(balance: Int) {
        require(balance >= 0)
        preferences.putInteger(COIN_BALANCE_KEY, balance)
        preferences.flush()
    }

    private fun starsKey(levelId: String) = "stars.$levelId"
    private fun bestTimeKey(levelId: String) = "best-time.$levelId"
    private fun bestMovesKey(levelId: String) = "best-moves.$levelId"

    private companion object {
        const val PREFERENCES_NAME = "gridshift-progress"
        const val CURRENT_LEVEL_KEY = "current-level"
        const val COIN_BALANCE_KEY = "coins"
        const val MAX_STARS = 3
    }
}

class LevelProgressRepository(private val store: LevelProgressStore) {
    fun stars(levelId: String): Int = store.stars(levelId).coerceIn(0, MAX_STARS)
    fun bestTimeMillis(levelId: String): Long = store.bestTimeMillis(levelId)
    fun bestMoves(levelId: String): Int = store.bestMoves(levelId).coerceAtLeast(0)

    fun coinBalance(): Int = store.coinBalance().coerceAtLeast(0)

    fun addCoins(amount: Int): Int {
        require(amount > 0) { "A coin reward must be positive." }
        val updatedBalance = Math.addExact(coinBalance(), amount)
        store.saveCoinBalance(updatedBalance)
        return updatedBalance
    }

    fun recordCompletion(levelId: String, stars: Int) {
        require(levelId.isNotBlank())
        require(stars in 1..MAX_STARS)
        store.saveStars(levelId, maxOf(stars, store.stars(levelId)))
    }

    fun recordBestTime(levelId: String, timeMillis: Long): Long {
        require(levelId.isNotBlank())
        require(timeMillis > 0L)
        val previous = store.bestTimeMillis(levelId)
        val best = if (previous == 0L) timeMillis else minOf(previous, timeMillis)
        store.saveBestTimeMillis(levelId, best)
        return best
    }

    fun recordBestMoves(levelId: String, moves: Int): Int {
        require(levelId.isNotBlank())
        require(moves > 0)
        val previous = store.bestMoves(levelId)
        val best = if (previous <= 0) moves else minOf(previous, moves)
        store.saveBestMoves(levelId, best)
        return best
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
