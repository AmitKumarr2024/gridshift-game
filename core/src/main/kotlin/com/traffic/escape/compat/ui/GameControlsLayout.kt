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
        fun create(width: Float, height: Float): GameControlsLayout {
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
            val zoomSize = min(38f, width * 0.105f)
            val zoomGap = min(7f, zoomSize * 0.2f)
            val zoomBottom = height * 0.47f - (zoomSize * 3f + zoomGap * 2f) / 2f
            val boardSize = min(width * 0.72f, height * 0.44f)
            val boardRight = (width + boardSize) / 2f
            val zoomLeft = min(width - zoomSize - min(8f, width * 0.025f), boardRight + min(8f, width * 0.02f))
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
