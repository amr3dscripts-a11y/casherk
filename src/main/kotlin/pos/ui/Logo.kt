package pos.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import javax.imageio.ImageIO

/** شعار المحل: بيتخزن كصورة PNG صغيرة (حد أقصى 256 بكسل) جوه إعدادات المحل، فبيروح مع النسخ الاحتياطي والملخص */
object Logo {
    const val MAX_PX = 256

    /** يقرأ أي صورة (PNG/JPG/GIF) ويصغّرها ويرجّعها base64، أو null لو الملف مش صورة */
    fun fromFile(f: File): String? = try {
        val src = ImageIO.read(f) ?: return null
        val k = minOf(1.0, MAX_PX.toDouble() / maxOf(src.width, src.height))
        val w = maxOf(1, (src.width * k).toInt()); val h = maxOf(1, (src.height * k).toInt())
        val out = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        val g = out.createGraphics()
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY)
        g.drawImage(src, 0, 0, w, h, null); g.dispose()
        val bo = ByteArrayOutputStream(); ImageIO.write(out, "png", bo)
        Base64.getEncoder().encodeToString(bo.toByteArray())
    } catch (_: Throwable) { null }

    // كاش: نفس الشعار مش بيتفك ترميزه كل مرة (ده كان بياخد ~2 مللي في كل طباعة)
    private var lastKey = ""
    private var lastImg: BufferedImage? = null

    @Synchronized
    fun buffered(b64: String): BufferedImage? {
        if (b64.isBlank()) return null
        if (b64 == lastKey) return lastImg
        val img = try {
            ImageIO.read(ByteArrayInputStream(Base64.getDecoder().decode(b64)))
        } catch (_: Throwable) { null }
        lastKey = b64
        lastImg = img
        return img
    }

    fun bitmap(b64: String): ImageBitmap? = buffered(b64)?.toComposeImageBitmap()

    /** يفتح نافذة اختيار ملف ويرجّع الصورة المصغّرة */
    fun pick(): String? {
        val d = java.awt.FileDialog(null as java.awt.Frame?, "اختار صورة الشعار", java.awt.FileDialog.LOAD)
        d.setFilenameFilter { _, n -> n.lowercase().let { it.endsWith(".png") || it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".gif") || it.endsWith(".bmp") } }
        d.isVisible = true
        val n = d.file ?: return null
        return fromFile(File(d.directory, n))
    }
}

@Composable
fun LogoImage(b64: String, size: Int, modifier: Modifier = Modifier) {
    val bmp = remember(b64) { Logo.bitmap(b64) } ?: return
    Image(bmp, null, modifier.size(dp(size)), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
}
