package pos.print

import pos.data.PsSession
import pos.data.Settings
import pos.data.Store
import pos.data.fmtTime
import pos.data.nowStamp
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.image.BufferedImage

/**
 * ورقة البوفيه (بلايستيشن): الأوردر بيتاخد على الكاشير، والورقة بتروح البوفيه فيها رقم الروم
 * والأصناف والكميات عشان يجهزوه ويوصلوه. من غير أسعار ولا إجماليات — دي مش فاتورة.
 *
 * الطابعة منفصلة عن طابعة الكاشير (إعدادات لوحدها + مفتاح تشغيل). لو مقفولة، أو الطابعة مش موجودة،
 * الطلب بيفضل متسجل عادي والكاشير بيكمل — بنرجع تحذير بالعربي وخلاص.
 */
object Buffet {
    const val NO_PRINTER_MSG = "طابعة البوفيه مش موجودة — الطلب اتسجل، والورقة تستنى الطابعة"

    /** عنوان الورقة حسب نوع الحركة */
    fun kindLabel(kind: String): String = when (kind) {
        "add" -> "زيادة طلب"
        "remove" -> "إلغاء صنف"
        "cancel" -> "إلغاء الطلب"
        else -> "طلب جديد"
    }

    /** صنف على الورقة: الاسم والكمية */
    data class Line(val name: String, val qty: Int)

    fun render(
        shopName: String, room: String, deviceName: String, lines: List<Line>,
        kind: String = "new", now: String = nowStamp(), paperMm: Int = 80
    ): BufferedImage {
        val w = PrintOpts(paperMm = paperMm).widthPx
        val margin = 22

        fun paint(g: Graphics2D): Int {
            g.color = Color.BLACK
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            val left = margin
            val right = w - margin
            var y = 48

            fun put(s: String, x: Int, yy: Int, font: Font, align: Int) {
                g.font = font
                val sw = g.fontMetrics.stringWidth(s)
                val dx = when (align) { 1 -> x - sw / 2; 2 -> x - sw; else -> x }
                g.drawString(s, dx, yy)
            }
            fun center(s: String, yy: Int, font: Font) = put(s, w / 2, yy, font, 1)
            fun rule(yy: Int) {
                g.stroke = BasicStroke(4f); g.drawLine(left, yy, right, yy)
                g.stroke = BasicStroke(1.4f); g.drawLine(left, yy + 7, right, yy + 7)
                g.stroke = BasicStroke(1f)
            }
            fun dashed(yy: Int) {
                g.stroke = BasicStroke(1.6f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(7f, 5f), 0f)
                g.drawLine(left, yy, right, yy); g.stroke = BasicStroke(1f)
            }

            center("— البوفيه —", y, Receipt.font(24f, false)); y += 40
            if (shopName.isNotBlank()) { center(shopName, y, Receipt.font(28f, true)); y += 28 }
            center(kindLabel(kind), y, Receipt.font(26f, true)); y += 34
            rule(y - 6); y += 46

            // رقم الروم أكبر حاجة على الورقة — البوفيه بيقراه من بعيد
            center(if (room.isNotBlank()) "روم $room" else "بدون رقم روم", y, Receipt.font(58f, true)); y += 44
            if (deviceName.isNotBlank()) { center(deviceName, y, Receipt.font(28f, true)); y += 30 }
            center(fmtTime(now), y, Receipt.font(24f, false)); y += 26
            dashed(y + 6); y += 44

            lines.forEach { l ->
                put(l.name, right, y, Receipt.font(34f, true), 2)
                put("× " + l.qty, left, y, Receipt.font(34f, true), 0)
                y += 44
            }

            y += 6
            dashed(y); y += 34
            center("ورقة بوفيه — مش فاتورة", y, Receipt.font(18f, false)); y += 30
            rule(y); y += 30
            return y
        }

        val mg = BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics()
        val h = paint(mg).coerceAtLeast(180)
        mg.dispose()
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color.WHITE
        g.fillRect(0, 0, w, h)
        paint(g)
        g.dispose()
        return img
    }

    /** الطباعة على طابعة البوفيه بس (اسم/شبكة/منفذ من إعداداتها هي) */
    fun print(img: BufferedImage, s: Settings): String? = when (s.buffetMode) {
        "net" -> if (s.buffetHost.isBlank()) "اكتب IP طابعة البوفيه من الإعدادات"
        else EscPos.sendNet(EscPos.encode(img, s.printLegacy), s.buffetHost, s.buffetPort)
        "com" -> if (s.buffetCom.isBlank()) "اكتب منفذ طابعة البوفيه من الإعدادات"
        else EscPos.sendCom(EscPos.encode(img, s.printLegacy), s.buffetCom)
        else -> Receipt.printTo(img, s.buffetName, silent = true)
    }

    /**
     * يرسم ويطبع ورقة بوفيه للجلسة. بيرجع تحذير لو الطباعة فشلت أو الطابعة مش موجودة،
     * و null لو مفيش حاجة تتعمل أو الورقة طلعت. الطلب نفسه مابيتعلقش أبدًا بسبب الطباعة.
     */
    fun send(store: Store, session: PsSession, lines: List<Line>, kind: String = "new"): String? {
        if (lines.isEmpty()) return null
        val s = store.db.settings
        if (!s.buffetOn) return null
        val dev = store.db.psDevices.firstOrNull { it.id == session.deviceId }
        val room = dev?.room?.trim().orEmpty()
        return try {
            val img = render(s.shopName, room, session.deviceName, lines, kind, paperMm = s.buffetPaperMm)
            print(img, s)
        } catch (t: Throwable) {
            "مقدرتش أطبع ورقة البوفيه: ${t.message ?: t.javaClass.simpleName} — الطلب متسجل عادي"
        }
    }
}
