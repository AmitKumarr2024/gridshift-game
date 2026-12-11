package com.traffic.escape.compat.ui

import com.badlogic.gdx.assets.AssetManager
import com.badlogic.gdx.assets.loaders.TextureLoader
import com.badlogic.gdx.graphics.Texture

data class UiSprite(
    val id: String,
    val path: String,
    val width: Int,
    val height: Int
)

object UiAssetCatalog {
    val sprites = listOf(
        UiSprite("restart-button", "ui/buttons/restart-button.png", 126, 132),
        UiSprite("level-complete-panel", "ui/panels/level-complete-panel.png", 430, 488),
        UiSprite("victory-badge", "ui/badges/victory-badge.png", 225, 230)
    )
    val assetPaths = sprites.map(UiSprite::path)

    private val byId = sprites.associateBy(UiSprite::id)

    init {
        require(sprites.all { it.width > 0 && it.height > 0 })
        require(sprites.map(UiSprite::id).distinct().size == sprites.size)
        require(assetPaths.distinct().size == assetPaths.size)
    }

    fun sprite(id: String): UiSprite =
        byId[id] ?: error("Unknown UI sprite '$id'.")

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
                "UI texture '${sprite.path}' was not loaded."
            }
            val texture = manager.get(sprite.path, Texture::class.java)
            check(texture.width == sprite.width && texture.height == sprite.height) {
                "UI texture '${sprite.path}' dimensions do not match its manifest."
            }
            sprite.path to texture
        }
}
