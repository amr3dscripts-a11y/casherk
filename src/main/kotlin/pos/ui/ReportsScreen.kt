package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pos.data.*
import java.time.LocalDate

@Composable
private fun RLine(label: String, value: String, bold: Boolean = false, color: Color = Pal.ink, sub: String = "", onClick: (() -> Unit)? = null) {
    Column {
        Row(Modifier.fillMaxWidth().let { if (onClick != null) it.clickable { onClick() } else it }.padding(vertical = dp(6)), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, color = if (bold) Pal.ink else Pal.ink2, fontSize = fs(if (bold) 19 else 18), fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontFamily = Body)
                if (sub.isNotEmpty()) Text(sub, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
            Text(value, color = color, fontSize = fs(if (bold) 22 else 19), fontWeight = FontWeight.Bold, fontFamily = Head)
            if (onClick != null) Text(" ‹", color = Pal.ink2, fontSize = fs(20), fontFamily = Body)
        }
        HLine()
    }
}

/**
 * نفس RLine بس الرقم تحت الوصف مش جنبه (طلب عمرو على شاشة التقارير العريضة):
 * الوصف فوق، والرقم تحته على نفس المحور، والخط الفاصل زي ما هو.
 * دالة جديدة عمدًا بدل باراميتر في RLine — الباراميتر على composable مستخدم في ملف
 * واحد بيخلّي النسخة القديمة والجديدة تتصادم لو الملفات اتكومبايلت لوحدها.
 */
@Composable
private fun RLineUnder(label: String, value: String, bold: Boolean = false, color: Color = Pal.ink, sub: String = "", onClick: (() -> Unit)? = null) {
    Column {
        Column(Modifier.fillMaxWidth().let { if (onClick != null) it.clickable { onClick() } else it }.padding(vertical = dp(6))) {
            Text(label, color = if (bold) Pal.ink else Pal.ink2, fontSize = fs(if (bold) 19 else 18), fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontFamily = Body)
            if (sub.isNotEmpty()) Text(sub, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(value, color = color, fontSize = fs(if (bold) 22 else 19), fontWeight = FontWeight.Bold, fontFamily = Head)
                if (onClick != null) Text(" ‹", color = Pal.ink2, fontSize = fs(20), fontFamily = Body)
            }
        }
        HLine()
    }
}

/** يختار الشكل: العريض = الرقم تحت الوصف، الضيق = زي الأصل بالحرف (٩٠٠ ماتتغيّرش). */
@Composable
private fun RLineWide(wide: Boolean, label: String, value: String, bold: Boolean = false, color: Color = Pal.ink, sub: String = "", onClick: (() -> Unit)? = null) {
    if (wide) RLineUnder(label, value, bold, color, sub, onClick) else RLine(label, value, bold, color, sub, onClick)
}

