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
                i.qty, i.wqty, total,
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
        x.sheet("بنود الفواتير", listOf(10.0, 32.0, 12.0, 10.0, 12.0, 14.0, 22.0))
        x.head("رقم الفاتورة", "الصنف", "الوحدة", "الكمية", "سعر الوحدة", "إجمالي السطر", "الإضافات")
        sales.forEach { inv ->
            inv.lines.forEach { l ->
                x.row(inv.id, l.name, if (l.isPack) "علبة (${l.unit})" else unitAr(l.unitWord.ifBlank { "piece" }), l.qty, l.price, l.total, l.modsText)
            }
        }
    }

    private fun returnsSheet(x: Xlsx, store: Store) {
        x.sheet("المرتجعات", listOf(10.0, 12.0, 10.0, 22.0, 12.0, 12.0, 12.0, 22.0))
        x.head("رقم المرتجع", "التاريخ", "الفاتورة", "الكاشير", "القيمة", "اتردّ كاش", "اتخصم من الآجل", "السبب")
        store.db.returns.sortedBy { it.ts }.forEach { r ->
            x.row(r.id, r.date.ifBlank { r.ts.take(10) }, r.invoiceId, r.byName.ifBlank { "—" }, r.amount, r.refund, r.creditReduced, r.reason)
        }
    }

    private fun purchasesSheet(x: Xlsx, store: Store) {
        x.sheet("المشتريات", listOf(10.0, 12.0, 24.0, 12.0, 12.0, 14.0, 16.0, 12.0))
        x.head("رقم العملية", "التاريخ", "المورد", "المكان", "الإجمالي", "طريقة الدفع", "الموظف", "النوع")
        store.db.purchases.sortedBy { it.ts }.forEach { p ->
            x.row(p.id, p.date.ifBlank { p.ts.take(10) }, p.supplier.ifBlank { "—" }, if (p.place == "store") "المخزن" else "المحل", p.total, methodAr(p.payMethod), p.byName, if (p.kind == "return") "مرتجع" else "شراء")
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
        customersSheet(x, store)
        reportsSheet(x, store)
    }
}
