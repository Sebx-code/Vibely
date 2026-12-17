package com.sebxcode.vibely.server.utils

import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter

object AgeUtil {
    private val formatter = DateTimeFormatter.ISO_LOCAL_DATE  // "YYYY-MM-DD"

    fun calculateAge(birthDate: String): Int {
        val dob = runCatching { LocalDate.parse(birthDate, formatter) }.getOrElse { throw IllegalArgumentException("Invalid birth date (YYYY-MM-DD)") }
        return Period.between(dob, LocalDate.now()).years
    }

    fun isAtLeast18(birthDate: String): Boolean = calculateAge(birthDate) >= 18
}
