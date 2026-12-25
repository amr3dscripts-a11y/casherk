package pos.ui

import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pos.data.*

/**
 * سطر المخزون اللي تحت العنوان: **اللي بيتعرض لازم يقعد في المساحة**، والباقي بيتفتح بالدوس.
 * العيب اللي الدالة دي بتمنعه: على ٩٠٠×٦٠٠ كانت الجملة أطول من المساحة فاتقطعت في نصها
 * («6 بلا · نشاط تاني مش ظ...»). فاللي يظهر على الضيقة: العدد + القيمة بس،
 * واللي يفتح بالدوس: «بلا نشاط» + عدد الأصناف اللي من نشاط تاني (والفرق في المخزن في الواسعة).
 * ليه «بلا نشاط» طلعت من السطر: طولها ~18 حرف في عمود عرضه ~350 بكسل، وكانت هي اللي
 * بتقصّ الرقم نفسه («6 بلا ن…»). العلامة نفسها على كل صنف في الجدول، فمفيش معلومة ضاعت.
 */
internal fun stockHeaderTexts(
    count: Int, value: String, warehouse: String, blankType: Int, otherType: Int, narrow: Boolean
): Pair<String, String> {
    val blank = if (blankType > 0) " · $blankType بلا نشاط" else ""
    val other = if (otherType > 0) " · $otherType نشاط تاني مش ظاهرين" else ""
    val head = if (narrow) "$count صنف · $value ج.م" else "$count صنف · قيمة المحل بالتكلفة $value ج.م"
    val wh = if (!narrow && warehouse.isNotBlank()) " · المخزن $warehouse ج.م" else ""
    val shown = if (narrow) head else head + wh + blank
    return shown to (shown + (if (narrow) blank else "") + other)
}

/** بنود الترتيب في شاشة المخزون — الاسم اللي بيظهر للمستخدم ومفتاحه. */
private val stockSortFields = listOf(
    "name" to "اسم الصنف",
    "code" to "الكود",
    "wh" to "المخزن",
    "shop" to "المعروض في المحل",
    "sale" to "سعر البيع",
    "buy" to "سعر الشراء",
    "date" to "تاريخ الشراء",
)

/** اسم قصير للزر — «المعروض في المحل» بتلف على سطرين في الزر */
private val stockSortShort = mapOf(
    "name" to "الاسم", "code" to "الكود", "wh" to "المخزن",
    "shop" to "المحل", "sale" to "البيع", "buy" to "الشراء", "date" to "التاريخ",
)

private val stockArCollator: java.text.Collator = java.text.Collator.getInstance(java.util.Locale("ar"))

private fun stockSortLabel(key: String, desc: Boolean): String {
    val n = stockSortShort[key] ?: return "ترتيب بحسب"
    return "ترتيب: $n " + if (desc) "↓" else "↑"
}

/** مقارنة بند واحد. الفاضي في التاريخ بيروح الآخر في التصاعدي عشان مايبقاش فوق الجديد. */
private fun stockSortCmp(a: Item, b: Item, key: String): Int = when (key) {
    "name" -> stockArCollator.compare(a.name, b.name)
    "code" -> a.code.compareTo(b.code, ignoreCase = true)
    // الكمية المخزّنة بالجرام للأصناف بالوزن، فبنقارن باللي بيظهر على الشاشة (÷ scale)
    // عشان ٢٠ كيلو تيجي فوق ٧٩ قطعة زي ما القايمة بتبان، مش العكس.
    "wh" -> (a.wqty.toDouble() / a.scale.coerceAtLeast(1)).compareTo(b.wqty.toDouble() / b.scale.coerceAtLeast(1))
    "shop" -> (a.qty.toDouble() / a.scale.coerceAtLeast(1)).compareTo(b.qty.toDouble() / b.scale.coerceAtLeast(1))
    "sale" -> a.salePrice.compareTo(b.salePrice)
    "buy" -> a.buyPrice.compareTo(b.buyPrice)
    "date" -> a.buyDate.ifBlank { "9999-99-99" }.compareTo(b.buyDate.ifBlank { "9999-99-99" })
    else -> 0
}

@Composable
private fun StockSortDialog(current: String, desc: Boolean, store: Store, onClose: () -> Unit) {
    val pick = { key: String, d: Boolean -> store.updateSettings { st -> st.copy(stockSort = key, stockSortDesc = d) }; onClose() }
    WideAlertDialog(
        onDismissRequest = onClose, width = 660,
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                GhostBtn("إلغاء الترتيب", { pick("", false) }, Modifier.width(dp(190)), height = 46)
                TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) }
            }
        },
        title = { Text("ترتيب الأصناف", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column {
                Text("اختار البند والاتجاه. الترتيب بيشتغل على كل أصناف النشاط مش الظاهر على الشاشة بس، وبيتحفظ ويفتح عليه تاني مرة.",
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(10)))
                stockSortFields.forEach { (key, label) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = dp(4)), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                        if (current == key && !desc) PrimaryBtn("تصاعدي", { pick(key, false) }, Modifier.width(dp(120)), height = 44)
                        else GhostBtn("تصاعدي", { pick(key, false) }, Modifier.width(dp(120)), height = 44)
                        Spacer(Modifier.width(dp(8)))
                        if (current == key && desc) PrimaryBtn("تنازلي", { pick(key, true) }, Modifier.width(dp(120)), height = 44)
                        else GhostBtn("تنازلي", { pick(key, true) }, Modifier.width(dp(120)), height = 44)
                    }
                }
            }
        }
    )
}

/** فاصل رأسي بين خانات صف المخزون — الصف بقى جدول بخانات (طلب عمرو في الفويس). */
@Composable
private fun ColSep() { Box(Modifier.width(dp(1)).height(dp(38)).background(Pal.hair)) }

