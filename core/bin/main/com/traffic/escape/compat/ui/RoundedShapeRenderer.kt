package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.glutils.ShapeRenderer

internal data class RoundedRingTriangle(
    val first: WorldPoint,
    val second: WorldPoint,
    val third: WorldPoint
)

internal fun roundedRectRingTriangles(
    bounds: DecorationBounds,
    thickness: Float,
    requestedOuterRadius: Float,
    cornerSegments: Int = 12
): List<RoundedRingTriangle> {
    require(thickness > 0f) { "Ring thickness must be positive." }
    require(cornerSegments > 0) { "Rounded corners need at least one segment." }
    val innerBounds = DecorationBounds(
        bounds.left + thickness,
        bounds.bottom + thickness,
        bounds.right - thickness,
        bounds.top - thickness
    )
    require(innerBounds.width > 0f && innerBounds.height > 0f) {
        "Ring thickness must leave a positive inner rectangle."
    }

    val outerRadius = requestedOuterRadius.coerceIn(
        0f,
        minOf(bounds.width, bounds.height) / 2f
    )
    val innerRadius = (outerRadius - thickness).coerceIn(
        0f,
        minOf(innerBounds.width, innerBounds.height) / 2f
    )
    val outer = roundedRectPerimeter(bounds, outerRadius, cornerSegments)
    val inner = roundedRectPerimeter(innerBounds, innerRadius, cornerSegments)
    return outer.indices.flatMap { index ->
        val next = (index + 1) % outer.size
        listOf(
            RoundedRingTriangle(outer[index], outer[next], inner[next]),
            RoundedRingTriangle(outer[index], inner[next], inner[index])
        )
    }
}

private fun roundedRectPerimeter(
    bounds: DecorationBounds,
    radius: Float,
    segmentsPerCorner: Int
): List<WorldPoint> {
    val corners = listOf(
        Triple(bounds.left + radius, bounds.bottom + radius, 180.0),
        Triple(bounds.right - radius, bounds.bottom + radius, 270.0),
        Triple(bounds.right - radius, bounds.top - radius, 0.0),
        Triple(bounds.left + radius, bounds.top - radius, 90.0)
    )
    return corners.flatMap { (centerX, centerY, startDegrees) ->
        (0 until segmentsPerCorner).map { step ->
            val angle = Math.toRadians(startDegrees + step * 90.0 / segmentsPerCorner)
            WorldPoint(
                centerX + radius * kotlin.math.cos(angle).toFloat(),
                centerY + radius * kotlin.math.sin(angle).toFloat()
            )
        }
    }
}

internal fun ShapeRenderer.roundedRect(
    left: Float,
    bottom: Float,
    width: Float,
    height: Float,
    requestedRadius: Float
) {
    val radius = requestedRadius.coerceAtLeast(0f).coerceAtMost(minOf(width, height) / 2f)
    if (radius <= 0f) {
        rect(left, bottom, width, height)
        return
    }

    rect(left + radius, bottom, width - radius * 2f, height)
    rect(left, bottom + radius, width, height - radius * 2f)
    circle(left + radius, bottom + radius, radius, ROUNDED_RECT_SEGMENTS)
    circle(left + width - radius, bottom + radius, radius, ROUNDED_RECT_SEGMENTS)
    circle(left + width - radius, bottom + height - radius, radius, ROUNDED_RECT_SEGMENTS)
    circle(left + radius, bottom + height - radius, radius, ROUNDED_RECT_SEGMENTS)
}

private const val ROUNDED_RECT_SEGMENTS = 32
