package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

/** المشتريات: بضاعة استلمها المدير بنفسه (الاستلام من طلبات الموردين له شاشته). المصروفات الباقية في شاشة المصروفات. */
@Composable
fun PurchasesScreen(store: Store, user: User, toast: (String) -> Unit) {
    var receiving by remember { mutableStateOf(false) }
    var returning by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val list = store.purchasesList()
    val month = today().take(7)
    val monthTotal = store.db.purchases.filter { it.date.startsWith(month) }.sumOf { it.total }
    val monthCount = store.db.purchases.count { it.date.startsWith(month) }
    val shown = if (q.isBlank()) list else list.filter { p ->
        searchRow(q, p.total, p.lines.joinToString(" "), p.supplier, p.byName, p.id.toString(), fmtDate(p.date), if (p.kind == "return") "مرتجع" else "شراء")
    }
    if (returning) SupplierReturnDialog(store, user, onClose = { returning = false }, toast = toast)
    if (receiving) ReceiveGoodsDialog(store, user, onClose = { receiving = false }, toast = toast)
    Column(
        Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8)).onPreviewKeyEvent { e ->
            when {
                e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.key == androidx.compose.ui.input.key.Key.F5 -> { searchFocus.requestFocus(); true }
                e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.key == androidx.compose.ui.input.key.Key.Escape && q.isNotEmpty() -> { q = ""; true }
                else -> false
            }
        },
        verticalArrangement = Arrangement.spacedBy(dp(8))
    ) {
        ScreenHeader("المشتريات", "بضاعة استلمتها بنفسك، منفصلة عن المصروفات") {
            GhostBtn("↩ مرتجع لمورد", { returning = true }, Modifier.width(dp(200)), height = 56)
            Spacer(Modifier.width(dp(10)))
            PrimaryBtn("+ استلام بضاعة", { receiving = true }, Modifier.width(dp(220)), height = 56)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
            StatCard("مشتريات الشهر", (if (monthTotal < 0) "−${money(-monthTotal)}" else money(monthTotal)) + " ج.م", "$monthCount عملية", Modifier.weight(1f), Pal.ink)
        }
        PageSearchField(q, { q = it }, "دوّر بالمورد أو الصنف أو رقم العملية أو المبلغ", focusRequester = searchFocus)
        if (q.isNotBlank()) PageSearchCount(shown.size, list.size, shown.sumOf { it.total }, "عملية")
        if (shown.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(if (list.isEmpty()) "لسه مفيش مشتريات." else "مفيش مشتريات فيها «$q».", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
            }
        } else {
            LazyCol(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                items(shown, key = { it.id }) { p ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.white)
                            .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12))).padding(dp(14)),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(p.lines.joinToString("، "), color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                            val isRet = p.kind == "return"
                            val sr = if (isRet) store.returnOf(p.returnId) else null
                            val payTxt = when {
                                isRet && sr?.settle == "exchange" -> if (sr.status == "open") "تبديل معلّق" else "تبديل اتقفل"
                                isRet && sr?.settle == "credit" -> "رصيد عند المورد"
                                isRet -> if (p.payMethod == Pay.CASH) "رجعت للدرج" else "رجعت ${Pay.label(p.payMethod)}"
                                p.total > 0 -> if (p.payMethod == Pay.CASH) "اتدفع من الدرج" else if (p.payMethod.isBlank()) "اتخصم من رصيد المورد" else "اتدفع ${Pay.label(p.payMethod)}"
                                else -> "من غير سعر"
                            }
                            val sub = listOf(fmtDate(p.date), if (p.place == "wh") (if (isRet) "من المخزن" else "للمخزن") else (if (isRet) "من المحل" else "للمحل"), if (p.supplier.isNotBlank()) (if (isRet) "لـ ${p.supplier}" else "من ${p.supplier}") else "من غير مورد",
                                payTxt, "سجّله ${p.byName}").joinToString(" · ")
                            Text(sub, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        }
                        if (p.kind == "return" && store.returnOf(p.returnId)?.status == "open") Pill("تبديل معلّق", Pal.amber, Pal.amberSoft)
                        if (p.total != 0.0) Text(if (p.total < 0) "−${money(-p.total)} ج.م" else "${money(p.total)} ج.م", color = if (p.total < 0) Pal.tealDeep else Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                    }
                }
            }
        }
    }
}

private val AR_MONTHS = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")

