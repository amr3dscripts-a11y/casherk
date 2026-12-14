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
import androidx.compose.ui.text.style.TextOverflow
import pos.data.*

/**
 * عقود الصيانة (شاشة مدير): كل عقد بعميله وبدايته ونهايته وسعره، والتجديد بتحصيل
 * بيتسجل على فاتورة. «قرب ينتهي» على اليمين بيقول مين محتاج تجديد الأيام الجاية.
 */
@Composable
fun ContractsScreen(store: Store, user: User, toast: (String) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var renewId by remember { mutableStateOf("") }
    var shapeId by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(Pay.CASH) }
    val all = store.contractsLive()
    val due = all.filter { c -> contractStatus(c) != "ساري" }
    // الإيراد = العقود السارية بس. المنتهي بيتحسب صفر — ده رقم فلوس
    val active = all.filter { c -> contractStatus(c) != "منتهي" }
    val revenue = active.sumOf { it.price }
    Column(Modifier.fillMaxSize().padding(dp(16))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("عقود الصيانة", color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.width(dp(10)))
            Text(active.size.toString() + " عقد ساري" + (if (due.isEmpty()) "" else " · " + due.size + " محتاج تجديد") +
                 " · إيراد " + money(revenue) + " ج.م",
                 color = if (due.isEmpty()) Pal.ink2 else Pal.amber, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.weight(1f))
            PrimaryBtn("عقد جديد +", { adding = true }, Modifier.width(dp(200)), height = 52)
        }
        Spacer(Modifier.height(dp(8)))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
          val wide = maxWidth >= dp(1080)
          Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(dp(12))) {
            CardBox(Modifier.weight(1f).fillMaxHeight()) {
                Column(Modifier.fillMaxSize()) {
                    ContractHeaderRow()
                    Box(Modifier.fillMaxWidth().height(dp(1)).background(Pal.hair))
                    if (all.isEmpty()) {
                        Text("مفيش عقود مسجلة. اضغط «عقد جديد +» واكتب العميل والبداية والمدة والسعر.",
                             color = Pal.ink2, fontSize = fs(17), fontFamily = Body, modifier = Modifier.padding(dp(14)))
                    } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        all.forEach { c ->
                            ContractRow(c, { renewId = c.id }, { shapeId = c.id })
                            Box(Modifier.fillMaxWidth().height(dp(1)).background(Pal.hair))
                        }
                    }
                }
            }
            if (wide) CardBox(Modifier.width(dp(240)).fillMaxHeight()) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(6))) {
                    Text("قرب ينتهي", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    if (due.isEmpty()) Text("مفيش عقد محتاج تجديد دلوقتي.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    due.forEach { c ->
                        val days = daysLeft(c)
                        Text(c.customerName, color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body,
                             maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text((if (days < 0) "منتهي من " + (-days) + " يوم" else days.toString() + " يوم") + " · " + fmtDate(c.renewDate),
                             color = if (days < 0) Pal.red else Pal.amber, fontSize = fs(14), fontFamily = Body)
                    }
                    Spacer(Modifier.height(dp(8)))
                    Text("إيراد العقود", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Text(money(revenue) + " ج.م", color = Pal.tealDeep, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Text("مجموع أسعار " + active.size + " عقد ساري (المنتهي مش محسوب)", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                }
            }
          }
        }
    }
    if (adding) NewContractDialog(store, user, toast) { adding = false }
    if (shapeId.isNotBlank()) {
        val c = all.firstOrNull { it.id == shapeId }
        if (c == null) shapeId = "" else ContractShapeDialog(store, c, toast) { shapeId = "" }
    }
    if (renewId.isNotBlank()) {
        val c = all.firstOrNull { it.id == renewId }
        if (c == null) renewId = "" else WideAlertDialog(width = 640,
            onDismissRequest = { renewId = "" }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                PrimaryBtn("حصّل وجدد", {
                    val (err, inv) = store.renewContract(c.id, user, method)
                    if (err != null) toast(err) else { toast(if (inv > 0L) "اتجدد العقد — فاتورة رقم " + inv else "اتجدد العقد"); renewId = "" }
                }, Modifier.width(dp(200)), height = 52)
            },
            dismissButton = { TextButton(onClick = { renewId = "" }) { Text("رجوع", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
            title = { Text("تجديد عقد " + c.customerName, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(dp(10))) {
                    Text(money(c.price) + " ج.م · " + c.months + " شهر · ينتهي " + fmtDate(c.renewDate),
                         color = Pal.ink, fontSize = fs(17), fontFamily = Body)
                    Text("طريقة الدفع", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Pay.all.forEach { k -> Chip(Pay.label(k), method == k, { method = k }) }
                    }
                }
            })
    }
}

fun contractStatus(c: MaintenanceContract): String {
    val end = runCatching { java.time.LocalDate.parse(c.renewDate) }.getOrNull() ?: return "ساري"
    val today = java.time.LocalDate.now()
    return when {
        end.isBefore(today) -> "منتهي"
        !end.isAfter(today.plusDays(30)) -> "قرب ينتهي"
        else -> "ساري"
    }
}

fun daysLeft(c: MaintenanceContract): Int {
    val end = runCatching { java.time.LocalDate.parse(c.renewDate) }.getOrNull() ?: return 0
    return java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), end).toInt()
}

