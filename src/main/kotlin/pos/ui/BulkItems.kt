package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import pos.data.BulkReject
import pos.data.BulkRow
import pos.data.Store
import pos.data.itemsWord
import pos.data.money

/** أرقام عربية (٠١٢…) وفارسية (۰۱۲…) بتتحول لأرقام عادية، والفاصلة العشرية العربية بتتحول لنقطة.
 *  المحل بيكتب «٤٥» و«٢٫٥» على طول، ولو مافهمناهمش السطر كله بيترفض. */
fun fixDigits(s: String): String {
    val sb = StringBuilder(s.length)
    for (ch in s) {
        sb.append(
            when (ch) {
                in '٠'..'٩' -> '0' + (ch - '٠')
                in '۰'..'۹' -> '0' + (ch - '۰')
                '٫' -> '.'
                '٬' -> ' '
                else -> ch
            }
        )
    }
    return sb.toString()
}

private fun numOf(s: String?): Double? = s?.let { fixDigits(it).trim() }?.toDoubleOrNull()

/**
 * إدخال أصناف بجملة: المحل اللي عنده 300 صنف بيكتبهم كلهم مرة واحدة بدل صنف صنف.
 * كل سطر: الاسم | سعر البيع | سعر الشراء | الكمية | الوحدة | المجموعة
 * (الفاصل | أو Tab أو فاصلة أو نقطتين، والأرقام العربي مقبولة)
 */
fun parseBulk(text: String): Pair<List<BulkRow>, List<String>> {
    val rows = ArrayList<BulkRow>()
    val bad = ArrayList<String>()
    text.lines().forEachIndexed { i, raw ->
        val line = raw.trim()
        if (line.isEmpty() || line.startsWith("#") || line.startsWith("الاسم")) return@forEachIndexed
        // الفاصل | أو Tab أو فاصلة أو نقطتين: «شاي العروسة: 45» سطر مفهوم زي «شاي العروسة | 45»
        val parts = line.split('|', '\t', ',', ':').map { it.trim() }
        val name = parts.getOrNull(0).orEmpty()
        if (name.isEmpty()) { bad.add("سطر ${i + 1}: مفيش اسم"); return@forEachIndexed }
        val sale = numOf(parts.getOrNull(1))
        if (sale == null || sale < 0) { bad.add("سطر ${i + 1} ($name): سعر البيع مش رقم"); return@forEachIndexed }
        val buy = numOf(parts.getOrNull(2)) ?: 0.0
        val unitWord = parts.getOrNull(4).orEmpty()
        val unitType = when (unitWord) {
            "كيلو", "كجم", "ك", "kg" -> "kg"
            "لتر", "l", "L" -> "l"
            "متر", "m", "M" -> "m"
            else -> "piece"
        }
        val scale = when (unitType) { "kg", "l" -> 1000; "m" -> 100; else -> 1 }
        val amount = numOf(parts.getOrNull(3)) ?: 0.0
        val qty = Math.round(amount * scale).toInt()
        val group = parts.getOrNull(5).orEmpty().ifBlank { "أخرى" }
        rows.add(BulkRow(name, sale, buy, qty, unitType, group, line = i + 1))
    }
    return rows to bad
}

@Composable
fun BulkItemsDialog(store: Store, onClose: () -> Unit, toast: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    // سطور اترفضت لأن وحدتها أو حقولها مش من نشاط المحل (نفس بوابة الدايلوج العادي)
    var rejects by remember { mutableStateOf<List<BulkReject>>(emptyList()) }
    val (rows, bad) = remember(text) { parseBulk(text) }
    val shape = RoundedCornerShape(dp(14))
    WideAlertDialog(
        width = 948,
        onDismissRequest = onClose,
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(onClick = {
                if (rows.isEmpty()) { toast("مفيش سطور صالحة") } else {
                    val res = store.addItemsBulk(rows)
                    val err = store.lastWriteError()
                    if (err != null) { toast(err) }
                    else if (res.rejected.isEmpty()) {
                        toast("اتضاف ${res.added} ${itemsWord(res.added)} — راجع الأسعار والكميات من القايمة")
                        onClose()
                    } else {
                        // السطور المرفوضة بتفضل في الخانة عشان تتظبط، والسليمة اتسجلت خلاص
                        rejects = res.rejected
                        text = res.rejected.mapNotNull { r -> text.lines().getOrNull(r.line - 1) }.joinToString("\n")
                        toast("اتضاف ${res.added} — ${res.rejected.size} سطر مرفوض، السبب تحت")
                    }
                }
            }) { Text("ضيف ${rows.size} ${itemsWord(rows.size)}", color = Pal.tealDeep, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("إلغاء", color = Pal.ink, fontSize = fs(18), fontFamily = Body) } },
        title = { Text("إضافة أصناف بجملة", color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(Modifier.width(dp(900))) {
                Text(
                    "كل سطر صنف: الاسم | سعر البيع | سعر الشراء | الكمية | الوحدة | المجموعة. " +
                        "أقل حاجة الاسم وسعر البيع: «شاي العروسة: 45». الوحدة: قطعة أو كيلو أو لتر أو متر. " +
                        "الأرقام العربي (٤٥) مقبولة، وتقدر تلزق من إكسل على طول (الفاصل Tab).",
                    color = Pal.ink2, fontSize = fs(16), fontFamily = Body
                )
                Spacer(Modifier.height(dp(8)))
                Box(
                    Modifier.fillMaxWidth().height(dp(260)).clip(shape).background(Pal.white)
                        .border(androidx.compose.foundation.BorderStroke(dp(1.5f), Pal.hair), shape).padding(dp(10))
                ) {
                    if (text.isEmpty()) Text("مثال:\nسكر ١ ك | 35 | 30 | 79 | قطعة | بقالة\nلبن جهينة ١ لتر | 32 | 28 | 39 | لتر | ألبان وجبن", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        textStyle = TextStyle(color = Pal.ink, fontSize = fs(16), fontFamily = Body),
                        cursorBrush = SolidColor(Pal.teal),
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    )
                }
                Spacer(Modifier.height(dp(8)))
                val noQty = rows.count { it.qty <= 0 }
                Text("جاهز: ${rows.size} ${itemsWord(rows.size)}" +
                    (if (bad.isNotEmpty()) " · فيه ${bad.size} سطر مش مفهوم" else "") +
                    (if (noQty > 0) " · $noQty بكمية صفر (هيتضاف من غير رصيد على الرف)" else ""),
                    color = if (bad.isEmpty()) Pal.tealDeep else Pal.amber, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                if (bad.isNotEmpty()) {
                    Spacer(Modifier.height(dp(4)))
                    Text(bad.take(4).joinToString(" · "), color = Pal.amber, fontSize = fs(14), fontFamily = Body)
                }
                if (rejects.isNotEmpty()) {
                    Spacer(Modifier.height(dp(6)))
                    Text("سطور اترفضت (مش من نشاط المحل):", color = Pal.red, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
                    rejects.take(6).forEach { r ->
                        Text("سطر ${r.line} (${r.name}): ${r.why}", color = Pal.red, fontSize = fs(14), fontFamily = Body)
                    }
                }
                if (rows.isNotEmpty()) {
                    Spacer(Modifier.height(dp(6)))
                    val first = rows.take(3).joinToString(" · ") { "${it.name} ${money(it.sale)} ج.م" }
                    Text("أول اللي هيتضاف: $first", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                }
            }
        }
    )
}
