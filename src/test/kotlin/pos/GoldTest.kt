package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** الذهب والمجوهرات: السعر بيتحسب من سعر جرام اليوم × العيار + الوزن + المصنعية */
class GoldTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("goldtest").toFile())

    // ١) سعر الجرام بيتبع العيار: ٢١ = ٨٧.٥٪ من ٢٤، و١٨ = ٧٥٪
    @Test fun gramPriceFollowsKarat() {
        val s = newStore()
        s.setGoldPrice24(4000.0)
        assertEquals(4000.0, s.goldGramPrice(24))
        assertEquals(3500.0, s.goldGramPrice(21))
        assertEquals(3000.0, s.goldGramPrice(18))
        assertEquals(0.0, s.goldGramPrice(0), "مفيش عيار = مفيش سعر")
    }

    // ٢) سعر القطعة = وزن × سعر جرام العيار + مصنعية الجرام × الوزن + المصنعية المقطوعة
    @Test fun piecePriceUsesWeightKaratAndMaking() {
        val s = newStore()
        s.setGoldPrice24(4000.0)
        val it0 = s.addItem("خاتم", "خواتم", 0.0, 0.0, "", 1, 1)
        s.setItemGold(it0.id, 21, 5.0, 50.0, 100.0)
        val i = s.db.items.first { it.id == it0.id }
        // ٥ جم × ٣٥٠٠ = ١٧٥٠٠ + مصنعية ٥ × ٥٠ = ٢٥٠ + ١٠٠ = ١٧٨٥٠
        assertEquals(17850.0, i.salePrice)
        assertTrue(i.isGold)
    }

    // ٣) تغيير سعر الجرام بيعيد تسعير كل قطع الذهب، وبيسيب باقي الأصناف زي ما هي
    @Test fun changingGoldPriceRepricesOnlyGold() {
        val s = newStore()
        s.setGoldPrice24(4000.0)
        val gold = s.addItem("سلسلة", "سلاسل", 0.0, 0.0, "", 1, 1)
        val other = s.addItem("تيشيرت", "ملابس", 250.0, 150.0, "", 3, 1)
        s.setItemGold(gold.id, 21, 10.0, 0.0, 0.0)
        assertEquals(35000.0, s.db.items.first { it.id == gold.id }.salePrice)
        s.setGoldPrice24(4400.0)
        assertEquals(38500.0, s.db.items.first { it.id == gold.id }.salePrice, "١٠ جم × ٣٨٥٠")
        assertEquals(250.0, s.db.items.first { it.id == other.id }.salePrice, "الصنف العادي ماتغيرش")
    }

    // ٤) سطر الفاتورة بيشيل العيار والوزن، والفاتورة المطبوعة بتقراهم
    @Test fun goldLineShowsKaratAndWeight() {
        val l = SaleLine("x", "خاتم", 17850.0, 1, 1, karat = 21, weightG = 5.25)
        assertEquals("عيار 21 · 5.25 جم", l.specText)
        assertTrue(l.fullLabel.contains("عيار 21"), l.fullLabel)
        assertTrue(l.fullLabel.contains("5.25"), l.fullLabel)
    }

    // ٥) البيع بياخد سعر النهاردة مش السعر القديم المتخزن على الصنف
    @Test fun sellingUsesTodaysGoldPrice() {
        val s = newStore()
        val m = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
        assertNull(s.startShift(m, 100.0))
        s.setGoldPrice24(4000.0)
        val it0 = s.addItem("سلسلة", "سلاسل", 0.0, 0.0, "", 1, 1)
        s.setItemGold(it0.id, 21, 10.0, 0.0, 0.0)
        s.setGoldPrice24(4400.0)
        val i = s.db.items.first { it.id == it0.id }
        val price = s.goldPriceOf(i)
        assertEquals(38500.0, price, "١٠ جم × ٣٨٥٠")
        val id = s.sell(listOf(SaleLine(i.id, i.name, price, 1, 1, karat = i.karat, weightG = i.weightG)), m, method = Pay.CASH, paid = price)
        assertTrue(id > 0)
        assertEquals(0, s.db.items.first { it.id == it0.id }.qty, "القطعة اتباعت")
    }
}
