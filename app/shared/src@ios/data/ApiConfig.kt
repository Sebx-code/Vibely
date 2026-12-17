package com.sebxcode.vibely.data
actual fun platformApiUrl(): String = "http://localhost:8082"

actual fun platformAuthEmulatorUrl(): String? = null

internal actual fun io.ktor.client.HttpClientConfig<*>.configureLocalRouting() = Unit
