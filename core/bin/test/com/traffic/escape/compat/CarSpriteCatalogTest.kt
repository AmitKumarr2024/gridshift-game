package com.traffic.escape.compat

import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.CarSpriteCatalog
import com.traffic.escape.compat.ui.VehicleHintDirection
import com.traffic.escape.compat.ui.VehicleSpriteLayout
import com.traffic.escape.compat.ui.VehicleVisualType
import com.traffic.escape.compat.ui.spriteOrPlaceholder
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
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
                VehicleVisualType.HATCHBACK,
                VehicleVisualType.SPORTS,
                VehicleVisualType.TAXI,
                VehicleVisualType.SUV,
                VehicleVisualType.PICKUP,
                VehicleVisualType.VAN
            ),
            CarSpriteCatalog.skins.map { it.type }.toSet()
        )
        assertEquals(
            mapOf(
                "cars/taxi/yellow-taxi.png" to VehicleVisualType.TAXI,
                "cars/sports/purple-sports.png" to VehicleVisualType.SPORTS,
                "cars/sports/lime-sports.png" to VehicleVisualType.SPORTS,
                "cars/sports/orange-striped-sports.png" to VehicleVisualType.SPORTS,
                "cars/hatchback/orange-hatchback.png" to VehicleVisualType.HATCHBACK,
                "cars/hatchback/pink-hatchback.png" to VehicleVisualType.HATCHBACK,
                "cars/suv/blue-pickup.png" to VehicleVisualType.PICKUP,
                "cars/suv/white-suv.png" to VehicleVisualType.SUV
            ),
            CarSpriteCatalog.skins
                .filter { it.type in setOf(VehicleVisualType.TAXI, VehicleVisualType.SPORTS, VehicleVisualType.HATCHBACK, VehicleVisualType.PICKUP, VehicleVisualType.SUV) }
                .associate { it.sprite.path to it.type }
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
    fun `every skin maps to one existing oriented car image`() {
        assertEquals(
            listOf(
                "cars/sedan/red-sedan.png",
                "cars/sedan/blue-sedan.png",
                "cars/taxi/yellow-taxi.png",
                "cars/sedan/green-sedan.png",
                "cars/hatchback/orange-hatchback.png",
                "cars/sports/purple-sports.png",
                "cars/suv/white-suv.png",
                "cars/sedan/black-sedan.png",
                "cars/compact/cyan-compact.png",
                "cars/hatchback/pink-hatchback.png",
                "cars/van/yellow-van.png",
                "cars/suv/blue-pickup.png",
                "cars/sports/lime-sports.png",
                "cars/van/white-van.png",
                "cars/sports/orange-striped-sports.png"
            ),
            CarSpriteCatalog.skins.map { it.sprite.path }
        )
        assertEquals(CarSpriteCatalog.skins.size, CarSpriteCatalog.assetPaths.distinct().size)
        CarSpriteCatalog.sprites.forEach { sprite ->
            assertEquals(192, sprite.width)
            assertEquals(288, sprite.height)
            assertTrue(sprite.visibleBounds.x + sprite.visibleBounds.width <= sprite.width)
            assertTrue(sprite.visibleBounds.y + sprite.visibleBounds.height <= sprite.height)
        }
    }

    @Test
    fun `missing sprite resolves to the renderer placeholder instead of failing catalog lookup`() {
        assertEquals(null, CarSpriteCatalog.spriteFor("sedan.red", emptySet()))
        assertEquals(
            "neutral placeholder",
            spriteOrPlaceholder("sedan.red", emptyMap(), "neutral placeholder")
        )
        assertEquals(
            CarSpriteCatalog.skins.first { it.id == "sedan.red" }.sprite,
            CarSpriteCatalog.spriteFor(
                "sedan.red",
                setOf(CarSpriteCatalog.skins.first { it.id == "sedan.red" }.sprite.path)
            )
        )
    }

    @Test
    fun `vehicle image fit preserves aspect ratio within short and long footprints`() {
        for (cellSize in listOf(30f, 50f, 100f)) {
            for (length in 2..3) {
                CarSpriteCatalog.sprites.forEach { sprite ->
                    val fit = VehicleSpriteLayout.fit(
                        maxWidth = cellSize * 0.85f,
                        maxHeight = length * cellSize * 0.85f,
                        sourceWidth = sprite.visibleBounds.width.toFloat(),
                        sourceHeight = sprite.visibleBounds.height.toFloat()
                    )
                    assertTrue(fit.width <= cellSize * 0.85f + 0.001f)
                    assertTrue(fit.height <= length * cellSize * 0.85f + 0.001f)
                    assertEquals(
                        sprite.visibleBounds.width.toFloat() / sprite.visibleBounds.height,
                        fit.width / fit.height,
                        0.001f
                    )
                }
            }
        }
    }

    @Test
    fun `vehicle artwork is 8 to 12 percent larger without stretching or leaving its footprint`() {
        for (cellSize in listOf(30f, 50f, 100f)) {
            CarSpriteCatalog.sprites.forEach { sprite ->
                for (length in 2..3) {
                    val original = VehicleSpriteLayout.fit(
                        maxWidth = cellSize * 0.85f,
                        maxHeight = length * cellSize * 0.85f,
                        sourceWidth = sprite.visibleBounds.width.toFloat(),
                        sourceHeight = sprite.visibleBounds.height.toFloat()
                    )
                    val enlarged = VehicleSpriteLayout.fitForVehicle(
                        maxWidth = cellSize * 0.95f,
                        maxHeight = length * cellSize * 0.95f,
                        sourceWidth = sprite.visibleBounds.width.toFloat(),
                        sourceHeight = sprite.visibleBounds.height.toFloat(),
                        vehicleLength = length
                    )
                    val growth = enlarged.width / original.width

                    assertTrue(growth in 1.08f..1.12f)
                    assertEquals(growth, enlarged.height / original.height, 0.001f)
                    assertEquals(
                        sprite.visibleBounds.width.toFloat() / sprite.visibleBounds.height,
                        enlarged.width / enlarged.height,
                        0.001f
                    )
                    assertTrue(enlarged.width <= cellSize * 0.95f + 0.001f)
                    assertTrue(enlarged.height <= length * cellSize * 0.95f + 0.001f)
                }
            }
        }
    }

    @Test
    fun `hint directions follow the vehicle axis and signed move`() {
        assertEquals(ExitSide.RIGHT, VehicleHintDirection.forMove(Orientation.HORIZONTAL, 1))
        assertEquals(ExitSide.LEFT, VehicleHintDirection.forMove(Orientation.HORIZONTAL, -1))
        assertEquals(ExitSide.BOTTOM, VehicleHintDirection.forMove(Orientation.VERTICAL, 1))
        assertEquals(ExitSide.TOP, VehicleHintDirection.forMove(Orientation.VERTICAL, -1))
    }

    @Test
    fun `vehicle artwork rotates to face each exit without changing its aspect ratio`() {
        assertEquals(90f, VehicleSpriteLayout.rotationForExit(ExitSide.LEFT))
        assertEquals(-90f, VehicleSpriteLayout.rotationForExit(ExitSide.RIGHT))
        assertEquals(0f, VehicleSpriteLayout.rotationForExit(ExitSide.TOP))
        assertEquals(-180f, VehicleSpriteLayout.rotationForExit(ExitSide.BOTTOM))

        for (cellSize in listOf(30f, 50f, 100f)) {
            for (length in 2..3) {
                CarSpriteCatalog.sprites.forEach { sprite ->
                    val bounds = sprite.visibleBounds
                    val fit = VehicleSpriteLayout.fitForVehicle(
                        maxWidth = cellSize * 0.95f,
                        maxHeight = length * cellSize * 0.95f,
                        sourceWidth = bounds.width.toFloat(),
                        sourceHeight = bounds.height.toFloat(),
                        vehicleLength = length
                    )
                    assertTrue(fit.width <= cellSize * 0.95f + 0.001f)
                    assertTrue(fit.height <= length * cellSize * 0.95f + 0.001f)
                    assertEquals(bounds.width.toFloat() / bounds.height, fit.width / fit.height, 0.001f)
                }
            }
        }
    }
}
