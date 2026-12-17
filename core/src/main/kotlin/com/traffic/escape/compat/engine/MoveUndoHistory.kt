package com.traffic.escape.compat.engine

import com.traffic.escape.compat.model.BoardState

internal data class MoveUndoSnapshot(
    val state: BoardState,
    val moves: Int
)

internal class MoveUndoHistory {
    private val snapshots = mutableListOf<MoveUndoSnapshot>()

    val canUndo: Boolean
        get() = snapshots.isNotEmpty()

    fun record(
        result: MoveResult,
        previousState: BoardState,
        movesBefore: Int,
        exitRequested: Boolean = false
    ) {
        require(movesBefore >= 0)
        if (result is MoveResult.Success && !result.move.escapes && !exitRequested) {
            snapshots += MoveUndoSnapshot(previousState, movesBefore)
        }
    }

    fun takeLast(): MoveUndoSnapshot? =
        if (snapshots.isEmpty()) null else snapshots.removeAt(snapshots.lastIndex)

    fun clear() {
        snapshots.clear()
    }
}
