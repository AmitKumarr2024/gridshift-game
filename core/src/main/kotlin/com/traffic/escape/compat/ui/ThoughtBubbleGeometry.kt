package com.traffic.escape.compat.ui

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal data class ThoughtBubbleDot(
    val x: Float,
    val y: Float,
    val radius: Float
)

internal data class ThoughtBubbleShape(
    val left: Float,
    val bottom: Float,
    val width: Float,
    val height: Float,
    val outlineThickness: Float,
    val dots: List<ThoughtBubbleDot>,
    val margin: Float
)

internal object ThoughtBubbleGeometry {
    const val ASPECT_RATIO = 1.43f
    private const val OUTLINE_SEGMENTS = 96
    private const val LOBE_COUNT = 8f
    private const val LOBE_AMPLITUDE = 0.1f
    private const val PADDING_Y_RATIO = 0.14f
    private const val SCREEN_WIDTH_RATIO = 0.68f
    private const val SCREEN_HEIGHT_RATIO = 0.24f
    private const val SCREEN_MARGIN_RATIO = 0.04f
    private const val TAIL_GAP_CELL_RATIO = 0.82f
    private const val TAIL_ORIGIN_X_RATIO = 0.3f
    private const val BUBBLE_CENTER_OFFSET_RATIO = 0.28f
    private const val DOT_GAP_CELL_RATIO = 0.06f
    private const val DOT_START_RADIUS_RATIO = 0.045f
    private const val DOT_MIDDLE_RADIUS_RATIO = 0.031f
    private const val DOT_END_RADIUS_RATIO = 0.021f
    private const val DOT_HEAD_GAP_RATIO = 1.4f
    private const val STROKE_CELL_RATIO = 0.06f
    private const val DOT_STROKE_RATIO = 0.72f
    private const val MAX_DOT_STROKE_RADIUS_RATIO = 0.55f

    val normalizedOutline: FloatArray = FloatArray(OUTLINE_SEGMENTS * 2).also { vertices ->
        val maxRadius = 1f + LOBE_AMPLITUDE
        for (index in 0 until OUTLINE_SEGMENTS) {
            val angle = 2f * PI.toFloat() * index / OUTLINE_SEGMENTS
            val radius = (1f + LOBE_AMPLITUDE * cos(LOBE_COUNT * angle)) / maxRadius
            vertices[index * 2] = 0.5f + 0.5f * cos(angle) * radius
            vertices[index * 2 + 1] = 0.5f + 0.5f * sin(angle) * radius
        }
    }

    fun maxWidth(screenWidth: Float, screenHeight: Float): Float =
        min(screenWidth * SCREEN_WIDTH_RATIO, screenHeight * SCREEN_HEIGHT_RATIO * ASPECT_RATIO)
            .coerceAtLeast(1f)

    fun dotInnerRadius(radius: Float, outlineThickness: Float): Float {
        require(radius > 0f && outlineThickness >= 0f)
        val strokeWidth = min(outlineThickness * DOT_STROKE_RATIO, radius * MAX_DOT_STROKE_RADIUS_RATIO)
        return radius - strokeWidth
    }

