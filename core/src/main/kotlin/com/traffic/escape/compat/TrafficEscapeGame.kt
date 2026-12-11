package com.traffic.escape.compat

import com.badlogic.gdx.Game
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.assets.AssetManager
import com.traffic.escape.compat.data.LevelRepository
import com.traffic.escape.compat.screens.GameScreen
import com.traffic.escape.compat.ui.CarSpriteCatalog
import com.traffic.escape.compat.ui.EffectAssetCatalog
import com.traffic.escape.compat.ui.EnvironmentSpriteCatalog
import com.traffic.escape.compat.ui.PedestrianAssetCatalog
import com.traffic.escape.compat.ui.RoadTileCatalog
import com.traffic.escape.compat.ui.UiAssetCatalog

class TrafficEscapeGame : Game() {
    private lateinit var assetManager: AssetManager

    override fun create() {
        assetManager = AssetManager()
        CarSpriteCatalog.queue(assetManager)
        EffectAssetCatalog.queue(assetManager)
        PedestrianAssetCatalog.queue(assetManager)
        RoadTileCatalog.queue(assetManager)
        EnvironmentSpriteCatalog.queue(assetManager)
        UiAssetCatalog.queue(assetManager)
        assetManager.finishLoading()
        val carTextures = CarSpriteCatalog.loadedTextures(assetManager)
        val effectTextures = EffectAssetCatalog.loadedTextures(assetManager)
        val pedestrianTextures = PedestrianAssetCatalog.loadedTextures(assetManager)
        val pedestrianFrames = PedestrianAssetCatalog.frameRegions(pedestrianTextures)
        val roadTextures = RoadTileCatalog.loadedTextures(assetManager)
        val environmentTextures = EnvironmentSpriteCatalog.loadedTextures(assetManager)
        val uiTextures = UiAssetCatalog.loadedTextures(assetManager)
        val level = LevelRepository().load(Gdx.files.internal("levels/level-1.json"))
        setScreen(
            GameScreen(
                level,
                carTextures,
                effectTextures,
                pedestrianFrames,
                roadTextures,
                environmentTextures,
                uiTextures
            )
        )
    }

    override fun dispose() {
        screen?.dispose()
        if (::assetManager.isInitialized) assetManager.dispose()
    }
}
