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
    val boardSize: Float,
    val restartLeft: Float,
    val restartBottom: Float,
    val restartWidth: Float,
    val restartHeight: Float,
    val board: BoardSize = BoardSize()
) {
    val cellSize: Float
        get() = boardSize / board.rows

    val boardTop: Float
        get() = boardBottom + boardSize

    fun cellCenter(position: Position): Vector2 =
        Vector2(
            boardLeft + (position.column + 0.5f) * cellSize,
            boardTop - (position.row + 0.5f) * cellSize
        )

    fun boardPositionAt(x: Float, y: Float): Position? {
        if (x < boardLeft || x >= boardLeft + boardSize || y < boardBottom || y >= boardTop) return null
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
            require(board.rows > 0 && board.rows == board.columns) { "Board must be a positive square." }
            val boardSize = minOf(width * 0.72f, height * 0.44f)
            val margin = min(12f, width * 0.035f)
            val gap = min(8f, width * 0.02f)
            val buttonWidth = min(110f, (width - margin * 2f - gap * 2f) / 3f)
            val groupWidth = buttonWidth * 3f + gap * 2f
            val groupLeft = (width - groupWidth) / 2f
            val buttonHeight = min(50f, height * 0.07f)
            return GameLayout(
                screenWidth = width,
                screenHeight = height,
                boardLeft = (width - boardSize) / 2f,
                boardBottom = height * 0.47f - boardSize / 2f,
                boardSize = boardSize,
                restartLeft = groupLeft + 2f * (buttonWidth + gap),
                restartBottom = height * 0.035f,
                restartWidth = buttonWidth,
                restartHeight = buttonHeight,
                board = board
            )
        }
    }
}
