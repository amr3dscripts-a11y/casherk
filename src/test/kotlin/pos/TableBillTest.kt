package pos

import pos.data.SaleLine
import pos.data.Store
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import java.nio.file.Files

/**
 * «الحساب» على الطاولة (restaurant-01): العميل بيطلب الحساب فالحالة تبقى «في الحساب».
 * القاعدة اللي التست بيثبتها: الحساب بيتشال لوحده لما الطلب يتغيّر (صنف جديد)،
 * ويفضل زي ما هو لو الحفظ حصل بنفس الأسطر (فتح الشاشة وطباعة مش بيغيّروا الحالة).
 */
class TableBillTest {

    private fun store(): Store = Store(Files.createTempDirectory("bill").toFile())
    private fun line(qty: Int) = SaleLine(itemId = "i1", name = "شاي", price = 25.0, qty = qty)

    @Test
    fun newOrderHasNoBill() {
        val s = store()
        s.saveTableOrder(3, listOf(line(2)))
        assertEquals("", s.orderOf(3)!!.billAt)
    }

    @Test
    fun markBillStampsTheTable() {
        val s = store()
        s.saveTableOrder(3, listOf(line(2)))
        s.markTableBill(3)
        assertTrue(s.orderOf(3)!!.billAt.isNotBlank())
    }

    @Test
    fun savingTheSameLinesKeepsTheBill() {
        val s = store()
        s.saveTableOrder(3, listOf(line(2)))
        s.markTableBill(3)
        val stamp = s.orderOf(3)!!.billAt
        s.saveTableOrder(3, listOf(line(2)))
        assertEquals(stamp, s.orderOf(3)!!.billAt)
    }

    @Test
    fun addingAnItemClearsTheBill() {
        val s = store()
        s.saveTableOrder(3, listOf(line(2)))
        s.markTableBill(3)
        s.saveTableOrder(3, listOf(line(3)))
        assertEquals("", s.orderOf(3)!!.billAt)
    }

    @Test
    fun otherTablesAreNotTouched() {
        val s = store()
        s.saveTableOrder(3, listOf(line(1)))
        s.saveTableOrder(5, listOf(line(1)))
        s.markTableBill(3)
        assertEquals("", s.orderOf(5)!!.billAt)
    }
}
