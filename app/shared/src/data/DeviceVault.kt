package com.sebxcode.vibely.data

import androidx.compose.runtime.Composable

/** Only for short, private values. Null deletes. Storage failure must never fall back to plaintext. */
interface DeviceVault {
    fun read(key: String): String?
    fun write(key: String, value: String?)
}

@Composable
internal expect fun rememberDeviceVault(): DeviceVault?

internal const val SESSION_KEY = "vibely.session.v1"
