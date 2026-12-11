package com.traffic.escape.compat

import com.badlogic.gdx.Game
import com.badlogic.gdx.Gdx
import com.traffic.escape.compat.data.LevelRepository
import com.traffic.escape.compat.screens.GameScreen

class TrafficEscapeGame : Game() {
    override fun create() {
        val level = LevelRepository().load(Gdx.files.internal("levels/level-1.json"))
        setScreen(GameScreen(level))
    }

    override fun dispose() {
        screen?.dispose()
    }
}
