package pos.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

/**
 * الكويلات وجدول التوافق (فيب): كل كويل بمقاومته ومدى الواط، وموديلات الأجهزة اللي بيركب عليها.
 * من هنا الكاشير بيعرف الكويل المناسب للجهاز، والبرنامج بيحذّره لو اختار كويل مش متوافق.
 */
@Composable
fun CoilsScreen(store: Store, user: User, toast: (String) -> Unit) {
    var editing by remember { mutableStateOf<Coil?>(null) }
    var adding by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    var soldTo by remember { mutableStateOf<Coil?>(null) }
    val all = store.coilsLive()
    val shown = if (q.isBlank()) all else all.filter {
        (it.name + " " + it.brand + " " + it.model + " " + it.devices.joinToString(" ")).contains(q.trim(), true)
    }
    Column(Modifier.fillMaxSize().padding(dp(16))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("الكويلات والتوافق", color = Pal.ink, fontSize = fs(28), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.weight(1f))
            PrimaryBtn("كويل جديد +", { adding = true }, Modifier.width(dp(240)), height = 56)
        }
        Spacer(Modifier.height(dp(4)))
        Text("كل كويل بمقاومته بالأوم ومدى الواط، والأجهزة اللي بيركب عليها. البيع بيحذّر لو الكويل مش متوافق مع الجهاز اللي في الفاتورة.",
            color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
        val alerts = store.coilChangeAlerts()
        if (alerts.isNotEmpty()) {
            Spacer(Modifier.height(dp(10)))
            CardBox(Modifier.fillMaxWidth()) {
                Text("تنبيهات تغيير الكويل (" + alerts.size + ")", color = Pal.amber, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                alerts.take(6).forEach { a ->
                    Text("• " + (if (a.second.customerName.isNotBlank()) a.second.customerName else a.first) + " — " + a.second.coilName + " — ميعاد التغيير " + fmtDate(a.third),
                        color = Pal.ink, fontSize = fs(16), fontFamily = Body)
                }
            }
        }
        Spacer(Modifier.height(dp(12)))
        BigField(q, { v -> q = v.take(40) }, "ابحث باسم الكويل أو الماركة أو موديل الجهاز", Modifier.width(dp(560)), height = 52)
        Spacer(Modifier.height(dp(12)))
        if (shown.isEmpty()) {
            CardBox(Modifier.fillMaxWidth()) {
                Text(if (all.isEmpty()) "مفيش كويلات مسجلة. اضغط «كويل جديد +» واكتب ماركته ومقاومته والأجهزة اللي بيركب عليها."
                     else "مفيش نتائج للبحث ده.",
                    color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
            }
        } else Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(10))) {
            shown.forEach { c ->
                CardBox(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.name + (if (c.brand.isNotBlank()) " · " + c.brand else "") + (if (c.model.isNotBlank()) " " + c.model else ""),
                                color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text(money(c.ohm) + " أوم" +
                                 (if (c.minWatt > 0 || c.maxWatt > 0) " · " + c.minWatt + "-" + c.maxWatt + " واط" else "") +
                                 " · " + coilKindLabel(c.kind),
                                color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                            Text(if (c.devices.isEmpty()) "مفيش أجهزة مسجلة ليه" else "بيركب على: " + c.devices.joinToString("، "),
                                color = if (c.devices.isEmpty()) Pal.amber else Pal.ink2, fontSize = fs(16), fontFamily = Body)
                        }
                        GhostBtn("اتبيع لعميل", { soldTo = c }, Modifier.width(dp(150)), height = 44)
                        Spacer(Modifier.width(dp(8)))
                        GhostBtn("تعديل", { editing = c }, Modifier.width(dp(90)), height = 44)
                        Spacer(Modifier.width(dp(8)))
                        GhostBtn("مسح", { store.removeCoil(c.id); toast(store.lastWriteError() ?: ("اتمسح الكويل")) }, Modifier.width(dp(80)), height = 44, tint = Pal.red)
                    }
                }
            }
        }
    }
    if (adding) CoilDialog(store, null, toast) { adding = false }
    editing?.let { c -> CoilDialog(store, c, toast) { editing = null } }
    soldTo?.let { c -> CoilSoldDialog(store, c, toast) { soldTo = null } }
}

fun coilKindLabel(k: String): String = when (k) {
    "ready" -> "جاهز"
    "rba" -> "يتلف (RBA)"
    "pod" -> "بود قابل للتعبئة"
    "cartridge" -> "خرطوش"
    else -> k
}

