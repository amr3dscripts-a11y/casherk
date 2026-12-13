package pos

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import pos.data.*
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * فلتر النشاط: كل شاشة بتعرض أصناف نشاطها بس، والصنف اللي نوعه **فاضي** مايختفيش
 * (بيتعرض وعليه «بلا نشاط»)، والفلتر **عرض بس** — مفيش أي كتابة على بيانات الأصناف.
 */
class TypeFilterTest {

    private fun store(): Store = Store(Files.createTempDirectory("typefilter").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    /**
     * محل فيه صنف بلايستيشن وصنف ملابس وصنف من غير نوع.
     * بنكتب الملف مباشرة لأن `upsertItem` (Store.kt:1441) بيدّي أي صنف نوعه فاضي **النشاط الحالي**
     * وقت الحفظ — فالصنف «بلا نشاط» موجود في الملفات القديمة بس، مش بيتعمل من الشاشة.
     */
    private fun shop(): Store {
        val dir = Files.createTempDirectory("typefilter-seed").toFile()
        fun item(name: String, type: String) = Item(
            id = name.hashCode().toString(), name = name, group = "أخرى",
            salePrice = 100.0, buyPrice = 60.0, qty = 5, lowAt = 2, type = type
        )
        val db = Db(
            settings = Settings(businessType = "play"),
            users = listOf(User("m1", "مدير", "manager", "1111", "manager")),
            items = listOf(item("جلسة ساعة", "play"), item("تيشيرت", "clothes"), item("صنف قديم", ""))
        )
        File(dir, "shop.json").writeText(Json.encodeToString(Db.serializer(), db))
        return Store(dir)
    }

    @Test fun eachActivitySeesItsOwnItemsOnly() {
        val s = shop()
        val play = s.itemsForCurrentType().map { it.name }
        assertTrue("جلسة ساعة" in play, "صنف البلايستيشن لازم يظهر في البلايستيشن: $play")
        assertFalse("تيشيرت" in play, "صنف الملابس مايظهرش في البلايستيشن: $play")
        assertTrue("صنف قديم" in play, "الصنف اللي بلا نوع مايختفيش: $play")
        assertEquals(1, s.itemsOfOtherTypes(), "صنف واحد من نشاط تاني مخفي")
        assertEquals(1, s.blankTypeCount(), "صنف واحد بلا نشاط")

        s.updateSettings { it.copy(businessType = "clothes") }
        val clothes = s.itemsForCurrentType().map { it.name }
        assertTrue("تيشيرت" in clothes, "صنف الملابس يظهر في الملابس: $clothes")
        assertFalse("جلسة ساعة" in clothes, "صنف البلايستيشن مايظهرش في الملابس: $clothes")
        assertTrue("صنف قديم" in clothes, "الصنف اللي بلا نوع مايختفيش في أي نشاط: $clothes")
    }

    @Test fun switchingActivityNeverTouchesItemData() {
        val s = shop()
        val file = File(s.dir, "shop.json")
        fun itemsJson(): String = Json.parseToJsonElement(file.readText()).jsonObject["items"]!!.jsonArray.toString()
        val before = itemsJson()
        s.updateSettings { it.copy(businessType = "clothes") }
        s.updateSettings { it.copy(businessType = "super") }
        s.updateSettings { it.copy(businessType = "play") }
        assertEquals(before, itemsJson(), "بيانات الأصناف في الملف مايتغيّرش بالتبديل بين الأنشطة")
    }

    @Test fun theCountsFollowTheActivity() {
        val s = shop()
        assertEquals(2, s.itemsForCurrentType().size, "البلايستيشن: جلسته + الصنف اللي بلا نوع")
        s.updateSettings { it.copy(businessType = "super") }
        assertEquals(1, s.itemsForCurrentType().size, "السوبر ماركت: الصنف اللي بلا نوع بس")
        assertEquals(2, s.itemsOfOtherTypes(), "الاتنين التانيين مش بتوع النشاط ده")
        assertEquals(1, s.blankTypeCount(), "الصنف اللي بلا نوع لسه ظاهر وعليه العلامة")
    }
}
