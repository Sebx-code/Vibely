package com.sebxcode.vibely.live

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LoginInputTest {
    @Test fun acceptsCopiedEmailWithoutSendingSurroundingWhitespace() {
        assertEquals("user@example.com", normalizedLoginEmail("  user@example.com\n"))
        assertTrue(loginCanSubmit(" user@example.com ", "123456", false))
    }
    @Test fun blocksIncompleteOrBusySubmission() {
        assertFalse(loginCanSubmit("user", "123456", false))
        assertFalse(loginCanSubmit("user@example.com", "12345", false))
        assertFalse(loginCanSubmit("user@example.com", "123456", true))
    }
}
