package com.traffic.escape.compat.ui

import com.badlogic.gdx.assets.AssetManager
import com.badlogic.gdx.assets.loaders.TextureLoader
import com.badlogic.gdx.graphics.Texture
import com.traffic.escape.compat.model.ExitSide

data class EffectSprite(
    val id: String,
    val path: String,
    val width: Int,
    val height: Int
)

object EffectAssetCatalog {
    val sprites = listOf(
        EffectSprite("exit-left", "effects/exits/exit-left.png", 230, 233),
        EffectSprite("exit-right", "effects/exits/exit-right.png", 231, 234),
        EffectSprite("exit-top", "effects/exits/exit-top.png", 233, 235),
        EffectSprite("exit-bottom", "effects/exits/exit-bottom.png", 233, 238),
        EffectSprite("speed-trail-red", "effects/motion/speed-trails/speed-trail-red.png", 338, 136),
        EffectSprite("speed-trail-blue", "effects/motion/speed-trails/speed-trail-blue.png", 361, 143),
        EffectSprite("tire-skid-curve-01", "effects/motion/tire-skids/tire-skid-curve-01.png", 184, 208),
        EffectSprite("dust-cloud-small", "effects/particles/dust/dust-cloud-small.png", 143, 116),
        EffectSprite("green-exit-energy-gate", "effects/exit-glow/green-exit-energy-gate.png", 446, 244),
        EffectSprite("confetti-burst", "effects/celebration/confetti-burst.png", 590, 290),
        EffectSprite("curved-ribbon-particles", "effects/particles/confetti/curved-ribbon-particles.png", 590, 290),
        EffectSprite("golden-star-cluster", "effects/particles/stars/golden-star-cluster.png", 267, 244),
        EffectSprite("golden-star-trail", "effects/celebration/golden-star-trail.png", 318, 235),
        EffectSprite("golden-celebration-burst", "effects/celebration/golden-celebration-burst.png", 310, 280)
    )
    val assetPaths = sprites.map(EffectSprite::path)

    private val byId = sprites.associateBy(EffectSprite::id)

    init {
        require(sprites.all { it.width > 0 && it.height > 0 })
        require(sprites.map(EffectSprite::id).distinct().size == sprites.size)
        require(assetPaths.distinct().size == assetPaths.size)
    }

    fun sprite(id: String): EffectSprite =
        byId[id] ?: error("Unknown effect sprite '$id'.")

    fun exitIndicator(side: ExitSide): EffectSprite = sprite(
        when (side) {
            ExitSide.LEFT -> "exit-left"
            ExitSide.RIGHT -> "exit-right"
            ExitSide.TOP -> "exit-top"
            ExitSide.BOTTOM -> "exit-bottom"
        }
    )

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
                "Effect texture '${sprite.path}' was not loaded."
            }
            val texture = manager.get(sprite.path, Texture::class.java)
            check(texture.width == sprite.width && texture.height == sprite.height) {
                "Effect texture '${sprite.path}' dimensions do not match its manifest."
            }
            sprite.path to texture
        }
}
