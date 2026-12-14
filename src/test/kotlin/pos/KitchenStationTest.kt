package pos

import pos.data.SaleLine
import pos.data.Store
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import java.nio.file.Files

/**
 * شاشة المطبخ (restaurant-03): التكت بيتحسب على محطته (مطبخ / بار)، وبيتنقل بدء ← جاهز ← اتقدم،
 * واللي اتقدم بيقفل ويخرج من الشاشة والطلب بيفضل مفتوح على الطاولة.
 */
class KitchenStationTest {

    private fun store(): Store = Store(Files.createTempDirectory("station").toFile())
    private fun line(itemId: String, name: String, qty: Int = 1) = SaleLine(itemId = itemId, name = name, price = 30.0, qty = qty)

    @Test
    fun stationDefaultsToKitchenAndBarIsSaved() {
        val s = store()
        val kabab = s.addItem("كباب حلبي", "أكل", 120.0, 0.0, "2026-12-14", 0, 0, "")
        val latte = s.addItem("لاتيه", "مشروبات ساخنة", 45.0, 0.0, "2026-12-14", 0, 0, "")
        assertEquals("", s.stationOf(kabab.id), "الصنف الجديد محطته مطبخ زي الأول")
        assertNull(s.setItemStation(latte.id, "bar"))
        assertEquals("bar", s.stationOf(latte.id))
        assertEquals("", s.stationOf(kabab.id))
    }

    @Test
    fun ticketsAreGroupedByStationAndServedLeavesTheBoard() {
        val s = store()
        val kabab = s.addItem("كباب حلبي", "أكل", 120.0, 0.0, "2026-12-14", 0, 0, "")
        val latte = s.addItem("لاتيه", "مشروبات ساخنة", 45.0, 0.0, "2026-12-14", 0, 0, "")
        s.setItemStation(latte.id, "bar")

        s.saveTableOrder(7, listOf(line(kabab.id, "كباب حلبي", 2), line(latte.id, "لاتيه دبل")))
        s.saveTableOrder(3, listOf(line(latte.id, "قهوة تركي")))
        s.markKitchenSent(7)
        s.markKitchenSent(3)

        assertEquals(2, s.kitchenBoard().size)
        assertEquals(listOf(7), s.kitchenBoardByStation("").map { it.table }, "طاولة 7 فيها سطر مطبخ")
        assertEquals(listOf(7, 3), s.kitchenBoardByStation("bar").map { it.table }, "طاولة 3 بار بس")

        // بدء ← جاهز ← اتقدم: كل خطوة بتتسجل بوقتها
        s.markTicketStarted(3)
        assertTrue(s.orderOf(3)!!.startedAt.isNotBlank())
        assertTrue(s.orderOf(3)!!.readyAt.isBlank())
        s.markTicketReady(3)
        assertTrue(s.orderOf(3)!!.readyAt.isNotBlank())
        s.markTicketServed(3)
        assertTrue(s.orderOf(3)!!.servedAt.isNotBlank())

        assertEquals(listOf(7), s.kitchenBoard().map { it.table }, "التكت اللي اتقدم بيخرج من الشاشة")
        assertTrue(s.orderOf(3) != null, "الطلب بيفضل مفتوح على الطاولة بعد التقديم")
    }
}
