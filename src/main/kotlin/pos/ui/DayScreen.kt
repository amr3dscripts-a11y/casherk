package pos.ui

import pos.ltr

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pos.data.*
import pos.print.Receipt

@Composable
fun DayScreen(store: Store, user: User, onDeadStock: (() -> Unit)? = null, toast: (String) -> Unit) {
    val isManager = user.allows("reports")
    val sales = if (isManager) store.salesOf() else store.salesOf().filter { it.sellerName == user.name }
    val returnsN = store.returnCount()
    val revenue = store.revenueOf()
    val profit = store.profitOf()
    val soldLines = sales.flatMap { it.lines }.groupBy { it.name }
        .map { (name, lines) -> Triple(name, lines.sumOf { it.qty }, lines.sumOf { it.total }) }
        .sortedByDescending { it.second }
    val low = store.liveItems.filter { it.low }
    var receiptInv by remember { mutableStateOf<Invoice?>(null) }
    var showLog by remember { mutableStateOf(false) }
    var showCashTake by remember { mutableStateOf(false) }
    var showClothes by remember { mutableStateOf(false) }
    var showCarry by remember { mutableStateOf(false) }   // الفكة المعلّقة على المحل
    var showCashLog by remember { mutableStateOf(false) }  // سجل الكاش والتدقيق

    Column(Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8))) {
        ScreenHeader(if (isManager) "آخر اليوم" else "مبيعاتي النهاردة", dateAr()) {
            if (isManager) {
                GhostBtn("استلام إيراد", { showCashTake = true }, Modifier.width(dp(190)), height = 56)
                Spacer(Modifier.width(dp(10)))
            }
            GhostBtn("سجل العمليات (${store.txnsOf().size})", { showLog = true }, Modifier.width(dp(210)), height = 56)
            Spacer(Modifier.width(dp(10)))
            GhostBtn("حفظ تقرير اليوم", {
                val f = store.closeDay(user)
                toast(if (f != null) "التقرير اتحفظ: ${f.name}" else "حصلت مشكلة في حفظ التقرير")
            }, Modifier.width(dp(210)), height = 56)
        }
        // المحتوى تحت الهيدر بيتحرك لوحده — الهيدر والتابّات ثابتين فوق
        ScrollCol(Modifier.weight(1f)) {
        Spacer(Modifier.height(dp(18)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
            StatCard(if (isManager) "مبيعات اليوم" else "مبيعاتي", "${money(sales.sumOf { it.total })} ج.م", "${sales.size} فاتورة", Modifier.weight(1f))
            if (user.maySeeManagerFigures) StatCard("الربح التقديري", "${money(profit)} ج.م", "على أسعار الشراء المسجلة", Modifier.weight(1f), Pal.tealDeep)
            StatCard("مرتجعات", "$returnsN", if (returnsN == 0) "مفيش النهاردة" else "اترجعت للمخزون", Modifier.weight(1f))
            StatCard("أصناف قربت تخلص", "${low.size}", "راجعها قبل بكرة", Modifier.weight(1f), if (low.isEmpty()) Pal.ink else Pal.red)
        }
        Spacer(Modifier.height(dp(14)))
        if (isManager) {
            val dsWin = store.db.settings.deadStockWindow
            val dsRows = remember(store.db.invoices.size, store.db.items, dsWin) { store.deadStock(dsWin) }
            if (dsRows.isNotEmpty()) {
                val dsVal = dsRows.sumOf { it.value }
                val dsBig = dsRows.maxByOrNull { it.value }
                val dsOver = (store.db.settings.deadStockCountAlert > 0 && dsRows.size >= store.db.settings.deadStockCountAlert) ||
                    (store.db.settings.deadStockValueAlert > 0 && dsVal >= store.db.settings.deadStockValueAlert)
                CardBox(
                    Modifier.fillMaxWidth().then(if (onDeadStock != null) Modifier.clickable { onDeadStock() } else Modifier),
                    color = if (dsOver) Pal.amberSoft else Pal.white,
                    border = if (dsOver) Pal.amber else Pal.hair
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("أصناف راكدة", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                            Text(
                                "${dsRows.size} صنف عليها مخزون وماباعتش في آخر $dsWin يوم — ${money(dsVal)} ج.م واقفة",
                                color = Pal.ink2, fontSize = fs(16), fontFamily = Body
                            )
                            if (dsBig != null) Text(
                                "أكبر واحد: ${dsBig.item.name} بـ ${money(dsBig.value)} ج.م",
                                color = Pal.ink2, fontSize = fs(15), fontFamily = Body
                            )
                        }
                        if (onDeadStock != null) GhostBtn("شوفهم", { onDeadStock() }, Modifier.width(dp(150)), height = 50)
                    }
                }
                Spacer(Modifier.height(dp(14)))
            }
        }
        // تقفيل يوم الملابس: التيكيتات وفروق أسعارها والمرتجعات والرصيد — بيبان لما يكون فيه ملابس في اليوم
        val cc = store.clothesDayClose()
        if (cc.tickets > 0 || cc.invoicesWithoutTicket > 0 || cc.returns > 0) {
            CardBox(Modifier.fillMaxWidth(), color = if (cc.diffTickets > 0 || cc.invoicesWithoutTicket > 0) Pal.amberSoft else Pal.white,
                border = if (cc.diffTickets > 0 || cc.invoicesWithoutTicket > 0) Pal.amber else Pal.hair) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("تقفيل يوم الملابس", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                        Text("${cc.tickets} تيكيت · ${cc.pieces} قطعة · ${money(cc.total)} ج.م" +
                            (if (cc.diffTickets > 0) " · ⚠ ${cc.diffTickets} تيكيت بسعر مختلف عن النظام بفرق ${money(cc.diffTotal)} ج.م" else " · كل التيكيتات بسعر النظام") +
                            (if (cc.returns > 0) " · مرتجع ${cc.returns} بقيمة ${money(cc.returnedValue)} ج.م (استبدال ${cc.exchanges} · رصيد ${money(cc.creditGiven)})" else " · مفيش مرتجعات") +
                            (if (cc.invoicesWithoutTicket > 0) " · ⚠ ${cc.invoicesWithoutTicket} فاتورة بمقاسات من غير تيكيت" else ""),
                            color = if (cc.diffTickets > 0 || cc.invoicesWithoutTicket > 0) Pal.red else Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    }
                    GhostBtn("التيكيتات (${cc.tickets})", { showClothes = true }, Modifier.width(dp(200)), height = 50)
                }
            }
            Spacer(Modifier.height(dp(14)))
        }
        // ترحيل الباقي: الفكة اللي بقت رصيد على العملاء أو معلّقة على المحل — بتظهر في التقفيل
        val cs = store.changeCarrySummary()
        if (cs.any) {
            CardBox(Modifier.fillMaxWidth(), color = if (cs.pending > 0.004) Pal.amberSoft else Pal.white,
                border = if (cs.pending > 0.004) Pal.amber else Pal.hair) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("ترحيل الباقي", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                        Text("رصيد على العملاء ${money(cs.credit)} ج.م (${cs.creditCount})" +
                            (if (cs.pending > 0.004) " · معلّق على المحل ${money(cs.pending)} ج.م (${cs.pendingCount} فاتورة) — مش حق المحل" else " · مفيش معلّق") +
                            (if (cs.settled > 0.004) " · اتسلّم النهاردة ${money(cs.settled)} ج.م (${cs.settledCount})" else "") +
                            " · الباقي بالقرش بالظبط: مفيش تقريب",
                            color = if (cs.pending > 0.004) Pal.red else Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    }
                    if (cs.pendingCount > 0) GhostBtn("المعلّق (${cs.pendingCount})", { showCarry = true }, Modifier.width(dp(200)), height = 50)
                }
            }
            Spacer(Modifier.height(dp(14)))
        }
        // سجل الكاش والتدقيق: كل حركة في الدرج، وأي فلوس اتحركت من غير تفسير مكتوب
        val moves = store.cashLog()
        val audit = store.cashAudit(includeShiftDiff = user.maySeeManagerFigures)
        val auditRed = audit.count { it.sev == "red" }
        CardBox(Modifier.fillMaxWidth(), color = if (audit.isNotEmpty()) Pal.amberSoft else Pal.white,
            border = if (audit.isNotEmpty()) Pal.amber else Pal.hair) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("سجل الكاش والتدقيق", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Text("${moves.size} حركة كاش في اليوم · " +
                        (if (audit.isEmpty()) "كل فرق له تفسير مكتوب ✓" else "${audit.size} حاجة محتاجة تفسير" + (if (auditRed > 0) " · منها $auditRed فرق من غير سبب" else "")),
                        color = if (audit.isEmpty()) Pal.tealDeep else Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                GhostBtn("سجل الكاش (${moves.size})", { showCashLog = true }, Modifier.width(dp(200)), height = 50)
            }
        }
        Spacer(Modifier.height(dp(14)))
        val methodTotals = store.methodTotals()
        // الدرج بيتحسب بالمقبوض كاش ناقص اللي اتردّ كاش فعلًا (حتى لو الفاتورة كانت تحويل)
        val cashTotal = methodTotals.filter { Pay.isCash(it.method) }.sumOf { it.total } + store.returnedOrig(Pay.CASH) - store.drawerRefunds() + store.collectedVia(Pay.CASH) + cs.pending - cs.settled
        val transferTotal = methodTotals.filterNot { Pay.isCash(it.method) }.sumOf { it.total } +
            Pay.all.filterNot { Pay.isCash(it) }.sumOf { store.returnedOrig(it) - store.refundsVia(it) }
        val commTotal = store.commissionOf()
        CardBox(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("التحصيل حسب طريقة الدفع", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.weight(1f))
                val expToday = store.drawerExpenses()
                val takesToday = store.drawerCashTakes()
                Text("الكاش اللي في الدرج ${money(cashTotal - expToday - takesToday)} ج.م" + (if (expToday > 0) " (بعد مصروفات الدرج ${money(expToday)})" else "") + (if (takesToday > 0) " (بعد سحب إيراد ${money(takesToday)})" else "") + " · التحويلات والماكينة ${money(transferTotal)} ج.م" +
                        (if (commTotal > 0) " · عمولات ${money(commTotal)} ج.م" else ""),
                    color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                val outToday = store.expensesVia(Pay.OUTSIDE)
                if (outToday > 0) Text("مصروفات اتدفعت من بره الدرج ${money(outToday)} ج.م (مش من فلوس الدرج)", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
            Spacer(Modifier.height(dp(10)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                methodTotals.forEach { mt ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(dp(12)))
                            .background(if (Pay.isCash(mt.method)) Pal.tealSoft else Pal.sand)
                            .padding(horizontal = dp(12), vertical = dp(10))
                    ) {
                        Text(
                            Pay.label(mt.method) + " — " + Pay.kind(mt.method),
                            color = if (Pay.isCash(mt.method)) Pal.tealDeep else Pal.ink2,
                            fontSize = fs(14), fontFamily = Body
                        )
                        Spacer(Modifier.height(dp(4)))
                        Text("${money(mt.total)} ج.م", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                        Text("${mt.count} فاتورة", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                        val ev = if (Pay.isCash(mt.method)) store.drawerExpenses() else store.expensesVia(mt.method)
                        val cv = store.collectedVia(mt.method)
                        val rf = store.refundsVia(mt.method)
                        if (rf > 0) Text("- مرتجع اتردّ ${if (Pay.isCash(mt.method)) "من الدرج " else ""}${money(rf)} ج.م", color = Pal.red, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body)
                        val ro = store.returnedOrig(mt.method)
                        if (ro > 0) Text("منها مرتجع ${money(ro)} ج.م", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                        if (cv > 0) Text("+ تحصيل ديون ${money(cv)} ج.م", color = Pal.tealDeep, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body)
                        if (ev > 0) Text("- مصروفات ${money(ev)} ج.م", color = Pal.red, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body)
                        if (mt.commission > 0) {
                            Text("+ عمولة ${money(mt.commission)} ج.م", color = Pal.tealDeep, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body)
                        }
                    }
                }
            }
            val cs = store.creditSalesOf()
            val owed = store.totalOwed()
            if (cs.isNotEmpty() || store.collectionsOf().isNotEmpty() || owed > 0) {
                Spacer(Modifier.height(dp(10)))
                Text("آجل النهاردة ${money(cs.sumOf { it.onCredit - it.balanceUsed })} ج.م (${cs.size} فاتورة) · تحصيل ديون ${money(store.collectionsOf().sumOf { it.amount })} ج.م · إجمالي اللي على العملاء ${money(owed)} ج.م",
                    color = Pal.amber, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
        run {
            val chg = store.changeReport()
            if (chg.isNotEmpty() || isManager) {
                Spacer(Modifier.height(dp(14)))
                CardBox(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("الفكة المسجلة النهاردة", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                        Spacer(Modifier.weight(1f))
                        Text("السقف التحذيري ${money(store.changeWarnCap())} ج.م", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    }
                    Spacer(Modifier.height(dp(8)))
                    if (chg.isEmpty()) {
                        Text("مفيش فكة مسجلة النهاردة.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                            chg.forEach { row ->
                                Column(Modifier.weight(1f).clip(RoundedCornerShape(dp(12))).background(if (row.over) Pal.amberSoft else Pal.sand).padding(horizontal = dp(12), vertical = dp(10))) {
                                    Text(row.sellerName, color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                                    Text("${money(row.total)} ج.م", color = if (row.over) Pal.red else Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                                    Text("${row.count} فاتورة فيها فكة", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                                    if (row.over) Text("فوق السقف — راجعها", color = Pal.red, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body)
                                }
                            }
                        }
                    }
                    if (isManager) {
                        Spacer(Modifier.height(dp(10)))
                        var capTxt by remember { mutableStateOf(store.changeWarnCap().let { if (it == Math.floor(it)) it.toInt().toString() else it.toString() }) }
                        BigField(capTxt, { v -> capTxt = v.filter { c -> c.isDigit() || c == '.' }.take(7); store.updateSettings { st -> st.copy(changeWarnCap = (capTxt.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 100000.0)) } }, "سقف تحذيري للفكة (ج.م)", Modifier.width(dp(260)), height = 50, keyboardNumbers = true)
                    }
                }
            }
        }
        Spacer(Modifier.height(dp(18)))
        Row(Modifier.height(dp(320))) {
            CardBox(Modifier.weight(1f).fillMaxHeight()) {
                Text(if (isManager) "فواتير اليوم" else "فواتيري النهاردة", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(10)))
                HLine()
                if (sales.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("مفيش مبيعات النهاردة لسه", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
                    }
                } else {
                    LazyCol(Modifier.weight(1f).fillMaxWidth()) {
                        items(sales.reversed(), key = { it.id }) { inv ->
                            Row(Modifier.fillMaxWidth().clickable { receiptInv = inv }.padding(vertical = dp(11)), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("فاتورة ${ltr("#${inv.id}")}", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                                    Text(
                                        fmtTime(inv.ts) + " — " + inv.lines.joinToString("، ") { "${it.fullLabel} ×${it.qtyText}" } +
                                            (if (inv.sellerName.isNotBlank()) " — ${inv.sellerName}" else "") +
                                            (if (inv.offerName.isNotBlank()) " — ${inv.offerName} (−${money(inv.discount)})" else "") +
                                            (if (inv.commission > 0) " — عمولة ${money(inv.commission)}" else "") +
                                            " — ${Pay.short(inv.payMethod)}",
                                        color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                                }
                                Text("${money(inv.payable)} ج.م", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold,
                                    fontFamily = Head, textAlign = TextAlign.End)
                            }
                            HLine()
                        }
                    }
                }
            }
            Spacer(Modifier.width(dp(18)))
            CardBox(Modifier.weight(1f).fillMaxHeight()) {
                Text("الأصناف المباعة", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(10)))
                HLine()
                ScrollCol(Modifier.weight(1f).fillMaxWidth()) {
                if (soldLines.isEmpty()) {
                    Box(Modifier.height(dp(90)), contentAlignment = Alignment.Center) {
                        Text("—", color = Pal.ink2, fontSize = fs(18))
                    }
                } else {
                    soldLines.forEach { (name, q, t) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(9)), verticalAlignment = Alignment.CenterVertically) {
                            Text(name, color = Pal.ink, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(1f))
                            Text("× $q", color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.width(dp(60)), textAlign = TextAlign.Center)
                            Text("${money(t)} ج.م", color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold,
                                fontFamily = Body, modifier = Modifier.width(dp(100)), textAlign = TextAlign.End)
                        }
                        HLine()
                    }
                }
                Spacer(Modifier.height(dp(16)))
                Text("أصناف محتاجة طلب", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(8)))
                if (low.isEmpty()) {
                    Text("كل حاجة متغطية", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                } else {
                    low.forEach { item ->
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(6)), verticalAlignment = Alignment.CenterVertically) {
                            Text(item.name, color = Pal.ink, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(1f))
                            Pill(if (item.moveHint) "حرّك بضاعة · المخزن ${item.stockText(item.wqty)}" else "باقي ${item.stockText(item.qty)}", if (item.moveHint) Pal.amber else Pal.red, if (item.moveHint) Pal.amberSoft else Pal.redSoft)
                        }
                    }
                }
                }
                if (store.db.settings.lastDayClose.isNotEmpty()) {
                    Text("آخر يوم اتحفظ: ${fmtDate(store.db.settings.lastDayClose)}", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                }
            }
        }
        }
    }

    receiptInv?.let { inv ->
        ReceiptDialog(inv, store, onDismiss = { receiptInv = null }, toast = toast)
    }

    if (showLog) TxnDialog(store, onDismiss = { showLog = false })
    if (showCashTake) CashTakeDialog(store, user, toast, onDismiss = { showCashTake = false })
    if (showClothes) ClothesTicketsDialog(store, onDismiss = { showClothes = false })
    if (showCarry) PendingChangeDialog(store, user, toast, onDismiss = { showCarry = false })
    if (showCashLog) CashLogDialog(store, user, onDismiss = { showCashLog = false })
}

/**
 * سجل الكاش والتدقيق: كل حركة في الدرج بالوقت والنوع والمبلغ ومين عملها،
 * وفوقهم أي حاجة محتاجة تفسير (فرق من غير سبب، حركة من غير اسم).
 */
@Composable
private fun CashLogDialog(store: Store, user: User, onDismiss: () -> Unit) {
    val moves = store.cashLog()
    val audit = store.cashAudit(includeShiftDiff = user.maySeeManagerFigures)
    val inSum = moves.filter { it.amount > 0 }.sumOf { it.amount }
    val outSum = moves.filter { it.amount < 0 }.sumOf { -it.amount }
    WideAlertDialog(width = 1000,
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق", fontSize = fs(19), fontFamily = Body) } },
        title = { Text("سجل الكاش — " + dateAr(), fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(940)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("داخل ${money(inSum)} ج.م · خارج ${money(outSum)} ج.م · ${moves.size} حركة", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                if (audit.isEmpty()) {
                    Text("كل حركة ليها اسم وسبب — مفيش فلوس اتحركت من غير تفسير ✓", color = Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(dp(4))) {
                        audit.take(6).forEach { a ->
                            Text((if (a.sev == "red") "⚠ " else "• ") + a.text, color = if (a.sev == "red") Pal.red else Pal.amber,
                                fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                        }
                        if (audit.size > 6) Text("و${audit.size - 6} كمان — افتح التقارير", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    }
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(8))).background(Pal.sand).padding(horizontal = dp(8), vertical = dp(6))) {
                    Text("الوقت", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(160)))
                    Text("الحركة", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(170)))
                    Text("التفصيل", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.weight(1f))
                    Text("المبلغ", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(140)))
                    Text("مين", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(120)))
                }
                Box(Modifier.heightIn(max = dp(420)).verticalScroll(rememberScrollState())) {
                    Column(verticalArrangement = Arrangement.spacedBy(dp(3))) {
                        moves.forEach { m ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = dp(8), vertical = dp(3)), verticalAlignment = Alignment.CenterVertically) {
                                Text(m.ts.take(16).replace('T', ' '), color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(160)))
                                Text(m.kind, color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(170)))
                                Text(m.label, color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1)
                                Text((if (m.amount < 0) "−" else "+") + money(Math.abs(m.amount)) + " ج.م",
                                    color = if (m.amount < 0) Pal.red else Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(140)))
                                Text(if (m.person.isBlank()) "—" else m.person, color = if (m.person.isBlank()) Pal.red else Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(120)), maxLines = 1)
                            }
                        }
                        if (moves.isEmpty()) Text("مفيش حركة كاش في اليوم ده", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    }
                }
            }
        })
}