@Composable
fun StockScreen(store: Store, user: User?, toast: (String) -> Unit) {
    val hasVan = store.db.items.any { it.vqty > 0 }
    // زراير المقاسات والألوان بتظهر للنشاط اللي بيلبس/بيقاس بس (من مخطط النشاط)
    // وفي وضع البيع بالكيلو بتتقفل من الواجهة بس — الأصناف ومصفوفاتها بتفضل مخزّنة زي ما هي،
    // ولو المحل رجّع المفتاح بترجع تبان. مفيش أي ترحيل ولا مسح.
    val sizesRowAllowed = BusinessTypes.hasField(store.db.settings, "sizes") && !store.db.settings.looseItems
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Item?>(null) }
    var creating by remember { mutableStateOf(false) }
    var bulkAdd by remember { mutableStateOf(false) }
    var quickAdd by remember { mutableStateOf<Item?>(null) }
    var moving by remember { mutableStateOf<Item?>(null) }
    var receiving by remember { mutableStateOf(false) }
    var sortOpen by remember { mutableStateOf(false) }
    var matrixFor by remember { mutableStateOf<Item?>(null) }
    var rollsFor by remember { mutableStateOf<Item?>(null) }
    var goldFor by remember { mutableStateOf<Item?>(null) }
    var specsFor by remember { mutableStateOf<Item?>(null) }
    var scrapBuy by remember { mutableStateOf(false) }
    var sizesFor by remember { mutableStateOf<Item?>(null) }   // مقاسات المشروب (مطاعم وكافيهات)
    var stationFor by remember { mutableStateOf<Item?>(null) } // محطة الصنف: مطبخ / بار (شاشة المطبخ)
    var draftApprove by remember { mutableStateOf<NewItemDraft?>(null) }
    var expiryOpen by remember { mutableStateOf(false) }
    var gramOpen by remember { mutableStateOf(false) }
    var gwKarat by remember { mutableStateOf("21") }
    var gwWeight by remember { mutableStateOf("") }
    var gwReason by remember { mutableStateOf("") }

    // قرار الوالد: شاشة المخزون والبحث بتعرض أصناف **النشاط الحالي** بس. الصنف اللي نوعه فاضي
    // مايختفيش (بيتعرض وعليه «بلا نشاط»)، والفلتر عرض بس — مفيش أي كتابة على بيانات الأصناف.
    val all = store.itemsForCurrentType()
    val blankType = store.blankTypeCount()
    val otherType = store.itemsOfOtherTypes()
    val shown = if (query.isBlank()) all else run {
        val q = query.trim()
        val base = searchItems(all, q, 200)
        // بحث بالمقاس: بيدور في مفاتيح الخصائص وقيمها (المقطع، الأمبير، القطر...)
        val bySpec = all.filter { i -> i.specs.values.any { it.contains(q, true) } || i.specs.keys.any { it.contains(q, true) } }
        (base + bySpec).distinctBy { it.id }
    }
    // الترتيب بيتطبق على النتيجة بعد فلتر البحث، فالفلتر مايتكسرش والترتيب على كل الأصناف
    val sortKey = store.db.settings.stockSort
    val sortDesc = store.db.settings.stockSortDesc
    val shownSorted = if (sortKey.isBlank()) shown else shown.sortedWith { a, b ->
        val c = stockSortCmp(a, b, sortKey); if (sortDesc) -c else c
    }
    val lowCount = all.count { it.low }
    // قيمة مخزون المحل بتكلفة الطبقات الفعلية (FIFO)، واللي مش متغطي بطبقات بسعر الشراء الحالي
    val stockValue = all.sumOf { i ->
        val ls = store.db.layers.filter { it.itemId == i.id && it.place == "shop" }
        val covered = ls.sumOf { it.qtyLeft }
        (ls.sumOf { it.qtyLeft * it.cost } + (i.qty - covered).coerceAtLeast(0) * i.buyPrice) / i.scale
    }
    val whValue = all.sumOf { i ->
        val ls = store.db.layers.filter { it.itemId == i.id && it.place == "wh" }
        val covered = ls.sumOf { it.qtyLeft }
        (ls.sumOf { it.qtyLeft * it.cost } + (i.wqty - covered).coerceAtLeast(0) * i.buyPrice) / i.scale
    }
    val belowCost = all.count { it.belowCost }

    if (receiving) ReceiveGoodsDialog(store, user, onClose = { receiving = false }, toast = toast)
    // تقرير الصلاحيات: المنتهي الأول، وبعده اللي فاضل له ٦٠ يوم — بالكمية المتبقية وفاضل كام يوم
    val expRows = store.expiryRows(60)
    val expGone = expRows.count { it.daysLeft < 0 }
    if (expiryOpen) WideAlertDialog(
        width = 820, maxHeight = 640,
        onDismissRequest = { expiryOpen = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { PrimaryBtn("تمام", { expiryOpen = false }, Modifier.width(dp(140)), height = 50) },
        title = { Text("تقرير الصلاحيات" + (if (expGone > 0) " — $expGone منتهي" else ""), fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                if (expRows.isEmpty()) Text("مفيش دفعات مسجل لها صلاحية. الصلاحية بتتكتب وقت استلام البضاعة.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                else {
                    Text("مرتب بالأقرب: اللي فاتت صلاحيته الأول، وبعده اللي فاضل له ٦٠ يوم أو أقل. البيع بيخصم من الأقرب صلاحية الأول (FEFO).", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    Spacer(Modifier.height(dp(8)))
                    expRows.take(80).forEach { r ->
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(4)), verticalAlignment = Alignment.CenterVertically) {
                            Text(r.name, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(240)), maxLines = 1)
                            Text(pos.data.fmtQ(r.qtyLeft, r.scale) + " " + r.unitWord, color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.width(dp(140)))
                            Text(r.expiry, color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.width(dp(130)))
                            Text(
                                if (r.daysLeft < 0) "فاتت صلاحيته من ${-r.daysLeft} يوم" else "فاضل ${r.daysLeft} يوم",
                                color = if (r.daysLeft < 0) Pal.red else if (r.daysLeft <= 14) Pal.amber else Pal.tealDeep,
                                fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (expRows.size > 80) { Spacer(Modifier.height(dp(6))); Text("و" + (expRows.size - 80) + " كمان", color = Pal.ink2, fontSize = fs(15), fontFamily = Body) }
                }
            }
        }
    )
    // رصيد الجرامات لكل عيار مقابل الجرد + تسجيل هالك الجرامات
    val gramRows = store.goldGramBalance()
    if (gramOpen) WideAlertDialog(
        width = 900, maxHeight = 660,
        onDismissRequest = { gramOpen = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { PrimaryBtn("تمام", { gramOpen = false }, Modifier.width(dp(140)), height = 50) },
        title = { Text("رصيد الجرامات بالعيار", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                if (gramRows.isEmpty()) Text("مفيش قطع ذهب مسجل لها عيار ووزن. افتح القطعة واكتب عيارها ووزنها الأول.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                else {
                    Text("وزن القطع اللي في المحل من النظام، والكسر اللي في المحل، وهالك الجرامات المسجل، واللي اتعده في الجرد الشغال (لو فيه جرد فاتح) والفرق. الجرامات = وزن القطعة × الكمية.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    Spacer(Modifier.height(dp(8)))
                    Row(Modifier.fillMaxWidth().padding(vertical = dp(4))) {
                        listOf("عيار" to 90, "في المحل (جم)" to 150, "كسر المحل" to 140, "هالك مسجل" to 140, "المعدود في الجرد" to 170, "الفرق" to 130).forEach { (t, w) ->
                            Text(t, color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(w)))
                        }
                    }
                    gramRows.forEach { r ->
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(5)), verticalAlignment = Alignment.CenterVertically) {
                            Text("عيار " + r.karat, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(90)))
                            Text(String.format(java.util.Locale.ROOT, "%.3f", r.stockG), color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(150)))
                            Text(if (r.scrapG > 0) String.format(java.util.Locale.ROOT, "%.3f", r.scrapG) else "—", color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.width(dp(140)))
                            Text(if (r.wasteG > 0) String.format(java.util.Locale.ROOT, "%.3f", r.wasteG) else "—", color = if (r.wasteG > 0) Pal.amber else Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.width(dp(140)))
                            Text(if (r.counted) String.format(java.util.Locale.ROOT, "%.3f", r.countedG) else "مفيش جرد فاتح", color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.width(dp(170)))
                            Text(if (!r.counted) "—" else if (r.diffG == 0.0) "مطابق" else (if (r.diffG < 0) "ناقص %.3f".format(-r.diffG) else "زيادة %.3f".format(r.diffG)),
                                color = if (!r.counted) Pal.ink2 else if (r.diffG == 0.0) Pal.tealDeep else Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(130)))
                        }
                    }
                }
                Spacer(Modifier.height(dp(12)))
                Text("تسجيل هالك جرامات", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(6)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    listOf(24, 22, 21, 18, 14, 12, 10, 9).forEach { kk -> Chip("عيار " + kk, gwKarat == kk.toString(), { gwKarat = kk.toString() }) }
                }
                Spacer(Modifier.height(dp(8)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(gwWeight, { v -> gwWeight = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "الوزن (جرام)", Modifier.width(dp(200)), height = 54, keyboardNumbers = true)
                    BigField(gwReason, { gwReason = it }, "سبب الهالك (إلزامي)", Modifier.weight(1f), height = 54)
                    PrimaryBtn("سجّل الهالك", {
                        val w = gwWeight.toDoubleOrNull() ?: 0.0
                        val err = store.recordGoldWaste(gwKarat.toIntOrNull() ?: 0, w, gwReason, user)
                        if (err != null) toast(err) else { toast("اتسجل هالك " + String.format(java.util.Locale.ROOT, "%.3f", w) + " جرام عيار " + gwKarat); gwWeight = ""; gwReason = "" }
                    }, Modifier.width(dp(190)), height = 54)
                }
                Spacer(Modifier.height(dp(10)))
                val gwList = store.goldWastes().take(12)
                if (gwList.isNotEmpty()) {
                    Text("آخر الهالك المسجل", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
                    gwList.forEach { w ->
                        Row(Modifier.fillMaxWidth().padding(vertical = dp(3))) {
                            Text("عيار " + w.karat, color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(90)))
                            Text(String.format(java.util.Locale.ROOT, "%.3f", w.weightG) + " جم", color = Pal.ink, fontSize = fs(16), fontFamily = Body, modifier = Modifier.width(dp(120)))
                            Text(w.reason, color = Pal.ink2, fontSize = fs(15), fontFamily = Body, modifier = Modifier.weight(1f), maxLines = 1)
                            Text(w.byName + " · " + w.ts.take(16), color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.width(dp(240)))
                        }
                    }
                }
            }
        }
    )
    // أصناف محتاجة مراجعة: وحدة من نشاط تاني (مش القسم — الأقسام مفتوحة لصاحب المحل)
    val foreign = pos.data.BizSchema.violations(store.db.settings, store.db.items)
    var showForeign by remember { mutableStateOf(false) }
    if (showForeign) WideAlertDialog(
        width = 760, maxHeight = 620,
        onDismissRequest = { showForeign = false }, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { PrimaryBtn("تمام", { showForeign = false }, Modifier.width(dp(140)), height = 50) },
        title = { Text("أصناف محتاجة مراجعة (" + foreign.size + ")", fontSize = fs(23), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text("الأصناف دي وحدتها مش من نشاط «" + pos.data.BusinessTypes.of(pos.data.BusinessTypes.effective(store.db.settings)).label + "» (مثلًا كيلو في محل موبايلات). مابتتباعش لحد ما تتظبط — افتح الصنف وغيّر وحدته. الأقسام مفتوحة: أي قسم بتضيفه بيتسجل زي ما هو.", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                Spacer(Modifier.height(dp(8)))
                foreign.take(60).forEach { it0 ->
                    val why = pos.data.BizSchema.checkItem(store.db.settings, it0) ?: ""
                    Row(Modifier.fillMaxWidth().padding(vertical = dp(4)), verticalAlignment = Alignment.CenterVertically) {
                        Text(it0.name, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(200)), maxLines = 1)
                        Text(why, color = Pal.ink2, fontSize = fs(14), fontFamily = Body, modifier = Modifier.weight(1f))
                    }
                }
                if (foreign.size > 60) { Spacer(Modifier.height(dp(6))); Text("و" + (foreign.size - 60) + " كمان", color = Pal.ink2, fontSize = fs(15), fontFamily = Body) }
            }
        }
    )
    val adj = user?.allows("stock.adjust") != false
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    // شاشة ضيقة/قصيرة (٩٠٠×٦٠٠): القايمة أهم من الأرقام — الكروت بتتشال والأعمدة العريضة بتختفي
    // عشان تبان ٣ صفوف كاملة على الأقل ومن غير نص متقطع
    val narrow = maxWidth < 1000.dp || maxHeight < 700.dp
    // على العريض (١٤٠٠+): اسم الصنف كان بياخد كل الفراغ فالأرقام بتتزق بعيد عنه.
    // بنسيب جزء من الفراغ لاسم الصنف والباقي يتنقل بعد الأرقام قبل الأزرار — الأرقام تبقى لازقة في الاسم.
    val wideRow = !narrow && maxWidth >= 1400.dp
    // على العريض الأرقام بتاخد عرض أكبر (خط أوضح والفراغ اللي في النص بيقل)، وعلى ٩٠٠ القديم بالحرف.
    val wQty = if (wideRow) 176 else 130
    val wWh = if (wideRow) 200 else 160
    val wSale = if (wideRow) 132 else 100
    val wBuy = if (wideRow) 132 else 100
    val wDate = if (wideRow) 152 else 120
    val restaurant = pos.data.BusinessTypes.effective(store.db.settings) == "restaurant"
    Column(Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8))) {
        if (foreign.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(10))).background(Pal.red.copy(alpha = 0.10f)).padding(horizontal = dp(12), vertical = dp(8)), verticalAlignment = Alignment.CenterVertically) {
                Text("⚠ " + foreign.size + " صنف وحدته من نشاط تاني — محتاج مراجعة قبل ما يتباع", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                GhostBtn("اعرضهم", { showForeign = true }, Modifier.width(dp(140)), height = 42)
            }
            Spacer(Modifier.height(dp(6)))
        }
        val (sub, subFull) = stockHeaderTexts(
            count = all.size, value = money(stockValue),
            warehouse = if (store.showsWarehouse) money(whValue) else "",
            blankType = blankType, otherType = otherType, narrow = narrow)
        ScreenHeader("المخزون", sub, subFull) {
            // قرار عمرو: زر «ترتيب بحسب» جنب زراير الشاشة — على العريض بس عشان ٩٠٠ يفضل زي ما هو
            if (wideRow) {
                GhostBtn(stockSortLabel(sortKey, sortDesc), { sortOpen = true }, Modifier.width(dp(250)), height = 48)
                Spacer(Modifier.width(dp(10)))
            }
            if (store.db.settings.businessType == "gold") {
                GhostBtn("شراء كسر", { scrapBuy = true }, Modifier.width(dp(150)), height = 48)
                Spacer(Modifier.width(dp(10)))
                GhostBtn("رصيد الجرامات", { gramOpen = true }, Modifier.width(dp(180)), height = 48)
                Spacer(Modifier.width(dp(10)))
            }
            if (store.expiryOn() && expRows.isNotEmpty()) {
                GhostBtn(if (expGone > 0) "الصلاحيات ($expGone منتهي)" else "الصلاحيات (${expRows.size})", { expiryOpen = true }, Modifier.width(dp(if (expGone > 0) 230 else 180)), height = 48)
                Spacer(Modifier.width(dp(10)))
            }
            if (store.canReceive(user)) { GhostBtn("استلام بضاعة", { receiving = true }, Modifier.width(dp(190)), height = 48)
            Spacer(Modifier.width(dp(10))) }
            if (user?.allows("item.add") != false) {
                GhostBtn("أصناف بجملة", { bulkAdd = true }, Modifier.width(dp(190)), height = 48)
                Spacer(Modifier.width(dp(10)))
                PrimaryBtn("+ صنف جديد", { creating = true }, Modifier.width(dp(190)), height = 48)
            }

        }
        Spacer(Modifier.height(dp(6)))
        if (!narrow) {
            Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                StatCard("أصناف قربت تخلص", "$lowCount", "", Modifier.weight(1f), if (lowCount > 0) Pal.red else Pal.ink)
                StatCard("تحت تكلفة الاستبدال", "$belowCost", "", Modifier.weight(1f), if (belowCost > 0) Pal.red else Pal.ink)
                StatCard("كل الأصناف", "${all.size}", "", Modifier.weight(1f))
            }
            Spacer(Modifier.height(dp(8)))
        }
        BigField(query, { query = it }, if (narrow) "ابحث… (قربت تخلص $lowCount · تحت التكلفة $belowCost)" else "ابحث بالاسم أو الكود…", Modifier.fillMaxWidth(), height = if (narrow) 44 else 54)
        Spacer(Modifier.height(dp(if (narrow) 4 else 6)))
        // طلبات أصناف جديدة من الموبايل: المدير يكمل التفاصيل ويعتمد أو يتجاهل
        val drafts = store.db.newItemDrafts.filter { it.status == "pending" }
        if (drafts.isNotEmpty()) {
            CardBox(Modifier.fillMaxWidth()) {
                Text("طلبات أصناف جديدة من الموبايل (${drafts.size})", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body)
                Spacer(Modifier.height(dp(8)))
                drafts.forEach { x ->
                    Row(Modifier.fillMaxWidth().padding(vertical = dp(3)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Column(Modifier.weight(1f)) {
                            Text(x.name.ifBlank { "(من غير اسم)" }, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                            if (x.barcode.isNotBlank()) Text("باركود: ${x.barcode}", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        }
                        GhostBtn("اعتماد وإكمال", { draftApprove = x }, Modifier.width(dp(150)), height = 42)
                        GhostBtn("تجاهل", { store.markNewItemDraft(x.uuid, "dismissed", user) }, Modifier.width(dp(80)), height = 42, tint = Pal.red)
                    }
                }
            }
            Spacer(Modifier.height(dp(12)))
        }
        // متنفس بين خانة البحث وسطر العناوين — كان لازق فيها فالسطر كان بيبان ملزوق في الخانة
        Spacer(Modifier.height(dp(12)))
        // صفوف القايمة جوّه LazyCol اللي بياخد ٢٦dp من جهة البداية (مكان السكرول بار)،
        // فالعناوين كانت أوسع من الصفوف بـ٢٦dp وكل عنوان مزحوز ~١٣ بكسل عن رقمه.
        // على العريض بس: بناخد نفس الـ٢٦dp في سطر العناوين فيقع كل رقم تحت عنوانه بالظبط.
        Row(Modifier.fillMaxWidth().padding(start = dp(if (wideRow) 40 else 14), end = dp(14)), verticalAlignment = Alignment.CenterVertically) {
            Text("الصنف", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = if (wideRow) Modifier.weight(1f) else Modifier.weight(1f))
            if (wideRow) ColSep()
            // قرار عمرو: كل رقم لازم يقع تحت عنوان عموده بالظبط — عنوان الكمية كان عرضه ٨٠ والخلية ١٧٦
            // فكل الأعمدة اللي بعده كانت مزحوزة ~٩٦ بكسل. على العريض بقى بنفس عرض الخلية بالحرف.
            Text(if (store.showsWarehouse) "في المحل" else "الكمية", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(if (wideRow) wQty else 80)), textAlign = TextAlign.Center)
            if (wideRow) ColSep()
            if (wideRow && !narrow && store.showsWarehouse) ColSep()
            if (!narrow && store.showsWarehouse) Text("في المخزن", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(wWh)), textAlign = TextAlign.Center)
            if (wideRow && !narrow && hasVan) ColSep()
            if (!narrow && hasVan) Text("في العربية", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(130)), textAlign = TextAlign.Center)
            if (wideRow) ColSep()
            if (!narrow) Text("البيع", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(wSale)), textAlign = TextAlign.End)
            if (wideRow) ColSep()
            if (!narrow) Text("الشراء", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(wBuy)), textAlign = TextAlign.End)
            if (wideRow) ColSep()
            if (!narrow) Text("تاريخ الشراء", color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(wDate)), textAlign = TextAlign.Center)
            // على العريض: عنوان «تاريخ الشراء» كان بيسيب ٣١٢ والصف بيسيب ٢٦٨ لزراير الصف
            // (بعد ما الزراير اتلمّت جنب الأرقام) — الفرق ٤٤ بكسل كان بيزحّ كل العناوين.
            // دلوقتي الاثنين بيسيبوا نفس عرض بلوك الزراير ٢٦٨ بالظبط.
            if (wideRow) Spacer(Modifier.width(dp(268))) else Spacer(Modifier.width(dp(if (narrow) 0 else (if (store.showsWarehouse) 312 else 242) + (if (store.db.settings.looseItems) 84 else 0))))
            if (wideRow) Spacer(Modifier.weight(1f))
        }
        Spacer(Modifier.height(dp(6)))
        if (all.isEmpty()) {
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("المخزون فاضي", color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.height(dp(6)))
                Text("اضغط «+ صنف جديد» وابدأ سجّل أصنافك واحد واحد.", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
            }
        }
        LazyCol(Modifier.weight(1f).fillMaxWidth()) {
            items(shownSorted, key = { it.id }) { item ->
                Row(
                    Modifier.fillMaxWidth().padding(bottom = dp(7))
                        .clip(RoundedCornerShape(dp(12))).background(Pal.white)
                        .border(BorderStroke(dp(1.2f), Pal.hair), RoundedCornerShape(dp(12)))
                        .padding(horizontal = dp(14), vertical = dp(if (narrow) 2 else 12)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // الدوس على الاسم بيفتح التعديل — مش على الصف كله، عشان أزرار الصف («+»، «نقل»، «⋮») تستقبل الدوسة
                    Column(Modifier.then(if (wideRow) Modifier.weight(1f) else Modifier.weight(1f)).clickable { if (user?.allows("item.edit") != false) editing = item }) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            Text(item.name, color = Pal.ink, fontSize = fs(if (narrow) 16 else 18), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
                            if (item.needsCompletion) Pill("محتاج إكمال", Pal.red, Pal.redSoft)
                            // صنف من غير نوع نشاط: ظاهر دايماً، وبيتعلم عشان صاحب المحل يحدده
                            if (item.type.isBlank()) Pill("بلا نشاط", Pal.amber, Pal.amberSoft)
                            if (narrow) Text(item.code + (if (store.showGroups) " · " + item.group else ""), color = Pal.ink2, fontSize = fs(13), fontFamily = Body, maxLines = 1)
                        }
                        if (!narrow) Text((if (store.showGroups) "${item.group} · " else "") + item.code + (if (item.models.isNotEmpty()) " · يركب على: " + item.models.joinToString("، ") else "") + (if (item.wholePrice > 0) " · جملة ${money(item.wholePrice)}" else "") + (if (item.belowCost) " · تحت التكلفة" else "") + (if (item.badPack) " · سعر العلبة غلط" else "") + (rollText(item.qty, item.scale, item.rollSize).let { if (it.isNotBlank()) " · $it" else "" }) + (store.reserved(item.id).let { if (it > 0) " · محجوز $it في معلقة" else "" }),
                            color = if (item.belowCost || item.badPack) Pal.red else Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        // على الشاشة الضيقة عمود «سعر البيع» بيتشال — فالسعر بينزل سطر صغير تحت الاسم
                        // بدل ما يختفي خالص. الصف مابيطولش: خانة الكمية (رصيد + سطر المخزن) هي اللي بتحكم الارتفاع.
                        val priceLine = narrowPriceLabel(item.salePrice)
                        if (narrow && priceLine != null) Text(priceLine, color = if (item.belowCost) Pal.red else Pal.ink,
                            fontSize = fs(12), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1)
                    }
                    if (wideRow) ColSep()
                    // على الشاشة الضيقة زرار «تعديل» كان بيتشال خالص (كان جوه فرع !narrow)، فالتعديل
                    // كان بيتلاقى بالدوس على الاسم بس — مفيش أي علامة تقول إن الاسم بيتدوس.
                    // الزرار هنا في الفراغ اللي بين الاسم وخانة الكمية، مش مزنوق على «+» و«نقل».
                    if (narrow && user?.allows("item.edit") != false) {
                        GhostBtn("تعديل", { editing = item }, Modifier.width(dp(96)), height = 46)
                        Spacer(Modifier.width(dp(10)))
                    }
                    Box(Modifier.width(dp(wQty)), contentAlignment = Alignment.Center) {
                        val whLine = narrowWarehouseLabel(item.qty, item.wqty, store.showsWarehouse, item.stockText(item.wqty))
                        if (whLine == null) Pill(item.stockText(item.qty), if (item.low) Pal.red else Pal.ink, if (item.low) Pal.redSoft else Pal.sand)
                        else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Pill(item.stockText(item.qty), if (item.low) Pal.red else Pal.ink, if (item.low) Pal.redSoft else Pal.sand)
                            // المخزن على الشاشة الضيقة: سطر صغير جوّا نفس الخانة، والصف مابيزيدش ارتفاعه
                            Text(whLine, color = Pal.ink2, fontSize = fs(11), fontFamily = Body, maxLines = 1)
                        }
                    }
                    if (wideRow) ColSep()
                    if (wideRow && !narrow && store.showsWarehouse) ColSep()
                    if (!narrow && store.showsWarehouse) Box(Modifier.width(dp(wWh)), contentAlignment = Alignment.Center) {
                        if (item.moveHint) Pill("حرّك بضاعة · ${item.stockText(item.wqty)}", Pal.amber, Pal.amberSoft) else Pill(item.stockText(item.wqty), Pal.ink, Pal.sand)
                    }
                    if (wideRow && !narrow && hasVan) ColSep()
                    if (!narrow && hasVan) Box(Modifier.width(dp(130)), contentAlignment = Alignment.Center) {
                        Pill(item.stockText(item.vqty), if (item.vqty > 0) Pal.ink else Pal.ink2, Pal.sand)
                    }
                    if (wideRow) ColSep()
                    if (!narrow) Text("${money(item.salePrice)}", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold,
                        fontFamily = Head, modifier = Modifier.width(dp(wSale)), textAlign = TextAlign.End)
                    if (wideRow) ColSep()
                    if (!narrow) Text(if (item.hasPack && !item.loose) "${money(Math.round(item.buyPrice * item.perPack * 100.0) / 100.0)} /علبة" else "${money(item.buyPrice)}", color = Pal.ink2, fontSize = fs(17),
                        fontFamily = Body, modifier = Modifier.width(dp(wBuy)), textAlign = TextAlign.End)
                    if (wideRow) ColSep()
                    if (!narrow) Text(if (item.buyDate.isBlank()) "—" else fmtDate(item.buyDate), color = Pal.ink2, fontSize = fs(15),
                        fontFamily = Body, modifier = Modifier.width(dp(wDate)), textAlign = TextAlign.Center)
                    if (wideRow) ColSep()
                    Row(Modifier.width(dp(if (wideRow) 268 else if (narrow) (if (restaurant) 248 else 164) else (if (store.showsWarehouse) 312 else 242) + 92 + 92 + (if (store.db.settings.looseItems) 84 else 0) + (if (store.db.settings.businessType == "gold") 92 else 0))), horizontalArrangement = Arrangement.End) {
                        if (narrow) {
                            // المحطة لازم تبان حتى على الشاشة الضيقة: التكت بيتبني عليها في شاشة المطبخ
                            if (adj && restaurant) { GhostBtn(if (item.station == "bar") "بار" else "مطبخ", { stationFor = item }, Modifier.width(dp(84)), height = 40); Spacer(Modifier.width(dp(8))) }
                            if (adj && sizesRowAllowed) { GhostBtn("مقاسات", { matrixFor = item }, Modifier.width(dp(84)), height = 40); Spacer(Modifier.width(dp(8))) }
                            if (adj) GhostBtn("نقل", { moving = item }, Modifier.width(dp(56)), height = 40)
                            if (adj) GhostBtn("+", { quickAdd = item }, Modifier.width(dp(48)), height = 40)
                        } else {
                        if (adj) {
                            GhostBtn("نقل", { moving = item }, Modifier.width(dp(84)), height = 40)
                            Spacer(Modifier.width(dp(8)))
                            GhostBtn("+", { quickAdd = item },
                                Modifier.width(dp(56)), height = 40)
                            Spacer(Modifier.width(dp(8)))
                            // المقاسات والألوان للنشاط اللي بيلبس/بيقاس بس — مش لكل محل
                            if (sizesRowAllowed) GhostBtn("مقاسات", { matrixFor = item }, Modifier.width(dp(84)), height = 40)
                            if (item.unitType == "m") {
                                Spacer(Modifier.width(dp(8)))
                                GhostBtn("لفات", { rollsFor = item }, Modifier.width(dp(84)), height = 40)
                            }
                            // تيكيت الملابس: تيكيت لكل خانة فيها رصيد (مقاس/لون بسعرها وباركودها)
                            if (item.variants.isNotEmpty()) {
                                Spacer(Modifier.width(dp(8)))
                                GhostBtn("تيكيت", {
                                    val cells = store.db.items.firstOrNull { it.id == item.id }?.variants?.filter { it.qty > 0 } ?: emptyList()
                                    if (cells.isEmpty()) toast("مفيش خانات فيها رصيد")
                                    else Thread {
                                        var done = 0; var lastErr: String? = null
                                        cells.take(20).forEach { v ->
                                            val img = pos.print.ClothesTicket.ticket(
                                                item.name, v.size, v.color, if (v.price > 0) v.price else item.salePrice,
                                                if (v.barcode.isNotBlank()) v.barcode else item.barcode,
                                                store.db.settings.shopName, pos.data.nowStamp())
                                            val e = pos.print.Printers.print(img, store.db.settings)
                                            if (e == null) done++ else lastErr = e
                                        }
                                        toast(lastErr ?: "اتطبع $done تيكيت")
                                    }.start()
                                }, Modifier.width(dp(84)), height = 40)
                            }
                            if (sizesRowAllowed) GhostBtn("خصائص", { specsFor = item }, Modifier.width(dp(84)), height = 40)
                            Spacer(Modifier.width(dp(8)))
                            if (store.db.settings.businessType == "gold") {
                                GhostBtn(if (item.isGold) "عيار " + item.karat else "ذهب", { goldFor = item }, Modifier.width(dp(84)), height = 40)
                                Spacer(Modifier.width(dp(8)))
                            }
                        }
                        if (restaurant) {
                            GhostBtn(if (item.sizes.isEmpty()) "مقاسات" else "مقاسات (" + item.sizes.size + ")", { sizesFor = item }, Modifier.width(dp(96)), height = 40)
                            Spacer(Modifier.width(dp(8)))
                            // محطة التحضير: التكت بيروح لمحطته على شاشة المطبخ
                            GhostBtn(if (item.station == "bar") "بار" else "مطبخ", { stationFor = item }, Modifier.width(dp(84)), height = 40)
                            Spacer(Modifier.width(dp(8)))
                        }
                        if (user?.allows("item.edit") != false) GhostBtn("تعديل", { editing = item }, Modifier.width(dp(80)), height = 40)
                        }
                    }
                    // قرار الوالد (ب): زراير الصف جنب الأرقام على اليمين، والفراغ هامش على الشمال
                    if (wideRow) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    }

    if (sortOpen) StockSortDialog(sortKey, sortDesc, store, onClose = { sortOpen = false })
    if (bulkAdd) BulkItemsDialog(store, { bulkAdd = false }, toast)

    if (creating) {
        ItemDialog(store, null, onClose = { creating = false }, toast = toast, onOpenExisting = { creating = false; editing = it }, onAddStock = { creating = false; quickAdd = it }, by = user)
    }
    editing?.let { item ->
        ItemDialog(store, item, onClose = { editing = null }, toast = toast, onOpenExisting = { editing = it }, canPrice = user?.allows("prices") != false, canDelete = user?.allows("item.delete") != false, by = user)
    }
    matrixFor?.let { item -> MatrixDialog(store, item, onClose = { matrixFor = null }, toast = toast) }
    rollsFor?.let { item -> RollsDialog(store, item, user, onClose = { rollsFor = null }, toast = toast) }
    goldFor?.let { item -> GoldDialog(store, item, onClose = { goldFor = null }, toast = toast) }
    specsFor?.let { item -> SpecsDialog(store, item, user, onClose = { specsFor = null }, toast = toast) }
    if (scrapBuy) ScrapBuyDialog(store, user, onClose = { scrapBuy = false }, toast = toast)
    sizesFor?.let { item -> SizesDialog(store, item, onClose = { sizesFor = null }, toast = toast) }
    stationFor?.let { item -> StationDialog(store, item, onClose = { stationFor = null }, toast = toast) }
    draftApprove?.let { x ->
        ItemDialog(store, null, onClose = { draftApprove = null }, toast = toast,
            prefill = Item(id = "", name = x.name, barcode = x.barcode),
            onCreated = { store.markNewItemDraft(x.uuid, "approved", user, it.id) })
    }
    moving?.let { item -> MoveDialog(store, user, item, onClose = { moving = null }, toast = toast) }
    quickAdd?.let { item ->
        QuickStockDialog(store, item, onClose = { quickAdd = null }, toast = toast)
    }
}

/** صف في شاشة الوصفة: نصوص عشان المدير بيعدّل براحته */
private data class RecipeRow(val name: String = "", val qty: String = "", val unit: String = "جم", val cost: String = "")

/** وصفة الصنف وتكلفته: خامات الصنف وكمياتها وتكلفة الوحدة، ومنها بتتحسب التكلفة والهامش. ومعاها وزن التارة */
@Composable
private fun RecipeDialog(store: Store, item: Item, onClose: () -> Unit, toast: (String) -> Unit) {
    val live = store.db.items.firstOrNull { it.id == item.id } ?: item
    fun num(v: Double): String = if (v <= 0) "" else if (v == Math.floor(v)) v.toInt().toString() else v.toString()
    var rows by remember(live.recipe) {
        mutableStateOf(live.recipe.map { RecipeRow(it.name, num(it.qty), it.unit, num(it.unitCost)) })
    }
    var tare by remember(live.tareG) { mutableStateOf(num(live.tareG)) }
    fun setRow(i: Int, r: RecipeRow) { rows = rows.toMutableList().also { it[i] = r } }
    val units = listOf("جم", "كيلو", "لتر", "قطعة", "علبة")
    val cost = rows.sumOf { (it.qty.toDoubleOrNull() ?: 0.0) * (it.cost.toDoubleOrNull() ?: 0.0) }
    val sale = live.salePrice
    val margin = if (sale > 0.004 && cost > 0.004) Math.round((sale - cost) / sale * 1000.0) / 10.0 else 0.0
    WideAlertDialog(width = 760,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "حفظ", onClick = {
                val lines = rows.filter { it.name.isNotBlank() || it.qty.isNotBlank() || it.cost.isNotBlank() }
                    .map { RecipeLine(it.name.trim(), it.qty.toDoubleOrNull() ?: 0.0, it.unit, it.cost.toDoubleOrNull() ?: 0.0) }
                val err = store.setRecipe(live.id, lines)
                if (err != null) { toast(err); return@TextButton }
                val fresh = store.db.items.firstOrNull { it.id == live.id }
                if (fresh != null) store.upsertItem(fresh.copy(tareG = (tare.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)))
                toast(store.lastWriteError() ?: ("اتحفظت الوصفة، تكلفة الصنف " + money(cost) + " ج.م"))
                onClose()
            }) { Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text("الوصفة والتكلفة: " + live.name, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(690)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text("اكتب خامات الصنف: الاسم، الكمية، الوحدة، وتكلفة الوحدة. التكلفة والهامش بيتحسبوا لوحدهم.",
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                if (rows.isEmpty()) Text("مفيش خامات مسجلة للصنف ده — دوس «أضف خامة».",
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                rows.forEachIndexed { i, r ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                        BigField(r.name, { v -> setRow(i, r.copy(name = v.take(30))) }, "اسم الخامة", Modifier.weight(1f), height = 52)
                        BigField(r.qty, { v -> setRow(i, r.copy(qty = v.filter { c -> c.isDigit() || c == '.' }.take(7))) }, "الكمية", Modifier.width(dp(110)), height = 52, keyboardNumbers = true)
                        GhostBtn(r.unit, { val n = units.indexOf(r.unit); setRow(i, r.copy(unit = units[(n + 1) % units.size])) }, Modifier.width(dp(84)), height = 52)
                        BigField(r.cost, { v -> setRow(i, r.copy(cost = v.filter { c -> c.isDigit() || c == '.' }.take(7))) }, "تكلفة الوحدة", Modifier.width(dp(140)), height = 52, keyboardNumbers = true)
                        GhostBtn("✕", { rows = rows.toMutableList().also { it.removeAt(i) } }, Modifier.width(dp(48)), height = 52, tint = Pal.red)
                    }
                }
                GhostBtn("أضف خامة", { rows = rows + RecipeRow() }, Modifier.width(dp(190)), height = 48)
                HLine()
                Text("تكلفة الصنف: " + money(cost) + " ج.م   ·   سعر البيع: " + money(sale) + " ج.م" +
                     (if (margin != 0.0) "   ·   الهامش: " + margin + "%" else ""),
                    color = if (sale > 0.004 && cost > sale) Pal.red else Pal.tealDeep,
                    fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(tare, { v -> tare = v.filter { c -> c.isDigit() || c == '.' }.take(6) }, "وزن التارة (جرام)", Modifier.width(dp(240)), height = 52, keyboardNumbers = true)
                    Text("وزن العلبة الفارغة اللي بيتخصم من الوزن عند البيع بالكيلو", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                }
            }
        }
    )
}

/** محطة الصنف: مطبخ أو بار — شاشة المطبخ بتحط كل تكت في محطته */
@Composable
private fun StationDialog(store: Store, item: Item, onClose: () -> Unit, toast: (String) -> Unit) {
    val live = store.db.items.firstOrNull { it.id == item.id } ?: item
    WideAlertDialog(width = 560,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text("محطة " + live.name, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(500)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text("التكت بيروح لمحطته على شاشة المطبخ: المطبخ أو البار. الصنف الجديد بيفضل مطبخ لحد ما تغيّره.",
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    listOf("" to "مطبخ", "bar" to "بار").forEach { (k, nm) ->
                        GhostBtn(nm + if (live.station == k) " ✓" else "", {
                            val err = store.setItemStation(live.id, k)
                            if (err != null) toast(err) else { toast(nm + ": " + live.name); onClose() }
                        }, Modifier.width(dp(200)), height = 56)
                    }
                }
                HLine()
                Text("أو طبّق على القسم كله — «" + live.group + "» فيه " + store.db.items.count { it.group == live.group && !it.archived } + " صنف",
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    listOf("" to "القسم كله مطبخ", "bar" to "القسم كله بار").forEach { (k, nm) ->
                        GhostBtn(nm, {
                            val n = store.setSectionStation(live.group, k)
                            val err = store.lastWriteError()
                            toast(if (err != null) err else nm + ": " + n + " صنف في «" + live.group + "»")
                            if (err == null) onClose()
                        }, Modifier.width(dp(230)), height = 54)
                    }
                }
                Text("التغيير بيأثر على التكتات الجديدة بس — أي تكت طالع على النار بيفضل في محطته اللي راح بيها.",
                    color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 2)
            }
        })
}

/** صف مقاس في شاشة المقاسات: نصوص عشان المدير بيعدّل براحته */
private data class SizeRow(val name: String = "", val price: String = "")

/** مقاسات المشروب: اسم + سعر. الرصيد بيفضل على الصنف، والاسم بيدخل الفاتورة وتذكرة المطبخ. فاضي = الصنف بيتفتح على طول */
@Composable
private fun SizesDialog(store: Store, item: Item, onClose: () -> Unit, toast: (String) -> Unit) {
    val live = store.db.items.firstOrNull { it.id == item.id } ?: item
    fun num(v: Double): String = if (v <= 0) "" else if (v == Math.floor(v)) v.toInt().toString() else v.toString()
    var rows by remember(live.sizes) { mutableStateOf(live.sizes.map { SizeRow(it.name, num(it.price)) }) }
    fun setRow(i: Int, r: SizeRow) { rows = rows.toMutableList().also { it[i] = r } }
    WideAlertDialog(width = 700,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "حفظ", onClick = {
                val list = rows.filter { it.name.isNotBlank() || it.price.isNotBlank() }
                    .map { SizePrice(it.name.trim(), it.price.toDoubleOrNull() ?: 0.0) }
                val err = store.setItemSizes(live.id, list)
                if (err != null) { toast(err); return@TextButton }
                toast(if (list.isEmpty()) "اتشالت المقاسات — الصنف رجع يتفتح على طول" else "اتحفظت " + list.size + " مقاسات")
                onClose()
            }) { Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text("مقاسات " + live.name, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(630)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text("اسم المقاس وسعره بس. الرصيد بيفضل على الصنف، والاسم بيدخل سطر الفاتورة وتذكرة المطبخ (مثال: «شاي بالنعناع — دبل»).",
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                if (rows.isEmpty()) Text("مفيش مقاسات — الصنف بيتفتح على طول بسعره زي الأول. دوس «أضف مقاس» لو عايز تقسمه.",
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                rows.forEachIndexed { i, r ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(6))) {
                        BigField(r.name, { v -> setRow(i, r.copy(name = v.take(24))) }, "اسم المقاس (دبل / وسط / كبير)", Modifier.weight(1f), height = 52)
                        BigField(r.price, { v -> setRow(i, r.copy(price = v.filter { c -> c.isDigit() || c == '.' }.take(8))) }, "السعر", Modifier.width(dp(160)), height = 52, keyboardNumbers = true)
                        GhostBtn("✕", { rows = rows.toMutableList().also { it.removeAt(i) } }, Modifier.width(dp(48)), height = 52, tint = Pal.red)
                    }
                }
                GhostBtn("أضف مقاس", { rows = rows + SizeRow() }, Modifier.width(dp(180)), height = 48)
            }
        })
}

