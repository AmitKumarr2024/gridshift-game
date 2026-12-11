package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Matrix4
import com.traffic.escape.compat.model.LevelDefinition
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.abs

class RoadRenderer(
    private val shapes: ShapeRenderer,
    private val batch: SpriteBatch,
    private val roadTextures: Map<String, Texture>
) {
    var projection: Matrix4 = Matrix4()
    private var screenWidth = 0f
    private var screenHeight = 0f
    private var tileScale = 1f
    private var placements: List<RoadTilePlacement> = emptyList()

    fun resize(level: LevelDefinition, layout: GameLayout) {
        screenWidth = layout.screenWidth
        screenHeight = layout.screenHeight
        tileScale = RoadEnvironmentLayout.loopBounds(layout).tileScale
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

    fun drawExitRoad(path: ExitDrivePath) {
        val (startX, startY) = path.loopExitPoint
        val (directionX, directionY) = path.loopExitDirection
        val horizontal = abs(directionX) >= abs(directionY)
        val tilePath = if (horizontal) {
            "roads/straight/road-horizontal.png"
        } else {
            "roads/straight/road-vertical.png"
        }
        val definition = RoadTileCatalog.definition(tilePath)
        val texture = roadTextures[tilePath]
            ?: error("No loaded road texture is mapped to '$tilePath'.")
        val drawWidth = definition.width * tileScale
        val drawHeight = definition.height * tileScale
        val length = if (horizontal) drawWidth else drawHeight
        val inset = definition.connectionInsetPixels * tileScale
        val connectionSpan = length - inset * 2f
        require(connectionSpan > 0f) { "Road tile '$tilePath' has no usable connection span." }

        val (destinationX, destinationY) = path.destination
        val extensionLength = hypot(destinationX - startX, destinationY - startY)
        val tileCount = ceil(extensionLength / connectionSpan).toInt()
        val angle = Math.toDegrees(atan2(directionY.toDouble(), directionX.toDouble())).toFloat()
        val rotation = if (horizontal) angle else angle - 90f
        batch.projectionMatrix = projection
        batch.begin()
        repeat(tileCount) { index ->
            val centerDistance = length / 2f - inset + index * connectionSpan
            val centerX = startX + directionX * centerDistance
            val centerY = startY + directionY * centerDistance
            batch.draw(
                texture,
                centerX - drawWidth / 2f,
                centerY - drawHeight / 2f,
                drawWidth / 2f,
                drawHeight / 2f,
                drawWidth,
                drawHeight,
                1f,
                1f,
                rotation,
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
