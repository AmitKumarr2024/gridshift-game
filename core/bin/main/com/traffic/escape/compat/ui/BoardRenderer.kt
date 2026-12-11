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
        hiddenVehicleIds: Set<String> = emptySet()
    ) {
        val offset = if (blockedPulse > 0f) kotlin.math.sin(blockedPulse * 55f) * blockedPulse * 3f else 0f
        val left = layout.boardLeft + offset
        val bottom = layout.boardBottom
        val width = layout.boardWidth
        val height = layout.boardHeight
        val cell = layout.cellSize
        val stripeWidth = (cell * PERIMETER_STRIPE_RATIO).coerceAtLeast(MIN_STRIPE_WIDTH)

        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = SHADOW
        shapes.rect(left + 3f, bottom - 5f, width, height)
        shapes.color = BOARD
        shapes.rect(left, bottom, width, height)
        drawExitRoads(level, left, bottom, cell)
        drawPerimeterMarkings(level, left, bottom, cell, stripeWidth)
        shapes.end()

        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color = GRID_COLOR
        for (column in 1 until level.board.columns) {
            val x = left + column * cell
            shapes.line(x, bottom + stripeWidth, x, bottom + height - stripeWidth)
        }
        for (row in 1 until level.board.rows) {
            val y = bottom + row * cell
            shapes.line(left + stripeWidth, y, left + width - stripeWidth, y)
        }
        shapes.color = BORDER_COLOR
        drawOuterBoundary(level, left, bottom, width, height, cell)
        shapes.end()

        val targetFacingExit = level.exits.firstOrNull { exit ->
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

    fun drawEscapingTarget(level: LevelDefinition, cellSize: Float, pose: DrivePose) {
        val target = level.vehicles.first { it.id == level.targetVehicleId }
        batch.projectionMatrix = projection
        batch.begin()
        vehicleRenderer.drawAnimatedSprite(
            target,
            level.targetVehicleId,
            pose.x,
            pose.y,
            cellSize,
            pose.rotationDegrees
        )
        batch.end()
    }

    var projection: com.badlogic.gdx.math.Matrix4 = com.badlogic.gdx.math.Matrix4()

    private fun drawExitRoads(level: LevelDefinition, left: Float, bottom: Float, cell: Float) {
        shapes.color = ROAD_COLOR
        val extension = cell * ROAD_EXTENSION_RATIO
        level.exits.forEach { exit ->
            when (exit.side) {
                ExitSide.LEFT, ExitSide.RIGHT -> {
                    val rowBottom = bottom + (level.board.rows - exit.position - 1) * cell
                    val roadLeft = if (exit.side == ExitSide.LEFT) {
                        left - extension
                    } else {
                        left + level.board.columns * cell
                    }
                    shapes.rect(roadLeft, rowBottom, extension, cell)
                }
                ExitSide.TOP, ExitSide.BOTTOM -> {
                    val columnLeft = left + exit.position * cell
                    val roadBottom = if (exit.side == ExitSide.BOTTOM) {
                        bottom - extension
                    } else {
                        bottom + level.board.rows * cell
                    }
                    shapes.rect(columnLeft, roadBottom, cell, extension)
                }
            }
        }
    }

    private fun drawPerimeterMarkings(
        level: LevelDefinition,
        left: Float,
        bottom: Float,
        cell: Float,
        thickness: Float
    ) {
        for (column in 0 until level.board.columns) {
            if (level.exits.none { it.side == ExitSide.TOP && it.position == column }) {
                drawHorizontalHazard(left + column * cell, bottom + level.board.rows * cell - thickness, cell, thickness, column)
            }
            if (level.exits.none { it.side == ExitSide.BOTTOM && it.position == column }) {
                drawHorizontalHazard(left + column * cell, bottom, cell, thickness, column)
            }
        }
        for (row in 0 until level.board.rows) {
            val rowBottom = bottom + (level.board.rows - row - 1) * cell
            if (level.exits.none { it.side == ExitSide.LEFT && it.position == row }) {
                drawVerticalHazard(left, rowBottom, cell, thickness, row)
            }
            if (level.exits.none { it.side == ExitSide.RIGHT && it.position == row }) {
                drawVerticalHazard(left + level.board.columns * cell - thickness, rowBottom, cell, thickness, row)
            }
        }
    }

    private fun drawHorizontalHazard(x: Float, y: Float, length: Float, thickness: Float, index: Int) {
        val segment = length / 2f
        repeat(2) { part ->
            shapes.color = if ((index * 2 + part) % 2 == 0) HAZARD_YELLOW else HAZARD_BLACK
            shapes.rect(x + part * segment, y, segment, thickness)
        }
    }

    private fun drawVerticalHazard(x: Float, y: Float, length: Float, thickness: Float, index: Int) {
        val segment = length / 2f
        repeat(2) { part ->
            shapes.color = if ((index * 2 + part) % 2 == 0) HAZARD_YELLOW else HAZARD_BLACK
            shapes.rect(x, y + part * segment, thickness, segment)
        }
    }

    private fun drawOuterBoundary(
        level: LevelDefinition,
        left: Float,
        bottom: Float,
        width: Float,
        height: Float,
        cell: Float
    ) {
        for (column in 0 until level.board.columns) {
            if (level.exits.none { it.side == ExitSide.BOTTOM && it.position == column }) {
                shapes.line(left + column * cell, bottom, left + (column + 1) * cell, bottom)
            }
            if (level.exits.none { it.side == ExitSide.TOP && it.position == column }) {
                val top = bottom + height
                shapes.line(left + column * cell, top, left + (column + 1) * cell, top)
            }
        }
        for (row in 0 until level.board.rows) {
            val rowBottom = bottom + (level.board.rows - row - 1) * cell
            if (level.exits.none { it.side == ExitSide.LEFT && it.position == row }) {
                shapes.line(left, rowBottom, left, rowBottom + cell)
            }
            if (level.exits.none { it.side == ExitSide.RIGHT && it.position == row }) {
                val right = left + width
                shapes.line(right, rowBottom, right, rowBottom + cell)
            }
        }
    }

    private companion object {
        const val PERIMETER_STRIPE_RATIO = 0.12f
        const val MIN_STRIPE_WIDTH = 2f
        const val ROAD_EXTENSION_RATIO = 0.35f
        val BOARD = Color(0.13f, 0.14f, 0.16f, 1f)
        val ROAD_COLOR = Color(0.17f, 0.18f, 0.19f, 1f)
        val SHADOW = Color(0.015f, 0.025f, 0.045f, 0.75f)
        val GRID_COLOR = Color(0.92f, 0.94f, 0.96f, 0.9f)
        val BORDER_COLOR = Color(0.92f, 0.94f, 0.96f, 1f)
        val HAZARD_YELLOW = Color(0.98f, 0.72f, 0.08f, 1f)
        val HAZARD_BLACK = Color(0.055f, 0.06f, 0.065f, 1f)
    }
}
