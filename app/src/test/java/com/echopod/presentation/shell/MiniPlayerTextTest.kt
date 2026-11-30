package com.echopod.presentation.shell

import org.junit.Assert.assertEquals
import org.junit.Test

class MiniPlayerTextTest {

    @Test
    fun formatSpeed_trimsTrailingZeros() {
        assertEquals("1", formatSpeed(1.0f))
        assertEquals("1.2", formatSpeed(1.2f))
        assertEquals("1.25", formatSpeed(1.25f))
        assertEquals("0.75", formatSpeed(0.75f))
        assertEquals("2", formatSpeed(2.0f))
    }
}
