package pos.print

import pos.data.Pay
import pos.data.Report
import pos.data.User
import pos.data.maySeeManagerFigures
import pos.data.money
import pos.ui.dateAr
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

/** تقرير فترة بصيغة PDF (A4 عمودي): جداول، خط كبير، عربي من اليمين. الصفحات بتترسم Java2D وبتتحط صور في الـ PDF. */
object ReportPdf {
    private const val W = 1240
    private const val H = 1754
    private const val M = 80
    private val ink = Color(0xFF251F21.toInt()); private val grey = Color(0xFF5E575B.toInt())
    private val teal = Color(0xFF3E6B60.toInt()); private val red = Color(0xFFB3261E.toInt())
    private val band = Color(0xFFE3EFEB.toInt()); private val line = Color(0xFFD9D7D8.toInt())

    private fun font(bold: Boolean, size: Float): Font = try {
        ReportPdf::class.java.getResourceAsStream(if (bold) "/fonts/NotoSansArabic-Bold.ttf" else "/fonts/NotoSansArabic-Regular.ttf")
            ?.use { Font.createFont(Font.TRUETYPE_FONT, it).deriveFont(size) } ?: Font("SansSerif", Font.PLAIN, size.toInt())
    } catch (_: Throwable) { Font("SansSerif", Font.PLAIN, size.toInt()) }
    private val fReg = font(false, 34f); private val fBold = font(true, 34f)
    private val fTitle = font(true, 54f); private val fSec = font(true, 40f); private val fSmall = font(false, 28f)

    private fun m(v: Double) = (if (v < -0.004) "-" + money(-v) else money(v)) + " ج.م"

    private class Doc(val shop: String, val period: String) {
        val pages = ArrayList<BufferedImage>()
        lateinit var g: java.awt.Graphics2D
        var y = 0
        init { newPage() }
        fun newPage() {
            if (pages.isNotEmpty()) footer()
            val img = BufferedImage(W, H, BufferedImage.TYPE_INT_RGB)
            pages.add(img)
            g = img.createGraphics()
            g.color = Color.WHITE; g.fillRect(0, 0, W, H)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            y = 130
            if (pages.size > 1) { text("$shop - $period", W - M, y, fSmall, 2, grey); y += 60 }
        }
        fun footer() { text("صفحة ${pages.size}", W / 2, H - 50, fSmall, 1, grey) }
        fun text(s: String, x: Int, yy: Int, f: Font, align: Int = 2, c: Color = ink) {
            g.font = f; g.color = c
            val w = g.fontMetrics.stringWidth(s)
            g.drawString(s, when (align) { 1 -> x - w / 2; 2 -> x - w; else -> x }, yy)
        }
        fun need(h: Int) { if (y + h > H - 110) newPage() }
        fun section(t: String) {
            need(200)
            y += 30
            g.color = band; g.fillRoundRect(M, y - 52, W - 2 * M, 74, 16, 16)
            text(t, W - M - 20, y, fSec, 2, teal)
            y += 66
        }
        /** جدول: العمود الأول على اليمين. widths نسب. */
        fun table(headers: List<String>, widths: List<Double>, rows: List<List<String>>, colors: List<Color?> = emptyList(), boldLast: Boolean = false) {
            val tw = W - 2 * M
            val xs = ArrayList<Int>(); var right = W - M
            widths.forEach { xs.add(right); right -= (tw * it).toInt() }
            if (headers.isNotEmpty()) {
                need(130)
                headers.forEachIndexed { i, h -> text(h, xs[i] - 14, y, fBold, 2, grey) }
                y += 18; g.color = ink; g.fillRect(M, y, tw, 3); y += 52
            }
            rows.forEachIndexed { ri, r ->
                need(90)
                val last = boldLast && ri == rows.lastIndex
                r.forEachIndexed { i, s ->
                    val c = if (i == r.lastIndex) (colors.getOrNull(ri) ?: ink) else ink
                    text(s, xs[i] - 14, y, if (last || (i == r.lastIndex && widths.size == 2)) fBold else fReg, 2, c)
                }
                y += 20; g.color = line; g.fillRect(M, y, tw, 2); y += 54
            }
        }
        fun note(s: String, c: Color = grey) { need(60); text(s, W - M - 14, y, fSmall, 2, c); y += 50 }
    }