/** ترتيب الموظفين بمبيعات الشهر الحالي (بيبدأ من أول الشهر وبيتصفّر الشهر اللي بعده) + مكافأة */
@Composable
fun StaffScreen(store: Store, user: User, toast: (String) -> Unit) {
    val month = today().take(7)
    val rank = store.monthRanking(month)
    var bonusFor by remember { mutableStateOf<String?>(null) }
    val mName = AR_MONTHS[(month.substring(5, 7).toIntOrNull() ?: 1) - 1] + " " + month.take(4)
    Column(Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
        ScreenHeader("ترتيب الموظفين", "مبيعات $mName (من أول الشهر لآخره، المرتجعات بتتخصم)") {}
        ScrollCol(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dp(8))) {
            if (rank.isEmpty()) Text("لسه مفيش مبيعات الشهر ده.", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
            rank.forEachIndexed { i, (name, total, count) ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(if (i == 0) Pal.tealSoft else Pal.white)
                        .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12))).padding(dp(14)),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(12))
                ) {
                    Text("${i + 1}", color = Pal.tealDeep, fontSize = fs(28), fontWeight = FontWeight.Bold, fontFamily = Head, modifier = Modifier.width(dp(44)))
                    Column(Modifier.weight(1f)) {
                        Text(name, color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Text("$count فاتورة", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    }
                    Text("${money(total)} ج.م", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                    GhostBtn("مكافأة", { bonusFor = name }, Modifier.width(dp(110)), height = 46)
                }
            }
        }
    }
    val who = bonusFor
    if (who != null) {
        var amount by remember { mutableStateOf("") }
        var from by remember { mutableStateOf(Pay.CASH) }
        var confirming by remember { mutableStateOf(false) }
        val amt = amount.toDoubleOrNull() ?: 0.0
        val drawer = store.drawerNow()
        val overDrawer = from == Pay.CASH && amt > drawer + 0.004
        if (!confirming) WideAlertDialog(width = 900, 
            onDismissRequest = { bonusFor = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "متابعة", enabled = amt > 0 && !overDrawer, onClick = { confirming = true }) { Text("متابعة", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(tip = "إلغاء", onClick = { bonusFor = null }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("مكافأة لـ $who", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(560)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' }.take(9) }, "المبلغ", Modifier.fillMaxWidth(), height = 60, keyboardNumbers = true)
                    Text("اتدفعت من:", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Chip("الدرج (كاش)", from == Pay.CASH, { from = Pay.CASH })
                        store.enabledMethods().filter { !Pay.isCash(it) }.forEach { m -> Chip(Pay.label(m), from == m, { from = m }) }
                    }
                    if (from == Pay.CASH) Text("المتاح في الدرج دلوقتي: ${money(drawer)} ج.م", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    if (overDrawer) Text("المبلغ أكبر من الكاش الموجود في الدرج — قلّل المبلغ أو اختار طريقة تانية.", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Text("بتتسجل مصروف نوعه «مكافأة» واسم الموظف مكتوب كمستلم.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                }
            }
        ) else WideAlertDialog(width = 900, 
            onDismissRequest = { confirming = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "تأكيد المكافأة", onClick = {
                    store.addExpense("مكافأة", amt, "مكافأة $mName", user, from, who)
                    toast("اتسجلت مكافأة ${money(amt)} ج.م لـ $who"); bonusFor = null
                }) { Text("تأكيد المكافأة", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) }
            },
            dismissButton = { TextButton(tip = "رجوع", onClick = { confirming = false }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("متأكد من المكافأة؟", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(560)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                    Text("هتسجّل مكافأة ${money(amt)} ج.م لـ $who", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Text("من " + (if (from == Pay.CASH) "الدرج (كاش)" else Pay.label(from)) + " — هتتخصم منه وبتظهر في المصروفات والتقارير.", color = Pal.ink, fontSize = fs(17), fontFamily = Body)
                    Text("لو اتسجلت غلط تقدر تمسحها من صفحة المصروفات.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                }
            }
        )
    }
}

/** شاشة الموظف المسموحله: استلام بضاعة ومرتجع لمورد (أصناف مسجلة بس) + اللي هو سجّله النهارده من غير أي أسعار */
@Composable
fun ReceiveHubScreen(store: Store, user: User, toast: (String) -> Unit) {
    var receiving by remember { mutableStateOf(false) }
    var returning by remember { mutableStateOf(false) }
    if (receiving) ReceiveGoodsDialog(store, user, onClose = { receiving = false }, toast = toast)
    if (returning) SupplierReturnDialog(store, user, onClose = { returning = false }, toast = toast)
    val mine = store.db.purchases.filter { it.date == today() && it.byName == user.name }.sortedByDescending { it.id }
    Column(Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
        ScreenHeader("استلام الموردين", "استلام بضاعة من المورد أو المندوب، أو مرتجع. للأصناف المسجلة بس.") {}
        Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
            if (user.canReceive) PrimaryBtn("+ استلام بضاعة", { receiving = true }, Modifier.weight(1f), height = 72)
            if (user.canSupReturn) GhostBtn("↩ مرتجع لمورد", { returning = true }, Modifier.weight(1f), height = 72)
        }
        Text("اللي سجلته النهارده", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
        ScrollCol(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dp(8))) {
            if (mine.isEmpty()) Text("لسه مسجلتش حاجة.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
            mine.forEach { p ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.white).border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12))).padding(dp(14))) {
                    Text(p.lines.filterNot { it.startsWith("خصم من رصيد") }.joinToString("، ").replace(Regex(" \\([0-9.,]+\\)"), ""), color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Text(listOf(if (p.kind == "return") "مرتجع" else "استلام", if (p.supplier.isNotBlank()) p.supplier else "من غير مورد").joinToString(" · "), color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                }
            }
        }
    }
}
