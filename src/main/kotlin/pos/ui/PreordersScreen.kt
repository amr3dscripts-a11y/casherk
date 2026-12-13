package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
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

/** حالات الطلب المسبق: جديد ← تحت التنفيذ ← جاهز ← اتسلم */
val PreorderStatuses = listOf("new" to "جديد", "working" to "تحت التنفيذ", "ready" to "جاهز", "delivered" to "اتسلم")
fun preorderStatusLabel(k: String): String = PreorderStatuses.firstOrNull { it.first == k }?.second ?: k

private fun specLine(l: PreorderLine): String = listOfNotNull(
    l.size.takeIf { it.isNotBlank() }?.let { "مقاس $it" },
    if (l.layers > 0) "${l.layers} طبقات" else null,
    l.flavor.takeIf { it.isNotBlank() },
    l.writing.takeIf { it.isNotBlank() }?.let { "كتابة: $it" },
    l.photo.takeIf { it.isNotBlank() }?.let { "صورة: $it" }
).joinToString(" · ")

/** شاشة الطلبات المسبقة (حلويات): كل طلب بميعاده ومواصفاته وعربونه، ومن هنا بتتحرك حالته */
@Composable
fun PreordersScreen(store: Store, user: User, toast: (String) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var cancelId by remember { mutableStateOf(0L) }
    var deliverId by remember { mutableStateOf(0L) }
    val list = store.preordersLive()
    Column(Modifier.fillMaxSize().padding(dp(16))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("الطلبات المسبقة", color = Pal.ink, fontSize = fs(28), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.weight(1f))
            PrimaryBtn("طلب جديد +", { adding = true }, Modifier.width(dp(240)), height = 56)
        }
        Spacer(Modifier.height(dp(4)))
        Text("مرتبة بميعاد التسليم. العربون بيتسجل على الطلب، والباقي بيتحصّل يوم التسليم.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
        Spacer(Modifier.height(dp(14)))
        if (list.isEmpty()) {
            CardBox(Modifier.fillMaxWidth()) {
                Text("مفيش طلبات مسبقة لسه. اضغط «طلب جديد +» واكتب العميل والميعاد ومواصفات التورتة أو الحلويات.", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
            }
        } else Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(12))) {
            list.forEach { p -> PreorderCard(store, p, user, toast, onCancel = { cancelId = p.id }, onDeliver = { deliverId = p.id }) }
        }
    }
    if (adding) NewPreorderDialog(store, user, toast) { adding = false }
    if (cancelId > 0L) CancelPreorderDialog(store, cancelId, user, toast) { cancelId = 0L }
    if (deliverId > 0L) DeliverPreorderDialog(store, deliverId, user, toast) { deliverId = 0L }
}

