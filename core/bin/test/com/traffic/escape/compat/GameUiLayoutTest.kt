package com.traffic.escape.compat

import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.ui.GameControlsLayout
import com.traffic.escape.compat.ui.GameHudLayout
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.ui.UiAssetCatalog
import com.traffic.escape.compat.ui.fitHudTextScale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GameUiLayoutTest {
    @Test
    fun `gameplay HUD fits responsive screens with move and car cards`() {
        listOf(
            360f to 640f,
            393f to 852f,
            320f to 720f,
            411f to 914f,
            480f to 800f,
            720f / 1.75f to 1600f / 1.75f,
            1600f / 1.75f to 720f / 1.75f,
            800f to 400f,
            1024f to 600f,
            1280f to 720f,
            1600f to 720f,
            1920f to 1080f
        ).forEach { (width, height) ->
            val screen = GameLayout.create(width, height)
            val controls = GameControlsLayout.create(width, height)
            val hud = GameHudLayout.create(screen, controls)
            val statusCards = listOf(hud.movePanel, hud.carsPanel)

            hud.reservedBounds.forEach { bounds ->
                assertTrue(bounds.left >= 0f && bounds.bottom >= 0f)
                assertTrue(bounds.right <= width && bounds.top <= height)
            }
            assertTrue(hud.levelPanel.left > controls.pause.right)
            assertTrue(hud.levelPanel.right < controls.restart.left)
            assertEquals(width / 2f, hud.levelPanel.left + hud.levelPanel.width / 2f, 0.01f)
            assertTrue(hud.levelPanel.width <= width * 0.30f + 0.01f)
            assertTrue(hud.levelPanel.height < controls.pause.height)
            assertEquals(
                controls.pause.bottom + controls.pause.height / 2f,
                hud.levelPanel.bottom + hud.levelPanel.height / 2f,
                0.01f
            )
            assertTrue(hud.levelText.width > 0f)
            assertTrue(hud.levelText.left >= hud.levelPanel.left)
            assertTrue(hud.levelText.right < hud.livesPanel.left)
            assertTrue(hud.livesPanel.right <= hud.levelPanel.right)
            assertEquals(
                hud.levelPanel.bottom + hud.levelPanel.height / 2f,
                hud.livesPanel.bottom + hud.livesPanel.height / 2f,
                0.01f
            )
            if (width > height) {
                assertTrue(hud.movePanel.left > controls.pause.right)
                assertTrue(hud.carsPanel.right < controls.restart.left)
                assertTrue(hud.movePanel.right < hud.levelPanel.left)
                assertTrue(hud.carsPanel.left > hud.levelPanel.right)
                assertTrue(hud.movePanel.width >= 48f)
            } else {
                assertTrue(hud.movePanel.top < controls.pause.bottom)
                assertTrue(hud.carsPanel.top < controls.restart.bottom)
                assertEquals(controls.pause.left, hud.movePanel.left)
                assertEquals(controls.restart.right, hud.carsPanel.right)
                assertEquals(hud.movePanel.bottom, hud.carsPanel.bottom, 0.01f)
            }
            assertTrue(hud.livesPanel.width > 0f)
            assertTrue(hud.livesPanel.height >= minOf(15f, hud.levelPanel.height * 0.38f) - 0.01f)
            assertTrue(statusCards.all {
                it.height <= minOf(38f, screen.screenHeight * 0.09f) + 0.01f
            })
            if (width > height) {
                assertTrue(hud.carsPanel.width <= 112f + 0.01f)
            } else {
                assertTrue(hud.movePanel.width <= minOf(width * 0.22f, 88f) + 0.01f)
                assertTrue(hud.carsPanel.width <= minOf(width * 0.22f, 88f) + 0.01f)
            }
            val separatePanels = listOf(
                hud.levelPanel, hud.movePanel, hud.carsPanel,
                controls.pause, controls.restart, controls.undo, controls.hint
            )
            separatePanels.forEachIndexed { index, first ->
                separatePanels.drop(index + 1).forEach { second ->
                    assertTrue(
                        first.right <= second.left || first.left >= second.right ||
                            first.top <= second.bottom || first.bottom >= second.top,
                        "HUD panels must not overlap at ${width}x$height."
                    )
                }
            }
            assertTrue(
                hud.carsPanel.width >=
                    if (width > height) minOf(width * 0.08f, 112f) else width * 0.1f
            )
            if (width <= height) {
                assertTrue(statusCards.all { it.width >= width * 0.1f })
            }
            assertTrue(statusCards.all {
                if (width > height) it.bottom > controls.pause.bottom
                else it.top < controls.pause.bottom
            })
            assertTrue(statusCards.all { it.bottom > controls.undo.top })
            assertTrue(controls.undo.right < controls.hint.left)
            assertEquals(controls.undo.width, controls.hint.width, 0.01f)
            assertEquals(controls.undo.bottom, controls.hint.bottom, 0.01f)
            assertEquals(controls.undo.left, width - controls.hint.right, 0.01f)
            assertTrue(controls.undo.height >= 44f)
            val controlMargin = minOf(18f, width * 0.045f)
            val controlGap = minOf(14f, width * 0.04f)
            val availableActionWidth = if (width > height) {
                minOf(96f, (width - controlMargin * 2f - controlGap) / 2f)
            } else {
                (width - controlMargin * 2f - controlGap) / 2f
            }
            assertEquals(minOf(128f, availableActionWidth), controls.undo.width, 0.01f)
            assertEquals(controls.undo.width, controls.hint.width, 0.01f)
            listOf(controls.pause, controls.restart, controls.undo, controls.hint).forEach { bounds ->
                assertTrue(bounds.left >= 0f && bounds.bottom >= 0f)
                assertTrue(bounds.right <= width && bounds.top <= height)
                assertTrue(bounds.width >= 44f && bounds.height >= 44f)
            }
            assertEquals(
                com.traffic.escape.compat.ui.GameControl.Pause,
                controls.activeControlAt(
                    controls.pause.left + controls.pause.width / 2f,
                    controls.pause.bottom + controls.pause.height / 2f
                )
            )
            assertEquals(
                com.traffic.escape.compat.ui.GameControl.Restart,
                controls.activeControlAt(
                    controls.restart.left + controls.restart.width / 2f,
                    controls.restart.bottom + controls.restart.height / 2f
                )
            )
            assertEquals(
                com.traffic.escape.compat.ui.GameControl.Hint,
                controls.activeControlAt(
                    controls.hint.left + controls.hint.width / 2f,
                    controls.hint.bottom + controls.hint.height / 2f
                )
            )
            assertEquals(
                null,
                controls.activeControlAt(
                    controls.undo.left + controls.undo.width / 2f,
                    controls.undo.bottom + controls.undo.height / 2f
                )
            )
            listOf(0f, 0.5f, 1f).forEach { x ->
                listOf(0f, 0.5f, 1f).forEach { y ->
                    assertEquals(
                        null,
                        controls.activeControlAt(
                            controls.undo.left + controls.undo.width * x,
                            controls.undo.bottom + controls.undo.height * y
                        )
                    )
                }
            }
        }
    }

    @Test
    fun `landscape level lives moves and cars text stay inside their panels`() {
        listOf(1600f to 720f, 1280f to 720f, 800f to 400f).forEach { (width, height) ->
            val screen = GameLayout.create(width, height)
            val controls = GameControlsLayout.create(width, height)
            val hud = GameHudLayout.create(screen, controls)

            assertTrue(hud.levelText.left >= hud.levelPanel.left)
            assertTrue(hud.levelText.right <= hud.livesPanel.left)
            assertTrue(hud.livesPanel.right <= hud.levelPanel.right)
            assertTrue(hud.levelText.bottom >= hud.levelPanel.bottom)
            assertTrue(hud.levelText.top <= hud.levelPanel.top)
            assertTrue(hud.livesPanel.bottom >= hud.levelPanel.bottom)
            assertTrue(hud.livesPanel.top <= hud.levelPanel.top)

            listOf(
                hud.levelText.width * 0.95f to hud.levelText.height * 0.46f,
                hud.movePanel.width * 0.92f to hud.movePanel.height * 0.62f,
                hud.carsPanel.width * 0.92f to hud.carsPanel.height * 0.62f
            ).forEach { (maxTextWidth, maxTextHeight) ->
                listOf(28f to 20f, 84f to 30f, 136f to 32f).forEach { (measuredWidth, measuredHeight) ->
                    val scale = fitHudTextScale(
                        measuredWidth,
                        measuredHeight,
                        maxTextWidth,
                        maxTextHeight
                    )
                    assertTrue(measuredWidth * scale <= maxTextWidth + 0.01f)
                    assertTrue(measuredHeight * scale <= maxTextHeight + 0.01f)
                }
            }
        }
    }

    @Test
    fun `UI artwork preserves aspect and stays within portrait and landscape screens`() {
        listOf(400f to 800f, 800f to 400f).forEach { (width, height) ->
            listOf(BoardSize(6, 6), BoardSize(12, 12), BoardSize(12, 8)).forEach { board ->
                listOf(1f, 2.5f).forEach { density ->
                    val screen = GameLayout.create(width, height, board)
                    val ui = GameUiLayout.create(screen, density)
                    val restartSprite = UiAssetCatalog.sprite("restart-button")

                    assertEquals(
                        restartSprite.width.toFloat() / restartSprite.height,
                        ui.restartButton.width / ui.restartButton.height,
                        0.0001f
                    )
                    assertEquals(
                        430f / 488f,
                        ui.completionPanel.width / ui.completionPanel.height,
                        0.0001f
                    )
                    assertEquals(
                        225f / 230f,
                        ui.victoryBadge.width / ui.victoryBadge.height,
                        0.0001f
                    )
                    listOf(
                        ui.restartButton,
                        ui.completionPanel,
                        ui.victoryBadge
                    ).forEach { bounds ->
                        assertTrue(bounds.left >= 0f && bounds.bottom >= 0f)
                        assertTrue(bounds.right <= width && bounds.top <= height)
                    }
                    assertTrue(ui.victoryBadge.bottom >= ui.completionPanel.top)
                    assertTrue(ui.completionActions.all {
                        it.left >= ui.completionPanel.left &&
                            it.right <= ui.completionPanel.right &&
                            it.bottom >= ui.completionPanel.bottom &&
                            it.top <= ui.completionPanel.top
                    })
                    ui.completionActions.forEach { action ->
                        assertTrue(
                            ui.containsCompletionAction(
                                action.left + action.width / 2f,
                                action.bottom + action.height / 2f
                            )
                        )
                    }
                    assertTrue(!ui.containsCompletionAction(0f, 0f))
                }
            }
        }
    }
}
