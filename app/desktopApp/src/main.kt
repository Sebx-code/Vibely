package com.sebxcode.vibely

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import com.sebxcode.vibely.resources.Res
import com.sebxcode.vibely.resources.app_icon

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "Vibely", icon = painterResource(Res.drawable.app_icon), state = rememberWindowState(width = 1280.dp, height = 900.dp)) {
        App()
    }
}
