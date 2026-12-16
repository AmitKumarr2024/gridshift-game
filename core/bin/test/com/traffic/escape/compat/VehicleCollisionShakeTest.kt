package com.traffic.escape.compat

import com.traffic.escape.compat.engine.MoveResult
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.engine.TapExitController
import com.traffic.escape.compat.engine.TapExitResult
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.VehicleCollisionShake
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class VehicleCollisionShakeTest {
    @Test
    fun `shake offsets only its vehicle and returns to the exact base position`() {
        val shake = VehicleCollisionShake()
        val cellSize = 100f

        shake.start("target")
        shake.advance(0.28f / 12f)
        val targetOffset = shake.horizontalOffsetFor("target", cellSize)

        assertTrue(targetOffset > 0f)
        assertEquals(0f, shake.horizontalOffsetFor("blocker", cellSize))

        shake.advance(0.28f / 6f)
        assertTrue(shake.horizontalOffsetFor("target", cellSize) < 0f)
        assertEquals(0f, shake.horizontalOffsetFor("blocker", cellSize))

        shake.advance(1f)
        assertFalse(shake.isActive)
        assertEquals(0f, shake.horizontalOffsetFor("target", cellSize))
        assertEquals(0f, shake.horizontalOffsetFor("blocker", cellSize))
    }

    @Test
    fun `repeated blocked taps do not prevent a later legal exit`() {
        val level = blockedLevel()
        val engine = PuzzleEngine(level)
        val controller = TapExitController(engine)
        val shake = VehicleCollisionShake()
        val state = engine.initialState
        val occupied = engine.occupiedCells(state)

        repeat(5) {
            val blocked = assertIs<TapExitResult.Blocked>(controller.tap(state, "target"))
            shake.start("target")
            shake.advance(0.04f)

            assertEquals("blocker", blocked.blockerId)
            assertEquals(state, engine.initialState)
            assertEquals(occupied, engine.occupiedCells(state))
        }

        val started = assertIs<TapExitResult.Started>(controller.tap(state, "blocker"))
        val moved = assertIs<MoveResult.Success>(engine.applyMove(state, started.move))
        assertTrue(moved.state.clearedVehicleIds.contains("blocker"))
    }

    @Test
    fun `valid exit remains accepted while a different vehicle is shaking`() {
        val level = blockedLevel()
        val engine = PuzzleEngine(level)
        val controller = TapExitController(engine)
        val shake = VehicleCollisionShake()
        shake.start("target")

        val started = assertIs<TapExitResult.Started>(controller.tap(engine.initialState, "blocker"))
        val moved = assertIs<MoveResult.Success>(engine.applyMove(engine.initialState, started.move))

        assertTrue(moved.state.departingVehicleIds.isEmpty())
        assertTrue(moved.state.clearedVehicleIds.contains("blocker"))
        assertEquals(0f, shake.horizontalOffsetFor("blocker", 100f))
    }

    @Test
    fun `reset clears the active shake for restart or screen transition`() {
        val shake = VehicleCollisionShake()
        shake.start("target")
        shake.advance(0.04f)

        shake.reset()

        assertFalse(shake.isActive)
        assertEquals(0f, shake.horizontalOffsetFor("target", 100f))
    }

    private fun blockedLevel() = LevelDefinition(
        id = "collision-shake",
        title = "Collision Shake",
        board = BoardSize(6, 6),
        exits = listOf(Exit(ExitSide.RIGHT, 2), Exit(ExitSide.TOP, 4)),
        targetVehicleId = "target",
        vehicles = listOf(
            Vehicle("target", Orientation.HORIZONTAL, 2, 2, 1, ExitSide.RIGHT),
            Vehicle("blocker", Orientation.VERTICAL, 2, 1, 4, ExitSide.TOP)
        ),
        schemaVersion = 3,
        optimalMoveCount = 2
    )
}
