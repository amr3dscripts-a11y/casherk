package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertFalse

/**
 * الباركود المكرر: الرفض في البيانات نفسها (addItem/upsertItem) مش في الشاشة بس،
 * والرسالة بتقول الباركود تبع أنهي صنف. قبل كده المسح كان بيبيع أول تطابق = صنف غلط.
 */
class BarcodeDupTest {

    private fun store(): Store = Store(Files.createTempDirectory("dupbc").toFile())

    @Test
    fun secondItemWithSameBarcodeIsRejected() {
        val s = store()
        s.addItem("كفر", "كفرات", 100.0, 60.0, "2026-01-01", 5, 1, "555")
        var msg = ""
        try {
            s.addItem("كفر تاني", "كفرات", 200.0, 90.0, "2026-01-01", 3, 1, "555")
        } catch (e: Store.DuplicateBarcode) { msg = e.message ?: "" }
        assertTrue(msg.contains("555"), "الرسالة لازم تقول الباركود: $msg")
        assertTrue(msg.contains("كفر"), "والرسالة لازم تقول الباركود تبع أنهي صنف: $msg")
        assertEquals(1, s.db.items.count { it.barcode == "555" }, "مفيش صنف تاني اتسجل بنفس الباركود")
    }

    @Test
    fun packBarcodeConflictIsRejectedToo() {
        val s = store()
        s.addItem("علبة شاي", "بقالة", 50.0, 30.0, "2026-01-01", 5, 1, "111", 12, 40.0, "222")
        assertTrue(runCatching { s.addItem("صنف تاني", "بقالة", 10.0, 5.0, "2026-01-01", 1, 1, "222") }.isFailure,
            "باركود العلبة المحجوز مايتكررش كباركود قطعة")
        assertTrue(runCatching { s.addItem("صنف تالت", "بقالة", 10.0, 5.0, "2026-01-01", 1, 1, "333", 1, 0.0, "222") }.isFailure,
            "ولا كباركود علبة تاني")
    }

    @Test
    fun editingAnItemKeepsItsOwnBarcode() {
        val s = store()
        val a = s.addItem("كفر", "كفرات", 100.0, 60.0, "2026-01-01", 5, 1, "555")
        assertNull(s.upsertItem(a.copy(name = "كفر جديد")), "تعديل صنف من غير تغيير الباركود لازم يعدي")
        val b = s.addItem("شاحن", "شواحن", 80.0, 40.0, "2026-01-01", 2, 1, "777")
        val msg = s.upsertItem(b.copy(barcode = "555"))
        assertTrue(msg != null && msg.contains("555"), "تعديل صنف لباركود صنف تاني لازم يترفض: $msg")
        assertFalse(s.db.items.first { it.id == b.id }.barcode == "555", "والباركود مااتغيرش")
    }

    @Test
    fun emptyBarcodeIsFine() {
        val s = store()
        s.addItem("صنف أ", "أخرى", 10.0, 5.0, "2026-01-01", 1, 1, "")
        s.addItem("صنف ب", "أخرى", 10.0, 5.0, "2026-01-01", 1, 1, "")
        assertEquals(2, s.db.items.size, "الصنفين اللي من غير باركود مايتعارضوش")
    }
}
