package pos

import pos.data.*
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * تقرير نص الوردية (X): قراءة بس.
 * التست بيقيس نفس الحاجة اللي المطلوبة: shop.json قبل وبعد فتح التقرير لازم يكون متطابق بايت ببايت.
 * اللي التقرير بيقراه بالظبط: shiftFigures + pendingChangeCarries + قراءة الوردية من القاعدة.
 */
class XReportReadOnlyTest {

    private fun store(): Store = Store(Files.createTempDirectory("xreport").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    @Test fun openingTheXReportWritesNothingToShopJson() {
        val s = store()
        val m = manager(s)
        s.startShift(m, 500.0)
        // فاتورة ومصروف عشان التقرير يبقى فيه أرقام مش صفر
        val milk = s.addItem("لبن", "ألبان وأجبان", 20.0, 15.0, "", 0, 2)
        s.receiveGoods(listOf(GoodsLine(milk.id, 10, 1, 15.0, expiry = "2027-03-01")), "مورد", "", Pay.OUTSIDE, m)
        s.sell(listOf(SaleLine(milk.id, milk.name, 20.0, 3)), m, null, Pay.CASH, 100.0)

        val shop = File(s.dir, "shop.json")
        assertTrue(shop.exists(), "ملف shop.json لازم يكون موجود قبل القياس")
        val before = Files.readAllBytes(shop.toPath())

        // نفس اللي الـShiftReportDialog بيقراه في وضع «تقرير نص الوردية (X)»
        val sh = s.db.shifts.first { s0 -> !s0.closed }
        val f = s.shiftFigures(sh.startTs, nowStamp(), sh.openFloat)
        s.pendingChangeCarries()
        s.db.shifts.firstOrNull { s0 -> !s0.closed }

        val after = Files.readAllBytes(shop.toPath())
        assertContentEquals(before, after, "فتح تقرير نص الوردية (X) غيّر shop.json — لازم يبقى قراءة بس")

        // والوردية لسه مفتوحة زي ما هي
        val still = s.db.shifts.first { s0 -> s0.id == sh.id }
        assertEquals(false, still.closed, "التقرير ماقفلش الوردية")
        assertEquals(sh.openFloat, still.openFloat, "الفكة أول الدرج ماتغيّرتش")
        assertTrue(f.expected > 0.0, "التقرير بيحسب المتوقع في الدرج")
    }
}
