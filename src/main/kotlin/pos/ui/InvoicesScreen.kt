package pos.ui

import pos.ltr

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.text.font.FontWeight
import pos.data.*
import java.time.LocalDate

/** صفحة المدير لمراجعة كل الفواتير السابقة: فلتر بالتاريخ، بحث، تفاصيل وإيصال وطباعة، ومرتجع */
@Composable
fun InvoicesScreen(store: Store, user: User, toast: (String) -> Unit) {
    val now = LocalDate.now()
    var mode by remember { mutableStateOf("week") }
    var cFrom by remember { mutableStateOf(now.minusDays(6)) }
    var cTo by remember { mutableStateOf(now) }
    var q by remember { mutableStateOf("") }
    // كاميرات: أمر تركيب بضغطة من فاتورة البيع
    var woInv by remember { mutableStateOf<Invoice?>(null) }
    val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val (from, to) = when (mode) {
        "today" -> now to now
        "yesterday" -> now.minusDays(1) to now.minusDays(1)
        "week" -> now.minusDays(6) to now
        "month" -> now.withDayOfMonth(1) to now
        "all" -> LocalDate.of(2000, 1, 1) to now
        else -> (if (cFrom.isAfter(cTo)) cTo else cFrom) to (if (cFrom.isAfter(cTo)) cFrom else cTo)
    }
    val query = q.trim()
    val filtered = store.db.invoices.filter { it.status == "sale" }
        .filter { inv ->
            val d = inv.ts.take(10)
            d >= from.toString() && d <= to.toString() &&
                (query.isEmpty() || searchRow(query, inv.total, inv.id.toString(), inv.customerName, inv.sellerName,
                    inv.lines.joinToString(" ") { it.fullLabel }))
        }
        .sortedByDescending { it.id }
    var detail by remember { mutableStateOf<Invoice?>(null) }
    var retInv by remember { mutableStateOf<Invoice?>(null) }
    var voidInv by remember { mutableStateOf<Invoice?>(null) }

    Column(
        Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8)).onPreviewKeyEvent { e ->
            when {
                e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.key == androidx.compose.ui.input.key.Key.F5 -> { searchFocus.requestFocus(); true }
                e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.key == androidx.compose.ui.input.key.Key.Escape && q.isNotEmpty() -> { q = ""; true }
                else -> false
            }
        }
    ) {
        ScreenHeader("الفواتير", if (from == to) dateAr(from) else "من ${dateAr(from)} إلى ${dateAr(to)}")
        Spacer(Modifier.height(dp(10)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
            listOf("today" to "النهارده", "yesterday" to "أمس", "week" to "الأسبوع", "month" to "الشهر", "all" to "كل الفواتير", "custom" to "من - إلى")
                .forEach { (k, n) -> Chip(n, mode == k, { mode = k }) }
        }
        if (mode == "custom") {
            Spacer(Modifier.height(dp(10)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(24))) {
                DateBox("من", cFrom) { cFrom = it }
                DateBox("إلى", cTo) { cTo = it }
            }
        }
        Spacer(Modifier.height(dp(10)))
        PageSearchField(q, { q = it }, "دوّر برقم الفاتورة أو اسم العميل أو البائع أو المبلغ", focusRequester = searchFocus)
        Spacer(Modifier.height(dp(10)))
        Text("${filtered.size} فاتورة — إجمالي ${money(filtered.sumOf { it.total })} ج.م", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
        Spacer(Modifier.height(dp(8)))
        CardBox(Modifier.weight(1f).fillMaxWidth()) {
            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("مفيش فواتير في الفترة دي", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
                }
            } else {
                LazyCol(Modifier.fillMaxSize()) {
                    items(filtered, key = { it.id }) { inv ->
                        val returned = store.db.returns.filter { it.invoiceId == inv.id }
                        Row(Modifier.fillMaxWidth().clickable { detail = inv }.padding(vertical = dp(10)), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                                    Text("فاتورة ${ltr("#${inv.id}")}", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                                    if (store.fullyReturned(inv)) Pill("اترجعت كلها", Pal.red, Pal.redSoft)
                                    else if (returned.isNotEmpty()) Pill("فيها مرتجع", Pal.amber, Pal.amberSoft)
                                    if (inv.onCredit > 0.004) Pill("آجل ${money(inv.onCredit)} ج.م", Pal.tealDeep, Pal.tealSoft)
                                }
                                Text(
                                    fmtDate(inv.ts.take(10)) + " " + fmtTime(inv.ts) +
                                        (if (inv.sellerName.isNotBlank()) " — ${inv.sellerName}" else "") +
                                        (if (inv.customerName.isNotBlank()) " — العميل: ${inv.customerName}" else "") +
                                        " — " + inv.lines.joinToString("، ") { "${it.fullLabel} ×${it.qtyText}" },
                                    color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("${money(inv.total)} ج.م", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                                Text(
                                    if (inv.parts.isNotEmpty())
                                        inv.parts.joinToString(" + ") { "${Pay.short(it.method)} ${money(it.amount)}" } +
                                            (if (inv.owed > 0.004) " + آجل ${money(inv.owed)}" else "")
                                    else Pay.short(inv.payMethod),
                                    color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                            }
                            Spacer(Modifier.width(dp(12)))
                            if (BusinessTypes.hasField(store.db.settings, "workorders")) {
                                val made = store.db.workOrders.firstOrNull { it.sourceInvoiceId == inv.id }
                                if (made != null) Pill("أمر تركيب #" + made.no, Pal.tealDeep, Pal.tealSoft)
                                else {
                                    GhostBtn("أمر تركيب", { woInv = inv }, Modifier.width(dp(140)), height = 46)
                                    Spacer(Modifier.width(dp(8)))
                                }
                            }
                            GhostBtn("إرجاع", { retInv = inv }, Modifier.width(dp(110)), height = 46)
                            if (user.allows("void") && store.voidOf(inv.id) == null) {
                                Spacer(Modifier.width(dp(8)))
                                GhostBtn("إلغاء الفاتورة", { voidInv = inv }, Modifier.width(dp(150)), height = 46)
                            }
                        }
                        HLine()
                    }
                }
            }
        }
    }
    detail?.let { inv -> ReceiptDialog(inv, store, onDismiss = { detail = null }, toast = toast) }
    voidInv?.let { inv ->
        var reason by remember(inv.id) { mutableStateOf("") }
        var err by remember(inv.id) { mutableStateOf("") }
        WideAlertDialog(width = 528, 
            onDismissRequest = { voidInv = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "إلغاء الفاتورة", onClick = {
                    val e = store.voidInvoice(inv.id, user, reason)
                    if (e != null) err = e else { voidInv = null; toast("اتلغت فاتورة ${ltr("#${inv.id}")} ورجع المخزون والفلوس") }
                }, enabled = reason.isNotBlank()) { Text("إلغاء الفاتورة", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = if (reason.isNotBlank()) Pal.red else Pal.ink2) }
            },
            dismissButton = { TextButton(tip = "رجوع", onClick = { voidInv = null }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("إلغاء فاتورة ${ltr("#${inv.id}")}؟", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(480)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                    Text("الفاتورة هتفضل في السجل متعلّم عليها «ملغية» باسمك، والبضاعة هترجع للمخزون والفلوس هترجع بنفس طريقة الدفع (${money(inv.total)} ج.م).", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    BigField(reason, { reason = it.take(120); err = "" }, "سبب الإلغاء (إجباري)", Modifier.fillMaxWidth(), height = 60)
                    if (err.isNotEmpty()) Text(err, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
            }
        )
    }
    woInv?.let { inv ->
        var tech by remember(inv.id) { mutableStateOf("") }
        var due by remember(inv.id) { mutableStateOf("") }
        var fee by remember(inv.id) { mutableStateOf("") }
        WideAlertDialog(width = 560,
            onDismissRequest = { woInv = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "أمر تركيب", onClick = {
                    val (wo, err) = store.invoiceToWorkOrder(inv, tech, due, fee.replace(",", ".").toDoubleOrNull() ?: 0.0, user)
                    if (err != null) toast(err) else { woInv = null; toast("اتعمل أمر تركيب رقم " + (wo?.no ?: 0) + " — قيمة الشغل " + money(wo?.value ?: 0.0) + " ج.م") }
                }) { Text("أمر تركيب", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(onClick = { woInv = null }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("أمر تركيب من فاتورة ${ltr("#${inv.id}")}", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(500)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                    Text("العميل: " + inv.customerName.ifBlank { "غير مسجل" } + " · " + inv.lines.size + " بند", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    Text(inv.lines.joinToString("، ") { it.fullLabel + (if (it.serials.isNotEmpty()) " (سيريال " + it.serials.joinToString("، ") + ")" else "") },
                        color = Pal.ink, fontSize = fs(16), fontFamily = Body)
                    BigField(tech, { tech = it.take(25) }, "الفني المسؤول", Modifier.fillMaxWidth(), height = 56)
                    BigField(due, { due = it.filter { c -> c.isDigit() || c == '-' }.take(10) }, "الميعاد (يوم-شهر-سنة)", Modifier.fillMaxWidth(), height = 56)
                    BigField(fee, { fee = it.filter { c -> c.isDigit() || c == '.' }.take(8) }, "قيمة المصنعية (ج.م)", Modifier.fillMaxWidth(), height = 56, keyboardNumbers = true)
                }
            }
        )
    }
    retInv?.let { inv ->
        ReturnDialog(store, user, preselect = inv, onDismiss = { retInv = null }, onDone = { msg -> retInv = null; toast(msg) })
    }
}