/** تاريخ مختصر في الجدول: 01/11/26 — الجدول ضيق والتاريخ الكامل بيتقص */
fun contractShortDate(iso: String): String {
    val d = runCatching { java.time.LocalDate.parse(iso.take(10)) }.getOrNull() ?: return "—"
    return "%02d/%02d/%02d".format(java.util.Locale.ROOT, d.dayOfMonth, d.monthValue, d.year % 100)
}

@Composable
private fun ContractHeaderRow() {
    Row(Modifier.fillMaxWidth().padding(horizontal = dp(10), vertical = dp(7)),
        horizontalArrangement = Arrangement.spacedBy(dp(6)), verticalAlignment = Alignment.CenterVertically) {
        Text("العميل", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(2.4f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("الأجهزة", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(58)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("البداية", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(78)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("النهاية", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(78)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("السعر", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(78)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("الزيارات", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(70)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("الحالة", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(96)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("إجراء", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(150)), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ContractRow(c: MaintenanceContract, onRenew: () -> Unit, onShape: () -> Unit) {
    val st = contractStatus(c)
    Row(Modifier.fillMaxWidth().padding(horizontal = dp(10), vertical = dp(6)),
        horizontalArrangement = Arrangement.spacedBy(dp(6)), verticalAlignment = Alignment.CenterVertically) {
        Text(c.customerName.ifBlank { "—" }, color = Pal.ink, fontSize = fs(16), fontFamily = Body,
             modifier = Modifier.weight(2.4f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (c.devices > 0) c.devices.toString() else "—", color = Pal.ink2, fontSize = fs(15), fontFamily = Body,
             modifier = Modifier.width(dp(58)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (c.startDate.isBlank()) "—" else c.startDate, color = Pal.ink2, fontSize = fs(15), fontFamily = Body,
             modifier = Modifier.width(dp(78)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (c.renewDate.isBlank()) "—" else c.renewDate, color = Pal.ink2, fontSize = fs(15), fontFamily = Body,
             modifier = Modifier.width(dp(78)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(money(c.price), color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body,
             modifier = Modifier.width(dp(78)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        // الزيارات المستهلكة مش متخزنة: بتتحسب من أوامر الشغل المرتبطة بالعقد، ومفيش ربط لسه فبتظهر «—»
        Text(if (c.visitsIncluded > 0) "— من " + c.visitsIncluded else "—", color = Pal.ink2, fontSize = fs(15), fontFamily = Body,
             modifier = Modifier.width(dp(70)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.width(dp(96)).clip(RoundedCornerShape(dp(8)))
            .background(if (st == "منتهي") Pal.red.copy(alpha = 0.12f) else if (st == "قرب ينتهي") Pal.amberSoft else Pal.tealSoft)
            .padding(horizontal = dp(6), vertical = dp(3))) {
            Text(st, color = Pal.ink, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body,
                 maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.width(dp(150)), horizontalArrangement = Arrangement.spacedBy(dp(6))) {
            GhostBtn("تجديد", onRenew, Modifier.width(dp(72)), height = 34)
            GhostBtn("تعديل", onShape, Modifier.width(dp(72)), height = 34)
        }
    }
}

/** عدد الأجهزة والزيارات المتضمنة: اختياري، و٠ معناها «مش محدد» */
@Composable
private fun ContractShapeDialog(store: Store, c: MaintenanceContract, toast: (String) -> Unit, onClose: () -> Unit) {
    var devices by remember { mutableStateOf(if (c.devices > 0) c.devices.toString() else "") }
    var visits by remember { mutableStateOf(if (c.visitsIncluded > 0) c.visitsIncluded.toString() else "") }
    WideAlertDialog(width = 560,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            PrimaryBtn("حفظ", {
                val e = store.setContractShape(c.id, devices.toIntOrNull() ?: 0, visits.toIntOrNull() ?: 0)
                if (e != null) toast(e) else { toast("اتحفظت بيانات العقد"); onClose() }
            }, Modifier.width(dp(160)), height = 50)
        },
        dismissButton = { TextButton(onClick = onClose) { Text("رجوع", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text("عقد " + c.customerName, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text("اختياري — سيبها فاضية لو مش محدد. الزيارات المستهلكة بتتحسب من أوامر الشغل المرتبطة بالعقد.",
                     color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(devices, { v -> devices = v.filter { ch -> ch.isDigit() }.take(4) }, "عدد الأجهزة", Modifier.width(dp(200)), height = 54, keyboardNumbers = true)
                    BigField(visits, { v -> visits = v.filter { ch -> ch.isDigit() }.take(3) }, "زيارات متضمنة", Modifier.width(dp(200)), height = 54, keyboardNumbers = true)
                }
            }
        })
}

@Composable
private fun NewContractDialog(store: Store, user: User, toast: (String) -> Unit, onClose: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var start by remember { mutableStateOf("") }
    var months by remember { mutableStateOf("12") }
    var price by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(Pay.CASH) }
    var devices by remember { mutableStateOf("") }
    var visits by remember { mutableStateOf("") }
    WideAlertDialog(width = 720,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = {
                if (name.isBlank()) { toast("اكتب اسم العميل"); return@TextButton }
                if (start.isBlank()) { toast("اكتب تاريخ بداية العقد"); return@TextButton }
                val (err, inv) = store.addContract(MaintenanceContract(
                    customerName = name.trim(), phone = phone.trim(),
                    startDate = toIsoDate(start), months = months.toIntOrNull() ?: 12,
                    price = price.toDoubleOrNull() ?: 0.0,
                    devices = devices.toIntOrNull() ?: 0, visitsIncluded = visits.toIntOrNull() ?: 0
                ), user, method)
                if (err != null) toast(err) else { toast(if (inv > 0L) "اتضاف العقد — فاتورة رقم " + inv else "اتضاف العقد"); onClose() }
            }) { Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text("عقد صيانة جديد", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(650)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(name, { v -> name = v.take(35) }, "اسم العميل", Modifier.weight(1f), height = 54)
                    BigField(phone, { v -> phone = v.filter { c -> c.isDigit() || c == '+' }.take(15) }, "التليفون", Modifier.width(dp(190)), height = 54, keyboardNumbers = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(start, { v -> start = v.filter { c -> c.isDigit() || c == '-' }.take(10) }, "البداية (يوم-شهر-سنة)", Modifier.width(dp(220)), height = 54)
                    BigField(months, { v -> months = v.filter { c -> c.isDigit() }.take(3) }, "المدة (شهر)", Modifier.width(dp(140)), height = 54, keyboardNumbers = true)
                    BigField(price, { v -> price = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "السعر", Modifier.width(dp(150)), height = 54, keyboardNumbers = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(devices, { v -> devices = v.filter { c -> c.isDigit() }.take(4) }, "عدد الأجهزة (اختياري)", Modifier.width(dp(220)), height = 54, keyboardNumbers = true)
                    BigField(visits, { v -> visits = v.filter { c -> c.isDigit() }.take(3) }, "زيارات متضمنة (اختياري)", Modifier.width(dp(220)), height = 54, keyboardNumbers = true)
                }
                Text("طريقة الدفع", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Pay.all.forEach { k -> Chip(Pay.label(k), method == k, { method = k }) }
                }
            }
        })
}
