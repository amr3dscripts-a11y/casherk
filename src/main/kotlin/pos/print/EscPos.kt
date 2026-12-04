package pos.print

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.net.InetSocketAddress
import java.net.Socket

/**
 * طباعة خام ESC/POS: الفاتورة بتتبعت كصورة نقطية (raster) مش كنص،
 * فاللي بيتطبع هو نفسه اللي في المعاينة بالظبط، ومفيش أي ترميز عربي على الطابعة:
 * الخط والتشكيل اترسموا خلاص في الصورة (Noto Sans Arabic).
 */
object EscPos {
    private const val BAND = 24                     // ارتفاع الشريط: 24 صف (3 بايت للعمود في ESC *)
    private val INIT = byteArrayOf(0x1B, 0x40)      // ESC @
    private val CUT = byteArrayOf(0x1D, 0x56, 0x42, 0x00)   // GS V B 0: قطع مع تغذية

    private fun feed(n: Int) = byteArrayOf(0x1B, 0x64, n.toByte())   // ESC d n

    /** الصورة كلها كبايتات: تهيئة، صورة نقطية، تغذية، قطع */
    fun encode(img: BufferedImage, legacy: Boolean = false): ByteArray =
        INIT + (if (legacy) rasterStar(img) else raster(img)) + feed(4) + CUT

    /** GS v 0: كل شريط 24 صف، وعرض الصف بالبايت = العرض ÷ 8 (576 بكسل = 72 بايت) */
    fun raster(img: BufferedImage, widthPx: Int = 0): ByteArray {
        val m = mono(img, widthPx)
        val bytesPerRow = m.w / 8
        val out = ByteArrayOutputStream()
        var y = 0
        while (y < m.h) {
            val rows = minOf(BAND, m.h - y)
            out.write(byteArrayOf(0x1D, 0x76, 0x30, 0x00, bytesPerRow.toByte(), (bytesPerRow shr 8).toByte(), rows.toByte(), (rows shr 8).toByte()))
            for (r in 0 until BAND) {
                val row = y + r
                for (b in 0 until bytesPerRow) {
                    var v = 0
                    if (row < m.h) for (k in 0 until 8) if (m.on(b * 8 + k, row)) v = v or (0x80 shr k)
                    out.write(v)
                }
            }
            y += BAND
        }
        return out.toByteArray()
    }

    /** النمط القديم ESC * (24 نقطة): للطابعات اللي مش بتفهم GS v 0 */
    fun rasterStar(img: BufferedImage, widthPx: Int = 0): ByteArray {
        val m = mono(img, widthPx)
        val out = ByteArrayOutputStream()
        var y = 0
        while (y < m.h) {
            val rows = minOf(BAND, m.h - y)
            out.write(byteArrayOf(0x1B, 0x2A, 33, m.w.toByte(), (m.w shr 8).toByte()))
            for (x in 0 until m.w) {
                for (k in 0 until 3) {
                    var v = 0
                    for (bit in 0 until 8) {
                        val row = y + k * 8 + bit
                        if (row < y + rows && m.on(x, row)) v = v or (0x80 shr bit)
                    }
                    out.write(v)
                }
            }
            out.write(byteArrayOf(0x1B, 0x4A, BAND.toByte()))   // ESC J 24: تغذية الشريط
            y += BAND
        }
        return out.toByteArray()
    }

    /** بيبعت البايتات على الشبكة (IP والمنفذ، عادة 9100). رسالة خطأ بالعربي أو null لو اتبعتت */
    fun sendNet(bytes: ByteArray, host: String, port: Int, timeoutMs: Int = 4000): String? = try {
        Socket().use { s ->
            s.connect(InetSocketAddress(host.trim(), port), timeoutMs)
            s.getOutputStream().apply { write(bytes); flush() }
        }
        null
    } catch (t: Throwable) {
        "مش قادر يوصل للطابعة " + host.trim() + ":" + port + " (" + (t.message ?: t.javaClass.simpleName) + ")"
    }

    /** منفذ COM على ويندوز: بيتفتح كملف جهاز مباشر، بإعدادات المنفذ الافتراضية (غالبًا 9600 8N1) */
    fun sendCom(bytes: ByteArray, port: String): String? = try {
        val name = port.trim().uppercase()
        val path = if (name.startsWith("\\\\.\\")) name else "\\\\.\\" + name
        FileOutputStream(path).use { it.write(bytes); it.flush() }
        null
    } catch (t: Throwable) {
        "مش قادر يفتح المنفذ " + port.trim() + " (" + (t.message ?: t.javaClass.simpleName) + ")"
    }

    // ---------- تحويل الصورة لنقط سودا ----------
    private class Mono(val w: Int, val h: Int, private val bits: BooleanArray) {
        fun on(x: Int, y: Int) = bits[y * w + x]
    }

    /** الصورة بتتحول لأبيض وأسود عند 128، وبتتظبط على عرض الطابعة، والعرض بيتقرب لمضاعفات 8 */
    private fun mono(img: BufferedImage, widthPx: Int): Mono {
        val target = (if (widthPx > 0) widthPx else img.width).coerceAtLeast(8)
        val w = target - (target % 8)
        val scale = w.toDouble() / img.width
        val h = Math.max(1, Math.round(img.height * scale).toInt())
        val bits = BooleanArray(w * h)
        for (y in 0 until h) {
            val sy = Math.min(img.height - 1, (y / scale).toInt())
            for (x in 0 until w) {
                val sx = Math.min(img.width - 1, (x / scale).toInt())
                val rgb = img.getRGB(sx, sy)
                val r = (rgb shr 16) and 0xFF
                val g = (rgb shr 8) and 0xFF
                val b = rgb and 0xFF
                val lum = (r * 299 + g * 587 + b * 114) / 1000
                bits[y * w + x] = lum < 128
            }
        }
        return Mono(w, h, bits)
    }
}
