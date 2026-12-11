package com.traffic.escape.compat

import com.badlogic.gdx.files.FileHandle
import com.traffic.escape.compat.data.LevelRepository
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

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
    fun `parses schema version two exits from board configuration`() {
        val level = LevelRepository().parse(LEVEL_V2_JSON)
        assertEquals(2, level.schemaVersion)
        assertEquals(8, level.board.rows)
        assertEquals(listOf("LEFT", "RIGHT", "TOP", "BOTTOM"), level.exits.map { it.side.name })
        assertEquals(listOf(4, 4, 2, 6), level.exits.map { it.position })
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
        assertEquals(true, error.message?.contains("overlap"))
    }

    @Test
    fun `rejects unsupported level schema versions`() {
        val unsupported = LEVEL_JSON.replace("\"schemaVersion\": 1", "\"schemaVersion\": 3")
        val error = assertFailsWith<IllegalArgumentException> {
            LevelRepository().parse(unsupported)
        }
        assertEquals(true, error.message?.contains("Unsupported level schema version"))
    }

    @Test
    fun `rejects schema version two exit positions outside the board`() {
        val invalid = LEVEL_V2_JSON.replace("\"position\": 6", "\"position\": 8")
        val error = assertFailsWith<IllegalArgumentException> {
            LevelRepository().parse(invalid)
        }
        assertEquals(true, error.message?.contains("position is outside"))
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
