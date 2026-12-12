package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation

class BoardRenderer(
    private val shapes: ShapeRenderer,
    private val batch: SpriteBatch,
    carTextures: Map<String, Texture>,
    private val renderVehiclesAsSprites: Boolean = true
) {
    private val vehicleRenderer = VehicleRenderer(shapes, batch, carTextures)

    fun draw(
        level: LevelDefinition,
        layout: GameLayout,
        positions: Map<String, RenderPosition>,
        blockedPulse: Float,
        hiddenVehicleIds: Set<String> = emptySet(),
        selectedVehicleId: String? = null
    ) {
        val offset = if (blockedPulse > 0f) kotlin.math.sin(blockedPulse * 55f) * blockedPulse * 3f else 0f
        val left = layout.boardLeft + offset
        val bottom = layout.boardBottom
        val width = layout.boardWidth
        val height = layout.boardHeight
        val cell = layout.cellSize

        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = BOARD_SHADOW
        shapes.rect(left, bottom, width, height)
        shapes.color = BOARD
        shapes.rect(left + 1f, bottom + 1f, width - 2f, height - 2f)
        shapes.color = BOARD_HIGHLIGHT
        shapes.rect(left + 1f, bottom + height - 2f, width - 2f, 1f)
        shapes.end()

        val targetFacingExit = if (level.schemaVersion >= 3) null else level.exits.firstOrNull { exit ->
            when (exit.side) {
                ExitSide.LEFT, ExitSide.RIGHT -> level.vehicles
                    .first { it.id == level.targetVehicleId }
                    .let { it.orientation == Orientation.HORIZONTAL && it.row == exit.position }
                ExitSide.TOP, ExitSide.BOTTOM -> level.vehicles
                    .first { it.id == level.targetVehicleId }
                    .let { it.orientation == Orientation.VERTICAL && it.column == exit.position }
            }
        }?.side
        val visibleVehicles = level.vehicles.filterNot { it.id in hiddenVehicleIds }
        selectedVehicleId?.let { selectedId ->
            visibleVehicles.firstOrNull { it.id == selectedId }?.let { vehicle ->
                val position = positions.getValue(vehicle.id)
                val x = left + position.column * cell
                val y = bottom + height - (position.row + if (vehicle.orientation == Orientation.HORIZONTAL) 1 else vehicle.length) * cell
                val vehicleWidth = (if (vehicle.orientation == Orientation.HORIZONTAL) vehicle.length else 1) * cell
                val vehicleHeight = (if (vehicle.orientation == Orientation.HORIZONTAL) 1 else vehicle.length) * cell
                drawHighlight(x, y, vehicleWidth, vehicleHeight)
            }
        }
        if (renderVehiclesAsSprites) {
            batch.projectionMatrix = projection
            batch.begin()
            visibleVehicles.forEach { vehicle ->
                val position = positions.getValue(vehicle.id)
                vehicleRenderer.drawSprite(
                    vehicle,
                    level.targetVehicleId,
                    position,
                    cell,
                    left,
                    bottom + height,
                    targetFacingExit
                )
            }
            batch.end()
        } else {
            shapes.begin(ShapeRenderer.ShapeType.Filled)
            visibleVehicles.forEach { vehicle ->
                val position = positions.getValue(vehicle.id)
                vehicleRenderer.drawFallback(vehicle, position, cell, left, bottom + height)
            }
            shapes.end()
        }
    }

    fun drawExitingVehicle(
        level: LevelDefinition,
        vehicleId: String,
        cellSize: Float,
        pose: DrivePose,
        highlighted: Boolean = false
    ) {
        val vehicle = level.vehicles.first { it.id == vehicleId }
        if (highlighted) {
            val vehicleWidth = (if (vehicle.orientation == Orientation.HORIZONTAL) vehicle.length else 1) * cellSize
            val vehicleHeight = (if (vehicle.orientation == Orientation.HORIZONTAL) 1 else vehicle.length) * cellSize
            drawHighlight(
                pose.x - vehicleWidth / 2f,
                pose.y - vehicleHeight / 2f,
                vehicleWidth,
                vehicleHeight
            )
        }
        batch.projectionMatrix = projection
        batch.begin()
        vehicleRenderer.drawAnimatedSprite(
            vehicle,
            level.targetVehicleId,
            pose.x,
            pose.y,
            cellSize,
            pose.rotationDegrees
        )
        batch.end()
    }

    private fun drawHighlight(x: Float, y: Float, width: Float, height: Float) {
        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color = SELECTION
        shapes.rect(x + width * 0.035f, y + height * 0.035f, width * 0.93f, height * 0.93f)
        shapes.end()
    }

    fun drawEscapingTarget(level: LevelDefinition, cellSize: Float, pose: DrivePose) =
        drawExitingVehicle(level, level.targetVehicleId, cellSize, pose)

    var projection: com.badlogic.gdx.math.Matrix4 = com.badlogic.gdx.math.Matrix4()

    private companion object {
        val BOARD_SHADOW = Color(0.025f, 0.09f, 0.16f, 1f)
        val BOARD = Color(0.17f, 0.25f, 0.3f, 1f)
        val BOARD_HIGHLIGHT = Color(0.42f, 0.72f, 0.78f, 0.38f)
        val SELECTION = Color(1f, 0.9f, 0.44f, 0.88f)
    }
}
