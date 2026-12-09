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

    /** مفيش نوع بيورّث قسم مش بتاعه: ده اللي أمرو خايف منه في التجربة (الأنواع بتتسرّب لبعض) */
    @Test fun noTypeInheritsAnotherTypesSection() {
        val owners = mapOf(
            "coils" to setOf("vape", "spare"),
            "liquids" to setOf("vape", "spare"),
            "preorders" to setOf("sweets", "spare"),
            "workorders" to setOf("camera", "spare"),
            "serial" to setOf("mobile", "camera", "spare"),
            "testing" to setOf("spare"),
            "repairs" to setOf("mobile", "spare"),
            "ps" to setOf("play")
        )
        val bad = ArrayList<String>()
        BusinessTypes.all.forEach { t ->
            owners.forEach { (tab, allowed) -> if (tab in t.sections && t.id !in allowed) bad += t.id + ":" + tab }
        }
        assertTrue(bad.isEmpty(), "أقسام بتتسرّب لنوع مش بتاعها: " + bad.joinToString("، "))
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
