package com.traffic.escape.compat.ui

import com.badlogic.gdx.assets.AssetManager
import com.badlogic.gdx.assets.loaders.TextureLoader
import com.badlogic.gdx.graphics.Texture

data class EnvironmentSprite(
    val path: String,
    val width: Int,
    val height: Int,
    val anchorX: Float = 0.5f,
    val anchorY: Float = 0.02f
)

object EnvironmentSpriteCatalog {
    val sprites = listOf(
        EnvironmentSprite("city/buildings/cafe/cafe-building.png", 359, 343),
        EnvironmentSprite("city/buildings/convenience-store/convenience-store.png", 345, 332),
        EnvironmentSprite("city/buildings/apartment/apartment-building.png", 389, 336),
        EnvironmentSprite("city/buildings/office/office-building.png", 360, 338),
        EnvironmentSprite("city/streetlights/streetlight-classic.png", 68, 213),
        EnvironmentSprite("city/streetlights/streetlight-single-arm.png", 151, 220),
        EnvironmentSprite("city/streetlights/streetlight-double-arm.png", 172, 214),
        EnvironmentSprite("city/furniture/benches/bench-wooden.png", 170, 112),
        EnvironmentSprite("city/furniture/trash-bins/trash-bin-green.png", 96, 135),
        EnvironmentSprite("city/traffic-signs/sign-parking.png", 90, 160),
        EnvironmentSprite("city/infrastructure/fences/fences/fence-metal.png", 255, 97),
        EnvironmentSprite("city/infrastructure/fences/fences/fence-stone.png", 262, 99),
        EnvironmentSprite("city/infrastructure/fences/fences/fence-wooden.png", 238, 98),
        EnvironmentSprite("city/infrastructure/hedges/hedge-roadside.png", 268, 100),
        EnvironmentSprite("city/infrastructure/road-barriers/road-barriers/road-barrier-red-white.png", 123, 80),
        EnvironmentSprite("city/decorations/flower-planters/flower-planter-pink.png", 158, 105),
        EnvironmentSprite("nature/trees/tree-green-leafy.png", 160, 166, anchorY = 0.04f),
        EnvironmentSprite("nature/trees/tree-dark-green.png", 160, 166, anchorY = 0.04f),
        EnvironmentSprite("nature/trees/tree-light-green.png", 160, 166, anchorY = 0.04f),
        EnvironmentSprite("nature/trees/tree-fruit-bearing.png", 160, 166, anchorY = 0.04f),
        EnvironmentSprite("nature/trees/tree-pink-flowering.png", 160, 166, anchorY = 0.04f),
        EnvironmentSprite("nature/trees/tree-yellow-flowering.png", 160, 166, anchorY = 0.04f),
        EnvironmentSprite("nature/trees/tree-purple-flowering.png", 160, 166, anchorY = 0.04f),
        EnvironmentSprite("nature/trees/tree-palm.png", 160, 166, anchorY = 0.04f),
        EnvironmentSprite("nature/bushes/bush-green-small.png", 172, 128),
        EnvironmentSprite("nature/bushes/bush-white-flowering.png", 172, 128),
        EnvironmentSprite("nature/bushes/bush-pink-flowering.png", 172, 128),
        EnvironmentSprite("nature/bushes/bush-dense-green.png", 172, 128),
        EnvironmentSprite("nature/bushes/bush-yellow-green.png", 172, 128, anchorY = 0.04f),
        EnvironmentSprite("nature/bushes/bush-yellow-green-ornamental.png", 172, 128),
        EnvironmentSprite("nature/grass/grass-plain.png", 200, 110),
        EnvironmentSprite("nature/grass/grass-with-rocks.png", 200, 110),
        EnvironmentSprite("nature/grass/grass-with-small-flowers.png", 200, 110),
        EnvironmentSprite("nature/flower-beds/flower-bed-mixed-color.png", 188, 118),
        EnvironmentSprite("nature/flower-beds/flower-bed-pink.png", 188, 118),
        EnvironmentSprite("nature/flower-beds/flower-bed-red.png", 188, 118),
        EnvironmentSprite("nature/flower-beds/flower-bed-white.png", 188, 118),
        EnvironmentSprite("nature/flower-beds/flower-bed-yellow.png", 188, 118),
        EnvironmentSprite("nature/flower-beds/flower-bed-purple.png", 188, 118, anchorY = 0.04f),
        EnvironmentSprite("nature/gardens/garden-rectangular.png", 554, 200, anchorY = 0.04f),
        EnvironmentSprite("nature/gardens/garden-curved.png", 554, 200, anchorY = 0.04f),
        EnvironmentSprite("nature/decorative-plants/plant-broad-leaf-green.png", 158, 152, anchorY = 0.04f),
        EnvironmentSprite("roads/environment/sidewalks/sidewalk-straight-flower.png", 130, 87),
        EnvironmentSprite("roads/environment/sidewalks/sidewalk-straight-shrub.png", 129, 89),
        EnvironmentSprite("roads/environment/sidewalks/sidewalk-curve-left.png", 103, 88),
        EnvironmentSprite("roads/environment/sidewalks/sidewalk-curve-right.png", 103, 87)
    )
    val assetPaths = sprites.map(EnvironmentSprite::path)
    val treePaths = assetPaths.filter { it.startsWith("nature/trees/") }
    val bushPaths = assetPaths.filter { it.startsWith("nature/bushes/") }
    val grassPaths = assetPaths.filter { it.startsWith("nature/grass/") }
    val flowerbedPaths = assetPaths.filter { it.startsWith("nature/flower-beds/") }
    val gardenPaths = assetPaths.filter { it.startsWith("nature/gardens/") }

    private val byPath = sprites.associateBy(EnvironmentSprite::path)

    init {
        require(sprites.all { it.width > 0 && it.height > 0 })
        require(assetPaths.size == assetPaths.distinct().size)
    }

    fun queue(manager: AssetManager) {
        sprites.forEach { sprite ->
            val parameters = TextureLoader.TextureParameter().apply {
                minFilter = Texture.TextureFilter.Linear
                magFilter = Texture.TextureFilter.Linear
                wrapU = Texture.TextureWrap.ClampToEdge
                wrapV = Texture.TextureWrap.ClampToEdge
            }
            manager.load(sprite.path, Texture::class.java, parameters)
        }
    }

    fun loadedTextures(manager: AssetManager): Map<String, Texture> =
        sprites.associate { sprite ->
            check(manager.isLoaded(sprite.path, Texture::class.java)) {
                "Environment texture '${sprite.path}' was not loaded."
            }
            val texture = manager.get(sprite.path, Texture::class.java)
            check(texture.width == sprite.width && texture.height == sprite.height) {
                "Environment texture '${sprite.path}' dimensions do not match its manifest."
            }
            sprite.path to texture
        }

    fun sprite(path: String): EnvironmentSprite =
        byPath[path] ?: error("Unknown environment sprite '$path'.")

    fun spriteOrFallback(path: String): EnvironmentSprite =
        byPath[path] ?: requireNotNull(byPath[FALLBACK_TREE_PATH]) {
            "Environment fallback sprite '$FALLBACK_TREE_PATH' is not registered."
        }

    private const val FALLBACK_TREE_PATH = "nature/trees/tree-green-leafy.png"
}
