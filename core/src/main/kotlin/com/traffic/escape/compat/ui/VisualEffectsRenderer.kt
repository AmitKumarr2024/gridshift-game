package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.math.Matrix4
import com.traffic.escape.compat.model.ExitSide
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

internal object DustEffectTiming {
    const val LIFETIME_SECONDS = 0.62f

    fun progress(age: Float): Float = (age / LIFETIME_SECONDS).coerceIn(0f, 1f)

    fun alpha(age: Float): Float = (1f - progress(age)) * DUST_PUFF_ALPHA

    fun sizeScale(age: Float): Float = DUST_PUFF_START_SCALE +
        progress(age) * (DUST_PUFF_END_SCALE - DUST_PUFF_START_SCALE)

    private const val DUST_PUFF_ALPHA = 0.5f
    private const val DUST_PUFF_START_SCALE = 0.5f
    private const val DUST_PUFF_END_SCALE = 1.15f
}

internal open class VehicleOwnedEffect {
    var active = false
    var vehicleId = ""
}

internal object ExitEffectCleanup {
    fun clearVehicle(
        vehicleId: String,
        trailStates: MutableMap<String, *>,
        skids: Array<out VehicleOwnedEffect>,
        dustPuffs: Array<out VehicleOwnedEffect>
    ) {
        trailStates.remove(vehicleId)
        skids.forEach { effect ->
            if (effect.active && effect.vehicleId == vehicleId) effect.active = false
        }
        dustPuffs.forEach { effect ->
            if (effect.active && effect.vehicleId == vehicleId) effect.active = false
        }
    }
}

data class ExitMotion(
    val vehicleId: String,
    val vehicle: Vehicle,
    var pose: DrivePose
)

