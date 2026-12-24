package pos.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pos.data.Store
import pos.data.allows
import pos.data.cafeAccount
import pos.data.fmtQ
import pos.data.money
import pos.data.maySeeManagerFigures
import java.time.LocalDate

/**
 * حساب التصنيع: مشتريات التصنيع + مصروفات التصنيع مقابل مبيعات الأصناف المصنّعة.
 *
 * **معزول**: مصاريف المحل العامة (كهربا، إيجار، صيانة) مش داخلة في صافي التصنيع —
 * بتظهر تحت خط، بحجم أصغر، عشان الصورة تبان كاملة من غير ما الرقم الكبير يتلخبط.
 * العلامة على المشتريات والمصروفات هي الفيصل: متعلّم تصنيع = هنا بس، مش متعلّم = عام بس.
 */
@Composable
fun CafeAccountScreen(store: Store, user: pos.data.User, toast: (String) -> Unit) {
    val now = LocalDate.now()
    var mode by remember { mutableStateOf("month") }
    var cFrom by remember { mutableStateOf(now) }
    var cTo by remember { mutableStateOf(now) }
    val (from, to) = when (mode) {
        "today" -> now to now
        "yesterday" -> now.minusDays(1) to now.minusDays(1)
        "week" -> now.minusDays(6) to now
        "month" -> now.withDayOfMonth(1) to now
        "year" -> now.withDayOfYear(1) to now
        else -> (if (cFrom.isAfter(cTo)) cTo else cFrom) to (if (cFrom.isAfter(cTo)) cFrom else cTo)
    }
    val a = store.cafeAccount(from, to)
    var transferOpen by remember { mutableStateOf(false) }
    var returnOpen by remember { mutableStateOf(false) }
    var transferTick by remember { mutableStateOf(0) }
    @Suppress("UNUSED_EXPRESSION") transferTick
    fun m(v: Double) = money(v) + " ج.م"
    // السحب من المخزون للتصنيع: السوبر ماركت بس + صلاحية «manu.pull» للموظف (المدير معاه دايمًا)
    val canTransfer = pos.data.BusinessTypes.effective(store.db.settings) == "super" && user.allows("manu.pull")

    Column(Modifier.fillMaxSize().padding(dp(18), dp(8)).verticalScroll(rememberScrollState())) {
        ScreenHeader("حساب تصنيع", if (from == to) dateAr(from) else "من ${dateAr(from)} إلى ${dateAr(to)}")
        Spacer(Modifier.height(dp(8)))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
            listOf("today" to "النهارده", "yesterday" to "أمس", "week" to "الأسبوع", "month" to "الشهر", "year" to "السنة", "custom" to "من - إلى")
                .forEach { (k, n) -> Chip(n, mode == k, { mode = k }) }
            if (mode == "custom") {
                DateBox("من", cFrom) { cFrom = it }
                DateBox("إلى", cTo) { cTo = it }
            }
        }
        // الزرار فوق في سطره لوحده تحت شريط الفترة: عمرو مالقاهوش لما كان جوه كارت التحويلات تحت الطية
        if (canTransfer) {
            Spacer(Modifier.height(dp(8)))
            PrimaryBtn("اسحب مكونات من المخزون", { transferOpen = true }, Modifier.fillMaxWidth(), height = 52)
            Spacer(Modifier.height(dp(8)))
            GhostBtn("إرجاع من التصنيع للمخزون", { returnOpen = true }, Modifier.fillMaxWidth(), height = 52)
        }
        Spacer(Modifier.height(dp(10)))

        // الرقم الكبير: صافي التصنيع — مش بيتأثر بأي مصروف عام
        if (user.maySeeManagerFigures) CardBox(Modifier.fillMaxWidth(), pad = 8, radius = 14) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("صافي التصنيع", color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body)
                Spacer(Modifier.weight(1f))
                Text(if (a.costPct > 0) "التكلفة ${a.costPct}% من مبيعات التصنيع" else "",
                    color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.width(dp(14)))
                Text(if (a.net >= 0) m(a.net) else "−" + m(-a.net),
                    color = if (a.net >= 0) Pal.tealDeep else Pal.red,
                    fontSize = fs(34), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1)
            }
        }
        Spacer(Modifier.height(dp(8)))
        // ٤ كروت في صف واحد، بلا هيستوري: ٥ كروت على ٩٠٠ بتقص الليبل («مشتريات الكاف...»)،
        // وصفّين بياكلوا ارتفاع التفصيل تحت. إجمالي التحويلات بقى جوه كارت التحويلات تحت.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
            StatCard("مبيعات التصنيع", m(a.sales), modifier = Modifier.weight(1f), accent = Pal.tealDeep)
            if (user.maySeeManagerFigures) StatCard("مشتريات التصنيع", m(a.purchases), modifier = Modifier.weight(1f))
            if (user.maySeeManagerFigures) StatCard("مصروفات التصنيع", m(a.expenses), modifier = Modifier.weight(1f))
            if (user.maySeeManagerFigures) StatCard("تكلفة التصنيع", m(a.cost), modifier = Modifier.weight(1f), accent = Pal.amber)
        }
        Spacer(Modifier.height(dp(6)))
        Text(invoiceLine(a.salesCount) + " · التكلفة = مشتريات + مصروفات" + (if (canTransfer) " + تحويلات للتصنيع" else ""),
            color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1)
        Spacer(Modifier.height(dp(8)))

        // التفصيل: كل صنف مصنّع اتباع بكام
        CardBox(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("الأصناف المصنّعة اللي اتباعت", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head, modifier = Modifier.weight(1f))
                Text("الكمية", color = Pal.ink2, fontSize = fs(13), fontFamily = Body, modifier = Modifier.width(dp(90)))
                Text("القيمة", color = Pal.ink2, fontSize = fs(13), fontFamily = Body, modifier = Modifier.width(dp(140)))
                Text("النسبة", color = Pal.ink2, fontSize = fs(13), fontFamily = Body, modifier = Modifier.width(dp(70)))
            }
            Spacer(Modifier.height(dp(4)))
            if (a.lines.isEmpty()) {
                Text(if (a.isEmpty) "مفيش حركة تصنيع في الفترة دي." else "مفيش أصناف معمولة في المحل اتباعت في الفترة دي.",
                    color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
            } else {
                Column(Modifier.fillMaxWidth()) {
                    a.lines.forEach { l ->
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(5)), verticalAlignment = Alignment.CenterVertically) {
                            Text(l.name, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                            Text("${l.qty}", color = Pal.ink2, fontSize = fs(17), fontFamily = Body, modifier = Modifier.width(dp(90)))
                            Text(m(l.value), color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(140)))
                            Text(if (a.sales > 0.004) "${Math.round(l.value / a.sales * 1000.0) / 10.0}%" else "—",
                                color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.width(dp(70)))
                        }
                        HLine()
                    }
                }
            }
        }
        Spacer(Modifier.height(dp(8)))

        // كارت التحويلات وزرار «حوّل للتصنيع» للسوبر ماركت بس
        if (canTransfer) {
            CardBox(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("آخر عمليات السحب للتصنيع", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.width(dp(12)))
                    if (user.maySeeManagerFigures) Text("إجمالي ${m(a.transfers - a.manuReturns)}", color = Pal.amber, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                if (a.transferList.isEmpty()) {
                    Spacer(Modifier.height(dp(4)))
                    Text("مفيش عمليات سحب للتصنيع في الفترة دي.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                }
                a.transferList.take(3).forEach { t ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(t.itemName + " · " + fmtQ(t.qty, t.scale) + (if (t.unitWord.isNotBlank()) " " + t.unitWord else ""),
                            color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f))
                        if (user.maySeeManagerFigures) Text(m(t.cost), color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                }
            }
            Spacer(Modifier.height(dp(8)))
        }

        // تحت الخط: مصاريف المحل العامة — للعرض بس، وبحجم أصغر. العزل باين بالعين
        HLine()
        Spacer(Modifier.height(dp(4)))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("مصاريف المحل العامة (بدون التصنيع)", color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f))
            Text(m(a.generalExpenses), color = Pal.ink2, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
        }
        Text("كهربا وإيجار وصيانة ومصاريف المكان ككل — مش داخلة في صافي التصنيع فوق، ومحسوبة لوحدها في تقرير الأرباح.",
            color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
        if (a.returns > 0.004) {
            Spacer(Modifier.height(dp(4)))
            Text("مرتجعات الأصناف المصنّعة في الفترة: ${m(a.returns)} (متخصومة من المبيعات)", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
        }
    }

    if (transferOpen) TransferToManuDialog(store, user, { transferOpen = false }, { transferTick++ }, toast)
    if (returnOpen) ReturnFromManuDialog(store, user, { returnOpen = false }, { transferTick++ }, toast)
}

/** عدد الفواتير بجمع عربي مظبوط: ٢ «فاتورتين»، ٣-١٠ «فواتير»، ١١+ «فاتورة» */
fun invoiceLine(n: Int): String = when {
    n <= 0 -> "مفيش فواتير فيهم صنف مصنّع"
    n == 1 -> "فاتورة واحدة فيها صنف مصنّع"
    n == 2 -> "فاتورتين فيهم صنف مصنّع"
    n <= 10 -> "$n فواتير فيهم صنف مصنّع"
    else -> "$n فاتورة فيها صنف مصنّع"
}

/**
 * تحويل من المخزون للتصنيع: صنف + كمية. الكمية بتخرج من الرصيد بتكلفتها، ومش بيعة ومش مصروف.
 * مكان واحد بس في البرنامج: من شاشة حساب التصنيع.
 */
@Composable
private fun TransferToManuDialog(store: Store, user: pos.data.User, onClose: () -> Unit, onDone: () -> Unit, toast: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    var pick by remember { mutableStateOf<pos.data.Item?>(null) }
    var qty by remember { mutableStateOf("") }
    // رسالة الفشل بتظهر جوه الديالوج نفسه: الديالوج بيفضل مفتوح، والتوست اللي وراه مش كفاية
    var errMsg by remember { mutableStateOf("") }
    // بحث بسيط: بالاسم أو الكود، والأصناف اللي ليها رصيد في المحل بس
    val found = if (q.isBlank()) emptyList() else store.liveItems
        .filter { !it.noStock && it.qty > 0 && (it.name.contains(q.trim()) || it.code.contains(q.trim()) || it.barcode == q.trim()) }
        .take(6)
    val n = qty.toIntOrNull() ?: 0
    WideAlertDialog(
        width = 720,
        onDismissRequest = onClose,
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = {
                val it0 = pick ?: return@TextButton
                val err = store.transferToManufacturing(it0.id, n, user)
                if (err != null) { errMsg = err; toast(err) } else {
                    toast("اتسحب ${it0.name} للتصنيع — نقص من المخزون")
                    onDone(); onClose()
                }
            }) { Text("اسحب", color = Pal.tealDeep, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إلغاء", color = Pal.ink, fontSize = fs(18), fontFamily = Body) } },
        title = { Text("سحب مكونات من المخزون للتصنيع", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(660))) {
                Text("الكمية بتخرج من رصيد المخزون بتكلفتها، وبتتسجل مدخل تصنيع — مش بيعة ومش مصروف، ومابتأثرش على تقرير الأرباح.",
                    color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                if (errMsg.isNotBlank()) {
                    Spacer(Modifier.height(dp(8)))
                    Text(errMsg, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                Spacer(Modifier.height(dp(8)))
                if (pick == null) {
                    BigField(q, { q = it }, "ابحث عن الصنف اللي رايح للتصنيع…", Modifier.fillMaxWidth(), height = 54)
                    Spacer(Modifier.height(dp(8)))
                    found.forEach { it0 ->
                        CardBox(Modifier.fillMaxWidth().clickable { pick = it0; q = ""; errMsg = "" }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(it0.name, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                                Text(it0.stockText(it0.qty), color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                            }
                        }
                        Spacer(Modifier.height(dp(6)))
                    }
                } else {
                    val it0 = pick!!
                    Text(it0.name + " · المتاح " + it0.stockText(it0.qty), color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(8)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                        BigField(qty, { v -> qty = v.filter { c -> c.isDigit() }.take(7); errMsg = "" }, "الكمية الرايحة للتصنيع", Modifier.width(dp(320)), height = 54, keyboardNumbers = true)
                        GhostBtn("صنف تاني", { pick = null; qty = ""; errMsg = "" }, Modifier.width(dp(150)), height = 54)
                    }
                }
            }
        }
    )
}


/**
 * إرجاع من التصنيع للمخزون: بتختار سحب تصنيع موجود بالذات، وتكتب الكمية (بحد أقصى المتبقي منه) والسبب.
 * الرصيد بيرجع للمحل بنفس تكلفة السحب، وتكلفة التصنيع بتقل بمقدار اللي رجع، وبيتسجل صف عكس باسم اللي عمله.
 */
@Composable
private fun ReturnFromManuDialog(store: Store, user: pos.data.User, onClose: () -> Unit, onDone: () -> Unit, toast: (String) -> Unit) {
    // السحوبات اللي لسه فيها متبقي، الأحدث الأول
    val rows = store.db.manuTransfers.sortedByDescending { it.id }.map { it to store.manuRemaining(it) }.filter { it.second > 0 }
    var pick by remember { mutableStateOf<pos.data.ManuTransfer?>(null) }
    var qty by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var errMsg by remember { mutableStateOf("") }
    val n = qty.toIntOrNull() ?: 0
    WideAlertDialog(
        width = 720,
        onDismissRequest = onClose,
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = {
                val t = pick ?: return@TextButton
                val err = store.returnFromManufacturing(t.id, n, reason, user)
                if (err != null) { errMsg = err; toast(err) } else {
                    toast("اترجعت ${t.itemName} للمخزون")
                    onDone(); onClose()
                }
            }) { Text("ارجع للمخزون", color = Pal.tealDeep, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إلغاء", color = Pal.ink, fontSize = fs(18), fontFamily = Body) } },
        title = { Text("إرجاع من التصنيع للمخزون", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(660))) {
                Text("بترجع كمية من سحب تصنيع موجود بالذات. الرصيد بيرجع للمحل بنفس تكلفة السحب، وتكلفة التصنيع بتقل بمقدار اللي رجع.",
                    color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                if (errMsg.isNotBlank()) {
                    Spacer(Modifier.height(dp(8)))
                    Text(errMsg, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                Spacer(Modifier.height(dp(8)))
                if (rows.isEmpty()) {
                    Text("مفيش سحوبات تصنيع فيها متبقي.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                } else if (pick == null) {
                    rows.take(12).forEach { (t, rem) ->
                        CardBox(Modifier.fillMaxWidth().clickable { pick = t; errMsg = "" }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(t.itemName + " · " + fmtQ(rem, t.scale) + (if (t.unitWord.isNotBlank()) " " + t.unitWord else "") + " متبقي",
                                    color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                                Text("#" + t.id + " · " + t.byName, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                            }
                        }
                        Spacer(Modifier.height(dp(6)))
                    }
                } else {
                    val t = pick!!
                    Text(t.itemName + " · المتبقي " + fmtQ(store.manuRemaining(t), t.scale) + (if (t.unitWord.isNotBlank()) " " + t.unitWord else ""),
                        color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(8)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                        BigField(qty, { v -> qty = v.filter { c -> c.isDigit() }.take(7); errMsg = "" }, "الكمية الراجعة", Modifier.width(dp(240)), height = 54, keyboardNumbers = true)
                        GhostBtn("سحب تاني", { pick = null; qty = ""; errMsg = "" }, Modifier.width(dp(150)), height = 54)
                    }
                    Spacer(Modifier.height(dp(8)))
                    BigField(reason, { v -> reason = v; errMsg = "" }, "سبب الإرجاع (مطلوب)", Modifier.fillMaxWidth(), height = 54)
                }
            }
        }
    )
}
