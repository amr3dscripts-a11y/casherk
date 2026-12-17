package pos

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import pos.ui.stockHeaderTexts

/**
 * نصوص الهيدر: اللي بيتعرض لازم يقعد في المساحة، والنص الكامل يبان عند الدوس.
 * العيب اللي كان: سطر المخزون على ٩٠٠×٦٠٠ كان أطول من المساحة فاتقطع في نصه
 * («6 بلا · نشاط تاني مش ظ...»)، وكارت «إجمالي الفروقات» كان الليبل بيتكسر جوّه الكلمة.
 * التعديل التاني: «بلا نشاط» نفسها كانت بتاكل عرض السطر الضيق وتقصّ الرقم («6 بلا ن…»)،
 * فطلعت من السطر اللي بيتعرض وبقت في النص الكامل بس.
 */
class HeaderTextTest {

    private fun source(path: String) = SrcFiles.read(path)

    @Test fun theStockHeaderShowsAShortLineAndKeepsTheRestForTheTap() {
        val (shown, full) = stockHeaderTexts(count = 6, value = "10,360", warehouse = "", blankType = 6, otherType = 2, narrow = true)
        assertEquals("6 صنف · 10,360 ج.م", shown, "اللي بيتعرض على الشاشة الضيقة: العدد والقيمة بس")
        assertFalse(shown.contains("بلا نشاط"), "«بلا نشاط» مش بتاكل مساحة السطر الضيق — مكانها النص الكامل")
        assertFalse(shown.contains("نشاط تاني"), "جملة «نشاط تاني» مش بتدخل السطر اللي بيتعرض")
        assertTrue(full.contains("6 بلا نشاط"), "النص الكامل فيه عدد الأصناف اللي بلا نشاط")
        assertTrue(full.contains("2 نشاط تاني مش ظاهرين"), "النص الكامل فيه عدد الأصناف اللي من نشاط تاني")
        assertTrue(full.startsWith(shown), "النص الكامل بيبدأ باللي ظاهر — مفيش معلومة اتغيرت")
    }

    @Test fun theShownStockLineFitsAtNineHundred() {
        val (shown, _) = stockHeaderTexts(count = 128, value = "1,234,567", warehouse = "", blankType = 128, otherType = 12, narrow = true)
        // تقدير محافظ لعرض السطر: ٩ بايت للحرف عند fs 18 (الليبل بياخد نص المساحة على ٩٠٠)
        assertTrue(shown.length * 9 <= 470, "السطر اللي بيتعرض لازم يقعد في المساحة (${shown.length} حرف)")
        assertEquals("128 صنف · 1,234,567 ج.م", shown, "أطول سطر ممكن على الضيقة = العدد + القيمة، من غير أي زيادة")
    }

    @Test fun theWideScreenStillGetsTheWarehouseLine() {
        val (shown, full) = stockHeaderTexts(count = 6, value = "10,360", warehouse = "4,000", blankType = 0, otherType = 0, narrow = false)
        assertTrue(shown.contains("قيمة المحل بالتكلفة"), "الشاشة الواسعة زي ما هي")
        assertTrue(shown.contains("المخزن 4,000 ج.م"), "وعمود المخزن بيظهر فيها")
        assertEquals(shown, full, "مفيش حاجة مخبية لما كل حاجة ظاهرة")
    }

    @Test fun theWideScreenStillShowsTheBlankCountInTheShownLine() {
        val (shown, _) = stockHeaderTexts(count = 6, value = "10,360", warehouse = "4,000", blankType = 6, otherType = 0, narrow = false)
        assertTrue(shown.contains("6 بلا نشاط"), "الواسعة مابتتغيرش — «بلا نشاط» بتفضل في السطر")
    }

    @Test fun theStatCardLabelNeverBreaksInsideAWord() {
        val theme = source("src/main/kotlin/pos/ui/Theme.kt")
        val i = theme.indexOf("fun StatCard(")
        assertTrue(i >= 0, "مش لاقي StatCard")
        val body = theme.substring(i, theme.indexOf("/** بديل AlertDialog", i))
        assertTrue(body.contains("maxWidth < dp(360)"), "الكارت الضيق بيحط الليبل فوق الرقم بدل ما يزنقه")
        assertTrue(body.contains("maxLines = 1, overflow = TextOverflow.Ellipsis"), "الليبل سطر واحد بيتقص بنقط")
        assertTrue(body.contains("full = true"), "والدوس بيفتح النص كامل")
    }
}
