package org.example.tinder

import org.example.tinder.ui.*
import kotlin.test.*

class ProfileValidationTest {
    @Test fun adultGateChecksExactBirthdayAndInvalidDates() {
        val today=epochDays(2026,11,28)
        assertTrue(isAdultBirthDate("2008-11-28",today))
        assertFalse(isAdultBirthDate("2008-11-29",today))
        assertFalse(isAdultBirthDate("2008-02-30",today))
        assertFalse(isAdultBirthDate("2007-02-29",today))
        assertFalse(isAdultBirthDate("2028-01-01",today))
        assertFalse(isAdultBirthDate("garbage",today))
        assertFalse(isAdultBirthDate("2008-13-01",today))
        assertFalse(isAdultBirthDate("2008-02-29",epochDays(2026,2,28)))
        assertTrue(isAdultBirthDate("2008-02-29",epochDays(2026,3,1)))
    }
}
