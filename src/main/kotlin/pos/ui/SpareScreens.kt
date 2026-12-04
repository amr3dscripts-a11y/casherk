package pos.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import pos.data.*

/** قطع غيار: صينية «بيتجرب دلوقتي». المحل (كارت باركود أو اختيار) + القطعة (باركود أو بحث بالموديل) → خروج للتجربة أو بيع نهائي على الحساب */
@Composable
fun TestingScreen(store: Store, user: User, toast: (String) -> Unit) {
    var shopId by remember { mutableStateOf("") }
    var scan by remember { mutableStateOf("") }
    var q by remember { mutableStateOf("") }
    var stmtFor by remember { mutableStateOf("") }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); tick++ } }
    val isMgr = user.role == "manager"
    val shop = store.customerById(shopId)
    val trays = store.db.testings
    fun act(it: Item) {
        if (shop == null) { toast("⚠️ اقرا كارت المحل أو اختاره الأول"); return }
        val err = if (SpareParts.testable.contains(it.group)) store.sendOut(it.id, shop.id, user) else store.sellFinal(it.id, shop.id, user)
        if (err != null) toast("⚠️ $err")
        else toast(if (SpareParts.testable.contains(it.group)) "خرجت للتجربة عند ${shop.name}: ${it.name}" else "بيع نهائي على حساب ${shop.name}: ${it.name}")
    }
    fun handle(code: String) {
        val c = code.trim(); if (c.isEmpty()) return
        store.customerByBarcode(c)?.let { shopId = it.id; toast("اتفتح حساب ${it.name}"); return }
        val it = store.db.items.firstOrNull { x -> !x.archived && (x.barcode == c || x.code == c) }
        if (it == null) toast("⚠️ الباركود ده مش معروف") else act(it)
    }
    ScrollCol(Modifier.fillMaxSize().padding(horizontal = dp(24), vertical = dp(14))) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("بيتجرب دلوقتي", color = Pal.ink, fontSize = fs(32), fontWeight = FontWeight.Bold, fontFamily = Head)
                val tot = trays.sumOf { it.price }
                Text("${trays.size} قطعة بره عند ${trays.map { it.customerId }.distinct().size} محل · ${money(tot)} ج.م لسه متقفلتش", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
            }
        }
        Spacer(Modifier.height(dp(12)))
        CardBox(Modifier.fillMaxWidth()) {
            Text("1) المحل", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.height(dp(8)))
            if (shop != null) {
                val b = store.balanceOf(shop.id)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                    Column(Modifier.weight(1f)) {
                        Text(shop.name, color = Pal.ink, fontSize = fs(28), fontWeight = FontWeight.Bold, fontFamily = Head)
                        Text((if (shop.phone.isNotBlank()) shop.phone + " · " else "") + "المستحق عليه " + money(b.coerceAtLeast(0.0)) + " ج.م" + (if (b < -0.009) " (له رصيد ${money(-b)})" else ""), color = if (b > 0.009) Pal.red else Pal.ink2, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                    if (isMgr) GhostBtn("كشف الحساب والتحصيل", { stmtFor = shop.id }, Modifier.width(dp(250)), height = 54)
                    GhostBtn("محل تاني", { shopId = "" }, Modifier.width(dp(130)), height = 54)
                }
            } else {
                Text("اقرا كارت باركود المحل في خانة السكانر تحت، أو اختاره من هنا:", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(8)))
                if (store.db.customers.isEmpty()) Text("مفيش محلات متسجلة. ضيف المحل من «العملاء» الأول (الاسم والتليفون بس).", color = Pal.red, fontSize = fs(16), fontFamily = Body)
                store.db.customers.sortedBy { it.name }.chunked(5).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) { row.forEach { c -> Chip(c.name, false, { shopId = c.id }) } }
                    Spacer(Modifier.height(dp(8)))
                }
            }
        }
        Spacer(Modifier.height(dp(12)))
        CardBox(Modifier.fillMaxWidth()) {
            Text("2) القطعة", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.height(dp(8)))
            BigField(scan, { scan = it }, "سكانر: اقرا باركود المحل أو القطعة", Modifier.fillMaxWidth(), height = 60, onEnter = { handle(scan); scan = "" })
            Spacer(Modifier.height(dp(8)))
            BigField(q, { q = it }, "أو ابحث بالموديل أو الاسم (مثلًا A15)", Modifier.fillMaxWidth(), height = 60)
            val res = if (q.isBlank()) emptyList() else searchItems(store.liveItems, q, 8)
            res.forEach { it ->
                val avail = store.availableQty(it); val testable = SpareParts.testable.contains(it.group)
                Spacer(Modifier.height(dp(8)))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.chipBg).padding(dp(10)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    Column(Modifier.weight(1f)) {
                        Text(it.name, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Text(it.group + (if (it.models.isNotEmpty()) " · يركب على: " + it.models.joinToString("، ") else "") + " · متاح $avail", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    }
                    Text("جملة " + money(store.wholeOf(it)), color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                    GhostBtn(if (testable) "يخرج للتجربة" else "بيع نهائي", { act(it) }, Modifier.width(dp(170)), height = 50, enabled = avail > 0)
                }
            }
            if (q.isNotBlank() && res.isEmpty()) { Spacer(Modifier.height(dp(8))); Text("مفيش قطع بالاسم أو الموديل ده", color = Pal.ink2, fontSize = fs(16), fontFamily = Body) }
        }
        Spacer(Modifier.height(dp(14)))
        Text("اللي بيتجرب دلوقتي (${trays.size})", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
        Spacer(Modifier.height(dp(8)))
        if (trays.isEmpty()) Text("مفيش قطعة بره. اقرا كارت محل وبعدين باركود قطعة، فتظهر هنا.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
        @Suppress("UNUSED_EXPRESSION") tick
        trays.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                pair.forEach { t ->
                    val item = store.db.items.firstOrNull { it.id == t.itemId }
                    val mins = try { java.time.Duration.between(java.time.LocalDateTime.parse(t.ts), java.time.LocalDateTime.now()).toMinutes() } catch (_: Throwable) { 0L }
                    val late = mins >= 15
                    CardBox(Modifier.weight(1f), border = if (late) Pal.red else Pal.hair) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(store.customerById(t.customerId)?.name ?: "", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                            Pill("بيتجرب · $mins د", Pal.amber, Pal.amberSoft)
                        }
                        Text(item?.name ?: "(صنف اتمسح)", color = Pal.ink, fontSize = fs(19), fontFamily = Body)
                        Text("على حسابه: ${money(t.price)} ج.م" + (if (late) " · بقاله كتير" else ""), color = if (late) Pal.red else Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Spacer(Modifier.height(dp(8)))
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            PrimaryBtn("اشتغلت · على حسابه", { store.testWorked(t.id, user)?.let { toast("⚠️ $it") } ?: toast("اتضافت ${money(t.price)} ج.م على حساب ${store.customerById(t.customerId)?.name ?: ""}") }, Modifier.weight(1f), color = Pal.green, textColor = Pal.onAccent, height = 52)
                            GhostBtn("رجّعها", { store.testBack(t.id); toast("رجعت الرف") }, Modifier.width(dp(100)), height = 52)
                            GhostBtn("تالفة", { store.testDamaged(t.id, user)?.let { toast("⚠️ $it") } ?: toast("اتسجلت تالفة (هالك)") }, Modifier.width(dp(100)), height = 52, tint = Pal.red)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(dp(12)))
        }
        Spacer(Modifier.height(dp(30)))
    }
    if (stmtFor.isNotBlank()) StatementDialog(store, user, stmtFor, { stmtFor = "" }, toast)
}

@Composable
private fun StatementDialog(store: Store, user: User, id: String, onClose: () -> Unit, toast: (String) -> Unit) {
    val c = store.customerById(id) ?: return
    var amt by remember { mutableStateOf("") }
    val lines = store.statement(id)
    val bal = store.balanceOf(id)
    WideAlertDialog(width = 900, 
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "تحصيل", onClick = {
                val a = amt.replace(",", "").toDoubleOrNull() ?: 0.0
                val e = store.collect(id, a, Pay.CASH, user)
                if (e != null) toast("⚠️ $e") else { toast("اتحصّل ${money(a)} ج.م من ${c.name}"); amt = "" }
            }) { Text("تحصيل كاش", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(tip = "إغلاق", onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("كشف حساب ${c.name}", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(620)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("المستحق عليه: ${money(bal.coerceAtLeast(0.0))} ج.م" + (if (bal < -0.009) " · له رصيد ${money(-bal)}" else ""), color = if (bal > 0.009) Pal.red else Pal.green, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Body)
                BigField(amt, { amt = it.filter { ch -> ch.isDigit() || ch == '.' } }, "مبلغ التحصيل", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                Row(Modifier.fillMaxWidth().padding(top = dp(4))) {
                    Text("البيان", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                    Text("عليه / له", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(110)), textAlign = TextAlign.Center)
                    Text("الرصيد", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(100)), textAlign = TextAlign.Center)
                }
                ScrollCol(Modifier.heightIn(max = dp(340))) {
                    lines.reversed().forEach { l ->
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(4)), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(l.text, color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text(l.ts.take(10), color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                            }
                            Text((if (l.amount > 0) "+" else "") + money(l.amount), color = if (l.amount > 0) Pal.red else Pal.green, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(110)), textAlign = TextAlign.Center)
                            Text(money(l.running), color = Pal.ink, fontSize = fs(16), fontFamily = Body, modifier = Modifier.width(dp(100)), textAlign = TextAlign.Center)
                        }
                        HLine()
                    }
                    if (lines.isEmpty()) Text("مفيش حركات لسه", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                }
            }
        }
    )
}
