package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** الطلبات المسبقة (حلويات): العربون بيدخل الدرج، الحالات بتتحرك، والإلغاء محتاج سبب وبيرجّع العربون */
class PreorderTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("preorder").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
    private fun cake(name: String, price: Double, qty: Double = 1.0) =
        PreorderLine("", name, qty, "piece", price, "٢٤ سم", 3, "شوكولاتة", "عيد ميلاد", "")

    @Test fun depositGoesToDrawerAndStatusMoves() {
        val s = newStore(); val m = manager(s)
        assertNull(s.addPreorder("منى", "0100", "2026-12-20", "18:00", listOf(cake("تورتة شوكولاتة", 300.0)), 100.0, Pay.CASH, "كتابة: عيد ميلاد", m))
        val p = s.db.preorders.first()
        assertEquals(300.0, p.total, 0.001)
        assertTrue(s.db.drawerDeposits.any { it.amount == 100.0 && it.note.contains("منى") }, "العربون ما دخلش الدرج")
        assertNull(s.setPreorderStatus(p.id, "working", m))
        assertEquals("working", s.db.preorders.first().status)
        assertNull(s.setPreorderStatus(p.id, "delivered", m))
        assertTrue(s.db.preorders.first().deliveredTs.isNotBlank(), "وقت التسليم ما اتسجلش")
        assertNotNull(s.setPreorderStatus(p.id, "ready", m), "طلب اتسلم اتحرّك تاني")
    }

    @Test fun cancelNeedsReasonAndRefundsDeposit() {
        val s = newStore(); val m = manager(s)
        s.startShift(m, 100.0)   // الدرج لازم يكون مفتوح عشان العربون الكاش يرجع منه
        assertNull(s.addPreorder("أحمد", "", "2026-12-21", "12:00", listOf(cake("بوكس بتيفور", 200.0)), 50.0, Pay.CASH, "", m))
        val p = s.db.preorders.first()
        assertNotNull(s.cancelPreorder(p.id, "  ", m), "قبل إلغاء من غير سبب")
        assertEquals("new", s.db.preorders.first().status)
        assertNull(s.cancelPreorder(p.id, "العميل غيّر رأيه", m))
        assertEquals("canceled", s.db.preorders.first().status)
        assertTrue(s.db.expenses.any { it.type == "رد عربون طلب مسبق" && it.amount == 50.0 }, "العربون ما رجعش")
    }

    @Test fun dateFormatsRoundTrip() {
        // علامة الاتجاه (LRM) قبل الأرقام ضرورية عشان التاريخ ما يظهرش مقلوب في العربي
        val lrm = "\u200E"
        assertEquals(lrm + "25-12-2026", dmy("2026-12-25"))
        assertEquals(lrm + "25-12-2026", dmy(lrm + "25-12-2026"))
        assertEquals("2026-12-09", toIsoDate("09-12-2026"))
        assertEquals("2026-12-09", toIsoDate(lrm + "09-12-2026"))
        assertEquals(lrm + "09-12-2026", fmtDate("2026-12-09"))
    }

    @Test fun refusesBadInput() {
        val s = newStore(); val m = manager(s)
        assertNotNull(s.addPreorder("", "", "", "", listOf(cake("تورتة", 100.0)), 0.0, Pay.CASH, "", m))
        assertNotNull(s.addPreorder("سارة", "", "2026-12-22", "10:00", emptyList(), 0.0, Pay.CASH, "", m))
        assertNotNull(s.addPreorder("سارة", "", "2026-12-22", "10:00", listOf(cake("تورتة", 100.0)), 150.0, Pay.CASH, "", m))
    }
}
