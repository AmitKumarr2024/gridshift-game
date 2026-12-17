package com.traffic.escape.compat.ui

import com.badlogic.gdx.assets.AssetManager
import com.badlogic.gdx.assets.loaders.TextureLoader
import com.badlogic.gdx.graphics.Texture

data class UiSprite(
    val id: String,
    val path: String,
    val width: Int,
    val height: Int
)

object UiAssetCatalog {
    val sprites = listOf(
        UiSprite("splash-scene", "ui/brand/splash-scene.jpg", 1024, 1536),
        UiSprite("home-parking-scene", "ui/brand/home-parking-scene.png", 1024, 1536),
        UiSprite("home-title", "ui/brand/home-title.png", 1536, 768),
        UiSprite("home-info-button", "ui/buttons/home-info-button.png", 646, 648),
        UiSprite("home-settings-button", "ui/buttons/home-settings-button.png", 646, 648),
        UiSprite("splash-puzzle", "ui/brand/splash-puzzle.png", 640, 640),
        UiSprite("game-icon", "ui/brand/game-icon.png", 640, 640),
        UiSprite("restart-button", "ui/buttons/restart-button.png", 126, 132),
        UiSprite("hint-button", "ui/buttons/hint-button.png", 127, 133),
        UiSprite("pause-button", "ui/buttons/pause-button.png", 118, 133),
        UiSprite("gameplay-pause-button", "ui/hud/gameplay-pause-button.png", 274, 289),
        UiSprite("gameplay-moves-panel", "ui/hud/gameplay-moves-panel.png", 546, 269),
        UiSprite("gameplay-level-panel", "ui/hud/gameplay-level-panel.png", 490, 335),
        UiSprite("gameplay-cars-panel", "ui/hud/gameplay-cars-panel.png", 538, 270),
        UiSprite("gameplay-restart-button", "ui/hud/gameplay-restart-button.png", 299, 289),
        UiSprite("gameplay-undo-button", "ui/hud/gameplay-undo-button.png", 1047, 401),
        UiSprite("gameplay-hint-button", "ui/hud/gameplay-hint-button.png", 1049, 472),
        UiSprite("gameplay-hint-message-panel", "ui/hud/gameplay-hint-message-panel.png", 2172, 724),
        UiSprite("resume-button", "ui/buttons/resume-button.png", 120, 131),
        UiSprite("home-button", "ui/buttons/home-button.png", 113, 124),
        UiSprite("back-button", "ui/buttons/back-button.png", 112, 119),
        UiSprite("pause-panel", "ui/pause/pause-panel.png", 500, 640),
        UiSprite("pause-header", "ui/pause/pause-header.png", 475, 224),
        UiSprite("pause-resume-button", "ui/pause/pause-resume-button.png", 475, 100),
        UiSprite("pause-restart-button", "ui/pause/pause-restart-button.png", 475, 98),
        UiSprite("pause-settings-button", "ui/pause/pause-settings-button.png", 475, 97),
        UiSprite("pause-home-button", "ui/pause/pause-home-button.png", 475, 104),
        UiSprite("home-play-button", "ui/buttons/home-play-button.png", 501, 158),
        UiSprite("home-play-arrow", "ui/buttons/home-play-arrow.png", 88, 96),
        UiSprite("home-levels-button", "ui/buttons/home-levels-button.png", 1077, 365),
        UiSprite("home-how-to-play-button", "ui/buttons/home-how-to-play-button.png", 1077, 365),
        UiSprite("home-about-button", "ui/buttons/home-about-button.png", 685, 500),
        UiSprite("home-rate-button", "ui/buttons/home-rate-button.png", 685, 500),
        UiSprite("home-exit-button", "ui/buttons/home-exit-button.png", 685, 500),
        UiSprite("play-button", "ui/buttons/play-button.png", 297, 140),
        UiSprite("counter-bar", "ui/hud/counter-bar.png", 681, 97),
        UiSprite("settings-icon", "ui/icons/settings-icon.png", 119, 129),
        UiSprite("star-gold", "ui/icons/star-gold.png", 96, 94),
        UiSprite("star-silver", "ui/icons/star-silver.png", 91, 90),
        UiSprite("star-outline", "ui/icons/star-outline.png", 89, 89),
        UiSprite("trophy-icon", "ui/icons/trophy-icon.png", 159, 118),
        UiSprite("lock-icon", "ui/icons/lock-icon.png", 90, 108),
        UiSprite("sound-on-icon", "ui/icons/sound-on-icon.png", 92, 98),
        UiSprite("sound-off-icon", "ui/icons/sound-off-icon.png", 94, 97),
        UiSprite("music-on-icon", "ui/icons/music-on-icon.png", 92, 98),
        UiSprite("music-off-icon", "ui/icons/music-off-icon.png", 92, 97),
        UiSprite("settings-panel", "ui/settings/settings-panel.png", 400, 144),
        UiSprite("sound-settings-row", "ui/settings/sound-settings-row.png", 394, 66),
        UiSprite("music-settings-row", "ui/settings/music-settings-row.png", 394, 67),
        UiSprite("settings-screen-panel-top", "ui/settings/settings-screen-panel-top.png", 440, 160),
        UiSprite("settings-screen-panel-middle", "ui/settings/settings-screen-panel-middle.png", 440, 450),
        UiSprite("settings-screen-panel-footer", "ui/settings/settings-screen-panel-footer.png", 440, 130),
        UiSprite("settings-screen-header", "ui/settings/settings-screen-header.png", 425, 162),
        UiSprite("settings-screen-back-button", "ui/settings/settings-screen-back-button.png", 125, 118),
        UiSprite("settings-screen-preferences", "ui/settings/settings-screen-preferences.png", 445, 56),
        UiSprite("settings-screen-sound-row", "ui/settings/settings-screen-sound-row.png", 500, 95),
        UiSprite("settings-screen-music-row", "ui/settings/settings-screen-music-row.png", 500, 90),
        UiSprite("settings-screen-vibration-row", "ui/settings/settings-screen-vibration-row.png", 500, 78),
        UiSprite("settings-screen-orientation-row", "ui/settings/settings-screen-orientation-row.png", 500, 85),
        UiSprite("settings-screen-privacy-row", "ui/settings/settings-screen-privacy-row.png", 500, 81),
        UiSprite("settings-screen-about-row", "ui/settings/settings-screen-about-row.png", 500, 86),
        UiSprite("settings-screen-switch-on", "ui/settings/settings-screen-switch-on.png", 145, 72),
        UiSprite("settings-screen-switch-off", "ui/settings/settings-screen-switch-off.png", 145, 70),
        UiSprite("settings-screen-auto-button", "ui/settings/settings-screen-auto-button.png", 145, 53),
        UiSprite("settings-screen-auto-button-off", "ui/settings/settings-screen-auto-button-off.png", 145, 53),
        UiSprite("settings-screen-portrait-button", "ui/settings/settings-screen-portrait-button.png", 145, 50),
        UiSprite("settings-screen-landscape-button", "ui/settings/settings-screen-landscape-button.png", 145, 52),
        UiSprite("settings-screen-portrait-selected", "ui/settings/settings-screen-portrait-selected.png", 145, 50),
        UiSprite("settings-screen-landscape-selected", "ui/settings/settings-screen-landscape-selected.png", 145, 52),
        UiSprite("settings-screen-orientation-panel", "ui/settings/settings-screen-orientation-panel.png", 2167, 726),
        UiSprite("about-background", "ui/about/about-background.png", 198, 330),
        UiSprite("about-panel", "ui/about/about-panel.png", 820, 1272),
        UiSprite("about-header", "ui/about/about-header.png", 205, 84),
        UiSprite("about-back-button", "ui/about/about-back-button.png", 75, 70),
        UiSprite("about-checker-left", "ui/about/about-checker-left.png", 88, 29),
        UiSprite("about-checker-right", "ui/about/about-checker-right.png", 88, 29),
        UiSprite("about-laurel-left", "ui/about/about-laurel-left.png", 54, 54),
        UiSprite("about-laurel-right", "ui/about/about-laurel-right.png", 42, 54),
        UiSprite("about-divider-left", "ui/about/about-divider-left.png", 77, 18),
        UiSprite("about-divider-right", "ui/about/about-divider-right.png", 77, 18),
        UiSprite("about-footer-decoration", "ui/about/about-footer-decoration.png", 312, 50),
        UiSprite("about-game-title", "ui/about/about-game-title.png", 382, 48),
        UiSprite("about-version-tag", "ui/about/about-version-tag.png", 115, 40),
        UiSprite("about-powered-by", "ui/about/about-powered-by.png", 202, 40),
        UiSprite("about-description-panel", "ui/about/about-description-panel.png", 386, 90),
        UiSprite("about-description-text", "ui/about/about-description-text.png", 336, 66),
        UiSprite("about-rate-button", "ui/about/about-rate-button.png", 381, 61),
        UiSprite("about-share-button", "ui/about/about-share-button.png", 381, 61),
        UiSprite("about-contact-button", "ui/about/about-contact-button.png", 381, 61),
        UiSprite("level-select-background", "ui/level-select/background.png", 188, 290),
        UiSprite("level-select-panel", "ui/level-select/panel.png", 230, 290),
        UiSprite("level-select-header", "ui/level-select/header.png", 291, 100),
        UiSprite("level-select-challenge-ready", "ui/level-select/challenge-ready.png", 288, 52),
        UiSprite("level-select-tap-to-play", "ui/level-select/tap-to-play.png", 302, 58),
        UiSprite("level-select-tile-current", "ui/level-select/tile-current.png", 109, 99),
        UiSprite("level-select-tile-complete", "ui/level-select/tile-complete.png", 104, 99),
        UiSprite("level-select-tile-partial", "ui/level-select/tile-partial.png", 108, 99),
        UiSprite("level-select-tile-locked", "ui/level-select/tile-locked.png", 100, 101),
        UiSprite("level-select-tile-background", "ui/level-select/tile-background.png", 104, 99),
        UiSprite("level-select-page-previous", "ui/level-select/page-previous.png", 63, 75),
        UiSprite("level-select-page-next", "ui/level-select/page-next.png", 64, 75),
        UiSprite("level-select-page-dots", "ui/level-select/page-dots.png", 124, 31),
        UiSprite("level-select-page-info", "ui/level-select/page-info.png", 157, 39),
        UiSprite("level-select-line-left", "ui/level-select/line-left.png", 84, 21),
        UiSprite("level-select-line-right", "ui/level-select/line-right.png", 82, 21),
        UiSprite("level-select-check-left", "ui/level-select/check-left.png", 98, 31),
        UiSprite("level-select-check-right", "ui/level-select/check-right.png", 92, 31),
        UiSprite("level-select-star-full", "ui/level-select/star-full.png", 54, 60),
        UiSprite("level-select-star-empty", "ui/level-select/star-empty.png", 56, 60),
        UiSprite("level-select-star-half", "ui/level-select/star-half.png", 58, 60),
        UiSprite("level-select-lock", "ui/level-select/lock.png", 51, 60),
        UiSprite("level-select-challenge-icon", "ui/level-select/challenge-icon.png", 59, 61),
        UiSprite("level-select-tap-icon", "ui/level-select/tap-icon.png", 62, 61),
        UiSprite("level-select-car-icon", "ui/level-select/car-icon.png", 75, 61),
        UiSprite("level-select-parking-sign", "ui/level-select/parking-sign.png", 78, 70),
        UiSprite("level-select-cone", "ui/level-select/cone.png", 65, 73),
        UiSprite("level-select-curb-left", "ui/level-select/curb-left.png", 96, 55),
        UiSprite("level-select-curb-right", "ui/level-select/curb-right.png", 98, 55),
        UiSprite("level-select-bush", "ui/level-select/bush.png", 80, 74),
        UiSprite("level-select-grass", "ui/level-select/grass.png", 82, 67),
        UiSprite("level-select-cloud", "ui/level-select/cloud.png", 77, 39),
        UiSprite("level-select-cloud-large", "ui/level-select/cloud-large.png", 96, 42),
        UiSprite("level-card-locked", "ui/level-cards/level-card-locked.png", 160, 202),
        UiSprite("level-card-unlocked-01", "ui/level-cards/level-card-unlocked-01.png", 158, 202),
        UiSprite("level-card-unlocked-02", "ui/level-cards/level-card-unlocked-02.png", 158, 202),
        UiSprite("level-complete-panel", "ui/panels/level-complete-panel.png", 430, 488),
        UiSprite("victory-badge", "ui/badges/victory-badge.png", 225, 230)
    )
    val assetPaths = sprites.map(UiSprite::path)

