package pos.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pos.data.*

/**
 * مقاسات كخصائص + أسعار الفئات (فني/مقاول) — لبنود الكهرباء وقطع الغيار والكاميرات.
 * المقاسات بتتخزن على الصنف نفسه، والبحث بالمقاس بيستخدمها.
 */
@Composable
fun SpecsDialog(store: Store, item: Item, user: User?, onClose: () -> Unit, toast: (String) -> Unit) {
    val live = store.db.items.firstOrNull { it.id == item.id } ?: item
    val keys = listOf("المقطع", "الأمبير", "القطر", "القاعدة", "الواط", "اللون")
    fun val0(k: String): String = live.specs[k] ?: ""
    fun num0(v: Double): String = if (v <= 0.0) "" else if (v == Math.floor(v)) v.toInt().toString() else v.toString()

    var f1 by remember(live.id) { mutableStateOf(val0("المقطع")) }
    var f2 by remember(live.id) { mutableStateOf(val0("الأمبير")) }
    var f3 by remember(live.id) { mutableStateOf(val0("القطر")) }
    var f4 by remember(live.id) { mutableStateOf(val0("القاعدة")) }
    var f5 by remember(live.id) { mutableStateOf(val0("الواط")) }
    var f6 by remember(live.id) { mutableStateOf(val0("اللون")) }
    var roll by remember(live.id) { mutableStateOf(if (live.rollSize > 0) live.rollSize.toString() else "") }
    var unitsTxt by remember(live.id) { mutableStateOf(live.units.joinToString("، ") { it.name + "=" + it.factor }) }
    var t1 by remember(live.id) { mutableStateOf(if ((live.tierPrices.getOrNull(0) ?: 0.0) > 0) num0(live.tierPrices[0]) else "") }
    var t2 by remember(live.id) { mutableStateOf(if ((live.tierPrices.getOrNull(1) ?: 0.0) > 0) num0(live.tierPrices[1]) else "") }
    var t3 by remember(live.id) { mutableStateOf(if ((live.tierPrices.getOrNull(2) ?: 0.0) > 0) num0(live.tierPrices[2]) else "") }
    var alts by remember(live.id) {
        mutableStateOf(live.altItemIds.mapNotNull { id -> store.liveItems.firstOrNull { it.id == id }?.code?.ifBlank { null } ?: store.liveItems.firstOrNull { it.id == id }?.name }.joinToString("، "))
    }
    var tech by remember(live.id) { mutableStateOf(num0(live.techPrice)) }
    var contr by remember(live.id) { mutableStateOf(num0(live.contractorPrice)) }
    val vals = listOf(f1, f2, f3, f4, f5, f6)

    WideAlertDialog(width = 780,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "حفظ", onClick = {
                val map = keys.mapIndexedNotNull { i, k -> if (vals[i].isBlank()) null else k to vals[i].trim() }.toMap()
                val err = store.setItemSpecs(live.id, map,
                    tech.replace(",", "").toDoubleOrNull() ?: 0.0,
                    contr.replace(",", "").toDoubleOrNull() ?: 0.0,
                    roll.toIntOrNull() ?: 0)
                val ids = alts.split("،", ",").map { it.trim() }.filter { it.isNotBlank() }.mapNotNull { t ->
                    store.liveItems.firstOrNull { it.code.trim() == t || it.name.trim() == t || it.barcode.trim() == t }?.id
                }
                val eAlt = store.setItemAlternatives(live.id, ids)
                val eTier = store.setItemTierPrices(live.id, listOf(
                    t1.replace(",", "").toDoubleOrNull() ?: 0.0,
                    t2.replace(",", "").toDoubleOrNull() ?: 0.0,
                    t3.replace(",", "").toDoubleOrNull() ?: 0.0))
                if (eAlt != null || eTier != null) { toast(eAlt ?: eTier!!); return@TextButton }
                if (user?.role == "manager") {
                    val us = unitsTxt.split("،", ",").map { it.trim() }.filter { it.isNotBlank() }.mapNotNull { t ->
                        val n = t.substringBefore("=").trim()
                        val f = t.substringAfter("=", "").trim().toIntOrNull() ?: 1
                        if (n.isBlank()) null else ItemUnit(n, f)
                    }
                    val ue = store.setItemUnits(live.id, us, user)
                    if (ue != null) toast(ue)
                }
                if (err != null) { toast(err); return@TextButton }
                toast("اتحفظت المقاسات وأسعار الفئات")
                onClose()
            }) { Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text("مقاسات وأسعار: " + live.name, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(700)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text("سعر البيع للزبون: " + money(live.salePrice) + " ج.م — الفني والمقاول لو سايبين فاضي بياخدوا سعر البيع",
                    color = Pal.ink2, fontSize = fs(15), fontFamily = Body)

                Text("المقاسات", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    BigField(f1, { v -> f1 = v.take(20) }, "المقطع (مم²)", Modifier.width(dp(220)), height = 54)
                    BigField(f2, { v -> f2 = v.take(20) }, "الأمبير", Modifier.width(dp(220)), height = 54)
                    BigField(f3, { v -> f3 = v.take(20) }, "القطر (بوصة)", Modifier.width(dp(220)), height = 54)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    BigField(f4, { v -> f4 = v.take(20) }, "قاعدة اللمبة", Modifier.width(dp(220)), height = 54)
                    BigField(f5, { v -> f5 = v.take(20) }, "الواط", Modifier.width(dp(220)), height = 54)
                    BigField(f6, { v -> f6 = v.take(20) }, "اللون", Modifier.width(dp(220)), height = 54)
                }

                Text("أسعار الفئات", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    BigField(tech, { v -> tech = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "سعر الفني", Modifier.width(dp(330)), height = 54, keyboardNumbers = true)
                    BigField(contr, { v -> contr = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "سعر المقاول", Modifier.width(dp(330)), height = 54, keyboardNumbers = true)
                }
                val tn = store.tierNames()
                Text("أسعار شرائح الجملة", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    BigField(t1, { v -> t1 = v.filter { ch -> ch.isDigit() || ch == '.' }.take(8) }, tn[1], Modifier.weight(1f), height = 54, keyboardNumbers = true)
                    BigField(t2, { v -> t2 = v.filter { ch -> ch.isDigit() || ch == '.' }.take(8) }, tn[2], Modifier.weight(1f), height = 54, keyboardNumbers = true)
                    BigField(t3, { v -> t3 = v.filter { ch -> ch.isDigit() || ch == '.' }.take(8) }, tn[3], Modifier.weight(1f), height = 54, keyboardNumbers = true)
                }
                Text("سايب فاضي = بياخد سعر التجزئة (" + money(live.salePrice) + " ج.م).",
                    color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                if (user?.role == "manager") {
                    Text("الوحدات (للمدير)", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                    BigField(unitsTxt, { v -> unitsTxt = v.take(120) }, "قطعة=1، علبة=12، كرتونة=120", Modifier.width(dp(660)), height = 54)
                    Text("المعامل = كام قطعة في الوحدة. لازم وحدة أساسية بمعامل ١.",
                        color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                }
                Text("البديل", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                BigField(alts, { v -> alts = v.take(120) }, "كود أو اسم البديل (بينهم فاصلة)", Modifier.width(dp(660)), height = 54)
                Text("لو الصنف ده خلص، البديل بيظهر للكاشير يبيعه مكانه.",
                    color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                Text("اللفة", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    BigField(roll, { v -> roll = v.filter { c -> c.isDigit() }.take(5) }, "متر في اللفة", Modifier.width(dp(220)), height = 54, keyboardNumbers = true)
                    Text("سيبها فاضية لو الصنف مش لفة. رصيد العربية: " + live.stockText(live.vqty),
                        color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                }
                Text("المقاسات اللي بتتكتب هنا هي اللي البحث بالمقاس بيدور فيها.",
                    color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
        }
    )
}
