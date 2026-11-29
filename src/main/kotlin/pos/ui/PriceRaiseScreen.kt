package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pos.data.*

@Composable
fun PriceRaiseScreen(store: Store, toast: (String) -> Unit) {
    val items = store.liveItems
    val groups = remember(items) { items.groupBy { it.group }.mapValues { it.value.size } }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var percentText by remember { mutableStateOf("10") }
    var round5 by remember { mutableStateOf(store.db.settings.roundTo5) }
    var confirm by remember { mutableStateOf(false) }

    val percent = percentText.replace(",", "").toDoubleOrNull() ?: 0.0
    fun newPrice(item: Item): Double {
        var np = item.salePrice * (1 + percent / 100.0)
        if (round5) np = Math.round(np / 5.0) * 5.0
        return Math.round(np * 100.0) / 100.0
    }

    val preview = items.filter { it.group in selected }
    val changed = preview.count { newPrice(it) != it.salePrice }
    val belowCost = preview.count { it.buyPrice > 0 && newPrice(it) < it.buyPrice }

    Column(Modifier.fillMaxSize().padding(dp(26))) {
        ScreenHeader("رفع الأسعار بنسبة", "نسبة واحدة على مجموعة أصناف — وسعر الشراء القديم يفضل محفوظ") {
            if (belowCost > 0) Pill("$belowCost تحت تكلفة الاستبدال", Pal.red, Pal.redSoft)
        }
        Spacer(Modifier.height(dp(18)))
        Row(Modifier.weight(1f)) {
            // الإعدادات (يمين)
            Column(Modifier.width(dp(420)).fillMaxHeight()) {
                CardBox(Modifier.fillMaxWidth()) {
                    Text("1. اختار المجموعة", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.height(dp(10)))
                    Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                        groups.entries.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                                row.forEach { (g, n) ->
                                    Chip(g, g in selected, {
                                        selected = if (g in selected) selected - g else selected + g
                                    }, Modifier.weight(1f), badge = "$n")
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    Spacer(Modifier.height(dp(10)))
                    Text("مختار: ${selected.size} مجموعة · ${preview.size} صنف", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                }
                Spacer(Modifier.height(dp(14)))
                CardBox(Modifier.fillMaxWidth()) {
                    Text("2. النسبة", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.height(dp(10)))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                        BigField(percentText, { percentText = it.filter { c -> c.isDigit() || c == '.' } }, "10",
                            Modifier.weight(1f), height = 64, keyboardNumbers = true)
                        Text("%", color = Pal.ink, fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head)
                    }
                    Spacer(Modifier.height(dp(10)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        listOf("5", "10", "15", "20").forEach { p ->
                            Chip("$p%", percentText == p, { percentText = p }, Modifier.weight(1f))
                        }
                    }
                    Spacer(Modifier.height(dp(10)))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Chip(if (round5) "تقريب لأقرب 5 ✓" else "تقريب لأقرب 5", round5, {
                            round5 = !round5
                            store.setRound5(round5)
                        })
                    }
                }
                Spacer(Modifier.height(dp(14)))
                if (belowCost > 0) {
                    CardBox(Modifier.fillMaxWidth(), color = Pal.redSoft, border = Pal.red) {
                        Text("$belowCost أصناف هتبيع تحت تكلفة الاستبدال بعد الزيادة",
                            color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Spacer(Modifier.height(dp(4)))
                        Text("يعني سعر البيع الجديد لسه أقل من سعر الشراء. راجعهم قبل ما تطبق.",
                            color = Pal.red, fontSize = fs(14), fontFamily = Body)
                    }
                    Spacer(Modifier.height(dp(14)))
                }
                PrimaryBtn(
                    if (preview.isEmpty()) "اختار مجموعة الأول" else "طبّق على ${preview.size} صنف",
                    { if (preview.isNotEmpty() && changed > 0) confirm = true },
                    Modifier.fillMaxWidth(), height = 68,
                    enabled = preview.isNotEmpty() && changed > 0
                )
                Spacer(Modifier.height(dp(8)))
                Text("الزيادة بتتطبق على سعر البيع بس. سعر الشراء وتاريخه مش بيتغيروا.",
                    color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
            }
            Spacer(Modifier.width(dp(20)))
            // الجدول (شمال)
            CardBox(Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("3. قبل وبعد", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.weight(1f))
                    Text("${changed} سعر هيتغير", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                }
                Spacer(Modifier.height(dp(10)))
                HLine()
                Row(Modifier.fillMaxWidth().padding(vertical = dp(10), horizontal = dp(6))) {
                    Text("الصنف", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                    Text("الحالي", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(90)), textAlign = TextAlign.End)
                    Text("بعد الزيادة", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(100)), textAlign = TextAlign.End)
                    Text("الشراء", color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(90)), textAlign = TextAlign.End)
                }
                if (preview.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("اختار مجموعة من اليمين وهتشوف الأسعار قبل وبعد هنا",
                            color = Pal.ink2, fontSize = fs(18), fontFamily = Body, textAlign = TextAlign.Center)
                    }
                } else {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                        items(preview, key = { it.id }) { item ->
                            val np = newPrice(item)
                            val warn = item.buyPrice > 0 && np < item.buyPrice
                            Row(Modifier.fillMaxWidth().padding(vertical = dp(11), horizontal = dp(6)),
                                verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                                    Text(if (item.buyDate.isBlank()) item.group else "${item.group} · شراء ${fmtDate(item.buyDate)}",
                                        color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                                }
                                Text(money(item.salePrice), color = Pal.ink2, fontSize = fs(17), fontFamily = Body,
                                    modifier = Modifier.width(dp(90)), textAlign = TextAlign.End)
                                Text(money(np), color = if (warn) Pal.red else Pal.tealDeep, fontSize = fs(18),
                                    fontWeight = FontWeight.Bold, fontFamily = Head,
                                    modifier = Modifier.width(dp(100)), textAlign = TextAlign.End)
                                Text(money(item.buyPrice), color = if (warn) Pal.red else Pal.ink2, fontSize = fs(16),
                                    fontFamily = Body, modifier = Modifier.width(dp(90)), textAlign = TextAlign.End)
                            }
                            HLine()
                        }
                    }
                }
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            containerColor = Pal.white,
            titleContentColor = Pal.ink,
            textContentColor = Pal.ink,
            confirmButton = {
                TextButton(onClick = {
                    val n = store.applyRaise(selected, percent, round5)
                    confirm = false
                    toast("اترفعت الأسعار $percent% على $n صنف")
                }) { Text("طبّق", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("تأكيد رفع الأسعار", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Text("هترفع أسعار البيع $percent% على ${preview.size} صنف في ${selected.size} مجموعة.\n$changed سعر هيتغير. سعر الشراء مش هيتأثر.",
                    fontSize = fs(18), fontFamily = Body)
            }
        )
    }
}
