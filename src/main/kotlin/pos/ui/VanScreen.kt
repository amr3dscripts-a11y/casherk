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

/** العربية: مخزن مستقل للمندوب — أوامر التحميل والرجوع، وقيمة اللي فيها */
@Composable
fun VanScreen(store: Store, user: User?, toast: (String) -> Unit) {
    var making by remember { mutableStateOf<String?>(null) }
    val orders = store.vanOrders()
    val vanItems = store.liveItems.filter { it.vqty > 0 }.sortedBy { it.name }
    Column(Modifier.fillMaxSize().padding(horizontal = dp(16), vertical = dp(10))) {
        ScreenHeader("العربية", "بضاعة العربية بالتكلفة " + money(store.vanValue()) + " ج.م · " + vanItems.size + " صنف · " + orders.size + " أمر") {
            GhostBtn("أمر تحميل", { making = "load" }, Modifier.width(dp(150)), height = 46)
            Spacer(Modifier.width(dp(8)))
            GhostBtn("أمر رجوع", { making = "return" }, Modifier.width(dp(150)), height = 46)
        }
        Spacer(Modifier.height(dp(8)))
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
    }
    making?.let { k -> VanOrderDialog(store, user, k, onClose = { making = null }, toast = toast) }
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
