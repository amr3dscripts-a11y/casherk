package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * «عرض سعر» من سلة البيع: بيسجّل عرض برقم مستقل، ومابيلمسش المخزون ومابيعملش فاتورة.
 * والورقة المطبوعة بتتولد فعلًا (بنحفظها PNG عشان تتراجع بالعين).
 */
class QuoteFromCartTest {

    private fun store(): Store = Store(Files.createTempDirectory("quote").toFile())

    @Test
    fun quote_does_not_touch_stock_or_invoices() {
        val s = store()
        val it0 = s.addItem("كاميرا", "كاميرات", 890.0, 600.0, "2026-12-01", 5, 1)
        val before = s.db.items.first { it.id == it0.id }.qty
        val invBefore = s.db.invoices.size

        val q = s.quoteFromCart(listOf(SaleLine(itemId = it0.id, name = it0.name, price = 890.0, qty = 2, cost = 600.0)), by = null)

        assertTrue(q != null, "العرض لازم يتعمل")
        assertEquals(1L, q!!.no, "أول عرض رقمه ١")
        assertEquals(1780.0, q.total, "الإجمالي = ٢ × ٨٩٠")
        assertEquals(before, s.db.items.first { it.id == it0.id }.qty, "المخزون مايتغيرش")
        assertEquals(invBefore, s.db.invoices.size, "مفيش فاتورة اتقفلت")
        assertEquals(1, s.db.quotes.size, "العرض اتسجل")

        // عرض تاني بياخد رقم جديد، وسلسلة الفواتير ما بتتأثرش
        val q2 = s.quoteFromCart(listOf(SaleLine(itemId = "", name = "تركيب", price = 150.0, qty = 1)), by = null)
        assertEquals(2L, q2!!.no)
        assertEquals(0, s.db.invoices.size)
    }

    @Test
    fun printed_sheet_is_drawn() {
        val s = store()
        val q = s.quoteFromCart(
            listOf(
                SaleLine(itemId = "c1", name = "كاميرا Hikvision 2 ميجا", price = 890.0, qty = 2),
                SaleLine(itemId = "c2", name = "باقة مشروع 4 كاميرات", price = 6800.0, qty = 1),
                SaleLine(itemId = "", name = "تركيب كاميرا", price = 150.0, qty = 1)
            ),
            customerName = "مصطفى عبد الرحمن", phone = "01000000000", by = null
        )!!
        val img = pos.print.QuotePrint.sheet(q, "أسواق الخير", nowStamp(), true)
        assertTrue(img.width > 300 && img.height > 300, "الورقة لازم تترسم بحجم معقول: ${img.width}x${img.height}")
        // مسار الملف تحت مجلد التمبوري بتاع النظام — مفيش /tmp على ويندوز فالـCI كان بيفشل هنا
        val out = java.io.File(System.getProperty("java.io.tmpdir"), "quote_sheet.png")
        javax.imageio.ImageIO.write(img, "png", out)
        assertTrue(out.length() > 1000, "ملف الصورة اتكتب")
    }
}
