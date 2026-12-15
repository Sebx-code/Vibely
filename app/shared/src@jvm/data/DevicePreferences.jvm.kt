package org.example.tinder.data

import androidx.compose.runtime.Composable

@Composable
internal actual fun rememberDevicePreferences(): DevicePreferences = MemoryPreferences
