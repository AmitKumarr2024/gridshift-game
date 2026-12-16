package com.traffic.escape.compat.ui

import com.traffic.escape.compat.dev.DeveloperUiConfigContext
import kotlin.math.max
import kotlin.math.min

enum class GameControl {
    Pause,
    Restart,
    Undo,
    Hint
}

data class GameControlsLayout(
    val pause: UiBounds,
    val restart: UiBounds,
    val undo: UiBounds,
    val hint: UiBounds
) {
    fun activeControlAt(x: Float, y: Float): GameControl? =
        when {
            pause.contains(x, y) -> GameControl.Pause
            restart.contains(x, y) -> GameControl.Restart
            undo.contains(x, y) -> GameControl.Undo
            hint.contains(x, y) -> GameControl.Hint
            else -> null
        }

    companion object {
        fun create(width: Float, height: Float): GameControlsLayout {
            require(width > 0f && height > 0f) { "Screen dimensions must be positive." }
            val config = DeveloperUiConfigContext.current?.screen("gameplay")
            val landscape = width > height
            val margin = min(18f, width * 0.045f)
            val topMargin = min(12f, width * 0.03f)
            val gap = min(14f, width * 0.04f) * (config?.spacingScale ?: 1f)
            val availableActionWidth = if (landscape) {
                min(96f, (width - margin * 2f - gap) / 2f)
            } else {
                (width - margin * 2f - gap) / 2f
            }
            val actionWidth = min(128f, availableActionWidth)
            val actionInset = (availableActionWidth - actionWidth) / 2f
            val actionHeight = min(56f, max(44f, height * 0.075f))
            val bottom = if (landscape) {
                min(8f, height * 0.02f)
            } else {
                min(18f, height * 0.04f)
            }
            val pauseSize = min(
                if (landscape) 48f else 60f,
                min(width * 0.14f, height * 0.12f)
            ).coerceAtLeast(44f)
            val top = height - topMargin - pauseSize
            fun configured(bounds: UiBounds): UiBounds = config?.buttons?.apply(bounds) ?: bounds

            return GameControlsLayout(
                pause = configured(UiBounds(topMargin, top, pauseSize, pauseSize)),
                restart = configured(UiBounds(width - topMargin - pauseSize, top, pauseSize, pauseSize)),
                undo = configured(UiBounds(margin + actionInset, bottom, actionWidth, actionHeight)),
                hint = configured(
                    UiBounds(
                        if (landscape) width - margin - actionWidth
                        else margin + availableActionWidth + gap + actionInset,
                        bottom,
                        actionWidth,
                        actionHeight
                    )
                )
            )
        }
    }
}
