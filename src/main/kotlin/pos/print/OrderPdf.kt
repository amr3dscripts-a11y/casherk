package pos.print

import pos.data.PurchaseOrder
import pos.data.fmtDate
import pos.data.money
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

/** طلب شراء بصيغة PDF (A4). الرسم بيتم بـ Java2D عشان العربي يطلع سليم، والصورة بتتحط في صفحة PDF. */
object OrderPdf {
    private const val W = 1240
    private const val H = 1754   // A4 عند 150 نقطة/بوصة

    private fun font(bold: Boolean, size: Float): Font = try {
        OrderPdf::class.java.getResourceAsStream(if (bold) "/fonts/NotoSansArabic-Bold.ttf" else "/fonts/NotoSansArabic-Regular.ttf")
            ?.use { Font.createFont(Font.TRUETYPE_FONT, it).deriveFont(size) } ?: Font("SansSerif", Font.PLAIN, size.toInt())
    } catch (_: Throwable) { Font("SansSerif", Font.PLAIN, size.toInt()) }

    /** prices = السعر والإجمالي في الـ PDF (مقفول افتراضيًا، المستخدم هو اللي بيشغّله) */
    fun render(o: PurchaseOrder, shopName: String, prices: Boolean = false): BufferedImage {
        val img = BufferedImage(W, H, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color.WHITE; g.fillRect(0, 0, W, H)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val m = 90; val right = W - m
        val ink = Color(0xFF251F21.toInt()); val grey = Color(0xFF5E575B.toInt()); val teal = Color(0xFF3E6B60.toInt())
        fun text(s: String, x: Int, y: Int, f: Font, align: Int = 2, c: Color = ink) {
            g.font = f; g.color = c
            val w = g.fontMetrics.stringWidth(s)
            g.drawString(s, when (align) { 1 -> x - w / 2; 2 -> x - w; else -> x }, y)
        }
        var y = 150
        text(shopName, right, y, font(true, 52f)); y += 60
        text("طلب شراء رقم ${o.number.ifBlank { o.id.toString() }}", right, y, font(true, 40f), c = teal)
        text(fmtDate(o.date), m, y, font(false, 34f), 0, grey); y += 70
        g.color = Color(0xFFEAE9EA.toInt()); g.fillRect(m, y, W - 2 * m, 3); y += 60
        text("إلى المورد: ${o.supplierName}", right, y, font(true, 38f)); y += 52
        if (o.supplierPhone.isNotBlank()) { text("تليفون: ${o.supplierPhone}", right, y, font(false, 32f), c = grey); y += 52 }
        y += 30
        // رأس الجدول: م | الصنف | الوحدة | الكمية (| سعر العلبة المتوقع | الإجمالي)
        val unitX = if (prices) 640 else 600
        val qtyX = if (prices) 470 else 340
        val priceX = 300
        val totalX = 130
        g.color = Color(0xFFE3EFEB.toInt()); g.fillRoundRect(m, y - 46, W - 2 * m, 70, 16, 16)
        text("م", right - 20, y, font(true, 32f)); text("الصنف", right - 110, y, font(true, 32f))
        text("الوحدة", unitX, y, font(true, 30f), 1)
        text(if (prices) "الكمية" else "الكمية المطلوبة", qtyX, y, font(true, 30f), 1)
        if (prices) {
            text("سعر العلبة المتوقع", priceX, y, font(true, 26f), 1)
            text("الإجمالي", totalX, y, font(true, 30f), 1)
        }
        y += 70
        o.lines.forEachIndexed { i, l ->
            text("${i + 1}", right - 20, y, font(false, 34f), c = grey)
            text(l.name, right - 110, y, font(true, 36f))
            text(if (l.isPack) "علبة" else "قطعة", unitX, y, font(false, 30f), 1, grey)
            text("${l.qty}", qtyX, y, font(true, 40f), 1)
            if (prices) {
                text(if (l.price > 0) money(l.price) else "-", priceX, y, font(false, 30f), 1, grey)
                text(if (l.price > 0) money(l.total) else "-", totalX, y, font(true, 30f), 1)
            }
            y += 22; g.color = Color(0xFFEAE9EA.toInt()); g.fillRect(m, y, W - 2 * m, 2); y += 56
        }
        y += 30
        text("إجمالي الأصناف: ${o.lines.size}", right, y, font(false, 32f), c = grey)
        if (prices && o.total > 0) text("إجمالي الطلب: ${money(o.total)} ج.م", right, y + 46, font(true, 34f), c = teal)
        text("المطلوب توريده في أقرب وقت. شكرًا.", W / 2, H - 120, font(false, 30f), 1, grey)
        g.dispose()
        return img
    }

    /** PDF بصفحة واحدة فيها الصورة (JPEG) */
    fun pdfBytes(img: BufferedImage): ByteArray {
        val jpg = ByteArrayOutputStream().also { bo ->
            val wr = ImageIO.getImageWritersByFormatName("jpeg").next()
            val pr = wr.defaultWriteParam.apply { compressionMode = ImageWriteParam.MODE_EXPLICIT; compressionQuality = 0.92f }
            ImageIO.createImageOutputStream(bo).use { wr.output = it; wr.write(null, IIOImage(img, null, null), pr) }
            wr.dispose()
        }.toByteArray()
        val out = ByteArrayOutputStream(); val off = ArrayList<Int>()
        fun w(s: String) = out.write(s.toByteArray(Charsets.ISO_8859_1))
        w("%PDF-1.4\n")
        fun obj(n: Int, body: () -> Unit) { off.add(out.size()); w("$n 0 obj\n"); body(); w("endobj\n") }
        obj(1) { w("<< /Type /Catalog /Pages 2 0 R >>\n") }
        obj(2) { w("<< /Type /Pages /Kids [3 0 R] /Count 1 >>\n") }
        obj(3) { w("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /XObject << /Im0 4 0 R >> >> /Contents 5 0 R >>\n") }
        obj(4) {
            w("<< /Type /XObject /Subtype /Image /Width ${img.width} /Height ${img.height} /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${jpg.size} >>\nstream\n")
            out.write(jpg); w("\nendstream\n")
        }
        val content = "q 595 0 0 842 0 0 cm /Im0 Do Q"
        obj(5) { w("<< /Length ${content.length} >>\nstream\n$content\nendstream\n") }
        val xref = out.size()
        w("xref\n0 6\n0000000000 65535 f \n")
        off.forEach { w("%010d 00000 n \n".format(it)) }
        w("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
        return out.toByteArray()
    }

    fun save(o: PurchaseOrder, shopName: String, dir: File, prices: Boolean = false): File {
        dir.mkdirs()
        val f = File(dir, "order-${o.number.ifBlank { o.id.toString() }}.pdf")
        f.writeBytes(pdfBytes(render(o, shopName, prices)))
        return f
    }
}
