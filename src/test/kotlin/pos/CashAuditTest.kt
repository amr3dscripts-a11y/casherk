package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** سجل الكاش والتدقيق: كل حركة في الدرج مسجلة، وكل فرق أو حركة لازم يكون لها تفسير واسم */
class CashAuditTest {
    private fun store(): Store = Store(Files.createTempDirectory("audit").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
    private fun item(s: Store, price: Double = 100.0): Item = s.addItem("صنف", "أخرى", price, 20.0, "2026-01-01", 50, 0)

    // ca1) يوم نظيف: كل حركة ليها اسم وسبب — مفيش ولا ملاحظة تدقيق
    @Test fun aCleanDayHasNoAuditRows() {
        val s = store(); val m = manager(s)
        s.startShift(m, 0.0)
        val it0 = item(s)
        assertTrue(s.sell(listOf(SaleLine(it0.id, it0.name, 100.0, 1)), m, null, Pay.CASH, 100.0) > 0)
        assertNull(s.addExpense("كهربا", 50.0, "فاتورة نور", m))
        assertTrue(s.cashAudit().isEmpty(), s.cashAudit().joinToString { it.text })
    }

    // ca2) سحب إيراد من غير سبب مكتوب بيتعلم
    @Test fun aCashTakeWithoutAReasonIsFlagged() {
        val s = store(); val m = manager(s)
        s.startShift(m, 500.0)
        assertNull(s.addCashTake(100.0, "", m))
        val rows = s.cashAudit()
        assertEquals(1, rows.size)
        assertTrue(rows.first().text.contains("سحب إيراد"))
        assertTrue(rows.first().text.contains("من غير سبب"))
        assertEquals("مدير", rows.first().who)
        // وبسبب مكتوب مفيش ملاحظة
        assertNull(s.addCashTake(50.0, "إيداع في البنك", m))
        assertEquals(1, s.cashAudit().size)
    }

    // ca3) مصروف من الدرج من غير اسم بيتعلم
    @Test fun aDrawerExpenseWithoutANameIsFlagged() {
        val s = store(); val m = manager(s)
        s.startShift(m, 500.0)
        assertNull(s.addExpense("نقل", 40.0, "توصيل", null))
        val rows = s.cashAudit()
        assertTrue(rows.any { it.text.contains("مصروف من الدرج") && it.text.contains("من غير اسم") })
    }

    // ca4) تسليم فكة معلّقة من غير اسم بيتعلم
    @Test fun aSettledChangeWithoutANameIsFlagged() {
        val s = store(); val m = manager(s)
        s.startShift(m, 0.0)
        val it0 = item(s, 33.35)
        val inv = s.sell(listOf(SaleLine(it0.id, it0.name, 33.35, 1)), m, null, Pay.CASH, 50.0, changeGiven = 0.0)
        assertNull(s.carryChange(inv, 16.65, "pending", "", m))
        val row = s.pendingChangeCarries().first()
        assertNull(s.settleChangeCarry(row.id, null))
        assertTrue(s.cashAudit().any { it.text.contains("تسليم فكة") && it.text.contains("من غير اسم") })
    }

    // ca5) سجل الكاش: كل حركة في الدرج بالوقت والمبلغ ومين عملها
    @Test fun theCashLogShowsEveryMove() {
        val s = store(); val m = manager(s)
        s.startShift(m, 200.0)
        val it0 = item(s)
        assertTrue(s.sell(listOf(SaleLine(it0.id, it0.name, 100.0, 1)), m, null, Pay.CASH, 100.0) > 0)
        assertNull(s.addCashTake(50.0, "تسليم للخزنة", m))
        val log = s.cashLog()
        assertTrue(log.any { it.kind == "فتح درج" && it.amount == 200.0 })
        assertTrue(log.any { it.kind == "بيع" && it.amount == 100.0 && it.person == "مدير" })
        assertTrue(log.any { it.kind == "سحب إيراد" && it.amount == -50.0 })
        // المجموع الصافي في الدرج = الفتح + البيع − السحب
        assertEquals(250.0, s.drawerNow())
    }
}
