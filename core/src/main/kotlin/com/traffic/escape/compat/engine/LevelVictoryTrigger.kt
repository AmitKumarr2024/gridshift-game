package com.traffic.escape.compat.engine

internal class LevelVictoryTrigger {
    var isTriggered: Boolean = false
        private set

    fun tryTrigger(
        levelComplete: Boolean,
        hasActiveDepartures: Boolean,
        gameOver: Boolean
    ): Boolean {
        if (isTriggered || !levelComplete || hasActiveDepartures || gameOver) return false
        isTriggered = true
        return true
    }

    fun reset() {
        isTriggered = false
    }
}
