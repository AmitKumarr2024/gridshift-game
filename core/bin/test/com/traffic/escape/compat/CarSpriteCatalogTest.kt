package com.traffic.escape.compat

import com.traffic.escape.compat.ui.CarSpriteCatalog
import com.traffic.escape.compat.ui.VehicleSpriteLayout
import org.junit.jupiter.api.Assertions.assertEquals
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
    fun `sprite fit fills two and three cell footprints in either orientation`() {
        for (length in 2..3) {
            val vertical = VehicleSpriteLayout.fit(
                horizontal = false,
                bodyWidth = 85f,
                bodyHeight = length * 100f - 15f
            )
            assertEquals(85f, vertical.width)
            assertEquals(length * 100f - 15f, vertical.height)
            assertEquals(0f, vertical.rotationDegrees)

            val horizontal = VehicleSpriteLayout.fit(
                horizontal = true,
                bodyWidth = length * 100f - 15f,
                bodyHeight = 85f
            )
            assertEquals(85f, horizontal.width)
            assertEquals(length * 100f - 15f, horizontal.height)
            assertEquals(90f, horizontal.rotationDegrees)
        }
    }
}
