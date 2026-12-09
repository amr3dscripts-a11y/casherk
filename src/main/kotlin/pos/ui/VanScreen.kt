package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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

/** العربية: مخزن مستقل للمندوب — أوامر التحميل والرجوع، العهد النقدية، والأمانات */
@Composable
fun VanScreen(store: Store, user: User?, toast: (String) -> Unit) {
    var tab by remember { mutableStateOf("orders") }
    var making by remember { mutableStateOf<String?>(null) }
    var settling by remember { mutableStateOf<Consignment?>(null) }
    val orders = store.vanOrders()
    val vanItems = store.liveItems.filter { it.vqty > 0 }.sortedBy { it.name }
    val openConsign = store.consignmentsOpen()

    Column(Modifier.fillMaxSize().padding(horizontal = dp(16), vertical = dp(10))) {
        ScreenHeader("العربية", "بضاعة العربية بالتكلفة " + money(store.vanValue()) + " ج.م · " + vanItems.size + " صنف · " +
            orders.size + " أمر · " + openConsign.size + " أمانة مفتوحة") {
            if (tab == "orders") {
                GhostBtn("أمر تحميل", { making = "load" }, Modifier.width(dp(150)), height = 46)
                Spacer(Modifier.width(dp(8)))
                GhostBtn("أمر رجوع", { making = "return" }, Modifier.width(dp(150)), height = 46)
            } else if (tab == "floats") {
                GhostBtn("تسليم عهدة", { making = "out" }, Modifier.width(dp(150)), height = 46)
                Spacer(Modifier.width(dp(8)))
                GhostBtn("رجوع عهدة", { making = "in" }, Modifier.width(dp(150)), height = 46)
            } else if (tab == "consign") {
                GhostBtn("تسليم أمانة", { making = "consign" }, Modifier.width(dp(150)), height = 46)
            } else {
                GhostBtn("خط سير مندوب", { making = "route" }, Modifier.width(dp(160)), height = 46)
            }
        }
        Spacer(Modifier.height(dp(8)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
            Chip("أوامر التحميل", tab == "orders", { tab = "orders" })
            Chip("العهد النقدية", tab == "floats", { tab = "floats" })
            Chip("الأمانات", tab == "consign", { tab = "consign" })
            Chip("حركة العربية", tab == "moves", { tab = "moves" })
            Chip("خط السير", tab == "routes", { tab = "routes" })
        }
        Spacer(Modifier.height(dp(8)))

        if (tab == "orders") {
            Row(Modifier.fillMaxWidth().padding(horizontal = dp(12)), verticalAlignment = Alignment.CenterVertically) {
                Text("الأمر", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(90)))
                Text("التاريخ", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(150)))
                Text("الحركة", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(220)))
                Text("سطور", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(70)), textAlign = TextAlign.Center)
                Text("القيمة", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(120)), textAlign = TextAlign.End)
                Text("اللي عمله", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(dp(6)))
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (orders.isEmpty()) {
                    Text("مفيش أوامر تحميل ولا رجوع لسه. ابدأ بأمر تحميل من المخزن للعربية.",
                        color = Pal.ink2, fontSize = fs(17), fontFamily = Body, modifier = Modifier.padding(dp(12)))
                }
                orders.forEach { o ->
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = dp(7)).clip(RoundedCornerShape(dp(12)))
                            .background(Pal.white).border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12)))
                            .padding(horizontal = dp(12), vertical = dp(10)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("#" + o.id, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head, modifier = Modifier.width(dp(90)))
                        Text(fmtDate(o.ts.take(10)) + " " + fmtTime(o.ts), color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.width(dp(150)))
                        Text(if (o.kind == "load") "تحميل: " + store.placeName(o.from) + " ← العربية" else "رجوع: العربية ← " + store.placeName(o.to),
                            color = Pal.ink, fontSize = fs(16), fontFamily = Body, modifier = Modifier.width(dp(220)))
                        Text(o.lines.size.toString(), color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.width(dp(70)), textAlign = TextAlign.Center)
                        Text(money(store.vanOrderValue(o)) + " ج.م", color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Head, modifier = Modifier.width(dp(120)), textAlign = TextAlign.End)
                        Text(o.byName.ifBlank { "—" } + (if (o.note.isNotBlank()) " · " + o.note else ""), color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f))
                    }
                }
            }
        } else if (tab == "floats") {
            val reps = (store.db.repFloats.map { it.rep } + store.db.deliveries.map { it.repName }).filter { it.isNotBlank() }.distinct().sorted()
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (reps.isEmpty()) {
                    Text("مفيش عهد لسه. سلّم عهدة لمندوب وابقى تابع رصيدها هنا.",
                        color = Pal.ink2, fontSize = fs(17), fontFamily = Body, modifier = Modifier.padding(dp(12)))
                }
                reps.forEach { r ->
                    val bal = store.repFloatBalance(r)
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = dp(7)).clip(RoundedCornerShape(dp(12)))
                            .background(Pal.white).border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12)))
                            .padding(horizontal = dp(12), vertical = dp(10)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(r, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                        Text("العهدة معاه: " + money(bal) + " ج.م", color = if (bal > 0) Pal.ink else Pal.ink2, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head, modifier = Modifier.width(dp(240)), textAlign = TextAlign.End)
                    }
                }
                Spacer(Modifier.height(dp(10)))
                Text("آخر الحركات", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(6)))
                store.repFloats().take(30).forEach { f ->
                    Text((if (f.kind == "out") "تسليم " else "رجوع ") + money(f.amount) + " ج.م · " + f.rep + " · " + fmtDate(f.ts.take(10)) + " " + fmtTime(f.ts) + " · " + f.byName + (if (f.note.isNotBlank()) " · " + f.note else ""),
                        color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.padding(vertical = dp(2)))
                }
            }
        } else if (tab == "moves") {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                val mv = store.vanMoves()
                if (mv.isEmpty()) Text("مفيش حركة للعربية لسه. أول أمر تحميل هيظهر هنا.",
                    color = Pal.ink2, fontSize = fs(17), fontFamily = Body, modifier = Modifier.padding(dp(12)))
                mv.take(200).forEach { m ->
                    val it0 = store.liveItems.firstOrNull { it.id == m.itemId }
                    Row(Modifier.fillMaxWidth().padding(bottom = dp(6)).clip(RoundedCornerShape(dp(10)))
                            .background(Pal.white).border(BorderStroke(dp(1f), Pal.hair), RoundedCornerShape(dp(10)))
                            .padding(horizontal = dp(12), vertical = dp(8)),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.itemName + " · " + (it0?.stockText(m.qty) ?: m.qty.toString()), color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text(store.placeName(m.from) + " ← " + store.placeName(m.to) + " · " + fmtDate(m.ts.take(10)) + " " + fmtTime(m.ts) + " · " + m.byName.ifBlank { "—" },
                                color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        }
                    }
                }
            }
        } else if (tab == "routes") {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                Text("النهاردة " + store.todayDayName() + " — بيغطي: " +
                    store.routesToday().joinToString("، ") { it.delegate + (if (it.areas.isNotEmpty()) " (" + it.areas.joinToString("، ") + ")" else "") }.ifBlank { "محدش" },
                    color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.padding(bottom = dp(10)))
                if (store.delegateRoutes().isEmpty()) Text("مفيش خطوط سير لسه. حدد لكل مندوب أيام مروره ومناطقه.",
                    color = Pal.ink2, fontSize = fs(17), fontFamily = Body, modifier = Modifier.padding(dp(12)))
                store.delegateRoutes().forEach { r ->
                    Row(Modifier.fillMaxWidth().padding(bottom = dp(7)).clip(RoundedCornerShape(dp(12)))
                            .background(Pal.white).border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12)))
                            .padding(horizontal = dp(12), vertical = dp(10)),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.delegate, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text("أيام: " + r.days.joinToString("، ") + (if (r.areas.isNotEmpty()) " · مناطق: " + r.areas.joinToString("، ") else "") +
                                (if (r.note.isNotBlank()) " · " + r.note else ""), color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        }
                        if (store.todayDayName() in r.days) Pill("النهاردة", Pal.tealDeep, Pal.sand)
                    }
                }
            }
        } else {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (store.consignments().isEmpty()) {
                    Text("مفيش أمانات لسه. سلّم بضاعة لمندوب أو فني، وارجع سوّيها بكاش وباللي رجع.",
                        color = Pal.ink2, fontSize = fs(17), fontFamily = Body, modifier = Modifier.padding(dp(12)))
                }
                store.consignments().forEach { c ->
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = dp(7)).clip(RoundedCornerShape(dp(12)))
                            .background(Pal.white).border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12)))
                            .padding(horizontal = dp(12), vertical = dp(10)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("#" + c.id + " · " + c.holder, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                            val settledTxt = if (c.settled) " · اتسوّت " + fmtDate(c.settledAt.take(10)) + " بكاش " + money(c.cash) else " · لسه مفتوحة"
                            Text(fmtDate(c.ts.take(10)) + " " + fmtTime(c.ts) + " · " + c.lines.size + " صنف · قيمة " + money(store.consignmentValue(c)) + " ج.م بالتكلفة" + settledTxt,
                                color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        }
                        if (!c.settled) GhostBtn("تسوية", { settling = c }, Modifier.width(dp(110)), height = 40)
                    }
                }
            }
        }
    }
    making?.let { k ->
        when (k) {
            "load", "return" -> VanOrderDialog(store, user, k, onClose = { making = null }, toast = toast)
            "consign" -> ConsignDialog(store, user, onClose = { making = null }, toast = toast)
            "route" -> RouteDialog(store, user, onClose = { making = null }, toast = toast)
            else -> FloatDialog(store, user, k, onClose = { making = null }, toast = toast)
        }
    }
    settling?.let { c -> SettleConsignDialog(store, user, c, onClose = { settling = null }, toast = toast) }
}

