package pos.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

/** مرتجع لمورد: بضاعة راجعة (تالف / غلط / زيادة) والمخزون بينقص فورًا. التسوية: فلوس، تبديل، أو رصيد عند المورد. */
@Composable
fun SupplierReturnDialog(store: Store, user: User?, preSupplier: Supplier? = null, onClose: () -> Unit, toast: (String) -> Unit) {
    val restricted = user?.role != "manager"
    var sup by remember { mutableStateOf(preSupplier) }
    var supQ by remember { mutableStateOf("") }
    var place by remember { mutableStateOf("shop") }
    var reason by remember { mutableStateOf("تالف") }
    var settle by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(Pay.CASH) }
    var amountTxt by remember { mutableStateOf("") }
    val packFlags = remember { mutableStateMapOf<String, Boolean>() }
    val ns = remember { mutableStateMapOf<String, String>() }
    val picked = remember { mutableStateListOf<Item>() }
    var q by remember { mutableStateOf("") }
    val supMatches = if (sup != null) emptyList() else store.db.suppliers.filter { supQ.isBlank() || pos.data.norm(it.name).contains(pos.data.norm(supQ)) }.take(6)
    val found = if (q.isBlank()) emptyList() else searchItems(store.liveItems, q, 6).filter { f -> picked.none { it.id == f.id } }

    fun build(): List<GoodsLine> = picked.map { it ->
        val pk = (packFlags[it.id] ?: it.hasPack) && it.hasPack
        GoodsLine(it.id, ns[it.id]?.toIntOrNull() ?: 0, if (pk) it.perPack else 1)
    }
    val built = build()
    val autoVal = built.sumOf { l -> (picked.firstOrNull { it.id == l.itemId }?.buyPrice ?: 0.0) * l.units * l.unit }
    val amount = amountTxt.replace(",", "").toDoubleOrNull() ?: autoVal
    val tooMany = picked.firstOrNull { it0 -> built.filter { it.itemId == it0.id }.sumOf { it.units * it.unit } > (if (place == "wh") it0.wqty else it0.qty) }
    val ready = sup != null && built.any { it.units > 0 } && tooMany == null && settle.isNotBlank() &&
        (settle == "exchange" || amount > 0) && (settle != "cash" || method.isNotBlank())

    AlertDialog(
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(enabled = ready, onClick = {
                val err = store.returnToSupplier(sup!!, built, place, reason, settle, method, amount, user)
                if (err != null) toast(err) else {
                    toast(when (settle) {
                        "cash" -> "اتسجل المرتجع · ${money(amount)} ج.م رجعوا " + (if (method == Pay.CASH) "للدرج" else Pay.label(method))
                        "credit" -> "اتسجل المرتجع · ${money(amount)} ج.م رصيد عند ${sup!!.name}"
                        else -> "اتسجل المرتجع · التبديل معلّق لحد ما البضاعة توصل"
                    }); onClose()
                }
            }) { Text("تأكيد المرتجع", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = if (ready) Pal.tealDeep else Pal.ink2) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("مرتجع لمورد", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(700)).heightIn(max = dp(480)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("المورد", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                if (sup == null) {
                    BigField(supQ, { supQ = it }, "ابحث عن مورد…", Modifier.fillMaxWidth(), height = 54)
                    if (supMatches.isEmpty()) Text("مفيش موردين. ضيف مورد من صفحة الموردين الأول.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) { supMatches.forEach { s -> Chip(s.name, false, { sup = s }) } }
                } else Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                    Chip(sup!!.name, true, { if (preSupplier == null) sup = null })
                }
                Text("البضاعة طالعة منين؟", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Chip("من المحل", place == "shop", { place = "shop" }); Chip("من المخزن", place == "wh", { place = "wh" })
                }
                BigField(q, { q = it }, "ابحث عن صنف وضيفه…", Modifier.fillMaxWidth(), height = 54)
                if (found.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    found.forEach { f -> Chip(f.name, false, { picked.add(f); ns[f.id] = "1"; q = "" }) }
                }
                picked.toList().forEach { it0 ->
                    val pk = (packFlags[it0.id] ?: it0.hasPack) && it0.hasPack
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Column(Modifier.weight(1f)) {
                            Text(it0.name, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                            val have = if (place == "wh") it0.wqty else it0.qty
                            Text("الموجود ${it0.stockText(have)}", color = if (tooMany?.id == it0.id) Pal.red else Pal.ink2, fontSize = fs(13), fontFamily = Body)
                        }
                        if (it0.hasPack) { Chip("علبة", pk, { packFlags[it0.id] = true }); Chip("قطعة", !pk, { packFlags[it0.id] = false }) }
                        BigField(ns[it0.id] ?: "", { v -> ns[it0.id] = v.filter { c -> c.isDigit() }.take(5) }, "الكمية", Modifier.width(dp(90)), height = 50, keyboardNumbers = true)
                        GhostBtn("شيل", { picked.removeAll { it.id == it0.id } }, Modifier.width(dp(66)), height = 46, tint = Pal.red)
                    }
                }
                if (tooMany != null) Text("${tooMany.name}: الكمية أكبر من الموجود.", color = Pal.red, fontSize = fs(14), fontFamily = Body)
                Text("السبب", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    listOf("تالف", "غلط", "زيادة").forEach { r -> Chip(r, reason == r, { reason = r }) }
                }
                Text("التسوية مع المورد", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Chip("فلوس راجعة", settle == "cash", { settle = "cash" })
                    Chip("تبديل بضاعة", settle == "exchange", { settle = "exchange" })
                    Chip("رصيد عند المورد (آجل)", settle == "credit", { settle = "credit" })
                }
                if (settle == "cash") {
                    Text("الفلوس رجعت فين؟", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Chip("الدرج (كاش)", method == Pay.CASH, { method = Pay.CASH })
                        store.enabledMethods().filterNot { Pay.isCash(it) }.forEach { m -> Chip(Pay.label(m), method == m, { method = m }) }
                    }
                }
                if (settle == "cash" || settle == "credit") {
                    if (!restricted) BigField(amountTxt, { v -> amountTxt = v.filter { c -> c.isDigit() || c == '.' } }, if (autoVal > 0 && !restricted) "المبلغ (بسعر الشراء ${money(autoVal)})" else "المبلغ", Modifier.fillMaxWidth(), height = 54, keyboardNumbers = true)
                    Text(if (settle == "cash") "المبلغ بيدخل ${if (method == Pay.CASH) "الدرج" else Pay.label(method)}." else "المبلغ بيتسجل رصيد ليك عند المورد وتخصمه من أول استلام منه.",
                        color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                }
                if (settle == "exchange") Text("التبديل بيفضل معلّق لحد ما تسجّل استلام بضاعة من نفس المورد وتختاره.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
            }
        }
    )
}
