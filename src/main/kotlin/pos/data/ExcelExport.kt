package pos.data

import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * تصدير البيانات لملفات Excel. قسم لكل ملف (أصناف، عملاء، فواتير، مشتريات، مرتجعات، تقارير)
 * وزيادة ملف واحد فيه كل حاجة للمحاسب أو للنقل لبرنامج تاني.
 * الملف بيتقري عادي على أي جهاز فيه Excel ومن غير نت، والأرقام بتتكتب أرقام مش نصوص.
 */
object ExcelExport {

    fun dir(store: Store): File = File(store.dir, "exports").apply { runCatching { mkdirs() } }

    // اسم لاتيني: أسماء الملفات العربية بتتحول «؟» على أجهزة إعداداتها مش UTF-8
    private fun stamp() = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm"))

    fun fileName(section: String) = "casherk-$section-${stamp()}.xlsx"

    private fun unitAr(u: String): String = when (u) {
        "kg" -> "كيلو"; "l" -> "لتر"; "m" -> "متر"; else -> "قطعة"
    }

    private fun methodAr(m: String): String = runCatching { Pay.label(m) }.getOrDefault(m)

    /** الوقت جوه اليوم من ts — بنصدّره عشان الاستيراد يرجّع الساعة زي الأصل (تقارير الورديات) */
    private fun timeOf(ts: String): String = ts.substringAfter('T', "").take(5)

    private fun kindAr(k: String): String = when (k) {
        "collect" -> "تحصيل"; "advance" -> "دفعة مقدمة"; "change" -> "باقي محتفظ بيه"
        "applied" -> "تطبيق رصيد"; "returncredit" -> "رصيد مرتجع"; "refund" -> "رد رصيد"
        else -> k
    }

    /** الكمية بالوحدة اللي الناس بتشوفها: 1500 (ألف) للكيلو بتتكتب 1.5 */
    private fun q(base: Int, scale: Int): Double = Math.round(base.toDouble() * 100.0 / scale.coerceAtLeast(1)) / 100.0

    fun methodOf(s: String): String = when (s.trim()) {
        "كاش", "نقدي" -> Pay.CASH
        "فودافون", "فودافون كاش" -> "vodafone"
        "انستاباي", "إنستاباي" -> "instapay"
        "فيزا", "بطاقة" -> "visa"
        "آجل" -> "credit"
        else -> Pay.CASH
    }

