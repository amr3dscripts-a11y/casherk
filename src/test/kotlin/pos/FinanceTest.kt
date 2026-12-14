package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * P0-4: المحافظ بدرج مستقل وشراء المستعمل.
 * الأرقام هنا هي اللي بتوصل للدرج ولرصيد العميل، فأي غلط فيها فلوس حقيقية.
 */
class FinanceTest {
    private fun store(): Store = Store(Files.createTempDirectory("fin").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
    private fun employee(s: Store) = User("e1", "موظف", "employee", "2222", "emp").also { s.upsertUser(it) }

    /** فاتورة آجلة على عميل: ١٠٠٠ ج.م على الحساب */
    private fun creditSale(s: Store, m: User, total: Double = 1000.0): Long {
        val c = Customer("c1", "أحمد", "0100", 0.0, "", 0)
        s.upsertCustomer(c)
        return s.sell(listOf(SaleLine("i1", "شاشة", total, 1)), seller = m, method = Pay.CREDIT,
            customerId = c.id, owed = total, stockAlreadyOut = true)
    }

    // ١) الجدول بيقسم المبلغ بالقرش: القسط الأخير بياخد فرق التقريب
    @Test fun walletIsItsOwnDrawer() {
        val s = store(); val m = manager(s)
        s.startShift(m, 500.0)
        val cashBefore = s.drawerNow()
        assertNull(s.walletMove("vodafone", "deposit", 500.0, 5.0, "عميل", "0100", m, "إيداع"))
        assertEquals(505.0, s.walletBalance("vodafone"), "الإيداع + العمولة")
        assertNull(s.walletMove("vodafone", "withdraw", 200.0, 0.0, "عميل", "0100", m, "سحب"))
        assertEquals(305.0, s.walletBalance("vodafone"))
        assertNotNull(s.walletMove("vodafone", "withdraw", 1000.0, 0.0, "", "", m, ""), "السحب أكبر من الرصيد مرفوض")
        assertEquals(cashBefore, s.drawerNow(), "حركة المحفظة ما بتلمسش الكاش في الدرج")
        assertEquals(0.0, s.walletBalance("instapay"), "كل محفظة ليها رصيد لوحدها")
        assertNotNull(s.walletMove("instapay", "deposit", -5.0, 0.0, "", "", m, ""), "مبلغ سالب مرفوض")
        val e = employee(s)
        assertNotNull(s.walletMove("vodafone", "deposit", 10.0, 0.0, "", "", e, ""), "الموظف من غير صلاحية المحافظ ممنوع")
    }

    // ٥) شراء مستعمل: بيانات البائع إلزامية، والمبلغ بيخرج من الدرج كمصروف، والجهاز يدخل المخزون
    @Test fun usedBuyTakesSellerDataAndLeavesTheDrawer() {
        val s = store(); val m = manager(s)
        assertNotNull(s.buyUsed("أحمد", "0100", "", "آيفون", "IMEI1", "", 3000.0, m).second, "من غير وردية مفيش درج يدفع منه")
        s.startShift(m, 5000.0)
        assertNotNull(s.buyUsed("", "0100", "", "آيفون", "IMEI1", "", 3000.0, m).second, "من غير اسم البائع مايتمش")
        assertNotNull(s.buyUsed("أحمد", "", "", "آيفون", "IMEI1", "", 3000.0, m).second, "من غير تليفون البائع مايتمش")
        assertNotNull(s.buyUsed("أحمد", "0100", "", "آيفون", "IMEI1", "", 0.0, m).second, "من غير سعر مايتمش")
        val e = employee(s)
        assertNotNull(s.buyUsed("أحمد", "0100", "", "آيفون", "IMEI1", "", 3000.0, e).second, "الموظف من غير صلاحية الشراء ممنوع")
        val cashBefore = s.drawerNow()
        val (id, err) = s.buyUsed("أحمد", "0100", "2900", "آيفون ١٢", "IMEI1", "مستعمل جيد", 3000.0, m)
        assertNull(err, "الشراء المفروض يتم: $err")
        assertEquals(cashBefore - 3000.0, s.drawerNow(), "المبلغ خرج من الدرج")
        val u = s.usedBuys().first { it.id.toString() == id }
        assertEquals("أحمد", u.sellerName)
        assertEquals("IMEI1", u.imei)
        assertTrue(u.expenseId > 0, "المصروف اتسجل")
        val item = s.db.items.firstOrNull { it.id == u.itemId }
        assertNotNull(item, "الجهاز دخل المخزون")
        assertEquals(3000.0, item!!.buyPrice)
        assertTrue(item.needsCompletion, "الجهاز محتاج المدير يحدد سعر بيعه")
    }
}
