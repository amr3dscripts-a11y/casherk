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
import androidx.compose.ui.unit.dp
import pos.data.*

/** استلام بضاعة مباشر: المدير اشترى بنفسه، من غير مورد ولا طلب شراء. المخزون بيزيد فورًا. */
@Composable
fun ReceiveGoodsDialog(store: Store, user: User?, onClose: () -> Unit, toast: (String) -> Unit) {
    val lines = remember { mutableStateListOf<GoodsLine>() }
    val packFlags = remember { mutableStateMapOf<String, Boolean>() }
    val ns = remember { mutableStateMapOf<String, String>() }
    val costs = remember { mutableStateMapOf<String, String>() }
    val picked = remember { mutableStateListOf<Item>() }
    var q by remember { mutableStateOf("") }
    var place by remember { mutableStateOf("shop") }
    var pay by remember { mutableStateOf("") }
    var supQ by remember { mutableStateOf("") }
    val found = if (q.isBlank()) emptyList() else searchItems(store.liveItems, q, 6).filter { f -> picked.none { it.id == f.id } }
    val supMatches = if (supQ.isBlank()) emptyList() else store.db.suppliers.filter { pos.data.norm(it.name).contains(pos.data.norm(supQ)) }.take(4)

    fun build(): List<GoodsLine> = picked.map { it ->
        val pk = (packFlags[it.id] ?: it.hasPack) && it.hasPack
        GoodsLine(it.id, ns[it.id]?.toIntOrNull() ?: 0, if (pk) it.perPack else 1, costs[it.id]?.replace(",", "")?.toDoubleOrNull() ?: 0.0)
    }
    val built = build()
    val total = built.sumOf { it.cost * it.units }

    AlertDialog(
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(enabled = built.any { it.units > 0 } && (total <= 0 || pay.isNotBlank()), onClick = {
                val sup = supQ.trim()
                if (sup.isNotBlank() && store.db.suppliers.none { it.name == sup }) store.newSupplier(sup, "", "")
                val err = store.receiveGoods(built, place, sup, if (total > 0) pay else Pay.CASH, user)
                if (err != null) toast(err) else { toast("اتسجل الاستلام والمخزون زاد" + (if (total > 0) " · اتسجل مصروف ${money(total)} ج.م" else "")); onClose() }
            }) { Text("تأكيد الاستلام", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("استلام بضاعة", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(700)).heightIn(max = dp(460)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("البضاعة وصلت فين؟", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Chip("في المحل", place == "shop", { place = "shop" }); Chip("في المخزن", place == "wh", { place = "wh" })
                }
                BigField(q, { q = it }, "ابحث عن صنف وضيفه…", Modifier.fillMaxWidth(), height = 56)
                if (found.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    found.forEach { f -> Chip(f.name, false, { picked.add(f); ns[f.id] = "1"; q = "" }) }
                }
                picked.toList().forEach { it0 ->
                    val pk = (packFlags[it0.id] ?: it0.hasPack) && it0.hasPack
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Column(Modifier.weight(1f)) {
                            Text(it0.name, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text("الموجود ${it0.stockText(if (place == "wh") it0.wqty else it0.qty)}", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                        }
                        if (it0.hasPack) { Chip("علبة", pk, { packFlags[it0.id] = true }); Chip("قطعة", !pk, { packFlags[it0.id] = false }) }
                        BigField(ns[it0.id] ?: "", { v -> ns[it0.id] = v.filter { c -> c.isDigit() }.take(5) }, "الكمية", Modifier.width(dp(90)), height = 50, keyboardNumbers = true)
                        BigField(costs[it0.id] ?: "", { v -> costs[it0.id] = v.filter { c -> c.isDigit() || c == '.' } }, if (pk) "سعر العلبة" else "سعر القطعة", Modifier.width(dp(120)), height = 50, keyboardNumbers = true)
                        GhostBtn("شيل", { picked.removeAll { it.id == it0.id } }, Modifier.width(dp(66)), height = 46, tint = Pal.red)
                    }
                }
                Text("المورد (اختياري، اكتب للبحث أو لإضافة جديد)", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                BigField(supQ, { supQ = it }, "من غير مورد", Modifier.fillMaxWidth(), height = 54)
                if (supMatches.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) { supMatches.forEach { s -> Chip(s.name, supQ.trim() == s.name, { supQ = s.name }) } }
                if (total > 0) {
                    Text("إجمالي ${money(total)} ج.م. اتدفع إزاي؟", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Chip("من الدرج", pay == Pay.CASH, { pay = Pay.CASH })
                        store.enabledMethods().filterNot { Pay.isCash(it) }.forEach { m -> Chip(Pay.label(m), pay == m, { pay = m }) }
                    }
                    Text("هيتسجل كمصروف «مشتريات بضاعة» وسعر الشراء بيتحدّث للصنف.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                } else Text("لو مكتبتش سعر، المخزون بيزيد من غير مصروف.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
            }
        }
    )
}
