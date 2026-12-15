package com.traffic.escape.compat

import com.traffic.escape.compat.screens.needsViewportRefresh
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameScreenViewportTest {
    @Test
    fun `viewport refresh is requested when display orientation changes`() {
        assertTrue(needsViewportRefresh(720, 1555, 1555, 720))
    }

    @Test
    fun `viewport refresh is skipped when display dimensions are unchanged`() {
        assertFalse(needsViewportRefresh(720, 1555, 720, 1555))
    }
}
