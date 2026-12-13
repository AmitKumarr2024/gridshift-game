package com.traffic.escape.compat.ui

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class ElasticObstacleResponse {
    private var elapsedSeconds = DURATION_SECONDS
    private var normalX = 0f
    private var normalY = 0f

    var obstacleId: String? = null
        private set

    fun start(obstacleId: String, normalX: Float, normalY: Float) {
        require(obstacleId.isNotBlank())
        require(normalX.isFinite() && normalY.isFinite() && (normalX != 0f || normalY != 0f))
        this.obstacleId = obstacleId
        this.normalX = normalX
        this.normalY = normalY
        elapsedSeconds = 0f
    }

    fun advance(deltaSeconds: Float) {
        require(deltaSeconds >= 0f && deltaSeconds.isFinite())
        if (obstacleId == null) return
        elapsedSeconds = (elapsedSeconds + deltaSeconds).coerceAtMost(DURATION_SECONDS)
        if (elapsedSeconds >= DURATION_SECONDS) obstacleId = null
    }

    fun horizontalOffsetFor(obstacleId: String, cellSize: Float): Float =
        offsetFor(obstacleId, cellSize, normalX)

    fun verticalOffsetFor(obstacleId: String, cellSize: Float): Float =
        offsetFor(obstacleId, cellSize, normalY)

    fun reset() {
        obstacleId = null
        elapsedSeconds = DURATION_SECONDS
        normalX = 0f
        normalY = 0f
    }

    private fun offsetFor(obstacleId: String, cellSize: Float, normal: Float): Float {
        require(cellSize > 0f)
        if (this.obstacleId != obstacleId) return 0f
        val progress = elapsedSeconds / DURATION_SECONDS
        return sin(progress * PI.toFloat() * 2f * OSCILLATIONS) *
            exp(-DAMPING * progress) * cellSize * AMPLITUDE_CELLS * normal
    }

    private companion object {
        const val DURATION_SECONDS = 0.32f
        const val AMPLITUDE_CELLS = 0.035f
        const val OSCILLATIONS = 2.5f
        const val DAMPING = 2.8f
    }
}
