package com.traffic.escape.compat

import com.traffic.escape.compat.ui.ThoughtBubbleGeometry
import com.traffic.escape.compat.ui.UiBounds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ThoughtBubbleGeometryTest {
    @Test
    fun `bubble scales to measured text and line count without changing silhouette ratio`() {
        val short = bubble(textWidth = 30f, textHeight = 18f, lineCount = 1)
        val wider = bubble(textWidth = 132f, textHeight = 18f, lineCount = 1)
        val multiline = bubble(textWidth = 30f, textHeight = 36f, lineCount = 2)

        assertTrue(wider.width > short.width)
        assertTrue(multiline.height > short.height)
        listOf(short, wider, multiline).forEach { shape ->
            assertEquals(ThoughtBubbleGeometry.ASPECT_RATIO, shape.width / shape.height, 0.001f)
            assertEquals(3, shape.dots.size)
            assertTrue(shape.dots[0].radius > shape.dots[1].radius)
            assertTrue(shape.dots[1].radius > shape.dots[2].radius)
            val innerRadii = shape.dots.map {
                ThoughtBubbleGeometry.dotInnerRadius(it.radius, shape.outlineThickness)
            }
            assertTrue(innerRadii.all { it > 0f })
            assertTrue(innerRadii.zipWithNext().all { (larger, smaller) -> larger > smaller })
        }
    }

    @Test
    fun `cloud outline remains normalized and bubble stays within horizontal screen margins`() {
        val outline = ThoughtBubbleGeometry.normalizedOutline
        assertEquals(192, outline.size)
        assertTrue(outline.all { it in 0f..1f })

        val shape = ThoughtBubbleGeometry.layout(
            headX = 4f,
            headTop = 320f,
            measuredTextWidth = 80f,
            measuredTextHeight = 20f,
            lineCount = 1,
            lineHeight = 24f,
            cellSize = 48f,
            screenWidth = 400f,
            screenHeight = 800f
        )

        assertTrue(shape.left >= shape.margin)
        assertTrue(shape.left + shape.width <= 400f - shape.margin)
        assertTrue(shape.dots.last().y > 320f)
    }

    @Test
    fun `bubble chooses a placement outside reserved HUD bounds when possible`() {
        val headX = 200f
        val headTop = 300f
        val textWidth = 80f
        val textHeight = 20f
        val lineCount = 1
        val lineHeight = 24f
        val cellSize = 48f
        val screenWidth = 400f
        val screenHeight = 800f
        val original = ThoughtBubbleGeometry.layout(
            headX,
            headTop,
            textWidth,
            textHeight,
            lineCount,
            lineHeight,
            cellSize,
            screenWidth,
            screenHeight
        )
        val hud = UiBounds(original.left, original.bottom, original.width, original.height)
        val guarded = ThoughtBubbleGeometry.layout(
            headX,
            headTop,
            textWidth,
            textHeight,
            lineCount,
            lineHeight,
            cellSize,
            screenWidth,
            screenHeight,
            protectedBounds = listOf(hud)
        )

        assertTrue(
            guarded.left + guarded.width <= hud.left || guarded.left >= hud.right ||
                guarded.bottom + guarded.height <= hud.bottom || guarded.bottom >= hud.top
        )
    }

    @Test
    fun `bubble dimensions remain screen bounded in portrait and landscape`() {
        listOf(1600f to 720f, 720f to 1600f).forEach { (width, height) ->
            val shape = ThoughtBubbleGeometry.layout(
                headX = width * 0.5f,
                headTop = height * 0.42f,
                measuredTextWidth = width * 0.5f,
                measuredTextHeight = 42f,
                lineCount = 2,
                lineHeight = 24f,
                cellSize = minOf(width, height) * 0.08f,
                screenWidth = width,
                screenHeight = height
            )

            assertTrue(shape.width <= ThoughtBubbleGeometry.maxWidth(width, height) + 0.01f)
            assertTrue(shape.left >= shape.margin)
            assertTrue(shape.left + shape.width <= width - shape.margin + 0.01f)
            assertTrue(shape.bottom >= shape.margin)
            assertTrue(shape.bottom + shape.height <= height - shape.margin + 0.01f)
            assertEquals(3, shape.dots.size)
        }
    }

    private fun bubble(textWidth: Float, textHeight: Float, lineCount: Int) =
        ThoughtBubbleGeometry.layout(
            headX = 200f,
            headTop = 250f,
            measuredTextWidth = textWidth,
            measuredTextHeight = textHeight,
            lineCount = lineCount,
            lineHeight = 22f,
            cellSize = 48f,
            screenWidth = 400f,
            screenHeight = 800f
        )
}
