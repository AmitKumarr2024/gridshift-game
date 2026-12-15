package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import kotlin.math.min

internal data class SpriteFit(
    val width: Float,
    val height: Float
)

internal object VehicleSpriteLayout {
    fun fit(maxWidth: Float, maxHeight: Float, sourceWidth: Float, sourceHeight: Float): SpriteFit {
        require(maxWidth > 0f && maxHeight > 0f && sourceWidth > 0f && sourceHeight > 0f)
        val scale = min(maxWidth / sourceWidth, maxHeight / sourceHeight)
        return SpriteFit(sourceWidth * scale, sourceHeight * scale)
    }

    fun fitForVehicle(
        maxWidth: Float,
        maxHeight: Float,
        sourceWidth: Float,
        sourceHeight: Float,
        vehicleLength: Int
    ): SpriteFit {
        require(vehicleLength > 0)
        return fit(maxWidth, maxHeight, sourceWidth, sourceHeight)
    }

    fun rotationForExit(exit: ExitSide): Float = when (exit) {
        ExitSide.RIGHT -> -90f
        ExitSide.LEFT -> 90f
        ExitSide.TOP -> 0f
        ExitSide.BOTTOM -> -180f
    }
}

data class VehicleHint(
    val vehicleId: String,
    val direction: ExitSide
)

internal object VehicleHintDirection {
    fun forMove(orientation: Orientation, deltaCells: Int): ExitSide {
        require(deltaCells != 0)
        return when (orientation) {
            Orientation.HORIZONTAL -> if (deltaCells > 0) ExitSide.RIGHT else ExitSide.LEFT
            Orientation.VERTICAL -> if (deltaCells > 0) ExitSide.BOTTOM else ExitSide.TOP
        }
    }
}

class VehicleRenderer(
    private val batch: SpriteBatch,
    carTextures: Map<String, Texture>
) {
    private val spriteRegions = CarSpriteCatalog.skins.associate { skin ->
        val sprite = skin.sprite
        val texture = carTextures[sprite.path]
            ?: error("Car texture '${sprite.path}' was not supplied to the vehicle renderer.")
        check(texture.width == sprite.width && texture.height == sprite.height) {
            "Car texture '${sprite.path}' dimensions do not match its catalog."
        }
        skin.id to TextureRegion(
            texture,
            sprite.visibleBounds.x,
            sprite.visibleBounds.y,
            sprite.visibleBounds.width,
            sprite.visibleBounds.height
        )
    }

    fun drawSprite(
        vehicle: Vehicle,
        targetVehicleId: String,
        position: RenderPosition,
        cellSize: Float,
        left: Float,
        top: Float,
        targetFacingExit: ExitSide? = null,
        collisionShake: VehicleCollisionShake? = null
    ) {
        val horizontal = vehicle.orientation == Orientation.HORIZONTAL
        val footprintWidth = if (horizontal) vehicle.length * cellSize else cellSize
        val footprintHeight = if (horizontal) cellSize else vehicle.length * cellSize
        val centerX = left + position.column * cellSize + footprintWidth / 2f
        val centerY = top - position.row * cellSize - footprintHeight / 2f
        val facing = if (vehicle.id == targetVehicleId) targetFacingExit ?: vehicle.frontSide else vehicle.frontSide
        drawSprite(
            vehicle,
            targetVehicleId,
            centerX,
            centerY,
            cellSize,
            VehicleSpriteLayout.rotationForExit(facing),
            collisionShake?.horizontalOffsetFor(vehicle.id, cellSize) ?: 0f,
            collisionShake?.verticalOffsetFor(vehicle.id, cellSize) ?: 0f
        )
    }

    fun drawAnimatedSprite(
        vehicle: Vehicle,
        targetVehicleId: String,
        centerX: Float,
        centerY: Float,
        cellSize: Float,
        rotationDegrees: Float,
        offsetX: Float = 0f,
        offsetY: Float = 0f
    ) {
        drawSprite(
            vehicle,
            targetVehicleId,
            centerX,
            centerY,
            cellSize,
            rotationDegrees,
            offsetX,
            offsetY
        )
    }

    private fun drawSprite(
        vehicle: Vehicle,
        targetVehicleId: String,
        centerX: Float,
        centerY: Float,
        cellSize: Float,
        rotationDegrees: Float,
        offsetX: Float,
        offsetY: Float
    ) {
        val skin = CarSpriteCatalog.skinFor(vehicle, targetVehicleId)
        val region = spriteRegions.getValue(skin.id)
        val fit = VehicleSpriteLayout.fitForVehicle(
            maxWidth = cellSize * (1f - VEHICLE_INSET * 2f),
            maxHeight = vehicle.length * cellSize * (1f - VEHICLE_INSET * 2f),
            sourceWidth = region.regionWidth.toFloat(),
            sourceHeight = region.regionHeight.toFloat(),
            vehicleLength = vehicle.length
        )
        batch.draw(
            region,
            centerX + offsetX - fit.width / 2f,
            centerY + offsetY - fit.height / 2f,
            fit.width / 2f,
            fit.height / 2f,
            fit.width,
            fit.height,
            1f,
            1f,
            rotationDegrees
        )
    }

    private companion object {
        const val VEHICLE_INSET = 0.025f
    }
}

data class RenderPosition(var row: Float, var column: Float)
