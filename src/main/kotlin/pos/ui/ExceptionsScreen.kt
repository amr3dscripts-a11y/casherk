package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pos.data.*
import java.time.LocalDate

/** أنواع الاستثناءات — الاسم اللي بيتعرض في الفلتر والصف */
internal val excKinds = listOf(
    "" to "الكل",
    "discount" to "خصم",
    "stock" to "مخزون",
    "return" to "مرتجع",
    "draft_takeover" to "استكمال مسودة",
    "shift_diff" to "فرق وردية",
    "other" to "تاني"
)

internal fun excKindLabel(kind: String): String = excKinds.firstOrNull { it.first == kind }?.second ?: kind

/**
 * سجل الاستثناءات: الأحدث الأول، بفلتر نوع وتاريخ، وبيفتح صفحة صفحة
 * عشان السجل بيكبر صف لكل استثناء ومايتحمّلش كله في الذاكرة مع كل فتح.
 */
@Composable
fun ExceptionsScreen(store: Store, user: User, toast: (String) -> Unit) {
    val now = LocalDate.now()
    var kind by remember { mutableStateOf("") }
    var range by remember { mutableStateOf("week") }
    var shown by remember { mutableStateOf(60) }
    val (fromIso, toIso) = when (range) {
        "today" -> now.toString() to now.toString()
        "yesterday" -> now.minusDays(1).toString() to now.minusDays(1).toString()
        "week" -> now.minusDays(6).toString() to now.toString()
        "month" -> now.withDayOfMonth(1).toString() to now.toString()
        else -> "" to ""
    }
    val fromTs = if (fromIso.isBlank()) "" else fromIso + "T00:00"
    val toTs = if (toIso.isBlank()) "" else toIso + "T23:59:59"
    // الصفحة الأولى بس بتتحسب؛ «المزيد» بيوسّعها — السجل الكامل مابيتجابش للشاشة مرة واحدة
    val (rows, total) = store.exceptionPage(kind, fromTs, toTs, 0, shown, includeShiftDiff = user.maySeeManagerFigures)

    var pick by remember { mutableStateOf("") }   // أنهي فلتر مفتوح: date / kind
    val dateName = listOf("today" to "النهارده", "yesterday" to "أمس", "week" to "آخر ٧ أيام", "month" to "الشهر", "all" to "الكل").firstOrNull { it.first == range }?.second ?: "الكل"

    // قايمة منسدلة بسيطة: الفلتر كله في سطر واحد، فالقايمة بتاخد الشاشة كلها
    if (pick.isNotEmpty()) {
        val opts = if (pick == "date") listOf("today" to "النهارده", "yesterday" to "أمس", "week" to "آخر ٧ أيام", "month" to "الشهر", "all" to "الكل") else excKinds.filter { user.maySeeManagerFigures || it.first != "shift_diff" }
        WideAlertDialog(
            onDismissRequest = { pick = "" },
            containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = { TextButton(tip = "إلغاء", onClick = { pick = "" }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
            title = { Text(if (pick == "date") "الفترة" else "نوع الاستثناء", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                ScrollCol(Modifier.width(dp(420)).heightIn(max = dp(360)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    opts.forEach { (k, n) ->
                        val on = if (pick == "date") range == k else kind == k
                        CardBox(Modifier.fillMaxWidth().clickable { if (pick == "date") range = k else kind = k; shown = 60; pick = "" }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(n, color = if (on) Pal.tealDeep else Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                                if (on) Text("✓", color = Pal.tealDeep, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                            }
                        }
                    }
                }
            }
        )
    }

    Column(Modifier.fillMaxSize().padding(dp(18), 0.dp)) {
        ScreenHeader("الاستثناءات", "") {
            Text(
                if (total == 0) "مفيش استثناءات في الفترة دي"
                else "$total استثناء · الأحدث الأول · بيظهر " + rows.size,
                color = Pal.ink2, fontSize = fs(16), fontFamily = Body
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
            DropChip("الفترة: " + dateName) { pick = "date" }
            DropChip("النوع: " + excKindLabel(kind)) { pick = "kind" }
            Spacer(Modifier.weight(1f))
            if (total > rows.size) GhostBtn("المزيد (" + (total - rows.size) + ")", { shown += 60 }, Modifier.width(dp(170)), height = 44)
        }
        Spacer(Modifier.height(dp(6)))
        CardBox(Modifier.fillMaxWidth().weight(1f)) {
            if (rows.isEmpty()) {
                Text("مفيش استثناءات مسجّلة في الفترة دي.", color = Pal.ink2, fontSize = fs(19), fontFamily = Body)
            } else {
                ScrollCol(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(dp(6))) {
                    rows.forEach { e -> ExcRow(e) }
                }
            }
        }
    }
}

/** زر فلتر بشكل قايمة منسدلة — أضيق وأقصر من صف شيب */
@Composable
private fun DropChip(text: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(dp(10))).background(Pal.white)
            .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.fieldLine), RoundedCornerShape(dp(10)))
            .clickable { onClick() }.padding(horizontal = dp(12), vertical = dp(9))
    ) { Text(text + " ▾", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body) }
}

@Composable
private fun ExcRow(e: ExceptionLog) {
    // سطر واحد لكل استثناء: النوع، الوقت، مين طلب ومين وافق، السبب، والقيمة قبل/بعد
    CardBox(Modifier.fillMaxWidth(), pad = 6) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.clip(RoundedCornerShape(dp(8))).background(if (e.approvedBy.isBlank()) Pal.redSoft else Pal.tealSoft)
                    .padding(horizontal = dp(8), vertical = dp(3))
            ) { Text(excKindLabel(e.kind), color = if (e.approvedBy.isBlank()) Pal.red else Pal.tealDeep, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body) }
            Spacer(Modifier.width(dp(8)))
            Text(fmtDate(e.ts.take(10)) + " " + fmtTime(e.ts), color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            Spacer(Modifier.width(dp(10)))
            Text(e.reason.ifBlank { "—" } + if (e.doc.isNotBlank()) " · " + e.doc else "", color = Pal.ink, fontSize = fs(15), fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(dp(10)))
            if (e.before > 0.004 || e.after > 0.004) {
                // خصم: مبلغ الخصم نفسه جنب الإجمالي قبل/بعد — «2.00» لوحدها كانت بتتقري غلط إنها الإجمالي الجديد
                val amtTxt = if (e.amount > 0.004) "خصم " + money(e.amount) + " · " else ""
                Text(amtTxt + money(e.before) + " ← " + money(e.after), color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.width(dp(10)))
            }
            Text("طلب: " + e.askedBy.ifBlank { "—" }, color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.width(dp(8)))
            if (e.approvedBy.isBlank()) Text("بدون موافقة", color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
            else Text("وافق: " + e.approvedBy, color = Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
        }
    }
}
