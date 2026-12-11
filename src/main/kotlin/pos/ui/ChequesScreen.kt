package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

/**
 * الشيكات: الشيك مش كاش.
 * الاستلام بيسجل الشيك بس، والرصيد ماينقصش غير عند التحصيل، والدرج مايتأثرش غير عند التحصيل.
 * الشيك المستقبلي مايتحصلش قبل تاريخه، والمرتجع بيرجّع الرصيد والفلوس.
 */
@Composable
fun ChequesScreen(store: Store, user: User, toast: (String) -> Unit) {
    var filter by remember { mutableStateOf("open") }
    var receiveOpen by remember { mutableStateOf(false) }
    var collectFor by remember { mutableStateOf<Cheque?>(null) }
    var bounceFor by remember { mutableStateOf<Cheque?>(null) }
    var replaceFor by remember { mutableStateOf<Cheque?>(null) }

    val all = store.cheques()
    val today = today()
    val overdue = all.filter { it.state == "received" && it.dueDate.isNotBlank() && it.dueDate < today }
    val list = when (filter) {
        "open" -> all.filter { it.state == "received" }
        "overdue" -> overdue
        "collected" -> all.filter { it.state == "collected" }
        "bounced" -> all.filter { it.state == "bounced" }
        else -> all
    }
    val pending = store.chequesPendingTotal()
    val overdueTotal = Math.round(overdue.sumOf { (it.amount - it.collectedAmount).coerceAtLeast(0.0) } * 100.0) / 100.0

    Column(Modifier.fillMaxSize().padding(dp(16))) {
        ScreenHeader("الشيكات", "تحت التحصيل ${money(pending)} ج.م · متأخر ${money(overdueTotal)} ج.م") {
            PrimaryBtn("استلام شيك", { receiveOpen = true }, Modifier.width(dp(220)), color = Pal.tealBtn, height = 56)
        }
        Spacer(Modifier.height(dp(10)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
            listOf("open" to "تحت التحصيل", "overdue" to "متأخر", "collected" to "محصّل", "bounced" to "مرتجع", "all" to "الكل").forEach { (k, label) ->
                Chip(label, filter == k, { filter = k }, Modifier.width(dp(if (k == "overdue") 130 else 160)), stretch = true)
            }
            Spacer(Modifier.weight(1f))
            Text("${list.size} شيك", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
        }
        Spacer(Modifier.height(dp(10)))
        if (list.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text("مفيش شيكات في القسم ده", color = Pal.ink2, fontSize = fs(20), fontFamily = Body)
            }
        } else {
            ScrollCol(Modifier.fillMaxWidth().weight(1f)) {
                list.forEach { c ->
                    val left = Math.round((c.amount - c.collectedAmount).coerceAtLeast(0.0) * 100.0) / 100.0
                    val late = c.state == "received" && c.dueDate.isNotBlank() && c.dueDate < today
                    CardBox(Modifier.fillMaxWidth(), pad = 10) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("شيك ${c.no} · ${c.customerName}", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text(
                                    "استحقاق ${c.dueDate}" + (if (c.bank.isNotBlank()) " · ${c.bank}" else "") +
                                        (if (c.state == "received" && c.collectedAmount > 0.004) " · اتحصّل منه ${money(c.collectedAmount)}" else "") +
                                        (if (c.state == "bounced" && c.bounceReason.isNotBlank()) " · السبب: ${c.bounceReason}" else ""),
                                    color = if (late) Pal.red else Pal.ink2, fontSize = fs(15), fontFamily = Body
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("${money(c.amount)} ج.م", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                                Text(
                                    store.chequeStateLabel(c.state) + (if (c.state == "received" && c.collectedAmount > 0.004) " · الباقي ${money(left)}" else ""),
                                    color = if (late) Pal.red else if (c.state == "collected") Pal.tealDeep else Pal.ink2,
                                    fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body
                                )
                            }
                            Spacer(Modifier.width(dp(10)))
                            if (c.state == "received") {
                                GhostBtn("تحصيل", { collectFor = c }, Modifier.width(dp(110)), height = 44)
                                Spacer(Modifier.width(dp(6)))
                                GhostBtn("ارتجاع", { bounceFor = c }, Modifier.width(dp(110)), height = 44)
                                Spacer(Modifier.width(dp(6)))
                                GhostBtn("بديل", { replaceFor = c }, Modifier.width(dp(90)), height = 44)
                            }
                        }
                    }
                    Spacer(Modifier.height(dp(8)))
                }
            }
        }
    }

    if (receiveOpen) ChequeReceiveDialog(store, user, toast, onClose = { receiveOpen = false })
    collectFor?.let { c -> ChequeCollectDialog(store, user, c, toast) { collectFor = null } }
    bounceFor?.let { c -> ChequeBounceDialog(store, user, c, toast) { bounceFor = null } }
    replaceFor?.let { c -> ChequeReplaceDialog(store, user, c, toast) { replaceFor = null } }
}

/** استلام شيك من عميل: بيتسجل تحت التحصيل، ومفيش فلوس في الدرج ولا نقص في رصيد العميل */
@Composable
fun ChequeReceiveDialog(store: Store, user: User, toast: (String) -> Unit, onClose: () -> Unit,
                        presetCustomer: String = "", presetAmount: Double = 0.0, presetInvoice: Long = 0L,
                        onDone: (Long) -> Unit = {}) {
    var no by remember { mutableStateOf("") }
    var bank by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf(if (presetAmount > 0.004) money(presetAmount) else "") }
    var due by remember { mutableStateOf(java.time.LocalDate.parse(today()).plusDays(30).toString()) }
    var cust by remember { mutableStateOf(presetCustomer) }
    var q by remember { mutableStateOf("") }
    val customers = store.db.customers.filter { q.isBlank() || it.name.contains(q.trim(), true) || it.phone.contains(q.trim()) }.take(12)

    WideAlertDialog(width = 760,
        onDismissRequest = onClose,
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = {
                val (id, err) = store.chequeReceive(no, cust, bank, amount.toDoubleOrNull() ?: 0.0, due, user, presetInvoice)
                if (err != null) toast(err) else { toast("اتسجل الشيك ${no} تحت التحصيل — الرصيد ماينقصش غير لما يتحصّل"); onDone(id); onClose() }
            }) { Text("سجّل الشيك", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("استلام شيك", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text("الشيك مش كاش: بيتسجل تحت التحصيل، ورصيد العميل ماينقصش غير عند التحصيل.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(8)))
                if (presetCustomer.isBlank()) {
                    BigField(q, { q = it }, "دوّر على العميل", Modifier.fillMaxWidth(), 52)
                    Spacer(Modifier.height(dp(6)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                        customers.take(4).forEach { c ->
                            Chip(c.name, cust == c.id, { cust = c.id }, Modifier.width(dp(150)), stretch = true)
                        }
                    }
                } else {
                    Text("العميل: " + (store.customerById(presetCustomer)?.name ?: ""), color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                Spacer(Modifier.height(dp(8)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    BigField(no, { v -> no = v.take(20) }, "رقم الشيك", Modifier.width(dp(240)), 54)
                    BigField(bank, { v -> bank = v.take(24) }, "البنك", Modifier.width(dp(220)), 54)
                    BigField(amount, { v -> amount = v.filter { ch -> ch.isDigit() || ch == '.' } }, "المبلغ", Modifier.width(dp(170)), 54, keyboardNumbers = true)
                }
                Spacer(Modifier.height(dp(10)))
                Text("تاريخ الاستحقاق (سنة-شهر-يوم)", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(4)))
                BigField(due, { v -> due = v.take(10) }, "الاستحقاق yyyy-mm-dd", Modifier.fillMaxWidth(), 58)
            }
        }
    )
}

@Composable
private fun ChequeCollectDialog(store: Store, user: User, c: Cheque, toast: (String) -> Unit, onClose: () -> Unit) {
    val left = Math.round((c.amount - c.collectedAmount).coerceAtLeast(0.0) * 100.0) / 100.0
    var amount by remember { mutableStateOf(money(left)) }
    var at by remember { mutableStateOf(today()) }
    WideAlertDialog(width = 640,
        onDismissRequest = onClose,
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = {
                val err = store.chequeCollect(c.id, amount.toDoubleOrNull() ?: 0.0, user, at)
                if (err != null) toast(err) else { toast("اتحصّل ${money(amount.toDoubleOrNull() ?: 0.0)} ج.م من شيك ${c.no} — دخل الدرج"); onClose() }
            }) { Text("تحصيل", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("تحصيل شيك ${c.no}", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text("${c.customerName} · المبلغ ${money(c.amount)} · الباقي ${money(left)} · الاستحقاق ${c.dueDate}", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(8)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    BigField(amount, { v -> amount = v.filter { ch -> ch.isDigit() || ch == '.' } }, "المبلغ المحصّل", Modifier.width(dp(220)), 54, keyboardNumbers = true)
                    BigField(at, { v -> at = v.take(10) }, "تاريخ التحصيل yyyy-mm-dd", Modifier.width(dp(200)), 54)
                }
                Spacer(Modifier.height(dp(6)))
                Text("مايتحصلش قبل تاريخ الاستحقاق. التحصيل الجزئي مسموح والباقي يفضل تحت التحصيل.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            }
        }
    )
}

@Composable
private fun ChequeBounceDialog(store: Store, user: User, c: Cheque, toast: (String) -> Unit, onClose: () -> Unit) {
    var why by remember { mutableStateOf("") }
    var fee by remember { mutableStateOf("") }
    WideAlertDialog(width = 640,
        onDismissRequest = onClose,
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = {
                val err = store.chequeBounce(c.id, why, fee.toDoubleOrNull() ?: 0.0, user)
                if (err != null) toast(err) else { toast("اتسجل ارتجاع شيك ${c.no} — الرصيد والفلوس رجعوا"); onClose() }
            }) { Text("ارتجاع", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("ارتجاع شيك ${c.no}", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text("هيرجع على رصيد ${c.customerName} والفلوس تخرج من الدرج. السبب إلزامي.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(8)))
                BigField(why, { v -> why = v.take(80) }, "سبب الارتجاع", Modifier.fillMaxWidth(), 54)
                Spacer(Modifier.height(dp(8)))
                BigField(fee, { v -> fee = v.filter { ch -> ch.isDigit() || ch == '.' } }, "رسوم الارتجاع على العميل (اختياري)", Modifier.width(dp(280)), 54, keyboardNumbers = true)
            }
        }
    )
}

@Composable
private fun ChequeReplaceDialog(store: Store, user: User, c: Cheque, toast: (String) -> Unit, onClose: () -> Unit) {
    var no by remember { mutableStateOf("") }
    var due by remember { mutableStateOf("") }
    WideAlertDialog(width = 620,
        onDismissRequest = onClose,
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = {
                val (_, err) = store.chequeReplace(c.id, no, due, user)
                if (err != null) toast(err) else { toast("اتبدل شيك ${c.no} بالشيك ${no}"); onClose() }
            }) { Text("تبديل", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("شيك بديل عن ${c.no}", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text("الشيك القديم بيتقفل «اتبدل» والجديد بيمسك نفس المبلغ ${money(c.amount)} ج.م.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(8)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    BigField(no, { v -> no = v.take(20) }, "رقم الشيك الجديد", Modifier.width(dp(220)), 54)
                    BigField(due, { v -> due = v.take(10) }, "الاستحقاق الجديد", Modifier.width(dp(200)), 54)
                }
            }
        }
    )
}
