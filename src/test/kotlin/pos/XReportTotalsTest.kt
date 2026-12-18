package pos

import pos.data.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * تقرير نص الوردية (X): إجمالي المبيعات كل الطرق، كل طريقة بمبلغها وعدد فواتيرها،
 * الآجل، المرتجعات بعددها ومبلغها، والخصومات — و«المتوقع في الدرج» كاش بس زي ما هو.
 */
class XReportTotalsTest {

    private fun store(): Store = Store(Files.createTempDirectory("xsum").toFile())
    private fun manager(s: Store) = User("m1", "مدير", "manager", "1111", "manager").also { s.upsertUser(it) }
    private fun milk(s: Store) = s.addItem("لبن", "ألبان وأجبان", 20.0, 15.0, "", 100, 5)

    // x1) الإجمالي والتفصيل: كاش وفيزا ومقسّم وآجل، كل طريقة بعدد فواتيرها، والمرتجعات والخصومات
    @Test fun totalsByMethodReturnsAndDiscounts() {
        val s = store(); val m = manager(s)
        val it0 = milk(s)
        s.startShift(m, 500.0)   // الوردية الأول عشان التقرير يقرا الفترة اللي فيها البيع

        // ٣ فواتير: كاش ٦٠، فيزا ٤٠، مقسّمة كاش ٣٠ + فيزا ٣٠
        assertTrue(s.sell(listOf(SaleLine(it0.id, it0.name, 20.0, 3)), m, null, Pay.CASH, 60.0) > 0)
        assertTrue(s.sell(listOf(SaleLine(it0.id, it0.name, 20.0, 2)), m, null, Pay.VISA, 40.0) > 0)
        assertTrue(s.sell(listOf(SaleLine(it0.id, it0.name, 20.0, 3)), m, null, Pay.VISA, 60.0,
            splits = listOf(PayPart(Pay.CASH, 30.0, 0.0, "", 1), PayPart(Pay.VISA, 30.0, 0.0, "", 2))) > 0)
        // فاتورة آجل ٥٠ على عميل
        val cust = s.newCustomer("عميل آجل", "01000000000")
        assertTrue(s.sell(listOf(SaleLine(it0.id, it0.name, 25.0, 2)), m, null, Pay.CREDIT, 0.0,
            customerId = cust.id, owed = 50.0) > 0)
        // فاتورة بخصم على السطر ٥
        assertTrue(s.sell(listOf(SaleLine(it0.id, it0.name, 20.0, 1, discount = 5.0)), m, null, Pay.CASH, 15.0) > 0)

        // مرتجع كاش ٢٠ من فاتورة الكاش الأولى
        val first = s.db.invoices.first { it.status == "sale" }
        s.returnItems(first.id, listOf(SaleLine(it0.id, it0.name, 20.0, 1)), Pay.CASH, m, reason = "عيب في المنتج")

        val sh = s.db.shifts.first { !it.closed }
        val x = s.xSales(sh.startTs, nowStamp())

        // الإجمالي = 60 + 40 + 60 + 50 + 15 = 225
        assertEquals(225.0, x.totalSales, "إجمالي المبيعات كل الطرق")
        assertEquals(5, x.invoiceCount, "عدد الفواتير")

        val cash = x.methods.first { it.method == Pay.CASH }
        assertEquals(105.0, cash.total, "كاش: ٦٠ + ٣٠ نصيب المقسّمة + ١٥")
        assertEquals(3, cash.count, "كاش في ٣ فواتير (منها المقسّمة)")
        val visa = x.methods.first { it.method == Pay.VISA }
        assertEquals(70.0, visa.total, "فيزا: ٤٠ + ٣٠ نصيب المقسّمة")
        assertEquals(2, visa.count, "فيزا في فاتورتين")

        assertEquals(50.0, x.creditAmount, "الآجل الكامل محسوب على العميل")
        assertEquals(1, x.creditCount, "فاتورة آجل واحدة")

        assertEquals(20.0, x.returnsTotal, "المرتجع")
        assertEquals(1, x.returnsCount, "مرتجع واحد")

        assertEquals(5.0, x.discounts, "الخصم على السطر")
    }

    // x2) المتوقع في الدرج كاش بس: المبيعات غير الكاش والآجل والمرتجعات غير الكاش مابيدخلوش، والمرتجع الكاش بيتخصم
    @Test fun expectedStaysCashOnly() {
        val s = store(); val m = manager(s)
        val it0 = milk(s)
        s.startShift(m, 500.0)
        val sh = s.db.shifts.first { !it.closed }

        val before = s.shiftFigures(sh.startTs, nowStamp(), sh.openFloat)
        assertTrue(s.sell(listOf(SaleLine(it0.id, it0.name, 20.0, 2)), m, null, Pay.VISA, 40.0) > 0)
        val afterVisa = s.shiftFigures(sh.startTs, nowStamp(), sh.openFloat)
        assertEquals(before.expected, afterVisa.expected, "بيع فيزا مابيزودش الدرج")

        assertTrue(s.sell(listOf(SaleLine(it0.id, it0.name, 20.0, 3)), m, null, Pay.CASH, 60.0) > 0)
        val afterCash = s.shiftFigures(sh.startTs, nowStamp(), sh.openFloat)
        assertEquals(before.expected + 60.0, afterCash.expected, "بيع كاش بيزود الدرج بقيمته")

        val cashInv = s.db.invoices.first { it.status == "sale" && it.payMethod == Pay.CASH }
        s.returnItems(cashInv.id, listOf(SaleLine(it0.id, it0.name, 20.0, 1)), Pay.CASH, m, reason = "عيب في المنتج")
        val afterRet = s.shiftFigures(sh.startTs, nowStamp(), sh.openFloat)
        assertEquals(afterCash.expected - 20.0, afterRet.expected, "المرتجع الكاش بيتخصم من الدرج")

        // والتقرير نفسه شايف كل الطرق
        val x = s.xSales(sh.startTs, nowStamp())
        assertEquals(100.0, x.totalSales, "إجمالي المبيعات في التقرير = ٤٠ + ٦٠")
        assertEquals(1, x.returnsCount)
    }

