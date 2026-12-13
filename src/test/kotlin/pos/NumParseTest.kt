package pos

import pos.data.money
import pos.data.plainNum
import pos.data.parseNum
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * التست الحاكم للفاصلة: اللي البرنامج بيعرضه لازم البرنامج نفسه يقراه.
 * `parse(money(x)) == x` لأي مبلغ — وده اللي بيكشف إن المُنسّق بيحط فاصلة آلاف والمحلّل بيفهمها عشرية.
 */
class NumParseTest {

    private fun round2(x: Double) = Math.round(x * 100.0) / 100.0

    /**
     * الخاصية ١ (تنسيق وقراءة): parse(money(x)) == round2(x).
     * مش == x — لأن money() بتقرّب لقرشين، فالمساواة مع x مستحيلة لأي رقم بأكتر من رقمين عشريين.
     */
    @Test
    fun parseOfMoneyEqualsRound2() {
        val vals = listOf(12.5, 1250.5, 999.99, 1000.0, 12500.75, 0.0, 3.0, 1234567.89, 12.345, 0.001, 999.999, 42.5)
        vals.forEach { x ->
            val shown = money(x)
            assertEquals(round2(x), parseNum(shown).value, "money($x) = «$shown»")
        }
    }

    /**
     * الخاصية ٢ (اللي أهم): فتح وحفظ من غير تعديل مايغيّرش القيمة المخزّنة.
     * بنحاكي الخانة: بتتعرض money(x)، ولو المستخدم مالمسهاش بنكتب x الأصلية زي ما هي.
     */
    @Test
    fun openAndSaveWithoutEditKeepsStoredValue() {
        // الخانة بتتحقن بـplainNum (من غير فاصلة آلاف وبدقة كاملة)، فالحفظ من غير تعديل بيكتب نفس القيمة
        listOf(18.536, 0.30000000000000004, 12.345, 1250.5, 999.999, 0.001, 42.5, 12500.7549).forEach { stored ->
            val shown = plainNum(stored)
            val written = if (shown == plainNum(stored)) stored else parseNum(shown).value
            assertEquals(stored, written, "فتح وحفظ من غير تعديل غيّر $stored (اتعرض «$shown»)")
            assertEquals(stored, parseNum(shown).value, "الخانة «$shown» مش بتتقري لنفس القيمة")
        }
    }

    @Test
    fun plainSeedHasNoInjectedThousandsSeparator() {
        assertEquals("1250.5", plainNum(1250.5))
        assertEquals("1250", plainNum(1250.0))
        assertEquals("18.536", plainNum(18.536))
        assertEquals("0.30000000000000004", plainNum(0.30000000000000004))
        assertEquals("42.5", plainNum(42.5))
        assertTrue(!plainNum(1234567.89).contains(","), "ممنوع فاصلة آلاف محقونة")
    }

    @Test
    fun decimalCommaIsDecimal() {
        // «12,50» رقمين بعد الفاصلة → عشرية
        assertEquals(12.5, parseNum("12,50").value)
        assertEquals(12.5, parseNum("12,5").value)
        assertEquals(0.99, parseNum("0,99").value)
    }

    @Test
    fun thousandsCommaIsThousandsButSaysSo() {
        val p = parseNum("1,250")
        assertEquals(1250.0, p.value)
        assertTrue(p.note.isNotBlank(), "فاصلة آلاف لازم تسيب ملاحظة على الصف")
        assertEquals(12500.0, parseNum("12,500").value)
    }

    @Test
    fun bothSeparatorsLastOneWins() {
        assertEquals(1250.5, parseNum("1,250.50").value)
        assertEquals(1250.5, parseNum("1.250,50").value)
        assertEquals(1234567.89, parseNum("1,234,567.89").value)
        assertEquals(1234567.89, parseNum("1.234.567,89").value)
    }

    @Test
    fun garbageIsNullNeverZero() {
        assertNull(parseNum("").value)
        assertNull(parseNum("abc").value)
        assertNull(parseNum("1,2,3").value)
        assertNull(parseNum("12,5000").value)
        assertNull(parseNum("12.5.7").value)
        assertNull(parseNum("١٢٥").value, "الأرقام العربية-الهندية مش مدعومة لحد ما تتعمل صريحة")
    }

    @Test
    fun signAndSpacesAreHandled() {
        assertEquals(-1250.5, parseNum("-1,250.50").value)
        assertEquals(1250.5, parseNum(" 1,250.50 ").value)
        assertEquals(1250.5, parseNum("1250.50").value)
    }
}

/** المواقع الأربعة اللي كانت بتقرا الفاصلة غلط — تست لكل واحدة بمدخل «12,50» و«1,250.50» */
class NumParseSitesTest {

    @Test
    fun addonsSplitOnArabicCommaOnlyAndKeepDecimalPrice() {
        // «حليب: 12,50» إضافة واحدة بسعر ١٢.٥ — مش إضافتين
        val one = pos.data.parseModsText("حليب: 12,50")
        assertEquals(1, one.size)
        assertEquals("حليب", one[0].name)
        assertEquals(12.5, one[0].price)

        val big = pos.data.parseModsText("حليب: 1,250.50")
        assertEquals(1, big.size)
        assertEquals(1250.5, big[0].price)

        val many = pos.data.parseModsText("سكر زيادة، حليب: 5، بدون بصل")
        assertEquals(3, many.size)
        assertEquals(listOf(0.0, 5.0, 0.0), many.map { it.price })
        assertEquals(listOf("سكر زيادة", "حليب", "بدون بصل"), many.map { it.name })
    }

    @Test
    fun addonPriceRoundTripsThroughMoney() {
        // اللي بيتعرض لازم يتقرا صح: إضافة سعرها ١٢٥٠.٥ بتتعرض «1,250.50» ولازم تفضل ١٢٥٠.٥
        listOf(12.5, 1250.5, 999.99, 1000.0).forEach { x ->
            val text = "حليب: " + pos.data.money(x)
            val back = pos.data.parseModsText(text)
            assertEquals(1, back.size, "«$text» لازم تفضل إضافة واحدة")
            assertEquals(x, back[0].price, "«$text»")
        }
    }

    @Test
    fun addonGarbageIsFlaggedNotSilent() {
        assertEquals(0.0, pos.data.parseModsText("حليب: abc")[0].price)
        assertTrue(pos.data.modsTextNotes("حليب: abc").isNotEmpty(), "سعر مش مفهوم لازم يطلع ملاحظة")
        assertTrue(pos.data.modsTextNotes("حليب: 1,250").isNotEmpty(), "فاصلة آلاف لازم تسيب ملاحظة")
        assertTrue(pos.data.modsTextNotes("حليب: 12,50").isEmpty(), "١٢,٥ واضحة — مفيش ملاحظة")
        assertTrue(pos.data.modsTextNotes("بدون بصل").isEmpty())
    }

    @Test
    fun priceAndQtySitesReadDecimalComma() {
        // نفس المدخلات على دالة القراءة المشتركة اللي المواقع التانية بتستخدمها
        assertEquals(12.5, pos.data.parseNum("12,50").value)          // سعر المقاس / سعر الطلب / قيمة المرتجع
        assertEquals(1250.5, pos.data.parseNum("1,250.50").value)     // مخرجات money() نفسها
        assertNull(pos.data.parseNum("12,50x").value)                 // مش مفهوم = null، والواجهة بتعرض رسالة
    }
}
