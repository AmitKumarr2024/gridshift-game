package com.traffic.escape.compat

import com.badlogic.gdx.files.FileHandle
import java.io.File
import com.traffic.escape.compat.engine.BoardValidator
import com.traffic.escape.compat.engine.ClearanceTimer
import com.traffic.escape.compat.engine.LevelVictoryTrigger
import com.traffic.escape.compat.engine.MoveCounter
import com.traffic.escape.compat.engine.MoveResult
import com.traffic.escape.compat.engine.MovementOutcome
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.engine.TapExitController
import com.traffic.escape.compat.engine.TapExitResult
import com.traffic.escape.compat.data.LevelRepository
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Move
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.solver.BfsSolver
import com.traffic.escape.compat.solver.DifficultyCategory
import com.traffic.escape.compat.solver.LevelDifficultyAnalyzer
import com.traffic.escape.compat.solver.SolverResult
import com.traffic.escape.compat.ui.ActiveExitDrive
import com.traffic.escape.compat.ui.ExitDrivePath
import com.traffic.escape.compat.ui.ExitDriveSafety
import com.traffic.escape.compat.ui.ExitDriveSequence
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.PedestrianLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PuzzleEngineTest {
    @Test
    fun `initial placement is valid`() {
        assertTrue(BoardValidator.validate(initialLevel()).isValid)
    }

    @Test
    fun `out of bounds vehicle is rejected`() {
        val level = initialLevel().copy(
            vehicles = listOf(initialLevel().vehicles[0].copy(column = 5), initialLevel().vehicles[1])
        )
        assertTrue(BoardValidator.validate(level).errors.any { "outside the board" in it })
    }

    @Test
    fun `overlapping vehicles are rejected`() {
        val level = initialLevel().copy(
            vehicles = listOf(initialLevel().vehicles[0], initialLevel().vehicles[1].copy(column = 1))
        )
        assertTrue(BoardValidator.validate(level).errors.any { "overlap" in it })
    }

    @Test
    fun `invalid target orientation is rejected`() {
        val level = initialLevel().copy(
            vehicles = initialLevel().vehicles.map {
                if (it.id == "target") it.copy(orientation = Orientation.VERTICAL) else it
            }
        )
        assertTrue(BoardValidator.validate(level).errors.any { "align with an exit on its front side" in it })
    }

    @Test
    fun `target not aligned with exit is rejected`() {
        val level = initialLevel().copy(exits = listOf(Exit(ExitSide.RIGHT, 3)))
        assertTrue(BoardValidator.validate(level).errors.any { "align with an exit" in it })
    }

    @Test
    fun `configured square board sizes validate and BFS solves using their dimensions`() {
        listOf(6, 8, 10, 12).forEach { size ->
            val level = initialLevel(size)
            assertTrue(BoardValidator.validate(level).isValid, "Expected ${size}x$size to validate.")
            val engine = PuzzleEngine(level)
            assertEquals(4, engine.occupiedCells(engine.initialState).size)

            val solved = assertIs<SolverResult.Solved>(BfsSolver().solve(level))
            assertEquals(2, solved.solution.size, "Expected a two-slide solution on ${size}x$size.")
            assertTrue(solved.solution.last().escapes)
            assertEquals(2, LevelDifficultyAnalyzer().analyze(level).shortestSolutionMoves)
        }
    }

    @Test
    fun `rectangular board validates and BFS solves with all four exits present`() {
        val level = rectangularLevel()
        assertTrue(BoardValidator.validate(level).isValid)
        val engine = PuzzleEngine(level)
        assertEquals(12, engine.occupiedCells(engine.initialState).size)
        val solved = assertIs<SolverResult.Solved>(BfsSolver().solve(level))
        assertEquals(2, solved.solution.size)
        assertEquals("blocker", solved.solution.first().vehicleId)
        assertTrue(solved.solution.first().deltaCells != 0)
        assertEquals(Move("target", 8, escapes = true), solved.solution.last())
        assertTrue(solved.solution.last().escapes)
        val afterBlockerSlide = assertIs<MoveResult.Success>(
            engine.applyMove(engine.initialState, solved.solution.first())
        )
        assertTrue(engine.canTargetEscape(afterBlockerSlide.state))
        assertEquals(2, LevelDifficultyAnalyzer().analyze(level).shortestSolutionMoves)
    }

    @Test
    fun `rectangular exit indexes are validated against their respective dimensions`() {
        val level = rectangularLevel()
        assertTrue(
            BoardValidator.validate(initialLevel().copy(exits = emptyList())).errors.any { "at least one exit" in it }
        )
        val invalidRowExit = level.copy(exits = listOf(Exit(ExitSide.LEFT, level.board.rows)))
        assertTrue(BoardValidator.validate(invalidRowExit).errors.any { "position is outside" in it })
        val invalidColumnExit = level.copy(exits = listOf(Exit(ExitSide.TOP, level.board.columns)))
        assertTrue(BoardValidator.validate(invalidColumnExit).errors.any { "position is outside" in it })
    }

    @Test
    fun `target escapes through each matching exit direction`() {
        ExitSide.entries.forEach { side ->
            val level = exitLevel(side)
            val engine = PuzzleEngine(level)
            val escapeMove = engine.targetEscapeMoves(engine.initialState).single()
            val expectedDelta = when (side) {
                ExitSide.LEFT, ExitSide.TOP -> -4
                ExitSide.RIGHT, ExitSide.BOTTOM -> 4
            }
            assertEquals(expectedDelta, escapeMove.deltaCells)

            val escaped = assertIs<MoveResult.Success>(engine.applyMove(engine.initialState, escapeMove))
            assertTrue(escaped.state.targetEscaped)
        }
    }

    @Test
    fun `target escape is blocked by a vehicle at every exit side`() {
        ExitSide.entries.forEach { side ->
            val open = exitLevel(side)
            val blocker = when (side) {
                ExitSide.LEFT -> Vehicle("blocker", Orientation.HORIZONTAL, 2, 3, 0)
                ExitSide.RIGHT -> Vehicle("blocker", Orientation.HORIZONTAL, 2, 3, 6)
                ExitSide.TOP -> Vehicle("blocker", Orientation.VERTICAL, 2, 0, 3)
                ExitSide.BOTTOM -> Vehicle("blocker", Orientation.VERTICAL, 2, 6, 3)
            }
            val level = open.copy(
                exits = ExitSide.entries.map { Exit(it, 3) },
                vehicles = open.vehicles + blocker
            )
            val engine = PuzzleEngine(level)
            assertTrue(engine.targetEscapeMoves(engine.initialState).isEmpty(), "$side exit should be obstructed.")
        }
    }

    @Test
    fun `target cannot align with an exit on the wrong axis`() {
        val level = initialLevel().copy(exits = listOf(Exit(ExitSide.TOP, 0)))
        assertTrue(BoardValidator.validate(level).errors.any { "align with an exit" in it })
    }

    @Test
    fun `invalid escape direction and distance are rejected`() {
        val level = exitLevel(ExitSide.LEFT)
        val engine = PuzzleEngine(level)
        assertIs<MoveResult.Failure>(
            engine.applyMove(engine.initialState, Move("target", 4, escapes = true))
        )
        assertIs<MoveResult.Failure>(
            engine.applyMove(engine.initialState, Move("target", -3, escapes = true))
        )
    }

    @Test
    fun `horizontal and vertical vehicles move in both directions`() {
        val engine = PuzzleEngine(openLevel())
        val state = engine.initialState
        assertIs<MoveResult.Success>(engine.applyMove(state, Move("horizontal", 2)))
        assertIs<MoveResult.Success>(engine.applyMove(state, Move("horizontal", -1)))
        assertIs<MoveResult.Success>(engine.applyMove(state, Move("vertical", 1)))
        assertIs<MoveResult.Success>(engine.applyMove(state, Move("vertical", -2)))
    }

    @Test
    fun `movement distance stops at blockers and board boundary`() {
        val engine = PuzzleEngine(initialLevel())
        assertEquals(1, engine.maxMovementDistance(engine.initialState, "target", 1))
        assertEquals(0, engine.maxMovementDistance(engine.initialState, "target", -1))
        assertEquals(2, engine.maxMovementDistance(engine.initialState, "blocker", 1))
    }

    @Test
    fun `blocked movement is rejected without changing state`() {
        val engine = PuzzleEngine(initialLevel())
        val original = engine.initialState
        val result = engine.applyMove(original, Move("target", 2))
        assertIs<MoveResult.Failure>(result)
        assertEquals(listOf(Position(2, 3), Position(2, 0)), original.positions)
    }

    @Test
    fun `no-op movement is rejected`() {
        val engine = PuzzleEngine(initialLevel())
        assertIs<MoveResult.Failure>(engine.applyMove(engine.initialState, Move("target", 0)))
    }

    @Test
    fun `invalid vehicle identifier is rejected`() {
        val engine = PuzzleEngine(initialLevel())
        assertIs<MoveResult.Failure>(engine.applyMove(engine.initialState, Move("missing", 1)))
    }

    @Test
    fun `move counter counts a multi-cell slide once`() {
        val engine = PuzzleEngine(initialLevel())
        val result = engine.applyMove(engine.initialState, Move("blocker", 2))
        val counter = MoveCounter()
        assertEquals(1, counter.record(result))
    }

    @Test
    fun `move counter does not count no-op or invalid drags`() {
        val engine = PuzzleEngine(initialLevel())
        val counter = MoveCounter()
        assertEquals(0, counter.record(engine.applyMove(engine.initialState, Move("target", 0))))
        assertEquals(0, counter.record(engine.applyMove(engine.initialState, Move("target", 2))))
    }

    @Test
    fun `partially blocked slide records once when applied to last legal cell`() {
        val engine = PuzzleEngine(initialLevel())
        val distance = engine.maxMovementDistance(engine.initialState, "target", 1)
        val result = engine.applyMove(engine.initialState, Move("target", distance))
        val counter = MoveCounter()
        assertIs<MoveResult.Success>(result)
        assertEquals(1, counter.record(result))
    }

    @Test
    fun `target cannot escape while route is blocked`() {
        val engine = PuzzleEngine(initialLevel())
        assertFalse(engine.canTargetEscape(engine.initialState))
        assertIs<MoveResult.Failure>(
            engine.applyMove(engine.initialState, Move("target", 6, escapes = true))
        )
    }

    @Test
    fun `target escape is terminal and counts as one move`() {
        val engine = PuzzleEngine(initialLevel())
        val blockerMove = engine.applyMove(engine.initialState, Move("blocker", 2)) as MoveResult.Success
        assertTrue(engine.canTargetEscape(blockerMove.state))
        val escape = engine.applyMove(blockerMove.state, Move("target", 6, escapes = true))
        assertIs<MoveResult.Success>(escape)
        assertTrue(escape.state.targetEscaped)
        assertIs<MoveResult.Failure>(engine.applyMove(escape.state, Move("blocker", -1)))
        val counter = MoveCounter()
        counter.record(blockerMove)
        assertEquals(2, counter.record(escape))
    }

    @Test
    fun `open parking requires every car to use its configured front exit`() {
        val level = openParkingLevel()
        val engine = PuzzleEngine(level)

        assertTrue(engine.canVehicleExit(engine.initialState, "target", Exit(ExitSide.RIGHT, 2)))
        assertTrue(engine.canVehicleExit(engine.initialState, "vertical", Exit(ExitSide.TOP, 4)))
        assertFalse(engine.canVehicleExit(engine.initialState, "target", Exit(ExitSide.LEFT, 2)))
        assertTrue(engine.exitMoves(engine.initialState).any { it.vehicleId == "target" })
        assertTrue(engine.exitMoves(engine.initialState).any { it.vehicleId == "vertical" })

        val targetMove = engine.exitMoves(engine.initialState).first { it.vehicleId == "target" }
        val afterTarget = assertIs<MoveResult.Success>(engine.applyMove(engine.initialState, targetMove)).state
        assertFalse(engine.isLevelComplete(afterTarget))
        assertEquals(1, engine.clearedVehicleCount(afterTarget))
        val verticalMove = engine.exitMoves(afterTarget).single()
        val completed = assertIs<MoveResult.Success>(engine.applyMove(afterTarget, verticalMove)).state
        assertTrue(engine.isLevelComplete(completed))
        assertEquals(2, engine.clearedVehicleCount(completed))
    }

    @Test
    fun `open parking rejects reverse exits and blocked front paths`() {
        val reverseLevel = openParkingLevel().copy(
            exits = listOf(
                Exit(ExitSide.LEFT, 2),
                Exit(ExitSide.RIGHT, 2),
                Exit(ExitSide.TOP, 4)
            )
        )
        val reverseEngine = PuzzleEngine(reverseLevel)
        assertIs<MoveResult.Failure>(
            reverseEngine.applyMove(reverseEngine.initialState, Move("target", -2, escapes = true))
        )

        val blockedLevel = LevelDefinition(
            id = "blocked-front",
            title = "Blocked Front",
            board = BoardSize(6, 6),
            exits = listOf(Exit(ExitSide.RIGHT, 2), Exit(ExitSide.TOP, 4)),
            targetVehicleId = "target",
            vehicles = listOf(
                Vehicle("target", Orientation.HORIZONTAL, 2, 2, 1, ExitSide.RIGHT),
                Vehicle("blocker", Orientation.VERTICAL, 2, 1, 4, ExitSide.TOP)
            ),
            schemaVersion = 3,
            optimalMoveCount = 2
        )
        val blockedEngine = PuzzleEngine(blockedLevel)
        assertFalse(blockedEngine.canVehicleExit(blockedEngine.initialState, "target", Exit(ExitSide.RIGHT, 2)))
        assertEquals("blocker", blockedEngine.blockingVehicle(blockedEngine.initialState, "target", 1))
        assertTrue(blockedEngine.exitMoves(blockedEngine.initialState).any { it.vehicleId == "blocker" })
    }

    @Test
    fun `tap starts a front exit immediately and keeps occupancy until the car clears`() {
        val level = tapLevel(
            listOf(
                Vehicle("target", Orientation.HORIZONTAL, 2, 4, 0, ExitSide.RIGHT),
                Vehicle("vertical", Orientation.VERTICAL, 2, 0, 5, ExitSide.TOP)
            ),
            listOf(Exit(ExitSide.RIGHT, 4), Exit(ExitSide.TOP, 5))
        )
        val engine = PuzzleEngine(level)
        val controller = TapExitController(engine)
        val initialOccupied = engine.occupiedCells(engine.initialState)

        val firstTap = assertIs<TapExitResult.Started>(controller.tap(engine.initialState, "target"))
        val secondTap = assertIs<TapExitResult.Started>(controller.tap(engine.initialState, "vertical"))
        assertEquals(2, controller.movingVehicleIds.size)
        assertEquals(initialOccupied, engine.occupiedCells(engine.initialState))

        val afterFirstDeparture = controller.markDeparting(engine.initialState, firstTap.move.vehicleId)
        assertFalse(engine.isVehicleCleared(afterFirstDeparture, firstTap.move.vehicleId))
        assertEquals(
            initialOccupied.filterValues { it != firstTap.move.vehicleId },
            engine.occupiedCells(afterFirstDeparture)
        )
        assertFalse(engine.isLevelComplete(afterFirstDeparture))
        val afterFirst = controller.completeExit(afterFirstDeparture, firstTap.move.vehicleId)
        assertEquals(1, engine.clearedVehicleCount(afterFirst))
        assertFalse(engine.isLevelComplete(afterFirst))
        val secondDeparture = controller.markDeparting(afterFirst, secondTap.move.vehicleId)
        val completed = controller.completeExit(secondDeparture, secondTap.move.vehicleId)
        assertTrue(engine.isLevelComplete(completed))
        assertTrue(controller.movingVehicleIds.isEmpty())
    }

    @Test
    fun `repeated pedestrian blocks roll back occupancy and allow unlimited retries`() {
        val level = tapLevel(
            listOf(Vehicle("target", Orientation.HORIZONTAL, 2, 4, 0, ExitSide.RIGHT)),
            listOf(Exit(ExitSide.RIGHT, 4))
        )
        val engine = PuzzleEngine(level)
        val controller = TapExitController(engine)
        val layout = GameLayout.create(400f, 800f, level.board)
        val vehicle = engine.vehicles.single()
        val crossing = PedestrianLayout.crossingMarkings(level, layout).single()
        val occupiedCells = engine.occupiedCells(engine.initialState)
        val victoryTrigger = LevelVictoryTrigger()
        var state = engine.initialState

        repeat(100) {
            val started = assertIs<TapExitResult.Started>(controller.tap(state, "target"))
            assertTrue(started.move.escapes)
            val departing = controller.markDeparting(state, "target")
            val path = ExitDrivePath.create(
                level,
                layout,
                started.exit,
                vehicle,
                state.positions.single()
            )
            val sequence = ExitDriveSequence(path, layout.cellSize * 4f)
            val crossingDistance = (0..10_000)
                .map { path.totalDistance * it / 10_000f }
                .first { crossing.overlapsVehicle(path.poseAt(it), vehicle, layout.cellSize) }
            sequence.advanceToDistance(crossingDistance)
            val drive = ActiveExitDrive("target", vehicle, sequence, crossing)

            assertTrue(departing.departingVehicleIds.contains("target"))
            assertTrue(engine.occupiedCells(departing).isEmpty())
            val impacts = ExitDriveSafety.advance(
                listOf(drive),
                1f / 60f,
                layout.cellSize,
                { _, _ -> true }
            )
            assertEquals(listOf("target"), impacts.map(ActiveExitDrive::vehicleId))
            assertTrue(sequence.isReturningToParking)

            repeat(360) {
                if (!sequence.hasReturnedToParking) {
                    ExitDriveSafety.advance(listOf(drive), 1f / 60f, layout.cellSize)
                }
            }
            assertTrue(sequence.hasReturnedToParking)

            state = controller.cancelExit(departing, "target")
            assertEquals(engine.initialState, state)
            assertTrue(controller.movingVehicleIds.isEmpty())
            assertEquals(occupiedCells, engine.occupiedCells(state))
            assertFalse(
                victoryTrigger.tryTrigger(
                    engine.isLevelComplete(state),
                    controller.movingVehicleIds.isNotEmpty()
                )
            )
        }

        assertIs<TapExitResult.Started>(controller.tap(state, "target"))
    }

    @Test
    fun `repeated blocked taps do not prevent a later legal exit`() {
        val level = tapLevel(
            listOf(
                Vehicle("target", Orientation.HORIZONTAL, 2, 2, 1, ExitSide.RIGHT),
                Vehicle("blocker", Orientation.VERTICAL, 2, 1, 4, ExitSide.TOP)
            ),
            listOf(Exit(ExitSide.RIGHT, 2), Exit(ExitSide.TOP, 4))
        )
        val engine = PuzzleEngine(level)
        val controller = TapExitController(engine)
        val initialOccupancy = engine.occupiedCells(engine.initialState)

        repeat(5) {
            val blocked = assertIs<TapExitResult.Blocked>(controller.tap(engine.initialState, "target"))
            assertEquals("blocker", blocked.blockerId)
            assertEquals(initialOccupancy, engine.occupiedCells(engine.initialState))
        }

        val blockerExit = assertIs<TapExitResult.Started>(controller.tap(engine.initialState, "blocker"))
        val blockerDeparting = controller.markDeparting(engine.initialState, blockerExit.move.vehicleId)
        assertFalse(engine.isVehicleCleared(blockerDeparting, blockerExit.move.vehicleId))
        val afterBlocker = controller.completeExit(blockerDeparting, blockerExit.move.vehicleId)
        assertTrue(engine.occupiedCells(afterBlocker).keys.none { it.column == 4 && it.row in 1..2 })
        assertIs<TapExitResult.Started>(controller.tap(afterBlocker, "target"))
    }

    @Test
    fun `level one blocks a front exit behind the target and accepts a clear side exit`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json"))
        val level = LevelRepository()
            .loadAll(FileHandle(File(source.toURI()).parentFile))
            .single { it.id == "level-1" }
        val engine = PuzzleEngine(level)
        val controller = TapExitController(engine)
        val state = engine.initialState

        assertEquals("h-5-west", engine.occupiedCells(state)[Position(2, 2)])
        assertEquals("target", engine.blockingVehicle(state, "h-5-east", 1))
        val blocked = assertIs<TapExitResult.Blocked>(controller.tap(state, "h-5-east"))
        assertEquals("target", blocked.blockerId)

        assertTrue(engine.exitMoves(state).any { it.vehicleId == "h-5-west" })
        assertTrue(engine.canVehicleExit(state, "h-5-west", Exit(ExitSide.LEFT, 2)))
        assertIs<TapExitResult.Started>(controller.tap(state, "h-5-west"))
    }

    @Test
    fun `vehicles cannot use a rear exit even when the level exposes both sides`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json"))
        val level = LevelRepository()
            .loadAll(FileHandle(File(source.toURI()).parentFile))
            .single { it.id == "level-1" }
        val target = level.vehicles.single { it.id == "target" }
        val singleVehicleLevel = level.copy(
            exits = listOf(Exit(ExitSide.LEFT, 5), Exit(ExitSide.RIGHT, 5)),
            vehicles = listOf(target.copy(row = 5, column = 3))
        )
        val engine = PuzzleEngine(singleVehicleLevel)

        assertFalse(engine.canVehicleExit(engine.initialState, "target", Exit(ExitSide.LEFT, 5)))
        assertTrue(engine.canVehicleExit(engine.initialState, "target", Exit(ExitSide.RIGHT, 5)))
        assertFalse(
            BoardValidator.validate(singleVehicleLevel.copy(exits = listOf(Exit(ExitSide.LEFT, 5)))).isValid
        )
        assertEquals(
            ExitSide.RIGHT,
            requireNotNull(engine.exitForMove(engine.initialState, engine.exitMoves(engine.initialState).single())).side
        )
        val rearExit = engine.applyMove(
            engine.initialState,
            Move("target", -5, escapes = true)
        )
        assertIs<MoveResult.Failure>(rearExit)
        assertEquals(MovementOutcome.IGNORED, rearExit.outcome)
    }

    @Test
    fun `simultaneous exit routes that cross are serialized`() {
        val level = tapLevel(
            listOf(
                Vehicle("target", Orientation.HORIZONTAL, 2, 2, 0, ExitSide.RIGHT),
                Vehicle("vertical", Orientation.VERTICAL, 2, 0, 4, ExitSide.BOTTOM)
            ),
            listOf(Exit(ExitSide.RIGHT, 2), Exit(ExitSide.BOTTOM, 4))
        )
        val engine = PuzzleEngine(level)
        val controller = TapExitController(engine)

        assertIs<TapExitResult.Started>(controller.tap(engine.initialState, "target"))
        assertIs<TapExitResult.Waiting>(controller.tap(engine.initialState, "vertical"))
        assertEquals(setOf("target"), controller.movingVehicleIds)
    }

    @Test
    fun `solver clears every car in an open parking level`() {
        val level = openParkingLevel()
        val result = assertIs<SolverResult.Solved>(BfsSolver().solve(level))
        val engine = PuzzleEngine(level)
        var state = engine.initialState
        result.solution.forEach { move ->
            state = assertIs<MoveResult.Success>(engine.applyMove(state, move)).state
        }
        assertTrue(engine.isLevelComplete(state))
        assertEquals(engine.vehicles.size, engine.clearedVehicleCount(state))
    }

    @Test
    fun `level one completes its solver-validated vehicles and triggers victory exactly once`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json"))
        val level = LevelRepository()
            .loadAll(FileHandle(File(source.toURI()).parentFile))
            .single { it.id == "level-1" }
        val engine = PuzzleEngine(level)
        val controller = TapExitController(engine)
        val victoryTrigger = LevelVictoryTrigger()
        var state = engine.initialState
        var completedExits = 0
        val solution = assertIs<SolverResult.Solved>(BfsSolver().solve(level)).solution

        assertEquals(11, engine.vehicles.size)
        assertEquals(
            listOf(
                "h-2-east:-2",
                "h-2-west:5",
                "h-5-west:-3",
                "h-9-east:2",
                "target:2",
                "h-5-east:5",
                "v-0-center:-2",
                "v-3-center:2",
                "v-6-east:5",
                "v-7-center:3",
                "v-6-west:6"
            ),
            solution.map { "${it.vehicleId}:${it.deltaCells}" }
        )
        assertEquals(12, level.board.rows)
        assertEquals(8, level.board.columns)
        assertEquals(ExitSide.entries.toSet(), level.exits.map { it.side }.toSet())
        assertEquals(level.optimalMoveCount, solution.size)
        assertFalse(victoryTrigger.tryTrigger(true, true))

        solution.forEach { move ->
            if (!move.escapes) {
                state = assertIs<MoveResult.Success>(engine.applyMove(state, move)).state
                return@forEach
            }
            assertEquals(
                engine.vehicles.single { it.id == move.vehicleId }.frontSide,
                engine.exitForMove(state, move)?.side
            )
            val started = assertIs<TapExitResult.Started>(
                controller.tap(state, move.vehicleId, move.deltaCells.compareTo(0))
            )
            assertEquals(move, started.move)
            assertFalse(engine.isLevelComplete(state))
            assertEquals(
                engine.vehicles.filterNot {
                    engine.isVehicleCleared(state, it.id) || it.id in state.departingVehicleIds
                }.sumOf { it.length },
                engine.occupiedCells(state).size
            )

            state = controller.markDeparting(state, move.vehicleId)
            assertEquals(setOf(move.vehicleId), controller.movingVehicleIds)
            assertFalse(engine.isLevelComplete(state))
            assertEquals(
                engine.vehicles.filterNot {
                    engine.isVehicleCleared(state, it.id) || it.id in state.departingVehicleIds
                }.sumOf { it.length },
                engine.occupiedCells(state).size
            )

            state = controller.completeExit(state, move.vehicleId)
            completedExits++
            assertTrue(controller.movingVehicleIds.isEmpty())
            assertEquals(completedExits, engine.clearedVehicleCount(state))
            assertEquals(
                engine.vehicles.filterNot { engine.isVehicleCleared(state, it.id) }
                    .sumOf { it.length },
                engine.occupiedCells(state).size
            )
            assertEquals(
                completedExits == engine.vehicles.size,
                victoryTrigger.tryTrigger(
                    levelComplete = engine.isLevelComplete(state),
                    hasActiveDepartures = controller.movingVehicleIds.isNotEmpty()
                )
            )
        }

        assertEquals(engine.vehicles.size, completedExits)
        assertEquals(engine.vehicles.size, engine.clearedVehicleCount(state))
        assertTrue(engine.isLevelComplete(state))
        assertTrue(engine.occupiedCells(state).isEmpty())
        assertFalse(victoryTrigger.tryTrigger(true, false))
        victoryTrigger.reset()
        assertFalse(victoryTrigger.isTriggered)
        assertTrue(victoryTrigger.tryTrigger(true, false))
    }

    @Test
    fun `victory waits for all departures and triggers exactly once`() {
        val victoryTrigger = LevelVictoryTrigger()

        assertFalse(victoryTrigger.tryTrigger(false, false))
        assertFalse(victoryTrigger.tryTrigger(true, true))
        assertTrue(victoryTrigger.tryTrigger(true, false))
        assertFalse(victoryTrigger.tryTrigger(true, false))
    }

    @Test
    fun `clearance timer spans car moves and stops only after all cars leave`() {
        val timer = ClearanceTimer()
        timer.advance(5f, allCarsHaveLeft = false)
        assertEquals(0L, timer.elapsedMillis())
        assertFalse(timer.isRunning)
        timer.start()
        timer.advance(1f, allCarsHaveLeft = false)
        timer.advance(2f, allCarsHaveLeft = false)
        assertEquals(3_000L, timer.elapsedMillis())
        assertTrue(timer.isRunning)
        timer.advance(1f, allCarsHaveLeft = true)
        assertEquals(4_000L, timer.elapsedMillis())
        assertFalse(timer.isRunning)
        timer.advance(5f, allCarsHaveLeft = false)
        assertEquals(4_000L, timer.elapsedMillis())
    }

    @Test
    fun `move outcomes distinguish accepted blocked ignored and exited actions`() {
        val engine = PuzzleEngine(exitLevel(ExitSide.RIGHT))

        assertEquals(
            MovementOutcome.MOVED,
            engine.applyMove(engine.initialState, Move("target", -1)).outcome
        )
        assertEquals(
            MovementOutcome.BLOCKED,
            engine.applyMove(engine.initialState, Move("target", 20)).outcome
        )
        assertEquals(
            MovementOutcome.IGNORED,
            engine.applyMove(engine.initialState, Move("missing", 1)).outcome
        )
        assertEquals(
            MovementOutcome.EXITED,
            engine.applyMove(engine.initialState, engine.exitMoves(engine.initialState).single()).outcome
        )
    }

    @Test
    fun `BFS returns shortest two-move solution with requested blocker slide`() {
        val result = BfsSolver().solve(initialLevel())
        val solved = assertIs<SolverResult.Solved>(result)
        assertEquals(2, solved.solution.size)
        assertEquals(Move("blocker", 2), solved.solution[0])
        assertEquals(Move("target", 6, escapes = true), solved.solution[1])
    }

    @Test
    fun `BFS solution replays through engine`() {
        val level = initialLevel()
        val solved = assertIs<SolverResult.Solved>(BfsSolver().solve(level))
        val engine = PuzzleEngine(level)
        var state = engine.initialState
        solved.solution.forEach { move ->
            state = assertIs<MoveResult.Success>(engine.applyMove(state, move)).state
        }
        assertTrue(state.targetEscaped)
    }

    @Test
    fun `BFS distinguishes unsolvable level and search limit exhaustion`() {
        val blockedLevel = LevelDefinition(
            id = "blocked",
            title = "Blocked",
            board = BoardSize(6, 6),
            exit = Exit(ExitSide.RIGHT, 2),
            targetVehicleId = "target",
            vehicles = listOf(
                Vehicle("target", Orientation.HORIZONTAL, 2, 2, 0),
                Vehicle("upper-wall", Orientation.VERTICAL, 3, 0, 2),
                Vehicle("lower-wall", Orientation.VERTICAL, 3, 3, 2)
            )
        )
        assertIs<SolverResult.Unsolvable>(BfsSolver().solve(blockedLevel))
        val limited = assertIs<SolverResult.SearchLimitExceeded>(
            BfsSolver(maxStates = 1).solve(initialLevel())
        )
        assertEquals(1, limited.exploredStates)
    }

    @Test
    fun `already escaped state is solved with no additional moves`() {
        val engine = PuzzleEngine(initialLevel())
        val result = BfsSolver().solve(
            initialLevel(),
            engine.initialState.copy(targetEscaped = true)
        )
        val solved = assertIs<SolverResult.Solved>(result)
        assertTrue(solved.solution.isEmpty())
    }

    @Test
    fun `difficulty analyzer reports solution and provisional category`() {
        val report = LevelDifficultyAnalyzer().analyze(initialLevel())
        assertTrue(report.solvable)
        assertEquals(2, report.shortestSolutionMoves)
        assertTrue(report.exploredStates > 0)
        assertTrue(report.generatedMoves > 0)
        assertTrue(report.difficulty != DifficultyCategory.UNKNOWN)
    }

    private fun initialLevel(size: Int = 6) = LevelDefinition(
        id = "level-1",
        title = "Level 1",
        board = BoardSize(size, size),
        exit = Exit(ExitSide.RIGHT, 2),
        targetVehicleId = "target",
        vehicles = listOf(
            Vehicle("target", Orientation.HORIZONTAL, 2, 2, 0),
            Vehicle("blocker", Orientation.VERTICAL, 2, 2, 3)
        )
    )

    private fun rectangularLevel() = LevelDefinition(
        id = "level-1",
        title = "Level 1",
        board = BoardSize(12, 8),
        exits = listOf(
            Exit(ExitSide.LEFT, 0),
            Exit(ExitSide.RIGHT, 5),
            Exit(ExitSide.TOP, 3),
            Exit(ExitSide.BOTTOM, 3)
        ),
        targetVehicleId = "target",
        vehicles = listOf(
            Vehicle("target", Orientation.HORIZONTAL, 2, 5, 0),
            Vehicle("blocker", Orientation.VERTICAL, 3, 4, 3),
            Vehicle("car-a", Orientation.HORIZONTAL, 3, 0, 0),
            Vehicle("car-b", Orientation.VERTICAL, 2, 0, 5),
            Vehicle("car-c", Orientation.HORIZONTAL, 2, 8, 1)
        )
    )

    private fun exitLevel(side: ExitSide): LevelDefinition {
        val target = when (side) {
            ExitSide.LEFT -> Vehicle("target", Orientation.HORIZONTAL, 2, 3, 2, ExitSide.LEFT)
            ExitSide.RIGHT -> Vehicle("target", Orientation.HORIZONTAL, 2, 3, 4, ExitSide.RIGHT)
            ExitSide.TOP -> Vehicle("target", Orientation.VERTICAL, 2, 2, 3, ExitSide.TOP)
            ExitSide.BOTTOM -> Vehicle("target", Orientation.VERTICAL, 2, 4, 3, ExitSide.BOTTOM)
        }
        return LevelDefinition(
            id = "exit-${side.name.lowercase()}",
            title = "Exit ${side.name.lowercase()}",
            board = BoardSize(8, 8),
            exits = listOf(Exit(side, 3)),
            targetVehicleId = target.id,
            vehicles = listOf(target),
            schemaVersion = 3,
            optimalMoveCount = 1
        )
    }

    private fun openLevel() = LevelDefinition(
        id = "open",
        title = "Open",
        board = BoardSize(),
        exit = Exit(ExitSide.RIGHT, 2),
        targetVehicleId = "target",
        vehicles = listOf(
            Vehicle("target", Orientation.HORIZONTAL, 2, 2, 0),
            Vehicle("horizontal", Orientation.HORIZONTAL, 2, 0, 1),
            Vehicle("vertical", Orientation.VERTICAL, 2, 2, 5)
        )
    )

    private fun openParkingLevel() = LevelDefinition(
        id = "open-parking",
        title = "Open Parking",
        board = BoardSize(6, 6),
        exits = listOf(Exit(ExitSide.RIGHT, 2), Exit(ExitSide.TOP, 4)),
        targetVehicleId = "target",
        vehicles = listOf(
            Vehicle("target", Orientation.HORIZONTAL, 2, 2, 0, ExitSide.RIGHT),
            Vehicle("vertical", Orientation.VERTICAL, 2, 0, 4, ExitSide.TOP)
        ),
        schemaVersion = 3,
        optimalMoveCount = 2
    )

    private fun tapLevel(vehicles: List<Vehicle>, exits: List<Exit>) = LevelDefinition(
        id = "tap-exit",
        title = "Tap to Exit",
        board = BoardSize(6, 6),
        exits = exits,
        targetVehicleId = "target",
        vehicles = vehicles,
        schemaVersion = 3,
        optimalMoveCount = vehicles.size
    )
}
