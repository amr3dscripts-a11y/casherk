package pos

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import pos.data.Store
import pos.ui.App

fun main() {
    val wake = mutableStateOf(0)
    if (!SingleInstance.acquire { wake.value++ }) return
    run(wake)
}

private fun run(wake: MutableState<Int>) = application {
    val store = remember { Store().also { it.backup.startAuto() } }
    Window(
        onCloseRequest = ::exitApplication,
        title = "${AppInfo.NAME} — ${AppInfo.SUB}",
        state = rememberWindowState(width = 1360.dp, height = 900.dp)
    ) {
        LaunchedEffect(wake.value) {
            if (wake.value > 0) {
                window.isMinimized = false
                window.toFront()
                window.requestFocus()
            }
        }
        App(store)
    }
}
