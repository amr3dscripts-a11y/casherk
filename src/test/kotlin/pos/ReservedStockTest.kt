package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * الكميات المحجوزة: القطعة اللي في فاتورة معلقة مش متاحة للبيع التاني.
 * قبل كده فحص البيع كان بيقرا الكمية الخام، ففاتورتين في نفس الوقت يبيعوا نفس القطعة.
 */
class ReservedStockTest {

    private fun store(): Store = Store(Files.createTempDirectory("reserved").toFile())
    private fun line(it: Item, n: Int) = SaleLine(it.id, it.name, it.salePrice, n)

    @Test
    fun heldInvoiceReservesThePieces() {
        val s = store()
        val milk = s.addItem("لبن", "ألبان", 20.0, 15.0, today(), 10, 2)
        val held = s.hold(listOf(line(milk, 8)), "عميل")
        kotlin.test.assertTrue(held, "الفاتورة المعلقة لازم تتحفظ")
        // 2 بس متاحين: 3 مرفوض
        assertNotNull(s.stockSaleProblem(listOf(line(milk, 3))), "المحجوز مش متاح للفاتورة التانية")
        assertNull(s.stockSaleProblem(listOf(line(milk, 2))), "المتاح الحقيقي 2 لسه بيتباع")
    }

    @Test
    fun droppingTheHeldInvoiceFreesThePieces() {
        val s = store()
        val milk = s.addItem("لبن", "ألبان", 20.0, 15.0, today(), 10, 2)
        s.hold(listOf(line(milk, 8)), "عميل")
        val heldId = s.heldInvoices().first().id
        s.dropHeld(heldId)
        assertNull(s.stockSaleProblem(listOf(line(milk, 10))), "بعد إلغاء الحجز الـ10 قطع كلهم متاحين")
    }
}
