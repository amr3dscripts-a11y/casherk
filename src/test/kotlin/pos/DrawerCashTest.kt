package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** بوابة الكاش: مفيش فلوس تخرج من الدرج أكتر من اللي فيه، ومفيش درج من غير وردية مفتوحة */
class DrawerCashTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("drawertest").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    // ١) مصروف كاش أكبر من اللي في الدرج = مرفوض، والرسالة بتقول الكاش والناقص
    @Test fun cashExpenseBiggerThanDrawerIsRefused() {
        val s = newStore(); val m = manager(s)
        s.startShift(m, 100.0)
        val err = s.addExpense("بقالة", 150.0, "", m)
        assertNotNull(err)
        assertTrue(err!!.contains("اللي في الدرج"), err)
        assertTrue(err.contains("ناقص"), err)
        assertEquals(0, s.db.expenses.size)
        // اللي في حدود الدرج بيعدي
        assertNull(s.addExpense("بقالة", 80.0, "", m))
        assertEquals(1, s.db.expenses.size)
    }

    // ٢) مصروف من بره الدرج: بيتسجل عادي ومابيلمسش الدرج، حتى من غير وردية
    @Test fun expenseFromOutsideDrawerIsAllowedAndDoesNotTouchDrawer() {
        val s = newStore(); val m = manager(s)
        assertNull(s.addExpense("بقالة", 300.0, "", m, Pay.OUTSIDE))
        assertEquals(1, s.db.expenses.size)
        assertEquals(0.0, s.drawerExpenses())
        assertEquals(300.0, s.expensesVia(Pay.OUTSIDE))
        assertEquals(300.0, s.expensesTotal())
    }

    // ٣) من غير وردية مفتوحة مفيش درج أتحاسب عليه: مصروف الكاش مرفوض برسالة واضحة
    @Test fun cashExpenseWithoutOpenShiftIsRefused() {
        val s = newStore(); val m = manager(s)
        val err = s.addExpense("بقالة", 10.0, "", m)
        assertNotNull(err)
        assertTrue(err!!.contains("مفيش وردية مفتوحة"), err)
        assertEquals(0, s.db.expenses.size)
    }

    // ٤) سحب الإيراد من الدرج برضه مابيعديش الكاش الموجود
    @Test fun cashTakeCantExceedDrawer() {
        val s = newStore(); val m = manager(s)
        s.startShift(m, 50.0)
        val bad = s.addCashTake(80.0, "", m)
        assertNotNull(bad)
        assertTrue(bad!!.contains("ناقص"), bad)
        assertEquals(0, s.db.cashTakes.size)
        assertNull(s.addCashTake(40.0, "", m))
        assertEquals(1, s.db.cashTakes.size)
    }

    // ٥) سداد مورد كاش برضه بيتقفل لو الدرج مافيهوش، والتحويل بيعدي
    @Test fun supplierCashPaymentCantExceedDrawer() {
        val s = newStore(); val m = manager(s)
        s.startShift(m, 0.0)
        val sup = Supplier("s1", "مورد")
        s.upsertSupplier(sup)
        val bad = s.paySupplierExpense(sup, 100.0, "", Pay.CASH, m)
        assertNotNull(bad)
        assertTrue(bad!!.contains("اللي في الدرج"), bad)
        assertEquals(0, s.db.expenses.size)
        assertNull(s.paySupplierExpense(sup, 100.0, "", Pay.VISA, m))
        assertEquals(1, s.db.expenses.size)
        assertEquals(0.0, s.drawerExpenses())
    }
}
