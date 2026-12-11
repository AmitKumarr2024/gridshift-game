package com.traffic.escape.compat

import com.badlogic.gdx.Game
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.assets.AssetManager
import com.traffic.escape.compat.data.LevelRepository
import com.traffic.escape.compat.screens.GameScreen
import com.traffic.escape.compat.ui.CarSpriteCatalog

class TrafficEscapeGame : Game() {
    private lateinit var assetManager: AssetManager

    override fun create() {
        assetManager = AssetManager()
        CarSpriteCatalog.queue(assetManager)
        assetManager.finishLoading()
        val carTextures = CarSpriteCatalog.loadedTextures(assetManager)
        val level = LevelRepository().load(Gdx.files.internal("levels/level-1.json"))
        setScreen(GameScreen(level, carTextures))
    }

    override fun dispose() {
        screen?.dispose()
        if (::assetManager.isInitialized) assetManager.dispose()
    }
}
