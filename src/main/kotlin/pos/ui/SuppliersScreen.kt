package pos.ui

import pos.ltr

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

/** تطبيع رقم واتساب: 00 بيتقص، 01xxxxxxxxx و 1xxxxxxxxx بيتحولوا لـ 201xxxxxxxxx. بيرجع "" لو الرقم مش صالح (أقل من 10 أرقام قومية) — وممنوع فتح wa.me برقم فاضي أبدًا */
internal fun waNumber(p: String): String {
    var d = p.filter { it.isDigit() }
    if (d.startsWith("00")) d = d.drop(2)
    if (d.startsWith("0")) d = "2" + d
    else if (d.startsWith("1") && d.length == 10) d = "2" + d
    return if (d.length >= 12 || (d.length >= 11 && !d.startsWith("20"))) d else ""
}

private fun openFile(f: File) { try { java.awt.Desktop.getDesktop().open(f) } catch (_: Throwable) {} }

private fun exportPdf(store: Store, o0: PurchaseOrder, toast: (String) -> Unit, prices: Boolean = false) {
    try {
        store.ensurePoNumber(o0)
        val o = store.db.orders.firstOrNull { it.id == o0.id } ?: o0
        val f = OrderPdf.save(o, store.db.settings.shopName, File(store.dir, "orders"), prices)
        toast("اتحفظ PDF الطلب ${o.number}")
        openFile(f)
    } catch (t: Throwable) { toast("معرفتش أعمل الـ PDF") }
}

