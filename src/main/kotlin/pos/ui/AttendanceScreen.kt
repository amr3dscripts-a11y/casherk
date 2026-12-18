package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import pos.data.*

/**
 * الحضور والانصراف بكود الموظف.
 * الموظف بيكتب كوده فيتعرف عليه من كود الدخول نفسه، والنظام بيسجّل حركته هو مش حركة حد تاني.
 * المدير بس هو اللي بيقدر يضيف تسجيل يدوي (نسي يبصم) — بوقت وسبب ومين عمله، ومبيتمسحش.
 */
@Composable
fun AttendanceScreen(store: Store, user: User, toast: (String) -> Unit) {
    val isManager = user.role == "manager"
    val today = today()
    val rows = store.attOfDay(today).sortedBy { it.inTs }
    val inside = rows.filter { it.open }
    // مجموع النهاردة: اللي معروف بس. فترة مش معروفة ماتدخلش أي مجموع — وبنقول كام واحدة
    val minsToday = rows.map { store.attMinutesOrNull(it) }
    val totalMin = minsToday.filterNotNull().sum()
    val unknownToday = minsToday.count { it == null }
    var manual by remember { mutableStateOf(false) }

    // عدّاد بسيط عشان دقايق اللي لسه في الشغل تتحدّث من غير ما تلمس حاجة
    var tick by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(30000)
            tick++
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8))) {
        ScreenHeader("الحضور", "الحضور بيتسجل تلقائي مع دخول كل موظف بحسابه، والانصراف عند خروجه أو قفل الوردية — والمدير يشوف السجل") {
            if (isManager) GhostBtn("تسجيل يدوي", { manual = true }, Modifier.width(dp(190)), height = 54)
        }
        Spacer(Modifier.height(dp(10)))
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(dp(14))) {
            AutoAttCard(store, user, tick, Modifier.width(dp(452)).fillMaxHeight(), toast)
            CardBox(Modifier.weight(1f).fillMaxHeight(), pad = 14) {
                // سطر واحد لكل حاجة: العنوان لوحده، والتاريخ لوحده، والأقراص مع بعض — مفيش كلمة بتتقسم
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("النهاردة", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1, modifier = Modifier.weight(1f))
                    Pill("${inside.size} في الشغل الآن", Pal.tealDeep, Pal.tealSoft)
                }
                Spacer(Modifier.height(dp(4)))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    // التاريخ كامل بكلام عربي — «2026-12-13» كان بيتقطع
                    Text(
                        runCatching { dateAr(java.time.LocalDate.parse(today)) }.getOrDefault(today),
                        color = Pal.ink2, fontSize = fs(15), fontFamily = Body, maxLines = 1, modifier = Modifier.weight(1f)
                    )
                    Pill("${totalMin / 60} س ${totalMin % 60} د مسجلة", Pal.ink2, Pal.sand)
                    if (unknownToday > 0) {
                        Spacer(Modifier.width(dp(6)))
                        Pill("$unknownToday مش محسوم", Pal.amber, Pal.amberSoft)
                    }
                }
                Spacer(Modifier.height(dp(10)))
                if (rows.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text("مفيش تسجيل حضور النهاردة لسه.\nأول واحد يكتب كوده هيبدأ اليوم.", color = Pal.ink2, fontSize = fs(19), fontFamily = Body)
                    }
                } else {
                    LazyCol(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                        items(rows, key = { it.id }) { a -> AttRow(store, a, tick) }
                    }
                }
                // آخر ٧ أيام: مجموع ساعات كل موظف — المدير بيشوف الأسبوع من غير ما يفتح تقرير
                run {
                    val from = java.time.LocalDate.now().minusDays(6).toString()
                    val week = store.db.attendance.filter { it.date >= from }
                    if (week.isNotEmpty()) {
                        HLine()
                        Spacer(Modifier.height(dp(8)))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            Text("آخر ٧ أيام", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                            // الأسبوع: الصفوف اللي مش معروفة (فترة مفتوحة من يوم فات أو غير محسومة) بتتشال من المجموع
                            val weekUnknown = week.count { store.attUnknown(it) }
                            week.groupBy { it.userName }.entries.take(4).forEach { (n, list) ->
                                val m = list.filter { !store.attUnknown(it) }.sumOf { store.attMinutes(it) }
                                Pill("$n ${m / 60} س ${m % 60} د", Pal.ink2, Pal.sand)
                            }
                            if (weekUnknown > 0) Pill("$weekUnknown مش محسوم", Pal.amber, Pal.amberSoft)
                        }
                    }
                }
            }
        }
    }

    if (manual) ManualAttDialog(store, user, onClose = { manual = false }, toast = toast)
}

