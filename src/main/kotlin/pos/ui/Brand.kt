package pos.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import pos.AppInfo

/**
 * شعار البرنامج نفسه (OdyCash) — ملفات جوه البرنامج، مش من بيانات المحل،
 * فمابيتغيرش ولا بيتمسح لو المحل غيّر شعاره.
 */
object Brand {
    private val cache = HashMap<String, String>()
    /** base64 للشعار: mark = العلامة لوحدها، full = الشعار مع كلمة OdyCash */
    fun b64(kind: String = "mark"): String {
        cache[kind]?.let { return it }
        val path = if (kind == "full") "/brand/ody_full.png" else "/brand/ody_mark.png"
        val s = runCatching {
            val bytes = AppInfo::class.java.getResourceAsStream(path)?.use { it.readBytes() } ?: return@runCatching ""
            java.util.Base64.getEncoder().encodeToString(bytes)
        }.getOrDefault("")
        cache[kind] = s
        return s
    }
}

@Composable
fun BrandMark(size: Int, kind: String = "mark", modifier: Modifier = Modifier) {
    val b64 = remember(kind) { Brand.b64(kind) }
    if (b64.isNotBlank()) LogoImage(b64, size, modifier)
}
