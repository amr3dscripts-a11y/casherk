package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    val (rows, total) = store.exceptionPage(kind, fromTs, toTs, 0, shown)

    Column(Modifier.fillMaxSize().padding(dp(18), dp(8))) {
        ScreenHeader("الاستثناءات", if (total == 0) "مفيش استثناءات في الفترة دي" else "$total استثناء · الأحدث الأول")
        Spacer(Modifier.height(dp(8)))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
            listOf("today" to "النهارده", "yesterday" to "أمس", "week" to "آخر ٧ أيام", "month" to "الشهر", "all" to "الكل")
                .forEach { (k, n) -> Chip(n, range == k, { range = k; shown = 60 }) }
            Spacer(Modifier.weight(1f))
            if (total > 0) Text("بيظهر " + rows.size + " من " + total, color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
        }
        Spacer(Modifier.height(dp(6)))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
            excKinds.forEach { (k, n) -> Chip(n, kind == k, { kind = k; shown = 60 }) }
        }
        Spacer(Modifier.height(dp(8)))
        CardBox(Modifier.fillMaxWidth().weight(1f)) {
            if (rows.isEmpty()) {
                Text("مفيش استثناءات مسجّلة في الفترة دي.", color = Pal.ink2, fontSize = fs(19), fontFamily = Body)
            } else {
                ScrollCol(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    rows.forEach { e -> ExcRow(e) }
                    if (total > rows.size) {
                        GhostBtn("المزيد (" + (total - rows.size) + ")", { shown += 60 }, Modifier.fillMaxWidth(), height = 52)
                        Spacer(Modifier.height(dp(8)))
                    }
                }
            }
        }
    }
}

@Composable
private fun ExcRow(e: ExceptionLog) {
    CardBox(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // النوع
            Box(
                Modifier.clip(RoundedCornerShape(dp(9))).background(if (e.approvedBy.isBlank()) Pal.redSoft else Pal.tealSoft)
                    .padding(horizontal = dp(10), vertical = dp(5))
            ) { Text(excKindLabel(e.kind), color = if (e.approvedBy.isBlank()) Pal.red else Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body) }
            Spacer(Modifier.width(dp(10)))
            Text(fmtDate(e.ts.take(10)) + " · " + fmtTime(e.ts), color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f))
            // مين طلب، ومين وافق — «بدون موافقة» لما محدش وافق (مش فاضي ومش مبهم)
            Text("طلب: " + e.askedBy.ifBlank { "—" }, color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.width(dp(10)))
            if (e.approvedBy.isBlank()) Text("بدون موافقة", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            else Text("وافق: " + e.approvedBy, color = Pal.tealDeep, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
        }
        Spacer(Modifier.height(dp(4)))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (e.reason.isNotBlank()) Text(e.reason, color = Pal.ink, fontSize = fs(17), fontFamily = Body, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (e.doc.isNotBlank()) Text("مستند: " + e.doc, color = Pal.ink2, fontSize = fs(15), fontFamily = Body, maxLines = 1)
            }
            if (e.before > 0.004 || e.after > 0.004) {
                Text(money(e.before) + " ← " + money(e.after) + " ج.م", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
            }
        }
    }
}