    fun layout(
        headX: Float,
        headTop: Float,
        measuredTextWidth: Float,
        measuredTextHeight: Float,
        lineCount: Int,
        lineHeight: Float,
        cellSize: Float,
        screenWidth: Float,
        screenHeight: Float,
        protectedBounds: List<UiBounds> = emptyList()
    ): ThoughtBubbleShape {
        require(measuredTextWidth >= 0f && measuredTextHeight >= 0f)
        require(lineCount > 0 && lineHeight > 0f)
        require(cellSize > 0f && screenWidth > 0f && screenHeight > 0f)

        val paddingX = cellSize * 0.22f
        val paddingY = cellSize * PADDING_Y_RATIO
        val textHeight = max(measuredTextHeight, lineCount * lineHeight * 0.72f)
        val requestedWidth = max(
            measuredTextWidth + paddingX * 2f,
            (textHeight + paddingY * 2f) * ASPECT_RATIO
        )
        val width = requestedWidth.coerceAtMost(maxWidth(screenWidth, screenHeight))
        val height = width / ASPECT_RATIO
        val margin = min(screenWidth * SCREEN_MARGIN_RATIO, cellSize * 0.18f)
        val outlineThickness = min(
            cellSize * STROKE_CELL_RATIO,
            min(width, height) * 0.045f
        ).coerceAtLeast(1f)
        val tailRadius = min(width * DOT_START_RADIUS_RATIO, cellSize * 0.12f)
        val tailGap = max(cellSize * TAIL_GAP_CELL_RATIO, tailRadius * 7f)
        val leftLimit = (screenWidth - width - margin).coerceAtLeast(margin)
        val preferredLeft = headX + width * BUBBLE_CENTER_OFFSET_RATIO - width / 2f
        val aboveBottom = headTop + tailGap
        val belowBottom = headTop - tailGap - height
        val bottomLimit = (screenHeight - margin - height).coerceAtLeast(margin)
        val leftOptions = listOf(
            preferredLeft.coerceIn(margin, leftLimit),
            margin,
            leftLimit
        ).distinct()
        val verticalOptions = mutableListOf<Pair<Float, Boolean>>()
        if (aboveBottom in margin..bottomLimit) verticalOptions += aboveBottom to true
        if (belowBottom in margin..bottomLimit) verticalOptions += belowBottom to false
        if (verticalOptions.isEmpty()) {
            verticalOptions += aboveBottom.coerceIn(margin, bottomLimit) to true
        }

        var left = leftOptions.first()
        var bottom = verticalOptions.first().first
        var aboveWalker = verticalOptions.first().second
        var fewestOverlaps = Int.MAX_VALUE
        var shortestDistance = Float.POSITIVE_INFINITY
        for (candidateLeft in leftOptions) {
            for ((candidateBottom, candidateAboveWalker) in verticalOptions) {
                val right = candidateLeft + width
                val top = candidateBottom + height
                val overlaps = protectedBounds.count { bounds ->
                    candidateLeft < bounds.right && right > bounds.left &&
                        candidateBottom < bounds.top && top > bounds.bottom
                }
                val targetBottom = if (candidateAboveWalker) aboveBottom else belowBottom
                val distance = kotlin.math.abs(candidateLeft - preferredLeft) +
                    kotlin.math.abs(candidateBottom - targetBottom)
                if (overlaps < fewestOverlaps ||
                    (overlaps == fewestOverlaps && distance < shortestDistance)
                ) {
                    left = candidateLeft
                    bottom = candidateBottom
                    aboveWalker = candidateAboveWalker
                    fewestOverlaps = overlaps
                    shortestDistance = distance
                }
            }
        }

        val dotRadii = listOf(
            tailRadius,
            min(width * DOT_MIDDLE_RADIUS_RATIO, cellSize * 0.085f),
            min(width * DOT_END_RADIUS_RATIO, cellSize * 0.06f)
        )
        val firstRadius = dotRadii.first()
        val outsideGap = max(1f, cellSize * DOT_GAP_CELL_RATIO)
        val originX = left + width * TAIL_ORIGIN_X_RATIO
        val originY = if (aboveWalker) {
            bottom - firstRadius - outsideGap
        } else {
            bottom + height + firstRadius + outsideGap
        }
        val headTargetY = if (aboveWalker) {
            headTop + dotRadii.last() * DOT_HEAD_GAP_RATIO
        } else {
            headTop - dotRadii.last() * DOT_HEAD_GAP_RATIO
        }
        val progress = floatArrayOf(0.24f, 0.56f, 0.84f)
        val dots = dotRadii.mapIndexed { index, radius ->
            val amount = progress[index]
            ThoughtBubbleDot(
                x = originX + (headX - originX) * amount,
                y = originY + (headTargetY - originY) * amount,
                radius = radius
            )
        }

        return ThoughtBubbleShape(
            left = left,
            bottom = bottom,
            width = width,
            height = height,
            outlineThickness = outlineThickness,
            dots = dots,
            margin = margin
        )
    }
}
