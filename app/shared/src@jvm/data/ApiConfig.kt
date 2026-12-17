package com.sebxcode.vibely.data

internal actual fun io.ktor.client.HttpClientConfig<*>.configureLocalRouting() = Unit
actual fun platformApiUrl(): String = System.getenv("VIBELY_API_URL") ?: "http://127.0.0.1:8082"

actual fun platformAuthEmulatorUrl(): String? = System.getenv("VIBELY_AUTH_EMULATOR_URL")
