package pos

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import pos.data.Store
import pos.ui.App

fun main() {
    // أي استثناء مش متوقع: يتكتب في لوج الخطأ ويتعرض في الديالوج المشترك — مفيش إرسال لأي حتة
    Thread.setDefaultUncaughtExceptionHandler { _, e ->
        try { pos.ui.ErrorBus.show("حصلت مشكلة غير متوقعة", "CRASH", t = e) } catch (_: Throwable) {}
    }
    val wake = mutableStateOf(0)
    if (!SingleInstance.acquire { wake.value++ }) return
    // أول تشغيل بعد التسمية: نشيل ملفات النسخة القديمة Casherk ونسيب بيانات المحل زي ما هي
    pos.data.OldInstall.cleanupOnce()
    // الترخيص: بنقرا الملف المحلي قبل ما الشاشة تفتح (الشبكة بتتأجل للخلفية)
    pos.licence.Licence.load()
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
    // نسخة المعاينة: بيانات تجربة جاهزة أول ما تفتح (مش للاستخدام في المحل)
    remember { if (pos.BuildFlags.PREVIEW) pos.Preview.seed(store); 0 }
    var askClose by remember { mutableStateOf(false) }
    Window(
        // الخروج ممنوع وفيه وردية مفتوحة لموظف: لازم عدّ الدرج وقفل الوردية الأول (المدير مش بيتقفل عليه)
        onCloseRequest = { if (store.hasOpenEmployeeShift()) askClose = true else { store.attAutoOutCurrent(); exitApplication() } },
        title = if (pos.BuildFlags.PREVIEW) "${AppInfo.NAME} — نسخة معاينة (مش للاستخدام في المحل)" else "${AppInfo.NAME} — ${AppInfo.SUB}",
        icon = androidx.compose.ui.res.painterResource(if (pos.ui.ThemeState.dark) "brand/ody_mark_dark.png" else "brand/ody_mark.png"),
        state = rememberWindowState(width = startSize().first, height = startSize().second)
    ) {
        LaunchedEffect(wake.value) {
            if (wake.value > 0) {
                window.isMinimized = false
                window.toFront()
                window.requestFocus()
            }
        }
        if (askClose) androidx.compose.material3.AlertDialog(
            onDismissRequest = { askClose = false },
            containerColor = pos.ui.Pal.white, titleContentColor = pos.ui.Pal.ink, textContentColor = pos.ui.Pal.ink,
            confirmButton = { pos.ui.TextButton(onClick = { askClose = false }) { androidx.compose.material3.Text("تمام، هرجع أقفل الوردية", color = pos.ui.Pal.accent, fontSize = pos.ui.fs(19), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontFamily = pos.ui.Body) } },
            title = { androidx.compose.material3.Text("فيه وردية مفتوحة لموظف", fontSize = pos.ui.fs(21), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontFamily = pos.ui.Head) },
            text = { androidx.compose.material3.Text("مينفعش تقفل البرنامج دلوقتي. سجّل دخول واقفل الوردية بعد عدّ الدرج، وبعدها اقفل عادي.", fontSize = pos.ui.fs(17), fontFamily = pos.ui.Body) }
        )
        App(store)
    }
}
