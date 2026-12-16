package com.traffic.escape.compat.screens

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BlockedExitFailureCounterTest {
    @Test
    fun `failure is triggered on the third blocked exit and resets for retry`() {
        val counter = BlockedExitFailureCounter()

        assertFalse(counter.recordBlockedExit())
        assertFalse(counter.recordBlockedExit())
        assertTrue(counter.recordBlockedExit())

        counter.reset()

        assertFalse(counter.recordBlockedExit())
    }
}
