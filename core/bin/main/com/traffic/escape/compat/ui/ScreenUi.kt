package com.traffic.escape.compat.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.NinePatch
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.viewport.ScreenViewport
import com.badlogic.gdx.utils.Align
import com.traffic.escape.compat.dev.DeveloperScreenUiConfig
import com.traffic.escape.compat.dev.DeveloperTextAlignment
import com.traffic.escape.compat.dev.DeveloperUiConfigContext
import com.traffic.escape.compat.settings.UiSettingsRepository
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal const val SCREEN_FADE_DURATION_SECONDS = 0.18f

internal fun screenFadeOverlayAlpha(elapsedSeconds: Float): Float =
    (1f - elapsedSeconds.coerceAtLeast(0f) / SCREEN_FADE_DURATION_SECONDS).coerceIn(0f, 1f)

internal fun coverImageBounds(
    viewportWidth: Float,
    viewportHeight: Float,
    textureWidth: Float,
    textureHeight: Float
): UiBounds {
    require(viewportWidth > 0f && viewportHeight > 0f && textureWidth > 0f && textureHeight > 0f) {
        "Viewport and texture dimensions must be positive."
    }
    val imageScale = max(viewportWidth / textureWidth, viewportHeight / textureHeight)
    val imageWidth = textureWidth * imageScale
    val imageHeight = textureHeight * imageScale
    return UiBounds(
        (viewportWidth - imageWidth) / 2f,
        (viewportHeight - imageHeight) / 2f,
        imageWidth,
        imageHeight
    )
}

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

enum class UiHomeButtonStyle {
    BLUE,
    PURPLE,
    METALLIC
}

enum class UiHomeGlyph {
    INFO,
    SETTINGS,
    GRID,
    HELP,
    ABOUT,
    STAR,
    GAMES,
    EXIT
}

enum class UiSettingGlyph {
    VIBRATION,
    SCALE,
    ORIENTATION,
    PRIVACY,
    ABOUT
}

enum class UiAboutActionGlyph {
    RATING,
    SHARE,
    CONTACT
}

enum class UiBackdrop {
    CITY,
    HOME,
    HOME_SCENE,
    MODERN_MENU,
    SPLASH,
    LOADING,
    VICTORY,
    FAILED,
    TUTORIAL
}

internal const val MIN_UI_TOUCH_TARGET = 44f

