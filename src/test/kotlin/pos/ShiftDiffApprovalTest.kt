package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * حد الفرق في الدرج: فوق الحد، قفلة الوردية محتاجة موافقة شخص تاني بكوده،
 * والموافقة بتتسجل في سجل الاستثناءات. صفر = مفيش حد (السلوك القديم بالظبط).
 */
class ShiftDiffApprovalTest {

    private fun store(): Store = Store(Files.createTempDirectory("shiftdiff").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
    private fun cashier(s: Store) = User("e1", "منى", "employee", "2222", "emp").also { s.upsertUser(it) }

    /** وردية فيها بيع كاش ١٠٠ على فكة ٢٠٠ ⇒ المتوقع ٣٠٠ */
    private fun shiftWithCash(s: Store, u: User) {
        val it0 = s.addItem("لبن", "ألبان وأجبان", 20.0, 15.0, "", 50, 5)
        s.startShift(u, 200.0)
        s.sell(listOf(SaleLine(it0.id, it0.name, 20.0, 5)), u, null, Pay.CASH, 100.0)
    }

    // sd1) حد صفر = مفيش حد: قفلة بفرق كبير بتمشي بسبب مكتوب بس، ومن غير أي استثناء
    @Test fun zeroLimitKeepsTheOldBehaviour() {
        val s = store(); val e = cashier(s)
        shiftWithCash(s, e)
        assertEquals(0.0, s.db.settings.shiftDiffLimit, "الحد الافتراضي صفر")
        assertNull(s.shiftCloseProblem(e, 380.0, "عجز في العدّ"), "من غير حد: السبب يكفي")
        assertNotNull(s.closeShift(e, 380.0, note = "عجز في العدّ"), "الوردية بتتقفل")
        assertTrue(s.exceptionList("shift_diff").isEmpty(), "من غير حد مفيش استثناء يتسجل")
    }

    // sd2) فوق الحد من غير موافقة = مرفوض، والرسالة بتقول إنها محتاجة شخص تاني
    @Test fun aboveLimitNeedsSecondPerson() {
        val s = store(); val e = cashier(s); val m = manager(s)
        shiftWithCash(s, e)
        assertTrue(s.setShiftDiffLimit(50.0))
        val msg = s.shiftCloseProblem(e, 380.0, "عجز في العدّ")
        assertNotNull(msg, "فرق ٨٠ فوق حد ٥٠ لازم يترفض")
        assertTrue(msg!!.contains("محتاج موافقة شخص تاني"), "الرسالة بتوضح المطلوب: $msg")
        assertTrue(msg.none { it.isDigit() }, "الموظف يشوف طلب الموافقة من غير ما يظهر الرقم")
        assertNull(s.closeShift(e, 380.0, note = "عجز في العدّ"), "من غير موافقة مفيش قفلة")
        assertTrue(s.db.shifts.none { it.closed }, "الوردية لسه مفتوحة")

        // موافقة صاحب الوردية نفسه مرفوضة
        assertNotNull(s.shiftCloseProblem(e, 380.0, "عجز في العدّ", e), "مينفعش توافق على ورديتك")

        // موافقة المدير: القفلة تتم، والاستثناء يتسجل باسمه
        val done = s.closeShift(e, 380.0, note = "عجز في العدّ", approver = m)
        assertNotNull(done, "بموافقة المدير الوردية بتتقفل")
        assertEquals(80.0, Math.round(done!!.variance * 100.0) / 100.0, "الفرق مسجل على الوردية")
        val ex = s.exceptionList("shift_diff")
        assertEquals(1, ex.size, "استثناء واحد في السجل")
        assertEquals("منى", ex[0].askedBy, "مين طلب")
        assertEquals("مدير", ex[0].approvedBy, "مين وافق")
        assertEquals(300.0, ex[0].before, "المتوقع قبل")
        assertEquals(380.0, ex[0].after, "اللي اتعدّ")
        assertEquals("عجز في العدّ", ex[0].reason, "السبب")
    }

    // sd3) فرق أقل من الحد: بيمشي بسبب مكتوب، ومفيش استثناء ولا موافقة مطلوبة
    @Test fun underLimitClosesWithReasonOnly() {
        val s = store(); val e = cashier(s)
        shiftWithCash(s, e)
        assertTrue(s.setShiftDiffLimit(50.0))
        assertNull(s.shiftCloseProblem(e, 330.0, "زيادة بسيطة"), "فرق ٣٠ تحت حد ٥٠")
        assertNotNull(s.closeShift(e, 330.0, note = "زيادة بسيطة"))
        assertTrue(s.exceptionList("shift_diff").isEmpty(), "تحت الحد مفيش استثناء")
    }
}
