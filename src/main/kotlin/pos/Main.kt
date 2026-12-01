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

/** مقاس الشباك أول مرة: 1360×900 بس مش أكبر من الشاشة المتاحة (من غير شريط المهام والعنوان) عشان مفيش حاجة تتقص */
private fun startSize(): Pair<androidx.compose.ui.unit.Dp, androidx.compose.ui.unit.Dp> {
    return try {
        val tk = java.awt.Toolkit.getDefaultToolkit()
        val sc = tk.screenSize
        val ins = tk.getScreenInsets(java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration)
        val w = (sc.width - ins.left - ins.right).coerceIn(900, 1360)
        val h = (sc.height - ins.top - ins.bottom - 36).coerceIn(600, 900)
        w.dp to h.dp
    } catch (_: Throwable) { 1280.dp to 720.dp }
}

private fun run(wake: MutableState<Int>) = application {
    val store = remember { Store().also { it.backup.startAuto() } }
    Window(
        onCloseRequest = ::exitApplication,
        title = "${AppInfo.NAME} — ${AppInfo.SUB}",
        state = rememberWindowState(width = startSize().first, height = startSize().second)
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
