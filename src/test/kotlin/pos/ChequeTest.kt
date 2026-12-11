package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * الشيك مش كاش (قاعدة أمر):
 * رصيد العميل ماينقصش غير عند التحصيل، والدرج مايتأثرش غير عند التحصيل،
 * والارتجاع بيرجّع الرصيد والفلوس، والشيك المستقبلي مايتحصلش قبل تاريخه.
 */
class ChequeTest {
    private fun store(): Store = Store(Files.createTempDirectory("cheque").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    /** عميل عليه ١٠٠٠ ج.م من فاتورة آجلة */
    private fun debt(s: Store, m: User, total: Double = 1000.0): Customer {
        val c = Customer("c1", "أحمد", "0100", 0.0, "", 0)
        s.upsertCustomer(c)
        s.startShift(m, 0.0)
        val inv = s.sell(listOf(SaleLine("i1", "شاشة", total, 1)), seller = m, method = Pay.CREDIT,
            customerId = c.id, owed = total, stockAlreadyOut = true)
        assertTrue(inv > 0, "الفاتورة الآجلة المفروض تتعمل")
        assertEquals(total, Math.round(s.balanceOf(c.id) * 100.0) / 100.0, "الرصيد = الفاتورة")
        return c
    }

    private fun cashIn(s: Store): Double = Math.round(s.collectedVia(Pay.CASH) * 100.0) / 100.0

    // ١) سيناريو أمر بالحرف: ١٠٠٠ عليه، دفع شيك ٥٠٠
    @Test fun chequeIsNotCashUntilCollected() {
        val s = store(); val m = manager(s)
        val c = debt(s, m)
        val (id, err) = s.chequeReceive("12345", c.id, "الأهلي", 500.0, "2026-12-01", m)
        assertNull(err, "الشيك المفروض يتستلم: $err")
        // قبل التحصيل: الرصيد زي ما هو، والدرج ما اتغيرش، والشيك تحت التحصيل
        assertEquals(1000.0, s.balanceOf(c.id), "الرصيد ماينقصش عند الاستلام")
        assertEquals(0.0, cashIn(s), "مفيش كاش في الدرج قبل التحصيل")
        assertEquals(500.0, s.chequesPendingTotal(), "الشيك بيتسجل تحت التحصيل")
        assertEquals("received", s.chequeById(id)!!.state)

        // التحصيل: الرصيد ينقص ٥٠٠ والدرج يزيد ٥٠٠
        assertNull(s.chequeCollect(id, 500.0, m, at = "2026-12-01"), "التحصيل المفروض يتم")
        assertEquals(500.0, s.balanceOf(c.id), "بعد التحصيل الرصيد ٥٠٠")
        assertEquals(500.0, cashIn(s), "الخزنة +٥٠٠ بعد التحصيل")
        assertEquals(0.0, s.chequesPendingTotal(), "مفيش شيكات تحت التحصيل")
        assertEquals("collected", s.chequeById(id)!!.state)
        assertTrue(s.chequeById(id)!!.log.size >= 2, "كل خطوة مسجلة في سجل الشيك")
    }

    // ٢) شيك مرتجع: الرصيد يرجع ١٠٠٠ والفلوس تخرج من الدرج، والرسوم بند لوحده
    @Test fun bouncePutsEverythingBack() {
        val s = store(); val m = manager(s)
        val c = debt(s, m)
        val (id, _) = s.chequeReceive("777", c.id, "مصر", 500.0, "2026-12-01", m)
        assertNull(s.chequeCollect(id, 500.0, m, at = "2026-12-02"))
        assertEquals(500.0, s.balanceOf(c.id)); assertEquals(500.0, cashIn(s))
        assertNull(s.chequeBounce(id, "رصيد غير كافي", 25.0, m), "الارتجاع المفروض يتم")
        assertEquals(1025.0, Math.round(s.balanceOf(c.id) * 100.0) / 100.0, "الرصيد رجع ١٠٠٠ + رسوم ٢٥")
        assertEquals(0.0, cashIn(s), "الفلوس خرجت من الدرج")
        val ch = s.chequeById(id)!!
        assertEquals("bounced", ch.state); assertEquals(25.0, ch.bounceFee)
        assertTrue(ch.log.any { it.action == "bounce" }, "الارتجاع مسجل بسببه")
    }

    // ٣) شيك بتاريخ مستقبلي مايتحصلش قبل تاريخه، والتحصيل الجزئي بيفضل تحت التحصيل
    @Test fun futureChequeAndPartialCollection() {
        val s = store(); val m = manager(s)
        val c = debt(s, m)
        val (id, _) = s.chequeReceive("900", c.id, "القاهرة", 500.0, "2026-12-20", m)
        assertNotNull(s.chequeCollect(id, 500.0, m, at = "2026-12-10"), "مايتحصلش قبل الاستحقاق")
        assertEquals(1000.0, s.balanceOf(c.id), "الرصيد ما اتغيرش بعد الرفض")
        assertNull(s.chequeCollect(id, 200.0, m, at = "2026-12-20"), "التحصيل الجزئي المفروض يتم")
        assertEquals(800.0, s.balanceOf(c.id), "نقص ٢٠٠ بس")
        assertEquals(200.0, cashIn(s))
        assertEquals("received", s.chequeById(id)!!.state, "لسه تحت التحصيل")
        assertEquals(300.0, s.chequesPendingTotal(), "الباقي ٣٠٠ تحت التحصيل")
        assertNull(s.chequeCollect(id, 300.0, m, at = "2026-12-21"))
        assertEquals(500.0, s.balanceOf(c.id)); assertEquals("collected", s.chequeById(id)!!.state)
    }

    // ٤) الشيك البديل: القديم يتقفل والجديد يمسك نفس المبلغ، ومفيش تحصيل مزدوج
    @Test fun replacementKeepsOneLiveCheque() {
        val s = store(); val m = manager(s)
        val c = debt(s, m)
        val (id, _) = s.chequeReceive("111", c.id, "الأهلي", 500.0, "2026-12-01", m)
        val (nid, err) = s.chequeReplace(id, "222", "2027-01-15", m)
        assertNull(err, "التبديل المفروض يتم: $err")
        assertEquals("replaced", s.chequeById(id)!!.state)
        assertEquals(id, s.chequeById(nid)!!.replacementOf)
        assertEquals(500.0, s.chequesPendingTotal(), "شيك واحد بس تحت التحصيل")
        assertNotNull(s.chequeCollect(id, 500.0, m, at = "2027-01-20"), "الشيك المتبدل مايتحصلش")
        assertNull(s.chequeCollect(nid, 500.0, m, at = "2027-01-20"))
        assertEquals(500.0, s.balanceOf(c.id))
    }

    // ٥) المتأخر بيتعرف من تاريخ الاستحقاق، والصلاحية بتمنع الاستلام
    @Test fun overdueIsFoundAndPermissionIsChecked() {
        val s = store(); val m = manager(s)
        val c = debt(s, m)
        val emp = User("e1", "موظف", "employee", "2222", "emp"); s.upsertUser(emp)
        val (id, _) = s.chequeReceive("333", c.id, "", 500.0, "2026-12-01", m)
        assertTrue(s.chequesOverdue("2026-12-05").any { it.id == id }, "الشيك متأخر")
        assertTrue(s.chequesOverdue("2026-11-30").none { it.id == id }, "لسه مش متأخر")
        assertNotNull(s.chequeReceive("444", c.id, "", 100.0, "2026-12-01", emp), "الموظف من غير صلاحية مايستلمش شيك")
        assertNotNull(s.chequeCollect(id, 100.0, emp), "ومايحصّلش")
        assertNotNull(s.chequeReceive("", c.id, "", 100.0, "2026-12-01", m), "رقم الشيك إلزامي")
        assertNotNull(s.chequeReceive("555", c.id, "", 0.0, "2026-12-01", m), "مبلغ صفر مرفوض")
    }
}
