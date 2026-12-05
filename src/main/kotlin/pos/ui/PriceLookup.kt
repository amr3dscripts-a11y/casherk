package pos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

/**
 * استعلام عن سعر صنف: قراءة بس. مابيلمسش الفاتورة المفتوحة ولا الكارت ولا المخزون.
 * بيتفتح بـ F9 من أي شاشة، بحث بالاسم أو الباركود، أسهم للتنقل، Esc يقفل ويرجّع كل حاجة زي ما كانت.
 */
@Composable
fun PriceLookupDialog(store: Store, onClose: () -> Unit) {
    var q by remember { mutableStateOf("") }
    var sel by remember { mutableStateOf(0) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { try { focus.requestFocus() } catch (_: Throwable) {} }
    val all = store.db.items.filter { !it.archived }
    val hits = remember(q, all) {
        all.filter { searchRow(q, it.salePrice, it.name, it.barcode, it.code, it.group) }
            .sortedByDescending { it.soldCount }
            .take(30)
    }
    if (sel > hits.size - 1) sel = (hits.size - 1).coerceAtLeast(0)
    WideAlertDialog(
        onDismissRequest = onClose,
        width = 860,
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = { TextButton(tip = "تمام", onClick = onClose) { Text("تمام", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep) } },
        title = { Text("استعلام عن سعر", fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            Column(
                Modifier.width(dp(820)).onPreviewKeyEvent { e ->
                    if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) false
                    else when (e.key) {
                        androidx.compose.ui.input.key.Key.DirectionDown, androidx.compose.ui.input.key.Key.DirectionUp -> {
                            if (hits.isNotEmpty()) sel = (sel + if (e.key == androidx.compose.ui.input.key.Key.DirectionDown) 1 else -1).coerceIn(0, hits.size - 1)
                            true
                        }
                        androidx.compose.ui.input.key.Key.Escape -> { onClose(); true }
                        else -> false
                    }
                }
            ) {
                Text("اكتب اسم الصنف أو اقرا الباركود — ده استعلام بس، مابيضيفش حاجة للفاتورة.", color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                Spacer(Modifier.height(dp(8)))
                PageSearchField(q, { q = it; sel = 0 }, "اسم الصنف أو الباركود…", keyLabel = "F9", focusRequester = focus)
                Spacer(Modifier.height(dp(10)))
                if (hits.isEmpty()) {
                    Text(if (q.isBlank()) "لسه مفيش أصناف." else "مفيش صنف بالاسم ده.", color = Pal.ink2, fontSize = fs(18), fontFamily = Body)
                }
                hits.forEachIndexed { i, it ->
                    val on = i == sel
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12)))
                            .background(if (on) Pal.tealSoft else Pal.white)
                            .border(BorderStroke(dp(1.2f), if (on) Pal.teal else Pal.hair), RoundedCornerShape(dp(12)))
                            .padding(horizontal = dp(14), vertical = dp(9))
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(it.name, color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, maxLines = 1)
                                Text(it.group + " · " + it.unitWord, color = Pal.ink2, fontSize = fs(15), fontFamily = Body, maxLines = 1)
                            }
                            Text("${money(it.salePrice)} ج.م", color = Pal.ink, fontSize = fs(24), fontWeight = FontWeight.Bold, fontFamily = Head)
                        }
                        Spacer(Modifier.height(dp(4)))
                        Text(
                            "المحل ${it.stockText(it.qty)} · المخزن ${it.stockText(it.wqty)}" +
                                (if (it.hasPack && it.packPrice > 0) " · العلبة (${it.perPack}) ${money(it.packPrice)} ج.م" else "") +
                                (if (it.buyPrice > 0) " · آخر شراء ${money(it.buyPrice)} ج.م" + (if (it.buyDate.isNotBlank()) " (${it.buyDate})" else "") else ""),
                            color = Pal.ink2, fontSize = fs(15), fontFamily = Body, maxLines = 1
                        )
                    }
                    Spacer(Modifier.height(dp(6)))
                }
            }
        }
    )
}
