package com.sebxcode.vibely.data

import androidx.compose.runtime.Composable

// The non-mobile test host must not write credentials to the developer’s machine.
@Composable
internal actual fun rememberDeviceVault(): DeviceVault? = null