@Composable
private fun RCard(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    CardBox(modifier) {
        Text(title, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
        Spacer(Modifier.height(dp(6)))
        content()
    }
}

@Composable
fun DateBox(label: String, d: LocalDate, onPick: (LocalDate) -> Unit) {
    var dd by remember(d) { mutableStateOf(d.dayOfMonth.toString()) }
    var mm by remember(d) { mutableStateOf(d.monthValue.toString()) }
    var yy by remember(d) { mutableStateOf(d.year.toString()) }
    fun push() {
        val y = yy.toIntOrNull() ?: return; val m = mm.toIntOrNull() ?: return; val x = dd.toIntOrNull() ?: return
        runCatching { LocalDate.of(y, m, x) }.getOrNull()?.let(onPick)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(6))) {
        BigField(yy, { yy = it.filter { c -> c.isDigit() }.take(4); push() }, "سنة", Modifier.width(dp(150)), height = 50, keyboardNumbers = true)
        BigField(mm, { mm = it.filter { c -> c.isDigit() }.take(2); push() }, "شهر", Modifier.width(dp(120)), height = 50, keyboardNumbers = true)
        BigField(dd, { dd = it.filter { c -> c.isDigit() }.take(2); push() }, "يوم", Modifier.width(dp(120)), height = 50, keyboardNumbers = true)
        Text(label + " · " + dmy(d.toString()), color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
    }
}

/** تقرير المدير: فترة واحدة، أرقام مهمة بس */
@Composable
fun ReportsScreen(store: Store, user: User, onDeadStock: (() -> Unit)? = null, onExceptions: (() -> Unit)? = null, onSizes: (() -> Unit)? = null, toast: (String) -> Unit) {
    val now = LocalDate.now()
    var mode by remember { mutableStateOf("today") }
    var cFrom by remember { mutableStateOf(now) }
    var cTo by remember { mutableStateOf(now) }
    val (from, to) = when (mode) {
        "today" -> now to now
        "yesterday" -> now.minusDays(1) to now.minusDays(1)
        "week" -> now.minusDays(6) to now
        "month" -> now.withDayOfMonth(1) to now
        "year" -> now.withDayOfYear(1) to now
        else -> (if (cFrom.isAfter(cTo)) cTo else cFrom) to (if (cFrom.isAfter(cTo)) cFrom else cTo)
    }
    val r = store.reportFor(from, to)
    val managerFigures = user.maySeeManagerFigures
    var shiftReport by remember { mutableStateOf<Shift?>(null) }
    var deficitPick by remember { mutableStateOf(false) }
    fun m(v: Double) = money(v) + " ج.م"
    // العجز في صافي الربح بيفتح تقرير الوردية اللي وراه: لو فيه ورديات عاجزة كتير بتظهر قايمة (تاريخ، كاشير، عجز)، ولو واحدة بيفتح تقريرها على طول
    fun openDeficit() {
        val defs = r.shifts.filter { !it.auto && it.variance < 0 }.sortedBy { it.variance }
        when {
            defs.size == 1 -> shiftReport = defs.first()
            defs.size > 1 -> deficitPick = true
            r.shifts.isNotEmpty() -> toast("مفيش وردية عاجزة في الفترة دي — العجز من المصروفات أو التكلفة مش من الدرج.")
            else -> toast("مفيش ورديات اتقفلت في الفترة دي.")
        }
    }
    shiftReport?.takeIf { managerFigures }?.let { ShiftReportDialog(store, it, user) { shiftReport = null } }
    if (managerFigures && deficitPick) WideAlertDialog(width = 508,
        onDismissRequest = { deficitPick = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(onClick = { deficitPick = false }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("العجز من أنهي وردية؟", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            ScrollCol(Modifier.width(dp(460)).heightIn(max = dp(380)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("اختار الوردية عشان تفتح تقريرها:", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                r.shifts.filter { !it.auto && it.variance < 0 }.sortedBy { it.variance }.forEach { s ->
                    CardBox(Modifier.fillMaxWidth().clickable { deficitPick = false; shiftReport = s }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(s.userName, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text("${fmtDate(s.endTs.take(10))} · ${fmtTime(s.startTs)} - ${fmtTime(s.endTs)}", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                            }
                            Text("عجز ${money(-s.variance)} ج.م", color = Pal.red, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                        }
                    }
                }
            }
        }
    )
    Column(Modifier.fillMaxSize().padding(dp(18), dp(8))) {
        ScreenHeader("التقارير", if (from == to) dateAr(from) else "من ${dateAr(from)} إلى ${dateAr(to)}") {
            Row(horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                GhostBtn("تصدير PDF", {
                    try {
                        val f = pos.print.ReportPdf.save(r, store.db.settings.shopName, store.db.settings.looseItems, java.io.File(store.dir, "reports"), user)
                        toast("اتحفظ التقرير: " + f.name)
                        try { java.awt.Desktop.getDesktop().open(f) } catch (_: Throwable) {}
                    } catch (t: Throwable) { toast("معرفتش أعمل الـ PDF") }
                }, Modifier.width(dp(146)), height = 42)
                if (onDeadStock != null) GhostBtn("أصناف راكدة", { onDeadStock() }, Modifier.width(dp(148)), height = 42)
                if (onSizes != null) GhostBtn("المقاسات والألوان", { onSizes() }, Modifier.width(dp(174)), height = 42)
                if (onExceptions != null) GhostBtn("الاستثناءات", { onExceptions() }, Modifier.width(dp(146)), height = 42)
            }
        }
        Spacer(Modifier.height(dp(8)))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
            listOf("today" to "النهارده", "yesterday" to "أمس", "week" to "الأسبوع", "month" to "الشهر", "year" to "السنة", "custom" to "من - إلى")
                .forEach { (k, n) -> Chip(n, mode == k, { mode = k }) }
        }
        if (mode == "custom") Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
            DateBox("من", cFrom) { cFrom = it }
            DateBox("إلى", cTo) { cTo = it }
        }
        Spacer(Modifier.height(dp(8)))
        CardBox(Modifier.fillMaxWidth().weight(1f)) {
        ScrollCol(Modifier.fillMaxSize()) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            // على الشاشة العريضة الكروت بتتوزع على ٤ أعمدة بدل عمودين: كارت أضيق وأكتر في الصف
            // بدل صندوق عريض فاضي. على ٩٠٠ العرض بيقل عن ١٤٠٠ فالتوزيع زي ما هو بالحرف.
            val wideCards = maxWidth >= dp(1400)
            val leftA: @Composable () -> Unit = {
                RCard(if (managerFigures) "الأرباح" else "المبيعات", Modifier.fillMaxWidth()) {
                    if (wideCards) {
                        // طلب عمرو: الشرايط اتقسمت جدولين جنب بعض بدل شريط واحد طويل.
                        // الشريط الطويل كان بيعمل سكرول جوّه الكارت و«الهالك والتلف» كان بيختفي تحته.
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(16))) {
                            Column(Modifier.weight(1f)) {
                                Text("المبيعات والتكلفة", color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Spacer(Modifier.height(dp(2)))
                                RLineUnder("المبيعات", m(r.sales), sub = "${r.salesCount} فاتورة")
                                RLineUnder("المرتجعات", m(-Math.abs(r.returns)))
                                RLineUnder("صافي المبيعات", m(r.net), bold = true)
                                if (managerFigures) RLineUnder("تكلفة البضاعة المباعة", m(-Math.abs(r.cogs)), sub = "بسعر الشراء وقت البيع")
                                if (managerFigures) RLineUnder("مجمل الربح", m(r.gross), bold = true, color = if (r.gross >= 0) Pal.tealDeep else Pal.red)
                            }
                            Column(Modifier.weight(1f)) {
                                Text("المصروفات والنتيجة", color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Spacer(Modifier.height(dp(2)))
                                RLineUnder("المصروفات", m(-Math.abs(r.expensesTotal)))
                                if (managerFigures && (r.wasteTotal > 0 || store.db.settings.looseItems)) RLineUnder("الهالك والتلف", m(-Math.abs(r.wasteTotal)), sub = "بسعر الشراء")
                                if (managerFigures && r.netProfit < 0) RLineUnder("عجز", m(Math.abs(r.netProfit)), bold = true, color = Pal.red, sub = "دوس هنا تعرف العجز من أنهي وردية", onClick = { openDeficit() })
                                else if (managerFigures) RLineUnder("صافي الربح", m(r.netProfit), bold = true, color = Pal.tealDeep)
                                if (r.deliveryCount > 0) RLineUnder("رسوم توصيل (للمندوب)", m(r.deliveryFees), sub = "${r.deliveryCount} توصيل، مش داخلة في المبيعات ولا الأرباح")
                                if (r.failedCount > 0) RLineUnder("توصيل فاشل", m(-Math.abs(r.failedLoss)), sub = "${r.failedCount} فاتورة رجعت، المبلغ جوه المصروفات", color = Pal.red)
                            }
                        }
                    } else {
                        RLineWide(wideCards, "المبيعات", m(r.sales), sub = "${r.salesCount} فاتورة")
                        RLineWide(wideCards, "المرتجعات", m(-Math.abs(r.returns)))
                        RLineWide(wideCards, "صافي المبيعات", m(r.net), bold = true)
                        if (managerFigures) RLineWide(wideCards, "تكلفة البضاعة المباعة", m(-Math.abs(r.cogs)), sub = "بسعر الشراء وقت البيع")
                        if (managerFigures) RLineWide(wideCards, "مجمل الربح", m(r.gross), bold = true, color = if (r.gross >= 0) Pal.tealDeep else Pal.red)
                        RLineWide(wideCards, "المصروفات", m(-Math.abs(r.expensesTotal)))
                        if (managerFigures && (r.wasteTotal > 0 || store.db.settings.looseItems)) RLineWide(wideCards, "الهالك والتلف", m(-Math.abs(r.wasteTotal)), sub = "بسعر الشراء")
                        if (managerFigures && r.netProfit < 0) RLineWide(wideCards, "عجز", m(Math.abs(r.netProfit)), bold = true, color = Pal.red, sub = "دوس هنا تعرف العجز من أنهي وردية", onClick = { openDeficit() })
                        else if (managerFigures) RLineWide(wideCards, "صافي الربح", m(r.netProfit), bold = true, color = Pal.tealDeep)
                        if (r.deliveryCount > 0) RLineWide(wideCards, "رسوم توصيل (للمندوب)", m(r.deliveryFees), sub = "${r.deliveryCount} توصيل، مش داخلة في المبيعات ولا الأرباح")
                        if (r.failedCount > 0) RLineWide(wideCards, "توصيل فاشل", m(-Math.abs(r.failedLoss)), sub = "${r.failedCount} فاتورة رجعت، المبلغ جوه المصروفات", color = Pal.red)
                    }
                }
                if (managerFigures && (r.wasteTotal > 0 || store.db.settings.looseItems)) RCard("الهالك والتلف", Modifier.fillMaxWidth()) {
                    if (r.waste.isEmpty()) Text("مفيش هالك في الفترة دي", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    r.waste.forEach { (t, v) -> RLine(t, m(v)) }
                    r.wasteFlags.forEach { Text("⚠ " + it, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body) }
                }
            }
            val leftB: @Composable () -> Unit = {
                RCard("المشتريات", Modifier.fillMaxWidth()) {
                    RLine("بضاعة اتشترت", m(r.purchases), sub = "مش بتتخصم من الربح، التكلفة محسوبة فوق عند البيع")
                    if (r.purchasesCafe > 0.004) RLine("منها مشتريات تصنيع", m(r.purchasesCafe), sub = "المشتريات الموسومة «تصنيع» بس")
                }
                // قرار الوالد: أقسام التقرير جزء من **تصميم النشاط** مش نتيجة وجود بيانات.
                // «الكهرباء واللفات» بتظهر للنشاط اللي وحداته فيها متر (كهرباء/كاميرات)، ومابتظهرش
                // لنشاط مابيبيعش بالمتر (بلايستيشن/كافيه/موبايلات) — بدل ما كانت مربوطة بوجود أصناف متر.
                if (pos.data.BizSchema.unitsOf(store.db.settings).contains("m")) RCard("الكهرباء واللفات", Modifier.fillMaxWidth()) {
                    val fromIso = from.toString()
                    val toIso = to.toString() + " 23:59:59"
                    val meters = store.meterItems()
                    RLine("أصناف بتتباع بالمتر", meters.size.toString(), sub = "منها " + meters.count { it.rollSize > 0 } + " لفة")
                    val losses = store.rollLosses(fromIso, toIso)
                    RLine("فاقد اللفات", m(losses.sumOf { it.cost }), sub = losses.size.toString() + " قيد هالك")
                    val margins = store.brandMargin(fromIso, toIso)
                    if (margins.isEmpty()) Text("مفيش مبيعات في الفترة دي", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    margins.take(6).forEach { (g, sales, cost) -> RLine(g, m(sales - cost), sub = "مبيعات " + m(sales) + " · تكلفة " + m(cost)) }
                }
                RCard("المصروفات", Modifier.fillMaxWidth()) {
                    if (r.expenses.isEmpty()) Text("مفيش مصروفات في الفترة دي", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    r.expenses.forEach { (t, v) -> RLine(t, m(v)) }
                }
            }
            val rightA: @Composable () -> Unit = {
                RCard("المبيعات حسب طريقة الدفع", Modifier.fillMaxWidth()) {
                    if (r.byMethod.isEmpty()) Text("مفيش مبيعات", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    r.byMethod.forEach { (k, c, v) -> RLine(Pay.label(k), m(v), sub = "$c فاتورة") }
                }
                RCard("الآجل", Modifier.fillMaxWidth()) {
                    RLine("آجل اتباع", m(r.creditIssued))
                    RLine("اتحصّل من العملاء", m(r.creditCollected))
                }
                RCard("أكتر الأصناف مبيعًا", Modifier.fillMaxWidth()) {
                    if (r.topItems.isEmpty()) Text("مفيش مبيعات", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    r.topItems.forEach { (n, q, v) -> RLine(n, m(v), sub = "$q قطعة") }
                }
                RCard("مبيعات بالتصنيف", Modifier.fillMaxWidth()) {
                    if (r.byGroup.isEmpty()) Text("مفيش مبيعات", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    r.byGroup.forEach { (g, q, v) -> RLine(g, m(v), sub = "$q قطعة") }
                    if (r.psRevenue > 0.004) RLine("البلايستيشن (وقت وواي فاي)", m(r.psRevenue))
                }
            }
            val rightB: @Composable () -> Unit = {
                RCard(if (BusinessTypes.hasTables(store.db.settings)) "مبيعات كل ويتر" else "مبيعات كل موظف", Modifier.fillMaxWidth()) {
                    if (r.bySeller.isEmpty()) Text("مفيش مبيعات", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    r.bySeller.forEach { (n, c, v) -> RLine(n, m(v), sub = "$c فاتورة") }
                }
                RCard("المبيعات بالساعة", Modifier.fillMaxWidth()) {
                    if (r.byHour.isEmpty()) Text("مفيش مبيعات", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    val peak = r.byHour.maxByOrNull { it.third }
                    r.byHour.forEach { (h, c, v) ->
                        val isPeak = peak != null && peak.first == h
                        RLine(h, m(v), sub = if (isPeak) "$c فاتورة · الذروة" else "$c فاتورة", bold = isPeak, color = if (isPeak) Pal.tealDeep else Pal.ink)
                    }
                    if (peak != null) RLine("ساعة الذروة", peak.first, sub = "أعلى مبيعات في اليوم", bold = true, color = Pal.tealDeep)
                }
                if (managerFigures) RCard("عجز وزيادة الورديات", Modifier.fillMaxWidth()) {
                    if (r.shifts.isEmpty()) Text("مفيش ورديات اتقفلت في الفترة دي", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    r.shifts.forEach { s ->
                        val tag = if (s.auto) "اتقفلت من غير جرد" else if (s.variance < 0) "عجز" else if (s.variance > 0) "زيادة" else "مظبوطة"
                        RLine(s.userName, if (s.auto) "—" else m(s.variance), sub = "${s.endTs.take(10)} · $tag", color = if (s.auto || s.variance == 0.0) Pal.ink else if (s.variance < 0) Pal.red else Pal.tealDeep)
                    }
                    if (r.shifts.isNotEmpty()) RLine("الإجمالي", m(r.shiftVariance), bold = true, color = if (r.shiftVariance < 0) Pal.red else Pal.ink)
                }
            }
            if (wideCards) Row(horizontalArrangement = Arrangement.spacedBy(dp(14)), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dp(14))) { leftA() }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dp(14))) { leftB() }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dp(14))) { rightA() }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dp(14))) { rightB() }
            } else Row(horizontalArrangement = Arrangement.spacedBy(dp(14))) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dp(14))) { leftA(); leftB() }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dp(14))) { rightA(); rightB() }
            }
        }
        }
        }
    }
}
