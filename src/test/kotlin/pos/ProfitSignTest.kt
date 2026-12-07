package pos

import pos.data.*
import java.nio.file.Files
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** إشارة صافي الربح: مصروف حقيقي بينقص الربح، والقيد العكسي بيرجّعه — نفس الأرقام قبل وبعد */
class ProfitSignTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("profitsign").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    // يوم من غير مبيعات وفيه مصروف ١٥٠: صافي الربح لازم يطلع ١٥٠-
    @Test fun expenseOnlyDayGivesNegativeProfit() {
        val s = newStore(); val m = manager(s)
        assertNull(s.addExpense("بضاعة", 150.0, "", m, Pay.OUTSIDE))
        val today = LocalDate.parse(s.reportDay())
        val r = s.reportFor(today, today)
        assertEquals(0.0, r.sales, "مفيش مبيعات")
        assertEquals(150.0, r.expensesTotal, "المصروف ١٥٠ موجب")
        assertEquals(-150.0, r.netProfit, "صافي الربح ١٥٠-")
    }

    // نفس اليوم بعد عكس المصروف: القيد العكسي بيقفل المصروف وصافي الربح بيرجع صفر
    @Test fun reversalCancelsExpenseAndProfitBackToZero() {
        val s = newStore(); val m = manager(s)
        assertNull(s.addExpense("بضاعة", 150.0, "", m, Pay.OUTSIDE))
        val id = s.db.expenses.first().id
        assertNull(s.reverseExpense(id, "اتسجل بالغلط", m, "1111"))
        val today = LocalDate.parse(s.reportDay())
        val r = s.reportFor(today, today)
        assertEquals(0.0, r.expensesTotal, "المصروف والعكسه بيتقفلوا على صفر")
        assertEquals(0.0, r.netProfit, "صافي الربح صفر")
    }
}
