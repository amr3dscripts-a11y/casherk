package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertFalse

/**
 * ملصق الميزان: التقسيم لازم يستهلك أرقام الملصق كلها.
 * الشكل الافتراضي (بادئة «2» + كود 5 + قيمة 5 = 11 رقم) كان بيقرا ملصق 13 رقم ويسيب آخر رقمين
 * على الأرض — يعني ملصقين مختلفين بيتقروا نفس الصنف بنفس الوزن.
 */
class ScaleLabelTest {

    private fun store(prefix: String = "2", codeLen: Int = 5, valLen: Int = 5): Store {
        val s = Store(Files.createTempDirectory("scale").toFile())
        s.updateSettings { it.copy(looseItems = true, scalePrefix = prefix, scaleCodeLen = codeLen, scaleValLen = valLen, scaleMode = "weight") }
        return s
    }

    /** صنف بالكيلو كوده 12345 (الجرام = 1000 في الوحدة) */
    private fun kiloItem(s: Store): Item =
        s.addItem("فراخ", "لحوم ودواجن", 100.0, 80.0, today(), 10, 2, "12345", noStock = false)
            .let { made -> s.upsertItem(s.db.items.first { it.id == made.id }.copy(unitType = "kg")); s.db.items.first { it.id == made.id } }

    // ١) الشكل المطابق بالظبط بيتقري صح: 2 + 12345 + 00500 = 11 رقم = 500 جرام
    @Test
    fun exactLabelParses() {
        val s = store()
        val it0 = kiloItem(s)
        val hit = s.parseScale("21234500500")
        assertNotNull(hit, "ملصق مطابق للشكل الافتراضي لازم يتقري")
        assertEquals(it0.id, hit.first.id)
        assertEquals(500, hit.second, "500 جرام")
    }

    // ٢) ملصق 13 رقم على الشكل الافتراضي (11 رقم) لازم يترفض — مش يتقري ويسيب رقمين على الأرض
    @Test
    fun longerLabelWithUnusedDigitsIsRejected() {
        val s = store()
        kiloItem(s)
        assertNull(s.parseScale("2123450050011"), "ملصق فيه أرقام مش داخلة في الشكل لازم يترفض")
        assertNull(s.parseScale("2123450050099"), "ونفس الحكاية مع رقمين مختلفين — مش يتقروا نفس الوزن")
        assertTrue(s.looksLikeScaleLabel("2123450050011"), "الملصق المرفوض بيتعرف كملصق ميزان — مش بيروح للإضافة السريعة كباركود صنف")
    }

    // ٣) لو الشكل نفسه 13 رقم (كود 6 + قيمة 6) الملصق بيتقري كله
    @Test
    fun thirteenDigitLayoutParsesWhenConfigured() {
        val s = store(prefix = "2", codeLen = 6, valLen = 6)
        val it0 = s.addItem("فراخ", "لحوم ودواجن", 100.0, 80.0, today(), 10, 2, "123456").let { made -> s.upsertItem(s.db.items.first { it.id == made.id }.copy(unitType = "kg")); s.db.items.first { it.id == made.id } }
        val hit = s.parseScale("2123456000500")
        assertNotNull(hit, "الشكل 1+6+6 = 13 لازم يقرا الملصق كله")
        assertEquals(it0.id, hit.first.id)
        assertEquals(500, hit.second, "500 جرام")
    }

    // ٤) ملصق ببادئة غير معروفة مرفوض، وبيتعرف إنه ملصق ميزان عشان مايروحش للإضافة السريعة
    @Test
    fun unknownPrefixIsRejectedButRecognisedAsScaleLabel() {
        val s = store()
        kiloItem(s)
        assertNull(s.parseScale("31234500500"), "بادئة مش بتاعة الميزان")
        assertTrue(s.looksLikeScaleLabel("3123450050011"), "13 رقم كلهم أرقام = ملصق ميزان لازم يتعرف ويترفض برسالة")
        assertTrue(s.looksLikeScaleLabel("2123450050011"))
        assertFalse(s.looksLikeScaleLabel("6221234"), "باركود عادي مش ملصق ميزان")
        assertFalse(s.looksLikeScaleLabel("شاي"), "اسم مش رقم")
    }
}
