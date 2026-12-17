package com.traffic.escape.compat.screens

import com.traffic.escape.compat.ui.GameControl

internal sealed interface GameplayInputTarget {
    data class Control(val control: GameControl) : GameplayInputTarget
    data class Vehicle(val vehicleId: String) : GameplayInputTarget
}

internal fun resolveGameplayInputTarget(
    control: GameControl?,
    vehicleId: String?
): GameplayInputTarget? =
    when {
        control != null -> GameplayInputTarget.Control(control)
        vehicleId != null -> GameplayInputTarget.Vehicle(vehicleId)
        else -> null
    }

internal class PointerCapture {
    var activePointerId: Int? = null
        private set

    val isCaptured: Boolean
        get() = activePointerId != null

    fun capture(pointerId: Int): Boolean {
        if (isCaptured) return false
        activePointerId = pointerId
        return true
    }

    fun owns(pointerId: Int): Boolean = activePointerId == pointerId

    fun release(pointerId: Int): Boolean {
        if (!owns(pointerId)) return false
        activePointerId = null
        return true
    }

    fun cancel() {
        activePointerId = null
    }
}
