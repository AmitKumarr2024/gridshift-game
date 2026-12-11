package com.traffic.escape.compat

import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.ui.UiAssetCatalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GameUiLayoutTest {
    @Test
    fun `UI artwork preserves aspect and stays within portrait and landscape screens`() {
        listOf(400f to 800f, 800f to 400f).forEach { (width, height) ->
            listOf(6, 12).forEach { boardSize ->
                listOf(1f, 2.5f).forEach { density ->
                    val screen = GameLayout.create(width, height, BoardSize(boardSize, boardSize))
                    val ui = GameUiLayout.create(screen, density)
                    val restartSprite = UiAssetCatalog.sprite("restart-button")
                    val panelSprite = UiAssetCatalog.sprite("level-complete-panel")
                    val badgeSprite = UiAssetCatalog.sprite("victory-badge")

                    assertEquals(
                        restartSprite.width.toFloat() / restartSprite.height,
                        ui.restartButton.width / ui.restartButton.height,
                        0.0001f
                    )
                    assertEquals(
                        panelSprite.width.toFloat() / panelSprite.height,
                        ui.completionPanel.width / ui.completionPanel.height,
                        0.0001f
                    )
                    assertEquals(
                        badgeSprite.width.toFloat() / badgeSprite.height,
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
