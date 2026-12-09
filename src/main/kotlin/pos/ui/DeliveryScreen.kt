package pos.ui

import androidx.compose.foundation.background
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
import pos.data.*

/**
 * طلبات التوصيل: شاشة لوحدها (السوبر ماركت بيشتغل منها، مش من شاشة الكاشير).
 * كل طلب بعنوانه ورسومه (بند منفصل) ومندوبه وحالته، ومن هنا بتتحرك الحالة.
 */
@Composable
fun DeliveryScreen(store: Store, user: User, toast: (String) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var areas by remember { mutableStateOf(false) }
    var repRep by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("all") }
    val all = store.deliveriesLive()
    val shown = if (filter == "all") all else all.filter { it.status == filter }
    Column(Modifier.fillMaxSize().padding(dp(16))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("طلبات التوصيل", color = Pal.ink, fontSize = fs(28), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.weight(1f))
            GhostBtn("أسعار المناطق", { areas = true }, Modifier.width(dp(200)), height = 56)
            Spacer(Modifier.width(dp(10)))
            GhostBtn("تقرير المناديب", { repRep = true }, Modifier.width(dp(200)), height = 56)
            Spacer(Modifier.width(dp(10)))
            PrimaryBtn("طلب توصيل +", { adding = true }, Modifier.width(dp(250)), height = 56)
        }
        Spacer(Modifier.height(dp(4)))
        Text("الرسوم بند منفصل على الطلب، الكاشير بيكتبها وبتقدر تبقى صفر. الاقتراح بييجي من سعر المنطقة لو مسجل.",
            color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
        val todayR = store.deliveryReport(today(), today())
        Spacer(Modifier.height(dp(6)))
        Text("النهاردة: " + todayR.count + " طلب · اتسلم " + todayR.delivered + " · مرتجع " + todayR.returned +
             " · رسوم محصلة " + money(todayR.fees) + " ج.م",
            color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
        val cash = store.repCash()
        if (cash.isNotEmpty()) {
            Spacer(Modifier.height(dp(10)))
            CardBox(Modifier.fillMaxWidth()) {
                Text("درج المناديب — تحصيل عند الاستلام، بيتقفل مع وردية المندوب",
                    color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                Spacer(Modifier.height(dp(8)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    cash.forEach { (rep, amount) ->
                        Chip(rep + ": " + money(amount) + " ج.م — اقفل الدرج", false, { toast(store.settleRepCash(rep, user)) })
                    }
                }
            }
        }
        Spacer(Modifier.height(dp(12)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
            Chip("الكل (" + all.size + ")", filter == "all", { filter = "all" })
            store.deliveryStatuses.forEach { s ->
                val n = all.count { it.status == s }
                Chip(store.deliveryStatusLabel(s) + (if (n > 0) " (" + n + ")" else ""), filter == s, { filter = s })
            }
        }
        Spacer(Modifier.height(dp(14)))
        if (shown.isEmpty()) {
            CardBox(Modifier.fillMaxWidth()) {
                Text(if (all.isEmpty()) "مفيش طلبات توصيل لسه. اضغط «طلب توصيل +» واكتب العميل وعنوانه والرسوم."
                     else "مفيش طلبات في القسم ده.",
                    color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
            }
        } else Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(12))) {
            shown.forEach { o -> DeliveryCard(store, o, user, toast) }
        }
    }
    if (adding) NewDeliveryDialog(store, user, toast) { adding = false }
    if (areas) AreaFeesDialog(store, toast) { areas = false }
    if (repRep) RepStatsDialog(store) { repRep = false }
}

@Composable
private fun DeliveryCard(store: Store, o: DeliveryOrder, user: User, toast: (String) -> Unit) {
    var rep by remember(o.id) { mutableStateOf(o.repName) }
    CardBox(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("طلب رقم " + o.no + " · " + o.customerName, color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Body)
                val addr = listOf(o.address.governorate, o.address.area, o.address.street, o.address.landmark)
                    .filter { it.isNotBlank() }.joinToString("، ")
                Text((if (addr.isBlank()) "من غير عنوان" else addr) + (if (o.address.phone.isNotBlank()) " · " + o.address.phone else ""),
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
            }
            Box(Modifier.clip(RoundedCornerShape(dp(10)))
                .background(if (o.status == "delivered") Pal.tealSoft else if (o.status == "returned") Pal.red.copy(alpha = 0.12f) else Pal.hair)
                .padding(horizontal = dp(14), vertical = dp(8))) {
                Text(store.deliveryStatusLabel(o.status), color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
        Spacer(Modifier.height(dp(10)))
        Text("المبلغ " + money(o.subtotal) + " + توصيل " + money(o.fee) + " = " + money(o.total) + " ج.م" +
             (if (o.payment == "prepaid") " · مدفوع مقدمًا" + (if (o.prepaidMethod.isNotBlank()) " (" + o.prepaidMethod + ")" else "")
              else " · تحصيل عند الاستلام"),
            color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
        val times = listOfNotNull(
            o.createdAt.takeIf { it.isNotBlank() }?.let { "اتعمل " + fmtTime(it) },
            o.outAt.takeIf { it.isNotBlank() }?.let { "خرج " + fmtTime(it) },
            o.deliveredAt.takeIf { it.isNotBlank() }?.let { "اتسلم " + fmtTime(it) },
            o.returnedAt.takeIf { it.isNotBlank() }?.let { "رجع " + fmtTime(it) }
        ).joinToString(" · ")
        if (times.isNotBlank()) {
            Spacer(Modifier.height(dp(4)))
            Text(times, color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        }
        if (o.dueAt.isNotBlank()) {
            Spacer(Modifier.height(dp(4)))
            Text("ميعاد التسليم " + fmtDate(o.dueAt.take(10)) + " الساعة " + fmtTime(o.dueAt), color = Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
        }
        if (o.repName.isNotBlank()) {
            Spacer(Modifier.height(dp(4)))
            Text("المندوب: " + o.repName, color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
        }
        if (o.note.isNotBlank()) {
            Spacer(Modifier.height(dp(4)))
            Text("ملاحظة: " + o.note, color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
        }
        if (o.open) {
            Spacer(Modifier.height(dp(10)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                BigField(rep, { v -> rep = v.take(30) }, "المندوب أو العربية", Modifier.width(dp(260)), height = 48)
                if (o.status == "new") Chip("جاهز", false, { toast(store.setDeliveryStatus(o.id, "ready", user, rep) ?: "الطلب بقى جاهز") })
                if (o.status != "onway") Chip("في الطريق", false, { toast(store.setDeliveryStatus(o.id, "onway", user, rep) ?: "الطلب خرج مع المندوب") })
                if (o.items.isNotEmpty() && !o.dispatched) Chip("خرجت البضاعة", false, {
                    val e = store.dispatchDeliveryStock(o.id, user)
                    toast(e ?: "البضاعة بقت «في الطريق» لحد التوقيع")
                })
                Chip("اتسلم", false, {
                    val e = store.setDeliveryStatus(o.id, "delivered", user, rep)
                    if (e != null) toast(e) else {
                        val se = if (o.dispatched && !o.stockSettled) store.settleDeliveryStock(o.id, user) else null
                        toast(se ?: "الطلب اتسلم")
                    }
                })
                Chip("مرتجع", false, {
                    val e = store.setDeliveryStatus(o.id, "returned", user, rep)
                    if (e != null) toast(e) else {
                        val se = if (o.dispatched && !o.stockSettled) store.returnDeliveryStock(o.id, user) else null
                        toast(se ?: "الطلب رجع، ورسوم التوصيل بتتحصل عليه")
                    }
                })
            }
        } else {
            Spacer(Modifier.height(dp(6)))
            Text(if (o.status == "delivered") "الطلب مقفول: اتسلم" else "الطلب مقفول: مرتجع", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        }
    }
}

@Composable
private fun NewDeliveryDialog(store: Store, user: User, toast: (String) -> Unit, onClose: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var gov by remember { mutableStateOf("") }
    var area by remember { mutableStateOf("") }
    var street by remember { mutableStateOf("") }
    var landmark by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var lines by remember { mutableStateOf(listOf<SaleLine>()) }
    var q by remember { mutableStateOf("") }
    var fee by remember { mutableStateOf("") }
    var rep by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var prepaid by remember { mutableStateOf(false) }
    var method by remember { mutableStateOf("كاش") }
    val linesTotal = Math.round(lines.sumOf { it.total } * 100.0) / 100.0
    val sub = if (lines.isEmpty()) (amount.toDoubleOrNull() ?: 0.0) else linesTotal
    val f = fee.toDoubleOrNull() ?: 0.0
    val suggest = store.deliverySuggest(area.trim())
    WideAlertDialog(width = 780,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "حفظ", onClick = {
                if (name.isBlank()) { toast("اكتب اسم العميل"); return@TextButton }
                val made = store.addDelivery(
                    DeliveryOrder(
                        customerName = name.trim(),
                        address = DeliveryAddress(gov.trim(), area.trim(), street.trim(), landmark.trim(), phone.trim()),
                        fee = f.coerceAtLeast(0.0),
                        repName = rep.trim(),
                        payment = if (prepaid) "prepaid" else "cod",
                        prepaidMethod = if (prepaid) method.trim() else "",
                        subtotal = sub.coerceAtLeast(0.0),
                        items = lines,
                        note = note.trim()
                    ), user
                )
                val why = store.writeBlockReason() ?: store.writeFailed()
                if (made.no <= 0 || why != null) toast(why ?: "طلب التوصيل ماتسجلش — حاول تاني")
                else { toast("اتسجل طلب توصيل رقم " + made.no); onClose() }
            }) { Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text("طلب توصيل جديد", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(710)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(name, { v -> name = v.take(40) }, "اسم العميل", Modifier.weight(1f), height = 56)
                    BigField(phone, { v -> phone = v.filter { c -> c.isDigit() || c == '+' || c == ' ' }.take(15) }, "التليفون", Modifier.width(dp(220)), height = 56, keyboardNumbers = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(gov, { v -> gov = v.take(25) }, "المحافظة", Modifier.weight(1f), height = 56)
                    BigField(area, { v -> area = v.take(25) }, "المنطقة", Modifier.weight(1f), height = 56)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(street, { v -> street = v.take(50) }, "الشارع", Modifier.weight(1f), height = 56)
                    BigField(landmark, { v -> landmark = v.take(40) }, "علامة مميزة", Modifier.weight(1f), height = 56)
                }
                Text("أصناف الطلب (للجملة والتوصيل بالبضاعة) — اختار من المخزن:", color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                BigField(q, { v -> q = v.take(30) }, "ابحث باسم الصنف أو امسح الباركود", Modifier.fillMaxWidth(), height = 52)
                if (q.isNotBlank()) {
                    val found = searchItems(store.liveItems, q, 8)
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        found.forEach { it0 ->
                            GhostBtn(it0.name + " · " + money(it0.salePrice), {
                                lines = lines + SaleLine(itemId = it0.id, name = it0.name, price = it0.salePrice, qty = 1,
                                    unit = 1, scale = it0.scale, unitWord = it0.unitWord, cost = it0.buyPrice)
                                q = ""
                            }, Modifier.width(dp(230)), height = 46)
                        }
                    }
                }
                lines.forEachIndexed { i, l ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Text(l.name + " × " + l.qty + " — " + money(l.total) + " ج.م", color = Pal.ink, fontSize = fs(17), fontFamily = Body, modifier = Modifier.weight(1f))
                        GhostBtn("✕", { lines = lines.toMutableList().also { it.removeAt(i) } }, Modifier.width(dp(48)), height = 44, tint = Pal.red)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(amount, { v -> amount = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "مبلغ الطلب (لو مفيش أصناف)", Modifier.width(dp(250)), height = 56, keyboardNumbers = true)
                    BigField(fee, { v -> fee = v.filter { c -> c.isDigit() || c == '.' }.take(7) }, "رسوم التوصيل", Modifier.width(dp(220)), height = 56, keyboardNumbers = true)
                    Text("الإجمالي " + money(sub + f) + " ج.م", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                }
                if (suggest > 0) Text("سعر المنطقة المقترح: " + money(suggest) + " ج.م — تقدر تغيّره أو تخليه صفر.",
                    color = Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(rep, { v -> rep = v.take(30) }, "المندوب أو العربية", Modifier.width(dp(260)), height = 56)
                    Chip(if (prepaid) "مدفوع مقدمًا" else "تحصيل عند الاستلام", prepaid, { prepaid = !prepaid })
                    if (prepaid) BigField(method, { v -> method = v.take(20) }, "طريقة الدفع", Modifier.width(dp(200)), height = 56)
                }
                BigField(note, { v -> note = v.take(80) }, "ملاحظة (اختياري)", Modifier.fillMaxWidth(), height = 56)
            }
        }
    )
}

/** أسعار المناطق: اقتراح بيتعرض للكاشير — المدير بيحدده، والكاشير بيغيّره أو يخليه صفر */
@Composable
private fun AreaFeesDialog(store: Store, toast: (String) -> Unit, onClose: () -> Unit) {
    var rows by remember { mutableStateOf(store.db.settings.deliveryAreaFees.toList().sortedBy { it.first }) }
    fun setRow(i: Int, a: String, f: String) {
        rows = rows.toMutableList().also { it[i] = a to (f.toDoubleOrNull() ?: 0.0) }
    }
    var newArea by remember { mutableStateOf("") }
    var newFee by remember { mutableStateOf("") }
    WideAlertDialog(width = 700,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "حفظ", onClick = {
                store.db.settings.deliveryAreaFees.keys.toList().forEach { store.removeDeliveryAreaFee(it) }
                rows.forEach { (a, f) -> if (a.isNotBlank()) store.setDeliveryAreaFee(a, f) }
                val e = store.lastWriteError()
                if (e != null) toast(e) else { toast("اتحفظت أسعار المناطق (اقتراح للكاشير)"); onClose() }
            }) { Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text("أسعار التوصيل للمناطق", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(630)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("ده اقتراح بس: لما الكاشير يكتب اسم المنطقة، السعر بيظهر جنب خانة الرسوم وهو حر يغيّره أو يخليه صفر.",
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                rows.forEachIndexed { i, r ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        BigField(r.first, { v -> setRow(i, v.take(25), if (r.second <= 0.0) "" else money(r.second).replace(",", "")) }, "المنطقة", Modifier.weight(1f), height = 52)
                        BigField(if (r.second <= 0.0) "" else r.second.toString(), { v -> setRow(i, r.first, v.filter { c -> c.isDigit() || c == '.' }.take(7)) }, "الرسوم", Modifier.width(dp(150)), height = 52, keyboardNumbers = true)
                        GhostBtn("✕", { rows = rows.toMutableList().also { it.removeAt(i) } }, Modifier.width(dp(48)), height = 52, tint = Pal.red)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    BigField(newArea, { v -> newArea = v.take(25) }, "منطقة جديدة", Modifier.weight(1f), height = 52)
                    BigField(newFee, { v -> newFee = v.filter { c -> c.isDigit() || c == '.' }.take(7) }, "الرسوم", Modifier.width(dp(150)), height = 52, keyboardNumbers = true)
                    GhostBtn("أضف", {
                        if (newArea.isNotBlank()) {
                            rows = rows + (newArea.trim() to (newFee.toDoubleOrNull() ?: 0.0))
                            newArea = ""; newFee = ""
                        }
                    }, Modifier.width(dp(110)), height = 52)
                }
            }
        }
    )
}

/** أداء المناديب النهاردة: المتسلم والمرتجع والرسوم لكل مندوب */
@Composable
private fun RepStatsDialog(store: Store, onClose: () -> Unit) {
    val stats = store.repStats(today(), today()).toList().sortedByDescending { it.second.fees }
    WideAlertDialog(width = 640,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.tealDeep) } },
        dismissButton = {},
        title = { Text("أداء المناديب النهاردة", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(570)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                if (stats.isEmpty()) Text("مفيش طلبات توصيل النهاردة.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                stats.forEach { (rep, st) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(rep, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                        Text("اتسلم " + st.delivered + " · مرتجع " + st.returned + " · رسوم " + money(st.fees) + " ج.م",
                            color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    }
                }
            }
        }
    )
}
