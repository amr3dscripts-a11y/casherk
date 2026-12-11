package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** FEFO: اللي صلاحيته أقرب بيتخصم الأول، حتى لو اتشترى بعد التاني — واللي ملهوش صلاحية آخر واحد */
class FefoTest {
    private fun store(): Store = Store(Files.createTempDirectory("fefo").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    private fun shop(s: Store): Store = s

    @Test fun nearestExpiryGoesFirst() {
        val s = store(); val m = manager(s)
        s.startShift(m, 5000.0)
        val it = s.addItem("لبن", "ألبان", 50.0, 30.0, "2026-01-01", 0, 1)
        // دفعة قديمة صلاحيتها بعيدة، ودفعة جديدة صلاحيتها قريبة
        s.receiveGoods(listOf(GoodsLine(it.id, 10, 1, 30.0, expiry = "2027-06-01")), "مورد", "", Pay.OUTSIDE, m)
        s.receiveGoods(listOf(GoodsLine(it.id, 10, 1, 35.0, expiry = "2026-12-20")), "مورد", "", Pay.OUTSIDE, m)
        assertEquals(20, s.db.items.first { i -> i.id == it.id }.qty)
        // بيع ٥: لازم يخصم من الدفعة القريبة (تكلفتها ٣٥) مش الأقدم
        val inv = s.sell(listOf(SaleLine(it.id, it.name, 50.0, 5)), m, null, Pay.CASH, 250.0)
        assertNotNull(inv)
        val layers = s.db.layers.filter { l -> l.itemId == it.id }.sortedBy { l -> l.expiry }
        assertEquals(5, layers.first { l -> l.expiry == "2026-12-20" }.qtyLeft, "الدفعة القريبة اتخصمت الأول")
        assertEquals(10, layers.first { l -> l.expiry == "2027-06-01" }.qtyLeft, "الدفعة البعيدة لسه كاملة")
    }

    @Test fun layerWithoutExpiryGoesLast() {
        val s = store(); val m = manager(s)
        s.startShift(m, 5000.0)
        val it = s.addItem("سكر", "بقالة", 40.0, 25.0, "2026-01-01", 0, 1)
        s.receiveGoods(listOf(GoodsLine(it.id, 10, 1, 25.0)), "مورد", "", Pay.OUTSIDE, m)                                  // مفيش صلاحية
        s.receiveGoods(listOf(GoodsLine(it.id, 10, 1, 28.0, expiry = "2027-03-01")), "مورد", "", Pay.OUTSIDE, m)           // لها صلاحية
        s.sell(listOf(SaleLine(it.id, it.name, 40.0, 3)), m, null, Pay.CASH, 120.0)
        val layers = s.db.layers.filter { l -> l.itemId == it.id }
        assertEquals(10, layers.first { l -> l.expiry.isBlank() }.qtyLeft, "اللي ملهوش صلاحية مايتلمسش والأولوية لللي له صلاحية")
        assertEquals(7, layers.first { l -> l.expiry == "2027-03-01" }.qtyLeft)
    }

    @Test fun returnPutsTheLayerBack() {
        val s = store(); val m = manager(s)
        s.startShift(m, 5000.0)
        val it = s.addItem("جبنة", "ألبان", 100.0, 70.0, "2026-01-01", 0, 1)
        s.receiveGoods(listOf(GoodsLine(it.id, 5, 1, 70.0, expiry = "2027-01-01")), "مورد", "", Pay.OUTSIDE, m)
        val inv = s.sell(listOf(SaleLine(it.id, it.name, 100.0, 2)), m, null, Pay.CASH, 200.0)
        assertEquals(3, s.db.items.first { i -> i.id == it.id }.qty)
        assertEquals(null, s.returnItems(inv, listOf(SaleLine(it.id, it.name, 100.0, 1)), Pay.CASH, m, reason = "عيب في المنتج"))
        assertEquals(4, s.db.items.first { i -> i.id == it.id }.qty, "المرتجع رجّع الكمية")
        assertEquals(4, s.db.layers.filter { l -> l.itemId == it.id }.sumOf { l -> l.qtyLeft }, "والطبقة رجعت معاها")
    }

    @Test fun expiryReportSortsByNearestAndFlagsExpired() {
        val s = store(); val m = manager(s)
        s.startShift(m, 5000.0)
        val a = s.addItem("لبن", "ألبان", 50.0, 30.0, "2026-01-01", 0, 1)
        val b = s.addItem("جبنة", "ألبان", 100.0, 70.0, "2026-01-01", 0, 1)
        s.receiveGoods(listOf(GoodsLine(a.id, 5, 1, 30.0, expiry = "2027-05-01")), "مورد", "", Pay.OUTSIDE, m)
        s.receiveGoods(listOf(GoodsLine(b.id, 5, 1, 70.0, expiry = "2026-01-01")), "مورد", "", Pay.OUTSIDE, m)  // فاتت
        val all = s.expiryRows(0)
        assertEquals(2, all.size)
        assertEquals("جبنة", all.first().name, "اللي فاتت صلاحيته الأول")
        assertEquals(1, s.expiredRows().size, "دفعة واحدة منتهية")
        val soon = s.expiryRows(30)
        assertEquals(1, soon.size, "المنتهي بيظهر في تقرير الـ٣٠ يوم (الأهم)، والبعيد لأ")
        assertEquals("جبنة", soon.first().name)
    }

    @Test fun receiveRefusesABadExpiryDate() {
        val s = store(); val m = manager(s)
        s.startShift(m, 5000.0)
        val it = s.addItem("لبن", "ألبان", 50.0, 30.0, "2026-01-01", 0, 1)
        val err = s.receiveGoods(listOf(GoodsLine(it.id, 5, 1, 30.0, expiry = "2026-13-45")), "مورد", "", Pay.OUTSIDE, m)
        assertNotNull(err, "تاريخ صلاحية مستحيل مرفوض")
        assertEquals(0, s.db.items.first { i -> i.id == it.id }.qty, "ومفيش بضاعة اتسجلت")
        assertEquals(null, s.receiveGoods(listOf(GoodsLine(it.id, 5, 1, 30.0, expiry = "2027-01-01")), "مورد", "", Pay.OUTSIDE, m))
        assertEquals(5, s.db.items.first { i -> i.id == it.id }.qty)
    }
}