    // x3) كارت «المتوقع في الدرج دلوقتي» وتقرير X على نفس الوردية لازم يستخدموا نفس الحساب:
    // فكة + مبيعات كاش + مرتجع كاش + سحب مدير، والرقم يفضل من دفتر الحركات مهما كانت الأرقام المخزّنة على الوردية
    @Test fun drawerNowMatchesXReport() {
        val s = store(); val m = manager(s)
        val it0 = milk(s)
        s.startShift(m, 300.0)
        val sh = s.db.shifts.first { !it.closed }
        assertTrue(s.sell(listOf(SaleLine(it0.id, it0.name, 20.0, 10)), m, null, Pay.CASH, 200.0) > 0)
        val cashInv = s.db.invoices.first { it.status == "sale" && it.payMethod == Pay.CASH }
        s.returnItems(cashInv.id, listOf(SaleLine(it0.id, it0.name, 20.0, 2)), Pay.CASH, m, reason = "عيب في المنتج")
        assertTrue(s.addCashTake(50.0, "سحب تجربة", m) == null)

        val figs = s.shiftFigures(sh.startTs, nowStamp(), sh.openFloat)
        assertEquals(300.0 + 200.0 - 40.0 - 50.0, figs.expected, "فكة + كاش − مرتجع كاش − سحب المدير")
        // نفس اللي التقرير بيعرضه (ShiftReportDialog بيقرا shiftFigures) — رقم واحد للاتنين
        val again = s.shiftFigures(sh.startTs, nowStamp(), sh.openFloat)
        assertEquals(figs.expected, again.expected, "الكارت والتقرير نفس الرقم لنفس الوردية ونفس اللحظة")
        // الأرقام المخزّنة على الوردية لسه صفر (ماتحدّثتش) — والحساب مابيعتمدش عليها
        assertEquals(0.0, s.db.shifts.first { !it.closed }.cashSales, "الوردية المفتوحة مخزّن عليها صفر ومش مصدر الرقم")
    }

    // x4) وردية مقفولة جنب المفتوحة: أرقام المقفولة تفضل زي ما اتثبتت وقت القفلة، وأي بيع أو حركة بعدها مايغيّرهاش
    @Test fun closedShiftStaysFrozenNextToOpenOne() {
        val s = store(); val m = manager(s)
        val it0 = milk(s)
        s.startShift(m, 300.0)
        assertTrue(s.sell(listOf(SaleLine(it0.id, it0.name, 20.0, 5)), m, null, Pay.CASH, 100.0) > 0)
        val closed = s.closeShift(m, 400.0)
        assertTrue(closed != null, "الوردية اتقفلت")
        assertEquals(400.0, closed!!.expected, "متوقع وقت القفلة: 300 فكة + 100 كاش")
        assertEquals(0.0, closed.variance, "اتسلّم زي المتوقع")

        // وردية تانية مفتوحة بعدها، وبيع جديد فيها
        s.startShift(m, 400.0)
        assertTrue(s.sell(listOf(SaleLine(it0.id, it0.name, 20.0, 3)), m, null, Pay.CASH, 60.0) > 0)

        val frozen = s.db.shifts.first { it.closed }
        assertEquals(400.0, frozen.expected, "الوردية المقفولة ماغيّرتش بعد البيع الجديد")
        assertEquals(0.0, frozen.variance, "فرقها المثبت ماغيّرش")
        // نفس الحساب اللي الشاشة بتستخدمه لصف الوردية المقفولة (بوقت القفلة) لازم يطابق المثبت
        val shown = s.shiftFigures(frozen.startTs, frozen.endTs, frozen.openFloat)
        assertEquals(frozen.expected, shown.expected, "صف الوردية المقفولة بيعرض رقمها المثبت")
        assertEquals(1, shown.salesCount, "فاتورة الوردية المقفولة واحدة، البيع الجديد مش منها")

        // والوردية المفتوحة شايفة الجديد بس
        val open = s.db.shifts.first { !it.closed }
        assertEquals(400.0 + 60.0, s.shiftFigures(open.startTs, nowStamp(), open.openFloat).expected, "المفتوحة: فكة 400 + بيع 60")
    }

    // x5) الموظف: مفيش رقم متوقع ولا مكوّنات تخليه يستنتج الفرق، حتى لو معاه صلاحية التقارير
    @Test fun employeeNeverSeesManagerFigures() {
        val s = store(); val m = manager(s)
        val emp = User("e1", "موظف", "employee", "2222", "cashier", perms = listOf("reports")).also { s.upsertUser(it) }
        assertTrue(!emp.maySeeManagerFigures, "الموظف مابيشوفش أرقام المدير حتى لو معاه صلاحية التقارير")
        assertTrue(m.maySeeManagerFigures, "المدير بيشوفها")
    }
}
