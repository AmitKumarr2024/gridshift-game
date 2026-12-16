package com.traffic.escape.compat

import com.traffic.escape.compat.ui.UiBounds
import com.traffic.escape.compat.ui.UiButtonPressState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UiButtonPressStateTest {
    @Test
    fun `button activates only when the original pointer releases inside its target`() {
        val state = UiButtonPressState()
        val bounds = UiBounds(10f, 20f, 44f, 44f)

        assertTrue(state.press(0, bounds, 20f, 30f))
        assertTrue(state.isPressed(bounds))
        assertTrue(state.drag(0, 60f, 30f))
        assertFalse(state.isPressed(bounds))
        assertNull(state.release(0, 60f, 30f))

        assertTrue(state.press(0, bounds, 20f, 30f))
        assertTrue(state.drag(0, 60f, 30f))
        assertTrue(state.drag(0, 20f, 30f))
        assertEquals(bounds, state.release(0, 20f, 30f))
        assertFalse(state.isPressed(bounds))
    }

    @Test
    fun `button ignores another pointer and does not replace an active press`() {
        val state = UiButtonPressState()
        val bounds = UiBounds(10f, 20f, 44f, 44f)

        assertTrue(state.press(0, bounds, 20f, 30f))
        assertFalse(state.press(1, bounds, 20f, 30f))
        assertFalse(state.drag(1, 20f, 30f))
        assertNull(state.release(1, 20f, 30f))
        assertTrue(state.isPressed(bounds))
        assertEquals(bounds, state.release(0, 20f, 30f))
    }
}
