package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import pos.data.Pay
import pos.data.Repair
import pos.data.Store
import pos.data.User
import pos.data.money
import pos.data.fmtDate
import pos.data.toIsoDate
import pos.data.today

/**
 * صيانة الموبايلات: جهاز بيدخل المحل بعطل، ليه كود بيتلزق عليه، وتكلفة تقديرية وسعر كشف منفصل.
 * مفيش غرامة تأخير — تاريخ التسليم تسجيل بس (قرار أستاذ عمرو).
 */
@Composable
fun RepairsScreen(store: Store, user: User, toast: (String) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Repair?>(null) }
    var collectId by remember { mutableStateOf(0L) }
    var freeId by remember { mutableStateOf(0L) }
    var filter by remember { mutableStateOf("open") }
    val all = store.repairs()
    val rows = when (filter) {
        "open" -> all.filter { it.status == "in" }
        "done" -> all.filter { it.status == "done" }
        "delivered" -> all.filter { it.status == "delivered" }
        else -> all
    }.sortedByDescending { it.id }

    Column(Modifier.fillMaxSize().padding(dp(14))) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
            Text("صيانة الموبايلات", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
            Text(
                "· ${all.count { it.status == "in" }} في الصيانة · ${all.count { it.status == "done" }} خلص · النهاردة ${all.count { it.receivedAt.startsWith(today()) }} استلام",
                color = Pal.ink2, fontSize = fs(13), fontFamily = Body, modifier = Modifier.weight(1f)
            )
            PrimaryBtn("+ جهاز جديد", { adding = true }, Modifier.width(dp(190)), height = 44)
        }
        Spacer(Modifier.height(dp(10)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
            Chip("في الصيانة", filter == "open", { filter = "open" })
            Chip("خلص ومستني التسليم", filter == "done", { filter = "done" })
            Chip("اتسلّم", filter == "delivered", { filter = "delivered" })
            Chip("الكل", filter == "all", { filter = "all" })
        }
        Spacer(Modifier.height(dp(10)))
        if (rows.isEmpty()) {
            CardBox(Modifier.fillMaxWidth()) {
                Text("مفيش أجهزة في القسم ده.", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                items(rows, key = { it.id }) { r -> RepairRow(store, r, toast, { editing = r }, { collectId = r.id }, { freeId = r.id }) }
            }
        }
    }

    if (adding) RepairDialog(store, null, toast) { adding = false }
    editing?.let { r -> RepairDialog(store, r, toast) { editing = null } }
    if (collectId > 0L) CollectRepairDialog(store, collectId, user, toast) { collectId = 0L }
    if (freeId > 0L) FreeRepairDialog(store, freeId, user, toast) { freeId = 0L }
}

