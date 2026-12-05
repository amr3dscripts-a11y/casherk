@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package pos.ui

import pos.ltr
import androidx.compose.foundation.layout.FlowRow

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

private fun remind(store: Store, c: Customer, toast: (String) -> Unit) {
    val bal = store.balanceOf(c.id)
    val body = "أهلاً ${c.name}، باقي عليك ${money(bal)} ج.م عند ${store.db.settings.shopName}. تقدر تعدّي في أي وقت. شكرًا."
    val num = waNumber(c.phone)
    if (num.isBlank()) { toast("تليفون العميل مش صالح لواتساب — عدّله الأول من شاشة العملاء"); return }
    val enc = java.net.URLEncoder.encode(body, "UTF-8").replace("+", "%20")
    try { java.awt.Desktop.getDesktop().browse(java.net.URI("https://wa.me/$num?text=$enc")) } catch (_: Throwable) { toast("معرفتش أفتح واتساب") }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun CustomersScreen(store: Store, user: User, toast: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    var onlyOwing by remember { mutableStateOf(true) }
    var edit by remember { mutableStateOf<Customer?>(null) }
    var adding by remember { mutableStateOf(false) }
    var collecting by remember { mutableStateOf<Customer?>(null) }
    var advancing by remember { mutableStateOf<Pair<Customer, String>?>(null) }
    var stmt by remember { mutableStateOf<Customer?>(null) }
    val full = user.allows("customers")   // كل حاجة. اللي معاه «استلام دفعات» بس بيشوف التحصيل والكشف
    val all = store.db.customers
    val list = all.filter { (!onlyOwing || Math.abs(store.balanceOf(it.id)) > 0.009) && searchRow(q, store.balanceOf(it.id), it.name, it.phone) }
        .sortedByDescending { store.balanceOf(it.id) }
    val owingCount = all.count { store.balanceOf(it.id) > 0.009 }
    val shownCount = all.count { Math.abs(store.balanceOf(it.id)) > 0.009 }

    val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    Column(
        Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8))
            .onPreviewKeyEvent { e ->
                if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) false
                else when {
                    e.key == androidx.compose.ui.input.key.Key.F5 -> { searchFocus.requestFocus(); true }
                    e.key == androidx.compose.ui.input.key.Key.Escape && q.isNotBlank() -> { q = ""; true }
                    else -> false
                }
            },
        verticalArrangement = Arrangement.spacedBy(dp(8))
    ) {
        ScreenHeader("العملاء (الآجل)", if (full) "اللي بيشتروا بالآجل وبيسدّدوا بعدين" else "استلام دفعات من عملاء الآجل") {
            if (full) PrimaryBtn("+ عميل جديد", { adding = true }, Modifier.width(dp(190)), height = 56)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { PageSearchField(q, { q = it }, "ابحث بالاسم أو التليفون…", focusRequester = searchFocus) }
            Chip("عليهم فلوس", onlyOwing, { onlyOwing = true }, badge = shownCount.toString())
            Chip("كل العملاء", !onlyOwing, { onlyOwing = false }, badge = all.size.toString())
        }
        if (q.isNotBlank()) PageSearchCount(list.size, all.size, list.sumOf { store.balanceOf(it.id) }, "عميل")
        val totalsRow: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.white).border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12))).padding(horizontal = dp(18), vertical = dp(10)),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(24))) {
                if (full) Column(Modifier.weight(1f)) {
                    Text("إجمالي اللي على العملاء", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    Text("${money(store.totalOwed())} ج.م · $owingCount عميل", color = if (owingCount > 0) Pal.amber else Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                }
                Column(Modifier.weight(1f)) {
                    Text("اتحصّل النهاردة", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    Text("${money(store.collectionsOf().sumOf { it.amount })} ج.م · ${store.collectionsOf().size} عملية", color = Pal.tealDeep, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                }
            }
        }
        CardBox(Modifier.weight(1f).fillMaxWidth(), pad = 10) {
        if (list.isEmpty()) {
            // شاشة فاضية: مفيش عميل لسه — بنملاها بشرح الآجل خطوة خطوة بدل ما تسيب فراغ
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                totalsRow()
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.white)
                    .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12))).padding(dp(16)),
                    verticalArrangement = Arrangement.spacedBy(dp(6))) {
                    Text(if (all.isNotEmpty()) "مفيش حد عليه فلوس دلوقتي." else "مفيش عملاء لسه.",
                        color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Text(if (all.isNotEmpty()) "كل العملاء مسددين. أي آجل جديد هيبان هنا أول ما يتسجل."
                         else if (full) "العميل اللي بياخد بالأجل بيتسجل هنا مرة واحدة، وتبقى ليك عليه رصيد. تقدر تضيفه من هنا أو وقت البيع."
                         else "مفيش عملاء عليهم آجل لسه. المدير يضيفهم من شاشة العملاء.",
                        color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                }
                Column(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(dp(12))).background(Pal.white)
                    .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12))).padding(dp(16)),
                    ) {
                    Text("إزاي الآجل بيشتغل", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.height(dp(8)))
                    ScrollCol(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                    HowRow(1, "تسجّل العميل باسمه وتليفونه، وتحدد له حد أقصى للأجل.")
                    HowRow(2, "الكاشير يبيع له «آجل» من شاشة البيع — الرصيد يزيد لوحده.")
                    HowRow(3, "الكاشير ميقدرش يعدّي الحد من غير كود مدير، والتعدية بتتسجل باسمه.")
                    HowRow(4, "لما يدفع، بتسجل التحصيل من هنا — الدرج يزيد والرصيد يقل.")
                    HowRow(5, "كشف الحساب يتطبع أو يتبعت واتساب في أي وقت.")
                    Text("الآجل مش بيتحسب في الدرج غير لما يتحصّل فعلاً — يعني تقرير الدرج بيطابق الفلوس اللي في الإيد.",
                        color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    }
                }
            }
        } else Column(Modifier.fillMaxSize()) {
            totalsRow()
            Spacer(Modifier.height(dp(8)))
            LazyCol(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(dp(8))) {
            items(list) { c ->
                val bal = store.balanceOf(c.id)
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.white)
                        .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12))).padding(dp(14)),
                    verticalArrangement = Arrangement.spacedBy(dp(10))
                ) {
                  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    Column(Modifier.weight(1f)) {
                        Text(c.name, color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body)
                        val sub = listOf(c.phone, if (c.limit > 0) "الحد ${money(c.limit)}" else "").filter { it.isNotBlank() }.joinToString(" · ")
                        if (sub.isNotEmpty()) Text(sub, color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    }
                    Text(if (bal > 0.009) "${money(bal)} ج.م" else if (bal < -0.009) "له ${money(-bal)} ج.م" else "مفيش", color = if (bal > 0.009) Pal.amber else if (bal < -0.009) Pal.tealDeep else Pal.ink2, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                  }
                  FlowRow(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    if (bal > 0.009) {
                        PrimaryBtn("تحصيل", { collecting = c }, Modifier.width(dp(110)), color = Pal.tealBtn, height = 48)
                        if (full && c.phone.isNotBlank()) GhostBtn("تذكير واتساب", { remind(store, c, toast) }, Modifier.width(dp(150)), height = 48)
                    }
                    GhostBtn("كشف", { stmt = c }, Modifier.width(dp(84)), height = 48)
                    if (full) GhostBtn("رصيد +", { advancing = c to "add" }, Modifier.width(dp(104)), height = 48)
                    if (full && bal < -0.009) GhostBtn("صرف رصيد", { advancing = c to "refund" }, Modifier.width(dp(130)), height = 48)
                    if (full) GhostBtn("باركود", {
                        val code = store.ensureCustomerBarcode(c.id)
                        try {
                            val dir = java.io.File(System.getProperty("user.home"), "Documents/Casherk")
                            val f = CustomerBarcode.save(CustomerBarcode.render(c.name, code, store.db.settings.shopName), dir, "barcode-${code}.png")
                            toast("اتحفظت صورة الباركود $code في ${dir.path}")
                            try { java.awt.Desktop.getDesktop().open(dir) } catch (_: Throwable) {}
                        } catch (_: Throwable) { toast("معرفتش أحفظ صورة الباركود") }
                    }, Modifier.width(dp(110)), height = 48)
                    if (full) GhostBtn("تعديل", { edit = c }, Modifier.width(dp(96)), height = 48)
                  }
                }
            }
                    }
        }
        }
    }
    if (adding || edit != null) CustomerDialog(store, edit, { adding = false; edit = null }, toast)
    collecting?.let { c -> CollectDialog(store, c, user, { collecting = null }, toast) }
    advancing?.let { (c, mode) -> AdvanceDialog(store, c, user, mode, { advancing = null }, toast) }
    stmt?.let { c -> StatementDialog(store, c) { stmt = null } }
}

