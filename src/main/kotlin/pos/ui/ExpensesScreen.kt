package pos.ui

import androidx.compose.ui.text.style.TextOverflow

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

@Composable
fun ExpensesScreen(store: Store, user: User, toast: (String) -> Unit) {
    var type by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var paidTo by remember { mutableStateOf("") }
    var supPay by remember { mutableStateOf<Supplier?>(null) }
    var from by remember { mutableStateOf(Pay.CASH) }
    var askDel by remember { mutableStateOf<Expense?>(null) }
    // مصروف تصنيع: بيبان بس في نشاط فيه تصنيع داخل المحل، وبيدخل «حساب التصنيع» مش المصاريف العامة
    val cafeAllowed = BusinessTypes.hasField(store.db.settings, "madeInShop")
    var cafeExp by remember { mutableStateOf(false) }
    var askRev by remember { mutableStateOf<Expense?>(null) }
    var showingForm by remember { mutableStateOf(false) }
    LaunchedEffect(store.db.expenses.size) { store.markExpensesSeen(user.id) }
    val isSupPay = type.trim() == "سداد مورد"
    LaunchedEffect(isSupPay) { if (!isSupPay) supPay = null }
    val day = store.reportDay()
    val dayLabel = if (day == today()) "النهاردة" else fmtDate(day)
    val list = store.expensesOnly()
    val total = list.sumOf { it.amount }
    val amt = amount.replace(',', '.').toDoubleOrNull() ?: 0.0

    // في النافذة القصيرة: القايمة والفورم كل واحد ياخد المساحة كلها لوحده.
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val narrowExp = maxWidth < dp(1000) || maxHeight < dp(700)
    Column(Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8))) {
        if (narrowExp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (showingForm) "تسجيل مصروف" else "مصروفات $dayLabel · ${list.size} · ${money(total)} ج.م",
                    fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.ink,
                    modifier = Modifier.weight(1f))
                GhostBtn(if (showingForm) "رجوع للمصروفات" else "+ مصروف جديد", { showingForm = !showingForm },
                    Modifier.width(dp(205)), height = 44)
            }
        } else {
            ScreenHeader("المصروفات", "من الدرج أو بتحويل، وبتظهر في آخر اليوم") {}
            Spacer(Modifier.height(dp(8)))
            StatCard("مصروفات $dayLabel", "${money(total)} ج.م", "${list.size} مصروف", Modifier.fillMaxWidth(), if (total > 0) Pal.red else Pal.ink)
        }
        Spacer(Modifier.height(dp(8)))
        if (!narrowExp || showingForm) ScrollCol(Modifier.fillMaxWidth().weight(1.25f), verticalArrangement = Arrangement.spacedBy(dp(8))) {
        CardBox(Modifier.fillMaxWidth()) {
            if (!narrowExp) Text("مصروف جديد", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(10)))
            if (narrowExp) {
                Text("نوع المصروف", color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                Spacer(Modifier.height(dp(4)))
                BigField(type, { type = it }, "نوع المصروف", Modifier.fillMaxWidth(), height = 58)
                Spacer(Modifier.height(dp(8)))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                if (!narrowExp) BigField(type, { type = it }, "نوع المصروف", Modifier.weight(1.3f), height = 58)
                BigField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' }.take(9) }, "المبلغ", Modifier.weight(0.8f), height = 58, keyboardNumbers = true)
                if (isSupPay) {
                    // سداد مورد: الاختيار من قايمة الموردين بس — ممنوع كتابة اسم حر عشان الدفعة تتسجل على حسابه
                    Box(
                        Modifier.weight(1.3f).height(dp(58)).clip(RoundedCornerShape(dp(12))).background(Pal.tealSoft)
                            .border(BorderStroke(dp(1.2f), if (supPay != null) Pal.teal else Pal.hair), RoundedCornerShape(dp(12))).padding(horizontal = dp(16)),
                        contentAlignment = Alignment.Center
                    ) { Text(supPay?.let { "سداد لـ ${it.name}" } ?: "اختار المورد من القايمة تحت", color = if (supPay != null) Pal.tealDeep else Pal.ink2, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body) }
                } else BigField(paidTo, { paidTo = it }, "اتدفعت لمين؟", Modifier.weight(1.3f), height = 58)
            }
            if (isSupPay) {
                Spacer(Modifier.height(dp(10)))
                if (store.db.suppliers.isEmpty()) {
                    Text("مفيش موردين متسجلين — ضيف المورد من صفحة استلام الموردين الأول.", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                } else {
                    Text("المورد (من القايمة بس):", color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        store.db.suppliers.forEach { s ->
                            val owed = store.owedTo(s.id)
                            Chip(s.name + " · عليه ${money(owed)} ج.م", supPay?.id == s.id, { supPay = s })
                        }
                    }
                    supPay?.let { s ->
                        val owed = store.owedTo(s.id)
                        Spacer(Modifier.height(dp(6)))
                        Text(
                            if (amt > owed + 0.005) "المستحق ${money(owed)} ج.م — والزيادة ${money(Math.round((amt - owed) * 100.0) / 100.0)} ج.م هتتسجل رصيد ليك عنده"
                            else "الباقي على ${s.name} بعد السداد: ${money(Math.round((owed - amt) * 100.0) / 100.0)} ج.م",
                            color = if (amt > owed + 0.005) Pal.amber else Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                }
            }
            Spacer(Modifier.height(dp(10)))
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                BigField(note, { note = it }, "ملاحظة (اختياري)", Modifier.weight(1f), height = 58)
                PrimaryBtn("سجّل", {
                    if (isSupPay) {
                        val s = supPay ?: return@PrimaryBtn
                        val err = store.paySupplierExpense(s, amt, note, from, user)
                        if (err != null) toast(err)
                        else { toast("اتسجل سداد ${money(amt)} ج.م لـ ${s.name} · الباقي عليه ${money(store.owedTo(s.id))} ج.م"); type = ""; amount = ""; note = ""; supPay = null; showingForm = false }
                    } else {
                        val err = store.addExpense(type, amt, note, user, from, paidTo, cafe = cafeExp)
                        if (err != null) toast(err)
                        else {
                            toast("اتسجل مصروف ${money(amt)} ج.م: ${type.trim()}" + (if (cafeExp) " (تصنيع)" else ""))
                            type = ""; amount = ""; note = ""; paidTo = ""; cafeExp = false; showingForm = false
                        }
                    }
                }, Modifier.width(dp(150)), color = Pal.tealBtn, height = 58, enabled = type.isNotBlank() && amt > 0 && (!isSupPay || supPay != null))
            }
            if (cafeAllowed && !isSupPay) {
                Spacer(Modifier.height(dp(10)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(checked = cafeExp, onCheckedChange = { cafeExp = it }, modifier = Modifier.graphicsLayer(scaleX = 1.3f, scaleY = 1.3f))
                    Column {
                        Text("مصروف تصنيع", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Text("غاز، أنبوبة، حاجات بتتصرف على التصنيع نفسه. بيدخل «حساب التصنيع» ومش بيتحسب مع مصاريف المكان العامة.",
                            color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                    }
                }
            }
            Spacer(Modifier.height(dp(12)))
            Text("مصدر الفلوس:", color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            PayMethodsRow(store, from, { from = it }, cashLabel = "من الدرج", extra = listOf(Pay.OUTSIDE to "اتدفع من بره الدرج"))
            if (from == Pay.CASH && user.maySeeManagerFigures) Text("اللي في الدرج دلوقتي: ${money(store.drawerNow())} ج.م", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                Text("أجور العمال:", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                listOf("يومية", "أسبوعي", "شهري").forEach { t -> Chip(t, type.trim() == t, { type = t }) }
            }
            Spacer(Modifier.height(dp(8)))
            val typeHits = store.expenseTypes.filter { type.isBlank() || (it.contains(type.trim()) && it != type.trim()) }.take(6)
            if (typeHits.isNotEmpty()) {
                Spacer(Modifier.height(dp(10)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (type.isBlank()) "النوع (اللي اتكتب قبل كده):" else "اختار:", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    typeHits.forEach { t -> Chip(t, false, { type = t }) }
                }
            } else if (type.isNotBlank() && store.expenseTypes.none { it == type.trim() }) {
                Spacer(Modifier.height(dp(8)))
                Text("نوع جديد: «${type.trim()}» هيتحفظ للمرة الجاية", color = Pal.tealDeep, fontSize = fs(15), fontFamily = Body)
            }
            val payeeHits = if (isSupPay) emptyList() else store.expensePayees.filter { paidTo.isBlank() || (it.contains(paidTo.trim()) && it != paidTo.trim()) }.take(6)
            if (payeeHits.isNotEmpty()) {
                Spacer(Modifier.height(dp(8)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (paidTo.isBlank()) "اتدفع لـ (قبل كده):" else "اختار:", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    payeeHits.forEach { t -> Chip(t, false, { paidTo = t }) }
                }
            } else if (paidTo.isNotBlank() && store.expensePayees.none { it == paidTo.trim() }) {
                Spacer(Modifier.height(dp(8)))
                Text("اسم جديد: «${paidTo.trim()}» هيتحفظ للمرة الجاية", color = Pal.tealDeep, fontSize = fs(15), fontFamily = Body)
            }
        }
        }
        if (!narrowExp || !showingForm) {
        if (list.isEmpty()) {
            Spacer(Modifier.height(dp(6)))
            Text("مفيش مصروفات $dayLabel.", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
        } else {
        Spacer(Modifier.height(dp(6)))
        if (!narrowExp) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("مصروفات $dayLabel", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.weight(1f))
            Text("${list.size} مصروف · ${money(total)} ج.م", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        }
        Spacer(Modifier.height(dp(6)))
        CardBox(Modifier.fillMaxWidth().weight(1f), pad = if (narrowExp) 8 else 16) {
            LazyCol(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(dp(8))) {
            items(list) { e ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.white)
                        .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12))).padding(horizontal = dp(16), vertical = dp(if (narrowExp) 8 else 16)),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(e.type, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val sub = listOf(if (e.paidFrom == Pay.CASH) "من الدرج" else Pay.label(e.paidFrom), if (e.paidTo.isNotBlank()) "لـ ${e.paidTo}" else "", e.note, if (e.by.isNotBlank()) "سجّله ${e.by}" else "").filter { it.isNotBlank() }.joinToString(" · ")
                        if (sub.isNotEmpty()) Text(sub, color = Pal.ink2, fontSize = fs(16), fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("${money(e.amount)} ج.م", color = Pal.red, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
                    if (user.allows("reports")) {
                        val revd = store.reversedExpense(e.id) != null
                        when {
                            e.reversalOf != 0L -> Text("قيد عكسي", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                            revd -> Text("اتعمله عكس", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                            // سداد المورد مربوط بدفعة على حساب المورد: عكسه لوحده بيكدب الحساب، فمفيش زرار عكس
                            e.type.trim() == "سداد مورد" -> Text("سداد مورد — بيتصلح من حساب المورد", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                            // يوم مفتوح: مسح بكود مدير. يوم/وردية مقفولة: مفيش مسح، عكس المصروف بسبب
                            store.expenseDayOpen(e) -> GhostBtn("مسح", { askDel = e }, Modifier.width(dp(86)), height = 44, tint = Pal.red)
                            else -> GhostBtn("عكس المصروف", { askRev = e }, Modifier.width(dp(140)), height = 44, tint = Pal.red)
                        }
                    }
                }
            }
            }
        }
        }
    }
    }

    }

    // مسح مصروف في يوم مفتوح: كود مدير إلزامي (لو اللي داخل مش مدير)، والسجل بيحفظ مين مسحه
    askDel?.let { e ->
        var pin by remember(e.id) { mutableStateOf("") }
        var err by remember(e.id) { mutableStateOf("") }
        WideAlertDialog(width = 560,
            onDismissRequest = { askDel = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "امسح المصروف", onClick = {
                    val m = store.deleteExpense(e.id, user, pin)
                    if (m != null) err = m else { askDel = null; toast("اتمسح المصروف") }
                }) { Text("امسح", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) }
            },
            dismissButton = { TextButton(tip = "رجوع", onClick = { askDel = null }) { Text("رجوع", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
            title = { Text("مسح مصروف", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    Text("${e.type} · ${money(e.amount)} ج.م" + (if (e.note.isNotBlank()) " · ${e.note}" else ""), color = Pal.ink, fontSize = fs(18), fontFamily = Body)
                    Text("المسح بيتسجل باسم اللي مسحه ووقته، وبيتشال من تقرير اليوم.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    if (user.role != "manager") {
                        Text("كود المدير", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                        BigField(pin, { pin = it.filter { c -> c.isDigit() }.take(4); err = "" }, "٤ أرقام", Modifier.width(dp(220)), height = 58, keyboardNumbers = true, password = true)
                    }
                    if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
            })
    }

    // عكس مصروف في يوم/وردية مقفولة: سبب إلزامي + مدير، والأصل بيفضل ظاهر
    askRev?.let { e ->
        var reason by remember(e.id) { mutableStateOf("") }
        var pin by remember(e.id) { mutableStateOf("") }
        var err by remember(e.id) { mutableStateOf("") }
        WideAlertDialog(width = 600,
            onDismissRequest = { askRev = null }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "اعكس المصروف", onClick = {
                    val m = store.reverseExpense(e.id, reason, user, pin)
                    if (m != null) err = m else { askRev = null; toast("اتعمل قيد عكسي للمصروف") }
                }) { Text("اعكس", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) }
            },
            dismissButton = { TextButton(tip = "رجوع", onClick = { askRev = null }) { Text("رجوع", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
            title = { Text("عكس مصروف", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    Text("${e.type} · ${money(e.amount)} ج.م" + (if (e.date.isNotBlank()) " · ${e.date}" else ""), color = Pal.ink, fontSize = fs(18), fontFamily = Body)
                    Text("يوم المصروف اتقفل، فمفيش مسح. القيد العكسي بيسجّل مبلغ بالسالب بسبب، والمصروف الأصلي بيفضل ظاهر في السجل.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Text("السبب (إلزامي)", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    BigField(reason, { reason = it; err = "" }, "ليه بتعكسه؟", Modifier.fillMaxWidth(), height = 58)
                    if (user.role != "manager") {
                        Text("كود المدير", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                        BigField(pin, { pin = it.filter { c -> c.isDigit() }.take(4); err = "" }, "٤ أرقام", Modifier.width(dp(220)), height = 58, keyboardNumbers = true, password = true)
                    }
                    if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
            })
    }
}
