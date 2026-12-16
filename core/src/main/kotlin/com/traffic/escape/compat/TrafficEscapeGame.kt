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
import com.traffic.escape.compat.dev.DeveloperRuntime
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.screens.HomeScreen
import com.traffic.escape.compat.screens.homeProgressSummary
import com.traffic.escape.compat.screens.AboutAction
import com.traffic.escape.compat.screens.AboutActionHandler
import com.traffic.escape.compat.screens.AboutScreen
import com.traffic.escape.compat.screens.NoOpAboutActionHandler
import com.traffic.escape.compat.screens.LevelFailedScreen
import com.traffic.escape.compat.screens.LevelLoadingScreen
import com.traffic.escape.compat.screens.LevelSelectionScreen
import com.traffic.escape.compat.screens.GameScreen
import com.traffic.escape.compat.screens.HowToPlayScreen
import com.traffic.escape.compat.screens.PauseScreen
import com.traffic.escape.compat.screens.ScreenNavigation
import com.traffic.escape.compat.screens.ScreenRoute
import com.traffic.escape.compat.screens.SplashScreen
import com.traffic.escape.compat.screens.StartupLoadingScreen
import com.traffic.escape.compat.screens.SettingsScreen
import com.traffic.escape.compat.screens.VictoryScreen
import com.traffic.escape.compat.solver.BfsSolver
import com.traffic.escape.compat.solver.SolverResult
import com.traffic.escape.compat.settings.NoOpScreenOrientationController
import com.traffic.escape.compat.settings.PreferencesUiSettingsStore
import com.traffic.escape.compat.settings.ScreenOrientation
import com.traffic.escape.compat.settings.ScreenOrientationController
import com.traffic.escape.compat.settings.UiSettingsRepository
import com.traffic.escape.compat.ui.EffectAssetCatalog
import com.traffic.escape.compat.ui.CarSpriteCatalog
import com.traffic.escape.compat.ui.EnvironmentSpriteCatalog
import com.traffic.escape.compat.ui.PedestrianAssetCatalog
import com.traffic.escape.compat.ui.PedestrianFrameSet
import com.traffic.escape.compat.ui.CityDecorationLayout
import com.traffic.escape.compat.ui.ScreenUi
import com.traffic.escape.compat.ui.UiAssetCatalog
import java.util.concurrent.Executors