/**
 * الفكة المعلّقة: فلوس في الدرج ومش حق المحل. بتتسلّم للعميل وتتسجل باسم اللي سلّمها ووقتها،
 * وبتخرج من الدرج فورًا (نفس حساب الوردية).
 */
@Composable
private fun PendingChangeDialog(store: Store, user: User, toast: (String) -> Unit, onDismiss: () -> Unit) {
    val rows = store.pendingChangeCarries()
    val total = rows.sumOf { it.amount }
    WideAlertDialog(width = 900,
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق", fontSize = fs(19), fontFamily = Body) } },
        title = { Text("الفكة المعلّقة (${rows.size})", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(840)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("${rows.size} فاتورة · ${money(total)} ج.م في الدرج ومش حق المحل. بتتسلّم للعميل وتتسجل باسم اللي سلّمها.",
                    color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                Box(Modifier.heightIn(max = dp(380)).verticalScroll(rememberScrollState())) {
                    Column(verticalArrangement = Arrangement.spacedBy(dp(6))) {
                        rows.forEach { c ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = dp(6), vertical = dp(6)), verticalAlignment = Alignment.CenterVertically) {
                                Text("فاتورة " + ltr("#" + c.invoiceId), color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.width(dp(130)))
                                Text(money(c.amount) + " ج.م", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(130)))
                                Text(c.ts.take(16), color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(170)))
                                Text(c.byName + (if (c.customerName.isNotBlank()) " · " + c.customerName else ""), color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f))
                                GhostBtn("اتسلّمت", {
                                    val err = store.settleChangeCarry(c.id, user)
                                    toast(err ?: "اتسلّمت ${money(c.amount)} ج.م للعميل — خرجت من الدرج")
                                }, Modifier.width(dp(150)), height = 46)
                            }
                        }
                        if (rows.isEmpty()) Text("مفيش فكة معلّقة — الدرج كله حق المحل", color = Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                }
            }
        })
}

