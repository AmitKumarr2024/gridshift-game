package com.traffic.escape.compat.screens

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.utils.viewport.ScreenViewport
import com.traffic.escape.compat.ui.GameFont

class LevelLoadingScreen(
    private val onCancel: () -> Unit
) : ScreenAdapter() {
    private val camera = OrthographicCamera()
    private val viewport = ScreenViewport(camera).apply {
        unitsPerPixel = 1f / Gdx.graphics.density.coerceAtLeast(1f)
    }
    private val batch = SpriteBatch()
    private val font = GameFont.create()
    private val glyphLayout = GlyphLayout()
    private var failed = false

    private val input = object : InputAdapter() {
        override fun keyDown(keycode: Int): Boolean {
            if (keycode != Input.Keys.BACK && keycode != Input.Keys.ESCAPE) return false
            onCancel()
            return true
        }
    }

    override fun show() {
        Gdx.input.setCatchKey(Input.Keys.BACK, true)
        Gdx.input.inputProcessor = input
    }

    override fun hide() {
        if (Gdx.input.inputProcessor === input) Gdx.input.inputProcessor = null
    }

    override fun resize(width: Int, height: Int) {
        viewport.update(width, height, true)
        batch.projectionMatrix = camera.combined
    }

    override fun render(delta: Float) {
        Gdx.gl.glClearColor(0.04f, 0.11f, 0.18f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        val title = if (failed) "LEVEL COULD NOT BE LOADED" else "PREPARING LEVEL"
        val prompt = if (failed) "Press Back to return" else "Press Back to cancel"
        batch.begin()
        drawCentered(title, viewport.worldHeight * 0.55f, 1.25f, Color.WHITE)
        drawCentered(prompt, viewport.worldHeight * 0.45f, 0.85f, Color(0.65f, 0.78f, 0.88f, 1f))
        batch.end()
    }

    fun showError() {
        failed = true
    }

    override fun dispose() {
        font.dispose()
        batch.dispose()
    }

    private fun drawCentered(text: String, baselineY: Float, scale: Float, color: Color) {
        font.data.setScale(GameFont.atlasScale(scale))
        glyphLayout.setText(font, text)
        font.color = color
        font.draw(batch, text, (viewport.worldWidth - glyphLayout.width) / 2f, baselineY)
    }
}