    // ---------- الصفحات ----------
    private fun shopSheet(x: Xlsx, store: Store) {
        val d = store.db; val s = d.settings
        x.sheet("المحل", listOf(26.0, 44.0))
        x.head("البيان", "القيمة")
        x.row("اسم المحل", s.shopName.ifBlank { "—" })
        x.row("نوع النشاط", when (s.businessType) { "supermarket" -> "سوبر ماركت"; "restaurant" -> "مطعم"; "phone" -> "محل موبايلات"; "ps" -> "بلايستيشن"; else -> s.businessType.ifBlank { "عام" } })
        x.row("نسخة البرنامج", pos.AppInfo.VERSION)
        x.row("تاريخ التصدير", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
        x.row("عدد الأصناف", store.liveItems.size)
        x.row("عدد الفواتير", d.invoices.count { it.status == "sale" })
        x.row("عدد العملاء", d.customers.size)
        x.row("قيمة المخزون (بسعر الشراء)", store.liveItems.sumOf { (it.qty + it.wqty).toDouble() / it.scale * it.buyPrice })
        x.row("إجمالي المبيعات المسجلة", d.invoices.filter { it.status == "sale" }.sumOf { it.total })
        x.row("إجمالي اللي على العملاء", store.totalOwed())
    }

    private fun itemsSheet(x: Xlsx, store: Store) {
        x.sheet("الأصناف", listOf(12.0, 18.0, 30.0, 16.0, 10.0, 11.0, 11.0, 11.0, 11.0, 11.0, 11.0, 14.0, 10.0, 10.0, 10.0, 14.0, 24.0))
        x.head("الكود", "الباركود", "الاسم", "المجموعة", "الوحدة", "كمية المحل", "كمية المخزن", "الإجمالي", "سعر البيع", "سعر الشراء", "سعر الجملة", "قيمة المخزون", "الحد الأدنى", "اتبيع (عدد)", "في العلبة", "تاريخ الشراء", "موديلات")
        store.liveItems.sortedBy { it.name }.forEach { i ->
            val total = i.qty + i.wqty
            x.row(
                i.code, i.barcode, i.name, i.group, unitAr(i.unitType),
                q(i.qty, i.scale), q(i.wqty, i.scale), q(total, i.scale),
                i.salePrice, i.buyPrice, i.wholePrice,
                Math.round(total.toDouble() / i.scale * i.buyPrice * 100.0) / 100.0,
                i.lowAt, i.soldCount, i.perPack, i.buyDate, i.models.joinToString("، ")
            )
        }
    }

    private fun invoiceSheets(x: Xlsx, store: Store) {
        val sales = store.db.invoices.filter { it.status == "sale" }.sortedBy { it.ts }
        x.sheet("الفواتير", listOf(10.0, 12.0, 8.0, 18.0, 14.0, 12.0, 10.0, 12.0, 12.0, 22.0, 10.0, 10.0))
        x.head("رقم الفاتورة", "التاريخ", "الوقت", "الكاشير", "طريقة الدفع", "الإجمالي", "الخصم", "المدفوع", "الآجل", "العميل", "عدد السطور", "توصيل")
        sales.forEach { inv ->
            x.row(
                inv.id, inv.ts.take(10), fmtTime(inv.ts), inv.sellerName.ifBlank { "—" },
                if (inv.isSplit) "مقسّم" else methodAr(inv.payMethod),
                inv.total, inv.discount, inv.paidNow, inv.onCredit,
                inv.customerName.ifBlank { inv.deliveryName }, inv.lines.size, inv.delivery
            )
        }
        x.sheet("بنود الفواتير", listOf(10.0, 32.0, 12.0, 10.0, 12.0, 14.0, 12.0, 22.0))
        x.head("رقم الفاتورة", "الصنف", "الوحدة", "الكمية", "سعر الوحدة", "إجمالي السطر", "التكلفة", "الإضافات")
        sales.forEach { inv ->
            inv.lines.forEach { l ->
                x.row(inv.id, l.name, lineUnit(store, l), q(l.qty, l.scale), l.price, l.total, l.cost, l.modsText)
            }
        }
    }

    /** وحدة السطر كما يشوفها الكاشير: «علبة (12)» أو «كيلو» — مش «قطعة» لكل حاجة */
    private fun lineUnit(store: Store, l: SaleLine): String {
        if (l.isPack) return "علبة (${l.unit})"
        val ut = store.db.items.firstOrNull { it.id == l.itemId }?.unitType.orEmpty()
        return l.unitWord.ifBlank { unitAr(ut) }
    }

    private fun returnsSheet(x: Xlsx, store: Store) {
        x.sheet("المرتجعات", listOf(10.0, 12.0, 8.0, 10.0, 22.0, 12.0, 12.0, 12.0, 22.0, 22.0, 14.0, 10.0))
        x.head("رقم المرتجع", "التاريخ", "الوقت", "الفاتورة", "الكاشير", "القيمة", "اتردّ كاش", "اتخصم من الآجل", "السبب", "العميل", "طريقة الدفع", "تالف")
        store.db.returns.sortedBy { it.ts }.forEach { r ->
            val cust = store.db.customers.firstOrNull { it.id == r.customerId }?.name.orEmpty()
            x.row(r.id, r.date.ifBlank { r.ts.take(10) }, timeOf(r.ts), r.invoiceId, r.byName.ifBlank { "—" }, r.amount, r.refund, r.creditReduced, r.reason, cust, methodAr(r.origMethod), if (r.damaged) "نعم" else "لا")
        }
        // بنود المرتجع في صفحة لوحدها: الاستيراد بيرجّع السطور بالكمية والوحدة الصح
        x.sheet("بنود المرتجعات", listOf(10.0, 32.0, 12.0, 10.0, 12.0, 12.0))
        x.head("رقم المرتجع", "الصنف", "الوحدة", "الكمية", "سعر الوحدة", "التكلفة")
        store.db.returns.sortedBy { it.ts }.forEach { r ->
            r.lines.forEach { l -> x.row(r.id, l.name, lineUnit(store, l), q(l.qty, l.scale), l.price, l.cost) }
        }
    }

    private fun purchasesSheet(x: Xlsx, store: Store) {
        x.sheet("المشتريات", listOf(10.0, 12.0, 8.0, 24.0, 12.0, 12.0, 14.0, 16.0, 12.0, 44.0, 12.0, 10.0))
        x.head("رقم العملية", "التاريخ", "الوقت", "المورد", "المكان", "الإجمالي", "طريقة الدفع", "الموظف", "النوع", "الوصف", "كود المورد", "المرتجع")
        store.db.purchases.sortedBy { it.ts }.forEach { p ->
            x.row(p.id, p.date.ifBlank { p.ts.take(10) }, timeOf(p.ts), p.supplier.ifBlank { "—" }, if (p.place == "wh") "المخزن" else "المحل", p.total, methodAr(p.payMethod), p.byName, if (p.kind == "return") "مرتجع" else "شراء", p.lines.joinToString("، "), p.supplierId, p.returnId)
        }
    }

    /** المصروفات: بتتخصم من كاش الدرج، ومنها اللي مربوط بمشتريات بضاعة (بيظهر في المشتريات مش هنا) */
    private fun expensesSheet(x: Xlsx, store: Store) {
        x.sheet("المصروفات", listOf(12.0, 12.0, 8.0, 22.0, 12.0, 16.0, 24.0, 34.0, 16.0, 14.0))
        x.head("رقم المصروف", "التاريخ", "الوقت", "النوع", "المبلغ", "اتدفع من", "اتدفع لمين", "ملاحظة", "الموظف", "مرتبط بمشتريات")
        store.db.expenses.sortedBy { it.ts }.forEach { e ->
            x.row(e.id, e.date.ifBlank { e.ts.take(10) }, timeOf(e.ts), e.type, e.amount, methodAr(e.paidFrom), e.paidTo, e.note, e.by, if (e.purchaseId > 0) e.purchaseId else "")
        }
    }

    /** تحصيلات وسداد الآجل: بتخصم من رصيد العميل وبتظهر في «آجل اتحصّل» */
    private fun debtsSheet(x: Xlsx, store: Store) {
        x.sheet("سداد الآجل", listOf(12.0, 12.0, 8.0, 24.0, 12.0, 14.0, 16.0, 12.0, 16.0, 30.0))
        x.head("رقم السداد", "التاريخ", "الوقت", "العميل", "المبلغ", "الطريقة", "النوع", "الفاتورة", "الموظف", "ملاحظة")
        store.db.collections.sortedBy { it.ts }.forEach { p ->
            x.row(p.id, p.date.ifBlank { p.ts.take(10) }, timeOf(p.ts), p.customerName, p.amount, methodAr(p.method), kindAr(p.kind), if (p.invoiceId > 0) p.invoiceId else "", p.by, p.note)
        }
    }


    /** الهالك والتلف: بيتخصم من المخزون وقت تسجيله، فمابيتحركش تاني وقت الاستيراد */
    private fun wastesSheet(x: Xlsx, store: Store) {
        x.sheet("الهالك", listOf(10.0, 12.0, 8.0, 30.0, 12.0, 10.0, 26.0, 12.0, 16.0))
        x.head("رقم الهالك", "التاريخ", "الوقت", "الصنف", "الوحدة", "الكمية", "السبب", "التكلفة", "الموظف")
        store.db.wastes.sortedBy { it.ts }.forEach { w ->
            x.row(w.id, w.date.ifBlank { w.ts.take(10) }, timeOf(w.ts), w.itemName,
                w.unitWord.ifBlank { if (w.scale >= 1000) "كيلو" else "قطعة" }, q(w.qty, w.scale), w.reason, w.cost, w.byName)
        }
    }

    /** الورديات: عدّ الدرج والفرق — أساس مراجعة الكاش */
    private fun shiftsSheet(x: Xlsx, store: Store) {
        x.sheet("الورديات", listOf(10.0, 20.0, 22.0, 22.0, 12.0, 12.0, 12.0, 12.0, 10.0, 10.0, 12.0, 12.0, 12.0, 14.0, 12.0, 12.0, 12.0, 18.0, 28.0, 12.0))
        x.head("رقم الوردية", "الموظف", "البداية", "النهاية", "بداية الدرج", "المتوقع", "المعدود", "الفرق", "مقفولة", "تلقائي",
            "مبيعات كاش", "مرتجعات كاش", "تحصيل", "مصروفات من الدرج", "سحب إيراد", "توصيل فاشل", "عدد الفواتير", "قفلها", "ملاحظة", "فرق الافتتاح")
        store.db.shifts.sortedBy { it.startTs }.forEach { s ->
            x.row(s.id, s.userName, s.startTs, s.endTs, s.openFloat, s.expected, s.counted, s.variance,
                if (s.closed) "نعم" else "لا", if (s.auto) "نعم" else "لا",
                s.cashSales, s.cashRefunds, s.collected, s.drawerExp, s.cashTakes, s.deliveryLoss, s.salesCount, s.closedBy, s.note, s.openDiff)
        }
    }

    /** سحب الإيراد من الدرج: فلوس خرجت بمعرفة المدير */
    private fun cashTakesSheet(x: Xlsx, store: Store) {
        x.sheet("سحب الإيراد", listOf(12.0, 12.0, 8.0, 12.0, 40.0, 18.0))
        x.head("رقم السحب", "التاريخ", "الوقت", "المبلغ", "ملاحظة", "الموظف")
        store.db.cashTakes.sortedBy { it.ts }.forEach { c ->
            x.row(c.id, c.ts.take(10), timeOf(c.ts), c.amount, c.note, c.byName)
        }
    }


    /** الموردين: القايمة + الدفعات + الأرصدة + المرتجعات في ملف واحد، أربع صفحات */
    private fun suppliersSheets(x: Xlsx, store: Store) {
        x.sheet("الموردين", listOf(12.0, 28.0, 16.0, 40.0))
        x.head("كود المورد", "الاسم", "التليفون", "ملاحظات")
        store.db.suppliers.sortedBy { it.name }.forEach { s -> x.row(s.id, s.name, s.phone, s.notes) }

        x.sheet("دفعات الموردين", listOf(12.0, 12.0, 8.0, 12.0, 26.0, 12.0, 12.0, 14.0, 16.0))
        x.head("رقم الدفعة", "التاريخ", "الوقت", "كود المورد", "المورد", "المبلغ", "الطريقة", "الموظف", "فاتورة الشراء")
        store.db.supPayments.sortedBy { it.ts }.forEach { p ->
            x.row(p.id, p.date.ifBlank { p.ts.take(10) }, timeOf(p.ts), p.supplierId, p.supplierName, p.amount,
                methodAr(p.method), p.by, if (p.purchaseId > 0) p.purchaseId else "")
        }

        x.sheet("أرصدة الموردين", listOf(12.0, 12.0, 26.0, 12.0, 40.0))
        x.head("رقم الحركة", "التاريخ", "كود المورد", "المبلغ", "ملاحظة")
        store.db.supCredits.sortedBy { it.date }.forEach { c -> x.row(c.id, c.date, c.supplierId, c.amount, c.note) }

        x.sheet("مرتجعات الموردين", listOf(12.0, 12.0, 8.0, 12.0, 26.0, 12.0, 30.0, 22.0, 14.0, 12.0, 14.0, 10.0, 16.0))
        x.head("رقم المرتجع", "التاريخ", "الوقت", "كود المورد", "المورد", "المكان", "البنود", "السبب", "التسوية", "المبلغ", "الطريقة", "الحالة", "الموظف")
        store.db.supplierReturns.sortedBy { it.ts }.forEach { r ->
            x.row(r.id, r.date.ifBlank { r.ts.take(10) }, timeOf(r.ts), r.supplierId, r.supplierName,
                if (r.place == "wh") "المخزن" else "المحل", r.lines.joinToString("، "), r.reason,
                when (r.settle) { "cash" -> "كاش"; "exchange" -> "تبديل"; "credit" -> "رصيد"; else -> r.settle },
                r.amount, methodAr(r.method), if (r.status == "open") "مستني البضاعة" else "خلصت", r.byName)
        }
    }

    private fun customersSheet(x: Xlsx, store: Store) {
        x.sheet("العملاء", listOf(26.0, 16.0, 12.0, 18.0, 14.0))
        x.head("الاسم", "التليفون", "الحد الأقصى", "الباركود", "الرصيد عليه")
        store.db.customers.sortedBy { it.name }.forEach { c ->
            x.row(c.name, c.phone, c.limit, c.barcode, store.balanceOf(c.id))
        }
    }

    private fun reportsSheet(x: Xlsx, store: Store) {
        val d = store.db
        val from = d.invoices.filter { it.status == "sale" }.mapNotNull { runCatching { LocalDate.parse(it.ts.take(10)) }.getOrNull() }.minOrNull() ?: LocalDate.now()
        val to = LocalDate.now()
        val r = store.reportFor(from, to)
        x.sheet("التقارير", listOf(34.0, 16.0, 30.0))
        x.head("البيان", "القيمة", "ملاحظة")
        x.row("من تاريخ", from.toString(), "")
        x.row("إلى تاريخ", to.toString(), "")
        x.row("المبيعات", r.sales, if (r.salesCount == 1) "فاتورة واحدة" else "${r.salesCount} فواتير")
        x.row("المرتجعات", -Math.abs(r.returns), "")
        x.row("صافي المبيعات", r.net, "")
        x.row("تكلفة البضاعة المباعة", -Math.abs(r.cogs), "بسعر الشراء وقت البيع")
        x.row("مجمل الربح", r.gross, "")
        x.row("المصروفات", -Math.abs(r.expensesTotal), "")
        x.row("الهالك والتلف", -Math.abs(r.wasteTotal), "بسعر الشراء")
        x.row("صافي الربح", r.netProfit, "")
        x.row("المشتريات", r.purchases, "")
        x.row("آجل اتصدر", r.creditIssued, "")
        x.row("آجل اتحصّل", r.creditCollected, "")
        x.row("فروقات الورديات", r.shiftVariance, "سالب = عجز")
        x.row("", "", "")
        x.head("طريقة الدفع", "عدد الفواتير", "الإجمالي")
        r.byMethod.forEach { (m, c, v) -> x.row(methodAr(m), c, v) }
        x.row("", "", "")
        x.head("أعلى الأصناف", "الكمية", "القيمة")
        r.topItems.forEach { (n, q, v) -> x.row(n, q, v) }
        x.row("", "", "")
        x.head("الكاشير", "عدد الفواتير", "الإجمالي")
        r.bySeller.forEach { (n, c, v) -> x.row(n, c, v) }
        if (r.expenses.isNotEmpty()) {
            x.row("", "", "")
            x.head("المصروفات بالنوع", "", "الإجمالي")
            r.expenses.forEach { (t, v) -> x.row(t, "", v) }
        }
    }

    // ---------- الحفظ ----------
    private fun write(store: Store, section: String, build: (Xlsx) -> Unit): File {
        val x = Xlsx()
        build(x)
        val f = File(dir(store), fileName(section))
        x.save(f)
        return f
    }

    /** تصدير قسم واحد. section: items | customers | invoices | purchases | returns | reports */
    fun saveSection(store: Store, section: String): File = when (section) {
        "items" -> write(store, "items") { itemsSheet(it, store) }
        "customers" -> write(store, "customers") { customersSheet(it, store) }
        "invoices" -> write(store, "invoices") { invoiceSheets(it, store) }
        "purchases" -> write(store, "purchases") { purchasesSheet(it, store) }
        "returns" -> write(store, "returns") { returnsSheet(it, store) }
        "expenses" -> write(store, "expenses") { expensesSheet(it, store) }
        "debts" -> write(store, "debts") { debtsSheet(it, store) }
        "wastes" -> write(store, "wastes") { wastesSheet(it, store) }
        "shifts" -> write(store, "shifts") { shiftsSheet(it, store) }
        "cashtakes" -> write(store, "cashtakes") { cashTakesSheet(it, store) }
        "suppliers" -> write(store, "suppliers") { suppliersSheets(it, store) }
        "reports" -> write(store, "reports") { reportsSheet(it, store) }
        else -> saveAll(store)
    }

    /** ملف واحد فيه كل حاجة — للمحاسب أو للنقل لبرنامج تاني */
    fun saveAll(store: Store): File = write(store, "all") { x ->
        shopSheet(x, store)
        itemsSheet(x, store)
        invoiceSheets(x, store)
        returnsSheet(x, store)
        purchasesSheet(x, store)
        expensesSheet(x, store)
        debtsSheet(x, store)
        wastesSheet(x, store)
        shiftsSheet(x, store)
        cashTakesSheet(x, store)
        suppliersSheets(x, store)
        customersSheet(x, store)
        reportsSheet(x, store)
    }
}
