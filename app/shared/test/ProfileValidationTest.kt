package com.sebxcode.vibely

import com.sebxcode.vibely.ui.*
import kotlin.test.*

class ProfileValidationTest {
    @Test fun ageGateChecksBothBirthdaysAndInvalidDates() {
        val today=epochDays(2026,11,28)
        assertTrue(isEligibleBirthDate("1990-11-29",today))
        assertFalse(isEligibleBirthDate("1990-11-28",today))
        assertFalse(isEligibleBirthDate("1989-11-28",today))
        assertTrue(isEligibleBirthDate("2008-11-28",today))
        assertFalse(isEligibleBirthDate("2008-11-29",today))
        assertFalse(isEligibleBirthDate("2008-02-30",today))
        assertFalse(isEligibleBirthDate("2007-02-29",today))
        assertFalse(isEligibleBirthDate("2028-01-01",today))
        assertFalse(isEligibleBirthDate("garbage",today))
        assertFalse(isEligibleBirthDate("2008-13-01",today))
        assertFalse(isEligibleBirthDate("2008-02-29",epochDays(2026,2,28)))
        assertTrue(isEligibleBirthDate("2008-02-29",epochDays(2026,3,1)))
    }
}
