package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.math.Matrix4
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal data class EffectPoint(val x: Float, val y: Float)

internal object EffectGeometry {
    fun vehicleCenter(layout: GameLayout, vehicle: Vehicle, position: Position): EffectPoint =
        when (vehicle.orientation) {
            Orientation.HORIZONTAL -> EffectPoint(
                layout.boardLeft + (position.column + vehicle.length / 2f) * layout.cellSize,
                layout.boardTop - (position.row + 0.5f) * layout.cellSize
            )
            Orientation.VERTICAL -> EffectPoint(
                layout.boardLeft + (position.column + 0.5f) * layout.cellSize,
                layout.boardTop - (position.row + vehicle.length / 2f) * layout.cellSize
            )
        }

    fun exitIndicatorCenter(layout: GameLayout, side: ExitSide, position: Int): EffectPoint {
        val offset = layout.cellSize * EXIT_INDICATOR_OFFSET_CELLS
        return when (side) {
            ExitSide.LEFT -> EffectPoint(
                layout.boardLeft - offset,
                layout.boardTop - (position + 0.5f) * layout.cellSize
            )
            ExitSide.RIGHT -> EffectPoint(
                layout.boardRight + offset,
                layout.boardTop - (position + 0.5f) * layout.cellSize
            )
            ExitSide.TOP -> EffectPoint(
                layout.boardLeft + (position + 0.5f) * layout.cellSize,
                layout.boardTop + offset
            )
            ExitSide.BOTTOM -> EffectPoint(
                layout.boardLeft + (position + 0.5f) * layout.cellSize,
                layout.boardBottom - offset
            )
        }
    }

    private const val EXIT_INDICATOR_OFFSET_CELLS = 0.38f
}

internal class VictoryEffectTimeline(
    private val durationSeconds: Float = 1.65f
) {
    private var elapsed = -1f

    init {
        require(durationSeconds > 0f)
    }

    val isActive: Boolean
        get() = elapsed >= 0f && elapsed < durationSeconds

    val progress: Float
        get() = if (isActive) (elapsed / durationSeconds).coerceIn(0f, 1f) else 1f

    fun advance(delta: Float, exitComplete: Boolean) {
        require(delta >= 0f)
        if (elapsed < 0f) {
            if (exitComplete) elapsed = 0f
        } else {
            elapsed += delta
        }
    }

    fun reset() {
        elapsed = -1f
    }
}

internal object MovementEffectTiming {
    const val SLIDE_SECONDS = 0.15f
    const val LIFETIME_SECONDS = 0.48f

    fun progress(elapsed: Float): Float = (elapsed / SLIDE_SECONDS).coerceIn(0f, 1f)

    fun alpha(elapsed: Float): Float =
        if (elapsed <= SLIDE_SECONDS) {
            1f
        } else {
            (1f - (elapsed - SLIDE_SECONDS) / (LIFETIME_SECONDS - SLIDE_SECONDS))
                .coerceIn(0f, 1f)
        }

    fun isActive(elapsed: Float): Boolean = elapsed < LIFETIME_SECONDS
}