class VisualEffectsRenderer(
    private val batch: SpriteBatch,
    private val textures: Map<String, Texture>
) {
    var projection: Matrix4 = Matrix4()
    var uiProjection: Matrix4 = Matrix4()
    private val motionEffects = Array(MAX_MOTION_EFFECTS) { MotionEffect() }
    private val skidEffects = Array(MAX_SKID_EFFECTS) { SkidEffect() }
    private val dustPuffs = Array(MAX_DUST_PUFFS) { DustPuff() }
    private val victoryTimeline = VictoryEffectTimeline()
    private val exitTrailStates = mutableMapOf<String, ExitTrailState>()
    private val activeVehicleIds = HashSet<String>()
    private var screenWidth = 0f
    private var screenHeight = 0f
    private var boardSize = 0f
    private var cellSize = 0f
    private var elapsed = 0f

    fun resize(layout: GameLayout) {
        screenWidth = layout.screenWidth
        screenHeight = layout.screenHeight
        boardSize = min(layout.boardWidth, layout.boardHeight)
        cellSize = layout.cellSize
    }

    @Suppress("UNUSED_PARAMETER")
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
    }

    fun update(delta: Float, driveMotions: List<ExitMotion>, exitComplete: Boolean) {
        require(delta >= 0f)
        elapsed += delta
        activeVehicleIds.clear()
        driveMotions.forEach { motion ->
            activeVehicleIds += motion.vehicleId
        }
        motionEffects.forEach { effect ->
            if (effect.active) {
                effect.elapsed += delta
                if (!MovementEffectTiming.isActive(effect.elapsed)) effect.active = false
            }
        }
        skidEffects.forEach { effect ->
            if (effect.active) {
                if (effect.vehicleId !in activeVehicleIds) {
                    effect.active = false
                } else {
                    effect.elapsed += delta
                    if (effect.elapsed >= SKID_LIFETIME) effect.active = false
                }
            }
        }
        dustPuffs.forEach { puff ->
            if (puff.active) {
                puff.age += delta
                if (puff.age >= DustEffectTiming.LIFETIME_SECONDS) puff.active = false
            }
        }
        exitTrailStates.keys.retainAll(activeVehicleIds)
        driveMotions.forEach { motion ->
            val trailState = exitTrailStates[motion.vehicleId]
            if (trailState == null) {
                exitTrailStates[motion.vehicleId] = ExitTrailState(motion.pose)
            } else {
                val previous = trailState.pose
                trailState.distanceSincePuff += kotlin.math.hypot(
                    motion.pose.x - previous.x,
                    motion.pose.y - previous.y
                )
                trailState.turnAccumulator += abs(
                    shortestAngleDelta(previous.rotationDegrees, motion.pose.rotationDegrees)
                )
                val puffSpacing = (cellSize * DUST_PUFF_SPACING_CELLS).coerceAtLeast(1f)
                while (trailState.distanceSincePuff >= puffSpacing) {
                    emitDustPuff(motion, cellSize)
                    trailState.distanceSincePuff -= puffSpacing
                }
                trailState.skidCooldown = (trailState.skidCooldown - delta).coerceAtLeast(0f)
                if (trailState.turnAccumulator >= SKID_TURN_THRESHOLD &&
                    trailState.skidCooldown <= 0f
                ) {
                    startSkid(
                        motion.vehicleId,
                        previous.x,
                        previous.y,
                        motion.pose.rotationDegrees
                    )
                    trailState.turnAccumulator = 0f
                    trailState.skidCooldown = SKID_COOLDOWN
                }
                trailState.pose = motion.pose
            }
        }
        victoryTimeline.advance(delta, exitComplete)
    }

    @Suppress("UNUSED_PARAMETER")
    fun draw(
        layout: GameLayout,
        driveMotions: List<ExitMotion>
    ) {
        batch.projectionMatrix = projection
        batch.begin()
        drawSkids()
        drawDustPuffs()
        drawMovementEffects()
        batch.setColor(1f, 1f, 1f, 1f)
        batch.end()
    }

    fun drawVictoryCelebration(ui: GameUiLayout) {
        if (!victoryTimeline.isActive) return
        batch.projectionMatrix = uiProjection
        batch.begin()
        drawVictory(ui)
        batch.setColor(1f, 1f, 1f, 1f)
        batch.end()
    }

    fun reset() {
        motionEffects.forEach { it.active = false }
        skidEffects.forEach { it.active = false }
        dustPuffs.forEach { it.active = false }
        exitTrailStates.clear()
        activeVehicleIds.clear()
        victoryTimeline.reset()
    }

    fun clearExitVehicle(vehicleId: String) {
        ExitEffectCleanup.clearVehicle(vehicleId, exitTrailStates, skidEffects, dustPuffs)
        activeVehicleIds.remove(vehicleId)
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
            drawCentered(
                texture(DUST_PATH),
                rearX - effect.directionX * effect.cellSize * DUST_OFFSET_CELLS,
                rearY - effect.directionY * effect.cellSize * DUST_OFFSET_CELLS,
                effect.cellSize * DUST_PUFF_SIZE_CELLS,
                effect.cellSize * DUST_PUFF_SIZE_CELLS * DUST_ASPECT_RATIO,
                0f,
                DUST_ALPHA * fade
            )
        }
    }

    private fun emitDustPuff(motion: ExitMotion, cell: Float) {
        var target = dustPuffs[0]
        for (puff in dustPuffs) {
            if (!puff.active) {
                target = puff
                break
            }
            if (puff.age > target.age) target = puff
        }
        val headingRadians = Math.toRadians((motion.pose.rotationDegrees + 90f).toDouble())
        val directionX = cos(headingRadians).toFloat()
        val directionY = sin(headingRadians).toFloat()
        val rearOffset = motion.vehicle.length * cell * TRAIL_REAR_OFFSET
        target.active = true
        target.vehicleId = motion.vehicleId
        target.age = 0f
        target.x = motion.pose.x - directionX * (rearOffset + cell * DUST_OFFSET_CELLS)
        target.y = motion.pose.y - directionY * (rearOffset + cell * DUST_OFFSET_CELLS)
        target.driftX = -directionX * cell * DUST_DRIFT_CELLS
        target.driftY = cell * DUST_DRIFT_CELLS
        target.size = cell * DUST_PUFF_SIZE_CELLS
    }

    private fun drawDustPuffs() {
        val dust = texture(DUST_PATH)
        dustPuffs.forEach { puff ->
            if (!puff.active) return@forEach
            val progress = DustEffectTiming.progress(puff.age)
            val centerX = puff.x + puff.driftX * progress
            val centerY = puff.y + puff.driftY * progress
            val size = puff.size * DustEffectTiming.sizeScale(puff.age)
            drawCentered(
                dust,
                centerX,
                centerY,
                size,
                size * DUST_ASPECT_RATIO,
                0f,
                DustEffectTiming.alpha(puff.age)
            )
        }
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

    private fun startSkid(vehicleId: String, x: Float, y: Float, rotation: Float) {
        var target = skidEffects[0]
        for (effect in skidEffects) {
            if (!effect.active) {
                target = effect
                break
            }
            if (effect.elapsed > target.elapsed) target = effect
        }
        target.active = true
        target.vehicleId = vehicleId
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
    }

    private class SkidEffect : VehicleOwnedEffect() {
        var elapsed = 0f
        var x = 0f
        var y = 0f
        var rotation = 0f
    }

    private class DustPuff : VehicleOwnedEffect() {
        var age = 0f
        var x = 0f
        var y = 0f
        var driftX = 0f
        var driftY = 0f
        var size = 0f
    }

    private data class ExitTrailState(
        var pose: DrivePose,
        var turnAccumulator: Float = 0f,
        var skidCooldown: Float = 0f,
        var distanceSincePuff: Float = 0f
    )

    private companion object {
        const val MAX_MOTION_EFFECTS = 8
        const val MAX_SKID_EFFECTS = 8
        const val MAX_DUST_PUFFS = 20
        const val DISTANCE_EPSILON = 0.0001f
        const val SKID_LIFETIME = 0.42f
        const val SKID_COOLDOWN = 0.14f
        const val SKID_TURN_THRESHOLD = 12f
        const val TRAIL_REAR_OFFSET = 0.48f
        const val DUST_OFFSET_CELLS = 0.42f
        const val DUST_PUFF_SPACING_CELLS = 0.42f
        const val DUST_PUFF_SIZE_CELLS = 0.86f
        const val DUST_DRIFT_CELLS = 0.12f
        const val DUST_ASPECT_RATIO = 0.72f
        const val DUST_ALPHA = 0.48f
        const val SKID_SIZE_CELLS = 0.8f
        const val SKID_ALPHA = 0.42f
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
        const val SKID_PATH = "effects/motion/tire-skids/tire-skid-curve-01.png"
        const val DUST_PATH = "effects/particles/dust/dust-cloud-small.png"
        const val CONFETTI_PATH = "effects/celebration/confetti-burst.png"
        const val RIBBON_PATH = "effects/particles/confetti/curved-ribbon-particles.png"
        const val STAR_CLUSTER_PATH = "effects/particles/stars/golden-star-cluster.png"
        const val STAR_TRAIL_PATH = "effects/celebration/golden-star-trail.png"
        const val GOLD_BURST_PATH = "effects/celebration/golden-celebration-burst.png"
    }
}
