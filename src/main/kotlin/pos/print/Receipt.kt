package pos.print

import pos.AppInfo
import pos.data.Invoice
import pos.data.Pay
import pos.data.fmtDate
import pos.data.fmtTime
import pos.data.money
import pos.data.fmtQ
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.awt.print.PageFormat
import java.awt.print.Paper
import java.awt.print.Printable
import java.awt.print.PrinterJob
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

/**
 * فاتورة حرارية 80 مم.
 * الرسم بيتم مرة واحدة على صورة، والصورة دي هي اللي بتتعرض في المعاينة وبتتبعت للطابعة،
 * فاللي العميل بيشوفه هو نفسه اللي بيتطبع.
 */
object Receipt {
    const val WIDTH_PX = 576          // 72 مم عند 203 نقطة/بوصة (عرض الطباعة في طابعة 80 مم)
    const val DPI = 203.0
    private const val MARGIN = 22

    private val boldFont: Font by lazy { loadFont("/fonts/NotoSansArabic-Bold.ttf", Font.BOLD) }
    private val bodyFont: Font by lazy { loadFont("/fonts/NotoSansArabic-Regular.ttf", Font.PLAIN) }
    /** نفس خط الفاتورة (عربي مسجّل) — برقية المطبخ بتستخدمه عشان الشكل يبقى واحد */
    internal fun font(size: Float, bold: Boolean): Font = (if (bold) boldFont else bodyFont).deriveFont(size)

    // بنسجّل خطوط عربي في البيئة ونستخدم الخط المنطقي SansSerif: العربي يرسم من خطنا،
    // واللاتيني والأقواس (زي أسماء iPhone أو «(علبة)») يرسموا من خطوط النظام بدل مربعات فاضية
    private fun loadFont(path: String, style: Int): Font {
        try {
            Receipt::class.java.getResourceAsStream(path)?.use {
                java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(Font.createFont(Font.TRUETYPE_FONT, it))
            }
        } catch (_: Throwable) { }
        return Font("SansSerif", style, 12)
    }

    // كاش الشعار بمقاس الطباعة: مفتاحه هوية الصورة + المقاس
    private val logoCache = java.util.HashMap<Long, BufferedImage>()

    @Synchronized
    private fun fitted(src: BufferedImage, maxW: Int, maxH: Int): BufferedImage {
        val key = System.identityHashCode(src).toLong() * 1_000_003L + maxW * 31L + maxH
        logoCache[key]?.let { return it }
        val k = minOf(maxH.toDouble() / src.height, maxW.toDouble() / src.width, 2.0)
        val lw = maxOf(1, (src.width * k).toInt()); val lh = maxOf(1, (src.height * k).toInt())
        val out = BufferedImage(lw, lh, BufferedImage.TYPE_INT_ARGB)
        val gg = out.createGraphics()
        gg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        gg.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        gg.drawImage(src, 0, 0, lw, lh, null)
        gg.dispose()
        if (logoCache.size > 8) logoCache.clear()
        logoCache[key] = out
        return out
    }

