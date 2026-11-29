package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
fun StockScreen(store: Store, toast: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Item?>(null) }
    var creating by remember { mutableStateOf(false) }
    var quickAdd by remember { mutableStateOf<Item?>(null) }

    val all = store.liveItems
    val shown = if (query.isBlank()) all else searchItems(all, query, 200)
    val lowCount = all.count { it.low }
    val stockValue = all.sumOf { it.qty * it.buyPrice }
    val belowCost = all.count { it.belowCost }

    Column(Modifier.fillMaxSize().padding(dp(26))) {
        ScreenHeader("المخزون", "${all.size} صنف · قيمة المخزون بسعر الشراء ${money(stockValue)} ج.م") {
            PrimaryBtn("+ صنف جديد", { creating = true }, Modifier.width(dp(190)), height = 56)
        }
        Spacer(Modifier.height(dp(18)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
            StatCard("أصناف قربت تخلص", "$lowCount", "باقي 2 أو أقل", Modifier.weight(1f), if (lowCount > 0) Pal.red else Pal.ink)
            StatCard("تحت تكلفة الاستبدال", "$belowCost", "سعر البيع أقل من الشراء", Modifier.weight(1f), if (belowCost > 0) Pal.red else Pal.ink)
            StatCard("كل الأصناف", "${all.size}", "متسجلة بالكود", Modifier.weight(1f))
        }
        Spacer(Modifier.height(dp(16)))
        BigField(query, { query = it }, "ابحث بالاسم أو الكود…", Modifier.fillMaxWidth(), height = 62)
        Spacer(Modifier.height(dp(12)))
        Row(Modifier.fillMaxWidth().padding(horizontal = dp(14)), verticalAlignment = Alignment.CenterVertically) {
            Text("الصنف", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
            Text("الكمية", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(80)), textAlign = TextAlign.Center)
            Text("البيع", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(100)), textAlign = TextAlign.End)
            Text("الشراء", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(100)), textAlign = TextAlign.End)
            Text("تاريخ الشراء", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(120)), textAlign = TextAlign.Center)
            Spacer(Modifier.width(dp(150)))
        }
        Spacer(Modifier.height(dp(6)))
        if (all.isEmpty()) {
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("المخزون فاضي", color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(6)))
                Text("اضغط «+ صنف جديد» وابدأ سجّل أصنافك واحد واحد.", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(shown, key = { it.id }) { item ->
                Row(
                    Modifier.fillMaxWidth().padding(bottom = dp(7))
                        .clip(RoundedCornerShape(dp(12))).background(Pal.white)
                        .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12)))
                        .clickable { editing = item }
                        .padding(horizontal = dp(14), vertical = dp(12)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(item.name, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Text("${item.group} · ${item.code}" + if (item.belowCost) " · تحت التكلفة" else "",
                            color = if (item.belowCost) Pal.red else Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    }
                    Box(Modifier.width(dp(80)), contentAlignment = Alignment.Center) {
                        Pill("${item.qty}", if (item.low) Pal.red else Pal.ink, if (item.low) Pal.redSoft else Pal.sand)
                    }
                    Text("${money(item.salePrice)}", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold,
                        fontFamily = Head, modifier = Modifier.width(dp(100)), textAlign = TextAlign.End)
                    Text("${money(item.buyPrice)}", color = Pal.ink2, fontSize = fs(17),
                        fontFamily = Body, modifier = Modifier.width(dp(100)), textAlign = TextAlign.End)
                    Text(if (item.buyDate.isBlank()) "—" else fmtDate(item.buyDate), color = Pal.ink2, fontSize = fs(15),
                        fontFamily = Body, modifier = Modifier.width(dp(120)), textAlign = TextAlign.Center)
                    Row(Modifier.width(dp(150)), horizontalArrangement = Arrangement.End) {
                        GhostBtn("+", { quickAdd = item },
                            Modifier.width(dp(56)), height = 40)
                        Spacer(Modifier.width(dp(8)))
                        GhostBtn("تعديل", { editing = item }, Modifier.width(dp(80)), height = 40)
                    }
                }
            }
        }
    }

    if (creating) {
        ItemDialog(store, null, onClose = { creating = false }, toast = toast)
    }
    editing?.let { item ->
        ItemDialog(store, item, onClose = { editing = null }, toast = toast)
    }
    quickAdd?.let { item ->
        QuickStockDialog(store, item, onClose = { quickAdd = null }, toast = toast)
    }
}

@Composable
private fun QuickStockDialog(store: Store, item: Item, onClose: () -> Unit, toast: (String) -> Unit) {
    var add by remember { mutableStateOf("1") }
    var newBuy by remember { mutableStateOf("") }
    val n = add.toIntOrNull() ?: 0
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Pal.white,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = {
                if (n <= 0) { toast("اكتب الكمية"); return@TextButton }
                store.restock(item.id, n)
                val b = newBuy.replace(",", "").toDoubleOrNull()
                if (b != null && b > 0) store.upsertItem(store.db.items.first { it.id == item.id }.copy(buyPrice = b, buyDate = today()))
                toast("${item.name}: اتضاف $n (الكمية دلوقتي ${item.qty + n})")
                onClose()
            }) { Text("زوّد", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("زيادة كمية: ${item.name}", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(420))) {
                Text("الكمية الموجودة دلوقتي: ${item.qty}", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(12)))
                Text("كام قطعة وصلت؟", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                BigField(add, { add = it.filter { c -> c.isDigit() } }, "1", Modifier.fillMaxWidth(), height = 60, keyboardNumbers = true)
                Spacer(Modifier.height(dp(12)))
                Text("سعر الشراء الجديد (لو اتغير، اختياري)", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                BigField(newBuy, { newBuy = it }, money(item.buyPrice), Modifier.fillMaxWidth(), height = 60, keyboardNumbers = true)
            }
        }
    )
}

