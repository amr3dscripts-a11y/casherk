package pos.ui

import pos.ltr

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
import androidx.compose.ui.text.font.FontWeight
import pos.data.*

/**
 * أول ما المدير يفتح محل جديد: ٣ خطوات توصل لأول بيعة مطبوعة في ١٠ دقايق.
 * رصيد أول المدة = الأصناف اللي عنده على الرف بكمياتها وأسعارها، بتتكتب مرة واحدة بجملة.
 * لما أول فاتورة تتم، الشاشة بتبقى ملخص قصير بحالة المحل (مش تلات كروت طويلة).
 */
@Composable
fun FirstRunWizard(store: Store, toast: (String) -> Unit, onGoSale: () -> Unit, celebrate: Boolean = false) {
    var bulk by remember { mutableStateOf(false) }
    val items = store.liveItems
    val stockValue = items.sumOf { it.qty.toDouble() / it.scale * it.buyPrice }
    val done = { store.updateSettings { st -> st.copy(setupDone = true) } }
    val closeAll = { store.updateSettings { st -> st.copy(setupDone = true, firstSaleSeen = true) } }
    val lastSale = store.db.invoices.lastOrNull { it.status == "sale" }
    val allDone = items.isNotEmpty() && lastSale != null
    val autoPrint = store.db.settings.autoPrint
    val printerName = remember { pos.print.Printers.defaultPrinterName() }
    val printerOk = autoPrint && printerName.isNotBlank()
    val printerLine = when {
        !autoPrint -> "الطباعة التلقائية مقفولة — تقدر تطبع من زرار الطباعة في أي وقت"
        printerName.isBlank() -> "مفيش طابعة متسجلة على الجهاز — الفاتورة بتتحفظ وطباعتها تستنى ما توصّل طابعة"
        else -> "الفاتورة بتطبع لوحدها على «$printerName» بعد كل بيعة"
    }
    if (bulk) BulkItemsDialog(store, { bulk = false }, toast)
    WideAlertDialog(
        width = if (allDone) 860 else 980,
        onDismissRequest = {},
        containerColor = Pal.white, titleContentColor = Pal.ink, textContentColor = Pal.ink,
        confirmButton = {
            TextButton(tip = if (celebrate) "تمام" else "ابدأ", onClick = {
                if (celebrate) closeAll() else {
                    done(); if (!allDone && items.isNotEmpty()) onGoSale()
                }
            }) {
                Text(if (celebrate) "تمام" else if (allDone) "تمام، ابدأ البيع" else "تمام، ابدأ", fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Body, color = Pal.tealDeep)
            }
        },
        dismissButton = { if (!allDone && !celebrate) TextButton(onClick = { done() }) { Text("أجهز لوحدي بعدين", fontSize = fs(18), fontFamily = Body) } },
        title = { Text(if (allDone) "شغلك جاهز — أول فاتورة تمت" else "يلا نجهز محلك", fontSize = fs(26), fontWeight = FontWeight.Bold, fontFamily = Head) },
        text = {
            if (allDone) {
                Column(Modifier.width(dp(700)), verticalArrangement = Arrangement.spacedBy(dp(12))) {
                    Text("تلات خطوات خلصوا. من هنا ورايح كل بيعة بتتخصم من المخزون، وبتتسجل في الدرج والشيفت لوحدها.",
                        color = Pal.ink2, fontSize = fs(17), fontFamily = Body)
                    DoneRow("أصنافك ورصيد أول المدة",
                        "${items.size} ${itemsWord(items.size)} · بضاعة بـ ${money(stockValue)} ج.م", true)
                    DoneRow("أول فاتورة",
                        "فاتورة ${ltr("#${lastSale!!.id}")} بـ ${money(lastSale.total)} ج.م · ${methodWord(lastSale.payMethod)} · ${lastSale.ts.replace("T", " ").take(16)}", true)
                    DoneRow("الطابعة", printerLine, printerOk)
                    if (!printerOk) Text("توصّل الطابعة وتخليها هي الافتراضية في ويندوز، وبعدها كل فاتورة هتطلع لوحدها. وتقدر تطبع أي فاتورة قديمة من «الفواتير».",
                        color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                }
            } else ScrollCol(Modifier.width(dp(760)).heightIn(max = dp(520)), verticalArrangement = Arrangement.spacedBy(dp(10))) {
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
                StepCard(2, "الطابعة", printerLine, printerOk) {
                    Text("لو عندك طابعة كاشير على ويندوز، سيبها هي الافتراضية والفاتورة هتطلع لوحدها. تقدر تظبط نوع الطابعة من الإعدادات.",
                        color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                }
                StepCard(3, "أول بيعة",
                    if (lastSale != null) "تمت أول فاتورة ✓" else "لسه محتاج تعمل أول فاتورة",
                    lastSale != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(dp(8))) {
                        Text("دوس على صنف، اكتب المبلغ اللي اتدفع، واقفل الفاتورة. الدرج والحسابات كلها بتتسجل لوحدها.",
                            color = Pal.ink2, fontSize = fs(16), fontFamily = Body)
                        PrimaryBtn("روح للبيع", { onGoSale() }, Modifier.fillMaxWidth(), color = Pal.ink, height = 56, enabled = items.isNotEmpty())
                    }
                }
            }
        }
    )
}

private fun methodWord(m: String): String = when (m) {
    "cash" -> "كاش"
    "vodafone" -> "فودافون كاش"
    "instapay" -> "إنستاباي"
    "visa" -> "فيزا"
    else -> m
}

/** سطر ملخص قصير في شاشة «شغلك جاهز»: علامة الحالة + العنوان + التفصيل */
@Composable
private fun DoneRow(title: String, value: String, ok: Boolean) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(dp(12))).background(Pal.sand)
        .border(androidx.compose.foundation.BorderStroke(dp(1.4f), if (ok) Pal.tealDeep else Pal.amber), RoundedCornerShape(dp(12)))
        .padding(horizontal = dp(14), vertical = dp(12)), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(dp(30)).clip(RoundedCornerShape(dp(15))).background(if (ok) Pal.tealDeep else Pal.amber), contentAlignment = Alignment.Center) {
            Text(if (ok) "✓" else "!", color = Pal.onAccent, fontSize = fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
        }
        Spacer(Modifier.width(dp(12)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dp(3))) {
            Text(title, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
            Text(value, color = if (ok) Pal.ink2 else Pal.ink, fontSize = fs(16), fontFamily = Body)
        }
    }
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
