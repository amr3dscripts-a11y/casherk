package pos

import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import pos.data.Store
import pos.ui.App

fun main() = application {
    val store = remember { Store().also { it.backup.startAuto() } }
    Window(
        onCloseRequest = ::exitApplication,
        title = "${AppInfo.NAME} — ${AppInfo.SUB}",
        state = rememberWindowState(width = 1360.dp, height = 900.dp)
    ) {
        App(store)
    }
}
