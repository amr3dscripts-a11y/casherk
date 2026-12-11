package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** مصفوفة المقاسات والألوان: كل خلية بكميتها، وكمية الصنف هي مجموع الخلايا */
class VariantMatrixTest {
    private fun newStore(): Store = Store(Files.createTempDirectory("matrixtest").toFile())
    private fun item(s: Store) = s.addItem("تيشيرت", "ملابس", 250.0, 150.0, "", 0, 2)

    // ١) المصفوفة بتتبني ٣ مقاسات × ٢ لون = ٦ خلايا، والصنف بيبقى مصفوفة
    @Test fun matrixBuildsAllCells() {
        val s = newStore(); val it0 = item(s)
        assertNull(s.setMatrix(it0.id, listOf("S", "M", "L"), listOf("أحمر", "أزرق")))
        val i = s.db.items.first { it.id == it0.id }
        assertTrue(i.matrix)
        assertEquals(6, i.variants.size)
        assertEquals(0, i.qty)
        assertTrue(i.variants.all { it.qty == 0 })
    }

    // ٢) كمية الخلية بترتفع لكمية الصنف، والزيادة بتسجّل طبقة تكلفة
    @Test fun variantQuantitiesRollUpToItem() {
        val s = newStore(); val it0 = item(s)
        assertNull(s.setMatrix(it0.id, listOf("S", "M"), listOf("أحمر")))
        assertNull(s.setVariantQty(it0.id, "S", "أحمر", 5))
        assertEquals(5, s.db.items.first { it.id == it0.id }.qty)
        assertEquals(5, s.db.layers.filter { it.itemId == it0.id }.sumOf { it.qtyLeft })
        assertNull(s.setVariantQty(it0.id, "M", "أحمر", 3))
        val i = s.db.items.first { it.id == it0.id }
        assertEquals(8, i.qty, "كمية الصنف = مجموع الخلايا")
        assertEquals(5, i.cellQty("S", "أحمر"))
        assertEquals(3, i.cellQty("M", "أحمر"))
        assertEquals(8, s.db.layers.filter { it.itemId == it0.id }.sumOf { it.qtyLeft })
    }

    // ٣) البيع بينقص من الخلية المختارة بس
    @Test fun sellingACellTakesOnlyThatCell() {
        val s = newStore(); val it0 = item(s)
        assertNull(s.setMatrix(it0.id, listOf("S", "M"), listOf("أحمر", "أزرق")))
        assertNull(s.setVariantQty(it0.id, "S", "أحمر", 4))
        assertNull(s.setVariantQty(it0.id, "M", "أزرق", 6))
        assertNull(s.sellVariant(it0.id, "S", "أحمر", 3))
        val i = s.db.items.first { it.id == it0.id }
        assertEquals(1, i.cellQty("S", "أحمر"))
        assertEquals(6, i.cellQty("M", "أزرق"), "الخلية التانية ماتلمستش")
        assertEquals(7, i.qty)
    }

    // ٤) مفيش بيع أكتر من اللي في الخلية، والرسالة بتقول اللي فاضل
    @Test fun sellingMoreThanTheCellHasIsRefused() {
        val s = newStore(); val it0 = item(s)
        assertNull(s.setMatrix(it0.id, listOf("S"), listOf("أحمر")))
        assertNull(s.setVariantQty(it0.id, "S", "أحمر", 2))
        val err = s.sellVariant(it0.id, "S", "أحمر", 3)
        assertNotNull(err)
        assertTrue(err!!.contains("مفيش كفاية"), err)
        assertEquals(2, s.db.items.first { it.id == it0.id }.cellQty("S", "أحمر"))
    }

