package com.traffic.escape.compat.ui

import com.badlogic.gdx.assets.AssetManager
import com.badlogic.gdx.assets.loaders.TextureLoader
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.traffic.escape.compat.model.Vehicle

enum class VehicleVisualType {
    COMPACT,
    SEDAN,
    HATCHBACK,
    SPORTS,
    TAXI,
    SUV,
    PICKUP,
    VAN
}

data class SpritePixelBounds(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int
)

data class CarSpriteAsset(
    val path: String,
    val width: Int,
    val height: Int,
    val visibleBounds: SpritePixelBounds
)

data class VehicleSkin(
    val id: String,
    val type: VehicleVisualType,
    val body: Color,
    val accent: Color,
    val glass: Color,
    val sprite: CarSpriteAsset
)

object CarSpriteCatalog {
    val skins = listOf(
        skin("sedan.red", VehicleVisualType.SEDAN, "D64B52", "F2B84B", "cars/sedan/red-sedan.png", 20, 23, 152, 242),
        skin("sedan.blue", VehicleVisualType.SEDAN, "367FC0", "7BD0DF", "cars/sedan/blue-sedan.png", 17, 22, 158, 243),
        skin("sedan.yellow", VehicleVisualType.TAXI, "D7A928", "F6DC75", "cars/taxi/yellow-taxi.png", 15, 20, 161, 248),
        skin("sedan.green", VehicleVisualType.SEDAN, "3E9870", "9DE0A0", "cars/sedan/green-sedan.png", 16, 23, 160, 242),
        skin("compact.orange", VehicleVisualType.HATCHBACK, "E07838", "FFD078", "cars/hatchback/orange-hatchback.png", 21, 29, 149, 229),
        skin("compact.purple", VehicleVisualType.SPORTS, "865CC1", "C5A3F1", "cars/sports/purple-sports.png", 18, 31, 156, 225),
        skin("suv.white", VehicleVisualType.SUV, "D7DFE6", "F7FAFC", "cars/suv/white-suv.png", 15, 26, 161, 235),
        skin("sedan.charcoal", VehicleVisualType.SEDAN, "485665", "A8BBCB", "cars/sedan/black-sedan.png", 19, 30, 154, 228),
        skin("compact.cyan", VehicleVisualType.COMPACT, "26AFC0", "8BE4E4", "cars/compact/cyan-compact.png", 18, 31, 155, 226),
        skin("compact.rose", VehicleVisualType.HATCHBACK, "D96891", "F7B1C5", "cars/hatchback/pink-hatchback.png", 19, 36, 154, 216),
        skin("van.amber", VehicleVisualType.VAN, "D6A225", "F4D568", "cars/van/yellow-van.png", 17, 20, 158, 247),
        skin("suv.blue", VehicleVisualType.PICKUP, "3174B6", "78B5E5", "cars/suv/blue-pickup.png", 15, 26, 161, 236),
        skin("compact.lime", VehicleVisualType.SPORTS, "70AD39", "C4E76D", "cars/sports/lime-sports.png", 16, 20, 160, 248),
        skin("van.pearl", VehicleVisualType.VAN, "CFD8DE", "FAFCFC", "cars/van/white-van.png", 15, 21, 161, 245),
        skin(
            "compact.tangerine",
            VehicleVisualType.SPORTS,
            "DB7339",
            "FFC37A",
            "cars/sports/orange-striped-sports.png",
            20,
            21,
            152,
            245
        )
    )

    val sprites = skins.map(VehicleSkin::sprite)
    val assetPaths = sprites.map(CarSpriteAsset::path)

    private val byId = skins.associateBy(VehicleSkin::id)
    private val fallbackSkin = requireNotNull(byId["sedan.charcoal"])
    private val selectableSkinIds = skins.drop(1).map(VehicleSkin::id)

    init {
        require(skins.map(VehicleSkin::id).distinct().size == skins.size)
        require(assetPaths.distinct().size == assetPaths.size)
        require(sprites.all { sprite ->
            sprite.width > 0 &&
                sprite.height > 0 &&
                sprite.visibleBounds.x >= 0 &&
                sprite.visibleBounds.y >= 0 &&
                sprite.visibleBounds.width > 0 &&
                sprite.visibleBounds.height > 0 &&
                sprite.visibleBounds.x + sprite.visibleBounds.width <= sprite.width &&
                sprite.visibleBounds.y + sprite.visibleBounds.height <= sprite.height
        })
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

    fun queue(manager: AssetManager, isAvailable: (String) -> Boolean = { true }): Set<String> =
        sprites.mapNotNull { sprite ->
            if (!isAvailable(sprite.path)) return@mapNotNull null
            val parameters = TextureLoader.TextureParameter().apply {
                minFilter = Texture.TextureFilter.Linear
                magFilter = Texture.TextureFilter.Linear
                wrapU = Texture.TextureWrap.ClampToEdge
                wrapV = Texture.TextureWrap.ClampToEdge
            }
            manager.load(sprite.path, Texture::class.java, parameters)
            sprite.path
        }.toSet()

    fun loadedTextures(manager: AssetManager, queuedPaths: Set<String>): Map<String, Texture> =
        queuedPaths.associateWith { path ->
            check(manager.isLoaded(path, Texture::class.java)) {
                "Car texture '$path' was not loaded."
            }
            val texture = manager.get(path, Texture::class.java)
            val sprite = sprites.first { it.path == path }
            check(texture.width == sprite.width && texture.height == sprite.height) {
                "Car texture '$path' dimensions do not match its catalog."
            }
            texture
        }

    fun spriteFor(skinId: String, availablePaths: Set<String>): CarSpriteAsset? =
        byId[skinId]?.sprite?.takeIf { it.path in availablePaths }

    private fun skin(
        id: String,
        type: VehicleVisualType,
        bodyHex: String,
        accentHex: String,
        path: String,
        boundsX: Int,
        boundsY: Int,
        boundsWidth: Int,
        boundsHeight: Int
    ) = VehicleSkin(
        id = id,
        type = type,
        body = Color.valueOf(bodyHex),
        accent = Color.valueOf(accentHex),
        glass = Color.valueOf("31485C"),
        sprite = CarSpriteAsset(
            path = path,
            width = 192,
            height = 288,
            visibleBounds = SpritePixelBounds(boundsX, boundsY, boundsWidth, boundsHeight)
        )
    )
}