/**
 * تيكيتات الملابس في اليوم: كل تيكيت بسعره اللي اتحاسب عليه، وفرقه عن سعر النظام،
 * ومين باعه ولأي عميل، واللي رجع منه — دي ورقة المطابقة اليومية بتاعة الملابس.
 */
@Composable
private fun ClothesTicketsDialog(store: Store, onDismiss: () -> Unit) {
    val day = store.reportDay()
    val ticks = store.clothesTicketsOf(day)
    val cc = store.clothesDayClose(day)
    val warn = cc.diffTickets > 0 || cc.invoicesWithoutTicket > 0
    WideAlertDialog(width = 980,
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق", fontSize = fs(19), fontFamily = Body) } },
        title = { Text("تيكيتات الملابس — " + dateAr(), fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(920)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("${cc.tickets} تيكيت · ${cc.pieces} قطعة · ${money(cc.total)} ج.م" +
                    (if (cc.diffTickets > 0) " · ⚠ ${cc.diffTickets} تيكيت بسعر مختلف بفرق ${money(cc.diffTotal)} ج.م" else " · كل التيكيتات بسعر النظام") +
                    (if (cc.returns > 0) " · مرتجع ${cc.returns} (استبدال ${cc.exchanges} · رصيد ${money(cc.creditGiven)} ج.م)" else " · مفيش مرتجعات") +
                    (if (cc.invoicesWithoutTicket > 0) " · ⚠ ${cc.invoicesWithoutTicket} فاتورة بمقاسات من غير تيكيت" else ""),
                    color = if (warn) Pal.red else Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(8))).background(Pal.sand).padding(horizontal = dp(8), vertical = dp(6))) {
                    Text("التيكيت", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(80)))
                    Text("الصنف", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(230)))
                    Text("المقاس / اللون", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(140)))
                    Text("الكمية", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(70)))
                    Text("السعر", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(120)))
                    Text("الفرق عن النظام", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(130)))
                    Text("البائع", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.weight(1f))
                    Text("رجع", color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(60)))
                }
                Box(Modifier.heightIn(max = dp(400)).verticalScroll(rememberScrollState())) {
                    Column(verticalArrangement = Arrangement.spacedBy(dp(4))) {
                        ticks.forEach { t ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = dp(8), vertical = dp(4)), verticalAlignment = Alignment.CenterVertically) {
                                Text(t.no, color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.width(dp(80)))
                                Text(t.itemName, color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(230)), maxLines = 1)
                                Text(t.label, color = Pal.ink, fontSize = fs(15), fontFamily = Body, modifier = Modifier.width(dp(140)))
                                Text("×" + t.qty, color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.width(dp(70)))
                                Text(money(t.price * t.qty) + " ج.م", color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(120)))
                                Text(if (t.hasDiff) (if (t.diff > 0) "+" else "−") + money(Math.abs(t.diff) * t.qty) + " ج.م" else "مطابق",
                                    color = if (t.hasDiff) Pal.red else Pal.ink2, fontSize = fs(15), fontWeight = if (t.hasDiff) FontWeight.Bold else FontWeight.Normal, fontFamily = Body, modifier = Modifier.width(dp(130)))
                                Text(t.sellerName + (if (t.customerName.isNotBlank()) " · " + t.customerName else ""), color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1)
                                Text(if (t.returnedPieces > 0) "${t.returnedPieces}" else "—", color = if (t.returnedPieces > 0) Pal.red else Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.width(dp(60)))
                            }
                        }
                        if (ticks.isEmpty()) Text("مفيش تيكيتات ملابس في اليوم ده", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    }
                }
                Text("التيكيت هو اللي بيحكم في المرتجع: استبدال أو رصيد على العميل خلال ${store.returnDays()} يوم — مفيش كاش",
                    color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
        })
}