@Composable
fun ItemDialog(store: Store, item: Item?, onClose: () -> Unit, toast: (String) -> Unit) {
    var name by remember { mutableStateOf(item?.name ?: "") }
    var group by remember { mutableStateOf(item?.group ?: "كفرات") }
    var sale by remember { mutableStateOf(item?.salePrice?.let { money(it) } ?: "") }
    var buy by remember { mutableStateOf(item?.buyPrice?.let { money(it) } ?: "") }
    var buyDate by remember { mutableStateOf(item?.buyDate?.takeIf { it.isNotBlank() } ?: today()) }
    var qty by remember { mutableStateOf(item?.qty?.toString() ?: "0") }
    var lowAt by remember { mutableStateOf(item?.lowAt?.toString() ?: "2") }
    var confirmDelete by remember { mutableStateOf(false) }

    val groups = (listOf("كفرات", "شواحن", "شاشات", "سماعات", "إكسسوارات", "أخرى") + store.liveItems.map { it.group })
        .distinct()

    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Pal.white,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            Row {
              if (item == null) {
                TextButton(onClick = {
                    val s = sale.replace(",", "").toDoubleOrNull() ?: 0.0
                    val b = buy.replace(",", "").toDoubleOrNull() ?: 0.0
                    if (name.isBlank()) { toast("اكتب اسم الصنف"); return@TextButton }
                    if (s <= 0) { toast("اكتب سعر البيع"); return@TextButton }
                    store.addItem(name, group, s, b, buyDate, qty.toIntOrNull() ?: 0, lowAt.toIntOrNull() ?: 2)
                    toast("اتضاف: $name")
                    name = ""; sale = ""; buy = ""; qty = "0"
                }) { Text("حفظ وإضافة تاني", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.ink) }
              }
            TextButton(onClick = {
                val s = sale.replace(",", "").toDoubleOrNull() ?: 0.0
                val b = buy.replace(",", "").toDoubleOrNull() ?: 0.0
                if (name.isBlank()) { toast("اكتب اسم الصنف"); return@TextButton }
                if (s <= 0) { toast("اكتب سعر البيع"); return@TextButton }
                if (item == null) {
                    store.addItem(name, group, s, b, buyDate, qty.toIntOrNull() ?: 0, lowAt.toIntOrNull() ?: 2)
                    toast("اتضاف: $name")
                } else {
                    store.upsertItem(item.copy(name = name.trim(), group = group, salePrice = s, buyPrice = b,
                        buyDate = buyDate, qty = qty.toIntOrNull() ?: item.qty, lowAt = lowAt.toIntOrNull() ?: item.lowAt))
                    toast("اتحفظ: $name")
                }
                onClose()
            }) { Text(if (item == null) "إضافة" else "حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) }
            }
        },
        title = { Text(if (item == null) "صنف جديد" else "تعديل الصنف", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(560)).verticalScroll(rememberScrollState())) {
                Text("الاسم", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(5)))
                BigField(name, { name = it }, "مثال: كفر ريدمي نوت 13", Modifier.fillMaxWidth(), height = 58)
                Spacer(Modifier.height(dp(14)))
                Text("المجموعة", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    groups.chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            row.forEach { g -> Chip(g, g == group, { group = g }) }
                        }
                    }
                }
                Spacer(Modifier.height(dp(14)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                    Column(Modifier.weight(1f)) {
                        Text("سعر البيع (ج.م)", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        Spacer(Modifier.height(dp(5)))
                        BigField(sale, { sale = it }, "0", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("سعر الشراء (ج.م)", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        Spacer(Modifier.height(dp(5)))
                        BigField(buy, { buy = it }, "0", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                    }
                }
                Spacer(Modifier.height(dp(14)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                    Column(Modifier.weight(1f)) {
                        Text("تاريخ الشراء", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        Spacer(Modifier.height(dp(5)))
                        BigField(buyDate, { buyDate = it }, "2026-11-28", Modifier.fillMaxWidth(), height = 58)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("الكمية", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        Spacer(Modifier.height(dp(5)))
                        BigField(qty, { qty = it.filter { c -> c.isDigit() } }, "0", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("تنبيه عند", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        Spacer(Modifier.height(dp(5)))
                        BigField(lowAt, { lowAt = it.filter { c -> c.isDigit() } }, "2", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                    }
                }
                Spacer(Modifier.height(dp(12)))
                Text("سعر الشراء وتاريخه محفوظين مع الصنف، وبيستخدموا في تنبيه «تحت تكلفة الاستبدال».",
                    color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                if (item != null) {
                    Spacer(Modifier.height(dp(16)))
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12)))
                            .background(Pal.redSoft)
                            .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.red), RoundedCornerShape(dp(12)))
                            .clickable { confirmDelete = true }.padding(vertical = dp(13)),
                        contentAlignment = Alignment.Center
                    ) { Text("مسح الصنف من المخزون", color = Pal.red, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body) }
                }
            }
        }
    )

    if (confirmDelete && item != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = Pal.white,
            titleContentColor = Pal.ink,
            textContentColor = Pal.ink,
            confirmButton = {
                TextButton(onClick = { store.deleteItem(item.id); confirmDelete = false; onClose(); toast("اتمسح: ${item.name}") }) {
                    Text("امسح", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("مسح الصنف؟", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = { Text("هيتشال من المخزون ومش هيظهر في البيع. الفواتير القديمة مش هتتأثر.", fontSize = fs(18), fontFamily = Body) }
        )
    }
}
