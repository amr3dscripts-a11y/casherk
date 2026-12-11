package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** الأرقام المستحيلة (NaN/إنفينيتي/ضخمة) بترفض برسالة، مش بتتحفظ */
class BadNumTest {
    private fun store(): Store = Store(Files.createTempDirectory("badnum").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    @Test fun saleWithImpossibleNumbersIsRefused() {
        val s = store(); val m = manager(s)
        s.startShift(m, 0.0)
        s.addItem("شاي", "مشروبات", 10.0, 5.0, "2026-01-01", 100, 1)
        val it0 = s.db.items.first()
        val n = s.db.invoices.size
        assertEquals(0L, s.sell(listOf(SaleLine(it0.id, it0.name, Double.NaN, 1)), seller = m, stockAlreadyOut = true))
        assertEquals(0L, s.sell(listOf(SaleLine(it0.id, it0.name, Double.POSITIVE_INFINITY, 1)), seller = m, stockAlreadyOut = true))
        assertEquals(0L, s.sell(listOf(SaleLine(it0.id, it0.name, 1e12, 1)), seller = m, stockAlreadyOut = true))
        assertEquals(n, s.db.invoices.size, "مفيش فاتورة اتحفظت بأرقام مستحيلة")
        assertTrue(s.sell(listOf(SaleLine(it0.id, it0.name, 10.0, 1)), seller = m, stockAlreadyOut = true) > 0, "البيع العادي شغال")
    }

    @Test fun collectionsAndChequesRefuseImpossibleAmounts() {
        val s = store(); val m = manager(s)
        val c = Customer("c1", "أحمد", "0100", 0.0, "", 0); s.upsertCustomer(c)
        s.startShift(m, 0.0)
        s.sell(listOf(SaleLine("i1", "شاشة", 1000.0, 1)), seller = m, method = Pay.CREDIT, customerId = c.id, owed = 1000.0, stockAlreadyOut = true)
        assertNotNull(s.collect(c.id, Double.NaN, Pay.CASH, m), "تحصيل NaN مرفوض")
        assertNotNull(s.collect(c.id, 1e12, Pay.CASH, m), "تحصيل ضخم مرفوض")
        assertEquals(1000.0, Math.round(s.balanceOf(c.id) * 100.0) / 100.0, "الرصيد ما اتغيرش")
        assertNotNull(s.chequeReceive("1", c.id, "", Double.NaN, "2026-12-01", m).second, "شيك NaN مرفوض")
        assertNotNull(s.chequeReceive("2", c.id, "", Double.POSITIVE_INFINITY, "2026-12-01", m).second, "شيك إنفينيتي مرفوض")
        assertTrue(s.db.cheques.isEmpty(), "مفيش شيك اتحفظ")
    }
}
