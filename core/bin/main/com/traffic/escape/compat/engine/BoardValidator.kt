package com.traffic.escape.compat.engine

import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.PedestrianArea
import com.traffic.escape.compat.model.Position

data class ValidationResult(val errors: List<String>) {
    val isValid: Boolean
        get() = errors.isEmpty()
}

object BoardValidator {
    fun validate(level: LevelDefinition): ValidationResult {
        val errors = mutableListOf<String>()
        val board = level.board

        if (board.rows <= 0 || board.columns <= 0) {
            errors += "Board dimensions must be positive."
        }
        if (level.id.isBlank()) errors += "Level ID must not be blank."
        if (level.title.isBlank()) errors += "Level title must not be blank."
        if (level.schemaVersion >= 3 && level.optimalMoveCount == null) {
            errors += "Open parking levels must declare their verified optimal move count."
        }
        if (level.schemaVersion >= 4 && level.pedestrianNavigation == null) {
            errors += "Schema version four levels must declare pedestrian navigation."
        }
        if (level.optimalMoveCount != null && level.optimalMoveCount <= 0) {
            errors += "Optimal move count must be positive."
        }
        if (level.exits.isEmpty()) errors += "Level must contain at least one exit."
        val duplicateExits = level.exits.groupBy { it.side to it.position }
            .filterValues { it.size > 1 }.keys
        if (duplicateExits.isNotEmpty()) {
            errors += "Exit positions must be unique."
        }
        level.exits.forEach { exit ->
            val limit = when (exit.side) {
                ExitSide.LEFT, ExitSide.RIGHT -> board.rows
                ExitSide.TOP, ExitSide.BOTTOM -> board.columns
            }
            if (exit.position !in 0 until limit) {
                errors += "${exit.side.name.lowercase().replaceFirstChar(Char::uppercase)} exit position is outside the board."
            }
        }
        if (level.vehicles.isEmpty()) errors += "Level must contain at least one vehicle."

        val duplicateIds = level.vehicles.groupBy { it.id }.filterValues { it.size > 1 }.keys
        if (duplicateIds.isNotEmpty()) {
            errors += "Vehicle IDs must be unique: ${duplicateIds.sorted().joinToString()}."
        }
        level.vehicles.forEach { vehicle ->
            if (vehicle.id.isBlank()) errors += "Vehicle ID must not be blank."
            if (vehicle.length !in 2..3) errors += "Vehicle '${vehicle.id}' length must be 2 or 3."

            if (level.schemaVersion >= 3) {
                val frontMatchesOrientation = when (vehicle.orientation) {
                    Orientation.HORIZONTAL -> vehicle.frontSide == ExitSide.LEFT || vehicle.frontSide == ExitSide.RIGHT
                    Orientation.VERTICAL -> vehicle.frontSide == ExitSide.TOP || vehicle.frontSide == ExitSide.BOTTOM
                }

                level.pedestrianNavigation?.let { navigation ->
                    if (navigation.populationLimit !in 0..MAX_PEDESTRIAN_POPULATION) {
                        errors += "Pedestrian population limit must be between 0 and $MAX_PEDESTRIAN_POPULATION."
                    }
                    if (!navigation.minimumSpeedCellsPerSecond.isFinite() ||
                        !navigation.maximumSpeedCellsPerSecond.isFinite() ||
                        navigation.minimumSpeedCellsPerSecond <= 0f ||
                        navigation.maximumSpeedCellsPerSecond < navigation.minimumSpeedCellsPerSecond
                    ) {
                        errors += "Pedestrian walking speeds must be finite, positive, and ordered."
                    }
                    if (!navigation.spawnIntervalSeconds.isFinite() || navigation.spawnIntervalSeconds <= 0f) {
                        errors += "Pedestrian spawn interval must be finite and positive."
                    }
                    if (navigation.populationLimit > 0 && navigation.routes.isEmpty()) {
                        errors += "A populated pedestrian level must define at least one route."
                    }
                    if (navigation.populationLimit > 0 && navigation.walkableAreas.isEmpty()) {
                        errors += "A populated pedestrian level must define walkable areas."
                    }
                    val duplicateCrossings = navigation.crossings.groupBy { it.id }.filterValues { it.size > 1 }.keys
                    if (duplicateCrossings.isNotEmpty()) {
                        errors += "Pedestrian crossing IDs must be unique."
                    }
                    navigation.crossings.forEach { crossing ->
                        if (crossing.id.isBlank()) errors += "Pedestrian crossing ID must not be blank."
                        if (!crossing.fraction.isFinite() || crossing.fraction !in 0f..1f) {
                            errors += "Pedestrian crossing '${crossing.id}' fraction must be between 0 and 1."
                        }
                    }
                    val crossingIds = navigation.crossings.mapTo(mutableSetOf()) { it.id }
                    val duplicateRoutes = navigation.routes.groupBy { it.id }.filterValues { it.size > 1 }.keys
                    if (duplicateRoutes.isNotEmpty()) {
                        errors += "Pedestrian route IDs must be unique."
                    }
                    navigation.routes.forEach { route ->
                        if (route.id.isBlank()) errors += "Pedestrian route ID must not be blank."
                        if (!route.spawn.fraction.isFinite() || route.spawn.fraction !in 0f..1f ||
                            !route.destination.fraction.isFinite() || route.destination.fraction !in 0f..1f
                        ) {
                            errors += "Pedestrian route '${route.id}' anchors must be between 0 and 1."
                        }
                        if (route.spawn.area !in navigation.walkableAreas ||
                            route.destination.area !in navigation.walkableAreas
                        ) {
                            errors += "Pedestrian route '${route.id}' uses an area not declared walkable."
                        }
                        if (route.crossings.any { it !in crossingIds }) {
                            errors += "Pedestrian route '${route.id}' references an unknown crossing."
                        }
                        var area = route.spawn.area
                        route.crossings.forEach { crossingId ->
                            if (crossingId in crossingIds) {
                                area = when (area) {
                                    PedestrianArea.SIDEWALK -> PedestrianArea.PARKING_CORRIDOR
                                    PedestrianArea.PARKING_CORRIDOR -> PedestrianArea.SIDEWALK
                                }
                            }
                        }
                        if (area != route.destination.area) {
                            errors += "Pedestrian route '${route.id}' crossing count does not connect its anchors."
                        }
                    }
                }
                if (!frontMatchesOrientation) {
                    errors += "Vehicle '${vehicle.id}' front side must match its orientation."
                }
                val hasAlignedExit = level.exits.any { exit ->
                    (level.schemaVersion >= FLEXIBLE_EXIT_SCHEMA || exit.side == vehicle.frontSide) &&
                        when (exit.side) {
                        ExitSide.LEFT, ExitSide.RIGHT -> exit.position == vehicle.row
                        ExitSide.TOP, ExitSide.BOTTOM -> exit.position == vehicle.column
                    }
                }
                if (!hasAlignedExit) {
                    val requirement = if (level.schemaVersion >= FLEXIBLE_EXIT_SCHEMA) {
                        "an exit matching its movement axis"
                    } else {
                        "an exit on its front side"
                    }
                    errors += "Vehicle '${vehicle.id}' must align with $requirement."
                }
            }

            val endRow = vehicle.row + if (vehicle.orientation == Orientation.VERTICAL) vehicle.length else 1
            val endColumn = vehicle.column + if (vehicle.orientation == Orientation.HORIZONTAL) vehicle.length else 1
            if (vehicle.row < 0 || vehicle.column < 0 || endRow > board.rows || endColumn > board.columns) {
                errors += "Vehicle '${vehicle.id}' is outside the board."
            }
        }

        val target = level.vehicles.singleOrNull { it.id == level.targetVehicleId }
        if (target == null) {
            errors += "Target vehicle '${level.targetVehicleId}' must exist exactly once."
        } else {
            val hasAlignedExit = level.exits.any { exit ->
                when (exit.side) {
                    ExitSide.LEFT, ExitSide.RIGHT ->
                        target.orientation == Orientation.HORIZONTAL && target.row == exit.position
                    ExitSide.TOP, ExitSide.BOTTOM ->
                        target.orientation == Orientation.VERTICAL && target.column == exit.position
                }
            }
            if (!hasAlignedExit) {
                errors += "Target vehicle must align with an exit matching its orientation."
            }
        }

        val occupied = mutableMapOf<Position, String>()
        level.vehicles.forEach { vehicle ->
            if (vehicle.length !in 1..3 || vehicle.row < 0 || vehicle.column < 0) return@forEach
            repeat(vehicle.length) { offset ->
                val cell = when (vehicle.orientation) {
                    Orientation.HORIZONTAL -> Position(vehicle.row, vehicle.column + offset)
                    Orientation.VERTICAL -> Position(vehicle.row + offset, vehicle.column)
                }
                if (cell.row !in 0 until board.rows || cell.column !in 0 until board.columns) return@repeat
                val previous = occupied.putIfAbsent(cell, vehicle.id)
                if (previous != null) errors += "Vehicles '$previous' and '${vehicle.id}' overlap."
            }
        }

        return ValidationResult(errors.distinct())
    }

    private const val MAX_PEDESTRIAN_POPULATION = 4
    private const val FLEXIBLE_EXIT_SCHEMA = 5
}