    fun render(inv: Invoice, shopName: String, sub: String = AppInfo.SUB, logo: BufferedImage? = null, brandMode: String = "both", acctBal: Double? = null, opts: PrintOpts = PrintOpts(), taxRateOf: ((String) -> Double)? = null): BufferedImage {
        val W = opts.widthPx
        // مرّة قياس عشان نعرف الطول، ومرّة رسم على صورة بالطول المظبوط — مفيش قصّ مهما كانت الفاتورة طويلة
        val mg = BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics()
        val h = draw(mg, inv, shopName, sub, logo, brandMode, acctBal, opts, taxRateOf).coerceAtLeast(120)
        mg.dispose()
        val img = BufferedImage(W, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color.WHITE
        g.fillRect(0, 0, W, h)
        draw(g, inv, shopName, sub, logo, brandMode, acctBal, opts, taxRateOf)
        g.dispose()
        return img
    }

    /** يرسم الإيصال ويرجع الطول المطلوب بالبكسل */
    private fun draw(g: Graphics2D, inv: Invoice, shopName: String, sub: String, logo: BufferedImage? = null, brandMode: String = "both", acctBal: Double? = null, opts: PrintOpts = PrintOpts(), taxRateOf: ((String) -> Double)? = null): Int {
        val W = opts.widthPx
        val k = W / 576.0
        g.color = Color.BLACK
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)

        val right = W - MARGIN
        val left = MARGIN
        var y = 46

        fun f(size: Float, bold: Boolean) = (if (bold) boldFont else bodyFont).deriveFont(size)

        fun textAt(s: String, x: Int, yy: Int, font: Font, align: Int, maxW: Int = 0) {
            g.font = font
            var t = s
            if (maxW > 0) {
                val fm = g.fontMetrics
                if (fm.stringWidth(t) > maxW) {
                    while (t.length > 1 && fm.stringWidth(t + "…") > maxW) t = t.dropLast(1)
                    t += "…"
                }
            }
            val w = g.fontMetrics.stringWidth(t)
            val dx = when (align) {
                1 -> x - w / 2      // center
                2 -> x - w          // right
                else -> x           // left
            }
            g.drawString(t, dx, yy)
        }

        fun rightText(s: String, yy: Int, font: Font, x: Int = right, maxW: Int = 0) = textAt(s, x, yy, font, 2, maxW)
        fun leftText(s: String, yy: Int, font: Font, x: Int = left) = textAt(s, x, yy, font, 0)
        fun centerText(s: String, yy: Int, font: Font) = textAt(s, W / 2, yy, font, 1)

        fun dashed(yy: Int) {
            g.stroke = java.awt.BasicStroke(1.6f, java.awt.BasicStroke.CAP_BUTT, java.awt.BasicStroke.JOIN_MITER,
                10f, floatArrayOf(7f, 5f), 0f)
            g.drawLine(left, yy, right, yy)
            g.stroke = java.awt.BasicStroke(1f)
        }

        // ---------- الترويسة (برقية) ----------
        fun doubleRule(yy: Int) {
            g.stroke = java.awt.BasicStroke(4f); g.drawLine(left, yy, right, yy)
            g.stroke = java.awt.BasicStroke(1.4f); g.drawLine(left, yy + 7, right, yy + 7)
            g.stroke = java.awt.BasicStroke(1f)
        }
        doubleRule(y - 34); y += 4
        centerText("— برقية بيع —", y, f(22f, false)); y += 44
        val showLogo = opts.logo && logo != null && brandMode != "name"
        val showName = opts.shopName && !(showLogo && brandMode == "image")
        if (showLogo && logo != null) {
            // الشعار بيتصغّر مرة واحدة وبيتخزن، مش في كل طباعة (الرسم بيحصل مرتين: قياس + رسم)
            val fitted = fitted(logo, (W * 0.5).toInt(), 150)
            val lw = fitted.width; val lh = fitted.height
            g.drawImage(fitted, (W - lw) / 2, y - 6, java.awt.Color.WHITE, null)
            y += lh + (if (showName) 56 else 22)
        }
        if (showName) { centerText(shopName, y, f(40f, true)); y += 40 }
        // سطر تحت الاسم: تليفون المحل لو متسجل في الإعدادات، وإلا السطر الافتراضي
        if (opts.sub) { centerText(if (opts.subText.isNotBlank()) opts.subText else sub, y, f(22f, false)); y += 24 }
        y += 10
        doubleRule(y); y += 38

        // ---------- بيانات الفاتورة ----------
        rightText("الرقم: ${inv.id}", y, f(27f, true))
        if (opts.time) leftText(fmtTime(inv.ts), y, f(26f, false))
        y += 30
        // الطاولة أو السفري: تحت رقم الفاتورة على طول، عشان تبان من أول نظرة
        if (inv.table > 0) {
            rightText(if (inv.table >= pos.data.TAKE_FROM) "سفري" else "طاولة ${inv.table}", y, f(30f, true)); y += 34
        }
        // مصدر الطلب: بيطبع بس لو مش واضح من الطاولة/السفري، عشان الورقة ماتبقاش مكررة
        val impliedSource = if (inv.table >= pos.data.TAKE_FROM) "سفري" else if (inv.table > 0) "صالة" else ""
        if (inv.source.isNotBlank() && inv.source != impliedSource) { rightText("مصدر الطلب: " + inv.source, y, f(25f, true)); y += 30 }
        rightText(fmtDate(inv.ts.substringBefore('T')), y, f(23f, false))
        if (opts.seller && inv.sellerName.isNotBlank()) leftText("البائع: ${inv.sellerName}", y, f(23f, false))
        y += 28
        if (opts.payMethod) { rightText("الدفع: " + (if (inv.parts.size > 1) "مقسّم" else Pay.label(inv.payMethod)), y, f(23f, false)); y += 28 }
        y += 4
        dashed(y); y += 30

        // ---------- الأصناف: جدول بأعمدة واضحة ----------
        val nameFont = f(24f, true)
        val qtyFont = f(23f, false)
        val priceFont = f(23f, false)
        val totalFont = f(24f, true)
        val headFont = f(20f, true)
        val totalRight = left + (104 * k).toInt()
        val priceRight = left + (226 * k).toInt()
        val qtyRight = left + (318 * k).toInt()
        val nameLeft = left + (326 * k).toInt()
        val nameW = right - nameLeft

        /** يلف الاسم على سطرين جوه عرض ثابت، ويحط … لو فضل كلام */
        fun wrapName(s: String, font: Font, maxW: Int, maxLines: Int): List<String> {
            g.font = font
            val fm = g.fontMetrics
            val words = s.split(" ").filter { it.isNotEmpty() }
            val out2 = mutableListOf<String>()
            var cur = ""
            var i = 0
            while (i < words.size && out2.size < maxLines) {
                val t = if (cur.isEmpty()) words[i] else cur + " " + words[i]
                if (fm.stringWidth(t) <= maxW) { cur = t; i++ } else {
                    if (cur.isEmpty()) {
                        var w = words[i]
                        while (w.length > 1 && fm.stringWidth(w + "…") > maxW) w = w.dropLast(1)
                        cur = w + "…"; i++
                    }
                    out2.add(cur); cur = ""
                }
            }
            if (cur.isNotEmpty() && out2.size < maxLines) out2.add(cur)
            if (i < words.size && out2.isNotEmpty()) {
                var last = out2.last()
                if (!last.endsWith("…")) {
                    while (last.length > 1 && fm.stringWidth(last + " …") > maxW) last = last.dropLast(1)
                    out2[out2.size - 1] = last + " …"
                }
            }
            return out2
        }

        fun m2(v: Double) = String.format(java.util.Locale.US, "%.2f", v)

        // رأس الجدول: إجمالي | سعر | عدد | الصنف
        textAt("إجمالي", totalRight, y, headFont, 2)
        textAt("سعر", priceRight, y, headFont, 2)
        textAt("عدد", qtyRight, y, headFont, 2)
        textAt("الصنف", right, y, headFont, 2, maxW = nameW)
        y += 9
        g.stroke = java.awt.BasicStroke(1.8f); g.drawLine(left, y, right, y); g.stroke = java.awt.BasicStroke(1f)
        y += 28

        inv.lines.forEach { line ->
            val qtyStr = if (line.scale > 1) fmtQ(line.qty, line.scale) + " " + line.unitWord else line.qty.toString()
            textAt(qtyStr, qtyRight, y, qtyFont, 2, maxW = (84 * k).toInt())
            textAt(m2(line.price), priceRight, y, priceFont, 2, maxW = (92 * k).toInt())
            textAt(m2(line.total), totalRight, y, totalFont, 2, maxW = (104 * k).toInt())
            wrapName(line.fullLabel, nameFont, nameW, 2).forEach { rightText(it, y, nameFont); y += 28 }
            if (line.mods.isNotEmpty()) {
                line.mods.forEach { m ->
                    val mt = if (m.price > 0) m.name + " +" + money(m.price) else m.name
                    rightText(mt, y, f(19f, false), maxW = nameW); y += 24
                }
            }
            if (line.serials.isNotEmpty()) {
                line.serials.filter { it.isNotBlank() }.forEach { sn ->
                    rightText("سيريال: " + sn, y, f(19f, false), maxW = nameW); y += 24
                }
            } else if (line.serialOverride) {
                rightText("سيريال مش مسجل — اتعدّى بموافقة المدير", y, f(17f, false), maxW = nameW); y += 22
            }
            y += 4
            g.color = java.awt.Color(185, 185, 185)
            g.stroke = java.awt.BasicStroke(1f); g.drawLine(left, y, right, y)
            g.color = java.awt.Color.BLACK
            y += 22
        }

        dashed(y); y += 32

        // ---------- الإجماليات ----------
        // خصم السطر بيتشال من إجمالي السطر نفسه، فالورق لازم يفكّه: الإجمالي قبل خصم السطور،
        // وبعده سطر «خصم سطور»، وبعده خصم الفاتورة (لو موجود) كسطر منفصل باسمه — عشان الحساب يقفل على الورق
        val lineDisc = Math.round(inv.lines.sumOf { it.discount } * 100.0) / 100.0
        val netLines = inv.lines.sumOf { it.total }   // مجموع الأسطر المقرّبة بعد خصم السطر (مستقل عن الضريبة)
        val gross = Math.round((netLines + lineDisc) * 100.0) / 100.0
        // قرار الوالد: صفوف الإجمالي والخصم بنفس الشكل بخانتين عشريتين («9.00» و«-2.00») — «9» و«-2» كانوا مش متناسقين
        fun m2t(v: Double): String { val t = money(v); return if (t.contains('.')) t else t + ".00" }
        if (lineDisc > 0.004 || inv.discount > 0 || inv.service > 0.004) {
            rightText("الإجمالي", y, f(24f, false)); leftText(m2t(gross), y, f(24f, false)); y += 30
        }
        if (lineDisc > 0.004) {
            rightText(if (inv.discount > 0) "خصم سطور" else "خصم", y, f(24f, false), maxW = 360)
            leftText("-" + m2t(lineDisc), y, f(24f, false)); y += (if (inv.discount > 0 || inv.service > 0.004) 30 else 24)
        }
        if (inv.discount > 0) {
            val label = when {
                inv.offerName.isNotBlank() -> inv.offerName
                lineDisc > 0.004 -> "خصم فاتورة"
                else -> "خصم"
            }
            rightText(label, y, f(24f, false), maxW = 360); leftText("-" + m2t(inv.discount), y, f(24f, false)); y += (if (inv.service > 0.004) 30 else 24)
        }
        if (inv.service > 0.004) {
            val pct = if (gross > 0) Math.round(inv.service / gross * 10000.0) / 100.0 else 0.0
            val pt = if (pct == Math.floor(pct)) pct.toInt().toString() else pct.toString()
            rightText("رسوم الخدمة ($pt%)", y, f(24f, false), maxW = 380); leftText("+${money(inv.service)}", y, f(24f, false)); y += 30
        }
        if (inv.tax > 0.004) {
            rightText(if (opts.taxInclusive) "منها ضريبة" else "ضريبة", y, f(24f, false), maxW = 380)
            leftText((if (opts.taxInclusive) "" else "+") + money(inv.tax), y, f(24f, false)); y += 30
            // تفصيل الضريبة: الخاضع والمعفى في سطرين قصيرين — العميل بس اللي بيحتاجهم، مش جدول
            if (taxRateOf != null && netLines > 0.0) {
                val factor = ((netLines - inv.discount.coerceAtMost(netLines) + inv.service).coerceAtLeast(0.0)) / netLines
                var taxable = 0.0
                inv.lines.forEach { l -> if (taxRateOf(l.itemId) > 0.0) taxable += l.total * factor }
                val exempt = Math.round(((gross - inv.discount.coerceAtMost(gross) + inv.service).coerceAtLeast(0.0) - taxable) * 100.0) / 100.0
                if (exempt > 0.004) {
                    val tx = Math.round(taxable * 100.0) / 100.0
                    rightText("منه خاضع للضريبة", y, f(20f, false), maxW = 380); leftText(money(tx), y, f(20f, false)); y += 26
                    rightText("ومنه معفى", y, f(20f, false), maxW = 380); leftText(money(exempt), y, f(20f, false)); y += 26
                }
            }
        }
        y += 6
        // مربع المطلوب بإطار مزدوج
        val bx1 = left; val bx2 = right; val bTop = y; val bH = 62
        g.stroke = java.awt.BasicStroke(2f); g.drawRect(bx1, bTop, bx2 - bx1, bH)
        g.stroke = java.awt.BasicStroke(1f); g.drawRect(bx1 + 5, bTop + 5, bx2 - bx1 - 10, bH - 10)
        rightText("المطلوب", bTop + 41, f(31f, true), x = right - 16)
        leftText(money(inv.payable) + " ج.م", bTop + 41, f(31f, true), x = left + 16)
        y = bTop + bH + 34
        if (inv.parts.size > 1) {
            inv.parts.forEach { p -> rightText(Pay.label(p.method), y, f(24f, false), x = right - 16); leftText(money(p.amount), y, f(24f, false)); y += 30 }
        }
        if (inv.delivery) {
            rightText("توصيل", y, f(23f, false)); leftText(money(inv.deliveryFee), y, f(23f, false)); y += 28
            // الفواتير الجديدة: التوصيل داخل «المطلوب» فوق. القديمة: بنطبعه لوحده زي ما كان
            if (inv.grandTotal <= 0.004) { rightText("المطلوب من العميل", y, f(27f, true)); leftText(money(inv.total + inv.deliveryFee), y, f(27f, true)); y += 36 }
            if (inv.deliveryName.isNotBlank()) { rightText("العميل: " + inv.deliveryName, y, f(22f, false), maxW = 380); y += 28 }
            if (inv.deliveryPhone.isNotBlank()) { rightText("رقم العميل: " + inv.deliveryPhone, y, f(22f, false)); y += 28 }
        }
        if (inv.commission > 0) {
            rightText("عمولة التحويل", y, f(23f, false)); leftText(money(inv.commission), y, f(23f, false)); y += 28
            rightText("المبلغ المحوّل", y, f(27f, true)); leftText(money(inv.chargeTotal), y, f(27f, true)); y += 36
        }
        if (!inv.isSplit && Pay.isCash(inv.payMethod) && inv.paid > 0) {
            rightText("المدفوع", y, f(23f, false)); leftText(money(inv.paid), y, f(23f, false)); y += 28
            val change = inv.paid - (inv.total - inv.owed) - inv.deliveryFee
            rightText("الباقي", y, f(23f, false)); leftText(money(if (change > 0) change else 0.0), y, f(23f, false)); y += 28
        }
        if (inv.balanceUsed > 0.004) {
            rightText("من رصيد " + inv.customerName, y, f(25f, true), maxW = 380); leftText(money(inv.balanceUsed), y, f(25f, true)); y += 34
        }
        if (inv.owed - inv.balanceUsed > 0.004) {
            rightText("آجل على " + inv.customerName, y, f(25f, true), maxW = 380); leftText(money(inv.owed - inv.balanceUsed), y, f(25f, true)); y += 34
        }
        if (acctBal != null && inv.customerId.isNotBlank()) {
            val t = if (acctBal > 0.009) "عليه ${money(acctBal)} ج.م" else if (acctBal < -0.009) "له رصيد ${money(-acctBal)} ج.م" else "الحساب مقفول"
            y += 6; dashed(y); y += 32
            rightText("حسابك بعد الفاتورة دي", y, f(21f, false)); y += 32
            rightText(t, y, f(25f, true)); y += 34
        }
        y += 4
        y += 6
        doubleRule(y); y += 38

        // ---------- التذييل ----------
        if (opts.footer) {
        if (opts.footerText.isNotBlank()) { centerText(opts.footerText, y, f(23f, true)); y += 34 }
        centerText("انتهت البرقية — شكرًا لتعاملكم معنا", y, f(25f, true)); y += 32
        centerText("وصلتكم البضاعة ووصلنا حقنا، ودا أحسن اتفاق", y, f(21f, false)); y += 22
        y += 14
        val bw = drawBarcode(g, inv.id.toString(), W / 2, y, 52)
        y += 52 + 22
        if (bw > 0) centerText(inv.id.toString(), y, f(17f, false))
        y += 30
        if (opts.returnsOffered) {
            if (opts.returnDays <= 0) {
                centerText("مفيش استبدال ولا إرجاع", y, f(19f, false)); y += 26
            } else {
                centerText("الاستبدال أو الإرجاع خلال ${opts.returnDays} يوم بفاتورة الشراء", y, f(19f, false)); y += 26
                if (opts.returnDaysDefective > 0) { centerText("والمعيب خلال ${opts.returnDaysDefective} يوم", y, f(16f, false)); y += 22 }
            }
            // الاستثناءات: سطر قصير يعرف العميل قبل ما يشتري
            val exc = buildList {
                if (opts.excludeUnderwear) add("الملابس الداخلية")
                if (opts.excludeWeddingDress) add("فستان الزفاف لو الغلاف اتشال")
            }
            if (exc.isNotEmpty() && opts.returnDays > 0) { centerText("مفيش استبدال: " + exc.joinToString(" و"), y, f(15f, false)); y += 20 }
        }
        y += 6
        doubleRule(y); y += 30
        }

        return y
    }