private fun whatsapp(store: Store, o0: PurchaseOrder, toast: (String) -> Unit, askPhone: (PurchaseOrder) -> Unit) {
    store.ensurePoNumber(o0)
    val o = store.db.orders.firstOrNull { it.id == o0.id } ?: o0
    val body = buildString {
        append("طلب توريد ${o.number} من ${store.db.settings.shopName}\n")
        o.lines.forEach { append("- ${it.name}: ${it.qtyText()}\n") }
    }
    val num = waNumber(o.supplierPhone)
    if (num.isBlank()) { askPhone(o); return }   // مفيش رقم صالح: بنسأل عنه مرة ونحفظه على الطلب، وممنوع الفتح من غيره
    val enc = java.net.URLEncoder.encode(body, "UTF-8").replace("+", "%20")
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
    var reversing by remember { mutableStateOf<PurchaseOrder?>(null) }
    var cancelling by remember { mutableStateOf<PurchaseOrder?>(null) }
    var paying by remember { mutableStateOf<Supplier?>(null) }
    var statement by remember { mutableStateOf<Supplier?>(null) }
    var phoneAsk by remember { mutableStateOf<PurchaseOrder?>(null) }
    var poQ by remember { mutableStateOf("") }
    // بحث برقم الطلب: بيتجاهل حروف وشرط (PO-2026-011 = 2026011)؛ لو الاستعلام كله حروف من غير أرقام بيطابق النص زي ما هو (ومش بيرجع كل حاجة)
    fun poKey(s: String) = s.filter { it.isDigit() }
    fun poMatch(o: PurchaseOrder): Boolean {
        val raw = poQ.trim()
        if (raw.isEmpty()) return true
        val q = poKey(raw)
        if (q.isNotEmpty()) return poKey(o.number).contains(q) || o.id.toString().contains(q)
        return o.number.contains(raw, ignoreCase = true)
    }
    val pending = store.openOrders().filter { poMatch(it) }
    val done = store.doneOrders().filter { poMatch(it) }
    var detail by remember { mutableStateOf<Long?>(null) }

    if (returningAny || returning != null) SupplierReturnDialog(store, user, returning, onClose = { returning = null; returningAny = false }, toast = toast)
    Column(Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8))) {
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
                    Chip("المفتوحة", view == "pending", { view = "pending" }, badge = store.openOrders().size.toString())
                    Chip("المستلمة والملغية", view == "done", { view = "done" }, badge = store.doneOrders().size.toString())
                }
                Spacer(Modifier.height(dp(8)))
                BigField(poQ, { poQ = it }, "ابحث برقم الطلب (مثلًا 2026-011)…", Modifier.fillMaxWidth(), height = 52)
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
                            .padding(dp(16)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // الدوس على اسم المورد بس بيفتح التعديل — أزرار الكارت (سداد/كشف حساب/مرتجع) كانت بتتبلع
                        Column(Modifier.weight(1f).clickable { supEdit = s }) {
                            Text(s.name, color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body)
                            val sub = listOf(s.phone, s.notes).filter { it.isNotBlank() }.joinToString(" · ")
                            if (sub.isNotEmpty()) Text(sub, color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                        }
                        val pc = store.pendingCount(s.id)
                        val bal = store.creditOf(s.id)
                        val owed = store.owedTo(s.id)
                        val ex = store.openExchanges(s.id).size
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                            if (owed > 0.004) Pill("لهم علينا ${money(owed)} ج.م", Pal.red, Pal.amberSoft)
                            if (bal > 0) Pill("رصيدك عنده ${money(bal)} ج.م", Pal.tealDeep, Pal.sand)
                            if (ex > 0) Pill("$ex تبديل معلّق", Pal.amber, Pal.amberSoft)
                            if (pc > 0) Pill("$pc طلب معلق", Pal.amber, Pal.amberSoft)
                            if (owed > 0.004) GhostBtn("سداد", { paying = s }, Modifier.width(dp(90)), height = 44)
                            GhostBtn("كشف حساب", { statement = s }, Modifier.width(dp(140)), height = 44)
                            if (ex > 0) GhostBtn("قفل التبديل", { store.openExchanges(s.id).firstOrNull()?.let { e -> store.closeExchange(e.id); toast("اتقفل التبديل ${ltr("#${e.id}")} من غير استلام") } }, Modifier.width(dp(130)), height = 44)
                            GhostBtn("مرتجع", { returning = s }, Modifier.width(dp(90)), height = 44)
                        }
                    }
                }
            }
            else -> ScrollCol(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                val list = if (view == "done") done else pending
                if (list.isEmpty()) {
                    if (poQ.isNotBlank()) EmptyNote("مفيش نتائج", "مفيش طلب رقمه يطابق «${poQ.trim()}». جرّب جزء من الرقم من غير حروف أو شرط.")
                    else EmptyNote(if (view == "done") "مفيش طلبات قديمة" else "مفيش طلبات مفتوحة", if (view == "done") "الطلبات المستلمة والملغية بتظهر هنا." else "اضغط «+ طلب توريد جديد» عشان تطلب بضاعة من مورد.")
                }
                list.forEach { o ->
                    OrderCard(store, o, toast, onReceive = { receiving = o }, onCancel = { cancelling = o }, onAskPhone = { phoneAsk = it })
                    if (user.allows("suppliers") && store.lastReceiptOf(o.id) != null) GhostBtn("تراجع عن آخر استلام (لو اتسجل غلط)", { reversing = o }, Modifier.width(dp(380)), height = 44)
                }
            }
        }
    }

    if (supNew || supEdit != null) SupplierDialog(store, supEdit, { supNew = false; supEdit = null }, toast)
    receiving?.let { o -> ReceiveDialog(store, o, { receiving = null }, toast) }
    reversing?.let { o ->
        val rec = store.lastReceiptOf(o.id)
        if (rec == null) { reversing = null } else {
            var reason by remember(rec.id) { mutableStateOf("") }
            var err by remember(rec.id) { mutableStateOf(store.canReverseReceipt(rec) ?: "") }
            WideAlertDialog(width = 548, 
                onDismissRequest = { reversing = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
                confirmButton = {
                    TextButton(tip = "تراجع", onClick = {
                        val e = store.reverseReceipt(rec.id, user, reason)
                        if (e != null) err = e else { reversing = null; toast("اتراجع عن الاستلام، والمخزون نقص ورجع الطلب لمرحلته") }
                    }, enabled = reason.isNotBlank()) { Text("تراجع عن الاستلام", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = if (reason.isNotBlank()) Pal.red else Pal.ink2) }
                },
                dismissButton = { TextButton(tip = "رجوع", onClick = { reversing = null }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
                title = { Text("تراجع عن استلام ${o.number.ifBlank { o.id.toString() }}؟", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
                text = {
                    Column(Modifier.width(dp(500)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                        rec.items.forEach { Text("${it.name}: -${it.shopPcs + it.whPcs} قطعة", color = Pal.ink, fontSize = fs(17), fontFamily = Body) }
                        Text("هينقص المخزون بالكميات دي ويتلغي دين المورد بتاعها. بيتمنع لو اتباع منها حاجة أو اتدفع للمورد.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        BigField(reason, { reason = it.take(120); err = "" }, "السبب (إجباري)", Modifier.fillMaxWidth(), height = 58)
                        if (err.isNotEmpty()) Text(err, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                }
            )
        }
    }
    paying?.let { s -> PaySupplierDialog(store, s, user, { paying = null }, toast) }
    statement?.let { s -> StatementDialog(store, s) { statement = null } }
    phoneAsk?.let { o ->
        var ph by remember { mutableStateOf("") }
        WideAlertDialog(
            width = 468,
            onDismissRequest = { phoneAsk = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = { TextButton(tip = "حفظ وإرسال", onClick = {
                if (waNumber(ph).isBlank()) { toast("اكتب رقم واتساب صحيح (مثلًا 01xxxxxxxxx)"); return@TextButton }
                store.setOrderPhone(o.id, ph.trim())
                val updated = store.db.orders.firstOrNull { it.id == o.id } ?: return@TextButton
                phoneAsk = null
                whatsapp(store, updated, toast) { phoneAsk = it }
            }) { Text("حفظ وابعت", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
            dismissButton = { TextButton(tip = "إلغاء", onClick = { phoneAsk = null }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("تليفون المورد ناقص", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(420)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    Text("الطلب ${o.number.ifBlank { ltr("#" + o.id) }} ملوش تليفون واتساب صالح. اكتبه مرة وهيتسجل على الطلب:", fontSize = fs(17), fontFamily = Body, color = Pal.ink)
                    BigField(ph, { ph = it.filter { c -> c.isDigit() || c == '+' }.take(15) }, "01xxxxxxxxx", Modifier.fillMaxWidth(), height = 54, keyboardNumbers = true)
                }
            }
        )
    }
    cancelling?.let { o ->
        WideAlertDialog(
            width = 488,
            onDismissRequest = { cancelling = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = { TextButton(tip = "إلغاء الطلب", onClick = { store.cancelOrder(o.id); cancelling = null; toast("اتلغى الطلب ${o.number.ifBlank { o.id.toString() }}") }) {
                Text("إلغاء الطلب", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) } },
            dismissButton = { TextButton(tip = "رجوع", onClick = { cancelling = null }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("إلغاء الطلب ${o.number.ifBlank { o.id.toString() }}؟", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = { Text("المخزون مش هيتغير.", fontSize = fs(18), fontFamily = Body) }
        )
    }
}

/** سداد لمورد: كامل أو جزئي، من الدرج أو تحويل */
@Composable
private fun PaySupplierDialog(store: Store, s: Supplier, user: User, onDismiss: () -> Unit, toast: (String) -> Unit) {
    val owed = store.owedTo(s.id)
    var amount by remember { mutableStateOf(if (owed % 1.0 == 0.0) owed.toInt().toString() else owed.toString()) }
    var method by remember { mutableStateOf(Pay.CASH) }
    WideAlertDialog(
        width = 488,
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "تأكيد السداد", onClick = {
                val a = amount.replace(",", "").toDoubleOrNull() ?: 0.0
                val err = store.paySupplier(s, 0, a, method, user)
                if (err != null) toast(err) else { toast("اتسدد ${money(a)} ج.م لـ ${s.name}" + (if (method == Pay.CASH) " من الدرج" else "")); onDismiss() }
            }) { Text("سداد", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onDismiss) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("سداد لـ ${s.name}", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(440)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text("المستحق ليه: ${money(owed)} ج.م", color = Pal.red, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                BigField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' || c == ',' } }, "المبلغ", Modifier.fillMaxWidth(), height = 56, keyboardNumbers = true)
                PayMethodsRow(store, method, { method = it }, cashLabel = "من الدرج", extra = listOf(Pay.OUTSIDE to "اتدفع من بره الدرج"))
                Text("السداد من الدرج بيتسجل مصروف «سداد مورد» عشان حساب الشيفت يفضل مظبوط.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
        }
    )
}

/** كشف حساب مورد: فواتير الشراء المتتبعة والمدفوع والباقي + دفعات السداد */
@Composable
private fun StatementDialog(store: Store, s: Supplier, onDismiss: () -> Unit) {
    val tracked = store.db.purchases.filter { it.supplierId == s.id && it.kind.isBlank() && it.paidNow != null }.sortedByDescending { it.id }
    val pays = store.db.supPayments.filter { it.supplierId == s.id }.sortedByDescending { it.id }
    WideAlertDialog(width = 608, 
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(tip = "إغلاق", onClick = onDismiss) { Text("إغلاق", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body) } },
        title = { Text("كشف حساب ${s.name}", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            ScrollCol(Modifier.width(dp(560)).heightIn(max = dp(440)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("المستحق ليه دلوقتي: ${money(store.owedTo(s.id))} ج.م", color = Pal.red, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                if (tracked.isEmpty() && pays.isEmpty()) Text("مفيش فواتير آجل ولا دفعات مسجلة لسه. الفواتير الجديدة بتتتبع من هنا.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                // دفعات «على الحساب» بتتوزع على الفواتير من الأقدم للأحدث للعرض بس
                var acct = pays.filter { it.purchaseId == 0L }.sumOf { it.amount }
                val extra = HashMap<Long, Double>()
                tracked.sortedBy { it.id }.forEach { p ->
                    val take = minOf(acct, store.owedOn(p)); extra[p.id] = take; acct -= take
                }
                tracked.forEach { p ->
                    val paid = (p.paidNow ?: 0.0) + store.paidOf(p.id) + (extra[p.id] ?: 0.0)
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(10))).background(Pal.sand).padding(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("فاتورة شراء ${ltr("#${p.id}")} · ${p.date}", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text("الإجمالي ${money(p.total)} · المدفوع ${money(paid)} · الباقي ${money(store.owedOn(p) - (extra[p.id] ?: 0.0))}", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        }
                    }
                }
                pays.forEach { p ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(10))).background(Pal.tealSoft).padding(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("سداد ${money(p.amount)} ج.م · ${p.date} · ${Pay.label(p.method)}" + (if (p.purchaseId > 0) " · فاتورة ${ltr("#${p.purchaseId}")}" else " (على الحساب)"), color = Pal.ink, fontSize = fs(16), fontFamily = Body)
                            if (p.by.isNotBlank()) Text("بواسطة ${p.by}", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        }
                    }
                }
            }
        }
    )
}

private fun statusPill(o: PurchaseOrder): Triple<String, androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color> = when (o.status) {
    "draft" -> Triple("مسودة", Pal.ink2, Pal.sand)
    "pending" -> Triple("اتبعت للمورد", Pal.amber, Pal.amberSoft)
    "partial" -> Triple("استلام جزئي", Pal.amber, Pal.amberSoft)
    "received" -> Triple("اتسلّم", Pal.tealDeep, Pal.sand)
    else -> Triple("ملغي", Pal.red, Pal.sand)
}

@Composable
private fun OrderCard(store: Store, o: PurchaseOrder, toast: (String) -> Unit, onReceive: () -> Unit, onCancel: () -> Unit, onAskPhone: (PurchaseOrder) -> Unit) {
    var pdfPrices by remember { mutableStateOf(false) }
    var pickSupplier by remember { mutableStateOf(false) }
    CardBox(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${o.supplierName.ifBlank { "بدون مورد" }} · طلب ${o.number.ifBlank { if (o.status == "draft") "مسودة" else ltr("#" + o.id) }}", color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body)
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
                GhostBtn("واتساب", { whatsapp(store, o, toast, onAskPhone) }, Modifier.weight(1f), height = 52)
                GhostBtn("إلغاء الطلب", onCancel, Modifier.weight(1f), height = 52, tint = Pal.red)
            }
        }
    }
    if (pickSupplier) WideAlertDialog(width = 508, 
        onDismissRequest = { pickSupplier = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {},
        dismissButton = { TextButton(tip = "رجوع", onClick = { pickSupplier = false }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("اختار المورد للطلب ${o.number.ifBlank { ltr("#" + o.id) }}", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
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
            toast(store.lastWriteError() ?: ("اتسجل الطلب ${o.number} · مستني البضاعة")); onDone()
        }, Modifier.weight(1.4f), color = Pal.tealBtn, enabled = ok)
        GhostBtn("حفظ كمسودة", {
            val o = store.createOrder(sup!!, lines.toList(), true, note)
            toast(store.lastWriteError() ?: ("اتحفظت المسودة")); onDone()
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
    WideAlertDialog(
        width = 488,
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "حفظ", onClick = {
                if (name.isBlank()) { toast("اكتب اسم المورد"); return@TextButton }
                if (s == null) onCreated(store.newSupplier(name, phone, notes)) else store.upsertSupplier(s.copy(name = name.trim(), phone = phone.trim(), notes = notes.trim()))
                val e2 = store.lastWriteError()
                if (e2 != null) toast(e2) else { toast("اتحفظ: ${name.trim()}"); onDismiss() }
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
    if (del && s != null) WideAlertDialog(width = 568, 
        onDismissRequest = { del = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(tip = "امسح", onClick = {
            store.deleteSupplier(s.id)
            val we = store.lastWriteError()
            if (we != null) toast(we) else { toast("اتمسح: ${s.name}"); onDismiss() }
        }) {
            Text("امسح", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) } },
        dismissButton = { TextButton(tip = "إلغاء", onClick = { del = false }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("مسح «${s.name}»؟", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = { Text("الطلبات القديمة بتفضل زي ما هي.", fontSize = fs(18), fontFamily = Body) }
    )
}

@Composable
private fun ReceiveDialog(store: Store, o: PurchaseOrder, onDismiss: () -> Unit, toast: (String) -> Unit) {
    val got = remember { mutableStateMapOf<String, String>().also { m -> o.lines.forEach { m[it.itemId] = (it.qty - it.receivedQty).coerceAtLeast(0).toString() } } }
    val dest = remember { mutableStateMapOf<String, String>() }   // shop | wh | split لكل سطر
    val whNs = remember { mutableStateMapOf<String, String>() }   // جزء المخزن لو تقسيم
    val prices = remember { mutableStateMapOf<String, String>() } // سعر الشراء الفعلي لو المورد غيّر
    var closeAnyway by remember { mutableStateOf(false) }
    WideAlertDialog(width = 568, 
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "تأكيد الاستلام", onClick = {
                val actual = o.lines.mapNotNull { l -> val t = prices[l.itemId]?.replace(",", "")?.toDoubleOrNull(); if (t != null && t > 0) l.itemId to t else null }.toMap()
                val whNow = o.lines.mapNotNull { l ->
                    val g = got[l.itemId]?.toIntOrNull() ?: 0
                    val d = dest[l.itemId] ?: "shop"
                    val wh = if (d == "wh") g else if (d == "split") (whNs[l.itemId]?.toIntOrNull() ?: 0).coerceIn(0, g) else 0
                    if (wh > 0) l.itemId to wh else null
                }.toMap()
                val ok = store.receiveOrder(o.id, o.lines.associate { it.itemId to (got[it.itemId]?.toIntOrNull() ?: 0) }, "shop", closeAnyway, actual, whNow)
                if (!ok) toast(store.writeBlockReason() ?: store.writeFailed() ?: "الاستلام ماتسجّلش — حاول تاني")
                else { toast("اتسجل الاستلام، والمخزون زاد"); onDismiss() }
            }) { Text("تأكيد الاستلام", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onDismiss) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("استلام طلب ${o.number.ifBlank { o.id.toString() }} · ${o.supplierName}", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(520)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Chip("اقفل الطلب حتى لو ناقص", closeAnyway, { closeAnyway = !closeAnyway })
                Text("اكتب الكمية اللي وصلت المرة دي وحدد رايحة فين. لو المورد غيّر سعر صنف، عدّله في خانة السعر. لو ناقصة الطلب بيفضل مفتوح للباقي.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                o.lines.forEach { l ->
                    val d0 = dest[l.itemId] ?: "shop"
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                        Column(Modifier.weight(1f)) {
                            Text(l.name, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text("المطلوب ${l.qtyText()}" + (if (l.receivedQty > 0) " · وصل قبل كده ${l.receivedQty}" else "") + (if (l.isPack) " (${l.qty * l.unit} قطعة)" else ""), color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                        }
                        BigField(got[l.itemId] ?: "", { v -> got[l.itemId] = v.filter { it.isDigit() }.take(5) }, "0", Modifier.width(dp(110)), height = 52, keyboardNumbers = true)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Chip("المحل", d0 == "shop", { dest[l.itemId] = "shop" })
                        Chip("المخزن", d0 == "wh", { dest[l.itemId] = "wh" })
                        Chip("تقسيم", d0 == "split", { dest[l.itemId] = "split" })
                        Spacer(Modifier.weight(1f))
                        BigField(prices[l.itemId] ?: (if (l.price > 0) (if (l.price % 1.0 == 0.0) l.price.toInt().toString() else l.price.toString()) else ""),
                            { v -> prices[l.itemId] = v.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                            "سعر ${l.unitWord.ifBlank { "القطعة" }} الفعلي", Modifier.width(dp(150)), height = 46, keyboardNumbers = true)
                    }
                    if (d0 == "split") {
                        val g0 = got[l.itemId]?.toIntOrNull() ?: 0
                        val w0 = whNs[l.itemId]?.toIntOrNull() ?: 0
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(dp(14))) {
                            Column(verticalArrangement = Arrangement.spacedBy(dp(4))) {
                                Text("للمخزن", color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                                BigField(whNs[l.itemId] ?: "", { v -> whNs[l.itemId] = v.filter { it.isDigit() }.take(5) }, "0", Modifier.width(dp(150)), height = 52, keyboardNumbers = true)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(dp(4))) {
                                Text("للمحل (الباقي)", color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Box(Modifier.width(dp(150)).height(dp(52)).clip(RoundedCornerShape(dp(10))).background(Pal.sand)
                                    .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(10))), contentAlignment = Alignment.Center) {
                                    Text("${(g0 - w0).coerceAtLeast(0)}", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                                }
                            }
                        }
                    }
                }
            }
        }
    )
}
