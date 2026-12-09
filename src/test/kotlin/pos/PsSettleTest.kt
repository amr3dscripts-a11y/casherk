package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * تحصيل جلسة البلايستيشن: فاتورة واحدة، خصم بالنسبة بسقفه، آجل لازم عميل، ومفيش تحصيل مرتين.
 * التحصيل بيمشي على sell() نفسه، فالأرقام هنا هي نفسها اللي بتدخل الدرج والتقرير.
 * بنود الجلسة بتنزل من المخزون وقت ما تتحط على الجهاز، فالقفل مايخصمش تاني.
 */
class PsSettleTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("pssettle").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    private fun shop(s: Store): PsDevice {
        s.psSaveDevice(PsDevice(id = 0, name = "جهاز 1", kind = "PS5", singleRate = 20.0, multiRate = 30.0))
        return s.db.psDevices.first()
    }

    // ١) كاش مع خصم ١٠٪: فاتورة واحدة، المدفوع = الإجمالي بعد الخصم، والدرج بنفس المبلغ، والمخزون مايتخصمش مرتين
    @Test fun cashWithDiscountWritesOneInvoiceAndDrawerTxn() {
        val s = newStore(); val m = manager(s); s.startShift(m, 0.0)
        val dev = shop(s)
        val tea = s.addItem("شاي", "بقالة", 20.0, 10.0, "2026-01-01", 10, 1)
        val sid = s.psStart(dev, false, m.name, tier = "single")
        assertTrue(sid > 0, "الجلسة ما بدأتش")
        assertNull(s.psAddItem(sid, tea.id), "الصنف مااتحطش على الجلسة")
        assertEquals(9, s.db.items.first { it.id == tea.id }.qty, "المخزون ماينقصش وقت الإضافة")
        val (inv, err) = s.psSettle(sid, Pay.CASH, discountPct = 10.0, by = m)
        assertNull(err, err ?: "")
        assertTrue(inv > 0)
        val invoice = s.db.invoices.first { it.id == inv }
        assertEquals(18.0, invoice.total, 0.01)     // ٢٠ ج.م − ١٠٪
        assertEquals(18.0, invoice.paid, 0.01)
        assertEquals(2.0, invoice.discount, 0.01)
        assertEquals("playstation", invoice.source)
        val txn = s.db.txns.last { it.invoiceId == inv }
        assertEquals(18.0, txn.amount, 0.01)
        val sess = s.db.psSessions.first { it.id == sid }
        assertFalse(sess.open)
        assertEquals(inv, sess.invoiceId)
        assertEquals(9, s.db.items.first { it.id == tea.id }.qty, "القفل خصم من المخزون تاني")
    }

    // ٢) آجل من غير عميل: مرفوض برسالة، ومفيش فاتورة ولا فلوس ولا قفل للجلسة
    @Test fun creditWithoutCustomerIsRefusedAndWritesNothing() {
        val s = newStore(); val m = manager(s); s.startShift(m, 0.0)
        val dev = shop(s)
        val tea = s.addItem("شاي", "بقالة", 20.0, 10.0, "2026-01-01", 10, 1)
        val sid = s.psStart(dev, false, m.name, tier = "single")
        s.psAddItem(sid, tea.id)
        val (inv, err) = s.psSettle(sid, Pay.CREDIT, by = m)
        assertEquals(0L, inv)
        assertTrue(err != null && err.contains("آجل"), err ?: "")
        assertTrue(s.db.invoices.isEmpty(), "اتعملت فاتورة والآجل مرفوض")
        assertTrue(s.db.txns.isEmpty(), "دخلت فلوس الدرج والآجل مرفوض")
        assertTrue(s.db.psSessions.first { it.id == sid }.open, "الجلسة اتقفلت والتحصيل مرفوض")
    }

    // ٣) خصم فوق السقف: مرفوض وبيقول السقف كام
    @Test fun discountAboveCapIsRefused() {
        val s = newStore(); val m = manager(s); s.startShift(m, 0.0)
        s.updateSettings { it.copy(psDiscountCapPct = 5.0) }
        val dev = shop(s)
        val tea = s.addItem("شاي", "بقالة", 20.0, 10.0, "2026-01-01", 10, 1)
        val sid = s.psStart(dev, false, m.name, tier = "single")
        s.psAddItem(sid, tea.id)
        val (inv, err) = s.psSettle(sid, Pay.CASH, discountPct = 20.0, by = m)
        assertEquals(0L, inv)
        assertTrue(err != null && err.contains("السقف"), err ?: "")
        assertTrue(s.db.invoices.isEmpty())
        assertTrue(s.db.psSessions.first { it.id == sid }.open)
    }

    // ٤) نفس الجلسة ما بتتحصلش مرتين
    @Test fun settlingTwiceIsRefused() {
        val s = newStore(); val m = manager(s); s.startShift(m, 0.0)
        val dev = shop(s)
        val tea = s.addItem("شاي", "بقالة", 20.0, 10.0, "2026-01-01", 10, 1)
        val sid = s.psStart(dev, false, m.name, tier = "single")
        s.psAddItem(sid, tea.id)
        val first = s.psSettle(sid, Pay.CASH, by = m)
        assertNull(first.second, first.second ?: "")
        val second = s.psSettle(sid, Pay.CASH, by = m)
        assertEquals(0L, second.first)
        val msg = second.second ?: ""
        assertTrue(msg.contains("مقفولة") || msg.contains("فاتورة"), msg)
        assertEquals(1, s.db.invoices.size, "اتعملت أكتر من فاتورة لنفس الجلسة")
    }

    // ٥) رقم تحويل متكرر: الفاتورة التانية بترفض وبتقول رقم الفاتورة الأولى
    @Test fun duplicateTransferNumberIsRefused() {
        val s = newStore(); val m = manager(s); s.startShift(m, 0.0)
        val dev = shop(s)
        val tea = s.addItem("شاي", "بقالة", 20.0, 10.0, "2026-01-01", 10, 1)
        val sid1 = s.psStart(dev, false, m.name, tier = "single")
        s.psAddItem(sid1, tea.id)
        val first = s.psSettle(sid1, Pay.VODAFONE, splits = listOf(PayPart(Pay.VODAFONE, 20.0, 0.0, "T-9911")), by = m)
        assertNull(first.second, first.second ?: "")
        val inv1 = s.db.invoices.first { it.id == first.first }
        assertEquals("T-9911", inv1.parts.first().ref, "رقم التحويل مااتحفظش على الفاتورة")

        val dev2 = s.db.psDevices.first()
        val sid2 = s.psStart(dev2, false, m.name, tier = "single")
        s.psAddItem(sid2, tea.id)
        val second = s.psSettle(sid2, Pay.VODAFONE, splits = listOf(PayPart(Pay.VODAFONE, 20.0, 0.0, "T-9911")), by = m)
        assertEquals(0L, second.first)
        val msg = second.second ?: ""
        assertTrue(msg.contains("متسجل قبل كده"), msg)
        assertTrue(msg.contains(first.first.toString()), msg)
        assertEquals(1, s.db.invoices.size, "اتعملت فاتورة برقم تحويل مكرر")
        assertTrue(s.db.psSessions.first { it.id == sid2 }.open, "الجلسة اتقفلت والرقم مرفوض")
    }
}
