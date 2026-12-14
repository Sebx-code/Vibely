package org.example.tinder.data

internal actual fun io.ktor.client.HttpClientConfig<*>.configureLocalRouting() = Unit
actual fun platformApiUrl(): String = System.getenv("TINDER_API_URL") ?: "http://127.0.0.1:8082"

actual fun platformAuthEmulatorUrl(): String? = System.getenv("TINDER_AUTH_EMULATOR_URL")
