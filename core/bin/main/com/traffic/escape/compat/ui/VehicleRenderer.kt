package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle

internal data class SpriteFit(
    val width: Float,
    val height: Float,
    val scale: Float,
    val rotationDegrees: Float
)

internal object VehicleSpriteLayout {
    fun fit(
        textureWidth: Int,
        textureHeight: Int,
        horizontal: Boolean,
        bodyWidth: Float,
        bodyHeight: Float
    ): SpriteFit {
        require(textureWidth > 0 && textureHeight > 0)
        require(bodyWidth > 0f && bodyHeight > 0f)
        val rotatedWidth = if (horizontal) textureHeight.toFloat() else textureWidth.toFloat()
        val rotatedHeight = if (horizontal) textureWidth.toFloat() else textureHeight.toFloat()
        val scale = minOf(bodyWidth / rotatedWidth, bodyHeight / rotatedHeight)
        return SpriteFit(
            width = rotatedWidth * scale,
            height = rotatedHeight * scale,
            scale = scale,
            rotationDegrees = if (horizontal) 90f else 0f
        )
    }
}

class VehicleRenderer(
    private val shapes: ShapeRenderer,
    private val batch: SpriteBatch,
    private val carTextures: Map<String, Texture>
) {
    fun drawSprite(
        vehicle: Vehicle,
        targetVehicleId: String,
        position: RenderPosition,
        cellSize: Float,
        left: Float,
        top: Float,
        targetFacingExit: ExitSide? = null
    ) {
        val horizontal = vehicle.orientation == Orientation.HORIZONTAL
        val footprintWidth = if (horizontal) vehicle.length * cellSize else cellSize
        val footprintHeight = if (horizontal) cellSize else vehicle.length * cellSize
        val x = left + position.column * cellSize + cellSize * VEHICLE_INSET
        val y = top - (position.row + if (horizontal) 1 else vehicle.length) * cellSize +
            cellSize * VEHICLE_INSET
        val bodyWidth = footprintWidth - cellSize * VEHICLE_INSET * 2f
        val bodyHeight = footprintHeight - cellSize * VEHICLE_INSET * 2f
        val texture = carTextures[CarSpriteCatalog.pathFor(vehicle.id, targetVehicleId)]
            ?: error("No loaded car texture is mapped to vehicle '${vehicle.id}'.")
        val fit = VehicleSpriteLayout.fit(texture.width, texture.height, horizontal, bodyWidth, bodyHeight)
        val centerX = x + bodyWidth / 2f
        val centerY = y + bodyHeight / 2f
        val rotation = if (vehicle.id == targetVehicleId && targetFacingExit != null) {
            rotationForExit(targetFacingExit)
        } else {
            fit.rotationDegrees
        }
        drawTextureAtCenter(texture, centerX, centerY, fit.scale, rotation)
    }

    fun drawAnimatedSprite(
        vehicle: Vehicle,
        targetVehicleId: String,
        centerX: Float,
        centerY: Float,
        cellSize: Float,
        rotationDegrees: Float
    ) {
        val horizontal = vehicle.orientation == Orientation.HORIZONTAL
        val bodyWidth = (if (horizontal) vehicle.length else 1) * cellSize -
            cellSize * VEHICLE_INSET * 2f
        val bodyHeight = (if (horizontal) 1 else vehicle.length) * cellSize -
            cellSize * VEHICLE_INSET * 2f
        val texture = carTextures[CarSpriteCatalog.pathFor(vehicle.id, targetVehicleId)]
            ?: error("No loaded car texture is mapped to vehicle '${vehicle.id}'.")
        val fit = VehicleSpriteLayout.fit(texture.width, texture.height, horizontal, bodyWidth, bodyHeight)
        drawTextureAtCenter(texture, centerX, centerY, fit.scale, rotationDegrees)
    }

    private fun drawTextureAtCenter(
        texture: Texture,
        centerX: Float,
        centerY: Float,
        scale: Float,
        rotationDegrees: Float
    ) {
        val sourceWidth = texture.width * scale
        val sourceHeight = texture.height * scale
        batch.draw(
            texture,
            centerX - sourceWidth / 2f,
            centerY - sourceHeight / 2f,
            sourceWidth / 2f,
            sourceHeight / 2f,
            sourceWidth,
            sourceHeight,
            1f,
            1f,
            rotationDegrees,
            0,
            0,
            texture.width,
            texture.height,
            false,
            false
        )
    }

    private fun rotationForExit(exit: ExitSide): Float = when (exit) {
        ExitSide.RIGHT -> -90f
        ExitSide.LEFT -> 90f
        ExitSide.TOP -> 0f
        ExitSide.BOTTOM -> -180f
    }

    fun drawFallback(vehicle: Vehicle, position: RenderPosition, cellSize: Float, left: Float, top: Float) {
        val horizontal = vehicle.orientation == Orientation.HORIZONTAL
        val width = if (horizontal) vehicle.length * cellSize else cellSize
        val height = if (horizontal) cellSize else vehicle.length * cellSize
        val x = left + position.column * cellSize + cellSize * VEHICLE_INSET
        val y = top - (position.row + if (horizontal) 1 else vehicle.length) * cellSize +
            cellSize * VEHICLE_INSET
        val bodyWidth = width - cellSize * VEHICLE_INSET * 2f
        val bodyHeight = height - cellSize * VEHICLE_INSET * 2f
        val radius = cellSize * 0.14f
        val color = if (vehicle.id == TARGET_ID) TARGET_COLOR else colorFor(vehicle.id)

        drawRounded(x + cellSize * 0.035f, y - cellSize * 0.04f, bodyWidth, bodyHeight, radius, SHADOW_COLOR)
        drawRounded(x, y, bodyWidth, bodyHeight, radius, color)
        drawRounded(
            x + cellSize * 0.1f,
            y + bodyHeight * 0.68f,
            bodyWidth - cellSize * 0.2f,
            bodyHeight * 0.12f,
            radius * 0.45f,
            HIGHLIGHT_COLOR
        )
    }

    private fun drawRounded(x: Float, y: Float, width: Float, height: Float, radius: Float, color: Color) {
        shapes.color = color
        shapes.rect(x + radius, y, width - radius * 2f, height)
        shapes.rect(x, y + radius, width, height - radius * 2f)
        shapes.circle(x + radius, y + radius, radius, 14)
        shapes.circle(x + width - radius, y + radius, radius, 14)
        shapes.circle(x + radius, y + height - radius, radius, 14)
        shapes.circle(x + width - radius, y + height - radius, radius, 14)
    }

    private fun colorFor(id: String): Color {
        val index = (id.hashCode() and Int.MAX_VALUE) % VEHICLE_COLORS.size
        return VEHICLE_COLORS[index]
    }

    private companion object {
        const val VEHICLE_INSET = 0.075f
        const val TARGET_ID = "target"
        val SHADOW_COLOR = Color(0.005f, 0.015f, 0.035f, 0.65f)
        val HIGHLIGHT_COLOR = Color(1f, 1f, 1f, 0.17f)
        val TARGET_COLOR = Color(0.9f, 0.19f, 0.22f, 1f)
        val VEHICLE_COLORS = arrayOf(
            Color(0.13f, 0.58f, 0.77f, 1f),
            Color(0.25f, 0.67f, 0.48f, 1f),
            Color(0.59f, 0.43f, 0.82f, 1f),
            Color(0.91f, 0.58f, 0.19f, 1f),
            Color(0.23f, 0.63f, 0.69f, 1f)
        )
    }
}

data class RenderPosition(val row: Float, val column: Float)
