package pos.ui

import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.Color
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
fun StockScreen(store: Store, user: User?, toast: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Item?>(null) }
    var creating by remember { mutableStateOf(false) }
    var quickAdd by remember { mutableStateOf<Item?>(null) }
    var moving by remember { mutableStateOf<Item?>(null) }
    var receiving by remember { mutableStateOf(false) }

    val all = store.liveItems
    val shown = if (query.isBlank()) all else searchItems(all, query, 200)
    val lowCount = all.count { it.low }
    val stockValue = all.sumOf { it.qty * it.buyPrice }
    val belowCost = all.count { it.belowCost }

    if (receiving) ReceiveGoodsDialog(store, user, onClose = { receiving = false }, toast = toast)
    Column(Modifier.fillMaxSize().padding(dp(26))) {
        ScreenHeader("المخزون", "${all.size} صنف · قيمة المخزون بسعر الشراء ${money(stockValue)} ج.م") {
            GhostBtn("استلام بضاعة", { receiving = true }, Modifier.width(dp(190)), height = 56)
            Spacer(Modifier.width(dp(10)))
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
            Text(if (store.hasWarehouse) "في المحل" else "الكمية", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(80)), textAlign = TextAlign.Center)
            if (store.hasWarehouse) Text("في المخزن", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(160)), textAlign = TextAlign.Center)
            Text("البيع", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(100)), textAlign = TextAlign.End)
            Text("الشراء", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(100)), textAlign = TextAlign.End)
            Text("تاريخ الشراء", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(120)), textAlign = TextAlign.Center)
            Spacer(Modifier.width(dp(if (store.hasWarehouse) 220 else 150)))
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
                        Text("${item.group} · ${item.code}" + (if (item.belowCost) " · تحت التكلفة" else "") + (store.reserved(item.id).let { if (it > 0) " · محجوز $it في معلقة" else "" }),
                            color = if (item.belowCost) Pal.red else Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    }
                    Box(Modifier.width(dp(130)), contentAlignment = Alignment.Center) {
                        Pill(item.stockText(item.qty), if (item.low) Pal.red else Pal.ink, if (item.low) Pal.redSoft else Pal.sand)
                    }
                    if (store.hasWarehouse) Box(Modifier.width(dp(160)), contentAlignment = Alignment.Center) {
                        if (item.moveHint) Pill("حرّك بضاعة · ${item.stockText(item.wqty)}", Pal.amber, Pal.amberSoft) else Pill(item.stockText(item.wqty), Pal.ink, Pal.sand)
                    }
                    Text("${money(item.salePrice)}", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold,
                        fontFamily = Head, modifier = Modifier.width(dp(100)), textAlign = TextAlign.End)
                    Text("${money(item.buyPrice)}", color = Pal.ink2, fontSize = fs(17),
                        fontFamily = Body, modifier = Modifier.width(dp(100)), textAlign = TextAlign.End)
                    Text(if (item.buyDate.isBlank()) "—" else fmtDate(item.buyDate), color = Pal.ink2, fontSize = fs(15),
                        fontFamily = Body, modifier = Modifier.width(dp(120)), textAlign = TextAlign.Center)
                    Row(Modifier.width(dp(if (store.hasWarehouse) 220 else 150)), horizontalArrangement = Arrangement.End) {
                        if (store.hasWarehouse) {
                            if (item.wqty > 0) GhostBtn("نقل", { moving = item }, Modifier.width(dp(64)), height = 40) else Spacer(Modifier.width(dp(64)))
                            Spacer(Modifier.width(dp(8)))
                        }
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
    moving?.let { item -> MoveDialog(store, user, item, onClose = { moving = null }, toast = toast) }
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
                Text("الكمية الموجودة دلوقتي: ${item.stockText(item.qty)}", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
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
    var group by remember { mutableStateOf(item?.group ?: "") }
    var sale by remember { mutableStateOf(item?.salePrice?.let { money(it) } ?: "") }
    var buy by remember { mutableStateOf(item?.buyPrice?.let { money(it) } ?: "") }
    var buyDate by remember { mutableStateOf(item?.buyDate?.takeIf { it.isNotBlank() } ?: today()) }
    var qty by remember { mutableStateOf(item?.qty?.toString() ?: "0") }
    var lowAt by remember { mutableStateOf(item?.lowAt?.toString() ?: "2") }
    var barcode by remember { mutableStateOf(item?.barcode ?: "") }
    var perPack by remember { mutableStateOf(item?.perPack?.takeIf { it > 1 }?.toString() ?: "") }
    var packPrice by remember { mutableStateOf(item?.packPrice?.takeIf { it > 0 }?.let { money(it) } ?: "") }
    var showLabel by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var qtyPacks by remember { mutableStateOf(false) }
    val ppNow = perPack.toIntOrNull()?.takeIf { it > 1 } ?: 1
    val qtyPieces = (qty.toIntOrNull() ?: 0) * (if (qtyPacks && ppNow > 1) ppNow else 1)

    val groups = store.allGroups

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
                    if (item == null && qtyPacks && ppNow <= 1 && (qty.toIntOrNull() ?: 0) > 0) { toast("اكتب العلبة فيها كام قطعة"); return@TextButton }
                    if (store.barcodeTaken(barcode, item?.id)) { toast("الباركود ده متسجل على صنف تاني"); return@TextButton }
                    store.addItem(name, group.trim().ifBlank { "أخرى" }, s, b, buyDate, qtyPieces, lowAt.toIntOrNull() ?: 2, barcode, perPack.toIntOrNull() ?: 1, packPrice.replace(",", "").toDoubleOrNull() ?: 0.0)
                    toast("اتضاف: $name")
                    name = ""; sale = ""; buy = ""; qty = "0"; barcode = ""; perPack = ""; packPrice = ""
                }) { Text("حفظ وإضافة تاني", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.ink) }
              }
            TextButton(onClick = {
                val s = sale.replace(",", "").toDoubleOrNull() ?: 0.0
                val b = buy.replace(",", "").toDoubleOrNull() ?: 0.0
                if (name.isBlank()) { toast("اكتب اسم الصنف"); return@TextButton }
                if (s <= 0) { toast("اكتب سعر البيع"); return@TextButton }
                    if (item == null && qtyPacks && ppNow <= 1 && (qty.toIntOrNull() ?: 0) > 0) { toast("اكتب العلبة فيها كام قطعة"); return@TextButton }
                if (store.barcodeTaken(barcode, item?.id)) { toast("الباركود ده متسجل على صنف تاني"); return@TextButton }
                val newPp = (perPack.toIntOrNull() ?: 1).coerceAtLeast(1)
                if (item != null && item.perPack > 1 && newPp != item.perPack &&
                    (item.qty != 0 || item.wqty != 0 || store.db.invoices.any { inv -> inv.lines.any { it.itemId == item.id && it.unit > 1 } })) {
                    toast("مينفعش تغيّر عدد القطع في العلبة وفيه مخزون أو فواتير بالعلب. صفّر المخزون بجرد تسوية الأول")
                    perPack = item.perPack.toString(); return@TextButton
                }
                if (item == null) {
                    store.addItem(name, group.trim().ifBlank { "أخرى" }, s, b, buyDate, qtyPieces, lowAt.toIntOrNull() ?: 2, barcode, perPack.toIntOrNull() ?: 1, packPrice.replace(",", "").toDoubleOrNull() ?: 0.0)
                    toast("اتضاف: $name")
                } else {
                    store.upsertItem(item.copy(name = name.trim(), group = group.trim().ifBlank { "أخرى" }, salePrice = s, buyPrice = b,
                        buyDate = buyDate, qty = item.qty, lowAt = lowAt.toIntOrNull() ?: item.lowAt, barcode = barcode.trim(),
                        perPack = (perPack.toIntOrNull() ?: 1).coerceAtLeast(1), packPrice = packPrice.replace(",", "").toDoubleOrNull() ?: 0.0))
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
                BigField(name, { name = it }, "اسم الصنف", Modifier.fillMaxWidth(), height = 58)
                Spacer(Modifier.height(dp(14)))
                Text("المجموعة (اكتب للبحث أو لإنشاء مجموعة جديدة)", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                BigField(group, { group = it }, "ابحث عن مجموعة أو اكتب اسم جديد", Modifier.fillMaxWidth(), height = 58)
                Spacer(Modifier.height(dp(8)))
                val q = pos.data.norm(group)
                val exact = groups.any { it == group.trim() }
                val shown = (if (exact || q.isEmpty()) groups else groups.filter { pos.data.norm(it).contains(q) }).take(8)
                Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    shown.chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            row.forEach { g -> Chip(g, g == group.trim(), { group = g }) }
                        }
                    }
                    if (group.isNotBlank() && !exact)
                        Chip("+ إنشاء مجموعة «${group.trim()}»", false, { group = group.trim() })
                }
                Spacer(Modifier.height(dp(14)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                    Column(Modifier.weight(1f)) {
                        Text(if (ppNow > 1) "سعر بيع القطعة (ج.م)" else "سعر البيع (ج.م)", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        Spacer(Modifier.height(dp(5)))
                        BigField(sale, { sale = it }, "0", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(if (ppNow > 1) "سعر شراء القطعة (ج.م)" else "سعر الشراء (ج.م)", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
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
                        Text(if (item == null) (if (qtyPacks) "الكمية (علب)" else "الكمية (قطع)") else "الكمية الموجودة", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        Spacer(Modifier.height(dp(5)))
                        if (item == null) {
                            BigField(qty, { qty = it.filter { c -> c.isDigit() } }, "0", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                        } else {
                            Pill(item.stockText(item.qty), Pal.ink, Pal.sand)
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text("تنبيه عند", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        Spacer(Modifier.height(dp(5)))
                        BigField(lowAt, { lowAt = it.filter { c -> c.isDigit() } }, "2", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                    }
                }
                Spacer(Modifier.height(dp(14)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                    Column(Modifier.weight(1f)) {
                        Text("عدد القطع في العلبة (لو بتتباع علب)", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        Spacer(Modifier.height(dp(5)))
                        BigField(perPack, { perPack = it.filter { c -> c.isDigit() } }, "مثلًا 10", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("سعر بيع العلبة (اختياري)", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        Spacer(Modifier.height(dp(5)))
                        BigField(packPrice, { packPrice = it }, "مثلًا 95", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                    }
                }
                if (ppNow > 1) {
                    val sp = sale.replace(",", "").toDoubleOrNull() ?: 0.0
                    Spacer(Modifier.height(dp(6)))
                    Text("سعر القطعة × $ppNow = ${money(sp * ppNow)} ج.م (لو سعر العلبة فاضي ده اللي بيتحسب)", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                }
                if (item == null) {
                    Spacer(Modifier.height(dp(10)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        Text("الكمية بتتكتب بـ:", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        Chip("علبة", qtyPacks, { qtyPacks = true })
                        Chip("قطعة", !qtyPacks, { qtyPacks = false })
                        if (ppNow > 1) Text("= $qtyPieces قطعة", color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                    if (qtyPacks && ppNow <= 1)
                        Text("العلبة فيها كام قطعة؟ اكتبها في خانة «عدد القطع في العلبة» فوق.", color = Pal.amber, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                if (item != null) Text("الكمية بتتغير من «استلام بضاعة» أو الجرد بس.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                Spacer(Modifier.height(dp(14)))
                Text("الباركود (اقراه بالسكانر أو اكتبه)", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.height(dp(5)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(barcode, { barcode = it.filter { c -> !c.isWhitespace() } }, "اسكان الباركود هنا", Modifier.weight(1f), height = 58, keyboardNumbers = true, onEnter = {})
                    GhostBtn(if (barcode.isBlank()) "إنشاء باركود" else "طباعة ملصق", {
                        if (barcode.isBlank()) barcode = store.generateBarcode()
                        if (name.isBlank() || (sale.replace(",", "").toDoubleOrNull() ?: 0.0) <= 0) toast("اكتب الاسم وسعر البيع الأول عشان الملصق")
                        else showLabel = true
                    }, Modifier.width(dp(190)), height = 58)
                }
                if (barcode.isNotBlank() && !pos.print.Label.isEan13(barcode))
                    Text("الملصق بيتطبع بشكل أحسن مع باركود EAN-13 (13 رقم). تقدر تمسحه وتعمل «إنشاء باركود».", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                Spacer(Modifier.height(dp(12)))
                Text("سعر الشراء وتاريخه محفوظين مع الصنف، وبيستخدموا في تنبيه «تحت تكلفة الاستبدال».",
                    color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                if (item != null) {
                    Spacer(Modifier.height(dp(60)))
                    Box(
                        Modifier.fillMaxWidth(0.5f).clip(RoundedCornerShape(dp(12)))
                            .background(Pal.redSoft)
                            .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.red), RoundedCornerShape(dp(12)))
                            .clickable { confirmDelete = true }.padding(vertical = dp(13)),
                        contentAlignment = Alignment.Center
                    ) { Text("مسح الصنف", color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body) }
                }
            }
        }
    )

    if (showLabel) LabelDialog(name.trim(), sale.replace(",", "").toDoubleOrNull() ?: 0.0, barcode, onClose = { showLabel = false }, toast = toast)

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


@Composable
fun LabelDialog(name: String, price: Double, code: String, onClose: () -> Unit, toast: (String) -> Unit) {
    val img = remember(name, price, code) { pos.print.Label.render(name, price, code) }
    val bytes = remember(img) { pos.print.Receipt.toPngBytes(img) }
    val bmp = remember(bytes) { org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap() }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Pal.sand,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = { Thread { pos.print.Label.print(img)?.let { toast(it) } }.start() }) {
                Text("طباعة الملصق", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep)
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("قفل", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("ملصق الباركود", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.border(BorderStroke(dp(1.5f), Pal.hair)).background(Color.White)) {
                    Image(bitmap = bmp, contentDescription = null, modifier = Modifier.width(dp(400)))
                }
                Spacer(Modifier.height(dp(10)))
                Text("المقاس ${pos.print.Label.widthMm.toInt()}×${pos.print.Label.heightMm.toInt()} مم. الباركود اتحفظ مع الصنف أول ما تدوس حفظ.",
                    color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
        }
    )
}

@Composable
private fun MoveDialog(store: Store, user: User?, item: Item, onClose: () -> Unit, toast: (String) -> Unit) {
    var n by remember { mutableStateOf("") }
    var packs by remember { mutableStateOf(item.hasPack) }
    val unit = if (packs && item.hasPack) item.perPack else 1
    val k = (n.toIntOrNull() ?: 0) * unit
    AlertDialog(
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = {
                if (k <= 0 || k > item.wqty) { toast("اكتب كمية لحد ${item.stockText(item.wqty)}"); return@TextButton }
                if (store.transfer(item.id, k, user, unit)) { toast("اتنقل ${if (unit > 1) "${k / unit} علبة = $k قطعة" else "$k"} من المخزن للمحل"); onClose() }
            }) { Text("انقل للمحل", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("نقل من المخزن للمحل: ${item.name}", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(420))) {
                Text("في المحل ${item.stockText(item.qty)} · في المخزن ${item.stockText(item.wqty)}", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                Spacer(Modifier.height(dp(12)))
                if (item.hasPack) Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Chip("علب", packs, { packs = true }); Chip("قطع", !packs, { packs = false })
                }
                Spacer(Modifier.height(dp(8)))
                Text(if (packs && item.hasPack) "كام علبة هتنقل؟" else "كام قطعة هتنقل؟", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                BigField(n, { n = it.filter { c -> c.isDigit() }.take(5) }, "0", Modifier.fillMaxWidth(), height = 60, keyboardNumbers = true)
                if (unit > 1 && k > 0) Text("$k قطعة هتتشال من المخزن وتتضاف للمحل", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                if (k > item.wqty) Text("المخزن فيه ${item.stockText(item.wqty)} بس.", color = Pal.red, fontSize = fs(15), fontFamily = Body)
            }
        }
    )
}
