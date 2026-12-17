package com.sebxcode.vibely.data

import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttpConfig
import java.io.IOException
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

// scripts/android-local.sh forwards Ktor and Supabase through adb reverse.
actual fun platformApiUrl(): String = "http://127.0.0.1:8082"

actual fun platformAuthEmulatorUrl(): String? = null

// The emulator's Wi-Fi proxy cannot reach services exposed via adb reverse.
internal actual fun HttpClientConfig<*>.configureLocalRouting() {
    engine {
        (this as? OkHttpConfig)?.config {
            proxySelector(VibelyProxySelector(ProxySelector.getDefault()))
        }
    }
}

internal class VibelyProxySelector(private val system: ProxySelector?) : ProxySelector() {
    override fun select(uri: URI): List<Proxy> {
        if (uri.host == "127.0.0.1" && (uri.port == 8082 || uri.port == 54321)) {
            return listOf(Proxy.NO_PROXY)
        }
        return system?.select(uri) ?: listOf(Proxy.NO_PROXY)
    }

    override fun connectFailed(uri: URI, address: SocketAddress, failure: IOException) {
        system?.connectFailed(uri, address, failure)
    }
}
