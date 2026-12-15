package com.traffic.escape.compat

import com.badlogic.gdx.Game
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.assets.AssetManager
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.utils.ScreenUtils
import com.badlogic.gdx.utils.viewport.ScreenViewport
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.CarSpriteCatalog
import com.traffic.escape.compat.ui.DecorationBounds
import com.traffic.escape.compat.ui.WorldProjection
import com.traffic.escape.compat.ui.RenderPosition
import com.traffic.escape.compat.ui.VehicleRenderer
import com.traffic.escape.compat.ui.VehicleSkin
import com.traffic.escape.compat.ui.VehicleVisualType

class VehiclePreviewGame : Game() {
    override fun create() {
        setScreen(VehiclePreviewScreen())
    }
}

private class VehiclePreviewScreen : com.badlogic.gdx.ScreenAdapter() {
    private val camera = OrthographicCamera()
    private val viewport = ScreenViewport(camera)
    private val shapes = ShapeRenderer()
    private val batch = SpriteBatch()
    private val font = BitmapFont()
    private val glyphs = GlyphLayout()
    private val assetManager = AssetManager()
    private lateinit var vehicleRenderer: VehicleRenderer
    private val worldMatrix = Matrix4()
    private lateinit var projection: WorldProjection
    private var screenWidth = 0f
    private var screenHeight = 0f
    private var cardWidth = 0f
    private var cardHeight = 0f
    private var gridBottom = 0f
    private var gridTop = 0f

    private val showcasedSkins = listOf(
        VehicleVisualType.COMPACT,
        VehicleVisualType.SEDAN,
        VehicleVisualType.HATCHBACK,
        VehicleVisualType.SPORTS,
        VehicleVisualType.TAXI,
        VehicleVisualType.SUV,
        VehicleVisualType.PICKUP,
        VehicleVisualType.VAN
    ).map { type -> CarSpriteCatalog.skins.first { it.type == type } }

    private val examples = buildList {
        for (row in 0 until ROW_COUNT) {
            val (orientation, length, front, directionLabel) = when (row) {
                0 -> PreviewRow(Orientation.VERTICAL, 2, ExitSide.TOP, "UP")
                1 -> PreviewRow(Orientation.VERTICAL, 3, ExitSide.BOTTOM, "DOWN")
                2 -> PreviewRow(Orientation.HORIZONTAL, 2, ExitSide.LEFT, "LEFT")
                else -> PreviewRow(Orientation.HORIZONTAL, 3, ExitSide.RIGHT, "RIGHT")
            }
            showcasedSkins.forEachIndexed { column, skin ->
                add(
                    PreviewExample(
                        skin = skin,
                        vehicle = Vehicle(
                            id = "preview-${skin.id}-$row",
                            orientation = orientation,
                            length = length,
                            row = 0,
                            column = 0,
                            frontSide = front,
                            skinId = skin.id
                        ),
                        directionLabel = directionLabel,
                        row = row,
                        column = column
                    )
                )
            }
        }
    }