    private val byId = sprites.associateBy(UiSprite::id)

    init {
        require(sprites.all { it.width > 0 && it.height > 0 })
        require(sprites.map(UiSprite::id).distinct().size == sprites.size)
        require(assetPaths.distinct().size == assetPaths.size)
    }

    fun sprite(id: String): UiSprite =
        byId[id] ?: error("Unknown UI sprite '$id'.")

    fun queue(manager: AssetManager) {
        sprites.forEach { sprite ->
            val parameters = TextureLoader.TextureParameter().apply {
                minFilter = Texture.TextureFilter.Linear
                magFilter = Texture.TextureFilter.Linear
                wrapU = Texture.TextureWrap.ClampToEdge
                wrapV = Texture.TextureWrap.ClampToEdge
            }
            manager.load(sprite.path, Texture::class.java, parameters)
        }
    }

    fun loadedTextures(manager: AssetManager): Map<String, Texture> =
        sprites.associate { sprite ->
            check(manager.isLoaded(sprite.path, Texture::class.java)) {
                "UI texture '${sprite.path}' was not loaded."
            }
            val texture = manager.get(sprite.path, Texture::class.java)
            check(texture.width == sprite.width && texture.height == sprite.height) {
                "UI texture '${sprite.path}' dimensions do not match its manifest."
            }
            sprite.path to texture
        }
}
