package pos

import pos.data.*
import pos.ui.stockLineStyle
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * عناصر الواجهة جزء من **تصميم النشاط**، مش نتيجة وجود بيانات.
 *
 * العيب اللي التست ده بيمسكه: عمود المخزن وزرار «نقل» كانوا مربوطين بـ`hasWarehouse`
 * (= فيه صنف كميته في المخزن > 0). محل جديد أو مخزن فاضي = العمود يختفي، والمستخدم
 * يفتكر إن حد شال شغله. وكذلك سطر «متاح/باقي/خلص» في بلاطة البيع كان بيختفي تحت ١٥٠dp.
 */
class ColumnsByDesignTest {

    private fun store(): Store = Store(Files.createTempDirectory("cols").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    @Test fun anEmptySupermarketStillShowsTheWarehouseColumn() {
        val s = store()
        s.updateSettings { it.copy(businessType = "super") }
        manager(s)
        assertFalse(s.hasWarehouse, "محل فاضي = مفيش بضاعة في المخزن (ده اللي كان بيخفي العمود)")
        assertTrue(s.showsWarehouse, "عمود المخزن لازم يظهر حسب النشاط حتى وهو فاضي")
    }

    @Test fun theWarehouseColumnDoesNotDependOnStock() {
        val empty = store().also { it.updateSettings { st -> st.copy(businessType = "super") } }
        val full = store().also { st ->
            st.updateSettings { x -> x.copy(businessType = "super") }
            manager(st)
            st.addItem("رز", "بقالة جافة", 30.0, 25.0, "", 5, 2)
        }
        assertEquals(empty.showsWarehouse, full.showsWarehouse,
            "ظهور العمود لازم يكون زي بعضه في المحل الفاضي والمليان")
        assertTrue(full.showsWarehouse)
    }

    @Test fun anActivityWithoutStockHasNoWarehouseColumn() {
        val s = store()
        s.updateSettings { it.copy(businessType = "gold") }   // الذهب مالوش رصيد بالمعنى ده
        assertFalse(s.showsWarehouse, "النشاط اللي مالوش مخزون مايعرضش عمود مخزن")
    }

    @Test fun theStockLineOnASaleTileNeverDisappears() {
        // أي ارتفاع وأي وضع مضغوط: السطر موجود، والضيق بيصغّر الخط بس
        for (h in listOf(70, 90, 120, 149, 150, 180, 240)) {
            for (compact in listOf(false, true)) {
                val st = stockLineStyle(h, compact)
                assertTrue(st.fontSize >= 12, "خط السطر لازم يفضل مقروء على ارتفاع $h (compact=$compact)")
                if (h < 150 || compact) assertTrue(st.tight, "المساحة الضيقة بتعلّم السطر إنه يتصغّر — مش يتشال (h=$h)")
                else assertFalse(st.tight, "مساحة كافية = سطر عادي (h=$h)")
            }
        }
    }
}
