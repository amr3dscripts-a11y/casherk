package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import pos.data.*
import pos.print.OrderPdf
import java.io.File

internal fun waNumber(p: String): String {
    val d = p.filter { it.isDigit() }
    return when { d.startsWith("00") -> d.drop(2); d.startsWith("0") -> "2$d"; else -> d }
}

private fun openFile(f: File) { try { java.awt.Desktop.getDesktop().open(f) } catch (_: Throwable) {} }

private fun exportPdf(store: Store, o: PurchaseOrder, toast: (String) -> Unit) {
    try {
        val f = OrderPdf.save(o, store.db.settings.shopName, File(store.dir, "orders"))
        toast("اتحفظ PDF الطلب رقم ${o.id}")
        openFile(f)
    } catch (t: Throwable) { toast("معرفتش أعمل الـ PDF") }
}

private fun whatsapp(store: Store, o: PurchaseOrder, toast: (String) -> Unit) {
    val body = buildString {
        append("طلب شراء رقم ${o.id} من ${store.db.settings.shopName}\n")
        o.lines.forEach { append("- ${it.name}: ${it.qtyText()}\n") }
    }
    val enc = java.net.URLEncoder.encode(body, "UTF-8").replace("+", "%20")
    val num = waNumber(o.supplierPhone)
    try { java.awt.Desktop.getDesktop().browse(java.net.URI("https://wa.me/$num?text=$enc")) } catch (_: Throwable) { toast("معرفتش أفتح واتساب") }
}

