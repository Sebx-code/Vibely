package org.example.tinder

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.example.tinder.resources.Res
import org.example.tinder.resources.app_icon

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "Tinder", icon = painterResource(Res.drawable.app_icon), state = rememberWindowState(width = 1280.dp, height = 900.dp)) {
        App()
    }
}
