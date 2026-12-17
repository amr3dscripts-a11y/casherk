package pos

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import pos.ui.barDialogBodyHeight

/**
 * دايلوج بيع البار: الإجمالي و«تحصيل كاش» لازم يبقوا **مثبتين في الفوتر** وظاهرين على ٩٠٠×٦٠٠
 * من غير سكرول. العيب اللي كان: الفوتر كان جوه المحتوى اللي بيسكرول، فعلى ٩٠٠×٦٠٠ كان بيقع
 * تحت حد الشاشة ومش باين — الكاشير كان بيشوف «إغلاق» بس ومش عارف يحصّل.
 */
class BarSaleFooterTest {

    private fun source(name: String) = SrcFiles.read("src/main/kotlin/pos/ui/$name")

    /** جسم دالة من أول اسمها لحد آخر قوس بيتقفل */
    private fun block(src: String, startMarker: String): String {
        val i = src.indexOf(startMarker)
        assertTrue(i >= 0, "مش لاقي $startMarker في الكود")
        var depth = 0
        var j = i
        while (j < src.length) {
            when (src[j]) {
                '{' -> depth++
                '}' -> { depth--; if (depth == 0) return src.substring(i, j + 1) }
            }
            j++
        }
        return src.substring(i)
    }

    @Test fun thePayButtonSitsInThePinnedFooterNotInsideTheScroll() {
        val body = block(source("PlayStationScreen.kt"), "private fun BarSaleDialog(")
        val footer = block(body, "confirmButton = {")
        assertTrue(footer.contains("تحصيل كاش"), "زرار «تحصيل كاش» لازم يبقى في الفوتر المثبت")
        assertTrue(footer.contains("الإجمالي"), "الإجمالي لازم يبقى معاه في نفس الفوتر")
        val content = body.substringAfter("text = {")
        assertFalse(content.contains("تحصيل كاش"), "زرار الدفع مايرجعش جوه المحتوى اللي بيسكرول")
        assertFalse(content.contains("PrimaryBtn(\"تحصيل كاش\""), "ولا نسخة تانية منه جوه السكرول")
    }

    @Test fun theListsScrollInsideAHeightThatFitsTheWindow() {
        // ٩٠٠×٦٠٠: المحتوى 368 بعد العنوان والفوتر
        assertEquals(368, barDialogBodyHeight(600f), "ارتفاع محتوى دايلوج البار على ٦٠٠ بكسل")
        // البحث ٥٨ + السلة ١١٠ كتير = لازم يفضل مكان لصفين على الأقل من قايمة الأصناف (٧٦ للصف)
        val listRoom = barDialogBodyHeight(600f) - 58 - 110
        assertTrue(listRoom >= 2 * 76, "لازم يفضل مكان لصفين كاملين على الأقل، فاضل $listRoom")
        // نافذة قصيرة أوي: مفيش رقم سالب
        assertEquals(240, barDialogBodyHeight(200f), "النافذة القصيرة بتاخد الحد الأدنى مش رقم سالب")
        // نافذة كبيرة: مفيش تمدد بلا حدود
        assertEquals(520, barDialogBodyHeight(1400f), "المحتوى بيتقفل على ٥٢٠ في النافذة الكبيرة")
    }
}