@Composable
private fun GoldDialog(store: Store, item: Item, onClose: () -> Unit, toast: (String) -> Unit) {
    val live = store.db.items.firstOrNull { it.id == item.id } ?: item
    fun num(v: Double): String = if (v <= 0) "" else if (v == Math.floor(v)) v.toInt().toString() else v.toString()
    var karat by remember { mutableStateOf(if (live.karat > 0) live.karat.toString() else "21") }
    var weight by remember { mutableStateOf(num(live.weightG)) }
    var making by remember { mutableStateOf(num(live.makingPerG)) }
    var makingFix by remember { mutableStateOf(num(live.makingFixed)) }
    val k = karat.toIntOrNull() ?: 0
    val w = weight.toDoubleOrNull() ?: 0.0
    val mp = making.toDoubleOrNull() ?: 0.0
    val mf = makingFix.toDoubleOrNull() ?: 0.0
    val p24 = store.db.settings.goldPrice24
    val gram = store.goldGramPrice(k, p24)
    val price = store.goldPriceOf(live.copy(karat = k, weightG = w, makingPerG = mp, makingFixed = mf), p24)
    WideAlertDialog(width = 660,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "حفظ", onClick = {
                if (k <= 0) { toast("اختار العيار الأول"); return@TextButton }
                if (w <= 0) { toast("اكتب وزن القطعة بالجرام"); return@TextButton }
                // العيار والوزن والمصنعية كلهم عليهم حدود برسالة واضحة
                val gErr = store.karatProblem(k) ?: store.weightProblem(w, "وزن القطعة") ?: store.setItemGold(live.id, k, w, mp, mf)
                if (gErr != null) { toast(gErr); return@TextButton }
                toast("اتحفظت القطعة، وسعرها " + money(price) + " ج.م")
                onClose()
            }) { Text("حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GhostBtn("تيكيت", {
                    val st = store.db.settings
                    val mk = mf + mp * w
                    val err = pos.print.Printers.print(pos.print.GoldTicket.ticket(live.name, live.code, k, w, gram, mk, price, st.shopName, pos.data.nowStamp()), st)
                    toast(err ?: ("اتطبع تيكيت " + live.name))
                }, Modifier.width(dp(120)), height = 44)
                Spacer(Modifier.width(dp(8)))
                TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) }
            }
        },
        title = { Text("الذهب: " + live.name, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(590)), verticalArrangement = Arrangement.spacedBy(dp(12))) {
                Text(
                    if (p24 > 0) "سعر جرام ٢٤ النهاردة: " + money(p24) + " ج.م · عيار " + k + ": " + money(gram) + " ج.م"
                    else "سعر جرام الذهب مش محدد — حدده من الإعدادات عشان السعر يتحسب",
                    color = if (p24 > 0) Pal.ink2 else Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body
                )
                Text("العيار", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    listOf(18, 21, 24).forEach { kk ->
                        GhostBtn(if (k == kk) "✓ عيار " + kk else "عيار " + kk, { karat = kk.toString() }, Modifier.width(dp(110)), height = 44)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    Text("الوزن (جرام)", Modifier.width(dp(180)), color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Text("مصنعية الجرام", Modifier.width(dp(180)), color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Text("مصنعية القطعة", Modifier.width(dp(180)), color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                    BigField(weight, { v -> weight = v.filter { c -> c.isDigit() || c == '.' }.take(7) }, "الوزن (جرام)", Modifier.width(dp(180)), height = 56, keyboardNumbers = true)
                    BigField(making, { v -> making = v.filter { c -> c.isDigit() || c == '.' }.take(7) }, "مصنعية الجرام", Modifier.width(dp(180)), height = 56, keyboardNumbers = true)
                    BigField(makingFix, { v -> makingFix = v.filter { c -> c.isDigit() || c == '.' }.take(7) }, "مصنعية القطعة", Modifier.width(dp(180)), height = 56, keyboardNumbers = true)
                }
                Text("سعر القطعة: " + money(price) + " ج.م" + (if (w > 0 && gram > 0) "  (وزن × سعر الجرام + المصنعية)" else ""),
                    color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
            }
        }
    )
}

/** مصفوفة المقاسات والألوان: الصف مقاس والعمود لون، وكل خلية بكميتها. إجمالي الصنف = مجموع الخلايا */
@Composable
private fun MatrixDialog(store: Store, item: Item, onClose: () -> Unit, toast: (String) -> Unit) {
    val live = store.db.items.firstOrNull { it.id == item.id } ?: item
    val sizes = live.variants.map { it.size }.distinct()
    val colors = live.variants.map { it.color }.distinct()
    var sizesTxt by remember(live.id) { mutableStateOf(sizes.joinToString("، ")) }
    var colorsTxt by remember(live.id) { mutableStateOf(colors.joinToString("، ")) }
    var draft by remember(live.variants) { mutableStateOf(live.variants.associate { v -> (v.size + "|" + v.color) to (if (v.qty > 0) v.qty.toString() else "") }) }
    // سعر لكل مقاس: الخلية بتاخد سعر المقاس (0 = سعر الصنف). المحفوظ بيتعرض هنا عشان الحفظ ميمسحوش.
    var priceDraft by remember(live.variants) { mutableStateOf(sizes.associateWith { sz -> live.variants.firstOrNull { it.size == sz && it.price > 0 }?.price?.let { plainNum(it) } ?: "" }) }
    fun parts(t: String) = t.split("،", ",").map { it.trim() }.filter { it.isNotBlank() }
    WideAlertDialog(
        width = 720,
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(tip = "حفظ", onClick = {
                // أي سعر مش مفهوم بيوقف الحفظ برسالة — مفيش صفر صامت بيدخل المخزون
                val badPrice = sizes.firstNotNullOfOrNull { sz ->
                    val raw = (priceDraft[sz] ?: "").trim()
                    if (raw.isBlank()) null
                    else if (parseNum(raw).value == null) "سعر المقاس «$raw» مش مفهوم — اكتبه بنقطة عشرية، مثلاً 12.50"
                    else null
                }
                if (badPrice != null) { toast(badPrice); return@TextButton }
                var bad = ""
                sizes.forEach { sz -> colors.forEach { c ->
                    val q = (draft[sz + "|" + c] ?: "").trim().toIntOrNull() ?: 0
                    val prRaw = (priceDraft[sz] ?: "").trim()
                    // ماتلمستش؟ نكتب القيمة الأصلية بدقتها — التنسيق بيرقّر لقرشين، وفتح+حفظ من غير تعديل
                    // مايخصّرش دقة المخزّن (خسارة بيانات صامتة)
                    val origPrice = live.variants.firstOrNull { it.size == sz && it.price > 0 }?.price ?: 0.0
                    val pr = when {
                        prRaw.isBlank() -> 0.0
                        prRaw == plainNum(origPrice) -> origPrice
                        else -> parseNum(prRaw).value ?: 0.0
                    }
                    val bc = live.variants.firstOrNull { it.size == sz && it.color == c }?.barcode ?: ""
                    store.setVariantQty(live.id, sz, c, q, pr, bc)?.let { bad = it }
                } }
                toast(if (bad.isBlank()) "اتحفظت كميات المقاسات والألوان" else bad)
                onClose()
            }) { Text("حفظ الكميات", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("المقاسات والألوان: " + live.name, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(660))) {
                Text("الصف مقاس والعمود لون. إجمالي القطع = مجموع الخلايا (${live.qty})", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(10)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                    BigField(sizesTxt, { sizesTxt = it }, "المقاسات: S، M، L، XL", Modifier.weight(1f), height = 56)
                    BigField(colorsTxt, { colorsTxt = it }, "الألوان: أحمر، أزرق، أسود", Modifier.weight(1f), height = 56)
                    GhostBtn("اعمل المصفوفة", {
                        val err = store.setMatrix(live.id, parts(sizesTxt), parts(colorsTxt))
                        toast(err ?: "اتعملت المصفوفة — اكتب الكميات واحفظ")
                    }, Modifier.width(dp(190)), height = 56)
                }
                Spacer(Modifier.height(dp(12)))
                if (live.variants.isEmpty()) {
                    Text("مفيش مصفوفة للصنف ده لسه. اكتب المقاسات والألوان فوق واضغط «اعمل المصفوفة».", color = Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                } else {
                    if (colors.size > 1) Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(dp(80)))
                        colors.forEach { c -> Text(c, color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body,
                            modifier = Modifier.width(dp(104)), textAlign = TextAlign.Center) }
                    }
                    Spacer(Modifier.height(dp(6)))
                    sizes.forEach { sz ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(sz, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(80)))
                            colors.forEach { c ->
                                val k = sz + "|" + c
                                Box(Modifier.width(dp(104)).padding(end = dp(6))) {
                                    BigField(draft[k] ?: "", { draft = draft + (k to it.filter { ch -> ch.isDigit() }.take(5)) }, "0", Modifier.fillMaxWidth(), height = 52, keyboardNumbers = true, textSize = 18)
                                }
                            }
                        }
                        Spacer(Modifier.height(dp(6)))
                    }
                    Spacer(Modifier.height(dp(14)))
                    Text("سعر كل مقاس (فاضي = سعر الصنف ${money(live.salePrice)} ج.م)", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Spacer(Modifier.height(dp(6)))
                    sizes.forEach { sz ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(sz.ifBlank { "بدون" }, color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.width(dp(110)))
                            BigField(priceDraft[sz] ?: "", { v -> priceDraft = priceDraft + (sz to v.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }) },
                                money(live.salePrice), Modifier.width(dp(150)), height = 50, keyboardNumbers = true, textSize = 18)
                        }
                        Spacer(Modifier.height(dp(6)))
                    }
                    Text("سعر المقاس بيتحسب وقت اختيار المقاس في البيع. لو فاضي بياخد سعر الصنف.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                }
            }
        }
    )
}

