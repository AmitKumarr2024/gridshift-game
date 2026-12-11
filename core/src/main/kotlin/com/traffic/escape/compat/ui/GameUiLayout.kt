package com.traffic.escape.compat.ui

import kotlin.math.max
import kotlin.math.min

data class UiBounds(
    val left: Float,
    val bottom: Float,
    val width: Float,
    val height: Float
) {
    val right: Float
        get() = left + width

    val top: Float
        get() = bottom + height

    fun contains(x: Float, y: Float): Boolean =
        x in left..right && y in bottom..top
}

data class GameUiLayout(
    val restartButton: UiBounds,
    val completionPanel: UiBounds,
    val victoryBadge: UiBounds,
    val completionActions: List<UiBounds>,
    val moveTextCenterX: Float,
    val moveTextBaselineY: Float,
    val moveTextMaxWidth: Float
) {
    fun containsCompletionAction(x: Float, y: Float): Boolean =
        completionActions.any { it.contains(x, y) }

    companion object {
        fun create(screen: GameLayout, density: Float): GameUiLayout {
            require(density > 0f) { "Screen density must be positive." }
            val restartSprite = UiAssetCatalog.sprite("restart-button")
            val restartScale = min(
                1f / density,
                min(
                    screen.restartWidth * 0.3f / restartSprite.width,
                    screen.restartHeight * 0.82f / restartSprite.height
                )
            )
            val restartWidth = restartSprite.width * restartScale
            val restartHeight = restartSprite.height * restartScale
            val restartBounds = UiBounds(
                left = screen.restartLeft + 8f,
                bottom = screen.restartBottom + (screen.restartHeight - restartHeight) / 2f,
                width = restartWidth,
                height = restartHeight
            )

            val panelSprite = UiAssetCatalog.sprite("level-complete-panel")
            val panelScale = min(
                1f / density,
                min(
                    screen.screenWidth * 0.86f / panelSprite.width,
                    screen.screenHeight * 0.58f / panelSprite.height
                )
            )
            val panelWidth = panelSprite.width * panelScale
            val panelHeight = panelSprite.height * panelScale
            val panel = UiBounds(
                left = (screen.screenWidth - panelWidth) / 2f,
                bottom = screen.screenHeight * 0.4f - panelHeight / 2f,
                width = panelWidth,
                height = panelHeight
            )

            val badgeSprite = UiAssetCatalog.sprite("victory-badge")
            val badgeScale = min(
                1f / density,
                min(
                    panel.width * 0.26f / badgeSprite.width,
                    panel.height * 0.24f / badgeSprite.height
                )
            )
            val badgeWidth = badgeSprite.width * badgeScale
            val badgeHeight = badgeSprite.height * badgeScale
            val badge = UiBounds(
                left = (screen.screenWidth - badgeWidth) / 2f,
                bottom = panel.top + max(4f, screen.cellSize * 0.08f),
                width = badgeWidth,
                height = badgeHeight
            )

            fun panelAction(x: Float, y: Float, width: Float, height: Float) = UiBounds(
                left = panel.left + panel.width * x,
                bottom = panel.bottom + panel.height * y,
                width = panel.width * width,
                height = panel.height * height
            )

            return GameUiLayout(
                restartButton = restartBounds,
                completionPanel = panel,
                victoryBadge = badge,
                completionActions = listOf(
                    panelAction(0.07f, 0.055f, 0.23f, 0.19f),
                    panelAction(0.34f, 0.055f, 0.22f, 0.19f),
                    panelAction(0.59f, 0.055f, 0.34f, 0.19f)
                ),
                moveTextCenterX = panel.left + panel.width * 0.68f,
                moveTextBaselineY = panel.bottom + panel.height * 0.35f,
                moveTextMaxWidth = panel.width * 0.4f
            )
        }
    }
}
