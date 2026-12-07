package pos.ui

import pos.ltr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

/** صف واحد في الاستعلام الشامل */
private sealed interface LRow { val key: String }
private data class RItem(val it: Item) : LRow { override val key get() = "i" + it.id }
private data class RInv(val it: Invoice) : LRow { override val key get() = "v" + it.id }
private data class RCust(val it: Customer, val bal: Double) : LRow { override val key get() = "c" + it.id }
private data class RSup(val it: Supplier, val owed: Double) : LRow { override val key get() = "s" + it.id }
private data class RMove(val it: StockAdjust) : LRow { override val key get() = "m" + it.id }

/**
 * استعلام شامل: أصناف، فواتير، عملاء وموردين، حركات مخزون — قراءة بس.
 * بيتفتح بـ F9 من أي شاشة، ما بيلمسش الفاتورة المفتوحة ولا الكارت ولا المخزون، و Esc بيرجّع كل حاجة زي ما كانت.
 * أسهم لفوق وتحت للتنقل، Enter على فاتورة يفتحها للعرض بس.
 */
@Composable
fun PriceLookupDialog(store: Store, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    var sel by remember { mutableStateOf(0) }
    var openInv by remember { mutableStateOf<Invoice?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { try { focus.requestFocus() } catch (_: Throwable) {} }

    val items = store.db.items.filter { !it.archived }
    val hits = remember(q) {
        if (q.isBlank()) emptyList() else items
            .filter { searchRow(q, it.salePrice, it.name, it.barcode, it.code, it.group) }
            // الباركود اللي اتقرا بالظبط يطلع أول واحد
            .sortedWith(compareByDescending<Item> { it.barcode.isNotBlank() && it.barcode == q.trim() || (it.packBarcode.isNotBlank() && it.packBarcode == q.trim()) }.thenByDescending { it.soldCount })
            .take(8)
    }
    val invs = remember(q) {
        if (q.isBlank()) emptyList() else store.db.invoices.filter { inv ->
            searchRow(q, inv.total, inv.id.toString(), inv.customerName, inv.sellerName, inv.lines.joinToString(" ") { it.fullLabel })
        }.sortedByDescending { it.id }.take(8)
    }
    val custs = remember(q) {
        if (q.isBlank()) emptyList() else store.db.customers.filter { searchRow(q, store.balanceOf(it.id), it.name, it.phone) }.take(6)
    }
    val sups = remember(q) {
        if (q.isBlank()) emptyList() else store.db.suppliers.filter { searchRow(q, store.owedTo(it.id), it.name, it.phone) }.take(6)
    }
    val moves = remember(q) {
        if (q.isBlank()) emptyList() else store.db.adjustments.filter { a -> searchRow(q, a.newQty.toDouble(), a.itemName, a.byName) }.takeLast(8).reversed()
    }
    val rows: List<LRow> = remember(q, hits, invs, custs, sups, moves) {
        buildList {
            hits.forEach { add(RItem(it)) }
            invs.forEach { add(RInv(it)) }
            custs.forEach { add(RCust(it, store.balanceOf(it.id))) }
            sups.forEach { add(RSup(it, store.owedTo(it.id))) }
            moves.forEach { add(RMove(it)) }
        }
    }
    if (sel > rows.size - 1) sel = (rows.size - 1).coerceAtLeast(0)
    fun open(row: LRow?) { if (row is RInv) openInv = row.it }

    WideAlertDialog(
        onDismissRequest = onClose,
        width = 888,
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(tip = "تمام", onClick = onClose) { Text("تمام", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
        title = { Text("استعلام شامل", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(
                Modifier.width(dp(840)).onPreviewKeyEvent { e ->
                    if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) false
                    else when (e.key) {
                        androidx.compose.ui.input.key.Key.DirectionDown, androidx.compose.ui.input.key.Key.DirectionUp -> {
                            if (rows.isNotEmpty()) sel = (sel + if (e.key == androidx.compose.ui.input.key.Key.DirectionDown) 1 else -1).coerceIn(0, rows.size - 1)
                            true
                        }
                        androidx.compose.ui.input.key.Key.Enter, androidx.compose.ui.input.key.Key.NumPadEnter -> { open(rows.getOrNull(sel)); true }
                        androidx.compose.ui.input.key.Key.Escape -> { onClose(); true }
                        else -> false
                    }
                }
            ) {
                Text("اكتب اسم أو باركود أو رقم فاتورة أو اسم عميل — ده استعلام بس، مابيضيفش حاجة للفاتورة.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(8)))
                PageSearchField(q, { q = it; sel = 0 }, "اسم، باركود، فاتورة، عميل، مبلغ…", keyLabel = "F9", focusRequester = focus)
                Spacer(Modifier.height(dp(10)))
                if (q.isBlank()) Text("اكتب حاجة فوق، والأسهم تنقلك بين النتايج.", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
                else if (rows.isEmpty()) Text("مفيش نتيجة لـ «${q.trim()}».", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
                var lastKind = ""
                rows.forEachIndexed { i, row ->
                    val kind = when (row) { is RItem -> "الأصناف"; is RInv -> "الفواتير"; is RCust, is RSup -> "العملاء والموردون"; is RMove -> "الحركات" }
                    if (kind != lastKind) {
                        lastKind = kind
                        Spacer(Modifier.height(dp(10)))
                        Text(kind, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                        Spacer(Modifier.height(dp(6)))
                    }
                    val on = i == sel
                    val card = Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12)))
                        .background(if (on) Pal.tealSoft else Pal.white)
                        .border(BorderStroke(dp(1.2f), if (on) Pal.teal else Pal.hair), RoundedCornerShape(dp(12)))
                        .clickable { sel = i; open(row) }
                        .padding(horizontal = dp(14), vertical = dp(9))
                    when (row) {
                        is RItem -> Column(card) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(row.it.name, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
                                    Text(row.it.group + " · " + row.it.unitWord, color = Pal.ink2, fontSize = fs(15), fontFamily = Body, maxLines = 1)
                                }
                                Text("${money(row.it.salePrice)} ج.م", color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
                            }
                            Spacer(Modifier.height(dp(4)))
                            Text(
                                "المحل ${row.it.stockText(row.it.qty)} · المخزن ${row.it.stockText(row.it.wqty)}" +
                                    (if (row.it.hasPack && row.it.packPrice > 0) " · العلبة (${row.it.perPack}) ${money(row.it.packPrice)} ج.م" else "") +
                                    (if (row.it.buyPrice > 0) " · آخر شراء ${money(row.it.buyPrice)} ج.م" + (if (row.it.buyDate.isNotBlank()) " (${row.it.buyDate})" else "") else ""),
                                color = Pal.ink2, fontSize = fs(15), fontFamily = Body, maxLines = 1
                            )
                        }
                        is RInv -> Row(card, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("فاتورة ${ltr("#${row.it.id}")}" + (if (row.it.customerName.isNotBlank()) " · ${row.it.customerName}" else ""), color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
                                Text(fmtDate(row.it.ts.take(10)) + " " + fmtTime(row.it.ts) + " · " + row.it.lines.joinToString("، ") { it.fullLabel }, color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1)
                            }
                            Text("${money(row.it.total)} ج.م", color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Head)
                        }
                        is RCust -> Row(card, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(row.it.name + " · عميل", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
                                if (row.it.phone.isNotBlank()) Text(row.it.phone, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                            }
                            Text(
                                if (row.bal > 0.009) "عليه ${money(row.bal)} ج.م" else if (row.bal < -0.009) "له ${money(-row.bal)} ج.م" else "مفيش رصيد",
                                color = if (row.bal > 0.009) Pal.amber else if (row.bal < -0.009) Pal.tealDeep else Pal.ink2,
                                fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head
                            )
                        }
                        is RSup -> Row(card, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(row.it.name + " · مورد", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
                                if (row.it.phone.isNotBlank()) Text(row.it.phone, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                            }
                            Text(if (row.owed > 0.009) "عليه ${money(row.owed)} ج.م" else "مفيش مستحق",
                                color = if (row.owed > 0.009) Pal.amber else Pal.ink2, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                        }
                        is RMove -> Row(card, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(row.it.itemName, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
                                Text(fmtDate(row.it.ts.take(10)) + " " + fmtTime(row.it.ts) + (if (row.it.byName.isNotBlank()) " · ${row.it.byName}" else "") + (if (row.it.place == "wh") " · المخزن" else ""), color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                            }
                            Text("${row.it.oldQty} ← ${row.it.newQty}", color = if (row.it.newQty >= row.it.oldQty) Pal.tealDeep else Pal.red,
                                fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                        }
                    }
                    Spacer(Modifier.height(dp(6)))
                }
                if (rows.any { it is RInv }) {
                    Spacer(Modifier.height(dp(4)))
                    Text("Enter على فاتورة يفتحها للعرض بس — من غير أي تعديل.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                }
            }
        }
    )
    openInv?.let { inv -> ReceiptDialog(inv, store, onDismiss = { openInv = null }) { } }
}