/** كارت الموظف: حضوره النهاردة بيتسجل لوحده مع الدخول، وده بيوريه حالته ويقدر يعدّل بإيده لو احتاج */
@Composable
private fun AutoAttCard(store: Store, user: User, tick: Long, modifier: Modifier, toast: (String) -> Unit) {
    val open = store.attOpenOf(user.id)
    val mine = store.attOfDay().filter { it.userId == user.id }
    val mins = mine.mapNotNull { store.attMinutesOrNull(it) }.sum()
    val mineUnknown = mine.count { store.attUnknown(it) }
    CardBox(modifier, pad = 16) {
        // قرار: جملة الشرح («الحضور بيتسجل تلقائي…») وجملة «الحركة اليدوية للمدير بس» اتشالوا من الكارت ده
        // عشان زرار الحضور/الانصراف مايتقصش على ٩٠٠×٦٠٠. المعلومة موجودة في عنوان الشاشة،
        // وزرار «تسجيل يدوي» بيظهر للمدير بس.
        Text("حضورك", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
        Spacer(Modifier.height(dp(10)))
        if (open != null) {
            Pill("مسجل حضور من ${open.inTs.substringAfter('T').take(5)}", Pal.tealDeep, Pal.tealSoft)
            Spacer(Modifier.height(dp(12)))
            Text(
                "${mins / 60} ساعة ${mins % 60} دقيقة النهاردة" + (if (mineUnknown > 0) " · وفيه $mineUnknown فترة مش محسومة" else ""),
                color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head
            )
            Spacer(Modifier.height(dp(12)))
            GhostBtn("تسجيل انصراف دلوقتي", { toast(store.attAutoOut(user) ?: "اتسجل انصرافك") }, Modifier.fillMaxWidth(), height = 54)
        } else {
            Pill("مش مسجل حضور", Pal.red, Pal.amberSoft)
            Spacer(Modifier.height(dp(12)))
            Text("${mins / 60} ساعة ${mins % 60} دقيقة النهاردة", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(12)))
            PrimaryBtn("تسجيل حضور دلوقتي", { toast(store.attAutoIn(user) ?: "اتسجل حضورك") }, Modifier.fillMaxWidth(), height = 54)
        }

    }
}

/** نافذة التسجيل بكود الموظف: كود كبير + كيبورد أرقام + تأكيد، وبعدها حركة واحدة واضحة */
@Composable
private fun PunchCard(store: Store, user: User, modifier: Modifier, toast: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<User?>(null) }
    var msg by remember { mutableStateOf("") }
    val fr = remember { androidx.compose.ui.focus.FocusRequester() }

    fun submit() {
        val (u, err) = store.userByCodeChecked(code)
        if (u == null) {
            msg = err.ifBlank { "الكود مش معروف — راجع الكود مع المدير" }
            code = ""
        } else {
            found = u
            msg = ""
            code = ""
        }
    }

    CardBox(modifier, pad = 16) {
        val u = found
        if (u == null) {
            Text("اكتب كودك", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head)
            Text("نفس كود الدخول — النظام بيعرفك لوحدك", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            Spacer(Modifier.height(dp(8)))
            BigField(
                code, { v -> code = v.filter { c -> c.isDigit() }.take(8); msg = "" }, "الكود", Modifier.fillMaxWidth(), 58,
                keyboardNumbers = true, password = true, textSize = 24, focusRequester = fr,
                onEnter = { if (code.isNotBlank()) submit() }
            )
            Spacer(Modifier.height(dp(8)))
            val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "مسح")
            keys.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = dp(6)), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    row.forEach { k ->
                        GhostBtn(k, {
                            when (k) {
                                "⌫" -> code = code.dropLast(1)
                                "مسح" -> code = ""
                                else -> if (code.length < 8) code += k
                            }
                            msg = ""
                        }, Modifier.weight(1f), height = 46)
                    }
                }
            }
            PrimaryBtn("تأكيد الكود", { submit() }, Modifier.fillMaxWidth(), color = Pal.tealBtn, height = 58, enabled = code.isNotBlank())
            if (msg.isNotBlank()) {
                Spacer(Modifier.height(dp(8)))
                Text(msg, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        } else {
            val open = store.attOpenOf(u.id)
            val last = store.db.attendance.lastOrNull { it.userId == u.id }
            Text("أهلاً ${u.name}", color = Pal.ink, fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.height(dp(6)))
            Text(
                if (open != null) "مسجّل حضور النهاردة الساعة ${hhmm(open.inTs)} · عدّى ${minsText(store.attMinutes(open))}"
                else if (last != null && last.outTs.isNotBlank()) "آخر حركة: انصراف ${hhmm(last.outTs)} يوم ${last.date}"
                else "مفيش تسجيل ليك النهاردة",
                color = if (open != null) Pal.tealDeep else Pal.ink2, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body
            )
            Spacer(Modifier.height(dp(18)))
            if (open != null) {
                PrimaryBtn("تسجيل انصراف", {
                    val err = store.attOut(u, user.name)
                    if (err != null) { msg = err; found = null } else { toast("انصراف ${u.name} اتسجل · ${minsText(store.attMinutes(open))}"); found = null }
                }, Modifier.fillMaxWidth(), color = Pal.accent, height = 72)
                Spacer(Modifier.height(dp(8)))
                Text("${minsText(store.attMinutes(open))} شغل من ${hhmm(open.inTs)} لحد دلوقتي", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
            } else {
                PrimaryBtn("تسجيل حضور", {
                    val err = store.attIn(u, user.name)
                    if (err != null) { msg = err; found = null } else { toast("حضور ${u.name} اتسجل"); found = null }
                }, Modifier.fillMaxWidth(), color = Pal.tealBtn, height = 72)
            }
            Spacer(Modifier.height(dp(10)))
            GhostBtn("مش أنا — رجوع", { found = null; msg = "" }, Modifier.fillMaxWidth(), height = 52)
            if (msg.isNotBlank()) {
                Spacer(Modifier.height(dp(8)))
                Text(msg, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
    }
}

@Composable
private fun AttRow(store: Store, a: Attendance, tick: Long) {
    val mins = store.attMinutesOrNull(a)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12)))
            .background(if (a.open) Pal.tealSoft else Pal.sand)
            .border(BorderStroke(dp(1.2f), if (a.open) Pal.teal else Pal.hair), RoundedCornerShape(dp(12)))
            .padding(horizontal = dp(12), vertical = dp(9)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(a.userName, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                if (a.manual) {
                    Spacer(Modifier.width(dp(8)))
                    Pill("يدوي", Pal.amber, Pal.amberSoft)
                }
            }
            Text(
                "حضور ${hhmm(a.inTs)} — " + (if (a.outTs.isNotBlank()) "انصراف ${hhmm(a.outTs)}" else "لسه في الشغل") +
                    (if (a.note.isNotBlank()) " · ${a.note}" else "") +
                    (if (a.manual && a.byName.isNotBlank()) " · سجّله ${a.byName}" else ""),
                color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 2
            )
        }
        Spacer(Modifier.width(dp(10)))
        // «مش معروف» ≠ «صفر»: الصفر معناها ماشتغلش، والحالة دي معناها مفيش انصراف مسجّل ومفيش نبضة قريبة
        Text(
            if (mins == null) "مش معروف" else minsText(mins),
            color = if (mins == null) Pal.amber else if (a.open) Pal.tealDeep else Pal.ink,
            fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head
        )
    }
}

