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
    fun clearCache() = cache.clear()
    /** base64 للشعار: mark = العلامة لوحدها، full = الشعار مع كلمة OdyCash */
    fun b64(kind: String = "mark"): String {
        // المفتاح لازم يشيل الوضع كمان: من غيره النسخة الفاتحة بتتحفظ أول مرة وبترجع في الداكن
        val key = kind + ":" + ThemeState.dark
        cache[key]?.let { return it }
        // الوضع الداكن: نسخة بنفس المقاسات بلون برتقالي مرفوع وبني فاتح عشان الشكل التاني يفضل باين
        val dark = ThemeState.dark
        val path = when {
            kind == "full" && dark -> "/brand/ody_full_dark.png"
            kind == "full" -> "/brand/ody_full.png"
            dark -> "/brand/ody_mark_dark.png"
            else -> "/brand/ody_mark.png"
        }
        val s = runCatching {
            val bytes = AppInfo::class.java.getResourceAsStream(path)?.use { it.readBytes() } ?: return@runCatching ""
            java.util.Base64.getEncoder().encodeToString(bytes)
        }.getOrDefault("")
        cache[key] = s
        return s
    }
}

@Composable
fun BrandMark(size: Int, kind: String = "mark", modifier: Modifier = Modifier) {
    val b64 = remember(kind, ThemeState.dark) { Brand.b64(kind) }
    if (b64.isNotBlank()) LogoImage(b64, size, modifier)
}
