package com.sebxcode.vibely.server.controller

import kotlin.test.*
import com.sebxcode.vibely.server.config.RequestWindow

class RequestLimitsTest {
    @Test fun windowExpiresAndPeersHaveSeparateBudgets() {
        var time = 0L
        val window = RequestWindow(1) { time }
        assertTrue(window.accept("one"))
        assertFalse(window.accept("one"))
        assertTrue(window.accept("two"))
        time += 60_000_000_000L
        assertTrue(window.accept("one"))
    }
}
