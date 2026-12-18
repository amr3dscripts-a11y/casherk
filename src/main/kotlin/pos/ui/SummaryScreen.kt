package pos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pos.data.*

/**
 * ملخص المدير: الكاش والتحويلات فوق بعض في كروت مضغوطة، وتحتها جدول الموظفين
 * (بياكل باقي الشاشة وبيسكرول جواه)، وآخر سطر ثابت بيوفّق الدرج بالمحفظة.
 */
@Composable
fun SummaryScreen(store: Store, user: User, toast: (String) -> Unit) {
    val sales = store.salesOf()
    val returnsN = store.returnCount()
    val methods = store.methodTotals()
    val cashMethods = methods.filter { Pay.isCash(it.method) }
    val transferMethods = methods.filterNot { Pay.isCash(it.method) }
    val cash = cashMethods.sumOf { it.total }
    val cashCount = cashMethods.sumOf { it.count }
    val transfers = transferMethods.sumOf { it.total }
    val transferCount = transferMethods.sumOf { it.count }
    val commission = store.commissionOf()
    val cashDiscounts = sales.filter { Pay.isCash(it.payMethod) }.sumOf { it.discount }
    val cashReturns = store.returnRecs().count { it.refundMethod == Pay.CASH && it.refund > 0 }
    val sellers = store.sellerTotals()

    Column(Modifier.fillMaxSize().padding(dp(20))) {
        ScreenHeader("ملخص المدير", dateAr()) {
            GhostBtn("حفظ تقرير اليوم", {
                val f = store.closeDay(user)
                toast(if (f != null) "التقرير اتحفظ: ${f.name}" else "حصلت مشكلة في حفظ التقرير")
            }, Modifier.width(dp(210)), height = 56)
        }
        Spacer(Modifier.height(dp(8)))

        // ---------- الكاش والتحويلات: كارت لكل واحد، الرقم جنب التفصيل عشان ياخدوا طول أقل ----------
        Row {
            CardBox(Modifier.weight(1f), pad = 14) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("عمليات الكاش", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.weight(1f))
                    Pill("$cashCount فاتورة", Pal.tealDeep, Pal.tealSoft)
                }
                Spacer(Modifier.height(dp(6)))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(0.8f)) {
                        Text("${money(cash)} ج.م", color = Pal.tealDeep, fontSize = fs(30), fontWeight = FontWeight.Bold, fontFamily = Head)
                        Text("ده اللي بتعدّه في الدرج آخر اليوم", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                    }
                    Spacer(Modifier.width(dp(10)))
                    Column(Modifier.weight(1.2f)) {
                        KeyRow("فواتير الكاش", "$cashCount")
                        KeyRow("خصومات على الكاش", money(cashDiscounts))
                        KeyRow("مرتجعات كاش", "$cashReturns")
                    }
                }
            }
            Spacer(Modifier.width(dp(12)))
            CardBox(Modifier.weight(1f), pad = 14) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("عمليات التحويل", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                    Spacer(Modifier.weight(1f))
                    Pill("$transferCount فاتورة", Pal.ink2, Pal.sand)
                }
                Spacer(Modifier.height(dp(6)))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(0.8f)) {
                        Text("${money(transfers)} ج.م", color = Pal.ink, fontSize = fs(30), fontWeight = FontWeight.Bold, fontFamily = Head)
                        if (transferMethods.isEmpty()) {
                            Text("مفيش تحويلات النهاردة", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                        }
                        Spacer(Modifier.height(dp(4)))
                        Text("المفروض في المحفظة/البنك", color = Pal.ink2, fontSize = fs(13), fontFamily = Body)
                        Text("${money(transfers + commission)} ج.م", color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head)
                    }
                    Spacer(Modifier.width(dp(10)))
                    Column(Modifier.weight(1.2f)) {
                        val live = transferMethods.filter { it.count > 0 }
                        if (live.isEmpty()) {
                            KeyRow("تحويلات النهاردة", "0")
                        } else {
                            live.forEach { mt -> KeyRow("${Pay.label(mt.method)} (${mt.count})", money(mt.total)) }
                        }
                        HLine()
                        KeyRow("إجمالي العمولات", money(commission), bold = true)
                    }
                }
            }
        }
        Spacer(Modifier.height(dp(10)))

        // ---------- حسب الموظف: بياخد باقي الشاشة ويسكرول جواه ----------
        CardBox(Modifier.fillMaxWidth().weight(1f)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("حسب الموظف", color = Pal.ink, fontSize = fs(20), fontWeight = FontWeight.Bold, fontFamily = Head)
                Spacer(Modifier.width(dp(10)))
                Text("مين باع إيه — والعمولات بتاعة كل واحد", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
                Spacer(Modifier.weight(1f))
                Text("سطور الشهر: ${store.monthLines()}", color = Pal.ink2, fontSize = fs(14), fontFamily = Body)
            }
            Spacer(Modifier.height(dp(10)))
            TableRow(listOf("الموظف" to 2.0f, "فواتير" to 0.9f, "مبيعات" to 1.4f, "كاش" to 1.2f, "تحويلات" to 1.2f, "عمولة" to 1.0f), header = true)
            HLine()
            LazyCol(Modifier.fillMaxWidth().weight(1f)) {
                items(sellers) { s ->
                    TableRow(
                        listOf(
                            s.name to 2.0f,
                            "${s.count}" to 0.9f,
                            money(s.total) to 1.4f,
                            money(s.cash) to 1.2f,
                            money(s.transfers) to 1.2f,
                            (if (s.commission > 0) money(s.commission) else "—") to 1.0f
                        )
                    )
                    HLine()
                }
                if (sellers.isEmpty()) {
                    item { Text("مفيش مبيعات النهاردة لسه", color = Pal.ink2, fontSize = fs(17), fontFamily = Body) }
                }
            }
        }
        Spacer(Modifier.height(dp(10)))

        // ---------- سطر التوفيق الثابت تحت ----------
        CardBox(Modifier.fillMaxWidth(), pad = 10) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                StatCell("الكاش في الدرج", money(cash), Modifier.weight(1f))
                StatCell("المحفظة/البنك", money(transfers + commission), Modifier.weight(1f))
                StatCell("الإجمالي اللي دخل", money(cash + transfers + commission), Modifier.weight(1f))
                StatCell("مرتجعات النهاردة", "$returnsN", Modifier.weight(0.8f))
                StatCell("عمولات الشهر", money(store.monthCommission()), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun KeyRow(label: String, value: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = dp(2)), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (bold) Pal.ink else Pal.ink2, fontSize = fs(15),
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontFamily = Body,
            modifier = Modifier.weight(1f))
        Text(value, color = Pal.ink, fontSize = if (bold) fs(18) else fs(17), fontWeight = FontWeight.Bold, fontFamily = Head)
    }
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = dp(6))) {
        Text(label, color = Pal.ink2, fontSize = fs(13), fontFamily = Body, maxLines = 1)
        Spacer(Modifier.height(dp(2)))
        Text(value, color = Pal.ink, fontSize = fs(19), fontWeight = FontWeight.Bold, fontFamily = Head, maxLines = 1)
    }
}

@Composable
private fun TableRow(cells: List<Pair<String, Float>>, header: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = dp(8)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        cells.forEachIndexed { i, (text, w) ->
            Text(
                text,
                modifier = Modifier.weight(w),
                color = if (header) Pal.ink2 else Pal.ink,
                fontSize = if (header) fs(14) else fs(18),
                fontWeight = if (header) FontWeight.Normal else FontWeight.Bold,
                fontFamily = Body,
                textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
                maxLines = 1
            )
        }
    }
}
