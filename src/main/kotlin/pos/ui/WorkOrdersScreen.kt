package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import pos.data.*

/**
 * أوامر التركيب والشغل الخارجي (كاميرات): عميل وعنوان وفني وميعاد والأعمال المطلوبة.
 * الفني بيسجل وصوله وخروجه وتقريره من الموقع، وتسليم الأجهزة جزء من الأمر مش طلب توصيل.
 */
@Composable
fun WorkOrdersScreen(store: Store, user: User, toast: (String) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("open") }
    var contracts by remember { mutableStateOf(false) }
    var quotes by remember { mutableStateOf(false) }
    var serials by remember { mutableStateOf(false) }
    var comms by remember { mutableStateOf(false) }
    var schedule by remember { mutableStateOf(false) }
    var collectId by remember { mutableStateOf("") }
    var more by remember { mutableStateOf(false) }
    var openId by remember { mutableStateOf("") }
    val all = store.workOrdersLive()
    val late = store.workOrdersLate()
    val shown = when (filter) {
        "open" -> all.filter { it.open }
        "late" -> late
        "done" -> all.filter { !it.open }
        else -> all
    }
    Column(Modifier.fillMaxSize().padding(dp(16))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("أوامر الشغل والتركيب", color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.width(dp(10)))
            Text("كاميرات مراقبة · بند ٣.١٢", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            Spacer(Modifier.weight(1f))
            GhostBtn("المزيد ›", { more = true }, Modifier.width(dp(150)), height = 52)
            Spacer(Modifier.width(dp(8)))
            PrimaryBtn("أمر شغل جديد +", { adding = true }, Modifier.width(dp(215)), height = 52)
        }
        Spacer(Modifier.height(dp(6)))
        // حالات النهاردة: عدّاد لكل حالة، والضغط عليه بيفلتر الجدول
        Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
            Text("حالات النهاردة", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
            // الحالات اللي فيها أوامر بس — صفر مش محتاج شريحة، والصف مايتقصّش
            WORK_ORDER_STATUSES.filter { s0 -> all.any { it.status == s0 } }.forEach { s0 ->
                Chip(workOrderShortLabel(s0) + " " + all.count { it.status == s0 }, filter == s0,
                     { filter = if (filter == s0) "all" else s0 })
            }
            if (late.isNotEmpty()) Chip("متأخر " + late.size, filter == "late", { filter = if (filter == "late") "all" else "late" })
            Chip("الكل " + all.size, filter == "all", { filter = "all" })
            val techCounts = all.filter { it.open }
                .groupingBy { if (it.technician.isBlank()) "مش متعيّن" else it.technician }
                .eachCount().entries.sortedByDescending { it.value }
            if (techCounts.isNotEmpty()) {
                Spacer(Modifier.weight(1f))
                Text("الفنيين: " + techCounts.joinToString(" · ") { it.key + " " + it.value + " أمر" },
                     color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(dp(6)))
        CardBox(Modifier.fillMaxWidth().weight(1f)) {
          BoxWithConstraints(Modifier.fillMaxSize()) {
            // على شاشة ضيقة «النوع» بيتدمج جوه «الجهاز» («تركيب · 2 كاميرات») بدل ما الجهاز يتقص
            val compact = maxWidth < dp(1080)
            Column(Modifier.fillMaxSize()) {
                WorkOrderTableHeader(compact)
                Box(Modifier.fillMaxWidth().height(dp(1)).background(Pal.hair))
                if (shown.isEmpty()) {
                    Text(if (all.isEmpty()) "مفيش أوامر شغل لسه. اضغط «أمر شغل جديد +» واكتب العميل والعنوان والفني والأعمال المطلوبة."
                         else "مفيش أوامر في الحالة دي.",
                        color = Pal.ink2, fontSize = fs(18), fontFamily = Body, modifier = Modifier.padding(dp(14)))
                } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    shown.forEach { o ->
                        WorkOrderTableRow(store, o, compact) { openId = o.id }
                        Box(Modifier.fillMaxWidth().height(dp(1)).background(Pal.hair))
                    }
                }
            }
          }
        }
    }
    if (openId.isNotBlank()) {
        val o = all.firstOrNull { it.id == openId }
        if (o == null) openId = "" else WideAlertDialog(width = 840,
            onDismissRequest = { openId = "" }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = { TextButton(onClick = { openId = "" }) { Text("إغلاق", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
            dismissButton = {},
            title = { Text("أمر " + o.no + " · " + workOrderKindLabel(o.kind) + " · " + o.customerName, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(780)).heightIn(max = dp(430)).verticalScroll(rememberScrollState())) {
                    WorkOrderCard(store, o, user, toast) { openId = ""; collectId = o.id }
                }
            })
    }
    if (more) MoreWorkOrderActions(onClose = { more = false },
        open = { k -> more = false; when (k) { "contracts" -> contracts = true; "quotes" -> quotes = true; "serials" -> serials = true; "comms" -> comms = true; "schedule" -> schedule = true } })
    if (collectId.isNotBlank()) CollectWorkOrderDialog(store, collectId, user, toast) { collectId = "" }
    if (adding) NewWorkOrderDialog(store, user, toast) { adding = false }
    if (contracts) ContractsDialog(store, user, toast) { contracts = false }
    if (quotes) QuotesDialog(store, user, toast) { quotes = false }
    if (serials) SerialsDialog(store, toast) { serials = false }
    if (comms) TechCommissionsDialog(store) { comms = false }
    if (schedule) TechScheduleDialog(store) { schedule = false }
}

/** حالات أمر الشغل زي ما هي متخزنة — العرض بس بيتظبط، مفيش حالة جديدة بتتخترع */
val WORK_ORDER_STATUSES = listOf("new", "scheduled", "onway", "working", "done", "canceled")

private val WO_COLS = listOf(84, 0, 58, 0, 82, 104, 82, 80)

/** تسمية قصيرة للجدول والشريحة — الحالة المخزنة زي ما هي، ده عرض بس */
fun workOrderShortLabel(s: String): String = when (s) {
    "new" -> "جديد"
    "scheduled" -> "متعيّن"
    "onway" -> "في الطريق"
    "working" -> "شغال"
    "done" -> "خلص"
    "canceled" -> "ملغي"
    else -> s
}

/** موعد قصير يبان كامل في العمود: اليوم 5م · بكرة 10ص · 12 ديسمبر */
fun workOrderDueShort(dueAt: String): String {
    if (dueAt.isBlank()) return "—"
    val d = runCatching { java.time.LocalDate.parse(dueAt.take(10)) }.getOrNull() ?: return "—"
    val today = java.time.LocalDate.now()
    val day = when (d) {
        today -> "اليوم"
        today.plusDays(1) -> "بكرة"
        today.minusDays(1) -> "امبارح"
        else -> fmtDate(dueAt.take(10))
    }
    val hm = fmtTime(dueAt)                       // HH:mm أو فاضي
    val hh = hm.take(2).toIntOrNull() ?: return day
    val mm = hm.drop(3).take(2)
    val h12 = if (hh % 12 == 0) 12 else hh % 12
    val clock = h12.toString() + (if (mm != "00") ":" + mm else "") + (if (hh < 12) "ص" else "م")
    return day + " " + clock
}

@Composable
private fun WorkOrderTableHeader(compact: Boolean) {
    val labels = if (compact) listOf("الأمر", "العميل", "الجهاز", "الفني", "الموعد", "الحالة", "إجراء")
                 else listOf("الأمر", "العميل", "النوع", "الجهاز", "الفني", "الموعد", "الحالة", "إجراء")
    Row(Modifier.fillMaxWidth().padding(horizontal = dp(12), vertical = dp(7)),
        horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
        labels.forEach { t ->
            val m = when (t) {
                "العميل" -> Modifier.weight(if (compact) 2.4f else 2.2f)
                "الجهاز" -> Modifier.weight(if (compact) 1.6f else 1.2f)
                "الأمر" -> Modifier.width(dp(84))
                "النوع" -> Modifier.width(dp(58))
                "الفني" -> Modifier.width(dp(82))
                "الموعد" -> Modifier.width(dp(104))
                "الحالة" -> Modifier.width(dp(82))
                else -> Modifier.width(dp(80))
            }
            Text(t, color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body,
                 modifier = m, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun WorkOrderTableRow(store: Store, o: WorkOrder, compact: Boolean, onOpen: () -> Unit) {
    val dev = if (o.items.isNotEmpty()) o.items.joinToString(" + ") { it.name + " × " + it.qty }
              else if (o.works.isNotBlank()) o.works else "—"
    val devCell = if (compact) workOrderKindLabel(o.kind) + " · " + dev else dev
    val whenTxt = workOrderDueShort(o.dueAt)
    val action = when (o.status) {
        "new", "scheduled" -> "بدء"
        "onway", "working" -> "متابعة"
        "done" -> "فاتورة"
        else -> "عرض"
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = dp(12), vertical = dp(3)),
        horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
        Text("#" + o.no, color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body,
             modifier = Modifier.width(dp(84)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(o.customerName.ifBlank { "—" }, color = Pal.ink, fontSize = fs(16), fontFamily = Body,
             modifier = Modifier.weight(if (compact) 2.4f else 2.2f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!compact) {
            Text(workOrderKindLabel(o.kind), color = Pal.ink2, fontSize = fs(15), fontFamily = Body,
                 modifier = Modifier.width(dp(58)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(devCell, color = Pal.ink2, fontSize = fs(15), fontFamily = Body,
             modifier = Modifier.weight(if (compact) 1.6f else 1.2f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (o.technician.isBlank()) "مش متعيّن" else o.technician,
             color = if (o.technician.isBlank()) Pal.amber else Pal.ink2, fontSize = fs(15), fontFamily = Body,
             modifier = Modifier.width(dp(82)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(whenTxt, color = Pal.ink2, fontSize = fs(15), fontFamily = Body,
             modifier = Modifier.width(dp(104)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.width(dp(82)).clip(RoundedCornerShape(dp(8)))
            .background(if (o.status == "done") Pal.tealSoft else if (o.status == "canceled") Pal.red.copy(alpha = 0.12f) else Pal.hair)
            .padding(horizontal = dp(6), vertical = dp(3))) {
            Text(workOrderShortLabel(o.status), color = Pal.ink, fontSize = fs(14), fontWeight = FontWeight.Bold,
                 fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        GhostBtn(action, onOpen, Modifier.width(dp(80)), height = 36)
    }
}

@Composable
private fun MoreWorkOrderActions(onClose: () -> Unit, open: (String) -> Unit) {
    WideAlertDialog(width = 640, onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
        dismissButton = {},
        title = { Text("المزيد", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(580)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                listOf("schedule" to "جدول اليوم", "comms" to "عمولات الفنيين", "serials" to "سجل السيريال",
                       "quotes" to "عروض الأسعار", "contracts" to "عقود الصيانة").forEach { (k, t) ->
                    GhostBtn(t, { open(k) }, Modifier.fillMaxWidth(), height = 56)
                }
            }
        })
}

fun workOrderKindLabel(k: String): String = when (k) {
    "install" -> "تركيب"
    "service" -> "صيانة"
    "external" -> "شغل خارجي"
    else -> k
}

@Composable
private fun WorkOrderCard(store: Store, o: WorkOrder, user: User, toast: (String) -> Unit, onCollect: () -> Unit) {
    var report by remember(o.id) { mutableStateOf(o.report) }
    var value by remember(o.id) { mutableStateOf(if (o.value > 0) o.value.toString() else "") }
    var pct by remember(o.id) { mutableStateOf(if (o.commissionPct > 0) o.commissionPct.toString() else "") }
    var freeOpen by remember(o.id) { mutableStateOf(false) }
    var freeReason by remember(o.id) { mutableStateOf("") }
    var freeErr by remember(o.id) { mutableStateOf("") }
    CardBox(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("أمر " + o.no + " · " + workOrderKindLabel(o.kind) + " · " + o.customerName,
                    color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Body)
                val addr = listOf(o.address.governorate, o.address.area, o.address.street, o.address.landmark)
                    .filter { it.isNotBlank() }.joinToString("، ")
                Text((if (addr.isBlank()) "من غير عنوان" else addr) + (if (o.phone.isNotBlank()) " · " + o.phone else ""),
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Text((if (o.technician.isBlank()) "من غير فني" else "الفني: " + o.technician) +
                     (if (o.dueAt.isNotBlank()) " · الميعاد " + fmtDate(o.dueAt.take(10)) + " " + fmtTime(o.dueAt) else ""),
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
            }
            Box(Modifier.clip(RoundedCornerShape(dp(10)))
                .background(if (o.status == "done") Pal.tealSoft else if (o.status == "canceled") Pal.red.copy(alpha = 0.12f) else Pal.hair)
                .padding(horizontal = dp(14), vertical = dp(8))) {
                Text(store.workOrderStatusLabel(o.status), color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
        if (o.works.isNotBlank()) {
            Spacer(Modifier.height(dp(8)))
            Text("الأعمال: " + o.works, color = Pal.ink, fontSize = fs(17), fontFamily = Body)
        }
        if (o.expectedParts.isNotBlank()) {
            Spacer(Modifier.height(dp(4)))
            Text("قطع متوقعة: " + o.expectedParts, color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
        }
        if (o.items.isNotEmpty()) {
            Spacer(Modifier.height(dp(4)))
            Text("أجهزة مع الأمر: " + o.items.joinToString("، ") { it.name + " × " + it.qty }, color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
        }
        val times = listOfNotNull(
            o.arrivedAt.takeIf { it.isNotBlank() }?.let { "وصل " + fmtTime(it) },
            o.leftAt.takeIf { it.isNotBlank() }?.let { "خرج " + fmtTime(it) }
        ).joinToString(" · ")
        if (times.isNotBlank()) {
            Spacer(Modifier.height(dp(4)))
            Text(times, color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        }
        if (o.report.isNotBlank()) {
            Spacer(Modifier.height(dp(4)))
            Text("تقرير الفني: " + o.report, color = Pal.ink, fontSize = fs(16), fontFamily = Body)
        }
        if (o.workWarrantyMonths > 0) {
            Spacer(Modifier.height(dp(4)))
            Text("ضمان الشغل: " + o.workWarrantyMonths + " شهر", color = Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
        }
        Spacer(Modifier.height(dp(10)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
            BigField(value, { v -> value = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "قيمة الشغل", Modifier.width(dp(200)), height = 48, keyboardNumbers = true)
            BigField(pct, { v -> pct = v.filter { c -> c.isDigit() || c == '.' }.take(5) }, "عمولة الفني %", Modifier.width(dp(180)), height = 48, keyboardNumbers = true)
            GhostBtn("حفظ القيمة", {
                val e = store.setWorkOrderValue(o.id, value.toDoubleOrNull() ?: 0.0, pct.toDoubleOrNull() ?: 0.0)
                toast(e ?: "اتحفظت قيمة الشغل والعمولة")
            }, Modifier.width(dp(170)), height = 48)
        }
        if (o.open) {
            Spacer(Modifier.height(dp(10)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                if (o.status == "new") Chip("اتحدد ميعاده", false, { toast(store.setWorkOrderStatus(o.id, "scheduled", user) ?: "اتحدد ميعاد الأمر") })
                if (o.status == "scheduled") Chip("في الطريق", false, { toast(store.setWorkOrderStatus(o.id, "onway", user) ?: "الفني في الطريق") })
                if (o.status == "onway") Chip("وصل الموقع", false, { toast(store.setWorkOrderStatus(o.id, "working", user, arrived = true) ?: "اتسجل وقت الوصول") })
                if (o.status == "working") Chip("خلص الشغل — تحصيل", false, {
                    val e = store.setWorkOrderStatus(o.id, "working", user, left = true, report = report)
                    if (e != null) toast(e) else onCollect()
                })
                Chip("إلغاء", false, { toast(store.setWorkOrderStatus(o.id, "canceled", user) ?: "الأمر اتلغى") })
                Chip("اقفل من غير تحصيل", false, { freeOpen = true; freeReason = ""; freeErr = "" })
            }
            if (o.status == "working" || o.status == "onway") {
                Spacer(Modifier.height(dp(8)))
                BigField(report, { v -> report = v.take(200) }, "تقرير الفني من الموقع", Modifier.fillMaxWidth(), height = 52)
            }
        }
        if (freeOpen) {
            WideAlertDialog(width = 640, onDismissRequest = { freeOpen = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
                confirmButton = {
                    PrimaryBtn("اقفل الأمر", {
                        val e = store.closeWorkOrderFree(o.id, freeReason, user)
                        if (e != null) freeErr = e else { toast("الأمر " + o.no + " اتقفل من غير تحصيل"); freeOpen = false }
                    }, Modifier.width(dp(220)), height = 54)
                },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { freeOpen = false }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
                title = { Text("إقفال أمر " + o.no + " من غير تحصيل", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(dp(10))) {
                        Text("مفيش فاتورة ومفيش فلوس في الدرج، ومفيش عمولة للفني على الأمر ده. السبب إلزامي وبيتكتب في تقرير الأمر باسمك ووقته.",
                            color = Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                        BigField(freeReason, { v -> freeReason = v.take(80); freeErr = "" }, "السبب (مثال: ضمان — التركيب على حسابنا)", Modifier.fillMaxWidth(), height = 54)
                        if (freeErr.isNotBlank()) Text(freeErr, color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                })
        }
    }
}

@Composable
private fun NewWorkOrderDialog(store: Store, user: User, toast: (String) -> Unit, onClose: () -> Unit) {
    var kind by remember { mutableStateOf("install") }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var gov by remember { mutableStateOf("") }
    var area by remember { mutableStateOf("") }
    var street by remember { mutableStateOf("") }
    var landmark by remember { mutableStateOf("") }
    var tech by remember { mutableStateOf("") }
    var due by remember { mutableStateOf("") }
    var dueTime by remember { mutableStateOf("") }
    var works by remember { mutableStateOf("") }
    var parts by remember { mutableStateOf("") }
    var warranty by remember { mutableStateOf("") }
    val kinds = listOf("install", "service", "external")
    WideAlertDialog(width = 780,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "حفظ", onClick = {
                if (name.isBlank()) { toast("اكتب اسم العميل"); return@TextButton }
                val made = store.addWorkOrder(
                    WorkOrder(
                        kind = kind,
                        customerName = name.trim(), phone = phone.trim(),
                        address = DeliveryAddress(gov.trim(), area.trim(), street.trim(), landmark.trim(), phone.trim()),
                        technician = tech.trim(),
                        dueAt = if (due.isBlank()) "" else toIsoDate(due) + "T" + (if (dueTime.isBlank()) "09:00" else dueTime) + ":00",
                        works = works.trim(), expectedParts = parts.trim(),
                        workWarrantyMonths = warranty.toIntOrNull() ?: 0
                    ), user
                )
                val why = store.writeBlockReason() ?: store.writeFailed()
                if (made.no <= 0 || why != null) toast(why ?: "أمر الشغل ماتعملش — حاول تاني")
                else { toast("اتعمل أمر شغل رقم " + made.no); onClose() }
            }) { Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text("أمر شغل جديد", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(710)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    kinds.forEach { k -> Chip(workOrderKindLabel(k), kind == k, { kind = k }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(name, { v -> name = v.take(40) }, "اسم العميل", Modifier.weight(1f), height = 56)
                    BigField(phone, { v -> phone = v.filter { c -> c.isDigit() || c == '+' }.take(15) }, "التليفون", Modifier.width(dp(200)), height = 56, keyboardNumbers = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(gov, { v -> gov = v.take(25) }, "المحافظة", Modifier.weight(1f), height = 56)
                    BigField(area, { v -> area = v.take(25) }, "المنطقة", Modifier.weight(1f), height = 56)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(street, { v -> street = v.take(50) }, "الشارع", Modifier.weight(1f), height = 56)
                    BigField(landmark, { v -> landmark = v.take(40) }, "علامة مميزة", Modifier.weight(1f), height = 56)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(tech, { v -> tech = v.take(25) }, "الفني", Modifier.width(dp(220)), height = 56)
                    BigField(due, { v -> due = v.filter { c -> c.isDigit() || c == '-' }.take(10) }, "الميعاد (يوم-شهر-سنة)", Modifier.width(dp(230)), height = 56)
                    BigField(dueTime, { v -> dueTime = v.filter { c -> c.isDigit() || c == ':' }.take(5) }, "الساعة", Modifier.width(dp(140)), height = 56, keyboardNumbers = true)
                    BigField(warranty, { v -> warranty = v.filter { c -> c.isDigit() }.take(3) }, "ضمان الشغل (شهر)", Modifier.width(dp(180)), height = 56, keyboardNumbers = true)
                }
                BigField(works, { v -> works = v.take(200) }, "الأعمال المطلوبة", Modifier.fillMaxWidth(), height = 56)
                BigField(parts, { v -> parts = v.take(150) }, "قطع الغيار المتوقعة", Modifier.fillMaxWidth(), height = 56)
            }
        }
    )
}

/** عقود الصيانة الدورية: القايمة بميعاد التجديد، وتنبيه للي قرب، وإضافة عقد وتجديده */
@Composable
private fun ContractsDialog(store: Store, user: User, toast: (String) -> Unit, onClose: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var start by remember { mutableStateOf("") }
    var months by remember { mutableStateOf("12") }
    var price by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(Pay.CASH) }
    var renewId by remember { mutableStateOf("") }
    val all = store.contractsLive()
    val due = store.contractsDue(30)
    WideAlertDialog(width = 780,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.tealDeep) } },
        dismissButton = {},
        title = { Text("عقود الصيانة", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(710)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text(if (due.isEmpty()) "مفيش عقود محتاجة تجديد خلال ٣٠ يوم." else "محتاج تجديد خلال ٣٠ يوم: " + due.size,
                    color = if (due.isEmpty()) Pal.ink2 else Pal.amber, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                Column(Modifier.heightIn(max = dp(320)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    if (all.isEmpty()) Text("مفيش عقود مسجلة.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    all.forEach { c ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.customerName + (if (c.phone.isNotBlank()) " · " + c.phone else ""),
                                    color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text("بيتجدد " + fmtDate(c.renewDate) + " · " + c.months + " شهر · " + money(c.price) + " ج.م" +
                                    (if (c.invoiceId > 0L) " · فاتورة " + c.invoiceId else " · من غير فلوس") +
                                    (if (c.lastRenewedTs.isNotBlank()) " · اتجدد " + fmtDate(c.lastRenewedTs.take(10)) + " — " + c.lastRenewedByName else ""),
                                    color = if (c.renewDate <= java.time.LocalDate.now().plusDays(30).toString()) Pal.amber else Pal.ink2,
                                    fontSize = fs(16), fontFamily = Body)
                                if (c.renewals.isNotEmpty()) {
                                    Text("سجل التجديد: " + c.renewals.size + " مرة — " + c.renewals.takeLast(3).joinToString(" · ") {
                                        fmtDate(it.ts.take(10)) + " " + money(it.amount) + " ج.م" + (if (it.invoiceId > 0L) " (فاتورة " + it.invoiceId + ")" else "") + (if (it.byName.isNotBlank()) " — " + it.byName else "")
                                    }, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                                }
                            }
                            GhostBtn("تجديد", { renewId = c.id }, Modifier.width(dp(100)), height = 44)
                        }
                    }
                }
                if (renewId.isNotBlank()) {
                    val c0 = all.firstOrNull { it.id == renewId }
                    if (c0 != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(dp(8)), modifier = Modifier.fillMaxWidth()) {
                            Text("تجديد " + c0.customerName + " — " + money(c0.price) + " ج.م", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Pay.all.forEach { k -> Chip(Pay.label(k), method == k, { method = k }) }
                                PrimaryBtn("حصّل وجدد", {
                                    val (err, inv) = store.renewContract(c0.id, user, method)
                                    if (err != null) toast(err) else { toast(if (inv > 0L) "اتجدد العقد — فاتورة رقم " + inv else "اتجدد العقد"); renewId = "" }
                                }, Modifier.width(dp(180)), height = 48)
                            }
                        }
                    }
                }
                HLine()
                Text("عقد جديد", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(name, { v -> name = v.take(35) }, "اسم العميل", Modifier.weight(1f), height = 52)
                    BigField(phone, { v -> phone = v.filter { c -> c.isDigit() || c == '+' }.take(15) }, "التليفون", Modifier.width(dp(180)), height = 52, keyboardNumbers = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(start, { v -> start = v.filter { c -> c.isDigit() || c == '-' }.take(10) }, "البداية (يوم-شهر-سنة)", Modifier.width(dp(230)), height = 52)
                    BigField(months, { v -> months = v.filter { c -> c.isDigit() }.take(3) }, "المدة (شهر)", Modifier.width(dp(150)), height = 52, keyboardNumbers = true)
                    BigField(price, { v -> price = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "السعر", Modifier.width(dp(160)), height = 52, keyboardNumbers = true)
                    GhostBtn("أضف العقد", {
                        val (err, inv) = store.addContract(MaintenanceContract(
                            customerName = name.trim(), phone = phone.trim(),
                            startDate = start, months = months.toIntOrNull() ?: 12,
                            price = price.toDoubleOrNull() ?: 0.0
                        ), user, method)
                        if (err != null) toast(err) else {
                            toast(if (inv > 0L) "اتضاف العقد — فاتورة رقم " + inv else "اتضاف العقد")
                            name = ""; phone = ""; start = ""; price = ""
                        }
                    }, Modifier.width(dp(180)), height = 52)
                    Pay.all.forEach { k -> Chip(Pay.label(k), method == k, { method = k }) }
                }
            }
        }
    )
}

/** عروض أسعار المشاريع: أجهزة وكابل بالمتر وتركيب وخدمات، ويتحول لأمر تركيب */
@Composable
private fun QuotesDialog(store: Store, user: User, toast: (String) -> Unit, onClose: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var lines by remember { mutableStateOf(listOf<QuoteLine>()) }
    var lname by remember { mutableStateOf("") }
    var lqty by remember { mutableStateOf("1") }
    var lunit by remember { mutableStateOf("قطعة") }
    var lprice by remember { mutableStateOf("") }
    var install by remember { mutableStateOf("") }
    var services by remember { mutableStateOf("") }
    var tech by remember { mutableStateOf("") }
    val all = store.quotesLive()
    val total = Math.round((lines.sumOf { it.total } + (install.toDoubleOrNull() ?: 0.0) + (services.toDoubleOrNull() ?: 0.0)) * 100.0) / 100.0
    val units = listOf("قطعة", "متر", "لفة")
    WideAlertDialog(width = 820,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.tealDeep) } },
        dismissButton = {},
        title = { Text("عروض أسعار المشاريع", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(750)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Column(Modifier.heightIn(max = dp(260)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    if (all.isEmpty()) Text("مفيش عروض أسعار مسجلة.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    all.forEach { q ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("عرض " + q.no + " · " + q.customerName, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text(q.lines.size.toString() + " بند · " + money(q.total) + " ج.م · " +
                                     when (q.status) { "draft" -> "مسودة"; "accepted" -> "مقبول"; "installed" -> "اتحول لأمر شغل"; else -> "ملغي" },
                                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                            }
                            GhostBtn("أمر تركيب", {
                                val (wo, err) = store.quoteToWorkOrder(q.id, tech.trim(), "", user)
                                toast(err ?: ("اتعمل أمر شغل رقم " + (wo?.no ?: 0)))
                            }, Modifier.width(dp(150)), height = 44)
                        }
                    }
                }
                HLine()
                Text("عرض جديد", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(name, { v -> name = v.take(35) }, "اسم العميل", Modifier.weight(1f), height = 52)
                    BigField(phone, { v -> phone = v.filter { c -> c.isDigit() || c == '+' }.take(15) }, "التليفون", Modifier.width(dp(180)), height = 52, keyboardNumbers = true)
                    BigField(tech, { v -> tech = v.take(25) }, "الفني (للتحويل)", Modifier.width(dp(180)), height = 52)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(lname, { v -> lname = v.take(35) }, "البند (جهاز/كابل/تركيب)", Modifier.weight(1f), height = 52)
                    BigField(lqty, { v -> lqty = v.filter { c -> c.isDigit() || c == '.' }.take(7) }, "الكمية", Modifier.width(dp(110)), height = 52, keyboardNumbers = true)
                    GhostBtn(lunit, { val i = units.indexOf(lunit); lunit = units[(i + 1) % units.size] }, Modifier.width(dp(90)), height = 52)
                    BigField(lprice, { v -> lprice = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "سعر الوحدة", Modifier.width(dp(150)), height = 52, keyboardNumbers = true)
                    GhostBtn("أضف", {
                        if (lname.isNotBlank()) {
                            lines = lines + QuoteLine(name = lname.trim(), qty = lqty.toDoubleOrNull() ?: 1.0, unit = lunit, unitPrice = lprice.toDoubleOrNull() ?: 0.0)
                            lname = ""; lprice = ""
                        }
                    }, Modifier.width(dp(90)), height = 52)
                }
                lines.forEachIndexed { i, l ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Text(l.name + " × " + l.qty + " " + l.unit + " — " + money(l.total) + " ج.م",
                            color = Pal.ink, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(1f))
                        GhostBtn("✕", { lines = lines.toMutableList().also { it.removeAt(i) } }, Modifier.width(dp(44)), height = 40, tint = Pal.red)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(install, { v -> install = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "مصاريف التركيب", Modifier.width(dp(200)), height = 52, keyboardNumbers = true)
                    BigField(services, { v -> services = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "خدمات", Modifier.width(dp(170)), height = 52, keyboardNumbers = true)
                    Text("الإجمالي " + money(total) + " ج.م", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                    GhostBtn("احفظ العرض", {
                        if (name.isBlank()) { toast("اكتب اسم العميل"); return@GhostBtn }
                        if (lines.isEmpty()) { toast("ضيف بند واحد على الأقل"); return@GhostBtn }
                        val made = store.addQuote(ProjectQuote(
                            customerName = name.trim(), phone = phone.trim(), lines = lines,
                            installFee = install.toDoubleOrNull() ?: 0.0,
                            servicesFee = services.toDoubleOrNull() ?: 0.0
                        ), user)
                        val why = store.writeBlockReason() ?: store.writeFailed()
                        if (made.no <= 0 || why != null) toast(why ?: "عرض السعر ماتحفظش — حاول تاني")
                        else { toast("اتحفظ عرض سعر رقم " + made.no); name = ""; phone = ""; lines = emptyList(); install = ""; services = "" }
                    }, Modifier.width(dp(180)), height = 52)
                }
            }
        }
    )
}

/** سجل السيريال: الجهاز اتباع لمين، اتركب فين، ورجع امتى */
@Composable
private fun SerialsDialog(store: Store, toast: (String) -> Unit, onClose: () -> Unit) {
    var serial by remember { mutableStateOf("") }
    var itemName by remember { mutableStateOf("") }
    var cust by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var where by remember { mutableStateOf("") }
    val all = store.serialUnitsLive()
    WideAlertDialog(width = 820,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.tealDeep) } },
        dismissButton = {},
        title = { Text("سجل السيريال", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(750)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Column(Modifier.heightIn(max = dp(340)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    if (all.isEmpty()) Text("مفيش أجهزة مسجلة بالسيريال.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    all.forEach { u ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(u.serial + (if (u.itemName.isNotBlank()) " · " + u.itemName else ""),
                                    color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                                Text((if (u.customerName.isNotBlank()) u.customerName + (if (u.phone.isNotBlank()) " · " + u.phone else "") else "من غير عميل") +
                                     " · " + (if (u.returned) "رجع " + fmtDate(u.returnedAt.take(10)) else if (u.installed) "مركّب " + fmtDate(u.installedAt.take(10)) + (if (u.installedWhere.isNotBlank()) " في " + u.installedWhere else "") else "في المخزن"),
                                    color = if (u.returned) Pal.red else if (u.installed) Pal.tealDeep else Pal.ink2,
                                    fontSize = fs(16), fontFamily = Body)
                            }
                            GhostBtn("بطاقة ضمان", {
                                if (u.warrantyMonths <= 0) {
                                    val e0 = store.setSerialWarranty(u.serial, store.db.settings.warrantyMonths)
                                    if (e0 != null) toast(e0) else {
                                        val live = store.serialUnit(u.serial) ?: u
                                        val st = store.db.settings
                                        val err = pos.print.Printers.print(pos.print.WarrantyPrint.card(live, st.shopName, "", pos.data.nowStamp()), st)
                                        toast(err ?: ("اتطبع ضمان " + live.warrantyMonths + " شهر لحد " + live.warrantyUntil))
                                    }
                                } else {
                                    val live = store.serialUnit(u.serial) ?: u
                                    val st = store.db.settings
                                    val err = pos.print.Printers.print(pos.print.WarrantyPrint.card(live, st.shopName, "", pos.data.nowStamp()), st)
                                    toast(err ?: ("اتطبع ضمان " + live.warrantyMonths + " شهر لحد " + live.warrantyUntil))
                                }
                            }, Modifier.width(dp(140)), height = 44)
                            if (!u.installed && !u.returned) GhostBtn("تركيب", {
                                val e = store.installSerial(u.serial, if (where.isBlank()) "—" else where)
                                toast(e ?: "اتسجل تركيب الجهاز")
                            }, Modifier.width(dp(100)), height = 44)
                            if (u.installed) GhostBtn("رجوع", {
                                val e = store.returnSerial(u.serial)
                                toast(e ?: "اتسجل رجوع الجهاز")
                            }, Modifier.width(dp(100)), height = 44)
                        }
                    }
                }
                HLine()
                Text("جهاز جديد بالسيريال", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(serial, { v -> serial = v.take(30) }, "السيريال", Modifier.width(dp(230)), height = 52)
                    BigField(itemName, { v -> itemName = v.take(30) }, "الصنف", Modifier.width(dp(200)), height = 52)
                    BigField(cust, { v -> cust = v.take(30) }, "العميل", Modifier.weight(1f), height = 52)
                    BigField(phone, { v -> phone = v.filter { c -> c.isDigit() || c == '+' }.take(15) }, "التليفون", Modifier.width(dp(170)), height = 52, keyboardNumbers = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(where, { v -> where = v.take(60) }, "مكان التركيب (للتركيب من القايمة)", Modifier.weight(1f), height = 52)
                    GhostBtn("سجّل الجهاز", {
                        val e = store.addSerialUnit(serial, "", itemName.trim(), cust, phone)
                        if (e != null) toast(e) else { toast("اتسجل الجهاز بالسيريال"); serial = ""; itemName = ""; cust = ""; phone = "" }
                    }, Modifier.width(dp(200)), height = 52)
                }
            }
        }
    )
}

/** عمولات الفنيين النهاردة: قيمة الشغل اللي خلص ونسبة كل فني */
@Composable
private fun TechCommissionsDialog(store: Store, onClose: () -> Unit) {
    val rows = store.techCommissions(today(), today()).toList().sortedByDescending { it.second }
    WideAlertDialog(width = 620,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.tealDeep) } },
        dismissButton = {},
        title = { Text("عمولات الفنيين النهاردة", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(550)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                if (rows.isEmpty()) Text("مفيش أوامر شغل خلصت النهاردة بقيمة وعمولة.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                rows.forEach { (tech, amount) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(tech, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                        Text(money(amount) + " ج.م", color = Pal.tealDeep, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                    }
                }
            }
        }
    )
}

/** جدول اليوم: أوامر الشغل النهاردة (والمتأخرة) مجمّعة على الفنيين */
@Composable
private fun TechScheduleDialog(store: Store, onClose: () -> Unit) {
    val t = today()
    val all = store.workOrdersLive().filter { it.open }
    val todayOrders = all.filter { it.dueAt.take(10) == t }
    val late = all.filter { it.dueAt.isNotBlank() && it.dueAt.take(10) < t }
    val byTech = (todayOrders + late).distinctBy { it.id }.groupBy { if (it.technician.isBlank()) "من غير فني" else it.technician }
    WideAlertDialog(width = 720,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.tealDeep) } },
        dismissButton = {},
        title = { Text("جدول اليوم — " + fmtDate(t), fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(650)).heightIn(max = dp(430)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(dp(12))) {
                if (byTech.isEmpty()) Text("مفيش أوامر شغل النهاردة.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                byTech.forEach { (tech, list) ->
                    Text(tech + " (" + list.size + ")", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                    list.sortedBy { it.dueAt }.forEach { o ->
                        val isLate = o.dueAt.isNotBlank() && o.dueAt.take(10) < t
                        Text("• " + (if (o.dueAt.isNotBlank()) fmtTime(o.dueAt) + " — " else "") + o.customerName +
                             (if (o.address.area.isNotBlank()) " · " + o.address.area else "") +
                             " · " + store.workOrderStatusLabel(o.status) + (if (isLate) " (متأخر)" else ""),
                            color = if (isLate) Pal.red else Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    }
                }
            }
        }
    )
}

/** إقفال أمر الشغل بتحصيل قيمة الشغل: فاتورة حقيقية + قيد في الدرج والتقرير، والعمولة بتتحسب من المحصّل */
@Composable
private fun CollectWorkOrderDialog(store: Store, id: String, user: User, toast: (String) -> Unit, onClose: () -> Unit) {
    val o = store.db.workOrders.firstOrNull { it.id == id }
    if (o == null) { onClose(); return }
    fun num(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()
    var amt by remember { mutableStateOf(if (o.value > 0) num(o.value) else "") }
    var method by remember { mutableStateOf(Pay.CASH) }
    var err by remember { mutableStateOf("") }
    val amount = Math.round((amt.toDoubleOrNull() ?: 0.0) * 100.0) / 100.0
    WideAlertDialog(width = 720, maxHeight = 500,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            PrimaryBtn("اقفل وحصّل " + money(amount) + " ج.م", {
                val (inv, e) = store.collectWorkOrder(id, amount, method, user)
                if (e != null) err = e else { toast("الأمر اتقفل — فاتورة رقم " + inv); onClose() }
            }, Modifier.width(dp(360)), height = 56, enabled = amount > 0.004)
        },
        dismissButton = { TextButton(onClick = onClose) { Text("رجوع", fontSize = fs(19), fontFamily = Body) } },
        title = { Text("تحصيل أمر شغل " + o.no, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text(workOrderKindLabel(o.kind) + " · " + o.customerName + (if (o.technician.isNotBlank()) " · الفني " + o.technician else ""), color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(12)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(amt, { v -> amt = v.filter { c -> c.isDigit() || c == '.' }.take(9); err = "" }, "قيمة الشغل المتحصّلة", Modifier.width(dp(300)), height = 56, keyboardNumbers = true)
                    Text("العمولة بتتحسب من المحصّل", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                }
                Text("طريقة الدفع", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Pay.all.forEach { k -> Chip(Pay.label(k), method == k, { method = k; err = "" }) }
                }
                Text("المبلغ هيتسجل في الدرج والتقرير في نفس اللحظة، والفاتورة بتتربط بالأمر.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        })
}
