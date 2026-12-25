package pos.print

import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.font.TextLayout
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * كارت «كود الاسترجاع» — صورة بتتحفظ أو بتتطبع، فيها الكود بحروف كبيرة والتحذير بكلام واضح.
 * الرسم هنا بنفس طريقة ورق عرض السعر (خط عربي متحمّل من الموارد) عشان العربي يطلع متّصل مش حروف سايبة.
 */
object RecoveryCard {
    private const val W = 576

    private fun loadFont(path: String, style: Int): Font = try {
        RecoveryCard::class.java.getResourceAsStream(path)?.use { Font.createFont(Font.TRUETYPE_FONT, it).deriveFont(style, 12f) }
            ?: Font("SansSerif", style, 12)
    } catch (t: Throwable) { Font("SansSerif", style, 12) }

    private val arBold: Font by lazy { loadFont("/fonts/NotoSansArabic-Bold.ttf", Font.BOLD) }
    private val arBody: Font by lazy { loadFont("/fonts/NotoSansArabic-Regular.ttf", Font.PLAIN) }
    private val latin: Font by lazy { Font("Dialog", Font.PLAIN, 12) }

    private fun isArabic(c: Char): Boolean {
        val b = c.code
        return (b in 0x0600..0x06FF) || (b in 0x0750..0x077F) || (b in 0xFB50..0xFDFF) || (b in 0xFE70..0xFEFF)
    }

    private fun fontFor(size: Float, bold: Boolean, ar: Boolean): Font =
        if (ar) (if (bold) arBold else arBody).deriveFont(size) else latin.deriveFont(if (bold) Font.BOLD else Font.PLAIN, size)

    private fun draw(g: Graphics2D, text: String, y: Int, size: Float, bold: Boolean, center: Boolean = true) {
        val f = fontFor(size, bold, text.any { isArabic(it) })
        val tl = TextLayout(text, f, g.fontRenderContext)
        val x = if (center) (W - tl.bounds.width.toInt()) / 2 else 36
        tl.draw(g, x.toFloat(), y.toFloat())
    }

    /** الكارت: اسم المحل، عنوان، الكود بحروف كبيرة، والتحذير */
    fun card(code: String, shop: String, deviceShort: String, date: String): BufferedImage {
        val H = 640
        val img = BufferedImage(W, H, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.color = Color.WHITE
        g.fillRect(0, 0, W, H)

        g.color = Color(30, 30, 30)
        draw(g, shop.ifBlank { "Odycash" }, 62, 30f, true)
        draw(g, "كود استرجاع صاحب المحل", 100, 26f, true)

        g.color = Color(120, 120, 120)
        g.drawLine(36, 120, W - 36, 120)

        // الكود في إطار واضح
        g.color = Color(245, 241, 232)
        g.fillRoundRect(36, 150, W - 72, 110, 18, 18)
        g.color = Color(30, 30, 30)
        draw(g, code, 226, 46f, true)

        g.color = Color(30, 30, 30)
        draw(g, "احفظ الورقة دي في مكان آمن.", 320, 24f, true)
        draw(g, "الكود ده بيرجّعلك كود الدخول بتاعك لو نسيتَه.", 360, 22f, false)
        draw(g, "بيشتغل على الجهاز ده بس، وبيتبدّل بعد أول استخدام.", 398, 22f, false)

        g.color = Color(180, 60, 60)
        draw(g, "لو ضاع: مفيش طريقة نرجّعه. فيه مسار تاني من السيرفر.", 450, 22f, true)

        g.color = Color(120, 120, 120)
        g.drawLine(36, 490, W - 36, 490)
        g.color = Color(30, 30, 30)
        // بصمة الجهاز اللاتينية جنب العربي بتطلع مربعات في الرسم، فالكارت مكتوب عربي + التاريخ بس
        draw(g, date, 546, 20f, false)
        g.dispose()
        return img
    }

    /** بيحفظ الكارت PNG — على الديسكتوب لو موجود، وإلا جنب بيانات المحل */
    fun save(img: BufferedImage, dir: File): File? = try {
        val desk = File(System.getProperty("user.home") ?: ".", "Desktop")
        val target = if (desk.isDirectory) desk else dir
        target.mkdirs()
        val f = File(target, "recovery-code-" + System.currentTimeMillis() + ".png")
        ImageIO.write(img, "png", f)
        f
    } catch (t: Throwable) { null }
}