    override fun show() {
        val queuedCarSpritePaths = CarSpriteCatalog.queue(assetManager) { path ->
            Gdx.files.internal(path).exists().also { available ->
                if (!available) {
                    Gdx.app.error(
                        "VehiclePreviewScreen",
                        "Missing car sprite '$path'; a placeholder will be rendered."
                    )
                }
            }
        }
        assetManager.finishLoading()
        vehicleRenderer = VehicleRenderer(
            batch,
            CarSpriteCatalog.loadedTextures(assetManager, queuedCarSpritePaths)
        )
        Gdx.gl.glEnable(com.badlogic.gdx.graphics.GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(
            com.badlogic.gdx.graphics.GL20.GL_SRC_ALPHA,
            com.badlogic.gdx.graphics.GL20.GL_ONE_MINUS_SRC_ALPHA
        )
    }

    override fun resize(width: Int, height: Int) {
        viewport.unitsPerPixel = 1f
        viewport.update(width, height, true)
        screenWidth = viewport.worldWidth
        screenHeight = viewport.worldHeight
        gridBottom = screenHeight * GRID_BOTTOM_RATIO
        gridTop = screenHeight - screenHeight * GRID_TOP_INSET_RATIO
        cardWidth = screenWidth / COLUMN_COUNT
        cardHeight = (gridTop - gridBottom) / ROW_COUNT
        projection = WorldProjection.fit(
            DecorationBounds(0f, 0f, PROJECTION_SCENE_SIZE, PROJECTION_SCENE_SIZE),
            WorldProjection.safeViewport(screenWidth, screenHeight)
        )
        worldMatrix.set(camera.combined).mul(projection.matrix())
        shapes.projectionMatrix = camera.combined
        batch.projectionMatrix = camera.combined
        font.data.setScale(FONT_SCALE)
    }

    override fun render(delta: Float) {
        ScreenUtils.clear(BACKGROUND)
        drawCards()
        drawVehicles()
        drawLabels()
        drawPalette()
    }

    private fun drawCards() {
        shapes.projectionMatrix = camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (row in 0 until ROW_COUNT) {
            for (column in 0 until COLUMN_COUNT) {
                val left = column * cardWidth + CARD_GAP
                val bottom = gridTop - (row + 1) * cardHeight + CARD_GAP
                shapes.color = CARD_SHADOW
                shapes.rect(left, bottom - CARD_SHADOW_OFFSET, cardWidth - CARD_GAP * 2f, cardHeight - CARD_GAP * 2f)
                shapes.color = CARD_FACE
                shapes.rect(left, bottom, cardWidth - CARD_GAP * 2f, cardHeight - CARD_GAP * 2f)
            }
        }
        shapes.end()
    }

    private fun drawVehicles() {
        batch.projectionMatrix = worldMatrix
        batch.begin()
        examples.forEach { example ->
            val centerX = cardWidth * (example.column + 0.5f)
            val centerY = gridTop - cardHeight * (example.row + 0.5f) + CAR_CENTER_Y_OFFSET
            val worldCenter = projection.unproject(centerX, centerY)
            val vehicle = example.vehicle
            val cellSize = WORLD_CELL_SIZE
            val horizontal = vehicle.orientation == Orientation.HORIZONTAL
            val footprintWidth = (if (horizontal) vehicle.length else 1) * cellSize
            val footprintHeight = (if (horizontal) 1 else vehicle.length) * cellSize
            vehicleRenderer.drawSprite(
                vehicle = vehicle,
                targetVehicleId = PREVIEW_TARGET_ID,
                position = RenderPosition(0f, 0f),
                cellSize = cellSize,
                left = worldCenter.x - footprintWidth / 2f,
                top = worldCenter.y + footprintHeight / 2f
            )
        }
        batch.end()
    }

    private fun drawLabels() {
        batch.projectionMatrix = camera.combined
        batch.begin()
        font.color = TITLE_COLOR
        drawCentered("GRIDSHIFT VEHICLE GRAPHICS", screenWidth / 2f, screenHeight - TITLE_TOP_INSET)
        font.color = SUBTITLE_COLOR
        drawCentered(
            "Production VehicleRenderer  |  shared world projection",
            screenWidth / 2f,
            screenHeight - SUBTITLE_TOP_INSET
        )

        font.color = LABEL_COLOR
        examples.forEach { example ->
            val x = cardWidth * (example.column + 0.5f)
            val rowCenter = gridTop - cardHeight * (example.row + 0.5f)
            drawCentered(example.skin.type.label(), x, rowCenter - LABEL_Y_OFFSET)
            drawCentered(
                "${example.vehicle.orientation.shortLabel()} / L${example.vehicle.length} / ${example.directionLabel}",
                x,
                rowCenter - LABEL_Y_OFFSET - LABEL_LINE_GAP
            )
        }
        font.color = TITLE_COLOR
        drawCentered("AVAILABLE COLOURS / SKINS", screenWidth / 2f, PALETTE_TITLE_Y)
        batch.end()
    }

    private fun drawPalette() {
        val columns = PALETTE_COLUMNS
        val rows = (CarSpriteCatalog.skins.size + columns - 1) / columns
        val tileWidth = screenWidth / columns
        val tileHeight = PALETTE_HEIGHT / rows
        shapes.projectionMatrix = camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        CarSpriteCatalog.skins.forEachIndexed { index, skin ->
            val column = index % columns
            val row = index / columns
            val centerX = tileWidth * (column + 0.5f)
            val centerY = PALETTE_TOP - tileHeight * (row + 0.5f)
            shapes.color = skin.body
            shapes.rect(centerX - SWATCH_WIDTH, centerY - SWATCH_HEIGHT / 2f, SWATCH_WIDTH, SWATCH_HEIGHT)
            shapes.color = skin.accent
            shapes.rect(centerX, centerY - SWATCH_HEIGHT / 2f, SWATCH_WIDTH, SWATCH_HEIGHT)
        }
        shapes.end()

        batch.projectionMatrix = camera.combined
        batch.begin()
        font.color = LABEL_COLOR
        CarSpriteCatalog.skins.forEachIndexed { index, skin ->
            val column = index % columns
            val row = index / columns
            val centerX = tileWidth * (column + 0.5f)
            val centerY = PALETTE_TOP - tileHeight * (row + 0.5f)
            drawCentered(skin.id, centerX, centerY - SWATCH_LABEL_OFFSET)
        }
        batch.end()
    }

    private fun drawCentered(text: String, centerX: Float, y: Float) {
        glyphs.setText(font, text)
        font.draw(batch, text, centerX - glyphs.width / 2f, y)
    }

    override fun dispose() {
        if (::vehicleRenderer.isInitialized) vehicleRenderer.dispose()
        shapes.dispose()
        batch.dispose()
        font.dispose()
        assetManager.dispose()
    }

    private data class PreviewRow(
        val orientation: Orientation,
        val length: Int,
        val front: ExitSide,
        val directionLabel: String
    )

    private data class PreviewExample(
        val skin: VehicleSkin,
        val vehicle: Vehicle,
        val directionLabel: String,
        val row: Int,
        val column: Int
    )

    private fun VehicleVisualType.label(): String = when (this) {
        VehicleVisualType.COMPACT -> "COMPACT"
        VehicleVisualType.SEDAN -> "SEDAN"
        VehicleVisualType.HATCHBACK -> "HATCHBACK"
        VehicleVisualType.SPORTS -> "SPORTS"
        VehicleVisualType.TAXI -> "TAXI"
        VehicleVisualType.SUV -> "SUV"
        VehicleVisualType.PICKUP -> "PICKUP"
        VehicleVisualType.VAN -> "VAN"
    }

    private fun Orientation.shortLabel(): String = when (this) {
        Orientation.HORIZONTAL -> "HORIZ"
        Orientation.VERTICAL -> "VERT"
    }

    private companion object {
        const val PREVIEW_TARGET_ID = "__preview_target__"
        const val ROW_COUNT = 4
        const val COLUMN_COUNT = 8
        const val PALETTE_COLUMNS = 5
        const val PROJECTION_SCENE_SIZE = 22f
        const val WORLD_CELL_SIZE = 2f
        const val GRID_BOTTOM_RATIO = 0.29f
        const val GRID_TOP_INSET_RATIO = 0.11f
        const val CARD_GAP = 7f
        const val CARD_SHADOW_OFFSET = 3f
        const val CAR_CENTER_Y_OFFSET = 21f
        const val TITLE_TOP_INSET = 55f
        const val SUBTITLE_TOP_INSET = 84f
        const val LABEL_Y_OFFSET = 75f
        const val LABEL_LINE_GAP = 20f
        const val PALETTE_HEIGHT = 340f
        const val PALETTE_TOP = 365f
        const val PALETTE_TITLE_Y = 395f
        const val SWATCH_WIDTH = 15f
        const val SWATCH_HEIGHT = 17f
        const val SWATCH_LABEL_OFFSET = 24f
        const val FONT_SCALE = 0.76f
        val BACKGROUND = Color(0.9f, 0.92f, 0.94f, 1f)
        val CARD_FACE = Color(0.98f, 0.985f, 0.99f, 1f)
        val CARD_SHADOW = Color(0.73f, 0.77f, 0.81f, 1f)
        val TITLE_COLOR = Color(0.12f, 0.2f, 0.27f, 1f)
        val SUBTITLE_COLOR = Color(0.34f, 0.42f, 0.5f, 1f)
        val LABEL_COLOR = Color(0.17f, 0.24f, 0.31f, 1f)
    }
}
