package com.sebxcode.vibely.server.utils

import com.google.cloud.Timestamp
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

object TimestampUtil {
    private val isoFormatter = DateTimeFormatter.ISO_INSTANT

    fun toIsoString(timestamp: Timestamp?): String? {
        if (timestamp == null) return null
        val instant = Instant.ofEpochSecond(timestamp.seconds, timestamp.nanos.toLong())
        return isoFormatter.format(instant)
    }

    fun toIsoStringNonNull(timestamp: Timestamp?): String {
        return toIsoString(timestamp) ?: Instant.now().atOffset(ZoneOffset.UTC).format(isoFormatter)
    }
}
