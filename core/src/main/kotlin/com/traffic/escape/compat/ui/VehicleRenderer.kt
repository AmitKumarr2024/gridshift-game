package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Matrix4
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle

internal data class SpriteFit(
    val width: Float,
    val height: Float,
    val rotationDegrees: Float
)

internal object VehicleSpriteLayout {
    fun fit(horizontal: Boolean, bodyWidth: Float, bodyHeight: Float): SpriteFit {
        require(bodyWidth > 0f && bodyHeight > 0f)
        return SpriteFit(
            width = if (horizontal) bodyHeight else bodyWidth,
            height = if (horizontal) bodyWidth else bodyHeight,
            rotationDegrees = if (horizontal) 90f else 0f
        )
    }

    fun rotationForExit(exit: ExitSide): Float = when (exit) {
        ExitSide.RIGHT -> -90f
        ExitSide.LEFT -> 90f
        ExitSide.TOP -> 0f
        ExitSide.BOTTOM -> -180f
    }
}

class VehicleRenderer(private val shapes: ShapeRenderer) {
    private val transform = Matrix4()
    private val previousTransform = Matrix4()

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
        val bodyWidth = footprintWidth * (1f - VEHICLE_INSET * 2f)
        val bodyHeight = footprintHeight * (1f - VEHICLE_INSET * 2f)
        val centerX = left + position.column * cellSize + footprintWidth / 2f
        val centerY = top - position.row * cellSize - footprintHeight / 2f
        val facing = if (vehicle.id == targetVehicleId) targetFacingExit ?: vehicle.frontSide else vehicle.frontSide
        drawVehicle(
            vehicle,
            targetVehicleId,
            centerX,
            centerY,
            cellSize,
            bodyWidth,
            bodyHeight,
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
        val horizontal = vehicle.orientation == Orientation.HORIZONTAL
        val bodyWidth = (if (horizontal) vehicle.length else 1) * cellSize *
            (1f - VEHICLE_INSET * 2f)
        val bodyHeight = (if (horizontal) 1 else vehicle.length) * cellSize *
            (1f - VEHICLE_INSET * 2f)
        drawVehicle(
            vehicle,
            targetVehicleId,
            centerX,
            centerY,
            cellSize,
            bodyWidth,
            bodyHeight,
            rotationDegrees,
            offsetX,
            offsetY
        )
    }

    fun drawFallback(
        vehicle: Vehicle,
        targetVehicleId: String,
        position: RenderPosition,
        cellSize: Float,
        left: Float,
        top: Float,
        targetFacingExit: ExitSide? = null,
        collisionShake: VehicleCollisionShake? = null
    ) = drawSprite(
        vehicle,
        targetVehicleId,
        position,
        cellSize,
        left,
        top,
        targetFacingExit,
        collisionShake
    )