    private val C128 = listOf("212222","222122","222221","121223","121322","131222","122213","122312","132212","221213","221312","231212","112232","122132","122231","113222","123122","123221","223211","221132","221231","213212","223112","312131","311222","321122","321221","312212","322112","322211","212123","212321","232121","111323","131123","131321","112313","132113","132311","211313","231113","231311","112133","112331","132131","113123","113321","133121","313121","211331","231131","213113","213311","213131","311123","311321","331121","312113","312311","332111","314111","221411","431111","111224","111422","121124","121421","141122","141221","112214","112412","122114","122411","142112","142211","241211","221114","413111","241112","134111","111242","121142","121241","114212","124112","124211","411212","421112","421211","212141","214121","412121","111143","111341","131141","114113","114311","411113","411311","113141","114131","311141","411131","211412","211214","211232","2331112")

    /** باركود Code128 (أرقام بس، Code C) متوسّط على cx. بيرجع العرض بالبكسل، أو 0 لو مفيش أرقام */
    internal fun drawBarcode(g: Graphics2D, digits0: String, cx: Int, top: Int, h: Int): Int {
        val d = digits0.filter { it in '0'..'9' }.let { if (it.length % 2 == 1) "0$it" else it }
        if (d.isEmpty()) return 0
        val codes = mutableListOf(105)
        d.chunked(2).forEach { codes.add(it.toInt()) }
        var sum = 105
        for (i in 1 until codes.size) sum += i * codes[i]
        codes.add(sum % 103); codes.add(106)
        val mod = 2
        val pats = codes.map { C128[it] }
        val total = pats.sumOf { p -> p.sumOf { it - '0' } } * mod
        var x = cx - total / 2
        g.color = Color.BLACK
        pats.forEach { p ->
            var bar = true
            p.forEach { ch -> val w = (ch - '0') * mod; if (bar) g.fillRect(x, top, w, h); x += w; bar = !bar }
        }
        return total
    }

