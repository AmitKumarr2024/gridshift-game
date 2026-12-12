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
    private var buildingShadows: List<DecorationBounds> = emptyList()
    private var entrancePaths: List<DecorationBounds> = emptyList()

    fun resize(
        level: LevelDefinition,
        layout: GameLayout,
        worldProjection: WorldProjection? = null
    ): List<CityDecorationPlacement> {
        val candidates = CityDecorationLayout.create(level, layout, worldProjection)
        val depthOrder = WorldProjection.backToFront(
            candidates.map { WorldPoint(it.anchorX, it.anchorY) }
        )
        placements = depthOrder.map(candidates::get)
        entrancePaths = placements.flatMap { it.entrancePaths }
        buildingShadows = placements
            .filter { it.path.startsWith("city/buildings/") }
            .map { building ->
                val width = building.width * BUILDING_SHADOW_WIDTH_RATIO
                val height = maxOf(1f, layout.cellSize * BUILDING_SHADOW_HEIGHT_RATIO)
                DecorationBounds(
                    left = building.anchorX - width / 2f,
                    bottom = building.anchorY - height * 0.4f,
                    right = building.anchorX + width / 2f,
                    top = building.anchorY + height * 0.6f
                )
            }
        return placements
    }

    fun draw() {
        if (entrancePaths.isNotEmpty() || buildingShadows.isNotEmpty()) {
            shapes.projectionMatrix = projection
            shapes.begin(ShapeRenderer.ShapeType.Filled)
            shapes.color = BUILDING_SHADOW
            buildingShadows.forEach { shadow ->
                shapes.rect(shadow.left, shadow.bottom, shadow.width, shadow.height)
            }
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
        const val BUILDING_SHADOW_WIDTH_RATIO = 0.84f
        const val BUILDING_SHADOW_HEIGHT_RATIO = 0.055f
        val BUILDING_SHADOW = Color(0.03f, 0.045f, 0.055f, 0.28f)
        val PAVED_PATH = Color(0.69f, 0.66f, 0.58f, 1f)
    }
}
