package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Matrix4
import com.traffic.escape.compat.model.LevelDefinition

class RoadRenderer(
    private val shapes: ShapeRenderer,
    private val batch: SpriteBatch,
    private val roadTextures: Map<String, Texture>
) {
    var projection: Matrix4 = Matrix4()
    private var screenWidth = 0f
    private var screenHeight = 0f
    private var placements: List<RoadTilePlacement> = emptyList()

    fun resize(level: LevelDefinition, layout: GameLayout) {
        screenWidth = layout.screenWidth
        screenHeight = layout.screenHeight
        placements = RoadEnvironmentLayout.create(level, layout)
    }

    fun draw() {
        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = GROUND
        shapes.rect(0f, 0f, screenWidth, screenHeight)
        shapes.end()

        batch.projectionMatrix = projection
        batch.begin()
        placements.forEach { placement ->
            val texture = roadTextures[placement.path]
                ?: error("No loaded road texture is mapped to '${placement.path}'.")
            batch.draw(
                texture,
                placement.centerX - placement.drawWidth / 2f,
                placement.centerY - placement.drawHeight / 2f,
                placement.drawWidth / 2f,
                placement.drawHeight / 2f,
                placement.drawWidth,
                placement.drawHeight,
                1f,
                1f,
                placement.rotationDegrees.toFloat(),
                0,
                0,
                texture.width,
                texture.height,
                false,
                false
            )
        }
        batch.end()
    }

    private companion object {
        val GROUND = Color(0.19f, 0.31f, 0.17f, 1f)
    }
}
