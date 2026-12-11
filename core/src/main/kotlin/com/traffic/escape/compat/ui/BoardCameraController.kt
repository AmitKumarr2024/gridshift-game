package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.viewport.Viewport

data class WorldPoint(val x: Float, val y: Float)

class BoardCameraTransform(
    centerX: Float,
    centerY: Float,
    private val viewWidth: Float,
    private val viewHeight: Float,
    private val screenWidth: Float,
    private val screenHeight: Float,
    private val minimumZoom: Float = 1f,
    private val maximumZoom: Float = 2.5f
) {
    private val homeX = centerX
    private val homeY = centerY
    var centerX: Float = centerX
        private set
    var centerY: Float = centerY
        private set
    var zoom: Float = minimumZoom
        private set

    init {
        require(viewWidth > 0f && viewHeight > 0f)
        require(screenWidth > 0f && screenHeight > 0f)
        require(minimumZoom > 0f && maximumZoom >= minimumZoom)
    }

    val isZoomed: Boolean
        get() = zoom > minimumZoom + ZOOM_EPSILON

    fun worldPointAt(screenX: Float, screenY: Float): WorldPoint {
        val normalizedX = screenX / screenWidth
        val normalizedY = screenY / screenHeight
        return WorldPoint(
            centerX + (normalizedX * 2f - 1f) * viewWidth * minimumZoom / zoom / 2f,
            centerY + (1f - normalizedY * 2f) * viewHeight * minimumZoom / zoom / 2f
        )
    }

    fun zoomAt(screenX: Float, screenY: Float, factor: Float) {
        require(factor > 0f)
        val before = worldPointAt(screenX, screenY)
        zoom = (zoom * factor).coerceIn(minimumZoom, maximumZoom)
        val after = worldPointAt(screenX, screenY)
        centerX += before.x - after.x
        centerY += before.y - after.y
        clampPosition()
    }

    fun panBy(screenDeltaX: Float, screenDeltaY: Float) {
        if (!isZoomed) return
        centerX -= screenDeltaX * viewWidth * minimumZoom / zoom / screenWidth
        centerY += screenDeltaY * viewHeight * minimumZoom / zoom / screenHeight
        clampPosition()
    }

    fun reset() {
        centerX = homeX
        centerY = homeY
        zoom = minimumZoom
    }

    private fun clampPosition() {
        val maxOffsetX = viewWidth * (1f - minimumZoom / zoom) / 2f
        val maxOffsetY = viewHeight * (1f - minimumZoom / zoom) / 2f
        centerX = homeX + (centerX - homeX).coerceIn(-maxOffsetX, maxOffsetX)
        centerY = homeY + (centerY - homeY).coerceIn(-maxOffsetY, maxOffsetY)
    }

    companion object {
        private const val ZOOM_EPSILON = 0.001f
    }
}

class BoardCameraController(
    private val camera: OrthographicCamera,
    private val viewport: Viewport,
    private val minimumZoom: Float = 1f,
    private val maximumZoom: Float = 2.5f
) {
    private var transform = createTransform()

    val zoom: Float
        get() = transform.zoom

    val isZoomed: Boolean
        get() = transform.isZoomed

    fun zoomAt(screenX: Float, screenY: Float, factor: Float) {
        transform.zoomAt(screenX - viewport.screenX, screenY, factor)
        applyTransform()
    }

    fun panBy(screenDeltaX: Float, screenDeltaY: Float) {
        transform.panBy(screenDeltaX, screenDeltaY)
        applyTransform()
    }

    fun reset() {
        transform.reset()
        applyTransform()
    }

    fun recenter() {
        transform = createTransform()
        applyTransform()
    }

    fun unprojectScreenPoint(screenX: Float, screenY: Float, result: Vector3): Vector3 {
        val point = transform.worldPointAt(screenX - viewport.screenX, screenY)
        return result.set(point.x, point.y, 0f)
    }

    private fun createTransform() = BoardCameraTransform(
        centerX = camera.position.x,
        centerY = camera.position.y,
        viewWidth = camera.viewportWidth,
        viewHeight = camera.viewportHeight,
        screenWidth = viewport.screenWidth.toFloat(),
        screenHeight = viewport.screenHeight.toFloat(),
        minimumZoom = minimumZoom,
        maximumZoom = maximumZoom
    )

    private fun applyTransform() {
        val center = transform.worldPointAt(
            viewport.screenWidth / 2f,
            viewport.screenHeight / 2f
        )
        camera.zoom = minimumZoom / transform.zoom
        camera.position.set(center.x, center.y, 0f)
        camera.update()
    }
}
