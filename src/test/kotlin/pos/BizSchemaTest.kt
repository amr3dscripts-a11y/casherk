package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** مخطط النشاط: صنف بوحدة أو قسم أو نوع من نشاط تاني مايتحفظش، والمخطط نفسه جاي من الملف */
class BizSchemaTest {
    private fun store(): Store {
        val dir = Files.createTempDirectory("bizschema")
        return Store(dir.toFile())
    }

    @Test fun playShopRefusesKiloAndLitre() {
        val s = store()
        s.setBusinessType("play", true)
        val tea = s.addItem("شاي", "مشروبات", 15.0, 5.0, "2026-01-01", 10, 2)
        assertNull(BizSchema.checkItem(s.db.settings, tea), "الشاي المفروض يعدي")
        assertNotNull(BizSchema.checkItem(s.db.settings, tea.copy(unitType = "kg")), "الكيلو في بلايستيشن لازم يترفض")
        assertNotNull(BizSchema.checkItem(s.db.settings, tea.copy(unitType = "l")), "اللتر في بلايستيشن لازم يترفض")
        assertNotNull(BizSchema.checkItem(s.db.settings, tea.copy(unitType = "m")), "المتر في بلايستيشن لازم يترفض")
    }

    @Test fun playShopRefusesForeignGroup() {
        val s = store()
        s.setBusinessType("play", true)
        val tea = s.addItem("شاي", "مشروبات", 15.0, 5.0, "2026-01-01", 10, 2)
        assertNotNull(BizSchema.checkItem(s.db.settings, tea.copy(group = "هدوم")), "قسم هدوم في بلايستيشن لازم يترفض")
        assertNull(BizSchema.checkItem(s.db.settings, tea.copy(group = "سناكس")), "سناكس قسم مسموح")
        assertNull(BizSchema.checkItem(s.db.settings, tea.copy(group = "أخرى")), "أخرى موجودة في كل نشاط")
    }

    @Test fun foreignTypeStampIsRefused() {
        val s = store()
        s.setBusinessType("play", true)
        val tea = s.addItem("شاي", "مشروبات", 15.0, 5.0, "2026-01-01", 10, 2)
        assertNotNull(BizSchema.checkItem(s.db.settings, tea.copy(type = "super"), isNew = true), "صنف جديد مختوم على سوبر ماركت مايتحفظش في بلايستيشن")
    }

    @Test fun saveIsActuallyBlocked() {
        val s = store()
        s.setBusinessType("play", true)
        val tea = s.addItem("شاي", "مشروبات", 15.0, 5.0, "2026-01-01", 10, 2)
        val err = s.upsertItem(tea.copy(unitType = "kg"))
        assertNotNull(err, "الحفظ لازم يرفض ويرجع سبب")
        assertEquals("piece", s.db.items.first { it.id == tea.id }.unitType, "الصنف ما اتغيرش في الملف")
    }

    @Test fun schemaComesFromTheEditableFile() {
        assertTrue(BizSchema.fromFile, "المخطط لازم يتقرأ من biz-schema.json")
        val s = store()
        s.setBusinessType("play", true)
        assertEquals(setOf("piece"), BizSchema.unitsOf(s.db.settings))
        val cam = s.db.settings.copy(businessType = "camera")
        assertTrue("m" in BizSchema.unitsOf(cam), "الكاميرات فيها متر (الكابل بالمتر)")
        val sup = s.db.settings.copy(businessType = "super")
        assertEquals(setOf("piece", "kg", "l"), BizSchema.unitsOf(sup))
    }
}
