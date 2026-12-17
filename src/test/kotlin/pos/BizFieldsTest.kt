package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * حقول شاشة الصنف بتيجي من مخطط النشاط، والقسم مش قايمة مقفولة.
 * الحراسة: محل موبايلات مايتعرضش له مقاسات هدوم، ومحل بيبيع قسم من عنده مايتقفلش.
 */
class BizFieldsTest {
    private fun store(): Store = Store(Files.createTempDirectory("bizfields").toFile())

    /** جدول النشاط ← حقوله. أي حقل يزيد أو يقل عن الجدول ده الاختبار بيقع. */
    private val expected: Map<String, Set<String>> = mapOf(
        "super" to setOf("packs", "madeInShop"),
        "wholesale" to emptySet(),
        "mobile" to setOf("serials"),
        "spare" to setOf("models"),
        "restaurant" to setOf("mods", "madeInShop"),
        "play" to setOf("mods", "madeInShop"),
        "sweets" to setOf("packs", "mods", "madeInShop"),
        "gold" to emptySet(),
        "vape" to emptySet(),
        "camera" to setOf("device", "project", "serials"),
        "clothes" to setOf("sizes", "colors"),
        "electric" to emptySet(),
        "general" to setOf("madeInShop")
    )

    @Test fun everyActivityShowsOnlyItsOwnFields() {
        val s = store()
        expected.forEach { (type, fields) ->
            val settings = s.db.settings.copy(businessType = type)
            assertEquals(fields, BizSchema.fieldsOf(settings), "حقول النشاط «$type» غلط")
        }
    }

    @Test fun aMobileShopHasNoClothesSizes() {
        val s = store()
        s.setBusinessType("mobile", true)
        assertFalse(BusinessTypes.hasField(s.db.settings, "sizes"), "محل موبايلات مالهوش مقاسات S/M/L")
        assertFalse(BusinessTypes.hasField(s.db.settings, "mods"), "محل موبايلات مالهوش إضافات كافيه")
        assertFalse(BusinessTypes.hasField(s.db.settings, "madeInShop"), "محل موبايلات مالهوش «معمول في المحل»")
        val clothes = s.db.settings.copy(businessType = "clothes")
        assertTrue(BusinessTypes.hasField(clothes, "sizes"), "الهدوم لازم يبقى فيها مقاسات")
    }

    @Test fun aRealShopGroupIsNotBlockedAnyMore() {
        val s = store()
        s.setBusinessType("mobile", true)
        val sugar = s.addItem("سكرية شاومي", "سكريتات", 60.0, 40.0, "2026-12-11", 5, 1)
        assertNull(BizSchema.checkItem(s.db.settings, sugar), "قسم «سكريتات» في محل موبايلات مايتقفلش")
        assertNull(s.upsertItem(sugar.copy(salePrice = 65.0)), "الحفظ مايرفضش قسم من عند المحل")
        assertTrue(BizSchema.violations(s.db.settings, s.db.items).none { it.id == sugar.id }, "الصنف اتحسب مخالف وهو سليم")
        val inv = s.sell(listOf(SaleLine(itemId = sugar.id, name = sugar.name, price = 65.0, qty = 1, cost = 40.0)), null, null, Pay.CASH, 65.0)
        assertTrue(inv > 0, "الصنف بقسمه الحقيقي مااتبعش")
    }

    @Test fun aUnitFromAnotherActivityIsStillBlocked() {
        val s = store()
        s.setBusinessType("mobile", true)
        val sugar = s.addItem("سكرية شاومي", "سكريتات", 60.0, 40.0, "2026-12-11", 5, 1)
        assertNotNull(BizSchema.checkItem(s.db.settings, sugar.copy(unitType = "kg")), "الكيلو في محل موبايلات لازم يترفض")
        assertNotNull(s.upsertItem(sugar.copy(unitType = "kg")), "الحفظ لازم يرفض الوحدة الغريبة")
        // الحفظ اترفض، فالمخزون لسه سليم — والفحص بيمسك النسخة الغريبة لو دخلت من طريق تاني (استيراد/ملف قديم)
        assertTrue(BizSchema.violations(s.db.settings, listOf(sugar.copy(unitType = "kg"))).any { it.id == sugar.id },
            "الصنف الغريب مااتحسبش مخالف")
        assertTrue(BizSchema.violations(s.db.settings, s.db.items).none { it.id == sugar.id }, "الصنف السليم اتحسب مخالف")
    }

    @Test fun anItemStampedWithAnotherActivityIsRefused() {
        val s = store()
        s.setBusinessType("mobile", true)
        val sugar = s.addItem("سكرية شاومي", "سكريتات", 60.0, 40.0, "2026-12-11", 5, 1)
        assertNotNull(BizSchema.checkItem(s.db.settings, sugar.copy(type = "super"), isNew = true), "صنف مختوم على سوبر ماركت مايتحفظش في موبايلات")
    }
}
