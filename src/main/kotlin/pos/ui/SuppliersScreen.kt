package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.ui.text.style.TextAlign
import pos.data.*
import pos.print.OrderPdf
import java.io.File

internal fun waNumber(p: String): String {
    val d = p.filter { it.isDigit() }
    return when { d.startsWith("00") -> d.drop(2); d.startsWith("0") -> "2$d"; else -> d }
}

private fun openFile(f: File) { try { java.awt.Desktop.getDesktop().open(f) } catch (_: Throwable) {} }

private fun exportPdf(store: Store, o: PurchaseOrder, toast: (String) -> Unit, prices: Boolean = false) {
    try {
        val f = OrderPdf.save(o, store.db.settings.shopName, File(store.dir, "orders"), prices)
        toast("اتحفظ PDF الطلب ${o.number.ifBlank { "#" + o.id }}")
        openFile(f)
    } catch (t: Throwable) { toast("معرفتش أعمل الـ PDF") }
}

private fun whatsapp(store: Store, o: PurchaseOrder, toast: (String) -> Unit) {
    val body = buildString {
        append("طلب توريد ${o.number.ifBlank { o.id.toString() }} من ${store.db.settings.shopName}\n")
        o.lines.forEach { append("- ${it.name}: ${it.qtyText()}\n") }
    }
    if (o.supplierPhone.isBlank()) { toast("الطلب ملوش تليفون مورد — حدّد المورد الأول"); return }
    val enc = java.net.URLEncoder.encode(body, "UTF-8").replace("+", "%20")
    val num = waNumber(o.supplierPhone)
    try { java.awt.Desktop.getDesktop().browse(java.net.URI("https://wa.me/$num?text=$enc")) } catch (_: Throwable) { toast("معرفتش أفتح واتساب") }
}

/** مزامنة فورية من زر المزامنة (بتشتغل في الخلفية عشان الشاشة ما تتعلّقش) */
private fun syncNow(store: Store, toast: (String) -> Unit) {
    val b = store.backup
    if (!b.signedIn) { toast("اربط جوجل الأول من الإعدادات"); return }
    if (b.poBusy) return
    Thread {
        val err = b.syncOrders()
        toast(if (err == null) "اتزامنت الطلبات" else "المزامنة فشلت: $err")
    }.also { it.isDaemon = true }.start()
}

@Composable
fun SuppliersScreen(store: Store, user: User, toast: (String) -> Unit, mode: String = "suppliers") {
    var returning by remember { mutableStateOf<Supplier?>(null) }
    var returningAny by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf(if (mode == "orders") "pending" else "suppliers") }
    var supEdit by remember { mutableStateOf<Supplier?>(null) }
    var supNew by remember { mutableStateOf(false) }
    var receiving by remember { mutableStateOf<PurchaseOrder?>(null) }
    var cancelling by remember { mutableStateOf<PurchaseOrder?>(null) }
    val pending = store.openOrders()
    val done = store.doneOrders()
    var detail by remember { mutableStateOf<Long?>(null) }

    if (returningAny || returning != null) SupplierReturnDialog(store, user, returning, onClose = { returning = null; returningAny = false }, toast = toast)
    Column(Modifier.fillMaxSize().padding(dp(26))) {
        if (mode == "orders") {
            val b = store.backup
            ScreenHeader("طلبات التوريد", "طلب واحد فيه أصناف كتير: ابعته للمورد واتساب أو PDF، وسجّل استلامه") {
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    GhostBtn(if (b.poBusy) "بيزامن..." else "مزامنة الموبايل", { syncNow(store, toast) }, Modifier.width(dp(210)), height = 56)
                    PrimaryBtn("+ طلب توريد جديد", { view = "new" }, Modifier.width(dp(250)), height = 56)
                }
            }
            if (view != "new") {
                Spacer(Modifier.height(dp(6)))
                Text(
                    if (b.lastPoError.isNotBlank()) "آخر مزامنة فشلت: ${b.lastPoError}"
                    else if (b.lastPo.isBlank()) "الطلبات اللي بتتعمل على الموبايل بتوصل هنا لوحدها (كل دقيقة)"
                    else "آخر مزامنة مع الموبايل: " + b.lastPo.replace("T", " ").take(16),
                    color = if (b.lastPoError.isNotBlank()) Pal.red else Pal.ink2, fontSize = fs(15), fontFamily = Body
                )
                Spacer(Modifier.height(dp(10)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    Chip("المفتوحة", view == "pending", { view = "pending" }, badge = pending.size.toString())
                    Chip("المستلمة والملغية", view == "done", { view = "done" }, badge = done.size.toString())
                }
            }
        } else {
            ScreenHeader("الموردين", "أسماء وتليفونات الموردين وأرصدتهم، ومرتجع البضاعة لهم") {
                GhostBtn("↩ مرتجع لمورد", { returningAny = true }, Modifier.width(dp(200)), height = 56)
            }
        }
        Spacer(Modifier.height(dp(16)))
        when (view) {
            "new" -> NewOrder(store, toast, onDone = { view = "pending" }, onCancel = { view = "pending" })
            "suppliers" -> ScrollCol(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                GhostBtn("+ مورد جديد", { supNew = true }, Modifier.width(dp(200)), height = 52)
                if (store.db.suppliers.isEmpty()) EmptyNote("مفيش موردين لسه", "ضيف أول مورد: الاسم والتليفون وبيجيبلك إيه.")
                store.db.suppliers.forEach { s ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.white)
                            .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12)))
                            .clickable { supEdit = s }.padding(dp(16)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(s.name, color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body)
                            val sub = listOf(s.phone, s.notes).filter { it.isNotBlank() }.joinToString(" · ")
                            if (sub.isNotEmpty()) Text(sub, color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                        }
                        val pc = store.pendingCount(s.id)
                        val bal = store.creditOf(s.id)
                        val ex = store.openExchanges(s.id).size
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                            if (bal > 0) Pill("رصيدك عنده ${money(bal)} ج.م", Pal.tealDeep, Pal.sand)
                            if (ex > 0) Pill("$ex تبديل معلّق", Pal.amber, Pal.amberSoft)
                            if (pc > 0) Pill("$pc طلب معلق", Pal.amber, Pal.amberSoft)
                            if (ex > 0) GhostBtn("قفل التبديل", { store.openExchanges(s.id).firstOrNull()?.let { e -> store.closeExchange(e.id); toast("اتقفل التبديل #${e.id} من غير استلام") } }, Modifier.width(dp(130)), height = 44)
                            GhostBtn("مرتجع", { returning = s }, Modifier.width(dp(90)), height = 44)
                        }
                    }
                }
            }
            else -> ScrollCol(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                val list = if (view == "done") done else pending
                if (list.isEmpty()) EmptyNote(if (view == "done") "مفيش طلبات قديمة" else "مفيش طلبات مفتوحة", if (view == "done") "الطلبات المستلمة والملغية بتظهر هنا." else "اضغط «+ طلب توريد جديد» عشان تطلب بضاعة من مورد.")
                list.forEach { o -> OrderCard(store, o, toast, onReceive = { receiving = o }, onCancel = { cancelling = o }) }
            }
        }
    }

    if (supNew || supEdit != null) SupplierDialog(store, supEdit, { supNew = false; supEdit = null }, toast)
    receiving?.let { o -> ReceiveDialog(store, o, { receiving = null }, toast) }
    cancelling?.let { o ->
        AlertDialog(
            onDismissRequest = { cancelling = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = { TextButton(tip = "إلغاء الطلب", onClick = { store.cancelOrder(o.id); cancelling = null; toast("اتلغى الطلب رقم ${o.id}") }) {
                Text("إلغاء الطلب", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) } },
            dismissButton = { TextButton(tip = "رجوع", onClick = { cancelling = null }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("إلغاء الطلب رقم ${o.id}؟", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = { Text("المخزون مش هيتغير.", fontSize = fs(18), fontFamily = Body) }
        )
    }
}

private fun statusPill(o: PurchaseOrder): Triple<String, androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color> = when (o.status) {
    "draft" -> Triple("مسودة", Pal.ink2, Pal.sand)
    "pending" -> Triple("اتبعت للمورد", Pal.amber, Pal.amberSoft)
    "partial" -> Triple("استلام جزئي", Pal.amber, Pal.amberSoft)
    "received" -> Triple("اتسلّم", Pal.tealDeep, Pal.sand)
    else -> Triple("ملغي", Pal.red, Pal.sand)
}

@Composable
private fun OrderCard(store: Store, o: PurchaseOrder, toast: (String) -> Unit, onReceive: () -> Unit, onCancel: () -> Unit) {
    var pdfPrices by remember { mutableStateOf(false) }
    var pickSupplier by remember { mutableStateOf(false) }
    CardBox(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${o.supplierName.ifBlank { "بدون مورد" }} · طلب ${o.number.ifBlank { "#" + o.id }}", color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body)
                Text("${fmtDate(o.date)} · ${o.lines.size} صنف" + (if (o.total > 0) " · الإجمالي المتوقع ${money(o.total)} ج.م" else "") + (if (o.createdBy == "android") " · من الموبايل" else ""), color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
            }
            val (t, c, bg) = statusPill(o)
            Pill(t, c, bg)
        }
        Spacer(Modifier.height(dp(8)))
        o.lines.forEach { l ->
            Row(Modifier.fillMaxWidth().padding(vertical = dp(3)), verticalAlignment = Alignment.CenterVertically) {
                Text(l.name, color = Pal.ink, fontSize = fs(18), fontFamily = Body, modifier = Modifier.weight(1f))
                if (l.price > 0) Text("${money(l.price)} ج.م", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.width(dp(14)))
                val got = if (l.receivedQty > 0) " (وصل ${l.receivedQty})" else ""
                Text((if (l.isPack) "× ${l.qty} علبة" else "× ${l.qty}") + got, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
            }
        }
        if (o.note.isNotBlank()) Text("ملاحظة: ${o.note}", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
        if (o.open) {
            Spacer(Modifier.height(dp(12)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                if (o.supplierName.isBlank()) GhostBtn("تحديد المورد", { pickSupplier = true }, Modifier.weight(1.1f), height = 52, tint = Pal.amber)
                if (o.status == "draft") PrimaryBtn("تم الإرسال للمورد", { store.markOrderSent(o.id); toast("اتسجل إن الطلب اتبعت للمورد") }, Modifier.weight(1.3f), color = Pal.amberBtn, height = 52, enabled = o.supplierName.isNotBlank())
                else PrimaryBtn("تسجيل استلام", onReceive, Modifier.weight(1.3f), color = Pal.tealBtn, height = 52)
                GhostBtn(if (pdfPrices) "PDF بالأسعار" else "PDF", { exportPdf(store, o, toast, pdfPrices) }, Modifier.weight(0.9f), height = 52)
                Chip("بالأسعار", pdfPrices, { pdfPrices = !pdfPrices })
                GhostBtn("واتساب", { whatsapp(store, o, toast) }, Modifier.weight(1f), height = 52)
                GhostBtn("إلغاء الطلب", onCancel, Modifier.weight(1f), height = 52, tint = Pal.red)
            }
        }
    }
    if (pickSupplier) AlertDialog(
        onDismissRequest = { pickSupplier = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {},
        dismissButton = { TextButton(tip = "رجوع", onClick = { pickSupplier = false }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("اختار المورد للطلب ${o.number.ifBlank { "#" + o.id }}", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(460)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                if (store.db.suppliers.isEmpty()) Text("مفيش موردين. ضيفهم من صفحة الموردين الأول.", fontSize = fs(18), fontFamily = Body, color = Pal.ink2)
                store.db.suppliers.forEach { sp ->
                    GhostBtn(sp.name + if (sp.phone.isBlank()) "" else " · ${sp.phone}", {
                        store.setOrderSupplier(o.id, sp); pickSupplier = false; toast("اتحدد المورد: ${sp.name}")
                    }, Modifier.fillMaxWidth(), height = 56)
                }
            }
        }
    )
}

@Composable
fun EmptyNote(title: String, sub: String) {
    Column(Modifier.fillMaxWidth().padding(top = dp(50)), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
        Spacer(Modifier.height(dp(6)))
        Text(sub, color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.NewOrder(store: Store, toast: (String) -> Unit, onDone: () -> Unit, onCancel: () -> Unit) {
    var supId by remember { mutableStateOf(store.db.suppliers.firstOrNull()?.id ?: "") }
    var q by remember { mutableStateOf("") }
    var addSup by remember { mutableStateOf(false) }
    val lines = remember { mutableStateListOf<OrderLine>() }
    var note by remember { mutableStateOf("") }
    val items = store.liveItems
    val found = if (q.isBlank()) emptyList() else searchItems(items, q, 6)

    ScrollCol(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dp(12))) {
        CardBox(Modifier.fillMaxWidth()) {
            Text("1. المورد", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(10)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                store.db.suppliers.forEach { s -> Chip(s.name, supId == s.id, { supId = s.id }) }
                Chip("+ مورد جديد", false, { addSup = true })
            }
        }
        CardBox(Modifier.fillMaxWidth()) {
            Text("2. الأصناف والكميات", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(10)))
            BigField(q, { q = it }, "ابحث عن صنف وضيفه للطلب…", Modifier.fillMaxWidth(), height = 58)
            if (found.isNotEmpty()) {
                Spacer(Modifier.height(dp(8)))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    found.forEach { it0 ->
                        Chip(it0.name, false, {
                            if (lines.none { l -> l.itemId == it0.id }) lines.add(OrderLine(it0.id, it0.name, 1, 0, if (it0.hasPack) it0.perPack else 1, if (it0.hasPack) it0.buyPrice * it0.perPack else it0.buyPrice))
                            q = ""
                        }, badge = "باقي ${it0.stockText(it0.qty)}")
                    }
                }
            }
            Spacer(Modifier.height(dp(10)))
            if (lines.isEmpty()) Text("لسه مفيش أصناف في الطلب.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
            lines.toList().forEachIndexed { i, l ->
                Row(Modifier.fillMaxWidth().padding(vertical = dp(4)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Text(l.name, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                    val pp = items.firstOrNull { it.id == l.itemId }?.perPack ?: 1
                    if (pp > 1) {
                        val bp = items.firstOrNull { it.id == l.itemId }?.buyPrice ?: 0.0
                        Chip("قطعة", !l.isPack, { lines[i] = l.copy(unit = 1, price = bp) })
                        Chip("علبة", l.isPack, { lines[i] = l.copy(unit = pp, price = bp * pp) })
                    }
                    GhostBtn("+", { lines[i] = l.copy(qty = l.qty + 1) }, Modifier.width(dp(52)), height = 48)
                    BigField(l.qty.toString(), { v -> lines[i] = l.copy(qty = v.filter { it.isDigit() }.take(5).toIntOrNull() ?: 0) }, "0",
                        Modifier.width(dp(96)), height = 48, keyboardNumbers = true)
                    GhostBtn("−", { lines[i] = l.copy(qty = (l.qty - 1).coerceAtLeast(0)) }, Modifier.width(dp(52)), height = 48)
                    BigField(if (l.price > 0) money(l.price).replace(",", "") else "", { v -> lines[i] = l.copy(price = v.replace(',', '.').filter { it.isDigit() || it == '.' }.take(9).toDoubleOrNull() ?: 0.0) }, if (l.isPack) "سعر العلبة" else "السعر",
                        Modifier.width(dp(130)), height = 48, keyboardNumbers = true)
                    GhostBtn("شيل", { lines.removeAt(i) }, Modifier.width(dp(72)), height = 48, tint = Pal.red)
                }
            }
        }
    }
    Spacer(Modifier.height(dp(8)))
    BigField(note, { note = it }, "ملاحظة للمورد (اختياري)", Modifier.fillMaxWidth(), height = 52)
    Spacer(Modifier.height(dp(8)))
    val total = lines.sumOf { it.total }
    if (total > 0) Text("الإجمالي المتوقع: ${money(total)} ج.م", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
    Spacer(Modifier.height(dp(8)))
    val sup = store.db.suppliers.firstOrNull { it.id == supId }
    val ok = sup != null && lines.any { it.qty > 0 }
    Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
        PrimaryBtn("حفظ الطلب (اتبعت للمورد)", {
            val o = store.createOrder(sup!!, lines.toList(), false, note)
            toast("اتسجل الطلب ${o.number} · مستني البضاعة"); onDone()
        }, Modifier.weight(1.4f), color = Pal.tealBtn, enabled = ok)
        GhostBtn("حفظ كمسودة", {
            val o = store.createOrder(sup!!, lines.toList(), true, note)
            toast("اتحفظت المسودة ${o.number}"); onDone()
        }, Modifier.weight(1f), enabled = ok)
        GhostBtn("رجوع", onCancel, Modifier.width(dp(150)))
    }
    if (addSup) SupplierDialog(store, null, { addSup = false }, toast, onCreated = { supId = it.id })
}

@Composable
private fun SupplierDialog(store: Store, s: Supplier?, onDismiss: () -> Unit, toast: (String) -> Unit, onCreated: (Supplier) -> Unit = {}) {
    var name by remember { mutableStateOf(s?.name ?: "") }
    var phone by remember { mutableStateOf(s?.phone ?: "") }
    var notes by remember { mutableStateOf(s?.notes ?: "") }
    var del by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "حفظ", onClick = {
                if (name.isBlank()) { toast("اكتب اسم المورد"); return@TextButton }
                if (s == null) onCreated(store.newSupplier(name, phone, notes)) else store.upsertSupplier(s.copy(name = name.trim(), phone = phone.trim(), notes = notes.trim()))
                toast("اتحفظ: ${name.trim()}"); onDismiss()
            }) { Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = {
            Row {
                if (s != null) TextButton(tip = "مسح", onClick = { del = true }) { Text("مسح", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) }
                TextButton(tip = "إلغاء", onClick = onDismiss) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) }
            }
        },
        title = { Text(if (s == null) "مورد جديد" else "تعديل المورد", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(440)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                BigField(name, { name = it }, "اسم المورد", Modifier.fillMaxWidth(), height = 58)
                BigField(phone, { phone = it.filter { c -> c.isDigit() || c == '+' } }, "رقم التليفون (واتساب)", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                BigField(notes, { notes = it }, "بيجيبلك إيه؟ (اختياري)", Modifier.fillMaxWidth(), height = 58)
            }
        }
    )
    if (del && s != null) AlertDialog(
        onDismissRequest = { del = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(tip = "امسح", onClick = { store.deleteSupplier(s.id); toast("اتمسح: ${s.name}"); onDismiss() }) {
            Text("امسح", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) } },
        dismissButton = { TextButton(tip = "إلغاء", onClick = { del = false }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("مسح «${s.name}»؟", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = { Text("الطلبات القديمة بتفضل زي ما هي.", fontSize = fs(18), fontFamily = Body) }
    )
}

@Composable
private fun ReceiveDialog(store: Store, o: PurchaseOrder, onDismiss: () -> Unit, toast: (String) -> Unit) {
    var place by remember { mutableStateOf("shop") }
    val got = remember { mutableStateMapOf<String, String>().also { m -> o.lines.forEach { m[it.itemId] = (it.qty - it.receivedQty).coerceAtLeast(0).toString() } } }
    var closeAnyway by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "تأكيد الاستلام", onClick = {
                store.receiveOrder(o.id, o.lines.associate { it.itemId to (got[it.itemId]?.toIntOrNull() ?: 0) }, place, closeAnyway)
                toast(if (place == "wh") "اتسجل الاستلام، والبضاعة في المخزن" else "اتسجل الاستلام، والمخزون زاد"); onDismiss()
            }) { Text("تأكيد الاستلام", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onDismiss) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("استلام طلب رقم ${o.id} · ${o.supplierName}", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(520)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("البضاعة وصلت فين؟", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Chip("في المحل", place == "shop", { place = "shop" })
                    Chip("في المخزن", place == "wh", { place = "wh" })
                }
                Chip("اقفل الطلب حتى لو ناقص", closeAnyway, { closeAnyway = !closeAnyway })
                Text("اكتب الكمية اللي وصلت المرة دي. لو ناقصة الطلب بيفضل مفتوح للباقي.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                o.lines.forEach { l ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                        Column(Modifier.weight(1f)) {
                            Text(l.name, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text("المطلوب ${l.qtyText()}" + (if (l.receivedQty > 0) " · وصل قبل كده ${l.receivedQty}" else "") + (if (l.isPack) " (${l.qty * l.unit} قطعة)" else ""), color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        }
                        BigField(got[l.itemId] ?: "", { v -> got[l.itemId] = v.filter { it.isDigit() }.take(5) }, "0", Modifier.width(dp(110)), height = 52, keyboardNumbers = true)
                    }
                }
            }
        }
    )
}
