package com.sebxcode.vibely.data

import androidx.compose.runtime.Composable
import platform.Foundation.NSUserDefaults

@Composable
internal actual fun rememberDevicePreferences(): DevicePreferences = ApplePreferences

private object ApplePreferences : DevicePreferences {
    private val defaults = NSUserDefaults.standardUserDefaults
    override fun get(key: String): Boolean? {
        val name = "vibely.display.$key"
        return if (defaults.objectForKey(name) == null) null else defaults.boolForKey(name)
    }
    override fun set(key: String, value: Boolean?) {
        val name = "vibely.display.$key"
        if (value == null) defaults.removeObjectForKey(name) else defaults.setBool(value,forKey = name)
    }
}