class VisualEffectsRenderer(
    private val batch: SpriteBatch,
    private val textures: Map<String, Texture>
) {
    var projection: Matrix4 = Matrix4()
    private val motionEffects = Array(MAX_MOTION_EFFECTS) { MotionEffect() }
    private val skidEffects = Array(MAX_SKID_EFFECTS) { SkidEffect() }
    private val victoryTimeline = VictoryEffectTimeline()
    private var exitMarkers: Array<ExitMarker> = emptyArray()
    private var screenWidth = 0f
    private var screenHeight = 0f
    private var boardSize = 0f
    private var cellSize = 0f
    private var elapsed = 0f
    private var previousPose: DrivePose? = null
    private var turnAccumulator = 0f
    private var skidCooldown = 0f

    fun resize(level: LevelDefinition, layout: GameLayout) {
        screenWidth = layout.screenWidth
        screenHeight = layout.screenHeight
        boardSize = min(layout.boardWidth, layout.boardHeight)
        cellSize = layout.cellSize
        exitMarkers = Array(level.exits.size) { index ->
            val exit = level.exits[index]
            val center = EffectGeometry.exitIndicatorCenter(layout, exit.side, exit.position)
            ExitMarker(
                side = exit.side,
                position = exit.position,
                centerX = center.x,
                centerY = center.y,
                indicatorPath = EffectAssetCatalog.exitIndicator(exit.side).path
            )
        }
    }

    fun startSlide(
        vehicle: Vehicle,
        targetVehicleId: String,
        from: Position,
        to: Position,
        layout: GameLayout
    ) {
        val start = EffectGeometry.vehicleCenter(layout, vehicle, from)
        val end = EffectGeometry.vehicleCenter(layout, vehicle, to)
        val deltaX = end.x - start.x
        val deltaY = end.y - start.y
        val distance = kotlin.math.hypot(deltaX, deltaY)
        if (distance <= DISTANCE_EPSILON) return

        val effect = motionSlot()
        effect.active = true
        effect.elapsed = 0f
        effect.startX = start.x
        effect.startY = start.y
        effect.endX = end.x
        effect.endY = end.y
        effect.directionX = deltaX / distance
        effect.directionY = deltaY / distance
        effect.rotation = Math.toDegrees(atan2(deltaY.toDouble(), deltaX.toDouble())).toFloat()
        effect.bodyLength = vehicle.length * layout.cellSize
        effect.cellSize = layout.cellSize
        effect.trailPath = if (vehicle.id == targetVehicleId) RED_TRAIL_PATH else BLUE_TRAIL_PATH
    }

    fun update(delta: Float, drivePose: DrivePose?, exitComplete: Boolean) {
        require(delta >= 0f)
        elapsed += delta
        motionEffects.forEach { effect ->
            if (effect.active) {
                effect.elapsed += delta
                if (!MovementEffectTiming.isActive(effect.elapsed)) effect.active = false
            }
        }
        skidEffects.forEach { effect ->
            if (effect.active) {
                effect.elapsed += delta
                if (effect.elapsed >= SKID_LIFETIME) effect.active = false
            }
        }
        skidCooldown = (skidCooldown - delta).coerceAtLeast(0f)
        if (drivePose == null) {
            previousPose = null
            turnAccumulator = 0f
        } else {
            val previous = previousPose
            if (previous != null) {
                turnAccumulator += abs(shortestAngleDelta(previous.rotationDegrees, drivePose.rotationDegrees))
                if (turnAccumulator >= SKID_TURN_THRESHOLD && skidCooldown <= 0f) {
                    startSkid(previous.x, previous.y, drivePose.rotationDegrees)
                    turnAccumulator = 0f
                    skidCooldown = SKID_COOLDOWN
                }
            }
            previousPose = drivePose
        }
        victoryTimeline.advance(delta, exitComplete)
    }

    fun draw(
        layout: GameLayout,
        activeExit: Exit?,
        drivePose: DrivePose?,
        targetVehicle: Vehicle?
    ) {
        batch.projectionMatrix = projection
        batch.begin()
        drawSkids()
        drawExitMarkers(activeExit)
        drawMovementEffects()
        if (drivePose != null && targetVehicle != null) {
            drawEscapeMotion(drivePose, targetVehicle, layout.cellSize)
        }
        batch.setColor(1f, 1f, 1f, 1f)
        batch.end()
    }

    fun drawVictoryCelebration(ui: GameUiLayout) {
        if (!victoryTimeline.isActive) return
        batch.projectionMatrix = projection
        batch.begin()
        drawVictory(ui)
        batch.setColor(1f, 1f, 1f, 1f)
        batch.end()
    }

    fun reset() {
        motionEffects.forEach { it.active = false }
        skidEffects.forEach { it.active = false }
        previousPose = null
        turnAccumulator = 0f
        skidCooldown = 0f
        victoryTimeline.reset()
    }

    private fun drawExitMarkers(activeExit: Exit?) {
        val pulse = 0.92f + 0.08f * sin(elapsed * EXIT_PULSE_SPEED)
        exitMarkers.forEach { marker ->
            if (activeExit?.side == marker.side && activeExit.position == marker.position) {
                val gate = texture(GREEN_GATE_PATH)
                val horizontalExit = marker.side == ExitSide.LEFT || marker.side == ExitSide.RIGHT
                val gateWidth = if (horizontalExit) cellSize * GATE_DEPTH_CELLS else cellSize * GATE_SPAN_CELLS
                val gateHeight = if (horizontalExit) cellSize * GATE_SPAN_CELLS else cellSize * GATE_DEPTH_CELLS
                drawCentered(
                    gate,
                    marker.centerX,
                    marker.centerY,
                    gateWidth,
                    gateHeight,
                    if (horizontalExit) 90f else 0f,
                    0.72f * pulse
                )
            }
            val indicator = texture(marker.indicatorPath)
            val size = cellSize * EXIT_INDICATOR_SIZE_CELLS
            drawCentered(
                indicator,
                marker.centerX,
                marker.centerY,
                size,
                size,
                0f,
                if (activeExit?.side == marker.side && activeExit.position == marker.position) {
                    0.9f
                } else {
                    0.56f * pulse
                }
            )
        }
    }

    private fun drawMovementEffects() {
        motionEffects.forEach { effect ->
            if (!effect.active) return@forEach
            val movementProgress = MovementEffectTiming.progress(effect.elapsed)
            val easedProgress = 1f - (1f - movementProgress) * (1f - movementProgress) *
                (1f - movementProgress)
            val centerX = effect.startX + (effect.endX - effect.startX) * easedProgress
            val centerY = effect.startY + (effect.endY - effect.startY) * easedProgress
            val fade = MovementEffectTiming.alpha(effect.elapsed)
            val rearX = centerX - effect.directionX * effect.bodyLength * TRAIL_REAR_OFFSET
            val rearY = centerY - effect.directionY * effect.bodyLength * TRAIL_REAR_OFFSET
            val vertical = abs(effect.directionY) > abs(effect.directionX)
            drawCentered(
                texture(effect.trailPath),
                rearX,
                rearY,
                effect.bodyLength * TRAIL_LENGTH_RATIO,
                effect.cellSize * TRAIL_THICKNESS_RATIO,
                if (vertical) effect.rotation else 0f,
                TRAIL_ALPHA * fade
            )
            drawCentered(
                texture(DUST_PATH),
                rearX - effect.directionX * effect.cellSize * DUST_OFFSET_CELLS,
                rearY - effect.directionY * effect.cellSize * DUST_OFFSET_CELLS,
                effect.cellSize * DUST_SIZE_CELLS,
                effect.cellSize * DUST_SIZE_CELLS * DUST_ASPECT_RATIO,
                0f,
                DUST_ALPHA * fade
            )
        }
    }

    private fun drawEscapeMotion(pose: DrivePose, vehicle: Vehicle, cell: Float) {
        val headingRadians = Math.toRadians((pose.rotationDegrees + 90f).toDouble())
        val directionX = cos(headingRadians).toFloat()
        val directionY = sin(headingRadians).toFloat()
        val bodyLength = vehicle.length * cell
        val rearX = pose.x - directionX * bodyLength * TRAIL_REAR_OFFSET
        val rearY = pose.y - directionY * bodyLength * TRAIL_REAR_OFFSET
        val pulse = 0.86f + 0.14f * sin(elapsed * ESCAPE_EFFECT_PULSE_SPEED)
        drawCentered(
            texture(RED_TRAIL_PATH),
            rearX,
            rearY,
            bodyLength * TRAIL_LENGTH_RATIO,
            cell * TRAIL_THICKNESS_RATIO,
            pose.rotationDegrees + 90f,
            ESCAPE_TRAIL_ALPHA * pulse
        )
        drawCentered(
            texture(DUST_PATH),
            rearX - directionX * cell * DUST_OFFSET_CELLS,
            rearY - directionY * cell * DUST_OFFSET_CELLS,
            cell * DUST_SIZE_CELLS,
            cell * DUST_SIZE_CELLS * DUST_ASPECT_RATIO,
            0f,
            ESCAPE_DUST_ALPHA * pulse
        )
    }

    private fun drawSkids() {
        val skidTexture = texture(SKID_PATH)
        skidEffects.forEach { effect ->
            if (!effect.active) return@forEach
            val fade = (1f - effect.elapsed / SKID_LIFETIME).coerceIn(0f, 1f)
            drawCentered(
                skidTexture,
                effect.x,
                effect.y,
                cellSize * SKID_SIZE_CELLS,
                cellSize * SKID_SIZE_CELLS,
                effect.rotation,
                SKID_ALPHA * fade
            )
        }
    }

    private fun drawVictory(ui: GameUiLayout) {
        val progress = victoryTimeline.progress
        val confetti = texture(CONFETTI_PATH)
        val ribbons = texture(RIBBON_PATH)
        val stars = texture(STAR_CLUSTER_PATH)
        val starTrail = texture(STAR_TRAIL_PATH)
        val burst = texture(GOLD_BURST_PATH)
        val topBandBottom = (ui.victoryBadge.top + cellSize * VICTORY_SAFE_GAP_CELLS)
            .coerceAtMost(screenHeight)
        val topBandHeight = screenHeight - topBandBottom
        val bottomBandHeight = ui.completionPanel.bottom.coerceAtLeast(0f)
        val confettiWidth = min(
            screenWidth * CELEBRATION_WIDTH_RATIO,
            topBandHeight * confetti.width / confetti.height * CELEBRATION_BAND_FILL
        )
        val confettiHeight = confettiWidth * confetti.height / confetti.width
        val ribbonWidth = min(
            screenWidth * CELEBRATION_WIDTH_RATIO,
            bottomBandHeight * ribbons.width / ribbons.height * CELEBRATION_BAND_FILL
        ) * RIBBON_SCALE
        val ribbonHeight = ribbonWidth * ribbons.height / ribbons.width
        val fade = (1f - progress).coerceIn(0f, 1f)
        drawCentered(
            confetti,
            screenWidth / 2f,
            topBandBottom + topBandHeight * TOP_EFFECT_CENTER_RATIO,
            confettiWidth,
            confettiHeight,
            0f,
            CONFETTI_ALPHA * fade
        )
        drawCentered(
            ribbons,
            screenWidth / 2f,
            bottomBandHeight * BOTTOM_EFFECT_CENTER_RATIO,
            ribbonWidth,
            ribbonHeight,
            sin(elapsed * RIBBON_ROTATION_SPEED) * RIBBON_ROTATION_DEGREES,
            RIBBON_ALPHA * fade
        )
        val burstSize = min(topBandHeight * GOLD_BURST_BAND_RATIO, boardSize * GOLD_BURST_BOARD_RATIO)
        drawCentered(
            burst,
            screenWidth * GOLD_BURST_X_RATIO,
            topBandBottom + topBandHeight * TOP_EFFECT_CENTER_RATIO,
            burstSize * (GOLD_BURST_START_SCALE + progress * GOLD_BURST_GROWTH),
            burstSize * (GOLD_BURST_START_SCALE + progress * GOLD_BURST_GROWTH),
            0f,
            GOLD_BURST_ALPHA * fade
        )
        val starSize = min(
            min(cellSize * STAR_SIZE_CELLS, boardSize * STAR_SIZE_RATIO),
            topBandHeight * STAR_TOP_BAND_RATIO
        )
        drawCentered(
            stars,
            screenWidth * STAR_X_RATIO,
            topBandBottom + topBandHeight * TOP_EFFECT_CENTER_RATIO,
            starSize,
            starSize,
            0f,
            STAR_ALPHA * fade
        )
        val starTrailWidth = min(
            screenWidth * STAR_TRAIL_WIDTH_RATIO,
            bottomBandHeight * starTrail.width / starTrail.height * CELEBRATION_BAND_FILL
        )
        drawCentered(
            starTrail,
            screenWidth / 2f,
            bottomBandHeight * BOTTOM_EFFECT_CENTER_RATIO,
            starTrailWidth,
            starTrailWidth * starTrail.height / starTrail.width,
            sin(elapsed * STAR_TRAIL_ROTATION_SPEED) * STAR_TRAIL_ROTATION_DEGREES,
            STAR_TRAIL_ALPHA * fade
        )
    }

    private fun drawCentered(
        texture: Texture,
        centerX: Float,
        centerY: Float,
        width: Float,
        height: Float,
        rotation: Float,
        alpha: Float
    ) {
        if (alpha <= 0f) return
        batch.setColor(1f, 1f, 1f, alpha.coerceIn(0f, 1f))
        batch.draw(
            texture,
            centerX - width / 2f,
            centerY - height / 2f,
            width / 2f,
            height / 2f,
            width,
            height,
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
    }

    private fun startSkid(x: Float, y: Float, rotation: Float) {
        var target = skidEffects[0]
        for (effect in skidEffects) {
            if (!effect.active) {
                target = effect
                break
            }
            if (effect.elapsed > target.elapsed) target = effect
        }
        target.active = true
        target.elapsed = 0f
        target.x = x
        target.y = y
        target.rotation = rotation
    }

    private fun motionSlot(): MotionEffect {
        var target = motionEffects[0]
        for (effect in motionEffects) {
            if (!effect.active) return effect
            if (effect.elapsed > target.elapsed) target = effect
        }
        return target
    }

    private fun texture(path: String): Texture =
        textures[path] ?: error("No loaded effect texture is mapped to '$path'.")

    private fun shortestAngleDelta(first: Float, second: Float): Float =
        ((second - first + 540f) % 360f) - 180f

    private class ExitMarker(
        val side: ExitSide,
        val position: Int,
        val centerX: Float,
        val centerY: Float,
        val indicatorPath: String
    )

    private class MotionEffect {
        var active = false
        var elapsed = 0f
        var startX = 0f
        var startY = 0f
        var endX = 0f
        var endY = 0f
        var directionX = 0f
        var directionY = 0f
        var rotation = 0f
        var bodyLength = 0f
        var cellSize = 0f
        var trailPath = RED_TRAIL_PATH
    }

    private class SkidEffect {
        var active = false
        var elapsed = 0f
        var x = 0f
        var y = 0f
        var rotation = 0f
    }

    private companion object {
        const val MAX_MOTION_EFFECTS = 8
        const val MAX_SKID_EFFECTS = 8
        const val DISTANCE_EPSILON = 0.0001f
        const val SKID_LIFETIME = 0.42f
        const val SKID_COOLDOWN = 0.14f
        const val SKID_TURN_THRESHOLD = 12f
        const val EXIT_PULSE_SPEED = 2.7f
        const val EXIT_INDICATOR_SIZE_CELLS = 0.72f
        const val GATE_DEPTH_CELLS = 1.25f
        const val GATE_SPAN_CELLS = 0.72f
        const val TRAIL_REAR_OFFSET = 0.48f
        const val TRAIL_LENGTH_RATIO = 1.35f
        const val TRAIL_THICKNESS_RATIO = 0.74f
        const val DUST_OFFSET_CELLS = 0.42f
        const val DUST_SIZE_CELLS = 0.6f
        const val DUST_ASPECT_RATIO = 0.72f
        const val TRAIL_ALPHA = 0.64f
        const val DUST_ALPHA = 0.3f
        const val SKID_SIZE_CELLS = 0.8f
        const val SKID_ALPHA = 0.42f
        const val ESCAPE_TRAIL_ALPHA = 0.46f
        const val ESCAPE_DUST_ALPHA = 0.2f
        const val ESCAPE_EFFECT_PULSE_SPEED = 7f
        const val CELEBRATION_WIDTH_RATIO = 0.96f
        const val RIBBON_SCALE = 0.8f
        const val CONFETTI_ALPHA = 0.9f
        const val RIBBON_ALPHA = 0.72f
        const val VICTORY_SAFE_GAP_CELLS = 0.16f
        const val CELEBRATION_BAND_FILL = 0.82f
        const val TOP_EFFECT_CENTER_RATIO = 0.55f
        const val BOTTOM_EFFECT_CENTER_RATIO = 0.52f
        const val RIBBON_ROTATION_SPEED = 1.7f
        const val RIBBON_ROTATION_DEGREES = 7f
        const val GOLD_BURST_BAND_RATIO = 0.42f
        const val GOLD_BURST_BOARD_RATIO = 0.3f
        const val GOLD_BURST_X_RATIO = 0.18f
        const val GOLD_BURST_START_SCALE = 0.32f
        const val GOLD_BURST_GROWTH = 0.52f
        const val GOLD_BURST_ALPHA = 0.8f
        const val STAR_X_RATIO = 0.82f
        const val STAR_SIZE_CELLS = 2.4f
        const val STAR_SIZE_RATIO = 0.45f
        const val STAR_TOP_BAND_RATIO = 0.7f
        const val STAR_ALPHA = 0.88f
        const val STAR_TRAIL_WIDTH_RATIO = 0.9f
        const val STAR_TRAIL_ALPHA = 0.8f
        const val STAR_TRAIL_ROTATION_SPEED = 1.2f
        const val STAR_TRAIL_ROTATION_DEGREES = 6f
        const val RED_TRAIL_PATH = "effects/motion/speed-trails/speed-trail-red.png"
        const val BLUE_TRAIL_PATH = "effects/motion/speed-trails/speed-trail-blue.png"
        const val SKID_PATH = "effects/motion/tire-skids/tire-skid-curve-01.png"
        const val DUST_PATH = "effects/particles/dust/dust-cloud-small.png"
        const val GREEN_GATE_PATH = "effects/exit-glow/green-exit-energy-gate.png"
        const val CONFETTI_PATH = "effects/celebration/confetti-burst.png"
        const val RIBBON_PATH = "effects/particles/confetti/curved-ribbon-particles.png"
        const val STAR_CLUSTER_PATH = "effects/particles/stars/golden-star-cluster.png"
        const val STAR_TRAIL_PATH = "effects/celebration/golden-star-trail.png"
        const val GOLD_BURST_PATH = "effects/celebration/golden-celebration-burst.png"
    }
}
