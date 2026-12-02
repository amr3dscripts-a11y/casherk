package pos.data

import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** صورة باركود العميل: Code128 (Code C) أسود على أبيض بهامش هادي، الاسم فوق والرقم تحت، واسم المحل صغير. مفيهاش رصيد ولا دين ولا تليفون. */
object CustomerBarcode {
    private val C128 = listOf("212222","222122","222221","121223","121322","131222","122213","122312","132212","221213","221312","231212","112232","122132","122231","113222","123122","123221","223211","221132","221231","213212","223112","312131","311222","321122","321221","312212","322112","322211","212123","212321","232121","111323","131123","131321","112313","132113","132311","211313","231113","231311","112133","112331","132131","113123","113321","133121","313121","211331","231131","213113","213311","213131","311123","311321","331121","312113","312311","332111","314111","221411","431111","111224","111422","121124","121421","141122","141221","112214","112412","122114","122411","142112","142211","241211","221114","413111","241112","134111","111242","121142","121241","114212","124112","124211","411212","421112","421211","212141","214121","412121","111143","111341","131141","114113","114311","411113","411311","113141","114131","311141","411131","211412","211214","211232","2331112")

    /** أنماط عرض الأعمدة (start C + أزواج الأرقام + checksum + stop) */
    fun patterns(digits: String): List<String> {
        val d = digits.filter { it in '0'..'9' }.let { if (it.length % 2 == 1) "0$it" else it }
        val codes = mutableListOf(105)
        d.chunked(2).forEach { codes.add(it.toInt()) }
        var sum = 105
        for (i in 1 until codes.size) sum += i * codes[i]
        codes.add(sum % 103); codes.add(106)
        return codes.map { C128[it] }
    }

    fun render(name: String, digits: String, shop: String, width: Int = 1080): BufferedImage {
        val pats = patterns(digits)
        val modules = pats.sumOf { p -> p.sumOf { it - '0' } }
        val quiet = 12
        val mod = (width - 2 * 60) / (modules + 2 * quiet)   // وحدة بكسل صحيحة عشان الباركود يتقري
        val barsW = modules * mod
        val h = 520
        val img = BufferedImage(width, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.color = Color.WHITE; g.fillRect(0, 0, width, h)
        g.color = Color.BLACK
        var size = 64f
        var f = Font("Tahoma", Font.BOLD, size.toInt())
        while (g.getFontMetrics(f).stringWidth(name) > width - 120 && size > 28) { size -= 4; f = Font("Tahoma", Font.BOLD, size.toInt()) }
        g.font = f
        g.drawString(name, (width - g.fontMetrics.stringWidth(name)) / 2, 90)
        var x = (width - barsW) / 2
        pats.forEach { p ->
            var bar = true
            p.forEach { ch -> val w = (ch - '0') * mod; if (bar) g.fillRect(x, 130, w, 220); x += w; bar = !bar }
        }
        g.font = Font("Tahoma", Font.BOLD, 52)
        g.drawString(digits, (width - g.fontMetrics.stringWidth(digits)) / 2, 420)
        if (shop.isNotBlank()) {
            g.font = Font("Tahoma", Font.PLAIN, 28)
            g.drawString(shop, (width - g.fontMetrics.stringWidth(shop)) / 2, 485)
        }
        g.dispose()
        return img
    }

    fun save(img: BufferedImage, dir: File, fileName: String): File {
        dir.mkdirs()
        val f = File(dir, fileName)
        ImageIO.write(img, "png", f)
        return f
    }
}
