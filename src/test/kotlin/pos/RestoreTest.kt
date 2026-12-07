package pos

import pos.data.*
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * إثبات الاسترجاع: بنصدّر كل قسم من محل كامل، ونستوردهم بالترتيب في محل فاضي،
 * وبعدين نقارن الأرقام. ولو الأرقام مش زي بعض، الاختبار يفشل ويقول فين.
 */
class RestoreTest {

    private val sections = listOf("items", "customers", "invoices", "purchases", "returns",
        "expenses", "debts", "wastes", "shifts", "cashtakes", "suppliers", "settings")

    private fun stockValue(s: Store) = s.db.items.sumOf { (it.qty + it.wqty).toDouble() / it.scale * it.buyPrice }

    @Test fun fullRoundTrip() {
        // المحل اللي بنصدّر منه محل تجربة كامل على جهاز التطوير. على أي جهاز تاني (زي CI) الاختبار بيتخطى
        // بدل ما يفشل، والملفات اللي بيقراها مش جزء من المستودع.
        val srcShop = File(System.getenv("POS_TEST_SHOP") ?: "/tmp/ps1/MobileShopPOS/shop.json")
        if (!srcShop.exists()) {
            println("[RestoreTest] اتخطى: مفيش محل تجربة على الجهاز ده ($srcShop)")
            return
        }
        val a = Files.createTempDirectory("src").toFile()
        srcShop.copyTo(File(a, "shop.json"), overwrite = true)
        val A = Store(a)
        // هالك في المصدر: المحل الأصلي مفيهوش هالك مسجل، فبنحط اتنين عشان القسم يتجرب بجد
        A.importAppend(wastes = listOf(
            Waste(1, "2026-12-05T11:20:00", "2026-12-05", A.db.items[0].id, A.db.items[0].name,
                A.db.items[0].qty / 4, A.db.items[0].scale, A.db.items[0].unitWord, "كسر في النقل", 12.5, "أحمد"),
            Waste(2, "2026-12-06T09:05:00", "2026-12-06", A.db.items[1].id, A.db.items[1].name,
                A.db.items[1].qty / 3, A.db.items[1].scale, A.db.items[1].unitWord, "تاريخ قديم", 7.25, "محمود")
        ))

        // موردين ودفعاتهم وأرصدتهم ومرتجعاتهم: المحل الأصلي مفيهوش، فبنحطهم عشان القسم يتجرب بجد
        if (A.db.suppliers.isEmpty()) {
        val sup = Supplier("s1", "شركة النور للتوزيع", "01000000009", "توزيع جملة")
        A.importAppend(suppliers = listOf(sup),
            supPayments = listOf(SupPayment(1, "2026-12-05T10:00:00", "2026-12-05", "s1", sup.name, 0L, 150.0, Pay.CASH, "أحمد", "")),
            supCredits = listOf(SupCredit(1, "2026-12-05", "s1", 25.0, "مرتجع بضاعة")),
            supplierReturns = listOf(SupplierReturn(1, "2026-12-06T12:00:00", "2026-12-06", "s1", sup.name, "shop",
                listOf("بيبسي ١.٥ ل ×2"), "بايت", "credit", 44.0, Pay.CASH, "done", "أحمد")))
        }

        val b = Files.createTempDirectory("dst").toFile()
        val B = Store(b)
        B.upsertUser(User("m1", "مدير", "manager", "1111", "manager"))   // الاستيراد بكود مدير

        for (s in sections) {
            val f = ExcelExport.saveSection(A, s, "1111")!!
            val r = ExcelImport.run(B, s, f, "1111")
            println("[$s] added=${r.added} skipped=${r.skipped} issues=${r.issues.map { it.text }}")
            assertTrue(r.issues.none { it.row == 0 }, "القسم $s اترفض: ${r.issues.map { it.text }}")
        }

        // الأصناف والمخزون
        assertEquals(A.db.items.size, B.db.items.size, "عدد الأصناف")
        assertEquals(stockValue(A), stockValue(B), 0.000001, "قيمة المخزون")
        for (ia in A.db.items) {
            val ib = B.db.items.firstOrNull { it.name == ia.name } ?: error("صنف ناقص: ${ia.name}")
            assertEquals(ia.qty, ib.qty, "كمية ${ia.name}")
            assertEquals(ia.wqty, ib.wqty, "كمية المخزن ${ia.name}")
            assertEquals(ia.unitType, ib.unitType, "وحدة ${ia.name}")
            assertEquals(ia.buyPrice, ib.buyPrice, 0.000001, "سعر شراء ${ia.name}")
        }

        // الفواتير: العدد والإجمالي والخصم والبنود
        val invA = A.db.invoices.filter { it.status == "sale" }
        val invB = B.db.invoices.filter { it.status == "sale" }
        assertEquals(invA.size, invB.size, "عدد الفواتير")
        for (x in invA) {
            val y = invB.firstOrNull { it.id == x.id } ?: error("فاتورة ناقصة #${x.id}")
            assertEquals(x.total, y.total, 0.000001, "إجمالي #${x.id}")
            assertEquals(x.discount, y.discount, 0.000001, "خصم #${x.id}")
            assertEquals(x.lines.size, y.lines.size, "بنود #${x.id}")
            x.lines.zip(y.lines).forEach { (l1, l2) ->
                assertEquals(l1.name, l2.name, "اسم البند")
                assertEquals(l1.qty, l2.qty, "كمية البند ${l1.name}")
                assertEquals(l1.price, l2.price, 0.000001, "سعر البند ${l1.name}")
                assertEquals(l1.cost, l2.cost, 0.000001, "تكلفة البند ${l1.name}")
            }
        }

        // المشتريات والمرتجعات والمصروفات والسداد
        assertEquals(A.db.purchases.size, B.db.purchases.size, "عدد المشتريات")
        assertEquals(A.db.purchases.sumOf { it.total }, B.db.purchases.sumOf { it.total }, 0.000001, "إجمالي المشتريات")
        assertEquals(A.db.returns.size, B.db.returns.size, "عدد المرتجعات")
        assertEquals(A.db.returns.sumOf { it.amount }, B.db.returns.sumOf { it.amount }, 0.000001, "قيمة المرتجعات")
        assertEquals(A.db.expenses.size, B.db.expenses.size, "عدد المصروفات")
        assertEquals(A.db.expenses.sumOf { it.amount }, B.db.expenses.sumOf { it.amount }, 0.000001, "إجمالي المصروفات")
        assertEquals(A.db.collections.size, B.db.collections.size, "عدد السداد")
        assertEquals(A.db.collections.sumOf { it.amount }, B.db.collections.sumOf { it.amount }, 0.000001, "إجمالي السداد")

        // الهالك والورديات وسحب الإيراد
        assertEquals(A.db.wastes.size, B.db.wastes.size, "عدد الهالك")
        assertEquals(A.db.wastes.sumOf { it.qty.toDouble() }, B.db.wastes.sumOf { it.qty.toDouble() }, 0.000001, "كميات الهالك")
        assertEquals(A.db.wastes.sumOf { it.cost }, B.db.wastes.sumOf { it.cost }, 0.000001, "تكلفة الهالك")
        assertEquals(A.db.shifts.size, B.db.shifts.size, "عدد الورديات")
        A.db.shifts.zip(B.db.shifts.sortedBy { it.id }).forEach { (s1, s2) ->
            assertEquals(s1.id, s2.id, "رقم الوردية")
            assertEquals(s1.userName, s2.userName, "موظف الوردية")
            assertEquals(s1.startTs, s2.startTs, "بداية الوردية")
            assertEquals(s1.openFloat, s2.openFloat, 0.000001, "بداية الدرج")
            assertEquals(s1.counted, s2.counted, 0.000001, "المعدود")
            assertEquals(s1.variance, s2.variance, 0.000001, "الفرق")
            assertEquals(s1.closed, s2.closed, "مقفولة")
        }
        assertEquals(A.db.cashTakes.size, B.db.cashTakes.size, "عدد سحب الإيراد")
        assertEquals(A.db.cashTakes.sumOf { it.amount }, B.db.cashTakes.sumOf { it.amount }, 0.000001, "إجمالي سحب الإيراد")
        assertEquals(A.db.cashTakes.map { it.byName }.sorted(), B.db.cashTakes.map { it.byName }.sorted(), "اللي سحب")

        // الموردين
        assertEquals(A.db.suppliers.size, B.db.suppliers.size, "عدد الموردين")
        assertEquals(A.db.supPayments.sumOf { it.amount }, B.db.supPayments.sumOf { it.amount }, 0.000001, "دفعات الموردين")
        assertEquals(A.db.supCredits.sumOf { it.amount }, B.db.supCredits.sumOf { it.amount }, 0.000001, "أرصدة الموردين")
        assertEquals(A.db.supplierReturns.sumOf { it.amount }, B.db.supplierReturns.sumOf { it.amount }, 0.000001, "مرتجعات الموردين")
        assertEquals(A.db.supplierReturns.firstOrNull()?.lines, B.db.supplierReturns.firstOrNull()?.lines, "بنود مرتجع المورد")

        // الإعدادات اللي بتغيّر حساب الفلوس لازم تكون زي المصدر
        assertEquals(A.db.settings.roundTo5, B.db.settings.roundTo5, "تقريب الفكة")
        assertEquals(A.db.settings.returnPinLimit, B.db.settings.returnPinLimit, 0.000001, "حد المرتجع")
        assertEquals(A.db.settings.servicePct, B.db.settings.servicePct, 0.000001, "نسبة رسوم الخدمة")
        assertEquals(A.db.settings.commDefault, B.db.settings.commDefault, "عمولات التحويل")
        assertEquals(A.db.settings.payCash, B.db.settings.payCash, "دفع كاش")
        assertEquals(A.db.settings.scaleMode, B.db.settings.scaleMode, "معنى رقم الميزان")
        assertEquals(A.db.settings.businessType, B.db.settings.businessType, "نوع النشاط")
        assertEquals(A.db.settings.groups.toSet(), B.db.settings.groups.toSet(), "مجموعات الأصناف")

        // الرصيد على العميل لازم يطلع زي الأصل
        A.db.customers.forEach { c ->
            val cb = B.db.customers.firstOrNull { it.name == c.name } ?: error("عميل ناقص")
            assertEquals(A.balanceOf(c.id), B.balanceOf(cb.id), 0.000001, "رصيد ${c.name}")
        }

        // التقرير نفسه: كل سطر في صفحة التقارير لازم يطلع زي المصدر
        val rA = A.reportFor(java.time.LocalDate.parse("2026-12-04"), java.time.LocalDate.now())
        val rB = B.reportFor(java.time.LocalDate.parse("2026-12-04"), java.time.LocalDate.now())
        assertEquals(rA.sales, rB.sales, 0.000001, "المبيعات")
        assertEquals(rA.returns, rB.returns, 0.000001, "المرتجعات")
        assertEquals(rA.cogs, rB.cogs, 0.000001, "تكلفة البضاعة المباعة")
        assertEquals(rA.expensesTotal, rB.expensesTotal, 0.000001, "المصروفات")
        assertEquals(rA.wasteTotal, rB.wasteTotal, 0.000001, "الهالك")
        assertEquals(rA.netProfit, rB.netProfit, 0.000001, "صافي الربح")
        assertEquals(rA.purchases, rB.purchases, 0.000001, "المشتريات")
        assertEquals(rA.creditIssued, rB.creditIssued, 0.000001, "آجل اتصدر")
        assertEquals(rA.creditCollected, rB.creditCollected, 0.000001, "آجل اتحصل")
        assertEquals(rA.shiftVariance, rB.shiftVariance, 0.000001, "فروقات الورديات")

        // الاستيراد التاني: كله يتخطى، ومفيش حاجة تزيد
        val before = B.db.invoices.size + B.db.items.size + B.db.expenses.size + B.db.wastes.size + B.db.shifts.size
        for (s in sections) {
            val f = ExcelExport.saveSection(A, s, "1111")!!
            val r = ExcelImport.run(B, s, f, "1111")
            assertEquals(0, r.added, "الاستيراد التاني ضاف في $s")
        }
        val after = B.db.invoices.size + B.db.items.size + B.db.expenses.size + B.db.wastes.size + B.db.shifts.size
        assertEquals(before, after, "الاستيراد التاني غيّر عدد السجلات")
        assertEquals(stockValue(A), stockValue(B), 0.000001, "المخزون اتغير بعد الاستيراد التاني")
    }
}