@Composable
private fun QuickStockDialog(store: Store, item: Item, onClose: () -> Unit, toast: (String) -> Unit) {
    var add by remember { mutableStateOf("1") }
    var newBuy by remember { mutableStateOf("") }
    val canPack = item.hasPack && !item.loose
    var packs by remember { mutableStateOf(true) }
    val mult = if (canPack && packs) item.perPack else 1
    val n = if (item.loose) (parseQ(add, item.scale) ?: 0) else (add.toIntOrNull() ?: 0) * mult
    WideAlertDialog(
        width = 468,
        onDismissRequest = onClose,
        containerColor = Pal.white,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "زوّد", onClick = {
                if (n <= 0) { toast("اكتب الكمية"); return@TextButton }
                val b = newBuy.replace(",", "").toDoubleOrNull()
                store.restock(item.id, n, if (b != null && b > 0) b / mult else -1.0)
                if (b != null && b > 0) store.upsertItem(store.db.items.first { it.id == item.id }.copy(buyPrice = b / mult, buyDate = today()))
                toast(store.lastWriteError() ?: ("${item.name}: اتضاف ${item.stockText(n)} (الكمية دلوقتي ${item.stockText(item.qty + n)})"))
                onClose()
            }) { Text("زوّد", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("زيادة كمية: ${item.name}", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(420))) {
                Text("الكمية الموجودة دلوقتي: ${item.stockText(item.qty)}", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(12)))
                if (canPack) {
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Chip("علبة", packs, { packs = true })
                        Chip("قطعة", !packs, { packs = false })
                    }
                    Spacer(Modifier.height(dp(8)))
                }
                Text(if (canPack && packs) "كام علبة وصلت؟" else if (item.loose) "كام ${item.unitWord} وصلت؟" else "كام قطعة وصلت؟", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                BigField(add, { add = it.filter { c -> c.isDigit() || (item.loose && (c == '.' || c == ',')) }.take(8) }, "1", Modifier.fillMaxWidth(), height = 60, keyboardNumbers = true)
                if (canPack && packs) Text("= $n قطعة (${add.toIntOrNull() ?: 0} علب × ${item.perPack})", color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                Spacer(Modifier.height(dp(12)))
                Text(if (canPack && packs) "سعر شراء العلبة الجديد (لو اتغير، اختياري)" else "سعر الشراء الجديد (لو اتغير، اختياري)", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                BigField(newBuy, { newBuy = it }, money(item.buyPrice * mult), Modifier.fillMaxWidth(), height = 60, keyboardNumbers = true)
            }
        }
    )
}

private fun ppIn(loose: Boolean, t: String): Int = if (loose) 1 else (t.toIntOrNull() ?: 1).coerceAtLeast(1)

