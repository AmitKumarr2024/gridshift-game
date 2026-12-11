package com.traffic.escape.compat.data

import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.utils.JsonReader
import com.badlogic.gdx.utils.JsonValue
import com.traffic.escape.compat.engine.BoardValidator
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle

class LevelRepository {
    fun load(file: FileHandle): LevelDefinition = parse(file.readString("UTF-8"))

    fun parse(jsonText: String): LevelDefinition {
        val root = JsonReader().parse(jsonText)
        val schemaVersion = root.requiredInt("schemaVersion")
        require(schemaVersion == SUPPORTED_SCHEMA_VERSION) {
            "Unsupported level schema version $schemaVersion."
        }
        val level = LevelDefinition(
            id = root.requiredString("levelId"),
            title = root.requiredString("title"),
            board = root.requiredObject("board").let {
                BoardSize(
                    rows = it.requiredInt("rows"),
                    columns = it.requiredInt("columns")
                )
            },
            exit = root.requiredObject("exit").let {
                Exit(
                    side = enumValueOf<ExitSide>(it.requiredString("side")),
                    index = it.requiredInt("index")
                )
            },
            targetVehicleId = root.requiredString("targetVehicleId"),
            vehicles = root.requiredArray("vehicles").map { item ->
                Vehicle(
                    id = item.requiredString("id"),
                    orientation = enumValueOf<Orientation>(item.requiredString("orientation")),
                    length = item.requiredInt("length"),
                    row = item.requiredInt("row"),
                    column = item.requiredInt("column")
                )
            },
            schemaVersion = schemaVersion
        )
        val validation = BoardValidator.validate(level)
        require(validation.isValid) {
            "Invalid level '${level.id}': ${validation.errors.joinToString(" ")}"
        }
        return level
    }

    private fun JsonValue.requiredObject(name: String): JsonValue =
        get(name)?.takeIf { it.isObject } ?: throw IllegalArgumentException("Missing or invalid object '$name'.")

    private fun JsonValue.requiredArray(name: String): List<JsonValue> {
        val array = get(name)?.takeIf { it.isArray }
            ?: throw IllegalArgumentException("Missing or invalid array '$name'.")
        return array.map { it }
    }

    private fun JsonValue.requiredString(name: String): String =
        get(name)?.takeIf { it.isString }?.asString()
            ?: throw IllegalArgumentException("Missing or invalid string '$name'.")

    private fun JsonValue.requiredInt(name: String): Int =
        get(name)?.takeIf { it.isNumber }?.asInt()
            ?: throw IllegalArgumentException("Missing or invalid integer '$name'.")

    private companion object {
        const val SUPPORTED_SCHEMA_VERSION = 1
    }
}
