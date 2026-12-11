package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.traffic.escape.compat.model.BoardState
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Position

class BoardRenderer(private val shapes: ShapeRenderer) {
    private val vehicleRenderer = VehicleRenderer(shapes)

    fun draw(
        level: LevelDefinition,
        state: BoardState,
        layout: GameLayout,
        positions: Map<String, RenderPosition>,
        blockedPulse: Float
    ) {
        val offset = if (blockedPulse > 0f) kotlin.math.sin(blockedPulse * 55f) * blockedPulse * 3f else 0f
        val left = layout.boardLeft + offset
        val bottom = layout.boardBottom
        val size = layout.boardSize
        val cell = layout.cellSize

        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = SHADOW
        roundedBoard(left + 3f, bottom - 5f, size, size, cell * 0.12f)
        shapes.color = BOARD
        roundedBoard(left, bottom, size, size, cell * 0.12f)

        val exitBottom = bottom + (level.board.rows - level.exit.index - 1) * cell + cell * 0.23f
        shapes.color = EXIT_COLOR
        shapes.rect(left + size - 1f, exitBottom, cell * 0.16f, cell * 0.54f)
        shapes.end()

        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color = GRID_COLOR
        for (index in 1 until 6) {
            val x = left + index * cell
            shapes.line(x, bottom, x, bottom + size)
            val y = bottom + index * cell
            shapes.line(left, y, left + size, y)
        }
        shapes.color = BORDER_COLOR
        shapes.line(left, bottom, left + size, bottom)
        shapes.line(left, bottom + size, left + size, bottom + size)
        shapes.line(left, bottom, left, bottom + size)
        val exitRowBottom = bottom + (level.board.rows - level.exit.index - 1) * cell
        shapes.line(left + size, bottom, left + size, exitRowBottom)
        shapes.line(left + size, exitRowBottom + cell, left + size, bottom + size)
        shapes.color = EXIT_COLOR
        shapes.line(left + size, exitRowBottom, left + size, exitRowBottom + cell)
        shapes.end()

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        level.vehicles.forEach { vehicle ->
            val index = level.vehicles.sortedBy { it.id }.indexOfFirst { it.id == vehicle.id }
            val position = positions[vehicle.id]
                ?: state.positions[index].let { RenderPosition(it.row.toFloat(), it.column.toFloat()) }
            vehicleRenderer.draw(vehicle, position, cell, left, bottom + size)
        }
        shapes.end()
    }

    var projection: com.badlogic.gdx.math.Matrix4 = com.badlogic.gdx.math.Matrix4()

    private fun roundedBoard(x: Float, y: Float, width: Float, height: Float, radius: Float) {
        shapes.rect(x + radius, y, width - radius * 2f, height)
        shapes.rect(x, y + radius, width, height - radius * 2f)
        shapes.circle(x + radius, y + radius, radius, 18)
        shapes.circle(x + width - radius, y + radius, radius, 18)
        shapes.circle(x + radius, y + height - radius, radius, 18)
        shapes.circle(x + width - radius, y + height - radius, radius, 18)
    }

    private companion object {
        val BOARD = Color(0.09f, 0.15f, 0.24f, 1f)
        val SHADOW = Color(0.015f, 0.025f, 0.045f, 0.75f)
        val GRID_COLOR = Color(0.28f, 0.37f, 0.49f, 0.48f)
        val BORDER_COLOR = Color(0.39f, 0.5f, 0.63f, 1f)
        val EXIT_COLOR = Color(0.3f, 0.88f, 0.67f, 1f)
    }
}
