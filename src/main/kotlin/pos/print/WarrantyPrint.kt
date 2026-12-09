package pos.print

import pos.data.SerialUnit
import pos.data.money
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.font.FontRenderContext
import java.awt.font.TextAttribute
import java.awt.font.TextLayout
import java.awt.image.BufferedImage

/**
 * بطاقة الضمان: بتتطبع 80 مم وتتلزق على الجهاز أو تتسلم للعميل.
 * فيها الصنف والسيريال والعميل وتاريخ التركيب ومدة الضمان وآخر يوم فيه.
 */
object WarrantyPrint {

    private fun loadFont(path: String, style: Int): Font = try {
        WarrantyPrint::class.java.getResourceAsStream(path)?.use { Font.createFont(Font.TRUETYPE_FONT, it).deriveFont(style, 12f) }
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

    fun barcodeDigits(s: String): String = s.filter { it in '0'..'9' }.ifEmpty { "0" }

    fun card(u: SerialUnit, shopName: String, shopPhone: String, now: String): BufferedImage {
        val W = Receipt.WIDTH_PX
        val m = 22
        val right = W - m
        val rows = buildList {
            add("الصنف" to u.itemName.ifBlank { "—" })
            add("السيريال" to u.serial.ifBlank { "—" })
            if (u.customerName.isNotBlank()) add("العميل" to u.customerName)
            if (u.phone.isNotBlank()) add("التليفون" to u.phone)
            add("تاريخ التركيب" to (u.installedAt.take(10).ifBlank { u.soldAt.take(10).ifBlank { now.take(10) } }))
            if (u.installedWhere.isNotBlank()) add("المكان" to u.installedWhere)
            add("مدة الضمان" to (if (u.warrantyMonths > 0) u.warrantyMonths.toString() + " شهر" else "بدون"))
            if (u.warrantyUntil.isNotBlank()) add("الضمان لحد" to u.warrantyUntil)
        }
        val noteLines = wrap(u.note, 16f, false, W - m * 2 - 20)
        val H = 230 + rows.size * 30 + noteLines.size * 24 + 130
        val img = BufferedImage(W, H, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color.WHITE
        g.fillRect(0, 0, W, H)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = Color.BLACK

        var y = 46
        drawCenter(g, shopName.ifBlank { "ضمان" }, W / 2, y, 25f, true); y += 34
        drawCenter(g, "بطاقة ضمان", W / 2, y, 21f, false); y += 24
        Receipt.drawBarcode(g, barcodeDigits(u.serial), W / 2, y, 48); y += 80
        drawCenter(g, u.serial, W / 2, y, 19f, true); y += 18
        g.fillRect(m, y, W - m * 2, 2); y += 26

        rows.forEach { (k, v) ->
            drawRight(g, k, right, y, 17f, false)
            drawRight(g, v, right - 180, y, 19f, true)
            y += 30
        }
        if (noteLines.isNotEmpty()) {
            g.fillRect(m, y - 8, W - m * 2, 1)
            y += 14
            noteLines.forEach { l -> drawRight(g, l, right, y, 17f, false); y += 24 }
        }
        g.fillRect(m, y, W - m * 2, 2); y += 24
        if (u.warrantyUntil.isNotBlank()) {
            drawCenter(g, "الضمان ساري لحد " + u.warrantyUntil, W / 2, y, 17f, true); y += 26
        }
        if (shopPhone.isNotBlank()) drawCenter(g, "للتواصل: " + shopPhone, W / 2, y, 16f, false)
        g.dispose()
        return img
    }
}
