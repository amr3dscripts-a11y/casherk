package pos

import pos.data.BusinessTypes
import pos.data.Pay
import pos.data.SaleLine
import pos.data.Store
import pos.data.User
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * الوردية إجبارية قبل أي بيعة في السوبر ماركت (افتراضي)، ومش إجبارية في باقي الأنشطة.
 * الرفض لازم يكون في طبقة البيانات كمان، مش في الشاشة بس.
 */
class ShiftRequiredSaleTest {

    private fun store(type: String): Store {
        val st = Store(Files.createTempDirectory("shift").toFile())
        st.updateSettings { it.copy(businessType = type) }
        st.upsertUser(User("m1", "مدير", "manager", "1234", "manager"))
        val it0 = pos.data.Item(id = "it1", name = "صنف", salePrice = 10.0, qty = 100, buyPrice = 5.0)
        st.upsertItem(it0)
        return st
    }

    private fun sellOnce(st: Store): Long {
        val u = st.db.users.first()
        return st.sell(listOf(SaleLine(itemId = "it1", name = "صنف", price = 10.0, qty = 1)), seller = u, method = Pay.CASH, paid = 10.0)
    }

    @Test
    fun supermarketSaleNeedsAnOpenShift() {
        val st = store("super")
        assertTrue(st.shiftRequiredForSale(), "السوبر ماركت المفروض إجباري افتراضيًا")
        assertNotNull(st.saleShiftProblem(), "مفيش رسالة منع والوردية مقفولة")
        assertEquals(0L, sellOnce(st), "بيعة اتمت من غير وردية في السوبر ماركت")
        // بعد فتح وردية: البيعة بتنجح
        val u = st.db.users.first()
        assertNull(st.startShift(u, 0.0), "فتح الوردية رجّع خطأ")
        assertNull(st.saleShiftProblem())
        assertTrue(sellOnce(st) > 0L, "البيعة ما اتمتش بعد فتح الوردية")
    }

    @Test
    fun restaurantSaleDoesNotNeedAShift() {
        val st = store("restaurant")
        assertTrue(!st.shiftRequiredForSale(), "المطعم المفروض مش إجباري افتراضيًا")
        assertNull(st.saleShiftProblem())
        assertTrue(sellOnce(st) > 0L, "بيعة المطعم من غير وردية المفروض تنجح")
    }

    @Test
    fun settingTurnsItOffForSupermarket() {
        val st = store("super")
        st.updateSettings { it.copy(shiftRequiredForSale = false) }
        assertTrue(!st.shiftRequiredForSale())
        assertTrue(sellOnce(st) > 0L, "الإعداد المقفول المفروض يرجّع السلوك القديم")
    }
}
