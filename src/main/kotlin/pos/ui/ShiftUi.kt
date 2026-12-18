package pos.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import pos.data.*
import pos.ltr

private fun signed(v: Double) = ltr((if (v > 0) "+" else if (v < 0) "−" else "") + money(kotlin.math.abs(v)))

/** بداية شيفت: رصيد أول الدرج (الافتراضي آخر عدّ) */
@Composable
fun StartShiftDialog(store: Store, user: User, toast: (String) -> Unit, onBack: (() -> Unit)? = null) {
    val lastCount = store.lastCounted()
    // الخانة بتفتح فاضية دايمًا: الكاشير بيعدّ ويكتب بنفسه، والرقم القديم ملاحظة تحتها.
    // (كانت بتفتح مليانة بآخر عدّ، فالكاشير بيدوس ويعدّي على رقم قديم)
    var float by remember { mutableStateOf("") }
    var confirmMismatch by remember { mutableStateOf(false) }
    var mgrPin by remember { mutableStateOf("") }
    var mgrOk by remember { mutableStateOf<User?>(null) }
    var lockTick by remember { mutableStateOf(0) }
    // رسالة الرفض لازم تبان جوه النافذة: الشريط اللي تحت الهيدر بيترسم ورا النافذة،
    // فالموظف على ٩٠٠x٦٠٠ كان بيضغط ويستنى ومش شايف ليه الشيفت مابيبدأش.
    var say2 by remember { mutableStateOf("") }
    val lockedSec = remember(lockTick) { store.pinLockedSeconds() }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000); lockTick++ } }
    WideAlertDialog(width = 568, 
        onDismissRequest = {}, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        // مخرج آمن: بيرجع للشاشة ويلغي العملية اللي فتحت النافذة. مابيبدأش شيفت ومابيبيعش،
        // والشرط لسه مكانه — لو دوس دفع تاني النافذة هتظهر تاني. مفيش احتجاز ومفيش تخطي.
        dismissButton = {
            if (onBack != null) TextButton(tip = "رجوع — يلغي العملية ويرجع للشاشة", onClick = onBack) {
                Text("رجوع", fontSize = fs(18), fontFamily = Body)
            }
        },
        confirmButton = {
            TextButton(tip = "ابدأ الشيفت", onClick = {
                val v = float.toDoubleOrNull()
                if (v == null) { say2 = "اكتب الفلوس اللي في الدرج دلوقتي (ممكن صفر)."; toast(say2) }
                else {
                    val needMgr = user.role != "manager" && kotlin.math.abs(v - lastCount) > 50.0 && lastCount > 0
                    if (needMgr && mgrOk == null) { say2 = "محتاج موافقة المدير عشان تبدأ."; toast(say2) }
                    else if (lastCount > 0 && kotlin.math.abs(v - lastCount) > 0.004 && !confirmMismatch) confirmMismatch = true
                    else {
                        val err = store.startShift(user, v)
                        if (err != null) { say2 = err; toast(err) } else toast("بدأ الشيفت. يوم موفق يا ${user.name}")
                    }
                }
            }) {
                val fv0 = float.toDoubleOrNull()
                val waitingMgr = user.role != "manager" && lastCount > 0 && fv0 != null && kotlin.math.abs(fv0 - lastCount) > 50.0 && mgrOk == null
                // الخانة فاضية = الزرار باهت ومش بيبدأ شيفت
                Text(if (confirmMismatch) "متأكد، ابدأ بالرقم ده" else "ابدأ الشيفت", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body,
                    color = if (fv0 == null) Pal.ink2.copy(alpha = 0.55f) else if (waitingMgr) Pal.ink2 else if (confirmMismatch) Pal.amber else Pal.tealDeep)
            }
        },
        title = { Text("بداية الشيفت", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(520)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("أهلًا ${user.name}. عُد الكاش اللي في الدرج واكتبه بنفسك.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                if (say2.isNotBlank()) Text(say2, color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                BigField(float, { v -> float = v.filter { c -> c.isDigit() || c == '.' }; confirmMismatch = false }, "الكاش اللي في الدرج دلوقتي", Modifier.fillMaxWidth(), height = 60, keyboardNumbers = true)
                // الرقم القديم ملاحظة تحت الخانة، مش جواها
                if (user.maySeeManagerFigures && lastCount > 0) Text("آخر مرة اتعدّت: ${money(lastCount)} ج.م",
                    color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                val fv = float.toDoubleOrNull()
                // أرقام الفرق للمدير بس (قرار أمر ١٨/١٢): الكاشير بيعدّ ويكتب وخلاص.
                val isMgr = user.role == "manager"
                if (isMgr && confirmMismatch && fv != null && kotlin.math.abs(fv - lastCount) > 0.004) {
                    val diff = fv - lastCount
                    Text("تنبيه: الرقم مختلف عن آخر قفلة (${money(lastCount)} ج.م) بفرق ${ltr((if (diff > 0) "+" else "−") + money(kotlin.math.abs(diff)))} ج.م. الفرق ده هيظهر للمدير في الورديات.",
                        color = Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                if (!isMgr && lastCount > 0 && fv != null && kotlin.math.abs(fv - lastCount) > 50.0) {
                    // محايدة ومن غير أي رقم: الكاشير مش شايف الفرق
                    Text("الرقم مختلف عن آخر مرة — محتاج موافقة المدير عشان تبدأ.",
                        color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    BigField(mgrPin, { v ->
                        mgrPin = v.filter { c -> c.isDigit() }.take(4)
                        mgrOk = store.tryManagerPin(mgrPin)
                    }, "كود المدير", Modifier.fillMaxWidth(), height = 56, keyboardNumbers = true, password = true)
                    if (lockedSec > 0) Text("محاولات كتير غلط. الكود اتقفل $lockedSec ثانية، استنى شوية.", color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    else if (mgrOk != null) Text("تمام، المدير ${mgrOk!!.name} وافق", color = Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    else if (mgrPin.length >= 4) Text("الكود مش صح", color = Pal.red, fontSize = fs(15), fontFamily = Body)
                }
            }
        }
    )
}

@Composable
private fun Line(label: String, value: String, bold: Boolean = false, color: androidx.compose.ui.graphics.Color = Pal.ink) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (bold) Pal.ink else Pal.ink2, fontSize = fs(if (bold) 19 else 17), fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontFamily = Body)
        Spacer(Modifier.weight(1f))
        Text(value, color = color, fontSize = fs(if (bold) 21 else 18), fontWeight = FontWeight.Bold, fontFamily = Head)
    }
}

/** إجمالي المبيعات كل الطرق — أهم سطر بعد المتوقع في الدرج، بيقعد فوق */
@Composable
private fun XSalesTotal(store: Store, start: String, end: String) {
    val xs = store.xSales(start, end)
    Line("إجمالي المبيعات (كل الطرق)", "${money(xs.totalSales)} ج.م", bold = true)
}

/** تفصيل المبيعات: كل طريقة بمبلغها وعدد فواتيرها، الآجل، المرتجعات، الخصومات — قراءة بس */
@Composable
private fun XSalesDetail(store: Store, start: String, end: String) {
    val xs = store.xSales(start, end)
    fun cnt(n: Int) = when {
        n == 1 -> "فاتورة واحدة"
        n == 2 -> "فاتورتين"
        n <= 10 -> "$n فواتير"
        else -> "$n فاتورة"
    }
    Text("تفصيل المبيعات", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
    xs.methods.filter { it.count > 0 || it.total > 0.004 }.forEach { mt ->
        Line("مبيعات ${Pay.label(mt.method)}", "${money(mt.total)} ج.م · ${cnt(mt.count)}", color = Pal.ink2)
    }
    if (xs.creditCount > 0) Line("آجل على العملاء", "${money(xs.creditAmount)} ج.م · ${cnt(xs.creditCount)}", color = Pal.ink2)
    if (xs.returnsCount > 0) Line("مرتجعات", "${money(xs.returnsTotal)} ج.م · ${cnt(xs.returnsCount)}", color = Pal.red)
    if (xs.discounts > 0.004) Line("خصومات", "${money(xs.discounts)} ج.م", color = Pal.amber)
    if (xs.deliveryTotal > 0.004) Text("منها ${money(xs.deliveryTotal)} ج.م توصيل للمندوب — مش من مبيعات المحل", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
}

/** إنهاء الشيفت: ملخص + عدّ الكاش، وبعدها ملخص الفرق وتسجيل خروج */
@Composable
fun EndShiftDialog(store: Store, user: User, onCancel: () -> Unit, onDone: () -> Unit, toast: (String) -> Unit) {
    val sh = remember { store.openShiftOf(user) }
    var counted by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var closeError by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<Shift?>(null) }
    var askOpen by remember { mutableStateOf(false) }   // تنبيه الطاولات المفتوحة قبل القفل
    var apprAsk by remember { mutableStateOf(false) }   // الفرق فوق الحد: كود شخص تاني بيوافق
    var apprWho by remember { mutableStateOf<User?>(null) }
    if (sh == null) { onCancel(); return }
    if (askOpen) {
        val open = store.db.tableOrders
        val tot = open.sumOf { it.total }
        WideAlertDialog(width = 568, 
            onDismissRequest = { askOpen = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = { TextButton(onClick = { askOpen = false; val c = counted.toDoubleOrNull(); if (c != null) { val pr = store.shiftCloseProblem(user, c, note, apprWho); if (pr != null) toast(pr) else { result = store.closeShift(user, c, note = note, approver = apprWho); if (result == null) closeError = store.lastWriteError() ?: "الشيفت ماقفلش. حاول تاني." } } }) {
                Text("اقفل برضه", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) } },
            dismissButton = { TextButton(onClick = { askOpen = false; onCancel() }) { Text("رجوع للطاولات", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
            title = { Text(if (open.size == 1) "فيه طاولة مفتوحة" else "فيه ${open.size} طاولات مفتوحة", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(520)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    Text("إجمالي اللي عليها ${money(tot)} ج.م.", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Text("لو قفلت الشيفت دلوقتي، الطلبات دي هتفضل مفتوحة ومن غير فاتورة، ومش هتدخل في قفلة الدرج. الأفضل تقفلها الأول.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                }
            }
        )
    }
    if (apprAsk) {
        var pin by remember { mutableStateOf("") }
        var pNote by remember { mutableStateOf("") }
        WideAlertDialog(width = 560,
            onDismissRequest = { apprAsk = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "الموافقة", onClick = {
                    val who = store.userByCode(pin)
                    when {
                        pin.isBlank() -> pNote = "اكتب كود الشخص اللي بيوافق"
                        who == null -> pNote = "الكود ده مش معروف"
                        who.id == user.id -> pNote = "مينفعش توافق على فرق ورديتك — لازم شخص تاني"
                        store.approvers(user.id).none { it.id == who.id } -> pNote = "الكود ده مش لشخص معاه تيك «الموافقة على استثناء شخص تاني»"
                        else -> { apprWho = who; apprAsk = false }
                    }
                }) { Text("الموافقة", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            },
            dismissButton = { TextButton(tip = "رجوع", onClick = { apprAsk = false }) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("الفرق فوق الحد", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column {
                    Text("الفرق في الدرج عدّى الحد المسموح. القفلة محتاجة كود شخص تاني معاه تيك الموافقة، والموافقة بتتسجل في سجل الاستثناءات.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Spacer(Modifier.height(dp(10)))
                    BigField(pin, { v -> pin = v.filter { it.isDigit() }.take(8); pNote = "" }, "كود اللي بيوافق", Modifier.fillMaxWidth(), height = 50, keyboardNumbers = true)
                    if (pNote.isNotEmpty()) { Spacer(Modifier.height(dp(6))); Text(pNote, color = Pal.red, fontSize = fs(16), fontFamily = Body) }
                }
            }
        )
    }
    val r = result
    val f = r ?: store.shiftFigures(sh.startTs, nowStamp(), sh.openFloat)
    WideAlertDialog(width = 608, 
        onDismissRequest = { if (r == null) onCancel() }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = {
                if (r != null) onDone() else {
                    val c = counted.toDoubleOrNull()
                    val open = store.db.tableOrders
                    if (c == null) toast("اكتب الكاش اللي عدّيته في الدرج.")
                    else if (store.shiftCloseProblem(user, c, note, apprWho) != null) {
                        val pr = store.shiftCloseProblem(user, c, note, apprWho) ?: ""
                        // الفرق فوق الحد ومفيش موافقة لسه: نطلب كود شخص تاني بدل ما نقفل
                        if (apprWho == null && store.shiftCloseNeedsApproval(user, c)) apprAsk = true else toast(pr)
                    }
                    else if (open.isNotEmpty() && !askOpen) askOpen = true      // مش بنقفل من غير ما نقوله
                    else {
                        result = store.closeShift(user, c, note = note, approver = apprWho)
                        // قفلة ماتسجّلتش: مفيش شاشة «اتقفل الشيفت» — نقول السبب والوردية تفضل مفتوحة
                        if (result == null) closeError = store.lastWriteError() ?: "الشيفت ماقفلش. حاول تاني."
                    }
                }
            }) { Text(if (r != null) "تمام، تسجيل خروج" else "إنهاء الشيفت", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { if (r == null) TextButton(tip = "رجوع", onClick = onCancel) { Text("رجوع", fontSize = fs(18), fontFamily = Body) } },
        title = { Text(if (r != null) "اتقفل الشيفت" else "إنهاء الشيفت", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            ScrollCol(Modifier.width(dp(560)).heightIn(max = dp(470)), verticalArrangement = Arrangement.spacedBy(dp(6))) {
                val x = r ?: f
                Text("${user.name} · من ${fmtTime(sh.startTs)} · ${x.salesCount} فاتورة", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                if (r == null) {
                    if (closeError.isNotBlank()) Text(closeError, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    // المتوقع وأرقام الكاش مخفيين لحد ما الموظف يعدّ ويكتب، عشان محدش يكتب الرقم المتوقع من غير عدّ
                    BigField(counted, { v -> counted = v.filter { c -> c.isDigit() || c == '.' } }, "اكتب الكاش اللي عدّيته في الدرج", Modifier.fillMaxWidth(), height = 60, keyboardNumbers = true)
                    BigField(note, { v -> note = v.take(120) }, "ملاحظة (اختياري)", Modifier.fillMaxWidth(), height = 52)
                    apprWho?.let { Line("موافقة الفرق", it.name, color = Pal.tealDeep) }
                } else {
                    if (user.maySeeManagerFigures) {
                        (x.byMethod.entries.toList()).forEach { (m, v) -> Line("مبيعات ${Pay.label(m)}", "${money(v)} ج.م") }
                        HLine()
                        Line("الفكة أول الدرج", "${money(sh.openFloat)} ج.م")
                        Line("+ مبيعات كاش", "${money(x.cashSales)} ج.م")
                        if (x.collected > 0) Line("+ تحصيل آجل كاش", "${money(x.collected)} ج.م")
                        if (x.cashRefunds > 0) Line("− مرتجعات رجعت كاش", "${money(x.cashRefunds)} ج.م")
                        if (x.drawerExp > 0) Line("− مصروفات ومشتريات من الدرج", "${money(x.drawerExp)} ج.م")
                        if (x.cashTakes > 0) Line("− إيراد سحبه المدير", "${money(x.cashTakes)} ج.م")
                        if (x.deliveryLoss > 0) Text("منها توصيل فاشل للمندوب ${money(x.deliveryLoss)} ج.م", color = Pal.red, fontSize = fs(14), fontFamily = Body)
                        HLine()
                        Line("المتوقع في الدرج", "${money(x.expected)} ج.م", bold = true)
                        val pend = store.pendingChangeCarries().sumOf { it.amount }
                        if (pend > 0.004) Text("منها ${money(pend)} ج.م فكة معلّقة على العملاء — مش حق المحل", color = Pal.amber, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                    Line("اللي اتعدّ", "${money(r.counted)} ج.م", bold = true)
                    // رقم الفرق للمدير بس
                    if (user.maySeeManagerFigures) {
                        val v = r.variance
                        Line(if (v < 0) "عجز" else if (v > 0) "زيادة" else "الفرق", if (v == 0.0) "مظبوط ✓" else "${signed(v)} ج.م", bold = true, color = if (v < 0) Pal.red else if (v > 0) Pal.amber else Pal.tealDeep)
                    }
                    if (r.note.isNotBlank()) Text("ملحوظتك: ${r.note}", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    Text("اتسجل باسمك وبالوقت. الشيفت الجاي هيبدأ بالكاش ده.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                }
            }
        }
    )
}

/** تقرير وردية مقفولة للمدير: نفس أرقام قفلة الشيفت (بيعرضها التقارير عند العجز، وشاشة الورديات بالضغط على أي وردية) */
@Composable
fun ShiftReportDialog(store: Store, sh: Shift, closer: User? = null, readOnly: Boolean = false, onClose: () -> Unit) {
    val managerFigures = closer.maySeeManagerFigures
    var mgrCount by remember { mutableStateOf("") }
    // رسالة فشل القفلة من هنا (المدير بيقفل وردية الموظف): النافذة مالهاش توست برة
    var closeErr by remember { mutableStateOf("") }
    val f = store.shiftFigures(sh.startTs, if (sh.endTs.isBlank()) nowStamp() else sh.endTs, sh.openFloat)
    WideAlertDialog(width = 608, 
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(tip = "تمام", onClick = onClose) { Text("تمام", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
        title = { Text((if (sh.endTs.isBlank()) "تقرير نص الوردية (X) · " else "وردية ") + sh.userName + " · " + fmtDate(sh.startTs.take(10)), fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            ScrollCol(Modifier.width(dp(560)).heightIn(max = dp(470)), verticalArrangement = Arrangement.spacedBy(dp(6))) {
                Text("من ${fmtTime(sh.startTs)}" + (if (sh.endTs.isNotBlank()) " إلى ${fmtTime(sh.endTs)}" else " · الشيفت لسه مفتوح — ده تقرير نص الوردية (X)، مفيش أي تقفيل") + " · ${f.salesCount} فاتورة", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                XSalesTotal(store, sh.startTs, if (sh.endTs.isBlank()) nowStamp() else sh.endTs)
                HLine()
                // مكونات الدرج (فكة + كاش + تحصيل − مرتجعات − مصروفات) للمدير بس:
                // لو ظهرت للموظف يقدر يجمعها ويطلع المتوقع، ومعاه عدّه، فيحسب الفرق — وده اللي بيتقفل هنا.
                if (managerFigures) {
                    Line("الفكة أول الدرج", "${money(sh.openFloat)} ج.م")
                    if (sh.openDiff != 0.0) Text("فرق افتتاحي عن آخر قفلة: ${signed(sh.openDiff)} ج.م", color = if (sh.openDiff < 0) Pal.red else Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Line("+ مبيعات كاش", "${money(f.cashSales)} ج.م")
                    if (f.collected > 0) Line("+ تحصيل آجل كاش", "${money(f.collected)} ج.م")
                    if (f.cashRefunds > 0) Line("− مرتجعات رجعت كاش", "${money(f.cashRefunds)} ج.م")
                    // مرتجعات كل موظف في الفترة دي (الحد التراكمي بيتحسب عليها)
                    store.db.returns.filter { it.ts >= sh.startTs && (sh.endTs.isBlank() || it.ts <= sh.endTs) && !it.failedDelivery && it.refund > 0.004 }
                        .groupBy { it.byName }.forEach { (n, l) -> Line("مرتجعات $n المتردة", "${money(l.sumOf { it.refund })} ج.م") }
                    if (f.drawerExp > 0) Line("− مصروفات ومشتريات من الدرج", "${money(f.drawerExp)} ج.م")
                    if (f.deliveryLoss > 0) Text("منها توصيل فاشل للمندوب ${money(f.deliveryLoss)} ج.م", color = Pal.red, fontSize = fs(14), fontFamily = Body)
                }
                HLine()
                if (managerFigures) Line("المتوقع في الدرج", "${money(f.expected)} ج.م", bold = true)
                val pend = store.pendingChangeCarries().sumOf { it.amount }
                if (pend > 0.004) Text("منها ${money(pend)} ج.م فكة معلّقة على العملاء — مش حق المحل", color = Pal.amber, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                HLine()
                XSalesDetail(store, sh.startTs, if (sh.endTs.isBlank()) nowStamp() else sh.endTs)
                // السلات المعلقة: بتظهر في التقرير كقراءة بس — مالهاش دخل بالتقفيل
                val heldNow = store.heldInvoices()
                if (heldNow.isNotEmpty()) Line("سلات معلقة (مش في التقفيل)", "${money(heldNow.sumOf { it.total })} ج.م · ${heldNow.size} سلة", color = Pal.amber)
                if (sh.auto) Text("اتقفلت من غير جرد — مفيش عدّ فعلي يتقارن.", color = Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                else if (sh.closed) {
                    if (sh.closedBy.isNotBlank()) Text("اتقفلت بواسطة المدير ${sh.closedBy}", color = Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    if (managerFigures) {
                        Line("اللي اتعدّ", "${money(sh.counted)} ج.م", bold = true)
                        val v = sh.variance
                        Line(if (v < 0) "عجز" else if (v > 0) "زيادة" else "الفرق", if (v == 0.0) "مظبوط ✓" else "${signed(v)} ج.م", bold = true, color = if (v < 0) Pal.red else if (v > 0) Pal.amber else Pal.tealDeep)
                    }
                }
                else if (readOnly || !managerFigures) {
                    // تقرير نص الوردية (X): قراءة بس — مفيش عدّ ولا تقفيل ولا أي تغيير في أي رقم
                    HLine()
                    Text("ده تقرير قراءة بس — مفيش عدّ ومفيش تقفيل. للتقفيل اضغط على الوردية نفسها من القايمة.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                }
                else {
                    // وردية لسه مفتوحة (الموظف نسي يقفلها): المدير يقفلها بعدّ الدرج
                    val owner = store.db.users.firstOrNull { u -> u.id == sh.userId }
                    if (owner != null) {
                        HLine()
                        Text("الوردية لسه مفتوحة. عدّ الدرج واقفلها بدل ${sh.userName}:", color = Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                        BigField(mgrCount, { v -> mgrCount = v.replace(',', '.').filter { c -> c.isDigit() || c == '.' }.take(9) }, "الكاش اللي في الدرج", Modifier.fillMaxWidth(), height = 54, keyboardNumbers = true)
                        if (closeErr.isNotBlank()) Text(closeErr, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                        PrimaryBtn("اقفل الشيفت", {
                            val c = mgrCount.toDoubleOrNull()
                            if (c != null) {
                                // قفلة المدير لوردية الموظف: نفس القاعدة — لو ماتسجّلتش، الشاشة تفضل والسبب يبان
                                val done = store.closeShift(owner, c, closer)
                                if (done != null) onClose() else closeErr = store.lastWriteError() ?: "الشيفت ماقفلش — حاول تاني"
                            }
                        }, Modifier.fillMaxWidth(), enabled = mgrCount.toDoubleOrNull() != null)
                    }
                }
            }
        }
    )
}

/** للمدير: كل الشيفتات والفروقات */
@Composable
fun ShiftsScreen(store: Store, user: User? = null) {
    val managerFigures = user.maySeeManagerFigures
    val list = store.db.shifts.sortedByDescending { it.id }
    var report by remember { mutableStateOf<Shift?>(null) }
    var xreport by remember { mutableStateOf<Shift?>(null) }
    report?.let { ShiftReportDialog(store, it, user) { report = null } }
    xreport?.let { ShiftReportDialog(store, it, user, readOnly = true) { xreport = null } }
    val d = today()
    val todayShifts = list.filter { it.startTs.take(10) == d }
    // الوردية المفتوحة أرقامها لسه مش مخزّنة (بتتكتب وقت القفلة بس) فبتتحسب من دفتر الحركات بنفس دالة التقرير.
    // الوردية المقفولة بتعرض أرقامها المخزّنة وقت القفلة زي ما هي — مانعيدش حساب تاريخ ولا نخمّن رقم لسجل ناقص.
    val open = list.firstOrNull { !it.closed }
    val openFig = open?.let { store.shiftFigures(it.startTs, it.endTs.ifBlank { nowStamp() }, it.openFloat) }
    val cashToday = todayShifts.sumOf { if (it.id == open?.id) openFig?.cashSales ?: 0.0 else it.cashSales }
    val expToday = todayShifts.sumOf { if (it.id == open?.id) openFig?.drawerExp ?: 0.0 else it.drawerExp }
    // المتوقع في الدرج دلوقتي: نفس معادلة التقرير — أول الدرج + كاش البيع − مرتجعات كاش + تحصيل آجل
    // − مصروفات من الدرج − سحب المدير + إيداعات الدرج + ترحيل الفكة الداخل − الخارج
    val drawerNow = openFig?.expected
    val tot = list.filter { it.closed && !it.auto }.sumOf { it.variance }
    // الصفحة كلها بتـscroll: على ٩٠٠×٦٠٠ الأرقام والصفوف وحركة الدرج أطول من النافذة،
    // فبدل ما حاجة تتقص تحت الحد، كل حاجة توصلها بالسكرول
    ScrollCol(Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
        ScreenHeader("الورديات", if (managerFigures) "كل شيفت، مين قفله، والعجز أو الزيادة." else "كل شيفت ومين قفله.")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(10))) {
            StatCard("كاش النهاردة", money(cashToday), if (todayShifts.isEmpty()) "لسه مفيش وردية النهاردة" else "من ${todayShifts.size} ${if (todayShifts.size == 1) "وردية" else "ورديات"}", Modifier.weight(1f))
            if (managerFigures) StatCard(if (open != null) "المتوقع في الدرج دلوقتي" else "المتوقع آخر الشيفت", money(drawerNow ?: todayShifts.sumOf { it.expected }), if (open != null) "الشيفت شغال دلوقتي" else "كله مقفول", Modifier.weight(1f))
            if (managerFigures) StatCard("إجمالي الفروقات", if (tot == 0.0) "مفيش فروقات" else "${signed(tot)} ج.م", "مصروفات من الدرج ${money(expToday)}", Modifier.weight(1f), accent = if (tot < 0) Pal.red else Pal.ink)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("الورديات", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.weight(1f))
            // تقرير نص الوردية (X): على الوردية المفتوحة بس — قراءة من غير أي تقفيل ولا تغيير في أي رقم
            if (open != null) {
                GhostBtn("تقرير نص الوردية (X)", { xreport = open }, Modifier.width(dp(230)), height = 44)
                Spacer(Modifier.width(dp(10)))
            }
            Text("${list.size} ${if (list.size == 1) "وردية" else "ورديات"}", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        }
        if (list.isEmpty()) {
            CardBox(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().height(dp(150)), contentAlignment = Alignment.Center) {
                    EmptyNote("لسه مفيش ورديات", "بتظهر هنا لما الموظف يبدأ ويقفل شيفت.")
                }
            }
        } else {
            // الورديات بارتفاعها الطبيعي جوه صفحة بتـscroll — الصفوف كلها بتتوصل، مفيش صف بيتقص
            CardBox(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(dp(8))) { list.forEach { s -> ShiftRow(s, managerFigures, if (s.id == open?.id) openFig else null) { report = s } } }
            }
        }
        // حركة الدرج بالتفصيل للمدير بس — الموظف يقدر يجمع حركاتها ويطلع المتوقع
        if (managerFigures) DrawerPanel(store, d, Modifier.fillMaxWidth().height(dp(330)))
    }
}

/** حركة الدرج النهاردة: كل فلوس دخلت أو خرجت من الدرج بالوقت والموظف والوردية — بياخد باقي الشاشة وبيـscroll جواه */
@Composable
private fun DrawerPanel(store: Store, day: String, mod: Modifier) {
    val db = store.db
    val moves = remember(day, db.shifts.size, db.invoices.size, db.expenses.size, db.collections.size, db.returns.size, db.cashTakes.size) { store.drawerMoves(day) }
    val net = moves.sumOf { it.amount }
    CardBox(mod) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(dp(4))) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("حركة الدرج النهاردة", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.width(dp(8)))
                Text("${moves.size} حركة", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Spacer(Modifier.weight(1f))
                Text("صافي الحركة ${signed(net)} ج.م", color = if (net < 0) Pal.red else Pal.tealDeep, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Head("الوقت", 80); Head("الحركة", 110); HeadW("البيان"); Head("الموظف", 130); Head("الوردية", 110); Head("المبلغ", 120, end = true)
            }
            HLine()
            if (moves.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    EmptyNote("مفيش حركة على الدرج النهاردة", "أي بيع كاش أو مصروف أو سحب إيراد بيظهر هنا بالوقت والموظف.")
                }
            } else {
                LazyCol(Modifier.weight(1f).fillMaxWidth()) {
                    items(moves) { m -> MoveRow(m) }
                }
            }
        }
    }
}

@Composable
private fun RowScope.Head(label: String, w: Int, end: Boolean = false) {
    Text(label, color = Pal.ink2, fontSize = fs(13), fontFamily = Body, modifier = Modifier.width(dp(w)), textAlign = if (end) androidx.compose.ui.text.style.TextAlign.End else androidx.compose.ui.text.style.TextAlign.Start)
}

@Composable
private fun RowScope.HeadW(label: String) {
    Text(label, color = Pal.ink2, fontSize = fs(13), fontFamily = Body, modifier = Modifier.weight(1f))
}

@Composable
private fun MoveRow(m: DrawerMove) {
    val c = when {
        m.kind == "بيع" || m.kind == "تحصيل" -> Pal.tealDeep
        m.kind == "فتح درج" -> Pal.ink
        else -> Pal.red
    }
    val bg = if (c == Pal.ink) Pal.sand else if (c == Pal.red) Pal.redSoft else Pal.tealSoft
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = dp(5)), verticalAlignment = Alignment.CenterVertically) {
            Text(fmtTime(m.ts), color = Pal.ink2, fontSize = fs(15), fontFamily = Head, modifier = Modifier.width(dp(80)))
            Box(Modifier.width(dp(110))) { Pill(m.kind, c, bg) }
            Text(m.label, color = Pal.ink, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(m.person.ifBlank { "—" }, color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.width(dp(130)), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(m.shift.ifBlank { "—" }, color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.width(dp(110)), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(signed(m.amount), color = c, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head, modifier = Modifier.width(dp(120)), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        HLine()
    }
}

/** «أول الدرج» في صف الوردية: للمدير بس.
 *  جنب «مبيعات كاش» و«مصروفات» ومع عدّ الموظف بتكوّن معادلة جاهزة تطلّع المتوقع والفرق،
 *  فمش بنحطها في صف تقرير الموظف. الموظف بيكتب الفكة بنفسه في بداية الشيفت وبيقفل بعدّها. */
internal fun shiftRowShowsOpenFloat(managerFigures: Boolean): Boolean = managerFigures

/** سطر الوردية: كل اللي يهم المدير في نظرة — بداية ونهاية، مبيعات، فواتير، مصروفات، متوقع، اتسلّم، الفرق */
@Composable
private fun ShiftRow(s: Shift, managerFigures: Boolean, fig: Shift? = null, onOpen: () -> Unit) {
    CardBox(Modifier.fillMaxWidth().clickable { onOpen() }) {
        Column(verticalArrangement = Arrangement.spacedBy(dp(6))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.userName, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                Spacer(Modifier.width(dp(10)))
                Text("${fmtDate(s.startTs.take(10))} · من ${fmtTime(s.startTs)}" + (if (s.endTs.isNotBlank()) " لـ ${fmtTime(s.endTs)}" else " · شغال دلوقتي"), color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                if (managerFigures && s.openDiff != 0.0) {
                    Spacer(Modifier.width(dp(8)))
                    Text("فرق افتتاحي ${signed(s.openDiff)}", color = if (s.openDiff < 0) Pal.red else Pal.amber, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                Spacer(Modifier.weight(1f))
                if (s.auto) Pill("اتقفل من غير جرد", Pal.amber, Pal.amberSoft)
                else if (s.closed && managerFigures) Pill(if (s.variance == 0.0) "مظبوط" else if (s.variance < 0) "عجز ${money(-s.variance)}" else "زيادة ${money(s.variance)}", if (s.variance < 0) Pal.red else Pal.tealDeep, Pal.sand)
                else if (s.closed) Pill("مقفولة", Pal.ink, Pal.sand)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                // «أول الدرج» في صف الوردية للمدير بس: جنب «مبيعات كاش» و«مصروفات» ومع عدّ الموظف
                // بتبقى معادلة جاهزة تطلّع المتوقع والفرق. الموظف بيكتب الفكة في خطوة بداية الشيفت
                // وبيراجعها في شاشة بداية اليوم، فمش محتاجها في صف تقرير الوردية.
                if (shiftRowShowsOpenFloat(managerFigures)) ShiftCell("أول الدرج", money(s.openFloat))
                ShiftCell("مبيعات كاش", money(fig?.cashSales ?: s.cashSales))
                ShiftCell("فواتير", "${fig?.salesCount ?: s.salesCount}")
                ShiftCell("مصروفات", money(fig?.drawerExp ?: s.drawerExp))
                if (managerFigures) ShiftCell("متوقع", money(fig?.expected ?: s.expected))
                if (managerFigures) ShiftCell("اتسلّم", if (s.closed) money(s.counted) else "—")
                if (managerFigures) ShiftCell("الفرق", if (!s.closed) "—" else signed(s.variance), if (s.closed && s.variance < 0) Pal.red else Pal.ink)
            }
        }
    }
}

@Composable
private fun RowScope.ShiftCell(label: String, value: String, color: androidx.compose.ui.graphics.Color = Pal.ink) {
    Column(Modifier.weight(1f)) {
        Text(label, color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
        Text(value, color = color, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
    }
}
