package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * قاعدة تقريب واحدة: كل سطر بيتقرّب لقرشين، وإجمالي الفاتورة = مجموع الأسطر المقرّبة.
 * الاختبارات دي بتقفل القاعدة على كل الأشكال اللي بتتولد فيها الأسعار: الوزن، الذهب بالجرام،
 * وقت الجلسة، مقاس المشروب، وخصم العرض — وكمان الضريبة الاختيارية فوقهم.
 */
class RoundingTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("roundtest").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    // ١) الوزن: سطر الكيلو بيتقرّب لقرشين قبل الجمع — مش بنجمع ونقرّب في الآخر
    @Test fun weightLinesRoundBeforeSum() {
        val one = SaleLine(itemId = "x", name = "لحمة", price = 24.99, qty = 333, scale = 1000, unitWord = "كجم")
        assertEquals(8.32, one.total)   // 8.32167
        val s = newStore(); val m = manager(s)
        val item = s.addItem("لحمة", "لحوم", 24.99, 10.0, "2026-01-01", 2000, 1)
        s.startShift(m, 0.0)
        val id = s.sell(List(3) { SaleLine(item.id, "لحمة", 24.99, 333, 1, 1000, "كجم") }, m, null, Pay.CASH, 30.0)
        assertTrue(id > 0, "الفاتورة اترفضت")
        val inv = s.db.invoices.last()
        assertEquals(24.96, inv.total)   // ٣ × ٨.٣٢؛ تقريب المجموع مرة واحدة كان هيدي ٢٤.٩٧
    }

    // ٢) الذهب بالجرام: سعر القطعة بيتقرّب لقرشين، وسطرها زي أي سطر
    @Test fun goldGramRoundsToPiasters() {
        val s = newStore(); val m = manager(s)
        s.setGoldPrice24(3200.0)
        val g = s.addItem("خاتم", "ذهب", 0.0, 0.0, "2026-01-01", 2, 1)
        s.setItemGold(g.id, 18, 3.33, 12.5, 0.0)
        val item = s.db.items.first { it.id == g.id }
        assertEquals(2400.0, s.goldGramPrice(18, 3200.0))            // 3200 × 18 ÷ 24
        // 3.33 × 2400 + 12.5 × 3.33 = 8033.625 → ٨٠٣٣٫٦٣
        assertEquals(8033.63, s.goldPriceOf(item, 3200.0))
        val line = SaleLine(item.id, item.name, s.goldPriceOf(item, 3200.0), 1, karat = 18, weightG = 3.33)
        assertEquals(8033.63, line.total)
        assertEquals(16067.26, SaleLine(item.id, item.name, s.goldPriceOf(item, 3200.0), 2, karat = 18, weightG = 3.33).total)
    }

    // ٣) وقت الجلسة: الدقايق × سعر الساعة بيتقرّب لقرشين
    @Test fun sessionTimeRoundsToPiasters() {
        val s = newStore()
        assertEquals(28.06, s.psTimeTotal(45.5, 37))   // 28.05833
        assertEquals(1.67, s.psTimeTotal(10.0, 10))    // 1.66666
        assertEquals(0.0, s.psTimeTotal(50.0, 0))
        assertEquals(75.0, s.psTimeTotal(50.0, 90))
    }

    // ٤) مقاس المشروب: سعر المقاس بيدخل السطر قبل الضرب في العدد
    @Test fun drinkSizeModsJoinTheLine() {
        assertEquals(112.5, SaleLine("d1", "قهوة", 30.0, 3, mods = listOf(ItemMod("كبير", 7.5))).total)
        assertEquals(44.25, SaleLine("d2", "شاي", 12.5, 3, mods = listOf(ItemMod("لبن", 2.25))).total)   // 14.75 × 3
        assertEquals(10.0, SaleLine("d3", "حاجة", 3.333, 3).total)   // 9.999 → ١٠٫٠٠
    }

    // ٥) خصم العرض: نسبة على أسطر العرض بس، وبيتقرب لقرشين وبسقف إجماليها
    @Test fun offerDiscountRoundsToPiasters() {
        val s = newStore()
        val lines = listOf(SaleLine("a", "صنف", 33.33, 1), SaleLine("b", "صنف", 33.33, 1), SaleLine("c", "صنف", 33.33, 1))
        assertEquals(15.0, s.discountFor(Offer("o1", "خصم ١٥٪", "percent", 15.0), lines))   // 14.9985
        assertEquals(10.0, s.discountFor(Offer("o2", "خصم ١٠ جنيه", "amount", 10.0), lines))
        assertEquals(99.99, s.discountFor(Offer("o3", "خصم أكبر من الفاتورة", "amount", 500.0), lines))
        assertEquals(0.0, s.discountFor(null, lines))
    }

    // ٦) الضريبة: بعد الخصم والخدمة، وتتقرّب لقرشين، وشاملة = جوه السعر
    @Test fun taxIsComputedAfterDiscount() {
        val s = newStore()
        s.updateSettings { it.copy(taxEnabled = true, taxPct = 14.0, taxInclusive = false) }
        val lines = listOf(SaleLine("a", "صنف", 100.0, 1))
        assertEquals(14.0, s.taxOf(lines, 0.0, 0.0))
        assertEquals(14.0, s.taxAdd(lines, 0.0, 0.0))
        // خصم ١٠: الضريبة على ٩٠ = ١٢٫٦٠
        assertEquals(12.6, s.taxOf(lines, 10.0, 0.0))
        // شاملة: السعر ١١٤ فيه ضريبة ١٤٪ = ١٤٫٠٠، ومفيش زيادة على الإجمالي
        s.updateSettings { it.copy(taxInclusive = true) }
        assertEquals(14.0, s.taxOf(listOf(SaleLine("a", "صنف", 114.0, 1)), 0.0, 0.0))
        assertEquals(0.0, s.taxAdd(listOf(SaleLine("a", "صنف", 114.0, 1)), 0.0, 0.0))
        // الفيب معفى دايمًا
        s.updateSettings { it.copy(businessType = "vape") }
        assertEquals(0.0, s.taxPct())
        // مقفولة = صفر
        s.updateSettings { it.copy(taxEnabled = false, businessType = "") }
        assertEquals(0.0, s.taxPct())
    }

    // ٧) فاتورة بضريبة غير شاملة: الإجمالي بيزيد بقيمتها، والدفع المقسّم على الإجمالي بالظبط بيمشي
    @Test fun saleWithTaxAndSplitPayment() {
        val s = newStore(); val m = manager(s)
        s.updateSettings { it.copy(taxEnabled = true, taxPct = 14.0, taxInclusive = false) }
        val item = s.addItem("صنف", "بقالة", 100.0, 60.0, "2026-01-01", 10, 1)
        s.startShift(m, 0.0)
        val id = s.sell(listOf(SaleLine(item.id, item.name, 100.0, 1)), m, null, Pay.CASH, 0.0,
            splits = listOf(PayPart(Pay.CASH, 100.0), PayPart(Pay.VISA, 14.0)))
        assertTrue(id > 0, "الدفع المقسّم اترفض لأن الإجمالي كان محسوب من غير ضريبة")
        val inv = s.db.invoices.last()
        assertEquals(114.0, inv.total)
        assertEquals(14.0, inv.tax)
        assertEquals(14.0, inv.taxAdded)
        // الأرباح: الضريبة مش إيراد — ١١٤ − ١٤ − ٦٠ = ٤٠
        assertEquals(40.0, s.profitOf())
    }

    // ٨) شاملة: الإجمالي زي السعر بالظبط، والضريبة جزء منه
    @Test fun saleWithInclusiveTax() {
        val s = newStore(); val m = manager(s)
        s.updateSettings { it.copy(taxEnabled = true, taxPct = 14.0, taxInclusive = true) }
        val item = s.addItem("صنف", "بقالة", 114.0, 60.0, "2026-01-01", 10, 1)
        s.startShift(m, 0.0)
        val id = s.sell(listOf(SaleLine(item.id, item.name, 114.0, 1)), m, null, Pay.CASH, 120.0)
        assertTrue(id > 0)
        val inv = s.db.invoices.last()
        assertEquals(114.0, inv.total)
        assertEquals(14.0, inv.tax)
        assertEquals(0.0, inv.taxAdded)
        assertEquals(6.0, inv.changeGiven)
    }
    // ٩) خصم السطر بيتشال قبل خصم العرض: إجمالي السطر = السعر − الخصم، والفاتورة بتقرا نفس الرقم
    @Test fun lineDiscountComesBeforeOffer() {
        val s = newStore(); val m = manager(s)
        val item = s.addItem("تيشيرت", "ملابس", 100.0, 50.0, "2026-01-01", 10, 1)
        s.startShift(m, 0.0)
        val line = SaleLine(item.id, "تيشيرت", 100.0, 1, 1, 1, "", discount = 10.0)
        assertEquals(90.0, line.total)
        val id = s.sell(listOf(line), m, null, Pay.CASH, 90.0)
        assertTrue(id > 0, "الفاتورة اترفضت")
        assertEquals(90.0, s.db.invoices.last().total)
    }

    // ١٠) التوصيل جوه «اللي على العميل» بس: total بيفضل إيراد المحل، grandTotal شامل التوصيل
    @Test fun deliveryInGrandTotalNotInRevenue() {
        val s = newStore(); val m = manager(s)
        val item = s.addItem("بضاعة", "عام", 100.0, 50.0, "2026-01-01", 10, 1)
        s.startShift(m, 0.0)
        val id = s.sell(listOf(SaleLine(item.id, "بضاعة", 100.0, 1)), m, null, Pay.CASH, 125.0, delivery = true, deliveryFee = 25.0)
        assertTrue(id > 0, "الفاتورة اترفضت")
        val inv = s.db.invoices.last()
        assertEquals(100.0, inv.total)        // الإيراد من غير التوصيل
        assertEquals(125.0, inv.grandTotal, "grand=${inv.grandTotal} total=${inv.total} fee=${inv.deliveryFee} delivery=${inv.delivery}")
    }

    // ١١) نسبة ضريبة على الصنف بتغلب نسبة المحل، والصنف اللي مالوش نسبة بيورث نسبة المحل
    @Test fun itemTaxRateOverridesShopRate() {
        val s = newStore(); val m = manager(s)
        s.updateSettings { it.copy(taxEnabled = true, taxPct = 5.0, taxInclusive = false, businessType = "") }
        val a = s.addItem("أغذية", "بقالة", 100.0, 50.0, "2026-01-01", 10, 1)
        val b = s.addItem("منظفات", "بقالة", 100.0, 50.0, "2026-01-01", 10, 1)
        s.setItemTax(b.id, 14.0)
        s.startShift(m, 0.0)
        val id = s.sell(listOf(SaleLine(a.id, "أغذية", 100.0, 1), SaleLine(b.id, "منظفات", 100.0, 1)), m, null, Pay.CASH, 219.0)
        assertTrue(id > 0, "الفاتورة اترفضت")
        assertEquals(19.0, s.db.invoices.last().tax)   // ٥ على ١٠٠ + ١٤ على ١٠٠
    }
}
