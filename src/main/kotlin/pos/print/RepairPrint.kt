package pos.print

import pos.data.Repair
import pos.data.money
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.font.FontRenderContext
import java.awt.font.TextAttribute
import java.awt.font.TextLayout
import java.awt.image.BufferedImage
import java.text.AttributedString

/**
 * ورق الصيانة: إيصال للعميل (80 مم) وليبل بيتلزق على الجهاز.
 * الباركود فيه أرقام الكود بس (RP-0001)، والنص عربي RTL بمقاطع خطوط مختلطة (عربي / لاتيني وأرقام).
 */
object RepairPrint {

    fun barcodeDigits(code: String): String = code.filter { it in '0'..'9' }.ifEmpty { "0" }

    private fun loadFont(path: String, style: Int): Font = try {
        RepairPrint::class.java.getResourceAsStream(path)?.use { Font.createFont(Font.TRUETYPE_FONT, it).deriveFont(style, 12f) }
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
        val asr = AttributedString(s)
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

    private fun wrap(s: String, size: Float, bold: Boolean, maxW: Int): List<String> {
        if (s.isBlank()) return emptyList()
        val out = mutableListOf<String>()
        var cur = ""
        s.trim().split(" ").forEach { w ->
            val t = if (cur.isEmpty()) w else "$cur $w"
            if (layout(t, size, bold).advance <= maxW) cur = t else { if (cur.isNotEmpty()) out.add(cur); cur = w }
        }
        if (cur.isNotEmpty()) out.add(cur)
        return out.take(4)
    }

    fun slip(r: Repair, shopName: String, msg: String, now: String): BufferedImage {
        val W = Receipt.WIDTH_PX
        val m = 22
        val right = W - m
        val rows = buildList {
            add("العميل" to r.customerName.ifBlank { "—" })
            if (r.customerPhone.isNotBlank()) add("التليفون" to r.customerPhone)
            add("الجهاز" to r.device.ifBlank { "—" })
            if (r.imei.isNotBlank()) add("السريال / IMEI" to r.imei)
            add("استلمناه" to r.receivedAt.ifBlank { now })
            if (r.dueDate.isNotBlank()) add("التسليم" to r.dueDate)
            if (r.estimate > 0) add("التكلفة التقديرية" to "${money(r.estimate)} ج.م")
            add("سعر الكشف على العطل" to (if (r.inspectionFee > 0) "${money(r.inspectionFee)} ج.م" else "بدون"))
        }
        val faultLines = wrap(r.fault, 19f, true, W - m * 2)
        val msgLines = wrap(msg, 16f, false, W - m * 2 - 20)
        val H = 250 + rows.size * 30 + faultLines.size * 26 + msgLines.size * 24 + 150
        val img = BufferedImage(W, H, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color.WHITE; g.fillRect(0, 0, W, H)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = Color.BLACK

        var y = 48
        drawCenter(g, shopName.ifBlank { "صيانة" }, W / 2, y, 25f, true); y += 34
        drawCenter(g, "إيصال صيانة", W / 2, y, 20f, false); y += 22
        Receipt.drawBarcode(g, barcodeDigits(r.code), W / 2, y, 50); y += 84
        drawCenter(g, r.code, W / 2, y, 21f, true); y += 18
        g.fillRect(m, y, W - m * 2, 2); y += 26

        rows.forEach { (k, v) ->
            drawRight(g, k, right, y, 17f, false)
            drawRight(g, v, right - 170, y, 19f, true)
            y += 30
        }
        if (faultLines.isNotEmpty()) {
            g.fillRect(m, y - 8, W - m * 2, 1)
            drawRight(g, "العطل زي ما العميل قاله:", right, y + 12, 17f, false); y += 34
            faultLines.forEach { l -> drawRight(g, l, right, y, 19f, true); y += 26 }
        }
        if (msgLines.isNotEmpty()) {
            y += 10
            val boxH = msgLines.size * 24 + 18
            g.drawRect(m, y - 4, W - m * 2, boxH)
            var yy = y + 18
            msgLines.forEach { l -> drawRight(g, l, right - 10, yy, 16f, false); yy += 24 }
            y += boxH + 10
        }
        g.fillRect(m, y, W - m * 2, 2); y += 24
        drawCenter(g, "الاستلام بالكود: ${r.code}", W / 2, y, 16f, true); y += 26
        drawCenter(g, "احتفظ بالإيصال لحد ما تستلم الجهاز", W / 2, y, 15f, false)
        g.dispose()
        return img
    }

    fun label(r: Repair, shopName: String): BufferedImage {
        val w = Math.round(50.0 / 25.4 * Label.DPI).toInt()
        val h = Math.round(30.0 / 25.4 * Label.DPI).toInt()
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color.WHITE; g.fillRect(0, 0, w, h)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = Color.BLACK
        drawCenter(g, shopName.ifBlank { "صيانة" }, w / 2, (h * 0.15).toInt(), 13f, true)
        drawCenter(g, "صيانة · " + r.device.ifBlank { "جهاز" }, w / 2, (h * 0.30).toInt(), 14f, true)
        Receipt.drawBarcode(g, barcodeDigits(r.code), w / 2, (h * 0.36).toInt(), (h * 0.34).toInt())
        drawCenter(g, r.code, w / 2, (h * 0.92).toInt(), 15f, true)
        g.dispose()
        return img
    }
}
