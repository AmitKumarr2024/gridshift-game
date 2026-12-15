package com.traffic.escape.compat.ui

import com.badlogic.gdx.math.Vector2
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Position
import kotlin.math.min

data class GameLayout(
    val screenWidth: Float,
    val screenHeight: Float,
    val boardLeft: Float,
    val boardBottom: Float,
    val boardWidth: Float,
    val boardHeight: Float,
    val restartLeft: Float,
    val restartBottom: Float,
    val restartWidth: Float,
    val restartHeight: Float,
    val board: BoardSize = BoardSize(),
    val gameplayBounds: DecorationBounds = DecorationBounds(0f, 0f, screenWidth, screenHeight)
) {
    val cellSize: Float
        get() = boardWidth / board.columns

    val boardRight: Float
        get() = boardLeft + boardWidth

    val boardTop: Float
        get() = boardBottom + boardHeight

    fun cellCenter(position: Position): Vector2 =
        Vector2(
            boardLeft + (position.column + 0.5f) * cellSize,
            boardTop - (position.row + 0.5f) * cellSize
        )

    fun boardPositionAt(x: Float, y: Float): Position? {
        if (x < boardLeft || x >= boardRight || y < boardBottom || y >= boardTop) return null
        val column = ((x - boardLeft) / cellSize).toInt()
        val row = ((boardTop - y) / cellSize).toInt()
        if (row !in 0 until board.rows || column !in 0 until board.columns) return null
        return Position(row, column)
    }

    fun containsRestart(x: Float, y: Float): Boolean =
        x in restartLeft..(restartLeft + restartWidth) &&
            y in restartBottom..(restartBottom + restartHeight)

    fun containsWinRestart(x: Float, y: Float): Boolean =
        x in screenWidth * 0.3f..(screenWidth * 0.7f) &&
            y in screenHeight * 0.36f..(screenHeight * 0.42f)

    companion object {
        fun create(width: Float, height: Float, board: BoardSize = BoardSize()): GameLayout {
            require(width > 0f && height > 0f) { "Screen dimensions must be positive." }
            require(board.rows > 0 && board.columns > 0) { "Board dimensions must be positive." }
            val gameplayBounds = if (width > height) {
                val controls = GameControlsLayout.create(width, height)
                val hud = GameHudLayout.create(width, height, controls)
                val topHudBottom = minOf(
                    controls.pause.bottom,
                    controls.restart.bottom,
                    hud.levelPanel.bottom,
                    hud.movePanel.bottom,
                    hud.carsPanel.bottom
                )
                val bottomControlsTop = maxOf(controls.undo.top, controls.hint.top)
                val gap = min(8f, min(width, height) * GAMEPLAY_GAP_RATIO)
                DecorationBounds(
                    left = width * SCREEN_SAFE_HORIZONTAL_RATIO,
                    bottom = bottomControlsTop + gap,
                    right = width * (1f - SCREEN_SAFE_HORIZONTAL_RATIO),
                    top = topHudBottom - gap
                )
            } else {
                DecorationBounds(
                    left = width * SCREEN_SAFE_HORIZONTAL_RATIO,
                    bottom = height * PORTRAIT_SAFE_BOTTOM_RATIO,
                    right = width * (1f - SCREEN_SAFE_HORIZONTAL_RATIO),
                    top = height * PORTRAIT_SAFE_TOP_RATIO
                )
            }
            val cellSize = min(
                width * BOARD_ENVELOPE_WIDTH_RATIO / (board.columns + CITY_ENVELOPE_CELLS * 2f),
                height * BOARD_ENVELOPE_HEIGHT_RATIO / (board.rows + CITY_ENVELOPE_CELLS * 2f)
            )
            val boardWidth = cellSize * board.columns
            val boardHeight = cellSize * board.rows
            val margin = min(12f, width * 0.035f)
            val gap = min(8f, width * 0.02f)
            val buttonWidth = min(110f, (width - margin * 2f - gap * 2f) / 3f)
            val groupWidth = buttonWidth * 3f + gap * 2f
            val groupLeft = (width - groupWidth) / 2f
            val buttonHeight = min(50f, height * 0.07f)
            return GameLayout(
                screenWidth = width,
                screenHeight = height,
                boardLeft = (width - boardWidth) / 2f,
                boardBottom = if (width > height) {
                    gameplayBounds.bottom + (gameplayBounds.height - boardHeight) / 2f
                } else {
                    height * BOARD_CENTER_RATIO - boardHeight / 2f
                },
                boardWidth = boardWidth,
                boardHeight = boardHeight,
                restartLeft = groupLeft + 2f * (buttonWidth + gap),
                restartBottom = height * 0.035f,
                restartWidth = buttonWidth,
                restartHeight = buttonHeight,
                board = board,
                gameplayBounds = gameplayBounds
            )
        }

        private const val CITY_ENVELOPE_CELLS = 2.5f
        private const val BOARD_ENVELOPE_WIDTH_RATIO = 0.92f
        private const val BOARD_ENVELOPE_HEIGHT_RATIO = 0.74f
        private const val BOARD_CENTER_RATIO = 0.49f
        private const val SCREEN_SAFE_HORIZONTAL_RATIO = 0.02f
        private const val PORTRAIT_SAFE_BOTTOM_RATIO = 0.04f
        private const val PORTRAIT_SAFE_TOP_RATIO = 0.96f
        private const val GAMEPLAY_GAP_RATIO = 0.015f
    }
}
