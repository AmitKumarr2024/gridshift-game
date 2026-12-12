package com.traffic.escape.compat.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.viewport.ScreenViewport
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class UiButtonStyle {
    GREEN,
    ORANGE,
    BLUE,
    RED,
    DISABLED
}

enum class UiButtonSymbol {
    NONE,
    PLAY,
    GRID,
    SETTINGS
}

enum class UiBackdrop {
    CITY,
    HOME
}

class ScreenUi(
    private val textures: Map<String, Texture>,
    private val environmentTextures: Map<String, Texture> = emptyMap()
) {
    val viewport = ScreenViewport()
    private val batch = SpriteBatch()
    private val shapes = ShapeRenderer()
    private val font = GameFont.create()
    private val glyphs = GlyphLayout()
    private val pointer = Vector3()
    private val scale: Float
        get() = min(viewport.worldWidth / 360f, viewport.worldHeight / 700f).coerceIn(0.75f, 1.4f)

    init {
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
        viewport.unitsPerPixel = 1f / Gdx.graphics.density.coerceAtLeast(1f)
        resize(Gdx.graphics.width, Gdx.graphics.height)
    }

    fun resize(width: Int, height: Int) {
        viewport.update(width, height, true)
        batch.projectionMatrix = viewport.camera.combined
        shapes.projectionMatrix = viewport.camera.combined
    }

    fun unproject(screenX: Int, screenY: Int): Vector3 =
        viewport.unproject(pointer.set(screenX.toFloat(), screenY.toFloat(), 0f))

    fun begin(background: Color = BACKGROUND, backdrop: UiBackdrop = UiBackdrop.CITY) {
        Gdx.gl.glClearColor(background.r, background.g, background.b, background.a)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        drawCityBackdrop(backdrop)
    }

    fun drawTitle(title: String, subtitle: String? = null) {
        drawText(title, viewport.worldWidth / 2f, viewport.worldHeight * 0.82f, TITLE, scale * 1.55f)
        if (subtitle != null) {
            drawText(subtitle, viewport.worldWidth / 2f, viewport.worldHeight * 0.76f, MUTED, scale)
        }
    }

    fun drawBrandLogo(centerX: Float, bottom: Float, width: Float) {
        val height = min(viewport.worldHeight * 0.2f, width * 0.52f)
        val panel = UiBounds(centerX - width / 2f, bottom, width, height)
        fillRoundRect(panel, height * 0.18f, BRAND_SHADOW)
        drawPromoCar(
            UiBounds(
                centerX - width * 0.12f,
                bottom + height * 0.55f,
                width * 0.24f,
                height * 0.43f
            )
        )
        drawText("Grid", centerX - width * 0.16f, bottom + height * 0.35f, BRAND_BLUE, scale * 1.9f, width * 0.43f)
        drawText("Shift", centerX + width * 0.2f, bottom + height * 0.35f, GOLD, scale * 1.9f, width * 0.43f)
        drawText(
            "THINK. SLIDE. ESCAPE.",
            centerX,
            bottom + height * 0.12f,
            Color.WHITE,
            scale * 0.72f,
            width * 0.8f
        )
    }

    fun drawButton(
        bounds: UiBounds,
        label: String,
        enabled: Boolean = true,
        spritePath: String? = null
    ) {
        drawPillButton(
            bounds,
            label,
            if (enabled) UiButtonStyle.BLUE else UiButtonStyle.DISABLED,
            iconPath = spritePath,
            enabled = enabled
        )
    }

    fun drawPillButton(
        bounds: UiBounds,
        label: String,
        style: UiButtonStyle,
        symbol: UiButtonSymbol = UiButtonSymbol.NONE,
        iconPath: String? = null,
        enabled: Boolean = true
    ) {
        val face = when {
            !enabled -> DISABLED_FACE
            style == UiButtonStyle.GREEN -> GREEN_FACE
            style == UiButtonStyle.ORANGE -> ORANGE_FACE
            style == UiButtonStyle.BLUE -> BLUE_FACE
            style == UiButtonStyle.RED -> RED_FACE
            else -> DISABLED_FACE
        }
        val radius = min(bounds.height * 0.45f, bounds.width * 0.16f)
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - max(2f, bounds.height * 0.06f), bounds.width, bounds.height),
            radius,
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, radius, BUTTON_BORDER)
        fillRoundRect(
            UiBounds(bounds.left + 2f, bounds.bottom + 2f, bounds.width - 4f, bounds.height - 4f),
            max(1f, radius - 2f),
            face
        )
        val hasIcon = symbol != UiButtonSymbol.NONE || iconPath != null
        val iconSize = min(bounds.height * 0.58f, bounds.width * 0.2f)
        val iconBox = UiBounds(
            bounds.left + bounds.width * 0.12f,
            bounds.bottom + (bounds.height - iconSize) / 2f,
            iconSize,
            iconSize
        )
        if (iconPath != null) {
            drawFittedSprite(iconPath, iconBox)
        } else if (symbol != UiButtonSymbol.NONE) {
            drawSymbol(symbol, iconBox, SYMBOL_COLOR)
        }
        drawText(
            label,
            bounds.left + bounds.width * if (hasIcon) 0.61f else 0.5f,
            bounds.bottom + bounds.height * 0.34f,
            if (enabled) Color.WHITE else MUTED,
            scale * 0.95f,
            maxWidth = bounds.width * if (hasIcon) 0.67f else 0.88f
        )
    }

    fun drawCircleButton(bounds: UiBounds, label: String, enabled: Boolean = true) {
        val radius = min(bounds.width, bounds.height) / 2f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = BUTTON_SHADOW
        shapes.circle(bounds.left + radius, bounds.bottom + radius - 2f, radius)
        shapes.color = BUTTON_BORDER
        shapes.circle(bounds.left + radius, bounds.bottom + radius, radius)
        shapes.color = if (enabled) BLUE_FACE else DISABLED_FACE
        shapes.circle(bounds.left + radius, bounds.bottom + radius, radius * 0.86f)
        shapes.end()
        drawText(label, bounds.left + radius, bounds.bottom + radius - bounds.height * 0.16f, Color.WHITE, scale * 0.9f)
    }

    fun drawPageDots(centerX: Float, centerY: Float, pageCount: Int, currentPage: Int) {
        val visibleCount = min(pageCount, 5)
        val start = (currentPage - visibleCount / 2).coerceIn(0, max(0, pageCount - visibleCount))
        val spacing = 12f
        val firstX = centerX - (visibleCount - 1) * spacing / 2f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        repeat(visibleCount) { index ->
            shapes.color = if (index + start == currentPage) GOLD else PAGE_DOT
            shapes.circle(firstX + index * spacing, centerY, if (index + start == currentPage) 4f else 3f, 16)
        }
        shapes.end()
    }

    fun drawLevelCard(bounds: UiBounds, levelNumber: Int, stars: Int, state: LevelCardState) {
        val face = when (state) {
            LevelCardState.COMPLETED -> CARD_GREEN
            LevelCardState.CURRENT -> CARD_YELLOW
            LevelCardState.UNLOCKED -> CARD_GREEN
            LevelCardState.LOCKED -> CARD_GREY
        }
        val radius = min(bounds.width, bounds.height) * 0.16f
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 3f, bounds.width, bounds.height),
            radius,
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, radius, CARD_BORDER)
        fillRoundRect(
            UiBounds(bounds.left + 2f, bounds.bottom + 2f, bounds.width - 4f, bounds.height - 4f),
            max(1f, radius - 2f),
            face
        )
        fillRoundRect(
            UiBounds(bounds.left + 5f, bounds.bottom + bounds.height * 0.72f, bounds.width - 10f, bounds.height * 0.18f),
            radius * 0.6f,
            CARD_HIGHLIGHT
        )
        drawText(
            levelNumber.toString(),
            bounds.left + bounds.width / 2f,
            bounds.bottom + bounds.height * 0.52f,
            if (state == LevelCardState.LOCKED) CARD_LOCK_TEXT else Color.WHITE,
            scale * 1.08f,
            maxWidth = bounds.width * 0.78f
        )
        if (state == LevelCardState.LOCKED) {
            drawFittedSprite(
                LOCK_PATH,
                UiBounds(
                    bounds.left + bounds.width * 0.38f,
                    bounds.bottom + bounds.height * 0.24f,
                    bounds.width * 0.24f,
                    bounds.height * 0.28f
                )
            )
            drawStars(
                0,
                bounds.left + bounds.width / 2f,
                bounds.bottom + bounds.height * 0.14f,
                bounds.height * 0.17f,
                bounds.width * 0.86f,
                muted = true
            )
        } else {
            drawStars(
                stars,
                bounds.left + bounds.width / 2f,
                bounds.bottom + bounds.height * 0.22f,
                bounds.height * 0.2f,
                bounds.width * 0.86f
            )
        }
    }

    fun drawPanel(bounds: UiBounds) {
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 3f, bounds.width, bounds.height),
            min(bounds.height * 0.08f, 18f),
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, min(bounds.height * 0.08f, 18f), GOLD)
        fillRoundRect(
            UiBounds(bounds.left + 2f, bounds.bottom + 2f, bounds.width - 4f, bounds.height - 4f),
            min(bounds.height * 0.08f, 16f),
            PANEL_COLOR
        )
    }

    fun drawPaperPanel(bounds: UiBounds) {
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 3f, bounds.width, bounds.height),
            min(bounds.height * 0.12f, 20f),
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, min(bounds.height * 0.12f, 20f), PAPER_BORDER)
        fillRoundRect(
            UiBounds(bounds.left + 3f, bounds.bottom + 3f, bounds.width - 6f, bounds.height - 6f),
            min(bounds.height * 0.12f, 17f),
            PAPER_FACE
        )
    }

    fun drawCarSprite(path: String, bounds: UiBounds) {
        drawPromoCar(bounds)
    }

    fun drawSlider(bounds: UiBounds, value: Float) {
        val fillWidth = bounds.width * value.coerceIn(0f, 1f)
        fillRoundRect(bounds, bounds.height / 2f, BUTTON_SHADOW)
        if (fillWidth > 0f) {
            fillRoundRect(
                UiBounds(bounds.left, bounds.bottom, fillWidth, bounds.height),
                bounds.height / 2f,
                BLUE_FACE
            )
        }
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = GOLD
        shapes.circle(bounds.left + fillWidth, bounds.bottom + bounds.height / 2f, bounds.height * 1.2f, 24)
        shapes.color = Color.WHITE
        shapes.circle(bounds.left + fillWidth, bounds.bottom + bounds.height / 2f, bounds.height * 0.68f, 24)
        shapes.end()
    }

    fun drawText(
        text: String,
        centerX: Float,
        baselineY: Float,
        color: Color = Color.WHITE,
        fontScale: Float = scale,
        maxWidth: Float = Float.MAX_VALUE
    ) {
        val oldX = font.data.scaleX
        val oldY = font.data.scaleY
        font.data.setScale(GameFont.atlasScale(fontScale))
        glyphs.setText(font, text)
        val fit = if (glyphs.width > maxWidth) maxWidth / glyphs.width else 1f
        if (fit < 1f) {
            font.data.setScale(GameFont.atlasScale(fontScale * fit))
            glyphs.setText(font, text)
        }
        batch.begin()
        val x = GameFont.snapToPixel(centerX - glyphs.width / 2f, viewport.unitsPerPixel)
        val y = GameFont.snapToPixel(baselineY, viewport.unitsPerPixel)
        font.color = color
        font.draw(batch, text, x, y)
        batch.end()
        font.data.setScale(oldX, oldY)
    }

    fun drawSprite(path: String, bounds: UiBounds) {
        val texture = textures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        batch.begin()
        batch.draw(texture, bounds.left, bounds.bottom, bounds.width, bounds.height)
        batch.end()
    }

    fun drawFittedSprite(path: String, box: UiBounds) {
        val texture = textures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        val scale = min(box.width / texture.width, box.height / texture.height)
        val width = texture.width * scale
        val height = texture.height * scale
        drawSprite(
            path,
            UiBounds(box.left + (box.width - width) / 2f, box.bottom + (box.height - height) / 2f, width, height)
        )
    }

    fun drawStars(
        count: Int,
        centerX: Float,
        centerY: Float,
        size: Float,
        maxWidth: Float = Float.MAX_VALUE,
        muted: Boolean = false
    ) {
        val iconSize = min(size, maxWidth / 3f)
        val gold = textures[STAR_GOLD_PATH] ?: error("Missing star texture.")
        val outline = textures[STAR_OUTLINE_PATH] ?: error("Missing star texture.")
        val silver = textures[STAR_SILVER_PATH] ?: error("Missing silver star texture.")
        val gap = iconSize * 0.18f
        val width = iconSize * maxOf(gold.width.toFloat() / gold.height, outline.width.toFloat() / outline.height)
        val total = width * 3f + gap * 2f
        repeat(3) { index ->
            val path = when {
                index < count -> STAR_GOLD_PATH
                muted -> STAR_SILVER_PATH
                else -> STAR_OUTLINE_PATH
            }
            drawFittedSprite(
                path,
                UiBounds(centerX - total / 2f + index * (width + gap), centerY - iconSize / 2f, width, iconSize)
            )
        }
    }

    fun dispose() {
        batch.dispose()
        shapes.dispose()
        font.dispose()
    }

    private fun drawCityBackdrop(backdrop: UiBackdrop) {
        val width = viewport.worldWidth
        val height = viewport.worldHeight
        shapes.projectionMatrix = viewport.camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = CITY_SKY
        shapes.rect(0f, height * 0.39f, width, height * 0.61f)
        shapes.color = CITY_HORIZON
        shapes.rect(0f, height * 0.34f, width, height * 0.09f)
        shapes.color = CITY_GROUND
        shapes.rect(0f, 0f, width, height * 0.38f)
        shapes.color = CITY_ROAD
        shapes.triangle(width * 0.08f, 0f, width * 0.92f, 0f, width * 0.62f, height * 0.4f)
        shapes.triangle(width * 0.08f, 0f, width * 0.62f, height * 0.4f, width * 0.38f, height * 0.4f)
        shapes.color = CITY_SIDEWALK
        shapes.triangle(0f, 0f, width * 0.08f, 0f, width * 0.38f, height * 0.4f)
        shapes.triangle(0f, 0f, width * 0.38f, height * 0.4f, width * 0.3f, height * 0.4f)
        shapes.triangle(width * 0.92f, 0f, width, 0f, width * 0.7f, height * 0.4f)
        shapes.triangle(width * 0.92f, 0f, width * 0.7f, height * 0.4f, width * 0.62f, height * 0.4f)
        shapes.color = LANE_MARKING
        shapes.rect(width * 0.495f, height * 0.02f, width * 0.01f, height * 0.08f)
        shapes.rect(width * 0.495f, height * 0.14f, width * 0.01f, height * 0.08f)
        shapes.rect(width * 0.495f, height * 0.26f, width * 0.01f, height * 0.08f)
        shapes.end()

        batch.projectionMatrix = viewport.camera.combined
        batch.begin()
        drawEnvironment(
            "city/buildings/cafe/cafe-building.png",
            UiBounds(-width * 0.04f, height * 0.38f, width * 0.34f, height * 0.28f)
        )
        drawEnvironment(
            "city/buildings/apartment/apartment-building.png",
            UiBounds(width * 0.08f, height * 0.42f, width * 0.28f, height * 0.24f)
        )
        drawEnvironment(
            "city/buildings/office/office-building.png",
            UiBounds(width * 0.66f, height * 0.39f, width * 0.36f, height * 0.29f)
        )
        drawEnvironment(
            "city/buildings/convenience-store/convenience-store.png",
            UiBounds(width * 0.73f, height * 0.42f, width * 0.28f, height * 0.23f)
        )
        drawEnvironment(
            "nature/trees/tree-green-leafy.png",
            UiBounds(-width * 0.08f, height * 0.43f, width * 0.34f, height * 0.34f)
        )
        drawEnvironment(
            "nature/trees/tree-pink-flowering.png",
            UiBounds(width * 0.77f, height * 0.42f, width * 0.32f, height * 0.34f)
        )
        drawEnvironment(
            "nature/flower-beds/flower-bed-purple.png",
            UiBounds(0f, height * 0.34f, width * 0.37f, height * 0.09f)
        )
        drawEnvironment(
            "nature/flower-beds/flower-bed-purple.png",
            UiBounds(width * 0.63f, height * 0.34f, width * 0.37f, height * 0.09f)
        )
        batch.end()
        if (backdrop == UiBackdrop.HOME) {
            drawPromoCar(UiBounds(width * 0.35f, height * 0.02f, width * 0.3f, height * 0.2f))
        }
    }

    private fun drawEnvironment(path: String, bounds: UiBounds) {
        val texture = environmentTextures[path] ?: return
        drawTextureFit(texture, bounds)
    }

    private fun drawPromoCar(bounds: UiBounds) {
        val centerX = bounds.left + bounds.width / 2f
        val centerY = bounds.bottom + bounds.height / 2f
        val bodyWidth = bounds.width * PROMO_BODY_WIDTH_RATIO
        val bodyHeight = bounds.height * PROMO_BODY_LENGTH_RATIO
        val left = centerX - bodyWidth / 2f
        val bottom = centerY - bodyHeight / 2f

        shapes.projectionMatrix = viewport.camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = PROMO_SHADOW
        shapes.rect(left - bounds.width * PROMO_SHADOW_GROWTH, bottom - bounds.height * PROMO_SHADOW_OFFSET,
            bodyWidth + bounds.width * PROMO_SHADOW_GROWTH * 2f,
            bodyHeight + bounds.height * PROMO_SHADOW_GROWTH)
        shapes.color = PROMO_WHEEL
        val wheelWidth = bodyWidth * PROMO_WHEEL_WIDTH_RATIO
        val wheelHeight = bodyHeight * PROMO_WHEEL_LENGTH_RATIO
        val wheelX = left - wheelWidth * PROMO_WHEEL_OVERHANG
        val wheelY = bottom + bodyHeight * PROMO_WHEEL_AXLE_RATIO
        shapes.rect(wheelX, wheelY, wheelWidth, wheelHeight)
        shapes.rect(wheelX + bodyWidth, wheelY, wheelWidth, wheelHeight)
        shapes.rect(wheelX, bottom + bodyHeight * (1f - PROMO_WHEEL_AXLE_RATIO) - wheelHeight,
            wheelWidth, wheelHeight)
        shapes.rect(wheelX + bodyWidth, bottom + bodyHeight * (1f - PROMO_WHEEL_AXLE_RATIO) - wheelHeight,
            wheelWidth, wheelHeight)
        shapes.color = PROMO_RED
        shapes.rect(left, bottom, bodyWidth, bodyHeight)
        shapes.color = PROMO_GLASS
        shapes.rect(
            left + bodyWidth * PROMO_WINDOW_INSET,
            bottom + bodyHeight * PROMO_REAR_WINDOW_Y,
            bodyWidth * (1f - PROMO_WINDOW_INSET * 2f),
            bodyHeight * PROMO_WINDOW_LENGTH
        )
        shapes.rect(
            left + bodyWidth * PROMO_WINDOW_INSET,
            bottom + bodyHeight * PROMO_FRONT_WINDOW_Y,
            bodyWidth * (1f - PROMO_WINDOW_INSET * 2f),
            bodyHeight * PROMO_WINDOW_LENGTH
        )
        shapes.color = PROMO_LIGHT
        val lampWidth = bodyWidth * PROMO_LAMP_WIDTH
        shapes.rect(left + bodyWidth * PROMO_LAMP_X, bottom + bodyHeight * PROMO_FRONT_LAMP_Y,
            lampWidth, bodyHeight * PROMO_LAMP_LENGTH)
        shapes.rect(left + bodyWidth * (1f - PROMO_LAMP_X) - lampWidth,
            bottom + bodyHeight * PROMO_FRONT_LAMP_Y, lampWidth, bodyHeight * PROMO_LAMP_LENGTH)
        shapes.end()
    }

    private fun drawTextureFit(texture: Texture, bounds: UiBounds) {
        val factor = min(bounds.width / texture.width, bounds.height / texture.height)
        val width = texture.width * factor
        val height = texture.height * factor
        batch.draw(
            texture,
            bounds.left + (bounds.width - width) / 2f,
            bounds.bottom + (bounds.height - height) / 2f,
            width,
            height
        )
    }

    private fun fillRoundRect(bounds: UiBounds, requestedRadius: Float, color: Color) {
        val radius = min(requestedRadius, min(bounds.width, bounds.height) / 2f).coerceAtLeast(0f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = color
        shapes.rect(bounds.left + radius, bounds.bottom, max(0f, bounds.width - radius * 2f), bounds.height)
        shapes.rect(bounds.left, bounds.bottom + radius, bounds.width, max(0f, bounds.height - radius * 2f))
        shapes.circle(bounds.left + radius, bounds.bottom + radius, radius, 24)
        shapes.circle(bounds.right - radius, bounds.bottom + radius, radius, 24)
        shapes.circle(bounds.right - radius, bounds.top - radius, radius, 24)
        shapes.circle(bounds.left + radius, bounds.top - radius, radius, 24)
        shapes.end()
    }

    private fun drawSymbol(symbol: UiButtonSymbol, bounds: UiBounds, color: Color) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = color
        when (symbol) {
            UiButtonSymbol.PLAY -> shapes.triangle(
                bounds.left + bounds.width * 0.25f,
                bounds.bottom + bounds.height * 0.12f,
                bounds.left + bounds.width * 0.25f,
                bounds.top - bounds.height * 0.12f,
                bounds.right - bounds.width * 0.12f,
                bounds.bottom + bounds.height / 2f
            )
            UiButtonSymbol.GRID -> {
                val gap = bounds.width * 0.1f
                val side = (bounds.width - gap * 4f) / 3f
                repeat(3) { row ->
                    repeat(3) { column ->
                        shapes.rect(
                            bounds.left + gap + column * (side + gap),
                            bounds.bottom + gap + row * (side + gap),
                            side,
                            side
                        )
                    }
                }
            }
            UiButtonSymbol.SETTINGS -> {
                val centerX = bounds.left + bounds.width / 2f
                val centerY = bounds.bottom + bounds.height / 2f
                val tooth = bounds.width * 0.18f
                repeat(8) { index ->
                    val angle = Math.toRadians(index * 45.0)
                    shapes.circle(
                        centerX + cos(angle).toFloat() * bounds.width * 0.29f,
                        centerY + sin(angle).toFloat() * bounds.height * 0.29f,
                        tooth / 2f,
                        12
                    )
                }
                shapes.circle(centerX, centerY, bounds.width * 0.32f, 24)
                shapes.color = BLUE_FACE
                shapes.circle(centerX, centerY, bounds.width * 0.12f, 24)
            }
            UiButtonSymbol.NONE -> Unit
        }
        shapes.end()
    }

    companion object {
        const val STAR_GOLD_PATH = "ui/icons/star-gold.png"
        const val STAR_OUTLINE_PATH = "ui/icons/star-outline.png"
        const val STAR_SILVER_PATH = "ui/icons/star-silver.png"
        const val COIN_ICON_PATH = "ui/icons/coin-icon.png"
        const val LOCK_PATH = "ui/icons/lock-icon.png"
        const val MUSIC_ON_PATH = "ui/icons/music-on-icon.png"
        const val MUSIC_OFF_PATH = "ui/icons/music-off-icon.png"
        const val SOUND_ON_PATH = "ui/icons/sound-on-icon.png"
        const val SOUND_OFF_PATH = "ui/icons/sound-off-icon.png"

        private val BACKGROUND = Color(0.035f, 0.055f, 0.095f, 1f)
        private val BLUE_FACE = Color(0.06f, 0.46f, 0.78f, 1f)
        private val GREEN_FACE = Color(0.08f, 0.64f, 0.22f, 1f)
        private val ORANGE_FACE = Color(0.91f, 0.42f, 0.08f, 1f)
        private val RED_FACE = Color(0.77f, 0.08f, 0.12f, 1f)
        private val DISABLED_FACE = Color(0.24f, 0.31f, 0.4f, 1f)
        private val PANEL_COLOR = Color(0.035f, 0.12f, 0.23f, 1f)
        private val BUTTON_BORDER = Color(0.96f, 0.86f, 0.55f, 1f)
        private val BUTTON_SHADOW = Color(0.02f, 0.09f, 0.17f, 0.92f)
        private val SYMBOL_COLOR = Color.WHITE
        private val BRAND_SHADOW = Color(0.03f, 0.12f, 0.24f, 0.88f)
        private val PROMO_SHADOW = Color(0.02f, 0.08f, 0.12f, 0.5f)
        private val PROMO_WHEEL = Color(0.035f, 0.055f, 0.075f, 1f)
        private val PROMO_RED = Color(0.84f, 0.16f, 0.2f, 1f)
        private val PROMO_GLASS = Color(0.16f, 0.31f, 0.43f, 1f)
        private val PROMO_LIGHT = Color(1f, 0.91f, 0.62f, 1f)
        const val PROMO_BODY_WIDTH_RATIO = 0.42f
        const val PROMO_BODY_LENGTH_RATIO = 0.88f
        const val PROMO_SHADOW_GROWTH = 0.025f
        const val PROMO_SHADOW_OFFSET = 0.02f
        const val PROMO_WHEEL_WIDTH_RATIO = 0.14f
        const val PROMO_WHEEL_LENGTH_RATIO = 0.15f
        const val PROMO_WHEEL_OVERHANG = 0.72f
        const val PROMO_WHEEL_AXLE_RATIO = 0.25f
        const val PROMO_WINDOW_INSET = 0.16f
        const val PROMO_REAR_WINDOW_Y = 0.17f
        const val PROMO_FRONT_WINDOW_Y = 0.58f
        const val PROMO_WINDOW_LENGTH = 0.21f
        const val PROMO_LAMP_WIDTH = 0.14f
        const val PROMO_LAMP_X = 0.21f
        const val PROMO_FRONT_LAMP_Y = 0.89f
        const val PROMO_LAMP_LENGTH = 0.055f
        private val BRAND_BLUE = Color(0.25f, 0.85f, 1f, 1f)
        private val CARD_GREEN = Color(0.07f, 0.56f, 0.26f, 1f)
        private val CARD_YELLOW = Color(0.94f, 0.67f, 0.12f, 1f)
        private val CARD_GREY = Color(0.39f, 0.48f, 0.58f, 1f)
        private val CARD_BORDER = Color(0.85f, 0.94f, 0.98f, 1f)
        private val CARD_HIGHLIGHT = Color(1f, 1f, 1f, 0.16f)
        private val CARD_LOCK_TEXT = Color(0.86f, 0.91f, 0.96f, 1f)
        private val PAPER_BORDER = Color(0.48f, 0.28f, 0.12f, 1f)
        private val PAPER_FACE = Color(0.98f, 0.9f, 0.71f, 1f)
        private val GOLD = Color(1f, 0.72f, 0.08f, 1f)
        private val TITLE = Color(1f, 0.82f, 0.18f, 1f)
        private val MUTED = Color(0.63f, 0.72f, 0.83f, 1f)
        private val CITY_SKY = Color(0.3f, 0.68f, 0.89f, 1f)
        private val CITY_HORIZON = Color(0.63f, 0.8f, 0.67f, 1f)
        private val CITY_GROUND = Color(0.27f, 0.55f, 0.25f, 1f)
        private val CITY_ROAD = Color(0.2f, 0.23f, 0.28f, 1f)
        private val CITY_SIDEWALK = Color(0.65f, 0.67f, 0.58f, 1f)
        private val LANE_MARKING = Color(0.94f, 0.92f, 0.72f, 1f)
        private val PAGE_DOT = Color(0.78f, 0.86f, 0.91f, 1f)
    }
}

enum class LevelCardState {
    COMPLETED,
    CURRENT,
    UNLOCKED,
    LOCKED
}
