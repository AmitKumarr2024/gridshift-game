package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.Pixmap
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

internal fun <T> spriteOrPlaceholder(spriteId: String, sprites: Map<String, T>, placeholder: T): T =
    sprites[spriteId] ?: placeholder

internal object VehicleSpriteLayout {
    fun fitForVehicle(vehicle: Vehicle, targetVehicleId: String, cellSize: Float): SpriteFit {
        val sourceBounds = CarSpriteCatalog.skinFor(vehicle, targetVehicleId).sprite.visibleBounds
        return fitForVehicle(
            vehicleLength = vehicle.length,
            cellSize = cellSize,
            sourceWidth = sourceBounds.width.toFloat(),
            sourceHeight = sourceBounds.height.toFloat()
        )
    }

    fun fitForVehicle(
        vehicleLength: Int,
        cellSize: Float,
        sourceWidth: Float,
        sourceHeight: Float
    ): SpriteFit {
        require(vehicleLength > 0)
        return fitForVehicle(
            maxWidth = cellSize * (1f - VEHICLE_INSET * 2f),
            maxHeight = vehicleLength * cellSize * (1f - VEHICLE_INSET * 2f),
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            vehicleLength = vehicleLength
        )
    }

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

    private const val VEHICLE_INSET = 0.025f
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
    private val placeholderTexture = createPlaceholderTexture()
    private val placeholderRegion = TextureRegion(placeholderTexture)
    private val spriteRegions = CarSpriteCatalog.skins.mapNotNull { skin ->
        val sprite = CarSpriteCatalog.spriteFor(skin.id, carTextures.keys) ?: return@mapNotNull null
        val texture = carTextures.getValue(sprite.path)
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
    }.toMap()

    fun dispose() {
        placeholderTexture.dispose()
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
        val region = spriteOrPlaceholder(skin.id, spriteRegions, placeholderRegion)
        val fit = VehicleSpriteLayout.fitForVehicle(
            vehicleLength = vehicle.length,
            cellSize = cellSize,
            sourceWidth = region.regionWidth.toFloat(),
            sourceHeight = region.regionHeight.toFloat()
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
        fun createPlaceholderTexture(): Texture {
            val pixmap = Pixmap(64, 96, Pixmap.Format.RGBA8888)
            pixmap.setColor(0f, 0f, 0f, 0f)
            pixmap.fill()

            pixmap.setColor(0.08f, 0.1f, 0.13f, 1f)
            pixmap.fillRectangle(5, 23, 12, 17)
            pixmap.fillRectangle(47, 23, 12, 17)
            pixmap.fillRectangle(5, 62, 12, 17)
            pixmap.fillRectangle(47, 62, 12, 17)

            pixmap.setColor(0.13f, 0.2f, 0.27f, 1f)
            pixmap.fillRectangle(17, 7, 30, 82)
            pixmap.fillCircle(32, 13, 15)
            pixmap.fillCircle(32, 83, 15)

            pixmap.setColor(0.3f, 0.48f, 0.59f, 1f)
            pixmap.fillRectangle(20, 52, 24, 19)
            pixmap.fillRectangle(20, 24, 24, 12)

            pixmap.setColor(0.95f, 0.82f, 0.5f, 1f)
            pixmap.fillRectangle(20, 82, 7, 3)
            pixmap.fillRectangle(37, 82, 7, 3)
            pixmap.setColor(0.85f, 0.25f, 0.24f, 1f)
            pixmap.fillRectangle(20, 11, 7, 3)
            pixmap.fillRectangle(37, 11, 7, 3)

            return try {
                Texture(pixmap)
            } finally {
                pixmap.dispose()
            }
        }
    }
}

data class RenderPosition(var row: Float, var column: Float)