/** تسجيل يدوي للمدير: الموظف + اليوم + الوقتين + السبب (إجباري) */
@Composable
private fun ManualAttDialog(store: Store, user: User, onClose: () -> Unit, toast: (String) -> Unit) {
    val staff = store.db.users
    var picked by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(today()) }
    var inT by remember { mutableStateOf("09:00") }
    var outT by remember { mutableStateOf("17:00") }
    var reason by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }

    WideAlertDialog(
        width = 508,
        maxHeight = 700,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = {
                val u = staff.firstOrNull { it.id == picked }
                if (u == null) { err = "اختار الموظف"; return@TextButton }
                val e = store.attManual(u, date.trim(), inT.trim(), outT.trim(), reason, user.name)
                if (e != null) { err = e } else { toast("تسجيل يدوي لـ ${u.name} اتسجل"); onClose() }
            }) { Text("احفظ التسجيل", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("تسجيل يدوي", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(460)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text("للموظف اللي نسي يبصم أو الجهاز كان مقفول. السبب إجباري وبيتسجل مع الحركة.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                staff.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        row.forEach { u -> Chip(u.name, picked == u.id, { picked = u.id }, Modifier.weight(1f), stretch = true) }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Column(Modifier.weight(1.5f)) {
                        Text("اليوم", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        Spacer(Modifier.height(dp(4)))
                        BigField(fmtDate(date), { date = toIsoDate(it) }, "08-12-2026", Modifier.fillMaxWidth(), 52, keyboardNumbers = true, textSize = 17)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("حضور", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        Spacer(Modifier.height(dp(4)))
                        BigField(inT, { inT = it }, "09:00", Modifier.fillMaxWidth(), 52, keyboardNumbers = true, textSize = 18)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("انصراف", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        Spacer(Modifier.height(dp(4)))
                        BigField(outT, { outT = it }, "17:00", Modifier.fillMaxWidth(), 52, keyboardNumbers = true, textSize = 18)
                    }
                }
                Text("السبب", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                BigField(reason, { reason = it.take(80) }, "مثال: الجهاز كان مقفول وقت الحضور", Modifier.fillMaxWidth(), 56)
                if (err.isNotBlank()) Text(err, color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            }
        }
    )
}

private fun hhmm(ts: String): String = if (ts.contains('T')) ts.substringAfter('T').take(5) else ts
/**
 * مدة الحضور كنص. العربية بتقلب ترتيب الأرقام حوالين الحروف: «0 س 45 د» كانت بتتعرض
 * «س 0 45 د». الحل: أقل من ساعة تتكتب «45 د» من غير جزء الساعات، وفوق ساعة كل رقم
 * متلفوف بعلامة اتجاه (LRM) عشان يفضل مكانه.
 */
private const val LRM = "\u200E"
internal fun minsText(m: Int): String = when {
    m < 0 -> "—"
    m < 60 -> "$m د"
    else -> "$LRM${m / 60}$LRM س $LRM${m % 60}$LRM د"
}
