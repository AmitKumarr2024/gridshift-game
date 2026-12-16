package com.traffic.escape.compat.ui

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class VehicleCollisionShake {
    private var elapsedSeconds = DURATION_SECONDS
    private var struckVehicleId: String? = null
    private var normalX = 1f
    private var normalY = 0f

    var vehicleId: String? = null
        private set

    val isActive: Boolean
        get() = vehicleId != null

    fun start(vehicleId: String) {
        require(vehicleId.isNotBlank())
        this.vehicleId = vehicleId
        struckVehicleId = null
        normalX = 1f
        normalY = 0f
        elapsedSeconds = 0f
    }

    fun startImpact(
        movingVehicleId: String,
        struckVehicleId: String?,
        normalX: Float,
        normalY: Float
    ) {
        require(movingVehicleId.isNotBlank())
        require(struckVehicleId == null || struckVehicleId.isNotBlank())
        require(normalX.isFinite() && normalY.isFinite() && (normalX != 0f || normalY != 0f))
        this.vehicleId = movingVehicleId
        this.struckVehicleId = struckVehicleId
        this.normalX = normalX
        this.normalY = normalY
        elapsedSeconds = 0f
    }

    fun advance(deltaSeconds: Float) {
        require(deltaSeconds >= 0f)
        if (!isActive) return
        elapsedSeconds = (elapsedSeconds + deltaSeconds).coerceAtMost(DURATION_SECONDS)
        if (elapsedSeconds >= DURATION_SECONDS) {
            vehicleId = null
            struckVehicleId = null
        }
    }

    fun horizontalOffsetFor(vehicleId: String, cellSize: Float): Float {
        return offsetFor(vehicleId, cellSize, normalX)
    }

    fun verticalOffsetFor(vehicleId: String, cellSize: Float): Float {
        return offsetFor(vehicleId, cellSize, normalY)
    }

    private fun offsetFor(vehicleId: String, cellSize: Float, normal: Float): Float {
        require(cellSize > 0f)
        val direction = when (vehicleId) {
            this.vehicleId -> 1f
            struckVehicleId -> -1f
            else -> return 0f
        }
        val progress = elapsedSeconds / DURATION_SECONDS
        val oscillation = sin(progress * PI.toFloat() * 2f * OSCILLATIONS)
        return oscillation * exp(-DAMPING * progress) * cellSize * AMPLITUDE_CELLS * normal * direction
    }

    fun reset() {
        vehicleId = null
        struckVehicleId = null
        elapsedSeconds = DURATION_SECONDS
    }

    fun clearVehicle(vehicleId: String) {
        when (vehicleId) {
            this.vehicleId -> reset()
            struckVehicleId -> struckVehicleId = null
        }
    }

    private companion object {
        const val DURATION_SECONDS = 0.28f
        const val AMPLITUDE_CELLS = 0.06f
        const val OSCILLATIONS = 3f
        const val DAMPING = 2.4f
    }
}
