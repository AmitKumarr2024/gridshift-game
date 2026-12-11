package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.math.Matrix4
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class TrafficPose(
    var x: Float = 0f,
    var y: Float = 0f,
    var rotationDegrees: Float = 0f
)

private data class TrafficPathPoint(val x: Float, val y: Float)

class TrafficLoopPath private constructor(
    private val points: Array<TrafficPathPoint>,
    private val distances: FloatArray,
    val length: Float,
    val laneOffset: Float,
    val roadBounds: RoadLoopBounds,
    val laneBounds: DecorationBounds
) {
    fun poseAt(distance: Float, result: TrafficPose) {
        val target = distance % length
        var segment = points.lastIndex
        for (index in 0 until points.lastIndex) {
            if (target < distances[index + 1]) {
                segment = index
                break
            }
        }
        val next = if (segment == points.lastIndex) 0 else segment + 1
        val segmentStart = distances[segment]
        val segmentLength = if (next == 0) length - segmentStart else distances[next] - segmentStart
        val progress = if (segmentLength > 0f) (target - segmentStart) / segmentLength else 0f
        val start = points[segment]
        val end = points[next]
        val dx = end.x - start.x
        val dy = end.y - start.y
        result.x = start.x + dx * progress
        result.y = start.y + dy * progress
        result.rotationDegrees = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() - 90f
    }

    companion object {
        private const val ARC_SAMPLES = 12

        fun create(layout: GameLayout): TrafficLoopPath {
            val road = RoadEnvironmentLayout.loopBounds(layout)
            val horizontalRoad = RoadTileCatalog.definition("roads/straight/road-horizontal.png")
            val verticalRoad = RoadTileCatalog.definition("roads/straight/road-vertical.png")
            val crossSection = min(horizontalRoad.height, verticalRoad.width) * road.tileScale
            val laneOffset = crossSection * 0.18f
            val left = road.left + laneOffset
            val right = road.right - laneOffset
            val bottom = road.bottom + laneOffset
            val top = road.top - laneOffset
            val radiusX = (road.cornerRadiusX - laneOffset).coerceIn(1f, (right - left) / 2f)
            val radiusY = (road.cornerRadiusY - laneOffset).coerceIn(1f, (top - bottom) / 2f)
            val path = mutableListOf<TrafficPathPoint>()
            fun add(x: Float, y: Float) {
                val previous = path.lastOrNull()
                if (previous == null || previous.x != x || previous.y != y) {
                    path += TrafficPathPoint(x, y)
                }
            }
            fun arc(centerX: Float, centerY: Float, start: Float, end: Float) {
                for (step in 1..ARC_SAMPLES) {
                    val angle = start + (end - start) * step / ARC_SAMPLES
                    add(
                        centerX + radiusX * cos(angle),
                        centerY + radiusY * sin(angle)
                    )
                }
            }

            add(left + radiusX, top)
            add(right - radiusX, top)
            arc(right - radiusX, top - radiusY, Math.PI.toFloat() / 2f, 0f)
            add(right, bottom + radiusY)
            arc(right - radiusX, bottom + radiusY, 0f, -Math.PI.toFloat() / 2f)
            add(left + radiusX, bottom)
            arc(left + radiusX, bottom + radiusY, -Math.PI.toFloat() / 2f, -Math.PI.toFloat())
            add(left, top - radiusY)
            arc(left + radiusX, top - radiusY, Math.PI.toFloat(), Math.PI.toFloat() / 2f)

            require(path.size >= 8) { "Traffic loop path must have at least eight points." }
            val points = path.toTypedArray()
            val distances = FloatArray(points.size)
            var totalLength = 0f
            for (index in 1 until points.size) {
                totalLength += distance(points[index - 1], points[index])
                distances[index] = totalLength
            }
            totalLength += distance(points.last(), points.first())
            require(totalLength > 0f) { "Traffic loop path must have a positive length." }
            return TrafficLoopPath(
                points = points,
                distances = distances,
                length = totalLength,
                laneOffset = laneOffset,
                roadBounds = road,
                laneBounds = DecorationBounds(left, bottom, right, top)
            )
        }

        private fun distance(first: TrafficPathPoint, second: TrafficPathPoint) =
            kotlin.math.hypot(second.x - first.x, second.y - first.y)
    }
}

class AmbientTrafficController {
    private var path: TrafficLoopPath? = null
    private val poses = Array(TRAFFIC_CAR_COUNT) { TrafficPose() }
    private val distances = FloatArray(TRAFFIC_CAR_COUNT)

    var isPaused: Boolean = false
        private set
    var carLength: Float = 0f
        private set
    var carWidth: Float = 0f
        private set

    val loopPath: TrafficLoopPath
        get() = path ?: error("Traffic controller must be resized before use.")

    fun resize(layout: GameLayout) {
        val loop = TrafficLoopPath.create(layout)
        path = loop
        val straight = RoadTileCatalog.definition("roads/straight/road-horizontal.png")
        val maxLength = min(
            straight.width * loop.roadBounds.tileScale * 0.46f,
            min(loop.roadBounds.cornerRadiusX, loop.roadBounds.cornerRadiusY) * 1.08f
        )
        carLength = max(1f, maxLength)
        carWidth = carLength * 0.62f
        distances[0] = 0f
        distances[1] = loop.length / 2f
        loop.poseAt(distances[0], poses[0])
        loop.poseAt(distances[1], poses[1])
    }

    fun setPaused(paused: Boolean) {
        isPaused = paused
    }

    fun update(delta: Float) {
        require(delta >= 0f)
        if (isPaused) return
        val loop = path ?: return
        for (index in poses.indices) {
            distances[index] = (distances[index] + max(10f, carLength * 1.8f) * delta) % loop.length
            loop.poseAt(distances[index], poses[index])
        }
    }

    fun pose(index: Int): TrafficPose = poses[index]

    fun pathDistanceBetweenCars(): Float {
        val loop = loopPath
        val forward = kotlin.math.abs(distances[0] - distances[1])
        return min(forward, loop.length - forward)
    }

    fun requiredClearance(): Float = carLength + carWidth

    private companion object {
        const val TRAFFIC_CAR_COUNT = 2
    }
}

class AmbientTrafficRenderer(
    private val batch: SpriteBatch,
    private val carTextures: Map<String, Texture>
) {
    var projection: Matrix4 = Matrix4()
    private val controller = AmbientTrafficController()
    private val carPaths = arrayOf("sedan/red-sedan.png", "sedan/blue-sedan.png")

    fun resize(layout: GameLayout) {
        controller.resize(layout)
    }

    fun update(delta: Float, paused: Boolean) {
        controller.setPaused(paused)
        controller.update(delta)
    }

    fun draw(visible: Boolean = true) {
        if (!visible) return
        batch.projectionMatrix = projection
        batch.setColor(1f, 1f, 1f, 1f)
        batch.begin()
        carPaths.forEachIndexed { index, path ->
            val texture = carTextures[path]
                ?: error("No loaded car texture is mapped to ambient traffic sprite '$path'.")
            val pose = controller.pose(index)
            val width = controller.carWidth
            val height = controller.carLength
            batch.draw(
                texture,
                pose.x - width / 2f,
                pose.y - height / 2f,
                width / 2f,
                height / 2f,
                width,
                height,
                1f,
                1f,
                pose.rotationDegrees,
                0,
                0,
                texture.width,
                texture.height,
                false,
                false
            )
        }
        batch.setColor(1f, 1f, 1f, 1f)
        batch.end()
    }
}