@Composable
private fun RepairRow(store: Store, r: Repair, toast: (String) -> Unit, onEdit: () -> Unit, onCollect: () -> Unit, onFree: () -> Unit) {
    val (label, fg) = when (r.status) {
        "done" -> "خلص" to Pal.tealDeep
        "delivered" -> "اتسلّم" to Pal.green
        "canceled" -> "اتلغى" to Pal.ink2
        else -> "في الصيانة" to Pal.amber
    }
    CardBox(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Text(r.code, color = Pal.ink2, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Text(label, color = fg, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                Text(r.device.ifBlank { "جهاز" } + " · " + r.customerName.ifBlank { "بدون اسم" }, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                if (r.fault.isNotBlank()) Text("العطل: " + r.fault, color = Pal.ink2, fontSize = fs(15), fontFamily = Body, maxLines = 2)
                val bits = buildList {
                    if (r.estimate > 0) add("تقديري ${money(r.estimate)} ج.م")
                    if (r.inspectionFee > 0) add("كشف ${money(r.inspectionFee)} ج.م")
                    if (r.dueDate.isNotBlank()) add("التسليم ${r.dueDate}")
                    if (r.customerPhone.isNotBlank()) add(r.customerPhone)
                    if (r.imei.isNotBlank()) add("IMEI " + r.imei)
                }
                if (bits.isNotEmpty()) Text(bits.joinToString(" · "), color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                GhostBtn("إيصال", { printRepair(store, r, toast, label = false) }, Modifier.width(dp(90)), height = 42)
                GhostBtn("ليبل", { printRepair(store, r, toast, label = true) }, Modifier.width(dp(80)), height = 42)
                GhostBtn("تعديل", onEdit, Modifier.width(dp(100)), height = 42)
                if (r.status == "in") GhostBtn("خلص", { toast(store.repairSetStatus(r.id, "done") ?: "خلص — ${r.code}") }, Modifier.width(dp(90)), height = 42)
                if (r.status == "done") GhostBtn("اتسلّم — تحصيل", onCollect, Modifier.width(dp(150)), height = 42)
                if (r.status == "done") GhostBtn("تسليم من غير فلوس", onFree, Modifier.width(dp(200)), height = 42)
                if (r.status == "delivered" && r.invoiceId > 0L) Text("فاتورة " + r.invoiceId, color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                if (r.status == "delivered" && r.invoiceId == 0L) Text("اتسلّم من غير فلوس", color = Pal.amber, fontSize = fs(13), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
    }
}

@Composable
private fun RepairDialog(store: Store, existing: Repair?, toast: (String) -> Unit, onClose: () -> Unit) {
    var name by remember { mutableStateOf(existing?.customerName ?: "") }
    var phone by remember { mutableStateOf(existing?.customerPhone ?: "") }
    var device by remember { mutableStateOf(existing?.device ?: "") }
    var imei by remember { mutableStateOf(existing?.imei ?: "") }
    var fault by remember { mutableStateOf(existing?.fault ?: "") }
    var est by remember { mutableStateOf(if ((existing?.estimate ?: 0.0) > 0) money(existing!!.estimate) else "") }
    var fee by remember { mutableStateOf(if ((existing?.inspectionFee ?: 0.0) > 0) money(existing!!.inspectionFee) else "") }
    var due by remember { mutableStateOf(existing?.dueDate ?: "") }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var err by remember { mutableStateOf("") }

    WideAlertDialog(
        width = 560,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            // «سجّل الجهاز» في الفوتر المثبت — الفورم طويل، وعلى ٩٠٠×٦٠٠ كان بيقع تحت الشاشة
            PrimaryBtn(if (existing == null) "سجّل الجهاز" else "احفظ التعديل", {
                if (name.isBlank() && phone.isBlank()) { err = "اكتب اسم العميل أو تليفونه — لازم نعرف الجهاز بتاع مين."; return@PrimaryBtn }
                if (device.isBlank()) { err = "اكتب نوع الجهاز."; return@PrimaryBtn }
                val rec = (existing ?: Repair()).copy(
                    customerName = name.trim(), customerPhone = phone.trim(), device = device.trim(), imei = imei.trim(),
                    fault = fault.trim(), estimate = est.toDoubleOrNull() ?: 0.0, inspectionFee = fee.toDoubleOrNull() ?: 0.0,
                    dueDate = due.trim(), note = note.trim()
                )
                if (existing == null) {
                    val id = store.repairAdd(rec, by = "")
                    if (id > 0) {
                        val saved = store.repairById(id)
                        toast(store.lastWriteError() ?: ("اتسجل — كود الجهاز " + (saved?.code ?: "")))
                        if (saved != null) { printRepair(store, saved, toast, label = true); printRepair(store, saved, toast, label = false) }
                        onClose()
                    } else err = "مش قادر أسجل دلوقتي."
                } else { store.repairUpdate(rec); toast(store.lastWriteError() ?: ("اتحفظ — " + rec.code)); onClose() }
            }, Modifier.width(dp(240)), color = Pal.tealBtn, height = 58)
        },
        dismissButton = { TextButton(tip = "رجوع", onClick = onClose) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
        title = { Text(if (existing == null) "جهاز جديد للصيانة" else "تعديل " + existing.code, fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(510)), verticalArrangement = Arrangement.spacedBy(dp(9))) {
                Text("مفيش غرامة تأخير — تاريخ التسليم بيتسجل للتنظيم بس.", color = Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    BigField(name, { name = it.take(40) }, "اسم العميل", Modifier.weight(1.2f), 54)
                    BigField(phone, { phone = it.filter { c -> c.isDigit() || c == '+' }.take(15) }, "التليفون", Modifier.weight(1f), 54, keyboardNumbers = true)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    BigField(device, { device = it.take(40) }, "الجهاز (مثال: سامسونج A15)", Modifier.weight(1.2f), 54)
                    BigField(imei, { imei = it.filter { c -> c.isDigit() }.take(20) }, "IMEI / سريال (اختياري)", Modifier.weight(1f), 54, keyboardNumbers = true)
                }
                BigField(fault, { fault = it.take(120) }, "العطل زي ما العميل قاله", Modifier.fillMaxWidth(), 54)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    BigField(est, { est = it.filter { c -> c.isDigit() || c == '.' }.take(9) }, "تكلفة تقديرية (اختياري)", Modifier.weight(1f), 54, keyboardNumbers = true)
                    BigField(fee, { fee = it.filter { c -> c.isDigit() || c == '.' }.take(9) }, "سعر الكشف على العطل", Modifier.weight(1f), 54, keyboardNumbers = true)
                }
                BigField(fmtDate(due), { due = toIsoDate(it.take(10)) }, "تاريخ التسليم (يوم-شهر-سنة، اختياري)", Modifier.fillMaxWidth(), 54)
                BigField(note, { note = it.take(120) }, "ملاحظات داخلية (اختياري)", Modifier.fillMaxWidth(), 54)
                if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
    )
}

/** طباعة ورق الصيانة: ليبل الجهاز أو إيصال العميل. أي خطأ في الطابعة بيرجع كرسالة، مش بيوقف التسجيل. */
private fun printRepair(store: Store, r: Repair, toast: (String) -> Unit, label: Boolean) {
    val s = store.db.settings
    val img = if (label) pos.print.RepairPrint.label(r, s.shopName) else pos.print.RepairPrint.slip(r, s.shopName, s.repairSlipMsg, pos.data.nowStamp())
    val err = pos.print.Printers.print(img, s, label = label)
    if (err != null) toast(err) else toast((if (label) "اتطبع ليبل " else "اتطبع إيصال ") + r.code)
}

/** تحصيل الصيانة عند التسليم: كشف + تصليح + قطع غيار = فاتورة بيع حقيقية وقيد في الدرج والتقرير في نفس اللحظة */
@Composable
private fun CollectRepairDialog(store: Store, id: Long, user: User, toast: (String) -> Unit, onClose: () -> Unit) {
    val r0 = store.db.repairs.firstOrNull { it.id == id }
    if (r0 == null) { onClose(); return }
    fun num(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()
    var ins by remember { mutableStateOf(if (r0.inspectionFee > 0) num(r0.inspectionFee) else "") }
    var rep by remember { mutableStateOf(if (r0.estimate > 0) num(r0.estimate) else "") }
    var prt by remember { mutableStateOf("") }
    var pcost by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(Pay.CASH) }
    var err by remember { mutableStateOf("") }
    val total = Math.round(((ins.toDoubleOrNull() ?: 0.0) + (rep.toDoubleOrNull() ?: 0.0) + (prt.toDoubleOrNull() ?: 0.0)) * 100.0) / 100.0
    WideAlertDialog(width = 760, maxHeight = 560,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            PrimaryBtn("حصّل " + money(total) + " ج.م", {
                val (inv, e) = store.collectRepair(id, ins.toDoubleOrNull() ?: 0.0, rep.toDoubleOrNull() ?: 0.0, prt.toDoubleOrNull() ?: 0.0, method, user, pcost.toDoubleOrNull() ?: 0.0)
                if (e != null) err = e else { toast("اتحصّل " + money(total) + " ج.م — فاتورة رقم " + inv); onClose() }
            }, Modifier.width(dp(320)), height = 56, enabled = total > 0.004)
        },
        dismissButton = { TextButton(onClick = onClose) { Text("رجوع", fontSize = fs(19), fontFamily = Body) } },
        title = { Text("تسليم جهاز — " + r0.code, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text(r0.customerName + " · " + r0.device + (if (r0.fault.isNotBlank()) " · " + r0.fault else ""), color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(ins, { v -> ins = v.filter { c -> c.isDigit() || c == '.' }.take(9); err = "" }, "سعر الكشف", Modifier.width(dp(200)), height = 56, keyboardNumbers = true)
                    BigField(rep, { v -> rep = v.filter { c -> c.isDigit() || c == '.' }.take(9); err = "" }, "تكلفة التصليح", Modifier.width(dp(200)), height = 56, keyboardNumbers = true)
                    BigField(prt, { v -> prt = v.filter { c -> c.isDigit() || c == '.' }.take(9); err = "" }, "قطع غيار على العميل", Modifier.width(dp(220)), height = 56, keyboardNumbers = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(pcost, { v -> pcost = v.filter { c -> c.isDigit() || c == '.' }.take(9); err = "" }, "تكلفة قطع الغيار (دفعها المحل)", Modifier.width(dp(320)), height = 56, keyboardNumbers = true)
                    Text("بتخصم من الربح — مش بتتحسب على العميل", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                }
                Text("الإجمالي " + money(total) + " ج.م", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                Text("طريقة الدفع", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Pay.all.forEach { k -> Chip(Pay.label(k), method == k, { method = k; err = "" }) }
                }
                Text("المبلغ هيتسجل في الدرج والتقرير في نفس اللحظة، والفاتورة بتتربط بالجهاز.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        })
}

/** تسليم جهاز من غير فلوس (ضمان أو إصلاح ما اتحصّلش): السبب إلزامي وبيتكتب على الجهاز مع مين وامتى.
 *  مفيش فاتورة ومفيش حركة درج، بس مفيش تسليم صامت كمان. */
@Composable
private fun FreeRepairDialog(store: Store, id: Long, user: User, toast: (String) -> Unit, onClose: () -> Unit) {
    val r0 = store.db.repairs.firstOrNull { it.id == id }
    if (r0 == null) { onClose(); return }
    var reason by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    WideAlertDialog(width = 640,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            PrimaryBtn("سلّم من غير فلوس", {
                val e = store.deliverRepairFree(id, reason, user)
                if (e != null) err = e else { toast("اتسلّم من غير فلوس — " + r0.code); onClose() }
            }, Modifier.width(dp(260)), height = 56)
        },
        dismissButton = { TextButton(onClick = onClose) { Text("رجوع", fontSize = fs(19), fontFamily = Body) } },
        title = { Text("تسليم " + r0.code + " من غير فلوس", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(590)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text(r0.customerName + " · " + r0.device, color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                Text("مفيش فاتورة ومفيش فلوس في الدرج. السبب بيتكتب على الجهاز باسم اللي سلّم ووقته.", color = Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                BigField(reason, { v -> reason = v.take(80); err = "" }, "السبب (مثال: ضمان — العيب رجع تاني)", Modifier.fillMaxWidth(), height = 56)
                if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        })
}
