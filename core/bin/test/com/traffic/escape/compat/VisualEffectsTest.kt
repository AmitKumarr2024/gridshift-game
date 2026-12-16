package com.traffic.escape.compat

import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.EffectAssetCatalog
import com.traffic.escape.compat.ui.EffectGeometry
import com.traffic.escape.compat.ui.DustEffectTiming
import com.traffic.escape.compat.ui.ExitEffectCleanup
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.MovementEffectTiming
import com.traffic.escape.compat.ui.VehicleOwnedEffect
import com.traffic.escape.compat.ui.VictoryEffectTimeline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VisualEffectsTest {
    @Test
    fun `vehicle effect center follows horizontal and vertical vehicle placement`() {
        val layout = GameLayout.create(400f, 800f, BoardSize(6, 6))
        val horizontal = Vehicle("h", Orientation.HORIZONTAL, 2, 2, 1)
        val vertical = Vehicle("v", Orientation.VERTICAL, 3, 1, 4)

        val horizontalCenter = EffectGeometry.vehicleCenter(layout, horizontal, Position(2, 1))
        val verticalCenter = EffectGeometry.vehicleCenter(layout, vertical, Position(1, 4))

        assertEquals(layout.boardLeft + 2f * layout.cellSize, horizontalCenter.x, 0.01f)
        assertEquals(layout.boardTop - 2.5f * layout.cellSize, horizontalCenter.y, 0.01f)
        assertEquals(layout.boardLeft + 4.5f * layout.cellSize, verticalCenter.x, 0.01f)
        assertEquals(layout.boardTop - 2.5f * layout.cellSize, verticalCenter.y, 0.01f)
    }

    @Test
    fun `exit indicators are positioned beyond the matching board edge`() {
        val layout = GameLayout.create(400f, 800f, BoardSize(6, 6))
        val position = 2
        val offset = layout.cellSize * 0.38f

        val left = EffectGeometry.exitIndicatorCenter(layout, ExitSide.LEFT, position)
        val right = EffectGeometry.exitIndicatorCenter(layout, ExitSide.RIGHT, position)
        val top = EffectGeometry.exitIndicatorCenter(layout, ExitSide.TOP, position)
        val bottom = EffectGeometry.exitIndicatorCenter(layout, ExitSide.BOTTOM, position)

        assertEquals(layout.boardLeft - offset, left.x, 0.01f)
        assertEquals(layout.boardRight + offset, right.x, 0.01f)
        assertEquals(layout.boardTop + offset, top.y, 0.01f)
        assertEquals(layout.boardBottom - offset, bottom.y, 0.01f)
        assertEquals(layout.boardTop - (position + 0.5f) * layout.cellSize, left.y, 0.01f)
        assertEquals(left.y, right.y, 0.01f)
        assertEquals(layout.boardLeft + (position + 0.5f) * layout.cellSize, top.x, 0.01f)
        assertEquals(top.x, bottom.x, 0.01f)
        assertTrue(EffectSideNames.all { side -> EffectAssetCatalog.exitIndicator(side).path.contains(side.name.lowercase()) })
    }

    @Test
    fun `movement dust follows slide timing and fades after movement`() {
        assertEquals(0.5f, MovementEffectTiming.progress(0.075f), 0.001f)
        assertEquals(1f, MovementEffectTiming.alpha(MovementEffectTiming.SLIDE_SECONDS))
        assertTrue(MovementEffectTiming.isActive(0.3f))
        assertEquals(0f, MovementEffectTiming.alpha(MovementEffectTiming.LIFETIME_SECONDS))
        assertFalse(MovementEffectTiming.isActive(MovementEffectTiming.LIFETIME_SECONDS))
    }

    @Test
    fun `released dust puffs expand and fade independently of the moving vehicle`() {
        assertTrue(DustEffectTiming.alpha(0f) > 0f)
        assertTrue(DustEffectTiming.sizeScale(0.3f) > DustEffectTiming.sizeScale(0f))
        assertEquals(0f, DustEffectTiming.alpha(DustEffectTiming.LIFETIME_SECONDS))
        assertEquals(1f, DustEffectTiming.progress(DustEffectTiming.LIFETIME_SECONDS))
    }

    @Test
    fun `exit cleanup removes only the completed vehicle trail skid and dust state`() {
        val trails = mutableMapOf("departed" to "trail", "active" to "trail")
        val skids = arrayOf(
            VehicleOwnedEffect().apply { active = true; vehicleId = "departed" },
            VehicleOwnedEffect().apply { active = true; vehicleId = "active" }
        )
        val dust = arrayOf(
            VehicleOwnedEffect().apply { active = true; vehicleId = "departed" },
            VehicleOwnedEffect().apply { active = true; vehicleId = "active" }
        )

        ExitEffectCleanup.clearVehicle("departed", trails, skids, dust)

        assertFalse("departed" in trails)
        assertTrue("active" in trails)
        assertFalse(skids[0].active)
        assertTrue(skids[1].active)
        assertFalse(dust[0].active)
        assertTrue(dust[1].active)
    }

    @Test
    fun `victory effects start only after exit completion and expire by delta time`() {
        val timeline = VictoryEffectTimeline()

        timeline.advance(1f, exitComplete = false)
        assertFalse(timeline.isActive)

        timeline.advance(0.2f, exitComplete = true)
        assertTrue(timeline.isActive)
        assertEquals(0f, timeline.progress)

        timeline.advance(0.8f, exitComplete = true)
        assertTrue(timeline.isActive)
        timeline.advance(0.9f, exitComplete = true)
        assertFalse(timeline.isActive)
    }

    private companion object {
        val EffectSideNames = ExitSide.entries
    }
}