    fun render(r: Report, shop: String, looseOn: Boolean, viewer: User?): List<BufferedImage> {
        val managerFigures = viewer.maySeeManagerFigures
        val period = if (r.from == r.to) dateAr(r.from) else "من ${dateAr(r.from)} إلى ${dateAr(r.to)}"
        val d = Doc(shop, period)
        d.text(shop, W - M, d.y, fTitle); d.y += 72
        d.text(if (managerFigures) "تقرير المبيعات والأرباح" else "تقرير المبيعات", W - M, d.y, fSec, 2, teal); d.y += 56
        d.text(period, W - M, d.y, fReg, 2, grey)
        d.text("اتطبع: " + dateAr(java.time.LocalDate.now()), M, d.y, fSmall, 0, grey); d.y += 30
        d.g.color = ink; d.g.fillRect(M, d.y, W - 2 * M, 4); d.y += 20

        d.section(if (managerFigures) "الأرباح" else "المبيعات")
        val prof = ArrayList<List<String>>(); val col = ArrayList<Color?>()
        fun add(l: String, v: String, c: Color? = null) { prof.add(listOf(l, v)); col.add(c) }
        add("المبيعات - ${r.salesCount} فاتورة", m(r.sales))
        add("المرتجعات", m(-r.returns))
        add("صافي المبيعات", m(r.net))
        if (managerFigures) add("تكلفة البضاعة المباعة", m(-r.cogs))
        if (managerFigures) add("مجمل الربح", m(r.gross), if (r.gross >= 0) teal else red)
        add("المصروفات", m(-r.expensesTotal))
        if (managerFigures && (r.wasteTotal > 0 || looseOn)) add("الهالك والتلف", m(-r.wasteTotal))
        if (managerFigures) add("صافي الربح", m(r.netProfit), if (r.netProfit >= 0) teal else red)
        if (r.deliveryCount > 0) add("رسوم توصيل للمندوب (${r.deliveryCount}) - خارج المبيعات", m(r.deliveryFees))
        if (r.failedCount > 0) add("توصيل فاشل (${r.failedCount}) - داخل المصروفات", m(-r.failedLoss), red)
        d.table(emptyList(), listOf(0.6, 0.4), prof, col, boldLast = true)
        if (managerFigures) d.note("التكلفة بسعر الشراء الحالي لكل صنف.")

        d.section("المبيعات حسب طريقة الدفع")
        if (r.byMethod.isEmpty()) d.note("مفيش مبيعات في الفترة دي")
        else d.table(listOf("الطريقة", "الفواتير", "المبلغ"), listOf(0.45, 0.2, 0.35), r.byMethod.map { (k, c, v) -> listOf(Pay.label(k), "$c", m(v)) })

        d.section("الآجل")
        d.table(emptyList(), listOf(0.6, 0.4), listOf(listOf("آجل اتباع", m(r.creditIssued)), listOf("اتحصّل من العملاء", m(r.creditCollected))))

        d.section("أكتر الأصناف مبيعًا")
        if (r.topItems.isEmpty()) d.note("مفيش مبيعات في الفترة دي")
        else d.table(listOf("الصنف", "الكمية", "المبلغ"), listOf(0.5, 0.2, 0.3), r.topItems.map { (n, q, v) -> listOf(n, "$q", m(v)) })

        d.section("مبيعات كل موظف")
        if (r.bySeller.isEmpty()) d.note("مفيش مبيعات في الفترة دي")
        else d.table(listOf("الموظف", "الفواتير", "المبلغ"), listOf(0.45, 0.2, 0.35), r.bySeller.map { (n, c, v) -> listOf(n, "$c", m(v)) })

        d.section("المصروفات")
        if (r.expenses.isEmpty()) d.note("مفيش مصروفات في الفترة دي")
        else d.table(listOf("النوع", "المبلغ"), listOf(0.6, 0.4), r.expenses.map { (t, v) -> listOf(t, m(v)) } + listOf(listOf("الإجمالي", m(r.expensesTotal))), boldLast = true)

        if (managerFigures && (r.wasteTotal > 0 || looseOn)) {
            d.section("الهالك والتلف")
            if (r.waste.isEmpty()) d.note("مفيش هالك في الفترة دي")
            else d.table(listOf("السبب", "القيمة بسعر الشراء"), listOf(0.6, 0.4), r.waste.map { (t, v) -> listOf(t, m(v)) } + listOf(listOf("الإجمالي", m(r.wasteTotal))), boldLast = true)
            r.wasteFlags.forEach { d.note("تنبيه: $it", red) }
        }

        d.section("المشتريات")
        d.table(emptyList(), listOf(0.6, 0.4), listOf(listOf("بضاعة اتشترت", m(r.purchases))))
        d.note("مش بتتخصم من الربح، التكلفة محسوبة عند البيع.")

        if (managerFigures) {
        d.section("عجز وزيادة الورديات")
        if (r.shifts.isEmpty()) d.note("مفيش ورديات اتقفلت في الفترة دي")
        else d.table(listOf("الموظف", "التاريخ", "الحالة", "الفرق"), listOf(0.28, 0.24, 0.24, 0.24),
            r.shifts.map { s -> listOf(s.userName, s.endTs.take(10), if (s.auto) "من غير جرد" else if (s.variance < 0) "عجز" else if (s.variance > 0) "زيادة" else "مظبوطة", if (s.auto) "—" else m(s.variance)) }
                + listOf(listOf("الإجمالي", "", "", m(r.shiftVariance))), boldLast = true)
        }
        d.footer(); d.g.dispose()
        return d.pages
    }

