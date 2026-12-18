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
        "اتدفع من بره الدرج", "من بره الدرج" -> Pay.OUTSIDE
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
    private fun shiftsSheet(x: Xlsx, store: Store, managerFigures: Boolean = true) {
        if (!managerFigures) {
            x.sheet("الورديات", listOf(10.0, 20.0, 22.0, 22.0, 10.0, 10.0, 12.0, 12.0, 12.0, 12.0, 12.0, 12.0, 12.0))
            x.head("رقم الوردية", "الموظف", "البداية", "النهاية", "مقفولة", "تلقائي", "مبيعات كاش", "مرتجعات كاش", "تحصيل", "مصروفات من الدرج", "سحب إيراد", "توصيل فاشل", "عدد الفواتير")
            store.db.shifts.sortedBy { it.startTs }.forEach { s ->
                x.row(s.id, s.userName, s.startTs, s.endTs, if (s.closed) "نعم" else "لا", if (s.auto) "نعم" else "لا",
                    s.cashSales, s.cashRefunds, s.collected, s.drawerExp, s.cashTakes, s.deliveryLoss, s.salesCount)
            }
            return
        }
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


    /** الإعدادات: اللي بيغيّر حساب الفلوس أو شكل التشغيل — ملف لوحده، والاستيراد بيقول كل إعداد اتغيّر */
    private fun settingsSheet(x: Xlsx, store: Store) {
        val s = store.db.settings
        x.sheet("الإعدادات", listOf(30.0, 22.0, 46.0))
        x.head("الإعداد", "القيمة", "بيأثر في إيه")
        fun yes(b: Boolean) = if (b) "نعم" else "لا"
        x.row("اسم المحل", s.shopName, "بيظهر على الفاتورة والشاشة")
        // أنكور التجربة والسماح: بيتنقلوا مع الملف، والاستيراد بياخد الأقدم — عشان تصدير/استيراد مايبدأش تجربة جديدة
        x.row("بداية التجربة (ثانية)", s.licenceTrialStart.toString(), "أنكور التجربة — الأقدم هو اللي يمشي")
        x.row("بداية السماح (ثانية)", s.licenceGraceStart.toString(), "أنكور مهلة التحقق — الأقدم هو اللي يمشي")
        x.row("نوع النشاط", when (s.businessType) { "supermarket" -> "سوبر ماركت"; "restaurant" -> "مطعم"; "phone" -> "محل موبايلات"; "ps" -> "بلايستيشن"; "general" -> "عام"; else -> s.businessType.ifBlank { "عام" } }, "بيغيّر الشاشات والأقسام المتاحة")
        x.row("تقريب الفكة", yes(s.roundTo5), "بيقرّب الإجمالي لأقرب فكة")
        x.row("أصناف بالوزن مسموحة", yes(s.looseItems), "بتفتح بيع الكيلو واللتر")
        x.row("بادئة باركود الميزان", s.scalePrefix, "أول رقم بيعرّفك إن الباركود بتاع ميزان")
        x.row("طول كود الميزان", s.scaleCodeLen.toString(), "عدد أرقام الباركود")
        x.row("طول رقم الوزن", s.scaleValLen.toString(), "عدد أرقام الوزن/السعر جوه الباركود")
        x.row("معنى رقم الميزان", if (s.scaleMode == "price") "سعر" else "وزن", "الرقم اللي في الباركود وزن ولا سعر")
        x.row("دفع كاش", yes(s.payCash), "طريقة دفع متاحة في الكاشير")
        x.row("دفع فودافون كاش", yes(s.payVodafone), "طريقة دفع متاحة")
        x.row("دفع إنستاباي", yes(s.payInstapay), "طريقة دفع متاحة")
        x.row("دفع فيزا", yes(s.payVisa), "طريقة دفع متاحة")
        x.row("عمولة فودافون الافتراضية", (s.commDefault["vodafone"] ?: 0.0).toString(), "بتتحسب على التحويل")
        x.row("عمولة إنستاباي الافتراضية", (s.commDefault["instapay"] ?: 0.0).toString(), "بتتحسب على التحويل")
        x.row("عمولة فيزا الافتراضية", (s.commDefault["visa"] ?: 0.0).toString(), "بتتحسب على التحويل")
        x.row("حد المرتجع من غير مدير", s.returnPinLimit.toString(), "فوق المبلغ ده المرتجع محتاج كود المدير")
        x.row("نسبة رسوم الخدمة", s.servicePct.toString(), "رسوم بتتضاف على فاتورة المطعم")
        x.row("سعر ساعة الواي فاي", s.wifiRate.toString(), "سعر ساعة الواي فاي")
        x.row("عدد الطاولات", s.tableCount.toString(), "عدد طاولات المطعم (0 = الافتراضي)")
        x.row("طباعة تلقائية", yes(s.autoPrint), "طباعة الفاتورة بعد البيع")
        x.row("وضع الطباعة", when (s.printMode) { "net" -> "شبكة"; "com" -> "منفذ COM"; else -> "درايفر ويندوز" }, "إزاي البرنامج بيوصل للطابعة")
        x.row("طابعة الشبكة (IP)", s.printHost, "عنوان الطابعة على الشبكة")
        x.row("منفذ طابعة الشبكة", s.printPort.toString(), "غالبًا 9100")
        x.row("منفذ COM", s.printCom, "اسم المنفذ زي COM1")
        x.row("توافق الطابعات القديمة", yes(s.printLegacy), "لطابعات قديمة مش بتفهم الأمر الجديد")
        x.row("مدة اعتبار الصنف راكد (يوم)", s.deadStockWindow.toString(), "بعد كام يوم من غير بيع يبقى راكد")
        x.row("تنبيه قيمة الراكد", s.deadStockValueAlert.toString(), "تنبيه لو قيمة الراكد عدّت المبلغ (0 = مقفول)")
        x.row("تنبيه عدد الأصناف الراكدة", s.deadStockCountAlert.toString(), "تنبيه لو العدد عدّى الرقم (0 = مقفول)")
        x.row("شكل الهوية", when (s.brandMode) { "image" -> "صورة بس"; "name" -> "اسم بس"; else -> "صورة واسم" }, "شكل الشعار على الشاشة والفاتورة")
        x.row("آخر يوم تقفيل", s.lastDayClose, "آخر يوم اتعمل عليه تقفيل")
        x.row("مجموعات الأصناف", s.groups.joinToString("، "), "المجموعات اللي بتظهر في الكاشير")
        x.row("حجم الواجهة", s.uiScale.toString(), "كبّر/صغّر الشاشة")
        x.row("الوضع الداكن", yes(s.darkMode), "ألوان الشاشة")
    }

    private fun customersSheet(x: Xlsx, store: Store) {
        x.sheet("العملاء", listOf(26.0, 16.0, 12.0, 18.0, 14.0))
        x.head("الاسم", "التليفون", "الحد الأقصى", "الباركود", "الرصيد عليه")
        store.db.customers.sortedBy { it.name }.forEach { c ->
            x.row(c.name, c.phone, c.limit, c.barcode, store.balanceOf(c.id))
        }
    }

    /** الجرد: العدّ نفسه، والتعديلات اللي اتعملت بعده، ونقل البضاعة بين المخزن والمحل */
    private fun stocktakeSheet(x: Xlsx, store: Store) {
        val d = store.db
        x.sheet("الجرد", listOf(10.0, 14.0, 8.0, 18.0, 22.0, 12.0, 30.0, 12.0, 12.0, 12.0))
        x.head("رقم الجرد", "التاريخ", "الوقت", "الموظف", "النطاق", "المكان", "الصنف", "النظام وقت العد", "المعدود", "الفرق")
        d.stocktake?.let { c ->
            val byId = d.items.associateBy { it.id }
            c.entries.entries.sortedBy { byId[it.key]?.name ?: "" }.forEach { (iid, e) ->
                x.row(c.id, c.startedTs.take(10), timeOf(c.startedTs), c.byName, if (c.all) "كل الأصناف" else c.group,
                    if (c.place == "wh") "المخزن" else "المحل", byId[iid]?.name ?: iid, e.sysAtCount, e.counted, e.counted - e.sysAtCount)
            }
        }
        x.sheet("تعديلات المخزون", listOf(10.0, 14.0, 8.0, 30.0, 12.0, 12.0, 12.0, 18.0, 10.0, 12.0))
        x.head("رقم التعديل", "التاريخ", "الوقت", "الصنف", "قبل", "بعد", "الفرق", "الموظف", "الجرد", "المكان")
        d.adjustments.sortedBy { it.ts }.forEach { a ->
            x.row(a.id, a.ts.take(10), timeOf(a.ts), a.itemName, a.oldQty, a.newQty, a.newQty - a.oldQty, a.byName, a.countId,
                if (a.place == "wh") "المخزن" else "المحل")
        }
        x.sheet("التحويلات", listOf(10.0, 14.0, 8.0, 30.0, 12.0, 14.0, 14.0, 14.0, 18.0))
        x.head("رقم التحويل", "التاريخ", "الوقت", "الصنف", "الكمية", "الوحدة", "من", "إلى", "الموظف")
        d.transfers.sortedBy { it.ts }.forEach { t ->
            x.row(t.id, t.ts.take(10), timeOf(t.ts), t.itemName, t.qty, if (t.unit > 1) "علبة (" + t.unit + ")" else "قطعة",
                if (t.from == "wh") "المخزن" else "المحل", if (t.to == "wh") "المخزن" else "المحل", t.byName)
        }
    }

    /** العروض: الخصومات والباكدجات اللي بتتطبق على الفواتير */
    private fun offersSheet(x: Xlsx, store: Store) {
        x.sheet("العروض", listOf(10.0, 28.0, 12.0, 12.0, 12.0, 12.0, 10.0, 18.0, 36.0))
        x.head("رقم العرض", "الاسم", "النوع", "القيمة", "من تاريخ", "إلى تاريخ", "شغال", "النطاق", "المستهدف")
        store.db.offers.sortedBy { it.startDate }.forEach { o ->
            val target = when (o.scope) {
                "items" -> o.itemIds.joinToString("، ") { id -> store.db.items.firstOrNull { it.id == id }?.name ?: id }
                "groups" -> o.groups.joinToString("، ")
                "ps" -> "ساعات بلايستيشن " + o.psHours + " + " + (store.db.items.firstOrNull { it.id == o.psItemId }?.name ?: "")
                else -> "كل الأصناف"
            }
            x.row(o.id, o.name, if (o.kind == "amount") "مبلغ" else "نسبة %", o.value, o.startDate, o.endDate,
                if (o.active) "نعم" else "لا", o.scopeLabel, target)
        }
    }

    /** الحضور والانصراف: كل حركة بكود الموظف أو بتسجيل المدير */
    private fun attendanceSheet(x: Xlsx, store: Store) {
        x.sheet("الحضور", listOf(10.0, 22.0, 12.0, 10.0, 10.0, 10.0, 10.0, 10.0, 18.0, 30.0))
        x.head("رقم الحركة", "الموظف", "التاريخ", "الحضور", "الانصراف", "الساعات", "مش محسوم", "تقدير", "يدوي", "سجّلها", "ملاحظة")
        var unknown = 0
        store.db.attendance.sortedBy { it.inTs }.forEach { a ->
            // الساعات: فاضية لما الفترة مش معروفة (مفيش انصراف ومفيش نبضة قريبة). **صفر** معناها
            // «ماشتغلش» — ودي معلومة مختلفة تمامًا عن «مش عارف»، فمابنكتبش صفر مكان المجهول.
            val unknownRow = store.attUnknown(a)
            val hours: Any? = if (unknownRow) {
                unknown++; ""
            } else runCatching {
                if (a.inTs.isBlank() || a.outTs.isBlank()) 0.0 else {
                    val m = java.time.Duration.between(LocalDateTime.parse(a.inTs), LocalDateTime.parse(a.outTs)).toMinutes()
                    Math.round(m / 6.0) / 10.0
                }
            }.getOrDefault(0.0)
            x.row(a.id, a.userName, a.date.ifBlank { a.inTs.take(10) }, timeOf(a.inTs), timeOf(a.outTs), hours,
                if (unknownRow) "نعم" else "لا",
                if (store.attEstimated(a)) "مقدّر من آخر نبضة" else "",
                if (a.manual) "نعم" else "لا", a.byName, a.note)
        }
        if (unknown > 0) {
            x.row("", "فيه $unknown فترة مش محسومة — خانة الساعات فاضية ومش داخلة في أي مجموع", "", "", "", "", "", "", "", "", "")
        }
    }

    /** طلبات التوريد: اللي اتبعت للموردين واللي وصل منهم */
    private fun ordersSheet(x: Xlsx, store: Store) {
        x.sheet("طلبات التوريد", listOf(10.0, 10.0, 24.0, 12.0, 12.0, 14.0, 12.0, 14.0, 26.0))
        x.head("رقم الطلب", "رقم العرض", "المورد", "التاريخ", "الحالة", "الإجمالي", "المكان", "أنشأه", "ملاحظة")
        store.db.orders.sortedBy { it.date }.forEach { o ->
            val st = when (o.status) {
                "draft" -> "مسودة"; "pending" -> "اتبعت للمورد"; "partial" -> "وصل جزء"
                "received" -> "وصل كله"; "canceled" -> "ملغي"; else -> o.status
            }
            x.row(o.id, o.number, o.supplierName, o.date, st, o.total, if (o.place == "wh") "المخزن" else "المحل", o.createdBy, o.note)
        }
        x.sheet("بنود طلبات التوريد", listOf(10.0, 32.0, 14.0, 10.0, 10.0, 12.0, 14.0))
        x.head("رقم الطلب", "الصنف", "الوحدة", "الكمية", "وصل", "سعر الوحدة", "الإجمالي")
        store.db.orders.sortedBy { it.date }.forEach { o ->
            o.lines.forEach { l ->
                x.row(o.id, l.name, if (l.isPack) "علبة (" + l.unit + ")" else "قطعة", l.qty, l.receivedQty, l.price, l.total)
            }
        }
    }

    private fun reportsSheet(x: Xlsx, store: Store, managerFigures: Boolean = true) {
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
        if (managerFigures) x.row("تكلفة البضاعة المباعة", -Math.abs(r.cogs), "بسعر الشراء وقت البيع")
        if (managerFigures) x.row("مجمل الربح", r.gross, "")
        x.row("المصروفات", -Math.abs(r.expensesTotal), "")
        if (managerFigures) x.row("الهالك والتلف", -Math.abs(r.wasteTotal), "بسعر الشراء")
        if (managerFigures) x.row("صافي الربح", r.netProfit, "")
        x.row("المشتريات", r.purchases, "")
        x.row("آجل اتصدر", r.creditIssued, "")
        x.row("آجل اتحصّل", r.creditCollected, "")
        if (managerFigures) x.row("فروقات الورديات", r.shiftVariance, "سالب = عجز")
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

    /**
     * تصدير قسم واحد. section: items | customers | invoices | purchases | returns | reports | all
     * محتاج كود مدير — والمراجعة هنا قبل أي ملف يتكتب (مش في الشاشة بس). null = الكود غلط، مفيش ملف.
     */
    fun saveSection(store: Store, section: String, managerPin: String, viewer: User? = null): File? {
        // مسارات النسخ/الاسترجاع الداخلية تستعمل تحقق كود المدير، والواجهة بتمرّر الحساب المفتوح.
        val managerFigures = viewer == null || viewer.maySeeManagerFigures
        if (store.managerGate(managerPin) != null) return null
        return when (section) {
        "items" -> write(store, "items") { itemsSheet(it, store) }
        "customers" -> write(store, "customers") { customersSheet(it, store) }
        "invoices" -> write(store, "invoices") { invoiceSheets(it, store) }
        "purchases" -> write(store, "purchases") { purchasesSheet(it, store) }
        "returns" -> write(store, "returns") { returnsSheet(it, store) }
        "expenses" -> write(store, "expenses") { expensesSheet(it, store) }
        "debts" -> write(store, "debts") { debtsSheet(it, store) }
        "wastes" -> write(store, "wastes") { wastesSheet(it, store) }
        "shifts" -> write(store, if (managerFigures) "shifts" else "shift-activity") { shiftsSheet(it, store, managerFigures) }
        "cashtakes" -> write(store, "cashtakes") { cashTakesSheet(it, store) }
        "suppliers" -> write(store, "suppliers") { suppliersSheets(it, store) }
        "settings" -> write(store, "settings") { settingsSheet(it, store) }
        "reports" -> write(store, if (managerFigures) "reports" else "sales-report") { reportsSheet(it, store, managerFigures) }
        "stocktake" -> write(store, "stocktake") { stocktakeSheet(it, store) }
        "offers" -> write(store, "offers") { offersSheet(it, store) }
        "attendance" -> write(store, "attendance") { attendanceSheet(it, store) }
        "orders" -> write(store, "orders") { ordersSheet(it, store) }
        else -> saveAllUnchecked(store, managerFigures)
        }
    }

    /** ملف واحد فيه كل حاجة — للمحاسب أو للنقل لبرنامج تاني (محتاج كود مدير) */
    fun saveAll(store: Store, managerPin: String): File? {
        if (store.managerGate(managerPin) != null) return null
        return saveAllUnchecked(store)
    }

    private fun saveAllUnchecked(store: Store, managerFigures: Boolean = true): File = write(store, if (managerFigures) "all" else "all-activity") { x -> buildAll(x, store, managerFigures) }

    /** بصمة محتوى التصدير كله — بتتقارن قبل/بعد تغيير الإعدادات عشان نتأكد إن مفيش رقم اتغير */
    fun contentSignature(store: Store): String {
        val x = Xlsx()
        buildAll(x, store)
        // سطر «تاريخ التصدير» بيتغير مع الساعة، ومش جزء من محتوى المحل
        return x.signature().replace(Regex("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}"), "<time>")
    }

    /** كل الشيتات في ملف واحد */
    private fun buildAll(x: Xlsx, store: Store, managerFigures: Boolean = true) {
        shopSheet(x, store)
        itemsSheet(x, store)
        invoiceSheets(x, store)
        returnsSheet(x, store)
        purchasesSheet(x, store)
        expensesSheet(x, store)
        debtsSheet(x, store)
        wastesSheet(x, store)
        shiftsSheet(x, store, managerFigures)
        cashTakesSheet(x, store)
        suppliersSheets(x, store)
        settingsSheet(x, store)
        customersSheet(x, store)
        stocktakeSheet(x, store)
        offersSheet(x, store)
        attendanceSheet(x, store)
        ordersSheet(x, store)
        reportsSheet(x, store, managerFigures)
    }
}