    // ٥) تغيير المصفوفة بيحافظ على كميات الخلايا اللي لسه موجودة
    @Test fun resizingTheMatrixKeepsExistingCellQuantities() {
        val s = newStore(); val it0 = item(s)
        assertNull(s.setMatrix(it0.id, listOf("S"), listOf("أحمر", "أزرق")))
        assertNull(s.setVariantQty(it0.id, "S", "أحمر", 5))
        assertNull(s.setMatrix(it0.id, listOf("S", "M"), listOf("أحمر")))
        val i = s.db.items.first { it.id == it0.id }
        assertEquals(2, i.variants.size)
        assertEquals(5, i.cellQty("S", "أحمر"))
        assertEquals(0, i.cellQty("M", "أحمر"))
        assertEquals(5, i.qty)
    }

    // ٦) صنف قديم من غير مصفوفة: بيقرأ عادي، matrix = false، ومفيش خلايا
    @Test fun oldItemWithoutMatrixStillLoads() {
        val dir = Files.createTempDirectory("matrixold").toFile()
        val s1 = Store(dir)
        val it0 = s1.addItem("بنطلون", "ملابس", 300.0, 200.0, "", 7, 2)
        val s2 = Store(dir)
        val i = s2.db.items.first { it.id == it0.id }
        assertFalse(i.matrix)
        assertTrue(i.variants.isEmpty())
        assertEquals(7, i.qty)
        assertEquals(300.0, i.salePrice)
    }

    // ٧) بيع بفاتورة مدفوعة: الخلية بتتخصم مع كمية الصنف، فمجموع الخلايا يفضل = كمية الصنف
    @Test fun payingAnInvoiceTakesFromTheCell() {
        val s = newStore(); val it0 = item(s)
        val m = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
        assertNull(s.startShift(m, 100.0))
        assertNull(s.setMatrix(it0.id, listOf("S", "M"), listOf("أحمر")))
        assertNull(s.setVariantQty(it0.id, "S", "أحمر", 5))
        assertNull(s.setVariantQty(it0.id, "M", "أحمر", 2))
        val id = s.sell(listOf(SaleLine(it0.id, it0.name, 250.0, 2, 1, size = "S", color = "أحمر")), m, method = Pay.CASH, paid = 500.0)
        assertTrue(id > 0, "الفاتورة اتسجلت")
        val i = s.db.items.first { it.id == it0.id }
        assertEquals(3, i.cellQty("S", "أحمر"), "الخلية المبيعة نقصت ٢")
        assertEquals(2, i.cellQty("M", "أحمر"), "التانية ماتلمستش")
        assertEquals(5, i.qty, "كمية الصنف = مجموع الخلايا")
    }

    // ٨) مرتجع مقاس بيرجع للخلية بتاعته، والمجموع يفضل متطابق
    @Test fun returningALineGoesBackToItsCell() {
        val s = newStore(); val it0 = item(s)
        val m = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
        assertNull(s.startShift(m, 100.0))
        assertNull(s.setMatrix(it0.id, listOf("S", "M"), listOf("أحمر")))
        assertNull(s.setVariantQty(it0.id, "S", "أحمر", 5))
        assertNull(s.setVariantQty(it0.id, "M", "أحمر", 2))
        val id = s.sell(listOf(SaleLine(it0.id, it0.name, 250.0, 2, 1, size = "S", color = "أحمر")), m, method = Pay.CASH, paid = 500.0)
        assertTrue(id > 0)
        // قاعدة الملابس: المرتجع استبدال أو رصيد على العميل — مفيش كاش (البند 5)
        assertEquals("مرتجع الملابس استبدال أو رصيد على العميل — مفيش كاش ولا تحويل", s.returnItems(id, listOf(SaleLine(it0.id, it0.name, 250.0, 1, 1, size = "S", color = "أحمر")), Pay.CASH, m))
        assertNull(s.returnItems(id, listOf(SaleLine(it0.id, it0.name, 250.0, 1, 1, size = "S", color = "أحمر")), "exchange", m))
        val i = s.db.items.first { it.id == it0.id }
        assertEquals(4, i.cellQty("S", "أحمر"), "المرتجع رجع للخلية")
        assertEquals(2, i.cellQty("M", "أحمر"))
        assertEquals(6, i.qty, "كمية الصنف = مجموع الخلايا")
    }
}
