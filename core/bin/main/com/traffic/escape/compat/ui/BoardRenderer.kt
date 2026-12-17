package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle

class BoardRenderer(
    private val shapes: ShapeRenderer,
    private val batch: SpriteBatch,
    carTextures: Map<String, Texture>
) {
    private val vehicleRenderer = VehicleRenderer(batch, carTextures)
    private val selectionHighlightColor = Color(0.28f, 0.84f, 1f, 0.82f)
    private var cachedLevel: LevelDefinition? = null
    private var cachedLayout: GameLayout? = null
    private var curbSegments: List<ParkingCurbSegment> = emptyList()
    private var depthFaces: List<BoardDepthFace> = emptyList()
    private var accessAprons: List<BoardAccessApron> = emptyList()
    private var orderedVehicleIndices = IntArray(0)
    private var vehicleDepthX = FloatArray(0)
    private var vehicleDepthY = FloatArray(0)
    private var orderedVehicleCount = 0

    fun dispose() {
        vehicleRenderer.dispose()
    }

    fun draw(
        level: LevelDefinition,
        layout: GameLayout,
        positions: Map<String, RenderPosition>,
        hiddenVehicleIds: Set<String> = emptySet(),
        collisionShake: VehicleCollisionShake? = null,
        elasticObstacleResponse: ElasticObstacleResponse? = null,
        hint: VehicleHint? = null,
        selectedVehicleId: String? = null
    ) {
        val left = layout.boardLeft
        val bottom = layout.boardBottom
        val width = layout.boardWidth
        val height = layout.boardHeight
        val cell = layout.cellSize
        if (cachedLevel !== level || cachedLayout !== layout) {
            curbSegments = ParkingBoardGeometry.curbSegments(level, layout)
            depthFaces = ParkingBoardGeometry.depthFaces(level, layout)
            accessAprons = ParkingBoardGeometry.accessAprons(level, layout)
            cachedLevel = level
            cachedLayout = layout
        }
        val curbThickness = cell * CURB_THICKNESS_RATIO

        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        depthFaces.forEach { face ->
            shapes.color = if (face.side == ExitSide.RIGHT) BOARD_RIGHT_FACE else BOARD_FRONT_FACE
            drawDepthFace(face)
        }
        shapes.color = BOARD_EDGE
        shapes.roundedRect(left, bottom, width, height, cell * BOARD_CORNER_RADIUS_RATIO)
        shapes.color = BOARD
        shapes.roundedRect(
            left + curbThickness,
            bottom + curbThickness,
            width - curbThickness * 2f,
            height - curbThickness * 2f,
            cell * BOARD_SURFACE_CORNER_RADIUS_RATIO
        )
        val surfaceLeft = left + curbThickness
        val surfaceBottom = bottom + curbThickness
        val surfaceWidth = width - curbThickness * 2f
        val surfaceHeight = height - curbThickness * 2f
        drawPavementTexture(
            surfaceLeft,
            surfaceBottom,
            surfaceWidth,
            surfaceHeight,
            cell
        )
        drawBoardGrid(surfaceLeft, surfaceBottom, surfaceWidth, surfaceHeight, level, cell)
        drawCurbs(left, bottom, width, height, curbThickness, cell, elasticObstacleResponse)
        drawAccessAprons()
        shapes.end()

        val targetFacingExit = if (level.schemaVersion >= 3) null else level.exits.firstOrNull { exit ->
            when (exit.side) {
                ExitSide.LEFT, ExitSide.RIGHT -> level.vehicles
                    .first { it.id == level.targetVehicleId }
                    .let { it.orientation == Orientation.HORIZONTAL && it.row == exit.position }
                ExitSide.TOP, ExitSide.BOTTOM -> level.vehicles
                    .first { it.id == level.targetVehicleId }
                    .let { it.orientation == Orientation.VERTICAL && it.column == exit.position }
            }
        }?.side
        prepareVehicleOrder(level, layout, positions, hiddenVehicleIds)
        batch.projectionMatrix = projection
        batch.begin()
        for (index in 0 until orderedVehicleCount) {
            val vehicle = level.vehicles[orderedVehicleIndices[index]]
            val position = positions.getValue(vehicle.id)
            vehicleRenderer.drawSprite(
                vehicle,
                level.targetVehicleId,
                position,
                cell,
                left,
                bottom + height,
                targetFacingExit,
                collisionShake
            )
        }
        batch.end()
        selectedVehicleId?.let { drawSelectionHighlight(level, layout, positions, it) }
        hint?.takeIf { it.vehicleId !in hiddenVehicleIds }?.let { vehicleHint ->
            val vehicle = level.vehicles.firstOrNull { it.id == vehicleHint.vehicleId } ?: return@let
            val position = positions[vehicle.id] ?: return@let
            drawHintArrow(vehicle, position, layout, vehicleHint.direction)
        }
    }

    private fun drawSelectionHighlight(
        level: LevelDefinition,
        layout: GameLayout,
        positions: Map<String, RenderPosition>,
        vehicleId: String
    ) {
        val vehicle = level.vehicles.firstOrNull { it.id == vehicleId } ?: return
        val position = positions[vehicleId] ?: return
        val horizontal = vehicle.orientation == Orientation.HORIZONTAL
        val cell = layout.cellSize
        val left = layout.boardLeft + position.column * cell
        val top = layout.boardTop - position.row * cell
        val width = (if (horizontal) vehicle.length else 1) * cell
        val height = (if (horizontal) 1 else vehicle.length) * cell
        val inset = cell * SELECTION_HIGHLIGHT_INSET_RATIO

        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color = selectionHighlightColor
        shapes.rect(left + inset, top - height + inset, width - inset * 2f, height - inset * 2f)
        shapes.end()
    }

    private fun prepareVehicleOrder(
        level: LevelDefinition,
        layout: GameLayout,
        positions: Map<String, RenderPosition>,
        hiddenVehicleIds: Set<String>
    ) {
        val vehicleCount = level.vehicles.size
        if (orderedVehicleIndices.size < vehicleCount) {
            orderedVehicleIndices = IntArray(vehicleCount)
            vehicleDepthX = FloatArray(vehicleCount)
            vehicleDepthY = FloatArray(vehicleCount)
        }

        orderedVehicleCount = 0
        level.vehicles.forEachIndexed { index, vehicle ->
            if (vehicle.id in hiddenVehicleIds) return@forEachIndexed
            val position = positions.getValue(vehicle.id)
            val horizontal = vehicle.orientation == Orientation.HORIZONTAL
            vehicleDepthX[index] = layout.boardLeft + (
                position.column +
                    if (horizontal) vehicle.length / 2f else 0.5f
                ) * layout.cellSize
            vehicleDepthY[index] = layout.boardBottom + layout.boardHeight - (
                position.row +
                    if (horizontal) 0.5f else vehicle.length / 2f
                ) * layout.cellSize
            orderedVehicleIndices[orderedVehicleCount++] = index
        }

        for (index in 1 until orderedVehicleCount) {
            val vehicleIndex = orderedVehicleIndices[index]
            var insertion = index - 1
            while (insertion >= 0 && comesBefore(vehicleIndex, orderedVehicleIndices[insertion])) {
                orderedVehicleIndices[insertion + 1] = orderedVehicleIndices[insertion]
                insertion--
            }
            orderedVehicleIndices[insertion + 1] = vehicleIndex
        }
    }

    private fun comesBefore(first: Int, second: Int): Boolean =
        vehicleDepthY[first] > vehicleDepthY[second] ||
            (vehicleDepthY[first] == vehicleDepthY[second] &&
                vehicleDepthX[first] < vehicleDepthX[second])

    private fun drawDepthFace(face: BoardDepthFace) {
        val start = face.start
        val end = face.end
        val shiftedStartX = start.x + face.offsetX
        val shiftedStartY = start.y + face.offsetY
        val shiftedEndX = end.x + face.offsetX
        val shiftedEndY = end.y + face.offsetY
        shapes.triangle(
            start.x, start.y,
            end.x, end.y,
            shiftedEndX, shiftedEndY
        )
        shapes.triangle(
            start.x, start.y,
            shiftedEndX, shiftedEndY,
            shiftedStartX, shiftedStartY
        )
    }

    private fun drawAccessAprons() {
        shapes.color = RoadSurfacePalette.ASPHALT
        accessAprons.forEach { apron ->
            val bounds = apron.bounds
            shapes.rect(bounds.left, bounds.bottom, bounds.width, bounds.height)
        }
    }

    fun drawExitingVehicle(
        level: LevelDefinition,
        vehicleId: String,
        cellSize: Float,
        pose: DrivePose,
        collisionShake: VehicleCollisionShake? = null
    ) {
        val vehicle = level.vehicles.first { it.id == vehicleId }
        batch.projectionMatrix = projection
        batch.begin()
        vehicleRenderer.drawAnimatedSprite(
            vehicle,
            level.targetVehicleId,
            pose.x,
            pose.y,
            cellSize,
            pose.rotationDegrees,
            collisionShake?.horizontalOffsetFor(vehicleId, cellSize) ?: 0f,
            collisionShake?.verticalOffsetFor(vehicleId, cellSize) ?: 0f
        )
        batch.end()
    }

    private fun drawHintArrow(
        vehicle: Vehicle,
        position: RenderPosition,
        layout: GameLayout,
        direction: ExitSide
    ) {
        val cell = layout.cellSize
        val horizontal = vehicle.orientation == Orientation.HORIZONTAL
        val left = layout.boardLeft + position.column * cell
        val top = layout.boardBottom + layout.boardHeight - position.row * cell
        val width = (if (horizontal) vehicle.length else 1) * cell
        val height = (if (horizontal) 1 else vehicle.length) * cell
        val bottom = top - height
        drawHintFrame(left, bottom, width, height, cell)
        val (dx, dy) = when (direction) {
            ExitSide.LEFT -> -1f to 0f
            ExitSide.RIGHT -> 1f to 0f
            ExitSide.TOP -> 0f to 1f
            ExitSide.BOTTOM -> 0f to -1f
        }
        val edgeX = when {
            dx < 0f -> left
            dx > 0f -> left + width
            else -> left + width / 2f
        }
        val edgeY = when {
            dy < 0f -> top - height
            dy > 0f -> top
            else -> top - height / 2f
        }
        val startX = edgeX + dx * cell * HINT_ARROW_START_OFFSET
        val startY = edgeY + dy * cell * HINT_ARROW_START_OFFSET
        val tipX = edgeX + dx * cell * HINT_ARROW_LENGTH
        val tipY = edgeY + dy * cell * HINT_ARROW_LENGTH

        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        drawHintArrowPass(
            startX,
            startY,
            tipX,
            tipY,
            dx,
            dy,
            cell * HINT_ARROW_OUTLINE_SHAFT_WIDTH,
            cell * HINT_ARROW_OUTLINE_HEAD_WIDTH,
            cell * HINT_ARROW_OUTLINE_HEAD_LENGTH,
            HINT_ARROW_OUTLINE
        )
        drawHintArrowPass(
            startX,
            startY,
            tipX,
            tipY,
            dx,
            dy,
            cell * HINT_ARROW_SHAFT_WIDTH,
            cell * HINT_ARROW_HEAD_WIDTH,
            cell * HINT_ARROW_HEAD_LENGTH,
            HINT_ARROW
        )
        shapes.end()
    }

    private fun drawHintFrame(
        left: Float,
        bottom: Float,
        width: Float,
        height: Float,
        cellSize: Float
    ) {
        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        drawRectangleFrame(
            left - cellSize * HINT_FRAME_OUTER_INSET,
            bottom - cellSize * HINT_FRAME_OUTER_INSET,
            width + cellSize * HINT_FRAME_OUTER_INSET * 2f,
            height + cellSize * HINT_FRAME_OUTER_INSET * 2f,
            cellSize * HINT_FRAME_OUTER_THICKNESS,
            HINT_ARROW_OUTLINE
        )
        drawRectangleFrame(
            left - cellSize * HINT_FRAME_INNER_INSET,
            bottom - cellSize * HINT_FRAME_INNER_INSET,
            width + cellSize * HINT_FRAME_INNER_INSET * 2f,
            height + cellSize * HINT_FRAME_INNER_INSET * 2f,
            cellSize * HINT_FRAME_INNER_THICKNESS,
            HINT_ARROW
        )
        shapes.end()
    }

    private fun drawRectangleFrame(
        left: Float,
        bottom: Float,
        width: Float,
        height: Float,
        thickness: Float,
        color: Color
    ) {
        shapes.color = color
        shapes.rect(left, bottom, width, thickness)
        shapes.rect(left, bottom + height - thickness, width, thickness)
        shapes.rect(left, bottom + thickness, thickness, height - thickness * 2f)
        shapes.rect(left + width - thickness, bottom + thickness, thickness, height - thickness * 2f)
    }

    private fun drawHintArrowPass(
        startX: Float,
        startY: Float,
        tipX: Float,
        tipY: Float,
        dx: Float,
        dy: Float,
        shaftWidth: Float,
        headWidth: Float,
        headLength: Float,
        color: Color
    ) {
        val baseX = tipX - dx * headLength
        val baseY = tipY - dy * headLength
        val halfShaft = shaftWidth / 2f
        val halfHead = headWidth / 2f
        val perpendicularX = -dy
        val perpendicularY = dx

        shapes.color = color
        shapes.triangle(
            startX + perpendicularX * halfShaft, startY + perpendicularY * halfShaft,
            startX - perpendicularX * halfShaft, startY - perpendicularY * halfShaft,
            baseX - perpendicularX * halfShaft, baseY - perpendicularY * halfShaft
        )
        shapes.triangle(
            startX + perpendicularX * halfShaft, startY + perpendicularY * halfShaft,
            baseX - perpendicularX * halfShaft, baseY - perpendicularY * halfShaft,
            baseX + perpendicularX * halfShaft, baseY + perpendicularY * halfShaft
        )
        shapes.triangle(
            tipX, tipY,
            baseX + perpendicularX * halfHead, baseY + perpendicularY * halfHead,
            baseX - perpendicularX * halfHead, baseY - perpendicularY * halfHead
        )
    }

    private fun drawCurbs(
        left: Float,
        bottom: Float,
        width: Float,
        height: Float,
        curbThickness: Float,
        cellSize: Float,
        elasticObstacleResponse: ElasticObstacleResponse?
    ) {
        val markingThickness = maxOf(1f, cellSize * CURB_MARKING_THICKNESS_RATIO)
        curbSegments.forEach { segment ->
            val x: Float
            val y: Float
            val segmentWidth: Float
            val segmentHeight: Float
            val markingX: Float
            val markingY: Float
            val markingWidth: Float
            val markingHeight: Float
            when (segment.side) {
                ExitSide.LEFT -> {
                    x = left
                    y = segment.start
                    segmentWidth = curbThickness
                    segmentHeight = segment.end - segment.start
                    markingX = left + curbThickness - markingThickness
                    markingY = segment.start
                    markingWidth = markingThickness
                    markingHeight = segmentHeight
                }
                ExitSide.RIGHT -> {
                    x = left + width - curbThickness
                    y = segment.start
                    segmentWidth = curbThickness
                    segmentHeight = segment.end - segment.start
                    markingX = x
                    markingY = segment.start
                    markingWidth = markingThickness
                    markingHeight = segmentHeight
                }
                ExitSide.BOTTOM -> {
                    x = segment.start + (left - (cachedLayout?.boardLeft ?: left))
                    y = bottom
                    segmentWidth = segment.end - segment.start
                    segmentHeight = curbThickness
                    markingX = segment.start + (left - (cachedLayout?.boardLeft ?: left))
                    markingY = bottom + curbThickness - markingThickness
                    markingWidth = segmentWidth
                    markingHeight = markingThickness
                }
                ExitSide.TOP -> {
                    x = segment.start + (left - (cachedLayout?.boardLeft ?: left))
                    y = bottom + height - curbThickness
                    segmentWidth = segment.end - segment.start
                    segmentHeight = curbThickness
                    markingX = x
                    markingY = y
                    markingWidth = segmentWidth
                    markingHeight = markingThickness
                }
            }
            val offsetX = elasticObstacleResponse?.horizontalOffsetFor(segment.id, cellSize) ?: 0f
            val offsetY = elasticObstacleResponse?.verticalOffsetFor(segment.id, cellSize) ?: 0f
            shapes.color = CURB
            shapes.roundedRect(
                x + offsetX,
                y + offsetY,
                segmentWidth,
                segmentHeight,
                minOf(segmentWidth, segmentHeight) * CURB_END_RADIUS_RATIO
            )
            shapes.color = when (segment.side) {
                ExitSide.TOP, ExitSide.LEFT -> CURB_HIGHLIGHT
                ExitSide.BOTTOM, ExitSide.RIGHT -> CURB_SHADE
            }
            shapes.roundedRect(
                markingX + offsetX,
                markingY + offsetY,
                markingWidth,
                markingHeight,
                minOf(markingWidth, markingHeight) * CURB_END_RADIUS_RATIO
            )
        }
    }

    private fun drawPavementTexture(
        left: Float,
        bottom: Float,
        width: Float,
        height: Float,
        cellSize: Float
    ) {
        for (index in 0 until PAVEMENT_GRAIN_COUNT) {
            val xRatio = noise(index * 2 + 17) / Int.MAX_VALUE.toFloat()
            val yRatio = noise(index * 2 + 53) / Int.MAX_VALUE.toFloat()
            val markLength = maxOf(1f, cellSize * (
                GRAIN_MIN_LENGTH_RATIO +
                    noise(index * 3 + 71) / Int.MAX_VALUE.toFloat() *
                    GRAIN_LENGTH_RANGE_RATIO
                ))
            val markThickness = maxOf(1f, cellSize * GRAIN_THICKNESS_RATIO)
            val x = left + xRatio * (width - markLength)
            val y = bottom + yRatio * (height - markThickness)
            shapes.color = if (index % GRAIN_DARK_FREQUENCY == 0) GRAIN_DARK else GRAIN_LIGHT
            shapes.rect(x, y, markLength, markThickness)
        }
    }

    private fun drawBoardGrid(
        left: Float,
        bottom: Float,
        width: Float,
        height: Float,
        level: LevelDefinition,
        cellSize: Float
    ) {
        shapes.color = BOARD_GRID
        val lineWidth = maxOf(0.75f, cellSize * BOARD_GRID_LINE_RATIO)
        for (column in 1 until level.board.columns) {
            val x = left + column * cellSize - lineWidth / 2f
            shapes.rect(x, bottom, lineWidth, height)
        }
        for (row in 1 until level.board.rows) {
            val y = bottom + row * cellSize - lineWidth / 2f
            shapes.rect(left, y, width, lineWidth)
        }
    }

    private fun noise(seed: Int): Int {
        var value = seed
        value = (value xor (value ushr 16)) * NOISE_MULTIPLIER_ONE
        value = (value xor (value ushr 15)) * NOISE_MULTIPLIER_TWO
        return (value xor (value ushr 16)) and Int.MAX_VALUE
    }

    fun drawEscapingTarget(level: LevelDefinition, cellSize: Float, pose: DrivePose) =
        drawExitingVehicle(level, level.targetVehicleId, cellSize, pose)

    var projection: com.badlogic.gdx.math.Matrix4 = com.badlogic.gdx.math.Matrix4()

    private companion object {
        const val SELECTION_HIGHLIGHT_INSET_RATIO = 0.04f
        const val CURB_THICKNESS_RATIO = 0.12f
        const val CURB_END_RADIUS_RATIO = 0.45f
        const val CURB_MARKING_THICKNESS_RATIO = 0.018f
        const val BOARD_CORNER_RADIUS_RATIO = 0.18f
        const val BOARD_SURFACE_CORNER_RADIUS_RATIO = 0.12f
        const val PAVEMENT_GRAIN_COUNT = 40
        const val GRAIN_MIN_LENGTH_RATIO = 0.025f
        const val GRAIN_LENGTH_RANGE_RATIO = 0.045f
        const val GRAIN_THICKNESS_RATIO = 0.02f
        const val GRAIN_DARK_FREQUENCY = 5
        const val BOARD_GRID_LINE_RATIO = 0.012f
        const val HINT_ARROW_START_OFFSET = 0.15f
        const val HINT_ARROW_LENGTH = 0.88f
        const val HINT_ARROW_HEAD_LENGTH = 0.24f
        const val HINT_ARROW_SHAFT_WIDTH = 0.15f
        const val HINT_ARROW_HEAD_WIDTH = 0.4f
        const val HINT_ARROW_OUTLINE_SHAFT_WIDTH = 0.25f
        const val HINT_ARROW_OUTLINE_HEAD_LENGTH = 0.31f
        const val HINT_ARROW_OUTLINE_HEAD_WIDTH = 0.56f
        const val HINT_FRAME_OUTER_INSET = 0.15f
        const val HINT_FRAME_OUTER_THICKNESS = 0.1f
        const val HINT_FRAME_INNER_INSET = 0.05f
        const val HINT_FRAME_INNER_THICKNESS = 0.05f
        const val NOISE_MULTIPLIER_ONE = 0x7feb352d
        const val NOISE_MULTIPLIER_TWO = 0x5bd1e995
        val BOARD_FRONT_FACE = Color(0.25f, 0.24f, 0.22f, 1f)
        val BOARD_RIGHT_FACE = Color(0.3f, 0.29f, 0.27f, 1f)
        val BOARD_EDGE = Color(0.23f, 0.25f, 0.25f, 1f)
        val BOARD = Color.valueOf("505963")
        val BOARD_GRID = Color(0.87f, 0.92f, 0.96f, 0.22f)
        val CURB = Color(0.58f, 0.57f, 0.53f, 1f)
        val CURB_HIGHLIGHT = Color(0.9f, 0.86f, 0.72f, 0.62f)
        val CURB_SHADE = Color(0.65f, 0.61f, 0.52f, 0.48f)
        val GRAIN_LIGHT = Color(0.89f, 0.93f, 0.97f, 0.08f)
        val GRAIN_DARK = Color(0.12f, 0.15f, 0.19f, 0.12f)
        val HINT_ARROW = Color(0.08f, 0.84f, 0.88f, 1f)
        val HINT_ARROW_OUTLINE = Color(0.02f, 0.08f, 0.13f, 1f)
    }
}
