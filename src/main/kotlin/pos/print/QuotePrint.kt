package pos.print

import pos.data.ProjectQuote
import pos.data.money
import pos.data.QUOTE_VALID_DAYS
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.font.FontRenderContext
import java.awt.font.TextAttribute
import java.awt.font.TextLayout
import java.awt.image.BufferedImage

/**
 * ورقة «عرض سعر» — بتتطبع 80 مم وبتتسلم للعميل.
 * مش فاتورة: مفيش خصم مخزون ومفيش قفل فاتورة، والورقة نفسها بتقول كده في العنوان والذيل
 * عشان العميل ما يفتكرهاش فاتورة.
 */
object QuotePrint {

    private const val W = 576

    private fun loadFont(path: String, style: Int): Font = try {
        QuotePrint::class.java.getResourceAsStream(path)?.use { Font.createFont(Font.TRUETYPE_FONT, it).deriveFont(style, 12f) }
            ?: Font("SansSerif", style, 12)
    } catch (t: Throwable) { Font("SansSerif", style, 12) }
    private val arBold: Font by lazy { loadFont("/fonts/NotoSansArabic-Bold.ttf", Font.BOLD) }
    private val arBody: Font by lazy { loadFont("/fonts/NotoSansArabic-Regular.ttf", Font.PLAIN) }
    private val latin: Font by lazy { Font("Dialog", Font.PLAIN, 12) }

    private fun isArabic(c: Char): Boolean {
        val b = c.code
        return (b in 0x0600..0x06FF) || (b in 0x0750..0x077F) || (b in 0xFB50..0xFDFF) || (b in 0xFE70..0xFEFF)
    }

    private fun fontFor(size: Float, bold: Boolean, arabic: Boolean): Font =
        if (arabic) (if (bold) arBold else arBody).deriveFont(size)
        else latin.deriveFont(if (bold) Font.BOLD else Font.PLAIN, size)

    private fun layout(s: String, size: Float, bold: Boolean): TextLayout {
        val asr = java.text.AttributedString(s)
        var i = 0
        while (i < s.length) {
            val ar = isArabic(s[i])
            var j = i
            while (j < s.length && isArabic(s[j]) == ar) j++
            asr.addAttribute(TextAttribute.FONT, fontFor(size, bold, ar), i, j)
            i = j
        }
        return TextLayout(asr.iterator, FontRenderContext(null, true, true))
    }

    private fun drawRight(g: Graphics2D, s: String, rightX: Int, y: Int, size: Float, bold: Boolean) {
        if (s.isBlank()) return
        val l = layout(s, size, bold)
        l.draw(g, (rightX - l.advance).toFloat(), y.toFloat())
    }

    private fun drawCenter(g: Graphics2D, s: String, cx: Int, y: Int, size: Float, bold: Boolean) {
        if (s.isBlank()) return
        val l = layout(s, size, bold)
        l.draw(g, (cx - l.advance / 2).toFloat(), y.toFloat())
    }

    private fun drawLeft(g: Graphics2D, s: String, x: Int, y: Int, size: Float, bold: Boolean) {
        if (s.isBlank()) return
        layout(s, size, bold).draw(g, x.toFloat(), y.toFloat())
    }

    private fun wrap(s: String, size: Float, bold: Boolean, maxW: Int): List<String> {
        if (s.isBlank()) return emptyList()
        val out = ArrayList<String>()
        val words = s.split(' ')
        var cur = ""
        for (w in words) {
            val t = if (cur.isEmpty()) w else "$cur $w"
            if (layout(t, size, bold).advance <= maxW) cur = t else { if (cur.isNotEmpty()) out.add(cur); cur = w }
        }
        if (cur.isNotEmpty()) out.add(cur)
        return out
    }

    /** عرض سعر جاهز للطباعة: عنوان + رقم العرض + العميل + السطور + الإجمالي + تنبيه إنه مش فاتورة */
    fun sheet(q: ProjectQuote, shopName: String, now: String, isProject: Boolean): BufferedImage {
        val pad = 26
        val bodySize = 22f
        val lineH = 34
        val rows = q.lines.map { ln -> wrap(ln.name, bodySize, false, 300) to ln }
        val extra = rows.sumOf { if (it.first.size > 1) (it.first.size - 1) * lineH else 0 }
        val H = 250 + rows.size * lineH + extra + 170 + (if (q.discount > 0) 78 else 0)
        val img = BufferedImage(W, H, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.color = java.awt.Color.WHITE
        g.fillRect(0, 0, W, H)
        g.color = java.awt.Color(30, 30, 30)

        var y = 52
        drawCenter(g, shopName.ifBlank { "عرض سعر" }, W / 2, y, 30f, true); y += 40
        drawCenter(g, if (isProject) "عرض سعر مشروع" else "عرض سعر", W / 2, y, 34f, true); y += 38
        drawCenter(g, "عرض رقم ${q.no}", W / 2, y, 26f, true); y += 32
        drawCenter(g, (q.createdAt.ifBlank { now }).take(16).replace('T', ' '), W / 2, y, 18f, false); y += 34

        g.color = java.awt.Color(120, 120, 120)
        g.drawLine(pad, y, W - pad, y); y += 30
        g.color = java.awt.Color(30, 30, 30)

        if (q.customerName.isNotBlank()) { drawRight(g, "العميل: ${q.customerName}", W - pad, y, 20f, true); y += 28 }
        if (q.phone.isNotBlank()) { drawRight(g, "تليفون: ${q.phone}", W - pad, y, 19f, false); y += 28 }
        g.color = java.awt.Color(120, 120, 120); g.drawLine(pad, y, W - pad, y); y += 26; g.color = java.awt.Color(30, 30, 30)

        for ((wrapped, ln) in rows) {
            val qty = if (ln.qty % 1.0 == 0.0) ln.qty.toLong().toString() else ln.qty.toString()
            drawRight(g, wrapped.firstOrNull() ?: "", W - pad, y, bodySize, false)
            drawRight(g, "$qty × ${money(ln.unitPrice)}", 250, y, bodySize, false)
            drawLeft(g, money(ln.total), pad, y, bodySize, true)
            wrapped.drop(1).forEach { w -> y += lineH - 6; drawRight(g, w, W - pad, y, bodySize, false) }
            y += lineH
        }

        g.color = java.awt.Color(120, 120, 120); g.drawLine(pad, y, W - pad, y); y += 34; g.color = java.awt.Color(30, 30, 30)
        drawRight(g, "الإجمالي", W - pad, y, 26f, true)
        drawLeft(g, "${money(q.total)} ج.م", pad, y, 28f, true)
        y += 44
        if (q.discount > 0) {
            drawRight(g, "خصم", W - pad, y, 22f, false)
            drawLeft(g, "-${money(q.discount)} ج.م", pad, y, 22f, false)
            y += 34
            drawRight(g, "الصافي", W - pad, y, 26f, true)
            drawLeft(g, "${money(q.net)} ج.م", pad, y, 28f, true)
            y += 44
        }

        if (q.note.isNotBlank()) {
            wrap(q.note, 18f, false, W - pad * 2).forEach { w -> drawRight(g, w, W - pad, y, 18f, false); y += 24 }
        }
        y += 6
        drawCenter(g, "ده عرض سعر — مش فاتورة. الأسعار سارية $QUOTE_VALID_DAYS يوم.", W / 2, y, 19f, true)
        g.dispose()
        return img
    }
}
