package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * الصلاحيات الفرعية (P1-11): كل حركة بتلمس فلوس أو سعر ليها مفتاحها لوحدها،
 * والمدير معاه كل حاجة، والموظف مابيوصلش للحركة من غير مفتاحها.
 */
class SubPermTest {
    private fun store(): Store = Store(Files.createTempDirectory("subperm").toFile())

    @Test fun keysExist() {
        val keys = Perm.all.map { it.first }.toSet()
        listOf("session.cancel", "session.discount", "gold.price", "price.tier",
            "cheque", "serial.report", "workorder.close", "table.void",
            "installment", "wallet.drawer", "scrap.buy").forEach {
            assertTrue(it in keys, "المفتاح $it لازم يكون في قايمة الصلاحيات")
        }
        // كل مفتاح ليه اسم عربي ظاهر للمدير
        Perm.all.forEach { (k, label) -> assertTrue(label.isNotBlank(), "المفتاح $k من غير اسم") }
    }

    @Test fun goldPriceNeedsItsKey() {
        val s = store()
        val manager = User("m1", "مدير", "manager", "1111", "manager"); s.upsertUser(manager)
        val cashier = User("c1", "كاشير", "cashier", "2222", "cashier"); s.upsertUser(cashier)
        // الكاشير من غير المفتاح: مرفوض ورسالة مفهومة، والسعر مايتغيرش
        val before = s.db.settings.goldPrice24
        val err = s.setGoldPrice24(5000.0, cashier)
        assertNotNull(err, "الكاشير مايقدرش يعدّل سعر الجرام")
        assertEquals(before, s.db.settings.goldPrice24, "السعر ما اتغيرش بعد الرفض")
        // المدير بيفتحهاله: بقت مسموحة
        s.upsertUser(cashier.copy(perms = listOf("gold.price")))
        val c2 = s.db.users.first { it.id == "c1" }
        assertNull(s.setGoldPrice24(5000.0, c2), "بعد الصلاحية بيعدّل عادي")
        assertEquals(5000.0, s.db.settings.goldPrice24)
        // المدير دايمًا مسموح
        assertNull(s.setGoldPrice24(5100.0, manager))
    }

    @Test fun managerHasEverythingAndCashierDoesNot() {
        val manager = User("m1", "مدير", "manager", "1111", "manager")
        val cashier = User("c1", "كاشير", "cashier", "2222", "cashier")
        Perm.all.forEach { (k, _) ->
            assertTrue(manager.allows(k), "المدير معاه $k")
            assertTrue(!cashier.allows(k), "الكاشير من غير $k")
        }
    }
}
