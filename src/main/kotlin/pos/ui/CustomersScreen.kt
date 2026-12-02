package pos.ui

import androidx.compose.foundation.BorderStroke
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

@Composable
fun CustomersScreen(store: Store, user: User, toast: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    var onlyOwing by remember { mutableStateOf(true) }
    var edit by remember { mutableStateOf<Customer?>(null) }
    var adding by remember { mutableStateOf(false) }
    var collecting by remember { mutableStateOf<Customer?>(null) }
    val all = store.db.customers
    val list = all.filter { (!onlyOwing || Math.abs(store.balanceOf(it.id)) > 0.009) && (q.isBlank() || it.name.contains(q.trim()) || it.phone.contains(q.trim())) }
        .sortedByDescending { store.balanceOf(it.id) }
    val owingCount = all.count { store.balanceOf(it.id) > 0.009 }
    val shownCount = all.count { Math.abs(store.balanceOf(it.id)) > 0.009 }

    Column(Modifier.fillMaxSize().padding(dp(26)), verticalArrangement = Arrangement.spacedBy(dp(14))) {
        ScreenHeader("العملاء (الآجل)", "اللي بيشتروا بالآجل وبيسدّدوا بعدين") {
            PrimaryBtn("+ عميل جديد", { adding = true }, Modifier.width(dp(190)), height = 56)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
            StatCard("إجمالي اللي على العملاء", "${money(store.totalOwed())} ج.م", "$owingCount عميل عليهم فلوس", Modifier.weight(1f), if (owingCount > 0) Pal.amber else Pal.ink)
            StatCard("اتحصّل النهاردة", "${money(store.collectionsOf().sumOf { it.amount })} ج.م", "${store.collectionsOf().size} عملية", Modifier.weight(1f), Pal.tealDeep)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
            BigField(q, { q = it }, "ابحث بالاسم أو التليفون…", Modifier.weight(1f), height = 56)
            Chip("عليهم فلوس", onlyOwing, { onlyOwing = true }, badge = shownCount.toString())
            Chip("كل العملاء", !onlyOwing, { onlyOwing = false }, badge = all.size.toString())
        }
        ScrollCol(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dp(8))) {
            if (list.isEmpty()) {
                Text(if (all.isEmpty()) "مفيش عملاء لسه. اضغط «+ عميل جديد» أو ضيفه وقت البيع الآجل." else "مفيش حد عليه فلوس.", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
            }
            list.forEach { c ->
                val bal = store.balanceOf(c.id)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.white)
                        .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12))).padding(dp(14)),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(c.name, color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body)
                        val sub = listOf(c.phone, if (c.limit > 0) "الحد ${money(c.limit)}" else "").filter { it.isNotBlank() }.joinToString(" · ")
                        if (sub.isNotEmpty()) Text(sub, color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    }
                    Text(if (bal > 0.009) "${money(bal)} ج.م" else if (bal < -0.009) "له ${money(-bal)} ج.م" else "مفيش", color = if (bal > 0.009) Pal.amber else if (bal < -0.009) Pal.tealDeep else Pal.ink2, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                    if (bal > 0.009) {
                        PrimaryBtn("تحصيل", { collecting = c }, Modifier.width(dp(110)), color = Pal.tealBtn, height = 48)
                        if (c.phone.isNotBlank()) GhostBtn("تذكير واتساب", { remind(store, c, toast) }, Modifier.width(dp(150)), height = 48)
                    }
                    if (user.role == "manager") GhostBtn("باركود", {
                        val code = store.ensureCustomerBarcode(c.id)
                        try {
                            val dir = java.io.File(System.getProperty("user.home"), "Documents/Casherk")
                            val f = CustomerBarcode.save(CustomerBarcode.render(c.name, code, store.db.settings.shopName), dir, "barcode-${code}.png")
                            toast("اتحفظت صورة الباركود $code في ${dir.path}")
                            try { java.awt.Desktop.getDesktop().open(dir) } catch (_: Throwable) {}
                        } catch (_: Throwable) { toast("معرفتش أحفظ صورة الباركود") }
                    }, Modifier.width(dp(110)), height = 48)
                    GhostBtn("تعديل", { edit = c }, Modifier.width(dp(96)), height = 48)
                }
            }
        }
    }
    if (adding || edit != null) CustomerDialog(store, edit, { adding = false; edit = null }, toast)
    collecting?.let { c -> CollectDialog(store, c, user, { collecting = null }, toast) }
}

@Composable
private fun CustomerDialog(store: Store, c: Customer?, onDismiss: () -> Unit, toast: (String) -> Unit) {
    var name by remember { mutableStateOf(c?.name ?: "") }
    var phone by remember { mutableStateOf(c?.phone ?: "") }
    var limit by remember { mutableStateOf(c?.limit?.takeIf { it > 0 }?.let { money(it).replace(",", "") } ?: "") }
    var err by remember { mutableStateOf("") }
    AlertDialog(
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
    val amt = amount.toDoubleOrNull() ?: 0.0
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "تأكيد التحصيل", onClick = {
                val e = store.collect(c.id, amt, method, user)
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
                if (amt > bal + 0.009 && amt > 0) Text("الزيادة ${money(amt - bal.coerceAtLeast(0.0))} ج.م هتتحفظ رصيد للعميل", color = Pal.tealDeep, fontSize = fs(16), fontFamily = Body)
                if (amt > 0 && amt <= bal) Text("هيفضل عليه ${money(bal - amt)} ج.م", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Text("اتدفع إزاي؟", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Chip("الدرج (كاش)", method == Pay.CASH, { method = Pay.CASH })
                    store.enabledMethods().filter { !Pay.isCash(it) }.forEach { m -> Chip(Pay.label(m), method == m, { method = m }) }
                }
                if (err.isNotEmpty()) Text(err, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
    )
}
