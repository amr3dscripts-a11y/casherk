package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** الذهب بالجرام: هالك الجرامات لكل عيار، ورصيد الجرامات مقابل الجرد */
class GoldGramTest {
    private fun store(): Store = Store(Files.createTempDirectory("goldgram").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    private fun gold(s: Store, name: String, karat: Int, weightG: Double, qty: Int): Item {
        val it = s.addItem(name, "خواتم", 0.0, 1000.0, "2026-01-01", qty, 0)
        assertNull(s.setItemGold(it.id, karat, weightG, 50.0))
        return s.db.items.first { i -> i.id == it.id }
    }

    // gw1) هالك الجرامات: السبب والعيار والوزن إلزاميين، والصح بيتسجل ويجمع
    @Test fun goldWasteNeedsReasonKaratAndWeight() {
        val s = store(); val m = manager(s)
        assertEquals("اكتب سبب الهالك — مفيش هالك من غير سبب مكتوب", s.recordGoldWaste(21, 1.5, "  ", m))
        assertTrue(s.recordGoldWaste(13, 1.5, "قص", m) != null, "عيار مش معروف لازم يترفض")
        assertTrue(s.recordGoldWaste(21, -1.0, "قص", m) != null, "وزن سالب لازم يترفض")
        assertTrue(s.recordGoldWaste(21, 0.0, "قص", m) != null, "وزن صفر لازم يترفض")
        assertNull(s.recordGoldWaste(21, 1.5, "قص وتلميع", m))
        assertNull(s.recordGoldWaste(21, 0.75, "تراب ورشة", m))
        assertEquals(2.25, s.goldWasteGrams(21))
        assertEquals(0.0, s.goldWasteGrams(18))
        assertEquals(2.25, s.goldWasteGrams())
        assertEquals("مدير", s.goldWastes().first().byName)
        assertTrue(s.goldWastes().first().ts.isNotBlank())
    }

    // gw2) موظف من غير صلاحية هالك الذهب مايسجلش
    @Test fun goldWasteNeedsPermission() {
        val s = store(); val m = manager(s)
        val cashier = User("c1", "كاشير", "cashier", "2222", "cashier", perms = listOf("collect")).also { s.upsertUser(it) }
        val err = s.recordGoldWaste(21, 1.0, "قص", cashier)
        assertNotNull(err)
        assertTrue(err.contains("مش مسموحلك"), err)
        assertTrue(s.goldWastes().isEmpty())
        assertNull(s.recordGoldWaste(21, 1.0, "قص", m))
        assertEquals(1, s.goldWastes().size)
    }

    // gw3) رصيد الجرامات: وزن القطع × الكمية لكل عيار، والكسر والهالك لوحدهم، وغير الذهب مايدخلش
    @Test fun gramBalancePerKarat() {
        val s = store(); val m = manager(s)
        s.startShift(m, 5000.0)
        gold(s, "خاتم", 21, 5.5, 4)     // 22.000
        gold(s, "سلسلة", 18, 10.0, 2)   // 20.000
        s.addItem("شاحن", "أخرى", 100.0, 60.0, "2026-01-01", 3, 0)   // مش ذهب
        assertNull(s.recordGoldWaste(21, 1.5, "قص", m))
        assertNull(s.buyScrap("بائع", "", "", 21, 3.0, 3000.0, m, "كسر عميل", Pay.OUTSIDE))
        val rows = s.goldGramBalance().associateBy { it.karat }
        assertEquals(22.0, rows[21]!!.stockG)
        assertEquals(1.5, rows[21]!!.wasteG)
        assertEquals(3.0, rows[21]!!.scrapG)
        assertEquals(20.0, rows[18]!!.stockG)
        assertEquals(0.0, rows[18]!!.wasteG)
        assertTrue(!rows[18]!!.counted, "مفيش جرد فاتح يعني مفيش معدود")
        assertEquals(0.0, rows[18]!!.diffG)
    }

    // gw4) الجرد: المعدود بالجرام من ورقة الجرد الشغالة، والفرق بالسالب لما ينقص
    @Test fun gramBalanceAgainstCountSheet() {
        val s = store(); val m = manager(s)
        val a = gold(s, "خاتم", 21, 5.0, 4)     // 20.000 متوقع
        gold(s, "سلسلة", 18, 10.0, 2)
        s.startCount(m, null)
        s.setCount(a.id, 3)                     // اتعده ٣ قطع = 15.000
        val r = s.goldGramBalance().first { it.karat == 21 }
        assertTrue(r.counted)
        assertEquals(15.0, r.countedG)
        assertEquals(-5.0, r.diffG)
        // مطابق لما يتعد صح
        s.setCount(a.id, 4)
        assertEquals(0.0, s.goldGramBalance().first { it.karat == 21 }.diffG)
    }
}
