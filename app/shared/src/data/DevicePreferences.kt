package com.sebxcode.vibely.data

import androidx.compose.runtime.*

/** Only display and bandwidth choices. Never put account data or tokens here. */
interface DevicePreferences {
    fun get(key: String): Boolean?
    fun set(key: String, value: Boolean?)
}

internal object MemoryPreferences : DevicePreferences {
    override fun get(key: String): Boolean? = null
    override fun set(key: String, value: Boolean?) = Unit
}

@Composable
internal expect fun rememberDevicePreferences(): DevicePreferences

internal class DisplayChoices(private val store: DevicePreferences) {
    var dark by mutableStateOf(store.get("dark"))
        private set
    var english by mutableStateOf(store.get("english"))
        private set

    fun cycleTheme() {
        dark = when (dark) { null -> false; false -> true; true -> null }
        store.set("dark",dark)
    }

    fun switchLanguage(currentEnglish: Boolean) {
        english = !currentEnglish
        store.set("english",english)
    }
}
