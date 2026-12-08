package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import pos.data.*

/**
 * شاشة البيع في السوبر ماركت: الباركود والوزن هما المدخل، مش شبكة الأصناف.
 * الترتيب: خانة الباركود (أكبر حاجة وواخدة التركيز) ← شرايط الأقسام ← الأصناف.
 * الأصناف اللي بالكيلو (من غير باركود) ليها شريط «بالوزن» على طول، والصنف بيتحط بالوزن أو بالمبلغ.
 */

/** باركود مرسوم: الشكل اللي العين بتعرفه قبل ما تقرا */
@Composable
fun BarcodeGlyph(color: Color = Pal.ink2, size: Int = 34) {
    Canvas(Modifier.size(dp(size))) {
        val w = this.size.width
        val h = this.size.height
        val bars = listOf(2f, 1f, 3f, 1f, 2f, 3f, 1f, 1f, 3f, 2f, 1f, 2f)
        val gap = 0.7f
        val total = bars.sum() + bars.size * gap
        val k = w / total
        var x = 0f
        bars.forEach { b ->
            drawRect(color, topLeft = androidx.compose.ui.geometry.Offset(x, 0f), size = androidx.compose.ui.geometry.Size(b * k, h))
            x += (b + gap) * k
        }
    }
}

@Composable
fun SuperPanel(
    store: Store,
    catalog: List<Item>,
    query: String,
    onQuery: (String) -> Unit,
    onEnter: () -> Unit,
    add: (Item, Int) -> Boolean,
    focus: FocusRequester,
    modifier: Modifier = Modifier
) {
    var tab by remember { mutableStateOf("") }
    val results = remember(query, catalog) { searchItems(catalog, query, 10) }
    val loose = remember(catalog) { catalog.filter { it.loose }.sortedBy { it.name } }
    val groupsShown = remember(catalog) { store.allGroups.filter { g -> catalog.any { it.group == g } } }

    Column(modifier.fillMaxSize()) {
        // ١) الباركود: أكبر حاجة على الشاشة، وواخد التركيز على طول عشان السكانر يكتب فيه لوحده
        BigField(
            query, onQuery, "اقرا الباركود أو اكتب الاسم أو رقم الميزان", Modifier.fillMaxWidth(),
            height = 104, onEnter = onEnter, focusRequester = focus, textSize = 26,
            leading = { BarcodeGlyph(Pal.accent, 42) }
        )
        Spacer(Modifier.height(dp(12)))

        if (catalog.isEmpty()) {
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("لسه مفيش أصناف", color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(6)))
                Text("روح على المخزون واضغط «+ صنف جديد» وابدأ سجّل أصنافك.", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
            }
            return@Column
        }

        if (query.isNotBlank()) {
            Text("نتايج البحث", color = Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
            Spacer(Modifier.height(dp(10)))
            if (results.isEmpty()) {
                Text("مفيش صنف بالاسم ده. تقدر تضيفه من شاشة المخزون.", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
            } else {
                LazyCol(Modifier.weight(1f).fillMaxWidth()) {
                    items(results, key = { it.id }) { item -> ResultRow(item) { u -> add(item, u) } }
                }
            }
            return@Column
        }

        // ٢) الشرايط: الوزن الأول (اللي مالهوش باركود)، وبعدين الأقسام
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(dp(8))) {
            if (loose.isNotEmpty()) Chip("بالوزن", tab == "__loose", { tab = if (tab == "__loose") "" else "__loose" })
            Chip("الأكثر مبيعًا", tab == "", { tab = "" })
            groupsShown.forEach { g -> Chip(g, tab == g, { tab = g }) }
        }
        Spacer(Modifier.height(dp(12)))

        val grid: List<Item> = when {
            tab == "__loose" -> loose
            tab.isEmpty() -> (loose.sortedByDescending { it.soldCount }.take(3) + catalog.sortedByDescending { it.soldCount }).distinctBy { it.id }.take(12)
            else -> catalog.filter { it.group == tab }.sortedBy { it.name }
        }
        LazyCol(Modifier.weight(1f).fillMaxWidth()) {
            item {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                    grid.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                            row.forEach { item -> SuperTile(item, Modifier.weight(1f)) { u -> add(item, u) } }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuperTile(item: Item, modifier: Modifier = Modifier, onClick: (Int) -> Unit) {
    Column(
        modifier
            .height(dp(112))
            .clip(RoundedCornerShape(dp(14)))
            .background(Pal.white)
            .border(BorderStroke(dp(1.5f), Pal.hair), RoundedCornerShape(dp(14)))
            .clickable(enabled = !item.hasPack) { onClick(1) }
            .padding(horizontal = dp(12), vertical = dp(10)),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(item.name, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 2)
        if (item.hasPack) PackBtns(item, onClick)
        else Row(verticalAlignment = Alignment.Bottom) {
            Text(money(item.salePrice), color = Pal.tealDeep, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.width(dp(4)))
            Text(if (item.loose) "ج.م / ${item.unitWord}" else "ج.م", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
        }
    }
}

/**
 * الوزن أو المبلغ: خانة واحدة بتقبل الاتنين. تكتب الوزن يطلع المبلغ، وتكتب المبلغ يطلع الوزن.
 * اللي في السوبر ماركت بيمسك الخضار ويقوله «بـ ١٠ جنيه»، واللي بيوزن بيقول «كيلو ونص».
 */
@Composable
fun LooseWeightDialog(item: Item, have: Int, onAdd: (Int) -> Unit, onDismiss: () -> Unit, toast: (String) -> Unit) {
    var weight by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    val price = item.salePrice
    val quick = if (item.scale == 100) listOf("1", "2", "3", "5") else listOf("0.25", "0.5", "1", "2")
    // وزن التارة (العلبة الفارغة): بيتخصم من الوزن اللي على الميزان — حلويات وباتيسري
    val tareMilli = if (item.tareG > 0 && item.scale == 1000) Math.round(item.tareG).toInt() else 0
    fun milliOf(w: String): Int = parseQ(w, item.scale) ?: 0
    fun setWeight(w: String) {
        weight = w
        val m = milliOf(w)
        amount = if (m > 0 && price > 0) money(price * m / item.scale) else ""
    }
    fun setAmount(a: String) {
        amount = a
        val v = a.replace(",", "").toDoubleOrNull() ?: 0.0
        // المبلغ بيحسب صافي الوزن، فالوزن المعروض بيرجّعله وزن التارة
        val netM = if (v > 0 && price > 0) Math.round(v / price * item.scale).toInt() else 0
        weight = if (netM > 0) fmtQ(netM + tareMilli, item.scale) else ""
    }
    val milli = milliOf(weight)
    // الصافي بعد خصم التارة هو اللي بيتحاسب عليه
    val netMilli = (milli - tareMilli).coerceAtLeast(0)
    val total = if (netMilli > 0) price * netMilli / item.scale else 0.0

    WideAlertDialog(width = 628, 
        onDismissRequest = onDismiss, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "إضافة للفاتورة", onClick = {
                if (netMilli <= 0) { toast("اكتب الوزن أو المبلغ"); return@TextButton }
                onAdd(netMilli)
            }) { Text("إضافة للفاتورة", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onDismiss) { Text("إلغاء", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text(item.name, fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(580))) {
                Text("${money(price)} ج.م لكل ${item.unitWord} · المتاح ${item.stockText(have)}", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(12)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                    Column(Modifier.weight(1f)) {
                        Text("الوزن (${item.unitWord})", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Spacer(Modifier.height(dp(4)))
                        BigField(weight, { t -> setWeight(t.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(8)) }, "مثلًا 1.5",
                            Modifier.fillMaxWidth(), height = 68, keyboardNumbers = true, textSize = 26)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("المبلغ (ج.م)", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Spacer(Modifier.height(dp(4)))
                        BigField(amount, { t -> setAmount(t.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(8)) }, "مثلًا 10",
                            Modifier.fillMaxWidth(), height = 68, keyboardNumbers = true, textSize = 26)
                    }
                }
                Spacer(Modifier.height(dp(12)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    quick.forEach { w ->
                        GhostBtn("$w ${item.unitWord}", { setWeight(w) }, Modifier.weight(1f), height = 50)
                    }
                }
                if (tareMilli > 0 && milli > 0) {
                    Spacer(Modifier.height(dp(8)))
                    Text("بيتخصم وزن التارة " + fmtQty(tareMilli, item.scale, item.unitWord) + " — الصافي " + fmtQty(netMilli, item.scale, item.unitWord),
                        color = Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                if (netMilli > 0) {
                    Spacer(Modifier.height(dp(12)))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(fmtQty(netMilli, item.scale, item.unitWord), color = Pal.ink2, fontSize = fs(19), fontFamily = Body)
                        Spacer(Modifier.weight(1f))
                        Text("${money(total)} ج.م", color = Pal.ink, fontSize = fs(28), fontWeight = FontWeight.Bold, fontFamily = Head)
                    }
                }
            }
        }
    )
}