    private fun drawVehicle(
        vehicle: Vehicle,
        targetVehicleId: String,
        centerX: Float,
        centerY: Float,
        cellSize: Float,
        footprintWidth: Float,
        footprintLength: Float,
        rotationDegrees: Float,
        offsetX: Float = 0f,
        offsetY: Float = 0f
    ) {
        val skin = CarSpriteCatalog.skinFor(vehicle, targetVehicleId)
        val fit = VehicleSpriteLayout.fit(
            horizontal = vehicle.orientation == Orientation.HORIZONTAL,
            bodyWidth = footprintWidth,
            bodyHeight = footprintLength
        )
        val widthScale = when (skin.type) {
            VehicleVisualType.COMPACT -> COMPACT_WIDTH
            VehicleVisualType.SEDAN -> SEDAN_WIDTH
            VehicleVisualType.SUV -> SUV_WIDTH
            VehicleVisualType.VAN -> VAN_WIDTH
        }
        val lengthScale = when (skin.type) {
            VehicleVisualType.COMPACT -> COMPACT_LENGTH
            VehicleVisualType.SEDAN -> SEDAN_LENGTH
            VehicleVisualType.SUV -> SUV_LENGTH
            VehicleVisualType.VAN -> VAN_LENGTH
        }
        val bodyWidth = fit.width * widthScale
        val bodyLength = fit.height * lengthScale
        val radius = minOf(bodyWidth * BODY_CORNER_RATIO, cellSize * MAX_CORNER_RATIO)
        val wheelWidth = cellSize * WHEEL_WIDTH_RATIO
        val wheelLength = bodyLength * WHEEL_LENGTH_RATIO

        previousTransform.set(shapes.transformMatrix)
        transform.idt()
            .translate(centerX + offsetX, centerY + offsetY, 0f)
            .rotate(0f, 0f, 1f, rotationDegrees)
        shapes.setTransformMatrix(transform)

        shapes.color = SHADOW
        drawRoundedBody(bodyWidth + SHADOW_GROWTH, bodyLength + SHADOW_GROWTH, radius, 0f, -cellSize * SHADOW_OFFSET_RATIO)

        shapes.color = WHEEL
        val wheelX = bodyWidth / 2f - wheelWidth * WHEEL_INSET_RATIO
        val wheelY = bodyLength * WHEEL_AXLE_RATIO
        shapes.rect(-wheelX - wheelWidth, wheelY, wheelWidth, wheelLength)
        shapes.rect(wheelX, wheelY, wheelWidth, wheelLength)
        shapes.rect(-wheelX - wheelWidth, -wheelY - wheelLength, wheelWidth, wheelLength)
        shapes.rect(wheelX, -wheelY - wheelLength, wheelWidth, wheelLength)

        shapes.color = skin.body
        drawRoundedBody(bodyWidth, bodyLength, radius, 0f, 0f)
        shapes.color = skin.accent
        shapes.rect(-bodyWidth * SIDE_STRIPE_WIDTH_RATIO, -bodyLength * SIDE_STRIPE_LENGTH_RATIO / 2f,
            bodyWidth * SIDE_STRIPE_WIDTH_RATIO * 2f, bodyLength * SIDE_STRIPE_LENGTH_RATIO)

        val windowWidth = bodyWidth * WINDOW_WIDTH_RATIO
        val windshieldLength = bodyLength * WINDSHIELD_LENGTH_RATIO
        shapes.color = skin.glass
        shapes.rect(-windowWidth / 2f, bodyLength * WINDSHIELD_CENTER_RATIO - windshieldLength / 2f,
            windowWidth, windshieldLength)
        shapes.rect(-windowWidth / 2f, -bodyLength * REAR_WINDOW_CENTER_RATIO - windshieldLength / 2f,
            windowWidth, windshieldLength * REAR_WINDOW_SCALE)

        shapes.color = TRIM
        shapes.rect(-bodyWidth * ROOF_LINE_WIDTH_RATIO, -bodyLength * ROOF_LINE_LENGTH_RATIO / 2f,
            bodyWidth * ROOF_LINE_WIDTH_RATIO * 2f, bodyLength * ROOF_LINE_LENGTH_RATIO)

        shapes.color = LIGHT
        val lightWidth = bodyWidth * LIGHT_WIDTH_RATIO
        val lightLength = maxOf(cellSize * MIN_LIGHT_LENGTH_RATIO, bodyLength * LIGHT_LENGTH_RATIO)
        val frontLightY = bodyLength * FRONT_LIGHT_Y_RATIO
        shapes.rect(-bodyWidth * FRONT_LIGHT_X_RATIO - lightWidth / 2f, frontLightY,
            lightWidth, lightLength)
        shapes.rect(bodyWidth * FRONT_LIGHT_X_RATIO - lightWidth / 2f, frontLightY,
            lightWidth, lightLength)

        shapes.color = TAIL_LIGHT
        val rearLightY = -bodyLength * REAR_LIGHT_Y_RATIO - lightLength
        shapes.rect(-bodyWidth * FRONT_LIGHT_X_RATIO - lightWidth / 2f, rearLightY,
            lightWidth, lightLength)
        shapes.rect(bodyWidth * FRONT_LIGHT_X_RATIO - lightWidth / 2f, rearLightY,
            lightWidth, lightLength)

        shapes.color = TRIM
        shapes.rect(-bodyWidth * GRILLE_WIDTH_RATIO / 2f, bodyLength * GRILLE_Y_RATIO,
            bodyWidth * GRILLE_WIDTH_RATIO, cellSize * GRILLE_HEIGHT_RATIO)

        shapes.setTransformMatrix(previousTransform)
    }

