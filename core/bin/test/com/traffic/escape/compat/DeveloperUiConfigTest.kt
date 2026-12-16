package com.traffic.escape.compat

import com.traffic.escape.compat.dev.DeveloperTextAlignment
import com.traffic.escape.compat.dev.DeveloperUiConfigParser
import com.traffic.escape.compat.ui.UiBounds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DeveloperUiConfigTest {
    @Test
    fun parsesScreenLayoutAndStyleValues() {
        val config = DeveloperUiConfigParser.parse(
            """
            {
              "screens": {
                "home": {
                  "buttons": { "offsetX": 12, "offsetY": -8, "widthScale": 1.2, "heightScale": 0.9 },
                  "panels": { "offsetY": 6, "widthScale": 1.1 },
                  "fontScale": 1.25,
                  "textAlignment": "left",
                  "backgroundColor": "#AABBCC",
                  "buttonColor": "123456",
                  "panelColor": "DDEEFF",
                  "borderRadiusScale": 1.5,
                  "spacingScale": 1.2
                }
              }
            }
            """.trimIndent()
        )

        val home = requireNotNull(config.screen("home"))
        assertEquals(12f, home.buttons.offsetX)
        assertEquals(1.2f, home.buttons.widthScale)
        assertEquals(6f, home.panels.offsetY)
        assertEquals(1.25f, home.fontScale)
        assertEquals(DeveloperTextAlignment.LEFT, home.textAlignment)
        assertEquals("AABBCC", home.backgroundColor)
        assertEquals("123456", home.buttonColor)
        assertEquals("DDEEFF", home.panelColor)
        assertEquals(1.5f, home.borderRadiusScale)
        assertEquals(1.2f, home.spacingScale)

        val bounds = home.buttons.apply(UiBounds(10f, 20f, 100f, 50f))
        assertEquals(12f, bounds.left, 0.0001f)
        assertEquals(14.5f, bounds.bottom, 0.0001f)
        assertEquals(120f, bounds.width, 0.0001f)
        assertEquals(45f, bounds.height, 0.0001f)
    }

    @Test
    fun invalidFieldsFallBackWithoutRejectingOtherScreenValues() {
        val config = DeveloperUiConfigParser.parse(
            """
            {
              "screens": {
                "home": {
                  "buttons": { "offsetX": 999, "widthScale": 0.1 },
                  "fontScale": 5,
                  "textAlignment": "diagonal",
                  "buttonColor": "not-a-color",
                  "spacingScale": 1.5
                },
                "Invalid Screen Name": { "fontScale": 1.5 }
              }
            }
            """.trimIndent()
        )

        val home = requireNotNull(config.screen("home"))
        assertEquals(0f, home.buttons.offsetX)
        assertEquals(1f, home.buttons.widthScale)
        assertEquals(1f, home.fontScale)
        assertEquals(DeveloperTextAlignment.CENTER, home.textAlignment)
        assertNull(home.buttonColor)
        assertEquals(1.5f, home.spacingScale)
        assertNull(config.screen("Invalid Screen Name"))
    }
}