class ScreenUi(
    private val textures: Map<String, Texture>,
    private val environmentTextures: Map<String, Texture> = emptyMap(),
    private val carTextures: Map<String, Texture> = emptyMap(),
    private val uiSettings: UiSettingsRepository,
    private val screenName: String = "default"
) {
    val viewport = ScreenViewport()
    private val batch = SpriteBatch()
    private val shapes = ShapeRenderer()
    private val font = GameFont.create()
    private val glyphs = GlyphLayout()
    private val italicTextTransform = Matrix4()
    private val savedTextTransform = Matrix4()
    private val pointer = Vector3()
    private val levelSelectPanelPatch by lazy {
        NinePatch(textures.getValue("ui/level-select/panel.png"), 30, 30, 30, 30)
    }
    private val levelSelectTilePatch by lazy {
        NinePatch(textures.getValue("ui/level-select/tile-background-tight.png"), 12, 12, 12, 12)
    }
    private var transitionElapsed = 0f
    private var homeAnimationElapsed = 0f
    private var cityAmbientElapsed = 0f
    private val homePlayArrowRegion by lazy {
        val texture = textures[HOME_PLAY_ARROW_PATH]
            ?: error("No loaded UI texture is mapped to '$HOME_PLAY_ARROW_PATH'.")
        TextureRegion(texture)
    }
    private val homePlayArrowMirroredRegion by lazy {
        TextureRegion(homePlayArrowRegion).apply { flip(true, false) }
    }
    private val homePlayArrowTint = Color.WHITE.cpy()
    private val transitionShade = Color(0f, 0f, 0f, 1f)
    private val scale: Float
        get() = min(viewport.worldWidth / 360f, viewport.worldHeight / 700f)
            .coerceIn(0.75f, 1.4f)
    private val developerConfig: DeveloperScreenUiConfig?
        get() = DeveloperUiConfigContext.current?.screen(screenName)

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
        val configuredBackground = developerConfig?.backgroundColor?.let(Color::valueOf) ?: background
        Gdx.gl.glClearColor(
            configuredBackground.r,
            configuredBackground.g,
            configuredBackground.b,
            configuredBackground.a
        )
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        drawCityBackdrop(backdrop)
    }

    fun drawDimOverlay(alpha: Float) {
        val blendingEnabled = Gdx.gl.glIsEnabled(GL20.GL_BLEND)
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
        DIM_OVERLAY_COLOR.a = alpha.coerceIn(0f, 1f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = DIM_OVERLAY_COLOR
        shapes.rect(0f, 0f, viewport.worldWidth, viewport.worldHeight)
        shapes.end()
        if (!blendingEnabled) Gdx.gl.glDisable(GL20.GL_BLEND)
    }

    fun finishFrame(delta: Float) {
        homeAnimationElapsed = (homeAnimationElapsed + delta.coerceAtLeast(0f)) %
            HOME_ANIMATION_LOOP_SECONDS
        cityAmbientElapsed = (cityAmbientElapsed + delta.coerceIn(0f, 0.1f)) %
            CITY_AMBIENT_LOOP_SECONDS
        transitionElapsed = (transitionElapsed + delta.coerceAtLeast(0f))
            .coerceAtMost(SCREEN_FADE_DURATION_SECONDS)
        val alpha = screenFadeOverlayAlpha(transitionElapsed)
        if (alpha <= 0f) return

        transitionShade.a = alpha
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = transitionShade
        shapes.rect(0f, 0f, viewport.worldWidth, viewport.worldHeight)
        shapes.end()
    }

    fun drawFailureIcon(centerX: Float, centerY: Float, size: Float) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = FAILURE_ICON_SHADOW
        shapes.circle(centerX, centerY - size * 0.035f, size * 0.53f, 48)
        shapes.color = FAILURE_ICON_BORDER
        shapes.circle(centerX, centerY, size * 0.51f, 48)
        shapes.color = FAILURE_ICON_FACE
        shapes.circle(centerX, centerY, size * 0.44f, 48)
        drawFailureCross(centerX, centerY - size * 0.018f, size, FAILURE_X_SHADOW)
        drawFailureCross(centerX, centerY, size, Color.WHITE)
        shapes.end()
    }

    fun drawLoadingIndicator(centerX: Float, centerY: Float, radius: Float, elapsed: Float) {
        val segments = 12
        val phase = (elapsed.coerceAtLeast(0f) * LOADING_ROTATIONS_PER_SECOND) % 1f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        repeat(segments) { index ->
            val angle = (phase - index.toFloat() / segments) * Math.PI * 2.0
            val trail = (1f - index.toFloat() / segments).coerceIn(0.18f, 1f)
            transitionShade.set(GOLD).a = trail
            shapes.color = transitionShade
            shapes.circle(
                centerX + cos(angle).toFloat() * radius,
                centerY + sin(angle).toFloat() * radius,
                radius * 0.13f,
                12
            )
        }
        shapes.end()
    }

    private fun drawFailureBackdrop(width: Float, height: Float) {
        drawCityBackdrop(UiBackdrop.CITY)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        repeat(FAILURE_GRADIENT_STEPS) { index ->
            val fraction = index.toFloat() / (FAILURE_GRADIENT_STEPS - 1)
            shapes.color = FAILURE_BLUE_BOTTOM.cpy().lerp(FAILURE_RED_TOP, fraction)
                .also { it.a = 0.9f }
            val bottom = height * index / FAILURE_GRADIENT_STEPS
            val top = height * (index + 1) / FAILURE_GRADIENT_STEPS
            shapes.rect(0f, bottom, width, top - bottom + 1f)
        }
        val board = UiBounds(width * 0.12f, height * 0.19f, width * 0.76f, height * 0.58f)
        shapes.color = FAILURE_BOARD_FACE
        shapes.rect(board.left, board.bottom, board.width, board.height)
        shapes.color = FAILURE_BOARD_GRID
        repeat(9) { index ->
            val fraction = index / 8f
            shapes.rect(board.left + board.width * fraction, board.bottom, 1.5f, board.height)
            shapes.rect(board.left, board.bottom + board.height * fraction, board.width, 1.5f)
        }
        shapes.color = FAILURE_CAR_GHOST
        shapes.rect(board.left + board.width * 0.14f, board.bottom + board.height * 0.11f,
            board.width * 0.19f, board.height * 0.12f)
        shapes.rect(board.left + board.width * 0.53f, board.bottom + board.height * 0.28f,
            board.width * 0.12f, board.height * 0.24f)
        shapes.rect(board.left + board.width * 0.31f, board.bottom + board.height * 0.63f,
            board.width * 0.23f, board.height * 0.12f)
        shapes.end()
    }

    private fun drawTutorialBackdrop(width: Float, height: Float) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        repeat(TUTORIAL_GRADIENT_STEPS) { index ->
            val fraction = index.toFloat() / (TUTORIAL_GRADIENT_STEPS - 1)
            shapes.color = TUTORIAL_BLUE_BOTTOM.cpy().lerp(TUTORIAL_BLUE_TOP, fraction)
            val bottom = height * index / TUTORIAL_GRADIENT_STEPS
            val top = height * (index + 1) / TUTORIAL_GRADIENT_STEPS
            shapes.rect(0f, bottom, width, top - bottom + 1f)
        }
        shapes.color = TUTORIAL_LIGHT
        shapes.circle(width * 0.1f, height * 0.93f, width * 0.19f, 32)
        shapes.circle(width * 0.9f, height * 0.88f, width * 0.16f, 32)
        shapes.end()
    }

    private fun drawFailureCross(centerX: Float, centerY: Float, size: Float, color: Color) {
        val halfLength = size * 0.24f
        val halfWidth = size * 0.055f
        val diagonal = 0.70710677f
        shapes.color = color
        listOf(1f, -1f).forEach { direction ->
            val directionX = diagonal
            val directionY = diagonal * direction
            val perpendicularX = -directionY * halfWidth
            val perpendicularY = directionX * halfWidth
            val startX = centerX - directionX * halfLength
            val startY = centerY - directionY * halfLength
            val endX = centerX + directionX * halfLength
            val endY = centerY + directionY * halfLength
            shapes.triangle(
                startX + perpendicularX, startY + perpendicularY,
                startX - perpendicularX, startY - perpendicularY,
                endX - perpendicularX, endY - perpendicularY
            )
            shapes.triangle(
                startX + perpendicularX, startY + perpendicularY,
                endX - perpendicularX, endY - perpendicularY,
                endX + perpendicularX, endY + perpendicularY
            )
        }
    }

    private fun drawTutorialArrow(startX: Float, startY: Float, endX: Float, endY: Float, thickness: Float) {
        val headLength = thickness * 2.4f
        val headWidth = thickness * 1.8f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = TUTORIAL_ARROW
        if (kotlin.math.abs(endX - startX) >= kotlin.math.abs(endY - startY)) {
            if (endX >= startX) {
                shapes.rect(startX, startY - thickness / 2f, (endX - startX - headLength).coerceAtLeast(0f), thickness)
                shapes.triangle(endX, startY, endX - headLength, startY + headWidth, endX - headLength, startY - headWidth)
            } else {
                shapes.rect(endX + headLength, startY - thickness / 2f,
                    (startX - endX - headLength).coerceAtLeast(0f), thickness)
                shapes.triangle(endX, startY, endX + headLength, startY + headWidth, endX + headLength, startY - headWidth)
            }
        } else if (endY >= startY) {
            shapes.rect(startX - thickness / 2f, startY, thickness, (endY - startY - headLength).coerceAtLeast(0f))
            shapes.triangle(endX, endY, endX + headWidth, endY - headLength, endX - headWidth, endY - headLength)
        } else {
            shapes.rect(startX - thickness / 2f, endY + headLength,
                thickness, (startY - endY - headLength).coerceAtLeast(0f))
            shapes.triangle(endX, endY, endX + headWidth, endY + headLength, endX - headWidth, endY + headLength)
        }
        shapes.end()
    }

    private fun drawTutorialHand(centerX: Float, tipY: Float, cellHeight: Float) {
        val fingerWidth = cellHeight * 0.18f
        val fingerHeight = cellHeight * 0.62f
        val palmWidth = cellHeight * 0.62f
        val palmHeight = cellHeight * 0.48f
        val finger = UiBounds(centerX - fingerWidth / 2f, tipY - fingerHeight * 0.72f,
            fingerWidth, fingerHeight)
        val palm = UiBounds(centerX - palmWidth / 2f, tipY - fingerHeight - palmHeight * 0.36f,
            palmWidth, palmHeight)
        fillRoundRect(
            UiBounds(finger.left - 1.5f, finger.bottom - 1.5f, finger.width + 3f, finger.height + 3f),
            fingerWidth / 2f,
            TUTORIAL_HAND_OUTLINE
        )
        fillRoundRect(
            UiBounds(palm.left - 1.5f, palm.bottom - 1.5f, palm.width + 3f, palm.height + 3f),
            palmWidth * 0.3f,
            TUTORIAL_HAND_OUTLINE
        )
        fillRoundRect(finger, fingerWidth / 2f, TUTORIAL_HAND)
        fillRoundRect(palm, palmWidth * 0.3f, TUTORIAL_HAND)
    }

    private fun drawTutorialCar(path: String, bounds: UiBounds, rotation: Float) {
        val texture = carTextures[path] ?: error("No loaded car texture is mapped to '$path'.")
        val rotated = rotation % 180f != 0f
        val visualWidth = if (rotated) texture.height.toFloat() else texture.width.toFloat()
        val visualHeight = if (rotated) texture.width.toFloat() else texture.height.toFloat()
        val spriteScale = min(bounds.width / visualWidth, bounds.height / visualHeight)
        val spriteWidth = texture.width * spriteScale
        val spriteHeight = texture.height * spriteScale
        val left = bounds.left + (bounds.width - spriteWidth) / 2f
        val bottom = bounds.bottom + (bounds.height - spriteHeight) / 2f
        batch.begin()
        batch.draw(
            texture,
            left,
            bottom,
            spriteWidth / 2f,
            spriteHeight / 2f,
            spriteWidth,
            spriteHeight,
            1f,
            1f,
            rotation,
            0,
            0,
            texture.width,
            texture.height,
            false,
            false
        )
        batch.end()
    }

    fun drawLoadingBar(bounds: UiBounds, elapsed: Float) {
        fillRoundRect(bounds, bounds.height / 2f, BUTTON_BORDER)
        val inset = max(1f, bounds.height * 0.16f)
        val track = UiBounds(
            bounds.left + inset,
            bounds.bottom + inset,
            bounds.width - inset * 2f,
            bounds.height - inset * 2f
        )
        fillRoundRect(track, track.height / 2f, BUTTON_SHADOW)
        val segmentWidth = track.width * 0.34f
        val travel = (track.width - segmentWidth).coerceAtLeast(0f)
        val phase = (elapsed.coerceAtLeast(0f) * 0.7f) % 2f
        val position = if (phase <= 1f) phase else 2f - phase
        fillRoundRect(
            UiBounds(track.left + travel * position, track.bottom, segmentWidth, track.height),
            track.height / 2f,
            GREEN_FACE
        )
    }

    fun drawVictoryRibbon(bounds: UiBounds, title: String) {
        drawRibbon(bounds, title, VICTORY_RIBBON_BORDER, VICTORY_RIBBON_FACE, VICTORY_RIBBON_TAIL)
    }

    fun drawFailureRibbon(bounds: UiBounds, title: String) {
        drawRibbon(bounds, title, FAILURE_RIBBON_BORDER, FAILURE_RIBBON_FACE, FAILURE_RIBBON_TAIL)
    }

    fun drawFailureBarrier(bounds: UiBounds) {
        val beam = UiBounds(bounds.left, bounds.bottom + bounds.height * 0.3f,
            bounds.width, bounds.height * 0.52f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = FAILURE_ICON_SHADOW
        shapes.rect(bounds.left + bounds.width * 0.18f, bounds.bottom, bounds.width * 0.1f,
            bounds.height * 0.34f)
        shapes.rect(bounds.left + bounds.width * 0.72f, bounds.bottom, bounds.width * 0.1f,
            bounds.height * 0.34f)
        shapes.color = FAILURE_BARRIER_STAND
        shapes.rect(bounds.left + bounds.width * 0.14f, bounds.bottom, bounds.width * 0.18f,
            bounds.height * 0.08f)
        shapes.rect(bounds.left + bounds.width * 0.68f, bounds.bottom, bounds.width * 0.18f,
            bounds.height * 0.08f)
        shapes.end()
        fillRoundRect(
            UiBounds(beam.left, beam.bottom - 3f, beam.width, beam.height),
            beam.height * 0.2f,
            BUTTON_SHADOW
        )
        fillRoundRect(beam, beam.height * 0.2f, FAILURE_BARRIER_BORDER)
        val face = UiBounds(beam.left + 3f, beam.bottom + 3f, beam.width - 6f, beam.height - 6f)
        fillRoundRect(face, face.height * 0.18f, Color.WHITE)
        repeat(5) { index ->
            val stripeWidth = face.width * 0.095f
            val stripeHeight = face.height * 0.72f
            val stripeX = face.left + face.width * (0.12f + index * 0.17f)
            fillRoundRect(
                UiBounds(stripeX, face.bottom + (face.height - stripeHeight) / 2f, stripeWidth, stripeHeight),
                stripeWidth * 0.18f,
                FAILURE_BARRIER_ORANGE
            )
        }
    }

    fun drawTutorialIllustration(bounds: UiBounds, page: Int) {
        require(page in 0..2)
        val pageBoardBounds = if (page == 2) {
            UiBounds(bounds.left, bounds.bottom + bounds.height * 0.22f, bounds.width, bounds.height * 0.78f)
        } else {
            bounds
        }
        val columns = 6
        val rows = 4
        val cell = min(pageBoardBounds.width / columns, pageBoardBounds.height / rows)
        val boardWidth = cell * columns
        val boardHeight = cell * rows
        val board = UiBounds(
            pageBoardBounds.left + (pageBoardBounds.width - boardWidth) / 2f,
            pageBoardBounds.bottom + (pageBoardBounds.height - boardHeight) / 2f,
            boardWidth,
            boardHeight
        )
        val radius = min(cell * 0.18f, 18f)
        fillRoundRect(UiBounds(board.left, board.bottom - 3f, board.width, board.height), radius, BUTTON_SHADOW)
        fillRoundRect(board, radius, TUTORIAL_BOARD_BORDER)
        val surface = UiBounds(board.left + 2f, board.bottom + 2f, board.width - 4f, board.height - 4f)
        fillRoundRect(surface, radius * 0.8f, TUTORIAL_BOARD_SURFACE)
        val cellWidth = surface.width / columns
        val cellHeight = surface.height / rows
        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color = TUTORIAL_BOARD_GRID
        for (column in 1 until columns) {
            val x = surface.left + cellWidth * column
            shapes.line(x, surface.bottom, x, surface.top)
        }
        for (row in 1 until rows) {
            val y = surface.bottom + cellHeight * row
            shapes.line(surface.left, y, surface.right, y)
        }
        shapes.end()

        fun drawCar(column: Int, row: Int, length: Int, horizontal: Boolean, path: String) {
            val carBounds = if (horizontal) {
                UiBounds(
                    surface.left + cellWidth * (column + 0.06f),
                    surface.bottom + cellHeight * (row + 0.09f),
                    cellWidth * (length - 0.12f),
                    cellHeight * 0.82f
                )
            } else {
                UiBounds(
                    surface.left + cellWidth * (column + 0.09f),
                    surface.bottom + cellHeight * (row + 0.06f),
                    cellWidth * 0.82f,
                    cellHeight * (length - 0.12f)
                )
            }
            drawTutorialCar(path, carBounds, if (horizontal) 90f else 0f)
        }

        drawCar(2, 1, 2, true, TUTORIAL_TARGET_CAR_PATH)
        if (page == 2) {
            drawCar(0, 0, 2, false, TUTORIAL_VERTICAL_CAR_PATH)
            drawCar(5, 2, 2, false, TUTORIAL_HORIZONTAL_CAR_PATH)
            drawCar(3, 0, 2, true, TUTORIAL_HORIZONTAL_CAR_PATH)
        } else {
            drawCar(0, 0, 2, true, TUTORIAL_HORIZONTAL_CAR_PATH)
            drawCar(4, 0, 2, false, TUTORIAL_VERTICAL_CAR_PATH)
            drawCar(5, 1, 2, false, TUTORIAL_VERTICAL_CAR_PATH)
            drawCar(2, 3, 2, true, TUTORIAL_ALT_CAR_PATH)
        }

        val targetCenterX = surface.left + cellWidth * 3f
        val targetCenterY = surface.bottom + cellHeight * 1.5f
        if (page == 0) {
            drawTutorialArrow(
                targetCenterX + cellWidth * 0.45f,
                targetCenterY + cellHeight * 0.35f,
                targetCenterX + cellWidth * 1.55f,
                targetCenterY + cellHeight * 0.35f,
                cellHeight * 0.12f
            )
            drawTutorialHand(targetCenterX, surface.bottom + cellHeight * 1.03f, cellHeight)
        } else if (page == 1) {
            drawTutorialArrow(
                surface.left + cellWidth * 1.2f,
                surface.bottom + cellHeight * 0.42f,
                surface.left + cellWidth * 0.25f,
                surface.bottom + cellHeight * 0.42f,
                cellHeight * 0.12f
            )
            drawTutorialArrow(
                surface.left + cellWidth * 5.55f,
                surface.bottom + cellHeight * 0.25f,
                surface.left + cellWidth * 5.55f,
                surface.bottom + cellHeight * 1.18f,
                cellHeight * 0.12f
            )
        } else {
            drawTutorialArrow(
                targetCenterX + cellWidth * 0.45f,
                targetCenterY,
                surface.right - cellWidth * 0.08f,
                targetCenterY,
                cellHeight * 0.16f
            )
            val controlsHeight = min(bounds.height * 0.2f, 44f)
            val controlsWidth = bounds.width * 0.34f
            val gap = bounds.width * 0.05f
            val controlsLeft = bounds.left + (bounds.width - controlsWidth * 2f - gap) / 2f
            drawPillButton(
                UiBounds(controlsLeft, bounds.bottom, controlsWidth, controlsHeight),
                "UNDO",
                UiButtonStyle.BLUE,
                iconPath = "ui/buttons/restart-button.png",
                glossy = true
            )
            drawPillButton(
                UiBounds(controlsLeft + controlsWidth + gap, bounds.bottom, controlsWidth, controlsHeight),
                "HINT",
                UiButtonStyle.BLUE,
                iconPath = "ui/buttons/hint-button.png",
                glossy = true
            )
        }
    }

    fun drawTutorialProgressDots(centerX: Float, centerY: Float, count: Int, activeIndex: Int) {
        require(count > 0 && activeIndex in 0 until count)
        val radius = min(7f, max(4f, viewport.worldHeight * 0.008f))
        val spacing = radius * 3.2f
        val startX = centerX - spacing * (count - 1) / 2f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        repeat(count) { index ->
            shapes.color = TUTORIAL_DOT_BORDER
            shapes.circle(startX + index * spacing, centerY, radius * 1.35f, 20)
            shapes.color = if (index == activeIndex) GREEN_HIGHLIGHT else TUTORIAL_DOT
            shapes.circle(startX + index * spacing, centerY, radius, 20)
        }
        shapes.end()
    }

    private fun drawRibbon(bounds: UiBounds, title: String, border: Color, face: Color, tail: Color) {
        val tailWidth = bounds.width * 0.1f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = tail
        shapes.triangle(
            bounds.left + tailWidth,
            bounds.bottom + bounds.height * 0.75f,
            bounds.left - tailWidth * 0.55f,
            bounds.bottom + bounds.height * 0.46f,
            bounds.left + tailWidth,
            bounds.bottom + bounds.height * 0.12f
        )
        shapes.triangle(
            bounds.right - tailWidth,
            bounds.bottom + bounds.height * 0.75f,
            bounds.right + tailWidth * 0.55f,
            bounds.bottom + bounds.height * 0.46f,
            bounds.right - tailWidth,
            bounds.bottom + bounds.height * 0.12f
        )
        shapes.end()
        val radius = min(bounds.height * 0.28f, 20f)
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 4f, bounds.width, bounds.height),
            radius,
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, radius, border)
        fillRoundRect(
            UiBounds(bounds.left + 3f, bounds.bottom + 3f, bounds.width - 6f, bounds.height - 6f),
            max(1f, radius - 3f),
            face
        )
        drawText(
            title,
            bounds.left + bounds.width / 2f,
            bounds.bottom + bounds.height * 0.56f,
            Color.WHITE,
            scale * 1.02f,
            bounds.width * 0.78f
        )
    }

    fun drawParkingPreview(bounds: UiBounds, carPath: String) {
        val radius = min(bounds.height * 0.12f, bounds.width * 0.12f)
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 3f, bounds.width, bounds.height),
            radius,
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, radius, BUTTON_BORDER)
        val lot = UiBounds(
            bounds.left + 2f,
            bounds.bottom + 2f,
            bounds.width - 4f,
            bounds.height - 4f
        )
        fillRoundRect(lot, max(1f, radius - 2f), CITY_ROAD)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = CITY_GROUND
        shapes.rect(lot.left, lot.bottom, lot.width * 0.13f, lot.height)
        shapes.rect(lot.right - lot.width * 0.13f, lot.bottom, lot.width * 0.13f, lot.height)
        shapes.color = LANE_MARKING
        shapes.rect(lot.left + lot.width * 0.13f, lot.bottom + lot.height * 0.13f, lot.width * 0.74f, max(1.5f, lot.height * 0.018f))
        shapes.end()

        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color = Color(1f, 0.96f, 0.79f, 1f)
        val bayTop = lot.top - lot.height * 0.12f
        val bayBottom = lot.bottom + lot.height * 0.16f
        listOf(0.31f, 0.69f).forEach { fraction ->
            val x = lot.left + lot.width * fraction
            shapes.line(x, bayBottom, x, bayTop)
        }
        shapes.end()

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = PROMO_RED
        shapes.triangle(
            lot.left + lot.width * 0.15f,
            lot.bottom + lot.height * 0.67f,
            lot.left + lot.width * 0.22f,
            lot.bottom + lot.height * 0.67f,
            lot.left + lot.width * 0.185f,
            lot.bottom + lot.height * 0.83f
        )
        shapes.triangle(
            lot.right - lot.width * 0.22f,
            lot.bottom + lot.height * 0.67f,
            lot.right - lot.width * 0.15f,
            lot.bottom + lot.height * 0.67f,
            lot.right - lot.width * 0.185f,
            lot.bottom + lot.height * 0.83f
        )
        shapes.end()

        drawCarSprite(carPath, UiBounds(
            lot.left + lot.width * 0.39f,
            lot.bottom + lot.height * 0.12f,
            lot.width * 0.22f,
            lot.height * 0.76f
        ))
    }

    fun drawLoadingIllustration(bounds: UiBounds, carPath: String) {
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - bounds.height * 0.04f, bounds.width, bounds.height),
            bounds.height * 0.12f,
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, bounds.height * 0.12f, HEDGE_DARK)
        val hedgeHeight = bounds.height * 0.12f
        batch.begin()
        drawEnvironment(
            "city/infrastructure/hedges/hedge-roadside.png",
            UiBounds(bounds.left + bounds.width * 0.08f, bounds.bottom + bounds.height * 0.82f,
                bounds.width * 0.84f, hedgeHeight)
        )
        drawEnvironment(
            "city/infrastructure/hedges/hedge-roadside.png",
            UiBounds(bounds.left + bounds.width * 0.08f, bounds.bottom + bounds.height * 0.06f,
                bounds.width * 0.84f, hedgeHeight)
        )
        batch.end()
        fillRoundRect(
            UiBounds(
                bounds.left + bounds.width * 0.09f,
                bounds.bottom + bounds.height * 0.13f,
                bounds.width * 0.82f,
                bounds.height * 0.72f
            ),
            bounds.height * 0.06f,
            PARKING_BORDER
        )
        val lot = UiBounds(
            bounds.left + bounds.width * 0.105f,
            bounds.bottom + bounds.height * 0.15f,
            bounds.width * 0.79f,
            bounds.height * 0.68f
        )
        fillRoundRect(lot, bounds.height * 0.05f, PARKING_ASPHALT)

        val bayLeft = lot.left + lot.width * 0.2f
        val bayRight = lot.right - lot.width * 0.2f
        val bayBottom = lot.bottom + lot.height * 0.12f
        val bayTop = lot.top - lot.height * 0.12f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color(0.93f, 0.97f, 1f, 0.92f)
        shapes.rect(bayLeft, bayBottom, max(1.5f, lot.width * 0.012f), bayTop - bayBottom)
        shapes.rect(bayRight - max(1.5f, lot.width * 0.012f), bayBottom,
            max(1.5f, lot.width * 0.012f), bayTop - bayBottom)
        shapes.rect(bayLeft, bayTop - max(1.5f, lot.width * 0.012f),
            bayRight - bayLeft, max(1.5f, lot.width * 0.012f))
        shapes.end()

        val carHeight = min(lot.height * 0.62f, lot.width * 0.58f)
        val carWidth = carHeight * carAspectRatio(carPath)
        val carCenterX = lot.left + lot.width * 0.48f
        val carCenterY = lot.bottom + lot.height * 0.48f
        val car = carTextures[carPath]
        if (car != null) {
            val rotation = 34f
            batch.begin()
            batch.draw(
                car,
                carCenterX - carWidth / 2f,
                carCenterY - carHeight / 2f,
                carWidth / 2f,
                carHeight / 2f,
                carWidth,
                carHeight,
                1f,
                1f,
                rotation,
                0,
                0,
                car.width,
                car.height,
                false,
                false
            )
            batch.end()
        } else {
            drawLoadingCarFallback(carCenterX, carCenterY, carWidth, carHeight, 34f)
        }

        drawTrafficCone(lot.left + lot.width * 0.13f, lot.bottom + lot.height * 0.68f, lot.height * 0.2f)
        drawTrafficCone(lot.right - lot.width * 0.13f, lot.bottom + lot.height * 0.68f, lot.height * 0.2f)
        drawParkingSign(
            bounds.left + bounds.width * 0.77f,
            bounds.bottom + bounds.height * 0.48f,
            min(bounds.width * 0.13f, bounds.height * 0.24f)
        )
    }

    fun drawProgressBar(bounds: UiBounds, progress: Float) {
        val radius = bounds.height / 2f
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 2f, bounds.width, bounds.height),
            radius,
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, radius, PROGRESS_BORDER)
        val inset = max(2f, bounds.height * 0.16f)
        val track = UiBounds(
            bounds.left + inset,
            bounds.bottom + inset,
            bounds.width - inset * 2f,
            bounds.height - inset * 2f
        )
        fillRoundRect(track, track.height / 2f, PROGRESS_TRACK)
        val fillWidth = track.width * progress.coerceIn(0f, 1f)
        if (fillWidth > 0f) {
            fillRoundRect(
                UiBounds(track.left, track.bottom, fillWidth, track.height),
                track.height / 2f,
                GREEN_FACE
            )
            fillRoundRect(
                UiBounds(
                    track.left + track.height * 0.2f,
                    track.bottom + track.height * 0.55f,
                    (fillWidth - track.height * 0.4f).coerceAtLeast(0f),
                    track.height * 0.16f
                ),
                track.height * 0.08f,
                GREEN_HIGHLIGHT
            )
        }
    }

    fun drawCelebrationStars(count: Int, centerX: Float, centerY: Float, size: Float, maxWidth: Float, elapsed: Float) {
        val pulse = 1f + sin(elapsed * 3.2f) * 0.055f
        drawStars(count, centerX, centerY, size * pulse, maxWidth)
    }

    fun drawVictoryConfetti(elapsed: Float) {
        val width = viewport.worldWidth
        val height = viewport.worldHeight
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        repeat(VICTORY_CONFETTI_COUNT) { index ->
            val phase = (elapsed * 0.22f + index * 0.173f) % 1f
            val x = width * ((index * 0.618f) % 1f) +
                sin(elapsed * 1.7f + index) * width * 0.018f
            val y = height * (1f - phase)
            val pieceWidth = width * 0.014f
            val pieceHeight = height * 0.014f
            shapes.color = VICTORY_CONFETTI_COLORS[index % VICTORY_CONFETTI_COLORS.size]
            if (index % 2 == 0) {
                shapes.rect(x, y, pieceWidth, pieceHeight)
            } else {
                shapes.triangle(x, y, x + pieceWidth, y, x + pieceWidth * 0.5f, y + pieceHeight)
            }
        }
        shapes.end()
    }

    fun drawSplashCar(bounds: UiBounds, bodyColor: Color = FRONT_CAR_RED) {
        val shadow = UiBounds(
            bounds.left + bounds.width * 0.08f,
            bounds.bottom - bounds.height * 0.015f,
            bounds.width * 0.84f,
            bounds.height * 0.16f
        )
        fillRoundRect(shadow, shadow.height * 0.5f, PROMO_SHADOW)

        val wheelWidth = bounds.width * 0.14f
        val wheelHeight = bounds.height * 0.42f
        val wheelY = bounds.bottom + bounds.height * 0.2f
        fillRoundRect(
            UiBounds(bounds.left + bounds.width * 0.02f, wheelY, wheelWidth, wheelHeight),
            wheelWidth * 0.34f,
            PROMO_WHEEL
        )
        fillRoundRect(
            UiBounds(bounds.right - bounds.width * 0.16f, wheelY, wheelWidth, wheelHeight),
            wheelWidth * 0.34f,
            PROMO_WHEEL
        )

        val body = UiBounds(
            bounds.left + bounds.width * 0.07f,
            bounds.bottom + bounds.height * 0.04f,
            bounds.width * 0.86f,
            bounds.height * 0.88f
        )
        fillRoundRect(body, bounds.height * 0.28f, FRONT_CAR_OUTLINE)
        fillRoundRect(
            UiBounds(
                body.left + bounds.width * 0.012f,
                body.bottom + bounds.height * 0.018f,
                body.width - bounds.width * 0.024f,
                body.height - bounds.height * 0.04f
            ),
            bounds.height * 0.25f,
            bodyColor
        )
        fillRoundRect(
            UiBounds(
                body.left + body.width * 0.12f,
                body.bottom + body.height * 0.22f,
                body.width * 0.76f,
                body.height * 0.4f
            ),
            bounds.height * 0.1f,
            bodyColor.cpy().lerp(Color.WHITE, 0.15f)
        )

        val windshieldLeft = body.left + body.width * 0.26f
        val windshieldRight = body.right - body.width * 0.26f
        val windshieldBottom = body.bottom + body.height * 0.64f
        val windshieldTop = body.bottom + body.height * 0.88f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = FRONT_CAR_GLASS
        shapes.triangle(
            windshieldLeft,
            windshieldBottom,
            windshieldRight,
            windshieldBottom,
            body.left + body.width * 0.62f,
            windshieldTop
        )
        shapes.triangle(
            windshieldLeft,
            windshieldBottom,
            body.left + body.width * 0.62f,
            windshieldTop,
            body.left + body.width * 0.38f,
            windshieldTop
        )
        shapes.color = FRONT_CAR_GLASS_HIGHLIGHT
        shapes.triangle(
            body.left + body.width * 0.31f,
            windshieldBottom + body.height * 0.025f,
            body.left + body.width * 0.37f,
            windshieldBottom + body.height * 0.025f,
            body.left + body.width * 0.45f,
            windshieldTop - body.height * 0.025f
        )
        shapes.end()

        val lampWidth = body.width * 0.17f
        val lampHeight = body.height * 0.105f
        val lampY = body.bottom + body.height * 0.34f
        fillRoundRect(
            UiBounds(body.left + body.width * 0.08f, lampY, lampWidth, lampHeight),
            lampHeight * 0.45f,
            FRONT_CAR_LIGHT
        )
        fillRoundRect(
            UiBounds(body.right - body.width * 0.25f, lampY, lampWidth, lampHeight),
            lampHeight * 0.45f,
            FRONT_CAR_LIGHT
        )
        fillRoundRect(
            UiBounds(
                body.left + body.width * 0.34f,
                body.bottom + body.height * 0.12f,
                body.width * 0.32f,
                body.height * 0.115f
            ),
            body.height * 0.035f,
            FRONT_CAR_GRILLE
        )
        fillRoundRect(
            UiBounds(
                body.left + body.width * 0.4f,
                body.bottom + body.height * 0.075f,
                body.width * 0.2f,
                max(1.5f, body.height * 0.018f)
            ),
            body.height * 0.01f,
            FRONT_CAR_CHROME
        )
    }

    fun drawSplashCarAsset(path: String, bounds: UiBounds) {
        val shadow = UiBounds(
            bounds.left + bounds.width * 0.12f,
            bounds.bottom + bounds.height * 0.035f,
            bounds.width * 0.76f,
            max(2f, bounds.height * 0.09f)
        )
        fillRoundRect(shadow, shadow.height * 0.5f, PROMO_SHADOW)
        drawCarSprite(path, bounds)
    }

    fun drawRearMenuCar(bounds: UiBounds) {
        fillRoundRect(
            UiBounds(
                bounds.left + bounds.width * 0.08f,
                bounds.bottom - bounds.height * 0.03f,
                bounds.width * 0.84f,
                bounds.height * 0.16f
            ),
            bounds.height * 0.08f,
            PROMO_SHADOW
        )
        val wheelWidth = bounds.width * 0.14f
        val wheelHeight = bounds.height * 0.4f
        val wheelY = bounds.bottom + bounds.height * 0.18f
        fillRoundRect(
            UiBounds(bounds.left + bounds.width * 0.02f, wheelY, wheelWidth, wheelHeight),
            wheelWidth * 0.34f,
            PROMO_WHEEL
        )
        fillRoundRect(
            UiBounds(bounds.right - bounds.width * 0.16f, wheelY, wheelWidth, wheelHeight),
            wheelWidth * 0.34f,
            PROMO_WHEEL
        )

        val body = UiBounds(
            bounds.left + bounds.width * 0.07f,
            bounds.bottom + bounds.height * 0.04f,
            bounds.width * 0.86f,
            bounds.height * 0.9f
        )
        fillRoundRect(body, bounds.height * 0.24f, FRONT_CAR_OUTLINE)
        fillRoundRect(
            UiBounds(
                body.left + bounds.width * 0.012f,
                body.bottom + bounds.height * 0.02f,
                body.width - bounds.width * 0.024f,
                body.height - bounds.height * 0.045f
            ),
            bounds.height * 0.21f,
            FRONT_CAR_RED
        )
        fillRoundRect(
            UiBounds(
                body.left + body.width * 0.26f,
                body.bottom + body.height * 0.61f,
                body.width * 0.48f,
                body.height * 0.22f
            ),
            bounds.height * 0.12f,
            FRONT_CAR_GLASS
        )
        fillRoundRect(
            UiBounds(
                body.left + body.width * 0.31f,
                body.bottom + body.height * 0.78f,
                body.width * 0.38f,
                max(1.5f, bounds.height * 0.025f)
            ),
            bounds.height * 0.015f,
            FRONT_CAR_GLASS_HIGHLIGHT
        )
        fillRoundRect(
            UiBounds(
                body.left + body.width * 0.18f,
                body.bottom + body.height * 0.37f,
                body.width * 0.64f,
                body.height * 0.15f
            ),
            bounds.height * 0.04f,
            FRONT_CAR_HOOD
        )
        val lightWidth = body.width * 0.14f
        val lightHeight = body.height * 0.16f
        fillRoundRect(
            UiBounds(body.left + body.width * 0.08f, body.bottom + body.height * 0.2f,
                lightWidth, lightHeight),
            lightHeight * 0.32f,
            FRONT_CAR_LIGHT
        )
        fillRoundRect(
            UiBounds(body.right - body.width * 0.22f, body.bottom + body.height * 0.2f,
                lightWidth, lightHeight),
            lightHeight * 0.32f,
            FRONT_CAR_LIGHT
        )
        fillRoundRect(
            UiBounds(
                body.left + body.width * 0.39f,
                body.bottom + body.height * 0.17f,
                body.width * 0.22f,
                body.height * 0.1f
            ),
            bounds.height * 0.025f,
            FRONT_CAR_CHROME
        )
        fillRoundRect(
            UiBounds(
                body.left + body.width * 0.12f,
                body.bottom + body.height * 0.08f,
                body.width * 0.76f,
                max(1.5f, bounds.height * 0.025f)
            ),
            bounds.height * 0.012f,
            FRONT_CAR_CHROME
        )
    }

    fun drawTitle(title: String, subtitle: String? = null) {
        val width = min(viewport.worldWidth * 0.58f, 260f)
        val height = min(viewport.worldHeight * 0.09f, 58f)
        drawHeaderPill(
            title,
            UiBounds(
                (viewport.worldWidth - width) / 2f,
                viewport.worldHeight * 0.89f,
                width,
                height
            )
        )
        if (subtitle != null) {
            drawText(subtitle, viewport.worldWidth / 2f, viewport.worldHeight * 0.81f, MUTED, scale)
        }
    }

    private fun drawVictoryBackdrop(width: Float, height: Float) {
        drawCityBackdrop(UiBackdrop.CITY)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        repeat(VICTORY_GRADIENT_STEPS) { index ->
            val fraction = index.toFloat() / (VICTORY_GRADIENT_STEPS - 1)
            shapes.color = VICTORY_BLUE_BOTTOM.cpy().lerp(VICTORY_BLUE_TOP, fraction).also { it.a = 0.84f }
            val bottom = height * index / VICTORY_GRADIENT_STEPS
            val top = height * (index + 1) / VICTORY_GRADIENT_STEPS
            shapes.rect(0f, bottom, width, top - bottom + 1f)
        }
        shapes.color = VICTORY_SCENE_DETAIL
        shapes.rect(width * 0.08f, height * 0.23f, width * 0.84f, 2f)
        shapes.rect(width * 0.08f, height * 0.31f, width * 0.84f, 2f)
        shapes.rect(width * 0.08f, height * 0.39f, width * 0.84f, 2f)
        shapes.rect(width * 0.08f, height * 0.47f, width * 0.84f, 2f)
        shapes.end()
    }

    fun drawHeaderPill(title: String, bounds: UiBounds) {
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 2f, bounds.width, bounds.height),
            min(bounds.height * 0.16f, 9f),
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, min(bounds.height * 0.16f, 9f), BUTTON_BORDER)
        fillRoundRect(
            UiBounds(bounds.left + 2f, bounds.bottom + 2f, bounds.width - 4f, bounds.height - 4f),
            min(bounds.height * 0.14f, 7f),
            HEADER_FACE
        )
        drawText(
            title,
            bounds.left + bounds.width / 2f,
            bounds.bottom + bounds.height * 0.46f,
            MENU_TEXT,
            scale * 1.05f,
            bounds.width * 0.88f,
            bounds.height * 0.55f
        )
    }

    fun drawBrandLogo(centerX: Float, bottom: Float, width: Float) {
        val size = min(width * 0.52f, viewport.worldHeight * 0.2f)
        val bounds = UiBounds(centerX - size / 2f, bottom, size, size)
        if (textures.containsKey(GAME_ICON_PATH)) {
            drawGameIcon(bounds)
        } else {
            drawText(
                "CAR PARKING PUZZLE",
                centerX,
                bottom + size * 0.5f,
                MENU_TEXT,
                scale * 1.05f,
                size * 1.25f,
                size * 0.42f
            )
        }
    }

    fun drawGameIcon(bounds: UiBounds) {
        drawFittedSpriteExact(GAME_ICON_PATH, bounds)
    }

    fun drawSettingsRow(bounds: UiBounds) {
        val radius = min(bounds.height * 0.12f, 8f)
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 1.5f, bounds.width, bounds.height),
            radius,
            SETTINGS_ROW_SHADOW
        )
        fillRoundRect(bounds, radius, SETTINGS_ROW_BORDER)
        fillRoundRect(
            UiBounds(bounds.left + 1.5f, bounds.bottom + 1.5f, bounds.width - 3f, bounds.height - 3f),
            max(1f, radius - 1.5f),
            SETTINGS_ROW_FACE
        )
    }

    fun drawSettingsSwitch(bounds: UiBounds, enabled: Boolean, pressed: Boolean = false) {
        val trackWidth = min(bounds.width * 0.78f, bounds.height * 1.12f)
        val trackHeight = min(bounds.height * 0.64f, trackWidth * 0.6f)
        val track = UiBounds(
            bounds.left + (bounds.width - trackWidth) / 2f,
            bounds.bottom + (bounds.height - trackHeight) / 2f,
            trackWidth,
            trackHeight
        )
        fillRoundRect(
            UiBounds(track.left, track.bottom - 1f, track.width, track.height),
            trackHeight / 2f,
            BUTTON_SHADOW
        )
        fillRoundRect(
            track,
            trackHeight / 2f,
            when {
                enabled && pressed -> PRESSED_GREEN_FACE
                enabled -> GREEN_FACE
                else -> SETTINGS_SWITCH_OFF
            }
        )
        val knobRadius = trackHeight * 0.37f
        val knobX = if (enabled) track.right - knobRadius * 1.45f else track.left + knobRadius * 1.45f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = BUTTON_SHADOW
        shapes.circle(knobX, track.bottom + trackHeight / 2f - 1f, knobRadius)
        shapes.color = Color(0.96f, 0.98f, 1f, 1f)
        shapes.circle(knobX, track.bottom + trackHeight / 2f, knobRadius)
        shapes.end()
    }

    fun drawSettingsGlyph(bounds: UiBounds, glyph: UiSettingGlyph) {
        val centerX = bounds.left + bounds.width / 2f
        val centerY = bounds.bottom + bounds.height / 2f
        when (glyph) {
            UiSettingGlyph.SCALE -> {
                drawText("A", centerX - bounds.width * 0.11f, centerY - bounds.height * 0.11f, GOLD, scale * 0.62f)
                drawText("A", centerX + bounds.width * 0.16f, centerY + bounds.height * 0.12f, MENU_TEXT, scale * 0.86f)
            }
            UiSettingGlyph.VIBRATION -> {
                val phoneWidth = bounds.width * 0.28f
                val phoneHeight = bounds.height * 0.62f
                shapes.begin(ShapeRenderer.ShapeType.Line)
                shapes.color = GOLD
                shapes.rect(centerX - phoneWidth / 2f, centerY - phoneHeight / 2f, phoneWidth, phoneHeight)
                repeat(2) { sideIndex ->
                    val side = if (sideIndex == 0) -1f else 1f
                    val xBase = centerX + side * phoneWidth / 2f
                    repeat(3) { segment ->
                        val y1 = centerY - phoneHeight * 0.28f + segment * phoneHeight * 0.28f
                        val y2 = y1 + phoneHeight * 0.14f
                        val offset = bounds.width * (0.08f + segment % 2 * 0.04f)
                        shapes.line(
                            xBase + side * offset,
                            y1,
                            xBase + side * (offset + bounds.width * 0.04f),
                            y2
                        )
                    }
                }
                shapes.end()
            }
            UiSettingGlyph.ORIENTATION -> {
                val phoneWidth = bounds.width * 0.28f
                val phoneHeight = bounds.height * 0.58f
                shapes.begin(ShapeRenderer.ShapeType.Line)
                shapes.color = GOLD
                shapes.rect(centerX - phoneWidth * 0.78f, centerY - phoneHeight / 2f, phoneWidth * 0.58f, phoneHeight)
                shapes.rect(centerX + phoneWidth * 0.2f, centerY - phoneHeight * 0.32f, phoneHeight * 0.58f, phoneWidth * 0.64f)
                shapes.end()
            }
            UiSettingGlyph.PRIVACY -> {
                val left = centerX - bounds.width * 0.25f
                val right = centerX + bounds.width * 0.25f
                val top = centerY + bounds.height * 0.3f
                val shoulder = centerY + bounds.height * 0.12f
                val bottom = centerY - bounds.height * 0.32f
                shapes.begin(ShapeRenderer.ShapeType.Line)
                shapes.color = GOLD
                shapes.line(left, top, centerX, top + bounds.height * 0.06f)
                shapes.line(centerX, top + bounds.height * 0.06f, right, top)
                shapes.line(left, top, left, shoulder)
                shapes.line(right, top, right, shoulder)
                shapes.line(left, shoulder, centerX, bottom)
                shapes.line(centerX, bottom, right, shoulder)
                shapes.end()
            }
            UiSettingGlyph.ABOUT -> {
                shapes.begin(ShapeRenderer.ShapeType.Line)
                shapes.color = GOLD
                shapes.circle(centerX, centerY, bounds.width * 0.29f, 24)
                shapes.line(centerX, centerY - bounds.height * 0.16f, centerX, centerY + bounds.height * 0.05f)
                shapes.end()
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = GOLD
                shapes.circle(centerX, centerY + bounds.height * 0.17f, bounds.width * 0.035f, 12)
                shapes.end()
            }
        }
    }

    fun drawSettingsAction(
        bounds: UiBounds,
        label: String,
        pressed: Boolean = false,
        glyph: UiSettingGlyph? = null
    ) {
        drawSettingsRow(bounds)
        if (pressed) {
            fillRoundRect(
                UiBounds(bounds.left + 1.5f, bounds.bottom + 1.5f, bounds.width - 3f, bounds.height - 3f),
                min(bounds.height * 0.24f, 10f),
                PRESSED_BLUE_FACE
            )
        }
        val centerY = bounds.bottom + bounds.height * 0.46f
        glyph?.let {
            val iconSize = min(bounds.height * 0.58f, 30f)
            drawSettingsGlyph(
                UiBounds(bounds.left + bounds.width * 0.08f, centerY - iconSize / 2f, iconSize, iconSize),
                it
            )
        }
        drawText(label, bounds.left + bounds.width * 0.42f, centerY, MENU_TEXT, scale * 0.84f, bounds.width * 0.62f)
        drawText(">", bounds.right - bounds.width * 0.1f, centerY, GOLD, scale * 0.95f, bounds.width * 0.12f)
    }

    fun drawAboutAction(
        bounds: UiBounds,
        label: String,
        glyph: UiAboutActionGlyph,
        pressed: Boolean = false
    ) {
        val bounds = configuredButtonBounds(bounds)
        drawSettingsRow(bounds)
        if (pressed) {
            fillRoundRect(
                UiBounds(bounds.left + 1.5f, bounds.bottom + 1.5f, bounds.width - 3f, bounds.height - 3f),
                min(bounds.height * 0.24f, 10f),
                PRESSED_BLUE_FACE
            )
        }
        val centerY = bounds.bottom + bounds.height * 0.46f
        val iconSize = min(bounds.height * 0.58f, 32f)
        val icon = UiBounds(bounds.left + bounds.width * 0.08f, centerY - iconSize / 2f, iconSize, iconSize)
        if (glyph == UiAboutActionGlyph.RATING) {
            drawFittedSprite(STAR_GOLD_PATH, icon)
        } else {
            val centerX = icon.left + icon.width / 2f
            shapes.begin(ShapeRenderer.ShapeType.Line)
            shapes.color = GOLD
            when (glyph) {
                UiAboutActionGlyph.SHARE -> {
                    val left = icon.left + icon.width * 0.22f
                    val right = icon.right - icon.width * 0.22f
                    val top = icon.bottom + icon.height * 0.78f
                    val bottom = icon.bottom + icon.height * 0.22f
                    val middleX = icon.left + icon.width * 0.5f
                    val middleY = icon.bottom + icon.height * 0.5f
                    shapes.line(left, bottom, middleX, middleY)
                    shapes.line(left, top, middleX, middleY)
                    shapes.line(middleX, middleY, right, bottom)
                    shapes.circle(left, bottom, icon.width * 0.12f, 16)
                    shapes.circle(left, top, icon.width * 0.12f, 16)
                    shapes.circle(right, bottom, icon.width * 0.12f, 16)
                }
                UiAboutActionGlyph.CONTACT -> {
                    val inset = icon.width * 0.12f
                    shapes.rect(
                        icon.left + inset,
                        icon.bottom + icon.height * 0.22f,
                        icon.width - inset * 2f,
                        icon.height * 0.56f
                    )
                    shapes.line(
                        icon.left + inset,
                        icon.bottom + icon.height * 0.75f,
                        centerX,
                        icon.bottom + icon.height * 0.48f
                    )
                    shapes.line(
                        centerX,
                        icon.bottom + icon.height * 0.48f,
                        icon.right - inset,
                        icon.bottom + icon.height * 0.75f
                    )
                }
                UiAboutActionGlyph.RATING -> Unit
            }
            shapes.end()
        }
        drawText(label, bounds.left + bounds.width * 0.42f, centerY, MENU_TEXT, scale * 0.84f, bounds.width * 0.62f)
        drawText(">", bounds.right - bounds.width * 0.1f, centerY, GOLD, scale * 0.95f, bounds.width * 0.12f)
    }

    private fun drawBrandText(
        text: String,
        centerX: Float,
        baselineY: Float,
        color: Color,
        fontScale: Float,
        maxWidth: Float,
        maxHeight: Float
    ) {
        drawText(text, centerX - 0.8f, baselineY, BRAND_TEXT_SHADOW, fontScale, maxWidth, maxHeight)
        drawText(text, centerX + 0.8f, baselineY, BRAND_TEXT_SHADOW, fontScale, maxWidth, maxHeight)
        drawText(text, centerX, baselineY - 0.8f, BRAND_TEXT_SHADOW, fontScale, maxWidth, maxHeight)
        drawText(text, centerX, baselineY + 0.8f, BRAND_TEXT_SHADOW, fontScale, maxWidth, maxHeight)
        drawText(text, centerX, baselineY, color, fontScale, maxWidth, maxHeight)
    }

    fun drawButton(
        bounds: UiBounds,
        label: String,
        enabled: Boolean = true,
        spritePath: String? = null,
        pressed: Boolean = false
    ) {
        drawPillButton(
            bounds,
            label,
            if (enabled) UiButtonStyle.BLUE else UiButtonStyle.DISABLED,
            iconPath = spritePath,
            enabled = enabled,
            pressed = pressed
        )
    }

    fun drawPillButton(
        bounds: UiBounds,
        label: String,
        style: UiButtonStyle,
        symbol: UiButtonSymbol = UiButtonSymbol.NONE,
        iconPath: String? = null,
        enabled: Boolean = true,
        pressed: Boolean = false,
        glossy: Boolean = false
    ) {
        val bounds = configuredButtonBounds(bounds)
        val face = when {
            !enabled -> DISABLED_FACE
            developerConfig?.buttonColor != null -> Color.valueOf(developerConfig?.buttonColor.orEmpty())
                .also { if (pressed) it.mul(0.86f) }
            pressed && style == UiButtonStyle.GREEN -> PRESSED_GREEN_FACE
            pressed && style == UiButtonStyle.ORANGE -> PRESSED_ORANGE_FACE
            pressed && style == UiButtonStyle.RED -> PRESSED_RED_FACE
            pressed -> PRESSED_BLUE_FACE
            style == UiButtonStyle.GREEN -> GREEN_FACE
            style == UiButtonStyle.ORANGE -> ORANGE_FACE
            style == UiButtonStyle.BLUE -> BLUE_FACE
            style == UiButtonStyle.RED -> RED_FACE
            else -> DISABLED_FACE
        }
        val radius = min(bounds.height * 0.16f, 10f) * (developerConfig?.borderRadiusScale ?: 1f)
        fillRoundRect(
            UiBounds(
                bounds.left,
                bounds.bottom - if (pressed) 1f else max(1.5f, bounds.height * 0.035f),
                bounds.width,
                bounds.height
            ),
            radius,
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, radius, BUTTON_BORDER)
        fillRoundRect(
            UiBounds(bounds.left + 2f, bounds.bottom + 2f, bounds.width - 4f, bounds.height - 4f),
            max(1f, radius - 2f),
            face
        )
        if (glossy) {
            val glossColor = when (style) {
                UiButtonStyle.GREEN -> GREEN_HIGHLIGHT
                UiButtonStyle.ORANGE -> ORANGE_HIGHLIGHT
                UiButtonStyle.BLUE -> BLUE_HIGHLIGHT
                UiButtonStyle.RED -> RED_HIGHLIGHT
                UiButtonStyle.DISABLED -> DISABLED_FACE
            }.cpy().also { it.a *= 0.28f }
            fillRoundRect(
                UiBounds(
                    bounds.left + bounds.width * 0.06f,
                    bounds.bottom + bounds.height * 0.75f,
                    bounds.width * 0.88f,
                    bounds.height * 0.07f
                ),
                min(radius * 0.6f, bounds.height * 0.04f),
                glossColor
            )
        }
        val hasIcon = symbol != UiButtonSymbol.NONE || iconPath != null
        val iconScale = if (iconPath == null) uiSettings.settings.uiScale else 1f
        val iconSize = min(bounds.height * 0.58f, bounds.width * 0.2f) * iconScale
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
            bounds.bottom + bounds.height * 0.46f,
            if (enabled) Color.WHITE else MUTED,
            scale * 0.95f,
            maxWidth = bounds.width * if (hasIcon) 0.67f else 0.88f,
            maxHeight = bounds.height * 0.55f
        )
    }

    fun drawCircleButton(
        bounds: UiBounds,
        label: String,
        enabled: Boolean = true,
        pressed: Boolean = false,
        style: UiButtonStyle = UiButtonStyle.BLUE
    ) {
        val bounds = configuredButtonBounds(bounds)
        val radius = min(bounds.width, bounds.height) / 2f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = BUTTON_SHADOW
        shapes.circle(bounds.left + radius, bounds.bottom + radius - 2f, radius)
        shapes.color = BUTTON_BORDER
        shapes.circle(bounds.left + radius, bounds.bottom + radius, radius)
        shapes.color = when {
            !enabled -> DISABLED_FACE
            developerConfig?.buttonColor != null -> Color.valueOf(developerConfig?.buttonColor.orEmpty())
                .also { if (pressed) it.mul(0.86f) }
            pressed && style == UiButtonStyle.GREEN -> PRESSED_GREEN_FACE
            pressed && style == UiButtonStyle.ORANGE -> PRESSED_ORANGE_FACE
            pressed && style == UiButtonStyle.RED -> PRESSED_RED_FACE
            pressed -> PRESSED_BLUE_FACE
            style == UiButtonStyle.GREEN -> GREEN_FACE
            style == UiButtonStyle.ORANGE -> ORANGE_FACE
            style == UiButtonStyle.RED -> RED_FACE
            else -> BLUE_FACE
        }
        shapes.circle(bounds.left + radius, bounds.bottom + radius, radius * 0.86f)
        shapes.end()
        drawText(
            label,
            bounds.left + radius,
            bounds.bottom + radius - bounds.height * 0.1f,
            Color.WHITE,
            scale * 0.9f,
            maxHeight = bounds.height * 0.55f
        )
    }

    fun drawBackButton(bounds: UiBounds, pressed: Boolean = false) {
        drawFittedSpriteExact("ui/buttons/back-button.png", configuredButtonBounds(bounds), pressed)
    }

    fun drawProfileButton(bounds: UiBounds, pressed: Boolean = false) {
        val bounds = configuredButtonBounds(bounds)
        val radius = min(bounds.width, bounds.height) / 2f
        val centerX = bounds.left + radius
        val centerY = bounds.bottom + radius
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = BUTTON_SHADOW
        shapes.circle(centerX, centerY - 2f, radius)
        shapes.color = BUTTON_BORDER
        shapes.circle(centerX, centerY, radius)
        shapes.color = if (pressed) PRESSED_BLUE_FACE else BLUE_FACE
        shapes.circle(centerX, centerY, radius * 0.86f)
        shapes.color = Color.WHITE
        shapes.circle(centerX, centerY + radius * 0.2f, radius * 0.19f, 20)
        shapes.end()
        fillRoundRect(
            UiBounds(
                centerX - radius * 0.42f,
                centerY - radius * 0.53f,
                radius * 0.84f,
                radius * 0.38f
            ),
            radius * 0.19f,
            Color.WHITE
        )
    }

    fun drawLevelSelectPageInfo(bounds: UiBounds) {
        val inset = bounds.height * 0.06f
        fillRoundRect(bounds, bounds.height / 2f, PAUSE_PANEL_NEON_BORDER)
        val faceBounds = UiBounds(
            bounds.left + inset,
            bounds.bottom + inset,
            bounds.width - inset * 2f,
            bounds.height - inset * 2f
        )
        fillRoundRect(faceBounds, faceBounds.height / 2f, PAUSE_PANEL_FACE)
    }

    fun drawPageDots(
        centerX: Float,
        centerY: Float,
        pageCount: Int,
        currentPage: Int,
        dotSpacing: Float = 12f,
        dotRadius: Float = 4f
    ) {
        val visibleCount = min(pageCount, 5)
        val start = (currentPage - visibleCount / 2).coerceIn(0, max(0, pageCount - visibleCount))
        val firstX = centerX - (visibleCount - 1) * dotSpacing / 2f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        repeat(visibleCount) { index ->
            shapes.color = if (index + start == currentPage) GOLD else PAGE_DOT
            shapes.circle(
                firstX + index * dotSpacing,
                centerY,
                if (index + start == currentPage) dotRadius else dotRadius * 0.75f,
                16
            )
        }
        shapes.end()
    }

    fun drawLevelCard(
        bounds: UiBounds,
        levelNumber: Int,
        stars: Int,
        state: LevelCardState,
        pressed: Boolean = false
    ) {
        val bounds = configuredButtonBounds(bounds)
        val locked = state == LevelCardState.LOCKED
        val accent = when (state) {
            LevelCardState.CURRENT -> GOLD
            LevelCardState.COMPLETED -> GREEN_FACE
            LevelCardState.UNLOCKED -> BUTTON_BORDER
            LevelCardState.LOCKED -> LOCKED_BORDER
        }
        val radius = min(bounds.height * 0.07f, 9f) * (developerConfig?.borderRadiusScale ?: 1f)
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 2f, bounds.width, bounds.height),
            radius,
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, radius, accent)
        val insetX = max(1.5f, bounds.width * 0.035f)
        val insetY = max(1.5f, bounds.height * 0.025f)
        val inner = UiBounds(
            bounds.left + insetX,
            bounds.bottom + insetY,
            bounds.width - insetX * 2f,
            bounds.height - insetY * 2f
        )
        val face = when {
            locked -> CARD_GREY
            pressed -> PRESSED_CARD_BLUE
            else -> CARD_BLUE
        }
        fillRoundRect(inner, min(radius * 0.7f, 6f), face)
        val centerX = inner.left + inner.width / 2f
        drawText(
            "LEVEL",
            centerX,
            inner.bottom + inner.height * 0.82f,
            MUTED,
            scale * 0.62f,
            maxWidth = inner.width * 0.82f,
            maxHeight = inner.height * 0.15f
        )
        drawText(
            levelNumber.toString().padStart(2, '0'),
            centerX,
            inner.bottom + inner.height * 0.53f,
            if (locked) CARD_LOCK_TEXT else MENU_TEXT,
            scale * 1.25f,
            maxWidth = inner.width * 0.82f,
            maxHeight = inner.height * 0.34f
        )
        if (locked) {
            drawFittedSprite(
                LOCK_PATH,
                UiBounds(
                    inner.left + inner.width * 0.34f,
                    inner.bottom + inner.height * 0.12f,
                    inner.width * 0.32f,
                    inner.height * 0.22f
                )
            )
        } else {
            drawStars(
                stars,
                centerX,
                inner.bottom + inner.height * 0.17f,
                min(inner.height * 0.18f, 24f),
                inner.width * 0.86f
            )
        }
    }

    fun drawPanel(bounds: UiBounds, fillAlpha: Float = 1f) {
        val bounds = configuredPanelBounds(bounds)
        val radius = min(bounds.height * 0.035f, 9f) * (developerConfig?.borderRadiusScale ?: 1f)
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 2f, bounds.width, bounds.height),
            radius,
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, radius, BUTTON_BORDER)
        fillRoundRect(
            UiBounds(bounds.left + 2f, bounds.bottom + 2f, bounds.width - 4f, bounds.height - 4f),
            max(1f, radius - 1f),
            configuredPanelColor()?.also { it.a = fillAlpha.coerceIn(0f, 1f) }
                ?: PANEL_COLOR.cpy().also { it.a = fillAlpha.coerceIn(0f, 1f) }
        )
    }

    fun drawModernPanel(bounds: UiBounds, fillAlpha: Float = 0.94f, accent: Boolean = false) {
        drawModernPanelRaw(configuredPanelBounds(bounds), fillAlpha, accent)
    }

    private fun drawModernPanelRaw(bounds: UiBounds, fillAlpha: Float = 0.94f, accent: Boolean = false) {
        val radius = min(14f, bounds.height * 0.12f) * (developerConfig?.borderRadiusScale ?: 1f)
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 2f, bounds.width, bounds.height),
            radius,
            MENU_SHADOW
        )
        fillRoundRect(bounds, radius, if (accent) MENU_ACCENT else MENU_BORDER)
        fillRoundRect(
            UiBounds(bounds.left + 1.5f, bounds.bottom + 1.5f, bounds.width - 3f, bounds.height - 3f),
            max(1f, radius - 1.5f),
            configuredPanelColor()?.also { it.a = fillAlpha.coerceIn(0f, 1f) }
                ?: MENU_PANEL.cpy().also { it.a = fillAlpha.coerceIn(0f, 1f) }
        )
    }

    fun drawModernButton(
        bounds: UiBounds,
        label: String,
        primary: Boolean = false,
        pressed: Boolean = false,
        enabled: Boolean = true
    ) {
        val bounds = configuredButtonBounds(bounds)
        val radius = min(9f, bounds.height * 0.15f) * (developerConfig?.borderRadiusScale ?: 1f)
        val border = when {
            !enabled -> MENU_BORDER
            primary -> MENU_ACCENT_BORDER
            else -> MENU_BORDER
        }
        val face = when {
            !enabled -> MENU_DISABLED
            developerConfig?.buttonColor != null -> Color.valueOf(developerConfig?.buttonColor.orEmpty())
                .also { if (pressed) it.mul(0.86f) }
            primary && pressed -> MENU_ACCENT_PRESSED
            primary -> MENU_ACCENT
            pressed -> MENU_PANEL_PRESSED
            else -> MENU_PANEL
        }
        val shadowDepth = if (pressed) 1f else 2f
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - shadowDepth, bounds.width, bounds.height),
            radius,
            MENU_SHADOW
        )
        fillRoundRect(bounds, radius, border)
        fillRoundRect(
            UiBounds(bounds.left + 1.5f, bounds.bottom + 1.5f, bounds.width - 3f, bounds.height - 3f),
            max(1f, radius - 1.5f),
            face
        )
        if (primary && enabled && !pressed) {
            val highlightHeight = min(2f, bounds.height * 0.025f)
            fillRoundRect(
                UiBounds(
                    bounds.left + bounds.width * 0.08f,
                    bounds.bottom + bounds.height * 0.78f,
                    bounds.width * 0.84f,
                    highlightHeight
                ),
                highlightHeight / 2f,
                MENU_ACCENT_HIGHLIGHT
            )
        }
        drawText(
            label,
            bounds.left + bounds.width / 2f,
            bounds.bottom + bounds.height * 0.46f,
            when {
                !enabled -> MENU_MUTED
                primary -> MENU_INK
                else -> MENU_TEXT
            },
            scale * if (label.length <= 2) 1.05f else 0.88f,
            bounds.width * 0.84f,
            bounds.height * 0.58f
        )
    }

    fun drawHomeBrandPlate(bounds: UiBounds) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HOME_SHADOW
        fillHomeSlantedRibbon(bounds, 0f, -2f)
        shapes.color = HOME_BRAND_BORDER
        fillHomeSlantedRibbon(bounds, 0f, 0f)
        shapes.color = HOME_BRAND_PLATE
        fillHomeSlantedRibbon(bounds, 2f, 1f)
        shapes.color = HOME_BRAND_GLOSS
        shapes.rect(bounds.left + bounds.width * 0.18f, bounds.top - 2.5f, bounds.width * 0.64f, 1.2f)
        shapes.end()
    }

    fun drawHomeBrandRibbon(bounds: UiBounds) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HOME_SHADOW
        fillHomeSlantedRibbon(bounds, 0f, -1.5f)
        shapes.color = HOME_BRAND_RIBBON_BORDER
        fillHomeSlantedRibbon(bounds, 0f, 0f)
        shapes.color = HOME_BRAND_RIBBON
        fillHomeSlantedRibbon(bounds, 2f, 1f)
        shapes.color = HOME_BRAND_RIBBON_GLOSS
        shapes.rect(
            bounds.left + bounds.width * 0.16f,
            bounds.bottom + bounds.height * 0.77f,
            bounds.width * 0.68f,
            max(1f, bounds.height * 0.035f)
        )
        shapes.end()
    }

    fun drawHomeParkingBadge(bounds: UiBounds) {
        val radius = min(bounds.width * 0.2f, bounds.height * 0.2f)
        val inset = max(1.5f, min(bounds.width, bounds.height) * 0.035f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HOME_SHADOW
        fillHomeRoundRect(bounds.left + 1f, bounds.bottom - 2f, bounds.width, bounds.height, radius)
        shapes.color = HOME_PARKING_BADGE_BORDER
        fillHomeRoundRect(bounds.left, bounds.bottom, bounds.width, bounds.height, radius)
        fillHomeGradientRoundRect(
            bounds.left + inset,
            bounds.bottom + inset,
            bounds.width - inset * 2f,
            bounds.height - inset * 2f,
            max(1f, radius - inset),
            HOME_PARKING_BLUE_BOTTOM,
            HOME_PARKING_BLUE_TOP
        )
        shapes.color = HOME_PARKING_BADGE_GLOSS
        fillHomeRoundRect(
            bounds.left + bounds.width * 0.16f,
            bounds.bottom + bounds.height * 0.84f,
            bounds.width * 0.68f,
            max(1f, bounds.height * 0.035f),
            radius * 0.2f
        )
        shapes.end()
        val stroke = bounds.width * 0.115f
        val x = bounds.left + bounds.width * 0.22f
        val y = bounds.bottom + bounds.height * 0.15f
        val width = bounds.width * 0.56f
        val height = bounds.height * 0.7f
        val shadowOffset = max(0.6f, viewport.unitsPerPixel)
        val pRadius = stroke * 0.24f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HOME_BRAND_SHADOW
        fillHomeRoundRect(x + shadowOffset, y - shadowOffset, stroke, height, pRadius)
        fillHomeRoundRect(
            x + shadowOffset,
            y + height * 0.68f - shadowOffset,
            width,
            stroke,
            pRadius
        )
        fillHomeRoundRect(
            x + width * 0.76f + shadowOffset,
            y + height * 0.43f - shadowOffset,
            stroke,
            height * 0.28f,
            pRadius
        )
        fillHomeRoundRect(
            x + shadowOffset,
            y + height * 0.42f - shadowOffset,
            width * 0.88f,
            stroke,
            pRadius
        )
        shapes.color = Color.WHITE
        fillHomeRoundRect(x, y, stroke, height, pRadius)
        fillHomeRoundRect(x, y + height * 0.68f, width, stroke, pRadius)
        fillHomeRoundRect(x + width * 0.76f, y + height * 0.43f, stroke, height * 0.28f, pRadius)
        fillHomeRoundRect(x, y + height * 0.42f, width * 0.88f, stroke, pRadius)
        shapes.end()
    }

    fun drawHomeTrafficCone(bounds: UiBounds) {
        val centerX = bounds.left + bounds.width / 2f
        val baseY = bounds.bottom + bounds.height * 0.12f
        val topY = bounds.bottom + bounds.height * 0.96f
        val halfBase = bounds.width * 0.39f
        val stripeBottomY = bounds.bottom + bounds.height * 0.36f
        val stripeTopY = bounds.bottom + bounds.height * 0.51f
        val sideSpan = topY - baseY
        val stripeBottomHalf = halfBase * (topY - stripeBottomY) / sideSpan
        val stripeTopHalf = halfBase * (topY - stripeTopY) / sideSpan

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HOME_CONE_SHADOW
        fillHomeRoundRect(
            bounds.left + bounds.width * 0.04f,
            bounds.bottom,
            bounds.width * 0.92f,
            bounds.height * 0.13f,
            bounds.height * 0.06f
        )
        shapes.color = HOME_CONE_ORANGE
        shapes.triangle(centerX, topY, centerX - halfBase, baseY, centerX + halfBase, baseY)
        shapes.color = HOME_CONE_WHITE
        shapes.triangle(
            centerX - stripeBottomHalf,
            stripeBottomY,
            centerX + stripeBottomHalf,
            stripeBottomY,
            centerX + stripeTopHalf,
            stripeTopY
        )
        shapes.triangle(
            centerX - stripeBottomHalf,
            stripeBottomY,
            centerX + stripeTopHalf,
            stripeTopY,
            centerX - stripeTopHalf,
            stripeTopY
        )
        shapes.end()
    }

    fun drawHomeBrandText(
        text: String,
        centerX: Float,
        baselineY: Float,
        color: Color,
        fontScale: Float,
        maxWidth: Float,
        maxHeight: Float
    ) {
        val shadowOffset = max(0.65f, viewport.unitsPerPixel)
        val weightOffset = max(0.75f, viewport.unitsPerPixel * 1.25f)
        drawText(
            text,
            centerX + shadowOffset,
            baselineY - shadowOffset,
            HOME_BRAND_SHADOW,
            fontScale,
            maxWidth,
            maxHeight,
            HOME_BRAND_ITALIC_SHEAR
        )
        drawText(text, centerX - weightOffset, baselineY, color, fontScale, maxWidth, maxHeight, HOME_BRAND_ITALIC_SHEAR)
        drawText(text, centerX + weightOffset, baselineY, color, fontScale, maxWidth, maxHeight, HOME_BRAND_ITALIC_SHEAR)
        drawText(text, centerX, baselineY, color, fontScale, maxWidth, maxHeight, HOME_BRAND_ITALIC_SHEAR)
    }

    fun drawHomeStatsPanel(
        bounds: UiBounds,
        personalBestLevel: Int?,
        starsEarned: Int,
        totalStars: Int
    ) {
        val radius = min(bounds.height * 0.22f, 20f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HOME_SHADOW
        fillHomeRoundRect(bounds.left, bounds.bottom - 3f, bounds.width, bounds.height, radius)
        shapes.color = HOME_PANEL_BORDER
        fillHomeRoundRect(bounds.left, bounds.bottom, bounds.width, bounds.height, radius)
        fillHomeGradientRoundRect(
            bounds.left + 1.5f,
            bounds.bottom + 1.5f,
            bounds.width - 3f,
            bounds.height - 3f,
            radius - 1.5f,
            HOME_PANEL,
            HOME_PANEL_TOP
        )
        shapes.color = HOME_PANEL_HIGHLIGHT
        shapes.rect(bounds.left + radius, bounds.top - 2f, bounds.width - radius * 2f, 1.2f)
        shapes.color = HOME_PANEL_DIVIDER
        shapes.rect(
            bounds.left + bounds.width * 0.5f,
            bounds.bottom + bounds.height * 0.18f,
            1f,
            bounds.height * 0.64f
        )
        shapes.end()

        val iconSize = min(bounds.height * 0.52f, 36f)
        val iconY = bounds.bottom + (bounds.height - iconSize) / 2f
        drawFittedSprite(
            TROPHY_ICON_PATH,
            UiBounds(bounds.left + bounds.width * 0.055f, iconY, iconSize, iconSize)
        )
        drawFittedSprite(
            STAR_GOLD_PATH,
            UiBounds(bounds.left + bounds.width * 0.535f, iconY, iconSize, iconSize)
        )

        val leftCenter = bounds.left + bounds.width * 0.33f
        val rightCenter = bounds.left + bounds.width * 0.82f
        val labelY = bounds.bottom + bounds.height * 0.68f
        val valueY = bounds.bottom + bounds.height * 0.31f
        val groupWidth = bounds.width * 0.31f
        drawText("Personal Best", leftCenter, labelY, HOME_MUTED, scale * 0.68f, groupWidth)
        drawText(
            personalBestLevel?.let { "Level $it" } ?: "No record",
            leftCenter,
            valueY,
            HOME_GOLD,
            scale * 0.92f,
            groupWidth,
            bounds.height * 0.28f
        )
        drawText("Stars Earned", rightCenter, labelY, HOME_MUTED, scale * 0.68f, groupWidth)
        drawText(
            "$starsEarned / $totalStars",
            rightCenter,
            valueY,
            HOME_GOLD,
            scale * 0.92f,
            groupWidth,
            bounds.height * 0.28f
        )
    }

    fun drawHomePlayButton(bounds: UiBounds, pressed: Boolean = false) {
        val pressedBounds = homeImageButtonBounds(bounds, pressed)
        drawSpriteFit(HOME_PLAY_BUTTON_PATH, pressedBounds)
        drawHomePlayChevrons(pressedBounds)
    }

    fun drawHomeImageButton(bounds: UiBounds, path: String, pressed: Boolean = false) {
        drawSpriteFit(path, homeImageButtonBounds(bounds, pressed))
    }

    private fun homeImageButtonBounds(bounds: UiBounds, pressed: Boolean): UiBounds {
        val configuredBounds = configuredButtonBounds(bounds)
        val pressScale = if (pressed) 0.97f else 1f
        return UiBounds(
            configuredBounds.left + configuredBounds.width * (1f - pressScale) / 2f,
            configuredBounds.bottom + configuredBounds.height * (1f - pressScale) / 2f,
            configuredBounds.width * pressScale,
            configuredBounds.height * pressScale
        )
    }

    fun drawHomeButton(
        bounds: UiBounds,
        label: String,
        style: UiHomeButtonStyle,
        glyph: UiHomeGlyph? = null,
        pressed: Boolean = false,
        compact: Boolean = false
    ) {
        val configuredBounds = configuredButtonBounds(bounds)
        val pressScale = if (pressed) 0.97f else 1f
        val bounds = UiBounds(
            configuredBounds.left + configuredBounds.width * (1f - pressScale) / 2f,
            configuredBounds.bottom + configuredBounds.height * (1f - pressScale) / 2f,
            configuredBounds.width * pressScale,
            configuredBounds.height * pressScale
        )
        val radius = when {
            compact -> min(bounds.height * 0.27f, 22f)
            style == UiHomeButtonStyle.METALLIC -> min(bounds.height * 0.2f, 24f)
            else -> min(bounds.height * 0.36f, 24f)
        }
        val border: Color
        val face: Color
        val pressedFace: Color
        val highlight: Color
        val gradientTop: Color
        val textColor: Color
        when (style) {
            UiHomeButtonStyle.BLUE -> {
                border = HOME_BLUE_BORDER
                face = HOME_BLUE_FACE
                pressedFace = HOME_BLUE_PRESSED
                highlight = HOME_BLUE_HIGHLIGHT
                gradientTop = highlight
                textColor = Color.WHITE
            }
            UiHomeButtonStyle.PURPLE -> {
                border = HOME_PURPLE_BORDER
                face = HOME_PURPLE_FACE
                pressedFace = HOME_PURPLE_PRESSED
                highlight = HOME_PURPLE_HIGHLIGHT
                gradientTop = highlight
                textColor = Color.WHITE
            }
            UiHomeButtonStyle.METALLIC -> {
                border = HOME_METAL_BORDER
                face = HOME_METAL_FACE
                pressedFace = HOME_METAL_PRESSED
                highlight = HOME_METAL_HIGHLIGHT
                gradientTop = HOME_METAL_TOP_FACE
                textColor = Color.WHITE
            }
        }

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HOME_SHADOW
        fillHomeRoundRect(bounds.left, bounds.bottom - if (pressed) 1f else 3f, bounds.width, bounds.height, radius)
        shapes.color = border
        fillHomeRoundRect(bounds.left, bounds.bottom, bounds.width, bounds.height, radius)
        val inset = 2f
        if (pressed) {
            shapes.color = pressedFace
            fillHomeRoundRect(
                bounds.left + inset,
                bounds.bottom + inset,
                bounds.width - inset * 2f,
                bounds.height - inset * 2f,
                max(1f, radius - inset)
            )
        } else {
            fillHomeGradientRoundRect(
                bounds.left + inset,
                bounds.bottom + inset,
                bounds.width - inset * 2f,
                bounds.height - inset * 2f,
                max(1f, radius - inset),
                face,
                gradientTop
            )
        }
        shapes.color = highlight
        fillHomeRoundRect(
            bounds.left + bounds.width * 0.07f,
            bounds.bottom + bounds.height * 0.78f,
            bounds.width * 0.86f,
            max(1f, bounds.height * 0.045f),
            max(1f, radius * 0.35f)
        )
        shapes.end()

        glyph?.let {
            val iconSize = when {
                label.isBlank() -> min(bounds.width, bounds.height) * 0.58f
                compact -> min(bounds.height * 0.39f, bounds.width * 0.38f)
                else -> min(bounds.height * 0.46f, bounds.width * 0.22f)
            }
            val iconBounds = if (compact) {
                UiBounds(
                    bounds.left + (bounds.width - iconSize) / 2f,
                    bounds.bottom + bounds.height * 0.52f,
                    iconSize,
                    iconSize
                )
            } else if (label.isBlank()) {
                UiBounds(
                    bounds.left + (bounds.width - iconSize) / 2f,
                    bounds.bottom + (bounds.height - iconSize) / 2f,
                    iconSize,
                    iconSize
                )
            } else {
                UiBounds(
                    bounds.left + bounds.width * 0.12f,
                    bounds.bottom + (bounds.height - iconSize) / 2f,
                    iconSize,
                    iconSize
                )
            }
            drawHomeGlyph(iconBounds, it)
        }
        if (label.isNotBlank()) {
            val labelCenter = if (compact) bounds.left + bounds.width / 2f else
                bounds.left + bounds.width * if (glyph == null) 0.5f else 0.61f
            val labelY = bounds.bottom + if (compact) bounds.height * 0.17f else bounds.height * 0.45f
            val labelScale = scale * if (compact) 0.58f else 0.95f
            val labelWidth = bounds.width * if (compact) 0.94f else if (glyph == null) 0.88f else 0.68f
            val labelHeight = bounds.height * if (compact) 0.3f else 0.58f
            val textShadow = HOME_BUTTON_TEXT_SHADOW
            val labelShear = if (compact) 0f else HOME_ACTION_ITALIC_SHEAR
            drawText(
                label,
                labelCenter + 1.4f,
                labelY - 1.8f,
                textShadow,
                labelScale,
                labelWidth,
                labelHeight,
                labelShear
            )
            drawText(
                label,
                labelCenter - 0.7f,
                labelY + 0.5f,
                textShadow,
                labelScale,
                labelWidth,
                labelHeight,
                labelShear
            )
            drawText(
                label,
                labelCenter,
                labelY,
                textColor,
                labelScale,
                labelWidth,
                labelHeight,
                labelShear
            )
        }
    }

    private fun drawHomePlayChevrons(bounds: UiBounds) {
        val availableSideSpace = min(bounds.left, viewport.worldWidth - bounds.right).coerceAtLeast(0f)
        if (availableSideSpace <= 0f) return
        val sideGap = min(max(3f, bounds.width * 0.025f), availableSideSpace * 0.1f)
        val arrowWidth = min(bounds.height * 0.42f, (availableSideSpace - sideGap) * 0.76f)
        if (arrowWidth <= 0f) return
        val arrowHeight = arrowWidth * homePlayArrowRegion.regionHeight / homePlayArrowRegion.regionWidth
        val centerY = bounds.bottom + bounds.height / 2f
        val leftX = bounds.left - sideGap - arrowWidth
        val rightX = bounds.right + sideGap
        val cyclePhase = (homeAnimationElapsed % HOME_PLAY_CHEVRON_CYCLE_SECONDS) /
            HOME_PLAY_CHEVRON_CYCLE_SECONDS
        val easedProgress = cyclePhase * cyclePhase * cyclePhase *
            (cyclePhase * (cyclePhase * 6f - 15f) + 10f)
        val travel = min(arrowWidth * 0.3f, sideGap + arrowWidth * 0.1f)
        val alpha = sin(cyclePhase * Math.PI.toFloat()).coerceIn(0f, 1f)

        homePlayArrowTint.set(Color.WHITE)
        homePlayArrowTint.a = alpha
        batch.begin()
        batch.color = homePlayArrowTint
        batch.draw(
            homePlayArrowRegion,
            leftX + travel * easedProgress,
            centerY - arrowHeight / 2f,
            arrowWidth,
            arrowHeight
        )
        batch.draw(
            homePlayArrowMirroredRegion,
            rightX - travel * easedProgress,
            centerY - arrowHeight / 2f,
            arrowWidth,
            arrowHeight
        )
        batch.color = Color.WHITE
        batch.end()
    }

    fun drawHomeIconButton(bounds: UiBounds, glyph: UiHomeGlyph, pressed: Boolean = false) {
        drawHomeButton(bounds, "", UiHomeButtonStyle.METALLIC, glyph, pressed)
    }

    private fun drawHomeGlyph(bounds: UiBounds, glyph: UiHomeGlyph) {
        val centerX = bounds.left + bounds.width / 2f
        val centerY = bounds.bottom + bounds.height / 2f
        val size = min(bounds.width, bounds.height)
        when (glyph) {
            UiHomeGlyph.INFO, UiHomeGlyph.ABOUT ->
                drawSettingsGlyph(bounds, UiSettingGlyph.ABOUT)
            UiHomeGlyph.SETTINGS -> {
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = HOME_GOLD
                repeat(8) { index ->
                    val angle = Math.toRadians(index * 45.0)
                    shapes.circle(
                        centerX + kotlin.math.cos(angle).toFloat() * size * 0.32f,
                        centerY + kotlin.math.sin(angle).toFloat() * size * 0.32f,
                        size * 0.11f,
                        12
                    )
                }
                shapes.circle(centerX, centerY, size * 0.32f, 24)
                shapes.color = HOME_METAL_FACE
                shapes.circle(centerX, centerY, size * 0.13f, 20)
                shapes.end()
            }
            UiHomeGlyph.GRID -> {
                val cell = size * 0.34f
                val gap = size * 0.12f
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = Color.WHITE
                repeat(2) { row ->
                    repeat(2) { column ->
                        fillHomeRoundRect(
                            centerX - cell - gap / 2f + column * (cell + gap),
                            centerY - cell - gap / 2f + row * (cell + gap),
                            cell,
                            cell,
                            size * 0.08f
                        )
                    }
                }
                shapes.end()
            }
            UiHomeGlyph.HELP -> {
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = Color.WHITE
                shapes.circle(centerX, centerY, size * 0.43f, 32)
                shapes.end()
                drawText("?", centerX, centerY - size * 0.08f, HOME_PURPLE_FACE, scale * 1.35f, size * 0.72f, size * 0.82f)
            }
            UiHomeGlyph.STAR -> drawFittedSprite(STAR_GOLD_PATH, bounds)
            UiHomeGlyph.GAMES -> {
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = Color.WHITE
                fillHomeRoundRect(
                    bounds.left + size * 0.1f,
                    centerY - size * 0.22f,
                    size * 0.8f,
                    size * 0.44f,
                    size * 0.19f
                )
                shapes.color = HOME_METAL_FACE
                shapes.rect(centerX - size * 0.25f, centerY - size * 0.045f, size * 0.3f, size * 0.09f)
                shapes.rect(centerX - size * 0.145f, centerY - size * 0.15f, size * 0.09f, size * 0.3f)
                shapes.color = HOME_BLUE_FACE
                shapes.circle(centerX + size * 0.22f, centerY + size * 0.08f, size * 0.055f, 12)
                shapes.circle(centerX + size * 0.34f, centerY - size * 0.08f, size * 0.055f, 12)
                shapes.end()
            }
            UiHomeGlyph.EXIT -> {
                val radius = size * 0.34f
                shapes.begin(ShapeRenderer.ShapeType.Line)
                shapes.color = Color.WHITE
                var previousX = centerX + kotlin.math.cos(Math.toRadians(135.0)).toFloat() * radius
                var previousY = centerY + kotlin.math.sin(Math.toRadians(135.0)).toFloat() * radius
                repeat(18) { index ->
                    val angle = Math.toRadians(135.0 + (index + 1) * 15.0)
                    val nextX = centerX + kotlin.math.cos(angle).toFloat() * radius
                    val nextY = centerY + kotlin.math.sin(angle).toFloat() * radius
                    shapes.line(previousX, previousY, nextX, nextY)
                    previousX = nextX
                    previousY = nextY
                }
                shapes.line(centerX, centerY + size * 0.05f, centerX, centerY + size * 0.44f)
                shapes.end()
            }
        }
    }

    private fun fillHomeRoundRect(x: Float, y: Float, width: Float, height: Float, requestedRadius: Float) {
        val radius = min(requestedRadius, min(width, height) / 2f).coerceAtLeast(0f)
        shapes.rect(x + radius, y, max(0f, width - radius * 2f), height)
        shapes.rect(x, y + radius, width, max(0f, height - radius * 2f))
        shapes.circle(x + radius, y + radius, radius, HOME_ROUNDED_CORNER_SEGMENTS)
        shapes.circle(x + width - radius, y + radius, radius, HOME_ROUNDED_CORNER_SEGMENTS)
        shapes.circle(x + width - radius, y + height - radius, radius, HOME_ROUNDED_CORNER_SEGMENTS)
        shapes.circle(x + radius, y + height - radius, radius, HOME_ROUNDED_CORNER_SEGMENTS)
    }

    private fun fillHomeSlantedRibbon(bounds: UiBounds, inset: Float, yOffset: Float) {
        val left = bounds.left + inset
        val bottom = bounds.bottom + inset + yOffset
        val width = bounds.width - inset * 2f
        val height = bounds.height - inset * 2f
        val slant = min(width * 0.13f, height * 0.44f)
        shapes.triangle(left + slant, bottom, left + width, bottom, left + width - slant, bottom + height)
        shapes.triangle(left + slant, bottom, left + width - slant, bottom + height, left, bottom + height)
    }

    private fun fillHomeGradientRoundRect(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        requestedRadius: Float,
        bottomColor: Color,
        topColor: Color
    ) {
        val radius = min(requestedRadius, min(width, height) / 2f).coerceAtLeast(0f)
        val pixelHeight = height / viewport.unitsPerPixel.coerceAtLeast(0.01f)
        val steps = max(HOME_BUTTON_GRADIENT_STEPS, pixelHeight.toInt())
        val stripHeight = height / steps
        repeat(steps) { index ->
            val fraction = (index + 0.5f) / steps
            val edgeDistance = min(fraction * height, (1f - fraction) * height)
            val cornerDepth = (radius - edgeDistance).coerceAtLeast(0f)
            val inset = if (cornerDepth == 0f) {
                0f
            } else {
                radius - sqrt((radius * radius - cornerDepth * cornerDepth).coerceAtLeast(0f))
            }
            shapes.color.set(
                bottomColor.r + (topColor.r - bottomColor.r) * fraction,
                bottomColor.g + (topColor.g - bottomColor.g) * fraction,
                bottomColor.b + (topColor.b - bottomColor.b) * fraction,
                bottomColor.a + (topColor.a - bottomColor.a) * fraction
            )
            shapes.rect(
                x + inset,
                y + index * stripHeight,
                width - inset * 2f,
                stripHeight + 0.5f
            )
        }
    }

    fun drawModernLevelCard(
        bounds: UiBounds,
        levelNumber: Int,
        stars: Int,
        state: LevelCardState,
        pressed: Boolean = false
    ) {
        val bounds = configuredButtonBounds(bounds)
        val locked = state == LevelCardState.LOCKED
        val accent = when (state) {
            LevelCardState.CURRENT -> true
            LevelCardState.COMPLETED -> false
            LevelCardState.UNLOCKED -> false
            LevelCardState.LOCKED -> false
        }
        drawModernPanelRaw(bounds, fillAlpha = if (locked) 0.68f else 0.98f, accent = accent)
        if (pressed) {
            fillRoundRect(
                UiBounds(bounds.left + 2f, bounds.bottom + 2f, bounds.width - 4f, bounds.height - 4f),
                min(12f, bounds.height * 0.1f),
                MENU_PANEL_PRESSED
            )
        }
        val centerX = bounds.left + bounds.width / 2f
        val status = when (state) {
            LevelCardState.CURRENT -> "CURRENT"
            LevelCardState.COMPLETED -> "CLEARED"
            LevelCardState.UNLOCKED -> "READY"
            LevelCardState.LOCKED -> "LOCKED"
        }
        val numberColor = when (state) {
            LevelCardState.CURRENT -> MENU_ACCENT
            LevelCardState.COMPLETED -> MENU_SUCCESS
            LevelCardState.UNLOCKED -> MENU_TEXT
            LevelCardState.LOCKED -> MENU_MUTED
        }
        drawText(
            "LEVEL",
            centerX,
            bounds.bottom + bounds.height * 0.8f,
            MENU_MUTED,
            scale * 0.68f,
            bounds.width * 0.78f,
            bounds.height * 0.15f
        )
        drawText(
            levelNumber.toString().padStart(2, '0'),
            centerX,
            bounds.bottom + bounds.height * 0.5f,
            numberColor,
            scale * 1.5f,
            bounds.width * 0.82f,
            bounds.height * 0.38f
        )
        drawText(
            status,
            centerX,
            bounds.bottom + bounds.height * 0.29f,
            if (locked) MENU_MUTED else MENU_TEXT,
            scale * 0.62f,
            bounds.width * 0.8f,
            bounds.height * 0.14f
        )
        drawStars(
            stars,
            centerX,
            bounds.bottom + bounds.height * 0.12f,
            min(bounds.height * 0.15f, 22f),
            bounds.width * 0.82f,
            muted = locked
        )
    }

    fun drawLevelSelectCard(
        bounds: UiBounds,
        levelNumber: Int,
        stars: Int,
        state: LevelCardState,
        glowAlpha: Float,
        pressed: Boolean = false
    ) {
        val locked = state == LevelCardState.LOCKED
        val cardTint = when {
            pressed -> PRESSED_ICON_TINT
            locked -> LEVEL_CARD_LOCKED_TINT
            else -> Color.WHITE
        }
        drawNinePatch(levelSelectTilePatch, bounds, cardTint)
        if (state == LevelCardState.CURRENT) {
            drawNinePatch(
                levelSelectTilePatch,
                bounds,
                Color(0.2f, 1f, 0.05f, (0.25f + glowAlpha).coerceIn(0f, 0.5f))
            )
        }
        val centerX = bounds.left + bounds.width / 2f
        drawText(
            levelNumber.toString().padStart(2, '0'),
            centerX,
            bounds.bottom + bounds.height * 0.56f,
            Color.WHITE,
            scale * 1.16f,
            bounds.width * 0.78f,
            bounds.height * 0.42f
        )
        if (locked) {
            drawFittedSpriteExact(
                "ui/level-select/lock-tight.png",
                UiBounds(
                    centerX - bounds.width * 0.135f,
                    bounds.bottom + bounds.height * 0.12f,
                    bounds.width * 0.27f,
                    bounds.height * 0.34f
                )
            )
        } else {
            val starSize = min(bounds.width * 0.22f, bounds.height * 0.27f)
            val starGap = starSize * 0.12f
            val starsWidth = starSize * 3f + starGap * 2f
            val firstStarX = centerX - starsWidth / 2f
            repeat(3) { starIndex ->
                val starPath = if (starIndex < stars) {
                    "ui/level-select/star-full-tight.png"
                } else {
                    "ui/level-select/star-empty-tight.png"
                }
                drawFittedSpriteExact(
                    starPath,
                    UiBounds(
                        firstStarX + starIndex * (starSize + starGap),
                        bounds.bottom + bounds.height * 0.12f,
                        starSize,
                        starSize
                    )
                )
            }
        }

    }

    fun drawLevelSelectPanel(bounds: UiBounds) {
        drawNinePatch(levelSelectPanelPatch, bounds, Color.WHITE)
    }

    fun drawLevelSelectDecorations(signBounds: UiBounds, signPostBounds: UiBounds, coneBounds: UiBounds) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color.valueOf("35465A")
        shapes.rect(
            signPostBounds.left - signPostBounds.width * 0.35f,
            signPostBounds.bottom,
            signPostBounds.width * 1.7f,
            signPostBounds.height
        )
        shapes.color = Color.valueOf("C2CFDB")
        shapes.rect(signPostBounds.left, signPostBounds.bottom, signPostBounds.width, signPostBounds.height)
        shapes.end()
        drawFittedSpriteExact("ui/level-select/parking-sign.png", signBounds)
        drawFittedSpriteExact("ui/level-select/cone.png", coneBounds)
    }

    fun drawModernSwitch(bounds: UiBounds, enabled: Boolean, pressed: Boolean = false) {
        val bounds = configuredButtonBounds(bounds)
        val trackWidth = min(bounds.width * 0.78f, bounds.height * 1.15f)
        val trackHeight = min(bounds.height * 0.62f, trackWidth * 0.58f)
        val track = UiBounds(
            bounds.left + (bounds.width - trackWidth) / 2f,
            bounds.bottom + (bounds.height - trackHeight) / 2f,
            trackWidth,
            trackHeight
        )
        fillRoundRect(
            track,
            trackHeight / 2f,
            if (enabled) developerConfig?.buttonColor?.let(Color::valueOf) ?: MENU_ACCENT else MENU_TRACK
        )
        val knobRadius = trackHeight * 0.36f
        val knobX = if (enabled) track.right - knobRadius * 1.45f else track.left + knobRadius * 1.45f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = MENU_SHADOW
        shapes.circle(knobX, track.bottom + trackHeight / 2f - 1f, knobRadius)
        shapes.color = if (pressed) MENU_PANEL_PRESSED else MENU_PANEL
        shapes.circle(knobX, track.bottom + trackHeight / 2f, knobRadius)
        shapes.end()
    }

    fun drawModernSlider(bounds: UiBounds, value: Float, pressed: Boolean = false) {
        val bounds = configuredButtonBounds(bounds)
        val radius = bounds.height * 1.2f
        val track = UiBounds(
            bounds.left + radius,
            bounds.bottom,
            (bounds.width - radius * 2f).coerceAtLeast(0f),
            bounds.height
        )
        val fillWidth = track.width * value.coerceIn(0f, 1f)
        fillRoundRect(track, bounds.height / 2f, MENU_TRACK)
        if (fillWidth > 0f) {
            fillRoundRect(
                UiBounds(track.left, bounds.bottom, fillWidth, bounds.height),
                bounds.height / 2f,
                developerConfig?.buttonColor?.let(Color::valueOf) ?: MENU_ACCENT
            )
        }
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = MENU_SHADOW
        shapes.circle(
            track.left + fillWidth,
            bounds.bottom + bounds.height / 2f,
            bounds.height * if (pressed) 1.05f else 0.9f,
            24
        )
        shapes.color = MENU_PANEL
        shapes.circle(
            track.left + fillWidth,
            bounds.bottom + bounds.height / 2f,
            bounds.height * 0.62f,
            24
        )
        shapes.end()
    }

    fun drawSettingsSlider(bounds: UiBounds, value: Float, pressed: Boolean = false) {
        val bounds = configuredButtonBounds(bounds)
        val radius = bounds.height * 1.2f
        val track = UiBounds(
            bounds.left + radius,
            bounds.bottom,
            (bounds.width - radius * 2f).coerceAtLeast(0f),
            bounds.height
        )
        val fillWidth = track.width * value.coerceIn(0f, 1f)
        fillRoundRect(track, bounds.height / 2f, SETTINGS_SLIDER_TRACK)
        if (fillWidth > 0f) {
            fillRoundRect(
                UiBounds(track.left, bounds.bottom, fillWidth, bounds.height),
                bounds.height / 2f,
                SETTINGS_SLIDER_FILL
            )
        }
        val thumbX = track.left + fillWidth
        val thumbY = bounds.bottom + bounds.height / 2f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = SETTINGS_SLIDER_SHADOW
        shapes.circle(thumbX, thumbY, bounds.height * if (pressed) 1.08f else 0.96f, 24)
        shapes.color = SETTINGS_SLIDER_RIM
        shapes.circle(thumbX, thumbY, bounds.height * 0.78f, 24)
        shapes.color = SETTINGS_SLIDER_THUMB
        shapes.circle(thumbX, thumbY, bounds.height * 0.58f, 24)
        shapes.end()
    }

    fun drawModernActionRow(bounds: UiBounds, label: String, pressed: Boolean = false) {
        val bounds = configuredButtonBounds(bounds)
        drawModernPanelRaw(bounds, fillAlpha = if (pressed) 1f else 0.94f)
        if (pressed) {
            fillRoundRect(
                UiBounds(bounds.left + 1.5f, bounds.bottom + 1.5f, bounds.width - 3f, bounds.height - 3f),
                min(12f, bounds.height * 0.16f),
                MENU_PANEL_PRESSED
            )
        }
        val centerY = bounds.bottom + bounds.height * 0.43f
        drawText(
            label,
            bounds.left + bounds.width * 0.42f,
            centerY,
            MENU_TEXT,
            scale * 0.84f,
            bounds.width * 0.66f
        )
        drawText(
            ">",
            bounds.right - bounds.width * 0.1f,
            centerY,
            MENU_ACCENT,
            scale * 0.95f,
            bounds.width * 0.12f
        )
    }

    fun drawScrim(alpha: Float) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color(0.01f, 0.035f, 0.07f, alpha.coerceIn(0f, 1f))
        shapes.rect(0f, 0f, viewport.worldWidth, viewport.worldHeight)
        shapes.end()
    }

    fun drawPaperPanel(bounds: UiBounds) {
        drawPanel(bounds)
    }

    fun drawCarSprite(path: String, bounds: UiBounds) {
        val texture = carTextures[path] ?: error("No loaded car texture is mapped to '$path'.")
        batch.begin()
        drawTextureFit(texture, bounds)
        batch.end()
    }

    fun drawSlider(bounds: UiBounds, value: Float, pressed: Boolean = false) {
        val radius = bounds.height * 1.2f
        val track = UiBounds(
            bounds.left + radius,
            bounds.bottom,
            (bounds.width - radius * 2f).coerceAtLeast(0f),
            bounds.height
        )
        val fillWidth = track.width * value.coerceIn(0f, 1f)
        fillRoundRect(track, bounds.height / 2f, BUTTON_SHADOW)
        if (fillWidth > 0f) {
            fillRoundRect(
                UiBounds(track.left, bounds.bottom, fillWidth, bounds.height),
                bounds.height / 2f,
                GREEN_FACE
            )
        }
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = BUTTON_SHADOW
        shapes.circle(
            track.left + fillWidth,
            bounds.bottom + bounds.height / 2f,
            bounds.height * if (pressed) 1.05f else 0.9f,
            24
        )
        shapes.color = Color.WHITE
        shapes.circle(
            track.left + fillWidth,
            bounds.bottom + bounds.height / 2f,
            bounds.height * 0.62f,
            24
        )
        shapes.end()
    }

    fun drawText(
        text: String,
        centerX: Float,
        baselineY: Float,
        color: Color = MENU_TEXT,
        fontScale: Float = scale,
        maxWidth: Float = Float.MAX_VALUE,
        maxHeight: Float = Float.MAX_VALUE,
        italicShear: Float = 0f
    ) {
        val oldX = font.data.scaleX
        val oldY = font.data.scaleY
        val config = developerConfig
        val effectiveScale = fontScale * uiSettings.settings.uiScale * (config?.fontScale ?: 1f)
        font.data.setScale(GameFont.atlasScale(effectiveScale))
        glyphs.setText(font, text)
        val widthFit = if (glyphs.width > maxWidth) maxWidth / glyphs.width else 1f
        val heightLimit = if (maxHeight == Float.MAX_VALUE) max(viewport.worldHeight * 0.08f, 16f) else maxHeight
        val heightFit = if (glyphs.height > heightLimit) heightLimit / glyphs.height else 1f
        val fit = min(widthFit, heightFit)
        if (fit < 1f) {
            font.data.setScale(GameFont.atlasScale(effectiveScale * fit))
            glyphs.setText(font, text)
        }
        val containerWidth = maxWidth.takeIf { it.isFinite() && it < Float.MAX_VALUE } ?: glyphs.width
        val textX = when (config?.textAlignment) {
            DeveloperTextAlignment.LEFT -> centerX - containerWidth / 2f
            DeveloperTextAlignment.RIGHT -> centerX + containerWidth / 2f - glyphs.width
            else -> centerX - glyphs.width / 2f
        }
        val x = GameFont.snapToPixel(textX, viewport.unitsPerPixel)
        val y = GameFont.snapToPixel(baselineY, viewport.unitsPerPixel)
        if (italicShear != 0f) {
            savedTextTransform.set(batch.transformMatrix)
            italicTextTransform.set(savedTextTransform)
            val transformValues = italicTextTransform.`val`
            transformValues[Matrix4.M01] += italicShear
            transformValues[Matrix4.M03] -= italicShear * y
            batch.setTransformMatrix(italicTextTransform)
        }
        batch.begin()
        font.color = color
        font.draw(batch, text, x, y)
        batch.end()
        if (italicShear != 0f) batch.setTransformMatrix(savedTextTransform)
        font.data.setScale(oldX, oldY)
    }

    fun drawSprite(path: String, bounds: UiBounds, tint: Color = Color.WHITE) {
        val texture = textures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        batch.begin()
        batch.color = tint
        batch.draw(texture, bounds.left, bounds.bottom, bounds.width, bounds.height)
        batch.color = Color.WHITE
        batch.end()
    }

    private fun drawNinePatch(patch: NinePatch, bounds: UiBounds, tint: Color) {
        batch.begin()
        batch.color = tint
        patch.draw(batch, bounds.left, bounds.bottom, bounds.width, bounds.height)
        batch.color = Color.WHITE
        batch.end()
    }

    fun configuredButtonBounds(bounds: UiBounds): UiBounds =
        developerConfig?.buttons?.apply(bounds) ?: bounds

    fun configuredPanelBounds(bounds: UiBounds): UiBounds =
        developerConfig?.panels?.apply(bounds) ?: bounds

    fun spacingScale(): Float = developerConfig?.spacingScale ?: 1f

    private fun configuredPanelColor(): Color? =
        developerConfig?.panelColor?.let(Color::valueOf)

    private fun drawSpriteFit(path: String, bounds: UiBounds, tint: Color = Color.WHITE) {
        val texture = textures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        val spriteScale = min(bounds.width / texture.width, bounds.height / texture.height)
        val width = texture.width * spriteScale
        val height = texture.height * spriteScale
        batch.begin()
        batch.color = tint
        batch.draw(
            texture,
            bounds.left + (bounds.width - width) / 2f,
            bounds.bottom + (bounds.height - height) / 2f,
            width,
            height
        )
        batch.color = Color.WHITE
        batch.end()
    }

    fun drawFittedSprite(path: String, box: UiBounds, pressed: Boolean = false) {
        val texture = textures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        val spriteScale = min(box.width / texture.width, box.height / texture.height) *
            uiSettings.settings.uiScale
        val width = texture.width * spriteScale
        val height = texture.height * spriteScale
        val spriteBounds = UiBounds(
            box.left + (box.width - width) / 2f,
            box.bottom + (box.height - height) / 2f,
            width,
            height
        )
        if (pressed) {
            batch.begin()
            batch.color = PRESSED_ICON_TINT
            batch.draw(texture, spriteBounds.left, spriteBounds.bottom, spriteBounds.width, spriteBounds.height)
            batch.color = Color.WHITE
            batch.end()
        } else {
            drawSprite(path, spriteBounds)
        }
    }

    fun drawFittedSpriteExact(path: String, bounds: UiBounds, pressed: Boolean = false) {
        drawSpriteFit(path, bounds, if (pressed) PRESSED_ICON_TINT else Color.WHITE)
    }

    fun drawTintedSprite(path: String, bounds: UiBounds, tint: Color) {
        drawSpriteFit(path, bounds, tint)
    }

    fun drawFittedSpriteIfLoaded(path: String, bounds: UiBounds): Boolean {
        if (textures[path] == null) return false
        drawSpriteFit(path, bounds)
        return true
    }

    fun drawCoverSpriteIfLoaded(path: String): Boolean {
        val texture = textures[path] ?: return false
        val bounds = coverImageBounds(
            viewport.worldWidth,
            viewport.worldHeight,
            texture.width.toFloat(),
            texture.height.toFloat()
        )
        batch.begin()
        batch.draw(texture, bounds.left, bounds.bottom, bounds.width, bounds.height)
        batch.end()
        return true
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
        if (backdrop == UiBackdrop.HOME_SCENE) {
            drawHomeSceneBackdrop()
            return
        }
        if (backdrop == UiBackdrop.MODERN_MENU) {
            drawModernMenuBackdrop(width, height)
            return
        }
        if (backdrop == UiBackdrop.VICTORY) {
            drawVictoryBackdrop(width, height)
            return
        }
        if (backdrop == UiBackdrop.FAILED) {
            drawFailureBackdrop(width, height)
            return
        }
        if (backdrop == UiBackdrop.TUTORIAL) {
            drawTutorialBackdrop(width, height)
            return
        }
        if (backdrop == UiBackdrop.LOADING) {
            drawLoadingBackdrop(width, height)
            return
        }
        shapes.projectionMatrix = viewport.camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = if (backdrop == UiBackdrop.SPLASH) SPLASH_SKY_TOP else CITY_SKY
        shapes.rect(0f, height * 0.39f, width, height * 0.61f)
        if (backdrop == UiBackdrop.SPLASH) {
            repeat(SPLASH_SKY_GRADIENT_STEPS) { index ->
                val fraction = (index + 1f) / SPLASH_SKY_GRADIENT_STEPS
                val bottom = height * (0.39f + 0.61f * index / SPLASH_SKY_GRADIENT_STEPS)
                val top = height * (0.39f + 0.61f * (index + 1) / SPLASH_SKY_GRADIENT_STEPS)
                shapes.color = SPLASH_SKY_BOTTOM.cpy().lerp(SPLASH_SKY_TOP, fraction)
                shapes.rect(0f, bottom, width, top - bottom + 1f)
            }
        }
        shapes.color = CITY_HORIZON
        shapes.rect(0f, height * 0.34f, width, height * 0.09f)
        shapes.color = CITY_GROUND
        shapes.rect(0f, 0f, width, height * 0.38f)
        shapes.end()
        if (backdrop == UiBackdrop.SPLASH) {
            drawSplashRoad(width, height)
        } else {
            drawCityRoad(width, height)
        }
        val firstCloudWidth = width * 0.2f
        val secondCloudWidth = width * 0.17f
        drawCloud(animatedCloudCenterX(0.14f, firstCloudWidth, width), height * 0.97f, firstCloudWidth)
        drawCloud(animatedCloudCenterX(0.84f, secondCloudWidth, width), height * 0.95f, secondCloudWidth)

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
            "nature/bushes/bush-pink-flowering.png",
            UiBounds(width * 0.02f, height * 0.28f, width * 0.27f, height * 0.18f)
        )
        drawEnvironment(
            "nature/bushes/bush-yellow-green-ornamental.png",
            UiBounds(width * 0.71f, height * 0.28f, width * 0.27f, height * 0.18f)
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
            if (carTextures.containsKey(HOME_CAR_PATH)) {
                drawCarSprite(
                    HOME_CAR_PATH,
                    UiBounds(width * 0.22f, height * 0.015f, width * 0.56f, height * 0.29f)
                )
            } else {
                drawPromoCar(UiBounds(width * 0.35f, height * 0.02f, width * 0.3f, height * 0.2f))
            }
        }
    }

    private fun drawModernMenuBackdrop(width: Float, height: Float) {
        shapes.projectionMatrix = viewport.camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        repeat(MENU_GRADIENT_STEPS) { index ->
            val fraction = index.toFloat() / (MENU_GRADIENT_STEPS - 1)
            val bottom = height * index / MENU_GRADIENT_STEPS
            val top = height * (index + 1) / MENU_GRADIENT_STEPS
            shapes.color = MENU_BG_BOTTOM.cpy().lerp(MENU_BG_TOP, fraction)
            shapes.rect(0f, bottom, width, top - bottom + 1f)
        }
        shapes.color = MENU_ACCENT_GLOW
        shapes.rect(width * 0.08f, height * 0.08f, width * 0.14f, 1.5f)
        shapes.rect(width * 0.78f, height * 0.91f, width * 0.14f, 1.5f)
        shapes.end()
    }

    private fun drawHomeSceneBackdrop() {
        check(drawCoverSpriteIfLoaded(HOME_SCENE_PATH)) {
            "No loaded UI texture is mapped to '$HOME_SCENE_PATH'."
        }
    }

    private fun drawCityRoad(width: Float, height: Float) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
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
    }

    private fun drawSplashRoad(width: Float, height: Float) {
        val roadTop = height * 0.4f
        fun center(t: Float) = width * 0.5f + sin(t * Math.PI).toFloat() * width * 0.09f
        fun roadWidth(t: Float) = width * (0.9f - 0.58f * t)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = CITY_SIDEWALK
        shapes.triangle(0f, 0f, width * 0.08f, 0f, width * 0.38f, roadTop)
        shapes.triangle(width * 0.92f, 0f, width, 0f, width * 0.62f, roadTop)
        shapes.color = CITY_ROAD
        repeat(SPLASH_ROAD_SEGMENTS) { index ->
            val near = index.toFloat() / SPLASH_ROAD_SEGMENTS
            val far = (index + 1f) / SPLASH_ROAD_SEGMENTS
            val nearLeft = center(near) - roadWidth(near) / 2f
            val nearRight = center(near) + roadWidth(near) / 2f
            val farLeft = center(far) - roadWidth(far) / 2f
            val farRight = center(far) + roadWidth(far) / 2f
            val nearY = roadTop * near
            val farY = roadTop * far
            shapes.triangle(nearLeft, nearY, nearRight, nearY, farRight, farY)
            shapes.triangle(nearLeft, nearY, farRight, farY, farLeft, farY)
        }
        shapes.color = LANE_MARKING
        repeat(SPLASH_MARKING_COUNT) { index ->
            val t = 0.72f + index * 0.047f
            val nextT = t + 0.028f
            val markingWidth = max(1.5f, roadWidth(t) * 0.018f)
            val startX = center(t)
            val endX = center(nextT)
            val startY = roadTop * t
            val endY = roadTop * nextT
            shapes.triangle(
                startX - markingWidth / 2f,
                startY,
                startX + markingWidth / 2f,
                startY,
                endX + markingWidth / 2f,
                endY
            )
            shapes.triangle(
                startX - markingWidth / 2f,
                startY,
                endX + markingWidth / 2f,
                endY,
                endX - markingWidth / 2f,
                endY
            )
        }
        shapes.end()
    }

    private fun drawLoadingBackdrop(width: Float, height: Float) {
        shapes.projectionMatrix = viewport.camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        repeat(LOADING_SKY_GRADIENT_STEPS) { index ->
            val fraction = index.toFloat() / (LOADING_SKY_GRADIENT_STEPS - 1)
            val bottom = height * index / LOADING_SKY_GRADIENT_STEPS
            val top = height * (index + 1) / LOADING_SKY_GRADIENT_STEPS
            shapes.color = LOADING_SKY_BOTTOM.cpy().lerp(LOADING_SKY_TOP, fraction)
            shapes.rect(0f, bottom, width, top - bottom + 1f)
        }
        val rayCenterX = width * 0.5f
        val rayCenterY = height * 0.68f
        val rayRadiusX = width * 0.82f
        val rayRadiusY = height * 0.34f
        repeat(LOADING_RAY_COUNT) { index ->
            val startAngle = index * Math.PI * 2.0 / LOADING_RAY_COUNT
            val endAngle = (index + 1) * Math.PI * 2.0 / LOADING_RAY_COUNT
            val startX = (rayCenterX + cos(startAngle).toFloat() * rayRadiusX).coerceIn(0f, width)
            val startY = (rayCenterY + sin(startAngle).toFloat() * rayRadiusY)
                .coerceIn(height * 0.34f, height)
            val endX = (rayCenterX + cos(endAngle).toFloat() * rayRadiusX).coerceIn(0f, width)
            val endY = (rayCenterY + sin(endAngle).toFloat() * rayRadiusY)
                .coerceIn(height * 0.34f, height)
            if (index % 2 == 0) {
                shapes.color = LOADING_RAY
                shapes.triangle(rayCenterX, rayCenterY, startX, startY, endX, endY)
            }
        }
        shapes.color = LOADING_HORIZON
        shapes.rect(0f, height * 0.31f, width, height * 0.13f)

        val skylineBase = height * 0.3f
        val skyline = listOf(
            0.00f to 0.16f, 0.08f to 0.23f, 0.19f to 0.18f, 0.29f to 0.28f,
            0.43f to 0.2f, 0.53f to 0.31f, 0.68f to 0.22f, 0.78f to 0.27f,
            0.91f to 0.19f
        )
        skyline.forEachIndexed { index, (left, buildingHeight) ->
            shapes.color = if (index % 2 == 0) LOADING_CITY_BLUE else LOADING_CITY_LIGHT
            val buildingWidth = width * if (index % 3 == 0) 0.12f else 0.1f
            shapes.rect(width * left, skylineBase, buildingWidth, height * buildingHeight)
            shapes.color = LOADING_CITY_WINDOW
            val windowSize = max(1f, width * 0.009f)
            repeat(2) { row ->
                repeat(2) { column ->
                    shapes.rect(
                        width * left + buildingWidth * (0.28f + column * 0.38f),
                        skylineBase + height * (0.04f + row * 0.06f),
                        windowSize,
                        windowSize * 1.2f
                    )
                }
            }
        }
        shapes.color = LOADING_GROUND
        shapes.rect(0f, 0f, width, height * 0.32f)
        shapes.color = LOADING_GROUND_LIGHT
        shapes.rect(0f, height * 0.27f, width, height * 0.035f)
        shapes.end()

        drawCloud(width * 0.15f, height * 0.92f, width * 0.18f)
        drawCloud(width * 0.83f, height * 0.96f, width * 0.16f)
        batch.projectionMatrix = viewport.camera.combined
        batch.begin()
        drawEnvironment(
            "nature/trees/tree-green-leafy.png",
            UiBounds(-width * 0.07f, height * 0.22f, width * 0.27f, height * 0.3f)
        )
        drawEnvironment(
            "nature/trees/tree-light-green.png",
            UiBounds(width * 0.81f, height * 0.22f, width * 0.27f, height * 0.3f)
        )
        drawEnvironment(
            "nature/bushes/bush-dense-green.png",
            UiBounds(width * 0.02f, height * 0.18f, width * 0.3f, height * 0.2f)
        )
        drawEnvironment(
            "nature/bushes/bush-pink-flowering.png",
            UiBounds(width * 0.7f, height * 0.18f, width * 0.3f, height * 0.2f)
        )
        batch.end()
    }

    private fun carAspectRatio(path: String): Float {
        val car = carTextures[path] ?: return 0.67f
        return car.width.toFloat() / car.height
    }

    private fun drawLoadingCarFallback(
        centerX: Float,
        centerY: Float,
        width: Float,
        height: Float,
        rotationDegrees: Float
    ) {
        val angle = Math.toRadians(rotationDegrees.toDouble())
        val cosAngle = cos(angle).toFloat()
        val sinAngle = sin(angle).toFloat()

        fun drawPart(offsetX: Float, offsetY: Float, partWidth: Float, partHeight: Float, color: Color) {
            val partCenterX = centerX + offsetX * cosAngle - offsetY * sinAngle
            val partCenterY = centerY + offsetX * sinAngle + offsetY * cosAngle
            val halfWidth = partWidth / 2f
            val halfHeight = partHeight / 2f

            fun point(x: Float, y: Float): Pair<Float, Float> =
                (partCenterX + x * cosAngle - y * sinAngle) to
                    (partCenterY + x * sinAngle + y * cosAngle)

            val bottomLeft = point(-halfWidth, -halfHeight)
            val bottomRight = point(halfWidth, -halfHeight)
            val topRight = point(halfWidth, halfHeight)
            val topLeft = point(-halfWidth, halfHeight)
            shapes.begin(ShapeRenderer.ShapeType.Filled)
            shapes.color = color
            shapes.triangle(bottomLeft.first, bottomLeft.second, bottomRight.first, bottomRight.second,
                topRight.first, topRight.second)
            shapes.triangle(bottomLeft.first, bottomLeft.second, topRight.first, topRight.second,
                topLeft.first, topLeft.second)
            shapes.end()
        }

        drawPart(0f, 0f, width, height, Color.valueOf("C88A14"))
        drawPart(0f, 0f, width * 0.88f, height * 0.92f, Color.valueOf("FFD438"))
        drawPart(0f, height * 0.18f, width * 0.65f, height * 0.24f, FRONT_CAR_GLASS)
        drawPart(0f, -height * 0.31f, width * 0.72f, height * 0.06f, FRONT_CAR_OUTLINE)
    }

    fun drawTrafficCone(bounds: UiBounds) {
        val height = min(bounds.height, bounds.width / 0.8f)
        drawTrafficCone(bounds.left + bounds.width / 2f, bounds.bottom, height)
    }

    private fun drawTrafficCone(centerX: Float, bottomY: Float, height: Float) {
        val width = height * 0.72f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = PROMO_WHEEL
        shapes.rect(centerX - width * 0.55f, bottomY, width * 1.1f, height * 0.1f)
        shapes.color = ORANGE_FACE
        shapes.triangle(
            centerX - width * 0.4f,
            bottomY + height * 0.08f,
            centerX + width * 0.4f,
            bottomY + height * 0.08f,
            centerX,
            bottomY + height
        )
        shapes.color = Color.WHITE
        shapes.triangle(
            centerX - width * 0.21f,
            bottomY + height * 0.48f,
            centerX + width * 0.21f,
            bottomY + height * 0.48f,
            centerX,
            bottomY + height * 0.62f
        )
        shapes.end()
    }

    private fun drawParkingSign(centerX: Float, centerY: Float, size: Float) {
        val sign = UiBounds(centerX - size / 2f, centerY, size, size)
        fillRoundRect(
            UiBounds(centerX - size * 0.06f, centerY - size * 0.38f, size * 0.12f, size * 0.4f),
            size * 0.04f,
            BUTTON_SHADOW
        )
        fillRoundRect(sign, size * 0.18f, Color.WHITE)
        fillRoundRect(
            UiBounds(sign.left + size * 0.1f, sign.bottom + size * 0.1f, size * 0.8f, size * 0.8f),
            size * 0.13f,
            PARKING_SIGN_BLUE
        )
        drawText(
            "P",
            centerX,
            centerY + size * 0.34f,
            Color.WHITE,
            scale * 1.2f,
            size * 0.65f,
            size * 0.65f
        )
    }

    fun drawParkingSign(bounds: UiBounds) {
        val parkingSign = environmentTextures["city/traffic-signs/sign-parking.png"]
        if (parkingSign != null) {
            batch.begin()
            drawTextureFit(parkingSign, bounds)
            batch.end()
            return
        }
        val size = min(bounds.width, bounds.height * 0.8f)
        drawParkingSign(
            bounds.left + bounds.width / 2f,
            bounds.bottom + bounds.height * 0.1f,
            size
        )
    }

    private fun drawEnvironment(path: String, bounds: UiBounds) {
        val texture = environmentTextures[path] ?: return
        drawTextureFit(texture, bounds)
    }

    private fun drawCloud(centerX: Float, centerY: Float, width: Float) {
        val height = width * 0.38f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = CLOUD_COLOR
        shapes.rect(centerX - width * 0.34f, centerY - height * 0.22f, width * 0.68f, height * 0.42f)
        shapes.circle(centerX - width * 0.2f, centerY, height * 0.28f, 20)
        shapes.circle(centerX, centerY + height * 0.12f, height * 0.42f, 20)
        shapes.circle(centerX + width * 0.22f, centerY - height * 0.02f, height * 0.3f, 20)
        shapes.end()
    }

    private fun animatedCloudCenterX(initialFraction: Float, cloudWidth: Float, viewportWidth: Float): Float {
        val cloudFraction = cloudWidth / viewportWidth
        val cycleWidth = 1f + cloudFraction
        val start = initialFraction + cloudFraction / 2f
        val drift = cityAmbientElapsed * CITY_CLOUD_DRIFT_SPEED
        return ((start + drift) % cycleWidth - cloudFraction / 2f) * viewportWidth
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
        private const val VICTORY_GRADIENT_STEPS = 14
        private const val VICTORY_CONFETTI_COUNT = 32
        private const val FAILURE_GRADIENT_STEPS = 14
        private const val TUTORIAL_GRADIENT_STEPS = 16
        private const val LOADING_ROTATIONS_PER_SECOND = 0.8f
        private const val SPLASH_SKY_GRADIENT_STEPS = 12
        private const val SPLASH_ROAD_SEGMENTS = 18
        private const val SPLASH_MARKING_COUNT = 5
        private const val LOADING_SKY_GRADIENT_STEPS = 16
        private const val LOADING_RAY_COUNT = 24
        const val STAR_GOLD_PATH = "ui/icons/star-gold.png"
        const val STAR_OUTLINE_PATH = "ui/icons/star-outline.png"
        const val STAR_SILVER_PATH = "ui/icons/star-silver.png"
        const val LOCK_PATH = "ui/icons/lock-icon.png"
        const val MUSIC_ON_PATH = "ui/icons/music-on-icon.png"
        const val MUSIC_OFF_PATH = "ui/icons/music-off-icon.png"
        const val SOUND_ON_PATH = "ui/icons/sound-on-icon.png"
        const val SOUND_OFF_PATH = "ui/icons/sound-off-icon.png"
        const val SOUND_SETTINGS_ROW_PATH = "ui/settings/sound-settings-row.png"
        const val MUSIC_SETTINGS_ROW_PATH = "ui/settings/music-settings-row.png"
        const val SETTINGS_PANEL_PATH = "ui/settings/settings-panel.png"
        const val COUNTER_BAR_PATH = "ui/hud/counter-bar.png"
        const val TROPHY_ICON_PATH = "ui/icons/trophy-icon.png"
        const val GAME_ICON_PATH = "ui/brand/game-icon.png"
        const val SPLASH_SCENE_PATH = "ui/brand/splash-scene.jpg"
        const val HOME_SCENE_PATH = "ui/brand/home-parking-scene.png"
        const val HOME_TITLE_PATH = "ui/brand/home-title.png"
        const val HOME_INFO_BUTTON_PATH = "ui/buttons/home-info-button.png"
        const val HOME_SETTINGS_BUTTON_PATH = "ui/buttons/home-settings-button.png"
        const val HOME_PLAY_BUTTON_PATH = "ui/buttons/home-play-button.png"
        const val HOME_PLAY_ARROW_PATH = "ui/buttons/home-play-arrow.png"
        const val HOME_LEVELS_BUTTON_PATH = "ui/buttons/home-levels-button.png"
        const val HOME_HOW_TO_PLAY_BUTTON_PATH = "ui/buttons/home-how-to-play-button.png"
        const val HOME_ABOUT_BUTTON_PATH = "ui/buttons/home-about-button.png"
        const val HOME_RATE_BUTTON_PATH = "ui/buttons/home-rate-button.png"
        const val HOME_EXIT_BUTTON_PATH = "ui/buttons/home-exit-button.png"
        const val LEVEL_CARD_LOCKED_PATH = "ui/level-cards/level-card-locked.png"
        const val LEVEL_CARD_UNLOCKED_01_PATH = "ui/level-cards/level-card-unlocked-01.png"
        const val LEVEL_CARD_UNLOCKED_02_PATH = "ui/level-cards/level-card-unlocked-02.png"
        const val LEVEL_COMPLETE_PANEL_PATH = "ui/panels/level-complete-panel.png"
        const val VICTORY_BADGE_PATH = "ui/badges/victory-badge.png"
        const val PUZZLE_BOARD_PATH = "ui/brand/splash-puzzle.png"
        const val LOADING_CAR_PATH = "cars/taxi/yellow-taxi.png"
        const val HOME_CAR_PATH = "cars/sedan/red-sedan.png"
        private const val TUTORIAL_TARGET_CAR_PATH = "cars/sedan/green-sedan.png"
        private const val TUTORIAL_HORIZONTAL_CAR_PATH = "cars/sports/purple-sports.png"
        private const val TUTORIAL_VERTICAL_CAR_PATH = "cars/sedan/blue-sedan.png"
        private const val TUTORIAL_ALT_CAR_PATH = "cars/sports/orange-striped-sports.png"

        private val BACKGROUND = Color.valueOf("F3F6F8")
        private val DIM_OVERLAY_COLOR = Color(0f, 0f, 0f, 0f)
        private val MENU_BG_BOTTOM = Color.valueOf("EEF3F6")
        private val MENU_BG_TOP = Color.valueOf("FCFDFE")
        private val MENU_PANEL = Color.valueOf("FFFFFF")
        private val MENU_PANEL_PRESSED = Color.valueOf("EAF1F4")
        private val MENU_BORDER = Color.valueOf("D5E0E7")
        private val LEVEL_CARD_LOCKED_TINT = Color.valueOf("AAB6C4")
        private val MENU_ACCENT = Color.valueOf("247F79")
        private val MENU_ACCENT_BORDER = Color.valueOf("155D59")
        private val MENU_ACCENT_HIGHLIGHT = Color.valueOf("75C9BF")
        private val MENU_ACCENT_PRESSED = Color.valueOf("175F5A")
        private val MENU_ACCENT_GLOW = Color(0.14f, 0.52f, 0.49f, 0.07f)
        private val SETTINGS_SLIDER_TRACK = Color.valueOf("08264C")
        private val SETTINGS_SLIDER_FILL = Color.valueOf("76D317")
        private val SETTINGS_SLIDER_SHADOW = Color.valueOf("06172E")
        private val SETTINGS_SLIDER_RIM = Color.valueOf("B8C6D5")
        private val SETTINGS_SLIDER_THUMB = Color.valueOf("F5F8FC")
        private val MENU_SHADOW = Color(0.12f, 0.19f, 0.25f, 0.14f)
        private val MENU_INK = Color.valueOf("FFFFFF")
        private val MENU_TEXT = Color.valueOf("243542")
        private val MENU_MUTED = Color.valueOf("657986")
        private val MENU_TRACK = Color.valueOf("DDE6EB")
        private val MENU_DISABLED = Color.valueOf("E8EDF1")
        private val MENU_SUCCESS = Color.valueOf("38835B")
        private const val MENU_GRADIENT_STEPS = 32
        private const val HOME_BUTTON_GRADIENT_STEPS = 64
        private const val HOME_ROUNDED_CORNER_SEGMENTS = 64
        private val HOME_SHADOW = Color(0.01f, 0.03f, 0.07f, 0.78f)
        private val HOME_BRAND_BORDER = Color.valueOf("273B4B")
        private val PAUSE_PANEL_GLOW = Color(0f, 0.70f, 1f, 0.22f)
        private val PAUSE_PANEL_NEON_BORDER = Color.valueOf("00CFFF")
        private val PAUSE_PANEL_FACE = Color.valueOf("062653")
        private val HOME_BRAND_PLATE = Color(0.012f, 0.021f, 0.032f, 0.94f)
        private val HOME_BRAND_GLOSS = Color(0.78f, 0.87f, 0.94f, 0.38f)
        private val HOME_BRAND_SHADOW = Color.valueOf("081521")
        private const val HOME_BRAND_ITALIC_SHEAR = 0.16f
        private const val HOME_ACTION_ITALIC_SHEAR = 0.12f
        private val HOME_PANEL_BORDER = Color.valueOf("4099C6")
        private val HOME_PANEL = Color.valueOf("102B43")
        private val HOME_PANEL_TOP = Color.valueOf("1A4D6C")
        private val HOME_PANEL_HIGHLIGHT = Color(0.61f, 0.86f, 1f, 0.34f)
        private val HOME_PANEL_DIVIDER = Color(0.48f, 0.75f, 0.91f, 0.42f)
        private val HOME_MUTED = Color.valueOf("C5D8E7")
        private val HOME_GOLD = Color.valueOf("FFD34D")
        private const val HOME_ANIMATION_LOOP_SECONDS = 3.2f
        private const val HOME_PLAY_CHEVRON_CYCLE_SECONDS = 1.6f
        private val HOME_BUTTON_TEXT_SHADOW = Color(0.01f, 0.03f, 0.06f, 0.65f)
        private val HOME_BLUE_BORDER = Color.valueOf("075B99")
        private val HOME_BLUE_FACE = Color.valueOf("075AA5")
        private val HOME_BLUE_PRESSED = Color.valueOf("075991")
        private val HOME_BLUE_HIGHLIGHT = Color.valueOf("46C8F6")
        private val HOME_PURPLE_BORDER = Color.valueOf("4D0A93")
        private val HOME_PURPLE_FACE = Color.valueOf("5D12A7")
        private val HOME_PURPLE_PRESSED = Color.valueOf("5D1297")
        private val HOME_PURPLE_HIGHLIGHT = Color.valueOf("D348FF")
        private val HOME_METAL_BORDER = Color.valueOf("536D82")
        private val HOME_METAL_FACE = Color.valueOf("0C1B2B")
        private val HOME_METAL_TOP_FACE = Color.valueOf("24394E")
        private val HOME_METAL_PRESSED = Color.valueOf("203E56")
        private val HOME_METAL_HIGHLIGHT = Color(0.74f, 0.88f, 0.98f, 0.42f)
        private val HOME_BRAND_RIBBON_BORDER = Color.valueOf("B94D00")
        private val HOME_BRAND_RIBBON = Color.valueOf("FFC21A")
        private val HOME_BRAND_RIBBON_GLOSS = Color(1f, 0.97f, 0.72f, 0.72f)
        private val HOME_PARKING_BADGE_BORDER = Color.valueOf("EAF4FF")
        private val HOME_PARKING_BLUE_BOTTOM = Color.valueOf("0751A5")
        private val HOME_PARKING_BLUE_TOP = Color.valueOf("1786F5")
        private val HOME_PARKING_BADGE_GLOSS = Color(1f, 1f, 1f, 0.66f)
        private val HOME_CONE_ORANGE = Color.valueOf("F15A16")
        private val HOME_CONE_WHITE = Color.valueOf("FFF4E7")
        private val HOME_CONE_SHADOW = Color.valueOf("243544")
        private val BLUE_FACE = Color.valueOf("1C6076")
        private val GREEN_FACE = Color.valueOf("19836A")
        private val ORANGE_FACE = Color.valueOf("C87935")
        private val RED_FACE = Color.valueOf("B84B4F")
        private val PRESSED_BLUE_FACE = Color.valueOf("17495B")
        private val PRESSED_GREEN_FACE = Color.valueOf("12644F")
        private val PRESSED_ORANGE_FACE = Color.valueOf("A9602B")
        private val PRESSED_RED_FACE = Color.valueOf("923C40")
        private val PRESSED_ICON_TINT = Color(0.76f, 0.82f, 0.88f, 1f)
        private val DISABLED_FACE = Color(0.24f, 0.31f, 0.4f, 1f)
        private val PANEL_COLOR = Color.valueOf("FFFFFF")
        private val HEADER_FACE = Color.valueOf("FFFFFF")
        private val BUTTON_BORDER = GameHud.BUTTON_BORDER
        private val BUTTON_SHADOW = Color(0.12f, 0.19f, 0.25f, 0.14f)
        private val SYMBOL_COLOR = Color.WHITE
        private val BRAND_SHADOW = Color(0.03f, 0.12f, 0.24f, 0.88f)
        private val BRAND_TEXT_SHADOW = Color(0.01f, 0.045f, 0.1f, 1f)
        private val GREEN_HIGHLIGHT = Color(0.14f, 0.73f, 0.28f, 1f)
        private val ORANGE_HIGHLIGHT = Color(0.98f, 0.55f, 0.14f, 1f)
        private val BLUE_HIGHLIGHT = Color(0.14f, 0.53f, 0.88f, 1f)
        private val RED_HIGHLIGHT = Color(0.85f, 0.18f, 0.22f, 1f)
        private val PROMO_SHADOW = Color(0.02f, 0.08f, 0.12f, 0.5f)
        private val PROMO_WHEEL = Color(0.035f, 0.055f, 0.075f, 1f)
        private val PROMO_RED = Color(0.84f, 0.16f, 0.2f, 1f)
        private val PROMO_GLASS = Color(0.16f, 0.31f, 0.43f, 1f)
        private val PROMO_LIGHT = Color(1f, 0.91f, 0.62f, 1f)
        private val FRONT_CAR_OUTLINE = Color.valueOf("70202A")
        private val FRONT_CAR_RED = Color.valueOf("D92532")
        private val FRONT_CAR_HOOD = Color.valueOf("F13A43")
        private val FRONT_CAR_GLASS = Color.valueOf("142F45")
        private val FRONT_CAR_GLASS_HIGHLIGHT = Color.valueOf("4E829D")
        private val FRONT_CAR_LIGHT = Color.valueOf("FFF0B1")
        private val FRONT_CAR_GRILLE = Color.valueOf("1A2630")
        private val FRONT_CAR_CHROME = Color.valueOf("B7D6E4")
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
        private val PARKING_SIGN_BLUE = Color(0.02f, 0.32f, 0.75f, 1f)
        private val CARD_BLUE = Color.valueOf("F7FAFC")
        private val PRESSED_CARD_BLUE = Color.valueOf("E8F0F4")
        private val CARD_GREY = Color.valueOf("EDF1F4")
        private val LOCKED_BORDER = Color.valueOf("C7D2D9")
        private val CARD_LOCK_TEXT = Color.valueOf("657986")
        private val CARD_NUMBER_COLOR = Color.valueOf("102D46")
        private val SETTINGS_ROW_SHADOW = Color(0.12f, 0.19f, 0.25f, 0.12f)
        private val SETTINGS_ROW_BORDER = Color.valueOf("D5E0E7")
        private val SETTINGS_ROW_FACE = Color.valueOf("FFFFFF")
        private val SETTINGS_SWITCH_OFF = Color.valueOf("C8D2DA")
        private val GOLD = Color.valueOf("9B661F")
        private val TITLE = Color.valueOf("1D6269")
        private val MUTED = Color.valueOf("657986")
        private val VICTORY_BLUE_BOTTOM = Color.valueOf("EFF7F4")
        private val VICTORY_BLUE_TOP = Color.valueOf("FAFCFB")
        private val VICTORY_SCENE_DETAIL = Color(0.15f, 0.52f, 0.48f, 0.08f)
        private val VICTORY_CONFETTI_COLORS = arrayOf(
            Color.valueOf("FFD44A"),
            Color.valueOf("FF684D"),
            Color.valueOf("42D7F5"),
            Color.valueOf("5BE17A"),
            Color.valueOf("F06BD5")
        )
        private val VICTORY_RIBBON_TAIL = Color.valueOf("1267B0")
        private val VICTORY_RIBBON_BORDER = Color.valueOf("30B9F4")
        private val VICTORY_RIBBON_FACE = Color.valueOf("167ED0")
        private val FAILURE_BLUE_BOTTOM = Color.valueOf("F5F7F8")
        private val FAILURE_RED_TOP = Color.valueOf("F8EBEC")
        private val FAILURE_BOARD_FACE = Color(0.72f, 0.36f, 0.4f, 0.06f)
        private val FAILURE_BOARD_GRID = Color(0.62f, 0.23f, 0.3f, 0.12f)
        private val FAILURE_CAR_GHOST = Color(0.58f, 0.16f, 0.24f, 0.1f)
        private val FAILURE_ICON_SHADOW = Color.valueOf("030A14")
        private val FAILURE_ICON_BORDER = Color.valueOf("A91D2C")
        private val FAILURE_ICON_FACE = Color.valueOf("F02D3C")
        private val FAILURE_X_SHADOW = Color.valueOf("8A1827")
        private val FAILURE_RIBBON_TAIL = Color.valueOf("921A2B")
        private val FAILURE_RIBBON_BORDER = Color.valueOf("FF5963")
        private val FAILURE_RIBBON_FACE = Color.valueOf("D52737")
        private val FAILURE_BARRIER_BORDER = Color.valueOf("263444")
        private val FAILURE_BARRIER_STAND = Color.valueOf("35485B")
        private val FAILURE_BARRIER_ORANGE = Color.valueOf("F58A28")
        private val TUTORIAL_BLUE_BOTTOM = Color.valueOf("ECF3F7")
        private val TUTORIAL_BLUE_TOP = Color.valueOf("FCFDFE")
        private val TUTORIAL_LIGHT = Color(0.16f, 0.54f, 0.52f, 0.035f)
        private val TUTORIAL_BOARD_BORDER = Color.valueOf("4E8791")
        private val TUTORIAL_BOARD_SURFACE = Color.valueOf("F8FAFB")
        private val TUTORIAL_BOARD_GRID = Color(0.18f, 0.32f, 0.4f, 0.12f)
        private val TUTORIAL_ARROW = Color.valueOf("52F067")
        private val TUTORIAL_HAND = Color.valueOf("F3B783")
        private val TUTORIAL_HAND_OUTLINE = Color.valueOf("624039")
        private val TUTORIAL_DOT_BORDER = Color.valueOf("8096A3")
        private val TUTORIAL_DOT = Color.valueOf("D9E3E9")
        private val CITY_SKY = Color(0.3f, 0.68f, 0.89f, 1f)
        private val SPLASH_SKY_TOP = Color.valueOf("168FE8")
        private val SPLASH_SKY_BOTTOM = Color.valueOf("60C7FA")
        private val LOADING_SKY_TOP = Color.valueOf("EAF3F8")
        private val LOADING_SKY_BOTTOM = Color.valueOf("FBFDFE")
        private val LOADING_RAY = Color(0.2f, 0.54f, 0.64f, 0.035f)
        private val LOADING_HORIZON = Color.valueOf("DCEAF1")
        private val LOADING_CITY_BLUE = Color.valueOf("CFDDE5")
        private val LOADING_CITY_LIGHT = Color.valueOf("E0EAF0")
        private val LOADING_CITY_WINDOW = Color.valueOf("F5D58B")
        private val LOADING_GROUND = Color.valueOf("39A947")
        private val LOADING_GROUND_LIGHT = Color.valueOf("76C85C")
        private val HEDGE_DARK = Color.valueOf("20763E")
        private val PARKING_BORDER = Color.valueOf("F5FBFF")
        private val PARKING_ASPHALT = Color.valueOf("4B5962")
        private val PROGRESS_BORDER = Color.valueOf("C9D8E1")
        private val PROGRESS_TRACK = Color.valueOf("E7EEF2")
        private val CLOUD_COLOR = Color(1f, 1f, 1f, 0.62f)
        private const val CITY_CLOUD_DRIFT_SPEED = 0.006f
        private const val CITY_AMBIENT_LOOP_SECONDS = 7800f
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
