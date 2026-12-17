package pos

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import pos.data.BizSchema
import pos.data.BusinessTypes
import pos.data.DemoSeed
import pos.data.Settings

/**
 * بيانات المحل التجريبي (CASHERK_DEMO=1) لازم تبقى من نشاط المحل نفسه.
 *
 * العيب اللي كان: السيد كان بيحط ٥ أصناف موبايلات في أي محل — محل بلايستيشن كافيه
 * كان بيقوم بكفرات وشواحن، والمطعم بأصناف موبايلات. التست ده بيلف على **كل** الأنواع:
 * كل صنف لازم يكون في مجموعة من مجموعات النوع، ومختوم بنوعه، ومخطط النشاط يقبله.
 */
class DemoSeedTest {

    @Test fun everyActivityGetsItemsThatBelongToIt() {
        for (t in BusinessTypes.all) {
            val s = Settings(businessType = t.id, groups = t.groups)
            val list = DemoSeed.itemsFor(t.id)
            assertTrue(list.size >= 4, "نشاط ${t.label}: أصناف تجريبية قليلة أوي (${list.size})")
            for (x in list) {
                assertTrue(x.group in t.groups, "نشاط ${t.label}: الصنف «${x.name}» في مجموعة «${x.group}» مش من مجموعات النشاط")
                assertTrue(x.sale > 0.0, "نشاط ${t.label}: الصنف «${x.name}» من غير سعر بيع")
            }
            val (items, _) = DemoSeed.build(t.id, 1, "2026-12-17")
            for (it0 in items) {
                assertTrue(it0.type == t.id, "نشاط ${t.label}: الصنف «${it0.name}» مش مختوم بنوع النشاط")
                val why = BizSchema.checkItem(s, it0, isNew = true)
                assertTrue(why == null, "نشاط ${t.label}: مخطط النشاط رفض الصنف «${it0.name}» — $why")
            }
        }
    }

    @Test fun thePlayStationShopGetsNoRestaurantDishes() {
        val names = DemoSeed.itemsFor("play").map { it.name }
        for (dish in listOf("كشري", "مشويات مشكلة", "أم علي")) {
            assertFalse(names.any { it.contains(dish) }, "محل بلايستيشن مابيقومش بـ«$dish»")
        }
    }

    @Test fun theClothesShopGetsNoFood() {
        val names = DemoSeed.itemsFor("clothes").map { it.name }
        for (food in listOf("شاي", "قهوة", "كشري", "عصير")) {
            assertFalse(names.any { it.contains(food) }, "محل ملابس مابيقومش بـ«$food»")
        }
    }

    @Test fun theMobileShopGetsNoSupermarketGoods() {
        val names = DemoSeed.itemsFor("mobile").map { it.name }
        for (g in listOf("أرز", "لبن", "زيت", "مكرونة")) {
            assertFalse(names.any { it.contains(g) }, "محل موبايلات مابيقومش بـ«$g»")
        }
    }
}
