package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.math.Matrix4
import com.traffic.escape.compat.model.LevelDefinition

class CityDecorationRenderer(
    private val batch: SpriteBatch,
    private val textures: Map<String, Texture>
) {
    var projection = Matrix4()
    private var placements: List<CityDecorationPlacement> = emptyList()

    fun resize(level: LevelDefinition, layout: GameLayout) {
        placements = CityDecorationLayout.create(level, layout)
    }

    fun draw() {
        batch.projectionMatrix = projection
        batch.begin()
        placements.forEach { placement ->
            val texture = textures[placement.path]
                ?: error("No loaded environment texture is mapped to '${placement.path}'.")
            batch.draw(
                texture,
                placement.bounds.left,
                placement.bounds.bottom,
                placement.width,
                placement.height
            )
        }
        batch.end()
    }

}
