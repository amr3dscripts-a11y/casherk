package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * شاشة الخطأ المشتركة: خطأ واحد بيتبني هنا وبس، فكل البرنامج بيوري نفس الشكل ونفس الكلام.
 * مفيش أي إرسال لأي حتة — التفاصيل بتتكتب في ملف على الجهاز ومسار الملف بيظهر للمحل يبعته بنفسه.
 */
data class AppError(
    val message: String,
    val code: String,
    val technical: String,
    val time: String,
    val version: String,
    val logPath: String,
    val retry: (() -> Unit)? = null
)

object ErrorBus {
    var current by mutableStateOf<AppError?>(null)
        private set

    /** آخر خطأ اتسجل — بنمنع تكرار نفس الخطأ مليون مرة ورا بعضه */
    private var lastKey = ""
    private var lastAt = 0L

    fun show(message: String, code: String, detail: String = "", t: Throwable? = null, retry: (() -> Unit)? = null) {
        val now = System.currentTimeMillis()
        val key = code + "|" + message
        if (key == lastKey && now - lastAt < 3000) return
        lastKey = key
        lastAt = now
        val tech = clean(detail.ifBlank { t?.let { it.message ?: it.javaClass.simpleName } ?: "" })
        val path = log(message, code, tech, t)
        current = AppError(
            message = message,
            code = code,
            technical = tech.ifBlank { "مفيش تفاصيل إضافية" },
            time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")),
            version = pos.AppInfo.VERSION_LABEL,
            logPath = path,
            retry = retry
        )
    }

    fun clear() { current = null }

    /** مسح أي مسار خاص من النص التقني قبل ما يظهر للمحل */
    private fun clean(s: String): String {
        var out = s
        val home = System.getProperty("user.home") ?: ""
        if (home.isNotBlank()) out = out.replace(home, "~")
        out = out.replace(Regex("""/[^\s()]*/"""), "…/")
        return out
    }

    /** اللوج الكامل: ملف واحد على الجهاز، بيتضاف عليه، ومفيش أي حاجة بتتبعت منه */
    private fun log(message: String, code: String, technical: String, t: Throwable?): String {
        return try {
            val dir = File(System.getProperty("user.home") ?: ".", "Odycash/logs")
            dir.mkdirs()
            val f = File(dir, "odys-errors.log")
            val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
            val sb = StringBuilder()
            sb.append("[").append(stamp).append("] ")
                .append(code).append(" | ").append(message).append(" | نسخة ").append(pos.AppInfo.VERSION_LABEL).append('\n')
            if (technical.isNotBlank()) sb.append("  رسالة: ").append(technical).append('\n')
            if (t != null) {
                val sw = java.io.StringWriter()
                t.printStackTrace(java.io.PrintWriter(sw))
                sb.append(sw.toString()).append('\n')
            }
            f.appendText(sb.toString())
            "Odycash\\logs\\" + f.name
        } catch (_: Throwable) { "Odycash\\logs" }
    }
}

@Composable
fun ErrorHost() {
    val err = ErrorBus.current ?: return
    ErrorDialogCard(err)
}

@Composable
private fun ErrorDialogCard(err: AppError) {
    var details by remember(err) { mutableStateOf(false) }
    val clip = LocalClipboardManager.current
    Dialog(
        onDismissRequest = { /* الديالوج مايتقفلش بالضغط بره: لازم قرار واضح */ },
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        val shape = RoundedCornerShape(dp(18))
        Column(
            Modifier.width(dp(560)).clip(shape).background(Pal.white)
                .border(androidx.compose.foundation.BorderStroke(dp(2f), Pal.red), shape)
                .padding(horizontal = dp(22), vertical = dp(18))
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.width(dp(8)).height(dp(34)).clip(RoundedCornerShape(dp(4))).background(Pal.red)
                )
                Spacer(Modifier.width(dp(12)))
                Text("حصلت مشكلة", color = Pal.ink, fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head)
            }
            Spacer(Modifier.height(dp(12)))
            Text(err.message, color = Pal.ink, fontSize = fs(20), fontFamily = Body)
            Spacer(Modifier.height(dp(16)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                // «حاول تاني» أساسي — أول حاجة تحت الإيد
                Box(
                    Modifier.weight(1f).height(dp(54)).clip(RoundedCornerShape(dp(13))).background(Pal.accent)
                        .clickable {
                            val r = err.retry
                            ErrorBus.clear()
                            try { r?.invoke() } catch (t: Throwable) {
                                ErrorBus.show("مقدرتش أكمّل العملية", "RETRY", t = t)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) { Text("حاول تاني", color = Pal.onPrimary, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body) }
                Box(
                    Modifier.weight(1f).height(dp(54)).clip(RoundedCornerShape(dp(13))).background(Pal.chipBg)
                        .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(13)))
                        .clickable {
                            clip.setText(AnnotatedString(
                                "الكود: " + err.code + "\nالوقت: " + err.time + "\nالنسخة: " + err.version +
                                    "\nالرسالة: " + err.message + "\nالتفاصيل: " + err.technical + "\nاللوج: " + err.logPath
                            ))
                        },
                    contentAlignment = Alignment.Center
                ) { Text("انسخ التفاصيل", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body) }
                Box(
                    Modifier.weight(1f).height(dp(54)).clip(RoundedCornerShape(dp(13))).background(Pal.chipBg)
                        .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(13)))
                        .clickable { ErrorBus.clear() },
                    contentAlignment = Alignment.Center
                ) { Text("اقفل", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body) }
            }
            Spacer(Modifier.height(dp(10)))
            Text(
                if (details) "اقفل التفاصيل ▲" else "تفاصيل ▼",
                color = Pal.ink2, fontSize = fs(16), fontFamily = Body,
                modifier = Modifier.clickable { details = !details }
            )
            if (details) {
                Spacer(Modifier.height(dp(8)))
                Column(
                    Modifier.fillMaxWidth().heightIn(max = dp(220)).clip(RoundedCornerShape(dp(12)))
                        .background(Pal.sand).padding(dp(12)).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(dp(6))
                ) {
                    DetailRow("كود الخطأ", err.code)
                    DetailRow("الوقت", err.time)
                    DetailRow("النسخة", err.version)
                    DetailRow("آخر رسالة تقنية", err.technical)
                    DetailRow("ملف اللوج", err.logPath)
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(label + ": ", color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.width(dp(130)))
        Text(value, color = Pal.ink, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f))
    }
}
