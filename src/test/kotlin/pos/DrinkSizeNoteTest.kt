package pos

import pos.data.SaleLine
import pos.data.SizePrice
import pos.data.Store
import pos.print.Kitchen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO

/**
 * مقاسات المشروب وملاحظات المطبخ (restaurant-02):
 * - المقاس اسم + سعر بس، فاضي = الصنف زي ما هو، ومفيش مقاسين بنفس الاسم.
 * - اسم المقاس بيدخل اسم سطر الفاتورة، والملاحظات نص واحد على الطلب وبتطلع على برقية المطبخ.
 */
class DrinkSizeNoteTest {

    private fun store(): Store = Store(Files.createTempDirectory("sizes").toFile())
    private fun tmp(name: String): File = File(System.getProperty("java.io.tmpdir"), name)

    @Test
    fun sizesAreSavedAndEmptyMeansNoSizes() {
        val s = store()
        val item = s.addItem("شاي بالنعناع", "مشروبات ساخنة", 25.0, 0.0, "2026-12-14", 0, 0, "")
        assertEquals(0, s.db.items.first { it.id == item.id }.sizes.size, "الصنف الجديد المفروض من غير مقاسات")

        assertNull(s.setItemSizes(item.id, listOf(SizePrice("سنجل", 25.0), SizePrice("دبل", 35.0))))
        val saved = s.db.items.first { it.id == item.id }.sizes
        assertEquals(2, saved.size)
        assertEquals("دبل", saved[1].name)
        assertEquals(35.0, saved[1].price)

        // صفوف فاضية بتتشال، والاسم المتكرر بيترفض
        assertNull(s.setItemSizes(item.id, listOf(SizePrice("دبل", 35.0), SizePrice("  ", 20.0), SizePrice("سنجل", 25.0))))
        assertEquals(2, s.db.items.first { it.id == item.id }.sizes.size)
        assertNotNull(s.setItemSizes(item.id, listOf(SizePrice("دبل", 35.0), SizePrice("دبل", 40.0))))

        // رجوع للفاضي = الصنف بيتفتح على طول زي الأول
        assertNull(s.setItemSizes(item.id, emptyList()))
        assertEquals(0, s.db.items.first { it.id == item.id }.sizes.size)
    }

    @Test
    fun sizeGoesIntoTheLineNameAndTheKitchenTicketGetsTheNote() {
        val s = store()
        val sized = SaleLine(itemId = "r1", name = "شاي بالنعناع — دبل", price = 35.0, qty = 1, size = "دبل")
        // المقاس جزء من اسم السطر، ومش بيتكرر في سطر المواصفات
        assertEquals("شاي بالنعناع — دبل", sized.label)
        assertEquals("", sized.specText)

        s.saveTableOrder(7, listOf(sized))
        s.setTableNote(7, "بدون بصل — سكر زيادة")
        assertEquals("بدون بصل — سكر زيادة", s.orderOf(7)!!.note)

        val lines = s.orderOf(7)!!.lines
        val plain = Kitchen.render("مطعم", 7, lines)
        val noted = Kitchen.render("مطعم", 7, lines, note = s.orderOf(7)!!.note)
        assertTrue(noted.height > plain.height, "الملاحظات مش بتطول البرقية: ${noted.height} مقابل ${plain.height}")
        ImageIO.write(plain, "png", tmp("kitchen-note-off.png"))
        ImageIO.write(noted, "png", tmp("kitchen-note-on.png"))
    }
}
