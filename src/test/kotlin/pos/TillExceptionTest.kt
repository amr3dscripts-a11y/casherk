package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * الصنف اللي الكاشير بيعمله من شاشة البيع (tillCreated) بيتاع من غير رصيد — لكن الاستثناء ده
 * لازم يخلص أول ما يبقى له رصيد حقيقي، وبعدها يخضع لقواعد المخزون العادية وتظهر عليه «خلص».
 */
class TillExceptionTest {

    private fun store(): Store = Store(Files.createTempDirectory("till").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    private fun line(it: Item, n: Int) = SaleLine(it.id, it.name, it.salePrice, n)

    @Test
    fun quickAddItemSellsWithoutStockFirstTime() {
        val s = store()
        val made = s.addItem("شيبسي", "بقالة", 10.0, 0.0, today(), 0, 0, tillCreated = true)
        assertTrue(made.tillCreated, "الصنف اللي بيتعمل من الكاشير لازم ياخد العلامة")
        assertNull(s.stockSaleProblem(listOf(line(made, 1))), "البيعة الأولى من غير رصيد لازم تعدي")
    }

    @Test
    fun receivingStockEndsTheExceptionForGood() {
        val s = store()
        val made = s.addItem("شيبسي", "بقالة", 10.0, 0.0, today(), 0, 0, tillCreated = true)
        s.restock(made.id, 5)
        val after = s.db.items.first { it.id == made.id }
        assertFalse(after.tillCreated, "أول استلام بضاعة لازم يشيل العلامة من الصنف نفسه")
        assertEquals(5, after.qty, "الرصيد بقى 5")
        assertNotNull(s.stockSaleProblem(listOf(line(after, 6))), "بعد كده مفيش بيع أكتر من الرصيد")
        assertNull(s.stockSaleProblem(listOf(line(after, 5))), "وبيع الرصيد كله لسه مسموح")
    }

    @Test
    fun afterStockIsSoldOutItShowsAsFinishedAndBlocksMore() {
        val s = store()
        val m = manager(s)
        val made = s.addItem("شيبسي", "بقالة", 10.0, 0.0, today(), 0, 0, tillCreated = true)
        s.restock(made.id, 5)
        val it1 = s.db.items.first { it.id == made.id }
        val id = s.sell(listOf(line(it1, 5)), seller = m, method = Pay.CASH)
        assertTrue(id > 0, "الفاتورة لازم تتسجل")
        val done = s.db.items.first { it.id == made.id }
        assertEquals(0, done.qty, "الرصيد خلص")
        assertFalse(done.tillCreated, "العلامة اتشالت خلاص")
        // نفس شرط «خلص» في الكارت (SaleDesign): have <= 0 && !noStock && !tillCreated
        assertTrue(done.qty <= 0 && !done.noStock && !done.tillCreated, "الصنف لازم يبان «خلص»")
        assertNotNull(s.stockSaleProblem(listOf(line(done, 1))), "مفيش بيع زيادة بعد ما خلص")
    }

    @Test
    fun manualQuantityEditAlsoEndsIt() {
        val s = store()
        val made = s.addItem("شيبسي", "بقالة", 10.0, 0.0, today(), 0, 0, tillCreated = true)
        s.upsertItem(s.db.items.first { it.id == made.id }.copy(qty = 3))
        assertFalse(s.db.items.first { it.id == made.id }.tillCreated, "تعديل الكمية بيشيل العلامة كمان")
    }
}
