package com.traffic.escape.compat.ui

import kotlin.math.min

data class GameControlsLayout(
    val pause: UiBounds,
    val undo: UiBounds,
    val hint: UiBounds,
    val zoomOut: UiBounds,
    val zoomIn: UiBounds,
    val resetZoom: UiBounds
) {
    companion object {
        fun create(width: Float, height: Float, layout: GameLayout? = null): GameControlsLayout {
            require(width > 0f && height > 0f) { "Screen dimensions must be positive." }
            val margin = min(12f, width * 0.035f)
            val gap = min(8f, width * 0.02f)
            val actionWidth = min(110f, (width - margin * 2f - gap * 2f) / 3f)
            val groupWidth = actionWidth * 3f + gap * 2f
            val groupLeft = (width - groupWidth) / 2f
            val actionHeight = min(50f, height * 0.07f)
            val bottom = height * 0.035f
            val pauseSize = min(50f, min(width * 0.14f, height * 0.12f))
            val pauseMargin = min(12f, pauseSize * 0.24f)
            val zoomSize = min(16f, min(width * 0.04f, height * 0.03f))
            val zoomGap = min(2.5f, zoomSize * 0.16f)
            val boardCenterY = layout?.let { it.boardBottom + it.boardHeight / 2f } ?: height * 0.49f
            val city = layout?.let(RoadEnvironmentLayout::cityBounds)
            val zoomLeft = city?.let { maxOf(2f, it.sidewalk.left - zoomSize - 2f) } ?: margin
            val zoomBottom = (boardCenterY - (zoomSize * 3f + zoomGap * 2f) / 2f)
                .coerceIn(margin, height - margin - zoomSize * 3f - zoomGap * 2f)
            return GameControlsLayout(
                pause = UiBounds(width - pauseSize - pauseMargin, height - pauseSize - pauseMargin, pauseSize, pauseSize),
                undo = UiBounds(groupLeft, bottom, actionWidth, actionHeight),
                hint = UiBounds(groupLeft + actionWidth + gap, bottom, actionWidth, actionHeight),
                zoomOut = UiBounds(zoomLeft, zoomBottom + zoomSize + zoomGap, zoomSize, zoomSize),
                zoomIn = UiBounds(zoomLeft, zoomBottom + (zoomSize + zoomGap) * 2f, zoomSize, zoomSize),
                resetZoom = UiBounds(zoomLeft, zoomBottom, zoomSize, zoomSize)
            )
        }
    }
}