    private fun pdfBytes(pages: List<BufferedImage>): ByteArray {
        val jpgs = pages.map { img ->
            ByteArrayOutputStream().also { bo ->
                val wr = ImageIO.getImageWritersByFormatName("jpeg").next()
                val pr = wr.defaultWriteParam.apply { compressionMode = ImageWriteParam.MODE_EXPLICIT; compressionQuality = 0.9f }
                ImageIO.createImageOutputStream(bo).use { wr.output = it; wr.write(null, IIOImage(img, null, null), pr) }
                wr.dispose()
            }.toByteArray()
        }
        val n = pages.size
        val out = ByteArrayOutputStream(); val off = ArrayList<Int>()
        fun w(s: String) = out.write(s.toByteArray(Charsets.ISO_8859_1))
        fun obj(id: Int, body: () -> Unit) { off.add(out.size()); w("$id 0 obj\n"); body(); w("endobj\n") }
        w("%PDF-1.4\n")
        obj(1) { w("<< /Type /Catalog /Pages 2 0 R >>\n") }
        obj(2) { w("<< /Type /Pages /Kids [" + (0 until n).joinToString(" ") { "${3 + it * 3} 0 R" } + "] /Count $n >>\n") }
        for (i in 0 until n) {
            val pid = 3 + i * 3
            obj(pid) { w("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /XObject << /Im0 ${pid + 1} 0 R >> >> /Contents ${pid + 2} 0 R >>\n") }
            obj(pid + 1) {
                w("<< /Type /XObject /Subtype /Image /Width $W /Height $H /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${jpgs[i].size} >>\nstream\n")
                out.write(jpgs[i]); w("\nendstream\n")
            }
            val content = "q 595 0 0 842 0 0 cm /Im0 Do Q"
            obj(pid + 2) { w("<< /Length ${content.length} >>\nstream\n$content\nendstream\n") }
        }
        val xref = out.size(); val total = 3 + n * 3
        w("xref\n0 $total\n0000000000 65535 f \n")
        off.forEach { w("%010d 00000 n \n".format(it)) }
        w("trailer\n<< /Size $total /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
        return out.toByteArray()
    }

    /** قايمة الأصناف الراكدة كـ PDF بنفس شكل التقارير */
    fun saveDeadStock(shop: String, window: Int, rows: List<List<String>>, totalValue: String, dir: File): File {
        val d = Doc(shop, "أصناف راكدة — $window يوم")
        d.text(shop, W - M, d.y, fTitle); d.y += 72
        d.text("أصناف راكدة", W - M, d.y, fSec, 2, teal); d.y += 56
        d.text("عليها مخزون وماباعتش في آخر $window يوم — مرتبة بالقيمة المحجوزة", W - M, d.y, fReg, 2, grey)
        d.text("اتطبع: " + dateAr(java.time.LocalDate.now()), M, d.y, fSmall, 0, grey); d.y += 30
        d.g.color = ink; d.g.fillRect(M, d.y, W - 2 * M, 4); d.y += 20
        d.section("الأصناف (${rows.size})")
        if (rows.isEmpty()) d.note("مفيش أصناف راكدة في المدة دي")
        else d.table(listOf("الصنف", "الوحدة", "الموجود", "القيمة المحجوزة", "آخر بيع", "أيام"), listOf(0.30, 0.12, 0.15, 0.17, 0.16, 0.10), rows)
        d.section("الإجمالي")
        d.table(emptyList(), listOf(0.6, 0.4), listOf(listOf("قيمة البضاعة الراكدة", totalValue)))
        d.footer(); d.g.dispose()
        dir.mkdirs()
        val f = File(dir, "dead-stock-$window.pdf")
        f.writeBytes(pdfBytes(d.pages))
        return f
    }

    fun save(r: Report, shop: String, looseOn: Boolean, dir: File, viewer: User?): File {
        dir.mkdirs()
        val f = File(dir, (if (viewer.maySeeManagerFigures) "report-" else "sales-report-") + "${r.from}" + (if (r.from == r.to) "" else "_${r.to}") + ".pdf")
        f.writeBytes(pdfBytes(render(r, shop, looseOn, viewer)))
        return f
    }
}