@Composable
fun SuppliersScreen(store: Store, user: User, toast: (String) -> Unit) {
    var returning by remember { mutableStateOf<Supplier?>(null) }
    var returningAny by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf("pending") }
    var supEdit by remember { mutableStateOf<Supplier?>(null) }
    var supNew by remember { mutableStateOf(false) }
    var receiving by remember { mutableStateOf<PurchaseOrder?>(null) }
    var cancelling by remember { mutableStateOf<PurchaseOrder?>(null) }
    val pending = store.pendingOrders()

    if (returningAny || returning != null) SupplierReturnDialog(store, user, returning, onClose = { returning = null; returningAny = false }, toast = toast)
    Column(Modifier.fillMaxSize().padding(dp(26))) {
        ScreenHeader("الموردين", "اطلب بضاعة من المورد، وسجّل استلامها لما توصل") {
            GhostBtn("↩ مرتجع لمورد", { returningAny = true }, Modifier.width(dp(200)), height = 56)
            Spacer(Modifier.width(dp(10)))
            PrimaryBtn("+ طلب جديد", { view = "new" }, Modifier.width(dp(190)), height = 56)
        }
        Spacer(Modifier.height(dp(16)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
            Chip("الطلبات المعلقة", view == "pending", { view = "pending" }, badge = pending.size.toString())
            Chip("الموردين", view == "suppliers", { view = "suppliers" }, badge = store.db.suppliers.size.toString())
        }
        Spacer(Modifier.height(dp(16)))
        when (view) {
            "new" -> NewOrder(store, toast, onDone = { view = "pending" }, onCancel = { view = "pending" })
            "suppliers" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(8))) {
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
            else -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                if (pending.isEmpty()) EmptyNote("مفيش طلبات معلقة", "اضغط «+ طلب جديد» عشان تطلب بضاعة من مورد.")
                pending.forEach { o ->
                    CardBox(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("طلب رقم ${o.id} · ${o.supplierName}", color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text("${fmtDate(o.date)} · ${o.lines.size} صنف", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                            }
                            Pill("مستني البضاعة", Pal.amber, Pal.amberSoft)
                        }
                        Spacer(Modifier.height(dp(8)))
                        o.lines.forEach { l ->
                            Row(Modifier.fillMaxWidth().padding(vertical = dp(3))) {
                                Text(l.name, color = Pal.ink, fontSize = fs(18), fontFamily = Body, modifier = Modifier.weight(1f))
                                Text(if (l.isPack) "× ${l.qty} علبة" else "× ${l.qty}", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                            }
                        }
                        Spacer(Modifier.height(dp(12)))
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            PrimaryBtn("تم الاستلام", { receiving = o }, Modifier.weight(1.3f), color = Pal.tealBtn, height = 52)
                            GhostBtn("PDF", { exportPdf(store, o, toast) }, Modifier.weight(0.8f), height = 52)
                            GhostBtn("واتساب", { whatsapp(store, o, toast) }, Modifier.weight(1f), height = 52)
                            GhostBtn("إلغاء الطلب", { cancelling = o }, Modifier.weight(1f), height = 52, tint = Pal.red)
                        }
                    }
                }
            }
        }
    }

    if (supNew || supEdit != null) SupplierDialog(store, supEdit, { supNew = false; supEdit = null }, toast)
    receiving?.let { o -> ReceiveDialog(store, o, { receiving = null }, toast) }
    cancelling?.let { o ->
        AlertDialog(
            onDismissRequest = { cancelling = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = { TextButton(onClick = { store.cancelOrder(o.id); cancelling = null; toast("اتلغى الطلب رقم ${o.id}") }) {
                Text("إلغاء الطلب", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) } },
            dismissButton = { TextButton(onClick = { cancelling = null }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("إلغاء الطلب رقم ${o.id}؟", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = { Text("المخزون مش هيتغير.", fontSize = fs(18), fontFamily = Body) }
        )
    }
}

@Composable
private fun EmptyNote(title: String, sub: String) {
    Column(Modifier.fillMaxWidth().padding(top = dp(50)), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
        Spacer(Modifier.height(dp(6)))
        Text(sub, color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
    }
}

@Composable
private fun ColumnScope.NewOrder(store: Store, toast: (String) -> Unit, onDone: () -> Unit, onCancel: () -> Unit) {
    var supId by remember { mutableStateOf(store.db.suppliers.firstOrNull()?.id ?: "") }
    var q by remember { mutableStateOf("") }
    var addSup by remember { mutableStateOf(false) }
    val lines = remember { mutableStateListOf<OrderLine>() }
    val items = store.liveItems
    val found = if (q.isBlank()) emptyList() else searchItems(items, q, 6)

    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(12))) {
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
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    found.forEach { it0 ->
                        Chip(it0.name, false, {
                            if (lines.none { l -> l.itemId == it0.id }) lines.add(OrderLine(it0.id, it0.name, 1, 0, if (it0.hasPack) it0.perPack else 1))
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
                        Chip("قطعة", !l.isPack, { lines[i] = l.copy(unit = 1) })
                        Chip("علبة", l.isPack, { lines[i] = l.copy(unit = pp) })
                    }
                    GhostBtn("+", { lines[i] = l.copy(qty = l.qty + 1) }, Modifier.width(dp(52)), height = 48)
                    BigField(l.qty.toString(), { v -> lines[i] = l.copy(qty = v.filter { it.isDigit() }.take(5).toIntOrNull() ?: 0) }, "0",
                        Modifier.width(dp(96)), height = 48, keyboardNumbers = true)
                    GhostBtn("−", { lines[i] = l.copy(qty = (l.qty - 1).coerceAtLeast(0)) }, Modifier.width(dp(52)), height = 48)
                    GhostBtn("شيل", { lines.removeAt(i) }, Modifier.width(dp(72)), height = 48, tint = Pal.red)
                }
            }
        }
    }
    Spacer(Modifier.height(dp(12)))
    val sup = store.db.suppliers.firstOrNull { it.id == supId }
    val ok = sup != null && lines.any { it.qty > 0 }
    Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
        PrimaryBtn("حفظ الطلب", {
            val o = store.createOrder(sup!!, lines.toList())
            toast("اتسجل الطلب رقم ${o.id} · مستني البضاعة"); onDone()
        }, Modifier.weight(1f), color = Pal.tealBtn, enabled = ok)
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
            TextButton(onClick = {
                if (name.isBlank()) { toast("اكتب اسم المورد"); return@TextButton }
                if (s == null) onCreated(store.newSupplier(name, phone, notes)) else store.upsertSupplier(s.copy(name = name.trim(), phone = phone.trim(), notes = notes.trim()))
                toast("اتحفظ: ${name.trim()}"); onDismiss()
            }) { Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = {
            Row {
                if (s != null) TextButton(onClick = { del = true }) { Text("مسح", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) }
                TextButton(onClick = onDismiss) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) }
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
        confirmButton = { TextButton(onClick = { store.deleteSupplier(s.id); toast("اتمسح: ${s.name}"); onDismiss() }) {
            Text("امسح", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) } },
        dismissButton = { TextButton(onClick = { del = false }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("مسح «${s.name}»؟", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = { Text("الطلبات القديمة بتفضل زي ما هي.", fontSize = fs(18), fontFamily = Body) }
    )
}

@Composable
private fun ReceiveDialog(store: Store, o: PurchaseOrder, onDismiss: () -> Unit, toast: (String) -> Unit) {
    var place by remember { mutableStateOf("shop") }
    val got = remember { mutableStateMapOf<String, String>().also { m -> o.lines.forEach { m[it.itemId] = it.qty.toString() } } }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = {
                store.receiveOrder(o.id, o.lines.associate { it.itemId to (got[it.itemId]?.toIntOrNull() ?: 0) }, place)
                toast(if (place == "wh") "اتسجل الاستلام، والبضاعة في المخزن" else "اتسجل الاستلام، والمخزون زاد"); onDismiss()
            }) { Text("تأكيد الاستلام", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("استلام طلب رقم ${o.id} · ${o.supplierName}", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(520)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("البضاعة وصلت فين؟", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Chip("في المحل", place == "shop", { place = "shop" })
                    Chip("في المخزن", place == "wh", { place = "wh" })
                }
                Text("اكتب الكمية اللي وصلت فعلًا. لو ناقصة، عدّلها.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                o.lines.forEach { l ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                        Column(Modifier.weight(1f)) {
                            Text(l.name, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text("المطلوب ${l.qtyText()}" + (if (l.isPack) " (${l.qty * l.unit} قطعة)" else ""), color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        }
                        BigField(got[l.itemId] ?: "", { v -> got[l.itemId] = v.filter { it.isDigit() }.take(5) }, "0", Modifier.width(dp(110)), height = 52, keyboardNumbers = true)
                    }
                }
            }
        }
    )
}
