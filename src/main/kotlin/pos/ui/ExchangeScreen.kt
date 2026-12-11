package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

/**
 * استبدال العميل (ملابس): اختار الفاتورة القديمة والأصناف اللي راجعة، بعدين الأصناف الجديدة.
 * النظام بيسجّل حركتين (مرتجع + بيع) والفرق بس هو اللي بيتحرك في الدرج.
 * جوّه المدة أي موظف؛ بعد المدة بيطلب كود مدير، والسبب اختياري لكن بيتسجل لو اتكتب.
 */
@Composable
fun ExchangeScreen(store: Store, user: User, toast: (String) -> Unit) {
    val days = store.returnDays()
    var q by remember { mutableStateOf("") }
    var inv by remember { mutableStateOf<Invoice?>(null) }
    var picks by remember { mutableStateOf(mapOf<String, Int>()) }
    var q2 by remember { mutableStateOf("") }
    var newLines by remember { mutableStateOf(emptyList<SaleLine>()) }
    var mgrCode by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }

    val cutoff = java.time.LocalDate.now().minusDays(days.toLong()).toString()
    val invoices = store.db.invoices.filter { it.status == "sale" && it.ts.take(10) >= cutoff }
        .filter { inv0 ->
            val s = q.trim()
            s.isEmpty() || inv0.id.toString().contains(s) || inv0.customerName.contains(s, true) ||
                inv0.lines.any { it.fullLabel.contains(s, true) || it.itemId.contains(s, true) }
        }
        .sortedByDescending { it.id }.take(30)
    val items = store.liveItems.filter { !it.archived }
        .filter { it0 -> val s = q2.trim(); s.isEmpty() || it0.name.contains(s, true) || it0.barcode.contains(s, true) }
        .take(24)

    val sel = inv
    val pickLines = sel?.let { i -> i.lines.mapNotNull { l -> val n = picks[l.lineKey] ?: 0; if (n > 0) l.copy(qty = n) else null } } ?: emptyList()
    val oldValue = sel?.let { store.returnValue(it, pickLines) } ?: 0.0
    val newTotal = Math.round(newLines.sumOf { it.total } * 100.0) / 100.0
    val diff = Math.round((newTotal - oldValue) * 100.0) / 100.0
    val beyond = sel != null && store.daysSinceTs(sel.ts) > days

    Column(Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8))) {
        ScreenHeader("الاستبدال", "مدة الاستبدال $days يوم · بعد المدة محتاج كود مدير")
        Row(Modifier.fillMaxWidth().weight(1f)) {
            // ---------- ١) الفاتورة القديمة ----------
            Column(Modifier.weight(1f).fillMaxHeight().padding(end = dp(10))) {
                Text("١) الفاتورة القديمة", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                BigField(q, { q = it }, "رقم الفاتورة أو اسم الصنف أو العميل", Modifier.fillMaxWidth(), height = 54)
                Spacer(Modifier.height(dp(6)))
                ScrollCol(Modifier.fillMaxWidth().weight(1f)) {
                    invoices.forEach { i ->
                        val on = sel?.id == i.id
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = dp(3)).clip(RoundedCornerShape(dp(12)))
                                .background(if (on) Pal.tealSoft else Pal.white).clickable {
                                    inv = i; picks = emptyMap()
                                }.padding(horizontal = dp(10), vertical = dp(8)),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("#${i.id}", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(70)))
                            Text(i.ts.take(10) + " " + i.ts.drop(11).take(5), color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.width(dp(150)))
                            Text(money(i.total) + " ج.م", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(110)))
                            Text(i.lines.take(2).joinToString("، ") { it.fullLabel }, color = Pal.ink2, fontSize = fs(15), fontFamily = Body, maxLines = 1)
                        }
                    }
                }
                HLine()
                Text("الأصناف الراجعة", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                if (sel == null) Text("اختار فاتورة من فوق الأول", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                else ScrollCol(Modifier.fillMaxWidth().height(dp(210))) {
                    sel.lines.forEach { l ->
                        val left = store.returnablePieces(sel, l)
                        val n = picks[l.lineKey] ?: 0
                        Row(Modifier.fillMaxWidth().height(dp(46)), verticalAlignment = Alignment.CenterVertically) {
                            Text(l.fullLabel, color = Pal.ink, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1)
                            Text("متاح $left", color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.width(dp(90)))
                            GhostBtn("−", { picks = picks + (l.lineKey to (n - 1).coerceAtLeast(0)) }, Modifier.width(dp(48)), height = 36)
                            Text("$n", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(44)), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            GhostBtn("+", { if (n < left) picks = picks + (l.lineKey to (n + 1)) }, Modifier.width(dp(48)), height = 36)
                        }
                    }
                }
            }
            // ---------- ٢) الأصناف الجديدة ----------
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = dp(10))) {
                Text("٢) الأصناف الجديدة", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                BigField(q2, { q2 = it }, "اسم الصنف أو الباركود", Modifier.fillMaxWidth(), height = 54)
                Spacer(Modifier.height(dp(6)))
                ScrollCol(Modifier.fillMaxWidth().height(dp(230))) {
                    items.forEach { it0 ->
                        Column(Modifier.fillMaxWidth().padding(vertical = dp(2))) {
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.white)
                                    .clickable {
                                        val line = SaleLine(it0.id, it0.name, it0.salePrice, 1)
                                        newLines = if (it0.matrix) newLines else newLines + line
                                        if (it0.matrix) q2 = it0.name
                                    }.padding(horizontal = dp(10), vertical = dp(8)),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(it0.name, color = Pal.ink, fontSize = fs(17), fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1)
                                Text(money(it0.salePrice) + " ج.م", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                            }
                            // ملابس: الخانات المتاحة (مقاس / لون) بكمياتها
                            if (it0.matrix && q2.trim() == it0.name) {
                                Row(Modifier.fillMaxWidth().padding(start = dp(6), bottom = dp(4)), horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                                    it0.variants.filter { it.qty > 0 }.take(8).forEach { v ->
                                        GhostBtn(v.size + " / " + v.color + " · " + v.qty, {
                                            newLines = newLines + SaleLine(it0.id, it0.name, it0.cellPrice(v), 1, size = v.size, color = v.color)
                                            q2 = ""
                                        }, Modifier.width(dp(150)), height = 38)
                                    }
                                }
                            }
                        }
                    }
                }
                HLine()
                Text("اللي هيتحسب على العميل", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                ScrollCol(Modifier.fillMaxWidth().weight(1f)) {
                    newLines.forEachIndexed { idx, l ->
                        Row(Modifier.fillMaxWidth().height(dp(44)), verticalAlignment = Alignment.CenterVertically) {
                            Text(l.fullLabel, color = Pal.ink, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1)
                            Text(money(l.total) + " ج.م", color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(110)))
                            GhostBtn("مسح", { newLines = newLines.filterIndexed { i2, _ -> i2 != idx } }, Modifier.width(dp(80)), height = 36)
                        }
                    }
                }
            }
        }
        HLine()
        Row(Modifier.fillMaxWidth().padding(vertical = dp(8)), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("القديم ${money(oldValue)} · الجديد ${money(newTotal)} ج.م", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Text(
                    if (diff > 0.004) "العميل بيدفع فرق ${money(diff)} ج.م" else if (diff < -0.004) "بيرجع للعميل ${money(-diff)} ج.م" else "مفيش فرق",
                    color = if (diff > 0.004) Pal.red else Pal.tealDeep, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head
                )
            }
            if (beyond) {
                BigField(mgrCode, { mgrCode = it.filter { c -> c.isDigit() }.take(8) }, "كود المدير", Modifier.width(dp(200)), height = 52, keyboardNumbers = true)
                Spacer(Modifier.width(dp(8)))
            }
            BigField(reason, { reason = it.take(40) }, "سبب (اختياري)", Modifier.width(dp(220)), height = 52)
            Spacer(Modifier.width(dp(8)))
            PrimaryBtn("اعمل الاستبدال", {
                val s0 = sel
                if (s0 == null) { toast("اختار الفاتورة القديمة الأول"); return@PrimaryBtn }
                if (pickLines.isEmpty()) { toast("اختار الأصناف الراجعة"); return@PrimaryBtn }
                if (newLines.isEmpty()) { toast("اختار الأصناف الجديدة"); return@PrimaryBtn }
                if (store.openShiftOf(user) == null) { toast("افتح وردية الأول"); return@PrimaryBtn }
                val paid = if (diff >= 0) diff else newTotal
                val (id, err) = store.exchangeItems(s0.id, pickLines, newLines, user, Pay.CASH, paid, mgrCode, s0.customerId, reason)
                if (err != null) toast(err) else {
                    toast("اتعمل الاستبدال — فاتورة #$id" + (if (diff > 0.004) " · اتحصل فرق ${money(diff)} ج.م" else if (diff < -0.004) " · اترد ${money(-diff)} ج.م" else ""))
                    inv = null; picks = emptyMap(); newLines = emptyList(); mgrCode = ""; reason = ""; q = ""; q2 = ""
                }
            }, Modifier.width(dp(260)), color = Pal.tealBtn, height = 58)
        }
    }
}
