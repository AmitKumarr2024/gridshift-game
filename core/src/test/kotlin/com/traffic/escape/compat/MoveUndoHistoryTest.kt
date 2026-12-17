package com.traffic.escape.compat

import com.traffic.escape.compat.engine.MoveCounter
import com.traffic.escape.compat.engine.MoveResult
import com.traffic.escape.compat.engine.MoveUndoHistory
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Move
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MoveUndoHistoryTest {
    @Test
    fun `undo restores the prior state and move count after a committed move`() {
        val engine = PuzzleEngine(level())
        val history = MoveUndoHistory()
        val counter = MoveCounter()
        val result = engine.applyMove(engine.initialState, Move("car", 1))

        assertTrue(result is MoveResult.Success)
        history.record(result, engine.initialState, counter.moves)
        counter.record(result)
        assertEquals(1, counter.moves)

        val snapshot = history.takeLast()
        assertEquals(engine.initialState, snapshot?.state)
        counter.restore(snapshot?.moves ?: -1)
        assertEquals(0, counter.moves)
        assertFalse(history.canUndo)
    }

    @Test
    fun `invalid move does not add an undo entry or increment moves`() {
        val engine = PuzzleEngine(level())
        val history = MoveUndoHistory()
        val counter = MoveCounter()
        val result = engine.applyMove(engine.initialState, Move("car", 8))

        assertTrue(result is MoveResult.Failure)
        history.record(result, engine.initialState, counter.moves)
        counter.record(result)

        assertFalse(history.canUndo)
        assertEquals(0, counter.moves)
        assertEquals(null, history.takeLast())
    }

    @Test
    fun `exit movement is excluded from in-board undo history`() {
        val engine = PuzzleEngine(level())
        val history = MoveUndoHistory()
        val result = engine.applyMove(engine.initialState, Move("car", 1))

        assertTrue(result is MoveResult.Success)
        history.record(result, engine.initialState, movesBefore = 0, exitRequested = true)

        assertFalse(history.canUndo)
    }

    private fun level() = LevelDefinition(
        id = "undo-history-test",
        title = "Undo History Test",
        board = BoardSize(4, 5),
        exits = listOf(Exit(ExitSide.LEFT, 1)),
        targetVehicleId = "car",
        vehicles = listOf(
            Vehicle("car", Orientation.HORIZONTAL, 2, 1, 1, frontSide = ExitSide.LEFT)
        ),
        schemaVersion = 2
    )
}
