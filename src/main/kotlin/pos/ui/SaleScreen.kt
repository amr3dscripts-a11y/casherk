package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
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
    // خانة الباركود/البحث تفضل متركّزة طول ما مفيش نافذة مفتوحة، فالسكانر يكتب فيها على طول بعد أي زرار
    val dialogOpen = showPay || showReturn || showHeld
    LaunchedEffect(dialogOpen) {
        while (!dialogOpen) {
            try { searchFocus.requestFocus() } catch (_: Throwable) {}
            kotlinx.coroutines.delay(400)
        }
    }
    var tab by remember { mutableStateOf("") }

    val items = store.liveItems
    val results = remember(query, items) { searchItems(items, query, 10) }
    val quick = remember(items) { items.sortedByDescending { it.soldCount }.take(8) }
    val held = store.heldInvoices()
    val total = cart.sumOf { it.total }

    fun stockOf(id: String): Int = store.available(id)
    fun inCart(id: String): Int = cart.filter { it.itemId == id }.sumOf { it.pieces }
    fun itemOf(id: String): Item? = store.db.items.firstOrNull { it.id == id }
    fun unitName(item: Item?, unit: Int) = if (item != null && item.hasPack && unit > 1) "علبة" else "قطعة"

    /** بيرجع true لو القطع المطلوبة متاحة (الفاتورة كلها لنفس الصنف، علب وقطع)، وغير كده بيقول المتاح كام */
    fun canTake(id: String, name: String, wantPieces: Int): Boolean {
        val have = stockOf(id)
        if (wantPieces <= have) return true
        val it = itemOf(id)
        val res = store.reserved(id)
        val tail = if (res > 0) " (فيه ${it?.stockText(res) ?: res} محجوز في فواتير معلقة)" else ""
        toast((if (have <= 0) "«$name» خلص من المخزون" else "المتاح من «$name» ${it?.stockText(have) ?: have} بس") + tail)
        return false
    }

    fun add(item: Item, unit: Int = 1) {
        val u = if (item.hasPack && unit > 1) item.perPack else 1
        val i = cart.indexOfFirst { it.itemId == item.id && it.unit == u }
        if (!canTake(item.id, item.name, inCart(item.id) + u)) return
        if (i >= 0) cart[i] = cart[i].copy(qty = cart[i].qty + 1)
        else cart.add(SaleLine(item.id, item.name, if (u > 1) item.packSale else item.salePrice, 1, u))
    }

    fun toPacks(itemId: String) {
        val item = itemOf(itemId) ?: return
        val pi = cart.indexOfFirst { it.itemId == itemId && it.unit == 1 }
        if (pi < 0) return
        val packs = cart[pi].qty / item.perPack
        if (packs <= 0) return
        val left = cart[pi].qty - packs * item.perPack
        if (left == 0) cart.removeAt(pi) else cart[pi] = cart[pi].copy(qty = left)
        val ki = cart.indexOfFirst { it.itemId == itemId && it.unit == item.perPack }
        if (ki >= 0) cart[ki] = cart[ki].copy(qty = cart[ki].qty + packs)
        else cart.add(SaleLine(item.id, item.name, item.packSale, packs, item.perPack))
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
                        items(cart.toList(), key = { it.itemId + "|" + it.unit }) { line ->
                            Row(Modifier.fillMaxWidth().padding(vertical = dp(12)), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(line.name + (if (line.isPack) " (علبة)" else if (itemOf(line.itemId)?.hasPack == true) " (قطعة)" else ""), color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                                    Text("الكمية ${line.qty} · ${money(line.price)} ج.م", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                                    StepBtn("+") {
                                        val i = cart.indexOfFirst { it.itemId == line.itemId && it.unit == line.unit }
                                        if (i >= 0 && canTake(cart[i].itemId, cart[i].name, inCart(line.itemId) + line.unit)) cart[i] = cart[i].copy(qty = cart[i].qty + 1)
                                    }
                                    Text("${line.qty}", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                                    StepBtn("−") {
                                        val i = cart.indexOfFirst { it.itemId == line.itemId && it.unit == line.unit }
                                        if (i >= 0) {
                                            if (cart[i].qty <= 1) cart.removeAt(i) else cart[i] = cart[i].copy(qty = cart[i].qty - 1)
                                        }
                                    }
                                }
                                Spacer(Modifier.width(dp(12)))
                                Text(money(line.total), color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold,
                                    fontFamily = Body, modifier = Modifier.width(dp(80)), textAlign = TextAlign.End)
                            }
                            val it0 = itemOf(line.itemId)
                            if (!line.isPack && it0 != null && it0.hasPack && line.qty >= it0.perPack) {
                                val packs = line.qty / it0.perPack
                                Box(
                                    Modifier.padding(bottom = dp(10)).clip(RoundedCornerShape(dp(10))).background(Pal.amberSoft)
                                        .clickable { toPacks(line.itemId) }.padding(horizontal = dp(14), vertical = dp(9))
                                ) { Text("اعتبرها علبة؟ ${money(it0.packSale * packs)}", color = Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body) }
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
                    if (user.role == "manager" || user.canCustReturn) GhostBtn("إرجاع صنف", { showReturn = true }, Modifier.weight(1f), height = 54)
                    GhostBtn("مسح", { cart.clear() }, Modifier.weight(1f), height = 54, enabled = cart.isNotEmpty())
                }
            }
            Spacer(Modifier.width(dp(20)))
            // البحث والأصناف (شمال)
            Column(Modifier.weight(1f).fillMaxHeight()) {
                BigField(query, { query = it }, "ابحث بالاسم أو اقرا الباركود", Modifier.fillMaxWidth(), height = 72,
                    onEnter = {
                        val hit = store.findByBarcode(query)
                        if (hit != null) { add(hit, 2); query = ""; toast("اتضاف: ${hit.name}" + (if (hit.hasPack) " (علبة)" else "")) }
                        else if (query.isNotBlank() && query.trim().all { it.isDigit() } && query.trim().length >= 6) toast("الباركود ده مش مسجل على أي صنف")
                    }, focusRequester = searchFocus)
                Spacer(Modifier.height(dp(16)))
                if (query.isBlank()) {
                    val groupsShown = store.allGroups.filter { g -> items.any { it.group == g } }
                    if (groupsShown.size > 1) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            Chip("الأكثر مبيعًا", tab == "", { tab = "" })
                            groupsShown.forEach { g -> Chip(g, tab == g, { tab = g }) }
                        }
                    } else Text("الأكثر مبيعًا", color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(10)))
                    val grid = if (tab.isEmpty()) quick else items.filter { it.group == tab }.sortedByDescending { it.soldCount }.take(12)
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                        grid.chunked(3).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                                row.forEach { item ->
                                    QuickTile(item, Modifier.weight(1f)) { u -> add(item, u) }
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
                            ResultRow(item) { u -> add(item, u) }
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
                                ResultRow(item) { u -> add(item, u) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPay) {
        PayDialog(store, total, cart.toList(), user.role == "manager", onDismiss = { showPay = false }, onConfirm = { received, offer, method, commission, customerId, overrideBy ->
            val over = cart.firstOrNull { stockOf(it.itemId) < inCart(it.itemId) }
            if (over != null) {
                showPay = false
                toast("المتاح من «${over.name}» ${(itemOf(over.itemId)?.stockText(stockOf(over.itemId).coerceAtLeast(0))) ?: ""} بس، عدّل الكمية")
                return@PayDialog
            }
            val linesNow = cart.toList()
            val discount = store.discountFor(offer, linesNow)
            val finalTotal = total - discount
            val id = store.sell(cart.toList(), seller = user, offer = offer, method = method, paid = received, commission = commission, customerId = customerId, overrideBy = overrideBy)
            if (!Pay.isCash(method) && commission > 0) store.setCommDefault(method, commission)
            cart.clear()
            showPay = false
            val change = received - finalTotal
            toast(
                when {
                    Pay.isCash(method) && change > 0 -> "تمت الفاتورة #$id — الباقي ${money(change)} ج.م"
                    method == Pay.CREDIT -> "تمت الفاتورة #$id — آجل على ${store.customerById(customerId)?.name ?: ""}"
                    commission > 0 -> "تمت الفاتورة #$id — ${Pay.label(method)} + عمولة ${money(commission)} ج.م"
                    else -> "تمت الفاتورة #$id — ${Pay.label(method)}"
                }
            )
        })
    }

    if (showReturn) {
        ReturnDialog(store, user, onDismiss = { showReturn = false }) { msg -> showReturn = false; toast(msg) }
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
                                if (cart.isNotEmpty()) { toast("خلّص الفاتورة الحالية أو علّقها الأول"); return@TextButton }
                                cart.addAll(inv.lines); store.dropHeld(inv.id); showHeld = false
                            }) { Text("استكمال", fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body) }
                            TextButton(onClick = { store.dropHeld(inv.id); toast("اتلغت الفاتورة المعلقة والقطع رجعت متاحة") }) {
                                Text("إلغاء", fontSize = fs(17), fontFamily = Body, color = Pal.red)
                            }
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
private fun QuickTile(item: Item, modifier: Modifier = Modifier, onClick: (Int) -> Unit) {
    Column(
        modifier
            .height(dp(96))
            .clip(RoundedCornerShape(dp(14)))
            .background(Pal.white)
            .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(14)))
            .clickable(enabled = !item.hasPack) { onClick(1) }
            .padding(horizontal = dp(14), vertical = dp(12)),
        verticalArrangement = Arrangement.Center
    ) {
        Text(item.name, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
        Spacer(Modifier.height(dp(4)))
        if (item.hasPack) PackBtns(item, onClick)
        else Text("${money(item.salePrice)} ج.م", color = Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
    }
}

@Composable
private fun ResultRow(item: Item, onClick: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = dp(8))
            .clip(RoundedCornerShape(dp(12)))
            .background(Pal.white)
            .border(androidx.compose.foundation.BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12)))
            .clickable(enabled = !item.hasPack) { onClick(1) }
            .padding(horizontal = dp(16), vertical = dp(13)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(item.name, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
            Text("${item.group} · ${item.code}", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
        }
        if (item.low) {
            Pill("باقي ${item.stockText(item.qty)}", Pal.red, Pal.redSoft)
            Spacer(Modifier.width(dp(12)))
        }
        if (item.hasPack) PackBtns(item, onClick)
        else Text("${money(item.salePrice)} ج.م", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
    }
}

@Composable
private fun PayDialog(store: Store, total: Double, lines: List<SaleLine>, isManager: Boolean, onDismiss: () -> Unit,
                      onConfirm: (Double, Offer?, String, Double, String, String) -> Unit) {
    var customerId by remember { mutableStateOf("") }
    var mgrCode by remember { mutableStateOf("") }
    val mgrOk = store.managerByPin(mgrCode)
    var custQ by remember { mutableStateOf("") }
    var newCust by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newPhone by remember { mutableStateOf("") }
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
    val credit = method == Pay.CREDIT
    val defaultReceived = if (finalTotal % 1.0 == 0.0) finalTotal.toInt().toString() else finalTotal.toString()
    val received = receivedRaw ?: defaultReceived
    val lastComm = store.commDefault(method)
    val commDefault = if (lastComm > 0) (if (lastComm % 1.0 == 0.0) lastComm.toInt().toString() else lastComm.toString()) else ""
    val commText = commRaw ?: commDefault
    val commission = if (cash || credit) 0.0 else Math.round((commText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0) * 100.0) / 100.0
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
            val blocked = credit && (customerId.isBlank() || (!isManager && store.overLimit(customerId, finalTotal) && mgrOk == null))
            TextButton(enabled = !blocked, onClick = { onConfirm(r, offer, method, commission, customerId, if (credit && !isManager && store.overLimit(customerId, finalTotal)) mgrOk?.name ?: "" else "") }) {
                Text("تم البيع", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = if (blocked) Pal.ink2 else Pal.tealDeep)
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
                (methods + Pay.CREDIT).chunked(2).forEach { row ->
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
                } else if (credit) {
                    Spacer(Modifier.height(dp(12)))
                    Text("العميل", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    BigField(custQ, { custQ = it }, "ابحث بالاسم أو التليفون…", Modifier.fillMaxWidth(), height = 54)
                    Spacer(Modifier.height(dp(8)))
                    val shown = store.db.customers.filter { custQ.isBlank() || it.name.contains(custQ.trim()) || it.phone.contains(custQ.trim()) }.take(6)
                    shown.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            row.forEach { c ->
                                Chip(c.name, customerId == c.id, { customerId = c.id }, Modifier.weight(1f),
                                    badge = if (isManager) money(store.balanceOf(c.id)) else "")
                            }
                            repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                        Spacer(Modifier.height(dp(8)))
                    }
                    if (store.db.customers.isEmpty()) {
                        Text(if (isManager) "مفيش عملاء لسه. ضيف أول عميل." else "مفيش عملاء آجل. اطلب من المدير يضيف العميل.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    }
                    if (isManager) {
                        if (!newCust) GhostBtn("+ عميل جديد", { newCust = true }, Modifier.fillMaxWidth(), height = 48)
                        else Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                            BigField(newName, { newName = it }, "اسم العميل", Modifier.fillMaxWidth(), height = 52)
                            BigField(newPhone, { newPhone = it.filter { c -> c.isDigit() || c == '+' } }, "رقم التليفون", Modifier.fillMaxWidth(), height = 52, keyboardNumbers = true)
                            PrimaryBtn("حفظ العميل", {
                                customerId = store.newCustomer(newName, newPhone).id
                                newCust = false; newName = ""; newPhone = ""; custQ = ""
                            }, Modifier.fillMaxWidth(), color = Pal.tealBtn, height = 50, enabled = newName.isNotBlank())
                        }
                    }
                    if (customerId.isNotBlank()) {
                        val bal = store.balanceOf(customerId)
                        val c = store.customerById(customerId)
                        val over = store.overLimit(customerId, finalTotal)
                        Spacer(Modifier.height(dp(10)))
                        if (isManager) Text("عليه دلوقتي ${money(bal)} ج.م، بعد الفاتورة ${money(bal + finalTotal)} ج.م" + (if (c != null && c.limit > 0) " (الحد ${money(c.limit)})" else ""),
                            color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                        val avail = store.creditAvailable(customerId)
                        if (avail != null) Text("المتاح للعميل ${money(avail)} ج.م", color = if (over) Pal.red else Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                        if (over) Text(if (isManager) "تنبيه: العميل هيعدّي حد الآجل بتاعه" else "الفاتورة أكبر من المتاح. محتاجة كود المدير.", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                        if (over && !isManager) {
                            Spacer(Modifier.height(dp(8)))
                            BigField(mgrCode, { mgrCode = it.filter { c -> c.isDigit() }.take(8) }, "كود المدير", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true, password = true)
                            if (mgrOk != null) Text("تمام، المدير ${mgrOk.name} سمح بالفاتورة دي", color = Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                            else if (mgrCode.length >= 4) Text("الكود مش صح", color = Pal.red, fontSize = fs(15), fontFamily = Body)
                        }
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
private fun ReturnDialog(store: Store, user: User, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    val cutoff = java.time.LocalDate.now().minusDays(7).toString()
    val recent = store.db.invoices.filter { it.status == "sale" && it.ts.take(10) >= cutoff && !store.fullyReturned(it) }.sortedByDescending { it.id }
    var sel by remember { mutableStateOf<Invoice?>(null) }
    val qtys = remember { mutableStateMapOf<String, Int>() }
    var method by remember { mutableStateOf("") }
    val inv = sel
    fun key(l: SaleLine) = l.itemId + "|" + l.unit
    val picks = if (inv == null) emptyList() else inv.lines.mapNotNull { l -> (qtys[key(l)] ?: 0).takeIf { it > 0 }?.let { l.copy(qty = it) } }
    val amount = if (inv == null) 0.0 else store.returnValue(inv, picks)
    val split = if (inv == null) (0.0 to 0.0) else store.creditSplit(inv, amount)
    val refund = split.second
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Pal.white,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            if (inv == null) TextButton(onClick = onDismiss) { Text("قفل", fontSize = fs(18), fontFamily = Body) }
            else TextButton(enabled = picks.isNotEmpty() && (refund <= 0 || method.isNotBlank()), onClick = {
                val err = store.returnItems(inv.id, picks, if (refund > 0) method else Pay.CASH, user)
                if (err != null) onDone(err)
                else onDone(if (split.first > 0) "اتسجل المرتجع واتخصم ${money(split.first)} ج.م من اللي على العميل" + (if (refund > 0) " · رجّع له ${money(refund)} ج.م" else "")
                            else "اتسجل المرتجع ${money(amount)} ج.م ورجعت الكميات للمخزون")
            }) { Text("تأكيد المرتجع", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) }
        },
        dismissButton = { if (inv != null) TextButton(onClick = { sel = null; qtys.clear(); method = "" }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
        title = { Text(if (inv == null) "إرجاع من فاتورة" else "مرتجع فاتورة #${inv.id}", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(520)).verticalScroll(rememberScrollState())) {
                if (inv == null) {
                    if (recent.isEmpty()) Text("مفيش فواتير آخر ٧ أيام", fontSize = fs(18), fontFamily = Body)
                    recent.forEach { i ->
                        Row(Modifier.fillMaxWidth().clickable { sel = i }.padding(vertical = dp(8)), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("فاتورة #${i.id} — ${money(i.total)} ج.م · ${Pay.label(i.payMethod)}", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text(fmtTime(i.ts) + " — " + i.lines.joinToString("، ") { it.label }, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                            }
                            Text("اختار", fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red)
                        }
                        HLine()
                    }
                } else {
                    Text("اضبط الكمية اللي اترجعت من كل صنف", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(8)))
                    inv.lines.forEach { l ->
                        val max = store.returnableQty(inv, l)
                        val cur = qtys[key(l)] ?: 0
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(6)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            Column(Modifier.weight(1f)) {
                                Text(l.label, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text("اتباع ${l.qty} · ${money(l.price)} ج.م" + (if (max < l.qty) " · اترجع ${l.qty - max}" else ""), color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                            }
                            if (max > 0) {
                                StepBtn("−") { if (cur > 0) qtys[key(l)] = cur - 1 }
                                Text("$cur", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                                StepBtn("+") { if (cur < max) qtys[key(l)] = cur + 1 }
                            } else Text("اترجع بالكامل", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        }
                        HLine()
                    }
                    Spacer(Modifier.height(dp(8)))
                    GhostBtn("رجّع كل المتبقي", { inv.lines.forEach { l -> qtys[key(l)] = store.returnableQty(inv, l) } }, Modifier.fillMaxWidth(), height = 46)
                    Spacer(Modifier.height(dp(12)))
                    Text("قيمة المرتجع ${money(amount)} ج.م" + (if (inv.discount > 0) " (بعد نصيبه من الخصم)" else ""), fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                    if (inv.payMethod == Pay.CREDIT && amount > 0) {
                        val owed = store.balanceOf(inv.customerId)
                        Spacer(Modifier.height(dp(6)))
                        Text("فاتورة آجل على ${inv.customerName}: عليه دلوقتي ${money(owed)} ج.م. هيتخصم ${money(split.first)} ج.م فيبقى عليه ${money((owed - split.first).coerceAtLeast(0.0))} ج.م",
                            color = Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                        if (refund > 0) Text("المرتجع أكبر من الدين: رجّع للعميل ${money(refund)} ج.م", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                    if (refund > 0) {
                        Spacer(Modifier.height(dp(10)))
                        Text("تم رد المبلغ ${money(refund)} ج.م: كاش من الدرج أم تحويل؟", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Spacer(Modifier.height(dp(6)))
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            Chip("كاش من الدرج", method == Pay.CASH, { method = Pay.CASH })
                            store.enabledMethods().filterNot { Pay.isCash(it) }.forEach { m -> Chip(Pay.label(m), method == m, { method = m }) }
                        }
                    }
                }
            }
        }
    )
}

/** زرارين: قطعة بسعرها وعلبة بسعرها */
@Composable
private fun PackBtns(item: Item, onClick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(dp(6))) {
        Box(Modifier.clip(RoundedCornerShape(dp(10))).background(Pal.sand).clickable { onClick(1) }.padding(horizontal = dp(8), vertical = dp(7))) {
            Text("قطعة ${money(item.salePrice)}", color = Pal.ink, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false)
        }
        Box(Modifier.clip(RoundedCornerShape(dp(10))).background(Pal.tealDeep).clickable { onClick(2) }.padding(horizontal = dp(8), vertical = dp(7))) {
            Text("علبة ${money(item.packSale)}", color = Pal.white, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, softWrap = false)
        }
    }
}