@Composable
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun ItemDialog(store: Store, item: Item?, onClose: () -> Unit, toast: (String) -> Unit, onOpenExisting: (Item) -> Unit = {}, onAddStock: ((Item) -> Unit)? = null, canPrice: Boolean = true, canDelete: Boolean = true, by: User? = null, prefill: Item? = null, onCreated: (Item) -> Unit = {}) {
    var dup by remember { mutableStateOf<Item?>(null) }
    var dupByCode by remember { mutableStateOf(false) }
    var dupOk by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(item?.name ?: prefill?.name ?: "") }
    var group by remember { mutableStateOf(item?.group ?: "") }
    var sale by remember { mutableStateOf(item?.salePrice?.let { money(it) } ?: "") }
    var buy by remember { mutableStateOf(item?.let { if (it.perPack > 1 && !it.loose) money(Math.round(it.buyPrice * it.perPack * 100.0) / 100.0) else money(it.buyPrice) } ?: "") }
    var buyDate by remember { mutableStateOf(item?.buyDate?.takeIf { it.isNotBlank() } ?: today()) }
    var qty by remember { mutableStateOf(item?.qty?.toString() ?: "0") }
    var lowAt by remember { mutableStateOf(item?.let { fmtQ(it.lowAt, it.scale) } ?: "2") }
    var barcode by remember { mutableStateOf(item?.barcode ?: prefill?.barcode ?: "") }
    var packBarcode by remember { mutableStateOf(item?.packBarcode ?: "") }
    var dupWhat by remember { mutableStateOf("") }
    var perPack by remember { mutableStateOf(item?.perPack?.takeIf { it > 1 }?.toString() ?: "") }
    var packPrice by remember { mutableStateOf(item?.packPrice?.takeIf { it > 0 }?.let { money(it) } ?: "") }
    var showLabel by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var qtyPacks by remember { mutableStateOf(true) }
    var qtyChosen by remember { mutableStateOf(true) }
    var packOn by remember { mutableStateOf(item?.hasPack ?: false) }
    var noStockOn by remember { mutableStateOf(item?.noStock ?: false) }
    // خانة «بيتطلب سيريال»: ملك صاحب المحل — القيمة الأولية بس من قاعدة الأصناف الجديدة
    var serialOn by remember { mutableStateOf(item?.serialOnSale ?: pos.data.SerialRules.autoFlag(group)) }
    var more by remember { mutableStateOf(false) }
    var unitType by remember { mutableStateOf(item?.unitType ?: "piece") }
    var wastePct by remember { mutableStateOf(item?.wastePct?.takeIf { it > 0 }?.toString() ?: "") }
    // «هالك» وقت الإضافة: الكمية اللي هتدخل بتتسجل هالك باسم اللي أضاف، والصنف بيبدأ من غير رصيد
    var wasteOn by remember { mutableStateOf(false) }
    // وزن التارة (العلبة الفارغة) بالجرام — بيتخصم من الوزن عند البيع بالكيلو
    var tare by remember { mutableStateOf(item?.tareG?.takeIf { it > 0 }?.let { if (it == Math.floor(it)) it.toInt().toString() else it.toString() } ?: "") }
    // حقول الصنف بتيجي من مخطط النشاط (biz-schema.json) — مفيش قايمة عامة في الكود:
    // الموبايلات مالهاش مقاسات هدوم، والمطعم مالهوش «يركب على موديلات»، والهدوم مالهاش إضافات كافيه.
    val packsAllowed = BusinessTypes.hasField(store.db.settings, "packs")
    // نفس قاعدة قايمة المخزون: وضع الكيلو بيقفل المقاسات من الواجهة، والبيانات بتفضل في مكانها
    val sizesAllowed = BusinessTypes.hasField(store.db.settings, "sizes") && !store.db.settings.looseItems
    // كاميرات المراقبة: بيانات الجهاز (ماركة/موديل/نوع/مواصفات/ضمان) وشريحة المشروع — من مخطط النشاط برضه
    val deviceAllowed = BusinessTypes.hasField(store.db.settings, "device")
    val projectAllowed = BusinessTypes.hasField(store.db.settings, "project")
    val modsAllowed = BusinessTypes.hasField(store.db.settings, "mods")
    val madeInShopAllowed = BusinessTypes.hasField(store.db.settings, "madeInShop")
    // إضافات الصنف: «سكر زيادة، حليب: 5، بدون بصل» — الاسم وبعده سعرها بعد نقطتين (من غير سعر = مجانًا)
    var modsTxt by remember { mutableStateOf(item?.mods?.joinToString("، ") { if (it.price > 0) it.name + ": " + plainNum(it.price) else it.name } ?: "") }
    fun parseMods(): List<ItemMod> = parseModsText(modsTxt)
    var wholeP by remember { mutableStateOf(item?.wholePrice?.takeIf { it > 0 }?.let { money(it) } ?: "") }
    var warr by remember { mutableStateOf(item?.warrantyMonths?.takeIf { it > 0 }?.toString() ?: "") }
    // نسبة ضريبة خاصة بالصنف: فاضي = يورث نسبة المحل (‎-1)، و0 = معفى
    var taxTxt by remember(item?.id) { mutableStateOf(item?.taxPct?.takeIf { it >= 0 }?.let { if (it == Math.floor(it)) it.toInt().toString() else it.toString() } ?: "") }
    // بيانات جهاز الكاميرات: الماركة والموديل والنوع والمواصفات (بتتخزن في خصائص الصنف) وسعر شريحة المشروع
    var brandTxt by remember { mutableStateOf(item?.brand ?: "") }
    var modelTxt by remember { mutableStateOf(item?.modelName ?: "") }
    var kindTxt by remember { mutableStateOf(item?.deviceKind ?: "") }
    var resTxt by remember { mutableStateOf(item?.specs?.get("الدقة") ?: "") }
    var nightTxt by remember { mutableStateOf(item?.specs?.get("رؤية ليلية") ?: "") }
    var chTxt by remember { mutableStateOf(item?.specs?.get("قنوات") ?: "") }
    var hddTxt by remember { mutableStateOf(item?.specs?.get("سعة الهارد") ?: "") }
    var projP by remember { mutableStateOf(item?.projectPrice?.takeIf { it > 0 }?.let { money(it) } ?: "") }
    // كاميرات: التركيب سطر لوحده، بداية الضمان، وصنف خدمة (تركيب/صيانة/تصوير)
    var installP by remember { mutableStateOf(item?.installPrice?.takeIf { it > 0 }?.let { money(it) } ?: "") }
    var warrFrom by remember { mutableStateOf(item?.warrantyFrom ?: "") }
    var serviceKind by remember { mutableStateOf(item?.serviceKind ?: "") }
    var wholeC by remember { mutableStateOf(item?.wholePrice?.takeIf { it > 0 }?.let { money(it) } ?: "") }
    var contrC by remember { mutableStateOf(item?.contractorPrice?.takeIf { it > 0 }?.let { money(it) } ?: "") }
    fun camSpecs(): Map<String, String> {
        val keys = setOf("الدقة", "رؤية ليلية", "قنوات", "سعة الهارد")
        val m = (item?.specs ?: emptyMap()).filterKeys { it !in keys }.toMutableMap()
        if (resTxt.isNotBlank()) m["الدقة"] = resTxt.trim()
        if (nightTxt.isNotBlank()) m["رؤية ليلية"] = nightTxt.trim()
        if (chTxt.isNotBlank()) m["قنوات"] = chTxt.trim()
        if (hddTxt.isNotBlank()) m["سعة الهارد"] = hddTxt.trim()
        return m
    }
    // الكافيه (والصنف المعمول في المحل) بالقطعة بس — مفيش كيلو ولا لتر ولا متر
    val pieceOnly = BusinessTypes.pieceOnly(store.db.settings, group, noStockOn)
    // المقاسات: عددها من قائمة منسدلة، والأسماء جاهزة حسب النشاط وتتقبل التعديل
    val cafeType = BusinessTypes.effective(store.db.settings) == "restaurant" || BusinessTypes.effective(store.db.settings) == "play"
    val sizeDefaults = if (cafeType) listOf("سنجل", "دبل", "تربل", "٤", "٥", "٦") else listOf("S", "M", "L", "XL", "XXL", "3XL")
    LaunchedEffect(pieceOnly) { if (pieceOnly) unitType = "piece" }
    val looseOn = store.db.settings.looseItems
    // الملابس: الوحدة بتتبع إعداد المحل وحده (كيلو أو وحدة) — مفيش اختيار لكل صنف
    val clothesShop = BusinessTypes.effective(store.db.settings) == "clothes"
    LaunchedEffect(clothesShop, looseOn) { if (clothesShop) unitType = if (looseOn) "kg" else "piece" }
    val isLoose = looseOn && (unitType == "kg" || unitType == "l" || unitType == "m")
    val ppNow = if (isLoose || !packOn) 1 else (perPack.toIntOrNull()?.takeIf { it > 1 } ?: 1)
    // جدول المقاسات × الألوان: الكمية بتتكتب في كل خانة، والإجمالي بيتحسب منها (مفيش خانة كمية مستقلة)
    var pickedSizes by remember(item?.id) { mutableStateOf(item?.variants?.map { it.size }?.distinct()?.filter { it.isNotBlank() && it != "بدون" } ?: emptyList()) }
    var pickedColors by remember(item?.id) { mutableStateOf(item?.variants?.map { it.color }?.distinct()?.filter { it.isNotBlank() && it != "بدون" } ?: emptyList()) }
    var cellQty by remember(item?.id) { mutableStateOf<Map<String, String>>(item?.variants?.associate { v -> (v.size + "|" + v.color) to v.qty.toString() } ?: emptyMap()) }
    var newSizeTxt by remember { mutableStateOf("") }
    var newColorTxt by remember { mutableStateOf("") }
    var addingSize by remember { mutableStateOf(false) }
    var addingColor by remember { mutableStateOf(false) }
    fun cellInt(sz2: String, cl2: String): Int = cellQty[sz2 + "|" + cl2]?.toIntOrNull() ?: 0
    // آخر ألوان المحل في نفس النشاط — بتتجمّع من الأصناف الموجودة وقت الفتح، مفيش تخزين جديد
    val recentColors = remember(item?.id) {
        store.db.items.filter { !it.archived && (it.type.isBlank() || it.type == BusinessTypes.effective(store.db.settings)) }
            .flatMap { i -> i.variants.map { v -> v.color } }
            .filter { it.isNotBlank() && it != "بدون" }.distinct().take(8)
    }
    val effColors = if (pickedColors.isEmpty()) listOf("بدون") else pickedColors
    val matrixOn = sizesAllowed && pickedSizes.isNotEmpty() && pickedSizes.size * effColors.size > 1
    val cellsTotal = if (matrixOn) pickedSizes.sumOf { sz2 -> effColors.sumOf { cl2 -> cellInt(sz2, cl2) } } else 0
    fun saveCells(id: String) {
        if (!matrixOn) return
        if (cellsTotal == 0) toast("الرصيد صفر — الصنف هيظهر في النواقص")
        val m = pickedSizes.flatMap { sz2 -> effColors.map { cl2 -> (sz2 + "|" + cl2) to cellInt(sz2, cl2) } }.toMap()
        store.setMatrixCells(id, pickedSizes, effColors, m)?.let { toast(it) }
    }
    // اقتراح توزيع المقاسات: من مبيعات القسم في آخر ٩٠ يوم — بيظهر بس لما القسم يبقى باع ٣٠ قطعة على الأقل
    val groupSales = remember(group, pickedSizes) { if (group.isNotBlank()) store.sizeSalesInGroup(group.trim()) else emptyMap() }
    val groupSalesTotal = groupSales.values.sum()
    val suggestOn = groupSalesTotal >= 30 && pickedSizes.isNotEmpty()
    var distTotal by remember { mutableStateOf("") }
    var distAsk by remember { mutableStateOf(0) }   // الإجمالي المطلوب توزيعه بعد التأكيد
    fun distribute(total: Int) {
        // التوزيع على المقاسات بس. خانات الألوان ما تتلمسش — المستخدم بيكتبها بإيده.
        if (total <= 0 || pickedSizes.isEmpty() || effColors.size != 1) return
        val shares = pickedSizes.map { s -> groupSales[s] ?: 0 }
        val perSize = Store.Dist.byShares(total, shares)
        val m = HashMap<String, String>()
        pickedSizes.forEachIndexed { i, s -> m[s + "|" + effColors.first()] = perSize[i].toString() }
        cellQty = m
    }
    val qtyPieces = if (isLoose) (parseQ(qty, 1000) ?: 0) else (qty.toIntOrNull() ?: 0) * (if (qtyPacks && ppNow > 1) ppNow else 1)
    val qtyFinal = if (matrixOn) cellsTotal else qtyPieces
    // نوع النشاط اللي الصنف بيظهر فيه — الصنف بيتختم بنوعه وقت الإنشاء، وده بيتيح تحويله لو اتعمل في النوع الغلط
    var itemType by remember(item?.id) { mutableStateOf(item?.type?.ifBlank { BusinessTypes.effective(store.db.settings) } ?: BusinessTypes.effective(store.db.settings)) }

    fun finish(ni0: Item): Item {
        var ni = ni0
        if (looseOn) ni = ni.copy(unitType = unitType, wastePct = if (isLoose) wastePct.replace(",", ".").toDoubleOrNull() ?: 0.0 else 0.0)
        ni = ni.copy(taxPct = taxTxt.trim().let { if (it.isBlank()) -1.0 else (it.toDoubleOrNull() ?: -1.0) })
        if (deviceAllowed) ni = ni.copy(brand = brandTxt.trim(), modelName = modelTxt.trim(), deviceKind = kindTxt.trim(), specs = camSpecs())
        if (projectAllowed) ni = ni.copy(projectPrice = projP.replace(",", "").toDoubleOrNull() ?: 0.0,
            installPrice = installP.replace(",", "").toDoubleOrNull() ?: 0.0,
            warrantyFrom = warrFrom,
            serviceKind = serviceKind,
            wholePrice = wholeC.replace(",", "").toDoubleOrNull() ?: item?.wholePrice ?: 0.0,
            contractorPrice = contrC.replace(",", "").toDoubleOrNull() ?: 0.0,
            noStock = ni.noStock || serviceKind.isNotBlank())
        ni = ni.copy(mods = parseMods(), type = itemType)
        if (ni != ni0) store.upsertItem(ni)?.let { why -> toast(why) }
        return ni
    }

    val spNow = sale.replace(",", "").toDoubleOrNull() ?: 0.0
    val ppr = (if (packOn && !isLoose) packPrice.replace(",", "").toDoubleOrNull() ?: 0.0 else 0.0)
    val packTooHigh = ppNow > 1 && ppr > 0 && spNow > 0 && ppr > spNow * ppNow + 0.001
    val packBelowCost = ppNow > 1 && ppr > 0 && (buy.replace(",", "").toDoubleOrNull() ?: 0.0) > 0 && ppr < (buy.replace(",", "").toDoubleOrNull() ?: 0.0) - 0.001
    val groups = store.allGroups

    // شاشة كبيرة: الفورم بياخد عرض أوسع وعمودين جنب بعض، عشان مايطولش ويحتاج سكرول على ١٤٤٠×٩٠٠
    val winWDp = with(androidx.compose.ui.platform.LocalDensity.current) {
        androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width.toDp()
    }
    val wideForm = winWDp >= dp(1100)
    val contentW = if (wideForm) dp(880) else dp(560)

    WideAlertDialog(
        width = if (wideForm) 928 else 608,
        onDismissRequest = onClose,
        containerColor = Pal.white,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            Row {
              if (item == null) {
                TextButton(onClick = {
                    val s = sale.replace(",", "").toDoubleOrNull() ?: 0.0
                    val b = if (noStockOn) 0.0 else (buy.replace(",", "").toDoubleOrNull() ?: 0.0) / ppNow
                    if (name.isBlank()) { toast("اكتب اسم الصنف"); return@TextButton }
                    if (s <= 0) { toast("اكتب سعر البيع"); return@TextButton }
                if (packTooHigh) { toast("سعر العلبة أعلى من سعر القطعة × العدد، صحّحه"); return@TextButton }
                    if (packTooHigh) { toast("سعر العلبة أعلى من سعر القطعة × العدد، صحّحه"); return@TextButton }
                    if (item == null && qtyPacks && packOn && !isLoose && ppNow <= 1 && (qty.toIntOrNull() ?: 0) > 0) { toast("اكتب العلبة فيها كام قطعة"); return@TextButton }
                    if (!isLoose && ppNow > 1 && !qtyChosen && (qty.toIntOrNull() ?: 0) > 0) { toast("اختار الكمية علب ولا قطع"); return@TextButton }
                    run {
                    val pbc = if (packOn && !isLoose) packBarcode.trim() else ""
                    if (pbc.isNotBlank() && pbc == barcode.trim()) { toast("باركود العلبة لازم يختلف عن باركود القطعة"); return@TextButton }
                    val byCode = store.barcodeOwner(barcode, item?.id) ?: store.barcodeOwner(pbc, item?.id)
                    if (byCode != null) { val c = if (barcode.isNotBlank() && store.barcodeOwner(barcode, item?.id) != null) barcode.trim() else pbc
                        dupWhat = (if (c == pbc && pbc.isNotBlank() && c != barcode.trim()) "باركود العلبة " else "باركود القطعة ") + c + (if (byCode.packBarcode == c) " متسجل كباركود علبة على:" else " متسجل كباركود قطعة على:")
                        dup = byCode; dupByCode = true; return@TextButton }
                    val nn = pos.data.norm(name)
                    val byName = store.db.items.firstOrNull { !it.archived && it.id != item?.id && pos.data.norm(it.name) == nn }
                    if (byName != null && !dupOk) { dup = byName; dupByCode = false; return@TextButton }
                }
                    finish(store.addItem(name, group.trim().ifBlank { "أخرى" }, s, b, buyDate, (if (noStockOn) 0 else qtyFinal), (if (noStockOn) 0 else (lowIn(lowAt, isLoose) ?: 2)), barcode, ppIn(isLoose || !packOn, perPack), (if (packOn && !isLoose) packPrice.replace(",", "").toDoubleOrNull() ?: 0.0 else 0.0), if (packOn && !isLoose) packBarcode.trim() else "", noStockOn, serialOnSale = serialOn)).also { created ->
                        val tv = tare.replace(",", ".").toDoubleOrNull() ?: 0.0
                        if (tv > 0) store.upsertItem(created.copy(tareG = tv))
                        if (wasteOn && qtyFinal > 0) {
                            val live = store.db.items.firstOrNull { x -> x.id == created.id } ?: created
                            store.recordWaste(live, qtyFinal, "هالك عند الإضافة", by)
                        }
                    }.also { saveCells(it.id) }.also(onCreated)
                    toast(store.lastWriteError() ?: ("اتضاف: $name"))
                    name = ""; sale = ""; buy = ""; qty = "0"; barcode = ""; packBarcode = ""; perPack = ""; packPrice = ""
                }) { Text("حفظ وإضافة تاني", fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.ink) }
              }
            TextButton(onClick = {
                val s = sale.replace(",", "").toDoubleOrNull() ?: 0.0
                val b = if (noStockOn) 0.0 else (buy.replace(",", "").toDoubleOrNull() ?: 0.0) / ppNow
                if (name.isBlank()) { toast("اكتب اسم الصنف"); return@TextButton }
                if (s <= 0) { toast("اكتب سعر البيع"); return@TextButton }
                    if (item == null && qtyPacks && packOn && !isLoose && ppNow <= 1 && (qty.toIntOrNull() ?: 0) > 0) { toast("اكتب العلبة فيها كام قطعة"); return@TextButton }
                run {
                    val pbc = if (packOn && !isLoose) packBarcode.trim() else ""
                    if (pbc.isNotBlank() && pbc == barcode.trim()) { toast("باركود العلبة لازم يختلف عن باركود القطعة"); return@TextButton }
                    val byCode = store.barcodeOwner(barcode, item?.id) ?: store.barcodeOwner(pbc, item?.id)
                    if (byCode != null) { val c = if (barcode.isNotBlank() && store.barcodeOwner(barcode, item?.id) != null) barcode.trim() else pbc
                        dupWhat = (if (c == pbc && pbc.isNotBlank() && c != barcode.trim()) "باركود العلبة " else "باركود القطعة ") + c + (if (byCode.packBarcode == c) " متسجل كباركود علبة على:" else " متسجل كباركود قطعة على:")
                        dup = byCode; dupByCode = true; return@TextButton }
                    val nn = pos.data.norm(name)
                    val byName = store.db.items.firstOrNull { !it.archived && it.id != item?.id && pos.data.norm(it.name) == nn }
                    if (byName != null && !dupOk) { dup = byName; dupByCode = false; return@TextButton }
                }
                val newPp = if (packOn && !isLoose) (perPack.toIntOrNull() ?: 1).coerceAtLeast(1) else 1
                if (item != null && item.perPack > 1 && newPp != item.perPack &&
                    (item.qty != 0 || item.wqty != 0 || store.db.invoices.any { inv -> inv.lines.any { it.itemId == item.id && it.unit > 1 } })) {
                    toast("مينفعش تغيّر عدد القطع في العلبة وفيه مخزون أو فواتير بالعلب. صفّر المخزون بجرد تسوية الأول")
                    perPack = item.perPack.toString(); return@TextButton
                }
                if (item != null && noStockOn && !item.noStock && (item.qty != 0 || item.wqty != 0)) {
                    toast("الصنف عليه مخزون (${item.stockText(item.qty)}). صفّره بجرد تسوية الأول وبعدين علّمه «معمول في المحل»")
                    return@TextButton
                }
                if (item != null && looseOn && unitType != item.unitType && (item.qty != 0 || item.wqty != 0 || store.db.invoices.any { inv -> inv.lines.any { it.itemId == item.id } })) {
                    toast("مينفعش تغيّر نوع الوحدة وفيه مخزون أو فواتير. صفّر المخزون بجرد الأول")
                    unitType = item.unitType; return@TextButton
                }
                if (item == null) {
                    finish(store.addItem(name, group.trim().ifBlank { "أخرى" }, s, b, buyDate, (if (noStockOn) 0 else qtyFinal), (if (noStockOn) 0 else (lowIn(lowAt, isLoose) ?: 2)), barcode, ppIn(isLoose || !packOn, perPack), (if (packOn && !isLoose) packPrice.replace(",", "").toDoubleOrNull() ?: 0.0 else 0.0), if (packOn && !isLoose) packBarcode.trim() else "", noStockOn, serialOnSale = serialOn)).also { created ->
                        val tv = tare.replace(",", ".").toDoubleOrNull() ?: 0.0
                        if (tv > 0) store.upsertItem(created.copy(tareG = tv))
                        if (wasteOn && qtyFinal > 0) {
                            val live = store.db.items.firstOrNull { x -> x.id == created.id } ?: created
                            store.recordWaste(live, qtyFinal, "هالك عند الإضافة", by)
                        }
                    }.also { saveCells(it.id) }.also(onCreated)
                    store.lastWriteError()?.let { toast(it); return@TextButton }
                    toast("اتضاف: $name")
                } else {
                    finish(item.copy(noStock = noStockOn, name = name.trim(), group = group.trim().ifBlank { "أخرى" }, salePrice = if (canPrice) s else item.salePrice, buyPrice = if (noStockOn) 0.0 else (if (canPrice) b else item.buyPrice),
                        buyDate = buyDate, qty = item.qty, lowAt = if (noStockOn) 0 else (lowIn(lowAt, isLoose) ?: item.lowAt), barcode = barcode.trim(), packBarcode = if (packOn && !isLoose) packBarcode.trim() else "",
                        perPack = ppIn(isLoose || !packOn, perPack), packPrice = (if (packOn && !isLoose) packPrice.replace(",", "").toDoubleOrNull() ?: 0.0 else 0.0),
                        unitType = if (pieceOnly) "piece" else if (looseOn) unitType else item.unitType, wastePct = if (isLoose) wastePct.replace(",", ".").toDoubleOrNull() ?: 0.0 else 0.0,
                        needsCompletion = if (s > 0) false else item.needsCompletion,
models = item.models, wholePrice = item.wholePrice, warrantyMonths = item.warrantyMonths, serialOnSale = serialOn, tareG = (tare.replace(",", ".").toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)))
                    saveCells(item.id)
                    toast(store.lastWriteError() ?: ("اتحفظ: $name"))
                }
                onClose()
            }) { Text(if (item == null) "إضافة" else "حفظ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
            }
        },
        dismissButton = {
            Row {
                TextButton(tip = "إلغاء", onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) }
            }
        },
        title = { Text(if (item == null) "صنف جديد" else "تعديل الصنف", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            // جوه نافذة WideAlertDialog اللي هي أصلًا بتعمل سكرول: مينفعش سكرول جوه سكرول (كان بيوقع النافذة)
            Column(Modifier.width(contentW)) {
                @Composable fun lbl(t: String) { Text(t, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body); Spacer(Modifier.height(dp(6))) }
                val unitW = if (unitType == "kg") "كيلو" else "لتر"
                lbl("الاسم")
                BigField(name, { name = it }, "اسم الصنف", Modifier.fillMaxWidth(), height = 58)
                Spacer(Modifier.height(dp(16)))
                if (store.db.settings.taxEnabled) {
                    lbl("ضريبة الصنف ٪ (فاضي = نسبة المحل)")
                    BigField(taxTxt, { taxTxt = it.filter { c -> c.isDigit() || c == '.' }.take(5) }, "نسبة المحل", Modifier.width(dp(240)), height = 58, keyboardNumbers = true)
                    Spacer(Modifier.height(dp(12)))
                }
                lbl("المجموعة")
                BigField(group, { group = it }, "ابحث عن مجموعة أو اكتب اسم جديد", Modifier.fillMaxWidth(), height = 58)
                Spacer(Modifier.height(dp(8)))
                val q = pos.data.norm(group)
                val exact = groups.any { it == group.trim() }
                // الاقتراحات بتظهر بس بعد ما المستخدم يبدأ يكتب
                val shown = if (exact || q.isEmpty()) emptyList() else groups.filter { pos.data.norm(it).contains(q) }.take(8)
                Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    shown.chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            row.forEach { g -> Chip(g, g == group.trim(), { group = g }) }
                        }
                    }
                    if (group.isNotBlank() && !exact)
                        Chip("+ إنشاء مجموعة «${group.trim()}»", false, { group = group.trim() })
                }
                Spacer(Modifier.height(dp(14)))
                lbl("نوع النشاط اللي الصنف بيظهر فيه")
                // المحل نشاط واحد: الاختيار = نشاط المحل + «عام». مفيش قايمة بأنشطة تانية المحل مش بيعملها.
                // لو الصنف قديم ومتسجل بنشاط تاني، بنعرضه بنفسه عشان يبان ويتنقل، مش يتشال من غير ما صاحبه يشوفه.
                val shopType = BusinessTypes.of(BusinessTypes.effective(store.db.settings))
                val typeChoices = buildList {
                    add(shopType)
                    if (shopType.id != "general") add(BusinessTypes.of("general"))
                    if (itemType != shopType.id && itemType != "general") BusinessTypes.all.firstOrNull { it.id == itemType }?.let { add(it) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    typeChoices.forEach { t -> Chip(t.label, itemType == t.id, { itemType = t.id }, Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(dp(8)))
                Text(
                    when {
                        itemType == "general" -> "«عام» = الصنف بيظهر في شاشة البيع في أي نشاط."
                        itemType != shopType.id -> "الصنف متسجل على نشاط تاني، فمش بيظهر في شاشة البيع هنا. دوس على «${shopType.label}» عشان يرجع يتباع."
                        else -> "الصنف بيتسجل على نشاط المحل: ${shopType.label}."
                    },
                    color = if (itemType != shopType.id && itemType != "general") Pal.amber else Pal.ink2,
                    fontSize = fs(14), fontWeight = if (itemType != shopType.id && itemType != "general") FontWeight.Bold else FontWeight.Normal,
                    fontFamily = Body)
                if (looseOn && !clothesShop) {
                    Spacer(Modifier.height(dp(16)))
                    lbl("نوع الوحدة")
                    val allowedUnits = BusinessTypes.unitsOf(store.db.settings)
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        Chip("قطعة", unitType == "piece", { unitType = "piece" })
                        if ("kg" in allowedUnits) Chip("كيلو (وزن)", unitType == "kg", { unitType = "kg" })
                        if ("l" in allowedUnits) Chip("لتر (سائل)", unitType == "l", { unitType = "l" })
                        if ("m" in allowedUnits) Chip("متر", unitType == "m", { unitType = "m" })
                        if (allowedUnits.size == 1) Text("نوع المحل ده بالقطعة بس — مفيش كيلو ولا لتر ولا متر", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    }
                }
                if (!isLoose && packsAllowed) {
                    Spacer(Modifier.height(dp(16)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                        Chip("بيتباع علب / كراتين", packOn, { packOn = !packOn })
                        Text(if (packOn) "شغّال" else "مقفول", color = if (packOn) Pal.tealDeep else Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                    if (packOn) {
                        Spacer(Modifier.height(dp(12)))
                        lbl("عدد القطع في العلبة")
                        BigField(perPack, { perPack = it.filter { c -> c.isDigit() } }, "مثلًا 12", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                    }
                }
                if (sizesAllowed) {
                    Spacer(Modifier.height(dp(16)))
                    lbl("المقاسات")
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        sizeDefaults.forEach { s ->
                            Chip(s, pickedSizes.contains(s), { pickedSizes = if (pickedSizes.contains(s)) pickedSizes - s else pickedSizes + s })
                        }
                    }
                    Spacer(Modifier.height(dp(8)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        if (addingSize) {
                            BigField(newSizeTxt, { newSizeTxt = it }, "مقاس حر (38، 40…)", Modifier.width(dp(170)), height = 48, textSize = 17)
                            PrimaryBtn("أضف", {
                                val v = newSizeTxt.trim()
                                if (v.isNotBlank() && !pickedSizes.contains(v)) pickedSizes = pickedSizes + v
                                newSizeTxt = ""; addingSize = false
                            }, Modifier.width(dp(90)), height = 48)
                        } else GhostBtn("+ مقاس", { addingSize = true }, Modifier.width(dp(110)), height = 44)
                        Text(if (pickedSizes.isEmpty()) "من غير مقاسات — بيتبيع زي الصنف العادي" else "" + pickedSizes.size + " مقاس مختار", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    }
                    Spacer(Modifier.height(dp(14)))
                    lbl("الألوان")
                    if (recentColors.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        recentColors.forEach { c ->
                            Chip(c, pickedColors.contains(c), { pickedColors = if (pickedColors.contains(c)) pickedColors - c else pickedColors + c })
                        }
                    }
                    if (recentColors.isNotEmpty()) Spacer(Modifier.height(dp(8)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                        if (addingColor) {
                            BigField(newColorTxt, { newColorTxt = it }, "لون جديد", Modifier.width(dp(150)), height = 48, textSize = 17)
                            PrimaryBtn("أضف", {
                                val v = newColorTxt.trim()
                                if (v.isNotBlank() && !pickedColors.contains(v)) pickedColors = pickedColors + v
                                newColorTxt = ""; addingColor = false
                            }, Modifier.width(dp(90)), height = 48)
                        } else GhostBtn("+ لون", { addingColor = true }, Modifier.width(dp(100)), height = 44)
                        Text(if (pickedColors.isEmpty()) "من غير ألوان — لون واحد افتراضي" else "" + pickedColors.size + " لون مختار", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    }
                    if (suggestOn) {
                        Spacer(Modifier.height(dp(12)))
                        // النسب على المقاسات المختارة بس، ومجموعها ١٠٠٫٠٪ بالظبط: أكبر البواقي الكسرية على الأعشار — العرض بس، حساب الوحدات ما اتغيّرش
                        val selShares = pickedSizes.map { s -> groupSales[s] ?: 0 }
                        val selTotal = selShares.sum()
                        val exactTenths = if (selTotal <= 0) pickedSizes.map { 1000.0 / pickedSizes.size }
                                          else selShares.map { sh -> sh.toDouble() * 1000.0 / selTotal }
                        val tenths = exactTenths.map { Math.floor(it).toInt() }.toMutableList()
                        var pctLeft = 1000 - tenths.sum()
                        val pctOrder = exactTenths.indices.sortedByDescending { i -> exactTenths[i] - Math.floor(exactTenths[i]) }
                        var pIdx = 0
                        while (pctLeft > 0 && pctOrder.isNotEmpty()) {
                            val at = pctOrder[pIdx % pctOrder.size]
                            tenths[at] = tenths[at] + 1; pctLeft--; pIdx++
                        }
                        val pct = pickedSizes.mapIndexed { i, s -> s + " " + (tenths[i] / 10.0) + "%" }.joinToString(" · ")
                        Text("اللي بيتباع عندك في القسم ده: " + pct, color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                        Text(
                            if (effColors.size == 1) "التوزيع على المقاسات بس — تقدر تعدّل بعده."
                            else "التوزيع على المقاسات بس — خانات الألوان بتتكتب بالإيد.",
                            color = Pal.ink2, fontSize = fs(13), fontFamily = Body
                        )
                        Spacer(Modifier.height(dp(6)))
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                            BigField(distTotal, { distTotal = it.filter { c -> c.isDigit() } }, "الإجمالي", Modifier.width(dp(150)), height = 48, keyboardNumbers = true, textSize = 18)
                            // الزرار بيظهر مع أي عدد ألوان: التوزيع على المقاسات بس، وخانات الألوان بتتساب زي ما هي
                            PrimaryBtn("وزّع", { distAsk = distTotal.toIntOrNull() ?: 0 }, Modifier.width(dp(110)), height = 48)
                        }
                        if (distAsk > 0) WideAlertDialog(
                            onDismissRequest = { distAsk = 0 },
                            width = 560,
                            confirmButton = { TextButton(tip = "تأكيد التوزيع", onClick = { distribute(distAsk); distAsk = 0 }) { Text("وزّع", color = Pal.tealDeep, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body) } },
                            dismissButton = { TextButton(tip = "إلغاء", onClick = { distAsk = 0 }) { Text("إلغاء", color = Pal.ink2, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body) } },
                            title = { Text("توزيع المقاسات", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
                            text = { Text("هيتوزّع $distAsk قطعة على المقاسات حسب مبيعات القسم. خانات الألوان مش هتتغير. تحب نكمل؟", color = Pal.ink, fontSize = fs(18), fontFamily = Body) }
                        )
                    }
                    if (matrixOn) {
                        Spacer(Modifier.height(dp(14)))
                        lbl("الكميات — صف لكل مقاس وعمود لكل لون")
                        VariantGrid(
                            sizes = pickedSizes,
                            colors = effColors,
                            cell = { sz2, cl2 -> cellQty[sz2 + "|" + cl2] ?: "" },
                            onCell = { sz2, cl2, v -> cellQty = cellQty + ((sz2 + "|" + cl2) to v.filter { ch -> ch.isDigit() }) },
                            onRemoveSize = { sz2 ->
                                val used = effColors.sumOf { cl2 -> cellInt(sz2, cl2) }
                                if (used > 0) toast("مقاس " + sz2 + " فيه " + used + " قطعة — صفّره أو انقلهم الأول")
                                else { pickedSizes = pickedSizes - sz2; cellQty = cellQty.filterKeys { k -> !k.startsWith(sz2 + "|") } }
                            },
                            onRemoveColor = { cl2 ->
                                val used = pickedSizes.sumOf { sz2 -> cellInt(sz2, cl2) }
                                if (used > 0) toast("اللون " + cl2 + " فيه " + used + " قطعة — صفّره أو انقلهم الأول")
                                else { pickedColors = pickedColors - cl2; cellQty = cellQty.filterKeys { k -> !k.endsWith("|" + cl2) } }
                            },
                            total = cellsTotal,
                            sizeTotals = pickedSizes.associateWith { sz2 -> effColors.sumOf { cl2 -> cellInt(sz2, cl2) } },
                            colorTotals = effColors.associateWith { cl2 -> pickedSizes.sumOf { sz2 -> cellInt(sz2, cl2) } }
                        )
                    } else if (pickedSizes.isNotEmpty()) {
                        Spacer(Modifier.height(dp(6)))
                        Text("مقاس واحد ولون واحد = خانة كمية واحدة عادية تحت.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    }
                }
                if (madeInShopAllowed || noStockOn) {
                    Spacer(Modifier.height(dp(16)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(checked = noStockOn
    , onCheckedChange = { on -> noStockOn = on; if (on) { buy = ""; qty = "0"; lowAt = "0" } }, modifier = Modifier.graphicsLayer(scaleX = 1.3f, scaleY = 1.3f))
                        Column {
                            Text("معمول في المحل — مش بيتخصم من المخزون", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text("زي الشاي والقهوة والكركديه: بيتبيع بسعره وبيظهر في التقارير، ومش بينقص من المخزون.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                        }
                    }
                }
                if (item == null) {
                    Spacer(Modifier.height(dp(16)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(checked = wasteOn
    , onCheckedChange = { wasteOn = it }, modifier = Modifier.graphicsLayer(scaleX = 1.3f, scaleY = 1.3f))
                        Column {
                            Text("هالك — بضاعة تالفة", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text("الكمية اللي هتدخل هتتسجل هالك باسمك في سجل الهالك، والصنف هيبدأ من غير رصيد.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                        }
                    }
                }
                Spacer(Modifier.height(dp(16)))
                lbl("وزن التارة (جرام)")
                BigField(tare, { v -> tare = v.filter { c -> c.isDigit() || c == '.' }.take(6) }, "0", Modifier.width(dp(240)), height = 54, keyboardNumbers = true)
                Text("وزن العلبة الفارغة اللي بيتخصم من الوزن عند البيع بالكيلو.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                // الخانة اللي شاشة البيع بتقراها: صنف عليه العلامة دي مايتباعش من غير سيريال
                if (BusinessTypes.hasField(store.db.settings, "serials")) {
                    Spacer(Modifier.height(dp(16)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(checked = serialOn
    , onCheckedChange = { on -> serialOn = on }, modifier = Modifier.graphicsLayer(scaleX = 1.3f, scaleY = 1.3f))
                        Column {
                            Text("بيتطلب سيريال عند البيع", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text("شاشة البيع مش هتقبل الصنف ده من غير سيريال، والسيريال بيتسجل في سجل السيريالات مع الضمان.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                        }
                    }
                }
                // معمول في المحل: مفيش سعر شراء أصلاً — البضاعة الخام هي اللي بتتشرى وتتفكك، والصنف بيتصنع منها
                if (!noStockOn) {
                    Spacer(Modifier.height(dp(16)))
                    lbl(if (isLoose) "سعر الشراء لكل $unitW (ج.م)" else if (ppNow > 1) "سعر شراء العلبة - الجملة (ج.م)" else "سعر الشراء (ج.م)")
                    BigField(buy, { buy = it }, "0", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                    if (ppNow > 1) {
                        val bp = buy.replace(",", "").toDoubleOrNull() ?: 0.0
                        if (bp > 0) Text("تكلفة القطعة = ${money(bp / ppNow)} ج.م (العلبة ${money(bp)} ÷ $ppNow)", color = Pal.ink, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                }
                Spacer(Modifier.height(dp(16)))
                lbl(if (isLoose) "سعر البيع لكل $unitW (ج.م)" else if (ppNow > 1) "سعر بيع القطعة (ج.م)" else "سعر البيع (ج.م)")
                BigField(sale, { sale = it }, "0", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                if (ppNow > 1) {
                    Spacer(Modifier.height(dp(16)))
                    lbl("سعر بيع العلبة (اختياري)")
                    BigField(packPrice, { packPrice = it }, "مثلًا ${money(spNow * ppNow)}", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                    Text("لو فاضي: سعر القطعة × $ppNow = ${money(spNow * ppNow)} ج.م", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                    if (packTooHigh) Text("⛔ سعر العلبة ${money(ppr)} أعلى من سعر القطعة × $ppNow = ${money(spNow * ppNow)}. مينفعش يتحفظ.", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    if (packBelowCost) Text("⚠ سعر بيع العلبة أقل من سعر شراءها (هتبيع بخسارة).", color = Pal.amber, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                if (deviceAllowed) {
                    Spacer(Modifier.height(dp(16)))
                    lbl("بيانات الجهاز")
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                        Column(Modifier.weight(1f)) {
                            lbl("الماركة")
                            BigField(brandTxt, { brandTxt = it }, "مثلًا Hikvision", Modifier.fillMaxWidth(), height = 58)
                        }
                        Column(Modifier.weight(1f)) {
                            lbl("الموديل")
                            BigField(modelTxt, { modelTxt = it }, "مثلًا DS-2CE16", Modifier.fillMaxWidth(), height = 58)
                        }
                    }
                    Spacer(Modifier.height(dp(10)))
                    lbl("نوع الجهاز")
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        listOf("كاميرا", "DVR", "NVR", "إكسسوار", "هارد", "سويتش", "كابل").forEach { k ->
                            Chip(k, kindTxt == k, { kindTxt = if (kindTxt == k) "" else k })
                        }
                    }
                    Spacer(Modifier.height(dp(10)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                        Column(Modifier.weight(1f)) {
                            lbl("الدقة")
                            BigField(resTxt, { resTxt = it }, "مثلًا 2 ميجا / 5MP", Modifier.fillMaxWidth(), height = 58)
                        }
                        Column(Modifier.weight(1f)) {
                            lbl("رؤية ليلية")
                            BigField(nightTxt, { nightTxt = it }, "مثلًا 30 متر", Modifier.fillMaxWidth(), height = 58)
                        }
                    }
                    Spacer(Modifier.height(dp(10)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                        Column(Modifier.weight(1f)) {
                            lbl("القنوات (لأجهزة التسجيل)")
                            BigField(chTxt, { chTxt = it }, "مثلًا 8", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                        }
                        Column(Modifier.weight(1f)) {
                            lbl("سعة الهارد")
                            BigField(hddTxt, { hddTxt = it }, "مثلًا 1 تيرا", Modifier.fillMaxWidth(), height = 58)
                        }
                    }
                    Spacer(Modifier.height(dp(10)))
                    if (wideForm) {
                        // عرض كبير: مدة الضمان وبداية الضمان جنب بعض، والاختيارين بيبانوا بنصهم الكامل
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                            Column(Modifier.weight(1f)) {
                                lbl("مدة الضمان (بالشهور)")
                                BigField(warr, { warr = it.filter { c -> c.isDigit() }.take(3) }, "مثلًا 12", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                            }
                            Column(Modifier.weight(1f)) {
                                lbl("بداية الضمان")
                                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                                    Chip("من تاريخ التركيب", warrFrom == "install", { warrFrom = if (warrFrom == "install") "" else "install" })
                                    Chip("من تاريخ البيع", warrFrom == "sale", { warrFrom = if (warrFrom == "sale") "" else "sale" })
                                }
                            }
                        }
                    } else {
                        // عرض صغير: كل حاجة سطر لوحدها — الاختيار مابيتقصّش لـ«...»
                        lbl("مدة الضمان (بالشهور)")
                        BigField(warr, { warr = it.filter { c -> c.isDigit() }.take(3) }, "مثلًا 12", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                        Spacer(Modifier.height(dp(10)))
                        lbl("بداية الضمان")
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                            Chip("من تاريخ التركيب", warrFrom == "install", { warrFrom = if (warrFrom == "install") "" else "install" })
                            Chip("من تاريخ البيع", warrFrom == "sale", { warrFrom = if (warrFrom == "sale") "" else "sale" })
                        }
                    }
                    Spacer(Modifier.height(dp(6)))
                    Text("الضمان بيتسجل على السيريال، مش على الصنف — والبداية بتتحدد من هنا.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                }
                if (projectAllowed) {
                    Spacer(Modifier.height(dp(16)))
                    lbl("سعر شريحة المشروع (ج.م) — اختياري")
                    BigField(projP, { projP = it.filter { c -> c.isDigit() || c == '.' } }, "سيبه فاضي لو مفيش شريحة مشروع", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                    val buyNow = buy.replace(",", "").toDoubleOrNull() ?: 0.0
                    val projNow = projP.replace(",", "").toDoubleOrNull() ?: 0.0
                    if (by.maySeeManagerFigures && buyNow > 0 && spNow > 0) {
                        val mg = spNow - buyNow
                        val pct = Math.round(mg / spNow * 1000.0) / 10.0
                        Text("هامش التجزئة: ${money(mg)} ج.م (" + pct + "%) — سعر البيع ${money(spNow)} − التزويد ${money(buyNow)}", color = if (mg < 0) Pal.red else Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                    if (by.maySeeManagerFigures && buyNow > 0 && projNow > 0) {
                        val pmg = projNow - buyNow
                        val ppct = Math.round(pmg / projNow * 1000.0) / 10.0
                        Text("هامش شريحة المشروع: ${money(pmg)} ج.م (" + ppct + "%) — سعر المشروع ${money(projNow)} − التزويد ${money(buyNow)}", color = if (pmg < 0) Pal.red else Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                    }
                    Spacer(Modifier.height(dp(14)))
                    lbl("شرائح السعر الأربعة (فاضي = سعر البيع)")
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(12))) {
                        Column(Modifier.weight(1f)) {
                            lbl("جملة")
                            BigField(wholeC, { wholeC = it.filter { c -> c.isDigit() || c == '.' } }, money(spNow), Modifier.fillMaxWidth(), height = 56, keyboardNumbers = true)
                        }
                        Column(Modifier.weight(1f)) {
                            lbl("مقاول")
                            BigField(contrC, { contrC = it.filter { c -> c.isDigit() || c == '.' } }, money(spNow), Modifier.fillMaxWidth(), height = 56, keyboardNumbers = true)
                        }
                    }
                    Spacer(Modifier.height(dp(10)))
                    lbl("سعر التركيب (ج.م) — سطر لوحده في الفاتورة")
                    BigField(installP, { installP = it.filter { c -> c.isDigit() || c == '.' } }, "فاضي = مفيش تركيب في الفاتورة", Modifier.fillMaxWidth(), height = 56, keyboardNumbers = true)
                    Spacer(Modifier.height(dp(10)))
                    lbl("صنف خدمة (من غير مخزون)")
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        listOf("تركيب", "صيانة", "تصوير").forEach { k ->
                            Chip(k, serviceKind == k, { serviceKind = if (serviceKind == k) "" else k })
                        }
                        Chip("مش صنف خدمة", serviceKind.isBlank(), { serviceKind = "" })
                    }
                    if (serviceKind.isNotBlank()) Text("الصنف ده بيتباع من غير مخزون، وبيدخل على أمر الشغل.", color = Pal.tealDeep, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
                Spacer(Modifier.height(dp(16)))
                if (noStockOn) {
                    // مفيش كمية ولا تنبيه مخزون على صنف معمول في المحل
                    Text("الصنف ده مابيتخزنش: بيتصنع من البضاعة الخام اللي بتتسجل في «استلام بضاعة» بوسم كافيه.", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                } else if (item == null && matrixOn) {
                    lbl("الكمية (من الجدول فوق)")
                    Text("الإجمالي: " + cellsTotal + " قطعة — بيتحسب من خانات المقاسات والألوان.", color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                } else if (item == null) {
                    lbl(if (isLoose) "الكمية بال$unitW" else if (ppNow > 1) "الكمية" else "الكمية (قطع)")
                    if (ppNow > 1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
                            Chip("علبة", qtyPacks, { qtyPacks = true; qtyChosen = true })
                            Chip("قطعة", !qtyPacks, { qtyPacks = false; qtyChosen = true })
                        }
                        Spacer(Modifier.height(dp(8)))
                    }
                    BigField(qty, { qty = it.filter { c -> c.isDigit() || (isLoose && (c == '.' || c == ',')) } }, "0", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                    if (ppNow > 1) Text("= $qtyPieces قطعة (" + item0Text(qtyPieces, ppNow) + ")", color = Pal.ink, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                } else {
                    lbl("الكمية الموجودة")
                    Pill(item.stockText(item.qty), Pal.ink, Pal.sand)
                    Text("الكمية بتتغير من «استلام بضاعة» أو الجرد بس.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                }
                if (!noStockOn) {
                    Spacer(Modifier.height(dp(16)))
                    lbl("تنبيه لما الكمية توصل")
                    BigField(lowAt, { lowAt = it.filter { c -> c.isDigit() || c == '.' } }, "2", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                }
                Spacer(Modifier.height(dp(18)))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.sand).clickable { more = !more }.padding(dp(14)), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("خيارات إضافية (باركود، تاريخ الشراء" + (if (isLoose) "، الهالك" else "") + ")", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Text(if (more) "▲" else "▼", color = Pal.ink, fontSize = fs(17), fontFamily = Body)
                }
                if (more) {
                    Spacer(Modifier.height(dp(14)))
                    lbl(if (packOn && !isLoose) "باركود القطعة (اقراه بالسكانر أو اكتبه)" else "الباركود (اقراه بالسكانر أو اكتبه)")
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                        BigField(barcode, { barcode = it.filter { c -> !c.isWhitespace() } }, "اسكان الباركود هنا", Modifier.weight(1f), height = 58, keyboardNumbers = true, onEnter = {})
                        GhostBtn(if (barcode.isBlank()) "إنشاء باركود" else "طباعة ملصق", {
                            if (barcode.isBlank()) barcode = store.generateBarcode()
                            if (name.isBlank() || (sale.replace(",", "").toDoubleOrNull() ?: 0.0) <= 0) toast("اكتب الاسم وسعر البيع الأول عشان الملصق")
                            else showLabel = true
                        }, Modifier.width(dp(190)), height = 58)
                    }
                    if (barcode.isNotBlank() && !pos.print.Label.isEan13(barcode))
                        Text("الملصق بيتطبع بشكل أحسن مع باركود EAN-13 (13 رقم). تقدر تمسحه وتعمل «إنشاء باركود».", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                    if (packOn && !isLoose) {
                        Spacer(Modifier.height(dp(14)))
                        lbl("باركود العلبة / الكرتونة (لو ليها باركود لوحدها)")
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(10)), verticalAlignment = Alignment.CenterVertically) {
                            BigField(packBarcode, { packBarcode = it.filter { c -> !c.isWhitespace() } }, "اسكان باركود العلبة هنا", Modifier.weight(1f), height = 58, keyboardNumbers = true, onEnter = {})
                            if (packBarcode.isBlank()) GhostBtn("إنشاء باركود", { packBarcode = store.generateBarcode() }, Modifier.width(dp(190)), height = 58)
                        }
                        Text("سكان العلبة في البيع بيضيف علبة بسعر العلبة، وسكان القطعة بيضيف قطعة.", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                    }
                if (modsAllowed) {
                        Spacer(Modifier.height(dp(14)))
                        lbl("إضافات على الصنف (اختياري)")
                        BigField(modsTxt, { modsTxt = it }, "سكر زيادة، حليب: 5، بدون بصل", Modifier.fillMaxWidth(), height = 58)
                        Text("بفاصلة بين كل إضافة، والسعر بعد نقطتين (من غير سعر = مجانًا). بتظهر للكاشير وقت البيع وتتطبع على الفاتورة وبرقية المطبخ.",
                            color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                        // سعر مش مفهوم أو فاصلة غامضة = ملاحظة ظاهرة، مش صفر صامت
                        val modsNotes = modsTextNotes(modsTxt)
                        if (modsNotes.isNotEmpty()) Text(modsNotes.first(), color = Pal.red, fontSize = fs(14), fontWeight = FontWeight.Bold, fontFamily = Body)
                        val mp = parseMods()
                        if (mp.isNotEmpty()) {
                            Spacer(Modifier.height(dp(8)))
                            Column(verticalArrangement = Arrangement.spacedBy(dp(6))) {
                                mp.chunked(3).forEach { row ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                                        row.forEach { m -> Chip(m.name + (if (m.price > 0) " +" + money(m.price) else ""), false, { }) }
                                    }
                                }
                            }
                        }
                }
                    Spacer(Modifier.height(dp(14)))
                    lbl("تاريخ الشراء")
                    BigField(fmtDate(buyDate), { buyDate = toIsoDate(it) }, "28-11-2026", Modifier.fillMaxWidth(), height = 58)
                    if (isLoose) {
                        Spacer(Modifier.height(dp(14)))
                        lbl("نسبة الهالك المتوقعة % (بتتسجل تلقائي مع كل بيع)")
                        BigField(wastePct, { wastePct = it.filter { c -> c.isDigit() || c == '.' }.take(5) }, "مثلًا 5", Modifier.fillMaxWidth(), height = 58, keyboardNumbers = true)
                    }
                }
                if (item != null && canDelete) {
                    Spacer(Modifier.height(dp(60)))
                    Box(
                        Modifier.fillMaxWidth(0.5f).clip(RoundedCornerShape(dp(12)))
                            .background(Pal.redSoft)
                            .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.red), RoundedCornerShape(dp(12)))
                            .clickable { confirmDelete = true }.padding(vertical = dp(13)),
                        contentAlignment = Alignment.Center
                    ) { Text("مسح الصنف", color = Pal.red, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body) }
                }
            }
        }
    )

    dup?.let { d ->
        WideAlertDialog(
            width = 448,
            onDismissRequest = { dup = null },
            containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            title = { Text(if (dupByCode) "الباركود ده مستخدم قبل كده" else "الصنف ده موجود بالفعل", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                    if (dupByCode) Text(dupWhat, color = Pal.red, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Text(d.name, color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Body)
                    Text((if (store.showGroups) "${d.group} · " else "") + d.code + (if (d.barcode.isNotBlank()) " · قطعة ${d.barcode}" else "") + (if (d.packBarcode.isNotBlank()) " · علبة ${d.packBarcode}" else ""), color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    Text("الموجود: " + d.stockText(d.qty) + " · البيع " + money(d.salePrice) + " ج.م", color = Pal.ink, fontSize = fs(18), fontFamily = Body)
                    Text(if (dupByCode) "الباركود لازم يكون لصنف واحد بس. افتح الصنف الموجود أو غيّر الباركود." else "لو دي بضاعة جديدة من نفس الصنف، افتحه وزوّد الكمية من «استلام بضاعة» (أو زرار +). ماتضيفوش مرتين.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                }
            },
            confirmButton = { TextButton(tip = "افتح الصنف الموجود", onClick = { dup = null; onOpenExisting(d) }) { Text("افتح الصنف الموجود", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
            dismissButton = {
                Row {
                    if (!dupByCode && onAddStock != null) TextButton(tip = "زوّد كميته دلوقتي", onClick = { dup = null; onAddStock(d) }) { Text("زوّد كميته دلوقتي", fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
                    TextButton(tip = "رجوع وتعديل الاسم", onClick = { dup = null }) { Text("رجوع وتعديل الاسم", fontSize = fs(17), fontFamily = Body) }
                    if (!dupByCode) TextButton(tip = "ضيفه صنف منفصل", onClick = { dup = null; dupOk = true; toast("تمام، دوس «إضافة» تاني لو عاوزه صنف منفصل") }) { Text("ضيفه صنف منفصل", fontSize = fs(17), fontFamily = Body, color = Pal.red) }
                }
            }
        )
    }

    if (showLabel) LabelDialog(store, name.trim(), sale.replace(",", "").toDoubleOrNull() ?: 0.0, barcode, onClose = { showLabel = false }, toast = toast)

    if (confirmDelete && item != null) {
        WideAlertDialog(
            width = 448,
            onDismissRequest = { confirmDelete = false },
            containerColor = Pal.white,
            titleContentColor = Pal.ink,
            textContentColor = Pal.ink,
            confirmButton = {
                TextButton(tip = "امسح", onClick = {
                    val e = store.deleteItem(item.id, by)
                    confirmDelete = false
                    if (e == null) { onClose(); toast("اتمسح: ${item.name}") } else toast(e)
                }) {
                    Text("امسح", fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red)
                }
            },
            dismissButton = { TextButton(tip = "إلغاء", onClick = { confirmDelete = false }) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
            title = { Text("مسح الصنف؟", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = { Text("هيتشال من المخزون ومش هيظهر في البيع. الفواتير القديمة مش هتتأثر.", fontSize = fs(18), fontFamily = Body) }
        )
    }
}


@Composable
fun LabelDialog(store: Store, name: String, price: Double, code: String, onClose: () -> Unit, toast: (String) -> Unit) {
    val labelMm = store.db.settings.labelMm
    val img = remember(name, price, code, labelMm) {
        pos.print.Label.widthMm = labelMm.toDouble()      // مقاس الليبل من الإعدادات (للمدير)
        pos.print.Label.render(name, price, code)
    }
    val bytes = remember(img) { pos.print.Receipt.toPngBytes(img) }
    val bmp = remember(bytes) { org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap() }
    WideAlertDialog(
        width = 448,
        onDismissRequest = onClose,
        containerColor = Pal.sand,
        titleContentColor = Pal.ink,
        textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "طباعة الملصق", onClick = { Thread { pos.print.Printers.print(img, store.db.settings, label = true)?.let { toast(it) } }.start() }) {
                Text("طباعة الملصق", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep)
            }
        },
        dismissButton = { TextButton(tip = "إغلاق", onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("ملصق الباركود", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.border(BorderStroke(dp(1.5f), Pal.hair)).background(Color.White)) {
                    Image(bitmap = bmp, contentDescription = null, modifier = Modifier.width(dp(400)))
                }
                Spacer(Modifier.height(dp(10)))
                Text("المقاس ${pos.print.Label.widthMm.toInt()}×${pos.print.Label.heightMm.toInt()} مم. الباركود اتحفظ مع الصنف أول ما تدوس حفظ.",
                    color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
        }
    )
}

/** طبقات التكلفة FIFO لصنف: كل استلام بطبقة، الباقي في كل طبقة، وتعديل سعر الطبقة (مدير بس، بيأثر على البيع الجاي) */
@Composable
private fun LayersDialog(store: Store, user: User?, item: Item, onClose: () -> Unit, toast: (String) -> Unit) {
    var edits by remember { mutableStateOf(mapOf<Long, String>()) }
    val layers = store.layersOf(item.id)
    WideAlertDialog(width = 608, 
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(tip = "تمام", onClick = onClose) { Text("تمام", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
        title = { Text("طبقات التكلفة: ${item.name}", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            ScrollCol(Modifier.width(dp(560)).heightIn(max = dp(440)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("كل استلام بيضيف طبقة بسعر شرائها، والبيع بينزل من الأقدم الأول (المحل من طبقات المحل والمخزن من طبقات المخزن). لو سعر طبقة اتسجل غلط صلّحه هنا — التعديل بيأثر على البيع اللي جاي منها بس.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                if (layers.isEmpty()) Text("مفيش طبقات ليها باقي للصنف ده.", color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                layers.forEach { l ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(10))).background(Pal.sand).padding(horizontal = dp(12), vertical = dp(8)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                        Column(Modifier.weight(1f)) {
                            Text(fmtDate(l.ts.take(10)) + " · " + (if (l.place == "wh") "المخزن" else "المحل"), color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body)
                            Text("باقي ${item.stockText(l.qtyLeft)} من ${item.stockText(l.qtyInit)}", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                        }
                        BigField(edits[l.id] ?: money(l.cost).replace(",", ""), { v -> edits = edits + (l.id to v.filter { c -> c.isDigit() || c == '.' }) }, "سعر ال${item.unitWord}", Modifier.width(dp(120)), height = 48, keyboardNumbers = true)
                        GhostBtn("حفظ", {
                            val v = (edits[l.id] ?: "").toDoubleOrNull()
                            if (v == null || v < 0) toast("اكتب سعر صحيح الأول")
                            else if (store.setLayerCost(l.id, v, user)) { toast("اتحفظ سعر الطبقة"); edits = edits - l.id } else toast("مفيش صلاحية تعديل سعر الطبقة — كلم المدير")
                        }, Modifier.width(dp(70)), height = 44)
                    }
                }
            }
        }
    )
}

@Composable
private fun MoveDialog(store: Store, user: User?, item: Item, onClose: () -> Unit, toast: (String) -> Unit) {
    val live = store.db.items.firstOrNull { it.id == item.id } ?: item
    val hasVan = store.db.items.any { it.vqty > 0 } || true
    var n by remember { mutableStateOf("") }
    var packs by remember { mutableStateOf(live.hasPack) }
    val places = listOf("shop", "wh", "van")
    var from by remember { mutableStateOf(if (store.showsWarehouse) "wh" else "shop") }
    var to by remember { mutableStateOf(if (store.showsWarehouse) "shop" else "van") }
    if (to == from) to = places.first { it != from }
    val unit = if (packs && live.hasPack) live.perPack else 1
    val k = (n.toIntOrNull() ?: 0) * unit
    val have = store.qtyAt(live, from)
    WideAlertDialog(
        width = 520,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "انقل", onClick = {
                val err = store.vanTransfer(live.id, k, from, to, user)
                if (err != null) { toast(err); return@TextButton }
                toast("اتنقل " + (if (unit > 1) "${k / unit} علبة = $k" else "$k") + " من " + store.placeName(from) + " لـ " + store.placeName(to))
                onClose()
            }) { Text("انقل", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("نقل بضاعة: ${live.name}", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(470))) {
                Text("المحل ${live.stockText(live.qty)} · المخزن ${live.stockText(live.wqty)}" + (if (hasVan) " · العربية ${live.stockText(live.vqty)}" else ""),
                    color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                Spacer(Modifier.height(dp(12)))
                Text("من", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    places.forEach { pl -> Chip(store.placeName(pl), from == pl, { from = pl; if (to == pl) to = places.first { it != pl } }) }
                }
                Spacer(Modifier.height(dp(10)))
                Text("إلى", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    places.forEach { pl -> if (pl != from) Chip(store.placeName(pl), to == pl, { to = pl }) }
                }
                Spacer(Modifier.height(dp(12)))
                if (live.hasPack) Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    Chip("علب", packs, { packs = true }); Chip("قطع", !packs, { packs = false })
                }
                Spacer(Modifier.height(dp(8)))
                Text(if (packs && live.hasPack) "كام علبة هتنقل؟" else "كام " + if (live.scale > 1) live.unitWord else "قطعة" + " هتنقل؟", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(6)))
                BigField(n, { n = it.filter { c -> c.isDigit() }.take(5) }, "0", Modifier.fillMaxWidth(), height = 60, keyboardNumbers = true)
                if (unit > 1 && k > 0) Text("$k قطعة هتتشال من " + store.placeName(from) + " وتتضاف لـ " + store.placeName(to), color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                if (k > have) Text(store.placeName(from) + " فيه " + live.stockText(have) + " بس.", color = Pal.red, fontSize = fs(15), fontFamily = Body)
            }
        }
    )
}

@Composable
private fun WasteDialog(store: Store, user: User?, item: Item, onClose: () -> Unit, toast: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("تلف") }
    val reasons = listOf("تلف", "انسكاب", "انتهاء صلاحية", "فرق وزن") + (if (item.rollSize > 0) listOf("فاقد لفة") else emptyList())
    val qv = if (item.loose) parseQ(q, item.scale) ?: 0 else (q.toIntOrNull() ?: 0)
    WideAlertDialog(
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "سجّل الهالك", onClick = {
                val err = store.recordWaste(item, qv, reason, user)
                if (err != null) toast(err) else { toast("اتسجل هالك: ${item.name} ${item.stockText(qv)}"); onClose() }
            }) { Text("سجّل الهالك", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.red) }
        },
        dismissButton = { TextButton(tip = "إلغاء", onClick = onClose) { Text("إلغاء", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text("هالك / تلف: ${item.name}", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column {
                Text("الموجود ${item.stockText(item.qty)}" + (if (item.wastePct > 0) " · المتوقع ${item.wastePct}% بيتسجل تلقائي مع البيع، سجّل هنا اللي زيادة بس" else ""), color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(10)))
                BigField(q, { q = it.filter { c -> c.isDigit() || (item.loose && (c == '.' || c == ',')) }.take(8) }, if (item.loose) "الكمية بال${item.unitWord} مثلًا 0.5" else "الكمية بالقطع", Modifier.fillMaxWidth(), height = 62, keyboardNumbers = true)
                Spacer(Modifier.height(dp(10)))
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) { reasons.forEach { r -> Chip(r, reason == r, { reason = r }) } }
                if (qv > 0) { Spacer(Modifier.height(dp(10))); Text("قيمة الهالك ${money(item.buyPrice * qv / item.scale)} ج.م بسعر الشراء", color = Pal.red, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body) }
            }
        }
    )
}

private fun lowIn(t: String, loose: Boolean): Int? = if (loose) parseQ(t, 1000) else t.toIntOrNull()

private fun item0Text(pieces: Int, pp: Int): String = Item(id = "", name = "", perPack = pp).stockText(pieces)

/** شراء كسر من عميل: البائع والوزن والعيار، والمبلغ بيخرج من الدرج */
@Composable
private fun ScrapBuyDialog(store: Store, user: User?, onClose: () -> Unit, toast: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var idNo by remember { mutableStateOf("") }
    var karat by remember { mutableStateOf("21") }
    var weight by remember { mutableStateOf("") }
    var manualGram by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val k = karat.toIntOrNull() ?: 0
    val w = weight.toDoubleOrNull() ?: 0.0
    val g24 = store.db.settings.goldPrice24
    val autoGram = if (g24 > 0 && k > 0) store.goldGramPrice(k, g24) else 0.0
    val gramPrice = manualGram.toDoubleOrNull() ?: autoGram
    val amount = Math.round(w * gramPrice * 100.0) / 100.0
    val open = store.scrapOpenWeight()
    WideAlertDialog(width = 700,
        onDismissRequest = onClose, containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "سجّل الشراء", onClick = {
                val err = store.buyScrap(name, phone, idNo, k, w, gramPrice, user, note)
                if (err != null) { toast(err); return@TextButton }
                toast("اتسجل شراء كسر " + String.format(java.util.Locale.ROOT, "%.3f", w) + " جرام عيار " + k + " بـ " + money(amount) + " ج.م")
                onClose()
            }) { Text("سجّل الشراء", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إغلاق", fontSize = fs(18), fontFamily = Body, color = Pal.ink2) } },
        title = { Text("شراء كسر ذهب", fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(650)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
                Text("الكسر المفتوح اللي لسه مااتسلمش للمورد: " + String.format(java.util.Locale.ROOT, "%.3f", open) + " جرام",
                    color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    BigField(name, { name = it.take(30) }, "اسم البائع", Modifier.weight(1f), height = 52)
                    BigField(phone, { phone = it.filter { c -> c.isDigit() || c == '+' }.take(15) }, "تليفونه", Modifier.width(dp(180)), height = 52, keyboardNumbers = true)
                }
                BigField(idNo, { idNo = it.filter { c -> c.isDigit() }.take(20) }, "رقم البطاقة (اختياري)", Modifier.fillMaxWidth(), height = 52, keyboardNumbers = true)
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    listOf(24, 22, 21, 18, 14).forEach { kk -> Chip("عيار " + kk, k == kk, { karat = kk.toString() }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dp(8))) {
                    BigField(weight, { v -> weight = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, "الوزن (جرام)", Modifier.weight(1f), height = 54, keyboardNumbers = true)
                    BigField(manualGram, { v -> manualGram = v.filter { c -> c.isDigit() || c == '.' }.take(8) }, if (autoGram > 0) "سعر الجرام (" + money(autoGram) + ")" else "سعر الجرام", Modifier.weight(1f), height = 54, keyboardNumbers = true)
                }
                Text("المبلغ: " + money(amount) + " ج.م" + (if (gramPrice <= 0) " — اكتب سعر الجرام" else ""),
                    color = if (gramPrice > 0) Pal.ink else Pal.red, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                BigField(note, { note = it.take(60) }, "ملاحظة (اختياري)", Modifier.fillMaxWidth(), height = 50)
                Text("المبلغ بيخرج من الدرج كمصروف «شراء كسر» بنفس بوابات الدرج.",
                    color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
        }
    )
}

/**
 * سطر المخزن تحت كمية المحل على الشاشة الضيقة (٩٠٠×٦٠٠): عمود «في المخزن» بيتخفي
 * لما `narrow`، فالمخزن كان بيختفي خالص والصنف اللي في المحل صفر كان بيبان «خلص»
 * وهو فيه ٤٠ في المخزن.
 *
 * القاعدة: يظهر لو النشاط ليه مخزون وفيه رقم فعلًا (محل أو مخزن). الاتنين صفر = ضجيج،
 * مايتعرضش. بيرجع النص الجاهز أو null.
 */
fun narrowWarehouseLabel(qty: Int, wqty: Int, stockOn: Boolean, wqtyText: String): String? =
    if (!stockOn || (qty <= 0 && wqty <= 0)) null else "المخزن " + wqtyText

/** سطر سعر البيع على الشاشة الضيقة — عمود «البيع» بيتخفي لما `narrow`، فالسعر كان بيختفي خالص. */
fun narrowPriceLabel(salePrice: Double): String? =
    if (salePrice <= 0.0) null else "${money(salePrice)} ج.م"

/**
 * الأزرار اللي بتتحول لقايمة ⋮ على الشاشة الضيقة (٩٠٠×٦٠٠).
 * القاعدة: مفيش زرار يختفي عشان المقاس — يتلم في القايمة.
 */
fun narrowMoreActions(qty: Int, loose: Boolean, warehouseHas: Boolean): List<String> =
    buildList {
        if (loose && qty > 0) add("هالك")
        add("طبقات")
        if (warehouseHas) add("نقل")
    }
