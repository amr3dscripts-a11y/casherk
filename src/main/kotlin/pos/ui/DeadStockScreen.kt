package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.TextButton
import pos.data.Store
import pos.data.User
import pos.data.fmtDate
import pos.data.itemsWord
import pos.data.money

/**
 * أصناف راكدة: عليها مخزون وماباعتش في المدة اللي المدير مختارها (30/60/90 يوم).
 * مرتبة بالقيمة المحجوزة (الكمية × سعر الشراء) عشان يبان أهم حاجة الأول.
 */
@Composable
fun DeadStockScreen(store: Store, user: User, toast: (String) -> Unit) {
    var window by remember { mutableStateOf(store.db.settings.deadStockWindow.takeIf { it == 30 || it == 60 || it == 90 } ?: 30) }
    var alertCfg by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    val searchFocus = remember { FocusRequester() }
    val rows = remember(store.db.invoices.size, store.db.items, window) { store.deadStock(window) }
    val filtered = rows.filter { searchHit(q, it.item.name, it.item.code, it.item.barcode, it.item.group, it.item.unitWord) }
    val total = filtered.sumOf { it.value }

    fun export() {
        try {
            val pdfRows = filtered.map { r ->
                listOf(
                    r.item.name,
                    r.item.unitWord,
                    r.item.stockText(r.item.qty),
                    money(r.value) + " ج.م",
                    if (r.lastSale == null) "مباعش خالص" else fmtDate(r.lastSale ?: ""),
                    if (r.daysSince < 0) "—" else "${r.daysSince}"
                )
            }
            val f = pos.print.ReportPdf.saveDeadStock(store.db.settings.shopName, window, pdfRows, money(total) + " ج.م", java.io.File(store.dir, "reports"))
            toast("اتحفظت القايمة: " + f.name)
            try { java.awt.Desktop.getDesktop().open(f) } catch (_: Throwable) {}
        } catch (t: Throwable) { toast("معرفتش أعمل الـ PDF") }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = dp(18), vertical = dp(8)).onPreviewKeyEvent { e ->
            when {
                e.type == KeyEventType.KeyDown && e.key == Key.F5 -> { searchFocus.requestFocus(); true }
                e.type == KeyEventType.KeyDown && e.key == Key.Escape && q.isNotEmpty() -> { q = ""; true }
                else -> false
            }
        }
    ) {
        ScreenHeader(
            "أصناف راكدة",
            "عليها مخزون وماباعتش في المدة المختارة — مرتبة بالقيمة المحجوزة"
        ) {
            if (user.role == "manager") {
                GhostBtn("إعدادات التنبيه", { alertCfg = true }, Modifier.width(dp(210)), height = 54)
                Spacer(Modifier.width(dp(10)))
            }
            GhostBtn("تصدير PDF", { export() }, Modifier.width(dp(190)), height = 54)
        }
        Spacer(Modifier.height(dp(12)))
        Row(horizontalArrangement = Arrangement.spacedBy(dp(8)), verticalAlignment = Alignment.CenterVertically) {
            listOf(30, 60, 90).forEach { d -> Chip("$d يوم", window == d, { window = d; store.updateSettings { st -> st.copy(deadStockWindow = d) } }) }
            Spacer(Modifier.width(dp(6)))
            Text("يعني: ماباعتش ولا قطعة في آخر $window يوم", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
        }
        Spacer(Modifier.height(dp(10)))
        PageSearchField(q, { q = it }, "دوّر باسم الصنف أو الكود أو الباركود أو المجموعة", focusRequester = searchFocus)
        Spacer(Modifier.height(dp(10)))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${filtered.size} ${itemsWord(filtered.size)}", color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.width(dp(12)))
            Text("قيمة محجوزة ${money(total)} ج.م", color = Pal.tealDeep, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
            Spacer(Modifier.weight(1f))
            Text("القيمة بسعر الشراء (ولو مفيش، بسعر البيع)", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
        }
        Spacer(Modifier.height(dp(8)))
        CardBox(Modifier.weight(1f).fillMaxWidth()) {
            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("مفيش أصناف راكدة في المدة دي — كل اللي عندك بيتحرك.", color = Pal.ink2, fontSize = fs(19), fontFamily = Body)
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(vertical = dp(6)), verticalAlignment = Alignment.CenterVertically) {
                        Head("الصنف", 0.32f); Head("الوحدة", 0.10f); Head("الموجود", 0.16f)
                        Head("القيمة المحجوزة", 0.17f); Head("آخر بيع", 0.15f); Head("أيام", 0.10f)
                    }
                    Box(Modifier.fillMaxWidth().height(dp(2)).background(Pal.hair))
                    LazyCol(Modifier.fillMaxSize()) {
                        items(filtered, key = { it.item.id }) { r ->
                            Row(Modifier.fillMaxWidth().padding(vertical = dp(10)), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(0.32f)) {
                                    Text(r.item.name, color = Pal.ink, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val sub = listOfNotNull(
                                        r.item.group.takeIf { it.isNotBlank() && it != "أخرى" },
                                        r.item.barcode.takeIf { it.isNotBlank() }?.let { "باركود $it" }
                                    ).joinToString(" · ")
                                    if (sub.isNotBlank()) Text(sub, color = Pal.ink2, fontSize = fs(14), fontFamily = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(r.item.unitWord, color = Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(0.10f))
                                Text(r.item.stockText(r.item.qty), color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(0.16f))
                                Text("${money(r.value)} ج.م", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head, modifier = Modifier.weight(0.17f))
                                Text(if (r.lastSale == null) "مباعش خالص" else fmtDate(r.lastSale ?: ""), color = if (r.lastSale == null) Pal.amber else Pal.ink2, fontSize = fs(16), fontFamily = Body, modifier = Modifier.weight(0.15f))
                                Text(if (r.daysSince < 0) "—" else "${r.daysSince} يوم", color = if (r.daysSince >= 90) Pal.red else Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(0.10f))
                            }
                            Box(Modifier.fillMaxWidth().height(dp(1)).background(Pal.hair))
                        }
                    }
                }
            }
        }
    }

    if (alertCfg) {
        val st = store.db.settings
        var vTxt by remember { mutableStateOf(if (st.deadStockValueAlert > 0) money(st.deadStockValueAlert).replace(",", "") else "") }
        var cTxt by remember { mutableStateOf(if (st.deadStockCountAlert > 0) st.deadStockCountAlert.toString() else "") }
        WideAlertDialog(
            width = 608,
            onDismissRequest = { alertCfg = false },
            containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
            confirmButton = {
                TextButton(onClick = { alertCfg = false; toast("إعدادات التنبيه اتحفظت") }) {
                    Text("تمام", color = Pal.tealDeep, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Body)
                }
            },
            title = { Text("تنبيه الأصناف الراكدة", color = Pal.ink, fontSize = fs(22), fontWeight = FontWeight.Bold, fontFamily = Head) },
            text = {
                Column(Modifier.width(dp(560)), verticalArrangement = Arrangement.spacedBy(dp(12))) {
                    Text("هنبهك مرة واحدة في اليوم، أول ما تفتح البرنامج، لو البضاعة الراكدة عدّت الحد اللي هنا. سيب الخانة فاضية أو صفر لو مش عايز النوع ده من التنبيه.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("قيمة البضاعة الراكدة (ج.م)", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                        BigField(vTxt, { v ->
                            vTxt = v.filter { it.isDigit() || it == '.' }.take(9)
                            store.updateSettings { s -> s.copy(deadStockValueAlert = (vTxt.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 100000000.0)) }
                        }, "5000", Modifier.width(dp(190)), height = 56, keyboardNumbers = true)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("عدد الأصناف", color = Pal.ink, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(1f))
                        BigField(cTxt, { c ->
                            cTxt = c.filter { it.isDigit() }.take(4)
                            store.updateSettings { s -> s.copy(deadStockCountAlert = (cTxt.toIntOrNull() ?: 0).coerceIn(0, 9999)) }
                        }, "20", Modifier.width(dp(190)), height = 56, keyboardNumbers = true)
                    }
                    Text("المدة الحالية: $window يوم — بتتغير من شاشة الأصناف الراكدة.", color = Pal.ink2, fontSize = fs(15), fontFamily = Body)
                }
            }
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Head(text: String, weight: Float) {
    Text(text, color = Pal.ink2, fontSize = fs(15), fontWeight = FontWeight.Bold, fontFamily = Body, modifier = Modifier.weight(weight))
}