/** استلام إيراد: المدير بيسحب فلوس من الدرج كإيراد المحل. بيتسجل بمين وامتى وملحوظة اختيارية. */
@Composable
private fun CashTakeDialog(store: Store, user: User, toast: (String) -> Unit, onDismiss: () -> Unit) {
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val takes = store.cashTakesOf()
    WideAlertDialog(width = 568, 
        onDismissRequest = onDismiss,
        containerColor = Pal.white,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = {
                val a = amount.toDoubleOrNull()
                val err = if (a == null) "اكتب المبلغ اللي خدته من الدرج." else store.addCashTake(a, note, user)
                if (err != null) toast(err) else { toast("اتسجل سحب إيراد ${money(a!!)} ج.م"); onDismiss() }
            }) { Text("تسجيل السحب", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(tip = "رجوع", onClick = onDismiss) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("استلام إيراد من الدرج", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(520))) {
                if (user.maySeeManagerFigures) Text("رصيد الدرج دلوقتي: ${money(store.drawerNow())} ج.م", color = Pal.tealDeep, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(12)))
                BigField(amount, { v -> amount = v.filter { c -> c.isDigit() || c == '.' } }, "المبلغ اللي خدته", Modifier.fillMaxWidth(), height = 60, keyboardNumbers = true)
                Spacer(Modifier.height(dp(8)))
                BigField(note, { v -> note = v.take(120) }, "ملحوظة (اختياري)", Modifier.fillMaxWidth(), height = 52)
                if (takes.isNotEmpty()) {
                    Spacer(Modifier.height(dp(12)))
                    Text("سحوبات النهاردة", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    takes.forEach { t ->
                        Text("${fmtTime(t.ts)} · ${money(t.amount)} ج.م · ${t.byName}" + (if (t.note.isNotBlank()) " · ${t.note}" else ""),
                            color = Pal.ink, fontSize = fs(15), fontFamily = Body)
                    }
                }
            }
        }
    )
}