    private fun drawRoundedBody(width: Float, length: Float, radius: Float, centerX: Float, centerY: Float) {
        val left = centerX - width / 2f
        val bottom = centerY - length / 2f
        shapes.rect(left + radius, bottom, width - radius * 2f, length)
        shapes.rect(left, bottom + radius, width, length - radius * 2f)
        shapes.circle(left + radius, bottom + radius, radius, ROUND_SEGMENTS)
        shapes.circle(left + width - radius, bottom + radius, radius, ROUND_SEGMENTS)
        shapes.circle(left + radius, bottom + length - radius, radius, ROUND_SEGMENTS)
        shapes.circle(left + width - radius, bottom + length - radius, radius, ROUND_SEGMENTS)
    }

    private companion object {
        const val VEHICLE_INSET = 0.075f
        const val COMPACT_WIDTH = 0.72f
        const val SEDAN_WIDTH = 0.79f
        const val SUV_WIDTH = 0.9f
        const val VAN_WIDTH = 0.92f
        const val COMPACT_LENGTH = 0.88f
        const val SEDAN_LENGTH = 0.93f
        const val SUV_LENGTH = 0.95f
        const val VAN_LENGTH = 0.96f
        const val BODY_CORNER_RATIO = 0.16f
        const val MAX_CORNER_RATIO = 0.11f
        const val WHEEL_WIDTH_RATIO = 0.17f
        const val WHEEL_LENGTH_RATIO = 0.14f
        const val WHEEL_INSET_RATIO = 0.16f
        const val WHEEL_AXLE_RATIO = 0.28f
        const val SHADOW_GROWTH = 1.5f
        const val SHADOW_OFFSET_RATIO = 0.035f
        const val WINDSHIELD_LENGTH_RATIO = 0.19f
        const val WINDSHIELD_CENTER_RATIO = 0.25f
        const val REAR_WINDOW_CENTER_RATIO = 0.25f
        const val REAR_WINDOW_SCALE = 0.78f
        const val ROOF_LINE_WIDTH_RATIO = 0.7f
        const val ROOF_LINE_LENGTH_RATIO = 0.025f
        const val LIGHT_WIDTH_RATIO = 0.16f
        const val LIGHT_LENGTH_RATIO = 0.035f
        const val MIN_LIGHT_LENGTH_RATIO = 0.035f
        const val FRONT_LIGHT_Y_RATIO = 0.43f
        const val FRONT_LIGHT_X_RATIO = 0.31f
        const val REAR_LIGHT_Y_RATIO = 0.43f
        const val GRILLE_WIDTH_RATIO = 0.22f
        const val GRILLE_Y_RATIO = 0.44f
        const val GRILLE_HEIGHT_RATIO = 0.035f
        const val ROUND_SEGMENTS = 8
        const val SIDE_STRIPE_WIDTH_RATIO = 0.025f
        const val SIDE_STRIPE_LENGTH_RATIO = 0.76f
        const val WINDOW_WIDTH_RATIO = 0.69f
        val SHADOW = Color(0.02f, 0.035f, 0.055f, 0.48f)
        val WHEEL = Color(0.075f, 0.09f, 0.12f, 1f)
        val TRIM = Color(0.78f, 0.86f, 0.9f, 0.9f)
        val LIGHT = Color(1f, 0.91f, 0.58f, 1f)
        val TAIL_LIGHT = Color(0.92f, 0.2f, 0.22f, 1f)
    }
}

data class RenderPosition(val row: Float, val column: Float)
