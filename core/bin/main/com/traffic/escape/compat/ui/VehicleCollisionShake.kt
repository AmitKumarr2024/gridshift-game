package com.traffic.escape.compat.ui

import kotlin.math.PI
import kotlin.math.sin

class VehicleCollisionShake {
    private var elapsedSeconds = DURATION_SECONDS

    var vehicleId: String? = null
        private set

    val isActive: Boolean
        get() = vehicleId != null

    fun start(vehicleId: String) {
        require(vehicleId.isNotBlank())
        this.vehicleId = vehicleId
        elapsedSeconds = 0f
    }

    fun advance(deltaSeconds: Float) {
        require(deltaSeconds >= 0f)
        if (!isActive) return
        elapsedSeconds = (elapsedSeconds + deltaSeconds).coerceAtMost(DURATION_SECONDS)
        if (elapsedSeconds >= DURATION_SECONDS) vehicleId = null
    }

    fun horizontalOffsetFor(vehicleId: String, cellSize: Float): Float {
        require(cellSize > 0f)
        if (this.vehicleId != vehicleId) return 0f
        val progress = elapsedSeconds / DURATION_SECONDS
        val oscillation = sin(progress * PI.toFloat() * 2f * OSCILLATIONS)
        return oscillation * cellSize * AMPLITUDE_CELLS * (1f - progress)
    }

    fun reset() {
        vehicleId = null
        elapsedSeconds = DURATION_SECONDS
    }

    private companion object {
        const val DURATION_SECONDS = 0.28f
        const val AMPLITUDE_CELLS = 0.06f
        const val OSCILLATIONS = 3f
    }
}
