package com.traffic.escape.compat.ui

import com.badlogic.gdx.assets.AssetManager
import com.badlogic.gdx.assets.loaders.TextureLoader
import com.badlogic.gdx.graphics.Texture

object CarSpriteCatalog {
    val assetPaths = listOf(
        "sedan/red-sedan.png",
        "sedan/blue-sedan.png",
        "taxi/yellow-taxi.png",
        "sedan/green-sedan.png",
        "sports/orange-striped-sports.png",
        "sports/purple-sports.png",
        "suv/white-suv.png",
        "sedan/black-sedan.png",
        "compact/cyan-compact.png",
        "hatchback/pink-hatchback.png",
        "van/yellow-van.png",
        "suv/blue-pickup.png",
        "sports/lime-sports.png",
        "van/white-van.png",
        "hatchback/orange-hatchback.png"
    )

    private val targetSpritePath = assetPaths.first()
    private val nonTargetSpritePaths = assetPaths.drop(1)

    init {
        require(assetPaths.size == 15 && assetPaths.distinct().size == assetPaths.size)
    }

    fun queue(manager: AssetManager) {
        assetPaths.forEach { path ->
            val parameters = TextureLoader.TextureParameter().apply {
                minFilter = Texture.TextureFilter.Linear
                magFilter = Texture.TextureFilter.Linear
                wrapU = Texture.TextureWrap.ClampToEdge
                wrapV = Texture.TextureWrap.ClampToEdge
            }
            manager.load(path, Texture::class.java, parameters)
        }
    }

    fun loadedTextures(manager: AssetManager): Map<String, Texture> =
        assetPaths.associateWith { path ->
            check(manager.isLoaded(path, Texture::class.java)) {
                "Car texture '$path' was not loaded."
            }
            manager.get(path, Texture::class.java)
        }

    fun pathFor(vehicleId: String, targetVehicleId: String): String {
        if (vehicleId == targetVehicleId) return targetSpritePath
        if (vehicleId == "blocker") return nonTargetSpritePaths.first()
        val index = Math.floorMod(vehicleId.hashCode(), nonTargetSpritePaths.size)
        return nonTargetSpritePaths[index]
    }
}
