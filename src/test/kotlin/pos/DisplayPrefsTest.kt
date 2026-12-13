package pos

import pos.data.Db
import pos.data.Store
import pos.data.json
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * تفضيلات العرض (uiScale / darkMode) هي الحاجة الوحيدة اللي بتتحفظ والترخيص مقفول.
 * الاختبار ده بيحرس الخرم من ناحيتين:
 *  ١) أي حقل تاني مدسوس في الذاكرة مايقدرش يوصل shop.json من مسار التفضيلات.
 *  ٢) كل كتابة تانية على بيانات المحل تفضل مقفولة والترخيص مقفول.
 */
class DisplayPrefsTest {

    private fun tempStore(): Pair<Store, File> {
        val dir = Files.createTempDirectory("prefs").toFile()
        return Store(dir) to File(dir, "shop.json")
    }

    private fun read(f: File): Db = json.decodeFromString(Db.serializer(), f.readText())

    /** تعديل مدسوس في الذاكرة بس — من غير أي كتابة على القرص */
    private fun dirtyMemory(st: Store) {
        val fld = Store::class.java.getDeclaredField("db\$delegate")
        fld.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val ms = fld.get(st) as androidx.compose.runtime.MutableState<Db>
        ms.value = ms.value.copy(settings = ms.value.settings.copy(shopName = "SENTINEL", returnDays = 999, returnDaysDefective = 888))
    }

    @Test
    fun displayPrefsDontSmuggleOtherFields() {
        val (st, f) = tempStore()
        assertTrue(st.setRound5(true), "كتابة عادية لازم تنجح في حالة عادية")
        val before = read(f)
        dirtyMemory(st)
        assertTrue(st.setScale(1.2f), "حفظ التكبير لازم ينجح")
        assertTrue(st.setDark(false), "حفظ الثيم لازم ينجح")
        val after = read(f)
        assertTrue(Math.abs(after.settings.uiScale - 1.2f) < 0.0001f, "التكبير مش محفوظ: ${after.settings.uiScale}")
        assertEquals(false, after.settings.darkMode, "الثيم مش محفوظ")
        assertNotEquals("SENTINEL", after.settings.shopName, "حقل مدسوس في الذاكرة عدّى للملف من مسار التفضيلات")
        assertNotEquals(999, after.settings.returnDays, "returnDays المدسوس عدّى للملف")
        assertNotEquals(888, after.settings.returnDaysDefective, "returnDaysDefective المدسوس عدّى للملف")
        // باقي الملف زي ما هو بالحرف بعد استبعاد الحقلين المسموحين
        val strip: (Db) -> Db = { d ->
            d.copy(settings = d.settings.copy(uiScale = before.settings.uiScale, darkMode = before.settings.darkMode))
        }
        assertEquals(strip(before), strip(after), "فيه حقل تاني اتغيّر في shop.json من مسار التفضيلات")
    }

    @Test
    fun otherWritesStayBlockedWhenLicenceReadOnly() {
        val (st, f) = tempStore()
        assertTrue(st.setRound5(true))
        val before = read(f)
        val old = pos.licence.Licence.phase
        try {
            pos.licence.Licence.phase = pos.licence.LicPhase.READ_ONLY
            assertFalse(st.setRound5(false), "الكتابة على بيانات المحل لازم تترفض والترخيص مقفول")
            assertEquals(before, read(f), "مفيش أي كتابة على بيانات المحل والترخيص مقفول")
            assertTrue(st.setScale(0.9f), "تفضيلات العرض لازم تتحفظ حتى والترخيص مقفول")
            assertTrue(Math.abs(read(f).settings.uiScale - 0.9f) < 0.0001f, "التكبير مش محفوظ والترخيص مقفول")
        } finally {
            pos.licence.Licence.phase = old
        }
    }
}
