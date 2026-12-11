package com.traffic.escape.compat

import com.badlogic.gdx.Game
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.assets.AssetManager
import com.traffic.escape.compat.audio.AudioAssetCatalog
import com.traffic.escape.compat.audio.GameAudioManager
import com.traffic.escape.compat.audio.PreferencesAudioSettingsStore
import com.traffic.escape.compat.data.LevelProgressRepository
import com.traffic.escape.compat.data.PreferencesLevelProgressStore
import com.traffic.escape.compat.data.LevelRepository
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.screens.HomeScreen
import com.traffic.escape.compat.screens.LevelSelectionScreen
import com.traffic.escape.compat.screens.GameScreen
import com.traffic.escape.compat.screens.PauseScreen
import com.traffic.escape.compat.screens.ScreenNavigation
import com.traffic.escape.compat.screens.ScreenRoute
import com.traffic.escape.compat.screens.SettingsScreen
import com.traffic.escape.compat.screens.VictoryScreen
import com.traffic.escape.compat.solver.BfsSolver
import com.traffic.escape.compat.solver.SolverResult
import com.traffic.escape.compat.ui.CarSpriteCatalog
import com.traffic.escape.compat.ui.EffectAssetCatalog
import com.traffic.escape.compat.ui.EnvironmentSpriteCatalog
import com.traffic.escape.compat.ui.PedestrianAssetCatalog
import com.traffic.escape.compat.ui.RoadTileCatalog
import com.traffic.escape.compat.ui.UiAssetCatalog

class TrafficEscapeGame : Game() {
    private lateinit var assetManager: AssetManager
    private lateinit var carTextures: Map<String, com.badlogic.gdx.graphics.Texture>
    private lateinit var effectTextures: Map<String, com.badlogic.gdx.graphics.Texture>
    private lateinit var pedestrianFrames: com.traffic.escape.compat.ui.PedestrianFrameSet
    private lateinit var roadTextures: Map<String, com.badlogic.gdx.graphics.Texture>
    private lateinit var environmentTextures: Map<String, com.badlogic.gdx.graphics.Texture>
    private lateinit var uiTextures: Map<String, com.badlogic.gdx.graphics.Texture>
    private lateinit var levels: List<LevelDefinition>
    private lateinit var progress: LevelProgressRepository
    private val navigation = ScreenNavigation()
    private var gameplayScreen: GameScreen? = null
    lateinit var audioManager: GameAudioManager
        private set

    override fun create() {
        assetManager = AssetManager()
        AudioAssetCatalog.queue(assetManager)
        CarSpriteCatalog.queue(assetManager)
        EffectAssetCatalog.queue(assetManager)
        PedestrianAssetCatalog.queue(assetManager)
        RoadTileCatalog.queue(assetManager)
        EnvironmentSpriteCatalog.queue(assetManager)
        UiAssetCatalog.queue(assetManager)
        assetManager.finishLoading()
        audioManager = GameAudioManager(assetManager, PreferencesAudioSettingsStore())
        carTextures = CarSpriteCatalog.loadedTextures(assetManager)
        effectTextures = EffectAssetCatalog.loadedTextures(assetManager)
        val pedestrianTextures = PedestrianAssetCatalog.loadedTextures(assetManager)
        pedestrianFrames = PedestrianAssetCatalog.frameRegions(pedestrianTextures)
        roadTextures = RoadTileCatalog.loadedTextures(assetManager)
        environmentTextures = EnvironmentSpriteCatalog.loadedTextures(assetManager)
        uiTextures = UiAssetCatalog.loadedTextures(assetManager)
        levels = LevelRepository().loadAll(Gdx.files.internal("levels"))
        progress = LevelProgressRepository(PreferencesLevelProgressStore())
        showHome(push = false)
    }

    override fun dispose() {
        screen?.dispose()
        if (gameplayScreen !== screen) gameplayScreen?.dispose()
        if (::audioManager.isInitialized) audioManager.dispose()
        if (::assetManager.isInitialized) assetManager.dispose()
    }

    override fun render() {
        if (::audioManager.isInitialized) audioManager.update(Gdx.graphics.deltaTime.coerceAtMost(0.05f))
        super.render()
    }

    override fun pause() {
        super.pause()
        if (::audioManager.isInitialized) audioManager.pause()
    }

    override fun resume() {
        super.resume()
        if (::audioManager.isInitialized && !navigation.isGameplayPaused) audioManager.resume()
    }

    private fun showHome(push: Boolean = true) {
        audioManager.stopMusic()
        val oldGame = gameplayScreen
        gameplayScreen = null
        if (oldGame != null && oldGame !== screen) oldGame.dispose()
        if (push) navigation.goHome()
        showScreen(
            ScreenRoute.HOME,
            HomeScreen(
                uiTextures,
                environmentTextures,
                carTextures,
                onPlay = { openCurrentLevel() },
                onLevels = { showLevels() },
                onSettings = { showSettings() }
            ),
            push = false
        )
    }

