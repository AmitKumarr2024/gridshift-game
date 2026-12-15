package com.traffic.escape.compat.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.glutils.FrameBuffer
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Matrix4
import com.traffic.escape.compat.model.LevelDefinition

class CityDecorationRenderer(
    private val batch: SpriteBatch,
    private val textures: Map<String, Texture>,
    private val shapes: ShapeRenderer
) {
    var projection = Matrix4()
    var backgroundProjection = Matrix4()
    private val sidewalkRegions = listOf(
        "roads/environment/sidewalks/sidewalk-straight-flower.png",
        "roads/environment/sidewalks/sidewalk-straight-shrub.png",
        "roads/environment/sidewalks/sidewalk-curve-left.png",
        "roads/environment/sidewalks/sidewalk-curve-right.png"
    ).associateWith { path ->
        val texture = textures[path]
            ?: error("No loaded environment texture is mapped to '$path'.")
        TextureRegion(texture)
    }
    private var placements: List<CityDecorationPlacement> = emptyList()
    private var backgroundPlacements: List<CityDecorationPlacement> = emptyList()
    private var foregroundPlacements: List<CityDecorationPlacement> = emptyList()
    private var sidewalkRingTriangles: List<RoundedRingTriangle> = emptyList()
    private var entrancePaths: List<DecorationBounds> = emptyList()
    private var sidewalkTiles: List<RoadsideTilePlacement> = emptyList()
    private var backgroundCache: FrameBuffer? = null
    private var foregroundCache: FrameBuffer? = null
    private var backgroundCacheRegion: TextureRegion? = null
    private var foregroundCacheRegion: TextureRegion? = null
    private var backgroundCacheDirty = true
    private var foregroundCacheDirty = true
    private var screenWidth = 0f
    private var screenHeight = 0f

    fun resize(
        level: LevelDefinition,
        layout: GameLayout,
        worldProjection: WorldProjection? = null,
        preparedRoadBounds: List<DecorationBounds>? = null,
        preparedPlacements: List<CityDecorationPlacement>? = null
    ): List<CityDecorationPlacement> {
        invalidateCaches()
        screenWidth = layout.screenWidth
        screenHeight = layout.screenHeight
        val sidewalkBounds = RoadEnvironmentLayout.cityBounds(layout).sidewalk
        val sidewalkWidth = RoadEnvironmentLayout.roadMetrics(layout).sidewalkWidth
        sidewalkRingTriangles = roundedRectRingTriangles(
            sidewalkBounds,
            sidewalkWidth,
            RoadEnvironmentLayout.sidewalkOuterCornerRadius(layout)
        )
        val roadBounds = preparedRoadBounds
            ?: RoadDepartureLayout.roadSurfaceBounds(level, layout, worldProjection)
        sidewalkTiles = RoadEnvironmentLayout.sidewalkDecorationTiles(layout, roadBounds)
        val candidates = preparedPlacements
            ?: CityDecorationLayout.create(level, layout, worldProjection, roadBounds)
        backgroundPlacements = orderByDepth(candidates.filter(CityDecorationPlacement::isBackground))
        foregroundPlacements = orderByDepth(candidates.filterNot(CityDecorationPlacement::isBackground))
        placements = backgroundPlacements + foregroundPlacements
        entrancePaths = placements.flatMap { it.entrancePaths }
        return placements
    }

    private fun orderByDepth(
        candidates: List<CityDecorationPlacement>
    ): List<CityDecorationPlacement> =
        WorldProjection.backToFront(candidates.map { WorldPoint(it.anchorX, it.anchorY) })
            .map(candidates::get)

    fun draw() {
        drawBackground()
        drawForeground()
    }

    fun drawBackground() {
        if (backgroundPlacements.isEmpty()) return
        val cache = ensureBackgroundCache()
        if (backgroundCacheDirty) {
            renderCache(cache) {
                batch.projectionMatrix = backgroundProjection
                batch.begin()
                batch.setColor(Color.WHITE)
                drawPlacements(backgroundPlacements)
                batch.end()
            }
            backgroundCacheDirty = false
        }
        drawCache(
            backgroundCacheRegion
                ?: error("The background scenery cache has not been initialized.")
        )
    }

    fun drawForeground() {
        if (sidewalkRingTriangles.isEmpty() && entrancePaths.isEmpty() &&
            sidewalkTiles.isEmpty() && foregroundPlacements.isEmpty()
        ) return
        val cache = ensureForegroundCache()
        if (foregroundCacheDirty) {
            renderCache(cache) {
                if (sidewalkRingTriangles.isNotEmpty() || entrancePaths.isNotEmpty()) {
                    shapes.projectionMatrix = projection
                    shapes.begin(ShapeRenderer.ShapeType.Filled)
                    shapes.color = SIDEWALK_SURFACE
                    sidewalkRingTriangles.forEach { triangle ->
                        shapes.triangle(
                            triangle.first.x, triangle.first.y,
                            triangle.second.x, triangle.second.y,
                            triangle.third.x, triangle.third.y
                        )
                    }
                    shapes.color = PAVED_PATH
                    entrancePaths.forEach { path ->
                        shapes.roundedRect(
                            path.left,
                            path.bottom,
                            path.width,
                            path.height,
                            minOf(path.width, path.height) * ENTRANCE_CORNER_RADIUS_RATIO
                        )
                    }
                    shapes.end()
                }
                batch.projectionMatrix = projection
                batch.begin()
                batch.setColor(Color.WHITE)
                drawSidewalkTiles()
                batch.setColor(Color.WHITE)
                drawPlacements(foregroundPlacements)
                batch.end()
            }
            foregroundCacheDirty = false
        }
        drawCache(
            foregroundCacheRegion
                ?: error("The foreground scenery cache has not been initialized.")
        )
    }

    fun dispose() {
        invalidateCaches()
    }

    private fun ensureBackgroundCache(): FrameBuffer {
        val current = backgroundCache
        if (current != null && current.width == Gdx.graphics.width &&
            current.height == Gdx.graphics.height
        ) return current
        current?.dispose()
        return createCache().also {
            backgroundCache = it
            backgroundCacheRegion = cacheRegion(it)
            backgroundCacheDirty = true
        }
    }

    private fun ensureForegroundCache(): FrameBuffer {
        val current = foregroundCache
        if (current != null && current.width == Gdx.graphics.width &&
            current.height == Gdx.graphics.height
        ) return current
        current?.dispose()
        return createCache().also {
            foregroundCache = it
            foregroundCacheRegion = cacheRegion(it)
            foregroundCacheDirty = true
        }
    }

    private fun createCache(): FrameBuffer {
        val cache = FrameBuffer(
            Pixmap.Format.RGBA8888,
            Gdx.graphics.width.coerceAtLeast(1),
            Gdx.graphics.height.coerceAtLeast(1),
            false
        )
        cache.colorBufferTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
        return cache
    }

    private fun cacheRegion(cache: FrameBuffer): TextureRegion =
        TextureRegion(cache.colorBufferTexture).apply { flip(false, true) }

    private fun renderCache(cache: FrameBuffer, draw: () -> Unit) {
        cache.begin()
        try {
            Gdx.gl.glClearColor(0f, 0f, 0f, 0f)
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
            draw()
        } finally {
            cache.end()
        }
    }

    private fun drawCache(region: TextureRegion) {
        batch.projectionMatrix = backgroundProjection
        batch.begin()
        batch.setColor(Color.WHITE)
        batch.draw(region, 0f, 0f, screenWidth, screenHeight)
        batch.end()
    }

    private fun invalidateCaches() {
        backgroundCache?.dispose()
        foregroundCache?.dispose()
        backgroundCache = null
        foregroundCache = null
        backgroundCacheRegion = null
        foregroundCacheRegion = null
        backgroundCacheDirty = true
        foregroundCacheDirty = true
    }

    private fun drawSidewalkTiles() {
        sidewalkTiles.forEach { tile ->
            val region = sidewalkRegions[tile.path]
                ?: error("No loaded environment texture is mapped to '${tile.path}'.")
            batch.draw(
                region,
                tile.centerX - tile.width / 2f,
                tile.centerY - tile.height / 2f,
                tile.width / 2f,
                tile.height / 2f,
                tile.width,
                tile.height,
                1f,
                1f,
                tile.rotationDegrees
            )
        }
    }

    private fun drawPlacements(candidates: List<CityDecorationPlacement>) {
        candidates.forEach { placement ->
            val texture = textures[placement.path]
                ?: error("No loaded environment texture is mapped to '${placement.path}'.")
            batch.draw(
                texture,
                placement.bounds.left,
                placement.bounds.bottom,
                placement.width,
                placement.height
            )
        }
    }

    private companion object {
        const val ENTRANCE_CORNER_RADIUS_RATIO = 0.48f
        val SIDEWALK_SURFACE = Color(0.69f, 0.69f, 0.65f, 1f)
        val PAVED_PATH = Color(0.69f, 0.66f, 0.58f, 1f)
    }
}