@Composable
private fun CustomerDialog(store: Store, c: Customer?, onDismiss: () -> Unit, toast: (String) -> Unit) {
    var name by remember { mutableStateOf(c?.name ?: "") }
    var phone by remember { mutableStateOf(c?.phone ?: "") }
    var limit by remember { mutableStateOf(c?.limit?.takeIf { it > 0 }?.let { money(it).replace(",", "") } ?: "") }
    var err by remember { mutableStateOf("") }
    WideAlertDialog(
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "حفظ", onClick = {
                if (name.isBlank()) { err = "اكتب اسم العميل"; return@TextButton }
                val lim = limit.toDoubleOrNull() ?: 0.0
                if (c == null) store.newCustomer(name, phone, lim) else store.upsertCustomer(c.copy(name = name.trim(), phone = phone.trim(), limit = lim))
                toast("اتحفظ: ${name.trim()}"); onDismiss()
            }) { Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = {
            Row {
                if (c != null) TextButton(tip = "مسح", onClick = { val e = store.deleteCustomer(c.id); if (e != null) err = e else { toast("اتمسح: ${c.name}"); onDismiss() } }) {
                    Text("مسح", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) }
                TextButton(tip = "إلغاء", onClick = onDismiss) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) }
            }
        },
        title = { Text(if (c == null) "عميل جديد" else "تعديل العميل", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(440)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                BigField(name, { name = it; err = "" }, "اسم العميل", Modifier.fillMaxWidth(), height = 58)
                BigField(phone, { phone = it.filter { ch -> ch.isDigit() || ch == '+' } }, "رقم التليفون (واتساب)", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                BigField(limit, { limit = it.filter { ch -> ch.isDigit() || ch == '.' } }, "حد الآجل للموظف (اختياري، فاضي = من غير حد)", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                Text("الحد بيمنع الموظف بس لو الفاتورة هتعدّيه. المدير بيتنبّه ويقدر يكمّل.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                if (err.isNotEmpty()) Text(err, color = Pal.red, fontSize = fs(16), fontFamily = Body)
            }
        }
    )
}

@Composable
private fun CollectDialog(store: Store, c: Customer, user: User, onDismiss: () -> Unit, toast: (String) -> Unit) {
    val bal = store.balanceOf(c.id)
    var amount by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(Pay.CASH) }
    var err by remember { mutableStateOf("") }
    var invPick by remember { mutableStateOf(0L) }
    var invQ by remember { mutableStateOf("") }
    val openInv = store.openInvoicesOf(c.id)
    val pickedDue = openInv.firstOrNull { it.first.id == invPick }?.second
    val amt = amount.toDoubleOrNull() ?: 0.0
    WideAlertDialog(width = 900, 
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "تأكيد التحصيل", onClick = {
                val e = store.collect(c.id, amt, method, user, invPick)
                if (e != null) err = e else { toast("اتحصّل ${money(amt)} ج.م من ${c.name}"); onDismiss() }
            }, enabled = amt > 0) { Text("تأكيد التحصيل", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = if (amt > 0) Pal.tealDeep else Pal.ink2) }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onDismiss) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("تحصيل من ${c.name}", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(460)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Row(Modifier.fillMaxWidth()) {
                    Text("عليه", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    Spacer(Modifier.weight(1f))
                    Text("${money(bal)} ج.م", color = Pal.amber, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
                }
                BigField(amount, { amount = it.filter { ch -> ch.isDigit() || ch == '.' }.take(9); err = "" }, "المبلغ اللي دفعه", Modifier.fillMaxWidth(), height = 60, keyboardNumbers = true)
                if (openInv.isNotEmpty()) {
                    Text("عن فاتورة (اختياري)", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    if (openInv.size > 3) PageSearchField(invQ, { invQ = it }, "دوّر برقم الفاتورة أو المبلغ", keyLabel = "بحث")
                    val invShown = if (invQ.isBlank()) openInv.take(4) else openInv.filter { (iv, due) -> searchRow(invQ, due, iv.id.toString(), iv.total.toString()) }.take(8)
                    if (invQ.isNotBlank() && invShown.isEmpty()) Text("مفيش فاتورة مفتوحة مطابقة لـ «$invQ»", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    invShown.forEach { (iv, due) -> Chip("فاتورة ${ltr("#${iv.id}")}  ·  باقي ${money(due)} ج.م", invPick == iv.id, { invPick = if (invPick == iv.id) 0L else iv.id }, Modifier.fillMaxWidth()) }
                }
                if (pickedDue != null && amt > pickedDue + 0.009) Text("اللي لحد دين الفاتورة ${money(pickedDue)} ج.م، والزيادة ${money(amt - pickedDue)} ج.م هتتسجل «زيادة تحصيل فاتورة ${ltr("#$invPick")}» رصيد للعميل", color = Pal.tealDeep, fontSize = fs(16), fontFamily = Body)
                else if (pickedDue != null && amt > 0) Text("هيفضل على الفاتورة ${money(pickedDue - amt)} ج.م", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                else if (pickedDue == null && amt > bal + 0.009 && amt > 0) Text("الزيادة ${money(amt - bal.coerceAtLeast(0.0))} ج.م هتتحفظ رصيد للعميل", color = Pal.tealDeep, fontSize = fs(16), fontFamily = Body)
                if (amt > 0 && amt <= bal) Text("هيفضل عليه ${money(bal - amt)} ج.م", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Text("اتدفع إزاي؟", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    Chip("الدرج (كاش)", method == Pay.CASH, { method = Pay.CASH })
                    store.enabledMethods().filter { !Pay.isCash(it) }.forEach { m -> Chip(Pay.label(m), method == m, { method = m }) }
                }
                if (err.isNotEmpty()) Text(err, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
    )
}


@Composable
private fun AdvanceDialog(store: Store, c: Customer, user: User, mode: String, onDismiss: () -> Unit, toast: (String) -> Unit) {
    val refund = mode == "refund"
    var amount by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(Pay.CASH) }
    var note by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    val amt = amount.toDoubleOrNull() ?: 0.0
    WideAlertDialog(width = 900, 
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "تأكيد", onClick = {
                val e = if (refund) store.adjustCredit(c.id, amt, user, note) else store.addAdvance(c.id, amt, method, user)
                if (e != null) err = e else { toast(if (refund) "اتصرف ${money(amt)} ج.م من رصيد ${c.name}" else "اتضاف ${money(amt)} ج.م رصيد لـ${c.name}"); onDismiss() }
            }, enabled = amt > 0 && (!refund || note.isNotBlank())) { Text("تأكيد", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = if (amt > 0) Pal.tealDeep else Pal.ink2) }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onDismiss) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text(if (refund) "صرف رصيد ${c.name} (فلوس بتخرج من الدرج)" else "إضافة رصيد لـ${c.name}", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(460)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text("رصيده دلوقتي ${money(store.custCredit(c.id))} ج.م", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                BigField(amount, { amount = it.filter { ch -> ch.isDigit() || ch == '.' }.take(9); err = "" }, "المبلغ", Modifier.fillMaxWidth(), height = 60, keyboardNumbers = true)
                if (refund) BigField(note, { note = it.take(80); err = "" }, "السبب (إجباري)", Modifier.fillMaxWidth(), height = 58)
                else {
                    Text("اتدفع إزاي؟ (الكاش بيدخل الدرج النهاردة، وبيتحسب التزام مش إيراد)", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                        Chip("الدرج (كاش)", method == Pay.CASH, { method = Pay.CASH })
                        store.enabledMethods().filter { !Pay.isCash(it) }.forEach { m -> Chip(Pay.label(m), method == m, { method = m }) }
                    }
                }
                if (err.isNotEmpty()) Text(err, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
    )
}

@Composable
private fun StatementDialog(store: Store, c: Customer, onDismiss: () -> Unit) {
    val lines = store.statement(c.id)
    val bal = store.balanceOf(c.id)
    WideAlertDialog(width = 900, 
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(tip = "تمام", onClick = onDismiss) { Text("تمام", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
        title = { Text("كشف حساب ${c.name}", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(560)), verticalArrangement = Arrangement.spacedBy(dp(6))) {
                Text(if (bal > 0.009) "عليه ${money(bal)} ج.م" else if (bal < -0.009) "له رصيد ${money(-bal)} ج.م" else "الحساب مقفول", color = if (bal < -0.009) Pal.tealDeep else Pal.amber, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                ScrollCol(Modifier.heightIn(max = dp(380)), verticalArrangement = Arrangement.spacedBy(dp(4))) {
                    if (lines.isEmpty()) Text("مفيش حركات", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    lines.asReversed().forEach { l ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(l.text, color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text(l.ts.replace("T", " ").take(16), color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                            }
                            Text((if (l.amount > 0) "عليه " else "له ") + money(Math.abs(l.amount)), color = if (l.amount > 0) Pal.amber else Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                            Spacer(Modifier.width(dp(12)))
                            Text((if (l.running > 0.009) "عليه " else if (l.running < -0.009) "له " else "") + money(Math.abs(l.running)), color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.width(dp(110)))
                        }
                    }
                }
                Text("العمود الأخير هو الرصيد بعد كل حركة", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
            }
        }
    )
}

/** سطر مرقّم في شرح «إزاي الآجل بيشتغل» */
@Composable
private fun HowRow(n: Int, text: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(dp(28)).clip(RoundedCornerShape(dp(14))).background(Pal.sand), contentAlignment = Alignment.Center) {
            Text("$n", color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Head)
        }
        Spacer(Modifier.width(dp(10)))
        Text(text, color = Pal.ink, fontSize = fs(17), fontFamily = Body, modifier = Modifier.weight(1f))
    }
}
