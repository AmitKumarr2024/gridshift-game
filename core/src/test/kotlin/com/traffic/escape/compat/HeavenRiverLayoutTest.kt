package com.traffic.escape.compat

import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.ui.DecorationBounds
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.HeavenRiverPath
import com.traffic.escape.compat.ui.HeavenRiverLayout
import com.traffic.escape.compat.ui.RiverFlowGeometry
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import com.traffic.escape.compat.ui.WorldProjection
import com.traffic.escape.compat.ui.WorldPoint
import kotlin.test.Test
import kotlin.test.assertTrue

class HeavenRiverLayoutTest {
    @Test
    fun `flow samples bend with the river centerline instead of a straight chord`() {
        val river = HeavenRiverPath(
            listOf(
                WorldPoint(0f, 0f),
                WorldPoint(1f, 2f),
                WorldPoint(2f, 0f)
            ),
            width = 1f,
            flowsLeft = false
        )
        val startY = RiverFlowGeometry.yAt(river, 0.25f)
        val middleY = RiverFlowGeometry.yAt(river, 0.5f)
        val endY = RiverFlowGeometry.yAt(river, 0.75f)

        assertTrue(
            middleY > (startY + endY) / 2f + 0.5f,
            "The intermediate flow sample should follow the bend, not the endpoint chord."
        )
    }

    @Test
    fun `river flow centerlines follow the background artwork curves`() {
        val width = 360f
        val height = 800f
        val rivers = HeavenRiverLayout.create(
            GameLayout.create(width, height, BoardSize(8, 12))
        )
        val topRiver = rivers.single { !it.flowsLeft }
        val bottomRiver = rivers.single { it.flowsLeft }

        assertTrue(
            topRiver.points[6].y > topRiver.points[12].y + height * 0.01f,
            "The upper river should dip toward the center of the painted artwork."
        )
        assertTrue(
            bottomRiver.points[6].y > bottomRiver.points[12].y + height * 0.01f,
            "The lower river should rise toward the center of the painted artwork."
        )
    }

    @Test
    fun `river bands stay visible outside the projected board and road network`() {
        listOf(360f to 800f, 720f to 1600f).forEach { (width, height) ->
            val layout = GameLayout.create(width, height, BoardSize(8, 12))
            val projection = WorldProjection.fit(
                WorldProjection.sceneBounds(layout),
                WorldProjection.safeViewport(width, height)
            )
            val rivers = HeavenRiverLayout.create(layout, projection)
            val roadBounds = RoadEnvironmentLayout.perimeterRoadSurfaceBounds(layout)
                .map(projection::project)
            val boardBounds = projection.project(
                DecorationBounds(layout.boardLeft, layout.boardBottom, layout.boardRight, layout.boardTop)
            )

            assertTrue(rivers.isNotEmpty(), "Expected a visible portrait river on ${width}x$height.")
            rivers.forEach { river ->
                assertTrue(river.points.size >= 8)
                assertTrue(river.width > 0f)
                assertTrue(
                    river.bounds.left >= 0f && river.bounds.bottom >= 0f &&
                        river.bounds.right <= width && river.bounds.top <= height,
                    "River must stay on-screen: ${river.bounds}."
                )
                assertTrue(
                    roadBounds.none(river.bounds::intersects),
                    "River must remain clear of the road network: ${river.bounds}."
                )
                assertTrue(
                    !boardBounds.intersects(river.bounds),
                    "River must remain clear of the parking board: ${river.bounds}."
                )
                assertTrue(
                    river.bounds.bottom >= layout.gameplayBounds.bottom - 0.01f &&
                        river.bounds.top <= layout.gameplayBounds.top + 0.01f,
                    "Portrait rivers must stay in the shared gameplay bounds: ${river.bounds}."
                )
            }
        }
    }
}
