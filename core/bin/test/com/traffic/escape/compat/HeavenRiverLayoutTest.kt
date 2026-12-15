package com.traffic.escape.compat

import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.ui.DecorationBounds
import com.traffic.escape.compat.ui.GameControlsLayout
import com.traffic.escape.compat.ui.GameHudLayout
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.HeavenRiverLayout
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import com.traffic.escape.compat.ui.WorldProjection
import kotlin.test.Test
import kotlin.test.assertTrue

class HeavenRiverLayoutTest {
    @Test
    fun `river bands stay visible outside the projected board and road network`() {
        listOf(720f to 1600f, 1600f to 720f).forEach { (width, height) ->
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
            val landscape = width > height
            val controls = GameControlsLayout.create(width, height)
            val hudBounds = GameHudLayout.create(layout, controls).reservedBounds

            if (!landscape) assertTrue(rivers.isNotEmpty(), "Expected a visible portrait river on ${width}x$height.")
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
                if (landscape) {
                    assertTrue(
                        river.bounds.bottom >= layout.gameplayBounds.bottom - 0.01f &&
                            river.bounds.top <= layout.gameplayBounds.top + 0.01f,
                        "Landscape rivers must stay in the shared gameplay bounds: ${river.bounds}."
                    )
                    assertTrue(
                        hudBounds.none { bounds ->
                            river.bounds.intersects(
                                DecorationBounds(bounds.left, bounds.bottom, bounds.right, bounds.top)
                            )
                        },
                        "Landscape rivers must not pass behind the HUD."
                    )
                    assertTrue(
                        !river.bounds.intersects(
                            DecorationBounds(
                                controls.undo.left,
                                controls.undo.bottom,
                                controls.undo.right,
                                controls.undo.top
                            )
                        ) &&
                            !river.bounds.intersects(
                                DecorationBounds(
                                    controls.hint.left,
                                    controls.hint.bottom,
                                    controls.hint.right,
                                    controls.hint.top
                                )
                            ),
                        "Landscape rivers must remain clear of bottom controls."
                    )
                }
            }
        }
    }
}
