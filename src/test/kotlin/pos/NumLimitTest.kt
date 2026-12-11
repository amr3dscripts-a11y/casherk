package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** حدود الأرقام: كمية/سعر/خصم/مدفوع سالب أو مش منطقي = مفيش فاتورة، ورسالة واضحة للكاشير */
class NumLimitTest {
    private fun store(): Store = Store(Files.createTempDirectory("numlimit").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    @Test fun negativePriceIsRefusedWithAMessage() {
        val s = store(); val m = manager(s)
        val it = s.addItem("كفر", "كفرات", 100.0, 60.0, "2026-01-01", 10, 1)
        val lines = listOf(SaleLine(it.id, it.name, -50.0, 1))
        val msg = s.sellNumProblem(lines)
        assertNotNull(msg, "السعر السالب لازم يترفض")
        assertEquals(0L, s.sell(lines, m, null, Pay.CASH, 100.0), "مفيش فاتورة بسعر سالب")
    }

    @Test fun zeroOrNegativeQuantityIsRefused() {
        val s = store()
        val it = s.addItem("كفر", "كفرات", 100.0, 60.0, "2026-01-01", 10, 1)
        assertNotNull(s.sellNumProblem(listOf(SaleLine(it.id, it.name, 100.0, 0))), "كمية صفر مرفوضة")
        assertNotNull(s.sellNumProblem(listOf(SaleLine(it.id, it.name, 100.0, -2))), "كمية سالبة مرفوضة")
    }

    @Test fun negativeMoneyFieldsAreRefused() {
        val s = store()
        val it = s.addItem("كفر", "كفرات", 100.0, 60.0, "2026-01-01", 10, 1)
        val lines = listOf(SaleLine(it.id, it.name, 100.0, 1))
        assertNotNull(s.sellNumProblem(lines, discount = -5.0), "خصم سالب مرفوض")
        assertNotNull(s.sellNumProblem(lines, paid = -1.0), "مدفوع سالب مرفوض")
        assertNotNull(s.sellNumProblem(lines, owed = -1.0), "آجل سالب مرفوض")
        assertNotNull(s.sellNumProblem(lines, service = -1.0), "رسوم سالبة مرفوضة")
        assertNull(s.sellNumProblem(lines, paid = 100.0), "الأرقام السليمة بتعدي")
    }

    @Test fun impossibleNumberIsRefused() {
        val s = store()
        val it = s.addItem("كفر", "كفرات", 100.0, 60.0, "2026-01-01", 10, 1)
        assertNotNull(s.sellNumProblem(listOf(SaleLine(it.id, it.name, Double.NaN, 1))), "NaN مرفوض")
        assertNotNull(s.sellNumProblem(listOf(SaleLine(it.id, it.name, 2_000_000_000.0, 1))), "أكبر من مليار مرفوض")
    }
}
