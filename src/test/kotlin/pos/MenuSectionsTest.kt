package pos

import kotlin.test.Test
import kotlin.test.assertTrue
import pos.data.BizTabs
import pos.data.BusinessTypes

/** كل مفتاح في القايمة لازم يكون قسم معروف، وإلا الفلتر بيرميه والشاشة تختفي من غير ما حد ياخد باله */
class MenuSectionsTest {
    @Test fun everyMenuKeyIsAKnownSection() {
        val missing = BizTabs.usedByMenu.filter { it !in BizTabs.all }
        assertTrue(missing.isEmpty(), "أقسام في القايمة ومش في القايمة المرجعية: $missing")
    }

    @Test fun vanDeliveryAndReceiveAreOwnedByEveryType() {
        val must = listOf("van", "delivery", "receive")
        BusinessTypes.all.forEach { t ->
            must.forEach { k ->
                assertTrue(k in t.sections, "النوع ${t.id} مش مالك القسم $k")
            }
        }
    }
}
