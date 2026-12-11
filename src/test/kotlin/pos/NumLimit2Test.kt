package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** حدود الوزن والعيار والتاريخ ومدة الجلسة — كل واحدة برسالة، مفيش قص صامت */
class NumLimit2Test {
    private fun store(): Store = Store(Files.createTempDirectory("numlimit2").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    @Test fun weightLimits() {
        val s = store()
        assertNotNull(s.weightProblem(-1.0), "وزن سالب مرفوض")
        assertNotNull(s.weightProblem(Double.NaN), "وزن مش منطقي مرفوض")
        assertNotNull(s.weightProblem(500_000.0), "وزن أكبر من المعقول مرفوض")
        assertNull(s.weightProblem(0.0), "الصفر مسموح كقيمة ابتدائية")
        assertNull(s.weightProblem(12.5), "الوزن العادي بيعدي")
    }

    @Test fun karatLimits() {
        val s = store()
        listOf(24, 21, 18, 14, 9).forEach { assertNull(s.karatProblem(it), "العيار $it معروف") }
        listOf(0, 7, 25, -3).forEach { assertNotNull(s.karatProblem(it), "العيار $it مش معروف") }
    }

    @Test fun goldItemRefusesBadKaratOrWeight() {
        val s = store(); val m = manager(s)
        s.startShift(m, 1000.0)
        val it = s.addItem("خاتم", "خواتم", 0.0, 0.0, "2026-01-01", 1, 1)
        assertNotNull(s.setItemGold(it.id, 7, 5.0, 10.0), "عيار غلط مرفوض")
        assertNotNull(s.setItemGold(it.id, 21, -5.0, 10.0), "وزن سالب مرفوض")
        assertNull(s.setItemGold(it.id, 21, 5.0, 10.0), "القطعة السليمة بتتحفظ")
        assertEquals(21, s.db.items.first { i -> i.id == it.id }.karat)
    }

    @Test fun dateLimits() {
        val s = store()
        assertNotNull(s.dateProblem("2026-13-45"), "تاريخ مستحيل مرفوض")
        assertNotNull(s.dateProblem("كلام"), "تاريخ مش تاريخ مرفوض")
        assertNotNull(s.dateProblem("1990-01-01"), "تاريخ قديم جدًا مرفوض")
        assertNotNull(s.dateProblem("2030-01-01"), "تاريخ مستقبلي مرفوض في الشراء")
        assertNull(s.dateProblem("2030-01-01", allowFuture = true), "المستقبلي مسموح لما يكون بطبيعته مستقبلي")
        assertNull(s.dateProblem("2026-01-01"), "التاريخ العادي بيعدي")
    }

    @Test fun sessionMinutesLimits() {
        val s = store()
        assertNotNull(s.psMinutesProblem(-10), "دقايق سالبة مرفوضة")
        assertNotNull(s.psMinutesProblem(25 * 60), "أكتر من ٢٤ ساعة مرفوض")
        assertNull(s.psMinutesProblem(0), "صفر مسموح (جلسة لسه بتبدأ)")
        assertNull(s.psMinutesProblem(90), "٩٠ دقيقة عادي")
    }
}
