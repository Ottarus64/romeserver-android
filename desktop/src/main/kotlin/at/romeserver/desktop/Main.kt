package at.romeserver.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "Romeserver") {
        androidx.compose.material.Text("Romeserver")
    }
}
