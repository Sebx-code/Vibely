package com.sebxcode.vibely.data

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun rememberDevicePreferences(): DevicePreferences {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        val prefs = context.getSharedPreferences("vibely.display",Context.MODE_PRIVATE)
        object : DevicePreferences {
            override fun get(key: String) = if (prefs.contains(key)) prefs.getBoolean(key,false) else null
            override fun set(key: String, value: Boolean?) {
                val changes = prefs.edit()
                if (value == null) changes.remove(key) else changes.putBoolean(key,value)
                changes.apply()
            }
        }
    }
}
