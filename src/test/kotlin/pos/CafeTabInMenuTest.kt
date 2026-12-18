package pos

import pos.data.Store
import pos.ui.moneyTabs
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * تاب «حساب الكافيه» لازم يظهر في قايمة المدير الحقيقية، مش بس في BizTabs.
 *
 * الغلطة اللي التست ده بيمسكها: cafeacct كان في الschema وفي الأقسام، وقايمة
 * المدير في App.kt مكتوبة بالإيد فمكانش بيظهر خالص، والتستات كلها كانت عدّاية
 * لأنها بتقرا BizTabs مش القايمة اللي بتترسم.
 */
class CafeTabInMenuTest {
    private fun tabs(type: String): List<Pair<String, String>> {
        val s = Store(Files.createTempDirectory("cafetab").toFile())
        val settings = s.db.settings.copy(businessType = type)
        return moneyTabs(settings, chequesOn = false, expLabel = "المصروفات", managerUser = pos.data.User(id = "u-m", name = "مدير", role = "manager"))
    }

    @Test fun cafeAccountIsInTheManagerMenuForAShopThatOwnsIt() {
        val t = tabs("play")
        assertTrue("cafeacct" in t.map { it.first }, "حساب الكافيه ناقص من قايمة المدير")
        assertTrue("حساب تصنيع" in t.map { it.second }, "اسم التاب غلط في القايمة")
    }

    @Test fun cafeAccountIsNotInTheMenuForAShopWithoutIt() {
        assertFalse("cafeacct" in tabs("mobile").map { it.first }, "حساب الكافيه ظهر في محل موبايلات")
    }

    /** التست لازم يقع لو حد شال السطر تاني: بنقارن بالقايمة اللي فيها التاب */
    @Test fun menuKeepsTheOtherMoneyTabs() {
        val ids = tabs("play").map { it.first }
        listOf("expenses", "reports", "day", "invoices", "shifts", "summary", "exceptions").forEach {
            assertTrue(it in ids, "تاب $it اختفى من قايمة الفلوس")
        }
    }
}
