package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** ترحيل الباقي: مفيش تقريب، والفكة إما رصيد على العميل أو معلّقة على المحل، وبتظهر في التقفيل */
class ChangeCarryTest {
    private fun store(): Store = Store(Files.createTempDirectory("carry").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
    private fun employee(s: Store) = User("e1", "موظف", "employee", "2222", "cashier").also { s.upsertUser(it) }
    private fun item(s: Store, price: Double = 33.35): Item = s.addItem("صنف", "أخرى", price, 20.0, "2026-01-01", 50, 0)
    private fun customer(s: Store) = s.newCustomer("عميل تجربة", "01000000000")

    // ch1) مفيش تقريب: الباقي بالقرش بالظبط، والفاتورة بتسجل الفكة اللي رجعت فعلًا
    @Test fun changeIsExactToThePiastre() {
        val s = store(); val m = manager(s)
        s.startShift(m, 0.0)
        val it0 = item(s, 33.35)
        val inv = s.sell(listOf(SaleLine(it0.id, it0.name, 33.35, 1)), m, null, Pay.CASH, 50.0)
        assertTrue(inv > 0)
        val i = s.db.invoices.first { it.id == inv }
        assertEquals(33.35, i.total)
        assertEquals(16.65, i.changeGiven)      // مش ١٦.٥ ولا ١٧
        // نفس الشيء لما الباقي يترحّل: بيتسجل بالقرش بالظبط
        val inv2 = s.sell(listOf(SaleLine(it0.id, it0.name, 33.35, 1)), m, null, Pay.CASH, 50.0, changeGiven = 0.0)
        assertTrue(inv2 > 0)
        assertEquals(0.0, s.db.invoices.first { it.id == inv2 }.changeGiven)
        assertNull(s.carryChange(inv2, 16.654, "pending", "", m))
        assertEquals(16.65, s.changeCarrySummary().pending)
    }

    // ch2) رصيد على العميل: بيدخل حسابه، وبيتسجل في ترحيل الباقي
    @Test fun creditCarryGoesToTheCustomerBalance() {
        val s = store(); val m = manager(s)
        s.startShift(m, 0.0)
        val it0 = item(s, 33.35)
        val c = customer(s)
        val inv = s.sell(listOf(SaleLine(it0.id, it0.name, 33.35, 1)), m, null, Pay.CASH, 50.0, customerId = c.id, changeGiven = 0.0)
        assertTrue(inv > 0)
        assertEquals("اختار العميل اللي هيتسجل باسمه الرصيد", s.carryChange(inv, 16.65, "credit", "", m))
        assertNull(s.carryChange(inv, 16.65, "credit", c.id, m))
        assertEquals(16.65, s.custCredit(c.id))
        val row = s.changeCarries().first { it.invoiceId == inv }
        assertEquals("credit", row.kind)
        assertEquals(16.65, row.amount)
        assertEquals("مدير", row.byName)
        assertEquals(16.65, s.changeCarrySummary().credit)
        assertEquals(0.0, s.changeCarrySummary().pending)
    }

    // ch3) معلّق على المحل: من غير عميل، والفلوس بتفضل في الدرج لحد ما تتسلّم
    @Test fun pendingCarryStaysInTheDrawer() {
        val s = store(); val m = manager(s)
        s.startShift(m, 0.0)
        val it0 = item(s, 33.35)
        val inv = s.sell(listOf(SaleLine(it0.id, it0.name, 33.35, 1)), m, null, Pay.CASH, 50.0, changeGiven = 0.0)
        assertTrue(inv > 0)
        val before = s.drawerNow()
        assertEquals(33.35, before)                  // الدرج لسه بيحسب إجمالي الفاتورة
        assertNull(s.carryChange(inv, 16.65, "pending", "", m))
        val row = s.pendingChangeCarries().first { it.invoiceId == inv }
        assertEquals("pending", row.kind)
        assertTrue(!row.settled)
        assertEquals(16.65, s.changeCarrySummary().pending)
        assertEquals(50.0, s.drawerNow())            // الفكة المعلّقة بقت فلوس في الدرج، مش حق المحل
        assertEquals(1, s.changeCarrySummary().pendingCount)
    }

    // ch4) تسليم الفكة المعلّقة: لازم صلاحية العملاء، مرة واحدة بس، وبتخرج من الدرج
    @Test fun settlingThePendingChangeLeavesTheDrawer() {
        val s = store(); val m = manager(s)
        s.startShift(m, 0.0)
        val e = employee(s)
        val it0 = item(s, 33.35)
        val inv = s.sell(listOf(SaleLine(it0.id, it0.name, 33.35, 1)), m, null, Pay.CASH, 50.0, changeGiven = 0.0)
        assertNull(s.carryChange(inv, 16.65, "pending", "", m))
        val row = s.pendingChangeCarries().first { it.invoiceId == inv }
        assertEquals("تسليم الفكة المعلّقة مش مسموحلك — كلم المدير", s.settleChangeCarry(row.id, e))
        assertNull(s.settleChangeCarry(row.id, m))
        assertEquals(33.35, s.drawerNow())
        assertTrue(s.pendingChangeCarries().isEmpty())
        assertEquals(16.65, s.changeCarrySummary().settled)
        assertEquals("الترحيل ده اتسلّم قبل كده", s.settleChangeCarry(row.id, m))
        // حركة الدرج مسجلة: تسليم فكة معلّقة بالسالب
        val mv = s.drawerMoves(today()).filter { it.kind == "تسليم فكة معلّقة" }
        assertEquals(1, mv.size)
        assertEquals(-16.65, mv.first().amount)
        assertEquals("مدير", mv.first().person)
    }

    // ch5) في التقفيل: الفكة المعلّقة بتظهر كالتزام، والمتوقع مايتغيّرش غير لما تتسلّم
    @Test fun theCloseShowsThePendingChange() {
        val s = store(); val m = manager(s)
        assertNull(s.startShift(m, 0.0))
        val sh = s.openShiftOf(m)
        assertNotNull(sh)
        val it0 = item(s, 33.35)
        val inv = s.sell(listOf(SaleLine(it0.id, it0.name, 33.35, 1)), m, null, Pay.CASH, 50.0, changeGiven = 0.0)
        assertNull(s.carryChange(inv, 16.65, "pending", "", m))
        val f1 = s.shiftFigures(sh.startTs, "9999-12-31T23:59:59", 0.0)
        assertEquals(50.0, f1.expected)
        val row = s.pendingChangeCarries().first()
        assertNull(s.settleChangeCarry(row.id, m))
        val f2 = s.shiftFigures(sh.startTs, "9999-12-31T23:59:59", 0.0)
        assertEquals(33.35, f2.expected)
        assertTrue(s.changeCarrySummary().any)
    }
}