class TrafficEscapeGame(
    private val orientationController: ScreenOrientationController = NoOpScreenOrientationController,
    private val aboutActionHandler: AboutActionHandler = NoOpAboutActionHandler,
    private val developmentToolsEnabled: Boolean = false
) : Game() {
    private lateinit var assetManager: AssetManager
    private lateinit var effectTextures: Map<String, com.badlogic.gdx.graphics.Texture>
    private lateinit var carTextures: Map<String, Texture>
    private lateinit var environmentTextures: Map<String, com.badlogic.gdx.graphics.Texture>
    private val splashEnvironmentTextures = mutableMapOf<String, Texture>()
    private val startupCarTextures = mutableMapOf<String, Texture>()
    private val startupUiTextures = mutableMapOf<String, Texture>()
    private lateinit var pedestrianFrames: PedestrianFrameSet
    private lateinit var uiTextures: Map<String, com.badlogic.gdx.graphics.Texture>
    private lateinit var queuedCarSpritePaths: Set<String>
    private lateinit var levels: List<LevelDefinition>
    private lateinit var progress: LevelProgressRepository
    private var failedLevel: LevelDefinition? = null
    private val navigation = ScreenNavigation()
    private val layoutExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "city-layout-worker").apply { isDaemon = true }
    }
    private var gameplayScreen: GameScreen? = null
    private var preparedGameplayScreen: GameScreen? = null
    @Volatile
    private var preparationGeneration = 0L
    @Volatile
    private var preparationPending = false
    @Volatile
    private var levelPreparationProgress = 0f
    private var startupAssetsLoaded = false
    private var startupInitialized = false
    private var startupPortraitOverride = false
    lateinit var audioManager: GameAudioManager
        private set
    private lateinit var uiSettings: UiSettingsRepository
    private var developerRuntime: DeveloperRuntime? = null

    override fun create() {
        if (developmentToolsEnabled) developerRuntime = DeveloperRuntime()
        assetManager = AssetManager()
        uiSettings = UiSettingsRepository(PreferencesUiSettingsStore(), orientationController)
        startupPortraitOverride = uiSettings.settings.orientation != ScreenOrientation.Portrait
        if (startupPortraitOverride) orientationController.applyOrientation(ScreenOrientation.Portrait)
        UiAssetCatalog.queue(assetManager)
        AudioAssetCatalog.queue(assetManager)
        queuedCarSpritePaths = CarSpriteCatalog.queue(assetManager) { path ->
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
        showScreen(
            ScreenRoute.HOME,
            SplashScreen(
                uiTextures = visibleTextures(startupUiTextures),
                environmentTextures = visibleTextures(splashEnvironmentTextures),
                carTextures = visibleTextures(startupCarTextures),
                uiSettings = uiSettings,
                splashArtworkReady = {
                    startupUiTextures.containsKey(ScreenUi.SPLASH_SCENE_PATH)
                },
                onReady = {
                    showScreen(
                        ScreenRoute.LOADING,
                        StartupLoadingScreen(
                            uiTextures = visibleTextures(startupUiTextures),
                            environmentTextures = visibleTextures(splashEnvironmentTextures),
                            carTextures = visibleTextures(startupCarTextures),
                            assetProgress = { assetManager.progress },
                            assetsReady = { startupAssetsLoaded },
                            uiSettings = uiSettings,
                            onComplete = {
                                restoreStartupOrientation()
                                initializeLoadedResources()
                                showHome(push = false)
                            }
                        ),
                        push = false
                    )
                }
            ),
            push = false
        )
    }

    private fun initializeLoadedResources() {
        check(!startupInitialized) { "Startup resources have already been initialized." }
        startupInitialized = true
        audioManager = GameAudioManager(assetManager, PreferencesAudioSettingsStore())
        carTextures = visibleTextures(CarSpriteCatalog.loadedTextures(assetManager, queuedCarSpritePaths))
        effectTextures = visibleTextures(EffectAssetCatalog.loadedTextures(assetManager))
        environmentTextures = visibleTextures(EnvironmentSpriteCatalog.loadedTextures(assetManager))
        val pedestrianTextures = visibleTextures(PedestrianAssetCatalog.loadedTextures(assetManager))
        pedestrianFrames = developerRuntime?.textureOverrides?.pedestrianFrames(pedestrianTextures)
            ?: PedestrianAssetCatalog.frameRegions(pedestrianTextures)
        uiTextures = visibleTextures(UiAssetCatalog.loadedTextures(assetManager))
        levels = LevelRepository().loadAll(Gdx.files.internal("levels"))
        progress = LevelProgressRepository(PreferencesLevelProgressStore())
    }

    private fun restoreStartupOrientation() {
        if (!startupPortraitOverride) return
        startupPortraitOverride = false
        orientationController.applyOrientation(uiSettings.settings.orientation)
    }

    override fun dispose() {
        preparationGeneration++
        preparationPending = false
        layoutExecutor.shutdownNow()
        screen?.dispose()
        if (gameplayScreen !== screen) gameplayScreen?.dispose()
        preparedGameplayScreen?.dispose()
        preparedGameplayScreen = null
        developerRuntime?.dispose()
        developerRuntime = null
        if (::audioManager.isInitialized) audioManager.dispose()
        if (::assetManager.isInitialized) assetManager.dispose()
    }

    override fun render() {
        if (::assetManager.isInitialized && !startupAssetsLoaded) {
            startupAssetsLoaded = assetManager.update()
            updateSplashEnvironmentTextures()
        }
        if (::audioManager.isInitialized) audioManager.update(Gdx.graphics.deltaTime.coerceAtMost(0.05f))
        developerRuntime?.let {
            it.processPendingChanges()
            it.installInputProcessor()
        }
        super.render()
        developerRuntime?.renderOverlay(screen?.javaClass?.simpleName ?: "Unknown")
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
                visibleTextures(uiTextures),
                visibleTextures(environmentTextures),
                onPlay = {
                    if (uiSettings.settings.tutorialSeen) openCurrentLevel() else showTutorial()
                },
                onLevels = { showLevels() },
                onSettings = { showSettings() },
                onExit = { Gdx.app.exit() },
                onHowToPlay = { showTutorial() },
                onAbout = { showAbout() },
                onRateUs = {
                    aboutActionHandler.launch(AboutAction.RATE) {
                        Gdx.app.postRunnable { showAbout() }
                    }
                },
                uiSettings = uiSettings,
                progressSummary = homeProgressSummary(levels.map(LevelDefinition::id), progress),
                carTextures = carTextures
            ),
            push = false
        )
    }

    private fun showLevels(push: Boolean = true) {
        showScreen(
            ScreenRoute.LEVELS,
            LevelSelectionScreen(
                visibleTextures(uiTextures),
                visibleTextures(environmentTextures),
                levels,
                progress,
                onSelect = { startLevel(it) },
                onBack = { returnToPreviousRoute() },
                uiSettings = uiSettings
            ),
            push
        )
    }

    private fun showTutorial(push: Boolean = true) {
        uiSettings.markTutorialSeen()
        showScreen(
            ScreenRoute.TUTORIAL,
            HowToPlayScreen(
                visibleTextures(uiTextures),
                visibleTextures(environmentTextures),
                visibleTextures(carTextures),
                onBack = { returnToPreviousRoute() },
                onStartPlaying = { openCurrentLevel() },
                uiSettings = uiSettings
            ),
            push
        )
    }

    private fun showSettings(push: Boolean = true) {
        showScreen(
            ScreenRoute.SETTINGS,
            SettingsScreen(
                visibleTextures(uiTextures),
                visibleTextures(environmentTextures),
                audioManager,
                uiSettings,
                onBack = { returnToPreviousRoute() },
                onAbout = { showAbout() }
            ),
            push
        )
    }

    private fun showAbout(push: Boolean = true) {
        showScreen(
            ScreenRoute.ABOUT,
            AboutScreen(
                visibleTextures(uiTextures),
                visibleTextures(environmentTextures),
                uiSettings,
                aboutActionHandler,
                onBack = { returnToPreviousRoute() }
            ),
            push
        )
    }

    private fun showPause(push: Boolean = true) {
        audioManager.pause()
        showScreen(
            ScreenRoute.PAUSE,
            PauseScreen(
                visibleTextures(uiTextures),
                visibleTextures(environmentTextures),
                onResume = { resumeGame() },
                onRestart = {
                    resumeGame()
                    gameplayScreen?.restartFromPause()
                },
                onSettings = { showSettings() },
                onHome = { showHome() },
                uiSettings = uiSettings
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
        check(startupAssetsLoaded && startupInitialized) {
            "Cannot start a level before startup assets are loaded."
        }
        if (preparationPending) return
        val generation = preparationGeneration + 1
        preparationGeneration = generation
        preparationPending = true
        levelPreparationProgress = 0f
        val pixelWidth = Gdx.graphics.width.coerceAtLeast(1)
        val pixelHeight = Gdx.graphics.height.coerceAtLeast(1)
        val density = Gdx.graphics.density.coerceAtLeast(1f)
        val pushLoading = navigation.current != ScreenRoute.VICTORY
        val viewportSizes = listOf(
            pixelWidth to pixelHeight,
            pixelHeight to pixelWidth
        ).distinct()

        val loadingScreen = LevelLoadingScreen(
            visibleTextures(uiTextures),
            visibleTextures(environmentTextures),
            onCancel = { cancelLevelPreparation(generation) },
            uiSettings = uiSettings,
            carTextures = visibleTextures(carTextures),
            progress = { levelPreparationProgress },
            onComplete = {
                if (generation == preparationGeneration && preparationPending) {
                    val game = checkNotNull(preparedGameplayScreen) {
                        "Level loading completed before gameplay was prepared."
                    }
                    preparedGameplayScreen = null
                    preparationPending = false
                    gameplayScreen = game
                    showScreen(ScreenRoute.GAMEPLAY, game, push = false)
                }
            }
        )
        Gdx.app.postRunnable {
            if (generation != preparationGeneration || !preparationPending) return@postRunnable
            showScreen(ScreenRoute.LOADING, loadingScreen, push = pushLoading)
        }

        layoutExecutor.execute {
            try {
                updateLevelPreparationProgress(generation, 0.08f)
                val optimalMoves = level.optimalMoveCount ?: when (val result = BfsSolver().solve(level)) {
                    is SolverResult.Solved -> result.solution.size
                    else -> error("Level '${level.id}' has no verified solution: $result")
                }
                check(optimalMoves > 0) { "Level '${level.id}' has an empty solution." }
                updateLevelPreparationProgress(generation, 0.55f)
                val preparedScenes = viewportSizes.mapIndexed { index, (width, height) ->
                    val scene = CityDecorationLayout.prepare(level, width, height, density)
                    updateLevelPreparationProgress(
                        generation,
                        0.55f + 0.4f * (index + 1f) / viewportSizes.size
                    )
                    scene
                }
                if (!layoutExecutor.isShutdown) {
                    Gdx.app.postRunnable {
                        if (generation != preparationGeneration || !preparationPending) return@postRunnable
                        updateLevelPreparationProgress(generation, 1f)
                        progress.selectLevel(level.id)
                        val game = GameScreen(
                            level = level,
                            carTextures = visibleTextures(carTextures),
                            effectTextures = visibleTextures(effectTextures),
                            environmentTextures = visibleTextures(environmentTextures),
                            pedestrianFrames = pedestrianFrames,
                            audioManager = audioManager,
                            uiTextures = visibleTextures(uiTextures),
                            progress = progress,
                            optimalMoveCount = optimalMoves,
                            preparedScenes = preparedScenes,
                            onPauseRequest = { showPause() },
                            onVictory = { completion ->
                                showVictory(level, completion, optimalMoves)
                            },
                            onFailure = { showFailure(level) },
                            uiSettings = uiSettings
                        )
                        preparedGameplayScreen = game
                        updateLevelPreparationProgress(generation, 1f)
                        loadingScreen.markPrepared()
                    }
                }
            } catch (failure: Exception) {
                if (!layoutExecutor.isShutdown) {
                    Gdx.app.postRunnable {
                        if (generation != preparationGeneration) return@postRunnable
                        preparationPending = false
                        levelPreparationProgress = 0f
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
        levelPreparationProgress = 0f
        preparedGameplayScreen?.dispose()
        preparedGameplayScreen = null
        Gdx.app.postRunnable {
            if (navigation.current == ScreenRoute.LOADING) returnToPreviousRoute()
        }
    }

    private fun updateLevelPreparationProgress(generation: Long, progressValue: Float) {
        if (generation == preparationGeneration && preparationPending) {
            levelPreparationProgress = progressValue.coerceIn(0f, 1f)
        }
    }

    private fun showVictory(
        level: LevelDefinition,
        completion: com.traffic.escape.compat.model.LevelCompletionStats,
        optimalMoves: Int
    ) {
        val stars = LevelProgressRepository.starsForMoves(completion.moves, optimalMoves)
        progress.recordCompletion(level.id, stars)
        val bestMoves = progress.recordBestMoves(level.id, completion.moves)
        val currentIndex = levels.indexOfFirst { it.id == level.id }
        val next = levels.getOrNull(currentIndex + 1)?.takeIf {
            progress.isUnlocked(levels.map { candidate -> candidate.id }, currentIndex + 1)
        }
        gameplayScreen = null
        navigation.replace(ScreenRoute.VICTORY)
        showScreen(
            ScreenRoute.VICTORY,
            VictoryScreen(
                visibleTextures(uiTextures),
                visibleTextures(environmentTextures),
                completion,
                stars,
                bestMoves,
                nextAvailable = next != null,
                onReplay = { startLevel(level) },
                onNext = { next?.let(::startLevel) },
                onLevels = { showLevels() },
                uiSettings = uiSettings
            ),
            push = false
        )
    }

    private fun showFailure(level: LevelDefinition, push: Boolean = false) {
        failedLevel = level
        gameplayScreen = null
        showScreen(
            ScreenRoute.FAILED,
            LevelFailedScreen(
                visibleTextures(uiTextures),
                visibleTextures(environmentTextures),
                onRetry = { startLevel(level) },
                onLevels = { showLevels() },
                uiSettings = uiSettings
            ),
            push = push
        )
    }

    private fun returnToPreviousRoute() {
        when (navigation.back()) {
            ScreenRoute.HOME -> showHome(push = false)
            ScreenRoute.LEVELS -> showLevels(push = false)
            ScreenRoute.TUTORIAL -> showTutorial(push = false)
            ScreenRoute.ABOUT -> showSettings(push = false)
            ScreenRoute.PAUSE -> showPause(push = false)
            ScreenRoute.GAMEPLAY -> {
                audioManager.resume()
                gameplayScreen?.let { showScreen(ScreenRoute.GAMEPLAY, it, push = false, preserveGameplay = true) }
                    ?: showHome(push = false)
            }
            ScreenRoute.VICTORY -> showHome(push = false)
            ScreenRoute.FAILED -> failedLevel?.let { showFailure(it, push = false) } ?: showHome(push = false)
            ScreenRoute.SETTINGS -> showSettings(push = false)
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

    private fun updateSplashEnvironmentTextures() {
        EnvironmentSpriteCatalog.sprites.forEach { sprite ->
            if (
                !splashEnvironmentTextures.containsKey(sprite.path) &&
                assetManager.isLoaded(sprite.path, Texture::class.java)
            ) {
                splashEnvironmentTextures[sprite.path] = assetManager.get(sprite.path, Texture::class.java)
            }
        }
        queuedCarSpritePaths.forEach { path ->
            if (
                !startupCarTextures.containsKey(path) &&
                assetManager.isLoaded(path, Texture::class.java)
            ) {
                startupCarTextures[path] = assetManager.get(path, Texture::class.java)
            }
        }
        UiAssetCatalog.sprites.forEach { sprite ->
            if (
                !startupUiTextures.containsKey(sprite.path) &&
                assetManager.isLoaded(sprite.path, Texture::class.java)
            ) {
                startupUiTextures[sprite.path] = assetManager.get(sprite.path, Texture::class.java)
            }
        }
    }

    private fun visibleTextures(textures: Map<String, Texture>): Map<String, Texture> =
        developerRuntime?.textureOverrides?.wrap(textures) ?: textures
}
