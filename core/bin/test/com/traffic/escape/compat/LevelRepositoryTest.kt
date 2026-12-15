package com.traffic.escape.compat

import com.badlogic.gdx.files.FileHandle
import com.traffic.escape.compat.data.LevelRepository
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.PedestrianArea
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.solver.BfsSolver
import com.traffic.escape.compat.solver.SolverResult
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class LevelRepositoryTest {
    @Test
    fun `parses and validates json level definition`() {
        val level = LevelRepository().parse(LEVEL_JSON)
        assertEquals("level-1", level.id)
        assertEquals(2, level.vehicles.size)
        assertEquals(1, level.schemaVersion)
        assertEquals(1, level.exits.size)
    }

    @Test
    fun `every packaged source level has valid unique placement and a BFS solution`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json")) {
            "Packaged level source files must be available to core tests."
        }
        val levels = LevelRepository().loadAll(FileHandle(File(source.toURI()).parentFile))

        assertTrue(levels.isNotEmpty())
        val configurations = levels.map(::configuration)
        assertEquals(configurations.size, configurations.distinct().size, "Duplicate level configurations were found.")
        levels.forEach { level ->
            val result = BfsSolver().solve(level)
            val solved = assertIs<SolverResult.Solved>(result, "Level '${level.id}' must be solvable.")
            level.optimalMoveCount?.let { expected ->
                assertEquals(expected, solved.solution.size, "Level '${level.id}' optimal count must be verified.")
            }
        }
    }

    @Test
    fun `current level keeps its 8 by 12 board and logical vehicle footprints`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json")) {
            "Packaged level source files must be available to core tests."
        }
        val levels = LevelRepository().loadAll(FileHandle(File(source.toURI()).parentFile))
        val level = levels.single { it.id == "level-1" }
        val engine = PuzzleEngine(level)
        val occupied = engine.occupiedCells(engine.initialState)

        assertEquals(12, level.board.rows)
        assertEquals(8, level.board.columns)
        assertEquals(level.vehicles.sumOf { it.length }, occupied.size)
        level.vehicles.forEach { vehicle ->
            repeat(vehicle.length) { offset ->
                val cell = when (vehicle.orientation) {
                    Orientation.HORIZONTAL -> Position(vehicle.row, vehicle.column + offset)
                    Orientation.VERTICAL -> Position(vehicle.row + offset, vehicle.column)
                }
                assertEquals(vehicle.id, occupied[cell], "Incorrect occupied footprint for '${vehicle.id}'.")
                assertTrue(cell.row in 0 until level.board.rows)
                assertTrue(cell.column in 0 until level.board.columns)
            }
        }
    }

    @Test
    fun `parses schema version two exits from board configuration`() {
        val level = LevelRepository().parse(LEVEL_V2_JSON)
        assertEquals(2, level.schemaVersion)
        assertEquals(8, level.board.rows)
        assertEquals(listOf("LEFT", "RIGHT", "TOP", "BOTTOM"), level.exits.map { it.side.name })
        assertEquals(listOf(4, 4, 2, 6), level.exits.map { it.position })
    }

    @Test
    fun `parses explicit front sides in schema version three`() {
        val json = LEVEL_V2_JSON
            .replace("\"schemaVersion\": 2", "\"schemaVersion\": 3")
            .replace("\"title\": \"Four Exits\",", "\"title\": \"Four Exits\",\n              \"optimalMoves\": 1,")
            .replace("\"row\": 4, \"column\": 2", "\"row\": 4, \"column\": 2, \"frontSide\": \"RIGHT\"")
        val level = LevelRepository().parse(json)
        assertEquals(3, level.schemaVersion)
        assertEquals(1, level.optimalMoveCount)
        assertEquals("RIGHT", level.vehicles.single().frontSide.name)
    }

    @Test
    fun `parses configured pedestrian routes crossings and bounds`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json"))
        val level = LevelRepository().load(FileHandle(File(source.toURI())))
        val navigation = requireNotNull(level.pedestrianNavigation)

        assertEquals(5, level.schemaVersion)
        assertEquals(3, navigation.populationLimit)
        assertEquals(442L, navigation.randomSeed)
        assertEquals(setOf(PedestrianArea.SIDEWALK, PedestrianArea.PARKING_CORRIDOR), navigation.walkableAreas)
        assertEquals(listOf("west-midblock", "east-midblock"), navigation.routes.single().crossings)
    }

    @Test
    fun `rejects pedestrian route whose configured crossings do not reach its destination`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json"))
        val level = LevelRepository().load(FileHandle(File(source.toURI())))
        val navigation = requireNotNull(level.pedestrianNavigation)
        val invalidRoute = navigation.routes.single().copy(crossings = listOf("west-midblock"))
        val validation = com.traffic.escape.compat.engine.BoardValidator.validate(
            level.copy(pedestrianNavigation = navigation.copy(routes = listOf(invalidRoute)))
        )

        assertTrue(validation.errors.any { it.contains("crossing count does not connect") })
    }

    @Test
    fun `parses optional vehicle skin ids and defaults them to stable vehicle ids`() {
        val json = LEVEL_JSON.replace(
            "\"id\": \"target\", \"orientation\": \"HORIZONTAL\"",
            "\"id\": \"target\", \"skinId\": \"sedan.red\", \"orientation\": \"HORIZONTAL\""
        )
        val level = LevelRepository().parse(json)
        assertEquals("sedan.red", level.vehicles.first().skinId)
        assertEquals("blocker", level.vehicles.last().skinId)
    }

    @Test
    fun `loads level files in numeric order and ignores non-json files`() {
        val directory = Files.createTempDirectory("gridshift-levels").toFile()
        try {
            directory.resolve("level-10.json").writeText(LEVEL_V2_JSON.replace("four-exits", "level-10"))
            directory.resolve("level-2.json").writeText(LEVEL_JSON.replace("level-1", "level-2"))
            directory.resolve("notes.txt").writeText("not a level")

            val levels = LevelRepository().loadAll(FileHandle(directory))

            assertEquals(listOf("level-2", "level-10"), levels.map { it.id })
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun `rejects invalid level data with validation details`() {
        val invalid = LEVEL_JSON.replace("\"column\": 3", "\"column\": 1")
        val error = assertFailsWith<IllegalArgumentException> {
            LevelRepository().parse(invalid)
        }
        assertTrue(error.message?.contains("overlap") == true)
    }

    @Test
    fun `rejects unsupported level schema versions`() {
        val unsupported = LEVEL_JSON.replace("\"schemaVersion\": 1", "\"schemaVersion\": 6")
        val error = assertFailsWith<IllegalArgumentException> {
            LevelRepository().parse(unsupported)
        }
        assertTrue(error.message?.contains("Unsupported level schema version") == true)
    }

    @Test
    fun `rejects schema version two exit positions outside the board`() {
        val invalid = LEVEL_V2_JSON.replace("\"position\": 6", "\"position\": 8")
        val error = assertFailsWith<IllegalArgumentException> {
            LevelRepository().parse(invalid)
        }
        assertTrue(error.message?.contains("position is outside") == true)
    }

    private fun configuration(level: com.traffic.escape.compat.model.LevelDefinition): String =
        buildString {
            append("${level.board.rows}x${level.board.columns}|")
            append(level.exits.map { "${it.side}:${it.position}" }.sorted().joinToString(","))
            append("|")
            append(
                level.vehicles
                    .map { "${it.orientation}:${it.length}:${it.row}:${it.column}:${it.id == level.targetVehicleId}" }
                    .sorted()
                    .joinToString(",")
            )
        }

    private companion object {
        const val LEVEL_JSON = """
            {
              "schemaVersion": 1,
              "levelId": "level-1",
              "title": "Level 1",
              "board": {"rows": 6, "columns": 6},
              "exit": {"side": "RIGHT", "index": 2},
              "targetVehicleId": "target",
              "vehicles": [
                {"id": "target", "orientation": "HORIZONTAL", "length": 2, "row": 2, "column": 0},
                {"id": "blocker", "orientation": "VERTICAL", "length": 2, "row": 2, "column": 3}
              ]
            }
        """

        const val LEVEL_V2_JSON = """
            {
              "schemaVersion": 2,
              "levelId": "four-exits",
              "title": "Four Exits",
              "board": {
                "rows": 8,
                "columns": 8,
                "exits": [
                  {"side": "LEFT", "position": 4},
                  {"side": "RIGHT", "position": 4},
                  {"side": "TOP", "position": 2},
                  {"side": "BOTTOM", "position": 6}
                ]
              },
              "targetVehicleId": "target",
              "vehicles": [
                {"id": "target", "orientation": "HORIZONTAL", "length": 2, "row": 4, "column": 2}
              ]
            }
        """
    }
}
