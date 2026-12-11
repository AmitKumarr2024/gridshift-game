package com.traffic.escape.compat.ui

import com.badlogic.gdx.assets.AssetManager
import com.badlogic.gdx.assets.loaders.TextureLoader
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.TextureRegion

enum class PedestrianDirection(val rowIndex: Int) {
    UP(0),
    DOWN(1),
    LEFT(2),
    RIGHT(3)
}

typealias PedestrianFrameSet = Map<String, Array<Array<TextureRegion>>>

object PedestrianAssetCatalog {
    const val FRAME_WIDTH = 96
    const val FRAME_HEIGHT = 128
    const val FRAMES_PER_DIRECTION = 4
    const val FRAME_DURATION_SECONDS = 0.12f

    val characterIds = listOf(
        "blue-shirt-man",
        "pink-outfit-woman",
        "yellow-jacket-person",
        "green-shirt-man",
        "handbag-woman",
        "elderly-pedestrian",
        "office-person",
        "backpack-person"
    )

    val assetPaths = characterIds.map { "characters/pedestrians/$it/spritesheet.png" }

    init {
        require(characterIds.size == 8 && characterIds.distinct().size == characterIds.size)
        require(assetPaths.distinct().size == assetPaths.size)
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
                "Pedestrian texture '$path' was not loaded."
            }
            manager.get(path, Texture::class.java)
        }

    fun frameRegions(textures: Map<String, Texture>): PedestrianFrameSet =
        characterIds.associateWith { characterId ->
            val path = "characters/pedestrians/$characterId/spritesheet.png"
            val texture = textures[path]
                ?: error("No loaded pedestrian texture is mapped to '$path'.")
            check(
                texture.width == FRAME_WIDTH * FRAMES_PER_DIRECTION &&
                    texture.height == FRAME_HEIGHT * PedestrianDirection.entries.size
            ) {
                "Pedestrian sprite sheet '$path' must be ${FRAME_WIDTH * FRAMES_PER_DIRECTION}x" +
                    "${FRAME_HEIGHT * PedestrianDirection.entries.size}."
            }
            Array(PedestrianDirection.entries.size) { row ->
                Array(FRAMES_PER_DIRECTION) { frame ->
                    TextureRegion(
                        texture,
                        frame * FRAME_WIDTH,
                        texture.height - (row + 1) * FRAME_HEIGHT,
                        FRAME_WIDTH,
                        FRAME_HEIGHT
                    )
                }
            }
        }
}
