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
    private var cityBounds: CityBlockBounds? = null

    fun resize(level: LevelDefinition, layout: GameLayout) {
        screenWidth = layout.screenWidth
        screenHeight = layout.screenHeight
        placements = RoadEnvironmentLayout.create(level, layout)
        cityBounds = RoadEnvironmentLayout.cityBounds(layout)
    }

    fun draw() {
        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = GROUND
        shapes.rect(0f, 0f, screenWidth, screenHeight)
        cityBounds?.let { bounds ->
            drawRing(bounds.sidewalk, bounds.curb, SIDEWALK)
            drawRing(bounds.curb, bounds.road, CURB)
        }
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

    private fun drawRing(outer: DecorationBounds, inner: DecorationBounds, color: Color) {
        shapes.color = color
        shapes.rect(outer.left, inner.top, outer.width, outer.top - inner.top)
        shapes.rect(outer.left, outer.bottom, outer.width, inner.bottom - outer.bottom)
        shapes.rect(outer.left, inner.bottom, inner.left - outer.left, inner.height)
        shapes.rect(inner.right, inner.bottom, outer.right - inner.right, inner.height)
    }

    private companion object {
        val GROUND = Color(0.24f, 0.36f, 0.22f, 1f)
        val SIDEWALK = Color(0.78f, 0.73f, 0.62f, 1f)
        val CURB = Color(0.57f, 0.58f, 0.54f, 1f)
    }
}
