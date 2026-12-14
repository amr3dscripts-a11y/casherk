package pos

import pos.data.SaleLine
import pos.data.Store
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import java.io.File
import java.nio.file.Files

/**
 * «طبّق على القسم كله» (restaurant-03): زرار واحد بيغيّر محطة كل أصناف القسم.
 * القواعد اللي التست بيثبتها: القسم بس اللي بيتغير · الأصناف المؤرشفة واللي مش في القسم ما اتلمسوش ·
 * التكتات اللي على النار ما بتتنقلش · ولو الحفظ فشل مفيش أي تغيير بيوصل للقرص.
 */
class SectionStationTest {

    private fun store(): Store = Store(Files.createTempDirectory("section").toFile())
    private fun add(s: Store, name: String, group: String) =
        s.addItem(name, group, 30.0, 0.0, "2026-12-14", 0, 0, "")

    @Test
    fun sectionOnlyChangesItsOwnItems() {
        val s = store()
        val tea = add(s, "شاي", "مشروبات ساخنة")
        val coffee = add(s, "قهوة", "مشروبات ساخنة")
        val juice = add(s, "عصير", "مشروبات باردة")
        val kebab = add(s, "كباب", "أكل")

        val n = s.setSectionStation("مشروبات ساخنة", "bar")
        assertEquals(2, n, "المفروض يتغير صنفين بس")
        assertEquals("bar", s.stationOf(tea.id))
        assertEquals("bar", s.stationOf(coffee.id))
        assertEquals("", s.stationOf(juice.id), "قسم تاني ما اتلمسش")
        assertEquals("", s.stationOf(kebab.id), "قسم تاني ما اتلمسش")

        // تشغيل تاني بنفس المحطة: مفيش حاجة اتغيرت
        assertEquals(0, s.setSectionStation("مشروبات ساخنة", "bar"))

        // رجوع القسم كله مطبخ
        assertEquals(2, s.setSectionStation("مشروبات ساخنة", ""))
        assertEquals("", s.stationOf(tea.id))
    }

    @Test
    fun itemsWithoutASectionAreLeftAlone() {
        val s = store()
        val tea = add(s, "شاي", "مشروبات ساخنة")
        val loose = add(s, "صنف من غير قسم", "")
        val other = add(s, "شوربة", "أكل")
        val n = s.setSectionStation("مشروبات ساخنة", "bar")
        assertEquals(1, n, "قسم واحد بس اللي بيتغير")
        assertEquals("bar", s.stationOf(tea.id))
        assertEquals("", s.stationOf(loose.id), "الصنف اللي من غير قسم ما اتلمسش")
        assertEquals("", s.stationOf(other.id), "قسم تاني ما اتلمسش")

        // قسم مش موجود: مفيش تغيير
        assertEquals(0, s.setSectionStation("قسم مش موجود", "bar"))
    }

    @Test
    fun ticketsOnTheFireKeepTheirStation() {
        val s = store()
        val latte = add(s, "لاتيه", "مشروبات ساخنة")
        s.saveTableOrder(5, listOf(SaleLine(itemId = latte.id, name = "لاتيه", price = 45.0, qty = 1)))
        s.markKitchenSent(5)          // التكت راح للمطبخ بمحطة مطبخ

        s.setSectionStation("مشروبات ساخنة", "bar")   // الصنف اتنقل للبار بعد ما التكت طلع

        assertEquals(listOf(5), s.kitchenBoardByStation("").map { it.table }, "التكت اللي على النار لازم يفضل مطبخ")
        assertTrue(s.kitchenBoardByStation("bar").isEmpty(), "التكت ما اتنقلش للبار")

        // تكت جديد على نفس الصنف بيروح البار
        s.saveTableOrder(6, listOf(SaleLine(itemId = latte.id, name = "لاتيه", price = 45.0, qty = 1)))
        s.markKitchenSent(6)
        assertEquals(listOf(6), s.kitchenBoardByStation("bar").map { it.table })
    }

    @Test
    fun failedSaveLeavesNothingChangedOnDisk() {
        val dir = Files.createTempDirectory("section-disk").toFile()
        val s = Store(dir)
        val tea = add(s, "شاي", "مشروبات ساخنة")
        add(s, "قهوة", "مشروبات ساخنة")
        // مسار الملف المؤقت بقى مجلد: أي كتابة عليه بتفشل
        File(dir, "shop.tmp").mkdirs()

        val n = s.setSectionStation("مشروبات ساخنة", "bar")
        assertEquals(0, n, "الحفظ فشل والمفروض مفيش نجاح")
        assertTrue(s.lastWriteError() != null, "مفيش رسالة فشل ظاهرة للكاشير")

        val fresh = Store(dir)
        assertEquals("", fresh.stationOf(tea.id), "تغيير جزئي وصل للقرص")
        assertTrue(fresh.db.items.none { it.station == "bar" }, "أصناف اتغيرت على القرص رغم إن الحفظ فشل")
    }
}
