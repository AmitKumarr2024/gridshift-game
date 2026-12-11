package com.traffic.escape.compat

import com.traffic.escape.compat.ui.CarSpriteCatalog
import com.traffic.escape.compat.ui.VehicleSpriteLayout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CarSpriteCatalogTest {
    @Test
    fun `catalog contains all fifteen distinct car textures`() {
        assertEquals(15, CarSpriteCatalog.assetPaths.size)
        assertEquals(15, CarSpriteCatalog.assetPaths.distinct().size)
    }

    @Test
    fun `target and blocker use identifiable deterministic sprites`() {
        assertEquals(
            "sedan/red-sedan.png",
            CarSpriteCatalog.pathFor("target", "target")
        )
        assertEquals(
            "sedan/blue-sedan.png",
            CarSpriteCatalog.pathFor("blocker", "target")
        )
        assertEquals(
            CarSpriteCatalog.pathFor("car-17", "target"),
            CarSpriteCatalog.pathFor("car-17", "target")
        )
    }

    @Test
    fun `sprite fit preserves aspect ratio and stays inside two and three cell footprints`() {
        for (length in 2..3) {
            val vertical = VehicleSpriteLayout.fit(
                textureWidth = 192,
                textureHeight = 288,
                horizontal = false,
                bodyWidth = 85f,
                bodyHeight = length * 100f - 15f
            )
            assertTrue(vertical.width <= 85f)
            assertTrue(vertical.height <= length * 100f - 15f)
            assertEquals(192f / 288f, vertical.width / vertical.height, 0.0001f)
            assertEquals(0f, vertical.rotationDegrees)

            val horizontal = VehicleSpriteLayout.fit(
                textureWidth = 192,
                textureHeight = 288,
                horizontal = true,
                bodyWidth = length * 100f - 15f,
                bodyHeight = 85f
            )
            assertTrue(horizontal.width <= length * 100f - 15f)
            assertTrue(horizontal.height <= 85f)
            assertEquals(288f / 192f, horizontal.width / horizontal.height, 0.0001f)
            assertEquals(90f, horizontal.rotationDegrees)
        }
    }
}
