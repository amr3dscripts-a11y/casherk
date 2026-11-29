package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pos.data.*
import java.time.LocalDate

@Composable
fun SaleScreen(store: Store, cart: MutableList<SaleLine>, user: User, toast: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var showPay by remember { mutableStateOf(false) }
    var showReturn by remember { mutableStateOf(false) }
    var showHeld by remember { mutableStateOf(false) }
    val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { try { searchFocus.requestFocus() } catch (_: Throwable) {} }

    val items = store.liveItems
    val results = remember(query, items) { searchItems(items, query, 10) }
    val quick = remember(items) { items.sortedByDescending { it.soldCount }.take(8) }
    val held = store.dayInvoices().filter { it.status == "held" }
    val total = cart.sumOf { it.total }

    fun stockOf(id: String): Int = store.db.items.firstOrNull { it.id == id }?.qty ?: 0

    /** بيرجع true لو الكمية المطلوبة متاحة، وغير كده بيقول المتاح كام */
    fun canTake(id: String, name: String, want: Int): Boolean {
        val have = stockOf(id)
        if (want <= have) return true
        toast(if (have <= 0) "«$name» خلص من المخزون" else "المتاح من «$name» $have بس")
        return false
    }

    fun add(item: Item) {
        val i = cart.indexOfFirst { it.itemId == item.id }
        if (i >= 0) {
            val l = cart[i]
            if (!canTake(item.id, item.name, l.qty + 1)) return
            cart[i] = l.copy(qty = l.qty + 1)
        } else {
            if (!canTake(item.id, item.name, 1)) return
            cart.add(SaleLine(item.id, item.name, item.salePrice, 1))
        }
    }

    Column(Modifier.fillMaxSize().padding(dp(26))) {
        ScreenHeader("البيع", dateAr()) {
            if (held.isNotEmpty()) {
                Box(
                    Modifier.padding(end = dp(10)).clip(RoundedCornerShape(dp(12))).background(Pal.amberSoft)
                        .clickable { showHeld = true }.padding(horizontal = dp(16), vertical = dp(11))
                ) {
                    Text("فواتير معلقة (${held.size})", color = Pal.amber, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
            }
            val low = items.count { it.low }
            if (low > 0) {
                Pill("$low صنف قرب يخلص", Pal.red, Pal.redSoft)
            }
        }
        Spacer(Modifier.height(dp(20)))

        Row(Modifier.weight(1f)) {
            // الفاتورة (يمين)
            CardBox(Modifier.width(dp(420)).fillMaxHeight()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("الفاتورة", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.weight(1f))
                    Text("${cart.sumOf { it.qty }} صنف", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                }
                Spacer(Modifier.height(dp(12)))
                HLine()
                if (cart.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("اضغط على صنف يتحط في الفاتورة", color = Pal.ink2, fontSize = fs(18), fontFamily = Body, textAlign = TextAlign.Center)
                    }
                } else {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                        items(cart.toList(), key = { it.itemId }) { line ->
                            Row(Modifier.fillMaxWidth().padding(vertical = dp(12)), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(line.name, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                                    Text("الكمية ${line.qty} · ${money(line.price)} ج.م", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                                    StepBtn("+") {
                                        val i = cart.indexOfFirst { it.itemId == line.itemId }
                                        if (i >= 0 && canTake(cart[i].itemId, cart[i].name, cart[i].qty + 1)) cart[i] = cart[i].copy(qty = cart[i].qty + 1)
                                    }
                                    Text("${line.qty}", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                                    StepBtn("−") {
                                        val i = cart.indexOfFirst { it.itemId == line.itemId }
                                        if (i >= 0) {
                                            if (cart[i].qty <= 1) cart.removeAt(i) else cart[i] = cart[i].copy(qty = cart[i].qty - 1)
                                        }
                                    }
                                }
                                Spacer(Modifier.width(dp(12)))
                                Text(money(line.total), color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold,
                                    fontFamily = Body, modifier = Modifier.width(dp(80)), textAlign = TextAlign.End)
                            }
                            HLine()
                        }
                    }
                }
                Spacer(Modifier.height(dp(10)))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text("المطلوب", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
                    Spacer(Modifier.weight(1f))
                    Text(money(total), color = Pal.ink, fontSize = fs(38), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.width(dp(6)))
                    Text("ج.م", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
                }
                Spacer(Modifier.height(dp(14)))
                PrimaryBtn("دفع", { if (cart.isNotEmpty()) showPay = true }, Modifier.fillMaxWidth(), height = 70, enabled = cart.isNotEmpty())
                Spacer(Modifier.height(dp(10)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    GhostBtn("تعليق", {
                        if (cart.isNotEmpty()) { store.hold(cart.toList()); cart.clear(); toast("الفاتورة اتحفظت في المعلقة") }
                    }, Modifier.weight(1f), height = 54, enabled = cart.isNotEmpty())
                    GhostBtn("إرجاع صنف", { showReturn = true }, Modifier.weight(1f), height = 54)
                    GhostBtn("مسح", { cart.clear() }, Modifier.weight(1f), height = 54, enabled = cart.isNotEmpty())
                }
            }
            Spacer(Modifier.width(dp(20)))
            // البحث والأصناف (شمال)
            Column(Modifier.weight(1f).fillMaxHeight()) {
                BigField(query, { query = it }, "ابحث بالاسم أو اقرا الباركود", Modifier.fillMaxWidth(), height = 72,
                    onEnter = {
                        val hit = store.findByBarcode(query)
                        if (hit != null) { add(hit); query = ""; toast("اتضاف: ${hit.name}") }
                        else if (query.isNotBlank() && query.trim().all { it.isDigit() } && query.trim().length >= 6) toast("الباركود ده مش مسجل على أي صنف")
                    }, focusRequester = searchFocus)
                Spacer(Modifier.height(dp(16)))
                if (query.isBlank()) {
                    Text("الأكثر مبيعًا", color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(10)))
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                        quick.chunked(3).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                                row.forEach { item ->
                                    QuickTile(item, Modifier.weight(1f)) { add(item) }
                                }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    Spacer(Modifier.height(dp(18)))
                    Text("كل الأصناف", color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(10)))
                    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                        items(items, key = { it.id }) { item ->
                            ResultRow(item) { add(item) }
                        }
                    }
                } else {
                    Text("نتايج البحث", color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(10)))
                    if (results.isEmpty()) {
                        Text(if (items.isEmpty()) "لسه مفيش أصناف. المدير يضيفها من شاشة المخزون." else "مفيش صنف بالاسم ده. تقدر تضيفه من شاشة المخزون.",
                            color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
                    } else {
                        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                            items(results, key = { it.id }) { item ->
                                ResultRow(item) { add(item) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPay) {
        PayDialog(store, total, cart.toList(), user.role == "manager", onDismiss = { showPay = false }, onConfirm = { received, offer, method, commission ->
            val over = cart.firstOrNull { stockOf(it.itemId) < it.qty }
            if (over != null) {
                showPay = false
                toast("المتاح من «${over.name}» ${stockOf(over.itemId).coerceAtLeast(0)} بس، عدّل الكمية")
                return@PayDialog
            }
            val linesNow = cart.toList()
            val discount = store.discountFor(offer, linesNow)
            val finalTotal = total - discount
            val id = store.sell(cart.toList(), seller = user, offer = offer, method = method, paid = received, commission = commission)
            if (!Pay.isCash(method) && commission > 0) store.setCommDefault(method, commission)
            cart.clear()
            showPay = false
            val change = received - finalTotal
            toast(
                when {
                    Pay.isCash(method) && change > 0 -> "تمت الفاتورة #$id — الباقي ${money(change)} ج.م"
                    commission > 0 -> "تمت الفاتورة #$id — ${Pay.label(method)} + عمولة ${money(commission)} ج.م"
                    else -> "تمت الفاتورة #$id — ${Pay.label(method)}"
                }
            )
        })
    }

    if (showReturn) {
        ReturnDialog(store, onDismiss = { showReturn = false }) { msg -> showReturn = false; toast(msg) }
    }

    if (showHeld) {
        AlertDialog(
            onDismissRequest = { showHeld = false },
            containerColor = Pal.white,
            titleContentColor = Pal.ink,
            textContentColor = Pal.ink,
            confirmButton = { TextButton(onClick = { showHeld = false }) { Text("قفل", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("فواتير معلقة", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(460)).verticalScroll(rememberScrollState())) {
                    if (held.isEmpty()) Text("مفيش فواتير معلقة", fontSize = fs(18), fontFamily = Body)
                    held.forEach { inv ->
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(8)), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("فاتورة #${inv.id} — ${money(inv.total)} ج.م", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text("${fmtTime(inv.ts)} — ${inv.lines.size} صنف", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                            }
                            TextButton(onClick = {
                                cart.clear(); cart.addAll(inv.lines); store.dropHeld(inv.id); showHeld = false
                            }) { Text("استكمال", fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body) }
                        }
                        HLine()
                    }
                }
            }
        )
    }
}

private fun scopeBadge(o: Offer): String = when (o.scope) {
    "items" -> "${o.itemIds.size} صنف"
    "groups" -> "مجموعات"
    else -> ""
}

@Composable
private fun StepBtn(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(dp(34)).clip(RoundedCornerShape(dp(8))).background(Pal.sand).clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
    }
}

@Composable
private fun QuickTile(item: Item, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .height(dp(96))
            .clip(RoundedCornerShape(dp(14)))
            .background(Pal.white)
            .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(14)))
            .clickable { onClick() }
            .padding(horizontal = dp(14), vertical = dp(12)),
        verticalArrangement = Arrangement.Center
    ) {
        Text(item.name, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 2)
        Spacer(Modifier.height(dp(4)))
        Text("${money(item.salePrice)} ج.م", color = Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
    }
}

@Composable
private fun ResultRow(item: Item, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = dp(8))
            .clip(RoundedCornerShape(dp(12)))
            .background(Pal.white)
            .border(androidx.compose.foundation.BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12)))
            .clickable { onClick() }
            .padding(horizontal = dp(16), vertical = dp(13)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(item.name, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
            Text("${item.group} · ${item.code}", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
        }
        if (item.low) {
            Pill("باقي ${item.qty}", Pal.red, Pal.redSoft)
            Spacer(Modifier.width(dp(12)))
        }
        Text("${money(item.salePrice)} ج.م", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
    }
}

@Composable
private fun PayDialog(store: Store, total: Double, lines: List<SaleLine>, isManager: Boolean, onDismiss: () -> Unit,
                      onConfirm: (Double, Offer?, String, Double) -> Unit) {
    var receivedRaw by remember { mutableStateOf<String?>(null) }
    var commRaw by remember { mutableStateOf<String?>(null) }
    val methods = store.enabledMethods()
    var method by remember { mutableStateOf(methods.first()) }
    // العروض بتتطبق تلقائي: أحسن خصم للعميل من العروض المنطبقة على اللي في الفاتورة
    val matched = store.matchingOffers(lines)
    var removed by remember { mutableStateOf(false) }
    val offer = if (removed) null else matched.firstOrNull()
    val discount = store.discountFor(offer, lines)
    val finalTotal = total - discount
    val belowCost = store.offerBelowCost(offer, lines)
    val eligible = if (offer != null) store.eligibleTotal(offer, lines) else 0.0
    val cash = Pay.isCash(method)
    val defaultReceived = if (finalTotal % 1.0 == 0.0) finalTotal.toInt().toString() else finalTotal.toString()
    val received = receivedRaw ?: defaultReceived
    val lastComm = store.commDefault(method)
    val commDefault = if (lastComm > 0) (if (lastComm % 1.0 == 0.0) lastComm.toInt().toString() else lastComm.toString()) else ""
    val commText = commRaw ?: commDefault
    val commission = if (cash) 0.0 else Math.round((commText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0) * 100.0) / 100.0
    LaunchedEffect(offer?.id) { receivedRaw = null }
    LaunchedEffect(method) { commRaw = null }
    val r = if (cash) (received.toDoubleOrNull() ?: 0.0) else finalTotal
    val change = r - finalTotal
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Pal.white,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = { onConfirm(r, offer, method, commission) }) {
                Text("تم البيع", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("دفع", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(460))) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text("الإجمالي", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    Spacer(Modifier.weight(1f))
                    Text("${money(total)} ج.م", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                }
                Spacer(Modifier.height(dp(14)))
                Text("طريقة الدفع", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                methods.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        row.forEach { m ->
                            Chip(Pay.label(m), method == m, { method = m }, Modifier.weight(1f))
                        }
                        repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Spacer(Modifier.height(dp(8)))
                }
                Spacer(Modifier.height(dp(4)))
                if (matched.isNotEmpty()) {
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12)))
                            .background(if (removed) Pal.sand else Pal.tealSoft)
                            .padding(horizontal = dp(14), vertical = dp(12))
                    ) {
                        Column {
                            if (offer != null) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text((if (isManager) "عرض متطبّق: ${offer.name}" else "خصم من المدير: ${offer.name}"), color = Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                                    Text("− ${money(discount)} ج.م", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head, color = Pal.tealDeep)
                                }
                                if (isManager && matched.size > 1) {
                                    Text("فيه عروض تانية منطبقة، اتطبق الأكبر خصم للعميل", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                                }
                                if (isManager && belowCost) {
                                    Text("تحذير: الخصم ده هيخلي الفاتورة تحت تكلفة الشراء", color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                                }
                            } else {
                                Text("الخصم اتشال من الفاتورة دي (المدير)", color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                            }
                            if (isManager) {
                                Spacer(Modifier.height(dp(6)))
                                Text(if (removed) "رجّع الخصم" else "شيل الخصم", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body,
                                    modifier = Modifier.clickable { removed = !removed })
                            }
                        }
                    }
                }
                Spacer(Modifier.height(dp(12)))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text("المطلوب", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    Spacer(Modifier.weight(1f))
                    Text("${money(finalTotal)} ج.م", fontSize = fs(30), fontWeight = FontWeight.Bold, fontFamily = Head)
                }
                if (cash) {
                    Spacer(Modifier.height(dp(12)))
                    Text("المستلم من العميل", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    BigField(received, { receivedRaw = it.filter { c -> c.isDigit() || c == '.' } }, "0", Modifier.fillMaxWidth(), height = 62, keyboardNumbers = true)
                    Spacer(Modifier.height(dp(14)))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                        Text("الباقي", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                        Spacer(Modifier.weight(1f))
                        Text("${money(if (change > 0) change else 0.0)} ج.م", fontSize = fs(26), fontWeight = FontWeight.Bold,
                            fontFamily = Head, color = if (change > 0) Pal.tealDeep else Pal.ink)
                    }
                } else {
                    Spacer(Modifier.height(dp(12)))
                    Text("عمولة التحويل (لو العميل دفعها)", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    BigField(commText, { commRaw = it.filter { c -> c.isDigit() || c == '.' } }, "0 (من غير عمولة)",
                        Modifier.fillMaxWidth(), height = 62, keyboardNumbers = true)
                    if (commission > 0) {
                        Spacer(Modifier.height(dp(10)))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                            Text("العميل هيدفع", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                            Spacer(Modifier.weight(1f))
                            Text("${money(finalTotal + commission)} ج.م", fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head)
                        }
                        Spacer(Modifier.height(dp(4)))
                        Text("الفاتورة ${money(finalTotal)} ج.م + عمولة ${money(commission)} ج.م",
                            color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    }
                    Spacer(Modifier.height(dp(14)))
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.tealSoft)
                            .padding(horizontal = dp(14), vertical = dp(12))
                    ) {
                        Text(
                            "العمولة بتتسجل لوحدها في سجل العمليات، ومش بتتحسب في المبيعات." +
                                " الفاتورة بتتسجل ${Pay.label(method)} ومفيش باقي.",
                            color = Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun ReturnDialog(store: Store, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    val todays = store.salesOf()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Pal.white,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = { TextButton(onClick = onDismiss) { Text("قفل", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("إرجاع فاتورة", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(480)).verticalScroll(rememberScrollState())) {
                if (todays.isEmpty()) {
                    Text("مفيش فواتير النهاردة", fontSize = fs(18), fontFamily = Body)
                } else {
                    todays.reversed().forEach { inv ->
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(8)), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("فاتورة #${inv.id} — ${money(inv.total)} ج.م", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text(fmtTime(inv.ts) + " — " + inv.lines.joinToString("، ") { it.name }, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                            }
                            TextButton(onClick = {
                                store.returnInvoice(inv.id)
                                onDone("تم إرجاع الفاتورة #${inv.id} ورجعت الكميات للمخزون")
                            }) { Text("إرجاع", fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) }
                        }
                        HLine()
                    }
                }
            }
        }
    )
}
