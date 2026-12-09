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
 * سوائل الفيب: نيكوتين ونوعه ونكهة ونسبة VG/PG وحجم الزجاجة، مع الدفعة وتاريخ الانتهاء.
 * المنتهي بيتعلّم أحمر ومش بينفع يتباع، والقريب من الانتهاء بيتعلّم أصفر.
 */
@Composable
fun LiquidsScreen(store: Store, user: User, toast: (String) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    val all = store.liquidsLive()
    val soon = store.liquidsExpiring(30)
    val gone = store.liquidsExpired()
    val shown = if (q.isBlank()) all else all.filter {
        (it.name + " " + it.brand + " " + it.flavor + " " + it.family).contains(q.trim(), true)
    }
    Column(Modifier.fillMaxSize().padding(dp(16))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("سوائل الفيب", color = Pal.ink, fontSize = fs(28), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.weight(1f))
            PrimaryBtn("سائل جديد +", { adding = true }, Modifier.width(dp(230)), height = 56)
        }
        Spacer(Modifier.height(dp(4)))
        Text("مرتبة بالأقدم انتهاءً (FEFO). السائل المنتهي بيتقفل ومش بيتباع، واللي هيخلص في ٣٠ يوم بيتعلّم.",
            color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
        if (gone.isNotEmpty() || soon.isNotEmpty()) {
            Spacer(Modifier.height(dp(8)))
            Text((if (gone.isNotEmpty()) "منتهي: " + gone.size + "  ·  " else "") + (if (soon.isNotEmpty()) "هيخلص في ٣٠ يوم: " + soon.size else ""),
                color = if (gone.isNotEmpty()) Pal.red else Pal.amber, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
        }
        Spacer(Modifier.height(dp(12)))
        BigField(q, { v -> q = v.take(40) }, "ابحث بالاسم أو الماركة أو النكهة", Modifier.width(dp(520)), height = 52)
        Spacer(Modifier.height(dp(12)))
        if (shown.isEmpty()) {
            CardBox(Modifier.fillMaxWidth()) {
                Text(if (all.isEmpty()) "مفيش سوائل مسجلة. اضغط «سائل جديد +» واكتب النيكوتين والنكهة وحجم الزجاجة وتاريخ الانتهاء."
                     else "مفيش نتائج للبحث ده.",
                    color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
            }
        } else Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(10))) {
            shown.forEach { l ->
                val expired = l.expiry.isNotBlank() && l.expiry < today()
                val soonOne = l.expiry.isNotBlank() && !expired && l.expiry <= java.time.LocalDate.now().plusDays(30).toString()
                CardBox(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(l.name + (if (l.brand.isNotBlank()) " · " + l.brand else ""), color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text(money(l.nicotine) + " mg/ml · " + (if (l.nicType == "salt") "سولت" else "فري بيس") +
                                 (if (l.vg > 0 || l.pg > 0) " · VG/PG " + l.vg + "/" + l.pg else "") +
                                 " · " + money(l.bottleMl) + " مل" +
                                 (if (l.flavor.isNotBlank()) " · " + l.flavor else ""),
                                color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                            Text((if (l.expiry.isBlank()) "من غير تاريخ انتهاء" else "ينتهي " + fmtDate(l.expiry)) +
                                 (if (l.batch.isNotBlank()) " · دفعة " + l.batch else "") +
                                 (if (l.origin.isNotBlank()) " · " + l.origin else ""),
                                color = if (expired) Pal.red else if (soonOne) Pal.amber else Pal.ink2,
                                fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                        }
                        if (expired) Pill("منتهي", Pal.red, Pal.red.copy(alpha = 0.12f))
                        else if (soonOne) Pill("قرب يخلص", Pal.amber, Pal.amberSoft)
                        Spacer(Modifier.width(dp(10)))
                        GhostBtn("مسح", { store.removeVapeLiquid(l.id); toast(store.lastWriteError() ?: ("اتمسح السائل")) }, Modifier.width(dp(80)), height = 44, tint = Pal.red)
                    }
                }
            }
        }
    }
    if (adding) LiquidDialog(store, toast) { adding = false }
}

@Composable
private fun LiquidDialog(store: Store, toast: (String) -> Unit, onClose: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var nic by remember { mutableStateOf("") }
    var salt by remember { mutableStateOf(false) }
    var flavor by remember { mutableStateOf("") }
    var family by remember { mutableStateOf("") }
    var vg by remember { mutableStateOf("") }
    var pg by remember { mutableStateOf("") }
    var ml by remember { mutableStateOf("") }
    var batch by remember { mutableStateOf("") }
    var made by remember { mutableStateOf("") }
    var expiry by remember { mutableStateOf("") }
    var origin by remember { mutableStateOf("") }
    WideAlertDialog(width = 760,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "حفظ", onClick = {
                val err = store.addVapeLiquid(
                    VapeLiquid(
                        name = name.trim(), brand = brand.trim(),
                        nicotine = nic.toDoubleOrNull() ?: 0.0,
                        nicType = if (salt) "salt" else "freebase",
                        flavor = flavor.trim(), family = family.trim(),
                        vg = vg.toIntOrNull() ?: 0, pg = pg.toIntOrNull() ?: 0,
                        bottleMl = ml.toDoubleOrNull() ?: 0.0,
                        batch = batch.trim(),
                        madeDate = toIsoDate(made), expiry = toIsoDate(expiry),
                        origin = origin.trim()
                    )
                )
                if (err != null) toast(err) else { toast("اتحفظ السائل"); onClose() }
            }) { Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text("سائل جديد", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(690)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(name, { v -> name = v.take(30) }, "اسم السائل", Modifier.weight(1f), height = 56)
                    BigField(brand, { v -> brand = v.take(20) }, "الماركة", Modifier.width(dp(200)), height = 56)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(nic, { v -> nic = v.filter { c -> c.isDigit() || c == '.' }.take(5) }, "نيكوتين mg/ml", Modifier.width(dp(200)), height = 56, keyboardNumbers = true)
                    Chip(if (salt) "سولت" else "فري بيس", salt, { salt = !salt })
                    BigField(ml, { v -> ml = v.filter { c -> c.isDigit() || c == '.' }.take(6) }, "حجم الزجاجة (مل)", Modifier.width(dp(200)), height = 56, keyboardNumbers = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(flavor, { v -> flavor = v.take(25) }, "النكهة", Modifier.weight(1f), height = 56)
                    BigField(family, { v -> family = v.take(20) }, "عائلة النكهة", Modifier.weight(1f), height = 56)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(vg, { v -> vg = v.filter { c -> c.isDigit() }.take(3) }, "VG", Modifier.width(dp(120)), height = 56, keyboardNumbers = true)
                    BigField(pg, { v -> pg = v.filter { c -> c.isDigit() }.take(3) }, "PG", Modifier.width(dp(120)), height = 56, keyboardNumbers = true)
                    BigField(batch, { v -> batch = v.take(20) }, "رقم الدفعة", Modifier.width(dp(200)), height = 56)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(made, { v -> made = v.filter { c -> c.isDigit() || c == '-' }.take(10) }, "تاريخ الإنتاج (يوم-شهر-سنة)", Modifier.weight(1f), height = 56)
                    BigField(expiry, { v -> expiry = v.filter { c -> c.isDigit() || c == '-' }.take(10) }, "تاريخ الانتهاء (يوم-شهر-سنة)", Modifier.weight(1f), height = 56)
                    BigField(origin, { v -> origin = v.take(20) }, "بلد المنشأ", Modifier.width(dp(180)), height = 56)
                }
            }
        }
    )
}
