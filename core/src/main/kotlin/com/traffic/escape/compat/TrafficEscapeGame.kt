package com.traffic.escape.compat

import com.badlogic.gdx.Game
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.assets.AssetManager
import com.badlogic.gdx.graphics.Texture
import com.traffic.escape.compat.audio.AudioAssetCatalog
import com.traffic.escape.compat.audio.GameAudioManager
import com.traffic.escape.compat.audio.PreferencesAudioSettingsStore
import com.traffic.escape.compat.data.LevelProgressRepository
import com.traffic.escape.compat.data.PreferencesLevelProgressStore
import com.traffic.escape.compat.data.LevelRepository
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.screens.HomeScreen
import com.traffic.escape.compat.screens.LevelLoadingScreen
import com.traffic.escape.compat.screens.LevelSelectionScreen
import com.traffic.escape.compat.screens.GameScreen
import com.traffic.escape.compat.screens.PauseScreen
import com.traffic.escape.compat.screens.ScreenNavigation
import com.traffic.escape.compat.screens.ScreenRoute
import com.traffic.escape.compat.screens.SettingsScreen
import com.traffic.escape.compat.screens.VictoryScreen
import com.traffic.escape.compat.solver.BfsSolver
import com.traffic.escape.compat.solver.SolverResult
import com.traffic.escape.compat.ui.EffectAssetCatalog
import com.traffic.escape.compat.ui.CarSpriteCatalog
import com.traffic.escape.compat.ui.EnvironmentSpriteCatalog
import com.traffic.escape.compat.ui.PedestrianAssetCatalog
import com.traffic.escape.compat.ui.PedestrianFrameSet
import com.traffic.escape.compat.ui.CityDecorationLayout
import com.traffic.escape.compat.ui.UiAssetCatalog
import java.util.concurrent.Executors

