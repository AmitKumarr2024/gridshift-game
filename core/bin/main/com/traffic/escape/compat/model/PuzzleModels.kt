package com.traffic.escape.compat.model

enum class Orientation {
    HORIZONTAL,
    VERTICAL
}

enum class ExitSide {
    RIGHT
}

data class Position(val row: Int, val column: Int)

data class Vehicle(
    val id: String,
    val orientation: Orientation,
    val length: Int,
    val row: Int,
    val column: Int
) {
    fun initialPosition() = Position(row, column)
}

data class BoardSize(val rows: Int = 6, val columns: Int = 6)

data class Exit(val side: ExitSide, val index: Int)

data class LevelDefinition(
    val id: String,
    val title: String,
    val board: BoardSize,
    val exit: Exit,
    val targetVehicleId: String,
    val vehicles: List<Vehicle>,
    val schemaVersion: Int = 1
)

data class BoardState(
    val positions: List<Position>,
    val targetEscaped: Boolean = false
)

data class Move(
    val vehicleId: String,
    val deltaCells: Int,
    val escapes: Boolean = false
)