@Composable
private fun PreorderCard(store: Store, p: Preorder, user: User, toast: (String) -> Unit, onCancel: () -> Unit, onDeliver: () -> Unit) {
    CardBox(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(p.customer, color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Body)
                Text("تسليم " + fmtDate(p.dueDate) + " — " + p.dueTime + (if (p.phone.isNotBlank()) " · " + p.phone else ""), color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
            }
            Box(Modifier.clip(RoundedCornerShape(dp(10))).background(if (p.status == "ready") Pal.tealSoft else Pal.hair).padding(horizontal = dp(14), vertical = dp(8))) {
                Text(preorderStatusLabel(p.status), color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
        Spacer(Modifier.height(dp(10)))
        p.lines.forEach { l ->
            val spec = specLine(l)
            Text("• " + l.name + " × " + money(l.qty) + " — " + money(l.price * l.qty) + " ج.م" + (if (spec.isNotBlank()) "\n     " + spec else ""), color = Pal.ink, fontSize = fs(17), fontFamily = Body)
        }
        if (p.note.isNotBlank()) {
            Spacer(Modifier.height(dp(6)))
            Text("ملاحظة: " + p.note, color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
        }
        Spacer(Modifier.height(dp(10)))
        val rest = store.preorderRest(p)
        Text("الإجمالي " + money(p.total) + " ج.م · العربون " + money(p.deposit) + " ج.م" + (if (p.collected > 0.004) " · اتحصّل " + money(p.collected) + " ج.م" else "") + " · " + (if (rest > 0.004) "متبقي " + money(rest) + " ج.م" else "خلص") + "", color = if (rest > 0.004) Pal.red else Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
        Spacer(Modifier.height(dp(10)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
            if (p.status == "new") Chip("تحت التنفيذ", false, { val e = store.setPreorderStatus(p.id, "working", user); toast(e ?: "الطلب بقى تحت التنفيذ") })
            if (p.status == "working") Chip("جاهز", false, { val e = store.setPreorderStatus(p.id, "ready", user); toast(e ?: "الطلب جاهز للاستلام") })
            if (p.status == "ready") Chip("اتسلم", false, onDeliver)
            if (p.status == "delivered" && store.preorderRest(p) > 0.004) Chip("حصّل متبقي " + money(store.preorderRest(p)), false, onDeliver)
            Chip("توصيل", false, {
                val d = store.addPreorderDelivery(p, 0.0, "", user)
                val why = store.writeBlockReason() ?: store.writeFailed()
                if (d.no <= 0 || why != null) toast(why ?: "طلب التوصيل ماتعملش — حاول تاني")
                else toast("اتعمل طلب توصيل رقم " + d.no + " — ظبط الرسوم من تاب التوصيل")
            })
            Chip("إلغاء", false, onCancel)
            Spacer(Modifier.weight(1f))
            Text("طلب رقم " + p.id + (if (p.byName.isNotBlank()) " · " + p.byName else ""), color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
        }
    }
}

@Composable
private fun NewPreorderDialog(store: Store, user: User, toast: (String) -> Unit, onClose: () -> Unit) {
    var customer by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf(today()) }
    var dueTime by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var dep by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(Pay.CASH) }
    var err by remember { mutableStateOf("") }
    var lines by remember { mutableStateOf(listOf<PreorderLine>()) }
    val items = store.db.items.filter { it.name.isNotBlank() }.sortedBy { it.name }.take(24)
    WideAlertDialog(width = 1000, maxHeight = 800,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            PrimaryBtn("احفظ الطلب", {
                val e = store.addPreorder(customer, phone, dueDate, dueTime, lines, dep.toDoubleOrNull() ?: 0.0, method, note, user)
                if (e != null) err = e else { toast("الطلب اتسجل — " + customer); onClose() }
            }, Modifier.width(dp(300)), height = 56)
        },
        dismissButton = { TextButton(onClick = onClose) { Text("رجوع", fontSize = fs(19), fontFamily = Body) } },
        title = { Text("طلب مسبق جديد", fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(940)).heightIn(max = dp(660)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(customer, { customer = it }, "اسم العميل", Modifier.weight(1f), height = 56)
                    BigField(phone, { phone = it.filter { c -> c.isDigit() }.take(15) }, "تليفون", Modifier.width(dp(220)), height = 56, keyboardNumbers = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(fmtDate(dueDate), { dueDate = toIsoDate(it.take(10)) }, "تاريخ التسليم", Modifier.width(dp(220)), height = 56)
                    BigField(dueTime, { dueTime = it.take(5) }, "ساعة التسليم", Modifier.width(dp(260)), height = 56)
                    Text("مثال 18:00", color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.align(Alignment.CenterVertically))
                }
                Text("الأصناف", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    items.forEach { it0 ->
                        Chip(it0.name, false, {
                            lines = lines + PreorderLine(it0.id, it0.name, 1.0, "piece", it0.salePrice)
                        })
                    }
                }
                lines.forEachIndexed { i, l ->
                    CardBox(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(l.name, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Spacer(Modifier.weight(1f))
                            Text(money(l.price * l.qty) + " ج.م", color = Pal.ink, fontSize = fs(18), fontFamily = Body)
                            Spacer(Modifier.width(dp(10)))
                            Chip("امسح", false, { lines = lines.filterIndexed { j, _ -> j != i } })
                        }
                        Spacer(Modifier.height(dp(8)))
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            BigField(plainNum(l.qty), { v -> val p = parseNum(v); val q = p.value; if (q == null) err = "الكمية «${v.trim()}» مش مفهومة — اكتبها بنقطة عشرية، مثلاً 1.5" else { err = p.note; lines = lines.mapIndexed { j, x -> if (j == i) x.copy(qty = q) else x } } }, "الكمية", Modifier.width(dp(120)), height = 52, keyboardNumbers = true)
                            BigField(plainNum(l.price), { v -> val p = parseNum(v); val q = p.value; if (q == null) err = "السعر «${v.trim()}» مش مفهوم — اكتبه بنقطة عشرية، مثلاً 12.50" else { err = p.note; lines = lines.mapIndexed { j, x -> if (j == i) x.copy(price = q) else x } } }, "السعر", Modifier.width(dp(140)), height = 52, keyboardNumbers = true)
                            BigField(l.size, { v -> lines = lines.mapIndexed { j, x -> if (j == i) x.copy(size = v.take(20)) else x } }, "المقاس", Modifier.width(dp(150)), height = 52)
                            BigField(if (l.layers > 0) l.layers.toString() else "", { v -> lines = lines.mapIndexed { j, x -> if (j == i) x.copy(layers = v.filter { c -> c.isDigit() }.take(2).toIntOrNull() ?: 0) else x } }, "طبقات", Modifier.width(dp(110)), height = 52, keyboardNumbers = true)
                        }
                        Spacer(Modifier.height(dp(8)))
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            BigField(l.flavor, { v -> lines = lines.mapIndexed { j, x -> if (j == i) x.copy(flavor = v.take(30)) else x } }, "النكهة", Modifier.weight(1f), height = 52)
                            BigField(l.writing, { v -> lines = lines.mapIndexed { j, x -> if (j == i) x.copy(writing = v.take(40)) else x } }, "الكتابة على التورتة", Modifier.weight(1f), height = 52)
                            BigField(l.photo, { v -> lines = lines.mapIndexed { j, x -> if (j == i) x.copy(photo = v.take(40)) else x } }, "صورة مرجعية (وصف/رابط)", Modifier.weight(1f), height = 52)
                        }
                    }
                }
                Spacer(Modifier.height(dp(6)))
                Text("العربون", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(dep, { v -> dep = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "العربون", Modifier.width(dp(180)), height = 56, keyboardNumbers = true)
                    Pay.all.forEach { k -> Chip(Pay.label(k), method == k, { method = k }) }
                    Spacer(Modifier.weight(1f))
                    Text("الإجمالي " + money(store.preorderTotal(lines)) + " ج.م", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                BigField(note, { note = it.take(120) }, "ملاحظة على الطلب", Modifier.fillMaxWidth(), height = 56)
                if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        })
}

@Composable
private fun CancelPreorderDialog(store: Store, id: Long, user: User, toast: (String) -> Unit, onClose: () -> Unit) {
    var reason by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    val p = store.db.preorders.firstOrNull { it.id == id }
    WideAlertDialog(width = 700, maxHeight = 420,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            PrimaryBtn("الغي الطلب", {
                val e = store.cancelPreorder(id, reason, user)
                if (e != null) err = e else { toast("الطلب اتلغى"); onClose() }
            }, Modifier.width(dp(240)), height = 56)
        },
        dismissButton = { TextButton(onClick = onClose) { Text("رجوع", fontSize = fs(19), fontFamily = Body) } },
        title = { Text("إلغاء طلب مسبق", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text((p?.customer ?: "") + " — عربون " + money(p?.deposit ?: 0.0) + " ج.م", color = Pal.ink, fontSize = fs(18), fontFamily = Body)
                Text("السبب إلزامي، ولو العربون كاش بيرجع من الدرج بمصروف مسمّى.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                BigField(reason, { reason = it.take(80) }, "سبب الإلغاء", Modifier.fillMaxWidth(), height = 56)
                if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        })
}

/** تسليم/تحصيل طلب مسبق: تحصيل كامل أو جزئي بفاتورة حقيقية وقيد في الدرج والتقرير في نفس اللحظة.
 *  المتبقي بيفضل ظاهر على الطلب، والطلب مايتقفلش كأنه خلص إلا لو التحصيل غطّى المبلغ أو الكاشير أكّد إن الباقي هيتحصّل بعدين. */
@Composable
private fun DeliverPreorderDialog(store: Store, id: Long, user: User, toast: (String) -> Unit, onClose: () -> Unit) {
    val p0 = store.db.preorders.firstOrNull { it.id == id }
    if (p0 == null) { onClose(); return }
    val rest0 = store.preorderRest(p0)
    var amt by remember { mutableStateOf(if (rest0 % 1.0 == 0.0) rest0.toInt().toString() else rest0.toString()) }
    var method by remember { mutableStateOf(Pay.CASH) }
    var later by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    val p = store.db.preorders.firstOrNull { it.id == id } ?: p0
    val rest = store.preorderRest(p)
    val amount = Math.round((amt.toDoubleOrNull() ?: 0.0) * 100.0) / 100.0
    val left = Math.round((rest - amount).coerceAtLeast(0.0) * 100.0) / 100.0
    val canGo = amount > 0.004 && amount <= rest + 0.005 && (left <= 0.004 || later)
    WideAlertDialog(width = 760, maxHeight = 560,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            PrimaryBtn(if (rest <= 0.004) "اقفل الطلب" else "حصّل " + money(amount) + " ج.م", {
                if (rest <= 0.004) {
                    val (_, e) = store.collectPreorderBalance(id, 0.0, method, user, true)
                    if (e != null) err = e else { toast("الطلب اتقفل — مفيش متبقي"); onClose() }
                } else {
                    val (inv, e) = store.collectPreorderBalance(id, amount, method, user, later)
                    if (e != null) err = e
                    else {
                        toast("اتحصّل " + money(amount) + " ج.م — فاتورة رقم " + inv + (if (left > 0.004) " · متبقي " + money(left) + " ج.م على الطلب" else ""))
                        onClose()
                    }
                }
            }, Modifier.width(dp(340)), height = 56, enabled = rest <= 0.004 || canGo)
        },
        dismissButton = { TextButton(onClick = onClose) { Text("رجوع", fontSize = fs(19), fontFamily = Body) } },
        title = { Text("تسليم طلب مسبق رقم " + p.id, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text(p.customer + (if (p.phone.isNotBlank()) " · " + p.phone else "") + " · تسليم " + fmtDate(p.dueDate) + " " + p.dueTime, color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                Text("الإجمالي " + money(p.total) + " · العربون " + money(p.deposit) + (if (p.collected > 0.004) " · اتحصّل قبل كده " + money(p.collected) else "") + " · المتبقي " + money(rest) + " ج.م", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                if (rest <= 0.004) {
                    Text("مفيش متبقي — الطلب هيتقفل من غير أي حركة فلوس.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                        BigField(amt, { v -> amt = v.filter { c -> c.isDigit() || c == '.' }.take(9); err = "" }, "المبلغ المتحصّل", Modifier.width(dp(260)), height = 56, keyboardNumbers = true)
                        Text(if (left > 0.004) "متبقي بعد التحصيل " + money(left) + " ج.م" else "بيسدد المتبقي كله", color = if (left > 0.004) Pal.red else Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                    Text("طريقة التحصيل", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Pay.all.forEach { k -> Chip(Pay.label(k), method == k, { method = k; err = "" }) }
                    }
                    if (left > 0.004) {
                        Chip("الباقي هيتحصّل بعدين — الطلب يتقفل", later, { later = !later; err = "" })
                        Text("لو مااخترتش، الطلب بيفضل مفتوح والمتبقي ظاهر عليه لحد ما يتحصّل من نفس الشاشة.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    }
                    Text("المبلغ هيتسجل في الدرج والتقرير في نفس اللحظة، والفاتورة بتتربط بالطلب.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                }
                if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        })
}
