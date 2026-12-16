package com.traffic.escape.compat.dev

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.utils.GdxRuntimeException
import com.traffic.escape.compat.ui.CarSpriteCatalog
import com.traffic.escape.compat.ui.EffectAssetCatalog
import com.traffic.escape.compat.ui.EnvironmentSpriteCatalog
import com.traffic.escape.compat.ui.PedestrianAssetCatalog
import com.traffic.escape.compat.ui.PedestrianFrameSet
import com.traffic.escape.compat.ui.UiAssetCatalog
import kotlin.collections.AbstractMap

class DevelopmentTextureOverrides {
    private val dimensions = buildMap {
        UiAssetCatalog.sprites.forEach { put(it.path, it.width to it.height) }
        CarSpriteCatalog.sprites.forEach { put(it.path, it.width to it.height) }
        EnvironmentSpriteCatalog.sprites.forEach { put(it.path, it.width to it.height) }
        EffectAssetCatalog.sprites.forEach { put(it.path, it.width to it.height) }
        PedestrianAssetCatalog.assetPaths.forEach {
            put(
                it,
                (PedestrianAssetCatalog.FRAME_WIDTH * PedestrianAssetCatalog.FRAMES_PER_DIRECTION) to
                    (PedestrianAssetCatalog.FRAME_HEIGHT * 4)
            )
        }
    }
    private val textures = mutableMapOf<String, Texture>()
    private var generation = 0L

    fun wrap(base: Map<String, Texture>): Map<String, Texture> = object : AbstractMap<String, Texture>() {
        override val size: Int
            get() = base.size

        override fun get(key: String): Texture? = textures[key] ?: base[key]

        override fun containsKey(key: String): Boolean = base.containsKey(key)

        override val entries: Set<Map.Entry<String, Texture>>
            get() = base.keys.mapNotNull { key ->
                get(key)?.let { java.util.AbstractMap.SimpleImmutableEntry(key, it) }
            }.toSet()
    }

    fun pedestrianFrames(textures: Map<String, Texture>): PedestrianFrameSet =
        object : AbstractMap<String, Array<Array<TextureRegion>>>() {
            private var cachedGeneration = -1L
            private var cachedFrames: PedestrianFrameSet = emptyMap()

            override val size: Int
                get() = PedestrianAssetCatalog.characterIds.size

            override fun get(key: String): Array<Array<TextureRegion>>? {
                if (key !in PedestrianAssetCatalog.characterIds) return null
                if (cachedGeneration != generation) {
                    cachedFrames = PedestrianAssetCatalog.frameRegions(textures)
                    cachedGeneration = generation
                }
                return cachedFrames[key]
            }

            override val entries: Set<Map.Entry<String, Array<Array<TextureRegion>>>>
                get() = PedestrianAssetCatalog.characterIds.mapNotNull { id ->
                    get(id)?.let { java.util.AbstractMap.SimpleImmutableEntry(id, it) }
                }.toSet()
        }

    fun reloadAll() {
        reload(dimensions.keys)
    }

    fun reload(paths: Iterable<String>) {
        paths.distinct().forEach { path ->
            if (path !in dimensions || path.contains("..") || path.startsWith("/") || '\\' in path) {
                Gdx.app.error(TAG, "Ignoring unsupported development asset path '$path'.")
                return@forEach
            }

            val handle = Gdx.files.external("$DEVELOPMENT_DIRECTORY/assets/$path")
            if (!handle.exists()) {
                disposeOverride(path)
                return@forEach
            }

            val replacement = try {
                Texture(handle).apply {
                    setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                    setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge)
                }
            } catch (error: GdxRuntimeException) {
                Gdx.app.error(TAG, "Could not load development asset '$path'; keeping the current texture.", error)
                return@forEach
            }
            val expected = dimensions.getValue(path)
            if (replacement.width != expected.first || replacement.height != expected.second) {
                replacement.dispose()
                Gdx.app.error(
                    TAG,
                    "Development asset '$path' must be ${expected.first}x${expected.second}; keeping the current texture."
                )
                return@forEach
            }

            val previous = textures.put(path, replacement)
            generation++
            previous?.dispose()
            Gdx.app.log(TAG, "Reloaded development asset '$path'.")
        }
    }

    fun dispose() {
        textures.values.forEach(Texture::dispose)
        textures.clear()
        generation++
    }

    private fun disposeOverride(path: String) {
        textures.remove(path)?.let {
            generation++
            it.dispose()
            Gdx.app.log(TAG, "Removed development override '$path'; using the packaged asset.")
        }
    }

    companion object {
        const val DEVELOPMENT_DIRECTORY = "dev-tools"
        const val ASSET_DIRECTORY = "$DEVELOPMENT_DIRECTORY/assets"
        const val RELOAD_REQUEST_FILE = "$DEVELOPMENT_DIRECTORY/reload-request.txt"
        const val UI_CONFIG_FILE = "$DEVELOPMENT_DIRECTORY/ui-config.json"
        private const val TAG = "DevelopmentAssets"
    }
}
