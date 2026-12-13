package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation

class BoardRenderer(
    private val shapes: ShapeRenderer,
    private val renderVehiclesAsSprites: Boolean = true
) {
    private val vehicleRenderer = VehicleRenderer(shapes)
    private var cachedLevel: LevelDefinition? = null
    private var cachedLayout: GameLayout? = null
    private var curbSegments: List<ParkingCurbSegment> = emptyList()

    fun draw(
        level: LevelDefinition,
        layout: GameLayout,
        positions: Map<String, RenderPosition>,
        hiddenVehicleIds: Set<String> = emptySet(),
        selectedVehicleId: String? = null,
        collisionShake: VehicleCollisionShake? = null,
        elasticObstacleResponse: ElasticObstacleResponse? = null
    ) {
        val left = layout.boardLeft
        val bottom = layout.boardBottom
        val width = layout.boardWidth
        val height = layout.boardHeight
        val cell = layout.cellSize
        if (cachedLevel !== level || cachedLayout !== layout) {
            curbSegments = ParkingBoardGeometry.curbSegments(level, layout)
            cachedLevel = level
            cachedLayout = layout
        }
        val curbThickness = cell * CURB_THICKNESS_RATIO

        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = BOARD_SHADOW
        shapes.rect(
            left - cell * SHADOW_OUTSET_RATIO,
            bottom - cell * SHADOW_OUTSET_RATIO,
            width + cell * SHADOW_OUTSET_RATIO * 2f,
            height + cell * SHADOW_OUTSET_RATIO * 2f
        )
        shapes.color = BOARD_EDGE
        shapes.rect(left, bottom, width, height)
        shapes.color = BOARD
        shapes.rect(
            left + curbThickness,
            bottom + curbThickness,
            width - curbThickness * 2f,
            height - curbThickness * 2f
        )
        drawPavementTexture(
            left + curbThickness,
            bottom + curbThickness,
            width - curbThickness * 2f,
            height - curbThickness * 2f,
            cell
        )
        drawParkingStallCues(
            level,
            left + curbThickness,
            bottom + curbThickness,
            cell
        )
        drawCurbs(left, bottom, width, height, curbThickness, cell, elasticObstacleResponse)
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
        val visibleVehicles = level.vehicles.filterNot { it.id in hiddenVehicleIds }
        val depthOrder = WorldProjection.backToFront(
            visibleVehicles.map { vehicle ->
                val position = positions.getValue(vehicle.id)
                val horizontal = vehicle.orientation == Orientation.HORIZONTAL
                val centerX = left + (
                    position.column +
                        if (horizontal) vehicle.length / 2f else 0.5f
                    ) * cell
                val centerY = bottom + height - (
                    position.row +
                        if (horizontal) 0.5f else vehicle.length / 2f
                    ) * cell
                WorldPoint(centerX, centerY)
            }
        )
        selectedVehicleId?.let { selectedId ->
            visibleVehicles.firstOrNull { it.id == selectedId }?.let { vehicle ->
                val position = positions.getValue(vehicle.id)
                val x = left + position.column * cell
                val y = bottom + height - (position.row + if (vehicle.orientation == Orientation.HORIZONTAL) 1 else vehicle.length) * cell
                val vehicleWidth = (if (vehicle.orientation == Orientation.HORIZONTAL) vehicle.length else 1) * cell
                val vehicleHeight = (if (vehicle.orientation == Orientation.HORIZONTAL) 1 else vehicle.length) * cell
                drawHighlight(x, y, vehicleWidth, vehicleHeight)
            }
        }
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        depthOrder.forEach { index ->
            val vehicle = visibleVehicles[index]
            val position = positions.getValue(vehicle.id)
            if (renderVehiclesAsSprites) {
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
            } else {
                vehicleRenderer.drawFallback(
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
        }
        shapes.end()
    }

    private fun drawParkingStallCues(
        level: LevelDefinition,
        surfaceLeft: Float,
        surfaceBottom: Float,
        cellSize: Float
    ) {
        val surfaceWidth = level.board.columns * cellSize - cellSize * CURB_THICKNESS_RATIO * 2f
        val surfaceHeight = level.board.rows * cellSize - cellSize * CURB_THICKNESS_RATIO * 2f
        val lineWidth = maxOf(1f, cellSize * STALL_MARKING_THICKNESS_RATIO)
        val markLength = cellSize * STALL_MARKING_LENGTH_RATIO
        shapes.color = STALL_MARKING

        for (column in 0 until level.board.columns step STALL_MARKING_CELL_STEP) {
            val x = surfaceLeft + column * cellSize + cellSize * STALL_MARKING_OFFSET_RATIO
            if (level.exits.none { it.side == ExitSide.TOP && it.position == column }) {
                shapes.rect(x, surfaceBottom + surfaceHeight - markLength, lineWidth, markLength)
            }
            if (level.exits.none { it.side == ExitSide.BOTTOM && it.position == column }) {
                shapes.rect(x, surfaceBottom, lineWidth, markLength)
            }
        }
        for (row in 0 until level.board.rows step STALL_MARKING_CELL_STEP) {
            val y = surfaceBottom + surfaceHeight - (row + 1) * cellSize +
                cellSize * STALL_MARKING_OFFSET_RATIO
            if (level.exits.none { it.side == ExitSide.LEFT && it.position == row }) {
                shapes.rect(surfaceLeft, y, markLength, lineWidth)
            }
            if (level.exits.none { it.side == ExitSide.RIGHT && it.position == row }) {
                shapes.rect(surfaceLeft + surfaceWidth - markLength, y, markLength, lineWidth)
            }
        }
    }

    fun drawExitingVehicle(
        level: LevelDefinition,
        vehicleId: String,
        cellSize: Float,
        pose: DrivePose,
        highlighted: Boolean = false,
        collisionShake: VehicleCollisionShake? = null
    ) {
        val vehicle = level.vehicles.first { it.id == vehicleId }
        if (highlighted) {
            val vehicleWidth = (if (vehicle.orientation == Orientation.HORIZONTAL) vehicle.length else 1) * cellSize
            val vehicleHeight = (if (vehicle.orientation == Orientation.HORIZONTAL) 1 else vehicle.length) * cellSize
            drawHighlight(
                pose.x - vehicleWidth / 2f,
                pose.y - vehicleHeight / 2f,
                vehicleWidth,
                vehicleHeight
            )
        }
        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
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
        shapes.end()
    }

    private fun drawHighlight(x: Float, y: Float, width: Float, height: Float) {
        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color = SELECTION
        shapes.rect(x + width * 0.035f, y + height * 0.035f, width * 0.93f, height * 0.93f)
        shapes.end()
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
            shapes.rect(x + offsetX, y + offsetY, segmentWidth, segmentHeight)
            shapes.color = CURB_MARKING
            shapes.rect(markingX + offsetX, markingY + offsetY, markingWidth, markingHeight)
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
        const val CURB_THICKNESS_RATIO = 0.12f
        const val CURB_MARKING_THICKNESS_RATIO = 0.018f
        const val SHADOW_OUTSET_RATIO = 0.07f
        const val PAVEMENT_GRAIN_COUNT = 76
        const val GRAIN_MIN_LENGTH_RATIO = 0.025f
        const val GRAIN_LENGTH_RANGE_RATIO = 0.045f
        const val GRAIN_THICKNESS_RATIO = 0.02f
        const val GRAIN_DARK_FREQUENCY = 5
        const val STALL_MARKING_CELL_STEP = 2
        const val STALL_MARKING_THICKNESS_RATIO = 0.018f
        const val STALL_MARKING_LENGTH_RATIO = 0.28f
        const val STALL_MARKING_OFFSET_RATIO = 0.1f
        const val NOISE_MULTIPLIER_ONE = 0x7feb352d
        const val NOISE_MULTIPLIER_TWO = 0x5bd1e995
        val BOARD_SHADOW = Color(0.015f, 0.025f, 0.032f, 0.72f)
        val BOARD_EDGE = Color(0.23f, 0.25f, 0.25f, 1f)
        val BOARD = Color(0.46f, 0.43f, 0.38f, 1f)
        val CURB = Color(0.58f, 0.57f, 0.53f, 1f)
        val CURB_MARKING = Color(0.9f, 0.82f, 0.58f, 0.72f)
        val STALL_MARKING = Color(0.92f, 0.88f, 0.78f, 0.48f)
        val GRAIN_LIGHT = Color(0.8f, 0.76f, 0.68f, 0.12f)
        val GRAIN_DARK = Color(0.19f, 0.18f, 0.16f, 0.16f)
        val SELECTION = Color(1f, 0.9f, 0.44f, 0.88f)
    }
}
