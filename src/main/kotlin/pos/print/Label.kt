package pos.print

import pos.data.money
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.awt.print.PageFormat
import java.awt.print.Paper
import java.awt.print.Printable
import java.awt.print.PrinterJob

/** باركود EAN-13 وملصق صغير (اسم + سعر + باركود). */
object Label {
    const val DPI = 203.0
    var widthMm = 50.0
    var heightMm = 30.0

    private val L = arrayOf("0001101", "0011001", "0010011", "0111101", "0100011", "0110001", "0101111", "0111011", "0110111", "0001011")
    private val G = arrayOf("0100111", "0110011", "0011011", "0100001", "0011101", "0111001", "0000101", "0010001", "0001001", "0010111")
    private val R = arrayOf("1110010", "1100110", "1101100", "1000010", "1011100", "1001110", "1010000", "1000100", "1001000", "1110100")
    private val PARITY = arrayOf("LLLLLL", "LLGLGG", "LLGGLG", "LLGGGL", "LGLLGG", "LGGLLG", "LGGGLL", "LGLGLG", "LGLGGL", "LGGLGL")

    fun checkDigit(d12: String): Int {
        var s = 0
        d12.forEachIndexed { i, c -> s += (c - '0') * if (i % 2 == 0) 1 else 3 }
        return (10 - s % 10) % 10
    }

    fun isEan13(code: String) = code.length == 13 && code.all { it.isDigit() } && checkDigit(code.substring(0, 12)) == code[12] - '0'

    /** 95 وحدة: 1 = خط أسود */
    fun ean13Modules(code: String): String {
        val first = code[0] - '0'
        val p = PARITY[first]
        val sb = StringBuilder("101")
        for (i in 1..6) { val d = code[i] - '0'; sb.append(if (p[i - 1] == 'L') L[d] else G[d]) }
        sb.append("01010")
        for (i in 7..12) sb.append(R[code[i] - '0'])
        sb.append("101")
        return sb.toString()
    }

    private val font: Font by lazy {
        try { Label::class.java.getResourceAsStream("/fonts/NotoSansArabic-Bold.ttf")?.use { Font.createFont(Font.TRUETYPE_FONT, it) } ?: Font("SansSerif", Font.BOLD, 12) }
        catch (t: Throwable) { Font("SansSerif", Font.BOLD, 12) }
    }

    fun render(name: String, price: Double, code: String, shop: String = ""): BufferedImage {
        val w = Math.round(widthMm / 25.4 * DPI).toInt()
        val h = Math.round(heightMm / 25.4 * DPI).toInt()
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color.WHITE; g.fillRect(0, 0, w, h)
        g.color = Color.BLACK
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        val m = (w * 0.04).toInt()
        // الاسم
        val base = if (font.canDisplayUpTo(name) == -1) font else Font("Dialog", Font.BOLD, 12)
        var fs = h * 0.15f
        g.font = base.deriveFont(Font.BOLD, fs)
        while (g.fontMetrics.stringWidth(name) > w - 2 * m && fs > 10) { fs -= 1f; g.font = base.deriveFont(Font.BOLD, fs) }
        var y = m / 2 + g.fontMetrics.ascent
        g.drawString(name, (w - g.fontMetrics.stringWidth(name)) / 2, y)
        // السعر
        val pt = "${money(price)} ج.م"
        g.font = font.deriveFont(Font.BOLD, h * 0.17f)
        y += g.fontMetrics.height
        g.drawString(pt, (w - g.fontMetrics.stringWidth(pt)) / 2, y)
        // الباركود
        val top = y + (h * 0.04).toInt()
        val digitsH = (h * 0.13).toInt()
        val barH = h - top - digitsH - m / 2
        if (isEan13(code)) {
            val mods = ean13Modules(code)
            val unit = ((w - 2 * m) / 105).coerceAtLeast(1)
            val total = unit * 95
            val x0 = (w - total) / 2
            mods.forEachIndexed { i, c ->
                if (c == '1') {
                    val guard = i < 3 || i in 45..49 || i >= 92
                    g.fillRect(x0 + i * unit, top, unit, if (guard) barH + digitsH / 3 else barH)
                }
            }
            g.font = Font("Monospaced", Font.BOLD, (digitsH * 0.95).toInt())
            val fm = g.fontMetrics
            val ty = top + barH + digitsH - 2
            g.drawString(code.substring(0, 1), x0 - fm.stringWidth("0") - 2, ty)
            g.drawString(code.substring(1, 7), x0 + 4 * unit, ty)
            g.drawString(code.substring(7), x0 + 50 * unit, ty)
        } else {
            g.font = Font("Monospaced", Font.BOLD, (digitsH * 1.2).toInt())
            g.drawString(code, (w - g.fontMetrics.stringWidth(code)) / 2, top + barH / 2)
        }
        g.dispose()
        return img
    }

    /** طباعة الملصق على درايفر ويندوز بمقاس ورق الملصق (بتتنادى من Printers) */
    internal fun printDriver(img: BufferedImage, silent: Boolean = false): String? = try {
        val job = PrinterJob.getPrinterJob()
        val paper = Paper().apply {
            setSize(widthMm / 25.4 * 72.0, heightMm / 25.4 * 72.0)
            setImageableArea(0.0, 0.0, widthMm / 25.4 * 72.0, heightMm / 25.4 * 72.0)
        }
        val pf = job.defaultPage().apply { this.paper = paper; orientation = PageFormat.PORTRAIT }
        job.setPrintable({ g, f, page ->
            if (page > 0) Printable.NO_SUCH_PAGE
            else {
                g.drawImage(img, f.imageableX.toInt(), f.imageableY.toInt(), f.imageableWidth.toInt(), f.imageableHeight.toInt(), null)
                Printable.PAGE_EXISTS
            }
        }, pf)
        if (!silent && !job.printDialog()) "اتلغت الطباعة" else { job.print(); null }
    } catch (t: Throwable) { "مش قادر يطبع: ${t.message ?: t.javaClass.simpleName}" }
}
