package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pos.data.*
import java.time.LocalDate

/**
 * المقاسات والألوان — تقرير محل الملابس.
 *
 * شاشة واحدة فيها البلوكين اللي أمر طلبهم مع بعض:
 *   ١) مبيعات كل مقاس ولون في الفترة — من سطور الفواتير الموجودة (مفيش تخزين جديد).
 *   ٢) المتبقي لكل مقاس — من خانات المصفوفة اللي في الأصناف.
 *
 * القواعد: مفيش صور، مفيش تخزين جديد، مفيش توزيع ألوان بالتساوي — الأرقام من اللي اتسجل فعلًا.
 * حساب المبيعات هو نفسه بتاع شاشة المخزون (sizeColorSalesBetween) بس بفترة من/إلى.
 */
@Composable
fun ClothesSizesReport(store: Store, user: User, toast: (String) -> Unit) {
    val now = LocalDate.now()
    var mode by remember { mutableStateOf("month") }
    var cFrom by remember { mutableStateOf(now.minusDays(29)) }
    var cTo by remember { mutableStateOf(now) }
    val (from, to) = when (mode) {
        "today" -> now to now
        "yesterday" -> now.minusDays(1) to now.minusDays(1)
        "week" -> now.minusDays(6) to now
        "month" -> now.withDayOfMonth(1) to now
        "year" -> now.withDayOfYear(1) to now
        else -> (if (cFrom.isAfter(cTo)) cTo else cFrom) to (if (cFrom.isAfter(cTo)) cFrom else cTo)
    }
    // محل على وضع البيع بالكيلو: مفيش مقاسات وألوان، والأصناف اللي ليها مقاسات مابتتحسبش هنا خالص.
    // البيانات نفسها مابتتمسحش — بتفضل مخزّنة وترجع تبان لو المفتاح اتقفل.
    val kiloMode = store.db.settings.looseItems
    // الأصناف اللي ليها مصفوفة مقاسات وألوان بس — هي اللي التقرير بيتكلم عنها
    val matrixItems = if (kiloMode) emptyList() else store.db.items.filter { !it.archived && it.matrix }
    val groups = matrixItems.map { it.group.trim() }.filter { it.isNotBlank() }.distinct()
    var picked by remember { mutableStateOf("") }
    val sel = if (picked in groups) picked else (groups.firstOrNull() ?: "")
    val inGroup = matrixItems.filter { it.group.trim() == sel }
    val sizes = inGroup.flatMap { i -> i.variants.map { it.size } }.filter { it.isNotBlank() }.distinct()
    val colors = inGroup.flatMap { i -> i.variants.map { it.color.ifBlank { "بدون" } } }.distinct()

    val sold = store.sizeColorSalesBetween(sel, from.toString(), to.toString())
    fun soldCell(sz: String, cl: String) = sold[sz + "|" + cl] ?: 0
    fun leftCell(sz: String, cl: String) = inGroup.sumOf { i ->
        i.variants.filter { it.size == sz && it.color.ifBlank { "بدون" } == cl }.sumOf { it.qty }
    }
    val soldBySize = sizes.associateWith { sz -> colors.sumOf { c -> soldCell(sz, c) } }
    val soldByColor = colors.associateWith { c -> sizes.sumOf { sz -> soldCell(sz, c) } }
    val soldTotal = soldBySize.values.sum()
    val leftBySize = sizes.associateWith { sz -> colors.sumOf { c -> leftCell(sz, c) } }
    val leftByColor = colors.associateWith { c -> sizes.sumOf { sz -> leftCell(sz, c) } }
    val leftTotal = leftBySize.values.sum()

    Column(Modifier.fillMaxSize().padding(dp(18), dp(8))) {
        ScreenHeader("المقاسات والألوان", "")
        // الفترة والقسم في سطر واحد — المساحة الرأسية بتاعة الصفوف أهم
        // الفترة والقسم في سطر واحد — المساحة الرأسية للصفوف أهم
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
            listOf("today" to "النهارده", "yesterday" to "أمس", "week" to "الأسبوع", "month" to "الشهر", "year" to "السنة", "custom" to "من - إلى")
                .forEach { (k, n) -> Chip(n, mode == k, { mode = k }) }
            if (mode == "custom") {
                DateBox("من", cFrom) { cFrom = it }
                DateBox("إلى", cTo) { cTo = it }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                groups.forEach { g -> Chip(g, sel == g, { picked = g }) }
            }
        }
        Spacer(Modifier.height(dp(4)))
        if (groups.isEmpty()) {
            CardBox(Modifier.fillMaxWidth()) {
                if (kiloMode) {
                    Text("المحل على وضع البيع بالكيلو — مفيش مقاسات وألوان.", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    Text("الرصيد بيتحسب بالوزن. الأصناف اللي ليها مقاسات محفوظة زي ما هي، وترجع تبان هنا لو «البيع بالكيلو» اتقفل من الإعدادات.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                } else {
                    Text("مفيش أصناف بمقاسات وألوان في المحل لسه.", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    Text("افتح المخزون ← صنف ← «المقاسات» واعمل مصفوفة المقاسات والألوان، والتقرير هيبان هنا.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                }
            }
            return@Column
        }
        ScrollCol(Modifier.fillMaxSize()) {
            SizeGridCard(
                title = "مبيعات المقاسات والألوان في الفترة",
                note = if (soldTotal == 0) "مفيش مبيعات بالمقاسات في الفترة دي." else "$soldTotal قطعة اتباعت في الفترة",
                sizes = sizes, colors = colors,
                cell = { sz, cl -> soldCell(sz, cl) },
                bySize = soldBySize, byColor = soldByColor, total = soldTotal, tint = Pal.tealDeep
            )
            Spacer(Modifier.height(dp(12)))
            SizeGridCard(
                title = "المتبقي لكل مقاس",
                note = "$leftTotal قطعة في المخزن دلوقتي — الرقم ده حالة المخزن، مش مربوط بالفترة",
                sizes = sizes, colors = colors,
                cell = { sz, cl -> leftCell(sz, cl) },
                bySize = leftBySize, byColor = leftByColor, total = leftTotal, tint = Pal.ink
            )
        }
    }
}

@Composable
private fun RowScope.MCell(text: String, weight: Float, bold: Boolean = false, tint: Color = Pal.ink, bg: Color = Color.Transparent) {
    Box(
        Modifier.weight(weight)
            .padding(vertical = dp(2))
            .clip(RoundedCornerShape(dp(8)))
            .background(bg)
            .padding(vertical = dp(5), horizontal = dp(6)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, color = tint, fontSize = fs(if (bold) 19 else 18),
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            fontFamily = if (bold) Head else Body, maxLines = 1
        )
    }
}

@Composable
private fun SizeGridCard(
    title: String,
    note: String,
    sizes: List<String>,
    colors: List<String>,
    cell: (String, String) -> Int,
    bySize: Map<String, Int>,
    byColor: Map<String, Int>,
    total: Int,
    tint: Color
) {
    CardBox(Modifier.fillMaxWidth(), pad = 12) {
        Text(title, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
        Text(note, color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        Spacer(Modifier.height(dp(4)))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MCell("المقاس", 1.2f, bold = true, tint = Pal.ink2)
            colors.forEach { c -> MCell(c, 1f, bold = true, tint = Pal.ink2) }
            MCell("الإجمالي", 1f, bold = true, tint = Pal.ink2)
        }
        HLine()
        sizes.forEach { sz ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                MCell(sz, 1.2f, bold = true)
                colors.forEach { c ->
                    val v = cell(sz, c)
                    MCell(v.toString(), 1f, bold = v > 0, tint = if (v > 0) tint else Pal.ink2)
                }
                MCell((bySize[sz] ?: 0).toString(), 1f, bold = true, tint = tint)
            }
            HLine()
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MCell("الإجمالي", 1.2f, bold = true, tint = tint, bg = Pal.tealSoft)
            colors.forEach { c -> MCell((byColor[c] ?: 0).toString(), 1f, bold = true, tint = tint, bg = Pal.tealSoft) }
            MCell(total.toString(), 1f, bold = true, tint = tint, bg = Pal.tealSoft)
        }
    }
}
