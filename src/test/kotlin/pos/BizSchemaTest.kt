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

    /** القسم مش قايمة مقفولة (قرار أستاذ عمرو ١١ ديسمبر): المحل بيضيف قسمه، والمنع على الوحدة والنشاط بس */
    @Test fun groupsStayOpenForTheShop() {
        val s = store()
        s.setBusinessType("play", true)
        val tea = s.addItem("شاي", "مشروبات", 15.0, 5.0, "2026-01-01", 10, 2)
        assertNull(BizSchema.checkItem(s.db.settings, tea.copy(group = "هدوم")), "قسم من برّه القايمة مايتقفلش")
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

    // ٦) الملابس والكهربا نشاطين كاملين: وحدات وأقسام من الملف، ونفس الأقسام في الكود
    @Test fun clothesAndElectricAreFullActivities() {
        val s = store()
        // كل نشاط في الكود له مخطط، وأقسامه في الكود كلها موجودة في الملف
        BusinessTypes.all.forEach { t ->
            val r = BizSchema.of(t.id)
            assertTrue(r.units.isNotEmpty(), "نشاط ${t.id} من غير وحدات")
            assertTrue(r.groups.containsAll(t.groups), "أقسام ${t.id} في الملف ناقصة عن الكود")
        }
        // الملابس: قطعة بس، والأقسام موجودة، وصنف بمقاس ولون بيعدي
        val cl = s.db.settings.copy(businessType = "clothes")
        // قرار أمر: الملابس كيلو أو وحدة — وضع واحد للمحل، والاتنين مسموحين في المخطط
        assertEquals(setOf("piece", "kg"), BizSchema.unitsOf(cl))
        assertTrue("أحذية" in BizSchema.groupsOf(cl))
        assertTrue("بقالة" !in BizSchema.groupsOf(cl))
        assertNull(BizSchema.checkItem(cl, Item(id = "c1", name = "تيشيرت", group = "رجالي", unitType = "piece"), isNew = true))
        // القسم مفتوح (قرار أستاذ عمرو): «بقالة» في محل هدوم قسم بيضيفه صاحب المحل ومش ممنوع
        assertNull(BizSchema.checkItem(cl, Item(id = "c2", name = "تيشيرت", group = "بقالة", unitType = "piece"), isNew = true))
        // الكيلو خيار للمحل مش قاعدة: صنف كيلو جديد مرفوض ووضع الوزن مقفول، ومقبول لما يتفتح
        assertNotNull(BizSchema.checkItem(cl, Item(id = "c3", name = "قماش", group = "رجالي", unitType = "kg"), isNew = true))
        val clKg = cl.copy(looseItems = true)
        assertNull(BizSchema.checkItem(clKg, Item(id = "c4", name = "قماش", group = "رجالي", unitType = "kg"), isNew = true))
        // الكهربا: متر وقطعة، من غير كيلو ولا لتر
        val el = s.db.settings.copy(businessType = "electric")
        assertEquals(setOf("piece", "m"), BizSchema.unitsOf(el))
        assertTrue("أسلاك وكابلات" in BizSchema.groupsOf(el))
        assertNull(BizSchema.checkItem(el, Item(id = "e1", name = "سلك ٢٫٥ مم", group = "أسلاك وكابلات", unitType = "m"), isNew = true))
        assertNotNull(BizSchema.checkItem(el, Item(id = "e2", name = "سلك", group = "أسلاك وكابلات", unitType = "kg"), isNew = true))
        // اختيار النوع من غير كود: بيحفظ النوع وبيجيب أقسامه
        val s2 = store()
        assertTrue(s2.setBusinessType("clothes", true))
        assertEquals("clothes", s2.db.settings.businessType)
        assertTrue("حريمي" in s2.db.settings.groups)
    }
}