@Composable
private fun TxnDialog(store: Store, onDismiss: () -> Unit) {
    val txns = store.txnsOf().reversed()
    val payments = txns.count { it.kind == "payment" }
    val comm = store.commissionOf()
    WideAlertDialog(width = 628, 
        onDismissRequest = onDismiss,
        containerColor = Pal.white,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = { TextButton(tip = "إغلاق", onClick = onDismiss) { Text("إغلاق", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("سجل عمليات الدفع", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(580))) {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.sand)
                        .padding(horizontal = dp(14), vertical = dp(10))
                ) {
                    Column {
                        Text("عمليات النهاردة $payments · عمولات النهاردة ${money(comm)} ج.م",
                            color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Text("سطور الشهر: ${store.monthLines()} · كل عملية بتتسجل سطر واحد",
                            color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    }
                }
                Spacer(Modifier.height(dp(10)))
                if (txns.isEmpty()) {
                    Text("مفيش عمليات النهاردة لسه", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
                } else {
                    ScrollCol(Modifier.heightIn(max = dp(430))) {
                        txns.forEach { t ->
                            Row(Modifier.fillMaxWidth().padding(vertical = dp(10)), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        (if (t.kind == "return") "مرتجع فاتورة ${ltr("#${t.invoiceId}")}" else "فاتورة ${ltr("#${t.invoiceId}")}") +
                                            " — ${Pay.label(t.method)}",
                                        color = if (t.kind == "return") Pal.red else Pal.ink,
                                        fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body
                                    )
                                    Text(
                                        fmtTime(t.ts) + (if (t.seller.isNotBlank()) " · البائع: ${t.seller}" else ""),
                                        color = Pal.ink2, fontSize = fs(14), fontFamily = Body
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${money(t.amount)} ج.م", color = Pal.ink, fontSize = fs(18),
                                        fontWeight = FontWeight.Bold, fontFamily = Head, textAlign = TextAlign.End)
                                    if (t.commission != 0.0) {
                                        Text("+ عمولة ${money(t.commission)}", color = Pal.tealDeep, fontSize = fs(14),
                                            fontWeight = FontWeight.Bold, fontFamily = Body, textAlign = TextAlign.End)
                                    }
                                }
                            }
                            HLine()
                        }
                    }
                }
            }
        }
    )
}

@Composable
internal fun ReceiptDialog(inv: Invoice, store: Store, onDismiss: () -> Unit, toast: (String) -> Unit) {
    val img = remember(inv.id) { Receipt.render(inv, store.db.settings.shopName, logo = Logo.buffered(store.db.settings.logoPng), brandMode = store.db.settings.brandMode, acctBal = if (inv.customerId.isNotBlank()) store.balanceAsOf(inv.customerId, inv.ts) else null, opts = pos.print.PrintOpts.of(store.db.settings), taxRateOf = { id -> store.taxRateOf(id) }) }
    val bytes = remember(inv.id) {
        try { Receipt.savePng(img, java.io.File(pos.data.dataDir(), "last-receipt.png")) } catch (_: Throwable) {}
        Receipt.toPngBytes(img)
    }
    val bmp = remember(bytes) { org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap() }
    WideAlertDialog(
        width = 398,
        onDismissRequest = onDismiss,
        containerColor = Pal.sand,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "طباعة", onClick = {
                Thread {
                    val err = pos.print.Printers.print(img, store.db.settings)
                    if (err != null) toast(err)
                }.start()
            }) {
                Text("طباعة", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep)
            }
        },
        dismissButton = { TextButton(tip = "إغلاق", onClick = onDismiss) { Text("إغلاق", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("الفاتورة المطبوعة", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Box(Modifier.width(dp(350)).heightIn(max = dp(560)).verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                Image(bitmap = bmp, contentDescription = null, modifier = Modifier.width(dp(320)))
            }
        }
    )
}