class TrafficEscapeGame : Game() {
    private lateinit var assetManager: AssetManager
    private lateinit var effectTextures: Map<String, com.badlogic.gdx.graphics.Texture>
    private lateinit var carTextures: Map<String, Texture>
    private lateinit var environmentTextures: Map<String, com.badlogic.gdx.graphics.Texture>
    private lateinit var pedestrianFrames: PedestrianFrameSet
    private lateinit var uiTextures: Map<String, com.badlogic.gdx.graphics.Texture>
    private lateinit var levels: List<LevelDefinition>
    private lateinit var progress: LevelProgressRepository
    private val navigation = ScreenNavigation()
    private val layoutExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "city-layout-worker").apply { isDaemon = true }
    }
    private var gameplayScreen: GameScreen? = null
    @Volatile
    private var preparationGeneration = 0L
    @Volatile
    private var preparationPending = false
    lateinit var audioManager: GameAudioManager
        private set

    override fun create() {
        assetManager = AssetManager()
        AudioAssetCatalog.queue(assetManager)
        val queuedCarSpritePaths = CarSpriteCatalog.queue(assetManager) { path ->
            Gdx.files.internal(path).exists().also { available ->
                if (!available) {
                    Gdx.app.error(
                        "CarSpriteCatalog",
                        "Missing car sprite '$path'; a placeholder will be rendered."
                    )
                }
            }
        }
        EffectAssetCatalog.queue(assetManager)
        EnvironmentSpriteCatalog.queue(assetManager)
        PedestrianAssetCatalog.queue(assetManager)
        UiAssetCatalog.queue(assetManager)
        assetManager.finishLoading()
        audioManager = GameAudioManager(assetManager, PreferencesAudioSettingsStore())
        carTextures = CarSpriteCatalog.loadedTextures(assetManager, queuedCarSpritePaths)
        effectTextures = EffectAssetCatalog.loadedTextures(assetManager)
        environmentTextures = EnvironmentSpriteCatalog.loadedTextures(assetManager)
        pedestrianFrames = PedestrianAssetCatalog.frameRegions(
            PedestrianAssetCatalog.loadedTextures(assetManager)
        )
        uiTextures = UiAssetCatalog.loadedTextures(assetManager)
        levels = LevelRepository().loadAll(Gdx.files.internal("levels"))
        progress = LevelProgressRepository(PreferencesLevelProgressStore())
        showHome(push = false)
    }

    override fun dispose() {
        preparationGeneration++
        preparationPending = false
        layoutExecutor.shutdownNow()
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
            SettingsScreen(uiTextures, environmentTextures, audioManager) { returnToPreviousRoute() },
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
        if (preparationPending) return
        val generation = preparationGeneration + 1
        preparationGeneration = generation
        preparationPending = true
        val pixelWidth = Gdx.graphics.width.coerceAtLeast(1)
        val pixelHeight = Gdx.graphics.height.coerceAtLeast(1)
        val density = Gdx.graphics.density.coerceAtLeast(1f)
        val pushLoading = navigation.current != ScreenRoute.VICTORY
        val viewportSizes = listOf(
            pixelWidth to pixelHeight,
            pixelHeight to pixelWidth
        ).distinct()

        Gdx.app.postRunnable {
            if (generation != preparationGeneration || !preparationPending) return@postRunnable
            showScreen(
                ScreenRoute.LOADING,
                LevelLoadingScreen { cancelLevelPreparation(generation) },
                push = pushLoading
            )
        }

        layoutExecutor.execute {
            try {
                val optimalMoves = level.optimalMoveCount ?: when (val result = BfsSolver().solve(level)) {
                    is SolverResult.Solved -> result.solution.size
                    else -> error("Level '${level.id}' has no verified solution: $result")
                }
                check(optimalMoves > 0) { "Level '${level.id}' has an empty solution." }
                val preparedScenes = viewportSizes.map { (width, height) ->
                    CityDecorationLayout.prepare(level, width, height, density)
                }
                if (!layoutExecutor.isShutdown) {
                    Gdx.app.postRunnable {
                        if (generation != preparationGeneration || !preparationPending) return@postRunnable
                        preparationPending = false
                        progress.selectLevel(level.id)
                        val game = GameScreen(
                            level = level,
                            carTextures = carTextures,
                            effectTextures = effectTextures,
                            environmentTextures = environmentTextures,
                            pedestrianFrames = pedestrianFrames,
                            audioManager = audioManager,
                            uiTextures = uiTextures,
                            progress = progress,
                            optimalMoveCount = optimalMoves,
                            preparedScenes = preparedScenes,
                            onPauseRequest = { showPause() },
                            onVictory = { completion ->
                                showVictory(level, completion, optimalMoves)
                            }
                        )
                        gameplayScreen = game
                        showScreen(ScreenRoute.GAMEPLAY, game, push = false)
                    }
                }
            } catch (failure: Exception) {
                if (!layoutExecutor.isShutdown) {
                    Gdx.app.postRunnable {
                        if (generation != preparationGeneration) return@postRunnable
                        Gdx.app.error(
                            "TrafficEscapeGame",
                            "Failed to prepare level '${level.id}'.",
                            failure
                        )
                        (screen as? LevelLoadingScreen)?.showError()
                    }
                }
            }
        }
    }

    private fun cancelLevelPreparation(generation: Long) {
        if (generation != preparationGeneration) return
        preparationGeneration++
        preparationPending = false
        Gdx.app.postRunnable {
            if (navigation.current == ScreenRoute.LOADING) returnToPreviousRoute()
        }
    }

    private fun showVictory(
        level: LevelDefinition,
        completion: com.traffic.escape.compat.model.LevelCompletionStats,
        optimalMoves: Int
    ) {
        val stars = LevelProgressRepository.starsForMoves(completion.moves, optimalMoves)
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
                level,
                completion,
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
            ScreenRoute.LOADING -> showHome(push = false)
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