/** إنشاء أمر تحميل أو رجوع: بحث بالاسم أو الكود، وتحط الكميات، وبعدين ترحيل */
@Composable
private fun VanOrderDialog(store: Store, user: User?, kind: String, onClose: () -> Unit, toast: (String) -> Unit) {
    var from by remember { mutableStateOf(if (kind == "load") "wh" else "van") }
    var to by remember { mutableStateOf(if (kind == "load") "van" else "shop") }
    var q by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<List<Store.VanLineReq>>(emptyList()) }
    val results = if (q.isBlank()) emptyList() else store.liveItems
        .filter { it.name.contains(q.trim(), true) || it.code.contains(q.trim(), true) || it.barcode == q.trim() }
        .take(10)
    fun qtyOf(id: String): Int = picked.firstOrNull { it.itemId == id }?.qty ?: 0
    fun add(it0: Item, n: Int) {
        val have = store.qtyAt(it0, from) - qtyOf(it0.id)
        if (n <= 0 || have <= 0) return
        val cur = picked.firstOrNull { it.itemId == it0.id }
        picked = if (cur == null) picked + Store.VanLineReq(it0.id, n)
        else picked.map { if (it.itemId == it0.id) it.copy(qty = it.qty + n) else it }
    }
    WideAlertDialog(width = 900,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "ترحيل الأمر", onClick = {
                val (err, id) = store.postVanOrder(kind, from, to, picked, user, "")
                if (err != null) { toast(err); return@TextButton }
                toast("اترحّل الأمر #" + (id ?: 0) + " — " + picked.size + " سطر")
                onClose()
            }) { Text("ترحيل الأمر", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text(if (kind == "load") "أمر تحميل للعربية" else "أمر رجوع من العربية", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Row(Modifier.width(dp(840)), horizontalArrangement = Arrangement.spacedBy(dp(14))) {
                Column(Modifier.weight(1f)) {
                    Text("من", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(4)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        listOf("shop", "wh", "van").filter { it != to }.forEach { pl -> Chip(store.placeName(pl), from == pl, { from = pl }) }
                    }
                    Spacer(Modifier.height(dp(10)))
                    Text("إلى", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(4)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        listOf("shop", "wh", "van").filter { it != from }.forEach { pl -> Chip(store.placeName(pl), to == pl, { to = pl }) }
                    }
                    Spacer(Modifier.height(dp(12)))
                    BigField(q, { q = it.take(30) }, "دوّر بالاسم أو الكود", Modifier.fillMaxWidth(), height = 54)
                    Spacer(Modifier.height(dp(8)))
                    Column(Modifier.fillMaxWidth().heightIn(max = dp(260)).verticalScroll(rememberScrollState())) {
                        results.forEach { it0 ->
                            Row(Modifier.fillMaxWidth().padding(vertical = dp(3)), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(it0.name, color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                                    Text(store.placeName(from) + ": " + it0.stockText(store.qtyAt(it0, from)) + " · العربية: " + it0.stockText(it0.vqty),
                                        color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                                }
                                GhostBtn("+1", { add(it0, 1) }, Modifier.width(dp(56)), height = 38)
                                Spacer(Modifier.width(dp(6)))
                                GhostBtn("+10", { add(it0, 10) }, Modifier.width(dp(64)), height = 38)
                            }
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text("سطور الأمر (" + picked.size + ")", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.height(dp(6)))
                    Column(Modifier.fillMaxWidth().heightIn(max = dp(360)).verticalScroll(rememberScrollState())) {
                        picked.forEach { p ->
                            val it0 = store.liveItems.firstOrNull { it.id == p.itemId }
                            Row(Modifier.fillMaxWidth().padding(vertical = dp(4)), verticalAlignment = Alignment.CenterVertically) {
                                Text(it0?.name ?: p.itemId, color = Pal.ink, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(1f))
                                Text(it0?.stockText(p.qty) ?: p.qty.toString(), color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(110)), textAlign = TextAlign.End)
                                GhostBtn("حذف", { picked = picked.filter { it.itemId != p.itemId } }, Modifier.width(dp(70)), height = 34)
                            }
                        }
                    }
                }
            }
        }
    )
}

/** تسليم أمانة لمندوب أو فني */
@Composable
private fun ConsignDialog(store: Store, user: User?, onClose: () -> Unit, toast: (String) -> Unit) {
    var holder by remember { mutableStateOf("") }
    var from by remember { mutableStateOf("shop") }
    var q by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<List<Store.ConsignReq>>(emptyList()) }
    val results = if (q.isBlank()) emptyList() else store.liveItems
        .filter { it.name.contains(q.trim(), true) || it.code.contains(q.trim(), true) || it.barcode == q.trim() }
        .take(10)
    fun add(it0: Item, n: Int) {
        val already = picked.firstOrNull { it.itemId == it0.id }?.qty ?: 0
        if (store.qtyAt(it0, from) - already < n || n <= 0) return
        picked = if (already == 0) picked + Store.ConsignReq(it0.id, n)
        else picked.map { if (it.itemId == it0.id) it.copy(qty = it.qty + n) else it }
    }
    WideAlertDialog(width = 900,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "تسليم الأمانة", onClick = {
                val (err, id) = store.giveConsignment(holder, picked, user, from, note)
                if (err != null) { toast(err); return@TextButton }
                toast("اتسلمت الأمانة #" + (id ?: 0) + " لـ " + holder.trim())
                onClose()
            }) { Text("تسليم الأمانة", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text("تسليم أمانة", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Row(Modifier.width(dp(840)), horizontalArrangement = Arrangement.spacedBy(dp(14))) {
                Column(Modifier.weight(1f)) {
                    BigField(holder, { holder = it.take(30) }, "اسم المندوب أو الفني", Modifier.fillMaxWidth(), height = 54)
                    Spacer(Modifier.height(dp(8)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        listOf("shop", "wh", "van").forEach { pl -> Chip(store.placeName(pl), from == pl, { from = pl }) }
                    }
                    Spacer(Modifier.height(dp(10)))
                    BigField(q, { q = it.take(30) }, "دوّر بالاسم أو الكود", Modifier.fillMaxWidth(), height = 54)
                    Spacer(Modifier.height(dp(8)))
                    Column(Modifier.fillMaxWidth().heightIn(max = dp(230)).verticalScroll(rememberScrollState())) {
                        results.forEach { it0 ->
                            Row(Modifier.fillMaxWidth().padding(vertical = dp(3)), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(it0.name, color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                                    Text(store.placeName(from) + ": " + it0.stockText(store.qtyAt(it0, from)), color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                                }
                                GhostBtn("+1", { add(it0, 1) }, Modifier.width(dp(56)), height = 38)
                                Spacer(Modifier.width(dp(6)))
                                GhostBtn("+10", { add(it0, 10) }, Modifier.width(dp(64)), height = 38)
                            }
                        }
                    }
                    Spacer(Modifier.height(dp(8)))
                    BigField(note, { note = it.take(60) }, "ملاحظة (اختياري)", Modifier.fillMaxWidth(), height = 50)
                }
                Column(Modifier.weight(1f)) {
                    Text("سطور الأمانة (" + picked.size + ")", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.height(dp(6)))
                    Column(Modifier.fillMaxWidth().heightIn(max = dp(340)).verticalScroll(rememberScrollState())) {
                        picked.forEach { p ->
                            val it0 = store.liveItems.firstOrNull { it.id == p.itemId }
                            Row(Modifier.fillMaxWidth().padding(vertical = dp(4)), verticalAlignment = Alignment.CenterVertically) {
                                Text(it0?.name ?: p.itemId, color = Pal.ink, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(1f))
                                Text(it0?.stockText(p.qty) ?: p.qty.toString(), color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(110)), textAlign = TextAlign.End)
                                GhostBtn("حذف", { picked = picked.filter { it.itemId != p.itemId } }, Modifier.width(dp(70)), height = 34)
                            }
                        }
                    }
                }
            }
        }
    )
}

/** تسليم عهدة نقدية أو رجوعها */
@Composable
private fun FloatDialog(store: Store, user: User?, kind: String, onClose: () -> Unit, toast: (String) -> Unit) {
    var rep by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val reps = (store.db.repFloats.map { it.rep } + store.db.deliveries.map { it.repName }).filter { it.isNotBlank() }.distinct().sorted()
    val out = kind == "out"
    WideAlertDialog(width = 560,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = if (out) "تسليم العهدة" else "استلام العهدة", onClick = {
                val v = amount.replace(",", "").toDoubleOrNull() ?: 0.0
                val err = if (out) store.giveRepFloat(rep, v, user, note) else store.returnRepFloat(rep, v, user, note)
                if (err != null) { toast(err); return@TextButton }
                toast(if (out) "اتسلمت عهدة " + money(v) + " ج.م لـ " + rep.trim() else "رجعت عهدة " + money(v) + " ج.م من " + rep.trim())
                onClose()
            }) { Text(if (out) "تسليم العهدة" else "استلام العهدة", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text(if (out) "تسليم عهدة نقدية" else "رجوع عهدة نقدية", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(510)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                BigField(rep, { rep = it.take(30) }, "اسم المندوب", Modifier.fillMaxWidth(), height = 54)
                if (reps.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                    reps.take(4).forEach { r -> Chip(r, rep == r, { rep = r }) }
                }
                BigField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' }.take(9) }, "المبلغ", Modifier.fillMaxWidth(), height = 54, keyboardNumbers = true)
                BigField(note, { note = it.take(60) }, "ملاحظة (اختياري)", Modifier.fillMaxWidth(), height = 50)
                Text(if (out) "العهدة بتخرج من الدرج كمصروف «عهدة مندوب»، فبتخضع لنفس بوابات الدرج."
                     else "الرجوع بيتحول إيداع في الدرج، وبينقص من العهدة اللي مع المندوب.",
                    color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                if (!out && rep.isNotBlank()) Text("العهدة اللي معاه دلوقتي: " + money(store.repFloatBalance(rep)) + " ج.م",
                    color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
    )
}

/** تسوية أمانة: الكاش اللي اتحصل + اللي رجع من كل سطر */
@Composable
private fun SettleConsignDialog(store: Store, user: User?, c: Consignment, onClose: () -> Unit, toast: (String) -> Unit) {
    var cash by remember { mutableStateOf("") }
    var ret by remember { mutableStateOf<Map<String, String>>(c.lines.associate { it.itemId to "" }) }
    WideAlertDialog(width = 760,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "تسوية", onClick = {
                val returned = ret.mapNotNull { (id, v) -> val n = v.toIntOrNull() ?: 0; if (n > 0) id to n else null }.toMap()
                val err = store.settleConsignment(c.id, returned, cash.replace(",", "").toDoubleOrNull() ?: 0.0, user, "")
                if (err != null) { toast(err); return@TextButton }
                toast("اتسوّت الأمانة #" + c.id)
                onClose()
            }) { Text("تسوية", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text("تسوية أمانة #" + c.id + " — " + c.holder, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(700)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("اكتب اللي رجع من كل صنف، والكاش اللي اتحصل. اللي رجع بيرجع للمخزون بتكلفته.",
                    color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                c.lines.forEach { l ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(l.itemName, color = Pal.ink, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(1f))
                        Text("معاه: " + fmtQty(l.qty, l.scale, l.unitWord), color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.width(dp(160)), textAlign = TextAlign.End)
                        BigField(ret[l.itemId] ?: "", { v -> ret = ret + (l.itemId to v.filter { ch -> ch.isDigit() }.take(6)) },
                            "رجع", Modifier.width(dp(120)), height = 48, keyboardNumbers = true)
                    }
                }
                BigField(cash, { cash = it.filter { ch -> ch.isDigit() || ch == '.' }.take(9) }, "الكاش اللي اتحصل", Modifier.fillMaxWidth(), height = 54, keyboardNumbers = true)
            }
        }
    )
}

/** خط سير مندوب: أيام المرور والمناطق */
@Composable
private fun RouteDialog(store: Store, user: User?, onClose: () -> Unit, toast: (String) -> Unit) {
    val dayList = listOf("السبت", "الحد", "الاتنين", "الثلاث", "الأربع", "الخميس", "الجمعة")
    var delegate by remember { mutableStateOf("") }
    var days by remember { mutableStateOf<List<String>>(emptyList()) }
    var areas by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val reps = (store.db.delegateRoutes.map { it.delegate } + store.db.deliveries.map { it.repName } + store.db.repFloats.map { it.rep })
        .filter { it.isNotBlank() }.distinct().sorted()
    fun load(name: String) {
        val r = store.routeFor(name)
        days = r?.days ?: emptyList()
        areas = r?.areas?.joinToString("، ") ?: ""
        note = r?.note ?: ""
    }
    WideAlertDialog(width = 660,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "حفظ خط السير", onClick = {
                val err = store.setDelegateRoute(delegate, days, areas.split("،", ",").map { it.trim() }, note, user)
                if (err != null) { toast(err); return@TextButton }
                toast("اتحفظ خط سير " + delegate.trim())
                onClose()
            }) { Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text("خط سير مندوب", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(610)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                BigField(delegate, { delegate = it.take(30) }, "اسم المندوب", Modifier.fillMaxWidth(), height = 54)
                if (reps.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                    reps.take(4).forEach { r -> Chip(r, delegate == r, { delegate = r; load(r) }) }
                }
                Text("أيام المرور", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                    dayList.take(4).forEach { d -> Chip(d, d in days, { days = if (d in days) days - d else days + d }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                    dayList.drop(4).forEach { d -> Chip(d, d in days, { days = if (d in days) days - d else days + d }) }
                }
                BigField(areas, { areas = it.take(90) }, "المناطق (بينهم فاصلة)", Modifier.fillMaxWidth(), height = 52)
                BigField(note, { note = it.take(60) }, "ملاحظة (اختياري)", Modifier.fillMaxWidth(), height = 50)
            }
        }
    )
}
