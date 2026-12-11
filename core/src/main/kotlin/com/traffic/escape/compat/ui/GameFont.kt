package com.traffic.escape.compat.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator
import kotlin.math.round

object GameFont {
    const val ASSET_PATH = "fonts/NotoSans-VF.ttf"
    const val GENERATED_SIZE = 64
    const val BASE_LOGICAL_SIZE = 15f

    fun atlasScale(logicalScale: Float): Float =
        logicalScale * BASE_LOGICAL_SIZE / GENERATED_SIZE

    fun snapToPixel(value: Float, unitsPerPixel: Float): Float =
        round(value / unitsPerPixel) * unitsPerPixel

    fun create(): BitmapFont {
        val generator = FreeTypeFontGenerator(Gdx.files.internal(ASSET_PATH))
        return try {
            val parameter = FreeTypeFontGenerator.FreeTypeFontParameter().apply {
                size = GENERATED_SIZE
                minFilter = Texture.TextureFilter.Linear
                magFilter = Texture.TextureFilter.Linear
            }
            generator.generateFont(parameter).apply {
                setUseIntegerPositions(false)
                data.setScale(atlasScale(1f))
            }
        } finally {
            generator.dispose()
        }
    }
}
