package pos.print

import pos.data.SaleLine
import pos.data.TAKE_FROM
import pos.data.fmtTime
import pos.data.nowStamp
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.image.BufferedImage

/**
 * برقية المطبخ: طاولة أو سفري، الأصناف والكميات، والوقت — من غير أسعار ولا إجماليات.
 * نفس مقاس الفاتورة (80 مم) عشان تطلع من نفس الطابعة.
 */
object Kitchen {
    /** رسالة المطبخ: مش فاتورة بيع، فالكلام لازم يقول برقية مطبخ */
    const val NO_PRINTER_MSG = "مفيش طابعة متسجلة على الجهاز — برقية المطبخ اتسجلت، والطباعة تستنى ما توصّل طابعة"
    private const val W = Receipt.WIDTH_PX
    private const val MARGIN = 22

    fun render(shopName: String, table: Int, lines: List<SaleLine>, note: String = "", now: String = nowStamp()): BufferedImage {
        fun paint(g: Graphics2D): Int {
            g.color = Color.BLACK
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            val left = MARGIN
            val right = W - MARGIN
            var y = 48

            fun put(s: String, x: Int, yy: Int, font: Font, align: Int) {
                g.font = font
                val w = g.fontMetrics.stringWidth(s)
                val dx = when (align) { 1 -> x - w / 2; 2 -> x - w; else -> x }
                g.drawString(s, dx, yy)
            }
            fun center(s: String, yy: Int, font: Font) = put(s, W / 2, yy, font, 1)
            fun rule(yy: Int) {
                g.stroke = java.awt.BasicStroke(4f); g.drawLine(left, yy, right, yy)
                g.stroke = java.awt.BasicStroke(1.4f); g.drawLine(left, yy + 7, right, yy + 7)
                g.stroke = java.awt.BasicStroke(1f)
            }
            fun dashed(yy: Int) {
                g.stroke = java.awt.BasicStroke(1.6f, java.awt.BasicStroke.CAP_BUTT, java.awt.BasicStroke.JOIN_MITER, 10f, floatArrayOf(7f, 5f), 0f)
                g.drawLine(left, yy, right, yy); g.stroke = java.awt.BasicStroke(1f)
            }

            center("— المطبخ —", y, Receipt.font(24f, false)); y += 40
            if (shopName.isNotBlank()) { center(shopName, y, Receipt.font(30f, true)); y += 30 }
            rule(y - 6); y += 44

            // الطاولة أو السفري: أكبر حاجة في البرقية
            center(if (table >= TAKE_FROM) "سفري" else "طاولة $table", y, Receipt.font(56f, true)); y += 46
            center(fmtTime(now), y, Receipt.font(24f, false)); y += 26
            dashed(y + 6); y += 44

            lines.forEach { l ->
                val qty = "× " + l.qtyText
                put(l.label, right, y, Receipt.font(32f, true), 2)
                put(qty, left, y, Receipt.font(32f, true), 0)
                y += 40
                if (l.mods.isNotEmpty()) { put("+ " + l.modsText, right, y, Receipt.font(24f, false), 2); y += 32 }
            }

            // ملاحظات المطبخ: نص حر واحد على الطلب — بيتطبع بارز قبل الفاصل
            if (note.isNotBlank()) {
                y += 6
                val f = Receipt.font(28f, true)
                g.font = f
                val fm = g.fontMetrics
                var line = ""
                val out = ArrayList<String>()
                for (w in note.trim().split(" ")) {
                    val tryLine = if (line.isEmpty()) w else line + " " + w
                    if (fm.stringWidth(tryLine) > (right - left)) { if (line.isNotEmpty()) out.add(line); line = w }
                    else line = tryLine
                }
                if (line.isNotEmpty()) out.add(line)
                out.forEach { ln -> put(ln, right, y, f, 2); y += 34 }
            }

            y += 6
            dashed(y); y += 34
            center("برقية مطبخ — مش فاتورة", y, Receipt.font(18f, false)); y += 30
            rule(y); y += 30
            return y
        }

        val mg = BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics()
        val h = paint(mg).coerceAtLeast(160)
        mg.dispose()
        val img = BufferedImage(W, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color.WHITE
        g.fillRect(0, 0, W, h)
        paint(g)
        g.dispose()
        return img
    }

    /** برقية المطبخ بتتطبع من نفس مخرج الطباعة (درايفر أو شبكة أو منفذ) */
    fun print(img: BufferedImage, s: pos.data.Settings): String? = Printers.print(img, s, noPrinter = NO_PRINTER_MSG)
}
