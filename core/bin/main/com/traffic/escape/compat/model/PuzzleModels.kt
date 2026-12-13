package com.traffic.escape.compat.model

enum class Orientation {
    HORIZONTAL,
    VERTICAL
}

enum class ExitSide {
    LEFT,
    RIGHT,
    TOP,
    BOTTOM
}

data class Position(val row: Int, val column: Int)

data class Vehicle(
    val id: String,
    val orientation: Orientation,
    val length: Int,
    val row: Int,
    val column: Int,
    val frontSide: ExitSide = when (orientation) {
        Orientation.HORIZONTAL -> ExitSide.RIGHT
        Orientation.VERTICAL -> ExitSide.TOP
    },
    val skinId: String = id
) {
    fun initialPosition() = Position(row, column)
}

data class BoardSize(val rows: Int = 12, val columns: Int = 8)

data class Exit(val side: ExitSide, val index: Int) {
    val position: Int
        get() = index
}

data class LevelDefinition(
    val id: String,
    val title: String,
    val board: BoardSize,
    val exits: List<Exit>,
    val targetVehicleId: String,
    val vehicles: List<Vehicle>,
    val schemaVersion: Int = 2,
    val optimalMoveCount: Int? = null,
    val pedestrianNavigation: PedestrianNavigationConfig? = null
) {
    val exit: Exit
        get() = exits.first()

    val parkingAccesses: List<Exit>
        get() = exits

    constructor(
        id: String,
        title: String,
        board: BoardSize,
        exit: Exit,
        targetVehicleId: String,
        vehicles: List<Vehicle>,
        schemaVersion: Int = 1
    ) : this(id, title, board, listOf(exit), targetVehicleId, vehicles, schemaVersion)
}

data class BoardState(
    val positions: List<Position>,
    val targetEscaped: Boolean = false,
    val clearedVehicleIds: Set<String> = emptySet(),
    val departingVehicleIds: Set<String> = emptySet()
)

data class Move(
    val vehicleId: String,
    val deltaCells: Int,
    val escapes: Boolean = false
)

data class LevelCompletionStats(
    val moves: Int,
    val elapsedTimeMillis: Long,
    val carsCleared: Int,
    val collisions: Int,
    val livesRemaining: Int
)

enum class PedestrianArea {
    SIDEWALK,
    PARKING_CORRIDOR
}

data class PedestrianAnchor(
    val area: PedestrianArea,
    val side: ExitSide,
    val fraction: Float
)

data class PedestrianCrossing(
    val id: String,
    val side: ExitSide,
    val fraction: Float
)

data class PedestrianRouteDefinition(
    val id: String,
    val spawn: PedestrianAnchor,
    val destination: PedestrianAnchor,
    val crossings: List<String>
)

data class PedestrianNavigationConfig(
    val populationLimit: Int,
    val randomSeed: Long,
    val minimumSpeedCellsPerSecond: Float,
    val maximumSpeedCellsPerSecond: Float,
    val spawnIntervalSeconds: Float,
    val walkableAreas: Set<PedestrianArea>,
    val crossings: List<PedestrianCrossing>,
    val routes: List<PedestrianRouteDefinition>
)
