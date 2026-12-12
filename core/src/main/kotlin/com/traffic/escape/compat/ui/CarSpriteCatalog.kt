package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.traffic.escape.compat.model.Vehicle

enum class VehicleVisualType {
    COMPACT,
    SEDAN,
    SUV,
    VAN
}

data class VehicleSkin(
    val id: String,
    val type: VehicleVisualType,
    val body: Color,
    val accent: Color,
    val glass: Color
)

object CarSpriteCatalog {
    val skins = listOf(
        skin("sedan.red", VehicleVisualType.SEDAN, "D64B52", "F2B84B"),
        skin("sedan.blue", VehicleVisualType.SEDAN, "367FC0", "7BD0DF"),
        skin("sedan.yellow", VehicleVisualType.SEDAN, "D7A928", "F6DC75"),
        skin("sedan.green", VehicleVisualType.SEDAN, "3E9870", "9DE0A0"),
        skin("compact.orange", VehicleVisualType.COMPACT, "E07838", "FFD078"),
        skin("compact.purple", VehicleVisualType.COMPACT, "865CC1", "C5A3F1"),
        skin("suv.white", VehicleVisualType.SUV, "D7DFE6", "F7FAFC"),
        skin("sedan.charcoal", VehicleVisualType.SEDAN, "485665", "A8BBCB"),
        skin("compact.cyan", VehicleVisualType.COMPACT, "26AFC0", "8BE4E4"),
        skin("compact.rose", VehicleVisualType.COMPACT, "D96891", "F7B1C5"),
        skin("van.amber", VehicleVisualType.VAN, "D6A225", "F4D568"),
        skin("suv.blue", VehicleVisualType.SUV, "3174B6", "78B5E5"),
        skin("compact.lime", VehicleVisualType.COMPACT, "70AD39", "C4E76D"),
        skin("van.pearl", VehicleVisualType.VAN, "CFD8DE", "FAFCFC"),
        skin("compact.tangerine", VehicleVisualType.COMPACT, "DB7339", "FFC37A")
    )

    private val byId = skins.associateBy(VehicleSkin::id)
    private val fallbackSkin = requireNotNull(byId["sedan.charcoal"])
    private val selectableSkinIds = skins.drop(1).map(VehicleSkin::id)

    init {
        require(skins.map(VehicleSkin::id).distinct().size == skins.size)
    }

    fun skinIdFor(vehicleId: String, targetVehicleId: String): String = when (vehicleId) {
        targetVehicleId -> "sedan.red"
        "blocker" -> "sedan.blue"
        else -> selectableSkinIds[Math.floorMod(vehicleId.hashCode(), selectableSkinIds.size)]
    }

    fun skinFor(vehicle: Vehicle, targetVehicleId: String): VehicleSkin =
        byId[vehicle.skinId]
            ?: byId[skinIdFor(vehicle.id, targetVehicleId)]
            ?: fallbackSkin

    private fun skin(
        id: String,
        type: VehicleVisualType,
        bodyHex: String,
        accentHex: String
    ) = VehicleSkin(
        id = id,
        type = type,
        body = Color.valueOf(bodyHex),
        accent = Color.valueOf(accentHex),
        glass = Color.valueOf("31485C")
    )
}
