package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * ١.١.٧٥ — جدول الصنف في الملابس: صف لكل مقاس وعمود لكل لون،
 * والكمية الكلية مشتق من الخانات (مفيش تصفير عند الحفظ زي الباج القديم).
 */
class ClothesTableTest {
    private fun store(): Store = Store(Files.createTempDirectory("clothestable").toFile())

    private fun seed(s: Store): Item {
        s.setBusinessType("clothes", true)
        val it0 = s.addItem("قميص كتان", "رجالي", 890.0, 520.0, "2026-12-12", 0, 2)
        assertNull(s.setMatrixCells(
            it0.id, listOf("M", "L", "XL"), listOf("كحلي", "أبيض"),
            mapOf("M|كحلي" to 4, "M|أبيض" to 2, "L|كحلي" to 6, "L|أبيض" to 3, "XL|كحلي" to 10, "XL|أبيض" to 5)
        ))
        return s.db.items.first { i -> i.id == it0.id }
    }

    /** الباج القديم: تكتب ٣٠ وتختار ٣ مقاسات، الصنف بيتحفظ بصفر. */
    @Test fun totalIsTheSumOfCellsAndNothingIsZeroed() {
        val s = store()
        val it = seed(s)
        assertEquals(30, it.qty, "الإجمالي = مجموع الخانات")
        assertEquals(6, it.variants.size, "الجدول بيتولد كامل: ٣ مقاسات × ٢ لون")
        assertEquals(30, it.variants.sumOf { v -> v.qty })
        assertEquals(10, it.cellQty("XL", "كحلي"))
        assertEquals(0, it.cellQty("M", "أسود"), "خانة مش في الجدول = صفر")
    }

    /** إضافة لون بعد الحفظ: عمود أصفار، وكل الأرصدة القديمة زي ما هي. */
    @Test fun addingAColorKeepsEveryExistingBalance() {
        val s = store()
        val it = seed(s)
        assertNull(s.setMatrixCells(
            it.id, listOf("M", "L", "XL"), listOf("كحلي", "أبيض", "بيج"),
            mapOf("M|كحلي" to 4, "M|أبيض" to 2, "M|بيج" to 0,
                  "L|كحلي" to 6, "L|أبيض" to 3, "L|بيج" to 0,
                  "XL|كحلي" to 10, "XL|أبيض" to 5, "XL|بيج" to 0)
        ))
        val it2 = s.db.items.first { i -> i.id == it.id }
        assertEquals(9, it2.variants.size)
        assertEquals(30, it2.qty, "الأرصدة القديمة ما اتلمستش")
        assertEquals(4, it2.cellQty("M", "كحلي"))
        assertEquals(0, it2.cellQty("M", "بيج"), "العمود الجديد أصفار")
    }

    /** تعديل خانة واحدة بيحرك الإجمالي بمقدارها بس. */
    @Test fun editingOneCellUpdatesTheTotal() {
        val s = store()
        val it = seed(s)
        assertNull(s.setMatrixCells(
            it.id, listOf("M", "L", "XL"), listOf("كحلي", "أبيض"),
            mapOf("M|كحلي" to 7, "M|أبيض" to 2, "L|كحلي" to 6, "L|أبيض" to 3, "XL|كحلي" to 10, "XL|أبيض" to 5)
        ))
        val it2 = s.db.items.first { i -> i.id == it.id }
        assertEquals(33, it2.qty, "٤ بقت ٧ = الإجمالي زاد ٣")
        assertEquals(7, it2.cellQty("M", "كحلي"))
    }

    /** سعر الخانة والباركود بتاعها بيفضلوا زي ما هما لو الخانة موجودة. */
    @Test fun cellPriceAndBarcodeSurviveAResave() {
        val s = store()
        val it = seed(s)
        s.setVariantQty(it.id, "XL", "كحلي", 10, 950.0, "BAR-XL-K")
        assertNull(s.setMatrixCells(
            it.id, listOf("M", "L", "XL"), listOf("كحلي", "أبيض"),
            mapOf("M|كحلي" to 4, "M|أبيض" to 2, "L|كحلي" to 6, "L|أبيض" to 3, "XL|كحلي" to 12, "XL|أبيض" to 5)
        ))
        val cell = s.db.items.first { i -> i.id == it.id }.variants.first { v -> v.size == "XL" && v.color == "كحلي" }
        assertEquals(12, cell.qty)
        assertEquals(950.0, cell.price, "سعر الخانة ما اتغيرش")
        assertEquals("BAR-XL-K", cell.barcode, "باركود الخانة ما اتغيرش")
    }

    /** خانة مش مكتوبة أو سالبة = صفر، والإجمالي بيتحسب صح. */
    @Test fun missingAndNegativeCellsCountAsZero() {
        val s = store()
        val it = seed(s)
        assertNull(s.setMatrixCells(
            it.id, listOf("M", "L"), listOf("كحلي", "أبيض"),
            mapOf("M|كحلي" to -5, "L|أبيض" to 3)
        ))
        val it2 = s.db.items.first { i -> i.id == it.id }
        assertEquals(3, it2.qty)
        assertEquals(0, it2.cellQty("M", "كحلي"))
        assertEquals(3, it2.cellQty("L", "أبيض"))
    }

    private fun manager(): User = User(id = "u1", name = "أحمد سالم", role = "manager")

    /** اقتراح التوزيع بيقرا مبيعات القسم الحقيقية، والتوزيع بيطلع مساوي للإجمالي بالظبط. */
    @Test fun suggestionUsesRealSectionSalesAndTheSplitAddsUpExactly() {
        val s = store()
        val it = seed(s)
        s.sell(lines = listOf(
            SaleLine(itemId = it.id, name = it.name, price = 890.0, qty = 10, size = "M"),
            SaleLine(itemId = it.id, name = it.name, price = 890.0, qty = 15, size = "L"),
            SaleLine(itemId = it.id, name = it.name, price = 890.0, qty = 5, size = "XL")
        ), seller = manager(), method = Pay.CASH, paid = 0.0)
        val shares = s.sizeSalesInGroup("رجالي")
        assertEquals(30, shares.values.sum(), "مبيعات القسم = ٣٠ قطعة")
        assertEquals(15, shares["L"])
        val split = Store.Dist.byShares(30, listOf(shares["M"] ?: 0, shares["L"] ?: 0, shares["XL"] ?: 0))
        assertEquals(30, split.sum(), "التوزيع لازم يساوي الإجمالي بالظبط")
        assertEquals(15, split[1], "أكبر نصيب للمقاس الأكثر مبيعًا")
    }

    /** أقل من ٣٠ قطعة = مفيش اقتراح خالص. */
    @Test fun underThirtyPiecesThereIsNoSuggestion() {
        val s = store()
        val it = seed(s)
        s.sell(lines = listOf(SaleLine(itemId = it.id, name = it.name, price = 890.0, qty = 29, size = "M")),
            seller = manager(), method = Pay.CASH, paid = 0.0)
        assertTrue(s.sizeSalesInGroup("رجالي").values.sum() < 30, "٢٩ قطعة مش كفاية للاقتراح")
    }

    /** من غير أي مبيعات: التوزيع بالتساوي والمجموع لسه مساوي للإجمالي. */
    @Test fun splitWithoutSalesIsEqualAndStillExact() {
        val split = Store.Dist.byShares(10, listOf(0, 0, 0))
        assertEquals(10, split.sum())
        assertEquals(4, split[0])
        assertEquals(3, split[2])
    }
}
