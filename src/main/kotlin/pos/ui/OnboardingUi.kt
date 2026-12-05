package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

/**
 * أول ما المدير يفتح محل جديد: ٣ خطوات توصل لأول بيعة مطبوعة في ١٠ دقايق.
 * رصيد أول المدة = الأصناف اللي عنده على الرف بكمياتها وأسعارها، بتتكتب مرة واحدة بجملة.
 */
@Composable
fun FirstRunWizard(store: Store, toast: (String) -> Unit, onGoSale: () -> Unit) {
    var bulk by remember { mutableStateOf(false) }
    val items = store.liveItems
    val stockValue = items.sumOf { it.qty.toDouble() / it.scale * it.buyPrice }
    val done = { store.updateSettings { st -> st.copy(setupDone = true) } }
    if (bulk) BulkItemsDialog(store, { bulk = false }, toast)
    WideAlertDialog(
        width = 980,
        onDismissRequest = {},
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = "ابدأ", onClick = { done(); if (items.isNotEmpty()) onGoSale() }) {
                Text("تمام، ابدأ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep)
            }
        },
        dismissButton = { TextButton(onClick = { done() }) { Text("أجهز لوحدي بعدين", fontSize = fs(18), fontFamily = Body) } },
        title = { Text("يلا نجهز محلك", fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            ScrollCol(Modifier.width(dp(760)).heightIn(max = dp(520)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
                Text("تلات خطوات وتبقى بتبيع وتطبع فاتورة. مش لازم تخلصهم كلهم دلوقتي — كل حاجة بتتحفظ أول بأول.",
                    color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                StepCard(1, "أصنافك ورصيد أول المدة",
                    if (items.isEmpty()) "لسه مفيش أصناف — اكتبهم مرة واحدة بجملة" else "${items.size} ${itemsWord(items.size)} · بضاعة بـ ${money(stockValue)} ج.م",
                    items.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                        Text("اكتب كل صنف في سطر: الاسم | سعر البيع | سعر الشراء | الكمية | الوحدة | المجموعة. الكمية اللي عندك على الرف دلوقتي هي رصيد أول المدة، وبتتخصم لوحدها مع كل بيعة.",
                            color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                        Row(horizontalArrangement = Arrangement.spacedBy(dp(10))) {
                            PrimaryBtn("اكتب أصنافك بجملة", { bulk = true }, Modifier.weight(1f), color = Pal.tealBtn, height = 56)
                        }
                    }
                }
                StepCard(2, "الطابعة",
                    if (store.db.settings.autoPrint) "الفاتورة بتطبع لوحدها بعد كل بيعة" else "الطباعة التلقائية مقفولة — تقدر تطبع من زرار الطباعة",
                    store.db.settings.autoPrint) {
                    Text("لو عندك طابعة كاشير على ويندوز، سيبها هي الافتراضية والفاتورة هتطلع لوحدها. تقدر تظبط نوع الطابعة من الإعدادات.",
                        color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                }
                StepCard(3, "أول بيعة",
                    if (store.db.invoices.any { it.status == "sale" }) "تمت أول فاتورة ✓" else "لسه محتاج تعمل أول فاتورة",
                    store.db.invoices.any { it.status == "sale" }) {
                    Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                        Text("دوس على صنف، اكتب المبلغ اللي اتدفع، واقفل الفاتورة. الدرج والحسابات كلها بتتسجل لوحدها.",
                            color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                        PrimaryBtn("روح للبيع", { done(); onGoSale() }, Modifier.fillMaxWidth(), color = Pal.ink, height = 56, enabled = items.isNotEmpty())
                    }
                }
            }
        }
    )
}

@Composable
private fun StepCard(n: Int, title: String, status: String, ok: Boolean, body: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(14))).background(Pal.sand)
        .border(androidx.compose.foundation.BorderStroke(dp(1.4f), if (ok) Pal.tealDeep else Pal.hair), RoundedCornerShape(dp(14)))
        .padding(dp(14)), verticalArrangement = Arrangement.spacedBy(dp(8))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(dp(34)).clip(RoundedCornerShape(dp(17))).background(if (ok) Pal.tealDeep else Pal.ink2), contentAlignment = Alignment.Center) {
                Text(if (ok) "✓" else "$n", color = Pal.onAccent, fontSize = fs(18), fontWeight = FontWeight.Bold, fontFamily = Head)
            }
            Spacer(Modifier.width(dp(10)))
            Text(title, color = Pal.ink, fontSize = fs(21), fontWeight = FontWeight.Bold, fontFamily = Head, modifier = Modifier.weight(1f))
        }
        Text(status, color = if (ok) Pal.tealDeep else Pal.ink2, fontSize = fs(16), fontWeight = FontWeight.Bold, fontFamily = Body)
        body()
    }
}