    /** تقرير حساب عميل صغير (آخر الحركات + الرصيد) بنفس عرض الإيصال */
    fun renderStatement(name: String, phone: String, shopName: String, bal: Double, lines: List<pos.data.Store.StmtLine>, now: String, rangeText: String = "", maxRows: Int = 20): BufferedImage {
        fun paint(g: Graphics2D): Int {
            g.color = Color.BLACK
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            val right = WIDTH_PX - MARGIN; val left = MARGIN
            var y = 46
            fun f(size: Float, bold: Boolean) = (if (bold) boldFont else bodyFont).deriveFont(size)
            fun put(sx: String, x: Int, yy: Int, font: Font, rightAlign: Boolean, maxW: Int = 0) {
                g.font = font
                var t = sx
                val fm = g.fontMetrics
                if (maxW > 0 && fm.stringWidth(t) > maxW) { while (t.length > 1 && fm.stringWidth(t + "…") > maxW) t = t.dropLast(1); t += "…" }
                g.drawString(t, if (rightAlign) x - g.fontMetrics.stringWidth(t) else x, yy)
            }
            fun center(sx: String, yy: Int, font: Font) { g.font = font; g.drawString(sx, (WIDTH_PX - g.fontMetrics.stringWidth(sx)) / 2, yy) }
            fun dashed(yy: Int) {
                g.stroke = java.awt.BasicStroke(1.6f, java.awt.BasicStroke.CAP_BUTT, java.awt.BasicStroke.JOIN_MITER, 10f, floatArrayOf(7f, 5f), 0f)
                g.drawLine(left, yy, right, yy); g.stroke = java.awt.BasicStroke(1f)
            }
            fun rule(yy: Int) { g.stroke = java.awt.BasicStroke(4f); g.drawLine(left, yy, right, yy); g.stroke = java.awt.BasicStroke(1.4f); g.drawLine(left, yy + 7, right, yy + 7); g.stroke = java.awt.BasicStroke(1f) }
            rule(y - 34); y += 6
            center("— كشف حساب —", y, f(26f, true)); y += 44
            center(shopName, y, f(34f, true)); y += 36
            center(fmtDate(now.substringBefore('T')) + "  " + fmtTime(now), y, f(22f, false)); y += 20
            rule(y); y += 44
            put(name, right, y, f(36f, true), true, WIDTH_PX - 2 * MARGIN); y += 36
            if (phone.isNotBlank()) { put(phone, right, y, f(24f, false), true); y += 30 }
            y += 8; dashed(y); y += 44
            val balText = if (bal > 0.009) "عليه ${money(bal)} ج.م" else if (bal < -0.009) "له رصيد ${money(-bal)} ج.م" else "الحساب مقفول"
            center(balText, y, f(44f, true)); y += 22
            y += 10; dashed(y); y += 34
            center("آخر الحركات", y, f(26f, true)); y += 34
            if (rangeText.isNotBlank()) { center(rangeText, y, f(22f, false)); y += 32 }
            val rows = lines.takeLast(maxRows).asReversed()
            if (rows.isEmpty()) { center("مفيش حركات", y, f(24f, false)); y += 34 }
            rows.forEach { l ->
                put(l.text, right, y, f(25f, true), true, 330)
                put((if (l.amount > 0) "زاد " else "قل ") + money(Math.abs(l.amount)), left, y, f(25f, true), false)
                y += 28
                put(l.ts.replace("T", " ").take(16), right, y, f(20f, false), true)
                put("الرصيد: " + (if (l.running > 0.009) "عليه " else if (l.running < -0.009) "له " else "") + money(Math.abs(l.running)), left, y, f(20f, false), false)
                y += 14; dashed(y); y += 30
            }
            if (lines.size > rows.size) { center("الفترة فيها ${lines.size} حركة، المطبوع آخر ${rows.size} منهم", y, f(21f, false)); y += 30 }
            rule(y); y += 30
            return y
        }
        val mg = BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics()
        val h = paint(mg).coerceAtLeast(120); mg.dispose()
        val img = BufferedImage(WIDTH_PX, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics(); g.color = Color.WHITE; g.fillRect(0, 0, WIDTH_PX, h); paint(g); g.dispose()
        return img
    }

    fun toPngBytes(img: BufferedImage): ByteArray {
        val bos = ByteArrayOutputStream()
        ImageIO.write(img, "png", bos)
        return bos.toByteArray()
    }

    fun savePng(img: BufferedImage, file: File): File {
        file.parentFile?.mkdirs()
        ImageIO.write(img, "png", file)
        return file
    }

    /**
     * الطباعة عن طريق درايفر الطابعة على ويندوز:
     * بنبعت الصورة على مقاس ورق 80 مم، فأي طابعة حرارية متسطة عندها درايفر تطبعها زي أي مستند.
     * بترجع رسالة خطأ بالعربي، أو null لو الطباعة اتبعتت.
     */
    fun print(img: BufferedImage, silent: Boolean = false): String? = printTo(img, "", silent)

    /** طباعة على طابعة بالاسم (فاضي = الافتراضية في ويندوز). طابعة البوفيه بتستخدم دي عشان تطلع على غير طابعة الكاشير. */
    fun printTo(img: BufferedImage, printerName: String, silent: Boolean = false): String? {
        return try {
            val job = PrinterJob.getPrinterJob()
            if (printerName.isNotBlank()) {
                val svc = javax.print.PrintServiceLookup.lookupPrintServices(null, null)
                    .firstOrNull { it.name.trim().equals(printerName.trim(), true) }
                if (svc != null) job.printService = svc
            }
            val wIn = 80.0 / 25.4
            val sideIn = 4.0 / 25.4
            val hIn = img.height / DPI
            val paper = Paper().apply {
                setSize(wIn * 72.0, hIn * 72.0)
                setImageableArea(sideIn * 72.0, 0.0, (wIn - 2 * sideIn) * 72.0, hIn * 72.0)
            }
            val pf = job.defaultPage().apply {
                this.paper = paper
                orientation = PageFormat.PORTRAIT
            }
            job.setPrintable(object : Printable {
                override fun print(g: java.awt.Graphics, format: PageFormat, page: Int): Int {
                    if (page > 0) return Printable.NO_SUCH_PAGE
                    val g2 = g as Graphics2D
                    g2.drawImage(img, format.imageableX.toInt(), format.imageableY.toInt(),
                        format.imageableWidth.toInt(), format.imageableHeight.toInt(), null)
                    return Printable.PAGE_EXISTS
                }
            }, pf)
            if (!silent && !job.printDialog()) return "اتلغت الطباعة"
            job.print()
            null
        } catch (t: Throwable) {
            "مش قادر يطبع: ${t.message ?: t.javaClass.simpleName}"
        }
    }
}
