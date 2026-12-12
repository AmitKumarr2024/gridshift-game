package com.traffic.escape.compat

import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.CarSpriteCatalog
import com.traffic.escape.compat.ui.VehicleSpriteLayout
import com.traffic.escape.compat.ui.VehicleVisualType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

class CarSpriteCatalogTest {
    @Test
    fun `visual catalog uses unique stable keys and supported vehicle types`() {
        assertEquals(15, CarSpriteCatalog.skins.size)
        assertEquals(CarSpriteCatalog.skins.size, CarSpriteCatalog.skins.map { it.id }.distinct().size)
        assertEquals(
            setOf(
                VehicleVisualType.COMPACT,
                VehicleVisualType.SEDAN,
                VehicleVisualType.SUV,
                VehicleVisualType.VAN
            ),
            CarSpriteCatalog.skins.map { it.type }.toSet()
        )
    }

    @Test
    fun `vehicle identity maps consistently to catalog skins and missing skins fall back safely`() {
        assertEquals("sedan.red", CarSpriteCatalog.skinIdFor("target", "target"))
        assertEquals("sedan.blue", CarSpriteCatalog.skinIdFor("blocker", "target"))
        assertEquals(CarSpriteCatalog.skinIdFor("car-17", "target"), CarSpriteCatalog.skinIdFor("car-17", "target"))

        val unknownSkinVehicle = Vehicle(
            id = "unlisted-vehicle",
            orientation = Orientation.HORIZONTAL,
            length = 2,
            row = 1,
            column = 0,
            frontSide = ExitSide.RIGHT,
            skinId = "missing.skin"
        )
        val fallback = CarSpriteCatalog.skinFor(unknownSkinVehicle, "target")
        assertEquals(CarSpriteCatalog.skinIdFor(unknownSkinVehicle.id, "target"), fallback.id)
        assertNotEquals("missing.skin", fallback.id)
    }

    @Test
    fun `vehicle fit respects every footprint length and orientation without stretching`() {
        for (cellSize in listOf(30f, 50f, 100f)) {
            for (length in 2..3) {
                val inset = cellSize * 0.85f
                val vertical = VehicleSpriteLayout.fit(
                    horizontal = false,
                    bodyWidth = cellSize - cellSize * 0.15f,
                    bodyHeight = length * cellSize - length * cellSize * 0.15f
                )
                assertEquals(inset, vertical.width, 0.001f)
                assertEquals(length * inset, vertical.height, 0.001f)
                assertEquals(0f, vertical.rotationDegrees)

                val horizontal = VehicleSpriteLayout.fit(
                    horizontal = true,
                    bodyWidth = length * cellSize - length * cellSize * 0.15f,
                    bodyHeight = cellSize - cellSize * 0.15f
                )
                assertEquals(inset, horizontal.width, 0.001f)
                assertEquals(length * inset, horizontal.height, 0.001f)
                assertEquals(90f, horizontal.rotationDegrees)
            }
        }
    }

    @Test
    fun `front cues support all four travel directions`() {
        assertEquals(90f, VehicleSpriteLayout.rotationForExit(ExitSide.LEFT))
        assertEquals(-90f, VehicleSpriteLayout.rotationForExit(ExitSide.RIGHT))
        assertEquals(0f, VehicleSpriteLayout.rotationForExit(ExitSide.TOP))
        assertEquals(-180f, VehicleSpriteLayout.rotationForExit(ExitSide.BOTTOM))
    }
}
