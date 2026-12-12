package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Matrix4
import com.traffic.escape.compat.model.LevelDefinition

class CityDecorationRenderer(
    private val batch: SpriteBatch,
    private val textures: Map<String, Texture>,
    private val shapes: ShapeRenderer
) {
    var projection = Matrix4()
    private var placements: List<CityDecorationPlacement> = emptyList()

    fun resize(level: LevelDefinition, layout: GameLayout): List<CityDecorationPlacement> {
        placements = CityDecorationLayout.create(level, layout)
        return placements
    }

    fun draw() {
        val entrancePaths = placements.flatMap { it.entrancePaths }
        if (entrancePaths.isNotEmpty()) {
            shapes.projectionMatrix = projection
            shapes.begin(ShapeRenderer.ShapeType.Filled)
            shapes.color = PAVED_PATH
            entrancePaths.forEach { path ->
                shapes.rect(path.left, path.bottom, path.width, path.height)
            }
            shapes.end()
        }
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

    private companion object {
        val PAVED_PATH = Color(0.69f, 0.66f, 0.58f, 1f)
    }
}