@Composable
private fun CoilDialog(store: Store, coil: Coil?, toast: (String) -> Unit, onClose: () -> Unit) {
    val base = coil ?: Coil()
    var name by remember { mutableStateOf(base.name) }
    var brand by remember { mutableStateOf(base.brand) }
    var model by remember { mutableStateOf(base.model) }
    var ohm by remember { mutableStateOf(if (base.ohm > 0.0) base.ohm.toString() else "") }
    var minW by remember { mutableStateOf(if (base.minWatt > 0) base.minWatt.toString() else "") }
    var maxW by remember { mutableStateOf(if (base.maxWatt > 0) base.maxWatt.toString() else "") }
    var kind by remember { mutableStateOf(base.kind) }
    var devices by remember { mutableStateOf(base.devices.joinToString("، ")) }
    val kinds = listOf("ready", "rba", "pod", "cartridge")
    WideAlertDialog(width = 720,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "حفظ", onClick = {
                val made = base.copy(
                    name = name.trim(), brand = brand.trim(), model = model.trim(),
                    ohm = ohm.toDoubleOrNull() ?: 0.0,
                    minWatt = minW.toIntOrNull() ?: 0,
                    maxWatt = maxW.toIntOrNull() ?: 0,
                    kind = kind,
                    devices = devices.split("،", ",", "\n").map { it.trim() }.filter { it.isNotBlank() }.distinct()
                )
                val err = if (coil == null) store.addCoil(made) else store.updateCoil(made)
                if (err != null) toast(err) else { toast("اتحفظ الكويل"); onClose() }
            }) { Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text(if (coil == null) "كويل جديد" else "تعديل كويل", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(650)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(name, { v -> name = v.take(30) }, "اسم الكويل", Modifier.weight(1f), height = 56)
                    BigField(brand, { v -> brand = v.take(20) }, "الماركة", Modifier.width(dp(180)), height = 56)
                    BigField(model, { v -> model = v.take(20) }, "الموديل", Modifier.width(dp(180)), height = 56)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(ohm, { v -> ohm = v.filter { c -> c.isDigit() || c == '.' }.take(5) }, "المقاومة (أوم)", Modifier.width(dp(200)), height = 56, keyboardNumbers = true)
                    BigField(minW, { v -> minW = v.filter { c -> c.isDigit() }.take(4) }, "أقل واط", Modifier.width(dp(150)), height = 56, keyboardNumbers = true)
                    BigField(maxW, { v -> maxW = v.filter { c -> c.isDigit() }.take(4) }, "أعلى واط", Modifier.width(dp(150)), height = 56, keyboardNumbers = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    kinds.forEach { k -> Chip(coilKindLabel(k), kind == k, { kind = k }) }
                }
                BigField(devices, { v -> devices = v.take(200) }, "الأجهزة اللي بيركب عليها (افصل بينهم بفاصلة)", Modifier.fillMaxWidth(), height = 56)
            }
        }
    )
}

/** تسجيل بيع كويل لعميل — أساس تنبيه التغيير الجاي */
@Composable
private fun CoilSoldDialog(store: Store, coil: Coil, toast: (String) -> Unit, onClose: () -> Unit) {
    var phone by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    WideAlertDialog(width = 620,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "تسجيل", onClick = {
                if (phone.isBlank() && name.isBlank()) { toast("اكتب تليفون العميل أو اسمه عشان نعرف ننبّهه"); return@TextButton }
                store.recordCoilSale(coil.id, if (phone.isNotBlank()) phone.trim() else name.trim(), name.trim())
                val e = store.lastWriteError()
                if (e != null) { toast(e); return@TextButton }
                toast("اتسجل بيع الكويل — هينبّهك للتغيير بعد " + coil.lifeDays + " يوم")
                onClose()
            }) { Text("تسجيل", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text("بيع كويل: " + coil.name, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(560)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text("عمر الكويل المسجل " + coil.lifeDays + " يوم. لما تخلص، البرنامج هيطلع تنبيه بتغييره.",
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                BigField(phone, { v -> phone = v.filter { c -> c.isDigit() || c == '+' }.take(15) }, "تليفون العميل", Modifier.fillMaxWidth(), height = 56, keyboardNumbers = true)
                BigField(name, { v -> name = v.take(30) }, "اسم العميل (اختياري)", Modifier.fillMaxWidth(), height = 56)
            }
        }
    )
}
