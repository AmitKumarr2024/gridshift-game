package com.traffic.escape.compat

import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.ui.GameControlsLayout
import com.traffic.escape.compat.ui.GameHudLayout
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.ui.UiBounds
import com.traffic.escape.compat.ui.UiAssetCatalog
import com.traffic.escape.compat.ui.formatHintBadgeCount
import com.traffic.escape.compat.ui.fitHudTextScale
import com.traffic.escape.compat.screens.HintBudget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameUiLayoutTest {
    @Test
    fun `hint budget runs out and refills when the level restarts`() {
        val budget = HintBudget()

        assertEquals(3, budget.remaining)
        assertTrue(budget.consume())
        assertTrue(budget.consume())
        assertTrue(budget.consume())
        assertEquals(0, budget.remaining)
        assertFalse(budget.consume())

        budget.refill()

        assertEquals(3, budget.remaining)
    }

    @Test
    fun `hint badge count formats single double and capped values`() {
        assertEquals("3", formatHintBadgeCount(3))
        assertEquals("10", formatHintBadgeCount(10))
        assertEquals("99", formatHintBadgeCount(99))
        assertEquals("99+", formatHintBadgeCount(100))
    }

    @Test
    fun `parking board stays clear of HUD and action hit regions across aspect ratios`() {
        listOf(
            320f to 720f,
            360f to 640f,
            390f to 844f,
            411f to 915f,
            720f to 320f,
            800f to 400f,
            1280f to 480f,
            1600f to 720f
        ).forEach { (width, height) ->
            listOf(BoardSize(12, 12), BoardSize(12, 8)).forEach { boardSize ->
                val screen = GameLayout.create(width, height, boardSize)
                val controls = GameControlsLayout.create(width, height)
                val hud = GameHudLayout.create(screen, controls)
                val board = UiBounds(screen.boardLeft, screen.boardBottom, screen.boardWidth, screen.boardHeight)

                assertTrue(hud.topBar.width >= width * 0.93f)
                assertFalse(overlaps(board, hud.topBar), "Board overlaps the unified HUD at ${width}x$height.")
                hud.reservedBounds.forEach { reserved ->
                    assertFalse(overlaps(board, reserved), "Board overlaps $reserved at ${width}x$height.")
                }
                assertTrue(board.left >= 0f && board.right <= width)
                assertTrue(board.bottom >= 0f && board.top <= height)
                assertTrue(controls.pause.width >= 44f && controls.pause.height >= 44f)
                assertTrue(controls.restart.width >= 44f && controls.restart.height >= 44f)
                assertTrue(controls.undo.width >= 44f && controls.undo.height >= 44f)
                assertTrue(controls.hint.width >= 44f && controls.hint.height >= 44f)
            }
        }
    }

    @Test
    fun `gameplay HUD fits responsive screens with only move level and car cards`() {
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
            val statusCards = listOf(hud.movePanel, hud.levelPanel, hud.carsPanel)

            assertEquals(controls.pause.left, hud.topBar.left)
            assertEquals(controls.restart.right, hud.topBar.right)
            assertEquals(controls.pause.bottom, hud.topBar.bottom)
            assertEquals(controls.pause.height, hud.topBar.height)
            assertTrue(hud.topBar.contains(
                controls.pause.left + controls.pause.width / 2f,
                controls.pause.bottom + controls.pause.height / 2f
            ))
            assertTrue(hud.topBar.contains(
                controls.restart.left + controls.restart.width / 2f,
                controls.restart.bottom + controls.restart.height / 2f
            ))
            assertEquals(
                hud.statusPanel.width,
                statusCards.fold(0f) { width, bounds -> width + bounds.width },
                0.01f
            )
            assertEquals(3, statusCards.size)
            hud.reservedBounds.forEach { bounds ->
                assertTrue(bounds.left >= 0f && bounds.bottom >= 0f)
                assertTrue(bounds.right <= width && bounds.top <= height)
            }
            assertTrue(hud.statusPanel.left > controls.pause.right)
            assertTrue(hud.statusPanel.right < controls.restart.left)
            assertEquals(width / 2f, hud.statusPanel.left + hud.statusPanel.width / 2f, 0.01f)
            assertTrue(hud.levelPanel.width <= width * 0.30f + 0.01f)
            assertTrue(hud.levelPanel.height < controls.pause.height)
            assertEquals(
                controls.pause.bottom + controls.pause.height / 2f,
                hud.statusPanel.bottom + hud.statusPanel.height / 2f,
                0.01f
            )
            assertTrue(hud.levelText.width > 0f)
            assertEquals(hud.levelPanel, hud.levelText)
            assertEquals(hud.statusPanel.left, hud.movePanel.left, 0.01f)
            assertEquals(hud.movePanel.right, hud.levelPanel.left, 0.01f)
            assertEquals(hud.levelPanel.right, hud.carsPanel.left, 0.01f)
            assertEquals(hud.statusPanel.right, hud.carsPanel.right, 0.01f)
            assertTrue(statusCards.all {
                it.bottom == hud.statusPanel.bottom && it.height == hud.statusPanel.height
            })
            if (width > height) {
                assertTrue(hud.movePanel.width >= 48f)
            }
            assertTrue(hud.statusPanel.bottom > controls.pause.bottom)
            assertTrue(hud.statusPanel.top < controls.pause.top)
            val expectedStatusHeight = if (width > height) {
                minOf(40f, height * 0.08f, controls.pause.height * 0.7f)
            } else {
                minOf(56f, height * 0.08f, controls.pause.height * 0.92f)
            }
            assertEquals(expectedStatusHeight, hud.statusPanel.height, 0.01f)
            val separatePanels = listOf(
                hud.statusPanel,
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
                com.traffic.escape.compat.ui.GameControl.Undo,
                controls.activeControlAt(
                    controls.undo.left + controls.undo.width / 2f,
                    controls.undo.bottom + controls.undo.height / 2f
                )
            )
            listOf(0f, 0.5f, 1f).forEach { x ->
                listOf(0f, 0.5f, 1f).forEach { y ->
                    assertEquals(
                        com.traffic.escape.compat.ui.GameControl.Undo,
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
    fun `landscape level moves and cars text stay inside their panels`() {
        listOf(1600f to 720f, 1280f to 720f, 800f to 400f).forEach { (width, height) ->
            val screen = GameLayout.create(width, height)
            val controls = GameControlsLayout.create(width, height)
            val hud = GameHudLayout.create(screen, controls)

            assertEquals(hud.levelPanel, hud.levelText)
            assertTrue(hud.levelText.bottom >= hud.levelPanel.bottom)
            assertTrue(hud.levelText.top <= hud.levelPanel.top)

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
                    val hintMessageSprite = UiAssetCatalog.sprite("gameplay-hint-message-panel")

                    assertEquals(
                        restartSprite.width.toFloat() / restartSprite.height,
                        ui.restartButton.width / ui.restartButton.height,
                        0.0001f
                    )
                    assertEquals(3f, hintMessageSprite.width.toFloat() / hintMessageSprite.height, 0.0001f)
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

    private fun overlaps(first: UiBounds, second: UiBounds): Boolean =
        first.left < second.right &&
            first.right > second.left &&
            first.bottom < second.top &&
            first.top > second.bottom
}
