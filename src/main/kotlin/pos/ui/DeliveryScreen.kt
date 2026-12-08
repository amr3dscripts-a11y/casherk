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
    var filter by remember { mutableStateOf("all") }
    val all = store.deliveriesLive()
    val shown = if (filter == "all") all else all.filter { it.status == filter }
    Column(Modifier.fillMaxSize().padding(dp(16))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("طلبات التوصيل", color = Pal.ink, fontSize = fs(28), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.weight(1f))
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
                Chip("اتسلم", false, { toast(store.setDeliveryStatus(o.id, "delivered", user, rep) ?: "الطلب اتسلم") })
                Chip("مرتجع", false, { toast(store.setDeliveryStatus(o.id, "returned", user, rep) ?: "الطلب رجع، ورسوم التوصيل بتتحصل عليه") })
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
    var fee by remember { mutableStateOf("") }
    var rep by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var prepaid by remember { mutableStateOf(false) }
    var method by remember { mutableStateOf("كاش") }
    val sub = amount.toDoubleOrNull() ?: 0.0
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
                        note = note.trim()
                    ), user
                )
                toast("اتسجل طلب توصيل رقم " + made.no)
                onClose()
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
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(amount, { v -> amount = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "مبلغ الطلب", Modifier.width(dp(220)), height = 56, keyboardNumbers = true)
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
