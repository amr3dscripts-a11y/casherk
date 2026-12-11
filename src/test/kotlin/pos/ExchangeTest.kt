package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** استبدال العميل: حركتين (مرتجع + بيع)، والفرق بس هو اللي بيتحرك في الدرج */
class ExchangeTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("exchtest").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
    private fun employee(s: Store) = User("e1", "موظف", "employee", "2222", "emp").also { s.upsertUser(it) }

    // ١) الجديد أغلى: العميل بيدفع الفرق بس، القديم بيرجع للمخزون، ومفيش كاش بيخرج من الدرج
    @Test fun pricierItemTakesOnlyTheDifference() {
        val s = newStore(); val m = manager(s); val e = employee(s)
        s.startShift(m, 1000.0)
        val a = s.addItem("تيشيرت", "رجالي", 100.0, 60.0, "2026-01-01", 10, 1)
        val b = s.addItem("جاكيت", "رجالي", 150.0, 80.0, "2026-01-01", 10, 1)
        val inv = s.sell(listOf(SaleLine(a.id, a.name, 100.0, 1)), e, method = Pay.CASH, paid = 100.0)
        assertTrue(inv > 0)
        val (newId, err) = s.exchangeItems(inv, listOf(SaleLine(a.id, a.name, 100.0, 1)),
            listOf(SaleLine(b.id, b.name, 150.0, 1)), e, Pay.CASH, 50.0)
        assertNull(err)
        assertTrue(newId > 0)
        val ni = s.db.invoices.first { it.id == newId }
        assertEquals(150.0, ni.total)
        assertEquals(100.0, ni.prepaid)   // قيمة القديم محوّلة على الفاتورة الجديدة
        assertEquals(50.0, ni.paid)       // اللي اتدفع كاش = الفرق بس
        assertEquals(10, s.db.items.first { it.id == a.id }.qty)   // القديم رجع للمخزون
        assertEquals(9, s.db.items.first { it.id == b.id }.qty)    // الجديد نزل
        val rec = s.db.returns.last()
        assertEquals(inv, rec.invoiceId)
        assertEquals(0.0, rec.refund)
        assertEquals("exchange", rec.refundMethod)
    }

    // ٢) بعد مدة الاستبدال: مفيش استبدال من غير كود مدير، والاسم بيتسجل
    @Test fun afterWindowNeedsManagerCode() {
        val dir = Files.createTempDirectory("exchtest").toFile()
        val s = Store(dir); val m = manager(s); val e = employee(s)
        s.startShift(m, 1000.0)
        val a = s.addItem("تيشيرت", "رجالي", 100.0, 60.0, "2026-01-01", 10, 1)
        val b = s.addItem("جاكيت", "رجالي", 150.0, 80.0, "2026-01-01", 10, 1)
        val inv = s.sell(listOf(SaleLine(a.id, a.name, 100.0, 1)), e, method = Pay.CASH, paid = 100.0)
        val oldTs = s.db.invoices.first { it.id == inv }.ts
        // نرجّع تاريخ الفاتورة ٣٠ يوم لورا جوه ملف المحل، ونعيد التحميل — زي فاتورة قديمة
        val f = java.io.File(dir, "shop.json")
        val raw = f.readText()
        val past = java.time.LocalDate.now().minusDays(30).toString() + oldTs.substring(10)
        val start = raw.indexOf("\"invoices\"")
        assertTrue(start > 0, "مش لاقي الفواتير في الملف")
        val head = raw.substring(0, start)
        val tail = raw.substring(start)
        val patchedTail = Regex("\"ts\"\\s*:\\s*\"" + Regex.escape(oldTs) + "\"").replaceFirst(tail, "\"ts\":\"" + past + "\"")
        assertTrue(patchedTail != tail, "مش لاقي وقت الفاتورة")
        f.writeText(head + patchedTail)
        val s2 = Store(dir)
        val (bad, err1) = s2.exchangeItems(inv, listOf(SaleLine(a.id, a.name, 100.0, 1)),
            listOf(SaleLine(b.id, b.name, 150.0, 1)), e, Pay.CASH, 50.0)
        assertEquals(0L, bad)
        assertNotNull(err1)
        val (good, err2) = s2.exchangeItems(inv, listOf(SaleLine(a.id, a.name, 100.0, 1)),
            listOf(SaleLine(b.id, b.name, 150.0, 1)), e, Pay.CASH, 50.0, managerCode = "1111")
        assertNull(err2)
        assertTrue(good > 0)
        assertEquals("مدير", s2.db.returns.last().overrideBy)
    }

    // ٣) الجديد أرخص: القديم بيتردّ زي أي مرتجع، والجديد بيتحصل بسعره — الصافي = الفرق
    @Test fun cheaperItemRefundsTheDifference() {
        val s = newStore(); val m = manager(s); val e = employee(s)
        s.startShift(m, 1000.0)
        val a = s.addItem("تيشيرت", "رجالي", 100.0, 60.0, "2026-01-01", 10, 1)
        val b = s.addItem("جاكيت", "رجالي", 150.0, 80.0, "2026-01-01", 10, 1)
        val inv = s.sell(listOf(SaleLine(b.id, b.name, 150.0, 1)), e, method = Pay.CASH, paid = 150.0)
        val (newId, err) = s.exchangeItems(inv, listOf(SaleLine(b.id, b.name, 150.0, 1)),
            listOf(SaleLine(a.id, a.name, 100.0, 1)), e, Pay.CASH, 100.0)
        assertNull(err)
        val ni = s.db.invoices.first { it.id == newId }
        assertEquals(100.0, ni.total)
        assertEquals(0.0, ni.prepaid)
        val rec = s.db.returns.last()
        assertEquals(150.0, rec.refund)
        assertEquals(Pay.CASH, rec.refundMethod)
        assertEquals(10, s.db.items.first { it.id == b.id }.qty)
        assertEquals(9, s.db.items.first { it.id == a.id }.qty)
    }
}