    private fun showLevels(push: Boolean = true) {
        showScreen(
            ScreenRoute.LEVELS,
            LevelSelectionScreen(
                uiTextures,
                environmentTextures,
                carTextures,
                levels,
                progress,
                onSelect = { startLevel(it) },
                onBack = { returnToPreviousRoute() }
            ),
            push
        )
    }

    private fun showSettings(push: Boolean = true) {
        showScreen(
            ScreenRoute.SETTINGS,
            SettingsScreen(uiTextures, environmentTextures, carTextures, audioManager) { returnToPreviousRoute() },
            push
        )
    }

    private fun showPause(push: Boolean = true) {
        audioManager.pause()
        showScreen(
            ScreenRoute.PAUSE,
            PauseScreen(
                uiTextures,
                environmentTextures,
                carTextures,
                onResume = { resumeGame() },
                onRestart = {
                    resumeGame()
                    gameplayScreen?.restartFromPause()
                },
                onSettings = { showSettings() },
                onHome = { showHome() }
            ),
            push,
            preserveGameplay = true
        )
    }

    private fun resumeGame() {
        val game = gameplayScreen ?: return showHome()
        navigation.back()
        audioManager.resume()
        showScreen(ScreenRoute.GAMEPLAY, game, push = false, preserveGameplay = true)
    }

    private fun openCurrentLevel() {
        val current = progress.currentLevelId()
        val index = levels.indexOfFirst { it.id == current }
        val selected = if (index >= 0 && progress.isUnlocked(levels.map { it.id }, index)) {
            levels[index]
        } else {
            levels.first()
        }
        startLevel(selected)
    }

    private fun startLevel(level: LevelDefinition) {
        progress.selectLevel(level.id)
        val optimalMoves = when (val result = BfsSolver().solve(level)) {
            is SolverResult.Solved -> result.solution.size
            else -> error("Level '${level.id}' has no verified solution: $result")
        }
        check(optimalMoves > 0) { "Level '${level.id}' has an empty solution." }
        val game = GameScreen(
            level = level,
            carTextures = carTextures,
            effectTextures = effectTextures,
            audioManager = audioManager,
            pedestrianFrames = pedestrianFrames,
            roadTextures = roadTextures,
            environmentTextures = environmentTextures,
            uiTextures = uiTextures,
            optimalMoveCount = optimalMoves,
            onPauseRequest = { showPause() },
            onVictory = { moves -> showVictory(level, moves, optimalMoves) }
        )
        gameplayScreen = game
        showScreen(ScreenRoute.GAMEPLAY, game, push = navigation.current != ScreenRoute.VICTORY)
    }

    private fun showVictory(level: LevelDefinition, moves: Int, optimalMoves: Int) {
        val stars = LevelProgressRepository.starsForMoves(moves, optimalMoves)
        progress.recordCompletion(level.id, stars)
        val currentIndex = levels.indexOfFirst { it.id == level.id }
        val next = levels.getOrNull(currentIndex + 1)?.takeIf {
            progress.isUnlocked(levels.map { candidate -> candidate.id }, currentIndex + 1)
        }
        gameplayScreen = null
        navigation.replace(ScreenRoute.VICTORY)
        showScreen(
            ScreenRoute.VICTORY,
            VictoryScreen(
                uiTextures,
                environmentTextures,
                carTextures,
                level,
                moves,
                stars,
                nextAvailable = next != null,
                onReplay = { startLevel(level) },
                onNext = { next?.let(::startLevel) },
                onHome = { showHome() }
            ),
            push = false
        )
    }

    private fun returnToPreviousRoute() {
        when (navigation.back()) {
            ScreenRoute.HOME -> showHome(push = false)
            ScreenRoute.LEVELS -> showLevels(push = false)
            ScreenRoute.PAUSE -> showPause(push = false)
            ScreenRoute.GAMEPLAY -> {
                audioManager.resume()
                gameplayScreen?.let { showScreen(ScreenRoute.GAMEPLAY, it, push = false, preserveGameplay = true) }
                    ?: showHome(push = false)
            }
            ScreenRoute.VICTORY -> showHome(push = false)
            ScreenRoute.SETTINGS -> showHome(push = false)
        }
    }

    private fun showScreen(
        route: ScreenRoute,
        next: com.badlogic.gdx.Screen,
        push: Boolean,
        preserveGameplay: Boolean = false
    ) {
        if (push) navigation.navigate(route) else navigation.replace(route)
        val previous = screen
        setScreen(next)
        if (previous != null && previous !== next && !(preserveGameplay && previous === gameplayScreen)) {
            previous.dispose()
        }
    }
}
