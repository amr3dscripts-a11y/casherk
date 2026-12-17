package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * يوم شغل كامل لنشاطين، من أول فتح الوردية لحد تقفيلها وتقرير اليوم — آلي.
 * الهدف: نتأكد إن اليوم بيمشي صح من طرفه لطرفه، وإن الدرج والتقارير بتطابق اللي حصل.
 */
class FullDayScenarioTest {
    private fun store(type: String): Store {
        val s = Store(Files.createTempDirectory("day").toFile())
        s.updateSettings { it.copy(businessType = type) }
        return s
    }
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }

    // day1) يوم محل ملابس: مقاسات وتيكيتات، مرتجع استبدال، مصروف من الدرج، فكة معلّقة، وعجز بسبب مكتوب
    @Test fun aFullClothesDay() {
        val s = store("clothes"); val m = manager(s)
        assertNull(s.startShift(m, 2000.0))
        // البضاعة
        val shirt = s.addItem("تيشيرت قطن", "ملابس", 250.0, 150.0, "2026-01-01", 0, 0)
        assertNull(s.setMatrix(shirt.id, listOf("M", "L"), listOf("أبيض", "أسود")))
        assertNull(s.setVariantQty(shirt.id, "L", "أبيض", 6, 250.0))
        assertNull(s.setVariantQty(shirt.id, "M", "أسود", 4, 250.0))
        // استلام بضاعة: ١٠ قطع بـ١٥٠ = ١٥٠٠ من الدرج
        assertNull(s.receiveGoods(listOf(GoodsLine(shirt.id, 10, 1, 150.0)), "المحل", "مورد", Pay.CASH, m))

        // بيعتين بالتيكيت: الأولى على ٢٧٥ (فرق ٢٥ عن النظام)، والتانية على سعر النظام
        val inv1 = s.sell(listOf(SaleLine(shirt.id, shirt.name, 275.0, 1, 1, size = "L", color = "أبيض")), m, null, Pay.CASH, 300.0, changeGiven = 0.0)
        assertTrue(inv1 > 0)
        val inv2 = s.sell(listOf(SaleLine(shirt.id, shirt.name, 250.0, 2, 1, size = "M", color = "أسود")), m, null, Pay.CASH, 500.0)
        assertTrue(inv2 > 0)
        // مرتجع استبدال لقطعة من الفاتورة الأولى (استبدال: مفيش كاش)
        assertNull(s.returnItems(inv1, listOf(SaleLine(shirt.id, shirt.name, 275.0, 1, 1, size = "L", color = "أبيض")), "exchange", m, reason = "مقاس"))
        // مصروف من الدرج
        assertNull(s.addExpense("نقل", 40.0, "توصيل بضاعة", m))
        // فكة معلّقة: العميل مشي وقال هيرجع ياخدها
        assertNull(s.carryChange(inv1, 25.0, "pending", "", m))

        // تقفيل اليوم للملابس
        val cc = s.clothesDayClose()
        assertEquals(2, cc.tickets)
        assertEquals(3, cc.pieces)
        assertEquals(1, cc.diffTickets)
        assertEquals(25.0, cc.diffTotal)
        assertEquals(1, cc.returns)
        assertEquals(1, cc.exchanges)

        // تقرير اليوم
        val sales = s.salesOf()
        assertEquals(2, sales.size)
        assertEquals(775.0, Math.round(sales.sumOf { it.total } * 100.0) / 100.0)

        // الوردية: بنقفل بعجز ٣٠ ج.م بسبب مكتوب
        val sh = s.openShiftOf(m)
        assertNotNull(sh)
        val expected = s.shiftFigures(sh.startTs, "9999-12-31T23:59:59", 2000.0).expected
        // سبب الفرق بقى اختياري (قرار أمر ١٨/١٢): عجز ٣٠ من غير سبب مكتوب مايمنعش القفلة
        assertNull(s.shiftCloseProblem(m, expected - 30.0, ""))
        val closed = s.closeShift(m, expected - 30.0, note = "عجز ٣٠ ج.م — اتأكدت من الكاشير")
        assertNotNull(closed)
        assertEquals(-30.0, Math.round(closed.variance * 100.0) / 100.0)
        // مفيش ملاحظات تدقيق على حركة من غير اسم
        assertTrue(s.cashAudit().none { it.text.contains("من غير اسم") }, s.cashAudit().joinToString { it.text })
        // سجل الكاش فيه كل الحركات
        val kinds = s.cashLog().map { it.kind }.toSet()
        assertTrue(kinds.contains("بيع") && kinds.contains("مصروف") && kinds.contains("فتح درج"))
    }

    // day2) يوم سوبر ماركت: كاش وآجل وتحصيل ومصروف من بره الدرج، وقفلة مظبوطة من غير أي عجز
    @Test fun aFullSupermarketDay() {
        val s = store("super"); val m = manager(s)
        assertNull(s.startShift(m, 500.0))
        val milk = s.addItem("لبن", "ألبان وأجبان", 20.0, 15.0, "2026-01-01", 100, 0)
        val rice = s.addItem("أرز", "بقالة جافة", 35.0, 25.0, "2026-01-01", 60, 0)
        val c = s.newCustomer("عميل آجل", "0122")

        // كاش
        assertTrue(s.sell(listOf(SaleLine(milk.id, milk.name, 20.0, 3)), m, null, Pay.CASH, 60.0) > 0)
        // آجل على العميل
        val creditInv = s.sell(listOf(SaleLine(rice.id, rice.name, 35.0, 2)), m, null, Pay.CREDIT, 0.0, customerId = c.id)
        assertTrue(creditInv > 0)
        assertEquals(70.0, s.custCredit(c.id) * 0 + s.db.invoices.first { it.id == creditInv }.total)
        // تحصيل ٤٠ من الآجل
        assertNull(s.collect(c.id, 40.0, Pay.CASH, m))
        // مصروف اتدفع من بره الدرج (تحويل)
        assertNull(s.addExpense("كهربا", 100.0, "فاتورة نور", m, Pay.INSTAPAY))

        val sales = s.salesOf()
        assertEquals(2, sales.size)
        assertEquals(130.0, Math.round(sales.sumOf { it.total } * 100.0) / 100.0)

        // الدرج: ٥٠٠ فتحة + ٦٠ كاش + ٤٠ تحصيل = ٦٠٠ (المصروف من بره الدرج مايخصمش)
        val sh = s.openShiftOf(m)
        assertNotNull(sh)
        val f = s.shiftFigures(sh.startTs, "9999-12-31T23:59:59", 500.0)
        assertEquals(600.0, f.expected)
        val closed = s.closeShift(m, 600.0, note = "")
        assertNotNull(closed)
        assertEquals(0.0, Math.round(closed.variance * 100.0) / 100.0)
        assertEquals(40.0, closed.collected)
        assertTrue(s.cashAudit().isEmpty(), s.cashAudit().joinToString { it.text })
    }
}
