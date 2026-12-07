package pos.print

import pos.data.Settings
import pos.data.nowStamp
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage

/**
 * مخرج الطباعة الوحيد: كل حاجة بتتطبع من هنا.
 * driver = درايفر ويندوز (الافتراضي، زي الأول بالظبط) | net = IP:9100 خام | com = منفذ COM خام.
 * الخام بيبعت الصورة نفسها اللي المعاينة بتعرضها، فمفيش فرق بين الشاشة والورق.
 */
object Printers {
    /** مفيش طابعة متسجلة على ويندوز: الفاتورة بتتحفظ عادي، والطباعة تستنى طابعة */
    const val NO_PRINTER = "مفيش طابعة متسجلة على الجهاز — الفاتورة اتحفظت، والطباعة تستنى ما توصّل طابعة"

    /** silent = طباعة في السكات من غير نافذة اختيار طابعة (الطباعة التلقائية بعد البيع) */
    fun print(img: BufferedImage, s: Settings, label: Boolean = false, silent: Boolean = false, noPrinter: String = NO_PRINTER): String? = when (s.printMode) {
        "net" -> if (s.printHost.isBlank()) "اكتب IP الطابعة الأول" else EscPos.sendNet(EscPos.encode(img, s.printLegacy), s.printHost, s.printPort)
        "com" -> if (s.printCom.isBlank()) "اكتب اسم المنفذ الأول (مثل COM1)" else EscPos.sendCom(EscPos.encode(img, s.printLegacy), s.printCom)
        else -> if (defaultPrinterName().isBlank()) noPrinter
        else if (label) Label.printDriver(img, silent) else Receipt.print(img, silent)
    }

    /** ورق تجربة صغير: بيتطبع من الإعدادات للتأكد إن الطابعة بتستقبل */
    fun testImage(shopName: String, paperMm: Int = 80): BufferedImage {
        val w = PrintOpts(paperMm = paperMm).widthPx
        val h = 260
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color.WHITE
        g.fillRect(0, 0, w, h)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.color = Color.BLACK
        g.font = Receipt.font(38f, true)
        drawRtl(g, "تجربة طباعة", w - 24, 70)
        g.font = Receipt.font(26f, false)
        drawRtl(g, if (shopName.isBlank()) "OdyCash" else shopName, w - 24, 120)
        val stamp = nowStamp().let { it.replace("T", " ").take(16) }
        drawRtl(g, stamp, w - 24, 160)
        drawRtl(g, "لو الورقة دي طلعت، الطباعة شغالة", w - 24, 200)
        g.dispose()
        return img
    }

    /**
     * مشكلة طباعة حقيقية تستاهل تظهر في شريط تحت الهيدر، أو null لو كل حاجة تمام.
     * بترجع كلام عربي مفهوم لصاحب المحل — مش اسم الدرايفر (اسم الطابعة مكانه الإعدادات).
     */
    fun statusProblem(s: Settings): String? {
        return try {
            when (s.printMode) {
                "net" -> if (s.printHost.isBlank()) "الطباعة على الشبكة لسه مش مظبوطة — اكتب IP الطابعة من الإعدادات" else null
                "com" -> if (s.printCom.isBlank()) "منفذ الطابعة لسه مش متحدد — اختاره من الإعدادات" else null
                else -> {
                    val ps = javax.print.PrintServiceLookup.lookupDefaultPrintService()
                    if (ps == null) {
                        "مفيش طابعة متسجلة على الجهاز — الفواتير بتتحفظ، والطباعة تستنى ما توصّل طابعة"
                    } else {
                        val accepting = try { ps.getAttribute(javax.print.attribute.standard.PrinterIsAcceptingJobs::class.java) } catch (_: Throwable) { null }
                        val state = try { ps.getAttribute(javax.print.attribute.standard.PrinterState::class.java) } catch (_: Throwable) { null }
                        when {
                            accepting == javax.print.attribute.standard.PrinterIsAcceptingJobs.NOT_ACCEPTING_JOBS ->
                                "الطابعة واقفة مش بتستقبل شغل — شوفها في ويندوز، والفواتير بتتحفظ عادي"
                            state == javax.print.attribute.standard.PrinterState.STOPPED ->
                                "الطابعة موقوفة في ويندوز — شوفها، والفواتير بتتحفظ عادي"
                            else -> null
                        }
                    }
                }
            }
        } catch (_: Throwable) { null }
    }

    /** اسم الطابعة الافتراضية في ويندوز، أو نص فاضي لو مفيش طابعة متسجلة */
    fun defaultPrinterName(): String = try {
        javax.print.PrintServiceLookup.lookupDefaultPrintService()?.name?.trim() ?: ""
    } catch (t: Throwable) { "" }

    /** درايفر نص بس (زي «Generic / Text Only») مش بيطبع صور، فالبون بيطلع منه فاضي */
    fun looksTextOnly(name: String): Boolean {
        val n = name.lowercase()
        if (n.isBlank()) return false
        return (n.contains("generic") && n.contains("text")) || n.contains("text only") || n.contains("text-only")
    }

    private fun drawRtl(g: java.awt.Graphics2D, text: String, right: Int, baseline: Int) {
        val fm = g.fontMetrics
        g.drawString(text, right - fm.stringWidth(text), baseline)
    }
}
